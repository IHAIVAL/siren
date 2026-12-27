//! Spotify's player (siren-play's spotify.rs). Kotlin has the page it plays in and the Web API's requests, and says what
//! came of them.

use crate::play::{Setting, StateStore};
use siren_play as play;
use siren_play::Settings;
use siren_play::spotify::{self, *};
use siren_play::state::{Repeat, Track};
use std::sync::Arc;

#[uniffi::remote(Record)]
pub struct Device {
    pub id: String,
    pub name: String,
    pub kind: String,
    pub active: bool,
    pub restricted: bool,
    pub volume: i32,
}

#[uniffi::remote(Record)]
pub struct Heard {
    pub track: Option<Track>,
    pub playing: bool,
    pub position_ms: i64,
    pub shuffle: bool,
    pub repeat: Repeat,
    pub context_uri: Option<String>,
    pub device: Option<Device>,
}

#[uniffi::remote(Record)]
pub struct PageState {
    pub paused: bool,
    pub position_ms: i64,
    pub duration_ms: i64,
    pub track_id: String,
    pub track_uri: String,
    pub track: Option<Track>,
    pub shuffle: bool,
    pub repeat_mode: i32,
    pub context_uri: String,
}

#[uniffi::remote(Record)]
pub struct Page {
    pub ready: bool,
    pub id: Option<String>,
    pub failed: bool,
    pub running: bool,
}

#[uniffi::remote(Record)]
pub struct Refusal {
    pub code: i32,
    pub message: String,
    pub reason: String,
    pub broken: bool,
}

#[uniffi::remote(Record)]
pub struct Problem {
    pub code: i32,
    pub detail: String,
    pub message: String,
    pub reason: String,
}

#[uniffi::remote(Record)]
pub struct Session {
    pub live: bool,
    pub title: Option<String>,
    pub playing: bool,
    pub position_ms: i64,
}

#[uniffi::remote(Enum)]
pub enum Press {
    Play,
    Pause,
    Next,
    Previous,
    Seek(i64),
    Shuffle(bool),
    Repeat(Repeat),
    Volume(i32),
}

#[uniffi::remote(Enum)]
pub enum OwnerTook {
    Took,
    NoOwner,
    Unreachable,
}

/// What another Siren of the user's says of its own Spotify player, which has the account's playback.
#[uniffi::remote(Record)]
pub struct OwnerWord {
    pub siren: String,
    pub song: String,
    pub title: String,
    pub duration_ms: i64,
    pub playing: bool,
    pub position_ms: i64,
    pub shuffle: bool,
    pub repeat: Repeat,
    pub volume: i32,
    pub good_ms: i64,
}

/// An answer of `/me/player`; null inside: nothing plays anywhere.
#[derive(uniffi::Record)]
pub struct PlayerAnswer {
    pub v: Option<Heard>,
}

/// What Spotify's player asks of the phone. Nothing here may throw.
#[uniffi::export(with_foreign)]
pub trait SpotifyShell: Send + Sync {
    fn text(&self, name: String) -> Option<String>;
    fn flag(&self, name: String, or: bool) -> bool;
    fn number(&self, name: String, or: i32) -> i32;
    fn long(&self, name: String, or: i64) -> i64;
    fn keep(&self, settings: Vec<Setting>);

    /// Monotonic (ms).
    fn clock(&self) -> i64;
    /// Calls [`SpotifyPlayer::run`] with `token` off the main thread.
    fn work(&self, token: u64);
    /// Calls it in `ms`.
    fn later(&self, ms: i64, token: u64);

    /// `GET /me/player`; null: no answer.
    fn player(&self, episodes: bool) -> Option<PlayerAnswer>;
    /// `GET /me/player/devices`; empty without an answer.
    fn devices(&self) -> Vec<Device>;
    /// null: Spotify took it.
    fn send(&self, method: String, path: String, body: Option<String>) -> Option<Refusal>;

    fn page(&self) -> Page;
    fn page_error(&self) -> String;
    /// This app's own Connect name, "" before its page is made.
    fn own_name(&self) -> String;
    fn page_toggle(&self, was: bool, fade: i32);
    fn page_next(&self);
    fn page_previous(&self);
    fn page_seek(&self, ms: i64);
    /// The player takes its shuffle, its repeat or its volume itself; false: Spotify is to be asked.
    /// [`SpotifyPlayer::option_refused`] when it did not do it after all.
    fn page_shuffle(&self, on: bool) -> bool;
    fn page_repeat(&self, mode: Repeat) -> bool;
    fn page_volume(&self, pct: i32) -> bool;
    /// Lets the song `id` go and then calls [`SpotifyPlayer::run`] with `token`.
    fn page_switch(&self, playing: bool, id: String, token: u64);
    fn page_fade(&self, to: f32, ms: i32, tag: String);
    fn page_full_level(&self);
    fn page_wake(&self);
    fn page_restart(&self);
    fn page_ask(&self);

    fn session(&self) -> Session;
    fn session_press(&self, what: Press) -> bool;
    /// `on` plays, not this app's own player: where it is another Siren's of the user's, that Siren is to press `what`.
    fn owner_press(&self, on: Device, what: Press) -> OwnerTook;
    /// What that Siren says of it; null: it is none's, or it is not heard now ([`crate::link::SirenLink::says`]).
    fn owner_says(&self, on: Device) -> Option<OwnerWord>;

    fn say(&self, p: Problem);
    /// Spotify refused the transfer asked with this ticket.
    fn refused(&self, ticket: u64);
    /// A line for the self-test.
    fn log(&self, line: String);
    /// A line for the CI run.
    fn note(&self, line: String);
    /// An answer of `/me/player` and what was done with it, for the self-test.
    fn trace(&self, who: String, playing: Option<bool>, position_ms: Option<i64>, outcome: String);
}

struct Phone(Arc<dyn SpotifyShell>);

impl Settings for Phone {
    fn text(&self, name: &str) -> Option<String> {
        self.0.text(name.into())
    }
    fn flag(&self, name: &str, or: bool) -> bool {
        self.0.flag(name.into(), or)
    }
    fn int(&self, name: &str, or: i32) -> i32 {
        self.0.number(name.into(), or)
    }
    fn long(&self, name: &str, or: i64) -> i64 {
        self.0.long(name.into(), or)
    }
    fn keep(&self, settings: Vec<play::Setting>) {
        self.0.keep(settings.into_iter().map(Setting::from).collect());
    }
}

impl spotify::SpotifyShell for Phone {
    fn clock(&self) -> i64 {
        self.0.clock()
    }
    fn work(&self, token: u64) {
        self.0.work(token);
    }
    fn later(&self, ms: i64, token: u64) {
        self.0.later(ms, token);
    }
    fn player(&self, episodes: bool) -> Option<Option<Heard>> {
        self.0.player(episodes).map(|a| a.v)
    }
    fn devices(&self) -> Vec<Device> {
        self.0.devices()
    }
    fn send(&self, method: &str, path: &str, body: Option<&str>) -> Option<Refusal> {
        self.0.send(method.into(), path.into(), body.map(str::to_owned))
    }
    fn page(&self) -> Page {
        self.0.page()
    }
    fn page_error(&self) -> String {
        self.0.page_error()
    }
    fn own_name(&self) -> String {
        self.0.own_name()
    }
    fn page_toggle(&self, was: bool, fade: i32) {
        self.0.page_toggle(was, fade);
    }
    fn page_next(&self) {
        self.0.page_next();
    }
    fn page_previous(&self) {
        self.0.page_previous();
    }
    fn page_seek(&self, ms: i64) {
        self.0.page_seek(ms);
    }
    fn page_shuffle(&self, on: bool) -> bool {
        self.0.page_shuffle(on)
    }
    fn page_repeat(&self, r: Repeat) -> bool {
        self.0.page_repeat(r)
    }
    fn page_volume(&self, pct: i32) -> bool {
        self.0.page_volume(pct)
    }
    fn page_switch(&self, playing: bool, id: &str, token: u64) {
        self.0.page_switch(playing, id.into(), token);
    }
    fn page_fade(&self, to: f32, ms: i32, tag: &str) {
        self.0.page_fade(to, ms, tag.into());
    }
    fn page_full_level(&self) {
        self.0.page_full_level();
    }
    fn page_wake(&self) {
        self.0.page_wake();
    }
    fn page_restart(&self) {
        self.0.page_restart();
    }
    fn page_ask(&self) {
        self.0.page_ask();
    }
    fn session(&self) -> Session {
        self.0.session()
    }
    fn session_press(&self, what: Press) -> bool {
        self.0.session_press(what)
    }
    fn owner_press(&self, on: &Device, what: Press) -> OwnerTook {
        self.0.owner_press(on.clone(), what)
    }
    fn owner_says(&self, on: &Device) -> Option<OwnerWord> {
        self.0.owner_says(on.clone())
    }
    fn say(&self, p: Problem) {
        self.0.say(p);
    }
    fn refused(&self, ticket: u64) {
        self.0.refused(ticket);
    }
    fn log(&self, line: String) {
        self.0.log(line);
    }
    fn note(&self, line: String) {
        self.0.note(line);
    }
    fn trace(&self, who: String, playing: Option<bool>, position_ms: Option<i64>, outcome: &str) {
        self.0.trace(who, playing, position_ms, outcome.into());
    }
}

#[derive(uniffi::Object)]
pub struct SpotifyPlayer(Arc<Spotify>);

impl SpotifyPlayer {
    pub(crate) fn player(&self) -> Arc<Spotify> {
        self.0.clone()
    }
}

#[uniffi::export]
impl SpotifyPlayer {
    /// `in_app_name`: the in-app player's name in the state.
    #[uniffi::constructor]
    pub fn new(shell: Arc<dyn SpotifyShell>, store: Arc<StateStore>, in_app_name: String) -> Self {
        Self(Spotify::new(Arc::new(Phone(shell)), store.state(), in_app_name))
    }

    pub fn run(&self, token: u64) {
        self.0.run(token);
    }

    // ---- what may be asked

    pub fn reported(&self) -> Option<Device> {
        self.0.reported()
    }
    pub fn remote_volume(&self) -> i32 {
        self.0.remote_volume()
    }
    pub fn last_recovery(&self) -> String {
        self.0.last_recovery().into()
    }
    pub fn yielded(&self) -> bool {
        self.0.yielded()
    }
    pub fn sent_away(&self) -> bool {
        self.0.sent_away()
    }
    pub fn set_sent_away(&self, on: bool) {
        self.0.set_sent_away(on);
    }
    pub fn heard_from(&self) -> i64 {
        self.0.heard_from()
    }
    pub fn heard_ms(&self, id: String) -> i64 {
        self.0.heard_ms(&id)
    }
    pub fn quiet_errors(&self) -> bool {
        self.0.quiet_errors()
    }
    pub fn in_app_active(&self) -> bool {
        self.0.in_app_active()
    }
    pub fn poll_ms(&self) -> i64 {
        self.0.poll_ms()
    }
    pub fn away_poll_ms(&self) -> i64 {
        self.0.away_poll_ms()
    }
    pub fn plays_here(&self, id: String, since: i64) -> bool {
        self.0.plays_here(&id, since)
    }

    // ---- what comes in

    pub fn refresh(&self, force: bool) {
        self.0.refresh(force);
    }
    /// What is shown is to be right: as another Siren says of its player, else by asking Spotify.
    pub fn look(&self, force: bool) {
        self.0.look(force);
    }
    /// Another Siren said something of itself.
    pub fn owner_spoke(&self) {
        self.0.owner_spoke();
    }
    /// The own player did not take the shuffle (else the repeat) it was asked for.
    pub fn option_refused(&self, shuffle: bool) {
        self.0.option_refused(shuffle);
    }
    /// An answer of `/me/player` asked for at `asked_at`.
    pub fn answer(&self, a: Option<Heard>, asked_at: i64) {
        self.0.answer(a, asked_at);
    }
    pub fn foreground(&self) {
        self.0.foreground();
    }
    pub fn shown(&self) {
        self.0.shown();
    }
    pub fn page_state(&self, s: PageState) {
        self.0.page_state(s);
    }
    pub fn page_lost(&self) {
        self.0.page_lost();
    }
    pub fn page_ready(&self, id: String) {
        self.0.page_ready(id);
    }
    pub fn session_changed(&self, song: bool) {
        self.0.session_changed(song);
    }
    pub fn device_list(&self, all: Vec<Device>) {
        self.0.device_list(all);
    }
    pub fn end_fade_tick(&self) {
        self.0.end_fade_tick();
    }

    // ---- the buttons

    pub fn toggle(&self) {
        self.0.toggle();
    }
    pub fn pause_here(&self) {
        self.0.pause_here();
    }
    pub fn next(&self) {
        self.0.next();
    }
    pub fn previous(&self) {
        self.0.previous();
    }
    pub fn seek(&self, ms: i64) {
        self.0.seek(ms);
    }
    pub fn toggle_shuffle(&self) {
        self.0.toggle_shuffle();
    }
    pub fn cycle_repeat(&self) -> Repeat {
        self.0.cycle_repeat()
    }
    pub fn set_remote_volume(&self, pct: i32, done: bool) {
        self.0.set_remote_volume(pct, done);
    }
    pub fn yield_to_other(&self) {
        self.0.yield_to_other();
    }
    pub fn pause_own(&self) {
        self.0.pause_own();
    }
    pub fn relist(&self) -> bool {
        self.0.relist()
    }
    pub fn ask_state(&self) {
        self.0.ask_state();
    }
    pub fn retry_refused_seek(&self) -> bool {
        self.0.retry_refused_seek()
    }
    pub fn play_context(
        &self,
        context: String,
        offset: Option<String>,
        uris: Vec<String>,
        index: i32,
        position_ms: i64,
        here: bool,
    ) {
        self.0.play_context(&context, offset, uris, index, position_ms, here);
    }
    pub fn play_uris(&self, uris: Vec<String>, index: i32, position_ms: i64, here: bool) {
        self.0.play_uris(uris, index, position_ms, here);
    }
    pub fn play_next_here(&self) {
        self.0.play_next_here();
    }
    pub fn take_here(&self, play: bool) {
        self.0.take_here(play);
    }
    /// `refused`: a ticket [`SpotifyShell::refused`] is called with instead of a note.
    pub fn transfer(&self, d: Device, play: bool, refused: Option<u64>) {
        self.0.transfer(d, play, refused);
    }
}

/// The device a command goes to; `own`: the in-app player's id when it can be played on.
#[uniffi::export]
pub fn spotify_target(
    reported: Option<Device>,
    own: Option<String>,
    playing: bool,
    own_name: String,
) -> Option<String> {
    target(reported.as_ref(), own.as_deref(), playing, &own_name)
}
