//! The link as this device has it: who is in reach, handing what plays from one Siren to another, and this device as
//! another's remote.
//!
//! It runs while the app is on screen or something plays here (or this device is a remote, or is watched by one), and ends
//! [`IDLE_MS`] after that. Everything is done on the app's main thread, one thing after the other: what comes from inside
//! another call, or from a thread of the link's own, waits for its turn ([`Link::work`]).

use crate::acct::Wiped;
use crate::find::Sought;
use crate::here::Here;
use crate::hub::{Hub, Out, TICK_MS, Way};
use crate::lane::{self, Lanes, Lender, Route, Trouble, What};
use crate::net::{Carrier, Door, Guest, Lines, Said, begun, dial, dials, peer_id, service_name};
use crate::seal::Seal;
use crate::session::{self, Now};
use crate::share::{Share, Thing};
use crate::wire::{LANE, Peer, Plays, Session, Stamp, moved};
use crate::{code, pair, random};
use siren_play::Store;
use siren_play::host::Far;
use siren_play::song::PhoneSong;
use siren_play::spotify;
use siren_play::state::{Quality, Repeat, State};
use siren_sync::entry::Playlist;
use siren_text::json::{Object, Value};
use std::collections::{BTreeSet, HashMap, HashSet, VecDeque};
use std::io;
use std::net::{SocketAddr, TcpStream};
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, Ordering::*};
use std::sync::{Arc, Mutex, MutexGuard, OnceLock, PoisonError, TryLockError, Weak};
use std::thread;

mod acct;
mod add;
mod follow;
pub use add::ADD_ANSWER_MS;
mod hand;
mod pairing;
mod parcel;
mod places;
mod reach;
mod rest;

pub use acct::{Passing, Taking};
pub use parcel::{Kept, PARCEL_MAX, Parcel, ParcelState};
pub use places::{PROVE_MS, Typed};
pub use reach::LOOK_MS;
pub use rest::REST_MS;

/// How [`Status::problem`] begins when it is about another device's clock.
pub const CLOCK: &str = "clock: ";

pub const IDLE_MS: i64 = 60_000;
/// A hand-over waits this long for the other device's "got"; nothing changes here without it.
pub const GOT_MS: i64 = 5_000;
/// A remote waits this long for the device it controls to say that its song went where the remote asked.
pub const MOVE_MS: i64 = 12_000;
pub const STATE_EVERY_MS: i64 = 10_000;
/// Changes one after another go to the watchers together.
/// The other device has this long to dial when that is its part, before this one does.
pub const TURN_MS: i64 = 3_000;
/// The ticks of a device that is on for the others alone.
const REST_TICK_MS: i64 = 4 * TICK_MS;
const STATE_SOON_MS: i64 = 250;
/// A state from before a button does not undo what is shown of it for this long; then it is as the other device says.
pub const HELD_MS: i64 = 2_000;
/// The device this one is the remote of, shown playing, is gone after this long without a word: two states missed. (A phone
/// that leaves the Wi-Fi closes nothing; the hub's own watch takes up to a minute to see it.)
pub const QUIET_MS: i64 = 25_000;
const HEAR_EVERY_MS: i64 = 5_000;
/// After another Siren's playback changed, Spotify needs a moment to name the device it plays on now.
const MOVED_ASK_MS: i64 = 1_500;
/// A song this near to where it was told to be is not told of again.
const PLACE_NEAR_MS: i64 = 1_000;
/// A volume that is being changed is told of this often.
const VOLUME_MS: i64 = 300;
/// What the device playing says of its volume may be from before the user moved it here this long.
const VOLUME_MINE_MS: i64 = 1_000;
/// A song handed over that does not start within this is not put to its time any more, and goes back to the device it came
/// from.
pub const START_MS: i64 = 20_000;
/// A device that handed its song over, and hears no word of it for this long, looks for itself whether it is there.
pub const NO_WORD_MS: i64 = START_MS + 10_000;
/// A hand-over without an answer is finished after all when the other device is heard to play the song within this.
pub const UNSURE_MS: i64 = 60_000;
/// A remote that followed a song here may come this long after that song went back.
const LATE_MS: i64 = 10_000;
/// A device that was lost is told to stop when it is back within this, and its song went on here.
const WENT_ON_MS: i64 = 6 * 3_600_000;
/// An app that is opened again is the remote it was this long before, at the most.
const BEFORE_MS: i64 = 12 * 3_600_000;
/// Every so often a remote writes down that it still is one: an app is closed without a word.
const KEEP_MS: i64 = 5 * 60_000;
/// After another song plays, until the ones near it that could not be had are looked for once more.
const LOOK_AGAIN_MS: i64 = 1_000;
/// The link goes on this long after another device last read a song from here: it plays there, and wants the next piece.
pub const LENT_MS: i64 = 10 * 60_000;
/// A device that follows another by itself is as it was before when nothing sounded there for this long (chosen for the user).
pub const UNFOLLOW_MS: i64 = 10 * 60_000;
/// The hand-overs remembered, so that one that comes again does not start again.
const TAKEN: usize = 32;

/// What a device announces on the network and looks for there.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum Service {
    /// A Siren of a group.
    Siren,
    /// A Siren showing a pairing code.
    Pairing,
}

/// Said to the person.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Note {
    HandFailed(String),
    /// The song handed over did not start there and plays on here.
    CameBack(String),
    /// A new play of this remote can't be played there.
    NotThere(String),
    /// The same, since the device that has its file (its id) is not in reach.
    AwayThere(String),
    /// Songs this remote put into its queue are in it (`true`: right after its song).
    Added(bool),
    /// They are not: it could not take them, or did not answer.
    NotAdded(String),
    /// Its Siren is too old to take songs into its queue.
    NeedsNew(String),
    NothingPlayable,
    /// So many songs of the queue handed over here can't be played here now; what can plays.
    Missing(usize),
    /// The queue is too long: so many of its songs went over, of so many.
    Cut(usize, usize),
    Lost(String),
    /// Songs sent to be kept, or kept here, came to an end.
    Parcel(Parcel),
}

/// What the app tells of itself.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct About {
    pub name: String,
    pub form: String,
    pub app: String,
    pub spotify_device: String,
    pub spotify_name: String,
}

/// The app and the system around the link.
pub trait Shell: Lender {
    /// A line for the self-test's record: what a remote started, what was sent, what began where. Song titles, and of a device
    /// the first letters of its id, never its name.
    fn log(&self, _line: String) {}
    fn wall(&self) -> i64;
    /// Monotonic (ms).
    fn clock(&self) -> i64;
    /// Calls [`Link::due`] with `token` in `ms`, on the main thread.
    fn later(&self, ms: i64, token: u64);
    /// Calls [`Link::work`] on the main thread. From any thread.
    fn wake(&self);

    /// Switched on, in a group, let onto the network, and the app not at rest.
    fn allowed(&self) -> bool;
    fn on_screen(&self) -> bool;
    /// The system lets the app run on though nobody uses it, so the link stays on for the others: the user switched that on,
    /// or a pause is not long ago.
    fn stays(&self) -> bool;
    /// Others may dial this device: it opens a port and is announced. Without that it finds the others all the same and does
    /// all the dialling itself, for a system that asks the person about every program with an open port.
    fn listens(&self) -> bool;
    fn about(&self) -> About;
    /// What this device's own Spotify player gets its song in; None: not known (yet).
    fn spotify_quality(&self) -> Option<Quality>;
    /// And that player's volume on Spotify Connect, 0 to 100; -1: not known.
    fn spotify_volume(&self) -> i32;
    /// How loud what plays here is, 0 to 100, as this device's own volume bar has it; -1: it can't be told.
    fn volume(&self) -> i32;
    /// A remote of this device makes it so loud.
    fn set_volume(&self, pct: i32);
    fn secret(&self) -> Option<Vec<u8>>;
    /// Keeps the group's secret, in place of any before, and switches the link on.
    fn keep_secret(&self, secret: &[u8]);
    /// What [`Shell::remember`] was given last, also before the app was closed; "": nothing.
    fn remembered(&self) -> String;
    /// Whose remote this device is, kept for when the app is opened again; "": nobody's.
    fn remember(&self, remote: &str);
    /// What [`Shell::keep_places`] was given last, also before the app was closed; "": nothing.
    fn places(&self) -> String;
    /// Where the other devices were reached, and this one listened.
    fn keep_places(&self, places: &str);

    /// Announces `name` at `port`; [`Link::trouble`] when it can't.
    fn announce(&self, what: Service, name: &str, port: u16);
    /// Looks (again) for others: [`Link::found`], [`Link::lost`].
    fn look(&self, what: Service);
    /// No longer announces it nor looks for it.
    fn quiet(&self, what: Service);
    /// Where a found name is; may take seconds. From a thread of the link's own, one at a time.
    fn resolve(&self, what: Service, name: &str) -> Option<SocketAddr>;

    fn say(&self, n: Note);
    /// [`Link::now`] is another.
    fn changed(&self);
    /// The song of this device's library with the player's id "local:<id>", when it can be played now. This and the next two
    /// from a thread of the link's own.
    fn file(&self, id: &str) -> Option<PhoneSong>;
    fn files(&self) -> Vec<PhoneSong>;
    /// The same song on YouTube Music.
    fn on_ytm(&self, title: &str, artist: &str, duration_ms: i64) -> Option<PhoneSong>;
    /// `s` is to be played from another device's file: the app keeps it among the songs it can find by their ids, and says
    /// it with its picture.
    fn borrowed(&self, s: PhoneSong) -> PhoneSong;

    // ---- songs to be kept here, from a thread of the link's own

    /// Where their half-fetched files stand; None: there is no place.
    fn parts(&self) -> Option<PathBuf>;
    /// Bytes free where they are kept.
    fn free(&self) -> i64;
    /// Puts the whole file among the songs of this device; false when that fails. The file goes from where it was, or is
    /// taken away after this.
    fn keep(&self, k: &Kept) -> bool;

    /// The user's sign-ins from `from`, as the app there packed them: what it does with them goes back with [`Link::took`] and
    /// `id`.
    fn sign_ins_came(&self, from: Peer, id: &str, piece: &[u8]);
}

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub enum Pairing {
    #[default]
    Idle,
    /// This device shows `code` until `until` (the monotonic clock).
    Showing {
        code: String,
        until: i64,
    },
    /// Looking for the device that shows the typed code.
    Joining,
    /// Another device has the group from this one (`added`), or this one from another.
    Done {
        added: bool,
    },
    Expired,
    Failed,
}

/// What the screens show of the link.
#[derive(Debug, Clone, Default, PartialEq)]
pub struct Status {
    /// The user's other Sirens in reach.
    pub peers: Vec<Peer>,
    pub running: bool,
    /// The device this one is the remote of.
    pub remote: Option<Peer>,
    /// It went away: what is shown is what was last heard of it.
    pub lost: bool,
    /// It went away, and an open player, which showed it, is to close.
    pub left: bool,
    /// How loud it is, 0 to 100; -1: it does not say, or is gone.
    pub volume: i32,
    /// Another device is this one's remote: it is to hear of this one's volume ([`Link::volume_changed`]).
    pub watched: bool,
    pub pairing: Pairing,
    /// A song is on its way to another device or plays there from here, songs go to be kept, or a pairing or an exchange of
    /// sign-ins goes on.
    pub busy: bool,
    /// Songs sent to be kept on another device, or coming here, the newest last; those that ended stay until they were seen.
    pub parcels: Vec<Parcel>,
    /// What went wrong on the network last, "" nothing. With "clock: " another device's clock is that far from this one's, and
    /// the two do not hear each other.
    pub problem: String,
    /// The devices, by their ids, whose clock is too far from this one's for the two to hear each other.
    pub other_time: Vec<String>,
    /// Those not in reach that may be in a moment: they were just now, or their names were just found.
    pub coming: Vec<String>,
    /// The link has looked for [`LOOK_MS`]: who is not in reach by now is not to be found here.
    pub looked: bool,
    /// There is a network to look in.
    pub wifi: bool,
    /// Where others can dial this device; 0: they can't.
    pub port: u16,
    /// What became of the address typed last ([`Link::reach_at`]).
    pub typed: Typed,
    /// The user's sign-ins on their way from here to another device, and from another to here.
    pub passing: Passing,
    pub taking: Taking,
    /// The song this device was on before it became a remote, which [`Link::own_again`] plays; "": none.
    pub kept: String,
    /// It is a remote because the other device began, not because its user picked that one.
    pub by_itself: bool,
    /// What began last on the user's devices, and what this one did then, for the self-test.
    pub trail: Vec<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
enum Due {
    /// Nothing sounds on the device this one follows by itself.
    Unfollow,
    /// A song asked for here sounds by now, or does not come.
    Loads,
    Idle,
    /// Ask Spotify where it plays now.
    AskMoved,
    TellVolume,
    PushState,
    /// A button pressed here was waited for long enough.
    Believe,
    /// The remotes of this device are to hear how loud it is.
    PushVolume,
    /// The volume moved here last goes to the device playing.
    SendVolume,
    /// What the device playing says of its volume holds again.
    VolumeHeard,
    HandFailed,
    /// A hand-over without an answer is over for good.
    Unsure,
    /// The song handed over here is due to play by now.
    NotStarted,
    /// The device the song went to says nothing of it.
    NoWord,
    Hear,
    MoveFailed,
    PairExpired,
    PairNotFound,
    /// Nobody of the group answers at the typed address.
    NotThere,
    Tick,
    /// A device that stays on did not dial: this one does.
    TheirTurn,
    Settle,
    /// Songs of the queue that could not be had are near their turn.
    LookAgain,
    /// The next songs of the queue handed over here are to be asked for.
    Fill,
    /// They are there, and the song that begins may sound by now.
    PutIn,
    /// What plays here is to be handed on, and waited long enough for them.
    Rest,
    /// A queue that was handed over is not asked for any more.
    Given,
    /// A remote is to ask for the queue of the device playing.
    AskWhole,
    /// Songs put into the queue of the device playing were not answered.
    Adds,
    /// A device that songs go to, or come from, did not come back.
    ParcelLost,
    PassExpired,
    /// The device the sign-ins went to says nothing of them.
    PassUnsure,
    TakeNotFound,
    /// What is said of a device that is not in reach is another by now.
    Reach,
}

/// Why a song goes to another device.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum Why {
    /// That device was picked here: this one becomes its remote.
    Picked,
    /// It asked for its song back: this one is nobody's remote after it.
    Back,
    /// A remote of this device asked for it: this one stays empty and that remote follows the song.
    Sent,
    /// A new play of this device, which is its remote.
    Play,
}

/// A song on its way to another device.
struct Handing {
    hid: String,
    to: Peer,
    session: Session,
    why: Why,
    /// [`Here::starts`] as it went (and, once it is given away, after that): another number, and something was started here
    /// since.
    starts: u64,
    /// The song that plays on here until the answer.
    song: Option<String>,
    /// That device has a new way here since: what it was sent may have come, and only the answer not.
    new_way: bool,
}

/// A song handed over here, until it plays.
struct Came {
    from: Peer,
    hid: String,
    /// [`Here::starts`] and [`Here::pauses`] when it came.
    starts: u64,
    pauses: u64,
    /// A new play of a remote of this device.
    far: bool,
    /// It was asked for by this device, until then the remote of `from`.
    back: bool,
    /// Who were this device's remotes before.
    others: Vec<String>,
    /// When a player here was told to play it (the monotonic clock).
    tried: Option<i64>,
}

/// A song from another device that was started here and is to be put to its time once it plays.
struct Starting {
    id: String,
    /// The play itself started there.
    placed: bool,
    ms: i64,
    playing: bool,
    /// None: it stays as this device has it.
    shuffle: Option<bool>,
    repeat: Option<Repeat>,
    since: i64,
}

/// The song of a device that was lost goes on here.
struct WentOn {
    /// That device, the song it was at, and when (the monotonic clock).
    from: String,
    title: String,
    at: i64,
}

/// Whose remote this device was last, and until when at the least (the wall clock).
struct Before {
    id: String,
    at: i64,
}

struct Remote {
    peer: Peer,
    /// Its last state.
    last: Option<Session>,
    /// What it was given, or had when this device became its remote: a state names the songs that come next and none of those
    /// before. On the song of the last state; None: another queue plays there.
    whole: Option<Session>,
    /// The last of its states that came.
    stamp: Stamp,
    /// A button whose effect is shown already, until a state of after it comes.
    held: Option<Held>,
    /// The queue there on its way here, and the one that was asked for last.
    asking: Option<rest::Fetch>,
    asked: String,
    lost: bool,
    /// What is shown of it is playing; None: nothing is shown of it yet.
    shown: Option<bool>,
    /// Since when it is shown playing without a break: its silence counts from here at the earliest.
    playing_from: i64,
    volume: Volume,
    /// It was not picked: this device follows it ([`follow`]).
    by_itself: bool,
}

struct Held {
    /// The button's number, and how long that one is waited for (the monotonic clock).
    n: i64,
    until: i64,
    /// What the device playing said last meanwhile.
    said: Option<Session>,
}

/// The volume of the device playing, as its remote has it.
#[derive(Clone, Copy)]
struct Volume {
    /// 0 to 100; -1: it does not say.
    shown: i32,
    /// As it said last.
    said: i32,
    /// Moved here, and still to be sent.
    due: bool,
}

impl Volume {
    const NONE: Self = Self {
        shown: -1,
        said: -1,
        due: false,
    };
}

/// The network, while the link runs.
struct Net {
    /// None: this device only dials ([`Shell::listens`]).
    door: Option<Arc<Door>>,
    /// Its own in every run: what a thread of a run that is over still brings is told by it.
    lines: Arc<Lines>,
    group: String,
    /// The group's devices seen on the Wi-Fi, by id: the names they are announced under.
    seen: HashMap<String, String>,
    dialing: HashSet<String>,
    /// Where the ways this device dialled go.
    dialled: HashMap<Way, SocketAddr>,
    /// The ones others dialled.
    guests: HashMap<Way, Guest>,
    /// How often who is not in reach was dialled.
    rounds: u32,
}

impl Net {
    fn is(&self, run: &Weak<Lines>) -> bool {
        Arc::as_ptr(&self.lines) == run.as_ptr()
    }
}

#[derive(PartialEq, Default)]
struct Sent {
    track: Option<String>,
    playing: bool,
    shuffle: bool,
    repeat: Option<Repeat>,
    place: Option<String>,
    seek_mark: i32,
    next: Vec<String>,
    /// (known a moment after the song starts: said again then)
    quality: Option<Quality>,
}

impl Sent {
    fn of(st: &State, own_spotify: Option<Quality>) -> Self {
        Self {
            track: st.track.as_ref().map(|t| t.id.clone()),
            playing: st.playback.playing,
            shuffle: st.shuffle,
            repeat: Some(st.repeat),
            place: st.context.uri.clone(),
            seek_mark: st.playback.seek_mark,
            next: st.up_next.iter().take(3).map(|t| t.id.clone()).collect(),
            quality: session::quality_of(st, own_spotify),
        }
    }
}

struct Desk {
    me: Arc<Shared>,
    hub: Option<Hub>,
    carrier: Option<Arc<dyn Carrier>>,
    net: Option<Net>,
    last_way: Way,
    problem: String,
    /// The device whose clock `problem` is about.
    off: Vec<String>,
    reach: reach::Reach,
    places: places::Places,
    /// The address typed, until somebody there is known, and the connection to it once there is one.
    trying: Option<(SocketAddr, Option<Way>)>,
    typed_at: Typed,
    peers: Vec<Peer>,
    /// The Sirens whose playback changed since Spotify was asked about it.
    moved: HashSet<String>,
    /// The place last told of the song on this device's own Spotify player: that it played, the seeks until then.
    told: Option<(Plays, bool, i32)>,
    /// The devices in reach that the share was told of.
    met: HashSet<String>,
    /// The devices that are this one's remotes.
    watchers: Vec<String>,
    /// The last button of each of them that was carried out here.
    carried_out: HashMap<String, i64>,
    /// This run of the link, and how many states it sent.
    boot: String,
    rev: i64,
    /// The name of what was handed over here, or asked for by a remote, until another list was started here ([`Here::lists`]).
    session: Option<(String, u64)>,
    /// The number of the last button of this device as a remote.
    button: i64,
    sent: Sent,
    /// The volume in the last state that was sent.
    sent_volume: i32,
    was_playing: bool,
    handing: Option<Handing>,
    /// A hand-over that had no answer in time, and one that was answered, until the other device says that the song plays.
    unsure: Option<Handing>,
    gave: Option<Handing>,
    came: Option<Came>,
    /// The device a song that could not play here went back to, and when.
    sent_back: Option<(String, i64)>,
    taken: VecDeque<String>,
    /// Songs this remote put into the queue of the device playing, until that answers.
    adding: VecDeque<add::Adding>,
    adds: u64,
    /// When it is looked at next whether the link is wanted (the monotonic clock).
    idle_at: i64,
    /// The askings of remotes for songs into the queue here, and what came of each; None: it is still looked through.
    added: VecDeque<(String, Option<bool>)>,
    /// Another number for every song handed over to be started here, and when this device goes on as a remote.
    turn: u64,
    starting: Option<Starting>,
    settling: Option<Starting>,
    /// The songs handed over here that only keep their places in the queue and are still to be looked for, and the song that
    /// played when they were looked through last.
    sought: Vec<Sought>,
    sought_on: Option<String>,
    filling: Option<rest::Filling>,
    given: VecDeque<rest::Given>,
    remote: Option<Remote>,
    /// As [`Shell::remember`] has it: whose remote this device is, or was when its app was closed, until the user wants
    /// something else.
    before: Option<Before>,
    /// [`Here::starts`] when the app was opened.
    starts: u64,
    went_on: Option<WentOn>,
    follow: follow::Follow,
    /// The song that was put by here when this device became a remote ([`Here::put_by`]).
    kept: Option<String>,
    left: bool,
    /// The device this remote asked to have the song handed to (itself: handed back), until the device playing says it went.
    moving: Option<String>,
    pairing: Pairing,
    /// The pairing going on, by number, and the port it listens on.
    pair: Option<(u64, Option<Arc<Door>>)>,
    last_pair: u64,
    /// The one device a typed code is tried on was found.
    exchanging: bool,
    typed: String,
    timers: HashMap<Due, u64>,
    last_token: u64,
    parcels: Vec<parcel::Moving>,
    passing: Passing,
    gift: Option<acct::Gift>,
    taking: Taking,
    want: Option<acct::Want>,
    last_acct: u64,
    tried: acct::Tried,
}

type Job = Box<dyn FnOnce(&mut Desk) + Send>;

/// What every thread of the link may use.
struct Shared {
    my_id: String,
    shell: Arc<dyn Shell>,
    here: Arc<dyn Here>,
    store: Arc<Store>,
    jobs: Mutex<VecDeque<Job>>,
    now: Mutex<Status>,
    /// When something was heard last of each device in reach (wall clock).
    heard: Mutex<HashMap<String, i64>>,
    is_remote: AtomicBool,
    resolving: Mutex<()>,
    share: OnceLock<Share>,
    lanes: Lanes,
    /// Songs are fetched to be kept one after another.
    fetching: Mutex<()>,
}

fn hold<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

impl Shared {
    /// From a thread of the link's own.
    fn post(&self, job: impl FnOnce(&mut Desk) + Send + 'static) {
        hold(&self.jobs).push_back(Box::new(job));
        self.shell.wake();
    }

    fn times(&self) -> Now<'_> {
        Now {
            wall: self.shell.wall(),
            clock: self.shell.clock(),
            device: &self.my_id,
        }
    }

    /// Only one name is looked up at a time: older systems take no more.
    fn resolve(&self, what: Service, name: &str) -> Option<SocketAddr> {
        let _one = hold(&self.resolving);
        self.shell.resolve(what, name)
    }
}

pub struct Link {
    desk: Mutex<Desk>,
    shared: Arc<Shared>,
}

/// A device's id for the group: random, kept by the app.
pub fn new_id() -> String {
    const SIGNS: &[u8; 36] = b"abcdefghijklmnopqrstuvwxyz0123456789";
    // (of 256 numbers the first 252 are seven of each sign)
    let mut id = String::new();
    while id.len() < 12 {
        let some: [u8; 16] = random();
        let fair = some.iter().filter(|n| **n < 252);
        id.extend(fair.take(12 - id.len()).map(|n| char::from(SIGNS[usize::from(n % 36)])));
    }
    id
}

fn one_of(n: usize) -> usize {
    (u64::from_le_bytes(random()) % n.max(1) as u64) as usize
}

impl Link {
    pub fn new(my_id: String, shell: Arc<dyn Shell>, here: Arc<dyn Here>, store: Arc<Store>) -> Self {
        let shared = Arc::new_cyclic(|me: &Weak<Shared>| {
            let (me, time) = (me.clone(), shell.clone());
            let tell = move |peer: &str, word: &str| {
                let (Some(me), to, word) = (me.upgrade(), peer.to_owned(), word.to_owned()) else {
                    return;
                };
                me.post(move |d| {
                    d.talk(|h, now| h.send(&to, LANE, Object::new().put("w", word), now));
                });
            };
            Shared {
                lanes: Lanes::new(&my_id, shell.clone(), Box::new(move || time.clock()), Box::new(tell)),
                my_id,
                shell,
                here,
                store,
                jobs: Mutex::default(),
                now: Mutex::default(),
                heard: Mutex::default(),
                is_remote: AtomicBool::new(false),
                resolving: Mutex::default(),
                share: OnceLock::new(),
                fetching: Mutex::default(),
            }
        });
        let desk = Desk {
            me: shared.clone(),
            hub: None,
            carrier: None,
            net: None,
            last_way: 0,
            problem: String::new(),
            off: Vec::new(),
            reach: reach::Reach::default(),
            places: places::Places::default(),
            trying: None,
            typed_at: Typed::Idle,
            peers: Vec::new(),
            moved: HashSet::new(),
            told: None,
            met: HashSet::new(),
            watchers: Vec::new(),
            carried_out: HashMap::new(),
            boot: new_id(),
            rev: 0,
            session: None,
            // (higher than any before the app was started again)
            button: shared.shell.wall(),
            sent: Sent::default(),
            sent_volume: -1,
            was_playing: false,
            handing: None,
            unsure: None,
            gave: None,
            came: None,
            sent_back: None,
            taken: VecDeque::new(),
            adding: VecDeque::new(),
            adds: 0,
            idle_at: 0,
            added: VecDeque::new(),
            turn: 0,
            starting: None,
            settling: None,
            sought: Vec::new(),
            sought_on: None,
            filling: None,
            given: VecDeque::new(),
            remote: None,
            before: Before::read(&shared.shell.remembered()),
            starts: shared.here.starts(),
            went_on: None,
            follow: follow::Follow::default(),
            kept: None,
            left: false,
            moving: None,
            pairing: Pairing::Idle,
            pair: None,
            last_pair: 0,
            exchanging: false,
            typed: String::new(),
            timers: HashMap::new(),
            last_token: 0,
            parcels: Vec::new(),
            passing: Passing::Idle,
            gift: None,
            taking: Taking::Idle,
            want: None,
            last_acct: 0,
            tried: acct::Tried::default(),
        };
        Self {
            desk: Mutex::new(desk),
            shared,
        }
    }

    // ---- what may be asked at any time, from inside a call too

    pub fn my_id(&self) -> &str {
        &self.shared.my_id
    }

    pub fn is_remote(&self) -> bool {
        self.shared.is_remote.load(Acquire)
    }

    pub fn now(&self) -> Status {
        hold(&self.shared.now).clone()
    }

    // ---- the songs of the user's other devices, from any thread; these wait for the network

    /// Device `peer` is in reach and lends its songs.
    pub fn lends(&self, peer: &str) -> bool {
        self.shared.lanes.is_there(peer)
    }

    /// The song `id` of `peer`'s library ([`Lender`]) as it is there.
    pub fn stat(&self, peer: &str, what: What, id: &str) -> Result<lane::About, Trouble> {
        self.shared.lanes.stat(peer, what, id)
    }

    /// Bytes of it from `at` on into `buf`: how many, 0 at the end; they may come back short.
    pub fn read(&self, peer: &str, what: What, id: &str, at: i64, buf: &mut [u8]) -> Result<usize, Trouble> {
        self.shared.lanes.read(peer, what, id, at, buf)
    }

    // ---- what the app does (all on the main thread)

    fn run(&self, job: impl FnOnce(&mut Desk) + Send + 'static) {
        hold(&self.shared.jobs).push_back(Box::new(job));
        self.work();
    }

    /// Does what waits, unless that is being done.
    pub fn work(&self) {
        while !hold(&self.shared.jobs).is_empty() {
            let mut d = match self.desk.try_lock() {
                Ok(d) => d,
                Err(TryLockError::Poisoned(d)) => d.into_inner(),
                Err(TryLockError::WouldBlock) => return,
            };
            let Some(job) = hold(&self.shared.jobs).pop_front() else {
                continue;
            };
            job(&mut d);
            d.publish();
        }
    }

    pub fn due(&self, token: u64) {
        self.run(move |d| d.due(token));
    }

    /// The app came on screen, something started playing, a setting changed: the link starts if it is wanted, and ends
    /// later if not.
    pub fn start(&self) {
        self.run(|d| {
            d.wake();
            // (a widget or the watch may have woken the app, and its user opens it now)
            d.remote_again();
            d.follow();
        });
    }

    /// Switched off, or the app goes to rest: off the network now.
    pub fn stop(&self) {
        self.run(|d| {
            d.cancel(Due::Idle);
            d.end_pairing();
            d.stop();
        });
    }

    /// What plays here, or how this device tells of itself, is another.
    pub fn state_changed(&self) {
        self.run(Desk::state_changed);
    }

    /// This device is another loud; its remotes hear of it.
    pub fn volume_changed(&self) {
        self.run(Desk::volume_changed);
    }

    /// The Wi-Fi is there (again), or is gone.
    pub fn wifi(&self, there: bool) {
        self.run(move |d| {
            let Some(n) = &mut d.net else { return };
            n.seen.clear();
            n.rounds = 0;
            d.looks_from_now(there);
            if there {
                d.me.shell.look(Service::Siren);
                d.dial_all(false);
                d.later(Due::TheirTurn, TURN_MS);
            } else {
                d.acct_off();
                d.talk(|h, _| h.close_all());
            }
        });
    }

    pub fn found(&self, what: Service, name: String) {
        self.run(move |d| match what {
            Service::Siren => {
                let Some(n) = &mut d.net else { return };
                let Some(id) = peer_id(&name, &n.group, &d.me.my_id) else {
                    return;
                };
                n.seen.insert(id.clone(), name);
                d.dial(&id, false);
                if d.peers.iter().all(|p| p.id != id) {
                    d.comes(id);
                }
            }
            Service::Pairing => d.pair_found(name),
        });
    }

    /// The user typed where one of their other devices is ([`Status::typed`]); false: that is no address.
    pub fn reach_at(&self, typed: &str) -> bool {
        let to = places::address(typed);
        if let Some(to) = to {
            self.run(move |d| d.try_at(to));
        }
        to.is_some()
    }

    /// The page that showed what became of it was left.
    pub fn typed_seen(&self) {
        self.run(|d| {
            d.trying = None;
            d.typed_at = Typed::Idle;
            d.cancel(Due::NotThere);
        });
    }

    pub fn lost(&self, what: Service, name: String) {
        self.run(move |d| {
            if what == Service::Siren
                && let Some(n) = &mut d.net
                && let Some(id) = peer_id(&name, &n.group, &d.me.my_id)
            {
                n.seen.remove(&id);
            }
        });
    }

    /// The system could not announce or look: `problem` for the settings page.
    pub fn trouble(&self, what: Service, problem: String, looking: bool) {
        self.run(move |d| match what {
            Service::Siren => d.problem = problem,
            Service::Pairing if looking && d.pairing == Pairing::Joining => d.pairing_over(Pairing::Failed),
            Service::Pairing => {}
        });
    }

    /// Another carrier than the Wi-Fi brings the group's talk: the hub starts with it, and it says which ways it has.
    pub fn carry(&self, carrier: Arc<dyn Carrier>, secret: Vec<u8>) {
        self.run(move |d| d.begin(&secret, carrier));
    }

    pub fn opened(&self, way: Way) {
        self.run(move |d| {
            d.talk(|h, now| h.opened(way, now));
        });
    }

    pub fn received(&self, way: Way, frame: Vec<u8>) {
        self.run(move |d| {
            d.talk(|h, now| h.received(way, &frame, now));
        });
    }

    pub fn closed(&self, way: Way) {
        self.run(move |d| {
            d.talk(|h, _| h.closed(way));
        });
    }

    // ---- pairing

    /// Shows a one-time code for [`pair::CODE_MS`]; the first device that tries it gets the group, made now if there is none.
    /// One try: right or wrong, the code is gone after it.
    pub fn start_pairing(&self) {
        self.run(Desk::show_code);
    }

    /// `typed` on this device: the device showing it is looked for and this one takes its group. False: not six digits.
    pub fn join(&self, typed: &str) -> bool {
        let code = pair::normalize(typed);
        let is_code = code.is_some();
        if let Some(code) = code {
            self.run(move |d| d.join(code));
        }
        is_code
    }

    pub fn cancel_pairing(&self) {
        self.run(Desk::end_pairing);
    }

    /// A new secret here: every other device must be paired again.
    pub fn new_group(&self) {
        self.run(|d| {
            d.end_pairing();
            d.keep(&code::new_secret());
        });
    }

    // ---- handing over

    /// Another Siren picked in the output list: what plays here (or over there, when this device is a remote) goes on on it.
    pub fn hand(&self, to: Peer) {
        self.run(move |d| d.hand(to));
    }

    /// What played here before this device became a remote ([`Status::kept`]) plays on.
    pub fn own_again(&self) {
        self.run(Desk::own_again);
    }

    /// Spotify began to play on this device, started here from another one, while this one is a remote: it is none any more.
    pub fn spotify_came(&self) {
        self.run(Desk::spotify_came);
    }

    /// Nothing plays here and `to` has a song: this device becomes its remote.
    pub fn attach(&self, to: Peer) {
        self.run(move |d| d.attach(to));
    }

    /// "이 휴대폰" while this device is a remote: the other device hands its playback back.
    pub fn give_back(&self) {
        self.run(|d| {
            let to = d.remote.as_ref().filter(|r| !r.lost).map(|r| r.peer.id.clone());
            let asked = to.is_some_and(|to| d.talk(|h, now| h.cmd(&to, "back", 0, 0, now)) == Some(true));
            if asked {
                d.moving = Some(d.me.my_id.clone());
                d.later(Due::MoveFailed, MOVE_MS);
            } else {
                // (it is gone: what was last heard of it plays here)
                d.resume_here();
            }
        });
    }

    // ---- a song on another Siren's own Spotify player, which this device sees on Spotify Connect

    /// `to` presses `what` for its Spotify player; nothing is handed over, and this device is no remote. False: `to` is not in
    /// reach.
    pub fn press(&self, to: &str, what: spotify::Press) -> bool {
        let there = hold(&self.shared.now).peers.iter().any(|p| p.id == to);
        if there {
            let to = to.to_owned();
            self.run(move |d| {
                let (cmd, arg) = hand::button(what);
                d.talk(|h, now| h.cmd_spotify(&to, cmd, arg, now));
            });
        }
        there
    }

    /// What `of` says its own Spotify player does; None: nothing was heard of it for [`QUIET_MS`], the account's playback is not
    /// on that player, or it is of a version that does not say.
    pub fn says(&self, of: &str) -> Option<spotify::OwnerWord> {
        let now = self.shared.shell.wall();
        let heard = *hold(&self.shared.heard).get(of)?;
        let good_ms = QUIET_MS - (now - heard);
        let status = hold(&self.shared.now);
        let p = status.peers.iter().find(|p| p.id == of).filter(|_| good_ms > 0)?;
        let x = p.plays.as_ref()?;
        Some(spotify::OwnerWord {
            siren: p.id.clone(),
            song: x.song.clone(),
            title: p.title.clone(),
            duration_ms: x.duration_ms,
            playing: p.playing,
            position_ms: x.position_at(now, p.playing),
            shuffle: x.shuffle,
            repeat: x.repeat,
            volume: x.volume,
            good_ms: good_ms.min(QUIET_MS),
        })
    }

    // ---- song files sent to be kept

    /// The files of `songs`, songs of this device's library, go to `to`, which keeps them as its own.
    pub fn give(&self, to: Peer, songs: Vec<PhoneSong>) {
        self.run(move |d| d.give(to, songs));
    }

    /// The parcel `id` is off, sent or coming.
    pub fn stop_parcel(&self, id: String) {
        self.run(move |d| d.stop_parcel(&id));
    }

    /// The user has seen how the parcels ended.
    pub fn parcels_seen(&self) {
        self.run(Desk::parcels_seen);
    }

    // ---- the user's sign-ins ([`crate::acct`])

    /// `piece` (1 to [`acct::MAX`] bytes, the app's own) goes to the device on which the code shown here is typed: one try, for
    /// [`pair::CODE_MS`]. It goes in place of one that waits.
    pub fn pass_on(&self, piece: Vec<u8>) {
        let piece = Wiped::new(piece);
        self.run(move |d| d.pass_on(piece));
    }

    /// The code goes, or what was said of the last one.
    pub fn cancel_passing(&self) {
        self.run(|d| d.end_passing(Passing::Idle));
    }

    /// `typed` on this device: what the device showing it gives comes with [`Shell::sign_ins_came`]. False: not six digits.
    pub fn take_over(&self, typed: &str) -> bool {
        let code = pair::normalize(typed);
        let is_code = code.is_some();
        if let Some(code) = code {
            self.run(move |d| d.take_over(code));
        }
        is_code
    }

    pub fn cancel_taking(&self) {
        self.run(|d| d.end_taking(Taking::Idle));
    }

    /// What became of what came: the names of the kinds that are used here now, and of those that could not be.
    pub fn took(&self, to: String, id: String, took: Vec<String>, failed: Vec<String>) {
        self.run(move |d| d.took(&to, id, took, failed));
    }

    // ---- as a remote

    /// A button or a new play while this device is a remote.
    pub fn far(&self, what: Far) {
        self.run(move |d| d.far(what));
    }

    /// A shared playlist started while this device is a remote; false: it is not one, and it is to play here.
    pub fn play_shared(&self, p: Playlist, index: i32, shuffled: bool) -> bool {
        let far = self.is_remote();
        if far {
            self.run(move |d| d.play_shared(&p, index, shuffled));
        }
        far
    }

    /// A row of 이어서 재생.
    pub fn jump(&self, row: i32) {
        self.run(move |d| d.jump(row));
    }

    /// The player was closed.
    pub fn left_seen(&self) {
        self.run(|d| d.left = false);
    }

    /// No longer a remote; `tell`: the other device hears that.
    pub fn end_remote(&self, tell: bool) {
        self.run(move |d| {
            d.by_hand();
            d.end_remote(tell);
        });
    }

    /// One look whether the device shown playing still says a word; every [`HEAR_EVERY_MS`] by itself.
    pub fn hear(&self) {
        self.run(Desk::hear);
    }

    /// From now on the things in `share` are kept the same on every device of the group. Once.
    pub fn keep_same(&self, share: Share) {
        self.run(move |d| {
            for p in &d.peers {
                share.met(&p.id);
            }
            let _ = d.me.share.set(share);
        });
    }

    /// The user changed `key` here: it goes to the others.
    pub fn changed_here(&self, what: Thing, key: String) {
        if let Some(s) = self.shared.share.get() {
            s.changed(what, key);
        }
    }

    /// What is kept the same is looked through once more with every device in reach.
    pub fn sync_again(&self) {
        if let Some(s) = self.shared.share.get() {
            s.again();
        }
    }

    /// The user has seen what was put together ([`crate::share::Syncing::joined`]).
    pub fn sync_seen(&self) {
        if let Some(s) = self.shared.share.get() {
            s.seen();
        }
    }

    /// A word of the share for another device, dropped when that is not in reach. From any thread.
    pub(crate) fn post_sync(&self, to: String, kind: &'static str, body: Value) {
        self.shared.post(move |d| {
            d.talk(|h, now| h.send(&to, kind, Object::of(body), now));
        });
    }
}

impl Desk {
    fn publish(&mut self) {
        self.tell_lanes();
        {
            let hub = self.hub.as_ref();
            let at = |p: &Peer| Some((p.id.clone(), hub?.heard_at(&p.id)?));
            *hold(&self.me.heard) = self.peers.iter().filter_map(at).collect();
        }
        let clock = self.me.shell.clock();
        let status = Status {
            peers: self.peers.clone(),
            running: self.net.is_some(),
            remote: self.remote.as_ref().map(|r| r.peer.clone()),
            lost: self.remote.as_ref().is_some_and(|r| r.lost),
            left: self.left,
            volume: self.remote.as_ref().filter(|r| !r.lost).map_or(-1, |r| r.volume.shown),
            watched: !self.watchers.is_empty(),
            pairing: self.pairing.clone(),
            busy: self.handing.is_some()
                || self.filling.as_ref().is_some_and(rest::Filling::waits)
                || self.pair.is_some()
                || self.files_move()
                || self.sign_ins_move(),
            parcels: self.parcels.iter().map(|p| p.shown.clone()).collect(),
            problem: self.problem.clone(),
            other_time: self.off.clone(),
            coming: self.reach.coming(clock),
            looked: self.hub.is_some() && self.reach.looked(clock),
            wifi: self.reach.wifi(),
            port: self.net.as_ref().and_then(|n| n.door.as_ref()).map_or(0, |d| d.port),
            typed: self.typed_at.clone(),
            passing: self.passing.clone(),
            taking: self.taking.clone(),
            kept: self.kept.clone().unwrap_or_default(),
            by_itself: self.remote.as_ref().is_some_and(|r| r.by_itself),
            trail: self.trail(),
        };
        let is_new = {
            let mut now = hold(&self.me.now);
            let is_new = *now != status;
            *now = status;
            is_new
        };
        if is_new {
            self.me.shell.changed();
        }
    }

    // ---- time

    /// Puts off `what`, in place of the same put off before.
    fn later(&mut self, what: Due, ms: i64) {
        self.last_token += 1;
        self.timers.insert(what, self.last_token);
        self.me.shell.later(ms, self.last_token);
    }

    fn cancel(&mut self, what: Due) {
        self.timers.remove(&what);
    }

    fn due(&mut self, token: u64) {
        let Some(what) = self.timers.iter().find(|(_, t)| **t == token).map(|(w, _)| *w) else {
            return;
        };
        self.timers.remove(&what);
        match what {
            Due::Idle => self.idle(),
            Due::AskMoved => {
                let moved = std::mem::take(&mut self.moved);
                let of_spotify = |s: &State| s.track.as_ref().is_some_and(|t| t.id.starts_with("spotify:"));
                // (what plays here says itself when it is taken away)
                let plays_here = self.me.here.on_own_spotify() && self.me.store.with(|s| s.playback.playing);
                if self.remote.is_none() && !plays_here && self.me.store.with(of_spotify) {
                    let now = self.peers.iter().filter(|p| p.playing && moved.contains(&p.id));
                    let playing: Vec<String> = now.map(|p| p.id.clone()).collect();
                    self.me.here.ask_spotify(&playing);
                }
            }
            Due::TellVolume => self.tell(true),
            Due::Reach => self.reach_later(),
            Due::PushState => self.push_state(),
            Due::PushVolume => self.push_volume(),
            Due::SendVolume => self.send_volume(),
            Due::VolumeHeard => self.volume_heard(),
            Due::Believe => self.believe(),
            Due::HandFailed => self.hand_failed(),
            Due::Adds => self.adds_due(),
            Due::Unsure => self.unsure = None,
            Due::NotStarted => self.not_started(),
            Due::NoWord => self.no_word(),
            Due::Hear => {
                self.hear();
                if self.remote.as_ref().is_some_and(|r| !r.lost) {
                    self.later(Due::Hear, HEAR_EVERY_MS);
                    self.still_remote();
                }
            }
            Due::MoveFailed => {
                if let Some(to) = self.moving.take() {
                    let name = if to == self.me.my_id {
                        self.me.shell.about().name
                    } else {
                        self.name_of(&to)
                    };
                    self.me.shell.say(Note::HandFailed(name));
                }
            }
            Due::PairExpired => {
                if matches!(self.pairing, Pairing::Showing { .. }) {
                    self.pairing_over(Pairing::Expired);
                }
            }
            Due::PairNotFound => {
                if !self.exchanging {
                    self.pairing_over(Pairing::Failed);
                }
            }
            Due::NotThere => {
                if let Some((to, way)) = self.trying {
                    self.try_failed(to, way);
                }
            }
            Due::Tick => self.tick(),
            Due::TheirTurn => self.dial_all(true),
            Due::Settle => self.settle(),
            Due::LookAgain => self.look_again(),
            Due::Fill => self.fill(),
            Due::PutIn => self.put_in(),
            Due::Rest => self.give_now(),
            Due::Given => self.forget_given(),
            Due::AskWhole => self.ask_whole(),
            Due::Unfollow => self.unfollow(),
            Due::Loads => self.follow(),
            Due::ParcelLost => self.parcels_lost(),
            Due::PassExpired => self.pass_expired(),
            Due::PassUnsure => self.pass_unsure(),
            Due::TakeNotFound => self.take_not_found(),
        }
    }

    // ---- running

    fn wanted(&self) -> bool {
        self.me.shell.allowed() && (self.in_use() || self.me.shell.stays())
    }

    fn idle(&mut self) {
        if self.wanted() {
            self.wake();
        } else {
            self.stop();
        }
    }

    /// Something came. The timers of a device that sleeps stand still, and what comes wakes it: is the link wanted still?
    fn look_if_late(&mut self) {
        if self.net.is_some() && self.me.shell.clock() >= self.idle_at + LATE_MS {
            self.cancel(Due::Idle);
            self.idle();
        }
    }

    fn in_use(&self) -> bool {
        self.me.shell.on_screen()
            || self.me.store.with(|s| s.playback.playing)
            || self
                .remote
                .as_ref()
                .is_some_and(|r| !r.by_itself || self.kept.is_some())
            || !self.watchers.is_empty()
            || self.handing.is_some()
            || self.files_move()
            || self.sign_ins_move()
    }

    fn sign_ins_move(&self) -> bool {
        self.gift.is_some() || self.want.is_some()
    }

    /// Another device keeps, or plays, songs from here, or this one keeps some from there.
    fn files_move(&self) -> bool {
        self.parcels.iter().any(|p| !p.shown.state.is_over())
            || self.net.is_some() && self.me.lanes.lent_since(self.me.shell.clock() - LENT_MS)
    }

    fn wake(&mut self) {
        if self.wanted() {
            self.start();
            self.up_again();
        }
        self.idle_at = self.me.shell.clock() + IDLE_MS;
        self.later(Due::Idle, IDLE_MS);
    }

    /// Nobody used this device, or somebody does again: the others hear of it, and are looked for at once.
    fn up_again(&mut self) {
        let rested = self.rests();
        self.tell_of_me();
        if rested && !self.rests() && self.net.is_some() {
            self.dial_all(false);
            self.later(Due::Tick, TICK_MS);
            self.later(Due::TheirTurn, TURN_MS);
        }
    }

    /// As the others were told.
    fn rests(&self) -> bool {
        self.hub.as_ref().is_some_and(|h| h.me().rests)
    }

    fn start(&mut self) {
        if self.net.is_some() {
            return;
        }
        let Some(secret) = self.me.shell.secret() else {
            return;
        };
        self.problem.clear();
        self.off.clear();
        let group = code::group(&secret);
        self.places = places::Places::read(&self.me.shell.places(), &group);
        let door = self.me.shell.listens().then(|| Door::open(self.places.port));
        let door = match door.transpose() {
            Ok(d) => d,
            Err(e) => {
                self.problem = format!("listen: {e}");
                return;
            }
        };
        if let Some(d) = door.as_ref().filter(|d| d.port != self.places.port) {
            self.places.port = d.port;
            self.keep_places();
        }
        let lines = Arc::new(Lines::default());
        self.begin(&secret, lines.clone());
        self.net = Some(Net {
            door: door.clone(),
            lines,
            group: group.clone(),
            seen: HashMap::new(),
            dialing: HashSet::new(),
            dialled: HashMap::new(),
            guests: HashMap::new(),
            rounds: 0,
        });
        self.me.lanes.begin(code::key(&secret), &group);
        self.tell_of_me();
        if let Some(d) = door {
            self.answer(d, &group);
        }
        self.me.shell.look(Service::Siren);
        self.dial_all(false);
        self.later(Due::Tick, TICK_MS);
        self.later(Due::TheirTurn, TURN_MS);
    }

    /// The others are told where `door` is, and the ones who come are let in.
    fn answer(&mut self, door: Arc<Door>, group: &str) {
        let Some(n) = &self.net else { return };
        let (me, port, run) = (self.me.clone(), door.port, Arc::downgrade(&n.lines));
        let waits = move || {
            while let Some((s, guest)) = door.accept() {
                let (me, run) = (me.clone(), run.clone());
                let _ = named("siren-link-answer", move || match begun(&s) {
                    Ok(lane::MAGIC) => {
                        let _ = me.lanes.answer(s, guest);
                    }
                    Ok(first) => me.post(move |d| {
                        if d.net.as_ref().is_some_and(|n| n.is(&run)) {
                            d.open(s, first.into(), None, Some(guest));
                        }
                    }),
                    // (it said nothing: no Siren)
                    Err(_) => {}
                });
            }
        };
        if let Err(e) = named("siren-link-accept", waits) {
            self.problem = format!("listen: {e}");
        }
        self.me
            .shell
            .announce(Service::Siren, &service_name(group, &self.me.my_id), port);
    }

    fn begin(&mut self, secret: &[u8], carrier: Arc<dyn Carrier>) {
        let seal = Seal::new(&code::key(secret), &code::group(secret));
        self.hub = Some(Hub::new(&self.me.my_id, seal));
        self.carrier = Some(carrier);
        self.looks_from_now(true);
        self.tell_of_me();
    }

    fn stop(&mut self) {
        self.cancel(Due::Tick);
        self.cancel(Due::TheirTurn);
        self.acct_off();
        self.parcels_off();
        self.me.lanes.end();
        if let Some(n) = self.net.take() {
            self.me.shell.quiet(Service::Siren);
            if let Some(d) = n.door {
                d.shut();
            }
        }
        self.talk(|h, _| h.close_all());
        self.hub = None;
        self.carrier = None;
        self.met.clear();
        self.peers.clear();
        self.reach = reach::Reach::default();
        self.cancel(Due::Reach);
        self.watchers.clear();
        self.problem.clear();
        self.off.clear();
        self.lose_remote();
    }

    fn tick(&mut self) {
        if self.net.is_none() {
            return;
        }
        self.talk(Hub::tick);
        // (the others may have a device here that fell asleep since)
        self.dial_all(self.me.shell.on_screen());
        self.later(Due::Tick, if self.rests() { REST_TICK_MS } else { TICK_MS });
    }

    /// The ones whose names are found, and the ones that were reached before; `whoever`: also those
    /// whose part it is to dial this one, when they may be asleep.
    fn dial_all(&mut self, whoever: bool) {
        let Some(n) = &mut self.net else { return };
        // (music with the screen off: the radio is not woken every time for a device that may be off all day)
        let far = self.me.shell.on_screen() || n.rounds.is_multiple_of(places::SELDOM);
        n.rounds += 1;
        let places = self.places.ids().filter(|_| far);
        let all: BTreeSet<String> = n.seen.keys().chain(places).cloned().collect();
        for id in all {
            self.dial(&id, whoever);
        }
    }

    /// `id` is dialled when that is this device's part (or `whoever`'s), there is no way to it and none is on its way.
    fn dial(&mut self, id: &str, whoever: bool) {
        let there = self.peers.iter().any(|p| p.id == id);
        let wifi = self.reach.wifi();
        let Some(n) = &mut self.net else { return };
        let name = n.seen.get(id).cloned();
        let place = self.places.of(id).filter(|_| wifi);
        let mine =
            n.door.is_none() || dials(&self.me.my_id, id) || place.is_some_and(|p| p.typed || whoever && p.stays);
        // (not where somebody was dialled who has not said yet who they are)
        let place = place.map(|p| p.at).filter(|at| n.dialled.values().all(|to| to != at));
        if there || !mine || name.is_none() && place.is_none() || !n.dialing.insert(id.to_owned()) {
            return;
        }
        let (me, id) = (self.me.clone(), id.to_owned());
        let run = Arc::downgrade(&n.lines);
        let calls = move || {
            let by_name = name.is_some();
            let found = name.and_then(|n| me.resolve(Service::Siren, &n));
            let to = [found, place.filter(|at| found != Some(*at))].into_iter().flatten();
            let s = to.into_iter().find_map(|to| Some((to, dial(to).ok()?)));
            me.post(move |d| {
                let Some(n) = d.net.as_mut().filter(|n| n.is(&run)) else {
                    return;
                };
                n.dialing.remove(&id);
                if let Some((to, s)) = s {
                    d.open(s, Vec::new(), Some(to), None);
                } else if !by_name && n.seen.contains_key(&id) {
                    // (not there any more, and its name was found meanwhile)
                    d.dial(&id, whoever);
                }
            });
        };
        let _ = named("siren-link-dial", calls);
    }

    /// `begun`: what was read of it already; `to`: where this device dialled, `guest`: or who came.
    fn open(&mut self, s: TcpStream, begun: Vec<u8>, to: Option<SocketAddr>, guest: Option<Guest>) {
        let Some(n) = &mut self.net else { return };
        self.last_way += 1;
        if let Some(to) = to {
            n.dialled.insert(self.last_way, to);
        }
        if let Some(g) = guest {
            n.guests.insert(self.last_way, g);
        }
        let (way, me, lines) = (self.last_way, self.me.clone(), n.lines.clone());
        let say = move |said: Said| {
            let run = Arc::downgrade(&lines);
            me.post(move |d| {
                let Some(n) = d.net.as_mut().filter(|n| n.is(&run)) else {
                    return;
                };
                match said {
                    Said::Frame(f) => {
                        d.talk(|h, now| h.received(way, &f, now));
                        d.look_if_late();
                    }
                    Said::Closed => {
                        n.lines.close(way);
                        let to = n.dialled.remove(&way);
                        n.guests.remove(&way);
                        d.talk(|h, _| h.closed(way));
                        if let Some(to) = to {
                            d.try_failed(to, Some(way));
                        }
                    }
                }
            });
        };
        if n.lines.open(way, s, begun, say).is_ok() {
            self.talk(|h, now| h.opened(way, now));
        }
    }

    /// Something for the hub; what it wants done is done before this comes back. None: the link does not run.
    fn talk<T>(&mut self, f: impl FnOnce(&mut Hub, i64) -> T) -> Option<T> {
        let now = self.me.shell.wall();
        let h = self.hub.as_mut()?;
        let answer = f(h, now);
        let out = h.out();
        for o in out {
            match o {
                Out::Frame(way, f) => {
                    if let Some(c) = &self.carrier {
                        c.frame(way, f);
                    }
                }
                Out::Close(way) => {
                    if let Some(c) = &self.carrier {
                        c.close(way);
                    }
                }
                Out::Peers => self.peers_changed(),
                Out::NewWay(id) => {
                    let way = self.hub.as_ref().and_then(|h| h.way_to(&id));
                    if let Some(g) = way.and_then(|w| self.net.as_mut()?.guests.get_mut(&w)) {
                        g.known();
                    }
                    if let Some(w) = way {
                        self.reached(&id, w);
                    }
                    self.off.retain(|o| *o != id);
                    if self.off.is_empty() && self.problem.starts_with(CLOCK) {
                        self.problem.clear();
                    }
                    for h in [&mut self.handing, &mut self.unsure].into_iter().flatten() {
                        h.new_way |= h.to.id == id;
                    }
                    self.watch_again(&id);
                }
                Out::Clock(id, by) => {
                    self.problem = format!("{CLOCK}{} s", by / 1_000);
                    self.off.push(id);
                }
                Out::Heard(h) => self.heard(*h),
            }
        }
        Some(answer)
    }

    fn peers_changed(&mut self) {
        let Some(h) = &self.hub else { return };
        let now = h.peers().to_vec();
        let before = std::mem::replace(&mut self.peers, now);
        self.others_began();
        self.who_went(&before);
        if let Some(s) = self.me.share.get() {
            let went = before.iter().filter(|p| self.peers.iter().all(|now| now.id != p.id));
            went.for_each(|p| s.gone(&p.id));
        }
        let friends = Peer::friends(&self.peers);
        if Peer::friends(&before) != friends {
            self.talk(|h, now| h.set_others(friends, now));
        }
        // Another Siren started, stopped or changed what it plays, so a Spotify song shown playing elsewhere, or here, may have
        // moved. Several changes in a row ask once.
        let which: Vec<String> = moved(&before, &self.peers).map(|p| p.id.clone()).collect();
        if !which.is_empty() {
            self.moved.extend(which);
            self.later(Due::AskMoved, MOVED_ASK_MS);
        }
        self.met.retain(|id| self.peers.iter().any(|p| p.id == *id));
        let mut back = Vec::new();
        for p in &self.peers {
            let new = self.met.insert(p.id.clone());
            if new && p.files {
                back.push(p.clone());
            }
            if let Some(s) = self.me.share.get().filter(|_| new) {
                s.met(&p.id);
            }
        }
        for p in back {
            self.parcels_go_on(&p);
        }
        self.who_stays();
        self.look_for_giver();
        self.remote_again();
        self.quiet_there();
        self.came_after_all();
        self.follow();
    }

    /// Where the devices that lend their songs are asked: of two devices the one that dialled the talk dials for songs too.
    fn tell_lanes(&self) {
        let (Some(n), Some(h)) = (&self.net, &self.hub) else {
            return;
        };
        let lend = self.peers.iter().filter(|p| p.files);
        let routes = lend.filter_map(|p| {
            let to = n.dialled.get(&h.way_to(&p.id)?).copied();
            Some((p.id.clone(), to.map_or(Route::Told, Route::Dial)))
        });
        self.me.lanes.reach(routes.collect());
    }

    fn name_of(&self, id: &str) -> String {
        let p = self.peers.iter().find(|p| p.id == id);
        p.map(|p| p.name.clone()).unwrap_or_default()
    }

    /// Where this device listens, when its link goes on while nobody uses it; 0: it does not.
    fn stays_at(&self) -> u16 {
        let door = self.net.as_ref().and_then(|n| n.door.as_ref());
        door.filter(|_| self.me.shell.stays()).map_or(0, |d| d.port)
    }

    fn tell_of_me(&mut self) {
        self.tell(false);
    }

    /// `volume`: also when only that is another; else it goes with the next word, or a moment later.
    fn tell(&mut self, volume: bool) {
        if self.hub.is_none() {
            return;
        }
        let a = self.me.shell.about();
        let mut p = Peer {
            id: self.me.my_id.clone(),
            name: a.name,
            form: a.form,
            app: a.app,
            spotify_device: a.spotify_device,
            spotify_name: a.spotify_name,
            // (over the Wi-Fi's own sockets: another carrier has no lanes)
            files: self.net.is_some(),
            passing: matches!(self.passing, Passing::Showing { .. }),
            went: true,
            adds: true,
            stays: self.stays_at(),
            rests: !self.in_use() && self.stays_at() != 0,
            began: Some(self.began()),
            others: Peer::friends(&self.peers),
            ..Peer::default()
        };
        // (a remote does not offer its song: the device playing it does)
        let mut seeks = 0;
        if self.remote.is_none() {
            let own = self.me.shell.spotify_quality();
            let has_playback = self.me.here.on_own_spotify();
            let loud = self.me.shell.spotify_volume();
            let now = self.me.times();
            self.me.store.with(|s| {
                if let Some(t) = &s.track {
                    p.title.clone_from(&t.title);
                    p.artist.clone_from(&t.artist);
                    p.playing = s.playback.playing;
                    p.source = t.id.split(':').next().unwrap_or_default().into();
                }
                p.sounds = session::sounds(s, own);
                p.plays = has_playback.then(|| session::plays(s, loud, now)).flatten();
                seeks = s.playback.seek_mark;
            });
        }
        if let Some(x) = &mut p.plays {
            // (a song that just plays on is no news)
            let on = |(was, playing, mark): &&(Plays, bool, i32)| {
                (&was.song, *playing, *mark) == (&x.song, p.playing, seeks)
                    && (was.position_at(x.at_ms, *playing) - x.position_ms).abs() <= PLACE_NEAR_MS
            };
            if let Some((was, ..)) = self.told.as_ref().filter(on) {
                (x.position_ms, x.at_ms) = (was.position_ms, was.at_ms);
            }
            let me = self.hub.as_ref().map(Hub::me);
            if let Some(was) = me.and_then(|m| m.plays.as_ref()).filter(|_| !volume) {
                let new = std::mem::replace(&mut x.volume, was.volume);
                if new != x.volume {
                    if me == Some(&p) {
                        if !self.timers.contains_key(&Due::TellVolume) {
                            self.later(Due::TellVolume, VOLUME_MS);
                        }
                        return;
                    }
                    if let Some(x) = &mut p.plays {
                        x.volume = new;
                    }
                }
            }
        }
        self.told = p.plays.clone().map(|x| (x, p.playing, seeks));
        self.talk(|h, now| h.set_me(p, now));
    }
}

fn named(name: &str, job: impl FnOnce() + Send + 'static) -> io::Result<()> {
    thread::Builder::new().name(name.into()).spawn(job).map(drop)
}
