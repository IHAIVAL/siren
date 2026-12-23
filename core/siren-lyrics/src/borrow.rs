//! Borrowed timing (user 12-01 "같은 노래인데 라이브 버전이면 시작부만 맞추면 엥간한건 맞고든"): synced lyrics of another version
//! of the song (another length) are shown timed for this recording, not as they are:
//!  - the first sung line is moved to where this recording's singing is guessed to start ([guess_start_ms]: half the extra
//!    length later, user 12-02 "/2로", at most [GUESS_MAX_MS]) or, once the user said so while listening ("가사 여기서
//!    시작"), to where it really starts;
//!  - the lines after it keep the other version's spacing, scaled by the ratio of the two lengths only for sped-up /
//!    slowed / nightcore versions ([is_speed_version]); other versions by the ratio of the two tempos when both are known
//!    and differ by 2 % or more ([rate_from_bpm]);
//!  - the shown lyrics start with a note that the timing is approximate.
//!
//! Nothing here listens to the audio: Spotify's audio never reaches the app.

use crate::{Line, Lyrics};
use regex::Regex;
use siren_text::number::round;
use siren_text::{is_blank, re};
use std::sync::LazyLock;

/// The guessed start moves the first line later by this share of the extra length…
const GUESS_SHARE: i64 = 2;
/// …and by no more than this.
const GUESS_MAX_MS: i64 = 10_000;
/// Same recording when the two lengths are this close (the strict lookups' limit).
const SAME_LENGTH_MS: i64 = 4_500;
const MIN_RATE: f64 = 0.5;
const MAX_RATE: f64 = 2.0;
/// The shortest length a rate is taken from.
const MIN_SPAN_MS: i64 = 30_000;

static SPEED: LazyLock<Regex> =
    LazyLock::new(|| re(r"(?i)\b(?:sped\s?up|speed\s?up|slowed|nightcore|daycore)\b|배속|倍速"));

/// A version played faster or slower than the original: its lyrics are scaled by the two lengths.
pub fn is_speed_version(title: &str) -> bool {
    SPEED.is_match(title)
}

/// Another recording: both lengths known and further apart than [SAME_LENGTH_MS].
pub fn other_length(track_ms: i64, src_ms: i64) -> bool {
    track_ms > 0 && src_ms > 0 && (track_ms - src_ms).abs() > SAME_LENGTH_MS
}

/// Not known to be the same recording (an unknown length counts as another).
pub fn is_loose_length(track_ms: i64, src_ms: i64) -> bool {
    !(track_ms > 0 && src_ms > 0 && (track_ms - src_ms).abs() <= SAME_LENGTH_MS)
}

/// The place of the first line that is sung (not blank, not a credit line).
fn first_sung(r: &Lyrics) -> Option<usize> {
    r.lines
        .iter()
        .position(|l| !is_blank(&l.text) && l.start_ms >= 0 && !l.credit())
}

/// A rate that can be divided by: lyrics seconds per playback second.
fn usable(rate: f64) -> f64 {
    if rate > 0.0 { rate } else { 1.0 }
}

/// Where this recording's first sung line is guessed to start: the other version's first line time plus half the extra
/// length (at most [GUESS_MAX_MS]); a shorter recording or an unknown length keeps the other version's time. At [rate]
/// the other version's times and length are first put on this recording's clock.
pub fn guess_start_ms(first_ms: i64, src_ms: i64, track_ms: i64, rate: f64) -> i64 {
    let k = usable(rate);
    let first = round(first_ms as f64 / k);
    if src_ms <= 0 || track_ms <= 0 {
        return first;
    }
    let extra = track_ms - round(src_ms as f64 / k);
    first + (extra.max(0) / GUESS_SHARE).min(GUESS_MAX_MS)
}

/// The rate from the two lengths, or None.
fn rate_from_length(src_ms: i64, track_ms: i64) -> Option<f64> {
    if src_ms <= MIN_SPAN_MS || track_ms <= MIN_SPAN_MS {
        return None;
    }
    let r = src_ms as f64 / track_ms as f64;
    ((MIN_RATE..=MAX_RATE).contains(&r) && (r - 1.0).abs() >= 0.01).then_some(r)
}

/// The rate from two tempos ([track_bpm] this recording's, [src_bpm] the lyric version's), or None when either is
/// unknown, they are within 2 %, or the ratio is out of range. A tempo read as double or half the other (a common
/// miscount) counts as the same beat.
pub fn rate_from_bpm(track_bpm: f32, src_bpm: f32) -> Option<f64> {
    if track_bpm <= 0.0 || src_bpm <= 0.0 {
        return None;
    }
    let mut r = track_bpm as f64 / src_bpm as f64;
    if (1.85..=2.15).contains(&r) {
        r /= 2.0;
    } else if (0.465..=0.54).contains(&r) {
        r *= 2.0;
    }
    ((MIN_RATE..=MAX_RATE).contains(&r) && (r - 1.0).abs() >= 0.02).then_some(r)
}

/// The rate for a song: the lengths' ratio for a sped-up / slowed version, else the tempos' ([rate_from_bpm]), else 1.
pub fn rate_for(title: &str, src_ms: i64, track_ms: i64, track_bpm: f32, src_bpm: f32) -> f64 {
    let by_length = if is_speed_version(title) {
        rate_from_length(src_ms, track_ms)
    } else {
        None
    };
    by_length.or_else(|| rate_from_bpm(track_bpm, src_bpm)).unwrap_or(1.0)
}

/// [r] with its first sung line starting at [start_ms] and its other lines keeping their distance to it divided by
/// [rate]. Lines before it (credits) keep their order, clamped at 0.
fn retime(mut r: Lyrics, start_ms: i64, rate: f64) -> Lyrics {
    let first = first_sung(&r).map_or(0, |i| r.lines[i].start_ms);
    let k = usable(rate);
    let at = |t: i64| (start_ms + round((t - first) as f64 / k)).max(0);
    for l in r.lines.iter_mut().filter(|l| l.start_ms >= 0) {
        for w in l.words.iter_mut().flatten() {
            w.start_ms = at(w.start_ms);
            w.dur_ms = round(w.dur_ms as f64 / k).max(1);
        }
        l.end_ms = if l.explicit_end {
            at(l.end_ms).max(at(l.start_ms) + 1)
        } else if l.end_ms > 0 {
            at(l.end_ms)
        } else {
            0
        };
        l.start_ms = at(l.start_ms);
        if let Some(b) = &mut l.backing {
            for w in &mut b.words {
                w.start_ms = at(w.start_ms);
                w.dur_ms = round(w.dur_ms as f64 / k).max(1);
            }
            b.start_ms = at(b.start_ms);
            b.end_ms = at(b.end_ms).max(b.start_ms + 1);
        }
    }
    r
}

/// [r] is another recording's by its own length, though nothing marked it so (lyrics linked by hand before 0.0.10 were
/// kept without the mark). A lookup's own lyrics are within [SAME_LENGTH_MS], so this is none of them.
fn unmarked(r: &Lyrics, track_ms: i64) -> bool {
    r.synced && !r.loose && other_length(track_ms, r.src_duration_ms)
}

/// The first line sung of [r] when it is shown with borrowed timing: synced lyrics of another version.
fn borrows(r: &Lyrics, track_ms: i64) -> Option<usize> {
    first_sung(r).filter(|_| r.synced && (r.loose || unmarked(r, track_ms)))
}

/// Whether [r] is shown with borrowed timing.
pub fn applies(r: &Lyrics, track_ms: i64) -> bool {
    borrows(r, track_ms).is_some()
}

/// [r] timed for this recording (see above), with [note] as a first line at 0; None when it doesn't borrow timing.
/// [title] and [track_ms] are the playing song's, [saved_start_ms] the start the user marked (−1: none).
pub fn for_track(
    mut r: Lyrics,
    title: &str,
    track_ms: i64,
    saved_start_ms: i64,
    note: &str,
    track_bpm: f32,
) -> Option<Lyrics> {
    let first = borrows(&r, track_ms)?;
    r.loose = true;
    let rate = rate_for(title, r.src_duration_ms, track_ms, track_bpm, r.src_bpm);
    let start = if saved_start_ms >= 0 {
        saved_start_ms
    } else {
        guess_start_ms(r.lines[first].start_ms, r.src_duration_ms, track_ms, rate)
    };
    let mut d = retime(r, start, rate);
    if !note.is_empty() {
        // (a dim line of its own at 0, the credit lines' look: never the sung line)
        d.lines.insert(
            0,
            Line {
                note: true,
                ..Line::new(0, 0, note)
            },
        );
    }
    Some(d)
}
