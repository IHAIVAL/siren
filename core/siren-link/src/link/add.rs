//! Songs a remote puts into the queue of the device it controls ("다음에 재생", "대기열에 추가"), and those put into the
//! queue here. The word is `add`, its answer `added` ([`crate::wire`]).
//!
//! An asking has an id. The remote sends it again once when no answer comes, with the same id; the device playing keeps the
//! ids it answered and answers such a one again without adding anything.

use super::{Desk, Due, Note, STATE_SOON_MS, named};
use crate::wire::{MAX_SONGS, Peer, Song};
use crate::{find, session};
use siren_sync::entry::{Entry, LOCAL};
use std::collections::VecDeque;

/// So long an `add` waits for its answer, before it is sent again and before it is given up.
pub const ADD_ANSWER_MS: i64 = 4_000;
/// So many askings of remotes are known again.
const KEPT: usize = 32;

/// Songs on their way into the queue of the device playing.
pub(super) struct Adding {
    id: String,
    to: String,
    name: String,
    /// What is still to go, [`MAX_SONGS`] at a time; the first of them is the one waited for.
    parts: VecDeque<Vec<Song>>,
    part: usize,
    next: bool,
    again: bool,
    due: i64,
}

impl Adding {
    fn part_id(&self) -> String {
        format!("{}.{}", self.id, self.part)
    }
}

impl Desk {
    /// This remote's songs for the queue of the device playing. An older Siren there does not know the word: that is said,
    /// and nothing is sent.
    pub(super) fn add_there(&mut self, songs: &[Entry], next: bool) {
        let Some(r) = &self.remote else { return };
        let (to, name, lost) = (r.peer.id.clone(), r.peer.name.clone(), r.lost);
        let takes = self.peers.iter().find(|p| p.id == to).map(|p| p.adds);
        let songs = session::songs_of(songs);
        let (Some(takes), false, false) = (takes, lost, songs.is_empty()) else {
            return self.me.shell.say(Note::NotAdded(name));
        };
        if !takes {
            return self.me.shell.say(Note::NeedsNew(name));
        }
        self.adds += 1;
        let id = format!("{}.a{}", self.boot, self.adds);
        self.adding.push_back(Adding {
            id: id.clone(),
            to,
            name,
            parts: songs.chunks(MAX_SONGS).map(<[Song]>::to_vec).collect(),
            part: 0,
            next,
            again: false,
            due: 0,
        });
        self.send_add(&id);
    }

    /// The part of the asking `id` that is waited for goes, or goes again.
    fn send_add(&mut self, id: &str) {
        let clock = self.me.shell.clock();
        let Some(a) = self.adding.iter_mut().find(|a| a.id == id) else {
            return;
        };
        a.due = clock + ADD_ANSWER_MS;
        // (the parts after the first go behind it)
        let (to, part, next) = (a.to.clone(), a.part_id(), a.next && a.part == 0);
        let songs = a.parts.front().cloned().unwrap_or_default();
        if self.talk(|h, now| h.add(&to, &part, &songs, next, now)) == Some(true) {
            self.wait_for_adds();
        } else {
            self.add_failed(id);
        }
    }

    fn add_failed(&mut self, id: &str) {
        if let Some(at) = self.adding.iter().position(|a| a.id == id)
            && let Some(a) = self.adding.remove(at)
        {
            self.me.shell.say(Note::NotAdded(a.name));
        }
    }

    fn wait_for_adds(&mut self) {
        let clock = self.me.shell.clock();
        match self.adding.iter().map(|a| a.due).min() {
            Some(due) => self.later(Due::Adds, (due - clock).max(0)),
            None => self.cancel(Due::Adds),
        }
    }

    /// An answer is late: the asking goes once more, as the same one, and is given up after that.
    pub(super) fn adds_due(&mut self) {
        let clock = self.me.shell.clock();
        let late: Vec<(String, bool)> = self
            .adding
            .iter_mut()
            .filter(|a| a.due <= clock)
            .map(|a| (a.id.clone(), std::mem::replace(&mut a.again, true)))
            .collect();
        for (id, again) in late {
            if again {
                self.add_failed(&id);
            } else {
                self.send_add(&id);
            }
        }
        self.wait_for_adds();
    }

    /// The device playing took the songs of this remote's asking, or did not.
    pub(super) fn added_there(&mut self, from: &Peer, id: &str, ok: bool) {
        let Some(at) = self.adding.iter().position(|a| a.to == from.id && a.part_id() == id) else {
            return;
        };
        if !ok {
            let id = self.adding[at].id.clone();
            self.add_failed(&id);
            return self.wait_for_adds();
        }
        let a = &mut self.adding[at];
        a.parts.pop_front();
        a.part += 1;
        a.again = false;
        if a.parts.is_empty() {
            let next = a.next;
            self.adding.remove(at);
            self.me.shell.say(Note::Added(next));
            self.wait_for_adds();
        } else {
            let id = a.id.clone();
            self.send_add(&id);
        }
    }

    /// A remote's songs for the queue here. An asking that came before is answered as it was, and adds nothing.
    pub(super) fn add_here(&mut self, from: &Peer, id: String, songs: Vec<Song>, next: bool) {
        let key = format!("{} {id}", from.id);
        if let Some((_, came)) = self.added.iter().find(|(k, _)| *k == key) {
            if let Some(ok) = *came {
                self.talk(|h, now| h.added(&from.id, &id, ok, now));
            }
            return;
        }
        self.added.push_back((key.clone(), None));
        if self.added.len() > KEPT {
            self.added.pop_front();
        }
        let to = from.id.clone();
        let of_files = songs.iter().any(|x| x.src == LOCAL);
        let s = session::added(songs, &to, self.me.times());
        if !of_files {
            let found = find::added(&*self.me.shell, &s, &self.me.my_id, &|_| false);
            return self.add_found(&key, &to, &id, found, next);
        }
        let me = self.me.clone();
        let (key_, to_, id_) = (key.clone(), to.clone(), id.clone());
        let looks = move || {
            let found = find::added(&*me.shell, &s, &me.my_id, &|dev| me.lanes.is_there(dev));
            me.post(move |d| d.add_found(&key_, &to_, &id_, found, next));
        };
        if named("siren-link-add", looks).is_err() {
            self.add_found(&key, &to, &id, Vec::new(), next);
        }
    }

    fn add_found(&mut self, key: &str, to: &str, id: &str, songs: Vec<Entry>, next: bool) {
        // (a remote itself has no queue of its own to put them into)
        let ok = !songs.is_empty() && self.remote.is_none() && self.me.here.add(songs, next);
        if let Some(a) = self.added.iter_mut().find(|(k, _)| k == key) {
            a.1 = Some(ok);
        }
        self.talk(|h, now| h.added(to, id, ok, now));
        if ok {
            self.later(Due::PushState, STATE_SOON_MS);
        }
    }
}
