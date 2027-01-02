//! A queue handed over from another of the user's devices, whose songs are played from the files there: what happens when
//! that device leaves. Its songs are never passed over, nor the playback ended, without a word.

mod rig;

use rig::*;
use siren_play::Setting;
use siren_play::song::PhoneSong;
use siren_play::state::{Place, PlaceKind};

/// Song 1 of the queue plays; the songs of `kept` are copied here.
fn queue(songs: Vec<PhoneSong>, kept: &[i64]) -> App {
    let a = App::new();
    a.rig.w().kept = kept.iter().map(|id| format!("link.tab.{id}")).collect();
    a.player.run(|b| b.play_phone(songs, 0, None, None, false));
    a.pass(1_000);
    a
}

fn said(a: &App) -> Vec<String> {
    let l = std::mem::take(&mut a.rig.w().unreachable);
    l.into_iter().map(|s| s.unwrap_or_default()).collect()
}

/// The playing song comes to its end.
fn ends(a: &App) {
    a.pass(SONG_MS - 1_000);
    let v = a.rig.w().voices.iter().find(|v| v.1).unwrap().0;
    a.player.completed(v);
    a.rig
        .w()
        .voices
        .iter_mut()
        .filter(|x| x.0 == v)
        .for_each(|x| x.1 = false);
    a.pass(1_000);
}

#[test]
fn the_songs_further_on_are_told_ahead() {
    let a = queue(vec![lent(1), lent(2), file(3), lent(4)], &[]);
    assert_eq!(a.rig.w().later, ["link.tab.2", "link.tab.4"]);
}

#[test]
fn the_queue_stops_and_says_so_when_the_rest_is_away() {
    let a = queue(vec![lent(1), lent(2), lent(3)], &[1, 2]);
    // (with ∞ on, which would go on with this device's own songs)
    a.rig.w().library = vec![file(50), file(51)];
    a.rig.w().away = true;
    ends(&a);
    a.only_phone("local:net.link.tab.2");
    assert!(said(&a).is_empty(), "what is copied plays on");
    ends(&a);
    assert_eq!(a.sounds(), (false, false));
    assert_eq!(a.shown(), ("local:net.link.tab.2".into(), false));
    assert_eq!(said(&a), [lent(3).title]);
    // it is back
    a.rig.w().away = false;
    a.player.run(|b| b.next());
    a.pass(1_000);
    a.only_phone("local:net.link.tab.3");
    assert!(said(&a).is_empty());
}

#[test]
fn songs_passed_over_are_said() {
    for gapless in [true, false] {
        let a = App::new();
        a.set(Setting::Flag("gapless", gapless));
        a.rig.w().away = true;
        a.player
            .run(|b| b.play_phone(vec![file(1), lent(2), file(3)], 0, None, None, false));
        a.pass(1_000);
        ends(&a);
        a.only_phone("local:3");
        assert_eq!(said(&a), [lent(2).title], "gapless: {gapless}");
    }
}

#[test]
fn next_over_them_is_said_too() {
    let a = queue(vec![file(1), lent(2), file(3)], &[]);
    a.rig.w().away = true;
    a.player.run(|b| b.next());
    a.pass(1_000);
    a.only_phone("local:3");
    assert_eq!(said(&a), [lent(2).title]);
}

#[test]
fn one_picked_is_said_by_its_own_name() {
    let a = queue(vec![file(1), lent(2), lent(3)], &[]);
    a.rig.w().away = true;
    a.player.run(|b| b.jump(1));
    a.pass(1_000);
    a.only_phone("local:1");
    assert_eq!(said(&a), [lent(3).title]);
}

#[test]
fn a_song_found_elsewhere_takes_the_place_of_one_that_is_away() {
    let a = queue(vec![lent(1), lent(2), file(3), lent(4)], &[1, 4]);
    a.rig.w().away = true;
    let found = [
        ("local:net.link.tab.1".to_owned(), file(60)),
        ("local:net.link.tab.2".into(), ytm()),
        ("local:3".into(), file(61)),
        ("local:net.link.tab.4".into(), file(62)),
    ];
    a.player.run(move |b| b.queue_replace(&found));
    let ids: Vec<String> = a.store.get().up_next.iter().map(|t| t.id.clone()).collect();
    assert_eq!(
        ids,
        ["ytm:abcdefghijk", "local:3", "local:net.link.tab.4"],
        "only what can't be had"
    );
    a.only_phone("local:net.link.tab.1");
    ends(&a);
    a.only_phone("ytm:abcdefghijk");
    assert!(said(&a).is_empty());
}

/// A queue of several sources, handed over as a list.
#[test]
fn a_queue_of_several_sources_passes_over_them_too() {
    let a = App::new();
    a.rig.w().away = true;
    a.rig.w().library_read = true;
    let songs =
        ["1", "net.link.tab.2", "net.link.tab.3", "4", "net.link.tab.5"].map(|id| (*entry("local", id)).clone());
    let at = Place {
        kind: PlaceKind::Playlist,
        name: "Mix".into(),
        art: None,
        uri: None,
        count: 5,
    };
    a.player.run(move |b| b.play_list(songs.to_vec(), at, 0, false, 0));
    a.pass(1_000);
    a.only_phone("local:1");
    ends(&a);
    a.only_phone("local:4");
    assert_eq!(said(&a), [lent(2).title]);
    // only one that is away is left: the queue stays where it is
    ends(&a);
    assert_eq!(a.sounds(), (false, false));
    assert_eq!(a.shown(), ("local:4".into(), false));
    assert_eq!(said(&a), [lent(5).title]);
    a.rig.w().away = false;
    a.player.run(|b| b.next());
    a.pass(1_000);
    a.only_phone("local:net.link.tab.5");
}

/// A row of a shared playlist whose file is on a device that is not in reach (01-02): said with its name, not silence.
#[test]
fn one_picked_in_a_queue_of_several_sources_is_said_and_shuffle_starts_from_one_that_is_here() {
    let list = || {
        ["net.link.tab.1", "4", "net.link.tab.2"]
            .map(|id| (*entry("local", id)).clone())
            .to_vec()
    };
    let at = || Place {
        kind: PlaceKind::Playlist,
        name: "Mix".into(),
        art: None,
        uri: None,
        count: 3,
    };
    let a = App::new();
    a.rig.w().library_read = true;
    a.player.run(move |b| b.play_list(list(), at(), 0, false, 0));
    a.pass(1_000);
    a.only_phone("local:net.link.tab.1");
    assert!(said(&a).is_empty(), "its device is there");

    let a = App::new();
    a.rig.w().library_read = true;
    a.rig.w().away = true;
    a.player.run(move |b| b.play_list(list(), at(), 0, false, 0));
    a.pass(1_000);
    assert_eq!(a.sounds(), (false, false));
    assert_eq!(said(&a), [lent(1).title]);
    a.player.run(move |b| b.play_list(list(), at(), 2, true, 0));
    a.pass(1_000);
    a.only_phone("local:4");
    assert!(said(&a).is_empty());
}
