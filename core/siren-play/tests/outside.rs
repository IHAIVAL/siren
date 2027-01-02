//! Spotify started on this device from another one (Spotify Connect) while this device's own player has the song, against a
//! made-up Spotify page and a made-up phone: only one of the two may sound.

mod rig;

use rig::*;
use siren_play::Focus;
use siren_play::known::{Found, ListSong, RowKind, YtmRow};
use siren_play::spotify::{Device, Heard, NO_SOUND};
use siren_play::state::OutputKind;
use siren_sync::Playlist;
use std::sync::Arc;
use std::sync::atomic::{AtomicU64, Ordering::SeqCst};

const NO: Vec<String> = Vec::new();

#[test]
fn spotify_started_here_from_another_device_takes_over() {
    for (song, id) in [(file(7), "local:7"), (ytm(), "ytm:abcdefghijk")] {
        let a = App::new();
        a.play(song);
        a.pass(30_000);
        a.only_phone(id);
        a.cast("X");
        a.pass(1_500);
        a.only_spotify("X");
        assert_eq!(a.sent(), NO, "nothing is asked of Spotify, it plays already");
        assert!(!a.rig.w().focus, "the phone's player gave the audio focus up");
        assert_eq!(a.store.with(|s| s.output.kind), OutputKind::ThisPhone);
        let at = a.store.with(|s| s.playback.position_at(a.rig.w().now));
        assert!((1_000..=1_500).contains(&at), "at the song's own place: {at}");
        a.player.run(|b| b.next());
        a.pass(100);
        assert_eq!(a.sent(), ["page next"]);
        // and the phone's own songs take the player back when asked
        a.play(file(8));
        a.pass(5_000);
        a.only_phone("local:8");
    }
}

/// The phone's song may be silent by then: Spotify's sound takes the audio focus on Android.
#[test]
fn it_takes_over_a_song_the_audio_focus_paused() {
    let a = App::new();
    a.play(file(7));
    a.pass(30_000);
    a.cast("X");
    a.player.run(|b| b.phone_focus(Focus::Loss));
    a.pass(1_500);
    a.only_spotify("X");
}

#[test]
fn it_ends_a_queue_of_several_sources() {
    let a = App::new();
    let list = Playlist {
        id: "p".into(),
        name: "Mix".into(),
        tracks: vec![entry("ytm", "abcdefghijk"), entry("spotify", "S")],
        ..Playlist::default()
    };
    a.player.run(move |b| b.shared_play(&list, 0, false, 0));
    a.pass(30_000);
    a.only_phone("ytm:abcdefghijk");
    a.cast("X");
    a.pass(1_500);
    a.only_spotify("X");
    assert!(!a.player.shared().active);
    a.pass(20_000);
    a.only_spotify("X");
}

/// Spotify went from here to another device without a word of the page, and later comes back.
#[test]
fn it_takes_over_after_playing_on_another_device() {
    let a = App::new();
    a.play_spotify("S");
    a.pass(30_000);
    a.rig.w().web.playing = false;
    a.rig.w().answer = Some(Heard {
        track: None,
        playing: true,
        position_ms: 31_000,
        shuffle: false,
        repeat: siren_play::state::Repeat::Off,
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
    a.spotify.page_lost();
    a.pass(1_000);
    a.play(file(7));
    a.pass(30_000);
    a.only_phone("local:7");
    a.cast("X");
    a.pass(1_500);
    a.only_spotify("X");
}

/// What goes on elsewhere, and what the page says without playing, is no start here.
#[test]
fn nothing_else_stops_the_phones_song() {
    let a = App::new();
    a.play(file(7));
    a.pass(30_000);
    // another device plays
    let pc = Device {
        id: "PC".into(),
        name: "PC".into(),
        kind: "Computer".into(),
        active: true,
        restricted: false,
        volume: 50,
    };
    a.rig.w().answer = Some(Heard {
        track: None,
        playing: true,
        position_ms: 5_000,
        shuffle: false,
        repeat: siren_play::state::Repeat::Off,
        context_uri: None,
        device: Some(pc.clone()),
    });
    a.spotify.device_list(vec![pc]);
    a.spotify.refresh(true);
    a.pass(5_000);
    a.only_phone("local:7");
    // the session is moved here paused
    a.rig.w().web.song = "X".into();
    a.tell();
    a.pass(5_000);
    a.only_phone("local:7");
    // the page connects again, and says it plays while it stands still
    a.spotify.page_lost();
    a.spotify.page_ready(ME.into());
    a.pass(1_000);
    a.rig.w().web.stands = true;
    a.cast("X");
    a.pass(60_000);
    assert_eq!(a.shown(), ("local:7".into(), true));
    assert!(a.sounds().0);
    assert_eq!(a.sent(), NO);
}

/// While this device is another Siren's remote, the player it shows is that one's.
#[test]
fn a_remote_shows_the_other_siren() {
    let a = App::new();
    a.play(file(7));
    a.pass(30_000);
    a.rig.w().remote = true;
    a.player.run(|b| b.phone_pause_now());
    a.cast("X");
    a.pass(5_000);
    assert_eq!(a.shown().0, "local:7");
}

/// Spotify started on this device from its own app while it is another Siren's remote: whoever keeps the remote is told, once
/// the song goes on. What the page still says when this device has just become one is no start.
#[test]
fn a_start_from_outside_on_a_remote_is_told() {
    for spotify_before in [false, true] {
        let a = App::new();
        let told = Arc::new(AtomicU64::new(0));
        let count = told.clone();
        a.player.on_came_to_remote(move || {
            count.fetch_add(1, SeqCst);
        });
        if spotify_before {
            a.play_spotify("S");
        } else {
            a.play(file(7));
        }
        a.pass(30_000);
        a.rig.w().remote = true;
        a.store.show(|s| {
            let mut s = s.clone();
            s.output.kind = OutputKind::Siren;
            s
        });
        a.player.run(|b| b.phone_given_away());
        a.spotify.pause_own();
        a.pass(30_000);
        assert_eq!(told.load(SeqCst), 0, "{spotify_before}");
        a.cast("X");
        a.pass(5_000);
        assert_eq!(told.load(SeqCst), 1, "{spotify_before}");
        // (the remote ends, and Spotify takes the player)
        a.rig.w().remote = false;
        a.store.unshow(|s| s.output.kind = OutputKind::ThisPhone);
        a.player.run(|b| b.spotify_came());
        a.pass(2_000);
        a.only_spotify("X");
    }
}

/// The app's own play, Spotify slow to start it, and a song of the phone tapped meanwhile: the last one tapped plays.
#[test]
fn the_apps_own_late_start_is_no_start_from_outside() {
    for wait in [0, 100, 300, 420] {
        let a = App::new();
        a.play_spotify("S");
        a.pass(wait);
        a.play(file(7));
        a.pass(1_000);
        a.only_phone("local:7");
        a.pass(20_000);
        a.only_phone("local:7");
        assert!(!a.rig.w().said.contains(&NO_SOUND), "nothing is said of it");
        // later it is one
        a.cast("X");
        a.pass(1_500);
        a.only_spotify("X");
    }
}

/// On Android Spotify's late sound also takes the audio focus: the phone's song must not stay paused by it.
#[test]
fn a_late_start_that_takes_the_audio_focus_does_not_silence_the_phones_song() {
    // (the focus's word may come before the page's own, or after it)
    for told in [0, 40, 100, 600] {
        for wait in [0, 100, 300, 390] {
            let a = App::new();
            a.rig.w().takes_focus = Some(told);
            a.play_spotify("S");
            a.pass(wait);
            a.play(file(7));
            a.pass(3_000);
            a.only_phone("local:7");
            assert!(a.rig.w().focus, "it has the audio focus back");
            a.pass(20_000);
            a.only_phone("local:7");
            // another app's sound pauses it as ever
            a.player.run(|b| b.phone_focus(Focus::Loss));
            a.pass(5_000);
            assert_eq!(a.sounds(), (false, false));
        }
    }
}

/// The app's own late Spotify song, just paused again under the phone's, whose player has not heard of the audio focus yet.
fn hushed() -> App {
    let a = App::new();
    a.play_spotify("S");
    a.pass(100);
    a.play(file(7));
    a.pass(START_MS);
    assert_eq!(a.sounds(), (true, false), "the page was paused again");
    assert!(a.rig.w().due.iter().all(|d| !matches!(d.1, Due::FocusLost)));
    a
}

/// The app's thread stands still: what is due meanwhile comes after, in its order.
fn stall(a: &App, ms: i64) {
    a.rig.w().now += ms;
}

/// (seen on a slow emulator: the focus's word was handled 1.6 s and more after the page was paused, and the song stayed paused)
#[test]
fn nor_does_one_whose_word_the_app_comes_to_late() {
    // the word was there in time, the app was not
    for still in [1_600, 2_100, 3_000, 3_700] {
        let a = hushed();
        a.rig.w().after(200, Due::FocusLost);
        stall(&a, still);
        a.pass(1);
        assert_eq!(a.sounds(), (false, false), "handled only now");
        a.pass(1_000);
        a.only_phone("local:7");
        assert!(a.rig.w().focus, "it has the audio focus back");
        a.pass(20_000);
        a.only_phone("local:7");
    }
    // the page's sound is on that thread too: it asked for the focus after the app stood still
    let a = hushed();
    a.pass(100);
    stall(&a, 2_000);
    a.rig.w().after(400, Due::FocusLost);
    a.pass(3_000);
    a.only_phone("local:7");
    // slow all along, as the emulator was: it comes to a word up to a second late, again and again
    let a = hushed();
    a.rig.w().after(2_500, Due::FocusLost);
    for _ in 0..4 {
        a.pass(100);
        stall(&a, 900);
    }
    a.pass(1_000);
    a.only_phone("local:7");
    // late once more just before the song plays on
    let a = hushed();
    a.rig.w().after(200, Due::FocusLost);
    a.pass(250);
    stall(&a, 2_500);
    a.pass(1_000);
    a.only_phone("local:7");
}

/// Paused by hand, then a shared playlist that begins with a song of the phone, while a play of Spotify is still on its way.
/// (From a slow emulator's log, with its times: the page speaks twice, then the focus's word, and the app is late again.)
#[test]
fn nor_does_one_a_shared_playlist_begins_with() {
    for late in [0, 500, 1_600, 3_000, 3_900] {
        let a = App::new();
        a.play_spotify("S");
        a.pass(5_000);
        a.play_spotify("S");
        a.player.run(|b| b.toggle());
        let list = Playlist {
            id: "p".into(),
            name: "Mix".into(),
            tracks: vec![entry("ytm", "abcdefghijk"), entry("spotify", "S")],
            ..Playlist::default()
        };
        a.player.run(move |b| b.shared_play(&list, 0, false, 0));
        a.rig.w().due.retain(|d| !matches!(d.1, Due::Start(_)));
        a.pass(780);
        a.only_phone("ytm:abcdefghijk");
        // the page starts over it, and says so at once and half a second later
        {
            let mut w = a.rig.w();
            (w.web.song, w.web.playing, w.web.from, w.web.since) = ("S".into(), true, 0, w.now);
        }
        let first = a.word();
        a.rig.w().now += 508;
        let second = a.word();
        a.spotify.page_state(first);
        stall(&a, 1_325);
        a.spotify.page_state(second);
        a.player.run(|b| b.phone_focus(Focus::Loss));
        assert!(!a.sounds().0, "paused by the focus");
        stall(&a, 300 + late);
        a.pass(1_000);
        a.only_phone("ytm:abcdefghijk");
        a.pass(20_000);
        a.only_phone("ytm:abcdefghijk");
    }
}

/// Another app the user starts soon after keeps the sound: the app was not late, or not by that much.
#[test]
fn another_app_started_soon_after_is_not_played_over() {
    let silent = |a: &App, when: &str| {
        a.pass(10_000);
        assert_eq!(a.sounds(), (false, false), "{when}");
        assert!(!a.shown().1);
    };
    for ms in [1_600, 2_000, 2_500, 3_000, 3_500, 4_000] {
        let a = hushed();
        a.rig.w().after(ms, Due::FocusLost);
        silent(&a, &format!("{ms} ms after"));
    }
    // the app stood still for a second, and had time enough after that
    let a = hushed();
    a.pass(100);
    stall(&a, 1_000);
    a.rig.w().after(2_000, Due::FocusLost);
    silent(&a, "after a short halt");
    // it came to a word late that came late itself
    let a = hushed();
    a.rig.w().after(2_000, Due::FocusLost);
    a.pass(1_900);
    stall(&a, 1_500);
    silent(&a, "a late word of another app");
    // however late the app is, four seconds are the most
    let a = hushed();
    a.rig.w().after(200, Due::FocusLost);
    stall(&a, 4_500);
    silent(&a, "after a long halt");
}

/// The page says several times that the song plays before the app's pause reaches it. (Seen on a slow emulator, which came to
/// all of them at once: Spotify took over with the song already paused, and nothing sounded.)
#[test]
fn what_the_page_said_before_the_pause_took_hold_is_no_start_from_outside() {
    let late = || {
        let a = App::new();
        a.play_spotify("S");
        a.pass(100);
        a.play(file(7));
        a.rig.w().due.retain(|d| !matches!(d.1, Due::Start(_)));
        a.pass(4_000);
        let mut w = a.rig.w();
        (w.web.song, w.web.playing, w.web.from, w.web.since) = ("S".into(), true, 0, w.now);
        drop(w);
        a
    };
    let a = late();
    let mut said = Vec::new();
    for ms in [0, 540, 960] {
        a.rig.w().now += ms;
        said.push(a.word());
    }
    for s in said {
        a.spotify.page_state(s);
    }
    a.pass(1_000);
    a.only_phone("local:7");
    a.pass(20_000);
    a.only_phone("local:7");
    // later one from outside is one
    a.cast("X");
    a.pass(1_500);
    a.only_spotify("X");

    // played on in spite of the pause, somebody wants it
    let a = late();
    for _ in 0..5 {
        a.tell();
        a.rig.w().web.playing = true;
        a.rig.w().due.retain(|d| !matches!(d.1, Due::Tell));
        a.pass(1_000);
    }
    a.pass(1_500);
    a.only_spotify("S");
}

/// A pause of the user's own meanwhile stays.
#[test]
fn a_song_paused_by_hand_is_not_started_by_it() {
    let a = App::new();
    a.rig.w().takes_focus = Some(40);
    a.play_spotify("S");
    a.pass(100);
    a.play(file(7));
    a.pass(100);
    a.player.run(|b| b.toggle());
    a.pass(10_000);
    assert_eq!(a.sounds(), (false, false));
}

/// The same while another Spotify song still plays here.
#[test]
fn nor_is_the_next_of_two_spotify_songs() {
    let a = App::new();
    a.play_spotify("R");
    a.pass(30_000);
    a.only_spotify("R");
    a.play_spotify("S");
    a.pass(200);
    a.play(file(7));
    a.pass(1_000);
    a.only_phone("local:7");
    a.pass(20_000);
    a.only_phone("local:7");
}

/// A play still waiting for the page is not sent any more.
#[test]
fn a_play_not_sent_yet_is_dropped() {
    let a = App::new();
    a.rig.w().web.ready = false;
    a.play_spotify("S");
    a.pass(1_000);
    a.play(file(7));
    a.rig.w().web.ready = true;
    a.pass(20_000);
    a.only_phone("local:7");
    assert_eq!(a.sent(), NO);
}

/// Spotify, let go at the end of its song, goes on with one of its own choice.
#[test]
fn spotify_going_on_by_itself_is_no_start_from_outside() {
    let a = App::new();
    a.play_spotify("S");
    a.pass(30_000);
    a.rig.w().web.playing = false;
    a.tell();
    a.play(file(7));
    a.pass(700);
    a.cast("theirs");
    a.pass(1_000);
    a.only_phone("local:7");
    a.pass(20_000);
    a.only_phone("local:7");
}

/// 폴백 모드: Spotify goes past a song it can't play here, and YouTube Music plays that one. Spotify going on is no start
/// from outside, neither while the song is looked for nor after.
#[test]
fn the_song_spotify_went_on_to_is_no_start_from_outside() {
    let a = App::new();
    a.rig.w().fallback = true;
    let uris: Vec<String> = ["S", "GREY", "T"]
        .iter()
        .map(|i| format!("spotify:track:{i}"))
        .collect();
    for u in &uris {
        let w = ListSong {
            uri: u.clone(),
            title: u.clone(),
            artist: "A".into(),
            duration_ms: 200_000,
            art: None,
            album: String::new(),
            album_id: String::new(),
            playable: true,
            listed: false,
        };
        a.known.saw(w, None);
    }
    a.player
        .run(move |b| b.play_context("spotify:playlist:theirs", Some(uris[0].clone()), uris, 0, 0, false));
    a.pass(1_000);
    a.only_spotify("S");
    {
        let mut w = a.rig.w();
        let at = 199_000;
        w.page_goes(true, at);
    }
    a.pass(1_000);
    a.cast("T");
    a.pass(1_000);
    let ticket = a.rig.w().searches.pop().expect("GREY is looked for");
    assert!(!a.sounds().1, "Spotify is quiet meanwhile");
    a.pass(5_000);
    assert_eq!(a.sounds(), (false, false));
    let row = YtmRow {
        kind: RowKind::Song,
        id: "abcdefghijk".into(),
        title: "GREY".into(),
        subtitle: String::new(),
        artist: "A".into(),
        album: String::new(),
        album_id: String::new(),
        artist_id: String::new(),
        thumb: String::new(),
        duration_ms: 200_000,
        video_type: String::new(),
    };
    a.player.looked_up(ticket, Found::Song(Box::new(row)));
    a.pass(20_000);
    a.only_phone("ytm:abcdefghijk");
    // one that is started from outside ends the list
    a.cast("X");
    a.pass(1_500);
    a.only_spotify("X");
    a.pass(20_000);
    a.only_spotify("X");
}

/// A song handed over from another Siren starts as a play of this app.
#[test]
fn a_song_handed_over_starts_once() {
    let a = App::new();
    a.play(file(7));
    a.pass(30_000);
    a.player
        .run(|b| b.play_uris(vec!["spotify:track:S".into()], 0, 0, true));
    a.pass(3_000);
    a.only_spotify("S");
    assert_eq!(a.sent(), ["PUT /me/player/play?device_id=PHONE"]);
}

/// What the app asked Spotify to play here can be read without the brain: Siren 링크 hands it over as a whole.
#[test]
fn the_list_spotify_was_asked_to_play_is_told() {
    let a = App::new();
    let list = |a: &App| {
        let l = a.player.spotify_list();
        (l.context.clone(), l.uris.len(), l.at)
    };
    assert_eq!(list(&a), (None, 0, None));
    let uris: Vec<String> = (0..120).map(|i| format!("spotify:track:S{i}")).collect();
    let l = uris.clone();
    a.player.run(move |b| b.play_uris(l, 70, 0, false));
    a.pass(3_000);
    assert_eq!(list(&a), (None, 120, Some(70)));
    assert_eq!(*a.player.spotify_list().uris, uris);
    a.cast("S71");
    a.pass(1_000);
    assert_eq!(list(&a), (None, 120, Some(71)));

    let l = uris[..3].to_vec();
    let liked = "spotify:user:me:collection";
    a.player
        .run(move |b| b.play_context(liked, Some(l[2].clone()), l, 2, 0, false));
    a.pass(3_000);
    assert_eq!(list(&a), (Some(liked.into()), 3, Some(2)));
    a.play(file(7));
    a.pass(1_000);
    assert_eq!(list(&a), (None, 0, None));
}
