//! Sound another program writes into a pipe, as an output hears it. What writes here says what Soloist's sound stand-in
//! says (docs/SOLOIST_PHONE_SIREN_PLAN.md 4.2); no Soloist is anywhere near.
#![cfg(target_os = "linux")]

use siren_audio::{Came, Engine, Events, Mixer, Voice};
use std::fs::File;
use std::io::Write;
use std::os::unix::fs::OpenOptionsExt;
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, AtomicU32, Ordering::*};
use std::sync::{Arc, Condvar, Mutex, OnceLock};
use std::thread::JoinHandle;
use std::time::{Duration, Instant};

const CD: u32 = 44_100;
const FLOAT: u32 = 5 << 8 | 2;
const BLOCK: usize = 441;

/// What the app does: it plays when there is something to be heard, unless it holds the voice itself.
#[derive(Default)]
struct App {
    voice: OnceLock<Voice>,
    holds: AtomicBool,
    said: Mutex<Vec<String>>,
    new: Condvar,
}

impl App {
    fn say(&self, s: &str) {
        self.said.lock().unwrap().push(s.to_owned());
        self.new.notify_all();
    }
    fn wait(&self, s: &str) {
        let mut w = self.said.lock().unwrap();
        let end = Instant::now() + Duration::from_secs(10);
        while !w.iter().any(|x| x == s) {
            assert!(Instant::now() < end, "no {s}: {w:?}");
            w = self.new.wait_timeout(w, Duration::from_millis(200)).unwrap().0;
        }
    }
    fn said(&self) -> Vec<String> {
        self.said.lock().unwrap().clone()
    }
}

impl Events for App {
    fn ready(&self) {
        self.say("ready");
    }
    fn ended(&self) {
        self.say("ended");
    }
    fn failed(&self, _: String) {
        self.say("failed");
    }
    fn unsupported(&self, why: String) {
        self.say(&why);
    }
    fn flows(&self, on: bool) {
        // (the voice is there before anything is written)
        let v = self.voice.get().expect("made");
        match on {
            true if !self.holds.load(Acquire) => v.play(),
            true => {}
            false => v.pause(),
        }
        self.say(if on { "flows" } else { "stands" });
    }
    fn flushed(&self) {
        self.say("flushed");
    }
}

struct Rig {
    engine: Arc<Engine>,
    mixer: Mixer,
    app: Arc<App>,
    dir: PathBuf,
    /// All that came out, and for every frame whether its block was told to be the samples as they came.
    out: Vec<[f32; 2]>,
    plain: Vec<bool>,
    rates: Vec<u32>,
    /// Frames that were mixed and are not heard yet.
    lag: u64,
}

impl Rig {
    fn new() -> Self {
        static N: AtomicU32 = AtomicU32::new(0);
        let dir = std::env::temp_dir().join(format!("siren-pipe-{}-{}", std::process::id(), N.fetch_add(1, Relaxed)));
        std::fs::create_dir_all(&dir).unwrap();
        let made = std::process::Command::new("mkfifo").arg(dir.join("pipe")).status();
        assert!(made.unwrap().success());
        let (engine, mixer) = Engine::new(48_000);
        let app = Arc::new(App::default());
        let v = engine.pipe(dir.join("pipe"), Some(dir.join("ahead")), app.clone());
        assert!(app.voice.set(v).is_ok());
        app.wait("ready");
        Self {
            engine,
            mixer,
            app,
            dir,
            out: Vec::new(),
            plain: Vec::new(),
            rates: Vec::new(),
            lag: 0,
        }
    }

    fn voice(&self) -> &Voice {
        self.app.voice.get().unwrap()
    }

    fn came(&self) -> Came {
        self.voice().came().unwrap()
    }

    /// The number the program would read (ms).
    fn ahead_ms(&self) -> u32 {
        let b = std::fs::read(self.dir.join("ahead")).unwrap();
        u32::from_le_bytes(b.try_into().unwrap()) / 1000
    }

    fn block(&mut self) -> bool {
        let mut buf = [9.0; 2 * BLOCK];
        let f = self.mixer.fill(&mut buf);
        self.out.extend(buf.chunks(2).take(f.frames).map(|c| [c[0], c[1]]));
        self.plain.resize(self.out.len(), f.plain);
        if f.frames > 0 && self.rates.last() != Some(&f.rate) {
            self.rates.push(f.rate);
        }
        self.engine.tend(self.engine.mixed().saturating_sub(self.lag));
        f.playing
    }

    /// The output runs, as fast as one does, until `done`.
    fn until(&mut self, done: impl Fn(&Self) -> bool) {
        let (start, mut n) = (Instant::now(), 0);
        while !done(self) {
            assert!(start.elapsed() < Duration::from_secs(20), "{:?}", self.app.said());
            self.block();
            n += 1;
            let due = Duration::from_millis(10 * n);
            std::thread::sleep(due.saturating_sub(start.elapsed()));
        }
    }

    fn run_ms(&mut self, ms: u64) {
        let end = Instant::now() + Duration::from_millis(ms);
        self.until(|_| Instant::now() >= end);
    }

    fn until_said(&mut self, what: &str) {
        self.until(|r| r.app.said().iter().any(|s| s == what));
    }

    /// What came out from its first sample that is not silence to the last.
    fn sound(&self) -> &[[f32; 2]] {
        let loud = |f: &[f32; 2]| f[0] != 0.0;
        let Some(from) = self.out.iter().position(loud) else {
            return &[];
        };
        &self.out[from..=self.out.iter().rposition(loud).unwrap()]
    }

    fn writer(&self) -> Program {
        Program(File::options().write(true).open(self.dir.join("pipe")).unwrap())
    }
}

impl Drop for Rig {
    fn drop(&mut self) {
        self.voice().release();
        let _ = std::fs::remove_dir_all(&self.dir);
    }
}

/// The program's side of the pipe: line 1 unless said otherwise.
struct Program(File);

impl Program {
    fn message(&mut self, line: u32, kind: u32, a: u32, b: u32) {
        let head: Vec<u8> = [0x3152_4C53, kind | line << 16, a, b]
            .iter()
            .flat_map(|n| n.to_le_bytes())
            .collect();
        self.0.write_all(&head).unwrap();
    }
    fn open(&mut self, line: u32, rate: u32) {
        self.message(line, 1, rate, FLOAT);
    }
    fn data(&mut self, line: u32, frames: &[[f32; 2]]) {
        for piece in frames.chunks(1000) {
            self.message(line, 2, piece.len() as u32 * 8, 0);
            let bytes: Vec<u8> = piece.iter().flatten().flat_map(|s| s.to_le_bytes()).collect();
            self.0.write_all(&bytes).unwrap();
        }
    }
    fn pause(&mut self, on: bool) {
        self.message(1, 3, on.into(), 0);
    }
    fn flush(&mut self) {
        self.message(1, 4, 0, 0);
    }
    fn close(&mut self, line: u32) {
        self.message(line, 5, 0, 0);
    }
    /// It had nothing to give when it was due.
    fn short(&mut self) {
        self.message(1, 7, 0, 0);
    }
}

fn program(r: &Rig, does: impl FnOnce(&mut Program) + Send + 'static) -> JoinHandle<()> {
    let mut p = r.writer();
    std::thread::spawn(move || does(&mut p))
}

/// Never silence, and no two frames near each other the same; its right is the negative of its left.
fn tone(from: usize, frames: usize) -> Vec<[f32; 2]> {
    (from..from + frames)
        .map(|i| {
            let v = (i % 9973 + 1) as f32 / 20_000.0 + 0.1;
            [v, -v]
        })
        .collect()
}

fn ms(rate: u32, frames: usize) -> usize {
    frames * 1000 / rate as usize
}

#[test]
fn what_is_written_is_what_is_heard_to_the_sample() {
    let mut r = Rig::new();
    let all = tone(0, 70_000);
    let some = all.clone();
    let done = Arc::new(AtomicBool::new(false));
    let end = done.clone();
    let t = program(&r, move |p| {
        p.open(1, CD);
        p.data(1, &some);
        p.close(1);
        end.store(true, Release);
    });
    // nobody listens yet: the program waits, and no more is taken than is to be ahead
    r.app.wait("flows");
    std::thread::sleep(Duration::from_millis(400));
    assert!(!done.load(Acquire));
    let taken = ms(CD, r.came().frames as usize);
    assert!((550..=650).contains(&taken), "{taken} ms");
    r.until_said("ended");
    t.join().unwrap();
    assert!(r.sound() == all);
    assert_eq!(
        (r.rates.as_slice(), r.app.said().as_slice()),
        (&[CD][..], &["ready", "flows", "ended"].map(String::from)[..])
    );
    // (all but the two blocks it begins and ends in)
    let from = r.out.iter().position(|f| f[0] != 0.0).unwrap();
    assert!(r.plain[from + BLOCK..from + all.len() - BLOCK].iter().all(|p| *p));
    let c = r.came();
    assert_eq!((c.rate, c.frames, c.gaps, c.flows), (CD, 70_000, 0, false));
    // nothing plays any more: an output can come to rest
    assert!(!r.block());
}

#[test]
fn a_pause_keeps_what_was_not_heard_and_goes_on_there() {
    let mut r = Rig::new();
    let all = tone(0, 60_000);
    let some = all.clone();
    let mut p = r.writer();
    p.open(1, CD);
    let (first, rest) = (some[..20_000].to_vec(), some[20_000..].to_vec());
    let t = std::thread::spawn(move || {
        p.data(1, &first);
        p.pause(true);
        std::thread::sleep(Duration::from_millis(400));
        p.pause(false);
        p.data(1, &rest);
        p.close(1);
    });
    r.until_said("stands");
    let there = r.out.len();
    r.run_ms(200);
    // (its last 5 ms are on their way down)
    assert!(r.out[there + 2 * BLOCK..].iter().all(|f| f[0] == 0.0));
    r.until_said("ended");
    t.join().unwrap();
    // every frame is there once and in its order, those at the pause quieter
    let heard: Vec<_> = r.sound().iter().filter(|f| f[0] != 0.0).collect();
    assert!(all.len() - heard.len() <= 2, "{}", heard.len());
    let changed = heard.iter().filter(|f| !all.contains(f)).count();
    assert!(changed <= 2 * 221, "{changed}");
    assert!(r.sound().starts_with(&all[..5_000]) && r.sound().ends_with(&all[45_000..]));
    assert_eq!(r.app.said(), ["ready", "flows", "stands", "flows", "ended"]);
}

#[test]
fn nothing_old_is_heard_after_a_flush() {
    let mut r = Rig::new();
    let new = tone(0, 20_000);
    let some = new.clone();
    let t = program(&r, move |p| {
        p.open(1, CD);
        p.data(1, &[[0.9, 0.9]; 40_000]);
        p.flush();
        p.data(1, &some);
        p.close(1);
    });
    r.until_said("flushed");
    let there = r.out.len();
    r.until_said("ended");
    t.join().unwrap();
    // (what sounded goes down in 5 ms, under the first of the new, so that it does not click)
    let after = &r.out[there + BLOCK..];
    assert!(!after.iter().any(|f| f[0] > 0.0 && f[0] == f[1]));
    assert!(r.sound().ends_with(&new[BLOCK..]));
    assert_eq!(r.voice().position_ms(r.engine.mixed()), 453, "counted from the flush");
}

#[test]
fn a_line_at_another_rate_follows_the_last_sample_of_the_one_before() {
    let mut r = Rig::new();
    let (a, b) = (tone(0, 30_000), tone(500, 30_000));
    let (one, two) = (a.clone(), b.clone());
    let t = program(&r, move |p| {
        p.open(1, CD);
        p.data(1, &one);
        p.close(1);
        p.open(2, 48_000);
        p.data(2, &two);
        p.close(2);
    });
    r.app.wait("flows");
    r.until_said("ended");
    t.join().unwrap();
    assert_eq!(r.rates, [CD, 48_000]);
    assert!(r.sound().starts_with(&a) && r.sound().ends_with(&b));
    let between = &r.sound()[a.len()..r.sound().len() - b.len()];
    assert!(between.iter().all(|f| f[0] == 0.0));
    assert_eq!(r.came().rate, 48_000);
}

/// Should the program open a line for every song: one after the other without a gap, as one line would be.
#[test]
fn a_line_at_the_same_rate_joins_the_one_before() {
    let mut r = Rig::new();
    let all = tone(0, 60_000);
    let some = all.clone();
    let t = program(&r, move |p| {
        for (i, song) in some.chunks(20_000).enumerate() {
            p.open(i as u32 + 1, CD);
            p.data(i as u32 + 1, song);
            p.close(i as u32 + 1);
        }
    });
    r.until_said("ended");
    t.join().unwrap();
    assert!(r.sound() == all);
}

#[test]
fn a_program_that_is_too_slow_leaves_a_gap_and_goes_on() {
    let mut r = Rig::new();
    let all = tone(0, 40_000);
    let some = all.clone();
    let mut p = r.writer();
    p.open(1, CD);
    p.data(1, &some[..15_000]);
    r.until(|r| r.sound().len() >= 14_990);
    r.run_ms(100);
    p.short();
    r.until_said("ended");
    assert!(!r.came().flows);
    let t = std::thread::spawn(move || {
        p.data(1, &some[15_000..]);
        p.close(1);
    });
    r.until(|r| r.app.said().iter().filter(|s| *s == "ended").count() == 2);
    t.join().unwrap();
    assert_eq!((r.came().gaps, r.came().frames), (1, 40_000));
    assert_eq!(r.voice().position_ms(r.engine.mixed()), ms(CD, all.len()) as u64);
    assert!(r.sound().starts_with(&all[..14_000]) && r.sound().ends_with(&all[16_000..]));
}

/// Shorter than what a song waits for before it starts.
#[test]
fn a_sound_of_a_moment_is_heard_too() {
    let mut r = Rig::new();
    let mut p = r.writer();
    p.open(1, CD);
    p.data(1, &tone(0, 3_000));
    p.short();
    r.until_said("ended");
    assert!(r.sound() == tone(0, 3_000));
}

#[test]
fn a_pipe_out_of_step_fails_and_a_format_not_known_is_said() {
    let mut r = Rig::new();
    let mut p = r.writer();
    p.open(1, CD);
    p.data(1, &tone(0, 12_000));
    p.0.write_all(&[7; 16]).unwrap();
    r.app.wait("failed");
    // (what had come is still heard)
    r.until_said("ended");
    assert!(r.sound() == tone(0, 12_000));

    for (rate, form, why) in [
        (CD, 3 << 8 | 2, "format 3, 2 channels, 44100 Hz"),
        (CD, 5 << 8 | 1, "format 5, 1 channels, 44100 Hz"),
        (384_000, FLOAT, "format 5, 2 channels, 384000 Hz"),
    ] {
        let r = Rig::new();
        r.writer().message(1, 1, rate, form);
        r.app.wait(why);
    }
    // samples of a line nobody opened, half a frame, and a message that does not exist
    for (kind, a) in [(2, 8), (2, 12), (9, 0)] {
        let r = Rig::new();
        let mut p = r.writer();
        if a != 8 {
            p.open(1, CD);
        }
        p.message(1, kind, a, 0);
        r.app.wait("failed");
    }
}

#[test]
fn the_program_is_told_how_long_its_sound_takes() {
    let mut r = Rig::new();
    assert_eq!(r.ahead_ms(), 0);
    // (an output 200 ms from the ear)
    r.lag = 8_820;
    let t = program(&r, |p| {
        p.open(1, CD);
        p.data(1, &tone(0, 100_000));
    });
    r.run_ms(1200);
    // 600 ms ahead of the mixer, and those 200
    let told = r.ahead_ms();
    assert!((700..=830).contains(&told), "{told} ms");
    assert!(r.came().ahead_us.div_ceil(1000).abs_diff(told) <= 1);
    // nothing more is written: what there is goes on being heard, and the program knows it
    r.until(|r| r.came().frames == 100_000);
    t.join().unwrap();
    r.run_ms(150);
    let first = r.ahead_ms();
    r.run_ms(300);
    let then = r.ahead_ms();
    assert!((150..=450).contains(&(first - then)), "{first} ms, then {then} ms");
    program(&r, |p| p.close(1)).join().unwrap();
    r.until_said("ended");
    r.until(|r| r.ahead_ms() == 0);
}

/// The output runs on in silence for a moment, and only then the program closes its line.
#[test]
fn a_line_closed_after_its_last_sound_was_heard_says_nothing_new() {
    let mut r = Rig::new();
    r.lag = 6_615;
    program(&r, |p| {
        p.open(1, CD);
        p.data(1, &tone(0, 8_820));
        p.short();
    })
    .join()
    .unwrap();
    r.until_said("ended");
    r.run_ms(100);
    program(&r, |p| p.close(1)).join().unwrap();
    r.run_ms(300);
    assert_eq!(r.app.said(), ["ready", "flows", "ended"]);
    assert_eq!(r.ahead_ms(), 0);
}

/// Siren holds the voice before the program was told to stop: what the program says meanwhile is known when it goes on.
#[test]
fn a_flush_behind_a_held_voice_is_seen_while_it_is_held() {
    let mut r = Rig::new();
    let mut p = r.writer();
    p.open(1, CD);
    let stop = Arc::new(AtomicBool::new(false));
    let told = stop.clone();
    let t = std::thread::spawn(move || {
        while !told.load(Acquire) {
            p.data(1, &[[0.9, 0.9]; 1000]);
        }
        p.pause(true);
        p.flush();
        p.pause(false);
        p.data(1, &tone(0, 20_000));
        p.close(1);
    });
    r.run_ms(300);
    r.app.holds.store(true, Release);
    r.voice().pause();
    r.run_ms(50);
    stop.store(true, Release);
    r.until_said("flushed");
    r.app.wait("stands");
    let there = r.out.len();
    r.app.holds.store(false, Release);
    r.voice().play();
    r.until_said("ended");
    t.join().unwrap();
    assert!(!r.out[there..].iter().any(|f| f[0] > 0.0 && f[0] == f[1]));
    assert!(r.sound().ends_with(&tone(0, 20_000)));
}

/// The output is opened anew while the voice stands still: what the old one held is not lost.
#[test]
fn a_held_voice_goes_back_to_what_was_heard() {
    let mut r = Rig::new();
    let all = tone(0, 60_000);
    let some = all.clone();
    let t = program(&r, move |p| {
        p.open(1, CD);
        p.data(1, &some);
        p.close(1);
    });
    r.until(|r| r.sound().len() >= 20_000);
    let from = r.out.iter().position(|f| f[0] != 0.0).unwrap();
    // the output stands still with the last 300 ms, and is thrown away
    let heard = r.out.len() - 13_230;
    r.voice().pause();
    r.voice().seek(r.voice().position_ms(heard as u64));
    r.engine.cut();
    r.out.truncate(heard);
    r.app.holds.store(false, Release);
    r.voice().play();
    r.until_said("ended");
    t.join().unwrap();
    let again: Vec<_> = r.out[heard..].iter().filter(|f| f[0] != 0.0).collect();
    // (from the ms it was in, and up in 5 ms as after any pause)
    let at = heard - from;
    let missing = (all.len() - at) as i64 - again.len() as i64;
    assert!((-45..=2).contains(&missing), "{missing}");
    assert!(again.ends_with(&all[at + 300..].iter().collect::<Vec<_>>()));
}

#[test]
fn a_voice_that_stands_still_stays_so_when_another_plays() {
    let mut r = Rig::new();
    let mut p = r.writer();
    p.open(1, CD);
    p.data(1, &tone(0, 20_000));
    r.until(|r| r.sound().len() >= 5_000);
    // (paused with its output, which another song then takes and empties: no block in between)
    r.voice().pause();
    r.engine.cut();
    let there = r.out.len();
    r.run_ms(100);
    assert!(r.out[there..].iter().all(|f| f[0] == 0.0));
    assert!(!r.voice().playing(r.engine.mixed()));
}

#[test]
fn a_voice_let_go_leaves_the_pipe() {
    let r = Rig::new();
    let pipe = r.dir.join("pipe");
    let listens = || File::options().write(true).custom_flags(0o4000).open(&pipe).is_ok();
    assert!(listens());
    r.voice().release();
    let end = Instant::now() + Duration::from_secs(5);
    while std::fs::metadata(r.dir.join("ahead")).is_ok() && r.app.voice.get().is_some() && Instant::now() < end {
        // (the second way in stays open with the voice: it is the reader that must be gone)
        if !reads(&pipe) {
            return;
        }
        std::thread::sleep(Duration::from_millis(5));
    }
    panic!("still read");
}

/// Someone of this process has `pipe` open for reading.
fn reads(pipe: &std::path::Path) -> bool {
    std::fs::read_dir("/proc/self/fd").unwrap().flatten().any(|e| {
        let info = std::fs::read_to_string(format!("/proc/self/fdinfo/{}", e.file_name().to_string_lossy()))
            .unwrap_or_default();
        let flags = info
            .lines()
            .find_map(|l| l.strip_prefix("flags:"))
            .and_then(|f| u32::from_str_radix(f.trim(), 8).ok());
        std::fs::read_link(e.path()).is_ok_and(|p| p == pipe) && flags.is_some_and(|f| f & 3 != 1)
    })
}

#[test]
fn a_file_that_is_no_pipe_is_refused() {
    let r = Rig::new();
    let app = Arc::new(App::default());
    std::fs::write(r.dir.join("file"), [0; 64]).unwrap();
    let _v = r.engine.pipe(r.dir.join("file"), None, app.clone());
    app.wait("failed");
}
