//! A YouTube stream read in small ranges, kept in memory only, its address asked again once when refused (as the app's
//! YtmRangeTest had it).

use siren_sources::ytm::range::{Fault, Range, Runner, SoundFirst, TRIES, threads};
use siren_sources::ytm::stream::Audio;
use std::sync::atomic::{AtomicBool, AtomicI64, AtomicU32, Ordering::Relaxed};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::{Duration, Instant};

const OLD: &str = "https://old.googlevideo.com/v?x";
const NEW: &str = "https://new.googlevideo.com/v?x";

fn file() -> Vec<u8> {
    (0..2500).map(|i| (i % 251) as u8).collect()
}

fn part(from: i64, to: i64) -> Vec<u8> {
    file()[from as usize..=to as usize].to_vec()
}

fn audio(url: &str) -> Audio {
    Audio {
        video_id: "abcdefghijk".into(),
        url: url.into(),
        itag: 140,
        bytes: 2500,
        client: "ANDROID_VR 1.65.10".into(),
        ua: "UA-1".into(),
        expires_at_ms: i64::MAX,
        ..Audio::default()
    }
}

fn at_once() -> Runner {
    Arc::new(|job| job())
}

type Job = Box<dyn FnOnce() + Send>;

/// What a stream asked for, and what it is answered.
#[derive(Default)]
struct Web {
    asked: Mutex<Vec<(String, i64, i64)>>,
    refreshes: AtomicU32,
    now: AtomicI64,
}

impl Web {
    fn new() -> Arc<Web> {
        let w = Web::default();
        w.now.store(1_000_000, Relaxed);
        Arc::new(w)
    }

    fn asked(&self) -> Vec<(String, i64, i64)> {
        self.asked.lock().unwrap().clone()
    }

    fn refreshes(&self) -> u32 {
        self.refreshes.load(Relaxed)
    }

    fn open(
        self: &Arc<Web>,
        a: Audio,
        chunk: i64,
        answer: impl Fn(&Audio, i64, i64) -> Result<Vec<u8>, Fault> + Send + Sync + 'static,
        refresh: impl Fn() -> Option<Audio> + Send + Sync + 'static,
    ) -> Range {
        let (one, two, clock) = (self.clone(), self.clone(), self.clone());
        Range::new(
            a,
            Box::new(move |a, from, to| {
                one.asked.lock().unwrap().push((a.url.clone(), from, to));
                answer(a, from, to)
            }),
            Box::new(move || {
                two.refreshes.fetch_add(1, Relaxed);
                refresh()
            }),
            at_once(),
            Arc::new(move || clock.now.load(Relaxed)),
        )
        .small(chunk)
    }
}

fn read_all(r: &Range) -> Vec<u8> {
    let mut out = Vec::new();
    loop {
        let b = r.read(out.len() as i64, 700).unwrap();
        if b.is_empty() {
            return out;
        }
        out.extend(b);
    }
}

#[test]
fn the_whole_file_comes_in_ranges_with_the_clients_agent() {
    let w = Web::new();
    let r = w.open(
        audio(NEW),
        1000,
        |a, from, to| {
            assert_eq!(a.ua, "UA-1");
            Ok(part(from, to))
        },
        || None,
    );
    assert_eq!(read_all(&r), file());
    let asked: Vec<_> = w.asked().iter().map(|(_, from, to)| (*from, *to)).collect();
    assert_eq!(asked, [(0, 999), (1000, 1999), (2000, 2499)]);
    assert_eq!(r.read(2500, 10), Ok(Vec::new()));
}

#[test]
fn ranges_are_fetched_once_and_ahead() {
    let w = Web::new();
    let r = w.open(audio(NEW), 1000, |_, from, to| Ok(part(from, to)), || None);
    r.read(10, 10).unwrap();
    assert_eq!(w.asked().len(), 3, "the one asked and two ahead");
    r.read(1500, 10).unwrap();
    assert_eq!(w.asked().len(), 3, "already here: not fetched again");
}

#[test]
fn a_refused_address_is_asked_for_again_once() {
    let w = Web::new();
    let old_refused = |a: &Audio, from, to| {
        if a.url == OLD {
            Err(Fault::Refused(403))
        } else {
            Ok(part(from, to))
        }
    };
    let r = w.open(audio(OLD), 1000, old_refused, || Some(audio(NEW)));
    assert_eq!(read_all(&r), file());
    assert_eq!(w.refreshes(), 1);
    assert_eq!(r.audio().url, NEW);
}

#[test]
fn a_second_refusal_fails_the_read() {
    let w = Web::new();
    let r = w.open(
        audio(NEW),
        1000,
        |_, _, _| Err(Fault::Refused(403)),
        || Some(audio(NEW)),
    );
    assert_eq!(r.read(0, 10), Err(Fault::Refused(403)));
    assert_eq!(w.refreshes(), 1);
}

#[test]
fn a_short_answer_is_retried_then_fails() {
    let w = Web::new();
    let r = w.open(audio(NEW), 1000, |_, _, _| Ok(vec![0; 3]), || None);
    assert!(matches!(r.read(0, 10), Err(Fault::Short(_))));
    assert_eq!(w.asked().len(), TRIES as usize);
}

#[test]
fn nothing_is_read_once_closed() {
    let r = Web::new().open(audio(NEW), 1000, |_, from, to| Ok(part(from, to)), || None);
    r.close();
    assert_eq!(r.read(0, 10), Err(Fault::Closed));
}

// ---- mid-song: the address asked again whenever it is refused, before it expires, and a gap in the network

#[test]
fn a_refusal_long_after_the_last_ask_is_asked_again() {
    let w = Web::new();
    let refuse = Arc::new(AtomicBool::new(true));
    let (one, two) = (refuse.clone(), refuse.clone());
    let answer = move |_: &Audio, from, to| {
        if one.load(Relaxed) {
            Err(Fault::Refused(403))
        } else {
            Ok(part(from, to))
        }
    };
    let r = w.open(audio(NEW), 100, answer, move || {
        two.store(false, Relaxed);
        Some(audio(NEW))
    });
    r.read(0, 10).unwrap();
    assert_eq!(w.refreshes(), 1);
    // (hours later, paused: the new address is refused too, and asked for once more)
    w.now.fetch_add(6 * 3_600_000, Relaxed);
    refuse.store(true, Relaxed);
    r.read(2000, 10).unwrap();
    assert_eq!(w.refreshes(), 2);
}

#[test]
fn an_address_about_to_expire_is_asked_for_before_use() {
    let w = Web::new();
    let soon = Audio {
        expires_at_ms: 1_030_000,
        ..audio(OLD)
    };
    let r = w.open(soon, 1000, |_, from, to| Ok(part(from, to)), || Some(audio(NEW)));
    r.read(0, 10).unwrap();
    assert_eq!(w.refreshes(), 1);
    assert!(w.asked().iter().all(|(url, ..)| url == NEW));
}

#[test]
fn a_range_is_fetched_once_more_before_the_player_hears_of_a_failure() {
    let w = Web::new();
    let calls = AtomicU32::new(0);
    // (the network gone through one round of tries, back for the second)
    let answer = move |_: &Audio, from, to| {
        if calls.fetch_add(1, Relaxed) < TRIES {
            Err(Fault::Network("network".into()))
        } else {
            Ok(part(from, to))
        }
    };
    let r = w.open(audio(NEW), 1000, answer, || None);
    assert_eq!(r.read(0, 10).unwrap().len(), 10);
}

#[test]
fn a_refusal_is_not_tried_a_second_round() {
    let w = Web::new();
    let r = w.open(audio(NEW), 1000, |_, _, _| Err(Fault::Refused(403)), || None);
    assert_eq!(r.read(0, 10), Err(Fault::Refused(403)));
    assert_eq!(w.asked().len(), 1);
}

#[test]
fn a_stream_that_gives_up_says_where_before_the_player_hears() {
    // (b97: refused past the first range, asked again, refused again: told with the place and that it was asked again)
    let told = Arc::new(Mutex::new(None));
    let tell = told.clone();
    let answer = |_: &Audio, from, to| match from {
        0 => Ok(part(from, to)),
        _ => Err(Fault::Refused(403)),
    };
    let r = Web::new()
        .open(audio(NEW), 1000, answer, || Some(audio(NEW)))
        .telling(Box::new(move |_, at, f, again| {
            *tell.lock().unwrap() = Some((at, f.clone(), again));
        }));
    r.read(0, 10).unwrap();
    assert!(r.read(1000, 10).is_err());
    assert_eq!(told.lock().unwrap().take(), Some((1000, Fault::Refused(403), true)));
    // (closed by the player: nothing broke)
    r.close();
    assert!(r.read(0, 10).is_err());
    assert_eq!(told.lock().unwrap().take(), None);
}

/// docs/VIDEO_PLAN.md 7: a picture's ranges wait while anything of the sound is on its way, and then come.
#[test]
fn a_picture_is_fetched_only_while_nothing_of_the_sound_is_on_its_way() {
    let w = Web::new();
    let line = Arc::new(SoundFirst::default());
    let r = w.open(audio(NEW), 1000, |_, from, to| Ok(part(from, to)), || None);
    let r = Arc::new(r.beside(line.clone(), 2, 4));
    let sound = line.coming();
    let reading = {
        let r = r.clone();
        thread::spawn(move || r.read(500, 10))
    };
    thread::sleep(Duration::from_millis(100));
    assert_eq!(w.asked().len(), 0);
    drop(sound);
    assert_eq!(reading.join().unwrap(), Ok(part(500, 509)));
    assert_eq!(w.asked().len(), 3, "the one read and the two after it");
}

/// The song's own ranges say that they are on their way, and no longer when they came or failed.
#[test]
fn the_sound_says_when_it_is_on_its_way() {
    let w = Web::new();
    let line = Arc::new(SoundFirst::default());
    let seen = line.clone();
    let r = w.open(
        audio(NEW),
        1000,
        move |_, from, to| {
            assert!(!seen.quiet());
            if from == 0 {
                Ok(part(from, to))
            } else {
                Err(Fault::Network("gone".into()))
            }
        },
        || None,
    );
    let r = r.first(line.clone());
    assert!(r.read(0, 10).is_ok() && r.read(1000, 10).is_err());
    assert!(line.quiet());
}

/// A jump: the ranges of the place left that were not begun are not fetched, and the picture's first bytes (its table of
/// places) fetch nothing ahead.
#[test]
fn a_picture_leaves_what_its_reader_left() {
    let w = Web::new();
    let line = Arc::new(SoundFirst::default());
    let jobs: Arc<Mutex<Vec<Job>>> = Arc::default();
    let one = w.clone();
    let kept = jobs.clone();
    // (the range read is fetched at once, those ahead when the test says so)
    let first = AtomicU32::new(0);
    let r = Range::new(
        audio(NEW),
        Box::new(move |a, from, to| {
            one.asked.lock().unwrap().push((a.url.clone(), from, to));
            Ok(vec![0; (to - from + 1) as usize])
        }),
        Box::new(|| None),
        Arc::new(move |job| {
            if first.fetch_add(1, Relaxed).is_multiple_of(3) {
                job();
            } else {
                kept.lock().unwrap().push(job);
            }
        }),
        Arc::new(|| 0),
    );
    let r = r.small(100).beside(line, 2, 4);
    r.read(20, 10).unwrap();
    r.read(1000, 10).unwrap();
    let ahead = std::mem::take(&mut *jobs.lock().unwrap());
    ahead.into_iter().for_each(|j| j());
    let from: Vec<i64> = w.asked().iter().map(|a| a.1).collect();
    assert_eq!(from, [0, 1000, 1100, 1200]);
    // (it comes back there: fetched now)
    r.read(100, 10).unwrap();
    assert_eq!(w.asked().last().unwrap().1, 100);
}

#[test]
fn a_picture_at_its_start_fetches_nothing_ahead_until_it_goes_on() {
    let w = Web::new();
    let r = w.open(audio(NEW), 1000, |_, from, to| Ok(part(from, to)), || None);
    let r = r.beside(Arc::default(), 1, 4);
    r.read(0, 100).unwrap();
    assert_eq!(w.asked().len(), 1);
    r.read(130, 100).unwrap();
    assert_eq!(w.asked().len(), 2);
}

/// Screen off, app left: a read that waits is over at once, and its thread can let the decoder go.
#[test]
fn a_read_that_waits_ends_when_the_stream_is_closed() {
    let w = Web::new();
    let slow = |_: &Audio, from, to| {
        thread::sleep(Duration::from_millis(1500));
        Ok(part(from, to))
    };
    let clock = w.clone();
    let r = Range::new(
        audio(NEW),
        Box::new(slow),
        Box::new(|| None),
        threads(1),
        Arc::new(move || clock.now.load(Relaxed)),
    );
    let stop = Arc::new(AtomicBool::new(false));
    let r = Arc::new(r.small(1000).until(stop.clone()));
    let reading = {
        let r = r.clone();
        thread::spawn(move || (r.read(0, 10), Instant::now()))
    };
    thread::sleep(Duration::from_millis(100));
    let closed = Instant::now();
    r.close();
    let (got, over) = reading.join().unwrap();
    assert_eq!(got, Err(Fault::Closed));
    assert!(over - closed < Duration::from_millis(700));
    assert!(stop.load(Relaxed), "whoever fetches knows too");
}
