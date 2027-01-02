//! How loud: the balance, a song's ReplayGain, and the curves of the fades.

use crate::tags::Tags;
use std::f32::consts::FRAC_PI_2;

/// A gain above the song's own level goes this far at most (12 dB), however quiet its tags say it is.
const BOOST_MAX: f32 = 4.0;

/// [left, right] from a balance of -100..100: the side it leans away from goes down.
pub fn balance(b: i32) -> [f32; 2] {
    let b = b.clamp(-100, 100) as f32 / 100.0;
    [if b > 0.0 { 1.0 - b } else { 1.0 }, if b < 0.0 { 1.0 + b } else { 1.0 }]
}

/// A slider's place (0..1) as a balance; within 5 of the centre it snaps there.
pub fn balance_of(x: f32) -> i32 {
    let b = (f64::from(x * 200.0) + 0.5).floor() as i32 - 100;
    if b.abs() < 6 { 0 } else { b }
}

/// The level a song with these tags plays at (1: as it is): its gain, held under its peak; 1 without tags.
pub fn replay_gain(t: &Tags, album: bool) -> f32 {
    let album = album && t.album_gain.is_some();
    let Some(gain) = (if album {
        t.album_gain
    } else {
        t.track_gain.or(t.album_gain)
    }) else {
        return 1.0;
    };
    let peak = if album {
        t.album_peak.or(t.track_peak)
    } else {
        t.track_peak.or(t.album_peak)
    };
    let k = 10f64.powf(f64::from(gain / 20.0)) as f32;
    let k = match peak {
        Some(p) if p > 0.0 => k.min(1.0 / p),
        _ => k,
    };
    k.clamp(0.0, BOOST_MAX)
}

/// The level a song plays at that its source calls [`over`] dB louder than it plays songs: that much lower, as YouTube's own
/// player does it. A quieter one is left as it is, and so is one nothing sensible is said of.
pub fn lowered(over: f32) -> f32 {
    if over.is_finite() && over > 0.0 {
        10f32.powf(-over / 20.0)
    } else {
        1.0
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Curve {
    /// The pause and play fades: slow at both ends.
    Smooth,
    /// A crossfade's two halves, equal power (a quarter turn of sine and cosine): the middle is not a dip.
    CrossIn,
    CrossOut,
}

/// How far the curve is (0..1) at `k` of its way; [`Curve::CrossOut`] goes from 1 to 0.
pub fn curve(c: Curve, k: f32) -> f32 {
    let x = k.clamp(0.0, 1.0);
    match c {
        Curve::Smooth => x * x * (3.0 - 2.0 * x),
        Curve::CrossIn => (x * FRAC_PI_2).sin(),
        Curve::CrossOut if k >= 1.0 => 0.0,
        Curve::CrossOut => (x * FRAC_PI_2).cos(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_loud_song_is_lowered_and_a_quiet_one_left() {
        let db = |over| 20.0 * lowered(over).log10();
        assert!((db(3.0) + 3.0).abs() < 1e-4);
        assert!((db(7.5) + 7.5).abs() < 1e-4);
        for left in [0.0, -2.0, -14.0, f32::NAN, f32::INFINITY] {
            assert_eq!(lowered(left), 1.0, "{left}");
        }
    }
}
