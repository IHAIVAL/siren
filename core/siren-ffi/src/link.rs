//! Siren 링크: the user's Sirens on the same Wi-Fi.

use crate::app::Far;
use crate::play::{PlayBrain, StateStore};
use crate::playlists::{WholePlaylist, playlist};
use crate::sound::descriptor;
use crate::spotify::SpotifyPlayer;
use siren_link::here::Players;
use siren_link::lane::{Lender, Lent};
use siren_link::link::{
    self, About, Kept, Link, Pairing, Parcel, ParcelState, Passing, Service, Status, Taking, Typed,
};
use siren_link::net::Carrier;
use siren_link::wire::{Friend, Peer, Plays, Sounds};
use siren_link::{code, pair};
use siren_play::song::PhoneSong;
use siren_play::spotify::{OwnerWord, Press};
use siren_play::state::{Quality, Repeat};
use std::net::{IpAddr, SocketAddr, SocketAddrV6};
use std::path::PathBuf;
use std::sync::Arc;

/// A Spotify song sounding from a Siren's own player there, and what it comes in.
#[uniffi::remote(Record)]
pub struct Sounds {
    /// The player's id of the song, and its length: another device may know it by another id.
    pub song: String,
    pub duration_ms: i64,
    pub quality: Quality,
}

/// What a Siren's own Spotify player does while it has the account's playback ([`SirenLink::says`] has it as it is now).
#[uniffi::remote(Record)]
pub struct Plays {
    pub song: String,
    pub duration_ms: i64,
    pub position_ms: i64,
    pub at_ms: i64,
    pub shuffle: bool,
    pub repeat: Repeat,
    pub volume: i32,
}

/// A Siren of the user's that another one has a way to: who its players on Spotify Connect are.
#[uniffi::remote(Record)]
pub struct Friend {
    pub id: String,
    pub name: String,
    pub form: String,
    #[uniffi(default = "")]
    pub spotify_device: String,
    #[uniffi(default = "")]
    pub spotify_name: String,
}

/// Another Siren of the user's: who it is and what it plays.
#[uniffi::remote(Record)]
pub struct Peer {
    pub id: String,
    pub name: String,
    /// "PHONE", "FOLDABLE", "TABLET", "PC".
    #[uniffi(default = "PHONE")]
    pub form: String,
    #[uniffi(default = "")]
    pub app: String,
    /// Its own Spotify Connect device id, when it has one: that row is not listed twice.
    #[uniffi(default = "")]
    pub spotify_device: String,
    /// What its players are called on Spotify Connect.
    #[uniffi(default = "")]
    pub spotify_name: String,
    #[uniffi(default = "")]
    pub title: String,
    #[uniffi(default = "")]
    pub artist: String,
    #[uniffi(default = false)]
    pub playing: bool,
    /// It lends its song files and takes others'.
    #[uniffi(default = false)]
    pub files: bool,
    /// null: its own Spotify player has no song, or it is not known (yet) what that comes in.
    #[uniffi(default = None)]
    pub sounds: Option<Sounds>,
    /// It shows a code for the user's sign-ins.
    #[uniffi(default = false)]
    pub passing: bool,
    /// It says whether a song handed over to it started there.
    #[uniffi(default = false)]
    pub went: bool,
    /// It takes songs a remote puts into its queue.
    #[uniffi(default = false)]
    pub adds: bool,
    /// The Sirens it has a way to itself.
    #[uniffi(default = [])]
    pub others: Vec<Friend>,
    /// null: the account's playback is not on its own Spotify player, or it does not say.
    #[uniffi(default = None)]
    pub plays: Option<Plays>,
    /// Whose song it has: "spotify", "ytm" or "local"; "": not said.
    #[uniffi(default = "")]
    pub source: String,
    /// The number of what it plays itself, or played last, among all that began on the user's devices; 0: nothing of its own.
    /// null: it does not say (an older one).
    #[uniffi(default = None)]
    pub began: Option<i64>,
    /// Where it can be dialled also while nobody uses it; 0: it can't, or does not say.
    #[uniffi(default = 0)]
    pub stays: u16,
    /// It is on for the others alone now.
    #[uniffi(default = false)]
    pub rests: bool,
}

#[uniffi::remote(Enum)]
pub enum ParcelState {
    Going,
    Waiting,
    Done,
    Stopped,
    Full,
    Lost,
}

/// Songs on their way to be kept, as the screens show them.
#[uniffi::remote(Record)]
pub struct Parcel {
    pub id: String,
    /// The other device.
    pub peer: String,
    pub name: String,
    /// From here to there; false: coming here.
    pub sent: bool,
    pub total: u32,
    /// Kept now, there before, and not to be had.
    pub done: u32,
    pub had: u32,
    pub failed: u32,
    /// The song on its way, and how much of it came.
    pub title: String,
    pub percent: u32,
    pub state: ParcelState,
}

/// A song file of this device for another of the user's.
#[derive(uniffi::Enum)]
pub enum LentFile {
    /// Android's: `fd` was detached from its owner and is closed here.
    Open {
        name: String,
        fd: i32,
    },
    Path {
        name: String,
        path: String,
    },
}

impl LentFile {
    fn open(self) -> Option<Lent> {
        let (name, file) = match self {
            LentFile::Open { name, fd } => (name, descriptor(fd)),
            LentFile::Path { name, path } => (name, std::fs::File::open(path)),
        };
        Some(Lent { name, file: file.ok()? })
    }
}

/// A whole file to be put among this device's songs.
#[derive(uniffi::Record)]
pub struct KeptFile {
    pub file: String,
    /// Its file name, safe on every system, and the folders it is to stand in below Siren's own: the artist's and the album's.
    pub name: String,
    pub folders: Vec<String>,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub duration_ms: i64,
    /// The album's picture on the other device, and the words that lie beside the song there.
    pub art: Option<Vec<u8>>,
    pub words: Option<String>,
}

/// What a device announces on the network and looks for there.
#[uniffi::remote(Enum)]
pub enum Service {
    Siren,
    Pairing,
}

#[uniffi::remote(Record)]
pub struct About {
    pub name: String,
    pub form: String,
    pub app: String,
    pub spotify_device: String,
    pub spotify_name: String,
}

#[uniffi::remote(Enum)]
pub enum Pairing {
    Idle,
    Showing { code: String, until: i64 },
    Joining,
    Done { added: bool },
    Expired,
    Failed,
}

/// The user's sign-ins on their way from this device to another.
#[uniffi::remote(Enum)]
pub enum Passing {
    Idle,
    /// `code` is to be typed there until `until` (the monotonic clock).
    Showing {
        code: String,
        until: i64,
    },
    Going,
    /// What `name` says that it took, and what it could not, by the names of the kinds.
    Done {
        name: String,
        took: Vec<String>,
        failed: Vec<String>,
    },
    /// They went to `name`, which said no more.
    Unsure {
        name: String,
    },
    Expired,
    /// Another code was typed, or a device went away: nothing was given.
    Failed,
}

/// And from another to this one.
#[uniffi::remote(Enum)]
pub enum Taking {
    Idle,
    Looking,
    Came {
        name: String,
    },
    /// No device in reach shows a code.
    NotFound,
    /// More than one does.
    Several,
    /// The code was tried here before.
    Used,
    Failed,
}

/// What became of the address the user typed.
#[uniffi::remote(Enum)]
pub enum Typed {
    Idle,
    Trying,
    /// The device that is there, by its name.
    Reached(String),
    /// Nobody of the group answered there.
    Failed,
}

/// What the screens show of the link.
#[uniffi::remote(Record)]
pub struct Status {
    pub peers: Vec<Peer>,
    pub running: bool,
    pub remote: Option<Peer>,
    pub lost: bool,
    pub left: bool,
    pub volume: i32,
    pub watched: bool,
    pub pairing: Pairing,
    pub busy: bool,
    pub parcels: Vec<Parcel>,
    pub problem: String,
    pub other_time: Vec<String>,
    pub coming: Vec<String>,
    pub looked: bool,
    pub wifi: bool,
    pub port: u16,
    pub typed: Typed,
    pub passing: Passing,
    pub taking: Taking,
    /// The song this device was on before it became a remote, which [`SirenLink::own_again`] plays; "": none.
    pub kept: String,
    /// It is a remote because the other device began, not because its user picked that one.
    pub by_itself: bool,
    /// What began last on the user's devices, and what this one did then, for the self-test.
    pub trail: Vec<String>,
}

/// Said to the person, with the other device's name.
#[derive(uniffi::Enum)]
pub enum LinkNote {
    HandFailed {
        name: String,
    },
    NothingPlayable,
    /// So many songs of the queue handed over here can't be played here now; what can plays.
    Missing {
        songs: u32,
    },
    /// The queue is too long to be kept there whole: so many songs went over, of so many.
    Cut {
        kept: u32,
        total: u32,
    },
    Lost {
        name: String,
    },
    /// The song handed over to it did not start there: it goes on here.
    CameBack {
        name: String,
    },
    /// The song picked here for it can't be played there.
    NotThere {
        name: String,
    },
    /// The same, since the device with its file, `owner`'s id, is not in reach.
    AwayThere {
        owner: String,
    },
    /// Songs put into its queue from here are in it.
    Added {
        next: bool,
    },
    /// They are not: it could not take them, or did not answer.
    NotAdded {
        name: String,
    },
    /// Its Siren is too old to take songs into its queue.
    NeedsNew {
        name: String,
    },
    /// Songs sent to be kept, or kept here, came to an end.
    Parcel {
        parcel: Parcel,
    },
}

/// Where a device was found. `scope`: the network an IPv6 address of one network only is on, else 0.
#[derive(uniffi::Record)]
pub struct Address {
    pub ip: Vec<u8>,
    pub scope: u32,
    pub port: u16,
}

impl Address {
    pub(crate) fn socket(self) -> Option<SocketAddr> {
        let ip = <[u8; 4]>::try_from(&*self.ip)
            .map(IpAddr::from)
            .or_else(|_| <[u8; 16]>::try_from(&*self.ip).map(IpAddr::from))
            .ok()?;
        Some(match ip {
            IpAddr::V4(ip) => (ip, self.port).into(),
            IpAddr::V6(ip) => SocketAddrV6::new(ip, self.port, 0, self.scope).into(),
        })
    }
}

/// What the link asks of the app and the system. Nothing here may throw. What it calls back into the link from inside a call
/// is done after that call. All on the main thread, but for `wake`, `resolve` and those from `file` on.
#[uniffi::export(with_foreign)]
pub trait LinkShell: Send + Sync {
    /// The wall clock and the monotonic one (ms).
    fn wall(&self) -> i64;
    fn clock(&self) -> i64;
    /// Calls [`SirenLink::due`] with `token` in `ms`.
    fn later(&self, ms: i64, token: u64);
    /// Calls [`SirenLink::work`] on the main thread. From any thread.
    fn wake(&self);

    /// Switched on, in a group, let onto the network, and the app not at rest.
    fn allowed(&self) -> bool;
    fn on_screen(&self) -> bool;
    /// The system lets the app run on though nobody uses it, so the link stays on for the others.
    fn stays(&self) -> bool;
    /// Others may dial this device: it opens a port and is announced. False: it finds the others all the same and does all the
    /// dialling itself.
    fn listens(&self) -> bool;
    fn about(&self) -> About;
    /// What this app's own Spotify player gets its song in; null: not known (yet).
    fn spotify_quality(&self) -> Option<Quality>;
    /// And that player's volume on Spotify Connect, 0 to 100; -1: not known.
    fn spotify_volume(&self) -> i32;
    /// How loud what plays here is, 0 to 100, as the app's own volume bar has it; -1: it can't be told.
    fn volume(&self) -> i32;
    /// A remote of this device makes it so loud.
    fn set_volume(&self, pct: i32);
    fn secret(&self) -> Option<Vec<u8>>;
    /// Keeps the group's secret, in place of any before, and switches the link on.
    fn keep_secret(&self, secret: Vec<u8>);
    /// What `remember` was given last, also before the app was closed; "": nothing.
    fn remembered(&self) -> String;
    /// Whose remote this device is, kept for when the app is opened again; "": nobody's.
    fn remember(&self, remote: String);
    /// What `keep_places` was given last, also before the app was closed; "": nothing.
    fn places(&self) -> String;
    /// Where the other devices were reached, and this one listened.
    fn keep_places(&self, places: String);

    /// Announces `name` at `port`: [`SirenLink::trouble`] when it can't.
    fn announce(&self, what: Service, name: String, port: u16);
    /// Looks (again) for others: [`SirenLink::found`], `lost`.
    fn look(&self, what: Service);
    /// No longer announces it nor looks for it.
    fn quiet(&self, what: Service);
    /// Where a found name is; may take seconds.
    fn resolve(&self, what: Service, name: String) -> Option<Address>;

    fn say(&self, n: LinkNote);
    /// A line for the self-test's record (song titles; a device by the first letters of its id).
    fn log(&self, line: String);
    /// [`SirenLink::now`] is another.
    fn changed(&self);
    /// The song of the library with the player's id "local:<id>", when it can be played now.
    fn file(&self, id: String) -> Option<PhoneSong>;
    fn files(&self) -> Vec<PhoneSong>;
    /// The same song on YouTube Music.
    fn on_ytm(&self, title: String, artist: String, duration_ms: i64) -> Option<PhoneSong>;

    /// The song file with the player's id "local:<id>", its album's picture and the words beside it: only of what this
    /// device's own library holds, and null for what is no file on it.
    fn lend(&self, id: String) -> Option<LentFile>;
    fn lend_art(&self, id: String) -> Option<Vec<u8>>;
    fn lend_words(&self, id: String) -> Option<String>;
    /// `song` is to be played from another device's file: the app keeps it among the songs it can find by their ids, and says
    /// it with its picture.
    fn borrowed(&self, song: PhoneSong) -> PhoneSong;

    /// Where half-fetched files of songs to be kept stand; null: there is no place.
    fn parts(&self) -> Option<String>;
    /// Bytes free where they are kept.
    fn free(&self) -> i64;
    /// Puts the whole file among the songs of this device; false when that fails. It is taken away after this.
    fn keep(&self, song: KeptFile) -> bool;

    /// The user's sign-ins from `from`, as the app there packed them. On the main thread; what became of them goes back with
    /// [`SirenLink::took`] and `id`.
    fn sign_ins_came(&self, from: Peer, id: String, piece: Vec<u8>);
}

struct Around(Arc<dyn LinkShell>);

impl link::Shell for Around {
    fn wall(&self) -> i64 {
        self.0.wall()
    }
    fn clock(&self) -> i64 {
        self.0.clock()
    }
    fn later(&self, ms: i64, token: u64) {
        self.0.later(ms, token);
    }
    fn wake(&self) {
        self.0.wake();
    }
    fn allowed(&self) -> bool {
        self.0.allowed()
    }
    fn on_screen(&self) -> bool {
        self.0.on_screen()
    }
    fn stays(&self) -> bool {
        self.0.stays()
    }
    fn listens(&self) -> bool {
        self.0.listens()
    }
    fn about(&self) -> About {
        self.0.about()
    }
    fn spotify_quality(&self) -> Option<Quality> {
        self.0.spotify_quality()
    }
    fn spotify_volume(&self) -> i32 {
        self.0.spotify_volume()
    }
    fn volume(&self) -> i32 {
        self.0.volume()
    }
    fn set_volume(&self, pct: i32) {
        self.0.set_volume(pct);
    }
    fn secret(&self) -> Option<Vec<u8>> {
        self.0.secret()
    }
    fn keep_secret(&self, secret: &[u8]) {
        self.0.keep_secret(secret.to_vec());
    }
    fn remembered(&self) -> String {
        self.0.remembered()
    }
    fn remember(&self, remote: &str) {
        self.0.remember(remote.into());
    }
    fn places(&self) -> String {
        self.0.places()
    }
    fn keep_places(&self, places: &str) {
        self.0.keep_places(places.into());
    }
    fn announce(&self, what: Service, name: &str, port: u16) {
        self.0.announce(what, name.into(), port);
    }
    fn look(&self, what: Service) {
        self.0.look(what);
    }
    fn quiet(&self, what: Service) {
        self.0.quiet(what);
    }
    fn resolve(&self, what: Service, name: &str) -> Option<SocketAddr> {
        self.0.resolve(what, name.into())?.socket()
    }
    fn log(&self, line: String) {
        self.0.log(line);
    }
    fn say(&self, n: link::Note) {
        let count = |n| u32::try_from(n).unwrap_or(u32::MAX);
        self.0.say(match n {
            link::Note::HandFailed(name) => LinkNote::HandFailed { name },
            link::Note::NothingPlayable => LinkNote::NothingPlayable,
            link::Note::Missing(n) => LinkNote::Missing { songs: count(n) },
            link::Note::Cut(kept, total) => LinkNote::Cut {
                kept: count(kept),
                total: count(total),
            },
            link::Note::Lost(name) => LinkNote::Lost { name },
            link::Note::CameBack(name) => LinkNote::CameBack { name },
            link::Note::NotThere(name) => LinkNote::NotThere { name },
            link::Note::AwayThere(owner) => LinkNote::AwayThere { owner },
            link::Note::Added(next) => LinkNote::Added { next },
            link::Note::NotAdded(name) => LinkNote::NotAdded { name },
            link::Note::NeedsNew(name) => LinkNote::NeedsNew { name },
            link::Note::Parcel(parcel) => LinkNote::Parcel { parcel },
        });
    }
    fn changed(&self) {
        self.0.changed();
    }
    fn file(&self, id: &str) -> Option<PhoneSong> {
        self.0.file(id.into())
    }
    fn files(&self) -> Vec<PhoneSong> {
        self.0.files()
    }
    fn on_ytm(&self, title: &str, artist: &str, duration_ms: i64) -> Option<PhoneSong> {
        self.0.on_ytm(title.into(), artist.into(), duration_ms)
    }
    fn borrowed(&self, s: PhoneSong) -> PhoneSong {
        self.0.borrowed(s)
    }
    fn parts(&self) -> Option<PathBuf> {
        self.0.parts().map(PathBuf::from)
    }
    fn free(&self) -> i64 {
        self.0.free()
    }
    fn keep(&self, k: &Kept) -> bool {
        self.0.keep(KeptFile {
            file: k.file.to_string_lossy().into_owned(),
            name: k.name.clone(),
            folders: k.folders.clone(),
            title: k.title.clone(),
            artist: k.artist.clone(),
            album: k.album.clone(),
            duration_ms: k.duration_ms,
            art: k.art.clone(),
            words: k.words.clone(),
        })
    }
    fn sign_ins_came(&self, from: Peer, id: &str, piece: &[u8]) {
        self.0.sign_ins_came(from, id.into(), piece.to_vec());
    }
}

impl Lender for Around {
    fn lend(&self, id: &str) -> Option<Lent> {
        self.0.lend(id.into())?.open()
    }
    fn lend_art(&self, id: &str) -> Option<Vec<u8>> {
        self.0.lend_art(id.into())
    }
    fn lend_words(&self, id: &str) -> Option<String> {
        self.0.lend_words(id.into())
    }
}

/// Another way for the group's talk than the Wi-Fi's sockets.
#[uniffi::export(with_foreign)]
pub trait LinkCarrier: Send + Sync {
    fn frame(&self, way: u64, frame: Vec<u8>);
    fn close(&self, way: u64);
}

struct Carried(Arc<dyn LinkCarrier>);

impl Carrier for Carried {
    fn frame(&self, way: u64, frame: Vec<u8>) {
        self.0.frame(way, frame);
    }
    fn close(&self, way: u64) {
        self.0.close(way);
    }
}

#[derive(uniffi::Object)]
pub struct SirenLink(pub(crate) Arc<Link>);

/// The random id a device keeps for its group.
#[uniffi::export]
pub fn link_new_id() -> String {
    link::new_id()
}

/// An old group's 20-character code as it was typed; null when it is not one. Its characters are that group's secret.
#[uniffi::export]
pub fn link_code(typed: String) -> Option<String> {
    code::normalize(&typed)
}

/// "123 456".
#[uniffi::export]
pub fn pair_code_shown(code: String) -> String {
    pair::shown(&code)
}

#[uniffi::export]
impl SirenLink {
    #[uniffi::constructor]
    pub fn new(
        my_id: String,
        shell: Arc<dyn LinkShell>,
        brain: Arc<PlayBrain>,
        spotify: Arc<SpotifyPlayer>,
        store: Arc<StateStore>,
    ) -> Self {
        let store = store.state();
        let here = Players {
            player: brain.0.clone(),
            spotify: spotify.player(),
            store: store.clone(),
        };
        let player = here.player.clone();
        let link = Arc::new(Link::new(my_id, Arc::new(Around(shell)), Arc::new(here), store));
        let of = Arc::downgrade(&link);
        player.on_came_to_remote(move || {
            if let Some(link) = of.upgrade() {
                link.spotify_came();
            }
        });
        Self(link)
    }

    // ---- at any time, from inside a call too

    pub fn is_remote(&self) -> bool {
        self.0.is_remote()
    }
    pub fn now(&self) -> Status {
        self.0.now()
    }

    // ---- what the shell answers

    pub fn work(&self) {
        self.0.work();
    }
    pub fn due(&self, token: u64) {
        self.0.due(token);
    }
    pub fn found(&self, what: Service, name: String) {
        self.0.found(what, name);
    }
    pub fn lost(&self, what: Service, name: String) {
        self.0.lost(what, name);
    }
    /// `looking`: it could not look; else it could not announce.
    pub fn trouble(&self, what: Service, problem: String, looking: bool) {
        self.0.trouble(what, problem, looking);
    }
    /// The Wi-Fi is there (again), or is gone.
    pub fn wifi(&self, there: bool) {
        self.0.wifi(there);
    }

    // ---- what the app does

    /// It came on screen, something started playing, a setting changed: the link starts if it is wanted.
    pub fn start(&self) {
        self.0.start();
    }
    /// Switched off, or the app goes to rest.
    pub fn stop(&self) {
        self.0.stop();
    }
    /// What plays here, or how this device tells of itself, is another.
    pub fn state_changed(&self) {
        self.0.state_changed();
    }
    /// This device is another loud; to be called while it is watched ([`Status::watched`]).
    pub fn volume_changed(&self) {
        self.0.volume_changed();
    }

    pub fn start_pairing(&self) {
        self.0.start_pairing();
    }
    /// False: not six digits.
    pub fn join(&self, typed: String) -> bool {
        self.0.join(&typed)
    }
    pub fn cancel_pairing(&self) {
        self.0.cancel_pairing();
    }
    pub fn new_group(&self) {
        self.0.new_group();
    }
    /// The user typed where one of their other devices is (`192.168.0.12:41234`); false: that is no address.
    pub fn reach_at(&self, typed: &str) -> bool {
        self.0.reach_at(typed)
    }
    /// The page that showed what became of it was left.
    pub fn typed_seen(&self) {
        self.0.typed_seen();
    }

    /// What plays here, or on the device this one is the remote of, goes on on `to`.
    pub fn hand(&self, to: Peer) {
        self.0.hand(to);
    }
    /// This device becomes `to`'s remote.
    pub fn attach(&self, to: Peer) {
        self.0.attach(to);
    }
    /// The Siren `to` presses `what` for its own Spotify player, which this device sees on Spotify Connect. False: it is not in
    /// reach.
    pub fn press(&self, to: String, what: Press) -> bool {
        self.0.press(&to, what)
    }
    /// What the Siren `of` says its own Spotify player does; null: nothing was heard of it for a while, or it says nothing.
    pub fn says(&self, of: String) -> Option<OwnerWord> {
        self.0.says(&of)
    }
    /// What played here before this device became a remote ([`Status::kept`]) plays on.
    pub fn own_again(&self) {
        self.0.own_again();
    }
    /// "이 휴대폰" while this device is a remote.
    pub fn give_back(&self) {
        self.0.give_back();
    }

    pub fn far(&self, what: Far) {
        self.0.far(what.into());
    }
    /// False: this device is no remote, and it is to play here.
    pub fn play_shared(&self, pl: WholePlaylist, index: i32, shuffled: bool) -> bool {
        self.0.play_shared(playlist(pl), index, shuffled)
    }
    /// A row of 이어서 재생, wherever it plays.
    pub fn jump(&self, row: i32) {
        self.0.jump(row);
    }
    /// The player was closed because the other device left.
    pub fn left_seen(&self) {
        self.0.left_seen();
    }
    /// `tell`: the other device hears that it is watched no more.
    pub fn end_remote(&self, tell: bool) {
        self.0.end_remote(tell);
    }
    /// One look whether the other device still says a word; the link does it by itself every few seconds.
    pub fn hear(&self) {
        self.0.hear();
    }

    // ---- song files sent to be kept

    /// The files of `songs`, songs of this device's library, go to `to`, which keeps them as its own.
    pub fn give(&self, to: Peer, songs: Vec<PhoneSong>) {
        self.0.give(to, songs);
    }
    /// The parcel `id` is off, sent or coming; one that ended is shown no more.
    pub fn stop_parcel(&self, id: String) {
        self.0.stop_parcel(id);
    }
    /// The user has seen how the parcels ended.
    pub fn parcels_seen(&self) {
        self.0.parcels_seen();
    }

    // ---- the user's sign-ins from one of their devices to another, by a six-digit code

    /// `piece` (1 to 65,536 bytes) goes to the device on which the code shown here is typed: one try, three minutes.
    pub fn pass_on(&self, piece: Vec<u8>) {
        self.0.pass_on(piece);
    }
    pub fn cancel_passing(&self) {
        self.0.cancel_passing();
    }
    /// False: not six digits.
    pub fn take_over(&self, typed: String) -> bool {
        self.0.take_over(&typed)
    }
    pub fn cancel_taking(&self) {
        self.0.cancel_taking();
    }
    /// `took` and `failed`: the names of the kinds that came in the exchange `id` from `to`.
    pub fn took(&self, to: String, id: String, took: Vec<String>, failed: Vec<String>) {
        self.0.took(to, id, took, failed);
    }

    // ---- another carrier than the Wi-Fi

    pub fn carry(&self, carrier: Arc<dyn LinkCarrier>, secret: Vec<u8>) {
        self.0.carry(Arc::new(Carried(carrier)), secret);
    }
    pub fn opened(&self, way: u64) {
        self.0.opened(way);
    }
    pub fn received(&self, way: u64, frame: Vec<u8>) {
        self.0.received(way, frame);
    }
    pub fn closed(&self, way: u64) {
        self.0.closed(way);
    }
}
