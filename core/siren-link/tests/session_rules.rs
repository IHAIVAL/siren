//! What a playback session has to keep to, whatever is inside (the user's specification §13, docs/PROGRESS.md "구조 테스트"):
//!
//!  1. a new play is a new session
//!  2. the queue can always be brought back
//!  3. only the device that sounds is controlled, and one alone sounds
//!  4. another device to play on: neither queue, nor place, nor modes are lost
//!
//! That a link lost and back leaves one state on every device, and that what is old or said twice is not done, is in link.rs.
//!
//! Each test is told in what a user does and then hears and sees, on whole Sirens ([`stage`]).
//!
//! A test that is ignored names a fault there is today: it says what should be and fails. `cargo test -p siren-link --test
//! session_rules -- --ignored` shows which of them are left; who repairs one takes its `#[ignore]` away.

mod stage;

use siren_link::link::{GOT_MS, Note, STATE_EVERY_MS};
use siren_play::state::Repeat;
use siren_play::{Brain, Focus, entry_of};
use stage::{Row, SONG_MS, Siren, World, file, named, songs, ytm};
use std::sync::Arc;

/// Longer than any word of the link waits for its answer.
const SETTLED_MS: i64 = GOT_MS + STATE_EVERY_MS;
/// How much of a playing song may be lost when the app is closed without a word.
const KEPT_MS: i64 = 5_000;
/// How near to where it was a song has to go on on another device.
const NEAR_MS: i64 = 1_500;

fn one() -> (Arc<World>, Arc<Siren>) {
    let w = Arc::<World>::default();
    let a = w.device("aaaaaaaa1");
    (w, a)
}

fn two() -> (Arc<World>, Arc<Siren>, Arc<Siren>) {
    let (w, a) = one();
    let b = w.device("bbbbbbbb2");
    (w, a, b)
}

fn three() -> (Arc<World>, Arc<Siren>, Arc<Siren>, Arc<Siren>) {
    let (w, a, b) = two();
    let c = w.device("cccccccc3");
    (w, a, b, c)
}

/// What `from` plays goes to `to`, picked on `by`, and is there.
fn goes(w: &World, by: &Siren, from: &Siren, to: &Siren) {
    let (was, opens) = (from.shows(), to.opens());
    if by.id == to.id {
        by.takes_back();
    } else {
        by.picks(to);
    }
    w.until("the song is there", || to.opens() > opens);
    w.pass(1_000);
    assert_eq!((to.shows().song, to.shows().on), (was.song, None));
    assert_eq!(to.sounds().is_some(), was.playing);
}

fn near(a: i64, b: i64, by: i64) {
    assert!((a - b).abs() <= by, "{a} is not within {by} of {b}");
}

// ---- 1. a new play is a new session

#[test]
fn nothing_of_the_list_before_is_left_in_a_new_play() {
    let (w, a) = one();
    a.play(songs(1..=9), 3, true);
    a.does(|b| {
        b.enqueue(entry_of(&file(50)), true);
    });
    w.pass(30_000);
    for (any, shuffled) in [(false, false), (true, false)] {
        // (that a list plays shuffled is the user's wish for the next one too: it is taken off first)
        if a.shows().shuffle {
            a.does(Brain::toggle_shuffle);
        }
        if any {
            a.play_any(&songs(21..=25), 2, shuffled);
        } else {
            a.play(songs(21..=25), 2, shuffled);
        }
        let row = Row {
            songs: named(21..=25),
            at: 2,
        };
        assert_eq!(a.row(), row);
        assert_eq!((a.shows().song, a.shows().next), ("23".into(), named(24..=25)));
        near(a.place(), 0, 0);
        w.only(&a, "23");
        // and it goes on in its own list
        w.pass(SONG_MS + 1_000);
        w.only(&a, "24");
        a.play(songs(1..=9), 3, true);
    }
    assert_eq!(w.sounded_together(), []);
}

#[test]
fn a_song_still_opening_does_not_start_over_a_later_play() {
    let (w, a) = one();
    a.is_slow();
    a.play(songs(1..=9), 0, false);
    a.play(songs(21..=25), 0, false);
    assert_eq!(a.sounds(), None);
    a.opened();
    w.only(&a, "21");
    w.pass(5_000);
    w.only(&a, "21");
}

#[test]
fn a_new_play_on_a_remote_is_the_new_session_on_the_device_that_sounds() {
    let (w, a, b) = two();
    a.play(songs(1..=9), 3, false);
    goes(&w, &a, &a, &b);
    a.play(songs(21..=25), 1, false);
    w.until("the new song is there", || b.sounds() == Some("22".into()));
    w.pass(SETTLED_MS);
    w.only(&b, "22");
    assert_eq!(b.row().songs, named(21..=25));
    assert_eq!((a.shows().song, a.shows().on), ("22".into(), Some(b.id.clone())));
}

/// The user taps another song in the moment in which the other device has not answered yet.
#[test]
fn a_song_started_while_the_one_before_goes_away_plays_on() {
    for begun_there in [false, true] {
        let (w, a, b) = two();
        a.play(songs(1..=9), 3, false);
        w.pass(10_000);
        w.hold(&b, &a);
        a.picks(&b);
        if begun_there {
            w.until("it plays there", || b.sounds().is_some());
        }
        a.play(songs(21..=25), 0, false);
        assert_eq!(a.sounds(), Some("21".into()));
        w.release();
        w.a_while();
        w.pass(SETTLED_MS);
        let all = w.sounding();
        assert_eq!(all.len(), 1, "one sounds: {all:?}");
        assert_eq!(all[0].1, "21", "what was asked for last");
    }
}

// ---- 2. the queue can always be brought back

/// The app is closed without a word after every one of many steps, and its queue is as it was each time.
fn comes_back_after_every_step(any: bool) {
    for seed in 1..=6u64 {
        let (w, a) = one();
        // (numbers that look like chance and are the same each time)
        let mut n = seed.wrapping_mul(0x9E37_79B9_7F4A_7C15);
        let mut dice = move |sides: u64| {
            n ^= n << 13;
            n ^= n >> 7;
            n ^= n << 17;
            (n % sides) as i64
        };
        let start = dice(12) as i32;
        if any {
            a.play_any(&songs(1..=12), start, seed % 2 == 0);
        } else {
            a.play(songs(1..=12), start, seed % 2 == 0);
        }
        let mut more = 100;
        for step in 0..40 {
            let what = dice(9);
            match what {
                0 => a.skip(),
                1 => a.does(Brain::previous),
                2 => a.does(Brain::toggle_shuffle),
                3 | 4 => {
                    more += 1;
                    let (song, next) = (entry_of(&songs([more])[0]), what == 3);
                    a.does(move |b| {
                        b.enqueue(song, next);
                    });
                }
                5 => a.toggle(),
                6 => {
                    let ms = dice(150) * 1_000;
                    a.does(move |b| b.seek(ms));
                }
                7 => {
                    let row = dice(3) as i32;
                    a.does(move |b| b.jump(row));
                }
                _ => w.pass(dice(60) * 1_000),
            }
            // (a place is kept every three seconds while it plays)
            w.pass(4_000);
            let (was, row) = (a.shows(), a.row());
            a.restarts();
            let now = a.shows();
            let at = format!("seed {seed}, step {step} ({what}), was {was:?}, is {now:?}");
            assert_eq!(a.row(), row, "{at}");
            assert_eq!((&now.song, &now.next), (&was.song, &was.next), "{at}");
            assert_eq!(now.shuffle, was.shuffle, "{at}");
            assert!((was.ms - now.ms).abs() <= KEPT_MS, "{at}");
            assert!(!now.playing && a.sounds().is_none(), "nothing plays by itself: {at}");
            a.toggle();
            w.only(&a, &was.song);
            w.pass(1_000);
        }
        // and the order it was picked in is there still
        if a.shows().shuffle {
            a.does(Brain::toggle_shuffle);
        }
        let all = a.row().songs;
        assert!(all.len() > 12, "songs were put in");
        let first: Vec<String> = all.into_iter().filter(|s| s.len() < 3).collect();
        assert_eq!(first, named(1..=12), "seed {seed}");
    }
}

#[test]
fn an_albums_queue_comes_back_after_every_step() {
    comes_back_after_every_step(false);
}

#[test]
fn a_queue_of_any_songs_comes_back_after_every_step() {
    comes_back_after_every_step(true);
}

#[test]
fn a_shared_playlist_comes_back_in_the_order_it_played() {
    for shuffled in [false, true] {
        let (w, a) = one();
        a.play_playlist("p1", &songs(1..=12), 4, shuffled);
        a.skip();
        w.pass(50_000);
        let (was, row) = (a.shows(), a.row());
        a.restarts();
        assert_eq!(a.row(), row);
        assert_eq!((a.shows().song, a.shows().shuffle), (was.song.clone(), shuffled));
        near(a.shows().ms, was.ms, KEPT_MS);
        a.toggle();
        w.only(&a, &was.song);
    }
}

/// Files of the queue were deleted while the app was closed: the others are there, on the same song.
#[test]
fn a_song_that_is_gone_does_not_move_the_place_in_the_queue() {
    let (w, a) = one();
    let files = (1..=6).map(|n| file(n * 2)).collect();
    a.play(files, 3, false);
    w.pass(60_000);
    a.deletes(2);
    a.restarts();
    assert_eq!(a.row().songs, named([4, 6, 8, 10, 12]));
    assert_eq!(a.shows().song, "8");
}

/// The same with the modes of a shuffled queue, and with the song it was on gone too: the one after it is next, from its
/// start (the kept place was the other song's), the last one left when none is after it. A second restart changes nothing.
#[test]
fn when_the_song_it_was_on_is_gone_the_one_after_it_is_there() {
    for (on, gone, left, then, ms) in [
        (3, vec![2, 6], vec![4, 8, 10, 12], "8", 60_000),
        (3, vec![2, 8], vec![4, 6, 10, 12], "10", 0),
        (3, vec![10], vec![2, 4, 6, 8, 12], "8", 60_000),
        (0, vec![2], vec![4, 6, 8, 10, 12], "4", 0),
        (5, vec![2, 12], vec![4, 6, 8, 10], "10", 0),
    ] {
        let (w, a) = one();
        a.play((1..=6).map(|n| file(n * 2)).collect(), on, false);
        w.pass(60_000);
        gone.iter().for_each(|&n| a.deletes(n));
        for _ in 0..2 {
            a.restarts();
            assert_eq!(a.row().songs, named(left.clone()), "{gone:?}");
            assert_eq!(a.shows().song, then, "{gone:?}");
            near(a.shows().ms, ms, KEPT_MS);
        }
        a.toggle();
        w.pass(1_000);
        assert_eq!(a.sounds().as_deref(), Some(then));
    }
}

#[test]
fn a_shuffled_queue_with_songs_gone_is_on_the_same_song() {
    let (w, a) = one();
    a.play((1..=12).map(|n| file(n * 2)).collect(), 0, true);
    for _ in 0..5 {
        w.pass(5_000);
        a.skip();
    }
    w.pass(60_000);
    let (was, row) = (a.shows(), a.row().songs);
    let (before, after) = (&row[2], &row[8]);
    for name in [before, after] {
        a.deletes(name.parse().unwrap());
    }
    a.restarts();
    let left: Vec<_> = row.iter().filter(|s| ![before, after].contains(s)).cloned().collect();
    assert_eq!(a.row().songs, left);
    assert_eq!(a.shows().song, was.song);
    assert!(a.shows().shuffle);
    near(a.shows().ms, was.ms, KEPT_MS);
}

#[test]
fn a_queue_that_came_from_another_device_comes_back_too() {
    for any in [false, true] {
        let (w, a, b) = two();
        if any {
            a.play_any(&songs(1..=12), 4, false);
        } else {
            a.play(songs(1..=12), 4, false);
        }
        w.pass(60_000);
        goes(&w, &a, &a, &b);
        w.pass(20_000);
        let (was, row) = (b.shows(), b.row());
        b.restarts();
        assert_eq!(b.row(), row);
        assert_eq!(b.shows().song, was.song);
        near(b.shows().ms, was.ms, KEPT_MS);
    }
}

/// A shared playlist that came from another device, whose own list of that name this one need not have.
#[test]
fn a_shared_playlist_that_came_from_another_device_comes_back_too() {
    let (w, a, b) = two();
    a.play_playlist("p1", &songs(1..=60), 4, false);
    w.pass(60_000);
    goes(&w, &a, &a, &b);
    w.pass(20_000);
    let (was, row) = (b.shows(), b.row());
    assert_eq!(row.songs, named(1..=60));
    b.restarts();
    assert_eq!(b.row(), row);
    assert_eq!(b.shows().song, was.song);
}

/// The order it was picked in was kept as its first songs: both are kept around the one that plays.
#[test]
fn a_very_long_shuffled_list_goes_on_in_its_own_order_after_a_restart() {
    let (w, a) = one();
    a.play((0..3000).map(|n| ytm(n * 2 + 1)).collect(), 2500, true);
    w.pass(60_000);
    a.restarts();
    a.does(Brain::toggle_shuffle);
    assert_eq!(a.shows().song, "5001");
    assert_eq!(a.shows().next.first().map(String::as_str), Some("5003"));
}

// ---- 3. only the device that sounds is controlled, and one alone sounds

#[test]
fn one_device_sounds_wherever_the_song_goes() {
    for any in [false, true] {
        let (w, a, b, c) = three();
        if any {
            a.play_any(&songs(1..=12), 4, false);
        } else {
            a.play(songs(1..=12), 4, false);
        }
        w.pass(20_000);
        goes(&w, &a, &a, &b);
        w.only(&b, "5");
        // (sent on by the remote, which follows it)
        goes(&w, &a, &b, &c);
        w.only(&c, "5");
        assert_eq!(a.shows().on, Some(c.id.clone()));
        // (the one that gave it follows too, by itself)
        assert_eq!(b.shows().on, Some(c.id.clone()));
        goes(&w, &a, &c, &a);
        w.only(&a, "5");
        assert!(!a.is_remote());
        assert!([&b, &c].iter().all(|d| d.shows().on.as_ref() == Some(&a.id)));
        // (songs end on the device that has it, and nowhere else)
        w.pass(SONG_MS);
        w.only(&a, "6");
        assert_eq!(w.sounded_together(), []);
        near(a.row().at as i64, 5, 0);
    }
}

#[test]
fn the_buttons_of_a_remote_work_the_device_that_sounds_and_nothing_of_its_own() {
    let (w, a, b) = two();
    a.play(songs(1..=12), 4, false);
    goes(&w, &a, &a, &b);
    a.skip();
    w.only(&b, "6");
    a.does(|b| b.seek(90_000));
    near(b.place(), 90_000, 0);
    a.does(Brain::cycle_repeat);
    assert_eq!(b.shows().repeat, Repeat::All);
    a.app().link.jump(1);
    w.settle();
    w.only(&b, "8");
    a.toggle();
    assert_eq!(w.sounding(), []);
    w.pass(SETTLED_MS);
    assert!(!a.shows().playing && !b.shows().playing);
    a.toggle();
    w.only(&b, "8");
    w.pass(SETTLED_MS);
    let (mine, there) = (a.shows(), b.shows());
    assert_eq!((mine.song, mine.playing, mine.next), (there.song, true, there.next));
    near(mine.ms, there.ms, NEAR_MS);
    assert_eq!(w.sounded_together(), []);
}

/// "다음에 재생" and "대기열에 추가" on a remote put the song into the queue of the device that sounds, and the remote shows it.
#[test]
fn a_song_put_next_on_a_remote_is_in_the_queue_of_the_device_that_sounds() {
    let (w, a, b) = two();
    a.play(songs(1..=12), 4, false);
    goes(&w, &a, &a, &b);
    a.said();
    b.said();
    let before = b.shows();
    a.does(|b| assert_eq!(b.enqueue(entry_of(&ytm(50)), true), siren_play::Added::There));
    a.does(|b| assert_eq!(b.enqueue(entry_of(&ytm(51)), false), siren_play::Added::There));
    w.pass(SETTLED_MS);
    let (mine, there) = (a.shows(), b.shows());
    assert_eq!(
        there.next[..3],
        [named([50, 51]), vec![before.next[0].clone()]].concat()
    );
    assert_eq!((&there.song, there.playing), (&before.song, true), "what plays goes on");
    assert_eq!(mine.next, there.next, "and the remote shows the same");
    assert_eq!(a.said(), [Note::Added(true), Note::Added(false)]);
    assert_eq!(w.sounded_together(), []);
    w.only(&b, &before.song);
}

/// A call held the song here; it went to another device meanwhile. The end of the call is no reason to play here.
#[test]
fn a_remote_does_not_start_to_sound_when_a_call_is_over() {
    let (w, a, b) = two();
    a.play(songs(1..=12), 4, false);
    a.does(|b| b.phone_focus(Focus::LossTransient));
    assert_eq!(a.sounds(), None);
    goes(&w, &a, &a, &b);
    a.does(|b| b.phone_focus(Focus::Gain));
    w.pass(SETTLED_MS);
    assert_eq!(a.sounds(), None);
}

/// A device that let its song go to another one, and is nobody's remote, has buttons of its own only.
#[test]
fn a_device_without_the_song_has_no_say_in_it() {
    let (w, a, b, c) = three();
    a.play(songs(1..=12), 4, false);
    goes(&w, &a, &a, &b);
    b.in_pocket(true);
    goes(&w, &a, &b, &c);
    assert!(!b.is_remote());
    b.does(|b| b.seek(100_000));
    w.pass(SETTLED_MS);
    w.only(&c, "5");
    near(c.place(), SETTLED_MS, 5_000);
    // (it plays something of its own: the playback is there now, and the others are its remotes)
    b.play(songs(20..=25), 0, false);
    b.skip();
    w.pass(SETTLED_MS);
    w.only(&b, "21");
    for d in [&a, &c] {
        assert_eq!((d.shows().song, d.shows().on), ("21".into(), Some(b.id.clone())));
    }
    a.toggle();
    assert_eq!(w.sounding(), []);
}

/// Two remotes, one thought: both users press ⏸ before either sees the other's.
#[test]
fn pause_pressed_on_two_remotes_at_once_is_a_pause() {
    let (w, a, b, c) = three();
    a.play(songs(1..=12), 4, false);
    goes(&w, &a, &a, &b);
    c.picks(&b);
    w.pass(SETTLED_MS);
    w.hold(&a, &b);
    w.hold(&c, &b);
    a.toggle();
    c.toggle();
    w.release();
    w.pass(SETTLED_MS);
    assert_eq!(w.sounding(), []);
}

/// The headphones are pulled out there in the moment in which ⏸ is pressed here.
#[test]
fn pause_pressed_when_it_just_paused_there_is_a_pause() {
    let (w, a, b) = two();
    a.play(songs(1..=12), 4, false);
    goes(&w, &a, &a, &b);
    w.hold(&b, &a);
    b.does(Brain::phone_unplugged);
    assert_eq!(b.sounds(), None);
    a.toggle();
    w.release();
    w.pass(SETTLED_MS);
    assert_eq!(w.sounding(), []);
}

/// The device's own button and its remote's, both pressed before either shows the other's.
#[test]
fn a_button_pressed_on_the_device_and_on_its_remote_at_once_is_done_once() {
    let (w, a, b) = two();
    a.play(songs(1..=12), 4, false);
    goes(&w, &a, &a, &b);
    let both = |f: fn(&mut Brain)| {
        w.pass(SETTLED_MS);
        w.hold(&a, &b);
        w.hold(&b, &a);
        b.does(f);
        a.does(f);
        w.release();
        w.pass(SETTLED_MS);
        assert_eq!(a.shows().playing, b.shows().playing);
    };
    both(Brain::toggle);
    assert_eq!(w.sounding(), []);
    both(Brain::toggle);
    w.only(&b, "5");
    both(Brain::toggle_shuffle);
    assert!(a.app().store.get().shuffle && b.app().store.get().shuffle);
    both(Brain::cycle_repeat);
    let repeat = |d: &Siren| d.app().store.get().repeat;
    assert_eq!((repeat(&a), repeat(&b)), (Repeat::All, Repeat::All));
}

// ---- 4. another device to play on

#[test]
fn queue_place_and_modes_go_along_and_come_back() {
    for (any, playing) in [(false, true), (false, false), (true, true), (true, false)] {
        let (w, a, b) = two();
        if any {
            a.play_any(&songs(1..=40), 29, false);
        } else {
            a.play(songs(1..=40), 29, false);
        }
        a.does(Brain::cycle_repeat);
        a.does(|b| b.seek(90_000));
        w.pass(5_000);
        if !playing {
            a.toggle();
        }
        let (row, mut ms) = (a.row(), a.shows().ms);
        let run = |ms: &mut i64, by: i64| *ms += if playing { by } else { 0 };
        for (from, to) in [(&a, &b), (&b, &a)] {
            goes(&w, &a, from, to);
            run(&mut ms, 1_000);
            let s = to.shows();
            assert_eq!(to.row().songs[to.row().at], row.songs[row.at]);
            let (after, there) = (&row.songs[row.at..], to.row());
            assert_eq!(&there.songs[there.at..], after, "the songs to come");
            assert_eq!((s.playing, s.repeat), (playing, Repeat::All));
            near(s.ms, ms, NEAR_MS);
            w.pass(10_000);
            run(&mut ms, 10_000);
            assert_eq!(w.sounding().len(), usize::from(playing));
        }
        assert_eq!(a.row(), row, "whole, with the songs before");
        assert_eq!(w.sounded_together(), []);
    }
}

#[test]
fn a_move_that_fails_leaves_all_as_it_was() {
    let (w, a, b) = two();
    a.play(songs(1..=12), 4, false);
    w.pass(20_000);
    let row = a.row();
    w.loses(&b);
    a.picks(&b);
    w.pass(GOT_MS);
    assert!(matches!(a.said()[..], [Note::HandFailed(_)]));
    w.only(&a, "5");
    near(a.place(), 20_000 + GOT_MS, 0);
    assert_eq!((a.row(), a.is_remote()), (row, false));
    w.finds(&b);
    w.pass(SETTLED_MS);
    w.only(&a, "5");
    assert!(
        b.opens() == 0 && b.shows().on == Some(a.id.clone()),
        "it follows, and never had it"
    );
}

/// USER 01-02: "탭에서 로컬 틀다 잠깐 폰으로 스포티 가면 같이 따라올것이지 왜 지 혼자 남아있냐고". The tablet is silent and the phone's remote, and
/// what it played is there again afterwards, whole and in its place, also when its app was closed meanwhile.
#[test]
fn a_device_that_follows_another_has_its_own_queue_again_afterwards() {
    for (any, shuffled, closed) in [
        (false, false, false),
        (false, true, true),
        (true, false, false),
        (true, true, false),
        (true, true, true),
    ] {
        let what = format!("any: {any}, shuffled: {shuffled}, closed: {closed}");
        let (w, phone, tab) = two();
        phone.in_pocket(true);
        if any {
            tab.play_any(&songs(1..=12), 4, shuffled);
        } else {
            tab.play(songs(1..=12), 4, shuffled);
        }
        w.pass(20_000);
        let (was, row, mut opens) = (tab.shows(), tab.row(), tab.opens());
        phone.in_pocket(false);
        assert!(phone.is_remote(), "{what}");
        phone.play(songs(21..=25), 0, false);
        w.until("it plays on the phone", || phone.opens() > 0);
        w.pass(SETTLED_MS);
        w.only(&phone, "21");
        assert_eq!(
            (tab.shows().song, tab.shows().on),
            ("21".into(), Some(phone.id.clone())),
            "{what}"
        );
        if closed {
            tab.restarts();
            opens = tab.opens();
            w.pass(SETTLED_MS);
            assert!(tab.is_remote(), "{what}");
        }
        // (songs end on the phone, and nothing of that starts anything on the tablet)
        w.pass(SONG_MS);
        w.only(&phone, "22");
        assert_eq!(tab.opens(), opens, "{what}");

        tab.own_again();
        w.pass(SETTLED_MS);
        w.only(&tab, &was.song);
        assert_eq!((tab.row(), tab.shows().next), (row, was.next), "{what}");
        near(tab.place(), was.ms + SETTLED_MS, KEPT_MS);
        assert_eq!(phone.shows().on, Some(tab.id.clone()), "{what}");
        assert_eq!(w.sounded_together(), [], "{what}");
    }
}

/// The other device was set to shuffle when the song came.
#[test]
fn the_order_that_came_is_the_order_that_plays() {
    let (w, a, b) = two();
    b.does(Brain::toggle_shuffle);
    a.play(songs(1..=12), 4, false);
    let next = a.shows().next;
    goes(&w, &a, &a, &b);
    assert_eq!(b.shows().next, next);
}

#[test]
fn a_shuffled_list_is_still_one_on_the_other_device() {
    for any in [false, true] {
        let (w, a, b) = two();
        if any {
            a.play_any(&songs(1..=12), 4, true);
        } else {
            a.play(songs(1..=12), 4, true);
        }
        let next = a.shows().next;
        goes(&w, &a, &a, &b);
        assert_eq!(b.shows().next, next);
        assert!(b.shows().shuffle, "still shuffled");
        b.does(Brain::toggle_shuffle);
        assert_eq!(b.row().songs, named(1..=12), "and off is the list as it was");
    }
}

#[test]
fn a_long_queue_is_whole_when_it_is_back() {
    let (w, a, b) = two();
    a.play(songs(1..=350), 99, false);
    let row = a.row();
    goes(&w, &a, &a, &b);
    goes(&w, &a, &b, &a);
    comes_whole(&w, &a, 350);
    assert_eq!(a.row().songs.len(), row.songs.len());
    assert_eq!(a.row(), row);
}

/// A queue of `n` songs is whole on `d` a while after its song began there, and that one sounds all the while.
fn comes_whole(w: &World, d: &Siren, n: usize) {
    let (on, began, from) = (d.sounds(), w.now(), d.place());
    w.until("the other songs are there", || {
        w.pass(100);
        d.row().songs.len() == n
    });
    assert!(on.is_some() && d.sounds() == on);
    near(d.place() - from, w.now() - began, 50);
}

/// Shuffled, and closed there before it came back: each step has all of it, in both orders.
#[test]
fn a_long_shuffled_queue_is_whole_after_every_step() {
    for mixed in [false, true] {
        let (w, a, b) = two();
        let list: Vec<_> = (1..=700).map(ytm).collect();
        if mixed {
            a.play_any(&list, 450, false);
        } else {
            a.play(list, 450, false);
        }
        a.does(Brain::toggle_shuffle);
        let row = a.row();
        assert_ne!(row.songs[1..10], named(452..=460)[..]);
        goes(&w, &a, &a, &b);
        comes_whole(&w, &b, 700);
        assert_eq!(b.row(), row, "{mixed}");
        b.skip();
        w.pass(5_000);
        b.restarts();
        w.pass(1_000);
        b.toggle();
        w.pass(1_000);
        assert_eq!((b.row().songs, b.row().at), (row.songs.clone(), row.at + 1), "{mixed}");
        let on = b.shows().song;
        b.does(Brain::toggle_shuffle);
        w.pass(1_000);
        let back = b.row();
        assert_eq!((back.songs, b.shows().song), (named(1..=700), on), "{mixed}");
    }
}
