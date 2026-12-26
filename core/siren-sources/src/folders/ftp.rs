//! A folder of an FTP server (a NAS, a router's USB disk; docs/NETWORK_SOURCES_PLAN.md 3, 7). Encrypted (FTPS: AUTH TLS, or
//! from the first byte on port 990) unless `plain`, which the user turns on for a server that has no encryption: the password
//! and the music then cross the network as they are. It never goes from one to the other by itself ([`Kind::NoTls`]).
//!
//! FTP reads a file from one place on, over a connection of its own, so one is left open and read on
//! ([`Folder::in_order`]); a read elsewhere opens another. At most [`SESSIONS`] sign-ins at a time, fewer when the server
//! allows fewer.
//!
//! Read-only: no command here changes anything on the server. The data connection always goes to the host itself, whatever
//! address the server names. Paths are below the folder the server signs in to.

use super::fs::{Asked, Entry, Failure, Folder, Kind, OldText, join, last, latin, parent};
use super::http::line_bytes;
use super::time::DAY;
use super::{ftp_list, tls};
use siren_net::server::{ServerTls, Stream, TlsError, Versions, connect};
use siren_text::re;
use siren_text::regex::Regex;
use std::collections::HashMap;
use std::io::{BufReader, Read, Write};
use std::net::TcpStream;
use std::sync::{Arc, Condvar, LazyLock, Mutex, MutexGuard, PoisonError};
use std::time::{Duration, Instant, SystemTime};

/// The port that is encrypted from the first byte.
const IMPLICIT: u16 = 990;
/// The song playing, the next one (or its copy for the cache), and a scan.
const SESSIONS: usize = 3;
const WAIT: Duration = Duration::from_secs(25);
/// Bytes read of a file in one go: a song being played or copied, not a look at its tags.
const SONG: u64 = 1024 * 1024;
const STOP: Duration = Duration::from_secs(5);

struct Account {
    host: String,
    port: u16,
    user: String,
    password: String,
    plain: bool,
    pin: String,
}

pub struct Ftp {
    of: Account,
    old: Arc<dyn OldText>,
    pool: Mutex<Pool>,
    freed: Condvar,
    /// Names that are not UTF-8 on the server: path → its bytes, as last listed.
    odd: Mutex<HashMap<String, Vec<u8>>>,
}

struct Pool {
    free: Vec<Session>,
    /// Sessions there are, with those still signing in, and how many of them the server has let in.
    count: usize,
    signed: usize,
    /// The account was turned away ([`Folder::refused`]).
    refused: bool,
    limit: usize,
    closed: bool,
    generation: u32,
    /// TLS 1.2 first: a data connection must go on with the control connection's session (servers insist on it), and that is
    /// the version where a session may be used many times. A server with 1.3 only gets that.
    versions: Versions,
}

/// Why there is no session.
enum No {
    /// The server takes no more sign-ins at once.
    Full(String),
    /// It speaks TLS another way.
    Tls(String),
    Failed(Failure),
}

impl<T: Into<Failure>> From<T> for No {
    fn from(e: T) -> No {
        No::Failed(e.into())
    }
}

struct Said {
    code: u16,
    text: Vec<u8>,
}

struct Session {
    control: BufReader<Stream>,
    tls: Option<ServerTls>,
    host: String,
    /// The server's names are UTF-8 (else guessed, and sent back as the bytes they came as).
    utf8: bool,
    mlsd: bool,
    /// The folder signed in to, no slash at its end.
    home: Vec<u8>,
    epsv: bool,
    /// The file being read: its connection, its path, and the place the next byte of it has.
    data: Option<Stream>,
    path: Option<String>,
    pos: i64,
    /// Bytes read of it since it was opened.
    run: u64,
    used: Instant,
}

/// "Closing the connection": to a sign-in, no room for one more; later, one that was quiet for too long. It may come unasked
/// and is then read as the answer to the next command.
const CLOSING: u16 = 421;

/// Whether a refused sign-in is about how many are signed in, not about the account (ProFTPD says that with 530 too).
fn crowded(text: &[u8]) -> bool {
    static CROWDED: LazyLock<Regex> = LazyLock::new(|| re(r"(?i-u:too many|maximum)"));
    CROWDED.is_match(&latin(text))
}

fn full(text: &[u8]) -> String {
    let l = latin(text);
    format!("the server is full: {}", l.chars().take(80).collect::<String>())
}

impl Session {
    /// Signs in. `more`: other sessions of ours are open.
    fn open(of: &Account, versions: Versions, more: bool) -> Result<Session, No> {
        let tls = if of.plain {
            None
        } else {
            Some(ServerTls::new(&of.host, &of.pin, versions).map_err(tls::failure)?)
        };
        let mut s = Session {
            control: BufReader::new(Stream::Plain(dial(&of.host, of.port)?)),
            tls,
            host: of.host.clone(),
            utf8: false,
            mlsd: false,
            home: Vec::new(),
            epsv: true,
            data: None,
            path: None,
            pos: 0,
            run: 0,
            used: Instant::now(),
        };
        s.sign_in(of, more)?;
        Ok(s)
    }

    fn sign_in(&mut self, of: &Account, more: bool) -> Result<(), No> {
        if !of.plain && of.port == IMPLICIT {
            self.secure()?;
        }
        let hi = self.reply()?;
        if hi.code >= 400 {
            return Err(No::Full(full(&hi.text)));
        }
        if !of.plain && of.port != IMPLICIT {
            let r = self.say(b"AUTH TLS")?;
            if r.code == CLOSING {
                return Err(No::Full(full(&r.text)));
            }
            if r.code != 234 {
                return Err(Failure::new(Kind::NoTls, "the server has no TLS").into());
            }
            self.secure()?;
        }
        let guest = of.user.is_empty();
        let user = if guest { "anonymous" } else { &of.user };
        let mut r = self.say(&[b"USER ", user.as_bytes()].concat())?;
        if r.code == 331 {
            let pw = if guest { "siren@" } else { &of.password };
            r = self.say(&[b"PASS ", pw.as_bytes()].concat())?;
        }
        // (some say "too many connections" with the answer for a wrong password)
        if r.code == CLOSING || !matches!(r.code, 230 | 202) && (more || crowded(&r.text)) {
            return Err(No::Full(full(&r.text)));
        }
        if !matches!(r.code, 230 | 202) {
            let kind = if matches!(r.code, 530 | 332 | 331 | 430) {
                Kind::SignIn
            } else {
                Kind::Other
            };
            return Err(Failure::new(kind, format!("sign-in refused ({})", r.code)).into());
        }
        if !of.plain {
            self.send(b"PBSZ 0")?;
            if self.send(b"PROT P")?.code != 200 {
                return Err(Failure::new(Kind::NoTls, "the server encrypts no files").into());
            }
        }
        let feat = self.send(b"FEAT")?;
        if feat.code == 211 {
            for l in latin(&feat.text).to_ascii_uppercase().lines().map(str::trim) {
                self.mlsd |= l.starts_with("MLST") || l.starts_with("MLSD");
                self.utf8 |= l == "UTF8";
            }
        }
        if self.utf8 {
            self.send(b"OPTS UTF8 ON")?;
        }
        let r = self.send(b"TYPE I")?;
        if r.code >= 400 {
            return Err(Failure::broken("no binary transfers").into());
        }
        let r = self.send(b"PWD")?;
        if r.code == 257 {
            self.home = quoted(&r.text);
        }
        Ok(())
    }

    fn shake(&self, s: TcpStream) -> Result<Stream, TlsError> {
        match &self.tls {
            Some(t) => t.wrap(s),
            None => Ok(Stream::Plain(s)),
        }
    }

    fn secure(&mut self) -> Result<(), No> {
        // (what came before the encryption and was not read yet is not listened to)
        let s = self.control.get_ref().socket().try_clone()?;
        let s = self.shake(s).map_err(|e| match e {
            TlsError::No(why) => No::Tls(why),
            e => tls::failure(e).into(),
        })?;
        self.control = BufReader::new(s);
        Ok(())
    }

    /// A command's answer; a connection the server has closed meanwhile is a broken one.
    fn send(&mut self, command: &[u8]) -> Asked<Said> {
        match self.say(command)? {
            r if r.code == CLOSING => Err(Failure::broken("the server closed the connection (421)")),
            r => Ok(r),
        }
    }

    fn say(&mut self, command: &[u8]) -> Asked<Said> {
        // (a line break in a name would be a command of its own)
        if command.iter().any(|b| matches!(b, b'\r' | b'\n' | 0)) {
            return Err(Failure::new(Kind::NoFolder, "a name no command can hold"));
        }
        let mut b = Vec::with_capacity(command.len() + 2);
        for c in command {
            b.push(*c);
            // (0xFF is doubled: Telnet's own mark)
            if *c == 0xFF {
                b.push(0xFF);
            }
        }
        b.extend_from_slice(b"\r\n");
        let c = self.control.get_mut();
        c.write_all(&b)?;
        c.flush()?;
        self.reply()
    }

    fn reply(&mut self) -> Asked<Said> {
        let mut text = line_bytes(&mut self.control)?;
        let head = text
            .get(..3)
            .and_then(|h| std::str::from_utf8(h).ok())
            .map(str::to_owned);
        let code = head.as_ref().and_then(|h| h.parse().ok());
        let (Some(head), Some(code)) = (head, code) else {
            return Err(Failure::broken("not an FTP answer"));
        };
        if text.get(3) == Some(&b'-') {
            let end = head + " ";
            loop {
                let l = line_bytes(&mut self.control)?;
                text.push(b'\n');
                text.extend_from_slice(&l);
                if l.starts_with(end.as_bytes()) {
                    break;
                }
                if text.len() > 256 * 1024 {
                    return Err(Failure::broken("answer too long"));
                }
            }
        }
        Ok(Said { code, text })
    }

    /// A data connection the server waits on, its port asked for with EPSV or PASV.
    fn passive(&mut self) -> Asked<TcpStream> {
        static EPSV: LazyLock<Regex> = LazyLock::new(|| re(r"\((?s:.){3}([0-9]+)(?s:.)\)"));
        static PASV: LazyLock<Regex> = LazyLock::new(|| re(r"[0-9]+,[0-9]+,[0-9]+,[0-9]+,([0-9]+),([0-9]+)"));
        if self.epsv {
            let r = self.send(b"EPSV")?;
            let text = latin(&r.text);
            let port = EPSV
                .captures(&text)
                .filter(|_| r.code == 229)
                .and_then(|m| m[1].parse().ok());
            if let Some(p) = port {
                return dial(&self.host, p);
            }
            self.epsv = false;
        }
        let r = self.send(b"PASV")?;
        let text = latin(&r.text);
        let port = PASV.captures(&text).filter(|_| r.code == 227).and_then(|m| {
            let (high, low): (u8, u8) = (m[1].parse().ok()?, m[2].parse().ok()?);
            Some(u16::from_be_bytes([high, low]))
        });
        match port {
            Some(p) => dial(&self.host, p),
            None => Err(Failure::broken(format!("no data connection ({})", r.code))),
        }
    }

    /// Runs a command and hands over its data connection; `from`: where in the file to begin.
    fn transfer(&mut self, command: &[u8], from: i64) -> Asked<Stream> {
        let s = self.passive()?;
        if from > 0 && self.send(format!("REST {from}").as_bytes())?.code != 350 {
            return Err(Failure::broken("the server starts files only at their beginning"));
        }
        let r = self.send(command)?;
        match r.code {
            550 | 553 | 450 => Err(Failure::new(Kind::NoFolder, format!("not found ({})", r.code))),
            530 | 532 => Err(Failure::new(Kind::SignIn, format!("refused ({})", r.code))),
            400.. => Err(Failure::broken(format!("the server said {}", r.code))),
            _ => self.shake(s).map_err(tls::failure),
        }
    }

    /// What is in a folder, the lines as they came.
    fn lines(&mut self, dir: &[u8]) -> Asked<Vec<String>> {
        self.stop()?;
        // (gone to first, then listed without its name: a listing's own argument may be read as options or a pattern)
        let c = self.send(&[b"CWD ".as_slice(), if dir.is_empty() { b"/" } else { dir }].concat())?;
        match c.code {
            550 | 553 => return Err(Failure::new(Kind::NoFolder, format!("not found ({})", c.code))),
            400.. => return Err(Failure::broken(format!("the server said {}", c.code))),
            _ => {}
        }
        let mut s = match self.transfer(if self.mlsd { b"MLSD" } else { b"LIST" }, 0) {
            Err(e) if self.mlsd && !e.told() => {
                self.mlsd = false;
                self.transfer(b"LIST", 0)?
            }
            r => r?,
        };
        let mut b = Vec::new();
        s.read_to_end(&mut b)?;
        drop(s);
        let end = self.reply()?;
        if end.code >= 400 {
            return Err(Failure::broken(format!("the listing broke off ({})", end.code)));
        }
        let lines = b
            .split(|b| *b == b'\n')
            .map(|l| latin(l).trim_end_matches('\r').to_owned());
        Ok(lines.filter(|l| !l.is_empty()).collect())
    }

    fn start(&mut self, path: &str, wire: &[u8], at: i64) -> Asked<()> {
        self.stop()?;
        self.data = Some(self.transfer(&[b"RETR ", wire].concat(), at)?);
        self.path = Some(path.into());
        self.pos = at;
        self.run = 0;
        Ok(())
    }

    /// The next bytes of the open file; 0 at its end.
    fn next(&mut self, b: &mut [u8]) -> Asked<usize> {
        let mut got = 0;
        while got < b.len() {
            let Some(s) = &mut self.data else {
                break;
            };
            let n = s.read(&mut b[got..])?;
            if n == 0 {
                self.leave();
                // (an end that is none: the server says the transfer broke off)
                if self.reply()?.code >= 400 {
                    return Err(Failure::broken("the file broke off"));
                }
                break;
            }
            got += n;
            self.pos += n as i64;
            self.run += n as u64;
        }
        Ok(got)
    }

    fn leave(&mut self) {
        self.data = None;
        self.path = None;
    }

    /// Leaves the open file: its connection is closed, and the server's word on that is read.
    fn stop(&mut self) -> Asked<()> {
        if self.data.is_none() {
            return Ok(());
        }
        self.leave();
        let socket = self.control.get_ref().socket();
        let was = socket.read_timeout()?;
        socket.set_read_timeout(Some(STOP))?;
        self.reply()?;
        self.control.get_ref().socket().set_read_timeout(was)?;
        Ok(())
    }
}

fn dial(host: &str, port: u16) -> Asked<TcpStream> {
    connect(host, port).map_err(|_| tls::unreachable())
}

/// What stands between the first and the last quotation mark, "" for ".", no slash at its end.
fn quoted(b: &[u8]) -> Vec<u8> {
    let Some(from) = b.iter().position(|b| *b == b'"') else {
        return Vec::new();
    };
    let to = b
        .iter()
        .rposition(|b| *b == b'"')
        .filter(|t| *t > from)
        .unwrap_or(b.len());
    let mut out: Vec<u8> = Vec::new();
    let mut inside = b[from + 1..to].iter().peekable();
    while let Some(c) = inside.next() {
        out.push(*c);
        if *c == b'"' {
            inside.next_if(|n| **n == b'"');
        }
    }
    while out.last() == Some(&b'/') {
        out.pop();
    }
    out
}

fn today() -> i64 {
    let t = SystemTime::now()
        .duration_since(SystemTime::UNIX_EPOCH)
        .unwrap_or_default();
    t.as_millis() as i64 / DAY
}

fn joined(dir: &[u8], name: &[u8]) -> Vec<u8> {
    if dir.is_empty() {
        name.to_vec()
    } else {
        [dir, b"/", name].concat()
    }
}

impl Ftp {
    pub fn new(
        host: &str,
        port: u16,
        user: &str,
        password: Option<&str>,
        plain: bool,
        pin: &str,
        old: Arc<dyn OldText>,
    ) -> Ftp {
        Ftp {
            of: Account {
                host: host.into(),
                port,
                user: user.into(),
                password: password.unwrap_or_default().into(),
                plain,
                pin: pin.into(),
            },
            old,
            pool: Mutex::new(Pool {
                free: Vec::new(),
                count: 0,
                signed: 0,
                refused: false,
                limit: SESSIONS,
                closed: false,
                generation: 0,
                versions: Versions::Old,
            }),
            freed: Condvar::new(),
            odd: Mutex::default(),
        }
    }

    fn pool(&self) -> MutexGuard<'_, Pool> {
        self.pool.lock().unwrap_or_else(PoisonError::into_inner)
    }

    /// A session to use: one that `fits`, else one with no file open, else a new one, else a tag reader's, else the one
    /// unused for longest. Until the server has let one in, only one at a time tries: a wrong password is sent once.
    fn take(&self, fits: &dyn Fn(&Session) -> bool) -> Asked<Session> {
        let end = Instant::now() + WAIT;
        loop {
            let (versions, more) = {
                let mut p = self.pool();
                loop {
                    if p.closed {
                        return Err(Failure::broken("closed"));
                    }
                    if p.refused {
                        return Err(Failure::refused());
                    }
                    let l = &p.free;
                    let at = l
                        .iter()
                        .position(fits)
                        .or_else(|| l.iter().position(|s| s.path.is_none()))
                        .or_else(|| {
                            let oldest = || (0..l.len()).min_by_key(|i| (l[*i].run >= SONG, l[*i].used));
                            if p.count < p.limit { None } else { oldest() }
                        });
                    if let Some(i) = at {
                        return Ok(p.free.remove(i));
                    }
                    if p.count < p.limit && (p.count == 0 || p.signed > 0) {
                        p.count += 1;
                        break (p.versions, p.count > 1);
                    }
                    let left = end.saturating_duration_since(Instant::now());
                    if left.is_zero() {
                        return Err(Failure::broken("no connection became free"));
                    }
                    p = self
                        .freed
                        .wait_timeout(p, left)
                        .unwrap_or_else(PoisonError::into_inner)
                        .0;
                }
            };
            let e = match Session::open(&self.of, versions, more) {
                Ok(s) => {
                    self.pool().signed += 1;
                    self.freed.notify_all();
                    return Ok(s);
                }
                Err(e) => e,
            };
            let mut p = self.pool();
            p.count -= 1;
            p.refused |= matches!(&e, No::Failed(e) if e.kind == Kind::SignIn);
            self.freed.notify_all();
            match e {
                // (as many as it lets in, from now on)
                No::Full(_) if p.count > 0 => p.limit = p.count,
                No::Full(why) => return Err(Failure::new(Kind::Other, why)),
                No::Tls(_) if versions == Versions::Old => p.versions = Versions::New,
                No::Tls(why) => return Err(Failure::broken(why)),
                No::Failed(e) => return Err(e),
            }
        }
    }

    fn give(&self, mut s: Session, ok: bool, generation: u32) {
        s.used = Instant::now();
        let mut p = self.pool();
        let out = if ok && !p.closed && generation == p.generation {
            p.free.push(s);
            None
        } else {
            p.count -= 1;
            p.signed -= 1;
            Some(s)
        };
        self.freed.notify_all();
        drop(p);
        drop(out);
    }

    /// `f` on a session; once more on a fresh one when the first had been cut off.
    fn call<T>(&self, fits: &dyn Fn(&Session) -> bool, mut f: impl FnMut(&mut Session) -> Asked<T>) -> Asked<T> {
        let mut again = true;
        loop {
            let mut s = self.take(fits)?;
            let generation = self.pool().generation;
            match f(&mut s) {
                Ok(r) => {
                    self.give(s, true, generation);
                    return Ok(r);
                }
                // (the server's own answer: the session is as good as before, but for one about the encryption)
                Err(e) if e.told() => {
                    self.give(s, e.kind == Kind::NoFolder, generation);
                    return Err(e);
                }
                Err(e) => {
                    self.give(s, false, generation);
                    // (the others were most likely cut off with it)
                    self.let_go();
                    if !std::mem::take(&mut again) {
                        return Err(e);
                    }
                }
            }
        }
    }

    fn let_go(&self) {
        let mut p = self.pool();
        let out = std::mem::take(&mut p.free);
        p.count -= out.len();
        p.signed -= out.len();
        self.freed.notify_all();
        drop(p);
        drop(out);
    }

    fn odd(&self) -> MutexGuard<'_, HashMap<String, Vec<u8>>> {
        self.odd.lock().unwrap_or_else(PoisonError::into_inner)
    }

    /// A path as the server wants it: absolute, its own bytes.
    fn wire(&self, s: &mut Session, path: &str) -> Asked<Vec<u8>> {
        if path.is_empty() {
            return Ok(s.home.clone());
        }
        let known = self.odd().get(path).cloned();
        let of = match known {
            Some(b) => b,
            None if s.utf8 || path.is_ascii() => path.as_bytes().to_vec(),
            None => {
                // (names kept from an earlier run: the folders on the way are listed for their bytes)
                let mut at = String::new();
                for part in path.split('/') {
                    let p = join(&at, part);
                    if !part.is_ascii() && !self.odd().contains_key(&p) {
                        match self.list_on(s, &at) {
                            Err(e) if !e.told() => return Err(e),
                            _ => {}
                        }
                    }
                    at = p;
                }
                let odd = self.odd();
                match (odd.get(path), odd.get(parent(path))) {
                    (Some(b), _) => b.clone(),
                    (_, Some(dir)) => joined(dir, last(path).as_bytes()),
                    _ => path.as_bytes().to_vec(),
                }
            }
        };
        Ok([&s.home[..], b"/", &of].concat())
    }

    fn list_on(&self, s: &mut Session, dir: &str) -> Asked<Vec<Entry>> {
        let w = self.wire(s, dir)?;
        let above = w.strip_prefix(&s.home[..]).unwrap_or(&w);
        let above = &above[above.iter().take_while(|b| **b == b'/').count()..];
        let today = today();
        let l = s.lines(&w)?;
        let rows = l.iter().filter_map(|l| {
            if s.mlsd {
                ftp_list::mlsd(l)
            } else {
                ftp_list::list(l, today)
            }
        });
        Ok(rows
            .map(|r| {
                let b: Vec<u8> = r.name.chars().map(|c| c as u8).collect();
                let name = match std::str::from_utf8(&b) {
                    Ok(n) => n.to_owned(),
                    Err(_) => self.old.old(&b).unwrap_or(r.name),
                };
                let path = join(dir, &name);
                let bytes = joined(above, &b);
                if path.as_bytes() != bytes {
                    self.odd().insert(path.clone(), bytes);
                }
                Entry {
                    path,
                    name,
                    dir: r.dir,
                    size: r.size,
                    modified: r.modified,
                }
            })
            .collect())
    }
}

impl Folder for Ftp {
    fn list(&self, dir: &str) -> Asked<Vec<Entry>> {
        self.call(&|_| false, |s| self.list_on(s, dir))
    }

    fn stat(&self, path: &str) -> Asked<Option<Entry>> {
        if path.is_empty() {
            return Ok(Some(Entry {
                dir: true,
                ..Entry::default()
            }));
        }
        match self.call(&|_| false, |s| self.list_on(s, parent(path))) {
            Ok(l) => Ok(l.into_iter().find(|e| e.path == path)),
            Err(e) if e.kind == Kind::NoFolder => Ok(None),
            Err(e) => Err(e),
        }
    }

    fn read(&self, path: &str, pos: i64, buf: &mut [u8]) -> Asked<usize> {
        if buf.is_empty() {
            return Ok(0);
        }
        let there = |s: &Session| s.pos == pos && s.path.as_deref() == Some(path);
        self.call(&there, |s| {
            if !there(s) {
                let w = self.wire(s, path)?;
                s.start(path, &w, pos)?;
            }
            s.next(buf)
        })
    }

    fn reset(&self) {
        let mut p = self.pool();
        p.generation = p.generation.wrapping_add(1);
        p.limit = SESSIONS;
        drop(p);
        self.let_go();
    }

    fn in_order(&self) -> bool {
        true
    }

    fn refused(&self) -> bool {
        self.pool().refused
    }

    fn close(&self) {
        self.pool().closed = true;
        self.reset();
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_folder_is_read_out_of_its_quotation_marks() {
        for (said, want) in [
            ("257 \"/home/me\" is current", "/home/me"),
            ("257 \"/\"", ""),
            ("257 \"/a \"\"b\"\"/\"", "/a \"b\""),
            ("257 none", ""),
        ] {
            assert_eq!(quoted(said.as_bytes()), want.as_bytes(), "{said}");
        }
    }
}
