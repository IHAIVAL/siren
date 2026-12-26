//! A voice that is not decoded: samples another program writes into a named pipe, played as they come. Spotify's Soloist
//! sounds this way on a phone; what writes is its stand-in for a sound server (docs/SOLOIST_PHONE_SIREN_PLAN.md 4.2, 4.3).
//!
//! The pipe carries messages: a head of 16 bytes (four 32-bit numbers, little-endian: [`MAGIC`], `kind | line << 16`, `a`,
//! `b`), and after [`DATA`] the samples themselves. A line is one stream of the program's; its samples go on where the
//! last one's ended. A full pipe is what paces the program, so nothing is skipped here, and nothing is ever kept anywhere
//! but in memory.

use super::*;
use std::fs::File;
use std::io::{ErrorKind, Read, Write};
use std::path::PathBuf;
use std::time::Instant;

const MAGIC: u32 = 0x3152_4C53;
/// `a` frames a second, `b` = format << 8 | channels.
const OPEN: u32 = 1;
/// `a` bytes of samples follow.
const DATA: u32 = 2;
/// `a`: 1 the line stands still, 0 it goes on.
const PAUSE: u32 = 3;
/// What was not heard yet is thrown away.
const FLUSH: u32 = 4;
const CLOSE: u32 = 5;
/// Not used: the volume comes another way.
const VOLUME: u32 = 6;
/// The program had nothing to give when it was due.
const SHORT: u32 = 7;

/// 32-bit floats, the one format taken; two channels.
const FLOAT: u32 = 5;
const FRAME: usize = 8;
/// The most bytes one [`DATA`] has.
const MOST: usize = 1 << 20;
/// So many bytes at a time.
const PIECE: usize = 8192;
/// How much of it is ahead of the mixer while it sounds (ms): more than an output takes at once.
const AHEAD_MS: u32 = 600;
/// While it stands still, so much more is taken every [`LOOK`], up to [`STILL_MS`]: what the program says behind its samples
/// (that it stands still too, that they are not to be heard any more) is known before it goes on.
const MORE_MS: u32 = 100;
const STILL_MS: u32 = 500;
const LOOK: Duration = Duration::from_millis(300);
/// What was mixed can be gone back to so far (ms): more than an output holds.
const BACK_MS: u32 = 1000;
/// The pipe itself holds so much (bytes): a pause waits behind what is in it.
#[cfg(any(target_os = "linux", target_os = "android"))]
const HOLDS: i32 = 16 << 10;
/// The number the program reads is written again when it changed by this much (µs).
const CHANGED_US: u32 = 3000;
/// And while the program writes nothing, this often.
const IDLE: Duration = Duration::from_millis(100);
/// How far the ear is ahead of what was last told of it, at most (µs).
const SINCE_US: u64 = 60_000;

/// What came through a voice's pipe.
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq)]
pub struct Came {
    /// Frames a second, of the line opened last; 0: none was yet. They are always 32-bit floats, left and right.
    pub rate: u32,
    /// All frames since the voice was made.
    pub frames: u64,
    /// How often it broke off and went on: the program was too slow.
    pub gaps: u32,
    /// What was taken from the pipe and not heard yet (µs), as the program was told last.
    pub ahead_us: u32,
    /// Something is to be heard: the last [`Events::flows`], or [`Events::ended`] after it.
    pub flows: bool,
}

/// What a voice fed from a pipe has beside a song's things.
pub(super) struct Fed {
    /// The samples it plays now.
    run: Mutex<Option<Arc<Stream>>>,
    /// Changed under the song's `order` only, as are `follows` and the run's `last` and `over`.
    flows: AtomicBool,
    /// Another run comes when this one is over: its end is not told.
    follows: AtomicBool,
    /// The engine's frame that was heard, and when.
    heard: Mutex<(u64, Instant)>,
    /// A second way into the pipe, which never waits: wakes the thread that reads it.
    nudge: Mutex<Option<File>>,
    rate: AtomicU32,
    frames: AtomicU64,
    gaps: AtomicU32,
    ahead_us: AtomicU32,
}

impl Fed {
    fn new(heard: u64) -> Self {
        Self {
            run: Mutex::default(),
            flows: AtomicBool::new(false),
            follows: AtomicBool::new(false),
            heard: Mutex::new((heard, Instant::now())),
            nudge: Mutex::default(),
            rate: AtomicU32::new(0),
            frames: AtomicU64::new(0),
            gaps: AtomicU32::new(0),
            ahead_us: AtomicU32::new(0),
        }
    }

    pub(super) fn came(&self) -> Came {
        Came {
            rate: self.rate.load(Acquire),
            frames: self.frames.load(Acquire),
            gaps: self.gaps.load(Acquire),
            ahead_us: self.ahead_us.load(Acquire),
            flows: self.flows.load(Acquire),
        }
    }

    pub(super) fn heard(&self, heard: u64) {
        *hold(&self.heard) = (heard, Instant::now());
    }

    /// As [`Engine::tend`]; true when all that came was heard and that is to be told.
    pub(super) fn tend(&self, s: &Song, heard: u64) -> bool {
        self.heard(heard);
        let _o = hold(&s.order);
        if let Some(run) = &*hold(&self.run)
            && run.last.load(Acquire)
            && run.frames.waiting() == 0
            && s.asked.load(Acquire) == PLAY
        {
            // (as far as the mixer goes: it ends the run with its next frame)
            run.over.store(true, Release);
        }
        s.ended(heard) && !self.follows.load(Acquire) && self.flows.swap(false, AcqRel)
    }

    /// The thread that waits for the pipe looks up. (A full pipe takes nothing, and then nobody waits for it.)
    pub(super) fn nudge(&self) {
        if let Some(mut f) = hold(&self.nudge).as_ref() {
            let _ = f.write(&[0; 16]);
        }
    }
}

impl Engine {
    /// A voice for what is written into the named pipe at `path` from now on ([`Events::ready`]: it is being read), until it is
    /// let go. `ahead`: a file of one 32-bit number, little-endian, kept up to date: the length (µs) of what was taken from
    /// the pipe and is not heard yet, for the program to know where it is heard.
    ///
    /// Asked to play and to pause as any voice; beside that it tells when there is something to be heard
    /// ([`Events::flows`]). [`Voice::position_ms`] counts from the last flush. Only on Android and Linux: elsewhere it is
    /// [`Events::unsupported`].
    pub fn pipe(self: &Arc<Self>, path: PathBuf, ahead: Option<PathBuf>, events: Arc<dyn Events>) -> Voice {
        let song = self.add(0, events, Some(Fed::new(self.mixed())));
        let worker = song.clone();
        let started = std::thread::Builder::new()
            .name("siren-pipe".to_owned())
            .spawn(move || work(&worker, path, ahead));
        if let Err(e) = started {
            song.events.failed(e.to_string());
        }
        Voice { song }
    }
}

/// The pipe to read from, and a second way into it that never waits.
#[cfg(any(target_os = "linux", target_os = "android"))]
fn open(path: &PathBuf) -> io::Result<(File, File)> {
    use std::os::fd::AsRawFd;
    use std::os::unix::fs::{FileTypeExt, OpenOptionsExt};
    const O_NONBLOCK: i32 = 0o4000;
    const F_SETPIPE_SZ: i32 = 1031;
    unsafe extern "C" {
        fn fcntl(fd: i32, cmd: i32, ...) -> i32;
    }
    if !std::fs::metadata(path)?.file_type().is_fifo() {
        return Err(io::Error::new(ErrorKind::InvalidInput, "not a pipe"));
    }
    // (for writing as well: so it does not wait for the program here, and the program's end is not the pipe's)
    let pipe = File::options().read(true).write(true).open(path)?;
    // SAFETY: a descriptor that is open, and a command that takes one int. Refused, the pipe is as large as it was.
    unsafe { fcntl(pipe.as_raw_fd(), F_SETPIPE_SZ, HOLDS) };
    let nudge = File::options().write(true).custom_flags(O_NONBLOCK).open(path)?;
    Ok((pipe, nudge))
}

#[cfg(not(any(target_os = "linux", target_os = "android")))]
fn open(_: &PathBuf) -> io::Result<(File, File)> {
    Err(ErrorKind::Unsupported.into())
}

/// Something can be read from `pipe` within this long.
#[cfg(any(target_os = "linux", target_os = "android"))]
fn comes(pipe: &File, long: Duration) -> bool {
    use std::os::fd::AsRawFd;
    #[repr(C)]
    struct PollFd {
        fd: i32,
        events: i16,
        revents: i16,
    }
    #[cfg(target_os = "android")]
    type Count = std::ffi::c_uint;
    #[cfg(not(target_os = "android"))]
    type Count = std::ffi::c_ulong;
    const POLLIN: i16 = 1;
    unsafe extern "C" {
        fn poll(fds: *mut PollFd, n: Count, ms: i32) -> i32;
    }
    let mut fd = PollFd {
        fd: pipe.as_raw_fd(),
        events: POLLIN,
        revents: 0,
    };
    // SAFETY: one entry, as `n` says, that is there for as long as the call takes; its descriptor is open.
    unsafe { poll(&raw mut fd, 1, long.as_millis() as i32) != 0 }
}

#[cfg(not(any(target_os = "linux", target_os = "android")))]
fn comes(_: &File, _: Duration) -> bool {
    true
}

/// The one number of the file `f`, in its place. (Not to be written it is as good as old: the program does without.)
#[cfg(unix)]
fn keep(f: &File, us: u32) {
    let _ = std::os::unix::fs::FileExt::write_all_at(f, &us.to_le_bytes(), 0);
}

#[cfg(not(unix))]
fn keep(_: &File, _: u32) {}

/// Why the thread is done.
enum End {
    /// The voice was let go.
    Gone,
    Failed(String),
    Unsupported(String),
}

impl From<io::Error> for End {
    fn from(e: io::Error) -> Self {
        match e.kind() {
            ErrorKind::Unsupported => Self::Unsupported("no named pipes here".to_owned()),
            _ => Self::Failed(e.to_string()),
        }
    }
}

fn astray() -> End {
    End::Failed("the pipe lost its step".to_owned())
}

fn work(s: &Song, path: PathBuf, ahead: Option<PathBuf>) {
    let f = s.fed.as_ref().expect("a voice from a pipe");
    let end = match open(&path) {
        Err(e) => e.into(),
        Ok((pipe, nudge)) => {
            *hold(&f.nudge) = Some(nudge);
            let mut r = Reader {
                s,
                f,
                pipe,
                ahead: ahead.and_then(|p| File::options().write(true).create(true).truncate(false).open(p).ok()),
                told_us: None,
                bytes: vec![0; PIECE],
                made: Vec::with_capacity(PIECE / 4),
                lines: Vec::new(),
                now: None,
                again: false,
                more_ms: 0,
            };
            r.tell(0);
            s.events.ready();
            let end = loop {
                if let Err(end) = r.next() {
                    break end;
                }
            };
            if !matches!(end, End::Gone) {
                // (what is there of it is still heard)
                r.nothing_more();
            }
            r.write(0);
            end
        }
    };
    if s.gone.load(Acquire) {
        return;
    }
    match end {
        End::Gone => {}
        End::Failed(why) => s.events.failed(why),
        End::Unsupported(why) => s.events.unsupported(why),
    }
}

/// One stream of the program's.
#[derive(Clone, Copy)]
struct Line {
    index: u32,
    rate: u32,
    /// It stands still.
    held: bool,
    /// It had nothing to give when it was due.
    short: bool,
}

struct Reader<'a> {
    s: &'a Song,
    f: &'a Fed,
    pipe: File,
    ahead: Option<File>,
    /// What `ahead` holds.
    told_us: Option<u32>,
    bytes: Vec<u8>,
    made: Vec<f32>,
    lines: Vec<Line>,
    /// The line whose samples came last.
    now: Option<u32>,
    /// A new run was begun: the output may have come to rest after the one before, so that there is something to be heard
    /// is told again.
    again: bool,
    more_ms: u32,
}

impl Reader<'_> {
    /// The next message, and what it asks for.
    fn next(&mut self) -> Result<(), End> {
        // (let go before there was a way to wake this thread)
        if self.s.gone.load(Acquire) {
            return Err(End::Gone);
        }
        self.idle();
        self.read(16)?;
        let head = self.bytes[..16].as_chunks::<4>().0;
        let [magic, what, a, b] = [0, 1, 2, 3].map(|i| u32::from_le_bytes(head[i]));
        if magic != MAGIC {
            return Err(astray());
        }
        let index = what >> 16;
        match what & 0xFFFF {
            OPEN => self.open(index, a, b)?,
            DATA => self.sound(index, a as usize)?,
            PAUSE => self.still(index, a != 0),
            FLUSH => self.flush(index),
            CLOSE => self.close(index),
            VOLUME => {}
            SHORT => self.short(index),
            _ => return Err(astray()),
        }
        self.tell(0);
        Ok(())
    }

    /// Until the program says more: what was taken goes on being heard, and the number with it. Only for as long as it does.
    fn idle(&mut self) {
        while self.told_us != Some(0) && self.sounds() && !comes(&self.pipe, IDLE) {
            self.tell(0);
        }
    }

    fn sounds(&self) -> bool {
        self.f.flows.load(Acquire) && self.s.asked.load(Acquire) == PLAY
    }

    /// The pipe's next `n` bytes, [`PIECE`] at most, at the start of `bytes`.
    fn read(&mut self, n: usize) -> Result<(), End> {
        let mut at = 0;
        while at < n {
            let got = match self.pipe.read(&mut self.bytes[at..n]) {
                Err(e) if e.kind() == ErrorKind::Interrupted => 0,
                Ok(0) => return Err(End::Failed("the pipe was closed".to_owned())),
                got => got?,
            };
            if self.s.gone.load(Acquire) {
                return Err(End::Gone);
            }
            at += got;
        }
        Ok(())
    }

    fn line(&mut self, index: u32) -> Option<&mut Line> {
        self.lines.iter_mut().find(|l| l.index == index)
    }

    fn run(&self) -> Option<Arc<Stream>> {
        hold(&self.f.run).clone()
    }

    fn open(&mut self, index: u32, rate: u32, form: u32) -> Result<(), End> {
        let (format, channels) = (form >> 8, form & 0xFF);
        // (nothing is made to fit: what is not known here is for another player)
        if format != FLOAT || channels != 2 || !(8_000..=192_000).contains(&rate) {
            return Err(End::Unsupported(format!(
                "format {format}, {channels} channels, {rate} Hz"
            )));
        }
        self.lines.retain(|l| l.index != index);
        self.lines.push(Line {
            index,
            rate,
            held: false,
            short: false,
        });
        self.f.rate.store(rate, Release);
        Ok(())
    }

    fn sound(&mut self, index: u32, bytes: usize) -> Result<(), End> {
        let line = *self.line(index).ok_or_else(astray)?;
        if bytes > MOST || !bytes.is_multiple_of(FRAME) {
            return Err(astray());
        }
        if line.short {
            self.f.gaps.fetch_add(1, AcqRel);
        }
        self.line(index).expect("just found").short = false;
        let run = self.run_for(line)?;
        let mut left = bytes;
        while left > 0 {
            let n = left.min(PIECE);
            self.read(n)?;
            left -= n;
            self.made.clear();
            let samples = self.bytes[..n].as_chunks::<4>().0;
            self.made.extend(samples.iter().map(|b| f32::from_le_bytes(*b)));
            self.f.frames.fetch_add((n / FRAME) as u64, AcqRel);
            self.put(&run)?;
        }
        Ok(())
    }

    /// `made` to the mixer; waits while enough is ahead.
    fn put(&mut self, run: &Stream) -> Result<(), End> {
        let all = self.made.len() / 2;
        let mut at = 0;
        loop {
            let sounds = self.sounds();
            if sounds {
                self.more_ms = 0;
            }
            let most = u64::from(frames(run.rate, AHEAD_MS + self.more_ms));
            let n = most.saturating_sub(run.frames.waiting()).min((all - at) as u64) as usize;
            at += run.frames.push(&self.made[at * 2..(at + n) * 2]);
            self.tell(all - at);
            self.may_flow(run, false);
            if at == all {
                return Ok(());
            }
            if sounds {
                let ms = (all - at) as u64 * 1000 / u64::from(run.rate) + 1;
                self.wait(Duration::from_millis(ms.max(5)));
            } else if self.more_ms < STILL_MS {
                if !self.wait(LOOK) {
                    self.more_ms += MORE_MS;
                }
            } else {
                self.wait(Duration::from_secs(3600));
            }
            if self.s.gone.load(Acquire) {
                return Err(End::Gone);
            }
        }
    }

    /// Until something was asked of the voice (true), or for this long.
    fn wait(&self, long: Duration) -> bool {
        let mut o = hold(&self.s.order);
        if !o.woken && !self.s.gone.load(Acquire) {
            o = self
                .s
                .wake
                .wait_timeout(o, long)
                .unwrap_or_else(PoisonError::into_inner)
                .0;
        }
        std::mem::take(&mut o.woken)
    }

    /// Where the samples of `line` go: behind those that are there, or into a new run.
    fn run_for(&mut self, line: Line) -> Result<Arc<Stream>, End> {
        let before = self.now.filter(|i| *i != line.index);
        self.now = Some(line.index);
        let mut from_us = 0;
        if let Some(run) = self.run() {
            if before.and_then(|i| self.line(i)).is_some_and(|l| l.held) {
                // (what the other line stands still with gives way)
                let new = self.begin(line.rate, 0);
                self.s.events.flushed();
                return Ok(new);
            }
            if run.rate == line.rate {
                let _o = hold(&self.s.order);
                if !run.over.load(Acquire) {
                    run.last.store(false, Release);
                    return Ok(run);
                }
                // (all of it was heard, and then there is more)
                from_us = self.s.told.read().at_us(u64::MAX);
            } else {
                self.play_out(&run)?;
            }
        }
        Ok(self.begin(line.rate, from_us))
    }

    /// The mixer has a new, empty run of samples; what it had is not heard any more.
    fn begin(&mut self, rate: u32, start_us: u64) -> Arc<Stream> {
        let s = self.s;
        self.again = true;
        let new = {
            let _o = hold(&s.order);
            s.target_us.store(start_us, Release);
            s.rate.store(rate, Release);
            let new = Arc::new(Stream {
                frames: Frames::keeping(
                    frames(rate, AHEAD_MS + STILL_MS) as usize,
                    frames(rate, BACK_MS) as usize,
                ),
                rate,
                own: true,
                start_us,
                turn: s.told.turn.fetch_add(1, AcqRel).wrapping_add(1),
                over: AtomicBool::new(false),
                last: AtomicBool::new(false),
            });
            self.f.follows.store(false, Release);
            *hold(&self.f.run) = Some(new.clone());
            new
        };
        s.send(Cmd::Stream(s.id, new.clone()));
        // (a run that was heard to its end stopped the voice)
        if s.asked.load(Acquire) == PLAY {
            s.send(Cmd::Play(s.id));
        }
        new
    }

    /// Waits until `run` was mixed to its end; not when it stands still, for then the next one takes its place.
    fn play_out(&mut self, run: &Stream) -> Result<(), End> {
        self.nothing_more();
        {
            let _o = hold(&self.s.order);
            self.f.follows.store(true, Release);
            run.over.store(true, Release);
        }
        while !self.s.ended(u64::MAX) && self.f.flows.load(Acquire) && self.s.asked.load(Acquire) == PLAY {
            self.tell(0);
            self.wait(Duration::from_millis(10));
            if self.s.gone.load(Acquire) {
                return Err(End::Gone);
            }
        }
        Ok(())
    }

    fn still(&mut self, index: u32, on: bool) {
        let Some(line) = self.line(index) else { return };
        line.held = on;
        line.short = false;
        if self.now != Some(index) {
            return;
        }
        if on {
            self.flow(false);
        } else if let Some(run) = self.run() {
            self.may_flow(&run, true);
        }
    }

    fn flush(&mut self, index: u32) {
        let Some(line) = self.line(index) else { return };
        line.short = false;
        let rate = line.rate;
        if self.now == Some(index) {
            self.begin(rate, 0);
            self.s.events.flushed();
        }
    }

    fn close(&mut self, index: u32) {
        let held = self.line(index).is_some_and(|l| l.held);
        let rate = self.line(index).map(|l| l.rate);
        self.lines.retain(|l| l.index != index);
        if self.now != Some(index) {
            return;
        }
        self.now = None;
        match rate {
            // (a sound server lets go of what a closed line stands still with)
            Some(rate) if held => {
                self.begin(rate, 0);
                self.s.events.flushed();
            }
            _ => self.nothing_more(),
        }
    }

    fn short(&mut self, index: u32) {
        // (after a flush the first of the new sound may take its time: nothing broke off)
        let p = self.s.told.read();
        let sounded = p.turn == self.s.told.turn.load(Acquire) && p.at_us(u64::MAX) > 0;
        let Some(line) = self.line(index) else { return };
        line.short = sounded && !line.held;
        if self.now == Some(index) {
            self.nothing_more();
        }
    }

    /// What is there is played to its end; as far as is known nothing follows.
    fn nothing_more(&mut self) {
        let Some(run) = self.run() else { return };
        {
            let _o = hold(&self.s.order);
            run.last.store(true, Release);
        }
        self.may_flow(&run, true);
    }

    /// There is something to be heard, once enough of it is there for the mixer to start (`all`: whatever there is).
    fn may_flow(&mut self, run: &Stream, all: bool) {
        let held = self.now.and_then(|i| self.line(i)).is_some_and(|l| l.held);
        if held || (self.f.flows.load(Acquire) && !self.again) {
            return;
        }
        let there = run.frames.waiting();
        if there >= u64::from(frames(run.rate, REFILL_MS)) || (all && there + self.unheard(run.rate) > 0) {
            self.again = false;
            self.flow(true);
        }
    }

    fn flow(&self, on: bool) {
        let was = {
            let _o = hold(&self.s.order);
            self.f.flows.swap(on, AcqRel)
        };
        if on || was {
            self.s.events.flows(on);
        }
    }

    /// Frames that were mixed and are not at the ear yet.
    fn unheard(&self, rate: u32) -> u64 {
        let mixed = self.s.engine.upgrade().map_or(0, |e| e.mixed());
        let (heard, at) = *hold(&self.f.heard);
        let mut since = 0;
        if self.sounds() {
            since = (at.elapsed().as_micros() as u64).min(SINCE_US) * u64::from(rate) / 1_000_000;
        }
        mixed.saturating_sub(heard + since)
    }

    /// The program is to know how long what it wrote takes to be heard. `rest`: frames read and not handed on yet.
    fn tell(&mut self, rest: usize) {
        let Some(run) = self.run() else {
            return self.write(0);
        };
        let (rate, there) = (run.rate, run.frames.waiting());
        let held = self.now.and_then(|i| self.line(i)).is_some_and(|l| l.held);
        let mut all = there + rest as u64;
        // (heard to its end: what is mixed since is silence)
        if all > 0 || held || !run.last.load(Acquire) || self.f.flows.load(Acquire) {
            all += self.unheard(rate);
        }
        self.write((all * 1_000_000 / u64::from(rate.max(1))).min(u64::from(u32::MAX)) as u32);
    }

    fn write(&mut self, us: u32) {
        if self
            .told_us
            .is_some_and(|t| t.abs_diff(us) < CHANGED_US && (us > 0 || t == 0))
        {
            return;
        }
        self.told_us = Some(us);
        self.f.ahead_us.store(us, Release);
        if let Some(f) = &self.ahead {
            keep(f, us);
        }
    }
}
