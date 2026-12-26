//! More synced-lyrics sources, ported from upstream Prism (MIT, Bundelldebug/prism-music-android 2787891,
//! LyricsSources.java "B1A1"; user 12-12 "프리즘도 재탐구 · 신기능도", items 1–4 picked). All are unofficial community
//! hosts, like Apple's TTML: optional, on by default, every failure ignored. Only https and only their own hosts
//! ([hosts]); what is sent is the title, artist, album and length (no account, no token). The servers match by the length
//! they are given: an answer without a length of its own is taken as the asked one.

use super::{Answer, Ask, Heard, Http, Later, Provider, Reach, SongQuery, enc, fits, hold, only_on};
use crate::Lyrics;
use crate::formats::{lyrics_plus, parse_any, unison};
use std::sync::mpsc::channel;
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

pub const LYRICSPLUS: &str = "lyricsplus";
pub const BETTER: &str = "betterlyrics";
pub const PORTATO: &str = "portato";
pub const UNISON: &str = "unison";
pub const YTM: &str = "ytm_lyrics";

/// The LyricsPlus mirrors.
pub const MIRRORS: [&str; 6] = [
    "lyricsplus.prjktla.my.id",
    "lyricsplus.atomix.one",
    "lyricsplus.binimum.org",
    "lyricsplus.prjktla.workers.dev",
    "lyricsplus-seven.vercel.app",
    "lyrics-plus-backend.vercel.app",
];
const BOIDU: &str = "lyrics-api.boidu.dev";
const UNISON_HOST: &str = "unison.boidu.dev";

const TIMEOUT_MS: u32 = 6000;

/// The only hosts these sources ask.
pub fn hosts() -> Vec<&'static str> {
    [&MIRRORS[..], &[BOIDU, UNISON_HOST]].concat()
}

/// The body, or None (not allowed, no answer, too large).
fn get(http: &dyn Http, url: &str) -> Option<String> {
    if !only_on(url, &hosts()) {
        return None;
    }
    let accept = [("Accept", "application/json, application/ttml+xml, */*")];
    http.get(url, &accept, TIMEOUT_MS).filter(|b| fits(b))
}

/// [l] with the length the server matched by when it gave none of its own.
fn with_length(l: Option<Lyrics>, source: String, asked_ms: i64) -> Option<Lyrics> {
    let l = l.filter(|l| !l.lines.is_empty())?;
    Some(Lyrics {
        source,
        src_duration_ms: if l.src_duration_ms > 0 {
            l.src_duration_ms
        } else {
            asked_ms.max(0)
        },
        ..l
    })
}

/// The query's parts that are known: "&name=value" each.
fn asked(name: &str, value: &str) -> String {
    if value.is_empty() {
        String::new()
    } else {
        format!("&{name}={}", enc(value))
    }
}

fn seconds(name: &str, ms: i64) -> String {
    if ms > 0 {
        format!("&{name}={}", ms / 1000)
    } else {
        String::new()
    }
}

/// The mirror that answered last, asked alone first (process-wide).
static LAST_GOOD: Mutex<Option<String>> = Mutex::new(None);

pub fn last_good() -> Option<String> {
    hold(&LAST_GOOD).clone()
}

pub fn set_last_good(host: Option<String>) {
    *hold(&LAST_GOOD) = host;
}

/// The mirrors in the order they are asked.
pub fn mirrors() -> Vec<&'static str> {
    let last = last_good();
    let mut l = MIRRORS.to_vec();
    l.sort_by_key(|m| last.as_deref() != Some(m));
    l
}

/// LyricsPlus, the YouLy+ backend on volunteer mirrors: the first good answer wins, and its mirror is asked alone next
/// time, the others only when it fails or takes longer than [LyricsPlus::ALONE_MS] (12-24: five of the six are gone, and
/// every lookup asked them all). It hands on others' lyrics, Apple's most often: which ones is in the name shown.
/// Syllables marked as background vocals are left out.
pub struct LyricsPlus {
    pub http: Arc<dyn Http>,
    pub isrc_of: Option<Ask>,
    pub wait_ms: u64,
}

impl LyricsPlus {
    pub const WAIT_MS: u64 = 5500;
    /// How long the last good mirror has before the others are asked too (my default).
    pub const ALONE_MS: u64 = 1200;
}

impl Provider for LyricsPlus {
    fn id(&self) -> String {
        LYRICSPLUS.into()
    }

    fn name(&self) -> String {
        "LyricsPlus".into()
    }

    fn lookup(&self, q: &SongQuery, _want_korean: bool) -> Option<Lyrics> {
        let title = q.clean();
        if title.is_empty() {
            return None;
        }
        let isrc = super::apple::at_hand(q, self.isrc_of.as_ref()).unwrap_or_default();
        let path = format!("/v2/lyrics/get?title={}&artist={}", enc(&title), enc(q.primary()))
            + &seconds("duration", q.duration_ms)
            + &asked("album", &q.album)
            + &asked("isrc", &isrc);
        let (tell, told) = channel();
        let ask = |host: &'static str| {
            let (http, tell, url) = (self.http.clone(), tell.clone(), format!("https://{host}{path}"));
            Later::start(move || {
                let r = get(&*http, &url).and_then(|b| lyrics_plus(&b));
                // (nobody waits any more: another mirror was first)
                let _ = tell.send((host, r));
            });
        };
        let end = Instant::now() + Duration::from_millis(self.wait_ms);
        let hosts = mirrors();
        let alone = usize::from(last_good().is_some());
        hosts[..alone].iter().for_each(|h| ask(h));
        // (what the mirror asked alone said in time)
        let first = (alone > 0).then(|| told.recv_timeout(Duration::from_millis(Self::ALONE_MS)).ok());
        let mut good = first.flatten().filter(|(_, r)| r.is_some());
        if good.is_none() {
            hosts[alone..].iter().for_each(|h| ask(h));
            drop(tell);
        }
        while good.is_none() {
            let left = end.checked_duration_since(Instant::now())?;
            good = Some(told.recv_timeout(left).ok()?).filter(|(_, r)| r.is_some());
        }
        let (host, r) = good?;
        set_last_good(Some(host.to_string()));
        let whose = r.as_ref().map_or("", |r| &r.source);
        let name = if whose.is_empty() {
            self.name()
        } else {
            format!("{} ({whose})", self.name())
        };
        with_length(r, name, q.duration_ms)
    }

    /// (most mirrors are gone for good: one that answers is the source answering)
    fn answer(&self, q: &SongQuery, want_korean: bool) -> Answer {
        let a = Heard::listen(&self.http, |http| {
            let isrc_of = self.isrc_of.clone();
            LyricsPlus { http, isrc_of, ..*self }.lookup(q, want_korean)
        });
        let reach = Reach {
            silent: !a.reach.answered,
            ..a.reach
        };
        Answer { reach, ..a }
    }
}

/// BetterLyrics: Apple Music's TTML ([portato] false) or QQ Music's karaoke timing ([portato] true, "BL Portato").
pub struct BetterLyrics {
    pub http: Arc<dyn Http>,
    pub portato: bool,
}

impl Provider for BetterLyrics {
    fn id(&self) -> String {
        if self.portato { PORTATO } else { BETTER }.into()
    }

    fn name(&self) -> String {
        if self.portato {
            "BetterLyrics Portato"
        } else {
            "BetterLyrics"
        }
        .into()
    }

    fn lookup(&self, q: &SongQuery, want_korean: bool) -> Option<Lyrics> {
        let title = q.clean();
        if title.is_empty() {
            return None;
        }
        let way = if self.portato { "/qq/getLyrics" } else { "/getLyrics" };
        let url = format!("https://{BOIDU}{way}?s={}&a={}", enc(&title), enc(q.primary()))
            + &seconds("d", q.duration_ms)
            + &asked("al", &q.album);
        let r = get(&*self.http, &url).and_then(|b| parse_any(&b, want_korean));
        with_length(r, self.name(), q.duration_ms)
    }

    fn answer(&self, q: &SongQuery, want_korean: bool) -> Answer {
        Heard::listen(&self.http, |http| BetterLyrics { http, ..*self }.lookup(q, want_korean))
    }
}

/// Unison, community-submitted lyrics: `{success, data: {lyrics, format, syncType}}`, as TTML, LRC or plain text.
pub struct Unison(pub Arc<dyn Http>);

impl Provider for Unison {
    fn id(&self) -> String {
        UNISON.into()
    }

    fn name(&self) -> String {
        "Unison".into()
    }

    fn lookup(&self, q: &SongQuery, want_korean: bool) -> Option<Lyrics> {
        let title = q.clean();
        if title.is_empty() {
            return None;
        }
        let url = format!(
            "https://{UNISON_HOST}/lyrics?song={}&artist={}",
            enc(&title),
            enc(q.primary())
        ) + &asked("album", &q.album)
            + &seconds("duration", q.duration_ms);
        let r = get(&*self.0, &url).and_then(|b| unison(&b, want_korean));
        with_length(r, self.name(), q.duration_ms)
    }

    fn answer(&self, q: &SongQuery, want_korean: bool) -> Answer {
        Heard::listen(&self.0, |http| Unison(http).lookup(q, want_korean))
    }
}
