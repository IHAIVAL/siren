//! The sound engine (siren-audio) as the app drives it: songs opened from a file or from Kotlin's own bytes, and the
//! mixed samples for the output Kotlin opened.

use crate::folders::ServerStream;
use crate::hold;
use crate::net::SourceNet;
use siren_audio::gain::{self, Curve};
use siren_audio::source::{FileSource, Held, Source};
use siren_audio::tags::{self, Tags};
use siren_audio::{Came, Engine, Events, Mixer, Voice};
use siren_sources::clips;
use std::io;
use std::sync::{Arc, Mutex};

#[derive(Debug, uniffi::Error)]
pub enum SoundReadError {
    Failed { reason: String },
}

impl std::fmt::Display for SoundReadError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        let Self::Failed { reason } = self;
        f.write_str(reason)
    }
}

impl std::error::Error for SoundReadError {}

impl From<uniffi::UnexpectedUniFFICallbackError> for SoundReadError {
    fn from(e: uniffi::UnexpectedUniFFICallbackError) -> Self {
        Self::Failed { reason: e.reason }
    }
}

/// A song's bytes held by Kotlin: a stream's ranges, a music server's file.
#[uniffi::export(with_foreign)]
pub trait SoundSource: Send + Sync {
    /// Called first and once, where waiting is no harm; answers how many bytes there are.
    fn open(&self) -> Result<u64, SoundReadError>;
    /// Up to `len` bytes from `at` on; none at the end.
    fn read(&self, at: u64, len: u32) -> Result<Vec<u8>, SoundReadError>;
}

/// What becomes of a song. Told on the engine's threads: nothing here may take long.
#[uniffi::export(with_foreign)]
pub trait SoundEvents: Send + Sync {
    fn ready(&self);
    fn ended(&self);
    fn failed(&self, why: String);
    /// Not a format read here: the phone's own player may know it.
    fn unsupported(&self, why: String);
}

struct Told(Arc<dyn SoundEvents>);

impl Events for Told {
    fn ready(&self) {
        self.0.ready();
    }
    fn ended(&self) {
        self.0.ended();
    }
    fn failed(&self, why: String) {
        self.0.failed(why);
    }
    fn unsupported(&self, why: String) {
        self.0.unsupported(why);
    }
}

/// What becomes of a voice fed from a pipe ([`SoundEngine::open_pipe`]). Told on the engine's threads; what is told on the one
/// that reads the pipe (all but `ended`) holds it up until it returns.
#[uniffi::export(with_foreign)]
pub trait PipeEvents: Send + Sync {
    /// The pipe is being read. First, once.
    fn ready(&self);
    /// There is something to be heard from now on: to be played (told again when the output may have come to rest in
    /// between). Or it stands still where it is.
    fn flows(&self, on: bool);
    /// What was not heard yet is not to be heard any more: what the output holds of it is for the caller to throw away.
    fn flushed(&self);
    /// All that came was heard; more may come. ([`PipeCame::flows`] says whether it has by the time this is read.)
    fn ended(&self);
    /// The pipe could not be opened, or what came through it makes no sense: nothing more is read.
    fn failed(&self, why: String);
    /// The sound has a format that is not taken, or there are no such pipes here: nothing more is read.
    fn unsupported(&self, why: String);
}

struct Piped(Arc<dyn PipeEvents>);

impl Events for Piped {
    fn ready(&self) {
        self.0.ready();
    }
    fn ended(&self) {
        self.0.ended();
    }
    fn failed(&self, why: String) {
        self.0.failed(why);
    }
    fn unsupported(&self, why: String) {
        self.0.unsupported(why);
    }
    fn flows(&self, on: bool) {
        self.0.flows(on);
    }
    fn flushed(&self) {
        self.0.flushed();
    }
}

struct Foreign {
    src: Arc<dyn SoundSource>,
    len: u64,
}

impl Source for Foreign {
    fn read_at(&self, pos: u64, buf: &mut [u8]) -> io::Result<usize> {
        if pos >= self.len || buf.is_empty() {
            return Ok(0);
        }
        let len = u32::try_from(buf.len()).unwrap_or(u32::MAX);
        let b = self.src.read(pos, len).map_err(|e| io::Error::other(e.to_string()))?;
        let n = b.len().min(buf.len());
        buf[..n].copy_from_slice(&b[..n]);
        Ok(n)
    }

    fn len(&self) -> u64 {
        self.len
    }
}

#[derive(uniffi::Record)]
pub struct SoundFill {
    /// Frames written; none when the rate changed.
    pub frames: u32,
    /// Frames a second of what comes next.
    pub rate: u32,
    /// Something plays, or waits for its samples.
    pub playing: bool,
    /// Every frame is the sample of one song as it was decoded: nothing was changed, added or left out by the engine.
    pub plain: bool,
}

#[derive(uniffi::Object)]
pub struct SoundEngine {
    engine: Arc<Engine>,
    /// (only the output's thread takes it, so it never waits)
    mixer: Mutex<Mixer>,
}

#[uniffi::export]
impl SoundEngine {
    #[uniffi::constructor]
    pub fn new(rate: u32) -> Arc<Self> {
        let (engine, mixer) = Engine::new(rate);
        Arc::new(Self {
            engine,
            mixer: Mutex::new(mixer),
        })
    }

    /// Mixes the next `frames` into the memory at `address`: room for two 32-bit floats a frame, the output's own buffer,
    /// which must stay where it is until this returns.
    pub fn fill(&self, address: u64, frames: u32) -> SoundFill {
        // SAFETY: the caller hands the address of a direct ByteBuffer it holds, of at least `frames` frames and aligned
        // to 4 (Kotlin's SongOut, the only caller), and nothing else touches it during the call.
        let buf = unsafe { std::slice::from_raw_parts_mut(address as *mut f32, frames as usize * 2) };
        let f = hold(&self.mixer).fill(buf);
        SoundFill {
            frames: f.frames as u32,
            rate: f.rate,
            playing: f.playing,
            plain: f.plain,
        }
    }

    /// Frames mixed since the start.
    pub fn mixed(&self) -> u64 {
        self.engine.mixed()
    }

    /// To be called often while the output runs, with how many of the mixed frames were heard.
    pub fn tend(&self, heard: u64) {
        self.engine.tend(heard);
    }

    /// The output takes sound at these rates only (none: at any); the core makes songs of another one fit, also those that
    /// are open, which go on where they are. `heard` as in [`SoundEngine::tend`].
    pub fn takes(&self, rates: Vec<u32>, heard: u64) {
        self.engine.takes(&rates, heard);
    }

    /// The output threw away what it had not played.
    pub fn cut(&self) {
        self.engine.cut();
    }

    /// Opens the file behind a descriptor, which is this song's from here on (closed with it), `len` bytes from `start`
    /// (None: all of it).
    pub fn open_descriptor(
        &self,
        fd: i32,
        start: u64,
        len: Option<u64>,
        start_ms: u64,
        events: Arc<dyn SoundEvents>,
    ) -> Arc<SoundVoice> {
        self.open(
            move || descriptor(fd).and_then(|f| FileSource::new(f, start, len)),
            start_ms,
            events,
        )
    }

    pub fn open_path(&self, path: String, start_ms: u64, events: Arc<dyn SoundEvents>) -> Arc<SoundVoice> {
        self.open(
            move || FileSource::new(std::fs::File::open(path)?, 0, None),
            start_ms,
            events,
        )
    }

    pub fn open_source(
        &self,
        source: Arc<dyn SoundSource>,
        start_ms: u64,
        events: Arc<dyn SoundEvents>,
    ) -> Arc<SoundVoice> {
        let open = move || {
            let len = source.open().map_err(|e| io::Error::other(e.to_string()))?;
            Ok(Foreign { src: source, len })
        };
        self.open(open, start_ms, events)
    }

    /// A music server's song, read by the core itself.
    pub fn open_server(
        &self,
        stream: Arc<ServerStream>,
        start_ms: u64,
        events: Arc<dyn SoundEvents>,
    ) -> Arc<SoundVoice> {
        self.open(move || stream.open(), start_ms, events)
    }

    /// The 30 seconds of a song that Spotify's embed page plays to everyone (the preview feed): fetched by the core
    /// itself, held in memory while the voice is there and written nowhere.
    pub fn open_preview(&self, net: Arc<SourceNet>, url: String, events: Arc<dyn SoundEvents>) -> Arc<SoundVoice> {
        let open = move || clips::preview(&*net.0, &url).map(Held).map_err(io::Error::other);
        self.open(open, 0, events)
    }

    /// A voice for the sound another program writes into the named pipe at `path`, 32-bit floats in the messages of
    /// docs/SOLOIST_PHONE_SIREN_PLAN.md 4.2. `ahead`: a file of one number the program reads, the length (µs) of what was
    /// taken from the pipe and is not heard yet; made when it is not there, and kept up to date. On Android and Linux only:
    /// elsewhere the answer is [`PipeEvents::unsupported`].
    pub fn open_pipe(&self, path: String, ahead: Option<String>, events: Arc<dyn PipeEvents>) -> Arc<SoundVoice> {
        let voice = self
            .engine
            .pipe(path.into(), ahead.map(Into::into), Arc::new(Piped(events)));
        Arc::new(SoundVoice(voice))
    }
}

impl SoundEngine {
    fn open<S: Source + 'static>(
        &self,
        open: impl FnOnce() -> io::Result<S> + Send + 'static,
        start_ms: u64,
        events: Arc<dyn SoundEvents>,
    ) -> Arc<SoundVoice> {
        let open = move || open().map(|s| Arc::new(s) as Arc<dyn Source>);
        Arc::new(SoundVoice(self.engine.open(open, start_ms, Arc::new(Told(events)))))
    }
}

#[cfg(unix)]
pub(crate) fn descriptor(fd: i32) -> io::Result<std::fs::File> {
    use std::os::fd::{FromRawFd, OwnedFd};
    if fd < 0 {
        return Err(io::ErrorKind::InvalidInput.into());
    }
    // SAFETY: Kotlin detached it from its owner (ParcelFileDescriptor.detachFd), so it is open and nobody else closes it.
    Ok(unsafe { OwnedFd::from_raw_fd(fd) }.into())
}

#[cfg(not(unix))]
pub(crate) fn descriptor(_: i32) -> io::Result<std::fs::File> {
    Err(io::ErrorKind::Unsupported.into())
}

/// One song in a [`SoundEngine`].
#[derive(uniffi::Object)]
pub struct SoundVoice(Voice);

#[uniffi::export]
impl SoundVoice {
    pub fn play(&self) {
        self.0.play();
    }
    pub fn pause(&self) {
        self.0.pause();
    }
    pub fn seek(&self, ms: u64) {
        self.0.seek(ms);
    }
    /// The levels of its two channels, 1 being the song's own.
    pub fn gain(&self, left: f32, right: f32) {
        self.0.gain(left, right);
    }
    /// Its level over [`SoundVoice::gain`], in `ms` (0: at once) from `from` (None: from where it is) to `to`.
    pub fn fade(&self, curve: FadeCurve, from: Option<f32>, to: f32, ms: u32) {
        self.0.fade(curve, from, to, ms);
    }
    /// The song that starts with the frame after this one's last.
    pub fn follow(&self, next: Option<Arc<SoundVoice>>) {
        self.0.follow(next.as_ref().map(|n| &n.0));
    }
    pub fn position_ms(&self, heard: u64) -> u64 {
        self.0.position_ms(heard)
    }
    pub fn duration_ms(&self) -> u64 {
        self.0.duration_ms()
    }
    pub fn playing(&self, heard: u64) -> bool {
        self.0.playing(heard)
    }
    pub fn release(&self) {
        self.0.release();
    }
    /// What came through its pipe; None for a voice that has none.
    pub fn came(&self) -> Option<PipeCame> {
        self.0.came()
    }
}

pub type PipeCame = Came;

#[uniffi::remote(Record)]
pub struct PipeCame {
    /// Frames a second, of the sound opened last; 0: none was yet. Always 32-bit floats, left and right.
    pub rate: u32,
    /// All frames since the voice was made.
    pub frames: u64,
    /// How often the sound broke off and went on: the program was too slow.
    pub gaps: u32,
    /// What was taken from the pipe and not heard yet, as the program was told last.
    pub ahead_us: u32,
    /// Something is to be heard.
    pub flows: bool,
}

pub type FadeCurve = Curve;

#[uniffi::remote(Enum)]
pub enum FadeCurve {
    Smooth,
    CrossIn,
    CrossOut,
}

/// How far a fade is at `k` (0..1) of its way; [`Curve::CrossOut`] goes from 1 to 0.
#[uniffi::export]
pub fn fade_curve(curve: FadeCurve, k: f32) -> f32 {
    gain::curve(curve, k)
}

#[derive(uniffi::Record)]
pub struct ChannelGains {
    pub left: f32,
    pub right: f32,
}

#[uniffi::export]
pub fn balance_gains(balance: i32) -> ChannelGains {
    let [left, right] = gain::balance(balance);
    ChannelGains { left, right }
}

#[uniffi::export]
pub fn balance_of_slider(x: f32) -> i32 {
    gain::balance_of(x)
}

pub type GainTags = Tags;

#[uniffi::remote(Record)]
pub struct GainTags {
    pub track_gain: Option<f32>,
    pub track_peak: Option<f32>,
    pub album_gain: Option<f32>,
    pub album_peak: Option<f32>,
}

/// The ReplayGain values in a part of an audio file (its start, or its end).
#[uniffi::export]
pub fn read_gain_tags(bytes: Vec<u8>) -> GainTags {
    tags::parse(&bytes)
}

#[uniffi::export]
pub fn replay_gain(tags: GainTags, album: bool) -> f32 {
    gain::replay_gain(&tags, album)
}

/// The level of a song that is this many dB louder than its source plays songs: lower by that much, never higher.
#[uniffi::export]
pub fn lowered_gain(over_db: f32) -> f32 {
    gain::lowered(over_db)
}

#[cfg(all(test, unix))]
mod tests {
    use super::*;
    use std::os::fd::IntoRawFd;
    use std::sync::mpsc::{Sender, channel};
    use std::time::Duration;

    struct Says(Mutex<Sender<String>>);

    impl Says {
        fn say(&self, what: &str) {
            let _ = hold(&self.0).send(what.to_owned());
        }
    }

    impl SoundEvents for Says {
        fn ready(&self) {
            self.say("ready");
        }
        fn ended(&self) {
            self.say("ended");
        }
        fn failed(&self, why: String) {
            self.say(&why);
        }
        fn unsupported(&self, why: String) {
            self.say(&why);
        }
    }

    impl PipeEvents for Says {
        fn ready(&self) {
            self.say("ready");
        }
        fn flows(&self, on: bool) {
            self.say(if on { "flows" } else { "stands" });
        }
        fn flushed(&self) {
            self.say("flushed");
        }
        fn ended(&self) {
            self.say("ended");
        }
        fn failed(&self, _: String) {
            self.say("failed");
        }
        fn unsupported(&self, why: String) {
            self.say(&why);
        }
    }

    #[test]
    fn a_pipe_that_is_not_there_is_told() {
        let (tell, told) = channel();
        let e = SoundEngine::new(44_100);
        let v = e.open_pipe("/nowhere/pipe".to_owned(), None, Arc::new(Says(Mutex::new(tell))));
        let here = cfg!(any(target_os = "linux", target_os = "android"));
        let want = if here { "failed" } else { "no named pipes here" };
        assert_eq!(told.recv_timeout(Duration::from_secs(10)).as_deref(), Ok(want));
        assert_eq!(v.came().map(|c| (c.rate, c.frames, c.flows)), Some((0, 0, false)));
    }

    /// As Android hands a song over: a descriptor, with the file somewhere inside it (an asset, a backup).
    #[test]
    fn a_descriptor_is_a_song() {
        let wav = include_bytes!("../../siren-audio/tests/media/pcm24.wav");
        let path = std::env::temp_dir().join(format!("siren-fd-{}", std::process::id()));
        std::fs::write(&path, [&[7; 100], &wav[..], &[7; 100]].concat()).expect("written");
        let fd = std::fs::File::open(&path).expect("there").into_raw_fd();
        std::fs::remove_file(&path).expect("removed");
        let (tell, told) = channel();
        let e = SoundEngine::new(44_100);
        let v = e.open_descriptor(fd, 100, Some(wav.len() as u64), 0, Arc::new(Says(Mutex::new(tell))));
        assert_eq!(told.recv_timeout(Duration::from_secs(10)).as_deref(), Ok("ready"));
        v.play();
        let mut buf = vec![0f32; 2 * 4410];
        // (the first answer may be only that the song has another rate)
        let mut fill = || e.fill(buf.as_mut_ptr() as u64, 4410);
        let f = Some(fill()).filter(|f| f.frames > 0).unwrap_or_else(fill);
        assert!(f.playing && f.frames == 4410);
        assert!(buf.iter().any(|s| *s != 0.0));
        assert!(v.duration_ms() > 0);
    }
}
