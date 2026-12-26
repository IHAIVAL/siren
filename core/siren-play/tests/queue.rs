//! The app's queue with songs of several sources: the songs in a row one player gets at once, songs put in, taken out and
//! moved, another device, the end of the list, and how it is kept.

use siren_play::mixed::*;
use siren_play::state::{PlaceKind, Repeat, State};
use siren_sync::{Entry, Playlist};
use std::cell::Cell;
use std::sync::Arc;

/// "s1" a song of Spotify, "y1" of YouTube Music (its id made as long as a video's), "f1" a file.
fn song(name: &str) -> Arc<Entry> {
    let id = &if name.starts_with('y') {
        format!("{name:_<11}")
    } else {
        name.to_owned()
    };
    let (source, uri) = match id.as_bytes()[0] {
        b's' => ("spotify", format!("spotify:track:{id}")),
        b'y' => ("ytm", format!("ytm:{id}")),
        _ => ("local", format!("content://{id}")),
    };
    Arc::new(Entry {
        source: source.into(),
        id: id.into(),
        uri,
        title: name.into(),
        artist: "A".into(),
        duration_ms: 200_000,
        ..Entry::default()
    })
}

fn songs(ids: &str) -> Vec<Arc<Entry>> {
    ids.split(' ').map(song).collect()
}

struct Around {
    now: Cell<i64>,
    pos: i64,
    repeat: Repeat,
    elsewhere: bool,
    radio: bool,
    gone: &'static str,
}

impl World for Around {
    fn now(&self) -> i64 {
        self.now.get()
    }
    fn draws(&self, n: usize) -> Vec<usize> {
        vec![0; n.saturating_sub(1)]
    }
    fn local_playable(&self, e: &Entry) -> bool {
        e.id != self.gone
    }
    fn logged_in(&self) -> bool {
        true
    }
    fn find_local(&self, _: &Entry) -> Option<Entry> {
        None
    }
    fn position(&self) -> i64 {
        self.pos
    }
    fn repeat(&self) -> Repeat {
        self.repeat
    }
    fn elsewhere(&self) -> bool {
        self.elsewhere
    }
    fn radio(&self) -> bool {
        self.radio
    }
}

struct App {
    w: Around,
    q: Mixed,
    /// What the players were asked, a line each.
    log: Vec<String>,
    whole: Option<Whole>,
    look: Option<(i64, u32)>,
}

fn ids<'a>(l: impl Iterator<Item = &'a Arc<Entry>>) -> String {
    l.map(|e| e.title.as_str()).collect::<Vec<_>>().join(" ")
}

impl App {
    fn new(list: &str) -> Self {
        let mut a = Self {
            w: Around {
                now: Cell::new(10_000),
                pos: 0,
                repeat: Repeat::Off,
                elsewhere: false,
                radio: false,
                gone: "",
            },
            q: Mixed::default(),
            log: Vec::new(),
            whole: None,
            look: None,
        };
        a.play(list, 0);
        a
    }

    fn play(&mut self, list: &str, start: i32) {
        let pl = Playlist {
            id: "p".into(),
            name: "Mix".into(),
            tracks: songs(list),
            ..Playlist::default()
        };
        let d = self.q.play(&pl, start, false, 0, &self.w);
        self.act(d);
    }

    fn act(&mut self, todo: Vec<Do>) {
        for d in todo {
            match d {
                Do::PlayPhone { song, after } => self.log.push(format!("phone {}", ids([song].iter().chain(&after)))),
                Do::PhoneAfter(l) => self.log.push(format!("after {}", ids(l.iter()))),
                Do::PlaySpotify { uri, after, .. } => {
                    let l: Vec<String> = [uri]
                        .into_iter()
                        .chain(after)
                        .map(|u| u.replace("spotify:track:", ""))
                        .collect();
                    self.log.push(format!("spotify {}", l.join(" ")));
                }
                Do::Look { ms, generation } => self.look = Some((self.w.now() + ms, generation)),
                Do::Later(g) => {
                    let d = self.q.song_over(g, &self.w);
                    self.act(d);
                }
                Do::KeepWhole(w) => self.whole = Some(w),
                Do::Keep(k) => {
                    self.whole = None;
                    if k.is_none() {
                        self.log.push("over".into());
                    }
                }
                Do::Say(n) => self.log.push(format!("{n:?}")),
                Do::Stopped => self.log.push("stopped".into()),
                Do::Changed => {}
                d => panic!("{d:?}"),
            }
        }
    }

    fn last(&self) -> &str {
        self.log.last().map_or("", String::as_str)
    }

    fn at(&self) -> String {
        let l: Vec<&Arc<Entry>> = self.q.queue().collect();
        l.get(self.q.index()).map_or(String::new(), |e| e.title.clone())
    }

    fn list(&self) -> String {
        ids(self.q.queue())
    }

    fn pass(&mut self, ms: i64) {
        self.w.now.set(self.w.now() + ms);
    }

    fn spotify(&mut self, id: &str, pos: i64) {
        let d = self.q.spotify_state(id, false, pos, 200_000, &self.w);
        self.act(d);
    }

    fn insert(&mut self, id: &str, next: bool) {
        let d = self.q.insert(vec![song(id)], next, &self.w);
        self.act(d);
    }

    fn looks(&mut self) {
        let (at, g) = self.look.take().expect("it is to be looked at");
        self.w.now.set(at);
        let d = self.q.look(g, &self.w);
        self.act(d);
    }
}

/// The library's songs of every source, as one list (U4).
#[test]
fn a_list_that_is_no_shared_playlist_plays_and_is_kept_with_its_songs() {
    let mut a = App::new("s9");
    let from = From {
        kind: PlaceKind::Playlist,
        name: "Songs".into(),
        key: Some("siren:songs".into()),
        ..From::default()
    };
    let d = a.q.play_list(from.clone(), songs("s1 y2 f3 f4 s5"), 2, false, 0, &a.w);
    a.act(d);
    assert_eq!(a.last(), "phone f3 f4");
    let (place, after) = a.q.place().unwrap();
    assert_eq!(
        (place.name.as_str(), place.uri.as_deref(), place.count),
        ("Songs", Some("siren:songs"), 5)
    );
    assert_eq!(after.len(), 2);
    let d = a.q.prev_track(&a.w);
    a.act(d);
    assert_eq!((a.at().as_str(), a.last()), ("y2", "phone y2 f3 f4"));
    let kept = Whole::decode(&a.whole.as_ref().unwrap().encode()).unwrap();
    assert_eq!(
        (kept.from, ids(kept.songs.iter()).as_str(), kept.index),
        (from.clone(), "s1 y2 f3 f4 s5", 1)
    );
    // (nothing to play: what plays goes on)
    let n = a.log.len();
    let d = a.q.play_list(from, Vec::new(), 0, false, 0, &a.w);
    a.act(d);
    assert_eq!((a.at().as_str(), a.log.len()), ("y2", n));
}

#[test]
fn a_list_shuffled_begins_with_the_song_asked_for() {
    let mut a = App::new("s9");
    let d = a.q.play_list(From::default(), songs("s1 y2 f3 s4"), 2, true, 0, &a.w);
    a.act(d);
    assert_eq!((a.at().as_str(), a.q.index(), a.q.shuffled()), ("f3", 0, true));
    let mut l: Vec<String> = a.list().split(' ').map(str::to_owned).collect();
    l.sort();
    assert_eq!(l, ["f3", "s1", "s4", "y2"]);
}

#[test]
fn songs_in_a_row_go_to_their_player_at_once() {
    let mut a = App::new("s1 s2 y3 f4 s5");
    assert_eq!(a.last(), "spotify s1 s2");
    a.pass(2_000);
    a.spotify("s1", 5_000);
    a.pass(195_000);
    a.spotify("s2", 100);
    assert_eq!((a.at().as_str(), a.log.len()), ("s2", 1), "Spotify went on by itself");
    a.pass(150_000);
    a.spotify("s2", 150_000);
    // (its autoplay is no song of the queue's: the next ones are the phone's)
    a.pass(50_000);
    a.spotify("other", 100);
    assert_eq!(a.last(), "phone y3 f4");
    let d = a.q.phone_at(1, "local:f4", &a.w);
    a.act(d);
    assert_eq!((a.at().as_str(), a.last()), ("f4", "phone y3 f4"));
    let d = a.q.ended(&a.w).unwrap();
    a.act(d);
    assert_eq!(a.last(), "spotify s5");
}

#[test]
fn a_run_ends_before_a_file_that_is_gone() {
    let mut a = App::new("f1");
    a.w.gone = "f3";
    a.play("f1 y2 f3 f4", 0);
    assert_eq!(a.last(), "phone f1 y2");
}

#[test]
fn the_phones_player_gets_more_as_its_songs_run_out() {
    let list: Vec<String> = (1..=40).map(|i| format!("f{i}")).collect();
    let mut a = App::new(&list.join(" "));
    assert_eq!(a.last(), format!("phone {}", list[..26].join(" ")));
    let mut asked = a.log.len();
    for i in 1..40 {
        let d = a.q.phone_at(i, &format!("local:f{}", i + 1), &a.w);
        a.act(d);
        assert_eq!(a.at(), format!("f{}", i + 1));
        assert!(i == 39 || a.q.follows(i + 1, &a.w), "{i}: it has the next one");
        asked = a.log.len() - asked;
    }
    assert!(!a.q.follows(40, &a.w));
    assert!(a.log.len() < 5, "{:?}", a.log);
}

#[test]
fn the_same_song_twice_in_a_row_is_two_songs() {
    let mut a = App::new("s1 s1 f2");
    a.pass(2_000);
    a.spotify("s1", 5_000);
    a.pass(193_000);
    a.spotify("s1", 198_000);
    a.pass(2_000);
    a.spotify("s1", 100);
    assert_eq!((a.q.index(), a.log.len()), (1, 1));
    a.pass(198_000);
    a.spotify("s1", 198_000);
    a.pass(2_000);
    a.spotify("s1", 100);
    assert_eq!((a.q.index(), a.last()), (2, "phone f2"));
}

#[test]
fn a_song_put_in_does_not_cut_the_one_playing() {
    let mut a = App::new("s1 s2 s3");
    a.pass(2_000);
    a.spotify("s1", 5_000);
    a.insert("f9", true);
    assert_eq!((a.list().as_str(), a.log.len()), ("s1 f9 s2 s3", 1), "Spotify plays on");
    a.looks();
    assert_eq!(a.last(), "phone f9", "a moment before Spotify would go on to s2");
    assert_eq!(a.w.now(), 12_000 + 195_000 - 350);
    let d = a.q.ended(&a.w).unwrap();
    a.act(d);
    assert_eq!(a.last(), "spotify s2 s3");

    // (one taken out further on: Spotify goes on by itself up to there)
    a.play("s1 s2 s3 s4", 0);
    a.pass(2_000);
    a.spotify("s1", 5_000);
    let d = a.q.remove(2, &a.w);
    a.act(d);
    a.pass(195_000);
    a.spotify("s2", 100);
    assert_eq!((a.at().as_str(), a.last()), ("s2", "spotify s1 s2 s3 s4"));
    a.looks();
    assert_eq!(a.last(), "spotify s4");

    // (put in, then moved further on: Spotify still goes on by itself up to there)
    a.play("s1 s2 s3 s4", 0);
    a.pass(2_000);
    a.spotify("s1", 5_000);
    a.insert("f9", true);
    let d = a.q.move_to(1, 2, &a.w);
    a.act(d);
    assert_eq!(a.list(), "s1 s2 f9 s3 s4");
    a.looks();
    assert_eq!(a.at(), "s1", "it is not ended after all");
    a.pass(-195_000 + 350);
    a.pass(195_000);
    a.spotify("s2", 100);
    assert_eq!((a.at().as_str(), a.last()), ("s2", "spotify s1 s2 s3 s4"));
    a.looks();
    assert_eq!(a.last(), "phone f9");
}

#[test]
fn a_look_waits_while_the_song_is_paused_and_moves_with_a_seek() {
    let mut a = App::new("s1 s2");
    a.pass(2_000);
    a.spotify("s1", 5_000);
    a.insert("f9", true);
    let first = a.look.unwrap();
    let d = a.q.spotify_state("s1", true, 6_000, 200_000, &a.w);
    a.act(d);
    a.look = Some(first);
    a.looks();
    assert_eq!((a.at().as_str(), a.look), ("s1", None), "paused: nothing");
    a.spotify("s1", 190_000);
    a.looks();
    assert_eq!(a.last(), "phone f9");
}

#[test]
fn a_song_put_back_near_its_end_is_not_over() {
    let mut a = App::new("s1 f2");
    a.pass(2_000);
    a.spotify("s1", 197_000);
    let d = a.q.sought(0, &a.w);
    a.act(d);
    a.spotify("s1", 200);
    assert_eq!((a.at().as_str(), a.log.len()), ("s1", 1));
}

#[test]
fn next_goes_before_what_was_added_and_added_songs_keep_their_order() {
    let mut a = App::new("f1 f2 f3");
    a.insert("y1", false);
    a.insert("y2", false);
    a.insert("s3", true);
    a.insert("y4", false);
    assert_eq!(a.list(), "f1 s3 y1 y2 y4 f2 f3");
    assert_eq!(a.last(), "after ", "the next one is Spotify's");
    let d = a.q.next(&a.w);
    a.act(d);
    a.insert("f5", false);
    assert_eq!(a.list(), "f1 s3 y1 y2 y4 f5 f2 f3");
}

#[test]
fn songs_are_moved_and_taken_out_after_the_one_playing_only() {
    let mut a = App::new("f1 f2 f3 f4");
    let d = a.q.next(&a.w);
    a.act(d);
    let d = a.q.move_to(3, 2, &a.w);
    a.act(d);
    assert_eq!((a.list().as_str(), a.last()), ("f1 f2 f4 f3", "after f4 f3"));
    for d in [
        a.q.move_to(0, 2, &a.w),
        a.q.move_to(1, 2, &a.w),
        a.q.move_to(2, 9, &a.w),
        a.q.remove(1, &a.w),
        a.q.remove(9, &a.w),
    ] {
        assert!(d.is_empty());
    }
    let d = a.q.remove(2, &a.w);
    a.act(d);
    assert_eq!((a.list().as_str(), a.last(), a.q.index()), ("f1 f2 f3", "after f3", 1));
    let d = a.q.remove(0, &a.w);
    a.act(d);
    assert_eq!((a.list().as_str(), a.at().as_str()), ("f2 f3", "f2"));
}

#[test]
fn a_song_put_into_a_shuffled_queue_stays_beside_its_neighbour() {
    let mut a = App::new("f1 f2 f3 f4");
    let d = a.q.set_shuffle(true, &a.w);
    a.act(d);
    let shuffled = a.list();
    a.insert("y9", true);
    assert_eq!(a.list(), shuffled.replacen("f1", "f1 y9", 1));
    let d = a.q.set_shuffle(false, &a.w);
    a.act(d);
    assert_eq!(a.list(), "f1 y9 f2 f3 f4");
    assert_eq!(a.last(), "after y9 f2 f3 f4");
}

#[test]
fn another_device_plays_spotifys_songs_only() {
    let mut a = App::new("f1");
    a.w.elsewhere = true;
    a.play("s1 f2 s3 y4 s5", 0);
    assert_eq!(a.last(), "spotify s1 s3 s5");
    a.pass(2_000);
    let d = a.q.follow_there("spotify:old", true, &a.w);
    assert!(d.is_empty(), "the song before is still named");
    let d = a.q.follow_there("spotify:s1", true, &a.w);
    a.act(d);
    let d = a.q.follow_there("spotify:s3", true, &a.w);
    a.act(d);
    assert_eq!((a.at().as_str(), a.last()), ("s3", "spotify s1 s3 s5"));
    for (id, at) in [("spotify:s1", "s1"), ("spotify:s3", "s3")] {
        let d = a.q.follow_there(id, true, &a.w);
        a.act(d);
        assert_eq!(
            (a.at().as_str(), a.last()),
            (at, "spotify s1 s3 s5"),
            "someone went back there"
        );
    }
    let d = a.q.jump_to(3, &a.w);
    a.act(d);
    assert_eq!((a.at().as_str(), a.last()), ("s3", "OnlySpotify"), "it plays on");
    a.pass(2_000);
    for id in ["spotify:s5", "spotify:auto"] {
        let d = a.q.follow_there(id, true, &a.w);
        a.act(d);
    }
    assert_eq!((a.q.is_active(), a.last()), (false, "over"), "its own autoplay follows");
}

#[test]
fn a_song_put_in_while_another_device_plays_goes_into_its_own_queue() {
    let mut a = App::new("f1");
    a.w.elsewhere = true;
    a.play("s1 f2 s3", 0);
    a.pass(2_000);
    let d = a.q.follow_there("spotify:s1", true, &a.w);
    a.act(d);
    a.insert("s8", false);
    a.insert("s9", true);
    assert_eq!(
        (a.list().as_str(), a.last()),
        ("s1 s8 s9 f2 s3", "spotify s1 s3"),
        "nothing is played anew"
    );
    for name in ["s8", "s9", "s3"] {
        let d = a.q.follow_there(&format!("spotify:{name}"), true, &a.w);
        a.act(d);
        assert_eq!((a.at().as_str(), a.last()), (name, "spotify s1 s3"));
    }

    // (one taken out: it plays there, and the queue goes on from it)
    a.play("s1 s2 s3", 0);
    a.pass(2_000);
    let d = a.q.follow_there("spotify:s1", true, &a.w);
    a.act(d);
    let d = a.q.remove(1, &a.w);
    a.act(d);
    let d = a.q.follow_there("spotify:s2", true, &a.w);
    a.act(d);
    assert_eq!((a.at().as_str(), a.last()), ("s3", "spotify s3"));
}

#[test]
fn a_queue_sent_to_another_device_goes_on_there_without_the_phones_songs() {
    let mut a = App::new("s1 f2 s3 s4");
    assert_eq!(a.last(), "spotify s1");
    a.pass(2_000);
    a.w.elsewhere = true;
    for id in ["spotify:s1", "spotify:auto"] {
        let d = a.q.follow_there(id, true, &a.w);
        a.act(d);
    }
    assert_eq!((a.at().as_str(), a.last()), ("s3", "spotify s3 s4"));
    // (back on the phone, which has the file)
    let mut a = App::new("f1");
    a.w.elsewhere = true;
    a.play("s1 s2 f3 s4", 0);
    assert_eq!(a.last(), "spotify s1 s2 s4");
    a.w.elsewhere = false;
    a.pass(2_000);
    a.spotify("s2", 5_000);
    a.looks();
    assert_eq!(a.last(), "phone f3");
}

#[test]
fn the_end_of_the_list_goes_on_as_its_last_song_does() {
    let mut a = App::new("s1 f2");
    let d = a.q.next(&a.w);
    a.act(d);
    let d = a.q.ended(&a.w).unwrap();
    a.act(d);
    assert_eq!(a.last(), "stopped", "a file: nothing follows");

    a.w.radio = true;
    a.play("s1 y2", 1);
    assert!(a.q.goes_on(&a.w) && a.q.follows(1, &a.w));
    let d = a.q.phone_at(1, "ytm:auto", &a.w);
    a.act(d);
    assert_eq!((a.q.is_active(), a.last()), (false, "over"));
    a.play("s1 y2", 1);
    a.w.repeat = Repeat::All;
    assert!(!a.q.goes_on(&a.w) && !a.q.follows(1, &a.w));
}

#[test]
fn a_list_playing_becomes_the_queue_and_plays_on() {
    let mut a = App::new("f1");
    let from = From {
        kind: PlaceKind::Album,
        name: "Album".into(),
        key: Some("spotify:album:x".into()),
        ..From::default()
    };
    a.w.pos = 60_000;
    let list = songs("s1 s2 s3");
    a.q.adopt(from, list, vec![0, 1, 2], 1, false, None, None, true, &a.w);
    a.log.clear();
    a.insert("y9", true);
    assert_eq!((a.list().as_str(), a.log.len()), ("s1 s2 y9 s3", 0));
    let mut s = State::default();
    a.q.overlay(&mut s);
    assert_eq!(s.context.kind, PlaceKind::None, "not on its song yet");
    let (place, after) = a.q.place().unwrap();
    assert_eq!(
        (place.kind, place.name.as_str(), place.count),
        (PlaceKind::Album, "Album", 4)
    );
    assert_eq!(after.len(), 2);
    a.looks();
    assert_eq!(a.last(), "phone y9");
    assert_eq!(a.w.now(), 10_000 + 140_000 - 350);
}

#[test]
fn an_edited_queue_is_kept_with_its_songs() {
    let mut a = App::new("s1 f2 y3");
    assert!(a.whole.is_none(), "a playlist as it is, is kept as before");
    let d = a.q.set_shuffle(true, &a.w);
    a.act(d);
    a.insert("s9", false);
    let kept = a.whole.clone().unwrap();
    let text = kept.encode();
    assert!(text.starts_with("2\n"));
    assert_eq!(Saved::decode(&text), None, "the version before reads nothing");
    assert_eq!(Whole::decode(&text).as_ref(), Some(&kept));
    for bad in [
        "2\n",
        "2\n{}",
        "1\np\n0\n0\n0\nu",
        &text.replace("\"index\":0", "\"index\":7"),
        &text.replace("\"slots\":[0", "\"slots\":[1"),
        &text[..text.len() - 9],
    ] {
        assert_eq!(Whole::decode(bad), None, "{bad}");
    }

    let mut q = Mixed::default();
    let back = q.restore_whole(Whole::decode(&text).unwrap(), None, &a.w).unwrap();
    assert!(matches!(&back[0], Do::ShowPaused(e) if e.id == "s1"));
    assert_eq!((ids(q.queue()), q.waiting(), q.shuffled()), (a.list(), true, true));
    let d = q.resume(&a.w).unwrap();
    assert!(
        d.iter()
            .any(|d| matches!(d, Do::PlaySpotify { uri, .. } if uri.ends_with("s1")))
    );
}

#[test]
fn a_long_queue_is_kept_around_the_song_it_is_on() {
    let list: Vec<String> = (1..=1500).map(|i| format!("f{i}")).collect();
    let mut a = App::new(&list.join(" "));
    let d = a.q.jump_to(700, &a.w);
    a.act(d);
    a.insert("y1", true);
    let kept = Whole::decode(&a.whole.as_ref().unwrap().encode()).unwrap();
    assert_eq!((kept.songs.len(), kept.index), (1000, 200));
    assert_eq!(kept.songs[kept.slots[kept.index]].id, "f701");
    assert_eq!(kept.songs[kept.slots[kept.index + 1]].title, "y1");
}

#[test]
fn a_phone_list_brought_back_after_a_restart_goes_on_as_the_queues() {
    let mut a = App::new("f1 f2 s3");
    a.insert("y9", true);
    let whole = a.whole.clone().unwrap();
    let mut q = Mixed::default();
    q.restore_whole(whole, Some("local:f1"), &a.w).unwrap();
    assert!(!q.waiting(), "the phone's player has it");
    q.phone_has(4, &["local:f1".into(), "ytm:y9_________".into(), "local:f2".into()]);
    assert!(q.follows(6, &a.w) && !q.follows(7, &a.w));
    a.q = q;
    let d = a.q.phone_at(5, "ytm:y9_________", &a.w);
    a.act(d);
    assert_eq!(a.at(), "y9");
}
