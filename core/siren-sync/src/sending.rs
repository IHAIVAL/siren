//! What the app's own likes and shared playlists still have to tell Spotify: the batches written down in
//! files/spotify_sync_v1.json ([Sending]), and the player's likes waiting for Spotify's limit ([Likes]). The asking itself
//! is in [`crate::send`].

use crate::entry::LIKED;
use siren_store::Kept;
use siren_text::json::{self, Object, Value};
use std::collections::HashSet;
use std::path::PathBuf;

pub const FILE: &str = "spotify_sync_v1.json";
/// How a Spotify playlist picked in the add list is named among the targets.
pub(crate) const PICKED: &str = "sp:";

/// A Spotify song or episode: what can go in Liked Songs and in a Spotify playlist (a file on the phone cannot).
pub fn sendable(uri: &str) -> bool {
    uri.starts_with("spotify:track:") || uri.starts_with("spotify:episode:")
}

/// The songs waiting, as saved.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct State {
    pub like_add: Vec<String>,
    pub like_del: Vec<String>,
    /// Target (an app playlist's id, or "sp:<id>" of a Spotify playlist) → songs to add, in order.
    pub adds: Vec<(String, Vec<String>)>,
    /// App playlist → its Spotify playlist's id.
    pub links: Vec<(String, String)>,
    /// Since when something waits (0: nothing does).
    pub since: i64,
    pub backfilled: bool,
    pub sent: i32,
    pub last_sent: i64,
    pub last_error: String,
}

fn texts(a: &[Value]) -> Vec<String> {
    a.iter().map(Value::as_text).filter(|s| !s.is_empty()).collect()
}

fn array(l: &[String]) -> Value {
    Value::Array(l.iter().map(|s| Value::from(&**s)).collect())
}

impl State {
    pub fn from_json(o: &Value) -> State {
        let list = |name| texts(o.array(name).unwrap_or_default());
        State {
            like_add: list("likeAdd"),
            like_del: list("likeDel"),
            adds: o
                .child("adds")
                .map_or(&[][..], Value::entries)
                .iter()
                .map(|(k, v)| (k.clone(), texts(v.items())))
                .collect(),
            links: o
                .child("links")
                .map_or(&[][..], Value::entries)
                .iter()
                .map(|(k, v)| (k.clone(), v.as_text()))
                .filter(|(_, v)| !v.is_empty())
                .collect(),
            since: o.long("since", 0),
            backfilled: o.bool("backfilled", false),
            sent: o.int("sent", 0),
            last_sent: o.long("lastSent", 0),
            last_error: o.text("lastError"),
        }
    }

    pub fn json(&self) -> Value {
        Object::new()
            .put("likeAdd", array(&self.like_add))
            .put("likeDel", array(&self.like_del))
            .put(
                "adds",
                Value::Object(self.adds.iter().map(|(k, v)| (k.clone(), array(v))).collect()),
            )
            .put(
                "links",
                Value::Object(self.links.iter().map(|(k, v)| (k.clone(), Value::from(&**v))).collect()),
            )
            .put("since", self.since)
            .put("backfilled", self.backfilled)
            .put("sent", self.sent)
            .put("lastSent", self.last_sent)
            .put("lastError", &*self.last_error)
            .into()
    }

    pub fn pending(&self) -> usize {
        self.like_add.len() + self.like_del.len() + self.adds.iter().map(|(_, l)| l.len().max(1)).sum::<usize>()
    }

    fn adds_to(&mut self, target: &str) -> &mut Vec<String> {
        let i = self.adds.iter().position(|(k, _)| k == target).unwrap_or_else(|| {
            self.adds.push((target.into(), Vec::new()));
            self.adds.len() - 1
        });
        &mut self.adds[i].1
    }

    pub fn waiting_for(&self, target: &str) -> &[String] {
        self.adds.iter().find(|(k, _)| k == target).map_or(&[], |(_, l)| l)
    }

    /// The Spotify copy of an app playlist.
    pub fn copy_of(&self, id: &str) -> Option<&str> {
        self.links.iter().find(|(k, _)| k == id).map(|(_, v)| &**v)
    }

    fn link(&mut self, id: &str, spotify: &str) {
        match self.links.iter_mut().find(|(k, _)| k == id) {
            Some(l) => l.1 = spotify.into(),
            None => self.links.push((id.into(), spotify.into())),
        }
    }

    fn unlink(&mut self, id: &str) {
        self.links.retain(|(k, _)| k != id);
    }

    fn forget(&mut self, target: &str) {
        self.adds.retain(|(k, _)| k != target);
    }

    fn like(&mut self, uri: &str, on: bool) {
        if on {
            self.like_del.retain(|u| u != uri);
            if !self.like_add.iter().any(|u| u == uri) {
                self.like_add.push(uri.into());
            }
        } else if let Some(i) = self.like_add.iter().position(|u| u == uri) {
            // (a like not sent yet is simply dropped: Spotify never hears of it)
            self.like_add.remove(i);
        } else if !self.like_del.iter().any(|u| u == uri) {
            self.like_del.push(uri.into());
        }
    }
}

/// The list on the disk. Everything written down here is saved at once.
pub struct Sending {
    file: Kept,
    state: State,
}

impl Sending {
    /// Reads what is kept in the app's folder [dir].
    pub fn open(dir: impl Into<PathBuf>) -> Sending {
        let mut file = Kept::object(dir.into().join(FILE));
        let state = file.read().map(|o| State::from_json(&o)).unwrap_or_default();
        Sending { file, state }
    }

    pub fn state(&self) -> &State {
        &self.state
    }

    fn save(&mut self) {
        // (not written: the file is what it was, and the next change writes it again)
        let _ = self.file.write(&self.state.json().written());
    }

    fn edit(&mut self, now: i64, f: impl FnOnce(&mut State)) {
        let before = self.state.pending();
        f(&mut self.state);
        let after = self.state.pending();
        if before == 0 && after > 0 {
            self.state.since = now;
        }
        if after == 0 {
            self.state.since = 0;
        }
        self.save();
    }

    /// The app's likes of [uris] were given or taken back (those that can go to Spotify).
    pub fn liked(&mut self, uris: &[String], on: bool, now: i64) {
        for u in uris.iter().filter(|u| sendable(u)) {
            self.edit(now, |s| s.like(u, on));
        }
    }

    /// Songs went into the app playlist [id], or are for the picked Spotify playlist (`sp:<id>`). How many can go.
    pub fn added(&mut self, target: &str, uris: &[String], now: i64) -> usize {
        if target == LIKED {
            self.liked(uris, true, now);
            return uris.len();
        }
        let send: Vec<String> = uris.iter().filter(|u| sendable(u)).cloned().collect();
        let n = send.len();
        if n > 0 {
            self.edit(now, |s| s.adds_to(target).extend(send));
        }
        n
    }

    /// An app playlist was deleted: its Spotify copy stays, nothing more goes to it.
    pub fn deleted(&mut self, id: &str, now: i64) {
        self.edit(now, |s| {
            s.forget(id);
            s.unlink(id);
        });
    }

    /// Another of the user's devices made the Spotify copy [spotify] of [id]: this one uses it too, unless it has one.
    pub fn adopt(&mut self, id: &str, spotify: &str, now: i64) {
        if self.state.copy_of(id) == Some(spotify) {
            return;
        }
        self.edit(now, |s| {
            if s.copy_of(id).is_none() {
                s.link(id, spotify);
                if s.waiting_for(id).is_empty() {
                    s.forget(id);
                }
            }
        });
    }

    /// Once (again with [force]): the songs already liked ([likes], oldest first; those that can go), and the app playlists [lists] that have
    /// no Spotify copy yet.
    pub fn backfill(&mut self, likes: &[String], lists: &[String], force: bool, now: i64) {
        self.edit(now, |s| {
            if s.backfilled && !force {
                return;
            }
            s.backfilled = true;
            let mut have: HashSet<String> = s.like_add.iter().cloned().collect();
            let fresh: Vec<&String> = likes
                .iter()
                .filter(|u| sendable(u) && have.insert((*u).clone()))
                .collect();
            let taken: HashSet<&String> = fresh.iter().copied().collect();
            s.like_del.retain(|u| !taken.contains(u));
            s.like_add.extend(fresh.into_iter().cloned());
            for id in lists {
                if s.copy_of(id).is_none() {
                    s.adds_to(id);
                }
            }
        });
    }

    // ---- what a send did

    /// Spotify took these likes (or take-backs).
    pub fn likes_sent(&mut self, uris: &[String], on: bool, now: i64) {
        let done: HashSet<&String> = uris.iter().collect();
        let s = &mut self.state;
        if on { &mut s.like_add } else { &mut s.like_del }.retain(|u| !done.contains(u));
        s.sent += uris.len() as i32;
        s.last_sent = now;
        self.save();
    }

    /// The first [n] songs waiting for [target] are in its playlist.
    pub fn adds_sent(&mut self, target: &str, n: usize, now: i64) {
        let s = &mut self.state;
        if let Some((_, l)) = s.adds.iter_mut().find(|(k, _)| k == target) {
            l.drain(..n.min(l.len()));
        }
        s.sent += n as i32;
        s.last_sent = now;
        self.save();
    }

    /// The app playlist [id] has a Spotify copy now, and all its songs [uris] wait for it (so a send cut short goes on from
    /// where it stopped; what was listed before is among them).
    pub fn copy_made(&mut self, id: &str, spotify: &str, uris: &[String]) {
        self.state.link(id, spotify);
        *self.state.adds_to(id) = uris.to_vec();
        self.save();
    }

    /// [target]'s songs are all sent: it is forgotten unless more came meanwhile.
    pub fn target_done(&mut self, target: &str) {
        if self.state.waiting_for(target).is_empty() {
            self.state.forget(target);
        }
        self.save();
    }

    /// Nothing can go to [target] (an app playlist that is gone or has no Spotify song).
    pub fn drop_target(&mut self, target: &str) {
        self.state.forget(target);
        self.save();
    }

    /// [target] was deleted on Spotify: a picked Spotify playlist is dropped; an app playlist is made again next time.
    pub fn target_gone(&mut self, target: &str) {
        if target.starts_with(PICKED) {
            self.state.forget(target);
        } else {
            self.state.unlink(target);
            self.state.adds_to(target).clear();
        }
        self.save();
    }

    /// The send ended, with [error] ("" none). How many still wait.
    pub fn ended(&mut self, error: &str) -> usize {
        self.state.last_error = error.into();
        let left = self.state.pending();
        if left == 0 {
            self.state.since = 0;
        }
        self.save();
        left
    }
}

/// The player's likes waiting for Spotify's request limit: `{track id: like}` in the order given, kept in the app's
/// settings as this text.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Likes(pub Vec<(String, bool)>);

impl Likes {
    pub fn read(text: &str) -> Likes {
        Likes(
            json::object(text)
                .iter()
                .flat_map(Value::entries)
                .map(|(k, v)| (k.clone(), v.as_bool().unwrap_or(false)))
                .collect(),
        )
    }

    pub fn written(&self) -> String {
        Value::Object(self.0.iter().map(|(k, v)| (k.clone(), Value::Bool(*v))).collect()).written()
    }

    /// The song's like as it is now, last in the row.
    pub fn put(&mut self, id: &str, on: bool) {
        self.0.retain(|(k, _)| k != id);
        self.0.push((id.into(), on));
    }

    /// These were sent: a like changed again meanwhile stays waiting.
    pub fn sent(&mut self, done: &[(String, bool)]) {
        self.0.retain(|l| !done.contains(l));
    }
}
