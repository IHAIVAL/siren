//! What the backup sources answer with (ported from upstream Prism, MIT): TTML, QRC / YRC karaoke, LRC or plain text, bare
//! or in JSON; LyricsPlus's and Unison's own JSON.

use crate::lrc::{self, group, text_of};
use crate::{Line, Lyrics, Word, ttml};
use regex::Regex;
use siren_text::json::{self, Value};
use siren_text::number::long;
use siren_text::{DOT, is_blank, re, trim};
use std::sync::LazyLock;

const CONTENT_KEYS: [&str; 12] = [
    "ttml",
    "ttmlContent",
    "lyrics",
    "lrc",
    "content",
    "text",
    "plainLyrics",
    "syncedLyrics",
    "lyric",
    "data",
    "result",
    "response",
];
static QRC_LINE: LazyLock<Regex> = LazyLock::new(|| re(&format!(r"^\[(\d{{1,8}}),(\d{{1,8}})\]({DOT}*)$")));
static QRC_WORD: LazyLock<Regex> = LazyLock::new(|| re(r"([^()]*)\((\d{1,8}),(\d{1,8})(?:,\d{1,8})?\)"));

/// TTML, QRC / YRC karaoke, LRC or plain text, possibly in one to three JSON envelopes.
pub fn parse_any(raw: &str, want_korean: bool) -> Option<Lyrics> {
    let mut v = unwrap(raw)?;
    if is_blank(&v) {
        return None;
    }
    if v.contains("&lt;tt") {
        for (escaped, c) in [
            ("&lt;", "<"),
            ("&gt;", ">"),
            ("&quot;", "\""),
            ("&#39;", "'"),
            ("&apos;", "'"),
            ("&amp;", "&"),
        ] {
            v = v.replace(escaped, c);
        }
    }
    if v.contains("<tt") || v.contains("http://www.w3.org/ns/ttml") {
        return ttml::parse(&v, want_korean).map(|p| p.lyrics);
    }
    if let Some(l) = karaoke(&v) {
        return Some(l);
    }
    if trim(&v).starts_with('<') {
        return None;
    }
    lrc::parse(&v, if v.contains('[') { "" } else { &v })
}

/// The text in [raw]'s JSON envelopes, None when they say that there is none.
fn unwrap(raw: &str) -> Option<String> {
    let mut v = trim(&raw.replace('\u{feff}', "")).to_string();
    for _ in 0..3 {
        // (only a whole JSON value is an envelope: QRC's "[1000,2000]Hel(…)" also starts as an array)
        if ![('{', '}'), ('[', ']'), ('"', '"')]
            .iter()
            .any(|(a, b)| v.starts_with(*a) && v.ends_with(*b))
        {
            break;
        }
        let Ok(o) = json::read(&v) else { break };
        let inside = match &o {
            Value::Text(s) => s.clone(),
            Value::Array(a) => {
                let texts: Vec<&str> = a
                    .iter()
                    .filter_map(|x| if let Value::Text(s) = x { Some(s.as_str()) } else { None })
                    .collect();
                if texts.is_empty() {
                    break;
                }
                texts.join("\n")
            }
            Value::Object(_) => {
                if o.bool("isError", false) || !o.bool("ok", true) {
                    return None;
                }
                CONTENT_KEYS.iter().filter_map(|k| o.get(k)).find_map(|x| match x {
                    Value::Text(s) if is_blank(s) => None,
                    Value::Text(_) | Value::Object(_) | Value::Array(_) => Some(x.written()),
                    _ => None,
                })?
            }
            _ => break,
        };
        v = trim(&inside).into();
    }
    Some(v)
}

/// QRC (`text(start,dur)`) and YRC (`(start,dur,0)text`) karaoke lines, or None when it is neither.
pub fn karaoke(v: &str) -> Option<Lyrics> {
    let lines: Vec<_> = v.split('\n').filter_map(|l| QRC_LINE.captures(trim(l))).collect();
    if !lines.iter().any(|m| group(m, 3).contains('(')) {
        return None;
    }
    let yrc = lrc::parse_yrc(v);
    // (YRC puts the timing before the word: its first word starts at the very start of the line body)
    if yrc.is_some() && lines.iter().any(|m| group(m, 3).starts_with('(')) {
        return yrc;
    }
    let mut out = Vec::new();
    for m in &lines {
        let (start, dur) = (long(group(m, 1))?, long(group(m, 2))?);
        let words = QRC_WORD
            .captures_iter(group(m, 3))
            .filter(|w| !group(w, 1).is_empty())
            .map(|w| {
                Some(Word {
                    start_ms: long(group(&w, 2))?,
                    dur_ms: long(group(&w, 3))?.max(1),
                    text: group(&w, 1).into(),
                })
            })
            .collect::<Option<Vec<Word>>>()?;
        let text = text_of(&words);
        if let Some(first) = words.first().filter(|_| !text.is_empty()) {
            out.push(Line::new(start.min(first.start_ms), start + dur, text).with(words));
        }
    }
    out.sort_by_key(|l| l.start_ms);
    Lyrics::of(out, true).or(yrc)
}

/// One answer of LyricsPlus: `lyrics[]` of `{time, duration, text, syllabus[{time, duration, text, isBackground}]}` (ms).
/// Syllables marked as background vocals are left out. [Lyrics::source]: whose lines they are, as the answer names it
/// ("Apple", "QQ Music").
pub fn lyrics_plus(body: &str) -> Option<Lyrics> {
    let o = json::object(body).ok()?;
    let mut lines = Vec::new();
    for l in o.array("lyrics")?.iter().filter(|l| l.get("time").is_some()) {
        let (time, dur) = (l.long("time", 0), l.long("duration", 0));
        let words: Vec<Word> = l
            .array("syllabus")
            .unwrap_or_default()
            .iter()
            .filter(|s| s.get("time").is_some() && !s.bool("isBackground", false))
            .map(|s| Word {
                start_ms: s.long("time", 0),
                dur_ms: s.long("duration", 1).max(1),
                text: s.text("text"),
            })
            .filter(|w| !w.text.is_empty())
            .collect();
        let text = if words.is_empty() {
            trim(&l.text("text")).into()
        } else {
            text_of(&words)
        };
        if !text.is_empty() {
            let start = words.first().map_or(time, |w| w.start_ms.min(time));
            lines.push(Line::new(start, if dur > 0 { time + dur } else { 0 }, text).with(words));
        }
    }
    lines.sort_by_key(|l| l.start_ms);
    let source = o.child("metadata").map(|m| named(&m.text("source")));
    Some(Lyrics {
        source: source.unwrap_or_default(),
        ..Lyrics::of(lines, true)?
    })
}

/// A name a server gave, fit to be shown: letters, digits and spaces, at most [NAME_MAX].
fn named(s: &str) -> String {
    let plain: String = s
        .chars()
        .filter(|c| c.is_alphanumeric() || *c == ' ')
        .take(NAME_MAX)
        .collect();
    trim(&plain).into()
}

const NAME_MAX: usize = 20;

/// Unison: `{success, data: {lyrics, format, syncType}}`, the lyrics as TTML, LRC or plain text.
pub fn unison(body: &str, want_korean: bool) -> Option<Lyrics> {
    let o = json::object(body).ok()?;
    let d = o.get("data").filter(|d| d.is_object() && o.bool("success", false))?;
    let text = d.text("lyrics");
    let is = |name: &str, value: &str| d.text(name).eq_ignore_ascii_case(value);
    if is_blank(&text) {
        None
    } else if is("format", "ttml") {
        ttml::parse(&text, want_korean).map(|p| p.lyrics)
    } else if is("syncType", "plain") {
        lrc::parse("", &text)
    } else {
        lrc::parse(&text, "")
    }
}
