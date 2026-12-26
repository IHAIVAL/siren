//! A home server in this machine whose disk, network and password the tests take away and give back.

use super::{dav, ftp};
use rustls::ServerConfig;
use siren_sync::servers::Server;
use std::collections::{BTreeMap, BTreeSet};
use std::io::Write;
use std::net::{Shutdown, TcpListener, TcpStream};
use std::sync::atomic::{AtomicBool, AtomicU16, AtomicU32, Ordering::SeqCst};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::Duration;

#[derive(Clone, Copy, PartialEq)]
pub enum Way {
    Ftp,
    Basic,
    Digest,
}

pub struct Nas {
    way: Way,
    pub digest: bool,
    pub tls: Arc<ServerConfig>,
    print: String,
    port: AtomicU16,
    /// Files by their paths; None: a folder with nothing in it.
    files: Mutex<BTreeMap<String, Option<Vec<u8>>>>,
    password: Mutex<String>,
    /// Folders this account may not see (WebDAV: it is asked for another one there).
    not_mine: Mutex<BTreeSet<String>>,
    /// The next one to go to this folder is put out (FTP: 421).
    shut_at: Mutex<Option<String>>,
    /// The account gets another password the moment this folder is asked for.
    changes_at: Mutex<Option<String>>,
    /// It has no room for one more (it says so with the number of a refused password).
    pub crowded: AtomicBool,
    /// It hangs up on whoever comes.
    hangs_up: AtomicBool,
    off: AtomicBool,
    sockets: Mutex<Vec<TcpStream>>,
    pub connects: AtomicU32,
    /// Sign-ins it took and turned away.
    pub taken: AtomicU32,
    pub refused: AtomicU32,
    pub reads: AtomicU32,
    pub nonces: AtomicU32,
}

impl Nas {
    pub fn new(way: Way) -> Arc<Nas> {
        let (tls, print) = dav::tls();
        let nas = Arc::new(Nas {
            way,
            digest: way == Way::Digest,
            tls,
            print,
            port: AtomicU16::new(0),
            files: Mutex::default(),
            password: Mutex::new("old".into()),
            not_mine: Mutex::default(),
            shut_at: Mutex::default(),
            changes_at: Mutex::default(),
            crowded: AtomicBool::new(false),
            hangs_up: AtomicBool::new(false),
            off: AtomicBool::new(false),
            sockets: Mutex::default(),
            connects: AtomicU32::new(0),
            taken: AtomicU32::new(0),
            refused: AtomicU32::new(0),
            reads: AtomicU32::new(0),
            nonces: AtomicU32::new(0),
        });
        for i in 1..=3 {
            nas.put(&format!("Music/Band/LP{i}/0{i} - Song.mp3"), &[i; 3000]);
        }
        nas.put("Music/Band/LP1/cover.jpg", b"PICTURE");
        nas.on();
        nas
    }

    pub fn server(&self) -> Server {
        let ftp = self.way == Way::Ftp;
        Server {
            id: "0a1b2c3d".into(),
            kind: if ftp { "ftp" } else { "dav" }.into(),
            host: "127.0.0.1".into(),
            port: self.port.load(SeqCst).into(),
            folders: vec!["Music".into()],
            user: "me".into(),
            plain: ftp,
            pin: if ftp { String::new() } else { self.print.clone() },
            ..Server::default()
        }
    }

    /// It answers (at the port it had before).
    pub fn on(self: &Arc<Self>) {
        self.off.store(false, SeqCst);
        let at = self.port.load(SeqCst);
        let door = (0..100)
            .find_map(|_| {
                let l = TcpListener::bind(("127.0.0.1", at)).ok();
                if l.is_none() {
                    thread::sleep(Duration::from_millis(20));
                }
                l
            })
            .expect("the port it had");
        self.port.store(door.local_addr().unwrap().port(), SeqCst);
        door.set_nonblocking(true).unwrap();
        let nas = self.clone();
        thread::spawn(move || {
            while !nas.off.load(SeqCst) {
                let Ok((s, _)) = door.accept() else {
                    thread::sleep(Duration::from_millis(1));
                    continue;
                };
                s.set_nonblocking(false).unwrap();
                nas.connects.fetch_add(1, SeqCst);
                if nas.hangs_up.load(SeqCst) {
                    continue;
                }
                nas.sockets.lock().unwrap().push(s.try_clone().unwrap());
                let nas = nas.clone();
                thread::spawn(move || {
                    let end = s.try_clone().unwrap();
                    let _ = match nas.way {
                        Way::Ftp => ftp::serve(&nas, s),
                        _ => dav::serve(&nas, s),
                    };
                    let _ = end.shutdown(Shutdown::Write);
                    ftp::drain(end);
                });
            }
        });
    }

    /// Nothing answers at its address.
    pub fn off(&self) {
        self.off.store(true, SeqCst);
        self.cut();
        // (the door is closed by its own thread)
        while TcpStream::connect(("127.0.0.1", self.port.load(SeqCst))).is_ok() {
            thread::sleep(Duration::from_millis(5));
        }
    }

    /// It hangs up on whoever comes.
    pub fn hang_up(&self, on: bool) {
        self.hangs_up.store(on, SeqCst);
        self.cut();
    }

    /// Every connection breaks.
    pub fn cut(&self) {
        for s in self.sockets.lock().unwrap().drain(..) {
            let _ = s.shutdown(Shutdown::Both);
        }
    }

    /// FTP: the connections have been quiet for too long; it says so on each and closes it.
    pub fn time_out(&self) {
        for mut s in self.sockets.lock().unwrap().drain(..) {
            let _ = s.write_all(b"421 Timeout.\r\n");
            let _ = s.shutdown(Shutdown::Write);
        }
        thread::sleep(Duration::from_millis(30));
    }

    pub fn put(&self, path: &str, bytes: &[u8]) {
        self.files.lock().unwrap().insert(path.into(), Some(bytes.into()));
    }

    /// Everything below the folder is gone; the folder itself stays.
    pub fn empty(&self, dir: &str) -> BTreeMap<String, Option<Vec<u8>>> {
        let mut l = self.files.lock().unwrap();
        let had = l.clone();
        l.retain(|p, _| !p.starts_with(&format!("{dir}/")));
        l.insert(dir.into(), None);
        had
    }

    pub fn disk_back(&self, had: BTreeMap<String, Option<Vec<u8>>>) {
        *self.files.lock().unwrap() = had;
    }

    pub fn file(&self, path: &str) -> Option<Vec<u8>> {
        self.files.lock().unwrap().get(path).cloned().flatten()
    }

    pub fn has_dir(&self, dir: &str) -> bool {
        let pre = format!("{dir}/");
        let l = self.files.lock().unwrap();
        dir.is_empty() || l.iter().any(|(p, b)| p.starts_with(&pre) || p == dir && b.is_none())
    }

    /// The names in a folder; a file with its size.
    pub fn list(&self, dir: &str) -> Vec<(String, Option<usize>)> {
        let pre = if dir.is_empty() {
            String::new()
        } else {
            format!("{dir}/")
        };
        let mut out = BTreeMap::new();
        for (p, b) in self.files.lock().unwrap().iter() {
            let Some(rest) = p.strip_prefix(&pre) else {
                continue;
            };
            match rest.split_once('/') {
                Some((d, _)) => out.insert(d.to_owned(), None),
                None => out.insert(rest.to_owned(), b.as_ref().map(Vec::len)),
            };
        }
        out.into_iter().collect()
    }

    pub fn password(&self) -> String {
        self.password.lock().unwrap().clone()
    }

    /// The account has another password from now on; whoever was signed in is put out.
    pub fn change_password(&self, to: &str) {
        *self.password.lock().unwrap() = to.into();
        self.cut();
        self.refused.store(0, SeqCst);
    }

    pub fn sign_in(&self, pw: &str) -> bool {
        let right = pw == self.password();
        self.count(right);
        right
    }

    pub fn count(&self, right: bool) {
        if right { &self.taken } else { &self.refused }.fetch_add(1, SeqCst);
    }

    pub fn turned_away(&self) -> u32 {
        self.refused.load(SeqCst)
    }

    pub fn close_to_me(&self, dir: &str) {
        self.not_mine.lock().unwrap().insert(dir.into());
    }

    pub fn closed(&self, path: &str) -> bool {
        let l = self.not_mine.lock().unwrap();
        l.iter().any(|d| path == d || path.starts_with(&format!("{d}/")))
    }

    pub fn change_password_at(&self, dir: &str) {
        *self.changes_at.lock().unwrap() = Some(dir.into());
    }

    pub fn asked_for(&self, dir: &str) {
        let mut c = self.changes_at.lock().unwrap();
        if c.as_deref() == Some(dir) {
            *c = None;
            *self.password.lock().unwrap() = "new".into();
        }
    }

    pub fn shut_at(&self, dir: &str) {
        *self.shut_at.lock().unwrap() = Some(dir.into());
    }

    pub fn shuts(&self, dir: &str) -> bool {
        let mut s = self.shut_at.lock().unwrap();
        let now = s.as_deref() == Some(dir);
        if now {
            *s = None;
        }
        now
    }
}
