//! Apple Music's word-synced lyrics by the song's ISRC (0.0.17 round, T2, T4, T5): `lrc.red/s/{ISRC}.ttml`, else the
//! BiniLyrics search by title and artist, length within 3 s and the title matching. Both are unofficial community hosts:
//! an optional source, every failure ignored. Only [HOSTS], only https; a search answer's `lyricsUrl` is followed only to
//! them. What is sent: the ISRC, or the title and artist (no account, no token).

use super::isrc::{self, From, Got, IsrcFind};
use super::misses::{DAY_MS, Misses};
use super::{Ask, Clock, Http, LyricsCand, Provider, Recent, SongQuery, WebAnswer, enc, fits, hold, only_on};
use crate::Lyrics;
use crate::korean::mixed_korean;
use crate::rank::{self, Hit, Query, apple_hits, file_fits, length_group};
use crate::song::among;
use crate::ttml::{self, Parsed};
use siren_text::json::{self, Value};
use siren_text::number::round;
use siren_text::web::Uri;
use siren_text::{same_ignoring_case, take, trim};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};

pub const ID: &str = "apple_ttml";
pub const NAME: &str = "Apple Music (lrc.red)";
const HOST_TTML: &str = "lrc.red";
const HOST_SEARCH: &str = "lyrics-api.binimum.org";
pub const HOSTS: [&str; 2] = [HOST_TTML, HOST_SEARCH];
const SEARCH: &str = "https://lyrics-api.binimum.org/";
const TIMEOUT_MS: u32 = 6000;
/// At most this many search hits' files are read per lookup.
const FETCH_HITS: usize = 2;
/// How long a search that found nothing is kept (L3): the ISRC may come later, the server may add the song.
const SEARCH_MISS_MS: i64 = DAY_MS;
const ACCEPT: [(&str, &str); 1] = [("Accept", "application/ttml+xml, application/json, */*")];

pub fn ttml_url(isrc: &str) -> String {
    format!("https://{HOST_TTML}/s/{isrc}.ttml")
}

/// A well-formed ISRC (upper case, no dashes), or None.
pub fn isrc(s: &str) -> Option<String> {
    let s = trim(&s.replace('-', "")).to_uppercase();
    let b = s.as_bytes();
    let well = b.len() == 12
        && b[..2].iter().all(u8::is_ascii_uppercase)
        && b[2..5].iter().all(|c| c.is_ascii_uppercase() || c.is_ascii_digit())
        && b[5..].iter().all(u8::is_ascii_digit);
    well.then_some(s)
}

/// The song's ISRC when the app has it: the query's own, or by the song's key.
pub(super) fn at_hand(q: &SongQuery, isrc_of: Option<&Ask>) -> Option<String> {
    let by_key = || {
        let ask = isrc_of.filter(|_| !q.key.is_empty())?;
        isrc(&ask(&q.key)?)
    };
    q.isrc.as_deref().and_then(isrc).or_else(by_key)
}

pub fn allowed(url: &str) -> bool {
    only_on(url, &HOSTS)
}

/// One search hit.
#[derive(Clone, Debug, PartialEq)]
pub struct AppleHit {
    pub url: String,
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
    pub word: bool,
}

/// The search answer's hits whose lyrics are on an allowed host. Lengths in seconds or ms (both seen in such APIs).
pub fn hits(o: &Value) -> Vec<AppleHit> {
    let one = |r: &Value| {
        let url = Some(r.text("lyricsUrl")).filter(|u| allowed(u))?;
        let d = r.double("duration", 0.0);
        Some(AppleHit {
            url,
            title: r.text("track_name"),
            artist: r.text("artist_name"),
            duration_ms: match d {
                d if d <= 0.0 => 0,
                d if d < 20_000.0 => round(d * 1000.0),
                d => round(d),
            },
            word: same_ignoring_case(&r.text("timing_type"), "word"),
        })
    };
    let l = o.array("results").unwrap_or_default();
    l.iter().filter(|r| r.is_object()).filter_map(one).collect()
}

fn hits_in(body: Option<&str>) -> Vec<AppleHit> {
    let o = body.and_then(|b| json::object(b).ok());
    o.map(|o| hits(&o)).unwrap_or_default()
}

/// What the last lookup of a song did, for the self test (T6, T9).
#[derive(Clone, Debug, Default)]
struct Diag {
    skipped: bool,
    isrc: bool,
    how: String,
    host: String,
    answer: String,
    lines: usize,
    word: bool,
    ms: i64,
    trans: Vec<String>,
    translit: Vec<String>,
    from: &'static str,
    why: String,
    dropped: Vec<String>,
    /// The file names this very recording: read by its ISRC, or a search's hit by the song's own artist.
    own: bool,
    /// Something asked did not answer.
    silent: bool,
}

fn or<'a>(s: &'a str, other: &'a str) -> &'a str {
    if s.is_empty() { other } else { s }
}

impl Diag {
    fn line(&self) -> String {
        if self.skipped {
            let from = if self.from.is_empty() {
                String::new()
            } else {
                format!(", isrc from {}", self.from)
            };
            return format!("skipped (nothing there lately){from}");
        }
        let mut s = format!(
            "isrc {}, by {}, host {}, answer {}, {} lines, word sync {}, {} ms",
            if self.isrc { "yes" } else { "no" },
            or(&self.how, "-"),
            or(&self.host, "-"),
            or(&self.answer, "none"),
            self.lines,
            self.word,
            self.ms
        );
        if !self.from.is_empty() {
            s += &format!(", isrc from {}", self.from);
            if !self.why.is_empty() {
                s += &format!(" ({})", self.why);
            }
        }
        if !self.dropped.is_empty() {
            s += &format!(", dropped {}", self.dropped.join("; "));
        }
        s + &format!(
            ", tr={} tl={}",
            or(&self.trans.join(","), "-"),
            or(&self.translit.join(","), "-")
        )
    }
}

static DIAGS: Mutex<Recent<Diag>> = Mutex::new(Recent::new(16));

/// What the last lookup of the song [key] did, or None.
pub fn diag(key: &str) -> Option<String> {
    hold(&DIAGS).get(key).map(|d| d.line())
}

/// The translation languages of the Apple file the song [key] got in this run (2.0.0 b68 M3, "앱뮤 번역은 왜 안 가져오지?":
/// only a Korean one is shown), or None when no Apple file was read for it.
pub fn trans_langs(key: &str) -> Option<Vec<String>> {
    let mut l = hold(&DIAGS);
    let d = l.get(key).filter(|d| !d.skipped && d.lines > 0)?;
    Some(d.trans.clone())
}

pub struct AppleTtml {
    pub http: Arc<dyn Http>,
    /// The song's ISRC by its key, when the app already knows it: nothing is asked of Spotify for it.
    pub isrc_of: Option<Ask>,
    pub misses: Option<Arc<Misses>>,
    /// The ISRC when none is at hand: kept per song, else Deezer's public search (2.0.0 b68 L1).
    pub isrcs: Option<Arc<IsrcFind>>,
    pub now: Clock,
    old_misses_dropped: AtomicBool,
}

/// [p] with its recording's length taken from [ms] when the file gives none.
fn long(mut p: Parsed, ms: i64) -> Parsed {
    if p.lyrics.src_duration_ms <= 0 {
        p.lyrics.src_duration_ms = ms;
    }
    p
}

impl AppleTtml {
    pub fn new(
        http: Arc<dyn Http>,
        isrc_of: Option<Ask>,
        misses: Option<Arc<Misses>>,
        isrcs: Option<Arc<IsrcFind>>,
        now: Clock,
    ) -> AppleTtml {
        AppleTtml {
            http,
            isrc_of,
            misses,
            isrcs,
            now,
            old_misses_dropped: AtomicBool::new(false),
        }
    }

    /// The server's answer, or None when there was none (time out, no connection) or the url is not allowed.
    fn answer(&self, url: &str) -> Option<WebAnswer> {
        if !allowed(url) {
            return None;
        }
        let a = self.http.answer(url, &ACCEPT, TIMEOUT_MS)?;
        let body = a.body.filter(|b| fits(b));
        Some(WebAnswer { body, ..a })
    }

    fn search(&self, url: &str) -> Vec<AppleHit> {
        hits_in(self.http.get(url, &ACCEPT, TIMEOUT_MS).as_deref())
    }

    /// The misses the lookup of [q] may read and write: none for a song without a key.
    fn misses(&self, q: &SongQuery) -> Option<&Misses> {
        self.misses.as_deref().filter(|_| !q.key.is_empty())
    }

    /// The ISRC's own file. [d] is told what happened; false in the answer: it was not asked.
    fn by_isrc(&self, q: &SongQuery, isrc: &str, want_korean: bool, d: &mut Diag) -> (Option<Parsed>, bool) {
        let what = format!("{ID}:isrc:{isrc}");
        if self.misses(q).is_some_and(|m| m.is_miss(&q.key, &what)) {
            d.how = "isrc (not there, kept)".into();
            return (None, false);
        }
        let a = self.answer(&ttml_url(isrc));
        d.how = "isrc".into();
        d.host = HOST_TTML.into();
        d.answer = code(a.as_ref());
        d.silent |= failed(a.as_ref());
        let body = a.as_ref().and_then(|a| a.body.as_deref());
        // (the ISRC names this recording: its length when the file gives none)
        let got = body
            .and_then(|b| ttml::parse(b, want_korean))
            .map(|p| long(p, q.duration_ms));
        d.own = got.is_some();
        if got.is_none()
            && a.is_some_and(|a| a.not_there())
            && let Some(m) = self.misses(q)
        {
            m.miss(&q.key, &what);
        }
        (got, true)
    }

    /// A search by title and artist, and the files of its best hits.
    fn by_search(&self, q: &SongQuery, want_korean: bool, d: &mut Diag) -> (Option<Parsed>, bool) {
        let what = format!("{ID}:search");
        let how = if d.how.is_empty() {
            "search".to_string()
        } else {
            format!("{}+search", d.how)
        };
        if self
            .misses(q)
            .is_some_and(|m| m.is_miss_within(&q.key, &what, SEARCH_MISS_MS))
        {
            d.how = format!("{how} (nothing lately, kept)");
            return (None, false);
        }
        // (L2: the search answer's length only makes a candidate (しわあわせ: 278 s there, 273 s the track, 4:33.5 the file);
        // the fetched file's own length decides; at most [FETCH_HITS] files are read)
        let sa = self.answer(&by_track(q));
        let all = hits_in(sa.as_ref().and_then(|a| a.body.as_deref()));
        let (ranked, dropped) = ranked(&all, q);
        let first = ranked.first().and_then(|r| host(&all[r.index].url));
        d.how = how;
        d.dropped = dropped;
        d.host = first.unwrap_or_else(|| HOST_SEARCH.into());
        if d.answer != "200" {
            d.answer = code(sa.as_ref());
        }
        let mut failing = failed(sa.as_ref());
        let mut got = None;
        for r in ranked.iter().take(FETCH_HITS) {
            let h = &all[r.index];
            let a = self.answer(&h.url);
            failing |= failed(a.as_ref());
            if a.as_ref().is_some_and(|a| a.code == 200) {
                d.answer = "200".into();
            }
            let Some(p) = a.and_then(|a| ttml::parse(&a.body?, want_korean)) else {
                continue;
            };
            let ms = p.lyrics.src_duration_ms;
            if !file_fits(ms, h.duration_ms, r.romanized, q.duration_ms) {
                d.dropped
                    .push(format!("\"{}\" file length {}s", take(&h.title, 24), ms / 1000));
                continue;
            }
            d.own = among(q.primary(), &h.artist);
            got = Some(long(p, h.duration_ms));
            break;
        }
        d.silent |= failing;
        if got.is_none()
            && !failing
            && let Some(m) = self.misses(q)
        {
            m.miss(&q.key, &what);
        }
        (got, true)
    }
}

/// No answer, or an error's: neither the file nor "not there".
fn failed(a: Option<&WebAnswer>) -> bool {
    a.is_none_or(|a| a.code != 200 && !a.not_there())
}

fn code(a: Option<&WebAnswer>) -> String {
    a.map_or("none".into(), |a| a.code.to_string())
}

fn host(url: &str) -> Option<String> {
    Uri::parse(url)?.host_lowercase()
}

fn by_track(q: &SongQuery) -> String {
    let artist = q.primary();
    let by = if artist.is_empty() {
        String::new()
    } else {
        format!("&artist={}", enc(artist))
    };
    format!("{SEARCH}?track={}{by}", enc(&q.clean()))
}

/// The hits that may be this track, best first, and why the others were left out ([rank::apple_hits]).
fn ranked(l: &[AppleHit], q: &SongQuery) -> (Vec<rank::Ranked>, Vec<String>) {
    let hits: Vec<Hit> = l
        .iter()
        .map(|h| Hit {
            title: h.title.clone(),
            artist: h.artist.clone(),
            duration_ms: h.duration_ms,
            word: h.word,
        })
        .collect();
    let q = Query {
        artist: q.artist.clone(),
        title: q.title.clone(),
        alt: q.alt.clone(),
        duration_ms: q.duration_ms,
    };
    apple_hits(&hits, &q)
}

impl Provider for AppleTtml {
    fn id(&self) -> String {
        ID.into()
    }

    fn name(&self) -> String {
        NAME.into()
    }

    fn lookup(&self, q: &SongQuery, want_korean: bool) -> Option<Lyrics> {
        let start = (self.now)();
        // (L5: the misses 2.0.0 wrote (one per song, time-outs and search misses too, checked before the ISRC) go once; the
        // ones written now are per path)
        if !self.old_misses_dropped.swap(true, Ordering::Relaxed)
            && let Some(m) = &self.misses
        {
            m.drop_what(ID);
        }
        // (L1: none at hand → the one kept for the song, else Deezer's search: 花占い's search by title found only a cover)
        let isrc = match (at_hand(q, self.isrc_of.as_ref()), &self.isrcs) {
            (Some(i), _) => Got::of(i, From::Kept),
            (None, Some(f)) => f.find(q),
            (None, None) => Got::none(""),
        };
        let mut d = Diag {
            isrc: isrc.isrc.is_some(),
            from: isrc.from.word(),
            silent: isrc.why == isrc::NO_ANSWER,
            why: isrc.why,
            ..Diag::default()
        };
        // (L3: "nothing there" is remembered only when the server said so (a time-out or no connection is asked again), per
        // path: the ISRC's file 7 days, a search that found nothing 1 day; an ISRC learned later is asked at once)
        let (mut got, mut asked) = match &isrc.isrc {
            Some(i) => self.by_isrc(q, i, want_korean, &mut d),
            None => (None, false),
        };
        if got.is_none() {
            let (g, a) = self.by_search(q, want_korean, &mut d);
            (got, asked) = (g, asked | a);
        }
        d.skipped = !asked;
        if let Some(p) = &got {
            d.lines = p.lyrics.lines.len();
            d.word = p.lyrics.word_synced();
            d.trans = p.trans_langs.clone();
            d.translit = p.translit_langs.clone();
        }
        d.ms = (self.now)() - start;
        if !q.key.is_empty() {
            hold(&DIAGS).put(&q.key, d);
        }
        got.map(|p| Lyrics {
            source: NAME.into(),
            ..p.lyrics
        })
    }

    /// By title and artist first when the keyword is the track's own.
    fn candidates(&self, keyword: &str, q: Option<&SongQuery>) -> Option<Vec<LyricsCand>> {
        let mut l = q.map(|q| self.search(&by_track(q))).unwrap_or_default();
        if l.is_empty() {
            l = self.search(&format!("{SEARCH}?q={}", enc(keyword)));
        }
        let cand = |h: AppleHit| LyricsCand {
            provider: ID.into(),
            id: h.url,
            title: h.title,
            artist: h.artist,
            duration_ms: h.duration_ms,
            synced: Some(true),
            extra: if h.word { "word" } else { "" }.into(),
            ..LyricsCand::default()
        };
        Some(l.into_iter().map(cand).collect())
    }

    fn load(&self, c: &LyricsCand, want_korean: bool) -> Option<Lyrics> {
        let p = long(ttml::parse(&self.answer(&c.id)?.body?, want_korean)?, c.duration_ms);
        Some(Lyrics {
            source: NAME.into(),
            ..p.lyrics
        })
    }

    /// Synced lyrics, by word or by line, read by the song's ISRC or found under its own artist (a cover has the song's
    /// title and length too), and as long as the song.
    fn sure(&self, q: &SongQuery, l: &Lyrics) -> bool {
        l.synced
            && !l.lines.is_empty()
            && !mixed_korean(l)
            && length_group(l.src_duration_ms, q.duration_ms) != 2
            && last(q, |d| d.own)
    }

    fn no_answer(&self, q: &SongQuery) -> bool {
        last(q, |d| d.silent)
    }
}

/// [is] the last lookup of [q] so; false for a song without a key, whose lookups are not remembered.
fn last(q: &SongQuery, is: impl Fn(&Diag) -> bool) -> bool {
    !q.key.is_empty() && hold(&DIAGS).get(&q.key).is_some_and(|d| is(d))
}

/// The song checked by hand on 12-07 (Vaundy 踊り子): the self-test's probe.
const PROBE_ISRC: &str = "JPR652100061";

/// The self-test's check of both hosts with [PROBE_ISRC]: answered or not, size, time.
pub fn probe(http: &dyn Http, now: &Clock) -> String {
    let one = |label: &str, url: &str, what: &dyn Fn(&str) -> String| {
        let start = now();
        let body = http.get(url, &ACCEPT, TIMEOUT_MS);
        let said = body.map_or("no answer".into(), |b| format!("200, {}", what(&b)));
        format!("{label} {said} ({} ms)", now() - start)
    };
    let file = |b: &str| match ttml::parse(b, true) {
        Some(p) => format!("{} lines, word sync {}", p.lyrics.lines.len(), p.lyrics.word_synced()),
        None => "not TTML".into(),
    };
    let found = |b: &str| match json::object(b) {
        Ok(o) => format!("{} results", hits(&o).len()),
        Err(_) => "not JSON".into(),
    };
    one(HOST_TTML, &ttml_url(PROBE_ISRC), &file)
        + "\n"
        + &one(HOST_SEARCH, &format!("{SEARCH}?isrc={PROBE_ISRC}"), &found)
}
