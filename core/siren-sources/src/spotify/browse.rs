//! The browse side's reads (home, explore, search, library, detail pages). Every answer is kept in memory and on disk: a
//! fresh one is used without asking; an older one is still shown at once and used whenever Spotify fails or asks the app
//! to wait; the same path asked twice at once is sent once.
//!
//! A kept answer is a file named by its path's SHA-1: when it was saved (ms), a line break, the JSON.
//!
//! Blocking: for a worker thread, but for [`Mode::Memory`].

use super::api::{Api, Failure, times, written};
use super::{SPOTIFYS, param, with};
use siren_store::{sha1_name, swap_in};
use siren_text::json::{self, Object, Value};
use siren_text::regex::Regex;
use siren_text::{number, re, trim, web};
use std::collections::HashMap;
use std::fs;
use std::path::PathBuf;
use std::sync::atomic::{AtomicI32, AtomicU64, Ordering::Relaxed};
use std::sync::{Arc, Condvar, LazyLock, Mutex, MutexGuard, PoisonError};

const MIN: i64 = 60_000;
const HOUR: i64 = 60 * MIN;
const DAY: i64 = 24 * HOUR;

pub const MY_PLAYLISTS: &str = "/me/playlists?limit=50";
/// How long a question that the web player can answer waits for its page before the developer API is asked.
pub const WEB_WAIT_MS: i64 = 8_000;
/// As long as this for a search sent with Enter.
pub const SENT_WAIT_MS: i64 = 1_500;
/// A term typed on the search page.
pub const TERM_SEARCH: &str = "/search?type=track,artist,album";

static FILTER: LazyLock<Regex> = LazyLock::new(|| re(r"\b(tag|year|genre):"));

/// Asked of the web player before the developer API. Not my own lists ([`is_mine`]) but for those that are Spotify's
/// ([`is_spotifys`]), and not a search with field filters: the web player's search drops those, and home's "new albums" and
/// the explore shelves came out different.
pub fn is_web_first(p: &str) -> bool {
    let filtered = || FILTER.is_match(&web::decode(p).unwrap_or_else(|| p.to_owned()));
    (!is_mine(p) || is_spotifys(p)) && !(p.starts_with("/search") && filtered())
}

/// A playlist that Spotify made, told by its id: the developer API has none of these ("Playlists owned by Spotify return
/// 404 for their items"), so asking it first was a request for nothing.
fn is_spotifys(p: &str) -> bool {
    p.strip_prefix("/playlists/").is_some_and(|id| id.starts_with(SPOTIFYS))
}

/// My own library and playlists: the developer API first, the web player only when it asks to wait or refuses, and an
/// empty web list is no answer (they came back empty and were kept 6 h).
pub fn is_mine(p: &str) -> bool {
    let mine = [
        "/me/tracks",
        "/me/playlists",
        "/me/albums",
        "/me/following",
        "/playlists/",
    ];
    mine.iter().any(|m| p.starts_with(m))
}

/// A list answer with nothing in it (its items, or those of its artists or tracks).
pub fn is_hollow(j: &Value) -> bool {
    let inside = ["artists", "tracks", "items"];
    let items = j
        .array("items")
        .or_else(|| inside.iter().find_map(|k| j.child(k)?.array("items")));
    items.is_some_and(<[Value]>::is_empty)
}

/// A web player's answer for `p` that is no answer: an empty list of my own.
pub fn is_web_hollow(p: &str, j: &Value) -> bool {
    is_mine(p) && is_hollow(j)
}

/// Developer-API answers after which the web player is asked.
const WEB_AFTER: [i32; 3] = [429, 403, 404];

fn is_fixed(p: &str) -> bool {
    p.starts_with("/albums/") || p.starts_with("/tracks/")
}

fn is_slow(p: &str) -> bool {
    p.starts_with("/artists/") || is_fixed(p) || p.starts_with("/search")
}

/// How long an answer is used without asking again.
pub fn fresh_ms(p: &str) -> i64 {
    match p {
        // (the user's own lists: a pull to refresh asks at once, the app's own likes, saves and follows patch them)
        _ if p.starts_with("/me/player/recently-played") => 6 * HOUR,
        // (Spotify's own top lists change slowly)
        _ if p.starts_with("/me/top/") && p.contains("time_range=short_term") => DAY,
        _ if p.starts_with("/me/top/") || p == "/me" => 7 * DAY,
        _ if p.starts_with("/me/") => 6 * HOUR,
        _ if p.starts_with("/playlists/") => 30 * MIN,
        _ if is_fixed(p) => 7 * DAY,
        // (explore's genre and era shelves are searches with filters, the same for days; "new" ones a day)
        _ if p.starts_with("/search") && !is_web_first(p) => {
            if p.contains("tag%3Anew") || p.contains("tag:new") {
                DAY
            } else {
                7 * DAY
            }
        }
        _ if p.starts_with("/search") => 6 * HOUR,
        _ if is_slow(p) => DAY,
        _ => 30 * MIN,
    }
}

/// How long an answer is kept to fall back on.
pub fn keep_ms(p: &str) -> i64 {
    match p {
        _ if is_fixed(p) => 60 * DAY,
        _ if p.starts_with("/me/top/") || p == "/me" || is_slow(p) => 30 * DAY,
        _ => DAY,
    }
}

/// Not a live answer: those are never kept.
pub fn is_cacheable(p: &str) -> bool {
    (!p.starts_with("/me/player") || p.starts_with("/me/player/recently-played")) && !p.contains("/contains")
}

static LIMIT: LazyLock<Regex> = LazyLock::new(|| re(r"([?&])limit=(\d+)"));
static ONE_PLAYLIST: LazyLock<Regex> = LazyLock::new(|| re(r"^/playlists/[^/?]+\?fields=.*$"));
static ARTIST_RECORDS: LazyLock<Regex> =
    LazyLock::new(|| re(r"^/artists/[^/?]+/albums\?include_groups=album,single(&limit=\d+)?$"));
const FULL_LISTS: [&str; 6] = [
    "/me/top/artists?",
    "/me/top/tracks?",
    "/me/tracks?",
    "/me/albums?",
    "/me/playlists?",
    "/me/following?type=artist",
];

/// One address per list: every size of these is asked as its largest page (50; an artist's albums and singles as 10, the
/// most that a development app gets) and cut to the size asked; a playlist asked for some fields only is asked whole (the
/// address its page uses).
pub fn canonical(p: &str) -> String {
    if ONE_PLAYLIST.is_match(p) {
        p.split('?').next().unwrap_or(p).to_owned()
    } else if ARTIST_RECORDS.is_match(p) {
        format!("{}&limit=10", p.split('&').next().unwrap_or(p))
    } else if FULL_LISTS.iter().any(|l| p.starts_with(l)) && !p.contains("offset=") {
        LIMIT.replace_all(p, "${1}limit=50").into_owned()
    } else {
        p.to_owned()
    }
}

fn limit_of(p: &str) -> Option<i32> {
    let n = LIMIT.captures(p)?.get(2)?.as_str();
    number::long(n).and_then(|n| i32::try_from(n).ok())
}

/// The size that `p` asked for, when its answer is a cut of a larger one.
pub fn cut_to(p: &str) -> Option<i32> {
    let whole = canonical(p);
    if whole == p {
        return None;
    }
    let (asked, got) = (limit_of(p)?, limit_of(&whole)?);
    (asked < got).then_some(asked)
}

/// `o` with its list ("items", or one object down as in followed artists) cut to `n`.
pub fn cut(o: &Value, n: usize) -> Value {
    let cut_in = |x: &Value| match x.array("items") {
        Some(a) if a.len() > n => with(x, "items", Value::Array(a[..n].to_vec())),
        _ => x.clone(),
    };
    if o.has("items") {
        return cut_in(o);
    }
    let inner = o.entries().iter().find(|(_, v)| v.has("items"));
    inner.map_or_else(|| o.clone(), |(k, v)| with(o, k, cut_in(v)))
}

/// The kept list each kind of like, save or follow is in.
fn list_of(kind: &str) -> Option<&'static str> {
    match kind {
        "track" => Some("/me/tracks"),
        "album" => Some("/me/albums"),
        "artist" => Some("/me/following?type=artist"),
        "playlist" => Some("/me/playlists"),
        _ => None,
    }
}

/// The kind (track, album, artist, playlist) and ids of a like, save or follow; None: another change.
fn saved_change(method: &str, path: &str) -> Option<(String, Vec<String>)> {
    if !["PUT", "DELETE"].contains(&method) {
        return None;
    }
    let ids = |name: &str| -> Vec<String> {
        let all = param(path, name).unwrap_or_default();
        all.split(',')
            .map(|i| trim(i).to_owned())
            .filter(|i| !i.is_empty())
            .collect()
    };
    let (kind, ids) = match path.split('?').next().unwrap_or(path) {
        "/me/library" => {
            let uris = ids("uris");
            let uris: Vec<(&str, &str)> = uris
                .iter()
                .filter_map(|u| match u.split(':').collect::<Vec<_>>()[..] {
                    ["spotify", kind, id] => Some((kind, id)),
                    _ => None,
                })
                .collect();
            let kind = uris.first()?.0;
            if uris.iter().any(|u| u.0 != kind) {
                return None;
            }
            list_of(kind)?;
            (kind.to_owned(), uris.iter().map(|u| u.1.to_owned()).collect())
        }
        "/me/tracks" => ("track".into(), ids("ids")),
        "/me/albums" => ("album".into(), ids("ids")),
        "/me/following" if param(path, "type").as_deref() == Some("artist") => ("artist".into(), ids("ids")),
        _ => return None,
    };
    (!ids.is_empty()).then_some((kind, ids))
}

// ---- what is kept

/// An answer. `version`: a number of its own while it is kept in memory, 0 for one that is not.
#[derive(Clone, Debug, PartialEq)]
pub struct Said {
    pub version: u64,
    pub json: Arc<str>,
    /// Spotify was asked and could not answer: this is the kept answer, past its time.
    pub old: bool,
}

#[derive(Clone)]
struct Saved {
    at: i64,
    said: Said,
}

/// Where an answer may come from.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Mode {
    /// Spotify, unless what is kept is fresh.
    Live,
    /// Never the network: a page draws its last rows at once, then loads them fresh.
    Saved,
    /// Nor the disk: while a frame is drawn.
    Memory,
}

/// What only the app has: Spotify's web player in its hidden page, and the time.
pub trait Host: Send + Sync {
    /// It can answer this path and is switched on.
    fn handles(&self, path: &str) -> bool;
    /// On, and its page has not failed lately.
    fn usable(&self) -> bool;
    /// Its answer in the developer API's shape, its page waited for.
    fn ask(&self, path: &str) -> Option<Value>;
    /// As [`ask`](Self::ask), but a page still starting is waited for up to `ms` only.
    fn ask_soon(&self, path: &str, ms: i64) -> Option<Value>;
    /// [`ask_soon`](Self::ask_soon) would wait now (a page not started yet is started).
    fn waits(&self, path: &str) -> bool;
    /// Asked now, it answers without a wait.
    fn ready(&self, path: &str) -> bool;
    /// Spotify's radio playlist for a song or artist.
    fn radio(&self, seed_uri: &str) -> Option<String>;

    /// An answer of this path has a second copy that no age drops ([`Browse::set_pin_dir`]).
    fn is_pinned(&self, path: &str) -> bool;
    /// Wall clock (ms).
    fn now(&self) -> i64;
    fn pause(&self, ms: i64);
    /// A search is sent; one waited this long for the web player's page.
    fn search_sent(&self);
    fn search_waited(&self, ms: i64);
}

/// One question on its way, and the others that wait for its answer.
#[derive(Default)]
struct Flight {
    answer: Mutex<Option<Result<Said, Failure>>>,
    came: Condvar,
}

/// What the web player answered since the app started, for the self test.
#[derive(Default)]
pub struct Counts {
    pub answers: AtomicI32,
    pub failed: AtomicI32,
    /// Answers of my own lists that came back empty and were not used, and the last one's path.
    pub empty: AtomicI32,
    pub last_empty: Mutex<Option<String>>,
}

pub struct Browse {
    api: Arc<Api>,
    host: Arc<dyn Host>,
    dir: PathBuf,
    pin_dir: Mutex<Option<PathBuf>>,
    memory: Mutex<HashMap<String, Saved>>,
    versions: AtomicU64,
    flying: Mutex<HashMap<String, Arc<Flight>>>,
    /// When the answer on disk for a dropped path was saved: its file need not be read again to find it dropped.
    stale_at: Mutex<HashMap<String, i64>>,
    /// Searches sent with Enter, and until when each waits for the web player's page.
    sent_until: Mutex<HashMap<String, i64>>,
    /// A playlist's `snapshot_id` when that answer was saved. Kept on disk with the answers, as is the next.
    snapshots: Mutex<Option<HashMap<String, String>>>,
    /// When each path prefix was last dropped: the files' names are hashes, and an answer saved before a drop must not
    /// come back after a restart.
    dropped: Mutex<Option<HashMap<String, i64>>>,
    pub web: Counts,
}

fn lock<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

/// A kept answer's file: when it was saved, and its JSON as it is written.
fn parts(file: &str) -> Option<(i64, &str)> {
    let (at, json) = file.split_once('\n').unwrap_or((file, file));
    Some((number::long(at)?, json))
}

impl Browse {
    pub fn new(api: Arc<Api>, host: Arc<dyn Host>, dir: PathBuf) -> Browse {
        Browse {
            api,
            host,
            dir,
            pin_dir: Mutex::new(None),
            memory: Mutex::default(),
            versions: AtomicU64::new(1),
            flying: Mutex::default(),
            stale_at: Mutex::default(),
            sent_until: Mutex::default(),
            snapshots: Mutex::new(None),
            dropped: Mutex::new(None),
            web: Counts::default(),
        }
    }

    fn file(&self, path: &str) -> PathBuf {
        self.dir.join(sha1_name(path) + ".json")
    }

    // ---- "my" artists' pages: a second copy of some answers in the app's data folder, so that they open after the cache
    // is cleared, after keep_ms, and offline. When Spotify is asked again, and what is sent, do not change.

    pub fn set_pin_dir(&self, dir: Option<PathBuf>) {
        *lock(&self.pin_dir) = dir;
    }

    fn pin_file(&self, path: &str) -> Option<PathBuf> {
        let dir = lock(&self.pin_dir);
        Some(dir.as_ref()?.join(sha1_name(path) + ".json"))
    }

    fn pinned(&self, path: &str) -> Option<(i64, Arc<str>)> {
        let text = fs::read_to_string(self.pin_file(path)?).ok()?;
        let (at, json) = parts(&text)?;
        json::object(json).ok()?;
        Some((at, json.into()))
    }

    /// Copies what is kept for `path` to the pinned copies (an artist just became "mine"); false when nothing is kept.
    pub fn pin(&self, path: &str) -> bool {
        let from = self.file(path);
        if !from.is_file() {
            return self.pinned(path).is_some();
        }
        let copied = self.pin_file(path).and_then(|to| {
            let text = fs::read_to_string(from).ok()?;
            swap_in(&to, &text, false).ok()
        });
        copied.is_some()
    }

    pub fn unpin(&self, path: &str) {
        if let Some(f) = self.pin_file(path) {
            let _ = fs::remove_file(f);
        }
    }

    // ---- what is kept

    fn in_memory(&self, path: &str) -> Option<Saved> {
        lock(&self.memory).get(path).cloned()
    }

    fn put(&self, path: &str, at: i64, json: Arc<str>) -> Said {
        let version = self.versions.fetch_add(1, Relaxed);
        let said = Said {
            version,
            json,
            old: false,
        };
        let saved = Saved { at, said: said.clone() };
        lock(&self.memory).insert(path.to_owned(), saved);
        said
    }

    /// The last answer kept for `path`, however old (within [`keep_ms`]). Never touches the network.
    pub fn saved(&self, path: &str) -> Option<Said> {
        self.kept(path).map(|s| s.said)
    }

    fn kept(&self, path: &str) -> Option<Saved> {
        if let Some(s) = self.in_memory(path) {
            return Some(s);
        }
        let stale = lock(&self.stale_at).get(path).copied();
        if stale.is_some_and(|at| self.dropped_since(path, at)) {
            return None;
        }
        let into_memory = |(at, json)| Saved {
            at,
            said: self.put(path, at, json),
        };
        let pinned = || {
            self.pinned(path)
                .filter(|(at, _)| !self.dropped_since(path, *at))
                .map(into_memory)
        };
        let f = self.file(path);
        if !f.is_file() {
            return pinned();
        }
        let text = fs::read_to_string(&f).ok()?;
        let (at, json) = parts(&text)?;
        if self.host.now() - at > keep_ms(path) {
            let _ = fs::remove_file(f);
            return pinned();
        }
        // (an answer dropped by a pull to refresh or a change is not drawn or used again, but it stays on disk until a
        // fresh one replaces it, the last thing to fall back on while Spotify asks to wait)
        if self.dropped_since(path, at) {
            lock(&self.stale_at).insert(path.to_owned(), at);
            return None;
        }
        json::object(json).ok()?;
        Some(into_memory((at, json.into())))
    }

    /// Whether what is kept for `path` has `words` in it as they are written: many long lists are gone through this way
    /// without one of them being read.
    pub fn keeps(&self, path: &str, words: &str) -> bool {
        let own = canonical(path);
        match self.in_memory(&own) {
            Some(s) => s.said.json.contains(words),
            None => fs::read_to_string(self.file(&own)).is_ok_and(|t| t.contains(words)),
        }
    }

    /// The last answer kept for `path` however it was dropped, within [`keep_ms`]: what is fallen back on when Spotify
    /// can't answer.
    pub fn last_kept(&self, path: &str) -> Option<Said> {
        if let Some(s) = self.saved(path) {
            return Some(s);
        }
        let text = fs::read_to_string(self.file(path)).ok()?;
        let (at, json) = parts(&text)?;
        if self.host.now() - at > keep_ms(path) {
            return None;
        }
        // (an empty list of my own is nothing to fall back on)
        let o = json::object(json).ok()?;
        (!is_web_hollow(path, &o)).then(|| Said {
            version: 0,
            json: json.into(),
            old: false,
        })
    }

    fn keep(&self, path: &str, json: String, at: i64) -> Said {
        let text = format!("{at}\n{json}");
        let said = self.put(path, at, json.into());
        lock(&self.stale_at).remove(path);
        let _ = swap_in(&self.file(path), &text, false);
        if let Some(f) = self.pin_file(path)
            && self.host.is_pinned(path)
        {
            let _ = swap_in(&f, &text, false);
        }
        said
    }

    fn is_fresh(&self, path: &str, s: &Saved) -> bool {
        self.host.now() - s.at < fresh_ms(path)
    }

    // ---- asking

    /// The answer for `path`'s own address ([`canonical`]): [`as_asked`] cuts it to the size asked.
    pub fn get(&self, path: &str, mode: Mode) -> Result<Said, Failure> {
        self.get_exact(&canonical(path), mode)
    }

    /// [`get`](Self::get) for a search that the user sent (Enter or a picked term): the web player's page is waited for
    /// [`SENT_WAIT_MS`] from now, also where the preview of the same term waits for it already, then the developer API is
    /// asked (one request more, only while the page is not up; not when that API could not answer now).
    pub fn get_sent(&self, path: &str, mode: Mode) -> Result<Said, Failure> {
        let own = canonical(path);
        let until = self.host.now() + SENT_WAIT_MS;
        lock(&self.sent_until).insert(own.clone(), until);
        let r = self.get(path, mode);
        lock(&self.sent_until).remove(&own);
        r
    }

    /// `path` asked now is the web player's to answer, not the developer API's.
    pub fn is_web_now(&self, path: &str) -> bool {
        let h = &self.host;
        h.handles(path) && h.usable() && is_web_first(path) && h.ready(path)
    }

    /// The web player's answer for `path`, its page waited for: [`WEB_WAIT_MS`], a term's search until it is sent.
    fn web_soon(&self, path: &str) -> Option<Value> {
        let h = &self.host;
        if !path.starts_with(TERM_SEARCH) {
            return h.ask_soon(path, WEB_WAIT_MS);
        }
        let from = h.now();
        while h.waits(path) {
            let now = h.now();
            let sent = lock(&self.sent_until).get(path).copied();
            if now - from >= WEB_WAIT_MS || sent.is_some_and(|until| now >= until) && self.api.free_for(path) {
                h.search_waited(now - from);
                return None;
            }
            h.pause(100);
        }
        h.search_waited(h.now() - from);
        let answer = h.ask_soon(path, 0)?;
        h.search_sent();
        Some(answer)
    }

    fn get_exact(&self, path: &str, mode: Mode) -> Result<Said, Failure> {
        let cacheable = is_cacheable(path);
        if mode != Mode::Live {
            // (a page's first draw: a dropped answer too, so that a pull to refresh keeps the rows it had until the fresh
            // ones come)
            let s = match mode {
                _ if !cacheable => None,
                Mode::Memory => self.in_memory(path).map(|s| s.said),
                _ => self.last_kept(path),
            };
            return s.ok_or_else(|| Failure::NotSaved(path.to_owned()));
        }
        if !cacheable {
            let answer = self.api.call("GET", path, None)?;
            return Ok(Said {
                version: 0,
                json: answer.written().into(),
                old: false,
            });
        }
        let s = self.kept(path);
        if let Some(s) = &s
            && (self.is_fresh(path, s) || self.is_unchanged(path))
        {
            return Ok(s.said.clone());
        }
        let s = s.map(|s| s.said);
        let (flight, mine) = {
            let mut flying = lock(&self.flying);
            match flying.get(path) {
                Some(f) => (f.clone(), false),
                None => {
                    let f = Arc::new(Flight::default());
                    flying.insert(path.to_owned(), f.clone());
                    (f, true)
                }
            }
        };
        let answer = if mine {
            // (between the look at what is kept and here, another's question may have been answered: not sent again)
            let came = self.kept(path).filter(|s| self.is_fresh(path, s)).map(|s| Ok(s.said));
            let answer = came.unwrap_or_else(|| {
                let o = self.fetch(path)?;
                self.note_snapshot(path, &o);
                Ok(self.keep(path, o.written(), self.host.now()))
            });
            *lock(&flight.answer) = Some(answer.clone());
            flight.came.notify_all();
            lock(&self.flying).remove(path);
            answer
        } else {
            let mut there = lock(&flight.answer);
            loop {
                if let Some(answer) = &*there {
                    break answer.clone();
                }
                there = flight.came.wait(there).unwrap_or_else(PoisonError::into_inner);
            }
        };
        answer.or_else(|e| {
            s.or_else(|| self.last_kept(path))
                .map(|s| Said { old: true, ..s })
                .ok_or(e)
        })
    }

    /// One answer from the network: the web player first, its page waited for (the screen shows what is kept meanwhile),
    /// else the developer API; when that asks to wait, or refuses a path that development apps lost in Feb 2026 (others'
    /// playlists' songs, an artist's top songs), the web player again, waiting for its page; when that fails too, the
    /// developer API's error.
    fn fetch(&self, path: &str) -> Result<Value, Failure> {
        let handled = self.host.handles(path);
        if handled
            && self.host.usable()
            && is_web_first(path)
            && let Some(o) = self.web_soon(path)
            && !self.is_empty(path, &o)
        {
            self.web.answers.fetch_add(1, Relaxed);
            return Ok(o);
        }
        if path.starts_with(TERM_SEARCH) {
            self.host.search_sent();
        }
        let e = match self.api.call("GET", path, None) {
            Err(e @ Failure::Api { code, .. }) if handled && WEB_AFTER.contains(&code) => e,
            answer => return answer,
        };
        self.web_answer(path, self.host.ask(path)).ok_or(e)
    }

    /// An empty list of my own is no answer: noted.
    fn is_empty(&self, path: &str, o: &Value) -> bool {
        let empty = is_web_hollow(path, o);
        if empty {
            self.web.empty.fetch_add(1, Relaxed);
            *lock(&self.web.last_empty) = Some(path.to_owned());
        }
        empty
    }

    /// What the web player answered, counted.
    fn web_answer(&self, path: &str, o: Option<Value>) -> Option<Value> {
        let Some(o) = o else {
            self.web.failed.fetch_add(1, Relaxed);
            return None;
        };
        if self.is_empty(path, &o) {
            return None;
        }
        self.web.answers.fetch_add(1, Relaxed);
        Some(o)
    }

    /// An answer that only the web player has (Siren's own `/artists/{id}/overview`), kept like the others. `wait` false: a
    /// fresh kept one or none, nothing sent; true: the web player is asked when none is fresh, else the last kept one,
    /// however old.
    pub fn web(&self, path: &str, wait: bool, mode: Mode) -> Option<Said> {
        if mode == Mode::Memory {
            return self.in_memory(path).map(|s| s.said);
        }
        let s = self.kept(path);
        let fresh = s.as_ref().is_some_and(|s| self.is_fresh(path, s));
        let s = s.map(|s| s.said);
        if mode == Mode::Saved || fresh {
            return s;
        }
        if !wait {
            return None;
        }
        if !self.host.handles(path) || !self.host.usable() {
            return s;
        }
        match self.web_answer(path, self.host.ask(path)) {
            Some(o) => Some(self.keep(path, o.written(), self.host.now())),
            None => s,
        }
    }

    /// `path` from what is kept while fresh, else from the web player only: never the developer API. For background work
    /// that can wait a day.
    pub fn web_only(&self, path: &str) -> Option<Said> {
        let own = canonical(path);
        if let Some(s) = self.kept(&own).filter(|s| self.is_fresh(&own, s)) {
            return Some(s.said);
        }
        if !self.host.handles(&own) || !self.host.usable() {
            return None;
        }
        let o = self.web_answer(&own, self.host.ask_soon(&own, WEB_WAIT_MS))?;
        Some(self.keep(&own, o.written(), self.host.now()))
    }

    pub fn radio(&self, seed_uri: &str) -> Option<String> {
        self.host.usable().then(|| self.host.radio(seed_uri))?
    }

    // ---- a playlist is asked again only when its snapshot_id in the list of my playlists has changed

    fn snapshots(&self) -> MutexGuard<'_, Option<HashMap<String, String>>> {
        let mut s = lock(&self.snapshots);
        s.get_or_insert_with(|| {
            let o = fs::read_to_string(self.dir.join("snapshots")).ok();
            let o = o.and_then(|s| json::object(&s).ok()).unwrap_or(Value::Null);
            o.entries().iter().map(|(k, v)| (k.clone(), v.as_text())).collect()
        });
        s
    }

    /// The snapshot_id that the saved list of my playlists gives `id`.
    fn listed_snapshot(&self, id: &str) -> Option<String> {
        let list = json::object(&self.saved(MY_PLAYLISTS)?.json).ok()?;
        let mine = list.array("items")?.iter().find(|p| p.text("id") == id)?;
        Some(mine.text("snapshot_id")).filter(|s| !s.is_empty())
    }

    fn note_snapshot(&self, path: &str, o: &Value) {
        let Some(id) = playlist_id(path) else { return };
        let own = Some(o.text("snapshot_id")).filter(|s| !s.is_empty());
        let Some(snapshot) = own.or_else(|| self.listed_snapshot(id)) else {
            return;
        };
        let mut all = self.snapshots();
        let all = all.get_or_insert_default();
        all.insert(path.to_owned(), snapshot);
        let o: Value = all.iter().fold(Object::new(), |o, (k, v)| o.put(k, &**v)).into();
        let _ = swap_in(&self.dir.join("snapshots"), &o.written(), false);
    }

    fn is_unchanged(&self, path: &str) -> bool {
        let Some(id) = playlist_id(path) else {
            return false;
        };
        let had = self.snapshots().get_or_insert_default().get(path).cloned();
        had.is_some() && self.listed_snapshot(id) == had
    }

    // ---- dropping

    fn dropped(&self) -> MutexGuard<'_, Option<HashMap<String, i64>>> {
        let mut d = lock(&self.dropped);
        d.get_or_insert_with(|| {
            let o = fs::read_to_string(self.dir.join("dropped"));
            times(o.as_deref().unwrap_or("{}"))
        });
        d
    }

    fn dropped_since(&self, path: &str, at: i64) -> bool {
        let dropped = self.dropped();
        let mut all = dropped.iter().flatten();
        all.any(|(prefix, t)| path.starts_with(&**prefix) && at <= *t)
    }

    /// Drops what is kept under these path prefixes: asked again before it is used, the old answers left on disk only to
    /// fall back on until fresh ones replace them. `erase`: gone from disk too (signing out).
    pub fn forget(&self, prefixes: &[&str], erase: bool) {
        let now = self.host.now();
        let under = |path: &str| prefixes.iter().any(|p| path.starts_with(p));
        {
            let mut dropped = self.dropped();
            let dropped = dropped.get_or_insert_default();
            dropped.extend(prefixes.iter().map(|p| (p.to_string(), now)));
            // (a broader prefix covers the narrower ones)
            dropped.retain(|k, _| !prefixes.iter().any(|p| k != p && k.starts_with(p)));
            let _ = swap_in(&self.dir.join("dropped"), &written(dropped), false);
        }
        let mut gone = Vec::new();
        lock(&self.memory).retain(|k, _| {
            let stays = !under(k);
            if !stays {
                gone.push(k.clone());
            }
            stays
        });
        if !erase {
            return;
        }
        for path in gone {
            let _ = fs::remove_file(self.file(&path));
        }
        if prefixes.contains(&"/") {
            let pins = lock(&self.pin_dir).clone();
            let files = |dir: &PathBuf| fs::read_dir(dir).into_iter().flatten().flatten();
            for f in files(&self.dir).filter(|f| f.file_name() != "dropped") {
                let _ = fs::remove_file(f.path());
            }
            for f in pins.iter().flat_map(files) {
                let _ = fs::remove_file(f.path());
            }
        }
    }

    // ---- changing

    /// A change (like, save, follow, playlist edit): sent at once. A like, save or follow puts itself into the kept list it
    /// changes ([`patch`](Self::patch)); anything else drops what it changes, asked again next time. With Spotify's answer:
    /// the paths whose kept answers are new now.
    pub fn change(&self, method: &str, path: &str, body: Option<&str>) -> Result<(Value, Vec<String>), Failure> {
        let r = self.api.call(method, path, body)?;
        let patched = if let Some((kind, ids)) = saved_change(method, path) {
            self.patch(&kind, &ids, method == "PUT")
        } else {
            if path.starts_with("/me/player") {
            } else if path.starts_with("/playlists/") || path.starts_with("/me/playlists") {
                self.forget(&["/me/playlists", "/playlists/"], false);
            } else {
                self.forget(&["/me/"], false);
            }
            vec![]
        };
        Ok((r, patched))
    }

    /// `ids` of `kind` put into (`add`) or taken out of the pages of its kept list read this run: taken out of every page;
    /// put at the top of the first page with the thing's own answer when one is kept (an album page, a song in any list),
    /// else that first page is asked again. Pages not read this run are asked again (their files' names can't be listed).
    /// The patched pages count as just read.
    fn patch(&self, kind: &str, ids: &[String], add: bool) -> Vec<String> {
        let Some(prefix) = list_of(kind) else {
            return vec![];
        };
        let all = lock(&self.memory).clone();
        let pages = all.iter().filter(|(p, _)| p.starts_with(prefix));
        let pages: Vec<(&String, Value)> = pages
            .filter_map(|(p, s)| Some((p, json::object(&s.said.json).ok()?)))
            .collect();
        self.forget(&[prefix], false);
        let at = self.host.now() + 1;
        // (what is kept is looked through without the pages just dropped)
        let found: Vec<Value> = if add {
            let rest: Vec<_> = all.iter().filter(|(p, _)| !p.starts_with(prefix)).collect();
            ids.iter().filter_map(|id| find_kept(&rest, kind, id)).collect()
        } else {
            vec![]
        };
        let mut patched = Vec::new();
        for (p, page) in pages {
            let first = !p.contains("offset=") && !p.contains("after=");
            if add && first && found.len() < ids.len() {
                continue;
            }
            let mut o = remove_from(&page, ids, kind);
            if add && first {
                o = insert_into(&o, &found, kind, &stamp(self.host.now()));
            }
            self.keep(p, o.written(), at);
            patched.push(p.clone());
        }
        patched
    }
}

/// The answer for `path`, of the one kept for its own address.
pub fn as_asked(path: &str, kept: &Arc<str>) -> Arc<str> {
    match cut_to(path) {
        Some(n) => match json::object(kept) {
            Ok(o) => cut(&o, n.max(0) as usize).written().into(),
            Err(_) => kept.clone(),
        },
        None => kept.clone(),
    }
}

static PLAYLIST: LazyLock<Regex> = LazyLock::new(|| re(r"^/playlists/([^/?]+)(/items|/tracks)?(\?.*)?$"));

fn playlist_id(path: &str) -> Option<&str> {
    Some(PLAYLIST.captures(path)?.get(1)?.as_str())
}

/// The list part of a kept page changed (followed artists are one object down).
fn on_list(page: &Value, change: impl Fn(&Value, &[Value]) -> Value) -> Value {
    let list = page.child("artists").unwrap_or(page);
    let Some(items) = list.array("items") else {
        return page.clone();
    };
    let list = change(list, items);
    if page.child("artists").is_some() {
        with(page, "artists", list)
    } else {
        list
    }
}

fn remove_from(page: &Value, ids: &[String], kind: &str) -> Value {
    on_list(page, |list, items| {
        let is_gone = |x: &Value| x.is_object() && ids.contains(&x.child(kind).unwrap_or(x).text("id"));
        let left: Vec<Value> = items.iter().filter(|x| !is_gone(x)).cloned().collect();
        let gone = (items.len() - left.len()) as i32;
        let list = with(list, "items", Value::Array(left));
        if gone > 0 && list.has("total") {
            let total = (list.int("total", 0) - gone).max(0);
            with(&list, "total", total)
        } else {
            list
        }
    })
}

fn insert_into(page: &Value, things: &[Value], kind: &str, stamp: &str) -> Value {
    on_list(page, |list, items| {
        let row = |x: &Value| match kind {
            "artist" | "playlist" => x.clone(),
            _ => Object::new().put("added_at", stamp).put(kind, x.clone()).into(),
        };
        let all = things.iter().map(row).chain(items.iter().cloned()).collect();
        let list = with(list, "items", Value::Array(all));
        if list.has("total") {
            let total = list.int("total", 0) + things.len() as i32;
            with(&list, "total", total)
        } else {
            list
        }
    })
}

/// The answer kept this run for a `kind` with this `id` (an album page, a song in any kept list).
fn find_kept(kept: &[(&String, &Saved)], kind: &str, id: &str) -> Option<Value> {
    let own = |path: String| {
        let s = kept.iter().find(|(p, _)| **p == path)?.1;
        json::object(&s.said.json).ok()
    };
    match kind {
        "album" => {
            if let Some(o) = own(format!("/albums/{id}")) {
                let rest = o.entries().iter().filter(|(k, _)| k != "tracks");
                return Some(Value::Object(rest.cloned().collect()));
            }
        }
        "artist" => {
            if let Some(o) = own(format!("/artists/{id}")) {
                return Some(o);
            }
        }
        _ => {}
    }
    let named = kept.iter().filter(|(_, s)| s.said.json.contains(id));
    named
        .filter_map(|(_, s)| json::object(&s.said.json).ok())
        .find_map(|o| look(&o, kind, id, 0).cloned())
}

fn look<'a>(x: &'a Value, kind: &str, id: &str, depth: i32) -> Option<&'a Value> {
    if depth > 6 {
        return None;
    }
    if x.is_object() && x.text("id") == id && x.text("type") == kind && x.has("name") {
        return Some(x);
    }
    let inside = x.entries().iter().map(|(_, v)| v).chain(x.items());
    inside.into_iter().find_map(|v| look(v, kind, id, depth + 1))
}

/// `ms` as Spotify writes a time ("2026-12-22T18:30:28Z").
fn stamp(ms: i64) -> String {
    let secs = ms.div_euclid(1000);
    let (days, s) = (secs.div_euclid(86_400), secs.rem_euclid(86_400));
    // (days since 1970 as a date of the calendar: years from March, so that a leap day is a year's last)
    let z = days + 719_468;
    let (era, day) = (z.div_euclid(146_097), z.rem_euclid(146_097));
    let year = (day - day / 1460 + day / 36_524 - day / 146_096) / 365;
    let of_year = day - (365 * year + year / 4 - year / 100);
    let from_march = (5 * of_year + 2) / 153;
    let d = of_year - (153 * from_march + 2) / 5 + 1;
    let m = (from_march + 2) % 12 + 1;
    let y = era * 400 + year + (m <= 2) as i64;
    format!("{y:04}-{m:02}-{d:02}T{:02}:{:02}:{:02}Z", s / 3600, s / 60 % 60, s % 60)
}

#[cfg(test)]
mod tests {
    use super::{fresh_ms, is_web_first, is_web_hollow, stamp};
    use siren_text::json;

    #[test]
    fn spotifys_own_playlists_are_the_web_players_to_answer() {
        for p in ["", "?limit=50", "/items?limit=50"] {
            let own = format!("/playlists/37i9dQZF1E35aaaaaaaaaa{p}");
            assert!(is_web_first(&own), "{own}");
            assert!(!is_web_first(&format!("/playlists/1234567890123456789012{p}")));
            // (an empty one is no answer still: the developer API is asked after it, as before)
            assert!(is_web_hollow(&own, &json::object(r#"{"items":[]}"#).unwrap()));
        }
        // what is made for the listener: the web player's alone, asked again after 6 h
        assert!(is_web_first("/me/made"));
        assert_eq!(fresh_ms("/me/made"), 6 * 3_600_000);
    }

    #[test]
    fn times_as_spotify_writes_them() {
        for (ms, s) in [
            (0, "1970-01-01T00:00:00Z"),
            (951_782_400_000, "2000-02-29T00:00:00Z"),
            (1_797_877_828_999, "2026-12-21T18:30:28Z"),
            (4_107_542_399_000, "2100-02-28T23:59:59Z"),
            (4_107_542_400_000, "2100-03-01T00:00:00Z"),
        ] {
            assert_eq!(stamp(ms), s);
        }
    }
}
