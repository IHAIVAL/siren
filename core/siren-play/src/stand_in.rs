//! 폴백 모드 inside the Spotify list playing: what [`crate::list::ListFallback`] says, done. Which of its songs another
//! source plays in Spotify's place (YouTube Music, a file of this device; [`crate::resolve`]) is looked up, said, shown and
//! started here.

use crate::Brain;
use crate::host::Said;
use crate::known::{Found, ListSong, YtmRow, cant_play, wholesale};
use crate::list::{Act, Heard, UP_NEXT_MAX};
use crate::resolve::{Source, others};
use crate::song::PhoneSong;
use crate::spotify::{Problem, REMOTE_GONE, STARTING, TRANSFER_FAILED};
use crate::state::{Place, PlaceKind, Playback, Repeat, State, Track, TrackId};
use std::collections::VecDeque;
use std::sync::Arc;

const TRACK: &str = "spotify:track:";
/// ⏮ past this goes back to the song's start only.
pub(crate) const BACK_TO_START_MS: i64 = 3000;
/// How many songs that are on neither may be passed in a row.
const PASS_MAX: i32 = 12;
/// So many songs in a row are looked up before their turn.
const AHEAD_MAX: usize = 2;

/// The song of the list being looked up, and how it came to be.
#[derive(Clone)]
struct Asked {
    index: i32,
    dir: i32,
    parked: bool,
    /// What was known of it before this lookup.
    already: Option<bool>,
    passes: i32,
    /// Where it is still to be looked for.
    left: VecDeque<Source>,
    /// YouTube Music's answer, said when no other source has it either.
    said: Option<Said>,
}

#[derive(Clone, Default)]
pub(crate) struct StandIn {
    /// A stand-in is being looked up and its song is shown in the player meanwhile: what was shown before it, to put back.
    looking_back: Option<State>,
    looking: bool,
    /// One stand-in at a time: a newer one, or another play, makes an older lookup's answer stale. 0: none.
    ticket: u64,
    asked: Option<Asked>,
    /// While a stand-in plays: its id, where the list plays from and the list's songs after it.
    id: Option<TrackId>,
    place: Option<Place>,
    after: Arc<Vec<Track>>,
    /// Where Spotify last said it plays from, on this phone.
    spotify_place: Option<Place>,
    seen: Option<TrackId>,
    /// The list followed is a song of the shared playlist playing, handed to Spotify by its queue.
    of_shared: bool,
}

impl StandIn {
    /// Nothing is asked for it, or looked up, any more.
    pub fn at_rest(self) -> Self {
        Self {
            looking_back: None,
            looking: false,
            ticket: 0,
            asked: None,
            ..self
        }
    }
}

/// Where a stand-in plays from: the place at `uri` out of the ones the player `known` (a named one first), else one made
/// from the address.
pub fn stand_in_place(uri: Option<&str>, count: i32, known: &[Place]) -> Place {
    let Some(uri) = uri else {
        return Place { count, ..Place::none() };
    };
    let mut same = known.iter().filter(|p| p.uri.as_deref() == Some(uri));
    let first = same.clone().next();
    same.find(|p| !p.name.is_empty()).or(first).cloned().unwrap_or(Place {
        kind: if uri.contains(":album:") {
            PlaceKind::Album
        } else {
            PlaceKind::Playlist
        },
        uri: Some(uri.to_owned()),
        count,
        ..Place::none()
    })
}

/// A playlist or album whose name is not known yet.
pub fn nameless(p: &Place) -> bool {
    p.uri.is_some() && p.name.is_empty()
}

/// A Spotify play problem that 폴백 모드 answers: not a moment's wait, not another device that is gone.
pub fn answers(code: i32) -> bool {
    ![STARTING, REMOTE_GONE, TRANSFER_FAILED].contains(&code)
}

fn uri_of(t: &Track) -> Option<String> {
    t.id.strip_prefix("spotify:").map(|id| format!("{TRACK}{id}"))
}

fn track_of(w: &ListSong) -> Track {
    Track {
        id: format!("spotify:{}", w.uri.strip_prefix(TRACK).unwrap_or(&w.uri)),
        title: w.title.clone(),
        artist: w.artist.clone(),
        album: w.album.clone(),
        duration_ms: w.duration_ms,
        art: w.art.clone(),
        liked: false,
        album_id: w.album_id.clone(),
        artist_id: String::new(),
        app_liked: false,
    }
}

fn song_of(y: YtmRow) -> PhoneSong {
    let artist = if y.artist.is_empty() { y.subtitle } else { y.artist };
    PhoneSong {
        ytm_album: y.album_id,
        ytm_artist: y.artist_id,
        ..PhoneSong::of_ytm(&y.id, y.title, artist, y.album, y.duration_ms, y.thumb)
    }
}

impl Brain {
    /// Something else may play the list's song `uri`, which Spotify can't: YouTube Music in 폴백 모드, or a file here.
    fn has_stand_in(&self, uri: &str) -> bool {
        self.book.host.fallback_on() || self.book.file_of(uri).is_some()
    }

    /// 폴백 모드 on with an account that can't play through Spotify at all: every play goes to YouTube Music.
    fn never_spotify(&self) -> bool {
        self.book.host.fallback_on() && cant_play(self.book.host.product().as_deref())
    }

    fn repeats_all(&self) -> bool {
        // (the app's queue goes round itself)
        self.store.with(|s| s.repeat) == Repeat::All && !self.mixed.is_active()
    }

    /// The list place of the stand-in playing now.
    pub(crate) fn stand_in_now(&self) -> Option<i32> {
        let at = self.list.stand_in();
        let id = self.stand_in.id.as_ref()?;
        (at >= 0 && self.store.with(|s| s.is_on(id)) && self.phone_owns()).then_some(at)
    }

    fn forget_stand_in(&mut self) {
        let s = &mut self.stand_in;
        s.ticket = 0;
        s.asked = None;
        s.id = None;
        s.place = None;
        s.after = Arc::default();
        s.looking = false;
        s.looking_back = None;
    }

    /// Another play took the player: the Spotify list is not followed any more.
    pub fn clear_stand_in(&mut self) {
        self.list.clear();
        self.forget_stand_in();
    }

    /// A Spotify list is asked for: it is kept with its order. An account that can't play through Spotify, a Spotify that
    /// just refused everything, and a tapped song it can't play go to YouTube Music at once: true.
    pub(crate) fn list_asked(&mut self, context: Option<&str>, uris: &[String], index: i32, exact: bool) -> bool {
        self.forget_stand_in();
        self.stand_in.of_shared = self.mixed.dispatching;
        self.list
            .asked(context.map(str::to_owned), uris.to_vec(), index, 0, exact, &self.book);
        self.list
            .shown_before(self.store.with(|s| s.track.as_ref().and_then(uri_of)));
        let tapped = usize::try_from(index).ok().and_then(|i| uris.get(i));
        if let Some(uri) = tapped
            && (cant_play(self.book.host.product().as_deref())
                || self.list.down(&self.book)
                || (exact && self.list.cant(uri, &self.book)))
            && self.has_stand_in(uri)
        {
            self.go(stand_in(index, 0, false), true, PASS_MAX);
            return true;
        }
        self.look_ahead(index);
        false
    }

    /// ⏭ (1) or ⏮ (-1; `always`: from any place in the song) onto a song Spotify can't play here: its stand-in at once,
    /// Spotify is not asked to move first.
    pub(crate) fn stands_in_before_move(&mut self, dir: i32, always: bool) -> bool {
        let to_start = dir < 0 && !always && self.book.place_in_song() > BACK_TO_START_MS;
        if !self.book.host.fallback_on() || !self.book.in_app() || to_start {
            return false;
        }
        let act = self.list.step(dir, self.store.with(|s| s.shuffle), &self.book);
        let stands = act.is_some();
        self.go(act, true, PASS_MAX);
        stands
    }

    /// The user moved Spotify to another song (⏮ past three seconds only goes back to the song's start, unless `always`).
    pub(crate) fn moved_spotify(&mut self, dir: i32, always: bool) {
        if dir > 0 || always || self.book.place_in_song() <= BACK_TO_START_MS {
            self.list.moved(dir, &self.book);
        }
    }

    /// ⏭ while a stand-in plays: true when the list took it (its last song with repeat off has nowhere to go).
    pub(crate) fn stand_in_next(&mut self) -> bool {
        let Some(at) = self.stand_in_now() else { return false };
        let act = self
            .list
            .from(at, 1, self.repeats_all(), self.never_spotify(), &self.book);
        self.go(act, false, PASS_MAX);
        true
    }

    pub(crate) fn stand_in_previous(&mut self, always: bool) -> bool {
        let Some(at) = self.stand_in_now() else { return false };
        if !always && self.book.place_in_song() > BACK_TO_START_MS {
            return false;
        }
        let act = self
            .list
            .from(at, -1, self.repeats_all(), self.never_spotify(), &self.book);
        let goes = act.is_some();
        self.go(act, false, PASS_MAX);
        goes
    }

    /// While `w` is looked up, the player shows it, paused at 0, not the song Spotify went on to (which has let go).
    /// Spotify's own states are not read meanwhile.
    fn show_looking(&mut self, w: &ListSong) {
        if !self.stand_in.looking {
            self.stand_in.looking_back = Some(self.store.get());
        }
        self.stand_in.looking = true;
        let (t, now) = (track_of(w), self.shell.clock());
        if self.store.with(|s| s.is_on(&t.id)) {
            return;
        }
        self.store.update(|s| {
            let up = s.up_next.clone();
            s.go_to(t, Vec::new());
            s.up_next = up;
            s.playback.playing = false;
            s.playback.reported_at_ms = now;
        });
    }

    /// The lookup is over and nothing plays in its place: the song shown before it is back, paused.
    fn end_looking(&mut self) {
        self.stand_in.looking = false;
        let Some(back) = self.stand_in.looking_back.take() else {
            return;
        };
        let (Some(t), false) = (back.track, self.phone_owns()) else {
            return;
        };
        let now = self.shell.clock();
        self.store.update(|s| {
            s.go_to(t, Vec::new());
            s.up_next = back.up_next;
            s.playback = Playback {
                playing: false,
                position_ms: back.playback.position_at(now),
                reported_at_ms: now,
                ..back.playback
            };
        });
    }

    /// The songs after the list's `from`-th that Spotify can't play here are looked up now, and their streams asked for,
    /// before their turn.
    fn look_ahead(&mut self, from: i32) {
        if !self.book.host.fallback_on() || !self.book.host.looks_ahead() {
            return;
        }
        for uri in self.list.ahead(from, AHEAD_MAX, &self.book) {
            if let Some(w) = self.book.known.wanted(&uri) {
                self.book.host.look_up(w, None, true);
            }
        }
    }

    /// What [`crate::list::ListFallback`] says, done: a song of the list from YouTube Music, or the list from Spotify
    /// again. `fresh`: Spotify was just found not to play the song (said on screen); `passes`: how many songs that are on
    /// neither may still be passed in a row.
    fn go(&mut self, act: Option<Act>, fresh: bool, passes: i32) {
        match act {
            None => {}
            Some(Act::Spotify { index, dir }) => self.go_on_spotify(index, dir),
            Some(Act::StandIn { index, dir, parked }) => {
                let asked = Asked {
                    index,
                    dir,
                    parked,
                    already: None,
                    passes,
                    left: VecDeque::new(),
                    said: None,
                };
                self.look_for_stand_in(asked, fresh);
            }
        }
    }

    /// The list is of songs the app's queue gave: the queue is on the same one.
    fn queue_at(&mut self, index: i32, spotify: bool) {
        if self.stand_in.of_shared
            && let Ok(i) = usize::try_from(index)
        {
            self.queue_list_at(i, spotify);
        }
    }

    /// The app's queue changed: the list it gave is followed as far as the queue still goes on with it, and what comes then
    /// is the queue's to say.
    pub(crate) fn list_follows_queue(&mut self) {
        if !self.stand_in.of_shared {
            return;
        }
        let Some((uris, on)) = self.mixed.given() else { return };
        let left = uris.len() as i32;
        if !self.list.goes_on_as(uris, on) {
            return;
        }
        if self.stand_in.id.is_some()
            && let Some((_, after)) = self.mixed.place()
        {
            self.stand_in.after = Arc::new(after);
            self.lay_stand_in_over();
        }
        // (the song before is over and the one looked for in its turn is not next any more)
        if self.stand_in.asked.as_ref().is_some_and(|a| a.index >= left) {
            self.end_looking();
            self.clear_stand_in();
            self.shared_ended();
        }
    }

    /// Where the stand-in playing plays from.
    pub(crate) fn stand_in_place(&self) -> Option<Place> {
        self.stand_in.place.clone().filter(|_| self.stand_in_now().is_some())
    }

    fn list_uri(&self, index: i32) -> Option<String> {
        usize::try_from(index)
            .ok()
            .and_then(|i| self.list.uris().get(i))
            .cloned()
    }

    fn go_on_spotify(&mut self, index: i32, dir: i32) {
        let Some(uri) = self.list_uri(index) else { return };
        let (context, uris) = (self.list.context().map(str::to_owned), self.list.uris().to_vec());
        self.book
            .known
            .log(format!("list #{index} from Spotify again (dir {dir})"));
        self.forget_stand_in();
        self.look_ahead(index);
        // (Spotify's own half of the router's play: the list kept stays, asked with the way it was moving)
        self.list
            .asked(context.clone(), uris.clone(), index, dir, true, &self.book);
        self.list
            .shown_before(self.store.with(|s| s.track.as_ref().and_then(uri_of)));
        self.phone_stop_for_other();
        self.queue_at(index, true);
        let Some(spotify) = &self.book.spotify else { return };
        match context {
            Some(c) => spotify.play_context(&c, Some(uri), uris, index, 0, false),
            None => spotify.play_uris(uris, index, 0, false),
        }
    }

    /// The list's song `a` names, looked up on YouTube Music and played from there; not found: said, and the list goes on.
    fn look_for_stand_in(&mut self, mut a: Asked, fresh: bool) {
        let Some(uri) = self.list_uri(a.index) else { return };
        self.last_token += 1;
        self.stand_in.ticket = self.last_token;
        self.stand_in.asked = None;
        self.book.known.log(format!(
            "list #{} of {} stands in (dir {}{}{})",
            a.index,
            self.list.uris().len(),
            a.dir,
            if a.parked { ", Spotify went on" } else { "" },
            if fresh { ", found out now" } else { "" }
        ));
        let owns = self.phone_owns();
        // (Spotify went on to another song by itself: it lets go at once, so that song is not heard while this one is
        // looked up)
        if a.parked
            && !owns
            && let Some(s) = self.book.spotify.as_ref().filter(|s| s.in_app_active())
        {
            s.yield_to_other();
        }
        // (폴백 모드 went off meanwhile and the phone's music is not there: nothing is looked up, the list goes on with
        // Spotify's songs; and an episode, the owner's own file: nothing to look for)
        a.left = others(&[Source::Spotify], self.book.host.order(), self.book.stand_ins()).into();
        a.already = self.book.known.known(&uri, self.shell.clock());
        self.look_on(a, fresh);
    }

    /// The song `a` names is looked for in the next of the sources left.
    fn look_on(&mut self, mut a: Asked, fresh: bool) {
        let want = self.list_uri(a.index).and_then(|u| self.book.known.wanted(&u));
        while let (Some(s), Some(w)) = (a.left.pop_front(), &want) {
            if s != Source::Ytm {
                if let Some(song) = self.book.file_of(&w.uri) {
                    self.book
                        .known
                        .pair(&track_of(w).id, &song.track_id(), siren_match::links::Sure::Name);
                    self.start_stand_in(&a, song);
                    return;
                }
                continue;
            }
            // (not looked up yet: said, and the player shows the song being looked for instead of the one Spotify went on to)
            if a.already.is_none() {
                if fresh || a.parked {
                    self.book.host.say(Said::Looking, &w.title);
                }
                if a.parked && !self.phone_owns() {
                    self.show_looking(w);
                }
            }
            self.stand_in.asked = Some(a);
            self.book.host.look_up(w.clone(), Some(self.stand_in.ticket), false);
            return;
        }
        // (said once: a song known to be on neither is passed quietly the next time round; a tapped one is always answered)
        if let (Some(said), Some(w)) = (a.said, &want)
            && (a.already.is_none() || a.dir == 0)
        {
            self.book.host.say(said, &w.title);
        }
        self.pass_on(&a);
    }

    /// On none of them: the list goes on in the way it was moving; a tapped song leaves things as they are.
    fn pass_on(&mut self, a: &Asked) {
        let next = if a.passes > 0 {
            let (all, never) = (self.repeats_all(), self.never_spotify());
            self.list.not_found(a.index, a.dir, a.parked, all, never, &self.book)
        } else {
            None
        };
        if next.is_none() {
            self.end_looking();
        }
        self.go(next, false, a.passes - 1);
    }

    pub(crate) fn looked_up(&mut self, ticket: u64, found: Found) {
        if ticket != self.stand_in.ticket {
            return;
        }
        let Some(mut a) = self.stand_in.asked.take() else {
            return;
        };
        a.said = Some(match found {
            Found::Song(mut y) => {
                // (a row read off an album's page signed in comes without its length: the list's song's until the player
                // knows it)
                if y.duration_ms <= 0 {
                    let w = self.list_uri(a.index).and_then(|u| self.book.known.wanted(&u));
                    y.duration_ms = w.map_or(0, |w| w.duration_ms);
                }
                self.start_stand_in(&a, song_of(*y));
                return;
            }
            Found::None => Said::NotThere,
            Found::Failed => Said::NoAnswer,
        });
        self.look_on(a, false);
    }

    /// The song standing in is not the list's: it is not taken for it again, and another is looked for; there is none: the
    /// list goes on.
    pub(crate) fn not_this_stand_in(&mut self) -> bool {
        let Some(at) = self.stand_in_now() else { return false };
        let Some((uri, id)) = self.list_uri(at).zip(self.stand_in.id.clone()) else {
            return false;
        };
        self.book.known.reject(&uri, &id);
        self.go(stand_in(at, 1, false), true, PASS_MAX);
        true
    }

    fn start_stand_in(&mut self, a: &Asked, song: PhoneSong) {
        let Some(uri) = self.list_uri(a.index) else { return };
        let known = self.book.known.clone();
        self.stand_in.looking = false;
        self.stand_in.looking_back = None;
        self.list.standing_in(a.index);
        self.queue_at(a.index, false);
        known.stands_in(&song.track_id(), &uri);
        if song.ytm.is_none() {
            known.on_phone(&uri);
        }
        self.stand_in.id = Some(song.track_id());
        // (a list the user tapped while a shared playlist played: that queue is over now, not before its song was found)
        if !self.stand_in.of_shared {
            self.shared_clear();
        }
        // (a shared playlist's Spotify song: the place and the next songs are that playlist's)
        let shared = self.mixed.place();
        let is_shared = shared.is_some();
        let context = self.list.context().map(str::to_owned);
        let (place, after) = shared.unwrap_or_else(|| {
            // (Spotify's place comes without its name, and the name is asked while its song plays)
            let mut seen = vec![self.store.with(|s| s.context.clone())];
            seen.extend(self.stand_in.spotify_place.clone());
            let place = stand_in_place(context.as_deref(), self.list.uris().len() as i32, &seen);
            let after = self.list.after(a.index, UP_NEXT_MAX);
            let after = after.iter().filter_map(|u| known.wanted(u)).map(|w| track_of(&w));
            (place, after.collect())
        });
        self.stand_in.after = Arc::new(after);
        let title = if place.name.is_empty() && song.ytm.is_some() {
            "YouTube Music"
        } else {
            &place.name
        }
        .to_owned();
        let ask_name = context.filter(|_| !is_shared && nameless(&place));
        self.stand_in.place = Some(place);
        self.phone_play(vec![Arc::new(song)], 0, None, &title, false);
        self.lay_stand_in_over();
        if let Some(uri) = ask_name {
            self.book.host.name_place(&uri, self.stand_in.ticket);
        }
        // (the song after it, when it too needs a stand-in, is looked up while this one plays)
        let dir = if a.dir < 0 { -1 } else { 1 };
        let next = self
            .list
            .from(a.index, dir, self.repeats_all(), self.never_spotify(), &self.book);
        if let Some(Act::StandIn { index, .. }) = next
            && self.book.host.fallback_on()
            && let Some(w) = self.list_uri(index).and_then(|u| known.wanted(&u))
        {
            self.book.host.look_up(w, None, false);
        }
        self.look_ahead(a.index);
    }

    /// The playlist's or album's name and picture, when the player did not have them.
    pub(crate) fn place_named(&mut self, ticket: u64, name: String, art: Option<String>) {
        if ticket != self.stand_in.ticket {
            return;
        }
        if let Some(p) = &mut self.stand_in.place {
            p.name = name;
            p.art = p.art.take().or(art);
        }
        self.lay_stand_in_over();
    }

    /// The player state while a stand-in plays: it plays from the list's own place, and the songs after it are the list's.
    pub(crate) fn lay_stand_in_over(&self) {
        let s = &self.stand_in;
        let (Some(id), Some(place)) = (&s.id, &s.place) else {
            return;
        };
        // (a shared playlist's queue since on its own copy of this very recording says what comes next itself: two answers
        // would replace each other without end)
        if self.list.stand_in() < 0 || self.mixed.playing(id) {
            return;
        }
        self.store.update(|now| {
            if now.is_on(id) {
                now.context.clone_from(place);
                if now.up_next != s.after {
                    now.up_next = s.after.clone();
                }
            }
        });
    }

    /// The stand-in's song ended by itself: the list's next song; false when this is not a stand-in's end to take.
    pub(crate) fn stand_in_ended(&mut self) -> bool {
        let Some(at) = self.stand_in_now() else { return false };
        let repeat = self.wanted_repeat();
        // (repeat one: the phone's player plays it again itself)
        if repeat == Repeat::One {
            return false;
        }
        let act = self.list.from(
            at,
            1,
            repeat == Repeat::All && !self.mixed.is_active(),
            self.never_spotify(),
            &self.book,
        );
        if act.is_some() {
            self.go(act, false, PASS_MAX);
            return true;
        }
        // (the list is over: a shared playlist's queue goes on with its own next song; else the player stops)
        if !self.mixed.is_active() {
            return false;
        }
        self.clear_stand_in();
        self.shared_ended()
    }

    /// A play just asked that Spotify couldn't start: the song asked for plays from YouTube Music, and the list goes on
    /// after it (true). Not for a play on another device: nothing is moved to this phone unasked. A late problem of a play
    /// whose song already plays finds no ask waiting.
    pub(crate) fn refused(&mut self, p: &Problem) -> bool {
        let elsewhere = self.book.spotify.as_ref().is_some_and(|s| s.reported().is_some()) && !self.book.in_app();
        let asked = self.list.waiting().and_then(|i| self.list_uri(i));
        if elsewhere || !answers(p.code) || !asked.is_some_and(|u| self.has_stand_in(&u)) {
            return false;
        }
        let act = self.list.refused(wholesale(p.code, &p.detail, &p.message), &self.book);
        if act.is_none() {
            return false;
        }
        let why = if p.reason.is_empty() { &p.detail } else { &p.reason };
        self.book.known.log(format!(
            "Spotify refused the play asked: {} {}",
            p.code,
            siren_text::take(why, 40)
        ));
        self.go(act, true, PASS_MAX);
        true
    }

    /// Every state of Spotify's song on this phone, and one a second, goes to the list's watch, which says when a song was
    /// passed over or can't start here.
    pub fn watch_spotify(&mut self) {
        // (a stand-in is being looked up: the song shown is the one looked for, not Spotify's)
        if self.stand_in.looking {
            return;
        }
        let here = self.book.in_app() && !self.phone_owns() && !self.book.host.remote();
        let s = self.store.get();
        let on = s.track.as_ref().filter(|_| here).and_then(|t| Some((t, uri_of(t)?)));
        let Some((t, uri)) = on else {
            self.list.away();
            return;
        };
        self.stand_in.spotify_place = Some(s.context.clone());
        let changed = self.stand_in.seen.as_ref() != Some(&t.id);
        if changed {
            self.stand_in.seen = Some(t.id.clone());
            for x in std::iter::once(t).chain(s.up_next.iter()) {
                let Some(uri) = uri_of(x) else { continue };
                let w = ListSong {
                    uri,
                    title: x.title.clone(),
                    artist: x.artist.clone(),
                    duration_ms: x.duration_ms,
                    art: x.art.clone(),
                    album: x.album.clone(),
                    album_id: x.album_id.clone(),
                    playable: true,
                    listed: false,
                };
                self.book.known.saw(w, None);
            }
        }
        let id = t.id.strip_prefix("spotify:").unwrap_or_default();
        let heard = Heard {
            uri,
            title: t.title.clone(),
            artist: t.artist.clone(),
            playing: s.playback.playing,
            pos_ms: s.playback.position_at(self.shell.clock()),
            dur_ms: if t.duration_ms > 0 {
                t.duration_ms
            } else {
                s.playback.duration_ms
            },
            heard_ms: self.book.spotify.as_ref().map_or(0, |p| p.heard_ms(id)),
            shuffle: s.shuffle,
            repeat_one: s.repeat == Repeat::One,
            context: s.context.uri.clone(),
            up_next: s.up_next.iter().filter_map(uri_of).collect(),
        };
        let act = self.list.spotify(&heard, &self.book);
        if act.is_some() && self.book.host.fallback_on() {
            self.go(act, true, PASS_MAX);
        } else if changed && self.list.spotify_at() >= 0 {
            self.look_ahead(self.list.spotify_at());
        }
    }

    /// The `row`-th song of 이어서 재생 while a stand-in plays: the list's own song (one of no known name has no row, so
    /// rows and list places can differ). False when none plays.
    pub(crate) fn stand_in_jump(&mut self, row: usize) -> bool {
        let Some(at) = self.stand_in_now() else { return false };
        let uri = self.store.with(|s| s.up_next.get(row).and_then(uri_of));
        let after = (at + 1) as usize;
        let place = self
            .list
            .uris()
            .iter()
            .skip(after)
            .position(|u| Some(u) == uri.as_ref());
        if let Some(i) = place {
            let act = self.list.at((after + i) as i32, 1, self.never_spotify(), &self.book);
            self.go(act, false, PASS_MAX);
        }
        true
    }
}

fn stand_in(index: i32, dir: i32, parked: bool) -> Option<Act> {
    Some(Act::StandIn { index, dir, parked })
}
