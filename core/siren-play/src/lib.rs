//! What plays, what comes next, and what every button means (docs/RUST_PC_PLAN.md, RC4). The device it runs on does as it is
//! asked through a [`Shell`] and tells what happened; the state every screen draws from is the [`Store`]'s.

mod aside;
mod book;
mod came;
pub mod device_names;
pub mod host;
pub mod known;
pub mod list;
pub mod mixed;
mod phone;
mod put_by;
pub mod resolve;
mod router;
mod shared;
mod shell;
mod sleep;
pub mod song;
pub mod spotify;
pub mod spotify_answers;
mod stand_in;
pub mod state;
mod store;

pub use came::{Order, Stand};
pub use phone::{Focus, FocusAction, RADIO_PREFIX, focus_action};
pub use router::unplug_pauses_spotify;
pub use shared::{Added, More, Shared, entry_of, places_in};
pub use shell::{Curve, Look, Setting, Settings, Shell};
pub use sleep::fade_level;
pub use stand_in::{answers, nameless, stand_in_place};
pub use store::{Names, Store, Watcher};

use book::Book;
use came::Came;
use host::{Host, Nobody};
use known::{Found, Known};
use list::{ListFallback, SpotifyList};
use mixed::Mixed;
use phone::Phone;
use shared::Question;
use siren_sync::Entry;
use sleep::Sleep;
use song::PhoneSong;
use spotify::{Problem, Spotify};
use stand_in::StandIn;
use state::Quality;
use std::collections::{HashMap, VecDeque};
use std::sync::atomic::{AtomicBool, AtomicI64, AtomicU64, Ordering::*};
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
    SleepFade(u32),
    SleepLook(u32),
    FullLevel,
    QueueLook(u32),
    TakeBack,
    LateLook,
}

pub struct Brain {
    pub(crate) shell: Arc<dyn Shell>,
    pub(crate) store: Arc<Store>,
    pub(crate) book: Book,
    pub(crate) phone: Phone,
    /// The Spotify list playing, and what YouTube Music plays of it.
    pub(crate) list: ListFallback,
    pub(crate) stand_in: StandIn,
    /// The shared playlist playing.
    pub(crate) mixed: Mixed,
    pub(crate) questions: HashMap<u64, Question>,
    pub(crate) sleep: Sleep,
    /// The song that stopped for the preview feed.
    pub(crate) aside: Option<String>,
    seen: Arc<Seen>,
    due: HashMap<u64, Due>,
    pub(crate) last_token: u64,
    /// What another device handed over is being started.
    pub(crate) from_afar: bool,
    /// The list it handed over, while that is what plays.
    pub(crate) came: Option<Came>,
    /// What played here before this device followed another one.
    pub(crate) put_by: Option<put_by::PutBy>,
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
        if !Arc::ptr_eq(&q.songs, &p.queue) || q.index != p.index || !Arc::ptr_eq(&q.picked, &p.original) {
            *q = PhoneList {
                songs: p.queue.clone(),
                index: p.index,
                picked: p.original.clone(),
            };
        }
        drop(q);
        self.seen.sleep_at.store(self.sleep.ends_at, Release);
        self.seen.sleep_at_end.store(self.sleep.end_of_song, Release);
        let mut list = hold(&self.seen.list);
        if let Some(l) = self.list.seen(&list) {
            *list = l;
        }
        drop(list);
        let mut shared = hold(&self.seen.shared);
        if !shared.is_of(&self.mixed) {
            *shared = Shared::of(&self.mixed);
        }
    }
}

/// This device's queue.
#[derive(Clone, Default)]
pub struct PhoneList {
    /// Its songs in the order they play.
    pub songs: Arc<Vec<Arc<PhoneSong>>>,
    pub index: usize,
    /// And in the order they were picked in: another one while it is shuffled.
    pub picked: Arc<Vec<Arc<PhoneSong>>>,
}

#[derive(Default)]
struct Seen {
    active: AtomicBool,
    resume_on_gain: AtomicBool,
    queue: Mutex<PhoneList>,
    sleep_at: AtomicI64,
    sleep_at_end: AtomicBool,
    /// How many times something was started here.
    starts: AtomicU64,
    /// How many of those were another list.
    lists: AtomicU64,
    /// And paused.
    pauses: AtomicU64,
    shared: Mutex<Shared>,
    list: Mutex<SpotifyList>,
    /// See [`Player::on_came_to_remote`].
    came_to_remote: Mutex<Option<Arc<dyn Fn() + Send + Sync>>>,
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
            book: Book {
                shell: shell.clone(),
                store: store.clone(),
                host: Arc::new(Nobody),
                known: Arc::default(),
                spotify: None,
            },
            phone: Phone::new(),
            list: ListFallback::default(),
            stand_in: StandIn::default(),
            mixed: Mixed::default(),
            questions: HashMap::new(),
            sleep: Sleep::default(),
            aside: None,
            seen: seen.clone(),
            due: HashMap::new(),
            last_token: 0,
            from_afar: false,
            came: None,
            put_by: None,
        };
        Self {
            brain: Mutex::new(brain),
            jobs: Mutex::default(),
            shell,
            store,
            seen,
        }
    }

    /// `f` is told when Spotify plays on this device, started there from another one, while it is another Siren's remote: the
    /// sound is here then, and [`Brain::spotify_came`] is for who ends that.
    pub fn on_came_to_remote(&self, f: impl Fn() + Send + Sync + 'static) {
        *hold(&self.seen.came_to_remote) = Some(Arc::new(f));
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
                    self.next_job(move |b| {
                        let stop = b.sleep_takes_end() || stop;
                        b.phone_over(stop)
                    });
                }
                Flow::AskEnded => {
                    if !self.shell.ended() {
                        self.next_job(|b| {
                            if !b.takes_end() {
                                b.phone_go_on();
                            }
                            Flow::Done
                        });
                    }
                }
            }
        }
    }

    fn next_job(&self, job: impl FnOnce(&mut Brain) -> Flow + Send + 'static) {
        hold(&self.jobs).push_front(Box::new(job));
    }

    /// The players and the app are there: Spotify's, what is known of its songs, and the app around them.
    pub fn join(self: &Arc<Self>, spotify: Arc<Spotify>, known: Arc<Known>, host: Arc<dyn Host>) {
        let me = Arc::downgrade(self);
        spotify.on_outside(move |came| {
            if let Some(p) = me.upgrade() {
                p.run(if came {
                    Brain::spotify_came
                } else {
                    Brain::phone_undisturbed
                });
            }
        });
        self.run(move |b| {
            b.book.spotify = Some(spotify);
            b.book.known = known;
            b.book.host = host;
        });
    }

    // ---- what the app answers

    /// The answer to [`Host::look_up`].
    pub fn looked_up(&self, ticket: u64, found: Found) {
        self.run(move |b| {
            if let Some(found) = b.shared_looked_up(ticket, found) {
                b.looked_up(ticket, found);
            }
        });
    }

    /// The answer to [`Host::name_place`].
    pub fn place_named(&self, ticket: u64, name: String, art: Option<String>) {
        self.run(move |b| b.place_named(ticket, name, art));
    }

    /// The answer to [`Host::find_on_spotify`].
    pub fn found_on_spotify(&self, ticket: u64, same: Option<Entry>) {
        self.run(move |b| b.found_on_spotify(ticket, same));
    }

    /// The answer to [`Host::confirm`].
    pub fn answered(&self, ticket: u64, yes: bool) {
        self.run(move |b| b.answered(ticket, yes));
    }

    /// Spotify could not do what was asked: YouTube Music plays the song, or the app says so.
    pub fn problem(&self, p: Problem) {
        self.run(move |b| {
            if !b.refused(&p) {
                b.book.host.problem(p);
            }
        });
    }

    /// A song plays in another's place now (폴백 모드's, or a shared playlist's). Waits for the brain, as
    /// [`Player::stand_in_list`].
    pub fn standing_in(&self) -> bool {
        let b = self.brain.lock().unwrap_or_else(PoisonError::into_inner);
        b.stand_in_now().is_some() || (b.mixed.is_active() && b.mixed.standing_in().is_some())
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
                Some(Due::TakeBack) => b.take_back(),
                Some(Due::LateLook) => b.late_look(),
                Some(Due::FadedOut { v, generation }) => b.faded_out(v, generation),
                Some(Due::SleepFade(set)) => b.sleep_fade(set),
                Some(Due::SleepLook(set)) => b.sleep_look(set),
                Some(Due::FullLevel) => b.level(1.0),
                Some(Due::QueueLook(g)) => b.queue_look(g),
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
        self.run(move |b| b.phone_radio(ticket, songs, cont));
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
        let q = self.phone_list();
        (q.songs, q.index)
    }

    /// The same, with the order it was picked in.
    pub fn phone_list(&self) -> PhoneList {
        hold(&self.seen.queue).clone()
    }

    /// The shared playlist playing.
    pub fn shared(&self) -> Shared {
        hold(&self.seen.shared).clone()
    }

    /// The list Spotify was asked to play here last; empty once something else plays.
    pub fn spotify_list(&self) -> SpotifyList {
        hold(&self.seen.list).clone()
    }

    /// Another number after every start asked for here (a new play, a row of the queue, ▶), but for those of
    /// [`Brain::from_afar`].
    pub fn starts(&self) -> u64 {
        self.seen.starts.load(Acquire)
    }

    /// Another number after every one of those that was a new play: the queue is another from then on.
    pub fn lists(&self) -> u64 {
        self.seen.lists.load(Acquire)
    }

    /// Another number after every pause asked for here: ⏸, headphones pulled out, another app's sound. Not one that came by
    /// itself, as a song that can't be played.
    pub fn pauses(&self) -> u64 {
        self.seen.pauses.load(Acquire)
    }

    /// When the sleep timer stops the music (0: at no set time), and whether it waits for the end of the song.
    pub fn sleep(&self) -> (i64, bool) {
        (self.seen.sleep_at.load(Acquire), self.seen.sleep_at_end.load(Acquire))
    }

    /// The Spotify list playing: the place of the song YouTube Music plays of it (-1: none), Spotify's own place, how many
    /// songs it has, and whether Spotify refuses everything for now. Waits for the brain: never from inside a call.
    pub fn stand_in_list(&self) -> (i32, i32, usize, bool) {
        let b = self.brain.lock().unwrap_or_else(PoisonError::into_inner);
        (
            b.list.stand_in(),
            b.list.spotify_at(),
            b.list.uris().len(),
            b.list.down(&b.book),
        )
    }
}
