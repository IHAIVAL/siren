//! The play cache (docs/NETWORK_SOURCES_PLAN.md 6): the playing song and the one after it are copied whole into a folder
//! while the first one plays, so Wi-Fi may drop and a song heard again needs no server. At most `limit` bytes (0: off); the
//! songs not heard for longest go first. Only files of the user's own servers come here, never a YouTube Music stream.
//!
//! A song is kept as "<server>.<key>-<modified>-<size>": one changed on its server is not the kept one any more.

use super::fs::{Asked, Folder, Kind};
use super::range::{BACKOFF_MS, Pause, TRIES};
use super::{Runner, locked};
use siren_sync::servers::File as Song;
use std::collections::{HashMap, HashSet};
use std::fs::{self, File};
use std::io::{Read, Seek, SeekFrom, Write};
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicI64, Ordering::*};
use std::sync::{Arc, Mutex, MutexGuard};
use std::time::{Duration, SystemTime};

pub(super) const PART: &str = ".part";
pub(super) const BLOCK: usize = 512 * 1024;
/// Left free on the phone.
const SPARE: i64 = 300 << 20;

pub(super) type Number = Box<dyn Fn() -> i64 + Send + Sync>;
/// A song's server's reader; None: not to be had.
type Reader = Arc<dyn Fn() -> Option<Arc<dyn Folder>> + Send + Sync>;

/// A song to copy.
#[derive(Clone)]
pub(super) struct Want {
    /// "<server>.<key>"
    pub net: String,
    pub file: Song,
    pub fs: Reader,
}

pub(super) struct Cache {
    pub dir: PathBuf,
    pub limit: Number,
    /// Copies one song at a time.
    pub run: Runner,
    pub clock: Number,
    pub free: Number,
    pub pause: Pause,
    /// A song came into the cache or left it.
    pub tell: Box<dyn Fn() + Send + Sync>,
    pub state: Mutex<State>,
}

#[derive(Default)]
pub(super) struct State {
    /// The kept songs' file names, so that no list asks the storage for every row.
    names: HashSet<String>,
    wanted: Vec<Want>,
    /// The songs half copied, by their file names.
    fills: HashMap<String, Arc<Fill>>,
}

struct Fill {
    part: PathBuf,
    written: AtomicI64,
}

pub(super) fn name(net: &str, f: &Song) -> String {
    format!("{net}-{}-{}", f.modified, f.size)
}

pub(super) fn len(p: &Path) -> Option<i64> {
    fs::metadata(p).ok().map(|m| m.len() as i64)
}

pub(super) fn files_in(dir: &Path) -> Vec<(String, PathBuf)> {
    let Ok(l) = fs::read_dir(dir) else {
        return Vec::new();
    };
    l.flatten()
        .map(|e| (e.file_name().to_string_lossy().into_owned(), e.path()))
        .collect()
}

/// `len` bytes of a file from `from` on; None when they are not all there.
pub(super) fn bytes_of(p: &Path, from: i64, len: usize) -> Option<Vec<u8>> {
    let mut f = File::open(p).ok()?;
    f.seek(SeekFrom::Start(u64::try_from(from).ok()?)).ok()?;
    let mut b = vec![0; len];
    f.read_exact(&mut b).ok()?;
    Some(b)
}

impl Cache {
    fn state(&self) -> MutexGuard<'_, State> {
        locked(&self.state)
    }

    /// Takes away what an earlier run left half copied.
    pub fn tidy(self: &Arc<Self>) {
        self.later(|me| {
            for (n, p) in files_in(&me.dir) {
                if n.ends_with(PART) {
                    let _ = fs::remove_file(p);
                }
            }
            me.trim();
            me.changed();
        });
    }

    fn later(self: &Arc<Self>, f: impl FnOnce(&Arc<Self>) + Send + 'static) {
        let me = self.clone();
        (self.run)(Box::new(move || f(&me)));
    }

    /// Whether the whole song is on the phone, without asking the storage.
    pub fn has(&self, net: &str, f: &Song) -> bool {
        self.state().names.contains(&name(net, f))
    }

    /// When the kept file of `net` was last changed where it came from, and its size, without asking the storage.
    pub fn kept_as(&self, net: &str) -> Option<(i64, i64)> {
        let s = self.state();
        let figures = |n: &String| {
            let (modified, size) = n.strip_prefix(net)?.strip_prefix('-')?.rsplit_once('-')?;
            Some((modified.parse().ok()?, size.parse().ok()?))
        };
        s.names.iter().find_map(figures)
    }

    fn changed(&self) {
        let names = self.kept().into_iter().map(|k| k.0).collect();
        self.state().names = names;
        (self.tell)();
    }

    /// The whole song on the phone, or None.
    pub fn whole(&self, net: &str, f: &Song) -> Option<PathBuf> {
        let p = self.dir.join(name(net, f));
        (f.size > 0 && len(&p) == Some(f.size)).then_some(p)
    }

    /// Hands the whole song over to `to` (it is to stay on the phone); false when it isn't here.
    pub fn hand_over(&self, net: &str, f: &Song, to: &Path) -> bool {
        let Some(k) = self.whole(net, f) else {
            return false;
        };
        let moved = fs::rename(k, to).is_ok();
        if moved {
            self.changed();
        }
        moved
    }

    fn heard(&self, p: &Path) {
        let at = SystemTime::UNIX_EPOCH + Duration::from_millis((self.clock)().max(0) as u64);
        let _ = File::options().write(true).open(p).and_then(|f| f.set_modified(at));
    }

    /// The kept song for the player (it now counts as just heard), or None.
    pub fn open(&self, net: &str, f: &Song) -> Option<File> {
        let k = self.whole(net, f)?;
        self.heard(&k);
        File::open(k).ok()
    }

    /// `len` bytes of a song from `from` on, if they are here already (a song still being copied: its first part).
    pub fn read(&self, net: &str, f: &Song, from: i64, len: usize) -> Option<Vec<u8>> {
        let part = || {
            let s = self.state();
            let fill = s.fills.get(&name(net, f))?;
            (fill.written.load(SeqCst) >= from + len as i64).then(|| fill.part.clone())
        };
        bytes_of(&self.whole(net, f).or_else(part)?, from, len)
    }

    /// The songs to have here now, the playing one first; a copy of any other stops.
    pub fn want(self: &Arc<Self>, l: Vec<Want>) {
        self.state().wanted.clone_from(&l);
        for w in l {
            self.later(move |me| me.fill(&w));
        }
    }

    /// The server is back: what was wanted and isn't here is copied on from where it stopped.
    pub fn again(self: &Arc<Self>) {
        let l = self.state().wanted.clone();
        self.want(l);
    }

    fn is_wanted(&self, n: &str) -> bool {
        self.state().wanted.iter().any(|w| name(&w.net, &w.file) == n)
    }

    fn drop_fill(&self, n: &str) {
        let f = self.state().fills.remove(n);
        if let Some(f) = f {
            let _ = fs::remove_file(&f.part);
        }
    }

    fn fill(&self, w: &Want) {
        let n = name(&w.net, &w.file);
        // (what is left of songs no longer wanted)
        let old: Vec<String> = {
            let s = self.state();
            let wanted: HashSet<String> = s.wanted.iter().map(|w| name(&w.net, &w.file)).collect();
            s.fills.keys().filter(|k| !wanted.contains(*k)).cloned().collect()
        };
        for k in old {
            self.drop_fill(&k);
        }
        let size = w.file.size;
        if !self.is_wanted(&n) || size <= 0 || size > (self.limit)() || self.whole(&w.net, &w.file).is_some() {
            return;
        }
        let _ = fs::create_dir_all(&self.dir);
        let had = self.state().fills.get(&n).cloned();
        let out = had.unwrap_or_else(|| {
            let f = Arc::new(Fill {
                part: self.dir.join(format!("{n}{PART}")),
                written: AtomicI64::new(0),
            });
            let _ = fs::remove_file(&f.part);
            self.state().fills.insert(n.clone(), f.clone());
            f
        });
        if (self.free)() < size - out.written.load(SeqCst) + SPARE {
            return;
        }
        let Some(from) = (w.fs)() else {
            return;
        };
        let read = |at: i64, b: &mut [u8]| from.read(&w.file.path, at, b);
        match copy(&read, &w.file, &out.part, &out.written, &self.pause, &|| {
            self.is_wanted(&n)
        }) {
            Copied::Whole => {}
            // (kept as far as it came: [`Cache::again`] goes on from there)
            Copied::Stopped | Copied::Lost(_) => return,
            // (another file by now, or the phone's storage: nothing kept of it)
            Copied::Shorter | Copied::NoRoom => return self.drop_fill(&n),
        }
        // (an older version of the same song goes)
        let older = format!("{}-", w.net);
        for (k, p) in files_in(&self.dir) {
            if k.starts_with(&older) && p != out.part {
                let _ = fs::remove_file(p);
            }
        }
        let to = self.dir.join(&n);
        if fs::rename(&out.part, &to).is_ok() {
            self.heard(&to);
        } else {
            let _ = fs::remove_file(&out.part);
        }
        self.state().fills.remove(&n);
        self.trim();
        self.changed();
    }

    /// Down to the limit: the songs not heard for longest go first, the wanted ones last.
    fn trim(&self) {
        let keep: HashSet<String> = self.state().wanted.iter().map(|w| name(&w.net, &w.file)).collect();
        let mut l: Vec<_> = self
            .kept()
            .into_iter()
            .filter_map(|(n, p)| {
                let m = fs::metadata(&p).ok()?;
                Some((keep.contains(&n), m.modified().ok()?, m.len() as i64, p))
            })
            .collect();
        l.sort();
        let mut sum: i64 = l.iter().map(|f| f.2).sum();
        let most = (self.limit)();
        for (_, _, len, p) in l {
            if sum <= most {
                break;
            }
            sum -= len;
            let _ = fs::remove_file(p);
        }
    }

    fn kept(&self) -> Vec<(String, PathBuf)> {
        let mut l = files_in(&self.dir);
        l.retain(|f| !f.0.ends_with(PART));
        l
    }

    /// The bytes the kept songs take.
    pub fn used(&self) -> i64 {
        self.kept().iter().filter_map(|f| len(&f.1)).sum()
    }

    /// The limit was changed.
    pub fn limit_changed(self: &Arc<Self>) {
        self.later(|me| {
            me.trim();
            me.changed();
        });
    }

    /// Every kept song goes (`server`: only that one's).
    pub fn clear(self: &Arc<Self>, server: Option<&str>) {
        let pre = server.map_or(String::new(), |s| format!("{s}."));
        self.state().wanted.retain(|w| !w.net.starts_with(&pre));
        self.later(move |me| {
            let old: Vec<String> = me
                .state()
                .fills
                .keys()
                .filter(|k| k.starts_with(&pre))
                .cloned()
                .collect();
            for k in old {
                me.drop_fill(&k);
            }
            for (n, p) in me.kept() {
                if n.starts_with(&pre) {
                    let _ = fs::remove_file(p);
                }
            }
            me.changed();
        });
    }
}

/// How a copy ended.
pub(super) enum Copied {
    Whole,
    /// Not wanted any more.
    Stopped,
    Lost(Kind),
    /// Shorter than the scan said: another file by now.
    Shorter,
    /// The phone's storage took no more.
    NoRoom,
}

/// Copies a song's file into `part` from `written` on, a block at a time; `read`: its bytes from a place on.
pub(super) fn copy(
    read: &dyn Fn(i64, &mut [u8]) -> Asked<usize>,
    f: &Song,
    part: &Path,
    written: &AtomicI64,
    pause: &Pause,
    wanted: &dyn Fn() -> bool,
) -> Copied {
    let open = || {
        let mut o = File::options().create(true).write(true).truncate(false).open(part)?;
        o.seek(SeekFrom::Start(written.load(SeqCst) as u64))?;
        std::io::Result::Ok(o)
    };
    let Ok(mut out) = open() else {
        return Copied::NoRoom;
    };
    let mut b = vec![0; BLOCK];
    let mut tries = 0;
    loop {
        let at = written.load(SeqCst);
        if at >= f.size {
            return Copied::Whole;
        }
        if !wanted() {
            return Copied::Stopped;
        }
        let most = b.len().min(usize::try_from(f.size - at).unwrap_or(usize::MAX));
        match read(at, &mut b[..most]) {
            Err(e) => {
                tries += 1;
                if tries >= TRIES || matches!(e.kind, Kind::NoFolder | Kind::SignIn) {
                    return Copied::Lost(e.kind);
                }
                pause(BACKOFF_MS * u64::from(tries));
            }
            Ok(0) => return Copied::Shorter,
            Ok(n) => {
                if out.write_all(&b[..n]).is_err() {
                    return Copied::NoRoom;
                }
                written.store(at + n as i64, SeqCst);
                tries = 0;
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::super::fake::{Fake, Later, now};
    use super::super::range::{Range, Way};
    use super::*;
    use siren_store::Scratch;
    use std::sync::atomic::AtomicU32;

    struct Rig {
        fs: Arc<Fake>,
        limit: Arc<AtomicI64>,
        time: Arc<AtomicI64>,
        free: Arc<AtomicI64>,
        jobs: Later,
        dir: PathBuf,
        c: Arc<Cache>,
        _s: Scratch,
    }

    fn rig() -> Rig {
        let s = Scratch::new("netcache");
        let dir = s.path("netcache");
        let (limit, time) = (
            Arc::new(AtomicI64::new(10_000_000)),
            Arc::new(AtomicI64::new(1_000_000_000)),
        );
        let free = Arc::new(AtomicI64::new(i64::MAX));
        let jobs = Later::default();
        let c = cache(&dir, &limit, &time, &free, &jobs);
        Rig {
            fs: Arc::default(),
            limit,
            time,
            free,
            jobs,
            dir,
            c,
            _s: s,
        }
    }

    fn cache(
        dir: &Path,
        limit: &Arc<AtomicI64>,
        time: &Arc<AtomicI64>,
        free: &Arc<AtomicI64>,
        jobs: &Later,
    ) -> Arc<Cache> {
        let number = |n: &Arc<AtomicI64>| -> Number {
            let n = n.clone();
            Box::new(move || n.load(SeqCst))
        };
        Arc::new(Cache {
            dir: dir.into(),
            limit: number(limit),
            run: jobs.runner(),
            clock: number(time),
            free: number(free),
            pause: Arc::new(|_| {}),
            tell: Box::new(|| {}),
            state: Mutex::default(),
        })
    }

    impl Rig {
        fn song(&self, key: &str, size: usize, modified: i64) -> Want {
            let path = format!("{key}.flac");
            let seed = key.as_bytes()[0] as usize;
            self.fs
                .put(&path, (0..size).map(|i| (i * 7 + seed) as u8).collect(), modified);
            let fs = self.fs.clone();
            Want {
                net: format!("0a1b2c3d.{key}"),
                file: Song {
                    key: key.into(),
                    path,
                    size: size as i64,
                    modified,
                    ..Song::default()
                },
                fs: Arc::new(move || Some(fs.clone())),
            }
        }
        fn has(&self, w: &Want) -> bool {
            self.c.has(&w.net, &w.file) && self.c.whole(&w.net, &w.file).is_some()
        }
        fn want(&self, l: &[&Want]) {
            self.c.want(l.iter().map(|w| (*w).clone()).collect());
        }
        fn later(&self, ms: i64) {
            self.time.fetch_add(ms, SeqCst);
        }
        fn there(&self) -> usize {
            files_in(&self.dir).len()
        }
    }

    #[test]
    fn the_playing_song_and_the_next_are_kept_whole() {
        let r = rig();
        let (a, b) = (r.song("a", 700_000, 5), r.song("b", 700_000, 5));
        r.want(&[&a, &b]);
        r.jobs.run();
        assert!(r.has(&a) && r.has(&b));
        // (read with the server gone)
        r.fs.down.store(true, SeqCst);
        assert_eq!(r.c.read(&a.net, &a.file, 0, 700_000), Some(r.fs.bytes("a.flac")));
        let f = r.c.open(&a.net, &a.file).unwrap();
        assert_eq!(f.metadata().unwrap().len(), 700_000);
        assert_eq!(
            r.c.read(&a.net, &a.file, 600_000, 50).unwrap(),
            r.fs.bytes("a.flac")[600_000..600_050]
        );
        assert_eq!(r.c.read(&a.net, &a.file, 700_000, 50), None);
        assert_eq!(r.c.used(), 1_400_000);
    }

    #[test]
    fn the_songs_not_heard_for_longest_go_first() {
        let r = rig();
        r.limit.store(1_500_000, SeqCst);
        let l = ["a", "b", "c"].map(|k| r.song(k, 700_000, 5));
        for w in &l[..2] {
            r.want(&[w]);
            r.jobs.run();
            r.later(10_000);
        }
        // (a is heard again: b is the older one now)
        r.c.open(&l[0].net, &l[0].file).unwrap();
        r.later(10_000);
        r.want(&[&l[2]]);
        r.jobs.run();
        assert_eq!([r.has(&l[0]), r.has(&l[1]), r.has(&l[2])], [true, false, true]);
    }

    #[test]
    fn off_keeps_nothing_and_a_smaller_limit_takes_effect_at_once() {
        let r = rig();
        let (a, b) = (r.song("a", 700_000, 5), r.song("b", 700_000, 5));
        r.want(&[&a]);
        r.jobs.run();
        r.later(10_000);
        r.want(&[&b]);
        r.jobs.run();
        r.limit.store(800_000, SeqCst);
        r.c.limit_changed();
        r.jobs.run();
        assert!(!r.has(&a) && r.has(&b));
        r.limit.store(0, SeqCst);
        r.c.limit_changed();
        r.jobs.run();
        assert_eq!(r.c.used(), 0);
        r.want(&[&a]);
        r.jobs.run();
        assert!(!r.has(&a));
    }

    #[test]
    fn a_copy_that_breaks_goes_on_where_it_stopped() {
        let r = rig();
        let a = r.song("a", 2_000_000, 5);
        r.fs.cut_at.store(1_000_000, SeqCst);
        r.want(&[&a]);
        r.jobs.run();
        assert!(!r.has(&a));
        // (what came can be played; what didn't is asked of the server)
        assert_eq!(
            r.c.read(&a.net, &a.file, 0, 1000).unwrap(),
            r.fs.bytes("a.flac")[..1000]
        );
        assert_eq!(r.c.read(&a.net, &a.file, 1_900_000, 1000), None);
        r.fs.cut_at.store(i64::MAX, SeqCst);
        let before = r.fs.reads.load(SeqCst);
        r.c.again();
        r.jobs.run();
        assert!(r.has(&a));
        assert_eq!(r.fs.reads.load(SeqCst) - before, 2, "only the rest is read");
        assert_eq!(r.c.read(&a.net, &a.file, 0, 2_000_000), Some(r.fs.bytes("a.flac")));
    }

    #[test]
    fn a_song_skipped_is_not_copied() {
        let r = rig();
        let (a, b) = (r.song("a", 700_000, 5), r.song("b", 700_000, 5));
        r.want(&[&a]);
        r.want(&[&b]);
        r.jobs.run();
        assert!(!r.has(&a) && r.has(&b));
        assert_eq!(
            files_in(&r.dir).iter().map(|f| f.0.clone()).collect::<Vec<_>>(),
            [name(&b.net, &b.file)]
        );
    }

    #[test]
    fn a_song_changed_on_the_server_is_copied_again() {
        let r = rig();
        let old = r.song("a", 700_000, 5);
        r.want(&[&old]);
        r.jobs.run();
        let new = r.song("a", 600_000, 9);
        assert!(!r.has(&new));
        r.want(&[&new]);
        r.jobs.run();
        assert!(r.has(&new));
        assert_eq!(r.there(), 1);
    }

    #[test]
    fn a_full_phone_is_left_alone() {
        let r = rig();
        r.free.store(100_000_000, SeqCst);
        let a = r.song("a", 700_000, 5);
        r.want(&[&a]);
        r.jobs.run();
        assert!(!r.has(&a));
    }

    #[test]
    fn a_server_taken_away_takes_its_songs() {
        let r = rig();
        let a = r.song("a", 700_000, 5);
        r.want(&[&a]);
        r.jobs.run();
        r.c.clear(Some("ffffffff"));
        r.jobs.run();
        assert!(r.has(&a));
        r.c.clear(Some("0a1b2c3d"));
        r.jobs.run();
        assert!(!r.has(&a));
        assert_eq!(r.c.used(), 0);
    }

    #[test]
    fn the_next_start_knows_what_is_kept() {
        let mut r = rig();
        let a = r.song("a", 700_000, 5);
        r.want(&[&a]);
        r.jobs.run();
        fs::write(r.dir.join("0a1b2c3d.b-5-9.part"), "half").unwrap();
        r.c = cache(&r.dir, &r.limit, &r.time, &r.free, &r.jobs);
        assert!(!r.c.has(&a.net, &a.file));
        r.c.tidy();
        r.jobs.run();
        assert!(r.has(&a));
        assert_eq!(r.there(), 1);
    }

    #[test]
    fn the_player_reads_on_from_the_copy_when_the_server_goes() {
        let r = rig();
        let a = r.song("a", 1_000_000, 5);
        r.want(&[&a]);
        r.jobs.run();
        r.fs.down.store(true, SeqCst);
        let lost = Arc::new(AtomicU32::new(0));
        let way = || {
            let n = lost.clone();
            Way {
                chunk: 100_000,
                ahead: 0,
                pause: Arc::new(|_| {}),
                lost: Box::new(move |_| {
                    n.fetch_add(1, SeqCst);
                }),
                ..Way::play()
            }
        };
        let (c, w) = (r.c.clone(), a.clone());
        let kept = Way {
            kept: Box::new(move |from, len| c.read(&w.net, &w.file, from, len)),
            ..way()
        };
        let range = Range::new(r.fs.clone(), "a.flac", 1_000_000, now(), kept);
        assert_eq!(range.read(500_000, &mut [0; 100]), Ok(100));
        assert_eq!(lost.load(SeqCst), 0);
        let none = Range::new(r.fs.clone(), "a.flac", 1_000_000, now(), way());
        assert!(none.read(0, &mut [0; 100]).is_err());
        assert_eq!(lost.load(SeqCst), 1);
    }
}
