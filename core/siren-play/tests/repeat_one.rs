//! 한 곡 반복 (repeat-one): the song on plays again at its end, whatever Spotify does with its own repeat and whether or not
//! its page says anything meanwhile. (User 12-24: "한곡반복 걸어놨는데 다음곡?이 넘어가질때 있네 / 곡 하나짜리 ep 재생할때인득",
//! Spotify.)

mod rig;

use rig::*;
use siren_play::Setting;
use siren_sync::Playlist;

/// The app with repeat-one on.
fn app() -> App {
    let a = App::new();
    a.set(Setting::Text("repeat", Some("track".into())));
    a
}

/// Repeat-one on, and Spotify leaves its own repeat off whatever it is asked; `end`: what it does at a song's end.
fn dropped(end: End) -> App {
    let a = app();
    (a.rig.w().web.keeps_off, a.rig.w().web.end) = (true, end);
    a
}

fn repeats(sent: &[String]) -> usize {
    sent.iter()
        .filter(|s| s.starts_with("PUT /me/player/repeat?state=track"))
        .count()
}

fn plays(a: &App) -> Vec<String> {
    std::mem::take(&mut a.rig.w().plays)
}

fn shown(a: &App) -> Vec<String> {
    std::mem::take(&mut a.rig.w().shown)
}

/// The song and place the page is at.
fn at(a: &App) -> (String, i64) {
    let w = a.rig.w();
    (w.web.song.clone(), w.page_at())
}

/// Reported: a single tapped again and again. Spotify turns its repeat off at every new play, and from the third on the app
/// left it off.
#[test]
fn a_song_started_again_and_again_keeps_spotifys_repeat() {
    let a = app();
    a.rig.w().web.end = End::Autoplay;
    for round in 1..=5 {
        a.play_single("S");
        a.pass(3_000);
        assert_eq!(repeats(&a.sent()), 1, "start {round}");
        assert_eq!(a.rig.w().web.repeat, 2, "start {round}");
    }
    // Spotify goes round by itself: nothing is asked of it
    a.pass(2 * SONG_MS);
    a.only_spotify("S");
    assert_eq!(a.sent(), Vec::<String>::new());
    assert_eq!(shown(&a), ["spotify:S"]);
}

/// Spotify's repeat is off and the page said nothing since the song began: at its end the same song plays again, and the
/// one Spotify went on to is never shown.
#[test]
fn the_song_plays_again_though_spotify_went_on_or_stopped() {
    for end in [End::Autoplay, End::LateAutoplay, End::HaltsFirst, End::Stops] {
        for mute in [false, true] {
            let why = format!("{end:?}, mute: {mute}");
            let a = dropped(end);
            a.rig.w().web.mute = mute;
            a.play_single("S");
            a.pass(3_000);
            for round in 1..=3 {
                a.pass(SONG_MS);
                let (song, ms) = at(&a);
                assert_eq!(song, "S", "{why}, round {round}");
                assert!(ms < 4_000, "{why}, round {round}: from its start, {ms}");
                a.only_spotify("S");
            }
            assert_eq!(shown(&a), ["spotify:S"], "{why}");
        }
    }
}

/// Spotify says it repeats the song and goes on all the same.
#[test]
fn it_plays_again_though_spotify_says_it_repeats() {
    let a = app();
    (a.rig.w().web.forgets, a.rig.w().web.end) = (true, End::Autoplay);
    a.play_single("S");
    a.pass(3_000);
    assert_eq!(a.rig.w().web.repeat, 2);
    for _ in 0..3 {
        a.pass(SONG_MS);
        a.only_spotify("S");
    }
    assert_eq!(shown(&a), ["spotify:S"]);
}

/// It is played again as part of what it was played from, so that ⏭ has the songs after it.
#[test]
fn what_it_plays_from_is_kept() {
    let a = dropped(End::Autoplay);
    a.play_single("S");
    a.pass(3_000);
    plays(&a);
    a.pass(SONG_MS);
    let body = plays(&a);
    assert_eq!(body.len(), 1);
    assert!(body[0].contains("\"context_uri\":\"spotify:album:SINGLE\"") && body[0].contains("spotify:track:S"));

    // a list of songs, from the one that was on
    let a = dropped(End::Autoplay);
    let uris: Vec<String> = ["R", "S", "T"].iter().map(|i| format!("spotify:track:{i}")).collect();
    a.player.run(|b| b.play_uris(uris, 1, 0, false));
    a.pass(3_000);
    a.only_spotify("S");
    plays(&a);
    a.pass(SONG_MS);
    a.only_spotify("S");
    let body = plays(&a);
    assert_eq!(body.len(), 1);
    assert!(
        body[0].contains("spotify:track:T") && body[0].contains("\"position\":1"),
        "{body:?}"
    );
}

/// A Spotify song of the app's own queue (songs of several sources): it repeats, and ⏭ goes on in the queue.
#[test]
fn a_song_of_the_apps_queue_repeats_too() {
    let a = dropped(End::Autoplay);
    let list = Playlist {
        id: "p".into(),
        name: "Mix".into(),
        tracks: vec![
            entry("spotify", "S"),
            entry("spotify", "T"),
            entry("ytm", "abcdefghijk"),
        ],
        ..Playlist::default()
    };
    a.player.run(move |b| b.shared_play(&list, 0, false, 0));
    a.pass(3_000);
    for _ in 0..3 {
        a.pass(SONG_MS);
        a.only_spotify("S");
    }
    assert_eq!(shown(&a), ["spotify:S"]);
    a.player.run(|b| b.next());
    a.pass(3_000);
    a.only_spotify("T");
    a.pass(SONG_MS);
    a.only_spotify("T");
    a.player.run(|b| b.next());
    a.pass(3_000);
    a.only_phone("ytm:abcdefghijk");
}

/// Spotify takes long to start it again, or loses the first ask: it still comes, and nothing else is shown meanwhile.
#[test]
fn it_is_asked_for_again_when_it_does_not_come() {
    let a = dropped(End::Autoplay);
    a.play_single("S");
    a.pass(3_000);
    a.rig.w().start_ms = Some(1_000_000);
    plays(&a);
    a.pass(SONG_MS - 2_000);
    assert_eq!(plays(&a).len(), 1);
    a.rig.w().start_ms = None;
    a.pass(6_000);
    assert_eq!(plays(&a).len(), 1);
    a.only_spotify("S");
    assert_eq!(shown(&a), ["spotify:S"]);

    // it never comes: what really plays is shown, and Spotify is not asked for ever
    let a = dropped(End::Autoplay);
    a.play_single("S");
    a.pass(3_000);
    a.rig.w().start_ms = Some(1_000_000);
    plays(&a);
    a.pass(SONG_MS + 30_000);
    assert_eq!(plays(&a).len(), 2);
    assert_eq!(a.shown().0, format!("spotify:{AUTOPLAYED}"));
}

/// The song after ⏭ is the one repeated then, however late in the song it was pressed and however slow Spotify is.
#[test]
fn a_song_the_user_goes_to_is_left_alone() {
    for (from, slow) in [(50_000, 200), (195_500, 200), (195_500, 3_500), (199_000, 3_500)] {
        let why = format!("at {from}, {slow} ms");
        let a = dropped(End::Autoplay);
        a.play_single("S");
        a.pass(START_MS + 100 + from);
        a.answers();
        a.player.run(|b| b.next());
        // (the page starts the next song by itself; the one left is quiet by then)
        a.rig.w().web.run += 1;
        plays(&a);
        a.pass(slow);
        a.cast("NEXT");
        a.pass(10_000);
        a.only_spotify("NEXT");
        assert_eq!(plays(&a), Vec::<String>::new(), "{why}");

        // the same with another song tapped
        let a = dropped(End::Autoplay);
        a.play_single("S");
        a.pass(START_MS + 100 + from);
        a.answers();
        a.rig.w().web.run += 1;
        a.rig.w().start_ms = Some(slow);
        a.play_single("OTHER");
        a.pass(10);
        plays(&a);
        a.pass(10_000);
        a.only_spotify("OTHER");
        assert_eq!(plays(&a), Vec::<String>::new(), "{why}");
    }
}

/// Another device starts a song here in the middle of this one: that one plays.
#[test]
fn a_song_started_from_another_device_is_left_alone() {
    let a = dropped(End::Autoplay);
    a.play_single("S");
    a.pass(100_000);
    a.cast("THEIRS");
    a.pass(5_000);
    a.only_spotify("THEIRS");

    // the page went round without a word, and is long past the end by the app's clock
    let a = app();
    a.play_single("S");
    a.pass(3_000);
    a.pass(SONG_MS - 5_000);
    a.rig.w().due.retain(|d| !matches!(d.1, Due::End(_) | Due::Tell));
    {
        let mut w = a.rig.w();
        (w.web.from, w.web.since) = (0, w.now + 2_000);
    }
    a.pass(100_000);
    plays(&a);
    a.cast("THEIRS");
    a.pass(5_000);
    a.only_spotify("THEIRS");
    assert_eq!(plays(&a), Vec::<String>::new());
}

/// Paused just before its end, here or from another device, it stays paused; and what another device starts here long after is
/// left alone.
#[test]
fn a_pause_stays_a_pause() {
    for (who, said) in [("here", true), ("here", false), ("there", true)] {
        let why = format!("paused {who}, the page said so: {said}");
        let a = dropped(End::Autoplay);
        a.play_single("S");
        a.pass(START_MS + 100 + 198_500);
        if who == "here" {
            a.player.run(|b| b.toggle());
        } else {
            let at = a.rig.w().page_at();
            a.rig.w().page_goes(false, at);
        }
        a.answers();
        if !said {
            a.rig.w().web.mute = true;
            a.rig.w().due.retain(|d| !matches!(d.1, Due::Tell));
        }
        plays(&a);
        a.pass(60_000);
        assert!(!a.shown().1 && !a.sounds().1, "{why}");
        a.cast("THEIRS");
        a.pass(5_000);
        a.only_spotify("THEIRS");
        assert_eq!(plays(&a), Vec::<String>::new(), "{why}");
    }
}

/// While it is started again a pause is still a pause, and ⏭ still ⏭.
#[test]
fn the_buttons_win_over_the_start_again() {
    let again = || {
        let a = dropped(End::Autoplay);
        a.play_single("S");
        a.pass(3_000);
        a.rig.w().start_ms = Some(1_000_000);
        a.pass(SONG_MS - 2_000);
        plays(&a);
        a
    };
    let a = again();
    a.player.run(|b| b.toggle());
    a.pass(30_000);
    assert_eq!(plays(&a), Vec::<String>::new());
    assert!(!a.sounds().1 && !a.shown().1);
    let a = again();
    a.player.run(|b| b.next());
    a.cast("NEXT");
    a.pass(30_000);
    a.only_spotify("NEXT");
    assert_eq!(plays(&a), Vec::<String>::new());
    // and a song of the phone's own
    let a = again();
    a.play(file(7));
    a.pass(30_000);
    a.only_phone("local:7");
    assert_eq!(plays(&a), Vec::<String>::new());
}

/// Two devices with other settings do not turn each other's repeat back for ever: twice a play.
#[test]
fn spotifys_repeat_is_put_back_at_most_twice_a_play() {
    let a = dropped(End::Autoplay);
    a.play_single("S");
    a.pass(1_000);
    for _ in 0..6 {
        a.tell();
        a.pass(5_000);
    }
    assert_eq!(repeats(&a.sent()), 2);
    a.play_single("S");
    a.pass(1_000);
    for _ in 0..6 {
        a.tell();
        a.pass(5_000);
    }
    assert_eq!(repeats(&a.sent()), 2, "a new play has its own two");
}

/// Without repeat-one Spotify goes on as it does.
#[test]
fn without_repeat_one_spotify_goes_on() {
    let a = App::new();
    a.rig.w().web.end = End::Autoplay;
    a.play_single("S");
    a.pass(SONG_MS + 3_000);
    a.only_spotify(AUTOPLAYED);
}

/// The phone's own player, as reported with a list of one song: it goes round at every end, with 자동 재생 on or off.
#[test]
fn the_phones_own_player_repeats_a_list_of_one_song() {
    for (song, id) in [(file(1), "local:1"), (ytm(), "ytm:abcdefghijk")] {
        for autoplay in [true, false] {
            let a = app();
            a.set(Setting::Flag("autoplay", autoplay));
            let song = song.clone();
            a.player.run(move |b| b.play_phone(vec![song], 0, None, None, false));
            for _ in 0..3 {
                a.pass(SONG_MS - 500);
                let on = a.rig.w().voices.iter().find(|v| v.1).map(|v| v.0);
                a.player.completed(on.expect("it sounds"));
                a.pass(500);
                a.only_phone(id);
            }
            assert_eq!(shown(&a), [id]);
        }
    }
}
