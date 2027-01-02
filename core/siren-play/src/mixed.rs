//! The app's own queue: a shared playlist playing, or any list a song of another source was put into. It hands the songs
//! to their own sources, those in a row that one player has at once ([Run]): the on-device player's as its list, Spotify's
//! as uris. The on-device player says when it goes on to the next of them ([Mixed::phone_at]), Spotify's place is read from
//! the in-app device's states ([Mixed::spotify_state]). A song its source cannot play is looked for in the others
//! ([World::looks_in]): a file gone from the phone, a Spotify song while signed out, a YouTube Music song without a stream.
//! Any other play turns the queue off ([Mixed::clear]; not while a song is being handed over,
//! [Mixed::dispatching]).
//!
//! On a Connect device only Spotify's songs play ([World::elsewhere]): the others are passed over. So is a file of another of
//! the user's devices, or of a music server, that can't be had now, when it is reached by itself ([Mixed::pass_over]).
//!
//! It does nothing itself: each call answers what is to be done, in order ([Do]).

use crate::came::{Came, Here, Order, Stand, widened};
use crate::phone::shuffle;
use crate::resolve::{Source, song};
use crate::state::{Place, PlaceKind, Repeat, State, Track, TrackId};
use siren_match::names::{Match, match_of};
use siren_sync::entry::{Entry, LOCAL, Playlist, SPOTIFY, YTM, of_link, of_server};
use siren_text::json::{Object, Value, read};
use std::collections::VecDeque;
use std::sync::Arc;

/// A Spotify song's first states are not read.
pub const START_GRACE_MS: i64 = 1500;
/// How many of the songs after this one the player state lists.
pub const UP_NEXT_MAX: usize = 500;
/// A pause at 0 is the song's end only when it played this close to its end by the clock (the song's last reported place
/// plus the time since): mid-song it is another device taking the account's playback.
pub const END_SLACK_MS: i64 = 8_000;

/// The app's own key of a shared playlist is this and its id.
const URI_PREFIX: &str = "upl:";
/// So many songs are handed over at once: Spotify takes no more later, the on-device player is given more as they run out.
const RUN_SPOTIFY: usize = 100;
const RUN_PHONE: usize = 25;
/// With so few songs left the on-device player gets more.
const RUN_LOW: usize = 3;
/// A Spotify song whose player would go on to a song that is not the queue's next is ended this long before its end.
const CUT_MS: i64 = 350;
/// The songs kept across a restart when the list is no playlist to read again: so many, a few of them before the one it is
/// on.
pub const KEPT_MAX: usize = 1000;
pub const KEPT_BEFORE: usize = 200;
/// So many songs passed over in a row are looked for in the other sources: those after them are not asked about.
const LOOKED_FOR: usize = 5;

/// What is asked of the rest of the app while a song is chosen.
pub trait World {
    fn now(&self) -> i64;
    /// [n] numbers, the i-th below n - i, as a shuffle draws them.
    fn draws(&self, n: usize) -> Vec<usize>;
    /// The file's song, when it is still on the phone (once the library has loaded; before, it is taken as there).
    fn local_playable(&self, e: &Entry) -> bool;
    fn logged_in(&self) -> bool;
    /// The same song among the phone's music.
    fn find_local(&self, e: &Entry) -> Option<Entry>;
    fn position(&self) -> i64;
    fn repeat(&self) -> Repeat;
    /// Where [e] is looked for when its own source can't play it, in this order.
    fn looks_in(&self, e: &Entry) -> Vec<Source> {
        if e.is_local() {
            vec![Source::Spotify]
        } else {
            vec![Source::Phone]
        }
    }
    /// Spotify plays on another device than this one (no Siren of the user's: that one gets the whole queue).
    fn elsewhere(&self) -> bool {
        false
    }
    /// YouTube Music's own next songs follow a list's end.
    fn radio(&self) -> bool {
        false
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Note {
    LoginNeeded,
    /// Not on Spotify either.
    NotFound,
    /// The same recording from the phone, or one of the same name.
    FromPhone {
        named: bool,
    },
    FromSpotify {
        named: bool,
    },
    FromYtm,
    /// The song is not Spotify's, and the device playing takes only those.
    OnlySpotify,
}

/// To be done, in order.
#[derive(Clone, Debug, PartialEq)]
pub enum Do {
    /// Plays a file, or a YouTube Music song, the list named as where it plays from ([Mixed::source]), and the songs after
    /// it.
    PlayPhone {
        song: Arc<Entry>,
        after: Vec<Arc<Entry>>,
    },
    /// The on-device player's song plays on, with these after it in the place of those it had.
    PhoneAfter(Vec<Arc<Entry>>),
    /// Plays a Spotify song, from a place in it, and the songs after it.
    PlaySpotify {
        uri: String,
        from_ms: i64,
        after: Vec<String>,
    },
    /// The same song on Spotify is looked for; the answer goes to [Mixed::found].
    FindOnSpotify {
        entry: Arc<Entry>,
        generation: u32,
    },
    /// The same song on YouTube Music is looked for; the answer goes to [Mixed::found_on_ytm].
    FindOnYtm {
        entry: Arc<Entry>,
        generation: u32,
    },
    /// Only the name matched (no same ISRC): the user is asked before it plays; the answer goes to [Mixed::answered].
    Confirm {
        entry: Arc<Entry>,
        same: Arc<Entry>,
        generation: u32,
        on_spotify: bool,
    },
    /// The queue to keep for the next start of the app, or none when it is off.
    Keep(Option<Saved>),
    /// The same for a queue that is no playlist as it is kept.
    KeepWhole(Whole),
    /// After a restart, with nothing in the player: the song shown paused, so ▶ is there to go on with it.
    ShowPaused(Arc<Entry>),
    Say(Note),
    /// This song, and maybe more after it, is passed over, or was picked: its device or server is not in reach.
    PassedOver(Arc<Entry>),
    Seek(i64),
    /// The end of the list with repeat off: the player stops where it is.
    Stopped,
    /// The queue or its order changed: the player state follows ([Mixed::overlay]).
    Changed,
    /// [Mixed::song_over], once what goes on now is done.
    Later(u32),
    /// [Mixed::look] after so long.
    Look {
        ms: i64,
        generation: u32,
    },
}

/// What is kept across a restart: the playlist, its songs as they were (their uris, to see whether it was edited since),
/// the queue's order as places in that list, where it is, and shuffle.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Saved {
    pub playlist: String,
    pub uris: Vec<String>,
    pub slots: Vec<usize>,
    pub index: usize,
    pub shuffle: bool,
}

impl Saved {
    /// Lines: a version, the id, shuffle, the index, the places, then one uri a line.
    pub fn encode(&self) -> String {
        let slots: Vec<String> = self.slots.iter().map(usize::to_string).collect();
        let mut out = format!(
            "1\n{}\n{}\n{}\n{}",
            self.playlist,
            i32::from(self.shuffle),
            self.index,
            slots.join(",")
        );
        for u in &self.uris {
            out.push('\n');
            out.push_str(u);
        }
        out
    }

    pub fn decode(text: &str) -> Option<Saved> {
        let l: Vec<&str> = text.split('\n').collect();
        if l.len() < 6 || l[0] != "1" || l[1].is_empty() {
            return None;
        }
        let uris: Vec<String> = l[5..].iter().map(|u| (*u).to_owned()).collect();
        let place = |s: &str| s.parse::<i32>().ok().and_then(|i| usize::try_from(i).ok());
        let slots = l[4].split(',').map(place).collect::<Option<Vec<usize>>>()?;
        let index = place(l[3])?;
        if index >= slots.len() || slots.iter().any(|s| *s >= uris.len()) {
            return None;
        }
        Some(Saved {
            playlist: l[1].into(),
            uris,
            slots,
            index,
            shuffle: l[2] == "1",
        })
    }
}

/// A queue kept with its songs (format 2): where it plays from, the songs, its order as places among them, where it is.
#[derive(Clone, Debug, PartialEq)]
pub struct Whole {
    pub from: From,
    pub songs: Vec<Arc<Entry>>,
    pub slots: Vec<usize>,
    pub index: usize,
    pub shuffle: bool,
}

/// Where a queue plays from.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct From {
    pub kind: PlaceKind,
    /// The shared playlist it began as, "" none.
    pub playlist: String,
    pub name: String,
    pub art: Option<String>,
    pub key: Option<String>,
}

impl From {
    pub(crate) fn of(pl: &Playlist) -> Self {
        Self {
            kind: PlaceKind::Playlist,
            playlist: pl.id.clone(),
            name: pl.name.clone(),
            art: some(pl.cover_art()),
            key: Some(format!("{URI_PREFIX}{}", pl.id)),
        }
    }
}

impl Default for From {
    fn default() -> Self {
        Self {
            kind: PlaceKind::Queue,
            playlist: String::new(),
            name: String::new(),
            art: None,
            key: None,
        }
    }
}

const KINDS: [(PlaceKind, &str); 6] = [
    (PlaceKind::Album, "album"),
    (PlaceKind::Playlist, "playlist"),
    (PlaceKind::Artist, "artist"),
    (PlaceKind::Autoplay, "autoplay"),
    (PlaceKind::Queue, "queue"),
    (PlaceKind::None, "none"),
];

impl Whole {
    /// A line with the version, then one object.
    pub fn encode(&self) -> String {
        let kind = KINDS.iter().find(|k| k.0 == self.from.kind).map_or("queue", |k| k.1);
        let slots = self.slots.iter().map(|i| Value::from(*i as i64)).collect();
        let o = Object::new()
            .put("kind", kind)
            .put("playlist", &*self.from.playlist)
            .put("name", &*self.from.name)
            .put_some("art", self.from.art.as_deref())
            .put_some("key", self.from.key.as_deref())
            .put("shuffle", self.shuffle)
            .put("index", self.index as i64)
            .put("slots", Value::Array(slots))
            .put("songs", Value::Array(self.songs.iter().map(|e| e.json()).collect()));
        format!("2\n{}", Value::from(o).written())
    }

    pub fn decode(text: &str) -> Option<Self> {
        let o = read(text.strip_prefix("2\n")?).ok()?;
        let place = |v: i64| usize::try_from(v).ok();
        let mut songs = Vec::new();
        for v in o.array("songs")? {
            songs.push(Arc::new(Entry::from_json(v)?));
        }
        let slots: Vec<usize> = o
            .array("slots")?
            .iter()
            .map(|v| v.as_long().and_then(place))
            .collect::<Option<_>>()?;
        let index = place(o.long("index", -1))?;
        let mut seen = vec![false; songs.len()];
        let once = |i: &usize| seen.get_mut(*i).is_some_and(|s| !std::mem::replace(s, true));
        if index >= slots.len() || slots.len() != songs.len() || !slots.iter().all(once) {
            return None;
        }
        let kind = o.text("kind");
        Some(Self {
            from: From {
                kind: KINDS.iter().find(|k| k.1 == kind).map_or(PlaceKind::Queue, |k| k.0),
                playlist: o.text("playlist"),
                name: o.text("name"),
                art: some(&o.text("art")),
                key: some(&o.text("key")),
            },
            songs,
            slots,
            index,
            shuffle: o.bool("shuffle", false),
        })
    }
}

/// The songs a player was given at once: the one asked for, and those after it that it has too.
#[derive(Debug, Default)]
struct Run {
    songs: Vec<Arc<Entry>>,
    /// Their places in the queue.
    at: Vec<usize>,
    /// Which of them it is on.
    on: usize,
    /// The on-device player's own number of the first of them.
    base: usize,
    /// What Spotify goes on to after the last of them, which the queue does not: the last is not left to end by itself.
    rest: Vec<Arc<Entry>>,
    /// The same, when what it goes on to is not known.
    cut: bool,
    /// It was given to another device, the songs that are not Spotify's left out.
    there: bool,
}

impl Run {
    fn left(&self) -> usize {
        self.songs.len().saturating_sub(self.on + 1)
    }

    fn is_cut(&self) -> bool {
        self.cut || !self.rest.is_empty()
    }
}

/// A Spotify song of the queue playing: what was heard of it.
#[derive(Debug, Default)]
struct Spotify {
    start: i64,
    expected: String,
    saw_playing: bool,
    last_pos: i64,
    last_pos_at: i64,
    last_playing: bool,
    duration: i64,
    /// When it is looked at next, for a run that is cut.
    look_at: Option<i64>,
}

impl Spotify {
    fn by_clock(&self, now: i64) -> i64 {
        self.last_pos + if self.last_playing { now - self.last_pos_at } else { 0 }
    }
}

/// The song the queue was on when it reached one that can't be had, while the next that can is looked for.
#[derive(Debug)]
struct Passing {
    dir: i32,
    /// That song ended, by itself.
    ended: bool,
    /// How many were passed over since.
    passed: usize,
    index: usize,
    song: Arc<Entry>,
    run: Run,
    stand_in: Option<Arc<Entry>>,
}

#[derive(Debug, Default)]
pub struct Mixed {
    active: bool,
    /// A song is being handed to its source: the play that does it does not turn the queue off.
    pub dispatching: bool,
    from: From,
    /// Its songs or their order are not the playlist's any more.
    edited: bool,
    original: Arc<Vec<Arc<Entry>>>,
    /// The queue, as places in [original] (the same song can be listed twice: shuffle off goes back to this one).
    slots: Arc<Vec<usize>>,
    index: usize,
    /// The songs after the one it is on that were put there by hand end here.
    added: usize,
    run: Run,
    shuffle: bool,
    generation: u32,
    /// The song played in place of the listed one (a file gone, signed out), for the player state.
    stand_in: Option<Arc<Entry>>,
    /// Where the song it is on is still to be looked for.
    left: VecDeque<Source>,
    passing: Option<Passing>,
    spotify: Spotify,
    /// Brought back after a restart and not played yet: ▶ plays the song it was on ([Mixed::resume]).
    waiting: bool,
    /// The song the player showed when the queue came back ([Mixed::restore]); another song after it is the outside's.
    restored_on: Option<TrackId>,
    /// And where in it ([Mixed::put_back]).
    from_ms: i64,
}

fn phone(e: &Entry) -> bool {
    e.source == LOCAL || e.source == YTM
}

/// A file that is not this device's: it can't be had while its device, or its server, is not in reach.
fn from_afar(e: &Entry) -> bool {
    e.is_local() && (of_server(&e.id) || of_link(&e.id).is_some())
}

fn some(s: &str) -> Option<String> {
    (!s.is_empty()).then(|| s.to_owned())
}

/// The player's track (3:30 when the length is unknown).
pub fn track(e: &Entry) -> Option<Track> {
    Some(Track {
        id: e.track_id()?,
        title: e.title.clone(),
        artist: e.artist.clone(),
        album: e.album.clone(),
        duration_ms: if e.duration_ms > 0 { e.duration_ms } else { 210_000 },
        art: some(&e.art),
        liked: false,
        album_id: String::new(),
        artist_id: String::new(),
        app_liked: false,
    })
}

impl Mixed {
    pub fn is_active(&self) -> bool {
        self.active && !self.slots.is_empty()
    }

    pub fn index(&self) -> usize {
        self.index
    }

    pub fn shuffled(&self) -> bool {
        self.shuffle
    }

    pub fn waiting(&self) -> bool {
        self.waiting
    }

    pub fn playlist(&self) -> &str {
        &self.from.playlist
    }

    pub fn name(&self) -> &str {
        &self.from.name
    }

    /// Where its songs play from: the app's own key of the shared playlist, or the list's before it was the app's.
    pub fn source(&self) -> String {
        self.from.key.clone().unwrap_or_default()
    }

    /// Its songs, and its order as places among them.
    pub(crate) fn places(&self) -> (&Arc<Vec<Arc<Entry>>>, &Arc<Vec<usize>>) {
        (&self.original, &self.slots)
    }

    pub fn queue(&self) -> impl Iterator<Item = &Arc<Entry>> {
        self.slots.iter().map(|i| &self.original[*i])
    }

    fn queued(&self, i: usize) -> Option<&Arc<Entry>> {
        self.slots.get(i).map(|i| &self.original[*i])
    }

    /// Another play took the player.
    pub fn clear(&mut self) -> Vec<Do> {
        if self.dispatching {
            return Vec::new();
        }
        let was = std::mem::take(self);
        // (kept: a late answer for a song of the old queue is still told apart, and so is the shuffle it had)
        self.generation = was.generation;
        self.shuffle = was.shuffle;
        self.restored_on = was.restored_on;
        self.spotify = Spotify {
            expected: String::new(),
            saw_playing: false,
            look_at: None,
            ..was.spotify
        };
        if was.active {
            vec![Do::Keep(None), Do::Changed]
        } else {
            Vec::new()
        }
    }

    /// The queue as it is, to be put back later; this one is off, and nothing of that is written down.
    pub(crate) fn taken(&mut self) -> Self {
        let on = Self {
            generation: self.generation,
            shuffle: self.shuffle,
            ..Self::default()
        };
        std::mem::replace(self, on)
    }

    /// `was` is back, paused. `player_on`: the song this device's own player still has, where it stood; any other is played
    /// anew by ▶ ([Mixed::resume]), from `ms`.
    pub(crate) fn put_back(&mut self, was: Self, player_on: Option<&str>, ms: i64) -> Vec<Do> {
        *self = Self {
            // (an answer for the song before, which is still on its way, is told apart)
            generation: self.generation.max(was.generation).wrapping_add(1),
            dispatching: false,
            passing: None,
            left: VecDeque::new(),
            spotify: Spotify::default(),
            ..was
        };
        let on = self.queued(self.index).and_then(|e| e.track_id());
        let stands_in = self.stand_in.as_ref().and_then(|e| e.track_id());
        let has = player_on.is_some() && (on.as_deref() == player_on || stands_in.as_deref() == player_on);
        self.waiting = !has;
        if !has {
            self.run = Run::default();
            self.stand_in = None;
            self.from_ms = ms;
        }
        vec![self.keep(), Do::Changed]
    }

    fn take(&mut self, pl: &Playlist) {
        self.active = true;
        self.from = From::of(pl);
        self.edited = false;
        self.added = 0;
        self.run = Run::default();
        self.original = Arc::new(pl.tracks.clone());
    }

    /// The songs [songs] from [from], a list a player already plays: it is on the [index]-th of [slots], which goes on as
    /// it is ([stand_in]: played in its place). What the player goes on to by itself is not the queue's: on Spotify the song
    /// is ended here. [phone]: its number in the on-device player's own list.
    #[allow(clippy::too_many_arguments)]
    pub fn adopt(
        &mut self,
        from: From,
        songs: Vec<Arc<Entry>>,
        slots: Vec<usize>,
        index: usize,
        shuffle: bool,
        stand_in: Option<Arc<Entry>>,
        phone: Option<usize>,
        playing: bool,
        w: &dyn World,
    ) {
        self.active = true;
        self.generation += 1;
        self.waiting = false;
        self.from = from;
        self.edited = true;
        self.added = 0;
        self.original = Arc::new(songs);
        self.slots = Arc::new(slots);
        self.index = index;
        self.shuffle = shuffle;
        self.stand_in = stand_in;
        let Some(cur) = self.queued(index).cloned() else {
            self.active = false;
            return;
        };
        self.run = Run {
            songs: vec![cur.clone()],
            at: vec![index],
            base: phone.unwrap_or(0),
            cut: phone.is_none(),
            ..Run::default()
        };
        if phone.is_none() {
            let now = w.now();
            self.spotify = Spotify {
                start: now - START_GRACE_MS,
                expected: cur.id.clone(),
                saw_playing: playing,
                last_pos: w.position(),
                last_pos_at: now,
                last_playing: playing,
                duration: cur.duration_ms,
                look_at: None,
            };
        }
    }

    /// Plays [pl] from its [start]-th song; [shuffle]: the rest in a random order.
    pub fn play(&mut self, pl: &Playlist, start: i32, shuffle: bool, start_ms: i64, w: &dyn World) -> Vec<Do> {
        if pl.tracks.is_empty() {
            return Vec::new();
        }
        self.take(pl);
        self.play_from(start, shuffle, start_ms, w)
    }

    /// The same for [songs], a list that is no shared playlist (the library's songs of every source): the queue is kept
    /// with its songs. [from]: where it says it plays from.
    pub fn play_list(
        &mut self,
        from: From,
        songs: Vec<Arc<Entry>>,
        start: i32,
        shuffle: bool,
        start_ms: i64,
        w: &dyn World,
    ) -> Vec<Do> {
        if songs.is_empty() {
            return Vec::new();
        }
        self.take_list(from, songs);
        self.play_from(start, shuffle, start_ms, w)
    }

    /// The same for [songs] as they play on the device they came from, in this order of theirs.
    pub(crate) fn play_came(
        &mut self,
        from: From,
        songs: &[Arc<Entry>],
        start: i32,
        order: &Order,
        start_ms: i64,
        w: &dyn World,
    ) -> Vec<Do> {
        if songs.is_empty() {
            return Vec::new();
        }
        let (picked, slots) = order.laid(songs);
        self.take_list(from, picked);
        self.slots = Arc::new(slots);
        self.index = (start.max(0) as usize).min(self.slots.len() - 1);
        self.shuffle = order.shuffle == Some(true);
        self.play_current(start_ms, 0, w)
    }

    fn take_list(&mut self, from: From, songs: Vec<Arc<Entry>>) {
        self.active = true;
        self.from = from;
        self.edited = true;
        self.added = 0;
        self.run = Run::default();
        self.original = Arc::new(songs);
    }

    fn play_from(&mut self, start: i32, shuffle: bool, start_ms: i64, w: &dyn World) -> Vec<Do> {
        self.slots = Arc::new((0..self.original.len()).collect());
        self.index = (start.max(0) as usize).min(self.slots.len() - 1);
        self.shuffle = shuffle;
        if shuffle {
            // (any of them may be the first: not one whose device or server is not in reach)
            let can = |i: &usize| !from_afar(&self.original[*i]) || w.local_playable(&self.original[*i]);
            let from = self.index;
            self.index = (from..self.original.len()).chain(0..from).find(can).unwrap_or(from);
            self.shuffle_rest(w);
        }
        self.play_current(start_ms, 0, w)
    }

    fn shuffle_rest(&mut self, w: &dyn World) {
        let slots = Arc::make_mut(&mut self.slots);
        let cur = slots.remove(self.index);
        let draws = w.draws(slots.len());
        shuffle(slots, &draws);
        slots.insert(0, cur);
        self.index = 0;
        self.added = 0;
    }

    pub fn set_shuffle(&mut self, on: bool, w: &dyn World) -> Vec<Do> {
        if !self.is_active() {
            return Vec::new();
        }
        self.shuffle = on;
        if on {
            self.shuffle_rest(w);
        } else {
            self.index = self.slots[self.index];
            self.slots = Arc::new((0..self.original.len()).collect());
            self.added = 0;
        }
        self.changed(w)
    }

    /// [songs] in their order right after the one playing, or ([next] false) after those put there by hand before. Another
    /// device that plays the queue takes them into its own at that second place ([Added::BySpotify](crate::Added)).
    pub fn insert(&mut self, songs: Vec<Arc<Entry>>, next: bool, w: &dyn World) -> Vec<Do> {
        if !self.is_active() || songs.is_empty() {
            return Vec::new();
        }
        let first = self.index + 1;
        let there = self.run.there && w.elsewhere();
        let to = if next && !there {
            first
        } else {
            self.added.clamp(first, self.slots.len())
        };
        let n = songs.len();
        self.added = self.added.max(first) + n;
        // (beside the song before them in the list's own order too, for when shuffle goes off)
        let at = self.slots[to - 1] + 1;
        let slots = Arc::make_mut(&mut self.slots);
        slots.iter_mut().filter(|i| **i >= at).for_each(|i| *i += n);
        slots.splice(to..to, at..at + n);
        self.edited = true;
        if there {
            let run = &mut self.run;
            run.at.iter_mut().filter(|i| **i >= to).for_each(|i| *i += n);
            let k = run.at.partition_point(|i| *i < to);
            run.at.splice(k..k, to..to + n);
            run.songs.splice(k..k, songs.iter().cloned());
        }
        Arc::make_mut(&mut self.original).splice(at..at, songs);
        if there {
            return vec![self.keep(), Do::Changed];
        }
        self.changed(w)
    }

    /// More songs of the list that [came], which stand at [stands] in it. Its player goes on as it is.
    pub(crate) fn more(&mut self, came: &Came, songs: &[Arc<Entry>], stands: &[Stand], w: &dyn World) -> Vec<Do> {
        if !self.is_active() || songs.is_empty() {
            return Vec::new();
        }
        let here = Here {
            songs: &self.original,
            slots: &self.slots,
            index: self.index,
            shuffle: self.shuffle,
        };
        let id = |e: &Arc<Entry>| e.track_id().unwrap_or_default();
        let wide = widened(&here, came, (songs, stands), id, |_| false, &|n| w.draws(n));
        self.index = wide.place(self.index);
        self.added = wide.end(self.added);
        let passing = self.passing.as_mut();
        let was = passing.map(|p| {
            p.index = wide.place(p.index);
            &mut p.run
        });
        for run in was.into_iter().chain([&mut self.run]) {
            run.at.iter_mut().for_each(|i| *i = wide.place(*i));
        }
        self.original = Arc::new(wide.songs);
        self.slots = Arc::new(wide.slots);
        self.edited = true;
        if self.run.there && w.elsewhere() {
            return vec![self.keep(), Do::Changed];
        }
        self.changed(w)
    }

    /// The [i]-th song of the queue is taken out; not the one it is on.
    pub fn remove(&mut self, i: usize, w: &dyn World) -> Vec<Do> {
        if !self.is_active() || i == self.index || i >= self.slots.len() {
            return Vec::new();
        }
        let slots = Arc::make_mut(&mut self.slots);
        let at = slots.remove(i);
        slots.iter_mut().filter(|i| **i > at).for_each(|i| *i -= 1);
        Arc::make_mut(&mut self.original).remove(at);
        if i < self.index {
            self.index -= 1;
        }
        if i < self.added {
            self.added -= 1;
        }
        self.edited = true;
        self.changed(w)
    }

    /// The [i]-th song of the queue goes to the place [to]: both after the one it is on.
    pub fn move_to(&mut self, i: usize, to: usize, w: &dyn World) -> Vec<Do> {
        let after = self.index + 1..self.slots.len();
        if !self.is_active() || i == to || !after.contains(&i) || !after.contains(&to) {
            return Vec::new();
        }
        if self.shuffle {
            let slots = Arc::make_mut(&mut self.slots);
            let at = slots.remove(i);
            slots.insert(to, at);
        } else {
            let songs = Arc::make_mut(&mut self.original);
            let song = songs.remove(i);
            songs.insert(to, song);
        }
        match (i < self.added, to < self.added) {
            (true, false) => self.added -= 1,
            (false, true) => self.added += 1,
            _ => {}
        }
        self.edited = true;
        self.changed(w)
    }

    /// Songs of the queue that can't be had now, by their ids, and what plays in their places. Not in that of the song it is on.
    pub fn replace(&mut self, songs: &[(String, Arc<Entry>)], w: &dyn World) -> Vec<Do> {
        if !self.is_active() {
            return Vec::new();
        }
        let on = self.slots[self.index];
        let mut any = false;
        for (i, e) in Arc::make_mut(&mut self.original).iter_mut().enumerate() {
            let id = e.track_id();
            let new = songs.iter().find(|n| id.as_ref() == Some(&n.0));
            if let Some((_, new)) = new.filter(|_| i != on && e.is_local() && !w.local_playable(e)) {
                *e = new.clone();
                any = true;
            }
        }
        if !any {
            return Vec::new();
        }
        self.edited = true;
        self.changed(w)
    }

    /// The songs given to Spotify, as far as the queue still goes on with them, and which of them it is on.
    pub fn given(&self) -> Option<(Vec<String>, usize)> {
        let of_spotify = self.playing_now().is_some_and(|e| !phone(e));
        (self.is_active() && !self.waiting && of_spotify)
            .then(|| (self.run.songs.iter().map(|e| e.uri.clone()).collect(), self.run.on))
    }

    /// The queue after the song it is on changed: the player that has it is given the right songs to go on with.
    fn changed(&mut self, w: &dyn World) -> Vec<Do> {
        let mut out = vec![self.keep(), Do::Changed];
        // (a song looked for is given with those after it once it is found)
        if self.waiting || self.run.songs.is_empty() || self.passing.is_some() {
            return out;
        }
        let on = self.run.on;
        let mut handed = self.run.songs.split_off(on + 1);
        handed.append(&mut self.run.rest);
        self.run.at.truncate(on + 1);
        self.run.at[on] = self.index;
        let mut after = self.following(w);
        let same = handed
            .iter()
            .zip(&after)
            .take_while(|(a, i)| self.queued(**i).is_some_and(|b| Arc::ptr_eq(a, b)))
            .count();
        if !self.playing_now().is_some_and(|e| phone(e)) {
            // (what Spotify has can't be changed: it plays on as far as it is still right)
            self.run.rest = handed.split_off(same);
            after.truncate(same);
            self.give(after);
            out.extend(self.watch_end(w));
        } else if same < handed.len() || same < after.len() {
            out.push(Do::PhoneAfter(self.give(after)));
        } else {
            self.give(after);
        }
        out
    }

    /// The places of the songs after the one it is on that its player can have too.
    fn following(&self, w: &dyn World) -> Vec<usize> {
        let Some(cur) = self.queued(self.index).filter(|_| self.stand_in.is_none()) else {
            return Vec::new();
        };
        let after = self.index + 1..self.slots.len();
        let song = |i: &usize| &self.original[self.slots[*i]];
        if phone(cur) {
            after
                .take(RUN_PHONE)
                .take_while(|i| song(i).source == YTM || (song(i).is_local() && w.local_playable(song(i))))
                .collect()
        } else if self.run.there {
            after.filter(|i| !phone(song(i))).take(RUN_SPOTIFY).collect()
        } else {
            after.take(RUN_SPOTIFY).take_while(|i| !phone(song(i))).collect()
        }
    }

    /// Its player has the songs at these places too: they are given back.
    fn give(&mut self, after: Vec<usize>) -> Vec<Arc<Entry>> {
        let songs: Vec<_> = after.iter().filter_map(|i| self.queued(*i).cloned()).collect();
        self.run.songs.extend(songs.iter().cloned());
        self.run.at.extend(after);
        songs
    }

    pub fn toggle_shuffle(&mut self, w: &dyn World) -> Vec<Do> {
        self.set_shuffle(!self.shuffle, w)
    }

    fn keep(&self) -> Do {
        if self.edited {
            return Do::KeepWhole(self.whole());
        }
        Do::Keep(Some(Saved {
            playlist: self.from.playlist.clone(),
            uris: self.original.iter().map(|e| e.uri.clone()).collect(),
            slots: self.slots.to_vec(),
            index: self.index,
            shuffle: self.shuffle,
        }))
    }

    fn whole(&self) -> Whole {
        let first = if self.slots.len() > KEPT_MAX {
            self.index.saturating_sub(KEPT_BEFORE)
        } else {
            0
        };
        let kept: Vec<usize> = self.slots.iter().skip(first).take(KEPT_MAX).copied().collect();
        let mut own = kept.clone();
        own.sort_unstable();
        Whole {
            from: self.from.clone(),
            songs: own.iter().map(|i| self.original[*i].clone()).collect(),
            slots: kept.iter().filter_map(|i| own.binary_search(i).ok()).collect(),
            index: self.index - first,
            shuffle: self.shuffle,
        }
    }

    /// The same for a queue kept with its songs.
    pub fn restore_whole(&mut self, saved: Whole, player_on: Option<&str>, w: &dyn World) -> Option<Vec<Do>> {
        if self.is_active() {
            return None;
        }
        self.active = true;
        self.from = saved.from;
        self.edited = true;
        self.added = 0;
        self.run = Run::default();
        self.original = Arc::new(saved.songs);
        self.slots = Arc::new(saved.slots);
        self.index = saved.index;
        self.shuffle = saved.shuffle;
        self.back(player_on, w)
    }

    /// After a restart: the queue kept in [saved] is back on [pl], nothing played. When the playlist was edited since, it
    /// goes on from the same song in the list as it is now. [player_on]: the song the player shows (a file the phone's
    /// player brought back paused): when it is this queue's song ▶ just goes on with it, else ▶ plays it here
    /// ([Mixed::resume]). None (nothing back) for another playlist, an empty one, or the song gone from it.
    pub fn restore(&mut self, saved: &Saved, pl: &Playlist, player_on: Option<&str>, w: &dyn World) -> Option<Vec<Do>> {
        if self.is_active() || pl.id != saved.playlist || pl.tracks.is_empty() {
            return None;
        }
        let same = pl.tracks.iter().map(|t| &t.uri).eq(&saved.uris);
        let (slots, index) = if same {
            (saved.slots.clone(), saved.index)
        } else {
            let on = &saved.uris[saved.slots[saved.index]];
            (
                (0..pl.tracks.len()).collect(),
                pl.tracks.iter().position(|t| t.uri == *on)?,
            )
        };
        self.take(pl);
        self.slots = Arc::new(slots);
        self.index = index;
        self.shuffle = saved.shuffle;
        if !same && self.shuffle {
            self.shuffle_rest(w);
        }
        self.back(player_on, w)
    }

    fn back(&mut self, player_on: Option<&str>, w: &dyn World) -> Option<Vec<Do>> {
        self.stand_in = None;
        let cur = self.queued(self.index)?.clone();
        self.waiting = cur.track_id().as_deref() != player_on;
        self.restored_on = player_on.map(str::to_owned);
        let mut out = Vec::new();
        if self.waiting && player_on.is_none() {
            out.push(Do::ShowPaused(cur.clone()));
        }
        if !phone(&cur) {
            self.spotify.start = w.now();
            self.spotify.expected = cur.id.clone();
            self.spotify.saw_playing = false;
            self.spotify.last_pos = 0;
        }
        out.extend([self.keep(), Do::Changed]);
        Some(out)
    }

    /// The player's song and whether it plays, on every change: while the queue waits after a restart, another song
    /// playing, or another song than the one shown at the restore (a Connect device's state, a play started outside the
    /// router), means the queue is not the one going on: it is put away, so ⏸ / ▶ is that song's and never starts the
    /// shared playlist on this phone (no playback moved unless asked).
    pub fn follow(&mut self, id: Option<&str>, playing: bool) -> Vec<Do> {
        if !self.waiting || !self.is_active() {
            return Vec::new();
        }
        let (Some(id), Some(cur)) = (id, self.queued(self.index).and_then(|e| e.track_id())) else {
            return Vec::new();
        };
        if id != cur && (playing || self.restored_on.as_deref() != Some(id)) {
            self.clear()
        } else {
            Vec::new()
        }
    }

    /// ▶ after a restart: the song the queue was on plays (from its start); None when there is nothing to resume.
    pub fn resume(&mut self, w: &dyn World) -> Option<Vec<Do>> {
        let from = std::mem::take(&mut self.from_ms);
        (self.waiting && self.is_active()).then(|| self.play_current(from, 0, w))
    }

    /// The song at [to]; [dir]: the way it is reached, 0 when it was picked.
    fn go(&mut self, to: usize, dir: i32, w: &dyn World) -> Vec<Do> {
        self.reach(to, dir, false, w)
    }

    /// The same; [ended]: because the song it is on ended by itself.
    fn reach(&mut self, to: usize, dir: i32, ended: bool, w: &dyn World) -> Vec<Do> {
        let was = match self.passing.take() {
            _ if dir == 0 => None,
            Some(p) => Some(Passing {
                dir,
                ended: p.ended || ended,
                ..p
            }),
            None => self.queued(self.index).cloned().map(|song| Passing {
                dir,
                ended,
                passed: 0,
                index: self.index,
                song,
                run: std::mem::take(&mut self.run),
                stand_in: self.stand_in.take(),
            }),
        };
        self.index = to;
        self.play_on(0, dir, was, w)
    }

    /// The song it is on can't be had: the next one the same way that can, or that may be found in another source, plays. With
    /// none it stays on the song it came from.
    fn pass_over(&mut self, mut was: Passing, w: &dyn World) -> Vec<Do> {
        let n = self.slots.len();
        let first = (was.passed == 0).then(|| self.queued(self.index).cloned().map(Do::PassedOver));
        let mut out: Vec<Do> = first.flatten().into_iter().collect();
        loop {
            was.passed += 1;
            let over = was.ended && self.index + 1 == n && w.repeat() == Repeat::Off;
            if was.passed >= n || over {
                break;
            }
            self.index = if was.dir < 0 {
                (self.index + n - 1) % n
            } else {
                (self.index + 1) % n
            };
            let can = self
                .queued(self.index)
                .is_some_and(|e| !from_afar(e) || w.local_playable(e));
            if can || was.passed < LOOKED_FOR {
                out.extend(self.play_on(0, was.dir, Some(was), w));
                return out;
            }
        }
        // (the queue may have been put in another order meanwhile)
        let is_it = |i: usize| self.queued(i).is_some_and(|e| Arc::ptr_eq(e, &was.song));
        let at = Some(was.index)
            .filter(|i| is_it(*i))
            .or_else(|| (0..n).find(|i| is_it(*i)));
        self.index = at.unwrap_or(was.index.min(n - 1));
        self.run = was.run;
        self.stand_in = was.stand_in;
        self.spotify.look_at = None;
        if was.ended {
            out.push(Do::Stopped);
        }
        out.extend(self.changed(w));
        out
    }

    pub fn jump_to(&mut self, i: i32, w: &dyn World) -> Vec<Do> {
        match usize::try_from(i) {
            // (the device that plays has no such song: it plays on)
            Ok(i) if self.is_active() && w.elsewhere() && self.queued(i).is_some_and(|e| phone(e)) => {
                vec![Do::Say(Note::OnlySpotify)]
            }
            Ok(i) if self.is_active() && i < self.slots.len() => self.go(i, 0, w),
            _ => Vec::new(),
        }
    }

    pub fn next(&mut self, w: &dyn World) -> Vec<Do> {
        if !self.is_active() {
            return Vec::new();
        }
        self.go((self.index + 1) % self.slots.len(), 1, w)
    }

    /// ⏮: past 3 s back to the start, else the song before.
    pub fn prev(&mut self, w: &dyn World) -> Vec<Do> {
        if self.is_active() && w.position() > 3000 {
            vec![Do::Seek(0)]
        } else {
            self.prev_track(w)
        }
    }

    pub fn prev_track(&mut self, w: &dyn World) -> Vec<Do> {
        if !self.is_active() {
            return Vec::new();
        }
        let n = self.slots.len();
        self.go((self.index + n - 1) % n, -1, w)
    }

    /// The song ended by itself (a file's player, or Spotify's state); None when the queue is off.
    pub fn ended(&mut self, w: &dyn World) -> Option<Vec<Do>> {
        if !self.is_active() {
            return None;
        }
        // (the next one is looked for already)
        if let Some(p) = &mut self.passing {
            p.ended = true;
            return Some(Vec::new());
        }
        Some(match w.repeat() {
            Repeat::One => self.play_current(0, 0, w),
            _ if self.index + 1 < self.slots.len() => self.reach(self.index + 1, 1, true, w),
            Repeat::All => self.reach(0, 1, true, w),
            Repeat::Off => vec![Do::Stopped],
        })
    }

    /// A state of the in-app Spotify device while a Spotify song of the queue plays: after 1.5 s, once it has been seen
    /// playing, a pause at 0 or within 1.5 s of the end is the end. A single uri played with repeat on starts over by
    /// itself (position back near 0 after the end), and Spotify's own autoplay moves on to another song; both are the end
    /// too. With repeat one Spotify's own loop is left alone. Another of the songs it was given: it is on that one now. The
    /// queue's last song and Spotify moved on: its autoplay follows, and the queue is over.
    pub fn spotify_state(&mut self, id: &str, paused: bool, pos_ms: i64, dur_ms: i64, w: &dyn World) -> Vec<Do> {
        let Some(cur) = self.playing_now().filter(|_| self.is_active()) else {
            return Vec::new();
        };
        if phone(cur) || w.now() - self.spotify.start < START_GRACE_MS {
            return Vec::new();
        }
        let s = &mut self.spotify;
        if w.repeat() == Repeat::One {
            s.last_pos = pos_ms;
            return Vec::new();
        }
        if dur_ms > 0 {
            s.duration = dur_ms;
        }
        let mine = s.expected.is_empty() || s.expected == id;
        if !mine && let Some(k) = self.handed(id) {
            return self.moved_to(k, pos_ms, !paused, w);
        }
        let s = &mut self.spotify;
        let looped = mine && !paused && dur_ms > 5000 && s.last_pos >= dur_ms - 4000 && pos_ms < 2000;
        let moved_on = !mine && !id.is_empty();
        let by_clock = s.by_clock(w.now());
        let stopped_at_end = paused
            && mine
            && ((pos_ms == 0 && (dur_ms <= 0 || by_clock >= dur_ms - END_SLACK_MS))
                || (dur_ms > 5000 && pos_ms >= dur_ms - 1500));
        if s.saw_playing && (looped || moved_on || stopped_at_end) {
            s.saw_playing = false;
            s.last_pos = 0;
            // (the same song twice in a row)
            let on = self.run.on + 1;
            if looped && !self.run.is_cut() && self.run.songs.get(on).is_some_and(|e| e.id == id) {
                return self.moved_to(on, pos_ms, true, w);
            }
            let last = self.index + 1 == self.slots.len() && w.repeat() == Repeat::Off;
            if moved_on && last && !self.run.is_cut() {
                return self.clear();
            }
            return vec![Do::Later(self.generation)];
        }
        if !paused && pos_ms > 500 && mine {
            s.saw_playing = true;
        }
        if mine {
            s.last_pos = pos_ms;
            s.last_pos_at = w.now();
            s.last_playing = !paused;
        }
        self.watch_end(w).into_iter().collect()
    }

    /// Which of the songs after this one that Spotify was given is [id].
    fn handed(&self, id: &str) -> Option<usize> {
        let on = self.run.on + 1;
        let i = self.run.songs.iter().skip(on).position(|e| e.id == id)?;
        Some(on + i)
    }

    /// Its player went on by itself to the [k]-th of the songs it was given.
    fn moved_to(&mut self, k: usize, pos_ms: i64, playing: bool, w: &dyn World) -> Vec<Do> {
        let (Some(e), Some(at)) = (self.run.songs.get(k).cloned(), self.run.at.get(k)) else {
            return Vec::new();
        };
        self.index = *at;
        self.run.on = k;
        self.generation += 1;
        self.stand_in = None;
        let mut out = vec![self.keep()];
        if !phone(&e) {
            let now = w.now();
            self.spotify = Spotify {
                start: now - START_GRACE_MS,
                expected: e.id.clone(),
                saw_playing: false,
                last_pos: pos_ms,
                last_pos_at: now,
                last_playing: playing,
                duration: e.duration_ms,
                look_at: None,
            };
            // (back on this device, which plays the songs left out too)
            if self.run.there && !w.elsewhere() {
                let on = self.run.on;
                let next = self.run.at[on..].windows(2).take_while(|p| p[1] == p[0] + 1).count();
                self.run.there = false;
                self.run.rest = self.run.songs.split_off(on + 1 + next);
                self.run.at.truncate(on + 1 + next);
            }
            out.extend(self.watch_end(w));
        }
        out.push(Do::Changed);
        out
    }

    /// Spotify's song is the last that is right of a run that is cut: when it is to be looked at again.
    fn watch_end(&mut self, w: &dyn World) -> Option<Do> {
        let s = &mut self.spotify;
        // (another device's song is not known to the second: it goes on, and the queue puts it right then)
        if self.run.there || !self.run.is_cut() || self.run.left() > 0 || !s.last_playing || s.duration <= 0 {
            return None;
        }
        let now = w.now();
        let ms = (s.duration - CUT_MS - s.by_clock(now)).max(0);
        if s.look_at.is_some_and(|at| at <= now + ms && at >= now) {
            return None;
        }
        s.look_at = Some(now + ms);
        Some(Do::Look {
            ms,
            generation: self.generation,
        })
    }

    /// Its Spotify song was put at [ms]: near its end put back to its start it has not started over by itself.
    pub fn sought(&mut self, ms: i64, w: &dyn World) -> Vec<Do> {
        if !self.is_active() || self.playing_now().is_none_or(|e| phone(e)) {
            return Vec::new();
        }
        self.spotify.last_pos = ms;
        self.spotify.last_pos_at = w.now();
        self.watch_end(w).into_iter().collect()
    }

    /// What [Do::Look] put off: the song is over a moment before its end, so that what Spotify has next is not heard.
    pub fn look(&mut self, generation: u32, w: &dyn World) -> Vec<Do> {
        let s = &mut self.spotify;
        let now = w.now();
        if generation != self.generation || s.look_at.is_none_or(|at| at > now) {
            return Vec::new();
        }
        s.look_at = None;
        if !self.run.is_cut() || self.run.left() > 0 || !s.last_playing || w.repeat() == Repeat::One {
            return Vec::new();
        }
        if s.duration - s.by_clock(now) > CUT_MS {
            return self.watch_end(w).into_iter().collect();
        }
        self.song_over(generation, w)
    }

    /// The on-device player is on the [i]-th song of its own list, [id]: the queue follows when that is one it gave. Past
    /// the last of them it plays what comes by itself after a list, and the queue is over.
    pub fn phone_at(&mut self, i: usize, id: &str, w: &dyn World) -> Vec<Do> {
        if !self.is_active() || self.waiting || !self.playing_now().is_some_and(|e| phone(e)) {
            return Vec::new();
        }
        let Some(k) = i.checked_sub(self.run.base) else {
            return Vec::new();
        };
        match self.run.songs.get(k) {
            None if self.goes_on(w) => self.clear(),
            Some(e) if k != self.run.on && e.track_id().as_deref() == Some(id) => {
                let mut out = self.moved_to(k, 0, true, w);
                if self.run.left() < RUN_LOW {
                    let had = self.run.left();
                    self.run.songs.truncate(k + 1);
                    self.run.at.truncate(k + 1);
                    let after = self.following(w);
                    let more = after.len() > had;
                    let songs = self.give(after);
                    if more {
                        out.push(Do::PhoneAfter(songs));
                    }
                }
                out
            }
            _ => Vec::new(),
        }
    }

    /// The on-device player took only the first [n] of the songs it was given, as its own list from [base] on.
    pub fn handed_over(&mut self, base: usize, n: usize) {
        self.run.base = base;
        self.run.songs.truncate(n.max(1));
        self.run.at.truncate(n.max(1));
    }

    /// The on-device player's list from its song on, brought back after a restart: the songs of it that are the queue's.
    pub fn phone_has(&mut self, base: usize, ids: &[String]) {
        if self.waiting || !self.is_active() {
            return;
        }
        let same = |(i, id): (usize, &String)| {
            let e = self.queued(self.index + i);
            e.and_then(|e| e.track_id()).as_ref() == Some(id)
        };
        let n = ids.iter().enumerate().take_while(|x| same(*x)).count();
        self.run = Run { base, ..Run::default() };
        self.give((self.index..self.index + n).collect());
    }

    /// The on-device player's `i`-th song may follow the one it plays without the queue being asked.
    pub fn follows(&self, i: usize, w: &dyn World) -> bool {
        w.repeat() != Repeat::One && (i < self.run.base + self.run.songs.len() || self.goes_on(w))
    }

    /// The queue's last song is YouTube Music's, and its up-next follows it.
    pub fn goes_on(&self, w: &dyn World) -> bool {
        self.is_active()
            && self.index + 1 == self.slots.len()
            && self.stand_in.is_none()
            && self.queued(self.index).is_some_and(|e| e.source == YTM)
            && w.repeat() == Repeat::Off
            && w.radio()
    }

    /// 폴백 모드 is on the [k]-th song of those Spotify was given: another source plays it there, or ([spotify]) Spotify is
    /// asked to go on from it.
    pub fn list_at(&mut self, k: usize, spotify: bool, w: &dyn World) -> Vec<Do> {
        if !self.is_active() || k >= self.run.songs.len() {
            return Vec::new();
        }
        let moves = k != self.run.on;
        let out = if moves {
            self.moved_to(k, 0, false, w)
        } else {
            Vec::new()
        };
        if spotify {
            // (asked anew: it has these songs and no others)
            self.run.rest.clear();
            self.spotify.start = w.now();
            self.spotify.expected = self.run.songs[k].id.clone();
            self.spotify.saw_playing = false;
            self.spotify.last_pos = 0;
        }
        out
    }

    /// A state of the player while Spotify plays on another device: its place among the songs given to it. When it went on
    /// past them the queue's next songs of Spotify's go there too; another song playing there is not the queue's.
    pub fn follow_there(&mut self, id: &str, playing: bool, w: &dyn World) -> Vec<Do> {
        let Some(id) = id
            .strip_prefix("spotify:")
            .filter(|_| self.is_active() && !self.waiting)
        else {
            return Vec::new();
        };
        if self.playing_now().is_none_or(|e| phone(e)) || w.now() - self.spotify.start < START_GRACE_MS {
            return Vec::new();
        }
        if self.spotify.expected == id {
            self.spotify.saw_playing |= playing;
            return Vec::new();
        }
        // (someone may have gone back there)
        let before = || self.run.songs.iter().take(self.run.on).rposition(|e| e.id == id);
        if let Some(k) = self.handed(id).or_else(before) {
            let out = self.moved_to(k, 0, playing, w);
            self.spotify.saw_playing = playing;
            return out;
        }
        if !self.spotify.saw_playing || !playing {
            return Vec::new();
        }
        let more = (self.index + 1..self.slots.len()).any(|i| self.queued(i).is_some_and(|e| !phone(e)));
        if self.run.left() == 0 && more {
            self.go(self.index + 1, 1, w)
        } else {
            self.clear()
        }
    }

    /// What [Do::Later] put off: the song of that [generation] is over.
    pub fn song_over(&mut self, generation: u32, w: &dyn World) -> Vec<Do> {
        if generation != self.generation {
            return Vec::new();
        }
        self.ended(w).unwrap_or_default()
    }

    /// The first song of Spotify's from the one it is on, the way [dir].
    fn on_spotify_from(&self, dir: i32) -> Option<usize> {
        let n = self.slots.len();
        let mut i = self.index;
        for _ in 0..n {
            if self.queued(i).is_some_and(|e| !phone(e)) {
                return Some(i);
            }
            i = if dir < 0 { (i + n - 1) % n } else { (i + 1) % n };
        }
        None
    }

    /// [start_ms]: where a Spotify song starts (in the play itself: a seek after it would come too early). [dir]: the way it
    /// was reached, 0 when it was picked.
    fn play_current(&mut self, start_ms: i64, dir: i32, w: &dyn World) -> Vec<Do> {
        self.play_on(start_ms, dir, None, w)
    }

    /// The same; [was]: the song it came from, for a song that is passed over when it can't be had.
    fn play_on(&mut self, start_ms: i64, dir: i32, was: Option<Passing>, w: &dyn World) -> Vec<Do> {
        self.passing = None;
        let there = w.elsewhere();
        if there && self.queued(self.index).is_some_and(|e| phone(e)) {
            let from = self.index;
            let to = self.on_spotify_from(dir).filter(|_| dir != 0);
            // (the end of the list is not gone round without repeat)
            let round = dir > 0 && w.repeat() == Repeat::Off && to.is_some_and(|to| to < from);
            match to.filter(|_| !round) {
                Some(to) => self.index = to,
                None if dir == 0 => return vec![Do::Say(Note::OnlySpotify)],
                None => return self.clear(),
            }
        }
        self.waiting = false;
        let Some(e) = self.queued(self.index).filter(|_| self.active).cloned() else {
            return Vec::new();
        };
        self.generation += 1;
        self.stand_in = None;
        if self.index >= self.added {
            self.added = 0;
        }
        self.run = Run {
            there,
            ..Run::default()
        };
        self.run_from_here(w);
        let mut out = vec![self.keep()];
        if e.source == YTM {
            // (this phone's player, from its stream; without one: [Mixed::failed])
            out.push(self.play_phone(e));
        } else if e.is_local() {
            if !w.local_playable(&e) {
                // (the file is gone or can't be read)
                self.passing = was.filter(|_| from_afar(&e));
                if self.passing.is_none() && of_link(&e.id).is_some() {
                    // (picked: where it is comes before what may play in its place)
                    out.push(Do::PassedOver(e.clone()));
                }
                out.extend(self.look_elsewhere(e, w));
                return out;
            }
            out.push(self.play_phone(e));
        } else if !w.logged_in() {
            out.extend(self.look_elsewhere(e, w));
            return out;
        } else {
            out.push(self.play_spotify(&e, start_ms, w));
        }
        out.push(Do::Changed);
        out
    }

    /// The song it is on and those after it that its player can have at once.
    fn run_from_here(&mut self, w: &dyn World) {
        let after = self.following(w);
        self.run.songs.clear();
        self.run.at.clear();
        self.run.on = 0;
        self.give(vec![self.index]);
        self.give(after);
    }

    /// [song] plays in the place of the one it is on: alone.
    fn alone(&mut self) {
        self.run.songs.truncate(1);
        self.run.at.truncate(1);
    }

    fn play_phone(&mut self, song: Arc<Entry>) -> Do {
        self.spotify.expected.clear();
        self.spotify.saw_playing = false;
        self.spotify.look_at = None;
        Do::PlayPhone {
            song,
            after: self.run.songs.iter().skip(1).cloned().collect(),
        }
    }

    fn play_spotify(&mut self, e: &Entry, start_ms: i64, w: &dyn World) -> Do {
        let now = w.now();
        self.spotify = Spotify {
            start: now,
            expected: e.id.clone(),
            saw_playing: false,
            last_pos: start_ms,
            last_pos_at: now,
            last_playing: false,
            duration: e.duration_ms,
            look_at: None,
        };
        Do::PlaySpotify {
            uri: e.uri.clone(),
            from_ms: start_ms,
            after: self.run.songs.iter().skip(1).map(|e| e.uri.clone()).collect(),
        }
    }

    fn look_elsewhere(&mut self, e: Arc<Entry>, w: &dyn World) -> Vec<Do> {
        // (01-02: a file is never replaced by what YouTube Music finds by its title, often a cover, unasked. The other
        // sources take the same recording, or ask)
        let file = e.is_local();
        self.left = w
            .looks_in(&e)
            .into_iter()
            .filter(|s| !file || *s != Source::Ytm)
            .collect();
        self.look_on(e, w)
    }

    /// The song it is on is looked for in the next of the sources left.
    fn look_on(&mut self, entry: Arc<Entry>, w: &dyn World) -> Vec<Do> {
        let generation = self.generation;
        while let Some(s) = self.left.pop_front() {
            match s {
                Source::Spotify => return vec![Do::FindOnSpotify { entry, generation }],
                Source::Ytm => return vec![Do::FindOnYtm { entry, generation }],
                Source::Phone => {
                    if let Some(same) = w.find_local(&entry) {
                        return self.ask_then(entry, Arc::new(same), false, w);
                    }
                }
            }
        }
        if let Some(was) = self.passing.take() {
            return self.pass_over(was, w);
        }
        vec![Do::Say(if entry.source == SPOTIFY {
            Note::LoginNeeded
        } else {
            Note::NotFound
        })]
    }

    /// The song it is on, a YouTube Music song, has no stream to play: it is looked for elsewhere. None: nowhere to look,
    /// or it is not this queue's.
    pub fn failed(&mut self, id: &str, w: &dyn World) -> Option<Vec<Do>> {
        let e = self.queued(self.index)?.clone();
        if !self.playing(id) || self.stand_in.is_some() || e.source != YTM {
            return None;
        }
        self.left = w.looks_in(&e).into();
        (!self.left.is_empty()).then(|| self.look_on(e, w))
    }

    /// The song it is on and the one playing in its place.
    pub fn standing_in(&self) -> Option<(&Arc<Entry>, &Arc<Entry>)> {
        Some((self.queued(self.index)?, self.stand_in.as_ref()?))
    }

    /// The song it is on once more (the one that played in its place was not it).
    pub fn again(&mut self, w: &dyn World) -> Vec<Do> {
        self.play_current(0, 0, w)
    }

    /// The queue reached this song by itself and passes over what it can't have: nobody is asked whether another song of
    /// its name may play.
    pub fn is_passing(&self) -> bool {
        self.passing.is_some()
    }

    /// The answer to [Do::FindOnYtm]: what its rules take is sure.
    pub fn found_on_ytm(&mut self, entry: Arc<Entry>, generation: u32, same: Option<Entry>, w: &dyn World) -> Vec<Do> {
        if generation != self.generation || !self.is_active() {
            return Vec::new();
        }
        let Some(same) = same.map(Arc::new) else {
            return self.look_on(entry, w);
        };
        self.passing = None;
        self.stand_in = Some(same.clone());
        self.alone();
        let play = self.play_phone(same);
        vec![Do::Say(Note::FromYtm), play, Do::Changed]
    }

    /// The answer to [Do::FindOnSpotify].
    pub fn found(&mut self, entry: Arc<Entry>, generation: u32, same: Option<Entry>, w: &dyn World) -> Vec<Do> {
        if generation != self.generation || !self.is_active() {
            return Vec::new();
        }
        match same {
            None => self.look_on(entry, w),
            Some(same) => self.ask_then(entry, Arc::new(same), true, w),
        }
    }

    /// [same] at once for the same ISRC; for a name match only after the user says yes.
    fn ask_then(&mut self, entry: Arc<Entry>, same: Arc<Entry>, on_spotify: bool, w: &dyn World) -> Vec<Do> {
        if match_of(&song(&entry), &song(&same)) == Match::Isrc {
            self.play_same(same, on_spotify, false, w)
        } else {
            vec![Do::Confirm {
                entry,
                same,
                generation: self.generation,
                on_spotify,
            }]
        }
    }

    /// The answer to [Do::Confirm]: only while the queue is still on that song (a skip or a new list meanwhile: the late
    /// answer does nothing). No: nothing plays.
    pub fn answered(
        &mut self,
        same: Arc<Entry>,
        generation: u32,
        on_spotify: bool,
        yes: bool,
        w: &dyn World,
    ) -> Vec<Do> {
        if yes && generation == self.generation && self.is_active() {
            self.play_same(same, on_spotify, true, w)
        } else {
            Vec::new()
        }
    }

    fn play_same(&mut self, same: Arc<Entry>, on_spotify: bool, named: bool, w: &dyn World) -> Vec<Do> {
        self.passing = None;
        self.stand_in = Some(same.clone());
        self.alone();
        let (note, play) = if on_spotify {
            (Note::FromSpotify { named }, self.play_spotify(&same, 0, w))
        } else {
            (Note::FromPhone { named }, self.play_phone(same))
        };
        vec![Do::Say(note), play, Do::Changed]
    }

    /// Its song is another device's file, which was told of before it was looked for ([Do::PassedOver]).
    pub(crate) fn is_told(&self) -> bool {
        self.queued(self.index).is_some_and(|e| of_link(&e.id).is_some())
    }

    /// The song the player should be showing now: the listed one, or the one playing in its place.
    fn playing_now(&self) -> Option<&Arc<Entry>> {
        self.stand_in.as_ref().or_else(|| self.queued(self.index))
    }

    /// The player state while the queue plays: where it plays from (the playlist, its picture and song count), the songs
    /// after this one, and shuffle. Unchanged when off, or when the player is not on the queue's song (yet).
    pub fn overlay(&self, s: &mut State) {
        if !s.track.as_ref().is_some_and(|t| self.playing(&t.id)) {
            return;
        }
        if let Some((place, after)) = self.place() {
            s.context = place;
            if *s.up_next != after {
                s.up_next = Arc::new(after);
            }
            s.shuffle = self.shuffle;
        }
    }

    /// Where the queue plays from and the songs after the one it is on; None when off. Also for a song that plays in the
    /// place of the queue's Spotify song from YouTube Music (폴백 모드's stand-in): it is still this playlist's.
    pub fn place(&self) -> Option<(Place, Vec<Track>)> {
        if !self.is_active() {
            return None;
        }
        let place = Place {
            kind: self.from.kind,
            name: self.from.name.clone(),
            art: self.from.art.clone(),
            uri: self.from.key.clone(),
            count: self.slots.len() as i32,
        };
        let after = self
            .queue()
            .skip(self.index + 1)
            .take(UP_NEXT_MAX)
            .filter_map(|e| track(e))
            .collect();
        Some((place, after))
    }

    /// Whether [id] is the queue's song now (the player's own end handling then stays out of the way).
    pub fn playing(&self, id: &str) -> bool {
        self.is_active() && self.playing_now().and_then(|e| e.track_id()).is_some_and(|t| t == id)
    }
}
