use super::OutputTestError;
use std::sync::Arc;

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct WavInfo {
    pub sample_rate: u32,
    pub channels: u32,
    pub frames: u64,
}

/// A 16-bit PCM WAV held in memory: the output's real-time thread reads it without touching a file.
#[derive(Debug, uniffi::Object)]
pub struct WavFile {
    pub(super) info: WavInfo,
    /// interleaved
    pub(super) samples: Vec<i16>,
}

#[uniffi::export]
impl WavFile {
    #[uniffi::constructor]
    pub fn open(path: String) -> Result<Arc<Self>, OutputTestError> {
        let b = std::fs::read(&path).map_err(|e| OutputTestError::File { reason: e.to_string() })?;
        Self::parse(&b).map(Arc::new)
    }

    pub fn info(&self) -> WavInfo {
        self.info.clone()
    }

    /// `frames` frames from frame `at` as little-endian 16-bit PCM, going round to the start at the end of the song.
    pub fn read(&self, at: u64, frames: u32) -> Vec<u8> {
        let mut pcm = vec![0i16; frames as usize * self.info.channels as usize];
        self.fill(at, &mut pcm);
        pcm.iter().flat_map(|s| s.to_le_bytes()).collect()
    }
}

impl WavFile {
    /// Fills `out` (whole frames) from frame `at`, going round. No allocation and no lock: the audio callback calls this.
    pub(super) fn fill(&self, at: u64, out: &mut [i16]) {
        let mut from = (at % self.info.frames) as usize * self.info.channels as usize;
        let mut done = 0;
        while done < out.len() {
            let n = (out.len() - done).min(self.samples.len() - from);
            out[done..done + n].copy_from_slice(&self.samples[from..from + n]);
            done += n;
            from = 0;
        }
    }

    pub(super) fn parse(b: &[u8]) -> Result<Self, OutputTestError> {
        let bad = |reason: &str| OutputTestError::Format {
            reason: reason.to_owned(),
        };
        if b.len() < 12 || &b[..4] != b"RIFF" || &b[8..12] != b"WAVE" {
            return Err(bad("not a RIFF/WAVE file"));
        }
        let u16_at = |p: &[u8], i: usize| u16::from_le_bytes([p[i], p[i + 1]]);
        let u32_at = |p: &[u8], i: usize| u32::from_le_bytes([p[i], p[i + 1], p[i + 2], p[i + 3]]);
        let mut fmt: Option<(u16, u32)> = None;
        let mut rest = &b[12..];
        while rest.len() >= 8 {
            let id = &rest[..4];
            let size = u32_at(rest, 4) as usize;
            // (a file cut short: what is there of its last chunk)
            let body = &rest[8..rest.len().min(8usize.saturating_add(size))];
            if id == b"fmt " {
                if body.len() < 16 {
                    return Err(bad("short fmt chunk"));
                }
                let (tag, channels, rate, bits) = (u16_at(body, 0), u16_at(body, 2), u32_at(body, 4), u16_at(body, 14));
                if tag != 1 || bits != 16 {
                    return Err(bad(&format!("format {tag}, {bits} bits: only 16-bit PCM")));
                }
                if !(1..=2).contains(&channels) || rate == 0 {
                    return Err(bad(&format!("{channels} channels at {rate} Hz")));
                }
                fmt = Some((channels, rate));
            } else if id == b"data" {
                let (channels, sample_rate) = fmt.ok_or_else(|| bad("data before fmt"))?;
                let mut samples: Vec<i16> = body.as_chunks::<2>().0.iter().map(|c| i16::from_le_bytes(*c)).collect();
                let frames = samples.len() / channels as usize;
                if frames == 0 {
                    return Err(bad("no sound in it"));
                }
                samples.truncate(frames * channels as usize);
                let info = WavInfo {
                    sample_rate,
                    channels: channels.into(),
                    frames: frames as u64,
                };
                return Ok(Self { info, samples });
            }
            // (chunks are padded to even sizes)
            rest = rest.get(8 + body.len() + (size & 1)..).unwrap_or(&[]);
        }
        Err(bad("no data chunk"))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn wav(channels: u16, bits: u16, extra: &[u8], pcm: &[i16]) -> Vec<u8> {
        let mut b = b"RIFF\0\0\0\0WAVEfmt \x10\0\0\0\x01\0".to_vec();
        b.extend(channels.to_le_bytes());
        b.extend(48_000u32.to_le_bytes());
        b.extend([0; 6]);
        b.extend(bits.to_le_bytes());
        b.extend(extra);
        b.extend(b"data");
        b.extend((pcm.len() as u32 * 2).to_le_bytes());
        b.extend(pcm.iter().flat_map(|s| s.to_le_bytes()));
        b
    }

    #[test]
    fn reads_the_test_song_it_writes() {
        let w = WavFile::parse(&super::super::tone::bytes()).unwrap();
        assert_eq!(
            w.info,
            WavInfo {
                sample_rate: 44_100,
                channels: 2,
                frames: 44_100 * 8
            }
        );
    }

    #[test]
    fn skips_other_chunks_with_their_padding() {
        let w = WavFile::parse(&wav(1, 16, b"LIST\x03\0\0\0abc\0", &[1, 2, 3])).unwrap();
        assert_eq!((w.info.channels, w.samples), (1, vec![1, 2, 3]));
    }

    #[test]
    fn goes_round_at_the_end() {
        let w = WavFile::parse(&wav(2, 16, b"", &[1, 2, 3, 4])).unwrap();
        let mut out = [0; 10];
        w.fill(5, &mut out);
        assert_eq!(out, [3, 4, 1, 2, 3, 4, 1, 2, 3, 4]);
        assert_eq!(w.read(1, 1), [3, 0, 4, 0]);
    }

    #[test]
    fn refuses_what_it_cannot_play() {
        for b in [
            b"".to_vec(),
            b"RIFF\0\0\0\0WAVE".to_vec(),
            wav(2, 24, b"", &[1, 2]),
            wav(6, 16, b"", &[1; 6]),
            wav(2, 16, b"", &[]),
        ] {
            assert!(
                matches!(WavFile::parse(&b), Err(OutputTestError::Format { .. })),
                "{b:?}"
            );
        }
    }
}
