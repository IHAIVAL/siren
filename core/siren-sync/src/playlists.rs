//! The shared playlists and the app's likes, kept in files/unified_playlists_v1.json: what is in them, and every change.
//! The screens keep a copy: each change answers with [News], what of it is new.

use crate::after;
use crate::entry::{Entry, LIKED, Playlist, of_link, of_server};
use crate::merge::last_change;
use siren_store::Kept;
use siren_text::json::{Object, Value};
use siren_text::{is_blank, trim};
use std::collections::{BTreeMap, BTreeSet, HashSet};
use std::fs;
use std::hash::{BuildHasher, Hasher, RandomState};
use std::path::PathBuf;
use std::sync::Arc;

pub const FILE: &str = "unified_playlists_v1.json";
/// The folder of the chosen photos.
const COVERS: &str = "covers";
const FILE_KEY: &str = "file://";

/// Whether a playlist's cover is a photo chosen on this phone.
pub fn is_photo(cover: &str) -> bool {
    let file = cover.split('?').next().unwrap_or_default();
    cover.starts_with(FILE_KEY) && file.contains(&format!("/{COVERS}/"))
}

/// What a change has to know of the outside.
#[derive(Clone, Debug, Default)]
pub struct Now {
    pub ms: i64,
    /// This device's id, written on the rows of songs on this phone and on a new order ("" when it has none).
    pub device: String,
    /// The liked songs' name when their playlist is made.
    pub liked_name: String,
}

/// What a copy of the playlists has to take over to be the same again.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct News {
    /// Every playlist, in order.
    pub ids: Vec<String>,
    pub changed: Vec<Changed>,
}

/// A new or changed playlist: itself without its songs, and [cut] of its rows from [from] on replaced by [rows].
#[derive(Clone, Debug, PartialEq)]
pub struct Changed {
    pub head: Playlist,
    pub from: usize,
    pub cut: usize,
    pub rows: Vec<Arc<Entry>>,
}

/// What a change came to.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Done {
    /// It was done; for [Playlists::toggle_liked], the song is liked now.
    pub ok: bool,
    /// How many songs were put in.
    pub count: usize,
    /// The playlist made ("" none).
    pub id: String,
    /// Songs whose like was given (true) or taken back.
    pub likes: Vec<(String, bool)>,
    /// None: nothing changed.
    pub news: Option<News>,
}

pub struct Playlists {
    dir: PathBuf,
    file: Kept,
    lists: Vec<Arc<Playlist>>,
    /// Playlists deleted here or on another device (id → when), kept so that the sync deletes them everywhere. In the
    /// file as `{"id", "gone"}`.
    dropped: BTreeMap<String, i64>,
    /// What the copy has.
    told: Vec<Arc<Playlist>>,
}

impl Playlists {
    /// Reads what is kept in the app's folder [dir] (its absolute path).
    pub fn open(dir: impl Into<PathBuf>, now: &Now) -> (Playlists, News) {
        let dir = dir.into();
        let mut s = Playlists {
            file: Kept::array(dir.join(FILE)),
            dir,
            lists: Vec::new(),
            dropped: BTreeMap::new(),
            told: Vec::new(),
        };
        let kept = s.file.read();
        let mut named = false;
        for o in kept.iter().flat_map(Value::items).filter(|o| o.is_object()) {
            if o.has("gone") && !o.has("name") {
                let id = o.text("id");
                if !id.is_empty() {
                    s.dropped.insert(id, o.long("gone", 0));
                }
                continue;
            }
            let Some(mut p) = Playlist::from_json(o) else {
                continue;
            };
            p.cover = s.checked_cover(&p);
            // (rows from before the sync get their ids once, and the file is written again)
            for e in p.tracks.iter_mut().filter(|e| e.rid.is_empty()) {
                named = true;
                *e = Arc::new(stamped((**e).clone(), now));
            }
            s.lists.push(Arc::new(p));
        }
        if named {
            s.save();
        }
        let news = s.news();
        (s, news)
    }

    fn save(&mut self) {
        let mut a: Vec<Value> = self.lists.iter().map(|p| p.json()).collect();
        a.extend(
            self.dropped
                .iter()
                .map(|(k, v)| Object::new().put("id", &**k).put("gone", *v).into()),
        );
        // (not written: the file is what it was, and the next change writes it again)
        let _ = self.file.write(&Value::Array(a).written());
    }

    /// What the copy does not have yet.
    fn news(&mut self) -> News {
        let changed = self
            .lists
            .iter()
            .filter_map(|p| {
                let old = self.told.iter().find(|o| o.id == p.id);
                if old.is_some_and(|o| Arc::ptr_eq(o, p)) {
                    return None;
                }
                let before = old.map_or(&[][..], |o| &o.tracks[..]);
                let same = |(a, b): &(&Arc<Entry>, &Arc<Entry>)| Arc::ptr_eq(a, b) || a == b;
                let from = before.iter().zip(&p.tracks).take_while(same).count();
                let end = before[from..]
                    .iter()
                    .rev()
                    .zip(p.tracks[from..].iter().rev())
                    .take_while(same)
                    .count();
                Some(Changed {
                    from,
                    cut: before.len() - from - end,
                    rows: p.tracks[from..p.tracks.len() - end].to_vec(),
                    head: Playlist {
                        id: p.id.clone(),
                        name: p.name.clone(),
                        desc: p.desc.clone(),
                        cover: p.cover.clone(),
                        tracks: Vec::new(),
                        order_by: p.order_by.clone(),
                        gone: p.gone.clone(),
                        ..**p
                    },
                })
            })
            .collect();
        self.told = self.lists.clone();
        News {
            ids: self.lists.iter().map(|p| p.id.clone()).collect(),
            changed,
        }
    }

    /// The change is kept and told.
    pub(crate) fn saved(&mut self, done: Done) -> Done {
        self.save();
        Done {
            news: Some(self.news()),
            ..done
        }
    }

    fn place(&self, id: &str) -> Option<usize> {
        self.lists.iter().position(|p| p.id == id)
    }

    pub fn get(&self, id: &str) -> Option<&Playlist> {
        self.place(id).map(|i| &*self.lists[i])
    }

    pub fn lists(&self) -> &[Arc<Playlist>] {
        &self.lists
    }

    fn edit(&mut self, i: usize, f: impl FnOnce(&mut Playlist)) {
        f(Arc::make_mut(&mut self.lists[i]));
    }

    /// A new playlist on top; not ok without a name.
    pub fn create(&mut self, name: &str, desc: &str, now: &Now) -> Done {
        if is_blank(name) {
            return Done::default();
        }
        let id = format!("upl_{:012x}", random() >> 16);
        let p = Playlist {
            id: id.clone(),
            name: trim(name).into(),
            desc: trim(desc).into(),
            name_at: now.ms,
            ..Playlist::default()
        };
        self.lists.insert(0, Arc::new(p));
        self.saved(Done {
            ok: true,
            id,
            ..Done::default()
        })
    }

    pub fn rename(&mut self, id: &str, name: &str, desc: &str, now: &Now) -> Done {
        let Some(i) = self.place(id).filter(|_| !is_blank(name)) else {
            return Done::default();
        };
        self.edit(i, |p| {
            p.name = trim(name).into();
            p.desc = trim(desc).into();
            p.name_at = after(now.ms, p.name_at);
        });
        self.saved(ok())
    }

    pub fn delete(&mut self, id: &str, now: &Now) -> Done {
        let Some(i) = self.place(id) else {
            return Done::default();
        };
        // (never before what was deleted: another device's clock may run ahead of this one's)
        let at = now.ms.max(last_change(&self.lists.remove(i)));
        self.dropped.insert(id.into(), at);
        let done = self.saved(ok());
        let _ = fs::remove_file(self.cover_file(id));
        done
    }

    /// Where [id]'s chosen photo is kept.
    fn cover_file(&self, id: &str) -> PathBuf {
        self.dir.join(COVERS).join(format!("{id}.jpg"))
    }

    fn cover_key(&self, id: &str, stamp: &str) -> String {
        format!("{FILE_KEY}{}?v={stamp}", self.cover_file(id).display())
    }

    /// A stored cover as it can be shown: a photo's key points at this folder's file again (the app's folder may have moved)
    /// and is dropped when the file is gone; anything else as it is.
    fn checked_cover(&self, p: &Playlist) -> String {
        // (a phone album's own cover chosen from the songs is a "file://" key too, but of another file)
        let file = p.cover.split('?').next().unwrap_or_default();
        if !p.cover.starts_with(FILE_KEY) || !file.ends_with(&format!("/{COVERS}/{}.jpg", p.id)) {
            return p.cover.clone();
        }
        if !self.cover_file(&p.id).is_file() {
            return String::new();
        }
        self.cover_key(&p.id, p.cover.rsplit_once("?v=").map_or("0", |(_, v)| v))
    }

    /// [id]'s cover is one of its songs' pictures, or the first song's again ([art] ""); a photo chosen before is deleted.
    /// Not ok for anything else.
    pub fn set_cover(&mut self, id: &str, art: &str, now: &Now) -> Done {
        let Some(i) = self.place(id) else {
            return Done::default();
        };
        if !art.is_empty() && !self.lists[i].tracks.iter().any(|e| e.art == art) {
            return Done::default();
        }
        let _ = fs::remove_file(self.cover_file(id));
        if self.lists[i].cover == art {
            return ok();
        }
        self.edit(i, |p| {
            p.cover = art.into();
            p.cover_at = after(now.ms, p.cover_at);
        });
        self.saved(ok())
    }

    /// [id]'s cover is the photo just written to its file; [stamp]: in its key, another for every photo. Not ok when the file
    /// is not there.
    pub fn cover_from_file(&mut self, id: &str, stamp: i64, now: &Now) -> Done {
        let there = fs::metadata(self.cover_file(id)).is_ok_and(|m| m.is_file() && m.len() > 0);
        let Some(i) = self.place(id).filter(|_| there) else {
            return Done::default();
        };
        let key = self.cover_key(id, &stamp.to_string());
        self.edit(i, |p| {
            p.cover = key;
            p.cover_at = after(now.ms, p.cover_at);
        });
        self.saved(ok())
    }

    /// The liked songs' playlist's place, made on top when it is not there.
    fn liked_place(&mut self, now: &Now) -> usize {
        self.place(LIKED).unwrap_or_else(|| {
            // (made again after they were deleted: later than that, or the sync takes the new likes for deleted too)
            let gone = self.dropped_at(LIKED);
            let p = Playlist {
                id: LIKED.into(),
                name: now.liked_name.clone(),
                name_at: if gone == 0 { 0 } else { after(now.ms, gone) },
                ..Playlist::default()
            };
            self.lists.insert(0, Arc::new(p));
            0
        })
    }

    /// [e] as it is put into [id]. A like is later than the last time the likes were deleted ([crate::merge::docs] takes
    /// those before it for deleted), whatever day the service it comes from says.
    pub(crate) fn row(&self, id: &str, e: Entry, now: &Now) -> Arc<Entry> {
        let mut e = stamped(e, now);
        let gone = if id == LIKED { self.dropped_at(LIKED) } else { 0 };
        if gone != 0 && e.at <= gone {
            e.at = after(now.ms, gone);
        }
        Arc::new(e)
    }

    /// The app's likes changed by [f].
    pub(crate) fn edit_liked(&mut self, now: &Now, f: impl FnOnce(&mut Vec<Arc<Entry>>)) {
        let i = self.liked_place(now);
        self.edit(i, |p| f(&mut p.tracks));
    }

    /// The liked songs' playlist is made when it is not there.
    pub fn make_liked(&mut self, now: &Now) -> Done {
        if self.place(LIKED).is_some() {
            return ok();
        }
        self.liked_place(now);
        self.saved(ok())
    }

    /// Likes [e] in the app (newest first), or takes the like back.
    pub fn toggle_liked(&mut self, e: Entry, now: &Now) -> Done {
        let Some(t) = e.track_id() else {
            return Done::default();
        };
        if let Some(i) = self.place(LIKED) {
            let p = &self.lists[i];
            let rows = places(p, |e| e.track_id().as_ref() == Some(&t));
            if !rows.is_empty() {
                let likes = rows.iter().map(|r| (p.tracks[*r].uri.clone(), false)).collect();
                self.take_out(i, &rows, now);
                return self.saved(Done {
                    likes,
                    ..Done::default()
                });
            }
        }
        if e.uri.is_empty() {
            return Done::default();
        }
        let uri = e.uri.clone();
        let i = self.liked_place(now);
        let row = self.row(LIKED, e, now);
        self.edit(i, |p| p.tracks.insert(0, row));
        self.saved(Done {
            ok: true,
            likes: vec![(uri, true)],
            ..Done::default()
        })
    }

    /// Spotify's own liked songs taken into the app's likes, after the app's own and in Spotify's order; those already liked
    /// here are left as they are.
    pub fn import_liked(&mut self, es: Vec<Entry>, now: &Now) -> Done {
        let mut have: HashSet<String> = self
            .get(LIKED)
            .map(|p| p.tracks.iter().filter_map(|e| e.track_id()).collect())
            .unwrap_or_default();
        let add: Vec<Entry> = es
            .into_iter()
            .filter(|e| !e.uri.is_empty() && e.track_id().is_some_and(|t| have.insert(t)))
            .collect();
        if add.is_empty() {
            return Done::default();
        }
        let i = self.liked_place(now);
        self.append(i, add, now)
    }

    /// Several songs put in at the end, those without a uri left out.
    pub fn add(&mut self, id: &str, es: Vec<Entry>, now: &Now) -> Done {
        let add: Vec<Entry> = es.into_iter().filter(|e| !e.uri.is_empty()).collect();
        let Some(i) = self.place(id).filter(|_| !add.is_empty()) else {
            return Done::default();
        };
        self.append(i, add, now)
    }

    fn append(&mut self, i: usize, add: Vec<Entry>, now: &Now) -> Done {
        let count = add.len();
        let id = self.lists[i].id.clone();
        let add: Vec<_> = add.into_iter().map(|e| self.row(&id, e, now)).collect();
        self.edit(i, |p| p.tracks.extend(add));
        self.saved(Done {
            ok: true,
            count,
            ..Done::default()
        })
    }

    /// The song at [index] taken out ([Done::likes]: its like, from the liked songs).
    pub fn remove(&mut self, id: &str, index: usize, now: &Now) -> Done {
        self.remove_all(id, &[index], now)
    }

    /// The songs at [picked] taken out in one change; places that are none are passed over.
    pub fn remove_all(&mut self, id: &str, picked: &[usize], now: &Now) -> Done {
        let Some(i) = self.place(id) else {
            return Done::default();
        };
        let tracks = &self.lists[i].tracks;
        let picked: BTreeSet<usize> = picked.iter().copied().filter(|r| *r < tracks.len()).collect();
        if picked.is_empty() {
            return Done::default();
        }
        let rids: HashSet<&str> = picked
            .iter()
            .map(|r| tracks[*r].rid.as_str())
            .filter(|r| !r.is_empty())
            .collect();
        let rows: Vec<usize> = (0..tracks.len())
            .filter(|r| picked.contains(r) || rids.contains(tracks[*r].rid.as_str()))
            .collect();
        let likes = if id == LIKED {
            picked.iter().map(|r| (tracks[*r].uri.clone(), false)).collect()
        } else {
            Vec::new()
        };
        self.take_out(i, &rows, now);
        self.saved(Done {
            ok: true,
            count: rows.len(),
            likes,
            ..Done::default()
        })
    }

    /// The rows at [rows] taken out, and written down as gone for the sync.
    fn take_out(&mut self, i: usize, rows: &[usize], now: &Now) {
        self.edit(i, |p| {
            for r in rows.iter().rev() {
                let e = p.tracks.remove(*r);
                if !e.rid.is_empty() {
                    p.gone.insert(e.rid.clone(), after(now.ms, e.at));
                }
            }
        });
    }

    pub fn move_track(&mut self, id: &str, from: usize, to: usize, now: &Now) -> Done {
        self.move_tracks(id, &[from], to, now)
    }

    /// The songs at [picked] put together, in the order they stand in, so that [to] of the others are before them.
    pub fn move_tracks(&mut self, id: &str, picked: &[usize], to: usize, now: &Now) -> Done {
        let Some(i) = self.place(id) else {
            return Done::default();
        };
        let n = self.lists[i].tracks.len();
        let picked: BTreeSet<usize> = picked.iter().copied().collect();
        if picked.is_empty() || picked.iter().any(|r| *r >= n) || to > n - picked.len() {
            return Done::default();
        }
        let mut order: Vec<usize> = (0..n).filter(|r| !picked.contains(r)).collect();
        order.splice(to..to, picked);
        if order.is_sorted() {
            return Done::default();
        }
        self.edit(i, |p| {
            p.tracks = order.iter().map(|r| p.tracks[*r].clone()).collect();
            p.order_at = after(now.ms, p.order_at);
            p.order_by = now.device.clone();
        });
        self.saved(ok())
    }

    // ---- the sync's side (docs/SIREN_LINK_PLAN.md §7)

    /// Every playlist known here: kept ones, then deleted ones.
    pub fn sync_ids(&self) -> Vec<String> {
        let mut ids: Vec<String> = self.lists.iter().map(|p| p.id.clone()).collect();
        for id in self.dropped.keys() {
            if self.place(id).is_none() {
                ids.push(id.clone());
            }
        }
        ids
    }

    /// When [id] was deleted (0: never).
    pub fn dropped_at(&self, id: &str) -> i64 {
        self.dropped.get(id).copied().unwrap_or(0)
    }

    /// Another device's change, put together with what is here ([crate::merge]): [p] is the playlist now (None: it is
    /// deleted), deleted last at [dropped_at] (0: never). A new playlist goes on top, under the liked songs, which keep the
    /// name they have here.
    pub fn apply(&mut self, id: &str, p: Option<Playlist>, dropped_at: i64, now: &Now) -> Done {
        if dropped_at > 0 {
            self.dropped.insert(id.into(), dropped_at);
        } else {
            self.dropped.remove(id);
        }
        let i = self.place(id);
        match p {
            None => {
                if let Some(i) = i {
                    self.lists.remove(i);
                    let _ = fs::remove_file(self.cover_file(id));
                }
            }
            Some(mut p) => {
                if id == LIKED {
                    p.name = i.map_or_else(|| now.liked_name.clone(), |i| self.lists[i].name.clone());
                }
                p.cover = self.checked_cover(&p);
                match i {
                    Some(i) => self.lists[i] = Arc::new(p),
                    None => {
                        let under = id != LIKED && self.lists.first().is_some_and(|f| f.id == LIKED);
                        self.lists.insert(usize::from(under), Arc::new(p));
                    }
                }
            }
        }
        self.saved(ok())
    }
}

fn ok() -> Done {
    Done {
        ok: true,
        ..Done::default()
    }
}

fn places(p: &Playlist, is: impl Fn(&Entry) -> bool) -> Vec<usize> {
    (0..p.tracks.len()).filter(|i| is(&p.tracks[*i])).collect()
}

/// A row about to be put in: a fresh row id, when, and (a song on this phone) this device's.
fn stamped(mut e: Entry, now: &Now) -> Entry {
    e.rid = row_id();
    if e.at == 0 {
        e.at = now.ms;
    }
    if of_server(&e.id) {
        e.dev.clear();
    } else if e.is_local() && e.dev.is_empty() && e.oid.is_empty() && of_link(&e.id).is_none() {
        e.dev = now.device.clone();
    }
    e
}

/// 10 random characters.
fn row_id() -> String {
    const CHARS: &[u8; 32] = b"abcdefghijkmnpqrstuvwxyz23456789";
    let r = random();
    (0..10).map(|i| CHARS[(r >> (i * 5)) as usize & 31] as char).collect()
}

/// 64 random bits: the standard library's hash keys come from the system's random numbers, and each asked for is another.
fn random() -> u64 {
    RandomState::new().build_hasher().finish()
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::merge::{Doc, docs};
    use siren_store::Scratch;

    fn now(ms: i64) -> Now {
        Now {
            ms,
            device: "dev".into(),
            liked_name: "Likes".into(),
        }
    }

    fn song(n: usize) -> Entry {
        Entry {
            source: "spotify".into(),
            id: format!("s{n}"),
            uri: format!("spotify:track:s{n}"),
            title: format!("Song {n}"),
            art: format!("pic{n}"),
            ..Entry::default()
        }
    }

    /// The screens' copy, kept by the news alone.
    #[derive(Default)]
    struct Copy(Vec<Playlist>);

    impl Copy {
        fn take(&mut self, n: &News) {
            let mut lists: Vec<Playlist> = Vec::new();
            for id in &n.ids {
                let mut p = self.0.iter().find(|p| p.id == *id).cloned().unwrap_or_default();
                if let Some(c) = n.changed.iter().find(|c| c.head.id == *id) {
                    let mut tracks = std::mem::take(&mut p.tracks);
                    tracks.splice(c.from..c.from + c.cut, c.rows.iter().cloned());
                    p = Playlist {
                        tracks,
                        ..c.head.clone()
                    };
                }
                lists.push(p);
            }
            self.0 = lists;
        }

        fn is(&self, s: &Playlists) -> bool {
            self.0.len() == s.lists.len() && self.0.iter().zip(&s.lists).all(|(a, b)| *a == **b)
        }
    }

    fn uris(p: &Playlist) -> Vec<&str> {
        p.tracks.iter().map(|e| &e.uri[14..]).collect()
    }

    #[test]
    fn a_copy_kept_by_the_news_is_what_is_kept_here_and_in_the_file() {
        let d = Scratch::new("playlists");
        let (mut s, news) = Playlists::open(d.path(""), &now(1));
        let mut copy = Copy::default();
        copy.take(&news);
        let mut r = random();
        let mut next = |n: usize| {
            r = r.wrapping_mul(6364136223846793005).wrapping_add(1442695040888963407);
            (r >> 33) as usize % n
        };
        for i in 0..400 {
            let t = now(10 + i);
            let ids = s.sync_ids();
            let id = if ids.is_empty() {
                LIKED.to_owned()
            } else {
                ids[next(ids.len())].clone()
            };
            let n = s.get(&id).map_or(0, |p| p.tracks.len());
            let done = match next(12) {
                0 => s.create("  Mix ", "d", &t),
                1 => s.rename(&id, "Other", "", &t),
                2 if next(4) == 0 => s.delete(&id, &t),
                3 | 4 => s.toggle_liked(song(next(9)), &t),
                5 => s.add(&id, (0..next(5)).map(song).collect(), &t),
                6 => s.import_liked((0..next(9)).map(song).collect(), &t),
                7 if n > 0 => s.remove(&id, next(n), &t),
                8 if n > 0 => s.remove_all(&id, &[next(n), next(n), next(n + 2)], &t),
                9 if n > 0 => s.move_track(&id, next(n), next(n), &t),
                10 if n > 0 => s.move_tracks(&id, &[next(n), next(n)], next(n), &t),
                11 => s.set_cover(&id, &format!("pic{}", next(5)), &t),
                _ => {
                    let p = s.get(&id).cloned();
                    s.apply(&id, p, next(2) as i64, &t)
                }
            };
            if let Some(n) = &done.news {
                copy.take(n);
            }
            assert!(copy.is(&s), "step {i}");
        }
        let (again, news) = Playlists::open(d.path(""), &now(999));
        assert_eq!((&again.lists, &again.dropped), (&s.lists, &s.dropped));
        let mut fresh = Copy::default();
        fresh.take(&news);
        assert!(fresh.is(&s));
    }

    #[test]
    fn songs_picked_together_go_and_move_as_one_change() {
        let d = Scratch::new("playlists");
        let (mut s, _) = Playlists::open(d.path(""), &now(1));
        s.create("Mix", "", &now(2));
        let id = s.sync_ids()[0].clone();
        s.add(&id, (0..6).map(song).collect(), &now(3));
        let order = |s: &Playlists| uris(s.get(&id).unwrap()).concat().replace('s', "");

        // (however they were picked, they keep the order they stood in)
        assert!(s.move_tracks(&id, &[4, 1], 0, &now(4)).ok);
        assert_eq!(order(&s), "140235");
        assert_eq!(s.get(&id).unwrap().order_at, 4);
        assert!(s.move_tracks(&id, &[0, 1], 4, &now(5)).ok);
        assert_eq!(order(&s), "023514");
        // (where they are already, past the end, or none of them)
        assert!(!s.move_tracks(&id, &[4, 5], 4, &now(6)).ok);
        assert!(!s.move_tracks(&id, &[0, 1], 5, &now(6)).ok);
        assert!(!s.move_tracks(&id, &[0, 6], 1, &now(6)).ok);
        assert!(!s.move_tracks(&id, &[], 1, &now(6)).ok);
        assert_eq!(s.get(&id).unwrap().order_at, 5);

        let gone = s.remove_all(&id, &[5, 0, 9, 0], &now(7));
        assert!(gone.ok && gone.count == 2 && gone.likes.is_empty());
        assert_eq!(order(&s), "2351");
        assert_eq!(s.get(&id).unwrap().gone.len(), 2);
        assert!(!s.remove_all(&id, &[4], &now(8)).ok);

        // (out of the liked songs, each is a like taken back)
        s.import_liked((0..3).map(song).collect(), &now(9));
        let first = s.get(LIKED).unwrap().tracks[0].uri.clone();
        let last = s.get(LIKED).unwrap().tracks[2].uri.clone();
        assert_eq!(
            s.remove_all(LIKED, &[2, 0], &now(10)).likes,
            vec![(first, false), (last, false)]
        );
    }

    #[test]
    fn one_like_of_many_tells_one_row() {
        let d = Scratch::new("news");
        let (mut s, _) = Playlists::open(d.path(""), &now(1));
        assert_eq!(s.import_liked((0..3000).map(song).collect(), &now(2)).count, 3000);
        let done = s.toggle_liked(song(5000), &now(3));
        let c = &done.news.unwrap().changed[0];
        assert_eq!((c.from, c.cut, c.rows.len()), (0, 0, 1));
        let done = s.toggle_liked(song(1500), &now(4));
        assert_eq!(
            (done.ok, &done.likes[..]),
            (false, &[("spotify:track:s1500".into(), false)][..])
        );
        let c = &done.news.unwrap().changed[0];
        assert_eq!((c.from, c.cut, c.rows.len(), c.head.gone.len()), (1501, 1, 0, 1));
    }

    /// User's spec 01-02 §12.2, "삭제된 항목의 재등장 방지": this device's clock runs behind another's, whose song was put in "later"
    /// than the playlist was deleted, and the playlist was back.
    #[test]
    fn a_playlist_deleted_on_a_device_whose_clock_is_behind_stays_deleted() {
        let d = Scratch::new("behind");
        let (mut s, _) = Playlists::open(d.path(""), &now(1));
        let id = s.create("Mix", "", &now(100)).id;
        s.add(&id, vec![song(1)], &now(5_000));
        let doc = |p: Option<Playlist>, dropped_at| Doc {
            id: id.clone(),
            playlist: p,
            dropped_at,
            spotify: String::new(),
        };
        let theirs = doc(s.get(&id).cloned(), 0);
        s.delete(&id, &now(200));
        let mine = doc(None, s.dropped_at(&id));
        assert_eq!(docs(&mine, &theirs).playlist, None);
        assert_eq!(docs(&theirs, &mine).playlist, None);
        // (a song the other put in without having heard of the delete still brings it back)
        let mut p = theirs.playlist.clone().unwrap();
        p.tracks.push(Arc::new(Entry {
            rid: "new".into(),
            at: 5_001,
            ..song(2)
        }));
        assert!(docs(&mine, &doc(Some(p), 0)).playlist.is_some());
    }

    #[test]
    fn a_file_from_before_the_row_ids_is_read_and_gets_them_once() {
        let d = Scratch::new("old");
        let f = d.path(FILE);
        fs::write(&f, r#"[{"id":"upl_a","name":"Mix","tracks":[{"source":"spotify","id":"1","uri":"spotify:track:1","title":"A/B"},
            {"source":"local","id":"7","uri":"content:\/\/7"},{"source":"ytm","uri":"ytm:short"},{"title":"no uri"}]},{"id":"upl_b","gone":5},{"name":"no id"}]"#).unwrap();
        let (s, news) = Playlists::open(d.path(""), &now(9));
        let p = s.get("upl_a").unwrap();
        assert_eq!(
            p.tracks
                .iter()
                .map(|e| (&*e.title, e.at, &*e.dev, e.rid.len()))
                .collect::<Vec<_>>(),
            [("A/B", 9, "", 10), ("", 9, "dev", 10)]
        );
        assert_eq!((s.dropped_at("upl_b"), news.ids.len()), (5, 1));
        let text = fs::read_to_string(&f).unwrap();
        let (again, _) = Playlists::open(d.path(""), &now(10));
        assert_eq!((again.get("upl_a"), fs::read_to_string(&f).unwrap()), (Some(p), text));
    }

    #[test]
    fn a_file_cut_short_keeps_its_songs_and_the_broken_copy() {
        let d = Scratch::new("cut");
        let (mut s, _) = Playlists::open(d.path(""), &now(1));
        s.create("One", "", &now(2));
        let id = s.create("Two", "", &now(3)).id;
        s.add(&id, (0..5).map(song).collect(), &now(4));
        let whole = fs::read_to_string(d.path(FILE)).unwrap();
        let cut = &whole[..whole.find("Song 3").unwrap()];
        fs::write(d.path(FILE), cut).unwrap();
        let (mut s, _) = Playlists::open(d.path(""), &now(5));
        assert_eq!(uris(s.get(&id).unwrap()), ["s0", "s1", "s2"]);
        // (read only: the file is left as it is until something is changed)
        assert_eq!(fs::read_to_string(d.path(FILE)).unwrap(), cut);
        s.toggle_liked(song(9), &now(6));
        assert_eq!(fs::read_to_string(d.path(&format!("{FILE}.broken"))).unwrap(), cut);
        let (s, _) = Playlists::open(d.path(""), &now(7));
        assert_eq!((s.lists.len(), uris(s.get(&id).unwrap()).len()), (2, 3));
    }

    #[test]
    fn a_chosen_photo_follows_the_folder() {
        let d = Scratch::new("cover");
        let (mut s, _) = Playlists::open(d.path(""), &now(1));
        let id = s.create("One", "", &now(2)).id;
        assert!(!s.cover_from_file(&id, 7, &now(3)).ok);
        fs::create_dir(d.path(COVERS)).unwrap();
        fs::write(s.cover_file(&id), "x").unwrap();
        assert!(s.cover_from_file(&id, 7, &now(3)).ok);
        let there = s.get(&id).unwrap().cover.clone();
        assert!(there.starts_with("file:///") && there.ends_with(&format!("/covers/{id}.jpg?v=7")));
        let text = fs::read_to_string(d.path(FILE)).unwrap();
        fs::write(d.path(FILE), text.replace("siren-cover", "elsewhere")).unwrap();
        let (s, _) = Playlists::open(d.path(""), &now(4));
        assert_eq!(s.get(&id).unwrap().cover, there);
        fs::remove_file(s.cover_file(&id)).unwrap();
        let (s, _) = Playlists::open(d.path(""), &now(5));
        assert_eq!(s.get(&id).unwrap().cover, "");
    }

    #[test]
    fn row_ids_are_ten_characters_each_another() {
        let ids: HashSet<String> = (0..10_000).map(|_| row_id()).collect();
        assert!(ids.len() == 10_000 && ids.iter().all(|i| i.len() == 10));
    }
}
