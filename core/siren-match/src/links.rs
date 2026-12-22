//! Songs of different sources found to be the same one, kept in files/song_links_v1.json (docs/UNIFIED_MODE_PLAN.md
//! §4.1).

use siren_store::Kept;
use siren_text::json::{Object, Value};
use std::path::PathBuf;

pub const FILE: &str = "song_links_v1.json";
/// The most pairs kept; the ones found longest ago go first.
const MOST: usize = 20_000;

/// How sure it is that two songs are the same recording.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Sure {
    /// The same ISRC.
    Isrc,
    /// By title, artist and length.
    Name,
}

/// Two songs, by the player's ids ("spotify:…", "ytm:…").
#[derive(Clone, Debug, PartialEq)]
pub struct Pair {
    pub ids: [String; 2],
    pub sure: Sure,
    pub at: i64,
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
            })
        };
        let pairs = file.read().iter().flat_map(Value::items).filter_map(pair).collect();
        Links { file, pairs }
    }

    /// [a] and [b] are the same song. A pair known already is not written again, unless it is surer now.
    pub fn put(&mut self, a: &str, b: &str, sure: Sure, now: i64) {
        let known = |p: &Pair| p.ids == [a, b] || p.ids == [b, a];
        if let Some(i) = self.pairs.iter().position(known) {
            if self.pairs[i].sure == sure || self.pairs[i].sure == Sure::Isrc {
                return;
            }
            self.pairs.remove(i);
        }
        self.pairs.push(Pair {
            ids: [a.to_owned(), b.to_owned()],
            sure,
            at: now,
        });
        if self.pairs.len() > MOST {
            self.pairs.drain(..self.pairs.len() - MOST);
        }
        let json = |p: &Pair| {
            Object::new()
                .put("ids", Value::Array(p.ids.iter().map(|i| Value::from(&**i)).collect()))
                .put("sure", if p.sure == Sure::Isrc { "isrc" } else { "name" })
                .put("at", p.at)
                .into()
        };
        // (not written: the file is what it was, and the next pair writes it again)
        let _ = self
            .file
            .write(&Value::Array(self.pairs.iter().map(json).collect()).written());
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
            .filter_map(|p| match &p.ids {
                [a, b] if a == id => Some((&**b, p.sure)),
                [a, b] if b == id => Some((&**a, p.sure)),
                _ => None,
            })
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
}
