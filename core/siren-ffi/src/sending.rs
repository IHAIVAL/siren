//! What still has to go to Spotify (siren-sync).

use crate::hold;
use crate::playlists::PlaylistFile;
use siren_sync::send::{self, Refusal, Sent};
use siren_sync::sending::{Likes, Sending, State};
use siren_text::json::{self, Value};
use std::collections::HashMap;
use std::sync::{Arc, Mutex};

/// Songs to add to one target, in order.
#[derive(uniffi::Record)]
pub struct WaitingAdds {
    pub target: String,
    pub uris: Vec<String>,
}

#[derive(uniffi::Record)]
pub struct SendingState {
    pub like_add: Vec<String>,
    pub like_del: Vec<String>,
    pub adds: Vec<WaitingAdds>,
    pub links: HashMap<String, String>,
    pub since: i64,
    pub backfilled: bool,
    pub sent: i32,
    pub last_sent: i64,
    pub last_error: String,
    pub pending: u32,
}

fn state(s: State) -> SendingState {
    SendingState {
        pending: s.pending() as u32,
        like_add: s.like_add,
        like_del: s.like_del,
        adds: s
            .adds
            .into_iter()
            .map(|(target, uris)| WaitingAdds { target, uris })
            .collect(),
        links: s.links.into_iter().collect(),
        since: s.since,
        backfilled: s.backfilled,
        sent: s.sent,
        last_sent: s.last_sent,
        last_error: s.last_error,
    }
}

#[uniffi::export]
pub fn sending_sendable(uri: String) -> bool {
    siren_sync::sending::sendable(&uri)
}

/// Changes that go to Spotify together.
#[uniffi::export]
pub fn sending_enough() -> u32 {
    send::ENOUGH as u32
}

/// Where a song's like stands.
#[derive(uniffi::Enum)]
pub enum Waiting {
    Like,
    TakeBack,
    /// Nothing about it waits; [seen]: what was liked before is written down.
    No {
        seen: bool,
    },
}

/// files/spotify_sync_v1.json: the likes and playlist songs not sent yet.
#[derive(uniffi::Object)]
pub struct SendingFile(pub(crate) Arc<Mutex<Sending>>);

#[uniffi::export]
impl SendingFile {
    /// Reads what is kept in the app's folder [dir].
    #[uniffi::constructor]
    pub fn open(dir: String) -> Arc<SendingFile> {
        Arc::new(SendingFile(Arc::new(Mutex::new(Sending::open(dir)))))
    }

    pub fn state(&self) -> SendingState {
        state(hold(&self.0).state().clone())
    }

    /// The file's text as it is written (tests).
    pub fn json(&self) -> String {
        hold(&self.0).state().json().written()
    }

    pub fn pending(&self) -> u32 {
        hold(&self.0).state().pending() as u32
    }

    pub fn waiting(&self, uri: String) -> Waiting {
        let s = hold(&self.0);
        let s = s.state();
        if s.like_add.contains(&uri) {
            Waiting::Like
        } else if s.like_del.contains(&uri) {
            Waiting::TakeBack
        } else {
            Waiting::No { seen: s.backfilled }
        }
    }

    pub fn liked(&self, uris: Vec<String>, on: bool, now: i64) {
        hold(&self.0).liked(&uris, on, now);
    }

    pub fn added(&self, target: String, uris: Vec<String>, now: i64) -> u32 {
        hold(&self.0).added(&target, &uris, now) as u32
    }

    pub fn deleted(&self, id: String, now: i64) {
        hold(&self.0).deleted(&id, now);
    }

    /// The like of [uri] was taken back in an account that was not told yet, now or before another signed in.
    pub fn took_back(&self, uri: String) -> bool {
        hold(&self.0).state().took_back(&uri)
    }

    /// Who is signed in ("" not known): what was for another account waits for it.
    pub fn signed_in(&self, user: String, now: i64) {
        hold(&self.0).signed_in(&user, now);
    }

    /// Once, and again with [force]: the likes and playlists made before anything was sent wait too.
    pub fn backfill(&self, lists: Arc<PlaylistFile>, force: bool, now: i64) {
        send::backfill(&self.0, &lists.lists(), force, now);
    }

    /// So much waits that it is sent now.
    pub fn is_enough(&self) -> bool {
        hold(&self.0).is_enough()
    }

    /// The same, or the first of it has waited long.
    pub fn is_due(&self, now: i64) -> bool {
        hold(&self.0).is_due(now)
    }

    /// Sends what waits, one send at a time. On a worker's thread: may take minutes.
    pub fn send(&self, lists: Arc<PlaylistFile>, api: Arc<dyn SendingApi>) -> Sent {
        send::send(&self.0, &lists.lists(), &Asked(api))
    }
}

/// What one send did: songs sent, songs still waiting, and why it stopped early ("" it did not).
#[uniffi::remote(Record)]
pub struct Sent {
    pub songs: u64,
    pub left: u64,
    pub error: String,
}

/// What Spotify said: a JSON object; or null, with its code (0: none came) and the name of what went wrong.
#[derive(uniffi::Record)]
pub struct SendingAnswer {
    pub json: Option<String>,
    pub code: i32,
    pub name: String,
}

/// Spotify's Web API for [`SendingFile::send`]. Nothing here may throw.
#[uniffi::export(with_foreign)]
pub trait SendingApi: Send + Sync {
    fn ask(&self, method: String, path: String, body: Option<String>) -> SendingAnswer;
    /// Who is signed in, "" unknown.
    fn user(&self) -> String;
    /// The wall clock (ms).
    fn now(&self) -> i64;
}

struct Asked(Arc<dyn SendingApi>);

impl send::Api for Asked {
    fn ask(&self, method: &str, path: &str, body: Option<String>) -> Result<Value, Refusal> {
        let a = self.0.ask(method.into(), path.into(), body);
        let no = Refusal {
            code: a.code,
            name: a.name,
        };
        a.json.and_then(|j| json::object(&j).ok()).ok_or(no)
    }
    fn user(&self) -> String {
        self.0.user()
    }
    fn now(&self) -> i64 {
        self.0.now()
    }
}

/// A like waiting for Spotify's limit, by track id.
#[derive(uniffi::Record)]
pub struct WaitingLike {
    pub id: String,
    pub on: bool,
}

fn pairs(l: Vec<WaitingLike>) -> Vec<(String, bool)> {
    l.into_iter().map(|l| (l.id, l.on)).collect()
}

/// The likes in the settings' text, in the order given.
#[uniffi::export]
pub fn waiting_likes(text: String) -> Vec<WaitingLike> {
    Likes::read(&text)
        .0
        .into_iter()
        .map(|(id, on)| WaitingLike { id, on })
        .collect()
}

/// The text with [id]'s like in it, last.
#[uniffi::export]
pub fn waiting_likes_put(text: String, id: String, on: bool) -> String {
    let mut l = Likes::read(&text);
    l.put(&id, on);
    l.written()
}

/// The text without the likes that were [sent] as they are.
#[uniffi::export]
pub fn waiting_likes_sent(text: String, sent: Vec<WaitingLike>) -> String {
    let mut l = Likes::read(&text);
    l.sent(&pairs(sent));
    l.written()
}
