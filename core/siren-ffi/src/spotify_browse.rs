//! Spotify's catalogue and library (siren-sources, spotify). The sign-in, the settings and the hidden page of Spotify's web
//! player are the app's.

use crate::net::{NetFailure, SourceNet};
use crate::play::Setting;
use siren_sources::spotify::api::{self, Api, Failure, Kept, Phone};
use siren_sources::spotify::browse::{self, Browse, Host, Said};
use siren_sources::spotify::web::{self, CanvasAnswer};
use siren_text::json::{self, Value};
use std::sync::Arc;
use std::sync::atomic::Ordering::Relaxed;

// ---- the Web API

#[derive(Debug, uniffi::Error)]
pub enum SpotifyFailure {
    /// Spotify's answer, or this app's own refusal to ask.
    Api {
        code: i32,
        why: String,
        reason: String,
        wait_ms: i64,
    },
    /// Nobody answered.
    Net {
        why: NetFailure,
    },
    NotJson,
    /// Only what is kept was asked for, and nothing is.
    NotSaved {
        path: String,
    },
}

impl From<Failure> for SpotifyFailure {
    fn from(f: Failure) -> SpotifyFailure {
        match f {
            Failure::Api {
                code,
                message: why,
                reason,
                wait_ms,
            } => SpotifyFailure::Api {
                code,
                why,
                reason,
                wait_ms,
            },
            Failure::Net(e) => SpotifyFailure::Net { why: e.into() },
            Failure::NotJson => SpotifyFailure::NotJson,
            Failure::NotSaved(path) => SpotifyFailure::NotSaved { path },
        }
    }
}

impl From<SpotifyFailure> for Failure {
    fn from(f: SpotifyFailure) -> Failure {
        match f {
            SpotifyFailure::Api {
                code,
                why: message,
                reason,
                wait_ms,
            } => Failure::Api {
                code,
                message,
                reason,
                wait_ms,
            },
            SpotifyFailure::Net { why } => Failure::Net(why.into()),
            SpotifyFailure::NotJson => Failure::NotJson,
            SpotifyFailure::NotSaved { path } => Failure::NotSaved(path),
        }
    }
}

impl std::fmt::Display for SpotifyFailure {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            SpotifyFailure::Api { why, .. } => f.write_str(why),
            SpotifyFailure::Net { why } => why.fmt(f),
            SpotifyFailure::NotJson => f.write_str("the answer is no JSON"),
            SpotifyFailure::NotSaved { path } => write!(f, "not saved: {path}"),
        }
    }
}

impl From<uniffi::UnexpectedUniFFICallbackError> for SpotifyFailure {
    fn from(e: uniffi::UnexpectedUniFFICallbackError) -> SpotifyFailure {
        SpotifyFailure::Net {
            why: NetFailure::Failed { why: e.reason },
        }
    }
}

/// The account, the settings and the time.
#[uniffi::export(with_foreign)]
pub trait SpotifyPhone: Send + Sync {
    fn token(&self) -> Result<String, SpotifyFailure>;
    fn expire(&self);
    /// The app's language ("ko-KR").
    fn language(&self) -> String;
    fn text(&self, name: String) -> Option<String>;
    fn number(&self, name: String) -> i32;
    fn long(&self, name: String) -> i64;
    fn keep(&self, settings: Vec<Setting>);
    fn now(&self) -> i64;
    fn sleep(&self, ms: i64);
    fn today(&self) -> String;
}

struct Account(Arc<dyn SpotifyPhone>);

impl Phone for Account {
    fn token(&self) -> Result<String, Failure> {
        Ok(self.0.token()?)
    }
    fn expire(&self) {
        self.0.expire();
    }
    fn language(&self) -> String {
        self.0.language()
    }
    fn text(&self, name: &str) -> Option<String> {
        self.0.text(name.into())
    }
    fn int(&self, name: &str) -> i32 {
        self.0.number(name.into())
    }
    fn long(&self, name: &str) -> i64 {
        self.0.long(name.into())
    }
    fn keep(&self, settings: Vec<Kept>) {
        let one = |s| match s {
            Kept::Text(name, v) => Setting::Text { name: name.into(), v },
            Kept::Int(name, v) => Setting::Number { name: name.into(), v },
            Kept::Long(name, v) => Setting::Long { name: name.into(), v },
        };
        self.0.keep(settings.into_iter().map(one).collect());
    }
    fn now(&self) -> i64 {
        self.0.now()
    }
    fn sleep(&self, ms: i64) {
        self.0.sleep(ms);
    }
    fn today(&self) -> String {
        self.0.today()
    }
}

/// Requests of one kind.
#[derive(uniffi::Record)]
pub struct KindCount {
    pub kind: String,
    pub count: i32,
}

#[derive(uniffi::Object)]
pub struct SpotifyRequests(Arc<Api>);

#[uniffi::export]
impl SpotifyRequests {
    #[uniffi::constructor]
    pub fn new(net: Arc<SourceNet>, phone: Arc<dyn SpotifyPhone>) -> Arc<SpotifyRequests> {
        Arc::new(SpotifyRequests(Arc::new(Api::new(
            net.0.clone(),
            Arc::new(Account(phone)),
        ))))
    }

    /// Its answer, a JSON object.
    pub fn call(&self, method: String, path: String, body: Option<String>) -> Result<String, SpotifyFailure> {
        Ok(self.0.call(&method, &path, body.as_deref())?.written())
    }

    pub fn api_today(&self) -> i32 {
        self.0.api_today()
    }
    pub fn browse_today(&self) -> i32 {
        self.0.browse_today()
    }
    pub fn kinds_today(&self) -> Vec<KindCount> {
        let all = self.0.kinds_today().into_iter();
        all.map(|(kind, count)| KindCount { kind, count }).collect()
    }
    pub fn quota_kinds_today(&self) -> Vec<String> {
        self.0.quota_kinds_today()
    }
    pub fn browse_wait_ms(&self) -> i64 {
        self.0.browse_wait_ms()
    }
    pub fn backed_off(&self) -> bool {
        self.0.backed_off()
    }
    pub fn free_for(&self, path: String) -> bool {
        self.0.free_for(&path)
    }
    /// How often Spotify asked to wait (429), this run.
    pub fn times_asked_to_wait(&self) -> i32 {
        self.0.count_429()
    }
    pub fn last_reason(&self) -> String {
        self.0.last_reason()
    }
    /// The self test's lines.
    pub fn report(&self) -> String {
        self.0.report()
    }
}

#[uniffi::export]
pub fn spotify_is_allowed_url(url: String) -> bool {
    api::is_allowed_url(&url)
}

#[uniffi::export]
pub fn spotify_is_play_command(method: String, path: String) -> bool {
    api::is_play_command(&method, &path)
}

#[uniffi::export]
pub fn spotify_is_browsing(method: String, path: String) -> bool {
    api::is_browsing(&method, &path)
}

#[uniffi::export]
pub fn spotify_request_bucket(path: String) -> String {
    api::bucket(&path)
}

#[uniffi::export]
pub fn spotify_request_kind(path: String) -> String {
    api::kind(&path)
}

#[uniffi::export]
pub fn spotify_refusal_key(path: String) -> Option<String> {
    api::refusal_key(&path)
}

// ---- the web player's answers, in the Web API's shape

/// What is asked of the web player for a Web API path. Texts named `json`: a JSON object.
#[derive(uniffi::Record)]
pub struct WebPlan {
    pub queries: Vec<WebQuery>,
    /// Only a signed-in page can answer it.
    pub sign_in: bool,
}

#[derive(uniffi::Record)]
pub struct WebQuery {
    pub op: String,
    pub vars_json: String,
    /// The page to open where the web player asks this itself, to learn its hash.
    pub learn: String,
    pub defaults_json: Option<String>,
}

#[derive(Debug, uniffi::Error)]
pub enum WebUnread {
    /// The answers do not say what was asked for.
    Unread { why: String },
}

impl std::fmt::Display for WebUnread {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        let WebUnread::Unread { why } = self;
        f.write_str(why)
    }
}

#[uniffi::export]
pub fn spotify_web_plan(path: String) -> Option<WebPlan> {
    let plan = web::plan(&path)?;
    let query = |q: web::Query| WebQuery {
        op: q.op.into(),
        vars_json: q.vars.written(),
        learn: q.learn,
        defaults_json: q.defaults.map(|d| d.written()),
    };
    Some(WebPlan {
        queries: plan.queries.into_iter().map(query).collect(),
        sign_in: plan.sign_in,
    })
}

/// The answer for `path`, of those to its queries.
#[uniffi::export]
pub fn spotify_web_answer(path: String, answers: Vec<String>) -> Result<String, WebUnread> {
    let unread = |why: &str| WebUnread::Unread { why: why.into() };
    let plan = web::plan(&path).ok_or_else(|| unread("not the web player's"))?;
    let read = |a: &String| json::object(a).map_err(|_| unread("the answer is no JSON"));
    let answers = answers.iter().map(read).collect::<Result<Vec<Value>, _>>()?;
    let built = plan.build(&answers).map_err(|e| unread(&e.0))?;
    Ok(built.written())
}

/// A query of the web player's and the hash known for it.
#[derive(uniffi::Record)]
pub struct WebHash {
    pub op: String,
    pub hash: String,
}

#[uniffi::export]
pub fn spotify_web_hashes() -> Vec<WebHash> {
    let one = |(op, hash): (&str, &str)| WebHash {
        op: op.into(),
        hash: hash.into(),
    };
    web::DEFAULT_HASHES.into_iter().map(one).collect()
}

#[uniffi::export]
pub fn spotify_web_term(q: String) -> String {
    web::search_term(&q)
}

/// The radio playlist's id in the answer of the web player's "Go to song radio".
#[uniffi::export]
pub fn spotify_web_radio(text: String) -> Option<String> {
    web::radio_id(&text).map(Into::into)
}

/// The shape of an answer without its values, for the self test.
#[uniffi::export]
pub fn spotify_web_shape(json: String, depth: i32) -> String {
    json::object(&json)
        .map(|o| web::skeleton(&o, depth))
        .unwrap_or_default()
}

/// Every row of a built answer has an id and a name.
#[uniffi::export]
pub fn spotify_web_is_sane(json: String) -> bool {
    json::object(&json).is_ok_and(|o| web::is_sane(&o))
}

// ---- Canvas

#[uniffi::remote(Record)]
pub struct CanvasAnswer {
    pub url: Option<String>,
    pub kind: String,
    pub file_id: String,
    pub raw: String,
}

#[uniffi::export]
pub fn canvas_is_uri(uri: String) -> bool {
    web::is_canvas_uri(&uri)
}

#[uniffi::export]
pub fn canvas_answer(text: String) -> Option<CanvasAnswer> {
    web::canvas_answer(&text)
}

#[uniffi::export]
pub fn canvas_hash_pattern() -> String {
    web::CANVAS_HASH.into()
}

/// The query's hash in one of the web player's scripts.
#[uniffi::export]
pub fn canvas_hash(script: String) -> Option<String> {
    web::canvas_hash(&script).map(Into::into)
}

// ---- what is read and kept

#[uniffi::remote(Enum)]
pub enum BrowseMode {
    Live,
    Saved,
    Memory,
}

use browse::Mode as BrowseMode;

/// Spotify's web player in its hidden page ("web" none: nothing of it is asked), and the time.
#[uniffi::export(with_foreign)]
pub trait SpotifyHost: Send + Sync {
    fn handles(&self, path: String) -> bool;
    fn usable(&self) -> bool;
    fn ask(&self, path: String) -> Option<String>;
    fn ask_soon(&self, path: String, ms: i64) -> Option<String>;
    fn waits(&self, path: String) -> bool;
    fn ready(&self, path: String) -> bool;
    fn radio(&self, seed_uri: String) -> Option<String>;

    fn is_pinned(&self, path: String) -> bool;
    fn now(&self) -> i64;
    fn pause(&self, ms: i64);
    fn search_sent(&self);
    fn search_waited(&self, ms: i64);
}

struct Page(Arc<dyn SpotifyHost>);

fn object(json: Option<String>) -> Option<Value> {
    json::object(&json?).ok()
}

impl Host for Page {
    fn handles(&self, path: &str) -> bool {
        self.0.handles(path.into())
    }
    fn usable(&self) -> bool {
        self.0.usable()
    }
    fn ask(&self, path: &str) -> Option<Value> {
        object(self.0.ask(path.into()))
    }
    fn ask_soon(&self, path: &str, ms: i64) -> Option<Value> {
        object(self.0.ask_soon(path.into(), ms))
    }
    fn waits(&self, path: &str) -> bool {
        self.0.waits(path.into())
    }
    fn ready(&self, path: &str) -> bool {
        self.0.ready(path.into())
    }
    fn radio(&self, seed_uri: &str) -> Option<String> {
        self.0.radio(seed_uri.into())
    }
    fn is_pinned(&self, path: &str) -> bool {
        self.0.is_pinned(path.into())
    }
    fn now(&self) -> i64 {
        self.0.now()
    }
    fn pause(&self, ms: i64) {
        self.0.pause(ms);
    }
    fn search_sent(&self) {
        self.0.search_sent();
    }
    fn search_waited(&self, ms: i64) {
        self.0.search_waited(ms);
    }
}

/// An answer. `version`: a number of its own while it is kept in memory, 0 for one that is not.
#[derive(uniffi::Record)]
pub struct Answered {
    pub version: u64,
    /// None: it is the version that the caller has already.
    pub json: Option<String>,
    /// Spotify was asked and could not answer: the kept answer, past its time.
    pub old: bool,
}

/// `path`: what was asked, of the answer kept for its own address; none: the kept answer itself.
fn answered(path: Option<&str>, said: Said, have: u64) -> Answered {
    let version = said.version;
    let is_new = version == 0 || version != have;
    let json = is_new.then(|| match path {
        Some(p) => browse::as_asked(p, &said.json).to_string(),
        None => said.json.to_string(),
    });
    Answered {
        version,
        json,
        old: said.old,
    }
}

/// What a change answered, and the paths whose kept answers it changed.
#[derive(uniffi::Record)]
pub struct Changed {
    pub json: String,
    pub patched: Vec<String>,
}

/// How often the web player answered, this run.
#[derive(uniffi::Record)]
pub struct WebCounts {
    pub answers: i32,
    pub failed: i32,
    /// Empty lists of my own, not used.
    pub empty: i32,
    pub last_empty: Option<String>,
}

/// What a page reads of Spotify. `have`: the version that the caller has of that path's answer (0: none).
#[derive(uniffi::Object)]
pub struct SpotifyPages(Browse);

#[uniffi::export]
impl SpotifyPages {
    #[uniffi::constructor]
    pub fn new(api: Arc<SpotifyRequests>, host: Arc<dyn SpotifyHost>, dir: String) -> Arc<SpotifyPages> {
        Arc::new(SpotifyPages(Browse::new(
            api.0.clone(),
            Arc::new(Page(host)),
            dir.into(),
        )))
    }

    /// `sent`: a search sent with Enter.
    pub fn get(&self, path: String, sent: bool, mode: BrowseMode, have: u64) -> Result<Answered, SpotifyFailure> {
        let said = if sent {
            self.0.get_sent(&path, mode)
        } else {
            self.0.get(&path, mode)
        };
        Ok(answered(Some(&path), said?, have))
    }

    pub fn saved(&self, path: String, have: u64) -> Option<Answered> {
        Some(answered(None, self.0.saved(&path)?, have))
    }

    /// Those of `paths` whose kept answer has `words` in it. Nothing is sent.
    pub fn keep_words(&self, paths: Vec<String>, words: String) -> Vec<String> {
        paths.into_iter().filter(|p| self.0.keeps(p, &words)).collect()
    }

    /// What only the web player has. `wait` false: a fresh kept one or none, nothing sent.
    pub fn web(&self, path: String, wait: bool, mode: BrowseMode, have: u64) -> Option<Answered> {
        Some(answered(None, self.0.web(&path, wait, mode)?, have))
    }

    /// Never the developer API.
    pub fn web_only(&self, path: String, have: u64) -> Option<Answered> {
        Some(answered(Some(&path), self.0.web_only(&path)?, have))
    }

    pub fn is_web_now(&self, path: String) -> bool {
        self.0.is_web_now(&path)
    }

    pub fn radio(&self, seed_uri: String) -> Option<String> {
        self.0.radio(&seed_uri)
    }

    /// The folder of the pinned copies.
    pub fn set_pin_dir(&self, dir: Option<String>) {
        self.0.set_pin_dir(dir.map(Into::into));
    }

    pub fn pin(&self, path: String) -> bool {
        self.0.pin(&path)
    }

    pub fn unpin(&self, path: String) {
        self.0.unpin(&path);
    }

    /// `erase`: gone from disk too.
    pub fn forget(&self, prefixes: Vec<String>, erase: bool) {
        let prefixes: Vec<&str> = prefixes.iter().map(|p| &**p).collect();
        self.0.forget(&prefixes, erase);
    }

    pub fn change(&self, method: String, path: String, body: Option<String>) -> Result<Changed, SpotifyFailure> {
        let (answer, patched) = self.0.change(&method, &path, body.as_deref())?;
        Ok(Changed {
            json: answer.written(),
            patched,
        })
    }

    pub fn web_counts(&self) -> WebCounts {
        let c = &self.0.web;
        WebCounts {
            answers: c.answers.load(Relaxed),
            failed: c.failed.load(Relaxed),
            empty: c.empty.load(Relaxed),
            last_empty: crate::hold(&c.last_empty).clone(),
        }
    }
}

#[uniffi::export]
pub fn spotify_is_web_first(path: String) -> bool {
    browse::is_web_first(&path)
}

#[uniffi::export]
pub fn spotify_fresh_ms(path: String) -> i64 {
    browse::fresh_ms(&path)
}

#[uniffi::export]
pub fn spotify_keep_ms(path: String) -> i64 {
    browse::keep_ms(&path)
}

#[uniffi::export]
pub fn spotify_canonical(path: String) -> String {
    browse::canonical(&path)
}
