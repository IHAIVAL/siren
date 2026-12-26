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
    /// Targets Spotify refused last time. Their songs stay, but start no send by themselves and go after the others.
    pub refused: Vec<String>,
    /// The account all this is for, "" not known yet.
    pub user: String,
    /// What was left of other accounts, by account.
    pub others: Vec<(String, Left)>,
}

/// What means something to one account only: take-backs, its playlists and what waits for them. Kept while another is
/// signed in, so that nothing of it goes there, and nothing is lost or made twice when the first returns.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Left {
    pub like_del: Vec<String>,
    pub adds: Vec<(String, Vec<String>)>,
    pub links: Vec<(String, String)>,
}

fn texts(a: &[Value]) -> Vec<String> {
    a.iter().map(Value::as_text).filter(|s| !s.is_empty()).collect()
}

fn array(l: &[String]) -> Value {
    Value::Array(l.iter().map(|s| Value::from(&**s)).collect())
}

fn entries<'a>(o: &'a Value, name: &str) -> &'a [(String, Value)] {
    o.child(name).map_or(&[][..], Value::entries)
}

fn adds_of(o: &Value) -> Vec<(String, Vec<String>)> {
    let adds = entries(o, "adds").iter();
    adds.map(|(k, v)| (k.clone(), texts(v.items()))).collect()
}

fn links_of(o: &Value) -> Vec<(String, String)> {
    let links = entries(o, "links").iter();
    links
        .map(|(k, v)| (k.clone(), v.as_text()))
        .filter(|(_, v)| !v.is_empty())
        .collect()
}

fn adds_json(l: &[(String, Vec<String>)]) -> Value {
    Value::Object(l.iter().map(|(k, v)| (k.clone(), array(v))).collect())
}

fn links_json(l: &[(String, String)]) -> Value {
    Value::Object(l.iter().map(|(k, v)| (k.clone(), Value::from(&**v))).collect())
}

impl Left {
    fn from_json(o: &Value) -> Left {
        Left {
            like_del: texts(o.array("likeDel").unwrap_or_default()),
            adds: adds_of(o),
            links: links_of(o),
        }
    }

    fn json(&self) -> Value {
        Object::new()
            .put("likeDel", array(&self.like_del))
            .put("adds", adds_json(&self.adds))
            .put("links", links_json(&self.links))
            .into()
    }
}

impl State {
    pub fn from_json(o: &Value) -> State {
        let list = |name| texts(o.array(name).unwrap_or_default());
        State {
            like_add: list("likeAdd"),
            like_del: list("likeDel"),
            adds: adds_of(o),
            links: links_of(o),
            since: o.long("since", 0),
            backfilled: o.bool("backfilled", false),
            sent: o.int("sent", 0),
            last_sent: o.long("lastSent", 0),
            last_error: o.text("lastError"),
            refused: list("refused"),
            user: o.text("user"),
            others: entries(o, "others")
                .iter()
                .map(|(k, v)| (k.clone(), Left::from_json(v)))
                .collect(),
        }
    }

    pub fn json(&self) -> Value {
        Object::new()
            .put("likeAdd", array(&self.like_add))
            .put("likeDel", array(&self.like_del))
            .put("adds", adds_json(&self.adds))
            .put("links", links_json(&self.links))
            .put("since", self.since)
            .put("backfilled", self.backfilled)
            .put("sent", self.sent)
            .put("lastSent", self.last_sent)
            .put("lastError", &*self.last_error)
            .put_if(!self.refused.is_empty(), "refused", array(&self.refused))
            .put_if(!self.user.is_empty(), "user", &*self.user)
            .put_if(
                !self.others.is_empty(),
                "others",
                Value::Object(self.others.iter().map(|(k, l)| (k.clone(), l.json())).collect()),
            )
            .into()
    }

    pub fn pending(&self) -> usize {
        self.waits(|_| true)
    }

    /// Of [State::pending], what a send may start for: not what is for a playlist Spotify refused.
    pub fn ready(&self) -> usize {
        self.waits(|t| !self.is_refused(t))
    }

    fn waits(&self, target: impl Fn(&str) -> bool) -> usize {
        let adds = self.adds.iter().filter(|(t, _)| target(t));
        self.like_add.len() + self.like_del.len() + adds.map(|(_, l)| l.len().max(1)).sum::<usize>()
    }

    pub fn is_refused(&self, target: &str) -> bool {
        self.refused.iter().any(|t| t == target)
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
        self.refused.retain(|t| t != id);
    }

    fn forget(&mut self, target: &str) {
        self.adds.retain(|(k, _)| k != target);
        self.refused.retain(|t| t != target);
    }

    /// `user` is signed in from now on. Of the account before stays only what is of the app: its likes, and the playlists
    /// that have no copy yet.
    fn change_user(&mut self, user: &str) {
        let before = std::mem::replace(&mut self.user, user.into());
        if before.is_empty() {
            return;
        }
        let links = std::mem::take(&mut self.links);
        let its = |t: &String| t.starts_with(PICKED) || links.iter().any(|(id, _)| id == t);
        let (adds, rest) = std::mem::take(&mut self.adds).into_iter().partition(|(t, _)| its(t));
        self.adds = rest;
        self.refused.clear();
        let left = Left {
            like_del: std::mem::take(&mut self.like_del),
            adds,
            links,
        };
        self.others.retain(|(u, _)| *u != before);
        if left != Left::default() {
            self.others.push((before, left));
        }
        let Some(i) = self.others.iter().position(|(u, _)| u == user) else {
            return;
        };
        let back = self.others.remove(i).1;
        self.links = back.links;
        self.like_del = back.like_del;
        self.like_del.retain(|u| !self.like_add.contains(u));
        for (target, mut uris) in back.adds {
            let now = self.adds_to(&target);
            uris.extend(now.drain(..).filter(|u| !uris.contains(u)).collect::<Vec<_>>());
            *now = uris;
        }
    }

    /// The app's like of `uri` was taken back, and the account it was taken back in was not told yet, now or before
    /// another signed in.
    pub fn took_back(&self, uri: &str) -> bool {
        let others = self.others.iter().map(|(_, l)| &l.like_del);
        others.chain([&self.like_del]).any(|l| l.iter().any(|u| u == uri))
    }

    fn like(&mut self, uri: &str, on: bool) {
        if on {
            for (_, l) in &mut self.others {
                l.like_del.retain(|u| u != uri);
            }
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
        let before = self.state.ready();
        f(&mut self.state);
        let after = self.state.ready();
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
            for (_, l) in &mut s.others {
                l.adds.retain(|(k, _)| k != id);
                l.links.retain(|(k, _)| k != id);
            }
        });
    }

    /// `user` is who is signed in ("" not known): what was for another account waits until that one is back.
    pub fn signed_in(&mut self, user: &str, now: i64) {
        if !user.is_empty() && user != self.state.user {
            self.edit(now, |s| s.change_user(user));
        }
    }

    /// Another of the user's devices made the Spotify copy [spotify] of [id]: this one uses it too, unless it has one, or
    /// knows it for the copy of an account signed out since (that device is still signed in there).
    pub fn adopt(&mut self, id: &str, spotify: &str, now: i64) {
        let its = |l: &[(String, String)]| l.iter().any(|(k, v)| k == id && v == spotify);
        if its(&self.state.links) || self.state.others.iter().any(|(_, l)| its(&l.links)) {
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
        s.refused.retain(|t| t != target);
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

    /// Spotify lets nothing be put in [target] (another account's playlist): its songs stay, out of the others' way.
    pub fn target_refused(&mut self, target: &str) {
        if !self.state.is_refused(target) {
            self.state.refused.push(target.into());
            self.save();
        }
    }

    /// The send ended, with [error] ("" none). How many still wait.
    pub fn ended(&mut self, error: &str) -> usize {
        self.state.last_error = error.into();
        if self.state.ready() == 0 {
            self.state.since = 0;
        }
        self.save();
        self.state.pending()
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
