//! What the user's Sirens keep the same (siren-link, share.rs).

use crate::hold;
use crate::link::SirenLink;
use crate::playlists::{PlaylistDone, PlaylistFile, done};
use crate::sending::SendingFile;
use siren_link::share::{Edit, Exchange, Home, Places, Share, Thing, Timing};
use siren_play::song::PhoneSong;
use siren_sync::playlists::{Now, Playlists};
use siren_sync::servers::Server;
use std::collections::{BTreeMap, HashMap};
use std::sync::{Arc, Mutex};

#[uniffi::remote(Record)]
pub struct Timing {
    pub shift: i64,
    pub start: i64,
}

#[uniffi::remote(Enum)]
pub enum Thing {
    Server,
    Playlist,
    LyricsLink,
    LyricsTiming,
}

/// A change another device made to the shared playlists.
#[derive(uniffi::Object)]
pub struct PlaylistEdit {
    lists: Arc<Mutex<Playlists>>,
    edit: Mutex<Option<Edit>>,
}

#[uniffi::export]
impl PlaylistEdit {
    /// Once.
    pub fn make(&self, now: Now) -> PlaylistDone {
        let Some(edit) = hold(&self.edit).take() else {
            return done(Default::default());
        };
        done(edit(&mut hold(&self.lists), &now))
    }
}

/// The app around it. All from a thread of the core's own; nothing here may throw.
#[uniffi::export(with_foreign)]
pub trait ShareHome: Send + Sync {
    /// The wall clock (ms).
    fn now(&self) -> i64;
    /// A document's text packed (gzip, then Base64), and unpacked again: null when it is broken, or too long to be one.
    fn pack(&self, text: String) -> String;
    fn unpack(&self, packed: String) -> Option<String>;
    /// Something new came from the device of that name.
    fn came(&self, device: String);

    /// The song files here; none while they are not read.
    fn files(&self) -> Vec<PhoneSong>;
    /// Makes the change as every change to the playlists is made, before it returns.
    fn edit(&self, change: Arc<PlaylistEdit>);

    /// A song's timing as it is kept.
    fn timing(&self, song: String) -> Timing;
    fn set_timing(&self, song: String, t: Timing);
    fn timed(&self) -> Vec<String>;
    /// The song's lyrics are linked otherwise now.
    fn relinked(&self, song: String);

    fn servers(&self) -> Vec<Server>;
    /// When each was last changed on some device; one taken away as a negative time.
    fn server_stamps(&self) -> HashMap<String, i64>;
    fn put_server(&self, s: Server, at: i64);
    fn drop_server(&self, id: String, at: i64);
}

struct Around {
    app: Arc<dyn ShareHome>,
    lists: Arc<Mutex<Playlists>>,
}

impl Home for Around {
    fn now(&self) -> i64 {
        self.app.now()
    }
    fn pack(&self, text: &str) -> String {
        self.app.pack(text.into())
    }
    fn unpack(&self, packed: &str) -> Option<String> {
        self.app.unpack(packed.into())
    }
    fn came(&self, device: &str) {
        self.app.came(device.into());
    }
    fn files(&self) -> Vec<PhoneSong> {
        self.app.files()
    }
    fn edit(&self, change: Edit) {
        self.app.edit(Arc::new(PlaylistEdit {
            lists: self.lists.clone(),
            edit: Mutex::new(Some(change)),
        }));
    }
    fn timing(&self, song: &str) -> Timing {
        self.app.timing(song.into())
    }
    fn set_timing(&self, song: &str, t: Timing) {
        self.app.set_timing(song.into(), t);
    }
    fn timed(&self) -> Vec<String> {
        self.app.timed()
    }
    fn relinked(&self, song: &str) {
        self.app.relinked(song.into());
    }
    fn servers(&self) -> Vec<Server> {
        self.app.servers()
    }
    fn server_stamps(&self) -> BTreeMap<String, i64> {
        self.app.server_stamps().into_iter().collect()
    }
    fn put_server(&self, s: Server, at: i64) {
        self.app.put_server(s, at);
    }
    fn drop_server(&self, id: &str, at: i64) {
        self.app.drop_server(id.into(), at);
    }
}

#[uniffi::export]
impl SirenLink {
    /// The user's things are the same on every device of the group from now on. `pins`: the folder of the lyrics linked by
    /// hand; `stamps`: the file with when a link or a timing was changed.
    pub fn keep_same(
        &self,
        playlists: Arc<PlaylistFile>,
        sending: Arc<SendingFile>,
        pins: String,
        stamps: String,
        home: Arc<dyn ShareHome>,
    ) {
        let lists = playlists.lists();
        let places = Places {
            playlists: lists.clone(),
            sending: sending.0.clone(),
            pins: pins.into(),
            stamps: stamps.into(),
        };
        let x = Exchange::new(self.0.my_id(), places, Arc::new(Around { app: home, lists }));
        self.0.keep_same(Share::start(x, Arc::downgrade(&self.0)));
    }

    /// The user changed the thing `key` here: a server's or playlist's id, or the player's id of a song.
    pub fn changed_here(&self, what: Thing, key: String) {
        self.0.changed_here(what, key);
    }
}
