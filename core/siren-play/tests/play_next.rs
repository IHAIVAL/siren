//! Songs put into what plays, against a made-up Spotify page and a made-up phone: what plays next is what the queue says,
//! whoever plays it.

mod rig;

use rig::*;
use siren_play::known::{Found, ListSong, RowKind, YtmRow};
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
