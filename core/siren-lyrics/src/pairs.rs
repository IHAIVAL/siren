//! Putting a page's lines on synced lyrics: by their text, whatever the line breaks.

use crate::hangul::to_hiragana;
use crate::model::{some, told};
use crate::page::{PageLine, has_letters, ordered};
use crate::song::{self, scripts};
use crate::{Backing, Line, Lyrics, Word};
use siren_text::number::round;
use siren_text::{find_units, has_hangul, is_letter_unit, is_space, take, trim, units};
use std::collections::HashMap;

/// A line's letters for finding it in the other text, in UTF-16 units: [song::norm], katakana read as hiragana (b87, user
/// 12-12 風神: a page may write Apple's "ジリジリ" as "じりじり"). One letter for one, so the places stay.
fn norm(s: &str) -> Vec<u16> {
    units(&song::norm(s).chars().map(to_hiragana).collect::<String>())
}

/// What [retime] does with a page's lines not found in the synced text.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Keep {
    /// None of them (a page whose lines are each a synced line's).
    None,
    /// All of them, between their neighbours (a page of the song's lyrics alone).
    All,
    /// Only those between found lines (a pairs page such as yure.me: its head and foot are other text).
    Between,
    /// As [Keep::Between], and only lines in kana or kanji (a blog: other text can sit between the lyrics too).
    BetweenLyric,
}

/// The share of the way to the next line a line without an end of its own is taken to be sung (M2).
const SPAN_SHARE: f64 = 0.85;

/// At most this many lines not found in a row are kept between found ones.
const BETWEEN_RUN: usize = 2;

/// Above this many cells (synced characters × page characters) the old search ([greedy]) is used.
const ALIGN_CELLS: u64 = 4_000_000;

/// At most this many synced lines become one shown line under one page line (TR1) ...
const MERGE_MAX: usize = 3;
/// ... sung at most this far apart, ms ...
const MERGE_GAP_MS: i64 = 1_500;
/// ... and at most this many letters in all (without spaces and marks).
const MERGE_CHARS: usize = 40;

/// The lyrics with a page's lines, if enough of the page was found in them (another version or page otherwise), and what
/// was done, one short text for the self test's lyrics row (b105, user 12-13 NEO JAPAN "여기 누락": the list ended at
/// ディストピア, NetEase's lines with a Naver blog's translations; one device report tells whether the synced source's own
/// lines stop there or the page's lines were left out).
#[derive(Clone, Debug, Default)]
pub struct Laid {
    pub lyrics: Option<Lyrics>,
    pub log: Option<String>,
}

/// Where a page line stands in the synced text, from its start to its end.
type Place = Option<(usize, usize)>;

/// Synced lyrics and a page, both end to end without spaces and punctuation, and where each page line was found.
struct Found {
    /// Where each synced line starts in the text, and the text's end.
    start: Vec<usize>,
    /// The synced characters a page line was found on.
    covered: Vec<bool>,
    /// The page lines' lengths.
    len: Vec<usize>,
    at: Vec<Place>,
}

impl Found {
    /// None when there is nothing to look in, or too little to look for.
    fn new(r: &Lyrics, pairs: &[PageLine]) -> Option<Found> {
        if !r.synced || pairs.len() < 3 {
            return None;
        }
        let mut s = Vec::new();
        let mut start = vec![0];
        for l in &r.lines {
            s.extend(norm(&l.text));
            start.push(s.len());
        }
        if s.is_empty() {
            return None;
        }
        let norms: Vec<Vec<u16>> = pairs.iter().map(|p| norm(&p.orig)).collect();
        // (0.0.9 feedback, 花占い / CHAINSAW BLOOD: "싱크랑 줄바꿈이 다른건데") where each page line is in the synced text: by one
        // alignment of both texts end to end, so a line written a little differently or split elsewhere is still found, and
        // a line found too far ahead (a later chorus) no longer leaves the lines before it unfound
        let at = align(&s, &norms).unwrap_or_else(|| greedy(&s, &norms));
        let mut covered = vec![false; s.len()];
        at.iter()
            .flatten()
            .for_each(|(from, to)| covered[*from..*to].fill(true));
        Some(Found {
            start,
            covered,
            len: norms.iter().map(Vec::len).collect(),
            at,
        })
    }

    fn lines(&self) -> usize {
        self.at.iter().flatten().count()
    }

    fn chars(&self) -> usize {
        self.at
            .iter()
            .zip(&self.len)
            .filter(|(at, _)| at.is_some())
            .map(|(_, n)| n)
            .sum()
    }

    fn page_chars(&self) -> usize {
        self.len.iter().sum()
    }

    fn covered(&self) -> usize {
        self.covered.iter().filter(|c| **c).count()
    }

    /// Half of the page was found.
    fn page_enough(&self) -> bool {
        self.chars() * 2 >= self.page_chars()
    }

    /// (a page with more than the synced lyrics, a full version over a short one: most of the synced text found is enough,
    /// and the page's lines not found are left out, never sung)
    fn enough(&self) -> bool {
        self.lines() >= 3 && (self.page_enough() || self.covered() * 10 >= self.covered.len() * 6)
    }

    /// The length of synced line [k] in the text.
    fn line_len(&self, k: usize) -> usize {
        self.start[k + 1] - self.start[k]
    }

    /// The synced line the character at [c] is in.
    fn line_of(&self, c: usize) -> usize {
        let ns = self.start.len() - 1;
        self.start[1..ns].iter().take_while(|s| **s <= c).count()
    }

    /// Page lines not found, in runs with a found line before and after: from, to.
    fn runs_between(&self) -> Vec<(usize, usize)> {
        let found: Vec<usize> = (0..self.at.len()).filter(|j| self.at[*j].is_some()).collect();
        found
            .windows(2)
            .filter(|w| w[1] - w[0] > 1)
            .map(|w| (w[0] + 1, w[1]))
            .collect()
    }
}

/// The page's own lines, translations and pronunciations on the synced lyrics' times, whatever the line breaks (user
/// 12-01): both texts end to end without spaces and punctuation, each page line found in order, its time where it starts
/// (inside a synced line, by the characters before it). Lines not found go between their neighbours, as [keep] says.
/// Synced lines the page has no text for stay.
pub fn retime(r: &Lyrics, pairs: &[PageLine], want_ko: bool, keep: Keep) -> Laid {
    let Some(f) = Found::new(r, pairs) else {
        return Laid::default();
    };
    let source = if r.source.is_empty() { "?" } else { &r.source };
    let (ns, np) = (r.lines.len(), pairs.len());
    if !f.enough() {
        // (b106: a page that did not fit is told too, how far it got)
        let log = format!(
            "retime {source}: synced {ns} lines, page {np} lines, found {} (page chars {}/{}, synced chars covered {}/{}) → not laid on",
            f.lines(),
            f.chars(),
            f.page_chars(),
            f.covered(),
            f.covered.len()
        );
        return Laid {
            lyrics: None,
            log: Some(log),
        };
    }
    let mut kept = vec![keep == Keep::All && f.page_enough(); np];
    // (0.0.15 frame report 4, 裸の勇者 on yure.me: 「力が伴う」 is not in the synced text and was dropped. A line not found
    // between found ones, at most [BETWEEN_RUN] in a row, is the song's own; the head and the foot not found are the
    // page's other text, left out)
    if matches!(keep, Keep::Between | Keep::BetweenLyric) {
        for (from, to) in f
            .runs_between()
            .into_iter()
            .filter(|(from, to)| to - from <= BETWEEN_RUN)
        {
            (from..to).for_each(|x| kept[x] = keep == Keep::Between || scripts(&pairs[x].orig) & 2 != 0);
        }
    }
    let times = times(r, &f);
    let ko = |p: &PageLine| if want_ko { p.ko.clone() } else { None };
    let mut out = Vec::new();
    let mut dropped = Vec::new();
    // who sings the synced line a page line starts in; one that was not found, the line before it
    let mut voice = 0;
    for (q, p) in pairs.iter().enumerate() {
        if f.at[q].is_none() && !kept[q] {
            dropped.push(q);
            continue;
        }
        if let Some((at, _)) = f.at[q] {
            voice = r.lines[f.line_of(at)].voice;
        }
        // a page line that is exactly one synced line keeps its word timing and end
        let same = f.at[q]
            .and_then(|(at, _)| (0..ns).find(|k| f.start[*k] == at && f.line_len(*k) == f.len[q]))
            .map(|k| &r.lines[k]);
        out.push(match same {
            Some(l) => Line {
                words: l.words.clone(),
                trans: ko(p),
                pron: p.pron.clone().or_else(|| l.pron.clone()),
                voice,
                backing: l.backing.clone(),
                ..Line::new(l.start_ms, if l.explicit_end { l.end_ms } else { 0 }, p.orig.as_str())
            },
            None => Line {
                trans: ko(p),
                pron: p.pron.clone(),
                voice,
                ..Line::new(times[q], 0, p.orig.as_str())
            },
        });
    }
    // synced lines with no page text over them stay (with a translation from the page's lines when they match)
    let bare = |k: &usize| {
        let c = f.covered[f.start[*k]..f.start[*k + 1]].iter().filter(|c| **c).count();
        f.line_len(*k) >= 2 && c * 10 < f.line_len(*k) * 3
    };
    let mut rest: Vec<Line> = (0..ns).filter(bare).map(|k| r.lines[k].clone()).collect();
    let bare_lines = rest.len();
    if !rest.is_empty() && want_ko {
        rest = apply(
            Lyrics {
                lines: rest,
                ..with_no_lines(r)
            },
            pairs,
        )
        .0
        .lines;
    }
    out.extend(rest);
    out.sort_by_key(|l| l.start_ms);
    for i in 1..out.len() {
        out[i].start_ms = out[i].start_ms.max(out[i - 1].start_ms + 1);
    }
    let line = |l: &Line| format!("{}ms {}", l.start_ms, take(&l.text, 40));
    let last = |l: &[Line]| {
        l[l.len().saturating_sub(3)..]
            .iter()
            .map(line)
            .collect::<Vec<_>>()
            .join(" | ")
    };
    let left_out: Vec<String> = dropped
        .iter()
        .take(12)
        .map(|q| format!("#{q} {}", take(&pairs[*q].orig, 30)))
        .collect();
    let log = format!(
        "retime {source}: synced {ns} lines, last {}\n  page {np} lines, found {}, last {}\n  page lines left out {}{}\n  \
         synced lines kept without page text {bare_lines}; result {} lines, last {}",
        last(&r.lines),
        f.lines(),
        pairs[np - 3..]
            .iter()
            .map(|p| take(&p.orig, 40))
            .collect::<Vec<_>>()
            .join(" | "),
        dropped.len(),
        if left_out.is_empty() {
            String::new()
        } else {
            format!(": {}", left_out.join(" | "))
        },
        out.len(),
        last(&out)
    );
    Laid {
        lyrics: Some(Lyrics {
            lines: out,
            ..with_no_lines(r)
        }),
        log: Some(log),
    }
}

fn with_no_lines(r: &Lyrics) -> Lyrics {
    Lyrics {
        lines: Vec::new(),
        source: r.source.clone(),
        page: r.page.clone(),
        trans_by: r.trans_by.clone(),
        ..*r
    }
}

/// When each page line is sung: a found one by its place in its synced line, the others evenly between their neighbours.
fn times(r: &Lyrics, f: &Found) -> Vec<i64> {
    let ns = r.lines.len();
    let mut t: Vec<i64> =
        f.at.iter()
            .map(|at| {
                let Some((at, _)) = *at else { return -1 };
                let k = f.line_of(at);
                // (2.0.0 b68 M2: inside the line's own span, not up to the next line's start: a line sung 4 s with 2 s of rest
                // after it lit its second half a beat late. The span: its end when the lyrics give one, else [SPAN_SHARE] of
                // the way to the next line, the shorter)
                let l = &r.lines[k];
                let t0 = l.start_ms;
                let next = if k + 1 < ns {
                    r.lines[k + 1].start_ms
                } else {
                    t0 + 4_000
                };
                let mut t1 = t0 + round((next - t0) as f64 * SPAN_SHARE);
                if l.explicit_end && l.end_ms > t0 {
                    t1 = t1.min(l.end_ms);
                }
                t0 + round((at - f.start[k]) as f64 / f.line_len(k).max(1) as f64 * (t1 - t0).max(0) as f64)
            })
            .collect();
    let mut j = 0;
    while j < t.len() {
        if t[j] >= 0 {
            j += 1;
            continue;
        }
        let b = (j + 1..t.len()).find(|b| t[*b] >= 0).unwrap_or(t.len());
        let ta = if j > 0 { t[j - 1] } else { r.lines[0].start_ms };
        let tb = t.get(b).copied().unwrap_or(ta + 4_000 * (b - j) as i64);
        // (counted from the line before the first of them)
        let steps = (b - j + 1) as i64;
        (j..b).for_each(|x| t[x] = ta + (tb - ta) * (x - j + 1) as i64 / steps);
        j = b;
    }
    t
}

/// A page's lines on synced lyrics, the one way every source does it (2.0.0 b68 M1, user 12-08 01:00 "앱뮤 … 싱크 한박자씩
/// 느린거 같은데"): word-synced lyrics (Apple's TTML, another source's word timing) keep their own lines, words and times,
/// and only the page's translations and pronunciations are laid on them ([overlay]); line-synced lyrics take the page's
/// lines ([retime]).
pub fn lay(r: &Lyrics, pairs: &[PageLine], want_ko: bool, keep: Keep) -> Laid {
    let p = ordered(pairs);
    let laid = if r.word_synced() {
        Laid {
            lyrics: overlay(r, &p, want_ko),
            log: None,
        }
    } else {
        retime(r, &p, want_ko, keep)
    };
    Laid {
        lyrics: laid.lyrics.map(repeats),
        ..laid
    }
}

/// A sung line the page gave nothing for takes what the same line has elsewhere in the song (b84, user 12-12 "괴꽃 막줄은
/// 아직도 번역 안붙음": the last "すぎてく日々には鈍感な君へ" bare while the same words earlier had theirs). Only lines with the
/// very same text ([norm], at least 4 letters).
pub fn repeats(mut r: Lyrics) -> Lyrics {
    let mut known: HashMap<Vec<u16>, (Option<String>, Option<String>)> = HashMap::new();
    for l in r.lines.iter().filter(|l| some(&l.trans).is_some()) {
        let n = norm(&l.text);
        if n.len() >= 4 {
            known.entry(n).or_insert_with(|| (l.trans.clone(), l.pron.clone()));
        }
    }
    if known.is_empty() {
        return r;
    }
    for l in r.lines.iter_mut().filter(|l| some(&l.trans).is_none() && !l.credit()) {
        if let Some((trans, pron)) = known.get(&norm(&l.text)) {
            l.trans = trans.clone();
            l.pron = l.pron.take().or_else(|| pron.clone());
        }
    }
    r
}

/// The page's translations and pronunciations on the synced lines, whatever the line breaks, the lines left as they are
/// (M1): each page line found in the synced text ([align], as [retime]) goes on the synced line it starts in; several
/// page lines in one synced line are joined. A page line over several synced lines (2.5.0 round TR1, 怪獣の花唄:
/// "思い出すのは" + "君の歌" one line on the page, "君の歌" shown with no translation) makes them one shown line when it can
/// ([MERGE_MAX] lines at most, [MERGE_GAP_MS] apart at most, [MERGE_CHARS] in all, no other page line starting in them);
/// otherwise each of them shows its translation. Synced lines no page line reaches keep their own. None when too little
/// of the page is found (as [retime]).
pub fn overlay(r: &Lyrics, pairs: &[PageLine], want_ko: bool) -> Option<Lyrics> {
    let f = Found::new(r, pairs).filter(Found::enough)?;
    let ns = r.lines.len();
    // (b84, replica: "彼の目に宿る I はtrue" showed again on "true “That's the replica.”") a later synced line counts as the
    // page line's only when what is left of the page line's letters after the lines before fills half of it (the
    // alignment's end may reach far into a line for a few letters)
    let reach = |j: usize, at: usize, k: usize, z: usize| {
        let mut left = f.len[j] as i64 - (f.start[k + 1] - at) as i64;
        let mut end = k;
        for x in k + 1..=z {
            let n = f.line_len(x) as i64;
            if n > 0 && left.min(n) * 2 < n {
                break;
            }
            end = x;
            left -= n;
        }
        end
    };
    // the synced lines each found page line is over: its first and last
    let over: Vec<Option<(usize, usize)>> =
        f.at.iter()
            .enumerate()
            .map(|(j, at)| {
                at.map(|(at, end)| {
                    let k = f.line_of(at);
                    (k, reach(j, at, k, f.line_of(at.max(end.saturating_sub(1)))))
                })
            })
            .collect();
    let mut on: Vec<Vec<&PageLine>> = vec![Vec::new(); ns];
    for (p, (k, _)) in pairs.iter().zip(&over).filter_map(|(p, o)| Some((p, (*o)?))) {
        on[k].push(p);
    }
    // (TR1) the synced lines a page line runs over after its first: one shown line with the first, or its translation
    let mut merged_into: Vec<Option<usize>> = vec![None; ns];
    let mut borrowed: Vec<Option<&PageLine>> = vec![None; ns];
    for (p, (k0, k1)) in pairs
        .iter()
        .zip(&over)
        .filter_map(|(p, o)| Some((p, (*o)?)))
        .filter(|(_, (k0, k1))| k1 > k0)
    {
        let one = k1 - k0 < MERGE_MAX
            && f.start[k1 + 1] - f.start[k0] <= MERGE_CHARS
            && (k0 + 1..=k1).all(|k| on[k].is_empty() && merged_into[k].is_none())
            && merged_into[k0].is_none()
            && (k0..k1).all(|k| r.lines[k + 1].voice == r.lines[k].voice)
            && (k0..k1).all(|k| r.lines[k + 1].start_ms - end_of(&r.lines[k]) <= MERGE_GAP_MS);
        for k in k0 + 1..=k1 {
            if one {
                merged_into[k] = Some(k0);
            } else if on[k].is_empty() && borrowed[k].is_none() {
                borrowed[k] = Some(p);
            }
        }
    }
    // (b87, user 12-12 風神: "ジリジリ", "トクトク" bare between translated neighbours) page lines not found between two found
    // ones (written otherwise: "ドクドク", another kanji) go, in order, on the synced lines between them that nothing
    // reached, when there are as many of each ([BETWEEN_RUN] at most)
    for (from, to) in f.runs_between() {
        let (Some((_, before)), Some((after, _))) = (over[from - 1], over[to]) else {
            continue;
        };
        let miss: Vec<&PageLine> = pairs[from..to]
            .iter()
            .filter(|p| some(&p.ko).is_some() || some(&p.pron).is_some())
            .collect();
        let is_free = |k: &usize| {
            on[*k].is_empty()
                && merged_into[*k].is_none()
                && borrowed[*k].is_none()
                && !r.lines[*k].credit()
                && has_letters(&r.lines[*k].text)
        };
        let free: Vec<usize> = (before + 1..after).filter(is_free).collect();
        if miss.len() == free.len() && miss.len() <= BETWEEN_RUN {
            free.into_iter().zip(miss).for_each(|(k, p)| borrowed[k] = Some(p));
        }
    }
    let mut lines = Vec::with_capacity(ns);
    for k in (0..ns).filter(|k| merged_into[*k].is_none()) {
        let tail = (k + 1..ns).take_while(|x| merged_into[*x] == Some(k)).count();
        let mut l = if tail > 0 {
            joined(&r.lines[k..=k + tail])
        } else {
            r.lines[k].clone()
        };
        let ko: Vec<&str> = on[k].iter().filter_map(|p| some(&p.ko)).collect();
        let trans = if ko.is_empty() {
            borrowed[k].and_then(|p| some(&p.ko)).map(String::from)
        } else {
            Some(ko.join(" "))
        };
        let pron = Some(&on[k])
            .filter(|o| !o.is_empty())
            .and_then(|o| o.iter().map(|p| some(&p.pron)).collect::<Option<Vec<_>>>());
        let pron = pron
            .map(|p| p.join(" "))
            .or_else(|| borrowed[k].and_then(|p| some(&p.pron)).map(String::from));
        if want_ko && trans.is_some() {
            l.trans = trans;
        }
        if pron.is_some() {
            l.pron = pron;
        }
        lines.push(l);
    }
    Some(Lyrics {
        lines,
        ..with_no_lines(r)
    })
}

/// Where a synced line's singing ends: its own end, its last word's, or its start.
fn end_of(l: &Line) -> i64 {
    if l.explicit_end {
        l.end_ms
    } else {
        l.sung().last().map_or(l.start_ms, Word::end_ms)
    }
}

/// Synced lines as one (TR1): the first's start, the texts and words in a row with a space between, the last's end.
fn joined(ls: &[Line]) -> Line {
    let (first, last) = (&ls[0], &ls[ls.len() - 1]);
    let words = ls.iter().all(|l| !l.sung().is_empty()).then(|| {
        let mut out = Vec::new();
        for (i, l) in ls.iter().enumerate() {
            out.extend_from_slice(l.sung());
            if let Some(w) = out.last_mut().filter(|_| i + 1 < ls.len()) {
                w.text = format!("{} ", w.text.trim_end_matches(is_space));
            }
        }
        out
    });
    let all = |of: fn(&Line) -> &Option<String>| {
        let t = ls.iter().filter_map(|l| told(of(l))).collect::<Vec<_>>().join(" ");
        (!t.is_empty()).then_some(t)
    };
    Line {
        start_ms: first.start_ms,
        end_ms: if last.explicit_end { last.end_ms } else { 0 },
        text: ls.iter().map(|l| trim(&l.text)).collect::<Vec<_>>().join(" "),
        words,
        trans: all(|l| &l.trans),
        pron: all(|l| &l.pron),
        pron_made: None, // (some of its lines may have none: it is made for the whole)
        explicit_end: last.explicit_end,
        note: first.note,
        voice: first.voice,
        backing: ls.iter().filter_map(|l| l.backing.clone()).reduce(Backing::and),
    }
}

/// Each page line's place in the synced text [s]: the longest common subsequence of both texts, then a line is there when
/// most of its characters are matched close together (60 %, its matched part at most twice as long as the line). None
/// when the texts are too long for it.
fn align(s: &[u16], norms: &[Vec<u16>]) -> Option<Vec<Place>> {
    let p = norms.concat();
    let (n, m) = (s.len(), p.len());
    if n == 0 || m == 0 || n as u64 * m as u64 > ALIGN_CELLS {
        return None;
    }
    // lengths row by row, the way back as one byte a cell
    const BOTH: u8 = 0;
    const UP: u8 = 1;
    const LEFT: u8 = 2;
    let mut way = vec![BOTH; n * m];
    let (mut prev, mut cur) = (vec![0u32; m + 1], vec![0u32; m + 1]);
    for (c, row) in s.iter().zip(way.chunks_exact_mut(m)) {
        for (j, w) in row.iter_mut().enumerate() {
            (cur[j + 1], *w) = if *c == p[j] {
                (prev[j] + 1, BOTH)
            } else if prev[j + 1] >= cur[j] {
                (prev[j + 1], UP)
            } else {
                (cur[j], LEFT)
            };
        }
        std::mem::swap(&mut prev, &mut cur);
    }
    let mut to: Vec<Option<usize>> = vec![None; m];
    let (mut i, mut j) = (n, m);
    while i > 0 && j > 0 {
        match way[(i - 1) * m + j - 1] {
            BOTH => {
                i -= 1;
                j -= 1;
                to[j] = Some(i);
            }
            UP => i -= 1,
            _ => j -= 1,
        }
    }
    let (mut from, mut last) = (0, 0);
    let place = |line: &Vec<u16>| {
        let l = line.len();
        let hits: Vec<(usize, usize)> = to[from..from + l]
            .iter()
            .enumerate()
            .filter_map(|(x, y)| Some((x, (*y)?)))
            .collect();
        from += l;
        let (&(first_x, first), &(last_x, end)) = (hits.first()?, hits.last()?);
        if l < 2 || hits.len() * 10 < l * 6 || end + 1 - first > l * 2 {
            return None;
        }
        // the line's unmatched ends (a word written otherwise) taken as the synced characters beside it
        let at = last.max(first.saturating_sub(first_x));
        last = (at + 1).max(end + 1 + (l - 1 - last_x)).min(n);
        Some((at, last))
    };
    Some(norms.iter().map(place).collect())
}

/// The old search: each page line by its text from where the one before ended.
fn greedy(s: &[u16], norms: &[Vec<u16>]) -> Vec<Place> {
    let mut cursor = 0;
    let place = |n: &Vec<u16>| {
        if n.len() < 2 {
            return None;
        }
        let window = s.len().min(cursor + n.len() * 3 + 60);
        // far ahead (the synced lyrics repeat a part the page leaves out) only for a line long enough to be sure
        let at = find_units(s, n, cursor)
            .filter(|p| *p <= window || n.len() >= 6)
            .or_else(|| {
                // a small difference in writing: the start of the line, then its end
                let k = n.len().min(6);
                find_units(s, &n[..k], cursor).filter(|q| *q <= window).or_else(|| {
                    let end = find_units(s, &n[n.len() - k..], cursor).filter(|e| *e <= window + n.len())?;
                    Some(cursor.max(end.saturating_sub(n.len() - k)))
                })
            })?;
        cursor = s.len().min(at + n.len());
        Some((at, cursor))
    };
    norms.iter().map(place).collect()
}

/// The page's translations put on the synced lines they match (a line may be two or three page lines in a row), and how
/// many lines were.
pub fn apply(mut r: Lyrics, pairs: &[PageLine]) -> (Lyrics, usize) {
    if pairs.is_empty() {
        return (r, 0);
    }
    let pairs = ordered(pairs);
    let norms: Vec<Vec<u16>> = pairs.iter().map(|p| norm(&p.orig)).collect();
    let (mut matched, mut cursor) = (0, 0);
    for l in r.lines.iter_mut().filter(|l| !has_hangul(&l.text)) {
        let line = norm(&l.text);
        if line.len() < 2 {
            continue;
        }
        let mut best = (0.0f32, 0..0);
        for i in (0..pairs.len()).filter(|i| norms[*i].len() >= 2) {
            let mut text = Vec::new();
            for end in i + 1..=pairs.len().min(i + 3) {
                text.extend_from_slice(&norms[end - 1]);
                if end > i + 1 && text.len() > line.len() + 2 {
                    break;
                }
                let mut score = alike(&line, &text);
                // sequential lines a little first, so repeated choruses line up
                if (cursor..=cursor + 6).contains(&i) {
                    score += 0.08;
                }
                if score > best.0 {
                    best = (score, i..end);
                }
            }
        }
        let (score, range) = best;
        if score < 0.65 {
            continue;
        }
        cursor = range.end;
        matched += 1;
        let part = &pairs[range];
        let trans = part.iter().filter_map(|p| some(&p.ko)).collect::<Vec<_>>().join(" ");
        if !trans.is_empty() {
            l.trans = Some(trans);
        }
        // the page's own pronunciation over the app's (user 12-01)
        if let Some(pron) = part.iter().map(|p| some(&p.pron)).collect::<Option<Vec<_>>>() {
            l.pron = Some(pron.join(" "));
        }
    }
    (repeats(r), matched)
}

pub fn similarity(a: &str, b: &str) -> f32 {
    alike(&units(a), &units(b))
}

fn alike(a: &[u16], b: &[u16]) -> f32 {
    if a == b {
        return 1.0;
    }
    let (short, long) = if a.len() <= b.len() { (a, b) } else { (b, a) };
    if short.len() >= 4 && find_units(long, short, 0).is_some() {
        return short.len() as f32 / long.len() as f32;
    }
    if short.len() < 2 {
        return 0.0;
    }
    let mut have: HashMap<&[u16], i32> = HashMap::new();
    a.windows(2).for_each(|w| *have.entry(w).or_default() += 1);
    let mut common = 0;
    for w in b.windows(2) {
        if let Some(n) = have.get_mut(w).filter(|n| **n > 0) {
            *n -= 1;
            common += 1;
        }
    }
    2.0 * common as f32 / (a.len() - 1 + b.len() - 1) as f32
}

// ---- a page's Korean lines, taken or not

/// The share of the lines wanting a Korean line (sung, with letters, not Korean already) that have one.
pub fn share(r: &Lyrics) -> f32 {
    let want = r
        .lines
        .iter()
        .filter(|l| l.text.chars().any(is_letter_unit) && !has_hangul(&l.text) && !l.credit());
    let (mut all, mut have) = (0, 0);
    for l in want {
        all += 1;
        have += told(&l.trans).is_some() as i32;
    }
    if all == 0 { 1.0 } else { have as f32 / all as f32 }
}

/// The pairs' Korean lines on [base] by their text, when a quarter of the lines (at least 2) match; None otherwise
/// (another song or version).
pub fn enough(base: &Lyrics, pairs: &[PageLine]) -> Option<Lyrics> {
    if base.lines.is_empty() || pairs.is_empty() {
        return None;
    }
    let (r, n) = apply(base.clone(), pairs);
    (n >= (base.lines.len().min(pairs.len()) / 4).max(2)).then_some(r)
}
