//! A YouTube Music song's audio, played straight from YouTube (user 12-12 13:28 KST "직접받기 bichird 참고"; CLAUDE.md's
//! exception to "스트리밍 음원 추출"). The approach, not the code, follows BitChord (GPL-3.0, nothing copied): ask the player
//! API as a native app client that answers with plain addresses, fetch the bytes dressed as that same client, and fetch
//! them in small ranges ([super::range]).
//!
//! The limits: play only (nothing is written to a file; the bytes live in memory), signed out here (no cookie, no account,
//! nobody's token), DRM-protected formats skipped, no proxy or VPN, and no signature deciphering: a format whose address
//! needs it is passed over. The user's own signed-in player (InnerTubeX) is the app's: it is asked first, through [Host],
//! and its bytes are fetched as the others' are, without a cookie. Addresses are never logged or put in a report.

use super::is_video_id;
use super::picture::{Picture, Shown, pictures};
use super::range::{Fault, Range, Runner, Slot, SoundFirst};
use siren_net::{Family, Http, NetError, Request};
use siren_text::json::{self, Object, Value};
use siren_text::number::{double_text, long};
use siren_text::take;
use siren_text::web::{Uri, query};
use std::collections::HashMap;
use std::net::IpAddr;
use std::sync::atomic::AtomicBool;
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};
use std::time::Instant;

const YT: &str = "https://www.youtube.com";
const PLAYER: &str = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false";
pub const VISITOR: &str = "https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false";
const API_HOST: &str = "www.youtube.com";
const MEDIA_HOSTS: &str = ".googlevideo.com";

/// A cached address is used up to this long before YouTube's expiry.
pub const EXPIRY_MARGIN_MS: i64 = 10 * 60_000;
/// A visitor id is kept this long before a new one is asked for.
pub const VISITOR_MS: i64 = 6 * 3_600_000;
/// About one visitor id in four never works (InnerTubeX's measure of 12-25): a song it is refused for is asked for again
/// with this many others at most, and when none of them helped, no more are asked for this long: it was not the id.
const OTHER_VISITORS: usize = 2;
pub const VISITOR_REST_MS: i64 = 5 * 60_000;
/// b97 (user 12-13 "유튜브 뮤직 1분 넘어가면 끊기는거였네"): some clients' addresses serve the first megabyte and refuse every
/// range after it (BitChord's measured "CDN 403 after 1 MiB"; at ~130 kbps that is the minute the song stopped at). So, as
/// BitChord does (its approach, no code), an address is trusted only after one full-size range from past that point came
/// back; a client refused there, or later while playing ([Streams::note_break]), is passed over for that song.
pub const AUTH_BOUNDARY: i64 = 1024 * 1024;
/// 512 KB a range: what googlevideo serves the VR client reliably (BitChord's measured figure).
pub const CHUNK: i64 = 512 * 1024;
/// A client refused for a song is passed over for it this long.
pub(super) const REFUSED_MS: i64 = 20 * 60_000;
/// A client refused for any song is asked after the others this long.
const DEMOTED_MS: i64 = 30 * 60_000;
/// The songs whose first ranges are held at once (a megabyte each).
const HEADS: usize = 3;
/// How YouTube says it wants a sign-in.
pub(super) const LOGIN: &str = "LOGIN_REQUIRED";
pub(super) const PROBE_BYTES: i64 = 65_536;
/// The client label of the app's signed-in player starts with this; the rest up to " (" is its profile.
pub const ITX: &str = "InnerTubeX ";
/// How such a label says the account asked, and how its profile ends when a token went with the ask.
const SIGNED_IN: &str = " (signed in)";
const WITH_TOKEN: &str = "__po";
/// The formats YouTube Music gives Premium alone: AAC and Opus at about 256 kbps.
const PREMIUM_ITAGS: [i32; 2] = [141, 774];

/// One audio-only format of a video, as a player answer gave it.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Audio {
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
    /// When YouTube stops serving [url], and when it was asked for (wall clock ms).
    pub expires_at_ms: i64,
    pub asked_at_ms: i64,
    /// Other headers the bytes must be fetched with (Origin, Referer and the like; never a cookie).
    pub headers: HashMap<String, String>,
}

impl Audio {
    pub fn codec(&self) -> String {
        if self.mime.contains("mp4a.40.2") {
            "AAC".into()
        } else if self.mime.contains("mp4a") {
            "HE-AAC".into()
        } else if self.mime.contains("opus") {
            "Opus".into()
        } else {
            let kind = self.mime.split_once('/').map_or(&*self.mime, |(_, k)| k);
            kind.split(';').next().unwrap_or(kind).to_uppercase()
        }
    }

    /// "itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10": no address.
    pub fn describe(&self) -> String {
        let khz = if self.khz == self.khz.floor() {
            (self.khz as i64).to_string()
        } else {
            // (as many digits as tell it from the next number of its size)
            double_text(self.khz.to_string().parse().unwrap_or_default())
        };
        format!(
            "itag {} {} {}kbps {khz}kHz, {} bytes, {}",
            self.itag,
            self.codec(),
            self.kbps,
            self.bytes,
            self.client
        )
    }
}

/// A native client and its User-Agent (the bytes are refused or crawl when the fetch is dressed otherwise).
pub struct Client {
    name: &'static str,
    version: &'static str,
    pub ua: &'static str,
    extra: &'static [(&'static str, &'static str)],
    id: &'static str,
}

impl Client {
    pub fn label(&self) -> String {
        format!("{} {}", self.name, self.version)
    }
}

const QUEST: &[(&str, &str)] = &[
    ("deviceMake", "Oculus"),
    ("deviceModel", "Quest 3"),
    ("androidSdkVersion", "32"),
    ("osName", "Android"),
    ("osVersion", "12L"),
];

/// The clients asked, in turn, until one gives a playable audio format. All three answered with plain addresses for every
/// audio format from the cloud on 12-12 once a visitor id went with the request ([Streams::visitor]); IOS 20.10.4 is the
/// one that answered on the user's phone when the VR client was asked to sign in (self test 12-12 17:29 KST).
pub const CLIENTS: [Client; 3] = [
    Client {
        name: "ANDROID_VR",
        version: "1.65.10",
        ua: "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
        extra: QUEST,
        id: "28",
    },
    Client {
        name: "ANDROID_VR",
        version: "1.43.32",
        ua: "com.google.android.apps.youtube.vr.oculus/1.43.32 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1; Cronet/107.0.5284.2)",
        extra: QUEST,
        id: "28",
    },
    Client {
        name: "IOS",
        version: "20.10.4",
        ua: "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
        extra: &[
            ("deviceMake", "Apple"),
            ("deviceModel", "iPhone16,2"),
            ("osName", "iPhone"),
            ("osVersion", "18.3.2.22D82"),
        ],
        id: "5",
    },
];

/// Only https addresses on YouTube's media hosts are fetched.
pub fn is_media_url(url: &str) -> bool {
    Uri::parse(url)
        .is_some_and(|u| u.scheme == Some("https") && u.host_lowercase().is_some_and(|h| h.ends_with(MEDIA_HOSTS)))
}

/// The kind of internet address [url] was made for. YouTube writes the one that asked for it into it (`ip=`) and refuses
/// the bytes to another. None: it names none.
pub fn made_for(url: &str) -> Option<Family> {
    let ip = query(url.split_once('?').map(|(_, q)| q), "ip")?;
    match ip.parse::<IpAddr>().ok().filter(|ip| !ip.is_unspecified())? {
        IpAddr::V4(_) => Some(Family::V4),
        IpAddr::V6(_) => Some(Family::V6),
    }
}

/// The bytes [from]..=[to] of [a], fetched as the client its address is for: from YouTube's media hosts only, no redirects,
/// and never with a cookie or a sign-in. They are asked for over the kind of internet address that asked for the song
/// ([made_for]): on a network with both, every new connection takes whichever answers first, and one over the other kind can
/// be refused (HTTP 403), at the start or in the middle of a song. The idea (one kind for all of YouTube) is BitChord
/// 1.11.1's; there it is a second try after a refusal, here nothing is asked twice.
pub fn fetch(net: &dyn Http, a: &Audio, from: i64, to: i64) -> Result<Vec<u8>, Fault> {
    fetch_until(net, a, from, to, None)
}

/// The same, given up when [stop] is raised.
pub(super) fn fetch_until(
    net: &dyn Http,
    a: &Audio,
    from: i64,
    to: i64,
    stop: Option<&AtomicBool>,
) -> Result<Vec<u8>, Fault> {
    if !is_media_url(&a.url) {
        return Err(Fault::Network("not a YouTube media address".into()));
    }
    let url = format!("{}&range={from}-{to}", a.url);
    let mut r = Request {
        connect_ms: 10_000,
        read_ms: 20_000,
        // (one too many tells a longer answer)
        most: (to - from + 2) as usize,
        over: made_for(&a.url),
        stop,
        ..Request::api("GET", &url).only(&[MEDIA_HOSTS])
    };
    for (k, v) in &a.headers {
        if !["User-Agent", "Cookie", "Authorization"]
            .iter()
            .any(|n| k.eq_ignore_ascii_case(n))
        {
            r = r.header(k, v);
        }
    }
    r = r.header("User-Agent", &a.ua);
    match net.send(&r) {
        Ok(a) if (200..=206).contains(&a.code) => Ok(a.body),
        Ok(a) => Err(Fault::Refused(a.code)),
        Err(NetError::TooLong) => Err(Fault::Short(format!("longer than the {} asked", to - from + 1))),
        Err(e) => Err(Fault::Network(e.to_string())),
    }
}

/// One client's answer: its HTTP code, playability, the audio it offers, best first, and the pictures.
pub struct Answer {
    pub(super) client: String,
    http: u16,
    pub(super) status: String,
    reason: String,
    pub audio: Vec<Audio>,
    pub pictures: Vec<Picture>,
    error: Option<String>,
}

impl Answer {
    /// "ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps …)": no address.
    pub fn line(&self) -> String {
        let client = &self.client;
        if let Some(e) = &self.error {
            return format!("{client}: no answer ({e})");
        }
        if self.http != 200 {
            return format!("{client}: HTTP {}", self.http);
        }
        let best = self.audio.first().map(|a| format!(" (best {})", a.describe()));
        format!(
            "{client}: HTTP 200 {}{}, {} audio formats{}",
            or(&self.status, "?"),
            self.why(),
            self.audio.len(),
            best.unwrap_or_default()
        )
    }

    /// YouTube's own words on why not.
    fn why(&self) -> String {
        match take(&self.reason, 80) {
            "" => String::new(),
            r => format!(" ({r})"),
        }
    }

    /// The same in a few words, for a song's steps: "OK", or why it gave nothing to play.
    pub(super) fn said(&self) -> String {
        match (&*self.status, &self.error) {
            (_, Some(e)) => format!("no answer ({e})"),
            ("", None) => format!("HTTP {}", self.http),
            ("OK", None) if self.audio.is_empty() => "OK, nothing playable".into(),
            (s, None) => format!("{s}{}", self.why()),
        }
    }
}

fn or<'a>(s: &'a str, none: &'a str) -> &'a str {
    if s.is_empty() { none } else { s }
}

fn status(player: &Value) -> String {
    player
        .child("playabilityStatus")
        .map(|p| p.text("status"))
        .unwrap_or_default()
}

/// When the addresses of an answer's `streamingData` that came [now] end.
pub(super) fn expires(data: &Value, now: i64) -> i64 {
    let left = long(&data.text("expiresInSeconds")).unwrap_or(21_540);
    now + left.wrapping_mul(1000)
}

/// The answer's audio-only formats that can be played as they are, best first: AAC-LC (every phone decodes it in hardware;
/// the plan's "AAC 우선"), then Opus, then HE-AAC, each by bitrate. Passed over: a format without a plain address (a
/// signature to decipher), with DRM, a dynamic-range-compressed copy, and a dubbed (non-default) track.
pub fn pick(player: &Value, video: &str, c: &Client, now: i64) -> Vec<Audio> {
    let Some(data) = player.child("streamingData") else {
        return Vec::new();
    };
    let expires = expires(data, now);
    let details = player.child("videoDetails");
    let length = details.and_then(|d| long(&d.text("lengthSeconds"))).unwrap_or(0);
    let one = |f: &Value| {
        let (mime, url) = (f.text("mimeType"), f.text("url"));
        if !mime.starts_with("audio/") || url.is_empty() || !is_media_url(&url) {
            return None;
        }
        if f.has("drmFamilies") || !f.text("drmFamily").is_empty() || f.bool("isDrc", false) {
            return None;
        }
        let dubbed = |t: &Value| t.has("audioIsDefault") && !t.bool("audioIsDefault", false);
        if f.child("audioTrack").is_some_and(dubbed) {
            return None;
        }
        let bytes = long(&f.text("contentLength")).filter(|n| *n > 0)?;
        let rate = if f.has("averageBitrate") {
            "averageBitrate"
        } else {
            "bitrate"
        };
        let hz = long(&f.text("audioSampleRate")).and_then(|n| i32::try_from(n).ok());
        Some(Audio {
            video_id: video.into(),
            url,
            itag: f.int("itag", 0),
            mime,
            kbps: f.int(rate, 0).wrapping_add(500) / 1000,
            bytes,
            khz: hz.unwrap_or(0) as f32 / 1000.0,
            duration_ms: long(&f.text("approxDurationMs")).unwrap_or(length.wrapping_mul(1000)),
            client: c.label(),
            ua: c.ua.into(),
            expires_at_ms: expires,
            ..Audio::default()
        })
    };
    let formats = data.array("adaptiveFormats").unwrap_or_default();
    let mut out: Vec<Audio> = formats.iter().filter(|f| f.is_object()).filter_map(one).collect();
    let rank = |a: &Audio| {
        if a.mime.contains("mp4a.40.2") {
            0
        } else if a.mime.contains("opus") {
            1
        } else {
            2
        }
    };
    out.sort_by_key(|a| (rank(a), std::cmp::Reverse(a.kbps)));
    out
}

// ---- the app's part

/// What the app's signed-in player (InnerTubeX) said: the audio, or why none (no address).
pub struct Premium {
    pub audio: Option<Audio>,
    pub line: Option<String>,
    /// The account asked for it without the token that YouTube lets Premium alone go without.
    pub tokenless: bool,
    /// Nobody is signed in, and YouTube did not take the visitor id the player asked with.
    pub visitor_refused: bool,
}

pub trait Host: Send + Sync {
    /// [video]'s audio by the app's player, less the profiles refused for it; [visitor]: the anonymous visitor id, for when
    /// nobody is signed in. None: it is not set up.
    fn premium(&self, video: &str, refused: &[String], visitor: Option<&str>) -> Option<Premium>;

    /// Whether the signed-in account's songs have to be asked for with a token ([Streams::ask_premium]): the app keeps it
    /// for the account, and asks so from the first.
    fn needs_token(&self, needs: bool);

    /// How long a song's start took, for the self test. No address.
    fn started(&self, line: &str);
}

/// The time of day (ms).
pub type Clock = Arc<dyn Fn() -> i64 + Send + Sync>;

/// The ranges that came, or are coming, with an address before the song's first sound: where each begins.
pub type Head = Vec<(i64, Arc<Slot>)>;

/// The addresses of songs, asked for and remembered. Every call here may block: a worker thread's.
pub struct Streams {
    pub(super) net: Arc<dyn Http>,
    host: Arc<dyn Host>,
    now: Clock,
    /// Runs the first range's fetch beside the check ([Streams::checked]); None: it is not fetched ahead.
    beside: Option<Runner>,
    visitor: Mutex<Option<(String, i64)>>,
    /// Until when no other visitor id is asked for in place of a refused one.
    visitor_rest: Mutex<i64>,
    cache: Mutex<HashMap<String, Audio>>,
    /// One search at a time for a song, and when the last one that found nothing was over.
    asking: Mutex<HashMap<String, Arc<Mutex<Option<Instant>>>>>,
    /// Clients refused, by song and label, and for any song: until when.
    refused: Mutex<HashMap<(String, String), i64>>,
    demoted: Mutex<HashMap<String, i64>>,
    heads: Mutex<Vec<(String, Head)>>,
    last: Mutex<Last>,
    /// What the songs' sound has on its way: their pictures wait for it.
    pub(super) sound: Arc<SoundFirst>,
    pub(super) shown: Mutex<Shown>,
}

/// What went wrong last, for the self test. No address in any of them.
#[derive(Clone, Default)]
pub struct Last {
    /// Why the last song that could not be played failed: each client's answer line.
    pub miss: Option<String>,
    /// The last stream that broke while playing: where, how, which client.
    pub broke: Option<String>,
    /// What [Streams::details] learnt at its last call: each client's answer.
    pub details: Option<String>,
}

/// What the self test reports for one video (plan Y0): a status, a line, and the steps. No address in any of them.
pub struct Probe {
    pub status: &'static str,
    pub summary: String,
    pub detail: String,
}

pub(super) fn hold<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

/// What a song's address took, step by step.
struct Asked {
    lines: Vec<String>,
    steps: Vec<String>,
}

/// One turn of asking everybody for a song, all with the same visitor id.
#[derive(Default)]
struct Turn {
    visitor: Option<String>,
    /// The turn before this one had another id: whose answer did not hang on it is not asked again.
    again: bool,
    /// YouTube asked for a sign-in, and the id was changed for that already.
    renewed: bool,
    /// Something was refused that another visitor id may get; and to the app's own player.
    doubt: bool,
    players: bool,
}

/// Why an address is not played: its bytes past the first megabyte did not come.
struct Denied {
    why: String,
    /// YouTube said HTTP 403, as it does to who has not proved itself.
    forbidden: bool,
}

pub(super) fn ms(since: Instant) -> u128 {
    since.elapsed().as_millis()
}

/// [client]'s profile when the signed-in account asked as it: "WEB_REMIX__po".
fn account_profile(client: &str) -> Option<&str> {
    client.strip_prefix(ITX)?.strip_suffix(SIGNED_IN)
}

impl Streams {
    pub fn new(net: Arc<dyn Http>, host: Arc<dyn Host>, now: Clock, beside: Option<Runner>) -> Streams {
        Streams {
            net,
            host,
            now,
            beside,
            visitor: Mutex::default(),
            visitor_rest: Mutex::default(),
            cache: Mutex::default(),
            asking: Mutex::default(),
            refused: Mutex::default(),
            demoted: Mutex::default(),
            heads: Mutex::default(),
            last: Mutex::default(),
            sound: Arc::default(),
            shown: Mutex::default(),
        }
    }

    pub(super) fn now(&self) -> i64 {
        (self.now)()
    }

    pub(super) fn clock(&self) -> Clock {
        self.now.clone()
    }

    pub fn last(&self) -> Last {
        hold(&self.last).clone()
    }

    /// b92 (user 12-12 23:32 KST "재생 시작을 못한대"): from the user's phone YouTube answers a player request that carries no
    /// visitor id with LOGIN_REQUIRED "로그인하여 봇이 아님을 확인하세요" (both VR clients, self test 17:29 KST). An anonymous
    /// visitor id (no account, no cookie) lets the same request through (cloud 12-12: LOGIN_REQUIRED without, OK with, VR
    /// and IOS). Sending it was approved by the user (card 12-12 23:39 KST "봇 확인 우회를 직접 승인"). Kept [VISITOR_MS];
    /// [fresh]: asked again. None when YouTube gave none.
    pub fn visitor(&self, fresh: bool) -> Option<String> {
        let now = self.now();
        let kept = hold(&self.visitor).clone();
        if let Some((v, _)) = kept.as_ref().filter(|(_, at)| !fresh && now - at < VISITOR_MS) {
            return Some(v.clone());
        }
        let client = Object::new()
            .put("clientName", "WEB")
            .put("clientVersion", "2.20260708.00.00")
            .put("hl", "ko")
            .put("gl", "KR");
        let body = Object::new().put("context", Object::new().put("client", client));
        let mut r = Request::api("POST", VISITOR)
            .only(&[API_HOST])
            .header("Content-Type", "application/json")
            .header("Origin", YT);
        r.body = Some(Value::from(body).written().into_bytes());
        let answer = self.net.send(&r).ok().filter(|a| a.code == 200);
        let answer = answer.and_then(|a| json::object(&a.text()).ok());
        let given = answer.and_then(|a| Some(a.child("responseContext")?.text("visitorData")));
        match given.filter(|v| !v.is_empty()) {
            Some(v) => {
                *hold(&self.visitor) = Some((v.clone(), now));
                Some(v)
            }
            None => kept.map(|(v, _)| v),
        }
    }

    /// The player request for [video] as [c]. Signed out, always: no cookie, no account.
    fn post(&self, video: &str, c: &Client, visitor: Option<&str>) -> Result<siren_net::Answer, NetError> {
        let mut client = Object::new()
            .put("clientName", c.name)
            .put("clientVersion", c.version)
            .put("hl", "ko")
            .put("gl", "KR");
        for (k, v) in c.extra {
            client = match long(v) {
                Some(n) => client.put(k, n),
                None => client.put(k, *v),
            };
        }
        let body = Object::new()
            .put(
                "context",
                Object::new().put("client", client.put_some("visitorData", visitor)),
            )
            .put("videoId", video)
            .put("contentCheckOk", true)
            .put("racyCheckOk", true);
        let mut r = Request::api("POST", PLAYER)
            .only(&[API_HOST])
            .header("Content-Type", "application/json")
            .header("User-Agent", c.ua)
            .header("Origin", YT)
            .header("X-YouTube-Client-Name", c.id)
            .header("X-YouTube-Client-Version", c.version);
        if let Some(v) = visitor {
            r = r.header("X-Goog-Visitor-Id", v);
        }
        r.body = Some(Value::from(body).written().into_bytes());
        self.net.send(&r)
    }

    /// [video]'s answer from [c], with [visitor] when there is one.
    pub fn ask(&self, video: &str, c: &Client, visitor: Option<&str>) -> Answer {
        let answer = |http, error: Option<String>| Answer {
            client: c.label(),
            http,
            status: String::new(),
            reason: String::new(),
            audio: Vec::new(),
            pictures: Vec::new(),
            error,
        };
        let a = match self.post(video, c, visitor) {
            Err(e) => return answer(0, Some(e.to_string())),
            Ok(a) if a.code != 200 => return answer(a.code, None),
            Ok(a) => a,
        };
        let Ok(player) = json::object(&a.text()) else {
            return answer(200, Some("not JSON".into()));
        };
        let status = status(&player);
        let (audio, pictures) = match &*status {
            "OK" => (
                pick(&player, video, c, self.now()),
                pictures(&player, video, c, self.now()),
            ),
            _ => Default::default(),
        };
        Answer {
            audio,
            pictures,
            reason: player
                .child("playabilityStatus")
                .map(|p| p.text("reason"))
                .unwrap_or_default(),
            status,
            ..answer(200, None)
        }
    }

    /// What the player API says about [video] beside its audio (3.0.1, user 12-17 "유튜브 자막을 못가져오던데": the caption
    /// tracks a watch page lists are served empty without a token made in YouTube's own player, the ones a native client's
    /// answer lists are served as they are): the first of [CLIENTS]' answers that says OK, asked as a song's audio is, with
    /// its `streamingData` taken out.
    pub fn details(&self, video: &str) -> Option<Value> {
        if !is_video_id(video) {
            return None;
        }
        let one = |c: &Client, visitor: Option<&str>| match self.post(video, c, visitor) {
            Err(e) => Err(format!("no answer ({e})")),
            Ok(a) if a.code != 200 => Err(format!("HTTP {}", a.code)),
            Ok(a) => json::object(&a.text()).map_err(|_| "not JSON".to_string()),
        };
        let mut lines = Vec::new();
        let mut visitor = self.visitor(false);
        let mut renewed = false;
        let mut found = None;
        for c in &CLIENTS {
            let mut p = one(c, visitor.as_deref());
            if p.as_ref().is_ok_and(|p| status(p) == LOGIN) && !renewed {
                renewed = true;
                if let Some(new) = self.visitor(true).filter(|n| Some(n) != visitor.as_ref()) {
                    p = one(c, Some(&new));
                    visitor = Some(new);
                }
            }
            let said = p.as_ref().map_or_else(Clone::clone, |p| or(&status(p), "?").into());
            lines.push(format!("{}: {said}", c.label()));
            found = p.ok().filter(|p| status(p) == "OK");
            if found.is_some() {
                break;
            }
        }
        hold(&self.last).details = Some(lines.join("; "));
        if let Some(Value::Object(names)) = &mut found {
            names.retain(|(k, _)| k != "streamingData");
        }
        found
    }

    // ---- a song's address

    /// The audio to play for [video]: the remembered one while its address is good for [EXPIRY_MARGIN_MS] more, else the
    /// app's player and each client in turn ([fresh]: ask again, the address was refused). None when nobody gave a playable
    /// format. [itag]: the format a playing song already reads (a new address for the same bytes mid-song; 0: any), when
    /// offered.
    pub fn resolve(&self, video: &str, fresh: bool, itag: i32) -> Option<Audio> {
        self.address(video, fresh, itag, None)
    }

    /// [why]: what the playing song's address was refused with, for the self test.
    fn address(&self, video: &str, fresh: bool, itag: i32, why: Option<String>) -> Option<Audio> {
        if !is_video_id(video) {
            return None;
        }
        // (the player and the quality line ask at once when a song starts: one asks, the other takes its answer)
        let since = self.now();
        let came = Instant::now();
        let turn = hold(&self.asking).entry(video.into()).or_default().clone();
        let mut missed = hold(&turn);
        let good = |a: &Audio| (!fresh || a.asked_at_ms >= since) && self.is_good(a) && (itag == 0 || a.itag == itag);
        if let Some(a) = self.known(video).filter(good) {
            return Some(a);
        }
        // (that nobody gives it is an answer too: asked for all over again, a song took twice as long to be given up)
        if missed.is_some_and(|at| at > came) {
            return None;
        }
        let _first = self.sound.coming();
        let start = Instant::now();
        let mut asked = Asked {
            lines: Vec::new(),
            steps: Vec::new(),
        };
        let found = self.ask_all(video, itag, &mut asked);
        let from = match &found {
            Some(a) => format!("from {} (itag {})", a.client, a.itag),
            None => "none".into(),
        };
        self.host.started(&format!(
            "video {video}: address {from} after {} ms [{}]{}",
            ms(start),
            asked.steps.join(", "),
            match (itag, why) {
                (0, _) => String::new(),
                (_, None) => ", mid-song".into(),
                (_, Some(why)) => format!(", mid-song ({why})"),
            }
        ));
        match &found {
            Some(a) => _ = hold(&self.cache).insert(video.into(), a.clone()),
            None => {
                self.forget(video);
                hold(&self.last).miss = Some(asked.lines.join("\n"));
                *missed = Some(Instant::now());
            }
        }
        found
    }

    pub(super) fn is_good(&self, a: &Audio) -> bool {
        a.expires_at_ms - EXPIRY_MARGIN_MS > self.now()
    }

    /// The remembered audio of [video], if any (the quality line reads it without asking again).
    pub fn known(&self, video: &str) -> Option<Audio> {
        hold(&self.cache).get(video).cloned()
    }

    /// [video]'s address is remembered and good: [Streams::resolve] answers without asking.
    pub fn ready(&self, video: &str) -> bool {
        self.known(video).is_some_and(|a| self.is_good(&a))
    }

    /// Forgets [video]'s address: the next play asks for a new one (its stream broke mid-song).
    pub fn forget(&self, video: &str) {
        hold(&self.cache).remove(video);
    }

    /// Everybody asked for [video] in turn. When nobody gave it and it may be the visitor id that was refused, once more with
    /// another: YouTube decides by the id whether a client that proves nothing gets a song at all, only its first minute, or
    /// all of it, and an id it dislikes stays so for as long as it is kept (12-27, InnerTubeX's findings of 12-25).
    fn ask_all(&self, video: &str, itag: i32, asked: &mut Asked) -> Option<Audio> {
        let t = Instant::now();
        let mut turn = Turn {
            visitor: self.visitor(false),
            ..Turn::default()
        };
        asked.steps.push(format!("visitor id {} ms", ms(t)));
        asked.lines.push(String::new());
        let mut others = 0;
        loop {
            let found = self.ask_turn(video, itag, &mut turn, asked);
            let sent = if turn.visitor.is_some() { "sent" } else { "none" };
            asked.lines[0] = format!("video {video}, visitor id {sent}");
            if found.is_some() && turn.players {
                self.age_visitor(turn.visitor.as_deref());
            }
            if found.is_some() || !turn.doubt {
                return found;
            }
            let t = Instant::now();
            let other = (others < OTHER_VISITORS).then(|| self.other_visitor(turn.visitor.as_deref()));
            let Some(other) = other.flatten() else {
                if others > 0 {
                    *hold(&self.visitor_rest) = self.now() + VISITOR_REST_MS;
                }
                return None;
            };
            others += 1;
            asked.steps.push(format!("another visitor id {} ms", ms(t)));
            asked.lines.push("with another visitor id:".into());
            turn = Turn {
                visitor: Some(other),
                again: true,
                players: turn.players,
                ..Turn::default()
            };
        }
    }

    /// The app's player was refused with [refused], another client gave the song: it plays, and the next song asks with a new
    /// id. (An id as young as that is left: it is not the id every time.)
    fn age_visitor(&self, refused: Option<&str>) {
        let now = self.now();
        if let Some((v, at)) = &mut *hold(&self.visitor)
            && Some(&**v) == refused
            && now - *at >= VISITOR_REST_MS
        {
            *at = now - VISITOR_MS;
        }
    }

    /// A visitor id in place of [refused]: the one another song's search has changed it to by now, else a new one. What was
    /// refused to the old one is forgotten with it (not what was refused to the account, which does not go by it). None:
    /// there is none, or the last ones did not help either.
    fn other_visitor(&self, refused: Option<&str>) -> Option<String> {
        let other = |v: &String| Some(&**v) != refused;
        let changed = self.visitor(false).filter(other);
        let resting = self.now() < *hold(&self.visitor_rest);
        let v = match changed {
            None if !resting => self.visitor(true).filter(other),
            v => v,
        }?;
        hold(&self.refused).retain(|(_, client), _| account_profile(client).is_some());
        hold(&self.demoted).retain(|client, _| account_profile(client).is_some());
        Some(v)
    }

    /// The app's player, then the signed-out clients, all with [turn]'s visitor id.
    fn ask_turn(&self, video: &str, itag: i32, turn: &mut Turn, asked: &mut Asked) -> Option<Audio> {
        if !turn.again || std::mem::take(&mut turn.players) {
            let found = self.ask_premium(video, itag, turn, asked);
            if found.is_some() {
                return found;
            }
        }
        for c in self.order() {
            let label = c.label();
            if self.is_refused(video, &label) {
                asked
                    .lines
                    .push(format!("{label}: passed over (its bytes were refused for this song)"));
                asked.steps.push(format!("{label} passed over"));
                continue;
            }
            let t = Instant::now();
            let mut answer = self.ask(video, c, turn.visitor.as_deref());
            // (asked to sign in: the visitor id kept may be the one refused; a new one, once, then the same client again)
            if answer.status == LOGIN && !turn.renewed && !turn.again {
                turn.renewed = true;
                if let Some(new) = self.visitor(true).filter(|n| Some(n) != turn.visitor.as_ref()) {
                    answer = self.ask(video, c, Some(&new));
                    turn.visitor = Some(new);
                }
            }
            turn.doubt |= answer.http == 400;
            asked.lines.push(answer.line());
            asked.steps.push(format!("{label} {} {} ms", answer.said(), ms(t)));
            let same = answer.audio.iter().position(|a| itag != 0 && a.itag == itag);
            if answer.audio.is_empty() {
                continue;
            }
            let mut a = answer.audio.swap_remove(same.unwrap_or(0));
            a.asked_at_ms = self.now();
            // (a video's picture came with the same answer: it is not asked for a second time)
            self.note_pictures(video, answer.pictures);
            // (b97: the first megabyte only is no address to play: the next client)
            match self.passes(&a, asked) {
                Ok(()) => return Some(a),
                Err(d) => turn.doubt |= d.forbidden,
            }
        }
        None
    }

    /// The app's player first (InnerTubeX, signed in when the user is: user card 12-13 "InnerTubeX 라이브러리 추가"), its
    /// answer checked past the first megabyte like any other; then the signed-out clients. None when it is not set up, gave
    /// nothing, or not the format a playing song reads.
    ///
    /// 3.15.0 (user 12-23 "유튜브 뮤직이 아니라 영상만 받아오면 플미 아니어도 되지 않나", "그정돈 부계로 가능"): every signed-in account is
    /// first taken for a Premium one, whose songs come without a token. Another's stop at the first megabyte with HTTP 403;
    /// then the player is asked once more, less that profile, which makes it ask with a token from the page it already has.
    /// When that came with what a free account hears, the app is told to ask so from the first ([Host::needs_token]). Premium's
    /// own formats tell the opposite: the refusal was that song's, or the account has Premium now.
    ///
    /// When nobody is signed in it asks with the visitor id: a refusal of that is told in [turn].
    fn ask_premium(&self, video: &str, itag: i32, turn: &mut Turn, asked: &mut Asked) -> Option<Audio> {
        let (first, tokenless) = self.player_answer(video, itag, turn, false, asked)?;
        let (a, again) = match self.passes(&first, asked) {
            Ok(()) => (first, false),
            Err(d) if d.forbidden && tokenless => {
                let (a, _) = self.player_answer(video, itag, turn, true, asked)?;
                self.passes(&a, asked).ok()?;
                (a, true)
            }
            Err(d) => {
                turn.players = d.forbidden && account_profile(&first.client).is_none();
                turn.doubt |= turn.players;
                return None;
            }
        };
        if account_profile(&a.client).is_some_and(|p| p.ends_with(WITH_TOKEN)) {
            let premium = PREMIUM_ITAGS.contains(&a.itag);
            if again || premium {
                self.host.needs_token(!premium);
            }
        }
        Some(a)
    }

    /// What the app's player gives for [video], not checked yet, and whether a token could still help
    /// ([Premium::tokenless]). [again]: asked a second time, for the self test.
    fn player_answer(
        &self,
        video: &str,
        itag: i32,
        turn: &mut Turn,
        again: bool,
        asked: &mut Asked,
    ) -> Option<(Audio, bool)> {
        let refused: Vec<String> = hold(&self.refused)
            .keys()
            .filter(|(v, _)| v == video)
            .filter_map(|(_, c)| c.strip_prefix(ITX)?.split(" (").next().map(String::from))
            .collect();
        let t = Instant::now();
        let said = self.host.premium(video, &refused, turn.visitor.as_deref())?;
        turn.players = said.visitor_refused;
        turn.doubt |= said.visitor_refused;
        let word = match (&said.audio, &said.line) {
            // (which profile: with a token or, when none could be made, another one without)
            (Some(a), _) if again => format!("answered ({})", account_profile(&a.client).unwrap_or(&a.client)),
            (Some(_), _) => "answered".into(),
            (None, None) => "nothing".into(),
            // ("video <id>: none (…)": which song is in the line already)
            (None, Some(why)) => {
                let why = why.strip_prefix(&format!("video {video}: ")).unwrap_or(why);
                format!("nothing ({})", take(why, 200))
            }
        };
        let who = if again {
            "InnerTubeX again for a token"
        } else {
            "InnerTubeX"
        };
        asked.steps.push(format!("{who} {word} {} ms", ms(t)));
        let Some(mut a) = said.audio else {
            asked
                .lines
                .push(format!("{who}: {}", said.line.as_deref().unwrap_or("nothing")));
            return None;
        };
        a.asked_at_ms = self.now();
        if itag != 0 && a.itag != itag {
            asked.lines.push(format!(
                "{}: another format (itag {}) than the one playing ({itag})",
                a.client, a.itag
            ));
            asked.steps.push(format!("another format (itag {})", a.itag));
            return None;
        }
        Some((a, said.tokenless))
    }

    /// [CLIENTS], those refused for some song lately asked last.
    pub(super) fn order(&self) -> Vec<&'static Client> {
        let now = self.now();
        let mut demoted = hold(&self.demoted);
        demoted.retain(|_, until| *until > now);
        let mut all: Vec<&Client> = CLIENTS.iter().collect();
        all.sort_by_key(|c| demoted.contains_key(&c.label()));
        all
    }

    fn is_refused(&self, video: &str, client: &str) -> bool {
        let now = self.now();
        let mut refused = hold(&self.refused);
        refused.retain(|_, until| *until > now);
        refused.contains_key(&(video.to_string(), client.to_string()))
    }

    fn refuse(&self, video: &str, client: &str) {
        let now = self.now();
        hold(&self.refused).insert((video.into(), client.into()), now + REFUSED_MS);
        hold(&self.demoted).insert(client.into(), now + DEMOTED_MS);
    }

    // ---- its first bytes

    /// Whether [a]'s bytes go on past the first megabyte; a client whose do not is passed over for the song.
    fn passes(&self, a: &Audio, asked: &mut Asked) -> Result<(), Denied> {
        let t = Instant::now();
        let checked = self.checked(a);
        let word = match &checked {
            Ok(true) => "came".into(),
            Ok(false) => "did not answer".into(),
            Err(d) => format!("refused ({}{})", d.why, for_kind(a)),
        };
        asked.steps.push(format!("range past 1 MB {word} {} ms", ms(t)));
        let Err(d) = checked else { return Ok(()) };
        self.refuse(&a.video_id, &a.client);
        asked.lines.push(format!(
            "{}: bytes past the first megabyte refused ({})",
            a.client, d.why
        ));
        Err(d)
    }

    /// 2.8.5 (user 12-13 "유튜브 뮤직 관련 프로세스 반응속도만 좀 더 빨라졌으면", "걍 유튜브 뮤직 컨텐츠를 누르고 재생까지
    /// 오래걸림"). Before a song's first sound two ranges came one after the other: the one past the first megabyte
    /// ([Streams::reaches], thrown away once it had come), then the song's first one, asked by the player. Now the first
    /// range is fetched while the other is checked, and both are handed to the player with the address ([Streams::head]):
    /// the check costs the start nothing, and its range is not fetched a second time. False: the network failed, nothing
    /// learnt.
    fn checked(&self, a: &Audio) -> Result<bool, Denied> {
        let mut kept: Head = Vec::new();
        if let Some(run) = self.beside.as_ref().filter(|_| a.bytes > AUTH_BOUNDARY + CHUNK) {
            let first = Arc::new(Slot::default());
            kept.push((0, first.clone()));
            let (net, a) = (self.net.clone(), a.clone());
            run(Box::new(move || first.fill(fetch(&*net, &a, 0, CHUNK - 1))));
        }
        let reached = self.reaches(a)?;
        let came = reached.is_some();
        if let Some((from, bytes)) = reached {
            let came = Slot::default();
            came.fill(Ok(bytes));
            kept.push((from, Arc::new(came)));
        }
        if !kept.is_empty() {
            let mut heads = hold(&self.heads);
            heads.retain(|(url, _)| *url != a.url);
            heads.push((a.url.clone(), kept));
            if heads.len() > HEADS {
                heads.remove(0);
            }
        }
        Ok(came)
    }

    /// The ranges of [url] that came, or are coming, with its address; taken once, by the player.
    pub fn head(&self, url: &str) -> Head {
        let mut heads = hold(&self.heads);
        let at = heads.iter().position(|(u, _)| u == url);
        at.map(|i| heads.remove(i).1).unwrap_or_default()
    }

    /// Whether [a]'s bytes past [AUTH_BOUNDARY] come: one range as large as a play fetches from there (from the start when
    /// the file is shorter), with where it begins. None: the network failed (nothing learnt, the address is tried). An
    /// error: why not ("HTTP 403 at 1024 KB").
    fn reaches(&self, a: &Audio) -> Result<Option<(i64, Vec<u8>)>, Denied> {
        let (from, to) = past(a);
        let want = to - from + 1;
        let denied = |why, forbidden| Err(Denied { why, forbidden });
        match fetch(&*self.net, a, from, to) {
            Ok(b) if b.len() as i64 == want => Ok(Some((from, b))),
            Ok(b) => denied(
                format!("short range at {} KB ({} of {want} bytes)", from / 1024, b.len()),
                false,
            ),
            Err(Fault::Short(why)) => denied(format!("range at {} KB {why}", from / 1024), false),
            Err(f) if f.is_refusal() => denied(format!("{f} at {} KB", from / 1024), f == Fault::Refused(403)),
            Err(_) => Ok(None),
        }
    }

    /// [video]'s bytes for the player, its address asked for first; None when nobody gave one.
    pub fn open(self: &Arc<Streams>, video: &str, ahead: Runner) -> Option<Range> {
        let a = self.resolve(video, false, 0)?;
        let head = self.head(&a.url);
        let (net, again, told, video) = (self.net.clone(), self.clone(), self.clone(), video.to_string());
        let itag = a.itag;
        let refused = Arc::new(Mutex::new(None));
        let why = refused.clone();
        Some(
            Range::new(
                a,
                Box::new(move |a, from, to| {
                    let got = fetch(&*net, a, from, to);
                    if let Err(f) = &got
                        && f.is_refusal()
                    {
                        *hold(&refused) = Some(format!("{f} at {} KB{}", from / 1024, for_kind(a)));
                    }
                    got
                }),
                // (none: it was about to expire)
                Box::new(move || {
                    let why = hold(&why).take().unwrap_or_else(|| "about to expire".into());
                    again.address(&video, true, itag, Some(why))
                }),
                ahead,
                self.now.clone(),
            )
            .telling(Box::new(move |a, at, f, refreshed| {
                told.note_break(a, at, f, refreshed)
            }))
            .first(self.sound.clone())
            .with_head(head),
        )
    }

    /// A playing stream broke ([Range] gave up on the range at byte [at]): kept for the self test, and a client whose bytes
    /// were refused there is passed over for the song, so the reopen asks another. No address.
    pub fn note_break(&self, a: &Audio, at: i64, f: &Fault, refreshed: bool) {
        let part = if a.bytes > 0 { at * 100 / a.bytes } else { 0 };
        let age = match a.asked_at_ms {
            0 => String::new(),
            t => format!("{}s after the address was asked", (self.now() - t) / 1000),
        };
        hold(&self.last).broke = Some(format!(
            "video {}, {}, itag {}: {f} at {} KB of {} KB ({part}%){}, {age}, address asked again: {}",
            a.video_id,
            a.client,
            a.itag,
            at / 1024,
            a.bytes / 1024,
            for_kind(a),
            if refreshed { "yes" } else { "no" }
        ));
        if f.is_refusal() {
            self.refuse(&a.video_id, &a.client);
        }
        self.forget(&a.video_id);
    }

    /// Plan Y0, the device probe: every client's answer for [video], then for each client that offered audio the first
    /// 64 KB and one full-size range past the first megabyte (b97), fetched as a play would. Nothing is played or kept.
    pub fn probe(&self, video: &str) -> Probe {
        let probe = |status, summary: &str, detail: Vec<String>| Probe {
            status,
            summary: summary.into(),
            detail: detail.join("\n"),
        };
        if !is_video_id(video) {
            return probe("SKIP", "not a video id", Vec::new());
        }
        let visitor = self.visitor(false);
        let answers: Vec<Answer> = CLIENTS.iter().map(|c| self.ask(video, c, visitor.as_deref())).collect();
        let mut lines = vec![format!(
            "visitor id: {}",
            if visitor.is_some() { "yes" } else { "none" }
        )];
        lines.extend(answers.iter().map(Answer::line));
        let offered: Vec<&Audio> = answers.iter().filter_map(|a| a.audio.first()).collect();
        if offered.is_empty() {
            return probe("FAIL", "no client gave a playable audio format", lines);
        }
        let mut good = None;
        let mut began = false;
        for a in offered {
            let t = Instant::now();
            let first = match fetch(&*self.net, a, 0, a.bytes.min(PROBE_BYTES) - 1) {
                Ok(b) if b.is_empty() => Err("no bytes".into()),
                Ok(b) => Ok(format!("{} bytes in {} ms", b.len(), ms(t))),
                Err(f) => Err(f.to_string()),
            };
            let first = match first {
                Ok(f) => f,
                Err(why) => {
                    lines.push(format!("{} first range: {why}", a.client));
                    continue;
                }
            };
            began = true;
            let (from, to) = past(a);
            let next = match fetch(&*self.net, a, from, to) {
                Ok(b) if b.len() as i64 == to - from + 1 => "OK".into(),
                Ok(b) => format!("short ({} bytes)", b.len()),
                Err(f) => f.to_string(),
            };
            lines.push(format!("{} first range: {first}; past 1 MB: {next}", a.client));
            if next == "OK" && good.is_none() {
                good = Some(a);
            }
        }
        match good {
            Some(a) => probe("PASS", &format!("{}, bytes past 1 MB come", a.describe()), lines),
            None if began => probe(
                "FAIL",
                "only the first megabyte comes (every client refused past it): the song stops after ~1 minute",
                lines,
            ),
            None => probe("FAIL", "the bytes were refused", lines),
        }
    }
}

/// ", address for IPv6": the kind [a]'s address was made for, not the address.
fn for_kind(a: &Audio) -> &'static str {
    match made_for(&a.url) {
        Some(Family::V4) => ", address for IPv4",
        Some(Family::V6) => ", address for IPv6",
        None => "",
    }
}

/// The range that tells whether an address goes on past the first megabyte: its first and last byte.
pub(super) fn past(a: &Audio) -> (i64, i64) {
    let from = if a.bytes > AUTH_BOUNDARY + CHUNK {
        AUTH_BOUNDARY
    } else {
        0
    };
    (from, a.bytes.min(from + CHUNK) - 1)
}
