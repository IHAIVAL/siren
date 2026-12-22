//! Where a song plays from: every combination of the sources that can play, the output on another device, and the pairs the
//! user corrected.

use siren_match::links::{Links, Sure};
use siren_play::resolve::{ORDER, Order, Source, Usable, first, order, others, surely};
use siren_sync::Entry;

use Source::{Phone, Spotify, Ytm};

const ALL: [Source; 3] = [Spotify, Ytm, Phone];
const PHONE_FIRST: Order = [Phone, Spotify, Ytm];

/// The sources named by the bits of `n`.
fn some(n: u8) -> Vec<Source> {
    (0..3).filter(|i| n >> i & 1 == 1).map(|i| ALL[i]).collect()
}

fn usable(n: u8) -> Usable {
    Usable {
        spotify: n & 1 != 0,
        ytm: n & 2 != 0,
        phone: n & 4 != 0,
        elsewhere: false,
    }
}

#[test]
fn a_row_plays_from_its_first_source_that_can() {
    for by in [ORDER, PHONE_FIRST, [Ytm, Phone, Spotify]] {
        for has in 0..8u8 {
            for now in 0..8u8 {
                let (had, can) = (some(has), usable(now));
                let got = first(&had, by, can);
                let both = some(has & now);
                // (none of them can: the row's own first source, which says why)
                let from = if both.is_empty() { &had } else { &both };
                assert_eq!(got, by.into_iter().find(|s| from.contains(s)), "{by:?} {had:?} {can:?}");
            }
        }
    }
}

#[test]
fn what_is_looked_in_next_is_what_can_play_and_was_not_tried() {
    for tried in 0..8u8 {
        for now in 0..8u8 {
            let left = some(!tried & now & 7);
            assert_eq!(others(&some(tried), ORDER, usable(now)), left);
            let turned: Vec<Source> = PHONE_FIRST.into_iter().filter(|s| left.contains(s)).collect();
            assert_eq!(others(&some(tried), PHONE_FIRST, usable(now)), turned);
        }
    }
}

#[test]
fn another_device_plays_only_spotify() {
    let there = Usable {
        elsewhere: true,
        ..usable(7)
    };
    assert_eq!(first(&ALL, PHONE_FIRST, there), Some(Spotify));
    assert_eq!(first(&[Ytm, Phone], ORDER, there), Some(Ytm));
    assert_eq!(others(&[Spotify], ORDER, there), []);
    assert_eq!(others(&[Phone], ORDER, there), [Spotify]);
}

#[test]
fn an_order_kept_wrong_still_names_every_source() {
    assert_eq!(order(""), ORDER);
    assert_eq!(order("local"), PHONE_FIRST);
    assert_eq!(order("ytm, ytm,apple,local"), [Ytm, Phone, Spotify]);
    for s in ALL {
        assert_eq!(Source::named(s.name()), Some(s));
        assert_eq!(Source::of(&format!("{}:x:y", s.name())), Some(s));
    }
    assert_eq!(Source::of("x"), None);
}

#[test]
fn a_name_is_enough_only_with_its_length() {
    let e = |ms: i64, isrc: &str| Entry {
        title: "Song".into(),
        artist: "Band".into(),
        duration_ms: ms,
        isrc: isrc.into(),
        ..Entry::default()
    };
    assert!(surely(&e(200_000, ""), &e(203_000, "")));
    assert!(!surely(&e(200_000, ""), &e(203_001, "")));
    assert!(!surely(&e(0, ""), &e(200_000, "")));
    assert!(surely(&e(200_000, "KRA1"), &e(260_000, "KRA1")));
    let other = Entry {
        title: "Another".into(),
        ..e(200_000, "")
    };
    assert!(!surely(&e(200_000, ""), &other));
}

#[test]
fn a_pair_the_user_corrected_is_not_found_again() {
    let dir = std::env::temp_dir().join(format!("siren-resolve-{}", std::process::id()));
    std::fs::create_dir_all(&dir).unwrap();
    let mut l = Links::open(&dir);
    l.put("spotify:A", "ytm:wrong", Sure::Name, 1);
    assert_eq!(l.on("spotify:A", "ytm", 2), Some("ytm:wrong"));
    l.reject("spotify:A", "ytm:wrong", 3);
    assert_eq!(l.on("spotify:A", "ytm", 4), None);
    l.put("spotify:A", "ytm:wrong", Sure::Name, 5);
    assert_eq!(l.on("spotify:A", "ytm", 6), None);
    assert!(l.is_rejected("ytm:wrong", "spotify:A"));
    l.put("spotify:A", "ytm:right", Sure::Name, 7);
    assert_eq!(l.on("spotify:A", "ytm", 8), Some("ytm:right"));
    std::fs::remove_dir_all(dir).unwrap();
}
