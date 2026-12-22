//! Korean lines that come with the lyrics (never machine translation).

use crate::model::some;
use crate::song::scripts;
use crate::{Line, Lyrics};
use siren_text::{has_hangul, is_hangul, is_letter_unit};

/// A song not in Korean (few Hangul letters): its translation is worth looking for.
pub fn needs_korean(r: &Lyrics) -> bool {
    let letters = || {
        r.lines
            .iter()
            .flat_map(|l| l.text.chars())
            .filter(|c| is_letter_unit(*c))
    };
    let all = letters().count();
    all >= 12 && letters().filter(|c| is_hangul(*c)).count() as f32 / (all as f32) < 0.15
}

/// Dual-language LRC: a line and its Korean line at the same time (≤ 150 ms) become one line with [Line::trans].
pub fn merge_dual_korean(r: Lyrics) -> Lyrics {
    if !r.synced {
        return r;
    }
    let mut out = Vec::with_capacity(r.lines.len());
    let mut rest = r.lines.into_iter().peekable();
    while let Some(a) = rest.next() {
        let ko = has_hangul(&a.text);
        let pair = rest.next_if(|b| (b.start_ms - a.start_ms).abs() <= 150 && has_hangul(&b.text) != ko);
        out.push(match pair {
            None => a,
            Some(b) if ko => Line {
                trans: Some(a.text),
                ..b
            },
            Some(b) => Line {
                trans: Some(b.text),
                ..a
            },
        });
    }
    Lyrics { lines: out, ..r }
}

/// A provider's separate translation track put under the nearest line (< 600 ms).
pub fn merge_translation(mut r: Lyrics, trans: &Lyrics) -> Lyrics {
    for l in &mut r.lines {
        let off = |t: &&Line| (t.start_ms - l.start_ms).abs();
        if let Some(best) = trans
            .lines
            .iter()
            .min_by_key(off)
            .filter(|b| off(b) < 600 && !b.text.is_empty() && b.text != l.text)
        {
            l.trans = Some(best.text.clone());
        }
    }
    r
}

/// A foreign song's synced lyrics with Korean lines in the originals' places (user 12-02, "Cry Baby"): taken only when no
/// provider has others.
pub fn mixed_korean(r: &Lyrics) -> bool {
    let (mut cjk, mut latin, mut korean) = (0, 0, 0);
    for l in &r.lines {
        let m = scripts(&l.text);
        if m & 2 != 0 {
            cjk += 1;
        } else if m & 9 != 0 {
            latin += 1;
        } else if m & 4 != 0 && some(&l.trans).is_none() {
            korean += 1;
        }
    }
    let n = r.lines.len();
    n > 0 && (cjk * 2 >= n || (cjk + latin) * 10 >= n * 8) && korean >= 2 && korean * 10 >= n
}
