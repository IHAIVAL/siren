//! What still has to go to Spotify (siren-sync).

use crate::hold;
use siren_sync::sending::{Likes, Sending, State};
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
pub struct SendingFile(Mutex<Sending>);

#[uniffi::export]
impl SendingFile {
    /// Reads what is kept in the app's folder [dir].
    #[uniffi::constructor]
    pub fn open(dir: String) -> Arc<SendingFile> {
        Arc::new(SendingFile(Mutex::new(Sending::open(dir))))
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

    pub fn copy_of(&self, id: String) -> Option<String> {
        hold(&self.0).state().copy_of(&id).map(str::to_owned)
    }

    pub fn waiting_for(&self, target: String) -> Vec<String> {
        hold(&self.0).state().waiting_for(&target).to_vec()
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

    pub fn adopt(&self, id: String, spotify: String, now: i64) {
        hold(&self.0).adopt(&id, &spotify, now);
    }

    pub fn backfill(&self, likes: Vec<String>, lists: Vec<String>, force: bool, now: i64) {
        hold(&self.0).backfill(&likes, &lists, force, now);
    }

    pub fn likes_sent(&self, uris: Vec<String>, on: bool, now: i64) {
        hold(&self.0).likes_sent(&uris, on, now);
    }

    pub fn adds_sent(&self, target: String, n: u32, now: i64) {
        hold(&self.0).adds_sent(&target, n as usize, now);
    }

    pub fn copy_made(&self, id: String, spotify: String, uris: Vec<String>) {
        hold(&self.0).copy_made(&id, &spotify, &uris);
    }

    pub fn target_done(&self, target: String) {
        hold(&self.0).target_done(&target);
    }

    pub fn drop_target(&self, target: String) {
        hold(&self.0).drop_target(&target);
    }

    pub fn target_gone(&self, target: String) {
        hold(&self.0).target_gone(&target);
    }

    pub fn ended(&self, error: String) -> u32 {
        hold(&self.0).ended(&error) as u32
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
