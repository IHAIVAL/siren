//! Likes given in a service's own app coming into the app's likes (docs/UNIFIED_MODE_PLAN.md §4.4). They only come in: a
//! like taken back there stays here (user 12-13, answer 6), and one taken back here is not brought in again by a list the
//! service has not changed yet. files/likes_seen_v1.json holds what each service's list had when it was last read.

use crate::entry::{Entry, LIKED};
use crate::playlists::{Done, Now, Playlists};
use siren_store::Kept;
use siren_text::json::Value;
use std::collections::{HashMap, HashSet};
use std::path::PathBuf;
use std::sync::Arc;

pub const FILE: &str = "likes_seen_v1.json";

/// The likes of a service as it lists them.
#[derive(Clone, Debug, Default)]
pub struct Service {
    /// Its name in an [Entry::source].
    pub source: String,
    /// Newest first.
    pub songs: Vec<Entry>,
    /// This is all of the list.
    pub whole: bool,
    /// Its likes came into the app's before a list was kept of them.
    pub taken: bool,
    /// The player's ids of the songs whose like was taken back in the app and which the service was not told of yet.
    pub held: Vec<String>,
}

/// What the services' lists had.
pub struct Seen {
    file: Kept,
    of: Vec<(String, Vec<String>)>,
}

impl Seen {
    /// Reads what is kept in the app's folder [dir].
    pub fn open(dir: impl Into<PathBuf>) -> Seen {
        let mut file = Kept::object(dir.into().join(FILE));
        let of = file.read().map_or_else(Vec::new, |o| {
            let ids = |v: &Value| v.items().iter().map(Value::as_text).collect();
            o.entries().iter().map(|(k, v)| (k.clone(), ids(v))).collect()
        });
        Seen { file, of }
    }

    fn get(&self, source: &str) -> Option<&[String]> {
        self.of.iter().find(|(s, _)| s == source).map(|(_, l)| &**l)
    }

    /// Whether a list of [source] was read before.
    pub fn knows(&self, source: &str) -> bool {
        self.get(source).is_some()
    }

    fn put(&mut self, source: &str, ids: Vec<String>) {
        if self.get(source) == Some(&ids) {
            return;
        }
        self.of.retain(|(s, _)| s != source);
        self.of.push((source.into(), ids));
        self.save();
    }

    /// Signed out of [source]: another account's list is another list.
    pub fn forget(&mut self, source: &str) {
        if self.get(source).is_some() {
            self.of.retain(|(s, _)| s != source);
            self.save();
        }
    }

    fn save(&mut self) {
        let list = |l: &[String]| Value::Array(l.iter().map(|i| Value::from(&**i)).collect());
        let o = Value::Object(self.of.iter().map(|(k, l)| (k.clone(), list(l))).collect());
        // (not written: the file is what it was, and the next read of a list writes it again)
        let _ = self.file.write(&o.written());
    }
}

impl Playlists {
    /// The likes of [s] that the app does not have come in. The first time that is all of them, after the app's own and
    /// in the service's order; later the ones its list did not have before, the newest on top. Nothing goes back to a
    /// service for it ([Done::likes] is empty).
    pub fn take_likes(&mut self, s: Service, seen: &mut Seen, now: &Now) -> Done {
        let songs: Vec<(String, Entry)> = s
            .songs
            .into_iter()
            .filter(|e| !e.uri.is_empty())
            .filter_map(|e| Some((e.track_id()?, e)))
            .collect();
        let mut ids: Vec<String> = songs.iter().map(|(t, _)| t.clone()).collect();
        let before = seen.get(&s.source);
        let first = before.is_none() && !s.taken;
        let old: HashSet<&str> = before.into_iter().flatten().chain(&s.held).map(|i| &**i).collect();

        // each new song goes under the one before it in the service's list, those before all the known ones on top
        let mut have: HashSet<String> = self
            .get(LIKED)
            .map_or_else(HashSet::new, |p| p.tracks.iter().filter_map(|e| e.track_id()).collect());
        let (mut top, mut under): (Vec<Entry>, HashMap<String, Vec<Entry>>) = Default::default();
        let mut last: Option<String> = None;
        let mut count = 0;
        for (t, e) in songs {
            if have.contains(&t) {
                last = Some(t);
            } else if !old.contains(&*t) {
                have.insert(t);
                count += 1;
                match &last {
                    Some(l) if !first => under.entry(l.clone()).or_default().push(e),
                    _ => top.push(e),
                }
            }
        }
        let done = if count == 0 {
            Done::default()
        } else {
            let put = |l: Vec<Entry>| -> Vec<Arc<Entry>> { l.into_iter().map(|e| self.row(LIKED, e, now)).collect() };
            let top = put(top);
            let mut under: HashMap<String, Vec<Arc<Entry>>> = under.into_iter().map(|(t, l)| (t, put(l))).collect();
            self.edit_liked(now, |rows| {
                let mut out: Vec<Arc<Entry>> = Vec::with_capacity(rows.len() + count);
                if first {
                    out.append(rows);
                    out.extend(top);
                } else {
                    out.extend(top);
                    for r in rows.drain(..) {
                        let new = r.track_id().and_then(|t| under.remove(&t));
                        out.push(r);
                        out.extend(new.into_iter().flatten());
                    }
                }
                *rows = out;
            });
            self.saved(Done {
                ok: true,
                count,
                ..Done::default()
            })
        };
        // (after the songs are kept: read again, they are not new)
        if !s.whole {
            let there: HashSet<&String> = ids.iter().collect();
            let more: Vec<String> = seen
                .get(&s.source)
                .unwrap_or_default()
                .iter()
                .filter(|i| !there.contains(i))
                .cloned()
                .collect();
            ids.extend(more);
        }
        seen.put(&s.source, ids);
        done
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use siren_store::Scratch;

    fn now() -> Now {
        Now {
            ms: 5,
            device: "dev".into(),
            liked_name: "Likes".into(),
        }
    }

    fn songs(source: &str, ids: &str) -> Vec<Entry> {
        let one = |i: char| Entry {
            source: source.into(),
            id: i.into(),
            uri: format!("{source}:track:{i}"),
            title: i.into(),
            ..Entry::default()
        };
        ids.chars().map(one).collect()
    }

    fn service(source: &str, ids: &str) -> Service {
        Service {
            source: source.into(),
            songs: songs(source, ids),
            whole: true,
            ..Service::default()
        }
    }

    struct App(Scratch, Playlists, Seen);

    impl App {
        fn new(name: &str) -> App {
            let d = Scratch::new(name);
            let (p, s) = (Playlists::open(d.path(""), &now()).0, Seen::open(d.path("")));
            App(d, p, s)
        }
        fn take(&mut self, s: Service) -> usize {
            let d = self.1.take_likes(s, &mut self.2, &now());
            assert!(d.likes.is_empty() && d.ok == (d.count > 0) && d.news.is_some() == d.ok);
            d.count
        }
        fn tap(&mut self, id: &str) {
            self.1.toggle_liked(songs("spotify", id).remove(0), &now());
        }
        fn liked(&self) -> String {
            self.1
                .get(LIKED)
                .map_or_else(String::new, |p| p.tracks.iter().map(|e| &*e.title).collect())
        }
    }

    /// The sync takes a like from before the likes were deleted for deleted, and the service says when it was given there.
    #[test]
    fn those_that_come_in_after_the_likes_were_deleted_are_later_than_that() {
        let mut a = App::new("likes_deleted");
        a.tap("x");
        a.1.delete(LIKED, &now());
        let mut s = service("spotify", "ba");
        s.songs.iter_mut().for_each(|e| e.at = 1);
        assert_eq!((a.take(s), a.liked()), (2, "ba".into()));
        a.take(service("spotify", "bca"));
        let (p, gone) = (a.1.get(LIKED).unwrap(), a.1.dropped_at(LIKED));
        assert!(gone == 5 && p.tracks.iter().all(|e| e.at > gone), "{:?}", p.tracks);
        assert_eq!(a.liked(), "bca");
    }

    #[test]
    fn the_first_time_all_come_after_the_apps_own_and_then_only_new_ones_on_top() {
        let mut a = App::new("likes");
        a.tap("x");
        assert_eq!((a.take(service("spotify", "cbxa")), a.liked()), (3, "xcba".into()));
        assert_eq!((a.take(service("ytm", "BA")), a.liked()), (2, "xcbaBA".into()));
        a.2 = Seen::open(a.0.path(""));
        assert_eq!(a.take(service("spotify", "cbxa")), 0);
        assert_eq!(
            (a.take(service("spotify", "edcbxa")), a.liked()),
            (2, "edxcbaBA".into())
        );
        assert_eq!((a.take(service("ytm", "CBA")), a.liked()), (1, "CedxcbaBA".into()));
    }

    #[test]
    fn a_like_taken_back_there_stays_and_one_taken_back_here_does_not_return() {
        let mut a = App::new("back");
        a.take(service("spotify", "cba"));
        assert_eq!((a.take(service("spotify", "ca")), a.liked()), (0, "cba".into()));
        a.tap("c");
        // (Spotify's list still has it: it was not told yet)
        assert_eq!((a.take(service("spotify", "ca")), a.liked()), (0, "ba".into()));
        // (told, and liked there once more)
        a.take(service("spotify", "a"));
        assert_eq!((a.take(service("spotify", "ca")), a.liked()), (1, "cba".into()));
        // (given and taken back in the app between two reads)
        let held = Service {
            held: vec!["spotify:d".into()],
            ..service("spotify", "dca")
        };
        assert_eq!((a.take(held), a.liked()), (0, "cba".into()));
    }

    #[test]
    fn likes_taken_before_a_list_was_kept_come_in_where_they_stand() {
        let mut a = App::new("taken");
        "abc".chars().for_each(|c| a.tap(&c.to_string()));
        let s = Service {
            taken: true,
            ..service("spotify", "edcxba")
        };
        assert_eq!((a.take(s), a.liked()), (3, "edcxba".into()));
    }

    #[test]
    fn a_part_of_a_list_forgets_nothing() {
        let mut a = App::new("part");
        a.take(service("ytm", "cba"));
        let part = Service {
            whole: false,
            ..service("ytm", "dc")
        };
        assert_eq!(a.take(part), 1);
        let p =
            a.1.get(LIKED)
                .unwrap()
                .tracks
                .iter()
                .position(|e| e.title == "a")
                .unwrap();
        a.1.remove(LIKED, p, &now());
        assert_eq!((a.take(service("ytm", "dcba")), a.liked()), (0, "dcb".into()));
        a.2.forget("ytm");
        assert_eq!(Seen::open(a.0.path("")).get("ytm"), None);
    }
}
