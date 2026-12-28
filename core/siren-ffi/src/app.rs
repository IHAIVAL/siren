//! What is around the players: 폴백 모드's songs, the shared playlist playing, the user's other device, the sleep timer. The
//! brain ([`PlayBrain`]) is joined to them once, and asks the app through [`PlayHost`].

use crate::kept::SongLinkFile;
use crate::play::PlayBrain;
use crate::playlists::{WholePlaylist, playlist};
use crate::spotify::SpotifyPlayer;
use crate::ytm_play::YtmStreams;
use siren_match::plain::Video;
use siren_play as play;
use siren_play::Added;
use siren_play::host::{Host, Said};
use siren_play::known::{
    self, Ahead, Failed, Found, Known, ListSong, Listener, Ordinary, Pages, RowKind, Searches, YtmRow,
};
use siren_play::mixed::{Note, Saved};
use siren_play::resolve::{self, Order, Source, Usable};
use siren_play::song::PhoneSong;
use siren_play::spotify::Problem;
use siren_play::state::Place;
use siren_sync::Entry;
use std::sync::{Arc, Mutex, PoisonError};

#[uniffi::remote(Record)]
pub struct ListSong {
    pub uri: String,
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
    pub art: Option<String>,
    pub album: String,
    pub album_id: String,
    pub playable: bool,
    pub listed: bool,
}

#[uniffi::remote(Enum)]
pub enum RowKind {
    Song,
    Video,
    Album,
    Artist,
    Playlist,
}

#[uniffi::remote(Record)]
pub struct YtmRow {
    pub kind: RowKind,
    pub id: String,
    pub title: String,
    pub subtitle: String,
    pub artist: String,
    pub album: String,
    pub album_id: String,
    pub artist_id: String,
    pub thumb: String,
    pub duration_ms: i64,
    pub video_type: String,
}

#[uniffi::remote(Record)]
pub struct Failed {
    pub name: String,
    pub message: String,
}

#[uniffi::remote(Enum)]
pub enum Ahead {
    Plays,
    StandIn,
    Looking,
    Cant,
}

#[uniffi::remote(Enum)]
pub enum Ordinary {
    Video,
    Longer,
}

/// The rows a search answered, or how it failed.
#[derive(uniffi::Record)]
pub struct YtmAnswer {
    pub rows: Vec<YtmRow>,
    pub failed: Option<Failed>,
}

impl From<YtmAnswer> for known::Answer {
    fn from(a: YtmAnswer) -> Self {
        a.failed.map_or(Ok(a.rows), Err)
    }
}

/// What a lookup came to: the song, or none; `failed`: the search itself did, so nothing is known.
#[derive(uniffi::Record)]
pub struct LookedUp {
    pub song: Option<YtmRow>,
    pub failed: bool,
}

impl From<Found> for LookedUp {
    fn from(f: Found) -> Self {
        Self {
            failed: f == Found::Failed,
            song: match f {
                Found::Song(y) => Some(*y),
                _ => None,
            },
        }
    }
}

impl From<LookedUp> for Found {
    fn from(l: LookedUp) -> Self {
        match l.song {
            Some(y) => Self::Song(Box::new(y)),
            None if l.failed => Self::Failed,
            None => Self::None,
        }
    }
}

#[uniffi::export(with_foreign)]
pub trait KnownListener: Send + Sync {
    /// What is known of a song changed: the rows showing it read again.
    fn changed(&self);
    fn log(&self, line: String);
}

struct Told(Arc<dyn KnownListener>);

impl Listener for Told {
    fn changed(&self) {
        self.0.changed();
    }
    fn log(&self, line: String) {
        self.0.log(line);
    }
}

/// YouTube Music's searches; they wait for its answer and never throw.
#[uniffi::export(with_foreign)]
pub trait YtmSearches: Send + Sync {
    fn songs(&self, query: String) -> YtmAnswer;
    fn all(&self, query: String) -> YtmAnswer;
    fn album_songs(&self, w: ListSong) -> YtmAnswer;
}

/// YouTube Music's albums; they wait for its answer and never throw.
#[uniffi::export(with_foreign)]
pub trait YtmPages: Send + Sync {
    fn albums(&self, query: String) -> YtmAnswer;
    fn tracks(&self, album: String) -> YtmAnswer;
}

struct Asked<T: ?Sized>(Arc<T>);

/// YouTube Music's searches by the app, ordinary YouTube's by the core.
struct Both(Arc<dyn YtmSearches>, Option<Arc<YtmStreams>>);

impl Searches for Both {
    fn songs(&self, query: &str) -> known::Answer {
        self.0.songs(query.into()).into()
    }
    fn all(&self, query: &str) -> known::Answer {
        self.0.all(query.into()).into()
    }
    fn album_songs(&self, w: &ListSong) -> known::Answer {
        self.0.album_songs(w.clone()).into()
    }
    fn videos(&self, words: &str) -> Option<Result<Vec<Video>, Failed>> {
        let found = self.1.as_ref()?.streams().videos(words);
        Some(found.map_err(|e| Failed {
            name: "YouTube".into(),
            message: e.to_string(),
        }))
    }
    fn credits(&self, video: &str) -> Option<(String, String)> {
        self.1.as_ref()?.streams().credits(video)
    }
}

impl Pages for Asked<dyn YtmPages> {
    fn albums(&self, query: &str) -> known::Answer {
        self.0.albums(query.into()).into()
    }
    fn tracks(&self, album: &str) -> known::Answer {
        self.0.tracks(album.into()).into()
    }
}

/// What is known of the Spotify songs YouTube Music may have to play.
#[derive(uniffi::Object)]
pub struct KnownSongs(Arc<Known>);

#[uniffi::export]
impl KnownSongs {
    #[uniffi::constructor]
    pub fn new(listener: Arc<dyn KnownListener>) -> Self {
        Self(Arc::new(Known::new(Arc::new(Told(listener)))))
    }

    /// `playable`: what the list says of it, null when it says nothing.
    pub fn saw(&self, w: ListSong, playable: Option<bool>) {
        self.0.saw(w, playable);
    }
    pub fn wanted(&self, uri: String) -> Option<ListSong> {
        self.0.wanted(&uri)
    }
    pub fn note_cant(&self, uri: String) {
        self.0.note_cant(&uri);
    }
    pub fn unplayable(&self, uri: String) -> bool {
        self.0.unplayable(&uri)
    }
    pub fn ahead(&self, uri: String, on: bool, now: i64) -> Ahead {
        self.0.ahead(&uri, on, now)
    }
    pub fn known(&self, uri: String, now: i64) -> Option<bool> {
        self.0.known(&uri, now)
    }
    pub fn hit(&self, uri: String) -> Option<YtmRow> {
        self.0.hit(&uri)
    }
    /// The player's song `id` plays in the place of the list's song `uri`.
    pub fn stands_in(&self, id: String, uri: String) {
        self.0.stands_in(&id, &uri);
    }
    pub fn is_stand_in(&self, id: String) -> bool {
        self.0.is_stand_in(&id)
    }
    /// Where the songs found to be the same are written down; none: nowhere.
    pub fn keep_links(&self, links: Option<Arc<SongLinkFile>>) {
        self.0.keep_links(links.map(|l| l.links()));
    }
    /// The song `uri` is among this device's music.
    pub fn on_phone(&self, uri: String) {
        self.0.on_phone(&uri);
    }
    /// The user says the player's song `id` is not the one at `uri`.
    pub fn reject(&self, uri: String, id: String) {
        self.0.reject(&uri, &id);
    }
    pub fn stands_for(&self, id: String) -> Option<String> {
        self.0.stands_for(&id)
    }
    pub fn list_song(&self, id: String) -> Option<ListSong> {
        self.0.list_song(&id)
    }
    /// Waits for YouTube Music: a worker thread. `ordinary`: what asks ordinary YouTube when YouTube Music gives this
    /// account no songs; null: it is not asked.
    pub fn look_up(
        &self,
        w: ListSong,
        now: i64,
        searches: Arc<dyn YtmSearches>,
        ordinary: Option<Arc<YtmStreams>>,
    ) -> LookedUp {
        self.0.look_up(&w, now, &Both(searches, ordinary)).into()
    }
    /// What the player's song `id` is, when it is a video of ordinary YouTube and not the recording itself.
    pub fn ordinary_of(&self, id: String) -> Option<Ordinary> {
        self.0.ordinary_of(&id)
    }
    /// Waits for YouTube Music: a worker thread.
    pub fn album_tracks(&self, w: ListSong, pages: Arc<dyn YtmPages>) -> Vec<YtmRow> {
        self.0.album_tracks(&w, &Asked(pages))
    }
    pub fn forget_misses(&self) {
        self.0.forget_misses();
    }
    pub fn forget(&self) {
        self.0.forget();
    }
}

// ---- what the brain asks

/// What the user's other device is asked to do, this one being its remote.
// (it crosses to Kotlin at once, and UniFFI has no boxes)
#[allow(clippy::large_enum_variant)]
#[derive(uniffi::Enum)]
pub enum Far {
    Toggle,
    Next,
    Previous,
    Seek {
        ms: i64,
    },
    Shuffle,
    Repeat,
    Spotify {
        context: Option<String>,
        uris: Vec<String>,
        index: i32,
    },
    Phone {
        list: Vec<PhoneSong>,
        index: i32,
        key: Option<String>,
        title: Option<String>,
        shuffled: bool,
    },
    Radio {
        seed: PhoneSong,
        name: String,
    },
    Queue {
        songs: Vec<Entry>,
        at: Place,
        index: i32,
        shuffled: bool,
    },
}

impl From<play::host::Far> for Far {
    fn from(f: play::host::Far) -> Self {
        use play::host::Far as F;
        match f {
            F::Toggle => Self::Toggle,
            F::Next => Self::Next,
            F::Previous => Self::Previous,
            F::Seek(ms) => Self::Seek { ms },
            F::Shuffle => Self::Shuffle,
            F::Repeat => Self::Repeat,
            F::Spotify { context, uris, index } => Self::Spotify { context, uris, index },
            F::Phone {
                list,
                index,
                key,
                title,
                shuffled,
            } => Self::Phone {
                list,
                index,
                key,
                title,
                shuffled,
            },
            F::Radio { seed, name } => Self::Radio { seed: *seed, name },
            F::Queue {
                songs,
                at,
                index,
                shuffled,
            } => Self::Queue {
                songs,
                at,
                index,
                shuffled,
            },
        }
    }
}

impl From<Far> for play::host::Far {
    fn from(f: Far) -> Self {
        match f {
            Far::Toggle => Self::Toggle,
            Far::Next => Self::Next,
            Far::Previous => Self::Previous,
            Far::Seek { ms } => Self::Seek(ms),
            Far::Shuffle => Self::Shuffle,
            Far::Repeat => Self::Repeat,
            Far::Spotify { context, uris, index } => Self::Spotify { context, uris, index },
            Far::Phone {
                list,
                index,
                key,
                title,
                shuffled,
            } => Self::Phone {
                list,
                index,
                key,
                title,
                shuffled,
            },
            Far::Radio { seed, name } => Self::Radio {
                seed: Box::new(seed),
                name,
            },
            Far::Queue {
                songs,
                at,
                index,
                shuffled,
            } => Self::Queue {
                songs,
                at,
                index,
                shuffled,
            },
        }
    }
}

#[uniffi::remote(Enum)]
pub enum Said {
    Looking,
    NotThere,
    NoAnswer,
}

#[uniffi::remote(Enum)]
pub enum Note {
    LoginNeeded,
    NotFound,
    FromPhone { named: bool },
    FromSpotify { named: bool },
    FromYtm,
    OnlySpotify,
}

/// What the brain asks of the app around the players. Nothing here may throw or wait; what takes its time is answered under
/// its ticket, on the main thread.
#[uniffi::export(with_foreign)]
pub trait PlayHost: Send + Sync {
    /// Another Siren plays and this one is its remote.
    fn remote(&self) -> bool;
    fn far(&self, what: Far);

    /// The order the user wants the sources asked in ([`play_order`]).
    fn order(&self) -> String;

    /// 폴백 모드 is on and YouTube Music signed in to.
    fn fallback_on(&self) -> bool;
    /// The Spotify account's kind, as last read.
    fn product(&self) -> Option<String>;
    /// Songs may be looked up before their turn.
    fn looks_ahead(&self) -> bool;
    /// Looks `w` up on YouTube Music: [`PlayBrain::looked_up`] with `ticket`, when there is one. `prepare`: when it is
    /// found, its stream is asked for too.
    fn look_up(&self, w: ListSong, ticket: Option<u64>, prepare: bool);
    /// Reads a playlist's or album's name and picture: [`PlayBrain::place_named`].
    fn name_place(&self, uri: String, ticket: u64);
    fn say(&self, what: Said, title: String);
    /// A row of 이어서 재생 is played from: the rows before it and itself go.
    fn played_from(&self, row: i32);
    /// A play Spotify could not start, and nothing else plays the song instead.
    fn problem(&self, p: Problem);

    fn note(&self, n: Note);
    fn library_read(&self) -> bool;
    /// The file of a shared playlist's song, when it is on the phone.
    fn file(&self, e: Entry) -> Option<PhoneSong>;
    fn logged_in(&self) -> bool;
    /// The same song among the phone's music.
    fn find_local(&self, e: Entry) -> Option<Entry>;
    /// Looks for the same song on Spotify: [`PlayBrain::found_on_spotify`].
    fn find_on_spotify(&self, e: Entry, ticket: u64);
    /// Asks whether `same` may play in `e`'s place: [`PlayBrain::answered`].
    fn confirm(&self, e: Entry, same: Entry, ticket: u64);

    /// The level (0..1) of Spotify's sound on this phone.
    fn page_level(&self, k: f32);
}

struct App(Arc<dyn PlayHost>);

impl Host for App {
    fn remote(&self) -> bool {
        self.0.remote()
    }
    fn far(&self, what: play::host::Far) {
        self.0.far(what.into());
    }
    fn order(&self) -> Order {
        resolve::order(&self.0.order())
    }
    fn fallback_on(&self) -> bool {
        self.0.fallback_on()
    }
    fn product(&self) -> Option<String> {
        self.0.product()
    }
    fn looks_ahead(&self) -> bool {
        self.0.looks_ahead()
    }
    fn look_up(&self, w: ListSong, ticket: Option<u64>, prepare: bool) {
        self.0.look_up(w, ticket, prepare);
    }
    fn name_place(&self, uri: &str, ticket: u64) {
        self.0.name_place(uri.into(), ticket);
    }
    fn say(&self, what: Said, title: &str) {
        self.0.say(what, title.into());
    }
    fn played_from(&self, row: i32) {
        self.0.played_from(row);
    }
    fn problem(&self, p: Problem) {
        self.0.problem(p);
    }
    fn note(&self, n: Note) {
        self.0.note(n);
    }
    fn library_read(&self) -> bool {
        self.0.library_read()
    }
    fn file(&self, e: &Entry) -> Option<PhoneSong> {
        self.0.file(e.clone())
    }
    fn logged_in(&self) -> bool {
        self.0.logged_in()
    }
    fn find_local(&self, e: &Entry) -> Option<Entry> {
        self.0.find_local(e.clone())
    }
    fn find_on_spotify(&self, e: &Entry, ticket: u64) {
        self.0.find_on_spotify(e.clone(), ticket);
    }
    fn confirm(&self, e: &Entry, same: &Entry, ticket: u64) {
        self.0.confirm(e.clone(), same.clone(), ticket);
    }
    fn page_level(&self, k: f32) {
        self.0.page_level(k);
    }
}

#[uniffi::remote(Enum)]
pub enum Source {
    Spotify,
    Ytm,
    Phone,
}

#[uniffi::remote(Record)]
pub struct Usable {
    pub spotify: bool,
    pub ytm: bool,
    pub phone: bool,
    pub elsewhere: bool,
}

/// The sources in the order `kept` in the settings, all three.
#[uniffi::export]
pub fn play_order(kept: String) -> Vec<Source> {
    resolve::order(&kept).into()
}

/// How an order is kept.
#[uniffi::export]
pub fn play_order_kept(order: Vec<Source>) -> String {
    let names: Vec<&str> = order.into_iter().map(Source::name).collect();
    names.join(",")
}

/// Of the sources a row `has`, the one it plays from.
#[uniffi::export]
pub fn plays_from(has: Vec<Source>, kept: String, now: Usable) -> Option<Source> {
    resolve::first(&has, resolve::order(&kept), now)
}

/// Where the same song is looked for when it can't play from the ones `tried`.
#[uniffi::export]
pub fn looks_in(tried: Vec<Source>, kept: String, now: Usable) -> Vec<Source> {
    resolve::others(&tried, resolve::order(&kept), now)
}

/// `same` is `e`'s recording, sure enough to play in its place without asking.
#[uniffi::export]
pub fn surely_same(e: Entry, same: Entry) -> bool {
    resolve::surely(&e, &same)
}

/// The shared playlist playing, without its songs.
#[derive(uniffi::Record)]
pub struct SharedNow {
    pub active: bool,
    /// The shared playlist it began as, "" another list.
    pub playlist: String,
    pub index: u32,
    pub waiting: bool,
    /// The songs after the one it is on.
    pub left: u32,
}

/// The Spotify list playing, as 폴백 모드 follows it.
#[derive(uniffi::Record)]
pub struct StandInList {
    /// The place in the list of the song YouTube Music plays, -1: none.
    pub at: i32,
    pub spotify_at: i32,
    pub songs: u32,
    /// Spotify refuses everything for now.
    pub down: bool,
}

#[derive(uniffi::Record)]
pub struct SleepNow {
    /// When the music stops (the shell's clock), 0: at no set time.
    pub ends_at: i64,
    /// The playing song's end is waited for.
    pub end_of_song: bool,
}

/// What came of putting a song into what plays.
#[uniffi::remote(Enum)]
pub enum Added {
    Yes,
    No,
    BySpotify,
}

/// The playlist whose queue is kept in `saved`; None for one kept with its songs.
#[uniffi::export]
pub fn shared_saved_playlist(saved: String) -> Option<String> {
    Saved::decode(&saved).map(|s| s.playlist)
}

/// A play problem 폴백 모드 answers.
#[uniffi::export]
pub fn fallback_answers(code: i32) -> bool {
    play::answers(code)
}

/// A refusal that is not about the song asked.
#[uniffi::export]
pub fn fallback_wholesale(code: i32, reason: String, message: String) -> bool {
    known::wholesale(code, &reason, &message)
}

/// A Spotify account that can't play through Siren.
#[uniffi::export]
pub fn fallback_cant_play(product: Option<String>) -> bool {
    known::cant_play(product.as_deref())
}

#[uniffi::export]
pub fn sleep_fade_level(left_ms: i64) -> f32 {
    play::fade_level(left_ms)
}

#[uniffi::export]
pub fn unplug_pauses_spotify(on: bool, phone_owns: bool, in_app: bool, playing: bool) -> bool {
    play::unplug_pauses_spotify(on, phone_owns, in_app, playing)
}

#[uniffi::export]
impl PlayBrain {
    pub fn join(&self, spotify: Arc<SpotifyPlayer>, known: Arc<KnownSongs>, host: Arc<dyn PlayHost>) {
        self.0.join(spotify.player(), known.0.clone(), Arc::new(App(host)));
    }

    /// A song plays in another's place now. Never from inside a call.
    pub fn standing_in(&self) -> bool {
        self.0.standing_in()
    }

    /// The song playing in another's place is not it: another is looked for.
    pub fn not_this(&self) {
        self.0.run(|b| {
            b.not_this();
        });
    }

    // ---- what the app answers

    pub fn looked_up(&self, ticket: u64, found: LookedUp) {
        self.0.looked_up(ticket, found.into());
    }
    pub fn place_named(&self, ticket: u64, name: String, art: Option<String>) {
        self.0.place_named(ticket, name, art);
    }
    pub fn found_on_spotify(&self, ticket: u64, same: Option<Entry>) {
        self.0.found_on_spotify(ticket, same);
    }
    pub fn answered(&self, ticket: u64, yes: bool) {
        self.0.answered(ticket, yes);
    }
    /// Spotify could not do what was asked: YouTube Music plays the song, or [`PlayHost::problem`] says so.
    pub fn problem(&self, p: Problem) {
        self.0.problem(p);
    }
    /// The state changed, and once a second: what Spotify's song says of the list it plays from.
    pub fn watch_spotify(&self) {
        self.0.run(|b| b.watch_spotify());
    }
    /// The state changed: the queue that plays lays its place and its next songs over it.
    pub fn follow(&self) {
        self.0.run(|b| b.follow());
    }

    // ---- the buttons

    pub fn toggle(&self) {
        self.0.run(|b| b.toggle());
    }
    pub fn next(&self) {
        self.0.run(|b| b.next());
    }
    pub fn previous(&self) {
        self.0.run(|b| b.previous());
    }
    /// The song before, wherever this one is.
    pub fn previous_song(&self) {
        self.0.run(|b| b.previous_song());
    }
    pub fn seek(&self, ms: i64) {
        self.0.run(move |b| b.seek(ms));
    }
    pub fn toggle_shuffle(&self) {
        self.0.run(|b| b.toggle_shuffle());
    }
    pub fn cycle_repeat(&self) {
        self.0.run(|b| b.cycle_repeat());
    }
    pub fn play_context(
        &self,
        context: String,
        offset: Option<String>,
        uris: Vec<String>,
        index: i32,
        ms: i64,
        here: bool,
    ) {
        self.0
            .run(move |b| b.play_context(&context, offset, uris, index, ms, here));
    }
    pub fn play_uris(&self, uris: Vec<String>, index: i32, ms: i64, here: bool) {
        self.0.run(move |b| b.play_uris(uris, index, ms, here));
    }
    pub fn play_phone(
        &self,
        list: Vec<PhoneSong>,
        index: i32,
        key: Option<String>,
        title: Option<String>,
        shuffled: bool,
    ) {
        self.0.run(move |b| b.play_phone(list, index, key, title, shuffled));
    }
    pub fn play_radio(&self, seed: PhoneSong, name: String) {
        self.0.run(move |b| b.play_radio(seed, name));
    }
    /// The `row`-th song of 이어서 재생 plays.
    pub fn jump(&self, row: i32) {
        self.0.run(move |b| b.jump(row));
    }
    /// Headphones were pulled out; `on`: the setting.
    pub fn unplugged(&self, on: bool) {
        self.0.run(move |b| b.unplugged(on));
    }
    pub fn clear_stand_in(&self) {
        self.0.run(|b| b.clear_stand_in());
    }

    pub fn stand_in_list(&self) -> StandInList {
        let (at, spotify_at, songs, down) = self.0.stand_in_list();
        StandInList {
            at,
            spotify_at,
            songs: songs as u32,
            down,
        }
    }

    // ---- a shared playlist

    pub fn shared(&self) -> SharedNow {
        let s = self.0.shared();
        SharedNow {
            active: s.active,
            index: s.index as u32,
            waiting: s.waiting,
            left: s.left as u32,
            playlist: s.playlist,
        }
    }
    pub fn shared_queue(&self) -> Vec<Entry> {
        self.0.shared().queue()
    }
    pub fn shared_play(&self, pl: WholePlaylist, start: i32, shuffled: bool, start_ms: i64) {
        let pl = playlist(pl);
        self.0.run(move |b| b.shared_play(&pl, start, shuffled, start_ms));
    }
    /// Songs of any source as the app's own queue, `at` where it says it plays from (`count` is not read).
    pub fn play_list(&self, songs: Vec<Entry>, at: Place, start: i32, shuffled: bool, start_ms: i64) {
        self.0.run(move |b| b.play_list(songs, at, start, shuffled, start_ms));
    }
    pub fn shared_clear(&self) {
        self.0.run(|b| b.shared_clear());
    }
    /// The queue kept in `saved` is back, nothing played; false: it can't be. `pl`: the playlist it is of.
    pub fn shared_restore(&self, saved: String, pl: Option<WholePlaylist>) -> bool {
        let pl = pl.map(playlist);
        let was_on = self.0.shared().active;
        self.0.run(move |b| {
            b.shared_restore(&saved, pl.as_ref());
        });
        !was_on && self.0.shared().active
    }
    /// `song` right after the one playing, or (`next` false) after those put there before.
    pub fn enqueue(&self, song: Entry, next: bool) -> Added {
        self.enqueue_all(vec![song], next)
    }
    /// The same with several, in their order.
    pub fn enqueue_all(&self, songs: Vec<Entry>, next: bool) -> Added {
        let came = Arc::new(Mutex::new(Added::Yes));
        let tell = came.clone();
        self.0
            .run(move |b| *tell.lock().unwrap_or_else(PoisonError::into_inner) = b.enqueue_all(songs, next));
        *came.lock().unwrap_or_else(PoisonError::into_inner)
    }
    /// `song` plays now, from its start, with what was to come after it; false: nothing plays here that it could be put into.
    pub fn play_now(&self, song: Entry) -> bool {
        let came = Arc::new(Mutex::new(false));
        let tell = came.clone();
        self.0
            .run(move |b| *tell.lock().unwrap_or_else(PoisonError::into_inner) = b.play_now(song));
        *came.lock().unwrap_or_else(PoisonError::into_inner)
    }
    /// The `row`-th of the songs after the one playing, `id`, goes out, or to the place `to` of them.
    pub fn queue_remove(&self, row: u32, id: String) {
        self.0.run(move |b| b.queue_remove(row as usize, &id));
    }
    pub fn queue_move(&self, row: u32, id: String, to: u32) {
        self.0.run(move |b| b.queue_move(row as usize, &id, to as usize));
    }
    /// A state of the in-app Spotify player.
    pub fn shared_spotify_state(&self, id: String, paused: bool, pos_ms: i64, dur_ms: i64) {
        self.0.run(move |b| b.shared_spotify_state(&id, paused, pos_ms, dur_ms));
    }

    // ---- the preview feed

    /// The feed is to sound: the song playing on this device fades out and pauses (another device's plays on).
    pub fn step_aside(&self) {
        self.0.run(|b| b.step_aside());
    }
    /// The feed was left: the song that stopped for it plays on, unless [`PlayBrain::stay_aside`] was said since.
    pub fn step_back(&self) {
        self.0.run(|b| b.step_back());
    }
    pub fn stay_aside(&self) {
        self.0.run(|b| b.stay_aside());
    }

    // ---- the sleep timer

    pub fn sleep(&self) -> SleepNow {
        let (ends_at, end_of_song) = self.0.sleep();
        SleepNow { ends_at, end_of_song }
    }
    pub fn sleep_in(&self, minutes: i32) {
        self.0.run(move |b| b.sleep_in(minutes));
    }
    pub fn sleep_at_end(&self) {
        self.0.run(|b| b.sleep_at_end());
    }
    pub fn sleep_off(&self) {
        self.0.run(|b| b.sleep_off());
    }
}
