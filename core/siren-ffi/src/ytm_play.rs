//! A YouTube Music song's sound (siren-sources, ytm::stream and ytm::range): the address found, the bytes read.

use std::collections::HashMap;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, OnceLock};
use std::time::{SystemTime, UNIX_EPOCH};

use siren_match::fallback::Want;
use siren_sources::ytm::is_video_id;
use siren_sources::ytm::picture::FilmWant;
use siren_sources::ytm::range::{Fault, Range, Runner, threads};
use siren_sources::ytm::stream::{self, AccountFilm, Audio as YtmAudio, Host, Premium, Probe, Streams};

use crate::net::SourceNet;

/// The first ranges fetched at once beside their checks, and the ranges of the songs playing.
const BESIDE: usize = 2;
const AHEAD: usize = 3;
/// The ranges of the picture beside a song.
const FILM: usize = 2;

/// One audio-only format of a video. `url` is never written to a log or a report.
#[uniffi::remote(Record)]
pub struct YtmAudio {
    pub video_id: String,
    pub url: String,
    pub itag: i32,
    pub mime: String,
    pub kbps: i32,
    pub bytes: i64,
    pub khz: f32,
    pub duration_ms: i64,
    /// The client that asked ("ANDROID_VR 1.65.10"), and the User-Agent the bytes must be fetched with.
    pub client: String,
    pub ua: String,
    /// When YouTube stops serving `url`, and when it was asked for (wall clock ms).
    pub expires_at_ms: i64,
    pub asked_at_ms: i64,
    /// Other headers the bytes must be fetched with (never a cookie).
    pub headers: HashMap<String, String>,
    /// How many dB louder than YouTube plays songs this one is (below 0: quieter); None: it was not said.
    #[uniffi(default = None)]
    pub loudness_db: Option<f32>,
}

/// "AAC", "HE-AAC", "Opus".
#[uniffi::export]
pub fn ytm_audio_codec(audio: YtmAudio) -> String {
    audio.codec()
}

/// "itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10": no address.
#[uniffi::export]
pub fn ytm_audio_line(audio: YtmAudio) -> String {
    audio.describe()
}

#[uniffi::export]
pub fn ytm_is_video_id(id: String) -> bool {
    is_video_id(&id)
}

/// Only https addresses on YouTube's media hosts are fetched.
#[uniffi::export]
pub fn ytm_is_media_url(url: String) -> bool {
    stream::is_media_url(&url)
}

/// What the app's signed-in player said: the audio, or why none (no address).
#[derive(uniffi::Record)]
pub struct YtmPremium {
    pub audio: Option<YtmAudio>,
    pub line: Option<String>,
    /// The account asked for it without the token that YouTube lets Premium alone go without.
    pub tokenless: bool,
}

/// What the same player said of a video's picture: where its bytes are and its size, or why none (no address).
#[derive(uniffi::Record)]
pub struct YtmAccountFilm {
    pub at: Option<YtmAudio>,
    pub width: i32,
    pub height: i32,
    pub line: Option<String>,
    /// As [YtmPremium]'s.
    pub tokenless: bool,
}

#[uniffi::export(with_foreign)]
pub trait YtmHost: Send + Sync {
    /// The video's audio by the app's signed-in player, less the profiles refused for it; `visitor`: the anonymous visitor
    /// id. None: it is not set up. Must not throw.
    fn premium(&self, video: String, refused: Vec<String>, visitor: Option<String>) -> Option<YtmPremium>;

    /// The video's picture by the same player, no higher than `height` px and in VP9 only with `vp9`, less the profiles
    /// refused for it. None: nobody is signed in, or it is not set up. Must not throw.
    fn film(&self, video: String, height: i32, vp9: bool, refused: Vec<String>) -> Option<YtmAccountFilm>;

    /// Whether the signed-in account's songs have to be asked for with a token: kept for the account by the app. Must not
    /// throw.
    fn needs_token(&self, needs: bool);

    /// How long a song's start took, for the self test. No address. Must not throw.
    fn started(&self, line: String);
}

struct App(Arc<dyn YtmHost>);

impl Host for App {
    fn premium(&self, video: &str, refused: &[String], visitor: Option<&str>) -> Option<Premium> {
        let said = self
            .0
            .premium(video.into(), refused.to_vec(), visitor.map(String::from));
        said.map(|p| Premium {
            audio: p.audio,
            line: p.line,
            tokenless: p.tokenless,
        })
    }

    fn film(&self, video: &str, height: i32, vp9: bool, refused: &[String]) -> Option<AccountFilm> {
        let said = self.0.film(video.into(), height, vp9, refused.to_vec());
        said.map(|f| AccountFilm {
            film: f.at.map(|a| (a, f.width, f.height)),
            line: f.line,
            tokenless: f.tokenless,
        })
    }

    fn needs_token(&self, needs: bool) {
        self.0.needs_token(needs);
    }

    fn started(&self, line: &str) {
        self.0.started(line.into());
    }
}

/// What went wrong last, for the self test. No address in any of them.
#[derive(uniffi::Record)]
pub struct YtmLast {
    /// Why the last song that could not be played failed: each client's answer line.
    pub miss: Option<String>,
    /// The last stream that broke while playing: where, how, which client.
    pub broke: Option<String>,
    /// What `details` learnt at its last call: each client's answer.
    pub details: Option<String>,
}

#[derive(uniffi::Record)]
pub struct YtmProbe {
    pub status: String,
    pub summary: String,
    pub detail: String,
}

impl From<Probe> for YtmProbe {
    fn from(p: Probe) -> YtmProbe {
        YtmProbe {
            status: p.status.into(),
            summary: p.summary,
            detail: p.detail,
        }
    }
}

#[derive(Debug, uniffi::Error)]
pub enum YtmStopped {
    Failed { why: String },
}

impl std::fmt::Display for YtmStopped {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        let YtmStopped::Failed { why } = self;
        f.write_str(why)
    }
}

impl From<Fault> for YtmStopped {
    fn from(f: Fault) -> YtmStopped {
        YtmStopped::Failed { why: f.to_string() }
    }
}

/// The addresses of songs, asked for and remembered. Every call may block: a worker thread's.
#[derive(uniffi::Object)]
pub struct YtmStreams {
    streams: Arc<Streams>,
    ahead: Runner,
    film: OnceLock<Runner>,
}

#[uniffi::export]
impl YtmStreams {
    /// `beside`: a song's first range is fetched while its address is checked.
    #[uniffi::constructor]
    pub fn open(net: Arc<SourceNet>, host: Arc<dyn YtmHost>, beside: bool) -> Arc<YtmStreams> {
        let now = || {
            let since = SystemTime::now().duration_since(UNIX_EPOCH);
            since.map_or(0, |d| d.as_millis() as i64)
        };
        let beside = beside.then(|| threads(BESIDE));
        Arc::new(YtmStreams {
            streams: Arc::new(Streams::new(net.0.clone(), Arc::new(App(host)), Arc::new(now), beside)),
            ahead: threads(AHEAD),
            film: OnceLock::new(),
        })
    }

    /// Whether YouTube gave an anonymous visitor id (the kept one while it is good).
    pub fn has_visitor(&self) -> bool {
        self.streams.visitor(false).is_some()
    }

    /// The audio to play for the video, none when no client gave a playable one. `fresh`: asked again. `itag`: the format a
    /// playing song already reads (0: any).
    pub fn resolve(&self, video: String, fresh: bool, itag: i32) -> Option<YtmAudio> {
        self.streams.resolve(&video, fresh, itag)
    }

    /// The remembered audio, if any; nothing is asked.
    pub fn known(&self, video: String) -> Option<YtmAudio> {
        self.streams.known(&video)
    }

    /// The address is remembered and good: `resolve` answers without asking.
    pub fn ready(&self, video: String) -> bool {
        self.streams.ready(&video)
    }

    /// The next play asks for a new address (the stream broke mid-song).
    pub fn forget(&self, video: String) {
        self.streams.forget(&video);
    }

    /// The player API's answer beside the audio, as JSON; none when no client said OK.
    pub fn details(&self, video: String) -> Option<String> {
        self.streams.details(&video).map(|v| v.written())
    }

    /// The song's bytes for the player; none when nobody gave an address.
    pub fn bytes(&self, video: String) -> Option<Arc<YtmBytes>> {
        let range = self.streams.open(&video, self.ahead.clone())?;
        Some(Arc::new(YtmBytes(range)))
    }

    /// The video's picture, to be opened and read beside its song. Nothing is asked for yet.
    pub fn film(&self, video: String) -> Arc<YtmFilm> {
        Arc::new(YtmFilm {
            streams: self.streams.clone(),
            ahead: self.film.get_or_init(|| threads(FILM)).clone(),
            video,
            stop: Arc::default(),
            range: OnceLock::new(),
        })
    }

    /// The device probe of the self test. Nothing is played or kept.
    pub fn probe(&self, video: String) -> YtmProbe {
        self.streams.probe(&video).into()
    }

    /// The self test's look at a video's picture (docs/VIDEO_PLAN.md V0): which sizes every client offers, and whether and
    /// how fast the bytes come. Nothing is shown or kept.
    pub fn probe_picture(&self, video: String) -> YtmProbe {
        self.streams.probe_picture(&video).into()
    }

    /// The same for the picture the signed-in account's own request gives; `vp9`: the device decodes that too.
    pub fn probe_account_picture(&self, video: String, vp9: bool) -> YtmProbe {
        self.streams.probe_account_picture(&video, vp9).into()
    }

    /// The self test's look at a known song on ordinary YouTube (docs/YT_PLAIN_PLAN.md): its official recording searched for,
    /// and whether its sound goes on past the first megabyte. Nothing is played or kept.
    pub fn probe_plain(&self, title: String, artist: String, duration_ms: i64) -> YtmProbe {
        let album = String::new();
        self.streams
            .probe_plain(&Want {
                title,
                artist,
                album,
                duration_ms,
            })
            .into()
    }

    /// The same for a video already known.
    pub fn probe_past(&self, video: String) -> YtmProbe {
        self.streams.probe_past(&video).into()
    }

    pub fn last(&self) -> YtmLast {
        let last = self.streams.last();
        YtmLast {
            miss: last.miss,
            broke: last.broke,
            details: last.details,
        }
    }
}

/// A song's stream, read in small ranges held in memory; nothing is written to a file.
#[derive(uniffi::Object)]
pub struct YtmBytes(Range);

#[uniffi::export]
impl YtmBytes {
    pub fn size(&self) -> i64 {
        self.0.size()
    }

    /// At most `most` bytes from `at` on; none past the end. Waits for them.
    pub fn read(&self, at: i64, most: u32) -> Result<Vec<u8>, YtmStopped> {
        Ok(self.0.read(at, most as usize)?)
    }

    /// What waits for bytes gets none any more.
    pub fn stop(&self) {
        self.0.close();
    }
}

/// What a video's picture is shown in.
#[uniffi::remote(Record)]
pub struct FilmWant {
    /// The box it is drawn in (px).
    pub width: i32,
    pub height: i32,
    /// No step (720 for "720p") above this.
    pub most: i32,
    /// The phone decodes VP9 in hardware.
    pub vp9: bool,
    /// No step above this in H.264: 720 on a phone, 1080 on a PC.
    pub h264: i32,
    /// Where the song is.
    pub at_ms: i64,
}

/// The picture that was chosen.
#[derive(uniffi::Record)]
pub struct YtmPicture {
    pub step: i32,
    pub width: i32,
    pub height: i32,
    /// "720p H.264 1280x720 24fps, 746kbps, 20 MB, ANDROID_VR 1.65.10": no address.
    pub line: String,
    /// What those asked before it answered, as an error of `open` says it; none: it was the first.
    #[uniffi(default = None)]
    pub passed: Option<String>,
}

/// A video's picture (docs/VIDEO_PLAN.md V1), read as [YtmBytes] are: in memory only, and always behind the songs' sound.
#[derive(uniffi::Object)]
pub struct YtmFilm {
    streams: Arc<Streams>,
    ahead: Runner,
    video: String,
    stop: Arc<AtomicBool>,
    range: OnceLock<Range>,
}

#[uniffi::export]
impl YtmFilm {
    /// Chooses the picture and gets its address and first bytes; once. Waits for the network.
    pub fn open(&self, want: FilmWant) -> Result<YtmPicture, YtmStopped> {
        let failed = |why| YtmStopped::Failed { why };
        let (p, range) = self
            .streams
            .film(&self.video, &want, &self.ahead, &self.stop)
            .map_err(failed)?;
        let passed = Some(range.passed().to_string()).filter(|p| !p.is_empty());
        self.range.set(range).map_err(|_| failed("open already".into()))?;
        Ok(YtmPicture {
            step: p.step(),
            width: p.width,
            height: p.height,
            line: p.describe(),
            passed,
        })
    }

    pub fn size(&self) -> i64 {
        self.range.get().map_or(0, Range::size)
    }

    /// At most `most` bytes from `at` on; none past the end. Waits for them. An error names the client, the place and how much
    /// had come.
    pub fn read(&self, at: i64, most: u32) -> Result<Vec<u8>, YtmStopped> {
        let range = self.range.get().ok_or(Fault::Closed)?;
        range.read(at, most as usize).map_err(|f| match f {
            Fault::Closed => f.into(),
            f => YtmStopped::Failed {
                why: range.told(at, &f),
            },
        })
    }

    /// Ends whatever waits or is on its way, from any thread; nothing more is fetched.
    pub fn stop(&self) {
        self.stop.store(true, Ordering::Relaxed);
        if let Some(range) = self.range.get() {
            range.close();
        }
    }
}
