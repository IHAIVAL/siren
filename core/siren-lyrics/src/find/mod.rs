//! Finding a song's lyrics: every provider asked at once and the best answer kept ([sync], [providers], [more], [apple]),
//! then the web's pages, Namuwiki, YouTube's captions and Genius for the Korean lines ([fill], [web], [namu], [youtube],
//! [genius]); what each of them said ([trail]) and what need not be asked again ([misses]).
//!
//! Requests go out through [`Http`]: the core's own client in the app ([`Web`]), a made-up web in the tests. Every call
//! here blocks its thread.

pub mod apple;
pub mod fill;
pub mod genius;
pub mod isrc;
pub mod loose;
pub mod misses;
pub mod more;
pub mod namu;
pub mod providers;
pub mod sync;
pub mod tempo;
pub mod titles;
pub mod trail;
pub mod web;
pub mod youtube;

use crate::Lyrics;
use crate::song::{clean_title, primary_artist};
use siren_text::web::Uri;
use siren_text::{len, trim};
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::sync::{Arc, Condvar, Mutex, MutexGuard};
use std::time::{Duration, Instant};

/// What a lookup knows of the track. [title] as the service names it.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct SongQuery {
    pub artist: String,
    pub title: String,
    pub album: String,
    pub duration_ms: i64,
    /// The song (its id).
    pub key: String,
    /// Its title in its own script, when it is known ([titles]).
    pub alt: Option<String>,
    /// The recording's ISRC, when the caller has it at hand.
    pub isrc: Option<String>,
}

impl SongQuery {
    pub fn primary(&self) -> &str {
        primary_artist(&self.artist)
    }

    /// The title without "(feat. …)", "- Live …".
    pub fn clean(&self) -> String {
        clean_title(trim(&self.title))
    }

    fn titled(&self, title: String) -> SongQuery {
        SongQuery {
            title,
            alt: None,
            ..self.clone()
        }
    }

    /// The title a search is made with: its own script's when known.
    fn searched(&self) -> String {
        self.alt.clone().unwrap_or_else(|| self.clean())
    }
}

/// An answer: [body] for the status 200 only.
#[derive(Clone, Debug, PartialEq)]
pub struct WebAnswer {
    pub code: i32,
    pub body: Option<String>,
}

impl WebAnswer {
    /// The server said the thing is not there, as opposed to failing to answer.
    pub fn not_there(&self) -> bool {
        self.code == 404 || self.code == 410
    }
}

/// Whether those asked for a song answered: "there are none" is one thing, no connection another.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Reach {
    /// One of them did: with lyrics, or with none.
    pub answered: bool,
    /// One of them did not (no connection, a time-out, a server's error, a bot check).
    pub silent: bool,
}

impl Reach {
    fn add(&mut self, r: Reach) {
        self.answered |= r.answered;
        self.silent |= r.silent;
    }
}

/// [http] for one lookup, telling after it whether the servers answered.
struct Heard {
    http: Arc<dyn Http>,
    reach: Mutex<Reach>,
}

impl Heard {
    fn over(http: &Arc<dyn Http>) -> Arc<Heard> {
        Arc::new(Heard {
            http: http.clone(),
            reach: Mutex::default(),
        })
    }

    fn reach(&self) -> Reach {
        *hold(&self.reach)
    }

    /// What [lookup] finds by way of [http], and whether the servers answered.
    fn listen(http: &Arc<dyn Http>, lookup: impl FnOnce(Arc<dyn Http>) -> Option<Lyrics>) -> Answer {
        let heard = Heard::over(http);
        Answer {
            lyrics: lookup(heard.clone()),
            reach: heard.reach(),
        }
    }
}

impl Http for Heard {
    fn answer(&self, url: &str, headers: &[(&str, &str)], timeout_ms: u32) -> Option<WebAnswer> {
        let a = self.http.answer(url, headers, timeout_ms);
        let silent = failed(a.as_ref());
        hold(&self.reach).add(Reach {
            answered: !silent,
            silent,
        });
        a
    }
}

/// No answer, or an error's: neither what was asked for nor "not there".
fn failed(a: Option<&WebAnswer>) -> bool {
    a.is_none_or(|a| a.code != 200 && !a.not_there())
}

/// Where the lyrics' requests go. Only https.
pub trait Http: Send + Sync {
    /// None: no answer (time out, no connection).
    fn answer(&self, url: &str, headers: &[(&str, &str)], timeout_ms: u32) -> Option<WebAnswer>;

    /// The body of the status 200.
    fn get(&self, url: &str, headers: &[(&str, &str)], timeout_ms: u32) -> Option<String> {
        self.answer(url, headers, timeout_ms)?.body
    }
}

/// The core's own client, with the app's own name as User-Agent (honest, as the old app) where the request gives none;
/// redirects followed within https.
pub struct Web {
    pub agent: String,
}

impl Http for Web {
    fn answer(&self, url: &str, headers: &[(&str, &str)], timeout_ms: u32) -> Option<WebAnswer> {
        let mut r = siren_net::Request::get(url, 4500, timeout_ms.into());
        if !headers.iter().any(|(k, _)| k.eq_ignore_ascii_case("User-Agent")) {
            r = r.header("User-Agent", &self.agent);
        }
        for (k, v) in headers {
            r = r.header(k, v);
        }
        let a = siren_net::send(&r).ok()?;
        Some(WebAnswer {
            code: a.code.into(),
            body: (a.code == 200).then(|| a.text()),
        })
    }
}

/// Asked of the app, which alone knows it: a song's ISRC by its key, a YouTube Music song's own lyrics, a video's answer
/// of the player API, a title in the song's own script. Such an ask may fail; that is None too.
pub type Ask = Arc<dyn Fn(&str) -> Option<String> + Send + Sync>;

/// The time, as the app's clock has it.
pub type Clock = Arc<dyn Fn() -> i64 + Send + Sync>;

/// One candidate of a provider's search.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct LyricsCand {
    pub provider: String,
    pub id: String,
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
    /// None when the search does not say.
    pub synced: Option<bool>,
    /// Kugou's access key.
    pub extra: String,
    /// LRCLIB's lyrics come with its search answer.
    pub synced_text: Option<String>,
    pub plain_text: Option<String>,
}

/// What a provider has of a song, and whether it was there to be asked.
pub struct Answer {
    pub lyrics: Option<Lyrics>,
    pub reach: Reach,
}

/// A provider of synced lyrics. [want_korean]: also its own Korean translation track when it has one.
pub trait Provider: Send + Sync {
    fn id(&self) -> String;
    fn name(&self) -> String;
    fn lookup(&self, q: &SongQuery, want_korean: bool) -> Option<Lyrics>;

    /// [Provider::lookup], and whether it answered.
    fn answer(&self, q: &SongQuery, want_korean: bool) -> Answer {
        let lyrics = self.lookup(q, want_korean);
        let silent = self.no_answer(q);
        let reach = Reach {
            answered: lyrics.is_some() || !silent,
            silent,
        };
        Answer { lyrics, reach }
    }

    /// What a search for [keyword] finds, as the provider orders it. None: it failed.
    fn candidates(&self, _keyword: &str, _q: Option<&SongQuery>) -> Option<Vec<LyricsCand>> {
        Some(Vec::new())
    }

    /// One candidate's lyrics.
    fn load(&self, _c: &LyricsCand, _want_korean: bool) -> Option<Lyrics> {
        None
    }

    /// [l], its answer for [q], is surely this recording's: as the first source's it is taken without looking at the
    /// others' ([sync]).
    fn sure(&self, _q: &SongQuery, _l: &Lyrics) -> bool {
        false
    }

    /// Its last lookup of [q] got no answer from somewhere it asked (no connection, an error), as opposed to "not there".
    fn no_answer(&self, _q: &SongQuery) -> bool {
        false
    }
}

/// [url] is https, on one of [hosts] exactly, without a user part, on the default port.
pub fn only_on(url: &str, hosts: &[&str]) -> bool {
    Uri::parse(url).is_some_and(|u| {
        u.scheme.is_some_and(|s| s.eq_ignore_ascii_case("https"))
            && u.user_info.is_none()
            && (u.port == -1 || u.port == 443)
            && u.host_lowercase().is_some_and(|h| hosts.contains(&&*h))
    })
}

/// Nothing longer is taken from a server or read.
pub const MAX_CHARS: usize = 512 * 1024;

fn fits(body: &str) -> bool {
    len(body) <= MAX_CHARS
}

fn enc(s: &str) -> String {
    siren_text::web::encode(s)
}

fn joined(a: &str, b: &str) -> String {
    if b.is_empty() {
        a.to_string()
    } else {
        format!("{a} · {b}")
    }
}

fn hold<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(|e| e.into_inner())
}

/// The last [most] things kept by name, the one used longest ago going first.
struct Recent<V> {
    most: usize,
    kept: Vec<(String, V)>,
}

impl<V> Recent<V> {
    const fn new(most: usize) -> Recent<V> {
        Recent { most, kept: Vec::new() }
    }

    fn get(&mut self, name: &str) -> Option<&mut V> {
        let i = self.kept.iter().position(|(k, _)| k == name)?;
        let e = self.kept.remove(i);
        self.kept.push(e);
        self.kept.last_mut().map(|(_, v)| v)
    }

    fn put(&mut self, name: &str, v: V) {
        self.kept.retain(|(k, _)| k != name);
        self.kept.push((name.to_string(), v));
        if self.kept.len() > self.most {
            self.kept.remove(0);
        }
    }

    fn values(&self) -> impl Iterator<Item = &V> {
        self.kept.iter().map(|(_, v)| v)
    }
}

/// Work on a thread of its own, its answer waited for by as many as want it. An answer that never came (the work
/// panicked) is None.
struct Later<T>(Arc<(Mutex<Option<Option<T>>>, Condvar)>);

impl<T> Clone for Later<T> {
    fn clone(&self) -> Later<T> {
        Later(self.0.clone())
    }
}

impl<T: Clone + Send + 'static> Later<T> {
    fn start(work: impl FnOnce() -> T + Send + 'static) -> Later<T> {
        let l = Later(Arc::new((Mutex::new(None), Condvar::new())));
        let done = l.clone();
        let run = move || {
            let v = catch_unwind(AssertUnwindSafe(work)).ok();
            *hold(&done.0.0) = Some(v);
            done.0.1.notify_all();
        };
        if std::thread::Builder::new().name("lyrics".into()).spawn(run).is_err() {
            // (no thread to be had: no answer)
            *hold(&l.0.0) = Some(None);
        }
        l
    }

    fn wait(&self) -> Option<T> {
        let mut v = hold(&self.0.0);
        while v.is_none() {
            v = self.0.1.wait(v).unwrap_or_else(|e| e.into_inner());
        }
        v.clone().flatten()
    }

    /// The outer None: not within [most].
    fn wait_for(&self, most: Duration) -> Option<Option<T>> {
        let end = Instant::now() + most;
        let mut v = hold(&self.0.0);
        while v.is_none() {
            let left = end.checked_duration_since(Instant::now())?;
            v = self.0.1.wait_timeout(v, left).unwrap_or_else(|e| e.into_inner()).0;
        }
        v.clone()
    }
}
