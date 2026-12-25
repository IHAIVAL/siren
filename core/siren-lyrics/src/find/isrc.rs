//! A song's ISRC for Apple Music's lyrics (2.0.0 b68 item 8, plan L1; user 12-07 23:58 KST "ㅇㅇ", with the new host
//! api.deezer.com): what the app has at hand comes first ([super::apple]); else Deezer's public search (no key, no
//! sign-in; only the title and the artist are sent). A hit is this recording when its artist matches, its length is
//! within [LENGTH_MS] of the track's and its title is the track's or that title in another script (the lyrics server and
//! Deezer keep some Japanese songs under romanized titles, "hanauranai" for 花占い): a title that can be compared and
//! differs is another song of theirs (12-25). The Spotify developer API is never asked.
//!
//! What was found is kept per song ([crate::memory]); "Deezer answered, nothing fits" for three days. A request that failed
//! (no answer, an error answer) is not kept.

use super::{Clock, Http, SongQuery, enc, hold, only_on};
use crate::memory::{Isrcs, NO_ISRC};
use crate::song::{same_artist, titled, version_mismatch, whole_title, written_otherwise};
use siren_text::json::{self, Value};
use std::path::PathBuf;
use std::sync::{Arc, Mutex};

pub const HOST: &str = "api.deezer.com";
const API: &str = "https://api.deezer.com";
const TIMEOUT_MS: u32 = 4000;
/// The length a hit may differ from the track's (L1: 2 s).
const LENGTH_MS: i64 = 2000;
const LIMIT: u32 = 15;

/// [Got::why] when Deezer did not answer.
pub const NO_ANSWER: &str = "deezer: no answer";

/// Where an ISRC came from, for the self-test line (L6).
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum From {
    Kept,
    Saved,
    Deezer,
    None,
}

impl From {
    pub fn word(self) -> &'static str {
        match self {
            From::Kept => "kept",
            From::Saved => "saved",
            From::Deezer => "deezer",
            From::None => "none",
        }
    }
}

/// [isrc] None: none, and [why]: what Deezer's answer came to ("no answer", "no artist + length match").
#[derive(Clone, Debug, PartialEq)]
pub struct Got {
    pub isrc: Option<String>,
    pub from: From,
    pub why: String,
}

impl Got {
    pub fn none(why: &str) -> Got {
        Got {
            isrc: None,
            from: From::None,
            why: why.into(),
        }
    }

    pub fn of(isrc: String, from: From) -> Got {
        Got {
            isrc: Some(isrc),
            from,
            why: String::new(),
        }
    }
}

pub struct IsrcFind {
    http: Arc<dyn Http>,
    kept: Mutex<Isrcs>,
    now: Clock,
}

/// [url]'s answer, when it is JSON and no error.
fn ask(http: &dyn Http, url: &str) -> Option<Value> {
    if !only_on(url, &[HOST]) {
        return None;
    }
    let o = json::object(&http.get(url, &[], TIMEOUT_MS)?).ok()?;
    (!o.has("error")).then_some(o)
}

impl IsrcFind {
    pub fn open(http: Arc<dyn Http>, path: Option<PathBuf>, most: usize, now: Clock) -> IsrcFind {
        let kept = Mutex::new(Isrcs::open(path, most));
        IsrcFind { http, kept, now }
    }

    /// What is kept for the song: its ISRC, [NO_ISRC] for Deezer's recent "nothing fits", None for nothing kept.
    pub fn saved(&self, key: &str) -> Option<String> {
        hold(&self.kept).get(key, (self.now)())
    }

    fn save(&self, key: &str, isrc: &str) {
        if !key.is_empty() {
            hold(&self.kept).put(key, isrc, (self.now)());
        }
    }

    /// What is kept for the song goes: the next lookup searches again ("다시 찾기").
    pub fn forget(&self, key: &str) {
        hold(&self.kept).forget(key);
    }

    fn search(&self, words: &str) -> Option<Value> {
        ask(&*self.http, &format!("{API}/search?limit={LIMIT}&q={}", enc(words)))
    }

    /// The song's ISRC: kept, else Deezer's search.
    pub fn find(&self, q: &SongQuery) -> Got {
        match (!q.key.is_empty()).then(|| self.saved(&q.key)).flatten() {
            Some(n) if n == NO_ISRC => return Got::none("deezer: nothing fits (kept)"),
            Some(isrc) => return Got::of(isrc, From::Saved),
            None => {}
        }
        let (artist, title) = (q.primary(), q.clean());
        if artist.is_empty() || title.is_empty() {
            return Got::none("no title or artist");
        }
        let Some(o) = self.search(&format!("{artist} {title}")) else {
            return Got::none(NO_ANSWER);
        };
        // (b84, user 12-12 "곡코드로 찾는다메", 세계의 비밀 / 융해싱크 / 주름맞추기: Spotify gives some Japanese songs Korean or
        // romanized titles, so the search by title finds nothing; then the artist's recordings of this length: Deezer's own
        // artist and length filter)
        let mut hit = pick(&o, q);
        if hit.is_none() && q.duration_ms > 0 {
            let Some(o) = self.search(&by_length(artist, q.duration_ms)) else {
                return Got::none(NO_ANSWER);
            };
            hit = by_length_pick(&o, q);
        }
        let Some(h) = hit else {
            self.save(&q.key, NO_ISRC);
            return Got::none("deezer: no artist + length match");
        };
        let own = h.isrc.as_deref().and_then(super::apple::isrc);
        let asked =
            || ask(&*self.http, &format!("{API}/track/{}", h.id)).and_then(|o| super::apple::isrc(&o.text("isrc")));
        let Some(isrc) = own.or_else(asked) else {
            return Got::none("deezer: hit without isrc");
        };
        self.save(&q.key, &isrc);
        Got::of(isrc, From::Deezer)
    }
}

/// One search item.
#[derive(Clone, Debug, PartialEq)]
pub struct DeezerHit {
    pub id: i64,
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
    pub isrc: Option<String>,
}

impl DeezerHit {
    fn by(&self, artist: &str) -> bool {
        self.artist.split(", ").any(|a| same_artist(artist, a))
    }

    fn off(&self, q: &SongQuery) -> i64 {
        (self.duration_ms - q.duration_ms).abs()
    }

    /// 0 its title is one of [titles], 1 it holds one (or is held), 2 it may be one in another script; None: another song's.
    fn title(&self, titles: &[String]) -> Option<i32> {
        if titles.iter().any(|t| whole_title(t, &self.title)) {
            Some(0)
        } else if titled(titles, &self.title) {
            Some(1)
        } else {
            let other = titles.iter().all(|t| written_otherwise(t, &self.title));
            other.then_some(2)
        }
    }
}

/// What the song is called: its title, and the one in its own script when it is known.
fn titles(q: &SongQuery) -> Vec<String> {
    std::iter::once(q.clean()).chain(q.alt.clone()).collect()
}

pub fn hits(o: &Value) -> Vec<DeezerHit> {
    let one = |x: &Value| {
        let mut artists: Vec<String> = x.child("artist").map(|a| a.text("name")).into_iter().collect();
        for c in x
            .array("contributors")
            .unwrap_or_default()
            .iter()
            .filter(|c| c.is_object())
        {
            let name = c.text("name");
            if !artists.contains(&name) {
                artists.push(name);
            }
        }
        DeezerHit {
            id: x.long("id", 0),
            title: x.text("title"),
            artist: artists.join(", "),
            duration_ms: x.long("duration", 0).wrapping_mul(1000),
            isrc: Some(x.text("isrc")).filter(|i| !i.is_empty()),
        }
    };
    let l = o.array("data").unwrap_or_default();
    l.iter().filter(|x| x.is_object()).map(one).collect()
}

/// Deezer's search for [artist]'s recordings within [LENGTH_MS] of [duration_ms] (its `artist:` and `dur_min`/`dur_max`
/// filters, seconds).
pub fn by_length(artist: &str, duration_ms: i64) -> String {
    let lo = ((duration_ms - LENGTH_MS) / 1000).max(0);
    let hi = (duration_ms + LENGTH_MS + 999) / 1000;
    format!("artist:\"{}\" dur_min:{lo} dur_max:{hi}", artist.replace('"', ""))
}

/// From the artist-and-length search (b84): the one recording whose length is nearest the track's, a matching title first;
/// none when two are about as near (within a second of each other: which is this song can't be told without the title).
pub fn by_length_pick(o: &Value, q: &SongQuery) -> Option<DeezerHit> {
    let titles = titles(q);
    let mut l = hits(o);
    l.retain(|h| {
        h.by(q.primary()) && !version_mismatch(&q.title, &h.title) && h.duration_ms > 0 && h.off(q) <= LENGTH_MS
    });
    let surest = l.iter().filter_map(|h| h.title(&titles)).min()?;
    l.retain(|h| h.title(&titles) == Some(surest));
    l.sort_by_key(|h| h.off(q));
    let first = l.first()?;
    let others = l[1..].iter().any(|h| h.isrc != first.isrc || h.id != first.id);
    (!others || l[1].off(q) - first.off(q) >= 1000).then(|| first.clone())
}

/// The hit that is this recording: the artist matches, the length is within [LENGTH_MS] and the title is the track's or
/// may be it in another script (a track of unknown length: the title must match); not a live / karaoke / cover version; a
/// matching title first, then Deezer's own order.
pub fn pick(o: &Value, q: &SongQuery) -> Option<DeezerHit> {
    let titles = titles(q);
    let how = |h: &DeezerHit| {
        let title = h.title(&titles)?;
        let long = q.duration_ms > 0 && h.duration_ms > 0 && h.off(q) <= LENGTH_MS;
        let fits =
            h.by(q.primary()) && !version_mismatch(&q.title, &h.title) && (long || q.duration_ms <= 0 && title < 2);
        fits.then_some(title)
    };
    let l = hits(o).into_iter().filter_map(|h| Some((how(&h)?, h)));
    l.min_by_key(|(title, _)| *title).map(|(_, h)| h)
}
