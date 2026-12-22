//! A YouTube Music song handed to a source that can play it (user 12-11): what to look for there, and which of the
//! answers is the song.

use crate::apart;
use crate::names::{Named, before, norm};
use regex::Regex;
use siren_text::{is_letter_or_digit_unit, re, trim};
use std::sync::LazyLock;

/// What to look for: the song as another source would name it.
#[derive(Clone, Debug, PartialEq)]
pub struct Wanted {
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
}

/// Both lengths known and further apart than this: another recording (a live take, an extended mix).
pub const LENGTH_SLACK_MS: i64 = 15_000;

/// Same title and lengths this close: the same song though the artists are named apart (아이유 / IU).
const NAMED_APART_SLACK_MS: i64 = 3_000;

/// Bracketed tags a video title carries that a song title does not.
static VIDEO_TAG: LazyLock<Regex> = LazyLock::new(|| {
    re(concat!(
        r"(?i)\s*[(\[【]\s*(?:official|lyrics?|audio|m/?v|music video|visuali[sz]er|performance video|special video|",
        r"뮤직\s?비디오|가사|공식)[^)\]】]*[)\]】]"
    ))
});
static TRAILING_MV: LazyLock<Regex> =
    LazyLock::new(|| re(r"(?i)\s+(?:M/?V|MV|Official (?:Music )?Video|Lyric Video)\s*$"));
static DASH: LazyLock<Regex> = LazyLock::new(|| re(r"\s+[-_–—|]\s+"));
static QUOTED: LazyLock<Regex> = LazyLock::new(|| re(r#"(?:^|\s)['‘“"]([^'’”"]{2,})['’”"](?:\s|$)"#));
static SPACES: LazyLock<Regex> = LazyLock::new(|| re(r"\s{2,}"));
static ARTISTS: LazyLock<Regex> = LazyLock::new(|| re(r"\s*[,&;/]\s*"));

/// What to look for, None for a title that holds no song name. A video's title loses its MV tags and "Artist - ".
pub fn wanted(video: bool, title: &str, artist: &str, duration_ms: i64) -> Option<Wanted> {
    let (title, artist) = if video {
        clean_video_title(trim(title), trim(artist))
    } else {
        (trim(title).into(), trim(artist).into())
    };
    if title.is_empty() {
        None
    } else {
        Some(Wanted {
            title,
            artist,
            duration_ms,
        })
    }
}

/// "IU 'Love wins all' MV" / "[MV] IU(아이유) _ Celebrity" / "IVE - LOVE DIVE (Official Video)": the song's own title,
/// and the artist from before the dash when the channel name did not give one that the title starts with.
fn clean_video_title(title: &str, channel: &str) -> (String, String) {
    let t = VIDEO_TAG.replace_all(title, " ");
    let t = TRAILING_MV.replace(&t, "");
    let mut t = trim(&t);
    let mut artist = channel;
    if let Some(dash) = DASH.find(t) {
        let (left, right) = (trim(&t[..dash.start()]), trim(&t[dash.end()..]));
        if !left.is_empty() && !right.is_empty() {
            // the channel is often a label ("starshipTV"): the part before the dash names the artist
            if artist.is_empty() || !loose(left).contains(&loose(artist.split(' ').next().unwrap_or(artist))) {
                artist = left;
            }
            t = right;
        }
    }
    // IU 'Love wins all': the title in quotes, the artist before it (a channel name is often a label's)
    if let Some(m) = QUOTED.captures(t) {
        let start = trim(&t[..m.get(0).map_or(0, |w| w.start())]);
        if !start.is_empty() {
            artist = start;
        }
        t = trim(m.get(1).map_or("", |q| q.as_str()));
    }
    (trim(&SPACES.replace_all(t, " ")).into(), trim(artist).into())
}

fn loose(s: &str) -> String {
    s.to_lowercase()
        .chars()
        .filter(|c| is_letter_or_digit_unit(*c))
        .collect()
}

fn first_artist(artist: &str) -> &str {
    trim(before(artist, &ARTISTS))
}

/// Spotify's search texts, tried in order until one finds the song: the strict form, then "title artist", then the
/// title alone. The looser two are for an artist Spotify names otherwise (아이유 / IU), whose song the strict form misses.
pub fn spotify_queries(w: &Wanted) -> Vec<String> {
    let mut out = vec![format!("track:\"{}\" artist:\"{}\"", w.title, first_artist(&w.artist))];
    for q in [apple_term(w), trim(&w.title).into()] {
        if !out.contains(&q) {
            out.push(q);
        }
    }
    out
}

/// Apple Music's catalogue search term.
pub fn apple_term(w: &Wanted) -> String {
    trim(&format!("{} {}", w.title, first_artist(&w.artist))).into()
}

/// A song another source has.
#[derive(Clone, Debug)]
pub struct Candidate {
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
}

/// The first of [found] that is [w]: the same title and artist, and lengths within [LENGTH_SLACK_MS] when both are known.
pub fn pick(w: &Wanted, found: &[Candidate]) -> Option<usize> {
    let named = Named::new(&w.title, &w.artist);
    found
        .iter()
        .position(|c| !apart(w.duration_ms, c.duration_ms, LENGTH_SLACK_MS) && named.is(&c.title, &c.artist))
}

/// [pick], else the first of the same title whose length is known and nearly the same: a song whose artist another
/// source spells otherwise. An unknown length is not taken on the title alone.
pub fn pick_allowing_named_apart(w: &Wanted, found: &[Candidate]) -> Option<usize> {
    let title = norm(&w.title);
    let known = |ms: i64| ms > 0;
    pick(w, found).or_else(|| {
        found.iter().position(|c| {
            known(w.duration_ms)
                && known(c.duration_ms)
                && !apart(w.duration_ms, c.duration_ms, NAMED_APART_SLACK_MS)
                && !title.is_empty()
                && norm(&c.title) == title
        })
    })
}
