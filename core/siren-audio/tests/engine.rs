//! Songs opened, joined, faded and moved, as an output hears them.

use siren_audio::gain::Curve;
use siren_audio::source::{Held, Source};
use siren_audio::{Engine, Events, Mixer, Voice};
use std::io;
use std::sync::{Arc, Condvar, Mutex};
use std::time::{Duration, Instant};

const RATE: u32 = 48_000;

struct Bytes(Vec<u8>);

impl Source for Bytes {
    fn read_at(&self, pos: u64, buf: &mut [u8]) -> io::Result<usize> {
        let from = (pos as usize).min(self.0.len());
        let n = buf.len().min(self.0.len() - from);
        buf[..n].copy_from_slice(&self.0[from..from + n]);
        Ok(n)
    }
    fn len(&self) -> u64 {
        self.0.len() as u64
    }
}

/// A WAV of 32-bit floats; `sample` gives frame i's left, the right is its negative.
fn wav(rate: u32, frames: usize, sample: impl Fn(usize) -> f32) -> Vec<u8> {
    let data = frames as u32 * 8;
    let mut b = b"RIFF".to_vec();
    b.extend((36 + data).to_le_bytes());
    b.extend(b"WAVEfmt \x10\0\0\0\x03\0\x02\0");
    b.extend(rate.to_le_bytes());
    b.extend((rate * 8).to_le_bytes());
    b.extend([8, 0, 32, 0]);
    b.extend(b"data");
    b.extend(data.to_le_bytes());
    b.extend(
        (0..frames)
            .flat_map(|i| [sample(i), -sample(i)])
            .flat_map(f32::to_le_bytes),
    );
    b
}

#[derive(Default)]
struct Heard {
    what: Mutex<Vec<String>>,
    new: Condvar,
}

impl Heard {
    fn say(&self, s: &str) {
        self.what.lock().unwrap().push(s.to_owned());
        self.new.notify_all();
    }
    fn wait(&self, s: &str) {
        let mut w = self.what.lock().unwrap();
        let end = Instant::now() + Duration::from_secs(10);
        while !w.iter().any(|x| x == s) {
            assert!(Instant::now() < end, "no {s}: {w:?}");
            w = self.new.wait_timeout(w, Duration::from_secs(1)).unwrap().0;
        }
    }
    fn all(&self) -> Vec<String> {
        self.what.lock().unwrap().clone()
    }
}

struct Teller(Arc<Heard>, &'static str);

impl Events for Teller {
    fn ready(&self) {
        self.0.say(&format!("{} ready", self.1));
    }
    fn ended(&self) {
        self.0.say(&format!("{} ended", self.1));
    }
    fn failed(&self, _: String) {
        self.0.say(&format!("{} failed", self.1));
    }
    fn unsupported(&self, _: String) {
        self.0.say(&format!("{} unsupported", self.1));
    }
}

struct Rig {
    engine: Arc<Engine>,
    mixer: Mixer,
    told: Arc<Heard>,
    /// All that came out, left and right.
    out: Vec<[f32; 2]>,
    rates: Vec<u32>,
    /// For every frame that came out, whether its block was told to be one song's own samples.
    plain: Vec<bool>,
}

impl Rig {
    fn new() -> Self {
        let (engine, mixer) = Engine::new(RATE);
        Self {
            engine,
            mixer,
            told: Arc::default(),
            out: Vec::new(),
            rates: vec![RATE],
            plain: Vec::new(),
        }
    }

    fn open(&self, name: &'static str, src: impl Source + 'static, start_ms: u64) -> Voice {
        let v = self.engine.open(
            move || Ok(Arc::new(src) as _),
            start_ms,
            Arc::new(Teller(self.told.clone(), name)),
        );
        self.told.wait(&format!("{name} ready"));
        // (no output takes seconds of a song in a moment, as these tests do)
        self.settle();
        v
    }

    /// The output runs for `frames`; what it plays is heard at once.
    fn run(&mut self, frames: usize) -> bool {
        let mut playing = true;
        let end = self.out.len() + frames;
        while self.out.len() < end {
            let mut buf = vec![9.0; 2 * 441.min(end - self.out.len())];
            let f = self.mixer.fill(&mut buf);
            self.out.extend(buf.chunks(2).take(f.frames).map(|c| [c[0], c[1]]));
            if Some(&f.rate) != self.rates.last() {
                self.rates.push(f.rate);
            }
            self.plain.resize(self.out.len(), f.plain);
            playing = f.playing;
            self.engine.tend(self.engine.mixed());
        }
        playing
    }

    /// Long enough for the threads that decode to do what was asked.
    fn settle(&self) {
        std::thread::sleep(Duration::from_millis(150));
    }

    fn heard(&self) -> u64 {
        self.engine.mixed()
    }
}

fn saw(i: usize) -> f32 {
    (i % 997) as f32 / 2000.0 - 0.2
}

#[test]
fn a_song_comes_out_as_it_is_and_tells_its_end_once_it_was_heard() {
    let mut r = Rig::new();
    let v = r.open("a", Bytes(wav(RATE, 30_000, saw)), 0);
    assert_eq!((v.duration_ms(), v.position_ms(0), v.playing(0)), (625, 0, false));
    v.play();
    assert!(v.playing(0));
    r.run(12_000);
    assert_eq!(v.position_ms(r.heard()), 250);
    // (an output that is 4,800 frames behind)
    assert_eq!(v.position_ms(r.heard() - 4_800), 150);
    r.run(17_999);
    assert!(v.playing(r.heard()) && !r.told.all().contains(&"a ended".to_owned()));
    r.run(1);
    r.told.wait("a ended");
    assert_eq!((v.playing(r.heard()), v.position_ms(r.heard())), (false, 625));
    assert!(!r.run(500));
    let want: Vec<_> = (0..30_000).map(|i| [saw(i), -saw(i)]).chain([[0.0; 2]; 500]).collect();
    assert!(r.out == want);
    assert_eq!(r.told.all(), ["a ready", "a ended"]);
}

/// The last song of a list is kept after its end, and ▶ then only starts it (as Android's MediaPlayer took it).
#[test]
fn a_song_that_ended_starts_again_from_its_first_frame() {
    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 10_000, saw)), 0);
    a.play();
    r.run(10_500);
    r.told.wait("a ended");
    a.play();
    assert_eq!((a.playing(r.heard()), a.position_ms(r.heard())), (true, 0));
    r.settle();
    r.run(5_000);
    assert!((0..5_000).all(|i| r.out[10_500 + i] == [saw(i), -saw(i)]));
    // paused and gone on in the middle it does not go back
    a.pause();
    a.play();
    r.run(5_000);
    assert!((0..10_000).all(|i| r.out[10_500 + i] == [saw(i), -saw(i)]));
    assert_eq!(r.told.all(), ["a ready", "a ended", "a ended"]);
}

/// The output asks for more before the thread that decodes has gone back to the start.
#[test]
fn a_song_sent_back_at_its_end_sounds_also_when_the_output_is_quicker() {
    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 10_000, saw)), 0);
    let again = |r: &mut Rig, what: &str| {
        r.run(441);
        r.settle();
        let from = r.out.len() - 441;
        r.run(5_000);
        let starts = |i: usize| (0..4_000).all(|k| r.out[i + k] == [saw(k), -saw(k)]);
        assert!((from..r.out.len() - 4_000).any(starts), "not heard after {what}");
    };
    a.play();
    r.run(10_500);
    r.told.wait("a ended");
    a.play();
    again(&mut r, "a play");
    // (from within its last block)
    a.seek(208);
    r.settle();
    r.run(1);
    a.seek(0);
    again(&mut r, "a seek");
    assert!(a.playing(r.heard()));
}

#[test]
fn a_song_that_follows_starts_on_the_very_next_frame() {
    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 20_001, saw)), 0);
    let b = r.open("b", Bytes(wav(RATE, 20_000, |i| saw(i + 20_001))), 0);
    a.follow(Some(&b));
    a.play();
    r.run(40_001);
    assert!(r.out.iter().enumerate().all(|(i, f)| *f == [saw(i), -saw(i)]));
    assert_eq!(r.told.all(), ["a ready", "b ready", "a ended", "b ended"]);
}

#[test]
fn a_long_song_after_another_is_decoded_on_with_nobody_asking() {
    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 9_600, saw)), 0);
    let b = r.open("b", Bytes(wav(RATE, RATE as usize * 8, |i| saw(i + 9_600))), 0);
    a.follow(Some(&b));
    a.play();
    r.run(9_600 + RATE as usize * 3);
    std::thread::sleep(Duration::from_millis(1700));
    r.run(RATE as usize * 3);
    std::thread::sleep(Duration::from_millis(1700));
    r.run(RATE as usize * 2);
    assert!(r.out.iter().enumerate().all(|(i, f)| *f == [saw(i), -saw(i)]));
    assert!(!a.playing(r.heard()));
}

#[test]
fn a_following_song_at_another_rate_waits_for_the_output_to_change() {
    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 5_000, saw)), 0);
    let b = r.open("b", Bytes(wav(44_100, 5_000, saw)), 0);
    a.follow(Some(&b));
    a.play();
    r.run(4_000);
    assert_eq!(r.rates, [RATE]);
    r.run(8_000);
    assert_eq!(r.rates, [RATE, 44_100]);
    let at = r.out.iter().skip(5_000).position(|f| *f != [0.0; 2]).unwrap() + 5_000;
    assert!(at < 5_500, "{at}");
    assert!((0..5_000).all(|i| r.out[at + i] == [saw(i), -saw(i)]));
    assert_eq!(b.position_ms(r.heard()), 113);
}

#[test]
fn the_song_that_was_to_follow_can_be_taken_back() {
    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 10_000, saw)), 0);
    let b = r.open("b", Bytes(wav(RATE, 10_000, saw)), 0);
    a.follow(Some(&b));
    a.follow(None);
    a.play();
    r.run(15_000);
    assert!(r.out[10_000..].iter().all(|f| *f == [0.0; 2]));
    assert!(!b.playing(r.heard()));
}

#[test]
fn a_seek_goes_to_its_frame_without_a_click() {
    let mut r = Rig::new();
    let tone = |i: usize| (i as f32 * 0.02).sin() * 0.5;
    let a = r.open("a", Bytes(wav(RATE, 200_000, tone)), 0);
    a.play();
    r.run(5_000);
    a.seek(2_000);
    assert_eq!(a.position_ms(r.heard()), 2_000);
    r.settle();
    r.run(10_000);
    assert!(r.out.windows(2).all(|w| (w[1][0] - w[0][0]).abs() < 0.03));
    // (after the 5 ms it takes to come up)
    let at = r.out.iter().rposition(|f| *f == [0.0; 2]).map_or(5_000, |i| i + 1);
    let song = |i: usize| tone(96_000 + i - 5_000);
    assert!((6_000..15_000).all(|i| r.out[i] == [song(i), -song(i)]), "{at}");
    assert_eq!(a.position_ms(r.heard()), 2_208);
}

#[test]
fn a_pause_and_a_play_leave_nothing_out() {
    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 50_000, saw)), 0);
    a.play();
    r.run(10_000);
    // the output stands still meanwhile
    a.pause();
    assert!(!a.playing(r.heard()));
    a.play();
    r.run(10_000);
    assert!(r.out.iter().enumerate().all(|(i, f)| *f == [saw(i), -saw(i)]));
    // one that goes on hears it stop, and start again at the same place
    a.pause();
    assert!(r.run(100));
    assert!(!r.run(1_900));
    assert!(r.out[20_240..].iter().all(|f| *f == [0.0; 2]));
    let at = a.position_ms(r.heard());
    assert_eq!(at, 421);
    a.play();
    r.run(1_000);
    assert!((240..1_000).all(|i| r.out[22_000 + i][0] == saw(20_240 + i)));
}

/// The preview feed: the song that played waits, others at other rates are heard and let go, and it goes on with the
/// very next frame.
#[test]
fn a_song_that_waits_while_others_are_heard_goes_on_where_it_was() {
    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 50_000, saw)), 0);
    a.play();
    r.run(10_000);
    a.pause();
    r.run(1_000);
    let at = a.position_ms(r.heard());
    for name in ["b", "c"] {
        let b = r.open(name, Held(wav(44_100, 5_000, saw)), 0);
        let from = r.out.len();
        b.play();
        r.run(8_000);
        let first = (from..r.out.len()).find(|i| r.out[*i] != [0.0; 2]).unwrap();
        assert!((0..5_000).all(|i| r.out[first + i] == [saw(i), -saw(i)]), "{name}");
        r.told.wait(&format!("{name} ended"));
        assert_eq!(a.position_ms(r.heard()), at, "{name}");
        assert!(!a.playing(r.heard()));
        b.release();
    }
    let from = r.out.len();
    a.play();
    r.run(6_000);
    assert_eq!(r.rates, [RATE, 44_100, RATE]);
    assert!(!r.told.all().contains(&"a ended".to_owned()));
    // (it comes up over 5 ms, the first frame of which is silent)
    let first = (from..r.out.len()).find(|i| r.out[*i] != [0.0; 2]).unwrap() - 1;
    assert!((240..4_000).all(|i| r.out[first + i][0] == saw(10_240 + i)));
}

#[test]
fn a_crossfade_keeps_the_power_level_all_the_way() {
    let mut r = Rig::new();
    // (two sounds that have nothing in common, of the same power)
    let a = r.open("a", Bytes(wav(RATE, 200_000, |i| (i as f32 * 0.05).sin() * 0.4)), 0);
    let b = r.open("b", Bytes(wav(44_100, 200_000, |i| (i as f32 * 0.0371).sin() * 0.4)), 0);
    a.play();
    r.run(48_000);
    a.fade(Curve::CrossOut, None, 0.0, 1_000);
    b.fade(Curve::CrossIn, Some(0.0), 1.0, 1_000);
    b.play();
    r.settle();
    r.run(96_000);
    assert_eq!(r.rates, [RATE], "the one that comes in is changed to the output's rate");
    let power = |from: usize| r.out[from..from + 4_800].iter().map(|f| f[0] * f[0]).sum::<f32>() / 4_800.0;
    for at in (0..135_000).step_by(4_800) {
        assert!((power(at) - 0.08).abs() < 0.006, "at {at}: {}", power(at));
    }
    let end = r.heard();
    assert!((1_995..=2_005).contains(&b.position_ms(end)), "{}", b.position_ms(end));
}

#[test]
fn gains_go_over_the_songs_own_level_and_the_sum_stays_playable() {
    let mut r = Rig::new();
    let a = r.open(
        "a",
        Bytes(wav(RATE, 96_000, |i| {
            (i as f32 * 0.01).sin() * if i > 40_000 && i < 60_000 { 0.9 } else { 0.2 }
        })),
        0,
    );
    a.gain(3.0, 1.5);
    a.play();
    r.run(96_000);
    assert!(r.out.iter().all(|f| f[0].abs() <= 1.00001 && f[1].abs() <= 1.00001));
    let peak = |from: usize, to: usize, c: usize| r.out[from..to].iter().fold(0f32, |m, f| m.max(f[c].abs()));
    assert!((peak(1_000, 39_000, 0) - 0.6).abs() < 1e-3 && (peak(1_000, 39_000, 1) - 0.3).abs() < 1e-3);
    assert!(peak(45_000, 60_000, 0) > 0.9);
    assert!((peak(90_000, 96_000, 0) - 0.6).abs() < 1e-3);
    // (turned down as a whole, not cut off at the top)
    let turned = |i: usize| r.out[i][0] / ((i as f32 * 0.01).sin() * 2.7);
    let some: Vec<f32> = (50_000..59_000)
        .filter(|i| (*i as f32 * 0.01).sin().abs() > 0.1)
        .map(turned)
        .collect();
    assert!(some.iter().all(|k| (0.36..0.40).contains(k)));
}

#[test]
fn a_fade_out_and_in_follows_its_curve() {
    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 96_000, |_| 0.5)), 0);
    a.play();
    r.run(4_800);
    a.fade(Curve::Smooth, None, 0.0, 100);
    r.run(4_801);
    for i in 0..=4_800 {
        let x = i as f32 / 4_800.0;
        let k = 1.0 - x * x * (3.0 - 2.0 * x);
        assert!((r.out[4_800 + i][0] - 0.5 * k).abs() < 1e-4, "{i}");
    }
    r.run(100);
    assert_eq!(r.out[9_650], [0.0, -0.0]);
}

#[test]
fn a_song_faded_out_and_stopped_is_whole_again_when_it_starts() {
    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 96_000, |_| 0.5)), 0);
    a.play();
    r.run(4_800);
    a.fade(Curve::Smooth, None, 0.0, 100);
    r.run(4_700);
    a.pause();
    a.fade(Curve::Smooth, None, 1.0, 0);
    r.run(2_000);
    // (no blip on the way out)
    assert!(r.out[9_000..].windows(2).all(|w| w[1][0] <= w[0][0]) && r.out[10_000][0] == 0.0);
    a.play();
    r.run(2_000);
    assert_eq!(r.out[13_000], [0.5, -0.5]);
    // and a fade that starts somewhere else goes there without a jump
    a.fade(Curve::Smooth, Some(0.0), 1.0, 100);
    r.run(6_000);
    assert!(r.out[13_000..].windows(2).all(|w| (w[1][0] - w[0][0]).abs() < 0.003));
    assert!(r.out[13_500..].iter().any(|f| f[0] < 0.02) && r.out[19_000][0] == 0.5);
}

#[test]
fn a_skip_while_paused_is_not_heard_of() {
    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 96_000, |_| 0.5)), 0);
    a.play();
    r.run(4_800);
    a.pause();
    a.release();
    r.engine.cut();
    let b = r.open("b", Bytes(wav(RATE, 96_000, |_| -0.25)), 0);
    b.play();
    r.run(4_800);
    assert!(r.out[4_800..].iter().all(|f| *f == [-0.25, 0.25]));
}

/// Its bytes stop coming after `good`, but for the last ones (where a reader looks for tags when it opens it).
struct Breaks {
    bytes: Vec<u8>,
    good: u64,
}

impl Source for Breaks {
    fn read_at(&self, pos: u64, buf: &mut [u8]) -> io::Result<usize> {
        let end = if pos >= self.len() - 9_000 {
            self.len()
        } else {
            self.good
        };
        if pos >= end && pos < self.len() {
            return Err(io::Error::other("gone"));
        }
        let n = buf.len().min(end.saturating_sub(pos) as usize);
        buf[..n].copy_from_slice(&self.bytes[pos as usize..pos as usize + n]);
        Ok(n)
    }
    fn len(&self) -> u64 {
        self.bytes.len() as u64
    }
}

#[test]
fn a_stream_that_breaks_is_heard_to_where_it_came() {
    let mut r = Rig::new();
    let bytes = wav(RATE, 96_000, saw);
    let a = r.open(
        "a",
        Breaks {
            bytes,
            good: 44 + 8 * 40_000,
        },
        0,
    );
    a.play();
    r.settle();
    r.run(30_000);
    assert_eq!(r.told.all(), ["a ready"]);
    r.run(30_000);
    r.told.wait("a failed");
    assert!(!r.told.all().contains(&"a ended".to_owned()));
    let at = a.position_ms(r.heard());
    assert!((700..=834).contains(&at), "{at}");
}

#[test]
fn what_is_no_song_is_told() {
    let r = Rig::new();
    let v = [
        ("text", b"this is no song at all, only words".to_vec()),
        ("nothing", vec![]),
        ("six", {
            let mut b = wav(RATE, 100, saw);
            b[22] = 6;
            b
        }),
    ]
    .map(|(name, b)| {
        (
            name,
            r.engine.open(
                move || Ok(Arc::new(Bytes(b)) as _),
                0,
                Arc::new(Teller(r.told.clone(), name)),
            ),
        )
    });
    for (name, _) in &v {
        r.told.wait(&format!("{name} unsupported"));
    }
    let _gone = r.engine.open(
        || Err(io::Error::other("not there")),
        0,
        Arc::new(Teller(r.told.clone(), "gone")),
    );
    r.told.wait("gone failed");
}

/// docs/WIRED_LOSSLESS_PLAN.md 13.3: a song at its own level is told to be untouched, over a gapless join too.
#[test]
fn what_nothing_was_done_to_is_told_as_plain() {
    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 20_001, saw)), 0);
    let b = r.open("b", Bytes(wav(RATE, 20_000, |i| saw(i + 20_001))), 0);
    a.follow(Some(&b));
    a.play();
    r.run(441 * 90);
    assert!(r.out.iter().enumerate().all(|(i, f)| *f == [saw(i), -saw(i)]));
    assert!(r.plain.iter().all(|p| *p));
    r.run(441 * 5);
    assert!(!r.plain[r.plain.len() - 1], "nothing plays: nothing is told of it");
}

#[test]
fn a_level_a_pause_and_a_seek_are_not_plain_while_they_last() {
    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 400_000, saw)), 0);
    a.play();
    r.run(4_410);
    assert!(r.plain.iter().all(|p| *p));
    a.gain(1.0, 0.9);
    let from = r.out.len();
    r.run(8_820);
    assert!(r.plain[from..].iter().all(|p| !p), "one side's level is enough");
    a.gain(1.0, 1.0);
    let from = r.out.len();
    r.run(8_820);
    assert!(!r.plain[from], "on its way back");
    assert!(r.plain[from + 441..].iter().all(|p| *p));
    a.pause();
    let from = r.out.len();
    r.run(4_410);
    assert!(r.plain[from..].iter().all(|p| !p));
    a.play();
    let from = r.out.len();
    r.run(4_410);
    assert!(!r.plain[from], "it comes up softly");
    assert!(r.plain[from + 441..].iter().all(|p| *p));
    a.seek(4_000);
    r.settle();
    let from = r.out.len();
    r.run(4_410);
    assert!(!r.plain[from], "the last of the old place under the new one");
    assert!(r.plain[from + 441..].iter().all(|p| *p));
}

#[test]
fn a_fade_two_songs_and_the_limiter_are_not_plain() {
    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 200_000, saw)), 0);
    a.play();
    r.run(4_410);
    a.fade(Curve::Smooth, None, 0.5, 100);
    let from = r.out.len();
    r.run(8_820);
    assert!(
        r.plain[from..].iter().all(|p| !p),
        "during the fade and at the level it leaves"
    );

    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 200_000, |i| saw(i) * 0.25)), 0);
    let b = r.open("b", Bytes(wav(RATE, 200_000, |i| saw(i) * 0.25)), 0);
    a.play();
    r.run(4_410);
    assert!(r.plain.iter().all(|p| *p));
    b.play();
    let from = r.out.len();
    r.run(8_820);
    assert!(r.plain[from..].iter().all(|p| !p), "two at once");

    let mut r = Rig::new();
    let a = r.open(
        "a",
        Bytes(wav(RATE, 200_000, |i| {
            if (20_000..20_100).contains(&i) { 1.5 } else { saw(i) }
        })),
        0,
    );
    a.play();
    r.run(441 * 40);
    assert!(r.plain.iter().all(|p| *p));
    r.run(441 * 10);
    assert!(!r.plain[20_050], "a file's sample over full scale is held down");
}

#[test]
fn a_song_made_for_another_rate_is_not_plain() {
    let mut r = Rig::new();
    let b = r.open("b", Bytes(wav(44_100, 200_000, saw)), 0);
    b.play();
    r.run(8_820);
    assert_eq!(r.rates, [RATE, 44_100]);
    assert!(r.plain.iter().all(|p| *p), "the output took the song's own rate");

    // (started over another one, it is made to fit that one's, and stays so)
    let mut r = Rig::new();
    let a = r.open("a", Bytes(wav(RATE, 30_000, saw)), 0);
    let b = r.open("b", Bytes(wav(44_100, 200_000, saw)), 0);
    a.play();
    r.run(4_410);
    b.play();
    r.settle();
    r.run(48_510);
    assert_eq!(r.rates, [RATE]);
    assert!(!a.playing(r.heard()) && b.playing(r.heard()));
    assert!(r.plain[4_410..].iter().all(|p| !p));
}

/// Exclusive output on a PC: the device takes some rates only.
#[test]
fn a_song_is_made_for_what_the_output_takes_and_goes_on_where_it_was() {
    let tone = |rate: u32| move |i: usize| (i as f32 * 100.0 * std::f32::consts::TAU / rate as f32).sin() * 0.5;
    let mut r = Rig::new();
    r.engine.takes(&[RATE, 96_000], 0);
    let a = r.open("a", Bytes(wav(88_200, 88_200 * 2, tone(88_200))), 0);
    a.play();
    r.run(48_000);
    assert_eq!(r.rates, [RATE, 96_000]);
    assert!(r.plain.iter().all(|p| !p), "it was changed");
    assert_eq!((a.duration_ms(), a.position_ms(r.heard())), (2_000, 500));

    // shared with other programs again: at its own rate, from the frame that is heard (4,800 are not yet, and are thrown away)
    r.engine.takes(&[], r.heard() - 4_800);
    r.engine.cut();
    assert_eq!(a.position_ms(r.heard()), 450);
    r.settle();
    let from = r.out.len();
    r.run(44_100);
    assert_eq!(r.rates, [RATE, 96_000, 88_200]);
    assert_eq!(a.position_ms(r.heard()), 950);
    let at = 88_200 * 450 / 1_000;
    assert!((1_000..44_100).all(|i| (r.out[from + i][0] - tone(88_200)(at + i)).abs() < 1e-3));
    assert!(r.plain[from + 1_000..].iter().all(|p| *p));

    // a song that fits is left alone, and one that came to its end stays there
    r.engine.takes(&[44_100, 88_200], r.heard());
    let from = r.out.len();
    r.run(100_000);
    assert!(r.plain[from..from + 80_000].iter().all(|p| *p));
    r.told.wait("a ended");
    r.engine.takes(&[96_000], r.heard());
    r.settle();
    assert_eq!((a.playing(r.heard()), a.position_ms(r.heard())), (false, 2_000));
    a.play();
    r.settle();
    r.run(9_600);
    assert_eq!((a.position_ms(r.heard()), r.rates.last()), (100, Some(&96_000)));
}
