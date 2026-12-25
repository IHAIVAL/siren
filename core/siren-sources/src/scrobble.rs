//! Scrobbling to Last.fm and ListenBrainz (old Scrobbler, F1 user 12-01).
//!
//! A song counts once it has played for half its length or 4 minutes (songs over 30 s only), the services' own rule; "now
//! playing" goes out when a song starts. The device's songs and YouTube Music's count once a service is connected; Spotify
//! songs only when the user includes them (Spotify can scrobble to Last.fm by itself, and both would count the song twice).
//!
//! The keys are the user's own and come with each call; the Last.fm password is used once to get a session key and is not
//! kept. Listens that could not be sent wait, at most [MOST_WAITING], and go with the next ones. Only the two services'
//! hosts are ever called.

use crate::md5::md5;
use siren_net::{Http, Request};
use siren_text::json::{self, Object, Value};
use siren_text::web;

pub const LASTFM_API: &str = "https://ws.audioscrobbler.com/2.0/";
pub const LB_API: &str = "https://api.listenbrainz.org/1/";
const HOSTS: &[&str] = &["ws.audioscrobbler.com", "api.listenbrainz.org"];
const MOST_WAITING: usize = 500;
/// The most a service takes at once.
const LASTFM_BATCH: usize = 50;
const LB_BATCH: usize = 100;

/// Whether a song [duration_ms] long, played for [played_ms], counts as a listen.
pub fn counts(duration_ms: i64, played_ms: i64) -> bool {
    duration_ms > 30_000 && (played_ms >= duration_ms / 2 || played_ms >= 240_000)
}

/// Songs that are scrobbled: every source's, Spotify's only when it is included.
pub fn eligible(id: &str, spotify: bool) -> bool {
    match id.split_once(':') {
        Some(("spotify", _)) => spotify,
        _ => matches!(id.split(':').next(), Some("spotify" | "ytm" | "local")),
    }
}

/// "A, B" → "A": the services want the main artist (Spotify joins them with ", ").
pub fn first_artist(s: &str) -> &str {
    match s.split_once(", ") {
        Some((first, _)) if !first.is_empty() => first,
        _ => s,
    }
}

/// Last.fm's request signature: every parameter but format sorted by name, names and values run together, the secret, MD5.
pub fn lastfm_sig(params: &[(String, String)], secret: &str) -> String {
    let mut p: Vec<_> = params
        .iter()
        .filter(|(k, _)| k != "format" && k != "callback")
        .collect();
    p.sort();
    let all: String = p.into_iter().flat_map(|(k, v)| [&**k, &**v]).collect();
    md5(&(all + secret))
}

// ---- following the player

#[derive(Clone, Debug, PartialEq)]
pub struct Song {
    pub id: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub duration_ms: i64,
}

impl Song {
    fn item(&self, at: i64) -> Object {
        Object::new()
            .put("artist", first_artist(&self.artist))
            .put("track", &*self.title)
            .put("album", &*self.album)
            .put("dur", self.duration_ms / 1000)
            .put("ts", at)
            .put("spotify", self.id.starts_with("spotify:"))
    }
}

/// What a playback state means for the services: a listen as JSON, to be told or to be queued.
#[derive(Clone, Debug, PartialEq)]
pub enum Step {
    NowPlaying(String),
    Listened(String),
}

/// How long the song has played.
#[derive(Default)]
pub struct Follow {
    song: Option<Song>,
    started_s: i64,
    played_ms: i64,
    /// When it went on (0: it stands).
    since: i64,
    /// Spotify songs were included when this song was last looked at.
    spotify: bool,
    sent: bool,
}

impl Follow {
    /// No service is connected.
    pub fn stop(&mut self) {
        self.song = None;
    }

    /// Every playback state of the player. [now]: a clock that only goes on; [wall]: the time of day; [spotify]: Spotify
    /// songs are included. A song that played on by itself has had no state since it began, so what it played is also
    /// looked at when the next one comes: its listen is then first in what is returned, before the new song.
    pub fn on_state(&mut self, song: Option<Song>, playing: bool, spotify: bool, now: i64, wall: i64) -> Vec<Step> {
        if song.as_ref().map(|s| &s.id) != self.song.as_ref().map(|s| &s.id) {
            // (included only since: what was heard before the switch was turned on stays untold)
            let both = spotify && self.spotify;
            let mut steps: Vec<Step> = self.listened(both, now).into_iter().collect();
            *self = Follow {
                song,
                started_s: wall / 1000,
                played_ms: 0,
                since: if playing { now } else { 0 },
                spotify,
                sent: false,
            };
            if let Some(s) = self.song.as_ref().filter(|s| playing && eligible(&s.id, spotify)) {
                steps.push(Step::NowPlaying(Value::from(s.item(0)).written()));
            }
            return steps;
        }
        // (a song may have begun without its length, which then comes with a later state)
        self.song = song;
        self.spotify = spotify;
        if playing && self.since == 0 {
            self.since = now;
        }
        if !playing && self.since > 0 {
            self.played_ms += now - self.since;
            self.since = 0;
        }
        self.listened(spotify, now).into_iter().collect()
    }

    /// The song's listen, once, when it has played for long enough by [now].
    fn listened(&mut self, spotify: bool, now: i64) -> Option<Step> {
        let total = self.played_ms + if self.since > 0 { now - self.since } else { 0 };
        let song = self.song.as_ref().filter(|_| !self.sent)?;
        if !eligible(&song.id, spotify) || !counts(song.duration_ms, total) {
            return None;
        }
        self.sent = true;
        Some(Step::Listened(Value::from(song.item(self.started_s)).written()))
    }
}

// ---- the listens that wait

fn waiting(text: Option<&str>) -> Vec<Value> {
    match text.map(json::read) {
        Some(Ok(Value::Array(a))) => a,
        _ => Vec::new(),
    }
}

pub fn count(waiting_text: Option<&str>) -> usize {
    waiting(waiting_text).len()
}

/// [listen] put after those that wait. [lastfm], [listenbrainz]: whether the service is connected (it is not told later of
/// what was heard before).
pub fn queued(waiting_text: Option<&str>, listen: &str, lastfm: bool, listenbrainz: bool) -> String {
    let mut all = waiting(waiting_text);
    if let Ok(mut listen) = json::object(listen) {
        set(&mut listen, "lf", !lastfm);
        set(&mut listen, "lb", !listenbrainz);
        all.push(listen);
    }
    all.drain(..all.len().saturating_sub(MOST_WAITING));
    Value::Array(all).written()
}

fn set(o: &mut Value, name: &str, on: bool) {
    let Value::Object(o) = o else { return };
    match o.iter_mut().find(|(k, _)| k == name) {
        Some((_, v)) => *v = on.into(),
        None => o.push((name.into(), on.into())),
    }
}

// ---- sending

/// Which services are connected, and the user's keys (None: it could not be read).
#[derive(Clone, Default)]
pub struct Services {
    pub lastfm: bool,
    pub key: Option<String>,
    pub secret: Option<String>,
    pub session: Option<String>,
    pub listenbrainz: bool,
    pub token: Option<String>,
}

/// Why a service did not take something. [signed_out]: Last.fm's session is gone.
#[derive(Debug, PartialEq)]
pub struct Refused {
    pub why: String,
    pub signed_out: bool,
}

impl From<&str> for Refused {
    fn from(why: &str) -> Refused {
        Refused {
            why: why.into(),
            signed_out: false,
        }
    }
}

type Told<T> = Result<T, Refused>;

/// The two services, asked by [net].
pub struct Send<'a> {
    pub net: &'a dyn Http,
    pub to: Services,
}

/// What came of [Send::waiting]: what waits still (None: nothing did).
pub struct Sent {
    pub left: Option<String>,
    pub signed_out: bool,
}

impl Send<'_> {
    /// Tells of the song that has just started. True: Last.fm's session is gone.
    pub fn now_playing(&self, listen: &str) -> bool {
        let Ok(o) = json::object(listen) else { return false };
        let lastfm = || {
            self.lastfm(vec![
                pair("method", "track.updateNowPlaying"),
                pair("artist", text(&o, "artist")?),
                pair("track", text(&o, "track")?),
                pair("album", text(&o, "album")?),
                pair("duration", o.long("dur", 0).to_string()),
            ])
        };
        let signed_out = self.to.lastfm && lastfm().is_err_and(|e| e.signed_out);
        if self.to.listenbrainz {
            self.listenbrainz("playing_now", &[&o]);
        }
        signed_out
    }

    /// Sends the listens that wait; what failed waits on.
    pub fn waiting(&self, text: Option<&str>) -> Sent {
        let mut all = waiting(text);
        let mut signed_out = false;
        if all.is_empty() || !all.iter().all(Value::is_object) {
            return Sent { left: None, signed_out };
        }
        self.each(&mut all, "lf", self.to.lastfm, LASTFM_BATCH, |l| {
            let told = self.scrobble(l);
            signed_out |= told.as_ref().is_err_and(|e| e.signed_out);
            told.is_ok()
        });
        self.each(&mut all, "lb", self.to.listenbrainz, LB_BATCH, |l| {
            self.listenbrainz(if l.len() == 1 { "single" } else { "import" }, l)
        });
        all.retain(|o| !(o.bool("lf", false) && o.bool("lb", false)));
        Sent {
            left: Some(Value::Array(all).written()),
            signed_out,
        }
    }

    /// Those not marked [done] are told, [most] at once, until some are not taken; all are marked when the service is not
    /// connected ([on]).
    fn each(&self, all: &mut [Value], done: &str, on: bool, most: usize, mut tell: impl FnMut(&[&Value]) -> bool) {
        let to_tell: Vec<usize> = (0..all.len()).filter(|i| !on || !all[*i].bool(done, false)).collect();
        for part in to_tell.chunks(most) {
            if on && !tell(&part.iter().map(|i| &all[*i]).collect::<Vec<_>>()) {
                return;
            }
            for i in part {
                set(&mut all[*i], done, true);
            }
        }
    }

    // ---- Last.fm

    fn scrobble(&self, listens: &[&Value]) -> Told<Value> {
        let mut p = vec![pair("method", "track.scrobble")];
        for (i, o) in listens.iter().enumerate() {
            p.push(pair(&format!("artist[{i}]"), text(o, "artist")?));
            p.push(pair(&format!("track[{i}]"), text(o, "track")?));
            p.push(pair(&format!("timestamp[{i}]"), long(o, "ts")?.to_string()));
            let (album, length) = (o.text("album"), o.long("dur", 0));
            if !album.is_empty() {
                p.push(pair(&format!("album[{i}]"), album));
            }
            if length > 0 {
                p.push(pair(&format!("duration[{i}]"), length.to_string()));
            }
        }
        self.lastfm(p)
    }

    fn lastfm(&self, p: Vec<(String, String)>) -> Told<Value> {
        let key = self.to.key.as_deref().ok_or("no key")?;
        let secret = self.to.secret.as_deref().ok_or("no secret")?;
        let session = self.to.session.as_deref().ok_or("no session")?;
        lastfm_call(self.net, p, key, secret, Some(session))
    }

    // ---- ListenBrainz

    fn listenbrainz(&self, kind: &str, listens: &[&Value]) -> bool {
        let tell = || {
            let token = self.to.token.as_deref().ok_or("no token")?;
            let body = Value::from(lb_payload(kind, listens)?).written();
            let url = format!("{LB_API}submit-listens");
            lb_call(self.net, "POST", &url, Some(body), token)
        };
        tell().is_ok_and(|o| o.text("status") == "ok")
    }
}

/// The session key Last.fm gives for the user's name and password (auth.getMobileSession), and the name it knows them by.
pub fn lastfm_session(net: &dyn Http, key: &str, secret: &str, user: &str, password: &str) -> Told<(String, String)> {
    let p = vec![
        pair("method", "auth.getMobileSession"),
        pair("username", user),
        pair("password", password),
    ];
    let o = lastfm_call(net, p, key, secret, None)?;
    let s = o
        .child("session")
        .filter(|s| !s.text("key").is_empty())
        .ok_or("no session")?;
    let name = Some(s.text("name")).filter(|n| !n.is_empty());
    Ok((s.text("key"), name.unwrap_or_else(|| user.into())))
}

/// The user's name for a ListenBrainz token, when it is good.
pub fn listenbrainz_user(net: &dyn Http, token: &str) -> Told<String> {
    let o = lb_call(net, "GET", &format!("{LB_API}validate-token"), None, token)?;
    if !o.bool("valid", false) {
        return Err((&*o.text_or("message", "invalid token")).into());
    }
    Ok(o.text("user_name"))
}

fn pair(k: &str, v: impl Into<String>) -> (String, String) {
    (k.into(), v.into())
}

/// A listen's text or number, which it must have.
fn text(o: &Value, name: &str) -> Told<String> {
    o.get(name).map(Value::as_text).ok_or_else(|| "broken listen".into())
}

fn long(o: &Value, name: &str) -> Told<i64> {
    o.get(name)
        .and_then(Value::as_long)
        .ok_or_else(|| "broken listen".into())
}

/// ListenBrainz's submission of [listens] as [kind].
pub fn lb_payload(kind: &str, listens: &[&Value]) -> Told<Object> {
    let mut all = Vec::new();
    for o in listens {
        let (album, length) = (o.text("album"), o.long("dur", 0));
        let info = Object::new()
            .put("media_player", "Siren")
            .put("submission_client", "Siren")
            .put_if(length > 0, "duration_ms", length.wrapping_mul(1000))
            .put_if(o.bool("spotify", false), "music_service", "spotify.com");
        let meta = Object::new()
            .put("artist_name", text(o, "artist")?)
            .put("track_name", text(o, "track")?)
            .put("additional_info", info)
            .put_if(!album.is_empty(), "release_name", album.clone());
        let listen = Object::new().put("track_metadata", meta);
        all.push(Value::from(if kind == "playing_now" {
            listen
        } else {
            listen.put("listened_at", long(o, "ts")?)
        }));
    }
    Ok(Object::new().put("listen_type", kind).put("payload", Value::Array(all)))
}

/// One signed POST and its JSON answer.
fn lastfm_call(
    net: &dyn Http,
    mut p: Vec<(String, String)>,
    key: &str,
    secret: &str,
    session: Option<&str>,
) -> Told<Value> {
    p.push(pair("api_key", key));
    if let Some(s) = session {
        p.push(pair("sk", s));
    }
    p.push(pair("api_sig", lastfm_sig(&p, secret)));
    p.push(pair("format", "json"));
    let form: Vec<String> = p
        .iter()
        .map(|(k, v)| format!("{}={}", web::encode(k), web::encode(v)))
        .collect();
    let kind = "application/x-www-form-urlencoded; charset=utf-8";
    let (_, o) = request(net, "POST", LASTFM_API, Some((kind, form.join("&"))), None)?;
    if o.has("error") {
        let n = o.int("error", 0);
        return Err(Refused {
            why: format!("Last.fm {n} {}", o.text("message")),
            signed_out: n == 9,
        });
    }
    Ok(o)
}

fn lb_call(net: &dyn Http, method: &str, url: &str, body: Option<String>, token: &str) -> Told<Value> {
    let body = body.map(|b| ("application/json; charset=utf-8", b));
    let (good, o) = request(net, method, url, body, Some(&format!("Token {token}")))?;
    if good { Ok(o) } else { Err((&*o.text("error")).into()) }
}

/// The JSON of an answer ({} when it is none), and whether its status is a good one; else it says its "error".
fn request(
    net: &dyn Http,
    method: &str,
    url: &str,
    body: Option<(&str, String)>,
    auth: Option<&str>,
) -> Told<(bool, Value)> {
    let mut r = Request::api(method, url).only(HOSTS).header("User-Agent", "Siren");
    if let Some(a) = auth {
        r = r.header("Authorization", a);
    }
    if let Some((kind, b)) = body {
        r = r.header("Content-Type", kind);
        r.body = Some(b.into_bytes());
    }
    let a = net.send(&r).map_err(|e| Refused::from(&*e.to_string()))?;
    let o = json::object(&a.text()).unwrap_or(Value::Object(Vec::new()));
    let good = (200..300).contains(&a.code);
    if good || o.has("error") {
        return Ok((good, o));
    }
    let Value::Object(mut names) = o else { unreachable!() };
    names.retain(|(k, _)| k != "message");
    names.push(("error".into(), i64::from(a.code).into()));
    names.push(("message".into(), format!("HTTP {}", a.code).into()));
    Ok((good, Value::Object(names)))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_listen_rule_and_which_songs_count() {
        assert!(!counts(30_000, 30_000));
        assert!(counts(200_000, 100_000) && !counts(200_000, 99_999));
        assert!(counts(900_000, 240_000), "four minutes of a long song");
        assert!(eligible("local:content://x", false) && eligible("ytm:1", false));
        // (an Apple Music song kept from before its playback was removed, 12-12: no source, not sent)
        assert!(!eligible("apple:1", false));
        assert!(!eligible("spotify:abc", false) && eligible("spotify:abc", true));
        assert_eq!(first_artist("IVE, aespa"), "IVE");
    }

    /// What was told while the songs of `states` (song, plays, second) came one after the other.
    fn told(states: &[(Option<&str>, bool, i64)], spotify: bool) -> Vec<String> {
        let mut f = Follow::default();
        let mut out = Vec::new();
        for &(id, playing, s) in states {
            let song = id.map(|id| Song {
                id: id.into(),
                title: id.into(),
                artist: String::new(),
                album: String::new(),
                duration_ms: 200_000,
            });
            for step in f.on_state(song, playing, spotify, 1000 * (s + 1), 1000 * s) {
                let (what, text) = match step {
                    Step::NowPlaying(t) => ("plays", t),
                    Step::Listened(t) => ("heard", t),
                };
                let o = json::read(&text).expect("JSON");
                out.push(format!("{what} {} {}", o.text("track"), o.long("ts", -1)));
            }
        }
        out
    }

    #[test]
    fn a_song_heard_through_counts_when_the_next_one_comes() {
        // (nothing changes while a song plays on: the next state is the next song's)
        let through = [
            (Some("local:a"), true, 0),
            (Some("ytm:b"), true, 200),
            (Some("ytm:b"), false, 400),
        ];
        assert_eq!(
            told(&through, false),
            ["plays local:a 0", "heard local:a 0", "plays ytm:b 0", "heard ytm:b 200"]
        );
        // the player lets go of its last song without a pause
        assert_eq!(
            told(&[(Some("ytm:a"), true, 0), (None, false, 150)], false),
            ["plays ytm:a 0", "heard ytm:a 0"]
        );
        // once, also when a state after the half told of it already
        let once = [
            (Some("local:a"), true, 0),
            (Some("local:a"), true, 120),
            (Some("local:b"), true, 200),
        ];
        assert_eq!(
            told(&once, false),
            ["plays local:a 0", "heard local:a 0", "plays local:b 0"]
        );
    }

    #[test]
    fn a_length_that_comes_later_counts() {
        let song = |id: &str, duration_ms| {
            Some(Song {
                id: id.into(),
                title: id.into(),
                artist: String::new(),
                album: String::new(),
                duration_ms,
            })
        };
        let mut f = Follow::default();
        f.on_state(song("ytm:a", 0), true, false, 1000, 0);
        assert_eq!(f.on_state(song("ytm:a", 200_000), true, false, 2000, 1000), []);
        let next = f.on_state(song("ytm:b", 0), true, false, 200_000, 199_000);
        assert!(
            matches!(&next[..], [Step::Listened(a), Step::NowPlaying(b)] if a.contains("ytm:a") && b.contains("ytm:b")),
            "{next:?}"
        );
    }

    #[test]
    fn spotify_included_only_after_the_song_does_not_count_it() {
        let song = |id: &str| {
            Some(Song {
                id: id.into(),
                title: id.into(),
                artist: String::new(),
                album: String::new(),
                duration_ms: 200_000,
            })
        };
        let mut f = Follow::default();
        assert_eq!(f.on_state(song("spotify:a"), true, false, 1000, 0), []);
        let next = f.on_state(song("local:b"), true, true, 200_000, 199_000);
        assert!(matches!(&next[..], [Step::NowPlaying(_)]), "{next:?}");
    }

    #[test]
    fn what_was_not_heard_for_long_enough_does_not_count_when_the_next_one_comes() {
        assert_eq!(
            told(&[(Some("local:a"), true, 0), (Some("local:b"), false, 99)], false),
            ["plays local:a 0"]
        );
        // (a pause is not listening)
        let paused = [
            (Some("local:a"), true, 0),
            (Some("local:a"), false, 60),
            (Some("local:b"), false, 900),
        ];
        assert_eq!(told(&paused, false), ["plays local:a 0"]);
        // Spotify's only when they are included
        let spotify = [(Some("spotify:track:a"), true, 0), (Some("local:b"), false, 200)];
        assert_eq!(told(&spotify, false), [""; 0]);
        assert_eq!(
            told(&spotify, true),
            ["plays spotify:track:a 0", "heard spotify:track:a 0"]
        );
    }

    #[test]
    fn the_signature_is_sorted_names_values_and_secret() {
        let p = ["sk SK", "method track.scrobble", "api_key K", "format json"];
        let p: Vec<_> = p
            .iter()
            .map(|p| p.split_once(' ').unwrap())
            .map(|(k, v)| pair(k, v))
            .collect();
        assert_eq!(lastfm_sig(&p, "S"), md5("api_keyKmethodtrack.scrobbleskSKS"));
    }

    #[test]
    fn no_other_host_is_asked() {
        let host = |url| web::https_host(url).unwrap();
        assert_eq!([host(LASTFM_API), host(LB_API)], HOSTS);
        let r = Request::api("GET", "https://evil.example/2.0/").only(HOSTS);
        assert!(matches!(siren_net::send(&r), Err(siren_net::NetError::Refused(_))));
    }
}
