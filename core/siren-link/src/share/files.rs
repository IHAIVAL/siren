//! The files of the covers ([`super::covers`]), fetched from whichever device in reach has them: this device asks for a
//! piece (`want`: the file, from where on, the part it has is of which whole), the other answers with it (`part`), and
//! only then the next is asked for. So at most one piece of [`PIECE`] is on its way to a device, between the other words of
//! the link. What came is kept through a lost connection and a closed app, and goes on from there; a file is handed to
//! the app only whole, its SHA-1 being the one the sender said.

use super::{Home, Word};
use crate::hex;
use crate::wire::{PART, WANT};
use ring::digest;
use siren_text::json::{Object, Value};
use siren_text::web::{base64, mime_base64};
use std::collections::{HashMap, HashSet};
use std::fs::{self, File, OpenOptions};
use std::io::{self, Read, Seek, SeekFrom, Write};
use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::time::SystemTime;

/// Bytes of a file in one word: opened and read by the other device's main thread in about a millisecond.
const PIECE: usize = 64 * 1024;
/// A larger file is no cover's.
const MOST: u64 = 32 * 1024 * 1024;
/// Between a file's name and its SHA-1 in the name of what came of it so far.
const OF: char = '~';

pub(super) struct Files {
    home: Arc<dyn Home>,
    /// What came so far.
    parts: PathBuf,
    /// The devices that may be asked, with the files each doesn't have.
    peers: Vec<(String, HashSet<String>)>,
    asked: Option<Asked>,
    asks: u64,
    /// The sums of the files sent, while they stay as they are.
    sums: HashMap<String, (u64, Option<SystemTime>, String)>,
}

/// The piece on its way here.
struct Asked {
    number: u64,
    from: String,
    file: String,
    at: u64,
}

fn part(file: &str, at: u64, all: u64) -> Object {
    Object::new().put("f", file).put("at", at as i64).put("all", all as i64)
}

/// A plain file name, nothing that leaves its folder.
fn is_name(s: &str) -> bool {
    let plain = |b| matches!(b, b'0'..=b'9' | b'a'..=b'z' | b'_' | b'.');
    s.len() <= 64 && !s.starts_with('.') && s.bytes().all(plain) && !s.is_empty()
}

fn sum(file: &Path) -> io::Result<String> {
    let mut f = File::open(file)?;
    let mut sum = digest::Context::new(&digest::SHA1_FOR_LEGACY_USE_ONLY);
    let mut b = vec![0; PIECE];
    loop {
        match f.read(&mut b)? {
            0 => return Ok(hex(sum.finish().as_ref())),
            n => sum.update(&b[..n]),
        }
    }
}

impl Files {
    pub fn new(parts: PathBuf, home: Arc<dyn Home>) -> Self {
        Self {
            home,
            parts,
            peers: Vec::new(),
            asked: None,
            asks: 0,
            sums: HashMap::new(),
        }
    }

    /// `peer` is in reach, or has something new: it may have any file.
    pub fn may_have(&mut self, peer: &str) {
        self.peers.retain(|p| p.0 != peer);
        self.peers.push((peer.into(), HashSet::new()));
    }

    fn lacks(&mut self, peer: &str, file: &str) {
        if let Some(p) = self.peers.iter_mut().find(|p| p.0 == peer) {
            p.1.insert(file.into());
        }
    }

    /// The number of the piece that is waited for.
    pub fn waited(&self) -> Option<u64> {
        self.asked.as_ref().map(|a| a.number)
    }

    /// The piece waited for did not come: that device is gone, or of a version without this. Not asked until it is met again.
    pub fn late(&mut self) {
        if let Some(a) = self.asked.take() {
            self.peers.retain(|p| p.0 != a.from);
        }
    }

    /// The next piece, when none is on its way and something is wanted that a device in reach may have.
    pub fn ask(&mut self) -> Option<Word> {
        if self.asked.is_some() {
            return None;
        }
        let wanted = self.home.cover_files_wanted();
        self.forget_but(&wanted);
        let (file, from) = wanted.into_iter().filter(|f| is_name(f)).find_map(|f| {
            let p = self.peers.iter().find(|p| !p.1.contains(&f))?;
            Some((f, p.0.clone()))
        })?;
        let (of, at) = self.so_far(&file).map(|(_, of, len)| (of, len)).unwrap_or_default();
        let body = Object::new().put("f", &*file).put("at", at as i64).put("h", of);
        self.asks += 1;
        self.asked = Some(Asked {
            number: self.asks,
            from: from.clone(),
            file,
            at,
        });
        Some((from, WANT, body.into()))
    }

    /// Everything that came so far: its path, the file, the SHA-1 of the whole.
    fn all_so_far(&self) -> Vec<(PathBuf, String, String)> {
        let dir = fs::read_dir(&self.parts).into_iter().flatten().flatten();
        dir.filter_map(|e| {
            let name = e.file_name().into_string().ok()?;
            let (file, of) = name.split_once(OF)?;
            Some((e.path(), file.to_owned(), of.to_owned()))
        })
        .collect()
    }

    fn so_far(&self, file: &str) -> Option<(PathBuf, String, u64)> {
        let (path, _, of) = self.all_so_far().into_iter().find(|p| p.1 == file)?;
        let len = fs::metadata(&path).ok()?.len();
        Some((path, of, len))
    }

    /// Of a file nobody wants any more nothing is kept.
    fn forget_but(&self, wanted: &[String]) {
        for (path, file, _) in self.all_so_far() {
            if !wanted.contains(&file) {
                let _ = fs::remove_file(path);
            }
        }
    }

    /// A piece came from `from`.
    pub fn came(&mut self, from: &str, body: &Value) {
        let (file, at) = (body.text("f"), body.long("at", -1));
        // (it starts over when the sender's file is another one than the part here is of)
        let is = |a: &mut Asked| a.from == from && a.file == file && (at == 0 || a.at as i64 == at);
        if self.asked.take_if(is).is_none() {
            return;
        }
        let goes_on = self.put(&file, at as u64, body).unwrap_or(false) && self.so_far(&file).is_some();
        // (it isn't there, or the app could not keep it: not from there over and over)
        if !goes_on && self.home.cover_files_wanted().contains(&file) {
            self.lacks(from, &file);
        }
    }

    /// False: nothing came of it.
    fn put(&mut self, file: &str, at: u64, body: &Value) -> io::Result<bool> {
        let (all, of) = (body.long("all", 0) as u64, body.text("h"));
        let sound = of.len() == 40 && of.bytes().all(|b| b.is_ascii_hexdigit());
        let piece = mime_base64(&body.text("z")).unwrap_or_default();
        if !sound || piece.is_empty() || all > MOST {
            return Ok(false);
        }
        let path = self.parts.join(format!("{file}{OF}{of}"));
        if at == 0 {
            self.drop_so_far(file);
            fs::create_dir_all(&self.parts)?;
        }
        let mut f = OpenOptions::new().append(true).create(at == 0).open(&path)?;
        let len = at + piece.len() as u64;
        if f.metadata()?.len() != at || len > all || f.write_all(&piece).is_err() {
            self.drop_so_far(file);
            return Ok(false);
        }
        drop(f);
        if len < all {
            return Ok(true);
        }
        let whole = sum(&path)? == of;
        if whole {
            self.home.cover_file_came(file, &path);
        }
        self.drop_so_far(file);
        Ok(whole)
    }

    fn drop_so_far(&self, file: &str) {
        for (path, ..) in self.all_so_far().into_iter().filter(|p| p.1 == file) {
            let _ = fs::remove_file(path);
        }
    }

    /// `from` wants a piece of a file: `all` is 0 when it is not here.
    pub fn wanted(&mut self, from: &str, body: &Value) -> Word {
        let file = body.text("f");
        let piece = is_name(&file).then(|| self.home.cover_file(&file)).flatten();
        let piece = piece.and_then(|path| self.piece(&file, &path, body).ok());
        (from.into(), PART, piece.unwrap_or_else(|| part(&file, 0, 0)).into())
    }

    fn piece(&mut self, file: &str, path: &Path, body: &Value) -> io::Result<Object> {
        let mut f = File::open(path)?;
        let m = f.metadata()?;
        let (all, time) = (m.len(), m.modified().ok());
        let known = self.sums.get(file).filter(|s| s.0 == all && s.1 == time);
        let of = match known {
            Some(s) => s.2.clone(),
            None => {
                let of = sum(path)?;
                self.sums.insert(file.into(), (all, time, of.clone()));
                of
            }
        };
        let at = body.long("at", 0).max(0) as u64;
        let at = if body.text("h") == of && at < all { at } else { 0 };
        f.seek(SeekFrom::Start(at))?;
        let mut b = Vec::with_capacity(PIECE);
        f.take(PIECE as u64).read_to_end(&mut b)?;
        Ok(part(file, at, all).put("h", of).put("z", base64(&b)))
    }
}
