//! The file a moving picture lies in, read and written anew without touching the pictures themselves: what is in it, and a
//! copy with its video alone. Apple's moving covers come as a file in many small parts, each with its own list of pictures
//! (made for sending); the copy has one list for all, which every player can read and go back to the start of.
//! ISO/IEC 14496-12 is what the names here are from. A protected file (DRM) is refused, not opened.

use std::fs::File;
use std::io::{self, BufWriter, Read, Seek, SeekFrom, Write};
use std::path::Path;

#[derive(Debug, PartialEq)]
pub enum Trouble {
    /// Not to be read or written; the system's own words.
    File(String),
    /// Not such a file, or a broken one: what was looked for.
    Broken(&'static str),
    /// Protected: left alone.
    Locked,
}

impl From<io::Error> for Trouble {
    fn from(e: io::Error) -> Self {
        Self::File(e.to_string())
    }
}

type Read1<T> = Result<T, Trouble>;

/// What the lists of a file may take at most; a cover's are some KB.
const LISTS: u64 = 64 << 20;
/// More pictures than half a day has.
const PICTURES: usize = 4 << 20;

#[derive(Clone, Copy, Debug, PartialEq)]
struct Picture {
    at: u64,
    bytes: u32,
    lasts: u32,
    /// How much later than its place in the file says it is shown.
    later: i32,
    /// Can be shown without the ones before it.
    whole: bool,
    /// Which of the ways to read the pictures is its own, from 1.
    way: u32,
}

#[derive(Debug)]
pub struct Movie {
    /// The four letters of how the pictures are packed: avc1 (H.264), hvc1 (H.265) and so on.
    pub kind: [u8; 4],
    /// As shown: turned already.
    pub width: u32,
    pub height: u32,
    /// Brighter than an ordinary screen can show (its light is written the PQ or HLG way).
    pub hdr: bool,
    /// There is sound beside the video.
    pub sound: bool,
    head: Head,
    pictures: Vec<Picture>,
}

/// What of the video's description goes into the copy as it is.
#[derive(Clone, Debug, Default)]
struct Head {
    /// Parts of a second its times count in.
    clock: u32,
    /// How it is turned and how large it is shown (tkhd's last 44 bytes).
    place: Vec<u8>,
    /// How its pictures are packed (stsd whole).
    ways: Vec<u8>,
    /// Where in its own time the first shown picture lies.
    begins: Option<i64>,
}

impl Movie {
    pub fn length_ms(&self) -> u64 {
        let sum: u64 = self.pictures.iter().map(|p| u64::from(p.lasts)).sum();
        sum * 1000 / u64::from(self.head.clock)
    }

    pub fn pictures(&self) -> usize {
        self.pictures.len()
    }

    pub fn read(path: &Path) -> Read1<Self> {
        let mut file = File::open(path)?;
        let length = file.metadata()?.len();
        let mut found: Option<Found> = None;
        let mut at = 0;
        while at + 8 <= length {
            let (name, head, size) = top(&mut file, at, length)?;
            let mut body = || -> Read1<Vec<u8>> {
                if size - head > LISTS {
                    return Err(Trouble::Broken("lists"));
                }
                let mut b = vec![0; (size - head) as usize];
                file.seek(SeekFrom::Start(at + head))?;
                file.read_exact(&mut b)?;
                Ok(b)
            };
            match &name {
                b"moov" if found.is_none() => found = Some(Found::of(&body()?)?),
                b"moof" => {
                    if let Some(f) = &mut found {
                        f.part(&body()?, at)?;
                    }
                }
                _ => {}
            }
            at += size;
        }
        let found = found.ok_or(Trouble::Broken("moov"))?;
        if found.pictures.is_empty() {
            return Err(Trouble::Broken("no pictures"));
        }
        if found.pictures.iter().any(|p| p.at + u64::from(p.bytes) > length) {
            return Err(Trouble::Broken("cut off"));
        }
        found.movie()
    }

    /// Writes the video alone to `to`, its pictures as they are in `from`, the file this was read from.
    pub fn copy(&self, from: &Path, to: &Path) -> Read1<()> {
        let mut file = File::open(from)?;
        let mut out = BufWriter::new(File::create(to)?);
        let start = boxed(b"ftyp", &[b"isom\0\0\x02\0isomiso2avc1mp41"]);
        // (the lists say where the pictures lie, which is behind the lists: they are as long whatever they say)
        let lists = self.lists(0);
        let first = (start.len() + lists.len() + 16) as u64;
        let bytes: u64 = self.pictures.iter().map(|p| u64::from(p.bytes)).sum();
        out.write_all(&start)?;
        out.write_all(&self.lists(first))?;
        out.write_all(&1u32.to_be_bytes())?;
        out.write_all(b"mdat")?;
        out.write_all(&(bytes + 16).to_be_bytes())?;
        let mut picture = Vec::new();
        for p in &self.pictures {
            picture.resize(p.bytes as usize, 0);
            file.seek(SeekFrom::Start(p.at))?;
            file.read_exact(&mut picture)?;
            out.write_all(&picture)?;
        }
        out.flush()?;
        Ok(())
    }

    /// The description of the copy, whose first picture lies at `first`.
    fn lists(&self, first: u64) -> Vec<u8> {
        let p = &self.pictures;
        let count = |n: usize| (n as u32).to_be_bytes();
        let lasts: u64 = p.iter().map(|p| u64::from(p.lasts)).sum();
        let ms = self.length_ms();
        // (each value with how many times in a row it comes)
        let runs = |of: &dyn Fn(&Picture) -> u32| {
            let mut r: Vec<(u32, u32)> = Vec::new();
            for v in p.iter().map(of) {
                match r.last_mut() {
                    Some(last) if last.1 == v => last.0 += 1,
                    _ => r.push((1, v)),
                }
            }
            let mut b = count(r.len()).to_vec();
            for (n, v) in r {
                b.extend(n.to_be_bytes());
                b.extend(v.to_be_bytes());
            }
            b
        };
        // (some pictures at a time, so that a reader need not take the whole file at once)
        let mut heaps: Vec<(usize, u32, u64)> = Vec::new();
        let mut at = first;
        for q in p {
            match heaps.last_mut() {
                Some(h) if h.0 < 12 && h.1 == q.way => h.0 += 1,
                _ => heaps.push((1, q.way, at)),
            }
            at += u64::from(q.bytes);
        }
        let mut sizes: Vec<[u32; 3]> = Vec::new();
        for (i, h) in heaps.iter().enumerate() {
            if sizes.last().is_none_or(|l| l[1] != h.0 as u32 || l[2] != h.1) {
                sizes.push([i as u32 + 1, h.0 as u32, h.1]);
            }
        }
        let mut stbl = vec![self.head.ways.clone()];
        stbl.push(full(b"stts", 0, 0, &[&runs(&|p| p.lasts)]));
        if p.iter().any(|p| p.later != 0) {
            let below = p.iter().any(|p| p.later < 0);
            stbl.push(full(b"ctts", u8::from(below), 0, &[&runs(&|p| p.later as u32)]));
        }
        if !p.iter().all(|p| p.whole) {
            let whole: Vec<u8> = (1u32..)
                .zip(p)
                .filter(|(_, p)| p.whole)
                .flat_map(|(i, _)| i.to_be_bytes())
                .collect();
            stbl.push(full(b"stss", 0, 0, &[&count(whole.len() / 4), &whole]));
        }
        let of = |l: &[[u32; 3]]| l.iter().flatten().flat_map(|v| v.to_be_bytes()).collect::<Vec<u8>>();
        stbl.push(full(b"stsc", 0, 0, &[&count(sizes.len()), &of(&sizes)]));
        let bytes: Vec<u8> = p.iter().flat_map(|p| p.bytes.to_be_bytes()).collect();
        stbl.push(full(b"stsz", 0, 0, &[&[0; 4], &count(p.len()), &bytes]));
        let places: Vec<u8> = heaps.iter().flat_map(|h| h.2.to_be_bytes()).collect();
        stbl.push(full(b"co64", 0, 0, &[&count(heaps.len()), &places]));

        let here = full(b"url ", 0, 1, &[]);
        let dinf = boxed(b"dinf", &[&full(b"dref", 0, 0, &[&count(1), &here])]);
        let vmhd = full(b"vmhd", 0, 1, &[&[0; 8]]);
        let minf = boxed(b"minf", &[&vmhd, &dinf, &boxed(b"stbl", &[&stbl.concat()])]);
        let hdlr = full(b"hdlr", 0, 0, &[b"\0\0\0\0vide\0\0\0\0\0\0\0\0\0\0\0\0\0"]);
        // (times of eight bytes; the language "und")
        let mdhd = full(
            b"mdhd",
            1,
            0,
            &[
                &[0; 16],
                &self.head.clock.to_be_bytes(),
                &lasts.to_be_bytes(),
                b"\x55\xc4\0\0",
            ],
        );
        let mdia = boxed(b"mdia", &[&mdhd, &hdlr, &minf]);
        let begins = self.head.begins.unwrap_or_else(|| first_shown(p));
        let elst = full(
            b"elst",
            1,
            0,
            &[&count(1), &ms.to_be_bytes(), &begins.to_be_bytes(), b"\0\x01\0\0"],
        );
        let edts = boxed(b"edts", &[&elst]);
        let tkhd = full(
            b"tkhd",
            1,
            3,
            &[
                &[0; 16],
                &count(1),
                &[0; 4],
                &ms.to_be_bytes(),
                &[0; 16],
                &self.head.place,
            ],
        );
        let trak = boxed(b"trak", &[&tkhd, &edts, &mdia]);
        let mut rest = vec![0; 80];
        // (speed 1, loudness 1, unturned; the next track's number)
        rest[1] = 1;
        rest[4] = 1;
        rest[17] = 1;
        rest[33] = 1;
        rest[48] = 0x40;
        rest[79] = 2;
        let mvhd = full(
            b"mvhd",
            1,
            0,
            &[&[0; 16], &1000u32.to_be_bytes(), &ms.to_be_bytes(), &rest],
        );
        boxed(b"moov", &[&mvhd, &trak])
    }
}

/// The time of the picture shown first.
fn first_shown(p: &[Picture]) -> i64 {
    let mut at = 0;
    let mut first = i64::MAX;
    for p in p {
        first = first.min(at + i64::from(p.later));
        at += i64::from(p.lasts);
    }
    first.max(0)
}

fn boxed(name: &[u8; 4], parts: &[&[u8]]) -> Vec<u8> {
    let size = 8 + parts.iter().map(|p| p.len()).sum::<usize>();
    let mut b = Vec::with_capacity(size);
    b.extend((size as u32).to_be_bytes());
    b.extend(name);
    for p in parts {
        b.extend(*p);
    }
    b
}

fn full(name: &[u8; 4], version: u8, flags: u32, parts: &[&[u8]]) -> Vec<u8> {
    let head = (u32::from(version) << 24 | flags).to_be_bytes();
    let mut all: Vec<&[u8]> = vec![&head];
    all.extend(parts);
    boxed(name, &all)
}

/// The name of the box at `at`, how long its head is and the whole of it.
fn top(file: &mut File, at: u64, length: u64) -> Read1<([u8; 4], u64, u64)> {
    let mut head = [0; 16];
    file.seek(SeekFrom::Start(at))?;
    let have = (length - at).min(16) as usize;
    file.read_exact(&mut head[..have])?;
    let mut b = Bytes(&head[..have]);
    let size = u64::from(b.u32()?);
    let name = b.name()?;
    let (head, size) = match size {
        0 => (8, length - at),
        1 => (16, b.u64()?),
        s => (8, s),
    };
    if size < head || size > length - at {
        return Err(Trouble::Broken("a box"));
    }
    Ok((name, head, size))
}

/// Bytes read from the front.
#[derive(Clone, Copy)]
struct Bytes<'a>(&'a [u8]);

impl<'a> Bytes<'a> {
    fn take(&mut self, n: usize) -> Read1<&'a [u8]> {
        let (a, b) = self.0.split_at_checked(n).ok_or(Trouble::Broken("too short"))?;
        self.0 = b;
        Ok(a)
    }

    fn array<const N: usize>(&mut self) -> Read1<[u8; N]> {
        let mut a = [0; N];
        a.copy_from_slice(self.take(N)?);
        Ok(a)
    }

    fn name(&mut self) -> Read1<[u8; 4]> {
        self.array()
    }

    fn u16(&mut self) -> Read1<u16> {
        self.array().map(u16::from_be_bytes)
    }

    fn u32(&mut self) -> Read1<u32> {
        self.array().map(u32::from_be_bytes)
    }

    fn u64(&mut self) -> Read1<u64> {
        self.array().map(u64::from_be_bytes)
    }

    /// Four or eight bytes, as the box's version says.
    fn time(&mut self, version: u8) -> Read1<u64> {
        if version == 1 {
            self.u64()
        } else {
            Ok(self.u32()?.into())
        }
    }

    /// The box's version and its flags.
    fn version(&mut self) -> Read1<(u8, u32)> {
        let v = self.u32()?;
        Ok(((v >> 24) as u8, v & 0xff_ffff))
    }

    /// The boxes in here, as far as they are whole.
    fn boxes(mut self) -> impl Iterator<Item = ([u8; 4], Bytes<'a>)> {
        std::iter::from_fn(move || {
            let all = self.0;
            let size = self.u32().ok()? as usize;
            let name = self.name().ok()?;
            let (head, size) = match size {
                0 => (8, all.len()),
                1 => (16, usize::try_from(self.u64().ok()?).ok()?),
                s => (8, s),
            };
            let body = all.get(head..size)?;
            self.0 = &all[size..];
            Some((name, Bytes(body)))
        })
    }

    fn find(self, name: &[u8; 4]) -> Option<Self> {
        self.boxes().find(|(n, _)| n == name).map(|(_, b)| b)
    }

    fn need(self, name: &'static [u8; 4]) -> Read1<Self> {
        self.find(name)
            .ok_or(Trouble::Broken(std::str::from_utf8(name).unwrap_or("a box")))
    }
}

/// What is found while the file is gone through.
struct Found {
    kind: [u8; 4],
    width: u32,
    height: u32,
    hdr: bool,
    sound: bool,
    head: Head,
    track: u32,
    /// What a picture of a part is where the part does not say: its way, how long it lasts, its bytes, its flags.
    usual: [u32; 4],
    pictures: Vec<Picture>,
}

impl Found {
    fn of(moov: &[u8]) -> Read1<Self> {
        let moov = Bytes(moov);
        let kind_of = |trak: Bytes| -> Option<[u8; 4]> {
            let mut h = trak.find(b"mdia")?.find(b"hdlr")?;
            h.take(8).ok()?;
            h.name().ok()
        };
        let mut video = None;
        let mut sound = false;
        for (name, trak) in moov.boxes() {
            if &name != b"trak" {
                continue;
            }
            match kind_of(trak).as_ref() {
                Some(b"vide") if video.is_none() => video = Some(trak),
                Some(b"soun") => sound = true,
                _ => {}
            }
        }
        let trak = video.ok_or(Trouble::Broken("no video"))?;

        let mut tkhd = trak.need(b"tkhd")?;
        let (version, _) = tkhd.version()?;
        tkhd.take(if version == 1 { 16 } else { 8 })?;
        let track = tkhd.u32()?;
        tkhd.take(4 + if version == 1 { 8 } else { 4 } + 16)?;
        let place = tkhd.take(44)?.to_vec();
        let turned = {
            let mut m = Bytes(&place);
            // (a, b, u, c, d: on its side when what goes across the picture goes down the screen)
            let (a, b) = (m.u32()? as i32, m.u32()? as i32);
            a == 0 && b != 0
        };

        let mdia = trak.need(b"mdia")?;
        let mut mdhd = mdia.need(b"mdhd")?;
        let (version, _) = mdhd.version()?;
        mdhd.take(if version == 1 { 16 } else { 8 })?;
        let clock = mdhd.u32()?;
        if clock == 0 {
            return Err(Trouble::Broken("no clock"));
        }

        let stbl = mdia.need(b"minf")?.need(b"stbl")?;
        let stsd = stbl.need(b"stsd")?;
        let mut entries = stsd;
        entries.take(8)?;
        if entries.boxes().any(|(kind, _)| &kind == b"encv") {
            return Err(Trouble::Locked);
        }
        let (kind, mut entry) = entries.boxes().next().ok_or(Trouble::Broken("stsd"))?;
        entry.take(24)?;
        let (w, h) = (u32::from(entry.u16()?), u32::from(entry.u16()?));
        if w == 0 || h == 0 {
            return Err(Trouble::Broken("no size"));
        }
        entry.take(50)?;
        let hdr = entry.find(b"colr").is_some_and(|mut c| {
            c.name().ok().as_ref() == Some(b"nclx") && c.u16().is_ok() && matches!(c.u16(), Ok(16 | 18))
        });

        let begins = trak.find(b"edts").and_then(|e| e.find(b"elst")).and_then(|mut e| {
            let (version, _) = e.version().ok()?;
            let mut left = e.u32().ok()?;
            while left > 0 {
                e.time(version).ok()?;
                let at = if version == 1 {
                    e.u64().ok()? as i64
                } else {
                    i64::from(e.u32().ok()? as i32)
                };
                e.take(4).ok()?;
                // (-1: nothing is shown for a while)
                if at >= 0 {
                    return Some(at);
                }
                left -= 1;
            }
            None
        });
        let usual = moov
            .find(b"mvex")
            .and_then(|m| {
                m.boxes().filter(|(n, _)| n == b"trex").find_map(|(_, mut t)| {
                    t.version().ok()?;
                    (t.u32().ok()? == track)
                        .then(|| Some([t.u32().ok()?, t.u32().ok()?, t.u32().ok()?, t.u32().ok()?]))?
                })
            })
            .unwrap_or([1, 0, 0, 0]);
        let (width, height) = if turned { (h, w) } else { (w, h) };
        Ok(Self {
            kind,
            width,
            height,
            hdr,
            sound,
            head: Head {
                clock,
                place,
                ways: boxed(b"stsd", &[stsd.0]),
                begins,
            },
            track,
            usual,
            pictures: listed(stbl)?,
        })
    }

    /// One part (moof), which lies at `at` in the file: its pictures come after the ones before.
    fn part(&mut self, moof: &[u8], at: u64) -> Read1<()> {
        for (name, traf) in Bytes(moof).boxes() {
            if &name != b"traf" {
                continue;
            }
            let mut tfhd = traf.need(b"tfhd")?;
            let (_, flags) = tfhd.version()?;
            if tfhd.u32()? != self.track {
                continue;
            }
            if traf.find(b"senc").is_some() {
                return Err(Trouble::Locked);
            }
            // (without a word about it, places count from the part's own beginning, as every part has one video)
            let base = if flags & 1 != 0 { tfhd.u64()? } else { at };
            let mut usual = self.usual;
            for (bit, value) in [0x2, 0x8, 0x10, 0x20].iter().zip(&mut usual) {
                if flags & bit != 0 {
                    *value = tfhd.u32()?;
                }
            }
            let mut next = base;
            for (name, mut trun) in traf.boxes() {
                if &name != b"trun" {
                    continue;
                }
                let (_, flags) = trun.version()?;
                let count = trun.u32()?;
                if flags & 0x1 != 0 {
                    next = base
                        .checked_add_signed(i64::from(trun.u32()? as i32))
                        .ok_or(Trouble::Broken("trun"))?;
                }
                let first = if flags & 0x4 != 0 { Some(trun.u32()?) } else { None };
                if self.pictures.len() + count as usize > PICTURES {
                    return Err(Trouble::Broken("too many"));
                }
                for i in 0..count {
                    let mut said = |bit: u32, usual: u32| {
                        if flags & bit != 0 { trun.u32() } else { Ok(usual) }
                    };
                    let lasts = said(0x100, usual[1])?;
                    let bytes = said(0x200, usual[2])?;
                    let is = said(0x400, first.filter(|_| i == 0).unwrap_or(usual[3]))?;
                    let later = said(0x800, 0)? as i32;
                    self.pictures.push(Picture {
                        at: next,
                        bytes,
                        lasts,
                        later,
                        whole: is & 0x1_0000 == 0,
                        way: usual[0].max(1),
                    });
                    next += u64::from(bytes);
                }
            }
        }
        Ok(())
    }

    fn movie(self) -> Read1<Movie> {
        if self.pictures.iter().all(|p| p.lasts == 0) {
            return Err(Trouble::Broken("no times"));
        }
        Ok(Movie {
            kind: self.kind,
            width: self.width,
            height: self.height,
            hdr: self.hdr,
            sound: self.sound,
            head: self.head,
            pictures: self.pictures,
        })
    }
}

/// What Windows reads of a video at a time, and where in it such a block begins.
#[cfg(any(windows, test))]
pub const BLOCK: u64 = 256 << 10;

/// What is put behind a video in parts so that Windows finds a place in it: the list of the parts that stands before them
/// (`sidx`), which its reader does not look at, written as the one it looks for at the end (`mfra`). Without it every part
/// before the place is fetched to see how long it is. `head`: the video's first [`BLOCK`], `length`: all of its bytes. The list
/// begins with a block of its own: looking for it asks for none of the video. None: no such video.
#[cfg(any(windows, test))]
pub fn places(head: &[u8], length: u64) -> Option<Vec<u8>> {
    let (mut video, mut list) = (None, None);
    for (name, body) in Bytes(head).boxes() {
        match &name {
            b"moov" => video = Some(Found::of(body.0).ok()?),
            b"sidx" => {
                let end = body.0.as_ptr_range().end as usize - head.as_ptr() as usize;
                list = Some((body, end as u64));
                break;
            }
            _ => {}
        }
    }
    let (video, (mut sidx, mut at)) = (video?, list?);
    let (version, _) = sidx.version().ok()?;
    sidx.take(4).ok()?;
    let clock = sidx.u32().ok().filter(|c| *c != 0)?;
    let mut time = sidx.time(version).ok()?;
    at = at.checked_add(sidx.time(version).ok()?)?;
    let count = sidx.u32().ok()? & 0xffff;
    let mut entries = Vec::new();
    for _ in 0..count {
        let (size, lasts) = (sidx.u32().ok()?, sidx.u32().ok()?);
        sidx.take(4).ok()?;
        // (a list of lists)
        if size >> 31 != 0 {
            return None;
        }
        let there = u128::from(time) * u128::from(video.head.clock) / u128::from(clock);
        entries.extend(u64::try_from(there).ok()?.to_be_bytes());
        entries.extend(at.to_be_bytes());
        entries.extend([1, 1, 1]);
        time = time.checked_add(lasts.into())?;
        at = at.checked_add(size.into())?;
    }
    if count == 0 || at > length {
        return None;
    }
    let tfra = full(
        b"tfra",
        1,
        0,
        &[&video.track.to_be_bytes(), &[0; 4], &count.to_be_bytes(), &entries],
    );
    let size = (8 + tfra.len() + 16) as u32;
    let mfra = boxed(b"mfra", &[&tfra, &full(b"mfro", 0, 0, &[&size.to_be_bytes()])]);
    let gap = (length + 8).next_multiple_of(BLOCK) - length - 8;
    Some([boxed(b"free", &[&vec![0; gap as usize]]), mfra].concat())
}

/// The pictures of a file with one list for all; none where they come in parts.
fn listed(stbl: Bytes) -> Read1<Vec<Picture>> {
    let table = |name: &[u8; 4]| -> Read1<Option<(Bytes, usize)>> {
        let Some(mut b) = stbl.find(name) else { return Ok(None) };
        b.version()?;
        let n = b.u32()? as usize;
        Ok(Some((b, n)))
    };
    let Some(mut stsz) = stbl.find(b"stsz") else {
        return Err(Trouble::Broken("stsz"));
    };
    stsz.version()?;
    let same = stsz.u32()?;
    let count = stsz.u32()? as usize;
    if count == 0 {
        return Ok(Vec::new());
    }
    if count > PICTURES {
        return Err(Trouble::Broken("too many"));
    }
    let mut pictures = Vec::with_capacity(count);
    for _ in 0..count {
        pictures.push(Picture {
            at: 0,
            bytes: if same == 0 { stsz.u32()? } else { same },
            lasts: 0,
            later: 0,
            whole: true,
            way: 1,
        });
    }

    let mut spread = |name: &'static [u8; 4], set: &dyn Fn(&mut Picture, u32)| -> Read1<()> {
        let Some((mut b, n)) = table(name)? else { return Ok(()) };
        let mut i = 0_usize;
        for _ in 0..n {
            let (times, v) = (b.u32()? as usize, b.u32()?);
            let to = i.saturating_add(times).min(count);
            pictures[i..to].iter_mut().for_each(|p| set(p, v));
            i = to;
        }
        Ok(())
    };
    spread(b"stts", &|p, v| p.lasts = v)?;
    spread(b"ctts", &|p, v| p.later = v as i32)?;
    if let Some((mut b, n)) = table(b"stss")? {
        pictures.iter_mut().for_each(|p| p.whole = false);
        for _ in 0..n {
            if let Some(p) = (b.u32()? as usize).checked_sub(1).and_then(|i| pictures.get_mut(i)) {
                p.whole = true;
            }
        }
    }

    let (mut places, heaps, wide) = match (table(b"stco")?, table(b"co64")?) {
        (Some((b, n)), _) => (b, n, 0),
        (_, Some((b, n))) => (b, n, 1),
        _ => return Err(Trouble::Broken("stco")),
    };
    let (mut stsc, mut left) = table(b"stsc")?.ok_or(Trouble::Broken("stsc"))?;
    let mut next = None;
    let mut read = || -> Read1<Option<(usize, u32, u32)>> {
        if left == 0 {
            return Ok(None);
        }
        left -= 1;
        Ok(Some((stsc.u32()? as usize, stsc.u32()?, stsc.u32()?)))
    };
    let (mut each, mut way) = (0, 1);
    let mut i = 0;
    for heap in 1..=heaps {
        if i >= count {
            break;
        }
        if heap == 1 {
            next = read()?;
        }
        while let Some((_, n, w)) = next.filter(|(from, ..)| *from <= heap) {
            (each, way) = (n, w);
            next = read()?;
        }
        let mut at = places.time(wide)?;
        let to = i.saturating_add(each as usize).min(count);
        for p in &mut pictures[i..to] {
            p.at = at;
            p.way = way;
            at += u64::from(p.bytes);
        }
        i = to;
    }
    if i < count {
        return Err(Trouble::Broken("stsc"));
    }
    Ok(pictures)
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::PathBuf;

    /// Made by us with ffmpeg: desktop/src/test/resources/clips/README.md.
    fn clip(name: &str) -> PathBuf {
        Path::new(env!("CARGO_MANIFEST_DIR"))
            .join("../src/test/resources/clips")
            .join(name)
    }

    fn aside(name: &str) -> PathBuf {
        std::env::temp_dir().join(format!("siren-mp4-{}-{name}", std::process::id()))
    }

    fn pictures(m: &Movie, path: &Path) -> Vec<Vec<u8>> {
        let all = std::fs::read(path).unwrap();
        m.pictures
            .iter()
            .map(|p| all[p.at as usize..][..p.bytes as usize].to_vec())
            .collect()
    }

    #[test]
    fn what_is_in_a_file() {
        let of = |name: &str| {
            let m = Movie::read(&clip(name)).unwrap();
            assert_eq!(&m.kind, b"avc1");
            assert!(!m.hdr);
            (m.width, m.height, m.pictures(), m.length_ms(), m.sound)
        };
        assert_eq!(of("square_parts.mp4"), (360, 360, 30, 1000, false));
        assert_eq!(of("tall_with_sound.mp4"), (270, 480, 24, 1000, true));
        // (filmed 320 wide and 180 high, the phone on its side)
        assert_eq!(of("on_its_side.mp4"), (180, 320, 10, 333, false));
    }

    #[test]
    fn a_copy_has_the_same_pictures_in_one_list_and_no_sound() {
        for name in ["square_parts.mp4", "tall_with_sound.mp4", "on_its_side.mp4"] {
            let was = Movie::read(&clip(name)).unwrap();
            let to = aside(name);
            was.copy(&clip(name), &to).unwrap();
            let is = Movie::read(&to).unwrap();
            assert_eq!(
                (is.width, is.height, is.kind, is.length_ms(), is.sound),
                (was.width, was.height, was.kind, was.length_ms(), false)
            );
            assert_eq!(pictures(&is, &to), pictures(&was, &clip(name)));
            let told = |m: &Movie| {
                m.pictures
                    .iter()
                    .map(|p| (p.lasts, p.later, p.whole, p.way))
                    .collect::<Vec<_>>()
            };
            assert_eq!(told(&is), told(&was), "{name}");
            assert_eq!(
                (is.head.clock, &is.head.ways, &is.head.place),
                (was.head.clock, &was.head.ways, &was.head.place)
            );
            assert_eq!(
                is.head.begins,
                Some(was.head.begins.unwrap_or_else(|| first_shown(&was.pictures)))
            );
            // (one list: nothing comes in parts any more)
            let all = std::fs::read(&to).unwrap();
            let names: Vec<_> = Bytes(&all).boxes().map(|(n, _)| n).collect();
            assert_eq!(names, [*b"ftyp", *b"moov", *b"mdat"]);
            std::fs::remove_file(to).unwrap();
        }
    }

    #[test]
    fn the_parts_of_a_video_are_listed_behind_it() {
        let mut all = std::fs::read(clip("wide_pieces.mp4")).unwrap();
        let length = all.len() as u64;
        let behind = places(&all[..2000], length).unwrap();
        // (where its parts are, by going through them)
        let mut parts = Vec::new();
        let mut at = 0;
        for (name, body) in Bytes(&all).boxes() {
            if &name == b"moof" {
                parts.push(at);
            }
            at += 8 + body.0.len() as u64;
        }
        assert_eq!((at, parts.len()), (length, 12));
        all.extend(&behind);
        let end = all.len();
        // (its last word says how long the list is, which has the last block for itself)
        let long = Bytes(&all[end - 4..]).u32().unwrap() as usize;
        assert_eq!((end - long) as u64, BLOCK);
        let (name, mfra) = Bytes(&all[end - long..]).boxes().next().unwrap();
        assert_eq!((&name, mfra.0.len() + 8), (b"mfra", long));
        let mut tfra = mfra.find(b"tfra").unwrap();
        assert_eq!(tfra.version().unwrap(), (1, 0));
        let clock = Movie::read(&clip("wide_pieces.mp4")).unwrap().head.clock;
        assert_eq!([(); 3].map(|()| tfra.u32().unwrap()), [1, 0, 12]);
        for (i, part) in (0_u64..).zip(parts) {
            let is = (tfra.u64().unwrap(), tfra.u64().unwrap(), tfra.take(3).unwrap());
            assert_eq!(is, (i * 5 * u64::from(clock), part, &[1, 1, 1][..]));
        }
        assert!(tfra.0.is_empty());
        // (and it is still a file every reader goes through to its end)
        let names: Vec<_> = Bytes(&all).boxes().map(|(n, _)| n).collect();
        assert_eq!(names[names.len() - 3..], [*b"mdat", *b"free", *b"mfra"]);
    }

    #[test]
    fn a_video_without_a_list_of_its_parts_stays_as_it_is() {
        for name in ["square_parts.mp4", "tall_with_sound.mp4", "README.md"] {
            let all = std::fs::read(clip(name)).unwrap();
            assert_eq!(places(&all, all.len() as u64), None, "{name}");
        }
        let all = std::fs::read(clip("wide_pieces.mp4")).unwrap();
        assert_eq!(places(&all[..700], all.len() as u64), None);
        assert_eq!(places(&all, all.len() as u64 - 1), None);
        assert_eq!(places(&[], 0), None);
    }

    #[test]
    fn a_broken_file_is_said_to_be_one() {
        let good = std::fs::read(clip("square_parts.mp4")).unwrap();
        let read = |b: &[u8]| {
            let f = aside("broken.mp4");
            std::fs::write(&f, b).unwrap();
            let r = Movie::read(&f);
            std::fs::remove_file(f).unwrap();
            r.map(|m| m.pictures())
        };
        assert_eq!(read(&good), Ok(30));
        assert_eq!(read(b""), Err(Trouble::Broken("moov")));
        assert_eq!(read(b"GIF89a and so on and on"), Err(Trouble::Broken("a box")));
        // (wherever it ends, and whatever a byte of its lists becomes: an answer, never a crash)
        let pictures = Movie::read(&clip("square_parts.mp4")).unwrap().pictures;
        let whole = pictures.iter().map(|p| p.at as usize + p.bytes as usize).max().unwrap();
        for end in (0..whole).step_by(97) {
            assert_ne!(read(&good[..end]), Ok(30), "{end}");
        }
        let lists = good.windows(4).position(|w| w == b"mdat").unwrap();
        for i in 0..lists {
            for v in [0, 0xff] {
                let mut b = good.clone();
                b[i] = v;
                let _ = read(&b);
            }
        }
    }

    #[test]
    fn a_protected_file_is_left_alone() {
        let mut b = std::fs::read(clip("square_parts.mp4")).unwrap();
        let at = b.windows(4).position(|w| w == b"avc1").unwrap();
        let entry = b[at..]
            .windows(4)
            .skip(1)
            .position(|w| w == b"avc1")
            .map_or(at, |i| at + 1 + i);
        b[entry..entry + 4].copy_from_slice(b"encv");
        let f = aside("locked.mp4");
        std::fs::write(&f, b).unwrap();
        assert_eq!(Movie::read(&f).err(), Some(Trouble::Locked));
        std::fs::remove_file(f).unwrap();
    }
}
