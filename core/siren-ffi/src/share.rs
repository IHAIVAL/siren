//! What the user's Sirens keep the same (siren-link, share.rs).

use crate::hold;
use crate::link::SirenLink;
use crate::playlists::{PlaylistDone, PlaylistFile, done};
use crate::sending::SendingFile;
use siren_link::share::{
    Cover, CoverCrop, CoverPhoto, Edit, Exchange, GivenCover, Home, LookValue, NotSynced, Places, Share, SyncTrouble,
    Syncing, Thing, Timing,
};
use siren_play::song::PhoneSong;
use siren_sync::playlists::{Now, Playlists};
use siren_sync::servers::Server;
use std::collections::{BTreeMap, HashMap};
use std::path::{Path, PathBuf};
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
    Cover,
    Look,
    Songs,
}

#[uniffi::remote(Record)]
pub struct Cover {
    pub at: i64,
    pub given: Option<GivenCover>,
    pub pictures: Vec<String>,
}

#[uniffi::remote(Record)]
pub struct GivenCover {
    pub id: String,
    pub label: String,
    pub ms: i64,
    pub bytes: i64,
    pub photo: Option<CoverPhoto>,
}

#[uniffi::remote(Record)]
pub struct CoverPhoto {
    pub shape: String,
    pub src: String,
    pub crop: CoverCrop,
    pub narrow: Option<CoverCrop>,
}

#[uniffi::remote(Record)]
pub struct CoverCrop {
    pub left: i32,
    pub top: i32,
    pub right: i32,
    pub bottom: i32,
    pub square: i32,
}

#[uniffi::remote(Record)]
pub struct LookValue {
    pub at: i64,
    pub value: Option<String>,
}

#[uniffi::remote(Record)]
pub struct Syncing {
    pub done: u32,
    pub of: u32,
    pub at: i64,
    pub with: String,
    pub trouble: Option<SyncTrouble>,
    pub joined: u32,
}

#[uniffi::remote(Record)]
pub struct SyncTrouble {
    pub device: String,
    pub why: NotSynced,
    pub docs: u32,
}

#[uniffi::remote(Enum)]
pub enum NotSynced {
    Cut,
    NoRoom,
    Unreadable,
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
    /// How far the exchange is, each time that is another.
    fn synced(&self, s: Syncing);
    /// Bytes free where the things are kept.
    fn room(&self) -> i64;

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

    /// What has a cover of the user's, or had one, by a key that means the same on every device.
    fn covers(&self) -> Vec<String>;
    fn cover(&self, key: String) -> Option<Cover>;
    /// The cover (or none) `key` has from now on, its files being here or not; false: no such song or album here.
    fn put_cover(&self, key: String, c: Cover) -> bool;
    /// The files still missing, those to be fetched first in front.
    fn cover_files_wanted(&self) -> Vec<String>;
    /// The path of a cover's file of that name; null: not here.
    fn cover_file(&self, name: String) -> Option<String>;
    /// A missing file came whole, at the path `at` until this returns.
    fn cover_file_came(&self, name: String, at: String);

    /// The settings of how the app looks that were ever set; none while the user keeps those of this device for itself.
    fn looks(&self) -> Vec<String>;
    fn look(&self, key: String) -> Option<LookValue>;
    /// What `key` is set to from now on (null: as it was at first); false: no such setting here, or none are taken.
    fn put_look(&self, key: String, l: LookValue) -> bool;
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
    fn synced(&self, s: Syncing) {
        self.app.synced(s);
    }
    fn room(&self) -> i64 {
        self.app.room()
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
    fn covers(&self) -> Vec<String> {
        self.app.covers()
    }
    fn cover(&self, key: &str) -> Option<Cover> {
        self.app.cover(key.into())
    }
    fn put_cover(&self, key: &str, c: Cover) -> bool {
        self.app.put_cover(key.into(), c)
    }
    fn cover_files_wanted(&self) -> Vec<String> {
        self.app.cover_files_wanted()
    }
    fn cover_file(&self, name: &str) -> Option<PathBuf> {
        self.app.cover_file(name.into()).map(PathBuf::from)
    }
    fn cover_file_came(&self, name: &str, at: &Path) {
        self.app.cover_file_came(name.into(), at.to_string_lossy().into_owned());
    }
    fn looks(&self) -> Vec<String> {
        self.app.looks()
    }
    fn look(&self, key: &str) -> Option<LookValue> {
        self.app.look(key.into())
    }
    fn put_look(&self, key: &str, l: LookValue) -> bool {
        self.app.put_look(key.into(), l)
    }
}

#[uniffi::export]
impl SirenLink {
    /// The user's things are the same on every device of the group from now on. `pins`: the folder of the lyrics linked by
    /// hand; `stamps`: the file with when a link or a timing was changed; `parts`: the folder (of a cache) of what came so
    /// far of the covers' files.
    pub fn keep_same(
        &self,
        playlists: Arc<PlaylistFile>,
        sending: Arc<SendingFile>,
        pins: String,
        stamps: String,
        parts: String,
        home: Arc<dyn ShareHome>,
    ) {
        let lists = playlists.lists();
        let places = Places {
            playlists: lists.clone(),
            sending: sending.0.clone(),
            pins: pins.into(),
            stamps: stamps.into(),
            parts: parts.into(),
        };
        let x = Exchange::new(self.0.my_id(), places, Arc::new(Around { app: home, lists }));
        self.0.keep_same(Share::start(x, Arc::downgrade(&self.0)));
    }

    /// The user changed the thing `key` here: a server's or playlist's id, the player's id of a song,
    /// what a cover is given to ([`ShareHome::covers`]), or a setting ([`ShareHome::looks`]).
    pub fn changed_here(&self, what: Thing, key: String) {
        self.0.changed_here(what, key);
    }

    /// What is kept the same is looked through once more with every device in reach.
    pub fn sync_again(&self) {
        self.0.sync_again();
    }

    /// The user has seen [`Syncing::joined`].
    pub fn sync_seen(&self) {
        self.0.sync_seen();
    }
}
