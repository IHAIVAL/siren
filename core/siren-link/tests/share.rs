//! What two or three of the user's Sirens keep the same, over a wire of the test's own.

use siren_link::share::{Edit, Exchange, Home, Places, Thing, Timing, Word};
use siren_lyrics::kept::{Pick, Pin, read_pin, write_pin};
use siren_play::song::PhoneSong;
use siren_store::Scratch;
use siren_sync::entry::{Entry, LIKED, LOCAL, SPOTIFY};
use siren_sync::playlists::{Now, Playlists};
use siren_sync::sending::Sending;
use siren_sync::servers::Server;
use siren_text::json::{self, Object, Value};
use std::collections::{BTreeMap, VecDeque};
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicI64, AtomicUsize, Ordering::*};
use std::sync::{Arc, Mutex};

struct Phone {
    name: &'static str,
    liked: &'static str,
    clock: AtomicI64,
    lists: Arc<Mutex<Playlists>>,
    files: Mutex<Vec<PhoneSong>>,
    timing: Mutex<BTreeMap<String, Timing>>,
    relinked: Mutex<Vec<String>>,
    servers: Mutex<Vec<Server>>,
    stamps: Mutex<BTreeMap<String, i64>>,
    came: AtomicUsize,
}

impl Phone {
    fn at(&self) -> Now {
        Now {
            ms: self.clock.load(SeqCst),
            device: self.name.into(),
            liked_name: self.liked.into(),
        }
    }
}

impl Home for Phone {
    fn now(&self) -> i64 {
        self.clock.load(SeqCst)
    }
    fn pack(&self, text: &str) -> String {
        format!("packed {text}")
    }
    fn unpack(&self, packed: &str) -> Option<String> {
        packed.strip_prefix("packed ").map(str::to_owned)
    }
    fn came(&self, _: &str) {
        self.came.fetch_add(1, SeqCst);
    }
    fn files(&self) -> Vec<PhoneSong> {
        self.files.lock().unwrap().clone()
    }
    fn edit(&self, change: Edit) {
        change(&mut self.lists.lock().unwrap(), &self.at());
    }
    fn timing(&self, song: &str) -> Timing {
        let none = Timing { shift: 0, start: -1 };
        self.timing.lock().unwrap().get(song).copied().unwrap_or(none)
    }
    fn set_timing(&self, song: &str, t: Timing) {
        self.timing.lock().unwrap().insert(song.into(), t);
    }
    fn timed(&self) -> Vec<String> {
        self.timing.lock().unwrap().keys().cloned().collect()
    }
    fn relinked(&self, song: &str) {
        self.relinked.lock().unwrap().push(song.into());
    }
    fn servers(&self) -> Vec<Server> {
        self.servers.lock().unwrap().clone()
    }
    fn server_stamps(&self) -> BTreeMap<String, i64> {
        self.stamps.lock().unwrap().clone()
    }
    fn put_server(&self, s: Server, at: i64) {
        self.stamps.lock().unwrap().insert(s.id.clone(), at);
        let mut l = self.servers.lock().unwrap();
        l.retain(|x| x.id != s.id);
        l.push(s);
    }
    fn drop_server(&self, id: &str, at: i64) {
        self.stamps.lock().unwrap().insert(id.into(), -at);
        self.servers.lock().unwrap().retain(|s| s.id != id);
    }
}

struct Device {
    phone: Arc<Phone>,
    x: Mutex<Exchange>,
    sending: Arc<Mutex<Sending>>,
    pins: PathBuf,
    stamps: PathBuf,
    _dir: Scratch,
}

impl Device {
    fn new(name: &'static str, liked: &'static str) -> Self {
        let dir = Scratch::new(&format!("share_{name}"));
        let mut phone = Phone {
            name,
            liked,
            clock: 1_000.into(),
            lists: Arc::new(Mutex::new(Playlists::open(dir.path("none"), &Now::default()).0)),
            files: Mutex::default(),
            timing: Mutex::default(),
            relinked: Mutex::default(),
            servers: Mutex::default(),
            stamps: Mutex::default(),
            came: 0.into(),
        };
        phone.lists = Arc::new(Mutex::new(Playlists::open(dir.path(""), &phone.at()).0));
        let phone = Arc::new(phone);
        let sending = Arc::new(Mutex::new(Sending::open(dir.path(""))));
        let (pins, stamps) = (dir.path("pins"), dir.path("ly.json"));
        let x = Self::exchange(&phone, &sending, &pins, &stamps);
        Self {
            phone,
            x: Mutex::new(x),
            sending,
            pins,
            stamps,
            _dir: dir,
        }
    }

    fn exchange(phone: &Arc<Phone>, sending: &Arc<Mutex<Sending>>, pins: &Path, stamps: &Path) -> Exchange {
        let places = Places {
            playlists: phone.lists.clone(),
            sending: sending.clone(),
            pins: pins.into(),
            stamps: stamps.into(),
        };
        Exchange::new(phone.name, places, phone.clone())
    }

    /// The app is closed and opened again.
    fn restart(&self) {
        *self.x.lock().unwrap() = Self::exchange(&self.phone, &self.sending, &self.pins, &self.stamps);
    }

    fn x(&self) -> std::sync::MutexGuard<'_, Exchange> {
        self.x.lock().unwrap()
    }
    fn clock(&self, at: i64) {
        self.phone.clock.store(at, SeqCst);
    }

    fn change<T>(&self, id: &str, f: impl FnOnce(&mut Playlists, &Now) -> T) -> T {
        let r = f(&mut self.phone.lists.lock().unwrap(), &self.phone.at());
        self.x().changed(Thing::Playlist, id);
        r
    }
    fn create(&self, name: &str, desc: &str) -> String {
        let id = self.change("", |l, now| l.create(name, desc, now)).id;
        self.x().changed(Thing::Playlist, &id);
        id
    }
    fn add(&self, id: &str, l: Vec<Entry>) {
        self.change(id, |p, now| p.add(id, l, now));
    }
    fn like(&self, e: Entry) {
        self.change(LIKED, |p, now| p.toggle_liked(e, now));
    }
    fn songs(&self, id: &str) -> Vec<(String, String)> {
        let l = self.phone.lists.lock().unwrap();
        let p = l.get(id).expect("the playlist");
        p.tracks.iter().map(|e| (e.title.clone(), e.id.clone())).collect()
    }
    fn titles(&self, id: &str) -> Vec<String> {
        self.songs(id).into_iter().map(|s| s.0).collect()
    }
    fn ids(&self, id: &str) -> Vec<String> {
        self.songs(id).into_iter().map(|s| s.1).collect()
    }
    fn has(&self, id: &str) -> bool {
        self.phone.lists.lock().unwrap().get(id).is_some()
    }
    fn name_of(&self, id: &str) -> String {
        self.phone.lists.lock().unwrap().get(id).unwrap().name.clone()
    }

    fn pin(&self, song: &str) -> PathBuf {
        self.pins.join(format!("{}.json", sha1(song)))
    }
    fn no_lyrics(&self, song: &str) {
        let none = Pick {
            provider: "none".into(),
            id: String::new(),
            title: String::new(),
            artist: String::new(),
            duration_ms: 0,
        };
        let p = Pin {
            picked: none,
            lyrics: None,
            sync: None,
            sync_lyrics: None,
            fill: None,
            laid_before: false,
        };
        assert!(write_pin(&self.pin(song), song, &p, self.phone.now()));
        self.x().changed(Thing::LyricsLink, song);
    }
    fn time(&self, song: &str, shift: i64) {
        self.phone.set_timing(song, Timing { shift, start: -1 });
        self.x().changed(Thing::LyricsTiming, song);
    }

    /// Every document here.
    fn digest(&self) -> Value {
        self.x().met("").remove(0).2
    }
}

/// SHA-1 of the one song's id used here.
fn sha1(song: &str) -> &'static str {
    assert_eq!(song, SONG);
    "b26034c55d9f558c51ff85c24baf710b1abffaf5"
}
const SONG: &str = "spotify:abc";

/// Carries `out` of `from` and every answer to it, until nobody says anything; how many words.
fn settle(all: &[&Device], from: &Device, out: Vec<Word>) -> usize {
    let mut wire: VecDeque<(&str, Word)> = out.into_iter().map(|w| (from.phone.name, w)).collect();
    let mut n = 0;
    while let Some((from, (to, kind, body))) = wire.pop_front() {
        n += 1;
        assert!(n < 1_000, "they never settle");
        let d = all.iter().find(|d| d.phone.name == to).expect("in reach");
        let body = json::object(&body.written()).unwrap();
        wire.extend(
            d.x()
                .heard(from, from, kind, &body)
                .into_iter()
                .map(|w| (d.phone.name, w)),
        );
    }
    n
}

fn meet(a: &Device, b: &Device) -> usize {
    let (x, y) = (a.x().met(b.phone.name), b.x().met(a.phone.name));
    settle(&[a, b], a, x) + settle(&[a, b], b, y)
}

fn push(a: &Device, to: &[&Device]) -> usize {
    let names: Vec<String> = to.iter().map(|d| d.phone.name.into()).collect();
    let out = a.x().push(&names);
    let mut all = to.to_vec();
    all.push(a);
    settle(&all, a, out)
}

fn two() -> (Device, Device) {
    (Device::new("devA", "좋아요"), Device::new("devB", "Liked"))
}

fn sp(id: &str) -> Entry {
    Entry {
        source: SPOTIFY.into(),
        id: id.into(),
        uri: format!("spotify:track:{id}"),
        title: format!("T{id}"),
        artist: format!("A{id}"),
        duration_ms: 200_000,
        ..Entry::default()
    }
}

fn file(id: &str, title: &str) -> Entry {
    Entry {
        source: LOCAL.into(),
        id: id.into(),
        uri: format!("content://media/external/audio/media/{id}"),
        title: title.into(),
        artist: "Band".into(),
        duration_ms: 180_000,
        ..Entry::default()
    }
}

fn on_phone(id: i64, title: &str) -> PhoneSong {
    PhoneSong {
        id,
        uri: format!("content://media/external/audio/media/{id}"),
        ytm: None,
        ..PhoneSong::of_ytm("", title.into(), "Band".into(), String::new(), 180_000, String::new())
    }
}

fn server(name: &str) -> Server {
    Server {
        id: "0a1b2c3d".into(),
        kind: "ftp".into(),
        name: name.into(),
        host: "nas.local".into(),
        port: 21,
        share: String::new(),
        folders: vec!["Music".into()],
        user: "me".into(),
        domain: String::new(),
        plain: true,
        pin: "ab".repeat(32),
    }
}

#[test]
fn a_playlist_and_likes_made_on_one_show_on_the_other_when_they_meet() {
    let (a, b) = two();
    let p = a.create("Road trip", "summer");
    a.add(&p, vec![sp("1"), sp("2")]);
    a.like(sp("9"));
    meet(&a, &b);
    assert_eq!(b.titles(&p), ["T1", "T2"]);
    assert_eq!(b.phone.lists.lock().unwrap().get(&p).unwrap().desc, "summer");
    assert_eq!(b.ids(LIKED), ["9"]);
    assert_eq!(b.name_of(LIKED), "Liked", "each device names them in its own language");
    assert_eq!(a.name_of(LIKED), "좋아요");
    // they meet again with nothing changed: only the two digests go
    assert_eq!(meet(&a, &b), 2);
    assert_eq!(a.digest(), b.digest());
}

#[test]
fn a_change_while_together_goes_across_at_once() {
    let (a, b) = two();
    meet(&a, &b);
    let p = a.create("Now", "");
    a.add(&p, vec![sp("1")]);
    push(&a, &[&b]);
    assert_eq!(b.titles(&p), ["T1"]);
    b.clock(2_000);
    b.change(&p, |l, now| l.rename(&p, "Later", "", now));
    push(&b, &[&a]);
    assert_eq!(a.name_of(&p), "Later");
    // what was sent was forgotten
    assert_eq!(push(&a, &[&b]) + push(&b, &[&a]), 0);
}

#[test]
fn changes_on_both_while_apart_end_the_same() {
    let (a, b) = two();
    let p = a.create("Mix", "");
    a.add(&p, vec![sp("1"), sp("2"), sp("3")]);
    meet(&a, &b);
    // a adds; b takes one out and moves another; nobody to push to
    a.clock(2_000);
    a.add(&p, vec![sp("4")]);
    push(&a, &[]);
    b.clock(2_100);
    b.change(&p, |l, now| l.remove(&p, 1, now));
    b.change(&p, |l, now| l.move_track(&p, 1, 0, now));
    push(&b, &[]);
    meet(&a, &b);
    // (b's order is the later one; a's new song stays right after the one it followed)
    assert_eq!(a.titles(&p), ["T3", "T4", "T1"]);
    assert_eq!(b.titles(&p), a.titles(&p));
}

#[test]
fn a_song_liked_on_both_before_they_first_meet_is_liked_once() {
    let (a, b) = two();
    a.like(sp("1"));
    a.like(sp("2"));
    b.like(sp("1"));
    meet(&a, &b);
    assert_eq!((a.ids(LIKED).len(), b.ids(LIKED).len()), (2, 2));
    assert_eq!(a.digest(), b.digest());
    // taken back on b: gone on a too, not brought back by a's own row
    b.clock(5_000);
    b.like(sp("1"));
    push(&b, &[&a]);
    assert_eq!(a.ids(LIKED), ["2"]);
    meet(&a, &b);
    assert_eq!(b.ids(LIKED), ["2"]);
}

#[test]
fn a_deleted_playlist_goes_everywhere() {
    let (a, b) = two();
    let p = a.create("Old", "");
    meet(&a, &b);
    assert!(b.has(&p));
    b.clock(3_000);
    b.change(&p, |l, now| l.delete(&p, now));
    push(&b, &[]);
    for _ in 0..2 {
        meet(&a, &b);
        assert!(!a.has(&p) && !b.has(&p));
    }
}

#[test]
fn another_devices_file_is_this_ones_same_song_or_a_stand_in() {
    let (a, b) = two();
    let p = a.create("Files", "");
    a.add(&p, vec![file("11", "Rain"), file("12", "Snow")]);
    b.phone.files.lock().unwrap().push(on_phone(905, "Rain"));
    meet(&a, &b);
    let t = b.phone.lists.lock().unwrap().get(&p).unwrap().tracks.clone();
    assert_eq!(
        (&*t[0].id, &*t[0].uri),
        ("905", "content://media/external/audio/media/905")
    );
    assert_eq!((&*t[1].id, &*t[1].uri), ("xdevA_12", "sirenlink://devA/12"));
    assert_eq!(a.ids(&p), ["11", "12"], "they go back as a's files");
    // the song is copied onto b later: found when they next meet
    b.phone.files.lock().unwrap().push(on_phone(906, "Snow"));
    assert_eq!(meet(&a, &b), 2);
    assert_eq!(b.ids(&p), ["905", "906"]);
    assert_eq!(a.ids(&p), ["11", "12"]);
    // another length: another recording
    let c = Device::new("devC", "Liked");
    let long = PhoneSong {
        duration_ms: 183_001,
        ..on_phone(7, "Rain")
    };
    c.phone.files.lock().unwrap().push(long);
    meet(&a, &c);
    assert_eq!(c.ids(&p), ["xdevA_11", "xdevA_12"]);
}

#[test]
fn a_playlists_copy_on_spotify_is_the_same_one_on_every_device() {
    let (a, b) = two();
    let p = a.create("Mix", "");
    a.sending.lock().unwrap().adopt(&p, "sp0tify", 1);
    meet(&a, &b);
    assert_eq!(b.sending.lock().unwrap().state().copy_of(&p), Some("sp0tify"));
    assert_eq!(meet(&a, &b), 2);
}

#[test]
fn the_music_servers_are_the_same_on_both() {
    let (a, b) = two();
    let s = server("NAS");
    a.phone.put_server(s.clone(), 5);
    let words = a.x().met("devB");
    assert_eq!(words.len(), 1);
    meet(&a, &b);
    let bare = |s: &Server| Server {
        pin: String::new(),
        ..s.clone()
    };
    assert_eq!(
        *b.phone.servers.lock().unwrap(),
        [bare(&s)],
        "no trusted certificate goes along"
    );
    let before = a.phone.came.load(SeqCst) + b.phone.came.load(SeqCst);
    meet(&a, &b);
    assert_eq!(
        a.phone.came.load(SeqCst) + b.phone.came.load(SeqCst),
        before,
        "nothing more to say"
    );
    b.phone.put_server(server("거실"), 9);
    b.x().changed(Thing::Server, &s.id);
    push(&b, &[&a]);
    assert_eq!(a.phone.servers.lock().unwrap()[0].name, "거실");
    a.phone.drop_server(&s.id, 12);
    meet(&a, &b);
    assert!(b.phone.servers.lock().unwrap().is_empty());
    // an older change of a third device does not bring it back
    let c = Device::new("devC", "Liked");
    c.phone.put_server(s, 7);
    meet(&c, &b);
    assert!(b.phone.servers.lock().unwrap().is_empty() && c.phone.servers.lock().unwrap().is_empty());
}

#[test]
fn a_servers_song_is_the_same_on_both() {
    let (a, b) = two();
    let net = |n: u32, title: &str| Entry {
        id: format!("net.0a1b2c3d.{n:016x}"),
        uri: format!("siren-net://x/{n}"),
        ..file("", title)
    };
    a.phone.put_server(server("NAS"), 5);
    b.phone.files.lock().unwrap().push(on_phone(905, "Rain"));
    let p = a.create("Files", "");
    a.add(&p, vec![net(1, "Rain"), net(2, "Snow")]);
    // only the playlist this time: without the server, b's own file of the song plays
    push(&a, &[&b]);
    assert_eq!(b.ids(&p), ["905".to_owned(), net(2, "").id]);
    // the server comes with the first meeting, its songs take the place of b's file then or at the next
    meet(&a, &b);
    assert_eq!(b.phone.servers.lock().unwrap().len(), 1);
    meet(&a, &b);
    assert_eq!(b.ids(&p), [net(1, "").id, net(2, "").id]);
    assert_eq!(a.digest(), b.digest());
}

#[test]
fn lyrics_linked_by_hand_and_timing_go_across() {
    let (a, b) = two();
    a.no_lyrics(SONG);
    a.time(SONG, 750);
    meet(&a, &b);
    assert!(read_pin(&b.pin(SONG), SONG).unwrap().lyrics.is_none());
    assert_eq!(*b.phone.relinked.lock().unwrap(), [SONG]);
    assert_eq!(b.phone.timing(SONG), Timing { shift: 750, start: -1 });
    // b puts the timing back later; a's link stays
    b.clock(9_000);
    b.time(SONG, 0);
    push(&b, &[&a]);
    assert_eq!(a.phone.timing(SONG).shift, 0);
    assert!(a.pin(SONG).exists());
    // a takes the link back while apart, and is closed before they meet
    a.clock(9_500);
    std::fs::remove_file(a.pin(SONG)).unwrap();
    a.x().changed(Thing::LyricsLink, SONG);
    a.restart();
    meet(&a, &b);
    assert!(!b.pin(SONG).exists());
    assert_eq!(meet(&a, &b), 2);
}

#[test]
fn a_broken_or_foreign_document_is_dropped() {
    let (a, _) = two();
    for (n, z) in [
        ("pl_upl_x", "not packed"),
        ("pl_upl_x", "packed {\"id\":\"upl_x\""),
        ("pl_../../x", "packed {\"id\":\"../../x\"}"),
        ("pl_upl_y", "packed {\"id\":\"upl_z\",\"v\":1}"),
        ("ns_../x", "packed {\"key\":\"../x\"}"),
        ("ly_x", "packed {\"key\":\"apple:1\"}"),
        ("xx_1", "packed {}"),
    ] {
        let body = Object::new().put("n", n).put("z", z).into();
        assert!(a.x().heard("devX", "X", "doc", &body).is_empty(), "{n}");
    }
    assert_eq!(a.phone.came.load(SeqCst), 0);
}
