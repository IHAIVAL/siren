//! Several Sirens in one test: each a whole [`Link`] with a made-up app around it, talking over a way of the test's own (with a
//! clock of the test's) or over real sockets on this machine.

use siren_link::here::{Here, Play, Press, Queue};
use siren_link::hub::Way;
use siren_link::link::{
    About, GOT_MS, IDLE_MS, Link, MOVE_MS, Note, Pairing, QUIET_MS, STATE_EVERY_MS, Service, Shell,
};
use siren_link::net::Carrier;
use siren_link::share::{Cover, Edit, Exchange, GivenCover, Home, LookValue, Places, Share, Thing, Timing};
use siren_link::wire::{Peer, Song};
use siren_link::{link, same_file};
use siren_play::host::Far;
use siren_play::song::PhoneSong;
use siren_play::state::{Change, OutputKind, Place, PlaceKind, Repeat, State, Track};
use siren_play::{Store, Watcher};
use siren_store::Scratch;
use siren_sync::entry::{Entry, Playlist};
use siren_sync::playlists::{Now, Playlists};
use siren_sync::sending::Sending;
use siren_sync::servers::Server;
use std::collections::{BTreeMap, VecDeque};
use std::net::{Ipv4Addr, SocketAddr};
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, AtomicI64, AtomicU64, Ordering::*};
use std::sync::{Arc, Mutex, OnceLock, Weak};
use std::time::{Duration, Instant};

const SECRET: &[u8] = b"23456789ABCDEFGHJKLM";
const START: i64 = 1_700_000_000_000;

type Frame = (Weak<Device>, Way, Vec<u8>);

/// The one clock of a test, and the frames on their way.
#[derive(Default)]
struct World {
    ms: AtomicI64,
    frames: Mutex<VecDeque<Frame>>,
    ways: AtomicI64,
    /// What every device announces, for the ones that look: service, name, port.
    announced: Mutex<Vec<(Service, String, u16)>>,
    devices: Mutex<Vec<Weak<Device>>>,
}

struct Device {
    id: String,
    name: String,
    world: Arc<World>,
    store: Arc<Store>,
    link: OnceLock<Arc<Link>>,
    timers: Mutex<Vec<(i64, u64)>>,
    log: Mutex<Vec<String>>,
    secret: Mutex<Option<Vec<u8>>>,
    allowed: AtomicBool,
    on_screen: AtomicBool,
    listens: AtomicBool,
    queue: Mutex<Queue>,
    /// Its own Spotify player says what it plays.
    spotify_says: AtomicBool,
    library: Mutex<Vec<PhoneSong>>,
    /// How many songs its user started on it.
    starts: AtomicU64,
    /// Held: YouTube Music does not answer yet.
    searching: Mutex<()>,
    ways: Mutex<Vec<(Way, Weak<Device>)>>,
    awake: AtomicBool,
}

struct Unwatched;
impl Watcher for Unwatched {
    fn changed(&self, _: Change) {}
}

/// The device as its link's shell, players and carrier have it: none of them keeps it.
struct Of(Weak<Device>);

impl Of {
    fn get(&self) -> Arc<Device> {
        self.0.upgrade().expect("the device is there as long as its test")
    }
}

impl Shell for Of {
    fn wall(&self) -> i64 {
        START + self.clock()
    }
    fn clock(&self) -> i64 {
        self.get().world.ms.load(SeqCst)
    }
    fn later(&self, ms: i64, token: u64) {
        let d = self.get();
        let at = d.world.ms.load(SeqCst) + ms;
        d.timers.lock().unwrap().push((at, token));
    }
    fn wake(&self) {
        if let Some(d) = self.0.upgrade() {
            d.awake.store(true, SeqCst);
        }
    }
    fn allowed(&self) -> bool {
        self.get().allowed.load(SeqCst)
    }
    fn on_screen(&self) -> bool {
        self.get().on_screen.load(SeqCst)
    }
    fn listens(&self) -> bool {
        self.get().listens.load(SeqCst)
    }
    fn about(&self) -> About {
        About {
            name: self.get().name.clone(),
            form: "PHONE".into(),
            app: "3.11.0".into(),
            spotify_device: String::new(),
        }
    }
    fn secret(&self) -> Option<Vec<u8>> {
        self.get().secret.lock().unwrap().clone()
    }
    fn keep_secret(&self, secret: &[u8]) {
        *self.get().secret.lock().unwrap() = Some(secret.to_vec());
    }
    fn announce(&self, what: Service, name: &str, port: u16) {
        self.get()
            .world
            .announced
            .lock()
            .unwrap()
            .push((what, name.into(), port));
    }
    fn look(&self, what: Service) {
        self.get().note(format!("look {what:?}"));
    }
    fn quiet(&self, what: Service) {
        let d = self.get();
        let own = d.id.clone();
        let mut all = d.world.announced.lock().unwrap();
        all.retain(|(w, name, _)| *w != what || !name.ends_with(&own));
    }
    fn resolve(&self, what: Service, name: &str) -> Option<SocketAddr> {
        let d = self.0.upgrade()?;
        let all = d.world.announced.lock().unwrap();
        let (_, _, port) = all.iter().find(|(w, n, _)| *w == what && n == name)?;
        Some((Ipv4Addr::LOCALHOST, *port).into())
    }
    fn say(&self, n: Note) {
        self.get().note(format!("say {n:?}"));
    }
    fn changed(&self) {}
    fn file(&self, id: &str) -> Option<PhoneSong> {
        let is = |s: &&PhoneSong| s.track_id() == format!("local:{id}");
        self.get().library.lock().unwrap().iter().find(is).cloned()
    }
    fn files(&self) -> Vec<PhoneSong> {
        self.get().library.lock().unwrap().clone()
    }
    fn on_ytm(&self, title: &str, artist: &str, duration_ms: i64) -> Option<PhoneSong> {
        self.get().note(format!("ask {title}"));
        drop(self.get().searching.lock().unwrap());
        (artist != "nobody").then(|| ytm(&format!("found{title:_<6}"), title, duration_ms))
    }
}

impl Here for Of {
    fn press(&self, b: Press) {
        let d = self.get();
        d.note(format!("{b:?}"));
        d.store.update(|s| match b {
            Press::Toggle => s.playback.playing = !s.playback.playing,
            Press::Seek(ms) => s.playback.position_ms = ms,
            Press::Repeat => s.repeat = s.repeat.next(),
            _ => {}
        });
        d.link().state_changed();
    }
    fn play(&self, p: Play) {
        let d = self.get();
        let id = match &p {
            Play::Context { uris, index, ms, .. } | Play::Uris { uris, index, ms } => {
                d.note(format!("spotify {}/{} at {ms}", index, uris.len()));
                uris[*index as usize].replace("spotify:track:", "spotify:")
            }
            Play::Phone { list, index, title, .. } => {
                d.note(format!("phone {}/{} {title:?}", index, list.len()));
                *d.queue.lock().unwrap() = Queue::Phone {
                    queue: Arc::new(list.iter().cloned().map(Arc::new).collect()),
                    index: *index as usize,
                    radio: false,
                };
                list[*index as usize].track_id()
            }
            Play::Radio { seed, name } => {
                d.note(format!("radio {name}"));
                seed.track_id()
            }
            Play::Shared { playlist, index, ms } => {
                d.note(format!(
                    "shared {} {}/{} at {ms}",
                    playlist.id,
                    index,
                    playlist.tracks.len()
                ));
                playlist.tracks[*index as usize].track_id().unwrap()
            }
            Play::List { songs, at, index, ms } => {
                let ids: Vec<&str> = songs.iter().map(|e| &*e.id).collect();
                d.note(format!("list {:?} {} {ids:?} from {index} at {ms}", at.kind, at.name));
                d.store.update(|s| s.context = at.clone());
                *d.queue.lock().unwrap() = Queue::Shared {
                    queue: songs.clone(),
                    index: *index as usize,
                    playlist: String::new(),
                };
                songs[*index as usize].track_id().unwrap()
            }
        };
        d.plays(&id, "started", true);
    }
    fn queue(&self) -> Queue {
        self.get().queue.lock().unwrap().clone()
    }
    fn starts(&self) -> u64 {
        self.get().starts.load(SeqCst)
    }
    fn empty(&self) {
        let d = self.get();
        d.note("empty".into());
        *d.queue.lock().unwrap() = Queue::Spotify;
        d.store.update(|s| s.playback.playing = false);
    }
    fn plays_here(&self, _: &str, _: i64) -> bool {
        self.get().spotify_says.load(SeqCst)
    }
    fn ask_spotify(&self) {
        self.get().note("ask Spotify".into());
    }
}

impl Carrier for Of {
    fn frame(&self, way: Way, frame: Vec<u8>) {
        let d = self.get();
        let to = d
            .ways
            .lock()
            .unwrap()
            .iter()
            .find(|(w, _)| *w == way)
            .map(|(_, d)| d.clone());
        if let Some(to) = to {
            d.world.frames.lock().unwrap().push_back((to, way, frame));
        }
    }
    fn close(&self, _: Way) {}
}

impl World {
    fn device(self: &Arc<Self>, id: &str, name: &str) -> Arc<Device> {
        let store = Arc::new(Store::new(State::default(), Arc::new(Unwatched)));
        let d = Arc::new(Device {
            id: id.into(),
            name: name.into(),
            world: self.clone(),
            store: store.clone(),
            link: OnceLock::new(),
            timers: Mutex::default(),
            log: Mutex::default(),
            secret: Mutex::new(Some(SECRET.to_vec())),
            allowed: AtomicBool::new(false),
            on_screen: AtomicBool::new(true),
            listens: AtomicBool::new(true),
            queue: Mutex::new(Queue::Spotify),
            spotify_says: AtomicBool::new(false),
            library: Mutex::default(),
            starts: AtomicU64::new(0),
            searching: Mutex::default(),
            ways: Mutex::default(),
            awake: AtomicBool::new(false),
        });
        let of = || Arc::new(Of(Arc::downgrade(&d)));
        let _ = d.link.set(Arc::new(Link::new(id.into(), of(), of(), store)));
        self.devices.lock().unwrap().push(Arc::downgrade(&d));
        d
    }

    /// `a` and `b` have a way to each other and know who they are.
    fn wire(&self, a: &Arc<Device>, b: &Arc<Device>) {
        let way = self.ways.fetch_add(1, SeqCst) as Way;
        for (x, y) in [(a, b), (b, a)] {
            if x.ways.lock().unwrap().is_empty() {
                // (its link goes on for as long as it is wanted, and opens no port)
                x.allowed.store(true, SeqCst);
                *x.secret.lock().unwrap() = None;
                x.link().carry(Arc::new(Of(Arc::downgrade(x))), SECRET.to_vec());
            }
            x.ways.lock().unwrap().push((way, Arc::downgrade(y)));
        }
        a.link().opened(way);
        b.link().opened(way);
        self.pump();
    }

    /// The Wi-Fi of `d` goes off: nothing closes, nothing comes through.
    fn cut(&self, d: &Device) {
        for (way, other) in d.ways.lock().unwrap().drain(..) {
            if let Some(other) = other.upgrade() {
                other.ways.lock().unwrap().retain(|(w, _)| *w != way);
            }
        }
    }

    fn pump(&self) {
        while let Some((to, way, frame)) = { self.frames.lock().unwrap().pop_front() } {
            if let Some(to) = to.upgrade() {
                to.link().received(way, frame);
            }
        }
    }

    /// Time goes on, every timer at its own.
    fn pass(&self, ms: i64, devices: &[&Arc<Device>]) {
        let until = self.ms.load(SeqCst) + ms;
        loop {
            let first = |d: &&Arc<Device>| d.timers.lock().unwrap().iter().min().copied();
            let next = devices
                .iter()
                .filter_map(|d| Some((first(d)?, *d)))
                .min_by_key(|(t, _)| *t);
            let Some(((at, token), d)) = next.filter(|((at, _), _)| *at <= until) else {
                break;
            };
            self.ms.store(at, SeqCst);
            d.timers.lock().unwrap().retain(|t| *t != (at, token));
            d.link().due(token);
            self.pump();
        }
        self.ms.store(until, SeqCst);
    }
}

impl Device {
    fn link(&self) -> &Arc<Link> {
        self.link.get().unwrap()
    }
    fn note(&self, what: String) {
        self.log.lock().unwrap().push(what);
    }
    /// What was noted since the last time.
    fn log(&self) -> Vec<String> {
        std::mem::take(&mut *self.log.lock().unwrap())
    }
    fn plays(&self, id: &str, title: &str, playing: bool) {
        let ms = self.world.ms.load(SeqCst);
        self.store.update(|s| {
            let t = Track {
                id: id.into(),
                title: title.into(),
                artist: "YOASOBI".into(),
                album: String::new(),
                duration_ms: 213_000,
                art: None,
                liked: false,
                album_id: String::new(),
                artist_id: String::new(),
                app_liked: false,
            };
            if !s.is_on(id) {
                s.go_to(t, Vec::new());
            }
            s.playback.playing = playing;
            s.playback.reported_at_ms = ms;
        });
        if let Some(l) = self.link.get() {
            l.state_changed();
        }
    }
    /// Its own player has two YouTube Music songs, the first of them playing.
    fn plays_phone(&self) {
        let queue = vec![ytm("abcdefghijk", "Idol", 213_000), ytm("bbcdefghijk", "群青", 248_000)];
        *self.queue.lock().unwrap() = Queue::Phone {
            queue: Arc::new(queue.into_iter().map(Arc::new).collect()),
            index: 0,
            radio: false,
        };
        self.plays("ytm:abcdefghijk", "Idol", true);
    }
    fn peer(&self, id: &str) -> Peer {
        self.link().now().peers.into_iter().find(|p| p.id == id).unwrap()
    }
    fn title(&self) -> String {
        self.store.get().track.map(|t| t.title).unwrap_or_default()
    }
    /// Every device works on what its link's own threads bring until `is`.
    fn until(&self, what: &str, is: impl Fn(&Self) -> bool) {
        let end = Instant::now() + Duration::from_secs(20);
        let all: Vec<_> = self
            .world
            .devices
            .lock()
            .unwrap()
            .iter()
            .filter_map(Weak::upgrade)
            .collect();
        while !is(self) {
            assert!(Instant::now() < end, "never: {what}");
            for d in &all {
                if d.awake.swap(false, SeqCst) {
                    d.link().work();
                }
            }
            std::thread::sleep(Duration::from_millis(1));
        }
    }
}

fn ytm(id: &str, title: &str, ms: i64) -> PhoneSong {
    PhoneSong::of_ytm(id, title.into(), "YOASOBI".into(), String::new(), ms, String::new())
}

fn file(id: i64, title: &str, artist: &str, ms: i64) -> PhoneSong {
    PhoneSong {
        id,
        uri: format!("content://{id}"),
        title: title.into(),
        artist: artist.into(),
        duration_ms: ms,
        ..PhoneSong::default()
    }
}

fn three() -> (Arc<World>, Arc<Device>, Arc<Device>, Arc<Device>) {
    let w = Arc::<World>::default();
    let (a, b, c) = (
        w.device("phonephone", "S20"),
        w.device("tabtabtab1", "탭 S10+"),
        w.device("foldfold01", "Z Fold6"),
    );
    w.wire(&a, &b);
    w.wire(&a, &c);
    w.wire(&b, &c);
    for d in [&a, &b, &c] {
        d.log();
    }
    (w, a, b, c)
}

/// `a` hands its song to `b` and is its remote.
fn handed(w: &World, a: &Arc<Device>, b: &Arc<Device>) {
    a.plays_phone();
    w.pump();
    a.link().hand(a.peer(&b.id));
    w.pump();
    b.until("the songs are found", |b| b.store.with(|s| s.track.is_some()));
    w.pump();
    assert!(a.link().is_remote());
}

#[test]
fn a_song_goes_over_and_this_device_is_the_others_remote() {
    let (w, a, b, _) = three();
    handed(&w, &a, &b);
    assert_eq!(a.log(), ["empty", "empty"], "stopped after the answer, and as a remote");
    assert_eq!(b.log(), ["phone 0/2 None"]);
    let s = a.store.get();
    assert_eq!((s.output.kind, &*s.output.name), (OutputKind::Siren, "탭 S10+"));
    assert_eq!(a.title(), "Idol");
    assert!(a.peer("tabtabtab1").playing);
    assert!(
        b.link().now().peers.iter().all(|p| p.title.is_empty()),
        "a remote does not offer the song"
    );

    // the buttons go there, and are shown at once
    a.link().far(Far::Toggle);
    assert!(!a.store.get().playback.playing);
    w.pump();
    assert_eq!(b.log(), ["Toggle"]);
    a.link().far(Far::Seek(42_000));
    a.link().jump(3);
    w.pump();
    assert_eq!(b.log(), ["Seek(42000)", "Jump(3)"]);
    // (this device's own player writing does not show through)
    a.store.update(|s| s.track = None);
    assert_eq!(a.title(), "Idol");

    // "이 휴대폰": it comes back, and nobody is a remote
    a.link().give_back();
    w.pump();
    a.until("it plays here", |a| {
        a.log.lock().unwrap().iter().any(|l| l.starts_with("phone"))
    });
    w.pump();
    assert!(!a.link().is_remote() && !b.link().is_remote());
    assert_eq!(b.log(), ["empty"]);
    assert_eq!(a.store.get().output.kind, OutputKind::ThisPhone);
}

#[test]
fn without_an_answer_nothing_changes_here() {
    let (w, a, b, _) = three();
    a.plays_phone();
    w.pump();
    w.cut(&b);
    a.link().hand(a.peer("tabtabtab1"));
    assert!(a.link().now().busy);
    w.pass(GOT_MS - 1, &[&a]);
    assert!(a.log().is_empty());
    w.pass(1, &[&a]);
    assert_eq!(a.log(), ["say HandFailed(\"탭 S10+\")"]);
    assert!(a.store.get().playback.playing && !a.link().is_remote() && !a.link().now().busy);
}

#[test]
fn the_remotes_hear_what_changes_and_every_ten_seconds() {
    let (w, a, b, _) = three();
    b.plays_phone();
    a.link().attach(a.peer("tabtabtab1"));
    w.pump();
    assert_eq!(a.title(), "", "nothing is known of it yet");
    w.pass(0, &[&a, &b]);
    assert_eq!(a.title(), "Idol", "it is told at once");
    assert_eq!(a.store.get().up_next[0].title, "群青");

    b.store.update(|s| s.shuffle = true);
    b.link().state_changed();
    w.pass(249, &[&a, &b]);
    assert!(!a.store.get().shuffle);
    w.pass(1, &[&a, &b]);
    assert!(a.store.get().shuffle);

    // nothing changes: the time is put right once in a while
    b.store.update(|s| s.playback.position_ms = 60_000);
    w.pass(STATE_EVERY_MS - 1, &[&a, &b]);
    assert!(a.store.get().playback.position_ms < 60_000);
    w.pass(1, &[&a, &b]);
    assert!(a.store.get().playback.position_ms >= 60_000);
}

#[test]
fn a_remote_sends_the_song_on_and_follows_it() {
    let (w, a, b, c) = three();
    handed(&w, &a, &b);
    b.log();
    a.link().hand(a.peer("foldfold01"));
    w.pump();
    assert_eq!(b.log(), ["empty"]);
    assert!(!b.link().is_remote(), "it stays empty");
    assert_eq!(a.link().now().remote.unwrap().name, "Z Fold6");
    c.until("the songs are found", |c| c.store.with(|s| s.track.is_some()));
    w.pass(MOVE_MS, &[&a, &b, &c]);
    assert!(a.link().is_remote());
    assert!(a.log().iter().all(|l| !l.starts_with("say")));

    // the device playing says nothing to it
    w.cut(&c);
    a.link().hand(a.peer("tabtabtab1"));
    w.pass(MOVE_MS, &[&a, &b]);
    assert_eq!(a.log().last().unwrap(), "say HandFailed(\"탭 S10+\")");
}

#[test]
fn a_device_gone_without_a_word_is_shown_paused_and_goes_on_here() {
    let (w, a, b, _) = three();
    handed(&w, &a, &b);
    w.pass(60_000, &[&a, &b]);
    assert!(a.store.get().playback.playing);
    a.log();
    w.cut(&b);
    // (its last word was at most ten seconds ago, and it is looked at every five)
    w.pass(QUIET_MS - STATE_EVERY_MS, &[&a]);
    assert!(a.store.get().playback.playing);
    w.pass(STATE_EVERY_MS + 5_000, &[&a]);
    let now = a.link().now();
    assert!(now.lost && now.left && !a.store.get().playback.playing);
    assert_eq!(a.log(), ["say Lost(\"탭 S10+\")"]);
    assert_eq!(a.title(), "Idol");
    a.link().left_seen();
    assert!(!a.link().now().left);

    a.link().far(Far::Next);
    assert!(a.log().is_empty(), "only ▶ works");
    a.link().far(Far::Toggle);
    assert!(!a.link().is_remote());
    a.until("it plays here", |a| !a.log.lock().unwrap().is_empty());
    assert_eq!(a.log(), ["phone 0/2 None"]);
    w.pass(0, &[&a]);
    let ms = match a.log().first().map(String::as_str) {
        Some(s) => s
            .trim_start_matches("Seek(")
            .trim_end_matches(')')
            .parse::<i64>()
            .unwrap(),
        None => 0,
    };
    assert!((60_000..=100_000).contains(&ms), "from where it was last heard: {ms}");
}

#[test]
fn a_new_play_on_a_remote_plays_over_there() {
    let (w, a, b, _) = three();
    a.link().attach(a.peer("tabtabtab1"));
    w.pump();
    b.log();
    a.link().far(Far::Spotify {
        context: Some("spotify:album:x".into()),
        uris: vec!["spotify:track:a".into(), "spotify:track:b".into()],
        index: 1,
    });
    w.pump();
    assert_eq!(b.log(), ["spotify 1/2 at 0"]);
    a.link().far(Far::Radio {
        seed: Box::new(ytm("abcdefghijk", "Idol", 213_000)),
        name: "Idol 라디오".into(),
    });
    w.pump();
    b.until("it is found", |b| !b.log.lock().unwrap().is_empty());
    assert_eq!(b.log(), ["radio Idol 라디오"]);
    let e = |source: &str, id: &str, uri: &str| {
        Arc::new(Entry {
            source: source.into(),
            id: id.into(),
            uri: uri.into(),
            title: id.into(),
            ..Entry::default()
        })
    };
    let p = Playlist {
        id: "p1".into(),
        name: "괴꽃".into(),
        tracks: vec![
            e("ytm", "abcdefghijk", "ytm:abcdefghijk"),
            e("spotify", "a", "spotify:track:a"),
        ],
        ..Playlist::default()
    };
    assert!(a.link().play_shared(p.clone(), 1, false));
    w.pump();
    b.until("it is found", |b| !b.log.lock().unwrap().is_empty());
    assert_eq!(b.log(), ["shared link.p1 1/2 at 0"]);
    // (in a random order: the one picked first)
    assert!(a.link().play_shared(p.clone(), 1, true));
    w.pump();
    b.until("it is found", |b| !b.log.lock().unwrap().is_empty());
    assert_eq!(b.log(), ["shared link.p1 0/2 at 0"]);
    assert!(!b.link().play_shared(p, 1, false), "not a remote: it plays here");
    assert!(a.log().iter().all(|l| l == "empty"));
}

/// Songs of every source as one list, no shared playlist: over there from a remote, and on to a third device, each time
/// whole and with the place they play from.
#[test]
fn a_list_of_every_source_goes_over_whole() {
    let (w, a, b, c) = three();
    let e = |source: &str, id: &str, uri: &str| Entry {
        source: source.into(),
        id: id.into(),
        uri: uri.into(),
        title: id.into(),
        ..Entry::default()
    };
    let songs = vec![
        e("ytm", "abcdefghijk", "ytm:abcdefghijk"),
        e("spotify", "a", "spotify:track:a"),
        e("spotify", "b", "spotify:track:b"),
    ];
    a.link().attach(a.peer("tabtabtab1"));
    w.pump();
    b.log();
    let at = Place {
        kind: PlaceKind::Album,
        name: "괴꽃".into(),
        art: None,
        uri: Some("uni:album:1".into()),
        count: 3,
    };
    a.link().far(Far::Queue {
        songs,
        at,
        index: 1,
        shuffled: false,
    });
    w.pump();
    b.until("it is found", |b| !b.log.lock().unwrap().is_empty());
    let whole = r#"list Album 괴꽃 ["abcdefghijk", "a", "b"] from 1 at 0"#;
    assert_eq!(b.log(), [whole]);
    b.link().hand(b.peer("foldfold01"));
    w.pump();
    c.until("it is found", |c| c.log.lock().unwrap().iter().any(|l| l != "empty"));
    assert_eq!(c.log(), [whole]);
}

/// A music server's song is known by its server and place there, which every device with the server knows.
#[test]
fn a_servers_song_goes_by_its_key() {
    let s = PhoneSong {
        net: Some("0a1b2c3d.0011223344556677".into()),
        ..file(7, "Rain", "Band", 180_000)
    };
    assert_eq!(Song::from(&s).id, "net.0a1b2c3d.0011223344556677");
    assert_eq!(Song::from(&file(7, "Rain", "Band", 180_000)).id, "7");
}

/// A file in a PC's own folders: another PC may have another file under the same id.
#[test]
fn a_pcs_own_file_goes_by_its_name() {
    let (w, a, b, _) = three();
    let mine = |title: &str| PhoneSong {
        net: Some("00000000.0011223344556677".into()),
        ..file(0, title, "Band", 180_000)
    };
    *b.library.lock().unwrap() = vec![mine("Snow"), file(5, "Rain", "Band", 180_500)];
    *a.queue.lock().unwrap() = Queue::Phone {
        queue: Arc::new(vec![Arc::new(mine("Rain"))]),
        index: 0,
        radio: false,
    };
    a.plays("local:net.00000000.0011223344556677", "Rain", true);
    w.pump();
    a.link().hand(a.peer("tabtabtab1"));
    w.pump();
    b.until("the song is found", |b| b.store.with(|s| s.track.is_some()));
    assert_eq!(b.store.get().track.unwrap().id, "local:5");
}

#[test]
fn what_came_is_put_to_its_time_once_it_plays() {
    let (w, a, b, _) = three();
    // paused, repeating the song, a minute in
    a.plays_phone();
    a.store.update(|s| {
        s.playback.playing = false;
        s.playback.position_ms = 60_000;
        s.repeat = Repeat::One;
    });
    b.spotify_says.store(false, SeqCst);
    a.link().hand(a.peer("tabtabtab1"));
    w.pump();
    b.until("the songs are found", |b| b.store.with(|s| s.track.is_some()));
    b.log();
    w.pass(0, &[&b]);
    assert_eq!(b.log(), ["Seek(60000)", "Toggle", "Repeat", "Repeat"]);

    // a Spotify song: from its time in the play itself, and only once this device's own player has it
    a.link().end_remote(true);
    *a.queue.lock().unwrap() = Queue::Spotify;
    a.plays("spotify:4uLU6hMCjMI75M1A2tKUQC", "Never", false);
    a.store.update(|s| {
        s.playback.position_ms = 30_000;
        s.repeat = Repeat::One;
    });
    a.link().hand(a.peer("tabtabtab1"));
    w.pump();
    assert_eq!(b.log(), ["spotify 0/1 at 30000"]);
    w.pass(5_000, &[&b]);
    assert_eq!(b.log(), ["ask Spotify"], "the other one stopped");
    b.spotify_says.store(true, SeqCst);
    b.link().state_changed();
    w.pass(0, &[&b]);
    assert_eq!(b.log(), ["Toggle"]);
}

#[test]
fn songs_are_found_by_name_among_the_files_and_near_the_playing_one_on_youtube_music() {
    let (w, a, b, _) = three();
    let mut queue: Vec<Arc<PhoneSong>> = (0..15)
        .map(|i| Arc::new(file(i + 1, &format!("song{i}"), "Ado", 200_000)))
        .collect();
    Arc::make_mut(&mut queue[2]).artist = "nobody".into();
    *b.library.lock().unwrap() = vec![file(77, "SONG 1!", "ado", 201_000), file(78, "song0", "Ado", 250_000)];
    *a.queue.lock().unwrap() = Queue::Phone {
        queue: Arc::new(queue),
        index: 1,
        radio: false,
    };
    a.plays("local:2", "song1", true);
    w.pump();
    a.link().hand(a.peer("tabtabtab1"));
    w.pump();
    b.until("the songs are found", |b| b.store.with(|s| s.track.is_some()));
    let log = b.log();
    // the first is before the playing one, and its length is another's; the third is not there either
    assert_eq!(log.iter().filter(|l| l.starts_with("ask")).count(), 10, "{log:?}");
    assert_eq!(log.last().unwrap(), "phone 0/10 None");
    assert_eq!(b.store.get().track.unwrap().id, "local:77");

    let song = |title: &str, ms| Song {
        src: "local".into(),
        id: "9".into(),
        title: title.into(),
        artist: "Ado".into(),
        duration_ms: ms,
        ..Song::default()
    };
    let here = [file(1, "Show", "Ado", 100_000), ytm("abcdefghijk", "Show", 100_000)];
    assert!(same_file(&song("show!", 102_000), &here).is_some());
    assert!(same_file(&song("show!", 102_001), &here).is_none());
    assert!(same_file(&song("show!", 0), &here).is_some());
    assert!(same_file(&song("!?", 100_000), &here).is_none());
}

/// `a`, the remote of `b`, picks one of its files, which `b` has to look for on YouTube Music; that takes until
/// `searching` is let go.
fn a_slow_song(w: &World, a: &Arc<Device>, b: &Arc<Device>, title: &str) {
    a.link().far(Far::Phone {
        list: vec![file(9, title, "Ado", 200_000)],
        index: 0,
        key: None,
        title: None,
        shuffled: false,
    });
    w.pump();
    let asked = format!("ask {title}");
    b.until("it is looked for", |b| b.log.lock().unwrap().contains(&asked));
}

/// What the link's own threads have brought is done.
fn settled(b: &Arc<Device>, searches: usize) {
    let done = |b: &Device| b.log.lock().unwrap().iter().filter(|l| l.starts_with("phone")).count();
    let end = Instant::now() + Duration::from_millis(300);
    b.until("time goes by", |b| done(b) > searches || Instant::now() > end);
}

#[test]
fn a_song_picked_later_is_not_replaced_by_one_still_looked_for() {
    let (w, a, b, _) = three();
    handed(&w, &a, &b);
    let slow = b.searching.lock().unwrap();
    a_slow_song(&w, &a, &b, "slow");
    a.link().far(Far::Phone {
        list: vec![ytm("bbcdefghijk", "群青", 248_000)],
        index: 0,
        key: None,
        title: None,
        shuffled: false,
    });
    w.pump();
    b.until("the later one plays", |b| {
        b.store.with(|s| s.is_on("ytm:bbcdefghijk") && s.playback.playing)
    });
    b.log();
    drop(slow);
    settled(&b, 0);
    assert_eq!(b.store.get().track.unwrap().id, "ytm:bbcdefghijk");

    // with nothing after it the song that was looked for plays, however long that took
    a_slow_song(&w, &a, &b, "alone");
    b.until("found", |b| b.store.with(|s| s.is_on("ytm:foundalone_")));
}

#[test]
fn a_song_started_on_the_device_itself_is_not_replaced_by_one_still_looked_for() {
    let (w, a, b, _) = three();
    handed(&w, &a, &b);
    let slow = b.searching.lock().unwrap();
    a_slow_song(&w, &a, &b, "slow");
    b.starts.fetch_add(1, SeqCst);
    b.plays("ytm:cccdefghijk", "its own", true);
    b.log();
    drop(slow);
    settled(&b, 0);
    assert_eq!(b.store.get().track.unwrap().id, "ytm:cccdefghijk");
}

/// The song is still looked for when the device becomes the remote of another one: it does not start over there.
#[test]
fn a_song_looked_for_does_not_follow_to_another_device() {
    let (w, a, b, c) = three();
    handed(&w, &a, &b);
    let slow = b.searching.lock().unwrap();
    a_slow_song(&w, &a, &b, "slow");
    c.plays("ytm:cccdefghijk", "its own", true);
    w.pump();
    b.link().attach(b.peer("foldfold01"));
    w.pump();
    b.log();
    drop(slow);
    settled(&b, 0);
    assert!(b.log().iter().all(|l| !l.starts_with("phone")));
}

#[test]
fn spotify_is_asked_once_when_another_siren_changes_what_it_plays() {
    let (w, a, b, _) = three();
    a.plays("spotify:x", "Never", false);
    b.plays("ytm:abcdefghijk", "Idol", true);
    w.pump();
    b.plays("ytm:bbcdefghijk", "群青", true);
    w.pump();
    w.pass(1_499, &[&a]);
    assert!(a.log().is_empty());
    w.pass(1, &[&a]);
    assert_eq!(a.log(), ["ask Spotify"]);
    // not while it plays a song of its own
    a.plays("ytm:abcdefghijk", "Idol", false);
    b.plays("ytm:bbcdefghijk", "群青", false);
    w.pump();
    w.pass(5_000, &[&a]);
    assert!(a.log().is_empty());
}

/// An app with one cover of the user's, its file in `dir`, and nothing else to keep the same.
struct OneCover {
    dir: Scratch,
    cover: Mutex<Option<Cover>>,
}

impl Home for OneCover {
    fn now(&self) -> i64 {
        START
    }
    fn pack(&self, text: &str) -> String {
        text.into()
    }
    fn unpack(&self, packed: &str) -> Option<String> {
        Some(packed.into())
    }
    fn came(&self, _: &str) {}
    fn files(&self) -> Vec<PhoneSong> {
        Vec::new()
    }
    fn edit(&self, _: Edit) {}
    fn timing(&self, _: &str) -> Timing {
        Timing { shift: 0, start: -1 }
    }
    fn set_timing(&self, _: &str, _: Timing) {}
    fn timed(&self) -> Vec<String> {
        Vec::new()
    }
    fn relinked(&self, _: &str) {}
    fn servers(&self) -> Vec<Server> {
        Vec::new()
    }
    fn server_stamps(&self) -> BTreeMap<String, i64> {
        BTreeMap::new()
    }
    fn put_server(&self, _: Server, _: i64) {}
    fn drop_server(&self, _: &str, _: i64) {}
    fn covers(&self) -> Vec<String> {
        let c = self.cover.lock().unwrap();
        c.iter().map(|_| "t:spotify:abc".into()).collect()
    }
    fn cover(&self, _: &str) -> Option<Cover> {
        self.cover.lock().unwrap().clone()
    }
    fn put_cover(&self, _: &str, c: Cover) -> bool {
        *self.cover.lock().unwrap() = Some(c);
        true
    }
    fn cover_files_wanted(&self) -> Vec<String> {
        let given = self.cover.lock().unwrap().clone().and_then(|c| c.given);
        let name = given.map(|g| g.id).filter(|n| !self.dir.path(n).exists());
        name.into_iter().collect()
    }
    fn cover_file(&self, name: &str) -> Option<PathBuf> {
        Some(self.dir.path(name)).filter(|f| f.exists())
    }
    fn cover_file_came(&self, name: &str, at: &Path) {
        std::fs::rename(at, self.dir.path(name)).unwrap();
    }
    fn looks(&self) -> Vec<String> {
        Vec::new()
    }
    fn look(&self, _: &str) -> Option<LookValue> {
        None
    }
    fn put_look(&self, _: &str, _: LookValue) -> bool {
        false
    }
}

fn shares(d: &Arc<Device>) -> Arc<OneCover> {
    let dir = Scratch::new(&format!("one_cover_{}", d.id));
    let places = Places {
        playlists: Arc::new(Mutex::new(Playlists::open(dir.path(""), &Now::default()).0)),
        sending: Arc::new(Mutex::new(Sending::open(dir.path("")))),
        pins: dir.path("pins"),
        stamps: dir.path("ly.json"),
        parts: dir.path("parts"),
    };
    let app = Arc::new(OneCover {
        dir,
        cover: Mutex::default(),
    });
    let x = Exchange::new(&d.id, places, app.clone());
    d.link().keep_same(Share::start(x, Arc::downgrade(d.link())));
    app
}

#[test]
fn a_cover_put_on_one_reaches_the_others_with_its_file() {
    let (w, a, b, c) = three();
    let [on_a, on_b, on_c] = [&a, &b, &c].map(shares);
    let file: Vec<u8> = (0..400_000u32).map(|i| (i % 251) as u8).collect();
    let id = "0123456789abcdef01234567";
    std::fs::write(on_a.dir.path(id), &file).unwrap();
    let given = GivenCover {
        id: id.into(),
        bytes: file.len() as i64,
        ..GivenCover::default()
    };
    on_a.put_cover(
        "t:spotify:abc",
        Cover {
            at: START,
            given: Some(given),
            ..Cover::default()
        },
    );
    a.link().changed_here(Thing::Cover, "t:spotify:abc".into());
    a.until("both have it", |_| {
        w.pump();
        on_b.dir.path(id).exists() && on_c.dir.path(id).exists()
    });
    for d in [on_b, on_c] {
        assert_eq!(std::fs::read(d.dir.path(id)).unwrap(), file);
    }
}

#[test]
fn ids_are_twelve_small_letters_and_digits() {
    let ids: Vec<String> = (0..50).map(|_| link::new_id()).collect();
    for id in &ids {
        assert!(id.len() == 12 && id.bytes().all(|b| b.is_ascii_lowercase() || b.is_ascii_digit()));
    }
    assert!(ids.iter().any(|i| i != &ids[0]));
}

/// As the system's service discovery tells each of `to` what `from` announced.
fn discover(w: &World, what: Service, to: &Device) {
    let all: Vec<String> = {
        let a = w.announced.lock().unwrap();
        a.iter()
            .filter(|(s, ..)| *s == what)
            .map(|(_, n, _)| n.clone())
            .collect()
    };
    for name in all {
        to.link().found(what, name);
    }
}

#[test]
fn two_sirens_pair_find_each_other_and_talk_over_sockets() {
    let w = Arc::<World>::default();
    let (a, b) = (w.device("aaaaaaaa1", "S20"), w.device("bbbbbbbb2", "탭 S10+"));
    for d in [&a, &b] {
        *d.secret.lock().unwrap() = None;
        d.allowed.store(true, SeqCst);
        d.link().start();
        assert!(!d.link().now().running, "in no group");
    }
    // a wrong code ends it, on both
    a.link().start_pairing();
    let Pairing::Showing { code, until } = a.link().now().pairing else {
        panic!("no code")
    };
    assert_eq!(until, 180_000);
    assert!(a.link().now().running, "it made the group");
    let wrong = if code == "123456" { "123457" } else { "123456" };
    assert!(!b.link().join("12345"));
    assert!(b.link().join(wrong));
    discover(&w, Service::Pairing, &b);
    b.until("refused", |b| b.link().now().pairing == Pairing::Failed);
    a.until("refused", |a| a.link().now().pairing == Pairing::Failed);
    assert!(b.secret.lock().unwrap().is_none());

    // the right one
    a.link().start_pairing();
    let Pairing::Showing { code, .. } = a.link().now().pairing else {
        panic!("no code")
    };
    assert!(b.link().join(&format!("{} {}", &code[..3], &code[3..])));
    discover(&w, Service::Pairing, &b);
    b.until("paired", |b| b.link().now().pairing == Pairing::Done { added: false });
    a.until("paired", |a| a.link().now().pairing == Pairing::Done { added: true });
    assert_eq!(*a.secret.lock().unwrap(), *b.secret.lock().unwrap());
    assert!(b.link().now().running);

    // they find each other: the lower id dials
    discover(&w, Service::Siren, &b);
    discover(&w, Service::Siren, &a);
    a.until("b in reach", |a| a.link().now().peers.len() == 1);
    b.until("a in reach", |b| b.link().now().peers.len() == 1);
    assert_eq!(b.peer("aaaaaaaa1").name, "S20");
    b.plays("ytm:abcdefghijk", "Idol", true);
    a.until("what b plays", |a| a.peer("bbbbbbbb2").title == "Idol");

    // one goes: the other sees it at once, and both can start again
    b.link().stop();
    assert!(!b.link().now().running && b.link().now().peers.is_empty());
    a.until("b gone", |a| a.link().now().peers.is_empty());
    b.link().start();
    discover(&w, Service::Siren, &a);
    a.until("b again", |a| a.link().now().peers.len() == 1);

    // off screen, nothing playing: a minute more and it is off the network
    a.on_screen.store(false, SeqCst);
    w.pass(IDLE_MS, &[&a]);
    assert!(!a.link().now().running);
    assert!(
        w.announced
            .lock()
            .unwrap()
            .iter()
            .all(|(_, n, _)| !n.ends_with("aaaaaaaa1"))
    );
}

/// Every device looks on its own, as the system's service discovery does all the time.
fn discover_all(w: &World, what: Service, all: &[&Arc<Device>]) {
    for d in all {
        discover(w, what, d);
    }
}

/// A PC, where the person would be asked about an open port: it opens none and is announced nowhere, and still pairs, finds
/// the phone, is its remote and comes back when either of them was away.
#[test]
fn a_siren_that_opens_no_port_does_all_the_dialling() {
    let w = Arc::<World>::default();
    // (the phone has the lower id: it is the one to dial, but for this)
    let (phone, pc) = (w.device("aaaaaaaa1", "S20"), w.device("bbbbbbbb2", "PC"));
    pc.listens.store(false, SeqCst);
    for d in [&phone, &pc] {
        *d.secret.lock().unwrap() = None;
        d.allowed.store(true, SeqCst);
    }
    let of_pc = |w: &World| {
        let all = w.announced.lock().unwrap();
        all.iter().filter(|(_, n, _)| n.ends_with("bbbbbbbb2")).count()
    };
    phone.link().start_pairing();
    let Pairing::Showing { code, .. } = phone.link().now().pairing else {
        panic!("no code")
    };
    assert!(pc.link().join(&code));
    discover(&w, Service::Pairing, &pc);
    pc.until("paired", |d| d.link().now().pairing == Pairing::Done { added: false });
    assert!(pc.link().now().running && pc.link().now().problem.is_empty());
    assert_eq!(of_pc(&w), 0);

    let both = [&phone, &pc];
    let reach = |what: &str| {
        phone.until(what, |d| d.link().now().peers.len() == 1);
        pc.until(what, |d| d.link().now().peers.len() == 1);
    };
    discover_all(&w, Service::Siren, &both);
    reach("each other");

    // a song goes over to the PC and back
    phone.plays_phone();
    phone.link().hand(phone.peer("bbbbbbbb2"));
    phone.until("it went", |d| d.link().is_remote());
    pc.until("it plays there", |d| d.title() == "started");
    phone.link().give_back();
    phone.until("it is back", |d| !d.link().is_remote());

    // the phone's link ends and starts again, at another port
    phone.link().stop();
    pc.until("the phone gone", |d| d.link().now().peers.is_empty());
    phone.link().start();
    discover_all(&w, Service::Siren, &both);
    reach("each other after the phone was away");

    // its way breaks, and nobody finds anything new: the PC looks after it by itself
    phone.link().wifi(false);
    pc.until("the way gone", |d| d.link().now().peers.is_empty());
    w.pass(15_000, &[&pc]);
    reach("each other after the way broke");

    // the PC goes and comes back
    pc.link().stop();
    phone.until("the PC gone", |d| d.link().now().peers.is_empty());
    pc.link().start();
    discover_all(&w, Service::Siren, &both);
    reach("each other after the PC was away");
    assert_eq!(of_pc(&w), 0);

    // showing a code needs a port: there it is, for that long
    pc.link().start_pairing();
    assert_eq!(of_pc(&w), 1);
    pc.link().cancel_pairing();
    assert_eq!(of_pc(&w), 0);
}

/// Of two that open no port neither finds the other, and nothing goes wrong; one that opens its own is enough.
#[test]
fn one_open_port_is_enough_for_two() {
    let w = Arc::<World>::default();
    let (a, b) = (w.device("aaaaaaaa1", "ROG Ally"), w.device("bbbbbbbb2", "Galaxy Book"));
    for d in [&a, &b] {
        d.allowed.store(true, SeqCst);
        d.listens.store(false, SeqCst);
        d.link().start();
    }
    discover_all(&w, Service::Siren, &[&a, &b]);
    w.pass(60_000, &[&a, &b]);
    assert!(a.link().now().running && a.link().now().peers.is_empty() && b.link().now().peers.is_empty());

    a.link().stop();
    a.listens.store(true, SeqCst);
    a.link().start();
    discover_all(&w, Service::Siren, &[&a, &b]);
    a.until("b in reach", |d| d.link().now().peers.len() == 1);
    b.until("a in reach", |d| d.link().now().peers.len() == 1);
}
