//! The one place the player's state lives.

use crate::state::{Change, State, Track, TrackId};
use std::collections::HashMap;
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};

/// Told of every change, right when it is made and on the thread that made it.
pub trait Watcher: Send + Sync {
    fn changed(&self, c: Change);
}

pub struct Store {
    held: Mutex<Held>,
    watcher: Arc<dyn Watcher>,
}

/// What a song is called in the app's language.
#[derive(Debug, Clone, PartialEq)]
pub struct Names {
    pub title: String,
    pub artist: String,
    pub album: String,
}

/// As many songs' names as are remembered ([`Store::call`]).
const NAMES: usize = 5_000;

struct Held {
    state: State,
    /// Another Siren plays and this device is its remote: what it plays lies over every write, so that this device's own
    /// players, still reporting, never show through.
    over: Option<State>,
    /// A song is told of in several languages (Spotify's Web API and its players, another Siren set to another language):
    /// one named here is called this, whoever tells of it.
    names: HashMap<TrackId, Names>,
}

impl Held {
    fn name(&mut self) {
        if self.names.is_empty() {
            return;
        }
        let other = |t: &Track| {
            let n = self.names.get(&t.id)?;
            ((&t.title, &t.artist, &t.album) != (&n.title, &n.artist, &n.album)).then_some(n)
        };
        let name = |t: &mut Track| {
            let Some(n) = other(t) else { return };
            t.title.clone_from(&n.title);
            t.artist.clone_from(&n.artist);
            t.album.clone_from(&n.album);
        };
        self.state.track.iter_mut().for_each(name);
        // (a list that is left as it is stays the same one: it need not be compared)
        if self.state.up_next.iter().any(|t| other(t).is_some()) {
            Arc::make_mut(&mut self.state.up_next).iter_mut().for_each(name);
        }
    }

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
            held: Mutex::new(Held {
                state,
                over: None,
                names: HashMap::new(),
            }),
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

    /// These songs are called so from now on, also those that are there already. True: it was too many, and every name
    /// before these is let go.
    pub fn call(&self, names: Vec<(TrackId, Names)>) -> bool {
        let mut full = false;
        self.change(|h| {
            full = h.names.len() + names.len() > NAMES;
            if full {
                h.names.clear();
            }
            h.names.extend(names);
        });
        full
    }

    /// The app speaks another language: no song has a name of its own any more.
    pub fn forget_names(&self) {
        self.held().names.clear();
    }

    /// The state never stays locked while the watcher is told: it may ask for it.
    fn change(&self, f: impl FnOnce(&mut Held)) {
        let c = {
            let mut h = self.held();
            let was = h.state.clone();
            f(&mut h);
            h.name();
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
        h.name();
        Some(Change::between(&put, &h.state)).filter(|c| !c.is_none())
    }
}
