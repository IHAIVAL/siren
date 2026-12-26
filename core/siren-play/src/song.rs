//! A song this device's own player plays, and how the queue is kept across a restart.

use crate::state::Track;
use siren_text::json::{Object, Value, read};
use std::collections::{HashMap, HashSet};
use std::sync::Arc;

/// A file, a YouTube Music song from its stream, or a file on one of the user's music servers.
#[derive(Debug, Clone, PartialEq, Eq, Default)]
pub struct PhoneSong {
    /// MediaStore's number; 0 for the other two.
    pub id: i64,
    pub uri: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub album_id: i64,
    pub duration_ms: i64,
    pub added: i64,
    pub disc: i32,
    pub track_no: i32,
    pub album_key: String,
    pub album_group: Option<String>,
    pub art: String,
    /// The video id of a YouTube Music song, with its album's and first artist's pages ("" unknown).
    pub ytm: Option<String>,
    pub ytm_album: String,
    pub ytm_artist: String,
    /// "<server id>.<key>" of a file on a music server, "link.<device>.<id there>" of one on another of the user's devices.
    pub net: Option<String>,
}

pub fn some(s: &str) -> Option<String> {
    (!s.is_empty()).then(|| s.to_owned())
}

impl PhoneSong {
    /// Its file is on another of the user's devices.
    pub fn is_lent(&self) -> bool {
        self.net.as_deref().is_some_and(|n| n.starts_with("link."))
    }

    pub fn of_ytm(id: &str, title: String, artist: String, album: String, duration_ms: i64, art: String) -> Self {
        Self {
            uri: format!("ytm:{id}"),
            title,
            artist,
            album,
            duration_ms,
            art,
            ytm: Some(id.to_owned()),
            ..Self::default()
        }
    }

    pub fn track_id(&self) -> String {
        match (&self.ytm, &self.net) {
            (Some(v), _) => format!("ytm:{v}"),
            (_, Some(n)) => format!("local:net.{n}"),
            _ => format!("local:{}", self.id),
        }
    }

    /// Played from a stream or over the network, not from a file here: its video id, or its server and key.
    pub fn stream(&self) -> Option<&String> {
        self.ytm.as_ref().or(self.net.as_ref())
    }

    pub fn track(&self) -> Track {
        Track {
            id: self.track_id(),
            title: self.title.clone(),
            artist: self.artist.clone(),
            album: self.album_group.as_ref().unwrap_or(&self.album).clone(),
            duration_ms: self.duration_ms,
            art: some(&self.art),
            liked: false,
            album_id: self.ytm_album.clone(),
            artist_id: self.ytm_artist.clone(),
            app_liked: false,
        }
    }
}

/// At most this many songs of the queue are kept, around the playing one.
pub const KEPT_MAX: usize = 2000;
/// The tokens of the two kinds of songs that are no file here; MediaStore's numbers stand alone.
const YTM: &str = "y:";
const NET: &str = "n:";

fn token(s: &PhoneSong) -> String {
    match (&s.ytm, &s.net) {
        (Some(v), _) => format!("{YTM}{v}"),
        (_, Some(n)) => format!("{NET}{n}"),
        _ => s.id.to_string(),
    }
}

/// The songs from `from` on as kept: their tokens, comma-separated.
pub fn id_list<S: AsRef<PhoneSong>>(songs: &[S], from: usize) -> String {
    let l: Vec<_> = songs
        .iter()
        .skip(from)
        .take(KEPT_MAX)
        .map(|s| token(s.as_ref()))
        .collect();
    l.join(",")
}

/// The YouTube Music songs among `songs`, once each: they have no file to find again, so what the player shows of them is
/// kept. `auto`: the ones that came by themselves after the list ran out.
pub fn ytm_list<S: AsRef<PhoneSong>>(songs: impl IntoIterator<Item = S>, auto: &HashSet<String>) -> String {
    let mut seen = HashSet::new();
    let mut rows = Vec::new();
    for s in songs {
        let s = s.as_ref();
        let Some(v) = &s.ytm else { continue };
        if !seen.insert(v.clone()) {
            continue;
        }
        let o = Object::new()
            .put("v", v.as_str())
            .put("t", s.title.as_str())
            .put("a", s.artist.as_str())
            .put("al", s.album.as_str())
            .put("d", s.duration_ms)
            .put("art", s.art.as_str())
            .put("auto", auto.contains(v));
        rows.push(o.into());
    }
    Value::Array(rows).written()
}

fn is_video_id(id: &str) -> bool {
    id.len() == 11 && id.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_' || b == b'-')
}

/// [`ytm_list`]'s songs back by video id, each with whether it had come by itself.
pub fn ytm_of(text: Option<&str>) -> HashMap<String, (Arc<PhoneSong>, bool)> {
    let mut out = HashMap::new();
    let Some(Ok(rows @ Value::Array(_))) = text.map(read) else {
        return out;
    };
    for o in rows.items().iter().filter(|o| o.is_object()) {
        let v = o.text("v");
        if !is_video_id(&v) {
            continue;
        }
        let s = PhoneSong::of_ytm(
            &v,
            o.text("t"),
            o.text("a"),
            o.text("al"),
            o.long("d", 0),
            o.text("art"),
        );
        out.insert(v, (Arc::new(s), o.bool("auto", false)));
    }
    out
}

/// What a kept token stands for.
#[derive(Debug, Clone, PartialEq, Eq, Hash)]
pub enum Kept {
    File(i64),
    Net(String),
    Ytm(String),
}

pub fn tokens(ids: Option<&str>) -> Vec<Kept> {
    let ids = ids.unwrap_or_default();
    if ids.is_empty() {
        return Vec::new();
    }
    let one = |t: &str| {
        let t = siren_text::trim(t);
        if let Some(v) = t.strip_prefix(YTM) {
            Some(Kept::Ytm(v.to_owned()))
        } else if let Some(n) = t.strip_prefix(NET) {
            Some(Kept::Net(n.to_owned()))
        } else {
            siren_text::number::long(t).map(Kept::File)
        }
    };
    ids.split(',').filter_map(one).collect()
}
