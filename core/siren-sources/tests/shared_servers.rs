//! Music servers kept the same between the user's devices: what the last word is when two come at once.

use siren_play::song::PhoneSong;
use siren_sources::folders::fs::{Asked, Entry, Folder, OldText};
use siren_sources::folders::{Job, Lane, Music, Shell, SongBytes, Status, Staying, Tags};
use siren_sync::servers::Server;
use std::path::Path;
use std::sync::{Arc, Mutex, OnceLock, mpsc};
use std::thread::{self, JoinHandle};
use std::time::Duration;

/// An app that keeps one server, and in which the user takes it away the moment it stands in the list.
#[derive(Default)]
struct App {
    kept: Mutex<Vec<Server>>,
    stamps: Mutex<Vec<i64>>,
    told: Mutex<Vec<String>>,
    music: OnceLock<Arc<Music>>,
    hand: Mutex<Option<JoinHandle<()>>>,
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

    fn save(&self, s: &Server, _: Option<&str>) -> bool {
        *self.kept.lock().unwrap() = vec![s.clone()];
        let (music, id) = (self.music.get().unwrap().clone(), s.id.clone());
        let (done, wait) = mpsc::channel();
        *self.hand.lock().unwrap() = Some(thread::spawn(move || {
            music.remove(&id);
            let _ = done.send(());
        }));
        // (long enough for it to be through, were nothing holding it back)
        let _ = wait.recv_timeout(Duration::from_millis(300));
        true
    }

    fn remove(&self, id: &str) {
        self.kept.lock().unwrap().retain(|s| s.id != id);
    }

    fn password(&self, _: &str) -> Option<String> {
        None
    }

    fn needs_password(&self, _: &str) -> bool {
        false
    }

    fn need_password(&self, _: &str, _: bool) {}

    fn stamp(&self, _: &str, at: i64) {
        self.stamps.lock().unwrap().push(at);
    }

    fn stamp_of(&self, _: &str) -> i64 {
        self.stamps.lock().unwrap().last().map_or(0, |at| at.abs())
    }

    fn run(&self, _: Lane, _: Job) {}

    fn now(&self) -> i64 {
        2_000
    }

    fn free(&self, _: &Path) -> i64 {
        1 << 40
    }

    fn cache_limit(&self) -> i64 {
        0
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
        Some(false)
    }

    fn tags(&self, _: SongBytes, _: &Entry) -> Option<Tags> {
        None
    }

    fn picture(&self, _: SongBytes, _: &str) -> Option<Vec<u8>> {
        None
    }

    fn save_picture(&self, _: Vec<u8>, _: &Path) -> bool {
        false
    }

    fn songs(&self, _: Vec<PhoneSong>) {}
    fn status(&self, _: &str, _: Option<Status>) {}
    fn down(&self, _: Vec<String>) {}
    fn cache_changed(&self) {}
    fn kept(&self, _: Vec<String>, _: Vec<String>) {}
    fn kept_one(&self, _: &str) {}
    fn staying(&self, _: Staying) {}

    fn changed(&self, id: &str) {
        self.told.lock().unwrap().push(id.into());
    }

    fn ready(&self) {}
}

fn nas() -> Server {
    Server {
        id: "0a1b2c3d".into(),
        kind: "smb".into(),
        host: "nas".into(),
        port: 445,
        ..Server::default()
    }
}

/// Another device's clock runs ahead: what is changed here after hearing of its change is the last word all the same.
#[test]
fn a_server_changed_here_after_one_from_a_clock_that_runs_ahead_wins() {
    let dir = std::env::temp_dir().join(format!("siren-ahead-{}", std::process::id()));
    let app = Arc::new(App::default());
    let music = Music::new(app.clone(), &dir.join("files"), &dir.join("cache"));
    assert!(app.music.set(music.clone()).is_ok());
    let taken_away = || app.hand.lock().unwrap().take().unwrap().join().unwrap();

    music.put_shared(nas(), 9_000_000);
    taken_away();
    assert!(music.save(&nas(), Some("")));
    taken_away();

    let stamps = app.stamps.lock().unwrap();
    assert_eq!(*stamps, [9_000_000, -9_000_001, 9_000_002, -9_000_003]);
    let _ = std::fs::remove_dir_all(dir);
}

#[test]
fn a_server_taken_away_while_it_was_still_coming_is_gone_for_the_others_too() {
    let dir = std::env::temp_dir().join(format!("siren-shared-{}", std::process::id()));
    let app = Arc::new(App::default());
    let music = Music::new(app.clone(), &dir.join("files"), &dir.join("cache"));
    assert!(app.music.set(music.clone()).is_ok());

    music.put_shared(nas(), 1_000);
    app.hand.lock().unwrap().take().unwrap().join().unwrap();

    assert!(app.kept.lock().unwrap().is_empty());
    // (the time it was taken away is the last word, and the others are told)
    assert_eq!(app.stamps.lock().unwrap().last(), Some(&-2_000));
    assert_eq!(*app.told.lock().unwrap(), ["0a1b2c3d"]);
    let _ = std::fs::remove_dir_all(dir);
}
