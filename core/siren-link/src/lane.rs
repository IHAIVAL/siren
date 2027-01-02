//! The user's own song files on their way between two of the user's Sirens (docs/SIREN_LINK_PLAN.md L4): connections of their
//! own beside the talk, so that a song's bytes never hold up a button.
//!
//! The device that dialled the talk dials these too, at the same port, and says [`MAGIC`] first. Then each side names itself
//! and sends 32 random bytes; from these and the group's key comes a key for each direction of this one connection, and
//! everything after is sealed with it (AES-256-GCM, counted nonces). A device outside the group can read nothing and ask for
//! nothing, and an old connection played again means nothing.
//!
//! What can be asked for is a song by its id in the other device's library, its picture and its words: [`Lender`] looks it up
//! there. There is no word for a path, a folder or a list.

use crate::net::Guest;
use crate::random;
use crate::seal::Counted;
use crate::wire::valid_id;
use ring::aead::Aad;
use siren_text::json::{Object, Value, object};
use std::collections::HashMap;
use std::fs::File;
use std::io::{self, Read, Seek, SeekFrom, Write};
use std::net::{Shutdown, SocketAddr, TcpStream};
use std::sync::atomic::{AtomicI64, AtomicU64, Ordering::*};
use std::sync::{Arc, Condvar, Mutex, MutexGuard, PoisonError, mpsc};
use std::time::{Duration, Instant};

/// The first bytes of such a connection. As the length of a talk frame it is too long, so an older Siren hangs up.
pub(crate) const MAGIC: [u8; 4] = *b"SLN1";
/// Most bytes one answer brings.
pub const PIECE: usize = 512 * 1024;
const TAG: usize = 16;
/// A question is short.
const ASK_MAX: usize = 4096;
/// An answer that takes longer than this does not come any more.
const ANSWER: Duration = Duration::from_secs(10);
/// A device that has nothing more to ask is let go; the asking side stops using a connection a while before that.
const IDLE: Duration = Duration::from_secs(60);
const FRESH: Duration = Duration::from_secs(40);
/// How long the other device has to dial when it is the one that dials.
const COMING: Duration = Duration::from_secs(8);
/// A device may ask a moment before this one has read on the talk who it is.
const KNOWN: Duration = Duration::from_secs(2);
/// Connections kept to a device while nothing is asked.
const SPARE: usize = 3;

/// What of a song is asked for.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum What {
    Song,
    /// Its album's picture, a JPEG or a PNG.
    Art,
    /// The words that lie beside it (.lrc).
    Words,
}

impl What {
    pub fn name(self) -> &'static str {
        match self {
            Self::Song => "song",
            Self::Art => "art",
            Self::Words => "words",
        }
    }

    pub fn of(name: &str) -> Option<Self> {
        [Self::Song, Self::Art, Self::Words]
            .into_iter()
            .find(|w| w.name() == name)
    }
}

/// A song of this device's library, opened for another of the user's devices.
pub struct Lent {
    /// Its file name.
    pub name: String,
    pub file: File,
}

/// What this device lends: only what its own library has under that id. From threads of the link's own.
pub trait Lender: Send + Sync {
    /// The song file with the player's id "local:<id>"; None for what is no file on this device.
    fn lend(&self, id: &str) -> Option<Lent>;
    fn lend_art(&self, id: &str) -> Option<Vec<u8>>;
    fn lend_words(&self, id: &str) -> Option<String>;
}

/// A song file as the device that has it tells of it.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct About {
    pub name: String,
    pub size: i64,
    /// ms since 1970.
    pub modified: i64,
}

/// Why nothing came.
#[derive(Debug)]
pub enum Trouble {
    /// That device is not in reach.
    Away,
    /// It has no such song (any more).
    None,
    /// The connection broke.
    Broken(io::Error),
}

impl From<io::Error> for Trouble {
    fn from(e: io::Error) -> Self {
        Self::Broken(e)
    }
}

impl std::fmt::Display for Trouble {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            Self::Away => f.write_str("the device is not in reach"),
            Self::None => f.write_str("the device has no such song"),
            Self::Broken(e) => write!(f, "{e}"),
        }
    }
}

fn odd(why: &str) -> io::Error {
    io::Error::new(io::ErrorKind::InvalidData, why)
}

/// One connection, both sides known to be of the group once the first record opened.
struct Lane {
    stream: TcpStream,
    out: Counted,
    in_: Counted,
    used: Instant,
    number: u64,
}

impl Lane {
    fn say(&mut self, plain: &[u8]) -> io::Result<()> {
        let mut b = Vec::with_capacity(4 + plain.len() + TAG);
        b.extend_from_slice(&((plain.len() + TAG) as u32).to_be_bytes());
        b.extend_from_slice(plain);
        let nonce = self.out.nonce();
        let tag = self
            .out
            .key
            .seal_in_place_separate_tag(nonce, Aad::empty(), &mut b[4..])
            .map_err(|_| odd("not sealed"))?;
        b.extend_from_slice(tag.as_ref());
        self.stream.write_all(&b)
    }

    /// The next record, of at most `most` bytes.
    fn hear(&mut self, most: usize) -> io::Result<Vec<u8>> {
        let mut n = [0; 4];
        self.stream.read_exact(&mut n)?;
        let n = u32::from_be_bytes(n) as usize;
        if !(TAG..=most + TAG).contains(&n) {
            return Err(odd("a record of an odd length"));
        }
        let mut b = vec![0; n];
        self.stream.read_exact(&mut b)?;
        let nonce = self.in_.nonce();
        let len = self
            .in_
            .key
            .open_in_place(nonce, Aad::empty(), &mut b)
            .map_err(|_| odd("not of this group"))?
            .len();
        b.truncate(len);
        Ok(b)
    }
}

fn introduce(s: &mut TcpStream, first: &[u8], id: &str, random: &[u8; 32]) -> io::Result<()> {
    s.write_all(&[first, &[id.len() as u8], id.as_bytes(), random].concat())
}

fn introduced(s: &mut TcpStream) -> io::Result<(String, [u8; 32])> {
    let mut n = [0; 1];
    s.read_exact(&mut n)?;
    let mut id = vec![0; usize::from(n[0])];
    s.read_exact(&mut id)?;
    let id = String::from_utf8(id).ok().filter(|id| valid_id(id));
    let mut random = [0; 32];
    s.read_exact(&mut random)?;
    Ok((id.ok_or_else(|| odd("no device's id"))?, random))
}

/// Where a device is asked.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) enum Route {
    /// This device dials it.
    Dial(SocketAddr),
    /// It dials, when it is told to over the talk.
    Told,
}

struct Run {
    key: [u8; 32],
    group: String,
    /// The devices in reach that lend their songs.
    routes: HashMap<String, Route>,
}

/// A device that is to dial, and who waits for its connection.
type Coming = (String, mpsc::Sender<Box<Lane>>);
/// Asks a device over the talk to dial, with the word it is to say.
type Tell = Box<dyn Fn(&str, &str) + Send + Sync>;
/// Monotonic (ms).
type Clock = Box<dyn Fn() -> i64 + Send + Sync>;

pub(crate) struct Lanes {
    my_id: String,
    lender: Arc<dyn Lender>,
    clock: Clock,
    tell: Tell,
    run: Mutex<Option<Run>>,
    /// Who is in reach is others now, or the link is off.
    others: Condvar,
    idle: Mutex<HashMap<String, Vec<Lane>>>,
    /// Who waits for a device to dial: that device, by the word it was told.
    coming: Mutex<HashMap<String, Coming>>,
    /// Every open connection, to be shut with the link.
    open: Mutex<HashMap<u64, TcpStream>>,
    last: AtomicU64,
    /// When another device last had something of a song from here ; `i64::MIN`: never.
    lent_at: AtomicI64,
}

fn hold<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

impl Lanes {
    pub fn new(my_id: &str, lender: Arc<dyn Lender>, clock: Clock, tell: Tell) -> Self {
        Self {
            my_id: my_id.to_owned(),
            lender,
            clock,
            tell,
            run: Mutex::default(),
            others: Condvar::new(),
            idle: Mutex::default(),
            coming: Mutex::default(),
            open: Mutex::default(),
            last: AtomicU64::new(0),
            lent_at: AtomicI64::new(i64::MIN),
        }
    }

    // ---- with the link

    pub fn begin(&self, key: [u8; 32], group: &str) {
        *hold(&self.run) = Some(Run {
            key,
            group: group.to_owned(),
            routes: HashMap::new(),
        });
    }

    /// The link is off: every connection is shut, what waits for bytes gets none.
    pub fn end(&self) {
        *hold(&self.run) = None;
        self.others.notify_all();
        hold(&self.idle).clear();
        hold(&self.coming).clear();
        for (_, s) in hold(&self.open).drain() {
            let _ = s.shutdown(Shutdown::Both);
        }
    }

    pub fn reach(&self, routes: HashMap<String, Route>) {
        if let Some(r) = &mut *hold(&self.run) {
            r.routes = routes;
        }
        self.others.notify_all();
    }

    /// Whether `peer` is in reach, or will be in a moment.
    fn comes_in_reach(&self, peer: &str) -> bool {
        let not_yet = |r: &mut Option<Run>| r.as_ref().is_some_and(|r| !r.routes.contains_key(peer));
        let waited = self.others.wait_timeout_while(hold(&self.run), KNOWN, not_yet);
        let (run, _) = waited.unwrap_or_else(PoisonError::into_inner);
        run.as_ref().is_some_and(|r| r.routes.contains_key(peer))
    }

    pub fn is_there(&self, peer: &str) -> bool {
        hold(&self.run).as_ref().is_some_and(|r| r.routes.contains_key(peer))
    }

    pub fn lent_since(&self, at: i64) -> bool {
        self.lent_at.load(Acquire) >= at
    }

    // ---- a connection

    fn ways(&self, dialler: &str, answerer: &str, randoms: [&[u8; 32]; 2]) -> io::Result<[Counted; 2]> {
        let run = hold(&self.run);
        let r = run.as_ref().ok_or(io::ErrorKind::NotConnected)?;
        let salt = randoms.map(|r| &r[..]).concat();
        Ok(["there", "back"].map(|way| {
            let info = format!("siren-link-lane-v1|{}|{dialler}|{answerer}|{way}", r.group);
            Counted::new(&r.key, &info, &salt)
        }))
    }

    /// It is shut with the link from now on.
    fn lane(&self, stream: TcpStream, out: Counted, in_: Counted) -> io::Result<Lane> {
        let number = self.last.fetch_add(1, AcqRel);
        let copy = stream.try_clone()?;
        // (with the run held: one that ends now shuts this one too)
        let run = hold(&self.run);
        if run.is_none() {
            return Err(io::ErrorKind::NotConnected.into());
        }
        hold(&self.open).insert(number, copy);
        drop(run);
        Ok(Lane {
            stream,
            out,
            in_,
            used: Instant::now(),
            number,
        })
    }

    fn gone(&self, l: &Lane) {
        hold(&self.open).remove(&l.number);
        let _ = l.stream.shutdown(Shutdown::Both);
    }

    /// A new connection to `peer` at `to`, the first record on its way: `word`, or "" when this device is to ask.
    fn dial(&self, to: SocketAddr, peer: &str, word: &str) -> io::Result<Lane> {
        let mut s = crate::net::dial(to)?;
        s.set_read_timeout(Some(ANSWER))?;
        s.set_write_timeout(Some(ANSWER))?;
        let mine = random();
        introduce(&mut s, &MAGIC, &self.my_id, &mine)?;
        let (id, theirs) = introduced(&mut s)?;
        if id != peer {
            return Err(odd("another device answers there"));
        }
        let [there, back] = self.ways(&self.my_id, peer, [&mine, &theirs])?;
        let mut l = self.lane(s, there, back)?;
        l.say(Value::from(Object::new().put("w", word)).written().as_bytes())
            .inspect_err(|_| self.gone(&l))?;
        Ok(l)
    }

    /// Someone dialled and said [`MAGIC`]: asked by it from here on, or handed to who waits for it.
    pub fn answer(&self, mut s: TcpStream, guest: Guest) -> io::Result<()> {
        s.set_read_timeout(Some(ANSWER))?;
        s.set_write_timeout(Some(ANSWER))?;
        let (peer, theirs) = introduced(&mut s)?;
        if peer == self.my_id || !self.comes_in_reach(&peer) {
            return Err(odd("no device of the group"));
        }
        let mine = random();
        introduce(&mut s, &[], &self.my_id, &mine)?;
        let [there, back] = self.ways(&peer, &self.my_id, [&theirs, &mine])?;
        let mut l = self.lane(s, back, there)?;
        let word = l.hear(ASK_MAX).and_then(|b| read(&b)).map(|o| o.text("w"));
        // (it is of the group, or it goes)
        drop(guest);
        match word {
            Ok(w) if w.is_empty() => {
                self.serve(l);
                Ok(())
            }
            Ok(w) => {
                let who = hold(&self.coming).remove(&w).filter(|(p, _)| *p == peer);
                match who.map(|(_, who)| who.send(Box::new(l))) {
                    Some(Ok(())) => {}
                    // (nobody waits any more)
                    Some(Err(mpsc::SendError(l))) => self.gone(&l),
                    None => return Err(odd("nobody asked for it")),
                }
                Ok(())
            }
            Err(e) => {
                self.gone(&l);
                Err(e)
            }
        }
    }

    /// `peer` wants to ask this device, which is the one that dials.
    pub fn come(&self, peer: &str, word: &str) -> io::Result<()> {
        let Some(Route::Dial(to)) = self.route(peer) else {
            return Err(io::ErrorKind::NotConnected.into());
        };
        self.serve(self.dial(to, peer, word)?);
        Ok(())
    }

    fn route(&self, peer: &str) -> Option<Route> {
        hold(&self.run).as_ref()?.routes.get(peer).copied()
    }

    fn connect(&self, peer: &str) -> Result<Lane, Trouble> {
        match self.route(peer).ok_or(Trouble::Away)? {
            Route::Dial(to) => Ok(self.dial(to, peer, "")?),
            Route::Told => {
                let word = crate::hex(&random::<16>());
                let (tx, rx) = mpsc::channel();
                hold(&self.coming).insert(word.clone(), (peer.to_owned(), tx));
                (self.tell)(peer, &word);
                let l = rx.recv_timeout(COMING);
                hold(&self.coming).remove(&word);
                l.map(|l| *l)
                    .map_err(|_| io::Error::from(io::ErrorKind::TimedOut).into())
            }
        }
    }

    // ---- asking

    fn ask(&self, peer: &str, what: &[u8]) -> Result<Vec<u8>, Trouble> {
        let spare = || {
            let mut idle = hold(&self.idle);
            let l = idle.get_mut(peer)?;
            l.extract_if(.., |l| l.used.elapsed() > FRESH)
                .for_each(|l| self.gone(&l));
            l.pop()
        };
        let try_on = |mut l: Lane| {
            let mut one = || {
                l.say(what)?;
                l.hear(PIECE + 1)
            };
            match one() {
                Ok(b) => {
                    l.used = Instant::now();
                    self.keep(peer, l);
                    Ok(b)
                }
                Err(e) => {
                    self.gone(&l);
                    Err(e)
                }
            }
        };
        // (one that lay idle may have died without a word: a fresh one is tried then)
        if let Some(l) = spare()
            && let Ok(b) = try_on(l)
        {
            return answered(b);
        }
        answered(try_on(self.connect(peer)?)?)
    }

    fn keep(&self, peer: &str, l: Lane) {
        let mut idle = hold(&self.idle);
        let all = idle.entry(peer.to_owned()).or_default();
        if all.len() < SPARE && hold(&self.open).contains_key(&l.number) {
            all.push(l);
        } else {
            self.gone(&l);
        }
    }

    pub fn stat(&self, peer: &str, what: What, id: &str) -> Result<About, Trouble> {
        let q = Object::new().put("q", "stat").put("k", what.name()).put("id", id);
        let o = read(&self.ask(peer, Value::from(q).written().as_bytes())?)?;
        Ok(About {
            name: o.text("name"),
            size: o.long("size", 0),
            modified: o.long("at", 0),
        })
    }

    /// Bytes from `at` on into `buf`: how many, 0 at the end. At most [`PIECE`] at once.
    pub fn read(&self, peer: &str, what: What, id: &str, at: i64, buf: &mut [u8]) -> Result<usize, Trouble> {
        let most = buf.len().min(PIECE);
        let q = Object::new()
            .put("q", "read")
            .put("k", what.name())
            .put("id", id)
            .put("at", at)
            .put("n", most as i64);
        let b = self.ask(peer, Value::from(q).written().as_bytes())?;
        let n = b.len().min(most);
        buf[..n].copy_from_slice(&b[..n]);
        Ok(n)
    }

    // ---- answering

    fn serve(&self, mut l: Lane) {
        let _ = l.stream.set_read_timeout(Some(IDLE));
        let mut open: Option<Open> = None;
        while let Ok(q) = l.hear(ASK_MAX).and_then(|b| read(&b)) {
            self.lent_at.store((self.clock)(), Release);
            let said = match reply(&q, &mut open, &*self.lender) {
                Some(b) => l.say(&[&[YES], &b[..]].concat()),
                None => l.say(&[NO]),
            };
            if said.is_err() {
                break;
            }
        }
        self.gone(&l);
    }
}

const YES: u8 = 0;
const NO: u8 = 1;

fn read(b: &[u8]) -> io::Result<Value> {
    object(&String::from_utf8_lossy(b)).map_err(|_| odd("no question"))
}

fn answered(mut b: Vec<u8>) -> Result<Vec<u8>, Trouble> {
    match b.first() {
        Some(&YES) => {
            b.remove(0);
            Ok(b)
        }
        _ => Err(Trouble::None),
    }
}

/// What was asked for last, so that a song read piece by piece is looked up once.
struct Open {
    what: What,
    id: String,
    name: String,
    bytes: Bytes,
}

enum Bytes {
    File(File),
    Memory(Vec<u8>),
}

fn opened(what: What, id: &str, lender: &dyn Lender) -> Option<Open> {
    let (name, bytes) = match what {
        What::Song => lender.lend(id).map(|l| (l.name, Bytes::File(l.file)))?,
        What::Art => (String::new(), Bytes::Memory(lender.lend_art(id)?)),
        What::Words => (String::new(), Bytes::Memory(lender.lend_words(id)?.into_bytes())),
    };
    Some(Open {
        what,
        id: id.to_owned(),
        name,
        bytes,
    })
}

/// None: there is no such thing here, or it can't be read.
fn reply(q: &Value, open: &mut Option<Open>, lender: &dyn Lender) -> Option<Vec<u8>> {
    let (what, id) = (What::of(&q.text("k"))?, q.text("id"));
    if !open.as_ref().is_some_and(|o| o.what == what && o.id == id) {
        *open = opened(what, &id, lender);
    }
    let o = open.as_mut()?;
    match &*q.text("q") {
        "stat" => {
            let (size, modified) = match &o.bytes {
                Bytes::File(f) => {
                    let m = f.metadata().ok().filter(std::fs::Metadata::is_file)?;
                    let at = m.modified().ok()?.duration_since(std::time::UNIX_EPOCH);
                    (m.len() as i64, at.map_or(0, |d| d.as_millis() as i64))
                }
                Bytes::Memory(b) => (b.len() as i64, 0),
            };
            let o = Object::new()
                .put("name", &*o.name)
                .put("size", size)
                .put("at", modified);
            Some(Value::from(o).written().into_bytes())
        }
        "read" => {
            let at = u64::try_from(q.long("at", 0)).ok()?;
            let most = usize::try_from(q.long("n", 0)).ok()?.min(PIECE);
            match &mut o.bytes {
                Bytes::File(f) => {
                    let mut b = Vec::with_capacity(most);
                    f.seek(SeekFrom::Start(at)).ok()?;
                    f.take(most as u64).read_to_end(&mut b).ok()?;
                    Some(b)
                }
                Bytes::Memory(b) => {
                    let from = usize::try_from(at).ok()?.min(b.len());
                    Some(b[from..b.len().min(from + most)].to_vec())
                }
            }
        }
        _ => None,
    }
}
