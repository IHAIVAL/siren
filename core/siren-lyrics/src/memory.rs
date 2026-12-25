//! What was found once and is not asked for again: machine translations ([Translations]), titles in the song's own script
//! ([Titles]) and ISRCs ([Isrcs]). In the app's own files, so the system does not drop them.

use siren_store::Kept;
use siren_text::is_blank;
use siren_text::json::Value;
use siren_text::number::long;
use std::collections::HashMap;
use std::path::PathBuf;

/// How long "no such title" holds.
const NO_TITLE_MS: i64 = 14 * 24 * 3600 * 1000;
/// How long "nothing fits" of an ISRC search holds.
const NO_ISRC_MS: i64 = 3 * 24 * 3600 * 1000;
/// The ISRC written for "nothing fits".
pub const NO_ISRC: &str = "-";

/// A JSON object on the disk, at most [most] names: the ones put in (or asked for) longest ago go first.
struct Aged<V> {
    file: Option<Kept>,
    map: HashMap<String, (u64, V)>,
    next: u64,
    most: usize,
}

impl<V> Aged<V> {
    /// [path]: None keeps nothing on the disk.
    fn open(path: Option<PathBuf>, most: usize, of: impl Fn(&Value) -> Option<V>) -> Aged<V> {
        let mut file = path.map(Kept::object);
        let mut a = Aged {
            map: HashMap::new(),
            next: 0,
            most,
            file: None,
        };
        let kept = file.as_mut().and_then(Kept::read);
        for (k, v) in kept.iter().flat_map(Value::entries) {
            if let Some(v) = of(v) {
                a.put(k.clone(), v);
            }
        }
        a.file = file;
        a
    }

    fn put(&mut self, k: String, v: V) {
        self.next += 1;
        self.map.insert(k, (self.next, v));
    }

    fn save(&mut self, json: impl Fn(&V) -> Value) {
        let mut l: Vec<(&String, &(u64, V))> = self.map.iter().collect();
        l.sort_unstable_by_key(|(_, (age, _))| *age);
        let gone: Vec<String> = l
            .drain(..l.len().saturating_sub(self.most))
            .map(|(k, _)| k.clone())
            .collect();
        let o = Value::Object(l.into_iter().map(|(k, (_, v))| (k.clone(), json(v))).collect());
        for k in gone {
            self.map.remove(&k);
        }
        if let Some(f) = &mut self.file {
            // (not written: the file is what it was, and what is found next writes it again)
            let _ = f.write(&o.written());
        }
    }

    fn clear(&mut self) {
        self.map.clear();
        if let Some(f) = &mut self.file {
            f.remove();
        }
    }
}

/// Machine translations by engine, target language and the line's text. A line asked for is young again.
pub struct Translations(Aged<String>);

impl Translations {
    pub fn open(path: Option<PathBuf>, most: usize) -> Translations {
        Translations(Aged::open(path, most, |v| Some(v.as_text())))
    }

    fn key(engine: &str, target: &str, text: &str) -> String {
        format!("{engine}\u{1}{target}\u{1}{text}")
    }

    pub fn get(&mut self, engine: &str, target: &str, text: &str) -> Option<String> {
        let e = self.0.map.get_mut(&Self::key(engine, target, text))?;
        self.0.next += 1;
        e.0 = self.0.next;
        Some(e.1.clone())
    }

    /// Keeps (text, translation) pairs, less the blank ones.
    pub fn put(&mut self, engine: &str, target: &str, pairs: &[(String, String)]) {
        if pairs.is_empty() {
            return;
        }
        for (text, tr) in pairs.iter().filter(|(_, tr)| !is_blank(tr)) {
            self.0.put(Self::key(engine, target, text), tr.clone());
        }
        self.0.save(|v| Value::from(&**v));
    }

    pub fn clear(&mut self) {
        self.0.clear();
    }

    pub fn len(&self) -> usize {
        self.0.map.len()
    }

    pub fn is_empty(&self) -> bool {
        self.0.map.is_empty()
    }
}

/// Songs' titles in their own script: the title and where it is from, or "" and when it was found to have none.
pub struct Titles(Aged<(String, String)>);

impl Titles {
    pub fn open(path: Option<PathBuf>) -> Titles {
        Titles(Aged::open(path, usize::MAX, |v| {
            let text = |i: usize| v.items().get(i).map_or_else(String::new, Value::as_text);
            matches!(v, Value::Array(_)).then(|| (text(0), text(1)))
        }))
    }

    /// The song's title; "" when it has none, None when it has not been looked up (or "none" no longer holds).
    pub fn get(&self, song: &str, now: i64) -> Option<String> {
        let (title, at) = &self.0.map.get(song)?.1;
        let holds = !title.is_empty() || now - long(at).unwrap_or(0) < NO_TITLE_MS;
        holds.then(|| title.clone())
    }

    /// Where its title is from.
    pub fn source(&self, song: &str) -> Option<String> {
        let (title, source) = &self.0.map.get(song)?.1;
        (!title.is_empty()).then(|| source.clone())
    }

    /// The song's title from [source]; None: it has none.
    pub fn put(&mut self, song: &str, title: Option<&str>, source: &str, now: i64) {
        let v = match title {
            Some(t) => (t.to_owned(), source.to_owned()),
            None => (String::new(), now.to_string()),
        };
        self.0.put(song.to_owned(), v);
        self.0.save(|(t, s)| Value::Array(vec![(**t).into(), (**s).into()]));
    }

    pub fn clear(&mut self) {
        self.0.clear();
    }
}

/// The rule ISRCs are found by now, kept with each. 2: a title that can be compared and differs is another song's (12-25);
/// one found before is not taken, so it is looked up once more.
const ISRC_RULE: i64 = 2;

/// Songs' ISRCs, and when they were found.
pub struct Isrcs(Aged<(String, i64)>);

impl Isrcs {
    pub fn open(path: Option<PathBuf>, most: usize) -> Isrcs {
        Isrcs(Aged::open(path, most, |v| {
            let i = v.items();
            (i.get(2).and_then(Value::as_long) == Some(ISRC_RULE)).then(|| {
                (
                    i.first().map_or_else(String::new, Value::as_text),
                    i.get(1).and_then(Value::as_long).unwrap_or(0),
                )
            })
        }))
    }

    /// The song's ISRC, [NO_ISRC] when a search lately found none; None: not known.
    pub fn get(&self, song: &str, now: i64) -> Option<String> {
        let (isrc, at) = &self.0.map.get(song)?.1;
        // ("" was kept by searches by the title alone, which are not taken)
        let holds = !isrc.is_empty() && !(isrc == NO_ISRC && now - at > NO_ISRC_MS);
        holds.then(|| isrc.clone())
    }

    pub fn put(&mut self, song: &str, isrc: &str, now: i64) {
        self.0.put(song.to_owned(), (isrc.to_owned(), now));
        self.save();
    }

    pub fn forget(&mut self, song: &str) {
        if self.0.map.remove(song).is_some() {
            self.save();
        }
    }

    fn save(&mut self) {
        self.0
            .save(|(i, at)| Value::Array(vec![(**i).into(), (*at).into(), ISRC_RULE.into()]));
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use siren_store::Scratch;
    use std::fs;

    #[test]
    fn a_translation_asked_for_is_young_again() {
        let d = Scratch::new("translations");
        let f = Some(d.path("t.json"));
        let mut t = Translations::open(f.clone(), 3);
        let pair = |a: &str| (a.to_owned(), format!("번역 {a}"));
        t.put(
            "g",
            "ko",
            &[pair("1"), pair("2"), pair("3"), ("blank".into(), " ".into())],
        );
        assert_eq!(
            (t.get("g", "ko", "1").unwrap(), t.get("x", "ko", "1")),
            ("번역 1".into(), None)
        );
        t.put("g", "ko", &[pair("4")]);
        assert_eq!((t.len(), t.get("g", "ko", "2")), (3, None));
        let mut t = Translations::open(f, 3);
        assert_eq!(t.get("g", "ko", "1").unwrap(), "번역 1");
        t.put("g", "ko", &[pair("5")]);
        assert_eq!((t.get("g", "ko", "3"), t.len()), (None, 3));
        t.clear();
        assert!(t.is_empty() && !d.path("t.json").exists());
    }

    #[test]
    fn no_title_holds_two_weeks() {
        let d = Scratch::new("titles");
        let f = d.path("t.json");
        let mut t = Titles::open(Some(f.clone()));
        t.put("a", Some("イバラ"), "Genius", 1);
        t.put("b", None, "", 1);
        assert_eq!(
            fs::read_to_string(&f).unwrap(),
            r#"{"a":["イバラ","Genius"],"b":["","1"]}"#
        );
        let t = Titles::open(Some(f));
        assert_eq!(
            (t.get("a", i64::MAX), t.source("a")),
            (Some("イバラ".into()), Some("Genius".into()))
        );
        assert_eq!(
            (t.get("b", NO_TITLE_MS), t.get("b", NO_TITLE_MS + 1), t.source("b")),
            (Some(String::new()), None, None)
        );
    }

    #[test]
    fn nothing_fits_holds_three_days() {
        let d = Scratch::new("isrcs");
        let f = d.path("i.json");
        let mut t = Isrcs::open(Some(f.clone()), 2);
        t.put("a", "JP1", 1);
        t.put("b", NO_ISRC, 2);
        t.put("c", "", 3);
        let t = Isrcs::open(Some(f), 2);
        assert_eq!((t.get("a", 5), t.get("c", 5)), (None, None));
        assert_eq!(
            (t.get("b", 2 + NO_ISRC_MS), t.get("b", 3 + NO_ISRC_MS)),
            (Some("-".into()), None)
        );
    }

    #[test]
    fn a_file_cut_short_keeps_what_is_before_the_break() {
        let d = Scratch::new("memory-cut");
        let f = d.path("t.json");
        fs::write(&f, r#"{"a":["A","Genius"],"b":["B","Net"#).unwrap();
        let mut t = Titles::open(Some(f.clone()));
        assert_eq!((t.get("a", 0), t.get("b", 0)), (Some("A".into()), Some("B".into())));
        t.put("c", Some("C"), "Genius", 1);
        assert!(d.path("t.json.broken").exists());
        assert_eq!(Titles::open(Some(f)).get("a", 0), Some("A".into()));
    }
}
