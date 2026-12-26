//! ⏯ and seeks for another device (user 12-26: "PC 무손실 켜둔 상태에서는 리모컨 및 가사 눌러서 이동 등이 안되는듯"):
//! what was pressed stays shown until Spotify, which may tell of it late, shows it too.
mod rig;

use rig::{App, ME, SONG_MS};
use siren_play::spotify::{Device, Heard, OwnerTook};
use siren_play::state::{Repeat, Track};

const GET: &str = "GET /me/player";

fn device(id: &str) -> Device {
    Device {
        id: id.into(),
        name: "Somebody's PC".into(),
        kind: "Speaker".into(),
        active: true,
        restricted: false,
        volume: 100,
    }
}

fn heard(on: &str, song: &str, playing: bool, position_ms: i64) -> Heard {
    Heard {
        track: Some(Track {
            id: format!("spotify:{song}"),
            title: song.into(),
            artist: "A".into(),
            album: String::new(),
            duration_ms: SONG_MS,
            art: None,
            liked: false,
            album_id: String::new(),
            artist_id: String::new(),
            app_liked: false,
        }),
        playing,
        position_ms,
        shuffle: false,
        repeat: Repeat::Off,
        context_uri: None,
        device: Some(device(on)),
    }
}

/// The song `a` plays on the PC, 60 s into it.
fn on_the_pc() -> App {
    let app = App::new();
    app.rig.w().web.ready = false;
    let now = app.rig.w().now;
    app.spotify.answer(Some(heard("PC", "a", true, 60_000)), now);
    assert_eq!(app.shown(), ("spotify:a".into(), true));
    app.sent();
    app
}

/// Spotify says so from now on.
fn says(app: &App, h: Heard) {
    app.rig.w().answer = Some(h);
}

fn bar(app: &App) -> i64 {
    let now = app.rig.w().now;
    app.store.with(|s| s.playback.position_at(now))
}

fn asks(app: &App) -> usize {
    app.sent().iter().filter(|s| *s == GET).count()
}

#[test]
fn a_late_pause_stays_shown_and_is_done_with_at_the_answer_that_shows_it() {
    let app = on_the_pc();
    says(&app, heard("PC", "a", true, 61_000));
    app.spotify.toggle();
    assert!(!app.shown().1);
    app.pass(1_300);
    assert!(!app.shown().1, "Spotify is only late");
    assert_eq!(app.sent(), ["PUT /me/player/pause", GET]);
    says(&app, heard("PC", "a", false, 60_400));
    app.pass(1_200);
    assert_eq!((app.shown().1, bar(&app)), (false, 60_400));
    app.pass(20_000);
    assert_eq!(asks(&app), 1, "asked once more, and no longer");
}

#[test]
fn a_pause_that_never_comes_is_shown_for_what_it_is_after_the_last_check() {
    let app = on_the_pc();
    says(&app, heard("PC", "a", true, 63_000));
    app.spotify.toggle();
    let mut seen = Vec::new();
    for _ in 0..100 {
        app.pass(100);
        if seen.last() != Some(&app.shown().1) {
            seen.push(app.shown().1);
        }
        if seen.len() == 2 {
            break;
        }
    }
    assert_eq!(seen, [false, true], "back once");
    assert_eq!(app.rig.w().now, 100_000 + 3_600);
    app.pass(20_000);
    assert!(app.shown().1);
    assert_eq!(asks(&app), 3);
}

#[test]
fn what_is_done_at_once_is_asked_for_once() {
    for seek in [false, true] {
        let app = on_the_pc();
        says(&app, heard("PC", "a", seek, if seek { 121_000 } else { 60_000 }));
        if seek {
            app.spotify.seek(120_000);
        } else {
            app.spotify.toggle();
        }
        app.pass(20_000);
        assert_eq!(asks(&app), 1);
        assert_eq!(app.shown().1, seek);
    }
}

#[test]
fn an_old_place_does_not_pull_the_bar_back_after_a_seek() {
    let app = on_the_pc();
    says(&app, heard("PC", "a", true, 61_200));
    app.spotify.seek(120_000);
    app.pass(1_300);
    assert_eq!(app.sent(), ["PUT /me/player/seek?position_ms=120000", GET]);
    assert_eq!(bar(&app), 121_300);
    // (there, a little behind: a lossless song takes its time)
    says(&app, heard("PC", "a", true, 120_600));
    app.pass(1_100);
    assert_eq!(bar(&app), 120_600);
    app.pass(20_000);
    assert_eq!(asks(&app), 1);
}

#[test]
fn a_seek_that_never_comes_ends_where_the_song_really_is() {
    let app = on_the_pc();
    says(&app, heard("PC", "a", true, 63_600));
    app.spotify.seek(120_000);
    app.pass(3_500);
    assert_eq!(bar(&app), 123_500);
    app.pass(100);
    assert_eq!(bar(&app), 63_600);
    app.pass(20_000);
    assert_eq!(asks(&app), 3);
}

#[test]
fn a_pause_right_after_a_seek_waits_for_both() {
    let app = on_the_pc();
    app.spotify.seek(120_000);
    app.pass(500);
    // (paused already, and Spotify has not heard of the seek)
    says(&app, heard("PC", "a", false, 60_900));
    app.spotify.toggle();
    app.pass(1_300);
    assert_eq!((app.shown().1, bar(&app)), (false, 120_500));
    says(&app, heard("PC", "a", false, 120_300));
    app.pass(1_200);
    assert_eq!((app.shown().1, bar(&app)), (false, 120_300));
    // (the seek's own check was the pause's)
    assert_eq!(asks(&app), 2);
}

#[test]
fn each_button_replaces_what_the_last_one_waited_for() {
    let app = on_the_pc();
    says(&app, heard("PC", "a", true, 61_000));
    app.spotify.toggle();
    app.pass(600);
    app.spotify.toggle();
    app.pass(1_300);
    assert!(app.shown().1);
    app.pass(20_000);
    assert_eq!(asks(&app), 1);
}

#[test]
fn another_device_or_another_song_is_shown_at_once() {
    for (h, song) in [
        (heard("TV", "a", true, 61_000), "spotify:a"),
        (heard("PC", "b", true, 2_000), "spotify:b"),
    ] {
        let app = on_the_pc();
        says(&app, h.clone());
        app.spotify.toggle();
        app.pass(1_200);
        assert_eq!(app.shown(), (song.into(), true));
        assert_eq!(app.spotify.reported(), h.device);
        app.pass(20_000);
        assert_eq!(asks(&app), 1);
    }
    // (and no session anywhere)
    let app = on_the_pc();
    app.spotify.seek(120_000);
    app.pass(1_200);
    assert_eq!((app.shown().1, app.spotify.reported()), (false, None));
}

#[test]
fn a_command_spotify_refuses_is_not_waited_for() {
    let app = on_the_pc();
    says(&app, heard("PC", "a", true, 60_100));
    app.rig.w().refuses = Some(403);
    app.spotify.toggle();
    app.pass(100);
    assert!(app.shown().1);
}

#[test]
fn a_skip_keeps_its_own_guard() {
    let app = on_the_pc();
    app.spotify.toggle();
    says(&app, heard("PC", "a", true, 61_500));
    app.spotify.next();
    app.pass(1_600);
    assert_eq!(bar(&app), 0, "the song left is not shown again");
    says(&app, heard("PC", "b", true, 1_000));
    app.pass(1_500);
    assert_eq!(app.shown(), ("spotify:b".into(), true));
}

#[test]
fn its_own_player_is_asked_as_before() {
    let app = App::new();
    app.play_spotify("a");
    app.pass(30_000);
    app.only_spotify("a");
    app.sent();
    says(&app, heard(ME, "a", true, 5_000));
    app.spotify.seek(90_000);
    app.pass(1_000);
    app.spotify.toggle();
    app.pass(10_000);
    assert_eq!(app.shown(), ("spotify:a".into(), false));
    assert_eq!(app.sent(), [""; 0]);
}

/// The PC's player is that of the user's Siren there, which is in reach.
fn on_my_pc() -> App {
    let app = on_the_pc();
    app.rig.w().owner = OwnerTook::Took;
    app.rig.w().logged.clear();
    app
}

fn vias(app: &App) -> Vec<String> {
    let mut w = app.rig.w();
    w.logged.drain(..).filter(|l| l.contains(" via ")).collect()
}

#[test]
fn a_siren_presses_its_own_players_buttons_itself() {
    let app = on_my_pc();
    app.spotify.toggle();
    assert!(!app.shown().1);
    app.spotify.toggle();
    app.spotify.seek(120_000);
    app.spotify.toggle_shuffle();
    app.spotify.cycle_repeat();
    app.spotify.next();
    app.spotify.previous();
    app.pass(100);
    // (past its first seconds ⏮ goes back to the top)
    app.spotify.seek(30_000);
    app.spotify.previous();
    let told = [
        "Pause",
        "Play",
        "Seek(120000)",
        "Shuffle(true)",
        "Repeat(All)",
        "Next",
        "Previous",
        "Seek(30000)",
        "Seek(0)",
    ];
    app.pass(100);
    assert_eq!(
        app.sent(),
        told.map(|b| format!("PC {b}")),
        "nothing goes to Spotify's server"
    );
    let words = [
        "toggle", "toggle", "seek", "shuffle", "repeat", "next", "prev", "seek", "seek",
    ];
    assert_eq!(vias(&app), words.map(|b| format!("{b} via link")));
}

#[test]
fn what_was_pressed_there_is_looked_for_as_before() {
    let app = on_my_pc();
    says(&app, heard("PC", "a", true, 61_000));
    app.spotify.toggle();
    app.pass(1_300);
    assert_eq!(
        (app.sent(), app.shown().1),
        (vec!["PC Pause".into(), GET.into()], false)
    );
    says(&app, heard("PC", "a", false, 60_400));
    app.pass(20_000);
    assert_eq!((asks(&app), app.shown().1, bar(&app)), (1, false, 60_400));

    let app = on_my_pc();
    says(&app, heard("PC", "a", true, 61_500));
    app.spotify.next();
    app.pass(1_600);
    assert_eq!(bar(&app), 1_600, "the song left is not shown again");
    says(&app, heard("PC", "b", true, 1_000));
    app.pass(1_500);
    assert_eq!(app.shown(), ("spotify:b".into(), true));
    assert_eq!(app.sent(), ["PC Next", GET, GET]);
}

#[test]
fn a_player_that_is_no_sirens_or_out_of_reach_is_told_by_spotify() {
    for (owner, why) in [
        (OwnerTook::NoOwner, "no owner"),
        (OwnerTook::Unreachable, "unreachable"),
    ] {
        let app = on_the_pc();
        app.rig.w().owner = owner;
        app.rig.w().logged.clear();
        app.spotify.toggle();
        app.spotify.next();
        app.pass(100);
        assert_eq!(app.sent(), ["PUT /me/player/pause", "POST /me/player/next"]);
        assert_eq!(
            vias(&app),
            ["toggle", "next"].map(|b| format!("{b} via Spotify: {why}"))
        );
    }
}

#[test]
fn a_song_file_started_here_stops_the_song_there() {
    let app = on_my_pc();
    app.spotify.yield_to_other();
    app.pass(100);
    assert_eq!(app.sent(), ["PC Pause"]);
}

#[test]
fn its_own_player_asks_no_other_siren() {
    let app = App::new();
    app.rig.w().owner = OwnerTook::Took;
    app.play_spotify("a");
    app.pass(10_000);
    app.sent();
    app.spotify.toggle();
    app.spotify.seek(90_000);
    app.spotify.toggle_shuffle();
    app.spotify.next();
    app.pass(200);
    assert_eq!(
        app.sent(),
        ["PUT /me/player/shuffle?state=true&device_id=PHONE", "page next"]
    );
    assert_eq!(vias(&app), [""; 0]);
}
