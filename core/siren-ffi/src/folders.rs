//! The user's music servers inside the phone's own music (siren-sources' folders), and what the app does for them.

use siren_audio::source::Source;
use siren_link::lane::{Trouble, What};
use siren_link::link::Link;
use siren_play::song::PhoneSong;
use siren_sources::folders::fs::{Asked, Entry as ServerEntry, Failure, Folder, Kind, OldText};
use siren_sources::folders::{
    Job, Lane as ServerLane, Music, Others, Shell, SongBytes, Status as ServerStatus, Staying,
};
use siren_sources::folders::{Stuck, Tags as ServerTags, Tried as ServerTried};
use siren_sync::servers::Server;
use std::io;
use std::path::Path;
use std::sync::atomic::{AtomicBool, Ordering::SeqCst};
use std::sync::{Arc, Mutex, Weak};

use crate::hold;
use crate::link::SirenLink;

#[uniffi::remote(Record)]
pub struct ServerEntry {
    pub path: String,
    pub name: String,
    pub dir: bool,
    pub size: i64,
    pub modified: i64,
}

#[uniffi::remote(Record)]
pub struct ServerTags {
    pub title: String,
    pub artist: String,
    pub album: String,
    pub album_artist: String,
    pub track: i32,
    pub disc: i32,
    pub duration_ms: i64,
}

#[uniffi::remote(Record)]
pub struct ServerStatus {
    pub scanning: bool,
    pub found: u32,
    pub tagged: u32,
    pub error: Option<String>,
    pub scanned: i64,
}

#[uniffi::remote(Enum)]
pub enum Stuck {
    Full,
    Away,
}

#[uniffi::remote(Record)]
pub struct Staying {
    pub wanted: u32,
    pub saved: u32,
    pub running: bool,
    pub stuck: Option<Stuck>,
}

#[uniffi::remote(Record)]
pub struct ServerTried {
    pub ok: bool,
    pub summary: String,
    pub detail: String,
}

#[uniffi::remote(Enum)]
pub enum ServerLane {
    Scan,
    Fetch,
    Cache,
    Keep,
    Reach,
}

/// Why a server did not do what it was asked: `kind` is the app's word for it ("": the connection broke), `cert` the
/// fingerprint of the certificate it was about.
#[derive(Debug, uniffi::Error)]
pub enum ServerFailure {
    Said {
        kind: String,
        why: String,
        cert: Option<String>,
    },
}

impl std::fmt::Display for ServerFailure {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        let ServerFailure::Said { why, .. } = self;
        f.write_str(why)
    }
}

impl From<uniffi::UnexpectedUniFFICallbackError> for ServerFailure {
    fn from(e: uniffi::UnexpectedUniFFICallbackError) -> ServerFailure {
        Failure::broken(e.reason).into()
    }
}

impl From<Failure> for ServerFailure {
    fn from(e: Failure) -> ServerFailure {
        let kind = if e.told() { e.kind.word() } else { "" };
        ServerFailure::Said {
            kind: kind.into(),
            why: e.why,
            cert: e.cert,
        }
    }
}

impl From<ServerFailure> for Failure {
    fn from(e: ServerFailure) -> Failure {
        let ServerFailure::Said { kind, why, cert } = e;
        Failure {
            kind: Kind::of(&kind).unwrap_or(Kind::Broken),
            why,
            cert,
        }
    }
}

/// A way to a server that is the app's (SMB): it reads and never writes, and connects again by itself.
#[uniffi::export(with_foreign)]
pub trait ServerFolder: Send + Sync {
    fn list(&self, dir: String) -> Result<Vec<ServerEntry>, ServerFailure>;
    /// None when it is not there.
    fn stat(&self, path: String) -> Result<Option<ServerEntry>, ServerFailure>;
    /// At most `len` bytes from `at` on; none at the end.
    fn read(&self, path: String, at: i64, len: u32) -> Result<Vec<u8>, ServerFailure>;
    /// Lets the connection go; the next call makes another.
    fn reset(&self);
    /// No more is asked of it.
    fn leave(&self);
}

struct Away(Arc<dyn ServerFolder>);

impl Folder for Away {
    fn list(&self, dir: &str) -> Asked<Vec<ServerEntry>> {
        Ok(self.0.list(dir.into())?)
    }

    fn stat(&self, path: &str) -> Asked<Option<ServerEntry>> {
        Ok(self.0.stat(path.into())?)
    }

    fn read(&self, path: &str, pos: i64, buf: &mut [u8]) -> Asked<usize> {
        let b = self.0.read(path.into(), pos, buf.len() as u32)?;
        let n = b.len().min(buf.len());
        buf[..n].copy_from_slice(&b[..n]);
        Ok(n)
    }

    fn reset(&self) {
        self.0.reset();
    }

    fn close(&self) {
        self.0.leave();
    }
}

/// The user's other devices, by the link between them.
struct Devices(Weak<Link>);

impl Others for Devices {
    fn is_there(&self, device: &str) -> bool {
        self.0.upgrade().is_some_and(|l| l.lends(device))
    }

    fn folder(&self, device: &str) -> Arc<dyn Folder> {
        Arc::new(Lent {
            link: self.0.clone(),
            device: device.into(),
        })
    }
}

/// What one of them lends, as a server's folder ([`Others`]).
struct Lent {
    link: Weak<Link>,
    device: String,
}

impl Lent {
    fn link(&self) -> Asked<Arc<Link>> {
        self.link.upgrade().ok_or_else(|| untold(Trouble::Away))
    }
}

/// "song/12" is a song's file, "art/12" its picture, "words/12" its words.
fn what(path: &str) -> Asked<(What, &str)> {
    let parts = path.split_once('/');
    let known = parts.and_then(|(what, id)| Some((What::of(what)?, id)));
    known.ok_or_else(|| Failure::new(Kind::NoFolder, "no such path"))
}

fn untold(t: Trouble) -> Failure {
    match t {
        Trouble::Away => Failure::new(Kind::Unreachable, "the device is not in reach"),
        Trouble::None => Failure::new(Kind::NoFolder, "the device has it no more"),
        Trouble::Broken(e) => Failure::broken(e.to_string()),
    }
}

impl Folder for Lent {
    /// A device tells nobody what files it has.
    fn list(&self, _: &str) -> Asked<Vec<ServerEntry>> {
        Err(Failure::new(Kind::NoFolder, "not told"))
    }

    fn stat(&self, path: &str) -> Asked<Option<ServerEntry>> {
        let (what, id) = what(path)?;
        match self.link()?.stat(&self.device, what, id) {
            Ok(a) => Ok(Some(ServerEntry {
                path: path.into(),
                name: a.name,
                dir: false,
                size: a.size,
                modified: a.modified,
            })),
            Err(Trouble::None) => Ok(None),
            Err(e) => Err(untold(e)),
        }
    }

    fn read(&self, path: &str, pos: i64, buf: &mut [u8]) -> Asked<usize> {
        let (what, id) = what(path)?;
        self.link()?.read(&self.device, what, id, pos, buf).map_err(untold)
    }
}

/// Work to be done on one of the app's threads.
#[derive(uniffi::Object)]
pub struct ServerJob(Mutex<Option<Job>>);

#[uniffi::export]
impl ServerJob {
    /// Does it (once).
    pub fn run(&self) {
        let job = hold(&self.0).take();
        if let Some(job) = job {
            job();
        }
    }
}

/// A song's bytes for the phone's own readers and player.
#[derive(uniffi::Object)]
pub struct ServerSong(SongBytes);

#[uniffi::export]
impl ServerSong {
    pub fn size(&self) -> i64 {
        self.0.len()
    }

    /// Whether it is read from the phone.
    pub fn is_here(&self) -> bool {
        self.0.is_here()
    }

    /// At most `len` bytes from `at` on; none at the end.
    pub fn read(&self, at: i64, len: u32) -> Result<Vec<u8>, ServerFailure> {
        let mut b = vec![0; len as usize];
        let n = self.0.read(at, &mut b)?;
        b.truncate(n);
        Ok(b)
    }

    /// What waits for bytes gets none any more.
    pub fn shut(&self) {
        self.0.close();
    }
}

/// How the songs are named: the words for an artist nobody knows, and whether the discs of an album are one album.
#[derive(uniffi::Record)]
pub struct ServerNaming {
    pub unknown: String,
    pub merge: bool,
}

/// What the app does for the servers, and what it is told ([Shell]). It is told of one change at a time and must not ask
/// the servers anything before it returns from that.
#[uniffi::export(with_foreign)]
pub trait ServerShell: Send + Sync {
    fn servers(&self) -> Vec<Server>;
    /// `password` None keeps the one kept, "" removes it. False: it could not be kept safely.
    fn save(&self, server: Server, password: Option<String>) -> bool;
    fn remove(&self, id: String);
    fn password(&self, id: String) -> Option<String>;
    fn needs_password(&self, id: String) -> bool;
    fn need_password(&self, id: String, need: bool);
    fn stamp(&self, id: String, at: i64);
    /// 0: nothing is known of it.
    fn stamp_of(&self, id: String) -> i64;

    fn run(&self, lane: ServerLane, job: Arc<ServerJob>);
    fn now(&self) -> i64;
    fn free(&self, dir: String) -> i64;
    fn cache_limit(&self) -> i64;
    fn mobile(&self) -> bool;
    fn naming(&self) -> ServerNaming;

    /// None: the core has its own way there.
    fn open(&self, server: Server, password: Option<String>) -> Result<Option<Arc<dyn ServerFolder>>, ServerFailure>;
    /// None: the core asks.
    fn probe(&self, host: String, port: i32) -> Option<bool>;
    /// None: the phone's reader failed on it.
    fn tags(&self, song: Arc<ServerSong>, entry: ServerEntry) -> Option<ServerTags>;
    fn picture(&self, song: Arc<ServerSong>, path: String) -> Option<Vec<u8>>;
    fn save_picture(&self, bytes: Vec<u8>, to: String) -> bool;
    /// Text in an encoding from before UTF-8; None when it is whole in none.
    fn old_text(&self, bytes: Vec<u8>) -> Option<String>;

    fn songs(&self, l: Vec<PhoneSong>);
    /// None: the server is gone.
    fn status(&self, id: String, status: Option<ServerStatus>);
    fn down(&self, ids: Vec<String>);
    fn cache_changed(&self);
    fn kept(&self, wanted: Vec<String>, here: Vec<String>);
    fn kept_one(&self, net: String);
    fn staying(&self, now: Staying);
    fn changed(&self, id: String);
    fn ready(&self);
}

struct App(Arc<dyn ServerShell>);

impl OldText for App {
    fn old(&self, bytes: &[u8]) -> Option<String> {
        self.0.old_text(bytes.into())
    }
}

impl Shell for App {
    fn servers(&self) -> Vec<Server> {
        self.0.servers()
    }
    fn save(&self, s: &Server, password: Option<&str>) -> bool {
        self.0.save(s.clone(), password.map(str::to_owned))
    }
    fn remove(&self, id: &str) {
        self.0.remove(id.into());
    }
    fn password(&self, id: &str) -> Option<String> {
        self.0.password(id.into())
    }
    fn needs_password(&self, id: &str) -> bool {
        self.0.needs_password(id.into())
    }
    fn need_password(&self, id: &str, need: bool) {
        self.0.need_password(id.into(), need);
    }
    fn stamp(&self, id: &str, at: i64) {
        self.0.stamp(id.into(), at);
    }
    fn stamp_of(&self, id: &str) -> i64 {
        self.0.stamp_of(id.into())
    }
    fn run(&self, lane: ServerLane, job: Job) {
        self.0.run(lane, Arc::new(ServerJob(Mutex::new(Some(job)))));
    }
    fn now(&self) -> i64 {
        self.0.now()
    }
    fn free(&self, dir: &Path) -> i64 {
        self.0.free(dir.to_string_lossy().into_owned())
    }
    fn cache_limit(&self) -> i64 {
        self.0.cache_limit()
    }
    fn mobile(&self) -> bool {
        self.0.mobile()
    }
    fn naming(&self) -> (String, bool) {
        let n = self.0.naming();
        (n.unknown, n.merge)
    }
    fn open(&self, s: &Server, password: Option<&str>) -> Option<Asked<Arc<dyn Folder>>> {
        match self.0.open(s.clone(), password.map(str::to_owned)) {
            Ok(f) => f.map(|f| Ok(Arc::new(Away(f)) as Arc<dyn Folder>)),
            Err(e) => Some(Err(e.into())),
        }
    }
    fn probe(&self, host: &str, port: i32) -> Option<bool> {
        self.0.probe(host.into(), port)
    }
    fn tags(&self, song: SongBytes, entry: &ServerEntry) -> Option<ServerTags> {
        self.0.tags(Arc::new(ServerSong(song)), entry.clone())
    }
    fn picture(&self, song: SongBytes, path: &str) -> Option<Vec<u8>> {
        self.0.picture(Arc::new(ServerSong(song)), path.into())
    }
    fn save_picture(&self, bytes: Vec<u8>, to: &Path) -> bool {
        self.0.save_picture(bytes, to.to_string_lossy().into_owned())
    }
    fn songs(&self, l: Vec<PhoneSong>) {
        self.0.songs(l);
    }
    fn status(&self, id: &str, s: Option<ServerStatus>) {
        self.0.status(id.into(), s);
    }
    fn down(&self, l: Vec<String>) {
        self.0.down(l);
    }
    fn cache_changed(&self) {
        self.0.cache_changed();
    }
    fn kept(&self, wanted: Vec<String>, here: Vec<String>) {
        self.0.kept(wanted, here);
    }
    fn kept_one(&self, net: &str) {
        self.0.kept_one(net.into());
    }
    fn staying(&self, s: Staying) {
        self.0.staying(s);
    }
    fn changed(&self, id: &str) {
        self.0.changed(id.into());
    }
    fn ready(&self) {
        self.0.ready();
    }
}

/// The songs picked to stay on the phone, those here, and how it goes.
#[derive(uniffi::Record)]
pub struct ServerKept {
    pub wanted: Vec<String>,
    pub here: Vec<String>,
    pub now: Staying,
}

/// The user's music servers ([Music]). A song is named "<server>.<key>".
#[derive(uniffi::Object)]
pub struct ServerMusic(Arc<Music>);

#[uniffi::export]
impl ServerMusic {
    /// `files`: the app's own folder; `caches`: the one the phone may empty.
    #[uniffi::constructor]
    pub fn new(shell: Arc<dyn ServerShell>, files: String, caches: String) -> Arc<ServerMusic> {
        Arc::new(ServerMusic(Music::new(
            Arc::new(App(shell)),
            Path::new(&files),
            Path::new(&caches),
        )))
    }

    /// The kept scans show, then those too old are done again.
    pub fn start(&self) {
        self.0.start();
    }

    /// Adds or changes a server (`password` None: kept).
    pub fn save(&self, server: Server, password: Option<String>) -> bool {
        self.0.save(&server, password.as_deref())
    }

    pub fn remove(&self, id: String) {
        self.0.remove(&id);
    }

    /// A server as another of the user's devices has it.
    pub fn put_shared(&self, server: Server, at: i64) {
        self.0.put_shared(server, at);
    }

    pub fn drop_shared(&self, id: String, at: i64) {
        self.0.drop_shared(&id, at);
    }

    /// Lists the server's first folder; the failure when that does not work.
    pub fn try_out(&self, server: Server, password: Option<String>) -> Result<(), ServerFailure> {
        self.0
            .failure(&server, password.as_deref())
            .map_or(Ok(()), |e| Err(e.into()))
    }

    /// The folders in `dir`.
    pub fn folders(&self, server: Server, password: Option<String>, dir: String) -> Result<Vec<String>, ServerFailure> {
        Ok(self.0.folders(&server, password.as_deref(), &dir)?)
    }

    pub fn scan(&self, id: String, by_user: bool) {
        self.0.scan(&id, by_user);
    }

    pub fn scanning_for_user(&self) -> bool {
        self.0.scanning_for_user()
    }

    /// Every server's songs are told again (how they are named was changed).
    pub fn publish(&self) {
        self.0.publish();
    }

    /// The song for the phone's own player; None when its server cannot be had.
    pub fn song(&self, net: String) -> Option<Arc<ServerSong>> {
        self.0.song(&net).map(|s| Arc::new(ServerSong(s)))
    }

    /// The song for the core's player, asked for when it is opened.
    pub fn stream(&self, net: String) -> Arc<ServerStream> {
        Arc::new(ServerStream {
            music: self.0.clone(),
            net,
            song: Mutex::default(),
            closed: AtomicBool::new(false),
        })
    }

    /// A reader of the song's first bytes (its figures).
    pub fn probe(&self, net: String) -> Option<Arc<ServerSong>> {
        self.0.probe(&net).map(|s| Arc::new(ServerSong(s)))
    }

    /// The song's bytes from a place on; None when they cannot be had.
    pub fn part(&self, net: String, from: i64, len: i32) -> Option<Vec<u8>> {
        self.0.part(&net, from, len)
    }

    /// In bytes (0 unknown).
    pub fn size(&self, net: String) -> i64 {
        self.0.size(&net)
    }

    /// The songs playing now, next and later on.
    pub fn playing(&self, now: Option<String>, next: Option<String>, later: Vec<String>) {
        self.0.playing(now.as_deref(), next.as_deref(), &later);
    }

    pub fn playable(&self, net: String) -> bool {
        self.0.playable(&net)
    }

    pub fn reachable(&self) -> bool {
        self.0.reachable()
    }

    /// Asks the servers whether they are there (`again`: also those asked a moment ago).
    pub fn check(&self, again: bool) {
        self.0.check(again);
    }

    /// `network`: any word that differs between networks, None: on none; `home`: Wi-Fi, a cable or a VPN.
    pub fn on_network(&self, network: Option<String>, home: bool) {
        self.0.on_network(network, home);
    }

    pub fn mobile_changed(&self) {
        self.0.mobile_changed();
    }

    /// "기기에 저장" for these songs, or no more.
    pub fn keep_songs(&self, nets: Vec<String>, on: bool) {
        self.0.keep_songs(&nets, on);
    }

    pub fn keep_clear(&self) {
        self.0.keep_clear();
    }

    pub fn kept_now(&self) -> ServerKept {
        let (wanted, here, now) = self.0.kept_now();
        ServerKept { wanted, here, now }
    }

    pub fn keep_used(&self) -> i64 {
        self.0.keep_used()
    }

    pub fn cache_used(&self) -> i64 {
        self.0.cache_used()
    }

    pub fn cache_limit_changed(&self) {
        self.0.cache_limit_changed();
    }

    pub fn cache_clear(&self) {
        self.0.cache_clear();
    }

    // ---- songs on another of the user's devices ("link.<device>.<id there>"), played from there

    /// Their devices are those `link` finds from now on.
    pub fn lend_from(&self, link: Arc<SirenLink>) {
        self.0.lend_from(Arc::new(Devices(Arc::downgrade(&link.0))));
    }

    /// A device came or went.
    pub fn others_changed(&self) {
        self.0.others_changed();
    }

    /// `song`, one of theirs, with its album's picture as this device keeps it.
    pub fn other_song(&self, song: PhoneSong) -> PhoneSong {
        self.0.other_song(song)
    }

    pub fn self_test(&self) -> Vec<ServerTried> {
        self.0.self_test()
    }

    /// The words that lie beside the song on its server.
    pub fn words(&self, net: String) -> Option<String> {
        self.0.words(&net)
    }

    /// Makes an album's picture file from its server; false when there is none.
    pub fn make_art(&self, file: String) -> bool {
        self.0.make_art(Path::new(&file))
    }
}

/// A server's song for the core's player.
#[derive(uniffi::Object)]
pub struct ServerStream {
    music: Arc<Music>,
    net: String,
    song: Mutex<Option<Arc<SongBytes>>>,
    closed: AtomicBool,
}

#[uniffi::export]
impl ServerStream {
    /// What waits for bytes gets none any more.
    pub fn shut(&self) {
        self.closed.store(true, SeqCst);
        let song = hold(&self.song).clone();
        if let Some(s) = song {
            s.close();
        }
    }
}

impl ServerStream {
    /// Connects to the server and finds the song.
    pub(crate) fn open(&self) -> io::Result<Playing> {
        let song = self.music.song(&self.net).filter(|s| !s.is_empty());
        let song = Arc::new(song.ok_or_else(|| io::Error::other("no source"))?);
        *hold(&self.song) = Some(song.clone());
        if self.closed.load(SeqCst) {
            song.close();
        }
        Ok(Playing(song))
    }
}

pub(crate) struct Playing(Arc<SongBytes>);

impl Source for Playing {
    fn read_at(&self, pos: u64, buf: &mut [u8]) -> io::Result<usize> {
        self.0.read(pos as i64, buf).map_err(io::Error::other)
    }

    fn len(&self) -> u64 {
        self.0.len() as u64
    }
}
