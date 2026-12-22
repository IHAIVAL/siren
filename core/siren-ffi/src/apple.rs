//! Apple's public pages and catalogue (siren-sources' apple): an album's moving cover and notes, an artist's photo.

use std::path::PathBuf;
use std::sync::{Arc, Mutex};

use siren_sources::apple::artist::{
    Head as ArtistHead, HeadMotion, Outcome as ArtistOutcome, Pic as ArtistPic, Px as ArtistPx, Times,
};
use siren_sources::apple::catalog::Album as AppleAlbum;
use siren_sources::apple::kept::{MotionRecord, NotesRecord};
use siren_sources::apple::motion::{
    Motion as AppleVideo, OneFile as AppleFile, Outcome as AppleOutcome, Shape as AppleShape, Way,
};
use siren_sources::apple::notes::Notes as AppleNotes;
use siren_sources::apple::{self, Look, artist, catalog, motion, notes};
use siren_text::json;

use crate::find::{LyricsClock, clock};
use crate::hold;
use crate::net::SourceNet;

#[uniffi::remote(Record)]
pub struct AppleVideo {
    pub key: String,
    pub url: String,
}

#[uniffi::remote(Record)]
pub struct AppleShape {
    pub variants: Vec<String>,
    pub picked: String,
    pub pieces: i32,
    pub one_file: bool,
    pub bytes: i64,
    pub seconds: f64,
    pub ext: String,
}

#[uniffi::remote(Record)]
pub struct AppleOutcome {
    pub album: String,
    pub stage: String,
    pub note: String,
    pub keys: Vec<String>,
    pub motions: Vec<AppleVideo>,
    pub shape: Option<AppleShape>,
}

#[uniffi::remote(Record)]
pub struct AppleFile {
    pub url: String,
    pub w: i32,
    pub h: i32,
}

#[uniffi::remote(Record)]
pub struct AppleNotes {
    pub short: String,
    pub full: String,
    pub key: String,
}

#[uniffi::remote(Record)]
pub struct AppleAlbum {
    pub motions: Vec<AppleVideo>,
    pub notes: Option<AppleNotes>,
}

#[uniffi::remote(Record)]
pub struct ArtistPx {
    pub hero: i32,
    pub round: i32,
    pub logo: i32,
}

#[uniffi::remote(Record)]
pub struct ArtistPic {
    pub url: String,
    pub w: i32,
    pub h: i32,
}

#[uniffi::remote(Record)]
pub struct HeadMotion {
    pub url: String,
    pub aspect: f32,
    pub keys: Vec<String>,
}

#[uniffi::remote(Record)]
pub struct ArtistHead {
    pub apple_id: String,
    pub page: String,
    pub hero: Option<ArtistPic>,
    pub logo: Option<ArtistPic>,
    pub bg: i32,
    pub text1: i32,
    pub key: i32,
    pub motion: HeadMotion,
    pub wide: bool,
}

#[uniffi::remote(Record)]
pub struct ArtistOutcome {
    pub found: Option<ArtistHead>,
    pub stage: String,
    pub code: i32,
    pub host: String,
    pub note: String,
}

/// An id or an address, or why not and whether to ask again.
#[derive(uniffi::Record)]
pub struct AppleLook {
    pub value: Option<String>,
    pub why: String,
    pub retry: bool,
}

#[derive(uniffi::Record)]
pub struct AppleNotesLook {
    pub value: Option<AppleNotes>,
    pub why: String,
    pub retry: bool,
}

#[derive(uniffi::Record)]
pub struct AppleAlbumLook {
    pub value: Option<AppleAlbum>,
    pub why: String,
    pub retry: bool,
}

fn parts<T>(l: Look<T>) -> (Option<T>, String, bool) {
    match l {
        Look::Found(t) => (Some(t), String::new(), false),
        Look::Not { why, retry } => (None, why, retry),
    }
}

impl From<Look<String>> for AppleLook {
    fn from(l: Look<String>) -> AppleLook {
        let (value, why, retry) = parts(l);
        AppleLook { value, why, retry }
    }
}

impl From<AppleLook> for Look<String> {
    fn from(l: AppleLook) -> Look<String> {
        let (why, retry) = (l.why, l.retry);
        l.value.map_or(Look::Not { why, retry }, Look::Found)
    }
}

// ---- names

#[uniffi::export]
pub fn apple_norm(s: String) -> String {
    apple::norm(&s)
}

#[uniffi::export]
pub fn apple_words(s: String) -> String {
    motion::words(&s)
}

#[uniffi::export]
pub fn apple_store(country: String) -> String {
    apple::store(&country)
}

#[uniffi::export]
pub fn apple_stores(country: String) -> Vec<String> {
    motion::stores(&country)
}

#[uniffi::export]
pub fn apple_page_language(language: String) -> String {
    apple::page_language(&language).into()
}

#[uniffi::export]
pub fn apple_same_artist(apple: String, mine: String) -> bool {
    motion::same_artist(&apple, &mine)
}

#[uniffi::export]
pub fn apple_search_terms(artist: String, album: String) -> Vec<String> {
    motion::search_terms(&artist, &album)
}

#[uniffi::export]
pub fn apple_video_allowed(url: String) -> bool {
    apple::video_allowed(&url)
}

#[uniffi::export]
pub fn apple_page_allowed(url: String) -> bool {
    apple::page_allowed(&url)
}

#[uniffi::export]
pub fn apple_api_allowed(url: String) -> bool {
    catalog::api_allowed(&url)
}

// ---- an album's public page

/// The other way to an album (the catalogue), tried beside the search and the page.
#[uniffi::export(with_foreign)]
pub trait AppleWay: Send + Sync {
    fn album(&self, artist: String, album: String, store: String) -> AppleLook;
    fn square(&self, id: String, store: String) -> AppleLook;
}

struct Asked(Arc<dyn AppleWay>);

impl Way for Asked {
    fn album(&self, artist: &str, album: &str, store: &str) -> Look<String> {
        self.0.album(artist.into(), album.into(), store.into()).into()
    }

    fn square(&self, id: &str, store: &str) -> Look<String> {
        self.0.square(id.into(), store.into()).into()
    }
}

#[derive(uniffi::Record)]
pub struct AppleOnPage {
    pub motions: Vec<AppleVideo>,
    pub keys: Vec<String>,
}

#[derive(uniffi::Record)]
pub struct AppleFileLook {
    pub file: Option<AppleFile>,
    pub why: String,
}

#[derive(uniffi::Record)]
pub struct AppleShapeLook {
    pub shape: Option<AppleShape>,
    pub note: String,
}

#[uniffi::export]
pub fn apple_shape_line(shape: AppleShape) -> String {
    shape.line()
}

#[uniffi::export]
pub fn apple_on_page(html: String) -> AppleOnPage {
    let (motions, keys) = motion::on_page(&html);
    AppleOnPage { motions, keys }
}

#[uniffi::export]
pub fn apple_notes_on_page(html: String) -> Option<AppleNotes> {
    notes::on_page(&html)
}

#[uniffi::export]
pub fn apple_note_keys(html: String) -> Vec<String> {
    notes::keys(&html)
}

#[uniffi::export]
pub fn apple_plain(s: String) -> String {
    notes::plain(&s)
}

#[uniffi::export]
pub fn apple_line(outcome: AppleOutcome) -> String {
    outcome.line()
}

#[uniffi::export]
impl SourceNet {
    pub fn apple_album(&self, artist: String, album: String, country: String) -> AppleLook {
        motion::album(&*self.0, &artist, &album, &country).into()
    }

    pub fn apple_album_anywhere(
        &self,
        artist: String,
        album: String,
        country: String,
        way: Option<Arc<dyn AppleWay>>,
    ) -> AppleLook {
        let way = way.map(Asked);
        let way = way.as_ref().map(|w| w as &dyn Way);
        motion::album_anywhere(&*self.0, &artist, &album, &country, way).into()
    }

    pub fn apple_square(&self, id: String, country: String) -> AppleLook {
        motion::page_square(&*self.0, &id, &country).into()
    }

    pub fn apple_square_anywhere(&self, id: String, country: String, way: Option<Arc<dyn AppleWay>>) -> AppleLook {
        let way = way.map(Asked);
        let way = way.as_ref().map(|w| w as &dyn Way);
        motion::square_anywhere(&*self.0, &id, &country, way).into()
    }

    pub fn apple_file(&self, playlist: String) -> AppleFileLook {
        match motion::one_file(&*self.0, &playlist) {
            Ok(f) => AppleFileLook {
                file: Some(f),
                why: String::new(),
            },
            Err(why) => AppleFileLook { file: None, why },
        }
    }

    pub fn apple_shape(&self, playlist: String) -> AppleShapeLook {
        let (shape, note) = motion::shape(&*self.0, &playlist);
        AppleShapeLook {
            shape,
            note: note.into(),
        }
    }

    pub fn apple_notes(&self, id: String, country: String, language: String) -> AppleNotesLook {
        let (value, why, retry) = parts(notes::of_album(&*self.0, &id, &country, &language));
        AppleNotesLook { value, why, retry }
    }

    pub fn apple_notes_probe(&self, id: String, country: String, language: String) -> String {
        notes::probe(&*self.0, &id, &country, &language)
    }

    pub fn apple_look(&self, artist: String, album: String, country: String) -> AppleOutcome {
        motion::look(&*self.0, &artist, &album, &country)
    }
}

// ---- the catalogue

/// Apple's catalogue, and the web player's token for it: in memory only, and in nothing this gives.
#[derive(uniffi::Object)]
pub struct AppleCatalog(catalog::Catalog);

#[uniffi::export]
impl AppleCatalog {
    #[uniffi::constructor]
    pub fn open(now: Option<Arc<dyn LyricsClock>>) -> Arc<AppleCatalog> {
        Arc::new(AppleCatalog(catalog::Catalog::new(clock(now))))
    }

    pub fn reset(&self) {
        self.0.reset();
    }

    /// Whether a token is held and for how much longer.
    pub fn state(&self) -> String {
        self.0.state()
    }

    pub fn last_fault(&self) -> Option<String> {
        self.0.last_fault()
    }

    pub fn search_album(&self, net: Arc<SourceNet>, artist: String, album: String, country: String) -> AppleLook {
        self.0.search_album(&*net.0, &artist, &album, &country).into()
    }

    pub fn album(&self, net: Arc<SourceNet>, id: String, country: String, language: String) -> AppleAlbumLook {
        let (value, why, retry) = parts(self.0.album(&*net.0, &id, &country, &language));
        AppleAlbumLook { value, why, retry }
    }

    pub fn album_square(&self, net: Arc<SourceNet>, id: String, country: String, language: String) -> AppleLook {
        self.0.album_square(&*net.0, &id, &country, &language).into()
    }

    pub fn artist_motion(&self, net: Arc<SourceNet>, id: String, country: String) -> Option<HeadMotion> {
        self.0.artist_motion(&*net.0, &id, &country)
    }
}

// ---- an artist's page

#[uniffi::export]
pub fn artist_title(s: String) -> String {
    artist::title(&s)
}

#[uniffi::export]
pub fn artist_pic_allowed(url: String) -> bool {
    artist::pic_allowed(&url)
}

#[uniffi::export]
pub fn artist_line(outcome: ArtistOutcome) -> String {
    outcome.line()
}

#[uniffi::export]
pub fn artist_on_page(html: String, apple_id: String, page: String, px: ArtistPx) -> Option<ArtistHead> {
    artist::on_page(&html, &apple_id, &page, px)
}

/// The moving photo of a page's head (its JSON).
#[uniffi::export]
pub fn artist_head_motion(head: String) -> HeadMotion {
    artist::pick_motion(&json::object(&head).unwrap_or(json::Value::Null))
}

/// An artist's moving photo from the catalogue.
#[uniffi::export(with_foreign)]
pub trait ArtistMotionWay: Send + Sync {
    fn motion(&self, id: String, country: String) -> Option<HeadMotion>;
}

#[derive(uniffi::Record)]
pub struct ArtistLook {
    pub outcome: ArtistOutcome,
    /// How long each step took.
    pub times: Vec<String>,
}

#[uniffi::export]
impl SourceNet {
    pub fn artist_find(
        &self,
        name: String,
        country: String,
        known: Vec<String>,
        px: ArtistPx,
        motion: Option<Arc<dyn ArtistMotionWay>>,
    ) -> ArtistLook {
        let times = Times::default();
        let ask = motion.map(|m| move |id: &str, country: &str| m.motion(id.into(), country.into()));
        let ask = ask.as_ref().map(|a| a as artist::WebMotion);
        ArtistLook {
            outcome: artist::find(&self.0, &name, &country, &known, px, &times, ask),
            times: times.taken(),
        }
    }

    pub fn artist_page(&self, id: String, link: String, px: ArtistPx) -> ArtistOutcome {
        artist::read_page(&*self.0, &id, &link, px)
    }

    pub fn artist_picture(&self, url: String) -> Option<Vec<u8>> {
        artist::picture(&*self.0, &url)
    }
}

// ---- what was found out, on the disk

#[derive(uniffi::Record)]
pub struct MotionSize {
    pub w: i32,
    pub h: i32,
}

#[derive(uniffi::Record)]
pub struct WithAndWithout {
    pub with: i32,
    pub without: i32,
}

impl From<(i32, i32)> for WithAndWithout {
    fn from((with, without): (i32, i32)) -> WithAndWithout {
        WithAndWithout { with, without }
    }
}

/// Which Apple album a song's is, and which albums have a moving cover.
#[derive(uniffi::Object)]
pub struct MotionFile(Mutex<MotionRecord>);

#[uniffi::export]
impl MotionFile {
    #[uniffi::constructor]
    pub fn open(path: String) -> Arc<MotionFile> {
        Arc::new(MotionFile(Mutex::new(MotionRecord::open(PathBuf::from(path)))))
    }

    /// "": it has none. None: not known, to be asked.
    pub fn album_of(&self, key: String, now: i64) -> Option<String> {
        hold(&self.0).album_of(&key, now).map(String::from)
    }

    pub fn put_album_of(&self, key: String, album: String, now: i64) {
        hold(&self.0).put_album_of(key, album, now);
    }

    /// The kept cover's picture size.
    pub fn size(&self, album: String) -> Option<MotionSize> {
        let file = hold(&self.0);
        file.cover(&album)
            .filter(|c| c.has)
            .map(|c| MotionSize { w: c.w, h: c.h })
    }

    pub fn has_none(&self, album: String, now: i64) -> bool {
        hold(&self.0).has_none(&album, now)
    }

    pub fn put_cover(&self, album: String, w: i32, h: i32, now: i64) {
        hold(&self.0).put_cover(album, w, h, now);
    }

    pub fn put_none(&self, album: String, why: String, now: i64) {
        hold(&self.0).put_none(album, why, now);
    }

    pub fn counts(&self) -> WithAndWithout {
        hold(&self.0).counts().into()
    }

    pub fn clear(&self) {
        hold(&self.0).clear();
    }
}

#[derive(uniffi::Record)]
pub struct KeptNotes {
    /// None: the album has none.
    pub notes: Option<AppleNotes>,
}

/// The albums' notes.
#[derive(uniffi::Object)]
pub struct NotesFile(Mutex<NotesRecord>);

#[uniffi::export]
impl NotesFile {
    #[uniffi::constructor]
    pub fn open(path: String) -> Arc<NotesFile> {
        Arc::new(NotesFile(Mutex::new(NotesRecord::open(PathBuf::from(path)))))
    }

    /// None: not known, to be asked.
    pub fn of(&self, album: String, now: i64) -> Option<KeptNotes> {
        let file = hold(&self.0);
        file.of(&album, now).map(|n| KeptNotes { notes: n.cloned() })
    }

    pub fn put(&self, album: String, notes: Option<AppleNotes>, now: i64) {
        hold(&self.0).put(album, notes, now);
    }

    pub fn counts(&self) -> WithAndWithout {
        hold(&self.0).counts().into()
    }
}
