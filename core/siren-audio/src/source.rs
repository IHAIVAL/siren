//! Where a song's bytes come from: a file, or something that hands out ranges (a stream, a music server).

use std::fs::File;
use std::io::{self, Read, Seek, SeekFrom};
use std::sync::Arc;
use symphonia::core::io::MediaSource;

/// Bytes read from any place. Reads may come back short; 0 is the end.
pub trait Source: Send + Sync {
    fn read_at(&self, pos: u64, buf: &mut [u8]) -> io::Result<usize>;
    fn len(&self) -> u64;
    fn is_empty(&self) -> bool {
        self.len() == 0
    }
}

/// A file, or a part of one (Android hands out files inside others).
pub struct FileSource {
    file: File,
    start: u64,
    len: u64,
}

impl FileSource {
    /// `len`: None for all there is after `start`.
    pub fn new(file: File, start: u64, len: Option<u64>) -> io::Result<Self> {
        let there = file.metadata()?.len().saturating_sub(start);
        Ok(Self {
            file,
            start,
            len: len.map_or(there, |l| l.min(there)),
        })
    }
}

impl Source for FileSource {
    fn read_at(&self, pos: u64, buf: &mut [u8]) -> io::Result<usize> {
        let n = (buf.len() as u64).min(self.len.saturating_sub(pos)) as usize;
        let (buf, at) = (&mut buf[..n], self.start + pos);
        loop {
            #[cfg(unix)]
            let r = std::os::unix::fs::FileExt::read_at(&self.file, buf, at);
            #[cfg(windows)]
            let r = std::os::windows::fs::FileExt::seek_read(&self.file, buf, at);
            match r {
                Err(e) if e.kind() == io::ErrorKind::Interrupted => {}
                r => return r,
            }
        }
    }

    fn len(&self) -> u64 {
        self.len
    }
}

/// Bytes held in memory: a clip that is never written down.
pub struct Held(pub Vec<u8>);

impl Source for Held {
    fn read_at(&self, pos: u64, buf: &mut [u8]) -> io::Result<usize> {
        let from = usize::try_from(pos).unwrap_or(usize::MAX).min(self.0.len());
        let n = buf.len().min(self.0.len() - from);
        buf[..n].copy_from_slice(&self.0[from..from + n]);
        Ok(n)
    }

    fn len(&self) -> u64 {
        self.0.len() as u64
    }
}

/// `init` followed by the source from `from` on: a fragmented MP4 opened at one of its fragments.
#[derive(Clone, Copy, Default)]
pub(crate) struct Splice {
    pub init: u64,
    pub from: u64,
}

/// A source as symphonia reads it: one position that moves, a block read ahead (a source over the network or in Kotlin
/// is not asked a few bytes at a time).
pub(crate) struct Reader {
    src: Arc<dyn Source>,
    splice: Splice,
    len: u64,
    pos: u64,
    block: Vec<u8>,
    block_at: u64,
}

const BLOCK: usize = 64 * 1024;

impl Reader {
    pub fn new(src: Arc<dyn Source>, splice: Splice) -> Self {
        let len = splice.init + src.len().saturating_sub(splice.from);
        Self {
            src,
            splice,
            len,
            pos: 0,
            block: Vec::new(),
            block_at: 0,
        }
    }
}

impl Read for Reader {
    fn read(&mut self, buf: &mut [u8]) -> io::Result<usize> {
        if self.pos >= self.len || buf.is_empty() {
            return Ok(0);
        }
        if self.pos < self.block_at || self.pos >= self.block_at + self.block.len() as u64 {
            let (at, room) = if self.pos < self.splice.init {
                (self.pos, self.splice.init - self.pos)
            } else {
                (self.pos - self.splice.init + self.splice.from, u64::MAX)
            };
            self.block.resize(BLOCK.min(usize::try_from(room).unwrap_or(BLOCK)), 0);
            let read = self.src.read_at(at, &mut self.block);
            self.block.truncate(*read.as_ref().unwrap_or(&0));
            self.block_at = self.pos;
            if read? == 0 {
                return Ok(0);
            }
        }
        let from = (self.pos - self.block_at) as usize;
        let n = buf.len().min(self.block.len() - from);
        buf[..n].copy_from_slice(&self.block[from..from + n]);
        self.pos += n as u64;
        Ok(n)
    }
}

impl Seek for Reader {
    fn seek(&mut self, to: SeekFrom) -> io::Result<u64> {
        let to = match to {
            SeekFrom::Start(p) => Some(p),
            SeekFrom::End(d) => self.len.checked_add_signed(d),
            SeekFrom::Current(d) => self.pos.checked_add_signed(d),
        };
        self.pos = to.ok_or_else(|| io::Error::from(io::ErrorKind::InvalidInput))?;
        Ok(self.pos)
    }
}

impl MediaSource for Reader {
    fn is_seekable(&self) -> bool {
        true
    }

    fn byte_len(&self) -> Option<u64> {
        Some(self.len)
    }
}
