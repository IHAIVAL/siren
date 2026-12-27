//! What plays and what comes next (siren-play): the state every screen draws from, and the player's brain. Kotlin does what
//! the brain asks of the phone and says what happened.

use siren_play as play;
use siren_play::song::PhoneSong;
use siren_play::state::*;
use siren_play::{Curve, Focus, Look, Settings, Shell};
use std::sync::Arc;

#[uniffi::remote(Enum)]
pub enum PlaceKind {
    Album,
    Playlist,
    Artist,
    Autoplay,
    Queue,
    None,
}

#[uniffi::remote(Record)]
pub struct Place {
    pub kind: PlaceKind,
    pub name: String,
    pub art: Option<String>,
    pub uri: Option<String>,
    pub count: i32,
}

#[uniffi::remote(Record)]
pub struct Track {
    pub id: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub duration_ms: i64,
    pub art: Option<String>,
    pub liked: bool,
    pub album_id: String,
    pub artist_id: String,
    pub app_liked: bool,
}

#[uniffi::remote(Record)]
pub struct Quality {
    pub codec: String,
    pub kbps: i32,
    pub bits: i32,
    pub khz: f32,
}

#[uniffi::remote(Record)]
pub struct Playback {
    pub playing: bool,
    pub position_ms: i64,
    pub reported_at_ms: i64,
    pub speed: f32,
    pub duration_ms: i64,
    pub seek_mark: i32,
    pub heard_ms: i64,
    pub heard_at_ms: i64,
}

#[uniffi::remote(Enum)]
pub enum Repeat {
    Off,
    All,
    One,
}

#[uniffi::remote(Enum)]
pub enum OutputKind {
    ThisPhone,
    Bluetooth,
    Wired,
    Usb,
    Connect,
    Siren,
}

#[uniffi::remote(Record)]
pub struct Output {
    pub id: String,
    pub name: String,
    pub kind: OutputKind,
    pub form: String,
}

#[uniffi::remote(Record)]
pub struct PhoneSong {
    pub id: i64,
    pub uri: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub album_id: i64,
    pub duration_ms: i64,
    pub added: i64,
    pub disc: i32,
    pub track_no: i32,
    pub album_key: String,
    pub album_group: Option<String>,
    pub art: String,
    pub ytm: Option<String>,
    pub ytm_album: String,
    pub ytm_artist: String,
    pub net: Option<String>,
}

#[uniffi::remote(Enum)]
pub enum Curve {
    Smooth,
    CrossIn,
    CrossOut,
}

#[uniffi::remote(Record)]
pub struct Look {
    pub playing: bool,
    pub position_ms: i64,
    pub duration_ms: i64,
}

#[uniffi::remote(Enum)]
pub enum Focus {
    Gain,
    Loss,
    LossTransient,
    Other,
}

// ---- the state

/// A part of the state that may be nothing, as it is now.
#[derive(uniffi::Record)]
pub struct TrackNow {
    pub v: Option<Track>,
}

#[derive(uniffi::Record)]
pub struct TextNow {
    pub v: Option<String>,
}

#[derive(uniffi::Record)]
pub struct NumberNow {
    pub v: Option<f32>,
}

#[derive(uniffi::Record)]
pub struct QualityNow {
    pub v: Option<Quality>,
}

/// The parts of the state that are other than before; null: as it was.
#[derive(uniffi::Record)]
pub struct StateChange {
    pub track: Option<TrackNow>,
    pub up_next: Option<Vec<Track>>,
    pub place: Option<Place>,
    pub playback: Option<Playback>,
    pub shuffle: Option<bool>,
    pub repeat: Option<Repeat>,
    pub output: Option<Output>,
    pub sing_for: Option<TextNow>,
    pub bpm: Option<NumberNow>,
    pub quality: Option<QualityNow>,
}

impl From<Change> for StateChange {
    fn from(c: Change) -> Self {
        Self {
            track: c.track.map(|v| TrackNow { v }),
            up_next: c.up_next.map(Arc::unwrap_or_clone),
            place: c.context,
            playback: c.playback,
            shuffle: c.shuffle,
            repeat: c.repeat,
            output: c.output,
            sing_for: c.sing_for.map(|v| TextNow { v }),
            bpm: c.bpm.map(|v| NumberNow { v }),
            quality: c.quality.map(|v| QualityNow { v }),
        }
    }
}

impl From<StateChange> for Change {
    fn from(c: StateChange) -> Self {
        Self {
            track: c.track.map(|n| n.v),
            up_next: c.up_next.map(Arc::new),
            context: c.place,
            playback: c.playback,
            shuffle: c.shuffle,
            repeat: c.repeat,
            output: c.output,
            sing_for: c.sing_for.map(|n| n.v),
            bpm: c.bpm.map(|n| n.v),
            quality: c.quality.map(|n| n.v),
        }
    }
}

#[uniffi::export(with_foreign)]
pub trait StateWatcher: Send + Sync {
    /// Told of every change the core makes, right then.
    fn changed(&self, c: StateChange);
}

struct Told(Arc<dyn StateWatcher>);

impl play::Watcher for Told {
    fn changed(&self, c: Change) {
        self.0.changed(c.into());
    }
}

/// What a song is called in the app's language.
#[derive(uniffi::Record)]
pub struct SongName {
    pub id: String,
    pub title: String,
    pub artist: String,
    pub album: String,
}

/// The one place the player's state lives.
#[derive(uniffi::Object)]
pub struct StateStore(Arc<play::Store>);

impl StateStore {
    pub(crate) fn state(&self) -> Arc<play::Store> {
        self.0.clone()
    }
}

#[uniffi::export]
impl StateStore {
    #[uniffi::constructor]
    pub fn new(watcher: Arc<dyn StateWatcher>) -> Self {
        Self(Arc::new(play::Store::new(State::default(), Arc::new(Told(watcher)))))
    }

    /// A change made by the app itself; the watcher is not told of it. Answers what lies over it (another Siren plays and
    /// this one shows it), null: nothing.
    pub fn put(&self, c: StateChange) -> Option<StateChange> {
        self.0.put(c.into()).map(StateChange::from)
    }

    /// These songs are called so from now on, whoever tells of them. True: every name before these was let go.
    pub fn call(&self, names: Vec<SongName>) -> bool {
        let one = |n: SongName| {
            let names = play::Names {
                title: n.title,
                artist: n.artist,
                album: n.album,
            };
            (n.id, names)
        };
        self.0.call(names.into_iter().map(one).collect())
    }

    /// The app speaks another language.
    pub fn forget_names(&self) {
        self.0.forget_names();
    }
}

// ---- the brain

/// A setting to be kept under its name.
#[derive(uniffi::Enum)]
pub enum Setting {
    Text { name: String, v: Option<String> },
    Flag { name: String, v: bool },
    Number { name: String, v: i32 },
    Long { name: String, v: i64 },
}

impl From<play::Setting> for Setting {
    fn from(s: play::Setting) -> Self {
        match s {
            play::Setting::Text(n, v) => Self::Text { name: n.into(), v },
            play::Setting::Flag(n, v) => Self::Flag { name: n.into(), v },
            play::Setting::Int(n, v) => Self::Number { name: n.into(), v },
            play::Setting::Long(n, v) => Self::Long { name: n.into(), v },
        }
    }
}

/// What the brain asks of the phone. Nothing here may throw. What it calls back into the brain from inside a call is done
/// after that call, except from the last two.
#[uniffi::export(with_foreign)]
pub trait PlayShell: Send + Sync {
    /// Monotonic (ms).
    fn clock(&self) -> i64;
    /// Calls [`PlayBrain::due`] with `token` in `ms`.
    fn later(&self, ms: i64, token: u64);
    /// The numbers that shuffle `n` things: below n, below n - 1 … below 2.
    fn draws(&self, n: u32) -> Vec<u32>;
    fn text(&self, name: String) -> Option<String>;
    fn flag(&self, name: String, or: bool) -> bool;
    fn number(&self, name: String, or: i32) -> i32;
    fn long(&self, name: String, or: i64) -> i64;
    fn keep(&self, settings: Vec<Setting>);

    /// Opens a song under a number of its own; false: it can't be.
    fn open(&self, voice: u64, song: PhoneSong) -> bool;
    /// Gets it ready at `seek_to`: [`PlayBrain::prepared`], `completed`, `failed`.
    fn prepare(&self, voice: u64, seek_to: i64, play: bool);
    fn start(&self, voice: u64);
    fn pause(&self, voice: u64);
    fn seek(&self, voice: u64, ms: i64);
    /// The app's own level (0..1) over the gains of the song at `uri`.
    fn level(&self, voice: u64, uri: String, level: f32);
    fn fade(&self, voice: u64, curve: Curve, from: Option<f32>, to: f32, ms: i32);
    /// `next` starts the moment this one ends; null: nothing does. False: refused.
    fn follow(&self, voice: u64, next: Option<u64>) -> bool;
    fn release(&self, voice: u64);
    fn look(&self, voice: u64) -> Look;
    fn request_focus(&self) -> bool;
    fn abandon_focus(&self);
    /// Reads the gains a song's file asks for, when they are used; `now`: [`PlayBrain::apply`] once they are there.
    fn read_gains(&self, uri: String, now: bool);
    /// Reads the song's codec: [`PlayBrain::quality`].
    fn read_quality(&self, song: PhoneSong);
    /// The address of a stream that broke is not used again.
    fn forget_stream(&self, video_id: String);

    /// False for a music server's song that can't be had now.
    fn playable(&self, song: PhoneSong) -> bool;
    /// How many songs are on the phone, and the ones that can be played now.
    fn library_size(&self) -> u32;
    fn library(&self) -> Vec<PhoneSong>;
    /// The files with these numbers and keys, those that are there.
    fn find(&self, files: Vec<i64>, net: Vec<String>) -> Vec<PhoneSong>;
    fn has_radio(&self) -> bool;
    /// YouTube Music's songs after `seed`, or its page `cont`: [`PlayBrain::radio`] with `ticket`.
    fn ask_radio(&self, seed: PhoneSong, cont: Option<String>, ticket: u64);

    /// This phone's player is about to sound: the other one lets go.
    fn take_over(&self);
    fn say_failed(&self);
    /// A stream broke twice at the same place: it is held there.
    fn say_held(&self);
    /// `song` can't be had where it is: a music server's, or another device's.
    fn say_unreachable(&self, song: Option<PhoneSong>);
    /// The song playing and the one after it, as soon as they are known; `later`: the songs further on whose bytes come from
    /// elsewhere (their `net`).
    fn ahead(&self, now: PhoneSong, next: Option<PhoneSong>, later: Vec<String>);
    fn art_changed(&self, song: PhoneSong);
    /// The sleep timer waits for the end of this song.
    fn holds_next(&self) -> bool;
    /// Another queue plays its songs through this player one by one.
    fn foreign(&self) -> bool;
    /// The sleep timer waited for this end: true once, and it is over.
    fn end_of_song(&self) -> bool;
    /// Another queue takes the end of its song.
    fn ended(&self) -> bool;
}

struct Phone(Arc<dyn PlayShell>);

fn small(n: usize) -> u32 {
    u32::try_from(n).unwrap_or(u32::MAX)
}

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

impl Shell for Phone {
    fn clock(&self) -> i64 {
        self.0.clock()
    }
    fn later(&self, ms: i64, token: u64) {
        self.0.later(ms, token);
    }
    fn draws(&self, n: usize) -> Vec<usize> {
        self.0.draws(small(n)).into_iter().map(|d| d as usize).collect()
    }
    fn open(&self, voice: u64, song: &PhoneSong) -> bool {
        self.0.open(voice, song.clone())
    }
    fn prepare(&self, voice: u64, seek_to: i64, play: bool) {
        self.0.prepare(voice, seek_to, play);
    }
    fn start(&self, voice: u64) {
        self.0.start(voice);
    }
    fn pause(&self, voice: u64) {
        self.0.pause(voice);
    }
    fn seek(&self, voice: u64, ms: i64) {
        self.0.seek(voice, ms);
    }
    fn level(&self, voice: u64, uri: &str, level: f32) {
        self.0.level(voice, uri.into(), level);
    }
    fn fade(&self, voice: u64, curve: Curve, from: Option<f32>, to: f32, ms: i32) {
        self.0.fade(voice, curve, from, to, ms);
    }
    fn follow(&self, voice: u64, next: Option<u64>) -> bool {
        self.0.follow(voice, next)
    }
    fn release(&self, voice: u64) {
        self.0.release(voice);
    }
    fn look(&self, voice: u64) -> Look {
        self.0.look(voice)
    }
    fn request_focus(&self) -> bool {
        self.0.request_focus()
    }
    fn abandon_focus(&self) {
        self.0.abandon_focus();
    }
    fn read_gains(&self, uri: &str, now: bool) {
        self.0.read_gains(uri.into(), now);
    }
    fn read_quality(&self, song: &PhoneSong) {
        self.0.read_quality(song.clone());
    }
    fn forget_stream(&self, video_id: &str) {
        self.0.forget_stream(video_id.into());
    }
    fn playable(&self, song: &PhoneSong) -> bool {
        self.0.playable(song.clone())
    }
    fn library_size(&self) -> usize {
        self.0.library_size() as usize
    }
    fn library(&self) -> Vec<PhoneSong> {
        self.0.library()
    }
    fn find(&self, files: Vec<i64>, net: Vec<String>) -> Vec<PhoneSong> {
        self.0.find(files, net)
    }
    fn has_radio(&self) -> bool {
        self.0.has_radio()
    }
    fn ask_radio(&self, seed: &PhoneSong, cont: Option<String>, ticket: u64) {
        self.0.ask_radio(seed.clone(), cont, ticket);
    }
    fn take_over(&self) {
        self.0.take_over();
    }
    fn say_failed(&self) {
        self.0.say_failed();
    }
    fn say_held(&self) {
        self.0.say_held();
    }
    fn say_unreachable(&self, song: Option<&PhoneSong>) {
        self.0.say_unreachable(song.cloned());
    }
    fn ahead(&self, now: &PhoneSong, next: Option<&PhoneSong>, later: Vec<String>) {
        self.0.ahead(now.clone(), next.cloned(), later);
    }
    fn art_changed(&self, song: &PhoneSong) {
        self.0.art_changed(song.clone());
    }
    fn holds_next(&self) -> bool {
        self.0.holds_next()
    }
    fn foreign(&self) -> bool {
        self.0.foreign()
    }
    fn end_of_song(&self) -> bool {
        self.0.end_of_song()
    }
    fn ended(&self) -> bool {
        self.0.ended()
    }
}

#[derive(uniffi::Object)]
pub struct PlayBrain(pub(crate) Arc<play::Player>);

/// This phone's own queue and the place in it.
#[derive(uniffi::Record)]
pub struct PhoneQueue {
    pub songs: Vec<PhoneSong>,
    pub index: u32,
}

#[uniffi::export]
impl PlayBrain {
    #[uniffi::constructor]
    pub fn new(shell: Arc<dyn PlayShell>, store: Arc<StateStore>) -> Self {
        Self(Arc::new(play::Player::new(Arc::new(Phone(shell)), store.0.clone())))
    }

    // ---- what the shell answers

    pub fn due(&self, token: u64) {
        self.0.due(token);
    }

    pub fn prepared(&self, voice: u64) {
        self.0.prepared(voice);
    }

    pub fn completed(&self, voice: u64) {
        self.0.completed(voice);
    }

    pub fn failed(&self, voice: u64) {
        self.0.failed(voice);
    }

    pub fn radio(&self, ticket: u64, songs: Vec<PhoneSong>, cont: Option<String>) {
        self.0.radio(ticket, songs, cont);
    }

    pub fn apply(&self) {
        self.0.apply();
    }

    pub fn quality(&self, track_id: String, q: Option<Quality>) {
        self.0.quality(track_id, q);
    }

    // ---- this phone's own player

    pub fn phone_owns(&self) -> bool {
        self.0.phone_owns()
    }

    pub fn phone_active(&self) -> bool {
        self.0.phone_active()
    }

    pub fn phone_resumes_on_gain(&self) -> bool {
        self.0.resumes_on_gain()
    }

    pub fn phone_queue(&self) -> PhoneQueue {
        let (q, i) = self.0.phone_queue();
        PhoneQueue {
            songs: q.iter().map(|s| (**s).clone()).collect(),
            index: small(i),
        }
    }

    /// The song `step` places on, the queue going round.
    pub fn phone_neighbor(&self, step: i32) -> Option<PhoneSong> {
        let (q, i) = self.0.phone_queue();
        let n = q.len() as i64;
        (n >= 2).then(|| (*q[(i as i64 + i64::from(step)).rem_euclid(n) as usize]).clone())
    }

    /// `list` from its `index`-th song; `key`, `title`: the album or artist it is played from; `shuffled`: with shuffle
    /// switched on.
    pub fn phone_play(&self, list: Vec<PhoneSong>, index: i32, key: Option<String>, title: String, shuffled: bool) {
        let list = list.into_iter().map(Arc::new).collect();
        self.0
            .run(move |b| b.phone_play(list, index, key.as_deref(), &title, shuffled));
    }

    /// A YouTube Music song's radio: `seed` plays, its radio's songs follow.
    pub fn phone_play_radio(&self, seed: PhoneSong, name: String) {
        self.0.run(move |b| b.phone_play_radio(Arc::new(seed), &name));
    }

    /// `song` goes right after the playing one, when this player is the one playing.
    pub fn phone_play_next(&self, song: PhoneSong) {
        self.0.run(move |b| b.phone_play_next(Arc::new(song)));
    }

    pub fn phone_toggle(&self) {
        self.0.run(|b| b.phone_toggle());
    }

    pub fn phone_next(&self) {
        self.0.run(|b| b.phone_next());
    }

    /// Past three seconds back to the start, else the song before.
    pub fn phone_previous(&self) {
        self.0.run(|b| b.phone_previous());
    }

    pub fn phone_previous_track(&self) {
        self.0.run(|b| b.phone_previous_track());
    }

    pub fn phone_seek(&self, ms: i64) {
        self.0.run(move |b| b.phone_seek(ms));
    }

    /// The `i`-th of the songs after this one plays.
    pub fn phone_jump(&self, i: i32) {
        self.0.run(move |b| b.phone_jump(i));
    }

    pub fn phone_toggle_shuffle(&self) {
        self.0.run(|b| b.phone_toggle_shuffle());
    }

    pub fn phone_cycle_repeat(&self) {
        self.0.run(|b| b.phone_cycle_repeat());
    }

    /// The level of this player's sound, 0..1.
    pub fn phone_level(&self, k: f32) {
        self.0.run(move |b| b.phone_level(k));
    }

    pub fn phone_pause_now(&self) {
        self.0.run(|b| b.phone_pause_now());
    }

    pub fn phone_stop_for_other(&self) {
        self.0.run(|b| b.phone_stop_for_other());
    }

    /// The voice's place and whether it plays go into the state.
    pub fn phone_sync(&self) {
        self.0.run(|b| b.phone_sync());
    }

    pub fn phone_focus(&self, change: Focus) {
        self.0.run(move |b| b.phone_focus(change));
    }

    pub fn phone_unplugged(&self) {
        self.0.run(|b| b.phone_unplugged());
    }

    pub fn phone_sound_changed(&self) {
        self.0.run(|b| b.phone_sound_changed());
    }

    pub fn phone_queue_changed(&self) {
        self.0.run(|b| b.phone_queue_changed());
    }

    pub fn phone_art_changed(&self, album_key: String, art: String) {
        self.0.run(move |b| b.phone_art_changed(&album_key, &art));
    }

    pub fn phone_save(&self, full: bool) {
        self.0.run(move |b| b.save(full));
    }

    /// Once the library is read: this player's queue is back, paused, when it was the last to play.
    pub fn phone_restore(&self) {
        self.0.run(|b| b.phone_restore());
    }
}
