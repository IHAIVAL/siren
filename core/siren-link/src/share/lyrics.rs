//! Each song's lyrics linked by hand (with "no lyrics") and its timing as documents `ly_<hash>`.
//!
//! The two go apart: of each, what was set last holds. A link taken back, or a timing put back, is a change too, so the
//! times of those are kept here in a file of their own. A link's file has its own time; it is here too, as it is asked for
//! once the file is gone or another's.

use super::{Home, Kind, Timing, hash, is_song};
use siren_lyrics::kept::{pinned, put_raw_pin, raw_pin};
use siren_store::Kept;
use siren_sync::{after, in_order};
use siren_text::json::{self, Object, Value};
use std::collections::BTreeMap;
use std::fs;
use std::path::PathBuf;
use std::sync::Arc;

const FORMAT: i32 = 1;
/// In front of a song's id: what of it was changed here ([`Kind::change`]).
pub(super) const LINK: &str = "link ";
pub(super) const TIMING: &str = "timing ";

pub(super) struct Lyrics {
    pins: PathBuf,
    home: Arc<dyn Home>,
    file: Kept,
    marks: Option<Marks>,
}

#[derive(Default)]
struct Marks {
    /// When the link was made.
    linked: BTreeMap<String, i64>,
    /// When the link was taken back.
    unlinked: BTreeMap<String, i64>,
    /// When the timing was last set.
    timed: BTreeMap<String, i64>,
    changed: Vec<String>,
}

impl Marks {
    fn of(o: &Value) -> Self {
        let times = |name: &str| {
            let o = o.child(name);
            let all = o.map(Value::entries).unwrap_or_default();
            all.iter().map(|(k, v)| (k.clone(), v.as_long().unwrap_or(0))).collect()
        };
        Self {
            linked: times("pinAt"),
            unlinked: times("pinGone"),
            timed: times("offAt"),
            changed: o
                .array("dirty")
                .unwrap_or_default()
                .iter()
                .map(Value::as_text)
                .collect(),
        }
    }

    fn written(&self) -> String {
        let times = |m: &BTreeMap<String, i64>| m.iter().fold(Object::new(), |o, (k, v)| o.put(k, *v));
        let changed = self.changed.iter().map(|k| k.as_str().into()).collect();
        let o = Object::new()
            .put("pinAt", times(&self.linked))
            .put("pinGone", times(&self.unlinked))
            .put("offAt", times(&self.timed))
            .put("dirty", Value::Array(changed));
        Value::from(o).written()
    }
}

/// What a document says of a song.
struct Doc {
    key: String,
    link: Option<Value>,
    linked_at: i64,
    timed_at: i64,
    timing: Timing,
}

impl Doc {
    fn of(o: &Value) -> Self {
        Self {
            key: o.text("key"),
            link: o.child("pin").cloned(),
            linked_at: o.long("pinAt", 0),
            timed_at: o.long("offAt", 0),
            timing: Timing {
                shift: o.long("shift", 0),
                start: o.long("start", -1),
            },
        }
    }

    fn json(self) -> Value {
        Object::new()
            .put("v", FORMAT)
            .put("key", &*self.key)
            .put("pinAt", self.linked_at)
            .put_some("pin", self.link)
            .put("offAt", self.timed_at)
            .put("shift", self.timing.shift)
            .put("start", self.timing.start)
            .into()
    }

    fn link_text(&self) -> String {
        self.link.as_ref().map(Value::written).unwrap_or_default()
    }

    fn timing_text(&self) -> String {
        format!("{}/{}", self.timing.shift, self.timing.start)
    }
}

fn later(at1: i64, v1: &str, at2: i64, v2: &str) -> bool {
    at1 > at2 || at1 == at2 && in_order(v1, v2).is_ge()
}

/// Of the link and of the timing, what was set last.
fn merge(a: &Value, b: &Value) -> Value {
    let (x, y) = (Doc::of(a), Doc::of(b));
    if x.key != y.key {
        return a.clone();
    }
    let link_of_x = later(x.linked_at, &x.link_text(), y.linked_at, &y.link_text());
    let timing_of_x = later(x.timed_at, &x.timing_text(), y.timed_at, &y.timing_text());
    let (timed_at, timing) = if timing_of_x {
        (x.timed_at, x.timing)
    } else {
        (y.timed_at, y.timing)
    };
    Doc {
        timed_at,
        timing,
        ..if link_of_x { x } else { y }
    }
    .json()
}

impl Lyrics {
    pub fn new(pins: PathBuf, stamps: PathBuf, home: Arc<dyn Home>) -> Self {
        Self {
            pins,
            home,
            file: Kept::object(stamps),
            marks: None,
        }
    }

    fn marks(&mut self) -> &mut Marks {
        let read = || self.file.read().map(|o| Marks::of(&o)).unwrap_or_default();
        self.marks.get_or_insert_with(read)
    }

    fn save(&mut self) {
        let text = self.marks().written();
        let _ = self.file.write(&text);
    }

    fn pin(&self, song: &str) -> PathBuf {
        self.pins.join(hash(song) + ".json")
    }

    fn link(&self, song: &str) -> Option<Value> {
        json::object(&raw_pin(&self.pin(song), song)?).ok()
    }

    /// The times of `links`, made before those were kept here too.
    fn note(&mut self, links: &[String]) {
        let known = &self.marks().linked;
        let new: Vec<String> = links.iter().filter(|k| !known.contains_key(*k)).cloned().collect();
        let made = |k: String| Some((made_at(&self.link(&k)?), k));
        let new: Vec<(i64, String)> = new.into_iter().filter_map(made).collect();
        if !new.is_empty() {
            self.marks().linked.extend(new.into_iter().map(|(at, k)| (k, at)));
            self.save();
        }
    }
}

/// When a link was made.
fn made_at(link: &Value) -> i64 {
    link.child("pin").map_or(0, |p| p.long("at", 0))
}

/// The link as made at `at`.
fn made(mut link: Value, at: i64) -> Value {
    fn named<'a>(v: &'a mut Value, name: &str) -> Option<&'a mut Value> {
        match v {
            Value::Object(all) => all.iter_mut().find(|(k, _)| k == name).map(|(_, v)| v),
            _ => None,
        }
    }
    if let Some(t) = named(&mut link, "pin").and_then(|p| named(p, "at")) {
        *t = at.into();
    }
    link
}

impl Kind for Lyrics {
    fn prefix(&self) -> &'static str {
        "ly_"
    }

    fn name(&self, key: &str) -> String {
        format!("ly_{}", &hash(key)[..24])
    }

    fn key(&self, doc: &Value) -> Option<String> {
        Some(doc.text("key")).filter(|k| is_song(k))
    }

    fn all(&mut self) -> Vec<String> {
        let (links, timed) = (pinned(&self.pins), self.home.timed());
        self.note(&links);
        let m = self.marks();
        let marked = m.unlinked.keys().chain(m.timed.keys());
        let mut out: Vec<String> = Vec::new();
        let mut seen = std::collections::HashSet::new();
        for k in m.changed.iter().chain(&links).chain(&timed).chain(marked) {
            if is_song(k) && seen.insert(k) {
                out.push(k.clone());
            }
        }
        out
    }

    fn changed(&mut self) -> Vec<String> {
        let mut l = std::mem::take(&mut self.marks().changed);
        self.save();
        l.retain(|k| is_song(k));
        l
    }

    fn change(&mut self, key: &str) {
        let now = self.home.now();
        let song = if let Some(song) = key.strip_prefix(LINK) {
            let link = self.link(song);
            let m = self.marks();
            let known = m.linked.remove(song).max(m.unlinked.remove(song)).unwrap_or(0);
            if let Some(link) = link {
                let (first, at) = (made_at(&link), after(made_at(&link), known));
                m.linked.insert(song.into(), at);
                if at != first {
                    put_raw_pin(&self.pin(song), song, &made(link, at).written());
                }
            } else {
                m.unlinked.insert(song.into(), after(now, known));
            }
            song
        } else {
            let song = key.strip_prefix(TIMING).unwrap_or(key);
            let known = self.marks().timed.get(song).copied().unwrap_or(0);
            self.marks().timed.insert(song.into(), after(now, known));
            song
        };
        let m = self.marks();
        if !m.changed.iter().any(|k| k == song) {
            m.changed.push(song.into());
        }
        self.save();
    }

    fn here(&mut self, key: &str) -> Option<Value> {
        let link = self.link(key);
        let timing = self.home.timing(key);
        let m = self.marks();
        let linked_at = match link.as_ref().map(|l| l.child("pin")) {
            Some(Some(p)) => p.long("at", 0),
            _ => m.unlinked.get(key).copied().unwrap_or(0),
        };
        // (a timing set before its times were kept)
        let timed = timing.shift != 0 || timing.start >= 0;
        let timed_at = m.timed.get(key).copied().unwrap_or(timed.into());
        if link.is_none() && linked_at == 0 && timed_at == 0 {
            return None;
        }
        let doc = Doc {
            key: key.into(),
            link,
            linked_at,
            timed_at,
            timing,
        };
        Some(doc.json())
    }

    fn merge(&self, a: &Value, b: &Value) -> Value {
        merge(a, b)
    }

    fn keep(&mut self, key: &str, doc: &Value) -> bool {
        let d = Doc::of(doc);
        let had = self.link(key).map(|l| l.written()).unwrap_or_default();
        let relinked = d.link_text() != had;
        if relinked {
            let file = self.pin(key);
            if d.link.is_some() {
                put_raw_pin(&file, key, &d.link_text());
            } else {
                let _ = fs::remove_file(&file);
            }
        }
        let m = self.marks();
        m.linked.remove(key);
        m.unlinked.remove(key);
        if d.link.is_some() {
            m.linked.insert(key.into(), d.linked_at);
        } else if d.linked_at > 0 {
            m.unlinked.insert(key.into(), d.linked_at);
        }
        if d.timed_at > 1 {
            m.timed.insert(key.into(), d.timed_at);
        } else {
            m.timed.remove(key);
        }
        if d.timing != self.home.timing(key) {
            self.home.set_timing(key, d.timing);
        }
        self.save();
        if relinked {
            self.home.relinked(key);
        }
        true
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use siren_golden::{Value as Golden, check, json};

    #[test]
    fn merged_as_its_kotlin_did() {
        check("sync/lyric-link-merge", |c| {
            let doc = |name: &str| json::read(&c[name].to_string()).expect("JSON");
            let (a, b) = (doc("a"), doc("b"));
            let out = |v: Value| v.written().parse::<Golden>().expect("JSON");
            json!({ "ab": out(merge(&a, &b)), "ba": out(merge(&b, &a)) })
        });
    }
}
