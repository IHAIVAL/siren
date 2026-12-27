//! The developer API's requests. Only `https://api.spotify.com/` ever gets the token.
//!
//! Its limits, as the app learned them: Retry-After is honoured whole and kept across restarts, so that asking early
//! never stretches Spotify's window; QUOTA_EXCEEDED (a developer app's daily quota) waits up to a day, for its own kind
//! of request. Playback commands and the device list have their own short wait, so that a browsing limit never blocks
//! ⏯ ⏭ or Connect. At most two browsing requests at once, [`PACE_MS`] apart, [`PACE_SLOW_MS`] for two minutes after a
//! 429; a browsing wait up to [`WAIT_INLINE_MS`] is waited out, a longer one fails with its length, so that pages can say
//! so and ask again when it ends; the day's browsing stops at [`BROWSE_BUDGET`]; a path that Spotify refused (403, 404)
//! is not asked again for a week.
//!
//! Blocking: for a worker thread.

use siren_net::{Http, NetError, Request};
use siren_text::json::{self, Object, Value};
use siren_text::regex::Regex;
use siren_text::{number, re, trim};
use std::cmp::Reverse;
use std::collections::{BTreeMap, HashMap};
use std::fmt::{self, Write};
use std::sync::atomic::{AtomicI32, AtomicI64, Ordering::Relaxed};
use std::sync::{Arc, Condvar, LazyLock, Mutex, MutexGuard, PoisonError};

pub const API: &str = "https://api.spotify.com/v1";
const HOSTS: &[&str] = &["api.spotify.com"];

/// Browsing requests a day: past it screens use what is kept.
pub const BROWSE_BUDGET: i32 = 1500;
pub const WAIT_INLINE_MS: i64 = 30_000;
pub const PACE_MS: i64 = 260;
pub const PACE_SLOW_MS: i64 = 700;
const SLOW_AFTER_429_MS: i64 = 120_000;
pub const REFUSED_MS: i64 = 7 * 24 * 3_600_000;
/// The longest wait of a play command that is waited out.
const PLAY_WAIT_MS: i64 = 2_500;

pub fn is_allowed_url(url: &str) -> bool {
    url.starts_with("https://api.spotify.com/")
}

/// Playback commands and the device list: never held by a browsing wait.
pub fn is_play_command(method: &str, path: &str) -> bool {
    path.starts_with("/me/player") && (method != "GET" || path.starts_with("/me/player/devices"))
}

/// A GET that is not the player's own state, queue or devices.
pub fn is_browsing(method: &str, path: &str) -> bool {
    method == "GET" && (!path.starts_with("/me/player") || path.starts_with("/me/player/recently-played"))
}

static ID: LazyLock<Regex> = LazyLock::new(|| re("^[0-9A-Za-z]{16,}$"));

/// The path without its query, every id as "*": what kind of request it is.
pub fn kind(path: &str) -> String {
    let path = if path.starts_with("http") {
        path.strip_prefix(API).unwrap_or(path)
    } else {
        path
    };
    let parts = bare(path).split('/').map(|p| if ID.is_match(p) { "*" } else { p });
    parts.collect::<Vec<_>>().join("/")
}

/// The group that a request's daily quota is counted in, as far as the app can tell: Spotify does not publish them; the
/// first part of the path is the guess ("/albums", "/me/tracks").
pub fn bucket(path: &str) -> String {
    let kind = kind(path);
    let parts: Vec<&str> = kind.split('/').filter(|p| !p.is_empty()).collect();
    match parts[..] {
        [] => "/".into(),
        ["me", what, ..] => format!("/me/{what}"),
        [first, ..] => format!("/{first}"),
    }
}

/// What a refusal of `path` is remembered under. None: not at all (the account's own reads, which a missing scope or a
/// user not yet registered refuses for a while); a "contains" check by its kind (an endpoint gone for this app); anything
/// else by its own path (someone else's playlist is refused, ours is not).
pub fn refusal_key(path: &str) -> Option<String> {
    let (p, k) = (bare(path), kind(path));
    if k.ends_with("/contains") {
        Some(k)
    } else if p == "/me" || p.starts_with("/me/") {
        None
    } else {
        Some(p.to_owned())
    }
}

fn bare(path: &str) -> &str {
    path.split('?').next().unwrap_or(path)
}

/// `tag` ("ko-KR", "ja") as a request asks for it, English after it: Spotify's names where it has none in that language.
pub fn accept_language(tag: &str) -> String {
    let language = tag.split('-').next().unwrap_or(tag);
    let own = if language == tag {
        tag.to_owned()
    } else {
        format!("{tag},{language};q=0.9")
    };
    match language {
        "" => "en".into(),
        "en" => own,
        _ => format!("{own},en;q=0.5"),
    }
}

// ---- why there is no answer

#[derive(Clone, Debug, PartialEq)]
pub enum Failure {
    /// Spotify's answer, or this app's own refusal to ask. `wait_ms`: how long Spotify asked browsing to wait, when that
    /// is why (0 otherwise).
    Api {
        code: i32,
        message: String,
        reason: String,
        wait_ms: i64,
    },
    /// Nobody answered.
    Net(NetError),
    /// The answer is no JSON.
    NotJson,
    /// Only what is kept was asked for, and nothing is ([`super::browse`]).
    NotSaved(String),
}

impl fmt::Display for Failure {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Failure::Api { message, .. } => f.write_str(message),
            Failure::Net(e) => e.fmt(f),
            Failure::NotJson => f.write_str("the answer is no JSON"),
            Failure::NotSaved(path) => write!(f, "not saved: {path}"),
        }
    }
}

impl std::error::Error for Failure {}

fn failed(code: i32, message: impl Into<String>, reason: impl Into<String>, wait_ms: i64) -> Failure {
    Failure::Api {
        code,
        message: message.into(),
        reason: reason.into(),
        wait_ms,
    }
}

pub type Answer = Result<Value, Failure>;

/// A setting kept across restarts, under the name it has always had.
#[derive(Clone, Debug, PartialEq)]
pub enum Kept {
    /// None: it goes.
    Text(&'static str, Option<String>),
    Int(&'static str, i32),
    Long(&'static str, i64),
}

/// What only the app has: the account, its settings and the time.
pub trait Phone: Send + Sync {
    /// A valid access token, asked for anew when it has run out.
    fn token(&self) -> Result<String, Failure>;
    /// The next [`token`](Self::token) is a new one.
    fn expire(&self);
    /// The app's language ("ko-KR"): what songs, artists and albums are to be called in.
    fn language(&self) -> String;
    fn text(&self, name: &str) -> Option<String>;
    fn int(&self, name: &str) -> i32;
    fn long(&self, name: &str) -> i64;
    fn keep(&self, settings: Vec<Kept>);
    /// Wall clock (ms).
    fn now(&self) -> i64;
    fn sleep(&self, ms: i64);
    /// The day here ("20261222").
    fn today(&self) -> String;
}

const DAY: &str = "api_day";
const DAY_ALL: &str = "api_day_all";
const DAY_BROWSE: &str = "api_day_browse";
const DAY_KINDS: &str = "api_day_kinds";
const DAY_QUOTA: &str = "api_day_quota";
const REFUSED: &str = "api_refused";
const COOLDOWN: &str = "rate_cooldown_until";
const KIND_UNTIL: &str = "rate_kind_until";

/// Names with a time each, kept as a JSON object; read when it is first asked for.
struct Times {
    name: &'static str,
    read: Option<HashMap<String, i64>>,
}

impl Times {
    fn kept(name: &'static str) -> Mutex<Times> {
        Mutex::new(Times { name, read: None })
    }

    fn of(&mut self, phone: &dyn Phone) -> &mut HashMap<String, i64> {
        self.read
            .get_or_insert_with(|| times(phone.text(self.name).as_deref().unwrap_or("{}")))
    }

    fn setting(&self) -> Kept {
        Kept::Text(self.name, self.read.as_ref().map(written))
    }
}

/// A JSON object of times; what is no time ends the reading.
pub(super) fn times(s: &str) -> HashMap<String, i64> {
    let o = json::object(s).unwrap_or(Value::Null);
    let all = o.entries().iter();
    all.map_while(|(k, v)| Some((k.clone(), v.as_long()?))).collect()
}

pub(super) fn written(times: &HashMap<String, i64>) -> String {
    let o = times.iter().fold(Object::new(), |o, (k, v)| o.put(k, *v));
    Value::from(o).written()
}

/// Two at once, in the order they came.
#[derive(Default)]
struct Slots {
    /// How many came, and how many are done.
    turns: Mutex<(u64, u64)>,
    done: Condvar,
}

struct Slot<'a>(&'a Slots);

impl Slots {
    const MOST: u64 = 2;

    fn take(&self) -> Slot<'_> {
        let mut t = lock(&self.turns);
        let mine = t.0;
        t.0 += 1;
        while mine >= t.1 + Self::MOST {
            t = self.done.wait(t).unwrap_or_else(PoisonError::into_inner);
        }
        Slot(self)
    }
}

impl Drop for Slot<'_> {
    fn drop(&mut self) {
        lock(&self.0.turns).1 += 1;
        self.0.done.notify_all();
    }
}

fn lock<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

pub struct Api {
    http: Arc<dyn Http>,
    phone: Arc<dyn Phone>,
    slots: Slots,
    /// When the next browsing request may go out.
    next_pace: Mutex<i64>,
    slow_until: AtomicI64,
    /// Until when browsing waits, every kind of it.
    browse_until: AtomicI64,
    /// QUOTA_EXCEEDED, by [`bucket`]. A second one out of quota while the first still waits means that the quota is one
    /// for all after all: everything waits.
    kind_until: Mutex<Times>,
    play_until: AtomicI64,
    /// Paths and kinds that Spotify refused, until when. A kind is learned from two different refused ids.
    refused: Mutex<Times>,
    /// The day's counts are read and written whole.
    day: Mutex<()>,
    /// This run's.
    by_kind: Mutex<BTreeMap<String, i32>>,
    count_429: AtomicI32,
    budget_refused: AtomicI32,
    refused_skipped: AtomicI32,
    last_wait_ms: AtomicI64,
    last_reason: Mutex<String>,
}

impl Api {
    pub fn new(http: Arc<dyn Http>, phone: Arc<dyn Phone>) -> Api {
        Api {
            browse_until: AtomicI64::new(phone.long(COOLDOWN)),
            http,
            phone,
            slots: Slots::default(),
            next_pace: Mutex::new(0),
            slow_until: AtomicI64::new(0),
            kind_until: Times::kept(KIND_UNTIL),
            play_until: AtomicI64::new(0),
            refused: Times::kept(REFUSED),
            day: Mutex::new(()),
            by_kind: Mutex::default(),
            count_429: AtomicI32::new(0),
            budget_refused: AtomicI32::new(0),
            refused_skipped: AtomicI32::new(0),
            last_wait_ms: AtomicI64::new(0),
            last_reason: Mutex::default(),
        }
    }

    // ---- the day's counts, kept across restarts

    fn is_today(&self) -> bool {
        self.phone.text(DAY).unwrap_or_default() == self.phone.today()
    }

    pub fn api_today(&self) -> i32 {
        let _day = lock(&self.day);
        if self.is_today() { self.phone.int(DAY_ALL) } else { 0 }
    }

    pub fn browse_today(&self) -> i32 {
        let _day = lock(&self.day);
        if self.is_today() { self.phone.int(DAY_BROWSE) } else { 0 }
    }

    /// What was counted today ("GET /me/tracks" → n), in the order it was first asked.
    fn kinds(&self) -> Vec<(String, i32)> {
        let kinds = self.phone.text(DAY_KINDS).and_then(|s| json::object(&s).ok());
        let kinds = kinds.unwrap_or(Value::Null);
        let count = |(k, _): &(String, Value)| (k.clone(), kinds.int(k, 0));
        kinds.entries().iter().map(count).collect()
    }

    fn count_today(&self, browsing: bool, what: &str) {
        let _day = lock(&self.day);
        let (same, today) = (self.is_today(), self.phone.today());
        let had = |name| if same { self.phone.int(name) } else { 0 };
        let mut kinds = if same { self.kinds() } else { vec![] };
        match kinds.iter_mut().find(|(k, _)| k == what) {
            Some(k) => k.1 += 1,
            None => kinds.push((what.to_owned(), 1)),
        }
        let kinds: Value = kinds.iter().fold(Object::new(), |o, (k, n)| o.put(k, *n)).into();
        let mut kept = vec![
            Kept::Text(DAY, Some(today)),
            Kept::Int(DAY_ALL, had(DAY_ALL) + 1),
            Kept::Int(DAY_BROWSE, had(DAY_BROWSE) + browsing as i32),
            Kept::Text(DAY_KINDS, Some(kinds.written())),
        ];
        if !same {
            kept.push(Kept::Text(DAY_QUOTA, None));
        }
        self.phone.keep(kept);
    }

    /// The day's requests by kind, most first.
    pub fn kinds_today(&self) -> Vec<(String, i32)> {
        let _day = lock(&self.day);
        if !self.is_today() {
            return vec![];
        }
        let mut kinds = self.kinds();
        kinds.sort_by_key(|k| Reverse(k.1));
        kinds
    }

    /// The kinds that Spotify answered QUOTA_EXCEEDED for today.
    pub fn quota_kinds_today(&self) -> Vec<String> {
        let _day = lock(&self.day);
        self.quota_kinds()
    }

    fn quota_kinds(&self) -> Vec<String> {
        if !self.is_today() {
            return vec![];
        }
        let all = self.phone.text(DAY_QUOTA).unwrap_or_default();
        all.split('\n').filter(|k| !k.is_empty()).map(str::to_owned).collect()
    }

    fn note_quota(&self, what: String) {
        let _day = lock(&self.day);
        let mut had = self.quota_kinds();
        if !had.contains(&what) {
            had.push(what);
            self.phone.keep(vec![Kept::Text(DAY_QUOTA, Some(had.join("\n")))]);
        }
    }

    // ---- what was refused

    fn refused_now(&self, path: &str) -> bool {
        let now = self.phone.now();
        let keys = [
            refusal_key(path),
            Some(format!("kind:{}", kind(path))),
            Some(bare(path).to_owned()),
        ];
        let mut refused = lock(&self.refused);
        let refused = refused.of(&*self.phone);
        keys.iter()
            .flatten()
            .any(|k| refused.get(k).is_some_and(|until| *until > now))
    }

    fn remember(&self, path: &str) {
        let Some(key) = refusal_key(path) else { return };
        let (now, k) = (self.phone.now(), kind(path));
        let until = now + REFUSED_MS;
        let mut times = lock(&self.refused);
        let refused = times.of(&*self.phone);
        refused.insert(key.clone(), until);
        // a kind with no id in it, or two different ids of one kind refused: the kind itself. Not playlists, and never a
        // kind that is just an id ("/albums/*"): two removed albums must not close every album.
        let may = !k.starts_with("/playlists/") && !k.ends_with("/*");
        let another =
            |(p, until): (&String, &i64)| *p != key && !p.starts_with("kind:") && *until > now && kind(p) == k;
        if may && (k == bare(path) || refused.iter().any(another)) {
            refused.insert(format!("kind:{k}"), until);
        }
        refused.retain(|_, until| *until > now);
        let kept = times.setting();
        drop(times);
        self.phone.keep(vec![kept]);
    }

    // ---- when it may ask

    /// Waits so that browsing requests go out at least [`PACE_MS`] apart.
    fn pace(&self) {
        let now = self.phone.now();
        let gap = if now < self.slow_until.load(Relaxed) {
            PACE_SLOW_MS
        } else {
            PACE_MS
        };
        let wait = {
            let mut next = lock(&self.next_pace);
            let wait = (*next - now).max(0);
            *next = if wait > 0 {
                (*next + gap).min(now + 8000)
            } else {
                now + gap
            };
            wait
        };
        if wait > 0 {
            self.phone.sleep(wait.min(6000));
        }
    }

    /// How long browsing still waits (ms), every kind of it (a wait for one kind only shows on the pages that need it).
    pub fn browse_wait_ms(&self) -> i64 {
        (self.browse_until.load(Relaxed) - self.phone.now()).max(0)
    }

    /// Spotify said "too many requests" of any kind and that wait is not over: nothing nobody is waiting for is asked.
    pub fn backed_off(&self) -> bool {
        let now = self.phone.now();
        let waits = [&self.browse_until, &self.play_until, &self.slow_until];
        waits.iter().any(|w| now < w.load(Relaxed))
            || lock(&self.kind_until).of(&*self.phone).values().any(|w| now < *w)
    }

    fn cool_browsing(&self, until: i64) {
        let until = self.browse_until.fetch_max(until, Relaxed).max(until);
        self.phone.keep(vec![Kept::Long(COOLDOWN, until)]);
    }

    fn quota_out(&self, path: &str, until: i64) {
        let now = self.phone.now();
        let mut times = lock(&self.kind_until);
        let kinds = times.of(&*self.phone);
        kinds.retain(|_, until| *until > now);
        let mine = bucket(path);
        if kinds.keys().any(|k| *k != mine) {
            let longest = kinds.values().max().copied().unwrap_or(0);
            self.cool_browsing(until.max(longest));
        }
        let had = kinds.entry(mine).or_default();
        *had = until.max(*had);
        let kept = times.setting();
        drop(times);
        self.phone.keep(vec![kept]);
    }

    /// When `path` may be browsed again: the wait for all, or for its own kind.
    fn browse_until_for(&self, path: &str) -> i64 {
        let own = lock(&self.kind_until).of(&*self.phone).get(&bucket(path)).copied();
        self.browse_until.load(Relaxed).max(own.unwrap_or(0))
    }

    /// Browsing `path` would go out now: no wait that Spotify asked for, not refused lately, the day's budget not used up.
    pub fn free_for(&self, path: &str) -> bool {
        self.browse_until_for(path) <= self.phone.now()
            && !self.refused_now(path)
            && self.browse_today() < BROWSE_BUDGET
    }

    // ---- asking

    fn reason(&self) -> String {
        lock(&self.last_reason).clone()
    }

    /// Sends one request. An empty answer (204) is an empty object; an array comes back under "items".
    pub fn call(&self, method: &str, path: &str, body: Option<&str>) -> Answer {
        let play = is_play_command(method, path);
        let url = if path.starts_with("http") {
            path.to_owned()
        } else {
            format!("{API}{path}")
        };
        if !is_allowed_url(&url) {
            return Err(failed(403, "disallowed api host", "security", 0));
        }
        let browsing = is_browsing(method, path);
        if browsing && self.refused_now(path) {
            self.refused_skipped.fetch_add(1, Relaxed);
            return Err(failed(403, "refused before", "refused", 0));
        }
        if browsing && self.browse_today() >= BROWSE_BUDGET {
            self.budget_refused.fetch_add(1, Relaxed);
            return Err(failed(429, "daily browsing budget", "budget", 0));
        }
        for first in [true, false] {
            let until = if play {
                self.play_until.load(Relaxed)
            } else {
                self.browse_until_for(path)
            };
            let wait = until - self.phone.now();
            if wait > if play { PLAY_WAIT_MS } else { WAIT_INLINE_MS } {
                let why = Some(self.reason()).filter(|r| !r.is_empty());
                return Err(failed(429, why.unwrap_or("rate limited".into()), "rate", wait));
            }
            if wait > 0 {
                self.phone.sleep(wait);
            }
            let _slot = (!play).then(|| self.slots.take());
            if !play {
                self.pace();
            }
            if let Some(answer) = self.send(method, path, &url, body, play, first)? {
                return Ok(answer);
            }
        }
        Err(failed(401, "unauthorized", "", 0))
    }

    /// One try. None: ask again (a sign-in to be renewed, or a short wait that Spotify gave).
    fn send(
        &self,
        method: &str,
        path: &str,
        url: &str,
        body: Option<&str>,
        play: bool,
        first: bool,
    ) -> Result<Option<Value>, Failure> {
        let bearer = format!("Bearer {}", self.phone.token()?);
        let language = accept_language(&self.phone.language());
        let mut request = Request::api(method, url)
            .only(HOSTS)
            .header("Authorization", &bearer)
            .header("Accept", "application/json")
            .header("Accept-Language", &language);
        if let Some(body) = body.or(matches!(method, "PUT" | "POST").then_some("")) {
            request = request.header("Content-Type", "application/json");
            request.body = Some(body.into());
        }
        let r = self.http.send(&request).map_err(Failure::Net)?;
        let (browsing, what) = (is_browsing(method, path), format!("{method} {}", kind(path)));
        *lock(&self.by_kind).entry(what.clone()).or_default() += 1;
        self.count_today(browsing, &what);
        let text = r.text();
        let error = || json::object(&text).ok().and_then(|o| o.child("error").cloned());
        match r.code {
            401 if first => {
                self.phone.expire();
                Ok(None)
            }
            429 => {
                let secs = r.header("retry-after").and_then(|h| number::long(trim(h)));
                let secs = secs.map_or(5, |s| s.max(1));
                let reason = error().map(|e| e.text("reason")).unwrap_or_default();
                self.wait_asked(path, what, play, secs, &reason);
                let ms = secs.saturating_mul(1000);
                // (a short wait is waited out and asked again: a pause, not a failure)
                if first && ms <= if play { 2000 } else { WAIT_INLINE_MS } {
                    return Ok(None);
                }
                let reason = if reason.is_empty() { "rate" } else { &reason };
                Err(failed(429, self.reason(), reason, if play { 0 } else { ms }))
            }
            code @ 400.. => {
                if browsing && matches!(code, 403 | 404) {
                    self.remember(path);
                }
                let e = error().unwrap_or(Value::Null);
                let message = Some(e.text("message")).filter(|m| !m.is_empty());
                let message = message.unwrap_or_else(|| format!("HTTP {code}"));
                Err(failed(code.into(), message, e.text("reason"), 0))
            }
            _ => match trim(&text) {
                "" => Ok(Some(Object::new().into())),
                // (a command that Spotify took is taken, whatever it says: some of its answers are no JSON)
                text if method != "GET" && path.starts_with("/me/player") => {
                    let said = Some(text).filter(|t| t.starts_with('{'));
                    let said = said.and_then(|t| json::object(t).ok());
                    Ok(Some(said.unwrap_or_else(|| Object::new().into())))
                }
                text => match json::read(text) {
                    Ok(list @ Value::Array(_)) => Ok(Some(Object::new().put("items", list).into())),
                    Ok(o @ Value::Object(_)) => Ok(Some(o)),
                    _ => Err(Failure::NotJson),
                },
            },
        }
    }

    /// Spotify answered 429.
    fn wait_asked(&self, path: &str, what: String, play: bool, secs: i64, reason: &str) {
        let now = self.phone.now();
        let quota = reason.eq_ignore_ascii_case("QUOTA_EXCEEDED");
        self.count_429.fetch_add(1, Relaxed);
        self.last_wait_ms.store(secs.saturating_mul(1000), Relaxed);
        self.slow_until.fetch_max(now + SLOW_AFTER_429_MS, Relaxed);
        *lock(&self.last_reason) = match (quota, play) {
            (true, false) => format!("QUOTA_EXCEEDED {} ({secs}s)", bucket(path)),
            (true, true) => format!("QUOTA_EXCEEDED ({secs}s)"),
            _ => format!("429 ({secs}s)"),
        };
        if play {
            self.play_until.fetch_max(now + secs.min(10) * 1000, Relaxed);
        } else if quota {
            // (the day's quota of this kind only; a short 429 is the app's rate, kept for all)
            self.note_quota(what);
            self.quota_out(path, now + secs.min(86_400) * 1000);
        } else {
            self.cool_browsing(now + secs.min(300) * 1000);
        }
    }

    // ---- for the self test

    pub fn count_429(&self) -> i32 {
        self.count_429.load(Relaxed)
    }

    pub fn last_reason(&self) -> String {
        self.reason()
    }

    pub fn report(&self) -> String {
        let now = self.phone.now();
        let mut s = String::new();
        let mut line = |args: fmt::Arguments| {
            let _ = writeln!(s, "{args}");
        };
        line(format_args!(
            "today: {} requests, {} browsing (budget {BROWSE_BUDGET})",
            self.api_today(),
            self.browse_today()
        ));
        line(format_args!(
            "this run: 429 × {}, budget refusals {}, refused paths skipped {}",
            self.count_429(),
            self.budget_refused.load(Relaxed),
            self.refused_skipped.load(Relaxed)
        ));
        match self.last_wait_ms.load(Relaxed) {
            1.. => line(format_args!(
                "last wait: {} s ({})",
                self.last_wait_ms.load(Relaxed) / 1000,
                self.reason()
            )),
            _ => line(format_args!("last wait: none")),
        }
        let mut gone: Vec<String> = {
            let mut refused = lock(&self.refused);
            let still = refused.of(&*self.phone).iter().filter(|(_, until)| **until > now);
            still.map(|(k, _)| k.clone()).collect()
        };
        gone.sort();
        if !gone.is_empty() {
            line(format_args!("refused (not asked for 7 days): {}", gone.join(", ")));
        }
        let quota = self.quota_kinds_today();
        if !quota.is_empty() {
            line(format_args!("QUOTA_EXCEEDED today for: {}", quota.join(", ")));
        }
        let waits: Vec<String> = {
            let mut kinds = lock(&self.kind_until);
            let still = kinds.of(&*self.phone).iter().filter(|(_, until)| **until > now);
            still
                .map(|(k, until)| format!("{k} {} min", (until - now) / 60_000))
                .collect()
        };
        if !waits.is_empty() {
            line(format_args!("waiting kinds: {}", waits.join(", ")));
        }
        line(format_args!("today by kind:"));
        for (k, n) in self.kinds_today().into_iter().take(25) {
            line(format_args!("  {n}  {k}"));
        }
        line(format_args!("this run by kind:"));
        let mut run: Vec<_> = lock(&self.by_kind).clone().into_iter().collect();
        run.sort_by_key(|k| Reverse(k.1));
        for (k, n) in run.into_iter().take(20) {
            line(format_args!("  {n}  {k}"));
        }
        s.trim_end().to_owned()
    }
}
