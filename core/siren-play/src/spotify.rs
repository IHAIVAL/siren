//! Spotify's player (Kotlin's SpotifyPlayback): this device's in-app player is driven directly when it plays; any other
//! device through the Web API. The rules:
//!  - playback never moves to another device unless the user picks one ([`Spotify::transfer`]); a command names the device
//!    Spotify reports playing, never this app's own while the session is elsewhere;
//!  - the in-app player takes a session only when there is none anywhere ([`Spotify::page_ready`]);
//!  - `/me/player` is asked at most every 4 s, answers older than the last command are dropped, and right after ⏭/⏮ on
//!    another device an answer still naming the song left is ignored for a moment, right after ⏯ or a seek there one that
//!    still says what was before it;
//!  - where the device playing is another Siren of the user's in reach, that Siren says over the link what it plays and is told
//!    the buttons ([`SpotifyShell::owner_says`], [`SpotifyShell::owner_press`]): Spotify is asked only for a song's name and
//!    cover, once a song, and for everything again as soon as the link is quiet;
//!  - while another source plays, a song started here from another device takes the player over ([`Spotify::outside`]);
//!  - the user's repeat is put back when Spotify drops it, at most twice a play; under repeat-one the in-app player's song
//!    plays again at its end whatever Spotify's own repeat says ([`Spotify::repeat_one_net`]).
//!
//! Its requests run on another thread than its buttons. What it knows ([`Vars`]) is locked only to look or to write,
//! never while the shell or the state is asked: each of them may call back.

use crate::shell::{PAUSE_FADE_MS, Setting, Settings, crossfade_ms, pause_fade_ms};
use crate::state::{Output, OutputKind, Place, PlaceKind, Playback, Repeat, State, Track};
use crate::store::Store;
use siren_text::json::{Object, Value};
use siren_text::web;
use std::collections::HashMap;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering::*};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};

const REFRESH_MIN_MS: i64 = 4_000;
/// After ⏭/⏮ on another device: how long an answer naming the song left is ignored, and when it is asked.
const SKIP_GUARD_MS: i64 = 4_000;
const SKIP_CHECK_MS: i64 = 1_500;
/// After ⏯ or a seek on another device: how long an answer that does not show it yet is ignored, when it is asked, how
/// often again, and how far the song may be from the bar.
const THERE_GUARD_MS: i64 = 4_000;
const THERE_CHECK_MS: i64 = 1_200;
const THERE_RECHECKS: u32 = 2;
const THERE_NEAR_MS: i64 = 2_500;
/// How long the in-app player is waited for, looked at this often.
const READY_WAIT_MS: i64 = 8_000;
const READY_LOOK_MS: i64 = 250;
/// A play the in-app player took that has not started sounding by then is said.
const SOUND_WAIT_MS: i64 = 6_000;
/// After a transfer to the in-app player made anew, the play is sent again this much later.
const RETRY_AFTER_TRANSFER_MS: i64 = 350;
/// A command to the in-app player with no state back by then: playback may have left it without a word.
const STATE_WAIT_MS: i64 = 1_500;
/// Answers naming another device than the one picked are ignored this long (a resting PC takes its time).
const TRANSFER_CONFIRM_MS: i64 = 15_000;
/// After a playing transfer found "not playing" there yet, it is asked again.
const WAKE_CHECKS_MS: [i64; 3] = [2_000, 5_000, 10_000];
/// A transfer said to have failed is looked for once more.
const TRANSFER_LATE_MS: i64 = 30_000;
/// `/me/player` while a song plays elsewhere: just after its end, never further apart than this.
const POLL_MAX_MS: i64 = 90_000;
const POLL_END_MARGIN_MS: i64 = 1_500;
const POLL_SESSION_MS: i64 = 180_000;
const LOOK_MIN_MS: i64 = 1_000;
/// Coming on screen asks nothing while the in-app player plays and said something this recently.
const FOREGROUND_FRESH_MS: i64 = 5 * 60_000;
/// While the in-app player plays and said something this recently, what `/me/player` says of it is not taken.
const OWN_FRESH_MS: i64 = 10_000;
/// The in-app player registering uses an answer this recent.
const ANSWER_REUSE_MS: i64 = 15_000;
/// A reported place this close to the player's own clock keeps the clock.
const SMOOTH_MS: i64 = 1_200;
/// A longer wait than this is not the way there and back.
const TRIP_MAX_MS: i64 = 3_000;
/// A new play for another device trusts an answer this recent, and is looked for there this long after.
const REMOTE_FRESH_MS: i64 = 10_000;
const REMOTE_CHECK_MS: i64 = 1_500;
const REMOTE_LAST_CHECK_MS: i64 = 4_000;
const SESSION_SKIP_CHECK_MS: i64 = 2_500;
/// The crossfade's check while the in-app player plays.
const TICK_MS: i64 = 250;
/// A pause of the in-app player this long after any command is nobody's here.
const OWN_PAUSE_MS: i64 = 3_000;
const HERE_NEXT_MS: i64 = 10_000;
/// A play of the app's own not heard yet may still start this long after it was asked.
const OWN_START_MS: i64 = 20_000;
/// A song that seems to have been started here from another device is looked at again: it must move on.
const OUTSIDE_LOOK_MS: i64 = 700;
const OUTSIDE_LOOKS: i32 = 10;
/// A refused seek this recent is sent again, this much later.
const SEEK_RETRY_WINDOW_MS: i64 = 3_000;
const SEEK_RETRY_MS: i64 = 1_000;
/// The volume bar's requests while it is dragged, at most this often.
const VOLUME_SEND_MS: i64 = 500;
/// The same where another Siren is told over the link, which costs no request; and how long its own word of its volume is
/// not taken after that: it may be of a moment ago.
const VOLUME_TELL_MS: i64 = 150;
const VOLUME_ECHO_MS: i64 = 1_500;
/// The song another Siren says it plays is asked for this long after it said so, Spotify's server hearing of it later than
/// the link, and again after each answer that names another one. After the last of them what Spotify says is shown.
const NAME_ASK_MS: i64 = 1_200;
const NAME_ASKS_MS: [i64; 2] = [1_500, 4_000];
/// Two ids of one recording: their lengths differ by no more.
const SAME_LENGTH_MS: i64 = 500;
const RELIST_MS: i64 = 20_000;
/// Repeat-one: this close to the song's end by the clock it is over.
const STOPPED_END_MS: i64 = 3_500;
const LEFT_END_MS: i64 = 4_000;
/// The in-app player speaks only when something changes, so it is asked where the song is this long before its end, and
/// once more this long after it when it said nothing of it.
const END_ASK_MS: i64 = 5_000;
const END_LATE_MS: i64 = 2_000;
/// The song started again must play by then, else it is asked for once more: its own player only had to go on, or Spotify
/// was asked for it. Asked where it is this long before.
const AGAIN_HERE_MS: i64 = 1_500;
const AGAIN_PLAY_MS: i64 = 4_000;
const AGAIN_ASK_MS: i64 = 300;
/// Spotify's autoplay this soon after that is still what followed the song's end.
const AGAIN_LATE_MS: i64 = 2_000;
/// The player's errors after [`Spotify::pause_own`] are not said this long.
const QUIET_MS: i64 = 4_000;
const NEVER: i64 = i64::MIN / 2;

/// [`Problem::code`]: Spotify took the play, the in-app player never started.
pub const NO_SOUND: i32 = -2;
/// The other device that was playing is gone (its name in `detail`).
pub const REMOTE_GONE: i32 = -3;
/// Playback could not be moved to the device picked (its name in `detail`).
pub const TRANSFER_FAILED: i32 = -4;
/// Not a failure: the in-app player is being started again.
pub const STARTING: i32 = -5;

/// A Spotify Connect device; `volume` 0 to 100, -1 where it has none.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Device {
    pub id: String,
    pub name: String,
    /// Its kind as Spotify names it ("Speaker").
    pub kind: String,
    pub active: bool,
    pub restricted: bool,
    pub volume: i32,
}

/// What Spotify says is playing.
#[derive(Debug, Clone, PartialEq)]
pub struct Heard {
    pub track: Option<Track>,
    pub playing: bool,
    pub position_ms: i64,
    pub shuffle: bool,
    pub repeat: Repeat,
    pub context_uri: Option<String>,
    pub device: Option<Device>,
}

/// A state of the in-app player's page.
#[derive(Debug, Clone, PartialEq)]
pub struct PageState {
    pub paused: bool,
    pub position_ms: i64,
    pub duration_ms: i64,
    /// "" where it names no song.
    pub track_id: String,
    pub track_uri: String,
    pub track: Option<Track>,
    pub shuffle: bool,
    /// 0 off, 1 all, 2 one.
    pub repeat_mode: i32,
    pub context_uri: String,
}

/// The in-app player's page as it is now.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Page {
    pub ready: bool,
    /// Its Connect id, once Spotify gave it one.
    pub id: Option<String>,
    /// It can't be had at all.
    pub failed: bool,
    /// The page exists (it may not be ready yet).
    pub running: bool,
}

impl Page {
    /// Its id when it can be played on.
    fn here(self) -> Option<String> {
        self.id.filter(|_| self.ready)
    }
}

/// Spotify did not take a request. `code`: its answer's; `broken`: there was no answer (`reason` says what broke).
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Refusal {
    pub code: i32,
    pub message: String,
    pub reason: String,
    pub broken: bool,
}

/// What the user pressed went nowhere. `code`: Spotify's answer, 0: no device could take it, below: the constants above.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Problem {
    pub code: i32,
    pub detail: String,
    pub message: String,
    pub reason: String,
}

impl Problem {
    fn of(code: i32) -> Self {
        Self {
            code,
            ..Self::default()
        }
    }

    fn on(code: i32, detail: impl Into<String>) -> Self {
        Self {
            code,
            detail: detail.into(),
            ..Self::default()
        }
    }
}

impl From<Refusal> for Problem {
    fn from(r: Refusal) -> Self {
        Self {
            code: r.code,
            detail: r.reason,
            message: r.message,
            reason: String::new(),
        }
    }
}

/// The Spotify app's own media session (none in the app since 12-05; kept as the seam its tests use).
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Session {
    pub live: bool,
    pub title: Option<String>,
    pub playing: bool,
    /// -1: not known.
    pub position_ms: i64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Press {
    Play,
    Pause,
    Next,
    Previous,
    Seek(i64),
    /// On or off: only another Siren is told ([`SpotifyShell::owner_press`]).
    Shuffle(bool),
    Repeat(Repeat),
    /// 0 to 100, of its Spotify player: only another Siren is told.
    Volume(i32),
}

impl Press {
    /// For the log.
    fn word(self) -> &'static str {
        match self {
            Self::Play | Self::Pause => "toggle",
            Self::Next => "next",
            Self::Previous => "prev",
            Self::Seek(_) => "seek",
            Self::Shuffle(_) => "shuffle",
            Self::Repeat(_) => "repeat",
            Self::Volume(_) => "volume",
        }
    }
}

/// What came of a button for a device that may be another Siren's own player.
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq)]
pub enum OwnerTook {
    /// That Siren was told over the link, and presses it itself.
    Took,
    /// It is no Siren's.
    #[default]
    NoOwner,
    /// It is a Siren's that is not in reach.
    Unreachable,
}

/// What another Siren of the user's said over the link of its own Spotify player, on which the account's playback is.
#[derive(Debug, Clone, PartialEq)]
pub struct OwnerWord {
    /// That Siren's id in the group.
    pub siren: String,
    /// The song as its player names it, which may be by another id than Spotify's server does here ("spotify:…").
    pub song: String,
    pub title: String,
    pub duration_ms: i64,
    pub playing: bool,
    /// Where it is now.
    pub position_ms: i64,
    pub shuffle: bool,
    pub repeat: Repeat,
    /// Of its player, 0 to 100; -1: not known.
    pub volume: i32,
    /// How long this counts yet, if nothing more is heard of that Siren.
    pub good_ms: i64,
}

impl OwnerWord {
    /// Whether it is `t`, by its id or as another edition's id of it.
    fn is(&self, t: &Track) -> bool {
        let alike = |a: &str, b: &str| !a.trim().is_empty() && a.trim().to_lowercase() == b.trim().to_lowercase();
        self.song == t.id
            || alike(&self.title, &t.title)
            || (self.duration_ms > 0 && (self.duration_ms - t.duration_ms).abs() <= SAME_LENGTH_MS)
    }
}

pub trait SpotifyShell: Settings {
    /// Monotonic (ms).
    fn clock(&self) -> i64;
    /// Calls [`Spotify::run`] with `token` off the main thread, where the requests below may wait.
    fn work(&self, token: u64);
    /// Calls it in `ms`.
    fn later(&self, ms: i64, token: u64);

    // ---- the Web API (off the main thread)

    /// `GET /me/player`, `episodes`: episodes too. None: no answer; Some(None): nothing plays anywhere.
    fn player(&self, episodes: bool) -> Option<Option<Heard>>;
    /// `GET /me/player/devices`; empty when there is no answer.
    fn devices(&self) -> Vec<Device>;
    /// None: Spotify took it.
    fn send(&self, method: &str, path: &str, body: Option<&str>) -> Option<Refusal>;

    // ---- the in-app player

    fn page(&self) -> Page;
    fn page_error(&self) -> String;
    /// This app's own Connect name, "" before its page is made.
    fn own_name(&self) -> String;
    /// Pauses when it `was` playing, else plays, over `fade` ms.
    fn page_toggle(&self, was: bool, fade: i32);
    fn page_next(&self);
    fn page_previous(&self);
    fn page_seek(&self, ms: i64);
    /// The player itself takes its shuffle, its repeat or its volume; false: it can't, and Spotify is to be asked. One it took
    /// and then refuses comes back as [`Spotify::option_refused`].
    fn page_shuffle(&self, on: bool) -> bool;
    fn page_repeat(&self, r: Repeat) -> bool;
    fn page_volume(&self, pct: i32) -> bool;
    /// Lets the song `id` go (`playing`: it plays here) and then calls [`Spotify::run`] with `token`.
    fn page_switch(&self, playing: bool, id: &str, token: u64);
    /// Its level goes to `to` in `ms`; `tag`: what for.
    fn page_fade(&self, to: f32, ms: i32, tag: &str);
    fn page_full_level(&self);
    /// The user wants sound: started if it isn't running or has failed.
    fn page_wake(&self);
    /// Made anew: Spotify no longer knows its id.
    fn page_restart(&self);
    fn page_ask(&self);

    fn session(&self) -> Session;
    /// False: the session didn't take it.
    fn session_press(&self, what: Press) -> bool;
    /// `on` plays, not this device's own player: where it is another Siren's of the user's, that Siren presses `what`.
    fn owner_press(&self, on: &Device, what: Press) -> OwnerTook;
    /// What the Siren whose own player `on` is said of it over the link. None: it is none's, or nothing was heard of that
    /// Siren for a while, or it plays nothing on that player.
    fn owner_says(&self, on: &Device) -> Option<OwnerWord>;

    // ---- the rest of the app

    fn say(&self, p: Problem);
    /// Spotify refused the transfer asked with this ticket.
    fn refused(&self, ticket: u64);
    /// A line for the self-test: transfers, answers, notes.
    fn log(&self, line: String);
    /// A line for the CI run.
    fn note(&self, line: String);
    /// An answer of `/me/player` and what was done with it.
    fn trace(&self, who: String, playing: Option<bool>, position_ms: Option<i64>, outcome: &str);
}

/// A device's kind and the first letters of its id: never its name, which carries its owner's.
fn unnamed(d: &Device) -> String {
    let kind = if d.kind.is_empty() { "?" } else { &d.kind };
    format!("{kind}/{}", d.id.chars().take(4).collect::<String>())
}

/// A song's id without its source.
fn local(id: &str) -> &str {
    id.split_once(':').map_or("", |(_, l)| l)
}

fn with_device(path: &str, id: Option<&str>) -> String {
    match id {
        None => path.to_owned(),
        Some(id) => format!(
            "{path}{}device_id={}",
            if path.contains('?') { '&' } else { '?' },
            web::encode(id)
        ),
    }
}

/// `path` without the device it names.
fn without_device(path: &str) -> String {
    let mut p = path.to_owned();
    while let Some(i) = p.find("?device_id=").or_else(|| p.find("&device_id=")) {
        let end = p[i + 1..].find('&').map_or(p.len(), |n| i + 1 + n);
        p.replace_range(i..end, "");
    }
    p
}

/// Siren's own in-app players: "Siren", "Siren Next (Galaxy Z Fold6)".
pub fn is_siren_name(name: &str) -> bool {
    name.trim().get(..5).is_some_and(|n| n.eq_ignore_ascii_case("siren"))
}

/// The other Siren app on this same phone (the release beside the test build): the names' phones are the same.
pub fn is_sibling(id: &str, name: &str, own_id: Option<&str>, own_name: &str) -> bool {
    fn phone(n: &str) -> &str {
        let n = n.trim().split_once('(').map_or("", |(_, r)| r);
        n.rsplit_once(')').map_or(n, |(l, _)| l).trim()
    }
    !own_name.is_empty()
        && own_id != Some(id)
        && is_siren_name(name)
        && is_siren_name(own_name)
        && !phone(name).is_empty()
        && phone(name) == phone(own_name)
}

/// Where a command goes: the device Spotify reports, unless that is this phone's other Siren app and nothing plays; the
/// in-app player (`own`) then, and when none is known.
pub fn target(reported: Option<&Device>, own: Option<&str>, playing: bool, own_name: &str) -> Option<String> {
    match (reported, own) {
        (None, own) => own.map(str::to_owned),
        (Some(r), Some(own)) if !playing && is_sibling(&r.id, &r.name, Some(own), own_name) => Some(own.to_owned()),
        (Some(r), _) => Some(r.id.clone()),
    }
}

/// Where a Spotify context plays from.
pub fn place_of(uri: Option<&str>) -> Place {
    let kind = match uri {
        None => PlaceKind::None,
        Some(u) if u.starts_with("spotify:album:") => PlaceKind::Album,
        Some(u) if u.starts_with("spotify:playlist:") || u.contains(":collection") => PlaceKind::Playlist,
        Some(u) if u.starts_with("spotify:artist:") => PlaceKind::Artist,
        Some(_) => PlaceKind::None,
    };
    Place {
        kind,
        uri: uri.map(str::to_owned),
        ..Place::none()
    }
}

fn output_of(d: Option<&Device>, own: Option<&str>) -> Output {
    match d {
        Some(d) if own != Some(&d.id) => Output {
            id: d.id.clone(),
            name: d.name.clone(),
            kind: OutputKind::Connect,
            form: d.kind.clone(),
        },
        _ => Output::this_phone(),
    }
}

fn is_playable_uri(u: &str) -> bool {
    u.starts_with("spotify:track:") || u.starts_with("spotify:episode:")
}

fn uri_body(uris: &[String], index: i32, position_ms: i64) -> String {
    let last = i32::try_from(uris.len()).unwrap_or(i32::MAX) - 1;
    written(
        Object::new()
            .put("uris", texts(uris))
            .put("offset", Object::new().put("position", index.clamp(0, last.max(0))))
            .put_if(position_ms > 0, "position_ms", position_ms),
    )
}

fn written(o: Object) -> String {
    Value::from(o).written()
}

fn texts(l: &[String]) -> Value {
    Value::Array(l.iter().map(|s| s.as_str().into()).collect())
}

fn move_body(id: &str, play: bool) -> String {
    written(
        Object::new()
            .put("device_ids", texts(&[id.to_owned()]))
            .put("play", play),
    )
}

/// Spotify's reasons for a state it already has: no failure.
fn already_there(reason: &str) -> bool {
    matches!(reason, "ALREADY_PAUSED" | "NOT_PAUSED" | "ALREADY_PLAYING")
}

impl Playback {
    fn stopped(&mut self, playing: bool, now: i64) {
        self.position_ms = self.position_at(now);
        self.playing = playing;
        self.reported_at_ms = now;
    }

    fn sought(&mut self, ms: i64, now: i64) {
        self.position_ms = ms;
        self.reported_at_ms = now;
        self.seek_mark = self.seek_mark.wrapping_add(1);
    }
}

/// A device the user picked, one of its kind: the same device picked again is another.
type Moving = Arc<Device>;

fn same(a: &Option<Moving>, b: &Moving) -> bool {
    a.as_ref().is_some_and(|a| Arc::ptr_eq(a, b))
}

struct Vars {
    /// The device Spotify last reported playing (None: no session anywhere, or not known yet).
    reported: Option<Device>,
    last_refresh: i64,
    refresh_queued: bool,
    /// When `/me/player` last answered.
    answered_at: i64,
    volume_sent_at: i64,
    /// What the in-app player was asked last of its shuffle and its repeat, until it refused; and that the user did it.
    option_shuffle: Option<(bool, bool)>,
    option_repeat: Option<(Repeat, bool)>,
    /// The other Siren is followed by its own word.
    followed: bool,
    /// The song shown for the one it plays: that device, and the song's id there and here.
    named: Option<(String, String, String)>,
    /// The song it is on that no answer has named yet.
    unnamed: Option<Unnamed>,
    names_asked: u64,
    last_command: i64,
    skip_from: Option<String>,
    /// Checks left after a skip on another device whose answer still names the song left.
    skip_recheck: i32,
    skip_until: i64,
    /// ⏯ or a seek another device has not shown yet.
    awaited: Option<Awaited>,
    /// The number of the check after it that is on its way, and how many there were.
    there_due: Option<u64>,
    there_checks: u64,
    repeat_fix: String,
    repeat_fixes: i32,
    shuffle_fix: String,
    shuffle_fixes: i32,
    /// The songs it was given are the app's queue's: that has the order and goes round itself.
    of_queue: bool,
    /// The song the in-app player last named, the furthest place it reported in it, and since when it names it.
    heard: (String, i64),
    heard_from: i64,
    relist_at: i64,
    /// When the in-app player last said anything, that it plays, and that its song moved on.
    page_at: i64,
    sound_at: i64,
    moved_at: i64,
    last_page: Option<PageState>,
    /// The song it was last heard on while the playback is its own, and when: for the repeat-one net.
    prev_page: Option<(PageState, i64)>,
    /// How often it was asked about the end of that song.
    end_asks: u32,
    again: Option<Again>,
    agains: u64,
    /// The songs of the last play, where Spotify was given them itself.
    songs: Vec<String>,
    /// The last seek on the in-app player: its number, place, and when.
    last_seek: Option<(u64, i64, i64)>,
    seeks: u64,
    play_seq: u64,
    /// The song fading out at its end.
    end_fade: Option<String>,
    ticking: bool,
    /// Another source plays: Spotify's reports are left alone and nothing is asked of it until a play is asked for.
    yielded: bool,
    yielded_at: i64,
    /// The in-app player has been still since, or was not playing: a song it plays now is a new one.
    stilled: bool,
    /// When a late song of the app's own was paused again, until the in-app player says so.
    hushed_at: i64,
    /// The app's own play it has not started yet: when it was asked, and the song and place it was on.
    owed: Option<(i64, String, i64)>,
    suspect: Option<Suspect>,
    quiet_until: i64,
    /// The in-app player has been silent since another Siren got the song, and so often it is asked whether a song it then
    /// says it plays goes on.
    rests: bool,
    rest_looks: i32,
    last_logged: String,
    /// When the user last skipped or started a song, and that the in-app player has not come to it yet.
    last_user_skip: i64,
    user_skips: bool,
    here_until: i64,
    /// The device the user just picked, until Spotify names it.
    transfer_to: Option<Moving>,
    /// The transfer last said to have failed.
    late_transfer: Option<Moving>,
    transfer_until: i64,
    transfer_play: bool,
    /// The device a playing transfer reached that said "not playing" yet.
    waking: Option<Moving>,
    /// This run of the app sent the playback to another device.
    sent_away: bool,
    last_recovery: &'static str,
}

/// What was pressed for another device, until Spotify's answer shows it: the playing song, and that it plays or not.
struct Awaited {
    device: String,
    song: Option<String>,
    playing: bool,
    /// It was sought too: the song is where the bar is.
    sought: bool,
    until: i64,
    /// Checks left after an answer that does not show it.
    rechecks: u32,
}

/// A song only its id is known of, from the Siren that plays it.
struct Unnamed {
    song: String,
    /// The number of the question that is on its way.
    due: Option<u64>,
    /// How many answers named another song.
    wrong: usize,
}

/// What an answer says of [`Awaited`].
enum There {
    /// It shows it, or it is of something else, or was waited for long enough: it is taken.
    Take,
    /// Not there yet. `ask`: it is asked again.
    NotYet { ask: bool },
}

/// A song the in-app player says it plays though another source does and nobody here asked for it.
struct Suspect {
    song: String,
    position_ms: i64,
    /// Looks left, and whether one is on its way.
    looks: i32,
    looking: bool,
}

/// Repeat-one's own start of the song that ended.
struct Again {
    n: u64,
    song: PageState,
    /// What was tried: 0 the in-app player's own way back, 1 a play as it was, 2 the song alone.
    step: u32,
    /// Since when the in-app player plays it. Until then the song Spotify went on to is not shown.
    heard: Option<i64>,
}

/// What a state of the in-app player means for the song repeat-one plays again and again.
enum End {
    /// Nothing: it is taken as it is.
    Not,
    /// On its way back: nothing in between is shown.
    Wait,
    /// Over: it starts again, from this step on.
    Over(Box<PageState>, u32),
}

/// What a state of the in-app player means while another source plays.
enum Outside {
    Nothing,
    /// The app's own song, late: it is paused again.
    Ours,
    Look,
    Came,
}

impl Vars {
    fn outside(&mut self, s: &PageState, now: i64) -> Outside {
        if s.paused {
            self.stilled = true;
            self.suspect = None;
            self.hushed_at = NEVER;
            return Outside::Nothing;
        }
        let owed = self.owed.as_ref().is_some_and(|o| now - o.0 < OWN_START_MS);
        self.pay(s);
        if now - self.yielded_at < OWN_PAUSE_MS || owed || !self.stilled {
            // (paused once is enough: playing on after that, somebody wants it)
            self.stilled |= now - self.yielded_at >= OWN_PAUSE_MS;
            self.hushed_at = now;
            return Outside::Ours;
        }
        // (said before that pause took hold)
        if now - self.hushed_at < OWN_PAUSE_MS {
            return Outside::Nothing;
        }
        let looks = match &mut self.suspect {
            Some(was) if was.song == s.track_id && s.position_ms > was.position_ms => return Outside::Came,
            Some(was) if was.looking || was.looks == 0 => {
                (was.song, was.position_ms) = (s.track_id.clone(), s.position_ms);
                return Outside::Nothing;
            }
            was => was.as_ref().map_or(OUTSIDE_LOOKS, |w| w.looks) - 1,
        };
        self.suspect = Some(Suspect {
            song: s.track_id.clone(),
            position_ms: s.position_ms,
            looks,
            looking: true,
        });
        Outside::Look
    }

    /// `bar`: where the shown song is, where the answer says it is at.
    fn there(&mut self, a: &Heard, bar: i64, now: i64) -> There {
        let Some(w) = &mut self.awaited else {
            return There::Take;
        };
        let same = now < w.until
            && a.device.as_ref().is_some_and(|d| d.id == w.device)
            && a.track.as_ref().map(|t| local(&t.id)) == w.song.as_deref();
        let shows = a.playing == w.playing && (!w.sought || (a.position_ms - bar).abs() <= THERE_NEAR_MS);
        if same && !shows {
            if self.there_due.is_some() {
                return There::NotYet { ask: false };
            }
            if w.rechecks > 0 {
                w.rechecks -= 1;
                return There::NotYet { ask: true };
            }
        }
        (self.awaited, self.there_due) = (None, None);
        There::Take
    }

    /// Repeat-one: `s` as the end of the song before it, by the app's clock (the in-app player may have said nothing since
    /// that one began). `playing`: the player shows it playing, so no pause of the app's own ended it.
    fn end_of_song(&mut self, s: &PageState, playing: bool, now: i64) -> End {
        if let Some(a) = &mut self.again {
            let same = a.song.track_id == s.track_id;
            if same && !s.paused {
                a.heard.get_or_insert(now);
            }
            let Some(heard) = a.heard else {
                return End::Wait;
            };
            if !same && let Some(a) = self.again.take().filter(|_| now - heard < AGAIN_LATE_MS) {
                return End::Over(Box::new(a.song), a.step + 1);
            }
        }
        if s.track_id.is_empty() && s.track_uri.is_empty() {
            return End::Not;
        }
        if s.duration_ms - s.position_ms > END_ASK_MS {
            self.end_asks = 0;
        }
        let Some((prev, at)) = self.prev_page.replace((s.clone(), now)) else {
            return End::Not;
        };
        let other = s.track_id != prev.track_id;
        let since_skip = now - self.last_user_skip;
        let asked = since_skip <= 3_000 || (self.user_skips && since_skip < OWN_START_MS);
        if other || s.position_ms < prev.position_ms {
            self.user_skips = false;
        }
        if asked || prev.track_id.is_empty() || prev.duration_ms <= 5_000 {
            return End::Not;
        }
        let (place, stands) = if prev.paused {
            // (paused by itself, a moment ago)
            (
                prev.position_ms,
                at - self.last_command > OWN_PAUSE_MS && now - at < OWN_START_MS,
            )
        } else {
            (prev.position_ms + now - at, playing)
        };
        let over = |slack: i64| stands && place >= prev.duration_ms - slack;
        let stopped = !other && s.paused && s.position_ms == 0 && !prev.paused && s.repeat_mode != 2;
        if stopped && over(STOPPED_END_MS) {
            End::Over(Box::new(prev), 0)
        } else if other && !s.track_id.is_empty() && !prev.track_uri.is_empty() && over(LEFT_END_MS) {
            End::Over(Box::new(prev), 1)
        } else {
            End::Not
        }
    }

    /// The in-app player is to be asked where its song is, to know its end.
    fn asks_end(&self, now: i64) -> bool {
        let Some((s, at)) = self.prev_page.as_ref().filter(|(s, _)| !s.paused && s.duration_ms > 0) else {
            return false;
        };
        let left = s.duration_ms - s.position_ms - (now - at);
        match self.end_asks {
            0 => left <= END_ASK_MS,
            1 => left <= -END_LATE_MS,
            _ => false,
        }
    }

    /// The in-app player's songs are not followed for now: another device or another source plays, or a new play is asked.
    fn lose_track(&mut self) {
        (self.prev_page, self.again) = (None, None);
    }

    /// The app's own play is heard once the in-app player is on another song than before, or further back in it.
    fn pay(&mut self, s: &PageState) {
        let heard = |o: &(i64, String, i64)| !s.paused && (o.1 != s.track_id || s.position_ms < o.2);
        if self.owed.as_ref().is_some_and(heard) {
            self.owed = None;
        }
    }
}

type OnOutside = Arc<dyn Fn(bool) + Send + Sync>;
type Job = Box<dyn FnOnce(&Arc<Spotify>) + Send>;
/// Told None when it played, else what went wrong.
type Played = Box<dyn FnOnce(&Arc<Spotify>, Option<Problem>) + Send>;

/// A play as it is sent: what to try when Spotify refuses the list, and the one song that was tapped.
struct Play {
    seq: u64,
    body: String,
    fallback: Option<String>,
    single: Option<String>,
    /// A 404 of the in-app player is tried once more: it is often just registering.
    fast_retry: bool,
    allow_single: bool,
    /// Another device it is for: it keeps to that one through every fallback.
    remote: Option<Device>,
}

pub struct Spotify {
    shell: Arc<dyn SpotifyShell>,
    store: Arc<Store>,
    /// The in-app player's name in the state.
    in_app_name: String,
    vars: Mutex<Vars>,
    jobs: Mutex<HashMap<u64, Job>>,
    /// Told while another source plays: true, a song was started here from another device; false, one of the app's own
    /// started late and is paused again.
    on_outside: Mutex<Option<OnOutside>>,
    last_token: AtomicU64,
}

impl Spotify {
    pub fn new(shell: Arc<dyn SpotifyShell>, store: Arc<Store>, in_app_name: String) -> Arc<Self> {
        Arc::new(Self {
            shell,
            store,
            in_app_name,
            vars: Mutex::new(Vars {
                reported: None,
                last_refresh: NEVER,
                refresh_queued: false,
                answered_at: NEVER,
                volume_sent_at: NEVER,
                option_shuffle: None,
                option_repeat: None,
                followed: false,
                named: None,
                unnamed: None,
                names_asked: 0,
                last_command: NEVER,
                skip_from: None,
                skip_recheck: 0,
                skip_until: 0,
                awaited: None,
                there_due: None,
                there_checks: 0,
                repeat_fix: String::new(),
                repeat_fixes: 0,
                shuffle_fix: String::new(),
                shuffle_fixes: 0,
                of_queue: false,
                heard: (String::new(), 0),
                heard_from: NEVER,
                relist_at: NEVER,
                page_at: NEVER,
                sound_at: NEVER,
                moved_at: NEVER,
                last_page: None,
                prev_page: None,
                end_asks: 0,
                again: None,
                agains: 0,
                songs: Vec::new(),
                last_seek: None,
                seeks: 0,
                play_seq: 0,
                end_fade: None,
                ticking: false,
                yielded: false,
                yielded_at: NEVER,
                stilled: true,
                hushed_at: NEVER,
                owed: None,
                suspect: None,
                quiet_until: NEVER,
                rests: false,
                rest_looks: 0,
                last_logged: String::new(),
                last_user_skip: NEVER,
                user_skips: false,
                here_until: NEVER,
                transfer_to: None,
                late_transfer: None,
                transfer_until: 0,
                transfer_play: false,
                waking: None,
                sent_away: false,
                last_recovery: "-",
            }),
            jobs: Mutex::default(),
            on_outside: Mutex::default(),
            last_token: AtomicU64::new(0),
        })
    }

    /// Only to look or to write: nothing may be asked of the shell or the state meanwhile.
    fn vars(&self) -> MutexGuard<'_, Vars> {
        self.vars.lock().unwrap_or_else(PoisonError::into_inner)
    }

    fn clock(&self) -> i64 {
        self.shell.clock()
    }

    fn token(&self, job: impl FnOnce(&Arc<Self>) + Send + 'static) -> u64 {
        let token = self.last_token.fetch_add(1, Relaxed) + 1;
        let mut jobs = self.jobs.lock().unwrap_or_else(PoisonError::into_inner);
        jobs.insert(token, Box::new(job));
        token
    }

    fn work(&self, job: impl FnOnce(&Arc<Self>) + Send + 'static) {
        let token = self.token(job);
        self.shell.work(token);
    }

    fn later(&self, ms: i64, job: impl FnOnce(&Arc<Self>) + Send + 'static) {
        let token = self.token(job);
        self.shell.later(ms, token);
    }

    /// What [`SpotifyShell::work`], `later` and `page_switch` were given.
    pub fn run(self: &Arc<Self>, token: u64) {
        let job = self.jobs.lock().unwrap_or_else(PoisonError::into_inner).remove(&token);
        if let Some(job) = job {
            job(self);
        }
    }

    fn state(&self) -> State {
        self.store.get()
    }

    fn playing(&self) -> bool {
        self.store.with(|s| s.playback.playing)
    }

    fn wanted_repeat(&self) -> Repeat {
        Repeat::of(self.shell.text("repeat").as_deref())
    }

    // ---- what may be asked

    /// What Spotify's own repeat is to be.
    fn asked_repeat(&self) -> Repeat {
        match self.wanted_repeat() {
            Repeat::All if self.vars().of_queue => Repeat::Off,
            r => r,
        }
    }

    /// The songs of the next play are the app's queue's: Spotify plays them as they are, once.
    pub fn of_queue(&self, on: bool) {
        self.vars().of_queue = on;
    }

    /// It plays on another device, where a new play would go too.
    pub fn plays_there(&self) -> bool {
        let own = self.shell.page().id;
        let there = {
            let v = self.vars();
            // (without a page of its own just now: the device it had is known by its name)
            let ours = |d: &Device| match &own {
                Some(own) => *own == d.id,
                None => d.name == self.in_app_name || d.name == self.shell.own_name(),
            };
            !v.yielded && v.reported.as_ref().is_some_and(|d| !ours(d))
        };
        there
            && self
                .store
                .with(|s| s.playback.playing && s.track.as_ref().is_some_and(|t| t.id.starts_with("spotify:")))
    }

    pub fn reported(&self) -> Option<Device> {
        self.vars().reported.clone()
    }

    /// Another device that takes a volume.
    fn loud_remote(&self) -> Option<Device> {
        let d = self.vars().reported.clone()?;
        (!d.restricted && self.shell.page().id.as_ref() != Some(&d.id)).then_some(d)
    }

    /// The other device's volume, as Spotify last said it or the bar last set it; -1: none.
    pub fn remote_volume(&self) -> i32 {
        self.loud_remote().map_or(-1, |d| d.volume)
    }

    pub fn last_recovery(&self) -> &'static str {
        self.vars().last_recovery
    }

    pub fn yielded(&self) -> bool {
        self.vars().yielded
    }

    pub fn sent_away(&self) -> bool {
        self.vars().sent_away
    }

    pub fn set_sent_away(&self, on: bool) {
        self.vars().sent_away = on;
    }

    pub fn heard_from(&self) -> i64 {
        self.vars().heard_from
    }

    /// How far the in-app player itself said this song got.
    pub fn heard_ms(&self, id: &str) -> i64 {
        let v = self.vars();
        if v.heard.0 == id { v.heard.1 } else { 0 }
    }

    pub fn quiet_errors(&self) -> bool {
        self.clock() < self.vars().quiet_until
    }

    /// The in-app player is the one playing.
    pub fn in_app_active(&self) -> bool {
        let p = self.shell.page();
        p.ready && self.vars().reported.as_ref().map(|d| &d.id) == p.id.as_ref()
    }

    fn session_names(&self, title: Option<&str>) -> bool {
        let s = self.shell.session();
        s.live
            && s.title
                .zip(title)
                .is_some_and(|(a, b)| a.trim().to_lowercase() == b.trim().to_lowercase())
    }

    /// The Spotify app's session names the song shown and the sound is not ours: it takes the buttons.
    fn session_takes(&self) -> bool {
        !self.in_app_active() && self.session_names(self.state().track.as_ref().map(|t| &*t.title))
    }

    fn session_took(&self, what: Press) -> bool {
        self.session_takes() && self.shell.session_press(what)
    }

    /// The song plays on another Siren's own player and that Siren pressed `what` there itself: Spotify's server is not
    /// needed, which may not bring its commands to every player (user 12-26, a PC that plays lossless: "리모컨 및 가사 눌러서
    /// 이동 등이 안되는듯").
    fn owner_took(&self, what: Press) -> bool {
        let own = self.shell.page().id;
        let Some(on) = self.reported().filter(|d| own.as_ref() != Some(&d.id)) else {
            return false;
        };
        let took = self.shell.owner_press(&on, what);
        let way = match took {
            OwnerTook::Took => "link",
            OwnerTook::NoOwner => "Spotify: no owner",
            OwnerTook::Unreachable => "Spotify: unreachable",
        };
        // (a bar that is dragged would fill the log)
        if !matches!(what, Press::Volume(_)) {
            self.shell.log(format!("{} via {way}", what.word()));
        }
        took == OwnerTook::Took
    }

    /// How long until the next `/me/player` while the player is on screen; 0: none needed.
    pub fn poll_ms(&self) -> i64 {
        if self.in_app_active() {
            return 0;
        }
        if self.session_takes() {
            return POLL_SESSION_MS;
        }
        // (nothing is asked then: it is looked whether that Siren is still heard)
        if let Some((_, w)) = self.owner_word() {
            return w.good_ms.max(LOOK_MIN_MS);
        }
        let p = self.state().playback;
        if !p.playing || p.duration_ms <= 0 {
            return POLL_MAX_MS;
        }
        let left = (p.duration_ms - p.position_at(self.clock())) as f32 / p.speed.max(0.1);
        ((left + POLL_END_MARGIN_MS as f32) as i64).clamp(REFRESH_MIN_MS, POLL_MAX_MS)
    }

    /// The same with the app off screen: only while another device plays what this phone sent to it.
    pub fn away_poll_ms(&self) -> i64 {
        let (yielded, sent_away) = {
            let v = self.vars();
            (v.yielded, v.sent_away)
        };
        let shown = self.store.with(|s| s.output.remote() && s.track.is_some());
        if yielded || !sent_away || !shown {
            0
        } else {
            self.poll_ms()
        }
    }

    fn target_id(&self) -> Option<String> {
        let own = self.shell.page().here();
        target(
            self.reported().as_ref(),
            own.as_deref(),
            self.playing(),
            &self.shell.own_name(),
        )
    }

    /// This phone's own player plays song `id` and has said so since `since`.
    pub fn plays_here(&self, id: &str, since: i64) -> bool {
        self.in_app_active() && {
            let v = self.vars();
            v.heard.0 == id && v.sound_at >= since && v.moved_at >= since
        }
    }

    // ---- what comes in

    /// What is shown is to be right: as another Siren says of its player, else by asking Spotify. For whoever looks now and
    /// then, or has just come to look.
    pub fn look(self: &Arc<Self>, force: bool) {
        if !self.owner_spoke() {
            self.refresh(force);
        }
    }

    /// Asks `/me/player`, at most every 4 s unless `force`.
    pub fn refresh(self: &Arc<Self>, force: bool) {
        let now = self.clock();
        {
            let mut v = self.vars();
            if v.yielded || (!force && now - v.last_refresh < REFRESH_MIN_MS) {
                return;
            }
            v.last_refresh = now;
        }
        self.work(move |p| {
            let Some(a) = p.shell.player(true) else {
                return;
            };
            p.answered();
            p.answer(a, now);
        });
    }

    fn answered(&self) {
        let now = self.clock();
        self.vars().answered_at = now;
    }

    fn refresh_later(self: &Arc<Self>, ms: i64) {
        self.later(ms, |p| p.refresh(true));
    }

    /// The app came on screen.
    pub fn foreground(self: &Arc<Self>) {
        if self.in_app_active() && !self.shell.page().failed && self.clock() - self.vars().page_at < FOREGROUND_FRESH_MS
        {
            return;
        }
        self.look(true);
    }

    /// The playback may have moved: another Siren of the user's started, stopped or changed what it plays. `others`: which of
    /// them play now.
    pub fn others_moved(self: &Arc<Self>, others: &[String]) {
        // (a player that plays here says itself when it is taken away)
        if self.in_app_active() && self.playing() {
            return;
        }
        // (nor is a playback anywhere else that is heard of itself, unless it stands still and another Siren begins)
        if let Some((_, w)) = self.owner_word()
            && (w.playing || others.iter().all(|o| *o == w.siren))
        {
            return;
        }
        self.refresh(true);
    }

    // ---- another Siren's own word of its player

    /// The other device Spotify reported last, and what its Siren says of it.
    fn owner_word(&self) -> Option<(Device, OwnerWord)> {
        let own = self.shell.page().id;
        let on = self.reported().filter(|d| own.as_ref() != Some(&d.id));
        let word = on.and_then(|d| self.shell.owner_says(&d).map(|w| (d, w)));
        let is_new = {
            let mut v = self.vars();
            std::mem::replace(&mut v.followed, word.is_some()) != word.is_some()
        };
        if is_new {
            let how = if word.is_some() {
                "over the link"
            } else {
                "by asking Spotify"
            };
            self.shell.log(format!("other device followed {how}"));
        }
        word
    }

    /// Another Siren said something of itself, or it is looked what it said: where it plays what is shown here, that is shown
    /// as it says. False: nothing is known from there, and Spotify is to be asked.
    pub fn owner_spoke(self: &Arc<Self>) -> bool {
        // (a transfer on its way: Spotify says when it is there)
        let busy = {
            let v = self.vars();
            v.yielded || v.transfer_to.is_some()
        };
        if busy || self.in_app_active() {
            return false;
        }
        let Some((on, w)) = self.owner_word() else {
            return false;
        };
        let shown = self.store.with(|s| s.track.clone());
        let Some(shown) = shown.filter(|t| self.is_named(&on, &w, t)) else {
            self.ask_name(w.song, NAME_ASK_MS);
            return true;
        };
        let place = self.store.with(|s| s.context.uri.clone());
        let a = self.as_told(shown, place, on, &w);
        self.take(a, true, None);
        true
    }

    /// `t` stands for the song of `w`. Once it is known what that Siren calls `t`, only that is it: the next song may be as
    /// long, or have the same title.
    fn is_named(&self, on: &Device, w: &OwnerWord, t: &Track) -> bool {
        let mut v = self.vars();
        let is = match v.named.as_ref().filter(|(d, _, here)| *d == on.id && *here == t.id) {
            Some((_, there, _)) => *there == w.song || w.song == t.id,
            None => w.is(t),
        };
        if is {
            v.named = Some((on.id.clone(), w.song.clone(), t.id.clone()));
            v.unnamed = None;
        }
        is
    }

    /// The song of `w` is the one shown.
    fn shows(&self, on: &Device, w: &OwnerWord) -> bool {
        let shown = self.store.with(|s| s.track.clone());
        shown.is_some_and(|t| self.is_named(on, w, &t))
    }

    /// `/me/player` in `ms`, for the name and the cover of `song`, unless that is on its way.
    fn ask_name(self: &Arc<Self>, song: String, ms: i64) {
        let n = {
            let mut v = self.vars();
            let wrong = match &v.unnamed {
                Some(u) if u.song == song && u.due.is_some() => return,
                Some(u) if u.song == song => u.wrong,
                _ => 0,
            };
            // (what was waited for of the song before is over)
            (v.awaited, v.there_due) = (None, None);
            v.names_asked += 1;
            let due = Some(v.names_asked);
            v.unnamed = Some(Unnamed { song, due, wrong });
            due
        };
        self.later(ms, move |p| {
            let due = {
                let mut v = p.vars();
                let u = v.unnamed.as_mut().filter(|u| u.due == n);
                u.map(|u| u.due = None).is_some()
            };
            if !due {
                return;
            }
            // (it may be back at the song shown, or on another one, which is asked for in its turn)
            let word = p.owner_word();
            if word.is_some_and(|(on, w)| p.shows(&on, &w)) {
                p.owner_spoke();
            } else {
                p.refresh(true);
            }
        });
    }

    /// What Spotify's server says of another Siren's player, that Siren being in reach: which song it is, and nothing else.
    /// None: it names the song before, and is asked again.
    fn by_its_siren(self: &Arc<Self>, a: Heard) -> Option<(Heard, bool)> {
        let own = self.shell.page().id;
        let on = a.device.clone().filter(|d| own.as_ref() != Some(&d.id));
        let Some((on, w)) = on.and_then(|d| self.shell.owner_says(&d).map(|w| (d, w))) else {
            return Some((a, false));
        };
        let Some(t) = a.track.clone() else {
            return Some((a, false));
        };
        if self.is_named(&on, &w, &t) {
            return Some((self.as_told(t, a.context_uri, on, &w), true));
        }
        let wrong = {
            let mut v = self.vars();
            let wrong = v.unnamed.as_ref().filter(|u| u.song == w.song).map_or(0, |u| u.wrong);
            let more = wrong < NAME_ASKS_MS.len();
            v.unnamed = more.then(|| Unnamed {
                song: w.song.clone(),
                due: None,
                wrong: wrong + 1,
            });
            if !more {
                v.named = Some((on.id.clone(), w.song.clone(), t.id.clone()));
            }
            wrong
        };
        let Some(ms) = NAME_ASKS_MS.get(wrong) else {
            return Some((a, false));
        };
        self.trace(Some(&a), "ignored (its Siren plays another song)");
        self.ask_name(w.song, *ms);
        None
    }

    fn as_told(&self, t: Track, place: Option<String>, on: Device, w: &OwnerWord) -> Heard {
        let echo = self.clock() - self.vars().volume_sent_at < VOLUME_ECHO_MS;
        Heard {
            track: Some(t),
            playing: w.playing,
            position_ms: w.position_ms,
            shuffle: w.shuffle,
            repeat: w.repeat,
            context_uri: place,
            device: Some(Device {
                volume: if w.volume >= 0 && !echo { w.volume } else { on.volume },
                ..on
            }),
        }
    }

    /// `/me/player` now, or once the 4 s allow it.
    fn refresh_soon(self: &Arc<Self>) {
        let now = self.clock();
        let wait = {
            let mut v = self.vars();
            let wait = v.last_refresh + REFRESH_MIN_MS - now;
            if wait > 0 && std::mem::replace(&mut v.refresh_queued, true) {
                return;
            }
            wait
        };
        if wait <= 0 {
            self.refresh(false);
            return;
        }
        self.later(wait, |p| {
            p.vars().refresh_queued = false;
            p.refresh(false);
        });
    }

    /// What a check of a transfer says of an answer.
    fn arrived(self: &Arc<Self>, a: Option<&Heard>, asked_at: i64) -> bool {
        let Some(to) = self.vars().transfer_to.clone() else {
            return true;
        };
        if a.and_then(|a| a.device.as_ref()).is_some_and(|d| d.id == to.id) {
            let wake = {
                let mut v = self.vars();
                v.transfer_to = None;
                // (found there but "not playing" yet, its player about to start: asked again until it says playing)
                let wake = v.transfer_play && a.is_some_and(|a| !a.playing);
                if wake {
                    v.waking = Some(to.clone());
                }
                wake
            };
            for ms in WAKE_CHECKS_MS.into_iter().filter(|_| wake) {
                let to = to.clone();
                self.later(ms, move |p| {
                    let still = same(&p.vars().waking, &to);
                    if still {
                        p.refresh(true);
                    }
                });
            }
            return true;
        }
        let early = {
            let mut v = self.vars();
            let early = asked_at < v.transfer_until;
            if !early {
                v.transfer_to = None;
                v.late_transfer = Some(to.clone());
            }
            early
        };
        if early {
            // (Spotify still names the device left: not moved yet)
            self.trace(a, "ignored (transfer)");
            return false;
        }
        self.say(Problem::on(TRANSFER_FAILED, &*to.name));
        true
    }

    /// An answer of `/me/player` asked for at `asked_at`; None: no session anywhere.
    pub fn answer(self: &Arc<Self>, a: Option<Heard>, asked_at: i64) {
        let (yielded, late) = {
            let v = self.vars();
            (v.yielded, asked_at < v.last_command)
        };
        if yielded || late {
            let why = if yielded {
                "ignored (yielded)"
            } else {
                "ignored (older than a command)"
            };
            self.trace(a.as_ref(), why);
            return;
        }
        if !self.arrived(a.as_ref(), asked_at) {
            return;
        }
        {
            let mut v = self.vars();
            let there = a.as_ref().and_then(|a| a.device.as_ref()).map(|d| &d.id);
            let playing = a.as_ref().is_some_and(|a| a.playing);
            if v.waking.as_ref().is_some_and(|w| there != Some(&w.id) || playing) {
                v.waking = None;
            }
        }
        self.shell.note(format!(
            "api answer playing={} device={}",
            a.as_ref().map_or("null".into(), |a| a.playing.to_string()),
            a.as_ref().and_then(|a| a.device.as_ref()).map_or("null", |d| &d.id)
        ));
        self.log_answer(a.as_ref());
        if let Some(a) = &a
            && self.is_between(a)
        {
            self.trace(Some(a), "ignored (repeat-one starts its song again)");
            return;
        }
        if let Some(a) = &a
            && let Some((page, mine, at)) = self.own_word(a)
        {
            self.trace(Some(a), "ignored (own player knows)");
            // (all the answer tells: the playback has come here)
            if !self.in_app_active() {
                self.merge_page(page, mine, at);
            }
            return;
        }
        let Some(a) = a else {
            self.trace(None, "no session: paused");
            self.vars().reported = None;
            let now = self.clock();
            self.store.update(|s| s.playback.stopped(false, now));
            return;
        };
        let now = self.clock();
        if let Some(id) = a.track.as_ref().map(|t| local(&t.id)) {
            let (left, again) = {
                let mut v = self.vars();
                let left = v.skip_from.as_deref() == Some(id) && now < v.skip_until;
                if !left {
                    v.skip_from = None;
                }
                let again = left && v.skip_recheck > 0;
                if again {
                    v.skip_recheck -= 1;
                }
                (left, again)
            };
            if left {
                self.trace(Some(&a), "ignored (song skipped from)");
                if again {
                    self.refresh_later(SKIP_CHECK_MS);
                }
                return;
            }
        }
        let Some((a, told)) = self.by_its_siren(a) else {
            return;
        };
        self.take(a, told, Some(asked_at));
    }

    /// What plays on another device, by Spotify's answer or as its Siren says (`told`), is shown unless it is behind the
    /// buttons pressed here.
    fn take(self: &Arc<Self>, a: Heard, told: bool, asked_at: Option<i64>) {
        let now = self.clock();
        // (it stood where the answer says about half way between asking and hearing back)
        let at = match asked_at.filter(|asked| !told && (0..=TRIP_MAX_MS).contains(&(now - asked))) {
            Some(asked) => asked + (now - asked) / 2,
            None => now,
        };
        let bar = self.store.with(|s| s.playback.position_at(at));
        let there = self.vars().there(&a, bar, now);
        let answered = asked_at.is_some();
        if let There::NotYet { ask } = there {
            if answered {
                self.trace(Some(&a), "ignored (not there yet)");
            }
            if ask {
                self.check_there();
            }
            return;
        }
        if answered {
            self.trace(Some(&a), if told { "merged (its Siren's word)" } else { "merged" });
        }
        self.merge(a, true, at, told);
    }

    /// What the in-app player itself said a moment ago of the playback on it that `a` tells of, while it plays: its last
    /// state, its id, and when. Spotify's server may still be at the song before. None: it has not answered the last button, or
    /// it named no song.
    fn own_word(&self, a: &Heard) -> Option<(PageState, String, i64)> {
        let mine = self.shell.page().here()?;
        let now = self.clock();
        let v = self.vars();
        let page = v
            .last_page
            .as_ref()
            .filter(|p| p.track.is_some() && !p.paused)
            .filter(|_| now - v.page_at < OWN_FRESH_MS && v.page_at >= v.last_command)?;
        (a.device.as_ref()?.id == mine).then(|| (page.clone(), mine, v.page_at))
    }

    fn who(&self, d: &Device) -> String {
        if self.shell.page().id.as_ref() == Some(&d.id) {
            "this phone".into()
        } else {
            unnamed(d)
        }
    }

    fn trace(&self, a: Option<&Heard>, outcome: &str) {
        let who = a
            .and_then(|a| a.device.as_ref())
            .map_or("no session".into(), |d| self.who(d));
        self.shell
            .trace(who, a.map(|a| a.playing), a.map(|a| a.position_ms), outcome);
    }

    /// An answer that changed neither device nor play state is not logged again.
    fn log_answer(&self, a: Option<&Heard>) {
        let line = match a.and_then(|a| a.device.as_ref().map(|d| (a, d))) {
            None => "answer no session".into(),
            Some((a, d)) => format!("answer {} playing={}", self.who(d), a.playing),
        };
        if self.vars().last_logged != line {
            self.vars().last_logged.clone_from(&line);
            self.shell.log(line);
        }
    }

    fn say(&self, p: Problem) {
        let more = if !p.reason.is_empty() {
            format!(" {}", p.reason)
        } else if p.code > 0 && !p.detail.is_empty() {
            format!(" {}", p.detail)
        } else {
            String::new()
        };
        self.shell.log(format!("note {}{more}", p.code));
        self.shell.say(p);
    }

    /// The page said no state at all: playback may be elsewhere now.
    pub fn page_lost(self: &Arc<Self>) {
        {
            let mut v = self.vars();
            if v.yielded {
                (v.stilled, v.suspect) = (true, None);
                return;
            }
        }
        if self.in_app_active() {
            self.refresh(true);
        }
    }

    pub(crate) fn on_outside(&self, tell: impl Fn(bool) + Send + Sync + 'static) {
        *self.on_outside.lock().unwrap_or_else(PoisonError::into_inner) = Some(Arc::new(tell));
    }

    /// The in-app player said something while another source plays. Only its own word counts, never `/me/player`: Spotify
    /// playing on another device stops nothing here. A song started on it from there takes the player over once it is seen
    /// moving on; one of the app's own that starts late is paused.
    fn outside(self: &Arc<Self>, s: &PageState, now: i64) {
        let Some(tell) = self.on_outside.lock().unwrap_or_else(PoisonError::into_inner).clone() else {
            return;
        };
        let what = self.vars().outside(s, now);
        match what {
            Outside::Nothing => {}
            Outside::Ours => {
                self.shell.page_toggle(true, 0);
                tell(false);
            }
            Outside::Look => self.later(OUTSIDE_LOOK_MS, |p| {
                let still = {
                    let mut v = p.vars();
                    let yielded = v.yielded;
                    v.suspect.as_mut().filter(|_| yielded).map(|s| s.looking = false)
                };
                if still.is_some() {
                    p.ask_state();
                }
            }),
            Outside::Came => {
                self.shell.log("started here from another device".into());
                tell(true);
            }
        }
    }

    /// The other source has let go: the player is the in-app player's, as it plays. False: it no longer does.
    pub(crate) fn take_player(self: &Arc<Self>) -> bool {
        let Some(mine) = self.shell.page().id else {
            return false;
        };
        let (s, at) = {
            let mut v = self.vars();
            let Some(s) = v.last_page.clone().filter(|s| v.yielded && !s.paused) else {
                return false;
            };
            v.yielded = false;
            v.lose_track();
            (v.suspect, v.transfer_to) = (None, None);
            (s, v.page_at)
        };
        self.merge_page(s, mine, at);
        self.ensure_ticker();
        true
    }

    /// What the in-app player said last is shown: it played while another device's song was.
    pub(crate) fn show_player(self: &Arc<Self>) {
        let (s, at) = {
            let v = self.vars();
            (v.last_page.clone().filter(|s| !v.yielded && !s.paused), v.page_at)
        };
        if let Some((s, mine)) = s.zip(self.shell.page().id) {
            self.merge_page(s, mine, at);
            self.ensure_ticker();
        }
    }

    /// A button sent to the in-app player must bring a state back.
    fn expect_state(self: &Arc<Self>) {
        let at = self.clock();
        self.later(STATE_WAIT_MS, move |p| {
            if p.vars().page_at <= at && p.in_app_active() && !p.yielded() {
                p.refresh(true);
            }
        });
    }

    /// A state of the in-app player.
    pub fn page_state(self: &Arc<Self>, s: PageState) {
        let now = self.clock();
        self.vars().page_at = now;
        let Some(mine) = self.shell.page().id else {
            return;
        };
        self.end_fade_in(&s);
        let remote = self.store.with(|s| s.output.kind == OutputKind::Siren);
        let (elsewhere, came, look) = {
            let mut v = self.vars();
            let (mut came, mut look) = (false, false);
            if !s.paused {
                v.sound_at = now;
                let went_on = |l: &PageState| !l.paused && l.track_id == s.track_id && s.position_ms > l.position_ms;
                if v.last_page.as_ref().is_some_and(went_on) {
                    v.moved_at = now;
                    // (it was silent since this device is a remote, and its song goes on now: somebody started it here)
                    came = remote && !v.yielded && std::mem::take(&mut v.rests);
                } else if remote && !v.yielded && v.rests && v.rest_looks < OUTSIDE_LOOKS {
                    v.rest_looks += 1;
                    look = true;
                }
            } else {
                (v.rests, v.rest_looks) = (true, 0);
            }
            v.last_page = Some(s.clone());
            if v.heard.0 == s.track_id {
                v.heard.1 = v.heard.1.max(s.position_ms);
            } else {
                v.heard_from = now;
                v.heard = (s.track_id.clone(), s.position_ms);
            }
            if v.yielded {
                v.lose_track();
                drop(v);
                self.outside(&s, now);
                return;
            }
            v.pay(&s);
            if v.transfer_to.as_ref().is_some_and(|t| t.id == mine) {
                v.transfer_to = None;
            }
            let elsewhere = v.reported.as_ref().is_some_and(|d| d.id != mine);
            if elsewhere {
                v.lose_track();
            }
            (elsewhere.then(|| !s.paused && v.transfer_to.is_none()), came, look)
        };
        if look {
            self.later(OUTSIDE_LOOK_MS, |p| p.ask_state());
        }
        let tell = self.on_outside.lock().unwrap_or_else(PoisonError::into_inner).clone();
        if let Some(tell) = tell.filter(|_| came) {
            self.shell
                .log("started here from another device, while a remote".into());
            tell(true);
        }
        if let Some(took_over) = elsewhere {
            // (another device was playing and this one now plays: asked once who has it)
            if took_over {
                self.refresh_soon();
            }
            return;
        }
        if self.repeat_one_net(&s, now) {
            return;
        }
        // (playback taken by another device often comes as a plain "paused", and while the in-app player plays nothing
        // else asks: a pause nobody here asked for asks where it went, after the page's own state is in)
        let unasked = s.paused && self.playing() && now - self.vars().last_command > OWN_PAUSE_MS;
        let paused = s.paused;
        self.merge_page(s, mine, now);
        if unasked {
            self.refresh_soon();
        }
        if !paused {
            self.ensure_ticker();
        }
    }

    fn merge_page(self: &Arc<Self>, s: PageState, mine: String, at: i64) {
        self.merge(
            Heard {
                track: s.track,
                playing: !s.paused,
                position_ms: s.position_ms,
                shuffle: s.shuffle,
                repeat: match s.repeat_mode {
                    1 => Repeat::All,
                    2 => Repeat::One,
                    _ => Repeat::Off,
                },
                context_uri: Some(s.context_uri).filter(|c| !c.is_empty()),
                device: Some(self.me(mine)),
            },
            false,
            at,
            false,
        );
    }

    /// The in-app player as a device.
    fn me(&self, id: String) -> Device {
        Device {
            id,
            name: self.in_app_name.clone(),
            kind: "Smartphone".into(),
            active: true,
            restricted: false,
            volume: -1,
        }
    }

    // ---- crossfade on the in-app player: it plays one song at a time, so the songs don't overlap: the last seconds fade
    // out and the next song fades in

    fn ensure_ticker(self: &Arc<Self>) {
        if !std::mem::replace(&mut self.vars().ticking, true) {
            self.later(TICK_MS, Self::tick);
        }
    }

    fn tick(self: &Arc<Self>) {
        if self.yielded() || !self.in_app_active() || !self.playing() {
            self.vars().ticking = false;
            return;
        }
        self.end_fade_tick();
        let now = self.clock();
        let near = self.vars().asks_end(now);
        if near && self.wanted_repeat() == Repeat::One {
            self.vars().end_asks += 1;
            self.ask_state();
        }
        self.later(TICK_MS, Self::tick);
    }

    /// Starts the end's fade; sought back out of it, the level goes back up.
    pub fn end_fade_tick(&self) {
        let st = self.state();
        let Some(t) = &st.track else {
            return;
        };
        if !self.in_app_active() || !st.playback.playing {
            return;
        }
        let id = local(&t.id);
        let xf = i64::from(crossfade_ms(&*self.shell));
        let dur = if st.playback.duration_ms > 0 {
            st.playback.duration_ms
        } else {
            t.duration_ms
        };
        if xf <= 0 || dur <= 0 {
            return;
        }
        let len = xf.min(dur / 3);
        let left = dur - st.playback.position_at(self.clock());
        let fading = self.vars().end_fade.clone();
        if let Some(f) = fading {
            if f == id && left > len + 1_500 {
                self.vars().end_fade = None;
                self.shell.page_fade(1.0, 300, "in");
            }
            return;
        }
        if len < 1_000 || left > len || left < 300 {
            return;
        }
        self.vars().end_fade = Some(id.to_owned());
        self.shell.page_fade(0.0, (left - 250).max(200) as i32, "end");
    }

    /// The in-app player moved on after an end's fade (another song, or the same one from the top).
    fn end_fade_in(&self, s: &PageState) {
        {
            let mut v = self.vars();
            let Some(f) = &v.end_fade else {
                return;
            };
            if !s.paused && s.track_id == *f && s.position_ms >= 2_000 {
                return;
            }
            v.end_fade = None;
        }
        if s.paused {
            // (stopped at the end: the level back up for the next play, silently)
            self.shell.page_full_level();
        } else {
            self.shell
                .page_fade(1.0, (crossfade_ms(&*self.shell) / 2).clamp(300, 4_000), "in");
        }
    }

    /// Spotify sometimes drops repeat-one, and the song ends or moves on: the same song starts again, unless the user
    /// skipped just now. True: handled, and `s` is not shown.
    fn repeat_one_net(self: &Arc<Self>, s: &PageState, now: i64) -> bool {
        let (one, playing) = (self.wanted_repeat() == Repeat::One, self.playing());
        let end = {
            let mut v = self.vars();
            if !one {
                v.again = None;
            }
            v.end_of_song(s, playing, now)
        };
        match end {
            End::Over(song, step) if one => self.start_again(*song, step),
            End::Wait => true,
            _ => false,
        }
    }

    /// Repeat-one's `song` from its start. The in-app player goes back to it by itself where it stands at its end (`step`
    /// 0); Spotify is asked for it, first in what it played from, so that the songs after it are kept, then alone. False:
    /// it does not come, and what really plays is shown.
    fn start_again(self: &Arc<Self>, song: PageState, step: u32) -> bool {
        let own = self.shell.page().here();
        let n = {
            let mut v = self.vars();
            let here = own.is_some() && v.reported.as_ref().is_none_or(|d| Some(&d.id) == own.as_ref());
            if step > 2 || !here {
                v.again = None;
                return false;
            }
            v.agains += 1;
            // (a new play for Spotify, which drops its repeat again)
            (v.prev_page, v.repeat_fixes) = (None, 0);
            v.again = Some(Again {
                n: v.agains,
                song: song.clone(),
                step,
                heard: None,
            });
            v.agains
        };
        let wait = if step == 0 {
            self.shell.page_seek(0);
            self.shell.page_toggle(false, 0);
            AGAIN_HERE_MS
        } else {
            let to = self.target_id();
            let body = self.again_body(&song, step == 2);
            self.command("PUT", with_device("/me/player/play", to.as_deref()), Some(body), false);
            AGAIN_PLAY_MS
        };
        self.send_repeat(Repeat::One, false);
        self.later(wait - AGAIN_ASK_MS, move |p| {
            if p.still_waits(n) {
                p.ask_state();
            }
        });
        self.later(wait, move |p| {
            if p.still_waits(n) && !p.start_again(song, step + 1) {
                p.ask_state();
                p.refresh(true);
            }
        });
        true
    }

    /// The `n`-th start again is still the last one, and not heard.
    fn still_waits(&self, n: u64) -> bool {
        self.vars()
            .again
            .as_ref()
            .is_some_and(|a| a.n == n && a.heard.is_none())
    }

    /// An answer names what Spotify went on to on this device while repeat-one's song is on its way back.
    fn is_between(&self, a: &Heard) -> bool {
        let own = self.shell.page().id;
        let v = self.vars();
        let waits = v.again.as_ref().filter(|x| x.heard.is_none());
        waits.is_some_and(|x| {
            own.is_some()
                && a.device.as_ref().map(|d| &d.id) == own.as_ref()
                && a.track.as_ref().is_some_and(|t| local(&t.id) != x.song.track_id)
        })
    }

    fn again_body(&self, s: &PageState, alone: bool) -> String {
        let uri = &s.track_uri;
        let place = &s.context_uri;
        if !alone && (place.starts_with("spotify:album:") || place.starts_with("spotify:playlist:")) {
            return written(
                Object::new()
                    .put("context_uri", &**place)
                    .put("offset", Object::new().put("uri", &**uri)),
            );
        }
        let v = self.vars();
        match v.songs.iter().position(|u| u == uri).filter(|_| !alone) {
            Some(i) => uri_body(&v.songs, i as i32, 0),
            None => written(Object::new().put("uris", texts(std::slice::from_ref(uri)))),
        }
    }

    /// The in-app player registered: it takes the session only when nothing plays or waits anywhere.
    pub fn page_ready(self: &Arc<Self>, id: String) {
        if self.playing() || self.vars().reported.is_some() {
            return;
        }
        // (the app's start asked a moment ago and there was no session: not asked twice)
        let known = self.clock() - self.vars().answered_at < ANSWER_REUSE_MS;
        self.work(move |p| {
            if !known {
                match p.shell.player(false) {
                    None => return,
                    Some(a @ Some(_)) => {
                        let now = p.clock();
                        p.answer(a, now);
                        return;
                    }
                    Some(None) => {}
                }
            }
            if p.playing() || p.vars().reported.is_some() || p.shell.page().id.as_ref() != Some(&id) {
                return;
            }
            let taken = p
                .shell
                .send("PUT", "/me/player", Some(&move_body(&id, false)))
                .is_none();
            let me = p.me(id);
            let mut v = p.vars();
            if taken && v.reported.is_none() {
                v.reported = Some(me);
            }
        });
    }

    /// `smooth`: an answer for the same song, still playing, close to the bar's own clock keeps the clock. `told`: by the Siren
    /// that plays it, whose repeat is its own user's.
    fn merge(self: &Arc<Self>, a: Heard, smooth: bool, at: i64, told: bool) {
        let own = self.shell.page().id;
        {
            let mut v = self.vars();
            v.reported.clone_from(&a.device);
            if a.device.as_ref().map(|d| &d.id) != own.as_ref() {
                v.lose_track();
            }
        }
        let (wanted, asked) = (self.wanted_repeat(), self.asked_repeat());
        let of_queue = self.vars().of_queue;
        let output = output_of(a.device.as_ref(), own.as_deref());
        let id = a.track.as_ref().map(|t| local(&t.id).to_owned());
        self.store.update(|s| {
            let bar = s.playback.position_at(at);
            let same = a.track.as_ref().is_some_and(|t| s.is_on(&t.id));
            let keep = smooth && same && s.playback.playing && a.playing && (a.position_ms - bar).abs() <= SMOOTH_MS;
            if let Some(t) = a.track {
                match &mut s.track {
                    Some(was) if same => {
                        if was.duration_ms <= 0 && t.duration_ms > 0 {
                            was.duration_ms = t.duration_ms;
                        }
                    }
                    _ => {
                        let rest = s.up_next.clone();
                        s.go_to(t, Vec::new());
                        s.up_next = rest;
                    }
                }
            }
            s.playback = Playback {
                playing: a.playing,
                position_ms: if keep { bar } else { a.position_ms },
                reported_at_ms: at,
                duration_ms: s.track.as_ref().map_or(0, |t| t.duration_ms),
                heard_ms: if keep { a.position_ms } else { -1 },
                heard_at_ms: at,
                ..s.playback.clone()
            };
            if !of_queue {
                s.shuffle = a.shuffle;
            }
            s.repeat = if told && !of_queue { a.repeat } else { wanted };
            // (the same place keeps the name the queue found for it)
            if s.context.uri != a.context_uri {
                s.context = place_of(a.context_uri.as_deref());
            }
            s.output = output;
        });
        if let Some(id) = &id
            && a.shuffle
            && of_queue
        {
            self.fix_shuffle(id, told);
        }
        if let Some(id) = id.filter(|_| a.repeat != asked && (of_queue || !told)) {
            self.fix_repeat(id, told);
        }
    }

    /// Spotify would play the queue's songs in an order of its own: at most twice a song, as the repeat.
    /// `told`: by the Siren that plays it, which puts it right itself.
    fn fix_shuffle(self: &Arc<Self>, id: &str, told: bool) {
        {
            let mut v = self.vars();
            if v.transfer_to.is_some() {
                return;
            }
            if v.shuffle_fix != id {
                v.shuffle_fix = id.to_owned();
                v.shuffle_fixes = 0;
            }
            if v.shuffle_fixes >= 2 {
                return;
            }
            v.shuffle_fixes += 1;
        }
        if !told || !self.owner_took(Press::Shuffle(false)) {
            self.send_shuffle(false, false);
        }
    }

    fn fix_repeat(self: &Arc<Self>, id: String, told: bool) {
        {
            let mut v = self.vars();
            // (not while a transfer is on its way: the answer naming the device puts it back once)
            if v.transfer_to.is_some() {
                return;
            }
            if v.repeat_fix != id {
                v.repeat_fix = id;
                v.repeat_fixes = 0;
            }
            if v.repeat_fixes >= 2 {
                return;
            }
            v.repeat_fixes += 1;
        }
        let r = self.asked_repeat();
        if !told || !self.owner_took(Press::Repeat(r)) {
            self.send_repeat(r, false);
        }
    }

    /// The Spotify app's session changed.
    pub fn session_changed(self: &Arc<Self>, song: bool) {
        if self.in_app_active() || self.yielded() {
            return;
        }
        if song {
            if self.shell.session().live {
                self.refresh(true);
            }
            return;
        }
        if !self.session_names(self.state().track.as_ref().map(|t| &*t.title)) {
            return;
        }
        let (s, now) = (self.shell.session(), self.clock());
        self.store.update(|st| {
            st.playback.stopped(s.playing, now);
            if s.position_ms >= 0 {
                st.playback.position_ms = s.position_ms;
            }
        });
    }

    // ---- the buttons

    /// ⏯, or a seek (`sought`), went to another device: what is shown stands until Spotify's answer shows it too, or
    /// [`THERE_RECHECKS`] more did not.
    fn await_there(self: &Arc<Self>, sought: bool) {
        let now = self.clock();
        let (playing, song) = self
            .store
            .with(|s| (s.playback.playing, s.track.as_ref().map(|t| local(&t.id).to_owned())));
        {
            let mut v = self.vars();
            // (a seek of a moment ago is still waited for with the ⏯ after it)
            let was = v.awaited.take().filter(|w| w.sought && w.song == song && now < w.until);
            v.awaited = v.reported.as_ref().map(|d| Awaited {
                device: d.id.clone(),
                song,
                playing,
                sought: sought || was.is_some_and(|w| w.device == d.id),
                until: now + THERE_GUARD_MS,
                rechecks: THERE_RECHECKS,
            });
        }
        self.check_there();
    }

    /// `/me/player` in a moment, for the last of the buttons.
    fn check_there(self: &Arc<Self>) {
        let n = {
            let mut v = self.vars();
            v.there_checks += 1;
            v.there_due = Some(v.there_checks);
            v.there_checks
        };
        self.later(THERE_CHECK_MS, move |p| {
            let due = p.vars().there_due.take_if(|d| *d == n).is_some();
            if due {
                p.look(true);
            }
        });
    }

    /// What is shown before Spotify answers.
    fn show(&self, f: impl FnOnce(&mut State, i64)) {
        let now = self.clock();
        {
            let mut v = self.vars();
            v.last_command = now;
            v.again = None;
        }
        self.store.update(|s| f(s, now));
    }

    /// `user`: a button was pressed, and what goes wrong is said; false for the app's own corrections.
    fn command(self: &Arc<Self>, method: &'static str, path: String, body: Option<String>, user: bool) {
        // (where it was meant to go, read now: the answer comes later)
        let own = self.shell.page().id;
        let remote = self.reported().filter(|d| own.as_ref() != Some(&d.id));
        self.work(move |p| {
            p.shell.note(format!("command {method} {path}"));
            let Some(e) = p.shell.send(method, &path, body.as_deref()) else {
                return;
            };
            // (what it says next is how it is)
            p.vars().awaited = None;
            match (e.code, remote) {
                (404, Some(r)) if !e.broken && user => p.failed_play(Problem::on(REMOTE_GONE, r.name)),
                (404, None) if !e.broken => p.recover(method, &path, body, false, |p, e| {
                    if let Some(e) = e {
                        p.failed_play(e);
                    }
                }),
                (401 | 403, _) if !e.broken && user && !already_there(&e.reason) => p.failed_play(e.into()),
                _ => p.refresh(true),
            }
        });
    }

    pub fn toggle(self: &Arc<Self>) {
        let (was, none) = self.store.with(|s| (s.playback.playing, s.track.is_none()));
        if none && self.vars().reported.is_none() {
            return;
        }
        let here = self.in_app_active();
        self.shell.note(format!("toggle wasPlaying={was} inApp={here}"));
        if !was {
            self.shell.page_wake();
        }
        self.show(|s, now| s.playback.stopped(!was, now));
        if self.in_app_active() {
            let fade = pause_fade_ms(&*self.shell);
            // (a soft pause sets the level itself)
            if fade > 0 {
                self.vars().end_fade = None;
            }
            self.shell.page_toggle(was, fade);
            self.expect_state();
            return;
        }
        if self.session_took(if was { Press::Pause } else { Press::Play }) {
            return;
        }
        self.await_there(false);
        if self.owner_took(if was { Press::Pause } else { Press::Play }) {
            return;
        }
        let path = if was { "/me/player/pause" } else { "/me/player/play" };
        self.command("PUT", path.into(), None, true);
    }

    /// The in-app player pauses at once, without a fade (the headphones are out).
    pub fn pause_here(self: &Arc<Self>) {
        self.stop_here(0);
    }

    /// ⏸ with the fade it has when the setting asks for one, whatever the setting says; false: it does not play here.
    pub fn fade_out_here(self: &Arc<Self>) -> bool {
        self.stop_here(PAUSE_FADE_MS)
    }

    fn stop_here(self: &Arc<Self>, fade: i32) -> bool {
        if !self.in_app_active() || !self.playing() {
            return false;
        }
        self.show(|s, now| s.playback.stopped(false, now));
        // (a soft pause sets the level itself)
        if fade > 0 {
            self.vars().end_fade = None;
        }
        self.shell.page_toggle(true, fade);
        self.expect_state();
        true
    }

    pub fn next(self: &Arc<Self>) {
        self.skip(true);
    }

    /// Past 3 s back to the start, else the song before.
    pub fn previous(self: &Arc<Self>) {
        let now = self.clock();
        if self.store.with(|s| s.playback.position_at(now)) > 3_000 {
            self.seek(0);
        } else {
            self.skip(false);
        }
    }

    /// The song before, wherever this one is.
    pub fn previous_song(self: &Arc<Self>) {
        self.skip(false);
    }

    fn skip(self: &Arc<Self>, on: bool) {
        let now = self.clock();
        {
            let mut v = self.vars();
            (v.last_user_skip, v.user_skips) = (now, true);
        }
        let (playing, id) = self
            .store
            .with(|s| (s.playback.playing, s.track.as_ref().map(|t| local(&t.id).to_owned())));
        self.show(|s, now| s.playback.sought(0, now));
        if self.in_app_active() {
            self.vars().end_fade = None;
            let token = self.token(move |p| {
                if on {
                    p.shell.page_next();
                } else {
                    p.shell.page_previous();
                }
            });
            self.shell.page_switch(playing, id.as_deref().unwrap_or(""), token);
            self.expect_state();
            return;
        }
        if self.session_took(if on { Press::Next } else { Press::Previous }) {
            self.later(SESSION_SKIP_CHECK_MS, |p| {
                if !p.session_names(p.state().track.as_ref().map(|t| &*t.title)) {
                    p.refresh(true);
                }
            });
            return;
        }
        // (that Siren says itself when it is on its next song, and what it does when there is none)
        if self.owner_word().is_some() {
            self.await_there(true);
            if self.owner_took(if on { Press::Next } else { Press::Previous }) {
                return;
            }
        }
        let until = self.clock() + SKIP_GUARD_MS;
        {
            let mut v = self.vars();
            v.skip_from = id;
            v.skip_until = until;
            (v.awaited, v.there_due) = (None, None);
        }
        if !self.owner_took(if on { Press::Next } else { Press::Previous }) {
            let path = if on { "/me/player/next" } else { "/me/player/previous" };
            self.command("POST", path.into(), None, true);
        }
        // (one check; a second only when it still named the song left)
        self.vars().skip_recheck = 1;
        self.refresh_later(SKIP_CHECK_MS);
    }

    pub fn seek(self: &Arc<Self>, ms: i64) {
        self.show(|s, now| s.playback.sought(ms, now));
        if self.in_app_active() {
            let now = self.clock();
            {
                let mut v = self.vars();
                v.seeks += 1;
                v.last_seek = Some((v.seeks, ms, now));
            }
            self.shell.page_seek(ms);
            self.expect_state();
            return;
        }
        if !self.session_took(Press::Seek(ms)) {
            self.await_there(true);
            if !self.owner_took(Press::Seek(ms)) {
                self.command("PUT", format!("/me/player/seek?position_ms={ms}"), None, true);
            }
        }
    }

    pub fn toggle_shuffle(self: &Arc<Self>) {
        let on = !self.store.with(|s| s.shuffle);
        self.show(|s, _| s.shuffle = on);
        if self.owner_took(Press::Shuffle(on)) {
            return;
        }
        self.send_shuffle(on, true);
    }

    /// The in-app player takes it itself where it can; else Spotify is asked.
    fn send_shuffle(self: &Arc<Self>, on: bool, user: bool) {
        if self.in_app_active() && self.shell.page_shuffle(on) {
            self.vars().option_shuffle = Some((on, user));
            return;
        }
        let to = self.target_id();
        let path = with_device(&format!("/me/player/shuffle?state={on}"), to.as_deref());
        self.command("PUT", path, None, user);
    }

    /// Off, all, one; the mode it went to.
    pub fn cycle_repeat(self: &Arc<Self>) -> Repeat {
        // (after what is shown: another Siren's own)
        let next = match self.owner_word() {
            Some(_) => self.store.with(|s| s.repeat),
            None => self.wanted_repeat(),
        }
        .next();
        self.shell.keep(vec![Setting::Text("repeat", Some(next.name().into()))]);
        self.vars().repeat_fixes = 0;
        self.show(|s, _| s.repeat = next);
        if !self.owner_took(Press::Repeat(next)) {
            self.send_repeat(self.asked_repeat(), true);
        }
        next
    }

    /// As [`Self::send_shuffle`].
    fn send_repeat(self: &Arc<Self>, r: Repeat, user: bool) {
        if self.in_app_active() && self.shell.page_repeat(r) {
            self.vars().option_repeat = Some((r, user));
            return;
        }
        let to = self.target_id();
        let path = with_device(&format!("/me/player/repeat?state={}", r.name()), to.as_deref());
        self.command("PUT", path, None, user);
    }

    /// The in-app player did not take the shuffle, or the repeat, it was asked for: Spotify is asked, once.
    pub fn option_refused(self: &Arc<Self>, shuffle: bool) {
        let (s, r) = {
            let mut v = self.vars();
            if shuffle {
                (v.option_shuffle.take(), None)
            } else {
                (None, v.option_repeat.take())
            }
        };
        if !self.in_app_active() || self.yielded() {
            return;
        }
        let (path, user) = match (s, r) {
            (Some((on, user)), _) => (format!("/me/player/shuffle?state={on}"), user),
            (_, Some((r, user))) => (format!("/me/player/repeat?state={}", r.name()), user),
            _ => return,
        };
        let to = self.target_id();
        self.command("PUT", with_device(&path, to.as_deref()), None, user);
    }

    /// Another Siren, which sees this device's own player on Spotify Connect, sets that player's volume.
    pub fn set_own_volume(&self, pct: i32) {
        if self.in_app_active() {
            self.shell.page_volume(pct.clamp(0, 100));
        }
    }

    /// Songs into Spotify's own queue, in their order (`POST /me/player/queue` takes one at a time).
    pub fn queue_add(self: &Arc<Self>, uris: Vec<String>) {
        self.work(move |p| {
            for uri in &uris {
                let path = format!("/me/player/queue?uri={}", web::encode(uri));
                if p.shell.send("POST", &path, None).is_some() {
                    break;
                }
            }
        });
    }

    /// The other device's volume: while the bar is dragged now and then, always when it is let go (`done`).
    pub fn set_remote_volume(self: &Arc<Self>, pct: i32, done: bool) {
        let Some(d) = self.loud_remote() else {
            return;
        };
        let volume = pct.clamp(0, 100);
        let now = self.clock();
        let path = format!(
            "/me/player/volume?volume_percent={volume}&device_id={}",
            web::encode(&d.id)
        );
        let linked = self.owner_word().is_some();
        {
            let mut v = self.vars();
            v.reported = Some(Device { volume, ..d });
            let every = if linked { VOLUME_TELL_MS } else { VOLUME_SEND_MS };
            if !done && now - v.volume_sent_at < every {
                return;
            }
            v.volume_sent_at = now;
        }
        if linked && self.owner_took(Press::Volume(volume)) {
            return;
        }
        self.work(move |p| {
            p.shell.send("PUT", &path, None);
        });
    }

    /// This device's own player starts: Spotify pauses if it plays, and lets go.
    pub fn yield_to_other(self: &Arc<Self>) {
        let playing = self
            .store
            .with(|s| s.playback.playing && s.track.as_ref().is_some_and(|t| t.id.starts_with("spotify:")));
        if playing && !self.yielded() {
            let now = self.clock();
            self.vars().last_command = now;
            if self.in_app_active() {
                self.shell.page_toggle(true, 0);
            } else if !self.session_took(Press::Pause) && !self.owner_took(Press::Pause) {
                self.command("PUT", "/me/player/pause".into(), None, false);
            }
        }
        let (now, here) = (self.clock(), self.in_app_active());
        let mut v = self.vars();
        if !std::mem::replace(&mut v.yielded, true) {
            // (a play not sent yet stays unsent)
            v.play_seq += 1;
            v.lose_track();
            v.yielded_at = now;
            v.stilled = !here || v.last_page.as_ref().is_none_or(|l| l.paused);
            (v.suspect, v.hushed_at) = (None, NEVER);
        }
    }

    /// The in-app player stops if it plays (another Siren has the song now); nothing is asked of Spotify, which would stop
    /// the account's playback where it plays now.
    pub fn pause_own(&self) {
        if !self.shell.page().ready {
            return;
        }
        let now = self.clock();
        {
            let mut v = self.vars();
            v.quiet_until = now + QUIET_MS;
            v.rests = v.last_page.as_ref().is_none_or(|l| l.paused);
            v.rest_looks = 0;
            if v.rests {
                return;
            }
            v.last_command = now;
            v.lose_track();
        }
        self.shell.page_toggle(true, 0);
        if self.in_app_active() {
            self.store.update(|s| s.playback.stopped(false, now));
        }
    }

    /// The in-app player lost the song it still shows playing (its connection dropped): played on it again from where the
    /// bar is. At most now and then; false: nothing done.
    pub fn relist(self: &Arc<Self>) -> bool {
        let st = self.state();
        let now = self.clock();
        let Some(id) = st.track.as_ref().and_then(|t| t.id.strip_prefix("spotify:")) else {
            return false;
        };
        if !st.playback.playing || !self.in_app_active() {
            return false;
        }
        {
            let mut v = self.vars();
            if now - v.relist_at < RELIST_MS {
                return false;
            }
            v.relist_at = now;
        }
        let uri = format!("spotify:track:{id}");
        let pos = st.playback.position_at(now).max(0);
        let place = st
            .context
            .uri
            .filter(|u| u.starts_with("spotify:playlist:") || u.starts_with("spotify:album:"));
        match place {
            Some(c) => self.play_context(&c, Some(uri.clone()), vec![uri], 0, pos, true),
            None => self.play_uris(vec![uri], 0, pos, true),
        }
        true
    }

    /// Where the in-app player's song is now: the answer comes as a state.
    pub fn ask_state(&self) {
        if self.shell.page().ready {
            self.shell.page_ask();
        }
    }

    /// The in-app player refused a command. A seek of a moment ago (the song was still loading) goes again once, and
    /// nothing is said: true.
    pub fn retry_refused_seek(self: &Arc<Self>) -> bool {
        let now = self.clock();
        let Some((n, ms, at)) = self.vars().last_seek.filter(|s| now - s.2 <= SEEK_RETRY_WINDOW_MS) else {
            return false;
        };
        let song = self.store.with(|s| s.track.as_ref().map(|t| t.id.clone()));
        self.later(SEEK_RETRY_MS, move |p| {
            // (sought again, another song, or no longer here meanwhile: that one stands)
            let stands = p.vars().last_seek.is_some_and(|s| s.0 == n);
            if !stands || !p.in_app_active() || p.store.with(|s| s.track.as_ref().map(|t| t.id.clone())) != song {
                return;
            }
            p.seek(ms + (p.clock() - at));
            // (once: a second refusal is said)
            p.vars().last_seek = None;
        });
        true
    }

    // ---- a play

    /// Plays `context` from the song `offset`; refused, the list `uris` from `index`. `here`: on the in-app player, whatever
    /// plays elsewhere.
    pub fn play_context(
        self: &Arc<Self>,
        context: &str,
        offset: Option<String>,
        uris: Vec<String>,
        index: i32,
        position_ms: i64,
        here: bool,
    ) {
        let from = offset.clone().filter(|o| is_playable_uri(o));
        let body = written(
            Object::new()
                .put("context_uri", context)
                .put_some("offset", from.map(|u| Object::new().put("uri", &*u)))
                .put_if(position_ms > 0, "position_ms", position_ms),
        );
        let nth = usize::try_from(index).ok().and_then(|i| uris.get(i).cloned());
        let one = offset.or(nth).filter(|u| is_playable_uri(u));
        let fallback = (!uris.is_empty()).then(|| uri_body(&uris, index, position_ms));
        self.vars().songs = uris;
        self.start_play(body, fallback, one.map(|u| uri_body(&[u], 0, position_ms)), here);
    }

    pub fn play_uris(self: &Arc<Self>, uris: Vec<String>, index: i32, position_ms: i64, here: bool) {
        let one: Vec<String> = usize::try_from(index)
            .ok()
            .and_then(|i| uris.get(i).cloned())
            .into_iter()
            .collect();
        let body = uri_body(&uris, index, position_ms);
        self.vars().songs = uris;
        self.start_play(body, None, Some(uri_body(&one, 0, position_ms)), here);
    }

    /// The next play goes to the in-app player: a shared playlist handed over from another Siren.
    pub fn play_next_here(&self) {
        let until = self.clock() + HERE_NEXT_MS;
        self.vars().here_until = until;
    }

    /// On the device the player shows playing, else here.
    fn start_play(self: &Arc<Self>, body: String, fallback: Option<String>, single: Option<String>, here: bool) {
        let now = self.clock();
        let (elsewhere, seq, here) = {
            let mut v = self.vars();
            let here = here || now < v.here_until;
            v.here_until = NEVER;
            let was_yielded = std::mem::replace(&mut v.yielded, false);
            (v.last_user_skip, v.user_skips) = (now, true);
            // (Spotify drops the repeat on a new play, the same song's too: it may be put back again)
            v.repeat_fixes = 0;
            v.lose_track();
            v.awaited = None;
            v.play_seq += 1;
            (v.reported.clone().filter(|_| !here && !was_yielded), v.play_seq, here)
        };
        let own = self.shell.page().id;
        let shown = self
            .store
            .with(|s| s.playback.playing && s.track.as_ref().is_some_and(|t| t.id.starts_with("spotify:")));
        let remote = elsewhere.filter(|d| shown && own.as_ref() != Some(&d.id));
        let play = Play {
            seq,
            body,
            fallback,
            single,
            fast_retry: true,
            allow_single: true,
            remote: None,
        };
        match remote {
            Some(r) => self.play_there(play, r),
            None => self.start_here(play, here),
        }
    }

    fn is_last(&self, seq: u64) -> bool {
        self.vars().play_seq == seq
    }

    /// For the device the player shows playing. An old answer is checked first (Spotify may still name a closed app): the
    /// play goes to the device that plays now, and here only when nothing does.
    fn play_there(self: &Arc<Self>, mut play: Play, remote: Device) {
        let now = self.clock();
        // (a Siren that is heard is there)
        let heard = self.shell.owner_says(&remote).is_some();
        let fresh = {
            let mut v = self.vars();
            v.sent_away = true;
            heard || now - v.answered_at <= REMOTE_FRESH_MS
        };
        self.show(|s, now| {
            s.playback.playing = true;
            s.playback.sought(0, now);
        });
        self.work(move |p| {
            let mut to = Some(remote.clone());
            if !fresh {
                let a = p.shell.player(true).flatten();
                p.answered();
                let own = p.shell.page().id;
                to = a
                    .filter(|a| a.playing)
                    .and_then(|a| a.device)
                    .filter(|d| own.as_ref() != Some(&d.id));
                if let Some(t) = to.as_ref().filter(|t| t.id != remote.id) {
                    p.vars().reported = Some(t.clone());
                    let output = output_of(Some(t), own.as_deref());
                    p.store.update(|s| s.output = output);
                }
            }
            if !p.is_last(play.seq) {
                return;
            }
            let Some(to) = to else {
                p.start_here(play, false);
                return;
            };
            p.shell.note(format!("play there {}", to.id));
            let checked = if fresh { "" } else { " (checked first)" };
            p.shell.log(format!("new play to {}{checked}", unnamed(&to)));
            let id = to.id.clone();
            play.fast_retry = false;
            play.remote = Some(to);
            p.send_play(play, Some(id));
        });
    }

    /// A play Spotify took for `remote` must show there soon, else it is said; it is not moved.
    fn confirm_there(self: &Arc<Self>, seq: u64, remote: &Device) {
        let seen = Arc::new(AtomicBool::new(false));
        for (ms, last) in [(REMOTE_CHECK_MS, false), (REMOTE_LAST_CHECK_MS, true)] {
            let (seen, remote) = (seen.clone(), remote.clone());
            self.later(ms, move |p| {
                p.work(move |p| {
                    if !p.is_last(seq) || p.yielded() || seen.load(Acquire) {
                        return;
                    }
                    if let Some(w) = p.shell.owner_says(&remote) {
                        let begun = w.playing && p.shows(&remote, &w);
                        seen.store(begun, Release);
                        // (or it is just being asked which song that is)
                        let asked = p.vars().unnamed.as_ref().is_some_and(|u| u.due.is_some());
                        if begun || (asked && !last) {
                            return;
                        }
                    }
                    let asked = p.clock();
                    let Some(a) = p.shell.player(true) else {
                        return;
                    };
                    p.answered();
                    let there = a
                        .as_ref()
                        .is_some_and(|a| a.playing && a.device.as_ref().is_some_and(|d| d.id == remote.id));
                    seen.store(there, Release);
                    if !there && !last {
                        return;
                    }
                    p.answer(a, asked);
                    if !there && p.is_last(seq) {
                        p.say(Problem::on(REMOTE_GONE, remote.name));
                    }
                });
            });
        }
    }

    /// On the in-app player: woken, waited for and named. `only`: never without a device, which would sound on the one
    /// active now (another Siren handed the song over).
    fn start_here(self: &Arc<Self>, play: Play, only: bool) {
        self.shell.page_wake();
        let (playing, id) = self
            .store
            .with(|s| (s.playback.playing, s.track.as_ref().map(|t| local(&t.id).to_owned())));
        let was_here = self.in_app_active() && playing;
        let asked = self.clock();
        {
            let mut v = self.vars();
            let was = v.last_page.as_ref();
            let was = was.map_or((String::new(), 0), |l| (l.track_id.clone(), l.position_ms));
            v.owed = Some((asked, was.0, was.1));
        }
        self.show(|s, now| {
            s.playback.playing = true;
            s.playback.sought(0, now);
        });
        self.when_ready(move |p| {
            if !p.is_last(play.seq) {
                return;
            }
            let page = p.shell.page();
            let Some(here) = page.clone().here() else {
                if page.running && !page.failed {
                    // (there but not registered in time: made again; the play never goes out with no device then)
                    let seq = play.seq;
                    p.recover("PUT", "/me/player/play", Some(play.body), true, move |p, e| {
                        p.recovered(seq, e)
                    });
                } else if only {
                    p.failed_play(Problem::of(0));
                } else {
                    p.send_play(play, None);
                }
                return;
            };
            let me = p.me(here.clone());
            {
                let mut v = p.vars();
                v.reported = Some(me);
                v.end_fade = None;
            }
            let token = p.token(move |p| p.send_play(play, Some(here)));
            p.shell.page_switch(was_here, id.as_deref().unwrap_or(""), token);
        });
    }

    fn recovered(self: &Arc<Self>, seq: u64, e: Option<Problem>) {
        match e {
            Some(e) => self.failed_play(e),
            None => self.played(seq, self.shell.page().id.as_deref()),
        }
    }

    /// A 404 of the in-app player is tried once more; then the list of songs, the one song tapped, and a player made
    /// again. No Premium, a lost sign-in and the request limit are said at once.
    fn send_play(self: &Arc<Self>, play: Play, id: Option<String>) {
        self.work(move |p| {
            if !p.is_last(play.seq) {
                return;
            }
            let path = with_device("/me/player/play", id.as_deref());
            p.shell.note(format!("play {path}"));
            let here = match &play.remote {
                Some(r) => Some(r.id.clone()),
                None => p.shell.page().here(),
            };
            let Some(e) = p.shell.send("PUT", &path, Some(&play.body)) else {
                p.played(play.seq, id.as_deref());
                if let Some(r) = &play.remote {
                    p.confirm_there(play.seq, r);
                }
                return;
            };
            if e.broken {
                p.failed_play(Problem::on(-1, e.reason));
                return;
            }
            if !p.is_last(play.seq) {
                return;
            }
            let says = |t: &str| t.to_lowercase().contains("premium");
            let premium = e.code == 403 && (says(&e.reason) || says(&e.message));
            let missing = e.code == 404;
            if let Some(r) = play.remote.as_ref().filter(|_| missing) {
                p.failed_play(Problem::on(REMOTE_GONE, &*r.name));
            } else if missing && play.fast_retry && id.is_some() && p.shell.page().ready {
                p.later(250, move |p| {
                    let play = Play {
                        fast_retry: false,
                        ..play
                    };
                    p.send_play(play, id);
                });
            } else if missing && play.fallback.is_none() {
                let seq = play.seq;
                p.recover("PUT", "/me/player/play", Some(play.body), false, move |p, e| {
                    p.recovered(seq, e)
                });
            } else if !missing && (e.code == 401 || e.code == 429 || premium) {
                p.failed_play(e.into());
            } else if let Some(body) = play.fallback {
                let play = Play {
                    body,
                    fallback: None,
                    fast_retry: false,
                    ..play
                };
                p.send_play(play, here);
            } else if let Some(body) = play.single.filter(|s| play.allow_single && *s != play.body) {
                let play = Play {
                    seq: play.seq,
                    body,
                    fallback: None,
                    single: None,
                    fast_retry: false,
                    allow_single: false,
                    remote: play.remote,
                };
                p.send_play(play, here);
            } else {
                p.failed_play(e.into());
            }
        });
    }

    /// Spotify took play `seq` on `id`.
    fn played(self: &Arc<Self>, seq: u64, id: Option<&str>) {
        if !self.is_last(seq) {
            return;
        }
        if id.is_some() && id == self.shell.page().id.as_deref() {
            self.check_sound(seq);
        } else if self.asked_repeat() != Repeat::Off {
            // (Spotify drops the repeat on a new play; the in-app player's own state says so, another device's comes late)
            self.later(250, move |p| {
                if p.is_last(seq) && !p.yielded() {
                    p.send_repeat(p.asked_repeat(), false);
                }
            });
        }
    }

    fn check_sound(self: &Arc<Self>, seq: u64) {
        let sent = self.clock();
        self.later(SOUND_WAIT_MS, move |p| {
            if p.is_last(seq) && p.vars().sound_at < sent && p.playing() {
                p.failed_play(Problem::on(NO_SOUND, p.shell.page_error()));
            }
        });
    }

    /// Runs `r` once the in-app player is there, or can't be, or it took too long.
    fn when_ready(self: &Arc<Self>, r: impl FnOnce(&Arc<Self>) + Send + 'static) {
        fn over(p: &Page) -> bool {
            p.ready || p.failed || !p.running
        }
        fn look(p: &Arc<Spotify>, until: i64, r: Job) {
            if over(&p.shell.page()) || p.clock() >= until {
                r(p);
            } else {
                p.later(READY_LOOK_MS, move |p| look(p, until, r));
            }
        }
        if over(&self.shell.page()) {
            r(self);
            return;
        }
        let until = self.clock() + READY_WAIT_MS;
        self.later(READY_LOOK_MS, move |p| look(p, until, Box::new(r)));
    }

    /// Said, and what Spotify really plays is shown again.
    fn failed_play(self: &Arc<Self>, p: Problem) {
        self.say(p);
        self.refresh(true);
    }

    fn sent(&self, method: &str, path: &str, body: Option<&str>) -> Option<Problem> {
        self.shell.send(method, path, body).map(Problem::from)
    }

    /// No active device: the in-app player if Spotify lists it; else one made anew, the request to its new id, and if
    /// Spotify still knows none, a transfer to it and the request again. Never another device. `restart`: made again even
    /// if it has no id yet.
    fn recover(
        self: &Arc<Self>,
        method: &'static str,
        path: &str,
        body: Option<String>,
        restart: bool,
        done: impl FnOnce(&Arc<Self>, Option<Problem>) + Send + 'static,
    ) {
        let path = without_device(path);
        let done: Played = Box::new(done);
        self.work(move |p| {
            let list = p.shell.devices();
            let page = p.shell.page();
            let mine = page
                .clone()
                .here()
                .filter(|m| !restart && list.iter().any(|d| d.id == *m));
            if let Some(mine) = mine {
                p.vars().last_recovery = "listed";
                let e = p.sent(method, &with_device(&path, Some(&mine)), body.as_deref());
                done(p, e);
                p.refresh_later(1_200);
                return;
            }
            if page.failed || !page.running {
                p.vars().last_recovery = "none";
                done(p, Some(Problem::of(0)));
                return;
            }
            p.say(Problem::of(STARTING));
            if restart || p.shell.page().id.is_some() {
                p.shell.page_restart();
            }
            p.when_ready(move |p| {
                let Some(id) = p.shell.page().here() else {
                    p.vars().last_recovery = "none";
                    done(p, Some(Problem::of(0)));
                    return;
                };
                p.work(move |p| p.recover_on(&id, method, &path, body, done));
            });
        });
    }

    /// The request to the in-app player made anew.
    fn recover_on(self: &Arc<Self>, id: &str, method: &'static str, path: &str, body: Option<String>, done: Played) {
        let path = with_device(path, Some(id));
        let e = self.sent(method, &path, body.as_deref());
        if e.as_ref().is_none_or(|e| e.code != 404) {
            self.vars().last_recovery = "restarted";
            done(self, e);
            self.refresh_later(1_200);
            return;
        }
        self.vars().last_recovery = "restarted+transfer";
        if let Some(e) = self.sent("PUT", "/me/player", Some(&move_body(id, false))) {
            done(self, Some(e));
            return;
        }
        self.later(RETRY_AFTER_TRANSFER_MS, move |p| {
            p.work(move |p| {
                let e = p.sent(method, &path, body.as_deref());
                done(p, e);
                p.refresh_later(1_200);
            });
        });
    }

    // ---- the devices

    /// The picker read the devices: another one active than the player shows is taken at once, and asked about.
    pub fn device_list(self: &Arc<Self>, all: Vec<Device>) {
        let page = self.shell.page();
        let active = all.into_iter().find(|d| d.active);
        let Some(active) = active else {
            return;
        };
        {
            let mut v = self.vars();
            if v.yielded || v.transfer_to.is_some() || v.reported.as_ref().is_some_and(|r| r.id == active.id) {
                return;
            }
            // (the in-app player said nothing yet: its own state says when it plays)
            if page.id.as_ref() == Some(&active.id) && !page.ready {
                return;
            }
            v.reported = Some(active.clone());
        }
        let output = output_of(Some(&active), page.id.as_deref());
        self.store.update(|s| s.output = output);
        self.refresh(true);
    }

    /// The player was opened while a song plays elsewhere: another device that took it is named.
    pub fn shown(self: &Arc<Self>) {
        if !self.yielded() && !self.in_app_active() && !self.session_takes() && self.vars().reported.is_some() {
            self.look(false);
        }
    }

    /// The user picked this phone: playback comes to the in-app player once it is there.
    pub fn take_here(self: &Arc<Self>, play: bool) {
        self.when_ready(move |p| {
            if let Some(id) = p.shell.page().here() {
                let me = Device {
                    active: false,
                    ..p.me(id)
                };
                p.transfer(me, play, None);
            }
        });
    }

    /// The user picked `d`: playback moves there, and the player names it at once. Spotify's answers naming another device
    /// are ignored for a while; then the real state is shown and it is said. `refused`: told instead when Spotify refuses.
    pub fn transfer(self: &Arc<Self>, d: Device, play: bool, refused: Option<u64>) {
        let own = self.shell.page().id;
        let here = own.as_ref() == Some(&d.id);
        let now = self.clock();
        let to: Moving = Arc::new(d);
        {
            let mut v = self.vars();
            v.sent_away = !here;
            v.yielded = false;
            v.late_transfer = None;
            v.transfer_play = play;
            v.waking = None;
            v.reported = Some((*to).clone());
            v.lose_track();
            v.awaited = None;
            v.transfer_to = Some(to.clone());
            v.transfer_until = now + TRANSFER_CONFIRM_MS;
        }
        let output = output_of(Some(&to), own.as_deref());
        self.show(|s, _| s.output = output);
        let who = if here { "this phone".into() } else { unnamed(&to) };
        self.shell.log(format!("transfer to {who} play={play}"));
        let asked = to.clone();
        self.work(move |p| {
            let e = p.sent("PUT", "/me/player", Some(&move_body(&asked.id, play)));
            let word = e.as_ref().map_or("ok".into(), |e| format!("{} {}", e.code, e.detail));
            p.shell.log(format!("transfer answer {word}"));
            let Some(e) = e else {
                return;
            };
            {
                let mut v = p.vars();
                if !same(&v.transfer_to, &asked) {
                    return;
                }
                v.transfer_to = None;
            }
            match refused {
                Some(ticket) => {
                    p.shell.refused(ticket);
                    p.refresh(true);
                }
                None => p.failed_play(Problem {
                    code: TRANSFER_FAILED,
                    detail: asked.name.clone(),
                    message: e.message,
                    reason: e.detail,
                }),
            }
        });
        for ms in [1_500, 4_000, 8_000, TRANSFER_CONFIRM_MS] {
            let to = to.clone();
            self.later(ms, move |p| {
                let still = same(&p.vars().transfer_to, &to);
                if still {
                    p.refresh(true);
                }
            });
        }
        // (it may still arrive late: an answer naming it is then simply taken)
        self.later(TRANSFER_LATE_MS, move |p| {
            let late = {
                let mut v = p.vars();
                let late = same(&v.late_transfer, &to);
                if late {
                    v.late_transfer = None;
                }
                late
            };
            if late {
                p.refresh(true);
            }
        });
    }
}
