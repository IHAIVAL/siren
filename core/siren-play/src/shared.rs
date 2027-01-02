//! The app's own queue ([`crate::mixed::Mixed`]): what it says, done, and how a list one player has becomes it.

use crate::book::list_entry;
use crate::came::{Came, Order, Stand};
use crate::host::{Far, Said};
use crate::known::{Found, ListSong, YtmRow};
use crate::mixed::{Do, From, Mixed, Note, Saved, Whole, track};
use crate::phone::shuffle;
use crate::resolve::{Source, song};
use crate::shell::Setting;
use crate::song::PhoneSong;
use crate::state::{Place, PlaceKind, Playback, Track, TrackId};
use crate::{Brain, Due};
use siren_match::links::Sure;
use siren_match::names::{Match, match_of};
use siren_sync::entry::{LOCAL, SPOTIFY, YTM};
use siren_sync::{Entry, Playlist};
use std::collections::{HashMap, VecDeque};
use std::sync::Arc;

/// The setting the queue is kept under across a restart.
const KEPT: &str = "mixed_queue";

/// What waits for an answer from the app.
pub(crate) enum Question {
    OnSpotify {
        entry: Arc<Entry>,
        generation: u32,
    },
    OnYtm {
        entry: Arc<Entry>,
        generation: u32,
    },
    MayPlay {
        same: Arc<Entry>,
        generation: u32,
        on_spotify: bool,
    },
}

/// The queue as the app may ask for it at any time.
#[derive(Clone, Default)]
pub struct Shared {
    pub active: bool,
    pub playlist: String,
    pub index: usize,
    pub waiting: bool,
    /// The songs after the one it is on.
    pub left: usize,
    /// The song playing in place of the one it is on.
    pub stand_in: Option<TrackId>,
    songs: Arc<Vec<Arc<Entry>>>,
    slots: Arc<Vec<usize>>,
}

impl Shared {
    pub(crate) fn of(m: &Mixed) -> Self {
        let (songs, slots) = m.places();
        Self {
            active: m.is_active(),
            playlist: m.playlist().to_owned(),
            index: m.index(),
            waiting: m.waiting(),
            left: slots.len().saturating_sub(m.index() + 1),
            stand_in: stand_in(m),
            songs: songs.clone(),
            slots: slots.clone(),
        }
    }

    pub(crate) fn is_of(&self, m: &Mixed) -> bool {
        let (songs, slots) = m.places();
        Arc::ptr_eq(&self.songs, songs)
            && Arc::ptr_eq(&self.slots, slots)
            && self.index == m.index()
            && self.waiting == m.waiting()
            && self.active == m.is_active()
            && self.playlist == m.playlist()
            && self.stand_in == stand_in(m)
    }

    /// Of each of them its place in the order they were picked in.
    pub fn picked(&self) -> &[usize] {
        &self.slots
    }

    /// Its songs in the order they play.
    pub fn queue(&self) -> Vec<Entry> {
        self.slots.iter().map(|i| (*self.songs[*i]).clone()).collect()
    }
}

fn stand_in(m: &Mixed) -> Option<TrackId> {
    m.standing_in().and_then(|(_, s)| s.track_id())
}

/// A song as YouTube Music's searches look for it, asked for by the player's id of it.
fn wanted(e: &Entry) -> ListSong {
    ListSong {
        uri: if e.source == SPOTIFY {
            e.uri.clone()
        } else {
            e.track_id().unwrap_or_default()
        },
        title: e.title.clone(),
        artist: e.artist.clone(),
        duration_ms: e.duration_ms,
        art: Some(e.art.clone()).filter(|a| !a.is_empty()),
        album: e.album.clone(),
        album_id: String::new(),
        playable: true,
        listed: false,
    }
}

/// A row of YouTube Music that plays in `e`'s place.
fn on_ytm(y: YtmRow, e: &Entry) -> Entry {
    Entry {
        source: YTM.into(),
        uri: format!("ytm:{}", y.id),
        id: y.id,
        title: y.title,
        artist: if y.artist.is_empty() { y.subtitle } else { y.artist },
        album: y.album,
        art: y.thumb,
        artist_uri: y.artist_id,
        album_uri: y.album_id,
        duration_ms: if y.duration_ms > 0 {
            y.duration_ms
        } else {
            e.duration_ms
        },
        ..Entry::default()
    }
}

impl Brain {
    pub(crate) fn perform(&mut self, what: Vec<Do>) {
        for d in what {
            match d {
                Do::PlayPhone { song, after } => self.dispatch(|b| b.play_entries(song, after)),
                Do::PhoneAfter(songs) => {
                    let songs = self.files(songs.iter());
                    self.phone_after(songs);
                }
                Do::PlaySpotify { uri, from_ms, after } => {
                    let uris = std::iter::once(uri).chain(after).collect();
                    self.dispatch(|b| b.play_uris(uris, 0, from_ms, false));
                }
                Do::FindOnSpotify { entry, generation } => {
                    if let Some(same) = self.on_spotify_before(&entry) {
                        let next = self.mixed.answered(Arc::new(same), generation, true, true, &self.book);
                        self.perform(next);
                        continue;
                    }
                    let ticket = self.ask(Question::OnSpotify {
                        entry: entry.clone(),
                        generation,
                    });
                    self.book.host.find_on_spotify(&entry, ticket);
                }
                Do::FindOnYtm { entry, generation } => {
                    let w = wanted(&entry);
                    if entry.source == SPOTIFY && self.book.known.known(&w.uri, self.shell.clock()).is_none() {
                        self.book.host.say(Said::Looking, &w.title);
                    }
                    let ticket = self.ask(Question::OnYtm { entry, generation });
                    self.book.host.look_up(w, Some(ticket), false);
                }
                Do::Confirm {
                    entry,
                    same,
                    generation,
                    on_spotify,
                } => {
                    // (the user took it for the song before)
                    let ids = entry.track_id().zip(same.track_id());
                    if ids.is_some_and(|(a, b)| self.book.known.are_linked(&a, &b)) {
                        let next = self.mixed.answered(same, generation, on_spotify, true, &self.book);
                        self.perform(next);
                        continue;
                    }
                    if self.mixed.is_passing() {
                        let next = self.mixed.found(entry, generation, None, &self.book);
                        self.perform(next);
                        continue;
                    }
                    let ticket = self.ask(Question::MayPlay {
                        same: same.clone(),
                        generation,
                        on_spotify,
                    });
                    self.book.host.confirm(&entry, &same, ticket);
                }
                Do::Keep(saved) => {
                    if saved.is_none()
                        && let Some(s) = &self.book.spotify
                    {
                        s.of_queue(false);
                    }
                    self.shell
                        .keep(vec![Setting::Text(KEPT, saved.as_ref().map(Saved::encode))]);
                }
                Do::KeepWhole(saved) => self.shell.keep(vec![Setting::Text(KEPT, Some(saved.encode()))]),
                Do::ShowPaused(e) => self.show_paused(&e),
                Do::Say(n) => {
                    if !matches!(n, Note::LoginNeeded | Note::NotFound | Note::OnlySpotify) {
                        self.keep_pair();
                    } else if n != Note::OnlySpotify {
                        self.phone_rest_if_over();
                    }
                    if n != Note::NotFound || !self.mixed.is_told() {
                        self.book.host.note(n);
                    }
                }
                Do::PassedOver(e) => self.shell.say_unreachable(self.file(&e).as_ref()),
                Do::Seek(ms) => self.seek(ms),
                Do::Stopped => {
                    let now = self.shell.clock();
                    self.store.update(|s| {
                        s.playback.playing = false;
                        s.playback.position_ms = 0;
                        s.playback.reported_at_ms = now;
                    });
                }
                Do::Changed => {
                    self.list_follows_queue();
                    self.lay_shared_over();
                }
                Do::Later(generation) => {
                    let next = self.mixed.song_over(generation, &self.book);
                    self.perform(next);
                }
                Do::Look { ms, generation } => self.later(ms, Due::QueueLook(generation)),
            }
        }
    }

    pub(crate) fn queue_list_at(&mut self, i: usize, spotify: bool) {
        let d = self.mixed.list_at(i, spotify, &self.book);
        self.perform(d);
    }

    pub(crate) fn queue_look(&mut self, generation: u32) {
        let d = self.mixed.look(generation, &self.book);
        self.perform(d);
    }

    /// Hands a song to its source: that play does not turn the queue off.
    fn dispatch(&mut self, play: impl FnOnce(&mut Self)) {
        self.mixed.dispatching = true;
        play(self);
        self.mixed.dispatching = false;
    }

    /// The songs as this device's player plays them, up to the first that is not there.
    fn files<'a>(&self, songs: impl Iterator<Item = &'a Arc<Entry>>) -> Vec<Arc<PhoneSong>> {
        songs.map_while(|e| self.file(e)).map(Arc::new).collect()
    }

    fn file(&self, e: &Entry) -> Option<PhoneSong> {
        if e.source != YTM {
            return self.book.host.file(e);
        }
        let e = e.clone();
        Some(PhoneSong {
            ytm_album: e.album_uri,
            ytm_artist: e.artist_uri,
            ..PhoneSong::of_ytm(&e.id, e.title, e.artist, e.album, e.duration_ms, e.art)
        })
    }

    fn play_entries(&mut self, song: Arc<Entry>, after: Vec<Arc<Entry>>) {
        let songs = self.files(std::iter::once(&song).chain(&after));
        if songs.is_empty() {
            return;
        }
        self.mixed.handed_over(0, songs.len());
        let key = Some(self.mixed.source()).filter(|k| !k.is_empty());
        let name = self.mixed.name().to_owned();
        self.play_phone_songs(songs, 0, key, Some(name), false);
    }

    /// This device's player is on another song of its list: the queue follows.
    pub(crate) fn queue_follows_phone(&mut self) {
        let Some((i, id)) = self.phone_place().filter(|_| !self.mixed.dispatching) else {
            return;
        };
        let d = self.mixed.phone_at(i, &id, &self.book);
        self.perform(d);
    }

    /// The song it is on and the one that plays in its place are written down as the same.
    fn keep_pair(&self) {
        if let Some((e, same)) = self.mixed.standing_in()
            && let Some((a, b)) = e.track_id().zip(same.track_id())
        {
            let sure = match match_of(&song(e), &song(same)) {
                Match::Isrc => Sure::Isrc,
                _ => Sure::Name,
            };
            self.book.known.pair(&a, &b, sure);
        }
    }

    /// `e` as Spotify has it, when that was found before.
    fn on_spotify_before(&self, e: &Entry) -> Option<Entry> {
        let id = self.book.known.linked(&e.track_id()?, Source::Spotify)?;
        let id = id.strip_prefix("spotify:")?;
        Some(Entry {
            source: SPOTIFY.into(),
            id: id.to_owned(),
            uri: format!("spotify:track:{id}"),
            artist_uri: String::new(),
            album_uri: String::new(),
            ..e.clone()
        })
    }

    fn ask(&mut self, q: Question) -> u64 {
        self.last_token += 1;
        self.questions.insert(self.last_token, q);
        self.last_token
    }

    fn show_paused(&self, e: &Entry) {
        let Some(t) = track(e) else { return };
        let now = self.shell.clock();
        self.store.update(|s| {
            if s.track.is_none() {
                s.playback = Playback {
                    reported_at_ms: now,
                    duration_ms: t.duration_ms,
                    ..Playback::default()
                };
                s.track = Some(t);
            }
        });
    }

    fn lay_shared_over(&self) {
        // (what comes by itself after the last song is the player's to say)
        let more = self.mixed.goes_on(&self.book);
        self.store.update(|s| {
            let up = more.then(|| s.up_next.clone());
            self.mixed.overlay(s);
            if let Some(up) = up {
                s.up_next = up;
            }
        });
    }

    // ---- what comes in

    /// Plays `pl` from its `start`-th song, that one from `start_ms`; `shuffled`: the rest in a random order.
    pub fn shared_play(&mut self, pl: &Playlist, start: i32, shuffled: bool, start_ms: i64) {
        self.begins();
        self.came = None;
        let d = self.mixed.play(pl, start, shuffled, start_ms, &self.book);
        self.perform(d);
    }

    /// Plays `pl` as it came from another device, in this order. (It is that device's copy, which is no playlist here to read
    /// again: it is kept with its songs.)
    pub fn shared_came(&mut self, pl: &Playlist, start: i32, order: &Order, start_ms: i64) {
        self.queue_came(From::of(pl), pl.tracks.clone(), start, order, start_ms);
    }

    /// The same for songs of any source, `at` where it says it plays from.
    pub fn list_came(&mut self, songs: Vec<Entry>, at: Place, start: i32, order: &Order, start_ms: i64) {
        let songs = songs.into_iter().map(Arc::new).collect();
        let from = From {
            kind: at.kind,
            ..from(at)
        };
        self.queue_came(from, songs, start, order, start_ms);
    }

    fn queue_came(&mut self, from: From, songs: Vec<Arc<Entry>>, start: i32, order: &Order, start_ms: i64) {
        self.begins();
        let ids = songs.iter().map(|e| e.track_id().unwrap_or_default());
        self.came = Some(Came::new(ids, order));
        let d = self.mixed.play_came(from, &songs, start, order, start_ms, &self.book);
        self.perform(d);
    }

    /// More songs of the list that came from another device, which stand at `stands` in it: they go into the queue around
    /// those it began with, and the one playing plays on. Once for a list, all of them; nothing when another plays by now.
    pub fn queue_more(&mut self, songs: More, stands: &[Stand]) {
        let Some(came) = self.came.take() else { return };
        if self.mixed.is_active() {
            let songs: Vec<Arc<Entry>> = match songs {
                More::Songs(l) => l.iter().map(|s| Arc::new(entry_of(s))).collect(),
                More::Entries(l) => l.into_iter().map(Arc::new).collect(),
            };
            let d = self.mixed.more(&came, &songs, stands, &self.book);
            self.perform(d);
        } else if let More::Songs(songs) = songs
            && self.phone_owns()
            && self.stand_in_now().is_none()
        {
            self.phone_more(&came, songs, stands);
        }
    }

    /// Songs of any source as one list, `at` where it says it plays from.
    pub fn play_list(&mut self, songs: Vec<Entry>, at: Place, start: i32, shuffled: bool, start_ms: i64) {
        if self.book.host.remote() {
            self.book.host.far(Far::Queue {
                songs,
                at,
                index: start,
                shuffled,
            });
            return;
        }
        self.begins();
        self.came = None;
        let songs = songs.into_iter().map(Arc::new).collect();
        let from = From {
            kind: at.kind,
            ..from(at)
        };
        let d = self.mixed.play_list(from, songs, start, shuffled, start_ms, &self.book);
        self.perform(d);
    }

    pub fn shared_clear(&mut self) {
        if !self.mixed.dispatching {
            self.came = None;
        }
        let d = self.mixed.clear();
        self.perform(d);
    }

    /// The queue kept in `saved` is back, nothing played; false: it can't be. `pl`: the playlist it is of, when it is kept
    /// without its songs.
    pub fn shared_restore(&mut self, saved: &str, pl: Option<&Playlist>) -> bool {
        let on = self.store.with(|s| s.track.as_ref().map(|t| t.id.clone()));
        let back = if let Some(whole) = Whole::decode(saved) {
            self.mixed.restore_whole(whole, on.as_deref(), &self.book)
        } else {
            Saved::decode(saved)
                .zip(pl)
                .and_then(|(s, pl)| self.mixed.restore(&s, pl, on.as_deref(), &self.book))
        };
        let is_back = back.is_some();
        self.perform(back.unwrap_or_default());
        if is_back && let Some((i, _)) = self.phone_place() {
            let ids: Vec<String> = self.phone.queue.iter().skip(i).map(|s| s.track_id()).collect();
            self.mixed.phone_has(i, &ids);
        }
        is_back
    }

    // ---- songs put into what plays

    /// `song` right after the one playing, or (`next` false) after those put there before. Into the player's own list when
    /// its songs are of that player; else what plays becomes the app's queue, the song playing not cut.
    pub fn enqueue(&mut self, song: Entry, next: bool) -> Added {
        self.enqueue_all(vec![song], next)
    }

    /// The same with several, in their order, at once: all of them, or none (`No`, and `BySpotify`: it takes one at a time).
    pub fn enqueue_all(&mut self, songs: Vec<Entry>, next: bool) -> Added {
        let on_spotify = songs.iter().all(|e| e.source == SPOTIFY);
        let of_spotify = songs.iter().any(|e| e.source == SPOTIFY);
        if songs.is_empty() {
            return Added::No;
        }
        // (the Siren that plays puts them into its own queue, and the link says what came of it)
        if self.book.host.remote() {
            self.book.host.far(Far::Add { songs, next });
            return Added::There;
        }
        if !on_spotify && self.book.elsewhere() {
            return Added::No;
        }
        if songs.len() > 1 && self.book.elsewhere() {
            return Added::BySpotify;
        }
        if !self.mixed.is_active() {
            let phone = self.phone_owns();
            let stand_in = self.stand_in_now().is_some();
            if phone && !stand_in && !of_spotify {
                // (a file that is gone is left out)
                let files: Vec<_> = songs.iter().filter_map(|e| self.file(e)).map(Arc::new).collect();
                if files.is_empty() {
                    return Added::No;
                }
                self.phone_insert(files, next);
                return Added::Yes;
            }
            if on_spotify && !phone {
                return Added::BySpotify;
            }
            let taken = if stand_in || !phone {
                self.take_spotify_list()
            } else {
                self.take_phone_list()
            };
            if !taken {
                return Added::No;
            }
        }
        let songs = songs.into_iter().map(Arc::new).collect();
        let d = self.mixed.insert(songs, next, &self.book);
        self.perform(d);
        // (the device that plays it is asked to take the song in)
        if self.book.elsewhere() {
            Added::BySpotify
        } else {
            Added::Yes
        }
    }

    /// `song` plays now, from its start, and what was to come stays after it. False: nothing plays here that it could be
    /// put into; it is to be played by itself.
    pub fn play_now(&mut self, song: Entry) -> bool {
        if self.book.host.remote() || self.book.elsewhere() {
            return false;
        }
        if !self.mixed.is_active() {
            let phone = self.phone_owns();
            let stand_in = self.stand_in_now().is_some();
            if phone && !stand_in && song.source != SPOTIFY {
                let Some(file) = self.file(&song) else { return false };
                self.starts();
                self.phone_insert(vec![Arc::new(file)], true);
                self.phone_next();
                return true;
            }
            let taken = if stand_in || !phone {
                self.take_spotify_list()
            } else {
                self.take_phone_list()
            };
            if !taken {
                return false;
            }
        }
        self.starts();
        let d = self.mixed.insert(vec![Arc::new(song)], true, &self.book);
        self.perform(d);
        self.shared_next();
        true
    }

    /// This device's list becomes the app's queue.
    fn take_phone_list(&mut self) -> bool {
        let Some((at, _)) = self.phone_place() else {
            return false;
        };
        let (queue, picked) = (self.phone.queue.clone(), self.phone.original.to_vec());
        let shuffled = self.store.with(|s| s.shuffle) && picked.len() == queue.len();
        let slots = if shuffled { places_in(&queue, &picked) } else { None };
        let (songs, slots, shuffled) = match slots {
            Some(slots) => (picked, slots, true),
            None => (queue.to_vec(), (0..queue.len()).collect(), false),
        };
        let songs = songs.iter().map(|s| Arc::new(entry_of(s))).collect();
        let from = from(self.phone.place().clone());
        let playing = self.store.with(|s| s.playback.playing);
        self.mixed
            .adopt(from, songs, slots, at, shuffled, None, Some(at), playing, &self.book);
        self.phone_list_is_queues();
        true
    }

    /// What Spotify plays, or the list a stand-in plays for, becomes the app's queue: the list's songs as they are known,
    /// in the order Spotify has them.
    fn take_spotify_list(&mut self) -> bool {
        let s = self.store.get();
        let Some(track) = s.track else { return false };
        let stand_in = self.stand_in_now();
        let at = stand_in.unwrap_or_else(|| self.list.spotify_at());
        let list: Vec<Option<Entry>> = self
            .list
            .uris()
            .iter()
            .map(|u| self.book.known.wanted(u).map(|w| list_entry(&w)))
            .collect();
        let now = match stand_in {
            Some(i) => list.get(i as usize).cloned().flatten(),
            None => of_track(&track),
        };
        let Some(now) = now else { return false };
        let next: Vec<Entry> = s.up_next.iter().filter_map(of_track).collect();
        let at = usize::try_from(at).ok().filter(|at| *at < list.len());
        let (songs, slots, index) = queue_of(now, &next, &list, at, s.shuffle, |n| self.shell.draws(n));
        let songs = songs.into_iter().map(Arc::new).collect();
        let place = self.stand_in_place().unwrap_or(s.context);
        let (played, phone) = match stand_in {
            Some(_) => (
                self.phone_song().map(|p| Arc::new(entry_of(&p))),
                self.phone_place().map(|p| p.0),
            ),
            None => (None, None),
        };
        self.clear_stand_in();
        let shuffled = s.shuffle;
        self.mixed.adopt(
            from(place),
            songs,
            slots,
            index,
            shuffled,
            played,
            phone,
            s.playback.playing,
            &self.book,
        );
        if let Some(spotify) = &self.book.spotify {
            spotify.of_queue(true);
        }
        true
    }

    /// The `row`-th of the songs after the one playing goes out, when it is still `id`.
    pub fn queue_remove(&mut self, row: usize, id: &str) {
        let Some(i) = self.queue_row(row, id) else { return };
        let d = self.mixed.remove(i, &self.book);
        self.perform(d);
    }

    /// To the place `to` of them.
    pub fn queue_move(&mut self, row: usize, id: &str, to: usize) {
        let Some(i) = self.queue_row(row, id) else { return };
        let d = self.mixed.move_to(i, i - row + to, &self.book);
        self.perform(d);
    }

    /// Songs of what plays here that can't be had now, by their ids, and what plays in their places.
    pub fn queue_replace(&mut self, songs: &[(String, PhoneSong)]) {
        if let Some(c) = &mut self.came {
            for (id, s) in songs {
                c.replaced(id, &s.track_id());
            }
        }
        if !self.mixed.is_active() {
            return self.phone_replace(songs);
        }
        let songs: Vec<_> = songs
            .iter()
            .map(|(id, s)| (id.clone(), Arc::new(entry_of(s))))
            .collect();
        let d = self.mixed.replace(&songs, &self.book);
        self.perform(d);
    }

    fn queue_row(&self, row: usize, id: &str) -> Option<usize> {
        let i = self.mixed.index() + 1 + row;
        let song = self.mixed.queue().nth(i)?;
        (self.mixed.is_active() && song.track_id().as_deref() == Some(id)).then_some(i)
    }

    /// ▶ after a restart; false when there is nothing to resume.
    pub(crate) fn shared_resume(&mut self) -> bool {
        let d = self.mixed.resume(&self.book);
        let resumes = d.is_some();
        self.perform(d.unwrap_or_default());
        resumes
    }

    pub(crate) fn shared_jump(&mut self, i: i32) {
        let d = self.mixed.jump_to(i, &self.book);
        self.perform(d);
    }

    pub(crate) fn shared_next(&mut self) {
        let d = self.mixed.next(&self.book);
        self.perform(d);
    }

    pub(crate) fn shared_previous(&mut self, always: bool) {
        let d = if always {
            self.mixed.prev_track(&self.book)
        } else {
            self.mixed.prev(&self.book)
        };
        self.perform(d);
    }

    pub(crate) fn shared_sought(&mut self, ms: i64) {
        let d = self.mixed.sought(ms, &self.book);
        self.perform(d);
    }

    pub(crate) fn shared_toggle_shuffle(&mut self) {
        let d = self.mixed.toggle_shuffle(&self.book);
        if let Some(c) = self.came.as_mut().filter(|_| self.mixed.shuffled()) {
            c.drawn = true;
        }
        self.perform(d);
    }

    /// Its song ended by itself; false when the queue is off.
    pub(crate) fn shared_ended(&mut self) -> bool {
        let d = self.mixed.ended(&self.book);
        let takes = d.is_some();
        self.perform(d.unwrap_or_default());
        takes
    }

    /// A state of the in-app Spotify player.
    pub fn shared_spotify_state(&mut self, id: &str, paused: bool, pos_ms: i64, dur_ms: i64) {
        let d = self.mixed.spotify_state(id, paused, pos_ms, dur_ms, &self.book);
        self.perform(d);
    }

    pub(crate) fn found_on_spotify(&mut self, ticket: u64, same: Option<Entry>) {
        if let Some(Question::OnSpotify { entry, generation }) = self.questions.remove(&ticket) {
            let d = self.mixed.found(entry, generation, same, &self.book);
            self.perform(d);
        }
    }

    /// The answer to a lookup on YouTube Music, when it was this queue's; else given back.
    pub(crate) fn shared_looked_up(&mut self, ticket: u64, found: Found) -> Option<Found> {
        let Some(Question::OnYtm { entry, generation }) = self.questions.remove(&ticket) else {
            return Some(found);
        };
        let same = match found {
            Found::Song(y) => Some(on_ytm(*y, &entry)),
            _ => None,
        };
        let d = self.mixed.found_on_ytm(entry, generation, same, &self.book);
        self.perform(d);
        None
    }

    /// Its song `id` has no stream to play; false: nothing is looked for in its place.
    pub(crate) fn shared_failed(&mut self, id: &str) -> bool {
        let Some(d) = self.mixed.failed(id, &self.book) else {
            return false;
        };
        self.let_go();
        self.stop_here();
        self.perform(d);
        true
    }

    /// "이 곡이 아니에요": the song playing in another's place is not it. Another is looked for; false: none plays in
    /// another's place.
    pub fn not_this(&mut self) -> bool {
        if self.not_this_stand_in() {
            return true;
        }
        let ids = self
            .mixed
            .standing_in()
            .map(|(e, same)| (wanted(e).uri, same.track_id()));
        let Some((a, Some(b))) = ids.filter(|_| self.mixed.is_active()) else {
            return false;
        };
        self.book.known.reject(&a, &b);
        let d = self.mixed.again(&self.book);
        self.perform(d);
        true
    }

    pub(crate) fn answered(&mut self, ticket: u64, yes: bool) {
        if let Some(Question::MayPlay {
            same,
            generation,
            on_spotify,
        }) = self.questions.remove(&ticket)
        {
            let d = self.mixed.answered(same, generation, on_spotify, yes, &self.book);
            self.perform(d);
        }
    }

    /// On every state: a queue that is not the one going on is put away, and one that is lays its place and its next songs
    /// over what its source says of the one song it was given.
    pub fn follow(&mut self) {
        let (id, playing) = self
            .store
            .with(|s| (s.track.as_ref().map(|t| t.id.clone()), s.playback.playing));
        let d = self.mixed.follow(id.as_deref(), playing);
        self.perform(d);
        self.lay_stand_in_over();
        if self.mixed.is_active() && self.book.elsewhere() {
            let d = self
                .mixed
                .follow_there(id.as_deref().unwrap_or_default(), playing, &self.book);
            self.perform(d);
        }
        if self.mixed.is_active() {
            self.lay_shared_over();
        }
    }
}

/// Songs of a list that came from another device, as that is played here.
#[derive(Debug, Clone, PartialEq)]
pub enum More {
    /// This device's own player's.
    Songs(Vec<PhoneSong>),
    /// Of any source.
    Entries(Vec<Entry>),
}

/// What came of putting a song into what plays.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Added {
    Yes,
    /// Nothing plays here that it could go into.
    No,
    /// Spotify plays its own list, and takes the song into that itself.
    BySpotify,
    /// Another Siren plays: it was asked to take them, and its answer is said when it comes.
    There,
}

fn from(p: Place) -> From {
    From {
        kind: if p.kind == PlaceKind::None {
            PlaceKind::Queue
        } else {
            p.kind
        },
        playlist: String::new(),
        name: p.name,
        art: p.art,
        key: p.uri,
    }
}

/// A song of this device's player as a queue keeps it.
pub fn entry_of(s: &PhoneSong) -> Entry {
    let id = s.track_id();
    let (source, id) = id.split_once(':').unwrap_or((LOCAL, ""));
    Entry {
        source: source.to_owned(),
        id: id.to_owned(),
        uri: s.uri.clone(),
        title: s.title.clone(),
        artist: s.artist.clone(),
        album: s.album.clone(),
        art: s.art.clone(),
        artist_uri: s.ytm_artist.clone(),
        album_uri: s.ytm_album.clone(),
        duration_ms: s.duration_ms,
        ..Entry::default()
    }
}

/// Spotify's song as the player shows it.
fn of_track(t: &Track) -> Option<Entry> {
    let id = t.id.strip_prefix("spotify:")?;
    let page = |kind: &str, id: &str| {
        if id.is_empty() {
            String::new()
        } else {
            format!("spotify:{kind}:{id}")
        }
    };
    Some(Entry {
        source: SPOTIFY.into(),
        id: id.to_owned(),
        uri: format!("spotify:track:{id}"),
        title: t.title.clone(),
        artist: t.artist.clone(),
        album: t.album.clone(),
        art: t.art.clone().unwrap_or_default(),
        artist_uri: page("artist", &t.artist_id),
        album_uri: page("album", &t.album_id),
        duration_ms: t.duration_ms,
        ..Entry::default()
    })
}

/// Where each song of `queue` is in `list`, each place once; None: they are not the same songs.
pub fn places_in(queue: &[Arc<PhoneSong>], list: &[Arc<PhoneSong>]) -> Option<Vec<usize>> {
    let mut left: HashMap<String, VecDeque<usize>> = HashMap::new();
    for (i, s) in list.iter().enumerate() {
        left.entry(s.track_id()).or_default().push_back(i);
    }
    queue.iter().map(|s| left.get_mut(&s.track_id())?.pop_front()).collect()
}

/// The songs of a Spotify list playing as a queue: the songs in the list's own order, the queue as places among them, and
/// where it is. `list`: the list's songs as far as they are known by name, `at`: its place there, None when the list is not
/// known; `next`: the songs Spotify says come next, among them those put there by hand.
fn queue_of(
    now: Entry,
    next: &[Entry],
    list: &[Option<Entry>],
    at: Option<usize>,
    shuffled: bool,
    draws: impl Fn(usize) -> Vec<usize>,
) -> (Vec<Entry>, Vec<usize>, usize) {
    let Some(at) = at else {
        let songs: Vec<Entry> = std::iter::once(now).chain(next.iter().cloned()).collect();
        let slots = (0..songs.len()).collect();
        return (songs, slots, 0);
    };
    let mut songs: Vec<Entry> = Vec::with_capacity(list.len());
    let mut index = 0;
    for (i, e) in list.iter().enumerate() {
        if i == at {
            index = songs.len();
            songs.push(now.clone());
        } else {
            songs.extend(e.clone());
        }
    }
    if !shuffled {
        // (the songs before the list's own next one were put there by hand)
        let own = |e: &Entry| songs[index + 1..].iter().any(|s| s.id == e.id);
        let by_hand: Vec<Entry> = next.iter().take_while(|e| !own(e)).cloned().collect();
        if by_hand.len() < next.len() || index + 1 == songs.len() {
            songs.splice(index + 1..index + 1, by_hand);
        }
        let slots = (0..songs.len()).collect();
        return (songs, slots, index);
    }
    let mut left: Vec<usize> = (0..songs.len()).filter(|i| *i != index).collect();
    let mut slots = vec![index];
    for e in next {
        match left.iter().position(|i| songs[*i].id == e.id) {
            Some(i) => slots.push(left.remove(i)),
            None => {
                slots.push(songs.len());
                songs.push(e.clone());
            }
        }
    }
    let n = left.len();
    shuffle(&mut left, &draws(n));
    slots.extend(left);
    (songs, slots, 0)
}
