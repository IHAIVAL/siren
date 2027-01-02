//! The user's music servers inside the phone's own music (docs/NETWORK_SOURCES_PLAN.md): their kept scans become songs of the
//! phone's library, scans run one at a time on a thread of their own, the player reads a song through [`Music::song`], an
//! album's picture is fetched the first time it is shown ([`Music::make_art`]).
//!
//! Kept on the phone, per server: `net/<id>/index.json` (the scan) and `netart/<id>/` (album pictures). Nothing is written to
//! a server. No lock is held while a job is handed out or the app is told something it may answer with a question.

use super::cache::{Cache, Want};
use super::check::{self, Tried};
use super::dav::Dav;
use super::fs::{Asked, Entry, Failure, Folder, Kind, OldText, decode, read_all};
use super::ftp::Ftp;
use super::keep::{self, Keep, News, Staying};
use super::names;
use super::range::{self, PICTURE_BUDGET, Range, TAG_BUDGET, Way};
use super::reach::Reach;
use super::scan::{Scanner, Tags};
use super::songs::{self, Naming, Picture};
use super::{Job, Runner, Teller, locked};
use siren_play::song::PhoneSong;
use siren_sync::after;
use siren_sync::servers::{File, Index, Server};
use siren_text::is_blank;
use std::collections::{BTreeSet, HashMap, HashSet};
use std::fs;
use std::io::{Read, Seek, SeekFrom};
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, AtomicU32, Ordering::*};
use std::sync::{Arc, Mutex, Weak, mpsc};
use std::time::{Duration, Instant};

const DAY_MS: i64 = 24 * 3600 * 1000;
/// Songs whose tags were read are shown this often at the most.
const SHOW: Duration = Duration::from_secs(3);
/// A file of words bigger than this is none; a picture bigger than this is not fetched.
const WORDS_MAX: i64 = 512 * 1024;
const PICTURE_MAX: i64 = 24 << 20;
const PROBE: Duration = Duration::from_millis(1500);

/// The threads the work is done on: each does its jobs one after another, but [`Lane::Fetch`] has three.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub enum Lane {
    /// Scans.
    Scan,
    /// The player's ranges (the one playing and the ones ahead).
    Fetch,
    /// Copies the playing songs whole.
    Cache,
    /// Copies the songs that are to stay.
    Keep,
    /// Asks which servers are there.
    Reach,
}

/// A server's scan as the app shows it: `scanning` while it runs; `found` files listed, `tagged` of them read; `error`: the
/// last scan's failure ([`Kind::word`]), None when it went well; `scanned` when it last ended (ms).
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Status {
    pub scanning: bool,
    pub found: u32,
    pub tagged: u32,
    pub error: Option<String>,
    pub scanned: i64,
}

/// What the app does for the servers: it keeps them and their passwords, reads tags and pictures with the phone's readers,
/// and is told what is new.
pub trait Shell: OldText {
    fn servers(&self) -> Vec<Server>;
    /// Adds or replaces it; `password` None keeps the one kept, "" removes it. False: it could not be kept safely.
    fn save(&self, s: &Server, password: Option<&str>) -> bool;
    /// It goes with its password.
    fn remove(&self, id: &str);
    fn password(&self, id: &str) -> Option<String>;
    /// Whether its password was never typed on this device.
    fn needs_password(&self, id: &str) -> bool;
    fn need_password(&self, id: &str, need: bool);
    fn stamp(&self, id: &str, at: i64);
    /// When it was last changed or taken away, on whichever device (0: nothing is known of it).
    fn stamp_of(&self, id: &str) -> i64;

    fn run(&self, lane: Lane, job: Job);
    fn now(&self) -> i64;
    /// Bytes the phone has free where `dir` is.
    fn free(&self, dir: &Path) -> i64;
    /// How large the play cache may be (bytes; 0: off).
    fn cache_limit(&self) -> i64;
    /// "모바일 데이터에서도 재생".
    fn mobile(&self) -> bool;
    /// The words for an artist nobody knows, and whether the discs of an album are one album.
    fn naming(&self) -> (String, bool);

    /// The way to a server the core has none of its own for (SMB); None: the core's.
    fn open(&self, s: &Server, password: Option<&str>) -> Option<Asked<Arc<dyn Folder>>>;
    /// Whether anything answers there; None: the core asks.
    fn probe(&self, host: &str, port: i32) -> Option<bool>;
    /// A file's tags; None: the phone's reader failed on it.
    fn tags(&self, song: SongBytes, entry: &Entry) -> Option<Tags>;
    /// The picture inside a song.
    fn picture(&self, song: SongBytes, path: &str) -> Option<Vec<u8>>;
    /// Makes an album's picture out of these bytes; false when they are none.
    fn save_picture(&self, bytes: Vec<u8>, to: &Path) -> bool;

    /// Every server's songs.
    fn songs(&self, l: Vec<PhoneSong>);
    /// None: the server is gone.
    fn status(&self, id: &str, s: Option<Status>);
    /// The servers that can't be had.
    fn down(&self, l: Vec<String>);
    /// A song came into the play cache or left it.
    fn cache_changed(&self);
    /// All songs wanted to stay, and those here.
    fn kept(&self, wanted: Vec<String>, here: Vec<String>);
    fn kept_one(&self, net: &str);
    fn staying(&self, s: Staying);
    /// A server was added, changed or taken away on this device (for the user's other Sirens).
    fn changed(&self, id: &str);
    /// The kept scans show.
    fn ready(&self);
}

/// The user's other devices that lend their songs ("link.<device>.<id there>"). A device's folder has the files `song/<id>`,
/// `art/<id>` (its album's picture) and `words/<id>`, and can't be listed.
pub trait Others: Send + Sync {
    fn is_there(&self, device: &str) -> bool;
    fn folder(&self, device: &str) -> Arc<dyn Folder>;
}

/// Where the pictures of other devices' songs stand, as a server's do under its id.
const OTHER_ART: &str = "link";
/// Most of them kept.
const OTHER_ART_MAX: usize = 300;
/// Other devices' songs copied after the playing one and the next: they go on when that device leaves.
const OTHERS_AHEAD: usize = 10;

/// A song's bytes: a file on the phone, or ranges asked of its server.
pub struct SongBytes(Bytes);

enum Bytes {
    Here(Mutex<fs::File>, i64),
    There(Arc<Range>),
}

impl SongBytes {
    fn here(f: fs::File) -> Option<SongBytes> {
        let len = f.metadata().ok()?.len() as i64;
        Some(SongBytes(Bytes::Here(Mutex::new(f), len)))
    }

    /// Whether it is read from the phone.
    pub fn is_here(&self) -> bool {
        matches!(self.0, Bytes::Here(..))
    }

    pub fn len(&self) -> i64 {
        match &self.0 {
            Bytes::Here(_, len) => *len,
            Bytes::There(r) => r.size(),
        }
    }

    pub fn is_empty(&self) -> bool {
        self.len() <= 0
    }

    /// Bytes from `pos` on: how many, 0 at the end.
    pub fn read(&self, pos: i64, b: &mut [u8]) -> Asked<usize> {
        match &self.0 {
            Bytes::Here(f, _) => {
                let mut f = locked(f);
                f.seek(SeekFrom::Start(pos.max(0) as u64))?;
                Ok(f.read(b)?)
            }
            Bytes::There(r) => r.read(pos, b),
        }
    }

    pub fn close(&self) {
        if let Bytes::There(r) = &self.0 {
            r.close();
        }
    }
}

impl Drop for SongBytes {
    fn drop(&mut self) {
        self.close();
    }
}

/// A scan with its files by their keys.
#[derive(Default)]
struct Scan {
    index: Index,
    by_key: HashMap<String, usize>,
}

impl Scan {
    fn new(index: Index) -> Arc<Scan> {
        let by_key = index
            .files
            .iter()
            .enumerate()
            .map(|(i, f)| (f.key.clone(), i))
            .collect();
        Arc::new(Scan { index, by_key })
    }

    fn file(&self, key: &str) -> Option<&File> {
        self.by_key.get(key).map(|i| &self.index.files[*i])
    }
}

fn tagged(i: &Index) -> u32 {
    i.files.iter().filter(|f| f.tagged).count() as u32
}

pub struct Music {
    me: Weak<Music>,
    shell: Arc<dyn Shell>,
    files: PathBuf,
    cache: Arc<Cache>,
    keep: Arc<Keep>,
    reach: Arc<Reach>,
    fetch: Runner,
    /// On Wi-Fi, a cable or a VPN (not mobile data alone): only then are songs copied to the phone.
    at_home: AtomicBool,
    network: Mutex<Option<String>>,
    status: Mutex<HashMap<String, Status>>,
    telling: Teller,
    scans: Mutex<HashMap<String, Arc<Scan>>>,
    pictures: Mutex<HashMap<String, Picture>>,
    /// The album of each song ("<server>.<key>").
    albums: Mutex<HashMap<String, String>>,
    open: Mutex<HashMap<String, Arc<dyn Folder>>>,
    /// Held while a server is kept or taken away together with its time: one taken away while it was still coming from
    /// another device had its time written over by that one's, so nobody heard that it was gone.
    keeping: Mutex<()>,
    /// Raised when a server is changed or taken away: its running scan stops.
    turns: Mutex<HashMap<String, u32>>,
    /// Servers that turned the account away and were not signed in to since.
    denied: Mutex<HashSet<String>>,
    /// Albums with no picture to be had (not asked again until the next scan).
    no_art: Mutex<HashSet<String>>,
    user_scans: AtomicU32,
    others: Mutex<Option<Arc<dyn Others>>>,
    /// Other devices' songs as they told of them.
    lent: Mutex<HashMap<String, File>>,
    /// The song whose picture an other device's album shows, by the picture's name.
    lent_art: Mutex<HashMap<String, String>>,
    /// Raised with every [`Music::playing`].
    playing: AtomicU32,
}

fn on_a_thread(f: impl FnOnce() + Send + 'static) {
    let _ = std::thread::Builder::new().name("siren-net-close".into()).spawn(f);
}

fn same_place(a: &Server, b: &Server) -> bool {
    a.kind == b.kind && a.host == b.host && a.share == b.share
}

impl Music {
    /// `files`: the app's own folder; `caches`: the one the phone may empty.
    pub fn new(shell: Arc<dyn Shell>, files: &Path, caches: &Path) -> Arc<Music> {
        Arc::new_cyclic(|me: &Weak<Music>| {
            let lane = |lane: Lane| -> Runner {
                let shell = shell.clone();
                Arc::new(move |job| shell.run(lane, job))
            };
            let sh = || shell.clone();
            let (cache_dir, keep_dir) = (caches.join("netcache"), files.join("netkeep"));
            let (a, b, c, d) = (sh(), sh(), sh(), sh());
            let dir = cache_dir.clone();
            let cache = Arc::new(Cache {
                dir: cache_dir,
                limit: Box::new(move || a.cache_limit()),
                run: lane(Lane::Cache),
                clock: Box::new(move || b.now()),
                free: Box::new(move || c.free(&dir)),
                pause: range::sleep(),
                tell: Box::new(move || d.cache_changed()),
                state: Mutex::default(),
            });
            let (a, b, c) = (sh(), sh(), sh());
            let reach = Arc::new(Reach {
                run: lane(Lane::Reach),
                probe: Box::new(move |host, port| {
                    let there = || u16::try_from(port).is_ok_and(|p| siren_net::server::answers(host, p, PROBE));
                    a.probe(host, port).unwrap_or_else(there)
                }),
                clock: Box::new(move || b.now()),
                tell: Box::new(move |down: &BTreeSet<String>| c.down(down.iter().cloned().collect())),
                telling: Teller::default(),
                state: Mutex::default(),
            });
            let (a, b, dir) = (sh(), sh(), keep_dir.clone());
            let (from, there, saved) = (cache.clone(), me.clone(), me.clone());
            let keep = Arc::new(Keep {
                state: Mutex::new(keep::State::load(&keep_dir)),
                dir: keep_dir,
                run: lane(Lane::Keep),
                fs: Box::new(move |id| {
                    let me = there.upgrade()?;
                    let there = me.at_home.load(SeqCst) && !me.reach.is_down(id);
                    there.then(|| me.server(id))?.and_then(|s| me.folder_or_none(&s))
                }),
                from_cache: Box::new(move |net, f, to| from.hand_over(net, f, to)),
                saved: Box::new(move |net| {
                    if let Some(me) = saved.upgrade() {
                        me.saved_with(net);
                    }
                }),
                free: Box::new(move || a.free(&dir)),
                pause: range::sleep(),
                tell: Box::new(move |news, now| {
                    match news {
                        Some(News::All { wanted, here }) => b.kept(wanted, here),
                        Some(News::Here(net)) => b.kept_one(&net),
                        None => {}
                    }
                    b.staying(now);
                }),
                telling: Teller::default(),
            });
            Music {
                me: me.clone(),
                files: files.into(),
                cache,
                keep,
                reach,
                fetch: lane(Lane::Fetch),
                shell,
                at_home: AtomicBool::new(true),
                network: Mutex::default(),
                status: Mutex::default(),
                telling: Teller::default(),
                scans: Mutex::default(),
                pictures: Mutex::default(),
                albums: Mutex::default(),
                open: Mutex::default(),
                turns: Mutex::default(),
                denied: Mutex::default(),
                no_art: Mutex::default(),
                keeping: Mutex::default(),
                user_scans: AtomicU32::new(0),
                others: Mutex::default(),
                lent: Mutex::default(),
                lent_art: Mutex::default(),
                playing: AtomicU32::new(0),
            }
        })
    }

    fn me(&self) -> Arc<Music> {
        self.me.upgrade().expect("asked through its own Arc")
    }

    fn on_scan(&self, f: impl FnOnce(&Music) + Send + 'static) {
        let me = self.me();
        self.shell.run(Lane::Scan, Box::new(move || f(&me)));
    }

    fn dir(&self, id: &str) -> PathBuf {
        self.files.join("net").join(id)
    }

    fn index_file(&self, id: &str) -> PathBuf {
        self.dir(id).join("index.json")
    }

    fn server(&self, id: &str) -> Option<Server> {
        self.shell.servers().into_iter().find(|s| s.id == id)
    }

    fn scan_of(&self, id: &str) -> Option<Arc<Scan>> {
        locked(&self.scans).get(id).cloned()
    }

    fn set_status(&self, id: &str, f: impl FnOnce(&mut Status)) {
        self.telling.after(
            || {
                let mut l = locked(&self.status);
                let s = l.entry(id.into()).or_default();
                f(s);
                s.clone()
            },
            |s| self.shell.status(id, Some(s)),
        );
    }

    /// Reads the kept scans (songs show at once) and tells [`Shell::ready`], then each server not scanned for a day, or not to
    /// its end, or with a folder that looked empty, is scanned again.
    pub fn start(&self) {
        self.on_scan(|me| {
            for s in me.shell.servers() {
                let i = Index::load(&me.index_file(&s.id));
                me.set_status(&s.id, |t| {
                    (t.found, t.tagged, t.scanned) = (i.files.len() as u32, tagged(&i), i.scanned);
                });
                locked(&me.scans).insert(s.id, Scan::new(i));
            }
            me.publish();
            me.cache.tidy();
            me.tidy_other_art();
            me.check(false);
            me.shell.ready();
            me.keep.go();
            for s in me.shell.servers() {
                let done = me.scan_of(&s.id).is_some_and(|i| {
                    // (or the app ended in the middle of reading the tags: the rest of them)
                    me.shell.now() - i.index.scanned <= DAY_MS
                        && i.index.emptied.is_empty()
                        && i.index.files.iter().all(|f| f.tagged)
                });
                if !done {
                    me.scan(&s.id, false);
                }
            }
        });
    }

    /// Adds or changes a server (`password` None: kept); its songs are scanned again from the start when its place changed.
    pub fn save(&self, s: &Server, password: Option<&str>) -> bool {
        let saved = {
            let _one = locked(&self.keeping);
            let saved = self.put(s, password, true);
            if saved {
                self.shell.stamp(&s.id, self.changed_now(&s.id));
            }
            saved
        };
        if saved {
            self.shell.changed(&s.id);
        }
        saved
    }

    /// The time of a change made here.
    fn changed_now(&self, id: &str) -> i64 {
        after(self.shell.now(), self.shell.stamp_of(id))
    }

    /// A server from another of the user's devices: as it is there; this device's password and trusted certificate stay when
    /// the place is the same.
    pub fn put_shared(&self, s: Server, at: i64) {
        let _one = locked(&self.keeping);
        let id = s.id.clone();
        let mine = self.server(&id).filter(|m| same_place(m, &s) && m.port == s.port);
        // (its password was never typed here: not tried without one, or the server may lock the account)
        if !s.user.is_empty() && mine.is_none() {
            self.shell.need_password(&id, true);
        }
        // (a password goes only to the place it was typed for)
        let saved = match mine {
            Some(m) => self.put(&Server { pin: m.pin, ..s }, None, false),
            None => self.put(&s, Some(""), false),
        };
        if saved {
            self.shell.stamp(&id, at);
        }
    }

    /// A server was taken away on another of the user's devices.
    pub fn drop_shared(&self, id: &str, at: i64) {
        let _one = locked(&self.keeping);
        if self.server(id).is_some() {
            self.take(id);
        }
        self.shell.stamp(id, -at);
    }

    fn put(&self, s: &Server, password: Option<&str>, typed: bool) -> bool {
        let before = self.server(&s.id);
        let need = !typed && self.shell.needs_password(&s.id);
        if !self.shell.save(s, password) {
            return false;
        }
        if need {
            self.shell.need_password(&s.id, true);
        }
        let same_way = |b: &Server| {
            let b = Server {
                name: s.name.clone(),
                folders: s.folders.clone(),
                ..b.clone()
            };
            b == *s
        };
        if password.is_some() || !before.as_ref().is_some_and(same_way) {
            self.close(&s.id);
        }
        if before.is_some_and(|b| !same_place(&b, s)) {
            // (another server: what was found on the old one is not it)
            self.bump(&s.id);
            self.cache.clear(Some(&s.id));
            self.keep.clear(Some(&s.id));
            let id = s.id.clone();
            self.on_scan(move |me| {
                locked(&me.scans).remove(&id);
                Index::remove(&me.index_file(&id));
                me.publish();
            });
        }
        self.reach.forget(&s.id);
        if typed {
            self.anew(&s.id);
        }
        self.scan_as(&s.id, true, false);
        true
    }

    /// Takes a server away with its scan, its pictures and its password.
    pub fn remove(&self, id: &str) {
        {
            let _one = locked(&self.keeping);
            self.take(id);
            self.shell.stamp(id, -self.changed_now(id));
        }
        self.shell.changed(id);
    }

    fn take(&self, id: &str) {
        self.bump(id);
        self.shell.remove(id);
        self.close(id);
        self.cache.clear(Some(id));
        self.keep.clear(Some(id));
        self.reach.forget(id);
        locked(&self.denied).remove(id);
        let id = id.to_owned();
        self.on_scan(move |me| {
            locked(&me.scans).remove(&id);
            if !id.is_empty() {
                let _ = fs::remove_dir_all(me.dir(&id));
                let _ = fs::remove_dir_all(me.files.join("netart").join(&id));
            }
            me.telling
                .after(|| locked(&me.status).remove(&id), |_| me.shell.status(&id, None));
            me.publish();
        });
    }

    fn connect(&self, s: &Server, password: Option<&str>) -> Asked<Arc<dyn Folder>> {
        if let Some(fs) = self.shell.open(s, password) {
            return fs;
        }
        let port = u16::try_from(s.port).map_err(|_| Failure::new(Kind::Unreachable, "no such port"))?;
        let old = Arc::new(Old(self.shell.clone()));
        match &*s.kind {
            "dav" => Ok(Arc::new(Dav::new(
                &s.host, port, &s.share, &s.user, password, &s.pin, old,
            )?)),
            "ftp" => Ok(Arc::new(Ftp::new(
                &s.host, port, &s.user, password, s.plain, &s.pin, old,
            ))),
            k => Err(Failure::new(Kind::Other, format!("unknown kind {k}"))),
        }
    }

    /// Tries a server: lists its first folder. None when it works.
    pub fn failure(&self, s: &Server, password: Option<&str>) -> Option<Failure> {
        let fs = match self.connect(s, password) {
            Ok(fs) => fs,
            Err(e) => return Some(e),
        };
        let r = fs.list(s.folders.first().map_or("", |f| f));
        fs.close();
        r.err()
    }

    /// The folders in `dir` of a server (the folder picker).
    pub fn folders(&self, s: &Server, password: Option<&str>, dir: &str) -> Asked<Vec<String>> {
        let fs = self.connect(s, password)?;
        let l = fs.list(dir);
        fs.close();
        let mut l: Vec<String> = l?
            .into_iter()
            .filter(|e| e.dir && !names::skip_dir(&e.name))
            .map(|e| e.path)
            .collect();
        l.sort_by(|a, b| a.encode_utf16().cmp(b.encode_utf16()));
        Ok(l)
    }

    /// A scan the user asked for runs or waits its turn (the test app does not go to sleep in it).
    pub fn scanning_for_user(&self) -> bool {
        self.user_scans.load(SeqCst) > 0
    }

    fn turn(&self, id: &str) -> u32 {
        locked(&self.turns).get(id).copied().unwrap_or(0)
    }

    fn bump(&self, id: &str) {
        *locked(&self.turns).entry(id.into()).or_default() += 1;
    }

    /// Scans a server again (its listing, then the tags of the files new or changed); `by_user`: not the app's own daily one.
    pub fn scan(&self, id: &str, by_user: bool) {
        if by_user {
            self.anew(id);
        }
        self.scan_as(id, by_user, by_user);
    }

    /// A server that turned the account away is asked again: the user wants it to be.
    fn anew(&self, id: &str) {
        let refused = locked(&self.open).get(id).is_some_and(|f| f.refused());
        if refused {
            self.close(id);
        }
    }

    /// `sure`: as [`Scanner::new`] takes it.
    fn scan_as(&self, id: &str, by_user: bool, sure: bool) {
        let turn = self.turn(id);
        self.set_status(id, |s| {
            s.scanning = true;
            s.error = None;
        });
        if by_user {
            self.user_scans.fetch_add(1, SeqCst);
        }
        let id = id.to_owned();
        self.on_scan(move |me| {
            me.scan_now(&id, turn, sure);
            if by_user {
                me.user_scans.fetch_sub(1, SeqCst);
            }
        });
    }

    fn scan_now(&self, id: &str, turn: u32, sure: bool) {
        let stop = || self.turn(id) != turn;
        let Some(s) = self.server(id).filter(|_| !stop()) else {
            // (a server taken away has no scan to show)
            return self.telling.after(
                || {
                    let mut l = locked(&self.status);
                    let s = l.get_mut(id)?;
                    s.scanning = false;
                    Some(s.clone())
                },
                |s| {
                    if s.is_some() {
                        self.shell.status(id, s);
                    }
                },
            );
        };
        if self.shell.needs_password(id) {
            return self.set_status(id, |s| {
                s.scanning = false;
                s.error = Some(Kind::NoPassword.word().into());
            });
        }
        let Err(e) = self.scan_all(&s, sure, &stop) else {
            return;
        };
        if !stop() {
            self.failed(id, &e);
            if let Some(i) = self.scan_of(id) {
                self.store(id, i);
            }
        }
        let word = (e.told() || !stop()).then(|| e.kind.word().to_owned());
        self.set_status(id, |s| {
            s.scanning = false;
            s.error = word;
        });
    }

    fn scan_all(&self, s: &Server, sure: bool, stop: &dyn Fn() -> bool) -> Asked<()> {
        let id = &*s.id;
        let fs = self.folder(s)?;
        let mut sc = Scanner::new(sure);
        let old = self
            .scan_of(id)
            .unwrap_or_else(|| Scan::new(Index::load(&self.index_file(id))));
        let mut i = sc.list(&*fs, &s.folders, &old.index, &|| self.shell.now(), stop)?;
        drop(old);
        self.scanned(id, &i);
        // (the password is right again: the copies that stopped at the wrong one go on)
        if locked(&self.denied).remove(id) {
            self.back()();
        }
        self.set_status(id, |t| (t.found, t.tagged) = (i.files.len() as u32, tagged(&i)));
        locked(&self.no_art).clear();
        // (a big library is not written and shown again after every few songs: it takes longer than reading them)
        let (mut shown, mut cost) = (Instant::now(), None);
        let tags = |e: &Entry| self.tags(&fs, e);
        let read = sc.tag(&mut i, &tags, stop, &mut |part| {
            self.set_status(id, |t| t.tagged = tagged(part));
            let due = cost.is_none_or(|c: Duration| shown.elapsed() > SHOW.max(c * 20));
            if due {
                let t = Instant::now();
                self.store(id, Scan::new(part.clone()));
                shown = Instant::now();
                cost = Some(shown - t);
            }
        });
        // (what was read before the server went is kept)
        if let Err(e) = read {
            if !stop() {
                locked(&self.scans).insert(id.into(), Scan::new(i));
            }
            return Err(e);
        }
        if !stop() {
            self.scanned(id, &i);
            self.reach.found(id);
        }
        self.set_status(id, |t| {
            t.scanning = false;
            (t.found, t.tagged, t.scanned) = (i.files.len() as u32, tagged(&i), i.scanned);
            t.error = (!i.emptied.is_empty()).then(|| Kind::Emptied.word().into());
        });
        Ok(())
    }

    /// A scan came to an end of its own: the app has it, and the songs that are to stay follow it.
    fn scanned(&self, id: &str, i: &Index) {
        let i = Scan::new(i.clone());
        self.store(id, i.clone());
        self.keep.scanned(id, &|key| i.file(key));
    }

    fn store(&self, id: &str, i: Arc<Scan>) {
        if self.server(id).is_none() {
            return;
        }
        locked(&self.scans).insert(id.into(), i.clone());
        let _ = i.index.save(&self.index_file(id));
        self.publish();
    }

    /// Read from the file's first bytes. An error: the connection broke, so nothing is known of the file (which is not the
    /// same as a file without tags).
    fn tags(&self, fs: &Arc<dyn Folder>, e: &Entry) -> Asked<Option<Tags>> {
        self.reading(fs, e, TAG_BUDGET, |song| self.shell.tags(song, e))
    }

    /// What `f` makes of a song's bytes; an error when the connection broke on the way or the account was turned away.
    fn reading<T>(
        &self,
        fs: &Arc<dyn Folder>,
        e: &Entry,
        budget: i64,
        f: impl FnOnce(SongBytes) -> Option<T>,
    ) -> Asked<Option<T>> {
        let lost = Arc::new(Mutex::new(None));
        let (to, of) = (lost.clone(), fs.clone());
        let way = Way {
            lost: Box::new(move |e| {
                if range::broke(e) || of.refused() {
                    *locked(&to) = Some(e.clone());
                }
            }),
            ..Way::tags(budget)
        };
        let t = f(there(fs, &e.path, e.size, at_once(), way));
        match locked(&lost).take() {
            Some(e) => Err(e),
            None => Ok(t),
        }
    }

    /// Every server's songs to the app.
    pub fn publish(&self) {
        let (unknown, merge) = self.shell.naming();
        let naming = Naming { unknown, merge };
        let (mut l, mut pictures) = (Vec::new(), HashMap::new());
        let art = |album: &str| {
            self.art_file(album)
                .map_or(String::new(), |f| format!("file://{}", f.display()))
        };
        for s in self.shell.servers() {
            let Some(i) = self.scan_of(&s.id) else {
                continue;
            };
            // (saved on the phone and gone from the server: still the user's songs)
            let gone = self.keep.gone(&s.id, &|key| i.by_key.contains_key(key));
            let files = i.index.files.iter().chain(&gone);
            songs::of(&s, files, &i.index.covers, &naming, &art, &mut l, &mut pictures);
        }
        *locked(&self.pictures) = pictures;
        *locked(&self.albums) = l
            .iter()
            .filter_map(|t| Some((t.net.clone()?, t.album_key.clone())))
            .collect();
        self.shell.songs(l);
    }

    /// The song ("<server>.<key>") for the player; None when its server cannot be had.
    pub fn song(&self, net: &str) -> Option<SongBytes> {
        // (another device's file may have changed since it was asked)
        if other_song(net) && self.cache.kept_as(net).is_none() {
            self.ask_other(net);
        }
        let (s, f) = self.find(net)?;
        let kept = self.keep.file(net).and_then(|p| fs::File::open(p).ok());
        if let Some(k) = kept.or_else(|| self.cache.open(net, &f)).and_then(SongBytes::here) {
            return Some(k);
        }
        let fs = self.folder_or_none(&s)?;
        // (read in order: a thread of its own asks for the ranges one after another)
        let run = if fs.in_order() {
            own_thread()
        } else {
            self.fetch.clone()
        };
        let (cache, me, id) = (self.cache.clone(), self.me.clone(), s.id);
        let (song, of) = (net.to_owned(), f.clone());
        let way = Way {
            kept: Box::new(move |from, len| cache.read(&song, &of, from, len)),
            lost: Box::new(move |e| {
                if let Some(me) = me.upgrade() {
                    me.failed(&id, e);
                }
            }),
            ..Way::play()
        };
        Some(there(&fs, &f.path, f.size, run, way))
    }

    /// A reader of the song's first ranges (its figures), nothing ahead.
    pub fn probe(&self, net: &str) -> Option<SongBytes> {
        let (s, f) = self.find(net)?;
        let kept = self.keep.file(net).or_else(|| self.cache.whole(net, &f));
        if let Some(k) = kept.and_then(|p| fs::File::open(p).ok()).and_then(SongBytes::here) {
            return Some(k);
        }
        let fs = self.folder_or_none(&s)?;
        Some(there(&fs, &f.path, f.size, at_once(), Way::tags(TAG_BUDGET)))
    }

    /// The song's bytes from a place on, for its ReplayGain and figures; None when they cannot be had.
    pub fn part(&self, net: &str, from: i64, len: i32) -> Option<Vec<u8>> {
        let (s, f) = self.find(net)?;
        let len = i64::from(len).min(self.size(net) - from).max(0) as usize;
        if let Some(k) = self.keep.file(net) {
            return super::cache::bytes_of(&k, from, len);
        }
        if let Some(b) = self.cache.read(net, &f, from, len) {
            return Some(b);
        }
        let mut b = vec![0; len];
        let got = super::fs::fill(&*self.folder_or_none(&s)?, &f.path, from, &mut b).ok()?;
        (got == len).then_some(b)
    }

    /// The song's size in bytes (0 unknown).
    pub fn size(&self, net: &str) -> i64 {
        let kept = self.keep.file(net).and_then(|p| super::cache::len(&p));
        kept.or_else(|| self.find(net).map(|f| f.1.size)).unwrap_or(0)
    }

    /// The songs playing now and next: copied whole into the play cache, as far as its setting allows; not on mobile data.
    /// Of the songs `later` in the queue those of another device are, too: it may leave.
    pub fn playing(&self, now: Option<&str>, next: Option<&str>, later: &[String]) {
        let turn = self.playing.fetch_add(1, SeqCst) + 1;
        let mut nets: Vec<String> = Vec::new();
        let of_others = later.iter().filter(|n| other_song(n)).take(OTHERS_AHEAD);
        for n in [now, next].into_iter().flatten().chain(of_others.map(|n| &**n)) {
            if self.at_home.load(SeqCst) && !self.keep.has(n) && !nets.iter().any(|m| m == n) {
                nets.push(n.into());
            }
        }
        // (nothing is known of an other device's song before it is asked, and that may take a while)
        if nets.iter().all(|n| !other_song(n) || self.told(n).is_some()) {
            return self.want(&nets);
        }
        let me = self.me();
        let asks = move || {
            for n in &nets {
                if me.playing.load(SeqCst) != turn {
                    return;
                }
                let _ = me.find(n);
            }
            if me.playing.load(SeqCst) == turn {
                me.want(&nets);
            }
        };
        self.shell.run(Lane::Reach, Box::new(asks));
    }

    fn want(&self, nets: &[String]) {
        let mut room = self.shell.cache_limit() / 2;
        let mut l: Vec<Want> = Vec::new();
        for (i, n) in nets.iter().enumerate() {
            // (what is there of other devices' songs; the first one's own reader finds the rest)
            let found = if other_song(n) { self.told(n) } else { self.find(n) };
            let Some((s, file)) = found else { continue };
            // (the songs further on take half of the cache at the most)
            if i >= 2 {
                room -= file.size;
                if room < 0 {
                    break;
                }
            }
            let me = self.me.clone();
            l.push(Want {
                net: n.clone(),
                file,
                fs: Arc::new(move || me.upgrade()?.folder_or_none(&s)),
            });
        }
        self.cache.want(l);
    }

    /// False when the song can't be played now: its server can't be had, or is none of this device's (a song of a queue handed
    /// over here), and it isn't kept on the phone.
    pub fn playable(&self, net: &str) -> bool {
        let Some((id, key)) = songs::split(net) else {
            return false;
        };
        if let Some(device) = songs::other(id) {
            return self.other(device).is_some() || self.cache.kept_as(net).is_some();
        }
        let cached = || {
            self.scan_of(id)
                .is_some_and(|i| i.file(key).is_some_and(|f| self.cache.has(net, f)))
        };
        let there = || !self.reach.is_down(id) && (self.scan_of(id).is_some() || self.server(id).is_some());
        self.keep.has(net) || there() || cached()
    }

    /// Whether servers are asked at all on the network there is now.
    pub fn reachable(&self) -> bool {
        self.at_home.load(SeqCst) || self.shell.mobile()
    }

    /// Asks the servers again whether they are there (a page of their songs is shown, a dimmed song was tapped).
    pub fn check(&self, again: bool) {
        self.reach.check(self.shell.servers(), again, self.back());
    }

    /// Servers answered again: the copies go on.
    fn back(&self) -> super::reach::Done {
        let (cache, keep) = (self.cache.clone(), self.keep.clone());
        Box::new(move || {
            cache.again();
            keep.go();
        })
    }

    /// The setting for mobile data was changed.
    pub fn mobile_changed(&self) {
        let network = locked(&self.network).clone();
        self.on_network(network, self.at_home.load(SeqCst));
    }

    /// The phone's network changed: the old connections are let go, a song half copied goes on.
    pub fn on_network(&self, network: Option<String>, home: bool) {
        locked(&self.network).clone_from(&network);
        self.at_home.store(home, SeqCst);
        let asked = home || network.is_some() && self.shell.mobile();
        if self.reach.on_network(network, asked, self.shell.servers(), self.back()) {
            let old: Vec<_> = locked(&self.open).values().cloned().collect();
            if !old.is_empty() {
                on_a_thread(move || old.iter().for_each(|f| f.reset()));
            }
        }
    }

    fn failed(&self, id: &str, e: &Failure) {
        // (an other device's own link knows whether it is there)
        if songs::other(id).is_some() {
            return;
        }
        if e.kind == Kind::Unreachable {
            self.reach.lost(id);
        }
        let refused = || locked(&self.open).get(id).is_some_and(|f| f.refused());
        if e.kind == Kind::SignIn && refused() {
            locked(&self.denied).insert(id.into());
            let word = Some(e.kind.word().to_owned());
            if locked(&self.status).get(id).is_none_or(|s| s.error != word) {
                self.set_status(id, |s| s.error = word);
            }
        }
    }

    fn find(&self, net: &str) -> Option<(Server, File)> {
        self.find_in(&self.shell.servers(), net)
    }

    fn find_in(&self, servers: &[Server], net: &str) -> Option<(Server, File)> {
        let (id, key) = songs::split(net)?;
        if songs::other(id).is_some() {
            return self.told(net).or_else(|| self.ask_other(net));
        }
        let s = servers.iter().find(|s| s.id == id)?;
        let f = self.scan_of(id).and_then(|i| i.file(key).cloned());
        Some((s.clone(), f.or_else(|| self.keep.entry(net))?))
    }

    // ---- other devices' songs

    /// The devices whose songs may be played from there, from now on.
    pub fn lend_from(&self, others: Arc<dyn Others>) {
        *locked(&self.others) = Some(others);
        locked(&self.lent).clear();
    }

    /// Another of the user's devices came or went: a song of its half copied goes on.
    pub fn others_changed(&self) {
        self.cache.again();
    }

    fn other(&self, device: &str) -> Option<Arc<dyn Folder>> {
        let o = locked(&self.others).clone()?;
        o.is_there(device).then(|| o.folder(device))
    }

    /// What is known of an other device's song without asking: it told, or the song is in the play cache.
    fn told(&self, net: &str) -> Option<(Server, File)> {
        let known = locked(&self.lent).get(net).cloned();
        let (id, key) = songs::split(net)?;
        let f = known.or_else(|| {
            let (modified, size) = self.cache.kept_as(net)?;
            Some(other_file(key, modified, size))
        });
        Some((other_server(id), f?))
    }

    fn ask_other(&self, net: &str) -> Option<(Server, File)> {
        let (id, key) = songs::split(net)?;
        let fs = self.other(songs::other(id)?)?;
        let Some(e) = fs.stat(&other_file(key, 0, 0).path).ok()? else {
            locked(&self.lent).remove(net);
            return None;
        };
        let f = other_file(key, e.modified, e.size);
        locked(&self.lent).insert(net.into(), f.clone());
        Some((other_server(id), f))
    }

    /// `s`, a song of another device, with its album's picture as this device keeps it ([`Music::make_art`]).
    pub fn other_song(&self, s: PhoneSong) -> PhoneSong {
        let Some(net) = s.net.clone().filter(|n| other_song(n)) else {
            return s;
        };
        let device = songs::split(&net).map_or("", |(id, _)| id);
        let album = if is_blank(&s.album) { &net } else { &s.album };
        let name = names::hash(&format!("{device}\u{1}{}\u{1}{}", album, s.artist));
        let art = format!("file://{}", self.art_at(OTHER_ART, &name).display());
        locked(&self.lent_art).entry(name).or_insert(net);
        PhoneSong { art, ..s }
    }

    fn art_at(&self, server: &str, name: &str) -> PathBuf {
        self.files.join("netart").join(server).join(format!("{name}.jpg"))
    }

    fn make_other_art(&self, name: &str, f: &Path) -> bool {
        let Some(net) = locked(&self.lent_art).get(name).cloned() else {
            return false;
        };
        let Some((id, key)) = songs::split(&net) else {
            return false;
        };
        let Some(fs) = songs::other(id).and_then(|d| self.other(d)) else {
            return false;
        };
        let asked = format!("{OTHER_ART}:{name}");
        if locked(&self.no_art).contains(&asked) {
            return false;
        }
        match read_all(&*fs, &format!("art/{key}"), PICTURE_MAX) {
            Ok(b) => {
                let made = b.is_some_and(|b| self.shell.save_picture(b, f));
                if !made {
                    locked(&self.no_art).insert(asked);
                }
                made
            }
            Err(_) => false,
        }
    }

    fn tidy_other_art(&self) {
        let mut l: Vec<_> = super::cache::files_in(&self.files.join("netart").join(OTHER_ART))
            .into_iter()
            .filter_map(|(_, p)| Some((fs::metadata(&p).ok()?.modified().ok()?, p)))
            .collect();
        l.sort();
        for (_, p) in l.iter().rev().skip(OTHER_ART_MAX) {
            let _ = fs::remove_file(p);
        }
    }

    /// "기기에 저장" for these songs; `on` false: they need not stay any more.
    pub fn keep_songs(&self, nets: &[String], on: bool) {
        if on {
            let servers = self.shell.servers();
            let file = |n: &String| Some((n.clone(), self.find_in(&servers, n)?.1));
            self.keep.add(nets.iter().filter_map(file).collect());
        } else {
            self.keep.remove(nets);
            // (one that is only here goes from the lists with its file)
            self.on_scan(Music::publish);
        }
    }

    /// Every song kept on the phone may go.
    pub fn keep_clear(&self) {
        self.keep.clear(None);
        self.on_scan(Music::publish);
    }

    /// The songs wanted to stay, those here, and how it goes.
    pub fn kept_now(&self) -> (Vec<String>, Vec<String>, Staying) {
        match self.keep.now() {
            (News::All { wanted, here }, now) => (wanted, here, now),
            (News::Here(net), now) => (Vec::new(), vec![net], now),
        }
    }

    /// The bytes the songs that stay take.
    pub fn keep_used(&self) -> i64 {
        self.keep.used()
    }

    pub fn cache_used(&self) -> i64 {
        self.cache.used()
    }

    pub fn cache_limit_changed(&self) {
        self.cache.limit_changed();
    }

    pub fn cache_clear(&self) {
        self.cache.clear(None);
    }

    /// Each server tried out for the self-test.
    pub fn self_test(&self) -> Vec<Tried> {
        let one = |s: Server| {
            if self.shell.needs_password(&s.id) {
                return Tried {
                    ok: false,
                    summary: Kind::NoPassword.word().into(),
                    detail: s.kind,
                };
            }
            let i = self.scan_of(&s.id);
            // (the first of the largest)
            let song = i
                .as_ref()
                .and_then(|i| i.index.files.iter().rev().max_by_key(|f| f.size));
            check::run(&s, || self.connect(&s, self.shell.password(&s.id).as_deref()), song)
        };
        self.shell.servers().into_iter().map(one).collect()
    }

    /// With a song that came to stay: its words and its album's picture.
    fn saved_with(&self, net: &str) {
        self.words(net);
        let album = locked(&self.albums).get(net).cloned();
        if let Some(f) = album.and_then(|a| self.art_file(&a))
            && !f.exists()
        {
            self.make_art(&f);
        }
    }

    /// The words that lie beside the song on its server (.lrc, in whatever encoding).
    pub fn words(&self, net: &str) -> Option<String> {
        let here = self.keep.lyrics(net);
        if let Ok(b) = fs::read(&here) {
            return Some(String::from_utf8_lossy(&b).into_owned());
        }
        let (s, f) = self.find(net)?;
        if f.lrc.is_empty() || self.reach.is_down(&s.id) {
            return None;
        }
        let b = read_all(&*self.folder_or_none(&s)?, &f.lrc, WORDS_MAX).ok()??;
        let t = decode(&b, &*self.shell);
        if self.keep.wanted(net) {
            let _ = siren_store::swap_in(&here, &t, false);
        }
        Some(t)
    }

    fn art_file(&self, album: &str) -> Option<PathBuf> {
        let (server, hash) = songs::picture_of(album)?;
        Some(self.art_at(server, hash))
    }

    /// Makes the album picture `f` (`netart/<server>/<hash>.jpg`) from its server; false when there is none.
    pub fn make_art(&self, f: &Path) -> bool {
        let name = |p: &Path| {
            p.file_name()
                .map(|n| n.to_string_lossy().into_owned())
                .unwrap_or_default()
        };
        let (file, server) = (name(f), f.parent().map(name).unwrap_or_default());
        let hash = file.strip_suffix(".jpg").unwrap_or(&file);
        if server == OTHER_ART {
            return self.make_other_art(hash, f);
        }
        let album = songs::album_key(&server, hash);
        if locked(&self.no_art).contains(&album) {
            return false;
        }
        let Some(p) = locked(&self.pictures).get(&album).cloned() else {
            return false;
        };
        // (away, or on mobile data where it is not to be asked: each try would hold up the other pictures for seconds)
        if self.reach.is_down(&p.server) {
            return false;
        }
        let Some(fs) = self.server(&p.server).and_then(|s| self.folder_or_none(&s)) else {
            return false;
        };
        match self.picture(&fs, &p) {
            Ok(b) => {
                let made = b.is_some_and(|b| self.shell.save_picture(b, f));
                if !made {
                    locked(&self.no_art).insert(album);
                }
                made
            }
            // (nothing is known of the picture: asked again the next time it is shown)
            Err(e) => {
                self.failed(&p.server, &e);
                false
            }
        }
    }

    /// An album's picture: the file in its folder, else the one inside a song. None: the server has none; an error: it could
    /// not be asked.
    fn picture(&self, fs: &Arc<dyn Folder>, p: &Picture) -> Asked<Option<Vec<u8>>> {
        if let Some(c) = &p.cover {
            match read_all(&**fs, c, PICTURE_MAX) {
                Ok(None) => {}
                // (or it is not for this account: the picture inside a song may be)
                Err(e) if e.kind == Kind::NoFolder || e.kind == Kind::SignIn && !fs.refused() => {}
                r => return r,
            }
        }
        let Some(e) = fs.stat(&p.song)? else {
            return Ok(None);
        };
        self.reading(fs, &e, PICTURE_BUDGET, |song| self.shell.picture(song, &p.song))
    }

    /// The connection to a server.
    fn folder(&self, s: &Server) -> Asked<Arc<dyn Folder>> {
        if let Some(device) = songs::other(&s.id) {
            let away = || Failure::new(Kind::Unreachable, "the device is not in reach");
            return self.other(device).ok_or_else(away);
        }
        if let Some(f) = locked(&self.open).get(&s.id) {
            return Ok(f.clone());
        }
        let f = self.connect(s, self.shell.password(&s.id).as_deref())?;
        Ok(locked(&self.open).entry(s.id.clone()).or_insert(f).clone())
    }

    /// As [`Music::folder`]; None when it cannot be had (noted, so its songs dim) or turned the account away.
    fn folder_or_none(&self, s: &Server) -> Option<Arc<dyn Folder>> {
        let f = self.folder(s).and_then(|f| match f.refused() {
            true => Err(Failure::refused()),
            false => Ok(f),
        });
        f.inspect_err(|e| self.failed(&s.id, e)).ok()
    }

    fn close(&self, id: &str) {
        let f = locked(&self.open).remove(id);
        if let Some(f) = f {
            on_a_thread(move || f.close());
        }
    }
}

/// Whether `net` is a song of another of the user's devices.
fn other_song(net: &str) -> bool {
    songs::split(net).is_some_and(|(id, _)| songs::other(id).is_some())
}

fn other_server(id: &str) -> Server {
    Server {
        id: id.into(),
        ..Server::default()
    }
}

/// A song's file in its device's folder ([`Others`]).
fn other_file(key: &str, modified: i64, size: i64) -> File {
    File {
        key: key.into(),
        path: format!("song/{key}"),
        lrc: format!("words/{key}"),
        size,
        modified,
        ..File::default()
    }
}

struct Old(Arc<dyn Shell>);

impl OldText for Old {
    fn old(&self, b: &[u8]) -> Option<String> {
        self.0.old(b)
    }
}

fn there(fs: &Arc<dyn Folder>, path: &str, size: i64, run: Runner, way: Way) -> SongBytes {
    SongBytes(Bytes::There(Range::new(fs.clone(), path, size, run, way)))
}

fn at_once() -> Runner {
    Arc::new(|job| job())
}

/// A thread for one song's ranges; it ends with its [`Range`].
fn own_thread() -> Runner {
    let (tx, rx) = mpsc::channel::<Job>();
    let run = move || rx.into_iter().for_each(|job| job());
    let _ = std::thread::Builder::new().name("siren-net-stream".into()).spawn(run);
    let tx = Mutex::new(tx);
    Arc::new(move |job| {
        let _ = locked(&tx).send(job);
    })
}
