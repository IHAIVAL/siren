//! An artist's photo, logo, page colours and moving photo from Apple Music's public artist page. The iTunes search finds
//! the candidates; one whose songs share a title with the artist's songs on Spotify is taken (a same-named other artist
//! is turned away); its page's data gives the head. What is sent is the artist's name and Apple's id for it.
//! Blocking: for a worker thread.

use super::motion::with_key;
use super::{Got, MAX_HTML, get, norm, once, page_allowed, search, server_data, store};
use siren_net::Http;
use siren_text::json::Value;
use siren_text::regex::Regex;
use siren_text::web::{self, https_host};
use siren_text::{DOT, END, contains_ignoring_case, number, re, trim};
use std::collections::HashSet;
use std::sync::{Arc, LazyLock, Mutex, PoisonError};
use std::thread;
use std::time::Instant;

const MAX_PIC: usize = 4 << 20;
const MUSIC: &str = "music.apple.com";
const ITUNES: &str = "itunes.apple.com";

/// The widths asked of Apple's picture host.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Px {
    pub hero: i32,
    pub round: i32,
    pub logo: i32,
}

#[derive(Clone, Debug, PartialEq)]
pub struct Pic {
    pub url: String,
    pub w: i32,
    pub h: i32,
}

/// The head of an artist's page. Colours as 0xAARRGGBB, 0 when it gave none.
#[derive(Clone, Debug, PartialEq)]
pub struct Head {
    pub apple_id: String,
    pub page: String,
    /// Across the page when `wide`, else the square cut for a round photo.
    pub hero: Option<Pic>,
    /// None: most artists have none.
    pub logo: Option<Pic>,
    pub bg: i32,
    pub text1: i32,
    pub key: i32,
    pub motion: HeadMotion,
    pub wide: bool,
}

/// The moving photo: its playlist ("" none), its width over its height, and the head's video keys as they stand there.
#[derive(Clone, Debug, PartialEq)]
pub struct HeadMotion {
    pub url: String,
    pub aspect: f32,
    pub keys: Vec<String>,
}

/// How a look-up went: what was found, or at which step it stopped and why.
#[derive(Clone, Debug, PartialEq)]
pub struct Outcome {
    pub found: Option<Head>,
    pub stage: String,
    pub code: i32,
    pub host: String,
    pub note: String,
}

impl Outcome {
    fn at(stage: &str, code: u16, host: &str, note: &str) -> Outcome {
        Outcome {
            found: None,
            stage: stage.into(),
            code: code.into(),
            host: host.into(),
            note: note.into(),
        }
    }

    /// For the self test.
    pub fn line(&self) -> String {
        let Some(f) = &self.found else {
            let mut s = self.stage.clone();
            if self.code != 0 {
                s += &format!(" HTTP {}", self.code);
            }
            if !self.host.is_empty() {
                s += &format!(" {}", self.host);
            }
            if !self.note.is_empty() {
                s += &format!(": {}", self.note);
            }
            return s;
        };
        let keys = &f.motion.keys;
        let video = match keys.len() {
            0 => String::new(),
            n => format!(" (video: {})", keys[..n.min(6)].join(", ")),
        };
        format!(
            "found {} {}{}{}{video}",
            f.apple_id,
            if f.wide { "wide" } else { "circle" },
            if f.logo.is_some() { " with logo" } else { " no logo" },
            if f.motion.url.is_empty() {
                ", no motion"
            } else {
                ", motion"
            },
        )
    }
}

/// How long each step took ("songs 210 ms"). Steps side by side end in any order.
#[derive(Clone, Default)]
pub struct Times(Arc<Mutex<Vec<String>>>);

impl Times {
    fn time<T>(&self, step: &str, f: impl FnOnce() -> T) -> T {
        let from = Instant::now();
        let t = f();
        self.held().push(format!("{step} {} ms", from.elapsed().as_millis()));
        t
    }

    fn held(&self) -> std::sync::MutexGuard<'_, Vec<String>> {
        self.0.lock().unwrap_or_else(PoisonError::into_inner)
    }

    pub fn taken(&self) -> Vec<String> {
        self.held().clone()
    }
}

/// An address of Apple's pictures (is1-ssl … is5-ssl.mzstatic.com).
pub fn pic_allowed(url: &str) -> bool {
    https_host(url).is_some_and(|h| {
        let n = h.strip_prefix("is").and_then(|h| h.strip_suffix("-ssl.mzstatic.com"));
        n.is_some_and(|n| n.len() == 1 && ("1"..="5").contains(&n))
    })
}

/// A song's or a record's title as it is compared: without brackets, a featured artist, or an edition after " - ".
pub fn title(s: &str) -> String {
    static BRACKETS: LazyLock<Regex> = LazyLock::new(|| re(&format!(r"[(\[（【「]{DOT}*?[)\]）】」]")));
    static FEAT: LazyLock<Regex> =
        LazyLock::new(|| re(&format!(r"(?i)\s+(?:feat\.?|ft\.|featuring|with)\s{DOT}*{END}")));
    let s = BRACKETS.replace_all(s, " ");
    norm(&FEAT.replace_all(s.split(" - ").next().unwrap_or(&s), ""))
}

struct Candidate {
    id: String,
    name: String,
    page: String,
}

fn candidates(o: &Value) -> Vec<Candidate> {
    let of = |r: &Value| {
        let id = r.long("artistId", 0);
        (r.is_object() && id > 0).then(|| Candidate {
            id: id.to_string(),
            name: r.text("artistName"),
            page: r.text("artistLinkUrl"),
        })
    };
    o.array("results").unwrap_or_default().iter().filter_map(of).collect()
}

/// Whether one of the songs and records an iTunes look-up lists is one of [mine].
fn shares_a_title(o: &Value, mine: &HashSet<String>) -> bool {
    let songs = o.array("results").unwrap_or_default().iter();
    songs
        .filter(|r| r.is_object() && r.text("wrapperType") != "artist")
        .flat_map(|r| [r.text("trackName"), r.text("collectionName")])
        .any(|t| mine.contains(&title(&t)))
}

// ---- the page

/// The picture's address: the thing itself, or what stands in its `dictionary`.
fn dict(o: Option<&Value>) -> Option<&Value> {
    let o = o?;
    o.child("dictionary").or(o.has("url").then_some(o))
}

/// "1b1b1b" or "#1B1B1B" as 0xFF1B1B1B; 0 when it is no colour.
fn colour(v: Option<&Value>) -> i32 {
    let Some(Value::Text(t)) = v else {
        return 0;
    };
    let t = trim(t);
    let hex = t.strip_prefix('#').unwrap_or(t);
    if siren_text::len(hex) != 6 {
        return 0;
    }
    i64::from_str_radix(hex, 16).map_or(0, |n| (0xFF00_0000 | n) as i32)
}

/// How a picture is cut: whole on its own ground ("bb"), or a centred square ("cc").
#[derive(Clone, Copy, PartialEq)]
enum Cut {
    Whole,
    Square,
}

/// The picture at most [most] wide, its address filled in from the page's `{w}x{h}{c}.{f}`.
fn pic(d: Option<&Value>, most: i32, format: &str, cut: Cut) -> Option<Pic> {
    let d = d?;
    let template = d.text("url");
    let (sw, sh) = (d.int("width", 0), d.int("height", 0));
    let w = if (1..most).contains(&sw) { sw } else { most };
    let h = if cut == Cut::Whole && sw > 0 && sh > 0 {
        number::round(f64::from(w) * f64::from(sh) / f64::from(sw)) as i32
    } else {
        w
    };
    let url = template
        .replace("{w}", &w.to_string())
        .replace("{h}", &h.to_string())
        .replace("{c}", if cut == Cut::Whole { "bb" } else { "cc" })
        .replace("{f}", format);
    pic_allowed(&url).then_some(Pic { url, w, h })
}

/// The head's moving photo: every playlist under a key with "video" in its name, the square one first, then a wide one.
pub fn pick_motion(head: &Value) -> HeadMotion {
    static SIZE: LazyLock<Regex> = LazyLock::new(|| re(r"([0-9]+)x([0-9]+)"));
    let (mut seen, mut found) = (Vec::new(), Vec::new());
    for (k, v) in head.entries() {
        if !contains_ignoring_case(k, "video") {
            continue;
        }
        let Some(v) = Some(v).filter(|v| v.is_object()).map(|v| dict(Some(v)).unwrap_or(v)) else {
            seen.push(format!("{k}=null"));
            continue;
        };
        let own = v.text("video");
        if !own.is_empty() {
            seen.push(k.clone());
            found.push((k, own));
        }
        for (c, x) in v.entries().iter().filter(|(_, x)| x.is_object()) {
            let url = x.text("video");
            if !url.is_empty() {
                seen.push(format!("{k}.{c}"));
                found.push((c, url));
            }
        }
    }
    let rank = |k: &str| {
        if k.contains("1x1") || contains_ignoring_case(k, "square") {
            0
        } else if contains_ignoring_case(k, "wide") {
            1
        } else {
            2
        }
    };
    let playable = |url: &str| url.contains(".m3u8") && https_host(url).is_some_and(|h| h.ends_with(".apple.com"));
    let best = found
        .into_iter()
        .filter(|(_, url)| playable(url))
        .min_by_key(|(k, _)| rank(k));
    let Some((key, url)) = best else {
        return HeadMotion {
            url: String::new(),
            aspect: 1.0,
            keys: seen,
        };
    };
    let aspect = SIZE.captures(key).and_then(|m| {
        let (w, h): (f32, f32) = (m[1].parse().ok()?, m[2].parse().ok()?);
        Some(w / h.max(1.0)).filter(|a| (0.3..=4.0).contains(a))
    });
    HeadMotion {
        url,
        aspect: aspect.unwrap_or(1.0),
        keys: seen,
    }
}

/// The head in an artist page's HTML; None when the page has no data or no artist in it.
///
/// It comes in two shapes, and the page says which by what it has rather than by a name: an artist with a landscape
/// photo has `wideArtwork` (or `wideVideoArtwork`), and that photo goes across the page. Where both are null the only
/// photo is the square file made for a round one, and across the page it would show the mosaic band it is padded with:
/// the round shape is drawn then, from `circleArtwork` (else `artwork`) cut square.
pub fn on_page(html: &str, apple_id: &str, page: &str, px: Px) -> Option<Head> {
    let data = server_data(html)?;
    let head = with_key(&data, "artistLogo")?;
    let has = |k: &str| head.get(k).is_some_and(|v| *v != Value::Null);
    let wide = has("wideArtwork") || has("wideVideoArtwork");
    let art = dict(head.child("artwork")).or_else(|| dict(head.child("colorBackdropArtwork")));
    let round = dict(head.child("circleArtwork")).or(art);
    // (the colours come with the photo; a page with only a round one gives them on that)
    let paint = |k: &str| colour(art.or(round).and_then(|p| p.get(k)));
    let key = head.get("keyColor");
    Some(Head {
        apple_id: apple_id.into(),
        page: page.into(),
        hero: if wide {
            pic(art, px.hero, "jpg", Cut::Whole)
        } else {
            pic(round, px.round, "jpg", Cut::Square)
        },
        logo: pic(dict(head.child("artistLogo")), px.logo, "png", Cut::Whole),
        bg: paint("bgColor"),
        text1: paint("textColor1"),
        key: match colour(key) {
            0 => colour(key.and_then(|k| k.get("hex"))),
            c => c,
        },
        motion: pick_motion(head),
        wide,
    })
}

/// The artist's page read: one redirect within music.apple.com is followed.
pub fn read_page(net: &dyn Http, id: &str, link: &str, px: Px) -> Outcome {
    if !page_allowed(link) {
        let host = https_host(link).unwrap_or_default();
        return Outcome::at("page", 0, &host, "host not allowed");
    }
    let mut url = link.to_string();
    let mut got = super::page(net, &url);
    if let Some(Got {
        code: code @ 300..=399,
        location: Some(to),
        ..
    }) = &got
    {
        let next = web::resolve(&url, to).unwrap_or_default();
        let host = https_host(&next).unwrap_or_default();
        if host != MUSIC {
            return Outcome::at("page", *code, &host, "redirect not followed");
        }
        url = next;
        got = super::page(net, &url);
    }
    let Some(got) = got else {
        return Outcome::at("page", 0, MUSIC, "no answer");
    };
    if got.too_big {
        return Outcome::at("page", got.code, MUSIC, &format!("over {} MB", MAX_HTML >> 20));
    }
    let Some(html) = got.text() else {
        return Outcome::at("page", got.code, MUSIC, "");
    };
    match on_page(&html, id, &url, px) {
        None => Outcome::at("parse", 200, MUSIC, "no artist header in the page"),
        Some(h) if h.hero.is_none() => Outcome::at("parse", 200, MUSIC, "no photo"),
        found => Outcome {
            found,
            ..Outcome::at("page", 200, MUSIC, "")
        },
    }
}

/// The artist's moving photo from elsewhere (the catalogue): Apple's id and the store.
pub type WebMotion<'a> = &'a dyn Fn(&str, &str) -> Option<HeadMotion>;

/// The artist [name] on Apple. [country]: the Spotify account's store; when it has no such name, Japan's and the US's are
/// asked once each. [known]: titles of the artist's songs and records on Spotify; with none nothing is taken (a
/// same-named other artist cannot be told apart). [motion] is asked for every artist found; the page's own moving photo
/// stays when it gives none.
pub fn find(
    net: &Arc<dyn Http>,
    name: &str,
    country: &str,
    known: &[String],
    px: Px,
    times: &Times,
    motion: Option<WebMotion<'_>>,
) -> Outcome {
    let want = norm(name);
    if want.is_empty() {
        return Outcome::at("name", 0, "", "empty");
    }
    let mine: HashSet<String> = known.iter().map(|t| title(t)).filter(|t| !t.is_empty()).collect();
    if mine.is_empty() {
        return Outcome::at("titles", 0, "", "no Spotify titles yet");
    }
    let mut last: Option<Outcome> = None;
    let mut answered = false;
    for c in once([store(country), "jp".into(), "us".into()]) {
        let (found, code) = times.time(&format!("search {c}"), || {
            let term = web::encode(name);
            let url = format!("https://{ITUNES}/search?term={term}&entity=musicArtist&limit=5&country={c}");
            search(&**net, &url)
        });
        let Some(found) = found else {
            let note = if code.is_none() { "no answer" } else { "" };
            last = Some(Outcome::at("search", code.unwrap_or(0), ITUNES, note));
            continue;
        };
        answered = true;
        let same: Vec<Candidate> = candidates(&found)
            .into_iter()
            .filter(|a| norm(&a.name) == want)
            .collect();
        for a in &same {
            let (net2, times2, id, at) = (
                net.clone(),
                times.clone(),
                a.id.clone(),
                a.page.split('?').next().unwrap_or("").to_string(),
            );
            let read = move || times2.time("page", || read_page(&*net2, &id, &at, px));
            // (the only artist of that name: its page is read while its songs are looked up. With two or more, one after
            // the other, so that a same-named other artist's page is never read)
            let mut later = Some(read);
            let early = if same.len() == 1 {
                later.take().map(thread::spawn)
            } else {
                None
            };
            let (songs, code) = times.time("songs", || {
                let id = &a.id;
                let url = format!("https://{ITUNES}/lookup?id={id}&entity=song&limit=200&country={c}");
                search(&**net, &url)
            });
            let Some(songs) = songs else {
                last = Some(Outcome::at("lookup", code.unwrap_or(0), ITUNES, ""));
                continue;
            };
            if !shares_a_title(&songs, &mine) {
                continue;
            }
            let page = match (early, later) {
                (Some(e), _) => e.join().unwrap_or_else(|_| Outcome::at("page", 0, MUSIC, "no answer")),
                (_, Some(read)) => read(),
                _ => continue,
            };
            return with_motion(page, &c, times, motion);
        }
    }
    match last {
        None if answered => Outcome::at("match", 0, "", "no artist with these songs"),
        Some(o) if answered && o.stage == "search" => Outcome::at("match", 0, "", "no artist with these songs"),
        Some(o) => o,
        None => Outcome::at("match", 0, "", ""),
    }
}

fn with_motion(mut o: Outcome, country: &str, times: &Times, motion: Option<WebMotion<'_>>) -> Outcome {
    let (Some(f), Some(motion)) = (o.found.as_mut(), motion) else {
        return o;
    };
    if let Some(m) = times.time("web motion", || motion(&f.apple_id, country)) {
        f.motion.keys.extend(m.keys.iter().map(|k| format!("web {k}")));
        if !m.url.is_empty() {
            (f.motion.url, f.motion.aspect) = (m.url, m.aspect);
        }
    }
    o
}

/// A picture's bytes, from Apple's picture hosts only.
pub fn picture(net: &dyn Http, url: &str) -> Option<Vec<u8>> {
    if !pic_allowed(url) {
        return None;
    }
    get(net, url, MAX_PIC, &[".mzstatic.com"])?.body
}
