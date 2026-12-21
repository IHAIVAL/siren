//! Way (가): the core opens the phone's output itself. AAudio asks for sound on its own real-time thread; when the output
//! goes away (Bluetooth on or off), AAudio ends the stream and a new one is opened where the sound stopped.
#![cfg_attr(not(target_os = "android"), allow(dead_code))]

use super::OutputTestError;
use super::wav::WavFile;
use std::sync::atomic::{AtomicU64, Ordering::Relaxed};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError, Weak};
use std::time::Duration;
use sys::Stream;

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct AaudioStats {
    pub sample_rate: i32,
    pub frames_per_burst: i32,
    pub buffer_frames: i32,
    pub session_id: i32,
    pub device_id: i32,
    /// Times the output ran dry, over every stream opened so far.
    pub underruns: i32,
    /// From writing a frame to hearing it; none before the output reports it.
    pub latency_ms: Option<f64>,
    /// New streams opened after the first (an output that went away, or another one picked).
    pub reopened: u32,
    pub last_error: Option<String>,
}

/// Plays a [`WavFile`] round and round through AAudio.
#[derive(uniffi::Object)]
pub struct AaudioPlayer(Arc<Player>);

pub(super) struct Player {
    wav: Arc<WavFile>,
    session_id: i32,
    /// The next frame the callback hands over. Only this is shared with the real-time thread.
    cursor: AtomicU64,
    state: Mutex<State>,
    me: Weak<Player>,
}

#[derive(Default)]
struct State {
    stream: Option<Stream>,
    /// The song's frame the current stream began with.
    base: u64,
    device_id: i32,
    playing: bool,
    closed: bool,
    past_underruns: i32,
    reopened: u32,
    last_error: Option<String>,
}

#[uniffi::export]
impl AaudioPlayer {
    /// `session_id`: from `AudioManager.generateAudioSessionId()`, so the phone's equalizer can take hold of it.
    /// `device_id`: an `AudioDeviceInfo` id, 0 for where the system sends music.
    #[uniffi::constructor]
    pub fn open(wav: Arc<WavFile>, session_id: i32, device_id: i32) -> Result<Arc<Self>, OutputTestError> {
        let player = Arc::new_cyclic(|me| Player {
            wav,
            session_id,
            cursor: AtomicU64::new(0),
            state: Mutex::new(State {
                device_id,
                ..State::default()
            }),
            me: me.clone(),
        });
        player.reopen(&mut player.lock())?;
        Ok(Arc::new(Self(player)))
    }

    pub fn play(&self) -> Result<(), OutputTestError> {
        let mut s = self.0.lock();
        s.playing = true;
        s.stream.as_ref().map_or(Ok(()), Stream::start)
    }

    pub fn pause(&self) -> Result<(), OutputTestError> {
        let mut s = self.0.lock();
        s.playing = false;
        s.stream.as_ref().map_or(Ok(()), Stream::pause)
    }

    /// Moves to another output (0: where the system sends music), going on from the same place.
    pub fn set_device(&self, device_id: i32) -> Result<(), OutputTestError> {
        let mut s = self.0.lock();
        s.device_id = device_id;
        self.0.reopen(&mut s)
    }

    /// Frames of the song that reached the output so far (rounds included).
    pub fn played(&self) -> u64 {
        self.0.lock().played()
    }

    pub fn stats(&self) -> AaudioStats {
        let s = self.0.lock();
        let now = |f: fn(&Stream) -> i32| s.stream.as_ref().map_or(0, f);
        AaudioStats {
            sample_rate: now(Stream::sample_rate),
            frames_per_burst: now(Stream::frames_per_burst),
            buffer_frames: now(Stream::buffer_frames),
            session_id: now(Stream::session_id),
            device_id: now(Stream::device_id),
            underruns: s.past_underruns + now(Stream::underruns),
            latency_ms: s.stream.as_ref().and_then(Stream::latency_ms),
            reopened: s.reopened,
            last_error: s.last_error.clone(),
        }
    }

    /// Ends the sound for good. (Kotlin's own `close()` only lets go of the handle.)
    pub fn stop(&self) {
        let mut s = self.0.lock();
        s.closed = true;
        s.playing = false;
        s.let_go();
    }
}

impl State {
    fn played(&self) -> u64 {
        self.base + self.stream.as_ref().map_or(0, |x| x.frames_read().max(0) as u64)
    }

    /// Closes the stream, keeping how far it got.
    fn let_go(&mut self) {
        self.base = self.played();
        if let Some(old) = self.stream.take() {
            self.past_underruns += old.underruns();
        }
    }
}

impl Player {
    fn lock(&self) -> MutexGuard<'_, State> {
        self.state.lock().unwrap_or_else(PoisonError::into_inner)
    }

    fn reopen(&self, s: &mut State) -> Result<(), OutputTestError> {
        if s.closed {
            return Ok(());
        }
        let first = s.stream.is_none() && s.reopened == 0 && s.last_error.is_none();
        s.let_go();
        // (what the old stream had taken but not played is played again by the new one)
        self.cursor.store(s.base, Relaxed);
        let opened =
            Stream::open(self, s.device_id).and_then(|new| if s.playing { new.start().map(|()| new) } else { Ok(new) });
        match opened {
            Ok(new) => {
                s.stream = Some(new);
                s.reopened += u32::from(!first);
                Ok(())
            }
            Err(e) => {
                s.last_error = Some(e.to_string());
                Err(e)
            }
        }
    }

    /// The real-time thread wants `out` filled: no lock, no allocation, nothing that can panic.
    fn fill(&self, out: &mut [i16]) {
        let frames = out.len() as u64 / u64::from(self.wav.info.channels);
        self.wav.fill(self.cursor.fetch_add(frames, Relaxed), out);
    }

    /// AAudio ended the stream. It must not be closed on the thread that says so.
    fn lost(&self, reason: String) {
        let Some(me) = self.me.upgrade() else { return };
        std::thread::spawn(move || {
            me.lock().last_error = Some(reason);
            for wait in [0, 50, 100, 200, 400, 800] {
                std::thread::sleep(Duration::from_millis(wait));
                if me.reopen(&mut me.lock()).is_ok() {
                    return;
                }
            }
        });
    }
}

impl Drop for Player {
    fn drop(&mut self) {
        // before the song goes: the callback reads it until the stream is closed
        self.lock().let_go();
    }
}

#[cfg(target_os = "android")]
mod sys {
    //! The part of <aaudio/AAudio.h> used here, by hand: a handful of calls, all there since Android 9 (the app needs 12).
    use super::{OutputTestError, Player};
    use std::ffi::{CStr, c_char, c_void};
    use std::ptr::null_mut;

    #[repr(C)]
    struct RawBuilder([u8; 0]);
    #[repr(C)]
    struct RawStream([u8; 0]);

    type DataCallback = unsafe extern "C" fn(*mut RawStream, *mut c_void, *mut c_void, i32) -> i32;
    type ErrorCallback = unsafe extern "C" fn(*mut RawStream, *mut c_void, i32);

    const OK: i32 = 0;
    const FORMAT_PCM_I16: i32 = 1;
    const PERFORMANCE_MODE_NONE: i32 = 10;
    const USAGE_MEDIA: i32 = 1;
    const CONTENT_TYPE_MUSIC: i32 = 2;
    const CALLBACK_CONTINUE: i32 = 0;
    const CLOCK_MONOTONIC: i32 = 1;

    #[link(name = "aaudio")]
    unsafe extern "C" {
        fn AAudio_convertResultToText(result: i32) -> *const c_char;
        fn AAudio_createStreamBuilder(builder: *mut *mut RawBuilder) -> i32;
        fn AAudioStreamBuilder_setDeviceId(b: *mut RawBuilder, id: i32);
        fn AAudioStreamBuilder_setSampleRate(b: *mut RawBuilder, rate: i32);
        fn AAudioStreamBuilder_setChannelCount(b: *mut RawBuilder, count: i32);
        fn AAudioStreamBuilder_setFormat(b: *mut RawBuilder, format: i32);
        fn AAudioStreamBuilder_setBufferCapacityInFrames(b: *mut RawBuilder, frames: i32);
        fn AAudioStreamBuilder_setPerformanceMode(b: *mut RawBuilder, mode: i32);
        fn AAudioStreamBuilder_setUsage(b: *mut RawBuilder, usage: i32);
        fn AAudioStreamBuilder_setContentType(b: *mut RawBuilder, kind: i32);
        fn AAudioStreamBuilder_setSessionId(b: *mut RawBuilder, id: i32);
        fn AAudioStreamBuilder_setDataCallback(b: *mut RawBuilder, f: DataCallback, user: *mut c_void);
        fn AAudioStreamBuilder_setErrorCallback(b: *mut RawBuilder, f: ErrorCallback, user: *mut c_void);
        fn AAudioStreamBuilder_openStream(b: *mut RawBuilder, stream: *mut *mut RawStream) -> i32;
        fn AAudioStreamBuilder_delete(b: *mut RawBuilder) -> i32;
        fn AAudioStream_close(s: *mut RawStream) -> i32;
        fn AAudioStream_requestStart(s: *mut RawStream) -> i32;
        fn AAudioStream_requestPause(s: *mut RawStream) -> i32;
        fn AAudioStream_getBufferSizeInFrames(s: *mut RawStream) -> i32;
        fn AAudioStream_getFramesPerBurst(s: *mut RawStream) -> i32;
        fn AAudioStream_getXRunCount(s: *mut RawStream) -> i32;
        fn AAudioStream_getSampleRate(s: *mut RawStream) -> i32;
        fn AAudioStream_getDeviceId(s: *mut RawStream) -> i32;
        fn AAudioStream_getSessionId(s: *mut RawStream) -> i32;
        fn AAudioStream_getFramesWritten(s: *mut RawStream) -> i64;
        fn AAudioStream_getFramesRead(s: *mut RawStream) -> i64;
        fn AAudioStream_getTimestamp(s: *mut RawStream, clock: i32, frame: *mut i64, nanos: *mut i64) -> i32;
    }

    unsafe extern "C" {
        fn clock_gettime(clock: i32, time: *mut [i64; 2]) -> i32;
    }

    fn check(result: i32) -> Result<(), OutputTestError> {
        if result >= OK {
            Ok(())
        } else {
            Err(OutputTestError::Output { reason: name(result) })
        }
    }

    fn name(result: i32) -> String {
        // SAFETY: AAudio returns a static string for every value.
        unsafe { CStr::from_ptr(AAudio_convertResultToText(result)) }
            .to_string_lossy()
            .into_owned()
    }

    unsafe extern "C" fn on_data(_: *mut RawStream, user: *mut c_void, audio: *mut c_void, frames: i32) -> i32 {
        // SAFETY: `user` is the Player that owns this stream (Stream::open); `audio` holds `frames` 16-bit frames.
        unsafe {
            let p = &*user.cast::<Player>();
            p.fill(std::slice::from_raw_parts_mut(
                audio.cast(),
                frames as usize * p.wav.info.channels as usize,
            ));
        }
        CALLBACK_CONTINUE
    }

    unsafe extern "C" fn on_error(_: *mut RawStream, user: *mut c_void, error: i32) {
        // SAFETY: as in on_data.
        unsafe { &*user.cast::<Player>() }.lost(name(error));
    }

    /// An open stream; dropping it closes it, after which AAudio calls back no more.
    pub struct Stream(*mut RawStream);

    // SAFETY: AAudio streams may be used from any thread; the Player's lock keeps the calls apart.
    unsafe impl Send for Stream {}

    impl Drop for Stream {
        fn drop(&mut self) {
            unsafe { AAudioStream_close(self.0) };
        }
    }

    // SAFETY, for every call on `self.0` below: the stream is open until it is dropped.
    impl Stream {
        /// `player` keeps the stream inside itself, so it outlives the callbacks that point at it.
        pub fn open(player: &Player, device_id: i32) -> Result<Self, OutputTestError> {
            let user = std::ptr::from_ref(player).cast_mut().cast::<c_void>();
            let rate = player.wav.info.sample_rate as i32;
            let mut b = null_mut();
            let mut s = null_mut();
            // SAFETY: plain calls on a builder made here; both callbacks match the header's signatures.
            unsafe {
                check(AAudio_createStreamBuilder(&mut b))?;
                AAudioStreamBuilder_setDeviceId(b, device_id);
                AAudioStreamBuilder_setSampleRate(b, rate);
                AAudioStreamBuilder_setChannelCount(b, player.wav.info.channels as i32);
                AAudioStreamBuilder_setFormat(b, FORMAT_PCM_I16);
                // (music, not a game: a quarter of a second of room, as the AudioTrack way has, and no low-latency path)
                AAudioStreamBuilder_setBufferCapacityInFrames(b, rate / 4);
                AAudioStreamBuilder_setPerformanceMode(b, PERFORMANCE_MODE_NONE);
                AAudioStreamBuilder_setUsage(b, USAGE_MEDIA);
                AAudioStreamBuilder_setContentType(b, CONTENT_TYPE_MUSIC);
                AAudioStreamBuilder_setSessionId(b, player.session_id);
                AAudioStreamBuilder_setDataCallback(b, on_data, user);
                AAudioStreamBuilder_setErrorCallback(b, on_error, user);
                let r = AAudioStreamBuilder_openStream(b, &mut s);
                AAudioStreamBuilder_delete(b);
                check(r)?;
            }
            Ok(Self(s))
        }

        pub fn start(&self) -> Result<(), OutputTestError> {
            check(unsafe { AAudioStream_requestStart(self.0) })
        }

        pub fn pause(&self) -> Result<(), OutputTestError> {
            check(unsafe { AAudioStream_requestPause(self.0) })
        }

        pub fn sample_rate(&self) -> i32 {
            unsafe { AAudioStream_getSampleRate(self.0) }
        }

        pub fn frames_per_burst(&self) -> i32 {
            unsafe { AAudioStream_getFramesPerBurst(self.0) }
        }

        pub fn buffer_frames(&self) -> i32 {
            unsafe { AAudioStream_getBufferSizeInFrames(self.0) }
        }

        pub fn session_id(&self) -> i32 {
            unsafe { AAudioStream_getSessionId(self.0) }
        }

        pub fn device_id(&self) -> i32 {
            unsafe { AAudioStream_getDeviceId(self.0) }
        }

        pub fn underruns(&self) -> i32 {
            unsafe { AAudioStream_getXRunCount(self.0) }.max(0)
        }

        pub fn frames_read(&self) -> i64 {
            unsafe { AAudioStream_getFramesRead(self.0) }
        }

        pub fn latency_ms(&self) -> Option<f64> {
            let (mut frame, mut at, mut now) = (0i64, 0i64, [0i64; 2]);
            // SAFETY: out-pointers to locals; `now` is a 64-bit struct timespec.
            let r = unsafe {
                clock_gettime(CLOCK_MONOTONIC, &mut now);
                AAudioStream_getTimestamp(self.0, CLOCK_MONOTONIC, &mut frame, &mut at)
            };
            if r != OK {
                return None;
            }
            let since = (now[0] * 1_000_000_000 + now[1] - at) as f64 / 1e6;
            let ahead = unsafe { AAudioStream_getFramesWritten(self.0) } - frame;
            Some(ahead as f64 * 1000.0 / f64::from(self.sample_rate()) - since)
        }
    }
}

#[cfg(not(target_os = "android"))]
mod sys {
    //! No AAudio here: a player can't be opened, and the same bindings come out on every system.
    use super::{OutputTestError, Player};

    pub enum Stream {}

    impl Stream {
        pub fn open(_: &Player, _: i32) -> Result<Self, OutputTestError> {
            Err(OutputTestError::Output {
                reason: "AAudio is Android's".to_owned(),
            })
        }
        pub fn start(&self) -> Result<(), OutputTestError> {
            match *self {}
        }
        pub fn pause(&self) -> Result<(), OutputTestError> {
            match *self {}
        }
        pub fn sample_rate(&self) -> i32 {
            match *self {}
        }
        pub fn frames_per_burst(&self) -> i32 {
            match *self {}
        }
        pub fn buffer_frames(&self) -> i32 {
            match *self {}
        }
        pub fn session_id(&self) -> i32 {
            match *self {}
        }
        pub fn device_id(&self) -> i32 {
            match *self {}
        }
        pub fn underruns(&self) -> i32 {
            match *self {}
        }
        pub fn frames_read(&self) -> i64 {
            match *self {}
        }
        pub fn latency_ms(&self) -> Option<f64> {
            match *self {}
        }
    }
}
