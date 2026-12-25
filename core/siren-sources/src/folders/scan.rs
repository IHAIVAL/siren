//! The two-step scan of one server (docs/NETWORK_SOURCES_PLAN.md 5.1).
//!
//! 1. [`Scanner::list`]: the chosen folders are walked; every music file's path, size and time is kept. Files seen before keep
//!    their key and tags when they did not change; a file that vanished and one that appeared with the same name and size are
//!    the same song moved (its key, so its lyrics and likes, go with it). A chosen folder that had songs and shows none is
//!    most likely a disk that is not connected: its songs stay until that is sure ([`Scanner::new`]).
//! 2. [`Scanner::tag`]: the files not read yet get their tags, one at a time; a new file whose tags, size and length match a
//!    vanished one takes that one's key too (a renamed file). `progress` is told after each batch so the songs show as they
//!    come.

use super::fs::{Asked, Entry, Failure, Folder, Kind, join, last, parent};
use super::names;
use siren_sync::servers::{File, Index};
use siren_text::{is_blank, trim};
use std::collections::{BTreeMap, HashMap, HashSet, VecDeque};

/// Folders walked at most this deep below a root, and at most this many files (a whole disk picked by mistake).
const DEPTH: u32 = 16;
const FILES: usize = 200_000;
/// A file the phone's reader fails on this many times has no tags (its names stand); until then the next scan tries it again.
const READ_MAX: i32 = 3;
/// This many songs in a row that the connection broke on: the server is gone.
const LOST_MAX: u32 = 3;
/// How many songs' tags are read before they are shown.
pub const BATCH: usize = 25;
/// A chosen folder that has been without its songs for this long has none.
const GONE_MS: i64 = 24 * 3600 * 1000;

/// A file's tags as read from its first bytes. Blank and 0: not in the tags.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Tags {
    pub title: String,
    pub artist: String,
    pub album: String,
    pub album_artist: String,
    pub track: i32,
    pub disc: i32,
    pub duration_ms: i64,
}

#[derive(Default)]
pub struct Scanner {
    /// The user asked for this scan: what the last one said is empty ([`Index::emptied`]) and still is, is.
    sure: bool,
    /// Keys of songs kept though their folder is empty: there is nothing to read of them now.
    held: HashSet<String>,
    /// Files of the last index that [`Scanner::list`] did not find again: a renamed one may still be matched to them.
    vanished: Vec<File>,
    /// Keys made for files seen for the first time (only those may turn out to be a renamed one).
    fresh: HashSet<String>,
}

/// Folders as the user picked them, the way [`Entry::path`] is written.
fn cleaned(roots: &[String]) -> Vec<String> {
    roots.iter().map(|r| siren_sync::servers::clean_path(r)).collect()
}

fn inside(path: &str, dir: &str) -> bool {
    path.strip_prefix(dir).is_some_and(|rest| rest.starts_with('/'))
}

/// A song's path without its ending, for the words beside it.
fn stem(path: &str) -> String {
    join(parent(path), &names::stem(last(path)).to_lowercase())
}

fn new_key(path: &str, used: &mut HashSet<String>) -> String {
    let mut k = names::hash(path);
    let mut n = 1;
    while used.contains(&k) {
        k = names::hash(&format!("{path}#{n}"));
        n += 1;
    }
    used.insert(k.clone());
    k
}

impl Scanner {
    pub fn new(sure: bool) -> Scanner {
        Scanner {
            sure,
            ..Scanner::default()
        }
    }

    /// Step 1. Fails when a root cannot be read, or the server is lost on the way (what was found before stays, nothing is
    /// taken for gone), or turns the account away. A sub-folder that is closed to this account is passed over; one that cannot be read for another
    /// reason keeps what the last scan found in it. `now` in ms.
    pub fn list(
        &mut self,
        fs: &dyn Folder,
        roots: &[String],
        old: &Index,
        now: &dyn Fn() -> i64,
        cancel: &dyn Fn() -> bool,
    ) -> Asked<Index> {
        let mut found: Vec<Entry> = Vec::new();
        let mut covers = BTreeMap::new();
        let mut words: HashMap<String, String> = HashMap::new();
        let mut seen = HashSet::new();
        let mut unread: Vec<String> = Vec::new();
        let roots = cleaned(roots);
        let mut walked = Vec::new();
        for (n, root) in roots.iter().enumerate() {
            // (a root inside another root is walked once)
            if roots[..n].contains(root) || roots.iter().any(|r| r != root && (r.is_empty() || inside(root, r))) {
                continue;
            }
            walked.push(root);
            let mut stack = vec![(root.clone(), 0)];
            let mut first = true;
            while found.len() < FILES
                && let Some((dir, depth)) = stack.pop()
            {
                if cancel() {
                    return Err(Failure::broken("cancelled"));
                }
                if !seen.insert(dir.clone()) {
                    continue;
                }
                let mut l = match fs.list(&dir) {
                    Ok(l) => l,
                    Err(e) if first => return Err(e),
                    // (the account is turned away from now on: that says nothing of this folder)
                    Err(e) if fs.refused() => return Err(e),
                    Err(e) if matches!(e.kind, Kind::NoFolder | Kind::SignIn) => continue,
                    Err(_) => {
                        // (this folder, or the whole server: asked for what worked a moment ago)
                        fs.list(root)?;
                        unread.push(dir);
                        continue;
                    }
                };
                first = false;
                let mut images = Vec::new();
                l.sort_by(|a, b| a.name.encode_utf16().cmp(b.name.encode_utf16()));
                for e in l {
                    if e.dir {
                        if !names::skip_dir(&e.name) && depth < DEPTH {
                            stack.push((e.path, depth + 1));
                        }
                    } else if names::is_audio(&e.name) {
                        found.push(e);
                    } else if names::is_image(&e.name) {
                        images.push(e.name);
                    } else if names::is_lyrics(&e.name) {
                        words.insert(stem(&e.path), e.path);
                    }
                }
                if let Some(c) = names::cover(&images) {
                    covers.insert(dir.clone(), join(&dir, c));
                }
            }
        }
        let beside = |path: &str| words.get(&stem(path)).cloned().unwrap_or_default();
        let by_path: HashMap<&str, &File> = old.files.iter().map(|f| (&*f.path, f)).collect();
        let mut keep: HashSet<String> = HashSet::new();
        let mut out = Vec::with_capacity(found.len());
        let mut fresh = Vec::new();
        for e in found {
            let Some(o) = by_path.get(&*e.path) else {
                fresh.push(e);
                continue;
            };
            keep.insert(o.key.clone());
            let lrc = beside(&e.path);
            out.push(if o.size == e.size && o.modified == e.modified {
                File { lrc, ..(*o).clone() }
            } else {
                File {
                    key: o.key.clone(),
                    path: e.path,
                    size: e.size,
                    modified: e.modified,
                    added: o.added,
                    lrc,
                    ..File::default()
                }
            });
        }
        if !unread.is_empty() {
            for o in &old.files {
                if !keep.contains(&o.key) && unread.iter().any(|d| inside(&o.path, d)) {
                    keep.insert(o.key.clone());
                    out.push(o.clone());
                }
            }
            for (d, c) in &old.covers {
                if unread.iter().any(|u| d == u || inside(d, u)) {
                    covers.entry(d.clone()).or_insert_with(|| c.clone());
                }
            }
        }
        // (moved: the same file name and size as one that is gone)
        let mut gone: HashMap<(String, i64), VecDeque<&File>> = HashMap::new();
        for o in &old.files {
            if !keep.contains(&o.key) {
                gone.entry((last(&o.path).into(), o.size)).or_default().push_back(o);
            }
        }
        let added = now() / 1000;
        let mut used = keep;
        let mut made = HashSet::new();
        for e in fresh {
            let lrc = beside(&e.path);
            if let Some(m) = gone.get_mut(&(e.name.clone(), e.size)).and_then(VecDeque::pop_front) {
                used.insert(m.key.clone());
                out.push(File {
                    path: e.path,
                    modified: e.modified,
                    lrc,
                    ..m.clone()
                });
                continue;
            }
            let key = new_key(&e.path, &mut used);
            made.insert(key.clone());
            out.push(File {
                key,
                path: e.path,
                size: e.size,
                modified: e.modified,
                added,
                lrc,
                ..File::default()
            });
        }
        let mut gone: HashMap<&str, &File> = gone.values().flatten().map(|f| (&*f.key, *f)).collect();
        // (the whole of a chosen folder: its disk is not there, or the songs were all taken away)
        let mut emptied = BTreeMap::new();
        for root in walked {
            let within = |p: &str| root.is_empty() || p == root || inside(p, root);
            if out.iter().any(|f| within(&f.path)) || !gone.values().any(|f| within(&f.path)) {
                continue;
            }
            let at = now();
            let since = old.emptied.get(root).copied().filter(|s| *s <= at);
            if since.is_some_and(|s| self.sure || at - s >= GONE_MS) {
                continue;
            }
            emptied.insert(root.clone(), since.unwrap_or(at));
            for f in old.files.iter().filter(|f| within(&f.path)) {
                if gone.remove(&*f.key).is_some() && used.insert(f.key.clone()) {
                    self.held.insert(f.key.clone());
                    out.push(f.clone());
                }
            }
            for (d, c) in old.covers.iter().filter(|c| within(c.0)) {
                covers.entry(d.clone()).or_insert_with(|| c.clone());
            }
        }
        let still: HashSet<&str> = gone.into_keys().collect();
        self.vanished = old.files.iter().filter(|f| still.contains(&*f.key)).cloned().collect();
        self.fresh = made;
        // (no scan of what is there: the next start scans again, and finds the disk when it is back)
        let scanned = if emptied.is_empty() { now() } else { old.scanned };
        Ok(Index {
            files: out,
            covers,
            scanned,
            emptied,
        })
    }

    /// Step 2: the files of `index` not read yet get their tags from `tags` (None: the phone's reader failed on it; an error:
    /// the connection broke); `progress` gets the index so far after every [`BATCH`] files. Stops when `cancel` says so. A
    /// file the connection broke on stays unread for the next scan; after [`LOST_MAX`] of those in a row the server is gone:
    /// `progress` gets what there is, and it fails.
    pub fn tag(
        &mut self,
        index: &mut Index,
        tags: &dyn Fn(&Entry) -> Asked<Option<Tags>>,
        cancel: &dyn Fn() -> bool,
        progress: &mut dyn FnMut(&Index),
    ) -> Asked<()> {
        let mut used: HashSet<String> = index.files.iter().map(|f| f.key.clone()).collect();
        let (mut n, mut lost) = (0, 0);
        // (the phone's reader failed on it, which may be the reader's own trouble and not the file's: once more at the end)
        let mut again: Vec<usize> = Vec::new();
        let mut at = 0;
        while at < index.files.len() + again.len() {
            let i = if at < index.files.len() {
                at
            } else {
                again[at - index.files.len()]
            };
            at += 1;
            let f = &index.files[i];
            if f.tagged || self.held.contains(&f.key) {
                continue;
            }
            if cancel() {
                break;
            }
            let t = match tags(&Entry {
                path: f.path.clone(),
                name: last(&f.path).into(),
                dir: false,
                size: f.size,
                modified: f.modified,
            }) {
                Ok(t) => t,
                Err(e) => {
                    lost += 1;
                    if lost >= LOST_MAX {
                        progress(index);
                        return Err(e);
                    }
                    continue;
                }
            };
            lost = 0;
            let failed = f.failed + 1;
            let f = &mut index.files[i];
            let Some(t) = t else {
                if failed < READ_MAX {
                    f.failed = failed;
                    if at <= index.files.len() {
                        again.push(i);
                    }
                    continue;
                }
                f.tagged = true;
                f.failed = 0;
                n += 1;
                if n % BATCH == 0 {
                    progress(index);
                }
                continue;
            };
            let titled = !is_blank(&t.title);
            f.tagged = true;
            f.failed = 0;
            f.title = trim(&t.title).into();
            f.artist = trim(&t.artist).into();
            f.album = trim(&t.album).into();
            f.album_artist = trim(&t.album_artist).into();
            (f.track, f.disc, f.duration_ms) = (t.track, t.disc, t.duration_ms);
            // (renamed: same size, title, artist and length as one that is gone; only for a file new in this scan)
            if titled && self.fresh.contains(&f.key) {
                let m = self.vanished.iter().position(|v| {
                    v.tagged
                        && v.size == f.size
                        && v.title == f.title
                        && v.artist == f.artist
                        && (v.duration_ms - f.duration_ms).abs() <= 1000
                });
                if let Some(m) = m.filter(|m| !used.contains(&self.vanished[*m].key)) {
                    let m = self.vanished.remove(m);
                    used.remove(&f.key);
                    used.insert(m.key.clone());
                    f.key = m.key;
                    f.added = m.added;
                }
            }
            n += 1;
            if n % BATCH == 0 {
                progress(index);
            }
        }
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::super::fake::Fake;
    use super::*;
    use std::cell::{Cell, RefCell};
    use std::sync::atomic::Ordering::*;

    const NOW: i64 = 1_000_000;

    fn never() -> bool {
        false
    }

    fn tags_of(e: &Entry) -> Tags {
        Tags {
            title: format!("T:{}", names::stem(&e.name)),
            artist: "Artist".into(),
            album: "Album".into(),
            duration_ms: e.size * 10,
            ..Tags::default()
        }
    }

    fn server() -> Fake {
        let f = Fake::default();
        for (p, n) in [
            ("Music/Artist/Album/01 - One.flac", 100),
            ("Music/Artist/Album/02 - Two.flac", 200),
            ("Music/Artist/Album/cover.jpg", 10),
            ("Music/Artist/Album/notes.txt", 5),
            ("Music/.hidden/x.mp3", 5),
            ("Music/@eaDir/y.mp3", 5),
            ("Other/z.mp3", 5),
        ] {
            f.put(p, vec![0; n], 1000);
        }
        f
    }

    fn put(f: &Fake, path: &str) {
        f.put(path, vec![0; 1000], 1000);
    }

    /// A scan of the server, and which files were read for it.
    struct Rig {
        roots: Vec<String>,
        read: RefCell<Vec<String>>,
        now: Cell<i64>,
    }

    fn rig(roots: &[&str]) -> Rig {
        Rig {
            roots: roots.iter().map(|r| (*r).into()).collect(),
            read: RefCell::default(),
            now: Cell::new(NOW),
        }
    }

    impl Rig {
        fn list(&self, fs: &Fake, old: &Index) -> Asked<(Scanner, Index)> {
            let mut s = Scanner::default();
            let i = s.list(fs, &self.roots, old, &|| self.now.get(), &never)?;
            Ok((s, i))
        }

        fn scan(&self, fs: &Fake, old: &Index) -> Index {
            let (mut s, mut i) = self.list(fs, old).unwrap();
            let read = |e: &Entry| {
                self.read.borrow_mut().push(e.path.clone());
                Ok(Some(tags_of(e)))
            };
            s.tag(&mut i, &read, &never, &mut |_| {}).unwrap();
            i
        }

        fn was_read(&self) -> Vec<String> {
            let mut l = self.read.take();
            l.sort();
            l
        }
    }

    fn paths(i: &Index) -> Vec<&str> {
        let mut l: Vec<_> = i.files.iter().map(|f| &*f.path).collect();
        l.sort_unstable();
        l
    }

    fn at<'a>(i: &'a Index, end: &str) -> &'a File {
        let mut l = i.files.iter().filter(|f| f.path.ends_with(end));
        let f = l.next().unwrap();
        assert!(l.next().is_none());
        f
    }

    fn tagged(i: &Index) -> Vec<&str> {
        i.files.iter().filter(|f| f.tagged).map(|f| &*f.path).collect()
    }

    #[test]
    fn listing_finds_music_and_covers_only_under_the_roots() {
        let i = rig(&["Music"]).list(&server(), &Index::default()).unwrap().1;
        assert_eq!(
            paths(&i),
            ["Music/Artist/Album/01 - One.flac", "Music/Artist/Album/02 - Two.flac"]
        );
        assert_eq!(i.covers["Music/Artist/Album"], "Music/Artist/Album/cover.jpg");
        assert!(tagged(&i).is_empty());
        assert_eq!((i.scanned, i.files[0].added), (NOW, NOW / 1000));
    }

    #[test]
    fn tags_fill_in() {
        let r = rig(&["Music"]);
        let i = r.scan(&server(), &Index::default());
        assert_eq!(tagged(&i).len(), 2);
        assert_eq!(
            (&*at(&i, "One.flac").title, &*at(&i, "Two.flac").title),
            ("T:01 - One", "T:02 - Two")
        );
        assert_eq!(r.was_read().len(), 2);
    }

    #[test]
    fn a_second_scan_reads_only_new_and_changed_files() {
        let (fs, r) = (server(), rig(&["Music"]));
        let first = r.scan(&fs, &Index::default());
        r.was_read();
        r.now.set(NOW + 60_000);
        fs.put("Music/Artist/Album/03 - Three.flac", vec![0; 300], 1000);
        fs.put("Music/Artist/Album/02 - Two.flac", vec![0; 250], 2000);
        let second = r.scan(&fs, &first);
        assert_eq!(
            r.was_read(),
            ["Music/Artist/Album/02 - Two.flac", "Music/Artist/Album/03 - Three.flac"]
        );
        // (changed, the same song)
        let two = at(&second, "Two.flac");
        assert_eq!((&two.key, two.size), (&at(&first, "Two.flac").key, 250));
        assert_eq!(at(&second, "One.flac").added, at(&first, "One.flac").added);
        assert_eq!(at(&second, "Three.flac").added, (NOW + 60_000) / 1000);
    }

    #[test]
    fn a_moved_file_keeps_its_key() {
        let (fs, r) = (server(), rig(&["Music"]));
        let first = r.scan(&fs, &Index::default());
        r.was_read();
        fs.rename("Music/Artist/Album/01 - One.flac", "Music/Sorted/Album/01 - One.flac");
        let second = r.scan(&fs, &first);
        let one = at(&second, "One.flac");
        assert_eq!(one.path, "Music/Sorted/Album/01 - One.flac");
        assert_eq!(one.key, at(&first, "One.flac").key);
        // (its tags came with it)
        assert!(one.tagged && r.was_read().is_empty());
    }

    #[test]
    fn a_renamed_file_keeps_its_key_once_its_tags_match() {
        let (fs, r) = (Fake::default(), rig(&["Music"]));
        let same = |_: &Entry| {
            Ok(Some(Tags {
                title: "Song".into(),
                duration_ms: 1000,
                ..Tags::default()
            }))
        };
        put(&fs, "Music/a.flac");
        let (mut s, mut first) = r.list(&fs, &Index::default()).unwrap();
        s.tag(&mut first, &same, &never, &mut |_| {}).unwrap();
        fs.rename("Music/a.flac", "Music/b.flac");
        let (mut s, mut second) = r.list(&fs, &first).unwrap();
        // (another name: not known yet)
        assert_ne!(first.files[0].key, second.files[0].key);
        s.tag(&mut second, &same, &never, &mut |_| {}).unwrap();
        assert_eq!(first.files[0].key, second.files[0].key);
        assert_eq!(second.files[0].path, "Music/b.flac");
    }

    #[test]
    fn two_new_files_never_share_a_key() {
        let fs = Fake::default();
        put(&fs, "Music/a.flac");
        put(&fs, "Music/b.flac");
        let i = rig(&["Music"]).list(&fs, &Index::default()).unwrap().1;
        assert_ne!(i.files[0].key, i.files[1].key);
    }

    #[test]
    fn a_root_that_cannot_be_read_fails_the_scan() {
        let fs = server();
        fs.down.store(true, SeqCst);
        let e = rig(&["Music"]).list(&fs, &Index::default()).err().unwrap();
        assert_eq!(e.kind, Kind::Unreachable);
    }

    #[test]
    fn a_sub_folder_that_cannot_be_read_is_passed_over() {
        let fs = server();
        fs.unreadable.lock().unwrap().insert("Music/Artist".into());
        assert!(rig(&["Music"]).list(&fs, &Index::default()).unwrap().1.files.is_empty());
    }

    #[test]
    fn roots_inside_roots_are_walked_once() {
        let i = rig(&["Music", "Music/Artist"])
            .list(&server(), &Index::default())
            .unwrap()
            .1;
        assert_eq!(i.files.len(), 2);
    }

    #[test]
    fn a_stopped_scan_hands_back_what_it_has() {
        let (mut s, mut i) = rig(&["Music"]).list(&server(), &Index::default()).unwrap();
        let n = Cell::new(0);
        let stop = || n.replace(n.get() + 1) >= 1;
        s.tag(&mut i, &|e| Ok(Some(tags_of(e))), &stop, &mut |_| {}).unwrap();
        assert_eq!((tagged(&i).len(), i.files.len()), (1, 2));
    }

    #[test]
    fn progress_comes_in_batches() {
        let fs = Fake::default();
        (0..60).for_each(|i| put(&fs, &format!("Music/{i:02} - S.mp3")));
        let (mut s, mut i) = rig(&["Music"]).list(&fs, &Index::default()).unwrap();
        let mut seen = Vec::new();
        s.tag(&mut i, &|e| Ok(Some(tags_of(e))), &never, &mut |i| {
            seen.push(tagged(i).len())
        })
        .unwrap();
        assert_eq!(seen, [25, 50]);
    }

    /// One of two chosen folders shows nothing: only its songs wait, with their covers, and nothing is read of them.
    #[test]
    fn a_chosen_folder_that_looks_empty_keeps_its_songs() {
        let (fs, r) = (server(), rig(&["Music", "Other"]));
        let first = r.list(&fs, &Index::default()).unwrap().1;
        r.now.set(NOW + 60_000);
        for f in ["01 - One.flac", "02 - Two.flac", "cover.jpg"] {
            fs.remove(&format!("Music/Artist/Album/{f}"));
        }
        fs.remove("Other/z.mp3");
        put(&fs, "Other/new.mp3");
        let second = r.scan(&fs, &first);
        assert_eq!(
            paths(&second),
            [
                "Music/Artist/Album/01 - One.flac",
                "Music/Artist/Album/02 - Two.flac",
                "Other/new.mp3"
            ]
        );
        assert_eq!(second.covers, first.covers);
        assert_eq!(r.was_read(), ["Other/new.mp3"]);
        assert_eq!(second.emptied, BTreeMap::from([("Music".into(), NOW + 60_000)]));
        assert_eq!(second.scanned, first.scanned);
        // (still so a day later)
        r.now.set(NOW + 60_000 + GONE_MS);
        let third = r.scan(&fs, &second);
        assert_eq!(paths(&third), ["Other/new.mp3"]);
        assert!(third.emptied.is_empty() && third.covers.is_empty());
    }

    /// The songs of a folder went to another one: moved, not waited for.
    #[test]
    fn songs_moved_out_of_a_chosen_folder_leave_it_empty() {
        let (fs, r) = (server(), rig(&["Music", "Other"]));
        let first = r.list(&fs, &Index::default()).unwrap().1;
        for f in ["01 - One.flac", "02 - Two.flac"] {
            fs.rename(&format!("Music/Artist/Album/{f}"), &format!("Other/{f}"));
        }
        let second = r.list(&fs, &first).unwrap().1;
        assert_eq!(second.files.len(), 3);
        assert!(second.emptied.is_empty());
        assert_eq!(at(&second, "One.flac").key, at(&first, "One.flac").key);
    }

    /// The Wi-Fi went in the middle of the walk: nothing is taken for gone.
    #[test]
    fn a_server_lost_on_the_way_fails_the_scan() {
        let fs = server();
        put(&fs, "Music/B/x.flac");
        fs.lists_left.store(2, SeqCst);
        let e = rig(&["Music"]).list(&fs, &Index::default()).err().unwrap();
        assert_eq!(e.kind, Kind::Unreachable);
    }

    #[test]
    fn a_folder_that_cannot_be_read_now_keeps_what_was_found_in_it() {
        let (fs, r) = (server(), rig(&["Music"]));
        put(&fs, "Music/B/x.flac");
        let first = r.scan(&fs, &Index::default());
        fs.unreadable.lock().unwrap().insert("Music/Artist/Album".into());
        fs.remove("Music/B/x.flac");
        let second = r.list(&fs, &first).unwrap().1;
        assert_eq!(second.files.len(), 2);
        for f in &second.files {
            assert!(first.files.contains(f));
        }
        assert_eq!(second.covers["Music/Artist/Album"], "Music/Artist/Album/cover.jpg");
    }

    /// A connection that breaks while a song's tags are read says nothing about the song: it is read again another time.
    #[test]
    fn songs_the_connection_broke_on_stay_unread() {
        let (fs, r) = (Fake::default(), rig(&["Music"]));
        (0..10).for_each(|i| fs.put(&format!("Music/{i}.flac"), vec![0; 100 + i], 1000));
        let cut = || Err(Failure::broken("cut"));
        let (mut s, mut a) = r.list(&fs, &Index::default()).unwrap();
        let once = |e: &Entry| {
            if e.name == "3.flac" {
                cut()
            } else {
                Ok(Some(tags_of(e)))
            }
        };
        s.tag(&mut a, &once, &never, &mut |_| {}).unwrap();
        let left: Vec<_> = a.files.iter().filter(|f| !f.tagged).map(|f| &*f.path).collect();
        assert_eq!(left, ["Music/3.flac"]);
        // gone for good: it stops after three, and keeps those read before
        let (mut s, mut b) = r.list(&fs, &Index::default()).unwrap();
        let mut seen = 0;
        let gone = |e: &Entry| if &*e.name >= "5" { cut() } else { Ok(Some(tags_of(e))) };
        assert!(s.tag(&mut b, &gone, &never, &mut |i| seen = tagged(i).len()).is_err());
        assert_eq!(seen, 5);
    }

    #[test]
    fn the_words_beside_a_song_are_remembered() {
        let (fs, r) = (Fake::default(), rig(&["Music"]));
        for p in ["01 - A.flac", "01 - a.LRC", "02 - B.flac", "._02 - B.lrc"] {
            put(&fs, &format!("Music/{p}"));
        }
        let i = r.scan(&fs, &Index::default());
        assert_eq!(
            (&*at(&i, "A.flac").lrc, &*at(&i, "B.flac").lrc),
            ("Music/01 - a.LRC", "")
        );
        // (put there later: seen by the next scan, the song is not read again for it)
        put(&fs, "Music/02 - B.lrc");
        let t = r.list(&fs, &i).unwrap().1;
        let b = at(&t, "B.flac");
        assert_eq!((&*b.lrc, b.tagged), ("Music/02 - B.lrc", true));
    }

    #[test]
    fn a_big_library_moved_as_a_whole_is_recognised_fast() {
        let (fs, moved, r) = (Fake::default(), Fake::default(), rig(&["Music"]));
        let all = |f: &Fake, dir: &str| {
            let file = |i| super::super::fake::F {
                path: format!("{dir}/{i:05}.flac"),
                bytes: vec![0; 8],
                modified: 1000,
            };
            f.files.lock().unwrap().extend((0..20_000).map(file));
        };
        all(&fs, "Music");
        all(&moved, "Music/Sorted");
        let first = r.list(&fs, &Index::default()).unwrap().1;
        let t = std::time::Instant::now();
        let second = r.list(&moved, &first).unwrap().1;
        assert!(t.elapsed().as_secs() < 5, "{:?}", t.elapsed());
        let keys = |i: &Index| i.files.iter().map(|f| f.key.clone()).collect::<HashSet<_>>();
        assert_eq!(keys(&first), keys(&second));
    }

    /// A reader that fails for a moment does not leave a song with its file name for good.
    #[test]
    fn a_reader_that_fails_is_asked_again() {
        let (fs, r) = (Fake::default(), rig(&["Music"]));
        (1..=3).for_each(|i| fs.put(&format!("Music/{i}.flac"), vec![0; 100 + i], 1000));
        let calls = Cell::new(0);
        let read = |e: &Entry| {
            calls.set(calls.get() + 1);
            Ok((calls.get() > 3 && e.name != "2.flac").then(|| tags_of(e)))
        };
        let scan = |old: &Index| {
            let (mut s, mut i) = r.list(&fs, old).unwrap();
            s.tag(&mut i, &read, &never, &mut |_| {}).unwrap();
            i
        };
        let a = scan(&Index::default());
        assert_eq!(
            tagged(&a),
            ["Music/1.flac", "Music/3.flac"],
            "the end of the same scan reads the others"
        );
        assert_eq!(calls.get(), 6);
        let b = scan(&a);
        assert_eq!(
            tagged(&b).len(),
            3,
            "a file it cannot read at all: given up at the third time"
        );
        assert_eq!((&*at(&b, "2.flac").title, calls.get()), ("", 7));
        scan(&b);
        assert_eq!(calls.get(), 7);
    }
}
