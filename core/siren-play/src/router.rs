//! The one way to the players' commands, whichever source has the song. Starting one source lets the other go, so two never
//! sound together. While this device is another Siren's remote, the buttons and the new plays go to that device.

use crate::came::Order;
use crate::host::Far;
use crate::song::PhoneSong;
use crate::stand_in::BACK_TO_START_MS;
use crate::{Brain, hold};
use std::sync::Arc;
use std::sync::atomic::Ordering::AcqRel;

/// Headphones pulled out pause Spotify too when it plays in this device's own player; elsewhere it is that app's to handle.
pub fn unplug_pauses_spotify(on: bool, phone_owns: bool, in_app: bool, playing: bool) -> bool {
    on && !phone_owns && in_app && playing
}

impl Brain {
    /// Something is started here, not by the app's queue handing its song over.
    pub(crate) fn starts(&self) {
        if !self.mixed.dispatching && !self.from_afar {
            self.seen.starts.fetch_add(1, AcqRel);
        }
    }

    /// And it is another list than the one that played.
    pub(crate) fn begins(&self) {
        if !self.mixed.dispatching && !self.from_afar {
            self.seen.lists.fetch_add(1, AcqRel);
        }
        self.starts();
    }

    /// What plays here is paused because someone wants it so.
    pub(crate) fn pauses(&self) {
        self.seen.pauses.fetch_add(1, AcqRel);
    }

    /// Starts what another device handed over: [`crate::Player::starts`] stays as it is.
    pub fn from_afar(&mut self, start: impl FnOnce(&mut Self)) {
        self.from_afar = true;
        start(self);
        self.from_afar = false;
    }

    /// Sends `what` to the device this one is the remote of; false: it is none.
    fn far(&self, what: impl FnOnce() -> Far) -> bool {
        let on = self.book.host.remote();
        if on {
            self.book.host.far(what());
        }
        on
    }

    pub fn toggle(&mut self) {
        if self.far(|| Far::Toggle) {
            return;
        }
        if self.store.with(|s| s.playback.playing) {
            self.pauses();
        } else {
            self.starts();
        }
        // (after a restart the shared playlist's queue is back, its song not loaded yet: ▶ plays it)
        if self.shared_resume() {
            return;
        }
        if self.phone_owns() {
            self.phone_toggle();
        } else if let Some(s) = &self.book.spotify {
            s.toggle();
        }
    }

    pub fn next(&mut self) {
        if self.far(|| Far::Next) {
            return;
        }
        if self.mixed.is_active() && !self.past_queue(0) {
            self.shared_next();
        } else if self.stand_in_next() {
            // (a song standing in for a Spotify list's song: the list's next song, not the stand-in's own list)
        } else if self.phone_owns() {
            self.phone_next();
        } else if !self.stands_in_before_move(1, false) {
            self.moved_spotify(1, false);
            if let Some(s) = &self.book.spotify {
                s.next();
            }
        }
    }

    /// ⏮: past three seconds back to the start, else the song before.
    pub fn previous(&mut self) {
        self.back(false);
    }

    /// The song before, wherever this one is (a swipe on the cover, which pulls that song's own in).
    pub fn previous_song(&mut self) {
        self.back(true);
    }

    fn back(&mut self, always: bool) {
        if self.book.host.remote() {
            // (the other device goes by the three seconds: from the start it is the song before)
            if always && self.book.place_in_song() > BACK_TO_START_MS {
                self.book.host.far(Far::Seek(0));
            }
            self.book.host.far(Far::Previous);
            return;
        }
        if self.mixed.is_active() {
            self.shared_previous(always);
        } else if self.stand_in_previous(always) {
            // (the list's song before)
        } else if self.phone_owns() {
            if always {
                self.phone_previous_track();
            } else {
                self.phone_previous();
            }
        } else if !self.stands_in_before_move(-1, always) {
            self.moved_spotify(-1, always);
            if let Some(s) = &self.book.spotify {
                if always {
                    s.previous_song();
                } else {
                    s.previous();
                }
            }
        }
    }

    pub fn seek(&mut self, ms: i64) {
        if self.far(|| Far::Seek(ms)) {
            return;
        }
        if self.phone_owns() {
            self.phone_seek(ms);
        } else if let Some(s) = self.book.spotify.clone() {
            self.shared_sought(ms);
            s.seek(ms);
        }
    }

    pub fn toggle_shuffle(&mut self) {
        if self.far(|| Far::Shuffle) {
            return;
        }
        if self.mixed.is_active() {
            self.shared_toggle_shuffle();
        } else if self.phone_owns() {
            self.phone_toggle_shuffle();
        } else if let Some(s) = &self.book.spotify {
            s.toggle_shuffle();
        }
    }

    /// Off → all → one.
    pub fn cycle_repeat(&mut self) {
        if self.far(|| Far::Repeat) {
            return;
        }
        if self.phone_owns() {
            self.phone_cycle_repeat();
        } else if let Some(s) = &self.book.spotify {
            s.cycle_repeat();
        }
    }

    /// The sleep timer's fade: the level of this device's own sound.
    pub(crate) fn level(&mut self, k: f32) {
        if self.book.host.remote() {
            return;
        }
        if self.phone_owns() {
            self.phone_level(k);
        } else {
            self.book.host.page_level(k);
        }
    }

    /// A Spotify playlist or album from its song `offset` (None: no song was tapped); refused, `uris` from `index`. `ms`,
    /// `here`: a song handed over from another Siren.
    pub fn play_context(
        &mut self,
        context: &str,
        offset: Option<String>,
        uris: Vec<String>,
        index: i32,
        ms: i64,
        here: bool,
    ) {
        let at = offset
            .as_ref()
            .and_then(|o| uris.iter().position(|u| u == o))
            .map_or(index, |i| i as i32);
        let far = || Far::Spotify {
            context: Some(context.to_owned()),
            index: if uris.is_empty() { 0 } else { at },
            uris: if uris.is_empty() {
                offset.iter().cloned().collect()
            } else {
                uris.clone()
            },
        };
        if self.far(far) {
            return;
        }
        self.begins();
        if self.list_asked(Some(context), &uris, at, offset.is_some()) {
            return;
        }
        self.shared_clear();
        self.phone_stop_for_other();
        if let Some(s) = &self.book.spotify {
            s.of_queue(self.mixed.dispatching);
            s.play_context(context, offset, uris, index, ms, here);
        }
    }

    pub fn play_uris(&mut self, uris: Vec<String>, index: i32, ms: i64, here: bool) {
        let far = || Far::Spotify {
            context: None,
            uris: uris.clone(),
            index,
        };
        if self.far(far) {
            return;
        }
        self.begins();
        if self.list_asked(None, &uris, index, true) {
            return;
        }
        self.shared_clear();
        self.phone_stop_for_other();
        if let Some(s) = &self.book.spotify {
            s.of_queue(self.mixed.dispatching);
            s.play_uris(uris, index, ms, here);
        }
    }

    /// Spotify was started on this device from another one while this device's own player had the song: its song stops as it
    /// does for a play asked here, and Spotify, which plays already, takes the player.
    pub fn spotify_came(&mut self) {
        let Some(s) = self.book.spotify.clone() else { return };
        if self.book.host.remote() {
            let told = hold(&self.seen.came_to_remote).clone();
            if let Some(f) = told {
                f();
            }
            return;
        }
        if !s.yielded() {
            s.show_player();
            return;
        }
        self.shared_clear();
        self.clear_stand_in();
        self.phone_stop_for_other();
        s.of_queue(false);
        s.take_player();
    }

    /// Songs of this device's own player from the `index`-th; `key`, `title`: the album or artist they are played from.
    pub fn play_phone(
        &mut self,
        list: Vec<PhoneSong>,
        index: i32,
        key: Option<String>,
        title: Option<String>,
        shuffled: bool,
    ) {
        if self.book.host.remote() {
            self.book.host.far(Far::Phone {
                list,
                index,
                key,
                title,
                shuffled,
            });
            return;
        }
        // (a dimmed song: what plays now plays on)
        if self.phone_refuses(&list, index, shuffled) {
            return;
        }
        self.begins();
        let list = list.into_iter().map(Arc::new).collect();
        self.play_phone_songs(list, index, key, title, shuffled);
    }

    pub(crate) fn play_phone_songs(
        &mut self,
        list: Vec<Arc<PhoneSong>>,
        index: i32,
        key: Option<String>,
        title: Option<String>,
        shuffled: bool,
    ) {
        self.shared_clear();
        self.clear_stand_in();
        self.phone_play(
            list,
            index,
            key.as_deref(),
            title.as_deref().unwrap_or_default(),
            shuffled,
        );
    }

    /// The same for a list that came from another device, in this order.
    pub fn phone_came(
        &mut self,
        list: Vec<PhoneSong>,
        index: i32,
        key: Option<String>,
        title: Option<String>,
        order: &Order,
    ) {
        if self.phone_refuses(&list, index, false) {
            return;
        }
        self.begins();
        self.shared_clear();
        self.clear_stand_in();
        let list = list.into_iter().map(Arc::new).collect();
        let title = title.unwrap_or_default();
        self.phone_play_as(list, index, key.as_deref(), &title, false, Some(order));
    }

    /// The queue is on its last song and the `row`-th after it is one that came by itself: this device's player has it.
    fn past_queue(&self, row: i32) -> bool {
        self.mixed.goes_on(&self.book) && self.phone_owns() && self.phone_has_after(row)
    }

    /// A YouTube Music song's radio: `seed` plays, its radio follows, named `name`.
    pub fn play_radio(&mut self, seed: PhoneSong, name: String) {
        if self.book.host.remote() {
            self.book.host.far(Far::Radio {
                seed: Box::new(seed),
                name,
            });
            return;
        }
        self.begins();
        self.shared_clear();
        self.clear_stand_in();
        self.phone_play_radio(Arc::new(seed), &name);
    }

    /// The `row`-th song of 이어서 재생 plays, with the list after it, from the playlist or album it plays from when there is
    /// one.
    pub fn jump(&mut self, row: i32) {
        self.starts();
        if self.mixed.is_active() && !self.past_queue(row) {
            self.shared_jump(self.mixed.index() as i32 + 1 + row);
            return;
        }
        let Ok(at) = usize::try_from(row) else { return };
        if self.stand_in_jump(at) {
            return;
        }
        if self.phone_owns() {
            self.phone_jump(row);
            return;
        }
        let (up, place) = self.store.with(|s| (s.up_next.clone(), s.context.uri.clone()));
        let uri = |id: &str| id.strip_prefix("spotify:").map(|id| format!("spotify:track:{id}"));
        let Some(tapped) = up.get(at).and_then(|t| uri(&t.id)) else {
            return;
        };
        let uris: Vec<String> = up.iter().filter_map(|t| uri(&t.id)).collect();
        let index = uris.iter().position(|u| *u == tapped).map_or(0, |i| i as i32);
        self.book.host.played_from(row);
        match place.filter(|p| p.contains(":playlist:") || p.contains(":album:")) {
            Some(p) => self.play_context(&p, Some(tapped), uris, index, 0, false),
            None => self.play_uris(uris, index, 0, false),
        }
    }

    /// Headphones pulled out (or a Bluetooth headset gone) while Spotify plays in this device's own player; `on`: the
    /// setting. This device's own songs are paused by [`Brain::phone_unplugged`].
    pub fn unplugged(&mut self, on: bool) {
        let playing = self.store.with(|s| s.playback.playing);
        if !self.book.host.remote()
            && unplug_pauses_spotify(on, self.phone_owns(), self.book.in_app(), playing)
            && let Some(s) = &self.book.spotify
        {
            self.pauses();
            s.pause_here();
        }
    }

    // ---- what this device's own player asks

    /// Another queue plays its songs through this device's player one by one (a stand-in is its Spotify list's).
    pub(crate) fn foreign(&self) -> bool {
        (self.mixed.is_active() && !self.mixed.goes_on(&self.book)) || self.list.stand_in() >= 0 || self.shell.foreign()
    }

    /// The end of the song that queue gave: true when it goes on by itself.
    pub(crate) fn takes_end(&mut self) -> bool {
        let shared = self
            .store
            .with(|s| s.track.as_ref().is_some_and(|t| self.mixed.playing(&t.id)));
        // (the queue has gone on already and its next song is being looked for: the end of the one before is seen again)
        let looking = !shared && self.mixed.is_active() && !self.mixed.waiting() && !self.mixed.goes_on(&self.book);
        ((shared || self.mixed.is_passing()) && self.shared_ended()) || self.stand_in_ended() || looking
    }
}
