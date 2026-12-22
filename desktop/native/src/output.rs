//! The PC's sound output: Windows (WASAPI, through cpal) asks for sound on its own real-time thread and gets what
//! [`SoundOutput::write`] was handed. The core decides what is heard; nothing here knows about songs.

use crate::DesktopError;
use std::sync::Arc;

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct OutputStats {
    /// The output's name in Windows.
    pub device: String,
    /// What Windows mixes in on that output; the sound handed over may have another rate, Windows converts it.
    pub mix_rate: u32,
    pub mix_channels: u32,
    /// Frames asked for at once.
    pub burst_frames: u32,
    /// From opening the output to the first real sound handed to Windows; none before that.
    pub first_sound_ms: Option<f64>,
    pub frames_played: u64,
    /// Times Windows asked and nothing waited, after the first sound.
    pub gaps: u32,
    /// The output went away or another one became the default: open a new one.
    pub lost: bool,
    pub last_error: Option<String>,
}

/// The default output, open and playing. Closed when Kotlin destroys it.
#[derive(uniffi::Object)]
pub struct SoundOutput(os::Output);

#[uniffi::export]
impl SoundOutput {
    /// For interleaved 16-bit sound of this rate and channel count.
    #[uniffi::constructor]
    pub fn open(sample_rate: u32, channels: u16) -> Result<Arc<Self>, DesktopError> {
        os::Output::open(sample_rate, channels).map(|o| Arc::new(Self(o)))
    }

    /// Hands over little-endian 16-bit PCM; how many bytes were taken (the rest did not fit yet).
    pub fn write(&self, pcm: Vec<u8>) -> u32 {
        self.0.write(&pcm)
    }

    pub fn stats(&self) -> OutputStats {
        self.0.stats()
    }
}

#[cfg(windows)]
mod os {
    use super::OutputStats;
    use crate::DesktopError;
    use crate::ring::Ring;
    use cpal::traits::{DeviceTrait, HostTrait, StreamTrait};
    use cpal::{BufferSize, ErrorKind, StreamConfig};
    use std::sync::atomic::{AtomicBool, AtomicU32, AtomicU64, Ordering::Relaxed};
    use std::sync::{Arc, Mutex, PoisonError};
    use std::time::Instant;

    /// Sound kept ahead of the callback.
    const AHEAD_MS: usize = 200;

    struct Shared {
        ring: Ring,
        channels: usize,
        opened: Instant,
        /// µs from opening, 0 for not yet
        first_sound_us: AtomicU64,
        frames_played: AtomicU64,
        burst_frames: AtomicU32,
        gaps: AtomicU32,
        lost: AtomicBool,
        // (cpal's error callback, never the sound callback)
        last_error: Mutex<Option<String>>,
    }

    pub struct Output {
        shared: Arc<Shared>,
        device: String,
        mix_rate: u32,
        mix_channels: u32,
        _stream: cpal::Stream,
    }

    fn refused(e: cpal::Error) -> DesktopError {
        let reason = e.to_string();
        match e.kind() {
            ErrorKind::DeviceNotAvailable | ErrorKind::HostUnavailable => DesktopError::Missing { reason },
            _ => DesktopError::Refused { reason },
        }
    }

    impl Output {
        pub fn open(sample_rate: u32, channels: u16) -> Result<Self, DesktopError> {
            let opened = Instant::now();
            let device = cpal::default_host()
                .default_output_device()
                .ok_or_else(|| DesktopError::Missing {
                    reason: "no sound output".to_owned(),
                })?;
            let mix = device.default_output_config().map_err(refused)?;
            let ahead = sample_rate as usize * AHEAD_MS / 1000 * channels as usize;
            let shared = Arc::new(Shared {
                ring: Ring::new(ahead.max(1)),
                channels: channels as usize,
                opened,
                first_sound_us: AtomicU64::new(0),
                frames_played: AtomicU64::new(0),
                burst_frames: AtomicU32::new(0),
                gaps: AtomicU32::new(0),
                lost: AtomicBool::new(false),
                last_error: Mutex::new(None),
            });
            let config = StreamConfig {
                channels,
                sample_rate,
                buffer_size: BufferSize::Default,
            };
            let (sound, errors) = (shared.clone(), shared.clone());
            let stream = device
                .build_output_stream::<f32, _, _>(
                    config,
                    move |out, _| sound.fill(out),
                    move |e| errors.failed(e),
                    None,
                )
                .map_err(refused)?;
            stream.play().map_err(refused)?;
            Ok(Self {
                shared,
                device: device
                    .description()
                    .map_or_else(|e| e.to_string(), |d| d.name().to_owned()),
                mix_rate: mix.sample_rate(),
                mix_channels: mix.channels() as u32,
                _stream: stream,
            })
        }

        pub fn write(&self, pcm: &[u8]) -> u32 {
            let taken = self.shared.ring.push(
                pcm.as_chunks::<2>()
                    .0
                    .iter()
                    .map(|b| i16::from_le_bytes(*b) as f32 / 32768.0),
            );
            taken as u32 * 2
        }

        pub fn stats(&self) -> OutputStats {
            let s = &self.shared;
            let first = s.first_sound_us.load(Relaxed);
            OutputStats {
                device: self.device.clone(),
                mix_rate: self.mix_rate,
                mix_channels: self.mix_channels,
                burst_frames: s.burst_frames.load(Relaxed),
                first_sound_ms: (first > 0).then_some(first as f64 / 1000.0),
                frames_played: s.frames_played.load(Relaxed),
                gaps: s.gaps.load(Relaxed),
                lost: s.lost.load(Relaxed),
                last_error: s.last_error.lock().unwrap_or_else(PoisonError::into_inner).clone(),
            }
        }
    }

    impl Shared {
        /// On Windows' real-time thread: atomics only.
        fn fill(&self, out: &mut [f32]) {
            let real = self.ring.pull(out);
            self.burst_frames.store((out.len() / self.channels) as u32, Relaxed);
            let started = self.first_sound_us.load(Relaxed) > 0;
            if real > 0 && !started {
                self.first_sound_us
                    .store((self.opened.elapsed().as_micros() as u64).max(1), Relaxed);
            }
            if started && real < out.len() {
                self.gaps.fetch_add(1, Relaxed);
            }
            self.frames_played.fetch_add((real / self.channels) as u64, Relaxed);
        }

        fn failed(&self, e: cpal::Error) {
            if matches!(e.kind(), ErrorKind::DeviceNotAvailable | ErrorKind::StreamInvalidated) {
                self.lost.store(true, Relaxed);
            }
            *self.last_error.lock().unwrap_or_else(PoisonError::into_inner) = Some(e.to_string());
        }
    }
}

#[cfg(not(windows))]
mod os {
    use super::OutputStats;
    use crate::DesktopError;

    /// Never made: [`Output::open`] always fails here.
    pub enum Output {}

    impl Output {
        pub fn open(_: u32, _: u16) -> Result<Self, DesktopError> {
            Err(DesktopError::Missing {
                reason: "Windows only".to_owned(),
            })
        }

        pub fn write(&self, _: &[u8]) -> u32 {
            match *self {}
        }

        pub fn stats(&self) -> OutputStats {
            match *self {}
        }
    }
}
