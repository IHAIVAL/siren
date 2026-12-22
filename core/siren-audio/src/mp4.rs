//! What symphonia leaves out of an MP4: which part of the sound is the song (an encoder adds silence before and after
//! it), and where the fragments of a stream are.

use crate::source::Source;
use std::io;

/// The song inside its track, in the track's own frames.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) struct Trim {
    pub delay: u64,
    /// None: to the end of the track.
    pub frames: Option<u64>,
}

/// One fragment: where it starts in the file, and when (about: some indexes leave the silence before the song out).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) struct Fragment {
    pub pos: u64,
    pub at: u64,
}

#[derive(Debug, Default, PartialEq, Eq)]
pub(crate) struct Extra {
    pub trim: Option<Trim>,
    /// Empty for a file that is not a stream with an index.
    pub fragments: Vec<Fragment>,
    /// What [`Fragment::at`] counts, ticks a second.
    pub timescale: u32,
    /// The bytes before the first fragment.
    pub init: u64,
}

/// A box this reader looks into is never bigger (one that says so is not one of ours).
const BOX_MAX: u64 = 64 << 20;

struct Boxes<'a> {
    b: &'a [u8],
}

impl<'a> Iterator for Boxes<'a> {
    type Item = ([u8; 4], &'a [u8]);

    fn next(&mut self) -> Option<Self::Item> {
        let size = be32(self.b, 0)? as usize;
        let kind = self.b.get(4..8)?.try_into().ok()?;
        let (head, size) = match size {
            0 => (8, self.b.len()),
            1 => (16, usize::try_from(be64(self.b, 8)?).ok()?),
            n => (8, n),
        };
        let body = self.b.get(head..size)?;
        self.b = &self.b[size..];
        Some((kind, body))
    }
}

fn be32(b: &[u8], at: usize) -> Option<u32> {
    Some(u32::from_be_bytes(b.get(at..at + 4)?.try_into().ok()?))
}

fn be64(b: &[u8], at: usize) -> Option<u64> {
    Some(u64::from_be_bytes(b.get(at..at + 8)?.try_into().ok()?))
}

fn child<'a>(b: &'a [u8], path: &[&[u8; 4]]) -> Option<&'a [u8]> {
    path.iter()
        .try_fold(b, |b, k| Boxes { b }.find(|(kind, _)| kind == *k).map(|(_, body)| body))
}

/// Reads the boxes at the top of the file up to its first fragment, or all of them when there is none.
pub(crate) fn read(src: &dyn Source) -> io::Result<Extra> {
    let mut out = Extra::default();
    let mut pos = 0;
    let mut head = [0; 16];
    while pos < src.len() {
        let n = fill(src, pos, &mut head)?;
        let (Some(size), Some(kind)) = (be32(&head[..n], 0), head.get(4..8)) else {
            break;
        };
        let (body, size) = match size {
            0 => (8, src.len() - pos),
            1 => (16, be64(&head, 8).unwrap_or(0)),
            n => (8, n.into()),
        };
        if size < body || (pos == 0 && kind != b"ftyp") {
            break;
        }
        if kind == b"moof" {
            break;
        }
        if (kind == b"moov" || kind == b"sidx") && size <= BOX_MAX {
            let mut b = vec![0; (size - body) as usize];
            let n = fill(src, pos + body, &mut b)?;
            b.truncate(n);
            if kind == b"moov" {
                out.trim = trim(&b);
            } else if out.fragments.is_empty() {
                fragments(&b, pos + size, &mut out);
            }
        }
        pos += size;
    }
    if out.fragments.first().is_none_or(|f| f.pos != pos) {
        // (the index speaks of another place than the fragments are at: the file is walked instead)
        out.fragments.clear();
    }
    out.init = pos;
    Ok(out)
}

/// When the fragment at `pos` starts, as it says itself (its first track's "tfdt").
pub(crate) fn decode_time(src: &dyn Source, pos: u64) -> io::Result<Option<u64>> {
    let mut head = [0; 8];
    fill(src, pos, &mut head)?;
    let size = u64::from(be32(&head, 0).unwrap_or(0));
    if &head[4..] != b"moof" || !(8..=BOX_MAX).contains(&size) {
        return Ok(None);
    }
    let mut b = vec![0; size as usize - 8];
    fill(src, pos + 8, &mut b)?;
    Ok(child(&b, &[b"traf", b"tfdt"]).and_then(|t| {
        if *t.first()? == 1 {
            be64(t, 4)
        } else {
            be32(t, 4).map(u64::from)
        }
    }))
}

/// Fills `buf`, less at the end of the source.
fn fill(src: &dyn Source, pos: u64, buf: &mut [u8]) -> io::Result<usize> {
    let mut n = 0;
    while n < buf.len() {
        match src.read_at(pos + n as u64, &mut buf[n..])? {
            0 => break,
            r => n += r,
        }
    }
    Ok(n)
}

fn fragments(b: &[u8], end: u64, out: &mut Extra) -> Option<()> {
    let wide = *b.first()? == 1;
    let timescale = be32(b, 8)?;
    let (mut at, first, list) = if wide {
        (be64(b, 12)?, be64(b, 20)?, 28)
    } else {
        (be32(b, 12)?.into(), be32(b, 16)?.into(), 20)
    };
    let mut pos = end.checked_add(first)?;
    let count = u16::from_be_bytes(b.get(list + 2..list + 4)?.try_into().ok()?) as usize;
    let mut found = Vec::with_capacity(count);
    for i in 0..count {
        let r = be32(b, list + 4 + i * 12)?;
        // (an index of indexes)
        if r >> 31 == 1 {
            return None;
        }
        found.push(Fragment { pos, at });
        pos = pos.checked_add(r.into())?;
        at = at.checked_add(be32(b, list + 8 + i * 12)?.into())?;
    }
    if timescale > 0 {
        out.timescale = timescale;
        out.fragments = found;
    }
    Some(())
}

fn trim(moov: &[u8]) -> Option<Trim> {
    itunes(moov).or_else(|| edit(moov))
}

/// iTunes' own note: " 00000000 00000840 000001CA 00000000003F31F6 …" (hexadecimal: unused, delay, padding, frames).
fn itunes(moov: &[u8]) -> Option<Trim> {
    let meta = child(moov, &[b"udta", b"meta"])?;
    // (a version and flags come first, except in files QuickTime wrote)
    let ilst = child(meta.get(4..)?, &[b"ilst"]).or_else(|| child(meta, &[b"ilst"]))?;
    let item = Boxes { b: ilst }
        .find(|(k, b)| k == b"----" && child(b, &[b"name"]).is_some_and(|n| n.get(4..) == Some(b"iTunSMPB")))?;
    let text = std::str::from_utf8(child(item.1, &[b"data"])?.get(8..)?).ok()?;
    let mut n = text.split_whitespace().skip(1).map(|w| u64::from_str_radix(w, 16));
    let (delay, _padding, frames) = (n.next()?.ok()?, n.next()?.ok()?, n.next()?.ok()?);
    (frames > 0).then_some(Trim {
        delay,
        frames: Some(frames),
    })
}

/// The edit list of the first audio track, when it is one stretch of it (after an empty one at most).
fn edit(moov: &[u8]) -> Option<Trim> {
    let movie_scale = be32(child(moov, &[b"mvhd"])?, 12)
        .filter(|_| child(moov, &[b"mvhd"]).is_some_and(|b| b[0] == 0))
        .or_else(|| be32(child(moov, &[b"mvhd"])?, 20))?;
    let trak = Boxes { b: moov }
        .filter(|(k, _)| k == b"trak")
        .find(|(_, b)| child(b, &[b"mdia", b"hdlr"]).is_some_and(|h| h.get(8..12) == Some(b"soun")))?
        .1;
    let mdhd = child(trak, &[b"mdia", b"mdhd"])?;
    let scale = if *mdhd.first()? == 1 {
        be32(mdhd, 20)?
    } else {
        be32(mdhd, 12)?
    };
    let elst = child(trak, &[b"edts", b"elst"])?;
    let wide = *elst.first()? == 1;
    let mut real = None;
    for i in 0..be32(elst, 4)? as usize {
        let (len, from) = if wide {
            (be64(elst, 8 + i * 20)?, be64(elst, 16 + i * 20)? as i64)
        } else {
            (
                be32(elst, 8 + i * 12)?.into(),
                i64::from(be32(elst, 12 + i * 12)? as i32),
            )
        };
        if from < 0 {
            continue;
        }
        if real.replace((len, from as u64)).is_some() {
            return None;
        }
    }
    let (len, delay) = real?;
    // (0: to the end, what a stream written as it plays says)
    let frames =
        (len > 0 && movie_scale > 0).then(|| (u128::from(len) * u128::from(scale)).div_ceil(movie_scale.into()) as u64);
    (delay > 0 || frames.is_some()).then_some(Trim { delay, frames })
}
