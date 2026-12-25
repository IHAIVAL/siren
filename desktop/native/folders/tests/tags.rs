use siren_folders::index::Tags;
use siren_folders::tags;
use std::path::{Path, PathBuf};

fn media(name: &str) -> PathBuf {
    Path::new(env!("CARGO_MANIFEST_DIR")).join("tests/media").join(name)
}

fn read(name: &str) -> Tags {
    tags::read(&media(name)).unwrap_or_else(|| panic!("{name}"))
}

#[test]
fn every_kind_of_file_says_the_same() {
    for name in [
        "id3v24.mp3",
        "id3v23.mp3",
        "song.m4a",
        "song.flac",
        "song.ogg",
        "song.opus",
    ] {
        let t = read(name);
        // (an encoder adds a little silence)
        assert!((500..=560).contains(&t.duration_ms), "{name}: {} ms", t.duration_ms);
        let want = Tags {
            title: "봄날".into(),
            artist: "방탄소년단".into(),
            album: "You Never Walk Alone".into(),
            album_artist: "BTS".into(),
            track: 2,
            disc: 1,
            duration_ms: t.duration_ms,
        };
        assert_eq!(t, want, "{name}");
    }
}

#[test]
fn the_picture_is_what_was_put_in() {
    for name in ["id3v24.mp3", "id3v23.mp3", "song.m4a", "song.flac"] {
        let p = tags::picture(&media(name)).unwrap_or_else(|| panic!("{name}"));
        assert!(p.starts_with(b"\x89PNG"), "{name}");
    }
    assert_eq!(tags::picture(&media("plain.wav")), None);
}

#[test]
fn a_file_without_words_has_its_length_and_no_song_has_nothing() {
    let want = Tags {
        duration_ms: 500,
        ..Tags::default()
    };
    assert_eq!(read("plain.wav"), want);
    assert_eq!(tags::read(&media("make.sh")), None);
    assert_eq!(tags::read(&media("none.mp3")), None);
}

/// ID3v1 as old Korean programs wrote it: EUC-KR, 30 bytes a field.
#[test]
fn old_korean_words_are_read() {
    let mut song = std::fs::read(media("id3v24.mp3")).expect("there");
    let size = song[6..10].iter().fold(0, |n, b| n << 7 | *b as usize);
    song.drain(..10 + size);
    let field = |b: &[u8]| [b, &vec![0; 30 - b.len()]].concat();
    song.extend(b"TAG");
    song.extend(field(b"\xc1\xc1\xc0\xba \xb3\xaf"));
    song.extend(field(b"\xbe\xc6\xc0\xcc\xc0\xaf"));
    song.extend(field(b"Real"));
    song.extend([0; 34]);
    song.push(255);
    let path = std::env::temp_dir().join(format!("siren-old-{}.mp3", std::process::id()));
    std::fs::write(&path, song).expect("written");
    let t = tags::read(&path);
    std::fs::remove_file(&path).expect("removed");
    let t = t.expect("read");
    assert_eq!([t.title, t.artist, t.album], ["좋은 날", "아이유", "Real"]);
}

#[test]
fn what_a_file_is_made_of() {
    let of = |name: &str| {
        let q = tags::quality(&media(name)).expect("read");
        (q.codec, q.bits, q.hz, q.kbps > 0)
    };
    assert_eq!(of("song.flac"), ("FLAC", 16, 44_100, true));
    assert_eq!(of("plain.wav"), ("PCM", 16, 44_100, true));
    assert_eq!(of("id3v24.mp3"), ("MP3", 0, 44_100, true));
    assert_eq!(of("song.m4a"), ("AAC", 0, 44_100, true));
    assert_eq!(of("song.ogg"), ("Vorbis", 0, 44_100, true));
    assert_eq!(of("song.opus"), ("Opus", 0, 48_000, true));
    assert_eq!(tags::quality(&media("make.sh")), None);
}

/// A music server's song: it comes in pieces of its own size, and may stop coming.
struct Pieces {
    song: Vec<u8>,
    piece: usize,
    lost_from: u64,
}

impl tags::Bytes for Pieces {
    fn size(&self) -> u64 {
        self.song.len() as u64
    }

    fn read(&self, at: u64, to: &mut [u8]) -> std::io::Result<usize> {
        if at >= self.lost_from {
            return Err(std::io::ErrorKind::ConnectionReset.into());
        }
        let left = &self.song[self.song.len().min(at as usize)..];
        let n = left.len().min(to.len()).min(self.piece);
        to[..n].copy_from_slice(&left[..n]);
        Ok(n)
    }
}

fn from(name: &str, piece: usize, lost_from: u64) -> tags::Elsewhere {
    let song = std::fs::read(media(name)).expect("there");
    tags::Elsewhere(std::sync::Arc::new(Pieces { song, piece, lost_from }))
}

#[test]
fn a_song_elsewhere_says_what_the_file_says() {
    for name in [
        "id3v24.mp3",
        "song.m4a",
        "song.flac",
        "song.ogg",
        "song.opus",
        "plain.wav",
    ] {
        assert_eq!(tags::read(from(name, 700, u64::MAX)), tags::read(media(name)), "{name}");
        assert_eq!(
            tags::picture(from(name, 700, u64::MAX)),
            tags::picture(media(name)),
            "{name}"
        );
        assert_eq!(
            tags::quality(from(name, 700, u64::MAX)),
            tags::quality(media(name)),
            "{name}"
        );
    }
}

#[test]
fn a_song_that_stops_coming_ends_the_reading() {
    for name in ["id3v24.mp3", "song.m4a", "song.flac"] {
        assert_eq!(tags::picture(from(name, 700, 100)), None, "{name}");
    }
}
