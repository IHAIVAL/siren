//! What the queues look up while they decide: the app around them, as it is right now.

use crate::host::Host;
use crate::known::{Known, ListSong};
use crate::list::{Named, Songs};
use crate::mixed::World;
use crate::phone::AUTOPLAY;
use crate::resolve::{Source, Usable, others, surely};
use crate::shell::Shell;
use crate::song::PhoneSong;
use crate::spotify::Spotify;
use crate::state::Repeat;
use crate::store::Store;
use siren_sync::Entry;
use siren_sync::entry::{SPOTIFY, of_link};
use std::sync::Arc;

const TRACK: &str = "spotify:track:";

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

    /// The list's song `uri` as a file of this device: only one that is surely it, nothing is asked inside a list.
    pub(crate) fn file_of(&self, uri: &str) -> Option<PhoneSong> {
        if !self.host.library_read() {
            return None;
        }
        let e = list_entry(&self.known.wanted(uri)?);
        let same = self.host.find_local(&e).filter(|same| surely(&e, same))?;
        self.host.file(&same).filter(|s| self.shell.playable(s))
    }

    /// Spotify plays on another device, one that takes only its songs.
    pub(crate) fn elsewhere(&self) -> bool {
        self.spotify.as_ref().is_some_and(|s| s.plays_there())
    }

    /// The sources that may play a song in another's place, but for Spotify, which is asked where it is needed.
    pub(crate) fn stand_ins(&self) -> Usable {
        Usable {
            spotify: false,
            ytm: self.host.fallback_on(),
            phone: self.host.library_read(),
            elsewhere: false,
        }
    }
}

/// A list's Spotify song as a playlist would keep it.
pub(crate) fn list_entry(w: &ListSong) -> Entry {
    Entry {
        source: SPOTIFY.into(),
        id: w.uri.strip_prefix(TRACK).unwrap_or(&w.uri).to_owned(),
        uri: w.uri.clone(),
        title: w.title.clone(),
        artist: w.artist.clone(),
        album: w.album.clone(),
        duration_ms: w.duration_ms,
        ..Entry::default()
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
        let known = self.known.known(uri, self.shell.clock());
        // (YouTube Music doesn't have it: this device may)
        if known == Some(false) && self.file_of(uri).is_some() {
            self.known.on_phone(uri);
            return Some(true);
        }
        known
    }

    fn noted(&self, uri: &str) {
        self.known.note_cant(uri);
    }

    fn falls_back(&self) -> bool {
        self.host.fallback_on()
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
        // (another device's file is in no library here: whether it can be had is known at once)
        !self.host.library_read() && of_link(&e.id).is_none()
            || self.host.file(e).is_some_and(|s| self.shell.playable(&s))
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

    fn elsewhere(&self) -> bool {
        Book::elsewhere(self)
    }

    fn radio(&self) -> bool {
        self.shell.has_radio() && self.shell.flag(AUTOPLAY, true)
    }

    fn looks_in(&self, e: &Entry) -> Vec<Source> {
        // (Spotify signed out finds nothing by itself; the phone's music not read yet neither)
        let now = Usable {
            spotify: true,
            phone: true,
            ..self.stand_ins()
        };
        others(&[Source::of_entry(e)], self.host.order(), now)
    }
}
