//! The songs that sound now, made one: gapless joins, crossfades, volumes and fades, frame by frame. Everything here runs
//! on the output's thread: no lock, no memory taken or given back, no file, no wait. What has to be changed comes as
//! [`Cmd`]s through a queue, and what is done with leaves through another.

use crate::gain::{Curve, curve};
use crate::ring::{Frames, Popper, Pusher};
use std::sync::Arc;
use std::sync::atomic::{AtomicBool, AtomicU32, AtomicU64, Ordering::*};

/// Songs known at once: the playing one, the one that fades out, the one that follows, and room for skips in a row.
pub(crate) const SLOTS: usize = 16;

/// A song's samples from one place on: a new one is made for every seek.
pub(crate) struct Stream {
    pub frames: Frames,
    /// Frames a second; the mixer plays only what is at its own.
    pub rate: u32,
    /// They are the song's own, as they were decoded; false: made for another rate.
    pub own: bool,
    /// The place of the first frame in the song (µs).
    pub start_us: u64,
    /// Which seek it answers.
    pub turn: u32,
    /// Nothing comes after what `frames` holds.
    pub over: AtomicBool,
    /// Nothing is known to come: what is there is played to its last frame, without waiting for more. More may come.
    pub last: AtomicBool,
}

/// Where a song is, written by the mixer and read by anyone: at the output's frame `out` it was at `song_us`, and `run`
/// frames were played since.
#[derive(Debug, Clone, Copy, Default, PartialEq)]
pub(crate) struct Place {
    pub out: u64,
    pub song_us: u64,
    pub run: u64,
    pub rate: u32,
    /// The [`Stream::turn`] it is of.
    pub turn: u32,
}

impl Place {
    /// Where the song is after all that was mixed of it.
    fn now_us(&self) -> u64 {
        self.at_us(self.out + self.run)
    }

    /// Where the song was at the output's frame `out`.
    pub fn at_us(&self, out: u64) -> u64 {
        self.song_us + out.saturating_sub(self.out).min(self.run) * 1_000_000 / u64::from(self.rate.max(1))
    }
}

/// What the mixer tells of a song.
pub(crate) struct Told {
    /// Odd while the mixer writes.
    version: AtomicU32,
    place: [AtomicU64; 4],
    /// It sounds, or would if its samples were there.
    pub playing: AtomicBool,
    /// The output's frame after its last one; [`NEVER`] before.
    pub ended: AtomicU64,
    /// Counts what was asked for: a [`Stream`] of an earlier turn is on its way out, the asked one on its way here.
    pub turn: AtomicU32,
}

pub(crate) const NEVER: u64 = u64::MAX;

impl Told {
    pub fn new() -> Self {
        Self {
            version: AtomicU32::new(0),
            place: Default::default(),
            playing: AtomicBool::new(false),
            ended: AtomicU64::new(NEVER),
            turn: AtomicU32::new(1),
        }
    }

    fn write(&self, p: Place) {
        let v = self.version.load(Relaxed);
        self.version.store(v.wrapping_add(1), Relaxed);
        std::sync::atomic::fence(Release);
        for (a, b) in self
            .place
            .iter()
            .zip([p.out, p.song_us, p.run, u64::from(p.rate) << 32 | u64::from(p.turn)])
        {
            a.store(b, Relaxed);
        }
        self.version.store(v.wrapping_add(2), Release);
    }

    pub fn read(&self) -> Place {
        loop {
            let v = self.version.load(Acquire);
            let [out, song_us, run, packed] = [0, 1, 2, 3].map(|i| self.place[i].load(Relaxed));
            std::sync::atomic::fence(Acquire);
            if v.is_multiple_of(2) && self.version.load(Relaxed) == v {
                return Place {
                    out,
                    song_us,
                    run,
                    rate: (packed >> 32) as u32,
                    turn: packed as u32,
                };
            }
            std::hint::spin_loop();
        }
    }
}

/// A level that goes from one value to another along a curve.
#[derive(Debug, Clone, Copy, PartialEq)]
pub(crate) struct Fade {
    pub curve: Curve,
    /// None: from where the level is.
    pub from: Option<f32>,
    pub to: f32,
    /// How long it takes (µs); 0: it is there at once.
    pub len_us: u64,
}

impl Fade {
    fn at(&self, from: f32, k: f32) -> f32 {
        let c = curve(self.curve, k);
        // (CrossOut runs from 1 to 0 itself)
        let c = if self.curve == Curve::CrossOut { 1.0 - c } else { c };
        from + (self.to - from) * c
    }
}

pub(crate) enum Cmd {
    Add(u64, Arc<Told>),
    /// The song's samples from now on.
    Stream(u64, Arc<Stream>),
    Play(u64),
    Pause(u64),
    Gain(u64, [f32; 2]),
    Fade(u64, Fade),
    Next(u64, Option<u64>),
    /// Back to the place `.1` (µs) of the same samples, as far as they are kept.
    Back(u64, u64),
    Remove(u64),
    /// What was mixed and not heard is thrown away: nothing of it is faded out.
    Cut,
}

/// What the mixer has done with; dropped by whoever empties the queue.
#[allow(dead_code)]
pub(crate) enum Done {
    Told(Arc<Told>),
    Stream(Arc<Stream>),
}

/// A value on its way to another in a straight line (a jump would click).
#[derive(Clone, Copy)]
struct Ramp {
    now: f32,
    to: f32,
    left: u32,
}

impl Ramp {
    const fn at(v: f32) -> Self {
        Self { now: v, to: v, left: 0 }
    }

    fn go(&mut self, to: f32, frames: u32) {
        if to != self.to || self.left > 0 {
            *self = Self {
                now: self.now,
                to,
                left: frames.max(1),
            };
        }
    }

    fn next(&mut self) -> f32 {
        let v = self.now;
        if self.left > 0 {
            self.left -= 1;
            self.now = if self.left == 0 {
                self.to
            } else {
                v + (self.to - v) / (self.left + 1) as f32
            };
        }
        v
    }
}

struct Slot {
    id: u64,
    told: Arc<Told>,
    stream: Option<Arc<Stream>>,
    playing: bool,
    /// Sounding in the last frame mixed; false: what comes next is a new run.
    running: bool,
    place: Place,
    gain: [Ramp; 2],
    fade: Option<Fading>,
    /// Where the fade is, and where the level is: they are the same unless a fade starts somewhere else.
    faded: f32,
    level: f32,
    /// Asked for while it comes to a stop: how it is when it starts again.
    after: Option<f32>,
    /// Up when the song starts in its middle, down when it stops there.
    gate: Ramp,
    next: Option<u64>,
}

struct Fading {
    fade: Fade,
    from: f32,
    at: u64,
}

/// What is left to be heard of a song that was let go or went elsewhere: a few milliseconds, down to nothing.
struct Tail {
    stream: Arc<Stream>,
    gain: [f32; 2],
    left: u32,
}

/// What one [`Mixer::fill`] did.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Filled {
    /// Frames written, all that were asked for unless `rate` changed.
    pub frames: usize,
    /// The frames a second of what comes next; the output is to be opened again when it is another one than before.
    pub rate: u32,
    /// Something plays, or waits for its samples.
    pub playing: bool,
    /// Every frame is the sample of one song as it was decoded: nothing was changed, added or left out here.
    pub plain: bool,
}

pub struct Mixer {
    cmds: Popper<Cmd>,
    done: Pusher<Done>,
    slots: [Option<Slot>; SLOTS],
    tails: [Option<Tail>; SLOTS],
    /// Frames mixed since the start, whatever the rate was.
    out: Arc<AtomicU64>,
    rate: u32,
    limit: f32,
}

/// The ends of a song that starts or stops in its middle.
const EDGE_MS: u32 = 5;
/// A song starts, and goes on after its samples ran out, once this much of it is there (ms).
pub(crate) const REFILL_MS: u32 = 200;

pub(crate) fn frames(rate: u32, ms: u32) -> u32 {
    rate / 1000 * ms
}

impl Mixer {
    pub(crate) fn new(cmds: Popper<Cmd>, done: Pusher<Done>, out: Arc<AtomicU64>, rate: u32) -> Self {
        Self {
            cmds,
            done,
            slots: [const { None }; SLOTS],
            tails: [const { None }; SLOTS],
            out,
            rate,
            limit: 1.0,
        }
    }

    /// Mixes the next frames into `buf` (left and right in turn).
    pub fn fill(&mut self, buf: &mut [f32]) -> Filled {
        buf.fill(0.0);
        // (room for all that one command can let go of)
        while self.done.space() > SLOTS {
            let Some(c) = self.cmds.pop() else { break };
            self.obey(c);
        }
        let mut n = buf.len() / 2;
        if let Some(r) = self.other_rate() {
            self.rate = r;
            n = 0;
        }
        let out = self.out.load(Relaxed);
        let mut busy = n == 0;
        let mut plain = n > 0;
        if n > 0 {
            for t in &mut self.tails {
                if let Some(tail) = t {
                    busy = true;
                    plain = false;
                    if !tail.mix(buf, self.rate) && self.done.space() > 0 {
                        let _ = self.done.push(Done::Stream(t.take().expect("just seen").stream));
                    }
                }
            }
            // (a song that ends hands over to the one after it, wherever that is in the list)
            let mut from = [0; SLOTS];
            // (as far as one song after the other fills the block)
            let mut filled = 0;
            let mut todo: u32 = (1 << SLOTS) - 1;
            while todo != 0 {
                let i = todo.trailing_zeros() as usize;
                todo &= !(1 << i);
                let rate = self.rate;
                let Some(s) = &mut self.slots[i] else { continue };
                if !s.playing {
                    continue;
                }
                busy = true;
                let m = s.mix(buf, from[i], out, rate);
                if m.frames > 0 {
                    plain &= m.plain && from[i] == filled;
                    filled += m.frames;
                }
                if !m.over {
                    continue;
                }
                let end = from[i] + m.frames;
                let next = s.next.take();
                let Some(j) = next.and_then(|id| self.find(id)) else {
                    continue;
                };
                let b = self.slots[j].as_mut().expect("just found");
                if !b.playing {
                    b.playing = true;
                    b.told.playing.store(true, Release);
                    from[j] = end;
                    todo |= 1 << j;
                }
            }
            let limited = self.limit(buf);
            plain &= filled == n && !limited;
            self.out.store(out + n as u64, Release);
        }
        Filled {
            frames: n,
            rate: self.rate,
            playing: busy,
            plain,
        }
    }

    /// The rate to change to: that of the songs that play, once nothing at the present one is left.
    fn other_rate(&self) -> Option<u32> {
        if self.tails.iter().any(Option::is_some) {
            return None;
        }
        let mut found = None;
        for s in self.slots.iter().flatten().filter(|s| s.playing) {
            match &s.stream {
                Some(st) if st.rate == self.rate => return None,
                Some(st) => found = Some(st.rate),
                None => {}
            }
        }
        found
    }

    fn find(&self, id: u64) -> Option<usize> {
        self.slots.iter().position(|s| s.as_ref().is_some_and(|s| s.id == id))
    }

    fn obey(&mut self, c: Cmd) {
        let (id, rate) = match &c {
            Cmd::Add(..) | Cmd::Cut => (0, 0),
            Cmd::Stream(id, _)
            | Cmd::Play(id)
            | Cmd::Pause(id)
            | Cmd::Gain(id, _)
            | Cmd::Fade(id, _)
            | Cmd::Next(id, _)
            | Cmd::Back(id, _)
            | Cmd::Remove(id) => (*id, self.rate),
        };
        let edge = frames(rate, EDGE_MS);
        let found = self.find(id);
        let slot = found.and_then(|i| self.slots[i].as_mut());
        match (c, slot) {
            (Cmd::Add(id, told), _) => match self.slots.iter_mut().find(|s| s.is_none()) {
                Some(free) => *free = Some(Slot::new(id, told)),
                // (never more songs than slots: [`crate::engine`] lets the oldest go first)
                None => drop(self.done.push(Done::Told(told))),
            },
            (Cmd::Cut, _) => {
                for t in &mut self.tails {
                    if let Some(t) = t.take() {
                        let _ = self.done.push(Done::Stream(t.stream));
                    }
                }
                for s in self.slots.iter_mut().flatten() {
                    s.halt();
                }
            }
            (Cmd::Stream(_, st), Some(s)) => {
                s.told.ended.store(NEVER, Release);
                s.place = Place {
                    out: self.out.load(Relaxed),
                    song_us: st.start_us,
                    run: 0,
                    rate: st.rate,
                    turn: st.turn,
                };
                s.told.write(s.place);
                if let Some(old) = s.stream.replace(st) {
                    let tail = s.running.then(|| s.levels());
                    s.halt();
                    self.let_go(old, tail);
                }
            }
            (Cmd::Stream(_, st), None) => drop(self.done.push(Done::Stream(st))),
            (Cmd::Play(_), Some(s)) => {
                s.playing = true;
                s.told.playing.store(true, Release);
                s.gate.go(1.0, edge);
            }
            (Cmd::Pause(_), Some(s)) => {
                if s.running {
                    s.gate.go(0.0, edge);
                } else {
                    s.stop();
                }
            }
            (Cmd::Gain(_, g), Some(s)) => {
                for (r, to) in s.gain.iter_mut().zip(g) {
                    if s.running { r.go(to, edge) } else { *r = Ramp::at(to) }
                }
            }
            (Cmd::Fade(_, f), Some(s)) => {
                if s.running && s.gate.to == 0.0 {
                    s.after = Some(f.to);
                } else {
                    s.faded = f.from.unwrap_or(s.faded);
                    s.fade = (f.len_us > 0).then_some(Fading {
                        fade: f,
                        from: s.faded,
                        at: 0,
                    });
                    if f.len_us == 0 {
                        s.faded = f.to;
                    }
                    if !s.running {
                        s.level = s.faded;
                    }
                }
            }
            (Cmd::Next(_, n), Some(s)) => s.next = n,
            (Cmd::Back(_, us), Some(s)) => {
                s.halt();
                let Some(st) = &s.stream else { return };
                let (now, rate) = (s.place.now_us(), u64::from(st.rate.max(1)));
                let n = st.frames.back(now.saturating_sub(us) * rate / 1_000_000);
                s.place = Place {
                    out: self.out.load(Relaxed),
                    song_us: now - n * 1_000_000 / rate,
                    run: 0,
                    ..s.place
                };
                s.told.write(s.place);
                if n > 0 {
                    s.told.ended.store(NEVER, Release);
                }
            }
            (Cmd::Remove(_), Some(_)) => {
                let s = self.slots[found.expect("a slot")].take().expect("a slot");
                s.told.playing.store(false, Release);
                let tail = (s.running && s.playing).then(|| s.levels());
                if let Some(st) = s.stream {
                    self.let_go(st, tail);
                }
                let _ = self.done.push(Done::Told(s.told));
            }
            (_, None) => {}
        }
    }

    /// `st` is heard for some milliseconds more when it was sounding (at the levels `tail`).
    fn let_go(&mut self, st: Arc<Stream>, tail: Option<[f32; 2]>) {
        let free = self.tails.iter_mut().find(|t| t.is_none());
        match (tail, free) {
            (Some(gain), Some(free)) if st.rate == self.rate => {
                *free = Some(Tail {
                    stream: st,
                    gain,
                    left: frames(self.rate, EDGE_MS),
                })
            }
            _ => drop(self.done.push(Done::Stream(st))),
        }
    }

    /// Keeps the sum inside what an output can play; true when it had to. A song at its own level or under it passes as
    /// it is.
    fn limit(&mut self, buf: &mut [f32]) -> bool {
        const BLOCK: usize = 64;
        const BLOCKS: usize = 16;
        if self.limit >= 1.0 && buf.iter().all(|s| s.abs() <= 1.0) {
            return false;
        }
        // (down over the block before a peak, up again over half a second)
        let up = 2.0 / self.rate as f32;
        for part in buf.chunks_mut(BLOCK * BLOCKS * 2) {
            let mut need = [1.0f32; BLOCKS + 1];
            for (n, b) in need.iter_mut().zip(part.chunks(BLOCK * 2)) {
                *n = 1.0 / b.iter().fold(1.0, |m, s| s.abs().max(m));
            }
            let mut g = self.limit.min(need[0]);
            for (i, b) in part.chunks_mut(BLOCK * 2).enumerate() {
                let frames = b.len() / 2;
                let to = need[i].min(need[i + 1]).min(g + up * frames as f32);
                let step = (to - g) / frames as f32;
                for (j, f) in b.chunks_mut(2).enumerate() {
                    let k = g + step * j as f32;
                    f[0] *= k;
                    f[1] *= k;
                }
                g = to;
            }
            self.limit = g;
        }
        true
    }
}

/// What [`Slot::mix`] added.
#[derive(Default)]
struct Mixed {
    frames: usize,
    /// As they were decoded.
    plain: bool,
    /// The song ended with them.
    over: bool,
}

impl Slot {
    fn new(id: u64, told: Arc<Told>) -> Self {
        Self {
            id,
            told,
            stream: None,
            playing: false,
            running: false,
            place: Place::default(),
            gain: [Ramp::at(1.0); 2],
            fade: None,
            faded: 1.0,
            level: 1.0,
            after: None,
            gate: Ramp::at(1.0),
            next: None,
        }
    }

    fn levels(&self) -> [f32; 2] {
        self.gain.map(|g| g.now * self.level * self.gate.now)
    }

    /// What comes next is a new run. A song that was coming to a stop has stopped.
    fn halt(&mut self) {
        if self.running && self.gate.to == 0.0 {
            self.stop();
        }
        self.running = false;
    }

    fn stop(&mut self) {
        self.playing = false;
        self.running = false;
        if let Some(l) = self.after.take() {
            (self.fade, self.faded, self.level) = (None, l, l);
        }
        self.told.playing.store(false, Release);
    }

    /// Adds the song's next frames to `buf` from frame `from` on.
    fn mix(&mut self, buf: &mut [f32], from: usize, out: u64, rate: u32) -> Mixed {
        let mut did = Mixed::default();
        let Some(st) = self.stream.clone().filter(|st| st.rate == rate) else {
            return did;
        };
        let want = buf.len() / 2 - from;
        // (looked at first: what is there after it was set is all there will be)
        let over = st.over.load(Acquire);
        let last = over || st.last.load(Acquire);
        let there = st.frames.waiting() as usize;
        let edge = frames(rate, EDGE_MS);
        if !self.running {
            if !over && there < if last { 1 } else { frames(rate, REFILL_MS) as usize } {
                return did;
            }
            self.running = true;
            let song_us = self.place.now_us();
            self.place = Place {
                out: out + from as u64,
                song_us,
                run: 0,
                ..self.place
            };
            // (a song's first frame is played as it is, so that it joins the one before; anywhere else the start is softened)
            self.gate = Ramp::at(if song_us == 0 { 1.0 } else { 0.0 });
            self.gate.go(1.0, edge);
        }
        let pausing = self.gate.to == 0.0;
        let dry = there < want && !last;
        if dry && !pausing {
            // (down to nothing over what is left of it; it goes on by itself when there is more)
            self.gate.go(0.0, (there as u32).min(edge));
        }
        let n = want
            .min(there)
            .min(if pausing { self.gate.left as usize } else { usize::MAX });
        did.frames = n;
        let dst = &mut buf[from * 2..];
        let still = self.gain[0].left == 0
            && self.gain[1].left == 0
            && self.gate.left == 0
            && self.fade.is_none()
            && self.level == self.faded;
        if still {
            let [l, r] = self.levels();
            if l == 1.0 && r == 1.0 {
                did.plain = st.own;
                st.frames.take(n, |i, a, b| {
                    dst[i * 2] += a;
                    dst[i * 2 + 1] += b;
                });
            } else {
                st.frames.take(n, |i, a, b| {
                    dst[i * 2] += a * l;
                    dst[i * 2 + 1] += b * r;
                });
            }
        } else {
            let (us, step) = (1_000_000.0 / f64::from(rate), 1.0 / edge.max(1) as f32);
            st.frames.take(n, |i, a, b| {
                if let Some(f) = &mut self.fade {
                    let k = (f.at as f64 * us / f.fade.len_us as f64) as f32;
                    self.faded = f.fade.at(f.from, k);
                    f.at += 1;
                    if k >= 1.0 {
                        self.fade = None;
                    }
                }
                self.level += (self.faded - self.level).clamp(-step, step);
                let k = self.level * self.gate.next();
                dst[i * 2] += a * self.gain[0].next() * k;
                dst[i * 2 + 1] += b * self.gain[1].next() * k;
            });
        }
        self.place.run += n as u64;
        self.told.write(self.place);
        if pausing && (self.gate.left == 0 || dry) {
            self.stop();
        } else if dry {
            self.running = false;
        } else if over && n == there {
            if st.turn != self.told.turn.load(Acquire) {
                // (sent elsewhere by then: not the song's end)
                self.running = false;
                return did;
            }
            self.stop();
            self.told.ended.store(out + (from + n) as u64, Release);
            did.over = true;
        } else if last && !over && there < want {
            self.halt();
        }
        did
    }
}

impl Tail {
    /// False when nothing is left of it.
    fn mix(&mut self, buf: &mut [f32], rate: u32) -> bool {
        let whole = frames(rate, EDGE_MS) as f32;
        let n = (self.left as usize)
            .min(buf.len() / 2)
            .min(self.stream.frames.waiting() as usize);
        let (gain, left) = (self.gain, self.left);
        self.stream.frames.take(n, |i, a, b| {
            let k = (left - i as u32) as f32 / whole;
            buf[i * 2] += a * gain[0] * k;
            buf[i * 2 + 1] += b * gain[1] * k;
        });
        self.left -= n as u32;
        self.left > 0 && n > 0
    }
}
