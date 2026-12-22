//! Apple's catalogue with the token its own web player (music.apple.com) carries in its script for everyone: the album
//! search, an album's moving covers and editor's notes, an artist's moving photo. Nothing is played (CLAUDE.md's exception).
//!
//! The token is only ever in memory: not written, not logged, not in any answer of this file's. It goes to [API_HOST]
//! and no other host. A 401 or 403 drops it and reads it again once; a read that failed waits [BACKOFF_MS].
//! Blocking: for a worker thread.

use super::artist::{HeadMotion, pick_motion};
use super::motion::{self, Motion, same_artist, search_terms};
use super::notes::{self, Notes};
use super::{API_HOST, Got, Look, MAX_HTML, UA, add_new, is_id, norm, page_language, send, store, video_allowed};
use siren_net::{Http, Request};
use siren_text::json::{self, Object, Value};
use siren_text::re;
use siren_text::regex::Regex;
use siren_text::web::{self, https_host};
use std::sync::{Arc, LazyLock, Mutex, MutexGuard, PoisonError};

pub const WEB_HOST: &str = "music.apple.com";
const ISSUER: &str = "AMPWebPlay";
const MAX_JS: usize = 12 << 20;
const MAX_JSON: usize = 2 << 20;
pub const BACKOFF_MS: i64 = 30 * 60 * 1000;
const ALBUM_MS: i64 = 10 * 60 * 1000;
/// Albums kept in memory.
const ALBUMS: usize = 16;
/// Scripts read at most when looking for the token.
const MAX_SCRIPTS: usize = 4;
/// Redirects followed within the web player's host for one page.
pub const MAX_HOPS: usize = 2;

pub fn api_allowed(url: &str) -> bool {
    https_host(url).as_deref() == Some(API_HOST)
}

fn web_allowed(url: &str) -> bool {
    https_host(url).as_deref() == Some(WEB_HOST)
}

/// The system's clock in ms, or a test's.
pub type Clock = Arc<dyn Fn() -> i64 + Send + Sync>;

struct Token {
    jwt: String,
    ends: i64,
}

#[derive(Default)]
struct State {
    token: Option<Token>,
    failed_at: i64,
    fault: Option<String>,
    /// The latest albums asked for: the album page's cover and its notes ask for the same one together.
    albums: Vec<(String, i64, Album)>,
}

/// An album as the catalogue gives it.
#[derive(Clone, Debug, PartialEq)]
pub struct Album {
    pub motions: Vec<Motion>,
    pub notes: Option<Notes>,
}

pub struct Catalog {
    now: Clock,
    state: Mutex<State>,
}

/// Why the catalogue gave nothing.
struct Fault {
    why: String,
    retry: bool,
}

impl Fault {
    fn new(why: impl Into<String>, retry: bool) -> Fault {
        Fault { why: why.into(), retry }
    }
}

impl<T> From<Fault> for Look<T> {
    fn from(f: Fault) -> Look<T> {
        Look::not(f.why, f.retry)
    }
}

/// A token's own words (its middle part), or None.
fn payload(jwt: &str) -> Option<Value> {
    let part = jwt.split('.').nth(1)?.replace('-', "+").replace('_', "/");
    json::object(&String::from_utf8_lossy(&web::mime_base64(&part)?)).ok()
}

/// The web player's token in a script's text, not past its end, and when it ends.
pub fn token_in(js: &str, now: i64) -> Option<(String, i64)> {
    static JWT: LazyLock<Regex> =
        LazyLock::new(|| re(r"eyJ[A-Za-z0-9_-]{8,}\.eyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{16,}"));
    JWT.find_iter(js).find_map(|m| {
        let p = payload(m.as_str()).filter(|p| p.text("iss") == ISSUER)?;
        let ends = p.long("exp", 0).wrapping_mul(1000);
        match ends {
            0 => Some((m.as_str().into(), now + 3_600_000)),
            e => (e > now).then(|| (m.as_str().into(), e)),
        }
    })
}

/// The scripts a page loads, the "index" ones first.
fn scripts(html: &str) -> Vec<String> {
    static SCRIPT: LazyLock<Regex> = LazyLock::new(|| re(r#"<script[^>]*\bsrc="(/assets/[^"]+\.js)""#));
    let mut out: Vec<String> = Vec::new();
    for m in SCRIPT.captures_iter(html) {
        add_new(&mut out, m[1].into());
    }
    out.sort_by_key(|s| !s.rsplit('/').next().unwrap_or(s).starts_with("index"));
    out
}

/// A page or script of the web player's: redirects are followed while they stay on its host.
fn web_text(net: &dyn Http, url: &str, most: usize) -> Result<String, String> {
    let ask = |url: &str| -> Option<Got> {
        let r = Request {
            read_ms: 20_000,
            ..Request::api("GET", url).header("User-Agent", UA).only(&[WEB_HOST])
        };
        web_allowed(url).then(|| send(net, r, most))?
    };
    let mut at = url.to_string();
    let mut got = ask(&at).ok_or("no answer")?;
    for _ in 0..MAX_HOPS {
        if !got.moved() {
            break;
        }
        let next = got.location.as_deref().and_then(|l| web::resolve(&at, l));
        at = next
            .filter(|n| web_allowed(n))
            .ok_or_else(|| format!("HTTP {} to another host", got.code))?;
        got = ask(&at).ok_or("no answer")?;
    }
    if got.too_big {
        return Err("too big".into());
    }
    got.text().ok_or_else(|| format!("HTTP {}", got.code))
}

/// The moving videos under an `editorialVideo` object, on Apple's video hosts only.
fn motions_of(video: &Value) -> Vec<Motion> {
    let of = |(key, v): &(String, Value)| {
        let url = v.text("video");
        (v.is_object() && url.contains(".m3u8") && video_allowed(&url)).then(|| Motion { key: key.clone(), url })
    };
    video.entries().iter().filter_map(of).collect()
}

/// The attributes of the first thing in an answer's `data`.
fn first_attributes(o: &Value) -> Option<&Value> {
    o.array("data")?.first()?.child("attributes")
}

impl Catalog {
    pub fn new(now: Clock) -> Catalog {
        Catalog {
            now,
            state: Mutex::default(),
        }
    }

    fn held(&self) -> MutexGuard<'_, State> {
        self.state.lock().unwrap_or_else(PoisonError::into_inner)
    }

    fn now(&self) -> i64 {
        (self.now)()
    }

    /// The token, the wait after a fault and the albums are forgotten.
    pub fn reset(&self) {
        *self.held() = State::default();
    }

    /// Why the last read of the token failed.
    pub fn last_fault(&self) -> Option<String> {
        self.held().fault.clone()
    }

    /// For the self test: whether a token is held, and for how much longer (never the token).
    pub fn state(&self) -> String {
        let now = self.now();
        let s = self.held();
        match &s.token {
            Some(t) => format!("token read, ends in {} min", ((t.ends - now) / 60_000).max(0)),
            None if s.failed_at != 0 => format!("no token ({})", s.fault.as_deref().unwrap_or("fault")),
            None => "no token asked yet".into(),
        }
    }

    fn read_token(&self, net: &dyn Http, cc: &str) -> Result<Token, String> {
        let html = web_text(net, &format!("https://{WEB_HOST}/{cc}/browse"), MAX_HTML)
            .map_err(|why| format!("browse page: {why}"))?;
        let all = scripts(&html);
        if all.is_empty() {
            return Err("no script on the browse page".into());
        }
        for src in all.iter().take(MAX_SCRIPTS) {
            if let Ok(js) = web_text(net, &format!("https://{WEB_HOST}{src}"), MAX_JS)
                && let Some((jwt, ends)) = token_in(&js, self.now())
            {
                return Ok(Token { jwt, ends });
            }
        }
        Err(format!("no token in {} scripts", all.len().min(MAX_SCRIPTS)))
    }

    /// The token, read when there is none or it is about to end; None while a failed read waits.
    fn token(&self, net: &dyn Http, cc: &str, fresh: bool) -> Option<String> {
        {
            let now = self.now();
            let mut s = self.held();
            if fresh {
                s.token = None;
            }
            if let Some(t) = s.token.as_ref().filter(|t| t.ends - now > 60_000) {
                return Some(t.jwt.clone());
            }
            if s.failed_at != 0 && now - s.failed_at < BACKOFF_MS {
                return None;
            }
        }
        let read = self.read_token(net, cc);
        let now = self.now();
        let mut s = self.held();
        match read {
            Ok(t) => {
                let jwt = t.jwt.clone();
                (s.token, s.failed_at, s.fault) = (Some(t), 0, None);
                Some(jwt)
            }
            Err(why) => {
                (s.failed_at, s.fault) = (now, Some(why));
                None
            }
        }
    }

    /// `path` (from /v1/…) of the catalogue. That no token could be had is a fault of the way there and worth asking
    /// again, never "no such album".
    fn ask(&self, net: &dyn Http, path: &str, cc: &str) -> Result<Value, Fault> {
        let url = format!("https://{API_HOST}{path}");
        if !api_allowed(&url) {
            return Err(Fault::new("host", false));
        }
        let no_token = |or: &str| Fault::new(format!("token: {}", self.last_fault().unwrap_or(or.into())), true);
        let mut jwt = self.token(net, cc, false).ok_or_else(|| no_token("waiting"))?;
        let mut again = true;
        loop {
            let (bearer, origin) = (format!("Bearer {jwt}"), format!("https://{WEB_HOST}"));
            let referer = format!("{origin}/");
            let r = Request {
                read_ms: 20_000,
                ..Request::api("GET", &url)
                    .header("Authorization", &bearer)
                    .header("Origin", &origin)
                    .header("Referer", &referer)
                    .header("User-Agent", UA)
                    .header("Accept", "application/json")
                    .only(&[API_HOST])
            };
            let got = send(net, r, MAX_JSON).ok_or_else(|| Fault::new("api: no answer", true))?;
            if again && (got.code == 401 || got.code == 403) {
                jwt = self.token(net, cc, true).ok_or_else(|| no_token("refused"))?;
                again = false;
                continue;
            }
            let Some(text) = got.text() else {
                let retry = got.code >= 500 || got.code == 429;
                return Err(Fault::new(format!("api HTTP {}", got.code), retry));
            };
            return json::object(&text).map_err(|_| Fault::new("api: not JSON", false));
        }
    }

    /// The album search: the same artist and the same whole name.
    pub fn search_album(&self, net: &dyn Http, artist: &str, album: &str, country: &str) -> Look<String> {
        let (cc, name) = (store(country), norm(album));
        if norm(artist).is_empty() || name.is_empty() {
            return Look::not("no artist or album name", false);
        }
        let mut seen = 0;
        for term in search_terms(artist, album) {
            let path = format!(
                "/v1/catalog/{cc}/search?term={}&types=albums&limit=25",
                web::encode(&term)
            );
            let answer = match self.ask(net, &path, &cc) {
                Ok(a) => a,
                Err(f) => return f.into(),
            };
            let albums = answer.child("results").and_then(|r| r.child("albums"));
            let Some(data) = albums.and_then(|a| a.array("data")) else {
                continue;
            };
            seen += data.len();
            let same = data.iter().find(|r| {
                r.child("attributes")
                    .is_some_and(|a| same_artist(&a.text("artistName"), artist) && norm(&a.text("name")) == name)
            });
            if let Some(id) = same.map(|r| r.text("id")).filter(|id| is_id(id)) {
                return Look::Found(id);
            }
        }
        Look::not(
            format!("web: no album with the same artist and name ({seen} results)"),
            false,
        )
    }

    /// Album [id] with its moving covers and its notes in the phone's language.
    pub fn album(&self, net: &dyn Http, id: &str, country: &str, language: &str) -> Look<Album> {
        if !is_id(id) {
            return Look::not("no album id", false);
        }
        let (cc, l) = (store(country), page_language(language));
        let key = format!("{cc}/{id}/{l}");
        let now = self.now();
        if let Some((_, _, a)) = self
            .held()
            .albums
            .iter()
            .find(|(k, at, _)| *k == key && now - at < ALBUM_MS)
        {
            return Look::Found(a.clone());
        }
        let path = format!("/v1/catalog/{cc}/albums/{id}?extend=editorialVideo&l={l}");
        let answer = match self.ask(net, &path, &cc) {
            Ok(a) => a,
            Err(f) => return f.into(),
        };
        let Some(at) = first_attributes(&answer) else {
            return Look::not("web: no album data", false);
        };
        let album = Album {
            motions: at.child("editorialVideo").map(motions_of).unwrap_or_default(),
            notes: at
                .child("editorialNotes")
                .and_then(|n| notes::read(n, "web editorialNotes")),
        };
        let now = self.now();
        let mut s = self.held();
        match s.albums.iter_mut().find(|(k, ..)| *k == key) {
            Some(old) => (old.1, old.2) = (now, album.clone()),
            None => s.albums.push((key, now, album.clone())),
        }
        if s.albums.len() > ALBUMS {
            s.albums.remove(0);
        }
        Look::Found(album)
    }

    /// Album [id]'s square moving cover.
    pub fn album_square(&self, net: &dyn Http, id: &str, country: &str, language: &str) -> Look<String> {
        let album = match self.album(net, id, country, language) {
            Look::Found(a) => a,
            Look::Not { why, retry } => return Look::Not { why, retry },
        };
        match motion::square(&album.motions) {
            Some(m) => Look::Found(m.url.clone()),
            None if album.motions.is_empty() => Look::not("web: no editorialVideo", false),
            None => Look::not("web: no square one", false),
        }
    }

    /// Artist [id]'s moving photo.
    pub fn artist_motion(&self, net: &dyn Http, id: &str, country: &str) -> Option<HeadMotion> {
        if !is_id(id) {
            return None;
        }
        let cc = store(country);
        let path = format!("/v1/catalog/{cc}/artists/{id}?extend=editorialVideo");
        let answer = self.ask(net, &path, &cc).ok()?;
        let Some(video) = first_attributes(&answer)?.child("editorialVideo") else {
            return Some(HeadMotion {
                url: String::new(),
                aspect: 1.0,
                keys: vec!["editorialVideo=none".into()],
            });
        };
        Some(pick_motion(&Object::new().put("editorialVideo", video.clone()).into()))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    // {"alg":"ES256","typ":"JWT","kid":"WEBPLAYKID"} and a signature that is none
    const HEAD: &str = "eyJhbGciOiJFUzI1NiIsInR5cCI6IkpXVCIsImtpZCI6IldFQlBMQVlLSUQifQ";
    const SIGNED: &str = "c2lnbmF0dXJlc2lnbmF0dXJlc2ln";
    // {"iss":"AMPWebPlay","iat":1,"exp":1900000000}
    const OURS: &str = "eyJpc3MiOiJBTVBXZWJQbGF5IiwiaWF0IjoxLCJleHAiOjE5MDAwMDAwMDB9";
    // {"iss":"SomeoneElse","iat":1,"exp":1900000000}
    const OTHER: &str = "eyJpc3MiOiJTb21lb25lRWxzZSIsImlhdCI6MSwiZXhwIjoxOTAwMDAwMDAwfQ";

    #[test]
    fn only_the_web_players_own_token_while_it_lasts() {
        let script = format!(r#"var a="{HEAD}.{OTHER}.{SIGNED}";const t="{HEAD}.{OURS}.{SIGNED}";"#);
        let ours = format!("{HEAD}.{OURS}.{SIGNED}");
        let ends = 1_900_000_000_000;
        assert_eq!(token_in(&script, ends - 1), Some((ours, ends)));
        assert_eq!(token_in(&script, ends), None);
    }

    #[test]
    fn the_token_goes_to_the_catalogue_only() {
        assert!(api_allowed("https://amp-api.music.apple.com/v1/x"));
        for no in [
            "http://amp-api.music.apple.com/",
            "https://amp-api.music.apple.com:444/",
            "https://a@amp-api.music.apple.com/",
            "https://music.apple.com/",
            "https://amp-api.music.apple.com.evil.com/",
        ] {
            assert!(!api_allowed(no), "{no}");
        }
    }
}
