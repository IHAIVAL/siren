//! The one place the player's state lives.

use crate::state::{Change, State};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};

/// Told of every change, right when it is made and on the thread that made it.
pub trait Watcher: Send + Sync {
    fn changed(&self, c: Change);
}

pub struct Store {
    held: Mutex<Held>,
    watcher: Arc<dyn Watcher>,
}

struct Held {
    state: State,
    /// Another Siren plays and this device is its remote: what it plays lies over every write, so that this device's own
    /// players, still reporting, never show through.
    over: Option<State>,
}

impl Held {
    fn lay(&mut self) {
        let Some(v) = self.over.clone() else { return };
        let s = &mut self.state;
        // (the same song keeps what is this device's own of it, its ♡)
        if s.track.as_ref().map(|t| &t.id) != v.track.as_ref().map(|t| &t.id) {
            s.track = v.track;
        }
        s.up_next = v.up_next;
        s.context = v.context;
        s.playback = v.playback;
        s.shuffle = v.shuffle;
        s.repeat = v.repeat;
        s.output = v.output;
        s.quality = v.quality;
    }
}

impl Store {
    pub fn new(state: State, watcher: Arc<dyn Watcher>) -> Self {
        Self {
            held: Mutex::new(Held { state, over: None }),
            watcher,
        }
    }

    fn held(&self) -> MutexGuard<'_, Held> {
        self.held.lock().unwrap_or_else(PoisonError::into_inner)
    }

    pub fn get(&self) -> State {
        self.held().state.clone()
    }

    /// Looks at the state without a copy of it. Nothing else of the store may be called in `f`.
    pub fn with<T>(&self, f: impl FnOnce(&State) -> T) -> T {
        f(&self.held().state)
    }

    pub fn update(&self, f: impl FnOnce(&mut State)) {
        self.change(|h| {
            f(&mut h.state);
            h.lay();
        });
    }

    /// From now on what `f` makes of the state is what is shown, whatever is written; the answer is that.
    pub fn show(&self, f: impl FnOnce(&State) -> State) -> State {
        let mut shown = None;
        self.change(|h| {
            h.state = f(&h.state);
            h.over = Some(h.state.clone());
            shown.clone_from(&h.over);
        });
        shown.unwrap_or_default()
    }

    /// Nothing is laid over any more, and the state goes on as `f` leaves it.
    pub fn unshow(&self, f: impl FnOnce(&mut State)) {
        self.change(|h| {
            h.over = None;
            f(&mut h.state);
        });
    }

    /// The state never stays locked while the watcher is told: it may ask for it.
    fn change(&self, f: impl FnOnce(&mut Held)) {
        let c = {
            let mut h = self.held();
            let was = h.state.clone();
            f(&mut h);
            Change::between(&was, &h.state)
        };
        if !c.is_none() {
            self.watcher.changed(c);
        }
    }

    /// A change the watcher itself made: it is not told. The answer is what lies over it here, for the watcher's own copy.
    pub fn put(&self, c: Change) -> Option<Change> {
        let mut h = self.held();
        c.put_in(&mut h.state);
        let put = h.state.clone();
        h.lay();
        Some(Change::between(&put, &h.state)).filter(|c| !c.is_none())
    }
}
