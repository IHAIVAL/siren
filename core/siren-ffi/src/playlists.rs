//! The shared playlists and the app's likes (siren-sync).

use crate::hold;
use siren_sync::playlists::{Done, News, Now, Playlists};
use siren_sync::{Entry, Playlist};
use siren_text::json;
use std::collections::HashMap;
use std::sync::{Arc, Mutex};

#[uniffi::remote(Record)]
pub struct Entry {
    pub source: String,
    pub id: String,
    pub uri: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub art: String,
    pub artist_uri: String,
    pub album_uri: String,
    pub isrc: String,
    pub duration_ms: i64,
    pub rid: String,
    pub at: i64,
    pub dev: String,
    pub oid: String,
    pub ouri: String,
}

#[uniffi::remote(Record)]
pub struct Now {
    pub ms: i64,
    pub device: String,
    pub liked_name: String,
}

/// A playlist without its songs.
#[derive(uniffi::Record)]
pub struct PlaylistHead {
    pub id: String,
    pub name: String,
    pub desc: String,
    pub cover: String,
    pub name_at: i64,
    pub cover_at: i64,
    pub order_at: i64,
    pub order_by: String,
    pub gone: HashMap<String, i64>,
}

#[derive(uniffi::Record)]
pub struct WholePlaylist {
    pub head: PlaylistHead,
    pub rows: Vec<Entry>,
}

/// A new or changed playlist: [cut] of its rows from [from] on replaced by [rows].
#[derive(uniffi::Record)]
pub struct PlaylistChange {
    pub head: PlaylistHead,
    pub from: u32,
    pub cut: u32,
    pub rows: Vec<Entry>,
}

/// What the screens' copy has to take over: every playlist's id in order, and the changed ones.
#[derive(uniffi::Record)]
pub struct PlaylistNews {
    pub ids: Vec<String>,
    pub changed: Vec<PlaylistChange>,
}

/// A song's like given, or taken back.
#[derive(uniffi::Record)]
pub struct LikeChange {
    pub uri: String,
    pub on: bool,
}

/// What a change came to ([Done]).
#[derive(uniffi::Record)]
pub struct PlaylistDone {
    pub ok: bool,
    pub count: u32,
    pub id: String,
    pub likes: Vec<LikeChange>,
    pub news: Option<PlaylistNews>,
}

/// (the songs go beside it)
fn head(p: Playlist) -> PlaylistHead {
    PlaylistHead {
        id: p.id,
        name: p.name,
        desc: p.desc,
        cover: p.cover,
        name_at: p.name_at,
        cover_at: p.cover_at,
        order_at: p.order_at,
        order_by: p.order_by,
        gone: p.gone.into_iter().collect(),
    }
}

fn rows(l: Vec<Arc<Entry>>) -> Vec<Entry> {
    l.into_iter().map(Arc::unwrap_or_clone).collect()
}

fn whole(mut p: Playlist) -> WholePlaylist {
    WholePlaylist {
        rows: rows(std::mem::take(&mut p.tracks)),
        head: head(p),
    }
}

pub(crate) fn playlist(p: WholePlaylist) -> Playlist {
    let h = p.head;
    Playlist {
        id: h.id,
        name: h.name,
        desc: h.desc,
        cover: h.cover,
        tracks: p.rows.into_iter().map(Arc::new).collect(),
        name_at: h.name_at,
        cover_at: h.cover_at,
        order_at: h.order_at,
        order_by: h.order_by,
        gone: h.gone.into_iter().collect(),
    }
}

fn news(n: News) -> PlaylistNews {
    PlaylistNews {
        ids: n.ids,
        changed: n
            .changed
            .into_iter()
            .map(|c| PlaylistChange {
                head: head(c.head),
                from: c.from as u32,
                cut: c.cut as u32,
                rows: rows(c.rows),
            })
            .collect(),
    }
}

pub(crate) fn done(d: Done) -> PlaylistDone {
    PlaylistDone {
        ok: d.ok,
        count: d.count as u32,
        id: d.id,
        likes: d.likes.into_iter().map(|(uri, on)| LikeChange { uri, on }).collect(),
        news: d.news.map(news),
    }
}

/// files/unified_playlists_v1.json: what is in it, and every change.
#[derive(uniffi::Object)]
pub struct PlaylistFile {
    pub(crate) lists: Arc<Mutex<Playlists>>,
    first: Mutex<Option<News>>,
}

#[uniffi::export]
impl PlaylistFile {
    /// Reads what is kept in the app's folder [dir].
    #[uniffi::constructor]
    pub fn open(dir: String, now: Now) -> Arc<PlaylistFile> {
        let (lists, first) = Playlists::open(dir, &now);
        Arc::new(PlaylistFile {
            lists: Arc::new(Mutex::new(lists)),
            first: Mutex::new(Some(first)),
        })
    }

    /// Everything there is, once.
    pub fn first(&self) -> Option<PlaylistNews> {
        hold(&self.first).take().map(news)
    }

    pub fn create(&self, name: String, desc: String, now: Now) -> PlaylistDone {
        done(hold(&self.lists).create(&name, &desc, &now))
    }

    pub fn rename(&self, id: String, name: String, desc: String, now: Now) -> PlaylistDone {
        done(hold(&self.lists).rename(&id, &name, &desc, &now))
    }

    pub fn delete(&self, id: String, now: Now) -> PlaylistDone {
        done(hold(&self.lists).delete(&id, &now))
    }

    pub fn set_cover(&self, id: String, art: String, now: Now) -> PlaylistDone {
        done(hold(&self.lists).set_cover(&id, &art, &now))
    }

    pub fn cover_from_file(&self, id: String, stamp: i64, now: Now) -> PlaylistDone {
        done(hold(&self.lists).cover_from_file(&id, stamp, &now))
    }

    pub fn make_liked(&self, now: Now) -> PlaylistDone {
        done(hold(&self.lists).make_liked(&now))
    }

    pub fn toggle_liked(&self, e: Entry, now: Now) -> PlaylistDone {
        done(hold(&self.lists).toggle_liked(e, &now))
    }

    pub fn import_liked(&self, es: Vec<Entry>, now: Now) -> PlaylistDone {
        done(hold(&self.lists).import_liked(es, &now))
    }

    pub fn add(&self, id: String, es: Vec<Entry>, now: Now) -> PlaylistDone {
        done(hold(&self.lists).add(&id, es, &now))
    }

    pub fn remove_all(&self, id: String, picked: Vec<u32>, now: Now) -> PlaylistDone {
        done(hold(&self.lists).remove_all(&id, &places(&picked), &now))
    }

    pub fn move_tracks(&self, id: String, picked: Vec<u32>, to: u32, now: Now) -> PlaylistDone {
        done(hold(&self.lists).move_tracks(&id, &places(&picked), to as usize, &now))
    }
}

fn places(l: &[u32]) -> Vec<usize> {
    l.iter().map(|i| *i as usize).collect()
}

impl PlaylistFile {
    pub(crate) fn lists(&self) -> Arc<Mutex<Playlists>> {
        self.lists.clone()
    }
}

#[uniffi::export]
pub fn playlist_entry_json(e: Entry) -> String {
    e.json().written()
}

#[uniffi::export]
pub fn playlist_entry_of(text: String) -> Option<Entry> {
    Entry::from_json(&json::read(&text).ok()?)
}

#[uniffi::export]
pub fn playlist_json(p: WholePlaylist) -> String {
    playlist(p).json().written()
}

#[uniffi::export]
pub fn playlist_of(text: String) -> Option<WholePlaylist> {
    Playlist::from_json(&json::read(&text).ok()?).map(whole)
}
