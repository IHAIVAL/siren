//! LRCLIB, NetEase, QQ Music, Kugou, and a YouTube Music song's own Lyrics tab.

use super::{Answer, Ask, Heard, Http, LyricsCand, Provider, Reach, SongQuery, enc};
use crate::Lyrics;
use crate::hangul;
use crate::korean::merge_translation;
use crate::lrc::{parse, parse_yrc};
use crate::song::{clean_title, doubt, norm, unrelated, version_mismatch, whole_title};
use siren_text::json::{self, Value};
use siren_text::number::round;
use siren_text::web::mime_base64;
use siren_text::{has_hangul, is_blank, trim};
use std::sync::Arc;

fn object(http: &dyn Http, url: &str, headers: &[(&str, &str)]) -> Option<Value> {
    json::object(&http.get(url, headers, 5500)?).ok()
}

fn array(body: &str) -> Option<Vec<Value>> {
    match json::read(body) {
        Ok(Value::Array(a)) => Some(a),
        _ => None,
    }
}

fn names(a: Option<&[Value]>) -> String {
    let l: Vec<String> = a
        .unwrap_or_default()
        .iter()
        .filter(|o| o.is_object())
        .map(|o| o.text("name"))
        .collect();
    l.join(" ")
}

fn from(r: Lyrics, name: &str, src_ms: i64) -> Lyrics {
    Lyrics {
        source: name.to_string(),
        src_duration_ms: src_ms,
        ..r
    }
}

/// A text that is there and not JSON's null.
fn told(o: &Value, name: &str) -> String {
    match o.get(name) {
        None | Some(Value::Null) => String::new(),
        _ => o.text(name),
    }
}

/// [part] is not in [whole] nor the other way round.
fn apart(part: &str, whole: &str) -> bool {
    !part.is_empty() && !whole.contains(part) && !part.contains(whole)
}

// ---- LRCLIB

const LRCLIB: &str = "https://lrclib.net/api/";

/// lrclib.net: synced LRC (and dual-language LRC), lengths in seconds; within 4 s.
pub struct Lrclib(pub Arc<dyn Http>);

impl Lrclib {
    fn exact(&self, url: &str, dur: i64, timeout: u32) -> Option<Lyrics> {
        let o = json::object(&self.0.get(url, &[], timeout)?).ok()?;
        let d = o.double("duration", dur as f64) as i64;
        if dur > 0 && (d - dur).abs() > 4 {
            return None;
        }
        let r = parse(&o.text("syncedLyrics"), &o.text("plainLyrics"))?;
        Some(from(r, &self.name(), d * 1000))
    }

    fn search(&self, query: &str, q: &SongQuery) -> Option<Lyrics> {
        let a = array(&self.0.get(&format!("{LRCLIB}search?{query}"), &[], 5500)?)?;
        let dur = q.duration_ms / 1000;
        let clean = q.clean();
        let (title, artist) = (norm(&clean), norm(q.primary()));
        let mut best: Option<(i64, &Value)> = None;
        for o in a.iter().filter(|o| o.is_object()) {
            let (t, ar) = (o.text("trackName"), o.text("artistName"));
            if version_mismatch(&q.title, &t) {
                continue;
            }
            let cd = o.double("duration", 0.0) as i64;
            let d = (cd - dur).abs();
            if unrelated(q.primary(), &clean, &t, &ar, dur > 0 && cd > 0 && d <= 4) || dur > 0 && d > 4 {
                continue;
            }
            let synced = !told(o, "syncedLyrics").is_empty();
            if !synced && told(o, "plainLyrics").is_empty() {
                continue;
            }
            let score = d * 25
                + if synced { 0 } else { 200 }
                + if apart(&title, &norm(&clean_title(&t))) { 120 } else { 0 }
                + if whole_title(&clean, &t) { 0 } else { 60 }
                + if apart(&artist, &norm(&ar)) { 120 } else { 0 };
            if best.is_none_or(|(s, _)| score < s) {
                best = Some((score, o));
            }
        }
        let (_, b) = best?;
        let r = parse(&b.text("syncedLyrics"), &b.text("plainLyrics"))?;
        Some(from(r, &self.name(), b.double("duration", 0.0) as i64 * 1000))
    }

    fn found(&self, body: Option<String>) -> Vec<LyricsCand> {
        let a = body.as_deref().and_then(array).unwrap_or_default();
        let one = |o: &Value| {
            let (synced, plain) = (told(o, "syncedLyrics"), told(o, "plainLyrics"));
            (o.is_object() && !o.bool("instrumental", false) && !(synced.is_empty() && plain.is_empty())).then(|| {
                LyricsCand {
                    provider: self.id(),
                    id: o.text("id"),
                    title: o.text("trackName"),
                    artist: o.text("artistName"),
                    duration_ms: round(o.double("duration", 0.0) * 1000.0),
                    synced: Some(!synced.is_empty()),
                    extra: String::new(),
                    synced_text: Some(synced),
                    plain_text: Some(plain),
                }
            })
        };
        a.iter().filter_map(one).collect()
    }
}

impl Provider for Lrclib {
    fn id(&self) -> String {
        "lrclib".into()
    }

    fn name(&self) -> String {
        "LRCLIB".into()
    }

    fn lookup(&self, q: &SongQuery, _want_korean: bool) -> Option<Lyrics> {
        let dur = q.duration_ms / 1000;
        let (title, clean) = (trim(&q.title), q.clean());
        let artist = format!("artist_name={}", enc(q.primary()));
        let base = format!("{artist}&track_name={}", enc(title));
        let album = enc(&q.album);
        // the first synced answer; else the first plain one, once all were asked
        let mut plain = None;
        let asks: [&dyn Fn() -> Option<Lyrics>; 5] = [
            &|| {
                self.exact(
                    &format!("{LRCLIB}get-cached?{base}&album_name={album}&duration={dur}"),
                    dur,
                    5000,
                )
            },
            &|| self.search(&base, q),
            &|| {
                (clean != title)
                    .then(|| self.search(&format!("{artist}&track_name={}", enc(&clean)), q))
                    .flatten()
            },
            &|| {
                let words = format!("{} {clean}", q.primary());
                self.search(&format!("q={}", enc(trim(&words))), q)
            },
            &|| self.exact(&format!("{LRCLIB}get?{base}&duration={dur}"), dur, 7000),
        ];
        for r in asks.iter().filter_map(|ask| ask()) {
            if r.synced {
                return Some(r);
            }
            plain = plain.or(Some(r));
        }
        plain
    }

    fn answer(&self, q: &SongQuery, want_korean: bool) -> Answer {
        Heard::listen(&self.0, |http| Lrclib(http).lookup(q, want_korean))
    }

    /// By title and artist first when the keyword is the track's own, then as free text.
    fn candidates(&self, keyword: &str, q: Option<&SongQuery>) -> Option<Vec<LyricsCand>> {
        let ask = |query: String| self.found(self.0.get(&format!("{LRCLIB}search?{query}"), &[], 5500));
        if let Some(q) = q {
            let l = ask(format!(
                "track_name={}&artist_name={}",
                enc(&q.clean()),
                enc(q.primary())
            ));
            if !l.is_empty() {
                return Some(l);
            }
        }
        Some(ask(format!("q={}", enc(keyword))))
    }

    fn load(&self, c: &LyricsCand, _want_korean: bool) -> Option<Lyrics> {
        let text = |t: &Option<String>| t.clone().unwrap_or_default();
        let r = parse(&text(&c.synced_text), &text(&c.plain_text))?;
        Some(from(r, &self.name(), c.duration_ms))
    }
}

// ---- the ones that search first and fetch by id

/// A search hit.
struct Hit {
    id: String,
    title: String,
    artists: String,
    duration_ms: i64,
    extra: String,
}

impl Hit {
    fn cand(self, provider: String) -> LyricsCand {
        LyricsCand {
            provider,
            id: self.id,
            title: self.title,
            artist: self.artists,
            duration_ms: self.duration_ms,
            extra: self.extra,
            ..LyricsCand::default()
        }
    }

    /// How far its length is from the track's, 0 when either is unknown; and whether both are known.
    fn off(&self, q: &SongQuery) -> (i64, bool) {
        let known = q.duration_ms > 0 && self.duration_ms > 0;
        (
            if known {
                (self.duration_ms - q.duration_ms).abs()
            } else {
                0
            },
            known,
        )
    }
}

/// How far a hit's length may be from the track's.
const LENGTH_MS: i64 = 4500;

/// The hit that is this track: the closest length within [LENGTH_MS], earlier hits first, this very title and artist
/// before what only may be them ([doubt]).
fn pick(hits: Vec<Hit>, q: &SongQuery) -> Option<Hit> {
    let clean = q.clean();
    let mut best: Option<(i64, Hit)> = None;
    for (i, h) in hits.into_iter().enumerate() {
        let (off, known) = h.off(q);
        if version_mismatch(&q.title, &h.title)
            || unrelated(q.primary(), &clean, &h.title, &h.artists, known && off <= LENGTH_MS)
            || off > LENGTH_MS
        {
            continue;
        }
        let score = off + i as i64 * 150 + doubt(q.primary(), &clean, &h.title, &h.artists);
        if best.as_ref().is_none_or(|(s, _)| score < *s) {
            best = Some((score, h));
        }
    }
    best.map(|(_, h)| h)
}

/// "artist title", None when both are empty.
fn words(q: &SongQuery) -> Option<String> {
    let w = format!("{} {}", q.primary(), q.clean());
    Some(trim(&w).to_string()).filter(|w| !w.is_empty())
}

/// [t], a provider's own translation, on [r] when it is Korean and synced.
fn with_korean(r: Lyrics, t: &str) -> Lyrics {
    match has_hangul(t).then(|| parse(t, "")).flatten() {
        Some(t) if t.synced => merge_translation(r, &t),
        _ => r,
    }
}

fn b64(s: &str) -> String {
    mime_base64(s)
        .map(|b| String::from_utf8_lossy(&b).into_owned())
        .unwrap_or_default()
}

/// NetEase Cloud Music: word-synced YRC, else LRC; its Korean `tlyric` track; its romaji (`romalrc`) for Sing.
pub struct NetEase(pub Arc<dyn Http>);

impl NetEase {
    /// (the web search sometimes answers encrypted: then cloudsearch, as the old app)
    fn search(&self, words: &str) -> Option<Vec<Hit>> {
        ["search/get/web", "cloudsearch/pc"].iter().find_map(|way| {
            self.songs(&format!(
                "https://music.163.com/api/{way}?s={}&type=1&limit=10",
                enc(words)
            ))
        })
    }

    fn songs(&self, url: &str) -> Option<Vec<Hit>> {
        let o = object(&*self.0, url, &[])?;
        let one = |s: &Value| {
            let id = s.long("id", -1);
            (s.is_object() && id > 0).then(|| Hit {
                id: id.to_string(),
                title: s.text("name"),
                artists: names(s.array("artists").or(s.array("ar"))),
                duration_ms: s.long(if s.has("duration") { "duration" } else { "dt" }, 0),
                extra: String::new(),
            })
        };
        Some(o.child("result")?.array("songs")?.iter().filter_map(one).collect())
    }

    fn fetch(&self, id: &str, src_ms: i64, want_korean: bool) -> Option<Lyrics> {
        let url = format!("https://music.163.com/api/song/lyric?id={id}&lv=1&yv=1&tv=1&rv=1");
        let o = object(&*self.0, &url, &[])?;
        let track = |name: &str| o.child(name).map(|t| t.text("lyric")).unwrap_or_default();
        let r = parse_yrc(&track("yrc")).or_else(|| parse(&track("lrc"), ""))?;
        let mut r = from(r, &self.name(), src_ms);
        if want_korean {
            r = with_korean(r, &track("tlyric"));
        }
        match parse(&track("romalrc"), "") {
            Some(romaji) if romaji.synced => Some(hangul::fill(r, Some(&romaji))),
            _ => Some(r),
        }
    }
}

impl Provider for NetEase {
    fn id(&self) -> String {
        "netease".into()
    }

    fn name(&self) -> String {
        "NetEase".into()
    }

    fn lookup(&self, q: &SongQuery, want_korean: bool) -> Option<Lyrics> {
        let h = pick(self.search(&words(q)?)?, q)?;
        self.fetch(&h.id, h.duration_ms, want_korean)
    }

    fn answer(&self, q: &SongQuery, want_korean: bool) -> Answer {
        Heard::listen(&self.0, |http| NetEase(http).lookup(q, want_korean))
    }

    fn candidates(&self, keyword: &str, _q: Option<&SongQuery>) -> Option<Vec<LyricsCand>> {
        let l = self.search(keyword).unwrap_or_default();
        Some(l.into_iter().map(|h| h.cand(self.id())).collect())
    }

    fn load(&self, c: &LyricsCand, want_korean: bool) -> Option<Lyrics> {
        self.fetch(&c.id, c.duration_ms, want_korean)
    }
}

/// QQ Music: LRC and its Korean `trans` track (base64).
pub struct QqMusic(pub Arc<dyn Http>);

impl QqMusic {
    fn search(&self, words: &str) -> Option<Vec<Hit>> {
        let url =
            "https://c.y.qq.com/soso/fcgi-bin/client_search_cp?w=".to_string() + &enc(words) + "&p=1&n=8&format=json";
        let o = object(&*self.0, &url, &[])?;
        let one = |s: &Value| {
            let id = s.text("songmid");
            (s.is_object() && !id.is_empty()).then(|| Hit {
                id,
                title: s.text("songname"),
                artists: names(s.array("singer")),
                duration_ms: s.long("interval", 0).wrapping_mul(1000),
                extra: String::new(),
            })
        };
        let list = o.child("data")?.child("song")?.array("list")?;
        Some(list.iter().filter_map(one).collect())
    }

    fn fetch(&self, id: &str, src_ms: i64, want_korean: bool) -> Option<Lyrics> {
        let url = "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?songmid=".to_string()
            + &enc(id)
            + "&format=json&nobase64=0";
        let o = object(&*self.0, &url, &[("Referer", "https://y.qq.com/")])?;
        let r = from(parse(&b64(&o.text("lyric")), "")?, &self.name(), src_ms);
        Some(if want_korean {
            with_korean(r, &b64(&o.text("trans")))
        } else {
            r
        })
    }
}

impl Provider for QqMusic {
    fn id(&self) -> String {
        "qq".into()
    }

    fn name(&self) -> String {
        "QQ Music".into()
    }

    fn lookup(&self, q: &SongQuery, want_korean: bool) -> Option<Lyrics> {
        let h = pick(self.search(&words(q)?)?, q)?;
        self.fetch(&h.id, h.duration_ms, want_korean)
    }

    fn answer(&self, q: &SongQuery, want_korean: bool) -> Answer {
        Heard::listen(&self.0, |http| QqMusic(http).lookup(q, want_korean))
    }

    fn candidates(&self, keyword: &str, _q: Option<&SongQuery>) -> Option<Vec<LyricsCand>> {
        let l = self.search(keyword).unwrap_or_default();
        Some(l.into_iter().map(|h| h.cand(self.id())).collect())
    }

    fn load(&self, c: &LyricsCand, want_korean: bool) -> Option<Lyrics> {
        self.fetch(&c.id, c.duration_ms, want_korean)
    }
}

/// Kugou: LRC by search candidate (id + access key), strict length check.
pub struct Kugou(pub Arc<dyn Http>);

impl Kugou {
    fn search(&self, words: &str, duration_ms: i64) -> Option<Vec<Hit>> {
        let mut url = "https://krcs.kugou.com/search?ver=1&man=yes&client=mobi&keyword=".to_string() + &enc(words);
        if duration_ms > 0 {
            url += &format!("&duration={duration_ms}");
        }
        let o = object(&*self.0, &url, &[])?;
        let one = |c: &Value| {
            let h = Hit {
                id: c.text("id"),
                title: trim(&c.text("song")).to_string(),
                artists: trim(&c.text("singer")).to_string(),
                duration_ms: c.long("duration", 0),
                extra: c.text("accesskey"),
            };
            (c.is_object() && !h.id.is_empty() && !h.extra.is_empty()).then_some(h)
        };
        Some(o.array("candidates")?.iter().filter_map(one).collect())
    }

    fn fetch(&self, id: &str, key: &str, src_ms: i64) -> Option<Lyrics> {
        let url = "https://lyrics.kugou.com/download?ver=1&client=pc&id=".to_string()
            + &enc(id)
            + "&accesskey="
            + &enc(key)
            + "&fmt=lrc&charset=utf8";
        let o = object(&*self.0, &url, &[])?;
        Some(from(parse(&b64(&o.text("content")), "")?, &self.name(), src_ms))
    }
}

impl Provider for Kugou {
    fn id(&self) -> String {
        "kugou".into()
    }

    fn name(&self) -> String {
        "Kugou".into()
    }

    fn lookup(&self, q: &SongQuery, _want_korean: bool) -> Option<Lyrics> {
        let clean = q.clean();
        let words = if q.primary().is_empty() {
            clean.clone()
        } else {
            format!("{}-{clean}", q.primary())
        };
        let words = trim(&words);
        if words.is_empty() {
            return None;
        }
        // (Kugou's hits carry no reliable title: the closest length among related ones, this very song's first)
        let h = self
            .search(words, q.duration_ms)?
            .into_iter()
            .filter(|h| {
                let (off, known) = h.off(q);
                off <= LENGTH_MS && !unrelated(q.primary(), &clean, &h.title, &h.artists, known)
            })
            .min_by_key(|h| h.off(q).0 + doubt(q.primary(), &clean, &h.title, &h.artists))?;
        self.fetch(&h.id, &h.extra, h.duration_ms)
    }

    fn answer(&self, q: &SongQuery, want_korean: bool) -> Answer {
        Heard::listen(&self.0, |http| Kugou(http).lookup(q, want_korean))
    }

    /// (candidates without a title are left out of the list shown to the user)
    fn candidates(&self, keyword: &str, _q: Option<&SongQuery>) -> Option<Vec<LyricsCand>> {
        let l = self.search(keyword, 0).unwrap_or_default();
        Some(
            l.into_iter()
                .filter(|h| !h.title.is_empty())
                .map(|h| h.cand(self.id()))
                .collect(),
        )
    }

    fn load(&self, c: &LyricsCand, _want_korean: bool) -> Option<Lyrics> {
        self.fetch(&c.id, &c.extra, c.duration_ms)
    }
}

// ---- YouTube Music

/// A YouTube Music song's own Lyrics tab: only for songs played from YouTube Music (key "ytm:<video id>"), the very
/// recording, so its length is the track's. [0]: the tab as LRC when YouTube Music times it, else its plain text.
pub struct YtmTab(pub Ask);

impl Provider for YtmTab {
    fn id(&self) -> String {
        super::more::YTM.into()
    }

    fn name(&self) -> String {
        "YouTube Music".into()
    }

    /// (a song played from elsewhere has no tab, and of one that has none the app does not say why)
    fn answer(&self, q: &SongQuery, want_korean: bool) -> Answer {
        let lyrics = self.lookup(q, want_korean);
        let reach = Reach {
            answered: lyrics.is_some(),
            silent: false,
        };
        Answer { lyrics, reach }
    }

    fn lookup(&self, q: &SongQuery, _want_korean: bool) -> Option<Lyrics> {
        let id = q.key.strip_prefix("ytm:")?;
        let is_id = id.len() == 11 && id.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_' || b == b'-');
        if !is_id {
            return None;
        }
        let text = self.0(id).filter(|t| !is_blank(t))?;
        let r = if trim(&text).starts_with('[') {
            parse(&text, "")
        } else {
            parse("", &text)
        };
        let r = r.filter(|r| !r.lines.is_empty())?;
        Some(from(r, &self.name(), q.duration_ms.max(0)))
    }
}
