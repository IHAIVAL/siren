//! The sources' libraries as one: the same song, album or artist in one row, and the likes given in the services' own apps
//! (siren-match, siren-sync).

use crate::hold;
use crate::kept::SongLinkFile;
use crate::playlists::{PlaylistDone, PlaylistFile, done};
use siren_match::library::{self, Item};
use siren_sync::Entry;
use siren_sync::likes::{Seen, Service as LikeService};
use siren_sync::playlists::Now;
use std::sync::{Arc, Mutex};

#[uniffi::remote(Record)]
pub struct Item {
    pub id: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub isrc: String,
    pub duration_ms: i64,
}

fn places(groups: Vec<Vec<usize>>) -> Vec<Vec<u32>> {
    groups
        .into_iter()
        .map(|g| g.into_iter().map(|i| i as u32).collect())
        .collect()
}

/// The rows to show for the albums `rows` of several sources: each the places of one album.
#[uniffi::export]
pub fn library_albums(rows: Vec<Item>) -> Vec<Vec<u32>> {
    places(library::albums(&rows))
}

/// [`library_albums`] of artists (their names in [`Item::title`]).
#[uniffi::export]
pub fn library_artists(rows: Vec<Item>) -> Vec<Vec<u32>> {
    places(library::artists(&rows))
}

/// [`library_albums`] of songs; [links]: the pairs already found.
#[uniffi::export]
pub fn library_songs(rows: Vec<Item>, links: Option<Arc<SongLinkFile>>) -> Vec<Vec<u32>> {
    let links = links.map(|l| l.links());
    let links = links.as_deref().map(hold);
    places(library::songs(&rows, links.as_deref()))
}

/// The places in [found] of another source's albums that may be [want], by a name in the other script.
#[uniffi::export]
pub fn library_maybe_album(want: Item, found: Vec<Item>) -> Vec<u32> {
    library::maybe_album(&want, &found)
        .into_iter()
        .map(|i| i as u32)
        .collect()
}

/// Two albums' songs are the same.
#[uniffi::export]
pub fn library_same_tracks(a: Vec<Item>, b: Vec<Item>) -> bool {
    library::same_tracks(&a, &b)
}

/// The place in [found] of a song that is [song] by the artist [name].
#[uniffi::export]
pub fn library_artist_by_song(name: String, song: Item, found: Vec<Item>) -> Option<u32> {
    library::artist_by_song(&name, &song, &found).map(|i| i as u32)
}

#[uniffi::remote(Record)]
pub struct LikeService {
    pub source: String,
    pub songs: Vec<Entry>,
    pub whole: bool,
    pub taken: bool,
    pub held: Vec<String>,
}

/// files/likes_seen_v1.json: what the services' liked songs were when they were last read.
#[derive(uniffi::Object)]
pub struct SeenLikes(Mutex<Seen>);

#[uniffi::export]
impl SeenLikes {
    /// Reads what is kept in the app's folder [dir].
    #[uniffi::constructor]
    pub fn open(dir: String) -> Arc<SeenLikes> {
        Arc::new(SeenLikes(Mutex::new(Seen::open(dir))))
    }

    /// Whether a list of [source] was read before.
    pub fn knows(&self, source: String) -> bool {
        hold(&self.0).knows(&source)
    }

    /// Signed out of [source].
    pub fn forget(&self, source: String) {
        hold(&self.0).forget(&source);
    }
}

#[uniffi::export]
impl PlaylistFile {
    /// The rows to show for the playlist [id] with the same song of several sources in one: each the places of its rows.
    pub fn together(&self, id: String, links: Option<Arc<SongLinkFile>>) -> Vec<Vec<u32>> {
        let rows: Vec<Item> = hold(&self.lists)
            .get(&id)
            .map_or_else(Vec::new, |p| p.tracks.iter().map(|e| item(e)).collect());
        library_songs(rows, links)
    }

    /// The likes given in a service's own app come into the app's.
    pub fn take_likes(&self, s: LikeService, seen: Arc<SeenLikes>, now: Now) -> PlaylistDone {
        done(hold(&self.lists).take_likes(s, &mut hold(&seen.0), &now))
    }
}

fn item(e: &Entry) -> Item {
    Item {
        id: e.track_id().unwrap_or_default(),
        title: e.title.clone(),
        artist: e.artist.clone(),
        album: e.album.clone(),
        isrc: e.isrc.clone(),
        duration_ms: e.duration_ms,
    }
}
