//! Which servers can't be had right now (docs/NETWORK_SOURCES_PLAN.md 4: their songs are dimmed and passed over). On Wi-Fi,
//! a cable or a VPN one short connection to the server's port says so, and the answer is used for [`FRESH_MS`]; on mobile
//! data alone no server is asked. The Wi-Fi's name is never read (that needs the location permission). A server not asked yet
//! counts as there.

use super::cache::Number;
use super::{Runner, Teller, locked};
use siren_sync::servers::Server;
use std::collections::{BTreeSet, HashMap};
use std::sync::{Arc, Mutex};

const FRESH_MS: i64 = 30_000;

pub(super) type Done = Box<dyn FnOnce() + Send>;

type Probe = dyn Fn(&str, i32) -> bool + Send + Sync;
type Tell = dyn Fn(&BTreeSet<String>) + Send + Sync;

pub(super) struct Reach {
    /// Runs the asking (it waits a moment for each server that isn't there).
    pub run: Runner,
    pub probe: Box<Probe>,
    pub clock: Number,
    /// The servers that can't be had, whenever that changed.
    pub tell: Box<Tell>,
    pub telling: Teller,
    pub state: Mutex<State>,
}

pub(super) struct State {
    down: BTreeSet<String>,
    /// When each server last answered or didn't (ms).
    asked: HashMap<String, i64>,
    /// The network the answers are of (None: none told yet).
    network: Option<String>,
    home: bool,
    /// Raised with every network change: an answer asked for on the one before is not kept.
    gen_: u32,
}

impl Default for State {
    fn default() -> State {
        State {
            down: BTreeSet::new(),
            asked: HashMap::new(),
            network: None,
            home: true,
            gen_: 0,
        }
    }
}

impl Reach {
    pub fn is_down(&self, id: &str) -> bool {
        locked(&self.state).down.contains(id)
    }

    /// Changes what is known; tells when other servers are away by it.
    fn change(&self, f: impl FnOnce(&mut State)) {
        self.telling.after(
            || {
                let mut s = locked(&self.state);
                let was = s.down.clone();
                f(&mut s);
                (s.down != was).then(|| s.down.clone())
            },
            |down| {
                if let Some(d) = down {
                    (self.tell)(&d);
                }
            },
        );
    }

    /// Asks the servers whose answer is older than [`FRESH_MS`] (all of them with `again`); `done` runs after them.
    pub fn check(self: &Arc<Self>, servers: Vec<Server>, again: bool, done: Done) {
        let now = (self.clock)();
        let mut due = Vec::new();
        let mut g = 0;
        self.change(|s| {
            g = s.gen_;
            if !s.home {
                s.down = servers.into_iter().map(|s| s.id).collect();
                return;
            }
            for v in servers {
                if again || s.asked.get(&v.id).is_none_or(|at| now - at >= FRESH_MS) {
                    s.asked.insert(v.id.clone(), now);
                    due.push(v);
                }
            }
        });
        if due.is_empty() {
            return;
        }
        let me = self.clone();
        (self.run)(Box::new(move || {
            for v in due {
                let there = (me.probe)(&v.host, v.port);
                me.change(|s| {
                    if g == s.gen_ {
                        s.set(&v.id, !there);
                    }
                });
            }
            done();
        }));
    }

    /// The phone is on `network` now (any word that differs between networks; None: on none); `home`: Wi-Fi, a cable or a
    /// VPN. True when that is a change: every server is then asked again, or all are away at once when not `home`.
    pub fn on_network(self: &Arc<Self>, network: Option<String>, home: bool, servers: Vec<Server>, done: Done) -> bool {
        {
            let mut s = locked(&self.state);
            if network.is_some() && s.network == network && s.home == home {
                return false;
            }
            s.network = network;
            s.home = home;
            s.gen_ += 1;
            s.asked.clear();
        }
        self.check(servers, false, done);
        true
    }

    /// The server did not answer while it was read.
    pub fn lost(&self, id: &str) {
        let now = (self.clock)();
        self.change(|s| {
            s.asked.insert(id.into(), now);
            s.set(id, true);
        });
    }

    /// The server was just connected to.
    pub fn found(&self, id: &str) {
        let now = (self.clock)();
        self.change(|s| {
            if s.home {
                s.asked.insert(id.into(), now);
                s.set(id, false);
            }
        });
    }

    /// The server was taken away or changed: nothing is known of it.
    pub fn forget(&self, id: &str) {
        self.change(|s| {
            s.asked.remove(id);
            if s.home {
                s.set(id, false);
            }
        });
    }
}

impl State {
    fn set(&mut self, id: &str, away: bool) {
        if away {
            self.down.insert(id.into());
        } else {
            self.down.remove(id);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::super::fake::Later;
    use super::*;
    use std::sync::atomic::{AtomicI64, AtomicU32, Ordering::*};

    const A: &str = "aaaaaaaa";
    const B: &str = "bbbbbbbb";

    struct Rig {
        r: Arc<Reach>,
        time: Arc<AtomicI64>,
        there: Arc<Mutex<Vec<&'static str>>>,
        asked: Arc<AtomicU32>,
        jobs: Later,
        told: Arc<Mutex<BTreeSet<String>>>,
    }

    fn rig(there: &[&'static str]) -> Rig {
        let (time, asked, jobs) = (
            Arc::new(AtomicI64::new(0)),
            Arc::new(AtomicU32::new(0)),
            Later::default(),
        );
        let there = Arc::new(Mutex::new(there.to_vec()));
        let told = Arc::new(Mutex::new(BTreeSet::new()));
        let (t, a, n, d) = (there.clone(), asked.clone(), time.clone(), told.clone());
        let r = Arc::new(Reach {
            run: jobs.runner(),
            probe: Box::new(move |h, _| {
                a.fetch_add(1, SeqCst);
                locked(&t).contains(&h)
            }),
            clock: Box::new(move || n.load(SeqCst)),
            tell: Box::new(move |s| locked(&d).clone_from(s)),
            telling: Teller::default(),
            state: Mutex::default(),
        });
        Rig {
            r,
            time,
            there,
            asked,
            jobs,
            told,
        }
    }

    fn servers() -> Vec<Server> {
        [(A, "nas"), (B, "pc")]
            .map(|(id, host)| Server {
                id: id.into(),
                host: host.into(),
                port: 445,
                ..Server::default()
            })
            .into()
    }

    impl Rig {
        fn check(&self, again: bool) {
            self.r.check(servers(), again, Box::new(|| {}));
        }
        fn network(&self, n: &str, home: bool) -> bool {
            self.r.on_network(Some(n.into()), home, servers(), Box::new(|| {}))
        }
        fn down(&self) -> Vec<String> {
            let l: Vec<_> = locked(&self.r.state).down.iter().cloned().collect();
            assert_eq!(l, locked(&self.told).iter().cloned().collect::<Vec<_>>());
            l
        }
        fn asked(&self) -> u32 {
            self.asked.load(SeqCst)
        }
        fn at(&self, ms: i64) {
            self.time.store(ms, SeqCst);
        }
    }

    #[test]
    fn an_answer_is_used_for_half_a_minute() {
        let r = rig(&["nas"]);
        r.check(false);
        assert!(r.down().is_empty(), "not asked yet: there");
        r.jobs.run();
        assert_eq!(r.down(), [B]);
        r.at(29_000);
        r.check(false);
        r.jobs.run();
        assert_eq!(r.asked(), 2);
        *locked(&r.there) = vec!["nas", "pc"];
        r.at(31_000);
        r.check(false);
        r.jobs.run();
        assert_eq!(r.asked(), 4);
        assert!(r.down().is_empty());
        r.check(true);
        r.jobs.run();
        assert_eq!(r.asked(), 6);
    }

    #[test]
    fn outside_every_server_is_away_without_being_asked() {
        let r = rig(&["nas"]);
        assert!(r.network("cell", false));
        r.jobs.run();
        assert_eq!((r.down(), r.asked()), (vec![A.into(), B.into()], 0));
        r.check(true);
        r.r.found(A);
        r.jobs.run();
        assert_eq!((r.down(), r.asked()), (vec![A.into(), B.into()], 0));
        // (home again)
        let done = Arc::new(AtomicU32::new(0));
        let d = done.clone();
        let count = Box::new(move || {
            d.fetch_add(1, SeqCst);
        });
        assert!(r.r.on_network(Some("wifi".into()), true, servers(), count));
        r.jobs.run();
        assert_eq!((r.down(), done.load(SeqCst)), (vec![B.into()], 1));
        assert!(!r.network("wifi", true), "the same network told again");
    }

    #[test]
    fn an_answer_from_the_network_before_is_not_kept() {
        let r = rig(&["nas", "pc"]);
        r.network("wifi", true);
        r.network("cell", false);
        r.jobs.run();
        assert_eq!(r.down(), [A, B]);
    }

    #[test]
    fn a_server_that_stops_answering_is_away_until_it_is_asked_again() {
        let r = rig(&["nas", "pc"]);
        r.check(false);
        r.jobs.run();
        r.at(10_000);
        r.r.lost(A);
        assert_eq!(r.down(), [A]);
        r.at(41_000);
        r.check(false);
        r.jobs.run();
        assert!(r.down().is_empty());
        r.r.lost(A);
        r.r.forget(A);
        assert!(r.down().is_empty());
    }
}
