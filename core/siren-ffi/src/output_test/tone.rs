//! The WAV the comparison plays: made here, so the app carries no sound file and nobody needs one on the phone.

use super::OutputTestError;
use std::f64::consts::TAU;

const RATE: u32 = 44_100;
const CHORD_S: f64 = 2.0;
/// Bass note, then the four notes of the arpeggio (Hz): C, Am, F, G.
const CHORDS: [[f64; 5]; 4] = [
    [65.41, 261.63, 329.63, 392.00, 523.25],
    [55.00, 220.00, 261.63, 329.63, 440.00],
    [43.65, 174.61, 220.00, 261.63, 349.23],
    [49.00, 196.00, 246.94, 293.66, 392.00],
];

/// Writes the comparison's WAV to `path`: eight seconds of soft notes, 44.1 kHz 16-bit stereo, that loop without a seam.
/// Steady notes make a drop-out easy to hear; the bass and the high harmonics make the equalizer easy to hear.
#[uniffi::export]
pub fn write_test_wav(path: String) -> Result<(), OutputTestError> {
    std::fs::write(&path, bytes()).map_err(|e| OutputTestError::File { reason: e.to_string() })
}

pub(super) fn bytes() -> Vec<u8> {
    let frames = (CHORD_S * CHORDS.len() as f64 * RATE as f64) as u32;
    let data = frames * 4;
    let mut out = Vec::with_capacity(44 + data as usize);
    out.extend_from_slice(b"RIFF");
    out.extend_from_slice(&(36 + data).to_le_bytes());
    out.extend_from_slice(b"WAVEfmt ");
    out.extend_from_slice(&16u32.to_le_bytes());
    out.extend_from_slice(&1u16.to_le_bytes());
    out.extend_from_slice(&2u16.to_le_bytes());
    out.extend_from_slice(&RATE.to_le_bytes());
    out.extend_from_slice(&(RATE * 4).to_le_bytes());
    out.extend_from_slice(&4u16.to_le_bytes());
    out.extend_from_slice(&16u16.to_le_bytes());
    out.extend_from_slice(b"data");
    out.extend_from_slice(&data.to_le_bytes());
    for i in 0..frames {
        let (l, r) = sample(i as f64 / RATE as f64);
        for v in [l, r] {
            out.extend_from_slice(&((v * i16::MAX as f64) as i16).to_le_bytes());
        }
    }
    out
}

fn sample(t: f64) -> (f64, f64) {
    let chord = &CHORDS[(t / CHORD_S) as usize % CHORDS.len()];
    let at = t % CHORD_S;
    // every chord starts and ends at silence, so nothing clicks where they meet or where the file loops
    let edge = (at / 0.02).min((CHORD_S - at) / 0.05).clamp(0.0, 1.0);
    let bass = 0.22 * (TAU * chord[0] * t).sin();
    let step = CHORD_S / 8.0;
    let n = (at / step) as usize;
    let note = chord[1 + [0, 1, 2, 3, 2, 1, 3, 2][n.min(7)]];
    let into = at % step;
    let ring = (into / 0.005).min(1.0) * (-into * 6.0).exp() * ((step - into) / 0.01).min(1.0);
    let bright: f64 = [1.0, 0.4, 0.25, 0.12, 0.08, 0.05]
        .iter()
        .enumerate()
        .map(|(k, a)| a * (TAU * note * (k as f64 * 2.0 + 1.0) * t).sin())
        .sum();
    // the pad's two voices are a little apart in pitch, one on each side
    let pad = |f: f64| 0.07 * (TAU * f * t).sin();
    let pluck = 0.2 * ring * bright;
    let swing = if n.is_multiple_of(2) { (1.0, 0.6) } else { (0.6, 1.0) };
    let mid = chord[1] * 2.0;
    (
        edge * (bass + pluck * swing.0 + pad(mid)),
        edge * (bass + pluck * swing.1 + pad(mid * 1.003)),
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn it_never_clips_and_starts_and_ends_silent() {
        let b = bytes();
        let s: Vec<i16> = b[44..]
            .as_chunks::<2>()
            .0
            .iter()
            .map(|c| i16::from_le_bytes(*c))
            .collect();
        assert_eq!(s.len(), 44_100 * 8 * 2);
        let peak = s.iter().map(|v| v.unsigned_abs()).max().unwrap();
        assert!((10_000..32_000).contains(&peak), "peak {peak}");
        assert!(s[..4].iter().chain(&s[s.len() - 4..]).all(|v| v.unsigned_abs() < 200));
    }
}
