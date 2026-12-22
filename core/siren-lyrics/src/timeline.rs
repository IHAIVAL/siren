//! What the lyrics renderer draws, worked out from the lyrics without drawing: one list for the page and for the preview
//! over the plateau. Which line is sung at a time is looked up in that list by the screen, once a frame.

use crate::credit::credit_in_korean;
use crate::model::told;
use crate::{Line, Lyrics};
use regex::Regex;
use siren_text::{DOT, END, find_units, is_blank, is_space, len, re, trim, units};
use std::sync::LazyLock;

/// Letters fill at most this slowly when the lyrics have no word timing.
const LETTER_MS: i64 = 450;

static TAG_LINE: LazyLock<Regex> = LazyLock::new(|| {
    re(&format!(
        r"(?i)(?:\bver\.|\bversion\b|\bM/?V\b|music video|\bTV size\b|\bfull size\b|^\s*[(\[【]{DOT}*[)\]】]\s*{END})"
    ))
});

/// A line as drawn. [caption]: the translation first, then the pronunciation with Sing on (never in the preview);
/// [credit]: a credit or leading tag line, dimmed and never the sung one (no time span). [spans]: where each timed piece
/// of [text] ends and when it is sung. [pron_from]: where the pronunciation begins in [caption] (after the translation
/// and its line break), or −1. Places in a text are UTF-16 units.
#[derive(Clone, Debug, PartialEq)]
pub struct Shown {
    pub start_ms: i64,
    pub end_ms: i64,
    pub text: String,
    pub caption: Option<String>,
    pub credit: bool,
    pub spans: Vec<Span>,
    pub pron_from: i32,
}

/// Characters up to [to_char] fill from [start_ms] to [end_ms].
#[derive(Clone, Debug, PartialEq)]
pub struct Span {
    pub to_char: i32,
    pub start_ms: i64,
    pub end_ms: i64,
}

/// A tag before the first lyric ("Anime ver. MV", "(TV size)"), not a lyric.
pub fn is_tag_line(t: &str) -> bool {
    TAG_LINE.is_match(t)
}

/// The lines to draw. The page keeps credit lines (dimmed, [Shown::credit]); the [preview] leaves them out and never shows
/// the pronunciation. Blank lines go (their time is a break). [korean_credits]: the app speaks Korean, so the credit
/// lines' labels do too.
pub fn shown(l: &Lyrics, sing: bool, preview: bool, korean_credits: bool) -> Vec<Shown> {
    let src: Vec<(&Line, bool)> = l
        .lines
        .iter()
        .filter(|x| !is_blank(&x.text) && trim(&x.text) != "♪")
        .map(|x| (x, x.credit()))
        .collect();
    let first_lyric = src
        .iter()
        .position(|(x, credit)| !credit && !is_tag_line(&x.text))
        .unwrap_or(src.len());
    let mut out = Vec::with_capacity(src.len());
    for (i, (line, own_credit)) in src.iter().enumerate() {
        let credit = *own_credit || i < first_lyric;
        if credit && preview {
            continue;
        }
        let trans = told(&line.trans);
        let pron = told(&line.pron).filter(|_| sing && !preview);
        let caption: Vec<&str> = trans.into_iter().chain(pron).collect();
        let text = trim(&line.text);
        let text = if korean_credits && *own_credit {
            credit_in_korean(text)
        } else {
            text.into()
        };
        let untimed = !l.synced || line.start_ms < 0;
        let (start_ms, end_ms, spans) = if untimed {
            (-1, -1, Vec::new())
        } else if credit {
            (line.start_ms, line.start_ms, Vec::new())
        } else {
            let end = if line.end_ms > line.start_ms {
                line.end_ms
            } else {
                let next = src[i + 1..].iter().map(|(x, _)| x.start_ms).find(|s| *s >= 0);
                next.filter(|n| *n > line.start_ms).unwrap_or(line.start_ms + 4_000)
            };
            (line.start_ms, end, spans(line, &text, end))
        };
        out.push(Shown {
            start_ms,
            end_ms,
            text,
            caption: (!caption.is_empty()).then(|| caption.join("\n")),
            credit,
            spans,
            pron_from: trans.filter(|_| pron.is_some()).map_or(-1, |t| len(t) as i32 + 1),
        });
    }
    out
}

/// Word timing as character spans; without it the letters fill evenly, at most [LETTER_MS] each.
fn spans(line: &Line, text: &str, end: i64) -> Vec<Span> {
    let text_units = units(text);
    let whole = text_units.len();
    let mut at = 0;
    let mut out: Vec<Span> = line
        .sung()
        .iter()
        .map(|w| {
            // the word's letters in the line's text, from where the last one ended
            let t = units(trim(&w.text));
            let found = if t.is_empty() {
                None
            } else {
                find_units(&text_units, &t, at)
            };
            at = found.map_or_else(|| (at + len(&w.text)).min(whole), |f| f + t.len());
            Span {
                to_char: at as i32,
                start_ms: w.start_ms,
                end_ms: w.end_ms(),
            }
        })
        .collect();
    if let Some(last) = out.last_mut() {
        last.to_char = whole as i32;
        return out;
    }
    let letters: usize = text.chars().filter(|c| !is_space(*c)).map(char::len_utf16).sum();
    if letters == 0 {
        return out;
    }
    let span = (end - line.start_ms).min((letters as i64 * LETTER_MS).max(800));
    vec![Span {
        to_char: whole as i32,
        start_ms: line.start_ms,
        end_ms: line.start_ms + span.max(1),
    }]
}
