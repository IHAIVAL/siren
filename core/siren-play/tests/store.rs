//! The store: another Siren's playback lies over what this device's own players write.

use siren_play::state::{Change, Output, OutputKind, State, Track};
use siren_play::{Store, Watcher};
use std::sync::{Arc, Mutex};

#[derive(Default)]
struct Told(Mutex<Vec<Change>>);

impl Watcher for Told {
    fn changed(&self, c: Change) {
        self.0.lock().unwrap().push(c);
    }
}

fn song(id: &str) -> Option<Track> {
    Some(Track {
        id: format!("spotify:{id}"),
        title: id.into(),
        artist: "Artist".into(),
        duration_ms: 180_000,
        album: String::new(),
        art: None,
        liked: false,
        album_id: String::new(),
        artist_id: String::new(),
        app_liked: false,
    })
}

#[test]
fn what_another_siren_plays_lies_over_local_writes() {
    let told = Arc::<Told>::default();
    let store = Store::new(
        State {
            track: song("mine"),
            ..State::default()
        },
        told.clone(),
    );
    let title = || store.get().track.unwrap().title;
    store.show(|s| {
        let mut s = s.clone();
        s.track = song("far");
        s.playback.playing = true;
        s.output = Output {
            id: "b".into(),
            name: "Tab".into(),
            kind: OutputKind::Siren,
            form: String::new(),
        };
        s
    });
    assert_eq!(title(), "far");
    // this device's player says its own song: not shown; what is no part of the playback still changes
    told.0.lock().unwrap().clear();
    store.update(|s| {
        s.track = song("local again");
        s.playback.playing = false;
        s.bpm = Some(120.0);
    });
    assert_eq!(title(), "far");
    assert!(store.get().playback.playing);
    let c = told.0.lock().unwrap().remove(0);
    assert!(c.track.is_none() && c.playback.is_none() && c.bpm == Some(Some(120.0)));
    // the same from the watcher's side: it hears what to show in place of it
    let over = store
        .put(Change {
            track: Some(song("the screen's")),
            ..Change::default()
        })
        .unwrap();
    assert_eq!(over.track, Some(song("far")));
    assert_eq!(title(), "far");
    // the ♡ of the song shown is this device's own
    store.update(|s| s.track.as_mut().unwrap().app_liked = true);
    assert!(store.get().track.unwrap().app_liked);

    store.unshow(|_| {});
    assert_eq!(title(), "far");
    store.update(|s| s.track = song("back"));
    assert_eq!(title(), "back");
    let mine = Change {
        track: Some(song("mine")),
        ..Change::default()
    };
    assert!(store.put(mine).is_none());
    assert_eq!(title(), "mine");
}
