//! One shared playlist as two devices hold it, put together into one (docs/SIREN_LINK_PLAN.md §7):
//!
//!  - rows: both sides' rows (by their row id), less the rows taken out on either side;
//!  - order: the side that last put the songs in another order (then the device id, then the longer list) is the base; the
//!    other side's new rows go right after the row they follow there (at the top when none);
//!  - name and description, cover: the side that set them last;
//!  - the playlist deleted on one side stays deleted unless it was changed after that, and then it is whole again. The
//!    likes are not: they are one list with one id, made again by the next like, so those deleted stay so ([deleted_likes]).
//!
//! The liked songs hold each song once: the same song liked on two devices keeps the smaller row id. So does a song that
//! each of the two put into another playlist while they were apart. Put together in either order, or again with its own result, it gives the same playlist, so devices that change it at once end the same.

use crate::entry::{Entry, LIKED, Playlist};
use crate::in_order;
use siren_text::json::{Object, Value};
use std::borrow::Cow;
use std::cmp::Ordering;
use std::collections::{BTreeMap, HashMap, HashSet};
use std::sync::Arc;

const FORMAT: i32 = 1;

/// A playlist as it is sent: none once it is deleted (when); its copy on Spotify, if made.
#[derive(Clone, Debug, PartialEq)]
pub struct Doc {
    pub id: String,
    pub playlist: Option<Playlist>,
    pub dropped_at: i64,
    pub spotify: String,
}

impl Doc {
    pub fn json(&self) -> Value {
        Object::new()
            .put("v", FORMAT)
            .put("id", &*self.id)
            .put_if(self.dropped_at != 0, "dropped", self.dropped_at)
            .put_if(!self.spotify.is_empty(), "spotify", &*self.spotify)
            .put_some("p", self.playlist.as_ref().map(Playlist::json))
            .into()
    }

    /// None for another format, or without an id.
    pub fn from_json(o: &Value) -> Option<Doc> {
        let id = o.text("id");
        if o.int("v", 0) != FORMAT || id.is_empty() {
            return None;
        }
        Some(Doc {
            playlist: o.child("p").and_then(Playlist::from_json).filter(|p| p.id == id),
            dropped_at: o.long("dropped", 0),
            spotify: o.text("spotify"),
            id,
        })
    }
}

/// The newest change in [p]: its name, cover, order, rows put in or taken out.
pub(crate) fn last_change(p: &Playlist) -> i64 {
    [p.name_at, p.cover_at, p.order_at, 0]
        .into_iter()
        .chain(p.tracks.iter().map(|e| e.at))
        .chain(p.gone.values().copied())
        .max()
        .unwrap_or(0)
}

/// Two copies of one playlist's document (the same id).
pub fn docs(a: &Doc, b: &Doc) -> Doc {
    let dropped_at = a.dropped_at.max(b.dropped_at);
    let out = deleted_likes(a, b, dropped_at);
    // (before the two are put together: a song liked again stays by its new row)
    let (left_a, left_b) = (without(&a.playlist, &out), without(&b.playlist, &out));
    let playlist = match (&left_a, &left_b) {
        (Some(x), Some(y)) => Some(playlists(x, y)),
        (x, y) => x.as_ref().or(y.as_ref()).map(|p| Playlist::clone(p)),
    };
    Doc {
        id: a.id.clone(),
        // (deleted, and nothing changed since: it stays deleted, and only the mark travels)
        playlist: playlist.filter(|p| dropped_at == 0 || last_change(p) > dropped_at),
        dropped_at,
        spotify: [&a.spotify, &b.spotify]
            .into_iter()
            .filter(|s| !s.is_empty())
            .min_by(|x, y| in_order(x, y))
            .cloned()
            .unwrap_or_default(),
    }
}

/// The rows of the likes that were deleted at [dropped_at] with the list: put in by then, and not on the side that knows of
/// it. (That side has such a row only when it came back before CN9c, and was kept since.) They are written down as taken
/// out, so that a Siren from before CN9c takes them out too: else the two would send each other their own for ever.
fn deleted_likes(a: &Doc, b: &Doc, dropped_at: i64) -> BTreeMap<String, i64> {
    let mut out = BTreeMap::new();
    if a.id != LIKED || dropped_at == 0 {
        return out;
    }
    for (d, other) in [(a, b), (b, a)] {
        if other.dropped_at != dropped_at {
            continue;
        }
        let there: HashSet<&str> = rows(other).map(|e| &*e.rid).collect();
        let gone = rows(d).filter(|e| e.at <= dropped_at && !there.contains(&*e.rid));
        out.extend(gone.map(|e| (e.rid.clone(), e.at)));
    }
    out
}

fn rows(d: &Doc) -> impl Iterator<Item = &Arc<Entry>> {
    d.playlist.iter().flat_map(|p| &p.tracks)
}

/// [p] with the rows in [out] taken out.
fn without<'a>(p: &'a Option<Playlist>, out: &BTreeMap<String, i64>) -> Option<Cow<'a, Playlist>> {
    let p = p.as_ref()?;
    if out.is_empty() {
        return Some(Cow::Borrowed(p));
    }
    let mut p = p.clone();
    p.tracks.retain(|e| !out.contains_key(&e.rid));
    for (rid, at) in out {
        let g = p.gone.entry(rid.clone()).or_insert(0);
        *g = (*g).max(*at);
    }
    Some(Cow::Owned(p))
}

pub fn playlists(a: &Playlist, b: &Playlist) -> Playlist {
    let mut gone = a.gone.clone();
    for (k, v) in &b.gone {
        let g = gone.entry(k.clone()).or_insert(0);
        *g = (*g).max(*v);
    }
    if a.id != LIKED {
        // (before the order is settled: put together again with the result, these are gone from the start)
        apart(a, b, &mut gone);
    }
    // (the same row on both sides is the same song; told apart only to stay the same whichever side comes first)
    let mut rows: HashMap<&str, &Arc<Entry>> = HashMap::new();
    for e in a.tracks.iter().chain(&b.tracks) {
        rows.entry(&e.rid)
            .and_modify(|o| {
                if e != *o && in_order(&e.json().written(), &o.json().written()).is_lt() {
                    *o = e;
                }
            })
            .or_insert(e);
    }
    let (base, other) = if order_first(a, b, &gone) { (a, b) } else { (b, a) };
    let mut order: Vec<&str> = Vec::new();
    let mut placed: HashSet<&str> = HashSet::new();
    for e in &base.tracks {
        if !gone.contains_key(&e.rid) && placed.insert(&e.rid) {
            order.push(&e.rid);
        }
    }
    for (i, e) in other.tracks.iter().enumerate() {
        if gone.contains_key(&e.rid) || placed.contains(&*e.rid) {
            continue;
        }
        let at = other.tracks[..i]
            .iter()
            .rev()
            .find(|f| placed.contains(&*f.rid))
            .and_then(|f| order.iter().position(|r| **r == *f.rid))
            .map_or(0, |p| p + 1);
        order.insert(at, &e.rid);
        placed.insert(&e.rid);
    }
    let mut tracks: Vec<Arc<Entry>> = order.iter().map(|r| rows[r].clone()).collect();
    if a.id == LIKED {
        once(&mut tracks, &mut gone);
    }
    let name = |p: &Playlist| format!("{}\n{}", p.name, p.desc);
    let named = if later(a.name_at, &name(a), b.name_at, &name(b)) {
        a
    } else {
        b
    };
    let covered = if later(a.cover_at, &a.cover, b.cover_at, &b.cover) {
        a
    } else {
        b
    };
    Playlist {
        id: a.id.clone(),
        name: named.name.clone(),
        desc: named.desc.clone(),
        cover: covered.cover.clone(),
        tracks,
        name_at: named.name_at,
        cover_at: covered.cover_at,
        order_at: base.order_at,
        order_by: base.order_by.clone(),
        gone,
    }
}

/// Each song once: the row with the smaller id stays, the others are written down as taken out.
fn once(tracks: &mut Vec<Arc<Entry>>, gone: &mut BTreeMap<String, i64>) {
    let mut keep: HashMap<String, Arc<Entry>> = HashMap::new();
    for e in tracks.iter() {
        keep.entry(song(e))
            .and_modify(|o| {
                if in_order(&e.rid, &o.rid).is_lt() {
                    *o = e.clone();
                }
            })
            .or_insert_with(|| e.clone());
    }
    tracks.retain(|e| {
        let w = &keep[&song(e)];
        let stays = Arc::ptr_eq(w, e);
        if !stays {
            let g = gone.entry(e.rid.clone()).or_insert(0);
            *g = (*g).max(e.at).max(w.at);
        }
        stays
    });
}

/// A song each side put in without having heard of the other's row (it stands neither among its rows nor among those taken
/// out there) is there once: of every two such rows the one with the smaller id stays. Twice on one side stays twice.
fn apart(a: &Playlist, b: &Playlist, gone: &mut BTreeMap<String, i64>) {
    let only = |p: &Playlist, other: &Playlist| {
        let heard: HashSet<&str> = other.tracks.iter().map(|e| &*e.rid).collect();
        let mut by_song: HashMap<String, Vec<Arc<Entry>>> = HashMap::new();
        for e in &p.tracks {
            if !heard.contains(&*e.rid) && !gone.contains_key(&e.rid) {
                by_song.entry(song(e)).or_default().push(e.clone());
            }
        }
        for l in by_song.values_mut() {
            l.sort_by(|x, y| in_order(&x.rid, &y.rid));
        }
        by_song
    };
    let (here, mut there) = (only(a, b), only(b, a));
    for (song, mine) in here {
        for (x, y) in mine.into_iter().zip(there.remove(&song).unwrap_or_default()) {
            let out = if in_order(&x.rid, &y.rid).is_lt() { y } else { x };
            gone.insert(out.rid.clone(), out.at);
        }
    }
}

/// One song in a playlist: a song on a phone by its device and number, a music server's by its own id, others by the
/// player's id.
fn song(e: &Entry) -> String {
    if e.is_net() {
        format!("local:{}", e.id)
    } else if e.is_local() {
        format!("local:{}:{}", e.dev, e.id)
    } else {
        e.track_id().unwrap_or_else(|| e.uri.clone())
    }
}

/// Whether [a]'s order is the base: put in order later, else by the device id, else the longer list, else by its rows (the
/// lists without the rows taken out on either side, so a result put together again keeps its own order).
fn order_first(a: &Playlist, b: &Playlist, gone: &BTreeMap<String, i64>) -> bool {
    if a.order_at != b.order_at {
        return a.order_at > b.order_at;
    }
    if a.order_by != b.order_by {
        return in_order(&a.order_by, &b.order_by).is_gt();
    }
    let rows = |p: &Playlist| {
        let mut seen = HashSet::new();
        p.tracks
            .iter()
            .map(|e| e.rid.clone())
            .filter(|r| !gone.contains_key(r) && seen.insert(r.clone()))
            .collect::<Vec<_>>()
    };
    let (x, y) = (rows(a), rows(b));
    if x.len() != y.len() {
        return x.len() > y.len();
    }
    in_order(&x.join(","), &y.join(",")).is_ge()
}

fn later(at1: i64, v1: &str, at2: i64, v2: &str) -> bool {
    at1.cmp(&at2).then_with(|| in_order(v1, v2)) != Ordering::Less
}
