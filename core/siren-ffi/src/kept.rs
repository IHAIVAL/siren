//! What is kept of the lyrics, and the songs found to be the same (siren-lyrics, siren-match).

use crate::hold;
use siren_lyrics::Lyrics;
use siren_lyrics::kept::{self, Fill, Kept, Pick, Pin};
use siren_lyrics::memory::{Isrcs, Titles, Translations};
use siren_match::links::{Links, Sure};
use siren_text::json;
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};

#[uniffi::remote(Record)]
pub struct Kept {
    pub lyrics: Option<Lyrics>,
    pub no_isrc: bool,
    pub partial: bool,
}

#[uniffi::remote(Record)]
pub struct Pick {
    pub provider: String,
    pub id: String,
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
}

#[uniffi::remote(Record)]
pub struct Fill {
    pub provider: String,
    pub id: String,
    pub label: String,
    pub text: Option<String>,
}

#[uniffi::remote(Record)]
pub struct Pin {
    pub picked: Pick,
    pub lyrics: Option<Lyrics>,
    pub sync: Option<Pick>,
    pub sync_lyrics: Option<Lyrics>,
    pub fill: Option<Fill>,
}

#[uniffi::export]
pub fn lyrics_json(l: Lyrics) -> String {
    l.json().written()
}

#[uniffi::export]
pub fn lyrics_of_json(text: String) -> Option<Lyrics> {
    Lyrics::from_json(&json::read(&text).ok()?)
}

/// The rule a page's lines are laid on synced lyrics with now.
#[uniffi::export]
pub fn lyrics_rules() -> i32 {
    kept::RULES
}

/// The song's file in the lyrics cache.
#[uniffi::export]
pub fn lyrics_kept(file: String, now: i64) -> Option<Kept> {
    kept::read(Path::new(&file), now)
}

#[uniffi::export]
pub fn lyrics_keep(file: String, k: Kept, now: i64) -> bool {
    kept::write(Path::new(&file), &k, now)
}

#[uniffi::export]
pub fn lyrics_forget(dir: String, all: bool) {
    kept::forget(Path::new(&dir), all);
}

/// The lyrics linked to the song [key] by hand.
#[uniffi::export]
pub fn lyrics_pin(file: String, key: String) -> Option<Pin> {
    kept::read_pin(Path::new(&file), &key)
}

#[uniffi::export]
pub fn lyrics_pin_put(file: String, key: String, p: Pin, now: i64) -> bool {
    kept::write_pin(Path::new(&file), &key, &p, now)
}

/// The link as the user's other devices are sent it.
#[uniffi::export]
pub fn lyrics_pin_raw(file: String, key: String) -> Option<String> {
    kept::raw_pin(Path::new(&file), &key)
}

#[uniffi::export]
pub fn lyrics_pin_put_raw(file: String, key: String, text: String) -> bool {
    kept::put_raw_pin(Path::new(&file), &key, &text)
}

#[uniffi::export]
pub fn lyrics_pinned(dir: String) -> Vec<String> {
    kept::pinned(Path::new(&dir))
}

/// The names in the JSON object [text] put into the file's, over the same ones there. False: [text] is none.
#[uniffi::export]
pub fn file_merge(file: String, text: String) -> bool {
    siren_store::merge(Path::new(&file), &text)
}

#[derive(uniffi::Record)]
pub struct Translation {
    pub text: String,
    pub trans: String,
}

/// Machine translations made before.
#[derive(uniffi::Object)]
pub struct TranslationFile(Mutex<Translations>);

#[uniffi::export]
impl TranslationFile {
    /// [path]: None keeps them while the app runs.
    #[uniffi::constructor]
    pub fn open(path: Option<String>, most: u32) -> Arc<TranslationFile> {
        let t = Translations::open(path.map(PathBuf::from), most as usize);
        Arc::new(TranslationFile(Mutex::new(t)))
    }

    pub fn get(&self, engine: String, target: String, text: String) -> Option<String> {
        hold(&self.0).get(&engine, &target, &text)
    }

    pub fn put(&self, engine: String, target: String, pairs: Vec<Translation>) {
        let pairs: Vec<_> = pairs.into_iter().map(|p| (p.text, p.trans)).collect();
        hold(&self.0).put(&engine, &target, &pairs);
    }

    pub fn clear(&self) {
        hold(&self.0).clear();
    }

    pub fn size(&self) -> u32 {
        hold(&self.0).len() as u32
    }
}

/// Songs' titles in their own script.
#[derive(uniffi::Object)]
pub struct TitleFile(Mutex<Titles>);

#[uniffi::export]
impl TitleFile {
    #[uniffi::constructor]
    pub fn open(path: Option<String>) -> Arc<TitleFile> {
        Arc::new(TitleFile(Mutex::new(Titles::open(path.map(PathBuf::from)))))
    }

    pub fn get(&self, song: String, now: i64) -> Option<String> {
        hold(&self.0).get(&song, now)
    }

    pub fn source(&self, song: String) -> Option<String> {
        hold(&self.0).source(&song)
    }

    pub fn put(&self, song: String, title: Option<String>, source: String, now: i64) {
        hold(&self.0).put(&song, title.as_deref(), &source, now);
    }

    pub fn clear(&self) {
        hold(&self.0).clear();
    }
}

/// Songs' ISRCs.
#[derive(uniffi::Object)]
pub struct IsrcFile(Mutex<Isrcs>);

#[uniffi::export]
impl IsrcFile {
    #[uniffi::constructor]
    pub fn open(path: Option<String>, most: u32) -> Arc<IsrcFile> {
        let i = Isrcs::open(path.map(PathBuf::from), most as usize);
        Arc::new(IsrcFile(Mutex::new(i)))
    }

    pub fn get(&self, song: String, now: i64) -> Option<String> {
        hold(&self.0).get(&song, now)
    }

    pub fn put(&self, song: String, isrc: String, now: i64) {
        hold(&self.0).put(&song, &isrc, now);
    }
}

/// Songs of different sources found to be the same.
#[derive(uniffi::Object)]
pub struct SongLinkFile(Arc<Mutex<Links>>);

#[uniffi::export]
impl SongLinkFile {
    /// Reads what is kept in the app's folder [dir].
    #[uniffi::constructor]
    pub fn open(dir: String) -> Arc<SongLinkFile> {
        Arc::new(SongLinkFile(Arc::new(Mutex::new(Links::open(dir)))))
    }

    /// The songs [a] and [b] (the player's ids) are the same one: by their ISRC, or by name.
    pub fn put(&self, a: String, b: String, by_isrc: bool, now: i64) {
        let sure = if by_isrc { Sure::Isrc } else { Sure::Name };
        hold(&self.0).put(&a, &b, sure, now);
    }

    /// The song `id` as `source` ("spotify", "ytm", "local") has it, when it was found lately: the player's id there.
    pub fn on(&self, id: String, source: String, now: i64) -> Option<String> {
        hold(&self.0).on(&id, &source, now).map(str::to_owned)
    }

    /// The user said the two are not the same song.
    pub fn is_rejected(&self, a: String, b: String) -> bool {
        hold(&self.0).is_rejected(&a, &b)
    }

    pub fn size(&self) -> u32 {
        hold(&self.0).len() as u32
    }
}

impl SongLinkFile {
    pub(crate) fn links(&self) -> Arc<Mutex<Links>> {
        self.0.clone()
    }
}
