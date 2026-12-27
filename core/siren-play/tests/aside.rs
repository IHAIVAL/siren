//! The preview feed beside the player (docs/PREVIEW_FEED_PLAN.md 2.4): the song that plays stops for it and comes back, and
//! nothing else of the player moves.

mod rig;

use rig::*;
use siren_play::Focus;
use siren_play::spotify::{Device, Heard};
use siren_play::state::{OutputKind, Repeat};
use siren_sync::Playlist;

/// What the queue, the page of the song and the records of it go by.
fn left(a: &App) -> (Vec<String>, usize, Vec<String>, Vec<String>) {
    let (q, i) = a.player.phone_queue();
    let up = a.store.with(|s| s.up_next.iter().map(|t| t.id.clone()).collect());
    let q = q.iter().map(|s| s.uri.clone()).collect();
    (q, i, up, a.rig.w().shown.clone())
}

fn place(a: &App) -> i64 {
    a.store.with(|s| s.playback.position_at(a.rig.w().now))
}

#[test]
fn a_song_of_the_phones_waits_and_goes_on_where_it_was() {
    let a = App::new();
    a.player
        .run(|b| b.play_phone(vec![file(7), file(8), file(9)], 1, None, None, false));
    a.pass(30_000);
    a.only_phone("local:8");
    let before = left(&a);
    a.player.run(|b| b.step_aside());
    assert_eq!(a.shown(), ("local:8".into(), false), "it shows as paused at once");
    a.pass(299);
    assert_eq!(a.sounds(), (false, false), "and is silent when the feed starts");
    let at = place(&a);
    assert!((30_000..30_300).contains(&at), "{at}");
    a.pass(150_000);
    assert_eq!((left(&a), place(&a)), (before.clone(), at));
    a.player.run(|b| b.step_back());
    a.pass(1_000);
    a.only_phone("local:8");
    assert_eq!(place(&a), at + 1_000);
    assert_eq!(left(&a), before);
}

#[test]
fn a_song_of_spotifys_waits_too_and_nothing_is_asked_of_its_servers() {
    let a = App::new();
    a.play_spotify("S");
    a.pass(30_000);
    a.sent();
    let shown = a.rig.w().shown.clone();
    a.player.run(|b| b.step_aside());
    assert_eq!(a.shown(), ("spotify:S".into(), false));
    assert_eq!(a.rig.w().fades, [280], "a soft pause, though the setting is off");
    let at = place(&a);
    a.pass(150_000);
    assert_eq!((a.sounds(), place(&a)), ((false, false), at));
    a.player.run(|b| b.step_back());
    a.pass(1_000);
    a.only_spotify("S");
    assert_eq!((a.sent(), a.rig.w().shown.clone()), (Vec::new(), shown));
}

#[test]
fn a_feed_left_at_once_leaves_the_song_playing() {
    let a = App::new();
    a.play_spotify("S");
    a.pass(30_000);
    a.player.run(|b| b.step_aside());
    a.pass(100);
    a.player.run(|b| b.step_back());
    a.pass(2_000);
    a.only_spotify("S");
    a.play(file(7));
    a.pass(5_000);
    a.player.run(|b| b.step_aside());
    a.pass(100);
    a.player.run(|b| b.step_back());
    a.pass(2_000);
    a.only_phone("local:7");
}

#[test]
fn what_was_paused_before_stays_paused() {
    for spotify in [false, true] {
        let a = App::new();
        if spotify {
            a.play_spotify("S")
        } else {
            a.play(file(7))
        }
        a.pass(5_000);
        a.player.run(|b| b.toggle());
        a.pass(1_000);
        a.sent();
        a.player.run(|b| b.step_aside());
        a.pass(5_000);
        a.player.run(|b| b.step_back());
        a.pass(5_000);
        assert_eq!(a.sounds(), (false, false));
        assert_eq!(a.sent(), Vec::<String>::new());
    }
}

/// The user played it and paused it again, the headphones came out, another app plays: it is not the feed's any more.
#[test]
fn a_song_somebody_else_stopped_does_not_come_back() {
    let a = App::new();
    a.play(file(7));
    a.pass(5_000);
    a.player.run(|b| b.step_aside());
    a.pass(1_000);
    // (the feed's own sound takes the audio focus)
    a.player.run(|b| b.phone_focus(Focus::Loss));
    a.player.run(|b| b.stay_aside());
    a.pass(1_000);
    a.player.run(|b| b.step_back());
    a.pass(1_000);
    assert_eq!(a.sounds(), (false, false));
    // and another song put there meanwhile is not started either
    a.player.run(|b| b.toggle());
    a.pass(1_000);
    a.player.run(|b| b.step_aside());
    a.play(file(8));
    a.pass(1_000);
    a.player.run(|b| b.toggle());
    a.pass(1_000);
    a.player.run(|b| b.step_back());
    a.pass(1_000);
    assert_eq!(a.sounds(), (false, false));
}

#[test]
fn a_queue_of_several_sources_stays_what_it_is() {
    let a = App::new();
    let list = Playlist {
        id: "p".into(),
        name: "Mix".into(),
        tracks: vec![
            entry("ytm", "abcdefghijk"),
            entry("spotify", "S"),
            entry("spotify", "T"),
        ],
        ..Playlist::default()
    };
    a.player.run(move |b| b.shared_play(&list, 0, false, 0));
    a.pass(30_000);
    let before = (left(&a), a.player.shared().index);
    a.player.run(|b| b.step_aside());
    a.pass(600_000);
    assert_eq!((left(&a), a.player.shared().index), before);
    a.player.run(|b| b.step_back());
    a.pass(1_000);
    a.only_phone("ytm:abcdefghijk");
    assert!(a.player.shared().active);
    assert_eq!((left(&a), a.player.shared().index), before);
}

fn titles(a: &App) -> (String, Vec<String>) {
    a.store.with(|s| {
        let t = s.track.as_ref().map_or(String::new(), |t| t.title.clone());
        (t, s.up_next.iter().map(|t| t.title.clone()).collect())
    })
}

/// 재생 in the feed, from any source over a queue of any other: the song from its start, the queue after it.
#[test]
fn a_song_played_from_the_feed_has_the_queue_after_it() {
    let songs = [
        ("local", "50", "local:50"),
        ("ytm", "zyxwvutsrqp", "ytm:zyxwvutsrqp"),
        ("spotify", "N", "spotify:N"),
    ];
    for (source, id, shown) in songs {
        let new = || (*entry(source, id)).clone();
        let check = |a: &App, rest: &[&str]| {
            a.pass(3_000);
            assert_eq!(a.shown(), (shown.to_owned(), true));
            let (phone, web) = a.sounds();
            assert!(phone != web, "one of them sounds");
            assert!(place(a) <= 3_000, "from its start");
            // (as the app does on every state)
            a.player.run(|b| b.follow());
            assert_eq!(titles(a).1, rest, "{source}");
        };
        // over the phone's own list
        let a = App::new();
        a.player
            .run(|b| b.play_phone(vec![file(7), file(8), file(9)], 0, None, None, false));
        a.pass(30_000);
        a.player.run(|b| b.step_aside());
        a.pass(5_000);
        a.player.run(move |b| assert!(b.play_now(new())));
        check(&a, &["File 8", "File 9"]);
        // over the app's own queue
        let a = App::new();
        let list = Playlist {
            id: "p".into(),
            name: "Mix".into(),
            tracks: vec![
                entry("ytm", "abcdefghijk"),
                entry("spotify", "S"),
                entry("spotify", "T"),
            ],
            ..Playlist::default()
        };
        a.player.run(move |b| b.shared_play(&list, 0, false, 0));
        a.pass(30_000);
        a.player.run(|b| b.step_aside());
        a.pass(5_000);
        a.player.run(move |b| assert!(b.play_now(new())));
        check(&a, &["S", "T"]);
        // with nothing there it is played by itself
        let a = App::new();
        a.player.run(move |b| assert!(!b.play_now(new())));
    }
}

/// Another device plays on, its volume and all, and a remote sends it nothing.
#[test]
fn another_device_plays_on() {
    let a = App::new();
    a.rig.w().answer = Some(Heard {
        track: None,
        playing: true,
        position_ms: 5_000,
        shuffle: false,
        repeat: Repeat::Off,
        context_uri: None,
        device: Some(Device {
            id: "PC".into(),
            name: "PC".into(),
            kind: "Computer".into(),
            active: true,
            restricted: false,
            volume: 50,
        }),
    });
    a.spotify.refresh(true);
    a.pass(1_000);
    assert_eq!(a.store.with(|s| s.output.kind), OutputKind::Connect);
    a.sent();
    a.player.run(|b| b.step_aside());
    a.pass(2_000);
    a.player.run(|b| b.step_back());
    a.pass(2_000);
    assert!(a.store.with(|s| s.playback.playing));
    assert!(!a.sent().iter().any(|s| s.contains("pause") || s.contains("toggle")));
    assert_eq!(a.rig.w().fades, Vec::<i32>::new());

    let a = App::new();
    a.play(file(7));
    a.pass(1_000);
    a.rig.w().remote = true;
    a.player.run(|b| b.step_aside());
    a.pass(2_000);
    a.player.run(|b| b.step_back());
    a.pass(2_000);
    assert!(a.rig.w().far.is_empty());
    a.only_phone("local:7");
}
