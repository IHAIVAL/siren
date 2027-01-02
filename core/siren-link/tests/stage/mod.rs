//! The user's devices in one test: each a whole Siren without its screens, the real player and the real link joined as the
//! app joins them, on one clock. What a device sounds, shows and has in its queue is looked at from outside only, so that
//! the rules tried on it (session_rules.rs) hold for whatever is inside: another structure needs [`App`] joined anew, and
//! nothing else here.
//!
//! Spotify is not there (its player is never ready): what it does is tried in siren-play's tests.

use siren_link::here::{Here, Players, Queue};
use siren_link::hub::Way;
use siren_link::lane::{Lender, Lent};
use siren_link::link::{About, Kept, Link, Note, Service};
use siren_link::net::Carrier;
use siren_link::wire::Peer;
use siren_play::host::{Far, Host};
use siren_play::known::Known;
use siren_play::mixed::Saved;
use siren_play::song::PhoneSong;
use siren_play::spotify::{
    Device, Heard, OwnerTook, OwnerWord, Page, Press, Problem, Refusal, Session, Spotify, SpotifyShell,
};
use siren_play::state::{Change, Output, OutputKind, Place, Quality, Repeat, State};
use siren_play::{Brain, Curve, Look, Player, Setting, Settings, Shell, Store, Watcher, entry_of};
use siren_sync::entry::{Entry, Playlist};
use std::collections::{HashMap, HashSet, VecDeque};
use std::net::SocketAddr;
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, Ordering::*};
use std::sync::{Arc, Mutex, MutexGuard, Weak};
use std::time::{Duration, Instant};

/// Every song's length.
pub const SONG_MS: i64 = 200_000;
const SECRET: &[u8] = b"23456789ABCDEFGHJKLM";
const START: i64 = 1_700_000_000_000;

/// Song `n`, a file of this device; every device of the user has the same files.
pub fn file(n: i64) -> PhoneSong {
    PhoneSong {
        id: n,
        uri: format!("content://{n}"),
        title: n.to_string(),
        artist: "A".into(),
        duration_ms: SONG_MS,
        ..PhoneSong::default()
    }
}

/// Song `n` of YouTube Music.
pub fn ytm(n: i64) -> PhoneSong {
    let id = format!("video{n:06}");
    PhoneSong::of_ytm(&id, n.to_string(), "A".into(), String::new(), SONG_MS, String::new())
}

/// The songs of these numbers: even ones are files, odd ones YouTube Music's.
pub fn songs(numbers: impl IntoIterator<Item = i64>) -> Vec<PhoneSong> {
    let one = |n| if n % 2 == 0 { file(n) } else { ytm(n) };
    numbers.into_iter().map(one).collect()
}

pub fn named(numbers: impl IntoIterator<Item = i64>) -> Vec<String> {
    numbers.into_iter().map(|n| n.to_string()).collect()
}

enum Due {
    Player(u64),
    Spotify(u64),
    Link(u64),
    /// The voice's song is over, if it has not stopped, moved or started since.
    End(u64, u64),
}

enum Word {
    Frame(Vec<u8>),
    Closed,
}

struct Told {
    from: String,
    to: String,
    way: Way,
    word: Word,
}

#[derive(Default)]
struct Inner {
    now: i64,
    count: u64,
    /// When, in which order, whose (and of which of its lives), what.
    due: Vec<(i64, u64, String, u64, Due)>,
    /// On their way.
    words: VecDeque<Told>,
    /// The ways open, and between whom.
    ways: Vec<(Way, String, String)>,
    /// From whom, to whom: nothing comes through, or it waits.
    cut: HashSet<(String, String)>,
    held: HashSet<(String, String)>,
    waits: VecDeque<Told>,
    /// Since when more than one device sounds, and the times that was so.
    two: Option<i64>,
    twos: Vec<(i64, i64)>,
}

#[derive(Default)]
pub struct World {
    inner: Mutex<Inner>,
    devices: Mutex<Vec<Arc<Siren>>>,
}

struct Voice {
    n: u64,
    title: String,
    playing: bool,
    from: i64,
    since: i64,
    run: u64,
}

/// What of a device stays when its app is closed, and its loudspeaker.
#[derive(Default)]
struct Kit {
    settings: HashMap<&'static str, Setting>,
    library: Vec<PhoneSong>,
    playlists: HashMap<String, Playlist>,
    voices: Vec<Voice>,
    /// Songs take their time to open, as from the network: until [`Siren::opened`].
    slow: bool,
    opening: Vec<u64>,
    /// How many were opened so far.
    opens: u64,
    said: Vec<Note>,
    /// How often the app was started.
    life: u64,
}

pub struct App {
    pub store: Arc<Store>,
    pub player: Arc<Player>,
    spotify: Arc<Spotify>,
    pub link: Arc<Link>,
    here: Arc<Players>,
}

pub struct Siren {
    pub id: String,
    name: String,
    world: Weak<World>,
    kit: Mutex<Kit>,
    app: Mutex<Option<Arc<App>>>,
    changed: AtomicBool,
    awake: AtomicBool,
    /// Its app is not on the screen.
    in_pocket: AtomicBool,
}

/// What a device shows.
#[derive(Debug, Clone, PartialEq)]
pub struct Shown {
    pub song: String,
    pub playing: bool,
    pub ms: i64,
    pub next: Vec<String>,
    pub shuffle: bool,
    pub repeat: Repeat,
    /// The other device it says plays.
    pub on: Option<String>,
}

/// A queue whole, and the song it is on.
#[derive(Debug, Clone, PartialEq)]
pub struct Row {
    pub songs: Vec<String>,
    pub at: usize,
}

impl World {
    fn i(&self) -> MutexGuard<'_, Inner> {
        self.inner.lock().unwrap()
    }

    pub fn now(&self) -> i64 {
        self.i().now
    }

    fn all(&self) -> Vec<Arc<Siren>> {
        self.devices.lock().unwrap().clone()
    }

    /// A new device, in reach of every other.
    pub fn device(self: &Arc<Self>, id: &str) -> Arc<Siren> {
        let d = Arc::new(Siren {
            id: id.into(),
            name: format!("{id}'s name"),
            world: Arc::downgrade(self),
            kit: Mutex::new(Kit {
                library: (0..400).step_by(2).map(file).collect(),
                ..Kit::default()
            }),
            app: Mutex::new(None),
            changed: AtomicBool::new(false),
            awake: AtomicBool::new(false),
            in_pocket: AtomicBool::new(false),
        });
        self.devices.lock().unwrap().push(d.clone());
        d.starts();
        self.meets(&d);
        d
    }

    /// `d` and every other in its reach have a way to each other, a new one.
    fn meets(&self, d: &Arc<Siren>) {
        for o in self.all() {
            let way = {
                let mut i = self.i();
                if o.id == d.id || i.cut.contains(&(o.id.clone(), d.id.clone())) {
                    continue;
                }
                i.count += 1;
                let way = i.count as Way;
                i.ways.push((way, d.id.clone(), o.id.clone()));
                way
            };
            d.app().link.opened(way);
            o.app().link.opened(way);
        }
        self.settle();
    }

    /// The Wi-Fi of `d` is gone: nothing closes, nothing comes through.
    pub fn loses(&self, d: &Siren) {
        for o in self.all().iter().filter(|o| o.id != d.id) {
            self.block(&o.id, &d.id, true);
            self.block(&d.id, &o.id, true);
        }
    }

    /// It is back, and the devices find each other anew.
    pub fn finds(&self, d: &Arc<Siren>) {
        for o in self.all() {
            self.block(&o.id, &d.id, false);
            self.block(&d.id, &o.id, false);
        }
        self.meets(d);
    }

    /// What `from` says to `to` is lost from now on, or no longer.
    pub fn block(&self, from: &str, to: &str, on: bool) {
        let (mut i, k) = (self.i(), (from.to_owned(), to.to_owned()));
        if on {
            i.cut.insert(k);
        } else {
            i.cut.remove(&k);
        }
    }

    /// What `from` says to `to` waits from now on.
    pub fn hold(&self, from: &Siren, to: &Siren) {
        self.i().held.insert((from.id.clone(), to.id.clone()));
    }

    /// Everything that waited comes, in its order.
    pub fn release(&self) {
        {
            let mut i = self.i();
            i.held.clear();
            let all = std::mem::take(&mut i.waits);
            i.words.extend(all);
        }
        self.settle();
    }

    /// What is on its way comes, and every device does what that asks of it.
    pub fn settle(&self) {
        loop {
            let word = self.i().words.pop_front();
            let mut idle = word.is_none();
            if let Some(t) = word {
                self.bring(t);
            }
            for d in self.all() {
                let app = d.app();
                if d.changed.swap(false, SeqCst) {
                    app.player.run(Brain::follow);
                    app.link.state_changed();
                    idle = false;
                }
                if d.awake.swap(false, SeqCst) {
                    app.link.work();
                    idle = false;
                }
            }
            self.listen();
            if idle {
                return;
            }
        }
    }

    fn bring(&self, t: Told) {
        {
            let mut i = self.i();
            let k = (t.from.clone(), t.to.clone());
            if i.cut.contains(&k) {
                return;
            }
            if i.held.contains(&k) {
                i.waits.push_back(t);
                return;
            }
        }
        let Some(to) = self.all().into_iter().find(|d| d.id == t.to) else {
            return;
        };
        match t.word {
            Word::Frame(f) => to.app().link.received(t.way, f),
            Word::Closed => to.app().link.closed(t.way),
        }
    }

    /// Who sounds.
    fn listen(&self) {
        let n = self.all().iter().filter(|d| d.sounds().is_some()).count();
        let mut i = self.i();
        let now = i.now;
        match (n > 1, i.two) {
            (true, None) => i.two = Some(now),
            (false, Some(since)) => {
                i.two = None;
                i.twos.push((since, now));
            }
            _ => {}
        }
    }

    /// The times at which more than one device sounded, from and to. Not the moment of a hand-over itself, in which the one
    /// starts and the other hears that it may stop: no time of the test goes by in it.
    pub fn sounded_together(&self) -> Vec<(i64, i64)> {
        let i = self.i();
        let on = i.two.map(|since| (since, i.now));
        let all = i.twos.iter().copied().chain(on);
        all.filter(|(from, to)| to > from).collect()
    }

    /// Those that sound now, each with its song.
    pub fn sounding(&self) -> Vec<(String, String)> {
        let of = |d: &Arc<Siren>| Some((d.id.clone(), d.sounds()?));
        self.all().iter().filter_map(of).collect()
    }

    pub fn only(&self, d: &Siren, song: &str) {
        assert_eq!(
            self.sounding(),
            [(d.id.clone(), song.to_owned())],
            "only {} sounds, song {song}",
            d.id
        );
    }

    /// Time goes on, everything at its own.
    pub fn pass(&self, ms: i64) {
        self.settle();
        let until = self.now() + ms;
        loop {
            let (whose, life, what) = {
                let mut i = self.i();
                let first = (0..i.due.len()).min_by_key(|n| (i.due[*n].0, i.due[*n].1));
                let Some(n) = first.filter(|n| i.due[*n].0 <= until) else {
                    i.now = until;
                    break;
                };
                let (at, _, whose, life, what) = i.due.remove(n);
                i.now = i.now.max(at);
                (whose, life, what)
            };
            if let Some(d) = self.all().into_iter().find(|d| d.id == whose)
                && d.k().life == life
            {
                let app = d.app();
                match what {
                    Due::Player(t) => app.player.due(t),
                    Due::Spotify(t) => app.spotify.run(t),
                    Due::Link(t) => app.link.due(t),
                    Due::End(v, run) => {
                        if d.ends(v, run) {
                            app.player.completed(v);
                        }
                    }
                }
            }
            self.settle();
        }
        self.settle();
    }

    /// Waits for what the links do on threads of their own. The clock of the test stands still.
    pub fn until(&self, what: &str, is: impl Fn() -> bool) {
        let end = Instant::now() + Duration::from_secs(20);
        self.settle();
        while !is() {
            assert!(Instant::now() < end, "never: {what}");
            std::thread::sleep(Duration::from_millis(1));
            self.settle();
        }
    }

    /// The same where nothing is to come of it: a while of real time.
    pub fn a_while(&self) {
        let end = Instant::now() + Duration::from_millis(150);
        while Instant::now() < end {
            self.settle();
            std::thread::sleep(Duration::from_millis(2));
        }
    }
}

impl Siren {
    fn k(&self) -> MutexGuard<'_, Kit> {
        self.kit.lock().unwrap()
    }

    fn w(&self) -> Arc<World> {
        self.world.upgrade().expect("the world is there as long as its test")
    }

    pub fn app(&self) -> Arc<App> {
        self.app.lock().unwrap().clone().expect("the app runs")
    }

    fn later(&self, ms: i64, d: Due) {
        let life = self.k().life;
        let w = self.w();
        let mut i = w.i();
        i.count += 1;
        let (at, n) = (i.now + ms, i.count);
        i.due.push((at, n, self.id.clone(), life, d));
    }

    /// The app is started: what it kept comes back as the app brings it back.
    fn starts(self: &Arc<Self>) {
        self.k().life += 1;
        let of = || Arc::new(Of(Arc::downgrade(self)));
        let store = Arc::new(Store::new(State::default(), of()));
        let player = Arc::new(Player::new(of(), store.clone()));
        let spotify = Spotify::new(of(), store.clone(), "Siren".into());
        let here = Arc::new(Players {
            player: player.clone(),
            spotify: spotify.clone(),
            store: store.clone(),
        });
        let link = Arc::new(Link::new(self.id.clone(), of(), here.clone(), store.clone()));
        *self.app.lock().unwrap() = Some(Arc::new(App {
            store,
            player: player.clone(),
            spotify: spotify.clone(),
            link: link.clone(),
            here,
        }));
        player.join(spotify, Arc::<Known>::default(), of());
        link.carry(of(), SECRET.to_vec());
        player.run(Brain::phone_restore);
        let Some(Setting::Text(_, Some(saved))) = self.k().settings.get("mixed_queue").cloned() else {
            return;
        };
        let of = Saved::decode(&saved).and_then(|s| self.k().playlists.get(&s.playlist).cloned());
        player.run(move |b| {
            b.shared_restore(&saved, of.as_ref());
        });
    }

    /// The app is gone without a word, and started again.
    pub fn restarts(self: &Arc<Self>) {
        let w = self.w();
        let mine: Vec<(Way, String)> = {
            let mut i = w.i();
            let mine = i.ways.extract_if(.., |(_, a, b)| *a == self.id || *b == self.id);
            mine.map(|(n, a, b)| (n, if a == self.id { b } else { a })).collect()
        };
        for (way, other) in mine {
            w.i().words.push_back(Told {
                from: self.id.clone(),
                to: other,
                way,
                word: Word::Closed,
            });
        }
        {
            let mut k = self.k();
            k.voices.clear();
            k.opening.clear();
        }
        let old = self.app.lock().unwrap().take();
        self.starts();
        drop(old);
        w.meets(self);
    }

    // ---- its loudspeaker

    /// The song that sounds.
    pub fn sounds(&self) -> Option<String> {
        self.k().voices.iter().find(|v| v.playing).map(|v| v.title.clone())
    }

    /// How far the song is that sounds, or stands there.
    pub fn place(&self) -> i64 {
        let now = self.w().now();
        let k = self.k();
        let v = k.voices.iter().find(|v| v.playing).or(k.voices.last());
        v.map_or(0, |v| v.place(now))
    }

    fn sound(&self, n: u64, f: impl FnOnce(&mut Voice, i64)) {
        let now = self.w().now();
        let mut k = self.k();
        let Some(v) = k.voices.iter_mut().find(|v| v.n == n) else {
            return;
        };
        f(v, now);
        v.run += 1;
        let (on, run, left) = (v.playing, v.run, SONG_MS - v.place(now));
        drop(k);
        if on {
            self.later(left, Due::End(n, run));
        }
    }

    fn ends(&self, n: u64, run: u64) -> bool {
        let mut k = self.k();
        let v = k.voices.iter_mut().find(|v| v.n == n && v.run == run && v.playing);
        if let Some(v) = v {
            (v.playing, v.from) = (false, SONG_MS);
            return true;
        }
        false
    }

    /// Another number after every song it opened.
    pub fn opens(&self) -> u64 {
        self.k().opens
    }

    /// From now on songs take their time to open.
    pub fn is_slow(&self) {
        self.k().slow = true;
    }

    /// Those that were opening are there.
    pub fn opened(&self) {
        let there = std::mem::take(&mut self.k().opening);
        for v in there {
            self.app().player.prepared(v);
        }
        self.w().settle();
    }

    // ---- what the user sees

    pub fn shows(&self) -> Shown {
        let now = self.w().now();
        let s = self.app().store.get();
        Shown {
            song: s.track.as_ref().map(|t| t.title.clone()).unwrap_or_default(),
            playing: s.playback.playing,
            ms: s.playback.position_at(now),
            next: s.up_next.iter().map(|t| t.title.clone()).collect(),
            shuffle: s.shuffle,
            repeat: s.repeat,
            on: Some(s.output)
                .filter(|o: &Output| o.kind == OutputKind::Siren)
                .map(|o| o.id),
        }
    }

    /// The queue it plays from, whole.
    pub fn row(&self) -> Row {
        let (songs, at) = match self.app().here.queue() {
            Queue::Shared { queue, index, .. } => (queue.into_iter().map(|e| e.title).collect(), index),
            Queue::Phone { queue, index, .. } => (queue.iter().map(|s| s.title.clone()).collect(), index),
            Queue::Spotify => (Vec::new(), 0),
        };
        Row { songs, at }
    }

    /// What was said to the user since the last time.
    pub fn said(&self) -> Vec<Note> {
        std::mem::take(&mut self.k().said)
    }

    // ---- what the user does

    /// Something asked of the player, as its buttons ask it.
    pub fn does(&self, f: impl FnOnce(&mut Brain) + Send + 'static) {
        self.app().player.run(f);
        self.w().settle();
    }

    pub fn toggle(&self) {
        self.does(Brain::toggle);
    }

    /// ⏭.
    pub fn skip(&self) {
        self.does(Brain::next);
    }

    /// A list tapped at its `at`-th song: an album of this device's own player.
    pub fn play(&self, list: Vec<PhoneSong>, at: i32, shuffled: bool) {
        self.does(move |b| b.play_phone(list, at, Some("album:x".into()), Some("X".into()), shuffled));
    }

    /// The same of songs of any source, as the app's own queue.
    pub fn play_any(&self, list: &[PhoneSong], at: i32, shuffled: bool) {
        let list: Vec<Entry> = list.iter().map(entry_of).collect();
        self.does(move |b| b.play_list(list, Place::none(), at, shuffled, 0));
    }

    /// And as a shared playlist of the user's.
    pub fn play_playlist(&self, id: &str, list: &[PhoneSong], at: i32, shuffled: bool) {
        let p = Playlist {
            id: id.into(),
            name: id.into(),
            tracks: list.iter().map(|s| Arc::new(entry_of(s))).collect(),
            ..Playlist::default()
        };
        self.k().playlists.insert(id.into(), p.clone());
        self.does(move |b| b.shared_play(&p, at, shuffled, 0));
    }

    fn peer(&self, to: &Siren) -> Peer {
        let all = self.app().link.now().peers;
        all.into_iter().find(|p| p.id == to.id).expect("in reach")
    }

    /// `to` picked in the list of devices: what plays goes there.
    pub fn picks(&self, to: &Siren) {
        let to = self.peer(to);
        self.app().link.hand(to);
        self.w().settle();
    }

    /// "이 휴대폰" picked there.
    pub fn takes_back(&self) {
        self.app().link.give_back();
        self.w().settle();
    }

    /// Its app is off the screen, or on it again.
    pub fn in_pocket(&self, is: bool) {
        self.in_pocket.store(is, SeqCst);
        self.app().link.start();
        self.w().settle();
    }

    /// What played on it before it followed another device plays on.
    pub fn own_again(&self) {
        self.app().link.own_again();
        self.w().settle();
    }

    pub fn is_remote(&self) -> bool {
        self.app().link.is_remote()
    }

    /// A file is deleted.
    pub fn deletes(&self, n: i64) {
        self.k().library.retain(|s| s.id != n);
    }
}

impl Voice {
    fn place(&self, now: i64) -> i64 {
        let ran = if self.playing { now - self.since } else { 0 };
        (self.from + ran).min(SONG_MS)
    }
}

/// The device as the parts of its app have it: none of them keeps it.
struct Of(Weak<Siren>);

impl Of {
    fn d(&self) -> Arc<Siren> {
        self.0.upgrade().expect("the device is there as long as its test")
    }
    fn app(&self) -> Option<Arc<App>> {
        self.d().app.lock().unwrap().clone()
    }
}

impl Watcher for Of {
    fn changed(&self, _: Change) {
        self.d().changed.store(true, SeqCst);
    }
}

impl Settings for Of {
    fn text(&self, name: &str) -> Option<String> {
        match self.d().k().settings.get(name) {
            Some(Setting::Text(_, t)) => t.clone(),
            _ => None,
        }
    }
    fn flag(&self, name: &str, or: bool) -> bool {
        match self.d().k().settings.get(name) {
            Some(Setting::Flag(_, b)) => *b,
            _ => or,
        }
    }
    fn int(&self, name: &str, or: i32) -> i32 {
        match self.d().k().settings.get(name) {
            Some(Setting::Int(_, n)) => *n,
            _ => or,
        }
    }
    fn long(&self, name: &str, or: i64) -> i64 {
        match self.d().k().settings.get(name) {
            Some(Setting::Long(_, n)) => *n,
            _ => or,
        }
    }
    fn keep(&self, all: Vec<Setting>) {
        let d = self.d();
        let mut k = d.k();
        for s in all {
            let (Setting::Text(n, _) | Setting::Flag(n, _) | Setting::Int(n, _) | Setting::Long(n, _)) = &s;
            k.settings.insert(n, s);
        }
    }
}

impl Shell for Of {
    fn clock(&self) -> i64 {
        self.d().w().now()
    }
    fn later(&self, ms: i64, token: u64) {
        self.d().later(ms, Due::Player(token));
    }
    fn draws(&self, n: usize) -> Vec<usize> {
        vec![0; n.saturating_sub(1)]
    }
    fn open(&self, n: u64, s: &PhoneSong) -> bool {
        let d = self.d();
        let mut k = d.k();
        k.opens += 1;
        k.voices.push(Voice {
            n,
            title: s.title.clone(),
            playing: false,
            from: 0,
            since: 0,
            run: 0,
        });
        true
    }
    fn prepare(&self, n: u64, at: i64, _: bool) {
        let d = self.d();
        d.sound(n, |v, _| v.from = at);
        if d.k().slow {
            return d.k().opening.push(n);
        }
        d.app().player.prepared(n);
    }
    fn start(&self, n: u64) {
        self.d().sound(n, |v, now| {
            if !v.playing {
                (v.playing, v.since) = (true, now);
            }
        });
    }
    fn pause(&self, n: u64) {
        self.d().sound(n, |v, now| {
            v.from = v.place(now);
            v.playing = false;
        });
    }
    fn seek(&self, n: u64, ms: i64) {
        self.d().sound(n, |v, now| (v.from, v.since) = (ms, now));
    }
    fn level(&self, _: u64, _: &str, _: f32) {}
    fn fade(&self, _: u64, _: Curve, _: Option<f32>, _: f32, _: i32) {}
    fn follow(&self, _: u64, _: Option<u64>) -> bool {
        false
    }
    fn release(&self, n: u64) {
        self.d().k().voices.retain(|v| v.n != n);
    }
    fn look(&self, n: u64) -> Look {
        let d = self.d();
        let now = d.w().now();
        let k = d.k();
        let v = k.voices.iter().find(|v| v.n == n);
        v.map_or(Look::default(), |v| Look {
            playing: v.playing,
            position_ms: v.place(now),
            duration_ms: SONG_MS,
        })
    }
    fn request_focus(&self) -> bool {
        true
    }
    fn abandon_focus(&self) {}
    fn read_gains(&self, _: &str, _: bool) {}
    fn read_quality(&self, _: &PhoneSong) {}
    fn forget_stream(&self, _: &str) {}
    fn playable(&self, _: &PhoneSong) -> bool {
        true
    }
    fn library_size(&self) -> usize {
        self.d().k().library.len()
    }
    fn library(&self) -> Vec<PhoneSong> {
        self.d().k().library.clone()
    }
    fn find(&self, files: Vec<i64>, _: Vec<String>) -> Vec<PhoneSong> {
        let d = self.d();
        let k = d.k();
        k.library.iter().filter(|s| files.contains(&s.id)).cloned().collect()
    }
    fn ask_radio(&self, _: &PhoneSong, _: Option<String>, _: u64) {}
    fn has_radio(&self) -> bool {
        false
    }
    fn take_over(&self) {}
    fn say_failed(&self) {}
    fn say_held(&self) {}
    fn say_unreachable(&self, _: Option<&PhoneSong>) {}
    fn ahead(&self, _: &PhoneSong, _: Option<&PhoneSong>, _: Vec<String>) {}
    fn art_changed(&self, _: &PhoneSong) {}
    fn holds_next(&self) -> bool {
        false
    }
    fn foreign(&self) -> bool {
        false
    }
    fn end_of_song(&self) -> bool {
        false
    }
    fn ended(&self) -> bool {
        false
    }
}

impl Host for Of {
    fn remote(&self) -> bool {
        self.app().is_some_and(|a| a.link.is_remote())
    }
    fn far(&self, what: Far) {
        self.d().app().link.far(what);
    }
    fn library_read(&self) -> bool {
        true
    }
    fn file(&self, e: &Entry) -> Option<PhoneSong> {
        let id = format!("local:{}", e.id);
        self.d().k().library.iter().find(|s| s.track_id() == id).cloned()
    }
}

/// Spotify's player that never is ready, and a Web API that never answers.
impl SpotifyShell for Of {
    fn clock(&self) -> i64 {
        self.d().w().now()
    }
    fn work(&self, token: u64) {
        self.d().later(0, Due::Spotify(token));
    }
    fn later(&self, ms: i64, token: u64) {
        self.d().later(ms, Due::Spotify(token));
    }
    fn player(&self, _: bool) -> Option<Option<Heard>> {
        None
    }
    fn devices(&self) -> Vec<Device> {
        Vec::new()
    }
    fn send(&self, _: &str, _: &str, _: Option<&str>) -> Option<Refusal> {
        None
    }
    fn page(&self) -> Page {
        Page {
            ready: false,
            id: None,
            failed: false,
            running: false,
        }
    }
    fn page_error(&self) -> String {
        String::new()
    }
    fn own_name(&self) -> String {
        String::new()
    }
    fn page_toggle(&self, _: bool, _: i32) {}
    fn page_next(&self) {}
    fn page_previous(&self) {}
    fn page_seek(&self, _: i64) {}
    fn page_shuffle(&self, _: bool) -> bool {
        false
    }
    fn page_repeat(&self, _: Repeat) -> bool {
        false
    }
    fn page_volume(&self, _: i32) -> bool {
        false
    }
    fn page_switch(&self, _: bool, _: &str, token: u64) {
        self.d().later(0, Due::Spotify(token));
    }
    fn page_fade(&self, _: f32, _: i32, _: &str) {}
    fn page_full_level(&self) {}
    fn page_wake(&self) {}
    fn page_restart(&self) {}
    fn page_ask(&self) {}
    fn session(&self) -> Session {
        Session::default()
    }
    fn session_press(&self, _: Press) -> bool {
        false
    }
    fn owner_press(&self, _: &Device, _: Press) -> OwnerTook {
        OwnerTook::default()
    }
    fn owner_says(&self, _: &Device) -> Option<OwnerWord> {
        None
    }
    fn say(&self, _: Problem) {}
    fn refused(&self, _: u64) {}
    fn log(&self, _: String) {}
    fn note(&self, _: String) {}
    fn trace(&self, _: String, _: Option<bool>, _: Option<i64>, _: &str) {}
}

impl Carrier for Of {
    fn frame(&self, way: Way, frame: Vec<u8>) {
        self.d().tells(way, Word::Frame(frame));
    }
    fn close(&self, way: Way) {
        self.d().tells(way, Word::Closed);
    }
}

impl Siren {
    fn tells(&self, way: Way, word: Word) {
        let w = self.w();
        let mut i = w.i();
        let Some(n) = i.ways.iter().position(|x| x.0 == way) else {
            return;
        };
        let (_, a, b) = i.ways[n].clone();
        if matches!(word, Word::Closed) {
            i.ways.remove(n);
        }
        i.words.push_back(Told {
            from: self.id.clone(),
            to: if a == self.id { b } else { a },
            way,
            word,
        });
    }
}

impl Lender for Of {
    fn lend(&self, _: &str) -> Option<Lent> {
        None
    }
    fn lend_art(&self, _: &str) -> Option<Vec<u8>> {
        None
    }
    fn lend_words(&self, _: &str) -> Option<String> {
        None
    }
}

impl siren_link::link::Shell for Of {
    fn wall(&self) -> i64 {
        START + self.d().w().now()
    }
    fn clock(&self) -> i64 {
        self.d().w().now()
    }
    fn later(&self, ms: i64, token: u64) {
        self.d().later(ms, Due::Link(token));
    }
    fn wake(&self) {
        if let Some(d) = self.0.upgrade() {
            d.awake.store(true, SeqCst);
        }
    }
    fn allowed(&self) -> bool {
        true
    }
    fn on_screen(&self) -> bool {
        !self.d().in_pocket.load(SeqCst)
    }
    fn stays(&self) -> bool {
        false
    }
    fn listens(&self) -> bool {
        false
    }
    fn about(&self) -> About {
        About {
            name: self.d().name.clone(),
            form: "PHONE".into(),
            ..About::default()
        }
    }
    fn spotify_quality(&self) -> Option<Quality> {
        None
    }
    fn spotify_volume(&self) -> i32 {
        -1
    }
    fn volume(&self) -> i32 {
        -1
    }
    fn set_volume(&self, _pct: i32) {}
    fn secret(&self) -> Option<Vec<u8>> {
        None
    }
    fn keep_secret(&self, _: &[u8]) {}
    fn remembered(&self) -> String {
        String::new()
    }
    fn remember(&self, _: &str) {}
    fn places(&self) -> String {
        String::new()
    }
    fn keep_places(&self, _: &str) {}
    fn announce(&self, _: Service, _: &str, _: u16) {}
    fn look(&self, _: Service) {}
    fn quiet(&self, _: Service) {}
    fn resolve(&self, _: Service, _: &str) -> Option<SocketAddr> {
        None
    }
    fn say(&self, n: Note) {
        self.d().k().said.push(n);
    }
    fn changed(&self) {}
    fn file(&self, id: &str) -> Option<PhoneSong> {
        let id = format!("local:{id}");
        self.files().into_iter().find(|s| s.track_id() == id)
    }
    fn files(&self) -> Vec<PhoneSong> {
        self.0.upgrade().map(|d| d.k().library.clone()).unwrap_or_default()
    }
    fn on_ytm(&self, _: &str, _: &str, _: i64) -> Option<PhoneSong> {
        None
    }
    fn borrowed(&self, s: PhoneSong) -> PhoneSong {
        s
    }
    fn parts(&self) -> Option<PathBuf> {
        None
    }
    fn free(&self) -> i64 {
        0
    }
    fn keep(&self, _: &Kept) -> bool {
        false
    }
    fn sign_ins_came(&self, _: Peer, _: &str, _: &[u8]) {}
}
