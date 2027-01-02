//! The group's secret from one device to another by a six-digit code ([`crate::pair`]): the one showing it listens, the other
//! looks for it.

use super::{Desk, Due, Pairing, Service, named};
use crate::net::{Door, dial};
use crate::{code, pair};
use std::io;
use std::net::TcpStream;
use std::time::Duration;

/// The device showing the code is looked for this long.
const LOOK_MS: i64 = 20_000;
/// The longest wait for the other device's next word.
const WORD: Duration = Duration::from_secs(15);

impl Desk {
    pub(super) fn show_code(&mut self) {
        self.end_pairing();
        let secret = self.me.shell.secret().unwrap_or_else(|| {
            let s = code::new_secret();
            self.keep(&s);
            s.to_vec()
        });
        let shown = pair::make_code();
        self.last_pair += 1;
        let no = self.last_pair;
        let door = Door::open(0).ok();
        self.pair = Some((no, door.clone()));
        self.pairing = Pairing::Showing {
            code: shown.clone(),
            until: self.me.shell.clock() + pair::CODE_MS,
        };
        self.later(Due::PairExpired, pair::CODE_MS);
        if let Some(d) = &door {
            let name = format!("sirenpair-{}", self.me.my_id);
            self.me.shell.announce(Service::Pairing, &name, d.port);
        }
        let me = self.me.clone();
        let host = move || {
            let ok = door.is_some_and(|d| {
                let s = d.accept().map(|(s, _)| s);
                // (one try: no other device can use the code while this one does, or after it)
                d.shut();
                s.is_some_and(|mut s| slow(&s).is_ok() && pair::host(&mut s, &shown, &secret).is_ok())
            });
            me.post(move |d| {
                if d.pair.as_ref().is_some_and(|(n, _)| *n == no) {
                    d.pairing_over(if ok {
                        Pairing::Done { added: true }
                    } else {
                        Pairing::Failed
                    });
                }
            });
        };
        if named("siren-pair-host", host).is_err() {
            self.pairing_over(Pairing::Failed);
        }
    }

    pub(super) fn join(&mut self, code: String) {
        self.end_pairing();
        self.last_pair += 1;
        self.pair = Some((self.last_pair, None));
        self.pairing = Pairing::Joining;
        self.exchanging = false;
        self.typed = code;
        self.later(Due::PairNotFound, LOOK_MS);
        self.me.shell.look(Service::Pairing);
    }

    pub(super) fn pair_found(&mut self, name: String) {
        let Some((no, None)) = self.pair else { return };
        if self.exchanging || !name.starts_with("sirenpair-") {
            return;
        }
        self.exchanging = true;
        let (me, code) = (self.me.clone(), self.typed.clone());
        let joins = move || {
            let to = me.resolve(Service::Pairing, &name);
            let secret = to.and_then(|to| {
                let mut s = dial(to).ok()?;
                slow(&s).ok()?;
                pair::join(&mut s, &code).ok()
            });
            me.post(move |d| {
                if d.pair.as_ref().is_none_or(|(n, _)| *n != no) {
                    return;
                }
                match secret {
                    None => d.pairing_over(Pairing::Failed),
                    Some(s) => {
                        d.pairing_over(Pairing::Done { added: false });
                        d.keep(&s);
                    }
                }
            });
        };
        if named("siren-pair-join", joins).is_err() {
            self.pairing_over(Pairing::Failed);
        }
    }

    pub(super) fn pairing_over(&mut self, how: Pairing) {
        self.cancel(Due::PairExpired);
        self.cancel(Due::PairNotFound);
        if let Some((_, door)) = self.pair.take() {
            self.me.shell.quiet(Service::Pairing);
            if let Some(d) = door {
                d.shut();
            }
        }
        self.pairing = how;
    }

    /// The page was left, the link switched off, or a new try begins.
    pub(super) fn end_pairing(&mut self) {
        self.pairing_over(Pairing::Idle);
    }

    /// `secret` is this device's group now: the link starts again with it.
    pub(super) fn keep(&mut self, secret: &[u8]) {
        self.me.shell.keep_secret(secret);
        self.stop();
        self.wake();
    }
}

fn slow(s: &TcpStream) -> io::Result<()> {
    s.set_read_timeout(Some(WORD))?;
    s.set_write_timeout(Some(WORD))
}
