//! Every provider asked at once and the best answer kept ([crate::rank]). Not all of them are waited for (2.0.0 b68 Q2,
//! "가사 매칭속도도 좀": LRCLIB alone could take 12 s while Apple had answered in 0.3 s): an answer its provider is sure of
//! ([Provider::decisive]: Apple's word sync by the ISRC) ends the wait at once; else the first synced answer whose length
//! fits gives the others [SyncPick::grace_ms] more; never more than [SyncPick::wait_ms] in all.

use super::trail::{self, Step, What, sync_kind};
use super::{Later, Provider, SongQuery};
use crate::Lyrics;
use crate::ends::fit_ends;
use crate::korean::merge_dual_korean;
use crate::rank::{length_group, rank};
use std::sync::Arc;
use std::sync::mpsc::channel;
use std::time::{Duration, Instant};

pub struct SyncPick {
    pub providers: Vec<Arc<dyn Provider>>,
    pub wait_ms: u64,
    pub grace_ms: u64,
}

/// The providers named by [ids] in their order; None: all, the built-in order.
pub(super) fn chosen(all: &[Arc<dyn Provider>], ids: Option<&[String]>) -> Vec<Arc<dyn Provider>> {
    match ids {
        None => all.to_vec(),
        Some(ids) => ids
            .iter()
            .filter_map(|id| all.iter().find(|p| p.id() == *id).cloned())
            .collect(),
    }
}

impl SyncPick {
    /// The longest wait for the providers (Q2, my default; was 9 s).
    pub const WAIT_MS: u64 = 6000;
    /// How much longer the others are waited for once a synced answer of the right length came (Q2, my default).
    pub const GRACE_MS: u64 = 1500;

    /// [ids]: Settings > Lyrics' switched-on providers in the user's order. [key]: the song whose trail is written.
    pub fn find(&self, q: &SongQuery, want_korean: bool, ids: Option<&[String]>, key: Option<&str>) -> Option<Lyrics> {
        let providers = chosen(&self.providers, ids);
        let n = providers.len();
        let start = Instant::now();
        let (tell, told) = channel();
        for (i, p) in providers.iter().enumerate() {
            let (p, q, tell) = (p.clone(), q.clone(), tell.clone());
            Later::start(move || {
                let r = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| p.lookup(&q, want_korean)));
                // (nobody waits any more: the song has its lyrics)
                let _ = tell.send((i, r.ok().flatten()));
            });
        }
        drop(tell);
        let mut got: Vec<Option<Lyrics>> = vec![None; n];
        // when each answered, None: it was not waited for
        let mut ms: Vec<Option<i64>> = vec![None; n];
        let mut end = start + Duration::from_millis(self.wait_ms);
        let mut cut = false;
        for left in (0..n).rev() {
            let Some(wait) = end.checked_duration_since(Instant::now()) else {
                break;
            };
            let Ok((i, r)) = told.recv_timeout(wait) else { break };
            ms[i] = Some(start.elapsed().as_millis() as i64);
            let Some(r) = r.filter(|r| !r.lines.is_empty()) else {
                continue;
            };
            let synced = r.synced;
            let sure = synced && providers[i].decisive(q, &r);
            let long = synced && length_group(r.src_duration_ms, q.duration_ms) != 2;
            got[i] = Some(r);
            if sure {
                cut = left > 0;
                break;
            }
            let sooner = Instant::now() + Duration::from_millis(self.grace_ms);
            if long && sooner < end {
                (end, cut) = (sooner, true);
            }
        }
        // (0.0.7 feedback 12: what each provider answered, for the source sheet's details; Q6: how long it took)
        let mut found: Vec<(Lyrics, i32)> = Vec::new();
        for (i, r) in got.into_iter().enumerate() {
            let id = providers[i].id();
            match r {
                Some(r) if want_korean && id == "lrclib" => found.push((merge_dual_korean(r), i as i32)),
                Some(r) => found.push((r, i as i32)),
                None => {
                    let what = match ms[i] {
                        Some(_) => What::None,
                        None if cut => What::Cut,
                        None => What::Timeout,
                    };
                    trail::add(key, step(id, what, None, ms[i]));
                }
            }
        }
        let best = match rank(&found, q.duration_ms).first() {
            Some(i) => *i,
            None => found.iter().position(|(l, _)| !l.synced && !l.lines.is_empty())?,
        };
        for (i, (l, at)) in found.iter().enumerate() {
            let what = if i == best { What::Used } else { What::Other };
            let at = *at as usize;
            trail::add(key, step(providers[at].id(), what, Some(sync_kind(l).into()), ms[at]));
        }
        Some(fit_ends(found.swap_remove(best).0, q.duration_ms))
    }
}

fn step(source: String, what: What, detail: Option<String>, ms: Option<i64>) -> Step {
    Step {
        source,
        what,
        detail,
        ms: ms.unwrap_or(-1),
    }
}
