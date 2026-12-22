//! A shared playlist playing: the app holds the queue and hands each song to its own source, one at a time. A song on the
//! phone goes to the on-device player as a one-song list; a Spotify song is played as a single uri, and its end is read
//! from the in-app device's states ([Mixed::spotify_state]). A song its source cannot play is looked for in the others
//! ([World::looks_in]): a file gone from the phone, a Spotify song while signed out, a YouTube Music song without a stream.
//! Any other play turns the queue off ([Mixed::clear]; not while a song is being handed over,
//! [Mixed::dispatching]).
//!
//! It does nothing itself: each call answers what is to be done, in order ([Do]).

use crate::phone::shuffle;
use crate::resolve::{Source, song};
use crate::state::{Place, PlaceKind, Repeat, State, Track, TrackId};
use siren_match::names::{Match, match_of};
use siren_sync::entry::{Entry, LOCAL, Playlist, SPOTIFY, YTM};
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
}

/// To be done, in order.
#[derive(Clone, Debug, PartialEq)]
pub enum Do {
    /// Plays a file, or a YouTube Music song, alone, the playlist named as where it plays from ([Mixed::source]).
    PlayPhone(Arc<Entry>),
    /// Plays a Spotify song alone, from a place in it.
    PlaySpotify {
        uri: String,
        from_ms: i64,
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
    /// After a restart, with nothing in the player: the song shown paused, so ▶ is there to go on with it.
    ShowPaused(Arc<Entry>),
    Say(Note),
    Seek(i64),
    /// The end of the list with repeat off: the player stops where it is.
    Stopped,
    /// The queue or its order changed: the player state follows ([Mixed::overlay]).
    Changed,
    /// [Mixed::song_over], once what goes on now is done.
    Later(u32),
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

/// A Spotify song of the queue playing: what was heard of it.
#[derive(Debug, Default)]
struct Spotify {
    start: i64,
    expected: String,
    saw_playing: bool,
    last_pos: i64,
    last_pos_at: i64,
    last_playing: bool,
}

#[derive(Debug, Default)]
pub struct Mixed {
    active: bool,
    /// A song is being handed to its source: the play that does it does not turn the queue off.
    pub dispatching: bool,
    playlist: String,
    name: String,
    art: Option<String>,
    original: Arc<Vec<Arc<Entry>>>,
    /// The queue, as places in [original] (the same song can be listed twice: shuffle off goes back to this one).
    slots: Arc<Vec<usize>>,
    index: usize,
    shuffle: bool,
    generation: u32,
    /// The song played in place of the listed one (a file gone, signed out), for the player state.
    stand_in: Option<Arc<Entry>>,
    /// Where the song it is on is still to be looked for.
    left: VecDeque<Source>,
    spotify: Spotify,
    /// Brought back after a restart and not played yet: ▶ plays the song it was on ([Mixed::resume]).
    waiting: bool,
    /// The song the player showed when the queue came back ([Mixed::restore]); another song after it is the outside's.
    restored_on: Option<TrackId>,
}

fn phone(e: &Entry) -> bool {
    e.source == LOCAL || e.source == YTM
}

fn some(s: &str) -> Option<String> {
    (!s.is_empty()).then(|| s.to_owned())
}

/// The chosen picture, else the first song's.
fn cover_of(pl: &Playlist) -> &str {
    let of_song = || {
        pl.tracks
            .iter()
            .map(|t| t.art.as_str())
            .find(|a| !a.is_empty())
            .unwrap_or_default()
    };
    if pl.cover.is_empty() { of_song() } else { &pl.cover }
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
        &self.playlist
    }

    pub fn name(&self) -> &str {
        &self.name
    }

    /// Where its songs play from: the app's own key of the playlist.
    pub fn source(&self) -> String {
        format!("{URI_PREFIX}{}", self.playlist)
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
            ..was.spotify
        };
        if was.active {
            vec![Do::Keep(None), Do::Changed]
        } else {
            Vec::new()
        }
    }

    fn take(&mut self, pl: &Playlist) {
        self.active = true;
        self.playlist = pl.id.clone();
        self.name = pl.name.clone();
        self.art = some(cover_of(pl));
        self.original = Arc::new(pl.tracks.clone());
    }

    /// Plays [pl] from its [start]-th song; [shuffle]: the rest in a random order.
    pub fn play(&mut self, pl: &Playlist, start: i32, shuffle: bool, start_ms: i64, w: &dyn World) -> Vec<Do> {
        if pl.tracks.is_empty() {
            return Vec::new();
        }
        self.take(pl);
        self.slots = Arc::new((0..pl.tracks.len()).collect());
        self.index = (start.max(0) as usize).min(self.slots.len() - 1);
        self.shuffle = shuffle;
        if shuffle {
            self.shuffle_rest(w);
        }
        self.play_current(start_ms, w)
    }

    fn shuffle_rest(&mut self, w: &dyn World) {
        let slots = Arc::make_mut(&mut self.slots);
        let cur = slots.remove(self.index);
        let draws = w.draws(slots.len());
        shuffle(slots, &draws);
        slots.insert(0, cur);
        self.index = 0;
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
        }
        vec![self.keep(), Do::Changed]
    }

    pub fn toggle_shuffle(&mut self, w: &dyn World) -> Vec<Do> {
        self.set_shuffle(!self.shuffle, w)
    }

    fn keep(&self) -> Do {
        Do::Keep(Some(Saved {
            playlist: self.playlist.clone(),
            uris: self.original.iter().map(|e| e.uri.clone()).collect(),
            slots: self.slots.to_vec(),
            index: self.index,
            shuffle: self.shuffle,
        }))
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
        (self.waiting && self.is_active()).then(|| self.play_current(0, w))
    }

    fn go(&mut self, to: usize, w: &dyn World) -> Vec<Do> {
        self.index = to;
        self.play_current(0, w)
    }

    pub fn jump_to(&mut self, i: i32, w: &dyn World) -> Vec<Do> {
        match usize::try_from(i) {
            Ok(i) if self.is_active() && i < self.slots.len() => self.go(i, w),
            _ => Vec::new(),
        }
    }

    pub fn next(&mut self, w: &dyn World) -> Vec<Do> {
        if !self.is_active() {
            return Vec::new();
        }
        self.go((self.index + 1) % self.slots.len(), w)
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
        self.go((self.index + n - 1) % n, w)
    }

    /// The song ended by itself (a file's player, or Spotify's state); None when the queue is off.
    pub fn ended(&mut self, w: &dyn World) -> Option<Vec<Do>> {
        if !self.is_active() {
            return None;
        }
        Some(match w.repeat() {
            Repeat::One => self.play_current(0, w),
            _ if self.index + 1 < self.slots.len() => self.go(self.index + 1, w),
            Repeat::All => self.go(0, w),
            Repeat::Off => vec![Do::Stopped],
        })
    }

    /// A state of the in-app Spotify device while a Spotify song of the queue plays: after 1.5 s, once it has been seen
    /// playing, a pause at 0 or within 1.5 s of the end is the end. A single uri played with repeat on starts over by
    /// itself (position back near 0 after the end), and Spotify's own autoplay moves on to another song; both are the end
    /// too. With repeat one Spotify's own loop is left alone.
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
        let mine = s.expected.is_empty() || s.expected == id;
        let looped = mine && !paused && dur_ms > 5000 && s.last_pos >= dur_ms - 4000 && pos_ms < 2000;
        let moved_on = !mine && !id.is_empty();
        let by_clock = s.last_pos + if s.last_playing { w.now() - s.last_pos_at } else { 0 };
        let stopped_at_end = paused
            && mine
            && ((pos_ms == 0 && (dur_ms <= 0 || by_clock >= dur_ms - END_SLACK_MS))
                || (dur_ms > 5000 && pos_ms >= dur_ms - 1500));
        if s.saw_playing && (looped || moved_on || stopped_at_end) {
            s.saw_playing = false;
            s.last_pos = 0;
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
        Vec::new()
    }

    /// What [Do::Later] put off: the song of that [generation] is over.
    pub fn song_over(&mut self, generation: u32, w: &dyn World) -> Vec<Do> {
        if generation != self.generation {
            return Vec::new();
        }
        self.ended(w).unwrap_or_default()
    }

    /// [start_ms]: where a Spotify song starts (in the play itself: a seek after it would come too early).
    fn play_current(&mut self, start_ms: i64, w: &dyn World) -> Vec<Do> {
        self.waiting = false;
        let Some(e) = self.queued(self.index).filter(|_| self.active).cloned() else {
            return Vec::new();
        };
        self.generation += 1;
        self.stand_in = None;
        let mut out = vec![self.keep()];
        if e.source == YTM {
            // (this phone's player, from its stream; without one: [Mixed::failed])
            out.push(self.play_phone(e));
        } else if e.is_local() {
            if !w.local_playable(&e) {
                // (the file is gone or can't be read)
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

    fn play_phone(&mut self, e: Arc<Entry>) -> Do {
        self.spotify.expected.clear();
        self.spotify.saw_playing = false;
        Do::PlayPhone(e)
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
        };
        Do::PlaySpotify {
            uri: e.uri.clone(),
            from_ms: start_ms,
        }
    }

    fn look_elsewhere(&mut self, e: Arc<Entry>, w: &dyn World) -> Vec<Do> {
        self.left = w.looks_in(&e).into();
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
        self.play_current(0, w)
    }

    /// The answer to [Do::FindOnYtm]: what its rules take is sure.
    pub fn found_on_ytm(&mut self, entry: Arc<Entry>, generation: u32, same: Option<Entry>, w: &dyn World) -> Vec<Do> {
        if generation != self.generation || !self.is_active() {
            return Vec::new();
        }
        let Some(same) = same.map(Arc::new) else {
            return self.look_on(entry, w);
        };
        self.stand_in = Some(same.clone());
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
        self.stand_in = Some(same.clone());
        let (note, play) = if on_spotify {
            (Note::FromSpotify { named }, self.play_spotify(&same, 0, w))
        } else {
            (Note::FromPhone { named }, self.play_phone(same))
        };
        vec![Do::Say(note), play, Do::Changed]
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
            kind: PlaceKind::Playlist,
            name: self.name.clone(),
            art: self.art.clone(),
            uri: Some(self.source()),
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
