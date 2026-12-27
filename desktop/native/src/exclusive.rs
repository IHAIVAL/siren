//! An output of this PC all for Siren (WASAPI's exclusive mode, which cpal does not open): past Windows' mixer, at the rate
//! asked for, in the widest numbers the device takes. While it is open no other program is heard there. What can be decided
//! without Windows stands before `os`, so that it is tested everywhere.

use crate::feed::Feed;
use std::fmt;
use std::time::Duration;

/// Why an output could not be had alone; Windows' own words with it.
#[derive(Debug, Clone, PartialEq, uniffi::Error)]
pub enum ExclusiveError {
    /// Another program has it, and does not let go.
    InUse {
        reason: String,
    },
    /// Its settings in Windows let no program have it alone.
    NotAllowed {
        reason: String,
    },
    /// It takes nothing Siren can hand it.
    NoFormat {
        reason: String,
    },
    Failed {
        reason: String,
    },
}

impl fmt::Display for ExclusiveError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Self::InUse { reason } => write!(f, "in use: {reason}"),
            Self::NotAllowed { reason } => write!(f, "not allowed: {reason}"),
            Self::NoFormat { reason } => write!(f, "no format: {reason}"),
            Self::Failed { reason } => write!(f, "failed: {reason}"),
        }
    }
}

impl std::error::Error for ExclusiveError {}

/// How a sample is written for the device.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) enum Number {
    I32,
    /// 24 bits at the top of 32
    I24In32,
    /// 24 bits in three bytes
    I24,
    I16,
}

impl Number {
    /// The widest first.
    const ALL: [Self; 4] = [Self::I32, Self::I24In32, Self::I24, Self::I16];

    /// How many bits of it count.
    pub(crate) fn bits(self) -> u32 {
        match self {
            Self::I32 => 32,
            Self::I24In32 | Self::I24 => 24,
            Self::I16 => 16,
        }
    }

    pub(crate) fn bytes(self) -> usize {
        match self {
            Self::I32 | Self::I24In32 => 4,
            Self::I24 => 3,
            Self::I16 => 2,
        }
    }
}

/// What a device is asked about.
const RATES: [u32; 8] = [44_100, 48_000, 88_200, 96_000, 176_400, 192_000, 352_800, 384_000];

/// The widest number that `takes` at `rate`.
pub(crate) fn widest(rate: u32, mut takes: impl FnMut(u32, Number) -> bool) -> Option<Number> {
    Number::ALL.into_iter().find(|n| takes(rate, *n))
}

/// The rates it takes in any of them.
pub(crate) fn rates(mut takes: impl FnMut(u32, Number) -> bool) -> Vec<u32> {
    RATES.into_iter().filter(|r| widest(*r, &mut takes).is_some()).collect()
}

/// `samples` as the device takes them, into `out`, which has room for exactly these. A sample that came from 16 or 24 bits is
/// that number again; no more than 24 are in a float.
fn encode(samples: &[f32], number: Number, out: &mut [u8]) {
    const I24_TOP: f32 = 8_388_608.0;
    // (a float too large for the number goes to its end; there is no such sample that was not made louder)
    let i24 = |s: f32| ((s * I24_TOP).round() as i32).clamp(-(1 << 23), (1 << 23) - 1);
    let each = samples.iter().zip(out.chunks_exact_mut(number.bytes()));
    match number {
        Number::I32 => each.for_each(|(s, o)| o.copy_from_slice(&((s * 2_147_483_648.0) as i32).to_le_bytes())),
        Number::I24In32 => each.for_each(|(s, o)| o.copy_from_slice(&(i24(*s) << 8).to_le_bytes())),
        Number::I24 => each.for_each(|(s, o)| o.copy_from_slice(&i24(*s).to_le_bytes()[..3])),
        Number::I16 => each.for_each(|(s, o)| o.copy_from_slice(&((s * 32_768.0).round() as i16).to_le_bytes())),
    }
}

/// One turn of the device's thread: the next sound out of `feed` into `out`, the device's own memory, by way of `block`, which
/// has room for as many samples. The turn is at `now` and what it writes is heard `way` later. Takes no lock and no memory.
fn turn(feed: &Feed, block: &mut [f32], number: Number, out: &mut [u8], now: Duration, way: Duration) {
    feed.fill(block, now, way);
    encode(block, number, out);
}

#[cfg(windows)]
pub(crate) use os::{Com, Output, rates_of, there};

#[cfg(windows)]
mod os {
    use super::{ExclusiveError, Feed, Number, rates, turn, widest};
    use crate::feed::CHANNELS;
    use std::sync::atomic::{AtomicBool, Ordering::Relaxed};
    use std::sync::{Arc, Mutex, PoisonError, mpsc};
    use std::thread::JoinHandle;
    use std::time::{Duration, Instant};
    use windows::Win32::Foundation::{CloseHandle, HANDLE, WAIT_OBJECT_0};
    use windows::Win32::Media::Audio::{
        AUDCLNT_BUFFERFLAGS_SILENT, AUDCLNT_E_BUFFER_SIZE_NOT_ALIGNED, AUDCLNT_E_DEVICE_IN_USE,
        AUDCLNT_E_DEVICE_INVALIDATED, AUDCLNT_E_EXCLUSIVE_MODE_NOT_ALLOWED, AUDCLNT_E_UNSUPPORTED_FORMAT,
        AUDCLNT_SHAREMODE_EXCLUSIVE, AUDCLNT_STREAMFLAGS_EVENTCALLBACK, DEVICE_STATE_ACTIVE, IAudioClient, IAudioClock,
        IAudioRenderClient, IMMDevice, IMMDeviceEnumerator, MMDeviceEnumerator, WAVEFORMATEX, WAVEFORMATEXTENSIBLE,
        WAVEFORMATEXTENSIBLE_0,
    };
    use windows::Win32::System::Com::{
        CLSCTX_ALL, CLSCTX_INPROC_SERVER, COINIT_MULTITHREADED, CoCreateInstance, CoInitializeEx, CoUninitialize,
    };
    use windows::Win32::System::Threading::{
        AvRevertMmThreadCharacteristics, AvSetMmThreadCharacteristicsW, CreateEventW, GetCurrentThread, SetEvent,
        SetThreadPriority, THREAD_PRIORITY_TIME_CRITICAL, WaitForSingleObject,
    };
    use windows::core::{Error, GUID, HRESULT, HSTRING, w};

    /// How long a device may take to answer at its opening, and between two turns; past that it is gone.
    const OPENS: Duration = Duration::from_secs(5);
    const STALLS_MS: u32 = 2_000;
    /// Silence before the first sound: a device that changes its rate swallows what comes first (the phone's SongOut.LEAD_MS).
    const LEAD_MS: u32 = 150;

    const FORMAT_EXTENSIBLE: u16 = 0xFFFE;
    const FORMAT_PCM: u16 = 1;
    const SUBTYPE_PCM: GUID = GUID::from_u128(0x00000001_0000_0010_8000_00aa00389b71);
    const FRONT_LEFT_AND_RIGHT: u32 = 3;

    impl From<Error> for ExclusiveError {
        fn from(e: Error) -> Self {
            let reason = e.to_string();
            match e.code() {
                AUDCLNT_E_DEVICE_IN_USE => Self::InUse { reason },
                AUDCLNT_E_EXCLUSIVE_MODE_NOT_ALLOWED => Self::NotAllowed { reason },
                AUDCLNT_E_UNSUPPORTED_FORMAT => Self::NoFormat { reason },
                _ => Self::Failed { reason },
            }
        }
    }

    /// COM on this thread, for as long as this lives.
    pub(crate) struct Com(bool);

    impl Com {
        pub(crate) fn enter() -> Self {
            // SAFETY: no arguments that point anywhere. (A thread that has it in another way keeps that: nothing here minds.)
            Self(unsafe { CoInitializeEx(None, COINIT_MULTITHREADED) }.is_ok())
        }
    }

    impl Drop for Com {
        fn drop(&mut self) {
            if self.0 {
                // SAFETY: the one that belongs to `enter`; all that COM handed out here was dropped before.
                unsafe { CoUninitialize() };
            }
        }
    }

    /// The output Windows knows as `id`. COM is there on this thread.
    fn device(id: &str) -> Result<IMMDevice, Error> {
        // SAFETY: a COM object made and asked with arguments that live through the calls.
        unsafe {
            let all: IMMDeviceEnumerator = CoCreateInstance(&MMDeviceEnumerator, None, CLSCTX_INPROC_SERVER)?;
            all.GetDevice(&HSTRING::from(id))
        }
    }

    fn client(device: &IMMDevice) -> Result<IAudioClient, Error> {
        // SAFETY: a COM object asked for another; no parameters.
        unsafe { device.Activate(CLSCTX_ALL, None) }
    }

    /// Two channels of `number` at `rate`, as Windows writes it down. `old`: in the way of before Windows 98, which is all some
    /// drivers know (only for numbers that fill their bytes).
    fn format(rate: u32, number: Number, old: bool) -> WAVEFORMATEXTENSIBLE {
        let frame = (CHANNELS * number.bytes()) as u16;
        WAVEFORMATEXTENSIBLE {
            Format: WAVEFORMATEX {
                wFormatTag: if old { FORMAT_PCM } else { FORMAT_EXTENSIBLE },
                nChannels: CHANNELS as u16,
                nSamplesPerSec: rate,
                nAvgBytesPerSec: rate * u32::from(frame),
                nBlockAlign: frame,
                wBitsPerSample: number.bytes() as u16 * 8,
                cbSize: if old {
                    0
                } else {
                    (size_of::<WAVEFORMATEXTENSIBLE>() - size_of::<WAVEFORMATEX>()) as u16
                },
            },
            Samples: WAVEFORMATEXTENSIBLE_0 {
                wValidBitsPerSample: number.bits() as u16,
            },
            dwChannelMask: FRONT_LEFT_AND_RIGHT,
            SubFormat: SUBTYPE_PCM,
        }
    }

    /// The format `client` takes for `number` at `rate`, and in `no` why it took none, where that is more than that.
    fn taken(
        client: &IAudioClient,
        rate: u32,
        number: Number,
        no: &mut Option<HRESULT>,
    ) -> Option<WAVEFORMATEXTENSIBLE> {
        let ways: &[bool] = if number == Number::I24In32 {
            &[false]
        } else {
            &[false, true]
        };
        ways.iter().map(|old| format(rate, number, *old)).find(|f| {
            // SAFETY: a whole format that lives through the call; in this mode Windows names no other one.
            let said = unsafe { client.IsFormatSupported(AUDCLNT_SHAREMODE_EXCLUSIVE, (&raw const *f).cast(), None) };
            if said == AUDCLNT_E_DEVICE_IN_USE || said == AUDCLNT_E_EXCLUSIVE_MODE_NOT_ALLOWED {
                *no = Some(said);
            }
            said.0 == 0
        })
    }

    /// The rates the output `id` takes from one program alone; never none.
    pub(crate) fn rates_of(id: &str) -> Result<Vec<u32>, ExclusiveError> {
        let _com = Com::enter();
        let client = client(&device(id)?)?;
        let mut no = None;
        let all = rates(|rate, number| taken(&client, rate, number, &mut no).is_some());
        if all.is_empty() {
            return Err(Error::from_hresult(no.unwrap_or(AUDCLNT_E_UNSUPPORTED_FORMAT)).into());
        }
        Ok(all)
    }

    /// The output `id` is plugged in and switched on.
    pub(crate) fn there(id: &str) -> bool {
        let _com = Com::enter();
        // SAFETY: a COM object asked; it writes to a place of its own.
        device(id).is_ok_and(|d| unsafe { d.GetState() }.is_ok_and(|s| s == DEVICE_STATE_ACTIVE))
    }

    /// An event of Windows', set by the device whenever it wants sound, and by [`Output`] to end.
    struct Event(HANDLE);

    // SAFETY: a kernel handle, which every thread may wait for and set.
    unsafe impl Send for Event {}
    // SAFETY: as above.
    unsafe impl Sync for Event {}

    impl Drop for Event {
        fn drop(&mut self) {
            // SAFETY: made by CreateEventW, closed once: here.
            let _ = unsafe { CloseHandle(self.0) };
        }
    }

    struct Shared {
        feed: Feed,
        opened: Instant,
        event: Event,
        quit: AtomicBool,
        /// Silence goes out and the feed keeps what it has.
        resting: AtomicBool,
        lost: AtomicBool,
        /// (written when the device's thread is through with it, never in a turn)
        last_error: Mutex<Option<String>>,
    }

    /// An output that is open and Siren's alone. Closed when dropped.
    pub(crate) struct Output {
        shared: Arc<Shared>,
        thread: Option<JoinHandle<()>>,
        pub rate: u32,
        pub number: Number,
    }

    impl Output {
        /// `id`: as Windows names it. `rate`: one of [`rates_of`].
        pub fn open(id: &str, rate: u32, ahead_ms: u32) -> Result<Self, ExclusiveError> {
            let shared = Arc::new(Shared {
                feed: Feed::new(rate, ahead_ms),
                opened: Instant::now(),
                // SAFETY: an event of this process, without a name; it goes back to unset by itself.
                event: Event(unsafe { CreateEventW(None, false, false, None) }?),
                quit: AtomicBool::new(false),
                resting: AtomicBool::new(false),
                lost: AtomicBool::new(false),
                last_error: Mutex::new(None),
            });
            let (tell, told) = mpsc::channel();
            let (own, id) = (shared.clone(), id.to_owned());
            // (what COM hands out for the stream stays on the thread that uses it)
            let thread = std::thread::Builder::new()
                .name("siren-exclusive".to_owned())
                .spawn(move || {
                    let _com = Com::enter();
                    let made = device(&id)
                        .map_err(ExclusiveError::from)
                        .and_then(|d| Stream::start(&d, rate, &own.event));
                    match made {
                        Ok(stream) => {
                            let _ = tell.send(Ok(stream.number));
                            if let Err(e) = stream.play(&own) {
                                *own.last_error.lock().unwrap_or_else(PoisonError::into_inner) = Some(e.to_string());
                                own.lost.store(true, Relaxed);
                            }
                        }
                        Err(e) => drop(tell.send(Err(e))),
                    }
                })
                .map_err(|e| ExclusiveError::Failed { reason: e.to_string() })?;
            let number = told.recv_timeout(OPENS).unwrap_or_else(|e| {
                // (its thread ends by itself if the device ever answers)
                shared.quit.store(true, Relaxed);
                Err(ExclusiveError::Failed { reason: e.to_string() })
            })?;
            Ok(Self {
                shared,
                thread: Some(thread),
                rate,
                number,
            })
        }

        pub fn feed(&self) -> &Feed {
            &self.shared.feed
        }

        pub fn heard(&self) -> u64 {
            self.shared.feed.heard(self.shared.opened.elapsed())
        }

        pub fn rest(&self, on: bool) {
            self.shared.resting.store(on, Relaxed);
        }

        pub fn lost(&self) -> bool {
            self.shared.lost.load(Relaxed)
        }

        pub fn last_error(&self) -> Option<String> {
            self.shared
                .last_error
                .lock()
                .unwrap_or_else(PoisonError::into_inner)
                .clone()
        }
    }

    impl Drop for Output {
        fn drop(&mut self) {
            self.shared.quit.store(true, Relaxed);
            // SAFETY: the event lives as long as `shared`.
            let _ = unsafe { SetEvent(self.shared.event.0) };
            if let Some(t) = self.thread.take() {
                let _ = t.join();
            }
        }
    }

    /// The device's side, on the thread that hands it sound.
    struct Stream {
        client: IAudioClient,
        render: IAudioRenderClient,
        clock: IAudioClock,
        rate: u32,
        number: Number,
        /// What the device wants at every turn.
        frames: u32,
    }

    impl Stream {
        fn start(device: &IMMDevice, rate: u32, event: &Event) -> Result<Self, ExclusiveError> {
            let asked = client(device)?;
            let (mut no, mut found) = (None, None);
            let number = widest(rate, |rate, number| {
                found = taken(&asked, rate, number, &mut no);
                found.is_some()
            });
            let (Some(number), Some(format)) = (number, found) else {
                return Err(Error::from_hresult(no.unwrap_or(AUDCLNT_E_UNSUPPORTED_FORMAT)).into());
            };
            let mut usual = 0;
            // SAFETY: writes to `usual` only.
            unsafe { asked.GetDevicePeriod(Some(&mut usual), None) }?;
            // (twice the usual turn is easier on a busy PC, and nothing here waits for it to be short; not every driver has the room)
            let client = initialized(device, &format, usual * 2).or_else(|e| match e.code() {
                AUDCLNT_E_DEVICE_IN_USE | AUDCLNT_E_EXCLUSIVE_MODE_NOT_ALLOWED => Err(e),
                _ => initialized(device, &format, usual),
            })?;
            // SAFETY: COM objects of this thread; the event lives longer than the stream (`Shared` holds it).
            unsafe {
                client.SetEventHandle(event.0)?;
                Ok(Self {
                    render: client.GetService()?,
                    clock: client.GetService()?,
                    frames: client.GetBufferSize()?,
                    client,
                    rate,
                    number,
                })
            }
        }

        /// Hands the device sound until [`Output`] is dropped, or until the device fails.
        fn play(&self, own: &Shared) -> Result<(), Error> {
            let _first = First::new();
            let mut block = vec![0.0; self.frames as usize * CHANNELS];
            let bytes = block.len() * self.number.bytes();
            let mut lead = u64::from(self.rate / 1000 * LEAD_MS);
            // SAFETY: a COM object of this thread.
            let clock = unsafe { self.clock.GetFrequency() }.unwrap_or(0);
            // SAFETY: as Windows asks for it: the whole buffer is handed over (as silence) before the stream starts.
            unsafe {
                self.render.GetBuffer(self.frames)?;
                self.render
                    .ReleaseBuffer(self.frames, AUDCLNT_BUFFERFLAGS_SILENT.0 as u32)?;
                self.client.Start()?;
            }
            let mut written = u64::from(self.frames);
            let ended = loop {
                // SAFETY: the event lives as long as `own`.
                let woken = unsafe { WaitForSingleObject(own.event.0, STALLS_MS) };
                if own.quit.load(Relaxed) {
                    break Ok(());
                }
                if woken != WAIT_OBJECT_0 {
                    break Err(Error::new(AUDCLNT_E_DEVICE_INVALIDATED, "it asks for no more sound"));
                }
                // SAFETY: of the memory Windows names, `frames` frames are this turn's to write until ReleaseBuffer.
                let done = unsafe {
                    self.render.GetBuffer(self.frames).and_then(|p| {
                        if lead > 0 || own.resting.load(Relaxed) {
                            lead = lead.saturating_sub(self.frames.into());
                            return self
                                .render
                                .ReleaseBuffer(self.frames, AUDCLNT_BUFFERFLAGS_SILENT.0 as u32);
                        }
                        let out = std::slice::from_raw_parts_mut(p, bytes);
                        turn(
                            &own.feed,
                            &mut block,
                            self.number,
                            out,
                            own.opened.elapsed(),
                            self.way(clock, written),
                        );
                        self.render.ReleaseBuffer(self.frames, 0)
                    })
                };
                if let Err(e) = done {
                    break Err(e);
                }
                written += u64::from(self.frames);
            };
            // SAFETY: a COM object of this thread.
            let _ = unsafe { self.client.Stop() };
            ended
        }

        /// How long after now a frame is heard that has `written` before it, by the device's own `clock` (its steps a second).
        fn way(&self, clock: u64, written: u64) -> Duration {
            let mut at = 0;
            // SAFETY: writes to `at` only.
            let said = unsafe { self.clock.GetPosition(&mut at, None) };
            let left = written as f64 / f64::from(self.rate) - at as f64 / clock as f64;
            let turn = f64::from(self.frames) / f64::from(self.rate);
            // (a clock that does not run, or none: what is written now sounds after the turn before it)
            let left = if said.is_ok() && left.is_finite() { left } else { turn };
            Duration::from_secs_f64(left.clamp(0.0, 1.0))
        }
    }

    /// A client of `device` alone, whose turns take `period` (in 100 ns), or what the device makes of that.
    fn initialized(device: &IMMDevice, format: &WAVEFORMATEXTENSIBLE, period: i64) -> Result<IAudioClient, Error> {
        let start = |period: i64| {
            let c = client(device)?;
            // SAFETY: a whole format that lives through the call; no session of its own.
            let done = unsafe {
                c.Initialize(
                    AUDCLNT_SHAREMODE_EXCLUSIVE,
                    AUDCLNT_STREAMFLAGS_EVENTCALLBACK,
                    period,
                    period,
                    (&raw const *format).cast(),
                    None,
                )
            };
            Ok::<_, Error>((c, done))
        };
        let (c, done) = start(period)?;
        match done {
            // (the length it would take is known then, and a new client is to ask for that: Microsoft's IAudioClient::Initialize)
            Err(e) if e.code() == AUDCLNT_E_BUFFER_SIZE_NOT_ALIGNED => {
                // SAFETY: a COM object of this thread.
                let frames = unsafe { c.GetBufferSize() }?;
                let rate = format.Format.nSamplesPerSec;
                let (c, done) = start((f64::from(frames) * 1e7 / f64::from(rate)).round() as i64)?;
                done.map(|()| c)
            }
            done => done.map(|()| c),
        }
    }

    /// This thread goes before others, as Windows does it for sound, for as long as this lives.
    struct First(Option<HANDLE>);

    impl First {
        fn new() -> Self {
            let mut task = 0;
            // SAFETY: a name that stays, and a number to write to.
            let first = unsafe { AvSetMmThreadCharacteristicsW(w!("Pro Audio"), &mut task) }.ok();
            if first.is_none() {
                // SAFETY: this thread itself.
                let _ = unsafe { SetThreadPriority(GetCurrentThread(), THREAD_PRIORITY_TIME_CRITICAL) };
            }
            Self(first)
        }
    }

    impl Drop for First {
        fn drop(&mut self) {
            if let Some(h) = self.0 {
                // SAFETY: what AvSetMmThreadCharacteristicsW gave this thread.
                let _ = unsafe { AvRevertMmThreadCharacteristics(h) };
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::counting::taken_by;

    /// A made-up device: the rates it takes in each number.
    type Device = [(Number, &'static [u32])];

    fn takes(d: &Device) -> impl FnMut(u32, Number) -> bool {
        |rate, number| d.iter().any(|(n, rates)| *n == number && rates.contains(&rate))
    }

    #[test]
    fn a_device_is_opened_in_the_widest_number_it_takes_at_the_rate() {
        // (the user's DAC: no 88.2, 176.4 and 352.8)
        const FIVE: &[u32] = &[44_100, 48_000, 96_000, 192_000, 384_000];
        let rhodium: &Device = &[(Number::I32, FIVE), (Number::I24, FIVE), (Number::I16, FIVE)];
        assert_eq!(rates(takes(rhodium)), FIVE);
        assert_eq!(widest(44_100, takes(rhodium)), Some(Number::I32));
        assert_eq!(widest(88_200, takes(rhodium)), None);

        // (a laptop's own: 24 bits up to 192, 16 at CD's rate only, one of them in four bytes)
        let own: &Device = &[
            (Number::I16, &[44_100, 48_000, 96_000]),
            (Number::I24In32, &[48_000, 96_000, 192_000]),
            (Number::I24, &[88_200]),
        ];
        assert_eq!(rates(takes(own)), [44_100, 48_000, 88_200, 96_000, 192_000]);
        assert_eq!(
            [44_100, 48_000, 88_200, 192_000].map(|r| widest(r, takes(own))),
            [
                Some(Number::I16),
                Some(Number::I24In32),
                Some(Number::I24),
                Some(Number::I24In32)
            ]
        );
        assert_eq!(rates(takes(&[])), [0; 0]);
    }

    #[test]
    fn every_16_and_24_bit_sample_is_the_same_number_again() {
        let read = |b: &[u8], n: Number| match n {
            Number::I32 | Number::I24In32 => i32::from_le_bytes([b[0], b[1], b[2], b[3]]),
            Number::I24 => i32::from_le_bytes([0, b[0], b[1], b[2]]),
            Number::I16 => i32::from(i16::from_le_bytes([b[0], b[1]])) << 16,
        };
        let cd: Vec<i32> = (-32_768..=32_767).map(|v| v << 16).collect();
        let fine: Vec<i32> = (-(1 << 23)..1 << 23)
            .step_by(97)
            .chain([(1 << 23) - 1])
            .map(|v| v << 8)
            .collect();
        for (song, numbers) in [(&cd, &Number::ALL[..]), (&fine, &Number::ALL[..3])] {
            // (as symphonia makes floats of them)
            let samples: Vec<f32> = song.iter().map(|v| (f64::from(*v) / 2_147_483_648.0) as f32).collect();
            for n in numbers {
                let mut out = vec![9; samples.len() * n.bytes()];
                encode(&samples, *n, &mut out);
                assert!(out.chunks(n.bytes()).zip(song).all(|(b, v)| read(b, *n) == *v), "{n:?}");
            }
        }
        for n in Number::ALL {
            let mut out = vec![9; 4 * n.bytes()];
            encode(&[1.0, 7.0, -7.0, f32::NAN], n, &mut out);
            let [top, over, under, none] = [0, 1, 2, 3].map(|i| read(&out[i * n.bytes()..], n));
            assert!(
                top == over && top > 0x7FFE_FFFF && under == i32::MIN && none == 0,
                "{n:?}"
            );
        }
    }

    #[test]
    fn a_turn_of_the_devices_thread_takes_no_memory() {
        let feed = Feed::new(48_000, 120);
        feed.write(&[0.5; 2 * 960]);
        let mut block = [0.0; 2 * 480];
        for n in Number::ALL {
            let mut out = vec![9; block.len() * n.bytes()];
            // (one with sound, one the sound ends in, and one without)
            let taken = taken_by(|| {
                for t in 0..3 {
                    turn(
                        &feed,
                        &mut block,
                        n,
                        &mut out,
                        Duration::from_millis(t * 10),
                        Duration::from_millis(20),
                    );
                }
            });
            assert_eq!(taken, 0, "{n:?}");
            assert!(out.iter().all(|b| *b == 0), "silence at the end");
            feed.write(&[0.5; 2 * 700]);
        }
        assert!(
            taken_by(|| drop(std::hint::black_box(vec![1u8; 16]))) > 0,
            "the count counts"
        );
    }
}
