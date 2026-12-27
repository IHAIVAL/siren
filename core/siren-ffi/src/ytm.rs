//! YouTube Music's catalogue (siren-sources, ytm). The account's headers are the app's: its cookie is in the phone's vault.

use crate::net::{NetHeader, SourceNet};
use siren_sources::ytm::about::{
    self, Credit as YtmCredit, Facts as YtmFacts, Named as YtmNamed, Related as YtmRelated,
};
use siren_sources::ytm::catalog::{self, Account, Catalog, First};
use siren_sources::ytm::feed::{self, Feed as YtmFeed, Feeds, Group as YtmGroup, Link as YtmLink, Shelf as YtmShelf};
use siren_sources::ytm::library::{List as YtmList, Profile as YtmProfile, Read as YtmRead};
use siren_sources::ytm::radio::{self, Page as YtmUpNext, Pairs as YtmPairs};
use siren_sources::ytm::{
    Detail as YtmDetail, Item as YtmItem, Kind as YtmKind, Search as YtmSearch, Shelf as YtmItems, parse,
};
use siren_text::json::{self, Object, Value};
use std::sync::Arc;

// ---- what it answers

#[uniffi::remote(Enum)]
pub enum YtmKind {
    Song,
    Video,
    Album,
    Artist,
    Playlist,
}

#[uniffi::remote(Record)]
pub struct YtmItem {
    pub kind: YtmKind,
    pub id: String,
    pub title: String,
    pub subtitle: String,
    pub artist: String,
    pub album: String,
    pub album_id: String,
    pub artist_id: String,
    pub thumb: String,
    pub duration_ms: i64,
    pub video_type: String,
}

#[uniffi::remote(Record)]
pub struct YtmItems {
    pub title: String,
    pub items: Vec<YtmItem>,
}

#[uniffi::remote(Record)]
pub struct YtmSearch {
    pub top: Option<YtmItem>,
    pub songs: Vec<YtmItem>,
    pub videos: Vec<YtmItem>,
    pub artists: Vec<YtmItem>,
    pub albums: Vec<YtmItem>,
    pub playlists: Vec<YtmItem>,
}

#[uniffi::remote(Record)]
pub struct YtmDetail {
    pub browse_id: String,
    pub kind: YtmKind,
    pub title: String,
    pub subtitle: String,
    pub meta: String,
    pub image: String,
    pub artist_id: String,
    pub tracks: Vec<YtmItem>,
    pub shelves: Vec<YtmItems>,
    pub artist: String,
    pub more_songs: String,
    pub channel_id: String,
    pub subscribed: Option<bool>,
    pub about: String,
    pub subscribers: String,
    pub listeners: String,
    pub list_id: String,
    pub saved: Option<bool>,
    pub plays: Vec<String>,
    pub cut: bool,
    pub listed: bool,
    pub rows_came: u32,
    pub greyed: u32,
}

#[uniffi::remote(Record)]
pub struct YtmNamed {
    pub name: String,
    pub id: String,
}

#[uniffi::remote(Record)]
pub struct YtmCredit {
    pub role: String,
    pub names: String,
}

#[uniffi::remote(Record)]
pub struct YtmRelated {
    pub songs: Vec<YtmItem>,
    pub playlists: Vec<YtmItem>,
    pub artists: Vec<YtmItem>,
}

/// All that is told of a song.
#[uniffi::remote(Record)]
pub struct YtmFacts {
    pub song: Option<YtmItem>,
    pub artists: Vec<YtmNamed>,
    pub credits: Vec<YtmCredit>,
    pub related: YtmRelated,
    pub album: Option<YtmDetail>,
    pub artist: Option<YtmDetail>,
    pub whole: bool,
}

#[uniffi::remote(Record)]
pub struct YtmLink {
    pub title: String,
    pub browse_id: String,
    pub params: String,
    pub color: i64,
}

#[uniffi::remote(Record)]
pub struct YtmShelf {
    pub title: String,
    pub items: Vec<YtmItem>,
    pub rows: bool,
    pub more: Option<YtmLink>,
}

#[uniffi::remote(Record)]
pub struct YtmGroup {
    pub title: String,
    pub links: Vec<YtmLink>,
}

#[uniffi::remote(Record)]
pub struct YtmFeed {
    pub shelves: Vec<YtmShelf>,
    pub chips: Vec<YtmLink>,
    pub groups: Vec<YtmGroup>,
    pub continuation: String,
    pub came: u32,
}

#[uniffi::remote(Record)]
pub struct YtmUpNext {
    pub songs: Vec<YtmItem>,
    pub continuation: String,
    pub playlist_id: String,
}

/// What an up-next says of its songs' videos: counts only.
#[uniffi::remote(Record)]
pub struct YtmPairs {
    pub rows: u32,
    pub counterparts: u32,
    pub tables: u32,
    pub parts: u32,
}

#[uniffi::remote(Enum)]
pub enum YtmList {
    LikedSongs,
    Playlists,
    Albums,
    Artists,
}

/// `whole`: to its end, not up to a limit or a page that did not come.
#[uniffi::remote(Record)]
pub struct YtmRead {
    pub rows: Vec<YtmItem>,
    pub whole: bool,
}

#[uniffi::remote(Record)]
pub struct YtmProfile {
    pub name: String,
    pub photo: String,
}

#[derive(Debug, uniffi::Error)]
pub enum YtmFailure {
    /// The HTTP status, or -1 when nobody answered.
    Failed { code: i32, why: String },
    /// Not one of the catalogue's requests.
    NotAllowed { why: String },
    /// A page of an account's, while signed out.
    NotPublic { why: String },
}

impl std::fmt::Display for YtmFailure {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            YtmFailure::Failed { why, .. } | YtmFailure::NotAllowed { why } | YtmFailure::NotPublic { why } => {
                f.write_str(why)
            }
        }
    }
}

impl From<catalog::Error> for YtmFailure {
    fn from(e: catalog::Error) -> YtmFailure {
        match e {
            catalog::Error::Failed { code, message: why } => YtmFailure::Failed { code, why },
            catalog::Error::NotAllowed(why) => YtmFailure::NotAllowed { why },
            catalog::Error::NotPublic(why) => YtmFailure::NotPublic { why },
        }
    }
}

type Answered<T> = Result<T, YtmFailure>;

// ---- the catalogue

/// What only the app knows.
#[uniffi::export(with_foreign)]
pub trait YtmAccount: Send + Sync {
    /// The signed-in account's headers; none: signed out. Asked for every request.
    fn headers(&self) -> Vec<NetHeader>;
    /// A search is sent.
    fn searched(&self);
}

struct Phone(Arc<dyn YtmAccount>);

impl Account for Phone {
    fn headers(&self) -> Vec<(String, String)> {
        self.0.headers().into_iter().map(|h| (h.name, h.value)).collect()
    }

    fn searched(&self) {
        self.0.searched();
    }
}

/// The first of a search's two answers.
#[uniffi::export(with_foreign)]
pub trait YtmFirst: Send + Sync {
    fn came(&self, search: YtmSearch);
}

/// Every call waits for its answer: for a worker thread.
#[derive(uniffi::Object)]
pub struct YtmClient(Arc<Catalog>);

#[uniffi::export]
impl YtmClient {
    #[uniffi::constructor]
    pub fn new(net: &SourceNet, hl: String, gl: String, account: Arc<dyn YtmAccount>) -> Arc<YtmClient> {
        let catalog = Catalog::new(net.0.clone(), &hl, &gl, Arc::new(Phone(account)));
        Arc::new(YtmClient(Arc::new(catalog)))
    }

    pub fn signed_in(&self) -> bool {
        self.0.signed_in()
    }

    pub fn last_search(&self) -> String {
        self.0.last_search()
    }

    /// One request, [body] a JSON object; the answer is one.
    pub fn call(&self, endpoint: String, body: String, query: String) -> Answered<String> {
        let body = match json::object(&body) {
            Ok(Value::Object(o)) => o.into_iter().fold(Object::new(), |b, (k, v)| b.put(&k, v)),
            _ => Object::new(),
        };
        Ok(self.0.call(&endpoint, body, &query)?.written())
    }

    pub fn search(&self, words: String, first: Option<Arc<dyn YtmFirst>>) -> Answered<YtmSearch> {
        let first = first.map(|f| Arc::new(move |s| f.came(s)) as First);
        Ok(self.0.search(&words, first)?)
    }

    pub fn search_videos(&self, words: String, max: u32) -> Answered<Vec<YtmItem>> {
        Ok(self.0.search_videos(&words, max as usize)?)
    }

    pub fn search_list(&self, words: String, params: String) -> Answered<Vec<YtmItem>> {
        Ok(self.0.search_list(&words, &params)?)
    }

    /// [albums]: a search's albums.
    pub fn album_songs(&self, albums: Vec<YtmItem>, words: String, max: u32) -> Vec<YtmItem> {
        let albums: Vec<_> = albums.into_iter().map(|a| (a.id, a.title)).collect();
        self.0.album_songs(&albums, &words, max as usize)
    }

    pub fn probe(&self, words: String, rows: u32) -> String {
        self.0.probe(&words, rows as usize)
    }

    pub fn home(&self) -> Answered<Vec<YtmItems>> {
        Ok(self.0.home()?)
    }

    pub fn charts(&self) -> Answered<Vec<YtmItem>> {
        Ok(self.0.charts()?)
    }

    pub fn detail(&self, browse_id: String, kind: Option<YtmKind>, fallback_title: String) -> Answered<YtmDetail> {
        Ok(self.0.detail(&browse_id, kind, &fallback_title)?)
    }

    pub fn subscribe(&self, channel_id: String, on: bool) -> Answered<()> {
        Ok(self.0.subscribe(&channel_id, on)?)
    }

    pub fn like(&self, video_id: String, on: bool) -> Answered<()> {
        Ok(self.0.like(&video_id, on)?)
    }

    pub fn dislike(&self, video_id: String) -> Answered<()> {
        Ok(self.0.dislike(&video_id)?)
    }

    pub fn artist_id(&self, name: String) -> Answered<String> {
        Ok(self.0.artist_id(&name)?)
    }

    // ---- home and explore as shelves ([country]: the charts')

    /// [chip]: a mood chip's params.
    pub fn feed_home(&self, chip: Option<String>, country: String) -> Answered<YtmFeed> {
        Ok(self.feeds(&country).home(chip.as_deref())?)
    }

    pub fn feed_more(&self, token: String) -> Answered<YtmFeed> {
        Ok(self.feeds("").more(&token)?)
    }

    pub fn feed_explore(&self, country: String) -> Answered<YtmFeed> {
        Ok(self.feeds(&country).explore()?)
    }

    pub fn feed_page(&self, browse_id: String, params: String, country: String) -> Answered<YtmFeed> {
        Ok(self.feeds(&country).page(&browse_id, &params)?)
    }

    // ---- the account's library

    pub fn library(&self, list: YtmList, limit: u32) -> Answered<YtmRead> {
        Ok(self.0.library(list, limit as usize)?)
    }

    /// A playlist's own songs, without the ones suggested under it.
    pub fn playlist(&self, browse_id: String) -> Answered<YtmRead> {
        Ok(self.0.playlist(&browse_id)?)
    }

    pub fn profile(&self) -> Option<YtmProfile> {
        self.0.profile()
    }

    pub fn add_to_playlist(&self, playlist: String, video_id: String) -> Answered<()> {
        Ok(self.0.add_to_playlist(&playlist, &video_id)?)
    }

    pub fn save_album(&self, list_id: String, on: bool) -> Answered<()> {
        Ok(self.0.save_album(&list_id, on)?)
    }

    pub fn create_playlist(&self, title: String, video_ids: Vec<String>) -> Answered<String> {
        Ok(self.0.create_playlist(&title, &video_ids)?)
    }

    // ---- a song's own

    pub fn lyrics(&self, video_id: String) -> Option<String> {
        self.0.lyrics(&video_id)
    }

    pub fn facts(&self, video_id: String) -> Answered<YtmFacts> {
        Ok(self.0.facts(&video_id)?)
    }

    pub fn radio(&self, video_id: String, playlist_id: Option<String>) -> Answered<YtmUpNext> {
        Ok(self.0.radio(&video_id, playlist_id.as_deref())?)
    }

    pub fn more_radio(&self, token: String) -> Answered<YtmUpNext> {
        Ok(self.0.more_radio(&token)?)
    }

    pub fn pairs(&self, video_id: String) -> Answered<YtmPairs> {
        Ok(self.0.pairs(&video_id)?)
    }
}

impl YtmClient {
    fn feeds<'a>(&'a self, country: &'a str) -> Feeds<'a> {
        Feeds {
            catalog: &self.0,
            country,
        }
    }
}

// ---- the rules by themselves

#[uniffi::export]
pub fn ytm_url_allowed(url: String) -> bool {
    catalog::is_allowed_url(&url)
}

#[uniffi::export]
pub fn ytm_needs_account(browse_id: String) -> bool {
    catalog::needs_account(&browse_id)
}

/// An answer given as text; nothing when it is not a JSON object.
fn answer(s: &str) -> Value {
    json::object(s).unwrap_or(Value::Null)
}

/// One search's answer read ([songs_only]: the Songs filter's).
#[uniffi::export]
pub fn ytm_read_search(answer: String, songs_only: bool) -> YtmSearch {
    YtmSearch::of([(&self::answer(&answer), songs_only)])
}

#[uniffi::export]
pub fn ytm_read_detail(answer: String, browse_id: String, kind: YtmKind, fallback_title: String) -> YtmDetail {
    parse::detail(&self::answer(&answer), &browse_id, kind, &fallback_title)
}

#[uniffi::export]
pub fn ytm_read_shelves(answer: String) -> Vec<YtmItems> {
    let mut shelves = Vec::new();
    parse::shelves_into(&self::answer(&answer), &mut shelves);
    shelves
}

#[uniffi::export]
pub fn ytm_read_continuation(answer: String) -> String {
    parse::continuation(&self::answer(&answer))
}

#[uniffi::export]
pub fn ytm_read_feed(answer: String) -> YtmFeed {
    feed::read(&self::answer(&answer))
}

#[uniffi::export]
pub fn ytm_read_up_next(answer: String) -> YtmUpNext {
    radio::page(&self::answer(&answer))
}

/// This page with [next] after it.
#[uniffi::export]
pub fn ytm_feed_plus(feed: YtmFeed, next: YtmFeed) -> YtmFeed {
    feed.plus(next)
}

/// A feed as it is kept for the next visit, and one kept (None: not JSON).
#[uniffi::export]
pub fn ytm_feed_written(feed: YtmFeed) -> String {
    feed::write(&feed)
}

#[uniffi::export]
pub fn ytm_feed_saved(json: String) -> Option<YtmFeed> {
    feed::saved(&json)
}

/// A song's facts as they are kept for the next look, and ones kept (None: not JSON).
#[uniffi::export]
pub fn ytm_facts_written(facts: YtmFacts) -> String {
    about::write(&facts)
}

#[uniffi::export]
pub fn ytm_facts_saved(json: String) -> Option<YtmFacts> {
    about::saved(&json)
}
