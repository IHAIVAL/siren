//! Every format read here gives the song it was made from (tests/media/make.sh), frame for frame.

use siren_audio::source::{FileSource, Source};
use siren_audio::{Decoder, OpenError};
use std::f64::consts::TAU;
use std::fs::File;
use std::sync::Arc;

type Frame = [f32; 2];

fn song(rate: u32, frames: usize) -> Vec<Frame> {
    (0..frames)
        .map(|i| {
            let t = i as f64 / f64::from(rate);
            let left = 0.5 * (TAU * (200.0 + 400.0 * t) * t).sin();
            let right = 0.4 * (TAU * (900.0 - 150.0 * t) * t).sin() + 0.1 * (TAU * 50.0 * t).sin();
            [left as f32, right as f32]
        })
        .collect()
}

fn file(name: &str) -> Arc<dyn Source> {
    let f = File::open(format!("{}/tests/media/{name}", env!("CARGO_MANIFEST_DIR"))).unwrap();
    Arc::new(FileSource::new(f, 0, None).unwrap())
}

fn rest(d: &mut Decoder) -> Vec<Frame> {
    let mut all = Vec::new();
    loop {
        let b = d.read().unwrap();
        if b.is_empty() {
            return all;
        }
        all.extend(b.chunks(2).map(|c| [c[0], c[1]]));
    }
}

/// How far `b` is from `a`, in dB under it.
fn likeness(a: &[Frame], b: &[Frame]) -> f64 {
    let (mut sound, mut off) = (0.0, 1e-20);
    for (x, y) in a.iter().flatten().zip(b.iter().flatten()) {
        sound += f64::from(*x).powi(2);
        off += f64::from(x - y).powi(2);
    }
    10.0 * (sound / off).log10()
}

/// `like`: how near to the song (dB), `after`: how near a part is that is played after a seek to the same part of the
/// whole (a codec that builds on what came before needs a moment).
fn check(name: &str, rate: u32, frames: usize, like: f64, after: f64) {
    let mut d = Decoder::open(file(name)).unwrap();
    assert_eq!((d.info().rate, d.info().frames), (rate, Some(frames as u64)), "{name}");
    let all = rest(&mut d);
    let want = song(rate, frames);
    assert_eq!(all.len(), frames, "{name}");
    let near = likeness(&want, &all);
    assert!(near > like, "{name}: {near:.1} dB");
    for part in [0.5, 0.001, 0.999, 0.25, 0.0, 0.9, 0.00001, 0.75] {
        let to = (frames as f64 * part) as usize;
        d.seek(to as u64).unwrap();
        assert_eq!(d.position(), to as u64, "{name}");
        let some = rest(&mut d);
        assert_eq!(some.len(), frames - to, "{name} from {to}");
        let near = likeness(&all[to..], &some);
        assert!(near > after, "{name} from {to}: {near:.1} dB");
    }
}

#[test]
fn files_that_lose_nothing() {
    for name in ["flac16.flac", "alac.m4a"] {
        check(name, 44_100, 132_337, 90.0, 200.0);
    }
    for name in ["flac24.flac", "pcm24.wav"] {
        check(name, 96_000, 40_037, 130.0, 200.0);
    }
}

#[test]
fn mp3_without_the_silence_its_encoder_added() {
    check("cbr.mp3", 44_100, 132_337, 25.0, 200.0);
    check("vbr.mp3", 44_100, 132_337, 35.0, 200.0);
}

#[test]
fn aac_in_a_file_and_in_a_streams_fragments() {
    check("aac.m4a", 44_100, 132_337, 20.0, 35.0);
    check("fragments.m4a", 44_100, 132_337, 20.0, 35.0);
}

#[test]
fn opus_and_vorbis() {
    check("opus.opus", 48_000, 144_037, 25.0, 15.0);
    check("vorbis.ogg", 44_100, 132_337, 35.0, 200.0);
}

#[test]
fn opus_in_webm_says_its_length_to_the_packet_only() {
    let mut d = Decoder::open(file("opus.webm")).unwrap();
    let all = rest(&mut d);
    assert!((144_037..144_037 + 960).contains(&all.len()), "{}", all.len());
    assert!(likeness(&song(48_000, 144_037), &all) > 25.0);
    for to in [1usize, 5_000, 72_000, 140_000] {
        d.seek(to as u64).unwrap();
        let some = rest(&mut d);
        assert_eq!(some.len(), all.len() - to);
        assert!(likeness(&all[to..], &some) > 15.0, "from {to}");
    }
}

#[test]
fn a_bare_aac_stream_is_played_as_it_is() {
    let mut d = Decoder::open(file("aac.aac")).unwrap();
    // (it can't say what its encoder added before the song)
    let all = rest(&mut d);
    assert!(likeness(&song(44_100, 132_337), &all[1024..]) > 20.0);
}

#[test]
fn one_channel_is_played_on_both() {
    let mut d = Decoder::open(file("mono.flac")).unwrap();
    assert_eq!(d.info().channels, 1);
    let all = rest(&mut d);
    let want: Vec<Frame> = song(44_100, 132_337).iter().map(|[l, r]| [(l + r) / 2.0; 2]).collect();
    assert!(all.iter().all(|[l, r]| l == r) && likeness(&want, &all) > 90.0);
}

#[test]
fn what_is_left_to_the_phones_own_player() {
    for name in ["six.flac", "half.m4a", "make.sh"] {
        assert!(
            matches!(Decoder::open(file(name)), Err(OpenError::Unsupported(_))),
            "{name}"
        );
    }
}

#[test]
fn past_the_end_is_the_end() {
    for name in [
        "flac16.flac",
        "cbr.mp3",
        "fragments.m4a",
        "opus.opus",
        "opus.webm",
        "vorbis.ogg",
    ] {
        let mut d = Decoder::open(file(name)).unwrap();
        d.seek(1 << 40).unwrap();
        assert!(d.read().unwrap().is_empty(), "{name}");
        d.seek(1_000).unwrap();
        assert!(!d.read().unwrap().is_empty(), "{name}");
    }
}
