//! 폴백 모드 inside a Spotify list. The list Spotify was asked to play is kept here with its order. A song of it that
//! Spotify can't play on this phone plays from YouTube Music, that one song only ([Act::StandIn]); the songs after it
//! are the list's own, and the list goes on with Spotify from the next song ([Act::Spotify]). Which song Spotify could
//! not play is read from the order:
//! - the song asked for did not start and another one of the list did;
//! - after ⏭, ⏮ or a song's end, Spotify landed further than the next song: the ones between were passed over;
//! - a song Spotify showed and left by itself without ever playing it, or that stays at its start "playing";
//! - Spotify refused the play just asked ([ListFallback::refused]).
//!
//! Pure: the app plays what this says.

use siren_match::names::same_song;
use std::collections::HashSet;
use std::sync::Arc;

/// A song at its start this long while "playing" can't be played here.
pub const STALL_MS: i64 = 8_000;
/// Not heard past its first second this long while "playing": the player is asked where it is ([Songs::check]).
pub const CHECK_MS: i64 = 3_000;
/// ... and again this often until [STALL_MS].
pub const CHECK_EVERY_MS: i64 = 2_000;
/// Played: the player itself reported this much of it.
pub const PLAYED_MS: i64 = 1_000;
/// A song this close to its end hands over to the next song's stand-in.
pub const HANDOVER_MS: i64 = 1_500;
/// A song left within this much of its end ended by itself.
pub const END_MS: i64 = 8_000;
/// A song change this soon after ⏭ ⏮ is that skip's.
pub const MOVE_MS: i64 = 6_000;
/// A play asked this long ago is no longer waited for.
pub const ASK_MS: i64 = 20_000;
/// After a refusal that was not about the song, Spotify is not asked again for this long.
pub const DOWN_MS: i64 = 10 * 60_000;
pub const UP_NEXT_MAX: usize = 50;

const LONG_AGO: i64 = i64::MIN / 2;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Act {
    /// The list's `index`-th song from YouTube Music; `dir`: how the list was moving (1 on, -1 back, 0 a tapped song);
    /// `parked`: Spotify went on to another song by itself (or sits on this one, stuck) and is to let go at once.
    StandIn { index: i32, dir: i32, parked: bool },
    /// Spotify plays the list from its `index`-th song.
    Spotify { index: i32, dir: i32 },
}

/// What a list said of one of its songs.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Named {
    pub title: String,
    pub artist: String,
    /// False: the list itself says Spotify can't play this song for this account.
    pub playable: bool,
    /// The list said `playable` in so many words.
    pub listed: bool,
}

/// What is known of the songs, and who is told of what is found out.
pub trait Songs {
    fn now(&self) -> i64;
    fn named(&self, uri: &str) -> Option<Named>;
    /// What an earlier YouTube Music lookup of a song came to: true found (it can start at once), false not there, none
    /// not looked up yet. A song known not to be on YouTube Music either is passed as Spotify passes it, and one known
    /// to be there takes over from the song before it as that one ends ([ListFallback::spotify], [ListFallback::ahead]).
    fn known(&self, uri: &str) -> Option<bool>;
    /// A song Spotify was found not to play on this phone: its rows in the lists say so from then on.
    fn noted(&self, uri: &str);
    /// 폴백 모드 is on: whatever Spotify can't play is looked for on YouTube Music. Off, only a file of this device takes a
    /// song's place, and Spotify is asked for every other.
    fn falls_back(&self) -> bool {
        true
    }
    /// Why a song was taken for one Spotify can't play here, or why a jump was not (the self test's stand-in log).
    fn say(&self, what: String);
    /// Asks the player itself where its song is now (the page's own state, not its last report): the page's reports can
    /// stop at "playing 0.1s" while the song plays on.
    fn check(&self);
}

/// Spotify's song on this phone's own player, on every state and about once a second.
#[derive(Clone, Debug, Default)]
pub struct Heard {
    pub uri: String,
    pub title: String,
    pub artist: String,
    pub playing: bool,
    /// Where the bar says the song is.
    pub pos_ms: i64,
    pub dur_ms: i64,
    /// The furthest place the player itself reported for it (the bar's clock runs on while a song is stuck).
    pub heard_ms: i64,
    pub shuffle: bool,
    pub repeat_one: bool,
    /// Where Spotify says it plays from, for a song of no list kept here.
    pub context: Option<String>,
    /// ... and its next songs' uris.
    pub up_next: Vec<String>,
}

/// The list Spotify was asked to play on this device.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct SpotifyList {
    /// The playlist or album it is, or another place of Spotify's.
    pub context: Option<String>,
    pub uris: Arc<Vec<String>>,
    /// Where its song stands in it, as far as that is known.
    pub at: Option<usize>,
}

#[derive(Debug, Clone)]
pub struct ListFallback {
    context: Option<String>,
    uris: Arc<Vec<String>>,
    stand_in: i32,
    /// Songs Spotify passed over or could not start on this phone (kept while the app runs).
    passed: HashSet<String>,
    /// Songs whose play Spotify refused.
    refused: HashSet<String>,
    down_at: i64,
    pending: i32,
    pending_at: i64,
    pending_dir: i32,
    pending_exact: bool,
    /// The song the player showed when the last play was asked.
    before: Option<String>,
    cur: String,
    cur_at: i32,
    cur_pos: i64,
    cur_dur: i64,
    cur_played: bool,
    cur_playing: bool,
    since: i64,
    stalled: bool,
    checked_at: i64,
    checks: i32,
    dir: i32,
    dir_at: i64,
    handed: bool,
}

impl Default for ListFallback {
    fn default() -> Self {
        Self {
            context: None,
            uris: Arc::default(),
            stand_in: -1,
            passed: HashSet::new(),
            refused: HashSet::new(),
            down_at: LONG_AGO,
            pending: -1,
            pending_at: 0,
            pending_dir: 0,
            pending_exact: true,
            before: None,
            cur: String::new(),
            cur_at: -1,
            cur_pos: 0,
            cur_dur: 0,
            cur_played: false,
            cur_playing: false,
            since: 0,
            stalled: false,
            checked_at: LONG_AGO,
            checks: 0,
            dir: 0,
            dir_at: 0,
            handed: false,
        }
    }
}

impl ListFallback {
    /// The playlist or album the list is, when it is one.
    pub fn context(&self) -> Option<&str> {
        self.context.as_deref()
    }

    pub fn uris(&self) -> &[String] {
        &self.uris
    }

    /// The list as it is, for who can't ask the brain. `was`: as it was seen before.
    pub(crate) fn seen(&self, was: &SpotifyList) -> Option<SpotifyList> {
        let of = |at: i32| usize::try_from(at).ok();
        let at = of(self.cur_at).or(of(self.pending));
        let is_so = Arc::ptr_eq(&self.uris, &was.uris) && at == was.at && self.context == was.context;
        (!is_so).then(|| SpotifyList {
            context: self.context.clone(),
            uris: self.uris.clone(),
            at,
        })
    }

    /// The place in the list of the song YouTube Music plays in Spotify's place now; -1: none.
    pub fn stand_in(&self) -> i32 {
        self.stand_in
    }

    /// The place of Spotify's song now in the list, or -1.
    pub fn spotify_at(&self) -> i32 {
        self.cur_at
    }

    fn uri(&self, i: i32) -> Option<&str> {
        usize::try_from(i)
            .ok()
            .and_then(|i| self.uris.get(i))
            .map(String::as_str)
    }

    fn has(&self, i: i32) -> bool {
        self.uri(i).is_some()
    }

    fn pass(&mut self, uri: &str, songs: &dyn Songs) {
        self.passed.insert(uri.into());
        songs.noted(uri);
    }

    fn pass_at(&mut self, i: i32, songs: &dyn Songs) {
        if let Some(uri) = self.uri(i).map(str::to_owned) {
            self.pass(&uri, songs);
        }
    }

    /// Spotify refused a play a moment ago for a reason that is not the song's: nothing plays there now (the request
    /// limit, no Premium, no device).
    pub fn down(&self, songs: &dyn Songs) -> bool {
        songs.falls_back() && songs.now() - self.down_at <= DOWN_MS
    }

    /// Spotify does not play [uri] here: it passed over it or refused it before, or the list itself says so.
    pub fn cant(&self, uri: &str, songs: &dyn Songs) -> bool {
        self.passed.contains(uri) || self.refused.contains(uri) || songs.named(uri).is_some_and(|n| !n.playable)
    }

    fn cant_at(&self, i: i32, songs: &dyn Songs) -> bool {
        self.uri(i).is_some_and(|u| self.cant(u, songs))
    }

    fn known_at(&self, i: i32, songs: &dyn Songs) -> Option<bool> {
        self.uri(i).and_then(|u| songs.known(u))
    }

    /// The [from]-th to [until]-th songs (either way, [until] left out), one of them listed as playing ([plays]).
    fn any_plays(&self, from: i32, until: i32, songs: &dyn Songs) -> bool {
        let of = |i: i32| self.uri(i).is_some_and(|u| plays(u, songs));
        if from <= until {
            (from..until).any(of)
        } else {
            (until + 1..=from).any(of)
        }
    }

    /// The songs after the [from]-th that Spotify can't play here and that were not looked up yet, the next [max] in a
    /// row: looked up while the song before them plays, so that their turn starts at once.
    pub fn ahead(&self, from: i32, max: usize, songs: &dyn Songs) -> Vec<String> {
        let mut out = Vec::new();
        let mut i = from + 1;
        while self.cant_at(i, songs) && out.len() < max {
            if self.known_at(i, songs).is_none() {
                out.extend(self.uri(i).map(str::to_owned));
            }
            i += 1;
        }
        out
    }

    /// ⏭ (1) or ⏮ (-1) while Spotify plays the list's [spotify_at]-th song: when the song that way is one Spotify can't
    /// play here, its stand-in (Spotify is not asked to move, so it does not go on to a song further on and play that
    /// first); the ones known not to be on YouTube Music either are passed. None: Spotify moves by itself.
    pub fn step(&self, d: i32, shuffle: bool, songs: &dyn Songs) -> Option<Act> {
        if d == 0 || shuffle || !self.has(self.cur_at) {
            return None;
        }
        let mut i = self.cur_at + d;
        while self.cant_at(i, songs) && self.known_at(i, songs) == Some(false) {
            i += d;
        }
        self.cant_at(i, songs).then_some(Act::StandIn {
            index: i,
            dir: d,
            parked: true,
        })
    }

    /// Spotify is asked to play [uris] from the [index]-th ([context]: the playlist or album, when it is one). [dir] 0:
    /// the user's own tap; 1 / -1: the list going on after a stand-in. [exact] false: no song was named (the list's own
    /// play button), so with shuffle on Spotify starts with any song of it.
    pub fn asked(
        &mut self,
        context: Option<String>,
        uris: Vec<String>,
        index: i32,
        dir: i32,
        exact: bool,
        songs: &dyn Songs,
    ) {
        self.context = context;
        self.uris = Arc::new(uris);
        self.stand_in = -1;
        self.pending = if self.has(index) { index } else { -1 };
        self.pending_at = songs.now();
        self.pending_dir = dir;
        self.pending_exact = exact;
        self.before = None;
        self.dir = 0;
    }

    /// The song the player shows as a song is asked for ([asked]): still shown, it is not Spotify's answer, unless it is
    /// that very song.
    pub fn shown_before(&mut self, uri: Option<String>) {
        self.before = uri.filter(|u| self.pending_exact && self.uri(self.pending) != Some(u));
    }

    /// ⏭ (1) or ⏮ (-1) sent to Spotify: the next song change is the user's, in that direction.
    pub fn moved(&mut self, d: i32, songs: &dyn Songs) {
        self.dir = d;
        self.dir_at = songs.now();
    }

    /// Another play took the player (a phone's song, a YouTube Music list, a shared playlist): nothing is followed.
    pub fn clear(&mut self) {
        self.context = None;
        self.uris = Arc::default();
        self.stand_in = -1;
        self.pending = -1;
        self.dir = 0;
        self.away();
    }

    /// Spotify does not play on this phone's own player now (another device, another source): its song is not watched.
    pub fn away(&mut self) {
        self.cur.clear();
        self.cur_at = -1;
        self.cur_played = false;
        self.cur_playing = false;
        self.stalled = false;
    }

    /// The app's queue, which gave the list, was changed after its [on]-th song: [uris] is what is left of it. False: it is
    /// no list of that queue's.
    pub fn goes_on_as(&mut self, uris: Vec<String>, on: usize) -> bool {
        let same = uris.get(..=on).is_some_and(|u| self.uris.get(..=on) == Some(u));
        if same {
            self.uris = Arc::new(uris);
        }
        same
    }

    /// The stand-in for the [index]-th song plays now.
    pub fn standing_in(&mut self, index: i32) {
        self.stand_in = index;
        self.pending = -1;
        self.away();
    }

    /// Spotify's song now: the song to play from YouTube Music instead, or none.
    pub fn spotify(&mut self, h: &Heard, songs: &dyn Songs) -> Option<Act> {
        if h.uri.is_empty() {
            return None;
        }
        if h.uri == self.cur {
            self.same(h, songs)
        } else {
            self.other(h, songs)
        }
    }

    fn same(&mut self, h: &Heard, songs: &dyn Songs) -> Option<Act> {
        let now = songs.now();
        self.cur_pos = h.pos_ms;
        if h.dur_ms > 0 {
            self.cur_dur = h.dur_ms;
        }
        if h.heard_ms >= PLAYED_MS {
            self.cur_played = true;
            self.down_at = LONG_AGO;
            // (the song asked for plays: the ask is answered)
            if self.pending >= 0 && self.cur_at == self.pending {
                self.pending = -1;
            }
        }
        if !h.playing {
            self.since = now;
            return None;
        }
        self.cur_playing = true;
        // (the song is at its end and the list's next song is one Spotify can't play here whose stand-in is found
        // already: it takes over now, before Spotify goes on to a song further on by itself)
        if self.cur_played
            && !self.handed
            && !h.shuffle
            && !h.repeat_one
            && self.cur_dur > 0
            && h.pos_ms >= self.cur_dur - HANDOVER_MS
            && self.has(self.cur_at)
        {
            let mut i = self.cur_at + 1;
            while self.cant_at(i, songs) && self.known_at(i, songs) == Some(false) {
                i += 1;
            }
            if self.cant_at(i, songs) && self.known_at(i, songs) == Some(true) {
                self.handed = true;
                return Some(Act::StandIn {
                    index: i,
                    dir: 1,
                    parked: true,
                });
            }
        }
        let waits = !self.cur_played && !self.stalled;
        let at_start = now - self.since;
        if waits && (CHECK_MS..STALL_MS).contains(&at_start) && now - self.checked_at >= CHECK_EVERY_MS {
            self.checked_at = now;
            self.checks += 1;
            songs.check();
        }
        if waits && at_start >= STALL_MS {
            self.stalled = true;
            self.pending = -1;
            songs.say(format!(
                "#{} stuck at its start {} s while playing (player asked {} times): Spotify can't play it here",
                self.cur_at,
                at_start / 1000,
                self.checks
            ));
            self.pass(&h.uri, songs);
            let at = self.place_or_adopt(self.cur_at, &h.uri, None, h);
            return self.stand_in_at(at, 1, songs);
        }
        None
    }

    fn other(&mut self, h: &Heard, songs: &dyn Songs) -> Option<Act> {
        let now = songs.now();
        let in_time = now - self.pending_at <= ASK_MS;
        // (a play was just asked and Spotify shows some other song paused: the one it had before the ask, let go when a
        // stand-in took over, or the one shown at the ask, said to play from the tap on. Not its answer yet; the song it
        // starts is.)
        if self.pending >= 0 && in_time && (!h.playing || self.before.as_ref() == Some(&h.uri)) {
            return None;
        }
        let left = std::mem::replace(&mut self.cur, h.uri.clone());
        let left_at = self.cur_at;
        let left_ended = self.cur_dur > 0 && self.cur_pos >= self.cur_dur - END_MS;
        // (a song that was to play, never did, and that the user didn't leave)
        let left_skipped = !left.is_empty() && self.cur_playing && !self.cur_played && !self.stalled;
        let p = self.pending;
        let asked = p >= 0 && in_time;
        let moved = if self.dir != 0 && now - self.dir_at <= MOVE_MS {
            self.dir
        } else {
            0
        };
        self.dir = 0;
        let at = self.locate(
            h,
            if asked {
                p
            } else {
                left_at + if moved < 0 { -1 } else { 1 }
            },
            songs,
        );
        self.cur_at = at;
        self.cur_pos = h.pos_ms;
        self.cur_dur = h.dur_ms;
        self.since = now;
        self.stalled = false;
        self.handed = false;
        self.checked_at = LONG_AGO;
        self.checks = 0;
        self.cur_played = h.heard_ms >= PLAYED_MS;
        self.cur_playing = h.playing;
        if p >= 0 {
            self.pending = -1;
            if !asked || at < 0 || at == p || (h.shuffle && !self.pending_exact) {
                return None;
            }
            // (Spotify started another song of the list than the one asked for: that one, and any it went past after it;
            // not when the list says Spotify plays one of them)
            let one_plays = if at > p {
                self.any_plays(p, at, songs)
            } else {
                self.uri(p).is_some_and(|u| plays(u, songs))
            };
            if one_plays {
                songs.say(format!(
                    "#{p} asked, Spotify played #{at}: one between plays on Spotify, left alone"
                ));
                return None;
            }
            let which = if at > p {
                format!("#{p} to #{}", at - 1)
            } else {
                format!("#{p}")
            };
            songs.say(format!(
                "#{p} asked, Spotify played #{at}: {which} taken as not on Spotify here"
            ));
            for i in p..at.max(p + 1) {
                self.pass_at(i, songs);
            }
            return if at > p {
                self.first_to_find(p, at, 1, self.pending_dir, songs)
            } else {
                self.stand_in_at(p, self.pending_dir, songs)
            };
        }
        if left_skipped && moved == 0 && !plays(&left, songs) {
            songs.say(format!(
                "#{left_at} left by Spotify without playing it: taken as not on Spotify here"
            ));
            self.pass(&left, songs);
            let at = self.place_or_adopt(left_at, &left, Some(&h.uri), h);
            return self.stand_in_at(at, 1, songs);
        }
        if h.shuffle || h.repeat_one || at < 0 || left_at < 0 {
            return None;
        }
        let d = if moved != 0 { moved } else { i32::from(left_ended) };
        if !((d > 0 && at > left_at + 1) || (d < 0 && at < left_at - 1)) {
            return None;
        }
        let why = match moved {
            0 => "at the song's end",
            1.. => "after ⏭",
            _ => "after ⏮",
        };
        if self.any_plays(left_at + d, at, songs) {
            songs.say(format!(
                "Spotify went from #{left_at} to #{at} {why}: one between plays on Spotify, left alone"
            ));
            return None;
        }
        songs.say(format!(
            "Spotify went from #{left_at} to #{at} {why}: #{} to #{} taken as not on Spotify here",
            left_at + d,
            at - d
        ));
        for i in left_at.min(at) + 1..left_at.max(at) {
            self.pass_at(i, songs);
        }
        let way = d.signum();
        self.first_to_find(left_at + way, at, way, way, songs)
    }

    fn stand_in_at(&self, index: i32, dir: i32, songs: &dyn Songs) -> Option<Act> {
        (self.has(index) && self.known_at(index, songs) != Some(false)).then_some(Act::StandIn {
            index,
            dir,
            parked: true,
        })
    }

    /// Of the songs Spotify went past, from the [from]-th to before the [until]-th going [step]: the first that is not
    /// known to be missing from YouTube Music too. None: Spotify's own song plays on, as it does without 폴백 모드.
    fn first_to_find(&self, from: i32, until: i32, step: i32, dir: i32, songs: &dyn Songs) -> Option<Act> {
        let mut i = from;
        while i != until && self.has(i) {
            if self.known_at(i, songs) != Some(false) {
                return Some(Act::StandIn {
                    index: i,
                    dir,
                    parked: true,
                });
            }
            i += step;
        }
        None
    }

    /// The place of [uri] in the list; for a song of no list kept here (Spotify plays something the app did not start,
    /// or past the part of a long playlist its page had read), the list becomes that song, then [then] (the song Spotify
    /// went on to) and Spotify's own next songs.
    fn place_or_adopt(&mut self, at: i32, uri: &str, then: Option<&str>, h: &Heard) -> i32 {
        if self.uri(at) == Some(uri) {
            return at;
        }
        self.context = h
            .context
            .clone()
            .filter(|c| c.contains(":playlist:") || c.contains(":album:"));
        let mut seen = HashSet::new();
        let all = std::iter::once(uri)
            .chain(then)
            .chain(h.up_next.iter().map(String::as_str));
        self.uris = Arc::new(all.filter(|u| seen.insert(*u)).map(str::to_owned).collect());
        self.cur_at = i32::from(then.is_some());
        0
    }

    /// Where the song is in the list: by its uri, else by its name (Spotify plays a song under another id where it has
    /// two); nearest [prefer].
    fn locate(&self, h: &Heard, prefer: i32, songs: &dyn Songs) -> i32 {
        let places = |of: &dyn Fn(&str) -> bool| -> Vec<i32> {
            (0..)
                .zip(self.uris.iter())
                .filter(|(_, u)| of(u))
                .map(|(i, _)| i)
                .collect()
        };
        let mut hits = places(&|u| u == h.uri);
        if hits.is_empty() && !h.title.is_empty() {
            hits = places(&|u| {
                songs
                    .named(u)
                    .is_some_and(|n| same_song(&n.title, &n.artist, &h.title, &h.artist))
            });
        }
        hits.into_iter().min_by_key(|i| (i - prefer).abs()).unwrap_or(-1)
    }

    /// The song just asked of Spotify, which has not been seen yet.
    pub fn waiting(&self) -> Option<i32> {
        (self.pending >= 0).then_some(self.pending)
    }

    /// Spotify could not start the play just asked ([asked], within [ASK_MS]): the song asked for, to play from YouTube
    /// Music; none when no ask waits (a late problem of a play that went fine). [wholesale]: the reason is not this
    /// song's (the request limit, no Premium, no device), so the songs after it are not asked of Spotify for [DOWN_MS]
    /// either. A refusal of one song says nothing of the next.
    pub fn refused(&mut self, wholesale: bool, songs: &dyn Songs) -> Option<Act> {
        let p = self.pending;
        if p < 0 || songs.now() - self.pending_at > ASK_MS {
            return None;
        }
        self.pending = -1;
        if wholesale {
            self.down_at = songs.now();
        } else if let Some(uri) = self.uri(p).map(str::to_owned) {
            songs.noted(&uri);
            self.refused.insert(uri);
        }
        Some(Act::StandIn {
            index: p,
            dir: self.pending_dir,
            parked: false,
        })
    }

    /// Where the list goes from its [index]-th song: [dir] 1 (⏭, the song's end) or -1 (⏮); [repeat_all]: the end wraps;
    /// [always]: nothing plays on Spotify (an account that can't play through it). None: the list is over.
    pub fn from(&self, index: i32, dir: i32, repeat_all: bool, always: bool, songs: &dyn Songs) -> Option<Act> {
        if dir == 0 || self.uris.is_empty() {
            return None;
        }
        let mut i = index + dir;
        // (a song on neither Spotify nor YouTube Music is passed without being asked for again)
        while self.has(i)
            && (always || self.down(songs) || self.cant_at(i, songs))
            && self.known_at(i, songs) == Some(false)
        {
            i += dir;
        }
        if i >= self.uris.len() as i32 {
            if !repeat_all {
                return None;
            }
            i = 0;
        }
        self.at(i, dir, always, songs)
    }

    /// A stand-in's song is on YouTube Music neither: where the list goes. On in the way it was moving; a tapped song
    /// (dir 0) leaves things as they are, unless Spotify had already gone on to another song by itself, which then plays.
    pub fn not_found(
        &self,
        index: i32,
        dir: i32,
        parked: bool,
        repeat_all: bool,
        always: bool,
        songs: &dyn Songs,
    ) -> Option<Act> {
        self.from(
            index,
            if dir != 0 { dir } else { i32::from(parked) },
            repeat_all,
            always,
            songs,
        )
    }

    /// The list's [index]-th song: from Spotify, or from YouTube Music when Spotify is known not to play it here.
    pub fn at(&self, index: i32, dir: i32, always: bool, songs: &dyn Songs) -> Option<Act> {
        if !self.has(index) {
            None
        } else if always || self.down(songs) || self.cant_at(index, songs) {
            Some(Act::StandIn {
                index,
                dir,
                parked: false,
            })
        } else {
            Some(Act::Spotify { index, dir })
        }
    }

    /// The songs after the [index]-th, for 이어서 재생 while its stand-in plays.
    pub fn after(&self, index: i32, max: usize) -> Vec<String> {
        self.uris
            .iter()
            .skip((index + 1).max(0) as usize)
            .take(max)
            .cloned()
            .collect()
    }
}

/// The list says in so many words that Spotify plays [uri] for this account. Spotify landing somewhere else than the
/// order says (a song added by hand, its own shuffle, a late or stray state) is then no sign that it passed over the
/// songs between; only the song's own stall or Spotify's refusal says it can't.
fn plays(uri: &str, songs: &dyn Songs) -> bool {
    songs.named(uri).is_some_and(|n| n.listed && n.playable)
}
