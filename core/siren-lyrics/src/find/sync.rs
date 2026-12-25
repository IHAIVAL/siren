//! Every provider asked at once and the best answer kept ([crate::rank]). Not all of them are waited for (2.0.0 b68 Q2,
//! "가사 매칭속도도 좀": LRCLIB alone could take 12 s while Apple had answered in 0.3 s): the first synced answer whose
//! length fits gives the others [SyncPick::grace_ms] more; never more than [SyncPick::wait_ms] in all.
//!
//! Apple's lyrics, while they are the first source, come before that (user 12-24 "싱크가사 최우선이 애플이어야 하는데 자꾸
//! 리릭플러스부터 잡냐"): its answer for this very recording ([Provider::sure]) is taken at once whatever the others have,
//! line sync too, and it is waited for up to [SyncPick::top_ms]. A song it did not answer for in time is remembered
//! ([SyncPick::top_missed]): it alone is asked again before the song shows the next time ([SyncPick::first_alone]).

use super::trail::{self, Step, What, sync_kind};
use super::{Answer, Later, Provider, Reach, Recent, SongQuery, apple, hold};
use crate::Lyrics;
use crate::ends::fit_ends;
use crate::korean::merge_dual_korean;
use crate::rank::{length_group, rank};
use std::sync::mpsc::channel;
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

pub struct SyncPick {
    pub providers: Vec<Arc<dyn Provider>>,
    pub wait_ms: u64,
    pub grace_ms: u64,
    pub top_ms: u64,
    /// The songs the first source did not answer for ([SyncPick::top_missed]).
    missed: Mutex<Recent<()>>,
    /// Whether those asked for a song answered ([SyncPick::reach]).
    reach: Mutex<Recent<Reach>>,
}

/// What the first source, asked alone, says of a song.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct FirstAnswer {
    /// Its lyrics of this very recording.
    pub lyrics: Option<Lyrics>,
    /// It answered: without [FirstAnswer::lyrics] it has none.
    pub answered: bool,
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

/// The first of [providers] when it is the one that comes before all others.
fn top(providers: &[Arc<dyn Provider>]) -> Option<&Arc<dyn Provider>> {
    providers.first().filter(|p| p.id() == apple::ID)
}

impl SyncPick {
    /// The longest wait for the providers (Q2, my default; was 9 s).
    pub const WAIT_MS: u64 = 6000;
    /// How much longer the others are waited for once a synced answer of the right length came (Q2, my default).
    pub const GRACE_MS: u64 = 1500;
    /// How long the first source is waited for (my default).
    pub const TOP_MS: u64 = 4000;

    pub fn new(providers: Vec<Arc<dyn Provider>>, wait_ms: u64, grace_ms: u64, top_ms: u64) -> SyncPick {
        SyncPick {
            providers,
            wait_ms,
            grace_ms,
            top_ms,
            missed: Mutex::new(Recent::new(64)),
            reach: Mutex::new(Recent::new(64)),
        }
    }

    /// Whether the providers answered at the last [SyncPick::find] for the song [key]: when it found nothing and one did
    /// not, the song may have lyrics yet.
    pub fn reach(&self, key: &str) -> Reach {
        hold(&self.reach).get(key).copied().unwrap_or_default()
    }

    /// The last [SyncPick::find] for the song [key] took another source's lyrics because the first one did not answer.
    pub fn top_missed(&self, key: &str) -> bool {
        hold(&self.missed).get(key).is_some()
    }

    fn set_missed(&self, key: Option<&str>, missed: bool) {
        let Some(key) = key else { return };
        let mut l = hold(&self.missed);
        if missed {
            l.put(key, ());
        } else {
            l.kept.retain(|(k, _)| k != key);
        }
    }

    /// The first source alone, for a song whose lyrics are another's. None: Apple is not the first.
    pub fn first_alone(
        &self,
        q: &SongQuery,
        want_korean: bool,
        ids: Option<&[String]>,
        key: Option<&str>,
    ) -> Option<FirstAnswer> {
        let providers = chosen(&self.providers, ids);
        let top = top(&providers)?;
        let start = Instant::now();
        let (p, asked) = (top.clone(), q.clone());
        let came = Later::start(move || p.lookup(&asked, want_korean)).wait_for(Duration::from_millis(self.top_ms));
        let ms = came.is_some().then(|| start.elapsed().as_millis() as i64);
        let answered = came.is_some() && !top.no_answer(q);
        let sure = came.flatten().flatten().filter(|l| top.sure(q, l));
        let what = match &sure {
            Some(_) => What::Used,
            None if answered => What::None,
            None => What::Timeout,
        };
        let kind = sure.as_ref().map(|l| sync_kind(l).into());
        trail::add(key, step(top.id(), what, kind, ms));
        Some(FirstAnswer {
            answered: answered || sure.is_some(),
            lyrics: sure.map(|l| fit_ends(l, q.duration_ms)),
        })
    }

    /// [ids]: Settings > Lyrics' switched-on providers in the user's order. [key]: the song whose trail is written.
    pub fn find(&self, q: &SongQuery, want_korean: bool, ids: Option<&[String]>, key: Option<&str>) -> Option<Lyrics> {
        let providers = chosen(&self.providers, ids);
        let n = providers.len();
        let start = Instant::now();
        let (tell, told) = channel();
        for (i, p) in providers.iter().enumerate() {
            let (p, q, tell) = (p.clone(), q.clone(), tell.clone());
            Later::start(move || {
                let r = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| p.answer(&q, want_korean)));
                // (nobody waits any more: the song has its lyrics)
                let _ = tell.send((i, r.ok()));
            });
        }
        drop(tell);
        let top = top(&providers);
        let mut got: Vec<Option<Lyrics>> = vec![None; n];
        // when each answered, None: it was not waited for
        let mut ms: Vec<Option<i64>> = vec![None; n];
        let after = |ms: u64| start + Duration::from_millis(ms);
        let last = after(self.wait_ms);
        // the first synced answer of the right length came: until when the others are waited for
        let mut grace: Option<Instant> = None;
        let mut surely = None;
        let mut cut = false;
        let mut reach = Reach::default();
        for left in (0..n).rev() {
            let waiting = top.is_some() && ms[0].is_none();
            let end = match grace {
                Some(g) if waiting => last.min(g.max(after(self.top_ms))),
                Some(g) => last.min(g),
                None => last,
            };
            cut = end < last;
            // (what has come already is taken even when the time is over)
            let wait = end.saturating_duration_since(Instant::now());
            let Ok((i, r)) = told.recv_timeout(wait) else { break };
            ms[i] = Some(start.elapsed().as_millis() as i64);
            // (one that broke off has not answered)
            let silent = Reach {
                answered: false,
                silent: true,
            };
            let r = r.unwrap_or(Answer {
                lyrics: None,
                reach: silent,
            });
            reach.add(r.reach);
            let Some(r) = r.lyrics.filter(|r| !r.lines.is_empty()) else {
                continue;
            };
            let long = r.synced && length_group(r.src_duration_ms, q.duration_ms) != 2;
            let sure = i == 0 && top.is_some_and(|t| t.sure(q, &r));
            got[i] = Some(r);
            if sure {
                (surely, cut) = (Some(i), left > 0);
                break;
            }
            if long {
                grace.get_or_insert_with(|| Instant::now() + Duration::from_millis(self.grace_ms));
            }
        }
        let missed = top.filter(|t| surely.is_none() && (ms[0].is_none() || t.no_answer(q)));
        self.set_missed(key, missed.is_some());
        reach.silent |= ms.iter().any(Option::is_none);
        if let Some(key) = key {
            hold(&self.reach).put(key, reach);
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
                        Some(_) if i == 0 && missed.is_some() => What::Timeout,
                        Some(_) => What::None,
                        None if cut && (i > 0 || missed.is_none()) => What::Cut,
                        None => What::Timeout,
                    };
                    trail::add(key, step(id, what, None, ms[i]));
                }
            }
        }
        let sure = found.iter().position(|(_, at)| surely == Some(*at as usize));
        let best = match sure.or_else(|| rank(&found, q.duration_ms).first().copied()) {
            Some(i) => i,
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
