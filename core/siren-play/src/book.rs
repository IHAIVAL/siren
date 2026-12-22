//! What the queues look up while they decide: the app around them, as it is right now.

use crate::host::Host;
use crate::known::Known;
use crate::list::{Named, Songs};
use crate::mixed::World;
use crate::shell::Shell;
use crate::spotify::Spotify;
use crate::state::Repeat;
use crate::store::Store;
use siren_sync::Entry;
use std::sync::Arc;

#[derive(Clone)]
pub(crate) struct Book {
    pub(crate) shell: Arc<dyn Shell>,
    pub(crate) store: Arc<Store>,
    pub(crate) host: Arc<dyn Host>,
    pub(crate) known: Arc<Known>,
    pub(crate) spotify: Option<Arc<Spotify>>,
}

impl Book {
    /// Where the song shown is.
    pub(crate) fn place_in_song(&self) -> i64 {
        let now = self.shell.clock();
        self.store.with(|s| s.playback.position_at(now))
    }

    /// Spotify plays on this device's own player.
    pub(crate) fn in_app(&self) -> bool {
        self.spotify.as_ref().is_some_and(|s| s.in_app_active())
    }
}

impl Songs for Book {
    fn now(&self) -> i64 {
        self.shell.clock()
    }

    fn named(&self, uri: &str) -> Option<Named> {
        self.known.wanted(uri).map(|w| Named {
            title: w.title,
            artist: w.artist,
            playable: w.playable,
            listed: w.listed,
        })
    }

    fn known(&self, uri: &str) -> Option<bool> {
        self.known.known(uri, self.shell.clock())
    }

    fn noted(&self, uri: &str) {
        self.known.note_cant(uri);
    }

    fn say(&self, what: String) {
        self.known.log(format!("list: {what}"));
    }

    fn check(&self) {
        if let Some(s) = &self.spotify {
            s.ask_state();
        }
    }
}

impl World for Book {
    fn now(&self) -> i64 {
        self.shell.clock()
    }

    fn draws(&self, n: usize) -> Vec<usize> {
        self.shell.draws(n)
    }

    fn local_playable(&self, e: &Entry) -> bool {
        !self.host.library_read() || self.host.file(e).is_some_and(|s| self.shell.playable(&s))
    }

    fn logged_in(&self) -> bool {
        self.host.logged_in()
    }

    fn find_local(&self, e: &Entry) -> Option<Entry> {
        self.host.find_local(e)
    }

    fn position(&self) -> i64 {
        self.place_in_song()
    }

    fn repeat(&self) -> Repeat {
        self.store.with(|s| s.repeat)
    }
}
