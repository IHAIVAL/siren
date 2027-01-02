//! A list another device handed over: the order it came in, and the songs of it that come while it plays.

mod rig;

use rig::*;
use siren_play::song::PhoneSong;
use siren_play::state::Place;
use siren_play::{Brain, More, Order, Stand, entry_of};

/// A whole list on the other device, its songs numbered from 1 as they were picked, in the order it plays there.
struct There {
    shuffle: bool,
    plays: Vec<i64>,
}

impl There {
    fn of(plays: &[i64], shuffle: bool) -> Self {
        let plays = plays.to_vec();
        Self { shuffle, plays }
    }

    /// The `n` songs of it from the `from`-th on, and where they stand.
    fn part(&self, from: usize, n: usize) -> (Vec<PhoneSong>, Vec<Stand>) {
        let of = |plays: usize| {
            let id = self.plays[plays];
            let picked = if self.shuffle { id as usize - 1 } else { plays };
            (file(id), Stand { plays, picked })
        };
        (from..from + n).map(of).unzip()
    }
}

/// The two queues a list can come into: this device's own player's, and the app's.
#[derive(Clone, Copy, Debug, PartialEq)]
enum Of {
    Player,
    App,
}

const BOTH: [Of; 2] = [Of::Player, Of::App];

impl Of {
    fn starts(self, a: &App, l: &There, (from, n): (usize, usize), at: i32) {
        let (songs, stands) = l.part(from, n);
        let order = Order {
            shuffle: Some(l.shuffle),
            stands,
        };
        a.player.run(move |b| match self {
            Of::Player => b.phone_came(songs, at, Some("album:x".into()), Some("X".into()), &order),
            Of::App => b.list_came(songs.iter().map(entry_of).collect(), Place::none(), at, &order, 0),
        });
    }

    fn rest(self, a: &App, l: &There, parts: &[(usize, usize)]) {
        let (songs, stands): (Vec<_>, Vec<_>) = parts.iter().map(|p| l.part(p.0, p.1)).unzip();
        let (songs, stands) = (songs.concat(), stands.concat());
        let songs = match self {
            Of::Player => More::Songs(songs),
            Of::App => More::Entries(songs.iter().map(entry_of).collect()),
        };
        a.player.run(move |b| b.queue_more(songs, &stands));
    }

    /// Its songs as they play, and the place of the one it is on.
    fn row(self, a: &App) -> (Vec<i64>, usize) {
        let id = |t: &str| t.strip_prefix("File ").unwrap().parse().unwrap();
        let app = a.player.shared();
        assert_eq!(app.active, self == Of::App, "the queue it plays from");
        if app.active {
            return (app.queue().iter().map(|e| id(&e.title)).collect(), app.index);
        }
        let (songs, index) = a.player.phone_queue();
        (songs.iter().map(|s| id(&s.title)).collect(), index)
    }
}

fn shuffle(a: &App) {
    a.player.run(Brain::toggle_shuffle);
}

fn sign(a: &App) -> bool {
    a.store.with(|s| s.shuffle)
}

/// The voice that sounds, and since when.
fn voice(a: &App) -> (u64, i64) {
    let w = a.rig.w();
    w.voices
        .iter()
        .find(|v| v.1)
        .map(|v| (v.0, v.2))
        .expect("a song sounds")
}

#[test]
fn a_list_goes_on_in_the_order_it_came_and_shuffle_off_is_the_one_it_was_picked_in() {
    for of in BOTH {
        for mine in [false, true] {
            let a = App::new();
            if mine {
                shuffle(&a);
            }
            let l = There::of(&[4, 2, 5, 1, 3], true);
            of.starts(&a, &l, (0, 5), 2);
            assert_eq!(
                of.row(&a),
                (vec![4, 2, 5, 1, 3], 2),
                "{of:?}, shuffled here before: {mine}"
            );
            assert!(sign(&a));
            a.only_phone("local:5");
            shuffle(&a);
            assert_eq!(of.row(&a), ((1..=5).collect(), 4));
            assert!(!sign(&a));
            // and one that was not shuffled there is not here either
            shuffle(&a);
            let l = There::of(&[1, 2, 3, 4, 5], false);
            of.starts(&a, &l, (0, 5), 2);
            assert_eq!((of.row(&a), sign(&a)), (((1..=5).collect(), 2), false));
        }
    }
}

#[test]
fn the_rest_of_a_list_goes_around_the_song_that_plays() {
    for of in BOTH {
        let a = App::new();
        let all: Vec<i64> = (1..=60).collect();
        let l = There::of(&all, false);
        of.starts(&a, &l, (20, 5), 2);
        a.pass(30_000);
        let plays = voice(&a);
        of.rest(&a, &l, &[(25, 35), (0, 20)]);
        assert_eq!(of.row(&a), (all.clone(), 22), "{of:?}");
        assert_eq!(voice(&a), plays, "the one that plays plays on");
        a.only_phone("local:23");
        assert_eq!(a.store.with(|s| s.up_next[0].title.clone()), "File 24");
        // (once for a list)
        of.rest(&a, &l, &[(0, 20)]);
        assert_eq!(of.row(&a).0, all);
        a.player.run(Brain::next);
        a.player.run(Brain::previous);
        a.player.run(Brain::previous);
        a.only_phone("local:22");
    }
}

#[test]
fn the_rest_of_a_shuffled_list_goes_where_it_was_in_both_orders() {
    let plays = [9, 3, 12, 1, 7, 5, 10, 2, 11, 4, 8, 6];
    for of in BOTH {
        let begun = || {
            let a = App::new();
            let l = There::of(&plays, true);
            of.starts(&a, &l, (4, 4), 1);
            (a, l)
        };
        let rest = [(8, 4), (0, 4)];
        let (a, l) = begun();
        of.rest(&a, &l, &rest);
        assert_eq!(of.row(&a), (plays.to_vec(), 5), "{of:?}");
        shuffle(&a);
        assert_eq!(of.row(&a), ((1..=12).collect(), 4));
        // shuffle was switched off before they came
        let (a, l) = begun();
        shuffle(&a);
        assert_eq!(of.row(&a), (vec![2, 5, 7, 10], 1));
        of.rest(&a, &l, &rest);
        assert_eq!(of.row(&a), ((1..=12).collect(), 4), "{of:?}");
        // and on again: they are among those still to come, wherever this device put them
        let (a, l) = begun();
        shuffle(&a);
        shuffle(&a);
        let (before, at) = of.row(&a);
        of.rest(&a, &l, &rest);
        let (mut row, now) = of.row(&a);
        assert_eq!(
            (&row[..=now], now),
            (&before[..=at], at),
            "{of:?}: what was played stays as it is"
        );
        a.only_phone("local:5");
        shuffle(&a);
        assert_eq!(of.row(&a), ((1..=12).collect(), 4));
        row.sort_unstable();
        assert_eq!(row, (1..=12).collect::<Vec<_>>());
    }
}

/// What the user did with the queue meanwhile stays: a song put in beside the one before it, another one tapped.
#[test]
fn the_rest_of_a_list_leaves_what_was_done_meanwhile() {
    for of in BOTH {
        let a = App::new();
        let l = There::of(&(1..=12).collect::<Vec<_>>(), false);
        of.starts(&a, &l, (4, 4), 1);
        let put = entry_of(&file(50));
        a.player.run(move |b| {
            b.enqueue(put, true);
        });
        a.player.run(Brain::next);
        a.player.run(Brain::next);
        a.only_phone("local:7");
        of.rest(&a, &l, &[(8, 4), (0, 4)]);
        let row = vec![1, 2, 3, 4, 5, 6, 50, 7, 8, 9, 10, 11, 12];
        assert_eq!(of.row(&a), (row, 7), "{of:?}");
        // the same of a song it has twice: each row is its own
        let l = There::of(&[1, 2, 2, 3], false);
        let a = App::new();
        of.starts(&a, &l, (2, 1), 0);
        of.rest(&a, &l, &[(0, 2), (3, 1)]);
        assert_eq!(of.row(&a), (vec![1, 2, 2, 3], 2), "{of:?}");
    }
}

#[test]
fn the_rest_of_a_list_that_plays_no_more_is_left_out() {
    for of in BOTH {
        let l = There::of(&(1..=12).collect::<Vec<_>>(), false);
        for other in BOTH {
            let a = App::new();
            of.starts(&a, &l, (4, 4), 1);
            let album: Vec<PhoneSong> = (21..=23).map(file).collect();
            a.player.run(move |b| match other {
                Of::Player => b.play_phone(album, 1, None, None, false),
                Of::App => b.play_list(album.iter().map(entry_of).collect(), Place::none(), 1, false, 0),
            });
            of.rest(&a, &l, &[(8, 4), (0, 4)]);
            assert_eq!(other.row(&a), (vec![21, 22, 23], 1), "{of:?}, then {other:?}");
        }
        let a = App::new();
        of.starts(&a, &l, (4, 4), 1);
        a.play_spotify("a");
        of.rest(&a, &l, &[(8, 4), (0, 4)]);
        assert!(!a.player.shared().active);
    }
}

/// The last song of what came first is over before the rest is there.
#[test]
fn a_list_at_its_end_goes_on_with_the_rest() {
    for of in BOTH {
        let a = App::new();
        let l = There::of(&(1..=12).collect::<Vec<_>>(), false);
        of.starts(&a, &l, (4, 4), 3);
        a.pass(1_000);
        of.rest(&a, &l, &[(8, 4), (0, 4)]);
        let v = voice(&a).0;
        a.pass(SONG_MS);
        a.player.completed(v);
        a.pass(100);
        a.only_phone("local:9");
        assert_eq!(of.row(&a), ((1..=12).collect(), 8), "{of:?}");
    }
}
