//! What each lyrics source answered for a song in this run (0.0.7 feedback 12, "가사출처 자세히"), shown under "자세히 보기"
//! in the lyrics source sheet. Kept in memory for the last [KEEP] songs.

use super::{Recent, hold};
use crate::Lyrics;
use siren_text::web::Uri;
use std::sync::Mutex;

const KEEP: usize = 16;

#[derive(Clone, Copy, Debug, PartialEq)]
pub enum What {
    /// Its answer is what the song shows.
    Used,
    /// It had lyrics, another source's were better.
    Other,
    None,
    Timeout,
    /// It found nothing for this song lately and was not asked ([super::misses]).
    Skipped,
    /// Not waited for: another source's answer settled it first (2.0.0 b68 Q2).
    Cut,
}

#[derive(Clone, Debug, PartialEq)]
pub struct Step {
    /// The provider's id (as in Settings > Lyrics).
    pub source: String,
    pub what: What,
    /// "word" / "line" / "plain" sync, a web page's site, or why there was nothing.
    pub detail: Option<String>,
    /// How long it took (−1 unknown).
    pub ms: i64,
}

static STEPS: Mutex<Recent<Vec<Step>>> = Mutex::new(Recent::new(KEEP));

/// A new lookup of the song [key] starts: what was kept for it goes.
pub fn begin(key: &str) {
    hold(&STEPS).put(key, Vec::new());
}

pub fn add(key: Option<&str>, s: Step) {
    let Some(key) = key else { return };
    let mut l = hold(&STEPS);
    match l.get(key) {
        Some(steps) => steps.push(s),
        None => l.put(key, vec![s]),
    }
}

/// [source]'s last answer becomes the one the song shows (the best of several that covered too little).
pub fn mark(key: &str, source: &str) {
    let mut l = hold(&STEPS);
    let mut steps = l.get(key).into_iter().flatten();
    if let Some(s) = steps.rfind(|s| s.source == source && s.what == What::Other) {
        s.what = What::Used;
    }
}

pub fn of(key: &str) -> Option<Vec<Step>> {
    hold(&STEPS).get(key).cloned()
}

/// Per source of [ids], over the songs kept (b84, user 12-12 "싱크 출처 제거해도 되는걸 찾아"): how often its answer was
/// shown, how often it answered but another's was better, found nothing, or was not waited for. One line each.
pub fn tally(ids: &[String]) -> String {
    let l = hold(&STEPS);
    let songs: Vec<&Vec<Step>> = l
        .values()
        .filter(|l| l.iter().any(|s| ids.contains(&s.source)))
        .collect();
    if songs.is_empty() {
        return String::new();
    }
    let line = |id: &String| {
        let last = |l: &&Vec<Step>| l.iter().rfind(|s| s.source == *id).map(|s| s.what);
        let n = |w: What| songs.iter().filter(|l| last(l) == Some(w)).count();
        format!(
            "{id}: shown {}, answered {}, nothing {}, not waited for {}, skipped {} (of {} songs)",
            n(What::Used),
            n(What::Used) + n(What::Other),
            n(What::None),
            n(What::Cut) + n(What::Timeout),
            n(What::Skipped),
            songs.len()
        )
    };
    ids.iter().map(line).collect::<Vec<_>>().join("\n")
}

/// A synced provider's answer in a word: word sync, line sync, or plain lyrics.
pub fn sync_kind(l: &Lyrics) -> &'static str {
    match (l.word_synced(), l.synced) {
        (true, _) => "word",
        (_, true) => "line",
        _ => "plain",
    }
}

/// A page's site for the sheet: its host and, on a blog host, the blog's own name ("blog.naver.com/someone").
pub fn site(url: &str) -> Option<String> {
    let u = Uri::parse(url)?;
    let host = u.host_lowercase()?;
    let host = host.strip_prefix("www.").unwrap_or(&host);
    let host = host.strip_prefix("m.").unwrap_or(host);
    let first = u
        .raw_path
        .unwrap_or_default()
        .trim_matches('/')
        .split('/')
        .next()
        .unwrap_or_default();
    Some(if host == "blog.naver.com" && !first.is_empty() {
        format!("{host}/{first}")
    } else {
        host.to_string()
    })
}
