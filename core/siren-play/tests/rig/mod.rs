//! A made-up Spotify page, a made-up phone and the app's player between them, on a clock of their own. Used by the tests of
//! what the two players do to each other (outside.rs) and of repeat-one (repeat_one.rs).
#![allow(dead_code)] // each test file uses its own part of it

use siren_play::host::{Far, Host};
use siren_play::known::{Known, ListSong};
use siren_play::song::PhoneSong;
use siren_play::spotify::{
    Device, Heard, OwnerTook, OwnerWord, Page, PageState, Press, Problem, Refusal, Session, Spotify, SpotifyShell,
};
use siren_play::state::{Change, Repeat, State, Track};
use siren_play::{Curve, Focus, Look, Player, Setting, Settings, Shell, Store, Watcher};
use siren_sync::Entry;
use std::sync::{Arc, Mutex, MutexGuard, OnceLock, Weak};

pub const ME: &str = "PHONE";
/// How long Spotify takes to start a play it took.
pub const START_MS: i64 = 400;
/// Every song's length.
pub const SONG_MS: i64 = 200_000;
/// The song Spotify goes on to by itself.
pub const AUTOPLAYED: &str = "AUTOPLAYED";
/// How long after a song's end that one starts, where it does not follow at once.
const AUTOPLAY_MS: i64 = 300;

pub enum Due {
    Brain(u64),
    Spotify(u64),
    /// The page says its state.
    Tell,
    /// A song starts on the page.
    Start(String),
    /// The page's song is over, if it still is the one of this number.
    End(u64),
    /// Another player has the audio focus.
    FocusLost,
}

/// What Spotify does at the end of a song it does not repeat.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub enum End {
    /// It stops at the song's start.
    #[default]
    Stops,
    /// Its autoplay follows at once.
    Autoplay,
    /// It stops, and its autoplay follows a moment later.
    LateAutoplay,
    /// The same, but it stops where the song ended.
    HaltsFirst,
}

/// Spotify's page: it says something when that changes, not while a song plays on.
#[derive(Default)]
pub struct Web {
    pub ready: bool,
    pub song: String,
    pub playing: bool,
    pub from: i64,
    pub since: i64,
    /// It says "playing" and stands still.
    pub stands: bool,
    /// Spotify's own repeat: 0 off, 1 all, 2 one. A new play turns it off.
    pub repeat: i32,
    /// Spotify takes the request for a repeat and leaves it off.
    pub keeps_off: bool,
    /// It says it repeats the song, and does not.
    pub forgets: bool,
    pub end: End,
    /// What it plays from, where that is not a playlist of somebody's.
    pub context: Option<String>,
    /// Asked where it is, it says nothing.
    pub mute: bool,
    /// Counts its starts and stops.
    pub run: u64,
}

#[derive(Default)]
pub struct World {
    pub now: i64,
    pub due: Vec<(i64, Due)>,
    pub web: Web,
    /// The phone's voices, each with whether it sounds and since when (one that stands still: how far it came).
    pub voices: Vec<(u64, bool, i64)>,
    /// A song takes its time to open, as one from the network does: these voices wait for [`App::opened`].
    pub slow: bool,
    pub opening: Vec<u64>,
    pub settings: Vec<(String, Setting)>,
    pub sent: Vec<String>,
    /// The bodies of the plays asked of Spotify.
    pub plays: Vec<String>,
    /// The songs the player showed, one after the other.
    pub shown: Vec<String>,
    /// How long Spotify takes to start a play, where that is not [`START_MS`].
    pub start_ms: Option<i64>,
    pub said: Vec<i32>,
    pub remote: bool,
    pub fallback: bool,
    /// The Spotify account's kind.
    pub product: Option<String>,
    /// How often the page was asked for the song before.
    pub backs: u32,
    /// What this device was asked to pass on to the one it is the remote of.
    pub far: Vec<Far>,
    /// Searches of YouTube Music not answered yet.
    pub searches: Vec<u64>,
    pub focus: bool,
    /// How long Spotify's page was asked to fade for each stop and start.
    pub fades: Vec<i32>,
    /// As on Android: Spotify's sound takes the audio focus from the phone's player, which is told this much later.
    pub takes_focus: Option<i64>,
    /// What `/me/player` says.
    pub answer: Option<Heard>,
    /// Spotify answers each command with this code.
    pub refuses: Option<i32>,
    /// Whose player another device is; one that takes a button writes it into `sent`.
    pub owner: OwnerTook,
    /// What that device's Siren says of its player, from a moment on, and until when that counts.
    pub word: Option<(String, OwnerWord, i64)>,
    pub word_until: i64,
    /// This device's own player takes its shuffle, repeat and volume itself, as Soloist does.
    pub options: bool,
    /// The lines for the self-test.
    pub logged: Vec<String>,
    /// Another device whose songs can't be had now, but for those kept here (their nets).
    pub away: bool,
    pub kept: Vec<String>,
    /// What was said of songs that can't be had, by their titles.
    pub unreachable: Vec<Option<String>>,
    /// The songs told of ahead.
    pub later: Vec<String>,
    /// This device's own songs, for the ∞ after a queue.
    pub library: Vec<PhoneSong>,
    /// The songs of this device are known by now.
    pub library_read: bool,
}

impl World {
    pub fn after(&mut self, ms: i64, d: Due) {
        let at = self.now + ms;
        self.due.push((at, d));
    }

    pub fn page_at(&self) -> i64 {
        let w = &self.web;
        w.from + if w.playing && !w.stands { self.now - w.since } else { 0 }
    }

    pub fn page_goes(&mut self, playing: bool, from: i64) {
        (self.web.from, self.web.since, self.web.playing) = (from, self.now, playing);
        self.web.run += 1;
        self.after(60, Due::Tell);
        if playing && !self.web.stands {
            let run = self.web.run;
            self.after(SONG_MS - from, Due::End(run));
        }
    }

    pub fn page_ends(&mut self) {
        if self.web.repeat == 2 && !self.web.forgets {
            self.page_goes(true, 0);
        } else if self.web.end == End::Autoplay {
            self.web.song = AUTOPLAYED.into();
            self.page_goes(true, 0);
        } else {
            let last = self.web.end == End::HaltsFirst;
            self.page_goes(false, if last { SONG_MS } else { 0 });
            if self.web.end != End::Stops {
                self.after(AUTOPLAY_MS, Due::Start(AUTOPLAYED.into()));
            }
        }
    }
}

#[derive(Default)]
pub struct Rig {
    pub w: Mutex<World>,
    pub player: OnceLock<Weak<Player>>,
    pub spotify: OnceLock<Weak<Spotify>>,
}

impl Rig {
    pub fn w(&self) -> MutexGuard<'_, World> {
        self.w.lock().unwrap()
    }
    pub fn spotify(&self) -> Arc<Spotify> {
        self.spotify.get().unwrap().upgrade().unwrap()
    }
    pub fn player(&self) -> Arc<Player> {
        self.player.get().unwrap().upgrade().unwrap()
    }
}

macro_rules! settings {
    ($t:ty) => {
        impl Settings for $t {
            fn text(&self, name: &str) -> Option<String> {
                match self.0.w().settings.iter().rev().find(|s| s.0 == name) {
                    Some((_, Setting::Text(_, t))) => t.clone(),
                    _ => None,
                }
            }
            fn flag(&self, name: &str, or: bool) -> bool {
                match self.0.w().settings.iter().rev().find(|s| s.0 == name) {
                    Some((_, Setting::Flag(_, b))) => *b,
                    _ => or,
                }
            }
            fn int(&self, _: &str, or: i32) -> i32 {
                or
            }
            fn long(&self, _: &str, or: i64) -> i64 {
                or
            }
            fn keep(&self, l: Vec<Setting>) {
                for s in l {
                    let name = match &s {
                        Setting::Text(n, _) | Setting::Flag(n, _) | Setting::Int(n, _) | Setting::Long(n, _) => *n,
                    };
                    self.0.w().settings.push((name.to_owned(), s));
                }
            }
        }
    };
}

pub struct Phone(Arc<Rig>);
pub struct Spot(Arc<Rig>);
pub struct Around(Arc<Rig>);
settings!(Phone);
settings!(Spot);

impl Phone {
    pub fn sound(&self, v: u64, on: bool) {
        let mut w = self.0.w();
        let now = w.now;
        if let Some(x) = w.voices.iter_mut().find(|x| x.0 == v)
            && x.1 != on
        {
            (x.1, x.2) = (on, now - x.2);
        }
    }
}

impl Shell for Phone {
    fn clock(&self) -> i64 {
        self.0.w().now
    }
    fn later(&self, ms: i64, token: u64) {
        self.0.w().after(ms, Due::Brain(token));
    }
    fn draws(&self, n: usize) -> Vec<usize> {
        vec![0; n.saturating_sub(1)]
    }
    fn open(&self, v: u64, _: &PhoneSong) -> bool {
        self.0.w().voices.push((v, false, 0));
        true
    }
    fn prepare(&self, v: u64, _: i64, _: bool) {
        if self.0.w().slow {
            return self.0.w().opening.push(v);
        }
        self.0.player().prepared(v);
    }
    fn start(&self, v: u64) {
        self.sound(v, true);
    }
    fn pause(&self, v: u64) {
        self.sound(v, false);
    }
    fn seek(&self, _: u64, _: i64) {}
    fn level(&self, _: u64, _: &str, _: f32) {}
    fn fade(&self, _: u64, _: Curve, _: Option<f32>, _: f32, _: i32) {}
    fn follow(&self, _: u64, _: Option<u64>) -> bool {
        true
    }
    fn release(&self, v: u64) {
        self.0.w().voices.retain(|x| x.0 != v);
    }
    fn look(&self, v: u64) -> Look {
        let w = self.0.w();
        let Some(x) = w.voices.iter().find(|x| x.0 == v) else {
            return Look::default();
        };
        Look {
            playing: x.1,
            position_ms: if x.1 { w.now - x.2 } else { x.2 },
            duration_ms: 200_000,
        }
    }
    fn request_focus(&self) -> bool {
        self.0.w().focus = true;
        true
    }
    fn abandon_focus(&self) {
        self.0.w().focus = false;
    }
    fn read_gains(&self, _: &str, _: bool) {}
    fn read_quality(&self, _: &PhoneSong) {}
    fn forget_stream(&self, _: &str) {}
    fn playable(&self, s: &PhoneSong) -> bool {
        let w = self.0.w();
        !w.away || s.net.as_ref().is_none_or(|n| w.kept.contains(n))
    }
    fn library_size(&self) -> usize {
        self.0.w().library.len()
    }
    fn library(&self) -> Vec<PhoneSong> {
        self.0.w().library.clone()
    }
    fn find(&self, _: Vec<i64>, _: Vec<String>) -> Vec<PhoneSong> {
        Vec::new()
    }
    fn ask_radio(&self, _: &PhoneSong, _: Option<String>, _: u64) {}
    fn has_radio(&self) -> bool {
        false
    }
    fn take_over(&self) {
        self.0.spotify().yield_to_other();
    }
    fn say_failed(&self) {}
    fn say_held(&self) {}
    fn say_unreachable(&self, s: Option<&PhoneSong>) {
        self.0.w().unreachable.push(s.map(|s| s.title.clone()));
    }
    fn ahead(&self, _: &PhoneSong, _: Option<&PhoneSong>, later: Vec<String>) {
        self.0.w().later = later;
    }
    fn art_changed(&self, _: &PhoneSong) {}
    fn holds_next(&self) -> bool {
        false
    }
    fn foreign(&self) -> bool {
        false
    }
    fn end_of_song(&self) -> bool {
        false
    }
    fn ended(&self) -> bool {
        false
    }
}

impl SpotifyShell for Spot {
    fn clock(&self) -> i64 {
        self.0.w().now
    }
    fn work(&self, token: u64) {
        self.0.w().after(0, Due::Spotify(token));
    }
    fn later(&self, ms: i64, token: u64) {
        self.0.w().after(ms, Due::Spotify(token));
    }
    fn player(&self, _: bool) -> Option<Option<Heard>> {
        let mut w = self.0.w();
        w.sent.push("GET /me/player".into());
        Some(w.answer.clone())
    }
    fn devices(&self) -> Vec<Device> {
        Vec::new()
    }
    fn send(&self, method: &str, path: &str, body: Option<&str>) -> Option<Refusal> {
        let mut w = self.0.w();
        w.sent.push(format!("{method} {path}"));
        if let Some(code) = w.refuses {
            return Some(Refusal {
                code,
                message: String::new(),
                reason: String::new(),
                broken: false,
            });
        }
        if let Some(to) = path
            .strip_prefix("/me/player/repeat?state=")
            .filter(|_| !w.web.keeps_off)
        {
            w.web.repeat = match to.split('&').next() {
                Some("track") => 2,
                Some("context") => 1,
                _ => 0,
            };
            w.after(60, Due::Tell);
        }
        if path.starts_with("/me/player/play?device_id=PHONE") {
            let body = body.unwrap();
            // (the list's song at the place it names, or the one song a context is started from)
            let songs: Vec<&str> = body.split("spotify:track:").skip(1).collect();
            let at = body.split("\"position\":").nth(1);
            let at = at.map_or(0, |p| p.split('}').next().unwrap().parse().unwrap());
            let id = songs[at].split('"').next().unwrap().to_owned();
            let place = body.split("\"context_uri\":\"").nth(1);
            w.web.context = Some(place.map_or("", |c| c.split('"').next().unwrap()).to_owned());
            w.plays.push(body.to_owned());
            let ms = w.start_ms.unwrap_or(START_MS);
            w.after(ms, Due::Start(id));
        }
        None
    }
    fn page(&self) -> Page {
        let ready = self.0.w().web.ready;
        Page {
            ready,
            id: ready.then(|| ME.to_owned()),
            failed: false,
            running: true,
        }
    }
    fn page_error(&self) -> String {
        String::new()
    }
    fn own_name(&self) -> String {
        "Siren".into()
    }
    fn page_toggle(&self, was: bool, fade: i32) {
        let mut w = self.0.w();
        w.fades.push(fade);
        let at = w.page_at();
        w.page_goes(!was, at);
    }
    fn page_next(&self) {
        self.0.w().sent.push("page next".into());
    }
    fn page_previous(&self) {
        self.0.w().backs += 1;
    }
    fn page_seek(&self, ms: i64) {
        let mut w = self.0.w();
        let playing = w.web.playing;
        w.page_goes(playing, ms);
    }
    fn page_shuffle(&self, on: bool) -> bool {
        let mut w = self.0.w();
        if w.options {
            w.sent.push(format!("page shuffle {on}"));
        }
        w.options
    }
    fn page_repeat(&self, r: Repeat) -> bool {
        let mut w = self.0.w();
        if w.options {
            w.sent.push(format!("page repeat {}", r.name()));
            w.web.repeat = r as i32;
            w.after(60, Due::Tell);
        }
        w.options
    }
    fn page_volume(&self, pct: i32) -> bool {
        self.0.w().sent.push(format!("page volume {pct}"));
        true
    }
    fn page_switch(&self, _: bool, _: &str, token: u64) {
        self.0.w().after(0, Due::Spotify(token));
    }
    fn page_fade(&self, _: f32, _: i32, _: &str) {}
    fn page_full_level(&self) {}
    fn page_wake(&self) {}
    fn page_restart(&self) {}
    fn page_ask(&self) {
        let mut w = self.0.w();
        if !w.web.mute {
            w.after(10, Due::Tell);
        }
    }
    fn session(&self) -> Session {
        Session::default()
    }
    fn session_press(&self, _: Press) -> bool {
        false
    }
    fn owner_press(&self, on: &Device, what: Press) -> OwnerTook {
        let mut w = self.0.w();
        if w.owner == OwnerTook::Took {
            w.sent.push(format!("{} {what:?}", on.id));
        }
        w.owner
    }
    fn owner_says(&self, on: &Device) -> Option<OwnerWord> {
        let w = self.0.w();
        let (_, word, since) = w
            .word
            .as_ref()
            .filter(|(id, ..)| *id == on.id && w.now < w.word_until)?;
        let ran = if word.playing { w.now - since } else { 0 };
        Some(OwnerWord {
            position_ms: word.position_ms + ran,
            good_ms: w.word_until - w.now,
            ..word.clone()
        })
    }
    fn say(&self, p: Problem) {
        self.0.w().said.push(p.code);
        self.0.player().problem(p);
    }
    fn refused(&self, _: u64) {}
    fn log(&self, line: String) {
        self.0.w().logged.push(line);
    }
    fn note(&self, _: String) {}
    fn trace(&self, _: String, _: Option<bool>, _: Option<i64>, _: &str) {}
}

impl Host for Around {
    fn remote(&self) -> bool {
        self.0.w().remote
    }
    fn fallback_on(&self) -> bool {
        self.0.w().fallback
    }
    fn far(&self, what: Far) {
        self.0.w().far.push(what);
    }
    fn product(&self) -> Option<String> {
        self.0.w().product.clone()
    }
    fn file(&self, e: &Entry) -> Option<PhoneSong> {
        if let Some(net) = e.id.strip_prefix("net.") {
            let n = net.rsplit('.').next().and_then(|n| n.parse().ok())?;
            return Some(lent(n));
        }
        e.id.parse().ok().filter(|_| e.source == "local").map(file)
    }
    fn library_read(&self) -> bool {
        self.0.w().library_read
    }
    /// Spotify has none of them.
    fn find_on_spotify(&self, _: &Entry, ticket: u64) {
        self.0.player().found_on_spotify(ticket, None);
    }
    fn look_up(&self, _: ListSong, ticket: Option<u64>, _: bool) {
        self.0.w().searches.extend(ticket);
    }
}

/// Writes down the songs shown.
pub struct Eyes(Arc<Rig>);
impl Watcher for Eyes {
    fn changed(&self, c: Change) {
        if let Some(t) = c.track {
            self.0.w().shown.push(t.map_or(String::new(), |t| t.id));
        }
    }
}

/// Another device of the account.
pub fn device(id: &str) -> Device {
    Device {
        id: id.into(),
        name: "Somebody's PC".into(),
        kind: "Speaker".into(),
        active: true,
        restricted: false,
        volume: 100,
    }
}

/// `/me/player`: `song` on the device `on`.
pub fn heard(on: &str, song: &str, playing: bool, position_ms: i64) -> Heard {
    Heard {
        track: Some(Track {
            id: format!("spotify:{song}"),
            title: song.into(),
            artist: "A".into(),
            album: String::new(),
            duration_ms: SONG_MS,
            art: None,
            liked: false,
            album_id: String::new(),
            artist_id: String::new(),
            app_liked: false,
        }),
        playing,
        position_ms,
        shuffle: false,
        repeat: Repeat::Off,
        context_uri: None,
        device: Some(device(on)),
    }
}

pub struct App {
    pub rig: Arc<Rig>,
    pub store: Arc<Store>,
    pub player: Arc<Player>,
    pub spotify: Arc<Spotify>,
    pub known: Arc<Known>,
}

pub fn file(id: i64) -> PhoneSong {
    PhoneSong {
        id,
        uri: format!("content://{id}"),
        title: format!("File {id}"),
        duration_ms: 200_000,
        ..PhoneSong::default()
    }
}

/// A file of the user's tablet, played from there.
pub fn lent(id: i64) -> PhoneSong {
    PhoneSong {
        id: 0,
        net: Some(format!("link.tab.{id}")),
        uri: format!("net:link.tab.{id}"),
        ..file(id)
    }
}

pub fn ytm() -> PhoneSong {
    PhoneSong::of_ytm(
        "abcdefghijk",
        "Video".into(),
        "A".into(),
        String::new(),
        200_000,
        String::new(),
    )
}

pub fn entry(source: &str, id: &str) -> Arc<Entry> {
    Arc::new(Entry {
        source: source.into(),
        id: id.into(),
        uri: format!("spotify:track:{id}"),
        title: id.into(),
        duration_ms: 200_000,
        ..Entry::default()
    })
}

impl App {
    pub fn new() -> Self {
        let rig = Arc::<Rig>::default();
        rig.w().now = 100_000;
        rig.w().web.ready = true;
        let store = Arc::new(Store::new(State::default(), Arc::new(Eyes(rig.clone()))));
        let player = Arc::new(Player::new(Arc::new(Phone(rig.clone())), store.clone()));
        let spotify = Spotify::new(Arc::new(Spot(rig.clone())), store.clone(), "Siren".into());
        let _ = rig.player.set(Arc::downgrade(&player));
        let _ = rig.spotify.set(Arc::downgrade(&spotify));
        let known = Arc::<Known>::default();
        player.join(spotify.clone(), known.clone(), Arc::new(Around(rig.clone())));
        Self {
            rig,
            store,
            player,
            spotify,
            known,
        }
    }

    /// `ms` go by; the app looks at Spotify's song once a second.
    pub fn pass(&self, ms: i64) {
        let until = self.rig.w().now + ms;
        loop {
            let next = {
                let mut w = self.rig.w();
                let first = w.due.iter().enumerate().filter(|(_, d)| d.0 <= until);
                let i = first.min_by_key(|(i, d)| (d.0, *i)).map(|(i, _)| i);
                let Some(i) = i else {
                    w.now = until;
                    break;
                };
                let (at, d) = w.due.remove(i);
                w.now = w.now.max(at);
                d
            };
            match next {
                Due::Brain(t) => self.player.due(t),
                Due::Spotify(t) => self.spotify.run(t),
                Due::Tell => self.tell(),
                Due::Start(id) => {
                    let mut w = self.rig.w();
                    w.web.song = id;
                    w.web.repeat = 0;
                    w.page_goes(true, 0);
                    if let Some(ms) = w.takes_focus.filter(|_| w.focus) {
                        w.focus = false;
                        w.after(ms, Due::FocusLost);
                    }
                }
                Due::End(run) => {
                    let mut w = self.rig.w();
                    if w.web.run == run {
                        w.page_ends();
                    }
                }
                Due::FocusLost => self.player.run(|b| b.phone_focus(Focus::Loss)),
            }
            self.player.run(|b| b.watch_spotify());
        }
    }

    pub fn tell(&self) {
        let s = self.word();
        let (paused, at, id) = (s.paused, s.position_ms, s.track_id.clone());
        self.spotify.page_state(s);
        self.player
            .run(move |b| b.shared_spotify_state(&id, paused, at, 200_000));
    }

    /// What the page says now.
    pub fn word(&self) -> PageState {
        let w = self.rig.w();
        let id = w.web.song.clone();
        let track = Track {
            id: format!("spotify:{id}"),
            title: id.clone(),
            artist: "A".into(),
            album: String::new(),
            duration_ms: SONG_MS,
            art: None,
            liked: false,
            album_id: String::new(),
            artist_id: String::new(),
            app_liked: false,
        };
        PageState {
            paused: !w.web.playing,
            position_ms: w.page_at(),
            duration_ms: SONG_MS,
            track_id: id.clone(),
            track_uri: format!("spotify:track:{id}"),
            track: Some(track),
            shuffle: false,
            repeat_mode: w.web.repeat,
            context_uri: w.web.context.clone().unwrap_or("spotify:playlist:theirs".into()),
        }
    }

    /// `/me/player` answers what the page is at now, from here on.
    pub fn answers(&self) {
        let s = self.word();
        self.rig.w().answer = Some(Heard {
            track: s.track,
            playing: !s.paused,
            position_ms: s.position_ms,
            shuffle: false,
            repeat: Repeat::Off,
            context_uri: Some(s.context_uri),
            device: Some(Device {
                id: ME.into(),
                name: "Siren".into(),
                kind: "Computer".into(),
                active: true,
                restricted: false,
                volume: 100,
            }),
        });
    }

    /// Another device starts `id` here.
    pub fn cast(&self, id: &str) {
        let mut w = self.rig.w();
        w.web.song = id.into();
        w.page_goes(true, 0);
    }

    pub fn play(&self, song: PhoneSong) {
        self.player
            .run(|b| b.play_phone(vec![song, file(99)], 0, None, None, false));
    }

    /// The songs that were opening are there.
    pub fn opened(&self) {
        let there = std::mem::take(&mut self.rig.w().opening);
        for v in there {
            self.player.prepared(v);
        }
    }

    pub fn play_spotify(&self, id: &str) {
        let uris = vec![format!("spotify:track:{id}")];
        self.player.run(|b| b.play_uris(uris, 0, 0, false));
    }

    /// An album of one song, tapped.
    pub fn play_single(&self, id: &str) {
        let uris = vec![format!("spotify:track:{id}")];
        self.player
            .run(|b| b.play_context("spotify:album:SINGLE", Some(uris[0].clone()), uris, 0, 0, false));
    }

    pub fn set(&self, s: Setting) {
        Phone(self.rig.clone()).keep(vec![s]);
    }

    /// What sounds: the phone's player, Spotify's.
    pub fn sounds(&self) -> (bool, bool) {
        let w = self.rig.w();
        (w.voices.iter().any(|v| v.1), w.web.playing)
    }

    pub fn shown(&self) -> (String, bool) {
        self.store.with(|s| {
            (
                s.track.as_ref().map_or(String::new(), |t| t.id.clone()),
                s.playback.playing,
            )
        })
    }

    pub fn only_spotify(&self, id: &str) {
        assert_eq!(self.sounds(), (false, true), "only Spotify sounds");
        assert_eq!(self.shown(), (format!("spotify:{id}"), true));
        assert!(!self.player.phone_owns() && !self.spotify.yielded());
        assert!(self.spotify.in_app_active(), "the buttons go to its player here");
    }

    pub fn only_phone(&self, id: &str) {
        assert_eq!(self.sounds(), (true, false), "only the phone's player sounds");
        assert_eq!(self.shown(), (id.to_owned(), true));
        assert!(self.player.phone_owns());
    }

    pub fn sent(&self) -> Vec<String> {
        std::mem::take(&mut self.rig.w().sent)
    }
}
