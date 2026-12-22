//! The signed-in account's library on YouTube Music: liked songs, saved playlists, albums and artists, the account's name
//! and picture, and the playlist edits behind ＋. Signed out the lists are empty and the edits fail with 401.

use super::catalog::{Answer, Catalog};
use super::parse::{self, find, text};
use super::{Item, Kind, add_new};
use siren_text::json::{Object, Value};

const LIKED_SONGS: &str = "FEmusic_liked_videos";
const PLAYLISTS: &str = "FEmusic_liked_playlists";
const ALBUMS: &str = "FEmusic_liked_albums";
/// The artists of the library's songs (the app's "아티스트" in its library).
const ARTISTS: &str = "FEmusic_library_corpus_track_artists";
/// How many pages of a list are read at most (100 rows a page or so).
const MAX_PAGES: usize = 20;

#[derive(Clone, Copy, Debug, PartialEq)]
pub enum List {
    LikedSongs,
    Playlists,
    Albums,
    Artists,
}

/// A playlist's id for edits: a browse id "VLPL…" without its "VL".
pub fn playlist_id(id: &str) -> &str {
    id.strip_prefix("VL").unwrap_or(id)
}

/// The account's name and picture.
#[derive(Clone, Debug, PartialEq)]
pub struct Profile {
    pub name: String,
    pub photo: String,
}

impl Catalog {
    /// One library list, page after page, without the cards that are not the list's (e.g. "새 재생목록").
    pub fn library(&self, list: List, limit: usize) -> Answer<Vec<Item>> {
        if !self.signed_in() {
            return Ok(Vec::new());
        }
        let page = match list {
            List::LikedSongs => LIKED_SONGS,
            List::Playlists => PLAYLISTS,
            List::Albums => ALBUMS,
            List::Artists => ARTISTS,
        };
        let keep = |i: &Item| match list {
            List::LikedSongs => i.playable(),
            // (VLLM: the liked songs)
            List::Playlists => i.kind == Kind::Playlist && i.id != "VLLM",
            List::Albums => i.kind == Kind::Album,
            List::Artists => i.kind == Kind::Artist,
        };
        let mut out = Vec::new();
        let mut res = self.browse(page)?;
        for page in 1.. {
            let rows = parse::items(Some(&res), usize::MAX);
            rows.into_iter().filter(keep).for_each(|i| add_new(&mut out, i));
            let token = parse::continuation(&res);
            if token.is_empty() || out.len() >= limit || page >= MAX_PAGES {
                break;
            }
            match self.more("browse", &token) {
                Ok(next) => res = next,
                Err(_) => break,
            }
        }
        out.truncate(limit);
        if list == List::Artists {
            out.iter_mut().for_each(|i| i.id = parse::normalize_artist_id(&i.id));
        }
        Ok(out)
    }

    /// Read from the account's menu; None when it could not be.
    pub fn profile(&self) -> Option<Profile> {
        let res = self.call("account/account_menu", Object::new(), "").ok()?;
        let header = find(&res, "activeAccountHeaderRenderer")?;
        let photos = header.child("accountPhoto").and_then(|p| p.array("thumbnails"));
        Some(Profile {
            name: text(header.child("accountName")),
            photo: photos.and_then(|p| p.last()).map(|p| p.text("url")).unwrap_or_default(),
        })
    }

    /// Adds a song to the account's playlist (a browse id or a plain id).
    pub fn add_to_playlist(&self, playlist: &str, video_id: &str) -> Answer<()> {
        let add = Object::new()
            .put("action", "ACTION_ADD_VIDEO")
            .put("addedVideoId", video_id)
            .put("dedupeOption", "DEDUPE_OPTION_SKIP");
        let body = Object::new()
            .put("playlistId", playlist_id(playlist))
            .put("actions", Value::Array(vec![add.into()]));
        self.call("browse/edit_playlist", body, "").map(drop)
    }

    /// A new private playlist; its id ("PL…"), empty when YouTube did not say.
    pub fn create_playlist(&self, title: &str, video_ids: &[String]) -> Answer<String> {
        let ids = Value::Array(video_ids.iter().map(|v| (&**v).into()).collect());
        let body = Object::new()
            .put("title", title)
            .put("privacyStatus", "PRIVATE")
            .put_if(!video_ids.is_empty(), "videoIds", ids);
        Ok(self.call("playlist/create", body, "")?.text("playlistId"))
    }
}
