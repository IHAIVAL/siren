//! The app's own files, kept so that nothing the user saved is lost: a file is written beside the old one and swapped in
//! whole ([Kept::write]), and one that cannot be read whole gives what can still be read and is put aside, never written
//! over ([Kept::read]).

mod sha1;

pub use sha1::sha1_name;
use siren_text::json::{self, Value};
use std::collections::HashMap;
use std::ffi::OsString;
use std::fs::{self, File};
use std::io::{self, Write};
use std::path::{Path, PathBuf};
use std::sync::OnceLock;
use std::sync::mpsc::{self, Sender};
use std::thread;

/// How many broken copies of one file are put aside before the last of them is written over.
const BROKEN_KEPT: usize = 5;

/// One JSON file: an array or an object.
pub struct Kept {
    path: PathBuf,
    array: bool,
    /// What is in the file's place could not be read whole: it is put aside before anything is written there.
    broken: bool,
}

impl Kept {
    /// A file holding an array.
    pub fn array(path: impl Into<PathBuf>) -> Kept {
        Kept {
            path: path.into(),
            array: true,
            broken: false,
        }
    }

    /// A file holding an object.
    pub fn object(path: impl Into<PathBuf>) -> Kept {
        Kept {
            path: path.into(),
            array: false,
            broken: false,
        }
    }

    pub fn path(&self) -> &Path {
        &self.path
    }

    /// What is kept, or None. When the file is not whole: the copy written but not swapped in yet, if that is; else what
    /// can still be read of the file.
    pub fn read(&mut self) -> Option<Value> {
        self.broken = false;
        let text = match fs::read(&self.path) {
            Ok(b) => String::from_utf8_lossy(&b).into_owned(),
            Err(e) => {
                self.broken = e.kind() != io::ErrorKind::NotFound;
                return self.beside();
            }
        };
        if let Some(v) = self.whole(&text) {
            return Some(v);
        }
        self.broken = !text.is_empty();
        self.beside()
            .or_else(|| json::salvage(&text).filter(|v| self.is_mine(v)))
    }

    /// Whether [read](Kept::read) found the file broken.
    pub fn is_broken(&self) -> bool {
        self.broken
    }

    fn is_mine(&self, v: &Value) -> bool {
        matches!((v, self.array), (Value::Array(_), true) | (Value::Object(_), false))
    }

    fn whole(&self, text: &str) -> Option<Value> {
        json::read(text).ok().filter(|v| self.is_mine(v))
    }

    /// The copy a write left beside the file: written, but not swapped in.
    fn beside(&self) -> Option<Value> {
        let b = fs::read(with(&self.path, ".tmp")).ok()?;
        self.whole(&String::from_utf8_lossy(&b))
    }

    /// The file's new text, there for every reader when this returns (also after the app is killed) and on the disk soon
    /// after ([swap_in]). On an error the file is what it was.
    pub fn write(&mut self, text: &str) -> io::Result<()> {
        if self.broken {
            self.put_aside()?;
            self.broken = false;
        }
        swap_in(&self.path, text, true)
    }

    /// The file goes, and what a write left beside it.
    pub fn remove(&mut self) -> bool {
        self.broken = false;
        let _ = fs::remove_file(with(&self.path, ".tmp"));
        fs::remove_file(&self.path).is_ok()
    }

    fn put_aside(&self) -> io::Result<()> {
        if !self.path.exists() {
            return Ok(());
        }
        let names = (1..=BROKEN_KEPT).map(|i| {
            with(
                &self.path,
                &if i == 1 {
                    ".broken".into()
                } else {
                    format!(".broken{i}")
                },
            )
        });
        let mut to = PathBuf::new();
        for n in names {
            to = n;
            if !to.exists() {
                break;
            }
        }
        fs::rename(&self.path, to)
    }
}

/// [path]'s text swapped for [text]: written beside it first, so it is the old one or the new one, never a part. [flush]:
/// it is brought to the disk right after, without waiting for it: a like is tapped on the screen's own thread (a cache's
/// file is left to the system).
pub fn swap_in(path: &Path, text: &str, flush: bool) -> io::Result<()> {
    if let Some(dir) = path.parent() {
        fs::create_dir_all(dir)?;
    }
    let tmp = with(path, ".tmp");
    let mut f = File::create(&tmp)?;
    f.write_all(text.as_bytes())?;
    fs::rename(&tmp, path)?;
    if flush {
        flush_soon(f);
    }
    Ok(())
}

/// [f] to the disk, on a thread of its own; here when there is none.
fn flush_soon(f: File) {
    static FLUSHER: OnceLock<Option<Sender<File>>> = OnceLock::new();
    let to = FLUSHER.get_or_init(|| {
        let (to, files) = mpsc::channel::<File>();
        thread::Builder::new()
            .name("siren-flush".into())
            .spawn(move || {
                for f in files {
                    let _ = f.sync_data();
                }
            })
            .ok()
            .map(|_| to)
    });
    let left = match to {
        Some(to) => to.send(f).err().map(|e| e.0),
        None => Some(f),
    };
    if let Some(f) = left {
        let _ = f.sync_data();
    }
}

/// The names in the JSON object [text] put into the object in [path], over the same ones there. False: [text] is no object,
/// or it was not written.
pub fn merge(path: &Path, text: &str) -> bool {
    let Ok(Value::Object(new)) = json::object(text) else {
        return false;
    };
    let mut file = Kept::object(path);
    let mut all = match file.read() {
        Some(Value::Object(o)) => o,
        _ => Vec::new(),
    };
    let places: HashMap<String, usize> = all.iter().enumerate().map(|(i, (k, _))| (k.clone(), i)).collect();
    for (k, v) in new {
        match places.get(&k) {
            Some(i) => all[*i].1 = v,
            None => all.push((k, v)),
        }
    }
    file.write(&Value::Object(all).written()).is_ok()
}

fn with(path: &Path, end: &str) -> PathBuf {
    let mut s = OsString::from(path);
    s.push(end);
    PathBuf::from(s)
}

/// A folder of a test's own, gone with the value.
#[doc(hidden)]
pub struct Scratch(PathBuf);

impl Scratch {
    #[doc(hidden)]
    pub fn new(name: &str) -> Scratch {
        static NEXT: std::sync::atomic::AtomicUsize = std::sync::atomic::AtomicUsize::new(0);
        let n = NEXT.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
        let p = std::env::temp_dir().join(format!("siren-{name}-{}-{n}", std::process::id()));
        let _ = fs::remove_dir_all(&p);
        fs::create_dir_all(&p).expect("a folder for the test");
        Scratch(p)
    }

    #[doc(hidden)]
    pub fn path(&self, name: &str) -> PathBuf {
        self.0.join(name)
    }
}

impl Drop for Scratch {
    fn drop(&mut self) {
        let _ = fs::remove_dir_all(&self.0);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn text(p: PathBuf) -> Option<String> {
        fs::read_to_string(p).ok()
    }

    fn read(k: &mut Kept) -> Option<String> {
        k.read().map(|v| v.written())
    }

    #[test]
    fn a_whole_file_is_read_and_swapped() {
        let d = Scratch::new("whole");
        let mut k = Kept::array(d.path("in/a.json"));
        assert_eq!((read(&mut k), k.is_broken()), (None, false));
        k.write("[1]").unwrap();
        k.write("[1,2]").unwrap();
        assert_eq!(read(&mut k).unwrap(), "[1,2]");
        assert_eq!(fs::read_dir(d.path("in")).unwrap().count(), 1);
        assert!(k.remove() && !k.remove());
    }

    #[test]
    fn a_broken_file_gives_what_is_left_and_is_put_aside_not_written_over() {
        let d = Scratch::new("broken");
        let p = d.path("a.json");
        fs::write(&p, r#"[{"a":1},{"a":2},{"a"#).unwrap();
        let mut k = Kept::array(&p);
        assert_eq!(read(&mut k).unwrap(), r#"[{"a":1},{"a":2}]"#);
        assert!(k.is_broken());
        // (only read: it is where it was)
        assert!(!d.path("a.json.broken").exists());
        k.write("[3]").unwrap();
        assert_eq!(text(p.clone()).unwrap(), "[3]");
        assert_eq!(text(d.path("a.json.broken")).unwrap(), r#"[{"a":1},{"a":2},{"a"#);
        // broken again: the first copy stays
        fs::write(&p, "\0\0\0").unwrap();
        assert_eq!(read(&mut k), None);
        k.write("[4]").unwrap();
        assert!(text(d.path("a.json.broken")).unwrap().starts_with("[{"));
        assert_eq!(text(d.path("a.json.broken2")).unwrap(), "\0\0\0");
        // (whole again: nothing more is put aside)
        k.write("[5]").unwrap();
        assert!(!d.path("a.json.broken3").exists());
        for _ in 0..10 {
            fs::write(&p, "{").unwrap();
            k.read();
            k.write("[]").unwrap();
        }
        assert_eq!(fs::read_dir(d.path("")).unwrap().count(), 1 + BROKEN_KEPT);
    }

    #[test]
    fn what_was_written_but_not_swapped_in_is_found() {
        let d = Scratch::new("beside");
        let p = d.path("a.json");
        fs::write(d.path("a.json.tmp"), "[1]").unwrap();
        let mut k = Kept::array(&p);
        assert_eq!((read(&mut k).unwrap(), k.is_broken()), ("[1]".into(), false));
        fs::write(&p, "[7,").unwrap();
        assert_eq!(read(&mut k).unwrap(), "[1]");
        // a whole file comes first, and half a copy counts for nothing
        fs::write(&p, "[2]").unwrap();
        assert_eq!(read(&mut k).unwrap(), "[2]");
        fs::write(&p, "[7,8").unwrap();
        fs::write(d.path("a.json.tmp"), "[1").unwrap();
        assert_eq!(read(&mut k).unwrap(), "[7,8]");
    }

    #[test]
    fn another_kind_of_file_is_not_mine_and_is_put_aside() {
        let d = Scratch::new("kind");
        let p = d.path("a.json");
        fs::write(&p, r#"{"a":1}"#).unwrap();
        let mut k = Kept::array(&p);
        assert_eq!((read(&mut k), k.is_broken()), (None, true));
        k.write("[]").unwrap();
        assert_eq!(text(d.path("a.json.broken")).unwrap(), r#"{"a":1}"#);
        // empty: nothing to put aside
        fs::write(&p, "").unwrap();
        assert_eq!((read(&mut k), k.is_broken()), (None, false));
    }

    #[test]
    fn names_are_put_over_the_same_ones() {
        let d = Scratch::new("merge");
        let p = d.path("a.json");
        assert!(merge(&p, r#"{"a":1,"b":2}"#) && merge(&p, r#"{"c":4,"b":3}"#) && !merge(&p, "[1]"));
        assert_eq!(text(p).unwrap(), r#"{"a":1,"b":3,"c":4}"#);
    }

    #[test]
    fn a_file_that_cannot_be_swapped_in_stays() {
        let d = Scratch::new("stays");
        let p = d.path("a.json");
        fs::write(&p, "[1]").unwrap();
        // (its copy's name is taken by a folder: the write fails)
        fs::create_dir(d.path("a.json.tmp")).unwrap();
        let mut k = Kept::array(&p);
        assert!(k.write("[2]").is_err());
        assert_eq!(read(&mut k).unwrap(), "[1]");
    }
}
