//! What the user's Sirens keep the same: the shared playlists and the app's likes ([`playlists`]), each song's lyrics linked
//! by hand and its timing ([`lyrics`]), the music servers ([`servers`]). No server and no account: they put their things
//! together whenever they see each other, so a device that was away catches up the next time both are on.
//!
//!  - A device comes into reach: each tells the other a digest (`dig`: every document's name and hash) and sends back each
//!    document of its own that the other lacks or holds otherwise (`doc`).
//!  - A change here goes to every device in reach a moment later.
//!  - A document that comes is put together with this device's (the same in either order) and kept; when that is not what
//!    came, it goes back. Both end the same.
//!
//! A document's hash is of its text, which must be the same, sign by sign, on every version of the app: else two devices
//! would send it back and forth for ever.

use crate::wire::{DIG, DOC, Peer};
use crate::{Link, hex};
use ring::digest;
use siren_play::song::PhoneSong;
use siren_sync::playlists::{Done, Now, Playlists};
use siren_sync::sending::Sending;
use siren_sync::servers::Server;
use siren_text::json::{self, Object, Value};
use std::collections::BTreeMap;
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::path::PathBuf;
use std::sync::mpsc::{Receiver, RecvTimeoutError, Sender, channel};
use std::sync::{Arc, Mutex, Weak};
use std::thread;
use std::time::{Duration, Instant};

mod lyrics;
mod playlists;
mod servers;

/// Changes one after another go together.
const SOON: Duration = Duration::from_secs(2);
/// Most characters of one packed document: a frame of the link is at most 1 MiB.
pub const MAX_DOC: usize = 700_000;

/// A song's timing as the user set it: the shift (ms) and where the singing starts (-1 not marked).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Timing {
    pub shift: i64,
    pub start: i64,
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
    /// Something new came from `device`.
    fn came(&self, device: &str);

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
}

/// Where the things are kept.
pub struct Places {
    pub playlists: Arc<Mutex<Playlists>>,
    /// Which of them has a copy on Spotify.
    pub sending: Arc<Mutex<Sending>>,
    /// The folder of the lyrics linked by hand, and the file with when a link or a timing was changed.
    pub pins: PathBuf,
    pub stamps: PathBuf,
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
    /// `doc` (put together) is the thing here now: [`Kind::here`] gives the same text.
    fn keep(&mut self, key: &str, doc: &Value);
    /// Before the things are read.
    fn prepare(&mut self) {}
}

/// A word for another device: to whom, its kind and body.
pub type Word = (String, &'static str, Value);

/// The exchange itself: what is heard goes in, what is to be said comes out.
pub struct Exchange {
    home: Arc<dyn Home>,
    kinds: Vec<Box<dyn Kind>>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Thing {
    Server,
    Playlist,
    LyricsLink,
    LyricsTiming,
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
        ];
        Self { home, kinds }
    }

    /// The user changed `key` here.
    pub fn changed(&mut self, what: Thing, key: &str) {
        let (kind, key) = match what {
            Thing::Server => (0, key.into()),
            Thing::Playlist => (1, key.into()),
            Thing::LyricsLink => (2, format!("{}{key}", lyrics::LINK)),
            Thing::LyricsTiming => (2, format!("{}{key}", lyrics::TIMING)),
        };
        self.kinds[kind].change(&key);
    }

    /// `peer` came into reach.
    pub fn met(&mut self, peer: &str) -> Vec<Word> {
        let mut d = Object::new();
        for k in &mut self.kinds {
            k.prepare();
            for key in k.all() {
                if let Some(v) = k.here(&key) {
                    d = d.put(&k.name(&key), hash(&v.written()));
                }
            }
        }
        vec![(peer.into(), DIG, Object::new().put("d", d).into())]
    }

    pub fn heard(&mut self, from: &str, name: &str, kind: &str, body: &Value) -> Vec<Word> {
        match kind {
            DIG => body.child("d").map(|d| self.compared(from, d)).unwrap_or_default(),
            DOC => self.came(from, name, body).into_iter().collect(),
            _ => Vec::new(),
        }
    }

    fn compared(&mut self, from: &str, theirs: &Value) -> Vec<Word> {
        let mut out = Vec::new();
        for k in &mut self.kinds {
            k.prepare();
            for key in k.all() {
                let Some(text) = k.here(&key).map(|v| v.written()) else {
                    continue;
                };
                let name = k.name(&key);
                if theirs.text(&name) != hash(&text) {
                    out.extend(word(&*self.home, from, &name, &text));
                }
            }
        }
        out
    }

    fn came(&mut self, from: &str, device: &str, body: &Value) -> Option<Word> {
        let name = body.text("n");
        let k = self.kinds.iter_mut().find(|k| name.starts_with(k.prefix()))?;
        let theirs = json::object(&self.home.unpack(&body.text("z"))?).ok()?;
        let key = k.key(&theirs).filter(|key| k.name(key) == name)?;
        let mine = k.here(&key);
        let both = match &mine {
            Some(m) => k.merge(m, &theirs),
            None => theirs.clone(),
        };
        let text = both.written();
        if mine.is_none_or(|m| m.written() != text) {
            k.keep(&key, &both);
            self.home.came(device);
        }
        if text == theirs.written() {
            return None;
        }
        word(&*self.home, from, &name, &text)
    }

    /// What was changed here goes to `peers`. (A device out of reach gets it by the digest.)
    pub fn push(&mut self, peers: &[String]) -> Vec<Word> {
        let mut out = Vec::new();
        for k in &mut self.kinds {
            for key in k.changed() {
                if peers.is_empty() {
                    continue;
                }
                let Some(text) = k.here(&key).map(|v| v.written()) else {
                    continue;
                };
                for p in peers {
                    out.extend(word(&*self.home, p, &k.name(&key), &text));
                }
            }
        }
        out
    }
}

fn word(home: &dyn Home, to: &str, name: &str, text: &str) -> Option<Word> {
    let packed = home.pack(text);
    let body = Object::new().put("n", name).put("z", &*packed);
    (packed.len() <= MAX_DOC).then(|| (to.into(), DOC, body.into()))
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

fn run(x: &mut Exchange, jobs: &Receiver<Job>, link: &Weak<Link>) {
    let mut push_at: Option<Instant> = None;
    loop {
        let job = match push_at {
            Some(t) => jobs.recv_timeout(t.saturating_duration_since(Instant::now())),
            None => jobs.recv().map_err(RecvTimeoutError::from),
        };
        let words = match job {
            Ok(Job::Changed(what, key)) => {
                safe(|| {
                    x.changed(what, &key);
                    Vec::new()
                });
                push_at = Some(Instant::now() + SOON);
                continue;
            }
            Ok(Job::Met(peer)) => safe(|| x.met(&peer)),
            Ok(Job::Heard { id, name, kind, body }) => safe(|| x.heard(&id, &name, &kind, &body)),
            Err(RecvTimeoutError::Timeout) => {
                push_at = None;
                let Some(l) = link.upgrade() else { return };
                let peers: Vec<String> = l.now().peers.into_iter().map(|p| p.id).collect();
                safe(|| x.push(&peers))
            }
            Err(RecvTimeoutError::Disconnected) => return,
        };
        if words.is_empty() {
            continue;
        }
        let Some(l) = link.upgrade() else { return };
        for (to, kind, body) in words {
            l.post_sync(to, kind, body);
        }
    }
}
