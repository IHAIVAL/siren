//! What two or three of the user's Sirens keep the same, over a wire of the test's own.

use siren_link::share::{
    Cover, CoverCrop, CoverPhoto, Edit, Exchange, GivenCover, Home, LookValue, NotSynced, Places, ROOM, SyncTrouble,
    Syncing, Thing, Timing, Word,
};
use siren_lyrics::kept::{Pick, Pin, read_pin, write_pin};
use siren_play::song::PhoneSong;
use siren_store::Scratch;
use siren_sync::entry::{Entry, LIKED, LOCAL, Playlist, SPOTIFY};
use siren_sync::merge::Doc;
use siren_sync::playlists::{Now, Playlists};
use siren_sync::sending::Sending;
use siren_sync::servers::Server;
use siren_text::json::{self, Object, Value};
use std::collections::{BTreeMap, VecDeque};
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, AtomicI64, Ordering::*};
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
    covers: Mutex<BTreeMap<String, Cover>>,
    /// The covers' files here.
    shelf: PathBuf,
    /// What is not here to have a cover.
    unknown: Mutex<Vec<String>>,
    /// How it looks, the settings it knows, and whether they are kept the same.
    looks: Mutex<BTreeMap<String, LookValue>>,
    knows: &'static [&'static str],
    same: AtomicBool,
    /// Bytes free.
    room: AtomicI64,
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
    fn synced(&self, _: Syncing) {}
    fn room(&self) -> i64 {
        self.room.load(SeqCst)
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
    fn covers(&self) -> Vec<String> {
        self.covers.lock().unwrap().keys().cloned().collect()
    }
    fn cover(&self, key: &str) -> Option<Cover> {
        self.covers.lock().unwrap().get(key).cloned()
    }
    fn put_cover(&self, key: &str, c: Cover) -> bool {
        let known = !self.unknown.lock().unwrap().iter().any(|k| k == key);
        if known {
            self.covers.lock().unwrap().insert(key.into(), c);
        }
        known
    }
    fn cover_files_wanted(&self) -> Vec<String> {
        let mut all: Vec<Cover> = self.covers.lock().unwrap().values().cloned().collect();
        all.sort_by_key(|c| -c.at);
        let names = all.into_iter().filter_map(|c| Some(c.given?.id + ".mp4"));
        names.filter(|n| !self.shelf.join(n).exists()).collect()
    }
    fn cover_file(&self, name: &str) -> Option<PathBuf> {
        assert!(!name.contains('/'), "{name}");
        Some(self.shelf.join(name)).filter(|f| f.exists())
    }
    fn cover_file_came(&self, name: &str, at: &Path) {
        std::fs::copy(at, self.shelf.join(name)).unwrap();
    }
    fn looks(&self) -> Vec<String> {
        let all = self.looks.lock().unwrap().keys().cloned().collect();
        if self.same.load(SeqCst) { all } else { Vec::new() }
    }
    fn look(&self, key: &str) -> Option<LookValue> {
        self.looks
            .lock()
            .unwrap()
            .get(key)
            .filter(|_| self.same.load(SeqCst))
            .cloned()
    }
    fn put_look(&self, key: &str, l: LookValue) -> bool {
        let takes = self.same.load(SeqCst) && self.knows.contains(&key);
        if takes {
            self.looks.lock().unwrap().insert(key.into(), l);
        }
        takes
    }
}

struct Device {
    phone: Arc<Phone>,
    x: Mutex<Exchange>,
    sending: Arc<Mutex<Sending>>,
    pins: PathBuf,
    stamps: PathBuf,
    parts: PathBuf,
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
            covers: Mutex::default(),
            shelf: dir.path("shelf"),
            unknown: Mutex::default(),
            looks: Mutex::default(),
            knows: if name == "old" {
                &["theme"]
            } else {
                &["theme", "accent", "wave"]
            },
            same: true.into(),
            room: i64::MAX.into(),
        };
        std::fs::create_dir_all(&phone.shelf).unwrap();
        phone.lists = Arc::new(Mutex::new(Playlists::open(dir.path(""), &phone.at()).0));
        let phone = Arc::new(phone);
        let sending = Arc::new(Mutex::new(Sending::open(dir.path(""))));
        let (pins, stamps, parts) = (dir.path("pins"), dir.path("ly.json"), dir.path("parts"));
        let x = Self::exchange(&phone, &sending, &pins, &stamps, &parts);
        Self {
            phone,
            x: Mutex::new(x),
            sending,
            pins,
            stamps,
            parts,
            _dir: dir,
        }
    }

    fn exchange(
        phone: &Arc<Phone>,
        sending: &Arc<Mutex<Sending>>,
        pins: &Path,
        stamps: &Path,
        parts: &Path,
    ) -> Exchange {
        let places = Places {
            playlists: phone.lists.clone(),
            sending: sending.clone(),
            pins: pins.into(),
            stamps: stamps.into(),
            parts: parts.into(),
        };
        Exchange::new(phone.name, places, phone.clone())
    }

    /// The app is closed and opened again.
    fn restart(&self) {
        *self.x.lock().unwrap() = Self::exchange(&self.phone, &self.sending, &self.pins, &self.stamps, &self.parts);
    }

    fn x(&self) -> std::sync::MutexGuard<'_, Exchange> {
        self.x.lock().unwrap()
    }
    fn clock(&self, at: i64) {
        self.phone.clock.store(at, SeqCst);
    }

    fn state(&self) -> Syncing {
        self.x().state()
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
    fn unlink(&self, song: &str) {
        std::fs::remove_file(self.pin(song)).unwrap();
        self.x().changed(Thing::LyricsLink, song);
    }
    fn time(&self, song: &str, shift: i64) {
        self.phone.set_timing(song, Timing { shift, start: -1 });
        self.x().changed(Thing::LyricsTiming, song);
    }

    /// The user gives `key` the video `id` of these bytes, or takes the cover off.
    fn give(&self, key: &str, at: i64, video: Option<(&str, &[u8])>) {
        let given = video.map(|(id, bytes)| {
            std::fs::write(self.phone.shelf.join(format!("{id}.mp4")), bytes).unwrap();
            GivenCover {
                id: id.into(),
                label: "Rain".into(),
                ms: 180_000,
                bytes: bytes.len() as i64,
                photo: None,
            }
        });
        let c = Cover {
            at,
            given,
            pictures: Vec::new(),
        };
        self.phone.covers.lock().unwrap().insert(key.into(), c);
        self.x().changed(Thing::Cover, key);
    }
    /// A setting of how it looks, set (or put back) at `at`.
    fn set_look(&self, key: &str, at: i64, value: Option<&str>) {
        let value = value.map(str::to_owned);
        self.phone
            .looks
            .lock()
            .unwrap()
            .insert(key.into(), LookValue { at, value });
        self.x().changed(Thing::Look, key);
    }
    fn looks(&self, key: &str) -> Option<String> {
        self.phone.looks.lock().unwrap().get(key).and_then(|l| l.value.clone())
    }
    fn video(&self, id: &str) -> Option<Vec<u8>> {
        std::fs::read(self.phone.shelf.join(format!("{id}.mp4"))).ok()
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
    settle_until(all, from, out, |_| false)
}

/// As [`settle`]; the link is lost before the first word that is `last`.
fn settle_until(all: &[&Device], from: &Device, out: Vec<Word>, last: impl Fn(&Word) -> bool) -> usize {
    let mut wire: VecDeque<(&str, Word)> = out.into_iter().map(|w| (from.phone.name, w)).collect();
    let mut n = 0;
    while let Some((from, word)) = wire.pop_front() {
        if last(&word) {
            break;
        }
        let (to, kind, body) = word;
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

/// As the link does it: what both say first is on its way at the same time.
fn meet_at_once(a: &Device, b: &Device) {
    let (x, y) = (a.x().met(b.phone.name), b.x().met(a.phone.name));
    let hears = |d: &Device, from: &Device, l: Vec<Word>| -> Vec<Word> {
        let hear = |(_, kind, body): Word| d.x().heard(from.phone.name, from.phone.name, kind, &body);
        l.into_iter().flat_map(hear).collect()
    };
    let (mut to_b, mut to_a) = (x, y);
    while !to_a.is_empty() || !to_b.is_empty() {
        (to_a, to_b) = (hears(b, a, to_b), hears(a, b, to_a));
    }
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

/// More songs than one word of the link holds (1.4 million characters).
fn thousands(from: usize) -> Vec<Entry> {
    (from..from + 5_000).map(|i| sp(&format!("{i:022}"))).collect()
}

#[test]
fn likes_by_the_thousand_go_across_in_pieces() {
    let (a, b) = two();
    a.change(LIKED, |l, now| l.import_liked(thousands(0), now));
    b.like(sp("9"));
    let words = a.x().met("b");
    assert!(words.iter().all(|w| w.2.written().len() < 1 << 20));
    meet(&a, &b);
    assert_eq!(b.ids(LIKED).len(), 5_001);
    assert!(a.digest() == b.digest(), "the same on both");
    assert_eq!(meet(&a, &b), 2, "nothing more to say");
    // a like, a take-back, and lists that are long on both
    b.clock(3_000);
    b.like(sp("10"));
    push(&b, &[&a]);
    a.clock(4_000);
    a.like(sp("9"));
    push(&a, &[&b]);
    let ids = a.ids(LIKED);
    assert!(ids.contains(&"10".into()) && !ids.contains(&"9".into()));
    assert_eq!(ids.len(), 5_001);
    assert!(b.ids(LIKED) == ids);
    b.change(LIKED, |l, now| l.import_liked(thousands(4_000), now));
    a.change(LIKED, |l, now| l.import_liked(thousands(4_500), now));
    push(&a, &[]);
    push(&b, &[]);
    meet(&a, &b);
    assert_eq!(a.ids(LIKED).len(), 9_501);
    assert!(a.digest() == b.digest(), "the same on both");
}

#[test]
fn every_word_of_a_long_list_fits_the_link() {
    let (a, b) = two();
    a.change(LIKED, |l, now| l.import_liked(thousands(0), now));
    let theirs = b.x().met(a.phone.name).remove(0).2;
    let said = a.x().heard(b.phone.name, "B", "dig", &theirs);
    assert!(said.len() > 2);
    for w in &said {
        assert!(w.2.written().len() < 600_000, "{}", w.1);
    }
    // cut short: nothing is taken, and the next time it comes whole
    let last = said.len() - 1;
    for w in &said[..last] {
        assert!(b.x().heard(a.phone.name, "A", w.1, &w.2).is_empty());
    }
    assert!(!b.has(LIKED));
    meet(&a, &b);
    assert!(b.ids(LIKED) == a.ids(LIKED));
    // a piece out of turn, or of no end, is dropped
    let odd = |i: i64, of: i64| {
        Object::new()
            .put("n", "pl_upl_x")
            .put("h", "x")
            .put("i", i)
            .put("of", of)
            .put("z", "p")
    };
    for (i, of) in [(1, 3), (0, 0), (0, 1 << 40), (-1, 2), (3, 3)] {
        assert!(b.x().heard(a.phone.name, "A", "docp", &odd(i, of).into()).is_empty());
    }
}

/// An app of before knows no pieces: it gets the lists that fit one word, as always, and is sent no others.
#[test]
fn an_older_app_gets_what_it_knows() {
    let (a, b) = two();
    a.change(LIKED, |l, now| l.import_liked(thousands(0), now));
    let p = a.create("Short", "");
    a.add(&p, vec![sp("1")]);
    let nothing = Object::new().put("d", Object::new()).into();
    let kinds = |l: &[Word]| l.iter().map(|w| (w.1, w.2.text("n"))).collect::<Vec<_>>();
    let short = vec![("doc", format!("pl_{p}"))];
    assert_eq!(kinds(&a.x().heard(b.phone.name, "B", "dig", &nothing)), short);
    a.change(LIKED, |l, now| l.toggle_liked(sp("2"), now));
    a.x().changed(Thing::Playlist, &p);
    assert_eq!(kinds(&a.x().push(&[b.phone.name.into()])), short);
    // its own likes come in here all the same, and none of those here go
    let its = Entry {
        rid: "r".into(),
        at: 5,
        ..sp("old")
    };
    let its = Doc {
        id: LIKED.into(),
        playlist: Some(Playlist {
            id: LIKED.into(),
            name: "liked".into(),
            tracks: vec![Arc::new(its)],
            ..Playlist::default()
        }),
        dropped_at: 0,
        spotify: String::new(),
    };
    let z = a.phone.pack(&its.json().written());
    let word = Object::new().put("n", "pl_upl_liked").put("z", z).into();
    assert!(a.x().heard(b.phone.name, "B", "doc", &word).is_empty());
    assert_eq!(a.ids(LIKED).len(), 5_002);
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

/// `a`'s clock is right, `b`'s a day ahead, and `b` made a playlist and set all there is to set about it.
fn with_one_ahead() -> (Device, Device, String) {
    let (a, b) = two();
    b.clock(1_000 + DAY);
    let p = b.create("Theirs", "");
    b.add(&p, vec![sp("1"), sp("2"), sp("3")]);
    b.change(&p, |l, now| {
        l.rename(&p, "Theirs again", "", now);
        l.move_track(&p, 2, 0, now);
        l.toggle_liked(sp("9"), now)
    });
    meet(&a, &b);
    assert_eq!(a.titles(&p), ["T3", "T1", "T2"]);
    a.clock(2_000);
    (a, b, p)
}
const DAY: i64 = 86_400_000;

#[test]
fn a_name_set_here_after_one_from_a_clock_that_runs_ahead_wins() {
    let (a, b, p) = with_one_ahead();
    a.change(&p, |l, now| l.rename(&p, "Mine", "", now));
    meet(&a, &b);
    assert_eq!([a.name_of(&p), b.name_of(&p)], ["Mine", "Mine"]);
    // and the other's next one again, its clock put right meanwhile
    b.clock(3_000);
    b.change(&p, |l, now| l.rename(&p, "Theirs at last", "", now));
    meet(&a, &b);
    assert_eq!([a.name_of(&p), b.name_of(&p)], ["Theirs at last", "Theirs at last"]);
}

#[test]
fn an_order_made_here_after_one_from_a_clock_that_runs_ahead_wins() {
    let (a, b, p) = with_one_ahead();
    a.change(&p, |l, now| l.move_track(&p, 0, 2, now));
    meet(&a, &b);
    for d in [&a, &b] {
        assert_eq!(d.titles(&p), ["T1", "T2", "T3"]);
    }
}

#[test]
fn a_playlists_cover_picked_here_after_one_from_a_clock_that_runs_ahead_wins() {
    let (a, b, p) = with_one_ahead();
    let drawn = |id: &str, art: &str| Entry {
        art: art.into(),
        ..sp(id)
    };
    b.add(&p, vec![drawn("4", "sea"), drawn("5", "hill")]);
    b.change(&p, |l, now| l.set_cover(&p, "sea", now));
    meet(&a, &b);
    a.change(&p, |l, now| l.set_cover(&p, "hill", now));
    meet(&a, &b);
    for d in [&a, &b] {
        assert_eq!(d.phone.lists.lock().unwrap().get(&p).unwrap().cover, "hill");
    }
}

#[test]
fn what_is_deleted_or_taken_out_here_stays_so_though_the_other_clock_runs_ahead() {
    let (a, b, p) = with_one_ahead();
    a.change(&p, |l, now| l.delete(&p, now));
    meet(&a, &b);
    assert!(!a.has(&p) && !b.has(&p));
    // one that came back by a song put in after it was deleted: that song taken out again leaves the playlist
    let (a, b, p) = with_one_ahead();
    b.clock(1_000 + 2 * DAY);
    a.change(&p, |l, now| l.delete(&p, now));
    b.add(&p, vec![sp("4")]);
    meet(&a, &b);
    a.change(&p, |l, now| l.remove(&p, 3, now));
    meet(&a, &b);
    for d in [&a, &b] {
        assert!(d.has(&p), "{}", d.phone.name);
        assert_eq!(d.titles(&p), ["T3", "T1", "T2"]);
    }
}

/// The likes can be deleted as a playlist can, and the next like makes them again.
#[test]
fn a_like_given_after_the_likes_were_deleted_stays_though_the_other_clock_runs_ahead() {
    let (a, b, _) = with_one_ahead();
    assert_eq!(a.ids(LIKED), ["9"]);
    a.change(LIKED, |l, now| l.delete(LIKED, now));
    meet(&a, &b);
    assert!(!a.has(LIKED) && !b.has(LIKED));
    a.like(sp("7"));
    meet(&a, &b);
    for d in [&a, &b] {
        assert!(d.has(LIKED), "{}", d.phone.name);
        assert_eq!(d.ids(LIKED), ["7"]);
    }
}

/// One like given after the likes were deleted, before the two met, is no reason for the other's old ones to come back.
#[test]
fn likes_deleted_here_and_one_liked_again_do_not_bring_the_others_back() {
    for a_first in [true, false] {
        let (a, b) = two();
        let both = || {
            if a_first { meet(&a, &b) } else { meet(&b, &a) }
        };
        for song in ["1", "2", "3"] {
            a.like(sp(song));
        }
        both();
        assert_eq!(b.ids(LIKED), ["3", "2", "1"]);
        // (at one moment, and one of them a song that was among them)
        a.change(LIKED, |l, now| l.delete(LIKED, now));
        a.like(sp("2"));
        a.like(sp("7"));
        both();
        for d in [&a, &b] {
            assert_eq!(d.ids(LIKED), ["7", "2"], "{}", d.phone.name);
        }
        assert_eq!(a.digest(), b.digest());
        // taken from a service's own list, with the day it was liked there
        a.change(LIKED, |l, now| l.delete(LIKED, now));
        let then = Entry { at: 5, ..sp("8") };
        a.change(LIKED, |l, now| l.import_liked(vec![then], now));
        both();
        for d in [&a, &b] {
            assert_eq!(d.ids(LIKED), ["8"], "{}", d.phone.name);
        }
    }
}

#[test]
fn lyrics_and_timing_set_here_after_those_from_a_clock_that_runs_ahead_win() {
    let (a, b) = two();
    b.clock(1_000 + DAY);
    b.no_lyrics(SONG);
    b.time(SONG, 750);
    meet(&a, &b);
    a.clock(2_000);
    a.time(SONG, 200);
    // (taken back here, over a start of the app)
    a.restart();
    a.unlink(SONG);
    meet(&a, &b);
    for d in [&a, &b] {
        assert_eq!(d.phone.timing(SONG).shift, 200);
        assert!(!d.pin(SONG).exists(), "{}", d.phone.name);
    }
    // linked again after that, and once more over that link
    for _ in 0..2 {
        a.no_lyrics(SONG);
        meet(&a, &b);
        assert!(a.pin(SONG).exists() && b.pin(SONG).exists());
        assert_eq!(a.digest(), b.digest());
    }
    a.unlink(SONG);
    meet(&a, &b);
    assert!(!a.pin(SONG).exists() && !b.pin(SONG).exists());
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
    assert_eq!((&*t[1].id, &*t[1].uri), ("net.link.devA.12", "net:link.devA.12"));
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
    assert_eq!(c.ids(&p), ["net.link.devA.11", "net.link.devA.12"]);
}

/// A song in the folders of the PC `dev` of the tests.
fn in_folders(key: &str, title: &str) -> (Entry, PhoneSong) {
    let net = format!("00000000.{key}");
    let e = Entry {
        uri: format!("net:{net}"),
        ..file(&format!("net.{net}"), title)
    };
    let s = PhoneSong {
        id: 0,
        uri: e.uri.clone(),
        net: Some(net),
        ..on_phone(0, title)
    };
    (e, s)
}

/// The user on 01-02: a list's songs played only on the device that has their files. Those of a PC's folders did not say
/// whose they are.
#[test]
fn a_song_in_a_pcs_folders_is_that_pcs_on_every_device() {
    let (pc, b) = two();
    let (rain, on_pc) = in_folders("abc1", "Rain");
    pc.phone.files.lock().unwrap().push(on_pc.clone());
    let p = pc.create("Files", "");
    pc.add(&p, vec![rain.clone()]);
    meet(&pc, &b);
    assert_eq!(pc.ids(&p), [&*rain.id]);
    assert_eq!(b.ids(&p), ["net.link.devA.net.00000000.abc1"]);

    // as a Siren up to 27.0102.2 left it: nobody's
    for d in [&pc, &b] {
        let mut l = d.phone.lists.lock().unwrap();
        let old = l.get(&p).unwrap().clone();
        let row = Entry {
            dev: String::new(),
            oid: String::new(),
            ouri: String::new(),
            id: rain.id.clone(),
            uri: rain.uri.clone(),
            ..(*old.tracks[0]).clone()
        };
        let tracks = vec![Arc::new(row)];
        l.apply(&p, Some(Playlist { tracks, ..old }), 0, &d.phone.at());
    }
    assert_eq!(push(&b, &[]), 0);
    assert_eq!(
        b.ids(&p),
        [&*rain.id],
        "b can't tell whose it is, and does not say it is its own"
    );
    meet(&b, &pc);
    assert_eq!(b.ids(&p), ["net.link.devA.net.00000000.abc1"]);
    assert_eq!(pc.ids(&p), [&*rain.id]);
    assert_eq!(pc.digest(), b.digest());
    // another PC with the same file in the same place plays its own
    let c = Device::new("devC", "Liked");
    c.phone.files.lock().unwrap().push(on_pc);
    meet(&pc, &c);
    assert_eq!(c.ids(&p), [&*rain.id]);
    assert_eq!(pc.digest(), c.digest());
}

#[test]
fn a_song_put_into_another_list_while_it_is_played_from_its_device_stays_that_devices() {
    let (a, b) = two();
    let p = a.create("Files", "");
    a.add(&p, vec![file("11", "Rain")]);
    meet(&a, &b);
    let row = (*b.phone.lists.lock().unwrap().get(&p).unwrap().tracks[0]).clone();
    let played = Entry {
        dev: String::new(),
        oid: String::new(),
        ouri: String::new(),
        ..row.clone()
    };
    let q = b.create("Mine", "");
    b.add(&q, vec![row]);
    let r = b.create("Later", "");
    b.add(&r, vec![played]);
    meet(&a, &b);
    for l in [&q, &r] {
        assert_eq!(a.ids(l), ["11"]);
        assert_eq!(b.ids(l), ["net.link.devA.11"]);
    }
    assert_eq!(meet(&a, &b), 2, "nothing more to say");
}

/// The user's PC on 12-27: the song came onto it after the devices had met, and its row stayed one that can't be played.
#[test]
fn a_song_that_comes_here_later_is_found_with_nobody_in_reach() {
    let (a, b) = two();
    let p = a.create("Files", "");
    a.add(&p, vec![file("11", "Rain")]);
    meet(&a, &b);
    assert_eq!(b.ids(&p), ["net.link.devA.11"]);
    b.phone.files.lock().unwrap().push(on_phone(905, "Rain"));
    b.x().changed(Thing::Songs, "");
    assert_eq!(push(&b, &[]), 0);
    assert_eq!(b.ids(&p), ["905"]);
    assert_eq!(a.digest(), b.digest(), "the same list as before for the others");
    // gone again: the other device's once more
    *b.phone.files.lock().unwrap() = vec![on_phone(906, "Snow")];
    b.x().changed(Thing::Songs, "");
    push(&b, &[]);
    assert_eq!(b.ids(&p), ["net.link.devA.11"]);
}

#[test]
fn a_file_put_in_anew_is_still_the_rows_song() {
    let (a, b) = two();
    let p = a.create("Files", "");
    a.add(&p, vec![file("11", "Rain"), file("12", "Snow")]);
    let look = |l: Vec<PhoneSong>| {
        *a.phone.files.lock().unwrap() = l;
        a.x().changed(Thing::Songs, "");
        push(&a, &[]);
        a.ids(&p)
    };
    let before = a.digest();
    assert_eq!(look(vec![]), ["11", "12"], "nothing read: nothing is said to be gone");
    assert_eq!(look(vec![on_phone(21, "Rain"), on_phone(12, "Snow")]), ["21", "12"]);
    assert_eq!(a.digest(), before);
    meet(&a, &b);
    assert_eq!(b.ids(&p), ["net.link.devA.11", "net.link.devA.12"]);
    assert_eq!(a.ids(&p), ["21", "12"]);
    // nowhere now: the row stays as the user put it in
    assert_eq!(look(vec![on_phone(12, "Snow")]), ["11", "12"]);
}

#[test]
fn of_a_songs_versions_the_one_of_the_same_album_is_taken_then_the_nearest_in_length() {
    let (a, b) = two();
    let p = a.create("Files", "");
    let live = Entry {
        album: "Live".into(),
        ..file("11", "Rain")
    };
    a.add(&p, vec![live, file("12", "Rain")]);
    let other = |id: i64, album: &str, ms: i64| PhoneSong {
        album: album.into(),
        duration_ms: ms,
        ..on_phone(id, "Rain")
    };
    *b.phone.files.lock().unwrap() = vec![
        other(1, "One", 178_000),
        other(2, "Two", 180_400),
        other(3, "Live", 181_000),
    ];
    meet(&a, &b);
    assert_eq!(b.ids(&p), ["3", "2"]);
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
    assert_eq!(meet(&a, &b), 2, "nothing more to say than what each has");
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

/// A PC's file is known by the id its folders give it, which is no server's: on the PC it stays that file, another device plays
/// its own of the song, or the PC's.
#[test]
fn a_file_in_a_pcs_folders_is_no_servers_song() {
    let (pc, phone) = two();
    let id = |n: u32| format!("net.00000000.{n:016x}");
    let entry = |n: u32, title: &str| Entry {
        id: id(n),
        uri: format!("net:00000000.{n:016x}"),
        ..file("", title)
    };
    let in_folder = |n: u32, title: &str| PhoneSong {
        net: Some(id(n)["net.".len()..].into()),
        uri: format!("net:00000000.{n:016x}"),
        ..on_phone(0, title)
    };
    // (the same song twice on the PC, as in an album and a best-of)
    *pc.phone.files.lock().unwrap() = vec![in_folder(1, "Rain"), in_folder(2, "Rain"), in_folder(3, "Snow")];
    phone.phone.files.lock().unwrap().push(on_phone(905, "Rain"));
    let p = pc.create("Files", "");
    pc.add(&p, vec![entry(2, "Rain"), entry(3, "Snow")]);
    meet(&pc, &phone);
    assert_eq!(
        phone.ids(&p),
        ["905".to_owned(), format!("net.link.devA.{}", id(3))],
        "its own of the song, or the PC's"
    );
    assert_eq!(pc.ids(&p), [id(2), id(3)], "the one that was put in, not the other");
    assert_eq!(pc.digest(), phone.digest());
    assert_eq!(meet(&pc, &phone), 2, "nothing more to say");
    // the phone puts its own file in: the PC plays its own of it
    phone.clock(9_000);
    phone.add(&p, vec![file("906", "Snow")]);
    push(&phone, &[&pc]);
    assert_eq!(pc.ids(&p), [id(2), id(3), id(3)]);
    assert_eq!(pc.digest(), phone.digest());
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
    a.unlink(SONG);
    a.restart();
    meet(&a, &b);
    assert!(!b.pin(SONG).exists());
    assert_eq!(meet(&a, &b), 2);
}

const SONG_KEY: &str = "t:spotify:abc";
const VIDEO: &str = "0123456789abcdef01234567";
const OTHER: &str = "89abcdef0123456789abcdef";

/// `kb` KB that repeat nowhere near.
fn film(kb: usize) -> Vec<u8> {
    let next = |x: &u32| Some(x.wrapping_mul(1_664_525).wrapping_add(1_013_904_223));
    std::iter::successors(Some(1), next)
        .map(|x| (x >> 24) as u8)
        .take(kb * 1024)
        .collect()
}

#[test]
fn a_cover_of_the_users_own_goes_across_with_its_file() {
    let (a, b) = two();
    let film = film(200);
    a.give(SONG_KEY, 5, Some((VIDEO, &film)));
    meet(&a, &b);
    assert_eq!(b.phone.cover(SONG_KEY), a.phone.cover(SONG_KEY));
    assert_eq!(b.video(VIDEO), Some(film));
    assert!(!b.parts.exists() || std::fs::read_dir(&b.parts).unwrap().next().is_none());
    assert_eq!(meet(&a, &b), 2);
    assert_eq!(a.digest(), b.digest());
    // taken off on b: off on a too, and an older one of a third device does not bring it back
    b.give(SONG_KEY, 9, None);
    push(&b, &[&a]);
    assert_eq!(a.phone.cover(SONG_KEY).unwrap().given, None);
    let c = Device::new("devC", "Liked");
    c.give(SONG_KEY, 7, Some((OTHER, b"older")));
    meet(&c, &a);
    assert_eq!(c.phone.cover(SONG_KEY).unwrap().given, None);
    assert_eq!(a.video(OTHER), None);
}

#[test]
fn a_covers_file_goes_on_from_where_it_was_cut() {
    let (a, b) = two();
    let film = film(300);
    a.give(SONG_KEY, 5, Some((VIDEO, &film)));
    let third = |w: &Word| w.1 == "want" && w.2.long("at", 0) > 100_000;
    let out = a.x().push(&["devB".into()]);
    settle_until(&[&a, &b], &a, out, third);
    assert_eq!(b.video(VIDEO), None);
    // b is closed and opened again: at the next meeting it asks for the rest only
    b.restart();
    let words = b.x().met("devA");
    let want = &words.iter().find(|w| w.1 == "want").expect("it goes on").2;
    assert_eq!(want.long("at", 0), 128 * 1024);
    settle(&[&a, &b], &b, words);
    assert_eq!(b.video(VIDEO), Some(film));
}

#[test]
fn a_covers_file_comes_from_whoever_has_it() {
    let (a, b) = two();
    let c = Device::new("devC", "Liked");
    a.give(SONG_KEY, 5, Some((VIDEO, b"film")));
    // c knows of it and lost the file; "old" is a Siren that knows nothing of files
    c.phone.put_cover(SONG_KEY, a.phone.cover(SONG_KEY).unwrap());
    b.x().met("old");
    let out = c.x().met("devB");
    let _ = b.x().met("devC");
    let out = [
        out,
        c.x()
            .heard("devB", "devB", "dig", &Object::new().put("d", Object::new()).into()),
    ]
    .concat();
    settle_until(&[&b, &c], &c, out, |w| w.0 == "old");
    assert!(b.x().waited().is_some(), "no word of the old one");
    let out = b.x().late();
    assert_eq!((&*out[0].0, out[0].1), ("devC", "want"));
    settle(&[&b, &c], &b, out);
    assert_eq!(b.x().waited(), None, "nobody left to ask");
    meet(&a, &b);
    assert_eq!(b.video(VIDEO).as_deref(), Some(&b"film"[..]));
}

#[test]
fn a_file_that_came_wrong_is_not_taken_and_not_asked_for_again() {
    let (a, _) = two();
    let c = GivenCover {
        id: VIDEO.into(),
        ..GivenCover::default()
    };
    a.phone.put_cover(
        SONG_KEY,
        Cover {
            given: Some(c),
            ..Cover::default()
        },
    );
    let want = a.x().met("devX").pop().unwrap();
    assert_eq!((want.1, want.2.text("f")), ("want", format!("{VIDEO}.mp4")));
    let part = |h: &str| -> Value {
        Object::new()
            .put("f", format!("{VIDEO}.mp4"))
            .put("at", 0)
            .put("all", 5)
            .put("h", h)
            .put("z", "aGVsbG8=")
            .into()
    };
    // (of nobody it was asked from)
    let hello = "aaf4c61ddcc5e8a2dabede0f3b482cd9aea9434d";
    assert!(a.x().heard("devY", "Y", "part", &part(hello)).is_empty());
    assert_eq!(a.video(VIDEO), None);
    assert!(a.x().heard("devX", "X", "part", &part(&"0".repeat(40))).is_empty());
    assert_eq!((a.video(VIDEO), a.x().waited()), (None, None));
    // the right one, once it is met again
    a.x().met("devX");
    a.x().heard("devX", "X", "part", &part(hello));
    assert_eq!(a.video(VIDEO).as_deref(), Some(&b"hello"[..]));
}

#[test]
fn a_file_is_asked_for_by_its_plain_name_only() {
    let (a, _) = two();
    a.give(SONG_KEY, 5, Some((VIDEO, b"film")));
    for f in ["../ly.json", "/etc/hosts", "", ".", "A.mp4", "x/y"] {
        let out = a.x().heard("devX", "X", "want", &Object::new().put("f", f).into());
        assert_eq!(out[0].2.long("all", -1), 0, "{f}");
    }
}

#[test]
fn an_albums_pictures_are_put_together() {
    let (a, b) = two();
    a.give("a:band|rain", 5, Some((VIDEO, b"film")));
    meet(&a, &b);
    let learn = |d: &Device, l: &[&str]| {
        let mut all = d.phone.covers.lock().unwrap();
        all.get_mut("a:band|rain").unwrap().pictures = l.iter().map(|s| s.to_string()).collect();
    };
    learn(&a, &["scdn:2", "https://x/1"]);
    learn(&b, &["scdn:3", "scdn:2"]);
    meet(&a, &b);
    let both = ["https://x/1", "scdn:2", "scdn:3"];
    assert_eq!(a.phone.cover("a:band|rain").unwrap().pictures, both);
    assert_eq!(b.phone.cover("a:band|rain").unwrap().pictures, both);
    assert_eq!(meet(&a, &b), 2);
}

#[test]
fn a_photos_crop_goes_across_as_it_was() {
    let (a, b) = two();
    a.give(SONG_KEY, 5, Some((VIDEO, b"film")));
    let crop = CoverCrop {
        left: 0,
        top: 125_000,
        right: 1_000_000,
        bottom: 875_000,
        square: 500_000,
    };
    let photo = CoverPhoto {
        shape: "tall".into(),
        src: OTHER.into(),
        crop,
        narrow: Some(CoverCrop { left: 200_000, ..crop }),
    };
    let mut c = a.phone.cover(SONG_KEY).unwrap();
    c.given.as_mut().unwrap().photo = Some(photo);
    a.phone.put_cover(SONG_KEY, c.clone());
    meet(&a, &b);
    assert_eq!(b.phone.cover(SONG_KEY), Some(c));
}

fn trouble(device: &str, why: NotSynced, docs: u32) -> Option<SyncTrouble> {
    Some(SyncTrouble {
        device: device.into(),
        why,
        docs,
    })
}

fn is_doc(w: &Word) -> bool {
    w.1 == "doc"
}

/// User's spec 01-02 §12.3 (progress, done, failed, again): the link was lost between two documents, and nothing said that
/// one was missing.
#[test]
fn a_sync_cut_in_its_middle_says_so_and_goes_on_when_asked() {
    let (a, b) = two();
    let lists = ["One", "Two", "Three"].map(|n| a.create(n, ""));
    a.clock(5_000);
    b.clock(6_000);
    let hello = b.x().met("devA");
    let words: Vec<Word> = {
        let (_, kind, body) = &hello[0];
        a.x().heard("devB", "devB", kind, body)
    };
    let (_, kind, theirs) = a.x().met("devB").remove(0);
    b.x().heard("devA", "devA", kind, &theirs);
    let of = b.state().of;
    assert!(of >= 3 && b.state().done == 0, "{:?}", b.state());

    // one came, and the link is lost
    let mut docs = words.into_iter().filter(is_doc);
    let (_, kind, body) = docs.next().unwrap();
    b.x().heard("devA", "devA", kind, &body);
    assert_eq!((b.state().done, b.state().of, b.state().at), (1, of, 0));
    b.x().gone("devA");
    let s = b.state();
    assert_eq!((s.of, s.at), (0, 0), "none is on its way, and it is not the same");
    assert_eq!(s.trouble, trouble("devA", NotSynced::Cut, of - 1));

    // it is back, and the user asks for it once more
    let out = b.x().again(&["devA".into()]);
    settle(&[&a, &b], &b, out);
    assert!(lists.iter().all(|l| b.has(l)));
    let all = Syncing {
        at: 6_000,
        with: "devA".into(),
        ..Syncing::default()
    };
    assert_eq!(b.state(), all);
    // and the other one knows it of this one too
    assert_eq!(
        (a.state().at, a.state().with.as_str(), a.state().trouble),
        (5_000, "devB", None)
    );
}

/// In reach, but it says no more: it is asked once more by itself, and only then is it a fault.
#[test]
fn a_device_that_says_no_more_is_asked_once_more() {
    let (a, b) = two();
    let list = a.create("One", "");
    let hello = || a.x().met("devB").remove(0);
    let (_, kind, theirs) = hello();
    b.x().heard("devA", "devA", kind, &theirs);
    assert!(b.x().awaited().is_some());
    let ask = b.x().silent();
    assert_eq!(ask.len(), 1);
    assert_eq!(b.state().trouble, None, "not yet");
    assert!(b.x().silent().is_empty());
    assert!(matches!(
        b.state().trouble,
        Some(SyncTrouble {
            why: NotSynced::Cut,
            ..
        })
    ));
    assert_eq!(b.x().awaited(), None, "it is waited for no longer");

    // what it was asked brings what was missing
    settle(&[&a, &b], &b, ask);
    assert!(b.has(&list) && b.state().trouble.is_none() && b.state().at > 0);

    // a Siren of before sends nothing for what is too long for it, and says nothing of it: no fault to show
    let (a, b) = two();
    a.create("One", "");
    let (_, kind, theirs) = a.x().met("devB").remove(0);
    let old = Object::new().put("d", theirs.child("d").unwrap().clone()).into();
    b.x().heard("devA", "devA", kind, &old);
    assert!(b.x().awaited().is_some());
    b.x().silent();
    b.x().silent();
    assert_eq!((b.state(), b.x().awaited()), (Syncing::default(), None));
}

/// Half a file would take the place of a whole one.
#[test]
fn with_no_room_nothing_is_taken_and_it_comes_later() {
    let (a, b) = two();
    let list = a.create("One", "");
    a.add(&list, vec![sp("1")]);
    b.phone.room.store(ROOM - 1, SeqCst);
    let before = b.digest();
    meet(&a, &b);
    assert_eq!(b.digest(), before);
    let s = b.state();
    assert!(
        matches!(&s.trouble, Some(t) if t.why == NotSynced::NoRoom && t.docs > 0),
        "{s:?}"
    );
    assert_eq!((s.of, s.at), (0, 0));
    // what this one has the other still gets
    let mine = b.create("Mine", "");
    push(&b, &[&a]);
    assert!(a.has(&mine));

    b.phone.room.store(ROOM, SeqCst);
    meet(&a, &b);
    assert_eq!(b.titles(&list), ["T1"]);
    assert!(b.state().trouble.is_none() && b.state().at > 0);
}

#[test]
fn a_document_that_cant_be_read_is_told_and_the_others_are_taken() {
    let (a, b) = two();
    let (bad, good) = (a.create("Bad", ""), a.create("Good", ""));
    let hello = b.x().met("devA").remove(0).2;
    let (_, kind, theirs) = a.x().met("devB").remove(0);
    b.x().heard("devA", "devA", kind, &theirs);
    for (_, kind, body) in a.x().heard("devB", "devB", "dig", &hello) {
        let broken = body.text("n") == format!("pl_{bad}");
        let body = if broken {
            Object::new().put("n", body.text("n")).put("z", "packed {\"id\"").into()
        } else {
            body
        };
        b.x().heard("devA", "devA", kind, &body);
    }
    assert!(b.has(&good) && !b.has(&bad));
    assert_eq!(b.state().trouble, trouble("devA", NotSynced::Unreadable, 1));
    // the same one whole takes the word back
    meet(&a, &b);
    assert!(b.has(&bad) && b.state().trouble.is_none());
}

/// A document may come before its device said what it has: that device is the one something came from.
#[test]
fn a_document_out_of_the_blue_is_from_its_device() {
    let (a, b) = two();
    a.create("Mix", "");
    let hello = b.x().met("devA").remove(0).2;
    for (_, kind, body) in a.x().heard("devB", "devB", "dig", &hello) {
        b.x().heard("devA", "S20", kind, &body);
    }
    let now = b.state();
    assert_eq!((&*now.with, now.of, now.trouble), ("S20", 0, None));
}

/// User's spec 01-02 §12.3, "충돌 발생".
#[test]
fn a_playlist_changed_on_both_sides_is_counted_once() {
    let (a, b) = two();
    let (both, one) = (a.create("Both", ""), a.create("One", ""));
    meet(&a, &b);
    let joined = || (a.state().joined, b.state().joined);
    a.x().seen();
    b.x().seen();
    a.clock(2_000);
    b.clock(2_500);
    a.add(&both, vec![sp("1")]);
    b.add(&both, vec![sp("2")]);
    a.add(&one, vec![sp("3")]);
    a.x().push(&[]);
    b.x().push(&[]);
    meet_at_once(&a, &b);
    assert_eq!(joined(), (1, 1), "the one changed on one side is none");
    assert_eq!(a.titles(&both), b.titles(&both));
    meet(&a, &b);
    assert_eq!(joined(), (1, 1));
    a.x().seen();
    assert_eq!(joined(), (0, 1), "on each device until it was seen there");
}

#[test]
fn a_cover_of_an_album_not_here_waits_for_it() {
    let (a, b) = two();
    let album = "d:band|rain";
    a.give(album, 5, Some((VIDEO, b"film")));
    b.phone.unknown.lock().unwrap().push(album.into());
    meet(&a, &b);
    assert_eq!((b.phone.covers(), b.video(VIDEO)), (Vec::new(), None));
    // its files are read now
    b.phone.unknown.lock().unwrap().clear();
    b.x().changed(Thing::Songs, "");
    push(&b, &[&a]);
    assert!(b.phone.cover(album).is_some() && b.video(VIDEO).is_some());
}

#[test]
fn a_broken_or_foreign_document_is_dropped() {
    let (a, _) = two();
    let before = a.digest();
    for (n, z) in [
        ("pl_upl_x", "not packed"),
        ("pl_upl_x", "packed {\"id\":\"upl_x\""),
        ("pl_../../x", "packed {\"id\":\"../../x\"}"),
        ("pl_upl_y", "packed {\"id\":\"upl_z\",\"v\":1}"),
        ("ns_../x", "packed {\"key\":\"../x\"}"),
        ("ly_x", "packed {\"key\":\"apple:1\"}"),
        (
            "mc_x",
            "packed {\"key\":\"t:spotify:abc\",\"given\":{\"id\":\"../../x\"}}",
        ),
        ("xx_1", "packed {}"),
    ] {
        let body = Object::new().put("n", n).put("z", z).into();
        assert!(a.x().heard("devX", "X", "doc", &body).is_empty(), "{n}");
    }
    assert_eq!(a.digest(), before, "none was kept");
}

#[test]
fn of_how_it_looks_each_setting_is_as_it_was_last_set() {
    let (a, b) = (Device::new("aa", "좋아요"), Device::new("bb", "Liked"));
    // set on both while they did not see each other
    a.set_look("theme", 10, Some("dark"));
    b.set_look("theme", 20, Some("light"));
    a.set_look("accent", 40, Some("custom"));
    b.set_look("accent", 30, Some("teal"));
    b.set_look("wave", 5, Some("false"));
    meet(&a, &b);
    for d in [&a, &b] {
        let all = ["theme", "accent", "wave"].map(|k| d.looks(k).unwrap());
        assert_eq!(["light", "custom", "false"].map(String::from), all, "{}", d.phone.name);
    }
    assert_eq!(a.digest().written(), b.digest().written());
    assert_eq!(2, meet(&a, &b), "nothing but the two digests");
    // a change while both are there, and a setting put back to what it was at first
    a.set_look("theme", 50, Some("dark"));
    push(&a, &[&b]);
    b.set_look("wave", 60, None);
    push(&b, &[&a]);
    assert_eq!((Some("dark".into()), None), (b.looks("theme"), a.looks("wave")));
    // the same moment on both: the same one of the two holds on both
    a.set_look("accent", 70, Some("red"));
    b.set_look("accent", 70, Some("blue"));
    meet(&a, &b);
    assert_eq!(a.looks("accent"), b.looks("accent"));
}

#[test]
fn a_device_that_keeps_its_looks_for_itself_neither_tells_nor_takes_them() {
    let (a, b) = (Device::new("aa", "좋아요"), Device::new("bb", "Liked"));
    a.set_look("theme", 10, Some("dark"));
    b.set_look("accent", 10, Some("teal"));
    b.phone.same.store(false, SeqCst);
    assert!(!b.digest().written().contains("lk_"));
    meet(&a, &b);
    a.set_look("wave", 20, Some("false"));
    push(&a, &[&b]);
    b.set_look("theme", 30, Some("light"));
    push(&b, &[&a]);
    assert_eq!((Some("dark".into()), None), (a.looks("theme"), a.looks("accent")));
    assert_eq!((Some("light".into()), None), (b.looks("theme"), b.looks("wave")));
    // once it does, both are as each was last set
    b.phone.same.store(true, SeqCst);
    meet(&a, &b);
    for d in [&a, &b] {
        let all = ["theme", "accent", "wave"].map(|k| d.looks(k).unwrap());
        assert_eq!(["light", "teal", "false"].map(String::from), all, "{}", d.phone.name);
    }
}

#[test]
fn a_setting_a_device_does_not_know_is_left_there_and_goes_back_and_forth_no_more() {
    let (new, old) = (Device::new("aa", "좋아요"), Device::new("old", "Liked"));
    new.set_look("wave", 10, Some("false"));
    new.set_look("theme", 10, Some("dark"));
    meet(&new, &old);
    assert_eq!((Some("dark".into()), None), (old.looks("theme"), old.looks("wave")));
    assert_eq!(3, meet(&new, &old), "the digests, and the one it leaves again");
    // what is none of a setting's is not looked at
    let long = "x".repeat(5_000);
    new.set_look("theme", 20, Some(&long));
    push(&new, &[&old]);
    assert_eq!(Some("dark".into()), old.looks("theme"));
}
