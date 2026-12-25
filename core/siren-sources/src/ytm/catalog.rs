//! The catalogue's requests. Blocking: for a worker thread.

use super::parse::{self, normalize_artist_id};
use super::{Detail, Item, Kind, Search, Shelf, add_new, is_video_id};
use siren_net::{Http, NetError, Request};
use siren_text::json::{self, Object, Value};
use siren_text::regex::Regex;
use siren_text::{len, re, take, trim, web};
use std::fmt;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, LazyLock, Mutex, PoisonError};

pub const ORIGIN: &str = "https://music.youtube.com";
pub const API_BASE: &str = "https://music.youtube.com/youtubei/v1/";
/// The only host the account's cookie goes to.
const HOSTS: &[&str] = &["music.youtube.com"];
/// The web app's client (InnerTube may ask for a newer one some day).
const CLIENT_NAME: &str = "WEB_REMIX";
const CLIENT_ID: &str = "67";
const CLIENT_VERSION: &str = "1.20250317.01.00";

/// The Songs filter of a search.
pub const SONGS: &str = "EgWKAQIIAWoMEAMQBBAJEAoQBRAV";
/// The Videos filter (the Songs filter's form with the videos' kind, "IQ" for "II"): music videos and uploads such as live
/// performances (user 12-13 "영상으로 올라오는 라이브 버전도 추가 가능하게").
pub const VIDEOS: &str = "EgWKAQIQAWoMEAMQBBAJEAoQBRAV";
/// The Artists filter.
pub const ARTISTS: &str = "EgWKAQIgAWoKEAMQBBAJEAoQBQ==";

/// How many pages of an album are read at most (100 songs a page or so).
const ALBUM_PAGES: usize = 20;

/// The requests that only make sense signed in (they change the account or read it).
const ACCOUNT_ENDPOINTS: &[&str] = &[
    "like/like",
    "like/removelike",
    "like/dislike",
    "browse/edit_playlist",
    "playlist/create",
    "account/account_menu",
    "subscription/subscribe",
    "subscription/unsubscribe",
];
/// The others: search and browse, and the up-next list.
const ENDPOINTS: &[&str] = &["search", "browse", "next", "music/get_queue"];

/// One of the catalogue's requests, and never `player`.
pub fn is_allowed_url(url: &str) -> bool {
    let Some(rest) = url.strip_prefix(API_BASE) else {
        return false;
    };
    let endpoint = rest.split('?').next().unwrap_or(rest);
    ENDPOINTS.contains(&endpoint) || ACCOUNT_ENDPOINTS.contains(&endpoint)
}

/// Pages that answer only for a signed-in account (library, likes, history, Recap).
pub fn needs_account(browse_id: &str) -> bool {
    let pages = [
        "FEmusic_liked",
        "FEmusic_library",
        "FEmusic_history",
        "FEmusic_listening_review",
        "MPLY",
    ];
    ["VLLM", "LM"].contains(&browse_id) || pages.iter().any(|p| browse_id.starts_with(p))
}

/// Why there is no answer.
#[derive(Clone, Debug, PartialEq)]
pub enum Error {
    /// The HTTP status, or -1 when nobody answered.
    Failed { code: i32, message: String },
    /// Not asked: not one of the catalogue's requests.
    NotAllowed(String),
    /// Not asked: a page of an account's, while signed out.
    NotPublic(String),
}

impl fmt::Display for Error {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Error::Failed { message: why, .. } | Error::NotAllowed(why) | Error::NotPublic(why) => f.write_str(why),
        }
    }
}

impl std::error::Error for Error {}

fn failed(code: i32, message: impl Into<String>) -> Error {
    let message = message.into();
    Error::Failed { code, message }
}

pub type Answer<T> = Result<T, Error>;

/// What only the app knows.
pub trait Account: Send + Sync {
    /// The signed-in account's headers (Cookie, Authorization, X-Goog-AuthUser), asked for every request; empty: signed out.
    fn headers(&self) -> Vec<(String, String)>;
    /// A search is sent (the app counts them).
    fn searched(&self);
}

/// The first of a search's two answers.
pub type First = Arc<dyn Fn(Search) + Send + Sync>;

pub struct Catalog {
    pub http: Arc<dyn Http>,
    /// The language and country YouTube Music answers for.
    pub hl: String,
    pub gl: String,
    pub account: Arc<dyn Account>,
    last_search: Mutex<String>,
}

impl Catalog {
    pub fn new(http: Arc<dyn Http>, hl: &str, gl: &str, account: Arc<dyn Account>) -> Catalog {
        let or = |s: &str, or: &str| if s.is_empty() { or } else { s }.to_string();
        Catalog {
            http,
            hl: or(hl, "ko"),
            gl: or(gl, "KR"),
            account,
            last_search: Mutex::new("none yet".into()),
        }
    }

    /// What the last full search answered, for the self test: counts only, never the words searched.
    pub fn last_search(&self) -> String {
        self.last_search.lock().unwrap_or_else(PoisonError::into_inner).clone()
    }

    /// A signed-in account is behind the requests (library, likes, personal home).
    pub fn signed_in(&self) -> bool {
        !self.account.headers().is_empty()
    }

    /// Signed out there is no Cookie, Authorization or X-Goog-AuthUser.
    pub fn headers(&self) -> Vec<(String, String)> {
        let own = [
            ("Content-Type", "application/json; charset=UTF-8"),
            ("Origin", ORIGIN),
            ("Referer", "https://music.youtube.com/"),
            ("X-YouTube-Client-Name", CLIENT_ID),
            ("X-YouTube-Client-Version", CLIENT_VERSION),
        ];
        let own = own.map(|(k, v)| (k.to_string(), v.to_string()));
        own.into_iter().chain(self.account.headers()).collect()
    }

    /// One InnerTube call. [body] gets the client's context; [query] is added to the address as it is ("&ctoken=…"). An
    /// account's request while signed out fails with 401 without being sent.
    pub fn call(&self, endpoint: &str, body: Object, query: &str) -> Answer<Value> {
        if ACCOUNT_ENDPOINTS.contains(&endpoint) && !self.signed_in() {
            return Err(failed(401, "signed out"));
        }
        self.post(endpoint, body, query)
    }

    /// The next page of a list or a feed ([`parse::continuation`]).
    pub fn more(&self, endpoint: &str, token: &str) -> Answer<Value> {
        self.post(endpoint, Object::new().put("continuation", token), &page_query(token))
    }

    fn post(&self, endpoint: &str, body: Object, query: &str) -> Answer<Value> {
        let url = format!("{API_BASE}{endpoint}?prettyPrint=false{query}");
        if !is_allowed_url(&url) {
            let why = format!("not a YouTube Music catalogue request: {endpoint}");
            return Err(Error::NotAllowed(why));
        }
        let client = Object::new()
            .put("clientName", CLIENT_NAME)
            .put("clientVersion", CLIENT_VERSION)
            .put("hl", &*self.hl)
            .put("gl", &*self.gl);
        let body = body.put("context", Object::new().put("client", client));
        let mut r = Request::api("POST", &url).only(HOSTS);
        r.body = Some(Value::from(body).written().into_bytes());
        let headers = self.headers();
        for (k, v) in &headers {
            r = r.header(k, v);
        }
        let a = self.http.send(&r).map_err(|e: NetError| failed(-1, e.to_string()))?;
        let code = a.code.into();
        if a.code >= 400 || a.body.is_empty() {
            return Err(failed(code, format!("HTTP {code}")));
        }
        json::object(&a.text()).map_err(|_| failed(code, "not JSON"))
    }

    fn ask(&self, words: &str, params: &str) -> Answer<Value> {
        self.account.searched();
        let body = Object::new().put("query", words);
        self.post("search", body.put_if(!params.is_empty(), "params", params), "")
    }

    pub(super) fn browse(&self, id: &str) -> Answer<Value> {
        self.post("browse", Object::new().put("browseId", id), "")
    }

    /// A full search: the unfiltered answer (top result and its shelves) and the Songs-filtered one, so songs come first
    /// instead of any video. Fails only when both do.
    ///
    /// Search speed plan R4: the two are asked at the same time, and [first] gets what the one that comes first has, on the
    /// thread it came on, before this returns.
    pub fn search(self: &Arc<Self>, words: &str, first: Option<First>) -> Answer<Search> {
        let words = trim(words);
        if words.is_empty() {
            return Ok(Search::default());
        }
        let first = Arc::new(Once {
            given: AtomicBool::new(first.is_none()),
            to: first,
        });
        let beside = {
            let (me, first, words) = (self.clone(), first.clone(), words.to_string());
            let ask = move || {
                let songs = me.ask(&words, SONGS);
                if let Ok(s) = &songs {
                    first.give(s, true);
                }
                songs
            };
            std::thread::Builder::new().name("ytm-search".into()).spawn(ask)
        };
        let all = self.ask(words, "");
        if let (Ok(a), Ok(b)) = (&all, &beside)
            && !b.is_finished()
        {
            first.give(a, false);
        }
        let songs = beside.ok().and_then(|b| b.join().ok());
        let songs = songs.unwrap_or_else(|| Err(failed(-1, "stopped")));
        // (the Songs filter's reason, when both failed)
        let (all, songs) = match (all, songs) {
            (Err(_), Err(e)) => return Err(e),
            (a, s) => (a.ok(), s.ok()),
        };
        let r = merged(all.as_ref(), songs.as_ref());
        let shape = |a: &Option<Value>| a.as_ref().map_or("failed".to_string(), parse::shape);
        let said = format!(
            "top {}, songs {}, videos {}, artists {}, albums {}, playlists {}; plain: {}; songs filter: {}; {}",
            r.top.as_ref().map_or("-", |t| t.kind.name()),
            r.songs.len(),
            r.videos.len(),
            r.artists.len(),
            r.albums.len(),
            r.playlists.len(),
            shape(&all),
            shape(&songs),
            self.behind(),
        );
        *self.last_search.lock().unwrap_or_else(PoisonError::into_inner) = said;
        Ok(r)
    }

    fn behind(&self) -> &'static str {
        if self.signed_in() { "signed in" } else { "signed out" }
    }

    /// The Videos-filtered search: official videos and uploads (live versions, covers), each once, at most [max]. Picking
    /// songs for a shared playlist lists them (the plain search keeps only a few).
    pub fn search_videos(&self, words: &str, max: usize) -> Answer<Vec<Item>> {
        let words = trim(words);
        if words.is_empty() {
            return Ok(Vec::new());
        }
        let mut s = Search::default();
        s.read(&self.ask(words, VIDEOS)?, true);
        let videos = s.songs.into_iter().filter(|i| i.playable() && is_video_id(&i.id));
        let as_video = |i: Item| Item { kind: Kind::Video, ..i };
        Ok(videos.take(max).map(as_video).collect())
    }

    /// Songs for a search that came without any (2.8.2: on the user's phone the albums still come, and an album's page still
    /// lists its songs): the songs of the answer's first [max] albums, those whose title has the searched words first. A page
    /// that fails is left out.
    pub fn album_songs(&self, albums: &[(String, String)], words: &str, max: usize) -> Vec<Item> {
        static SPACE: LazyLock<Regex> = LazyLock::new(|| re(r"\s+"));
        let words = words.to_lowercase();
        let words: Vec<&str> = SPACE.split(&words).filter(|w| len(w) >= 2).collect();
        let mut out = Vec::new();
        for (id, title) in albums.iter().take(max) {
            let page = self.detail(id, Some(Kind::Album), title);
            let tracks = page.map(|d| d.tracks).unwrap_or_default();
            tracks
                .into_iter()
                .filter(Item::playable)
                .for_each(|t| add_new(&mut out, t));
        }
        let hits = |i: &Item| {
            let t = i.title.to_lowercase();
            words.iter().filter(|w| t.contains(**w)).count()
        };
        out.sort_by_key(|i| std::cmp::Reverse(hits(i)));
        out
    }

    /// The self-test's look at what a search really answers on this phone (2.8.2, user 12-13: no songs in the search, signed
    /// in or out, while a US runner gets them): for fixed [words], the plain and the Songs-filtered answer, each as its shape
    /// and its first rows as they came with what the app made of each. Public catalogue words only; nothing of the account
    /// but whether one is behind the request.
    pub fn probe(&self, words: &str, rows: usize) -> String {
        let (hl, gl) = (&self.hl, &self.gl);
        let mut out = vec![format!(
            "{}, client {CLIENT_NAME} {CLIENT_VERSION}, hl {hl}, gl {gl}",
            self.behind()
        )];
        for (name, params) in [("plain", ""), ("songs filter", SONGS)] {
            let res = match self.ask(words, params) {
                Ok(r) => r,
                Err(e) => {
                    out.push(format!("{name}: failed, {e}"));
                    continue;
                }
            };
            out.push(format!("{name}: {}", parse::shape(&res)));
            let list = parse::rows_of(&res);
            let first = list.iter().take(rows);
            out.extend(first.map(|r| format!("  {}", parse::row_shape(r))));
            // (b106's report: songs read off an album's page came without their lengths when signed in; the first album's
            // page, its rows as they came with their fixed columns, where the length is)
            let album = |r: &&Value| parse::list_item(r).filter(|i| i.kind == Kind::Album);
            if params.is_empty()
                && let Some(album) = list.iter().find_map(album)
            {
                self.probe_album(&album, &mut out);
            }
        }
        trim(&out.join("\n")).to_string()
    }

    fn probe_album(&self, album: &Item, out: &mut Vec<String>) {
        let title = take(&album.title, 28);
        let page = match self.browse(&album.id) {
            Ok(p) => p,
            Err(e) => return out.push(format!("album page '{title}': failed, {e}")),
        };
        let rows = parse::rows_of(&page);
        out.push(format!("album page '{title}': {} rows", rows.len()));
        for r in rows.iter().take(3) {
            let fixed = r.get("fixedColumns").filter(|_| r.array("fixedColumns").is_some());
            let fixed = fixed.map(Value::written);
            let read = parse::list_item(r).map(|i| format!("{}s by '{}'", i.duration_ms / 1000, take(&i.artist, 20)));
            out.push(format!(
                "  {}, fixed {}, read as {}",
                parse::row_shape(r),
                fixed.as_deref().map_or("none", |f| take(f, 220)),
                read.as_deref().unwrap_or("-"),
            ));
        }
    }

    /// One filtered list: rows in YouTube Music's order, at most 30.
    pub fn search_list(&self, words: &str, params: &str) -> Answer<Vec<Item>> {
        let words = trim(words);
        if words.is_empty() {
            return Ok(Vec::new());
        }
        Ok(parse::items(Some(&self.ask(words, params)?), 30))
    }

    /// Home's shelves: two more pages, Explore when Home is thin.
    pub fn home(&self) -> Answer<Vec<Shelf>> {
        let mut shelves = Vec::new();
        if let Ok(res) = self.browse("FEmusic_home") {
            parse::shelves_into(&res, &mut shelves);
            let mut token = parse::continuation(&res);
            for _ in 0..2 {
                if token.is_empty() || shelves.len() >= 10 {
                    break;
                }
                let Ok(next) = self.post("browse", Object::new(), &page_query(&token)) else {
                    break;
                };
                parse::shelves_into(&next, &mut shelves);
                let n = parse::continuation(&next);
                if n == token {
                    break;
                }
                token = n;
            }
        }
        if shelves.len() < 5
            && let Ok(res) = self.browse("FEmusic_explore")
        {
            parse::shelves_into(&res, &mut shelves);
        }
        if shelves.is_empty() {
            parse::shelves_into(&self.browse("FEmusic_charts")?, &mut shelves);
        }
        Ok(shelves)
    }

    /// The charts page's rows, shelf after shelf.
    pub fn charts(&self) -> Answer<Vec<Item>> {
        let mut shelves = Vec::new();
        parse::shelves_into(&self.browse("FEmusic_charts")?, &mut shelves);
        Ok(shelves.into_iter().flat_map(|s| s.items).collect())
    }

    /// An album, playlist or artist page; an album's songs to their end. An artist page that came back without album shelves (a topic channel) gets them
    /// from a search for the artist's name.
    pub fn detail(&self, browse_id: &str, kind: Option<Kind>, fallback_title: &str) -> Answer<Detail> {
        if browse_id.is_empty() || needs_account(browse_id) && !self.signed_in() {
            return Err(Error::NotPublic(format!("not a public page: {browse_id}")));
        }
        let kind = kind.unwrap_or_else(|| parse::kind_of(browse_id, ""));
        let id = if kind == Kind::Artist {
            normalize_artist_id(browse_id)
        } else {
            browse_id.to_string()
        };
        let res = self.browse(&id)?;
        let mut d = parse::detail(&res, &id, kind, fallback_title);
        if kind == Kind::Album {
            let own = ["musicShelfRenderer", "musicPlaylistShelfRenderer"];
            let whole = self.pages(res, own, ALBUM_PAGES, |part| parse::more_tracks(&mut d, part));
            d.whole = whole.unwrap_or(true);
        }
        if kind == Kind::Artist
            && d.shelves.is_empty()
            && !d.title.is_empty()
            && let Ok(res) = self.ask(&d.title, "")
        {
            let all = parse::items(Some(&res), 40);
            for (title, kind) in [("albums", Kind::Album), ("playlists", Kind::Playlist)] {
                let items: Vec<Item> = all.iter().filter(|i| i.kind == kind).cloned().collect();
                if !items.is_empty() {
                    let title = title.into();
                    d.shelves.push(Shelf { title, items });
                }
            }
        }
        Ok(d)
    }

    /// Subscribes the signed-in account to a channel or ends it (upstream Prism B1A2; 12-12 item 3).
    pub fn subscribe(&self, channel_id: &str, on: bool) -> Answer<()> {
        let endpoint = if on {
            "subscription/subscribe"
        } else {
            "subscription/unsubscribe"
        };
        let ids = Value::Array(vec![channel_id.into()]);
        self.call(endpoint, Object::new().put("channelIds", ids), "").map(drop)
    }

    /// Gives a song the signed-in account's dislike (upstream Prism B1A1; 12-12 item 3: the player then skips it).
    pub fn dislike(&self, video_id: &str) -> Answer<()> {
        self.call("like/dislike", target(video_id), "").map(drop)
    }

    pub fn like(&self, video_id: &str, on: bool) -> Answer<()> {
        self.call(like(on), target(video_id), "").map(drop)
    }

    /// An artist's public channel id by name, empty when none.
    pub fn artist_id(&self, name: &str) -> Answer<String> {
        static OTHERS: LazyLock<Regex> = LazyLock::new(|| re(r",|&|feat\.|ft\."));
        let name = trim(OTHERS.split(name).next().unwrap_or_default());
        if name.is_empty() {
            return Ok(String::new());
        }
        let res = self.ask(name, ARTISTS).or_else(|_| self.ask(name, ""))?;
        let all = parse::items(Some(&res), 20);
        let artist = all.iter().find(|i| i.kind == Kind::Artist && !i.id.is_empty());
        if let Some(a) = artist {
            return Ok(normalize_artist_id(&a.id));
        }
        let by = all.into_iter().find(|i| i.playable() && !i.artist_id.is_empty());
        Ok(by.map(|i| i.artist_id).unwrap_or_default())
    }
}

/// Whoever comes first gives what it has; the other is not given.
struct Once {
    given: AtomicBool,
    to: Option<First>,
}

impl Once {
    fn give(&self, res: &Value, songs: bool) {
        if self.given.swap(true, Ordering::SeqCst) {
            return;
        }
        let s = Search::of([(res, songs)]);
        let some = [&s.songs, &s.videos, &s.albums, &s.artists, &s.playlists];
        if let Some(to) = &self.to
            && some.iter().any(|l| !l.is_empty())
        {
            to(s);
        }
    }
}

/// One search out of its two answers (either may be missing).
///
/// (b106: the Songs filter's rows first, in YouTube Music's own order for songs; the plain answer's rows, the top card's
/// other songs among them, came before them and pushed the searched song down the list)
fn merged(all: Option<&Value>, songs: Option<&Value>) -> Search {
    Search::of(songs.map(|s| (s, true)).into_iter().chain(all.map(|a| (a, false))))
}

fn page_query(token: &str) -> String {
    let token = web::encode(token);
    format!("&ctoken={token}&continuation={token}&type=next")
}

/// The request that gives a like, or takes it back.
pub(super) fn like(on: bool) -> &'static str {
    if on { "like/like" } else { "like/removelike" }
}

fn target(video_id: &str) -> Object {
    Object::new().put("target", Object::new().put("videoId", video_id))
}
