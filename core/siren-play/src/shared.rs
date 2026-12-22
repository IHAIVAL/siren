//! A shared playlist playing: what its queue ([`crate::mixed::Mixed`]) says, done.

use crate::Brain;
use crate::mixed::{Do, Mixed, Saved, track};
use crate::shell::Setting;
use crate::song::PhoneSong;
use crate::state::Playback;
use siren_sync::entry::YTM;
use siren_sync::{Entry, Playlist};
use std::sync::Arc;

/// The setting the queue is kept under across a restart.
const KEPT: &str = "mixed_queue";

/// What waits for an answer from the app.
pub(crate) enum Question {
    OnSpotify {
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
    }

    /// Its songs in the order they play.
    pub fn queue(&self) -> Vec<Entry> {
        self.slots.iter().map(|i| (*self.songs[*i]).clone()).collect()
    }
}

impl Brain {
    fn perform(&mut self, what: Vec<Do>) {
        for d in what {
            match d {
                Do::PlayPhone(e) => self.dispatch(|b| b.play_entry(&e)),
                Do::PlaySpotify { uri, from_ms } => self.dispatch(|b| b.play_uris(vec![uri], 0, from_ms, false)),
                Do::FindOnSpotify { entry, generation } => {
                    let ticket = self.ask(Question::OnSpotify {
                        entry: entry.clone(),
                        generation,
                    });
                    self.book.host.find_on_spotify(&entry, ticket);
                }
                Do::Confirm {
                    entry,
                    same,
                    generation,
                    on_spotify,
                } => {
                    let ticket = self.ask(Question::MayPlay {
                        same: same.clone(),
                        generation,
                        on_spotify,
                    });
                    self.book.host.confirm(&entry, &same, ticket);
                }
                Do::Keep(saved) => self
                    .shell
                    .keep(vec![Setting::Text(KEPT, saved.as_ref().map(Saved::encode))]),
                Do::ShowPaused(e) => self.show_paused(&e),
                Do::Say(n) => self.book.host.note(n),
                Do::Seek(ms) => self.seek(ms),
                Do::Stopped => {
                    let now = self.shell.clock();
                    self.store.update(|s| {
                        s.playback.playing = false;
                        s.playback.position_ms = 0;
                        s.playback.reported_at_ms = now;
                    });
                }
                Do::Changed => self.lay_shared_over(),
                Do::Later(generation) => {
                    let next = self.mixed.song_over(generation, &self.book);
                    self.perform(next);
                }
            }
        }
    }

    /// Hands a song to its source: that play does not turn the queue off.
    fn dispatch(&mut self, play: impl FnOnce(&mut Self)) {
        self.mixed.dispatching = true;
        play(self);
        self.mixed.dispatching = false;
    }

    fn play_entry(&mut self, e: &Entry) {
        let song = if e.source == YTM {
            let e = e.clone();
            Some(PhoneSong::of_ytm(
                &e.id,
                e.title,
                e.artist,
                e.album,
                e.duration_ms,
                e.art,
            ))
        } else {
            self.book.host.file(e)
        };
        let Some(song) = song else { return };
        let (key, name) = (self.mixed.source(), self.mixed.name().to_owned());
        self.play_phone(vec![song], 0, Some(key), Some(name), false);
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
        self.store.update(|s| self.mixed.overlay(s));
    }

    // ---- what comes in

    /// Plays `pl` from its `start`-th song, that one from `start_ms`; `shuffled`: the rest in a random order.
    pub fn shared_play(&mut self, pl: &Playlist, start: i32, shuffled: bool, start_ms: i64) {
        let d = self.mixed.play(pl, start, shuffled, start_ms, &self.book);
        self.perform(d);
    }

    pub fn shared_clear(&mut self) {
        let d = self.mixed.clear();
        self.perform(d);
    }

    /// The queue kept in `saved` is back on `pl`, nothing played; false: it can't be.
    pub fn shared_restore(&mut self, saved: &str, pl: &Playlist) -> bool {
        let on = self.store.with(|s| s.track.as_ref().map(|t| t.id.clone()));
        let back = Saved::decode(saved).and_then(|s| self.mixed.restore(&s, pl, on.as_deref(), &self.book));
        let is_back = back.is_some();
        self.perform(back.unwrap_or_default());
        is_back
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

    pub(crate) fn shared_previous(&mut self) {
        let d = self.mixed.prev(&self.book);
        self.perform(d);
    }

    pub(crate) fn shared_toggle_shuffle(&mut self) {
        let d = self.mixed.toggle_shuffle(&self.book);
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
        if self.mixed.is_active() {
            self.lay_shared_over();
        }
    }
}
