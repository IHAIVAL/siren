//! The store: another Siren's playback lies over what this device's own players write.

use siren_play::state::{Change, Output, OutputKind, State, Track};
use siren_play::{Names, Store, Watcher};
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

fn korean(id: &str, title: &str) -> (String, Names) {
    let names = Names {
        title: title.into(),
        artist: "장범준".into(),
        album: "나의 정원".into(),
    };
    (format!("spotify:{id}"), names)
}

/// The user's screenshots of 2026-12-27: the album lists "어차피 저차피 (Acoustic)", the PC moves on to it by itself, and
/// `/me/player` calls it "Anyway".
#[test]
fn a_song_is_called_as_its_album_calls_it_whoever_tells_of_it() {
    let told = Arc::<Told>::default();
    let store = Store::new(State::default(), told.clone());
    let shown = || store.with(|s| s.track.as_ref().map(|t| (t.title.clone(), t.artist.clone())));
    let ko = Some(("어차피 저차피 (Acoustic)".to_owned(), "장범준".to_owned()));
    store.update(|s| {
        s.track = song("Anyway");
        s.up_next = vec![song("Grasshopper").unwrap()].into();
    });
    // its album comes: the song there and the one after it are called anew, and the app is told
    told.0.lock().unwrap().clear();
    store.call(vec![
        korean("Anyway", "어차피 저차피 (Acoustic)"),
        korean("Grasshopper", "베짱이"),
    ]);
    assert_eq!(shown(), ko);
    assert_eq!(store.with(|s| s.up_next[0].title.clone()), "베짱이");
    assert_eq!(told.0.lock().unwrap().len(), 1);
    // told of again in English: nothing changes, so nothing is told
    store.update(|s| s.track = song("Anyway"));
    assert_eq!(told.0.lock().unwrap().len(), 1);
    // the next song comes with its name at once, not in English first
    store.update(|s| s.go_to(song("Grasshopper").unwrap(), Vec::new()));
    let last = told.0.lock().unwrap().last().cloned().unwrap();
    assert_eq!(last.track.flatten().unwrap().title, "베짱이");
    // and so does one that another Siren tells of, and one the app writes itself
    store.show(|s| State {
        track: song("Anyway"),
        ..s.clone()
    });
    assert_eq!(shown(), ko);
    store.unshow(|_| {});
    let mut wrote = store.get();
    wrote.track = song("Grasshopper");
    let over = store.put(Change::between(&store.get(), &wrote));
    assert_eq!(over.unwrap().track.flatten().unwrap().title, "베짱이");
    // another language: names as they are told
    store.forget_names();
    store.update(|s| s.track = song("Anyway"));
    assert_eq!(shown().unwrap().0, "Anyway");
}
