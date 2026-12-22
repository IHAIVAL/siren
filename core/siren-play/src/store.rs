//! The one place the player's state lives.

use crate::state::{Change, State};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};

/// Told of every change, right when it is made and on the thread that made it.
pub trait Watcher: Send + Sync {
    /// Answers what it lays over the state now (another Siren plays and this one shows it); None: nothing.
    fn changed(&self, c: Change) -> Option<Change>;
}

pub struct Store {
    state: Mutex<State>,
    watcher: Arc<dyn Watcher>,
}

impl Store {
    pub fn new(state: State, watcher: Arc<dyn Watcher>) -> Self {
        Self {
            state: Mutex::new(state),
            watcher,
        }
    }

    fn state(&self) -> MutexGuard<'_, State> {
        self.state.lock().unwrap_or_else(PoisonError::into_inner)
    }

    pub fn get(&self) -> State {
        self.state().clone()
    }

    /// Looks at the state without a copy of it. Nothing else of the store may be called in `f`.
    pub fn with<T>(&self, f: impl FnOnce(&State) -> T) -> T {
        f(&self.state())
    }

    /// The state never stays locked while the watcher is told: it may ask for it.
    pub fn update(&self, f: impl FnOnce(&mut State)) {
        let c = {
            let mut s = self.state();
            let was = s.clone();
            f(&mut s);
            Change::between(&was, &s)
        };
        if c.is_none() {
            return;
        }
        if let Some(over) = self.watcher.changed(c) {
            self.put(over);
        }
    }

    /// A change the watcher itself made: it is not told.
    pub fn put(&self, c: Change) {
        c.put_in(&mut self.state());
    }
}
