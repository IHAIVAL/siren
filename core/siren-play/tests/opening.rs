//! A song told to pause at once while it is still opening (handed to another Siren, a call, headphones pulled out): it must not
//! start by itself when it is there. (Found 12-25 by two PC apps on a slow machine: both sounded after the hand-over.)

mod rig;

use rig::*;
use siren_play::Focus;

fn opening() -> App {
    let a = App::new();
    a.rig.w().slow = true;
    a.play(ytm());
    assert!(!a.rig.w().opening.is_empty(), "still opening");
    a
}

#[test]
fn a_song_paused_while_it_opens_stays_silent() {
    let a = opening();
    a.player.run(|b| b.phone_pause_now());
    a.opened();
    a.pass(1_000);
    assert_eq!(a.sounds(), (false, false));
    assert!(!a.shown().1, "and is shown paused");
    // it is there for the button
    a.player.run(|b| b.toggle());
    a.pass(1_000);
    a.only_phone("ytm:abcdefghijk");
}

#[test]
fn the_button_before_it_is_there_has_it_play_after_all() {
    let a = opening();
    a.player.run(|b| b.phone_pause_now());
    a.player.run(|b| b.toggle());
    a.rig.w().voices.iter_mut().for_each(|v| v.1 = false);
    a.opened();
    a.pass(1_000);
    a.only_phone("ytm:abcdefghijk");
}

#[test]
fn a_call_while_it_opens_holds_it_and_its_end_lets_it_play() {
    let a = opening();
    a.player.run(|b| b.phone_focus(Focus::LossTransient));
    a.opened();
    a.pass(1_000);
    assert_eq!(a.sounds(), (false, false));
    a.player.run(|b| b.phone_focus(Focus::Gain));
    a.pass(1_000);
    a.only_phone("ytm:abcdefghijk");
}

/// Found 01-02 by two PC apps on a busy machine: a song taken back right after it was handed over came back paused. The player
/// of the other device was asked how it stands before the song was open: paused, and at the start.
#[test]
fn a_song_still_opening_is_shown_as_it_will_be() {
    let a = opening();
    a.player.run(|b| b.phone_sync());
    assert!(a.shown().1, "it will play");
    a.player.run(|b| b.phone_seek(40_000));
    a.player.run(|b| b.phone_sync());
    assert!(a.shown().1);
    assert_eq!(a.store.with(|s| s.playback.position_ms), 40_000);
    a.opened();
    a.pass(1_000);
    a.only_phone("ytm:abcdefghijk");
}

#[test]
fn the_button_pauses_a_song_that_is_still_opening() {
    let a = opening();
    a.player.run(|b| b.toggle());
    assert!(!a.shown().1);
    a.opened();
    a.pass(1_000);
    assert_eq!(a.sounds(), (false, false));
    a.player.run(|b| b.toggle());
    a.pass(1_000);
    a.only_phone("ytm:abcdefghijk");
}
