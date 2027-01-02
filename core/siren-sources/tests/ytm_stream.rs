//! YouTube Music's direct stream (user 12-12 "직접받기"): the player answer read, the audio picked, the limits kept (as the
//! app's YtmStreamTest had it).

use siren_match::fallback::Want;
use siren_net::{Answer, Family, Http, NetError, Request};
use siren_sources::ytm::picture::{Codec, FilmWant, Picture, choose, pictures, tallest};
use siren_sources::ytm::plain::videos;
use siren_sources::ytm::radio::{Pairs, pairs};
use siren_sources::ytm::range::{Fault, Range, Runner};
use siren_sources::ytm::stream::{
    AUTH_BOUNDARY, AccountFilm, Audio, CHUNK, CLIENTS, EXPIRY_MARGIN_MS, Host, Premium, Streams, VISITOR, VISITOR_MS,
    fetch, is_media_url, made_for, pick,
};
use siren_text::json::{self, Object, Value};
use std::sync::atomic::{AtomicBool, AtomicI64, Ordering::Relaxed};
use std::sync::{Arc, Mutex};
use std::time::Duration;

const VID: &str = "abcdefghijk";
const OTHER: &str = "abcdefghijz";
const THIRD: &str = "abcdefghijy";

/// A format, with [more] put in place of or beside its own names.
fn format(itag: i32, mime: &str, kbps: i32, more: Object) -> Value {
    let url = format!("https://rr1---sn-test.googlevideo.com/videoplayback?id=x&itag={itag}");
    let o = Object::new()
        .put("itag", itag)
        .put("mimeType", mime)
        .put("bitrate", kbps * 1000)
        .put("averageBitrate", kbps * 1000)
        .put("contentLength", "3449447")
        .put("approxDurationMs", "213000")
        .put("audioSampleRate", "44100")
        .put("url", url);
    let (own, more) = (Value::from(o), Value::from(more));
    let left = own.entries().iter().filter(|(k, _)| !more.has(k));
    Value::Object(left.chain(more.entries()).cloned().collect())
}

fn aac(itag: i32, kbps: i32, more: Object) -> Value {
    format(itag, r#"audio/mp4; codecs="mp4a.40.2""#, kbps, more)
}

fn answer(status: &str, formats: Vec<Value>) -> Object {
    let reason = if status == "OK" { "" } else { "Sign in" };
    Object::new()
        .put(
            "playabilityStatus",
            Object::new().put("status", status).put("reason", reason),
        )
        .put("videoDetails", Object::new().put("lengthSeconds", "213"))
        .put(
            "streamingData",
            Object::new()
                .put("expiresInSeconds", "21540")
                .put("adaptiveFormats", Value::Array(formats)),
        )
}

fn full() -> Vec<Value> {
    vec![
        format(137, r#"video/mp4; codecs="avc1.640028""#, 4000, Object::new()),
        format(139, r#"audio/mp4; codecs="mp4a.40.5""#, 50, Object::new()),
        aac(140, 130, Object::new()),
        format(249, r#"audio/webm; codecs="opus""#, 49, Object::new()),
        format(251, r#"audio/webm; codecs="opus""#, 136, Object::new()),
    ]
}

#[derive(Clone)]
struct Call {
    headers: Vec<(String, String)>,
    body: Value,
}

impl Call {
    fn header(&self, name: &str) -> Option<&str> {
        let h = self.headers.iter().find(|(k, _)| k.eq_ignore_ascii_case(name));
        h.map(|(_, v)| &**v)
    }

    fn client(&self) -> &Value {
        self.body.child("context").unwrap().child("client").unwrap()
    }

    fn version(&self) -> String {
        self.client().text("clientVersion")
    }
}

type Play = Box<dyn Fn(&Call) -> (u16, String) + Send + Sync>;
/// Which media fetches are refused: by the User-Agent and the first byte.
type Refuse = Box<dyn Fn(&str, i64) -> Option<Fault> + Send + Sync>;
/// The signed-in player: its audio, by the profiles refused for the song.
type Player = Box<dyn Fn(&[String]) -> Option<Audio> + Send + Sync>;

/// Its picture, by the profiles refused for that.
type Films = Box<dyn Fn(&[String]) -> AccountFilm + Send + Sync>;

/// Player requests in [calls]; visitor id requests apart in [visits], answered with "VD1", "VD2", …; media fetches in
/// [fetched] (User-Agent, from, to), the kind of internet address each was to go over in [over]; [premium]: what the app's
/// signed-in player says (none: it is not set up); [player]: what it gives, by the profiles refused; [tokens]: what the app
/// was told of the account.
struct Fake {
    play: Mutex<Play>,
    refuse: Mutex<Refuse>,
    calls: Mutex<Vec<Call>>,
    visits: Mutex<Vec<Call>>,
    fetched: Mutex<Vec<(String, i64, i64)>>,
    over: Mutex<Vec<Option<Family>>>,
    premium: Mutex<Option<String>>,
    player: Mutex<Option<Player>>,
    asked: Mutex<Vec<Vec<String>>>,
    films: Mutex<Option<Films>>,
    /// What its picture was asked with: the height, VP9, the profiles refused.
    filmed: Mutex<Vec<(i32, bool, Vec<String>)>>,
    tokens: Mutex<Vec<bool>>,
    started: Mutex<Vec<String>>,
    now: AtomicI64,
}

struct Shared(Arc<Fake>);

impl Http for Shared {
    fn send(&self, r: &Request) -> Result<Answer, NetError> {
        let answer = |code, body: Vec<u8>| Answer {
            code,
            headers: Vec::new(),
            body,
        };
        let header = |(k, v): &(&str, &str)| (k.to_string(), v.to_string());
        let mut call = Call {
            headers: r.headers.iter().map(header).collect(),
            body: Value::Null,
        };
        for name in ["Cookie", "Authorization", "X-Goog-AuthUser"] {
            assert_eq!(call.header(name), None, "signed out");
        }
        assert!(!r.follow);
        if r.method == "GET" {
            let (url, range) = r.url.rsplit_once("&range=").unwrap();
            assert!(is_media_url(url) && r.hosts == Some(&[".googlevideo.com"]));
            let (from, to) = range.split_once('-').unwrap();
            let (from, to): (i64, i64) = (from.parse().unwrap(), to.parse().unwrap());
            let agent = call.header("User-Agent").unwrap().to_string();
            self.0.fetched.lock().unwrap().push((agent.clone(), from, to));
            self.0.over.lock().unwrap().push(r.over);
            return match (self.0.refuse.lock().unwrap())(&agent, from) {
                None => Ok(answer(200, vec![0; (to - from + 1) as usize])),
                Some(Fault::Refused(code)) => Ok(answer(code, Vec::new())),
                Some(f) => Err(NetError::Failed(f.to_string())),
            };
        }
        assert_eq!(r.hosts, Some(&["www.youtube.com"][..]));
        assert_eq!(r.over, None);
        call.body = json::object(std::str::from_utf8(r.body.as_ref().unwrap()).unwrap()).unwrap();
        if r.url == VISITOR {
            let mut visits = self.0.visits.lock().unwrap();
            visits.push(call);
            let id = Object::new().put("visitorData", format!("VD{}", visits.len()));
            let body = Value::from(Object::new().put("responseContext", id)).written();
            return Ok(answer(200, body.into_bytes()));
        }
        let (code, body) = (self.0.play.lock().unwrap())(&call);
        self.0.calls.lock().unwrap().push(call);
        Ok(answer(code, body.into_bytes()))
    }
}

impl Host for Shared {
    fn premium(&self, video: &str, refused: &[String], _: Option<&str>) -> Option<Premium> {
        if let Some(player) = &*self.0.player.lock().unwrap() {
            self.0.asked.lock().unwrap().push(refused.to_vec());
            let audio = player(refused).map(|a| Audio {
                video_id: video.into(),
                ..a
            });
            let line = audio.is_none().then(|| format!("video {video}: none (timed out)"));
            let tokenless = audio.as_ref().is_some_and(|a| a.client == by(NO_TOKEN, 0).client);
            return Some(Premium { audio, line, tokenless });
        }
        let line = self.0.premium.lock().unwrap().clone();
        line.map(|l| Premium {
            audio: None,
            line: Some(l),
            tokenless: false,
        })
    }

    fn film(&self, _: &str, height: i32, vp9: bool, refused: &[String]) -> Option<AccountFilm> {
        let films = self.0.films.lock().unwrap();
        let said = films.as_ref()?(refused);
        let asked = (height, vp9, refused.to_vec());
        self.0.filmed.lock().unwrap().push(asked);
        Some(said)
    }

    fn needs_token(&self, needs: bool) {
        self.0.tokens.lock().unwrap().push(needs);
    }

    fn started(&self, line: &str) {
        self.0.started.lock().unwrap().push(line.into());
    }
}

/// A made-up YouTube and the streams that ask it. [beside]: the first range is fetched with the check (off in most: they
/// count the check's fetches).
fn made(beside: bool, play: impl Fn(&Call) -> (u16, String) + Send + Sync + 'static) -> (Arc<Fake>, Arc<Streams>) {
    let f = Arc::new(Fake {
        play: Mutex::new(Box::new(play)),
        refuse: Mutex::new(Box::new(|_, _| None)),
        calls: Mutex::default(),
        visits: Mutex::default(),
        fetched: Mutex::default(),
        over: Mutex::default(),
        premium: Mutex::default(),
        player: Mutex::default(),
        asked: Mutex::default(),
        films: Mutex::default(),
        filmed: Mutex::default(),
        tokens: Mutex::default(),
        started: Mutex::default(),
        now: AtomicI64::new(1_000_000),
    });
    let clock = f.clone();
    let s = Streams::new(
        Arc::new(Shared(f.clone())),
        Arc::new(Shared(f.clone())),
        Arc::new(move || clock.now.load(Relaxed)),
        beside.then(at_once),
    );
    (f, Arc::new(s))
}

fn at_once() -> Runner {
    Arc::new(|job| job())
}

fn ok(formats: Vec<Value>) -> (u16, String) {
    (200, Value::from(answer("OK", formats)).written())
}

fn says(status: &str) -> (u16, String) {
    (200, Value::from(answer(status, Vec::new())).written())
}

impl Fake {
    fn calls(&self) -> Vec<Call> {
        self.calls.lock().unwrap().clone()
    }

    fn visits(&self) -> usize {
        self.visits.lock().unwrap().len()
    }

    fn fetched(&self) -> Vec<(String, i64, i64)> {
        std::mem::take(&mut *self.fetched.lock().unwrap())
    }

    fn refuse(&self, f: impl Fn(&str, i64) -> Option<Fault> + Send + Sync + 'static) {
        *self.refuse.lock().unwrap() = Box::new(f);
    }

    fn play(&self, f: impl Fn(&Call) -> (u16, String) + Send + Sync + 'static) {
        *self.play.lock().unwrap() = Box::new(f);
    }

    fn player(&self, f: impl Fn(&[String]) -> Option<Audio> + Send + Sync + 'static) {
        *self.player.lock().unwrap() = Some(Box::new(f));
    }

    fn films(&self, f: impl Fn(&[String]) -> AccountFilm + Send + Sync + 'static) {
        *self.films.lock().unwrap() = Some(Box::new(f));
    }

    fn filmed(&self) -> Vec<(i32, bool, Vec<String>)> {
        std::mem::take(&mut *self.filmed.lock().unwrap())
    }

    /// What the signed-in player was asked (the profiles refused), and what the app was told of the account, since last.
    fn account(&self) -> (Vec<Vec<String>>, Vec<bool>) {
        let asked = std::mem::take(&mut *self.asked.lock().unwrap());
        (asked, std::mem::take(&mut *self.tokens.lock().unwrap()))
    }

    /// The last line on a song's start.
    fn line(&self) -> String {
        self.started.lock().unwrap().last().unwrap().clone()
    }

    fn later(&self, ms: i64) {
        self.now.fetch_add(ms, Relaxed);
    }
}

const PAST: (i64, i64) = (AUTH_BOUNDARY, AUTH_BOUNDARY + CHUNK - 1);

/// 2.8.5, user 12-13 "걍 유튜브 뮤직 컨텐츠를 누르고 재생까지 오래걸림": the song's first range is fetched beside the check of
/// the range past the first megabyte, and both are handed to the player with the address, once: the player's first read
/// waits for no fetch of its own, and the checked range is not fetched twice.
#[test]
fn the_first_range_comes_with_the_address_and_the_checked_one_is_kept() {
    let (f, s) = made(true, |_| ok(full()));
    let a = s.resolve(VID, false, 0).unwrap();
    let asked = f.fetched();
    assert_eq!(asked, [(a.ua.clone(), 0, CHUNK - 1), (a.ua.clone(), PAST.0, PAST.1)]);
    let head = s.head(&a.url);
    assert_eq!(head.iter().map(|(at, _)| *at).collect::<Vec<_>>(), [0, AUTH_BOUNDARY]);
    let size = |s: &siren_sources::ytm::range::Slot| s.wait(Duration::ZERO).unwrap().len() as i64;
    assert!(head.iter().all(|(_, slot)| size(slot) == CHUNK));
    assert!(s.head(&a.url).is_empty(), "handed over once");
    // (the player reads the start and past the megabyte from what came with the address)
    s.forget(VID);
    let r = s.open(VID, Arc::new(|_| ())).unwrap();
    f.fetched();
    assert_eq!(r.read(0, 100).unwrap().len(), 100);
    assert_eq!(r.read(AUTH_BOUNDARY + 5, 100).unwrap().len(), 100);
    assert!(f.fetched().is_empty(), "no fetch of its own for those");
    // (how long it took is kept for the self test, without the address)
    let line = f.started.lock().unwrap().last().unwrap().clone();
    assert!(line.contains(&format!("video {VID}: address from ")) && line.contains("range past 1 MB came"));
    assert!(!line.contains("googlevideo"));
    // (a client refused past the megabyte hands nothing over; the next client's ranges are)
    f.refuse(|ua, from| (ua == CLIENTS[0].ua && from >= AUTH_BOUNDARY).then_some(Fault::Refused(403)));
    let b = s.resolve(OTHER, false, 0).unwrap();
    assert_eq!(b.client, CLIENTS[1].label());
    assert_eq!(s.head(&b.url).len(), 2);
}

#[test]
fn a_first_range_that_failed_is_fetched_by_the_player_as_any_other() {
    let (f, s) = made(true, |_| ok(full()));
    // (the first range's fetch fails once, the check's comes)
    let failed = Mutex::new(false);
    f.refuse(move |_, from| {
        let first = from == 0 && !std::mem::replace(&mut *failed.lock().unwrap(), true);
        first.then(|| Fault::Network("network".into()))
    });
    let r = s.open(VID, at_once()).unwrap();
    assert_eq!(r.read(0, 64).unwrap().len(), 64);
    assert_eq!(f.fetched().iter().filter(|(_, from, _)| *from == 0).count(), 2);
}

#[test]
fn aac_first_then_opus_then_he_aac() {
    let a = pick(&answer("OK", full()).into(), VID, &CLIENTS[0], 1_000_000);
    assert_eq!(a.iter().map(|a| a.itag).collect::<Vec<_>>(), [140, 251, 249, 139]);
    let best = &a[0];
    assert_eq!(best.codec(), "AAC");
    assert_eq!(best.kbps, 130);
    assert_eq!(best.duration_ms, 213_000);
    assert_eq!(best.khz, 44.1);
    assert_eq!(best.expires_at_ms, 1_000_000 + 21_540_000);
    assert_eq!(best.ua, CLIENTS[0].ua);
}

#[test]
fn formats_that_cannot_be_played_as_they_are_are_passed_over() {
    let o = Object::new;
    let bad = vec![
        aac(140, 130, o().put("url", "").put("signatureCipher", "s=x&url=y")),
        aac(141, 256, o().put("drmFamilies", Value::Array(vec!["WIDEVINE".into()]))),
        aac(142, 200, o().put("isDrc", true)),
        aac(143, 190, o().put("audioTrack", o().put("audioIsDefault", false))),
        aac(
            144,
            180,
            o().put("url", "http://rr1---sn-test.googlevideo.com/videoplayback"),
        ),
        aac(145, 170, o().put("url", "https://evil.example/videoplayback")),
        aac(146, 160, o().put("contentLength", "")),
        format(251, r#"audio/webm; codecs="opus""#, 136, o()),
    ];
    let a = pick(&answer("OK", bad).into(), VID, &CLIENTS[0], 0);
    assert_eq!(a.iter().map(|a| a.itag).collect::<Vec<_>>(), [251]);
}

#[test]
fn signed_out_and_as_the_native_client() {
    // (no cookie, no token, no account index: the made-up web says so of every request)
    let (f, s) = made(false, |_| ok(full()));
    assert!(s.resolve(VID, false, 0).is_some());
    let [c] = &f.calls()[..] else { panic!() };
    assert_eq!(c.header("User-Agent"), Some(CLIENTS[0].ua));
    assert_eq!(c.client().text("clientName"), "ANDROID_VR");
    assert_eq!(c.client().int("androidSdkVersion", 0), 32);
    assert_eq!(c.body.text("videoId"), VID);
}

#[test]
fn an_anonymous_visitor_id_goes_with_the_player_request() {
    // (b92: without it YouTube asked the user's phone to sign in; user approved sending it, card 12-12 23:39 KST)
    let (f, s) = made(false, |_| ok(full()));
    s.resolve(VID, false, 0);
    assert_eq!(f.visits(), 1);
    let [c] = &f.calls()[..] else { panic!() };
    assert_eq!(c.client().text("visitorData"), "VD1");
    assert_eq!(c.header("X-Goog-Visitor-Id"), Some("VD1"));
    assert_eq!(c.header("X-YouTube-Client-Name"), Some("28"));
    // (kept: the next song asks with the same one)
    s.resolve(OTHER, false, 0);
    assert_eq!(f.visits(), 1);
    f.later(VISITOR_MS);
    s.resolve(THIRD, false, 0);
    assert_eq!(f.visits(), 2, "a new one after it ages");
}

#[test]
fn asked_to_sign_in_a_new_visitor_id_is_tried_once() {
    let (f, s) = made(false, |c| match &*c.client().text("visitorData") {
        "VD1" => says("LOGIN_REQUIRED"),
        _ => ok(full()),
    });
    let a = s.resolve(VID, false, 0).unwrap();
    assert_eq!(a.client, CLIENTS[0].label());
    assert_eq!((f.visits(), f.calls().len()), (2, 2));
}

/// 3.0.1 (user 12-17 "유튜브 자막을 못가져오던데"): the player answer beside its audio (the caption tracks), asked as a song's
/// audio is: signed out, the visitor id, a new one once when asked to sign in, the next client after that.
#[test]
fn the_player_answer_beside_its_audio() {
    let first = "1.65.10";
    let (f, s) = made(false, move |c| {
        if c.client().text("visitorData") == "VD1" || c.version() == first {
            return says("LOGIN_REQUIRED");
        }
        (
            200,
            Value::from(answer("OK", full()).put("captions", Object::new().put("ko", 1))).written(),
        )
    });
    let p = s.details(VID).unwrap();
    assert!(!p.has("streamingData"), "no address is handed on");
    assert_eq!(p.child("videoDetails").unwrap().text("lengthSeconds"), "213");
    assert_eq!(p.child("captions").unwrap().int("ko", 0), 1);
    // the first client twice (a new visitor id once), then the second
    assert_eq!(f.visits(), 2);
    let versions: Vec<String> = f.calls().iter().map(Call::version).collect();
    assert_eq!(versions, [first, first, "1.43.32"]);
    assert!(f.calls().iter().all(|c| c.header("X-Goog-Visitor-Id").is_some()));
    let said = "ANDROID_VR 1.65.10: LOGIN_REQUIRED; ANDROID_VR 1.43.32: OK";
    assert_eq!(s.last().details.unwrap(), said);
    // no client says OK, a broken answer, not a video id: nothing
    f.play(|c| {
        if c.header("User-Agent") == Some(CLIENTS[2].ua) {
            (500, String::new())
        } else {
            says("LOGIN_REQUIRED")
        }
    });
    assert_eq!(s.details(VID), None);
    assert!(s.last().details.unwrap().ends_with("IOS 20.10.4: HTTP 500"));
    let before = (f.calls().len(), f.visits());
    assert_eq!(s.details("../player"), None);
    assert_eq!((f.calls().len(), f.visits()), before, "never asked");
}

#[test]
fn the_ios_client_is_the_last_one_asked_and_why_nothing_played_is_kept() {
    let (f, s) = made(false, |c| match &*c.client().text("clientName") {
        "IOS" => ok(full()),
        _ => says("LOGIN_REQUIRED"),
    });
    let a = s.resolve(VID, false, 0).unwrap();
    assert_eq!((&*a.client, &*a.ua), ("IOS 20.10.4", CLIENTS[2].ua));
    assert_eq!(s.last().miss, None);
    f.play(|_| says("LOGIN_REQUIRED"));
    assert_eq!(s.resolve(OTHER, false, 0), None);
    let miss = s.last().miss.unwrap();
    assert!(miss.starts_with("video abcdefghijz, visitor id sent"), "{miss}");
    assert_eq!(miss.lines().count(), 1 + CLIENTS.len());
    assert!(miss.contains("LOGIN_REQUIRED") && !miss.contains("googlevideo"));
}

#[test]
fn the_next_client_is_asked_when_the_first_gives_nothing() {
    let (f, s) = made(false, |c| match &*c.version() {
        "1.65.10" => says("UNPLAYABLE"),
        _ => ok(full()),
    });
    let a = s.resolve(VID, false, 0).unwrap();
    assert_eq!((a.client, &*a.ua), (CLIENTS[1].label(), CLIENTS[1].ua));
    assert_eq!(f.calls().len(), 2);
}

#[test]
fn the_address_is_remembered_until_close_to_its_expiry() {
    let (f, s) = made(false, |_| ok(full()));
    let a = s.resolve(VID, false, 0);
    assert_eq!(s.resolve(VID, false, 0), a);
    assert_eq!(s.known(VID), a);
    assert_eq!(f.calls().len(), 1);
    f.now.store(a.unwrap().expires_at_ms - EXPIRY_MARGIN_MS + 1, Relaxed);
    s.resolve(VID, false, 0);
    assert_eq!(f.calls().len(), 2, "asked again near the expiry");
    f.later(1_000);
    s.resolve(VID, true, 0);
    assert_eq!(f.calls().len(), 3, "asked again when refused");
}

#[test]
fn a_new_address_mid_song_is_for_the_same_format() {
    // (the song reads Opus 251; a fresh answer would pick AAC 140 first: the same itag is kept, the bytes line up)
    let (_, s) = made(false, |_| ok(full()));
    let a = s.resolve(VID, true, 251).unwrap();
    assert_eq!((a.itag, &*a.codec()), (251, "Opus"));
    // (not offered any more: the best one, the stream then checks the length)
    s.forget(VID);
    assert_eq!(s.resolve(VID, true, 999).unwrap().itag, 140);
}

#[test]
fn nothing_playable_is_none() {
    let (f, s) = made(false, |_| says("UNPLAYABLE"));
    assert_eq!(s.resolve(VID, false, 0), None);
    f.play(|_| (403, String::new()));
    assert_eq!(s.resolve(VID, false, 0), None);
    assert_eq!(s.resolve("../player", false, 0), None, "not a video id: never asked");
}

#[test]
fn answer_lines_carry_no_address() {
    let (_, s) = made(false, |_| ok(full()));
    let line = s.ask(VID, &CLIENTS[0], None).line();
    let said = "ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps 44.1kHz";
    assert!(line.starts_with(said), "{line}");
    assert!(!line.contains("googlevideo"));
}

#[test]
fn the_probe_fetches_the_first_range_and_one_past_the_first_megabyte_and_reports_no_address() {
    let (f, s) = made(false, |_| ok(full()));
    let p = s.probe(VID);
    assert_eq!(p.status, "PASS");
    let asked = f.fetched();
    assert_eq!(asked[0], (CLIENTS[0].ua.into(), 0, 65_535));
    assert_eq!(asked[1], (CLIENTS[0].ua.into(), PAST.0, PAST.1));
    assert_eq!(
        asked.len(),
        2 * CLIENTS.len(),
        "each client's best format, two ranges each"
    );
    assert!(!p.summary.contains("googlevideo") && !p.detail.contains("googlevideo"));
    assert!(p.detail.contains("first range: 65536 bytes"), "{}", p.detail);
    assert!(p.detail.contains("past 1 MB: OK"), "{}", p.detail);
    f.refuse(|_, _| Some(Fault::Refused(403)));
    let p = s.probe(VID);
    assert_eq!(p.status, "FAIL");
    assert!(p.detail.contains("first range: HTTP 403"), "{}", p.detail);
    // (b97: the first megabyte comes, nothing after it: the minute-long song)
    f.refuse(|_, from| (from >= AUTH_BOUNDARY).then_some(Fault::Refused(403)));
    let p = s.probe(VID);
    assert_eq!(p.status, "FAIL");
    assert!(p.summary.starts_with("only the first megabyte comes"), "{}", p.summary);
    assert!(p.detail.contains("past 1 MB: HTTP 403"), "{}", p.detail);
    f.fetched();
    f.play(|_| says("LOGIN_REQUIRED"));
    assert_eq!(s.probe(VID).status, "FAIL");
    assert!(f.fetched().is_empty());
}

#[test]
fn an_address_whose_bytes_stop_at_the_first_megabyte_is_passed_over_for_the_next_client() {
    // (b97 "1분 넘어가면 끊기는": the first client's bytes stop at 1 MB, the second's go on)
    let (f, s) = made(false, |_| ok(full()));
    f.refuse(|ua, from| (ua == CLIENTS[0].ua && from >= AUTH_BOUNDARY).then_some(Fault::Refused(403)));
    assert_eq!(s.resolve(VID, false, 0).unwrap().client, CLIENTS[1].label());
    assert_eq!(f.fetched()[0], (CLIENTS[0].ua.into(), PAST.0, PAST.1));
    // (asked again for the same song: the refused client is not asked at all)
    f.later(1_000);
    let before = f.calls().len();
    assert_eq!(s.resolve(VID, true, 0).unwrap().client, CLIENTS[1].label());
    assert!(f.calls()[before..].iter().all(|c| c.version() != "1.65.10"));
    // (another song: the refused client is asked last for a while)
    let before = f.calls().len();
    s.resolve(OTHER, false, 0);
    assert_eq!(f.calls()[before].version(), "1.43.32");
    // (every client capped: nothing to play, and why is kept)
    f.refuse(|_, from| (from >= AUTH_BOUNDARY).then_some(Fault::Refused(403)));
    assert_eq!(s.resolve(THIRD, false, 0), None);
    let miss = s.last().miss.unwrap();
    assert!(
        miss.contains("bytes past the first megabyte refused (HTTP 403 at 1024 KB)"),
        "{miss}"
    );
    assert!(!miss.contains("googlevideo"));
}

#[test]
fn a_short_file_is_checked_from_its_start_and_a_network_failure_tells_nothing() {
    let (f, s) = made(false, |_| {
        ok(vec![aac(140, 130, Object::new().put("contentLength", "300000"))])
    });
    assert!(s.resolve(VID, false, 0).is_some());
    assert_eq!(f.fetched()[0], (CLIENTS[0].ua.into(), 0, 299_999));
    f.refuse(|_, _| Some(Fault::Network("network".into())));
    assert!(
        s.resolve(OTHER, false, 0).is_some(),
        "a check the network failed is no refusal: the address is tried"
    );
}

#[test]
fn a_stream_that_breaks_while_playing_is_kept_and_its_client_passed_over() {
    let (f, s) = made(false, |_| ok(full()));
    let a = s.resolve(VID, false, 0).unwrap();
    assert_eq!(a.client, CLIENTS[0].label());
    f.later(62_000);
    s.note_break(&a, 1_048_576, &Fault::Refused(403), true);
    let line = s.last().broke.unwrap();
    let said = "video abcdefghijk, ANDROID_VR 1.65.10, itag 140: HTTP 403 at 1024 KB of 3368 KB (30%), 62s after";
    assert!(line.starts_with(said), "{line}");
    assert!(
        line.ends_with("address asked again: yes") && !line.contains("googlevideo"),
        "{line}"
    );
    assert_eq!(s.known(VID), None, "forgotten: the reopen asks again");
    assert_eq!(s.resolve(VID, false, 0).unwrap().client, CLIENTS[1].label());
    // (a network that went away says nothing about the client)
    let b = s.resolve(OTHER, false, 0).unwrap();
    s.note_break(&b, 0, &Fault::TimedOut, false);
    assert!(s.last().broke.unwrap().contains("timed out at 0 KB"));
}

#[test]
fn only_youtube_media_hosts_over_https_and_never_with_a_cookie() {
    assert!(is_media_url("https://rr3---sn-ab12.googlevideo.com/videoplayback?x=1"));
    for url in [
        "http://rr3---sn-ab12.googlevideo.com/videoplayback",
        "https://googlevideo.com.evil.example/videoplayback",
        "https://evil.example/?u=.googlevideo.com",
    ] {
        assert!(!is_media_url(url));
        let a = Audio {
            url: url.into(),
            ..Audio::default()
        };
        assert!(matches!(fetch(&siren_net::Net, &a, 0, 9), Err(Fault::Network(_))));
    }
    // (the signed-in player's address: its own headers go, a cookie or a sign-in never; the made-up web says so)
    let (f, _) = made(false, |_| ok(full()));
    let headers = ["Cookie", "authorization", "Origin", "User-Agent"].map(|k| (k.to_string(), "x".to_string()));
    let a = Audio {
        url: "https://r1.googlevideo.com/v?x".into(),
        ua: "UA".into(),
        headers: headers.into(),
        ..Audio::default()
    };
    assert_eq!(fetch(&Shared(f.clone()), &a, 0, 9).unwrap().len(), 10);
    assert_eq!(f.fetched(), [("UA".into(), 0, 9)]);
}

/// An address made for [ip], as YouTube writes it.
fn from_ip(ip: &str) -> Vec<Value> {
    let url = format!("https://rr1---sn-test.googlevideo.com/videoplayback?expire=1&ip={ip}&id=x&itag=140");
    vec![aac(140, 130, Object::new().put("url", url))]
}

/// 12-23: YouTube refuses the bytes to another internet address than the one that asked for the song, and on a network with
/// both kinds each new connection took whichever answered first.
#[test]
fn the_bytes_are_asked_for_over_the_kind_of_address_that_asked_for_the_song() {
    let of = |ip: &str| made_for(&format!("https://r1.googlevideo.com/videoplayback?a=1&ip={ip}&c=2"));
    assert_eq!(of("203.0.113.7"), Some(Family::V4));
    assert_eq!(of("2001%3Adb8%3A%3A7"), Some(Family::V6));
    assert_eq!(of("2001:db8::7"), Some(Family::V6));
    for none in ["0.0.0.0", "%3A%3A", "", "x"] {
        assert_eq!(of(none), None, "{none}");
    }
    assert_eq!(
        made_for("https://r1.googlevideo.com/videoplayback?zip=203.0.113.7"),
        None
    );
    assert_eq!(made_for("https://r1.googlevideo.com/videoplayback"), None);
    for (ip, kind) in [
        ("203.0.113.7", Some(Family::V4)),
        ("2001%3Adb8%3A%3A7", Some(Family::V6)),
        ("0.0.0.0", None),
    ] {
        let (f, s) = made(true, move |_| ok(from_ip(ip)));
        let r = s.open(VID, at_once()).unwrap();
        r.read(2 * CHUNK, 10).unwrap();
        let over = f.over.lock().unwrap().clone();
        assert!(over.len() > 3, "the check, the start and the song's own");
        assert!(over.iter().all(|o| *o == kind), "{ip}: {over:?}");
    }
}

/// 12-23: why a client or a range was refused is told with a song's start even when another client then played it, and why a
/// playing song's address was asked for again; never the address, nor whose.
#[test]
fn a_songs_steps_say_why_it_was_refused() {
    let (f, s) = made(false, |c| match &*c.version() {
        "1.65.10" => says("UNPLAYABLE"),
        _ => ok(from_ip("2001%3Adb8%3A%3A7")),
    });
    *f.premium.lock().unwrap() = Some(format!("video {VID}: none (NO_PLAYABLE_STREAM), signed in"));
    f.refuse(|ua, from| (ua == CLIENTS[1].ua && from >= AUTH_BOUNDARY).then_some(Fault::Refused(403)));
    let r = s.open(VID, at_once()).unwrap();
    let line = f.line();
    for said in [
        "from IOS 20.10.4 (itag 140)",
        "InnerTubeX nothing (none (NO_PLAYABLE_STREAM), signed in) ",
        "ANDROID_VR 1.65.10 UNPLAYABLE (Sign in) ",
        "ANDROID_VR 1.43.32 OK ",
        "range past 1 MB refused (HTTP 403 at 1024 KB, address for IPv6) ",
        "range past 1 MB came ",
    ] {
        assert!(line.contains(said), "{said}: {line}");
    }
    assert!(!line.contains("mid-song"), "{line}");
    // (the song is playing: its address is refused at 2 MB, the new one is not)
    let was = Mutex::new(true);
    f.refuse(move |_, from| {
        let first = from == 4 * CHUNK && std::mem::take(&mut *was.lock().unwrap());
        first.then_some(Fault::Refused(403))
    });
    f.later(120_000);
    r.read(4 * CHUNK, 10).unwrap();
    let again = f.line();
    assert!(
        again.ends_with(", mid-song (HTTP 403 at 2048 KB, address for IPv6)"),
        "{again}"
    );
    // (hours later, before it is refused)
    f.later(21_540_000);
    r.read(CHUNK, 10).unwrap();
    assert!(f.line().ends_with(", mid-song (about to expire)"), "{}", f.line());
    // (a network that went away is not a range that came)
    f.refuse(|_, _| Some(Fault::Network("network".into())));
    s.resolve(OTHER, false, 0);
    assert!(f.line().contains("range past 1 MB did not answer "), "{}", f.line());
    for line in f.started.lock().unwrap().iter() {
        assert!(!line.contains("googlevideo") && !line.contains("db8"), "{line}");
    }
}

const NO_TOKEN: &str = "WEB_REMIX__nopo";
const TOKEN: &str = "WEB_REMIX__po";

/// The signed-in player's audio by one of its profiles, which its User-Agent here is named after.
fn by(profile: &str, itag: i32) -> Audio {
    Audio {
        url: format!("https://rr1---sn-test.googlevideo.com/videoplayback?id=x&itag={itag}&by={profile}"),
        itag,
        mime: r#"audio/webm; codecs="opus""#.into(),
        kbps: if itag == 774 { 256 } else { 130 },
        bytes: 3_449_447,
        client: format!("InnerTubeX {profile} (signed in)"),
        ua: profile.into(),
        expires_at_ms: 1_000_000 + 21_540_000,
        ..Audio::default()
    }
}

/// As InnerTubeX does: a profile without a token first, unless it was refused.
fn token_when_refused(refused: &[String], itag: i32) -> Option<Audio> {
    let without = !refused.iter().any(|p| p == NO_TOKEN);
    Some(by(if without { NO_TOKEN } else { TOKEN }, itag))
}

fn past_the_first_megabyte(profile: &'static str, fault: Fault) -> impl Fn(&str, i64) -> Option<Fault> + Send + Sync {
    move |ua, from| (ua == profile && from >= AUTH_BOUNDARY).then(|| fault.clone())
}

/// 3.15.0 (user 12-23 on an account without Premium): its song without a token is refused past the first megabyte, so the
/// player is asked once more, for one with a token, and the app is told what the account needs.
#[test]
fn a_song_refused_to_the_account_is_asked_for_once_more_with_a_token() {
    let (f, s) = made(false, |_| ok(full()));
    f.player(|refused| token_when_refused(refused, 251));
    f.refuse(past_the_first_megabyte(NO_TOKEN, Fault::Refused(403)));
    let a = s.resolve(VID, false, 0).unwrap();
    assert_eq!((&*a.client, a.itag), ("InnerTubeX WEB_REMIX__po (signed in)", 251));
    assert_eq!(f.account(), (vec![vec![], vec![NO_TOKEN.into()]], vec![true]));
    assert!(f.calls().is_empty(), "no signed-out client was needed");
    // (the self test tells the case, and not whose account it is)
    let line = f.line();
    for said in [
        "from InnerTubeX WEB_REMIX__po (signed in) (itag 251)",
        "InnerTubeX answered ",
        "range past 1 MB refused (HTTP 403 at 1024 KB) ",
        "InnerTubeX again for a token answered (WEB_REMIX__po) ",
        "range past 1 MB came ",
    ] {
        assert!(line.contains(said), "{said}: {line}");
    }
    // (the app asks with a token from the first now: nothing is refused, and nothing asked twice)
    f.player(|_| Some(by(TOKEN, 251)));
    assert_eq!(s.resolve(OTHER, false, 0).unwrap().itag, 251);
    assert_eq!(f.account(), (vec![vec![]], vec![]));
}

/// A Premium account: its songs come at the first ask, one ask each, and nothing is noted. One that was refused all the same
/// is asked for with a token, and the account is still not taken for one that needs it; nor is one that has Premium by now.
#[test]
fn a_premium_account_is_asked_as_before() {
    let (f, s) = made(false, |_| ok(full()));
    f.player(|refused| token_when_refused(refused, 774));
    assert_eq!(s.resolve(VID, false, 0).unwrap().client, by(NO_TOKEN, 774).client);
    assert_eq!(f.account(), (vec![vec![]], vec![]));
    assert_eq!(f.fetched().len(), 1);
    f.refuse(past_the_first_megabyte(NO_TOKEN, Fault::Refused(403)));
    assert_eq!(s.resolve(OTHER, false, 0).unwrap().client, by(TOKEN, 774).client);
    assert_eq!(f.account(), (vec![vec![], vec![NO_TOKEN.into()]], vec![false]));
    f.player(|_| Some(by(TOKEN, 774)));
    s.resolve(THIRD, false, 0).unwrap();
    assert_eq!(f.account(), (vec![vec![]], vec![false]));
}

/// Never a third time, and only for what a token can help: refused with one too, or no token to be had, the signed-out
/// clients are asked as before; a range that came short or a network that failed asks nothing again.
#[test]
fn a_token_is_asked_for_once_and_only_after_a_refusal() {
    let (f, s) = made(false, |_| ok(full()));
    f.player(|refused| token_when_refused(refused, 251));
    f.refuse(|ua, from| (ua.starts_with("WEB_") && from >= AUTH_BOUNDARY).then_some(Fault::Refused(403)));
    assert_eq!(s.resolve(VID, false, 0).unwrap().client, CLIENTS[0].label());
    let (asked, told) = f.account();
    assert_eq!((asked.len(), told), (2, vec![]));
    // (no token could be made: the player gives nothing, or another client without one)
    f.player(|refused| refused.is_empty().then(|| by(NO_TOKEN, 251)));
    assert_eq!(s.resolve(OTHER, false, 0).unwrap().client, CLIENTS[0].label());
    assert_eq!(f.account().0.len(), 2);
    let said = "InnerTubeX again for a token nothing (none (timed out)) ";
    assert!(f.line().contains(said), "{}", f.line());
    f.player(|refused| {
        Some(by(
            if refused.is_empty() {
                NO_TOKEN
            } else {
                "WEB_CREATOR__nopo"
            },
            251,
        ))
    });
    assert_eq!(s.resolve(THIRD, false, 0).unwrap().client, CLIENTS[0].label());
    let (asked, told) = f.account();
    assert_eq!((asked.len(), told), (2, vec![]));
    // (gone, not forbidden: a token changes nothing)
    let (f, s) = made(false, |_| ok(full()));
    f.player(|refused| token_when_refused(refused, 251));
    f.refuse(past_the_first_megabyte(NO_TOKEN, Fault::Refused(404)));
    assert_eq!(s.resolve(VID, false, 0).unwrap().client, CLIENTS[0].label());
    assert_eq!(f.account().0.len(), 1);
    f.refuse(past_the_first_megabyte(NO_TOKEN, Fault::Network("network".into())));
    assert_eq!(s.resolve(OTHER, false, 0).unwrap().client, by(NO_TOKEN, 251).client);
    assert_eq!(f.account().0.len(), 1);
    // (a client that takes no token, as a signed-out one)
    f.refuse(past_the_first_megabyte(NO_TOKEN, Fault::Refused(403)));
    f.player(|_| {
        Some(Audio {
            client: "InnerTubeX VISIONOS_0_1__nopo (signed in)".into(),
            ..by(NO_TOKEN, 251)
        })
    });
    assert_eq!(s.resolve(THIRD, false, 0).unwrap().client, CLIENTS[0].label());
    assert_eq!(f.account().0.len(), 1);
}

// ---- a video's picture (docs/VIDEO_PLAN.md)

/// What ANDROID_VR 1.65.10 answered for an official music video (12-23, signed out), its addresses replaced.
const VIDEO: &str = include_str!("data/ytm-player-video.json");

/// That answer's pictures, with [more] formats beside.
fn video(more: Vec<Value>) -> Vec<Picture> {
    let kept = json::object(VIDEO).unwrap();
    let formats = kept.child("streamingData").unwrap().array("adaptiveFormats").unwrap();
    let all = answer("OK", [formats, &more].concat());
    pictures(&all.into(), VID, &CLIENTS[0], 1000)
}

fn picture(itag: i32, mime: &str, more: Object) -> Value {
    let more = Value::from(more);
    let size = [("width", 1920), ("height", 1080), ("fps", 24)];
    let own = size.into_iter().filter(|(k, _)| !more.has(k));
    let own = own.fold(Object::new(), |o, (k, v)| o.put(k, v));
    let all = more.entries().iter().fold(own, |o, (k, v)| o.put(k, v.clone()));
    format(itag, mime, 4000, all)
}

#[test]
fn a_videos_pictures_are_read_from_the_songs_own_answer() {
    let all = video(Vec::new());
    assert_eq!(all.len(), 22, "every size of the three codecs, and no sound");
    let p = all.iter().find(|p| p.at.itag == 136).unwrap();
    assert_eq!(
        p.describe(),
        "720p H.264 1280x720 24fps, 747kbps, 20 MB, ANDROID_VR 1.65.10"
    );
    assert_eq!((p.at.bytes, p.at.duration_ms, p.rate()), (21_065_325, 225_749, 93_313));
    assert_eq!(p.at.expires_at_ms, 1000 + 21_540_000);
    assert!(all.iter().all(|p| p.at.ua == CLIENTS[0].ua));
    // (854x480 and 426x240 are YouTube's 480p and 240p)
    let steps: Vec<i32> = all
        .iter()
        .filter(|p| p.codec == Codec::H264)
        .map(Picture::step)
        .collect();
    assert_eq!(steps, [1080, 720, 480, 360, 240, 144]);
}

#[test]
fn a_wide_an_upright_and_an_old_video_have_the_step_youtube_names() {
    let step = |w, h| {
        let size = Object::new().put("width", w).put("height", h);
        let f = picture(137, r#"video/mp4; codecs="avc1.640028""#, size);
        let all = answer("OK", vec![f]);
        pictures(&all.into(), VID, &CLIENTS[0], 0)[0].step()
    };
    assert_eq!(step(1920, 804), 1080);
    assert_eq!(step(1080, 1920), 1080);
    assert_eq!(step(1440, 1080), 1080);
    assert_eq!(step(640, 272), 360);
}

#[test]
fn a_picture_with_drm_without_an_address_or_in_hdr_is_passed_over() {
    let avc = r#"video/mp4; codecs="avc1.640028""#;
    let with = |k: &str, v: Value| Object::new().put(k, v);
    let families = Value::Array(vec!["WIDEVINE".into()]);
    let curve = Object::new().put("transferCharacteristics", "COLOR_TRANSFER_CHARACTERISTICS_SMPTEST2084");
    let more = vec![
        picture(900, avc, with("drmFamilies", families)),
        picture(901, avc, with("url", "".into())),
        picture(902, avc, with("url", "http://rr1---sn-test.googlevideo.com/x".into())),
        picture(903, avc, with("url", "https://example.com/videoplayback".into())),
        picture(904, r#"video/webm; codecs="vp09.02.51.10""#, Object::new()),
        picture(905, r#"video/webm; codecs="vp9""#, with("colorInfo", curve.into())),
        picture(906, avc, with("contentLength", "0".into())),
        picture(907, r#"video/3gpp; codecs="mp4v.20.3""#, Object::new()),
    ];
    assert_eq!(video(more), video(Vec::new()));
}

/// V0: what the phone is asked to measure, and that the report names neither the video nor an address.
#[test]
fn the_picture_probe_says_how_fast_each_client_gives_the_picture_past_the_first_megabyte() {
    let (f, s) = made(false, |_| (200, VIDEO.into()));
    let p = s.probe_picture(VID);
    assert_eq!(p.status, "PASS", "{}\n{}", p.summary, p.detail);
    assert!(
        p.summary
            .starts_with("720p H.264 1280x720 24fps, 747kbps, 20 MB, ANDROID_VR 1.65.10; past 1 MB: 524288 bytes in ")
    );
    let lines: Vec<&str> = p.detail.lines().collect();
    assert_eq!(
        lines[0],
        "ANDROID_VR 1.65.10: OK, H.264 144p-1080p, VP9 144p-2160p, AV1 144p-2160p"
    );
    let sizes: Vec<&str> = lines[3..].iter().map(|l| l.split(' ').next().unwrap()).collect();
    assert_eq!(sizes, ["720p", "480p", "1080p", "720p", "720p"]);
    assert!(
        lines[3].contains("; first range: 65536 bytes in ")
            && lines[3].contains("; 90 s in: 65536 bytes in ")
            && lines[3].contains("; three quarters in: 65536 bytes in ")
    );
    assert!(lines[5].starts_with("1080p VP9 1920x1080"), "{}", lines[5]);
    let asked = f.fetched();
    let ranges: Vec<(i64, i64)> = asked.iter().map(|(_, from, to)| (*from, *to)).collect();
    let far = 21_065_325 / 4 * 3;
    let later = 21_065_325 * 90_000 / 225_749 / CHUNK * CHUNK;
    let looked = [(0, 65_535), PAST, (later, later + 65_535), (far, far + 65_535)];
    assert_eq!(ranges[..4], looked);
    assert_eq!(ranges[4..6], [PAST, PAST]);
    assert_eq!(ranges.len(), 3 * 4 + 2, "the other sizes from the first client alone");
    for said in [&p.summary, &p.detail] {
        assert!(
            !said.contains("googlevideo") && !said.contains("http") && !said.contains(VID),
            "{said}"
        );
    }
}

/// Where the picture of the signed-in account ends, for the self test: with a token when it stops without one.
#[test]
fn the_probe_of_the_accounts_picture_says_how_far_it_comes() {
    let (f, s) = made(false, |_| film_answer());
    assert_eq!(s.probe_account_picture(VID, true).status, "SKIP");
    f.films(|refused| film_by(if refused.is_empty() { NO_TOKEN } else { TOKEN }));
    let p = s.probe_account_picture(VID, true);
    assert_eq!(p.status, "PASS", "{}", p.detail);
    assert_eq!(f.filmed(), [(720, true, vec![])]);
    f.refuse(|ua, from| (ua == NO_TOKEN && from > PAST.1).then_some(Fault::Refused(403)));
    let p = s.probe_account_picture(VID, true);
    assert_eq!((p.status, p.detail.lines().count()), ("PASS", 2), "{}", p.detail);
    let stopped = p.detail.lines().next().unwrap();
    assert!(stopped.contains("past 1 MB: 524288 bytes") && stopped.contains("; 90 s in: HTTP 403 after "));
    f.refuse(|_, from| (from > PAST.1).then_some(Fault::Refused(403)));
    f.filmed();
    let p = s.probe_account_picture(VID, true);
    assert_eq!((p.status, f.filmed().len()), ("WARN", 2));
    assert!(!p.detail.contains("http") && !p.detail.contains(VID), "{}", p.detail);
    assert!(f.calls().is_empty(), "no signed-out client");
}

#[test]
fn the_picture_probe_tells_a_picture_that_stops_from_one_refused() {
    let (f, s) = made(false, |_| (200, VIDEO.into()));
    f.refuse(|_, from| (from >= AUTH_BOUNDARY).then_some(Fault::Refused(403)));
    let p = s.probe_picture(VID);
    assert_eq!(p.status, "WARN");
    assert!(p.detail.contains("past 1 MB: HTTP 403 after "), "{}", p.detail);
    f.refuse(|_, _| Some(Fault::Refused(403)));
    assert_eq!(s.probe_picture(VID).status, "FAIL");
    f.play(|_| says("LOGIN_REQUIRED"));
    let p = s.probe_picture(VID);
    assert_eq!(p.status, "FAIL");
    assert!(
        p.detail.contains("LOGIN_REQUIRED (Sign in), no picture formats"),
        "{}",
        p.detail
    );
}

/// V0: whether an account's up-next pairs a song with its official video, and with which part of it: numbers only.
#[test]
fn an_up_next_answers_counterparts_are_counted() {
    let song: Value = Object::new()
        .put("playlistPanelVideoRenderer", Object::new().put("videoId", VID))
        .into();
    let part = |at: &str| {
        Object::new()
            .put("primaryVideoStartTimeMilliseconds", at)
            .put("counterpartVideoStartTimeMilliseconds", at)
            .put("durationMilliseconds", "1000")
    };
    let wrapped = |c: Object| {
        let w = Object::new()
            .put("primaryRenderer", song.clone())
            .put("counterpart", Value::Array(vec![c.into()]));
        Object::new().put("playlistPanelVideoWrapperRenderer", w)
    };
    let table = Object::new().put("segment", Value::Array(vec![part("0").into(), part("1000").into()]));
    let rows = vec![
        wrapped(Object::new().put("segmentMap", table)).into(),
        song.clone(),
        wrapped(Object::new()).into(),
        Object::new().put("automixPreviewVideoRenderer", Object::new()).into(),
    ];
    let path = [
        "contents",
        "singleColumnMusicWatchNextResultsRenderer",
        "tabbedRenderer",
        "watchNextTabbedResultsRenderer",
        "tabs",
        "tabRenderer",
        "content",
        "musicQueueRenderer",
        "content",
        "playlistPanelRenderer",
    ];
    let panel = Value::from(Object::new().put("contents", Value::Array(rows)));
    let next = path.iter().rev().fold(panel, |v, name| {
        let v = if *name == "tabs" { Value::Array(vec![v]) } else { v };
        Object::new().put(name, v).into()
    });
    let said = Pairs {
        rows: 3,
        counterparts: 2,
        tables: 1,
        parts: 2,
    };
    assert_eq!(pairs(&next), said);
    assert_eq!(pairs(&Object::new().into()), Pairs::default());
}

fn want(width: i32, height: i32) -> FilmWant {
    FilmWant {
        width,
        height,
        most: 1080,
        vp9: true,
        h264: 720,
        at_ms: 0,
    }
}

/// docs/VIDEO_PLAN.md 5: the smallest picture that is not drawn larger than it is.
#[test]
fn the_picture_chosen_is_the_smallest_that_fills_its_place() {
    let all = video(Vec::new());
    let said = |w: FilmWant| choose(&all, &w).map(|p| (p.codec, p.step()));
    // (폴드 울트라: the cover screen's column, the split pane, the inner screen's whole width; a small box)
    assert_eq!(said(want(1080, 607)), Some((Codec::H264, 720)));
    assert_eq!(said(want(980, 551)), Some((Codec::H264, 720)));
    assert_eq!(said(want(1968, 1107)), Some((Codec::Vp9, 1080)));
    assert_eq!(said(want(640, 360)), Some((Codec::H264, 360)));
    // (no VP9 decoder; mobile data; one step lower after falling behind)
    let plain = FilmWant {
        vp9: false,
        ..want(1968, 1107)
    };
    assert_eq!(said(plain), Some((Codec::H264, 720)));
    // (a PC: H.264 alone, and as fine as it is shown)
    let pc = |width, height| FilmWant {
        vp9: false,
        h264: 1080,
        ..want(width, height)
    };
    assert_eq!(said(pc(1968, 1107)), Some((Codec::H264, 1080)));
    assert_eq!(said(pc(564, 317)), Some((Codec::H264, 360)));
    assert_eq!(said(pc(1000, 563)), Some((Codec::H264, 720)));
    let mobile = FilmWant {
        most: 480,
        ..want(1968, 1107)
    };
    assert_eq!(said(mobile), Some((Codec::H264, 480)));
    assert_eq!(
        said(FilmWant {
            most: 479,
            ..want(1080, 607)
        }),
        Some((Codec::H264, 360))
    );
    assert_eq!(said(FilmWant { most: 0, ..mobile }), None);
}

#[test]
fn av1_is_never_chosen_and_vp9_only_where_there_is_no_h264() {
    let small = |itag, mime: &str| picture(itag, mime, Object::new().put("width", 640).put("height", 360));
    let av1 = small(396, r#"video/mp4; codecs="av01.0.01M.08""#);
    let vp9 = small(243, r#"video/webm; codecs="vp9""#);
    let pick = |formats, w| {
        let all = pictures(&answer("OK", formats).into(), VID, &CLIENTS[0], 0);
        choose(&all, &w).map(|p| p.at.itag)
    };
    assert_eq!(pick(vec![av1.clone(), vp9.clone()], want(600, 338)), Some(243));
    let plain = FilmWant {
        vp9: false,
        ..want(600, 338)
    };
    assert_eq!(pick(vec![av1, vp9], plain), None);
}

/// [VIDEO]'s formats, as an answer.
fn film_answer() -> (u16, String) {
    let kept = json::object(VIDEO).unwrap();
    ok(kept
        .child("streamingData")
        .unwrap()
        .array("adaptiveFormats")
        .unwrap()
        .to_vec())
}

fn film(s: &Arc<Streams>, w: FilmWant) -> Result<(Picture, Range), String> {
    s.film(VID, &w, &at_once(), &Arc::default())
}

/// 720p of [VIDEO] at 60 s: its bytes before the range the song is at; and at 75 s, where it is looked at.
const AT_MINUTE: i64 = 21_065_325 * 60_000 / 225_749 / CHUNK * CHUNK;
const LOOKED_AT: i64 = 21_065_325 * 75_000 / 225_749 / CHUNK * CHUNK;

/// The first range, the one the song is at and the one past the first minute come with the address, and reading them
/// fetches none again.
#[test]
fn a_picture_opens_where_the_song_is() {
    let (f, s) = made(false, |_| film_answer());
    let w = FilmWant {
        at_ms: 60_000,
        ..want(1080, 607)
    };
    let (p, range) = film(&s, w).unwrap();
    assert_eq!((p.step(), p.at.itag, range.size()), (720, 136, 21_065_325));
    let asked: Vec<i64> = f.fetched().iter().map(|a| a.1).collect();
    assert_eq!(asked, [0, AT_MINUTE, LOOKED_AT]);
    range.read(0, 100).unwrap();
    assert_eq!(f.fetched(), []);
    range.read(AT_MINUTE + 10, 100).unwrap();
    let ahead: Vec<i64> = f.fetched().iter().map(|a| (a.1 - AT_MINUTE) / CHUNK).collect();
    assert_eq!(ahead, [1, 2], "ten seconds, and no fewer than two ranges");
    assert_eq!(f.calls().len(), 1);
}

/// The sound's own signed-out answer brought the picture: YouTube is not asked again.
#[test]
fn a_picture_of_the_sounds_own_answer_is_not_asked_for() {
    let (f, s) = made(false, |_| film_answer());
    s.resolve(VID, false, 0).unwrap();
    assert_eq!(f.calls().len(), 1);
    film(&s, want(1080, 607)).unwrap();
    assert_eq!(f.calls().len(), 1);
    // (its address about to end: asked again)
    f.later(6 * 3_600_000);
    film(&s, want(1080, 607)).unwrap();
    assert_eq!(f.calls().len(), 2);
}

/// A picture refused past the first megabyte: the next client's; and the song's sound is asked for as if nothing was.
#[test]
fn a_picture_refused_leaves_the_sound_alone() {
    let (f, s) = made(false, |_| film_answer());
    f.refuse(|agent, from| (agent.contains("1.65.10") && from >= AUTH_BOUNDARY).then_some(Fault::Refused(403)));
    let (p, _) = film(&s, want(1080, 607)).unwrap();
    assert_eq!(p.at.client, "ANDROID_VR 1.43.32");
    f.refuse(|_, _| None);
    assert_eq!(s.resolve(VID, false, 0).unwrap().client, "ANDROID_VR 1.65.10");
    // (and the client refused is not asked for this picture again)
    f.fetched();
    let (p, _) = film(&s, want(1080, 607)).unwrap();
    assert_eq!(p.at.client, "ANDROID_VR 1.43.32");
}

/// 2027-01-02 17:45 KST "있음-1분만 됨": a client whose picture stops after its first minute is passed over before anything
/// shows, though its bytes past the first megabyte come.
#[test]
fn a_picture_that_ends_after_a_minute_is_not_begun() {
    let (f, s) = made(false, |_| film_answer());
    f.refuse(|agent, from| (agent.contains("1.65.10") && from >= LOOKED_AT).then_some(Fault::Refused(403)));
    let (p, range) = film(&s, want(1080, 607)).unwrap();
    assert_eq!(p.at.client, "ANDROID_VR 1.43.32");
    range.read(LOOKED_AT + 2 * CHUNK, 100).unwrap();
    // (every one of them: no picture, and why)
    f.refuse(|_, from| (from >= LOOKED_AT).then_some(Fault::Refused(403)));
    let Err(why) = s.film(OTHER, &want(1080, 607), &at_once(), &Arc::default()) else {
        panic!()
    };
    let kb = LOOKED_AT / 1024;
    assert!(
        why.contains(&format!("ANDROID_VR 1.65.10: HTTP 403 at {kb} KB")),
        "{why}"
    );
    assert!(why.contains(&format!("IOS 20.10.4: HTTP 403 at {kb} KB")), "{why}");
    // (the song is further on: there)
    f.refuse(|_, _| None);
    f.fetched();
    let late = FilmWant {
        at_ms: 120_000,
        ..want(1080, 607)
    };
    s.film(THIRD, &late, &at_once(), &Arc::default()).unwrap();
    let asked: Vec<i64> = f.fetched().iter().map(|a| a.1).collect();
    assert_eq!(asked, [0, 21_065_325 * 120_000 / 225_749 / CHUNK * CHUNK]);
}

/// The account's picture by one of the player's profiles: 720p in VP9, 226 s long.
fn film_by(profile: &str) -> AccountFilm {
    let at = Audio {
        mime: r#"video/webm; codecs="vp9""#.into(),
        kbps: 700,
        bytes: 19_800_000,
        duration_ms: 226_000,
        ..by(profile, 247)
    };
    AccountFilm {
        film: Some((at, 1280, 720)),
        line: None,
        tokenless: profile == NO_TOKEN,
    }
}

fn ends_after_a_minute(ua: &str, from: i64) -> Option<Fault> {
    (!ua.starts_with("WEB_") && from >= 19_800_000 / 226 * 75 / CHUNK * CHUNK).then_some(Fault::Refused(403))
}

/// 2027-01-02 17:45 KST "있음-1분만 됨": the account's own picture is the first asked for, and it goes on to its end where
/// every signed-out client would be refused after a minute.
#[test]
fn the_accounts_own_picture_is_taken_first_and_goes_on() {
    let (f, s) = made(false, |_| film_answer());
    f.films(|_| film_by(TOKEN));
    f.refuse(ends_after_a_minute);
    let (p, range) = film(&s, want(1080, 607)).unwrap();
    assert_eq!(
        p.describe(),
        "720p VP9 1280x720, 700kbps, 18 MB, InnerTubeX WEB_REMIX__po (signed in)"
    );
    let mut at = 0;
    while at < range.size() {
        at += range.read(at, CHUNK as usize).unwrap().len() as i64;
    }
    assert_eq!(at, 19_800_000);
    assert!(f.calls().is_empty(), "no signed-out client was needed");
    assert_eq!(f.filmed(), [(720, true, vec![])]);
    // (opened again: one ask a video; another size: asked for)
    film(&s, want(1080, 607)).unwrap();
    assert_eq!(f.filmed(), []);
    let _ = film(&s, want(640, 360));
    assert_eq!(f.filmed()[0], (360, true, vec![]));
    // (nothing of it is told of the account or asked about its sound)
    assert_eq!(f.account(), (vec![], vec![]));
}

/// Without a token YouTube may refuse it: asked for once more with one, as the sound is, and never a third time.
#[test]
fn an_accounts_picture_refused_without_a_token_is_asked_for_with_one() {
    let (f, s) = made(false, |_| film_answer());
    f.films(|refused| film_by(if refused.is_empty() { NO_TOKEN } else { TOKEN }));
    f.refuse(|ua, _| (ua == NO_TOKEN).then_some(Fault::Refused(403)));
    let (p, _) = film(&s, want(1080, 607)).unwrap();
    assert_eq!(p.at.client, "InnerTubeX WEB_REMIX__po (signed in)");
    assert_eq!(f.filmed(), [(720, true, vec![]), (720, true, vec![NO_TOKEN.into()])]);
    f.refuse(|ua, _| ua.starts_with("WEB_").then_some(Fault::Refused(403)));
    let (p, _) = s.film(OTHER, &want(1080, 607), &at_once(), &Arc::default()).unwrap();
    assert_eq!(p.at.client, "ANDROID_VR 1.65.10");
    assert_eq!(f.filmed().len(), 2);
    // (the sound and what is kept of the account know nothing of it)
    assert_eq!(f.account(), (vec![], vec![]));
    f.refuse(|_, _| None);
    f.player(|refused| token_when_refused(refused, 251));
    assert_eq!(s.resolve(OTHER, false, 0).unwrap().client, by(NO_TOKEN, 251).client);
    assert_eq!(
        f.account(),
        (vec![vec![]], vec![]),
        "no profile is refused for the sound"
    );
}

/// Nobody signed in, or nothing that can be shown: the clients in the order they always had.
#[test]
fn without_an_accounts_picture_the_signed_out_clients_are_asked_as_before() {
    let (f, s) = made(false, |_| film_answer());
    assert_eq!(film(&s, want(1080, 607)).unwrap().0.at.client, "ANDROID_VR 1.65.10");
    assert_eq!(f.calls().len(), 1);
    f.films(|_| AccountFilm {
        film: None,
        line: Some("none (NO_PLAYABLE_STREAM)".into()),
        tokenless: false,
    });
    f.play(|_| says("LOGIN_REQUIRED"));
    let Err(why) = s.film(OTHER, &want(1080, 607), &at_once(), &Arc::default()) else {
        panic!()
    };
    assert!(
        why.starts_with("InnerTubeX: none (NO_PLAYABLE_STREAM); ANDROID_VR 1.65.10: LOGIN_REQUIRED"),
        "{why}"
    );
    f.play(|_| film_answer());
    f.films(|_| {
        let mut f = film_by(TOKEN);
        f.film.as_mut().unwrap().0.mime = r#"video/mp4; codecs="av01.0.05M.08""#.into();
        f
    });
    let (p, _) = s.film(THIRD, &want(1080, 607), &at_once(), &Arc::default()).unwrap();
    assert_eq!(p.at.client, "ANDROID_VR 1.65.10");
}

/// An address of the account's that ends in the middle is asked for again from the same player.
#[test]
fn an_accounts_picture_gets_its_new_address_from_the_account() {
    let (f, s) = made(false, |_| film_answer());
    f.films(|_| film_by(TOKEN));
    let (_, range) = film(&s, want(1080, 607)).unwrap();
    let was = Mutex::new(true);
    f.refuse(move |_, from| {
        let first = from == 30 * CHUNK && std::mem::take(&mut *was.lock().unwrap());
        first.then_some(Fault::Refused(403))
    });
    f.later(120_000);
    f.filmed();
    assert_eq!(range.read(30 * CHUNK, 100).unwrap().len(), 100);
    assert_eq!(f.filmed(), [(720, true, vec![])]);
    assert!(f.calls().is_empty());
}

/// Refused in the middle, its new address too: the reading ends and says who, what, where and how much had come; the next
/// one is another's. The song's sound knows nothing of it.
#[test]
fn a_picture_that_ends_in_the_middle_says_why_and_leaves_the_sound_alone() {
    let (f, s) = made(false, |_| film_answer());
    f.player(|_| Some(by(TOKEN, 251)));
    let sound = s.resolve(VID, false, 0).unwrap();
    f.account();
    f.films(|_| film_by(TOKEN));
    let (_, range) = film(&s, want(1080, 607)).unwrap();
    assert_eq!(range.passed(), "");
    f.refuse(|ua, from| (ua == TOKEN && from >= 20 * CHUNK).then_some(Fault::Refused(403)));
    f.later(120_000);
    let e = range.read(20 * CHUNK + 5, 100).unwrap_err();
    assert_eq!(
        range.told(20 * CHUNK + 5, &e),
        "InnerTubeX WEB_REMIX__po (signed in): HTTP 403 at 10240 KB, 1024 of 19335 KB came"
    );
    // (the account's player gives it still, and it is refused there)
    f.refuse(|ua, _| (ua == TOKEN).then_some(Fault::Refused(403)));
    let (p, range) = film(&s, want(1080, 607)).unwrap();
    assert_eq!(p.at.client, "ANDROID_VR 1.65.10");
    assert!(
        range
            .passed()
            .starts_with("InnerTubeX WEB_REMIX__po (signed in): HTTP 403 at "),
        "{}",
        range.passed()
    );
    f.refuse(|_, _| None);
    assert_eq!(s.known(VID), Some(sound.clone()));
    assert_eq!(s.resolve(VID, true, 0).unwrap().client, sound.client);
    assert_eq!(
        f.account(),
        (vec![vec![]], vec![]),
        "no profile is refused for the sound"
    );
}

#[test]
fn the_height_asked_for_is_the_step_that_would_be_chosen() {
    let all = video(Vec::new());
    for (width, height) in [
        (1080, 607),
        (1968, 1107),
        (640, 360),
        (564, 317),
        (200, 112),
        (3000, 1700),
    ] {
        for most in [1080, 480, 479] {
            for vp9 in [true, false] {
                let w = FilmWant {
                    most,
                    vp9,
                    ..want(width, height)
                };
                assert_eq!(tallest(&w), choose(&all, &w).map(Picture::step), "{w:?}");
            }
        }
    }
    assert_eq!(
        tallest(&FilmWant {
            most: 0,
            ..want(640, 360)
        }),
        None
    );
}

#[test]
fn why_no_picture_came_names_no_address() {
    let (_, s) = made(false, |c| match &*c.client().text("clientName") {
        "ANDROID_VR" => says("UNPLAYABLE"),
        _ => ok(vec![aac(140, 130, Object::new())]),
    });
    let Err(why) = film(&s, want(1080, 607)) else { panic!() };
    assert_eq!(
        why,
        "ANDROID_VR 1.65.10: UNPLAYABLE (Sign in), no picture to show; ANDROID_VR 1.43.32: UNPLAYABLE (Sign in), no picture to show; \
         IOS 20.10.4: OK, no picture to show"
    );
    let stop = Arc::new(AtomicBool::new(true));
    let stopped = s.film(VID, &want(1080, 607), &at_once(), &stop);
    assert_eq!(stopped.err().as_deref(), Some("stopped"));
}

/// PC 0.8.1 (user 12-24 "유튜브 걍 안틀어짐"): the player and the quality line ask at once; when nobody gave the song, the one
/// that waited asked for it all over again, and the song took twice as long to be given up.
#[test]
fn a_song_nobody_gives_is_given_up_once_for_all_that_wait_for_it() {
    let (f, s) = made(false, |_| {
        std::thread::sleep(Duration::from_millis(60));
        says("UNPLAYABLE")
    });
    let one = |s: &Arc<Streams>| {
        let s = s.clone();
        std::thread::spawn(move || s.resolve(VID, false, 0).is_none())
    };
    let (a, b) = (one(&s), one(&s));
    assert!(a.join().unwrap() && b.join().unwrap());
    assert_eq!(f.calls.lock().unwrap().len(), CLIENTS.len());
    // (asked for later, it is looked for again)
    assert!(s.resolve(VID, false, 0).is_none());
    assert_eq!(f.calls.lock().unwrap().len(), 2 * CLIENTS.len());
}

// ---- ordinary YouTube (docs/YT_PLAIN_PLAN.md)

fn kept(name: &str) -> String {
    let file = format!("{}/tests/data/{name}.json", env!("CARGO_MANIFEST_DIR"));
    std::fs::read_to_string(file).unwrap()
}

/// YouTube's answers of 12-27 to "唱 Ado", for official recordings alone, and to "BLOODY STREAM Coda", shortened.
#[test]
fn ordinary_youtubes_search_answers_videos_and_says_which_are_official() {
    let read = |name| videos(&json::object(&kept(name)).unwrap());
    let found = read("ytm-plain-official");
    assert_eq!(found.len(), 6, "the rows that are no videos are passed over");
    let show = &found[0];
    assert_eq!((&*show.id, &*show.title, &*show.owner), ("VJDbgtc692k", "Show", "Ado"));
    assert_eq!((&*show.owner_id, show.seconds), ("UCln9P4Qm3-EAY4aiEPmRwEA", 193));
    assert!(show.artist_badge && show.official());
    let found = read("ytm-plain-videos");
    let said: Vec<_> = found
        .iter()
        .take(3)
        .map(|v| (&*v.id, v.official(), v.seconds))
        .collect();
    assert_eq!(
        said,
        [
            ("hmpJqJLsR48", true, 262),
            ("pcLHrysWTWI", false, 262),
            ("e0yrZXSXTSg", false, 92)
        ]
    );
    assert!(found.iter().all(|v| !v.artist_badge));
}

fn show(seconds: i64) -> Want {
    Want {
        title: "唱".into(),
        artist: "Ado".into(),
        album: String::new(),
        duration_ms: seconds * 1000,
    }
}

/// The search carries the words and nothing of an account (the fake web refuses a cookie or a sign-in); the self test then
/// says who gives the sound past the first megabyte, and no address.
#[test]
fn the_look_at_ordinary_youtube_says_who_gives_the_sound_past_the_first_megabyte() {
    let (f, s) = made(false, |c: &Call| match c.body.text("query") {
        q if q.is_empty() => ok(full()),
        _ => (200, kept("ytm-plain-official")),
    });
    f.refuse(past_the_first_megabyte(NO_TOKEN, Fault::Refused(403)));
    f.player(|refused| token_when_refused(refused, 140));
    let p = s.probe_plain(&show(193));
    assert_eq!(p.status, "PASS", "{}\n{}", p.summary, p.detail);
    assert_eq!(f.calls()[0].body.text("query"), "唱 Ado \"Auto-generated by YouTube\"");
    assert_eq!(f.calls()[0].header("X-Goog-Visitor-Id"), None);
    assert_eq!(
        p.summary,
        "the sound goes on past 1 MB: InnerTubeX with a token, ANDROID_VR 1.65.10 signed out"
    );
    assert!(p.detail.contains("search: 6 rows, 6 official"), "{}", p.detail);
    assert!(
        p.detail
            .contains("title in another language: VJDbgtc692k 'Show' by 'Ado' 193s, official"),
        "{}",
        p.detail
    );
    assert!(p.detail.contains("past 1 MB: HTTP 403"), "{}", p.detail);
    assert!(
        !p.detail.contains("googlevideo") && !p.detail.contains("VD1"),
        "{}",
        p.detail
    );
    // (nothing learnt of the account or of the clients from it)
    assert_eq!(f.account().1, []);
    assert!(s.known("VJDbgtc692k").is_none());

    f.refuse(|_, from| (from >= AUTH_BOUNDARY).then_some(Fault::Refused(403)));
    let p = s.probe_past(VID);
    assert_eq!(
        (p.status, &*p.summary),
        ("FAIL", "only the first megabyte comes, whoever asks")
    );
    f.play(|_| says("LOGIN_REQUIRED"));
    f.player(|_| None);
    let p = s.probe_past(VID);
    assert_eq!(
        (p.status, &*p.summary),
        ("FAIL", "no sound came at all; asked to sign in 3 times")
    );
    // (no recording of that length: nothing is asked about a video)
    let before = f.calls().len();
    f.play(|_| (200, kept("ytm-plain-official")));
    assert_eq!(s.probe_plain(&show(60)).status, "WARN");
    f.play(|_| (429, String::new()));
    assert_eq!(s.probe_plain(&show(193)).summary, "search failed: HTTP 429");
    assert_eq!(f.calls().len(), before + 2);
}

#[test]
fn how_loud_the_song_is_comes_with_its_audio() {
    let number = |db: f64| siren_text::json::read(&db.to_string()).ok().unwrap();
    let said = |answer: Object| pick(&answer.into(), VID, &CLIENTS[0], 0)[0].loudness_db;
    let config = |db: f64| Object::new().put("audioConfig", Object::new().put("loudnessDb", number(db)));
    let formats = |db: f64| vec![aac(140, 130, Object::new().put("loudnessDb", number(db)))];
    assert_eq!(said(answer("OK", full())), None);
    assert_eq!(said(answer("OK", formats(-2.5))), Some(-2.5));
    // (the player goes by its own setting first)
    assert_eq!(
        said(answer("OK", formats(-2.5)).put("playerConfig", config(3.0))),
        Some(3.0)
    );
}
