//! The user's sign-ins from one device of the group to another by a six-digit code ([`crate::acct`]), over the way the two
//! have to each other already: no port is opened for it, and nothing is announced on the network.
//!
//! It begins on the device that gives, where the user picked what goes. A question there from another device ("may I have
//! them?") could not be believed: all of the group's words are sealed with one key, so any of its devices can say that it is
//! another. For the same reason the code is tried on one device only, and once: a device that is not the one the user
//! holds learns some of the code's bits from a try, and must have no second one.

use super::{Desk, Due, named, new_id};
use crate::acct::{self, Wiped};
use crate::hub::Heard;
use crate::pair::{self, CODE_MS};
use crate::wire::{ACCT, ACCT_DONE, Peer};
use siren_text::json::{Object, Value};
use siren_text::web::base64;
use std::collections::VecDeque;
use std::io::{self, Read, Write};
use std::sync::mpsc::{Receiver, SyncSender, sync_channel};
use std::time::Duration;

/// The device showing the code is looked for this long.
const LOOK_MS: i64 = 20_000;
/// The longest wait for the other device's next word.
const WORD: Duration = Duration::from_secs(15);
/// The other device says what became of the piece within this, or it is not known.
const DONE_MS: i64 = 60_000;
/// Words that wait to be read: the two speak in turns, so there is never more than one.
const WAITING: usize = 4;

/// This device gives.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub enum Passing {
    #[default]
    Idle,
    /// It shows `code` until `until` (the monotonic clock).
    Showing {
        code: String,
        until: i64,
    },
    /// The code was typed on another device, and the piece goes there.
    Going,
    /// What `name` says that it took, and what it could not.
    Done {
        name: String,
        took: Vec<String>,
        failed: Vec<String>,
    },
    /// It went to `name`, which said no more.
    Unsure {
        name: String,
    },
    Expired,
    /// Another code was typed, or one of the two went away. Nothing was given.
    Failed,
}

/// This device takes.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub enum Taking {
    #[default]
    Idle,
    /// Looking for the device that shows a code, or talking to it.
    Looking,
    /// The piece of `name` came, and the app has it.
    Came {
        name: String,
    },
    /// No device in reach shows a code: none was asked for one, or it is too old to know how.
    NotFound,
    /// More than one does: the code is tried on none of them.
    Several,
    /// The code was tried here before.
    Used,
    Failed,
}

/// The other half of an exchange that runs in a thread of its own.
struct Talk {
    with: Peer,
    /// What every word of it carries.
    id: String,
    hear: SyncSender<Vec<u8>>,
}

pub(super) struct Gift {
    no: u64,
    code: String,
    /// None: it went into the exchange.
    piece: Option<Wiped>,
    talk: Option<Talk>,
    /// It is with the other device.
    given: bool,
    /// What that said of it before this device knew that it was there.
    said: Option<(Vec<String>, Vec<String>)>,
}

pub(super) struct Want {
    no: u64,
    code: String,
    talk: Option<Talk>,
}

/// The codes tried on this device, for as long as one can be good.
#[derive(Default)]
pub(super) struct Tried(VecDeque<(String, i64)>);

impl Tried {
    fn is(&mut self, code: &str, now: i64) -> bool {
        self.0.retain(|(_, at)| now - at < CODE_MS);
        self.0.iter().any(|(c, _)| c == code)
    }
}

impl Desk {
    // ---- giving

    /// `piece` goes to the device on which the code shown here is typed.
    pub(super) fn pass_on(&mut self, piece: Wiped) {
        self.end_passing(Passing::Idle);
        self.last_acct += 1;
        let code = pair::make_code();
        self.passing = Passing::Showing {
            code: code.clone(),
            until: self.me.shell.clock() + CODE_MS,
        };
        self.gift = Some(Gift {
            no: self.last_acct,
            code,
            piece: Some(piece),
            talk: None,
            given: false,
            said: None,
        });
        // (only now: what goes is a reason of its own for the link to be up)
        self.wake();
        if self.hub.is_none() {
            return self.end_passing(Passing::Failed);
        }
        self.later(Due::PassExpired, CODE_MS);
        self.tell_of_me();
    }

    /// `from` has a code typed on it. One try: right or wrong, the code is gone with it.
    fn asked(&mut self, from: Peer, id: String, first: Vec<u8>) {
        let Some(g) = &mut self.gift else { return };
        let Some(piece) = g.piece.take() else { return };
        let (no, code) = (g.no, std::mem::take(&mut g.code));
        let (hear, heard) = sync_channel(WAITING);
        let _ = hear.try_send(first);
        let mut way = self.way(&from, &id, heard);
        if let Some(g) = &mut self.gift {
            g.talk = Some(Talk { with: from, id, hear });
        }
        self.passing = Passing::Going;
        self.cancel(Due::PassExpired);
        self.later(Due::PassUnsure, DONE_MS);
        let me = self.me.clone();
        let gives = move || {
            let ok = acct::give(&mut way, &code, piece.bytes()).is_ok();
            drop(piece);
            me.post(move |d| d.given(no, ok));
        };
        if named("siren-link-acct", gives).is_err() {
            self.end_passing(Passing::Failed);
        }
        self.tell_of_me();
    }

    fn given(&mut self, no: u64, ok: bool) {
        let Some(g) = self.gift.as_mut().filter(|g| g.no == no) else {
            return;
        };
        if !ok {
            return self.end_passing(Passing::Failed);
        }
        g.given = true;
        match g.said.take() {
            Some((took, failed)) => self.passed(took, failed),
            None => self.later(Due::PassUnsure, DONE_MS),
        }
    }

    fn passed(&mut self, took: Vec<String>, failed: Vec<String>) {
        let name = self.gift_name();
        self.end_passing(Passing::Done { name, took, failed });
    }

    fn gift_name(&self) -> String {
        let talk = self.gift.as_ref().and_then(|g| g.talk.as_ref());
        talk.map(|t| t.with.name.clone()).unwrap_or_default()
    }

    pub(super) fn end_passing(&mut self, how: Passing) {
        self.cancel(Due::PassExpired);
        self.cancel(Due::PassUnsure);
        self.passing = how;
        // (an exchange that goes on hears nothing any more, and ends)
        if self.gift.take().is_some() {
            self.tell_of_me();
        }
    }

    pub(super) fn pass_expired(&mut self) {
        self.end_passing(Passing::Expired);
    }

    pub(super) fn pass_unsure(&mut self) {
        let name = self.gift_name();
        self.end_passing(Passing::Unsure { name });
    }

    // ---- taking

    pub(super) fn take_over(&mut self, code: String) {
        self.end_taking(Taking::Idle);
        if self.tried.is(&code, self.me.shell.clock()) {
            self.taking = Taking::Used;
            return;
        }
        self.last_acct += 1;
        self.want = Some(Want {
            no: self.last_acct,
            code,
            talk: None,
        });
        self.taking = Taking::Looking;
        self.wake();
        if self.hub.is_none() {
            return self.end_taking(Taking::NotFound);
        }
        self.later(Due::TakeNotFound, LOOK_MS);
        self.look_for_giver();
    }

    /// The typed code is tried on the device that shows one, as soon as there is one.
    pub(super) fn look_for_giver(&mut self) {
        let Some(w) = self.want.as_ref().filter(|w| w.talk.is_none()) else {
            return;
        };
        let (no, code) = (w.no, w.code.clone());
        let mut givers = self.peers.iter().filter(|p| p.passing);
        let from = match (givers.next(), givers.next()) {
            (None, _) => return,
            (Some(p), None) => p.clone(),
            _ => return self.end_taking(Taking::Several),
        };
        self.cancel(Due::TakeNotFound);
        self.tried.0.push_back((code.clone(), self.me.shell.clock()));
        let (hear, heard) = sync_channel(WAITING);
        let id = new_id();
        let mut way = self.way(&from, &id, heard);
        if let Some(w) = &mut self.want {
            w.talk = Some(Talk { with: from, id, hear });
        }
        let me = self.me.clone();
        let takes = move || {
            let piece = acct::take(&mut way, &code).ok();
            me.post(move |d| d.piece_came(no, piece));
        };
        if named("siren-link-acct", takes).is_err() {
            self.end_taking(Taking::Failed);
        }
    }

    fn piece_came(&mut self, no: u64, piece: Option<Wiped>) {
        let Some(t) = self.want.as_ref().filter(|w| w.no == no).and_then(|w| w.talk.as_ref()) else {
            return;
        };
        let (from, id) = (t.with.clone(), t.id.clone());
        let Some(piece) = piece else {
            return self.end_taking(Taking::Failed);
        };
        self.end_taking(Taking::Came {
            name: from.name.clone(),
        });
        self.me.shell.sign_ins_came(from, &id, piece.bytes());
    }

    pub(super) fn end_taking(&mut self, how: Taking) {
        self.cancel(Due::TakeNotFound);
        self.taking = how;
        self.want = None;
    }

    pub(super) fn take_not_found(&mut self) {
        self.end_taking(Taking::NotFound);
    }

    /// The app put away what came from `to` in the exchange `id`: `took` and `failed` are names of kinds.
    pub(super) fn took(&mut self, to: &str, id: String, took: Vec<String>, failed: Vec<String>) {
        let names = |l: Vec<String>| Value::Array(l.into_iter().map(Value::from).collect());
        let body = Object::new()
            .put("t", id)
            .put("took", names(took))
            .put("failed", names(failed));
        self.talk(|h, now| h.send(to, ACCT_DONE, body, now));
    }

    // ---- both

    pub(super) fn acct_heard(&mut self, h: Heard) {
        match h {
            Heard::Acct { from, id, word } => {
                let talks = [
                    self.gift.as_ref().and_then(|g| g.talk.as_ref()),
                    self.want.as_ref().and_then(|w| w.talk.as_ref()),
                ];
                if let Some(t) = talks.into_iter().flatten().find(|t| t.id == id) {
                    // (more than it reads: no Siren's)
                    if t.with.id == from.id {
                        let _ = t.hear.try_send(word);
                    }
                } else {
                    self.asked(from, id, word);
                }
            }
            Heard::AcctDone { from, id, took, failed } => {
                let of = |t: &Talk| t.with.id == from.id && t.id == id;
                let Some(g) = self.gift.as_mut().filter(|g| g.talk.as_ref().is_some_and(of)) else {
                    return;
                };
                if g.given {
                    self.passed(took, failed);
                } else {
                    g.said = Some((took, failed));
                }
            }
            _ => {}
        }
    }

    /// Device `id` is in reach no more.
    pub(super) fn acct_gone(&mut self, id: &str) {
        let with = |t: &Option<Talk>| t.as_ref().is_some_and(|t| t.with.id == id);
        if self.want.as_ref().is_some_and(|w| with(&w.talk)) {
            self.end_taking(Taking::Failed);
        }
        match self.gift.as_ref().filter(|g| with(&g.talk)).map(|g| g.given) {
            Some(true) => self.pass_unsure(),
            Some(false) => self.end_passing(Passing::Failed),
            None => {}
        }
    }

    /// The link ends, or the Wi-Fi is gone.
    pub(super) fn acct_off(&mut self) {
        if self.gift.is_some() {
            self.end_passing(Passing::Failed);
        }
        if self.want.is_some() {
            self.end_taking(Taking::Failed);
        }
    }

    fn way(&self, to: &Peer, id: &str, heard: Receiver<Vec<u8>>) -> Way {
        let (me, to, id) = (self.me.clone(), to.id.clone(), id.to_owned());
        let say = move |m: &[u8]| {
            let (to, id, word) = (to.clone(), id.clone(), base64(m));
            me.post(move |d| {
                // (it was called off, or its time is over: the piece stays here)
                let talks = [
                    d.gift.as_ref().and_then(|g| g.talk.as_ref()),
                    d.want.as_ref().and_then(|w| w.talk.as_ref()),
                ];
                if talks.into_iter().flatten().any(|t| t.id == id) {
                    let body = Object::new().put("t", id).put("m", word);
                    d.talk(|h, now| h.send(&to, ACCT, body, now));
                }
            });
        };
        Way {
            say: Box::new(say),
            heard,
            rest: Vec::new(),
        }
    }
}

/// Tells the other device something.
type Say = Box<dyn Fn(&[u8]) + Send>;

/// The words of one exchange as a stream: what is written at once is one word.
struct Way {
    say: Say,
    heard: Receiver<Vec<u8>>,
    /// Of the last word, what was not read yet.
    rest: Vec<u8>,
}

impl Read for Way {
    fn read(&mut self, buf: &mut [u8]) -> io::Result<usize> {
        while self.rest.is_empty() {
            self.rest = self.heard.recv_timeout(WORD).map_err(|_| io::ErrorKind::TimedOut)?;
        }
        let n = buf.len().min(self.rest.len());
        buf[..n].copy_from_slice(&self.rest[..n]);
        self.rest.drain(..n);
        Ok(n)
    }
}

impl Write for Way {
    fn write(&mut self, buf: &[u8]) -> io::Result<usize> {
        (self.say)(buf);
        Ok(buf.len())
    }

    fn flush(&mut self) -> io::Result<()> {
        Ok(())
    }
}
