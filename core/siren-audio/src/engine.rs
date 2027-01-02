//! The songs as the app handles them: opened, started, moved and let go from any thread. Each has a thread of its own
//! that decodes ahead; the [`Mixer`] takes from that what the output asks for. One kind is not decoded: [`pipe`].

use crate::decode::{Decoder, Info, OpenError};
use crate::gain::Curve;
use crate::mixer::{Cmd, Done, Fade, Mixer, NEVER, REFILL_MS, SLOTS, Stream, Told, frames};
use crate::resample::Resample;
use crate::ring::{Frames, Popper, Pusher, queue};
use crate::source::Source;
use std::collections::VecDeque;
use std::io;
use std::sync::atomic::{AtomicBool, AtomicU8, AtomicU32, AtomicU64, Ordering::*};
use std::sync::{Arc, Condvar, Mutex, MutexGuard, OnceLock, PoisonError, Weak};
use std::time::Duration;

pub use pipe::Came;

mod pipe;

/// What becomes of a song, told from the engine's threads.
pub trait Events: Send + Sync {
    /// It is open and its first samples are there. Once, before anything but the last two.
    fn ready(&self);
    /// Its last sample was heard.
    fn ended(&self);
    /// It could not be opened, or its bytes stopped coming (told when what was there of it has been heard).
    fn failed(&self, why: String);
    /// Not a format read here.
    fn unsupported(&self, why: String);
    /// Only of a [`pipe`]'s voice: there is something to be heard from now on (told again when it may have come to rest in
    /// between), or it stands still. On the thread that reads the pipe, which goes on when this returns.
    fn flows(&self, _on: bool) {}
    /// Only of a [`pipe`]'s voice: what was not heard yet is not to be heard any more. The engine has thrown away its part.
    fn flushed(&self) {}
}

pub struct Engine {
    control: Mutex<Control>,
    /// Frames mixed since the start.
    out: Arc<AtomicU64>,
    /// The rates the output takes; none here: any.
    takes: Mutex<Vec<u32>>,
}

struct Control {
    cmds: Pusher<Cmd>,
    /// What had no room in the queue: the output stands still.
    backlog: VecDeque<Cmd>,
    done: Popper<Done>,
    songs: Vec<Weak<Song>>,
    next_id: u64,
}

struct Song {
    id: u64,
    engine: Weak<Engine>,
    events: Arc<dyn Events>,
    told: Arc<Told>,
    info: OnceLock<Info>,
    /// Its length (µs), 0 while not known.
    length_us: AtomicU64,
    /// Where the last seek goes.
    target_us: AtomicU64,
    /// The rate its samples are made at.
    rate: AtomicU32,
    asked: AtomicU8,
    end_told: AtomicBool,
    gone: AtomicBool,
    order: Mutex<Order>,
    wake: Condvar,
    /// It is not decoded: it comes through a pipe.
    fed: Option<pipe::Fed>,
}

/// Nothing was asked: it plays when the song before hands over.
const WAIT: u8 = 0;
const PLAY: u8 = 1;
const PAUSE: u8 = 2;

#[derive(Default)]
struct Order {
    /// The rate to make the samples at; 0: the song's own.
    rate: u32,
    /// Why its bytes stopped coming.
    broke: Option<String>,
    woken: bool,
}

/// How much of a song is decoded ahead (s).
const AHEAD_S: usize = 4;

fn hold<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

impl Engine {
    /// `rate`: what the output starts with; it follows the songs from then on ([`crate::mixer::Filled::rate`]).
    pub fn new(rate: u32) -> (Arc<Self>, Mixer) {
        let (cmds, take) = queue(128);
        let (give, done) = queue(256);
        let out = Arc::new(AtomicU64::new(0));
        let engine = Self {
            control: Mutex::new(Control {
                cmds,
                backlog: VecDeque::new(),
                done,
                songs: Vec::new(),
                next_id: 1,
            }),
            out: out.clone(),
            takes: Mutex::default(),
        };
        (Arc::new(engine), Mixer::new(take, give, out, rate))
    }

    /// Opens a song on a thread of its own; it stands at `start_ms` until [`Voice::play`]. `open` may take its time.
    pub fn open(
        self: &Arc<Self>,
        open: impl FnOnce() -> io::Result<Arc<dyn Source>> + Send + 'static,
        start_ms: u64,
        events: Arc<dyn Events>,
    ) -> Voice {
        let song = self.add(start_ms, events, None);
        let worker = song.clone();
        let started = std::thread::Builder::new()
            .name("siren-decode".to_owned())
            .spawn(move || work(&worker, open));
        if let Err(e) = started {
            song.events.failed(e.to_string());
        }
        Voice { song }
    }

    fn add(self: &Arc<Self>, start_ms: u64, events: Arc<dyn Events>, fed: Option<pipe::Fed>) -> Arc<Song> {
        let mut c = hold(&self.control);
        let song = Arc::new(Song {
            id: c.next_id,
            engine: Arc::downgrade(self),
            events,
            told: Arc::new(Told::new()),
            info: OnceLock::new(),
            length_us: AtomicU64::new(0),
            target_us: AtomicU64::new(start_ms * 1000),
            rate: AtomicU32::new(0),
            asked: AtomicU8::new(WAIT),
            end_told: AtomicBool::new(false),
            gone: AtomicBool::new(false),
            order: Mutex::default(),
            wake: Condvar::new(),
            fed,
        });
        c.next_id += 1;
        c.songs.retain(|s| s.strong_count() > 0);
        c.songs.push(Arc::downgrade(&song));
        c.send(Cmd::Add(song.id, song.told.clone()));
        song
    }

    /// Frames mixed since the start.
    pub fn mixed(&self) -> u64 {
        self.out.load(Acquire)
    }

    /// To be called often while the output runs, `heard` being how many of the [`Engine::mixed`] frames were: tells the
    /// songs whose end was heard, and drops what the mixer is done with.
    pub fn tend(&self, heard: u64) {
        let ended: Vec<_> = {
            let mut c = hold(&self.control);
            c.flush();
            c.songs
                .iter()
                .filter_map(Weak::upgrade)
                .filter(|s| match &s.fed {
                    Some(f) => f.tend(s, heard),
                    None => s.ended(heard) && !s.end_told.swap(true, AcqRel),
                })
                .collect()
        };
        for s in ended {
            // (more of it may come: it is still asked to play)
            if s.fed.is_some() {
                s.events.ended();
                continue;
            }
            s.asked.store(PAUSE, Release);
            let broke = hold(&s.order).broke.clone();
            match broke {
                Some(why) => s.events.failed(why),
                None => s.events.ended(),
            }
        }
    }

    /// The output takes sound at `rates` only (none given: at any): a song of another rate is made at the nearest of them
    /// from now on, also one that is open already, which goes on where it is, `heard` as in [`Engine::tend`].
    pub fn takes(&self, rates: &[u32], heard: u64) {
        *hold(&self.takes) = rates.to_vec();
        let songs: Vec<_> = hold(&self.control).songs.iter().filter_map(Weak::upgrade).collect();
        for s in songs {
            // (one that is not read yet asks by itself)
            if let Some(info) = s.info.get()
                && s.rate.load(Acquire) != nearest(info.rate, rates)
            {
                s.again(heard);
            }
        }
    }

    /// The output threw away what it had not played yet (`heard` starts again at [`Engine::mixed`]).
    pub fn cut(&self) {
        let mut c = hold(&self.control);
        c.send(Cmd::Cut);
        for s in c.songs.iter().filter_map(Weak::upgrade) {
            if let Some(f) = &s.fed {
                f.heard(self.mixed());
            }
        }
    }
}

impl Control {
    fn send(&mut self, c: Cmd) {
        self.backlog.push_back(c);
        self.flush();
    }

    fn flush(&mut self) {
        while let Some(d) = self.done.pop() {
            drop(d);
        }
        while let Some(c) = self.backlog.pop_front() {
            if let Err(c) = self.cmds.push(c) {
                self.backlog.push_front(c);
                break;
            }
        }
    }
}

impl Song {
    fn send(&self, c: Cmd) {
        if let Some(e) = self.engine.upgrade() {
            hold(&e.control).send(c);
        }
    }

    fn ended(&self, heard: u64) -> bool {
        let at = self.told.ended.load(Acquire);
        at != NEVER && heard >= at && self.told.read().turn == self.told.turn.load(Acquire)
    }

    /// Its samples are made anew from where it is.
    fn again(&self, heard: u64) {
        let p = self.told.read();
        if p.turn == self.told.turn.load(Acquire) {
            if self.told.ended.load(Acquire) != NEVER {
                return;
            }
            self.target_us.store(p.at_us(heard), Release);
        }
        self.wake(|o| {
            o.rate = 0;
            self.told.turn.fetch_add(1, AcqRel);
        });
    }

    fn sounding(&self) -> bool {
        match self.asked.load(Acquire) {
            PLAY => self.told.ended.load(Acquire) == NEVER,
            PAUSE => false,
            _ => self.told.playing.load(Acquire),
        }
    }

    /// The rate another song sounds at now (one from a pipe is never joined by a crossfade).
    fn rate_of_others(&self) -> Option<u32> {
        let e = self.engine.upgrade()?;
        let c = hold(&e.control);
        let others = c
            .songs
            .iter()
            .filter_map(Weak::upgrade)
            .filter(|o| o.id != self.id && o.fed.is_none() && o.sounding());
        others.map(|o| o.rate.load(Acquire)).find(|r| *r > 0)
    }

    fn wake(&self, change: impl FnOnce(&mut Order)) {
        let mut o = hold(&self.order);
        change(&mut o);
        o.woken = true;
        self.wake.notify_all();
    }
}

/// Which of `rates` a song of `own` frames a second is made at (none given: its own): the same, a multiple of it, the next
/// one above, for then nothing of the song is lost; else of those below one it is a multiple of, else the highest.
fn nearest(own: u32, rates: &[u32]) -> u32 {
    let above = rates
        .iter()
        .filter(|r| **r >= own)
        .min_by_key(|r| (**r % own != 0, **r));
    let below = || rates.iter().max_by_key(|r| (own.is_multiple_of(**r), **r));
    above.or_else(below).copied().unwrap_or(own)
}

/// One song. Dropped: let go.
pub struct Voice {
    song: Arc<Song>,
}

impl Voice {
    /// One whose end was heard begins again.
    pub fn play(&self) {
        let s = &self.song;
        if s.end_told.load(Acquire) && hold(&s.order).broke.is_none() {
            self.seek(0);
        }
        // (with another song sounding, a crossfade: this one is made at the output's rate, whatever its own is)
        if s.fed.is_none()
            && let Some(rate) = s.rate_of_others()
            && s.rate.load(Acquire) != rate
        {
            s.wake(|o| {
                o.rate = rate;
                s.told.turn.fetch_add(1, AcqRel);
            });
        }
        s.asked.store(PLAY, Release);
        s.send(Cmd::Play(s.id));
        s.wake(|_| {});
    }

    pub fn pause(&self) {
        self.song.asked.store(PAUSE, Release);
        self.song.send(Cmd::Pause(self.song.id));
        if self.song.fed.is_some() {
            self.song.wake(|_| {});
        }
    }

    /// A voice from a [`pipe`] only goes back, and only over what was mixed last: to where it was heard to.
    pub fn seek(&self, ms: u64) {
        let s = &self.song;
        if s.fed.is_some() {
            return s.send(Cmd::Back(s.id, ms * 1000));
        }
        s.target_us.store(ms * 1000, Release);
        let rate = s.rate_of_others();
        s.wake(|o| {
            // (alone again after a crossfade: at its own rate from here)
            o.rate = if rate == Some(o.rate) { o.rate } else { 0 };
            s.told.turn.fetch_add(1, AcqRel);
            s.end_told.store(false, Release);
        });
    }

    /// The levels of its two channels, 1 being the song's own.
    pub fn gain(&self, left: f32, right: f32) {
        let ok = |g: f32| if g.is_finite() { g.max(0.0) } else { 1.0 };
        self.song.send(Cmd::Gain(self.song.id, [ok(left), ok(right)]));
    }

    /// Its level over [`Voice::gain`], from now on: on its way while it sounds, and it stays where it ends.
    /// `from`: None for the level it has.
    pub fn fade(&self, curve: Curve, from: Option<f32>, to: f32, ms: u32) {
        let len_us = u64::from(ms) * 1000;
        self.song.send(Cmd::Fade(
            self.song.id,
            Fade {
                curve,
                from,
                to,
                len_us,
            },
        ));
    }

    /// `next` starts with the frame after this one's last; None: nothing does.
    pub fn follow(&self, next: Option<&Voice>) {
        self.song.send(Cmd::Next(self.song.id, next.map(|n| n.song.id)));
    }

    /// Where it is (ms) for who hears it, `heard` as in [`Engine::tend`].
    pub fn position_ms(&self, heard: u64) -> u64 {
        let s = &self.song;
        let p = s.told.read();
        if p.turn != s.told.turn.load(Acquire) {
            return s.target_us.load(Acquire) / 1000;
        }
        if s.ended(heard) && hold(&s.order).broke.is_none() {
            let len = s.length_us.load(Acquire);
            if len > 0 {
                return len / 1000;
            }
        }
        p.at_us(heard) / 1000
    }

    /// Its length (ms), 0 while not known.
    pub fn duration_ms(&self) -> u64 {
        self.song.length_us.load(Acquire) / 1000
    }

    pub fn playing(&self, heard: u64) -> bool {
        let s = &self.song;
        !s.gone.load(Acquire)
            && !s.ended(heard)
            && match s.asked.load(Acquire) {
                PLAY => true,
                PAUSE => false,
                _ => s.told.playing.load(Acquire) || s.told.ended.load(Acquire) != NEVER,
            }
    }

    /// What came through its pipe; None for a song that is decoded.
    pub fn came(&self) -> Option<Came> {
        self.song.fed.as_ref().map(pipe::Fed::came)
    }

    pub fn info(&self) -> Option<Info> {
        self.song.info.get().cloned()
    }

    pub fn release(&self) {
        if !self.song.gone.swap(true, AcqRel) {
            self.song.asked.store(PAUSE, Release);
            self.song.send(Cmd::Remove(self.song.id));
            self.song.wake(|_| {});
            if let Some(f) = &self.song.fed {
                f.nudge();
            }
        }
    }
}

impl Drop for Voice {
    fn drop(&mut self) {
        self.release();
    }
}

/// A song's thread: opens it, then keeps [`AHEAD_S`] of it decoded.
fn work(s: &Song, open: impl FnOnce() -> io::Result<Arc<dyn Source>>) {
    let gone = || s.gone.load(Acquire);
    let opened = open().map_err(OpenError::Read).and_then(Decoder::open);
    if gone() {
        return;
    }
    let mut song = match opened {
        Ok(d) => d,
        Err(OpenError::Unsupported(why)) => return s.events.unsupported(why),
        Err(OpenError::Read(e)) => return s.events.failed(e.to_string()),
    };
    let own = song.info().rate;
    let us = |frames: u64| (u128::from(frames) * 1_000_000 / u128::from(own)) as u64;
    s.length_us.store(song.info().frames.map_or(0, us), Release);
    let _ = s.info.set(song.info().clone());

    let mut turn = 0;
    let mut stream: Option<Arc<Stream>> = None;
    let mut resample: Option<Resample> = None;
    let mut made: Vec<f32> = Vec::new();
    let mut used = 0;
    let mut told_ready = false;
    let mut at_end = false;
    while !gone() {
        let asked = s.told.turn.load(Acquire);
        if asked != turn {
            turn = asked;
            let rate = match hold(&s.order).rate {
                0 => s.engine.upgrade().map_or(own, |e| nearest(own, &hold(&e.takes))),
                r => r,
            };
            let start_us = s.target_us.load(Acquire);
            hold(&s.order).broke = None;
            let next = Arc::new(Stream {
                frames: Frames::new(rate as usize * AHEAD_S),
                rate,
                own: rate == own,
                start_us,
                turn,
                over: AtomicBool::new(false),
                last: AtomicBool::new(false),
            });
            s.rate.store(rate, Release);
            // (at once: what sounded of the old place stops now, not when the new one is there)
            s.send(Cmd::Stream(s.id, next.clone()));
            resample = if rate == own { None } else { Resample::new(own, rate) };
            made.clear();
            used = 0;
            at_end = false;
            if let Err(e) = song.seek((u128::from(start_us) * u128::from(own) / 1_000_000) as u64) {
                hold(&s.order).broke = Some(e.to_string());
                next.over.store(true, Release);
                at_end = true;
            }
            stream = Some(next);
            continue;
        }
        let out = stream.as_ref().expect("made for the first turn");
        used += out.frames.push(&made[used * 2..]);
        let pushed = used * 2 == made.len();
        if pushed && at_end {
            out.over.store(true, Release);
        }
        if !told_ready && (out.over.load(Acquire) || out.frames.waiting() >= frames(out.rate, REFILL_MS).into()) {
            told_ready = true;
            let broke = hold(&s.order).broke.clone();
            match broke {
                // (nothing of it was ever there)
                Some(why) if out.frames.waiting() == 0 => return s.events.failed(why),
                _ => s.events.ready(),
            }
        }
        if !pushed || at_end {
            rest(s, turn, out);
            continue;
        }
        made.clear();
        used = 0;
        match song.read() {
            Ok(b) => {
                at_end = b.is_empty();
                match &mut resample {
                    Some(r) => r.run(b, at_end, &mut made),
                    None => made.extend_from_slice(b),
                }
            }
            Err(e) => {
                hold(&s.order).broke = Some(e.to_string());
                at_end = true;
            }
        }
        if at_end && let Some(f) = song.info().frames {
            s.length_us.store(us(f), Release);
        }
    }
}

/// Waits until there is something to do: an order, or a good part of what is ahead was played (a few times in all that
/// is ahead, so that the phone can sleep in between).
fn rest(s: &Song, turn: u32, out: &Stream) {
    let mut o = hold(&s.order);
    while !o.woken && s.told.turn.load(Acquire) == turn && !s.gone.load(Acquire) {
        let more = !out.over.load(Acquire);
        if more && out.frames.space() > u64::from(out.rate) {
            return;
        }
        // (nobody wakes a song the one before hands over to: it looks for itself)
        let long = match s.asked.load(Acquire) {
            PLAY if more => 500,
            WAIT if more => 1500,
            _ => 3_600_000,
        };
        let long = Duration::from_millis(long);
        o = s.wake.wait_timeout(o, long).unwrap_or_else(PoisonError::into_inner).0;
    }
    o.woken = false;
}

const _: () = assert!(SLOTS <= 32);

#[cfg(test)]
mod tests {
    use super::nearest;

    #[test]
    fn a_rate_the_output_does_not_take_goes_to_its_multiple_first() {
        // (the user's DAC, one with all of them, a cheap one, an old one)
        let rhodium = [44_100, 48_000, 96_000, 192_000, 384_000];
        let all = [44_100, 48_000, 88_200, 96_000, 176_400, 192_000];
        let video = [48_000, 96_000];
        let cd = [44_100, 48_000];
        for (own, rates, want) in [
            (44_100, &rhodium[..], 44_100),
            (192_000, &rhodium, 192_000),
            (88_200, &rhodium, 96_000),
            (176_400, &rhodium, 192_000),
            (352_800, &rhodium, 384_000),
            (22_050, &rhodium, 44_100),
            (32_000, &rhodium, 96_000),
            (44_100, &[48_000, 88_200, 96_000], 88_200),
            (24_000, &all, 48_000),
            (352_800, &all, 176_400),
            (384_000, &all, 192_000),
            (44_100, &video, 48_000),
            (88_200, &cd, 44_100),
            (96_000, &cd, 48_000),
            (44_100, &[], 44_100),
        ] {
            assert_eq!(nearest(own, rates), want, "{own} of {rates:?}");
        }
    }
}
