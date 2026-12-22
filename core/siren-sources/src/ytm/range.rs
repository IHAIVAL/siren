//! A stream's bytes, read in small ranges (googlevideo serves a whole file to a native client slowly or not at all; the
//! approach BitChord takes, re-done here). A few ranges are kept in memory, the next ones fetched ahead; nothing is written
//! to a file. An address YouTube stops taking (403 / 404 / 410) is asked for again once.

use super::stream::{Audio, CHUNK, Clock, Head};
use std::fmt;
use std::sync::atomic::{AtomicBool, AtomicI64, Ordering};
use std::sync::{Arc, Condvar, Mutex, MutexGuard, PoisonError, mpsc};
use std::thread;
use std::time::{Duration, Instant};

/// Ranges fetched ahead of the one playing (at 128 kbps one range is ~32 s: two minutes ahead, so a network gap with the
/// screen off is not heard).
const AHEAD: i64 = 4;
/// Ranges kept in memory (4 MB at most).
const KEEP: usize = 8;
pub const TRIES: u32 = 3;
/// Wait before the next try of a range: this, then twice this.
const BACKOFF: Duration = Duration::from_millis(400);
/// A range a read waits for is fetched again this many times over before the player hears of the failure.
const ROUNDS: u32 = 2;
const WAIT: Duration = Duration::from_secs(30);
/// An address within this of its expiry is asked for again before use.
const EARLY_MS: i64 = 60_000;
/// Two asks for an address at least this far apart: a refusal right after a fresh one fails the song.
const REFRESH_GAP_MS: i64 = 60_000;

/// Why bytes could not be had. No address in it.
#[derive(Clone, Debug, PartialEq)]
pub enum Fault {
    /// YouTube refused, with this HTTP status.
    Refused(u16),
    /// YouTube serves another file now.
    Changed,
    Closed,
    /// The server gave another number of bytes than asked.
    Short(String),
    TimedOut,
    Network(String),
}

impl Fault {
    /// The address is no longer good.
    pub fn is_refusal(&self) -> bool {
        matches!(self, Fault::Refused(403 | 404 | 410))
    }
}

impl fmt::Display for Fault {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Fault::Refused(code) => write!(f, "HTTP {code}"),
            Fault::Changed => f.write_str("the stream changed"),
            Fault::Closed => f.write_str("closed"),
            Fault::Short(why) => write!(f, "short range: {why}"),
            Fault::TimedOut => f.write_str("timed out"),
            Fault::Network(why) => f.write_str(why),
        }
    }
}

type Bytes = Result<Arc<Vec<u8>>, Fault>;
type Then = Box<dyn FnOnce(&Bytes) + Send>;

/// One range: on its way, or here.
#[derive(Default)]
pub struct Slot {
    state: Mutex<State>,
    came: Condvar,
}

enum State {
    Coming(Vec<Then>),
    Came(Bytes),
}

impl Default for State {
    fn default() -> State {
        State::Coming(Vec::new())
    }
}

impl Slot {
    pub fn fill(&self, bytes: Result<Vec<u8>, Fault>) {
        self.put(bytes.map(Arc::new));
    }

    fn put(&self, bytes: Bytes) {
        let before = std::mem::replace(&mut *hold(&self.state), State::Came(bytes.clone()));
        self.came.notify_all();
        if let State::Coming(then) = before {
            for f in then {
                f(&bytes);
            }
        }
    }

    /// [f] is told what came, at once when it is here.
    fn then(&self, f: Then) {
        let mut state = hold(&self.state);
        let bytes = match &mut *state {
            State::Coming(then) => return then.push(f),
            State::Came(bytes) => bytes.clone(),
        };
        drop(state);
        f(&bytes);
    }

    /// What came, waited for.
    pub fn wait(&self, most: Duration) -> Bytes {
        let until = Instant::now() + most;
        let mut state = hold(&self.state);
        loop {
            if let State::Came(bytes) = &*state {
                return bytes.clone();
            }
            let left = until.saturating_duration_since(Instant::now());
            if left.is_zero() {
                return Err(Fault::TimedOut);
            }
            state = self
                .came
                .wait_timeout(state, left)
                .unwrap_or_else(PoisonError::into_inner)
                .0;
        }
    }
}

fn hold<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

/// Runs what may wait for the network: a few threads in the app, at once in tests.
pub type Runner = Arc<dyn Fn(Box<dyn FnOnce() + Send>) + Send + Sync>;

/// [n] threads that live as long as the app.
pub fn threads(n: usize) -> Runner {
    let (send, jobs) = mpsc::channel::<Box<dyn FnOnce() + Send>>();
    let jobs = Arc::new(Mutex::new(jobs));
    for _ in 0..n {
        let jobs = jobs.clone();
        thread::spawn(move || {
            loop {
                let job = hold(&jobs).recv();
                let Ok(job) = job else { return };
                job();
            }
        });
    }
    let send = Mutex::new(send);
    Arc::new(move |job| {
        let _ = hold(&send).send(job);
    })
}

/// The bytes from..=to of a stream.
pub type Fetch = Box<dyn Fn(&Audio, i64, i64) -> Result<Vec<u8>, Fault> + Send + Sync>;
/// The stream's new address.
pub type Refresh = Box<dyn Fn() -> Option<Audio> + Send + Sync>;
/// b97: the stream gave up (the range at that byte could not be had; whether its address had been asked for again): told
/// before the player hears of it, so the reason is kept.
pub type Broke = Box<dyn Fn(&Audio, i64, &Fault, bool) + Send + Sync>;

/// A stream open for reading.
pub struct Range {
    inner: Arc<Inner>,
    size: i64,
}

struct Inner {
    audio: Mutex<Arc<Audio>>,
    size: i64,
    fetch: Fetch,
    refresh: Refresh,
    ahead: Runner,
    now: Clock,
    pause: fn(Duration),
    chunk: i64,
    broke: Option<Broke>,
    /// When the address was last asked for again (0: never): a refusal soon after that one fails the song.
    refreshed_at: AtomicI64,
    refreshing: Mutex<()>,
    closed: AtomicBool,
    /// The ranges held, the one used longest ago first.
    chunks: Mutex<Vec<(i64, Arc<Slot>)>>,
}

impl Range {
    pub fn new(audio: Audio, fetch: Fetch, refresh: Refresh, ahead: Runner, now: Clock) -> Range {
        let size = audio.bytes;
        let inner = Inner {
            audio: Mutex::new(Arc::new(audio)),
            size,
            fetch,
            refresh,
            ahead,
            now,
            pause: thread::sleep,
            chunk: CHUNK,
            broke: None,
            refreshed_at: AtomicI64::new(0),
            refreshing: Mutex::default(),
            closed: AtomicBool::new(false),
            chunks: Mutex::default(),
        };
        Range {
            inner: Arc::new(inner),
            size,
        }
    }

    fn made(&mut self) -> &mut Inner {
        Arc::get_mut(&mut self.inner).expect("not read yet")
    }

    pub fn telling(mut self, broke: Broke) -> Range {
        self.made().broke = Some(broke);
        self
    }

    /// For tests: ranges of [chunk] bytes, and no wait between two tries.
    pub fn small(mut self, chunk: i64) -> Range {
        self.made().chunk = chunk;
        self.made().pause = |_| {};
        self
    }

    /// 2.8.5: ranges that came, or are coming, with the address before the first sound: the first read does not wait for a
    /// fetch of its own. One that failed or does not fit is fetched as any other.
    pub fn with_head(self, head: Head) -> Range {
        for (from, came) in head {
            let inner = &self.inner;
            if from % inner.chunk != 0 || from >= inner.size {
                continue;
            }
            let i = from / inner.chunk;
            let want = (inner.size.min(from + inner.chunk) - from) as usize;
            let mine = Arc::new(Slot::default());
            hold(&inner.chunks).push((i, mine.clone()));
            let inner = inner.clone();
            came.then(Box::new(move |b| match b {
                Ok(b) if b.len() == want => mine.put(Ok(b.clone())),
                _ => inner.clone().start(i, mine),
            }));
        }
        self
    }

    pub fn size(&self) -> i64 {
        self.size
    }

    /// The address read from now.
    pub fn audio(&self) -> Arc<Audio> {
        self.inner.audio()
    }

    /// At most [most] bytes from [at] on; none past the end.
    pub fn read(&self, at: i64, most: usize) -> Result<Vec<u8>, Fault> {
        let r = &self.inner;
        r.open()?;
        if at < 0 || at >= self.size || most == 0 {
            return Ok(Vec::new());
        }
        let i = at / r.chunk;
        let data = r.take(i)?;
        // (the ones after it come while this plays)
        for k in 1..=AHEAD {
            if (i + k) * r.chunk < self.size {
                r.chunk_at(i + k);
            }
        }
        let from = (at - i * r.chunk) as usize;
        let to = data.len().min(from.saturating_add(most));
        Ok(data.get(from..to).unwrap_or_default().to_vec())
    }

    pub fn close(&self) {
        self.inner.closed.store(true, Ordering::Relaxed);
        hold(&self.inner.chunks).clear();
    }
}

impl Inner {
    fn audio(&self) -> Arc<Audio> {
        hold(&self.audio).clone()
    }

    fn open(&self) -> Result<(), Fault> {
        if self.closed.load(Ordering::Relaxed) {
            return Err(Fault::Closed);
        }
        Ok(())
    }

    /// The [i]-th range, waited for.
    fn take(self: &Arc<Inner>, i: i64) -> Result<Arc<Vec<u8>>, Fault> {
        let got = self.take_once(i);
        if let (Err(f), Some(broke)) = (&got, &self.broke)
            && *f != Fault::Closed
            && self.open().is_ok()
        {
            broke(
                &self.audio(),
                i * self.chunk,
                f,
                self.refreshed_at.load(Ordering::Relaxed) != 0,
            );
        }
        got
    }

    /// A range fetched ahead that failed (the network gone for a while with the screen off) is fetched once more now, before
    /// the player is told: the song goes on where it was.
    fn take_once(self: &Arc<Inner>, i: i64) -> Result<Arc<Vec<u8>>, Fault> {
        let mut last = Fault::TimedOut;
        for _ in 0..ROUNDS {
            self.open()?;
            let slot = self.chunk_at(i);
            last = match slot.wait(WAIT) {
                Ok(b) => return Ok(b),
                Err(f) => f,
            };
            hold(&self.chunks).retain(|(k, s)| *k != i || !Arc::ptr_eq(s, &slot));
            // (refused, or answered wrong: no second round; only a network that was gone gets one)
            if !matches!(last, Fault::Network(_) | Fault::TimedOut) {
                return Err(last);
            }
        }
        Err(last)
    }

    fn chunk_at(self: &Arc<Inner>, i: i64) -> Arc<Slot> {
        let slot = {
            let mut chunks = hold(&self.chunks);
            if let Some(at) = chunks.iter().position(|(k, _)| *k == i) {
                let held = chunks.remove(at);
                let slot = held.1.clone();
                chunks.push(held);
                return slot;
            }
            let slot = Arc::new(Slot::default());
            chunks.push((i, slot.clone()));
            if chunks.len() > KEEP {
                chunks.remove(0);
            }
            slot
        };
        self.clone().start(i, slot.clone());
        slot
    }

    fn start(self: Arc<Inner>, i: i64, slot: Arc<Slot>) {
        let ahead = self.ahead.clone();
        ahead(Box::new(move || slot.fill(self.load(i))));
    }

    fn load(&self, i: i64) -> Result<Vec<u8>, Fault> {
        let from = i * self.chunk;
        let to = self.size.min(from + self.chunk) - 1;
        let mut tries = 0;
        let long_ago = || (self.now)() - self.refreshed_at.load(Ordering::Relaxed) > REFRESH_GAP_MS;
        loop {
            self.open()?;
            // (an address about to expire, the song paused for hours or long: asked for again before it is refused)
            let a = self.audio();
            if a.expires_at_ms.saturating_sub((self.now)()) < EARLY_MS && long_ago() {
                self.renew(&a)?;
            }
            let a = self.audio();
            let f = match (self.fetch)(&a, from, to) {
                Ok(b) if b.len() as i64 == to - from + 1 => return Ok(b),
                Ok(b) => Fault::Short(format!("{} of {}", b.len(), to - from + 1)),
                Err(f) => f,
            };
            match f {
                // (the address expired or was refused: asked for again, mid-song too; refused again right after: the song
                // fails)
                Fault::Refused(_) => {
                    let again = self.refreshed_at.load(Ordering::Relaxed) == 0 || long_ago();
                    if !(f.is_refusal() && again && self.renew(&a)?) {
                        return Err(f);
                    }
                }
                f => {
                    tries += 1;
                    if tries >= TRIES {
                        return Err(f);
                    }
                    (self.pause)(BACKOFF * tries);
                }
            }
        }
    }

    /// A new address for the same stream; false when none came. Fails when YouTube now serves another file.
    fn renew(&self, was: &Arc<Audio>) -> Result<bool, Fault> {
        let _one = hold(&self.refreshing);
        // (another range's fetch asked already: its answer is taken)
        if !Arc::ptr_eq(&self.audio(), was) {
            return Ok(true);
        }
        self.refreshed_at.store((self.now)().max(1), Ordering::Relaxed);
        let Some(fresh) = (self.refresh)() else {
            return Ok(false);
        };
        if fresh.bytes != was.bytes {
            return Err(Fault::Changed);
        }
        *hold(&self.audio) = Arc::new(fresh);
        Ok(true)
    }
}
