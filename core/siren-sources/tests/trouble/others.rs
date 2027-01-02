//! Songs another of the user's devices lends: played from there, and from here once they are copied.

use super::app::Phone;
use siren_play::song::PhoneSong;
use siren_sources::folders::Others;
use siren_sources::folders::fs::{Asked, Entry, Failure, Folder, Kind};
use std::collections::BTreeMap;
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, AtomicU32, Ordering::SeqCst};
use std::sync::{Arc, Mutex};

/// One device and the files it lends.
#[derive(Default)]
struct Tablet {
    files: Mutex<BTreeMap<String, (i64, Vec<u8>)>>,
    away: AtomicBool,
    asked: AtomicU32,
}

impl Tablet {
    fn put(&self, path: &str, modified: i64, bytes: &[u8]) {
        self.files.lock().unwrap().insert(path.into(), (modified, bytes.into()));
    }

    fn there(&self) -> Asked<()> {
        self.asked.fetch_add(1, SeqCst);
        match self.away.load(SeqCst) {
            true => Err(Failure::new(Kind::Unreachable, "away")),
            false => Ok(()),
        }
    }
}

struct Lent(Arc<Tablet>);

impl Folder for Lent {
    fn list(&self, _: &str) -> Asked<Vec<Entry>> {
        panic!("another device tells no names of its files");
    }

    fn stat(&self, path: &str) -> Asked<Option<Entry>> {
        self.0.there()?;
        let files = self.0.files.lock().unwrap();
        Ok(files.get(path).map(|(modified, b)| Entry {
            path: path.into(),
            size: b.len() as i64,
            modified: *modified,
            ..Entry::default()
        }))
    }

    fn read(&self, path: &str, pos: i64, buf: &mut [u8]) -> Asked<usize> {
        self.0.there()?;
        let files = self.0.files.lock().unwrap();
        let (_, b) = files.get(path).ok_or(Failure::new(Kind::NoFolder, "none"))?;
        let b = &b[(pos as usize).min(b.len())..];
        let n = b.len().min(buf.len());
        buf[..n].copy_from_slice(&b[..n]);
        Ok(n)
    }
}

struct Devices(Arc<Tablet>);

impl Others for Devices {
    fn is_there(&self, device: &str) -> bool {
        device == "tab" && !self.0.away.load(SeqCst)
    }

    fn folder(&self, device: &str) -> Arc<dyn Folder> {
        assert_eq!(device, "tab");
        Arc::new(Lent(self.0.clone()))
    }
}

fn phone() -> (Phone, Arc<Tablet>) {
    let (p, t) = (Phone::new(), Arc::new(Tablet::default()));
    p.music.start();
    p.music.lend_from(Arc::new(Devices(t.clone())));
    p.music.on_network(Some("wifi".into()), true);
    for n in 1..=20 {
        t.put(&format!("song/{n}"), 7, &[n; 3000]);
    }
    (p, t)
}

fn net(n: u8) -> String {
    format!("link.tab.{n}")
}

fn bytes(p: &Phone, net: &str) -> Option<Vec<u8>> {
    let (song, mut all) = (p.music.song(net)?, vec![0; 3000]);
    let mut at = 0;
    while at < all.len() {
        match song.read(at as i64, &mut all[at..]).ok()? {
            0 => return None,
            n => at += n,
        }
    }
    Some(all)
}

#[test]
fn a_song_plays_from_the_device_it_is_on() {
    let (p, t) = phone();
    assert!(p.music.playable(&net(3)));
    assert_eq!(bytes(&p, &net(3)), Some(vec![3; 3000]));
    assert_eq!(p.music.size(&net(3)), 3000);
    // (a song that device has not, a device nobody knows)
    assert!(p.music.song("link.tab.999").is_none());
    assert!(p.music.song("link.pc.3").is_none());
    assert!(!p.music.playable("link.pc.3"));
    // an id with a dot in it, as a song of a PC's folder has
    t.put("song/net.00000000.ab", 7, &[9; 3000]);
    assert_eq!(bytes(&p, "link.tab.net.00000000.ab"), Some(vec![9; 3000]));
}

/// The device leaves in the middle of the queue: what is copied still plays, and only that.
#[test]
fn the_songs_copied_ahead_play_on_when_the_device_is_away() {
    let (p, t) = phone();
    let later: Vec<String> = (3..=20).map(net).collect();
    p.music.playing(Some(&net(1)), Some(&net(2)), &later);
    t.away.store(true, SeqCst);
    let asked = t.asked.load(SeqCst);
    for n in 1..=12 {
        assert!(p.music.playable(&net(n)), "{n}");
        assert_eq!(bytes(&p, &net(n)), Some(vec![n; 3000]), "{n}");
    }
    assert_eq!(t.asked.load(SeqCst), asked, "asked for what is here");
    assert!(!p.music.playable(&net(13)));
    assert!(p.music.song(&net(13)).is_none());
}

/// Its file there was changed since: what this device knew of it is not played.
#[test]
fn a_file_changed_there_is_fetched_anew() {
    let (p, t) = phone();
    assert_eq!(bytes(&p, &net(1)), Some(vec![1; 3000]));
    t.put("song/1", 8, &[111; 3000]);
    assert_eq!(bytes(&p, &net(1)), Some(vec![111; 3000]));
    t.files.lock().unwrap().remove("song/1");
    assert!(p.music.song(&net(1)).is_none());
}

#[test]
fn its_picture_and_words_come_along() {
    let (p, t) = phone();
    t.put("art/4", 0, b"PICTURE");
    t.put("words/4", 0, b"[00:01.00]La");
    let song = |n: u8, album: &str| {
        p.music.other_song(PhoneSong {
            net: Some(net(n)),
            album: album.into(),
            artist: "Band".into(),
            ..PhoneSong::default()
        })
    };
    let file = |s: &PhoneSong| PathBuf::from(s.art.strip_prefix("file://").unwrap());
    let (four, five) = (song(4, "LP"), song(5, "LP"));
    assert_eq!(four.art, five.art, "one picture for an album");
    assert_ne!(song(6, "").art, song(7, "").art, "a song of no album has its own");
    assert_eq!(p.music.words(&net(4)).as_deref(), Some("[00:01.00]La"));
    assert_eq!(p.music.words(&net(5)), None);

    t.away.store(true, SeqCst);
    assert!(!p.music.make_art(&file(&four)));
    t.away.store(false, SeqCst);
    assert!(p.music.make_art(&file(&four)) && file(&four).exists());
    // (none there: asked once)
    let none = file(&song(6, ""));
    assert!(!p.music.make_art(&none));
    let asked = t.asked.load(SeqCst);
    assert!(!p.music.make_art(&none));
    assert_eq!(t.asked.load(SeqCst), asked);
    // a song of the phone's own is left as it is
    let own = PhoneSong {
        art: "content://1".into(),
        ..PhoneSong::default()
    };
    assert_eq!(p.music.other_song(own.clone()), own);
}

/// A queue handed over here may hold songs of a music server only the other device has: they are no songs of a server that is
/// there.
#[test]
fn a_song_of_a_server_this_device_has_not_can_not_be_played() {
    let (p, _) = phone();
    assert!(!p.music.playable("0a1b2c3d.00ff"));
}
