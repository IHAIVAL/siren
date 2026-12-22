//! What a web search finds and the lyric lines read off any page it leads to (ported from the old app, user
//! 12-01/12-02): the engines' result pages in their own rank order, and (original, Korean, pronunciation) lines.

use crate::html::{self, Elements, decode, no_tags};
use crate::lrc::group;
use crate::namuwiki;
use crate::page::{PageLine, is_footnote_line, is_meta_line, kana_sound, no_footnotes, sounds_like};
use crate::song::norm;
use regex::Regex;
use siren_text::web::{Uri, mime_base64, query};
use siren_text::{DOT, has_hangul, is_blank, is_hangul, is_letter_unit, len, re, trim};
use std::sync::LazyLock;

// ---------------------------------------------------------------- the search engines' pages

/// A result of a search.
#[derive(Clone, Debug, PartialEq)]
pub struct WebLink {
    pub url: String,
    pub title: String,
}

/// Whose result page it is.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum SearchEngine {
    NaverWeb,
    NaverBlog,
    DaumBlog,
    DuckDuckGo,
    Bing,
}

/// A result page's links, in its order, each once.
pub fn links(engine: SearchEngine, html: &str) -> Vec<WebLink> {
    let mut out = Links::default();
    match engine {
        SearchEngine::NaverWeb => naver_web(html, &mut out),
        SearchEngine::NaverBlog => posts(html, &NAVER_POST, &mut out),
        SearchEngine::DaumBlog => posts(html, &DAUM_POST, &mut out),
        SearchEngine::DuckDuckGo => duck_duck_go(html, &mut out),
        SearchEngine::Bing => bing(html, &mut out),
    }
    out.0
}

#[derive(Default)]
struct Links(Vec<WebLink>);

impl Links {
    fn add(&mut self, url: &str, title_html: &str) {
        if self.0.iter().all(|l| l.url != url) {
            self.0.push(WebLink {
                url: url.into(),
                title: trim(&decode(&no_tags(title_html, ""))).into(),
            });
        }
    }
}

static HREF_HTTPS: LazyLock<Regex> = LazyLock::new(|| re(r#"\bhref="(https://[^"]+)""#));
static NAVER_POST: LazyLock<Regex> = LazyLock::new(|| re(r#"\bdata-url="(https://[^"]+)""#));
static DAUM_POST: LazyLock<Regex> = LazyLock::new(|| re(r#""TH_WEB_URL_0"\s*:\s*"(https?://[^"]+)""#));

/// Naver's web search: the links to other sites, without their "#section" part.
fn naver_web(html: &str, out: &mut Links) {
    for m in HREF_HTTPS.captures_iter(html) {
        let url = decode(group(&m, 1));
        let url = url.split('#').next().unwrap_or_default();
        if let Some(host) = Uri::parse(url).and_then(|u| u.host_lowercase())
            && !["naver.com", "naver.net", "pstatic.net"]
                .iter()
                .any(|own| host.ends_with(own))
        {
            out.add(url, "");
        }
    }
}

/// A blog search: each post's own address, a blog's front page left out.
fn posts(html: &str, address: &Regex, out: &mut Links) {
    for m in address.captures_iter(html) {
        let url = decode(group(&m, 1));
        if Uri::parse(&url).is_some_and(|u| !u.raw_path.unwrap_or("").trim_matches('/').is_empty()) {
            out.add(&url, "");
        }
    }
}

static A_TAG: LazyLock<Regex> = LazyLock::new(|| re(r"(?is)<a\b([^>]*)>(.*?)</a>"));
static HREF: LazyLock<Regex> = LazyLock::new(|| re(r#"(?i)\bhref\s*=\s*"([^"]*)""#));
static CLASS: LazyLock<Regex> = LazyLock::new(|| re(r#"(?i)\bclass\s*=\s*"([^"]*)""#));

fn first<'a>(r: &Regex, s: &'a str) -> Option<&'a str> {
    r.captures(s).map(|m| group(&m, 1))
}

/// The address a link's attributes name.
fn target(attrs: &str) -> Option<String> {
    first(&HREF, attrs).and_then(|h| unwrap(&decode(h)))
}

/// DuckDuckGo's HTML results: `<a class="result__a" href="//duckduckgo.com/l/?uddg=<address>&…">`. Ads left out.
fn duck_duck_go(html: &str, out: &mut Links) {
    for m in A_TAG.captures_iter(html) {
        let attrs = group(&m, 1);
        if first(&CLASS, attrs).is_some_and(|c| c.split(' ').any(|c| c == "result__a"))
            && let Some(url) = target(attrs)
        {
            out.add(&url, group(&m, 2));
        }
    }
}

static BING_BLOCK: LazyLock<Regex> = LazyLock::new(|| re(r#"(?i)<(?:li|div)\b[^>]*class="[^"]*\bb_algo\b[^"]*""#));
static BING_CK: LazyLock<Regex> = LazyLock::new(|| re(r#"(?i)href="(https://www\.bing\.com/ck/a\?[^"]+)""#));
static H2: LazyLock<Regex> = LazyLock::new(|| re(r"(?is)<h2\b[^>]*>(.*?)</h2>"));

/// Bing's results: the heading link of each `b_algo` block (a direct address or a `/ck/a?…&u=a1<base64>` one), else the
/// block's first link off Bing; with no such blocks, every `/ck/a` link on the page (0.9.81 on the phone: a 64 KB page,
/// no link read).
fn bing(html: &str, out: &mut Links) {
    let starts: Vec<usize> = BING_BLOCK.find_iter(html).map(|m| m.start()).collect();
    for (i, at) in starts.iter().enumerate() {
        let block = &html[*at..starts.get(i + 1).copied().unwrap_or(html.len())];
        let heading = first(&H2, block).and_then(|h| A_TAG.captures(h));
        let title = heading.as_ref().map_or("", |a| group(a, 2));
        match heading.as_ref().and_then(|a| target(group(a, 1))) {
            Some(url) if bing_own(&url) => {}
            Some(url) => out.add(&url, title),
            None => {
                let other = A_TAG.captures_iter(block).find_map(|m| {
                    target(group(&m, 1))
                        .filter(|u| !bing_own(u))
                        .map(|u| (u, group(&m, 2).to_owned()))
                });
                if let Some((url, title)) = other {
                    out.add(&url, &title);
                }
            }
        }
    }
    if out.0.is_empty() {
        for m in BING_CK.captures_iter(html) {
            if let Some(url) = unwrap(&decode(group(&m, 1))).filter(|u| !bing_own(u)) {
                out.add(&url, "");
            }
        }
    }
}

fn bing_own(url: &str) -> bool {
    Uri::parse(url).and_then(|u| u.host_lowercase()).is_none_or(|h| {
        ["bing.com", "microsoft.com", "msn.com"]
            .iter()
            .any(|own| h.ends_with(own))
    })
}

/// The address a search result points at: DuckDuckGo's and Google's redirects, Bing's base64 one, or the link itself.
pub fn unwrap(href: &str) -> Option<String> {
    let mut h = trim(href).to_owned();
    if h.starts_with("//") {
        h.insert_str(0, "https:");
    }
    let u = Uri::parse(&h)?;
    let host = u.host_lowercase().unwrap_or_default();
    let path = u.raw_path.unwrap_or("");
    let http = |s: &String| s.starts_with("http");
    if host.ends_with("duckduckgo.com") {
        return query(u.raw_query, "uddg").filter(http);
    }
    if host.ends_with("bing.com") && path.starts_with("/ck/") {
        let v = query(u.raw_query, "u")?;
        let b = v.strip_prefix("a1")?.replace('-', "+").replace('_', "/");
        let b = mime_base64(&(b.clone() + &"=".repeat((4 - len(&b) % 4) % 4)))?;
        return Some(String::from_utf8_lossy(&b).into_owned()).filter(http);
    }
    if host.contains("google.") && path == "/url" {
        return query(u.raw_query, "q")
            .or_else(|| query(u.raw_query, "url"))
            .filter(http);
    }
    let scheme = h.split_once("://").map(|(s, _)| s.to_ascii_lowercase());
    matches!(scheme.as_deref(), Some("http" | "https")).then_some(h)
}

// ---------------------------------------------------------------- which pages are read

/// Sites that are no lyric page, or are asked in another way.
const SKIP_HOSTS: [&str; 20] = [
    "namu.wiki",
    "youtube.com",
    "youtu.be",
    "genius.com",
    "duckduckgo.com",
    "bing.com",
    "google.",
    "microsoft.com",
    "msn.com",
    "spotify.com",
    "apple.com",
    "melon.com",
    "music.bugs.co.kr",
    "genie.co.kr",
    "wikipedia.org",
    "x.com",
    "twitter.com",
    "instagram.com",
    "facebook.com",
    "tiktok.com",
];

/// [host] is [site] or one of its own.
fn within(host: &str, site: &str) -> bool {
    host.strip_suffix(site)
        .is_some_and(|h| h.is_empty() || h.ends_with('.'))
}

/// The address to fetch for a search result: https only, a Naver blog's mobile page; None for sites left out.
pub fn page_url(url: &str) -> Option<String> {
    let mut s = trim(url).split('#').next()?.to_owned();
    if s.get(..7).is_some_and(|p| p.eq_ignore_ascii_case("http://")) {
        s.replace_range(..7, "https://");
    }
    let u = Uri::parse(&s)?;
    if !u.scheme?.eq_ignore_ascii_case("https") {
        return None;
    }
    let host = u.host_lowercase()?;
    if SKIP_HOSTS
        .iter()
        .any(|h| within(&host, h) || h.ends_with('.') && host.contains(h))
    {
        return None;
    }
    // Naver's desktop blog page is a frame around the post; the mobile page has the post itself
    if host == "blog.naver.com" || host == "m.blog.naver.com" {
        if let (Some(id), Some(no)) = (query(u.raw_query, "blogId"), query(u.raw_query, "logNo")) {
            return Some(format!("https://m.blog.naver.com/{id}/{no}"));
        }
        let p: Vec<&str> = u.raw_path.unwrap_or("").trim_matches('/').split('/').collect();
        return match p[..] {
            [id, no, ..] if no.chars().all(siren_text::is_digit_unit) => {
                Some(format!("https://m.blog.naver.com/{id}/{no}"))
            }
            _ => None,
        };
    }
    Some(s)
}

/// What a page is to the fill order (Settings > Lyrics): yure.me's, a Tistory post, or another.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum PageKind {
    Yure,
    Tistory,
    Other,
}

pub fn kind(url: &str) -> PageKind {
    let host = Uri::parse(url).and_then(|u| u.host_lowercase()).unwrap_or_default();
    if within(&host, "yure.me") {
        PageKind::Yure
    } else if within(&host, "tistory.com") {
        PageKind::Tistory
    } else {
        PageKind::Other
    }
}

/// The order among answers about as good (user card 12-19): yure.me and Namuwiki (None: its article), Tistory, Naver
/// blogs, the others.
pub fn place(url: Option<&str>) -> i32 {
    let Some(url) = url else { return 0 };
    let host = Uri::parse(url).and_then(|u| u.host_lowercase()).unwrap_or_default();
    match (kind(url), &*host) {
        (PageKind::Yure, _) | (_, "namu.wiki") => 0,
        (PageKind::Tistory, _) => 1,
        (_, "blog.naver.com" | "m.blog.naver.com") => 2,
        _ => 3,
    }
}

// ---------------------------------------------------------------- a page's lines

static RUBY: LazyLock<Elements> = LazyLock::new(|| Elements::new("rt|rp", r"\s*", true));
static SPAN_END: LazyLock<Regex> = LazyLock::new(|| re(r"(?i)</span\s*>"));
/// A Next.js page's data stream: `self.__next_f.push([1,"…"])` (its text rows hold the article's HTML).
static PUSH: LazyLock<Regex> =
    LazyLock::new(|| re(&format!(r#"self\.__next_f\.push\(\[1,"((?:[^"\\]|\\{DOT})*)"\]\)"#)));
static SCRIPT: LazyLock<Regex> = LazyLock::new(|| re(r"(?is)<script\b[^>]*>(.*?)</script\s*>"));
static LITERAL: LazyLock<Regex> = LazyLock::new(|| re(&format!(r#""((?:[^"\\]|\\{DOT})*)"(\s*:)?"#)));
static ESCAPE: LazyLock<Regex> = LazyLock::new(|| re(&format!(r"\\(u[0-9a-fA-F]{{4}}|{DOT})")));
/// Not text: a Next.js reference ("$L9"), data, a class list.
static NOT_TEXT: LazyLock<Regex> = LazyLock::new(|| re(r#"^\$|[{\[]"|":|-\[#|^[a-z]+:[a-z]"#));

/// A script's text without its escapes (in UTF-16: an emoji's pair is two of them).
fn unescape(s: &str) -> String {
    let mut out: Vec<u16> = Vec::with_capacity(s.len());
    let mut from = 0;
    for m in ESCAPE.captures_iter(s) {
        let Some(whole) = m.get(0) else { continue };
        out.extend(s[from..whole.start()].encode_utf16());
        from = whole.end();
        match group(&m, 1) {
            "n" => out.push('\n' as u16),
            "r" | "t" => out.push(' ' as u16),
            g => match g.strip_prefix('u').and_then(|h| u16::from_str_radix(h, 16).ok()) {
                Some(c) if g.len() == 5 => out.push(c),
                _ => out.extend(g.encode_utf16()),
            },
        }
    }
    out.extend(s[from..].encode_utf16());
    String::from_utf16_lossy(&out)
}

/// The page's text lines; a footnote's own line ("[6] …") left out and footnote marks ("속[6]") taken off (b84).
fn text_lines(lines: Vec<String>) -> Vec<String> {
    lines
        .iter()
        .filter(|l| !NOT_TEXT.is_match(l) && !is_footnote_line(l))
        .map(|l| no_footnotes(l))
        .filter(|l| !l.is_empty())
        .collect()
}

/// (original, Korean, pronunciation?) lines on any page: its text (furigana left out; a line's parts side by side in
/// spans read one per line when that finds more), the HTML a Next.js page sends in its data stream (user 2026-12-02:
/// yure.me showed "$L9" and its menu as lyrics), or the strings in its scripts. The read that finds the most lines wins.
pub fn page_pairs(html: &str) -> Vec<PageLine> {
    let base = RUBY.replace(html, "");
    let read = |html: &str| extract_pairs(&text_lines(html::lines(html)));
    let longer = |a: Vec<PageLine>, b: Vec<PageLine>| if b.len() > a.len() { b } else { a };
    let mut best = read(&base);
    if best.len() < 3 {
        best = longer(best, read(&SPAN_END.replace_all(&base, "<br>")));
    }
    let stream: String = PUSH.captures_iter(html).map(|m| unescape(group(&m, 1))).collect();
    if !stream.is_empty() {
        best = longer(best, read(&RUBY.replace(&stream, "")));
    }
    if best.len() < 3 {
        let mut lines = Vec::new();
        for m in SCRIPT.captures_iter(&base) {
            let js = group(&m, 1);
            if !is_blank(js) && !js.contains("__next_f") {
                literal_lines(js, &mut lines, 0);
            }
        }
        best = longer(best, extract_pairs(&text_lines(lines)));
    }
    best
}

/// The text in a script's string literals (not the keys), one line per literal or line break, nested data too.
fn literal_lines(js: &str, out: &mut Vec<String>, depth: u8) {
    for m in LITERAL.captures_iter(js).filter(|m| group(m, 2).is_empty()) {
        let v = unescape(group(&m, 1));
        if is_blank(&v) {
            continue;
        }
        if depth < 2 && (v.contains("\":") || v.contains("\",")) {
            literal_lines(&v, out, depth + 1);
            continue;
        }
        out.extend(
            html::lines(&v)
                .into_iter()
                .filter(|l| !l.starts_with("http") && !l.starts_with('/')),
        );
    }
}

static NOT_LYRIC: LazyLock<Regex> = LazyLock::new(|| {
    re(r"(?i)copyright|all rights reserved|[©ⓒ]|^(lyrics|music|composed|arranged|written)( by)?\s*[:/]")
});

fn is_foreign_lyric(s: &str) -> bool {
    !has_hangul(s)
        && len(s) <= 120
        && !s.contains("://")
        && !s.contains("www.")
        && !NOT_LYRIC.is_match(s)
        && s.chars().any(is_letter_unit)
}

fn has_kana(s: &str) -> bool {
    s.chars().any(|c| matches!(c, 'ぁ'..='ゟ' | '゠'..='ヿ'))
}

/// How much a Hangul line reads as Korean (a translation) rather than Japanese written in Hangul (a pronunciation line):
/// the share of syllables Japanese sounds never give (vowels ㅓ ㅕ ㅐ…, ㅡ after other than ㅅ ㅈ ㅊ ㅆ ㅉ, a final other
/// than ㄴ ㅅ ㄱ ㅇ ㅁ).
pub fn korean_score(s: &str) -> f64 {
    let (mut n, mut korean) = (0, 0);
    for i in s.chars().filter(|c| is_hangul(*c)).map(|c| c as u32 - '가' as u32) {
        n += 1;
        let (first, vowel, last) = (i / (21 * 28), i / 28 % 21, i % 28);
        // ㅏ ㅑ ㅔ ㅗ ㅘ ㅛ ㅜ ㅠ ㅣ, and ㅡ after ㅅ ㅆ ㅈ ㅉ ㅊ
        let japanese_vowel = matches!(vowel, 0 | 2 | 5 | 8 | 9 | 12 | 13 | 17 | 20)
            || vowel == 18 && matches!(first, 9 | 10 | 12 | 13 | 14);
        // none ㄱ ㄴ ㅁ ㅅ ㅇ
        let japanese_last = matches!(last, 0 | 1 | 4 | 16 | 19 | 21);
        korean += !(japanese_vowel && japanese_last) as u32;
    }
    if n == 0 { 0.0 } else { korean as f64 / n as f64 }
}

/// A Hangul line with this share of its original line's kana sound in it is that line's pronunciation (b87, my number).
const SOUND_SHARE: f32 = 0.6;

/// An original line and the one or two Hangul lines after it.
struct Chunk<'a> {
    at: usize,
    end: usize,
    orig: &'a str,
    ko: Vec<&'a str>,
}

/// (original, Korean, pronunciation?) from a page's lines: an original line followed by one or two Hangul lines (its
/// pronunciation and / or translation; which is which is decided over the whole page). Only the largest block of such
/// lines is kept (the lyrics; a blog's other text around them is left out). A page whose Hangul lines are only the
/// pronunciation of Japanese lines gives nothing.
pub fn extract_pairs(lines: &[String]) -> Vec<PageLine> {
    let units = chunks(lines);
    if units.is_empty() {
        return Vec::new();
    }
    let block = largest_block(lines, &units);
    let japanese = block.iter().filter(|u| has_kana(u.orig)).count() * 2 >= block.len();
    let sound = |u: &Chunk| if japanese { kana_sound(u.orig) } else { None };
    let is_sound = |sound: &str, line: &str| sounds_like(sound, line) >= SOUND_SHARE;
    // with two Hangul lines: [pronunciation, translation] (the usual order) unless the page has them the other way
    let vote: i32 = block
        .iter()
        .filter_map(|u| match u.ko[..] {
            [a, b] => Some(if korean_score(b) >= korean_score(a) { 1 } else { -1 }),
            _ => None,
        })
        .sum();
    // (b87, user 12-12 Vaundy 風神: 誰よりも, ジリジリ, トクトク bare between translated lines) whether a Hangul line is the
    // line's sound is read against the line's own kana first: a short Korean word such as 누구보다도, 찌릿찌릿, 콩닥콩닥 has
    // only syllables Japanese also gives, so the syllable rule ([korean_score]) took it for a pronunciation and the line
    // was dropped. The syllable rule stays for lines whose kana don't tell (kanji, too few kana)
    // (2.8.2, user 12-13 on b105, Vaundy NEO JAPAN "여기 누락": ディストピア stood bare between translated lines. A line
    // written in katakana alone is a loanword, and its Korean is the same word, 디스토피아: the translation is the sound, so
    // sounding like the line does not make it a pronunciation to drop: where the line has both Korean lines, and where it
    // has one on a page whose other one-line lines are translations, not sounds)
    let ones: Vec<bool> = block
        .iter()
        .filter(|u| u.ko.len() == 1 && !is_loanword(u.orig))
        .filter_map(|u| sound(u).map(|s| is_sound(&s, u.ko[0])))
        .collect();
    let sounds = ones.iter().filter(|s| **s).count();
    let ones_translate = ones.len() - sounds > sounds;
    let mut out = Vec::new();
    for u in block {
        let sound = sound(u);
        let loan = is_loanword(u.orig);
        let (tr, pr) = match u.ko[..] {
            [a, b] => {
                let (mut tr, mut pr) = if vote >= 0 { (b, a) } else { (a, b) };
                match &sound {
                    Some(s) if is_sound(s, tr) => {
                        if !is_sound(s, pr) {
                            (tr, pr) = (pr, tr);
                        } else if !loan {
                            continue;
                        }
                    }
                    None if japanese && korean_score(tr) < 0.12 && len(&norm(tr)) >= 4 => continue,
                    _ => {}
                }
                (tr, Some(pr))
            }
            _ => {
                let tr = u.ko[0];
                // a Japanese line's only Hangul line may be its pronunciation, not a translation
                let drop = match &sound {
                    Some(s) => is_sound(s, tr) && !(loan && ones_translate),
                    None => japanese && korean_score(tr) < 0.12,
                };
                if drop {
                    continue;
                }
                (tr, None)
            }
        };
        out.push(PageLine {
            orig: u.orig.into(),
            ko: Some(tr.into()),
            pron: pr.map(Into::into),
        });
    }
    // a page of pronunciation lines only: nothing
    if out.len() * 2 < block.len() { Vec::new() } else { out }
}

fn chunks(lines: &[String]) -> Vec<Chunk<'_>> {
    // (b92, user 12-12 風神 "맨막줄 잘림": the last line "はず…だから" lost its translation: the page's own Korean text right
    // after it ("출처 …", "#태그", "공감") made three Hangul lines in a row, and such a line was dropped whole. A heading or
    // tag line ends a line's Korean lines; with three in a row, the page's usual one or two are the line's)
    let korean =
        |l: &String| has_hangul(l) && !is_meta_line(l) && !l.trim_start_matches(siren_text::is_space).starts_with('#');
    let hangul_after = |i: usize| lines[i + 1..].iter().take(3).take_while(|l| korean(l)).count();
    let foreign: Vec<bool> = lines.iter().map(|l| is_foreign_lyric(l)).collect();
    let mut usual = [0; 2];
    let mut first_seen = None;
    for i in (0..lines.len()).filter(|i| foreign[*i]) {
        if let h @ (1 | 2) = hangul_after(i) {
            usual[h - 1] += 1;
            first_seen.get_or_insert(h);
        }
    }
    let usual = match usual[0].cmp(&usual[1]) {
        std::cmp::Ordering::Greater => 1,
        std::cmp::Ordering::Less => 2,
        std::cmp::Ordering::Equal => first_seen.unwrap_or(2),
    };
    let mut out = Vec::new();
    let mut i = 0;
    while i < lines.len() {
        if foreign[i] {
            let h = match hangul_after(i) {
                3 => usual,
                h => h,
            };
            if h > 0 {
                out.push(Chunk {
                    at: i,
                    end: i + h,
                    orig: &lines[i],
                    ko: lines[i + 1..=i + h].iter().map(|l| unbracketed(l)).collect(),
                });
                i += h;
            }
        }
        i += 1;
    }
    out
}

fn unbracketed(l: &str) -> &str {
    trim(l.strip_prefix('(').and_then(|l| l.strip_suffix(')')).unwrap_or(l))
}

/// The lyrics: the largest run of units with at most 2 other lines between them; a lyric line the page leaves
/// untranslated (b84, Vaundy replica: "Hey Space Oddity." … "“That's a replica.”", six English lines) is not one.
fn largest_block<'a, 'b>(lines: &[String], units: &'b [Chunk<'a>]) -> &'b [Chunk<'a>] {
    let gap = |k: usize| {
        lines[units[k - 1].end + 1..units[k].at]
            .iter()
            .filter(|l| !is_foreign_lyric(l))
            .count()
    };
    let mut best = 0..0;
    let mut from = 0;
    for k in 1..=units.len() {
        if k == units.len() || gap(k) > 2 {
            if k - from > best.len() {
                best = from..k;
            }
            from = k;
        }
    }
    &units[best]
}

/// A line written in katakana alone (two or more; spaces, marks and digits aside): a loanword, whose Korean is its sound.
fn is_loanword(line: &str) -> bool {
    let mut letters = line.chars().filter(|c| is_letter_unit(*c) || *c == 'ー').peekable();
    let mut n = 0;
    letters.all(|c| {
        n += 1;
        matches!(c, '\u{30a0}'..='\u{30ff}')
    }) && n >= 2
}

static TITLE: LazyLock<Regex> = LazyLock::new(|| re(r"(?is)<title[^>]*>(.*?)</title>"));
static HEAD: LazyLock<Regex> = LazyLock::new(|| re(r"(?is)<h[1-3]\b[^>]*>(.*?)</h[1-3]>"));

/// A page that is plainly this song's lyrics, for a song with none yet (3.0.1 P6: a list of a singer's karaoke numbers
/// passed): one of the song's [titles] in the page's title or first heading, the artist named (spaces and marks left
/// out), 12 lines at least, half of the originals 6 letters or more.
pub fn plain_fits(html: &str, pairs: &[PageLine], artist: &str, titles: &[String]) -> bool {
    if pairs.len() < 12 || pairs.iter().filter(|p| len(&norm(&p.orig)) >= 6).count() * 2 < pairs.len() {
        return false;
    }
    let heads: Vec<String> = [&*TITLE, &*HEAD]
        .iter()
        .filter_map(|r| first(r, html))
        .map(|h| norm(&decode(&no_tags(h, " "))))
        .collect();
    let titled = titles.iter().any(|t| {
        let t = norm(t);
        len(&t) >= 2 && heads.iter().any(|h| h.contains(&t))
    });
    titled && namuwiki::names_artist(html, artist)
}
