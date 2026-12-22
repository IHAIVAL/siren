//! Looking up a song's title in its own script when Spotify gives it in Latin letters (user 12-01: "ado의 ibara면 등록명은
//! 일본어라 못읽거든? 이거 좀 어케 해봐"): Genius's "原題 (Romanized)", else a song by the same artist in NetEase or QQ Music
//! ([crate::song]). What was found is kept in [crate::memory].

use super::genius::Genius;
use super::{LyricsCand, Provider, SongQuery, hold};
use crate::memory::Titles;
use crate::song::{Found, GeniusHit, is_latin_only, own_title, own_title_in_genius};
use std::sync::Mutex;

/// A title found, and the source that knew it.
#[derive(Clone, Debug, PartialEq)]
struct Title {
    title: String,
    source: &'static str,
}

/// A source did not answer: that is not "none".
struct NoAnswer;

/// Where titles are asked, in this order.
#[derive(Clone, Copy, Default)]
pub struct Sources<'a> {
    pub genius: Option<&'a Genius>,
    pub netease: Option<&'a dyn Provider>,
    pub qq: Option<&'a dyn Provider>,
}

/// Looks the title of [q] up and remembers the answer in [kept]; a remembered answer is given without asking again. None:
/// nothing matched, or the title is not a Latin one. [log] is told what was done.
pub fn resolve(kept: &Mutex<Titles>, q: &SongQuery, now: i64, from: Sources, log: &mut String) -> Option<String> {
    if q.key.is_empty() {
        return None;
    }
    if let Some(t) = hold(kept).get(&q.key, now) {
        return Some(t).filter(|t| !t.is_empty());
    }
    let clean = q.clean();
    if !is_latin_only(&clean) {
        return None;
    }
    let Ok(found) = find(q, &clean, from) else {
        *log += "title lookup: no answer\n";
        return None;
    };
    let (title, source) = match &found {
        Some(t) => (Some(&*t.title), t.source),
        None => (None, ""),
    };
    hold(kept).put(&q.key, title, source, now);
    *log += &match title {
        Some(t) => format!("title: {clean} → {t} ({source})\n"),
        None => format!("title: {clean} → not found\n"),
    };
    found.map(|t| t.title)
}

fn find(q: &SongQuery, clean: &str, from: Sources) -> Result<Option<Title>, NoAnswer> {
    let artist = q.primary();
    let words = format!("{artist} {clean}");
    if let Some(g) = from.genius {
        let hits: Vec<GeniusHit> = g
            .search(&words)
            .into_iter()
            .map(|s| GeniusHit {
                title: s.title,
                artists: s.artists,
                translation: s.translation,
            })
            .collect();
        if let Some(title) = own_title_in_genius(artist, clean, &hits) {
            return Ok(Some(Title {
                title,
                source: "Genius",
            }));
        }
    }
    for (p, source) in [(from.netease, "NetEase"), (from.qq, "QQ Music")] {
        let Some(p) = p else { continue };
        let found: Vec<Found> = p
            .candidates(&words, None)
            .ok_or(NoAnswer)?
            .into_iter()
            .map(song)
            .collect();
        if let Some(title) = own_title(clean, artist, q.duration_ms, &found) {
            return Ok(Some(Title { title, source }));
        }
    }
    Ok(None)
}

fn song(c: LyricsCand) -> Found {
    Found {
        title: c.title,
        artist: c.artist,
        duration_ms: c.duration_ms,
    }
}
