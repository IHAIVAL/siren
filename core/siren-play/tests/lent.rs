//! A queue handed over from another of the user's devices, whose songs are played from the files there: what happens when
//! that device leaves. Its songs are never passed over, nor the playback ended, without a word.

mod rig;

use rig::*;
use siren_play::Setting;
use siren_play::song::PhoneSong;

fn lent(id: i64) -> PhoneSong {
    PhoneSong {
        id: 0,
        net: Some(format!("link.tab.{id}")),
        uri: format!("net:link.tab.{id}"),
        ..file(id)
    }
}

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
