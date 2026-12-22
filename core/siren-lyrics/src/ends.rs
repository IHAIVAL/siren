//! Where lines end.

use crate::{Line, Lyrics};
use siren_text::{is_hangul, is_space, trim};

/// How long a line takes to sing, from its text: 2–6.8 s.
pub fn vocal_ms(text: &str) -> i64 {
    let s = trim(text);
    if s.is_empty() {
        return 1_800;
    }
    let (mut cjk, mut other) = (0, 0);
    for c in s.chars().filter(|c| !is_space(*c)) {
        if is_hangul(c) || matches!(c, '\u{3040}'..='\u{30ff}' | '一'..='鿿') {
            cjk += 1;
        } else {
            other += c.len_utf16() as i64;
        }
    }
    (1_050 + cjk * 240 + other * 95).clamp(2_000, 6_800)
}

/// Line ends as shown (user 12-02 "가사+간주를 합쳐놔서 진도가 엄청 길어지는"): a last word far longer than the others is cut
/// to 3× their median (≥ 1.2 s); a line's own end far past its estimate ends at the estimate; blank / ♪ marker lines end
/// the line before them; an estimated end stops at the estimate when a long interlude follows. The rest of a gap shows
/// the interlude dots.
pub fn fit_ends(r: Lyrics, track_ms: i64) -> Lyrics {
    if !r.synced {
        return r;
    }
    let lines = finalize(r.lines.into_iter().map(fit).collect(), track_ms);
    Lyrics { lines, ..r }
}

fn fit(mut l: Line) -> Line {
    let est = vocal_ms(&l.text);
    if let Some(w) = l.words.as_mut().filter(|w| !w.is_empty()) {
        let (last, before) = w.split_last_mut().expect("a word");
        let cap = if before.is_empty() {
            (last.dur_ms > est + 3_000).then_some(est)
        } else {
            let mut durs: Vec<i64> = before.iter().map(|x| x.dur_ms).collect();
            durs.sort();
            Some((durs[durs.len() / 2] * 3).max(1_200)).filter(|cap| last.dur_ms > *cap.max(&2_500))
        };
        if let Some(cap) = cap {
            last.dur_ms = cap;
            if l.explicit_end {
                l.end_ms = l.end_ms.min(last.start_ms + cap);
            }
        }
    } else if l.explicit_end && l.end_ms - l.start_ms > est + 3_000 {
        l.end_ms = l.start_ms + est;
    }
    l
}

fn finalize(lines: Vec<Line>, track_ms: i64) -> Vec<Line> {
    let mut out: Vec<Line> = Vec::with_capacity(lines.len());
    for cur in lines {
        let blank = matches!(trim(&cur.text), "" | "♪" | "🎵" | "..." | "…");
        match out.last_mut().filter(|_| blank) {
            Some(prev) => {
                if !prev.explicit_end && cur.start_ms > prev.start_ms + 300 {
                    prev.end_ms = cur.start_ms;
                    prev.explicit_end = true;
                }
            }
            None => out.push(cur),
        }
    }
    let starts: Vec<i64> = out.iter().map(|l| l.start_ms).collect();
    for (i, cur) in out.iter_mut().enumerate() {
        let start = cur.start_ms;
        // (the last line's next is at -1, which only a line that starts before the song has after it)
        let next = Some(starts.get(i + 1).copied().unwrap_or(-1)).filter(|n| *n > start);
        if let Some(end) = cur.sung().last().map(|w| w.end_ms()).filter(|e| *e > start) {
            cur.end_ms = next.map_or(end, |n| end.min(n));
            cur.explicit_end = true;
        } else if cur.explicit_end && cur.end_ms > start {
            cur.end_ms = next.map_or(cur.end_ms, |n| cur.end_ms.min(n));
        } else {
            let est = vocal_ms(&cur.text);
            cur.end_ms = match next {
                Some(n) if n - start > est + 2_200 => start + est,
                Some(n) => n,
                None if track_ms > start => (start + est.max(4_800)).min(track_ms).max(start + 1_800),
                None => (start + est).max(start + 1_800),
            };
        }
    }
    out
}
