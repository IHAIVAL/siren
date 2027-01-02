//! Another of the user's Sirens began to play and this one follows it (docs/SIREN_LINK_PLAN.md §4, `began`): what played here
//! is put by, silent, with its queue and its place, and comes back when this device follows nobody any more.

use crate::Brain;
use crate::came::Came;
use crate::list::ListFallback;
use crate::mixed::{Do, Mixed};
use crate::stand_in::StandIn;
use crate::state::{State, on_phone_player};

/// This device's own player keeps its queue where it is; the others are here.
pub(crate) struct PutBy {
    shown: State,
    mixed: Option<(Mixed, Option<Came>)>,
    list: Option<(ListFallback, StandIn)>,
}

impl Brain {
    /// Keeps what plays or waits here, in place of what was put by before. What sounds goes on: who calls stops it, and lets
    /// its queues go, next.
    pub fn put_by(&mut self) {
        let mut shown = self.store.get();
        if shown.track.is_none() || shown.output.remote() {
            return;
        }
        // (where it is, for the app may be closed before it is back)
        self.save(false);
        let now = self.shell.clock();
        shown.playback.position_ms = shown.playback.position_at(now);
        shown.playback.reported_at_ms = now;
        shown.playback.playing = false;
        let list = self
            .stand_in_now()
            .is_some()
            .then(|| (self.list.clone(), self.stand_in.clone()));
        let mixed = self.mixed.is_active().then(|| {
            // (it stays written down: the app may be closed before it is back)
            let mixed = self.mixed.taken();
            if let Some(s) = &self.book.spotify {
                s.of_queue(false);
            }
            (mixed, self.came.take())
        });
        self.put_by = Some(PutBy { shown, mixed, list });
        self.publish();
    }

    /// What was put by stands here again, paused. False: nothing was.
    pub fn bring_back(&mut self) -> bool {
        let Some(p) = self.put_by.take() else { return false };
        let on = p.shown.track.as_ref().map(|t| t.id.clone()).unwrap_or_default();
        let at = p.shown.playback.position_ms;
        self.store.update(|s| {
            let (sing_for, bpm) = (s.sing_for.take(), None);
            *s = State {
                sing_for,
                bpm,
                ..p.shown
            };
        });
        if let Some((list, stand_in)) = p.list {
            self.list = list;
            self.stand_in = stand_in.at_rest();
        }
        if let Some((mixed, came)) = p.mixed {
            // (Spotify's player may have had another song since: there its song is asked for again, from its place)
            let d = self.mixed.put_back(mixed, on_phone_player(&on).then_some(&*on), at);
            self.came = came;
            self.perform(d);
        }
        self.publish();
        true
    }

    /// Something else is to play here: what was put by is of no use any more.
    pub fn forget_put_by(&mut self) {
        if self.put_by.take().is_some_and(|p| p.mixed.is_some()) && !self.mixed.is_active() {
            self.perform(vec![Do::Keep(None)]);
        }
    }
}
