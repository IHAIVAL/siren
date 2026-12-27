//! The PC's sound output: Windows (WASAPI) asks for sound on its own real-time thread and gets what [`SoundOutput::write`]
//! was handed. Either shared with every other program, through Windows' mixer (cpal), or Siren's alone ([`crate::exclusive`]).
//! The core's engine decides what is heard; nothing here knows about songs.

use crate::DesktopError;
use crate::exclusive::ExclusiveError;
use std::sync::Arc;

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct OutputStats {
    /// The output's name in Windows.
    pub device: String,
    /// What Windows mixes in on that output; the sound handed over may have another rate, Windows converts it. Of one that is
    /// Siren's alone: the rate it was opened at.
    pub mix_rate: u32,
    pub mix_channels: u32,
    /// How many bits a sample has as the device gets it; none where Windows mixes.
    pub exclusive_bits: Option<u32>,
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
    /// Windows' own word for it (its endpoint ID), for another program to open it by.
    pub endpoint: String,
    /// Windows plays to it now.
    pub usual: bool,
    /// Headphones or a headset, as far as it says so.
    pub headphones: bool,
}

/// What there is to play to now, as Windows names it. Asks every output: not on the window's thread.
#[uniffi::export]
pub fn sound_places() -> Vec<SoundPlace> {
    os::places()
}

/// Hears that this PC's outputs are others now: one came or went, or Windows plays to another. On a thread of Windows', which
/// must not wait: what they are is asked elsewhere ([`sound_places`]).
#[uniffi::export(with_foreign)]
pub trait PlacesListener: Send + Sync {
    fn changed(&self);
}

/// Tells its listener of changes until Kotlin destroys it.
#[derive(uniffi::Object)]
pub struct PlacesWatch(#[allow(dead_code)] os::Watch);

#[uniffi::export]
impl PlacesWatch {
    #[uniffi::constructor]
    pub fn begin(listener: Arc<dyn PlacesListener>) -> Arc<Self> {
        Arc::new(Self(os::Watch::begin(listener)))
    }
}

/// The rates the output at `place` (as in [`SoundOutput::open`]) takes from one program alone; never none.
#[uniffi::export]
pub fn exclusive_rates(place: Option<String>) -> Result<Vec<u32>, ExclusiveError> {
    os::rates(place.as_deref())
}

/// An open output of either kind.
trait Line: Send + Sync {
    fn write(&self, samples: &[f32]) -> u32;
    fn heard(&self) -> u64;
    fn pause(&self);
    fn resume(&self);
    fn clear(&self);
    fn lost(&self) -> bool;
    fn gone(&self) -> bool;
    fn usual(&self) -> bool;
    fn stats(&self) -> OutputStats;
}

/// An output, open and playing, two channels. Closed when Kotlin destroys it. One thread at a time writes, clears,
/// pauses and resumes.
#[derive(uniffi::Object)]
pub struct SoundOutput(Box<dyn Line>);

#[uniffi::export]
impl SoundOutput {
    /// `ahead_ms`: how much sound may wait in it. `place`: a [`SoundPlace`]'s id; none, or one that is not there now: the
    /// one Windows plays to.
    #[uniffi::constructor]
    pub fn open(sample_rate: u32, ahead_ms: u32, place: Option<String>) -> Result<Arc<Self>, DesktopError> {
        os::shared(sample_rate, ahead_ms, place.as_deref()).map(|o| Arc::new(Self(o)))
    }

    /// The same for Siren alone, at one of [`exclusive_rates`]: no other program is heard there while it is open.
    #[uniffi::constructor]
    pub fn open_exclusive(sample_rate: u32, ahead_ms: u32, place: Option<String>) -> Result<Arc<Self>, ExclusiveError> {
        os::alone(sample_rate, ahead_ms, place.as_deref()).map(|o| Arc::new(Self(o)))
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

    /// The device was pulled out or switched off. Told of one that is Siren's alone and of one that was picked; the one Windows
    /// plays to is another one then. Asks Windows.
    pub fn gone(&self) -> bool {
        self.0.gone()
    }

    /// The one Windows plays to was opened: none was picked, or the picked one was not there.
    pub fn usual(&self) -> bool {
        self.0.usual()
    }

    pub fn stats(&self) -> OutputStats {
        self.0.stats()
    }
}

#[cfg(windows)]
mod os {
    use super::{Line, OutputStats, PlacesListener, SoundPlace};
    use crate::DesktopError;
    use crate::exclusive::{self, Com, ExclusiveError};
    use crate::feed::{CHANNELS, Feed};
    use cpal::traits::{DeviceTrait, HostTrait, StreamTrait};
    use cpal::{BufferSize, DeviceType, ErrorKind, StreamConfig};
    use std::sync::atomic::{AtomicBool, Ordering::Relaxed};
    use std::sync::{Arc, Mutex, PoisonError, mpsc};
    use std::time::{Duration, Instant};
    use windows::Win32::Foundation::PROPERTYKEY;
    use windows::Win32::Media::Audio::{
        DEVICE_STATE, EDataFlow, ERole, IMMDeviceEnumerator, IMMNotificationClient, IMMNotificationClient_Impl,
        MMDeviceEnumerator, eMultimedia, eRender,
    };
    use windows::Win32::System::Com::{CLSCTX_INPROC_SERVER, CoCreateInstance};
    use windows_core::{PCWSTR, implement};

    struct Shared {
        feed: Feed,
        opened: Instant,
        lost: AtomicBool,
        // (cpal's error callback, never the sound callback)
        last_error: Mutex<Option<String>>,
    }

    struct Output {
        shared: Arc<Shared>,
        device: String,
        mix_rate: u32,
        mix_channels: u32,
        /// The picked one that it is, as Windows names it; none: the one Windows plays to.
        picked: Option<String>,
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
        let host = cpal::default_host();
        let Ok(all) = host.output_devices() else {
            return Vec::new();
        };
        let usual = host.default_output_device().and_then(|d| d.id().ok());
        all.filter_map(|d| {
            let id = d.id().ok()?;
            let is = d.description().ok()?;
            Some(SoundPlace {
                endpoint: id.id().to_owned(),
                usual: usual.as_ref() == Some(&id),
                headphones: matches!(is.device_type(), DeviceType::Headphones | DeviceType::Headset),
                id: id.to_string(),
                name: is.name().to_owned(),
            })
        })
        .collect()
    }

    /// Windows calls it back for as long as [`Watch`] is there.
    #[implement(IMMNotificationClient)]
    struct Told(Arc<dyn PlacesListener>);

    impl IMMNotificationClient_Impl for Told_Impl {
        fn OnDeviceStateChanged(&self, _: &PCWSTR, _: DEVICE_STATE) -> windows_core::Result<()> {
            self.0.changed();
            Ok(())
        }

        fn OnDeviceAdded(&self, _: &PCWSTR) -> windows_core::Result<()> {
            self.0.changed();
            Ok(())
        }

        fn OnDeviceRemoved(&self, _: &PCWSTR) -> windows_core::Result<()> {
            self.0.changed();
            Ok(())
        }

        fn OnDefaultDeviceChanged(&self, flow: EDataFlow, role: ERole, _: &PCWSTR) -> windows_core::Result<()> {
            // (told once for each of its uses)
            if flow == eRender && role == eMultimedia {
                self.0.changed();
            }
            Ok(())
        }

        // (many a second while a volume moves)
        fn OnPropertyValueChanged(&self, _: &PCWSTR, _: &PROPERTYKEY) -> windows_core::Result<()> {
            Ok(())
        }
    }

    /// A thread that holds what Windows calls, and sleeps; when this goes, it tells Windows to call no more. (Never from a
    /// call of Windows' itself, which waits for those that are on their way.)
    pub struct Watch(#[allow(dead_code)] mpsc::Sender<()>);

    impl Watch {
        pub fn begin(listener: Arc<dyn PlacesListener>) -> Self {
            let (alive, end) = mpsc::channel::<()>();
            std::thread::spawn(move || {
                let _com = Com::enter();
                let told: IMMNotificationClient = Told(listener).into();
                // SAFETY: COM is there on this thread until all that it handed out is gone, and `told` lives until Windows
                // has let go of it.
                unsafe {
                    let Ok(all) =
                        CoCreateInstance::<_, IMMDeviceEnumerator>(&MMDeviceEnumerator, None, CLSCTX_INPROC_SERVER)
                    else {
                        return;
                    };
                    if all.RegisterEndpointNotificationCallback(&told).is_ok() {
                        let _ = end.recv();
                        let _ = all.UnregisterEndpointNotificationCallback(&told);
                    }
                }
            });
            Self(alive)
        }
    }

    /// The output at `place`, and whether it is the one Windows plays to that is meant.
    fn find(place: Option<&str>) -> Option<(cpal::Device, bool)> {
        let host = cpal::default_host();
        let picked = place.and_then(|p| p.parse().ok()).and_then(|id| host.device_by_id(&id));
        picked
            .map(|d| (d, false))
            .or_else(|| Some((host.default_output_device()?, true)))
    }

    fn name(device: &cpal::Device) -> String {
        device
            .description()
            .map_or_else(|e| e.to_string(), |d| d.name().to_owned())
    }

    pub fn shared(sample_rate: u32, ahead_ms: u32, place: Option<&str>) -> Result<Box<dyn Line>, DesktopError> {
        let opened = Instant::now();
        let (device, usual) = find(place).ok_or_else(|| DesktopError::Missing {
            reason: "no sound output".to_owned(),
        })?;
        let picked = if usual {
            None
        } else {
            Some(device.id().map_err(refused)?.id().to_owned())
        };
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
        Ok(Box::new(Output {
            shared,
            device: name(&device),
            mix_rate: mix.sample_rate(),
            mix_channels: mix.channels() as u32,
            picked,
            stream,
        }))
    }

    impl Output {
        fn said(&self, r: Result<(), cpal::Error>) {
            if let Err(e) = r {
                // (its thread ended, with the output)
                self.shared.lost.store(true, Relaxed);
                self.shared.failed(e);
            }
        }
    }

    impl Line for Output {
        fn write(&self, samples: &[f32]) -> u32 {
            self.shared.feed.write(samples)
        }

        fn heard(&self) -> u64 {
            self.shared.feed.heard(self.shared.opened.elapsed())
        }

        fn pause(&self) {
            self.said(self.stream.pause());
        }

        fn resume(&self) {
            self.said(self.stream.play());
        }

        fn clear(&self) {
            self.shared.feed.clear();
        }

        fn lost(&self) -> bool {
            self.shared.lost.load(Relaxed)
        }

        fn gone(&self) -> bool {
            self.picked.as_ref().is_some_and(|id| !exclusive::there(id))
        }

        fn usual(&self) -> bool {
            self.picked.is_none()
        }

        fn stats(&self) -> OutputStats {
            let s = &self.shared;
            OutputStats {
                device: self.device.clone(),
                mix_rate: self.mix_rate,
                mix_channels: self.mix_channels,
                exclusive_bits: None,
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

    /// One that is Siren's alone.
    struct Alone {
        out: exclusive::Output,
        id: String,
        device: String,
        /// It was opened as the one Windows plays to: when that is another one it is given up. Looked at now and then.
        follows: Option<Mutex<Instant>>,
    }

    /// The output at `place` as Windows names it (cpal puts its own word before that).
    fn found(place: Option<&str>) -> Result<(cpal::Device, String, bool), ExclusiveError> {
        let failed = |reason| ExclusiveError::Failed { reason };
        let (device, follows) = find(place).ok_or_else(|| failed("no sound output".to_owned()))?;
        let id = device.id().map_err(|e| failed(e.to_string()))?.id().to_owned();
        Ok((device, id, follows))
    }

    pub fn rates(place: Option<&str>) -> Result<Vec<u32>, ExclusiveError> {
        exclusive::rates_of(&found(place)?.1)
    }

    pub fn alone(sample_rate: u32, ahead_ms: u32, place: Option<&str>) -> Result<Box<dyn Line>, ExclusiveError> {
        let (device, id, follows) = found(place)?;
        Ok(Box::new(Alone {
            out: exclusive::Output::open(&id, sample_rate, ahead_ms)?,
            id,
            device: name(&device),
            follows: follows.then(|| Mutex::new(Instant::now())),
        }))
    }

    const LOOKS: Duration = Duration::from_secs(1);

    impl Line for Alone {
        fn write(&self, samples: &[f32]) -> u32 {
            self.out.feed().write(samples)
        }

        fn heard(&self) -> u64 {
            self.out.heard()
        }

        fn pause(&self) {
            self.out.rest(true);
        }

        fn resume(&self) {
            self.out.rest(false);
        }

        fn clear(&self) {
            self.out.feed().clear();
        }

        fn lost(&self) -> bool {
            if self.out.lost() {
                return true;
            }
            let Some(looked) = &self.follows else { return false };
            let mut looked = looked.lock().unwrap_or_else(PoisonError::into_inner);
            if looked.elapsed() < LOOKS {
                return false;
            }
            *looked = Instant::now();
            let now = cpal::default_host().default_output_device().and_then(|d| d.id().ok());
            now.is_some_and(|now| now.id() != self.id)
        }

        fn gone(&self) -> bool {
            !exclusive::there(&self.id)
        }

        fn usual(&self) -> bool {
            self.follows.is_some()
        }

        fn stats(&self) -> OutputStats {
            let feed = self.out.feed();
            OutputStats {
                device: self.device.clone(),
                mix_rate: self.out.rate,
                mix_channels: CHANNELS as u32,
                exclusive_bits: Some(self.out.number.bits()),
                burst_frames: feed.burst.load(Relaxed),
                first_sound_ms: feed.first_sound_ms(),
                gaps: feed.gaps.load(Relaxed),
                last_error: self.out.last_error(),
            }
        }
    }
}

#[cfg(not(windows))]
mod os {
    use super::{Line, PlacesListener, SoundPlace};
    use crate::DesktopError;
    use crate::exclusive::ExclusiveError;
    use std::sync::Arc;

    const NOT_HERE: &str = "Windows only";

    pub fn places() -> Vec<SoundPlace> {
        Vec::new()
    }

    pub struct Watch;

    impl Watch {
        pub fn begin(_: Arc<dyn PlacesListener>) -> Self {
            Self
        }
    }

    pub fn rates(_: Option<&str>) -> Result<Vec<u32>, ExclusiveError> {
        Err(ExclusiveError::Failed {
            reason: NOT_HERE.to_owned(),
        })
    }

    pub fn shared(_: u32, _: u32, _: Option<&str>) -> Result<Box<dyn Line>, DesktopError> {
        Err(DesktopError::Missing {
            reason: NOT_HERE.to_owned(),
        })
    }

    pub fn alone(_: u32, _: u32, _: Option<&str>) -> Result<Box<dyn Line>, ExclusiveError> {
        Err(ExclusiveError::Failed {
            reason: NOT_HERE.to_owned(),
        })
    }
}

/// With a sound device, which CI's Windows has not: `cargo test -- --ignored --nocapture`. It is heard (a quiet tone).
#[cfg(all(test, windows))]
mod tests {
    use super::*;
    use std::time::{Duration, Instant};

    /// `out` plays a tone of `rate` for `time`; how many frames a second it heard, once it was under way.
    fn plays(out: &SoundOutput, rate: u32, time: Duration) -> f64 {
        let start = Instant::now();
        let (mut at, mut from) = (0u32, None);
        while start.elapsed() < time {
            let tone: Vec<f32> = (0..rate / 100)
                .map(|i| ((at + i) as f32 * 440.0 / rate as f32 * std::f32::consts::TAU).sin() * 0.05)
                .flat_map(|s| [s, s])
                .collect();
            at += out.0.write(&tone);
            std::thread::sleep(Duration::from_millis(5));
            if from.is_none() && out.heard() > u64::from(rate) / 5 {
                from = Some((Instant::now(), out.heard()));
            }
        }
        from.map_or(0.0, |(t, n)| (out.heard() - n) as f64 / t.elapsed().as_secs_f64())
    }

    #[test]
    #[ignore = "needs a sound device"]
    fn this_pcs_output_is_had_alone_at_every_rate_it_takes_and_shared_again_after() {
        println!("outputs {:?}", sound_places());
        let rates = exclusive_rates(None).expect("the device can be had alone");
        println!("rates {rates:?}");
        for rate in rates {
            let out = SoundOutput::open_exclusive(rate, 120, None).expect("a rate it takes");
            let other = SoundOutput::open_exclusive(rate, 120, None).err();
            println!("a second one: {other:?}");
            assert!(matches!(other, Some(ExclusiveError::InUse { .. })));
            let heard = plays(&out, rate, Duration::from_secs(2));
            println!("{rate}: {heard:.0} a second, {:?}", out.stats());
            assert!((heard / f64::from(rate) - 1.0).abs() < 0.03);
            assert!(!out.lost() && !out.gone() && out.stats().gaps == 0);
            // (its rest: what it holds stays)
            out.pause();
            std::thread::sleep(Duration::from_millis(150));
            let stood = out.heard();
            std::thread::sleep(Duration::from_millis(200));
            assert_eq!(out.heard(), stood);
        }
        let out = SoundOutput::open(48_000, 120, None).expect("free for all again");
        println!(
            "shared {:.0} a second, {:?}",
            plays(&out, 48_000, Duration::from_secs(1)),
            out.stats()
        );
    }
}
