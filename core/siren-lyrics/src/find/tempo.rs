//! A song's tempo (old TrackBpm.kt, user 2026-12-02 "가운데 비트레이트 정보에 bpm 추가"), for the quality line and for lyrics
//! timed to another recording.
//!
//! Songs on the device: the file's own tag ([tag]). Others: Deezer's public catalogue (no key, no account), by the song's
//! ISRC when it is at hand, else by artist and title with the length within 3 s. Deezer has no tempo for many songs (it
//! answers 0): those have none here. Nothing about the listener is sent, only the song's ISRC or name. Tempos and misses
//! are kept, misses for 7 days.

use super::isrc::HOST;
use super::{Http, enc, hold, only_on};
use crate::song::{clean_title, norm, primary_artist, same_artist};
use siren_store::Kept;
use siren_text::is_blank;
use siren_text::json::{self, Value};
use std::collections::BTreeMap;
use std::path::PathBuf;
use std::sync::{Arc, Mutex};

const API: &str = "https://api.deezer.com";
const TIMEOUT_MS: u32 = 6000;
const MISS_MS: i64 = 7 * 24 * 3600 * 1000;
/// The length a hit may differ from the song's.
const LENGTH_MS: i64 = 3000;

pub struct Tempos {
    http: Arc<dyn Http>,
    kept: Mutex<File>,
}

struct File {
    file: Option<Kept>,
    /// Beats a minute (0: a miss), and when that was found.
    known: BTreeMap<String, (f32, i64)>,
}

impl File {
    fn put(&mut self, key: &str, bpm: f32, now: i64) {
        self.known.insert(key.into(), (bpm, now));
        let Some(file) = &mut self.file else { return };
        let line = |(bpm, at): &(f32, i64)| Value::Array(vec![Value::Double(f64::from(*bpm)), Value::from(*at)]);
        let all = self.known.iter().map(|(k, v)| (k.clone(), line(v))).collect();
        // (not written: what is found next writes it again)
        let _ = file.write(&Value::Object(all).written());
    }
}

impl Tempos {
    pub fn open(http: Arc<dyn Http>, path: Option<PathBuf>) -> Tempos {
        let mut file = path.map(Kept::object);
        let all = file.as_mut().and_then(Kept::read);
        let of = |v: &Value| Some((v.items().first()?.as_double()? as f32, v.items().get(1)?.as_long()?));
        let known = all.iter().flat_map(Value::entries);
        let known = known.filter_map(|(k, v)| Some((k.clone(), of(v)?))).collect();
        Tempos {
            http,
            kept: Mutex::new(File { file, known }),
        }
    }

    /// The tempo known of [key]; 0: it was looked for lately and there is none; None: to be looked for.
    pub fn known(&self, key: &str, now: i64) -> Option<f32> {
        match hold(&self.kept).known.get(key) {
            Some((bpm, _)) if *bpm > 0.0 => Some(*bpm),
            Some((_, at)) if now.wrapping_sub(*at) < MISS_MS => Some(0.0),
            _ => None,
        }
    }

    /// The tempo in an on-device song's file ([head]: its start), kept; 0 when it has none.
    pub fn of_file(&self, key: &str, head: &[u8], now: i64) -> f32 {
        let bpm = tag(head);
        hold(&self.kept).put(key, bpm, now);
        bpm
    }

    /// Deezer's tempo of a song, kept; 0 when it has none.
    pub fn find(&self, key: &str, isrc: Option<&str>, artist: &str, title: &str, duration_ms: i64, now: i64) -> f32 {
        let bpm = self.deezer(isrc, artist, title, duration_ms).unwrap_or(0.0);
        hold(&self.kept).put(key, bpm, now);
        bpm
    }

    /// The tempo of another recording of a song (the one a lyric version was timed to): 0 when none.
    pub fn of_version(&self, artist: &str, title: &str, duration_ms: i64, now: i64) -> f32 {
        if is_blank(artist) || is_blank(title) || duration_ms <= 0 {
            return 0.0;
        }
        let key = format!("v:{}|{}|{}", norm(artist), norm(title), duration_ms / 1000);
        self.known(&key, now)
            .unwrap_or_else(|| self.find(&key, None, artist, title, duration_ms, now))
    }

    fn ask(&self, rest: &str) -> Option<String> {
        let url = format!("{API}/{rest}");
        only_on(&url, &[HOST]).then(|| self.http.get(&url, &[], TIMEOUT_MS))?
    }

    /// None: no answer that says it.
    fn deezer(&self, isrc: Option<&str>, artist: &str, title: &str, duration_ms: i64) -> Option<f32> {
        let tempo = |o: &Value| (o.double("bpm", 0.0) as f32).max(0.0);
        let isrc = isrc.filter(|i| i.len() == 12 && i.bytes().all(|b| b.is_ascii_alphanumeric()));
        let by_isrc = isrc.and_then(|i| self.ask(&format!("track/isrc:{}", i.to_uppercase())));
        if let Some(o) = by_isrc.and_then(|b| json::object(&b).ok()).filter(|o| !o.has("error")) {
            return Some(tempo(&o));
        }
        let (artist, title) = (primary_artist(artist), clean_title(title));
        if artist.is_empty() || title.is_empty() {
            return None;
        }
        let found = |words: String, limit: u32| {
            let o = self.ask(&format!("search?limit={limit}&q={}", enc(&words)))?;
            json::object(&o).ok()
        };
        // (the field search wants Deezer's exact spelling; a plain search finds romanised or differently written titles)
        let by_name = found(format!("artist:\"{artist}\" track:\"{title}\""), 15)?;
        let id = pick(&by_name, artist, duration_ms)
            .or_else(|| pick(&found(format!("{artist} {title}"), 25)?, artist, duration_ms))?;
        Some(tempo(&json::object(&self.ask(&format!("track/{id}"))?).ok()?))
    }
}

/// Of a Deezer search answer, the song by [artist] whose length is closest to [duration_ms].
pub fn pick(o: &Value, artist: &str, duration_ms: i64) -> Option<i64> {
    let mut best = None;
    let mut best_off = i64::MAX;
    for d in o.array("data")?.iter().filter(|d| d.is_object()) {
        let name = d.child("artist").map(|a| a.text("name")).unwrap_or_default();
        if !same_artist(artist, &name) {
            continue;
        }
        let length = d.long("duration", 0).wrapping_mul(1000);
        let off = length.wrapping_sub(duration_ms).wrapping_abs();
        if length <= 0 || duration_ms <= 0 || off > LENGTH_MS || off >= best_off {
            continue;
        }
        best_off = off;
        best = Some(d.long("id", 0)).filter(|id| *id > 0);
    }
    best
}

/// The tempo written in a file's tags ([bytes]: its start), or 0.
pub fn tag(bytes: &[u8]) -> f32 {
    id3(bytes)
        .or_else(|| vorbis(bytes))
        .or_else(|| mp4(bytes))
        .unwrap_or(0.0)
}

/// Where [name] stands in [b], one after the other.
fn places<'a>(b: &'a [u8], name: &'static [u8; 4]) -> impl Iterator<Item = &'a [u8]> {
    let mut at = 0;
    std::iter::from_fn(move || {
        at += b.get(at..)?.windows(4).position(|w| w == name)?;
        let here = &b[at..];
        at += 4;
        Some(here)
    })
}

/// ID3v2: "TBPM", size (4), flags (2), text encoding (1), the number (Latin-1 or UTF-16).
fn id3(b: &[u8]) -> Option<f32> {
    places(b, b"TBPM").find_map(|t| {
        let size = i32::from_be_bytes(t.get(4..8)?.try_into().ok()?);
        if !(2..=64).contains(&size) {
            return None;
        }
        number(t.get(11..10 + size as usize)?)
    })
}

/// A Vorbis comment (FLAC, Ogg): BPM=128 or TEMPO=128. Only the first one is read.
fn vorbis(b: &[u8]) -> Option<f32> {
    let digits = |b: &[u8]| b.iter().take_while(|c| c.is_ascii_digit()).count();
    let at = |i: usize| {
        if i > 0 && (b[i - 1].is_ascii_alphabetic() || b[i - 1] == b'_') {
            return None;
        }
        let named = |name: &[u8]| {
            let (start, rest) = b[i..].split_at_checked(name.len())?;
            start.eq_ignore_ascii_case(name).then_some(rest)
        };
        let value = named(b"BPM=").or_else(|| named(b"TEMPO="))?;
        let whole = digits(value).min(3);
        if whole < 2 {
            return None;
        }
        let part = match value.get(whole) {
            Some(b'.' | b',') => digits(&value[whole + 1..]),
            _ => 0,
        };
        Some(&value[..if part > 0 { whole + 1 + part } else { whole }])
    };
    number((0..b.len()).find_map(at)?)
}

/// MP4: a "tmpo" atom, its "data" atom: type (4), locale (4), a 16-bit number.
fn mp4(b: &[u8]) -> Option<f32> {
    places(b, b"tmpo").find_map(|t| {
        let n = u16::from_be_bytes(t.get(20..22)?.try_into().ok()?);
        (&t[8..12] == b"data" && (30..=300).contains(&n)).then_some(f32::from(n))
    })
}

fn number(b: &[u8]) -> Option<f32> {
    let digits = b.iter().filter(|c| c.is_ascii_digit() || matches!(c, b'.' | b','));
    let s: String = digits.map(|c| if *c == b',' { '.' } else { char::from(*c) }).collect();
    s.parse().ok().filter(|n| (30.0..=300.0).contains(n))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_same_artist_nearest_in_length() {
        let o = json::object(
            r#"{"data":[
            {"id":1,"title":"Made Up Song (Live)","duration":262,"artist":{"name":"Some Band"}},
            {"id":2,"title":"Made Up Song","duration":201,"artist":{"name":"Some Band"}},
            {"id":3,"title":"Made Up Song","duration":200,"artist":{"name":"Other Singer"}},
            {"id":4,"title":"Made Up Song","duration":199,"artist":{"name":"Some Band"}}
        ]}"#,
        )
        .unwrap();
        assert_eq!(pick(&o, "Some Band", 199_400), Some(4));
        assert_eq!(pick(&o, "Some Band", 260_500), Some(1));
        assert_eq!(pick(&o, "Some Band", 230_000), None);
    }

    #[test]
    fn deezer_only() {
        assert!(!only_on("https://evil.example/api.deezer.com/", &[HOST]));
        assert!(!only_on("http://api.deezer.com/track/1", &[HOST]));
    }
}
