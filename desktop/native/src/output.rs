//! The PC's sound output: Windows (WASAPI, through cpal) asks for sound on its own real-time thread and gets what
//! [`SoundOutput::write`] was handed. The core's engine decides what is heard; nothing here knows about songs.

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
    /// Times Windows asked and too little waited.
    pub gaps: u32,
    pub last_error: Option<String>,
}

/// An output of this PC, to pick from.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct SoundPlace {
    /// What to open it by; the same the next time the app runs.
    pub id: String,
    pub name: String,
}

/// What there is to play to now, as Windows names it. Asks every output: not on the window's thread.
#[uniffi::export]
pub fn sound_places() -> Vec<SoundPlace> {
    os::places()
}

/// An output, open and playing, two channels. Closed when Kotlin destroys it. One thread at a time writes, clears,
/// pauses and resumes.
#[derive(uniffi::Object)]
pub struct SoundOutput(os::Output);

#[uniffi::export]
impl SoundOutput {
    /// `ahead_ms`: how much sound may wait in it. `place`: a [`SoundPlace`]'s id; none, or one that is not there now: the
    /// one Windows plays to.
    #[uniffi::constructor]
    pub fn open(sample_rate: u32, ahead_ms: u32, place: Option<String>) -> Result<Arc<Self>, DesktopError> {
        os::Output::open(sample_rate, ahead_ms, place.as_deref()).map(|o| Arc::new(Self(o)))
    }

    /// Hands over `frames` frames of two 32-bit floats each, in the memory at `address`; how many were taken (the rest did
    /// not fit yet).
    pub fn write(&self, address: u64, frames: u32) -> u32 {
        // SAFETY: the caller hands the address of a direct ByteBuffer it holds, of at least `frames` frames, aligned to 4
        // and filled by the core's engine (Kotlin's SongOut, the only caller), and nothing writes to it during the call.
        let samples = unsafe { std::slice::from_raw_parts(address as *const f32, frames as usize * 2) };
        self.0.write(samples)
    }

    /// How many of the frames written were heard: what is on its way to the ear is not, what was cleared counts.
    pub fn heard(&self) -> u64 {
        self.0.heard()
    }

    /// Stands still with what it holds.
    pub fn pause(&self) {
        self.0.pause();
    }

    pub fn resume(&self) {
        self.0.resume();
    }

    /// What it holds is not played any more.
    pub fn clear(&self) {
        self.0.clear();
    }

    /// It went away or another output became the default: open a new one.
    pub fn lost(&self) -> bool {
        self.0.lost()
    }

    pub fn stats(&self) -> OutputStats {
        self.0.stats()
    }
}

#[cfg(windows)]
mod os {
    use super::{OutputStats, SoundPlace};
    use crate::DesktopError;
    use crate::feed::{CHANNELS, Feed};
    use cpal::traits::{DeviceTrait, HostTrait, StreamTrait};
    use cpal::{BufferSize, ErrorKind, StreamConfig};
    use std::sync::atomic::{AtomicBool, Ordering::Relaxed};
    use std::sync::{Arc, Mutex, PoisonError};
    use std::time::Instant;

    struct Shared {
        feed: Feed,
        opened: Instant,
        lost: AtomicBool,
        // (cpal's error callback, never the sound callback)
        last_error: Mutex<Option<String>>,
    }

    pub struct Output {
        shared: Arc<Shared>,
        device: String,
        mix_rate: u32,
        mix_channels: u32,
        stream: cpal::Stream,
    }

    fn refused(e: cpal::Error) -> DesktopError {
        let reason = e.to_string();
        match e.kind() {
            ErrorKind::DeviceNotAvailable | ErrorKind::HostUnavailable => DesktopError::Missing { reason },
            _ => DesktopError::Refused { reason },
        }
    }

    pub fn places() -> Vec<SoundPlace> {
        let Ok(all) = cpal::default_host().output_devices() else {
            return Vec::new();
        };
        all.filter_map(|d| {
            Some(SoundPlace {
                id: d.id().ok()?.to_string(),
                name: d.description().ok()?.name().to_owned(),
            })
        })
        .collect()
    }

    impl Output {
        pub fn open(sample_rate: u32, ahead_ms: u32, place: Option<&str>) -> Result<Self, DesktopError> {
            let opened = Instant::now();
            let host = cpal::default_host();
            let device = place
                .and_then(|p| p.parse().ok())
                .and_then(|id| host.device_by_id(&id))
                .or_else(|| host.default_output_device())
                .ok_or_else(|| DesktopError::Missing {
                    reason: "no sound output".to_owned(),
                })?;
            let mix = device.default_output_config().map_err(refused)?;
            let shared = Arc::new(Shared {
                feed: Feed::new(sample_rate, ahead_ms),
                opened,
                lost: AtomicBool::new(false),
                last_error: Mutex::new(None),
            });
            let config = StreamConfig {
                channels: CHANNELS as u16,
                sample_rate,
                buffer_size: BufferSize::Default,
            };
            let (sound, errors) = (shared.clone(), shared.clone());
            let stream = device
                .build_output_stream::<f32, _, _>(
                    config,
                    move |out, info| {
                        let t = info.timestamp();
                        let way = t.playback.saturating_duration_since(t.callback);
                        sound.feed.fill(out, sound.opened.elapsed(), way);
                    },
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
                stream,
            })
        }

        pub fn write(&self, samples: &[f32]) -> u32 {
            self.shared.feed.write(samples)
        }

        pub fn heard(&self) -> u64 {
            self.shared.feed.heard(self.shared.opened.elapsed())
        }

        pub fn pause(&self) {
            self.said(self.stream.pause());
        }

        pub fn resume(&self) {
            self.said(self.stream.play());
        }

        pub fn clear(&self) {
            self.shared.feed.clear();
        }

        pub fn lost(&self) -> bool {
            self.shared.lost.load(Relaxed)
        }

        fn said(&self, r: Result<(), cpal::Error>) {
            if let Err(e) = r {
                // (its thread ended, with the output)
                self.shared.lost.store(true, Relaxed);
                self.shared.failed(e);
            }
        }

        pub fn stats(&self) -> OutputStats {
            let s = &self.shared;
            OutputStats {
                device: self.device.clone(),
                mix_rate: self.mix_rate,
                mix_channels: self.mix_channels,
                burst_frames: s.feed.burst.load(Relaxed),
                first_sound_ms: s.feed.first_sound_ms(),
                gaps: s.feed.gaps.load(Relaxed),
                last_error: s.last_error.lock().unwrap_or_else(PoisonError::into_inner).clone(),
            }
        }
    }

    impl Shared {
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
    use super::{OutputStats, SoundPlace};
    use crate::DesktopError;

    pub fn places() -> Vec<SoundPlace> {
        Vec::new()
    }

    /// Never made: [`Output::open`] always fails here.
    pub enum Output {}

    impl Output {
        pub fn open(_: u32, _: u32, _: Option<&str>) -> Result<Self, DesktopError> {
            Err(DesktopError::Missing {
                reason: "Windows only".to_owned(),
            })
        }

        pub fn write(&self, _: &[f32]) -> u32 {
            match *self {}
        }

        pub fn heard(&self) -> u64 {
            match *self {}
        }

        pub fn pause(&self) {
            match *self {}
        }

        pub fn resume(&self) {
            match *self {}
        }

        pub fn clear(&self) {
            match *self {}
        }

        pub fn lost(&self) -> bool {
            match *self {}
        }

        pub fn stats(&self) -> OutputStats {
            match *self {}
        }
    }
}
