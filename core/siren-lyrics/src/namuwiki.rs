//! Namuwiki song articles (ported from the old app): the article named after the song, its lyrics foldout or "가사"
//! section, as (original, Korean, pronunciation) lines or plain lines for a Korean song.

use crate::hangul::romaji_to_hangul;
use crate::html::{Elements, decode, no_tags};
use crate::lrc::group;
use crate::page::{
    PageLine, from_sequential, has_cjk, has_letters, is_junk_line, is_meta_line, is_romaji_line, is_romaji_word,
};
use crate::song::{clean_title, is_latin_only, norm, scripts};
use regex::Regex;
use siren_text::web::{decode as url_decode, encode as url_encode};
use siren_text::{END, has_hangul, is_blank, len, re, same_ignoring_case, take, trim};
use std::sync::LazyLock;

/// What an article gave: translated lines, or plain lines (a Korean song).
#[derive(Clone, Debug, Default, PartialEq)]
pub struct NamuArticle {
    /// The longest of [NamuArticle::options].
    pub pairs: Vec<PageLine>,
    pub plain: Vec<String>,
    /// Each lyrics foldout's translated lines when the song's part has several (TV ver. / Full ver., 3.0.1 N5).
    pub options: Vec<Vec<PageLine>>,
}

impl NamuArticle {
    pub fn has_lyrics(&self) -> bool {
        self.pairs.len() >= 3 || self.plain.len() >= 4
    }
}

// ---------------------------------------------------------------- the article's name

/// "a (b)" → a, b.
fn in_and_before_brackets(s: &str) -> Option<(&str, &str)> {
    let (p, e) = (s.find('(')?, s.find(')')?);
    (p > 0 && e > p).then(|| (trim(&s[..p]), trim(&s[p + 1..e])))
}

fn push_new(out: &mut Vec<String>, s: String) {
    if !out.contains(&s) {
        out.push(s);
    }
}

/// The names the song's article may have, the likeliest first.
pub fn candidates(artist: &str, title: &str, clean: &str) -> Vec<String> {
    let base = if clean.is_empty() { title } else { clean };
    let mut out = Vec::new();
    if base.is_empty() {
        return out;
    }
    if !artist.is_empty() {
        let a = trim(artist);
        push_new(&mut out, format!("{base}({a})"));
        if let Some((before, inside)) = in_and_before_brackets(a) {
            for n in [before, inside].iter().filter(|n| !n.is_empty()) {
                push_new(&mut out, format!("{base}({n})"));
            }
        }
    }
    for n in [base.to_owned(), format!("{base}(노래)"), format!("{base}(곡)")] {
        push_new(&mut out, n);
    }
    if !title.is_empty() {
        push_new(&mut out, title.into());
    }
    out
}

/// "IVE (아이브)" → IVE (아이브), IVE, 아이브; a romaji name also in Hangul, both orders (user 12-02).
pub fn artist_aliases(artist: &str) -> Vec<String> {
    let a = trim(artist);
    if a.is_empty() {
        return Vec::new();
    }
    let mut out = vec![a.to_owned()];
    if let Some((before, inside)) = in_and_before_brackets(a) {
        push_new(&mut out, before.into());
        push_new(&mut out, inside.into());
    }
    if let Some(h) = artist_reading(a) {
        push_new(&mut out, h.clone());
        if let [family, given] = h.split(' ').collect::<Vec<_>>()[..] {
            push_new(&mut out, format!("{given} {family}"));
        }
    }
    out.retain(|n| !n.is_empty());
    out
}

/// A romaji name the way Korean pages write it ("Hoshimachi Suisei" → "호시마치 스이세이").
pub fn artist_reading(artist: &str) -> Option<String> {
    if !is_latin_only(artist) {
        return None;
    }
    romaji_to_hangul(artist).filter(|h| scripts(h) & !4 == 0 && len(&norm(h)) >= 2)
}

/// [doc]'s address.
pub fn article_url(doc: &str) -> String {
    format!("https://namu.wiki/w/{}", url_encode(trim(doc)).replace('+', "%20"))
}

/// The article name in a namu.wiki link.
pub fn doc_of(url: &str) -> Option<String> {
    let (_, doc) = url.split_once("namu.wiki/w/")?;
    let doc = doc.split(['?', '#']).next()?;
    url_decode(&doc.replace('+', "%2B")).filter(|d| !is_blank(d))
}

static LAST_BRACKETS: LazyLock<Regex> = LazyLock::new(|| re(&format!(r"\s*\([^)]*\)\s*{END}")));

/// [s] without its last "(…)".
pub(crate) fn unbracketed(s: &str) -> String {
    trim(&LAST_BRACKETS.replace(s, "")).into()
}

fn doc_base(doc: &str) -> String {
    unbracketed(trim(trim(doc).rsplit('/').next().unwrap_or_default()))
}

/// One name holds the other with at most 30 % more.
fn nearly(a: &str, b: &str) -> bool {
    let (x, y) = (len(a), len(b));
    (a.contains(b) || b.contains(a)) && x.min(y) * 10 >= x.max(y) * 7
}

/// The article name names the song: the same, or one holding the other with at most 30 % more.
pub fn doc_names(doc: &str, title: &str) -> bool {
    let (b, t) = (norm(&doc_base(doc)), norm(&clean_title(title)));
    !b.is_empty() && !t.is_empty() && (b == t || len(&b).min(len(&t)) >= 3 && nearly(&b, &t))
}

/// Named after the song, or a romaji title and an article named in another script (user 12-02, 0.9.53 "Gift").
pub fn doc_fits(doc: &str, title: &str) -> bool {
    if doc_names(doc, title) {
        return true;
    }
    let (base, t) = (doc_base(doc), clean_title(title).to_lowercase());
    if base.is_empty() || base.contains(|c: char| c.is_ascii_alphabetic()) || !is_latin_only(&t) {
        return false;
    }
    let mut words = t
        .split(|c: char| !c.is_ascii_lowercase())
        .filter(|w| !w.is_empty())
        .peekable();
    words.peek().is_some() && words.all(is_romaji_word)
}

/// Of search result links, the articles named after the song (and with [others] those named otherwise after them, 3.0.1
/// N4), at most three; the artist's own article left out.
pub fn pick_docs<'a>(links: impl IntoIterator<Item = &'a str>, artist: &str, title: &str, others: bool) -> Vec<String> {
    let mut docs: Vec<String> = Vec::new();
    let mut other: Vec<String> = Vec::new();
    if is_blank(title) {
        return docs;
    }
    let artist = norm(artist);
    for doc in links.into_iter().filter_map(doc_of) {
        let n = norm(&doc);
        if n.is_empty() || n == artist || doc.contains(':') || docs.contains(&doc) || other.contains(&doc) {
            continue;
        }
        if !doc_fits(&doc, title) {
            if others {
                other.push(doc);
            }
            continue;
        }
        if doc.split_once('/').is_some_and(|(top, _)| norm(top) == artist) && !doc_names(&doc, title) {
            continue;
        }
        docs.push(doc);
    }
    docs.sort_by_key(|d| !doc_names(d, title));
    docs.append(&mut other);
    docs.truncate(3);
    docs
}

// ---------------------------------------------------------------- is this the article?

/// A bot check, or a page with no Korean at all.
pub fn is_challenge(html: &str) -> bool {
    let head = take(html, 4000).to_lowercase();
    [
        "just a moment",
        "cf-browser-verification",
        "challenge-platform",
        "attention required",
    ]
    .iter()
    .any(|c| head.contains(c))
        || !has_hangul(html)
}

/// Does the page name [artist] (or one of its [artist_aliases])? Spaces and marks left out on both sides (3.0.1 N1:
/// Spotify's "音田 雅則" against a page's "音田雅則").
pub fn names_artist(html: &str, artist: &str) -> bool {
    let aliases: Vec<String> = artist_aliases(artist).into_iter().filter(|a| len(a) >= 2).collect();
    if aliases.is_empty() {
        return true;
    }
    let lower = html.to_lowercase();
    if aliases.iter().any(|a| lower.contains(&a.to_lowercase())) {
        return true;
    }
    let names: Vec<String> = aliases.iter().map(|a| norm(a)).filter(|n| len(n) >= 2).collect();
    if names.is_empty() {
        return false;
    }
    let page = norm(&no_tags(&SCRIPT_STYLE.replace_all(html, " "), " "));
    names.iter().any(|n| page.contains(n))
}

static TITLE: LazyLock<Regex> = LazyLock::new(|| re(r"(?is)<title[^>]*>(.*?)</title>"));
static SITE: LazyLock<Regex> = LazyLock::new(|| re(&format!(r"\s*-\s*나무위키\s*{END}")));

/// Is this page the article about this song by this artist? [check_artist] false: the artist is not looked for (the
/// lyrics are judged by their text instead).
pub fn is_song_article(html: &str, artist: &str, title: &str, clean: &str, check_artist: bool) -> bool {
    let head = TITLE
        .captures(html)
        .map_or_else(String::new, |m| decode(&no_tags(group(&m, 1), "")));
    let head = SITE.replace(trim(&head), "").into_owned();
    let head = trim(&head);
    let (base, inside) = match head.rfind('(') {
        Some(p) if p > 0 && head.ends_with(')') => (trim(&head[..p]), Some(trim(&head[p + 1..head.len() - 1]))),
        _ => (head, None),
    };
    let (b, c) = (norm(base), norm(clean));
    let named = !b.is_empty() && (b == c || b == norm(title) || len(&c) >= 3 && nearly(&b, &c));
    if !named {
        return false;
    }
    if let Some(inside) = inside.map(norm) {
        let a_song = ["노래", "곡", "싱글"].contains(&&*inside)
            || inside.starts_with("노래")
            || inside.ends_with("노래")
            || inside.ends_with('곡');
        let by_artist = || {
            artist_aliases(artist)
                .iter()
                .map(|a| norm(a))
                .any(|a| !a.is_empty() && (inside.contains(&a) || a.contains(&inside)))
        };
        if check_artist && !a_song && !by_artist() {
            return false;
        }
    }
    (!check_artist || names_artist(html, artist)) && ["작사", "작곡", "수록", "발매"].iter().any(|w| html.contains(w))
}

// ---------------------------------------------------------------- its lyrics

static DETAILS_LYRICS: LazyLock<Regex> =
    LazyLock::new(|| re(r"(?is)<summary\b[^>]*>[^<]*가사[^<]*</summary>(.*?)</details>"));
static RUBY: LazyLock<Regex> = LazyLock::new(|| re(r"(?is)<(?:rt|rp)\b[^>]*>.*?</(?:rt|rp)>"));
static BREAK: LazyLock<Regex> =
    LazyLock::new(|| re(r"(?i)<(?:br\b[^>]*|/p\s*|/div\s*|/li\s*|/td\s*|/th\s*|/tr\s*|/dt\s*|/dd\s*|/h[1-6]\s*)>"));
static SCRIPT_STYLE: LazyLock<Regex> =
    LazyLock::new(|| re(r"(?is)<(?:script|style|noscript)\b[^>]*>.*?</(?:script|style|noscript)>"));
static TR: LazyLock<Regex> = LazyLock::new(|| re(r"(?is)<tr\b[^>]*>(.*?)</tr>"));
static TD: LazyLock<Regex> = LazyLock::new(|| re(r"(?is)<td\b[^>]*>(.*?)</td>"));
static ROW_ORIG: LazyLock<Regex> = LazyLock::new(|| re(r"(?i)background(?:-color)?\s*:"));
static HEADING: LazyLock<Elements> = LazyLock::new(|| Elements::new("h[1-6]", "", true));
static HEAD_NUMBER: LazyLock<Regex> = LazyLock::new(|| re(r"^[0-9]+(?:\.[0-9]+)*\.?\s*"));
static HEAD_EDIT: LazyLock<Regex> = LazyLock::new(|| re(&format!(r"\s*\[?편집\]?{END}")));
static NOTE: LazyLock<Regex> = LazyLock::new(|| re(r"\[[0-9]+\]"));

/// The article's lines for the song [title].
pub fn parse(html: &str, title: &str) -> NamuArticle {
    let options = pair_options(html, title);
    // (of two as long, the first)
    let pairs = options
        .iter()
        .rev()
        .max_by_key(|o| o.len())
        .cloned()
        .unwrap_or_default();
    NamuArticle {
        pairs,
        plain: plain_lines(html, title),
        options: if options.is_empty() { vec![Vec::new()] } else { options },
    }
}

fn cell_lines(html: &str) -> Vec<String> {
    let s = RUBY.replace_all(html, "");
    let s = BREAK.replace_all(&s, "\n");
    decode(&no_tags(&s, ""))
        .split('\n')
        .map(|l| trim(&NOTE.replace_all(l, "")).to_owned())
        .filter(|l| !l.is_empty())
        .collect()
}

/// More than 3 in 10 lines are the page's other text.
fn mostly_junk(lines: &[String]) -> bool {
    lines.is_empty() || lines.iter().filter(|l| is_junk_line(l)).count() as f32 / lines.len() as f32 > 0.3
}

/// The foldout's lines, without the member colour legend ("ALL 카리나 지젤 윈터 닝닝") at the top.
fn block_lines(block: &str) -> Vec<String> {
    let mut l = cell_lines(block);
    l.drain(..l.iter().take_while(|l| is_member_legend(l)).count());
    l
}

fn is_member_legend(line: &str) -> bool {
    let t = trim(line);
    let names: Vec<&str> = t.split(|c: char| c.is_whitespace()).filter(|w| !w.is_empty()).collect();
    if names.len() < 3 || names.iter().any(|n| len(n) > 6) {
        return false;
    }
    let all = |n: &str| same_ignoring_case(n, "ALL");
    all(names[0])
        || names[0] == "전원"
        || names[0] == "모두"
        || names.iter().all(|n| has_hangul(n) || all(n)) && len(t) <= 40 && !t.contains([',', '.', '!', '?', '~'])
}

/// A foreign song written as original + Korean translation (Japanese: + reading), strictly alternating; a Korean song
/// mixes English and Korean freely (9.5.30: it must not be read as translations).
pub fn is_translation_layout(lines: &[String]) -> bool {
    let ko = |i: usize| has_hangul(&lines[i]);
    let foreign_at = |i: usize| !ko(i) && has_letters(&lines[i]);
    // (3.0.1 N6, back shot: "[Intro]" marks, romaji under each Japanese line and English lines the page leaves
    // untranslated took a Japanese song's article for a Korean song's): in a Japanese or Chinese song's lyrics a romaji
    // line between an original and its Korean line is the original's sound, and an English line without a Korean line
    // after it is not counted
    let cjk = lines.iter().filter(|l| !has_hangul(l) && has_cjk(l)).count() >= 4;
    let romaji_at = |i: usize| {
        cjk && i >= 1
            && i + 1 < lines.len()
            && has_cjk(&lines[i - 1])
            && !ko(i - 1)
            && is_romaji_line(&lines[i])
            && ko(i + 1)
    };
    let (mut foreign, mut followed, mut hangul, mut orphan) = (0, 0, 0, 0);
    for (i, l) in lines.iter().enumerate() {
        if is_meta_line(l) || is_junk_line(l) || !has_letters(l) || romaji_at(i) {
            continue;
        }
        if !ko(i) {
            let next = if romaji_at(i + 1) { i + 2 } else { i + 1 };
            let is_followed = next < lines.len() && ko(next);
            if cjk && !is_followed && !has_cjk(l) {
                continue;
            }
            foreign += 1;
            followed += is_followed as i32;
        } else {
            hangul += 1;
            let after = i >= 1 && foreign_at(i - 1)
                || i >= 2 && ko(i - 1) && foreign_at(i - 2)
                || i >= 3 && ko(i - 1) && romaji_at(i - 2);
            orphan += !after as i32;
        }
    }
    foreign >= 4 && hangul >= 4 && followed as f32 >= foreign as f32 * 0.75 && orphan as f32 <= hangul as f32 * 0.15
}

/// "3.1. Supernova[편집]" → "Supernova"
fn heading_text(h: &str) -> String {
    let t = decode(&no_tags(h, " "));
    let t = HEAD_NUMBER.replace(trim(&t), "");
    trim(&HEAD_EDIT.replace(&t, "")).into()
}

/// A title as headings are compared.
fn key(title: &str) -> String {
    norm(&clean_title(title))
}

/// A heading in [html] named after the song [title] (an album's or anime's article with the song's own part, N4).
pub fn has_part_named(html: &str, title: &str) -> bool {
    let want = key(title);
    !want.is_empty() && HEADING.of(html).any(|h| key(&heading_text(h.inner)) == want)
}

fn is_lyrics_heading(name: &str) -> bool {
    let n = name.replace(' ', "");
    n.starts_with("가사") || n.ends_with("가사") || n == "Lyrics"
}

/// The song's part of an article: every lyrics foldout in it (TV ver. / Full ver., 3.0.1 N5), and whether it is a "가사"
/// section.
struct Region<'a> {
    html: &'a str,
    foldouts: Vec<&'a str>,
    lyrics_heading: bool,
}

fn foldouts(html: &str) -> Vec<&str> {
    let details = DETAILS_LYRICS.captures_iter(html).map(|m| group(&m, 1));
    details.chain(dt_foldouts(html)).collect()
}

static DT: LazyLock<Regex> = LazyLock::new(|| re(r"(?i)<dt\b[^>]*>"));
static DT_END: LazyLock<Regex> = LazyLock::new(|| re(r"(?i)</dt>"));
static DD: LazyLock<Regex> = LazyLock::new(|| re(r"(?i)^\s*<dd\b[^>]*>"));
static DD_END: LazyLock<Regex> = LazyLock::new(|| re(r"(?i)</dd>"));

/// The `<dd>`s right after a `<dt>` that says 가사.
fn dt_foldouts(html: &str) -> Vec<&str> {
    let mut out = Vec::new();
    let mut from = 0;
    while let Some(open) = DT.find_at(html, from) {
        from = open.start() + 1;
        let Some(end) = DT_END.find_at(html, open.end()) else {
            break;
        };
        let after = &html[end.end()..];
        let Some(dd) = DD.find(after) else { continue };
        let Some(close) = DD_END.find_at(after, dd.end()) else {
            break;
        };
        let name = decode(&no_tags(&html[open.end()..end.start()], "")).replace(' ', "");
        if name.contains("가사") && len(&name) <= 24 {
            out.push(&after[dd.end()..close.start()]);
        }
        from = end.end() + close.end();
    }
    out
}

/// Where the song's lyrics are, by the section headings (never the whole page): a "가사" section inside the song's own
/// section, a "가사" section, the section named after the song; with no such heading only an article with exactly one
/// lyrics foldout.
fn region<'a>(body: &'a str, title: &str) -> Option<Region<'a>> {
    struct Heading {
        level: u8,
        name: String,
        start: usize,
        end: usize,
    }
    let hs: Vec<Heading> = HEADING
        .of(body)
        .map(|h| Heading {
            level: h.name.as_bytes()[1],
            name: heading_text(h.inner),
            start: h.at.start,
            end: h.at.end,
        })
        .collect();
    let want = key(title);
    let is_song = |name: &str| !want.is_empty() && key(name) == want;
    let score = |i: usize| {
        let h = &hs[i];
        if h.level <= b'1' {
            0
        } else if is_lyrics_heading(&h.name) {
            let above = hs[..i].iter().rev().find(|a| a.level < h.level);
            if above.is_some_and(|a| is_song(&a.name)) { 5 } else { 3 }
        } else if is_song(&h.name) {
            2
        } else {
            0
        }
    };
    // (of two as good, the first)
    let best = (0..hs.len()).rev().map(|i| (score(i), i)).max_by_key(|(s, _)| *s);
    if let Some((score @ 1.., best)) = best {
        let end = hs[best + 1..]
            .iter()
            .find(|h| h.level <= hs[best].level)
            .map_or(body.len(), |h| h.start);
        let html = &body[hs[best].end..end];
        let foldouts = foldouts(html);
        if !foldouts.is_empty() || score >= 3 {
            return Some(Region {
                html,
                foldouts,
                lyrics_heading: score >= 3,
            });
        }
    }
    match foldouts(body)[..] {
        [one] => Some(Region {
            html: one,
            foldouts: vec![one],
            lyrics_heading: false,
        }),
        _ => None,
    }
}

/// A lyrics table of one row per line (0.0.9 feedback, CHAINSAW BLOOD): the original line's cell coloured and in bold,
/// the rows after it in a plain cell its pronunciation and its translation. An English line the page leaves untranslated
/// has no rows after it, so the lines are told apart by the cell, not by their order or their letters (the text-only
/// reading took the article for a Korean song's, and a Korean note in an original's cell for the line before's
/// translation). Empty when the table is not of this kind.
fn row_pairs(block: &str) -> Vec<PageLine> {
    let rows: Vec<Vec<&str>> = TR
        .captures_iter(block)
        .map(|tr| TD.find_iter(group(&tr, 1)).map(|td| td.as_str()).collect())
        .collect();
    if rows.iter().filter(|r| r.len() == 1).count() < 8 {
        return Vec::new();
    }
    let is_orig = |cell: &str| ROW_ORIG.is_match(cell.split('>').next().unwrap_or(cell)) && cell.contains("<strong");
    let mut out = Vec::new();
    let mut origs = 0;
    let mut i = 0;
    while i < rows.len() {
        let orig = match rows[i][..] {
            [cell] if is_orig(cell) => cell_lines(cell).join(" "),
            _ => {
                i += 1;
                continue;
            }
        };
        origs += 1;
        i += 1;
        let after: Vec<String> = rows[i..]
            .iter()
            .map_while(|r| match r[..] {
                [cell] if !is_orig(cell) => Some(cell_lines(cell).join(" ")),
                _ => None,
            })
            .collect();
        i += after.len();
        let fits = |l: &str| len(l) <= 180 && !is_meta_line(l) && !is_junk_line(l);
        if len(&orig) < 2 || !fits(&orig) || has_hangul(&orig) || !has_letters(&orig) {
            continue;
        }
        let mut ko = after.into_iter().filter(|l| has_hangul(l) && fits(l)).rev();
        if let Some(last) = ko.next() {
            out.push(PageLine {
                orig,
                ko: Some(last),
                pron: ko.next(),
            });
        }
    }
    if origs >= 4 && out.len() >= 3 { out } else { Vec::new() }
}

/// One foldout's translated lines (a row table, else lines in a row), or empty.
fn foldout_pairs(f: &str) -> Vec<PageLine> {
    let rows = row_pairs(f);
    if !rows.is_empty() {
        return rows;
    }
    let l = block_lines(f);
    if !mostly_junk(&l) && is_translation_layout(&l) {
        from_sequential(&l)
    } else {
        Vec::new()
    }
}

/// The translated lines of each lyrics foldout in the song's part (3.0.1 N5: TV ver. / Full ver., only the first was
/// read), else of the part itself; empty when there are none.
fn pair_options(html: &str, title: &str) -> Vec<Vec<PageLine>> {
    let body = SCRIPT_STYLE.replace_all(html, "");
    let Some(r) = region(&body, title) else {
        return Vec::new();
    };
    let some = |p: Vec<PageLine>| (!p.is_empty()).then_some(p);
    if !r.foldouts.is_empty() {
        let each: Vec<_> = r.foldouts.iter().filter_map(|f| some(foldout_pairs(f))).collect();
        if !each.is_empty() || !r.lyrics_heading {
            return each;
        }
    } else if let Some(rows) = some(row_pairs(r.html)) {
        return vec![rows];
    }
    some(region_pairs(&r)).into_iter().collect()
}

fn region_pairs(r: &Region) -> Vec<PageLine> {
    // (user 12-01, SPECIALZ) a "가사" section written straight in, without a foldout
    if r.lyrics_heading {
        let l = block_lines(r.html);
        if is_translation_layout(&l) {
            let p = from_sequential(&l);
            if p.len() >= 3 {
                return p;
            }
        }
    }
    // older articles: an original cell and a Korean cell side by side
    let mut out = Vec::new();
    for tr in TR.captures_iter(r.html) {
        let cells: Vec<Vec<String>> = TD
            .captures_iter(group(&tr, 1))
            .map(|td| cell_lines(group(&td, 1)))
            .collect();
        if cells.len() < 2 {
            continue;
        }
        let (mut orig, mut ko) = (None, None);
        for l in cells.iter().filter(|l| !l.is_empty()) {
            let korean = l.iter().filter(|l| has_hangul(l)).count() * 2 > l.len();
            if !korean {
                if orig.is_none() && l.iter().any(|l| has_letters(l)) {
                    orig = Some(l);
                }
            } else if !(l.len() == 1 && is_meta_line(&l[0])) {
                ko = Some(l);
            }
        }
        let (Some(o), Some(k)) = (orig, ko) else { continue };
        let n = o.len().min(k.len());
        if o.len().abs_diff(k.len()) > (n / 3).max(2) {
            continue;
        }
        out.extend(
            o.iter()
                .zip(k)
                .filter(|(o, k)| {
                    !has_hangul(o) && has_hangul(k) && !is_meta_line(k) && !is_junk_line(o) && !is_junk_line(k)
                })
                .map(|(o, k)| PageLine {
                    orig: o.clone(),
                    ko: Some(k.clone()),
                    pron: None,
                }),
        );
    }
    if out.len() >= 2 { out } else { Vec::new() }
}

fn plain_lines(html: &str, title: &str) -> Vec<String> {
    let body = SCRIPT_STYLE.replace_all(html, "");
    let Some(r) = region(&body, title) else {
        return Vec::new();
    };
    let Some(block) = r.foldouts.first().copied().or(r.lyrics_heading.then_some(r.html)) else {
        return Vec::new();
    };
    if !row_pairs(block).is_empty() {
        return Vec::new();
    }
    let mut lines = block_lines(block);
    if mostly_junk(&lines) || is_translation_layout(&lines) {
        return Vec::new();
    }
    lines.retain(|l| len(l) <= 180 && !is_meta_line(l) && !is_junk_line(l));
    lines
}
