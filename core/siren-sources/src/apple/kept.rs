//! What was found out about albums, kept so that it is not asked again: which Apple album a song's is and whether it has
//! a moving cover ([MotionRecord]), and the albums' notes ([NotesRecord]). One small JSON file each; a cache, so a file
//! that cannot be read is an empty one.

use super::notes::Notes;
use siren_store::swap_in;
use siren_text::json::{self, Object, Value};
use std::collections::BTreeMap;
use std::fs;
use std::path::{Path, PathBuf};

/// The look's version: a "none" written down by an older look (fewer stores, other words) is asked again once.
pub const LOOK: i32 = 4;
const NOTES_LOOK: i32 = 2;
const DAY_MS: i64 = 24 * 3600 * 1000;
/// How long a "none" holds.
const NONE_MS: i64 = 7 * DAY_MS;
/// How long an album's notes hold.
const NOTES_MS: i64 = 30 * DAY_MS;

fn read(path: &Path) -> Option<Value> {
    json::object(&String::from_utf8_lossy(&fs::read(path).ok()?)).ok()
}

fn write(path: &Path, v: Object) {
    // (a full disk: asked again another day)
    let _ = swap_in(path, &Value::from(v).written(), false);
}

/// The objects of an object, by name.
fn rows(v: &Value) -> impl Iterator<Item = (&String, &Value)> {
    v.entries().iter().filter(|(_, e)| e.is_object()).map(|(k, e)| (k, e))
}

struct Song {
    /// "": none.
    album: String,
    at: i64,
    look: i32,
}

/// An album's moving cover, or that it has none.
#[derive(Clone, Debug, PartialEq)]
pub struct Cover {
    pub has: bool,
    pub w: i32,
    pub h: i32,
    pub at: i64,
    /// Why there is none.
    pub note: Option<String>,
    pub look: i32,
}

pub struct MotionRecord {
    path: PathBuf,
    songs: BTreeMap<String, Song>,
    albums: BTreeMap<String, Cover>,
}

impl MotionRecord {
    pub fn open(path: PathBuf) -> MotionRecord {
        let o = read(&path);
        let part = |name: &str| o.as_ref().and_then(|o| o.child(name));
        let song = |(k, e): (&String, &Value)| {
            let s = Song {
                album: e.text("a"),
                at: e.long("t", 0),
                look: e.int("v", 1),
            };
            (k.clone(), s)
        };
        let album = |(k, e): (&String, &Value)| {
            let c = Cover {
                has: e.bool("c", false),
                w: e.int("w", 0),
                h: e.int("h", 0),
                at: e.long("t", 0),
                note: Some(e.text("n")).filter(|n| !n.is_empty()),
                look: e.int("v", 1),
            };
            (k.clone(), c)
        };
        MotionRecord {
            songs: part("s").map(|s| rows(s).map(song).collect()).unwrap_or_default(),
            albums: part("a").map(|a| rows(a).map(album).collect()).unwrap_or_default(),
            path,
        }
    }

    fn save(&self) {
        let mut songs = Object::new();
        for (k, s) in &self.songs {
            songs = songs.put(k, Object::new().put("a", &*s.album).put("t", s.at).put("v", s.look));
        }
        let mut albums = Object::new();
        for (k, c) in &self.albums {
            let one = Object::new().put("c", c.has).put("w", c.w).put("h", c.h);
            let one = one.put("t", c.at).put("v", c.look).put_some("n", c.note.as_deref());
            albums = albums.put(k, one);
        }
        write(&self.path, Object::new().put("s", songs).put("a", albums));
    }

    /// The Apple album written down for a song (or for an album's page): Some("") that it has none, None: to be asked.
    pub fn album_of(&self, key: &str, now: i64) -> Option<&str> {
        let s = self.songs.get(key)?;
        (!s.album.is_empty() || (now - s.at < NONE_MS && s.look >= LOOK)).then_some(&s.album)
    }

    pub fn put_album_of(&mut self, key: String, album: String, now: i64) {
        let song = Song {
            album,
            at: now,
            look: LOOK,
        };
        self.songs.insert(key, song);
        self.save();
    }

    pub fn cover(&self, album: &str) -> Option<&Cover> {
        self.albums.get(album)
    }

    /// The album was found to have no moving cover, not long ago and by today's look.
    pub fn has_none(&self, album: &str, now: i64) -> bool {
        self.cover(album)
            .is_some_and(|c| !c.has && now - c.at < NONE_MS && c.look >= LOOK)
    }

    pub fn put_cover(&mut self, album: String, w: i32, h: i32, now: i64) {
        self.put(album, true, (w, h), None, now);
    }

    pub fn put_none(&mut self, album: String, why: String, now: i64) {
        self.put(album, false, (0, 0), Some(why), now);
    }

    fn put(&mut self, album: String, has: bool, (w, h): (i32, i32), note: Option<String>, at: i64) {
        let cover = Cover {
            has,
            w,
            h,
            at,
            note,
            look: LOOK,
        };
        self.albums.insert(album, cover);
        self.save();
    }

    /// Albums with a moving cover, and without.
    pub fn counts(&self) -> (i32, i32) {
        let with = self.albums.values().filter(|c| c.has).count();
        (with as i32, (self.albums.len() - with) as i32)
    }

    pub fn clear(&mut self) {
        self.songs.clear();
        self.albums.clear();
        self.save();
    }
}

struct KeptNotes {
    notes: Option<Notes>,
    at: i64,
    look: i32,
}

pub struct NotesRecord {
    path: PathBuf,
    albums: BTreeMap<String, KeptNotes>,
}

impl NotesRecord {
    pub fn open(path: PathBuf) -> NotesRecord {
        let one = |(k, e): (&String, &Value)| {
            let full = e.text("f");
            let kept = KeptNotes {
                notes: (!full.is_empty()).then(|| Notes {
                    short: e.text("s"),
                    full,
                    key: e.text("k"),
                }),
                at: e.long("t", 0),
                look: e.int("v", 1),
            };
            (k.clone(), kept)
        };
        NotesRecord {
            albums: read(&path).map(|o| rows(&o).map(one).collect()).unwrap_or_default(),
            path,
        }
    }

    /// Some(None): the album has no notes. None: to be asked.
    pub fn of(&self, album: &str, now: i64) -> Option<Option<&Notes>> {
        let k = self.albums.get(album)?;
        let holds = if k.notes.is_some() { NOTES_MS } else { NONE_MS };
        (now - k.at < holds && (k.notes.is_some() || k.look >= NOTES_LOOK)).then_some(k.notes.as_ref())
    }

    pub fn put(&mut self, album: String, notes: Option<Notes>, now: i64) {
        let kept = KeptNotes {
            notes,
            at: now,
            look: NOTES_LOOK,
        };
        self.albums.insert(album, kept);
        let mut o = Object::new();
        for (id, k) in &self.albums {
            let mut one = Object::new().put("t", k.at).put("v", k.look);
            if let Some(n) = &k.notes {
                one = one.put("s", &*n.short).put("f", &*n.full).put("k", &*n.key);
            }
            o = o.put(id, one);
        }
        write(&self.path, o);
    }

    /// Albums with notes, and without.
    pub fn counts(&self) -> (i32, i32) {
        let with = self.albums.values().filter(|k| k.notes.is_some()).count();
        (with as i32, (self.albums.len() - with) as i32)
    }
}
