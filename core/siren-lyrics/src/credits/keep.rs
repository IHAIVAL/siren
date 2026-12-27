//! What MusicBrainz said of songs, one file a song in a cache folder: what the cards show and what is still to be asked,
//! not the answers themselves.

use super::read::{Others, Recording};
use super::{CreditRow, OtherSong, Role, SongCredits};
use siren_store::swap_in;
use siren_text::json::{self, Object, Value};
use std::fs;
use std::path::{Path, PathBuf};
use std::time::SystemTime;

const DAY_MS: i64 = 24 * 3600 * 1000;
const KEEP_MS: i64 = 30 * DAY_MS;
/// "MusicBrainz answered and has no such recording".
const NONE_MS: i64 = 3 * DAY_MS;
const MOST: usize = 500;
/// Another one's files are not read.
const FORM: i64 = 1;

/// How far a song has come.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Known {
    /// Its recordings that are still to be read.
    pub recordings: Vec<String>,
    pub title: String,
    pub by: Vec<String>,
    /// Its work, whose other recordings are still to be read; and whether the song covers it.
    pub work: Option<String>,
    pub cover: bool,
    /// MusicBrainz does not have it.
    pub none: bool,
    pub credits: SongCredits,
}

impl Known {
    pub fn done(&self) -> bool {
        self.recordings.is_empty() && self.work.is_none()
    }

    /// The first of its recordings was read. The next one is asked for what this one does not have: anybody's work.
    pub fn read(&mut self, r: Recording) {
        self.recordings.remove(0);
        let c = &mut self.credits;
        if c.rows.is_empty() {
            c.rows = r.rows;
        }
        for (l, more) in [
            (&mut c.samples, r.samples),
            (&mut c.sampled_by, r.sampled_by),
            (&mut c.remixes, r.remixes),
        ] {
            for s in more {
                if !l.contains(&s) {
                    l.push(s);
                }
            }
        }
        if self.by.is_empty() {
            (self.title, self.by) = (r.title, r.by);
        }
        if self.work.is_none() {
            (self.work, self.cover) = (r.work, r.cover);
        }
        if !c.rows.is_empty() {
            self.recordings.clear();
        }
    }

    pub fn heard(&mut self, o: Others) {
        self.work = None;
        self.credits.original = o.original;
        self.credits.versions = o.versions;
    }
}

/// The folder; None keeps nothing.
pub struct Folder(pub Option<PathBuf>);

impl Folder {
    fn file(&self, name: &str) -> Option<PathBuf> {
        Some(self.0.as_ref()?.join(format!("{name}.json")))
    }

    pub fn get(&self, name: &str, song: &str, now: i64) -> Option<Known> {
        let text = fs::read_to_string(self.file(name)?).ok()?;
        let o = json::object(&text).ok()?;
        let k = known(&o);
        let age = now - o.long("at", 0);
        let fresh = (0..if k.none { NONE_MS } else { KEEP_MS }).contains(&age);
        // (a file's number on the device can become another song's)
        (o.long("form", 0) == FORM && o.text("song") == song && fresh).then_some(k)
    }

    pub fn put(&self, name: &str, song: &str, k: &Known, now: i64) {
        let Some(file) = self.file(name) else { return };
        let o = written(k).put("form", FORM).put("at", now).put("song", song);
        // (not written: it is asked again)
        let _ = swap_in(&file, &Value::from(o).written(), false);
        if let Some(dir) = &self.0 {
            let_go(dir);
        }
    }
}

/// Of too many files the oldest tenth goes.
fn let_go(dir: &Path) {
    let Ok(l) = fs::read_dir(dir) else { return };
    let l: Vec<PathBuf> = l.flatten().map(|f| f.path()).collect();
    if l.len() <= MOST {
        return;
    }
    let at = |f: &PathBuf| {
        fs::metadata(f)
            .and_then(|m| m.modified())
            .unwrap_or(SystemTime::UNIX_EPOCH)
    };
    let mut l: Vec<_> = l.into_iter().map(|f| (at(&f), f)).collect();
    l.sort();
    for (_, f) in l.into_iter().take(MOST / 10) {
        let _ = fs::remove_file(f);
    }
}

const ROLES: [(Role, &str); 14] = [
    (Role::Writer, "writer"),
    (Role::Lyricist, "lyricist"),
    (Role::Composer, "composer"),
    (Role::Arranger, "arranger"),
    (Role::Producer, "producer"),
    (Role::Vocals, "vocals"),
    (Role::Chorus, "chorus"),
    (Role::Instrument, "instrument"),
    (Role::Performer, "performer"),
    (Role::Programming, "programming"),
    (Role::Mix, "mix"),
    (Role::Recording, "recording"),
    (Role::Engineer, "engineer"),
    (Role::Mastering, "mastering"),
];

fn texts(l: &[String]) -> Value {
    Value::Array(l.iter().map(|s| Value::from(&**s)).collect())
}

fn song(s: &OtherSong) -> Value {
    let o = Object::new().put("title", &*s.title).put("artist", &*s.artist);
    let o = o.put_if(s.same_title, "same", true).put_if(s.live, "live", true);
    o.put_if(s.instrumental, "instrumental", true).into()
}

fn songs(l: &[OtherSong]) -> Value {
    Value::Array(l.iter().map(song).collect())
}

fn row(r: &CreditRow) -> Value {
    let role = ROLES.iter().find(|x| x.0 == r.role).map_or("", |x| x.1);
    let o = Object::new().put("role", role);
    let o = o.put_if(!r.instrument.is_empty(), "instrument", &*r.instrument);
    o.put("names", texts(&r.names)).into()
}

fn written(k: &Known) -> Object {
    let c = &k.credits;
    Object::new()
        .put("recordings", texts(&k.recordings))
        .put("title", &*k.title)
        .put("by", texts(&k.by))
        .put_some("work", k.work.as_deref())
        .put("cover", k.cover)
        .put("none", k.none)
        .put("rows", Value::Array(c.rows.iter().map(row).collect()))
        .put("samples", songs(&c.samples))
        .put("sampledBy", songs(&c.sampled_by))
        .put("remixes", songs(&c.remixes))
        .put_some("original", c.original.as_ref().map(song))
        .put("versions", songs(&c.versions))
}

fn known(o: &Value) -> Known {
    let texts = |o: &Value, name: &str| -> Vec<String> {
        let l = o.array(name).unwrap_or_default();
        l.iter().map(Value::as_text).collect()
    };
    let song = |s: &Value| OtherSong {
        title: s.text("title"),
        artist: s.text("artist"),
        same_title: s.bool("same", false),
        live: s.bool("live", false),
        instrumental: s.bool("instrumental", false),
    };
    let songs = |name: &str| o.array(name).unwrap_or_default().iter().map(song).collect();
    let row = |r: &Value| {
        let role = r.text("role");
        Some(CreditRow {
            role: ROLES.iter().find(|x| x.1 == role)?.0,
            instrument: r.text("instrument"),
            names: texts(r, "names"),
        })
    };
    Known {
        recordings: texts(o, "recordings"),
        title: o.text("title"),
        by: texts(o, "by"),
        work: o.has("work").then(|| o.text("work")),
        cover: o.bool("cover", false),
        none: o.bool("none", false),
        credits: SongCredits {
            rows: o.array("rows").unwrap_or_default().iter().filter_map(row).collect(),
            samples: songs("samples"),
            sampled_by: songs("sampledBy"),
            remixes: songs("remixes"),
            original: o.child("original").map(song),
            versions: songs("versions"),
        },
    }
}
