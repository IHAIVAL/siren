//! "기기에 저장" (docs/NETWORK_SOURCES_PLAN.md 6): the songs of the user's own servers picked to stay on this phone. They are
//! copied one after another into a folder while their server is there, go on where they stopped at the next start or when the
//! server is back, and stay until the user takes them off, whatever the play cache's size is and even when the server drops
//! the song. Only files of the user's own servers come here, never a YouTube Music stream.
//!
//! What is wanted is in [`LIST`] (each song's file as the scan found it); a song that is here is a file
//! "<server>.<key>-<modified>-<size>". A song changed on its server plays from the old copy until the new one is here.

use super::cache::{Copied, Number, PART, copy, files_in, len, name};
use super::fs::{Failure, Folder, Kind};
use super::range::Pause;
use super::{Runner, Teller, locked};
use siren_sync::servers::{File as Song, keep_songs, kept_songs};
use std::collections::{HashMap, HashSet};
use std::fs;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, AtomicI64, Ordering::*};
use std::sync::{Arc, Mutex};

const LIST: &str = "list.json";
/// Left free on the phone.
const SPARE: i64 = 500 << 20;

/// Why songs wait.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Stuck {
    /// The phone's storage is.
    Full,
    /// Their server is.
    Away,
}

/// `wanted` songs, `saved` of them here; `running`: being copied now; `stuck`: why it waits, None when nothing is left or it
/// runs.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Staying {
    pub wanted: u32,
    pub saved: u32,
    pub running: bool,
    pub stuck: Option<Stuck>,
}

/// What of the kept songs is new.
pub(super) enum News {
    /// The songs wanted, and those here (whichever version).
    All { wanted: Vec<String>, here: Vec<String> },
    /// One more song is here.
    Here(String),
}

type Reader = dyn Fn(&str) -> Option<Arc<dyn Folder>> + Send + Sync;
type FromCache = dyn Fn(&str, &Song, &Path) -> bool + Send + Sync;

pub(super) struct Keep {
    pub dir: PathBuf,
    /// Copies one song at a time.
    pub run: Runner,
    /// The reader of a server; None: it cannot be had now.
    pub fs: Box<Reader>,
    /// Takes a whole copy out of the play cache into the file given; false when it has none.
    pub from_cache: Box<FromCache>,
    /// A song came to stay (its picture and words are fetched with it).
    pub saved: Box<dyn Fn(&str) + Send + Sync>,
    pub free: Number,
    pub pause: Pause,
    pub tell: Box<dyn Fn(Option<News>, Staying) + Send + Sync>,
    pub telling: Teller,
    pub state: Mutex<State>,
}

#[derive(Default)]
pub(super) struct State {
    /// The songs wanted in their order, and where each is in it.
    want: Vec<(String, Song)>,
    at: HashMap<String, usize>,
    /// Songs here by their id, whichever version: the file's name.
    files: HashMap<String, String>,
    /// How many are here as they are wanted.
    saved: u32,
    stuck: Option<Stuck>,
    running: bool,
    queued: bool,
    /// Asked for again while a run was on its way.
    again: bool,
}

impl State {
    /// As a start finds it on the phone.
    pub fn load(dir: &Path) -> State {
        let mut s = State {
            want: kept_songs(&dir.join(LIST)),
            ..State::default()
        };
        s.sort_out();
        for (n, p) in files_in(dir) {
            let Some((net, size)) = song_file(&n) else {
                continue;
            };
            // (two versions: the one wanted)
            if len(&p) == Some(size) && (!s.files.contains_key(net) || s.wanted_name(net).as_deref() == Some(&*n)) {
                s.files.insert(net.into(), n);
            }
        }
        s.count();
        s
    }

    fn sort_out(&mut self) {
        self.at = self.want.iter().enumerate().map(|(i, w)| (w.0.clone(), i)).collect();
    }

    fn wanted(&self, net: &str) -> Option<&Song> {
        self.at.get(net).map(|i| &self.want[*i].1)
    }

    fn wanted_name(&self, net: &str) -> Option<String> {
        self.wanted(net).map(|f| name(net, f))
    }

    /// Whether the version wanted is here.
    fn is_here(&self, net: &str, f: &Song) -> bool {
        self.files.get(net).is_some_and(|n| *n == name(net, f))
    }

    fn count(&mut self) {
        self.saved = self.want.iter().filter(|w| self.is_here(&w.0, &w.1)).count() as u32;
    }

    pub fn staying(&self) -> Staying {
        let wanted = self.want.len() as u32;
        let done = self.saved == wanted || self.running;
        Staying {
            wanted,
            saved: self.saved,
            running: self.running,
            stuck: if done { None } else { self.stuck },
        }
    }

    fn all(&self) -> News {
        News::All {
            wanted: self.at.keys().cloned().collect(),
            here: self.files.keys().cloned().collect(),
        }
    }
}

/// "<server>.<key>-<modified>-<size>" into the song's id and its size.
fn song_file(n: &str) -> Option<(&str, i64)> {
    let digits = |s: &str| !s.is_empty() && s.bytes().all(|b| b.is_ascii_digit());
    let hex = |s: &str| !s.is_empty() && s.bytes().all(|b| matches!(b, b'0'..=b'9' | b'a'..=b'f'));
    let (net, rest) = n.split_once('-')?;
    let (server, key) = net.split_once('.')?;
    let (modified, size) = rest.rsplit_once('-')?;
    let fits = server.len() == 8 && hex(server) && hex(key) && digits(modified.strip_prefix('-').unwrap_or(modified));
    (fits && digits(size)).then_some((net, size.parse().ok()?))
}

fn server_of(net: &str) -> &str {
    net.split('.').next().unwrap_or_default()
}

enum Got {
    Here,
    Away,
    Full,
    Not,
}

impl Keep {
    /// Changes what is known and tells it.
    fn change<T>(&self, all: bool, f: impl FnOnce(&mut State) -> T) -> T {
        self.telling.after(
            || {
                let mut s = locked(&self.state);
                let out = f(&mut s);
                (out, all.then(|| s.all()), s.staying())
            },
            |(out, news, staying)| {
                (self.tell)(news, staying);
                out
            },
        )
    }

    fn write(&self, s: &State) {
        let _ = fs::create_dir_all(&self.dir);
        let _ = keep_songs(&self.dir.join(LIST), &s.want);
    }

    /// Everything as it is now.
    pub fn now(&self) -> (News, Staying) {
        let s = locked(&self.state);
        (s.all(), s.staying())
    }

    pub fn wanted(&self, net: &str) -> bool {
        locked(&self.state).at.contains_key(net)
    }

    /// Whether the song is here whole (perhaps an older version of it).
    pub fn has(&self, net: &str) -> bool {
        locked(&self.state).files.contains_key(net)
    }

    /// The song's file on the phone.
    pub fn file(&self, net: &str) -> Option<PathBuf> {
        let n = locked(&self.state).files.get(net).cloned()?;
        Some(self.dir.join(n)).filter(|p| p.exists())
    }

    /// The words that lay beside the song on its server, kept with it.
    pub fn lyrics(&self, net: &str) -> PathBuf {
        self.dir.join(format!("{net}.lrc"))
    }

    /// What is kept of the song; None when it isn't wanted.
    pub fn entry(&self, net: &str) -> Option<Song> {
        locked(&self.state).wanted(net).cloned()
    }

    /// These songs shall stay on the phone, in this order.
    pub fn add(self: &Arc<Self>, l: Vec<(String, Song)>) {
        self.change(true, |s| {
            for (n, f) in l {
                if !s.at.contains_key(&n) {
                    s.at.insert(n.clone(), s.want.len());
                    s.want.push((n, f));
                }
            }
            self.write(s);
            s.count();
            s.stuck = None;
        });
        self.go();
    }

    /// These need not stay any more: their files go.
    pub fn remove(self: &Arc<Self>, l: &[String]) {
        self.change(true, |s| {
            let off: HashSet<&String> = l.iter().collect();
            s.want.retain(|w| !off.contains(&w.0));
            s.files.retain(|n, _| !off.contains(n));
            s.sort_out();
            self.write(s);
            s.count();
        });
        let me = self.clone();
        (self.run)(Box::new(move || me.sweep()));
    }

    /// Everything of the server goes, or everything there is (None).
    pub fn clear(self: &Arc<Self>, server: Option<&str>) {
        let l: Vec<String> = {
            let s = locked(&self.state);
            let of = |n: &&String| server.is_none_or(|id| server_of(n) == id);
            s.want.iter().map(|w| &w.0).filter(of).cloned().collect()
        };
        self.remove(&l);
    }

    /// Deletes the files nobody wants.
    fn sweep(&self) {
        let there = files_in(&self.dir);
        let s = locked(&self.state);
        for (n, p) in there {
            if n.starts_with(LIST) {
                continue;
            }
            let net = n.split('-').next().unwrap_or_default();
            let net = net.strip_suffix(".lrc").unwrap_or(net);
            // (and what is half copied of a version that is no more)
            let stays = match (s.wanted_name(net), n.strip_suffix(PART)) {
                (Some(w), Some(n)) => w == n,
                (w, _) => w.is_some(),
            };
            if !stays {
                let _ = fs::remove_file(p);
            }
        }
    }

    /// The server was scanned: songs changed there are fetched again, ones moved keep their file. A song that is gone from the
    /// server and isn't here yet cannot come any more. `now`: a song by its key.
    pub fn scanned<'a>(self: &Arc<Self>, server: &str, now: &dyn Fn(&str) -> Option<&'a Song>) {
        let mut fetch = false;
        let changed = {
            let s = locked(&self.state);
            s.want
                .iter()
                .any(|(n, f)| server_of(n) == server && now(key_of(n)).map_or(!s.files.contains_key(n), |new| new != f))
        };
        if !changed {
            return;
        }
        self.change(true, |s| {
            let State { want, files, .. } = s;
            want.retain_mut(|(n, f)| {
                if server_of(n) != server {
                    return true;
                }
                let Some(new) = now(key_of(n)) else {
                    return files.contains_key(n);
                };
                fetch |= name(n, new) != name(n, f);
                f.clone_from(new);
                true
            });
            s.sort_out();
            self.write(s);
            s.count();
        });
        if fetch {
            self.go();
        }
    }

    /// The songs of the server that are here and that it has no more.
    pub fn gone(&self, server: &str, has: &dyn Fn(&str) -> bool) -> Vec<Song> {
        let s = locked(&self.state);
        let of = |w: &&(String, Song)| server_of(&w.0) == server && !has(&w.1.key) && s.files.contains_key(&w.0);
        s.want.iter().filter(of).map(|w| w.1.clone()).collect()
    }

    /// What is still to come is fetched (a start, the server or the space is back).
    pub fn go(self: &Arc<Self>) {
        {
            let mut s = locked(&self.state);
            if s.saved as usize == s.want.len() {
                return;
            }
            if s.queued {
                s.again = true;
                return;
            }
            s.queued = true;
        }
        let me = self.clone();
        (self.run)(Box::new(move || {
            me.copy_all();
            let more = {
                let mut s = locked(&me.state);
                s.queued = false;
                std::mem::take(&mut s.again)
            };
            if more {
                me.go();
            }
        }));
    }

    fn copy_all(&self) {
        self.sweep();
        let mut away: HashSet<String> = HashSet::new();
        let mut stuck = None;
        // (what is added on the way asks for another run)
        let due: Vec<String> = {
            let s = locked(&self.state);
            s.want
                .iter()
                .filter(|w| !s.is_here(&w.0, &w.1))
                .map(|w| w.0.clone())
                .collect()
        };
        for net in due {
            if away.contains(server_of(&net)) {
                continue;
            }
            let (f, first) = {
                let s = locked(&self.state);
                match s.wanted(&net) {
                    Some(f) if !s.is_here(&net, f) => (f.clone(), !s.running),
                    _ => continue,
                }
            };
            if first {
                self.change(false, |s| s.running = true);
            }
            match self.copy(&net, &f) {
                Got::Here => {
                    self.landed(&net, &f);
                    (self.saved)(&net);
                }
                Got::Away => {
                    away.insert(server_of(&net).into());
                    stuck = stuck.or(Some(Stuck::Away));
                }
                Got::Full => {
                    stuck = Some(Stuck::Full);
                    break;
                }
                Got::Not => {}
            }
        }
        self.change(false, |s| {
            s.running = false;
            s.stuck = stuck;
        });
    }

    fn landed(&self, net: &str, f: &Song) {
        let to = name(net, f);
        self.telling.after(
            || {
                let mut s = locked(&self.state);
                if !s.at.contains_key(net) {
                    let _ = fs::remove_file(self.dir.join(&to));
                    return (None, s.staying());
                }
                // (the version before)
                if let Some(was) = s.files.insert(net.into(), to.clone())
                    && was != to
                {
                    let _ = fs::remove_file(self.dir.join(was));
                }
                if s.wanted_name(net).as_ref() == Some(&to) {
                    s.saved += 1;
                }
                (Some(News::Here(net.into())), s.staying())
            },
            |(news, staying)| (self.tell)(news, staying),
        );
    }

    fn copy(&self, net: &str, f: &Song) -> Got {
        let _ = fs::create_dir_all(&self.dir);
        let to = self.dir.join(name(net, f));
        if (self.from_cache)(net, f, &to) {
            return Got::Here;
        }
        let part = self.dir.join(name(net, f) + PART);
        let mut at = len(&part).unwrap_or(0);
        if at > f.size {
            let _ = fs::remove_file(&part);
            at = 0;
        }
        if (self.free)() < f.size - at + SPARE {
            return Got::Full;
        }
        // (asked for each time: the server may be another connection by now)
        let read = |at: i64, b: &mut [u8]| match (self.fs)(server_of(net)) {
            Some(from) => from.read(&f.path, at, b),
            None => Err(Failure::new(Kind::Unreachable, "away")),
        };
        let away = AtomicBool::new(false);
        let still = || {
            let there = (self.fs)(server_of(net)).is_some();
            away.store(!there, SeqCst);
            there && self.wanted(net)
        };
        match copy(&read, f, &part, &AtomicI64::new(at), &self.pause, &still) {
            Copied::Whole if fs::rename(&part, &to).is_ok() => Got::Here,
            Copied::Stopped if away.load(SeqCst) => Got::Away,
            Copied::Whole | Copied::Stopped | Copied::Lost(Kind::NoFolder) => Got::Not,
            Copied::Lost(_) => Got::Away,
            // (the next scan sees it)
            Copied::Shorter => {
                let _ = fs::remove_file(&part);
                Got::Not
            }
            Copied::NoRoom => Got::Full,
        }
    }

    /// The bytes the saved songs take.
    pub fn used(&self) -> i64 {
        files_in(&self.dir)
            .iter()
            .filter(|f| f.0 != LIST)
            .filter_map(|f| len(&f.1))
            .sum()
    }
}

fn key_of(net: &str) -> &str {
    net.split_once('.').map_or("", |n| n.1)
}

#[cfg(test)]
mod tests {
    use super::super::fake::{Fake, now};
    use super::*;
    use siren_store::Scratch;

    const S: &str = "0a1b2c3d";

    struct Rig {
        fs: Arc<Fake>,
        there: Arc<AtomicBool>,
        free: Arc<AtomicI64>,
        saved: Arc<Mutex<Vec<String>>>,
        dir: PathBuf,
        _s: Scratch,
    }

    impl Rig {
        fn new() -> Rig {
            let s = Scratch::new("netkeep");
            Rig {
                fs: Arc::default(),
                there: Arc::new(AtomicBool::new(true)),
                free: Arc::new(AtomicI64::new(i64::MAX)),
                saved: Arc::default(),
                dir: s.path("netkeep"),
                _s: s,
            }
        }

        fn keep(&self) -> Arc<Keep> {
            let (fs, there, free, saved) = (
                self.fs.clone(),
                self.there.clone(),
                self.free.clone(),
                self.saved.clone(),
            );
            Arc::new(Keep {
                dir: self.dir.clone(),
                run: now(),
                fs: Box::new(move |_| there.load(SeqCst).then(|| fs.clone() as Arc<dyn Folder>)),
                from_cache: Box::new(|_, _, _| false),
                saved: Box::new(move |n| locked(&saved).push(n.into())),
                free: Box::new(move || free.load(SeqCst)),
                pause: Arc::new(|_| {}),
                tell: Box::new(|_, _| {}),
                telling: Teller::default(),
                state: Mutex::new(State::load(&self.dir)),
            })
        }

        fn song(&self, i: usize, size: usize, modified: i64) -> (String, Song) {
            let key = format!("{i:016x}");
            let path = format!("M/{i}.flac");
            self.fs
                .put(&path, (0..size).map(|k| (k * (i + 3)) as u8).collect(), modified);
            let f = Song {
                key: key.clone(),
                path,
                size: size as i64,
                modified,
                added: 1,
                ..Song::default()
            };
            (format!("{S}.{key}"), f)
        }

        fn a(&self, i: usize) -> (String, Song) {
            self.song(i, 1_300_000, 5)
        }

        fn songs_there(&self) -> usize {
            files_in(&self.dir).iter().filter(|f| f.0.contains('-')).count()
        }
    }

    fn state(k: &Keep) -> (u32, u32, Option<Stuck>) {
        let s = k.now().1;
        assert!(!s.running);
        (s.wanted, s.saved, s.stuck)
    }

    fn bytes(k: &Keep, net: &str) -> Vec<u8> {
        fs::read(k.file(net).unwrap()).unwrap()
    }

    #[test]
    fn songs_are_copied_in_order_and_found_again() {
        let r = Rig::new();
        let l: Vec<_> = (1..=3).map(|i| r.a(i)).collect();
        let k = r.keep();
        k.add(l.clone());
        assert_eq!(*locked(&r.saved), l.iter().map(|s| s.0.clone()).collect::<Vec<_>>());
        assert_eq!(state(&k), (3, 3, None));
        for (n, f) in &l {
            assert_eq!(bytes(&k, n), r.fs.bytes(&f.path));
        }
        let again = r.keep();
        assert_eq!(state(&again), (3, 3, None));
        assert_eq!(again.entry(&l[1].0).as_ref(), Some(&l[1].1));
        again.remove(&[l[0].0.clone()]);
        assert_eq!(again.file(&l[0].0), None);
        assert_eq!(r.songs_there(), 2);
        again.clear(Some("deadbeef"));
        assert!(again.has(&l[1].0));
        again.clear(Some(S));
        assert!(!again.has(&l[1].0));
        let names: Vec<_> = files_in(&r.dir).into_iter().map(|f| f.0).collect();
        assert_eq!(names, [LIST]);
    }

    /// The server goes in the middle of a song: what came stays, and it goes on from there.
    #[test]
    fn a_copy_goes_on_where_it_stopped() {
        let r = Rig::new();
        let (n, f) = r.a(1);
        r.fs.cut_at.store(1, SeqCst);
        r.keep().add(vec![(n.clone(), f.clone())]);
        let k = r.keep();
        assert_eq!(k.now().1.saved, 0);
        let part = files_in(&r.dir).into_iter().find(|f| f.0.ends_with(PART)).unwrap().1;
        assert_eq!(len(&part), Some(512 * 1024));
        r.fs.cut_at.store(i64::MAX, SeqCst);
        r.fs.reads.store(0, SeqCst);
        k.go();
        assert_eq!(r.fs.first_read.load(SeqCst), 512 * 1024);
        assert_eq!(bytes(&k, &n), r.fs.bytes(&f.path));
    }

    #[test]
    fn a_full_phone_and_a_server_that_is_away_are_said() {
        let r = Rig::new();
        r.there.store(false, SeqCst);
        let k = r.keep();
        k.add(vec![r.a(1), r.a(2)]);
        assert_eq!(state(&k), (2, 0, Some(Stuck::Away)));
        r.there.store(true, SeqCst);
        r.free.store(1000, SeqCst);
        k.go();
        assert_eq!(state(&k), (2, 0, Some(Stuck::Full)));
        r.free.store(i64::MAX, SeqCst);
        k.go();
        assert_eq!(state(&k), (2, 2, None));
    }

    /// Changed on the server: the old copy plays until the new one is here.
    #[test]
    fn a_changed_song_is_fetched_again() {
        let r = Rig::new();
        let (n, f) = r.a(1);
        let k = r.keep();
        k.add(vec![(n.clone(), f.clone())]);
        r.there.store(false, SeqCst);
        let new = Song {
            title: "New".into(),
            ..r.song(1, 900_000, 9).1
        };
        k.scanned(S, &|_| Some(&new));
        assert_eq!(bytes(&k, &n).len(), 1_300_000);
        assert!(k.has(&n));
        r.there.store(true, SeqCst);
        k.go();
        assert_eq!(bytes(&k, &n).len(), 900_000);
        assert_eq!(k.entry(&n).unwrap().title, "New");
        assert_eq!(r.songs_there(), 1);
    }

    #[test]
    fn a_song_the_server_dropped_stays_only_when_it_is_here() {
        let r = Rig::new();
        let ((a, fa), (b, fb)) = (r.a(1), r.a(2));
        r.fs.remove(&fb.path);
        let k = r.keep();
        k.add(vec![(a.clone(), fa.clone()), (b.clone(), fb)]);
        assert_eq!((k.now().1.wanted, k.now().1.saved), (2, 1));
        k.scanned(S, &|_| None);
        assert!(k.wanted(&a) && !k.wanted(&b));
        assert_eq!(k.gone(S, &|_| false), [fa]);
        assert_eq!(state(&k), (1, 1, None));
    }

    #[test]
    fn only_songs_are_taken_for_songs() {
        assert_eq!(song_file("0a1b2c3d.00ff-5-1300"), Some(("0a1b2c3d.00ff", 1300)));
        assert_eq!(song_file("0a1b2c3d.00ff--5-1300"), Some(("0a1b2c3d.00ff", 1300)));
        for n in [
            "list.json",
            "0a1b2c3d.00ff-5-1300.part",
            "0a1b2c3d.00ff.lrc",
            "0a1b2c3.0-5-1",
            "0a1b2c3d.zz-5-1",
        ] {
            assert_eq!(song_file(n), None, "{n}");
        }
    }
}
