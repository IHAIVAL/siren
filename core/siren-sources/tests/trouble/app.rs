//! The app around the music servers, each of its jobs done at once.

use super::nas::Nas;
use siren_play::song::PhoneSong;
use siren_sources::folders::fs::{Asked, Entry, Folder, OldText};
use siren_sources::folders::{Job, Lane, Music, Shell, SongBytes, Status, Staying, Tags};
use siren_sync::servers::Server;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, AtomicI64, AtomicU32, Ordering::SeqCst};
use std::sync::{Arc, Mutex};

pub const HOUR: i64 = 3_600_000;

pub struct App {
    kept: Mutex<Vec<Server>>,
    password: Mutex<Option<String>>,
    pub songs: Mutex<Vec<PhoneSong>>,
    status: Mutex<Option<Status>>,
    wanted: Mutex<Vec<String>>,
    now: AtomicI64,
    /// The phone's storage takes no song that is to stay.
    pub full: AtomicBool,
    dir: PathBuf,
}

impl OldText for App {
    fn old(&self, _: &[u8]) -> Option<String> {
        None
    }
}

impl Shell for App {
    fn servers(&self) -> Vec<Server> {
        self.kept.lock().unwrap().clone()
    }

    fn save(&self, s: &Server, password: Option<&str>) -> bool {
        *self.kept.lock().unwrap() = vec![s.clone()];
        if let Some(p) = password {
            *self.password.lock().unwrap() = Some(p.into());
        }
        true
    }

    fn remove(&self, id: &str) {
        self.kept.lock().unwrap().retain(|s| s.id != id);
    }

    fn password(&self, _: &str) -> Option<String> {
        self.password.lock().unwrap().clone()
    }

    fn needs_password(&self, _: &str) -> bool {
        false
    }

    fn need_password(&self, _: &str, _: bool) {}
    fn stamp(&self, _: &str, _: i64) {}
    fn stamp_of(&self, _: &str) -> i64 {
        0
    }

    fn run(&self, _: Lane, job: Job) {
        job();
    }

    fn now(&self) -> i64 {
        self.now.load(SeqCst)
    }

    fn free(&self, _: &Path) -> i64 {
        if self.full.load(SeqCst) { 0 } else { 1 << 40 }
    }

    fn cache_limit(&self) -> i64 {
        1 << 30
    }

    fn mobile(&self) -> bool {
        false
    }

    fn naming(&self) -> (String, bool) {
        (String::new(), true)
    }

    fn open(&self, _: &Server, _: Option<&str>) -> Option<Asked<Arc<dyn Folder>>> {
        None
    }

    fn probe(&self, _: &str, _: i32) -> Option<bool> {
        None
    }

    fn tags(&self, song: SongBytes, e: &Entry) -> Option<Tags> {
        let mut b = [0; 100];
        (song.read(0, &mut b).ok()? > 0).then(|| Tags {
            title: format!("T {}", e.name),
            artist: "Band".into(),
            album: e.path.rsplit('/').nth(1).unwrap_or_default().into(),
            duration_ms: 1000,
            ..Tags::default()
        })
    }

    fn picture(&self, song: SongBytes, _: &str) -> Option<Vec<u8>> {
        let mut b = [0; 100];
        song.read(0, &mut b).ok()?;
        None
    }

    fn save_picture(&self, b: Vec<u8>, to: &Path) -> bool {
        std::fs::create_dir_all(to.parent().unwrap()).unwrap();
        b == b"PICTURE" && std::fs::write(to, b).is_ok()
    }

    fn songs(&self, l: Vec<PhoneSong>) {
        *self.songs.lock().unwrap() = l;
    }

    fn status(&self, _: &str, s: Option<Status>) {
        *self.status.lock().unwrap() = s;
    }

    fn down(&self, _: Vec<String>) {}
    fn cache_changed(&self) {}

    fn kept(&self, wanted: Vec<String>, _: Vec<String>) {
        *self.wanted.lock().unwrap() = wanted;
    }

    fn kept_one(&self, _: &str) {}
    fn staying(&self, _: Staying) {}
    fn changed(&self, _: &str) {}
    fn ready(&self) {}
}

pub struct Phone {
    pub app: Arc<App>,
    pub music: Arc<Music>,
}

pub const ID: &str = "0a1b2c3d";

impl Phone {
    /// A phone with this server added and scanned.
    pub fn with(nas: &Nas) -> Phone {
        let p = Phone::new();
        p.music.save(&nas.server(), Some("old"));
        assert_eq!((p.error(), p.titles().len()), (None, 3));
        p
    }

    pub fn new() -> Phone {
        static N: AtomicU32 = AtomicU32::new(0);
        let name = format!("siren-trouble-{}-{}", std::process::id(), N.fetch_add(1, SeqCst));
        let app = Arc::new(App {
            kept: Mutex::default(),
            password: Mutex::default(),
            songs: Mutex::default(),
            status: Mutex::default(),
            wanted: Mutex::default(),
            now: AtomicI64::new(1_000_000_000),
            full: AtomicBool::new(false),
            dir: std::env::temp_dir().join(name),
        });
        let music = Music::new(app.clone(), &app.dir.join("files"), &app.dir.join("cache"));
        Phone { app, music }
    }

    /// The app is started again, `later` ms from now.
    pub fn restart(&mut self, later: i64) {
        self.app.now.fetch_add(later, SeqCst);
        let dir = &self.app.dir;
        self.music = Music::new(self.app.clone(), &dir.join("files"), &dir.join("cache"));
        self.music.start();
    }

    pub fn pass(&self, ms: i64) {
        self.app.now.fetch_add(ms, SeqCst);
    }

    pub fn titles(&self) -> Vec<String> {
        let mut l: Vec<String> = self.app.songs.lock().unwrap().iter().map(|s| s.title.clone()).collect();
        l.sort();
        l
    }

    /// The song's id, by its album.
    pub fn net(&self, album: &str) -> String {
        let l = self.app.songs.lock().unwrap();
        l.iter().find(|s| s.album == album).unwrap().net.clone().unwrap()
    }

    pub fn art(&self, album: &str) -> PathBuf {
        let l = self.app.songs.lock().unwrap();
        let art = &l.iter().find(|s| s.album == album).unwrap().art;
        art.trim_start_matches("file://").split('?').next().unwrap().into()
    }

    pub fn error(&self) -> Option<String> {
        let s = self.app.status.lock().unwrap().clone().unwrap();
        assert!(!s.scanning);
        s.error
    }

    pub fn wants(&self, net: &str) -> bool {
        self.app.wanted.lock().unwrap().iter().any(|n| n == net)
    }

    /// Whether the song's bytes come.
    pub fn plays(&self, net: &str) -> bool {
        let mut b = [0; 100];
        self.music
            .song(net)
            .is_some_and(|s| s.read(0, &mut b).is_ok_and(|n| n == 100))
    }
}

impl Drop for Phone {
    fn drop(&mut self) {
        let _ = std::fs::remove_dir_all(&self.app.dir);
    }
}
