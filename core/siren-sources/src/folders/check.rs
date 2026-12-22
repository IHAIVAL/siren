//! A server tried out for the self-test (docs/NETWORK_SOURCES_PLAN.md 8): signing in, one folder's listing, how fast a song
//! comes and how soon after a jump in it. Says nothing of where the server is, whose it is or what is on it.

use super::fs::{Asked, Folder};
use siren_sync::servers::{File, Server};
use std::fmt::Write;
use std::sync::Arc;
use std::time::Instant;

#[derive(Clone, Debug, PartialEq)]
pub struct Tried {
    pub ok: bool,
    pub summary: String,
    pub detail: String,
}

const READ: i64 = 4 << 20;
const STEP: usize = 256 * 1024;
const JUMP: i64 = 64 * 1024;

/// `s` through `open` (its own connection, so a song that plays is not held up); `song`: one of its songs.
pub(super) fn run(s: &Server, open: impl FnOnce() -> Asked<Arc<dyn Folder>>, song: Option<&File>) -> Tried {
    let safe = match &*s.kind {
        "ftp" if s.plain => ", not encrypted",
        "smb" => "",
        _ if !s.pin.is_empty() => ", TLS, own certificate trusted",
        _ => ", TLS",
    };
    let who = if s.user.is_empty() { "guest" } else { "account" };
    let mut detail = format!("{}{safe}, {who}, folders: {}", s.kind, s.folders.len());
    let tried = open().and_then(|fs| {
        let r = try_out(&*fs, s, song, &mut detail);
        fs.close();
        r
    });
    let (ok, summary) = tried.unwrap_or_else(|e| {
        let _ = write!(detail, "\nfailed: {}", e.kind.word());
        (false, e.kind.word().into())
    });
    Tried { ok, summary, detail }
}

fn ms(t: Instant) -> u128 {
    t.elapsed().as_millis()
}

fn try_out(fs: &dyn Folder, s: &Server, song: Option<&File>, detail: &mut String) -> Asked<(bool, String)> {
    let dir = s.folders.first().map_or("", |f| f);
    let t = Instant::now();
    let n = fs.list(dir)?.len();
    let first = ms(t);
    let t = Instant::now();
    fs.list(dir)?;
    let _ = write!(
        detail,
        "\nsigned in and listed a folder of {n} in {first} ms, again in {} ms",
        ms(t)
    );
    let Some(song) = song else {
        return Ok((true, "reached, no song to read".into()));
    };
    let mut b = vec![0; STEP];
    let most = song.size.min(READ);
    let mut got = 0;
    let t = Instant::now();
    while got < most {
        let step = (most - got).min(STEP as i64) as usize;
        match fs.read(&song.path, got, &mut b[..step])? {
            0 => break,
            n => got += n as i64,
        }
    }
    let took = ms(t).max(1);
    let speed = format!("{:.1}", got as f64 * 8.0 / 1000.0 / took as f64);
    let _ = write!(
        detail,
        "\nread {} KB of a song in {took} ms = {speed} Mbit/s",
        got / 1024
    );
    let mut jumps = Vec::new();
    for k in [0.7, 0.2, 0.9, 0.4, 0.6] {
        let at = (song.size as f64 * k) as i64;
        let t = Instant::now();
        fs.read(&song.path, at, &mut b[..(song.size - at).min(JUMP) as usize])?;
        jumps.push(ms(t));
    }
    jumps.sort_unstable();
    let _ = write!(detail, "\na jump in it: {} ms ({}–{})", jumps[2], jumps[0], jumps[4]);
    Ok((got == most, format!("{speed} Mbit/s, jump {} ms", jumps[2])))
}
