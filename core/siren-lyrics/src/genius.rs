//! Genius (ported from the old app, user 12-01): the lines of a song's page, and those of its Korean translation page
//! paired with them by section.

use crate::html::{Elements, decode, no_tags};
use crate::lrc::group;
use crate::page::PageLine;
use crate::song::norm;
use regex::Regex;
use siren_text::json::{self, Value};
use siren_text::{DOT, END, has_hangul, re, trim};
use std::sync::LazyLock;

const BASE: &str = "https://genius.com";

/// A song of a search.
#[derive(Clone, Debug, PartialEq)]
pub struct GeniusSong {
    pub id: i64,
    pub title: String,
    pub artists: String,
    pub url: String,
    pub translation: bool,
    pub instrumental: bool,
}

static TRANSLATION_ACCOUNT: LazyLock<Regex> = LazyLock::new(|| {
    re(&format!(
        r"(?i)^genius\b{DOT}*(translation|romaniz|번역|翻訳|traduc|übersetz)"
    ))
});

/// A page of Genius's own.
fn own(url: &str) -> bool {
    url.strip_prefix(BASE).is_some_and(|p| p.starts_with('/'))
}

/// Song hits of a `search/multi` (or `search/song`) answer, in order, without repeats.
pub fn search(body: &str) -> Vec<GeniusSong> {
    let mut out: Vec<GeniusSong> = Vec::new();
    let Ok(root) = json::object(body) else { return out };
    let sections = root
        .child("response")
        .and_then(|r| r.array("sections"))
        .unwrap_or_default();
    let hits = sections.iter().flat_map(|s| s.array("hits").unwrap_or_default());
    for s in hits
        .filter(|h| h.text("type") == "song")
        .filter_map(|h| h.child("result"))
    {
        let (id, url) = (s.long("id", 0), s.text("url"));
        if id <= 0 || !own(&url) || out.iter().any(|h| h.id == id) {
            continue;
        }
        let primary = s.child("primary_artist").map_or_else(String::new, |a| a.text("name"));
        let artists = Some(s.text("artist_names"))
            .filter(|a| !a.is_empty())
            .unwrap_or_else(|| primary.clone());
        let translation = TRANSLATION_ACCOUNT.is_match(&primary) || TRANSLATION_ACCOUNT.is_match(&artists);
        out.push(GeniusSong {
            id,
            title: s.text("title"),
            artists,
            url,
            translation,
            instrumental: s.bool("instrumental", false),
        });
    }
    out
}

/// The Korean translation's page from a `songs/<id>` answer (`translation_songs`, language `ko`).
pub fn korean_translation(body: &str) -> Option<String> {
    let root = json::object(body).ok()?;
    let songs = root.child("response")?.child("song")?.array("translation_songs")?;
    songs
        .iter()
        .filter(|s: &&Value| s.is_object() && s.text("language").to_lowercase() == "ko")
        .map(|s| match (s.text("url"), s.text("path")) {
            (url, path) if url.is_empty() && path.starts_with('/') => BASE.to_owned() + &path,
            (url, _) => url,
        })
        .find(|url| own(url))
}

static DIV_TAG: LazyLock<Regex> = LazyLock::new(|| re(r"(?i)<(/?)div\b[^>]*>"));
static BREAK: LazyLock<Regex> = LazyLock::new(|| re(r"(?i)<br\b[^>]*>"));
static SCRIPT: LazyLock<Elements> = LazyLock::new(|| Elements::new("script|style", "", true));
static SECTION: LazyLock<Regex> = LazyLock::new(|| re(&format!(r"^\[[^\]]{{1,60}}\]{END}")));
static JUNK: LazyLock<Regex> = LazyLock::new(|| {
    re(&format!(
        r"(?i)^(you might also like|\d*\s*embed|see {DOT}* live|get tickets as low as{DOT}*|\d+\s+contributors?{DOT}*)$"
    ))
});

/// A section's header ("[Verse 1]").
pub fn is_section(line: &str) -> bool {
    SECTION.is_match(trim(line))
}

/// The lyric lines of a song page, section headers kept as lines: the text of every `data-lyrics-container="true"`
/// element, without the page's header inside it (`data-exclude-from-selection`: contributors, "Translations", the song's
/// description), one line per `<br>`.
pub fn page_lines(html: &str) -> Vec<String> {
    let page = SCRIPT.replace(html, "");
    let mut out = Vec::new();
    let mut from = 0;
    while let Some(at) = page[from..].find("data-lyrics-container=\"true\"").map(|i| from + i) {
        let (Some(start), Some(open)) = (page[..at].rfind("<div"), page[at..].find('>')) else {
            break;
        };
        let Some(end) = matching_close(&page, start) else { break };
        // (a container that is no <div>: the page's next </div> may come before its text)
        let Some(inner) = page.get(at + open + 1..end) else {
            break;
        };
        let inner = remove_elements(inner, "data-exclude-from-selection=\"true\"");
        let text = decode(&no_tags(&BREAK.replace_all(&inner, "\n"), ""));
        out.extend(
            text.split('\n')
                .map(trim)
                .filter(|l| !l.is_empty() && !JUNK.is_match(l))
                .map(String::from),
        );
        from = end;
    }
    out
}

/// Where the `</div>` that closes the `<div` at [start] begins.
fn matching_close(s: &str, start: usize) -> Option<usize> {
    let mut depth = 0;
    let mut from = start;
    while let Some(m) = DIV_TAG.captures_at(s, from) {
        let whole = m.get(0)?;
        depth += if group(&m, 1).is_empty() { 1 } else { -1 };
        if depth == 0 {
            return Some(whole.start());
        }
        from = whole.end();
    }
    None
}

/// [s] without the `<div>` elements (and what is in them) that carry [attr].
fn remove_elements(s: &str, attr: &str) -> String {
    let mut cur = s.to_owned();
    while let Some(at) = cur.find(attr) {
        let element = cur[..at].rfind("<div").and_then(|start| {
            let end = matching_close(&cur, start)?;
            Some(start..end + cur[end..].find('>')? + 1)
        });
        cur.replace_range(element.unwrap_or(at..at + attr.len()), "");
    }
    cur
}

fn sections(lines: &[String]) -> Vec<Vec<&String>> {
    let mut out = vec![Vec::new()];
    for l in lines {
        if is_section(l) {
            out.push(Vec::new());
        } else if let Some(s) = out.last_mut() {
            s.push(l);
        }
    }
    out.retain(|s| !s.is_empty());
    out
}

/// (original, Korean) pairs from an original page and its translation page. Genius's translations follow the original
/// line by line: sections with the same number of lines are paired line by line; when the sections differ, the whole
/// pages are paired only when they have the same number of lines. Lines already in Korean (a Korean song's lines, or a
/// line the translation leaves as it is) are left out.
pub fn pair(orig: &[String], tr: &[String]) -> Vec<PageLine> {
    fn lines(a: &[&String], b: &[&String], out: &mut Vec<PageLine>) {
        if a.len() == b.len() {
            let translated = |(o, k): &(&&String, &&String)| !has_hangul(o) && has_hangul(k) && norm(o) != norm(k);
            out.extend(a.iter().zip(b).filter(translated).map(|(o, k)| PageLine {
                orig: (*o).clone(),
                ko: Some((*k).clone()),
                pron: None,
            }));
        }
    }
    let mut out = Vec::new();
    let (a, b) = (sections(orig), sections(tr));
    if a.len() == b.len() && a.len() > 1 {
        a.iter().zip(&b).for_each(|(a, b)| lines(a, b, &mut out));
    }
    if out.len() < 3 {
        out.clear();
        lines(&a.concat(), &b.concat(), &mut out);
    }
    out
}
