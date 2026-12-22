//! Songs of different sources found to be the same one, kept in files/song_links_v1.json (docs/UNIFIED_MODE_PLAN.md
//! §4.1).

use siren_store::Kept;
use siren_text::json::{Object, Value};
use std::path::PathBuf;

pub const FILE: &str = "song_links_v1.json";
/// The most pairs kept; the ones found longest ago go first.
const MOST: usize = 20_000;
/// A pair found this long ago is looked for once more before it is played (a video can be taken down).
pub const FRESH_MS: i64 = 30 * 24 * 3_600_000;

/// How sure it is that two songs are the same recording.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Sure {
    /// The same ISRC.
    Isrc,
    /// By title, artist and length.
    Name,
}

/// Two songs, by the player's ids ("spotify:…", "ytm:…", "local:…").
#[derive(Clone, Debug, PartialEq)]
pub struct Pair {
    pub ids: [String; 2],
    pub sure: Sure,
    pub at: i64,
    /// The user said they are not the same: never taken for each other again.
    pub rejected: bool,
}

impl Pair {
    fn is(&self, a: &str, b: &str) -> bool {
        self.ids == [a, b] || self.ids == [b, a]
    }

    /// The one of the two that is not `id`.
    fn other(&self, id: &str) -> Option<&str> {
        let [a, b] = &self.ids;
        (a == id).then_some(b).or((b == id).then_some(a)).map(|s| &**s)
    }
}

pub struct Links {
    file: Kept,
    /// The ones found last are at the end.
    pairs: Vec<Pair>,
}

impl Links {
    /// Reads what is kept in the app's folder [dir].
    pub fn open(dir: impl Into<PathBuf>) -> Links {
        let mut file = Kept::array(dir.into().join(FILE));
        let pair = |o: &Value| {
            let id = |i: usize| Some(o.array("ids")?.get(i)?.as_text()).filter(|s| !s.is_empty());
            Some(Pair {
                ids: [id(0)?, id(1)?],
                sure: if o.text("sure") == "isrc" {
                    Sure::Isrc
                } else {
                    Sure::Name
                },
                at: o.long("at", 0),
                rejected: o.bool("rejected", false),
            })
        };
        let pairs = file.read().iter().flat_map(Value::items).filter_map(pair).collect();
        Links { file, pairs }
    }

    /// [a] and [b] are the same song. A pair known already is not written again, unless it is surer now or its day has
    /// passed ([`FRESH_MS`]); one the user rejected stays rejected.
    pub fn put(&mut self, a: &str, b: &str, sure: Sure, now: i64) {
        if let Some(i) = self.pairs.iter().position(|p| p.is(a, b)) {
            let p = &self.pairs[i];
            let known = p.sure == sure || p.sure == Sure::Isrc;
            if p.rejected || (known && now - p.at < FRESH_MS) {
                return;
            }
            let sure = if known { p.sure } else { sure };
            self.pairs.remove(i);
            self.keep(a, b, sure, now, false);
        } else {
            self.keep(a, b, sure, now, false);
        }
    }

    /// The user says [a] and [b] are not the same song.
    pub fn reject(&mut self, a: &str, b: &str, now: i64) {
        self.pairs.retain(|p| !p.is(a, b));
        self.keep(a, b, Sure::Name, now, true);
    }

    fn keep(&mut self, a: &str, b: &str, sure: Sure, at: i64, rejected: bool) {
        self.pairs.push(Pair {
            ids: [a.to_owned(), b.to_owned()],
            sure,
            at,
            rejected,
        });
        if self.pairs.len() > MOST {
            // (what the user said goes last)
            let i = self.pairs.iter().position(|p| !p.rejected).unwrap_or(0);
            self.pairs.remove(i);
        }
        let json = |p: &Pair| {
            let o = Object::new()
                .put("ids", Value::Array(p.ids.iter().map(|i| Value::from(&**i)).collect()))
                .put("sure", if p.sure == Sure::Isrc { "isrc" } else { "name" })
                .put("at", p.at);
            if p.rejected { o.put("rejected", true) } else { o }.into()
        };
        // (not written: the file is what it was, and the next pair writes it again)
        let _ = self
            .file
            .write(&Value::Array(self.pairs.iter().map(json).collect()).written());
    }

    pub fn is_rejected(&self, a: &str, b: &str) -> bool {
        self.pairs.iter().any(|p| p.rejected && p.is(a, b))
    }

    /// The song of another source ([source]: "ytm", …) that [id] plays as there, when it was found lately.
    pub fn on(&self, id: &str, source: &str, now: i64) -> Option<&str> {
        let of_source = |o: &&str| o.split_once(':').is_some_and(|(s, _)| s == source);
        let mut found = self
            .pairs
            .iter()
            .rev()
            .filter(|p| !p.rejected && now - p.at < FRESH_MS)
            .filter_map(|p| Some((p.other(id).filter(of_source)?, p.sure)));
        let first = found.clone().next();
        found.find(|f| f.1 == Sure::Isrc).or(first).map(|f| f.0)
    }

    /// Every pair, the one found last at the end.
    pub fn pairs(&self) -> &[Pair] {
        &self.pairs
    }

    pub fn len(&self) -> usize {
        self.pairs.len()
    }

    pub fn is_empty(&self) -> bool {
        self.pairs.is_empty()
    }

    /// The songs known to be [id], the one found last first.
    pub fn of(&self, id: &str) -> Vec<(&str, Sure)> {
        self.pairs
            .iter()
            .rev()
            .filter(|p| !p.rejected)
            .filter_map(|p| Some((p.other(id)?, p.sure)))
            .collect()
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use siren_store::Scratch;

    #[test]
    fn pairs_are_kept_once_and_found_from_both_sides() {
        let d = Scratch::new("links");
        let mut l = Links::open(d.path(""));
        l.put("spotify:1", "ytm:a", Sure::Name, 1);
        l.put("ytm:a", "spotify:1", Sure::Name, 2);
        l.put("spotify:1", "ytm:b", Sure::Isrc, 3);
        l.put("spotify:1", "ytm:b", Sure::Name, 4);
        let mut l = Links::open(d.path(""));
        assert_eq!((l.len(), l.of("ytm:a")), (2, vec![("spotify:1", Sure::Name)]));
        assert_eq!(l.of("spotify:1"), [("ytm:b", Sure::Isrc), ("ytm:a", Sure::Name)]);
        l.put("spotify:1", "ytm:a", Sure::Isrc, 5);
        assert_eq!(
            Links::open(d.path("")).of("spotify:1"),
            [("ytm:a", Sure::Isrc), ("ytm:b", Sure::Isrc)]
        );
    }

    #[test]
    fn a_rejected_pair_stays_rejected() {
        let d = Scratch::new("rejected");
        let mut l = Links::open(d.path(""));
        l.put("spotify:1", "ytm:a", Sure::Name, 1);
        l.reject("ytm:a", "spotify:1", 2);
        l.put("spotify:1", "ytm:a", Sure::Isrc, 3);
        l.put("spotify:1", "ytm:b", Sure::Name, 4);
        let l = Links::open(d.path(""));
        assert!(l.is_rejected("spotify:1", "ytm:a") && !l.is_rejected("spotify:1", "ytm:b"));
        assert_eq!(l.of("spotify:1"), [("ytm:b", Sure::Name)]);
        assert_eq!(
            (l.on("ytm:a", "spotify", 5), l.on("spotify:1", "ytm", 5)),
            (None, Some("ytm:b"))
        );
    }

    #[test]
    fn an_old_pair_is_found_once_more() {
        let d = Scratch::new("old links");
        let mut l = Links::open(d.path(""));
        l.put("spotify:1", "ytm:a", Sure::Isrc, 1);
        l.put("spotify:1", "ytm:b", Sure::Name, 2);
        assert_eq!(l.on("spotify:1", "ytm", 5), Some("ytm:a"));
        assert_eq!(l.on("spotify:1", "local", 5), None);
        assert_eq!(l.on("spotify:1", "ytm", 1 + FRESH_MS), Some("ytm:b"));
        l.put("spotify:1", "ytm:a", Sure::Name, 5 + FRESH_MS);
        assert_eq!(l.of("spotify:1"), [("ytm:a", Sure::Isrc), ("ytm:b", Sure::Name)]);
    }
}
