//! A song's file read for its sound alone (siren-audio's `part`): what a shared film sounds with, and where the song is
//! loudest (docs/SHARE_SOUND_PLAN.md). Apart from what plays. Everything waits for its result.
//!
//! Only the user's own files are opened here: there is no way in for the bytes of a stream (YouTube Music's), whose sound
//! never goes into anything shared.

use crate::folders::ServerStream;
use crate::sound::descriptor;
use siren_audio::OpenError;
use siren_audio::part;
use siren_audio::source::{FileSource, Source};
use std::io;
use std::sync::Arc;

#[derive(Debug, uniffi::Error)]
pub enum SoundFileError {
    /// Not a format read here.
    Unsupported { reason: String },
    /// The file is not there, or its bytes did not come.
    Read { reason: String },
}

impl std::fmt::Display for SoundFileError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        let (Self::Unsupported { reason } | Self::Read { reason }) = self;
        f.write_str(reason)
    }
}

impl std::error::Error for SoundFileError {}

impl From<OpenError> for SoundFileError {
    fn from(e: OpenError) -> Self {
        match e {
            OpenError::Unsupported(reason) => Self::Unsupported { reason },
            OpenError::Read(e) => e.into(),
        }
    }
}

impl From<io::Error> for SoundFileError {
    fn from(e: io::Error) -> Self {
        Self::Read { reason: e.to_string() }
    }
}

/// Sound for a film.
#[derive(uniffi::Record)]
pub struct SoundPart {
    /// Frames a second: 44,100 or 48,000.
    pub rate: u32,
    /// Samples of 16 bits, the low byte first, left and right in turn.
    pub pcm: Vec<u8>,
}

/// One of the user's own songs, open; closed when it is let go.
#[derive(uniffi::Object)]
pub struct SoundFile(Arc<dyn Source>);

#[uniffi::export]
impl SoundFile {
    /// The file behind a descriptor, which is this one's from here on, `len` bytes from `start` (None: all of it).
    #[uniffi::constructor]
    pub fn of_descriptor(fd: i32, start: u64, len: Option<u64>) -> Result<Arc<Self>, SoundFileError> {
        Ok(Arc::new(Self(Arc::new(FileSource::new(descriptor(fd)?, start, len)?))))
    }

    #[uniffi::constructor]
    pub fn of_path(path: String) -> Result<Arc<Self>, SoundFileError> {
        let f = FileSource::new(std::fs::File::open(path)?, 0, None)?;
        Ok(Arc::new(Self(Arc::new(f))))
    }

    /// A music server's song, only as much of it read as is asked for. Shutting `stream` ends what waits for it.
    #[uniffi::constructor]
    pub fn of_server(stream: Arc<ServerStream>) -> Result<Arc<Self>, SoundFileError> {
        Ok(Arc::new(Self(Arc::new(stream.open()?))))
    }

    /// The song from `from_ms` on, `len_ms` of it or up to its end, coming up and going down in the times given but for
    /// where it begins or ends with the song itself.
    pub fn part(
        &self,
        from_ms: u64,
        len_ms: u64,
        fade_in_ms: u32,
        fade_out_ms: u32,
    ) -> Result<SoundPart, SoundFileError> {
        let p = part::part(self.0.clone(), from_ms, len_ms, fade_in_ms, fade_out_ms)?;
        Ok(SoundPart {
            rate: p.rate,
            pcm: p.samples.iter().flat_map(|s| s.to_le_bytes()).collect(),
        })
    }

    /// Where the loudest `len_ms` begin, in ms. Reads the whole song.
    pub fn loudest(&self, len_ms: u64) -> Result<u64, SoundFileError> {
        Ok(part::loudest(self.0.clone(), len_ms)?)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn media(name: &str) -> String {
        format!("{}/../siren-audio/tests/media/{name}", env!("CARGO_MANIFEST_DIR"))
    }

    #[test]
    fn a_files_part_and_its_loudest() {
        let f = SoundFile::of_path(media("flac16.flac")).unwrap();
        let p = f.part(500, 1_000, 0, 0).unwrap();
        assert_eq!((p.rate, p.pcm.len()), (44_100, 44_100 * 4));
        assert!(p.pcm.iter().any(|b| *b != 0));
        assert!(f.loudest(1_000).unwrap() < 3_000);
    }

    #[test]
    fn why_there_is_none() {
        let no = |name: &str| SoundFile::of_path(media(name)).map(|f| f.part(0, 1_000, 0, 0).err());
        assert!(matches!(no("six.flac"), Ok(Some(SoundFileError::Unsupported { .. }))));
        assert!(matches!(no("nowhere.flac"), Err(SoundFileError::Read { .. })));
    }

    #[cfg(unix)]
    #[test]
    fn a_descriptor_with_the_song_inside_it() {
        use std::os::fd::IntoRawFd;
        let wav = std::fs::read(media("pcm24.wav")).unwrap();
        let path = std::env::temp_dir().join(format!("siren-part-{}", std::process::id()));
        std::fs::write(&path, [&[7; 100], &wav[..], &[7; 100]].concat()).unwrap();
        let fd = std::fs::File::open(&path).unwrap().into_raw_fd();
        std::fs::remove_file(&path).unwrap();
        let f = SoundFile::of_descriptor(fd, 100, Some(wav.len() as u64)).unwrap();
        let p = f.part(0, 10_000, 300, 300).unwrap();
        assert_eq!(p.rate, 48_000);
        assert!(p.pcm.len() / 4 > 19_000);
    }
}
