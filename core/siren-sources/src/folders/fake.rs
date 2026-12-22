//! A music server in memory for the tests: files by path with their bytes and times; folders are whatever the paths imply.

use super::Runner;
use super::fs::{Asked, Entry, Failure, Folder, Kind, last};
use std::collections::{HashSet, VecDeque};
use std::sync::atomic::{AtomicBool, AtomicI64, AtomicU32, AtomicU64, Ordering::*};
use std::sync::{Arc, Mutex};

pub(super) struct F {
    pub path: String,
    pub bytes: Vec<u8>,
    pub modified: i64,
}

pub(super) struct Fake {
    pub files: Mutex<Vec<F>>,
    /// That many next reads fail (a dropped connection).
    pub fail_reads: AtomicU32,
    /// Everything fails.
    pub down: AtomicBool,
    /// Reads from there on fail.
    pub cut_at: AtomicI64,
    pub reads: AtomicU32,
    pub first_read: AtomicI64,
    pub unreadable: Mutex<HashSet<String>>,
    /// After that many listings nothing answers.
    pub lists_left: AtomicU32,
    pub in_order: AtomicBool,
    pub slow_ms: AtomicU64,
}

impl Default for Fake {
    fn default() -> Fake {
        Fake {
            files: Mutex::default(),
            fail_reads: AtomicU32::new(0),
            down: AtomicBool::new(false),
            cut_at: AtomicI64::new(i64::MAX),
            reads: AtomicU32::new(0),
            first_read: AtomicI64::new(-1),
            unreadable: Mutex::default(),
            lists_left: AtomicU32::new(u32::MAX),
            in_order: AtomicBool::new(false),
            slow_ms: AtomicU64::new(0),
        }
    }
}

impl Fake {
    pub fn put(&self, path: &str, bytes: Vec<u8>, modified: i64) {
        let mut l = self.files.lock().unwrap();
        l.retain(|f| f.path != path);
        l.push(F {
            path: path.into(),
            bytes,
            modified,
        });
    }

    pub fn remove(&self, path: &str) {
        self.files.lock().unwrap().retain(|f| f.path != path);
    }

    pub fn rename(&self, from: &str, to: &str) {
        for f in self.files.lock().unwrap().iter_mut().filter(|f| f.path == from) {
            f.path = to.into();
        }
    }

    pub fn bytes(&self, path: &str) -> Vec<u8> {
        let l = self.files.lock().unwrap();
        l.iter().find(|f| f.path == path).unwrap().bytes.clone()
    }

    fn up(&self) -> Asked<()> {
        if self.down.load(SeqCst) {
            return Err(Failure::new(Kind::Unreachable, "down"));
        }
        Ok(())
    }
}

impl Folder for Fake {
    fn list(&self, dir: &str) -> Asked<Vec<Entry>> {
        self.up()?;
        if self.unreadable.lock().unwrap().contains(dir) {
            return Err(Failure::broken("cannot read"));
        }
        if self.lists_left.fetch_sub(1, SeqCst) == 0 {
            self.lists_left.store(0, SeqCst);
            return Err(Failure::new(Kind::Unreachable, "gone"));
        }
        let pre = if dir.is_empty() {
            String::new()
        } else {
            format!("{dir}/")
        };
        let mut out: Vec<Entry> = Vec::new();
        let mut seen = HashSet::new();
        for f in self.files.lock().unwrap().iter() {
            let Some(rest) = f.path.strip_prefix(&pre) else {
                continue;
            };
            let (name, deeper) = rest.split_once('/').map_or((rest, false), |r| (r.0, true));
            if seen.insert(name.to_owned()) {
                out.push(Entry {
                    path: format!("{pre}{name}"),
                    name: name.into(),
                    dir: deeper,
                    size: if deeper { 0 } else { f.bytes.len() as i64 },
                    modified: if deeper { 0 } else { f.modified },
                });
            }
        }
        if out.is_empty() && !dir.is_empty() {
            return Err(Failure::new(Kind::NoFolder, "none"));
        }
        Ok(out)
    }

    fn stat(&self, path: &str) -> Asked<Option<Entry>> {
        self.up()?;
        let l = self.files.lock().unwrap();
        Ok(l.iter().find(|f| f.path == path).map(|f| Entry {
            path: path.into(),
            name: last(path).into(),
            dir: false,
            size: f.bytes.len() as i64,
            modified: f.modified,
        }))
    }

    fn read(&self, path: &str, pos: i64, buf: &mut [u8]) -> Asked<usize> {
        self.up()?;
        if self.fail_reads.load(SeqCst) > 0 {
            self.fail_reads.fetch_sub(1, SeqCst);
            return Err(Failure::broken("connection dropped"));
        }
        if pos >= self.cut_at.load(SeqCst) {
            return Err(Failure::new(Kind::Unreachable, "gone"));
        }
        if self.reads.fetch_add(1, SeqCst) == 0 {
            self.first_read.store(pos, SeqCst);
        }
        std::thread::sleep(std::time::Duration::from_millis(self.slow_ms.load(SeqCst)));
        let l = self.files.lock().unwrap();
        let f = l
            .iter()
            .find(|f| f.path == path)
            .ok_or_else(|| Failure::new(Kind::NoFolder, "none"))?;
        let rest = &f.bytes[(pos as usize).min(f.bytes.len())..];
        let n = buf.len().min(rest.len());
        buf[..n].copy_from_slice(&rest[..n]);
        Ok(n)
    }

    fn in_order(&self) -> bool {
        self.in_order.load(SeqCst)
    }
}

/// Runs each job at once.
pub(super) fn now() -> Runner {
    Arc::new(|j| j())
}

/// Keeps the jobs until they are run by hand, as the copying thread would.
#[derive(Clone, Default)]
pub(super) struct Later(Arc<Mutex<VecDeque<super::Job>>>);

impl Later {
    pub fn runner(&self) -> Runner {
        let q = self.0.clone();
        Arc::new(move |j| q.lock().unwrap().push_back(j))
    }

    pub fn run(&self) {
        loop {
            let j = self.0.lock().unwrap().pop_front();
            match j {
                Some(j) => j(),
                None => return,
            }
        }
    }
}
