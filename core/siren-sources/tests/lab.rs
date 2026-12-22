//! The readers against real server software (.github/net-lab: Apache, nginx, WsgiDAV, vsftpd, ProFTPD, Pure-FTPd), when
//! NET_LAB names the folder `up.sh` was given; nothing to do everywhere else. The app's NetLabTest does the same through the
//! bindings, with Samba and the servers of before UTF-8.

use siren_sources::folders::dav::Dav;
use siren_sources::folders::fs::{Asked, Entry, Folder, Kind, OldText};
use siren_sources::folders::ftp::Ftp;
use std::collections::BTreeMap;
use std::fs;
use std::path::{Path, PathBuf};
use std::process::Command;
use std::sync::Arc;
use std::thread;
use std::time::{Duration, Instant};

struct NoOld;
impl OldText for NoOld {
    fn old(&self, _: &[u8]) -> Option<String> {
        None
    }
}

const PW: &str = "siren-pass";
const LONG: &str = "Long/Long/01 - Long.flac";

#[derive(Clone)]
struct Server {
    name: &'static str,
    dav: bool,
    port: u16,
    share: &'static str,
    plain: bool,
    pin: String,
}

impl Server {
    fn open(&self, pw: &str) -> Asked<Box<dyn Folder>> {
        let (host, user) = ("127.0.0.1", "siren");
        Ok(if self.dav {
            Box::new(Dav::new(
                host,
                self.port,
                self.share,
                user,
                Some(pw),
                &self.pin,
                Arc::new(NoOld),
            )?)
        } else {
            Box::new(Ftp::new(
                host,
                self.port,
                user,
                Some(pw),
                self.plain,
                &self.pin,
                Arc::new(NoOld),
            ))
        })
    }

    fn kind(&self, pw: &str, dir: &str) -> Option<Kind> {
        self.open(pw).and_then(|f| f.list(dir)).err().map(|e| e.kind)
    }
}

fn lab() -> Option<(PathBuf, Vec<Server>)> {
    let lab = PathBuf::from(std::env::var_os("NET_LAB")?);
    let der = Command::new("openssl")
        .args(["x509", "-outform", "DER", "-in"])
        .arg(lab.join("cert/cert.pem"))
        .output()
        .unwrap();
    let pin = siren_net::server::fingerprint(&der.stdout);
    let s = |name, dav, port, share, plain| Server {
        name,
        dav,
        port,
        share,
        plain,
        pin: if plain { String::new() } else { pin.clone() },
    };
    let l = vec![
        s("apache", true, 8443, "dav", false),
        s("apache-digest", true, 8443, "digest", false),
        s("nginx", true, 8444, "", false),
        s("wsgidav", true, 8445, "", false),
        s("vsftpd-plain", false, 2121, "", true),
        s("vsftpd-tls", false, 2122, "", false),
        s("vsftpd-implicit", false, 990, "", false),
        s("proftpd-tls", false, 2123, "", false),
        s("proftpd-plain", false, 2123, "", true),
        s("pureftpd-tls", false, 2124, "", false),
    ];
    let only = std::env::var("NET_LAB_ONLY").unwrap_or_default();
    Some((
        lab.join("music"),
        l.into_iter().filter(|s| s.name.starts_with(&only)).collect(),
    ))
}

/// Every server at once, each on a thread of its own.
fn each(f: impl Fn(&Path, &Server) + Sync) {
    let Some((music, l)) = lab() else {
        return;
    };
    let bad: Vec<_> = thread::scope(|t| {
        let all: Vec<_> = l.iter().map(|s| (s.name, t.spawn(|| f(&music, s)))).collect();
        all.into_iter()
            .filter_map(|(n, j)| j.join().is_err().then_some(n))
            .collect()
    });
    assert!(bad.is_empty(), "{bad:?}");
}

fn files(at: &Path, under: &str, out: &mut BTreeMap<String, fs::Metadata>) {
    for e in fs::read_dir(at.join(under)).unwrap() {
        let e = e.unwrap();
        let name = e.file_name().into_string().unwrap();
        let path = if under.is_empty() {
            name
        } else {
            format!("{under}/{name}")
        };
        if path.starts_with("Big") || path.starts_with("Flat") {
            continue;
        }
        let m = fs::metadata(e.path()).unwrap();
        if m.is_dir() {
            files(at, &path, out);
        }
        out.insert(path, m);
    }
}

fn walk(f: &dyn Folder, dir: &str, out: &mut BTreeMap<String, Entry>) {
    for e in f.list(dir).unwrap() {
        if e.path.starts_with("Big") || e.path.starts_with("Flat") {
            continue;
        }
        if e.dir {
            walk(f, &e.path, out);
        }
        out.insert(e.path.clone(), e);
    }
}

#[test]
fn signing_in() {
    each(|_, s| {
        if !s.plain {
            let mut other = s.clone();
            other.pin.clear();
            let e = other.open(PW).and_then(|f| f.list("")).unwrap_err();
            assert_eq!((e.kind, e.cert.as_ref()), (Kind::Cert, Some(&s.pin)));
            other.pin = "ab".repeat(32);
            assert_eq!(other.kind(PW, ""), Some(Kind::CertChanged));
        }
        assert_eq!(s.kind("wrong", ""), Some(Kind::SignIn));
        let mut away = s.clone();
        away.port = 1;
        assert_eq!(away.kind(PW, ""), Some(Kind::Unreachable));
        assert_eq!(s.kind(PW, "no such folder"), Some(Kind::NoFolder));
        assert_eq!(s.open(PW).unwrap().stat("Long/no such song.flac"), Ok(None));
        if s.name == "vsftpd-plain" {
            let mut sealed = s.clone();
            sealed.plain = false;
            assert_eq!(sealed.kind(PW, ""), Some(Kind::NoTls));
        }
    });
}

#[test]
fn every_file_is_found_as_it_is_and_read() {
    each(|music, s| {
        let f = s.open(PW).unwrap();
        let (mut got, mut want) = (BTreeMap::new(), BTreeMap::new());
        walk(&*f, "", &mut got);
        files(music, "", &mut want);
        assert_eq!(
            got.keys().collect::<Vec<_>>(),
            want.keys().collect::<Vec<_>>(),
            "{}",
            s.name
        );
        for (p, e) in &got {
            let m = &want[p];
            assert_eq!(e.dir, m.is_dir(), "{p}");
            if e.dir {
                continue;
            }
            assert_eq!(e.size, m.len() as i64, "{p}");
            let at = m
                .modified()
                .unwrap()
                .duration_since(std::time::UNIX_EPOCH)
                .unwrap()
                .as_millis() as i64;
            // (a LIST has the day only)
            assert!(
                e.modified > 0 && (e.modified - at).abs() < 2 * 86_400_000,
                "{p} {} {at}",
                e.modified
            );
            if e.size >= 3_000_000 {
                continue;
            }
            let mut b = vec![0; e.size as usize];
            let mut n = 0;
            while n < b.len() {
                let most = b.len().min(n + 64 * 1024);
                let g = f.read(p, n as i64, &mut b[n..most]).unwrap();
                assert!(g > 0, "{p}");
                n += g;
            }
            assert!(b == fs::read(music.join(p)).unwrap(), "{p}");
            assert_eq!(f.read(p, e.size, &mut [0; 10]), Ok(0), "{p}");
        }
    });
}

#[test]
fn seeks_and_readers_at_once() {
    each(|music, s| {
        let whole = fs::read(music.join(LONG)).unwrap();
        let f = s.open(PW).unwrap();
        let begin = Instant::now();
        let mut waits: Vec<Duration> = thread::scope(|t| {
            let l: Vec<_> = (1..=3u64)
                .map(|seed| {
                    let (f, whole) = (&f, &whole);
                    t.spawn(move || {
                        let mut x = seed.wrapping_mul(0x9E37_79B9_7F4A_7C15);
                        let mut waits = Vec::new();
                        for _ in 0..12 {
                            x = x
                                .wrapping_mul(6_364_136_223_846_793_005)
                                .wrapping_add(1_442_695_040_888_963_407);
                            let mut pos = ((x >> 16) % (whole.len() as u64 - 3_000_000)) as usize;
                            let t = Instant::now();
                            for k in 0..4 {
                                let mut b = vec![0; 200_000];
                                let mut got = 0;
                                while got < b.len() {
                                    let g = f.read(LONG, (pos + got) as i64, &mut b[got..]).unwrap();
                                    assert!(g > 0);
                                    got += g;
                                }
                                if k == 0 {
                                    waits.push(t.elapsed());
                                }
                                assert!(b == whole[pos..pos + b.len()]);
                                pos += b.len();
                            }
                        }
                        waits
                    })
                })
                .collect();
            l.into_iter().flat_map(|j| j.join().unwrap()).collect()
        });
        waits.sort();
        let t = Instant::now();
        let mut b = vec![0; 512 * 1024];
        let mut pos = 0;
        loop {
            match f.read(LONG, pos as i64, &mut b).unwrap() {
                0 => break,
                n => pos += n,
            }
        }
        assert_eq!(pos, whole.len());
        println!(
            "NETLAB {} seek median {:?}, most {:?}; {} MB in {:?}; all {:?}",
            s.name,
            waits[waits.len() / 2],
            waits[waits.len() - 1],
            pos / 1_000_000,
            t.elapsed(),
            begin.elapsed()
        );
    });
}

#[test]
fn a_connection_cut_off_is_made_again() {
    each(|music, s| {
        let f = s.open(PW).unwrap();
        let mut b = vec![0; 300_000];
        assert!(f.read(LONG, 0, &mut b).unwrap() > 0);
        f.reset();
        let whole = fs::read(music.join(LONG)).unwrap();
        let mut got = 0;
        while got < 1000 {
            got += f.read(LONG, 300_000 + got as i64, &mut b[got..1000]).unwrap();
        }
        assert!(b[..1000] == whole[300_000..301_000]);
    });
}
