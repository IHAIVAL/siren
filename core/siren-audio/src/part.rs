//! A part of a song on its own, for a film to share (docs/SHARE_SOUND_PLAN.md): decoded as it is played, but by a decoder of
//! its own, all at once and on the caller's thread. What plays is not touched.

use crate::decode::{Decoder, OpenError};
use crate::gain::{Curve, curve};
use crate::resample::Resample;
use crate::source::Source;
use std::sync::Arc;

/// Sound for a film: at a rate every encoder and every phone takes.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Part {
    /// 44,100 or 48,000.
    pub rate: u32,
    /// Left and right in turn.
    pub samples: Vec<i16>,
}

/// The parts of a song whose loudness is measured, each half a second.
const CELLS_A_SECOND: u64 = 2;

/// The song's sound from `from_ms` on, `len_ms` of it or up to its end, as loud as it is in the file. It comes up in
/// `fade_in_ms` and goes down in `fade_out_ms`, but not where the part begins or ends with the song itself.
pub fn part(
    src: Arc<dyn Source>,
    from_ms: u64,
    len_ms: u64,
    fade_in_ms: u32,
    fade_out_ms: u32,
) -> Result<Part, OpenError> {
    let mut d = Decoder::open(src)?;
    let rate = d.info().rate;
    let frames = |ms: u64, rate: u32| (u128::from(ms) * u128::from(rate) / 1000) as u64;
    let (from, len) = (frames(from_ms, rate), frames(len_ms, rate));
    d.seek(from).map_err(OpenError::Read)?;
    let to = if matches!(rate, 44_100 | 48_000) { rate } else { 48_000 };
    let mut change = if to == rate {
        None
    } else {
        Some(Resample::new(rate, to).ok_or_else(|| OpenError::Unsupported("no way to its rate".to_owned()))?)
    };
    let mut out: Vec<f32> = Vec::new();
    let mut give = |b: &[f32], last: bool| match &mut change {
        Some(r) => r.run(b, last, &mut out),
        None => out.extend_from_slice(b),
    };
    let mut had = 0;
    let mut ended = false;
    while had < len {
        let b = d.read().map_err(OpenError::Read)?.to_vec();
        if b.is_empty() {
            ended = true;
            break;
        }
        // (a hole in the file stays one: what comes after it keeps its place)
        let hole = (d.position() - b.len() as u64 / 2)
            .saturating_sub(from + had)
            .min(len - had);
        give(&vec![0.0; hole as usize * 2], false);
        had += hole;
        let n = (b.len() as u64 / 2).min(len - had);
        give(&b[..n as usize * 2], false);
        had += n;
    }
    give(&[], true);
    if had == 0 {
        return Err(OpenError::Unsupported("nothing is there".to_owned()));
    }
    // (the part may end just where the song does)
    let ended = ended || d.info().frames.is_some_and(|f| from + had >= f);
    let all = out.len() / 2;
    let up = if from == 0 {
        0
    } else {
        frames(fade_in_ms.into(), to) as usize
    };
    let down = if ended {
        0
    } else {
        frames(fade_out_ms.into(), to) as usize
    };
    let level = |i: usize| {
        let near = |n: usize, over: usize| {
            if n >= over {
                1.0
            } else {
                curve(Curve::Smooth, n as f32 / over as f32)
            }
        };
        near(i, up) * near(all - 1 - i, down)
    };
    let samples = out
        .as_chunks::<2>()
        .0
        .iter()
        .enumerate()
        .flat_map(|(i, f)| {
            let k = level(i);
            [f[0], f[1]].map(|s| (s * k * 32_768.0).round().clamp(-32_768.0, 32_767.0) as i16)
        })
        .collect();
    Ok(Part { rate: to, samples })
}

/// Where the loudest `len_ms` of the song begin, ms: the whole song is read for it. Of several as loud, the first; the
/// beginning of a song that is no longer than that.
pub fn loudest(src: Arc<dyn Source>, len_ms: u64) -> Result<u64, OpenError> {
    let mut d = Decoder::open(src)?;
    let cell = u64::from(d.info().rate) / CELLS_A_SECOND;
    let mut cells: Vec<f64> = Vec::new();
    loop {
        let b = d.read().map_err(OpenError::Read)?;
        if b.is_empty() {
            break;
        }
        let sums: Vec<f64> = b
            .as_chunks::<2>()
            .0
            .iter()
            .map(|f| f64::from(f[0] * f[0] + f[1] * f[1]))
            .collect();
        let at = d.position() - sums.len() as u64;
        for (i, s) in sums.into_iter().enumerate() {
            let c = ((at + i as u64) / cell) as usize;
            if c >= cells.len() {
                cells.resize(c + 1, 0.0);
            }
            cells[c] += s;
        }
    }
    let n = (len_ms * CELLS_A_SECOND).div_ceil(1000).max(1) as usize;
    if cells.len() <= n {
        return Ok(0);
    }
    let mut sum: f64 = cells[..n].iter().sum();
    let (mut best, mut most) = (0, sum);
    for i in n..cells.len() {
        sum += cells[i] - cells[i - n];
        // (more than what rounding makes of the same loudness)
        if sum > most * 1.0001 {
            (best, most) = (i + 1 - n, sum);
        }
    }
    Ok(best as u64 * 1000 / CELLS_A_SECOND)
}
