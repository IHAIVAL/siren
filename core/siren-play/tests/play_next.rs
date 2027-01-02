//! Songs put into what plays, against a made-up Spotify page and a made-up phone: what plays next is what the queue says,
//! whoever plays it.

mod rig;

use rig::*;
use siren_play::Added;
use siren_play::host::Far;
use siren_play::known::{Found, ListSong, RowKind, YtmRow};
use siren_play::song::PhoneSong;
use siren_play::state::OutputKind;
use siren_sync::Playlist;

fn playlist(ids: &[&str]) -> Playlist {
    Playlist {
        id: "p".into(),
        name: "Mix".into(),
        tracks: ids.iter().map(|i| entry("spotify", i)).collect(),
        ..Playlist::default()
    }
}

/// The songs shown after the one playing.
fn next(a: &App) -> Vec<String> {
    a.store.with(|s| s.up_next.iter().map(|t| t.title.clone()).collect())
}

fn put(a: &App, source: &str, id: &str) {
    let song = (*entry(source, id)).clone();
    a.player.run(move |b| {
        b.enqueue(song, true);
    });
}

/// The app looks for a song on YouTube Music, and it is there under its own name.
fn found(a: &App, name: &str) {
    let ticket = a
        .rig
        .w()
        .searches
        .pop()
        .unwrap_or_else(|| panic!("{name} is looked for"));
    let row = YtmRow {
        kind: RowKind::Song,
        id: format!("{name:_<11}"),
        title: name.into(),
        subtitle: String::new(),
        artist: "A".into(),
        album: String::new(),
        album_id: String::new(),
        artist_id: String::new(),
        thumb: String::new(),
        duration_ms: SONG_MS,
        video_type: String::new(),
    };
    a.player.looked_up(ticket, Found::Song(Box::new(row)));
    a.pass(100);
}

/// The phone's song is over.
fn over(a: &App) {
    a.pass(SONG_MS);
    let v = a
        .rig
        .w()
        .voices
        .iter()
        .find(|v| v.1)
        .map(|v| v.0)
        .expect("a song sounds");
    a.player.completed(v);
    a.pass(100);
}

/// An account that can't play through Spotify, 폴백 모드 on: a shared playlist, every song from YouTube Music.
fn free(ids: &[&str]) -> App {
    let a = App::new();
    {
        let mut w = a.rig.w();
        w.fallback = true;
        w.product = Some("free".into());
    }
    for id in ids {
        a.known.saw(
            ListSong {
                uri: format!("spotify:track:{id}"),
                title: (*id).into(),
                artist: "A".into(),
                duration_ms: SONG_MS,
                art: None,
                album: String::new(),
                album_id: String::new(),
                playable: true,
                listed: false,
            },
            None,
        );
    }
    let list = playlist(&ids[..4]);
    a.player.run(move |b| b.shared_play(&list, 0, false, 0));
    a.pass(100);
    found(&a, ids[0]);
    a.only_phone(&format!("ytm:{:_<11}", ids[0]));
    a
}

fn plays(a: &App) -> String {
    a.store
        .with(|s| s.track.as_ref().map_or(String::new(), |t| t.title.clone()))
}

const IDS: [&str; 5] = ["S1", "S2", "S3", "S4", "X"];

/// A song looked for if it is not there yet, and what plays then.
fn goes_to(a: &App, name: &str) {
    if a.rig.w().searches.last().is_some() {
        found(a, name);
    }
    assert_eq!(plays(a), name);
    assert_eq!(a.sounds(), (true, false));
}

#[test]
fn a_song_put_next_plays_after_a_stand_in() {
    let a = free(&IDS);
    put(&a, "spotify", "X");
    a.pass(100);
    assert_eq!(next(&a), ["X", "S2", "S3", "S4"]);
    for id in ["X", "S2", "S3", "S4"] {
        over(&a);
        goes_to(&a, id);
    }
}

#[test]
fn a_song_of_this_device_put_next_plays_after_a_stand_in() {
    let a = free(&IDS);
    put(&a, "ytm", "abcdefghijk");
    over(&a);
    assert_eq!(a.shown(), ("ytm:abcdefghijk".into(), true));
    over(&a);
    goes_to(&a, "S2");
}

#[test]
fn a_song_taken_out_does_not_play_after_a_stand_in() {
    let a = free(&IDS);
    a.player.run(|b| b.queue_remove(0, "spotify:S2"));
    a.pass(100);
    assert_eq!(next(&a), ["S3", "S4"]);
    over(&a);
    goes_to(&a, "S3");
    a.player.run(|b| b.queue_move(0, "spotify:S4", 0));
    over(&a);
    goes_to(&a, "S4");
}

/// The song is over and the next one is looked for; before the answer comes another song is put there.
#[test]
fn a_song_put_next_while_the_next_one_is_looked_for() {
    let a = free(&IDS);
    over(&a);
    let late = a.rig.w().searches.pop().expect("S2 is looked for");
    put(&a, "spotify", "X");
    a.pass(100);
    goes_to(&a, "X");
    a.player.looked_up(late, Found::Failed);
    a.pass(100);
    assert_eq!(plays(&a), "X");
    over(&a);
    goes_to(&a, "S2");
}

/// The songs a playlist gives Spotify, 폴백 모드 on: one put next is not passed over for the next one's stand-in.
#[test]
fn a_song_put_next_plays_after_spotifys_own() {
    let a = App::new();
    a.rig.w().fallback = true;
    let list = playlist(&["S1", "S2", "S3"]);
    a.player.run(move |b| b.shared_play(&list, 0, false, 0));
    a.pass(2_000);
    a.only_spotify("S1");
    put(&a, "ytm", "abcdefghijk");
    a.pass(SONG_MS);
    a.only_phone("ytm:abcdefghijk");
    a.player.run(|b| b.next());
    a.pass(2_000);
    a.only_spotify("S2");
}

// ---- several at once

fn put_all(a: &App, songs: &[(&str, &str)], next: bool) -> Added {
    let songs = songs.iter().map(|(source, id)| (*entry(source, id)).clone()).collect();
    let (tell, came) = std::sync::mpsc::channel();
    a.player.run(move |b| tell.send(b.enqueue_all(songs, next)).unwrap());
    came.recv().unwrap()
}

fn row(i: usize) -> PhoneSong {
    let id = format!("{i:_<11}");
    PhoneSong::of_ytm(&id, id.clone(), "A".into(), String::new(), SONG_MS, String::new())
}

/// This device's player has the songs 0, 1, 2.
fn of_phone() -> App {
    let a = App::new();
    a.player
        .run(|b| b.play_phone((0..3).map(row).collect(), 0, None, None, false));
    a.pass(1_000);
    a
}

const ABC: [(&str, &str); 3] = [("ytm", "A"), ("ytm", "B"), ("ytm", "C")];

#[test]
fn an_album_put_next_plays_in_its_order() {
    // in this device's own list
    let a = of_phone();
    assert_eq!(put_all(&a, &ABC, true), Added::Yes);
    assert_eq!(next(&a), ["A", "B", "C", "1__________", "2__________"]);
    // at the end of what was put there by hand, as one song would go
    assert_eq!(put_all(&a, &[("ytm", "D"), ("ytm", "E")], false), Added::Yes);
    assert_eq!(next(&a)[..6], ["A", "B", "C", "D", "E", "1__________"]);
    // and one song put next is still the very next
    put(&a, "ytm", "F");
    assert_eq!(next(&a)[..3], ["F", "A", "B"]);

    // with songs of Spotify's among them the list becomes the app's queue
    let a = of_phone();
    assert_eq!(
        put_all(&a, &[("ytm", "A"), ("spotify", "S"), ("ytm", "C")], true),
        Added::Yes
    );
    assert!(a.player.shared().active);
    assert_eq!(next(&a), ["A", "S", "C", "1__________", "2__________"]);
    a.only_phone("ytm:0__________");

    // in the app's queue
    let a = App::new();
    let list = playlist(&["S1", "S2", "S3"]);
    a.player.run(move |b| b.shared_play(&list, 0, false, 0));
    a.pass(2_000);
    assert_eq!(put_all(&a, &ABC, true), Added::Yes);
    assert_eq!(next(&a), ["A", "B", "C", "S2", "S3"]);
    assert_eq!(put_all(&a, &[("spotify", "D"), ("ytm", "E")], false), Added::Yes);
    assert_eq!(next(&a), ["A", "B", "C", "D", "E", "S2", "S3"]);
    a.only_spotify("S1");
    // on another device Spotify is to take them in, which it does one at a time: the queue is not ahead of it
    a.answers();
    if let Some(d) = a.rig.w().answer.as_mut().and_then(|h| h.device.as_mut()) {
        d.id = "TV".into();
    }
    a.spotify.refresh(true);
    a.pass(500);
    assert_eq!(a.store.with(|s| s.output.kind), OutputKind::Connect);
    assert_eq!(
        put_all(&a, &[("spotify", "F"), ("spotify", "G")], true),
        Added::BySpotify
    );
    assert_eq!(put_all(&a, &ABC, true), Added::No);
    assert_eq!(next(&a)[0], "A");
}

/// Shuffled, they play in their order, and stay together where they were put once shuffle goes off.
#[test]
fn an_album_put_next_into_a_shuffled_list_keeps_its_order() {
    for shared in [false, true] {
        let a = App::new();
        if shared {
            let list = playlist(&["S1", "S2", "S3"]);
            a.player.run(move |b| b.shared_play(&list, 0, true, 0));
        } else {
            a.player
                .run(|b| b.play_phone((0..3).map(row).collect(), 0, None, None, true));
        }
        a.pass(2_000);
        put_all(&a, &ABC, true);
        assert_eq!(next(&a)[..3], ["A", "B", "C"]);
        a.player.run(|b| b.toggle_shuffle());
        a.pass(100);
        let after = next(&a);
        let at = after.iter().position(|t| t == "A").unwrap();
        assert_eq!(after[at..at + 3], ["A", "B", "C"], "{after:?}");
    }
}

/// Spotify's own list takes Spotify's songs itself; with others among them what plays becomes the app's queue.
#[test]
fn an_album_put_next_after_spotifys_own_list() {
    let a = App::new();
    a.play_spotify("S");
    a.pass(2_000);
    a.only_spotify("S");
    assert_eq!(
        put_all(&a, &[("spotify", "A"), ("spotify", "B")], true),
        Added::BySpotify
    );
    assert!(!a.player.shared().active);
    assert_eq!(put_all(&a, &ABC, true), Added::Yes);
    assert_eq!(next(&a)[..3], ["A", "B", "C"]);
    assert_eq!(put_all(&a, &[], true), Added::No);
    a.only_spotify("S");
}

// ---- the song before

#[test]
fn a_swipe_back_goes_to_the_song_before_from_anywhere_in_the_song() {
    // this device's player
    let a = of_phone();
    a.player.run(|b| b.next());
    a.pass(30_000);
    a.player.run(|b| b.previous());
    assert_eq!(a.shown().0, "ytm:1__________", "⏮ goes to the start first");
    a.pass(30_000);
    a.player.run(|b| b.previous_song());
    a.only_phone("ytm:0__________");

    // the app's queue
    let a = App::new();
    let list = playlist(&["S1", "S2", "S3"]);
    a.player.run(move |b| b.shared_play(&list, 1, false, 0));
    a.pass(30_000);
    a.only_spotify("S2");
    a.player.run(|b| b.previous());
    a.pass(1_000);
    assert_eq!(a.shown().0, "spotify:S2");
    a.pass(30_000);
    a.player.run(|b| b.previous_song());
    a.pass(2_000);
    a.only_spotify("S1");

    // a stand-in of a list
    let a = free(&IDS);
    over(&a);
    goes_to(&a, "S2");
    a.pass(30_000);
    a.player.run(|b| b.previous_song());
    a.pass(100);
    goes_to(&a, "S1");

    // Spotify's own list: its page is asked to go back, not to the song's start
    let a = App::new();
    a.play_spotify("S");
    a.pass(30_000);
    a.player.run(|b| b.previous());
    assert_eq!(a.rig.w().page_at(), 0);
    assert_eq!(a.rig.w().backs, 0);
    a.pass(30_000);
    a.player.run(|b| b.previous_song());
    a.pass(1);
    assert_eq!(a.rig.w().backs, 1);
}

/// The other device goes by the three seconds itself.
#[test]
fn a_remotes_swipe_back_goes_to_the_song_before() {
    let a = App::new();
    a.play_spotify("S");
    a.pass(30_000);
    a.rig.w().remote = true;
    a.player.run(|b| b.previous());
    a.player.run(|b| b.previous_song());
    assert_eq!(a.rig.w().far, [Far::Previous, Far::Seek(0), Far::Previous]);
}

/// Songs put next on a remote are the other device's to take: of every source, and nothing changes here.
#[test]
fn a_remotes_songs_put_next_go_to_the_device_playing() {
    let a = of_phone();
    let before = next(&a);
    a.rig.w().remote = true;
    assert_eq!(put_all(&a, &[("ytm", "A"), ("spotify", "S")], true), Added::There);
    assert_eq!(put_all(&a, &[], true), Added::No);
    match &a.rig.w().far[..] {
        [Far::Add { songs, next: true }] => {
            let titles: Vec<&str> = songs.iter().map(|e| &*e.title).collect();
            assert_eq!(titles, ["A", "S"]);
        }
        far => panic!("{far:?}"),
    }
    a.rig.w().remote = false;
    assert_eq!(next(&a), before);
}

// ---- what else

/// The sleep timer: a phone's processor may sleep, and what is put off waits meanwhile while the clock goes on.
#[test]
fn the_sleep_timer_is_in_time_after_the_processor_slept() {
    let a = of_phone();
    a.player.run(|b| b.sleep_in(30));
    a.pass(5 * 60_000);
    {
        let mut w = a.rig.w();
        w.now += 20 * 60_000;
        w.due.iter_mut().for_each(|d| d.0 += 20 * 60_000);
    }
    assert!(a.shown().1);
    a.pass(4 * 60_000);
    assert!(a.shown().1, "not before its time");
    a.pass(90_000);
    assert!(!a.shown().1, "at most half a minute late");
}

#[test]
fn starts_are_counted_but_for_those_from_another_device() {
    let a = App::new();
    let n = || a.player.starts();
    let was = n();
    a.play(file(7));
    assert_ne!(n(), was);
    a.pass(1_000);
    let was = n();
    a.player
        .run(|b| b.from_afar(|b| b.play_phone(vec![file(8)], 0, None, None, false)));
    a.pass(1_000);
    a.player.run(|b| b.toggle());
    a.player.run(|b| b.seek(0));
    assert_eq!(n(), was, "paused, sought");
    a.player.run(|b| b.toggle());
    assert_ne!(n(), was);
    // (the app's queue goes from song to song by itself)
    let list = playlist(&["S1", "S2"]);
    a.player.run(move |b| b.shared_play(&list, 0, false, 0));
    a.pass(1_000);
    let was = n();
    a.pass(SONG_MS + 5_000);
    assert_eq!(n(), was);
}
