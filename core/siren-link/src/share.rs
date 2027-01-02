//! What the user's Sirens keep the same: the shared playlists and the app's likes ([`playlists`]), each song's lyrics linked
//! by hand and its timing ([`lyrics`]), the music servers ([`servers`]), the covers the user gave ([`covers`], their files:
//! [`files`]), and where the user wants it how the app looks ([`looks`]). No server and no account: they put their things together whenever they see each other, so a device that was
//! away catches up the next time both are on.
//!
//!  - A device comes into reach: each tells the other a digest (`dig`: every document's name and hash) and sends back each
//!    document of its own that the other lacks or holds otherwise (`doc`).
//!  - A change here goes to every device in reach a moment later.
//!  - A document that comes is put together with this device's (the same in either order) and kept; when that is not what
//!    came, it goes back. Both end the same.
//!  - A document too long for one word (likes by the thousand) goes in pieces, one after another (`docp`), to the devices
//!    that say they can put them together; one of before gets the documents that fit, as it always did.
//!
//! A document's hash is of its text, which must be the same, sign by sign, on every version of the app: else two devices
//! would send it back and forth for ever.

use crate::wire::{DIG, DOC, DOC_PIECE, PART, Peer, WANT};
use crate::{Link, hex};
use ring::digest;
use siren_play::song::PhoneSong;
use siren_sync::playlists::{Done, Now, Playlists};
use siren_sync::sending::Sending;
use siren_sync::servers::Server;
use siren_text::json::{self, Object, Value};
use std::collections::{BTreeMap, HashMap, HashSet};
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::path::{Path, PathBuf};
use std::sync::mpsc::{Receiver, RecvTimeoutError, Sender, channel};
use std::sync::{Arc, Mutex, Weak};
use std::thread;
use std::time::{Duration, Instant};

mod covers;
mod files;
mod looks;
mod lyrics;
mod playlists;
mod servers;
mod state;

use state::{Came, Round};
pub use state::{NotSynced, ROOM, SyncTrouble, Syncing};

/// Changes one after another go together.
const SOON: Duration = Duration::from_secs(2);
/// A device that doesn't answer with a piece of a file by then is not waited for.
const PATIENCE: Duration = Duration::from_secs(10);
/// The same with a document it has otherwise: it reads and packs all of its own first.
const DOC_PATIENCE: Duration = Duration::from_secs(20);
/// Between two pieces of a file: the main threads of both devices carry them, beside what moves on the screen.
const PACE: Duration = Duration::from_millis(40);
/// Most characters of a packed document in one word: a frame of the link is at most 1 MiB.
pub const MAX_DOC: usize = 700_000;
/// Characters of a longer one in each word, and the most words it may come in.
const DOC_PART: usize = 256 * 1024;
const MOST_PARTS: usize = 128;
/// In a digest: this device takes documents in pieces.
const LONG: &str = "long";
/// In a digest: its device wants this one's too. (One of before sends what the other lacks, and no digest.)
const AGAIN: &str = "again";

/// A song's timing as the user set it: the shift (ms) and where the singing starts (-1 not marked).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Timing {
    pub shift: i64,
    pub start: i64,
}

/// The cover the user gave a song or an album: what and when, or (without `given`) when it was taken off.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Cover {
    pub at: i64,
    pub given: Option<GivenCover>,
    /// The addresses of the album's own picture, in whose place the lists show the cover.
    pub pictures: Vec<String>,
}

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct GivenCover {
    /// The video or the crop: the start of its files' SHA-1.
    pub id: String,
    /// The song or album, as the settings name it.
    pub label: String,
    /// The song's length; 0 an album.
    pub ms: i64,
    /// Of the files it is shown from.
    pub bytes: i64,
    /// None: a video.
    pub photo: Option<CoverPhoto>,
}

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct CoverPhoto {
    pub shape: String,
    /// The photo it was cropped from, to crop it again.
    pub src: String,
    pub crop: CoverCrop,
    /// Another crop for narrow screens.
    pub narrow: Option<CoverCrop>,
}

/// A crop's sides and the place of its square, in millionths of the photo.
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq)]
pub struct CoverCrop {
    pub left: i32,
    pub top: i32,
    pub right: i32,
    pub bottom: i32,
    pub square: i32,
}

/// One setting of how the app looks: when it was last set, and to what; without `value` it is as it was at first again.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct LookValue {
    pub at: i64,
    pub value: Option<String>,
}

/// A change to the shared playlists.
pub type Edit = Box<dyn FnOnce(&mut Playlists, &Now) -> Done + Send>;

/// The app around it. All from a thread of the share's own.
pub trait Home: Send + Sync {
    /// The wall clock (ms).
    fn now(&self) -> i64;
    /// A document's text packed (gzip, then Base64), and unpacked again: None when it is broken, or too long to be one.
    fn pack(&self, text: &str) -> String;
    fn unpack(&self, packed: &str) -> Option<String>;
    /// How far the exchange is, each time that is another.
    fn synced(&self, s: Syncing);
    /// Bytes free where the things are kept.
    fn room(&self) -> i64;

    /// The song files here; none while they are not read.
    fn files(&self) -> Vec<PhoneSong>;
    /// Makes `change` where every change to the shared playlists is made, before it returns.
    fn edit(&self, change: Edit);

    fn timing(&self, song: &str) -> Timing;
    fn set_timing(&self, song: &str, t: Timing);
    fn timed(&self) -> Vec<String>;
    /// The song's lyrics are linked otherwise now.
    fn relinked(&self, song: &str);

    fn servers(&self) -> Vec<Server>;
    /// When each was last changed on some device; one taken away as a negative time.
    fn server_stamps(&self) -> BTreeMap<String, i64>;
    fn put_server(&self, s: Server, at: i64);
    fn drop_server(&self, id: &str, at: i64);

    /// What has a cover of the user's, or had one, by a key that means the same on every device.
    fn covers(&self) -> Vec<String>;
    fn cover(&self, key: &str) -> Option<Cover>;
    /// `c` is what `key` has from now on, its files being here or not; false: there is no such song or album here.
    fn put_cover(&self, key: &str, c: Cover) -> bool;
    /// The files still missing, those to be fetched first in front.
    fn cover_files_wanted(&self) -> Vec<String>;
    /// Where a cover's file of that name is; None: not here.
    fn cover_file(&self, name: &str) -> Option<PathBuf>;
    /// A missing file came whole, at `at` until this returns.
    fn cover_file_came(&self, name: &str, at: &Path);

    /// The settings of how the app looks that were ever set; none while the user keeps those of this device for itself.
    fn looks(&self) -> Vec<String>;
    fn look(&self, key: &str) -> Option<LookValue>;
    /// `l` is what `key` is set to from now on; false: this app has no such setting, or takes none.
    fn put_look(&self, key: &str, l: LookValue) -> bool;
}

/// Where the things are kept.
pub struct Places {
    pub playlists: Arc<Mutex<Playlists>>,
    /// Which of them has a copy on Spotify.
    pub sending: Arc<Mutex<Sending>>,
    /// The folder of the lyrics linked by hand, and the file with when a link or a timing was changed.
    pub pins: PathBuf,
    pub stamps: PathBuf,
    /// The folder of what came so far of the covers' files; it may be emptied.
    pub parts: PathBuf,
}

/// One kind of thing. Each thing travels as one JSON document, named by the kind's prefix and something of the thing.
trait Kind: Send {
    fn prefix(&self) -> &'static str;
    fn name(&self, key: &str) -> String {
        format!("{}{key}", self.prefix())
    }
    /// The thing a document is about.
    fn key(&self, doc: &Value) -> Option<String>;
    /// What is here.
    fn all(&mut self) -> Vec<String>;
    /// What was changed here since this was last asked.
    fn changed(&mut self) -> Vec<String>;
    fn change(&mut self, key: &str);
    /// The thing as it is sent; None: nothing here. The same text for the same thing.
    fn here(&mut self, key: &str) -> Option<Value>;
    /// The same in either order, and again with its own result.
    fn merge(&self, a: &Value, b: &Value) -> Value;
    /// `doc` (put together) is the thing here now: [`Kind::here`] gives the same text. False: there is no place for it here.
    fn keep(&mut self, key: &str, doc: &Value) -> bool;
    /// Before the things are read.
    fn prepare(&mut self) {}
}

/// A word for another device: to whom, its kind and body.
pub type Word = (String, &'static str, Value);

/// The exchange itself: what is heard goes in, what is to be said comes out.
pub struct Exchange {
    home: Arc<dyn Home>,
    kinds: Vec<Box<dyn Kind>>,
    files: files::Files,
    /// The song files here were read, or are others now: see [`Thing::Songs`].
    songs_read: bool,
    /// The devices that take a document in pieces.
    long: HashSet<String>,
    /// What came so far of the document on its way from a device: they send one after another.
    coming: HashMap<String, Coming>,
    /// What each device said it has otherwise, the one that said so last at the end.
    rounds: Vec<Round>,
    /// The documents that ever came.
    arrived: u64,
    /// When this device last had the same as another, and which.
    same: (i64, String),
    /// See [`Syncing::joined`].
    joined: u32,
}

struct Coming {
    name: String,
    /// The hash of its text.
    hash: String,
    of: usize,
    next: usize,
    packed: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Thing {
    Server,
    Playlist,
    LyricsLink,
    LyricsTiming,
    Cover,
    /// A setting of how the app looks.
    Look,
    /// All song files here (no key): what other devices said of them is asked for once more.
    Songs,
}

impl Exchange {
    pub fn new(my_id: &str, places: Places, home: Arc<dyn Home>) -> Self {
        // (a server is known before the playlists with its songs)
        let kinds: Vec<Box<dyn Kind>> = vec![
            Box::new(servers::Servers::new(home.clone())),
            Box::new(playlists::Lists::new(
                my_id,
                places.playlists,
                places.sending,
                home.clone(),
            )),
            Box::new(lyrics::Lyrics::new(places.pins, places.stamps, home.clone())),
            Box::new(covers::Covers::new(home.clone())),
            Box::new(looks::Looks::new(home.clone())),
        ];
        Self {
            files: files::Files::new(places.parts, home.clone()),
            home,
            kinds,
            songs_read: false,
            long: HashSet::new(),
            coming: HashMap::new(),
            rounds: Vec::new(),
            arrived: 0,
            same: (0, String::new()),
            joined: 0,
        }
    }

    /// The user changed `key` here.
    pub fn changed(&mut self, what: Thing, key: &str) {
        let (kind, key) = match what {
            Thing::Server => (0, key.into()),
            Thing::Playlist => (1, key.into()),
            Thing::LyricsLink => (2, format!("{}{key}", lyrics::LINK)),
            Thing::LyricsTiming => (2, format!("{}{key}", lyrics::TIMING)),
            Thing::Cover => (3, key.into()),
            Thing::Look => (4, key.into()),
            Thing::Songs => {
                self.songs_read = true;
                return;
            }
        };
        self.kinds[kind].change(&key);
    }

    /// `peer` came into reach.
    pub fn met(&mut self, peer: &str) -> Vec<Word> {
        self.coming.remove(peer);
        let mut out = vec![self.digest(peer, false)];
        self.files.may_have(peer);
        out.extend(self.files.ask());
        out
    }

    fn digest(&mut self, peer: &str, again: bool) -> Word {
        let mut d = Object::new();
        for k in &mut self.kinds {
            k.prepare();
            for key in k.all() {
                if let Some(v) = k.here(&key) {
                    d = d.put(&k.name(&key), hash(&v.written()));
                }
            }
        }
        let body = Object::new().put("d", d).put(LONG, true).put_if(again, AGAIN, true);
        (peer.into(), DIG, body.into())
    }

    pub fn heard(&mut self, from: &str, name: &str, kind: &str, body: &Value) -> Vec<Word> {
        match kind {
            DIG => {
                if body.bool(LONG, false) {
                    self.long.insert(from.into());
                } else {
                    self.long.remove(from);
                }
                let mut out = Vec::new();
                if body.bool(AGAIN, false) {
                    out.push(self.digest(from, false));
                }
                if let Some(d) = body.child("d") {
                    out.extend(self.compared(from, name, d));
                }
                out
            }
            DOC => {
                self.says_more(from, name);
                self.doc_came(from, &body.text("n"), &body.text("z"))
            }
            DOC_PIECE => match self.piece_came(from, body) {
                Some(whole) => self.doc_came(from, &whole.name, &whole.packed),
                None => {
                    self.arrived += 1;
                    Vec::new()
                }
            },
            WANT => vec![self.files.wanted(from, body)],
            PART => {
                self.files.came(from, body);
                self.files.ask().into_iter().collect()
            }
            _ => Vec::new(),
        }
    }

    fn doc_came(&mut self, from: &str, name: &str, packed: &str) -> Vec<Word> {
        let mut out = self.came(from, name, packed);
        self.files.may_have(from);
        out.extend(self.files.ask());
        out
    }

    /// The document `body` is the last piece of. A piece out of its turn ends what came before it: the next digest brings the
    /// document again.
    fn piece_came(&mut self, from: &str, body: &Value) -> Option<Coming> {
        let number = |name| usize::try_from(body.long(name, -1)).ok();
        let before = self.coming.remove(from);
        let (at, of) = (number("i")?, number("of")?);
        let (name, hash) = (body.text("n"), body.text("h"));
        let mut c = if at == 0 {
            Coming {
                name,
                hash,
                of,
                next: 0,
                packed: String::new(),
            }
        } else {
            before.filter(|c| (&c.name, &c.hash, c.of, c.next) == (&name, &hash, of, at))?
        };
        if at >= of || of > MOST_PARTS {
            return None;
        }
        c.packed.push_str(&body.text("z"));
        c.next += 1;
        if c.next == of {
            return Some(c);
        }
        self.coming.insert(from.into(), c);
        None
    }

    /// The number of the piece of a file waited for: when it stays the same for long, [`Exchange::late`].
    pub fn waited(&self) -> Option<u64> {
        self.files.waited()
    }

    pub fn late(&mut self) -> Vec<Word> {
        self.files.late();
        self.files.ask().into_iter().collect()
    }

    fn compared(&mut self, from: &str, device: &str, theirs: &Value) -> Vec<Word> {
        let mut out = Vec::new();
        let mut mine = HashMap::new();
        let long = self.long.contains(from);
        for k in &mut self.kinds {
            k.prepare();
            for key in k.all() {
                let Some(text) = k.here(&key).map(|v| v.written()) else {
                    continue;
                };
                let (name, hash) = (k.name(&key), hash(&text));
                if theirs.text(&name) != hash {
                    out.extend(words(&*self.home, from, &name, &text, long));
                }
                mine.insert(name, hash);
            }
        }
        self.round(from, device, theirs, &mine);
        out
    }

    fn came(&mut self, from: &str, name: &str, packed: &str) -> Vec<Word> {
        let Some(k) = self.kinds.iter_mut().find(|k| name.starts_with(k.prefix())) else {
            return Vec::new();
        };
        let theirs = self.home.unpack(packed).and_then(|t| json::object(&t).ok());
        let Some((theirs, key)) = theirs.and_then(|t| {
            let key = k.key(&t).filter(|key| k.name(key) == name)?;
            Some((t, key))
        }) else {
            self.arrived(from, name, Came::Unreadable);
            return Vec::new();
        };
        let mine = k.here(&key);
        let both = match &mine {
            Some(m) => k.merge(m, &theirs),
            None => theirs.clone(),
        };
        let (text, sent) = (both.written(), theirs.written());
        let was = mine.map(|m| m.written());
        if was.as_ref() != Some(&text) {
            // (half a file is worse than none: it is asked for again by the next digest)
            if self.home.room() < ROOM {
                self.arrived(from, name, Came::NoRoom);
                return Vec::new();
            }
            let kept = k.keep(&key, &both);
            if kept && k.prefix() == playlists::PREFIX && was.is_some() && text != sent {
                self.joined += 1;
            }
        }
        self.arrived(from, name, Came::Well);
        if text == sent {
            return Vec::new();
        }
        words(&*self.home, from, name, &text, self.long.contains(from))
    }

    /// What was changed here goes to `peers`. (A device out of reach gets it by the digest.)
    pub fn push(&mut self, peers: &[String]) -> Vec<Word> {
        let mut out = Vec::new();
        if std::mem::take(&mut self.songs_read) {
            // (the rows of a playlist find their files with nobody in reach too)
            self.kinds.iter_mut().for_each(|k| k.prepare());
            out.extend(peers.iter().map(|p| self.digest(p, false)));
        }
        for k in &mut self.kinds {
            for key in k.changed() {
                if peers.is_empty() {
                    continue;
                }
                let Some(text) = k.here(&key).map(|v| v.written()) else {
                    continue;
                };
                for p in peers {
                    let long = self.long.contains(p);
                    out.extend(words(&*self.home, p, &k.name(&key), &text, long));
                }
            }
        }
        out
    }
}

/// The document as it goes to `to`: in one word, or in pieces where that is too short and `to` takes them.
fn words(home: &dyn Home, to: &str, name: &str, text: &str, long: bool) -> Vec<Word> {
    let packed = home.pack(text);
    if packed.len() <= MAX_DOC {
        let body = Object::new().put("n", name).put("z", &*packed);
        return vec![(to.into(), DOC, body.into())];
    }
    let mut parts = Vec::new();
    let mut rest = &*packed;
    while long && !rest.is_empty() {
        let mut end = rest.len().min(DOC_PART);
        while !rest.is_char_boundary(end) {
            end -= 1;
        }
        let (part, after) = rest.split_at(end);
        parts.push(part);
        rest = after;
    }
    if parts.len() > MOST_PARTS {
        return Vec::new();
    }
    let hash = hash(text);
    let of = parts.len() as i64;
    let word = |(i, part): (usize, &&str)| {
        let body = Object::new().put("n", name).put("h", &*hash).put("i", i as i64);
        (to.into(), DOC_PIECE, body.put("of", of).put("z", *part).into())
    };
    parts.iter().enumerate().map(word).collect()
}

fn hash(text: &str) -> String {
    hex(digest::digest(&digest::SHA1_FOR_LEGACY_USE_ONLY, text.as_bytes()).as_ref())
}

/// The player's id of a song: a source and its id there.
fn is_song(id: &str) -> bool {
    id.split_once(':')
        .is_some_and(|(source, id)| ["spotify", "ytm", "local"].contains(&source) && !id.is_empty())
}

/// The exchange over the link, on a thread of its own that ends with this.
pub struct Share(Sender<Job>);

enum Job {
    Changed(Thing, String),
    Met(String),
    Gone(String),
    Again,
    Seen,
    Heard {
        id: String,
        name: String,
        kind: String,
        body: Value,
    },
}

impl Share {
    pub fn start(mut x: Exchange, link: Weak<Link>) -> Self {
        let (tell, jobs) = channel();
        thread::Builder::new()
            .name("siren-link-sync".into())
            .spawn(move || run(&mut x, &jobs, &link))
            .expect("a thread");
        Self(tell)
    }

    fn tell(&self, j: Job) {
        let _ = self.0.send(j);
    }

    pub fn changed(&self, what: Thing, key: String) {
        self.tell(Job::Changed(what, key));
    }
    pub fn met(&self, peer: &str) {
        self.tell(Job::Met(peer.into()));
    }
    pub fn gone(&self, peer: &str) {
        self.tell(Job::Gone(peer.into()));
    }
    /// The user wants everything looked through once more.
    pub fn again(&self) {
        self.tell(Job::Again);
    }
    pub fn seen(&self) {
        self.tell(Job::Seen);
    }
    pub fn heard(&self, from: Peer, kind: &str, body: Value) {
        self.tell(Job::Heard {
            id: from.id,
            name: from.name,
            kind: kind.into(),
            body,
        });
    }
}

/// One thing the app could not do (a full disk, a server's settings) ends that word, not the exchange.
fn safe(f: impl FnOnce() -> Vec<Word>) -> Vec<Word> {
    catch_unwind(AssertUnwindSafe(f)).unwrap_or_default()
}

fn in_reach(l: &Link) -> Vec<String> {
    l.now().peers.into_iter().map(|p| p.id).collect()
}

fn run(x: &mut Exchange, jobs: &Receiver<Job>, link: &Weak<Link>) {
    let mut push_at: Option<Instant> = None;
    // (the piece of a file waited for, and until when)
    let mut wait: Option<(u64, Instant)> = None;
    let mut next_piece: Option<(Instant, Word)> = None;
    // (and the same of a document)
    let mut owed: Option<(u64, Instant)> = None;
    let mut told = Syncing::default();
    loop {
        let times = [
            push_at,
            wait.map(|w| w.1),
            next_piece.as_ref().map(|n| n.0),
            owed.map(|w| w.1),
        ];
        let job = match times.into_iter().flatten().min() {
            Some(t) => jobs.recv_timeout(t.saturating_duration_since(Instant::now())),
            None => jobs.recv().map_err(RecvTimeoutError::from),
        };
        let now = Instant::now();
        let mut words = match job {
            Ok(Job::Changed(what, key)) => {
                push_at = Some(now + SOON);
                safe(|| {
                    x.changed(what, &key);
                    Vec::new()
                })
            }
            Ok(Job::Met(peer)) => safe(|| x.met(&peer)),
            Ok(Job::Gone(peer)) => {
                x.gone(&peer);
                Vec::new()
            }
            Ok(Job::Again) => {
                let Some(peers) = link.upgrade().map(|l| in_reach(&l)) else {
                    return;
                };
                safe(|| x.again(&peers))
            }
            Ok(Job::Seen) => {
                x.seen();
                Vec::new()
            }
            Ok(Job::Heard { id, name, kind, body }) => safe(|| x.heard(&id, &name, &kind, &body)),
            Err(RecvTimeoutError::Timeout) => Vec::new(),
            Err(RecvTimeoutError::Disconnected) => return,
        };
        let Some(l) = link.upgrade() else { return };
        if push_at.take_if(|t| *t <= now).is_some() {
            words.extend(safe(|| x.push(&in_reach(&l))));
        }
        if wait.take_if(|w| w.1 <= now).is_some() {
            words.extend(safe(|| x.late()));
        }
        let piece = x.waited();
        if piece != wait.map(|w| w.0) {
            wait = piece.map(|n| (n, now + PATIENCE));
        }
        if owed.take_if(|w| w.1 <= now).is_some() {
            words.extend(safe(|| x.silent()));
        }
        let doc = x.awaited();
        if doc.is_none() || doc != owed.map(|w| w.0) {
            owed = doc.map(|n| (n, now + DOC_PATIENCE));
        }
        let state = x.state();
        if state != told {
            told = state.clone();
            safe(|| {
                x.home.synced(state);
                Vec::new()
            });
        }
        if let Some((_, (to, kind, body))) = next_piece.take_if(|n| n.0 <= now) {
            l.post_sync(to, kind, body);
        }
        for word in words {
            if word.1 == WANT {
                next_piece = Some((now + PACE, word));
            } else {
                l.post_sync(word.0, word.1, word.2);
            }
        }
    }
}
