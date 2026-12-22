//! One server file read in ranges for the player while it plays (docs/NETWORK_SOURCES_PLAN.md 6): a few ranges in memory,
//! the next ones fetched ahead on other threads. A range that fails is tried again a few times (the connection comes back by
//! itself, [`Folder`]) before the player hears of it.

use super::fs::{Asked, Failure, Folder, Kind};
use super::{Runner, locked};
use std::sync::atomic::{AtomicBool, AtomicI64, Ordering::*};
use std::sync::{Arc, Condvar, Mutex, PoisonError};
use std::time::{Duration, Instant};

/// (≈ 4 s of a 1 000 kbps FLAC, 30 s of a 128 kbps MP3)
const CHUNK: usize = 512 * 1024;
/// Ranges fetched ahead of the one playing, and kept in memory.
const AHEAD: i64 = 6;
const KEEP: usize = 10;
pub(super) const TRIES: u32 = 4;
pub(super) const BACKOFF_MS: u64 = 500;
const WAIT: Duration = Duration::from_secs(30);
/// At most this much of a file is read for its tags (a FLAC with a picture of many MB: the file names stay), and for its
/// picture.
pub(super) const TAG_BUDGET: i64 = 8 << 20;
pub(super) const PICTURE_BUDGET: i64 = 16 << 20;

pub(super) type Pause = Arc<dyn Fn(u64) + Send + Sync>;
type Kept = Box<dyn Fn(i64, usize) -> Option<Vec<u8>> + Send + Sync>;
type Lost = Box<dyn Fn(&Failure) + Send + Sync>;

pub(super) fn sleep() -> Pause {
    Arc::new(|ms| std::thread::sleep(Duration::from_millis(ms)))
}

/// What of a [`Range`] differs from the player's own.
pub(super) struct Way {
    pub chunk: usize,
    pub ahead: i64,
    pub keep: usize,
    /// At most this many bytes fetched in all.
    pub budget: i64,
    /// Bytes that are on the phone already; None: read from the server.
    pub kept: Kept,
    /// A range was given up after its tries.
    pub lost: Lost,
    pub pause: Pause,
    /// Runs once, when it is closed.
    pub done: Box<dyn Fn() + Send + Sync>,
}

impl Way {
    pub fn play() -> Way {
        Way {
            chunk: CHUNK,
            ahead: AHEAD,
            keep: KEEP,
            budget: i64::MAX,
            kept: Box::new(|_, _| None),
            lost: Box::new(|_| {}),
            pause: sleep(),
            done: Box::new(|| {}),
        }
    }

    /// For tags and pictures: small ranges, nothing ahead (to be read on the caller's thread).
    pub fn tags(budget: i64) -> Way {
        Way {
            chunk: 64 * 1024,
            ahead: 0,
            keep: 16,
            budget,
            ..Way::play()
        }
    }
}

pub(super) struct Range {
    fs: Arc<dyn Folder>,
    path: String,
    size: i64,
    run: Runner,
    way: Way,
    /// Where the reader is (its range): a range far from it that waits its turn is let go ([`Folder::in_order`]).
    here: AtomicI64,
    closed: AtomicBool,
    fetched: AtomicI64,
    /// The one used last at the end.
    chunks: Mutex<Vec<(i64, Arc<Chunk>)>>,
}

#[derive(Default)]
struct Chunk {
    got: Mutex<Option<Result<Arc<Vec<u8>>, Gone>>>,
    come: Condvar,
}

#[derive(Clone)]
enum Gone {
    /// No longer wanted.
    Passed,
    Failed(Failure),
}

impl Range {
    pub fn new(fs: Arc<dyn Folder>, path: &str, size: i64, run: Runner, way: Way) -> Arc<Range> {
        Arc::new(Range {
            fs,
            path: path.into(),
            size,
            run,
            way,
            here: AtomicI64::new(0),
            closed: AtomicBool::new(false),
            fetched: AtomicI64::new(0),
            chunks: Mutex::default(),
        })
    }

    pub fn size(&self) -> i64 {
        self.size
    }

    /// Bytes from `pos` on into `b`: how many, 0 at the end.
    pub fn read(self: &Arc<Self>, pos: i64, b: &mut [u8]) -> Asked<usize> {
        if self.closed.load(SeqCst) {
            return Err(Failure::broken("closed"));
        }
        if b.is_empty() || pos >= self.size {
            return Ok(0);
        }
        let chunk = self.way.chunk as i64;
        let i = pos / chunk;
        self.here.store(i, SeqCst);
        let data = self.take(i)?;
        for k in 1..=self.way.ahead {
            if (i + k) * chunk < self.size {
                self.chunk_at(i + k);
            }
        }
        let rest = &data[((pos - i * chunk) as usize).min(data.len())..];
        let n = b.len().min(rest.len());
        b[..n].copy_from_slice(&rest[..n]);
        Ok(n)
    }

    fn take(self: &Arc<Self>, i: i64) -> Asked<Arc<Vec<u8>>> {
        loop {
            let c = self.chunk_at(i);
            let end = Instant::now() + WAIT;
            let mut got = locked(&c.got);
            while got.is_none() {
                let left = end.saturating_duration_since(Instant::now());
                if left.is_zero() {
                    break;
                }
                got = c.come.wait_timeout(got, left).unwrap_or_else(PoisonError::into_inner).0;
            }
            let answer = got.clone();
            drop(got);
            let e = match answer {
                Some(Ok(d)) => return Ok(d),
                Some(Err(e)) => e,
                None => Gone::Failed(Failure::broken("timed out")),
            };
            self.forget(i, &c);
            match e {
                // (let go just before the reader came back to it)
                Gone::Passed if !self.closed.load(SeqCst) => {}
                Gone::Passed => return Err(Failure::broken("closed")),
                Gone::Failed(e) => return Err(e),
            }
        }
    }

    fn chunk_at(self: &Arc<Self>, i: i64) -> Arc<Chunk> {
        let c = {
            let mut l = locked(&self.chunks);
            if let Some(at) = l.iter().position(|c| c.0 == i) {
                let c = l.remove(at);
                l.push(c);
                return l[l.len() - 1].1.clone();
            }
            let c = Arc::new(Chunk::default());
            l.push((i, c.clone()));
            if l.len() > self.way.keep.max(self.way.ahead as usize + 2) {
                l.remove(0);
            }
            c
        };
        let (me, into) = (self.clone(), c.clone());
        (self.run)(Box::new(move || {
            let r = me.load(i);
            if let Err(Gone::Passed) = r {
                me.forget(i, &into);
            }
            *locked(&into.got) = Some(r.map(Arc::new));
            into.come.notify_all();
        }));
        c
    }

    fn forget(&self, i: i64, c: &Arc<Chunk>) {
        locked(&self.chunks).retain(|x| x.0 != i || !Arc::ptr_eq(&x.1, c));
    }

    fn load(&self, i: i64) -> Result<Vec<u8>, Gone> {
        let w = &self.way;
        let here = self.here.load(SeqCst);
        if self.fs.in_order() && w.ahead > 0 && !(here..=here + w.ahead).contains(&i) {
            return Err(Gone::Passed);
        }
        let from = i * w.chunk as i64;
        let want = (self.size - from).min(w.chunk as i64) as usize;
        if self.fetched.load(SeqCst).saturating_add(want as i64) > w.budget {
            return Err(Gone::Failed(Failure::broken("over the read budget")));
        }
        let mut tries = 0;
        loop {
            if self.closed.load(SeqCst) {
                return Err(Gone::Failed(Failure::broken("closed")));
            }
            // (asked again before each try: the copy may have come this far, or be all there is after Wi-Fi dropped)
            if let Some(b) = (w.kept)(from, want) {
                return Ok(b);
            }
            let mut b = vec![0; want];
            let (e, last) = match super::fs::fill(&*self.fs, &self.path, from, &mut b) {
                Ok(got) if got == want => {
                    self.fetched.fetch_add(want as i64, SeqCst);
                    return Ok(b);
                }
                // (another file by now: asking again changes nothing)
                Ok(got) => (Failure::broken(format!("{CHANGED}: {got} of {want}")), true),
                // (or not for this account)
                Err(e) => {
                    let last = matches!(e.kind, Kind::NoFolder | Kind::SignIn);
                    (e, last)
                }
            };
            tries += 1;
            if last || tries >= TRIES {
                (w.lost)(&e);
                return Err(Gone::Failed(e));
            }
            (w.pause)(BACKOFF_MS * u64::from(tries));
        }
    }

    pub fn close(&self) {
        if self.closed.swap(true, SeqCst) {
            return;
        }
        locked(&self.chunks).clear();
        (self.way.done)();
    }
}

const CHANGED: &str = "the file changed";

/// Whether a range that was given up says something of the connection, not of the file.
pub(super) fn broke(e: &Failure) -> bool {
    match e.kind {
        Kind::Broken => !e.why.starts_with(CHANGED),
        k => k == Kind::Unreachable,
    }
}

#[cfg(test)]
mod tests {
    use super::super::fake::{Fake, now};
    use super::*;
    use std::sync::atomic::AtomicU32;
    use std::sync::mpsc;

    fn data() -> Vec<u8> {
        (0..10_000).map(|i| (i * 7 % 256) as u8).collect()
    }

    fn fake() -> Arc<Fake> {
        let f = Fake::default();
        f.put("a.flac", data(), 1000);
        Arc::new(f)
    }

    fn way(chunk: usize, budget: i64) -> Way {
        Way {
            chunk,
            ahead: 2,
            keep: 4,
            budget,
            pause: Arc::new(|_| {}),
            ..Way::play()
        }
    }

    fn range(f: &Arc<Fake>, w: Way) -> Arc<Range> {
        Range::new(f.clone(), "a.flac", 10_000, now(), w)
    }

    fn read_all(r: &Arc<Range>, step: usize) -> Vec<u8> {
        let mut out = Vec::new();
        let mut b = vec![0; step];
        loop {
            match r.read(out.len() as i64, &mut b).unwrap() {
                0 => return out,
                n => out.extend_from_slice(&b[..n]),
            }
        }
    }

    #[test]
    fn reads_the_whole_file_in_any_steps() {
        assert_eq!(read_all(&range(&fake(), way(1024, i64::MAX)), 333), data());
        assert_eq!(read_all(&range(&fake(), way(4096, i64::MAX)), 5000), data());
    }

    #[test]
    fn seeks_and_end() {
        let r = range(&fake(), way(1024, i64::MAX));
        let mut b = [0; 10];
        assert_eq!(r.read(5000, &mut b), Ok(10));
        assert_eq!(b, data()[5000..5010]);
        assert_eq!(r.read(10_000, &mut b), Ok(0));
        assert_eq!(r.read(9996, &mut b), Ok(4));
        assert_eq!(r.read(0, &mut []), Ok(0));
    }

    #[test]
    fn a_dropped_connection_is_tried_again() {
        let f = fake();
        f.fail_reads.store(2, SeqCst);
        assert_eq!(read_all(&range(&f, way(1024, i64::MAX)), 1000), data());
    }

    #[test]
    fn a_server_that_stays_down_fails_the_read() {
        let f = fake();
        f.down.store(true, SeqCst);
        assert!(range(&f, way(1024, i64::MAX)).read(0, &mut [0; 10]).is_err());
    }

    #[test]
    fn a_file_that_shrank_is_not_taken_for_the_song() {
        let w = Way {
            ahead: 0,
            ..way(4096, i64::MAX)
        };
        let r = Range::new(fake(), "a.flac", 20_000, now(), w);
        r.read(0, &mut [0; 10]).unwrap();
        assert!(
            r.read(8192, &mut [0; 10])
                .unwrap_err()
                .why
                .starts_with("the file changed")
        );
    }

    #[test]
    fn tag_reading_stops_at_its_budget() {
        let r = range(&fake(), way(1024, 3000));
        r.read(0, &mut [0; 10]).unwrap();
        r.read(1024, &mut [0; 10]).unwrap();
        assert_eq!(r.read(5000, &mut [0; 10]).unwrap_err().why, "over the read budget");
    }

    #[test]
    fn closed_reads_fail() {
        let r = range(&fake(), way(1024, i64::MAX));
        r.close();
        assert!(r.read(0, &mut [0; 10]).is_err());
    }

    /// FTP: ranges are asked for one after another, and after a jump those of the old place are let go.
    #[test]
    fn an_in_order_server_is_not_asked_for_what_the_reader_left() {
        let f = fake();
        f.in_order.store(true, SeqCst);
        f.slow_ms.store(20, SeqCst);
        let (tx, rx) = mpsc::channel::<super::super::Job>();
        std::thread::spawn(move || rx.into_iter().for_each(|j| j()));
        let tx = Mutex::new(tx);
        let run: Runner = Arc::new(move |j| {
            let _ = locked(&tx).send(j);
        });
        let closed = Arc::new(AtomicU32::new(0));
        let count = closed.clone();
        let w = Way {
            ahead: 4,
            keep: 8,
            done: Box::new(move || {
                count.fetch_add(1, SeqCst);
            }),
            ..way(1000, i64::MAX)
        };
        let r = Range::new(f.clone(), "a.flac", 10_000, run, w);
        let mut b = [0; 10];
        r.read(0, &mut b).unwrap();
        r.read(9000, &mut b).unwrap();
        assert_eq!(b, data()[9000..9010]);
        assert!(f.reads.load(SeqCst) <= 3, "{}", f.reads.load(SeqCst));
        // (back again: what was let go is asked for anew)
        r.read(2000, &mut b).unwrap();
        assert_eq!(b, data()[2000..2010]);
        r.close();
        r.close();
        assert_eq!(closed.load(SeqCst), 1);
    }
}
