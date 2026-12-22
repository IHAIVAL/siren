//! What plays, what comes next, and what every button means (docs/RUST_PC_PLAN.md, RC4). The device it runs on does as it is
//! asked through a [`Shell`] and tells what happened; the state every screen draws from is the [`Store`]'s.

pub mod list;
pub mod mixed;
mod phone;
mod shell;
pub mod song;
pub mod spotify;
pub mod state;
mod store;

pub use phone::{Focus, FocusAction, focus_action};
pub use shell::{Curve, Look, Setting, Settings, Shell};
pub use store::{Store, Watcher};

use phone::Phone;
use song::PhoneSong;
use state::Quality;
use std::collections::{HashMap, VecDeque};
use std::sync::atomic::{AtomicBool, Ordering::*};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError, TryLockError};

/// What is left to do once the brain is at rest again.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Flow {
    Done,
    /// The playing song is over: the sleep timer may have waited for that.
    Over,
    /// The song is over and nothing followed by itself: another queue may take its end.
    AskEnded,
}

/// What was put off by [`Shell::later`].
#[derive(Clone, Copy)]
pub(crate) enum Due {
    Watch {
        generation: u32,
        v: u64,
        last: i64,
        still: i32,
    },
    Tick,
    FadeOver(u32),
    FadedOut {
        v: u64,
        generation: u32,
    },
}

pub struct Brain {
    pub(crate) shell: Arc<dyn Shell>,
    pub(crate) store: Arc<Store>,
    pub(crate) phone: Phone,
    seen: Arc<Seen>,
    due: HashMap<u64, Due>,
    last_token: u64,
}

impl Brain {
    pub(crate) fn later(&mut self, ms: i64, what: Due) {
        self.last_token += 1;
        self.due.insert(self.last_token, what);
        self.shell.later(ms, self.last_token);
    }

    /// What may be asked at any time is kept beside the brain.
    pub(crate) fn publish(&self) {
        let p = &self.phone;
        self.seen.active.store(p.active, Release);
        self.seen.resume_on_gain.store(p.resume_on_gain, Release);
        let mut q = hold(&self.seen.queue);
        if !Arc::ptr_eq(&q.0, &p.queue) || q.1 != p.index {
            *q = (p.queue.clone(), p.index);
        }
    }
}

#[derive(Default)]
struct Seen {
    active: AtomicBool,
    resume_on_gain: AtomicBool,
    queue: Mutex<(Arc<Vec<Arc<PhoneSong>>>, usize)>,
}

fn hold<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

type Job = Box<dyn FnOnce(&mut Brain) -> Flow + Send>;

/// The brain as the app calls it. One call is done after the other: one that comes from inside another (the shell answers at
/// once, a screen follows the state) waits until that is over, and never blocks.
pub struct Player {
    brain: Mutex<Brain>,
    jobs: Mutex<VecDeque<Job>>,
    shell: Arc<dyn Shell>,
    store: Arc<Store>,
    seen: Arc<Seen>,
}

impl Player {
    pub fn new(shell: Arc<dyn Shell>, store: Arc<Store>) -> Self {
        let seen = Arc::<Seen>::default();
        let brain = Brain {
            shell: shell.clone(),
            store: store.clone(),
            phone: Phone::new(),
            seen: seen.clone(),
            due: HashMap::new(),
            last_token: 0,
        };
        Self {
            brain: Mutex::new(brain),
            jobs: Mutex::default(),
            shell,
            store,
            seen,
        }
    }

    pub fn run(&self, job: impl FnOnce(&mut Brain) + Send + 'static) {
        self.flow(move |b| {
            job(b);
            Flow::Done
        });
    }

    pub fn flow(&self, job: impl FnOnce(&mut Brain) -> Flow + Send + 'static) {
        hold(&self.jobs).push_back(Box::new(job));
        self.work();
    }

    /// Does what waits, unless that is being done.
    fn work(&self) {
        while !hold(&self.jobs).is_empty() {
            let left = {
                let mut b = match self.brain.try_lock() {
                    Ok(b) => b,
                    Err(TryLockError::Poisoned(b)) => b.into_inner(),
                    Err(TryLockError::WouldBlock) => return,
                };
                let Some(job) = hold(&self.jobs).pop_front() else {
                    continue;
                };
                let left = job(&mut b);
                b.publish();
                left
            };
            match left {
                Flow::Done => {}
                Flow::Over => {
                    let stop = self.shell.end_of_song();
                    self.next_job(move |b| b.phone_over(stop));
                }
                Flow::AskEnded => {
                    if !self.shell.ended() {
                        self.next_job(Brain::phone_go_on);
                    }
                }
            }
        }
    }

    fn next_job(&self, job: impl FnOnce(&mut Brain) -> Flow + Send + 'static) {
        hold(&self.jobs).push_front(Box::new(job));
    }

    // ---- what the shell answers

    pub fn due(&self, token: u64) {
        self.flow(move |b| {
            match b.due.remove(&token) {
                None => {}
                Some(Due::Watch {
                    generation,
                    v,
                    last,
                    still,
                }) => return b.watch_due(generation, v, last, still),
                Some(Due::Tick) => b.tick(),
                Some(Due::FadeOver(g)) => b.fade_over(g),
                Some(Due::FadedOut { v, generation }) => b.faded_out(v, generation),
            }
            Flow::Done
        });
    }

    pub fn prepared(&self, voice: u64) {
        self.run(move |b| b.phone_prepared(voice));
    }

    pub fn completed(&self, voice: u64) {
        self.flow(move |b| b.phone_completed(voice));
    }

    pub fn failed(&self, voice: u64) {
        self.flow(move |b| b.phone_failed(voice));
    }

    pub fn radio(&self, ticket: u64, songs: Vec<PhoneSong>, cont: Option<String>) {
        self.flow(move |b| b.phone_radio(ticket, songs, cont));
    }

    /// The gains asked for by [`Shell::read_gains`] are there, or one of their settings changed.
    pub fn apply(&self) {
        self.run(|b| b.phone_apply());
    }

    pub fn quality(&self, track_id: String, q: Option<Quality>) {
        self.run(move |b| b.phone_quality(&track_id, q));
    }

    // ---- what may be asked at any time, from inside a call too

    /// The song the player shows is this device's player's.
    pub fn phone_owns(&self) -> bool {
        self.phone_active()
            && self
                .store
                .with(|s| s.track.as_ref().is_some_and(|t| state::on_phone_player(&t.id)))
    }

    pub fn phone_active(&self) -> bool {
        self.seen.active.load(Acquire)
    }

    pub fn resumes_on_gain(&self) -> bool {
        self.seen.resume_on_gain.load(Acquire)
    }

    /// This device's queue and where it is.
    pub fn phone_queue(&self) -> (Arc<Vec<Arc<PhoneSong>>>, usize) {
        hold(&self.seen.queue).clone()
    }
}
