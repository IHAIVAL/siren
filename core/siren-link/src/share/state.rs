//! How far the exchange is, for the settings page.

use super::{Exchange, Word};
use siren_text::json::Value;
use std::collections::{HashMap, HashSet};

/// A document is put here with this much room at the least (bytes).
pub const ROOM: i64 = 4 * 1024 * 1024;

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Syncing {
    /// Of the documents the others have otherwise, how many came, and how many there are; 0 of 0: none is on its way.
    pub done: u32,
    pub of: u32,
    /// When this device last had everything another one has, and its name; 0: not since the app was started.
    pub at: i64,
    pub with: String,
    pub trouble: Option<SyncTrouble>,
    /// Playlists changed on two devices that were put together, since [`Exchange::seen`].
    pub joined: u32,
}

/// What of a device's is not here.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct SyncTrouble {
    pub device: String,
    pub why: NotSynced,
    /// So many documents.
    pub docs: u32,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum NotSynced {
    /// It went, or said no more.
    Cut,
    /// There is no room for them here.
    NoRoom,
    Unreadable,
}

/// The documents one device said it has otherwise, as its digest named them last.
pub(super) struct Round {
    peer: String,
    name: String,
    missing: HashSet<String>,
    of: usize,
    no_room: HashSet<String>,
    unreadable: HashSet<String>,
    /// It was asked once more for what did not come.
    asked: bool,
    cut: bool,
}

impl Round {
    fn goes_on(&self) -> bool {
        !self.cut && !self.missing.is_empty()
    }

    fn trouble(&self) -> Option<SyncTrouble> {
        let of = |why, l: &HashSet<String>| (!l.is_empty()).then_some((why, l.len()));
        let (why, n) = of(NotSynced::NoRoom, &self.no_room)
            .or_else(|| of(NotSynced::Cut, &self.missing).filter(|_| self.cut))
            .or_else(|| of(NotSynced::Unreadable, &self.unreadable))?;
        Some(SyncTrouble {
            device: self.name.clone(),
            why,
            docs: n as u32,
        })
    }
}

/// What became of a document that came.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(super) enum Came {
    Well,
    NoRoom,
    Unreadable,
}

impl Exchange {
    pub fn state(&self) -> Syncing {
        let on_their_way = || self.rounds.iter().filter(|r| r.goes_on());
        let of = on_their_way().map(|r| r.of).sum::<usize>();
        let missing = on_their_way().map(|r| r.missing.len()).sum::<usize>();
        Syncing {
            done: (of - missing) as u32,
            of: of as u32,
            at: self.same.0,
            with: self.same.1.clone(),
            trouble: self.rounds.iter().rev().find_map(Round::trouble),
            joined: self.joined,
        }
    }

    /// The user has seen [`Syncing::joined`].
    pub fn seen(&mut self) {
        self.joined = 0;
    }

    /// Everything is looked through once more with `peers`.
    pub fn again(&mut self, peers: &[String]) -> Vec<Word> {
        peers.iter().map(|p| self.digest(p, true)).collect()
    }

    /// `peer` is out of reach.
    pub fn gone(&mut self, peer: &str) {
        self.coming.remove(peer);
        for r in self.rounds.iter_mut().filter(|r| r.peer == peer) {
            r.cut = !r.missing.is_empty();
        }
    }

    /// The number of the document waited for: when it stays the same for long, [`Exchange::silent`].
    pub fn awaited(&self) -> Option<u64> {
        self.rounds.iter().any(Round::goes_on).then_some(self.arrived)
    }

    /// Nothing came for long: a device that owes something is asked once more, and then not waited for. (What a device of
    /// before can't send, because it is too long for one word, is no trouble: it never said so.)
    pub fn silent(&mut self) -> Vec<Word> {
        let mut ask = Vec::new();
        for r in self.rounds.iter_mut().filter(|r| r.goes_on()) {
            if !r.asked {
                r.asked = true;
                ask.push(r.peer.clone());
            } else if self.long.contains(&r.peer) {
                r.cut = true;
            } else {
                r.missing.clear();
            }
        }
        self.again(&ask)
    }

    /// The digest of `from` came: what it has otherwise than here (`mine`: the hashes by the documents' names) is to come.
    pub(super) fn round(&mut self, from: &str, name: &str, theirs: &Value, mine: &HashMap<String, String>) {
        let known = |doc: &str| self.kinds.iter().any(|k| doc.starts_with(k.prefix()));
        let others = theirs.entries().iter().map(|(doc, _)| doc).filter(|doc| known(doc));
        let missing: HashSet<String> = others
            .filter(|doc| mine.get(*doc).is_none_or(|h| *h != theirs.text(doc)))
            .cloned()
            .collect();
        let at = self.rounds.iter().position(|r| r.peer == from);
        let asked = at
            .map(|i| self.rounds.remove(i))
            .is_some_and(|r| r.asked && r.goes_on());
        self.rounds.push(Round {
            peer: from.into(),
            name: name.into(),
            of: missing.len(),
            missing,
            no_room: HashSet::new(),
            unreadable: HashSet::new(),
            asked,
            cut: false,
        });
        self.all_here(from);
    }

    /// A document of a device that never said what it has: what comes is all there is to know of.
    pub(super) fn says_more(&mut self, from: &str, name: &str) {
        if self.rounds.iter().all(|r| r.peer != from) {
            self.rounds.push(Round {
                peer: from.into(),
                name: name.into(),
                missing: HashSet::new(),
                of: 0,
                no_room: HashSet::new(),
                unreadable: HashSet::new(),
                asked: false,
                cut: false,
            });
        }
    }

    pub(super) fn arrived(&mut self, from: &str, doc: &str, how: Came) {
        self.arrived += 1;
        for r in &mut self.rounds {
            if r.peer == from {
                r.missing.remove(doc);
                r.no_room.remove(doc);
                r.unreadable.remove(doc);
                match how {
                    Came::Well => {}
                    Came::NoRoom => _ = r.no_room.insert(doc.into()),
                    Came::Unreadable => _ = r.unreadable.insert(doc.into()),
                }
            }
        }
        self.all_here(from);
    }

    fn all_here(&mut self, from: &str) {
        let done = |r: &&Round| r.peer == from && r.missing.is_empty() && r.trouble().is_none();
        if let Some(r) = self.rounds.iter().find(done) {
            self.same = (self.home.now(), r.name.clone());
        }
    }
}
