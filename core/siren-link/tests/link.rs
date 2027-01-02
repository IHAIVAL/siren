//! Several Sirens in one test: each a whole [`Link`] with a made-up app around it, talking over a way of the test's own (with a
//! clock of the test's) or over real sockets on this machine.

use siren_link::here::{Here, Play, Press, Queue};
use siren_link::hub::{Heard, Hub, Out, Way};
use siren_link::lane::{Lender, Lent, Trouble, What};
use siren_link::link::{
    ADD_ANSWER_MS, About, GOT_MS, HELD_MS, IDLE_MS, Kept, LENT_MS, LOOK_MS, Link, MOVE_MS, NO_WORD_MS, Note, PROVE_MS,
    Pairing, Parcel, ParcelState, Passing, QUIET_MS, START_MS, STATE_EVERY_MS, Service, Shell, TURN_MS, Taking, Typed,
    UNSURE_MS,
};
use siren_link::net::Carrier;
use siren_link::seal::{Seal, Talk};
use siren_link::share::{Cover, Edit, Exchange, GivenCover, Home, LookValue, Places, Share, Syncing, Thing, Timing};
use siren_link::wire::{Peer, Session, Song, Sounds, Stamp};
use siren_link::{code, link, same_file};
use siren_play::host::Far;
use siren_play::list::SpotifyList;
use siren_play::song::PhoneSong;
use siren_play::spotify;
use siren_play::state::{Change, Output, OutputKind, Place, PlaceKind, Quality, Repeat, State, Track};
use siren_play::{More, Stand, Store, Watcher, entry_of};
use siren_store::Scratch;
use siren_sync::entry::{Entry, Playlist};
use siren_sync::playlists::{Now, Playlists};
use siren_sync::sending::Sending;
use siren_sync::servers::Server;
use std::collections::{BTreeMap, VecDeque};
use std::io::Read;
use std::net::{Ipv4Addr, SocketAddr, TcpListener, TcpStream};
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
    /// How many there were.
    sent: AtomicU64,
    ways: AtomicI64,
    /// What every device announces, for the ones that look: service, name, port.
    announced: Mutex<Vec<(Service, String, u16)>>,
    devices: Mutex<Vec<Weak<Device>>>,
    /// The frames that went out, when a test wants to read them.
    kept: Mutex<Option<Vec<Vec<u8>>>>,
    /// Reads every frame as it goes out.
    tap: Mutex<Tap>,
    /// Whose remote each device is, as its app keeps it: that outlives the app.
    remembered: Mutex<BTreeMap<String, String>>,
    /// And where each was reached.
    places: Mutex<BTreeMap<String, String>>,
}

struct Device {
    id: String,
    name: String,
    world: Arc<World>,
    store: Arc<Store>,
    link: OnceLock<Arc<Link>>,
    timers: Mutex<Vec<(i64, u64)>>,
    log: Mutex<Vec<String>>,
    /// The lines for the self-test's record.
    record: Mutex<Vec<String>>,
    secret: Mutex<Option<Vec<u8>>>,
    allowed: AtomicBool,
    on_screen: AtomicBool,
    /// Its system lets it run on while nobody uses it.
    stays: AtomicBool,
    listens: AtomicBool,
    queue: Mutex<Queue>,
    /// How far its wall clock is ahead of the others' (ms).
    skew: AtomicI64,
    /// Its own Spotify player says what it plays.
    spotify_says: AtomicBool,
    /// Its own Spotify player is what plays there, and what that gets its song in.
    on_spotify: AtomicBool,
    /// Where the songs of a queue that came stand in the whole one.
    stands: Mutex<Vec<Stand>>,
    /// The list its Spotify player was asked to play.
    spotify_list: Mutex<SpotifyList>,
    spotify_quality: Mutex<Option<Quality>>,
    spotify_volume: AtomicI64,
    /// How loud it is itself.
    volume: AtomicI64,
    library: Mutex<Vec<PhoneSong>>,
    /// How many songs its user started on it.
    starts: AtomicU64,
    /// And how often it was paused.
    pauses: AtomicU64,
    /// Held: YouTube Music does not answer yet.
    searching: Mutex<()>,
    /// How often its files were looked through for songs that came.
    looks: AtomicU64,
    ways: Mutex<Vec<(Way, Weak<Device>)>>,
    awake: AtomicBool,
    /// It is a Siren of before the connections had keys of their own.
    older: AtomicBool,
    dir: Scratch,
    /// The files of its library, by the songs' ids.
    files: Mutex<BTreeMap<String, PathBuf>>,
    free: AtomicI64,
    /// What its players are called on Spotify Connect.
    connect: Mutex<String>,
    spotify_id: Mutex<String>,
    /// The end of a call starts its song again.
    resumes: AtomicBool,
    /// What was put by while it follows another device.
    put_by: Mutex<Option<(Queue, State)>>,
    /// What was put among its songs.
    kept: Mutex<Vec<Kept>>,
    /// The sign-ins that came: whose, in which exchange, and what.
    pieces: Mutex<Vec<(String, String, Vec<u8>)>>,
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

impl Lender for Of {
    fn lend(&self, id: &str) -> Option<Lent> {
        let d = self.0.upgrade()?;
        d.note(format!("lend {id}"));
        let p = d.files.lock().unwrap().get(id).cloned()?;
        Some(Lent {
            name: p.file_name()?.to_str()?.into(),
            file: std::fs::File::open(p).ok()?,
        })
    }
    fn lend_art(&self, id: &str) -> Option<Vec<u8>> {
        (id == "7").then(|| b"a picture".to_vec())
    }
    fn lend_words(&self, id: &str) -> Option<String> {
        (id == "7").then(|| "[00:01.00]비".to_owned())
    }
}

impl Shell for Of {
    fn wall(&self) -> i64 {
        START + self.clock() + self.get().skew.load(SeqCst)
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
    fn stays(&self) -> bool {
        self.get().stays.load(SeqCst)
    }
    fn listens(&self) -> bool {
        self.get().listens.load(SeqCst)
    }
    fn about(&self) -> About {
        About {
            name: self.get().name.clone(),
            form: "PHONE".into(),
            app: "3.11.0".into(),
            spotify_device: self.get().spotify_id.lock().unwrap().clone(),
            spotify_name: self.get().connect.lock().unwrap().clone(),
        }
    }
    fn spotify_quality(&self) -> Option<Quality> {
        self.get().spotify_quality.lock().unwrap().clone()
    }
    fn spotify_volume(&self) -> i32 {
        self.get().spotify_volume.load(SeqCst) as i32
    }
    fn volume(&self) -> i32 {
        self.get().volume.load(SeqCst) as i32
    }
    fn set_volume(&self, pct: i32) {
        let d = self.get();
        d.volume.store(i64::from(pct), SeqCst);
        d.note(format!("so loud {pct}"));
    }
    fn secret(&self) -> Option<Vec<u8>> {
        self.get().secret.lock().unwrap().clone()
    }
    fn keep_secret(&self, secret: &[u8]) {
        *self.get().secret.lock().unwrap() = Some(secret.to_vec());
    }
    fn remembered(&self) -> String {
        let d = self.get();
        let all = d.world.remembered.lock().unwrap();
        all.get(&d.id).cloned().unwrap_or_default()
    }
    fn remember(&self, remote: &str) {
        let d = self.get();
        d.world.remembered.lock().unwrap().insert(d.id.clone(), remote.into());
    }
    fn places(&self) -> String {
        let d = self.get();
        let all = d.world.places.lock().unwrap();
        all.get(&d.id).cloned().unwrap_or_default()
    }
    fn keep_places(&self, places: &str) {
        let d = self.get();
        d.world.places.lock().unwrap().insert(d.id.clone(), places.into());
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
    fn log(&self, line: String) {
        self.get().record.lock().unwrap().push(line);
    }
    fn changed(&self) {}
    fn file(&self, id: &str) -> Option<PhoneSong> {
        let is = |s: &&PhoneSong| s.track_id() == format!("local:{id}");
        self.get().library.lock().unwrap().iter().find(is).cloned()
    }
    fn files(&self) -> Vec<PhoneSong> {
        // (reading a big library takes its time: held by `searching`)
        self.get().looks.fetch_add(1, SeqCst);
        drop(self.get().searching.lock().unwrap());
        self.get().library.lock().unwrap().clone()
    }
    fn on_ytm(&self, title: &str, artist: &str, duration_ms: i64) -> Option<PhoneSong> {
        self.get().note(format!("ask {title}"));
        drop(self.get().searching.lock().unwrap());
        (artist != "nobody").then(|| ytm(&format!("found{title:_<6}"), title, duration_ms))
    }
    fn borrowed(&self, s: PhoneSong) -> PhoneSong {
        PhoneSong {
            art: "its picture".into(),
            ..s
        }
    }
    fn parts(&self) -> Option<PathBuf> {
        Some(self.get().dir.path("parts"))
    }
    fn free(&self) -> i64 {
        self.get().free.load(SeqCst)
    }
    fn keep(&self, k: &Kept) -> bool {
        let d = self.get();
        let to = k.folders.iter().fold(d.dir.path("kept"), |p, f| p.join(f));
        std::fs::create_dir_all(&to).unwrap();
        std::fs::rename(&k.file, to.join(&k.name)).unwrap();
        d.library
            .lock()
            .unwrap()
            .push(file(99, &k.title, &k.artist, k.duration_ms));
        d.kept.lock().unwrap().push(k.clone());
        true
    }
    fn sign_ins_came(&self, from: Peer, id: &str, piece: &[u8]) {
        let d = self.get();
        d.note(format!("sign-ins of {}", from.name));
        d.pieces.lock().unwrap().push((from.id, id.into(), piece.to_vec()));
    }
}

/// `songs` in the order they were picked in, which stand there.
fn by_pick<T: Clone>(songs: &[T], stands: &[Stand]) -> Vec<T> {
    let mut l: Vec<_> = stands.iter().zip(songs).collect();
    l.sort_by_key(|(s, _)| s.picked);
    l.into_iter().map(|(_, s)| s.clone()).collect()
}

/// `queue`, whose songs stand at `all`, with `more` of them; `index` stays on its song.
fn widened<T>(queue: Vec<T>, index: &mut usize, more: Vec<T>, all: &mut Vec<Stand>, stands: Vec<Stand>) -> Vec<T> {
    let on = all[*index].plays;
    let songs = queue.into_iter().chain(more);
    let mut l: Vec<(Stand, T)> = all.drain(..).chain(stands).zip(songs).collect();
    l.sort_by_key(|(s, _)| s.plays);
    *index = l.iter().position(|(s, _)| s.plays == on).unwrap();
    let (stands, songs) = l.into_iter().unzip();
    *all = stands;
    songs
}

impl Here for Of {
    fn press(&self, b: Press) {
        let d = self.get();
        d.note(format!("{b:?}"));
        d.store.update(|s| match b {
            Press::Toggle => s.playback.playing = !s.playback.playing,
            Press::Seek(ms) => s.playback.position_ms = ms,
            Press::Repeat => s.repeat = s.repeat.next(),
            Press::Shuffle => s.shuffle = !s.shuffle,
            _ => {}
        });
        d.link().state_changed();
    }
    fn play(&self, p: Play) {
        let d = self.get();
        let id = match &p {
            Play::Context { uris, index, ms, .. } | Play::Uris { uris, index, ms } => {
                d.note(format!("spotify {}/{} at {ms}", index, uris.len()));
                let context = match &p {
                    Play::Context { context, offset, .. } => {
                        assert_eq!(offset, &uris[*index as usize]);
                        Some(context.clone())
                    }
                    _ => None,
                };
                d.store.update(|s| s.context.uri.clone_from(&context));
                *d.queue.lock().unwrap() = Queue::Spotify;
                *d.spotify_list.lock().unwrap() = SpotifyList {
                    context,
                    uris: Arc::new(uris.clone()),
                    at: Some(*index as usize),
                };
                uris[*index as usize].replace("spotify:track:", "spotify:")
            }
            Play::Phone {
                list,
                index,
                title,
                order,
                ..
            } => {
                d.note(format!("phone {}/{} {title:?}", index, list.len()));
                let queue: Arc<Vec<_>> = Arc::new(list.iter().cloned().map(Arc::new).collect());
                if let Some(on) = order.shuffle {
                    d.store.update(|s| s.shuffle = on);
                }
                d.stands.lock().unwrap().clone_from(&order.stands);
                let picked = by_pick(&queue, &order.stands);
                *d.queue.lock().unwrap() = Queue::Phone {
                    queue,
                    index: *index as usize,
                    picked: Arc::new(picked),
                    radio: false,
                };
                list[*index as usize].track_id()
            }
            Play::Radio { seed, name } => {
                d.note(format!("radio {name}"));
                seed.track_id()
            }
            Play::Shared {
                playlist, index, ms, ..
            } => {
                d.note(format!(
                    "shared {} {}/{} at {ms}",
                    playlist.id,
                    index,
                    playlist.tracks.len()
                ));
                playlist.tracks[*index as usize].track_id().unwrap()
            }
            Play::List {
                songs,
                at,
                index,
                ms,
                order,
            } => {
                let ids: Vec<&str> = songs.iter().map(|e| &*e.id).collect();
                d.note(format!("list {:?} {} {ids:?} from {index} at {ms}", at.kind, at.name));
                d.store
                    .update(|s| (s.context, s.shuffle) = (at.clone(), order.shuffle == Some(true)));
                d.stands.lock().unwrap().clone_from(&order.stands);
                *d.queue.lock().unwrap() = Queue::Shared {
                    queue: songs.clone(),
                    index: *index as usize,
                    picked: order.stands.iter().map(|s| s.picked).collect(),
                    playlist: String::new(),
                    stand_in: None,
                };
                songs[*index as usize].track_id().unwrap()
            }
        };
        d.plays(&id, "started", true);
    }
    fn queue(&self) -> Queue {
        self.get().queue.lock().unwrap().clone()
    }
    fn spotify_list(&self) -> SpotifyList {
        self.get().spotify_list.lock().unwrap().clone()
    }
    fn starts(&self) -> u64 {
        self.get().starts.load(SeqCst)
    }
    // (the lists are all that is started on these)
    fn lists(&self) -> u64 {
        self.starts()
    }
    fn pauses(&self) -> u64 {
        self.get().pauses.load(SeqCst)
    }
    fn replace(&self, songs: Vec<(String, PhoneSong)>) {
        let d = self.get();
        let (old, new): (Vec<_>, Vec<_>) = songs.iter().map(|(id, s)| (&**id, s.track_id())).unzip();
        d.note(format!("replace {old:?} with {new:?}"));
        if let Queue::Phone { queue, .. } = &mut *d.queue.lock().unwrap() {
            for s in Arc::make_mut(queue) {
                if let Some((_, new)) = songs.iter().find(|n| n.0 == s.track_id()) {
                    *s = Arc::new(new.clone());
                }
            }
        }
    }
    fn more(&self, songs: More, stands: Vec<Stand>) {
        let d = self.get();
        let n = stands.len();
        d.note(format!("more {n}"));
        let mut all = d.stands.lock().unwrap();
        match (&mut *d.queue.lock().unwrap(), songs) {
            (
                Queue::Phone {
                    queue, index, picked, ..
                },
                More::Songs(l),
            ) => {
                let l = l.into_iter().map(Arc::new).collect();
                let l = widened((**queue).clone(), index, l, &mut all, stands);
                *picked = Arc::new(by_pick(&l, &all));
                *queue = Arc::new(l);
            }
            (
                Queue::Shared {
                    queue, index, picked, ..
                },
                More::Entries(l),
            ) => {
                *queue = widened(std::mem::take(queue), index, l, &mut all, stands);
                *picked = all.iter().map(|s| s.picked).collect();
            }
            (q, l) => panic!("{l:?} for {q:?}"),
        }
    }
    fn empty(&self) {
        let d = self.get();
        d.note("empty".into());
        *d.queue.lock().unwrap() = Queue::Spotify;
        d.store.update(|s| s.playback.playing = false);
    }
    fn spotify_takes(&self) {
        let d = self.get();
        d.on_spotify.store(true, SeqCst);
        d.plays_spotify(&["cast".into()], 0, "", &[]);
    }
    fn stay_silent(&self) {
        self.get().resumes.store(false, SeqCst);
    }
    fn put_by(&self) {
        let d = self.get();
        let mut s = d.store.get();
        s.playback.position_ms = s.playback.position_at(d.world.ms.load(SeqCst));
        s.playback.playing = false;
        *d.put_by.lock().unwrap() = Some((d.queue.lock().unwrap().clone(), s));
    }
    fn bring_back(&self) {
        let d = self.get();
        let Some((q, s)) = d.put_by.lock().unwrap().take() else {
            return;
        };
        *d.queue.lock().unwrap() = q;
        d.store.update(|now| *now = s);
    }
    fn forget_put_by(&self) {
        *self.get().put_by.lock().unwrap() = None;
    }
    fn plays_here(&self, _: &str, _: i64) -> bool {
        self.get().spotify_says.load(SeqCst)
    }
    fn ask_spotify(&self, playing: &[String]) {
        self.get().note(format!("ask Spotify {playing:?}"));
    }
    fn volume(&self, pct: i32) {
        self.get().note(format!("volume {pct}"));
    }
    fn on_own_spotify(&self) -> bool {
        self.get().on_spotify.load(SeqCst)
    }
    fn add(&self, songs: Vec<Entry>, next: bool) -> bool {
        let titles: Vec<&str> = songs.iter().map(|e| &*e.title).collect();
        self.get()
            .note(format!("add {} {titles:?}", if next { "next" } else { "last" }));
        true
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
            let older = |d: &Device| d.older.load(SeqCst);
            let frame = if older(&d) || to.upgrade().is_some_and(|to| older(&to)) {
                of_before(frame)
            } else {
                frame
            };
            d.world.tap.lock().unwrap().goes(way, &frame);
            if let Some(all) = &mut *d.world.kept.lock().unwrap() {
                all.push(frame.clone());
            }
            d.world.frames.lock().unwrap().push_back((to, way, frame));
            d.world.sent.fetch_add(1, SeqCst);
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
            record: Mutex::default(),
            secret: Mutex::new(Some(SECRET.to_vec())),
            allowed: AtomicBool::new(false),
            on_screen: AtomicBool::new(true),
            stays: AtomicBool::new(false),
            listens: AtomicBool::new(true),
            queue: Mutex::new(Queue::Spotify),
            skew: AtomicI64::new(0),
            spotify_says: AtomicBool::new(false),
            on_spotify: AtomicBool::new(false),
            stands: Mutex::default(),
            spotify_list: Mutex::default(),
            spotify_quality: Mutex::default(),
            spotify_volume: AtomicI64::new(-1),
            volume: AtomicI64::new(-1),
            library: Mutex::default(),
            starts: AtomicU64::new(0),
            pauses: AtomicU64::new(0),
            searching: Mutex::default(),
            looks: AtomicU64::new(0),
            ways: Mutex::default(),
            awake: AtomicBool::new(false),
            older: AtomicBool::new(false),
            dir: Scratch::new(&format!("link_{id}")),
            connect: Mutex::default(),
            spotify_id: Mutex::default(),
            files: Mutex::default(),
            free: AtomicI64::new(i64::MAX / 4),
            resumes: AtomicBool::new(false),
            put_by: Mutex::default(),
            kept: Mutex::default(),
            pieces: Mutex::default(),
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

    /// It is on again: `a` and `b`, which were cut off, have a new way to each other, each with the link it had.
    fn mend(&self, a: &Arc<Device>, b: &Arc<Device>) {
        let way = self.ways.fetch_add(1, SeqCst) as Way;
        for (x, y) in [(a, b), (b, a)] {
            x.ways.lock().unwrap().push((way, Arc::downgrade(y)));
        }
        a.link().opened(way);
        b.link().opened(way);
        self.pump();
    }

    /// Every device works on what its link's own threads brought.
    fn works(&self) {
        let all: Vec<_> = self.devices.lock().unwrap().iter().filter_map(Weak::upgrade).collect();
        for d in &all {
            if d.awake.swap(false, SeqCst) {
                d.link().work();
            }
        }
        std::thread::sleep(Duration::from_millis(1));
    }

    fn pump(&self) {
        while let Some((to, way, frame)) = { self.frames.lock().unwrap().pop_front() } {
            if let Some(to) = to.upgrade() {
                to.link().received(way, frame);
            }
        }
    }

    /// Only what is on its way to `d` gets there, and its answers do not.
    fn only(&self, d: &Device) {
        let all = std::mem::take(&mut *self.frames.lock().unwrap());
        for (to, way, frame) in all {
            if let Some(to) = to.upgrade().filter(|to| to.id == d.id) {
                to.link().received(way, frame);
            }
        }
        self.frames.lock().unwrap().clear();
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
    /// The way this device has to `other`.
    fn way_of(&self, other: &Device) -> Way {
        let ways = self.ways.lock().unwrap();
        ways.iter()
            .find(|(_, d)| d.upgrade().is_some_and(|d| d.id == other.id))
            .unwrap()
            .0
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
            picked: Arc::default(),
            radio: false,
        };
        self.plays("ytm:abcdefghijk", "Idol", true);
    }
    /// Its Spotify player plays the `at`-th of the songs `ids`, which the app asked it for as a list (of `context`), and
    /// names `next` as those that come then.
    fn plays_spotify(&self, ids: &[String], at: usize, context: &str, next: &[String]) {
        *self.spotify_list.lock().unwrap() = SpotifyList {
            context: (!context.is_empty()).then(|| context.into()),
            uris: Arc::new(ids.iter().map(|id| format!("spotify:track:{id}")).collect()),
            at: Some(at),
        };
        *self.queue.lock().unwrap() = Queue::Spotify;
        self.store
            .update(|s| s.context.uri = (!context.is_empty()).then(|| context.into()));
        self.plays(&format!("spotify:{}", ids[at]), &format!("Song {}", ids[at]), true);
        self.store.update(|s| {
            let now = s.track.clone().unwrap();
            let track = |id: &String| Track {
                id: format!("spotify:{id}"),
                title: format!("Song {id}"),
                ..now.clone()
            };
            s.up_next = next.iter().map(track).collect::<Vec<_>>().into();
        });
    }
    /// The songs its Spotify player was asked to play, and the one it began with.
    fn asked_spotify(&self) -> (Vec<String>, Option<usize>) {
        let l = self.spotify_list.lock().unwrap();
        let id = |u: &String| u.strip_prefix("spotify:track:").unwrap().to_owned();
        (l.uris.iter().map(id).collect(), l.at)
    }
    /// Its own player has `songs` and is at the `index`-th of them.
    fn plays_songs(&self, songs: Vec<PhoneSong>, index: usize) {
        *self.queue.lock().unwrap() = Queue::Phone {
            queue: Arc::new(songs.into_iter().map(Arc::new).collect()),
            index,
            picked: Arc::default(),
            radio: false,
        };
        self.goes_to(index);
    }
    /// Its own player goes to the `to`-th song of the list it has.
    fn goes_to(&self, to: usize) {
        let song = match &mut *self.queue.lock().unwrap() {
            Queue::Phone { queue, index, .. } => {
                *index = to;
                queue[to].clone()
            }
            q => panic!("{q:?}"),
        };
        self.plays(&song.track_id(), &song.title, true);
    }
    /// The songs its own player has, and where it is.
    fn has(&self) -> (Vec<String>, usize) {
        match &*self.queue.lock().unwrap() {
            Queue::Phone { queue, index, .. } => (queue.iter().map(|s| s.title.clone()).collect(), *index),
            q => panic!("{q:?}"),
        }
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
        while !is(self) {
            assert!(Instant::now() < end, "never: {what}");
            self.world.works();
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
        // (one that plays nothing follows another only while it is looked at)
        d.on_screen.store(false, SeqCst);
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
fn a_button_for_another_sirens_spotify_player_is_pressed_there() {
    use spotify::Press::{Next, Pause, Play, Previous, Repeat as Again, Seek, Shuffle};
    let (w, a, b, c) = three();
    b.on_spotify.store(true, SeqCst);
    b.plays("spotify:a", "Song a", true);
    w.pump();
    // told what is wanted, not the other way: what is so already stays
    for (what, there) in [
        (Pause, vec!["Toggle"]),
        (Pause, vec![]),
        (Play, vec!["Toggle"]),
        (Play, vec![]),
        (Next, vec!["Next"]),
        (Previous, vec!["PreviousSong"]),
        (Seek(42_000), vec!["Seek(42000)"]),
        (Shuffle(true), vec!["Shuffle"]),
        (Shuffle(true), vec![]),
        (Shuffle(false), vec!["Shuffle"]),
        (Again(Repeat::One), vec!["Repeat", "Repeat"]),
        (Again(Repeat::One), vec![]),
        (Again(Repeat::Off), vec!["Repeat"]),
    ] {
        assert!(a.link().press(&b.id, what));
        w.pump();
        assert_eq!(b.log(), there, "{what:?}");
    }
    // (nothing is handed over by that, and only that one is told)
    assert!(!a.link().is_remote() && a.log().is_empty() && c.log().is_empty());

    // another source's song there is not what the button was for
    b.on_spotify.store(false, SeqCst);
    b.plays_phone();
    for what in [Pause, Next, Seek(1)] {
        assert!(a.link().press(&b.id, what));
    }
    w.pump();
    assert!(b.log().is_empty() && b.store.get().playback.playing);
    // (a remote's buttons are for whatever plays)
    a.link().attach(a.peer(&b.id));
    a.link().far(Far::Toggle);
    w.pump();
    assert_eq!(b.log(), ["Toggle"]);

    let way = c.way_of(&b);
    w.cut(&b);
    c.link().closed(way);
    assert!(!c.link().press(&b.id, Next), "not in reach");
}

fn of_quality(codec: &str, kbps: i32, bits: i32) -> Quality {
    Quality {
        codec: codec.into(),
        kbps,
        bits,
        khz: 44.1,
    }
}

/// A PC's Soloist, as Spotify's Web API names it to the other devices.
fn soloist() -> Output {
    Output {
        id: "speaker1".into(),
        name: "Siren PC (MY-LAPTOP)".into(),
        kind: OutputKind::Connect,
        form: "Speaker".into(),
    }
}

/// User 12-27 "리모컨에서 음질 보아게 해달라니까": a phone that sees the PC on Spotify Connect is no remote of the link, and had no figures.
#[test]
fn every_device_is_told_what_the_spotify_player_here_gets() {
    let (w, a, b, _) = three();
    let told = || a.peer(&b.id).sounds;
    b.on_spotify.store(true, SeqCst);
    b.plays("spotify:a", "Song a", true);
    w.pump();
    assert_eq!(told(), None, "not known yet: nothing is claimed");

    // (known a moment after the song starts, and it may become better in its middle)
    for q in [of_quality("Vorbis", 160, 0), of_quality("FLAC", 0, 24)] {
        *b.spotify_quality.lock().unwrap() = Some(q.clone());
        b.link().state_changed();
        w.pump();
        let sounds = Sounds {
            song: "spotify:a".into(),
            duration_ms: 213_000,
            quality: q,
        };
        assert_eq!(told(), Some(sounds));
    }
    // the next song, whose figures are not there yet
    *b.spotify_quality.lock().unwrap() = None;
    b.plays("spotify:b", "Song b", true);
    w.pump();
    assert_eq!((a.peer(&b.id).title, told()), ("Song b".into(), None));

    // what is no sound of this device's own Spotify player is not told as one
    *b.spotify_quality.lock().unwrap() = Some(of_quality("AAC", 256, 0));
    b.store.update(|s| s.output = soloist());
    b.link().state_changed();
    w.pump();
    assert_eq!(told(), None, "it plays on another device");
    b.store.update(|s| s.output = Output::this_phone());
    b.plays_phone();
    w.pump();
    assert_eq!(told(), None, "YouTube Music's");
    b.plays("spotify:b", "Song b", true);
    b.link().attach(b.peer(&a.id));
    w.pump();
    assert_eq!(told(), None, "a remote");
}

#[test]
fn a_remote_of_a_device_that_shows_another_ones_song_is_told_its_quality_too() {
    let (w, a, b, _) = three();
    let flac = of_quality("FLAC", 0, 24);
    b.plays("spotify:a", "Song a", true);
    b.store.update(|s| s.output = soloist());
    a.link().attach(a.peer(&b.id));
    w.pump();
    w.pass(0, &[&a, &b]);
    assert_eq!(a.store.get().quality, None, "the Siren there told nothing");
    b.store.update(|s| s.quality = Some(flac.clone()));
    b.link().state_changed();
    w.pass(250, &[&a, &b]);
    assert_eq!(a.store.get().quality, Some(flac));
}

/// A queue's song may play as another edition of it, or as another source's: its figures are what really plays.
#[test]
fn a_queues_song_has_the_quality_of_what_plays_in_its_place() {
    let entry = |id: &str, title: &str, ms: i64| Entry {
        source: "spotify".into(),
        id: id.into(),
        uri: format!("spotify:track:{id}"),
        title: title.into(),
        artist: "YOASOBI".into(),
        duration_ms: ms,
        ..Entry::default()
    };
    let (w, a, b, _) = three();
    let queue = |index: usize, stand_in: Option<&str>| {
        *b.queue.lock().unwrap() = Queue::Shared {
            queue: vec![entry("listed", "Idol", 213_400), entry("next", "群青", 248_000)],
            index,
            picked: Vec::new(),
            playlist: "mine".into(),
            stand_in: stand_in.map(str::to_owned),
        };
    };
    let shown = || {
        b.link().state_changed();
        w.pass(STATE_EVERY_MS, &[&a, &b]);
        (a.title(), a.store.get().quality.map(|q| q.codec))
    };
    a.link().attach(a.peer(&b.id));
    *b.spotify_quality.lock().unwrap() = Some(of_quality("FLAC", 0, 24));
    queue(0, None);
    b.plays("spotify:edition", "Idol", true);
    assert_eq!(shown(), ("Idol".into(), Some("FLAC".into())));

    // (on its way to its next song: the last one's figures are not that one's)
    queue(1, None);
    assert_eq!(shown(), ("群青".into(), None));

    b.plays("ytm:abcdefghijk", "Gunjou", true);
    b.store.update(|s| s.quality = Some(of_quality("Opus", 160, 0)));
    assert_eq!(shown(), ("群青".into(), None));
    queue(1, Some("ytm:abcdefghijk"));
    assert_eq!(shown(), ("群青".into(), Some("Opus".into())));
}

#[test]
fn a_remote_is_told_what_the_spotify_player_there_really_gets() {
    let flac = of_quality("FLAC", 0, 24);
    let (w, a, b, _) = three();
    b.on_spotify.store(true, SeqCst);
    b.plays("spotify:a", "Song a", true);
    a.link().attach(a.peer(&b.id));
    w.pump();
    w.pass(0, &[&a, &b]);
    assert_eq!(
        (a.title(), a.store.get().quality),
        ("Song a".into(), None),
        "not known yet: nothing is claimed"
    );
    *b.spotify_quality.lock().unwrap() = Some(flac.clone());
    b.link().state_changed();
    w.pass(250, &[&a, &b]);
    assert_eq!(a.store.get().quality, Some(flac));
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

/// YouTube Music songs by their numbers.
fn numbered(numbers: impl IntoIterator<Item = usize>) -> Vec<PhoneSong> {
    let song = |n| ytm(&format!("song{n:07}"), &format!("No. {n}"), 200_000);
    numbers.into_iter().map(song).collect()
}

fn names(numbers: impl IntoIterator<Item = usize>) -> Vec<String> {
    numbers.into_iter().map(|n| format!("No. {n}")).collect()
}

/// `a` hands the `index`-th of `n` songs to `b`, which goes on to the `on`-th, and loses it then.
fn lost_on(w: &World, a: &Arc<Device>, b: &Arc<Device>, n: usize, index: usize, on: usize) {
    a.plays_songs(numbered(0..n), index);
    w.pump();
    a.link().hand(a.peer(&b.id));
    w.pump();
    b.until("the songs are found", |b| b.store.with(|s| s.track.is_some()));
    w.pass(5_000, &[a, b]);
    b.goes_to(on);
    w.pass(STATE_EVERY_MS, &[a, b]);
    assert_eq!(a.title(), format!("No. {on}"));
    w.cut(b);
    w.pass(QUIET_MS + 5_000, &[a]);
    assert!(a.link().now().lost);
    a.log();
}

/// 01-02: a remote knew of the songs that come next alone, so what went on here had none of those before.
#[test]
fn going_on_here_after_a_loss_has_the_songs_before_too() {
    let (w, a, b, _) = three();
    lost_on(&w, &a, &b, 120, 30, 33);
    a.link().far(Far::Toggle);
    a.until("it plays here", |a| !a.log.lock().unwrap().is_empty());
    assert_eq!(a.has(), (names(0..120), 33));
}

#[test]
fn a_lost_song_handed_on_takes_the_songs_before_along() {
    let (w, a, b, c) = three();
    lost_on(&w, &a, &b, 120, 30, 33);
    a.link().hand(a.peer(&c.id));
    w.pump();
    c.until("the songs are found", |c| c.store.with(|s| s.track.is_some()));
    assert_eq!(c.has(), (names(0..120), 33));
}

/// What was changed over there after the hand-over is so here too.
#[test]
fn going_on_here_after_a_loss_has_the_queue_as_it_was_changed_there() {
    let on_for = |there: Vec<usize>, at: usize, ms: i64| {
        let (w, a, b, _) = three();
        a.plays_songs(numbered(0..120), 30);
        w.pump();
        a.link().hand(a.peer(&b.id));
        w.pump();
        b.until("the songs are found", |b| b.store.with(|s| s.track.is_some()));
        w.pass(5_000, &[&a, &b]);
        b.plays_songs(numbered(there), at);
        w.pass(ms, &[&a, &b]);
        w.cut(&b);
        w.pass(QUIET_MS + 5_000, &[&a]);
        a.log();
        a.link().far(Far::Toggle);
        a.until("it plays here", |a| !a.log.lock().unwrap().is_empty());
        a.has()
    };
    let on = |there, at| on_for(there, at, STATE_EVERY_MS);
    // (one put in, one taken out)
    let there: Vec<usize> = (0..32).chain([500]).chain((32..120).filter(|n| *n != 40)).collect();
    assert_eq!(on(there.clone(), 31), (names(there), 31));
    // (what comes next taken out)
    assert_eq!(on((0..40).collect(), 31), (names(0..40), 31));
    // (shuffled: the playing song first, what follows in a new order)
    let there: Vec<usize> = [30].into_iter().chain((0..30).rev()).chain(31..120).collect();
    let (songs, at) = on(there, 0);
    assert_eq!((songs.len(), &*songs[at], &*songs[at + 1]), (120, "No. 30", "No. 29"));
    // (another list with the same song in it: its songs before are asked for)
    let there: Vec<usize> = (200..230).chain(30..110).collect();
    assert_eq!(on(there.clone(), 29), (names(there.clone()), 29));
    // (lost before they were: nothing is known of them)
    let soon = |ms| on_for(there.clone(), 29, ms);
    assert_eq!(soon(1_000), (names((229..230).chain(30..80)), 0));
}

/// A list of these songs as its own player plays it shuffled, the numbers their places as picked, on the `index`-th.
fn plays_shuffled(d: &Device, numbers: &[usize], index: usize) {
    d.plays_songs(numbered(numbers.iter().copied()), index);
    if let Queue::Phone { queue, picked, .. } = &mut *d.queue.lock().unwrap() {
        let mut by_pick = (**queue).clone();
        by_pick.sort_by_key(|s| s.title[4..].parse::<usize>().unwrap());
        *picked = Arc::new(by_pick);
    }
    d.store.update(|s| s.shuffle = true);
}

fn as_picked(d: &Device) -> Vec<String> {
    match &*d.queue.lock().unwrap() {
        Queue::Phone { picked, .. } => picked.iter().map(|s| s.title.clone()).collect(),
        q => panic!("{q:?}"),
    }
}

/// `by` picks `to` for what plays, and it begins there. What was asked of that one.
fn sends(w: &World, by: &Arc<Device>, to: &Arc<Device>) -> Vec<String> {
    w.pump();
    to.log();
    if by.id == to.id {
        by.link().give_back();
    } else {
        by.link().hand(by.peer(&to.id));
    }
    w.pump();
    let plays = |l: &String| {
        ["phone ", "list ", "shared ", "spotify "]
            .iter()
            .any(|p| l.starts_with(p))
    };
    to.until("it plays there", |d| d.log.lock().unwrap().iter().any(plays));
    w.pass(5_000, &[by, to]);
    to.log()
}

/// User's spec 01-02 §10, §13: a shuffled queue came as a list in that order, and the order it was picked in was gone.
#[test]
fn a_shuffled_queue_arrives_shuffled_and_unshuffles_to_the_order_picked() {
    let plays = [4, 2, 5, 1, 3];
    let (w, a, b, _) = three();
    plays_shuffled(&a, &plays, 2);
    sends(&w, &a, &b);
    assert_eq!(b.has(), (names(plays), 2));
    assert_eq!((as_picked(&b), b.store.get().shuffle), (names(1..=5), true));
    // and back again
    sends(&w, &a, &a);
    assert_eq!(a.has(), (names(plays), 2));
    assert_eq!((as_picked(&a), a.store.get().shuffle), (names(1..=5), true));

    // one that is not shuffled is not where another one was
    a.plays_songs(numbered(1..=5), 2);
    a.store.update(|s| s.shuffle = false);
    b.store.update(|s| s.shuffle = true);
    sends(&w, &a, &b);
    assert_eq!((as_picked(&b), b.store.get().shuffle), (names(1..=5), false));

    // songs of every source
    let (w, a, b, _) = three();
    *a.queue.lock().unwrap() = Queue::Shared {
        queue: numbered(plays).iter().map(entry_of).collect(),
        index: 2,
        picked: plays.iter().map(|n| n - 1).collect(),
        playlist: String::new(),
        stand_in: None,
    };
    a.store.update(|s| s.shuffle = true);
    a.plays("ytm:song0000005", "No. 5", true);
    sends(&w, &a, &b);
    match &*b.queue.lock().unwrap() {
        Queue::Shared { queue, picked, .. } => {
            assert_eq!(queue.iter().map(|e| e.title.clone()).collect::<Vec<_>>(), names(plays));
            assert_eq!(*picked, [3, 1, 4, 0, 2]);
        }
        q => panic!("{q:?}"),
    }
    assert!(b.store.get().shuffle);

    // Spotify has the order: shuffle is switched there as repeat is, and only where it is another
    for (there, here) in [(true, false), (false, true), (true, true)] {
        let (w, a, b, _) = three();
        for d in [&a, &b] {
            d.spotify_says.store(true, SeqCst);
        }
        a.plays("spotify:a", "Song a", true);
        a.store.update(|s| (s.shuffle, s.repeat) = (there, Repeat::All));
        b.store.update(|s| s.shuffle = here);
        let (log, now) = (sends(&w, &a, &b), b.store.get());
        assert_eq!((now.shuffle, now.repeat), (there, Repeat::All), "{log:?}");
        assert_eq!(log.contains(&"Shuffle".into()), there != here);
    }
}

/// A radio went over as its playing song alone, and another radio of that one began there.
#[test]
fn a_radio_goes_over_with_its_songs() {
    let (w, a, b, _) = three();
    a.plays_songs(numbered(1..=8), 3);
    if let Queue::Phone { radio, .. } = &mut *a.queue.lock().unwrap() {
        *radio = true;
    }
    a.store.update(|s| {
        s.context = Place {
            kind: PlaceKind::None,
            uri: Some("ytmradio:song0000001".into()),
            name: "No. 1 라디오".into(),
            ..Place::none()
        }
    });
    assert_eq!(sends(&w, &a, &b), ["phone 3/8 Some(\"No. 1 라디오\")"]);
    assert_eq!(b.has(), (names(1..=8), 3));
}

/// Tapped on a remote it is as tapped over there: that device's own shuffle and repeat stay, unless the play asks for shuffle.
#[test]
fn a_song_tapped_on_a_remote_leaves_shuffle_and_repeat_as_they_are_there() {
    for mixed in [false, true] {
        let (w, a, b, _) = three();
        handed(&w, &a, &b);
        w.pass(5_000, &[&a, &b]);
        b.store.update(|s| (s.shuffle, s.repeat) = (false, Repeat::One));
        b.link().state_changed();
        w.pass(300, &[&a, &b]);
        let tap = |shuffled: bool| {
            b.log();
            a.link().far(if mixed {
                Far::Queue {
                    songs: numbered(1..=30).iter().map(entry_of).collect(),
                    at: Place::none(),
                    index: 3,
                    shuffled,
                }
            } else {
                Far::Phone {
                    list: numbered(1..=30),
                    index: 3,
                    key: None,
                    title: None,
                    shuffled,
                }
            });
            w.pump();
            b.until("it plays there", |b| !b.log.lock().unwrap().is_empty());
            w.pass(5_000, &[&a, &b]);
        };
        tap(false);
        let now = b.store.get();
        assert_eq!(
            (now.shuffle, now.repeat),
            (false, Repeat::One),
            "{mixed}: {:?}",
            b.log()
        );
        tap(true);
        let now = b.store.get();
        assert_eq!((now.shuffle, now.repeat), (true, Repeat::One), "{mixed}: {:?}", b.log());
        if !mixed {
            assert_ne!(b.has().0, names(1..=30));
            assert_eq!(as_picked(&b), names(1..=30), "and off is the list as it is");
        }
    }
}

// ---- a queue longer than what goes in one message

fn seal() -> Seal {
    Seal::new(&code::key(SECRET), &code::group(SECRET))
}

/// Who says it, and the sealed box.
fn split(frame: &[u8]) -> (&str, &[u8]) {
    let (from, sealed) = frame[1..].split_at(usize::from(frame[0]));
    (std::str::from_utf8(from).unwrap(), sealed)
}

/// A first word as a Siren of before says it, or hears it: without the random bytes, which it knows nothing of.
fn of_before(frame: Vec<u8>) -> Vec<u8> {
    let (from, sealed) = split(&frame);
    let said = String::from_utf8(seal().open(from, sealed).expect("sealed as before")).unwrap();
    let mut said = siren_golden::parse(&said);
    said.as_object_mut().unwrap().remove("r");
    let sealed = seal().seal(from, said.to_string().as_bytes());
    [&[from.len() as u8], from.as_bytes(), &sealed].concat()
}

/// What a device of the group hears that hears every word from its connection's first on.
#[derive(Default)]
struct Tap {
    /// By the way: each side's id and the random bytes it began with.
    begun: BTreeMap<Way, Vec<(String, [u8; 16])>>,
    /// By the way and who says it.
    talks: BTreeMap<(Way, String), Talk>,
    said: BTreeMap<Vec<u8>, siren_golden::Value>,
}

impl Tap {
    fn goes(&mut self, way: Way, frame: &[u8]) {
        let (from, sealed) = split(frame);
        let begun = self.begun.entry(way).or_default();
        let plain = if begun.len() == 2 {
            let this_side = usize::from(begun[1].0 == from);
            let [(other, theirs), (me, mine)] = [&begun[this_side], &begun[1 - this_side]];
            let talk = self.talks.entry((way, from.to_owned()));
            talk.or_insert_with(|| seal().talk((me, mine), (other, theirs)))
                .open(sealed)
        } else {
            seal().open(from, sealed)
        };
        let said = siren_golden::parse(&String::from_utf8(plain.expect("the group's word")).unwrap());
        if begun.len() < 2
            && let Some(r) = said["r"].as_str()
        {
            let r = siren_text::web::mime_base64(r).unwrap();
            begun.push((from.to_owned(), r.try_into().unwrap()));
        }
        self.said.insert(frame.to_vec(), said);
    }
}

/// Who said it, and what.
fn read(w: &World, frame: &[u8]) -> (String, siren_golden::Value) {
    (split(frame).0.to_owned(), w.tap.lock().unwrap().said[frame].clone())
}

/// The words of this kind that were said meanwhile, by whom.
fn words(w: &World, kind: &str, f: impl FnOnce()) -> Vec<(String, siren_golden::Value)> {
    *w.kept.lock().unwrap() = Some(Vec::new());
    f();
    let all = w.kept.lock().unwrap().take().unwrap();
    all.iter().map(|f| read(w, f)).filter(|(_, m)| m["k"] == kind).collect()
}

/// What is on its way arrives, until a word of this kind would be the next to.
fn arrives_until(w: &World, kind: &str) {
    let end = Instant::now() + Duration::from_secs(20);
    while Instant::now() < end {
        let next = w.frames.lock().unwrap().front().map(|f| read(w, &f.2).1["k"] == kind);
        match next {
            Some(true) => return,
            Some(false) => one_arrives(w),
            None => w.works(),
        }
    }
    panic!("never said: {kind}");
}

fn one_arrives(w: &World) {
    let next = w.frames.lock().unwrap().pop_front();
    let (to, way, frame) = next.expect("a frame on its way");
    to.upgrade().unwrap().link().received(way, frame);
}

/// Until `d` has `n` songs.
fn comes_whole(w: &World, all: &[&Arc<Device>], d: &Device, n: usize) {
    talking(w, "all of them are there", || {
        w.pass(100, all);
        d.has().0.len() == n
    });
}

/// User's spec 01-02 §10, §13: a hand-over carried 200 songs, and the others were gone from both devices.
#[test]
fn a_queue_of_a_thousand_songs_goes_over_whole() {
    let (w, a, b, _) = three();
    a.plays_songs(numbered(0..1000), 600);
    let mut log = sends(&w, &a, &b);
    comes_whole(&w, &[&a, &b], &b, 1000);
    assert_eq!(b.has(), (names(0..1000), 600));
    log.extend(b.log());
    assert!(log.iter().all(|l| !l.starts_with("say")), "{log:?}");
    sends(&w, &a, &a);
    comes_whole(&w, &[&a, &b], &a, 1000);
    assert_eq!(a.has(), (names(0..1000), 600));

    // shuffled: both orders are there, also of a song near the end, and after a song more
    let plays: Vec<usize> = (0..1000).map(|i| i * 387 % 1000).collect();
    plays_shuffled(&a, &plays, 990);
    sends(&w, &a, &b);
    comes_whole(&w, &[&a, &b], &b, 1000);
    assert_eq!(b.has(), (names(plays.iter().copied()), 990));
    assert_eq!(as_picked(&b), names(0..1000));
    b.goes_to(991);
    w.pass(1_000, &[&a, &b]);
    sends(&w, &a, &a);
    comes_whole(&w, &[&a, &b], &a, 1000);
    assert_eq!((a.has(), as_picked(&a)), ((names(plays), 991), names(0..1000)));
}

/// The same of a list of every source.
#[test]
fn a_long_list_of_every_source_goes_over_whole() {
    let (w, a, b, _) = three();
    let plays: Vec<usize> = (0..700).map(|i| i * 387 % 700).collect();
    *a.queue.lock().unwrap() = Queue::Shared {
        queue: numbered(plays.iter().copied()).iter().map(entry_of).collect(),
        index: 400,
        picked: plays.clone(),
        playlist: String::new(),
        stand_in: None,
    };
    a.store.update(|s| s.shuffle = true);
    let id = numbered([plays[400]])[0].track_id();
    a.plays(&id, "one of them", true);
    sends(&w, &a, &b);
    let has = |d: &Device| match &*d.queue.lock().unwrap() {
        Queue::Shared {
            queue, index, picked, ..
        } => (
            queue.iter().map(|e| e.title.clone()).collect::<Vec<_>>(),
            *index,
            picked.clone(),
        ),
        q => panic!("{q:?}"),
    };
    talking(&w, "all of them are there", || {
        w.pass(100, &[&a, &b]);
        has(&b).0.len() == 700
    });
    assert_eq!(has(&b), (names(plays.iter().copied()), 400, plays));
}

/// Songs the other device has not keep their places in all of it, and how many is said once.
#[test]
fn the_songs_further_away_keep_their_places_too() {
    let (w, a, b, _) = three();
    let mut queue: Vec<PhoneSong> = (1..500)
        .map(|i| file(i, &format!("song{i}"), "nobody", 200_000))
        .collect();
    queue.insert(0, ytm("abcdefghijk", "Idol", 213_000));
    b.library.lock().unwrap().push(PhoneSong {
        id: 7,
        ..queue[300].clone()
    });
    let mut log = hands_over(&w, &a, &b, queue.clone());
    comes_whole(&w, &[&a, &b], &b, 500);
    log.extend(b.log());
    let said: Vec<_> = log.iter().filter(|l| l.starts_with("say")).collect();
    assert_eq!(said, ["say Missing(498)"]);
    for (i, (was, is)) in queue.iter().zip(&rows(&b)).enumerate() {
        let id = match i {
            0 => was.track_id(),
            300 => "local:7".into(),
            n => format!("local:net.link.phonephone.{n}"),
        };
        assert_eq!((&*is.title, is.track_id()), (&*was.title, id));
    }
}

/// The song goes on as the others come: nothing starts again, and the next one is the next one.
#[test]
fn the_rest_of_a_queue_comes_while_the_song_plays() {
    let (w, a, b, _) = three();
    a.plays_songs(numbered(0..1000), 600);
    w.pump();
    a.link().hand(a.peer(&b.id));
    w.pump();
    b.until("it plays there", |b| b.store.with(|s| s.track.is_some()));
    // (the song that came does not sound yet: the others wait for it)
    assert_eq!(b.has(), (names(580..780), 20));
    b.goes_to(21);
    let was = b.store.get();
    comes_whole(&w, &[&a, &b], &b, 1000);
    w.pass(60_000, &[&a, &b]);
    assert_eq!(b.has(), (names(0..1000), 601));
    let (now, log) = (b.store.get(), b.log());
    assert_eq!((now.track, now.playback.playing), (was.track, true));
    let of = |what: &str| log.iter().filter(|l| l.starts_with(what)).count();
    assert_eq!((of("phone "), of("more ")), (1, 1), "{log:?}");
}

#[test]
fn a_giver_that_leaves_in_the_middle_leaves_what_came() {
    for back in [false, true] {
        let (w, a, b, _c) = three();
        a.plays_songs(numbered(0..1000), 600);
        w.pump();
        a.link().hand(a.peer(&b.id));
        arrives_until(&w, "q");
        one_arrives(&w);
        // (a piece came, and the next one is asked for)
        arrives_until(&w, "q");
        w.cut(&a);
        w.frames.lock().unwrap().clear();
        if back {
            w.pass(20_000, &[&b]);
            assert_eq!(b.has().0.len(), 200);
            w.mend(&a, &b);
            comes_whole(&w, &[&a, &b], &b, 1000);
            assert_eq!(b.has(), (names(0..1000), 600));
        } else {
            comes_whole(&w, &[&b], &b, 400);
            assert_eq!(b.has(), (names(580..980), 20));
            assert!(b.store.get().playback.playing);
        }
    }
}

/// Another Siren that says what the test has it say, as one of before, which knows neither how much more there is nor how to
/// ask for it.
struct Old {
    hub: Hub,
    device: Arc<Device>,
    way: Way,
}

impl Old {
    fn of(w: &Arc<World>, a: &Arc<Device>) -> Self {
        let device = w.device("oldoldold1", "Old");
        device.older.store(true, SeqCst);
        let way = w.ways.fetch_add(1, SeqCst) as Way;
        a.ways.lock().unwrap().push((way, Arc::downgrade(&device)));
        let hub = Hub::new(&device.id, Seal::new(&code::key(SECRET), &code::group(SECRET)));
        let mut old = Self { hub, device, way };
        old.hub.opened(way, old.now(w));
        a.link().opened(way);
        old.talks(w, a);
        old
    }
    fn now(&self, w: &World) -> i64 {
        START + w.ms.load(SeqCst)
    }
    /// What is on its way between the two arrives. What it heard.
    fn talks(&mut self, w: &World, a: &Arc<Device>) -> Vec<Heard> {
        let (mut heard, now) = (Vec::new(), self.now(w));
        loop {
            let all = std::mem::take(&mut *w.frames.lock().unwrap());
            let said = self.hub.out();
            if all.is_empty() && said.is_empty() {
                return heard;
            }
            for (to, way, frame) in all {
                let to = to.upgrade().unwrap();
                if to.id == self.device.id {
                    self.hub.received(way, &frame, now);
                } else {
                    to.link().received(way, frame);
                }
            }
            for o in said {
                match o {
                    Out::Frame(_, f) => a.link().received(self.way, of_before(f)),
                    Out::Heard(h) => heard.push(*h),
                    _ => {}
                }
            }
        }
    }
}

#[test]
fn an_older_receiver_gets_two_hundred_as_before() {
    let (w, a, _b, _c) = three();
    let mut old = Old::of(&w, &a);
    a.plays_songs(numbered(0..500), 250);
    old.talks(&w, &a);
    a.log();
    a.link().hand(a.peer(&old.device.id));
    let heard = old.talks(&w, &a);
    let Some(Heard::Take { session: s, hid, .. }) = heard.into_iter().find(|h| matches!(h, Heard::Take { .. })) else {
        panic!("no song came");
    };
    let titles: Vec<_> = s.songs.iter().map(|s| s.title.clone()).collect();
    assert_eq!((titles, s.index), (names(230..430), 20));
    old.hub.got(&a.id, &hid, old.now(&w));
    old.talks(&w, &a);
    assert!(a.link().is_remote());
    assert_eq!(a.log(), ["say Cut(200, 500)", "empty", "empty"]);

    // and one that gives a part of its queue says nothing of the rest: what came is what plays
    let taken = words(&w, "q", || {
        let bare = Session { whole: None, ..s };
        old.hub.take(&a.id, &bare, true, "another", false, old.now(&w));
        old.talks(&w, &a);
        a.until("it plays here", |a| a.store.with(|s| s.playback.playing));
        w.pass(30_000, &[&a]);
    });
    assert_eq!((taken, a.has()), (vec![], (names(230..430), 20)));
}

/// `a` handed songs to another Siren, whose words are the test's from here on, and is its remote.
fn by_hand(w: &Arc<World>, a: &Arc<Device>) -> (Old, Session) {
    let mut there = Old::of(w, a);
    a.plays_songs(numbered(0..10), 5);
    there.talks(w, a);
    a.link().hand(a.peer(&there.device.id));
    let heard = there.talks(w, a);
    let Some(Heard::Take { session, hid, .. }) = heard.into_iter().find(|h| matches!(h, Heard::Take { .. })) else {
        panic!("no song came");
    };
    there.hub.got(&a.id, &hid, there.now(w));
    there.talks(w, a);
    assert!(a.link().is_remote() && a.store.get().playback.playing);
    (there, session)
}

impl Old {
    /// Says what it plays, as its `rev`-th state, with the button `ack` of the other's carried out.
    fn says(&mut self, w: &World, a: &Arc<Device>, s: &Session, boot: &str, rev: i64, ack: i64) {
        let stamp = Stamp {
            boot: boot.into(),
            rev,
            ack,
        };
        let s = Session {
            at_ms: self.now(w),
            ..s.clone()
        };
        self.hub.state(&a.id, &s, &stamp, self.now(w));
        self.talks(w, a);
    }
    /// The button `a` presses arrives: what it wants, and its number.
    fn hears(&mut self, w: &World, a: &Arc<Device>, what: Far) -> (String, i64, i64) {
        a.link().far(what);
        let heard = self.talks(w, a).into_iter().find_map(|h| match h {
            Heard::Cmd { cmd, arg, n, .. } => Some((cmd, arg, n)),
            _ => None,
        });
        heard.expect("a button")
    }
}

/// What a remote shows of playing, the place, shuffle and repeat.
fn modes(a: &Device) -> (bool, i64, bool, Repeat) {
    let s = a.store.get();
    (
        s.playback.playing,
        s.playback.position_at(a.world.ms.load(SeqCst)) / 1000,
        s.shuffle,
        s.repeat,
    )
}

/// The device playing said something in the same moment, which comes after the button and is from before it: the button jumped
/// back, and forth again.
#[test]
fn a_state_on_its_way_does_not_turn_a_button_back() {
    let (w, a, _b, _c) = three();
    let (mut there, s) = by_hand(&w, &a);
    let before = Session {
        position_ms: 20_000,
        playing: true,
        ..s
    };
    there.says(&w, &a, &before, "one", 1, 0);
    assert_eq!(modes(&a), (true, 20, false, Repeat::Off));
    let (_, wants, _) = there.hears(&w, &a, Far::Toggle);
    assert_eq!(wants, 2, "⏸, whatever it does there");
    there.hears(&w, &a, Far::Seek(90_000));
    there.hears(&w, &a, Far::Shuffle);
    let (_, all, n) = there.hears(&w, &a, Far::Repeat);
    assert_eq!(all, 2);
    let pressed = (false, 90, true, Repeat::All);
    assert_eq!(modes(&a), pressed);

    // (the rest of what it says holds)
    let mut late = before.clone();
    late.songs.truncate(8);
    there.says(&w, &a, &late, "one", 2, n - 4);
    assert_eq!((modes(&a), a.store.get().up_next.len()), (pressed, 2));
    there.says(&w, &a, &late, "one", 3, n - 1);
    assert_eq!(modes(&a), pressed);
    let now = Session {
        position_ms: 91_000,
        playing: false,
        shuffle: true,
        repeat: "all".into(),
        ..before.clone()
    };
    there.says(&w, &a, &now, "one", 4, n);
    assert_eq!(modes(&a), (false, 91, true, Repeat::All));
    w.pass(HELD_MS, &[&a]);
    assert_eq!(modes(&a), (false, 91, true, Repeat::All));

    // another song there: its place is its own
    there.hears(&w, &a, Far::Seek(30_000));
    let next = Session {
        index: 6,
        position_ms: 1_000,
        ..now.clone()
    };
    there.says(&w, &a, &next, "one", 5, n);
    assert_eq!(modes(&a), (false, 1, true, Repeat::All));
}

/// It never got there, or could do nothing: what is shown is what the device playing says.
#[test]
fn a_button_that_did_nothing_is_shown_so_after_two_seconds() {
    let (w, a, _b, _c) = three();
    let (mut there, s) = by_hand(&w, &a);
    let plays = Session { playing: true, ..s };
    there.says(&w, &a, &plays, "one", 1, 0);
    let (.., n) = there.hears(&w, &a, Far::Toggle);
    there.says(&w, &a, &plays, "one", 2, n - 1);
    w.pass(HELD_MS - 1, &[&a]);
    assert!(!modes(&a).0);
    w.pass(1, &[&a]);
    assert!(modes(&a).0);

    // it is carried out and changes nothing: that is seen at once
    let (.., n) = there.hears(&w, &a, Far::Toggle);
    assert!(!modes(&a).0);
    there.says(&w, &a, &plays, "one", 3, n);
    assert!(modes(&a).0);
}

/// A device of before does not say what it did, nor which of its states one is: it is believed, as ever; and its buttons go
/// the other way, as ever.
#[test]
fn an_older_device_is_pressed_as_before() {
    let (w, a, b, _c) = three();
    let (mut there, s) = by_hand(&w, &a);
    let plays = Session {
        playing: true,
        id: String::new(),
        ..s
    };
    there.hears(&w, &a, Far::Toggle);
    for plays in [
        plays.clone(),
        Session {
            playing: false,
            ..plays
        },
    ] {
        there.says(&w, &a, &plays, "", 0, 0);
        assert_eq!(modes(&a).0, plays.playing);
    }

    // and as the remote
    b.plays_phone();
    let mut old = Old::of(&w, &b);
    old.hub.watch(&b.id, true, old.now(&w));
    for playing in [false, true] {
        old.hub.cmd(&b.id, "toggle", 0, 0, old.now(&w));
        old.hub.cmd(&b.id, "repeat", 0, 0, old.now(&w));
        old.talks(&w, &b);
        assert_eq!(b.store.get().playback.playing, playing);
    }
    assert_eq!(b.store.get().repeat, Repeat::One);
}

/// Two devices dialled each other, one of the ways went, and what was still on it came after the newer.
#[test]
fn a_state_of_a_way_already_replaced_is_dropped() {
    let (w, a, _b, _c) = three();
    let (mut there, s) = by_hand(&w, &a);
    let on = |index: usize| Session { index, ..s.clone() };
    there.says(&w, &a, &on(7), "one", 8, 0);
    there.says(&w, &a, &on(6), "one", 7, 0);
    there.says(&w, &a, &on(6), "one", 8, 0);
    assert_eq!(a.title(), "No. 7");
    there.says(&w, &a, &on(8), "one", 9, 0);
    assert_eq!(a.title(), "No. 8");
    // its app was started again, and counts anew
    there.says(&w, &a, &on(3), "two", 1, 0);
    assert_eq!(a.title(), "No. 3");
}

/// The same song begins another list there, and Spotify names no more than what comes next: the songs before it in the list
/// that was handed over were still taken for its own.
#[test]
fn a_new_play_there_is_a_new_session() {
    for anew in [false, true] {
        let (w, a, b, _) = three();
        let all = spotify_ids(0..12);
        a.plays_spotify(&all, 5, "", &all[6..]);
        sends(&w, &a, &b);
        w.pass(1_000, &[&a, &b]);
        if anew {
            b.starts.fetch_add(1, SeqCst);
        }
        let list = if anew { &all[5..] } else { &all[..] };
        b.plays_spotify(list, if anew { 0 } else { 5 }, "", &all[6..]);
        w.pass(STATE_EVERY_MS, &[&a, &b]);
        w.cut(&b);
        w.pass(QUIET_MS + 5_000, &[&a]);
        assert!(a.link().now().lost);
        a.link().far(Far::Toggle);
        w.pump();
        assert_eq!(a.asked_spotify(), (list.to_vec(), Some(if anew { 0 } else { 5 })));
    }
}

/// The name of a session is its own, wherever it goes; the order of states is each device's.
#[test]
fn a_session_handed_over_keeps_its_name() {
    let (w, a, b, c) = three();
    handed(&w, &a, &b);
    let all = [&a, &b, &c];
    let said = |w: &World| {
        let of = words(w, "state", || w.pass(STATE_EVERY_MS, &all));
        let last = &of.last().unwrap().1;
        (
            last["s"]["gen"].clone(),
            last["boot"].clone(),
            last["rev"].as_i64().unwrap(),
        )
    };
    // (the tablet counts up)
    for _ in 0..3 {
        a.link().far(Far::Next);
        w.pass(1_000, &all);
    }
    let tablet = said(&w);

    // on to the fold: the phone is the remote of a device whose count is lower, in the same session
    let take = words(&w, "take", || {
        a.link().hand(a.peer(&c.id));
        w.pump();
    });
    assert_eq!(
        take[0].1["s"]["gen"], tablet.0,
        "the phone began it, and the tablet says so"
    );
    c.until("the songs are found", |c| c.store.with(|s| s.track.is_some()));
    w.pass(1_000, &all);
    assert_eq!(a.store.get().output.id, c.id);
    let fold = said(&w);
    assert_eq!(fold.0, tablet.0);
    assert!(fold.1 != tablet.1 && fold.2 < tablet.2, "{fold:?} {tablet:?}");
    c.plays(&c.store.get().track.unwrap().id, "", false);
    w.pass(1_000, &all);
    assert!(!a.store.get().playback.playing, "what the fold says counts");

    // and a play of the fold's own user is another session
    starts_a_song(&c);
    assert_ne!(said(&w).0, tablet.0);
}

fn spotify_ids(of: std::ops::Range<usize>) -> Vec<String> {
    of.map(|i| format!("song{i}")).collect()
}

/// Spotify names the song that plays and some of those that come next. Of a list the app asked it for the app knows the others
/// too: only what Spotify named went over, so ⏮ had nothing there and the list ended 50 songs on.
#[test]
fn a_spotify_list_without_a_place_goes_over_with_the_songs_before() {
    let (w, a, b, _) = three();
    let all = spotify_ids(0..300);
    a.plays_spotify(&all, 120, "", &all[121..171]);
    assert_eq!(sends(&w, &a, &b)[0], "spotify 120/300 at 0");
    assert_eq!(b.asked_spotify(), (all.clone(), Some(120)));

    // and back, some songs on
    b.plays("spotify:song130", "Song 130", true);
    assert_eq!(sends(&w, &a, &a)[0], "spotify 130/300 at 0");
    assert_eq!(a.asked_spotify(), (all.clone(), Some(130)));

    // the liked songs, as a tap on them plays them
    let liked = "spotify:user:someone:collection";
    a.plays_spotify(&all, 299, liked, &[]);
    assert_eq!(sends(&w, &a, &b)[0], "spotify 299/300 at 0");
    assert_eq!(b.asked_spotify(), (all.clone(), Some(299)));
    assert_eq!(b.store.get().context.uri.as_deref(), Some(liked));
    sends(&w, &a, &a);

    // what was queued by hand comes next there too
    let mut next = vec!["byhand".to_owned()];
    next.extend_from_slice(&all[6..55]);
    a.plays_spotify(&all, 5, "", &next);
    sends(&w, &a, &b);
    let mut with = all.clone();
    with.insert(6, "byhand".into());
    assert_eq!(b.asked_spotify(), (with, Some(5)));
    sends(&w, &a, &a);

    // shuffled, the list goes over in its own order: the player there shuffles it
    let next = ["byhand", "song40", "song7", "song200"].map(str::to_owned);
    a.plays_spotify(&all, 20, "", &next);
    a.store.update(|s| s.shuffle = true);
    sends(&w, &a, &b);
    let mut with = all.clone();
    with.insert(21, "byhand".into());
    assert_eq!(b.asked_spotify(), (with, Some(20)));
}

/// An older Siren takes the songs that are named, around the one that plays; and no more ids go along than fit a word.
#[test]
fn a_very_long_spotify_list_is_cut_and_an_older_receiver_gets_what_it_can_read() {
    let (w, a, b, _c) = three();
    let all = spotify_ids(0..12_000);
    a.plays_spotify(&all, 6_000, "", &all[6_001..6_051]);
    assert_eq!(sends(&w, &a, &b)[0], "spotify 4000/10000 at 0");
    assert_eq!(b.asked_spotify(), (all[2_000..].to_vec(), Some(4_000)));
    assert!(a.log().contains(&"say Cut(10000, 12000)".into()));
    sends(&w, &a, &a);

    let mut old = Old::of(&w, &a);
    a.plays_spotify(&all[..500], 250, "", &all[251..301]);
    old.talks(&w, &a);
    a.log();
    let said = words(&w, "take", || {
        a.link().hand(a.peer(&old.device.id));
        let heard = old.talks(&w, &a);
        let hid = heard.iter().find_map(|h| match h {
            Heard::Take { hid, .. } => Some(hid.clone()),
            _ => None,
        });
        old.hub.got(&a.id, &hid.unwrap(), old.now(&w));
        old.talks(&w, &a);
    });
    let s = &said[0].1["s"];
    let songs = s["songs"].as_array().unwrap();
    let ids: Vec<&str> = songs.iter().map(|s| s["id"].as_str().unwrap()).collect();
    assert_eq!(ids, all[230..430]);
    assert_eq!(s["index"], 20);
    assert!(a.log().contains(&"say Cut(200, 500)".into()));
}

/// Only the list that plays: not the one the app asked for before, nor one Spotify has itself.
#[test]
fn another_spotify_list_than_the_one_playing_stays_out_of_it() {
    let (w, a, b, _) = three();
    let all = spotify_ids(0..300);
    let named = |at: usize, next: &[String]| {
        let all = [&all[at..=at], next].concat();
        (all, Some(0))
    };
    // another app started a list with the same song in it
    let other = spotify_ids(500..550);
    a.plays_spotify(&all, 120, "", &other);
    sends(&w, &a, &b);
    assert_eq!(b.asked_spotify(), named(120, &other));
    sends(&w, &a, &a);
    // a place, while the app's list was of another
    a.plays_spotify(&all, 120, "spotify:artist:someone", &all[121..171]);
    a.store
        .update(|s| s.context.uri = Some("spotify:artist:another".into()));
    sends(&w, &a, &b);
    assert_eq!(b.asked_spotify(), named(120, &all[121..171]));
    sends(&w, &a, &a);
    // a playlist is read there
    a.plays_spotify(&all, 120, "spotify:playlist:p", &all[121..171]);
    sends(&w, &a, &b);
    assert_eq!(b.asked_spotify(), named(120, &all[121..171]));
}

/// A remote that gave nothing knew the songs that come next, and a button pressed there lost those before.
#[test]
fn a_remote_knows_the_whole_queue_of_its_device() {
    let (w, a, b, _) = three();
    let plays: Vec<usize> = (0..500).map(|i| i * 387 % 500).collect();
    plays_shuffled(&b, &plays, 300);
    w.pump();
    a.link().hand(a.peer(&b.id));
    w.pump();
    assert!(a.link().is_remote());
    let asks = words(&w, "q", || {
        w.pass(5_000, &[&a, &b]);
        // (another song of it, and a pause)
        b.goes_to(301);
        w.pass(STATE_EVERY_MS, &[&a, &b]);
        b.store.update(|s| s.playback.playing = false);
        b.link().state_changed();
        w.pass(5 * STATE_EVERY_MS, &[&a, &b]);
        b.store.update(|s| s.playback.playing = true);
        b.link().state_changed();
        w.pass(STATE_EVERY_MS, &[&a, &b]);
    });
    let from: Vec<_> = asks
        .iter()
        .map(|(who, m)| (&**who, m["from"].as_i64().unwrap()))
        .collect();
    assert_eq!(from, [(&*a.id, 0), (&*a.id, 200), (&*a.id, 400)], "once");

    w.cut(&b);
    w.pass(QUIET_MS + 5_000, &[&a]);
    a.log();
    a.link().far(Far::Toggle);
    a.until("it plays here", |a| {
        a.log.lock().unwrap().iter().any(|l| l.starts_with("phone"))
    });
    comes_whole(&w, &[&a], &a, 500);
    assert_eq!((a.has(), as_picked(&a)), ((names(plays), 301), names(0..500)));
    assert!(a.store.get().shuffle);
}

/// A queue that changes there is asked for again, when it stays as it is for a while.
#[test]
fn a_remote_asks_again_for_a_queue_that_changed() {
    let (w, a, b, _) = three();
    b.plays_songs(numbered(0..300), 100);
    w.pump();
    a.link().hand(a.peer(&b.id));
    w.pass(5_000, &[&a, &b]);
    let asks = words(&w, "q", || {
        for n in 1..=4 {
            b.plays_songs(numbered((0..300).chain(1000..1000 + n)), 100);
            w.pass(1_000, &[&a, &b]);
        }
        w.pass(STATE_EVERY_MS, &[&a, &b]);
    });
    assert!((2..=4).contains(&asks.len()), "{asks:?}");
    w.cut(&b);
    w.pass(QUIET_MS + 5_000, &[&a]);
    a.log();
    a.link().far(Far::Toggle);
    a.until("it plays here", |a| !a.log.lock().unwrap().is_empty());
    comes_whole(&w, &[&a], &a, 304);
    assert_eq!(a.has(), (names((0..300).chain(1000..1004)), 100));
}

/// More than a player keeps when the app is closed does not go over: what would be gone then is said now.
#[test]
fn a_queue_too_long_is_cut_around_its_song_and_that_is_said_once() {
    let (w, a, b, _) = three();
    a.plays_songs(numbered(0..2600), 1500);
    a.log();
    sends(&w, &a, &b);
    comes_whole(&w, &[&a, &b], &b, 2000);
    w.pass(60_000, &[&a, &b]);
    assert_eq!(b.has(), (names(600..2600), 900));
    let said = |d: &Device| d.log().into_iter().filter(|l| l.starts_with("say")).collect::<Vec<_>>();
    assert_eq!((said(&a), said(&b)), (vec!["say Cut(2000, 2600)".into()], vec![]));
}

/// Handed on before all of it was there.
#[test]
fn a_queue_still_on_its_way_goes_on_whole() {
    for gone in [false, true] {
        let (w, a, b, c) = three();
        a.plays_songs(numbered(0..1000), 600);
        w.pump();
        a.link().hand(a.peer(&b.id));
        arrives_until(&w, "q");
        if gone {
            // (the one that has the rest does not come back)
            // (nor does anything on its way from or to it)
            let its: Vec<Way> = a.ways.lock().unwrap().iter().map(|(way, _)| *way).collect();
            w.cut(&a);
            w.frames.lock().unwrap().retain(|(_, way, _)| !its.contains(way));
            b.link().hand(b.peer(&c.id));
            assert!(b.link().now().busy);
            w.pass(link::REST_MS - 100, &[&b, &c]);
            assert!(!b.link().is_remote());
        } else {
            b.link().hand(b.peer(&c.id));
        }
        talking(&w, "it is there", || {
            w.pass(200, &[&b, &c]);
            b.link().is_remote()
        });
        let (n, has) = if gone {
            (200, (names(580..780), 20))
        } else {
            (1000, (names(0..1000), 600))
        };
        talking(&w, "it plays", || c.title() == "started");
        comes_whole(&w, &[&b, &c], &c, n);
        assert_eq!(c.has(), has);
        assert!(!b.link().now().busy);
    }
}

/// A long list tapped on a remote is there as a whole too.
#[test]
fn a_long_list_tapped_on_a_remote_plays_whole_there() {
    for shuffled in [false, true] {
        let (w, a, b, _) = three();
        handed(&w, &a, &b);
        w.pass(5_000, &[&a, &b]);
        b.log();
        a.link().far(Far::Phone {
            list: numbered(0..600),
            index: 450,
            key: None,
            title: None,
            shuffled,
        });
        w.pump();
        b.until("it plays there", |b| !b.log.lock().unwrap().is_empty());
        comes_whole(&w, &[&a, &b], &b, 600);
        let (songs, at) = b.has();
        // (shuffled it begins with any of them)
        assert_eq!((at, as_picked(&b)), (if shuffled { 0 } else { 450 }, names(0..600)));
        assert_eq!((songs != names(0..600), b.store.get().shuffle), (shuffled, shuffled));
    }
}

/// Its queue was on its way back to the remote, and was there just before the tap came through: the tap got lost.
#[test]
fn a_song_tapped_as_the_queue_comes_back_plays_here() {
    let (w, a, b, _) = three();
    handed(&w, &a, &b);
    sends(&w, &a, &a);
    a.log();
    assert!(!a.link().is_remote());
    a.link().far(Far::Phone {
        list: numbered(0..30),
        index: 7,
        key: None,
        title: None,
        shuffled: false,
    });
    w.pump();
    a.until("it plays here", |a| a.has() == (names(0..30), 7));
}

/// And one of Spotify's, whose songs are what stands in there for the one Spotify can't play.
#[test]
fn a_long_spotify_list_tapped_on_a_remote_is_whole_there() {
    for place in [None, Some("spotify:playlist:p"), Some("spotify:user:me:collection")] {
        let (w, a, b, _) = three();
        handed(&w, &a, &b);
        w.pass(5_000, &[&a, &b]);
        a.log();
        b.log();
        let all = spotify_ids(0..600);
        a.link().far(Far::Spotify {
            context: place.map(str::to_owned),
            uris: all.iter().map(|id| format!("spotify:track:{id}")).collect(),
            index: 450,
        });
        w.pump();
        assert!(b.log().contains(&"spotify 450/600 at 0".into()));
        assert_eq!(b.asked_spotify(), (all, Some(450)));
        assert_eq!(b.store.get().context.uri.as_deref(), place);
        assert!(a.log().iter().all(|l| !l.starts_with("say")));
    }
}

/// `a`, the remote of `b`, has lost it: the Wi-Fi of `b` went off while it played.
fn lost(w: &World, a: &Arc<Device>, b: &Arc<Device>) {
    handed(w, a, b);
    w.pass(60_000, &[a, b]);
    w.cut(b);
    w.pass(QUIET_MS + 5_000, &[a, b]);
    let now = a.link().now();
    assert!(now.lost && !a.store.get().playback.playing);
    a.link().left_seen();
    a.log();
    b.log();
}

/// What was started on `d`, or said there, since the last time.
fn sounded(d: &Device) -> Vec<String> {
    d.log().into_iter().filter(|l| l != "empty").collect()
}

#[test]
fn a_lost_device_that_comes_back_is_controlled_again_by_itself() {
    let (w, a, b, _) = three();
    lost(&w, &a, &b);
    // (it played on meanwhile, and is at the next song)
    if let Queue::Phone { index, .. } = &mut *b.queue.lock().unwrap() {
        *index = 1;
    }
    b.plays("ytm:bbcdefghijk", "群青", true);
    w.mend(&a, &b);
    w.pass(0, &[&a, &b]);
    let now = a.link().now();
    assert!(!now.lost && !now.left && a.link().is_remote());
    assert_eq!(now.remote.unwrap().id, "tabtabtab1");
    assert_eq!((&*a.title(), a.store.get().playback.playing), ("群青", true));

    // what changes there shows here, for as long as before
    b.store.update(|s| {
        s.playback.position_ms = 90_000;
        s.playback.seek_mark += 1;
    });
    b.link().state_changed();
    w.pass(250, &[&a, &b]);
    assert!(a.store.get().playback.position_ms >= 90_000);
    w.pass(3 * QUIET_MS, &[&a, &b]);
    assert!(!a.link().now().lost);

    // and the buttons go there
    a.link().far(Far::Toggle);
    w.pump();
    assert_eq!(b.log(), ["Toggle"]);
    assert!(sounded(&a).is_empty(), "nothing plays here, and nothing is said");
}

/// Only the tablet took the phone for gone, which shows it paused and looks less often: the way comes back before the phone
/// saw anything.
#[test]
fn a_remote_that_only_the_other_device_lost_goes_on_hearing_it() {
    let (w, a, b, _) = three();
    handed(&w, &a, &b);
    a.link().far(Far::Toggle);
    w.pump();
    w.pass(1_000, &[&a, &b]);
    assert!(!a.store.get().playback.playing);
    let way = b.way_of(&a);
    w.cut(&b);
    b.link().closed(way);
    w.mend(&a, &b);
    assert!(a.link().is_remote() && !a.link().now().lost);

    b.store.update(|s| s.playback.playing = true);
    b.link().state_changed();
    w.pass(250, &[&a, &b]);
    assert!(a.store.get().playback.playing, "▶ pressed there shows here");
    assert!(sounded(&a).is_empty());
}

#[test]
fn a_device_back_with_no_song_stays_lost_and_play_goes_on_here() {
    let (w, a, b, _) = three();
    lost(&w, &a, &b);
    *b.queue.lock().unwrap() = Queue::Spotify;
    b.store.update(|s| {
        s.track = None;
        s.playback.playing = false;
    });
    b.link().state_changed();
    w.mend(&a, &b);
    w.pass(5_000, &[&a, &b]);
    assert!(a.link().now().peers.iter().any(|p| p.id == "tabtabtab1"));
    assert!(a.link().now().lost && a.link().is_remote());
    assert_eq!(a.title(), "Idol");

    a.link().far(Far::Toggle);
    assert!(!a.link().is_remote());
    a.until("it plays here", |a| !a.log.lock().unwrap().is_empty());
    assert_eq!(a.log(), ["phone 0/2 None"]);
    // (a song started there later is its user's own)
    b.plays_phone();
    w.pump();
    assert!(b.log().is_empty());
}

/// The song was gone on with on the phone, and the tablet, which played on out of reach, is back.
#[test]
fn after_going_on_here_the_device_that_comes_back_is_told_to_stop() {
    let went_on = |there: &dyn Fn(&Device), here: &dyn Fn(&Device)| {
        let (w, a, b, c) = three();
        let ways = [b.way_of(&a), b.way_of(&c)];
        lost(&w, &a, &b);
        // (it knows itself that it is alone)
        ways.into_iter().for_each(|way| b.link().closed(way));
        a.link().far(Far::Toggle);
        a.until("it plays here", |a| !a.log.lock().unwrap().is_empty());
        // (what began here longer ago than a minute is not followed by what sounds there)
        w.pass(61_000, &[&a, &b]);
        there(&b);
        here(&a);
        b.log();
        w.mend(&a, &b);
        (w, a, b, c)
    };
    let (w, a, b, c) = went_on(&|_| {}, &|_| {});
    assert_eq!(b.log(), ["Toggle"]);
    assert!(!b.store.get().playback.playing && a.store.get().playback.playing);
    assert!(!a.link().is_remote() && !b.link().is_remote());
    // once: its user starts it again, and another device says something new of itself
    b.link().far(Far::Toggle);
    b.plays("ytm:abcdefghijk", "Idol", true);
    c.plays("ytm:abcdefghijk", "Idol", true);
    w.pass(60_000, &[&a, &b]);
    assert!(b.log().is_empty() && b.store.get().playback.playing);

    // paused there, or at another song; or nothing plays here any more
    let pause = |d: &Device| {
        d.store.update(|s| s.playback.playing = false);
        d.link().state_changed();
    };
    let other = |d: &Device| d.plays("ytm:zzzdefghijk", "Lemon", true);
    for (there, here) in [
        (&pause as &dyn Fn(&Device), &(|_: &Device| {}) as &dyn Fn(&Device)),
        (&other, &|_| {}),
        (&|_| {}, &pause),
    ] {
        let (w, a, b, _) = went_on(there, here);
        w.pass(1_000, &[&a, &b]);
        assert!(b.log().is_empty());
        // (nor later, when its user goes on with it there)
        b.plays("ytm:abcdefghijk", "Idol", true);
        a.plays("ytm:abcdefghijk", "Idol", true);
        w.pass(1_000, &[&a, &b]);
        assert!(b.log().is_empty());
    }
    // what is shown there plays on a speaker of Spotify's, which ▶ here may have moved it to
    let (_, _, b, _) = went_on(&|b| b.store.update(|s| s.output.kind = OutputKind::Connect), &|_| {});
    assert!(b.log().is_empty() && b.store.get().playback.playing);
}

#[test]
fn what_was_gone_on_with_here_and_handed_on_stops_nothing() {
    let (w, a, b, c) = three();
    lost(&w, &a, &b);
    a.link().far(Far::Toggle);
    a.until("it plays here", |a| !a.log.lock().unwrap().is_empty());
    a.link().hand(a.peer("foldfold01"));
    w.pump();
    c.until("the songs are found", |c| c.store.with(|s| s.track.is_some()));
    w.pump();
    b.log();
    w.mend(&a, &b);
    w.pass(1_000, &[&a, &b, &c]);
    assert!(b.log().is_empty());
    assert_eq!(a.link().now().remote.unwrap().id, "foldfold01");
}

#[test]
fn an_ended_remote_is_not_taken_up_again() {
    let (w, a, b, _) = three();
    lost(&w, &a, &b);
    a.link().end_remote(true);
    w.mend(&a, &b);
    w.pass(5_000, &[&a, &b]);
    assert!(!a.link().is_remote() && !a.link().now().lost);
    assert!(sounded(&a).is_empty() && b.log().is_empty());
}

// ---- a remote whose app was closed

const HOUR_MS: i64 = 3_600_000;

/// The app of `d` was closed, and is opened again: another process, with what the app had kept. No device is in its reach yet.
fn opened_again(w: &Arc<World>, d: Arc<Device>) -> Arc<Device> {
    w.cut(&d);
    let (id, name) = (d.id.clone(), d.name.clone());
    drop(d);
    w.device(&id, &name)
}

/// Its user starts a song here.
fn starts_a_song(d: &Device) {
    d.starts.fetch_add(1, SeqCst);
    d.plays("ytm:ccccccccccc", "here", true);
}

#[test]
fn a_remote_whose_app_was_closed_is_the_remote_again() {
    let (w, a, b, _c) = three();
    handed(&w, &a, &b);
    w.pass(HOUR_MS, &[&a, &b]);
    let a = opened_again(&w, a);
    w.pass(11 * HOUR_MS, &[&b]);
    assert!(!a.link().is_remote(), "the other device is not in reach yet");
    b.log();
    w.wire(&a, &b);
    w.pass(1_000, &[&a, &b]);
    let now = a.link().now();
    assert!(a.link().is_remote() && !now.lost && !now.left);
    assert_eq!(a.store.get().output.name, "탭 S10+");
    assert_eq!(a.title(), "Idol");
    assert!(says(&a).is_empty(), "without a word");
    assert!(
        b.store.get().playback.playing && b.log().is_empty(),
        "nothing starts or stops there"
    );

    a.link().far(Far::Toggle);
    w.pump();
    assert_eq!(b.log(), ["Toggle"]);
}

#[test]
fn a_remote_that_was_ended_is_not_the_remote_after_the_app_was_closed() {
    type End = fn(&World, &Arc<Device>, &Arc<Device>, &Arc<Device>);
    let ends: [(&str, &str, End); 4] = [
        ("ended by hand", "", |w, a, _, _| {
            a.link().end_remote(true);
            w.pump();
        }),
        ("the queue came back here", "", |w, a, b, _| {
            a.link().give_back();
            w.pump();
            a.until("it plays here", |a| {
                !a.link().is_remote() && a.store.get().playback.playing
            });
            w.pass(1_000, &[a, b]);
        }),
        ("another device was picked", "foldfold01", |w, a, _, c| {
            a.link().hand(a.peer(&c.id));
            w.pump();
            c.until("the songs are found", |c| c.store.with(|s| s.track.is_some()));
            w.pass(1_000, &[a, c]);
        }),
        ("the song goes on here", "", |w, a, b, _| {
            w.cut(b);
            w.pass(QUIET_MS + 60_000, &[a]);
            assert!(a.link().now().lost);
            a.link().give_back();
            a.until("it plays here", |a| a.store.get().playback.playing);
        }),
    ];
    for (what, then, end) in ends {
        let (w, a, b, c) = three();
        handed(&w, &a, &b);
        w.pass(60_000, &[&a, &b, &c]);
        end(&w, &a, &b, &c);
        let a = opened_again(&w, a);
        // (silent: what sounds there is followed, whatever was before)
        b.plays("ytm:bbcdefghijk", "群青", false);
        for d in [&b, &c] {
            w.wire(&a, d);
        }
        w.pass(5_000, &[&a, &b, &c]);
        let of = a.store.with(|s| s.output.remote().then(|| s.output.id.clone()));
        assert_eq!(of.unwrap_or_default(), then, "{what}");
    }
}

#[test]
fn a_song_started_here_first_keeps_this_device_from_being_the_remote() {
    for later in [false, true] {
        let (w, a, b, _c) = three();
        handed(&w, &a, &b);
        w.pass(60_000, &[&a, &b]);
        let mut a = opened_again(&w, a);
        starts_a_song(&a);
        // (paused again before the other device comes into reach, or the app closed once more)
        a.plays("ytm:ccccccccccc", "here", false);
        if later {
            a = opened_again(&w, a);
        }
        a.log();
        b.store.update(|s| s.playback.playing = false);
        b.link().state_changed();
        w.wire(&a, &b);
        w.pass(5_000, &[&a, &b]);
        assert!(!a.link().is_remote());
        assert!(a.log().is_empty(), "its song stays");
    }
}

#[test]
fn a_device_picked_first_keeps_this_one_from_being_the_remote_of_another() {
    let (w, a, b, c) = three();
    handed(&w, &a, &b);
    w.pass(60_000, &[&a, &b, &c]);
    let a = opened_again(&w, a);
    // (its own queue of before stands there, paused, and goes to the fold)
    let queue = Arc::new(vec![Arc::new(ytm("abcdefghijk", "Idol", 213_000))]);
    *a.queue.lock().unwrap() = Queue::Phone {
        queue,
        index: 0,
        picked: Arc::default(),
        radio: false,
    };
    a.plays("ytm:abcdefghijk", "Idol", false);
    w.wire(&a, &c);
    a.link().hand(a.peer(&c.id));
    w.pump();
    w.wire(&a, &b);
    assert_ne!(a.store.get().output.id, b.id);
    c.until("the songs are found", |c| c.store.with(|s| s.track.is_some()));
    w.pass(5_000, &[&a, &b, &c]);
    assert_eq!(a.store.get().output.id, c.id);
}

#[test]
fn a_remote_of_long_ago_or_with_its_app_not_on_the_screen_is_no_remote() {
    let (w, a, b, _c) = three();
    handed(&w, &a, &b);
    w.pass(60_000, &[&a, &b]);
    let a = opened_again(&w, a);
    a.on_screen.store(false, SeqCst);
    w.wire(&a, &b);
    w.pass(5_000, &[&a, &b]);
    assert!(!a.link().is_remote(), "a widget or the watch woke the app");
    a.on_screen.store(true, SeqCst);
    a.link().start();
    w.pass(1_000, &[&a, &b]);
    assert!(a.link().is_remote(), "its user opened it");

    let a = opened_again(&w, a);
    w.pass(12 * HOUR_MS, &[&b]);
    b.store.update(|s| s.playback.playing = false);
    b.link().state_changed();
    w.wire(&a, &b);
    w.pass(5_000, &[&a, &b]);
    assert!(!a.link().is_remote());
}

#[test]
fn what_plays_on_yet_another_device_is_not_put_away_for_the_remote() {
    for (on, is) in [("tv", false), ("tabspotify", true)] {
        let (w, a, b, _c) = three();
        handed(&w, &a, &b);
        w.pass(60_000, &[&a, &b]);
        let a = opened_again(&w, a);
        *b.spotify_id.lock().unwrap() = "tabspotify".into();
        b.link().state_changed();
        // (Spotify says what plays before the other device is in reach)
        a.store.update(|s| {
            s.output = Output {
                id: on.into(),
                name: "거실".into(),
                kind: OutputKind::Connect,
                form: "Speaker".into(),
            }
        });
        a.plays("spotify:1", "Lemon", true);
        w.wire(&a, &b);
        w.pass(5_000, &[&a, &b]);
        assert_eq!(a.link().is_remote(), is, "{on}");
    }
}

/// The tablet's clock is 40 s ahead of the phone's, or behind: too little for the two not to hear each other.
const SKEWS: [i64; 2] = [40_000, -40_000];

// ---- a hand-over that ends on one side only

/// Songs of its own that only `d` has: no other device finds them anywhere.
fn has_its_own(d: &Device) {
    let songs: Vec<_> = (1..=3)
        .map(|i| file(i, &format!("song{i}"), "nobody", 200_000))
        .collect();
    d.library.lock().unwrap().clone_from(&songs);
    *d.queue.lock().unwrap() = Queue::Phone {
        queue: Arc::new(songs.into_iter().map(Arc::new).collect()),
        index: 1,
        picked: Arc::default(),
        radio: false,
    };
    d.plays("local:2", "song2", true);
}

fn says(d: &Device) -> Vec<String> {
    d.log().into_iter().filter(|l| l.starts_with("say")).collect()
}

/// Waits until the other device has looked for the songs, whatever comes of it.
fn looked(w: &World, d: &Arc<Device>, log: &str) {
    d.until(log, |d| d.log.lock().unwrap().iter().any(|l| l.starts_with(log)));
    w.pump();
}

#[test]
fn a_receiver_that_can_not_play_gives_the_song_back() {
    let (w, a, b, _) = three();
    has_its_own(&a);
    w.pass(60_000, &[&a, &b]);
    a.link().hand(a.peer(&b.id));
    w.pump();
    looked(&w, &b, "say NothingPlayable");
    assert_eq!(says(&b), ["say NothingPlayable"]);
    assert!(!a.link().is_remote());
    looked(&w, &a, "phone");
    w.pass(0, &[&a, &b]);
    assert_eq!(
        a.log(),
        [
            "empty",
            "empty",
            "say CameBack(\"탭 S10+\")",
            "phone 1/3 None",
            "Seek(60000)"
        ]
    );
    w.pass(NO_WORD_MS, &[&a, &b]);
    assert!(a.store.get().playback.playing && !b.store.get().playback.playing);
    // (and it has no say in what plays there)
    a.link().state_changed();
    assert!(says(&a).is_empty() && b.log().is_empty());
}

/// It followed the song there, and comes when that is gone back already.
#[test]
fn a_remote_that_comes_too_late_follows_the_song_back() {
    let (w, a, b, c) = three();
    has_its_own(&a);
    w.pump();
    a.link().hand(a.peer(&b.id));
    w.pump();
    looked(&w, &b, "say NothingPlayable");
    looked(&w, &a, "phone");
    c.link().attach(c.peer(&b.id));
    w.pump();
    assert_eq!(c.link().now().remote.map(|p| p.id), Some(a.id.clone()));
    // (whoever picks that device later means it)
    w.pass(11_000, &[&a, &b, &c]);
    c.link().attach(c.peer(&b.id));
    w.pump();
    assert_eq!(c.link().now().remote.map(|p| p.id), Some(b.id.clone()));
}

#[test]
fn a_song_that_came_back_is_paused_if_it_was_paused_meanwhile() {
    let (w, a, b, _) = three();
    has_its_own(&a);
    w.pump();
    let held = b.searching.lock().unwrap();
    a.link().hand(a.peer(&b.id));
    w.pump();
    assert!(a.link().is_remote());
    a.link().far(Far::Toggle);
    w.pump();
    drop(held);
    // (the press found nothing to pause there)
    b.store.update(|s| s.playback.playing = false);
    looked(&w, &b, "say NothingPlayable");
    looked(&w, &a, "phone");
    w.pass(0, &[&a, &b]);
    assert!(!a.store.get().playback.playing);
}

/// Spotify is signed out there: the play goes out, the player shows the song, and nothing sounds.
#[test]
fn a_spotify_song_that_never_starts_there_comes_back() {
    let hand = || {
        let (w, a, b, _) = three();
        a.spotify_says.store(true, SeqCst);
        a.plays("spotify:a", "Song a", true);
        w.pump();
        a.link().hand(a.peer(&b.id));
        w.pump();
        assert_eq!(b.log(), ["spotify 0/1 at 0"]);
        assert!(a.link().is_remote());
        w.pass(START_MS - 1_000, &[&a, &b]);
        (w, a, b)
    };
    let (w, a, b) = hand();
    w.pass(1_000, &[&a, &b]);
    assert!(!a.link().is_remote());
    let log = a.log();
    assert_eq!(log[..2], ["empty", "empty"]);
    assert!(log.contains(&"say CameBack(\"탭 S10+\")".into()) && log.contains(&"spotify 0/1 at 0".into()));
    assert!(b.log().contains(&"empty".into()), "nor does it start there later");

    // it began at the last moment; was paused there before it began; or another song was started there
    let begins = |d: &Device| d.spotify_says.store(true, SeqCst);
    let pauses = |d: &Device| {
        d.pauses.fetch_add(1, SeqCst);
        d.store.update(|s| s.playback.playing = false);
    };
    let starts = |d: &Device| {
        d.starts.fetch_add(1, SeqCst);
        d.plays("spotify:b", "Song b", true);
    };
    for there in [&begins as &dyn Fn(&Device), &pauses, &starts] {
        let (w, a, b) = hand();
        there(&b);
        b.link().state_changed();
        w.pass(1_000 + NO_WORD_MS, &[&a, &b]);
        assert!(a.link().is_remote());
        assert!(says(&a).is_empty() && !b.log().contains(&"empty".into()));
    }
}

#[test]
fn a_device_that_says_nothing_and_has_no_song_has_not_started_it() {
    let (w, a, b, _) = three();
    has_its_own(&a);
    w.pump();
    let held = b.searching.lock().unwrap();
    a.link().hand(a.peer(&b.id));
    w.pump();
    w.pass(NO_WORD_MS - 1, &[&a]);
    assert!(a.link().is_remote() && says(&a).is_empty());
    w.pass(1, &[&a]);
    assert!(!a.link().is_remote());
    assert_eq!(says(&a), ["say CameBack(\"탭 S10+\")"]);
    drop(held);
}

/// The one asked by its remote to hand the song on gets it back, and the remote with it.
#[test]
fn a_third_remote_follows_the_song_back() {
    let (w, a, b, c) = three();
    has_its_own(&a);
    w.pump();
    c.link().attach(c.peer(&a.id));
    w.pump();
    w.pass(0, &[&a, &b, &c]);
    assert_eq!(c.title(), "song2");
    c.link().hand(c.peer(&b.id));
    w.pump();
    looked(&w, &b, "say NothingPlayable");
    looked(&w, &a, "phone");
    w.pass(MOVE_MS, &[&a, &b, &c]);
    assert_eq!(c.link().now().remote.map(|p| p.id), Some(a.id.clone()));
    assert!(a.store.get().playback.playing && !a.link().is_remote());
    assert!(says(&c).is_empty(), "it is as it was");
    c.link().far(Far::Toggle);
    w.pump();
    assert!(!a.store.get().playback.playing, "and its buttons go there again");
}

/// What a remote asks back and can't play itself stays where it is.
#[test]
fn a_song_taken_back_that_can_not_play_here_goes_on_there() {
    let (w, a, b, _) = three();
    has_its_own(&b);
    w.pump();
    a.link().attach(a.peer(&b.id));
    w.pump();
    a.log();
    a.link().give_back();
    w.pump();
    looked(&w, &a, "say NothingPlayable");
    looked(&w, &b, "phone");
    w.pass(MOVE_MS, &[&a, &b]);
    assert!(a.link().is_remote() && !a.link().now().lost);
    assert!(b.store.get().playback.playing && a.store.get().playback.playing);
    assert_eq!(says(&a), ["say NothingPlayable"]);
    assert_eq!(says(&b), ["say CameBack(\"S20\")"]);
    a.link().far(Far::Toggle);
    w.pump();
    assert!(!b.store.get().playback.playing);
}

#[test]
fn a_song_picked_on_the_remote_that_can_not_play_there_is_said_on_the_remote() {
    let (w, a, b, _) = three();
    handed(&w, &a, &b);
    a.log();
    b.log();
    let pick = || {
        a.link().far(Far::Phone {
            list: vec![file(4, "song4", "nobody", 200_000)],
            index: 0,
            key: None,
            title: None,
            shuffled: false,
        })
    };
    pick();
    w.pump();
    looked(&w, &b, "say NothingPlayable");
    assert_eq!(a.log(), ["say NotThere(\"탭 S10+\")"]);
    assert!(a.link().is_remote() && a.store.get().playback.playing);
    // (01-02: YouTube Music is not asked for a file's song any more)
    assert_eq!(b.log(), ["say NothingPlayable"]);
    assert!(b.store.with(|s| s.is_on("ytm:abcdefghijk") && s.playback.playing));
    // it goes on as the remote it was
    b.store.update(|s| s.playback.playing = false);
    b.link().state_changed();
    w.pass(250, &[&a, &b]);
    assert!(!a.store.get().playback.playing);

    // and one that never gets there
    w.cut(&b);
    pick();
    w.pass(GOT_MS, &[&a]);
    assert_eq!(a.log(), ["say NotThere(\"탭 S10+\")"]);
}

/// `a` hands its song to `b`, which gets it and plays it, and its answer is lost with the way.
fn unanswered(w: &World, a: &Arc<Device>, b: &Arc<Device>) {
    a.plays_phone();
    w.pump();
    a.link().hand(a.peer(&b.id));
    w.only(b);
    w.cut(b);
    b.until("the songs are found", |b| b.store.with(|s| s.track.is_some()));
    b.store.update(|s| {
        if let Some(t) = &mut s.track {
            t.title = "Idol".into();
        }
    });
    b.link().state_changed();
    w.pass(GOT_MS, &[a, b]);
    assert_eq!(a.log(), ["say HandFailed(\"탭 S10+\")"]);
    assert!(a.store.get().playback.playing && b.store.get().playback.playing);
    b.log();
}

#[test]
fn a_take_that_arrived_without_its_answer_is_finished_when_the_device_is_back() {
    let (w, a, b, _) = three();
    unanswered(&w, &a, &b);
    w.pass(20_000, &[&a, &b]);
    w.mend(&a, &b);
    assert_eq!(a.link().now().remote.map(|p| p.id), Some(b.id.clone()));
    assert_eq!(a.log(), ["empty", "empty"], "stopped, and nothing more is said");
    assert!(b.log().is_empty() && b.store.get().playback.playing);

    // ⏭ here, a pause here, another song there, or too late: the hand-over is not finished any more. What sounds here still
    // gives way to what began over there a moment ago, as to any other playback; else both stay as they are
    let other = |d: &Device| d.plays("ytm:bbcdefghijk", "群青", true);
    let pause = |d: &Device| d.store.update(|s| s.playback.playing = false);
    let none = |_: &Device| {};
    type Does<'a> = &'a dyn Fn(&Device);
    for (here, there, after, follows) in [
        (&other as Does, &none as Does, 20_000, true),
        (&pause, &none, 20_000, false),
        (&none, &other, 20_000, true),
        (&none, &none, UNSURE_MS, false),
    ] {
        let (w, a, b, _) = three();
        let ways = [(&a, a.way_of(&b)), (&b, b.way_of(&a))];
        unanswered(&w, &a, &b);
        here(&a);
        there(&b);
        b.link().state_changed();
        w.pass(after, &[&a, &b]);
        for (d, way) in ways {
            d.link().closed(way);
        }
        w.mend(&a, &b);
        w.pass(1_000, &[&a, &b]);
        assert_eq!(a.link().is_remote(), follows);
        assert!(b.log().is_empty() && b.store.get().playback.playing);
        assert!(says(&a).is_empty() && (follows || a.log().is_empty()));
    }
}

#[test]
fn a_take_that_never_arrived_changes_nothing_later() {
    let (w, a, b, _) = three();
    a.plays_phone();
    w.pump();
    w.cut(&b);
    a.link().hand(a.peer(&b.id));
    w.pass(GOT_MS, &[&a, &b]);
    assert_eq!(a.log(), ["say HandFailed(\"탭 S10+\")"]);
    w.mend(&a, &b);
    w.pass(10_000, &[&a, &b]);
    assert!(a.store.get().playback.playing && !a.link().is_remote());
    assert!(a.log().is_empty() && b.log().is_empty());
}

#[test]
fn two_hand_overs_that_cross_change_nothing() {
    let (w, a, b, _) = three();
    a.plays_phone();
    b.plays("spotify:b", "Song b", true);
    w.pump();
    a.link().hand(a.peer(&b.id));
    b.link().hand(b.peer(&a.id));
    w.pump();
    w.pass(GOT_MS, &[&a, &b]);
    assert_eq!(a.log(), ["say HandFailed(\"탭 S10+\")"]);
    assert_eq!(says(&b), ["say HandFailed(\"S20\")"]);
    assert!(!a.link().is_remote() && !b.link().is_remote());
    assert!(a.store.with(|s| s.is_on("ytm:abcdefghijk") && s.playback.playing));
    assert!(b.store.with(|s| s.is_on("spotify:b") && s.playback.playing));
    // one at a time it goes
    handed(&w, &a, &b);
}

#[test]
fn handing_back_that_gets_no_song_is_said() {
    let (w, a, b, _) = three();
    a.link().attach(a.peer(&b.id));
    w.pump();
    a.log();
    a.link().give_back();
    w.pass(MOVE_MS - 1, &[&a, &b]);
    assert!(a.log().is_empty());
    w.pass(1, &[&a, &b]);
    assert_eq!(
        a.log(),
        ["say HandFailed(\"S20\")"],
        "it is this device where nothing started"
    );
    assert!(a.link().is_remote() && !a.link().now().lost);
    // what is started there later shows here as before
    b.plays_phone();
    w.pass(250, &[&a, &b]);
    assert_eq!(a.title(), "Idol");
}

/// Another song was started here while the other device still looked for the one it was given.
#[test]
fn a_song_not_wanted_any_more_does_not_start_over_there() {
    let (w, a, b, _) = three();
    *a.queue.lock().unwrap() = Queue::Phone {
        queue: Arc::new(vec![Arc::new(file(2, "song2", "YOASOBI", 200_000))]),
        index: 0,
        picked: Arc::default(),
        radio: false,
    };
    a.plays("local:2", "song2", true);
    w.pump();
    let held = b.searching.lock().unwrap();
    a.link().hand(a.peer(&b.id));
    a.starts.fetch_add(1, SeqCst);
    a.plays("ytm:bbcdefghijk", "群青", true);
    w.pump();
    assert!(!a.link().is_remote() && a.store.get().playback.playing);
    drop(held);
    b.until("it asked", |b| b.awake.load(SeqCst));
    b.link().work();
    w.pass(NO_WORD_MS, &[&a, &b]);
    assert!(b.log().is_empty(), "nothing starts there");
    assert!(a.log().is_empty() && a.store.get().playback.playing);
}

#[test]
fn a_song_handed_over_between_clocks_40_s_apart_starts_at_its_place() {
    for skew in SKEWS {
        let (w, a, b, _) = three();
        b.skew.store(skew, SeqCst);
        a.plays_phone();
        w.pass(30_000, &[&a, &b]);
        a.link().hand(a.peer(&b.id));
        w.pump();
        b.until("the songs are found", |b| b.store.with(|s| s.track.is_some()));
        w.pass(0, &[&a, &b]);
        let log = b.log();
        let ms = log
            .iter()
            .find_map(|l| l.strip_prefix("Seek(")?.strip_suffix(')')?.parse::<i64>().ok());
        assert!((28_500..=31_500).contains(&ms.unwrap_or(0)), "{skew}: {log:?}");
    }
}

#[test]
fn a_remote_shows_the_place_by_its_own_clock() {
    for skew in SKEWS {
        let (w, a, b, _) = three();
        b.skew.store(skew, SeqCst);
        handed(&w, &a, &b);
        // (a state came a few seconds ago)
        w.pass(37_000, &[&a, &b]);
        let clock = w.ms.load(SeqCst);
        let [here, there] = [&a, &b].map(|d| d.store.with(|s| s.playback.position_at(clock)));
        assert!(
            (there - here).abs() <= 1_500 && there >= 30_000,
            "{skew}: {here}, there {there}"
        );
    }
}

/// User's spec 01-02 §9.2: what the settings page says of a device that is not in reach.
#[test]
fn a_device_that_went_is_looked_for_and_then_not_to_be_found() {
    let w = Arc::<World>::default();
    let (a, b) = (w.device("phonephone", "S20"), w.device("tabtabtab1", "탭 S10+"));
    let says = |a: &Device| {
        let now = a.link().now();
        (now.coming, now.looked)
    };
    w.wire(&a, &b);
    assert_eq!(says(&a), (vec![], false));
    w.pass(LOOK_MS, &[&a, &b]);
    assert_eq!(says(&a), (vec![], true), "it has looked, and that one is there");

    a.link().closed(a.way_of(&b));
    w.cut(&b);
    assert_eq!(
        says(&a),
        (vec![b.id.clone()], true),
        "it may be there again in a moment"
    );
    w.pass(LOOK_MS - 1, &[&a]);
    assert_eq!(says(&a).0, std::slice::from_ref(&b.id));
    w.pass(1, &[&a]);
    assert_eq!(says(&a), (vec![], true));
    w.mend(&a, &b);
    assert_eq!(a.peer(&b.id).name, "탭 S10+");
    assert!(a.link().now().coming.is_empty() && a.link().now().wifi);
}

#[test]
fn a_device_whose_clock_is_two_minutes_off_is_named_as_the_problem() {
    let w = Arc::<World>::default();
    let (a, b) = (w.device("phonephone", "S20"), w.device("tabtabtab1", "탭 S10+"));
    // (one of before; the others' clocks don't matter)
    b.older.store(true, SeqCst);
    b.skew.store(120_000, SeqCst);
    w.wire(&a, &b);
    assert!(a.link().now().peers.is_empty() && b.link().now().peers.is_empty());
    assert_eq!(a.link().now().problem, "clock: 120 s");
    assert_eq!(a.link().now().other_time, ["tabtabtab1"]);
    assert_eq!(b.link().now().problem, "clock: -120 s");

    // put right: the next way is as any other, and nothing is wrong any more
    b.skew.store(0, SeqCst);
    w.cut(&b);
    w.mend(&a, &b);
    assert_eq!(a.peer("tabtabtab1").name, "탭 S10+");
    assert_eq!([a.link().now().problem, b.link().now().problem], ["", ""]);
    assert!(a.link().now().other_time.is_empty());
}

/// User's spec 01-02 §8.4: no clock decides whether two devices can talk.
#[test]
fn two_devices_a_day_apart_in_their_clocks_talk() {
    for skew in [86_400_000, -86_400_000] {
        let w = Arc::<World>::default();
        let (a, b) = (w.device("phonephone", "S20"), w.device("tabtabtab1", "탭 S10+"));
        b.skew.store(skew, SeqCst);
        w.wire(&a, &b);
        for (d, other) in [(&a, &b), (&b, &a)] {
            let now = d.link().now();
            assert_eq!(
                (d.peer(&other.id).name, &*now.problem, now.other_time),
                (other.name.clone(), "", vec![])
            );
        }
        handed(&w, &a, &b);
        w.pass(37_000, &[&a, &b]);
        let clock = w.ms.load(SeqCst);
        let [here, there] = [&a, &b].map(|d| d.store.with(|s| s.playback.position_at(clock)));
        assert!(
            (there - here).abs() <= 1_500 && there >= 30_000,
            "{skew}: {here}, {there}"
        );
        // and a button there
        a.link().far(Far::Toggle);
        w.pump();
        assert!(!b.store.get().playback.playing);
    }
}

/// What `a` said to `b`, recorded on the Wi-Fi from the first word on, is said to `c` by somebody else.
fn said_again(w: &Arc<World>, a: &Arc<Device>, b: &Arc<Device>, c: &Arc<Device>) {
    let of_a = |f: &Vec<u8>| split(f).0 == a.id;
    *w.kept.lock().unwrap() = Some(Vec::new());
    w.wire(a, b);
    a.plays("abcdefghijk", "Idol", true);
    a.link().hand(a.peer(&b.id));
    w.pump();
    let all = w.kept.lock().unwrap().take().unwrap();
    // (`c` has a way of its own, to nobody it knows)
    c.allowed.store(true, SeqCst);
    *c.secret.lock().unwrap() = None;
    c.link().carry(Arc::new(Of(Arc::downgrade(c))), SECRET.to_vec());
    let way = w.ways.fetch_add(1, SeqCst) as Way;
    c.link().opened(way);
    for f in all.into_iter().filter(of_a) {
        c.link().received(way, f);
    }
    w.works();
}

/// The same: a recorded word is good for the connection it was said on and for no other, and who sends it again is not taken
/// for the device that said it.
#[test]
fn a_word_of_another_connection_is_not_taken() {
    let w = Arc::<World>::default();
    let [a, b, c] = [
        ("phonephone", "S20"),
        ("tabtabtab1", "탭 S10+"),
        ("foldfold12", "Z Fold6"),
    ]
    .map(|(i, n)| w.device(i, n));
    said_again(&w, &a, &b, &c);
    assert!(c.link().now().peers.is_empty() && c.log().is_empty());

    // nor by the one it was said to, which goes on with the device itself
    let button = words_of(&w, || a.link().far(Far::Toggle));
    w.pump();
    let playing = || b.store.get().playback.playing;
    let before = playing();
    b.link().received(a.way_of(&b), button.clone());
    assert_eq!(playing(), before, "nor twice on its own");
    let mut changed = button.clone();
    *changed.last_mut().unwrap() ^= 1;
    b.link().received(a.way_of(&b), changed);
    a.link().far(Far::Toggle);
    w.pump();
    assert_ne!(playing(), before, "and what comes in between breaks nothing");
}

/// The same with a Siren that gives its connections no keys of their own: its clock counts, and a word of it is good for a
/// minute (docs/LINK_SECURITY.md).
#[test]
fn an_older_siren_is_heard_by_the_clock_as_before() {
    for (skew, heard) in [
        (0, true),
        (40_000, true),
        (-40_000, true),
        (61_000, false),
        (-61_000, false),
    ] {
        let w = Arc::<World>::default();
        let (a, b) = (w.device("phonephone", "S20"), w.device("tabtabtab1", "탭 S10+"));
        b.older.store(true, SeqCst);
        b.skew.store(skew, SeqCst);
        w.wire(&a, &b);
        assert_eq!([&a, &b].map(|d| d.link().now().peers.len() == 1), [heard; 2], "{skew}");
        if heard {
            handed(&w, &a, &b);
            let button = words_of(&w, || a.link().far(Far::Toggle));
            w.pump();
            let now = b.store.get().playback.playing;
            b.link().received(a.way_of(&b), button);
            assert_eq!(b.store.get().playback.playing, now, "not twice");
        }
    }
    // what is not so with the keys of each connection: for that minute a third device takes a recorded word
    let w = Arc::<World>::default();
    let [a, b, c] = [
        ("phonephone", "S20"),
        ("tabtabtab1", "탭 S10+"),
        ("foldfold12", "Z Fold6"),
    ]
    .map(|(i, n)| w.device(i, n));
    for d in [&a, &b, &c] {
        d.older.store(true, SeqCst);
    }
    said_again(&w, &a, &b, &c);
    assert_eq!(c.peer(&a.id).name, "S20");
}

/// The first frame that goes out.
fn words_of(w: &World, f: impl FnOnce()) -> Vec<u8> {
    *w.kept.lock().unwrap() = Some(Vec::new());
    f();
    w.kept.lock().unwrap().take().unwrap().remove(0)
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
        picked: Arc::default(),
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
    assert_eq!(b.log(), ["ask Spotify []"], "the other one stopped");
    b.spotify_says.store(true, SeqCst);
    b.link().state_changed();
    w.pass(0, &[&b]);
    assert_eq!(b.log(), ["Toggle"]);
}

#[test]
fn songs_are_found_by_name_among_the_files_and_never_on_youtube_music() {
    let (w, a, b, _) = three();
    let mut queue: Vec<Arc<PhoneSong>> = (0..15)
        .map(|i| Arc::new(file(i + 1, &format!("song{i}"), "Ado", 200_000)))
        .collect();
    Arc::make_mut(&mut queue[2]).artist = "nobody".into();
    *b.library.lock().unwrap() = vec![file(77, "SONG 1!", "ado", 201_000), file(78, "song0", "Ado", 250_000)];
    *a.queue.lock().unwrap() = Queue::Phone {
        queue: Arc::new(queue),
        index: 1,
        picked: Arc::default(),
        radio: false,
    };
    a.plays("local:2", "song1", true);
    w.pump();
    a.link().hand(a.peer("tabtabtab1"));
    w.pump();
    b.until("the songs are found", |b| b.store.with(|s| s.track.is_some()));
    let log = b.log();
    // the first has another's length; the others are not among its files. (01-02: YouTube Music was asked for the ten
    // near the playing one, and what it found by their titles played in their places; now they keep their places)
    assert_eq!(log.iter().filter(|l| l.starts_with("ask")).count(), 0, "{log:?}");
    assert_eq!(log[log.len() - 2..], ["phone 1/15 None", "say Missing(14)"]);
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

/// `a` hands `queue` to `b`, its first song playing; what `b` noted until it played there.
fn hands_over(w: &World, a: &Arc<Device>, b: &Arc<Device>, queue: Vec<PhoneSong>) -> Vec<String> {
    let id = queue[0].track_id();
    *a.queue.lock().unwrap() = Queue::Phone {
        queue: Arc::new(queue.into_iter().map(Arc::new).collect()),
        index: 0,
        picked: Arc::default(),
        radio: false,
    };
    a.plays(&id, "first", true);
    w.pump();
    b.log();
    a.link().hand(a.peer(&b.id));
    w.pump();
    b.until("it plays there", |b| b.title() == "started");
    w.pump();
    b.log()
}

/// The songs of `d`'s player.
fn rows(d: &Device) -> Vec<Arc<PhoneSong>> {
    match d.queue.lock().unwrap().clone() {
        Queue::Phone { queue, .. } => queue.to_vec(),
        q => panic!("{q:?}"),
    }
}

/// `d`'s player goes on to its `i`-th song, and a while goes by.
fn goes_to(w: &World, d: &Arc<Device>, i: usize) {
    if let Queue::Phone { index, .. } = &mut *d.queue.lock().unwrap() {
        *index = i;
    }
    d.plays(&rows(d)[i].track_id(), "another", true);
    w.pass(2_000, &[d]);
}

/// User's spec 01-02: songs of a playlist went missing in the queue handed over.
#[test]
fn songs_that_can_not_be_had_keep_their_places() {
    let (w, a, b, _) = three();
    let mut queue: Vec<PhoneSong> = (1..=12)
        .map(|i| file(i, &format!("song{i}"), "nobody", 200_000))
        .collect();
    queue.insert(0, ytm("abcdefghijk", "Idol", 213_000));
    queue.extend([ytm("bbcdefghijk", "群青", 248_000), ytm("cbcdefghijk", "怪物", 206_000)]);
    let log = hands_over(&w, &a, &b, queue.clone());
    assert_eq!(
        log.iter().filter(|l| l.starts_with("say")).collect::<Vec<_>>(),
        ["say Missing(12)"],
        "{log:?}"
    );
    let there = rows(&b);
    assert_eq!(there.len(), 15);
    for (i, (was, is)) in queue.iter().zip(&there).enumerate() {
        assert_eq!((&*was.title, &*was.artist), (&*is.title, &*is.artist), "{i}");
        let id = match was.id {
            0 => was.track_id(),
            n => format!("local:net.link.phonephone.{n}"),
        };
        assert_eq!(is.track_id(), id, "{i}: it is known whose file it is");
    }

    // handed back they are the files they were
    *a.library.lock().unwrap() = queue[1..13].to_vec();
    a.log();
    a.link().give_back();
    talking(&w, "it is back", || {
        a.log.lock().unwrap().iter().any(|l| l.starts_with("phone 0/15"))
    });
    let ids = |l: &[PhoneSong]| l.iter().map(PhoneSong::track_id).collect::<Vec<_>>();
    assert_eq!(
        ids(&rows(&a).iter().map(|s| (**s).clone()).collect::<Vec<_>>()),
        ids(&queue)
    );
    assert!(a.log().iter().all(|l| !l.starts_with("say")));
}

#[test]
fn songs_further_on_are_looked_for_when_their_turn_comes_near() {
    let (w, a, b, _) = three();
    let queue: Vec<PhoneSong> = (1..=15).map(|i| file(i, &format!("song{i}"), "Ado", 200_000)).collect();
    // (01-02: among its own files only; before, YouTube Music was asked for each of them)
    *b.library.lock().unwrap() = vec![file(71, "song1", "Ado", 200_000)];
    let asked = |log: &[String]| log.iter().filter(|l| l.starts_with("ask")).count();
    let log = hands_over(&w, &a, &b, queue);
    assert_eq!(
        (asked(&log), log.last().unwrap().as_str()),
        (0, "say Missing(14)"),
        "{log:?}"
    );
    let grey = |b: &Device| rows(b).iter().filter(|s| s.is_lent()).count();
    assert_eq!(grey(&b), 14);

    // a file of one of them is there by now: still far from it
    b.library.lock().unwrap().push(file(72, "song12", "Ado", 200_000));
    let looks = b.looks.load(SeqCst);
    goes_to(&w, &b, 0);
    assert_eq!(b.looks.load(SeqCst), looks);
    goes_to(&w, &b, 10);
    b.until("it is found", |b| grey(b) == 13);
    assert_eq!(asked(&b.log()), 0);
    assert_eq!(
        (&*rows(&b)[11].title, rows(&b)[11].track_id()),
        ("song12", "local:72".into())
    );
    // those that are nowhere keep their places
    goes_to(&w, &b, 12);
    assert_eq!((rows(&b).len(), &*rows(&b)[13].title), (15, "song14"));
}

#[test]
fn a_song_whose_device_comes_back_plays_from_there() {
    let w = Arc::<World>::default();
    let [a, b] = in_reach(&w, "aaaaaaaa1", "bbbbbbbb2");
    // (one of the phone's queue is the fold's file, which is not there)
    let of_fold = PhoneSong {
        id: 0,
        net: Some("link.cccccccc3.7".into()),
        uri: "net:link.cccccccc3.7".into(),
        ..file(7, "Rain", "Band", 180_000)
    };
    let mut queue: Vec<PhoneSong> = (0..12).map(|i| ytm(&format!("{i:_<11}"), "Idol", 213_000)).collect();
    queue.push(of_fold);
    let log = hands_over(&w, &a, &b, queue);
    assert_eq!(log.last().unwrap(), "say Missing(1)", "{log:?}");
    assert_eq!(rows(&b)[12].track_id(), "local:net.link.cccccccc3.7");
    assert!(!b.link().lends("cccccccc3"));

    let c = w.device("cccccccc3", "Z Fold6");
    let bytes = has_rain(&c, 400_000);
    c.allowed.store(true, SeqCst);
    c.link().start();
    discover_all(&w, Service::Siren, &[&a, &b, &c]);
    b.until("the fold is in reach", |b| b.link().lends("cccccccc3"));
    b.log();
    goes_to(&w, &b, 5);
    assert!(
        b.log()
            .iter()
            .all(|l| !l.starts_with("ask") && !l.starts_with("replace")),
        "it is its own file"
    );
    assert_eq!(rows(&b)[12].track_id(), "local:net.link.cccccccc3.7");
    assert_eq!(meanwhile(&b, |b| borrow(b, "cccccccc3", "7")), bytes);
}

/// `a`, the remote of `b`, picks one of its files, which `b` has to look for among its own; that takes until `searching`
/// is let go.
fn a_slow_song(w: &World, a: &Arc<Device>, b: &Arc<Device>, title: &str) {
    let looks = b.looks.load(SeqCst);
    a.link().far(Far::Phone {
        list: vec![file(9, title, "Ado", 200_000)],
        index: 0,
        key: None,
        title: None,
        shuffled: false,
    });
    w.pump();
    b.until("it is looked for", |b| b.looks.load(SeqCst) > looks);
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
    b.library.lock().unwrap().push(file(19, "alone", "Ado", 200_000));
    a_slow_song(&w, &a, &b, "alone");
    b.until("found", |b| b.store.with(|s| s.is_on("local:19")));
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
    assert_eq!(a.log(), [r#"ask Spotify ["tabtabtab1"]"#]);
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
    told: Mutex<Vec<Syncing>>,
    now: AtomicI64,
}

impl Home for OneCover {
    fn now(&self) -> i64 {
        self.now.load(SeqCst)
    }
    fn pack(&self, text: &str) -> String {
        text.into()
    }
    fn unpack(&self, packed: &str) -> Option<String> {
        Some(packed.into())
    }
    fn synced(&self, s: Syncing) {
        self.told.lock().unwrap().push(s);
    }
    fn room(&self) -> i64 {
        i64::MAX
    }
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
        told: Mutex::default(),
        now: START.into(),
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

/// User's spec 01-02 §12.3: whether what is kept the same is the same, which nothing said but for the last thing that came.
#[test]
fn how_far_the_exchange_is_is_told() {
    let (w, a, b, _) = three();
    let on_a = shares(&a);
    let cover = Cover {
        at: START,
        ..Cover::default()
    };
    on_a.put_cover("t:spotify:abc", cover);
    let on_b = shares(&b);
    let last = |on: &OneCover| on.told.lock().unwrap().last().cloned().unwrap_or_default();
    b.until("the same", |b| {
        w.pump();
        last(&on_b).with == b.peer(&a.id).name
    });
    let told = last(&on_b);
    assert_eq!((told.done, told.of, told.at, told.trouble), (0, 0, START, None));
    // nothing of it came again, and the button looks through everything anew
    let n = on_b.told.lock().unwrap().len();
    on_b.now.store(START + 5_000, SeqCst);
    b.link().sync_again();
    b.until("looked through again", |_| {
        w.pump();
        last(&on_b).at == START + 5_000
    });
    assert!(on_b.told.lock().unwrap().len() > n);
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
/// A PC tells what its players are called on Spotify Connect, and the others hear when that changes.
#[test]
fn a_siren_tells_its_name_on_connect() {
    let (w, a, b, _) = three();
    let told = || a.peer("tabtabtab1").spotify_name;
    assert_eq!(told(), "");
    *b.connect.lock().unwrap() = "Siren PC (6167)".into();
    b.link().state_changed();
    w.pump();
    assert_eq!(told(), "Siren PC (6167)");
}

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

// ---- song files between two devices

/// Two in a group on this machine's sockets, in reach of each other; `a` has the lower id.
fn in_reach(w: &Arc<World>, a: &str, b: &str) -> [Arc<Device>; 2] {
    let both = [w.device(a, "S20"), w.device(b, "탭 S10+")];
    meet(w, &both);
    both
}

fn meet(w: &World, both: &[Arc<Device>; 2]) {
    for d in both {
        d.allowed.store(true, SeqCst);
        d.link().start();
    }
    discover_all(w, Service::Siren, &both.each_ref());
    for d in both {
        d.until("the other in reach", |d| d.link().now().peers.len() == 1);
        assert!(d.link().now().peers[0].files);
    }
}

/// `d` has a song file "Rain" of `n` bytes, number 7.
fn has_rain(d: &Device, n: usize) -> Vec<u8> {
    has(d, 7, "Rain", n)
}

fn has(d: &Device, id: i64, title: &str, n: usize) -> Vec<u8> {
    let bytes: Vec<u8> = (0..n).map(|i| (i * 7 % 251) as u8).collect();
    let p = d.dir.path(&format!("{title}.flac"));
    std::fs::write(&p, &bytes).unwrap();
    d.files.lock().unwrap().insert(id.to_string(), p);
    d.library.lock().unwrap().push(file(id, title, "Band", 180_000));
    bytes
}

/// All of `peer`'s song `id`, read on `d` a piece at a time.
fn borrow(d: &Device, peer: &str, id: &str) -> Vec<u8> {
    let (link, about) = (d.link(), d.link().stat(peer, What::Song, id).unwrap());
    let (mut all, mut b) = (Vec::new(), vec![0; 300_000]);
    loop {
        match link.read(peer, What::Song, id, all.len() as i64, &mut b).unwrap() {
            0 => break,
            n => all.extend_from_slice(&b[..n]),
        }
    }
    assert_eq!(about.size, all.len() as i64);
    all
}

/// As a thread of its own asks, while everyone's main thread goes on.
fn meanwhile<T: Send + 'static>(d: &Arc<Device>, f: impl FnOnce(&Arc<Device>) -> T + Send + 'static) -> T {
    let own = d.clone();
    let t = std::thread::spawn(move || f(&own));
    d.until("an answer", |_| t.is_finished());
    t.join().unwrap()
}

#[test]
fn a_song_is_read_from_the_device_that_has_it_whoever_dialled() {
    let w = Arc::<World>::default();
    let [a, b] = in_reach(&w, "aaaaaaaa1", "bbbbbbbb2");
    let (of_a, of_b) = (has_rain(&a, 1_300_000), has_rain(&b, 700_000));
    // (a dialled the talk: b asks it to dial, too)
    assert_eq!(meanwhile(&a, |a| borrow(a, "bbbbbbbb2", "7")), of_b);
    assert_eq!(meanwhile(&b, |b| borrow(b, "aaaaaaaa1", "7")), of_a);
    let extra = meanwhile(&b, |b| {
        let mut buf = [0; 100];
        let n = b.link().read("aaaaaaaa1", What::Words, "7", 0, &mut buf).unwrap();
        (
            String::from_utf8_lossy(&buf[..n]).into_owned(),
            b.link().stat("aaaaaaaa1", What::Art, "7").unwrap().size,
        )
    });
    assert_eq!(extra, ("[00:01.00]비".to_owned(), 9));
}

#[test]
fn only_a_song_of_the_library_can_be_asked_for() {
    let w = Arc::<World>::default();
    let [a, b] = in_reach(&w, "aaaaaaaa1", "bbbbbbbb2");
    has_rain(&b, 10);
    let path = b.files.lock().unwrap()["7"].to_str().unwrap().to_owned();
    for id in [&*path, "/etc/hostname", "../7", "8", ""] {
        let id = id.to_owned();
        let got = meanwhile(&a, move |a| a.link().stat("bbbbbbbb2", What::Song, &id));
        assert!(matches!(got, Err(Trouble::None)), "{got:?}");
    }
    // (and the connection goes on after it)
    assert_eq!(meanwhile(&a, |a| borrow(a, "bbbbbbbb2", "7")).len(), 10);
}

#[test]
fn a_stranger_on_the_wifi_gets_nothing() {
    use std::io::{Read, Write};
    let w = Arc::<World>::default();
    let [_a, b] = in_reach(&w, "aaaaaaaa1", "bbbbbbbb2");
    has_rain(&b, 10);
    b.log();
    let port = w
        .announced
        .lock()
        .unwrap()
        .iter()
        .find(|x| x.1.ends_with("bbbbbbbb2"))
        .unwrap()
        .2;
    let ask = |id: &str| {
        let mut s = std::net::TcpStream::connect((Ipv4Addr::LOCALHOST, port)).unwrap();
        s.set_read_timeout(Some(Duration::from_secs(5))).unwrap();
        s.write_all(&[b"SLN1", &[id.len() as u8][..], id.as_bytes(), &[3; 32]].concat())
            .unwrap();
        // (a question that is not sealed with the group's key)
        let _ = s.write_all(&[&40u32.to_be_bytes()[..], &[9; 40]].concat());
        let mut all = Vec::new();
        let _ = s.read_to_end(&mut all);
        all
    };
    // (one that names no device of the group hears nothing, one that does no more than the id and 32 random bytes)
    assert_eq!(ask("cccccccc3"), b"");
    assert_eq!(ask("bbbbbbbb2"), b"");
    assert_eq!(ask("aaaaaaaa1").len(), 1 + 9 + 32);
    assert!(b.log().is_empty(), "nothing was looked up");
}

/// Who dials and says nothing takes one of sixteen places, for ten seconds; the devices of the group go on with each other.
#[test]
fn strangers_that_say_nothing_stop_nobody() {
    use std::io::Read;
    let w = Arc::<World>::default();
    let [a, b] = in_reach(&w, "aaaaaaaa1", "bbbbbbbb2");
    b.plays_phone();
    a.until("its song is told", |a| !a.peer(&b.id).title.is_empty());
    let port = {
        let all = w.announced.lock().unwrap();
        all.iter().find(|x| x.1.ends_with("bbbbbbbb2")).unwrap().2
    };
    let dials = || {
        let s = std::net::TcpStream::connect((Ipv4Addr::LOCALHOST, port)).unwrap();
        s.set_read_timeout(Some(Duration::from_millis(300))).unwrap();
        s
    };
    let inside: Vec<_> = (0..16).map(|_| dials()).collect();
    let waits = |r: std::io::Result<usize>| {
        use std::io::ErrorKind::{TimedOut, WouldBlock};
        r.is_err_and(|e| matches!(e.kind(), WouldBlock | TimedOut))
    };
    assert!(!waits(dials().read(&mut [0])), "hung up on");
    a.link().attach(a.peer(&b.id));
    a.until("its remote", |a| a.link().is_remote());
    a.link().far(Far::Toggle);
    b.until("the button", |b| !b.store.get().playback.playing);
    assert!(waits((&inside[0]).read(&mut [0])), "and the sixteen wait");
}

/// Some Wi-Fi hides the names: what was reached once is dialled where it was, also after both apps were closed.
#[test]
fn a_device_the_search_does_not_find_is_dialled_where_it_was() {
    let w = Arc::<World>::default();
    let ids = ["aaaaaaaa1", "bbbbbbbb2"];
    let port = |d: &Device| d.link().now().port;
    let first = in_reach(&w, ids[0], ids[1]);
    let was = port(&first[1]);
    first.iter().for_each(|d| d.link().stop());
    drop(first);
    // the one dialled opens its door where it was; the other dials as it starts, and tells nobody's name
    let [a, b] = ids.map(|id| w.device(id, "Siren"));
    for d in [&b, &a] {
        d.allowed.store(true, SeqCst);
        d.link().start();
    }
    assert_eq!(port(&b), was);
    for (d, other) in [(&a, &b), (&b, &a)] {
        d.until("the other in reach", |d| {
            d.link().now().peers.iter().any(|p| p.id == other.id)
        });
    }

    // it goes for a while: tried again with every tick, for as long as the link runs
    b.link().stop();
    a.until("alone", |a| a.link().now().peers.is_empty());
    b.link().start();
    let tick = |d: &Arc<Device>| {
        let at = w.ms.load(SeqCst) + 15_000;
        w.ms.store(at, SeqCst);
        let due: Vec<_> = { d.timers.lock().unwrap().extract_if(.., |t| t.0 <= at).collect() };
        due.iter().for_each(|(_, token)| d.link().due(*token));
    };
    tick(&a);
    a.until("there again", |a| a.link().now().peers.len() == 1);

    // without a network nobody is dialled
    b.link().stop();
    a.until("alone", |a| a.link().now().peers.is_empty());
    a.link().wifi(false);
    b.link().start();
    tick(&a);
    for _ in 0..200 {
        w.works();
    }
    assert!(a.link().now().peers.is_empty());
    a.link().wifi(true);
    a.until("there again", |a| a.link().now().peers.len() == 1);
}

/// With the screen off and music on, where a device was is dialled once a minute, not four times.
#[test]
fn a_device_that_is_away_is_dialled_seldom_with_the_screen_off() {
    let w = Arc::<World>::default();
    let [a, b] = in_reach(&w, "aaaaaaaa1", "bbbbbbbb2");
    let port = b.link().now().port;
    let name = {
        let all = w.announced.lock().unwrap();
        all.iter().find(|x| x.1.ends_with(&b.id)).unwrap().1.clone()
    };
    b.link().stop();
    a.link().lost(Service::Siren, name);
    a.until("alone", |a| a.link().now().peers.is_empty());
    a.plays_phone();
    let there = std::net::TcpListener::bind((Ipv4Addr::LOCALHOST, port)).unwrap();
    there.set_nonblocking(true).unwrap();
    let dialled = |ticks: usize| {
        let mut n = 0;
        for _ in 0..ticks {
            w.ms.fetch_add(15_000, SeqCst);
            let at = w.ms.load(SeqCst);
            let due: Vec<_> = { a.timers.lock().unwrap().extract_if(.., |t| t.0 <= at).collect() };
            due.iter().for_each(|(_, token)| a.link().due(*token));
            for _ in 0..30 {
                w.works();
                // (and hung up on at once)
                n += usize::from(there.accept().is_ok());
            }
        }
        n
    };
    assert_eq!(dialled(4), 4);
    a.on_screen.store(false, SeqCst);
    assert_eq!(dialled(8), 2);
    assert!(a.link().now().running);
}

/// 주소로 연결: where the search finds nothing, the user types where a device is.
#[test]
fn an_address_typed_reaches_a_device_of_the_group_and_no_other() {
    let w = Arc::<World>::default();
    // (the phone is the one to dial, by the ids; the one typed at does it all the same)
    let [phone, pc, other] =
        [("aaaaaaaa1", "S20"), ("bbbbbbbb2", "PC"), ("cccccccc3", "남의 탭")].map(|(id, n)| w.device(id, n));
    *other.secret.lock().unwrap() = Some([9; 32].to_vec());
    for d in [&phone, &pc, &other] {
        d.allowed.store(true, SeqCst);
        d.link().start();
    }
    let typed = |d: &Device| d.link().now().typed;
    let at = |d: &Device| format!(" 127.0.0.1:{} ", d.link().now().port);
    assert!(!pc.link().reach_at("127.0.0.1") && typed(&pc) == Typed::Idle);

    assert!(pc.link().reach_at(&at(&phone)));
    pc.until("tried", |d| typed(d) != Typed::Trying);
    assert_eq!(typed(&pc), Typed::Reached("S20".into()));
    phone.until("the PC in reach", |d| d.link().now().peers.len() == 1);
    // typed once more, while it is in reach
    assert!(pc.link().reach_at(&at(&phone)));
    pc.until("tried", |d| typed(d) != Typed::Trying);
    assert_eq!(typed(&pc), Typed::Reached("S20".into()));
    pc.link().typed_seen();
    assert_eq!(typed(&pc), Typed::Idle);

    // one of another group answers, and is not heard
    assert!(pc.link().reach_at(&at(&other)));
    for _ in 0..200 {
        w.works();
    }
    assert_eq!(typed(&pc), Typed::Trying);
    let token = {
        pc.timers
            .lock()
            .unwrap()
            .iter()
            .filter(|t| t.0 == w.ms.load(SeqCst) + PROVE_MS)
            .max()
            .unwrap()
            .1
    };
    pc.link().due(token);
    assert_eq!(typed(&pc), Typed::Failed);
    assert_eq!(pc.link().now().peers.len(), 1);
    assert!(other.link().now().peers.is_empty());
    // and it is not tried again by itself
    assert!(!w.places.lock().unwrap()[&pc.id].contains(at(&other).trim()));

    // nobody is there
    let nobody = at(&other);
    other.link().stop();
    assert!(pc.link().reach_at(&nobody));
    pc.until("tried", |d| typed(d) != Typed::Trying);
    assert_eq!(typed(&pc), Typed::Failed);

    // the address is kept: after both went, the PC dials it by itself
    phone.link().stop();
    pc.until("alone", |d| d.link().now().peers.is_empty());
    phone.link().start();
    pc.link().stop();
    pc.link().start();
    pc.until("there again", |d| d.link().now().peers.len() == 1);
}

/// Of two connections to one address only the one just typed tells what became of it: a device in reach hangs up on the
/// older one once it is typed again.
#[test]
fn an_address_typed_again_is_not_given_up_for_the_connection_before() {
    let w = Arc::<World>::default();
    let pc = w.device("bbbbbbbb2", "PC");
    pc.allowed.store(true, SeqCst);
    pc.link().start();
    let door = TcpListener::bind("127.0.0.1:0").unwrap();
    let at = door.local_addr().unwrap().to_string();
    let typed = |d: &Device| d.link().now().typed;
    let words = || {
        for _ in 0..200 {
            w.works();
        }
    };
    let called = || {
        assert!(pc.link().reach_at(&at));
        let s: TcpStream = door.accept().unwrap().0;
        s.set_nonblocking(true).unwrap();
        // (its first word is here: the connection is one of the link's)
        pc.until("a word", |_| (&s).read_exact(&mut [0]).is_ok());
        s
    };
    let (first, second) = (called(), called());
    drop(first);
    words();
    assert_eq!(typed(&pc), Typed::Trying);
    drop(second);
    pc.until("given up", |d| typed(d) == Typed::Failed);
}

/// 새 그룹 만들기: what the way out of the group is for a device that was lost.
#[test]
fn a_device_left_in_the_old_group_hears_nothing_of_the_new_one() {
    let w = Arc::<World>::default();
    let [a, b] = in_reach(&w, "aaaaaaaa1", "bbbbbbbb2");
    a.link().new_group();
    let gone = |d: &Device| d.link().now().peers.is_empty();
    a.until("alone", |a| gone(a) && a.link().now().running);
    b.until("alone", gone);
    discover_all(&w, Service::Siren, &[&a, &b]);
    for _ in 0..200 {
        w.works();
    }
    assert!(gone(&a) && gone(&b));
    assert_eq!(a.link().now().problem, "");
}

#[test]
fn a_song_file_handed_over_plays_from_the_device_that_has_it() {
    let w = Arc::<World>::default();
    let [a, b] = in_reach(&w, "aaaaaaaa1", "bbbbbbbb2");
    let bytes = has_rain(&a, 900_000);
    let list = [file(7, "Rain", "Band", 180_000), file(8, "Snow", "Band", 200_000)];
    b.library.lock().unwrap().push(file(55, "Snow", "Band", 200_900));
    *a.queue.lock().unwrap() = Queue::Phone {
        queue: Arc::new(list.into_iter().map(Arc::new).collect()),
        index: 0,
        picked: Arc::default(),
        radio: false,
    };
    a.plays("local:7", "Rain", true);
    a.link().hand(a.peer("bbbbbbbb2"));
    b.until("it plays there", |b| b.title() == "started");
    assert!(b.store.with(|s| s.is_on("local:net.link.aaaaaaaa1.7")));
    assert!(
        b.log().iter().all(|l| !l.starts_with("ask")),
        "YouTube Music is not asked"
    );
    {
        let q = b.queue.lock().unwrap().clone();
        let Queue::Phone { queue, .. } = q else { panic!("{q:?}") };
        assert_eq!((&*queue[0].title, &*queue[0].art), ("Rain", "its picture"));
        assert_eq!(queue[1].id, 55, "its own file of the same song");
    }
    assert_eq!(meanwhile(&b, |b| borrow(b, "aaaaaaaa1", "7")), bytes);
    // (a shows its own file, not another device's)
    a.until("a is its remote", |a| a.link().is_remote());
    w.pass(300, &[&b]);
    a.until("what b plays", |a| {
        a.title() == "started" || a.store.with(|s| s.is_on("local:7"))
    });
    assert!(a.store.with(|s| s.is_on("local:7")));

    // back again: its own file
    a.link().give_back();
    a.until("it is back", |a| {
        !a.link().is_remote() && a.store.with(|s| s.is_on("local:7"))
    });
}

#[test]
fn the_link_goes_on_while_another_device_reads_a_song_here() {
    let w = Arc::<World>::default();
    let [a, b] = in_reach(&w, "aaaaaaaa1", "bbbbbbbb2");
    has_rain(&a, 10);
    a.on_screen.store(false, SeqCst);
    meanwhile(&b, |b| borrow(b, "aaaaaaaa1", "7"));
    assert!(a.link().now().peers.len() == 1);
    w.pass(LENT_MS - IDLE_MS, &[&a, &b]);
    assert!(a.link().now().running);
    w.pass(3 * IDLE_MS, &[&a, &b]);
    assert!(!a.link().now().running, "nobody read for ten minutes");
}

/// What is on its way over the sockets arrives.
fn arrives(w: &World) {
    (0..30).for_each(|_| w.works());
}

/// Time goes on for `awake` alone: the others sleep, and do only what comes in.
fn others_sleep(w: &World, ms: i64, awake: &Arc<Device>) {
    for _ in 0..ms / 5_000 {
        w.pass(5_000, &[awake]);
        arrives(w);
    }
}

#[test]
fn a_device_that_stays_on_can_be_borrowed_from_while_it_sleeps() {
    for (phone, tablet) in [("aaaaaaaa1", "bbbbbbbb2"), ("bbbbbbbb2", "aaaaaaaa1")] {
        let w = Arc::<World>::default();
        let [a, b] = in_reach(&w, phone, tablet);
        let rain = has_rain(&a, 400_000);
        a.stays.store(true, SeqCst);
        a.on_screen.store(false, SeqCst);
        w.pass(IDLE_MS, &[&a]);
        b.until("it is told that nobody uses it", |b| b.peer(phone).rests);
        others_sleep(&w, 10 * 60_000, &b);
        assert!(b.link().now().peers.len() == 1, "it answers");

        // it may not run on any more: what wakes it then ends it, though its own timers stand still
        a.stays.store(false, SeqCst);
        others_sleep(&w, 3 * 60_000, &b);
        assert!(!a.link().now().running && b.link().now().peers.is_empty());
        a.stays.store(true, SeqCst);
        a.link().start();
        discover_all(&w, Service::Siren, &[&a, &b]);
        b.until("in reach again", |b| b.link().now().peers.len() == 1);

        let id = phone.to_owned();
        assert_eq!(meanwhile(&b, move |b| borrow(b, &id, "7")), rain);

        // the tablet was off and comes back; the phone, asleep, neither hears its name nor dials
        b.link().stop();
        a.until("the tablet is gone", |a| a.link().now().peers.is_empty());
        w.pass(5_000, &[]);
        b.link().start();
        w.pass(TURN_MS, &[&b]);
        b.until("the phone in reach", |b| b.link().now().peers.len() == 1);

        // opened again: as any other, and then off when it no longer stays on
        a.on_screen.store(true, SeqCst);
        a.link().start();
        b.until("somebody uses it", |b| !b.peer(phone).rests);
        a.on_screen.store(false, SeqCst);
        a.stays.store(false, SeqCst);
        w.pass(LENT_MS + 2 * IDLE_MS, &[&a]);
        assert!(!a.link().now().running);
    }
}

fn parcel(d: &Device) -> Parcel {
    d.link().now().parcels.last().expect("a parcel").clone()
}

fn state(p: &Parcel) -> (ParcelState, u32, u32, u32) {
    (p.state, p.done, p.had, p.failed)
}

#[test]
fn song_files_sent_are_kept_there() {
    for (from, to) in [("aaaaaaaa1", "bbbbbbbb2"), ("bbbbbbbb2", "aaaaaaaa1")] {
        let w = Arc::<World>::default();
        let [a, b] = in_reach(&w, from, to);
        let rain = has_rain(&a, 1_200_000);
        has(&a, 8, "Snow", 1000);
        let mut songs = a.library.lock().unwrap().clone();
        // (gone since its library was read)
        songs.push(file(9, "Gone", "Band", 1000));
        // (none of its own files: not sent)
        songs.push(ytm("abcdefghijk", "Idol", 213_000));
        songs.push(PhoneSong {
            net: Some("0a1b2c3d.0011223344556677".into()),
            ..file(0, "Server", "Band", 1000)
        });
        b.library.lock().unwrap().push(file(55, "Snow", "Band", 180_500));
        a.link().give(a.peer(to), songs);
        a.until("all there", |a| parcel(a).state.is_over());
        let of_a = parcel(&a);
        assert_eq!((state(&of_a), of_a.total), ((ParcelState::Done, 1, 1, 1), 3));
        let of_b = parcel(&b);
        assert_eq!(
            (state(&of_b), of_b.sent, &*of_b.name),
            ((ParcelState::Done, 1, 1, 1), false, "S20")
        );
        let kept = b.kept.lock().unwrap()[0].clone();
        assert_eq!((&*kept.name, kept.folders), ("Rain.flac", vec!["Band".to_owned()]));
        assert_eq!(kept.art.as_deref(), Some(&b"a picture"[..]));
        assert_eq!(kept.words.as_deref(), Some("[00:01.00]비"));
        assert_eq!(std::fs::read(b.dir.path("kept/Band/Rain.flac")).unwrap(), rain);
        assert_eq!(std::fs::read_dir(b.dir.path("parts")).unwrap().count(), 0);
        for d in [&a, &b] {
            let said = d.log().into_iter().filter(|l| l.starts_with("say Parcel")).count();
            assert_eq!(said, 1, "said once at the end");
            d.link().parcels_seen();
            assert!(d.link().now().parcels.is_empty());
        }
    }
}

#[test]
fn a_parcel_goes_on_when_the_other_device_is_back() {
    let w = Arc::<World>::default();
    let both = in_reach(&w, "aaaaaaaa1", "bbbbbbbb2");
    let [a, b] = &both;
    has(a, 8, "Snow", 1000);
    has_rain(a, 1_200_000);
    let songs = a.library.lock().unwrap().clone();
    // (b is looking through its songs still when the Wi-Fi goes)
    let held = b.library.lock().unwrap();
    a.link().give(a.peer("bbbbbbbb2"), songs);
    b.until("b is told", |b| b.link().now().parcels.len() == 1);
    for d in &both {
        d.link().wifi(false);
    }
    a.until("b away", |a| a.link().now().peers.is_empty());
    drop(held);
    assert_eq!(parcel(a).state, ParcelState::Waiting);
    b.until("a away", |b| {
        b.link()
            .now()
            .parcels
            .last()
            .is_some_and(|p| p.state == ParcelState::Waiting)
    });
    assert!(b.kept.lock().unwrap().is_empty());
    assert!(a.link().now().busy && b.link().now().busy);

    discover_all(&w, Service::Siren, &both.each_ref());
    a.until("all there", |a| parcel(a).state.is_over());
    assert_eq!(state(&parcel(a)), (ParcelState::Done, 2, 0, 0));
    b.until("b knows", |b| state(&parcel(b)) == (ParcelState::Done, 2, 0, 0));
}

#[test]
fn a_parcel_ends_when_told_when_there_is_no_room_and_when_nobody_comes_back() {
    let w = Arc::<World>::default();
    let both = in_reach(&w, "aaaaaaaa1", "bbbbbbbb2");
    let [a, b] = &both;
    has_rain(a, 1000);
    let songs = a.library.lock().unwrap().clone();
    let give = || a.link().give(a.peer("bbbbbbbb2"), songs.clone());

    b.free.store(100, SeqCst);
    give();
    a.until("no room", |a| parcel(a).state == ParcelState::Full);
    assert_eq!(parcel(b).state, ParcelState::Full);
    b.free.store(i64::MAX / 4, SeqCst);

    let held = b.library.lock().unwrap();
    give();
    assert_eq!(a.link().now().parcels.len(), 1, "in place of the one that ended");
    b.until("it comes", |b| parcel(b).state == ParcelState::Going);
    b.link().stop_parcel(parcel(b).id);
    a.until("a knows", |a| parcel(a).state == ParcelState::Stopped);
    drop(held);
    assert_eq!(parcel(b).state, ParcelState::Stopped);
    assert!(b.kept.lock().unwrap().is_empty());

    b.link().stop();
    a.until("b away", |a| a.link().now().peers.is_empty());
    a.link().give(
        Peer {
            id: "bbbbbbbb2".into(),
            ..Peer::default()
        },
        songs.clone(),
    );
    assert_eq!(parcel(a).state, ParcelState::Waiting);
    w.pass(11 * 60_000, &[a]);
    assert_eq!(parcel(a).state, ParcelState::Lost);
}

// ---- the user's sign-ins from one device to another

/// Every device works, and what they say arrives, until `is`.
fn talking(w: &World, what: &str, is: impl Fn() -> bool) {
    let end = Instant::now() + Duration::from_secs(20);
    while !is() {
        assert!(Instant::now() < end, "never: {what}");
        w.works();
        w.pump();
    }
}

fn shown(d: &Device) -> String {
    match d.link().now().passing {
        Passing::Showing { code, .. } => code,
        p => panic!("no code: {p:?}"),
    }
}

fn other_than(code: &str) -> String {
    format!("{:06}", (code.parse::<u32>().unwrap() + 1) % 1_000_000)
}

fn passing(d: &Device) -> Passing {
    d.link().now().passing
}

fn taking(d: &Device) -> Taking {
    d.link().now().taking
}

#[test]
fn sign_ins_go_to_the_device_the_code_is_typed_on() {
    let (w, a, b, c) = three();
    a.link().pass_on(b"MARK of a token".to_vec());
    w.pump();
    let code = shown(&a);
    assert!(a.link().now().busy);
    assert!(b.peer(&a.id).passing && c.peer(&a.id).passing);
    assert!(!b.link().take_over("12345"), "no code");
    assert!(b.link().take_over(&format!("{} {}", &code[..3], &code[3..])));
    talking(&w, "it came", || taking(&b) != Taking::Looking);
    assert_eq!(taking(&b), Taking::Came { name: "S20".into() });
    let (of, id, piece) = b.pieces.lock().unwrap().pop().unwrap();
    assert_eq!((&*of, &*piece), ("phonephone", &b"MARK of a token"[..]));
    assert!(c.pieces.lock().unwrap().is_empty());
    talking(&w, "it is given", || {
        a.awake.load(SeqCst) || passing(&a) == Passing::Going
    });
    assert!(!b.peer(&a.id).passing, "one try, and the code is gone");

    // (a word of an exchange there is none of)
    b.link()
        .took(a.id.clone(), "another".into(), vec!["spotify".into()], vec![]);
    w.pump();
    assert_eq!(passing(&a), Passing::Going);
    b.link()
        .took(a.id.clone(), id, vec!["spotify".into()], vec!["lastfm".into()]);
    let done = Passing::Done {
        name: "탭 S10+".into(),
        took: vec!["spotify".into()],
        failed: vec!["lastfm".into()],
    };
    talking(&w, "said", || passing(&a) == done);
    assert!(!a.link().now().busy && !b.link().now().busy);
    a.link().cancel_passing();
    assert_eq!(passing(&a), Passing::Idle);
}

#[test]
fn a_wrong_code_ends_the_code_and_is_not_tried_again() {
    let (w, a, b, c) = three();
    a.on_screen.store(true, SeqCst);
    b.on_screen.store(true, SeqCst);
    a.link().pass_on(b"MARK".to_vec());
    w.pump();
    let code = shown(&a);
    let wrong = other_than(&code);
    b.link().take_over(&wrong);
    talking(&w, "refused", || {
        taking(&b) == Taking::Failed && passing(&a) == Passing::Failed
    });
    assert!(b.pieces.lock().unwrap().is_empty());
    // the right one is worth nothing now
    w.pump();
    b.link().take_over(&code);
    w.pass(20_000, &[&a, &b, &c]);
    assert_eq!(taking(&b), Taking::NotFound);

    // a code that was tried here is tried no more, whoever shows one: every try tells a stranger some of it
    a.link().pass_on(b"MARK".to_vec());
    w.pump();
    b.link().take_over(&wrong);
    assert_eq!(taking(&b), Taking::Used);
    assert!(matches!(passing(&a), Passing::Showing { .. }), "and nobody was asked");
    w.pass(180_000, &[&a, &b, &c]);
    b.link().take_over(&wrong);
    assert_eq!(taking(&b), Taking::Looking, "no code is good that long");
}

#[test]
fn of_two_devices_that_show_a_code_none_is_asked() {
    let (w, a, b, c) = three();
    a.link().pass_on(b"MARK".to_vec());
    c.link().pass_on(b"MARK".to_vec());
    w.pump();
    b.link().take_over(&shown(&a));
    assert_eq!(taking(&b), Taking::Several);
    a.link().cancel_passing();
    w.pump();
    // (it was not tried, so it may be typed again)
    let code = shown(&c);
    b.link().take_over(&code);
    talking(&w, "it came", || matches!(taking(&b), Taking::Came { .. }));
}

#[test]
fn a_code_has_its_time_and_an_end() {
    let (w, a, b, _) = three();
    a.on_screen.store(true, SeqCst);
    b.on_screen.store(true, SeqCst);
    a.link().pass_on(b"MARK".to_vec());
    w.pump();
    w.pass(179_999, &[&a, &b]);
    assert!(b.peer(&a.id).passing);
    w.pass(1, &[&a, &b]);
    assert_eq!(passing(&a), Passing::Expired);
    assert!(!b.peer(&a.id).passing);

    a.link().pass_on(b"MARK".to_vec());
    w.pump();
    a.link().cancel_passing();
    w.pump();
    assert_eq!((passing(&a), b.peer(&a.id).passing), (Passing::Idle, false));

    // nobody shows one, or a Siren too old to say that it does
    b.link().take_over("123456");
    w.pass(19_999, &[&a, &b]);
    assert_eq!(taking(&b), Taking::Looking);
    w.pass(1, &[&a, &b]);
    assert_eq!(taking(&b), Taking::NotFound);
    // typed first, shown after it
    a.link().pass_on(b"MARK".to_vec());
    let code = shown(&a);
    a.link().cancel_passing();
    w.pump();
    b.link().take_over(&code);
    b.link().cancel_taking();
    assert_eq!(taking(&b), Taking::Idle);
}

/// As the user comes back from Spotify's page: what goes, and a code that was typed, are reason enough for the link to be up.
#[test]
fn a_device_whose_link_rests_wakes_for_it() {
    let w = Arc::<World>::default();
    let (a, b) = (w.device("phonephone", "S20"), w.device("0000pcpc1", "PC"));
    for d in [&a, &b] {
        d.on_screen.store(false, SeqCst);
        d.allowed.store(true, SeqCst);
        assert!(!d.link().now().running);
    }
    a.link().pass_on(b"MARK".to_vec());
    assert!(a.link().now().running && matches!(passing(&a), Passing::Showing { .. }));
    b.link().take_over("123456");
    assert!(b.link().now().running);
    assert_eq!(taking(&b), Taking::Looking);
}

#[test]
fn called_off_in_its_middle_nothing_goes() {
    let (w, a, b, _) = three();
    a.link().pass_on(b"MARK".to_vec());
    w.pump();
    b.link().take_over(&shown(&a));
    talking(&w, "under way", || passing(&a) == Passing::Going);
    a.link().cancel_passing();
    // (its thread hears nothing any more; the other's waits for a word that does not come, and is called off too)
    for _ in 0..50 {
        w.pump();
        a.link().work();
        b.link().work();
        std::thread::sleep(Duration::from_millis(1));
    }
    assert_eq!((passing(&a), taking(&b)), (Passing::Idle, Taking::Looking));
    b.link().cancel_taking();
    assert!(b.pieces.lock().unwrap().is_empty());
}

#[test]
fn a_device_that_goes_away_ends_it() {
    let (w, a, b, _) = three();
    let go = |w: &World| {
        let (x, y) = (a.way_of(&b), b.way_of(&a));
        a.link().closed(x);
        b.link().closed(y);
        w.pump();
    };
    a.link().pass_on(b"MARK".to_vec());
    w.pump();
    b.link().take_over(&shown(&a));
    talking(&w, "it came", || matches!(taking(&b), Taking::Came { .. }));
    a.until("given", |a| !a.awake.load(SeqCst));
    // it is there, and what became of it is not known
    go(&w);
    let left = passing(&a);
    assert!(
        [
            Passing::Unsure {
                name: "탭 S10+".into()
            },
            Passing::Failed
        ]
        .contains(&left),
        "{left:?}"
    );

    // the whole link off
    a.link().pass_on(b"MARK".to_vec());
    b.link().take_over("123456");
    a.link().stop();
    b.link().stop();
    assert_eq!((passing(&a), taking(&b)), (Passing::Failed, Taking::Failed));
    // and none to be had
    a.allowed.store(false, SeqCst);
    a.link().pass_on(b"MARK".to_vec());
    assert_eq!(passing(&a), Passing::Failed);
}

#[test]
fn a_device_that_says_nothing_of_what_it_got_leaves_it_open() {
    let (w, a, b, _) = three();
    a.link().pass_on(b"MARK".to_vec());
    w.pump();
    b.link().take_over(&shown(&a));
    talking(&w, "it came", || matches!(taking(&b), Taking::Came { .. }));
    w.pass(60_000, &[&a, &b]);
    assert_eq!(
        passing(&a),
        Passing::Unsure {
            name: "탭 S10+".into()
        }
    );
}

/// What the group's other devices can hear of it, with the group's own key: every word on its way, opened.
#[test]
fn the_group_hears_the_exchange_and_not_what_is_in_it() {
    let (w, a, b, c) = three();
    a.link().pass_on(b"MARK of a token".to_vec());
    w.pump();
    b.link().take_over(&shown(&a));
    let mut heard = String::new();
    let end = Instant::now() + Duration::from_secs(20);
    while !matches!(taking(&b), Taking::Came { .. }) {
        assert!(Instant::now() < end);
        for d in [&a, &b, &c] {
            d.link().work();
        }
        let now: Vec<Frame> = w.frames.lock().unwrap().drain(..).collect();
        for (to, way, f) in now {
            heard += &read(&w, &f).1.to_string();
            to.upgrade().unwrap().link().received(way, f);
        }
        std::thread::sleep(Duration::from_millis(1));
    }
    assert!(heard.contains("\"acct\""));
    let mark = siren_text::web::base64(b"MARK of a token");
    assert!(!heard.contains("MARK") && !heard.contains(&mark[..12]));
}

/// Two PCs that open no port never find each other; the phone both have a way to tells each who the other is.
#[test]
fn a_phone_tells_two_pcs_of_each_other() {
    let w = Arc::<World>::default();
    let (phone, a, b) = (
        w.device("phonephone", "S20"),
        w.device("0000pcpc1", "거실PC"),
        w.device("0000pcpc2", "MY-LAPTOP"),
    );
    *a.connect.lock().unwrap() = "Siren PC (6167)".into();
    *b.connect.lock().unwrap() = "Siren PC (MY-LAPTOP)".into();
    w.wire(&phone, &a);
    w.wire(&phone, &b);
    w.pump();
    let told = |d: &Arc<Device>| {
        let all = d.peer("phonephone").others;
        all.into_iter().map(|f| (f.name, f.spotify_name)).collect::<Vec<_>>()
    };
    let (living, laptop) = (
        ("거실PC".to_owned(), "Siren PC (6167)".to_owned()),
        ("MY-LAPTOP".to_owned(), "Siren PC (MY-LAPTOP)".to_owned()),
    );
    for d in [&a, &b] {
        assert_eq!(told(d), [living.clone(), laptop.clone()]);
        assert_eq!(d.link().now().peers.len(), 1, "known, not in reach");
    }

    // (a player's new name goes on as it is told, and a device that is gone is not passed on)
    *a.connect.lock().unwrap() = "Siren PC (ABCD)".into();
    a.link().state_changed();
    w.pump();
    assert_eq!(told(&b)[0].1, "Siren PC (ABCD)");
    let way = a.ways.lock().unwrap()[0].0;
    phone.link().closed(way);
    w.pump();
    assert_eq!(told(&b), [laptop]);
}

// ---- what the Spotify player here does, told to a device that sees it on Spotify Connect

/// `b`'s own Spotify player has the account's playback and plays `a`.
fn has_the_playback(b: &Device) {
    b.on_spotify.store(true, SeqCst);
    b.plays("spotify:a", "Song a", true);
}

#[test]
fn a_device_says_what_its_spotify_player_does_and_only_when_that_changes() {
    let (w, a, b, _) = three();
    let said = || a.link().says(&b.id);
    assert_eq!(said(), None);
    has_the_playback(&b);
    w.pump();
    // (its quality is not known, which is no reason to say nothing)
    assert_eq!(a.peer(&b.id).sounds, None);
    let word = said().unwrap();
    assert_eq!(
        (&*word.siren, &*word.song, &*word.title, word.playing, word.position_ms),
        ("tabtabtab1", "spotify:a", "Song a", true, 0)
    );
    assert_eq!((word.shuffle, word.repeat, word.volume), (false, Repeat::Off, -1));

    // the song plays on: nothing is sent, and here it is known where it is
    w.ms.fetch_add(7_000, SeqCst);
    b.link().state_changed();
    b.store.update(|s| s.playback.reported_at_ms += 400);
    b.link().state_changed();
    assert!(w.frames.lock().unwrap().is_empty());
    assert_eq!(said().unwrap().position_ms, 7_000);

    // sought, stopped, shuffled, repeated: each is told, with the place as it is then
    b.store.update(|s| {
        (s.playback.position_ms, s.playback.reported_at_ms) = (90_000, 7_000);
        s.playback.seek_mark += 1;
    });
    b.link().state_changed();
    w.pump();
    w.ms.fetch_add(1_000, SeqCst);
    assert_eq!(said().unwrap().position_ms, 91_000);
    b.store.update(|s| {
        (s.playback.position_ms, s.playback.reported_at_ms) = (91_000, 8_000);
        s.playback.playing = false;
        (s.shuffle, s.repeat) = (true, Repeat::One);
    });
    b.link().state_changed();
    w.pump();
    w.ms.fetch_add(5_000, SeqCst);
    let word = said().unwrap();
    assert_eq!((word.playing, word.position_ms), (false, 91_000));
    assert_eq!((word.shuffle, word.repeat), (true, Repeat::One));

    // another source's song, and the playback gone to another device
    b.plays("ytm:abcdefghijk", "Idol", true);
    w.pump();
    assert_eq!(said(), None);
    b.plays("spotify:a", "Song a", true);
    w.pump();
    assert!(said().is_some());
    b.on_spotify.store(false, SeqCst);
    b.link().state_changed();
    w.pump();
    assert_eq!(said(), None);
}

/// The place is told as it is when it is sent, not as it was when the song was begun.
#[test]
fn a_device_that_comes_later_hears_where_the_song_is_now() {
    let w = Arc::<World>::default();
    let (a, b, c) = (
        w.device("phonephone", "S20"),
        w.device("tabtabtab1", "탭 S10+"),
        w.device("foldfold01", "Z Fold6"),
    );
    w.wire(&b, &c);
    has_the_playback(&b);
    w.pump();
    w.ms.fetch_add(40_000, SeqCst);
    w.wire(&a, &b);
    assert_eq!(a.link().says(&b.id).unwrap().position_ms, 40_000);
}

#[test]
fn a_word_counts_as_long_as_its_device_is_heard() {
    let (w, a, b, _) = three();
    has_the_playback(&b);
    w.pump();
    assert_eq!(a.link().says(&b.id).unwrap().good_ms, QUIET_MS);
    w.cut(&b);
    w.ms.fetch_add(QUIET_MS - 1, SeqCst);
    assert_eq!(a.link().says(&b.id).unwrap().good_ms, 1);
    w.ms.fetch_add(1, SeqCst);
    assert_eq!(a.link().says(&b.id), None);
}

#[test]
fn a_version_that_says_nothing_of_it_is_heard_as_before() {
    let old = r#"{"id":"tabtabtab1","name":"PC","form":"PC","title":"Song a","artist":"A","playing":true}"#;
    let p = Peer::read(&siren_text::json::object(old).unwrap()).unwrap();
    assert_eq!((p.plays, &*p.source, p.playing), (None, "", true));
}

#[test]
fn a_device_that_plays_spotify_itself_asks_nothing_when_others_go_on() {
    let (w, a, b, _) = three();
    has_the_playback(&a);
    b.plays("spotify:b", "Song b", true);
    w.pump();
    w.pass(5_000, &[&a]);
    assert_eq!(a.log(), [""; 0]);
}

#[test]
fn songs_of_another_source_there_are_no_reason_to_ask_spotify() {
    let (w, a, b, _) = three();
    a.plays("spotify:x", "Never", false);
    b.plays("ytm:abcdefghijk", "Idol", true);
    w.pump();
    w.pass(5_000, &[&a]);
    a.log();
    for (id, title, playing) in [
        ("ytm:b", "群青", true),
        ("local:7", "비", true),
        ("local:7", "비", false),
    ] {
        b.plays(id, title, playing);
        w.pump();
        w.pass(5_000, &[&a]);
        assert_eq!(a.log(), [""; 0], "{title}");
    }
    b.plays("spotify:b", "Song b", true);
    w.pump();
    w.pass(5_000, &[&a]);
    assert_eq!(a.log(), [r#"ask Spotify ["tabtabtab1"]"#]);
}

#[test]
fn the_volume_of_the_spotify_player_there_is_set_and_told() {
    let (w, a, b, _) = three();
    b.spotify_volume.store(100, SeqCst);
    has_the_playback(&b);
    w.pump();
    let volume = || a.link().says(&b.id).unwrap().volume;
    assert_eq!(volume(), 100);
    assert!(a.link().press(&b.id, spotify::Press::Volume(40)));
    w.pump();
    assert_eq!(b.log(), ["volume 40"]);
    // dragged: told now and then, and as it is in the end
    let mut words = 0;
    for v in (40..100).step_by(5) {
        b.spotify_volume.store(v, SeqCst);
        b.link().state_changed();
        words += w.frames.lock().unwrap().len();
        w.pump();
        w.pass(100, &[&b]);
    }
    assert_eq!(words, 0, "not at once");
    w.pass(300, &[&b]);
    assert_eq!(volume(), 95);
    // (with anything else that is told it goes along)
    b.spotify_volume.store(10, SeqCst);
    b.plays("spotify:b", "Song b", true);
    w.pump();
    assert_eq!(volume(), 10);
    // not for a player that has not the playback
    b.on_spotify.store(false, SeqCst);
    a.link().press(&b.id, spotify::Press::Volume(70));
    w.pump();
    assert_eq!(b.log(), [""; 0]);
}

/// How loud the device playing is, as its remote `a` has it.
fn loud(a: &Device) -> i32 {
    a.link().now().volume
}

/// `a` is the remote of `b`, which is 40 loud.
fn loud_handed(w: &World, a: &Arc<Device>, b: &Arc<Device>) {
    b.volume.store(40, SeqCst);
    handed(w, a, b);
    w.pass(300, &[a, b]);
    a.log();
    b.log();
}

/// The frames that went out meanwhile.
fn sent_in(w: &World, f: impl FnOnce()) -> u64 {
    let before = w.sent.load(SeqCst);
    f();
    w.sent.load(SeqCst) - before
}

#[test]
fn a_remote_is_told_how_loud_the_device_is() {
    let (w, a, b, _) = three();
    a.volume.store(90, SeqCst);
    assert!(!b.link().now().watched);
    loud_handed(&w, &a, &b);
    assert_eq!(loud(&a), 40);
    assert!(b.link().now().watched, "its app is to say when it is another");
    assert!(!a.link().now().watched);
    b.volume.store(55, SeqCst);
    b.link().volume_changed();
    w.pass(300, &[&a, &b]);
    assert_eq!(loud(&a), 55);
    // moved on and on: now and then, and as it is in the end
    let states = sent_in(&w, || {
        for v in 60..70 {
            b.volume.store(v, SeqCst);
            b.link().volume_changed();
            w.pass(10, &[&a, &b]);
        }
        w.pass(300, &[&a, &b]);
    });
    assert!((1..=2).contains(&states), "{states}");
    assert_eq!(loud(&a), 69);
    // (said again, and it is the same)
    let states = sent_in(&w, || {
        b.link().volume_changed();
        w.pass(300, &[&a, &b]);
    });
    assert_eq!(states, 0);
    // nobody's remote any more: there is nobody to tell
    a.link().end_remote(true);
    w.pump();
    assert_eq!(loud(&a), -1);
    assert!(!b.link().now().watched);
    b.volume.store(20, SeqCst);
    let states = sent_in(&w, || {
        b.link().volume_changed();
        w.pass(300, &[&a, &b]);
    });
    assert_eq!(states, 0);
}

#[test]
fn a_remote_sets_the_devices_volume() {
    let (w, a, b, _) = three();
    loud_handed(&w, &a, &b);
    // (it was moved there just before: that word is still on its way)
    b.volume.store(55, SeqCst);
    b.link().volume_changed();
    w.ms.fetch_add(300, SeqCst);
    a.link().far(Far::Volume(30));
    assert_eq!(loud(&a), 30, "at once");
    w.pass(0, &[&a, &b]);
    w.pump();
    assert_eq!(b.log(), ["so loud 30"]);
    assert_eq!(loud(&a), 30, "the word from before moves it no more");
    b.link().volume_changed();
    w.pass(300, &[&a, &b]);
    w.pass(1_000, &[&a, &b]);
    assert_eq!((loud(&a), b.volume.load(SeqCst)), (30, 30));
    // dragged: now and then, and as it is let go
    for v in 31..=60 {
        a.link().far(Far::Volume(v));
        w.pump();
        assert_eq!(loud(&a), v);
        w.pass(20, &[&a, &b]);
    }
    w.pass(300, &[&a, &b]);
    let log = b.log();
    assert!((2..=4).contains(&log.len()), "{log:?}");
    assert_eq!(log.last().unwrap(), "so loud 60");
    // it has steps of its own: what it came to is shown once the finger is off
    b.volume.store(61, SeqCst);
    b.link().volume_changed();
    w.pass(300, &[&a, &b]);
    assert_eq!(loud(&a), 60);
    w.pass(1_000, &[&a, &b]);
    assert_eq!(loud(&a), 61);
    assert_eq!(a.volume.load(SeqCst), -1, "nothing of it is this device's own");
}

#[test]
fn a_device_that_tells_no_volume_shows_none() {
    let (w, a, b, c) = three();
    handed(&w, &a, &b);
    w.pass(300, &[&a, &b]);
    a.log();
    b.log();
    assert_eq!(loud(&a), -1);
    a.link().far(Far::Volume(30));
    w.pump();
    assert_eq!((loud(&a), b.log()), (-1, vec![]), "older: it would not know the word");
    // the song goes on to one that tells it, and back from there
    c.volume.store(80, SeqCst);
    a.link().hand(a.peer(&c.id));
    w.pump();
    c.until("the songs are found", |c| c.store.with(|s| s.track.is_some()));
    w.pump();
    w.pass(300, &[&a, &b, &c]);
    assert_eq!(loud(&a), 80);
    a.link().give_back();
    w.pump();
    assert_eq!(loud(&a), -1, "this device is no remote any more");
}

#[test]
fn the_volume_of_a_lost_device_can_not_be_set_until_it_is_back() {
    let (w, a, b, _) = three();
    loud_handed(&w, &a, &b);
    w.cut(&a);
    w.pass(40_000, &[&a, &b]);
    assert!(a.link().now().lost);
    a.link().far(Far::Volume(10));
    w.pump();
    assert_eq!((loud(&a), b.log()), (-1, vec![]));
    w.mend(&a, &b);
    w.pass(300, &[&a, &b]);
    assert_eq!(loud(&a), 40, "the remote again, by itself");
    a.link().far(Far::Volume(10));
    w.pump();
    assert_eq!(b.log(), ["so loud 10"]);
}

/// Spotify's rules on the device `of`, and Spotify's server, which counts what it is asked.
struct SpotifyServer {
    of: Weak<Device>,
    /// What plays on the account, as the server knows it.
    answer: Mutex<Option<spotify::Heard>>,
    due: Mutex<Vec<(i64, u64)>>,
    asked: AtomicU64,
}

impl siren_play::Settings for SpotifyServer {
    fn text(&self, _: &str) -> Option<String> {
        None
    }
    fn flag(&self, _: &str, or: bool) -> bool {
        or
    }
    fn int(&self, _: &str, or: i32) -> i32 {
        or
    }
    fn long(&self, _: &str, or: i64) -> i64 {
        or
    }
    fn keep(&self, _: Vec<siren_play::Setting>) {}
}

impl spotify::SpotifyShell for SpotifyServer {
    fn clock(&self) -> i64 {
        self.of.upgrade().unwrap().world.ms.load(SeqCst)
    }
    fn work(&self, token: u64) {
        self.later(0, token);
    }
    fn later(&self, ms: i64, token: u64) {
        let at = self.clock() + ms;
        self.due.lock().unwrap().push((at, token));
    }
    fn player(&self, _: bool) -> Option<Option<spotify::Heard>> {
        self.asked.fetch_add(1, SeqCst);
        Some(self.answer.lock().unwrap().clone())
    }
    fn devices(&self) -> Vec<spotify::Device> {
        Vec::new()
    }
    fn send(&self, method: &str, path: &str, _: Option<&str>) -> Option<spotify::Refusal> {
        panic!("{method} {path}")
    }
    fn page(&self) -> spotify::Page {
        spotify::Page::default()
    }
    fn page_error(&self) -> String {
        String::new()
    }
    fn own_name(&self) -> String {
        "Siren (S20)".into()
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
    fn page_switch(&self, _: bool, _: &str, _: u64) {}
    fn page_fade(&self, _: f32, _: i32, _: &str) {}
    fn page_full_level(&self) {}
    fn page_wake(&self) {}
    fn page_restart(&self) {}
    fn page_ask(&self) {}
    fn session(&self) -> spotify::Session {
        spotify::Session::default()
    }
    fn session_press(&self, _: spotify::Press) -> bool {
        false
    }
    fn owner_press(&self, _: &spotify::Device, what: spotify::Press) -> spotify::OwnerTook {
        let a = self.of.upgrade().unwrap();
        match a.link().press("tabtabtab1", what) {
            true => spotify::OwnerTook::Took,
            false => spotify::OwnerTook::Unreachable,
        }
    }
    fn owner_says(&self, _: &spotify::Device) -> Option<spotify::OwnerWord> {
        self.of.upgrade().unwrap().link().says("tabtabtab1")
    }
    fn say(&self, p: spotify::Problem) {
        panic!("{p:?}")
    }
    fn refused(&self, _: u64) {}
    fn log(&self, _: String) {}
    fn note(&self, _: String) {}
    fn trace(&self, _: String, _: Option<bool>, _: Option<i64>, _: &str) {}
}

/// `a` shows what `b` plays, by Spotify's rules and over a real link.
struct Follows {
    w: Arc<World>,
    a: Arc<Device>,
    b: Arc<Device>,
    server: Arc<SpotifyServer>,
    spotify: Arc<spotify::Spotify>,
    look: AtomicI64,
}

impl Follows {
    fn new() -> Self {
        let (w, a, b, _) = three();
        let server = Arc::new(SpotifyServer {
            of: Arc::downgrade(&a),
            answer: Mutex::default(),
            due: Mutex::default(),
            asked: AtomicU64::new(0),
        });
        let spotify = spotify::Spotify::new(server.clone(), a.store.clone(), "Siren".into());
        has_the_playback(&b);
        w.pump();
        let f = Self {
            w,
            a,
            b,
            server,
            spotify,
            look: AtomicI64::new(0),
        };
        f.hears("a", 0);
        f.spotify.refresh(true);
        f.pass(1_000);
        assert_eq!(f.a.title(), "Song a");
        // (both are looked at; `a` has the song from Spotify already and does not follow over the link too)
        *f.b.spotify_id.lock().unwrap() = "speaker1".into();
        f.b.link().state_changed();
        f.w.pump();
        for d in [&f.a, &f.b] {
            d.on_screen.store(true, SeqCst);
        }
        f.asked();
        f
    }

    /// Spotify's server hears what `b` plays now.
    fn hears(&self, song: &str, position_ms: i64) {
        let mut track = self.b.store.get().track.unwrap();
        track.id = format!("spotify:{song}");
        track.title = format!("Song {song}");
        *self.server.answer.lock().unwrap() = Some(spotify::Heard {
            track: Some(track),
            playing: self.b.store.get().playback.playing,
            position_ms,
            shuffle: false,
            repeat: Repeat::Off,
            context_uri: None,
            device: Some(spotify::Device {
                id: "speaker1".into(),
                name: "Siren PC".into(),
                kind: "Speaker".into(),
                active: true,
                restricted: false,
                volume: 100,
            }),
        });
    }

    fn asked(&self) -> u64 {
        self.server.asked.swap(0, SeqCst)
    }

    /// The screen of `a` looks when it is due, and hears every word of `b`'s at once, as the app has it.
    fn pass(&self, ms: i64) {
        let until = self.w.ms.load(SeqCst) + ms;
        loop {
            let now = self.w.ms.load(SeqCst);
            // (over the Wi-Fi each device hears a word every so often; this one means nothing to a player that has no playback)
            if now % siren_link::hub::TICK_MS < 100 {
                self.b.link().press(&self.a.id, spotify::Press::Next);
            }
            self.w.pump();
            self.spotify.owner_spoke();
            let due: Vec<_> = self.server.due.lock().unwrap().extract_if(.., |d| d.0 <= now).collect();
            for (_, token) in due {
                self.spotify.run(token);
            }
            if now >= self.look.load(SeqCst) {
                self.spotify.look(false);
                self.look.store(now + self.spotify.poll_ms(), SeqCst);
            }
            if now >= until {
                break;
            }
            self.w.pass(100, &[&self.a, &self.b]);
        }
    }

    fn bar(&self) -> i64 {
        let now = self.w.ms.load(SeqCst);
        self.a.store.with(|s| s.playback.position_at(now))
    }
}

#[test]
fn a_song_on_another_siren_takes_one_request_and_its_buttons_none() {
    let f = Follows::new();
    f.pass(60_000);
    // pressed on `a`, done by `b`
    f.spotify.toggle();
    f.pass(100);
    assert!(!f.b.store.get().playback.playing && !f.a.store.get().playback.playing);
    f.pass(120_000);
    f.spotify.toggle();
    f.pass(100);
    // pressed on `b` itself
    f.b.store.update(|s| {
        s.playback.position_ms = 150_000;
        s.playback.reported_at_ms = f.w.ms.load(SeqCst);
        s.playback.seek_mark += 1;
    });
    f.b.link().state_changed();
    f.pass(1_000);
    assert_eq!(f.bar(), 151_000);
    assert_eq!(f.asked(), 0);

    f.b.plays("spotify:b", "Song b", true);
    f.b.store.update(|s| s.playback.position_ms = 0);
    f.hears("b", 500);
    f.pass(60_000);
    assert_eq!((f.a.title(), f.asked()), ("Song b".into(), 1));
}

#[test]
fn a_link_that_falls_silent_brings_the_questions_back() {
    let f = Follows::new();
    f.w.cut(&f.b);
    f.hears("c", 1_000);
    f.pass(QUIET_MS - 3_000);
    assert_eq!(f.asked(), 0);
    f.pass(4_000);
    assert_eq!((f.asked(), f.a.title()), (1, "Song c".into()));
}

// ---- "다음에 재생" and "대기열에 추가" of a remote

fn of_spotify(id: &str, title: &str) -> Entry {
    Entry {
        source: "spotify".into(),
        id: id.into(),
        uri: format!("spotify:track:{id}"),
        title: title.into(),
        artist: "YOASOBI".into(),
        duration_ms: 200_000,
        ..Entry::default()
    }
}

/// A song of YouTube Music and one of Spotify's.
fn two_sources() -> Vec<Entry> {
    vec![
        entry_of(&ytm("ccdefghijk1", "Mirror Ball", 200_000)),
        of_spotify("4uLU6hMCjMI75M1A2tKUQC", "Tabun"),
    ]
}

#[test]
fn songs_a_remote_adds_go_into_the_queue_of_the_device_playing() {
    let (w, a, b, _) = three();
    handed(&w, &a, &b);
    a.log();
    b.log();
    a.link().far(Far::Add {
        songs: two_sources(),
        next: true,
    });
    assert!(says(&a).is_empty(), "nothing is said before the answer");
    w.pump();
    assert_eq!(b.log(), [r#"add next ["Mirror Ball", "Tabun"]"#]);
    assert_eq!(says(&a), ["say Added(true)"]);
    assert!(a.link().is_remote(), "and nothing else changed");

    a.link().far(Far::Add {
        songs: two_sources()[..1].to_vec(),
        next: false,
    });
    w.pump();
    assert_eq!(b.log(), [r#"add last ["Mirror Ball"]"#]);
    assert_eq!(says(&a), ["say Added(false)"]);
    // no answer is waited for any more
    w.pass(3 * ADD_ANSWER_MS, &[&a, &b]);
    assert!(says(&a).is_empty());
}

#[test]
fn an_older_siren_is_not_asked_to_add_and_that_is_said() {
    let (w, a, _b, _c) = three();
    let (mut there, _) = by_hand(&w, &a);
    a.log();
    a.link().far(Far::Add {
        songs: two_sources(),
        next: true,
    });
    let heard = there.talks(&w, &a);
    assert!(
        !heard.iter().any(|h| matches!(h, Heard::Add { .. })),
        "nothing went: {heard:?}"
    );
    assert_eq!(says(&a), [r#"say NeedsNew("")"#], "(a hub by hand tells no name)");
    // and the buttons work as before
    assert_eq!(there.hears(&w, &a, Far::Next).0, "next");
}

#[test]
fn an_add_that_arrives_twice_adds_once() {
    let (w, _a, b, _c) = three();
    b.plays_phone();
    // (a hub by hand, to say the same asking twice)
    let mut remote = Old::of(&w, &b);
    remote.hub.watch(&b.id, true, remote.now(&w));
    remote.talks(&w, &b);
    b.log();
    let songs: Vec<Song> = siren_link::session::songs_of(&two_sources());
    let mut answers = Vec::new();
    for _ in 0..2 {
        remote.hub.add(&b.id, "abcdefghijkl.a1.0", &songs, true, remote.now(&w));
        answers.extend(remote.talks(&w, &b).into_iter().filter_map(|h| match h {
            Heard::Added { id, ok, .. } => Some((id, ok)),
            _ => None,
        }));
    }
    assert_eq!(b.log(), [r#"add next ["Mirror Ball", "Tabun"]"#], "once");
    let yes = ("abcdefghijkl.a1.0".to_owned(), true);
    assert_eq!(answers, [yes.clone(), yes], "and answered both times");

    // another asking is another
    remote
        .hub
        .add(&b.id, "abcdefghijkl.a2.0", &songs[..1], false, remote.now(&w));
    remote.talks(&w, &b);
    assert_eq!(b.log(), [r#"add last ["Mirror Ball"]"#]);
}

#[test]
fn an_add_without_an_answer_is_said_to_have_failed() {
    let (w, a, b, _) = three();
    handed(&w, &a, &b);
    a.log();
    b.log();
    w.cut(&b);
    a.link().far(Far::Add {
        songs: two_sources(),
        next: false,
    });
    w.pass(ADD_ANSWER_MS, &[&a]);
    assert!(says(&a).is_empty(), "sent once more first");
    w.pass(ADD_ANSWER_MS, &[&a]);
    assert_eq!(says(&a), [r#"say NotAdded("탭 S10+")"#]);
    assert!(b.log().is_empty());
}

#[test]
fn a_long_list_added_goes_in_parts_and_in_its_order() {
    let (w, a, b, _) = three();
    handed(&w, &a, &b);
    a.log();
    b.log();
    a.link().far(Far::Add {
        songs: numbered(0..450).iter().map(entry_of).collect(),
        next: true,
    });
    w.pump();
    let parts = b.log();
    let of = |i: usize| (parts[i].starts_with("add next"), parts[i].matches("No. ").count());
    assert_eq!(parts.len(), 3);
    assert_eq!((of(0), of(1), of(2)), ((true, 200), (false, 200), (false, 50)));
    assert!(parts[1].contains(r#"["No. 200""#) && parts[2].contains(r#"["No. 400""#));
    assert_eq!(says(&a), ["say Added(true)"]);
}

/// A list started on a remote whose device was lost and is in reach again, with no song of its own: it plays over there,
/// as the device shown, and nothing starts on the device in hand (user 01-02 "플리 안을 누르면 … 조작 기기에서 곡이 처 나오고").
#[test]
fn a_pick_on_a_remote_whose_device_is_back_without_a_song_plays_there() {
    let (w, a, b, _) = three();
    lost(&w, &a, &b);
    *b.queue.lock().unwrap() = Queue::Spotify;
    b.store.update(|s| {
        s.track = None;
        s.playback.playing = false;
    });
    b.link().state_changed();
    w.mend(&a, &b);
    w.pass(5_000, &[&a, &b]);
    assert!(a.link().now().lost && a.link().is_remote());
    a.log();
    b.log();
    a.link().far(Far::Phone {
        list: vec![ytm("abcdefghijk", "Idol", 213_000), ytm("bbcdefghijk", "群青", 248_000)],
        index: 1,
        key: None,
        title: None,
        shuffled: false,
    });
    w.pump();
    looked(&w, &b, "phone");
    assert_eq!(b.log(), ["phone 1/2 None"]);
    assert!(a.link().is_remote() && !a.link().now().lost);
    assert!(a.log().iter().all(|l| l == "empty"), "nothing plays in the hand");

    // and gone for good: it plays here, and that is said
    w.pass(60_000, &[&a, &b]);
    w.cut(&b);
    w.pass(QUIET_MS + STATE_EVERY_MS + 5_000, &[&a]);
    assert!(a.link().now().lost);
    a.log();
    a.link().far(Far::Phone {
        list: vec![ytm("abcdefghijk", "Idol", 213_000)],
        index: 0,
        key: None,
        title: None,
        shuffled: false,
    });
    w.pump();
    looked(&w, &a, "phone");
    let said = a.log();
    assert!(said.contains(&"say CameBack(\"탭 S10+\")".to_owned()), "{said:?}");
    assert!(!a.link().is_remote());
}

/// A song picked by hand on a remote that can't be played over there is said so, and no other song starts in its place
/// (user 01-02 "플리 재생을 누르면 … 랜덤노래"); a list's play button goes on to its first song that can.
#[test]
fn a_song_picked_by_hand_on_a_remote_is_never_another_one() {
    let (w, a, b, _) = three();
    handed(&w, &a, &b);
    a.log();
    b.log();
    for d in [&a, &b] {
        d.record.lock().unwrap().clear();
    }
    let list = || {
        vec![
            file(4, "song4", "nobody", 200_000),
            file(5, "song5", "nobody", 200_000),
            ytm("bbcdefghijk", "群青", 248_000),
        ]
    };
    let pick = |index: i32, shuffled: bool| {
        a.link().far(Far::Phone {
            list: list(),
            index,
            key: None,
            title: None,
            shuffled,
        })
    };
    pick(1, false);
    w.pump();
    b.until("it is looked for", |b| !b.record.lock().unwrap().is_empty());
    w.pass(250, &[&a, &b]);
    assert_eq!(a.log(), ["say NotThere(\"탭 S10+\")"]);
    assert!(b.log().is_empty(), "nothing starts, nothing is said there");
    assert!(
        b.store.with(|s| s.is_on("ytm:abcdefghijk") && s.playback.playing),
        "what played plays on"
    );
    assert!(a.link().is_remote());
    // and the self-test's record tells each step: what was picked, where it went, what came of it
    let told = |d: &Device| std::mem::take(&mut *d.record.lock().unwrap());
    assert_eq!(
        told(&a),
        [
            "link pick \"song5\" (local) row 2 of 3: sent to tabt",
            "link pick \"song5\" (local) row 2 of 3: tabt says it can't play it"
        ]
    );
    assert_eq!(
        told(&b),
        ["link a remote's pick \"song5\" (local) row 2 of 3: its song can't play here, refused"]
    );

    // the play button
    pick(0, false);
    w.pump();
    looked(&w, &b, "phone");
    assert!(b.store.with(|s| s.is_on("ytm:bbcdefghijk")));
    assert!(says(&a).is_empty());
    assert_eq!(says(&b), ["say Missing(2)"]);
    assert_eq!(told(&a), ["link pick \"song4\" (local) row 1 of 3: sent to tabt"]);
    assert_eq!(
        told(&b),
        [
            "link a remote's pick \"song4\" (local) row 1 of 3: begins row 3 \"群青\" as ytm:bbcdefghijk, 2 can't play here"
        ]
    );
}

/// A remote that has none of the files plays the other device's own files there: a row of the list and its play button,
/// in the order they have and in a random one. The remote does not ask whether it could play them itself.
#[test]
fn a_remote_without_the_files_plays_the_other_devices_own_files_there() {
    let (w, a, b, _) = three();
    has_its_own(&b);
    w.pump();
    a.link().attach(a.peer(&b.id));
    w.pass(250, &[&a, &b]);
    a.log();
    b.log();
    let e = |id: String| {
        Arc::new(Entry {
            source: "local".into(),
            title: format!("song{}", id.rsplit('.').next().unwrap()),
            artist: "nobody".into(),
            duration_ms: 200_000,
            dev: b.id.clone(),
            id,
            ..Entry::default()
        })
    };
    // (as the list is kept on the device whose files they are, and as a row of another device's file is played)
    for form in [
        |_: &str, i: i32| i.to_string(),
        |dev: &str, i: i32| format!("net.link.{dev}.{i}"),
    ] {
        let p = Playlist {
            id: "p1".into(),
            name: "괴수의 꽃노래".into(),
            tracks: (1..=3).map(|i| e(form(&b.id, i))).collect(),
            ..Playlist::default()
        };
        for (index, shuffled) in [(2, false), (0, false), (1, true)] {
            assert!(a.link().play_shared(p.clone(), index, shuffled));
            w.pump();
            looked(&w, &b, "shared");
            let want = if shuffled { 0 } else { index };
            assert_eq!(b.log(), [format!("shared link.p1 {want}/3 at 0")]);
            assert!(says(&a).is_empty() && a.link().is_remote());
        }
    }
    assert!(a.log().iter().all(|l| l == "empty"), "nothing plays in the hand");
}

// ---- the user's devices follow one playback

/// What sounds is a device's own.
fn sounds(d: &Device) -> bool {
    !d.link().is_remote() && d.store.with(|s| s.playback.playing && !s.output.remote())
}

/// `d` is the remote of `of` and shows its song.
fn follows(d: &Device, of: &Device) {
    let on = d.link().now().remote.map(|p| p.id);
    assert_eq!(on.as_deref(), Some(&*of.id), "{} is the remote", d.name);
    // (a file's id says there whose it is)
    let on = |d: &Device| {
        d.store
            .with(|s| Some(s.track.as_ref()?.id.rsplit([':', '.']).next()?.to_owned()))
    };
    assert_eq!(on(d), on(of), "{} shows it", d.name);
    assert!(!sounds(d), "{} is silent", d.name);
}

/// Three devices, all looked at.
fn looked_at() -> (Arc<World>, Arc<Device>, Arc<Device>, Arc<Device>) {
    let all = three();
    for d in [&all.1, &all.2, &all.3] {
        d.on_screen.store(true, SeqCst);
    }
    all
}

/// What the user of `d` taps in a list: the song (`local`, `ytm` or `spotify`) plays where the app has it play.
fn taps(w: &World, d: &Arc<Device>, source: &str, title: &str) {
    let far = d.link().is_remote();
    d.on_spotify.store(source == "spotify" && !far, SeqCst);
    let song = match source {
        "local" => file(7, title, "A", 200_000),
        _ => ytm(&format!("{title:_<11}"), title, 200_000),
    };
    if source == "local" {
        *d.library.lock().unwrap() = vec![song.clone()];
    }
    if source == "spotify" && far {
        d.link().far(Far::Spotify {
            context: None,
            uris: vec![format!("spotify:track:{title}")],
            index: 0,
        });
    } else if far {
        d.link().far(Far::Phone {
            list: vec![song],
            index: 0,
            key: None,
            title: None,
            shuffled: false,
        });
    } else {
        d.starts.fetch_add(1, SeqCst);
        match source {
            "spotify" => d.plays_spotify(&[title.to_owned()], 0, "", &[]),
            _ => d.plays_songs(vec![song], 0),
        }
    }
    if far && !d.link().is_remote() {
        d.on_spotify.store(source == "spotify", SeqCst);
        d.link().state_changed();
    }
    w.pump();
}

/// Time for the words of all to go round.
fn settles(w: &World, all: &[&Arc<Device>]) {
    for _ in 0..4 {
        all.iter().for_each(|d| d.until("looked up", |_| true));
        w.works();
        w.pump();
        w.pass(1_000, all);
    }
}

/// `on` has the playback and the others follow it. `log`s are read, and none of the others started anything.
fn one_playback(w: &World, on: &Arc<Device>, all: &[&Arc<Device>], what: &str) {
    settles(w, all);
    assert!(sounds(on), "{what}: {} sounds", on.name);
    for d in all.iter().filter(|d| d.id != on.id) {
        follows(d, on);
        let started = ["phone", "spotify", "list", "shared", "radio", "Toggle"];
        let log = d.log();
        let is = |l: &&String| started.iter().any(|s| l.starts_with(s));
        assert!(
            !log.iter().any(|l| is(&l)),
            "{what}: {} starts nothing: {log:?}",
            d.name
        );
    }
    on.log();
}

/// USER 01-02: "탭에서 로컬 틀다 잠깐 폰으로 스포티 가면 같이 따라올것이지 왜 지 혼자 남아있냐고".
#[test]
fn a_tablet_on_its_own_song_follows_the_phone_that_starts_spotify() {
    for phone_looked_at in [false, true] {
        let (w, phone, tab, fold) = three();
        phone.on_screen.store(phone_looked_at, SeqCst);
        tab.plays_songs(vec![file(7, "비", "A", 200_000), file(8, "눈", "A", 200_000)], 0);
        w.pump();
        w.pass(5_000, &[&phone, &tab, &fold]);
        assert_eq!(phone.link().is_remote(), phone_looked_at);
        taps(&w, &phone, "spotify", "s1");
        one_playback(&w, &phone, &[&phone, &tab], "spotify");
        assert_eq!(tab.link().now().kept, "비");
        assert!(tab.link().now().by_itself);

        // ⏯ on the tablet is the phone's
        tab.link().far(Far::Toggle);
        w.pump();
        assert!(!phone.store.get().playback.playing);
        tab.link().far(Far::Toggle);
        w.pump();
        settles(&w, &[&phone, &tab]);
        assert!(sounds(&phone));
        follows(&tab, &phone);
    }
}

/// Whatever the sources are, and whichever way round.
#[test]
fn every_device_follows_the_one_that_began_last() {
    let sources = ["local", "ytm", "spotify"];
    for (one, two) in sources.iter().flat_map(|a| sources.iter().map(move |b| (*a, *b))) {
        // (the second device is in a pocket until its user takes it out and starts the song: it is no remote then)
        let (w, a, b, c) = looked_at();
        b.on_screen.store(false, SeqCst);
        let all = [&a, &b, &c];
        taps(&w, &a, one, "one");
        settles(&w, &all);
        assert!(!b.link().is_remote());
        follows(&c, &a);
        taps(&w, &b, two, "two");
        b.on_screen.store(true, SeqCst);
        one_playback(&w, &b, &all, &format!("{one} then {two}"));
        // and on to the third
        c.link().end_remote(true);
        taps(&w, &c, one, "three");
        one_playback(&w, &c, &all, &format!("{two} then {one}"));
    }
}

/// Both are tapped within a moment: the one tapped last has not heard of the other yet, and its own song still loads when it
/// does. That song is what the user wants; only when it never comes is the other one followed.
#[test]
fn what_still_loads_here_is_not_put_away_for_what_began_before() {
    for comes in [true, false] {
        let (w, a, b, _c) = looked_at();
        b.starts.fetch_add(1, SeqCst);
        taps(&w, &a, "local", "one");
        assert!(!b.link().is_remote());
        w.pass(2_000, &[&a, &b]);
        w.pump();
        assert!(!b.link().is_remote());
        if comes {
            b.plays_songs(vec![file(7, "two", "A", 200_000)], 0);
            w.pump();
            one_playback(&w, &b, &[&a, &b], "the one tapped last");
        } else {
            w.pass(30_000, &[&a, &b]);
            settles(&w, &[&a, &b]);
            follows(&b, &a);
        }
    }
}

/// A new song tapped on a device that follows one: there when Spotify plays there or the device was picked, else here, where
/// it played before the devices followed each other.
#[test]
fn a_new_play_of_one_that_follows() {
    for (there, tapped, picked, here) in [
        ("local", "spotify", false, true),
        ("local", "ytm", false, true),
        ("ytm", "local", false, true),
        ("spotify", "local", false, false),
        ("spotify", "spotify", false, false),
        ("local", "spotify", true, false),
    ] {
        let (w, a, b, _c) = looked_at();
        taps(&w, &b, there, "there");
        settles(&w, &[&a, &b]);
        follows(&a, &b);
        if picked {
            a.link().attach(a.peer(&b.id));
            w.pump();
        }
        a.log();
        b.log();
        // (the other device has that file too)
        *b.library.lock().unwrap() = vec![file(7, "tapped", "A", 200_000)];
        taps(&w, &a, tapped, "tapped");
        let on = if here { &a } else { &b };
        let what = format!("{tapped} over {there}, picked: {picked}");
        on.until(&what, |d| d.log.lock().unwrap().iter().any(|l| l.contains("0/1")));
        settles(&w, &[&a, &b]);
        assert!(sounds(on), "{what}");
        follows(if here { &b } else { &a }, on);
    }
}

/// Opened later, and out of reach for a while.
#[test]
fn one_that_was_away_follows_when_it_is_back() {
    let (w, a, b, c) = three();
    taps(&w, &a, "ytm", "one");
    w.pass(300_000, &[&a, &b, &c]);
    assert!(!c.link().is_remote(), "nobody looks");
    c.on_screen.store(true, SeqCst);
    c.link().start();
    w.pump();
    one_playback(&w, &a, &[&a, &c], "opened");

    // the Wi-Fi of the remote goes and comes back: silent all the while, and the other plays on
    c.until("", |_| true);
    w.cut(&c);
    w.pass(QUIET_MS + STATE_EVERY_MS, &[&a, &b, &c]);
    assert!(c.link().now().lost && !sounds(&c) && sounds(&a));
    a.plays_songs(vec![ytm("laterlater1", "later", 200_000)], 0);
    w.mend(&a, &c);
    one_playback(&w, &a, &[&a, &c], "back");
}

/// Both play when they come into reach of each other: what began a moment ago is followed, for its app was opened for it;
/// what plays since long ago stops nothing.
#[test]
fn what_sounds_here_gives_way_only_to_what_has_just_begun() {
    for (ago, follow) in [(10_000, true), (120_000, false)] {
        let (w, a, b, _c) = three();
        let ways = [(&a, a.way_of(&b)), (&b, b.way_of(&a))];
        w.cut(&b);
        ways.iter().for_each(|(d, way)| d.link().closed(*way));
        taps(&w, &a, "local", "one");
        w.pass(600_000, &[&a, &b]);
        taps(&w, &b, "spotify", "two");
        w.pass(ago, &[&a, &b]);
        w.mend(&a, &b);
        settles(&w, &[&a, &b]);
        assert!(sounds(&b));
        assert_eq!(sounds(&a), !follow, "{ago}");
        // (and not later either, without a new beginning)
        b.plays("spotify:another", "another", true);
        settles(&w, &[&a, &b]);
        assert_eq!(sounds(&a), !follow);
        // a new one is heard at once
        taps(&w, &b, "ytm", "three");
        one_playback(&w, &b, &[&a, &b], "three");
    }
}

/// Both begin before they hear of each other, with clocks far apart: one goes on, and it stays so.
#[test]
fn two_that_begin_at_once_end_with_one() {
    for skew in [0, 300_000, -300_000] {
        let (w, a, b, c) = looked_at();
        b.skew.store(skew, SeqCst);
        for d in [&a, &b] {
            d.starts.fetch_add(1, SeqCst);
            d.plays_songs(vec![file(7, &d.name.clone(), "A", 200_000)], 0);
        }
        w.pump();
        settles(&w, &[&a, &b, &c]);
        let on = if sounds(&a) { &a } else { &b };
        one_playback(&w, on, &[&a, &b, &c], "at once");
        w.pass(120_000, &[&a, &b, &c]);
        one_playback(&w, on, &[&a, &b, &c], "and stays");
        // whichever begins next has it, its clock ahead or behind
        for d in [&a, &b, &a] {
            if d.link().is_remote() {
                d.link().end_remote(true);
            }
            taps(&w, d, "ytm", "next");
            one_playback(&w, d, &[&a, &b, &c], "the next");
        }
    }
}

/// The playback does not go back and forth: the next songs, a slow network, a pause and ▶ are all the same device's.
#[test]
fn the_playback_stays_where_it_is() {
    let (w, a, b, c) = looked_at();
    let all = [&a, &b, &c];
    taps(&w, &b, "local", "mine");
    settles(&w, &all);
    a.link().end_remote(true);
    taps(&w, &a, "spotify", "one");
    one_playback(&w, &a, &all, "begins");
    let moved = a.link().now().trail.len();
    for i in 0..5 {
        a.plays(&format!("spotify:n{i}"), &format!("n{i}"), false);
        w.pass(if i % 2 == 0 { 1_000 } else { 20_000 }, &all);
        a.plays(&format!("spotify:n{i}"), &format!("n{i}"), true);
        one_playback(&w, &a, &all, "goes on");
        b.link().far(Far::Toggle);
        w.pump();
        w.pass(5_000, &all);
        b.link().far(Far::Toggle);
        w.pump();
        one_playback(&w, &a, &all, "paused from the tablet");
    }
    let trail = |d: &Device| d.link().now().trail;
    assert!(
        trail(&a)[moved..].iter().all(|l| l.contains("began here")),
        "{:?}",
        trail(&a)
    );
    assert_eq!(
        trail(&b).iter().filter(|l| l.contains("follows")).count(),
        1,
        "{:?}",
        trail(&b)
    );
}

/// What played on the tablet stands there again, paused, when nothing sounds on the phone for a while, or as soon as its user
/// wants it.
#[test]
fn what_played_before_comes_back() {
    let begun = || {
        let (w, a, b, _c) = three();
        b.plays_songs(vec![file(7, "비", "A", 200_000), file(8, "눈", "A", 200_000)], 1);
        w.pump();
        w.pass(42_000, &[&a, &b]);
        taps(&w, &a, "spotify", "one");
        one_playback(&w, &a, &[&a, &b], "begins");
        assert_eq!(b.link().now().kept, "눈");
        (w, a, b)
    };
    let stands = |b: &Device| {
        let s = b.store.get();
        assert_eq!((b.title(), s.playback.position_ms / 1_000), ("눈".into(), 42));
        assert_eq!(b.has(), (vec!["비".to_owned(), "눈".into()], 1));
        assert!(!b.link().is_remote() && b.link().now().kept.is_empty());
    };
    // the phone plays for an hour: the tablet stays its remote. It is paused, and a pause is not the end
    let (w, a, b) = begun();
    w.pass(3_600_000, &[&a, &b]);
    follows(&b, &a);
    a.plays("spotify:one", "", false);
    w.pass(link::UNFOLLOW_MS - 5_000, &[&a, &b]);
    assert!(b.link().is_remote());
    a.plays("spotify:one", "", true);
    w.pass(link::UNFOLLOW_MS, &[&a, &b]);
    assert!(b.link().is_remote());
    a.plays("spotify:one", "", false);
    w.pass(link::UNFOLLOW_MS + 5_000, &[&a, &b]);
    stands(&b);
    assert!(!sounds(&b), "by itself it does not sound");

    // the phone leaves
    let (w, a, b) = begun();
    w.cut(&a);
    w.pass(QUIET_MS + STATE_EVERY_MS + link::UNFOLLOW_MS, &[&b]);
    stands(&b);

    // ▶ of its own song: the phone is silent then
    let (w, a, b) = begun();
    a.on_screen.store(true, SeqCst);
    b.link().own_again();
    w.pump();
    assert_eq!((b.title(), sounds(&b)), ("눈".into(), true));
    settles(&w, &[&a, &b]);
    follows(&a, &b);
}

/// The user's word holds: a remote ended by hand is not taken up again for the same playback, but for the next one.
#[test]
fn what_the_user_ended_is_not_followed_again() {
    let (w, a, b, _c) = looked_at();
    taps(&w, &a, "ytm", "one");
    one_playback(&w, &a, &[&a, &b], "begins");
    b.link().end_remote(true);
    w.pass(60_000, &[&a, &b]);
    a.plays("ytm:two", "two", true);
    settles(&w, &[&a, &b]);
    assert!(!b.link().is_remote());
    taps(&w, &a, "local", "three");
    one_playback(&w, &a, &[&a, &b], "the next");
}

/// What is shown of another device is no beginning of this one's, by the link or by Spotify.
#[test]
fn a_song_of_another_device_begins_nothing() {
    let (w, a, b, _c) = three();
    taps(&w, &a, "local", "one");
    w.pass(5_000, &[&a, &b]);
    b.on_spotify.store(false, SeqCst);
    b.store.update(|s| {
        s.output = Output {
            id: "tv".into(),
            name: "거실".into(),
            kind: OutputKind::Connect,
            form: "Speaker".into(),
        }
    });
    b.plays("spotify:1", "Lemon", true);
    settles(&w, &[&a, &b]);
    assert!(sounds(&a) && !a.link().is_remote());
    assert_eq!(a.peer(&b.id).began, Some(0));
    b.on_screen.store(true, SeqCst);
    b.link().start();
    settles(&w, &[&a, &b]);
    assert!(!b.link().is_remote(), "the speaker stays in its hand");
}

/// Spotify's own app has this device play while it follows another one: the sound is here, and the other follows it.
#[test]
fn spotify_started_here_from_its_own_app_ends_the_remote() {
    let (w, a, b, c) = looked_at();
    taps(&w, &a, "local", "one");
    settles(&w, &[&a, &b, &c]);
    b.link().spotify_came();
    w.pump();
    one_playback(&w, &b, &[&a, &b, &c], "cast");
}

/// A call holds the phone's song; the tablet begins meanwhile, and the end of the call starts nothing.
#[test]
fn the_end_of_a_call_does_not_take_the_playback_back() {
    let (w, a, b, _c) = three();
    taps(&w, &a, "local", "one");
    settles(&w, &[&a, &b]);
    a.resumes.store(true, SeqCst);
    a.plays("local:7", "one", false);
    w.pass(5_000, &[&a, &b]);
    taps(&w, &b, "ytm", "two");
    settles(&w, &[&a, &b]);
    assert!(sounds(&b) && !a.resumes.load(SeqCst));
}

/// With a Siren of before, which says nothing of what it begins.
#[test]
fn a_siren_of_before_is_followed_and_told_to_stop() {
    let says = |old: &mut Old, w: &World, a: &Arc<Device>, source: &str, playing: bool| {
        let now = old.now(w);
        let me = Peer {
            id: old.device.id.clone(),
            name: "Old".into(),
            title: "its song".into(),
            source: source.into(),
            playing,
            ..Peer::default()
        };
        old.hub.set_me(me, now);
        old.talks(w, a)
    };
    let w = Arc::<World>::default();
    let a = w.device("phonephone", "S20");
    a.allowed.store(true, SeqCst);
    *a.secret.lock().unwrap() = None;
    a.link().carry(Arc::new(Of(Arc::downgrade(&a))), SECRET.to_vec());
    let mut old = Old::of(&w, &a);
    says(&mut old, &w, &a, "", false);
    taps(&w, &a, "local", "one");
    old.talks(&w, &a);
    w.pass(5_000, &[&a]);
    // it begins: followed, and stays so at its next songs
    says(&mut old, &w, &a, "ytm", true);
    assert!(a.link().is_remote() && !sounds(&a));
    assert_eq!(a.link().now().kept, "one");
    says(&mut old, &w, &a, "ytm", false);
    w.pass(1_000, &[&a]);
    says(&mut old, &w, &a, "ytm", true);
    assert!(a.link().is_remote());
    // this one begins: that one is told to stop
    a.link().end_remote(true);
    old.talks(&w, &a);
    a.starts.fetch_add(1, SeqCst);
    a.plays_phone();
    let heard = old.talks(&w, &a);
    let yields = heard
        .iter()
        .filter(|h| matches!(h, Heard::Cmd { cmd, .. } if cmd == "yield"));
    assert_eq!(yields.count(), 1, "{heard:?}");
}

/// A song picked on a remote whose file is on a third device that is away: the remote names that one, not the one playing.
#[test]
fn a_remote_says_which_device_a_song_it_picked_is_on_when_that_is_away() {
    let (w, a, b, c) = three();
    handed(&w, &a, &b);
    let e = |n: i32, dev: &str| {
        Arc::new(Entry {
            source: "local".into(),
            id: format!("net.link.{dev}.{n}"),
            title: format!("song{n}"),
            artist: "nobody".into(),
            duration_ms: 200_000,
            dev: dev.into(),
            ..Entry::default()
        })
    };
    w.cut(&c);
    w.pass(QUIET_MS + STATE_EVERY_MS, &[&a, &b]);
    a.log();
    b.log();
    for (dev, said) in [
        (&c.id, format!("say AwayThere(\"{}\")", c.id)),
        // (the playing device's own file that is gone: that one can't play it)
        (&b.id, "say NotThere(\"탭 S10+\")".into()),
    ] {
        let p = Playlist {
            id: "p1".into(),
            tracks: (1..=3).map(|i| e(i, dev)).collect(),
            ..Playlist::default()
        };
        assert!(a.link().play_shared(p, 1, false));
        w.pump();
        b.until("it is looked for", |b| {
            b.record
                .lock()
                .unwrap()
                .iter()
                .any(|l| l.contains("refused") || l.contains("nothing of it"))
        });
        w.pump();
        w.pass(250, &[&a, &b]);
        assert_eq!(a.log(), [said]);
        assert_eq!(b.log(), ["say NothingPlayable"], "nothing starts there");
        b.record.lock().unwrap().clear();
    }
}

/// A list with songs of three sources started from a remote: the device playing has the whole list from the song picked,
/// the remote shows its song and what comes next, and next, previous, seek, repeat and shuffle all go there and show here.
#[test]
fn a_list_of_several_sources_started_on_a_remote_is_driven_and_shown_there() {
    let (w, a, b, _) = three();
    has_its_own(&b);
    w.pump();
    a.link().attach(a.peer(&b.id));
    w.pass(250, &[&a, &b]);
    a.log();
    b.log();
    let e = |source: &str, id: &str, uri: &str, title: &str, dev: &str| Entry {
        source: source.into(),
        id: id.into(),
        uri: uri.into(),
        title: title.into(),
        artist: "nobody".into(),
        duration_ms: 200_000,
        dev: dev.into(),
        ..Entry::default()
    };
    let songs = vec![
        e("ytm", "abcdefghijk", "ytm:abcdefghijk", "Idol", ""),
        e("spotify", "a", "spotify:track:a", "First", ""),
        e("local", "2", "", "song2", &b.id),
        e("ytm", "bbcdefghijk", "ytm:bbcdefghijk", "群青", ""),
    ];
    a.link().far(Far::Queue {
        songs,
        at: Place {
            kind: PlaceKind::Playlist,
            name: "섞인 목록".into(),
            ..Place::none()
        },
        index: 1,
        shuffled: false,
    });
    w.pump();
    looked(&w, &b, "list");
    assert_eq!(
        b.log(),
        ["list Playlist 섞인 목록 [\"abcdefghijk\", \"a\", \"2\", \"bbcdefghijk\"] from 1 at 0"]
    );
    w.pass(250, &[&a, &b]);
    let shown = a.store.get();
    assert_eq!(shown.track.as_ref().map(|t| &*t.title), Some("First"));
    let next: Vec<&str> = shown.up_next.iter().map(|t| &*t.title).collect();
    assert_eq!(
        next,
        ["song2", "群青"],
        "what comes next there is shown here, a file of that device too"
    );
    assert_eq!((shown.output.kind, &*shown.output.name), (OutputKind::Siren, "탭 S10+"));
    assert_eq!(shown.context.name, "섞인 목록");

    for what in [Far::Next, Far::Previous, Far::Seek(42_000), Far::Repeat, Far::Shuffle] {
        a.link().far(what);
        w.pass(250, &[&a, &b]);
    }
    let pressed: Vec<String> = b.log().into_iter().filter(|l| !l.starts_with("say")).collect();
    assert_eq!(pressed, ["Next", "Previous", "Seek(42000)", "Repeat", "Shuffle"]);
    let (there, here) = (b.store.get(), a.store.get());
    assert!(there.shuffle && here.shuffle);
    assert_eq!(here.repeat, there.repeat);
    assert!(here.playback.position_at(w.ms.load(SeqCst)) >= 42_000);
    assert!(
        a.link().is_remote() && a.log().iter().all(|l| l == "empty"),
        "nothing of it happens in the hand"
    );
}
