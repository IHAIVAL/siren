//! Which synced lyrics a song gets (user 12-05):
//!  1. the lyrics' recording is as long as the track (within [LENGTH_OK_MS]); far off goes to the back,
//!  2. word sync before line sync,
//!  3. the first sung line starts closest to where the vocals start,
//!  4. source order.
//!
//! Nobody tells the app where the vocals start, so rule 3 takes the candidates' own answer: the median of their first
//! sung lines. Starts within [START_TIE_MS] of each other count as the same, so rule 4 decides between them. Foreign
//! lyrics with Korean lines in the originals' places come last of all ("Cry Baby"); plain lyrics are not ranked.

use crate::Lyrics;
use crate::korean::mixed_korean;
use crate::song::{among, clean_title, primary_artist, same_title, scripts, unrelated, version_mismatch};
use siren_text::{take, trim};

const LENGTH_OK_MS: i64 = 3_000;
const START_TIE_MS: i64 = 500;

/// The places in [found] (each with its source's place in the order), best first; unsynced ones are left out.
pub fn rank(found: &[(Lyrics, i32)], track_ms: i64) -> Vec<usize> {
    let mut synced: Vec<(usize, i64)> = found
        .iter()
        .enumerate()
        .filter(|(_, (l, _))| l.synced && !l.lines.is_empty())
        .map(|(i, (l, _))| (i, l.first_start_ms()))
        .collect();
    let mut starts: Vec<i64> = synced.iter().map(|(_, s)| *s).filter(|s| *s >= 0).collect();
    starts.sort();
    let vocals = starts.get(starts.len() / 2).copied();
    synced.sort_by_cached_key(|(i, start)| {
        let (l, order) = &found[*i];
        let off = vocals
            .filter(|_| *start >= 0)
            .map_or(i64::MAX, |v| (start - v).abs() / START_TIE_MS);
        (
            mixed_korean(l),
            length_group(l.src_duration_ms, track_ms),
            !l.word_synced(),
            off,
            *order,
        )
    });
    synced.into_iter().map(|(i, _)| i).collect()
}

/// 0 as long as the track, 1 unknown, 2 far off.
pub fn length_group(src_ms: i64, track_ms: i64) -> i32 {
    if track_ms <= 0 || src_ms <= 0 {
        1
    } else if (src_ms - track_ms).abs() <= LENGTH_OK_MS {
        0
    } else {
        2
    }
}

// ---- Apple Music's lyrics file by a search (2.0.0 b68 item 8)

const LENGTH_MS: i64 = 3_000;
/// How far a search answer's own length may be off and the hit still be read: the file's own length decides ([file_fits]).
const SEARCH_LENGTH_MS: i64 = 10_000;

/// The song looked for. [alt]: its title in its own script when it is known.
#[derive(Clone, Debug)]
pub struct Query {
    pub artist: String,
    pub title: String,
    pub alt: Option<String>,
    pub duration_ms: i64,
}

/// One search hit.
#[derive(Clone, Debug)]
pub struct Hit {
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
    pub word: bool,
}

/// A search hit worth reading: its place, and whether its title is the track's written in Latin letters.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Ranked {
    pub index: usize,
    pub romanized: bool,
}

/// The hits that may be this track, best first: the title matches, or it is in Latin letters while the track's is not
/// (the server keeps some Japanese songs under romanized titles: "hanauranai") with the artist matching; the search
/// answer's length within [SEARCH_LENGTH_MS]; never a live / cover / karaoke version; another artist only with the exact
/// title and a length within [LENGTH_MS] (a cover, as before). And why each hit not taken was left out, as the self test
/// shows it ("Micah Blue: artist"), at most 4.
pub fn apple_hits(hits: &[Hit], q: &Query) -> (Vec<Ranked>, Vec<String>) {
    let clean = clean_title(trim(&q.title));
    let artist = primary_artist(&q.artist);
    let mut ranked = Vec::new();
    let mut dropped = Vec::new();
    for (i, h) in hits.iter().enumerate() {
        let off = if q.duration_ms > 0 && h.duration_ms > 0 {
            Some((h.duration_ms - q.duration_ms).abs())
        } else {
            None
        };
        match judge(h, q, &clean, artist, off) {
            Ok(romanized) => {
                let cost = if romanized { 10_000 } else { 0 }
                    + off.unwrap_or(0)
                    + if h.word { 0 } else { 500 }
                    + i as i64 * 50;
                ranked.push((cost, Ranked { index: i, romanized }));
            }
            Err(why) => dropped.push(format!("\"{}\" {why}", take(&h.title, 24))),
        }
    }
    ranked.sort_by_key(|(cost, _)| *cost);
    dropped.truncate(4);
    (ranked.into_iter().map(|(_, r)| r).collect(), dropped)
}

/// Whether a hit that may be the track is by its romanized title, or why it is not the track.
fn judge(h: &Hit, q: &Query, clean: &str, artist: &str, off: Option<i64>) -> Result<bool, String> {
    if version_mismatch(&q.title, &h.title) {
        return Err("version".into());
    }
    if off.is_some_and(|o| o > SEARCH_LENGTH_MS) {
        return Err(format!("length {}s", h.duration_ms / 1_000));
    }
    if same_title(clean, &h.title) || q.alt.as_ref().is_some_and(|alt| same_title(alt, &h.title)) {
        let close = off.is_some_and(|o| o <= LENGTH_MS);
        return if unrelated(artist, clean, &h.title, &h.artist, close) {
            Err("artist".into())
        } else {
            Ok(false)
        };
    }
    let latin = 1;
    if scripts(clean) & !latin == 0 || scripts(&h.title) != latin {
        Err("title".into())
    } else if among(artist, &h.artist) {
        Ok(true)
    } else {
        Err("artist".into())
    }
}

/// The fetched file is this recording: its own length within [LENGTH_MS] of the track's; a file without one is judged by
/// the search answer's length, and a romanized title needs the file's length.
pub fn file_fits(file_ms: i64, hit_ms: i64, romanized: bool, track_ms: i64) -> bool {
    let fits = |ms: i64| (ms - track_ms).abs() <= LENGTH_MS;
    if track_ms <= 0 {
        !romanized
    } else if file_ms > 0 {
        fits(file_ms)
    } else {
        !romanized && (hit_ms <= 0 || fits(hit_ms))
    }
}
