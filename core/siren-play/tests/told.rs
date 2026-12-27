//! Who is believed of what plays (docs/SPOTIFY_ROLES_PLAN.md): this device's own player, then another Siren of the user's
//! over the link, then Spotify's server; and that nothing is asked of that server which one of the first two knows.
mod rig;

use rig::{App, ME, SONG_MS, heard};
use siren_play::spotify::{OwnerTook, OwnerWord, PageState};
use siren_play::state::Repeat;

const GET: &str = "GET /me/player";
/// How long another Siren's word counts (siren-link's QUIET_MS).
const GOOD_MS: i64 = 25_000;

fn asks(app: &App) -> usize {
    app.sent().iter().filter(|s| *s == GET).count()
}

/// Everything that went to Spotify's server.
fn requests(app: &App) -> Vec<String> {
    let web = ["GET ", "PUT ", "POST "];
    app.sent()
        .into_iter()
        .filter(|s| web.iter().any(|w| s.starts_with(w)))
        .collect()
}

fn bar(app: &App) -> i64 {
    let now = app.rig.w().now;
    app.store.with(|s| s.playback.position_at(now))
}

// ---- this device's own player

/// It plays `b`, which it went on to from `a` a moment ago.
fn went_on() -> App {
    let app = App::new();
    app.play_spotify("a");
    app.pass(30_000);
    {
        let mut w = app.rig.w();
        w.web.song = "b".into();
        w.page_goes(true, 0);
    }
    app.pass(1_000);
    assert_eq!(app.shown(), ("spotify:b".into(), true));
    app.sent();
    app
}

fn answered(app: &App, h: siren_play::spotify::Heard) {
    let now = app.rig.w().now;
    app.spotify.answer(Some(h), now);
}

#[test]
fn an_old_answer_does_not_bring_back_the_song_the_own_player_has_left() {
    let app = went_on();
    answered(&app, heard(ME, "a", true, 30_500));
    assert_eq!((app.shown(), bar(&app)), (("spotify:b".into(), true), 1_000));
    // (nor stops it)
    answered(&app, heard(ME, "b", false, 0));
    assert_eq!((app.shown(), bar(&app)), (("spotify:b".into(), true), 1_000));
}

#[test]
fn an_answer_is_taken_when_the_own_player_plays_a_song_it_does_not_name() {
    let app = went_on();
    let said = PageState {
        track: None,
        track_id: String::new(),
        track_uri: String::new(),
        ..app.word()
    };
    app.spotify.page_state(said);
    answered(&app, heard(ME, "c", true, 5_000));
    assert_eq!(app.shown().0, "spotify:c");
}

#[test]
fn an_answer_is_taken_when_the_own_player_was_not_heard_for_a_while() {
    let app = went_on();
    app.rig.w().web.mute = true;
    app.pass(12_000);
    answered(&app, heard(ME, "c", true, 5_000));
    assert_eq!(app.shown().0, "spotify:c");
}

#[test]
fn an_answer_that_names_another_device_is_taken_at_once() {
    let app = went_on();
    answered(&app, heard("TV", "c", true, 5_000));
    assert_eq!(app.shown().0, "spotify:c");
    assert_eq!(app.spotify.reported().unwrap().id, "TV");
}

#[test]
fn an_answer_puts_right_a_button_the_own_player_said_nothing_of() {
    let app = went_on();
    app.spotify.toggle();
    // (its page is gone, or did not do it)
    app.rig.w().due.retain(|(_, d)| !matches!(d, rig::Due::Tell));
    app.rig.w().answer = Some(heard(ME, "b", true, 2_600));
    assert!(!app.shown().1);
    app.pass(2_000);
    assert!(app.shown().1);
}

#[test]
fn a_device_that_plays_asks_nothing_when_another_siren_goes_on() {
    let app = went_on();
    app.spotify.others_moved(&["pc".into()]);
    app.pass(100);
    assert_eq!(asks(&app), 0);
    // (paused, it may have been taken over)
    app.spotify.toggle();
    app.pass(500);
    app.rig.w().answer = Some(heard("PC", "c", true, 1_000));
    app.spotify.others_moved(&["pc".into()]);
    app.pass(100);
    assert_eq!((asks(&app), app.shown().0), (1, "spotify:c".into()));
}

// ---- its shuffle and its repeat

/// The own player plays `a`; `itself`: it takes its shuffle and its repeat, as Soloist does.
fn plays(itself: bool) -> App {
    let app = App::new();
    app.rig.w().options = itself;
    app.play_spotify("a");
    app.pass(10_000);
    app.sent();
    app
}

#[test]
fn shuffle_and_repeat_go_to_a_player_that_takes_them() {
    let app = plays(true);
    app.spotify.toggle_shuffle();
    for _ in 0..3 {
        app.spotify.cycle_repeat();
        app.pass(1_000);
    }
    let told = [
        "page shuffle true",
        "page repeat context",
        "page repeat track",
        "page repeat off",
    ];
    assert_eq!(app.sent(), told);
}

#[test]
fn shuffle_and_repeat_of_the_web_player_go_to_spotify_as_before() {
    let app = plays(false);
    app.spotify.toggle_shuffle();
    app.spotify.cycle_repeat();
    app.pass(1_000);
    let told = [
        "PUT /me/player/shuffle?state=true&device_id=PHONE",
        "PUT /me/player/repeat?state=context&device_id=PHONE",
    ];
    assert_eq!(app.sent(), told);
}

#[test]
fn a_repeat_spotify_dropped_is_put_back_by_the_player_itself() {
    let app = plays(true);
    app.spotify.cycle_repeat();
    app.pass(1_000);
    app.sent();
    app.rig.w().web.repeat = 0;
    app.tell();
    app.pass(1_000);
    assert_eq!(app.sent(), ["page repeat context"]);
}

#[test]
fn what_the_player_refuses_goes_to_spotify_once() {
    let app = plays(true);
    app.spotify.toggle_shuffle();
    app.spotify.cycle_repeat();
    app.sent();
    // (a repeat is two commands, and both may be refused)
    for shuffle in [true, false, false, true] {
        app.spotify.option_refused(shuffle);
    }
    app.pass(100);
    let told = [
        "PUT /me/player/shuffle?state=true&device_id=PHONE",
        "PUT /me/player/repeat?state=context&device_id=PHONE",
    ];
    assert_eq!(app.sent(), told);
}

// ---- another Siren's player

fn word(song: &str, playing: bool, position_ms: i64) -> OwnerWord {
    OwnerWord {
        siren: "pc".into(),
        song: format!("spotify:{song}"),
        title: song.into(),
        duration_ms: SONG_MS,
        playing,
        position_ms,
        shuffle: false,
        repeat: Repeat::Off,
        volume: 80,
        good_ms: 0,
    }
}

/// The PC's Siren says so now, over the link.
fn says(app: &App, w: OwnerWord) {
    {
        let mut r = app.rig.w();
        let now = r.now;
        r.word = Some(("PC".into(), w, now));
        r.word_until = now + GOOD_MS;
    }
    app.spotify.owner_spoke();
}

/// Time goes on with the PC in reach: something is heard of it every 15 s, and this device's screen looks when it is due.
fn pass_in_reach(app: &App, ms: i64) {
    let end = app.rig.w().now + ms;
    let mut look = app.rig.w().now;
    while app.rig.w().now < end {
        app.pass(1_000);
        let now = app.rig.w().now;
        if now % 15_000 < 1_000 {
            app.rig.w().word_until = now + GOOD_MS;
        }
        if now >= look {
            app.spotify.look(false);
            look = now + app.spotify.poll_ms();
        }
    }
}

/// `a` plays on the PC, 60 s into it, and the PC's Siren is in reach.
fn on_my_pc() -> App {
    let app = App::new();
    app.rig.w().web.ready = false;
    app.rig.w().owner = OwnerTook::Took;
    says(&app, word("a", true, 60_000));
    answered(&app, heard("PC", "a", true, 60_000));
    assert_eq!(app.shown(), ("spotify:a".into(), true));
    app.sent();
    app
}

#[test]
fn a_song_there_is_asked_for_once_and_its_buttons_not_at_all() {
    let app = on_my_pc();
    pass_in_reach(&app, 100_000);
    assert_eq!(requests(&app), [""; 0], "it plays on");
    for (playing, at) in [(false, 100_000), (true, 100_000), (true, 20_000)] {
        says(&app, word("a", playing, at));
        assert_eq!((app.shown().1, bar(&app)), (playing, at), "shown at once");
        pass_in_reach(&app, 5_000);
    }
    says(
        &app,
        OwnerWord {
            shuffle: true,
            repeat: Repeat::One,
            ..word("a", true, 25_000)
        },
    );
    assert_eq!(app.store.with(|s| (s.shuffle, s.repeat)), (true, Repeat::One));
    pass_in_reach(&app, 5_000);
    assert_eq!(requests(&app), [""; 0]);

    // the next song: its name and cover, once
    app.rig.w().answer = Some(heard("PC", "b", true, 900));
    says(&app, word("b", true, 0));
    pass_in_reach(&app, 60_000);
    assert_eq!(app.shown(), ("spotify:b".into(), true));
    assert_eq!(bar(&app), 60_000, "by its own clock, not Spotify's");
    assert_eq!(requests(&app), [GET]);
}

#[test]
fn an_hour_of_songs_there_takes_one_request_a_song_and_a_pause_none() {
    let app = on_my_pc();
    let songs = 18;
    for n in 0..songs {
        let song = format!("song{n}");
        app.rig.w().answer = Some(heard("PC", &song, true, 1_000));
        says(&app, word(&song, true, 0));
        app.spotify.others_moved(&["pc".into()]);
        pass_in_reach(&app, SONG_MS);
    }
    assert_eq!(asks(&app), songs);
    says(&app, word("song17", false, SONG_MS - 5_000));
    app.spotify.others_moved(&[]);
    pass_in_reach(&app, 3_600_000);
    assert_eq!(asks(&app), 0);
}

/// The same hour with a Siren that tells nothing of its player, as before: what the count above is held against.
#[test]
fn without_its_word_the_playback_there_is_asked_for_as_before() {
    let app = on_my_pc();
    app.rig.w().word = None;
    let look = |song: &str, playing: bool, ms: i64| {
        let end = app.rig.w().now + ms;
        loop {
            let left = end - app.rig.w().now;
            if left <= 0 {
                break;
            }
            app.pass(app.spotify.poll_ms().min(left));
            app.rig.w().answer = Some(heard("PC", song, playing, bar(&app)));
            app.spotify.look(false);
            app.pass(0);
        }
    };
    let songs = 18;
    for n in 0..songs {
        let song = format!("song{n}");
        app.rig.w().answer = Some(heard("PC", &song, true, 1_500));
        // (the link told only that the song there is another one)
        app.pass(1_500);
        app.spotify.others_moved(&["pc".into()]);
        app.pass(0);
        look(&song, true, SONG_MS - 1_500);
    }
    assert_eq!(asks(&app), 4 * songs);
    app.rig.w().answer = Some(heard("PC", "song17", false, 100_000));
    app.spotify.refresh(true);
    app.pass(0);
    app.sent();
    look("song17", false, 3_600_000);
    assert_eq!(asks(&app), 40);
}

#[test]
fn an_answer_that_names_the_song_before_is_dropped_and_asked_again() {
    let app = on_my_pc();
    app.rig.w().answer = Some(heard("PC", "a", true, 70_000));
    // (another length, or the two could be one recording)
    let b = || OwnerWord {
        duration_ms: 150_000,
        ..word("b", true, 0)
    };
    says(&app, b());
    app.pass(1_300);
    assert_eq!((asks(&app), bar(&app)), (1, 61_300), "nothing of the old song is taken");
    let mut h = heard("PC", "b", true, 2_000);
    h.track.as_mut().unwrap().duration_ms = 150_000;
    app.rig.w().answer = Some(h);
    pass_in_reach(&app, 30_000);
    assert_eq!((asks(&app), app.shown().0, bar(&app)), (1, "spotify:b".into(), 31_300));
}

#[test]
fn a_spotify_that_stays_with_another_song_is_asked_three_times_and_then_believed() {
    let app = on_my_pc();
    let mut h = heard("PC", "z", true, 7_000);
    h.track.as_mut().unwrap().duration_ms = 90_000;
    app.rig.w().answer = Some(h);
    says(&app, word("b", true, 0));
    pass_in_reach(&app, 60_000);
    assert_eq!((asks(&app), app.shown().0), (3, "spotify:z".into()));
}

/// Spotify's server names one recording by another id than the player does.
#[test]
fn another_id_of_the_same_recording_is_the_same_song() {
    let app = on_my_pc();
    app.rig.w().answer = Some(heard("PC", "b-here", true, 1_000));
    says(&app, word("b-there", true, 0));
    pass_in_reach(&app, 30_000);
    says(&app, word("b-there", false, 30_000));
    assert_eq!((app.shown(), bar(&app)), (("spotify:b-here".into(), false), 30_000));
    pass_in_reach(&app, 30_000);
    assert_eq!(asks(&app), 1);
    // (the next song is another one, though it is just as long)
    app.rig.w().answer = Some(heard("PC", "c", true, 1_000));
    says(&app, word("c", true, 0));
    pass_in_reach(&app, 5_000);
    assert_eq!((asks(&app), app.shown().0), (1, "spotify:c".into()));
}

#[test]
fn the_buttons_there_are_seen_by_its_word_alone() {
    let app = on_my_pc();
    app.spotify.toggle();
    // (what it said before it heard the button does not turn that back)
    says(&app, word("a", true, 60_200));
    assert!(!app.shown().1);
    app.pass(200);
    says(&app, word("a", false, 60_300));
    assert_eq!((app.shown().1, bar(&app)), (false, 60_300));
    app.spotify.toggle();
    says(&app, word("a", true, 60_300));
    app.spotify.seek(120_000);
    app.pass(300);
    says(&app, word("a", true, 120_100));
    app.pass(5_000);
    assert_eq!(bar(&app), 125_300);
    assert_eq!(app.sent(), ["PC Pause", "PC Play", "PC Seek(120000)"]);

    app.spotify.next();
    assert_eq!(bar(&app), 0);
    app.rig.w().answer = Some(heard("PC", "b", true, 1_000));
    app.pass(300);
    says(&app, word("b", true, 0));
    app.pass(5_000);
    assert_eq!((app.shown().0, bar(&app)), ("spotify:b".into(), 5_000));
    assert_eq!(app.sent(), ["PC Next", GET]);
}

#[test]
fn a_button_that_did_nothing_there_is_shown_so_without_asking() {
    let app = on_my_pc();
    app.spotify.toggle();
    app.pass(20_000);
    assert_eq!((app.shown().1, bar(&app)), (true, 80_000));
    // (⏭ at the end of a list)
    app.spotify.next();
    app.pass(4_000);
    assert_eq!(bar(&app), 84_000);
    assert_eq!(app.sent(), ["PC Pause", "PC Next"]);
}

#[test]
fn a_quiet_link_hands_the_playback_back_to_spotify() {
    let app = on_my_pc();
    assert_eq!(app.spotify.poll_ms(), GOOD_MS);
    app.pass(GOOD_MS - 1);
    app.spotify.look(false);
    app.pass(0);
    assert_eq!(asks(&app), 0);
    app.rig.w().answer = Some(heard("PC", "a", false, 70_000));
    app.pass(app.spotify.poll_ms());
    app.spotify.look(false);
    app.pass(0);
    assert_eq!((asks(&app), app.shown().1, bar(&app)), (1, false, 70_000));
    // (from here on by the rules for any device)
    assert_eq!(app.spotify.poll_ms(), 90_000);
    app.spotify.toggle();
    app.pass(5_000);
    assert_eq!(app.sent(), ["PC Play", GET, GET, GET]);
}

#[test]
fn another_siren_that_begins_is_asked_about_when_the_one_shown_stands_still() {
    let app = on_my_pc();
    app.spotify.others_moved(&["tablet".into()]);
    app.pass(100);
    assert_eq!(asks(&app), 0, "the PC says that it plays");
    says(&app, word("a", false, 60_000));
    app.spotify.others_moved(&["pc".into()]);
    app.pass(100);
    assert_eq!(asks(&app), 0);
    app.rig.w().answer = Some(heard("TAB", "c", true, 1_000));
    app.spotify.others_moved(&["tablet".into()]);
    app.pass(100);
    assert_eq!((asks(&app), app.shown().0), (1, "spotify:c".into()));
}

#[test]
fn coming_on_screen_asks_nothing_of_a_playback_in_reach() {
    let app = on_my_pc();
    app.pass(5_000);
    app.spotify.foreground();
    app.spotify.shown();
    app.pass(5_000);
    assert_eq!(asks(&app), 0);
}

#[test]
fn a_new_play_there_is_confirmed_by_its_siren() {
    let app = on_my_pc();
    app.pass(60_000);
    app.rig.w().word_until += 60_000;
    app.sent();
    app.spotify.play_uris(vec!["spotify:track:b".into()], 0, 0, false);
    app.rig.w().answer = Some(heard("PC", "b", true, 1_000));
    app.pass(400);
    says(&app, word("b", true, 0));
    app.pass(10_000);
    assert_eq!(app.shown(), ("spotify:b".into(), true));
    assert_eq!(app.sent(), ["PUT /me/player/play?device_id=PC", GET]);
    assert!(app.rig.w().said.is_empty());
}

#[test]
fn the_repeat_shown_is_the_other_users_and_the_button_goes_on_from_it() {
    let app = on_my_pc();
    says(
        &app,
        OwnerWord {
            repeat: Repeat::All,
            ..word("a", true, 61_000)
        },
    );
    app.pass(5_000);
    assert_eq!(app.sent(), [""; 0], "it is not turned back to this device's own");
    assert_eq!(app.spotify.cycle_repeat(), Repeat::One);
    assert_eq!(app.sent(), ["PC Repeat(One)"]);
}

#[test]
fn a_queue_played_there_keeps_its_order_over_the_link() {
    let app = on_my_pc();
    app.spotify.of_queue(true);
    says(
        &app,
        OwnerWord {
            shuffle: true,
            ..word("a", true, 61_000)
        },
    );
    assert_eq!(app.sent(), ["PC Shuffle(false)"]);
}

// ---- the volume

fn drag(app: &App) {
    for v in 0..=30 {
        app.spotify.set_remote_volume(50 + v, v == 30);
        app.pass(100);
    }
}

#[test]
fn the_volume_there_goes_over_the_link() {
    let app = on_my_pc();
    assert_eq!(app.spotify.remote_volume(), 80, "as that Siren says");
    drag(&app);
    let sent = app.sent();
    assert!(sent.iter().all(|s| s.starts_with("PC Volume(")), "{sent:?}");
    assert_eq!(sent.last().unwrap(), "PC Volume(80)");
    // (its word of the drag's middle does not move the bar back)
    app.spotify.set_remote_volume(40, true);
    says(&app, word("a", true, 63_000));
    assert_eq!(app.spotify.remote_volume(), 40);
    app.pass(2_000);
    says(
        &app,
        OwnerWord {
            volume: 25,
            ..word("a", true, 65_000)
        },
    );
    assert_eq!(app.spotify.remote_volume(), 25);
}

#[test]
fn without_the_link_a_dragged_volume_asks_twice_a_second_at_most() {
    let app = on_my_pc();
    app.rig.w().word = None;
    drag(&app);
    let sent = app.sent();
    assert_eq!(sent.len(), 7, "{sent:?}");
    assert_eq!(
        sent.last().unwrap(),
        "PUT /me/player/volume?volume_percent=80&device_id=PC"
    );
}

#[test]
fn a_volume_from_afar_is_the_own_players_only_while_it_has_the_playback() {
    let app = plays(true);
    app.spotify.set_own_volume(35);
    assert_eq!(app.sent(), ["page volume 35"]);
    let app = on_my_pc();
    app.spotify.set_own_volume(35);
    assert_eq!(app.sent(), [""; 0]);
}
