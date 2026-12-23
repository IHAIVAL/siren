//! Spotify started on this device from another one (Spotify Connect) while this device's own player has the song, against a
//! made-up Spotify page and a made-up phone: only one of the two may sound.

use siren_play::host::Host;
use siren_play::known::{Found, Known, ListSong, RowKind, YtmRow};
use siren_play::song::PhoneSong;
use siren_play::spotify::{
    Device, Heard, NO_SOUND, Page, PageState, Press, Problem, Refusal, Session, Spotify, SpotifyShell,
};
use siren_play::state::{Change, OutputKind, State, Track};
use siren_play::{Curve, Focus, Look, Player, Setting, Settings, Shell, Store, Watcher};
use siren_sync::{Entry, Playlist};
use std::sync::{Arc, Mutex, MutexGuard, OnceLock, Weak};

const ME: &str = "PHONE";
/// How long Spotify takes to start a play it took.
const START_MS: i64 = 400;

enum Due {
    Brain(u64),
    Spotify(u64),
    /// The page says its state.
    Tell,
    /// A song starts on the page.
    Start(String),
    /// Another player has the audio focus.
    FocusLost,
}

/// Spotify's page: it says something when that changes, not while a song plays on.
#[derive(Default)]
struct Web {
    ready: bool,
    song: String,
    playing: bool,
    from: i64,
    since: i64,
    /// It says "playing" and stands still.
    stands: bool,
}

#[derive(Default)]
struct World {
    now: i64,
    due: Vec<(i64, Due)>,
    web: Web,
    /// The phone's voices, each with whether it sounds.
    voices: Vec<(u64, bool, i64)>,
    settings: Vec<(String, Setting)>,
    sent: Vec<String>,
    said: Vec<i32>,
    remote: bool,
    fallback: bool,
    /// Searches of YouTube Music not answered yet.
    searches: Vec<u64>,
    focus: bool,
    /// As on Android: Spotify's sound takes the audio focus from the phone's player, which is told this much later.
    takes_focus: Option<i64>,
    /// What `/me/player` says.
    answer: Option<Heard>,
}

impl World {
    fn after(&mut self, ms: i64, d: Due) {
        let at = self.now + ms;
        self.due.push((at, d));
    }

    fn page_at(&self) -> i64 {
        let w = &self.web;
        w.from + if w.playing && !w.stands { self.now - w.since } else { 0 }
    }

    fn page_goes(&mut self, playing: bool, from: i64) {
        (self.web.from, self.web.since, self.web.playing) = (from, self.now, playing);
        self.after(60, Due::Tell);
    }
}

#[derive(Default)]
struct Rig {
    w: Mutex<World>,
    player: OnceLock<Weak<Player>>,
    spotify: OnceLock<Weak<Spotify>>,
}

impl Rig {
    fn w(&self) -> MutexGuard<'_, World> {
        self.w.lock().unwrap()
    }
    fn spotify(&self) -> Arc<Spotify> {
        self.spotify.get().unwrap().upgrade().unwrap()
    }
    fn player(&self) -> Arc<Player> {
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

struct Phone(Arc<Rig>);
struct Spot(Arc<Rig>);
struct Around(Arc<Rig>);
settings!(Phone);
settings!(Spot);

impl Phone {
    fn sound(&self, v: u64, on: bool) {
        let mut w = self.0.w();
        let now = w.now;
        if let Some(x) = w.voices.iter_mut().find(|x| x.0 == v) {
            (x.1, x.2) = (on, now);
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
            position_ms: if x.1 { w.now - x.2 } else { 0 },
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
    fn playable(&self, _: &PhoneSong) -> bool {
        true
    }
    fn library_size(&self) -> usize {
        0
    }
    fn library(&self) -> Vec<PhoneSong> {
        Vec::new()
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
    fn say_unreachable(&self) {}
    fn ahead(&self, _: &PhoneSong, _: Option<&PhoneSong>) {}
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
        if path.starts_with("/me/player/play?device_id=PHONE") {
            let id = body.and_then(|b| b.split("spotify:track:").nth(1)).unwrap();
            let id = id.split('"').next().unwrap().to_owned();
            w.after(START_MS, Due::Start(id));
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
    fn page_toggle(&self, was: bool, _: i32) {
        let mut w = self.0.w();
        let at = w.page_at();
        w.page_goes(!was, at);
    }
    fn page_next(&self) {
        self.0.w().sent.push("page next".into());
    }
    fn page_previous(&self) {}
    fn page_seek(&self, _: i64) {}
    fn page_switch(&self, _: bool, _: &str, token: u64) {
        self.0.w().after(0, Due::Spotify(token));
    }
    fn page_fade(&self, _: f32, _: i32, _: &str) {}
    fn page_full_level(&self) {}
    fn page_wake(&self) {}
    fn page_restart(&self) {}
    fn page_ask(&self) {
        self.0.w().after(10, Due::Tell);
    }
    fn session(&self) -> Session {
        Session::default()
    }
    fn session_press(&self, _: Press) -> bool {
        false
    }
    fn say(&self, p: Problem) {
        self.0.w().said.push(p.code);
        self.0.player().problem(p);
    }
    fn refused(&self, _: u64) {}
    fn log(&self, _: String) {}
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
    fn look_up(&self, _: ListSong, ticket: Option<u64>, _: bool) {
        self.0.w().searches.extend(ticket);
    }
}

struct Quiet;
impl Watcher for Quiet {
    fn changed(&self, _: Change) {}
}

struct App {
    rig: Arc<Rig>,
    store: Arc<Store>,
    player: Arc<Player>,
    spotify: Arc<Spotify>,
    known: Arc<Known>,
}

fn file(id: i64) -> PhoneSong {
    PhoneSong {
        id,
        uri: format!("content://{id}"),
        title: format!("File {id}"),
        duration_ms: 200_000,
        ..PhoneSong::default()
    }
}

fn ytm() -> PhoneSong {
    PhoneSong::of_ytm(
        "abcdefghijk",
        "Video".into(),
        "A".into(),
        String::new(),
        200_000,
        String::new(),
    )
}

fn entry(source: &str, id: &str) -> Arc<Entry> {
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
    fn new() -> Self {
        let rig = Arc::<Rig>::default();
        rig.w().now = 100_000;
        rig.w().web.ready = true;
        let store = Arc::new(Store::new(State::default(), Arc::new(Quiet)));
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
    fn pass(&self, ms: i64) {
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
                    w.page_goes(true, 0);
                    if let Some(ms) = w.takes_focus.filter(|_| w.focus) {
                        w.focus = false;
                        w.after(ms, Due::FocusLost);
                    }
                }
                Due::FocusLost => self.player.run(|b| b.phone_focus(Focus::Loss)),
            }
            self.player.run(|b| b.watch_spotify());
        }
    }

    fn tell(&self) {
        let s = self.word();
        let (paused, at, id) = (s.paused, s.position_ms, s.track_id.clone());
        self.spotify.page_state(s);
        self.player
            .run(move |b| b.shared_spotify_state(&id, paused, at, 200_000));
    }

    /// What the page says now.
    fn word(&self) -> PageState {
        let w = self.rig.w();
        let id = w.web.song.clone();
        let track = Track {
            id: format!("spotify:{id}"),
            title: id.clone(),
            artist: "A".into(),
            album: String::new(),
            duration_ms: 200_000,
            art: None,
            liked: false,
            album_id: String::new(),
            artist_id: String::new(),
            app_liked: false,
        };
        PageState {
            paused: !w.web.playing,
            position_ms: w.page_at(),
            duration_ms: 200_000,
            track_id: id.clone(),
            track_uri: format!("spotify:track:{id}"),
            track: Some(track),
            shuffle: false,
            repeat_mode: 0,
            context_uri: "spotify:playlist:theirs".into(),
        }
    }

    /// Another device starts `id` here.
    fn cast(&self, id: &str) {
        let mut w = self.rig.w();
        w.web.song = id.into();
        w.page_goes(true, 0);
    }

    fn play(&self, song: PhoneSong) {
        self.player
            .run(|b| b.play_phone(vec![song, file(99)], 0, None, None, false));
    }

    fn play_spotify(&self, id: &str) {
        let uris = vec![format!("spotify:track:{id}")];
        self.player.run(|b| b.play_uris(uris, 0, 0, false));
    }

    /// What sounds: the phone's player, Spotify's.
    fn sounds(&self) -> (bool, bool) {
        let w = self.rig.w();
        (w.voices.iter().any(|v| v.1), w.web.playing)
    }

    fn shown(&self) -> (String, bool) {
        self.store.with(|s| {
            (
                s.track.as_ref().map_or(String::new(), |t| t.id.clone()),
                s.playback.playing,
            )
        })
    }

    fn only_spotify(&self, id: &str) {
        assert_eq!(self.sounds(), (false, true), "only Spotify sounds");
        assert_eq!(self.shown(), (format!("spotify:{id}"), true));
        assert!(!self.player.phone_owns() && !self.spotify.yielded());
        assert!(self.spotify.in_app_active(), "the buttons go to its player here");
    }

    fn only_phone(&self, id: &str) {
        assert_eq!(self.sounds(), (true, false), "only the phone's player sounds");
        assert_eq!(self.shown(), (id.to_owned(), true));
        assert!(self.player.phone_owns());
    }

    fn sent(&self) -> Vec<String> {
        std::mem::take(&mut self.rig.w().sent)
    }
}

const NO: Vec<String> = Vec::new();

#[test]
fn spotify_started_here_from_another_device_takes_over() {
    for (song, id) in [(file(7), "local:7"), (ytm(), "ytm:abcdefghijk")] {
        let a = App::new();
        a.play(song);
        a.pass(30_000);
        a.only_phone(id);
        a.cast("X");
        a.pass(1_500);
        a.only_spotify("X");
        assert_eq!(a.sent(), NO, "nothing is asked of Spotify, it plays already");
        assert!(!a.rig.w().focus, "the phone's player gave the audio focus up");
        assert_eq!(a.store.with(|s| s.output.kind), OutputKind::ThisPhone);
        let at = a.store.with(|s| s.playback.position_at(a.rig.w().now));
        assert!((1_000..=1_500).contains(&at), "at the song's own place: {at}");
        a.player.run(|b| b.next());
        a.pass(100);
        assert_eq!(a.sent(), ["page next"]);
        // and the phone's own songs take the player back when asked
        a.play(file(8));
        a.pass(5_000);
        a.only_phone("local:8");
    }
}

/// The phone's song may be silent by then: Spotify's sound takes the audio focus on Android.
#[test]
fn it_takes_over_a_song_the_audio_focus_paused() {
    let a = App::new();
    a.play(file(7));
    a.pass(30_000);
    a.cast("X");
    a.player.run(|b| b.phone_focus(Focus::Loss));
    a.pass(1_500);
    a.only_spotify("X");
}

#[test]
fn it_ends_a_queue_of_several_sources() {
    let a = App::new();
    let list = Playlist {
        id: "p".into(),
        name: "Mix".into(),
        tracks: vec![entry("ytm", "abcdefghijk"), entry("spotify", "S")],
        ..Playlist::default()
    };
    a.player.run(move |b| b.shared_play(&list, 0, false, 0));
    a.pass(30_000);
    a.only_phone("ytm:abcdefghijk");
    a.cast("X");
    a.pass(1_500);
    a.only_spotify("X");
    assert!(!a.player.shared().active);
    a.pass(20_000);
    a.only_spotify("X");
}

/// Spotify went from here to another device without a word of the page, and later comes back.
#[test]
fn it_takes_over_after_playing_on_another_device() {
    let a = App::new();
    a.play_spotify("S");
    a.pass(30_000);
    a.rig.w().web.playing = false;
    a.rig.w().answer = Some(Heard {
        track: None,
        playing: true,
        position_ms: 31_000,
        shuffle: false,
        repeat: siren_play::state::Repeat::Off,
        context_uri: None,
        device: Some(Device {
            id: "PC".into(),
            name: "PC".into(),
            kind: "Computer".into(),
            active: true,
            restricted: false,
            volume: 50,
        }),
    });
    a.spotify.page_lost();
    a.pass(1_000);
    a.play(file(7));
    a.pass(30_000);
    a.only_phone("local:7");
    a.cast("X");
    a.pass(1_500);
    a.only_spotify("X");
}

/// What goes on elsewhere, and what the page says without playing, is no start here.
#[test]
fn nothing_else_stops_the_phones_song() {
    let a = App::new();
    a.play(file(7));
    a.pass(30_000);
    // another device plays
    let pc = Device {
        id: "PC".into(),
        name: "PC".into(),
        kind: "Computer".into(),
        active: true,
        restricted: false,
        volume: 50,
    };
    a.rig.w().answer = Some(Heard {
        track: None,
        playing: true,
        position_ms: 5_000,
        shuffle: false,
        repeat: siren_play::state::Repeat::Off,
        context_uri: None,
        device: Some(pc.clone()),
    });
    a.spotify.device_list(vec![pc]);
    a.spotify.refresh(true);
    a.pass(5_000);
    a.only_phone("local:7");
    // the session is moved here paused
    a.rig.w().web.song = "X".into();
    a.tell();
    a.pass(5_000);
    a.only_phone("local:7");
    // the page connects again, and says it plays while it stands still
    a.spotify.page_lost();
    a.spotify.page_ready(ME.into());
    a.pass(1_000);
    a.rig.w().web.stands = true;
    a.cast("X");
    a.pass(60_000);
    assert_eq!(a.shown(), ("local:7".into(), true));
    assert!(a.sounds().0);
    assert_eq!(a.sent(), NO);
}

/// While this device is another Siren's remote, the player it shows is that one's.
#[test]
fn a_remote_shows_the_other_siren() {
    let a = App::new();
    a.play(file(7));
    a.pass(30_000);
    a.rig.w().remote = true;
    a.player.run(|b| b.phone_pause_now());
    a.cast("X");
    a.pass(5_000);
    assert_eq!(a.shown().0, "local:7");
}

/// The app's own play, Spotify slow to start it, and a song of the phone tapped meanwhile: the last one tapped plays.
#[test]
fn the_apps_own_late_start_is_no_start_from_outside() {
    for wait in [0, 100, 300, 420] {
        let a = App::new();
        a.play_spotify("S");
        a.pass(wait);
        a.play(file(7));
        a.pass(1_000);
        a.only_phone("local:7");
        a.pass(20_000);
        a.only_phone("local:7");
        assert!(!a.rig.w().said.contains(&NO_SOUND), "nothing is said of it");
        // later it is one
        a.cast("X");
        a.pass(1_500);
        a.only_spotify("X");
    }
}

/// On Android Spotify's late sound also takes the audio focus: the phone's song must not stay paused by it.
#[test]
fn a_late_start_that_takes_the_audio_focus_does_not_silence_the_phones_song() {
    // (the focus's word may come before the page's own, or after it)
    for told in [0, 40, 100, 600] {
        for wait in [0, 100, 300, 390] {
            let a = App::new();
            a.rig.w().takes_focus = Some(told);
            a.play_spotify("S");
            a.pass(wait);
            a.play(file(7));
            a.pass(3_000);
            a.only_phone("local:7");
            assert!(a.rig.w().focus, "it has the audio focus back");
            a.pass(20_000);
            a.only_phone("local:7");
            // another app's sound pauses it as ever
            a.player.run(|b| b.phone_focus(Focus::Loss));
            a.pass(5_000);
            assert_eq!(a.sounds(), (false, false));
        }
    }
}

/// The app's own late Spotify song, just paused again under the phone's, whose player has not heard of the audio focus yet.
fn hushed() -> App {
    let a = App::new();
    a.play_spotify("S");
    a.pass(100);
    a.play(file(7));
    a.pass(START_MS);
    assert_eq!(a.sounds(), (true, false), "the page was paused again");
    assert!(a.rig.w().due.iter().all(|d| !matches!(d.1, Due::FocusLost)));
    a
}

/// The app's thread stands still: what is due meanwhile comes after, in its order.
fn stall(a: &App, ms: i64) {
    a.rig.w().now += ms;
}

/// (seen on a slow emulator: the focus's word was handled 1.6 s and more after the page was paused, and the song stayed paused)
#[test]
fn nor_does_one_whose_word_the_app_comes_to_late() {
    // the word was there in time, the app was not
    for still in [1_600, 2_100, 3_000, 3_700] {
        let a = hushed();
        a.rig.w().after(200, Due::FocusLost);
        stall(&a, still);
        a.pass(1);
        assert_eq!(a.sounds(), (false, false), "handled only now");
        a.pass(1_000);
        a.only_phone("local:7");
        assert!(a.rig.w().focus, "it has the audio focus back");
        a.pass(20_000);
        a.only_phone("local:7");
    }
    // the page's sound is on that thread too: it asked for the focus after the app stood still
    let a = hushed();
    a.pass(100);
    stall(&a, 2_000);
    a.rig.w().after(400, Due::FocusLost);
    a.pass(3_000);
    a.only_phone("local:7");
    // slow all along, as the emulator was: it comes to a word up to a second late, again and again
    let a = hushed();
    a.rig.w().after(2_500, Due::FocusLost);
    for _ in 0..4 {
        a.pass(100);
        stall(&a, 900);
    }
    a.pass(1_000);
    a.only_phone("local:7");
    // late once more just before the song plays on
    let a = hushed();
    a.rig.w().after(200, Due::FocusLost);
    a.pass(250);
    stall(&a, 2_500);
    a.pass(1_000);
    a.only_phone("local:7");
}

/// Paused by hand, then a shared playlist that begins with a song of the phone, while a play of Spotify is still on its way.
/// (From a slow emulator's log, with its times: the page speaks twice, then the focus's word, and the app is late again.)
#[test]
fn nor_does_one_a_shared_playlist_begins_with() {
    for late in [0, 500, 1_600, 3_000, 3_900] {
        let a = App::new();
        a.play_spotify("S");
        a.pass(5_000);
        a.play_spotify("S");
        a.player.run(|b| b.toggle());
        let list = Playlist {
            id: "p".into(),
            name: "Mix".into(),
            tracks: vec![entry("ytm", "abcdefghijk"), entry("spotify", "S")],
            ..Playlist::default()
        };
        a.player.run(move |b| b.shared_play(&list, 0, false, 0));
        a.rig.w().due.retain(|d| !matches!(d.1, Due::Start(_)));
        a.pass(780);
        a.only_phone("ytm:abcdefghijk");
        // the page starts over it, and says so at once and half a second later
        {
            let mut w = a.rig.w();
            (w.web.song, w.web.playing, w.web.from, w.web.since) = ("S".into(), true, 0, w.now);
        }
        let first = a.word();
        a.rig.w().now += 508;
        let second = a.word();
        a.spotify.page_state(first);
        stall(&a, 1_325);
        a.spotify.page_state(second);
        a.player.run(|b| b.phone_focus(Focus::Loss));
        assert!(!a.sounds().0, "paused by the focus");
        stall(&a, 300 + late);
        a.pass(1_000);
        a.only_phone("ytm:abcdefghijk");
        a.pass(20_000);
        a.only_phone("ytm:abcdefghijk");
    }
}

/// Another app the user starts soon after keeps the sound: the app was not late, or not by that much.
#[test]
fn another_app_started_soon_after_is_not_played_over() {
    let silent = |a: &App, when: &str| {
        a.pass(10_000);
        assert_eq!(a.sounds(), (false, false), "{when}");
        assert!(!a.shown().1);
    };
    for ms in [1_600, 2_000, 2_500, 3_000, 3_500, 4_000] {
        let a = hushed();
        a.rig.w().after(ms, Due::FocusLost);
        silent(&a, &format!("{ms} ms after"));
    }
    // the app stood still for a second, and had time enough after that
    let a = hushed();
    a.pass(100);
    stall(&a, 1_000);
    a.rig.w().after(2_000, Due::FocusLost);
    silent(&a, "after a short halt");
    // it came to a word late that came late itself
    let a = hushed();
    a.rig.w().after(2_000, Due::FocusLost);
    a.pass(1_900);
    stall(&a, 1_500);
    silent(&a, "a late word of another app");
    // however late the app is, four seconds are the most
    let a = hushed();
    a.rig.w().after(200, Due::FocusLost);
    stall(&a, 4_500);
    silent(&a, "after a long halt");
}

/// The page says several times that the song plays before the app's pause reaches it. (Seen on a slow emulator, which came to
/// all of them at once: Spotify took over with the song already paused, and nothing sounded.)
#[test]
fn what_the_page_said_before_the_pause_took_hold_is_no_start_from_outside() {
    let late = || {
        let a = App::new();
        a.play_spotify("S");
        a.pass(100);
        a.play(file(7));
        a.rig.w().due.retain(|d| !matches!(d.1, Due::Start(_)));
        a.pass(4_000);
        let mut w = a.rig.w();
        (w.web.song, w.web.playing, w.web.from, w.web.since) = ("S".into(), true, 0, w.now);
        drop(w);
        a
    };
    let a = late();
    let mut said = Vec::new();
    for ms in [0, 540, 960] {
        a.rig.w().now += ms;
        said.push(a.word());
    }
    for s in said {
        a.spotify.page_state(s);
    }
    a.pass(1_000);
    a.only_phone("local:7");
    a.pass(20_000);
    a.only_phone("local:7");
    // later one from outside is one
    a.cast("X");
    a.pass(1_500);
    a.only_spotify("X");

    // played on in spite of the pause, somebody wants it
    let a = late();
    for _ in 0..5 {
        a.tell();
        a.rig.w().web.playing = true;
        a.rig.w().due.retain(|d| !matches!(d.1, Due::Tell));
        a.pass(1_000);
    }
    a.pass(1_500);
    a.only_spotify("S");
}

/// A pause of the user's own meanwhile stays.
#[test]
fn a_song_paused_by_hand_is_not_started_by_it() {
    let a = App::new();
    a.rig.w().takes_focus = Some(40);
    a.play_spotify("S");
    a.pass(100);
    a.play(file(7));
    a.pass(100);
    a.player.run(|b| b.toggle());
    a.pass(10_000);
    assert_eq!(a.sounds(), (false, false));
}

/// The same while another Spotify song still plays here.
#[test]
fn nor_is_the_next_of_two_spotify_songs() {
    let a = App::new();
    a.play_spotify("R");
    a.pass(30_000);
    a.only_spotify("R");
    a.play_spotify("S");
    a.pass(200);
    a.play(file(7));
    a.pass(1_000);
    a.only_phone("local:7");
    a.pass(20_000);
    a.only_phone("local:7");
}

/// A play still waiting for the page is not sent any more.
#[test]
fn a_play_not_sent_yet_is_dropped() {
    let a = App::new();
    a.rig.w().web.ready = false;
    a.play_spotify("S");
    a.pass(1_000);
    a.play(file(7));
    a.rig.w().web.ready = true;
    a.pass(20_000);
    a.only_phone("local:7");
    assert_eq!(a.sent(), NO);
}

/// Spotify, let go at the end of its song, goes on with one of its own choice.
#[test]
fn spotify_going_on_by_itself_is_no_start_from_outside() {
    let a = App::new();
    a.play_spotify("S");
    a.pass(30_000);
    a.rig.w().web.playing = false;
    a.tell();
    a.play(file(7));
    a.pass(700);
    a.cast("theirs");
    a.pass(1_000);
    a.only_phone("local:7");
    a.pass(20_000);
    a.only_phone("local:7");
}

/// 폴백 모드: Spotify goes past a song it can't play here, and YouTube Music plays that one. Spotify going on is no start
/// from outside, neither while the song is looked for nor after.
#[test]
fn the_song_spotify_went_on_to_is_no_start_from_outside() {
    let a = App::new();
    a.rig.w().fallback = true;
    let uris: Vec<String> = ["S", "GREY", "T"]
        .iter()
        .map(|i| format!("spotify:track:{i}"))
        .collect();
    for u in &uris {
        let w = ListSong {
            uri: u.clone(),
            title: u.clone(),
            artist: "A".into(),
            duration_ms: 200_000,
            art: None,
            album: String::new(),
            album_id: String::new(),
            playable: true,
            listed: false,
        };
        a.known.saw(w, None);
    }
    a.player
        .run(move |b| b.play_context("spotify:playlist:theirs", Some(uris[0].clone()), uris, 0, 0, false));
    a.pass(1_000);
    a.only_spotify("S");
    {
        let mut w = a.rig.w();
        let at = 199_000;
        w.page_goes(true, at);
    }
    a.pass(1_000);
    a.cast("T");
    a.pass(1_000);
    let ticket = a.rig.w().searches.pop().expect("GREY is looked for");
    assert!(!a.sounds().1, "Spotify is quiet meanwhile");
    a.pass(5_000);
    assert_eq!(a.sounds(), (false, false));
    let row = YtmRow {
        kind: RowKind::Song,
        id: "abcdefghijk".into(),
        title: "GREY".into(),
        subtitle: String::new(),
        artist: "A".into(),
        album: String::new(),
        album_id: String::new(),
        artist_id: String::new(),
        thumb: String::new(),
        duration_ms: 200_000,
        video_type: String::new(),
    };
    a.player.looked_up(ticket, Found::Song(Box::new(row)));
    a.pass(20_000);
    a.only_phone("ytm:abcdefghijk");
    // one that is started from outside ends the list
    a.cast("X");
    a.pass(1_500);
    a.only_spotify("X");
    a.pass(20_000);
    a.only_spotify("X");
}

/// A song handed over from another Siren starts as a play of this app.
#[test]
fn a_song_handed_over_starts_once() {
    let a = App::new();
    a.play(file(7));
    a.pass(30_000);
    a.player
        .run(|b| b.play_uris(vec!["spotify:track:S".into()], 0, 0, true));
    a.pass(3_000);
    a.only_spotify("S");
    assert_eq!(a.sent(), ["PUT /me/player/play?device_id=PHONE"]);
}
