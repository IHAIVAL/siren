//! What the lyrics renderer draws, worked out from the lyrics without drawing: one list for the page and for the preview
//! over the plateau. Which line is sung at a time is looked up in that list by the screen, once a frame.

use crate::credit::credit_in_korean;
use crate::model::{sound, told};
use crate::song::norm;
use crate::{Backing, Line, Lyrics, TOGETHER, Word};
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
/// and its line break), or −1. [right]: on the right-hand side, the other singer's ([sides]). [behind]: the background
/// vocals under it. Places in a text are UTF-16 units.
#[derive(Clone, Debug, PartialEq)]
pub struct Shown {
    pub start_ms: i64,
    pub end_ms: i64,
    pub text: String,
    pub caption: Option<String>,
    pub credit: bool,
    pub spans: Vec<Span>,
    pub pron_from: i32,
    pub right: bool,
    pub behind: Option<Behind>,
}

/// A line's background vocals as drawn, their fields as [Shown]'s.
#[derive(Clone, Debug, PartialEq)]
pub struct Behind {
    pub start_ms: i64,
    pub end_ms: i64,
    pub text: String,
    pub caption: Option<String>,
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

/// Of the lines' singers' share this much on the right-hand side: the sides change places.
const NEARLY_ALL: f32 = 0.8;

/// Which of [voices] (the lines' [Line::voice], in order) are on the right-hand side: the first singer on the left, and the
/// side changes when another one goes on. What all sing together is on the left and changes nothing for the lines after
/// it; a line that does not say who sings it stays where the one before was. When nearly all lines would be on the right
/// (a guest sings the first one), the sides change places. One singer: none.
fn sides(voices: &[i32]) -> Vec<bool> {
    let (mut right, mut last) = (false, 0);
    let mut out: Vec<bool> = voices
        .iter()
        .map(|v| {
            if *v > 0 {
                right ^= last != 0 && last != *v;
                last = *v;
            }
            right && *v != TOGETHER
        })
        .collect();
    if out.iter().filter(|r| **r).count() as f32 >= out.len() as f32 * NEARLY_ALL {
        for (r, _) in out.iter_mut().zip(voices).filter(|(_, v)| **v != TOGETHER) {
            *r = !*r;
        }
    }
    out
}

/// The caption of a line: the translation first, then the pronunciation; and where that one begins. One that reads as the
/// translation does (ラララ, 라라라 twice) is not said again.
fn caption(trans: Option<&str>, pron: Option<&str>) -> (Option<String>, i32) {
    let pron = pron.filter(|p| trans.is_none_or(|t| norm(t) != norm(p)));
    let parts: Vec<&str> = trans.into_iter().chain(pron).collect();
    let pron_from = trans.filter(|_| pron.is_some()).map_or(-1, |t| len(t) as i32 + 1);
    ((!parts.is_empty()).then(|| parts.join("\n")), pron_from)
}

/// The lines to draw. The page keeps credit lines (dimmed, [Shown::credit]); the [preview] leaves them out and never shows
/// the pronunciation, and it knows neither the sides of a duet nor background vocals (user 12-23 "미리보기에선 하지 말자
/// 이거"). Blank lines go (their time is a break). [korean_credits]: the app speaks Korean, so the credit lines' labels do
/// too.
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
    let sung: Vec<i32> = src[first_lyric..]
        .iter()
        .filter(|(_, credit)| !credit)
        .map(|(x, _)| x.voice)
        .collect();
    let mut right = sides(&sung).into_iter();
    let with_pron = sing && !preview;
    let mut out = Vec::with_capacity(src.len());
    for (i, (line, own_credit)) in src.iter().enumerate() {
        let credit = *own_credit || i < first_lyric;
        if credit && preview {
            continue;
        }
        let right = !credit && right.next().unwrap_or(false) && !preview;
        let (caption, pron_from) = caption(
            told(&line.trans),
            sound(&line.pron, &line.pron_made).filter(|_| with_pron),
        );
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
            (line.start_ms, end, spans(line.sung(), &text, line.start_ms, end))
        };
        let behind = line.backing.as_ref().filter(|_| !credit && !preview);
        out.push(Shown {
            start_ms,
            end_ms,
            text,
            caption,
            credit,
            spans,
            pron_from,
            right,
            behind: behind.map(|b| b.shown(untimed, with_pron)),
        });
    }
    out
}

impl Backing {
    fn shown(&self, untimed: bool, with_pron: bool) -> Behind {
        let (start_ms, end_ms) = if untimed {
            (-1, -1)
        } else {
            (self.start_ms, self.end_ms.max(self.start_ms + 1))
        };
        let (caption, pron_from) = caption(
            told(&self.trans),
            sound(&self.pron, &self.pron_made).filter(|_| with_pron),
        );
        Behind {
            start_ms,
            end_ms,
            text: self.text.clone(),
            caption,
            spans: if untimed {
                Vec::new()
            } else {
                spans(&self.words, &self.text, start_ms, end_ms)
            },
            pron_from,
        }
    }
}

/// Word timing as character spans; without it the letters fill evenly, at most [LETTER_MS] each.
fn spans(words: &[Word], text: &str, start: i64, end: i64) -> Vec<Span> {
    let text_units = units(text);
    let whole = text_units.len();
    let mut at = 0;
    let mut out: Vec<Span> = words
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
    let span = (end - start).min((letters as i64 * LETTER_MS).max(800));
    vec![Span {
        to_char: whole as i32,
        start_ms: start,
        end_ms: start + span.max(1),
    }]
}
