//! A song at another rate than the output's (a crossfade between two kinds of file): changed to it on the decoding thread.

use rubato::audioadapter_buffers::direct::InterleavedSlice;
use rubato::{Fft, FixedSync, Indexing, Resampler};

pub(crate) struct Resample {
    fft: Fft<f32>,
    from: u64,
    to: u64,
    waiting: Vec<f32>,
    /// Frames of the resampler's own delay still to be left out.
    skip: usize,
    taken: u64,
    given: u64,
}

impl Resample {
    pub fn new(from: u32, to: u32) -> Option<Self> {
        let fft = Fft::new(from as usize, to as usize, 1024, 2, FixedSync::Both).ok()?;
        Some(Self {
            skip: fft.output_delay(),
            fft,
            from: from.into(),
            to: to.into(),
            waiting: Vec::new(),
            taken: 0,
            given: 0,
        })
    }

    /// Adds to `out` what `frames` make; `last`: and all that is still inside.
    pub fn run(&mut self, frames: &[f32], last: bool, out: &mut Vec<f32>) {
        self.waiting.extend_from_slice(frames);
        self.taken += frames.len() as u64 / 2;
        // (as long as the song, to the frame)
        let whole = (self.taken * self.to).div_ceil(self.from);
        loop {
            let (need, there) = (self.fft.input_frames_next(), self.waiting.len() / 2);
            if there < need && (!last || self.given >= whole) {
                break;
            }
            let (used, make, start) = (there.min(need), self.fft.output_frames_next(), out.len());
            self.waiting.resize(self.waiting.len().max(need * 2), 0.0);
            out.resize(start + make * 2, 0.0);
            let done = {
                let input = InterleavedSlice::new(&self.waiting, 2, need).expect("resized to it");
                let mut output = InterleavedSlice::new_mut(&mut out[start..], 2, make).expect("resized to it");
                self.fft
                    .process_into_buffer(&input, &mut output, Some(&Indexing::new().partial_len(used)))
            };
            self.waiting.drain(..used * 2);
            self.waiting.truncate((there - used) * 2);
            if done.is_err() {
                out.truncate(start);
                break;
            }
            let skip = self.skip.min(make);
            self.skip -= skip;
            out.drain(start..start + skip * 2);
            let made = (make - skip) as u64;
            let keep = if last { made.min(whole - self.given) } else { made };
            out.truncate(start + keep as usize * 2);
            self.given += keep;
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_tone_keeps_its_place_its_level_and_its_length() {
        for (from, to) in [
            (44_100u32, 48_000u32),
            (48_000, 44_100),
            (96_000, 44_100),
            (44_100, 192_000),
        ] {
            let tone =
                |rate: u32, i: usize| (i as f64 * 100.0 * std::f64::consts::TAU / f64::from(rate)).sin() as f32 * 0.5;
            let n = from as usize + 77;
            let song: Vec<f32> = (0..n).flat_map(|i| [tone(from, i), -tone(from, i)]).collect();
            let mut r = Resample::new(from, to).unwrap();
            let mut out = Vec::new();
            for part in song.chunks(2 * 1153) {
                r.run(part, false, &mut out);
            }
            r.run(&[], true, &mut out);
            assert_eq!(
                out.len() / 2,
                (n * to as usize).div_ceil(from as usize),
                "{from} to {to}"
            );
            // (away from the ends, where the song starts from nothing)
            for i in 2_000..out.len() / 2 - 2_000 {
                assert!(
                    (out[i * 2] - tone(to, i)).abs() < 5e-3 && (out[i * 2 + 1] + tone(to, i)).abs() < 5e-3,
                    "{from} to {to}, frame {i}"
                );
            }
        }
    }
}
