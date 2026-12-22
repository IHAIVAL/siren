//! "Nothing there" per song and source, kept on the disk for a time (old app: 3 days for the web, 14 for Genius / YouTube).

use super::{Clock, hold};
use siren_store::Kept;
use siren_text::json::{Object, Value};
use std::collections::BTreeMap;
use std::path::PathBuf;
use std::sync::Mutex;

pub const DAY_MS: i64 = 24 * 3600 * 1000;

struct Store {
    file: Option<Kept>,
    /// "song\u{1}what" and when it was found to have none; None: not read yet.
    map: Option<BTreeMap<String, i64>>,
}

impl Store {
    fn map(&mut self) -> &mut BTreeMap<String, i64> {
        let file = &mut self.file;
        self.map.get_or_insert_with(|| {
            let o = file.as_mut().and_then(Kept::read);
            let l = o.iter().flat_map(Value::entries);
            l.map(|(k, v)| (k.clone(), v.as_long().unwrap_or(0))).collect()
        })
    }

    fn save(&mut self) {
        let o = self.map().iter().fold(Object::new(), |o, (k, at)| o.put(k, *at));
        if let Some(f) = &mut self.file {
            // (not written: those songs are asked again after the next start)
            let _ = f.write(&Value::from(o).written());
        }
    }

    fn let_go(&mut self, gone: impl Fn(&str) -> bool) {
        let n = self.map().len();
        self.map().retain(|k, _| !gone(k));
        if self.map().len() != n {
            self.save();
        }
    }
}

pub struct Misses {
    store: Mutex<Store>,
    ttl_ms: i64,
    now: Clock,
}

fn name(key: &str, what: &str) -> String {
    format!("{key}\u{1}{what}")
}

impl Misses {
    /// [path]: None keeps nothing on the disk.
    pub fn open(path: Option<PathBuf>, ttl_ms: i64, now: Clock) -> Misses {
        let file = path.map(Kept::object);
        Misses {
            store: Mutex::new(Store { file, map: None }),
            ttl_ms,
            now,
        }
    }

    pub fn is_miss(&self, key: &str, what: &str) -> bool {
        self.is_miss_within(key, what, self.ttl_ms)
    }

    /// As [Misses::is_miss] with a shorter time of its own (2.0.0 b68 L3).
    pub fn is_miss_within(&self, key: &str, what: &str, ttl_ms: i64) -> bool {
        let at = hold(&self.store).map().get(&name(key, what)).copied();
        at.is_some_and(|at| (self.now)() - at < ttl_ms.min(self.ttl_ms))
    }

    pub fn miss(&self, key: &str, what: &str) {
        let now = (self.now)();
        let mut s = hold(&self.store);
        s.map().insert(name(key, what), now);
        s.map().retain(|_, at| now - *at <= self.ttl_ms);
        s.save();
    }

    /// Every song's misses of [what] exactly go (a rule that wrote them changed, 2.0.0 b68 L5).
    pub fn drop_what(&self, what: &str) {
        hold(&self.store).let_go(|k| k.split_once('\u{1}').map_or(k, |(_, w)| w) == what);
    }

    /// The misses written before 3.0.1 go, once for this file (3.0.1 N3): Namuwiki's ("not this song's article" for a name
    /// written another way, bot checks, time-outs kept as none), the web's for Korean lines, and YouTube's (every video's
    /// captions came empty, kept as "this song's video has none"); those songs are asked again. A mark is kept with the
    /// misses after it ran.
    pub fn drop_before_301(&self) {
        const DONE: &str = "\u{2}dropped-3.0.1";
        let mut s = hold(&self.store);
        if s.map().contains_key(DONE) {
            return;
        }
        const OLD: [&str; 5] = ["namu:ko", "namu:plain", "web:ko", "youtube:ko", "youtube:plain"];
        s.map()
            .retain(|k, _| !OLD.contains(&k.split_once('\u{1}').map_or(&**k, |(_, w)| w)));
        s.map().insert(DONE.into(), i64::MAX / 2);
        s.save();
    }

    /// Forgets a song's misses (the user asks for its lyrics again).
    pub fn forget(&self, key: &str) {
        let start = name(key, "");
        hold(&self.store).let_go(|k| k.starts_with(&start));
    }
}
