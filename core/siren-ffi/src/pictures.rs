//! Pictures, moving covers' files and the search field's suggestions (siren-sources).

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};

use siren_sources::clips::{self, Canvas as CanvasLine, CanvasRecord, Fetched as ClipFetched};
use siren_sources::ytm::art;
use siren_sources::{pictures, suggest};

use crate::hold;
use crate::net::SourceNet;

#[uniffi::remote(Enum)]
pub enum ClipFetched {
    Ok,
    TooBig,
    Failed,
}

#[uniffi::remote(Record)]
pub struct CanvasLine {
    pub has: bool,
    pub w: i32,
    pub h: i32,
    pub at: i64,
    pub above: i32,
    pub below: i32,
    pub note: Option<String>,
    pub rules: i32,
    pub tries: i32,
}

#[uniffi::export]
impl SourceNet {
    /// A page's picture: its bytes from `dir`, or asked for and kept there.
    pub fn picture(&self, url: String, dir: Option<String>) -> Option<Vec<u8>> {
        pictures::picture(&*self.0, &url, dir.as_deref().map(Path::new))
    }

    /// The player's cover, as large as the source has it.
    pub fn cover(&self, url: String, dir: String) -> Option<Vec<u8>> {
        pictures::cover(&*self.0, &url, Some(Path::new(&dir)))
    }

    /// A moving cover's file into `to`, when it is at most `most` bytes.
    pub fn clip(&self, url: String, to: String, most: i64) -> ClipFetched {
        clips::fetch(&*self.0, &url, Path::new(&to), most as usize)
    }

    pub fn suggest(&self, typed: String, language: String) -> Vec<String> {
        suggest::suggest(&*self.0, &typed, &language)
    }
}

// ---- YouTube Music's pictures

#[uniffi::export]
pub fn ytm_art_video(url: String) -> Option<String> {
    art::video_id(&url).map(String::from)
}

#[uniffi::export]
pub fn ytm_art_wide(id: String) -> Option<String> {
    art::wide(&id)
}

#[uniffi::export]
pub fn ytm_art_big(url: String) -> String {
    art::big(&url)
}

#[uniffi::export]
pub fn ytm_art_steps(url: String) -> Vec<String> {
    art::steps(&url)
}

#[uniffi::export]
pub fn ytm_art_best(url: String) -> Vec<String> {
    art::best(&url)
}

#[derive(uniffi::Record)]
pub struct ArtSquare {
    pub left: i32,
    pub top: i32,
    pub side: i32,
}

#[uniffi::export]
pub fn ytm_art_square(w: i32, h: i32) -> ArtSquare {
    let (left, top, side) = art::square(w, h);
    ArtSquare { left, top, side }
}

// ---- which songs have a Canvas

#[uniffi::export]
pub fn canvas_allowed(url: String) -> bool {
    clips::canvas_allowed(&url)
}

/// An address the preview feed may take a song's 30 seconds from.
#[uniffi::export]
pub fn preview_allowed(url: String) -> bool {
    clips::preview_allowed(&url)
}

/// The Canvas record, one JSON file.
#[derive(uniffi::Object)]
pub struct CanvasFile(Mutex<CanvasRecord>);

#[uniffi::export]
impl CanvasFile {
    /// `rules`: the version of the black bands' rules in force.
    #[uniffi::constructor]
    pub fn open(path: String, rules: i32) -> Arc<CanvasFile> {
        Arc::new(CanvasFile(Mutex::new(CanvasRecord::open(PathBuf::from(path), rules))))
    }

    pub fn get(&self, song: String) -> Option<CanvasLine> {
        hold(&self.0).get(&song).cloned()
    }

    pub fn all(&self) -> HashMap<String, CanvasLine> {
        let file = hold(&self.0);
        file.songs().iter().map(|(k, c)| (k.clone(), c.clone())).collect()
    }

    pub fn put(&self, song: String, line: CanvasLine) {
        hold(&self.0).put(song, line);
    }

    pub fn put_none(&self, song: String, now: i64) {
        hold(&self.0).put_none(song, now);
    }

    /// Whether the song has a clip. None: to be asked.
    pub fn said(&self, song: String, now: i64) -> Option<bool> {
        hold(&self.0).said(&song, now)
    }

    pub fn forget_none(&self) {
        hold(&self.0).forget_none();
    }

    pub fn keep_only(&self, songs: Vec<String>) {
        hold(&self.0).keep_only(&songs);
    }
}
