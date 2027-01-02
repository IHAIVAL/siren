//! What the settings page says of a device of the group that is not in reach.

use super::{Desk, Due};
use std::collections::{HashMap, HashSet};

/// So long a device that went, or whose name was just found, is taken for one that will be there in a moment; and after so
/// long without it a device is not to be found here.
pub const LOOK_MS: i64 = 30_000;

pub(super) struct Reach {
    /// The devices that may be there in a moment, and since when.
    coming: HashMap<String, i64>,
    /// The link has looked since then.
    from: i64,
    wifi: bool,
}

impl Default for Reach {
    fn default() -> Self {
        Self {
            coming: HashMap::new(),
            from: 0,
            wifi: true,
        }
    }
}

impl Reach {
    pub(super) fn coming(&self, clock: i64) -> Vec<String> {
        let soon = self.coming.iter().filter(|(_, at)| clock - **at < LOOK_MS);
        let mut all: Vec<_> = soon.map(|(id, _)| id.clone()).collect();
        all.sort();
        all
    }

    pub(super) fn looked(&self, clock: i64) -> bool {
        self.wifi && clock - self.from >= LOOK_MS
    }

    pub(super) fn wifi(&self) -> bool {
        self.wifi
    }

    /// Until what it says is another by time alone.
    fn left(&self, clock: i64) -> Option<i64> {
        let since = self.coming.values().chain([&self.from]);
        since.map(|at| at + LOOK_MS - clock).filter(|ms| *ms > 0).min()
    }
}

impl Desk {
    /// The link starts to look, or looks anew.
    pub(super) fn looks_from_now(&mut self, wifi: bool) {
        self.reach.from = self.me.shell.clock();
        self.reach.wifi = wifi;
        self.reach_later();
    }

    pub(super) fn comes(&mut self, id: String) {
        self.reach.coming.insert(id, self.me.shell.clock());
        self.reach_later();
    }

    /// `before`: the devices that were in reach.
    pub(super) fn who_went(&mut self, before: &[crate::wire::Peer]) {
        let now: HashSet<&str> = self.peers.iter().map(|p| &*p.id).collect();
        self.reach.coming.retain(|id, _| !now.contains(&**id));
        let went = before.iter().filter(|p| !now.contains(&*p.id));
        for id in went.map(|p| p.id.clone()).collect::<Vec<_>>() {
            self.comes(id);
        }
    }

    /// (every job tells the page what there is to see: this one only comes at the right time)
    pub(super) fn reach_later(&mut self) {
        let clock = self.me.shell.clock();
        self.reach.coming.retain(|_, at| clock - *at < LOOK_MS);
        if let Some(ms) = self.reach.left(clock).filter(|_| self.hub.is_some()) {
            self.later(Due::Reach, ms);
        }
    }
}
