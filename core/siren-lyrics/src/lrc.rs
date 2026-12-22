//! LRC, enhanced LRC and NetEase's YRC.

use crate::{Line, Lyrics, Word};
use regex::{Captures, Regex};
use siren_text::number::long;
use siren_text::{DOT, is_blank, re, trim};
use std::sync::LazyLock;

static TAG: LazyLock<Regex> = LazyLock::new(|| re(r"\[(\d+):(\d+)(?:[.:](\d+))?\]"));
static GAP: LazyLock<Regex> = LazyLock::new(|| re(r"[ \t]{2,}"));
/// A singer's mark before a word-timed line ("v1: <00:01.00>…"): not sung.
static SINGER: LazyLock<Regex> = LazyLock::new(|| re(r"^\s*(?:v\d+|bg|[FMD])\s*:\s*$"));
static OFFSET_TAG: LazyLock<Regex> = LazyLock::new(|| re(r"(?i)\[offset:([+-]?\d+)\]"));
static ELRC_WORD: LazyLock<Regex> = LazyLock::new(|| re(r"<(\d+):(\d+)(?:[.:](\d+))?>([^<]*)"));
static YRC_LINE: LazyLock<Regex> = LazyLock::new(|| re(&format!(r"^\[(\d+),(\d+)\]({DOT}*)$")));
static YRC_WORD: LazyLock<Regex> = LazyLock::new(|| re(r"\((\d+),(\d+),\d+\)([^(]*)"));

/// A group's text, "" when it took no part.
pub(crate) fn group<'a>(m: &Captures<'a>, i: usize) -> &'a str {
    m.get(i).map_or("", |g| g.as_str())
}

/// Where the whole match stands.
fn whole(m: &Captures) -> std::ops::Range<usize> {
    m.get(0).map_or(0..0, |g| g.range())
}

/// Words one after another as a line's text.
pub(crate) fn text_of(words: &[Word]) -> String {
    let all: String = words.iter().map(|w| w.text.as_str()).collect();
    trim(&all).into()
}

/// Standard LRC ([offset:±ms] honoured), enhanced LRC word timing, else the plain text unsynced. The times a line begins
/// with are when it is sung (several: a repeated line). A time further in is a mark inside the line: the line keeps all
/// its words (3.8.1: "[00:10.00]one [00:12.00]two" lost "one" and showed "two" twice). Such a mark gives no word timing:
/// one stray mark must not make a line-synced file rank as a word-synced one. None when there is no line, or a time does
/// not fit its number.
pub fn parse(synced: &str, plain: &str) -> Option<Lyrics> {
    let mut lines = Vec::new();
    if !synced.is_empty() && synced != "null" {
        let offset = OFFSET_TAG
            .captures(synced)
            .and_then(|m| long(group(&m, 1)))
            .unwrap_or(0);
        for raw in synced.split('\n') {
            let tags: Vec<Captures> = TAG.captures_iter(raw).collect();
            let Some(first) = tags.first() else { continue };
            let mut from = whole(first).start;
            let mut starts = Vec::new();
            for t in &tags {
                let at = whole(t);
                if !is_blank(&raw[from..at.start]) {
                    break;
                }
                from = at.end;
                starts.push(tag_ms(t)?);
            }
            let rest = &raw[from..];
            let unmarked;
            let body = if starts.len() == tags.len() {
                trim(rest)
            } else {
                unmarked = GAP.replace_all(&TAG.replace_all(rest, ""), " ").into_owned();
                trim(&unmarked)
            };
            let words = enhanced_words(body, offset, &starts)?;
            let text = if words.is_empty() { body.into() } else { text_of(&words) };
            lines.extend(
                starts
                    .iter()
                    .map(|s| Line::new((s - offset).max(0), 0, text.as_str()).with(words.clone())),
            );
        }
        lines.sort_by_key(|l| l.start_ms);
    }
    if !lines.is_empty() {
        return Lyrics::of(lines, true);
    }
    if plain == "null" {
        return None;
    }
    Lyrics::of(
        plain
            .split('\n')
            .map(trim)
            .filter(|l| !l.is_empty())
            .map(|l| Line::new(-1, 0, l))
            .collect(),
        false,
    )
}

/// The time of a match whose groups are minutes, seconds and their fraction; None when a number is too large.
fn tag_ms(m: &Captures) -> Option<i64> {
    let ms = long(group(m, 1))?
        .wrapping_mul(60_000)
        .wrapping_add(long(group(m, 2))?.wrapping_mul(1_000));
    let frac = group(m, 3);
    Some(ms.wrapping_add(match frac.chars().count() {
        0 => 0,
        1 => long(frac)? * 100,
        2 => long(frac)? * 10,
        _ => long(&frac.chars().take(3).collect::<String>())?,
    }))
}

/// The words of a line, none when it has no word timing. [line_times]: the line's own, from the file. What stands before
/// the first word time is sung from the line's time on (3.8.1: it was lost). None: a time that does not fit its number.
fn enhanced_words(body: &str, offset: i64, line_times: &[i64]) -> Option<Vec<Word>> {
    let ms: Vec<Captures> = ELRC_WORD.captures_iter(body).collect();
    let Some(first) = ms.first() else {
        return Some(Vec::new());
    };
    let mut words = ms
        .iter()
        .map(|m| Some((tag_ms(m)?, group(m, 4))))
        .collect::<Option<Vec<_>>>()?;
    let lead = &body[..whole(first).start];
    if !is_blank(lead) && !SINGER.is_match(lead) {
        let first = words[0].0;
        words.insert(
            0,
            (
                line_times
                    .iter()
                    .copied()
                    .filter(|t| *t <= first)
                    .max()
                    .unwrap_or(first),
                lead,
            ),
        );
    }
    let starts: Vec<i64> = words.iter().map(|(t, _)| (t - offset).max(0)).collect();
    let word = |(i, (_, text)): (usize, &(i64, &str))| Word {
        start_ms: starts[i],
        dur_ms: starts.get(i + 1).map_or(500, |next| (next - starts[i]).max(80)),
        text: (*text).into(),
    };
    Some(words.iter().enumerate().map(word).collect())
}

/// NetEase's word-synced YRC: `[start,dur](ws,wd,0)word…`.
pub fn parse_yrc(yrc: &str) -> Option<Lyrics> {
    let mut lines = Vec::new();
    for raw in yrc.split('\n') {
        let t = trim(raw);
        let Some(m) = YRC_LINE.captures(t) else { continue };
        let (start, dur) = (long(group(&m, 1))?, long(group(&m, 2))?);
        let words = YRC_WORD
            .captures_iter(group(&m, 3))
            .filter(|w| !group(w, 3).is_empty())
            .map(|w| {
                Some(Word {
                    start_ms: long(group(&w, 1))?,
                    dur_ms: long(group(&w, 2))?.max(1),
                    text: group(&w, 3).into(),
                })
            })
            .collect::<Option<Vec<Word>>>()?;
        let text = text_of(&words);
        if !text.is_empty() {
            lines.push(Line::new(start, start + dur.max(1), text).with(words));
        }
    }
    lines.sort_by_key(|l| l.start_ms);
    Lyrics::of(lines, true)
}
