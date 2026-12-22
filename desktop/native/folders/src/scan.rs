//! The two-step scan (Kotlin's NetScanner): [`Scan::list`] walks the folders and keeps every music file's place, size and
//! time; [`Scan::tag`] reads the tags of those not read yet.

use crate::index::{File, Index, Tags};
use crate::names;
use std::cmp::Ordering;
use std::collections::{BTreeMap, HashMap, HashSet};
use std::io;

/// A file or folder. `path` is relative to the root of the [`Files`], with "/" between names and none in front.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Entry {
    pub path: String,
    pub name: String,
    pub dir: bool,
    pub size: i64,
    /// ms since 1970
    pub modified: i64,
    /// When it came here (s since 1970), where that is known.
    pub added: Option<i64>,
}

/// Where the folders are: this computer's disks, a music server. Read-only.
pub trait Files {
    /// What is in `dir`; "" is the root.
    fn list(&self, dir: &str) -> io::Result<Vec<Entry>>;
}

pub struct Scan<'a> {
    files: &'a dyn Files,
    roots: Vec<String>,
    /// Folders walked at most this deep below a root, and at most this many files (a whole disk picked by mistake).
    pub max_depth: u32,
    pub max_files: usize,
    /// Files of the last index that [`Scan::list`] did not find again: a renamed one may still be matched to them.
    vanished: Vec<File>,
    /// Keys made for files seen for the first time (only those may turn out to be a renamed one).
    fresh: HashSet<String>,
}

impl<'a> Scan<'a> {
    pub fn new(files: &'a dyn Files, roots: &[String]) -> Self {
        let mut clean: Vec<String> = Vec::new();
        for r in roots.iter().map(|r| names::clean_path(r)) {
            if !clean.contains(&r) {
                clean.push(r);
            }
        }
        Self {
            files,
            roots: clean,
            max_depth: 16,
            max_files: 200_000,
            vanished: Vec::new(),
            fresh: HashSet::new(),
        }
    }

    /// A root inside another one is walked with it.
    fn inside_another(&self, root: &str) -> bool {
        self.roots
            .iter()
            .any(|r| r != root && (r.is_empty() || root.strip_prefix(r.as_str()).is_some_and(|x| x.starts_with('/'))))
    }

    /// Step 1. Files seen before keep their key and, unless they changed, their tags; a file that vanished and one that
    /// appeared with the same name and size are the same song moved. An error: a root cannot be read, or `cancel` said
    /// stop ([`io::ErrorKind::Interrupted`]); a folder further down that cannot be read is passed over.
    pub fn list(&mut self, old: &Index, now_ms: i64, cancel: &dyn Fn() -> bool) -> io::Result<Index> {
        let mut found: Vec<Entry> = Vec::new();
        let mut covers = BTreeMap::new();
        let mut seen = HashSet::new();
        for root in self.roots.iter().filter(|r| !self.inside_another(r)) {
            let mut stack = vec![(root.clone(), 0)];
            let mut first = true;
            while found.len() < self.max_files
                && let Some((dir, depth)) = stack.pop()
            {
                if cancel() {
                    return Err(io::ErrorKind::Interrupted.into());
                }
                if !seen.insert(dir.clone()) {
                    continue;
                }
                let mut entries = match self.files.list(&dir) {
                    Err(e) if first => return Err(e),
                    Err(_) => continue,
                    Ok(l) => l,
                };
                first = false;
                entries.sort_by(|a, b| by_units(&a.name, &b.name));
                let mut images = Vec::new();
                for e in entries {
                    if e.dir {
                        if !names::skip_dir(&e.name) && depth < self.max_depth {
                            stack.push((e.path, depth + 1));
                        }
                    } else if names::is_audio(&e.name) {
                        found.push(e);
                    } else if names::is_image(&e.name) {
                        images.push(e.name);
                    }
                }
                if let Some(c) = names::cover(&images) {
                    let c = names::join(&dir, c);
                    covers.insert(dir, c);
                }
            }
        }
        let by_path: HashMap<&str, &File> = old.files.iter().map(|f| (f.path.as_str(), f)).collect();
        let mut used = HashSet::new();
        let mut files = Vec::with_capacity(found.len());
        let mut fresh = Vec::new();
        for e in &found {
            let Some(o) = by_path.get(e.path.as_str()) else {
                fresh.push(e);
                continue;
            };
            used.insert(o.key.clone());
            files.push(if o.size == e.size && o.modified == e.modified {
                (*o).clone()
            } else {
                File {
                    key: o.key.clone(),
                    added: o.added,
                    ..file(e)
                }
            });
        }
        let there: HashSet<&str> = found.iter().map(|e| e.path.as_str()).collect();
        let mut gone: Vec<File> = (old.files.iter())
            .filter(|f| !used.contains(&f.key) && !there.contains(f.path.as_str()))
            .cloned()
            .collect();
        self.fresh.clear();
        for e in fresh {
            let moved = |f: &File| f.size == e.size && names::last(&f.path) == e.name;
            if let Some(i) = gone.iter().position(moved) {
                let f = gone.remove(i);
                used.insert(f.key.clone());
                files.push(File {
                    path: e.path.clone(),
                    modified: e.modified,
                    ..f
                });
                continue;
            }
            let key = new_key(&e.path, &mut used);
            self.fresh.insert(key.clone());
            let now = now_ms / 1000;
            files.push(File {
                key,
                added: e.added.map_or(now, |a| a.min(now)),
                ..file(e)
            });
        }
        self.vanished = gone;
        Ok(Index {
            files,
            covers,
            scanned: now_ms,
        })
    }

    /// Step 2: the files of `index` not read yet get their tags from `tags` (by path); `progress` gets the index after
    /// every `batch` of them, so that songs show as they come. A new file whose tags, size and length are those of one
    /// that vanished takes its key (it was renamed). Stops when `cancel` says so, with what it has.
    pub fn tag(
        &mut self,
        index: &mut Index,
        tags: &dyn Fn(&str) -> Option<Tags>,
        batch: usize,
        cancel: &dyn Fn() -> bool,
        progress: &mut dyn FnMut(&Index),
    ) {
        let mut used: HashSet<String> = index.files.iter().map(|f| f.key.clone()).collect();
        let mut read = 0;
        for i in 0..index.files.len() {
            if index.files[i].tagged {
                continue;
            }
            if cancel() {
                break;
            }
            let t = tags(&index.files[i].path);
            let mut f = std::mem::take(&mut index.files[i]).with_tags(t.as_ref());
            if !f.title.is_empty() && self.fresh.contains(&f.key) {
                let renamed = |v: &File| {
                    v.tagged
                        && v.size == f.size
                        && v.title == f.title
                        && v.artist == f.artist
                        && (v.duration_ms - f.duration_ms).abs() <= 1000
                };
                if let Some(at) = self.vanished.iter().position(renamed)
                    && !used.contains(&self.vanished[at].key)
                {
                    let v = self.vanished.remove(at);
                    used.remove(&f.key);
                    used.insert(v.key.clone());
                    f.key = v.key;
                    f.added = v.added;
                }
            }
            index.files[i] = f;
            read += 1;
            if read % batch == 0 {
                progress(index);
            }
        }
    }
}

fn file(e: &Entry) -> File {
    File {
        path: e.path.clone(),
        size: e.size,
        modified: e.modified,
        ..File::default()
    }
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

/// Kotlin's order of strings.
fn by_units(a: &str, b: &str) -> Ordering {
    a.encode_utf16().cmp(b.encode_utf16())
}

/// The phone's own tests (NetScannerTest), with their expected values.
#[cfg(test)]
mod tests {
    use super::*;
    use std::cell::{Cell, RefCell};

    #[derive(Default)]
    struct Fake {
        files: BTreeMap<String, (i64, i64)>,
        down: bool,
        unreadable: Vec<String>,
    }

    impl Fake {
        fn put(&mut self, path: &str, size: i64) {
            self.files.insert(path.to_owned(), (size, 1000));
        }

        fn mv(&mut self, from: &str, to: &str) {
            let f = self.files.remove(from).expect("there");
            self.files.insert(to.to_owned(), f);
        }
    }

    impl Files for Fake {
        fn list(&self, dir: &str) -> io::Result<Vec<Entry>> {
            if self.down || self.unreadable.iter().any(|d| d == dir) {
                return Err(io::ErrorKind::NotConnected.into());
            }
            let mut out: BTreeMap<String, Entry> = BTreeMap::new();
            for (path, (size, modified)) in &self.files {
                let Some(rest) = path.strip_prefix(dir).and_then(|r| r.strip_prefix('/')) else {
                    continue;
                };
                let name = rest.split('/').next().expect("one").to_owned();
                let is_dir = name != rest;
                out.insert(
                    name.clone(),
                    Entry {
                        path: names::join(dir, &name),
                        name,
                        dir: is_dir,
                        size: if is_dir { 0 } else { *size },
                        modified: *modified,
                        added: None,
                    },
                );
            }
            Ok(out.into_values().collect())
        }
    }

    fn server() -> Fake {
        let mut f = Fake::default();
        f.put("Music/Artist/Album/01 - One.flac", 100);
        f.put("Music/Artist/Album/02 - Two.flac", 200);
        for p in [
            "Music/Artist/Album/cover.jpg",
            "Music/Artist/Album/notes.txt",
            "Music/.hidden/x.mp3",
            "Music/@eaDir/y.mp3",
            "Other/z.mp3",
        ] {
            f.put(p, 5);
        }
        f
    }

    const NOW: i64 = 1_000_000;

    fn scan<'a>(f: &'a Fake, roots: &[&str]) -> Scan<'a> {
        Scan::new(f, &roots.iter().map(|r| r.to_string()).collect::<Vec<_>>())
    }

    fn list(s: &mut Scan, old: &Index, now: i64) -> Index {
        s.list(old, now, &|| false).expect("listed")
    }

    /// A whole scan, and the paths whose tags were read.
    fn whole(f: &Fake, old: &Index, now: i64) -> (Index, Vec<String>) {
        let asked = RefCell::new(Vec::new());
        let mut s = scan(f, &["Music"]);
        let mut i = list(&mut s, old, now);
        let tags = |p: &str| {
            asked.borrow_mut().push(p.to_owned());
            Some(Tags {
                title: format!("T:{}", names::from_name(p).title),
                artist: "Artist".into(),
                album: "Album".into(),
                ..Tags::default()
            })
        };
        s.tag(&mut i, &tags, 25, &|| false, &mut |_| {});
        (i, asked.into_inner())
    }

    fn at<'a>(i: &'a Index, end: &str) -> &'a File {
        i.files.iter().find(|f| f.path.ends_with(end)).expect("there")
    }

    #[test]
    fn listing_finds_music_and_covers_only_under_the_roots() {
        let i = list(&mut scan(&server(), &["Music"]), &Index::default(), NOW);
        let paths: Vec<_> = i.files.iter().map(|f| f.path.as_str()).collect();
        assert_eq!(
            paths,
            ["Music/Artist/Album/01 - One.flac", "Music/Artist/Album/02 - Two.flac"]
        );
        assert_eq!(i.covers["Music/Artist/Album"], "Music/Artist/Album/cover.jpg");
        assert!(i.files.iter().all(|f| !f.tagged));
        assert_eq!((i.scanned, i.files[0].added), (NOW, NOW / 1000));
    }

    #[test]
    fn a_second_scan_reads_only_new_and_changed_files() {
        let mut f = server();
        let (first, read) = whole(&f, &Index::default(), NOW);
        assert!(read.len() == 2 && first.files.iter().all(|f| f.tagged));
        f.put("Music/Artist/Album/03 - Three.flac", 300);
        f.files.insert("Music/Artist/Album/02 - Two.flac".into(), (250, 2000));
        let (second, mut read) = whole(&f, &first, NOW + 60_000);
        read.sort();
        assert_eq!(
            read,
            ["Music/Artist/Album/02 - Two.flac", "Music/Artist/Album/03 - Three.flac"]
        );
        assert_eq!(
            at(&first, "Two.flac").key,
            at(&second, "Two.flac").key,
            "changed, the same song"
        );
        assert_eq!(at(&second, "Two.flac").size, 250);
        assert_eq!(at(&first, "One.flac").added, at(&second, "One.flac").added);
    }

    #[test]
    fn a_moved_file_keeps_its_key() {
        let mut f = server();
        let (first, _) = whole(&f, &Index::default(), NOW);
        f.mv("Music/Artist/Album/01 - One.flac", "Music/Sorted/Album/01 - One.flac");
        let (second, read) = whole(&f, &first, NOW);
        let one = at(&second, "One.flac");
        assert_eq!(one.path, "Music/Sorted/Album/01 - One.flac");
        assert_eq!(one.key, at(&first, "One.flac").key);
        assert!(one.tagged && read.is_empty(), "its tags came with it");
    }

    #[test]
    fn a_renamed_file_keeps_its_key_once_its_tags_match() {
        let tags = |_: &str| {
            Some(Tags {
                title: "Song".into(),
                artist: "Artist".into(),
                duration_ms: 1000,
                ..Tags::default()
            })
        };
        let mut f = Fake::default();
        f.put("Music/a.flac", 100);
        let mut first = list(&mut scan(&f, &["Music"]), &Index::default(), NOW);
        scan(&f, &["Music"]).tag(&mut first, &tags, 25, &|| false, &mut |_| {});
        f.mv("Music/a.flac", "Music/b.flac");
        let mut s = scan(&f, &["Music"]);
        let mut second = list(&mut s, &first, NOW);
        assert_ne!(first.files[0].key, second.files[0].key, "another name: not known yet");
        s.tag(&mut second, &tags, 25, &|| false, &mut |_| {});
        assert_eq!(first.files[0].key, second.files[0].key);
        assert_eq!(second.files[0].path, "Music/b.flac");
    }

    #[test]
    fn a_root_that_cannot_be_read_fails_the_scan_a_folder_in_it_does_not() {
        let mut f = server();
        f.unreadable.push("Music/Artist".into());
        assert!(list(&mut scan(&f, &["Music"]), &Index::default(), NOW).files.is_empty());
        f.down = true;
        assert!(scan(&f, &["Music"]).list(&Index::default(), NOW, &|| false).is_err());
    }

    #[test]
    fn roots_inside_roots_are_walked_once() {
        let f = server();
        let i = list(
            &mut scan(&f, &["Music", "Music/Artist", "Music/"]),
            &Index::default(),
            NOW,
        );
        assert_eq!(i.files.len(), 2);
        assert!(!scan(&f, &["Music", "Music2"]).inside_another("Music2"));
    }

    #[test]
    fn a_stopped_scan_hands_back_what_it_has() {
        let f = server();
        let mut s = scan(&f, &["Music"]);
        let mut i = list(&mut s, &Index::default(), NOW);
        let asked = Cell::new(0);
        let cancel = || asked.replace(asked.get() + 1) >= 1;
        s.tag(&mut i, &|_| None, 25, &cancel, &mut |_| {});
        assert_eq!(i.files.iter().filter(|f| f.tagged).count(), 1);
        assert!(i.files.iter().all(|f| !f.key.is_empty()));
        let stopped = s.list(&i, NOW, &|| true).map_err(|e| e.kind());
        assert_eq!(stopped, Err(io::ErrorKind::Interrupted));
    }

    #[test]
    fn progress_comes_in_batches() {
        let mut f = Fake::default();
        for n in 0..60 {
            f.put(&format!("Music/{n:02} - S.mp3"), 1000);
        }
        let mut s = scan(&f, &["Music"]);
        let mut i = list(&mut s, &Index::default(), NOW);
        let mut seen = Vec::new();
        let mut progress = |i: &Index| seen.push(i.files.iter().filter(|f| f.tagged).count());
        s.tag(&mut i, &|_| None, 25, &|| false, &mut progress);
        assert_eq!(seen, [25, 50]);
    }
}
