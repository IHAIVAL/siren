//! Two devices' copies of one shared playlist put together the same way whichever comes first; again with the result
//! changes nothing; and devices that change it at once end the same.

use siren_sync::entry::{LIKED, LOCAL, SPOTIFY};
use siren_sync::merge::{Doc, docs};
use siren_sync::{Entry, Playlist};
use siren_text::json;
use std::collections::BTreeMap;
use std::sync::Arc;

fn row(rid: &str, song: &str, at: i64) -> Entry {
    Entry {
        source: SPOTIFY.into(),
        id: song.into(),
        uri: format!("spotify:track:{song}"),
        title: format!("T{song}"),
        artist: "A".into(),
        rid: rid.into(),
        at,
        ..Entry::default()
    }
}

fn mix(rows: Vec<Entry>) -> Playlist {
    Playlist {
        id: "upl_x".into(),
        name: "Mix".into(),
        name_at: 1,
        tracks: rows.into_iter().map(Arc::new).collect(),
        ..Playlist::default()
    }
}

fn gone(rows: &[(&str, i64)]) -> BTreeMap<String, i64> {
    rows.iter().map(|(rid, at)| (rid.to_string(), *at)).collect()
}

fn doc(p: Option<Playlist>, dropped_at: i64) -> Doc {
    Doc {
        id: "upl_x".into(),
        playlist: p,
        dropped_at,
        spotify: String::new(),
    }
}

fn there(p: Playlist) -> Doc {
    doc(Some(p), 0)
}

fn liked(rows: Vec<Entry>) -> Doc {
    let p = Playlist {
        id: LIKED.into(),
        name: "liked".into(),
        name_at: 0,
        ..mix(rows)
    };
    Doc {
        id: LIKED.into(),
        ..there(p)
    }
}

fn rows(d: &Doc) -> Vec<&str> {
    let p = d.playlist.as_ref().expect("a playlist");
    p.tracks.iter().map(|e| &*e.rid).collect()
}

#[track_caller]
fn same(a: &Doc, b: &Doc) {
    assert_eq!(a.json().written(), b.json().written());
}

#[test]
fn both_sides_new_rows_are_kept_after_the_row_they_follow() {
    let (r1, r2) = (row("r1", "1", 10), row("r2", "2", 10));
    let a = there(mix(vec![r1.clone(), r2.clone(), row("a1", "3", 20)]));
    let b = there(mix(vec![row("b0", "4", 21), r1, r2]));
    let m = docs(&a, &b);
    assert_eq!(rows(&m), ["b0", "r1", "r2", "a1"]);
    same(&m, &docs(&b, &a));
}

#[test]
fn a_row_taken_out_on_one_side_stays_out() {
    let a = there(mix(vec![row("r1", "1", 10), row("r2", "2", 10)]));
    let b = there(Playlist {
        gone: gone(&[("r2", 30)]),
        ..mix(vec![row("r1", "1", 10)])
    });
    let m = docs(&a, &b);
    assert_eq!(rows(&m), ["r1"]);
    assert_eq!(m.playlist.unwrap().gone["r2"], 30);
}

#[test]
fn the_later_order_wins_and_the_others_new_row_follows_its_neighbour() {
    let a = there(Playlist {
        order_at: 50,
        order_by: "devA".into(),
        ..mix(vec![row("r3", "3", 10), row("r1", "1", 10), row("r2", "2", 10)])
    });
    let b = there(mix(vec![
        row("r1", "1", 10),
        row("n", "9", 60),
        row("r2", "2", 10),
        row("r3", "3", 10),
    ]));
    let m = docs(&b, &a);
    assert_eq!(rows(&m), ["r3", "r1", "n", "r2"]);
    same(&m, &docs(&a, &b));
}

#[test]
fn the_name_set_last_wins() {
    let named = |name: &str, name_at| {
        there(Playlist {
            name: name.into(),
            name_at,
            ..mix(vec![])
        })
    };
    let (a, b) = (named("Old", 5), named("New", 9));
    assert_eq!(docs(&a, &b).playlist.unwrap().name, "New");
    assert_eq!(docs(&b, &a).playlist.unwrap().name, "New");
}

#[test]
fn a_deleted_playlist_stays_deleted_unless_changed_afterwards() {
    let p = there(mix(vec![row("r1", "1", 10)]));
    let deleted = doc(None, 100);
    assert_eq!(docs(&p, &deleted).playlist, None);
    assert_eq!(docs(&deleted, &p).playlist, None);
    let later = there(mix(vec![row("r1", "1", 10), row("r2", "2", 150)]));
    let m = docs(&deleted, &later);
    assert!(m.playlist.is_some(), "a song added after the delete brings it back");
    assert_eq!(m.dropped_at, 100);
}

#[test]
fn the_same_song_liked_on_two_devices_is_liked_once() {
    let a = liked(vec![row("aa", "1", 10), row("ab", "2", 11)]);
    let b = liked(vec![row("ba", "1", 12)]);
    let m = docs(&a, &b);
    assert_eq!(rows(&m), ["aa", "ab"]);
    let marks = &m.playlist.as_ref().unwrap().gone;
    assert_eq!(marks["ba"], 12, "the other row is gone, so it can't come back");
    same(&m, &docs(&b, &a));
    // (taken back on b afterwards: it stays taken back on both)
    let mut back = liked(vec![row("ab", "2", 11)]);
    back.playlist.as_mut().unwrap().gone = gone(&[("aa", 40), ("ba", 40)]);
    assert_eq!(rows(&docs(&m, &back)), ["ab"]);
}

/// A music server's song has one id on every device: liked on two of them it is one song. A phone's own files are told
/// apart by the device.
#[test]
fn a_servers_song_liked_on_two_devices_is_liked_once() {
    let song = |id: &str, rid: &str, dev: &str| Entry {
        source: LOCAL.into(),
        id: id.into(),
        uri: "u".into(),
        title: "T".into(),
        dev: dev.into(),
        ..row(rid, "", 1)
    };
    let net = "net.0a1b2c3d.0011223344556677";
    let a = liked(vec![song(net, "r1", "phone"), song("12", "r2", "phone")]);
    let b = liked(vec![song(net, "r3", "tablet"), song("12", "r4", "tablet")]);
    let m = docs(&a, &b);
    let mut left = rows(&m);
    left.sort();
    assert_eq!(left, ["r1", "r2", "r4"]);
    same(&m, &docs(&b, &a));
}

#[test]
fn the_doc_goes_through_json() {
    let d = Doc {
        dropped_at: 3,
        spotify: "spid".into(),
        ..there(Playlist {
            gone: gone(&[("r0", 5)]),
            order_at: 7,
            order_by: "d".into(),
            ..mix(vec![row("r1", "1", 10)])
        })
    };
    let back = Doc::from_json(&json::read(&d.json().written()).unwrap()).unwrap();
    same(&d, &back);
    assert_eq!(back.spotify, "spid");
}

/// User's spec 01-02 §12.2, "동일 항목의 중복 생성 방지": each of two devices, apart, put in the same song, and it stood there twice.
#[test]
fn the_same_song_put_in_on_two_devices_while_apart_is_there_once() {
    let r1 = row("r1", "1", 10);
    let a = there(mix(vec![r1.clone(), row("a1", "2", 20), row("a2", "3", 21)]));
    let b = there(mix(vec![r1.clone(), row("b1", "2", 30), row("b2", "4", 31)]));
    let m = docs(&a, &b);
    let mut left = rows(&m);
    left.sort();
    assert_eq!(left, ["a1", "a2", "b2", "r1"]);
    assert_eq!(
        m.playlist.as_ref().unwrap().gone["b1"],
        30,
        "so that it can't come back"
    );
    same(&m, &docs(&b, &a));
    same(&m, &docs(&m, &b));
    same(&m, &docs(&m, &a));
    // a third one that put it in too, and hears of them in any order
    let c = there(mix(vec![r1, row("c1", "2", 25)]));
    let all = docs(&m, &c);
    assert_eq!(
        rows(&all)
            .iter()
            .filter(|r| r.ends_with('1') && **r != "r1")
            .collect::<Vec<_>>(),
        [&"a1"]
    );
    same(&all, &docs(&docs(&b, &c), &docs(&c, &a)));
}

/// Two rows of one song that both devices have are not two put in apart: at the first meeting after this rule came, nothing
/// goes out of a playlist that was the same on both, whatever else each changed.
#[test]
fn two_rows_of_one_song_that_both_devices_already_have_stay() {
    let both = vec![
        row("a1", "2", 20),
        row("b1", "2", 30),
        row("r1", "1", 10),
        row("b2", "2", 31),
    ];
    let (a, b) = (there(mix(both.clone())), there(mix(both.clone())));
    assert_eq!(rows(&docs(&a, &b)), ["a1", "b1", "r1", "b2"]);
    // each puts another song in, and one of them the same song a fourth time
    let a = there(mix([&both[..], &[row("a3", "3", 40)]].concat()));
    let b = there(mix([&both[..], &[row("b3", "4", 41), row("b4", "2", 42)]].concat()));
    let m = docs(&a, &b);
    let mut left = rows(&m);
    left.sort();
    assert_eq!(left, ["a1", "a3", "b1", "b2", "b3", "b4", "r1"]);
    assert!(m.playlist.as_ref().unwrap().gone.is_empty());
    same(&m, &docs(&b, &a));
}

/// Twice on one device is what the user wanted there.
#[test]
fn a_song_put_in_twice_on_one_device_stays_twice() {
    let r1 = row("r1", "1", 10);
    let a = there(mix(vec![r1.clone(), row("a1", "2", 20), row("a2", "2", 21)]));
    let b = there(mix(vec![r1.clone()]));
    assert_eq!(rows(&docs(&a, &b)), ["r1", "a1", "a2"]);
    // (the other put it in once meanwhile: twice, not three times)
    let b = there(mix(vec![r1.clone(), row("b1", "2", 30)]));
    let m = docs(&a, &b);
    assert_eq!(rows(&m).len(), 3, "{:?}", rows(&m));
    same(&m, &docs(&b, &a));
    // one the other device has had, in the list or taken out there, is not one put in apart
    let a = there(mix(vec![r1.clone(), row("a1", "1", 20)]));
    let b = there(mix(vec![r1, row("b1", "5", 30)]));
    assert_eq!(rows(&docs(&a, &b)).len(), 3);
}

/// Numbers in no order, the same every run.
struct Dice(u64);

impl Dice {
    fn below(&mut self, n: usize) -> usize {
        self.0 = self.0.wrapping_add(0x9e37_79b9_7f4a_7c15);
        let z = (self.0 ^ (self.0 >> 30)).wrapping_mul(0xbf58_476d_1ce4_e5b9);
        let z = (z ^ (z >> 27)).wrapping_mul(0x94d0_49bb_1331_11eb);
        ((z ^ (z >> 31)) % n as u64) as usize
    }
}

/// Edits on three devices, two of them now and then together, then all: all end the same.
#[test]
fn devices_editing_at_once_end_the_same() {
    for seed in 0..40 {
        let mut dice = Dice(seed);
        let mut clock = 100;
        let mut all = vec![there(mix(vec![row("s1", "1", 1), row("s2", "2", 1)])); 3];
        for n in 0..60 {
            let i = dice.below(3);
            clock += 1 + dice.below(4) as i64;
            let what = dice.below(6);
            if what == 5 {
                let j = dice.below(3);
                let m = docs(&all[i], &all[j]);
                all[i] = m.clone();
                all[j] = m;
                continue;
            }
            let Some(p) = &mut all[i].playlist else {
                continue;
            };
            let len = p.tracks.len();
            match what {
                0 | 1 => {
                    let song = dice.below(30).to_string();
                    let at = dice.below(len + 1);
                    p.tracks.insert(at, Arc::new(row(&format!("n{n}"), &song, clock)));
                }
                2 if len > 0 => {
                    let out = p.tracks.remove(dice.below(len));
                    p.gone.insert(out.rid.clone(), clock);
                }
                3 if len > 1 => {
                    let e = p.tracks.remove(dice.below(len));
                    p.tracks.insert(dice.below(len), e);
                    p.order_at = clock;
                    p.order_by = format!("dev{i}");
                }
                4 => {
                    p.name = format!("N{clock}");
                    p.name_at = clock;
                }
                _ => {}
            }
        }
        for _ in 0..2 {
            for (i, j) in (0..9).map(|k| (k / 3, k % 3)) {
                let m = docs(&all[i], &all[j]);
                all[i] = m.clone();
                all[j] = m;
            }
        }
        same(&all[0], &all[1]);
        same(&all[1], &all[2]);
        same(&all[0], &docs(&all[0], &all[0]));
    }
}

#[test]
fn it_is_the_same_whichever_comes_first() {
    for seed in 0..60 {
        let mut dice = Dice(1_000 + seed);
        let mut any = || {
            let mut l: Vec<Entry> = Vec::new();
            for _ in 0..dice.below(6) {
                let (rid, song) = (format!("r{}", dice.below(8)), dice.below(5).to_string());
                let at = 1 + dice.below(49) as i64;
                if l.iter().all(|e| e.rid != rid) {
                    l.push(row(&rid, &song, at));
                }
            }
            let out = (0..dice.below(3)).map(|_| (format!("r{}", dice.below(8)), 1 + dice.below(49) as i64));
            there(Playlist {
                gone: out.collect(),
                order_at: dice.below(3) as i64,
                order_by: format!("d{}", dice.below(2)),
                name: format!("n{}", dice.below(3)),
                name_at: dice.below(3) as i64,
                ..mix(l)
            })
        };
        let (a, b) = (any(), any());
        let m = docs(&a, &b);
        same(&m, &docs(&b, &a));
        same(&m, &docs(&m, &b));
        same(&m, &docs(&a, &m));
    }
}
