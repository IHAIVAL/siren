//! A part of a song for a film: from the right frame, as long as asked for, its ends soft, and the loudest one found.

use siren_audio::OpenError;
use siren_audio::part::{loudest, part};
use siren_audio::source::Source;
use std::io;
use std::sync::Arc;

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

/// A WAV of 16 bits, its frames from `at`.
fn wav(rate: u32, frames: usize, at: impl Fn(usize) -> [i16; 2]) -> Arc<dyn Source> {
    let data = frames as u32 * 4;
    let mut b = Vec::new();
    b.extend_from_slice(b"RIFF");
    b.extend_from_slice(&(36 + data).to_le_bytes());
    b.extend_from_slice(b"WAVEfmt ");
    b.extend_from_slice(&16u32.to_le_bytes());
    b.extend_from_slice(&[1, 0, 2, 0]);
    b.extend_from_slice(&rate.to_le_bytes());
    b.extend_from_slice(&(rate * 4).to_le_bytes());
    b.extend_from_slice(&[4, 0, 16, 0]);
    b.extend_from_slice(b"data");
    b.extend_from_slice(&data.to_le_bytes());
    for i in 0..frames {
        for s in at(i) {
            b.extend_from_slice(&s.to_le_bytes());
        }
    }
    Arc::new(Bytes(b))
}

/// Frame `i`'s own values: no two frames within a second are the same.
fn own(i: usize) -> [i16; 2] {
    [(i % 30_011) as i16, -((i % 29_989) as i16)]
}

fn file(name: &str) -> Arc<dyn Source> {
    Arc::new(Bytes(
        std::fs::read(format!("{}/tests/media/{name}", env!("CARGO_MANIFEST_DIR"))).unwrap(),
    ))
}

#[test]
fn it_begins_at_its_frame_and_is_as_long_as_asked_for() {
    for rate in [44_100u32, 48_000] {
        let r = rate as usize;
        let p = part(wav(rate, r * 10, own), 2_500, 4_000, 0, 0).unwrap();
        assert_eq!((p.rate, p.samples.len()), (rate, r * 4 * 2));
        for (i, f) in p.samples.chunks(2).enumerate() {
            assert_eq!(f, own(r * 5 / 2 + i), "{rate}, frame {i}");
        }
    }
}

#[test]
fn another_rate_becomes_48000_and_keeps_its_place() {
    let tone = |rate: u32, i: usize| (i as f64 * 220.0 * std::f64::consts::TAU / f64::from(rate)).sin() * 12_000.0;
    for rate in [96_000u32, 32_000] {
        let song = wav(rate, rate as usize * 6, |i| [tone(rate, i) as i16, 0]);
        let p = part(song, 1_250, 3_000, 0, 0).unwrap();
        assert_eq!((p.rate, p.samples.len()), (48_000, 48_000 * 3 * 2));
        for i in 2_000..48_000 * 3 - 2_000 {
            let want = tone(48_000, 60_000 + i);
            assert!((f64::from(p.samples[i * 2]) - want).abs() < 90.0, "{rate}, frame {i}");
        }
    }
}

#[test]
fn both_ends_are_soft_but_not_the_songs_own() {
    let r = 48_000;
    let flat = || wav(48_000, r * 20, |_| [10_000, -10_000]);
    let level = |p: &siren_audio::part::Part, ms: usize| p.samples[ms * 48 * 2];
    let p = part(flat(), 5_000, 8_000, 300, 1_000).unwrap();
    assert_eq!(p.samples[0], 0);
    assert_eq!(p.samples[1], 0);
    assert_eq!(level(&p, 150), 5_000);
    assert_eq!([level(&p, 300), level(&p, 4_000), level(&p, 6_990)], [10_000; 3]);
    assert!((4_990..5_010).contains(&level(&p, 7_500)), "{}", level(&p, 7_500));
    assert_eq!(p.samples[p.samples.len() - 2..], [0, 0]);
    // at the song's beginning, and at its end: as asked for, and cut short by it
    let p = part(flat(), 0, 8_000, 300, 1_000).unwrap();
    assert_eq!((p.samples[0], p.samples[p.samples.len() - 1]), (10_000, 0));
    for len in [8_000, 30_000] {
        let p = part(flat(), 12_000, len, 300, 1_000).unwrap();
        assert_eq!(p.samples.len(), r * 8 * 2);
        assert_eq!((p.samples[0], p.samples[p.samples.len() - 1]), (0, -10_000), "{len}");
    }
    // the whole of a short one
    let p = part(flat(), 0, 60_000, 300, 1_000).unwrap();
    assert!(p.samples.chunks(2).all(|f| f == [10_000, -10_000]));
}

#[test]
fn the_loudest_stretch_is_found() {
    let r = 8_000;
    // (loud from 60 s to 95 s, a short crash at 20 s)
    let song = |secs: usize| {
        wav(8_000, r * secs, move |i| {
            let s = i / r;
            let k = if (60..95).contains(&s) {
                9_000
            } else if s == 20 {
                30_000
            } else {
                3_000
            };
            [if i % 40 < 20 { k } else { -k }, 0]
        })
    };
    let at = loudest(song(180), 30_000).unwrap();
    assert!((60_000..=65_000).contains(&at), "{at}");
    // the same everywhere: from the beginning; and all of a song no longer than that
    assert_eq!(loudest(song(15), 5_000).unwrap(), 0);
    assert_eq!(loudest(song(25), 30_000).unwrap(), 0);
    assert_eq!(loudest(song(30), 30_000).unwrap(), 0);
}

#[test]
fn every_format_gives_its_part() {
    for name in [
        "flac16.flac",
        "flac24.flac",
        "alac.m4a",
        "aac.m4a",
        "cbr.mp3",
        "vorbis.ogg",
        "opus.opus",
        "mono.flac",
    ] {
        let whole = part(file(name), 0, 60_000, 0, 0).unwrap();
        assert!(matches!(whole.rate, 44_100 | 48_000), "{name}");
        let secs = whole.samples.len() as f64 / 2.0 / f64::from(whole.rate);
        assert!((0.4..3.1).contains(&secs), "{name}: {secs}");
        assert!(whole.samples.iter().any(|s| s.unsigned_abs() > 5_000), "{name}");
        loudest(file(name), 1_000).unwrap();
    }
}

#[test]
fn what_cannot_be_read_is_said() {
    for name in ["six.flac", "half.m4a", "make.sh"] {
        assert!(
            matches!(part(file(name), 0, 1_000, 0, 0), Err(OpenError::Unsupported(_))),
            "{name}"
        );
        assert!(
            matches!(loudest(file(name), 1_000), Err(OpenError::Unsupported(_))),
            "{name}"
        );
    }
    // past the song's end there is nothing to take
    assert!(matches!(
        part(file("cbr.mp3"), 60_000, 1_000, 0, 0),
        Err(OpenError::Unsupported(_))
    ));

    /// A server that goes away on the way.
    struct Breaks(Arc<dyn Source>);
    impl Source for Breaks {
        fn read_at(&self, pos: u64, buf: &mut [u8]) -> io::Result<usize> {
            // (its end is there: a file's kind is looked for at both)
            if (400_000..1_600_000).contains(&pos) {
                Err(io::ErrorKind::ConnectionReset.into())
            } else {
                self.0.read_at(pos, buf)
            }
        }
        fn len(&self) -> u64 {
            self.0.len()
        }
    }
    let song = Arc::new(Breaks(wav(44_100, 44_100 * 10, own)));
    assert!(matches!(part(song.clone(), 0, 9_000, 0, 0), Err(OpenError::Read(_))));
    assert!(part(song, 0, 1_000, 0, 0).is_ok());
}
