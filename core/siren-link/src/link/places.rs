//! Devices of the group reached without their names being found: some Wi-Fi hides them from each other. Where each was dialled
//! last is kept and tried while it is not in reach, and the user may type where one is. An address proves nothing by itself:
//! who answers there has the group's key, or is not heard ([`crate::hub`]).

use super::{Desk, Due, named};
use crate::hub::Way;
use crate::net::dial;
use crate::wire::valid_id;
use siren_text::json::{Object, Value, object};
use std::collections::BTreeMap;
use std::net::SocketAddr;
use std::sync::Arc;

/// Who answers at a typed address has this long to say that it is of the group.
pub const PROVE_MS: i64 = 10_000;
/// With the app off the screen only every so many-th tick dials where a device was.
pub(super) const SELDOM: u32 = 4;
/// More devices than anyone has.
const MOST: usize = 32;

/// What became of the address the user typed.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub enum Typed {
    #[default]
    Idle,
    Trying,
    /// The device that is there, by its name.
    Reached(String),
    /// Nobody of the group answered there.
    Failed,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(super) struct Place {
    pub at: SocketAddr,
    /// The user typed it here: this device dials, whichever of the two would otherwise.
    pub typed: bool,
    /// It can be reached there also while nobody uses it. It may sleep then and dial nobody, so this device dials when the
    /// other does not.
    pub stays: bool,
}

/// As [`super::Shell::keep_places`] has them, for one group.
#[derive(Debug, Default, PartialEq, Eq)]
pub(super) struct Places {
    group: String,
    /// Where this device listened last: there the others look for it.
    pub port: u16,
    of: BTreeMap<String, Place>,
}

impl Places {
    pub fn read(text: &str, group: &str) -> Self {
        let none = Self {
            group: group.to_owned(),
            ..Self::default()
        };
        let Some(o) = object(text).ok().filter(|o| o.text("g") == group) else {
            return none;
        };
        let place = |id: &String, p: &Value| {
            let at = p.text("at").parse().ok().filter(|_| valid_id(id))?;
            let typed = p.bool("typed", false);
            let stays = p.bool("stays", false);
            Some((id.clone(), Place { at, typed, stays }))
        };
        let all = o.child("of").map(|of| of.entries().to_vec()).unwrap_or_default();
        Self {
            port: u16::try_from(o.int("port", 0)).unwrap_or(0),
            of: all.iter().filter_map(|(id, p)| place(id, p)).collect(),
            ..none
        }
    }

    pub fn written(&self) -> String {
        let one = |p: &Place| {
            let o = Object::new().put("at", p.at.to_string()).put("typed", p.typed);
            o.put_if(p.stays, "stays", true)
        };
        let of = self.of.iter().fold(Object::new(), |o, (id, p)| o.put(id, one(p)));
        let all = Object::new()
            .put("g", &*self.group)
            .put("port", i64::from(self.port))
            .put("of", of);
        Value::from(all).written()
    }

    pub fn of(&self, id: &str) -> Option<Place> {
        self.of.get(id).copied()
    }

    pub fn ids(&self) -> impl Iterator<Item = &String> {
        self.of.keys()
    }

    /// Device `id` was reached there. Whoever was there before is not.
    fn put(&mut self, id: &str, p: Place) {
        self.of.retain(|other, q| other == id || q.at != p.at);
        self.of.insert(id.to_owned(), p);
        while self.of.len() > MOST {
            self.of.pop_first();
        }
    }
}

/// An address and a port, as the settings page shows them; no names.
pub fn address(typed: &str) -> Option<SocketAddr> {
    let at: SocketAddr = typed.trim().parse().ok()?;
    (at.port() != 0 && !at.ip().is_unspecified() && !at.ip().is_multicast()).then_some(at)
}

impl Desk {
    pub(super) fn keep_places(&self) {
        self.me.shell.keep_places(&self.places.written());
    }

    /// The user typed where a device is.
    pub(super) fn try_at(&mut self, to: SocketAddr) {
        self.wake();
        self.trying = Some((to, None));
        self.typed_at = Typed::Trying;
        self.later(Due::NotThere, PROVE_MS);
        let Some(n) = &self.net else {
            self.try_failed(to, None);
            return;
        };
        let (me, run) = (self.me.clone(), Arc::downgrade(&n.lines));
        let calls = move || {
            let s = dial(to);
            me.post(move |d| match s {
                Ok(s) if d.net.as_ref().is_some_and(|n| n.is(&run)) => {
                    d.open(s, Vec::new(), Some(to), None);
                    if let Some((_, way)) = d.trying.as_mut().filter(|t| t.0 == to) {
                        *way = Some(d.last_way);
                    }
                }
                _ => d.try_failed(to, None),
            });
        };
        if named("siren-link-dial", calls).is_err() {
            self.try_failed(to, None);
        }
    }

    /// Nobody of the group is at `to`, or the connection `way` there closed. (Not one from before the address was typed: a
    /// device in reach hangs up on that when it hears of the new one.)
    pub(super) fn try_failed(&mut self, to: SocketAddr, way: Option<Way>) {
        if self.trying == Some((to, way)) {
            self.trying = None;
            self.typed_at = Typed::Failed;
            self.cancel(Due::NotThere);
        }
    }

    /// `id` proved on `way` that it is of the group.
    pub(super) fn reached(&mut self, id: &str, way: Way) {
        let Some(at) = self.net.as_ref().and_then(|n| n.dialled.get(&way).copied()) else {
            return;
        };
        let typed = self.trying.is_some_and(|t| t.0 == at);
        if typed {
            self.trying = None;
            self.cancel(Due::NotThere);
            let name = self.hub.as_ref().and_then(|h| h.peer(id)).map(|p| p.name.clone());
            self.typed_at = Typed::Reached(name.unwrap_or_default());
        }
        let before = self.places.of(id);
        let typed = typed || before.is_some_and(|p| p.typed && p.at == at);
        self.is_at(
            id,
            Place {
                at,
                typed,
                ..before.unwrap_or(Place {
                    at,
                    typed,
                    stays: false,
                })
            },
        );
    }

    fn is_at(&mut self, id: &str, p: Place) {
        if self.places.of(id) != Some(p) {
            self.places.put(id, p);
            self.keep_places();
        }
    }

    /// The devices in reach that can be dialled while nobody uses them are known by their places, also those that dialled
    /// this one.
    pub(super) fn who_stays(&mut self) {
        let (Some(n), Some(h)) = (&self.net, &self.hub) else {
            return;
        };
        let mut all = Vec::new();
        for p in &self.peers {
            let Some(way) = h.way_to(&p.id) else { continue };
            let before = self.places.of(&p.id);
            let came = n.guests.get(&way).filter(|_| p.stays != 0);
            let at = came
                .map(|g| SocketAddr::new(g.from(), p.stays))
                .or(before.map(|b| b.at));
            if let Some(at) = at {
                let typed = before.is_some_and(|b| b.typed && b.at == at);
                let stays = p.stays != 0;
                all.push((p.id.clone(), Place { at, typed, stays }));
            }
        }
        for (id, p) in all {
            self.is_at(&id, p);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn places_are_read_as_they_were_written_and_only_for_their_group() {
        let mut p = Places::read("", "group1");
        p.port = 41_234;
        let at = |s: &str, typed| Place {
            at: address(s).unwrap(),
            typed,
            stays: typed,
        };
        p.put("aaaaaaaa1", at("192.168.0.5:40000", false));
        p.put("bbbbbbbb2", at("[fe80::1%3]:40001", true));
        assert_eq!(Places::read(&p.written(), "group1"), p);
        assert_eq!(Places::read(&p.written(), "group2").ids().count(), 0);
        // another device has that address now
        p.put("cccccccc3", at("192.168.0.5:40000", false));
        assert_eq!((p.of("aaaaaaaa1"), p.ids().count()), (None, 2));
        assert_eq!(
            Places::read(r#"{"g":"g","of":{"x":1,"aaaaaaaa1":{"at":"here"}}}"#, "g")
                .ids()
                .count(),
            0
        );
    }

    #[test]
    fn an_address_is_numbers_and_a_port() {
        assert!(address(" 192.168.0.12:41234 ").is_some() && address("[fe80::1%2]:5").is_some());
        for none in [
            "",
            "192.168.0.12",
            "192.168.0.12:0",
            "0.0.0.0:5",
            "224.0.0.1:5",
            "my-pc:41234",
            "192.168.0.300:1",
        ] {
            assert_eq!(address(none), None, "{none}");
        }
    }
}
