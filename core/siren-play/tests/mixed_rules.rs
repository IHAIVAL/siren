//! A shared playlist playing its songs one at a time on their own sources (MixedQueueTest before the move, the same
//! expected answers).

use siren_play::mixed::*;
use siren_play::resolve::Source;
use siren_play::state::{PlaceKind, Repeat, State};
use siren_sync::{Entry, Playlist};
use std::cell::Cell;
use std::collections::HashSet;
use std::sync::Arc;

fn entry(source: &str, id: &str, uri: &str, title: &str, artist: &str) -> Entry {
    Entry {
        source: source.into(),
        id: id.into(),
        uri: uri.into(),
        title: title.into(),
        artist: artist.into(),
        ..Entry::default()
    }
}

fn on_spotify(id: &str, title: &str, artist: &str) -> Entry {
    entry("spotify", id, &format!("spotify:track:{id}"), title, artist)
}

fn s1() -> Entry {
    Entry {
        isrc: "X1".into(),
        duration_ms: 200_000,
        ..on_spotify("sp1", "One", "A")
    }
}

fn l2() -> Entry {
    entry("local", "22", "content://media/22", "Two", "B")
}

fn s3() -> Entry {
    Entry {
        duration_ms: 180_000,
        ..on_spotify("sp3", "Three", "C")
    }
}

/// The song on Spotify that stands in for a file that is gone.
fn sp2() -> Entry {
    Entry {
        id: "sp2".into(),
        uri: "spotify:track:sp2".into(),
        ..s3()
    }
}

fn playlist(id: &str, name: &str, tracks: Vec<Entry>) -> Playlist {
    Playlist {
        id: id.into(),
        name: name.into(),
        tracks: tracks.into_iter().map(Arc::new).collect(),
        ..Playlist::default()
    }
}

fn mix() -> Playlist {
    playlist("p1", "Mix", vec![s1(), l2(), s3()])
}

fn many(n: i32) -> Playlist {
    let songs = (1..=n).map(|i| on_spotify(&format!("t{i}"), &format!("T{i}"), "A"));
    playlist("p1", "Mix", songs.collect())
}

struct Around {
    now: i64,
    gone: HashSet<String>,
    signed_in: bool,
    local_same: Option<Entry>,
    spotify_same: Option<Entry>,
    pos: i64,
    rep: Repeat,
    seed: Cell<usize>,
    /// Where every song is looked for, when it is not as by itself.
    looks: Option<Vec<Source>>,
}

impl World for Around {
    fn now(&self) -> i64 {
        self.now
    }
    fn draws(&self, n: usize) -> Vec<usize> {
        let draw = |bound: usize| {
            self.seed
                .set(self.seed.get().wrapping_mul(1103515245).wrapping_add(12345));
            (self.seed.get() >> 16) % bound
        };
        (2..=n).rev().map(draw).collect()
    }
    fn local_playable(&self, e: &Entry) -> bool {
        !self.gone.contains(&e.id)
    }
    fn logged_in(&self) -> bool {
        self.signed_in
    }
    fn find_local(&self, _: &Entry) -> Option<Entry> {
        self.local_same.clone()
    }
    fn position(&self) -> i64 {
        self.pos
    }
    fn repeat(&self) -> Repeat {
        self.rep
    }
    fn looks_in(&self, e: &Entry) -> Vec<Source> {
        let own = if e.is_local() { Source::Spotify } else { Source::Phone };
        self.looks.clone().unwrap_or_else(|| vec![own])
    }
}

type Search = (Arc<Entry>, u32, Option<Entry>);
type Ask = (Arc<Entry>, u32, bool);

struct App {
    w: Around,
    q: Mixed,
    log: Vec<String>,
    said: Vec<Note>,
    stops: i32,
    /// When set, Spotify's answer to a search waits here until the test gives it.
    held: Option<Vec<Search>>,
    /// Name-only stand-ins asked about; with `hold_ask` the answer waits here, else it is yes at once.
    asks: Vec<Ask>,
    asked: i32,
    /// The songs looked for on Spotify, and those said to be passed over.
    searched: Vec<String>,
    passed: Vec<String>,
    hold_ask: bool,
    /// A song seen to end waits here until the test lets it.
    hold_end: bool,
    ends: Vec<u32>,
    /// The queue last kept for the next start, and the songs shown paused after one.
    kept: Option<Saved>,
    shown: Vec<String>,
    whole: Option<Whole>,
    /// The songs the phone's player was given anew after the one playing.
    after: Vec<Vec<String>>,
    looks: Vec<(i64, u32)>,
}

impl App {
    fn new() -> Self {
        let w = Around {
            now: 10_000,
            gone: HashSet::new(),
            signed_in: true,
            local_same: None,
            spotify_same: None,
            pos: 0,
            rep: Repeat::Off,
            seed: Cell::new(7),
            looks: None,
        };
        Self {
            w,
            q: Mixed::default(),
            log: Vec::new(),
            said: Vec::new(),
            stops: 0,
            held: None,
            asks: Vec::new(),
            asked: 0,
            searched: Vec::new(),
            passed: Vec::new(),
            hold_ask: false,
            hold_end: false,
            ends: Vec::new(),
            kept: None,
            shown: Vec::new(),
            whole: None,
            after: Vec::new(),
            looks: Vec::new(),
        }
    }

    fn act(&mut self, todo: Vec<Do>) {
        for d in todo {
            match d {
                Do::PlayPhone { song: e, .. } if e.source == "ytm" => {
                    self.log.push(format!("ytm:{}@{}", e.id, self.q.source()))
                }
                Do::PlayPhone { song: e, .. } => {
                    self.log
                        .push(format!("local:{}@{}/{}", e.id, self.q.source(), self.q.name()))
                }
                Do::PlaySpotify { uri, from_ms: 0, .. } => self.log.push(uri),
                Do::PlaySpotify { uri, from_ms, .. } => self.log.push(format!("{uri}@{from_ms}")),
                Do::FindOnSpotify { entry, generation } => {
                    self.searched.push(entry.id.clone());
                    let answer = (entry, generation, self.w.spotify_same.clone());
                    match &mut self.held {
                        Some(h) => h.push(answer),
                        None => self.found(answer),
                    }
                }
                Do::FindOnYtm { entry, .. } => self.log.push(format!("look for {} on ytm", entry.id)),
                Do::Confirm {
                    same,
                    generation,
                    on_spotify,
                    ..
                } => {
                    self.asked += 1;
                    self.asks.push((same, generation, on_spotify));
                    if !self.hold_ask {
                        self.answer(true);
                    }
                }
                Do::Keep(saved) => self.kept = saved,
                Do::ShowPaused(e) => self.shown.push(e.uri.clone()),
                Do::Say(n) => self.said.push(n),
                Do::PassedOver(e) => self.passed.push(e.id.clone()),
                Do::Seek(ms) => self.log.push(format!("seek:{ms}")),
                Do::Stopped => self.stops += 1,
                Do::Later(g) if self.hold_end => self.ends.push(g),
                Do::Later(g) => self.over(g),
                Do::Changed => {}
                Do::PhoneAfter(l) => self.after.push(l.iter().map(|e| e.id.clone()).collect()),
                Do::KeepWhole(s) => self.whole = Some(s),
                Do::Look { ms, generation } => self.looks.push((ms, generation)),
            }
        }
    }

    fn found(&mut self, (e, g, same): Search) {
        let d = self.q.found(e, g, same, &self.w);
        self.act(d);
    }
    fn answer(&mut self, yes: bool) {
        let (same, g, there) = self.asks.remove(0);
        let d = self.q.answered(same, g, there, yes, &self.w);
        self.act(d);
    }
    fn over(&mut self, g: u32) {
        let d = self.q.song_over(g, &self.w);
        self.act(d);
    }
    fn play(&mut self, pl: &Playlist, start: i32, shuffle: bool) {
        self.play_from(pl, start, shuffle, 0);
    }
    fn play_from(&mut self, pl: &Playlist, start: i32, shuffle: bool, ms: i64) {
        let d = self.q.play(pl, start, shuffle, ms, &self.w);
        self.act(d);
    }
    fn next(&mut self) {
        let d = self.q.next(&self.w);
        self.act(d);
    }
    fn prev(&mut self) {
        let d = self.q.prev(&self.w);
        self.act(d);
    }
    fn jump(&mut self, i: i32) {
        let d = self.q.jump_to(i, &self.w);
        self.act(d);
    }
    fn set_shuffle(&mut self, on: bool) {
        let d = self.q.set_shuffle(on, &self.w);
        self.act(d);
    }
    fn clear(&mut self) {
        let d = self.q.clear();
        self.act(d);
    }
    /// The song ended by itself; whether the queue took it.
    fn ended(&mut self) -> bool {
        let d = self.q.ended(&self.w);
        let took = d.is_some();
        self.act(d.unwrap_or_default());
        took
    }
    fn restore(&mut self, saved: &Saved, pl: &Playlist, on: Option<&str>) -> bool {
        let d = self.q.restore(saved, pl, on, &self.w);
        let back = d.is_some();
        self.act(d.unwrap_or_default());
        back
    }
    fn resume(&mut self) -> bool {
        let d = self.q.resume(&self.w);
        let on = d.is_some();
        self.act(d.unwrap_or_default());
        on
    }
    fn follow(&mut self, id: &str, playing: bool) {
        let d = self.q.follow(Some(id), playing);
        self.act(d);
    }
    /// A state of the in-app Spotify player.
    fn spotify(&mut self, id: &str, paused: bool, pos: i64, dur: i64) {
        let d = self.q.spotify_state(id, paused, pos, dur, &self.w);
        self.act(d);
    }
    fn ids(&self) -> Vec<String> {
        self.q.queue().map(|e| e.id.clone()).collect()
    }
    fn now_on(&self) -> String {
        self.ids()[self.q.index()].clone()
    }
    fn last(&self) -> &str {
        self.log.last().map_or("", String::as_str)
    }
}

#[test]
fn each_song_goes_to_its_own_source_in_order() {
    let mut a = App::new();
    a.play(&mix(), 0, false);
    assert!(a.q.is_active());
    assert_eq!("upl:p1", a.q.source());
    a.next();
    a.next();
    assert_eq!(a.log, ["spotify:track:sp1", "local:22@upl:p1/Mix", "spotify:track:sp3"]);
    a.next(); // (⏭ at the end goes round, as old next did)
    assert_eq!("spotify:track:sp1", a.last());
}

#[test]
fn a_youtube_music_song_plays_on_the_phone_and_spotifys_state_is_not_its_end() {
    let mut a = App::new();
    let y = entry("ytm", "ABCDEFGHIJ1", "ytm:ABCDEFGHIJ1", "Y", "D");
    a.play(&playlist("p2", "Mix", vec![y, s3()]), 0, false);
    assert_eq!(a.log, ["ytm:ABCDEFGHIJ1@upl:p2"]);
    // (a signed-out Spotify doesn't matter to it)
    a.w.signed_in = false;
    a.w.now += 10_000;
    a.spotify("sp3", true, 0, 180_000);
    assert_eq!(1, a.log.len());
    assert!(a.ended());
    assert_eq!(Some(&Note::LoginNeeded), a.said.last());
}

#[test]
fn prev_past_three_seconds_goes_back_to_the_start() {
    let mut a = App::new();
    a.play(&mix(), 1, false);
    a.w.pos = 5_000;
    a.prev();
    assert_eq!("seek:0", a.last());
    a.w.pos = 1_000;
    a.prev();
    assert_eq!("spotify:track:sp1", a.last());
}

#[test]
fn the_end_of_the_list_stops_with_repeat_off_and_goes_round_with_repeat_all() {
    let mut a = App::new();
    a.play(&mix(), 2, false);
    assert!(a.ended());
    assert_eq!(1, a.stops);
    a.w.rep = Repeat::All;
    a.ended();
    assert_eq!(0, a.q.index());
    a.w.rep = Repeat::One;
    let n = a.log.len();
    a.ended();
    assert_eq!(0, a.q.index(), "repeat one plays the same song again");
    assert_eq!(n + 1, a.log.len());
}

#[test]
fn another_play_turns_it_off_but_handing_a_song_over_does_not() {
    let mut a = App::new();
    a.play(&mix(), 0, false);
    a.q.dispatching = true;
    a.clear();
    a.q.dispatching = false;
    assert!(a.q.is_active(), "the queue's own play does not turn it off");
    a.next();
    assert!(a.q.is_active());
    a.clear();
    assert!(!a.q.is_active());
    assert!(!a.ended());
}

#[test]
fn a_spotify_song_ends_when_paused_at_the_end_after_playing() {
    let mut a = App::new();
    a.hold_end = true;
    a.play(&mix(), 0, false);
    a.spotify("sp1", true, 0, 200_000);
    a.w.now += 1_000;
    a.spotify("sp1", true, 0, 200_000);
    assert!(
        a.ends.is_empty(),
        "nothing read in the first 1.5 s, nor before it was seen playing"
    );
    a.w.now += 1_000;
    a.spotify("sp1", false, 60_000, 200_000);
    a.spotify("sp1", true, 120_000, 200_000);
    assert!(a.ends.is_empty(), "a pause in the middle is a pause");
    a.spotify("sp1", true, 199_000, 200_000);
    assert_eq!(1, a.ends.len());
    a.over(a.ends[0]);
    assert_eq!("local:22@upl:p1/Mix", a.last());
}

#[test]
fn a_spotify_song_ends_when_it_starts_over_or_spotify_moves_on() {
    let mut a = App::new();
    a.play(&mix(), 0, false);
    a.w.now += 2_000;
    a.spotify("sp1", false, 10_000, 200_000);
    a.spotify("sp1", false, 198_000, 200_000);
    a.spotify("sp1", false, 300, 200_000);
    assert_eq!(1, a.q.index(), "started over by itself = the end");

    a.play(&mix(), 2, false);
    a.w.now += 2_000;
    a.spotify("sp3", false, 10_000, 180_000);
    a.spotify("other", false, 1_000, 150_000);
    // (12-13: at the end of the list its last song's own autoplay goes on; the old queue stopped here)
    assert_eq!(0, a.stops);
    assert!(!a.q.is_active(), "Spotify's autoplay moved on = the queue is over");
}

#[test]
fn with_repeat_one_spotifys_own_loop_is_left_alone() {
    let mut a = App::new();
    a.w.rep = Repeat::One;
    a.play(&mix(), 0, false);
    a.w.now += 2_000;
    let n = a.log.len();
    for (paused, pos) in [(false, 10_000), (false, 198_000), (false, 300), (true, 0)] {
        a.spotify("sp1", paused, pos, 200_000);
    }
    assert_eq!(n, a.log.len());
}

#[test]
fn a_file_gone_is_played_from_spotify_and_signed_out_from_the_phone() {
    let mut a = App::new();
    a.w.gone.insert("22".into());
    a.w.spotify_same = Some(sp2());
    a.play(&mix(), 1, false);
    assert_eq!("spotify:track:sp2", a.last());
    // (no ISRC on either: a name match, said as one; roadmap P3)
    assert_eq!(Some(&Note::FromSpotify { named: true }), a.said.last());
    assert!(a.q.playing("spotify:sp2"), "the player is on the stand-in");

    a.w.spotify_same = None;
    a.jump(1);
    assert_eq!(Some(&Note::NotFound), a.said.last());

    a.w.signed_in = false;
    a.w.local_same = Some(Entry {
        id: "99".into(),
        ..l2()
    });
    a.jump(0);
    assert_eq!("local:99@upl:p1/Mix", a.last());
    assert_eq!(Some(&Note::FromPhone { named: true }), a.said.last());
    a.w.local_same = None;
    a.jump(2);
    assert_eq!(Some(&Note::LoginNeeded), a.said.last());
}

#[test]
fn shuffle_keeps_this_song_first_and_off_goes_back_to_the_list_order() {
    let mut a = App::new();
    let big = many(20);
    let order: Vec<_> = big.tracks.iter().map(|e| e.id.clone()).collect();
    a.play(&big, 4, true);
    assert_eq!("t5", a.ids()[0]);
    assert_eq!(0, a.q.index());
    assert_eq!(order.iter().collect::<HashSet<_>>(), a.ids().iter().collect());
    assert_ne!(order, a.ids());
    a.next();
    let cur = a.now_on();
    a.set_shuffle(false);
    assert_eq!(order, a.ids());
    assert_eq!(cur, a.now_on());
}

#[test]
fn the_player_state_shows_the_playlist_and_the_songs_after() {
    let mut a = App::new();
    a.play(&mix(), 0, false);
    let on = |e: &Entry| State {
        track: track(e),
        ..State::default()
    };
    let s = on(&s1());
    let mut o = s.clone();
    a.q.overlay(&mut o);
    assert_eq!(PlaceKind::Playlist, o.context.kind);
    assert_eq!("Mix", o.context.name);
    assert_eq!(Some("upl:p1"), o.context.uri.as_deref());
    assert_eq!(3, o.context.count);
    let after: Vec<_> = o.up_next.iter().map(|t| t.id.as_str()).collect();
    assert_eq!(after, ["local:22", "spotify:sp3"]);
    let mut other = on(&s3());
    a.q.overlay(&mut other);
    assert_eq!(on(&s3()), other, "not on the queue's song yet: unchanged");
    a.clear();
    let mut o = s.clone();
    a.q.overlay(&mut o);
    assert_eq!(s, o);
    let mut none = State::default();
    a.q.overlay(&mut none);
    assert!(none.track.is_none());
}

// ---- 2.5.0 P0: handing over between sources (roadmap 10 P0)

#[test]
fn spotify_then_a_file_then_spotify_hand_over_at_each_end() {
    let mut a = App::new();
    a.play(&mix(), 0, false);
    a.w.now += 2_000;
    a.spotify("sp1", false, 10_000, 200_000);
    // (2.10.5: the song played on to its end by the clock before the player said paused at 0)
    a.w.now += 190_000;
    a.spotify("sp1", true, 0, 200_000);
    assert_eq!("local:22@upl:p1/Mix", a.last());
    // Spotify's last word on the song before, while the file plays, is left alone
    a.spotify("sp1", true, 0, 200_000);
    assert_eq!(1, a.q.index());
    assert!(a.ended());
    assert_eq!("spotify:track:sp3", a.last());
    // the song before, still reported once Spotify starts this one, is not this song's end
    a.w.now += 2_000;
    a.spotify("sp1", true, 0, 200_000);
    assert_eq!(2, a.q.index());
    assert_eq!(3, a.log.len());
}

/// 2.10.5 (user 12-14 "가끔 하나는 유튜브 폴백되면서 둘이 동시에 뜸", "폴드6는 안넘어감"; self tests 23:19: the Tab, the S20 and
/// the Fold each started the playlist's next song, a YouTube Music one): a pause at 0 in the middle of the song is another
/// device taking the account's playback, not its end; the next song does not start here.
#[test]
fn a_pause_at_zero_mid_song_is_another_device_taking_it_not_the_end() {
    let mut a = App::new();
    a.play(&mix(), 0, false);
    a.w.now += 2_000;
    a.spotify("sp1", false, 30_000, 200_000);
    a.w.now += 20_000;
    a.spotify("sp1", true, 0, 200_000);
    assert_eq!(0, a.q.index());
    assert_eq!(a.log, ["spotify:track:sp1"]);
    // paused by the user at 120 s, a long while ago: the clock does not run on while paused
    a.spotify("sp1", false, 120_000, 200_000);
    a.spotify("sp1", true, 120_000, 200_000);
    a.w.now += 600_000;
    a.spotify("sp1", true, 0, 200_000);
    assert_eq!(0, a.q.index());
}

/// 2.10.5: a shared playlist handed over from another Siren starts its Spotify song at the place it was at, in the play
/// itself.
#[test]
fn a_handed_over_spotify_song_starts_at_its_place() {
    let mut a = App::new();
    a.play_from(&mix(), 2, false, 42_000);
    assert_eq!(a.log, ["spotify:track:sp3@42000"]);
    // started at 42 s and played on to its end: the pause at 0 is its end (the list's last song: it stops)
    a.w.now += 2_000;
    a.spotify("sp3", false, 43_000, 180_000);
    a.w.now += 140_000;
    a.spotify("sp3", true, 0, 180_000);
    assert_eq!(1, a.stops);
    a.jump(2);
    assert_eq!("spotify:track:sp3", a.last(), "played again later: from its beginning");
}

#[test]
fn an_end_seen_before_the_user_skipped_does_not_skip_again() {
    let mut a = App::new();
    a.hold_end = true;
    a.play(&mix(), 0, false);
    a.w.now += 2_000;
    a.spotify("sp1", false, 10_000, 200_000);
    a.spotify("sp1", true, 199_500, 200_000);
    assert_eq!(1, a.ends.len());
    a.next();
    a.over(a.ends[0]);
    assert_eq!(1, a.q.index());
    assert_eq!("local:22@upl:p1/Mix", a.last());
}

#[test]
fn spotifys_late_answer_for_a_gone_file_is_dropped_after_a_jump() {
    let mut a = App::new();
    a.w.gone.insert("22".into());
    a.held = Some(Vec::new());
    a.w.spotify_same = Some(sp2());
    a.play(&mix(), 1, false);
    a.jump(2);
    for answer in a.held.take().unwrap() {
        a.found(answer);
    }
    assert_eq!("spotify:track:sp3", a.last());
    assert!(!a.log.iter().any(|l| l == "spotify:track:sp2"));
    assert!(a.said.is_empty());
    assert!(a.q.playing("spotify:sp3"));
}

#[test]
fn prev_at_the_first_song_goes_to_the_last() {
    let mut a = App::new();
    a.play(&mix(), 0, false);
    a.w.pos = 0;
    a.prev();
    assert_eq!(2, a.q.index());
    assert_eq!("spotify:track:sp3", a.last());
}

#[test]
fn next_and_prev_follow_the_shuffled_order_and_its_end_stops() {
    let mut a = App::new();
    a.play(&many(6), 2, true);
    let order: Vec<_> = a.q.queue().map(|e| e.uri.clone()).collect();
    a.next();
    a.next();
    assert_eq!(order[..3], a.log);
    a.prev();
    assert_eq!(order[1], a.last());
    a.jump(order.len() as i32 - 1);
    assert!(a.ended());
    assert_eq!(1, a.stops, "repeat off: the shuffled list's end stops");
}

/// P0 bug B (roadmap 10 P0): with a song listed twice, shuffle off went back to its first place.
#[test]
fn shuffle_off_keeps_the_second_place_of_a_song_listed_twice() {
    let mut a = App::new();
    a.play(&playlist("p2", "Twice", vec![s1(), l2(), s3(), s1()]), 3, true);
    a.set_shuffle(false);
    assert_eq!(3, a.q.index());
    assert!(a.ended());
    assert_eq!(
        1, a.stops,
        "the list ends there (repeat off), it does not go on from the first place"
    );
}

#[test]
fn shuffle_on_and_off_again_keeps_the_same_place() {
    let mut a = App::new();
    a.play(&playlist("p2", "Twice", vec![s1(), l2(), s1(), s3()]), 2, false);
    a.set_shuffle(true);
    assert_eq!(0, a.q.index());
    a.set_shuffle(false);
    assert_eq!(2, a.q.index());
    a.next();
    assert_eq!("spotify:track:sp3", a.last());
}

#[test]
fn shuffle_off_after_moving_on_finds_that_songs_own_place() {
    let mut a = App::new();
    a.play(&playlist("p2", "Twice", vec![s1(), l2(), s3(), s1()]), 0, true);
    // move to the other s1 in the shuffled order
    let other = (1..4).find(|i| a.ids()[*i] == "sp1").unwrap();
    a.jump(other as i32);
    a.set_shuffle(false);
    assert_eq!(3, a.q.index());
}

// ---- roadmap P3: how sure a stand-in is

#[test]
fn a_stand_in_with_the_same_isrc_is_said_as_the_same_song() {
    let mut a = App::new();
    let with = |isrc: &str, e: Entry| Entry { isrc: isrc.into(), ..e };
    a.w.gone.insert("22".into());
    a.w.spotify_same = Some(with("kra401234567", sp2()));
    let songs = vec![s1(), with("KRA401234567", l2()), s3()];
    a.play(&playlist("p1", "Mix", songs), 1, false);
    assert_eq!("spotify:track:sp2", a.last());
    assert_eq!(Some(&Note::FromSpotify { named: false }), a.said.last());

    a.w.signed_in = false;
    let id = "99".into();
    a.w.local_same = Some(Entry {
        id,
        ..with("USX9P1234567", l2())
    });
    a.jump(0);
    assert_eq!(
        Some(&Note::FromPhone { named: true }),
        a.said.last(),
        "another ISRC: a name match"
    );
}

#[test]
fn a_name_only_stand_in_plays_only_after_yes_and_a_late_answer_is_dropped() {
    let mut a = App::new();
    a.hold_ask = true;
    a.w.gone.insert("22".into());
    a.w.spotify_same = Some(sp2());
    a.play(&mix(), 1, false);
    assert_eq!(1, a.asked);
    assert!(
        !a.log.iter().any(|l| l == "spotify:track:sp2"),
        "nothing plays before the answer"
    );
    a.answer(true);
    assert_eq!("spotify:track:sp2", a.last());
    assert_eq!(Some(&Note::FromSpotify { named: true }), a.said.last());

    let n = a.log.len();
    a.jump(1);
    a.answer(false);
    assert_eq!(n, a.log.len(), "no: nothing plays");

    a.jump(1);
    a.jump(2);
    assert_eq!("spotify:track:sp3", a.last());
    a.answer(true);
    assert_eq!("spotify:track:sp3", a.last(), "a yes after moving on does nothing");

    a.w.signed_in = false;
    a.w.local_same = Some(Entry {
        isrc: "x1".into(),
        ..entry("local", "77", "content://media/77", "One", "A")
    });
    let asked = a.asked;
    a.jump(0);
    assert_eq!(asked, a.asked, "the same ISRC is not asked");
    assert_eq!("local:77@upl:p1/Mix", a.last());
}

fn saved(uris: &[&str], slots: &[usize], index: usize, shuffle: bool) -> Saved {
    Saved {
        playlist: "p1".into(),
        uris: uris.iter().map(|u| (*u).to_owned()).collect(),
        slots: slots.to_vec(),
        index,
        shuffle,
    }
}

#[test]
fn the_kept_queue_reads_back_and_bad_text_is_nothing() {
    let a = saved(
        &["spotify:track:a", "content://media/2", "spotify:track:a"],
        &[2, 0, 1],
        1,
        true,
    );
    assert_eq!(Some(&a), Saved::decode(&a.encode()).as_ref());
    assert_eq!(None, Saved::decode(""));
    assert_eq!(None, Saved::decode("2\np1\n0\n0\n0\nspotify:track:a"));
    assert_eq!(
        None,
        Saved::decode("1\np1\n0\n3\n0\nspotify:track:a"),
        "an index past the queue"
    );
    assert_eq!(
        None,
        Saved::decode("1\np1\n0\n0\n4\nspotify:track:a"),
        "a place past the list"
    );
}

#[test]
fn the_queue_is_kept_at_every_song_and_forgotten_when_it_stops() {
    let mut a = App::new();
    a.play(&mix(), 1, false);
    let uris = ["spotify:track:sp1", "content://media/22", "spotify:track:sp3"];
    assert_eq!(Some(saved(&uris, &[0, 1, 2], 1, false)), a.kept);
    a.next();
    assert_eq!(2, a.kept.as_ref().unwrap().index);
    a.set_shuffle(true);
    assert!(a.kept.as_ref().unwrap().shuffle);
    a.clear();
    assert_eq!(None, a.kept);
}

#[test]
fn after_a_restart_the_same_order_comes_back_and_plays_only_on_play() {
    let mut a = App::new();
    a.w.seed.set(11);
    let mut big = many(12);
    big.tracks.push(Arc::new(l2()));
    a.play(&big, 3, true);
    a.next();
    a.next();
    let order: Vec<_> = a.q.queue().map(|e| e.uri.clone()).collect();
    let kept = Saved::decode(&a.kept.unwrap().encode()).unwrap();

    let mut b = App::new();
    b.w.seed.set(99);
    assert!(b.restore(&kept, &big, None));
    assert!(b.q.is_active());
    assert_eq!(order, b.q.queue().map(|e| e.uri.clone()).collect::<Vec<_>>());
    assert_eq!(2, b.q.index());
    assert!(b.q.shuffled());
    assert!(b.log.is_empty(), "nothing plays at start");
    assert_eq!(b.shown, [order[2].clone()]);
    assert!(b.q.waiting());
    assert!(b.resume());
    assert_eq!(b.log, [order[2].clone()]);
    assert!(!b.resume(), "once only");
    b.set_shuffle(false);
    let list: Vec<_> = big.tracks.iter().map(|e| e.id.clone()).collect();
    assert_eq!(list, b.ids());
}

#[test]
fn a_file_the_phone_brought_back_goes_on_in_place_and_an_edited_list_from_the_same_song() {
    let mut a = App::new();
    a.play(&mix(), 1, false);
    let kept = a.kept.unwrap();
    let mut b = App::new();
    assert!(b.restore(&kept, &mix(), Some("local:22")));
    assert!(!b.q.waiting(), "the phone's player has the song: ▶ is its own");
    assert!(!b.resume());
    assert!(b.shown.is_empty());
    assert!(b.q.playing("local:22"));

    let mut c = App::new();
    let edited = vec![on_spotify("new", "New", "N"), s1(), l2(), s3()];
    assert!(c.restore(&kept, &playlist("p1", "Mix", edited), None));
    assert_eq!(2, c.q.index());
    assert_eq!("22", c.now_on());

    let mut d = App::new();
    let without = playlist("p1", "Mix", vec![s1(), s3()]);
    assert!(!d.restore(&kept, &without, None), "the song is gone from the list");
    assert!(!d.q.is_active());
    let other = Playlist {
        id: "p2".into(),
        ..mix()
    };
    assert!(!d.restore(&kept, &other, None), "another playlist");
}

/// 2.5.2 review R3: the queue brought back after a restart waits for ▶; another song playing (a Connect device's state, a
/// play from outside the router) or another song shown puts it away, so ⏸ / ▶ never starts it on the phone.
#[test]
fn a_waiting_queue_is_put_away_when_another_song_plays_and_play_then_does_not_start_it() {
    let mut a = App::new();
    a.play(&mix(), 0, false);
    let kept = a.kept.unwrap();
    let mut b = App::new();
    assert!(b.restore(&kept, &mix(), None));
    b.follow("spotify:sp1", false);
    assert!(
        b.q.waiting() && b.q.is_active(),
        "its own song shown paused: still waits"
    );
    b.follow("spotify:x", true);
    assert!(!b.q.is_active(), "another song plays: put away");
    assert!(!b.q.waiting());
    assert!(!b.resume(), "▶ / ⏸ is that song's");
    assert!(b.log.is_empty());
    assert_eq!(None, b.kept, "forgotten for the next start");

    let mut c = App::new();
    assert!(c.restore(&kept, &mix(), Some("spotify:x")));
    c.follow("spotify:x", false);
    assert!(
        c.q.waiting(),
        "the paused song it came back over: ▶ still plays the queue"
    );
    c.follow("spotify:y", false);
    assert!(
        !c.q.is_active(),
        "another song shown paused (a Connect device's): put away"
    );
    assert!(!c.resume());
    assert!(c.log.is_empty());
}

/// The file `n` of another of the user's devices, as the queue handed over from there has it.
fn lent(n: i32) -> Entry {
    let id = format!("net.link.tab.{n}");
    entry("local", &id, &format!("net:link.tab.{n}"), &format!("Lent {n}"), "A")
}

/// Plays `songs` from the first; the tablet whose files the lent ones are is away.
fn without_the_tablet(songs: Vec<Entry>) -> App {
    let mut a = App::new();
    a.w.gone = songs
        .iter()
        .filter(|e| e.id.contains("link"))
        .map(|e| e.id.clone())
        .collect();
    a.play(&playlist("p1", "Mix", songs), 0, false);
    a
}

#[test]
fn files_of_a_device_that_is_away_are_passed_over_and_said_once() {
    let mut a = without_the_tablet(vec![s1(), lent(1), lent(2), s3(), lent(3), l2()]);
    assert_eq!(a.ids().len(), 6, "they keep their places");
    a.next();
    assert_eq!((a.last(), a.q.index()), ("spotify:track:sp3", 3));
    assert_eq!(a.passed, ["net.link.tab.1"]);
    assert!(a.ended());
    assert_eq!((a.last(), a.q.index()), ("local:22@upl:p1/Mix", 5));
    assert_eq!(a.passed, ["net.link.tab.1", "net.link.tab.3"]);
    a.prev();
    assert_eq!((a.last(), a.q.index()), ("spotify:track:sp3", 3), "back over them too");
    assert!(a.said.is_empty(), "{:?}", a.said);

    // it is back: each plays in its turn
    a.w.gone.clear();
    a.prev();
    assert_eq!((a.last(), a.q.index()), ("local:net.link.tab.2@upl:p1/Mix", 2));
}

#[test]
fn with_only_such_songs_left_the_queue_stays_on_the_one_that_ended() {
    let mut a = without_the_tablet(vec![s1(), s3(), lent(1), lent(2)]);
    a.next();
    let plays = a.log.len();
    assert!(a.ended());
    assert_eq!((a.stops, a.q.index(), a.log.len()), (1, 1, plays));
    assert!(a.q.playing("spotify:sp3"));
    assert_eq!(a.kept.as_ref().unwrap().index, 1);
    // ⏭ goes round, as at the end of every list
    a.next();
    assert_eq!((a.last(), a.q.index(), a.stops), ("spotify:track:sp1", 0, 1));
    a.w.rep = Repeat::All;
    a.next();
    assert!(a.ended());
    assert_eq!((a.last(), a.q.index(), a.stops), ("spotify:track:sp1", 0, 1));
    // the tablet is there again
    a.next();
    a.w.gone.clear();
    assert!(a.ended());
    assert_eq!(a.now_on(), "net.link.tab.1");
}

#[test]
fn a_list_of_nothing_but_such_songs_comes_to_an_end() {
    let mut a = without_the_tablet((0..3_000).map(lent).collect());
    a.w.gone.remove("net.link.tab.0");
    a.jump(0);
    a.w.rep = Repeat::All;
    a.w.gone.insert("net.link.tab.0".into());
    a.searched.clear();
    a.passed.clear();
    a.next();
    assert_eq!((a.q.index(), a.passed.len(), a.stops), (0, 1, 0));
    assert!(a.q.playing("local:net.link.tab.0"), "the one that played plays on");
    assert_eq!(a.searched.len(), 5, "Spotify is not asked about them all");
}

#[test]
fn one_that_another_source_has_plays_from_there_and_one_picked_is_not_passed_over() {
    let mut a = without_the_tablet(vec![s1(), lent(1), l2()]);
    a.jump(1);
    assert_eq!((a.said.last(), a.q.index()), (Some(&Note::NotFound), 1));
    assert_eq!(a.passed, ["net.link.tab.1"], "whose it is, is said");
    a.passed.clear();
    a.jump(0);
    a.w.spotify_same = Some(sp2());
    a.next();
    assert_eq!((a.last(), a.q.index()), ("spotify:track:sp2", 1));
    assert!(a.passed.is_empty());
}

#[test]
fn the_song_may_end_while_the_next_is_looked_for() {
    let mut a = without_the_tablet(vec![s1(), lent(1), lent(2)]);
    a.held = Some(Vec::new());
    a.next();
    assert!(a.q.is_passing());
    assert!(a.ended(), "the queue has it in hand");
    assert_eq!((a.stops, a.q.index()), (0, 1), "and waits for the answer");
    while let Some(answer) = a.held.as_mut().unwrap().pop() {
        a.found(answer);
    }
    assert_eq!((a.stops, a.q.index(), a.passed.len()), (1, 0, 1));
    assert!(!a.q.is_passing());
}

#[test]
fn a_song_found_elsewhere_later_takes_the_place_of_the_one_that_can_not_be_had() {
    let mut a = without_the_tablet(vec![l2(), lent(1), lent(2), lent(1)]);
    a.w.gone.remove("net.link.tab.2");
    let found = Arc::new(entry("ytm", "abcdefghijk", "ytm:abcdefghijk", "Lent 1", "A"));
    let all = ["local:22", "local:net.link.tab.1", "local:net.link.tab.2"].map(|id| (id.into(), found.clone()));
    let d = a.q.replace(&all, &a.w);
    a.act(d);
    assert_eq!(
        a.ids(),
        ["22", "abcdefghijk", "net.link.tab.2", "abcdefghijk"],
        "only what can't be had"
    );
    assert_eq!(a.after.last().unwrap(), &a.ids()[1..], "its player has them too");
    assert_eq!(a.whole.as_ref().unwrap().songs.len(), 4, "kept for the next start");
    let d = a.q.replace(&all, &a.w);
    assert!(d.is_empty(), "once");
    a.next();
    assert_eq!(a.last(), "ytm:abcdefghijk@upl:p1");
}

/// (user 01-02, a cover by another singer in the place of a file) What YouTube Music finds by a title plays unasked, so a
/// file is not looked for there, one picked no more than one reached; a Spotify song still is.
#[test]
fn a_file_is_never_replaced_by_what_youtube_music_finds() {
    let mut a = without_the_tablet(vec![l2(), lent(1), s1()]);
    a.w.looks = Some(vec![Source::Ytm, Source::Spotify]);
    a.w.gone.insert("22".into());
    let p = playlist("p1", "Mix", vec![l2(), lent(1), s1()]);
    a.log.clear();
    for i in [0, 1] {
        a.play(&p, i, false);
    }
    assert!(a.log.iter().all(|l| !l.ends_with("on ytm")), "{:?}", a.log);
    assert_eq!(
        a.searched[a.searched.len() - 2..],
        ["22", "net.link.tab.1"],
        "the other sources as before"
    );
    a.w.signed_in = false;
    a.play(&p, 2, false);
    assert_eq!(a.last(), "look for sp1 on ytm");
}
