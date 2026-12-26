//! A song file's own words: title, artist, album, numbers and length, and the picture in it. Read with the core's reader
//! of song files (symphonia); on the phone Android's does this.

use crate::index::Tags;
use crate::old_text::mended;
use std::fs::File;
use std::io::{self, Read, Seek, SeekFrom};
use std::path::Path;
use std::sync::Arc;
use symphonia::core::codecs::audio::AudioCodecId;
use symphonia::core::codecs::audio::well_known::*;
use symphonia::core::errors::Error;
use symphonia::core::formats::probe::Hint;
use symphonia::core::formats::{FormatOptions, FormatReader, TrackType};
use symphonia::core::io::{MediaSource, MediaSourceStream};
use symphonia::core::meta::well_known::METADATA_ID_ID3V1;
use symphonia::core::meta::{MetadataOptions, MetadataRevision, StandardTag, StandardVisualKey, Tag};
use symphonia::core::units::TimeBase;

/// Where a song is read from: a file on this computer, or bytes that lie [`Elsewhere`].
pub trait Song {
    fn open(self) -> io::Result<Box<dyn MediaSource>>;
}

impl<P: AsRef<Path>> Song for P {
    fn open(self) -> io::Result<Box<dyn MediaSource>> {
        Ok(Box::new(File::open(self)?))
    }
}

/// The bytes of a song that is no file here (a music server's).
pub trait Bytes: Send + Sync {
    fn size(&self) -> u64;
    /// Fills `to` from `at` on, as far as it goes in one piece; 0 at the end.
    fn read(&self, at: u64, to: &mut [u8]) -> io::Result<usize>;
}

pub struct Elsewhere(pub Arc<dyn Bytes>);

impl Song for Elsewhere {
    fn open(self) -> io::Result<Box<dyn MediaSource>> {
        Ok(Box::new(Reading {
            size: self.0.size(),
            bytes: self.0,
            at: 0,
        }))
    }
}

struct Reading {
    bytes: Arc<dyn Bytes>,
    size: u64,
    at: u64,
}

impl Read for Reading {
    fn read(&mut self, to: &mut [u8]) -> io::Result<usize> {
        if to.is_empty() || self.at >= self.size {
            return Ok(0);
        }
        let n = self.bytes.read(self.at, to)?;
        self.at += n as u64;
        Ok(n)
    }
}

impl Seek for Reading {
    fn seek(&mut self, to: SeekFrom) -> io::Result<u64> {
        let at = match to {
            SeekFrom::Start(n) => Some(n),
            SeekFrom::End(n) => self.size.checked_add_signed(n),
            SeekFrom::Current(n) => self.at.checked_add_signed(n),
        };
        self.at = at.ok_or(io::ErrorKind::InvalidInput)?;
        Ok(self.at)
    }
}

impl MediaSource for Reading {
    fn is_seekable(&self) -> bool {
        true
    }

    fn byte_len(&self) -> Option<u64> {
        Some(self.size)
    }
}

/// What a tag of one kind says.
macro_rules! said {
    ($kind:ident) => {
        |t| match t {
            StandardTag::$kind(v) => Some(v),
            _ => None,
        }
    };
}

/// None: not a song file that can be read here.
pub fn read(song: impl Song) -> Option<Tags> {
    let mut f = reader(song.open().ok()?).ok()?;
    let said = revisions(&mut *f);
    let tags = || said.iter().flat_map(|r| r.media.tags.iter());
    let first = |of: fn(&StandardTag) -> Option<&str>| tags().find_map(|t| text(t, of)).unwrap_or_default();
    let number = |of: fn(&StandardTag) -> Option<&u64>| {
        (tags().find_map(|t| of(t.std.as_ref()?)))
            .and_then(|n| i32::try_from(*n).ok())
            .unwrap_or(0)
    };
    // (several artists are several tags; those of one kind of tags only)
    let artists = (said.iter())
        .map(|r| {
            let mut l: Vec<String> = Vec::new();
            for a in (r.media.tags.iter()).filter_map(|t| text(t, said!(Artist))) {
                if !l.contains(&a) {
                    l.push(a);
                }
            }
            l.join(", ")
        })
        .find(|a| !a.is_empty());
    Some(Tags {
        title: first(said!(TrackTitle)),
        artist: artists.unwrap_or_default(),
        album: first(said!(Album)),
        album_artist: first(said!(AlbumArtist)),
        track: number(said!(TrackNumber)),
        disc: number(said!(DiscNumber)),
        duration_ms: length(&*f).unwrap_or(0),
    })
}

/// The picture in the file, as it is there (JPEG, PNG …): the front cover, else the first one.
pub fn picture(song: impl Song) -> Option<Vec<u8>> {
    let mut f = reader(song.open().ok()?).ok()?;
    let said = revisions(&mut *f);
    let all = || (said.iter().flat_map(|r| r.media.visuals.iter())).filter(|v| !v.data.is_empty());
    let front = all().find(|v| v.usage == Some(StandardVisualKey::FrontCover));
    front.or_else(|| all().next()).map(|v| v.data.to_vec())
}

/// What a song file is made of, for the player's quality line; 0: not known.
#[derive(Debug, Default, PartialEq)]
pub struct Quality {
    pub codec: &'static str,
    /// The file's, its picture and words counted in: what a bit rate that is nowhere written comes to.
    pub kbps: u32,
    pub bits: u32,
    pub hz: u32,
}

pub fn quality(song: impl Song) -> Option<Quality> {
    let song = song.open().ok()?;
    let bytes = song.byte_len()?;
    let f = reader(song).ok()?;
    let track = f.default_track(TrackType::Audio)?;
    let p = track.codec_params.as_ref()?.audio()?;
    let ms = length(&*f).and_then(|l| u64::try_from(l).ok()).filter(|l| *l > 0);
    let codec = codec(p.codec);
    Some(Quality {
        codec,
        kbps: ms.map_or(0, |l| u32::try_from(bytes * 8 / l).unwrap_or(0)),
        // (a decoder's own word length says nothing about a song that was packed with losses)
        bits: if matches!(codec, "FLAC" | "ALAC" | "PCM") {
            p.bits_per_sample.or(p.bits_per_coded_sample).unwrap_or(0)
        } else {
            0
        },
        hz: p.sample_rate.unwrap_or(0),
    })
}

/// The phone's names (LocalQuality.codecName).
fn codec(id: AudioCodecId) -> &'static str {
    match id {
        CODEC_ID_FLAC => "FLAC",
        CODEC_ID_ALAC => "ALAC",
        CODEC_ID_MP3 => "MP3",
        CODEC_ID_AAC => "AAC",
        CODEC_ID_OPUS => "Opus",
        CODEC_ID_VORBIS => "Vorbis",
        id if (CODEC_ID_PCM_S32LE..=CODEC_ID_PCM_F64BE_PLANAR).contains(&id) => "PCM",
        _ => "",
    }
}

fn reader(song: Box<dyn MediaSource>) -> Result<Box<dyn FormatReader>, Error> {
    let stream = MediaSourceStream::new(song, Default::default());
    let opened = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        symphonia::default::get_probe().probe(
            &Hint::new(),
            stream,
            FormatOptions::default(),
            MetadataOptions::default(),
        )
    }));
    // (a broken file in a folder of thousands must not end the scan)
    opened.unwrap_or_else(|_| Err(io::Error::from(io::ErrorKind::InvalidData).into()))
}

/// Everything the file says of itself, the best first: ID3v1 last, it cuts words off at 30 letters.
fn revisions(f: &mut dyn FormatReader) -> Vec<MetadataRevision> {
    let mut log = f.metadata();
    let mut all = Vec::new();
    while let Some(r) = log.pop() {
        all.push(r);
    }
    all.extend(log.current().cloned());
    all.sort_by_key(|r| r.info.metadata == METADATA_ID_ID3V1);
    all
}

fn text(t: &Tag, of: fn(&StandardTag) -> Option<&str>) -> Option<String> {
    let s = of(t.std.as_ref()?)?;
    let s = siren_text::trim(s.trim_matches('\0'));
    // (letters that were lost in reading: the file's name says more)
    (!s.is_empty() && !s.contains(char::REPLACEMENT_CHARACTER)).then(|| mended(s.to_owned()))
}

/// Its length in ms, when the file says it.
fn length(f: &dyn FormatReader) -> Option<i64> {
    let ms = |ticks: u64, b: TimeBase| {
        i64::try_from(u128::from(ticks) * u128::from(b.numer.get()) * 1000 / u128::from(b.denom.get())).ok()
    };
    let track = f.default_track(TrackType::Audio)?;
    let rate = (track.codec_params.as_ref())
        .and_then(|p| p.audio()?.sample_rate)
        .and_then(TimeBase::try_from_recip);
    let by_track = || ms(track.duration?.get(), track.time_base?);
    let by_file = || ms(f.media_info().duration?.get(), f.media_info().time_base?);
    (track.num_frames.zip(rate).and_then(|(n, b)| ms(n, b)))
        .or_else(by_track)
        .or_else(by_file)
}
