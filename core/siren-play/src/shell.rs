//! What the brain asks of the device it runs on. Called with the brain busy: what comes back into it from inside such a
//! call waits until the brain is done ([`crate::Player`]).

use crate::song::PhoneSong;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Curve {
    Smooth,
    CrossIn,
    CrossOut,
}

/// A song being played, as it is this moment.
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq)]
pub struct Look {
    pub playing: bool,
    pub position_ms: i64,
    /// 0 before it is known.
    pub duration_ms: i64,
}

/// A setting to be kept. The names and kinds are those of the installed app.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Setting {
    Text(&'static str, Option<String>),
    Flag(&'static str, bool),
    Int(&'static str, i32),
    Long(&'static str, i64),
}

/// The app's settings.
pub trait Settings: Send + Sync {
    fn text(&self, name: &str) -> Option<String>;
    fn flag(&self, name: &str, or: bool) -> bool;
    fn int(&self, name: &str, or: i32) -> i32;
    fn long(&self, name: &str, or: i64) -> i64;
    fn keep(&self, settings: Vec<Setting>);
}

/// How long the fades of a pause and a resume take.
pub(crate) const PAUSE_FADE_MS: i32 = 280;
const CROSSFADE_MAX_S: i32 = 12;

/// 0: off.
pub(crate) fn crossfade_ms<S: Settings + ?Sized>(s: &S) -> i32 {
    s.int("crossfade_s", 0).clamp(0, CROSSFADE_MAX_S) * 1000
}

/// 0: a pause is at once.
pub(crate) fn pause_fade_ms<S: Settings + ?Sized>(s: &S) -> i32 {
    if s.flag("fade_pause", false) { PAUSE_FADE_MS } else { 0 }
}

pub trait Shell: Settings {
    /// Monotonic (ms).
    fn clock(&self) -> i64;
    /// Calls [`crate::Player::due`] with `token` in `ms`.
    fn later(&self, ms: i64, token: u64);
    /// The numbers that shuffle `n` things: below n, below n - 1 … below 2.
    fn draws(&self, n: usize) -> Vec<usize>;

    // ---- this device's own player: songs opened, each under a number of its own

    /// False: it can't be opened.
    fn open(&self, voice: u64, song: &PhoneSong) -> bool;
    /// Gets it ready at `seek_to`; it answers with [`crate::Player::prepared`], `completed`, `failed`.
    fn prepare(&self, voice: u64, seek_to: i64, play: bool);
    fn start(&self, voice: u64);
    fn pause(&self, voice: u64);
    fn seek(&self, voice: u64, ms: i64);
    /// The app's own level (0..1) over the gains of the song at `uri`.
    fn level(&self, voice: u64, uri: &str, level: f32);
    fn fade(&self, voice: u64, curve: Curve, from: Option<f32>, to: f32, ms: i32);
    /// `next` starts the moment this one ends; None: nothing does. False: refused.
    fn follow(&self, voice: u64, next: Option<u64>) -> bool;
    fn release(&self, voice: u64);
    fn look(&self, voice: u64) -> Look;
    fn request_focus(&self) -> bool;
    fn abandon_focus(&self);
    /// Reads the gains a song's file asks for, when they are used; `now`: [`crate::Player::apply`] once they are there.
    fn read_gains(&self, uri: &str, now: bool);
    /// Reads the song's codec: [`crate::Player::quality`].
    fn read_quality(&self, song: &PhoneSong);
    /// The address of a stream that broke is not used again.
    fn forget_stream(&self, video_id: &str);

    // ---- the songs

    /// False for a music server's song that can't be had now.
    fn playable(&self, song: &PhoneSong) -> bool;
    /// How many songs are on the device, and the ones that can be played now.
    fn library_size(&self) -> usize;
    fn library(&self) -> Vec<PhoneSong>;
    /// The files with these numbers and keys, those that are there.
    fn find(&self, files: Vec<i64>, net: Vec<String>) -> Vec<PhoneSong>;
    /// YouTube Music's songs after `seed`, or its page `cont`: [`crate::Player::radio`] with `ticket`.
    fn ask_radio(&self, seed: &PhoneSong, cont: Option<String>, ticket: u64);
    fn has_radio(&self) -> bool;

    // ---- the rest of the app

    /// This device's player is about to sound: the other one lets go.
    fn take_over(&self);
    fn say_failed(&self);
    /// A stream broke twice at the same place: it is held there.
    fn say_held(&self);
    /// `song` can't be had where it is: a music server's, or another device's.
    fn say_unreachable(&self, song: Option<&PhoneSong>);
    /// The song playing and the one after it, as soon as they are known; `later`: the songs further on whose bytes come from
    /// elsewhere ([`PhoneSong::net`]).
    fn ahead(&self, now: &PhoneSong, next: Option<&PhoneSong>, later: Vec<String>);
    fn art_changed(&self, song: &PhoneSong);
    /// The sleep timer waits for the end of this song.
    fn holds_next(&self) -> bool;
    /// Another queue plays its songs through this player one by one.
    fn foreign(&self) -> bool;

    // ---- asked with the brain at rest: these may do anything with it

    /// The sleep timer waited for this end: true once, and it is over.
    fn end_of_song(&self) -> bool;
    /// Another queue takes the end of its song.
    fn ended(&self) -> bool;
}
