//! 폴백 모드 inside a Spotify list (ListFallbackTest before the move, the same expected answers). The list is the playlist
//! of the user's recordings (12-12 and 12-13, "JOJO's Bizarre Adventure"): SPIN, 死ぬか生きるか, Dance with STEEL BALL RUN,
//! Theme of Stone Ocean, il vento d'oro, BLOODY STREAM, Heaven's falling down, STONE OCEAN, Distant Dreamer.

use siren_play::list::*;
use siren_play::state::{Place, PlaceKind};
use siren_play::{nameless, stand_in_place};
use std::cell::{Cell, RefCell};
use std::collections::HashMap;

const DUR: i64 = 200_000;
const CTX: &str = "spotify:playlist:jojo";
const TITLES: [&str; 9] = [
    "SPIN",
    "死ぬか生きるか",
    "Dance with STEEL BALL RUN",
    "Theme of Stone Ocean",
    "il vento d'oro",
    "BLOODY STREAM",
    "Heaven's falling down",
    "STONE OCEAN",
    "Distant Dreamer",
];

fn uri(i: usize) -> String {
    format!("spotify:track:jojo{i}")
}

fn uris(from: usize) -> Vec<String> {
    (from..TITLES.len()).map(uri).collect()
}

fn in_place(index: i32, dir: i32) -> Option<Act> {
    let parked = false;
    Some(Act::StandIn { index, dir, parked })
}

/// ... and Spotify, on another song by itself, lets go.
fn parked(index: i32, dir: i32) -> Option<Act> {
    let parked = true;
    Some(Act::StandIn { index, dir, parked })
}

fn spotify(index: i32, dir: i32) -> Option<Act> {
    Some(Act::Spotify { index, dir })
}

#[derive(Default)]
struct World {
    now: Cell<i64>,
    /// The songs the list says can't play.
    marked: Vec<usize>,
    /// The list says so of every song, in so many words.
    listed: bool,
    found: RefCell<HashMap<String, bool>>,
    noted: RefCell<Vec<String>>,
    said: RefCell<Vec<String>>,
    asks: Cell<i32>,
}

impl Songs for World {
    fn now(&self) -> i64 {
        self.now.get()
    }
    fn named(&self, u: &str) -> Option<Named> {
        let i = (0..TITLES.len()).find(|i| uri(*i) == u)?;
        Some(Named {
            title: TITLES[i].into(),
            artist: format!("Artist {i}"),
            playable: !self.marked.contains(&i),
            listed: self.listed,
        })
    }
    fn known(&self, u: &str) -> Option<bool> {
        self.found.borrow().get(u).copied()
    }
    fn noted(&self, u: &str) {
        self.noted.borrow_mut().push(u.into());
    }
    fn say(&self, what: String) {
        self.said.borrow_mut().push(what);
    }
    fn check(&self) {
        self.asks.set(self.asks.get() + 1);
    }
}

#[derive(Default)]
struct List {
    w: World,
    l: ListFallback,
}

impl List {
    /// il vento d'oro and BLOODY STREAM as the user's playlist has them: marked unplayable by Spotify's own list.
    fn marked() -> Self {
        let w = World {
            marked: vec![4, 5],
            ..World::default()
        };
        Self { w, ..Self::default() }
    }

    /// User 12-14 "스포티파이 재생되는걸 갑자기 넘겨버림" (screenshot: LOOM, every song of it on Spotify here; rows 2 to 9
    /// marked and Nice to Meet You playing from YouTube Music): the list says every song but the 5th plays.
    fn listed() -> Self {
        let w = World {
            marked: vec![4],
            listed: true,
            ..World::default()
        };
        Self { w, ..Self::default() }
    }

    fn wait(&self, ms: i64) {
        self.w.now.set(self.w.now.get() + ms);
    }
    fn asked(&mut self, index: i32) {
        self.asked_on(index, 0);
    }
    fn asked_on(&mut self, index: i32, dir: i32) {
        self.l.asked(Some(CTX.into()), uris(0), index, dir, true, &self.w);
    }
    fn moved(&mut self, d: i32) {
        self.l.moved(d, &self.w);
    }
    fn heard(i: usize, heard_ms: i64) -> Heard {
        Heard {
            uri: uri(i),
            title: TITLES[i].into(),
            artist: format!("Artist {i}"),
            playing: true,
            pos_ms: heard_ms,
            dur_ms: DUR,
            heard_ms,
            context: Some(CTX.into()),
            up_next: uris(i + 1),
            ..Heard::default()
        }
    }
    /// Spotify names the `i`-th song on this phone.
    fn on(&mut self, i: usize) -> Option<Act> {
        self.on_at(i, 0)
    }
    fn on_at(&mut self, i: usize, heard: i64) -> Option<Act> {
        self.l.spotify(&Self::heard(i, heard), &self.w)
    }
    fn paused_on(&mut self, i: usize, heard: i64) -> Option<Act> {
        let playing = false;
        let h = Heard {
            playing,
            ..Self::heard(i, heard)
        };
        self.l.spotify(&h, &self.w)
    }
    fn shuffled_on(&mut self, i: usize) -> Option<Act> {
        let shuffle = true;
        let h = Heard {
            shuffle,
            ..Self::heard(i, 0)
        };
        self.l.spotify(&h, &self.w)
    }
    /// The `i`-th song plays on Spotify for a while.
    fn plays(&mut self, i: usize) {
        assert_eq!(None, self.on(i));
        self.wait(2000);
        assert_eq!(None, self.on_at(i, 2000));
        self.wait(28_000);
        assert_eq!(None, self.on_at(i, 30_000));
    }
    fn refused(&mut self) -> Option<Act> {
        self.l.refused(false, &self.w)
    }
    fn from(&self, index: i32, dir: i32) -> Option<Act> {
        self.l.from(index, dir, false, false, &self.w)
    }
    fn cant(&self, i: usize) -> bool {
        self.l.cant(&uri(i), &self.w)
    }
    fn step(&self, d: i32) -> Option<Act> {
        self.l.step(d, false, &self.w)
    }
    fn ahead(&self, from: i32) -> Vec<String> {
        self.l.ahead(from, 2, &self.w)
    }
    fn found(&self, i: usize, there: bool) {
        self.w.found.borrow_mut().insert(uri(i), there);
    }
    fn noted(&self) -> Vec<String> {
        self.w.noted.borrow().clone()
    }
}

/// User 12-13 "풀백 안하고 스킵됨" (recording 09:48): Theme of Stone Ocean played, ⏭, and Spotify showed Heaven's falling
/// down at once: il vento d'oro and BLOODY STREAM were never shown, and neither went to YouTube Music.
#[test]
fn a_skip_that_lands_past_songs_plays_the_first_of_them_from_youtube_music_and_goes_on_in_order() {
    let mut l = List::default();
    l.asked(3);
    l.plays(3);
    l.moved(1);
    l.wait(600);
    assert_eq!(parked(4, 1), l.on(6));
    l.l.standing_in(4);
    assert_eq!(4, l.l.stand_in());
    // (its end, or ⏭: BLOODY STREAM was passed over too, so it stands in without asking Spotify again)
    assert_eq!(in_place(5, 1), l.from(4, 1));
    l.l.standing_in(5);
    // (then the list is Spotify's again, from the song it had gone to)
    assert_eq!(spotify(6, 1), l.from(5, 1));
    assert!(l.cant(4) && l.cant(5));
    assert!(!l.cant(6));
}

/// The same at a song's own end: the next song is passed over and the one after it starts.
#[test]
fn a_songs_end_that_lands_past_the_next_song_plays_it_from_youtube_music() {
    let mut l = List::default();
    l.asked(3);
    l.plays(3);
    l.wait(DUR - 32_000);
    assert_eq!(None, l.on_at(3, DUR - 2000));
    l.wait(2500);
    assert_eq!(parked(4, 1), l.on(6));
}

/// The recording's second half: ⏮ from Heaven's falling down landed on Theme of Stone Ocean.
#[test]
fn a_skip_back_that_lands_past_songs_plays_the_one_before_and_goes_on_backwards() {
    let mut l = List::default();
    l.asked(6);
    assert_eq!(None, l.on(6));
    l.wait(2000);
    assert_eq!(None, l.on_at(6, 2000));
    l.moved(-1);
    l.wait(600);
    assert_eq!(parked(5, -1), l.on(3), "BLOODY STREAM, the song before");
    l.l.standing_in(5);
    assert_eq!(
        in_place(4, -1),
        l.from(5, -1),
        "⏮ again: il vento d'oro, known not to play"
    );
    assert_eq!(
        spotify(6, 1),
        l.from(5, 1),
        "⏭ instead: Heaven's falling down on Spotify"
    );
    l.l.standing_in(4);
    assert_eq!(spotify(3, -1), l.from(4, -1));
}

/// User 12-13 "곡 누르면 정식곡 안나오고 다른거 나옴" (recording 09:50: BLOODY STREAM tapped, "JoJo Sonochino Kioku" played):
/// the tapped song is the one that stands in, never a later one; when YouTube Music has it neither, nothing else plays in
/// its place.
#[test]
fn a_tapped_song_spotify_refuses_is_the_one_looked_up_and_nothing_else_plays_in_its_place() {
    let mut l = List::default();
    l.asked(2);
    l.plays(2);
    l.asked(5);
    l.wait(800);
    assert_eq!(in_place(5, 0), l.refused());
    assert_eq!(None, l.refused(), "one problem, one stand-in");
    let act = l.l.not_found(5, 0, false, false, false, &l.w);
    assert_eq!(None, act, "not on YouTube Music either: things stay as they are");
    // (found: its end goes on with the list's next song, on Spotify)
    l.l.standing_in(5);
    assert_eq!(spotify(6, 1), l.from(5, 1));
}

/// Spotify may also start another song of the list instead of the tapped one, without a word.
#[test]
fn a_tapped_song_spotify_answers_with_another_song_stands_in() {
    let mut l = List::default();
    l.asked(2);
    l.plays(2);
    l.asked(4);
    l.wait(300);
    assert_eq!(
        None,
        l.on_at(2, 30_000),
        "the song before the tap still shows: nothing yet"
    );
    l.wait(700);
    assert_eq!(parked(4, 0), l.on(6));
    assert!(l.cant(5), "the one between was passed over too");
    // (on neither: the list goes on as Spotify itself did, through the other passed-over song)
    assert_eq!(in_place(5, 1), l.l.not_found(4, 0, true, false, false, &l.w));
}

/// A late problem of a play whose song already plays starts nothing (b97).
#[test]
fn a_problem_after_the_asked_song_plays_is_not_a_refusal() {
    let mut l = List::default();
    l.asked(3);
    l.plays(3);
    assert_eq!(None, l.refused());
    // (nor one that comes long after the ask)
    l.asked(5);
    l.wait(ASK_MS + 1);
    assert_eq!(None, l.refused());
}

/// User 12-13 "플리에서 풀백곡 누르면 다음재생이 플리가 아님": the list and its place stay; the songs after the stand-in are the
/// playlist's own.
#[test]
fn while_a_stand_in_plays_the_list_is_still_the_playlist() {
    let mut l = List::default();
    l.asked(5);
    l.refused();
    l.l.standing_in(5);
    assert_eq!(Some(CTX), l.l.context());
    assert_eq!(uris(6), l.l.after(5, UP_NEXT_MAX));
    // (a row of 이어서 재생 tapped: that song, from Spotify)
    assert_eq!(spotify(7, 1), l.l.at(7, 1, false, &l.w));
    // (the list's end: over with repeat off, back to its first song with repeat all)
    assert_eq!(None, l.from(8, 1));
    assert_eq!(spotify(0, 1), l.l.from(8, 1, true, false, &l.w));
    assert_eq!(None, l.l.from(0, -1, true, false, &l.w), "⏮ at the first song");
}

/// User 12-12 "넘기기 했을때 폴백이 안되고 걍 건너뛰어버림" (recording: ⏭ from SPIN onto 死ぬか生きるか; Spotify showed it at 0:00
/// for ~3 s and passed over it by itself): that song stands in, and only that one.
#[test]
fn a_song_spotify_shows_and_leaves_without_playing_stands_in() {
    let mut l = List::default();
    l.asked(0);
    l.plays(0);
    l.moved(1);
    l.wait(500);
    assert_eq!(None, l.on(1));
    l.wait(1000);
    assert_eq!(None, l.on(1));
    l.wait(2000);
    assert_eq!(parked(1, 1), l.on(2));
    l.l.standing_in(1);
    assert_eq!(
        spotify(2, 1),
        l.from(1, 1),
        "the song Spotify went on to is asked of Spotify after it"
    );
}

#[test]
fn the_users_own_skips_and_songs_that_played_are_left_alone() {
    let mut l = List::default();
    l.asked(1);
    assert_eq!(None, l.on(1));
    // ⏭ twice, quickly: both changes are the user's, each onto the next song
    for i in [2, 3] {
        l.moved(1);
        l.wait(300);
        assert_eq!(None, l.on(i));
    }
    // a song that played goes on to the next at its end
    l.wait(1000);
    assert_eq!(None, l.on_at(3, 1500));
    l.wait(DUR);
    assert_eq!(None, l.on_at(3, DUR - 500));
    l.wait(1000);
    assert_eq!(None, l.on(4));
    // paused at its start: never a stand-in, however long
    let mut p = List::default();
    p.asked(1);
    assert_eq!(None, p.paused_on(1, 0));
    p.wait(60_000);
    assert_eq!(None, p.paused_on(1, 0));
    p.wait(1000);
    assert_eq!(None, p.on(2));
}

/// A jump the app did not make (another device's remote, the Spotify app) is not a song passed over.
#[test]
fn a_jump_from_outside_is_not_a_passed_over_song() {
    let mut l = List::default();
    l.asked(2);
    l.plays(2);
    l.wait(5000);
    assert_eq!(None, l.on(7));
    // (a ⏭ long ago does not make a later jump its own)
    l.plays(7);
    l.moved(1);
    l.wait(MOVE_MS + 1);
    assert_eq!(None, l.on(3));
}

#[test]
fn a_song_stuck_at_its_start_while_playing_stands_in() {
    let mut l = List::default();
    l.asked(1);
    assert_eq!(None, l.on(1));
    l.wait(STALL_MS - 1);
    assert_eq!(None, l.on(1));
    l.wait(1);
    assert_eq!(parked(1, 1), l.on(1));
    l.wait(5000);
    assert_eq!(None, l.on(1), "once");
}

/// 2.11.1, user 12-15 "strobo의 괴꽃을 넘겨줄때 풀백 넘어가려던거" (self test of the Tab S10+): the song handed over played
/// (Spotify's answers: 1.4 s, then 11.8 s), but the page's reports for it stopped at "playing 0.8s", then "0.1s". Before a
/// song is taken for stuck, the player is asked where it is; its answer keeps the song on Spotify.
#[test]
fn a_song_whose_reports_stop_in_its_first_second_is_asked_where_it_is_and_plays_on() {
    let mut l = List::default();
    l.l.asked(None, vec![uri(1)], 0, 0, true, &l.w);
    assert_eq!(None, l.on_at(1, 800));
    l.wait(CHECK_MS - 1);
    assert_eq!(None, l.on_at(1, 800));
    assert_eq!(0, l.w.asks.get(), "not asked in its first seconds");
    l.wait(1);
    assert_eq!(None, l.on_at(1, 800));
    assert_eq!(1, l.w.asks.get());
    l.wait(1000);
    assert_eq!(None, l.on_at(1, 800));
    assert_eq!(1, l.w.asks.get(), "every 2 s, not every state");
    l.wait(1000);
    assert_eq!(None, l.on_at(1, 800));
    assert_eq!(2, l.w.asks.get());
    // (the page's answer: it is 5 s in)
    assert_eq!(None, l.on_at(1, 5_100));
    l.wait(STALL_MS);
    assert_eq!(None, l.on_at(1, 5_100), "heard: never stuck");
    assert_eq!(2, l.w.asks.get());
    assert!(!l.cant(1));
}

/// A song that is really stuck is still stood in for at 8 s, the player asked on the way.
#[test]
fn a_song_still_at_its_start_after_the_player_was_asked_stands_in() {
    let mut l = List::default();
    l.asked(1);
    assert_eq!(None, l.on(1));
    while l.w.now.get() < STALL_MS - 1000 {
        l.wait(1000);
        assert_eq!(None, l.on(1));
    }
    assert_eq!(3, l.w.asks.get(), "asked at 3, 5 and 7 s");
    l.wait(1000);
    assert_eq!(parked(1, 1), l.on(1));
    assert_eq!(3, l.w.asks.get());
    assert!(l.cant(1));
}

/// With shuffle on the order is Spotify's own: only what the order does not need is read.
#[test]
fn with_shuffle_on_only_the_tapped_song_and_a_song_left_unplayed_are_read() {
    let mut l = List::default();
    l.asked(3);
    l.plays(3);
    l.moved(1);
    l.wait(500);
    assert_eq!(None, l.shuffled_on(7));
    l.asked(5);
    l.wait(800);
    assert_eq!(parked(5, 0), l.shuffled_on(1));
}

/// Spotify plays a song under another id where it has two of it: the same song by its name, no stand-in.
#[test]
fn the_same_song_under_another_id_is_the_song_asked_for() {
    let mut l = List::default();
    let relinked = |ms: i64| Heard {
        uri: "spotify:track:relinked".into(),
        up_next: Vec::new(),
        ..List::heard(5, ms)
    };
    l.asked(5);
    l.wait(800);
    assert_eq!(None, l.l.spotify(&relinked(0), &l.w));
    l.wait(2000);
    assert_eq!(None, l.l.spotify(&relinked(2000), &l.w));
    // (and the list goes on from its place)
    l.wait(DUR - 4000);
    l.l.spotify(&relinked(DUR - 1000), &l.w);
    l.wait(1500);
    assert_eq!(parked(6, 1), l.on(8), "the next song passed over is still seen");
}

/// A list the app did not start (Spotify's own, another app's): the song left unplayed, then Spotify's own next songs.
#[test]
fn a_song_of_no_known_list_stands_in_with_spotifys_own_next_songs_after_it() {
    let mut l = List::default();
    l.plays(0);
    l.moved(1);
    l.wait(500);
    assert_eq!(None, l.on(1));
    l.wait(3000);
    assert_eq!(parked(0, 1), l.on(2));
    assert_eq!(Some(CTX), l.l.context());
    assert_eq!(uris(1), l.l.uris());
    l.l.standing_in(0);
    assert_eq!(spotify(1, 1), l.from(0, 1));
}

/// The list's own play button with shuffle on: Spotify starts with any song, and none was passed over.
#[test]
fn a_shuffled_list_started_with_no_song_named_starts_anywhere() {
    let mut l = List::default();
    l.l.asked(Some(CTX.into()), uris(0), 0, 0, false, &l.w);
    l.wait(700);
    assert_eq!(None, l.shuffled_on(6));
    // (a named song is the first one played even with shuffle on)
    l.asked(4);
    l.wait(700);
    assert_eq!(parked(4, 0), l.shuffled_on(2));
}

/// After a stand-in the list is Spotify's again: the song Spotify was left on, paused, shows first. That is not its answer
/// to the ask; the song it then starts is.
#[test]
fn the_song_spotify_was_left_on_is_not_its_answer_to_the_next_ask() {
    let mut l = List::default();
    l.asked(2);
    l.plays(2);
    l.asked(4);
    l.wait(500);
    assert_eq!(in_place(4, 0), l.refused());
    l.l.standing_in(4);
    l.wait(200_000);
    assert_eq!(spotify(5, 1), l.from(4, 1));
    l.asked_on(5, 1);
    l.wait(150);
    assert_eq!(None, l.paused_on(2, 30_000), "the old song, paused where it was left");
    l.wait(600);
    assert_eq!(
        parked(5, 1),
        l.on(6),
        "then Spotify starts the one after the song asked: that one stands in"
    );
    // (and when it starts the song asked, nothing is done)
    l.l.standing_in(5);
    l.asked_on(6, 1);
    l.wait(150);
    assert_eq!(None, l.paused_on(2, 30_000));
    l.wait(600);
    assert_eq!(None, l.on(6));
    l.wait(2000);
    assert_eq!(None, l.on_at(6, 2000));
}

/// Two songs in a row that Spotify has not here (the user's playlist: il vento d'oro, BLOODY STREAM) are two songs: the one
/// after them is asked of Spotify as ever.
#[test]
fn two_songs_refused_in_a_row_say_nothing_of_the_next() {
    let mut l = List::default();
    l.asked(4);
    assert_eq!(in_place(4, 0), l.refused());
    l.l.standing_in(4);
    assert_eq!(spotify(5, 1), l.from(4, 1));
    l.asked_on(5, 1);
    assert_eq!(in_place(5, 1), l.refused());
    assert!(!l.l.down(&l.w));
    l.l.standing_in(5);
    assert_eq!(spotify(6, 1), l.from(5, 1));
    // (and both are remembered: ⏮ from the second goes to the first without asking Spotify)
    assert_eq!(in_place(4, -1), l.from(5, -1));
}

/// A refusal that is not the song's (the request limit, no Premium, no player): no more asks for a while; a song that plays
/// ends that.
#[test]
fn a_refusal_of_everything_and_spotify_is_not_asked_for_a_while() {
    let mut l = List::default();
    l.asked(0);
    assert_eq!(in_place(0, 0), l.l.refused(true, &l.w));
    assert!(l.l.down(&l.w));
    l.l.standing_in(0);
    assert_eq!(in_place(1, 1), l.from(0, 1));
    // (it was not about the song)
    assert!(!l.cant(0));
    l.wait(DOWN_MS + 1);
    assert!(!l.l.down(&l.w));
    assert_eq!(spotify(1, 1), l.from(0, 1));
    // (a song that plays on Spotify ends it at once)
    l.asked_on(1, 1);
    assert_eq!(in_place(1, 1), l.l.refused(true, &l.w));
    assert!(l.l.down(&l.w));
    l.asked(2);
    l.plays(2);
    assert!(!l.l.down(&l.w));
    // an account that can't play through Spotify: always
    assert_eq!(in_place(3, 1), l.l.from(2, 1, false, true, &l.w));
}

/// Spotify on another device, or another source playing: nothing is read from the song changes there.
#[test]
fn another_device_or_another_source_is_not_watched() {
    let mut l = List::default();
    l.asked(1);
    assert_eq!(None, l.on(1));
    l.l.away();
    l.wait(60_000);
    assert_eq!(None, l.on(3));
    l.l.clear();
    assert!(l.l.uris().is_empty());
    assert_eq!(None, l.l.from(0, 1, true, false, &l.w));
}

// ---- 2.8.2 (b105): songs the list itself says can't play, looked up ahead ----

/// User 12-13 "넘겨놓고 찾는건 어색하잖아" (recording 12:39: ⏭ from Theme of Stone Ocean, Spotify went on to STONE OCEAN and
/// played it while il vento d'oro was looked for). A song the list says can't play is never asked of Spotify: ⏭ onto it is
/// its stand-in at once, and Spotify is not told to move.
#[test]
fn a_skip_onto_a_song_the_list_says_cant_play_is_its_stand_in_without_asking_spotify() {
    let mut l = List::marked();
    assert!(l.cant(4) && l.cant(5));
    assert!(!l.cant(3));
    l.asked(3);
    l.plays(3);
    assert_eq!(parked(4, 1), l.step(1));
    // (a song Spotify plays: it moves by itself)
    l.asked(2);
    l.plays(2);
    assert_eq!(None, l.step(1));
    l.asked(3);
    l.plays(3);
    assert_eq!(
        None,
        l.l.step(1, true, &l.w),
        "shuffle: the next song is Spotify's to pick"
    );
    // (⏮ from Heaven's falling down: BLOODY STREAM)
    l.asked(6);
    l.plays(6);
    assert_eq!(parked(5, -1), l.step(-1));
    // (tapped: its stand-in, and the list's own play goes to YouTube Music for it)
    assert_eq!(in_place(4, 0), l.l.at(4, 0, false, &l.w));
}

/// The same recording's second half: both were on YouTube Music neither, and STONE OCEAN was started again from 0.
#[test]
fn songs_known_to_be_on_neither_are_passed_as_spotify_passes_them() {
    let mut l = List::marked();
    l.found(4, false);
    l.asked(3);
    l.plays(3);
    assert_eq!(parked(5, 1), l.step(1), "il vento d'oro is on neither: BLOODY STREAM");
    l.found(5, false);
    assert_eq!(None, l.step(1), "both on neither: Spotify moves by itself");
    // (and when Spotify lands past them, nothing is looked for and its song plays on)
    l.moved(1);
    l.wait(600);
    assert_eq!(None, l.on(6));
    // (after a stand-in, the list goes on past a song on neither)
    l.found(4, true);
    l.l.standing_in(4);
    assert_eq!(spotify(6, 1), l.from(4, 1));
}

/// A song found ahead of its turn takes over as the song before it ends: Spotify never goes on to a song further on.
#[test]
fn a_song_found_ahead_takes_over_as_the_song_before_it_ends() {
    let mut l = List::marked();
    l.asked(3);
    l.plays(3);
    assert_eq!(
        vec![uri(4), uri(5)],
        l.ahead(3),
        "looked up while the song before plays"
    );
    l.found(4, true);
    assert_eq!(vec![uri(5)], l.ahead(3));
    assert!(l.ahead(0).is_empty());
    l.wait(DUR - 40_000);
    assert_eq!(None, l.on_at(3, DUR - 10_000), "not yet");
    l.wait(9000);
    assert_eq!(parked(4, 1), l.on_at(3, DUR - 1000));
    assert_eq!(None, l.on_at(3, DUR - 500), "said once");
}

/// Not looked up yet at the song's end: Spotify goes on by itself, and the song it passed is found then, as before.
#[test]
fn a_song_not_looked_up_yet_is_found_when_spotify_passes_it() {
    let mut l = List::marked();
    l.asked(3);
    l.plays(3);
    l.wait(DUR - 31_000);
    assert_eq!(None, l.on_at(3, DUR - 1000));
    l.wait(1500);
    assert_eq!(parked(4, 1), l.on(6));
    // (the songs Spotify passed over are told, for the lists' rows: "재생 불가" or YouTube Music's logo)
    assert_eq!(vec![uri(4), uri(5)], l.noted());
}

/// User b106 "풀백에서 재생목록 이름 안뜨는 문제": Spotify's player gives the place it plays from without its name, so a stand-in
/// that starts before the name was asked plays from a place known by its address alone. That place's name still has to be
/// asked (it was only asked when the place was not known at all).
#[test]
fn a_place_known_without_its_name_still_has_its_name_asked() {
    let place = |kind, name: &str, uri: &str| Place {
        kind,
        name: name.into(),
        uri: Some(uri.into()),
        ..Place::none()
    };
    let bare = place(PlaceKind::Playlist, "", CTX);
    let named = place(PlaceKind::Playlist, "JOJO", CTX);
    let other = place(PlaceKind::Album, "Other", "spotify:album:x");
    let p = stand_in_place(Some(CTX), 9, &[bare.clone(), other.clone()]);
    assert_eq!(bare, p);
    assert!(nameless(&p));
    // (a named one, wherever the player has it, is the place)
    let p = stand_in_place(Some(CTX), 9, &[bare, named.clone()]);
    assert_eq!("JOJO", p.name);
    assert!(!nameless(&p));
    // (not known at all: made from the address, its name asked)
    let p = stand_in_place(Some(CTX), 9, &[other]);
    assert_eq!((PlaceKind::Playlist, Some(CTX), 9), (p.kind, p.uri.as_deref(), p.count));
    assert!(nameless(&p));
    assert_eq!(PlaceKind::Album, stand_in_place(Some("spotify:album:a"), 3, &[]).kind);
    // (songs played by themselves: no place, nothing to ask)
    let p = stand_in_place(None, 4, &[named]);
    assert_eq!(PlaceKind::None, p.kind);
    assert!(!nameless(&p));
}

// ---- 2.10.2: songs the list says Spotify plays are not passed over by the order alone ----

#[test]
fn spotify_landing_far_on_playable_songs_takes_nothing_to_youtube_music() {
    let mut l = List::listed();
    // (⏭ from the 2nd song and Spotify shows the 9th: a song added by hand, Spotify's own shuffle, a stray state)
    l.asked(1);
    l.plays(1);
    l.moved(1);
    l.wait(600);
    assert_eq!(None, l.on(8));
    // (the 3rd song's end and Spotify goes on to the 8th, past the 5th, which the list says can't play, among others that do)
    l.asked(2);
    l.plays(2);
    assert_eq!(None, l.on_at(2, DUR - 2000));
    l.wait(3000);
    assert_eq!(None, l.on(7));
    // (a tapped song and Spotify starts another one)
    for (tapped, starts) in [(1, 8), (6, 2)] {
        l.asked(tapped);
        l.wait(800);
        assert_eq!(None, l.on(starts));
    }
    // (a song shown "playing" and left at once by Spotify)
    l.plays(2);
    assert_eq!(None, l.on(3));
    l.wait(500);
    assert_eq!(None, l.on(6));
    assert!(l.noted().is_empty(), "nothing is marked: {:?}", l.noted());
    let cant: Vec<_> = (0..9).filter(|i| l.cant(*i)).collect();
    assert_eq!(vec![4], cant, "only the song its list says can't play");
    let said = l.w.said.borrow();
    assert!(said.iter().any(|s| s.contains("left alone")), "why is said: {said:?}");
}

/// What 2.8.1 was for still holds: Spotify jumping over a song its list says can't play, and a playable song stuck at its
/// start.
#[test]
fn a_song_the_list_says_cant_play_or_that_sticks_is_still_stood_in_for() {
    let mut l = List::listed();
    l.asked(3);
    l.plays(3);
    l.moved(1);
    l.wait(600);
    assert_eq!(parked(4, 1), l.on(5));
    assert_eq!(vec![uri(4)], l.noted());
    // (a playable song "playing" at its start for 8 s: Spotify can't play it here after all)
    l.asked(6);
    assert_eq!(None, l.on(6));
    l.wait(STALL_MS);
    assert_eq!(parked(6, 1), l.on(6));
    assert!(l.cant(6));
}
