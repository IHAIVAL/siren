//! This device's own player (Kotlin's LocalPlayback): a queue of files, YouTube Music songs and music servers' songs, its
//! order as picked and shuffled, one voice at a time, and the sound between songs: the pause's fade, gapless, crossfade.

use crate::came::{self, Came, Order, Stand};
use crate::shared::places_in;
use crate::shell::{Curve, Look, PAUSE_FADE_MS, Setting, crossfade_ms, pause_fade_ms};
use crate::song::{KEPT_MAX, Kept, PhoneSong, id_list, tokens, ytm_list, ytm_of};
use crate::state::{Output, Place, PlaceKind, Playback, Repeat, Track, on_phone_player};
use crate::{Brain, Due, Flow};
use std::collections::HashMap;
use std::sync::Arc;

pub const UP_NEXT_MAX: usize = 50;
/// Songs told of ahead of time.
const LATER: usize = 20;
/// The playing song is looked at this often.
const WATCH_MS: i64 = 1000;
/// Within this of the song's length counts as its end.
const END_SLACK_MS: i64 = 1500;
/// A stream's end this long before its length is a break, not the end.
const EARLY_END_MS: i64 = 10_000;
/// Looks at one place, still "playing", before the song counts as over.
const STUCK_TICKS: i32 = 3;
/// Songs failing one after another: stop after this many.
const FAIL_MAX: i32 = 3;
/// The crossfade's check.
const TICK_MS: i64 = 250;
/// A song's radio's place key: this and the seed's video id.
pub const RADIO_PREFIX: &str = "ytmradio:";
/// A radio asks for its next page this many songs before its end, and takes so many of an answer.
const RADIO_AHEAD: usize = 2;
const RADIO_TAKE: usize = 25;

pub(crate) const AUTOPLAY: &str = "autoplay";
const REPEAT: &str = "repeat";
const LQ_IDS: &str = "lq_ids";
const LQ_ORIG: &str = "lq_orig";
const LQ_INDEX: &str = "lq_index";
const LQ_POS: &str = "lq_pos";
const LQ_ACTIVE: &str = "lq_active";
const LQ_SRC: &str = "lq_src";
const LQ_SRC_TITLE: &str = "lq_src_title";
const LQ_SHUFFLE: &str = "lq_shuffle";
const LQ_YTM: &str = "lq_ytm";

/// A song paused by another's sound this close to a late Spotify song was paused by that one; it plays on this much later.
const SAME_SOUND_MS: i64 = 1_500;
const BACK_MS: i64 = 300;
/// The same where the app itself is late: only by as much as it is, and never more than this.
const SAME_SOUND_MOST_MS: i64 = 4_000;
/// How often it is looked at how late the app is, while the one waits for the other.
const LATE_LOOK_MS: i64 = 250;

/// A focus change, as Android tells it.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Focus {
    Gain,
    /// Another app plays from now on.
    Loss,
    /// A call, a prompt: it comes back.
    LossTransient,
    Other,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum FocusAction {
    Pause,
    Resume,
}

pub fn focus_action(change: Focus, playing: bool, paused_by_focus: bool, resume_on: bool) -> Option<FocusAction> {
    match change {
        Focus::Loss | Focus::LossTransient => playing.then_some(FocusAction::Pause),
        Focus::Gain => (paused_by_focus && resume_on && !playing).then_some(FocusAction::Resume),
        Focus::Other => None,
    }
}

type Queue = Arc<Vec<Arc<PhoneSong>>>;

/// When something was told: by the clock, and by the app's own time, which stands still while the app does.
#[derive(Clone, Copy)]
struct Moment {
    clock: i64,
    own: i64,
}

impl Moment {
    /// Told of the same sound.
    fn near(self, other: Self) -> bool {
        (self.own - other.own).abs() < SAME_SOUND_MS && (self.clock - other.clock).abs() < SAME_SOUND_MOST_MS
    }
}

/// What a voice was opened for, which says what its first word means.
#[derive(Clone, Copy)]
enum Role {
    /// The song asked for.
    Asked { play: bool, seek_to: i64, watch: u32 },
    /// The next song, to follow `after` without a gap.
    Next { after: u64 },
    /// The song coming in over `old` for `len` ms.
    CrossIn { old: u64, len: i32, fade: u32, watch: u32 },
}

struct Opened {
    role: Role,
    ready: bool,
}

pub(crate) struct Phone {
    pub(crate) queue: Queue,
    pub(crate) original: Queue,
    pub(crate) index: usize,
    source: Place,
    voice: Option<u64>,
    opened: HashMap<u64, Opened>,
    last_voice: u64,
    last_save: i64,
    /// This device's player has the player: set when it starts or is brought back, gone when Spotify takes over.
    pub(crate) active: bool,
    /// Paused by a short focus loss: it plays again when the focus comes back.
    pub(crate) resume_on_gain: bool,
    /// When another player's sound paused it for good, and when a Spotify song of the app's own that started late was
    /// paused: that sound was the late song's when the two are close.
    lost: Option<Moment>,
    hushed: Option<Moment>,
    /// How late the looks at it came, all together, and when the next is due.
    late: i64,
    late_look_at: Option<i64>,
    // ---- YouTube Music's up-next
    /// The songs that came by themselves after the list ran out (video ids): they play "next by itself".
    auto: std::collections::HashSet<String>,
    /// The next page of the radio playing.
    radio_cont: Option<String>,
    /// A new list makes the answers asked for the one before stale.
    list_gen: u64,
    radio_asking: bool,
    /// The songs put after the playing one by hand end here.
    added: usize,
    /// The list ran out while its up-next was still being asked for: the first song of the answer plays.
    play_on_radio: bool,
    // ---- the sound
    /// The app's own level over the songs' gains: the sleep timer's fade.
    level: f32,
    /// A soft pause is running: the voice still sounds, but it counts as paused.
    pausing: bool,
    ramp_gen: u32,
    /// The song before, fading out under the new one, and its file.
    fading: Option<(u64, String)>,
    fade_gen: u32,
    /// The incoming song of the crossfade sounds.
    cross_ready: bool,
    /// The song the crossfade started from, to go back to when the incoming one can't start.
    cross_from: Option<Arc<PhoneSong>>,
    /// No crossfade out of this voice any more: it ends the normal way.
    no_fade_from: Option<u64>,
    /// The next song, prepared, with its place, and whether it was handed over.
    next: Option<(u64, usize, bool)>,
    ticking: bool,
    /// The end-of-song watch that is the present one.
    watch_gen: u32,
    /// The voice asked for until it is ready, and a seek asked for meanwhile, made once it is.
    unready: Option<u64>,
    pending_seek: Option<i64>,
    failed_in_row: i32,
    /// The stream opened again after it broke (once a song).
    retried: Option<String>,
}

impl Phone {
    pub(crate) fn new() -> Self {
        Self {
            queue: Arc::default(),
            original: Arc::default(),
            index: 0,
            source: Place::none(),
            voice: None,
            opened: HashMap::new(),
            last_voice: 0,
            last_save: i64::MIN / 2,
            active: false,
            resume_on_gain: false,
            lost: None,
            hushed: None,
            late: 0,
            late_look_at: None,
            auto: Default::default(),
            radio_cont: None,
            list_gen: 0,
            radio_asking: false,
            added: 0,
            play_on_radio: false,
            level: 1.0,
            pausing: false,
            ramp_gen: 0,
            fading: None,
            fade_gen: 0,
            cross_ready: false,
            cross_from: None,
            no_fade_from: None,
            next: None,
            ticking: false,
            watch_gen: 0,
            unready: None,
            pending_seek: None,
            failed_in_row: 0,
            retried: None,
        }
    }

    fn current(&self) -> Option<Arc<PhoneSong>> {
        self.queue.get(self.index).cloned()
    }

    fn queue_mut(&mut self) -> &mut Vec<Arc<PhoneSong>> {
        Arc::make_mut(&mut self.queue)
    }

    fn voice_id(&mut self) -> u64 {
        self.last_voice += 1;
        self.last_voice
    }

    fn is_radio(&self) -> bool {
        self.source.uri.as_ref().is_some_and(|u| u.starts_with(RADIO_PREFIX))
    }

    fn new_list(&mut self) {
        self.list_gen += 1;
        self.auto.clear();
        self.radio_cont = None;
        self.radio_asking = false;
        self.play_on_radio = false;
        self.added = 0;
    }

    pub(crate) fn place(&self) -> &Place {
        &self.source
    }

    /// Where the playing song plays from: one that came by itself plays "next by itself", else the list's own place.
    fn context_now(&self) -> Place {
        match self.current().as_ref().and_then(|s| s.ytm.as_ref()) {
            Some(y) if self.auto.contains(y) => Place {
                kind: PlaceKind::Autoplay,
                name: self.source.name.clone(),
                ..Place::none()
            },
            _ => self.source.clone(),
        }
    }

    fn up_next(&self) -> Vec<Track> {
        let after = self.queue.iter().skip(self.index + 1);
        after.take(UP_NEXT_MAX).map(|s| s.track()).collect()
    }
}

/// What a place the songs play from is: an album of the device, a YouTube Music page, else an artist.
fn place_kind(key: &str) -> PlaceKind {
    if key.starts_with("lalbum") {
        return PlaceKind::Album;
    }
    let Some(page) = key.strip_prefix("ytm:") else {
        return PlaceKind::Artist;
    };
    let starts = |l: [&str; 2]| l.iter().any(|p| page.starts_with(p));
    if starts(["MPREb_", "OLAK"]) {
        PlaceKind::Album
    } else if starts(["UC", "MPLA"]) {
        PlaceKind::Artist
    } else {
        PlaceKind::Playlist
    }
}

fn context_of(key: Option<&str>, title: &str, art: &str, count: usize) -> Place {
    let count = i32::try_from(count).unwrap_or(i32::MAX);
    let Some(key) = key else {
        return Place {
            name: title.to_owned(),
            count,
            ..Place::none()
        };
    };
    let radio = key.starts_with(RADIO_PREFIX);
    Place {
        kind: if radio { PlaceKind::Playlist } else { place_kind(key) },
        name: title.to_owned(),
        art: crate::song::some(art),
        uri: Some(key.to_owned()),
        count: if radio { 0 } else { count },
    }
}

/// `java.util.Collections.shuffle` with these draws.
pub(crate) fn shuffle<T>(l: &mut [T], draws: &[usize]) {
    for (i, d) in (1..l.len()).rev().zip(draws) {
        l.swap(i, (*d).min(i));
    }
}

impl Brain {
    /// The song the player shows is this device's player's.
    pub fn phone_owns(&self) -> bool {
        self.phone.active
            && self
                .store
                .with(|s| s.track.as_ref().is_some_and(|t| on_phone_player(&t.id)))
    }

    pub(crate) fn wanted_repeat(&self) -> Repeat {
        Repeat::of(self.shell.text(REPEAT).as_deref())
    }

    fn position_now(&self) -> i64 {
        let now = self.shell.clock();
        self.store.with(|s| s.playback.position_at(now))
    }

    fn shown_playing(&self) -> bool {
        self.store.with(|s| s.playback.playing)
    }

    fn can_play(&self, i: usize) -> bool {
        self.phone.queue.get(i).is_some_and(|s| self.shell.playable(s))
    }

    /// The first song after the playing one that can be played, from the list's start again with `wrap` (up to itself).
    fn following(&self, wrap: bool) -> Option<usize> {
        let (i, n) = (self.phone.index, self.phone.queue.len());
        let after = (i + 1..n).find(|&k| self.can_play(k));
        after.or_else(|| {
            if wrap {
                (0..n.min(i + 1)).find(|&k| self.can_play(k))
            } else {
                None
            }
        })
    }

    fn tell_ahead(&self) {
        let Some(now) = self.phone.current() else { return };
        let next = self.phone_next_index().and_then(|i| self.phone.queue.get(i));
        let later = self
            .phone
            .queue
            .iter()
            .skip(self.phone.index + 1)
            .filter_map(|s| s.net.clone());
        self.shell.ahead(&now, next.map(|s| &**s), later.take(LATER).collect());
    }

    /// The `idx`-th of `list` was picked and can't be played now: said, and true. A shuffle starts from another of its songs
    /// instead, when it has one that can.
    pub(crate) fn phone_refuses(&self, list: &[PhoneSong], idx: i32, shuffled: bool) -> bool {
        let Some(s) = usize::try_from(idx).ok().and_then(|i| list.get(i)) else {
            return false;
        };
        let refuses = !self.shell.playable(s) && !(shuffled && list.iter().any(|s| self.shell.playable(s)));
        if refuses {
            self.shell.say_unreachable(Some(s));
        }
        refuses
    }

    /// `list` from its `idx`-th song. `key`, `title`: the album or artist it is played from. `shuffled`: with shuffle
    /// switched on.
    pub fn phone_play(&mut self, list: Vec<Arc<PhoneSong>>, idx: i32, key: Option<&str>, title: &str, shuffled: bool) {
        self.phone_play_as(list, idx, key, title, shuffled, None);
    }

    /// The same; `order`: it came from another device in this one.
    pub(crate) fn phone_play_as(
        &mut self,
        list: Vec<Arc<PhoneSong>>,
        idx: i32,
        key: Option<&str>,
        title: &str,
        shuffled: bool,
        order: Option<&Order>,
    ) {
        let Some(first) = list.first() else { return };
        if !self.mixed.dispatching {
            self.came = None;
        }
        let as_there = order.and_then(|o| o.shuffle);
        if let Some(on) = as_there.or(shuffled.then_some(true)) {
            self.store.update(|s| s.shuffle = on);
        }
        self.phone.source = context_of(key, title, &first.art, list.len());
        self.phone.new_list();
        self.phone.index = usize::try_from(idx).unwrap_or(0).min(list.len() - 1);
        self.phone.original = match order {
            Some(o) => Arc::new(o.laid(&list).0),
            None => Arc::new(list.clone()),
        };
        self.phone.queue = Arc::new(list);
        if let Some(o) = order {
            self.came = Some(Came::new(self.phone.queue.iter().map(|s| s.track_id()), o));
        }
        // (the app's queue gives its songs in the order they play)
        if as_there.is_some() || self.mixed.dispatching {
            return self.phone_start(0, true);
        }
        if shuffled
            && !self.can_play(self.phone.index)
            && let Some(i) = self.following(true)
        {
            self.phone.index = i;
        }
        if self.store.with(|s| s.shuffle) {
            self.shuffle_rest();
        }
        self.phone_start(0, true)
    }

    /// A YouTube Music song's radio: `seed` plays, its radio's songs follow, page by page as they run out.
    pub fn phone_play_radio(&mut self, seed: Arc<PhoneSong>, name: &str) {
        let Some(id) = seed.ytm.clone() else { return };
        self.came = None;
        let key = format!("{RADIO_PREFIX}{id}");
        let cur = self.phone.current().filter(|c| c.ytm.as_ref() == Some(&id));
        let (true, Some(cur), Some(_)) = (self.phone_owns(), cur, self.phone.voice) else {
            return self.phone_play(vec![seed], 0, Some(&key), name, false);
        };
        // (the song playing: it plays on, the radio takes the place of what came after it)
        self.phone.source = context_of(Some(&key), name, &cur.art, 0);
        self.phone.new_list();
        self.drop_next();
        self.phone.original = Arc::new(vec![cur.clone()]);
        self.phone.queue = Arc::new(vec![cur]);
        self.phone.index = 0;
        self.show_list(true);
        self.save(true);
        self.maybe_extend();
    }

    /// `song` goes right after the playing one. Nothing changes when this player is not the one playing.
    pub fn phone_play_next(&mut self, song: Arc<PhoneSong>) {
        self.phone_insert(vec![song], true);
    }

    /// `songs` in their order there, or (`next` false) after those put there by hand before.
    pub(crate) fn phone_insert(&mut self, songs: Vec<Arc<PhoneSong>>, next: bool) {
        let Some(cur) = self.phone.current() else { return };
        if !self.phone_owns() || songs.is_empty() {
            return;
        }
        self.drop_next();
        let first = self.phone.index + 1;
        let at = if next {
            first
        } else {
            self.phone.added.clamp(first, self.phone.queue.len())
        };
        self.phone.added = self.phone.added.max(first) + songs.len();
        let before = if at == first {
            cur
        } else {
            self.phone.queue[at - 1].clone()
        };
        self.phone.queue_mut().splice(at..at, songs.iter().cloned());
        let o = Arc::make_mut(&mut self.phone.original);
        let at = o.iter().position(|s| *s == before).map_or(o.len(), |i| i + 1);
        o.splice(at..at, songs);
        self.show_list(false);
        self.save(true);
        self.phone_queue_changed();
    }

    /// The song playing goes on, with `songs` after it in the place of those it had: the app's queue changed.
    pub(crate) fn phone_after(&mut self, songs: Vec<Arc<PhoneSong>>) {
        self.drop_next();
        let on = self.phone.index;
        let q = self.phone.queue_mut();
        q.truncate(on + 1);
        q.extend(songs);
        self.phone.original = self.phone.queue.clone();
        self.save(true);
        self.phone_queue_changed();
    }

    /// The app's queue has this player's list now: nothing is added to it by itself any more.
    pub(crate) fn phone_list_is_queues(&mut self) {
        self.phone.new_list();
    }

    /// Where this player is in its list, and its song, while it has the player.
    pub(crate) fn phone_place(&self) -> Option<(usize, String)> {
        let cur = self.phone.current().filter(|_| self.phone_owns())?;
        Some((self.phone.index, cur.track_id()))
    }

    pub(crate) fn phone_song(&self) -> Option<Arc<PhoneSong>> {
        self.phone.current()
    }

    pub(crate) fn phone_has_after(&self, row: i32) -> bool {
        usize::try_from(row).is_ok_and(|r| self.phone.index + 1 + r < self.phone.queue.len())
    }

    /// The songs after this one, and with `place` where it plays from, are said anew.
    fn show_list(&mut self, place: bool) {
        self.publish();
        let up = Arc::new(self.phone.up_next());
        let place = place.then(|| self.phone.context_now());
        self.store.update(|s| {
            s.up_next = up;
            if let Some(p) = place {
                s.context = p;
            }
        });
    }

    /// Once the last YouTube Music song of a list plays (with autoplay on and no repeat), or a radio comes near its end,
    /// the songs after it are asked for, so that the queue shows them before they play. Not for a shared playlist's songs,
    /// whose own queue goes on, or for files.
    fn maybe_extend(&mut self) {
        let Some(cur) = self.phone.current() else { return };
        if !self.shell.has_radio() || cur.ytm.is_none() || self.phone.radio_asking || self.foreign() {
            return;
        }
        let radio = self.phone.is_radio();
        if self.phone.queue.len() - 1 - self.phone.index > if radio { RADIO_AHEAD } else { 0 } {
            return;
        }
        if !radio && (!self.shell.flag(AUTOPLAY, true) || self.wanted_repeat() != Repeat::Off) {
            return;
        }
        self.phone.radio_asking = true;
        let seed = self.phone.queue.last().expect("it is playing").clone();
        self.shell
            .ask_radio(&seed, self.phone.radio_cont.clone(), self.phone.list_gen);
    }

    /// The songs asked for by [`crate::Shell::ask_radio`] and the next page's token.
    pub fn phone_radio(&mut self, ticket: u64, songs: Vec<PhoneSong>, cont: Option<String>) {
        if ticket != self.phone.list_gen {
            return;
        }
        let p = &mut self.phone;
        p.radio_asking = false;
        p.radio_cont = cont.filter(|c| !c.is_empty());
        let mut have: std::collections::HashSet<_> = p.queue.iter().filter_map(|s| s.ytm.clone()).collect();
        let new = songs
            .into_iter()
            .filter(|s| s.ytm.as_ref().is_some_and(|v| have.insert(v.clone())));
        let add: Vec<_> = new.take(RADIO_TAKE).map(Arc::new).collect();
        let wait = std::mem::take(&mut p.play_on_radio);
        if add.is_empty() {
            return;
        }
        if !p.is_radio() {
            p.auto.extend(add.iter().filter_map(|s| s.ytm.clone()));
        }
        let end = p.queue.len();
        p.queue_mut().extend(add.iter().cloned());
        Arc::make_mut(&mut p.original).extend(add);
        let owns = self.phone_owns();
        if wait && owns && self.phone.index + 1 == end {
            self.phone.index = end;
            return self.phone_start(0, true);
        }
        if owns {
            self.show_list(false);
            self.save(true);
            self.phone_queue_changed();
        }
    }

    /// More songs of the list that came (see [`Brain::queue_more`]): the one playing plays on.
    pub(crate) fn phone_more(&mut self, came: &Came, new: Vec<PhoneSong>, stands: &[Stand]) {
        let new: Vec<_> = new.into_iter().map(Arc::new).collect();
        self.drop_next();
        let shuffle = self.store.with(|s| s.shuffle);
        let p = &mut self.phone;
        let slots = places_in(&p.queue, &p.original).filter(|_| p.original.len() == p.queue.len());
        let slots = slots.unwrap_or_else(|| {
            p.original = p.queue.clone();
            (0..p.queue.len()).collect()
        });
        let here = came::Here {
            songs: &p.original,
            slots: &slots,
            index: p.index,
            shuffle,
        };
        let by_itself = |s: &Arc<PhoneSong>| s.ytm.as_ref().is_some_and(|v| p.auto.contains(v));
        let shell = self.shell.clone();
        let wide = came::widened(&here, came, (&new, stands), |s| s.track_id(), by_itself, &|n| {
            shell.draws(n)
        });
        p.index = wide.place(p.index);
        p.added = wide.end(p.added);
        p.queue = Arc::new(wide.slots.iter().map(|i| wide.songs[*i].clone()).collect());
        p.original = Arc::new(wide.songs);
        // (songs still asked for, to follow a list that had run out, are of no use now)
        p.list_gen += 1;
        p.radio_asking = false;
        if std::mem::take(&mut p.play_on_radio) && p.index + 1 < p.queue.len() {
            p.index += 1;
            return self.phone_start(0, true);
        }
        self.show_list(false);
        self.save(true);
        self.phone_queue_changed();
    }

    fn shuffle_rest(&mut self) {
        if let Some(c) = &mut self.came {
            c.drawn = true;
        }
        let mut rest = (*self.phone.queue).clone();
        let cur = rest[self.phone.index].clone();
        // (the first one equal to it goes, as Kotlin's list did)
        if let Some(i) = rest.iter().position(|s| *s == cur) {
            rest.remove(i);
        }
        let draws = self.shell.draws(rest.len());
        shuffle(&mut rest, &draws);
        rest.insert(0, cur);
        self.phone.queue = Arc::new(rest);
        self.phone.index = 0;
        self.phone.added = 0;
    }

    pub fn phone_toggle_shuffle(&mut self) {
        let on = !self.store.with(|s| s.shuffle);
        let owns = self.phone_owns();
        if owns && let Some(cur) = self.phone.current() {
            if on {
                self.shuffle_rest();
            } else {
                self.phone.added = 0;
                self.phone.queue = self.phone.original.clone();
                self.phone.index = self.phone.queue.iter().position(|s| *s == cur).unwrap_or(0);
            }
            self.phone_queue_changed();
        }
        self.publish();
        let up = owns.then(|| Arc::new(self.phone.up_next()));
        self.store.update(|s| {
            s.shuffle = on;
            if let Some(up) = up {
                s.up_next = up;
            }
        });
        self.save(true);
    }

    pub fn phone_cycle_repeat(&mut self) {
        let next = self.store.with(|s| s.repeat).next();
        self.shell
            .keep(vec![Setting::Text(REPEAT, Some(next.name().to_owned()))]);
        self.store.update(|s| s.repeat = next);
        if self.phone_owns() {
            self.phone_queue_changed();
        }
    }

    /// Plays the queue's song from `seek_to`; not `play`: it stands there.
    fn phone_start(&mut self, seek_to: i64, play: bool) {
        let Some(t) = self.phone.current() else {
            return;
        };
        if play {
            self.shell.take_over();
        }
        self.let_go();
        let v = self.phone.voice_id();
        if !self.shell.open(v, &t) {
            self.announce(&t, seek_to, false);
            self.shell.say_failed();
            return;
        }
        self.phone.voice = Some(v);
        self.phone.unready = Some(v);
        self.phone.pending_seek = None;
        self.phone_apply();
        // (named first: what the file answers, at once or later, is then the last word on whether it plays)
        self.announce(&t, seek_to, play);
        self.phone.watch_gen += 1;
        let role = Role::Asked {
            play,
            seek_to,
            watch: self.phone.watch_gen,
        };
        self.prepare(v, role, seek_to, play);
    }

    fn prepare(&mut self, v: u64, role: Role, seek_to: i64, play: bool) {
        self.phone.opened.insert(v, Opened { role, ready: false });
        self.shell.prepare(v, seek_to, play);
    }

    /// A voice is ready.
    pub fn phone_prepared(&mut self, v: u64) {
        let Some(o) = self.phone.opened.get_mut(&v) else { return };
        let is_voice = self.phone.voice == Some(v);
        match o.role {
            Role::Asked { play, seek_to, watch } => {
                if self.phone.unready == Some(v) {
                    self.phone.unready = None;
                }
                if !is_voice {
                    return;
                }
                o.ready = true;
                // (a seek asked for while it was still opening: a song handed over from another Siren)
                if let Some(at) = self.phone.pending_seek.take() {
                    self.shell.seek(v, at);
                }
                if play && self.shell.request_focus() {
                    // (a song started from a pause fades in like a resume does)
                    if self.fade_pause() && seek_to > 0 {
                        self.ramp_in(v);
                    }
                    self.shell.start(v);
                }
                self.phone_sync();
                self.watch(watch, v, -1, 0);
                self.prepare_next();
            }
            Role::Next { after } => {
                let Some((n, i, _)) = self.phone.next else { return };
                if n != v || self.phone.voice != Some(after) {
                    return;
                }
                if self.shell.follow(after, Some(v)) {
                    self.phone.next = Some((n, i, true));
                } else {
                    self.drop_next();
                }
            }
            Role::CrossIn { old, len, fade, watch } => {
                if !is_voice {
                    return;
                }
                o.ready = true;
                self.phone.cross_ready = true;
                // (equal power, so that the sum of the two stays level through the middle)
                self.shell.fade(old, Curve::CrossOut, None, 0.0, len);
                self.shell.fade(v, Curve::CrossIn, Some(0.0), 1.0, len);
                self.shell.start(v);
                self.phone_sync();
                self.watch(watch, v, -1, 0);
                self.later(i64::from(len), Due::FadeOver(fade));
            }
        }
    }

    /// Looks at the playing song once a second: a player may never say that its song ended. At its end and not sounding
    /// any more, or standing still there, it is over. Keeps the shown place true as well.
    fn watch(&mut self, generation: u32, v: u64, last: i64, still: i32) {
        self.later(
            WATCH_MS,
            Due::Watch {
                generation,
                v,
                last,
                still,
            },
        );
    }

    pub(crate) fn watch_due(&mut self, generation: u32, v: u64, last: i64, still: i32) -> Flow {
        if generation != self.phone.watch_gen || self.phone.voice != Some(v) || !self.phone_owns() {
            return Flow::Done;
        }
        let dur = self.shown_duration();
        let Look {
            playing,
            position_ms: pos,
            ..
        } = self.shell.look(v);
        let wanted = self.shown_playing();
        let at_end = dur > 0 && pos >= dur - END_SLACK_MS;
        let still = if playing && pos == last { still + 1 } else { 0 };
        // (a song that plays on for a while ends a run of broken ones)
        if playing && pos > last && last >= 0 {
            self.phone.failed_in_row = 0;
        }
        if wanted && at_end && (!playing || still >= STUCK_TICKS) {
            return Flow::Over;
        }
        if wanted {
            self.phone_sync();
        }
        self.watch(generation, v, pos, still);
        Flow::Done
    }

    fn shown_duration(&self) -> i64 {
        self.store.with(|s| s.track.as_ref().map_or(0, |t| t.duration_ms))
    }

    /// A voice's song ended: the playing one goes on, the one fading out under a crossfade is let go. A stream that ends
    /// well before its end broke instead.
    pub fn phone_completed(&mut self, v: u64) -> Flow {
        if self.phone.voice == Some(v) {
            if self.phone.current().is_some_and(|s| s.stream().is_some()) && self.ended_early(v) {
                return self.voice_failed(v, true);
            }
            return Flow::Over;
        }
        if self.is_fading(v) {
            self.end_fade();
        }
        Flow::Done
    }

    fn is_fading(&self, v: u64) -> bool {
        self.phone.fading.as_ref().is_some_and(|f| f.0 == v)
    }

    fn ended_early(&self, v: u64) -> bool {
        let len = match self.shell.look(v).duration_ms {
            d if d > 0 => d,
            _ => self.shown_duration(),
        };
        len > 0 && self.position_now() < len - EARLY_END_MS
    }

    /// A voice could not be opened, or broke while it played.
    pub fn phone_failed(&mut self, v: u64) -> Flow {
        let Some(o) = self.phone.opened.get(&v) else {
            return Flow::Done;
        };
        let ready = match o.role {
            Role::Asked { .. } => o.ready,
            // (handed over only once ready: if it breaks after taking over, it was playing)
            Role::Next { .. } => true,
            Role::CrossIn { .. } => {
                // (it failed before it sounded: back to the song that still plays)
                if !o.ready && self.phone.voice == Some(v) && self.phone.fading.is_some() && self.abort_crossfade() {
                    self.shell.say_failed();
                    return Flow::Done;
                }
                self.phone.opened.get(&v).is_some_and(|o| o.ready)
            }
        };
        self.voice_failed(v, ready)
    }

    fn voice_failed(&mut self, v: u64, ready: bool) -> Flow {
        if self.phone.voice != Some(v) {
            if self.is_fading(v) {
                self.end_fade();
            } else if self.phone.next.is_some_and(|n| n.0 == v) {
                self.drop_next();
            }
            return Flow::Done;
        }
        let cur = self.phone.current();
        let was_playing = self.shown_playing();
        if let Some(stream) = cur.as_ref().and_then(|c| c.stream()) {
            // (opened once more at its place, a stream with a fresh address)
            if ready && self.phone.retried.as_ref() != Some(stream) {
                self.phone.retried = Some(stream.clone());
                let at = self.position_now();
                if let Some(y) = cur.as_ref().and_then(|c| c.ytm.as_ref()) {
                    self.shell.forget_stream(y);
                }
                self.phone_start(at, was_playing);
                return Flow::Done;
            }
            // (broken again at its place: held there, paused, never skipped)
            if ready || self.phone.retried.as_ref() == Some(stream) {
                let at = self.position_now();
                self.let_go();
                self.hold_at(at);
                self.shell.say_held();
                return Flow::Done;
            }
        }
        // (a shared playlist's YouTube Music song without a stream: the same song from another source)
        if !ready && cur.as_ref().is_some_and(|c| c.ytm.is_some()) && self.mixed.is_active() {
            let id = cur.as_ref().map(|c| c.track_id()).unwrap_or_default();
            if self.shared_failed(&id) {
                return Flow::Done;
            }
        }
        // (a music server found gone while its song was opened: the queue goes on with a song that can play)
        let gone = cur.filter(|c| c.net.is_some() && !self.shell.playable(c));
        let away = gone.is_some();
        if away {
            self.shell.say_unreachable(gone.as_deref());
        } else {
            self.shell.say_failed();
        }
        // (a file that breaks while it plays: on to the next song, unless songs keep failing)
        self.let_go();
        if (ready || away) && was_playing {
            self.phone.failed_in_row += 1;
            if self.phone.failed_in_row < FAIL_MAX {
                return Flow::Over;
            }
        }
        self.stop_here();
        Flow::Done
    }

    /// `t` is the playing song now.
    fn announce(&mut self, t: &Arc<PhoneSong>, at: i64, playing: bool) {
        let track = t.track();
        let now = self.shell.clock();
        let changed = !self.store.with(|s| s.is_on(&track.id));
        if changed {
            self.phone.retried = None;
        }
        self.phone.active = true;
        self.publish();
        let (up, place, repeat) = (self.phone.up_next(), self.phone.context_now(), self.wanted_repeat());
        self.store.update(|s| {
            let duration_ms = track.duration_ms;
            if s.is_on(&track.id) {
                s.track = Some(track);
                s.up_next = Arc::new(up);
            } else {
                s.go_to(track, up);
            }
            s.playback = Playback {
                playing,
                position_ms: at,
                reported_at_ms: now,
                duration_ms,
                seek_mark: s.playback.seek_mark,
                ..Playback::default()
            };
            s.repeat = repeat;
            s.context = place;
            s.output = Output::this_phone();
        });
        self.shell.read_quality(t);
        self.shell.read_gains(&t.uri, true);
        if let Some(n) = self.phone_next_index() {
            self.shell.read_gains(&self.phone.queue[n].uri, false);
        }
        if playing {
            self.tell_ahead();
            self.ensure_ticker();
        }
        self.save(true);
        self.queue_follows_phone();
        self.maybe_extend();
    }

    /// The song is over: `stop` when the sleep timer waited for that. Answers [`Flow::AskEnded`] when it is not known yet
    /// whether another queue goes on.
    pub fn phone_over(&mut self, stop: bool) -> Flow {
        if stop {
            self.drop_next();
            self.stop_here();
            return Flow::Done;
        }
        // (gapless: the next song is playing already)
        if self.adopt_next() {
            return Flow::Done;
        }
        self.drop_next();
        Flow::AskEnded
    }

    /// The song is over and no other queue takes it.
    pub fn phone_go_on(&mut self) {
        let repeat = self.wanted_repeat();
        if repeat == Repeat::One {
            return self.phone_start(0, true);
        }
        let (from, to) = (self.phone.index, self.following(repeat == Repeat::All));
        let lost = self.say_passed(from, to);
        if let Some(i) = to {
            self.phone.index = i;
            return self.phone_start(0, true);
        }
        let last_ytm = self.phone.current().is_some_and(|s| s.ytm.is_some());
        let autoplay = self.shell.flag(AUTOPLAY, true);
        if repeat == Repeat::All || lost {
            // (songs are left, none of them can be played now)
            self.stop_here();
        } else if last_ytm && self.shell.has_radio() && !self.foreign() && (self.phone.is_radio() || autoplay) {
            // (its up-next was asked for when this last song started; still on its way, it plays when it comes)
            self.stop_here();
            self.phone.play_on_radio = true;
            self.maybe_extend();
        } else if !last_ytm && autoplay && self.shell.library_size() > 1 {
            // (autoplay: on with the rest of the library)
            let mut rest: Vec<_> = self.shell.library().into_iter().map(Arc::new).collect();
            if rest.is_empty() {
                self.stop_here();
                return;
            }
            let draws = self.shell.draws(rest.len());
            shuffle(&mut rest, &draws);
            self.phone.index = self.phone.queue.len();
            self.phone.queue_mut().extend(rest);
            self.phone_start(0, true);
        } else {
            self.stop_here();
        }
    }

    /// The queue goes from its `from`-th song on to `to` (None: to none). True, and said, when songs between them are on another
    /// of the user's devices and can't be had: it is not in reach.
    fn say_passed(&self, from: usize, to: Option<usize>) -> bool {
        let queue = &self.phone.queue;
        let to = to.filter(|t| *t > from).unwrap_or(queue.len());
        let gone = queue[(from + 1).min(to)..to].iter().find(|s| s.is_lent());
        if let Some(s) = gone {
            self.shell.say_unreachable(Some(s));
        }
        gone.is_some()
    }

    /// Paused at `at` with no voice: ▶ opens the song there again.
    fn hold_at(&mut self, at: i64) {
        self.phone.retried = None;
        self.rest_at(at);
    }

    pub(crate) fn stop_here(&mut self) {
        self.rest_at(0);
    }

    /// Nothing follows the song that ended: it is not shown as playing any more.
    pub(crate) fn phone_rest_if_over(&mut self) {
        let Some(v) = self.phone.voice.filter(|_| self.phone_owns() && self.shown_playing()) else {
            return;
        };
        let l = self.shell.look(v);
        if !l.playing && l.duration_ms > 0 && l.position_ms >= l.duration_ms - END_SLACK_MS {
            self.stop_here();
        }
    }

    fn rest_at(&mut self, at: i64) {
        self.phone.watch_gen += 1;
        if self.phone_owns() {
            self.show_place(at, Some(false));
        }
        self.save(false);
    }

    fn show_place(&self, at: i64, playing: Option<bool>) {
        let now = self.shell.clock();
        self.store.update(|s| {
            s.playback.playing = playing.unwrap_or(s.playback.playing);
            s.playback.position_ms = at;
            s.playback.reported_at_ms = now;
        });
    }

    /// Pauses at once: headphones pulled out, a call came in.
    pub fn phone_pause_now(&mut self) {
        self.abort_crossfade();
        self.end_fade();
        self.phone.pausing = false;
        if let Some(v) = self.phone.voice {
            if self.shell.look(v).playing {
                self.shell.pause(v);
            }
            self.when_opened(v, false);
            self.full(v);
        }
        self.phone_sync();
    }

    /// ⏸ with the fade it has when the setting asks for one, whatever the setting says.
    pub(crate) fn phone_fade_out(&mut self) {
        self.abort_crossfade();
        match self.phone.voice {
            Some(v) if self.shell.look(v).playing && !self.phone.pausing => {
                self.end_fade();
                self.ramp_out(v);
                self.phone_sync();
            }
            _ => self.phone_pause_now(),
        }
    }

    /// Whether the song asked for plays once it is there; nothing when it is there already.
    fn when_opened(&mut self, v: u64, on: bool) {
        if let Some(Opened {
            role: Role::Asked { play, .. },
            ready: false,
        }) = self.phone.opened.get_mut(&v)
        {
            *play = on;
        }
    }

    /// While the song asked for is not there yet: whether it plays once it is.
    fn still_opening(&self, v: u64) -> Option<bool> {
        match self.phone.opened.get(&v)? {
            Opened {
                role: Role::Asked { play, .. },
                ready: false,
            } => Some(*play),
            _ => None,
        }
    }

    /// Spotify plays: this player stops and gives the focus up.
    pub fn phone_stop_for_other(&mut self) {
        // (the next start of the app shouldn't bring this queue back over it)
        if self.phone_owns() {
            self.shell.keep(vec![Setting::Flag(LQ_ACTIVE, false)]);
        }
        self.phone.active = false;
        if self.phone.voice.is_none() {
            return;
        }
        self.let_go();
        self.phone.resume_on_gain = false;
        self.shell.abandon_focus();
    }

    /// The voice's place and whether it plays go into the state, while a song of this player is the current one.
    pub fn phone_sync(&mut self) {
        if !self.phone_owns() {
            return;
        }
        let now = self.shell.clock();
        match self.phone.voice {
            None => self.show_place(self.position_now(), None),
            Some(v) if let Some(play) = self.still_opening(v) => {
                // (it knows neither its place nor that it is to play)
                self.show_place(self.store.with(|s| s.playback.position_ms), Some(play));
            }
            Some(v) => {
                let l = self.shell.look(v);
                self.show_place(l.position_ms, Some(l.playing && !self.phone.pausing));
                // (a YouTube Music row may not say its length: the stream's own, once it is known)
                if self.shown_duration() <= 0 && self.store.with(|s| s.track.is_some()) {
                    let d = self.shell.look(v).duration_ms;
                    if d > 0 {
                        self.store.update(|s| {
                            if let Some(t) = &mut s.track {
                                t.duration_ms = d;
                                s.playback.duration_ms = d;
                            }
                        });
                    }
                }
            }
        }
        if !self.shown_playing() || now.saturating_sub(self.phone.last_save) > 3000 {
            self.save(false);
        }
    }

    pub fn phone_toggle(&mut self) {
        self.phone.play_on_radio = false;
        // (a pause while the incoming song is still opening pauses the song that sounds)
        if self.shown_playing() {
            self.abort_crossfade();
        }
        let Some(v) = self.phone.voice else {
            let Some(cur) = self.phone.current() else {
                return;
            };
            if !self.shell.playable(&cur) {
                self.shell.say_unreachable(Some(&cur));
                return;
            }
            return self.phone_start(self.position_now(), true);
        };
        if self.still_opening(v) == Some(true) {
            return self.phone_pause_now();
        }
        if self.shell.look(v).playing && !self.phone.pausing {
            self.end_fade();
            // (it fades out, then pauses; it shows as paused at once)
            if self.fade_pause() {
                self.ramp_out(v);
            } else {
                self.shell.pause(v);
            }
        } else if self.shell.request_focus() {
            let soft = self.phone.pausing || self.fade_pause();
            self.phone.pausing = false;
            if soft {
                self.ramp_in(v);
            }
            if !self.shell.look(v).playing {
                self.when_opened(v, true);
                self.shell.start(v);
            }
            self.ensure_ticker();
        }
        self.phone_sync();
    }

    pub fn phone_next(&mut self) {
        if self.phone.queue.is_empty() {
            return;
        }
        self.phone.play_on_radio = false;
        let to = self.following(true);
        if to.is_some() {
            self.say_passed(self.phone.index, to);
        }
        self.go_to(to)
    }

    /// The song at `to` plays; None: none can be had.
    fn go_to(&mut self, to: Option<usize>) {
        let Some(to) = to else {
            let next = self.phone.queue.get(self.phone.index + 1);
            self.shell.say_unreachable(next.map(|s| &**s));
            return;
        };
        self.phone.index = to;
        self.phone_start(0, true)
    }

    /// ⏮: past three seconds back to the start, else the song before.
    pub fn phone_previous(&mut self) {
        if self.phone.queue.is_empty() {
            return;
        }
        if self.position_now() > 3000 {
            self.phone_seek(0);
            return;
        }
        self.phone_previous_track()
    }

    /// The song before, wherever this one is.
    pub fn phone_previous_track(&mut self) {
        let n = self.phone.queue.len();
        if n == 0 {
            return;
        }
        let to = (1..=n)
            .map(|i| (self.phone.index + n - i) % n)
            .find(|&i| self.can_play(i));
        self.go_to(to)
    }

    pub fn phone_seek(&mut self, ms: i64) {
        self.end_fade();
        let v = self.phone.voice;
        if v.is_some() && v == self.phone.unready {
            self.phone.pending_seek = Some(ms);
        }
        if let Some(v) = v {
            self.shell.seek(v, ms);
        }
        let now = self.shell.clock();
        if self.phone_owns() {
            self.store.update(|s| {
                s.playback.position_ms = ms;
                s.playback.reported_at_ms = now;
                s.playback.seek_mark += 1;
            });
        }
        if v.is_some() {
            self.phone_sync();
        }
    }

    /// The level of this player's sound, 0..1.
    pub fn phone_level(&mut self, k: f32) {
        self.phone.level = k.clamp(0.0, 1.0);
        self.phone_apply();
    }

    /// Jumps to the `i`-th of the songs after this one.
    pub fn phone_jump(&mut self, i: i32) {
        let Ok(i) = usize::try_from(i) else { return };
        let to = self.phone.index + 1 + i;
        let Some(s) = self.phone.queue.get(to) else { return };
        if !self.can_play(to) {
            self.shell.say_unreachable(Some(s));
            return;
        }
        self.go_to(Some(to))
    }

    /// Songs of the list that can't be had now, by their ids, and what plays in their places. Not in that of the song playing.
    pub(crate) fn phone_replace(&mut self, songs: &[(String, PhoneSong)]) {
        if !self.phone_owns() {
            return;
        }
        let shell = self.shell.clone();
        let other = |s: &mut Arc<PhoneSong>| {
            let id = s.track_id();
            let new = songs.iter().find(|n| n.0 == id).filter(|_| !shell.playable(s));
            if let Some((_, new)) = new {
                *s = Arc::new(new.clone());
            }
            new.is_some()
        };
        let on = self.phone.index;
        let rows = self.phone.queue_mut().iter_mut().enumerate();
        if rows
            .filter(|(i, _)| *i != on)
            .filter_map(|(_, s)| other(s).then_some(()))
            .count()
            == 0
        {
            return;
        }
        Arc::make_mut(&mut self.phone.original).iter_mut().for_each(|s| {
            other(s);
        });
        self.show_list(false);
        self.save(true);
        self.phone_queue_changed();
    }

    /// An album's picture is another one now.
    pub fn phone_art_changed(&mut self, album_key: &str, art: &str) {
        let anew = |s: &mut Arc<PhoneSong>| {
            if s.album_key == album_key {
                Arc::make_mut(s).art = art.to_owned();
            }
        };
        self.phone.queue_mut().iter_mut().for_each(anew);
        Arc::make_mut(&mut self.phone.original).iter_mut().for_each(anew);
        self.publish();
        let (true, Some(cur)) = (self.phone_owns(), self.phone.current()) else {
            return;
        };
        let mine = cur.album_key == album_key;
        let (track, up) = (cur.track(), Arc::new(self.phone.up_next()));
        self.store.update(|s| {
            if mine {
                s.track = Some(track);
            }
            s.up_next = up;
        });
        if mine {
            self.shell.art_changed(&cur);
        }
    }

    pub(crate) fn let_go(&mut self) {
        self.end_fade();
        self.drop_next();
        self.phone.no_fade_from = None;
        self.phone.pausing = false;
        if let Some(v) = self.phone.voice.take() {
            self.release(v);
        }
    }

    fn release(&mut self, v: u64) {
        self.phone.opened.remove(&v);
        self.shell.release(v);
    }

    // ---- the sound: gains, fades, gapless, crossfade

    fn fade_pause(&self) -> bool {
        pause_fade_ms(&*self.shell) > 0
    }

    fn crossfade_ms(&self) -> i64 {
        i64::from(crossfade_ms(&*self.shell))
    }

    /// The levels of the playing voice and of the one fading out under it.
    pub fn phone_apply(&self) {
        if let (Some(v), Some(s)) = (self.phone.voice, self.phone.queue.get(self.phone.index)) {
            self.shell.level(v, &s.uri, self.phone.level);
        }
        if let Some((v, uri)) = &self.phone.fading {
            self.shell.level(*v, uri, self.phone.level);
        }
    }

    /// At its own level again, whatever fade it was in.
    fn full(&self, v: u64) {
        self.shell.fade(v, Curve::Smooth, None, 1.0, 0);
    }

    /// A sound setting changed.
    pub fn phone_sound_changed(&self) {
        if let Some(s) = self.phone.current() {
            self.shell.read_gains(&s.uri, true);
        }
        self.phone_apply();
    }

    /// The song that follows the playing one by itself; None when there is none to start early: repeat-one starts the song
    /// again, the sleep timer stops after this one, and what comes after the list is picked when it has run out.
    pub fn phone_next_index(&self) -> Option<usize> {
        if self.phone.queue.is_empty() || self.holds_next() {
            return None;
        }
        let of_queue = self.phone_place().is_some_and(|p| self.mixed.playing(&p.1));
        match self.wanted_repeat() {
            Repeat::One => None,
            _ if of_queue => self.following(false).filter(|i| self.mixed.follows(*i, &self.book)),
            r => self.following(r == Repeat::All),
        }
    }

    /// Gapless: once a song plays, the next one is opened and handed over to start the moment this one ends.
    fn prepare_next(&mut self) {
        self.drop_next();
        let Some(cur) = self.phone.voice else { return };
        if !self.shell.flag("gapless", true) || self.crossfade_ms() > 0 {
            return;
        }
        let Some(i) = self.phone_next_index().filter(|i| *i != self.phone.index) else {
            return;
        };
        let s = self.phone.queue[i].clone();
        let v = self.phone.voice_id();
        if !self.shell.open(v, &s) {
            return;
        }
        self.phone.next = Some((v, i, false));
        self.shell.level(v, &s.uri, self.phone.level);
        self.prepare(v, Role::Next { after: cur }, 0, false);
    }

    /// Forgets the prepared next song.
    fn drop_next(&mut self) {
        let Some((n, _, handed)) = self.phone.next.take() else {
            return;
        };
        if handed && let Some(v) = self.phone.voice {
            self.shell.follow(v, None);
        }
        self.release(n);
    }

    /// The queue or the repeat mode changed: the song prepared to follow may be the wrong one now.
    pub fn phone_queue_changed(&mut self) {
        if self.phone.voice.is_none() {
            return;
        }
        self.prepare_next();
        self.tell_ahead();
    }

    /// The playing song ended and the prepared one took over: it is the playing one now.
    fn adopt_next(&mut self) -> bool {
        let Some((n, i, true)) = self.phone.next else {
            return false;
        };
        if self.phone_next_index() != Some(i) {
            return false;
        }
        self.say_passed(self.phone.index, Some(i));
        let old = self.phone.voice.replace(n);
        self.phone.index = i;
        self.phone.next = None;
        if let Some(old) = old {
            self.release(old);
        }
        // (the watch hands over a song that never said it ended: the next one does not sound yet)
        if !self.shell.look(n).playing {
            self.shell.start(n);
        }
        let t = self.phone.queue[i].clone();
        self.announce(&t, 0, true);
        self.phone_apply();
        self.phone_sync();
        self.phone.watch_gen += 1;
        self.watch(self.phone.watch_gen, n, -1, 0);
        self.prepare_next();
        true
    }

    fn ensure_ticker(&mut self) {
        if !self.phone.ticking {
            self.phone.ticking = true;
            self.later(TICK_MS, Due::Tick);
        }
    }

    pub(crate) fn tick(&mut self) {
        // (the state says playing from the moment a song is asked for, before its file answers)
        if !self.phone_owns() || self.phone.voice.is_none() || !self.shown_playing() {
            self.phone.ticking = false;
            return;
        }
        self.phone_crossfade_tick();
        self.later(TICK_MS, Due::Tick);
    }

    /// Crossfade: near the end of the playing song the next one starts.
    fn phone_crossfade_tick(&mut self) {
        let Some(v) = self.phone.voice else { return };
        let p = &self.phone;
        if p.fading.is_some() || p.pausing || !self.phone_owns() || p.no_fade_from == Some(v) {
            return;
        }
        let xf = self.crossfade_ms();
        if xf <= 0 {
            return;
        }
        let l = self.shell.look(v);
        // (short songs: at most a third of the song fades)
        let len = xf.min(l.duration_ms / 3);
        let left = l.duration_ms - l.position_ms;
        if !l.playing || l.duration_ms <= 0 || len < 1000 || left > len {
            return;
        }
        if let Some(i) = self.phone_next_index().filter(|i| *i != self.phone.index) {
            self.begin_crossfade(v, i, i32::try_from(left.max(500)).unwrap_or(i32::MAX));
        }
    }

    fn begin_crossfade(&mut self, old: u64, to: usize, len: i32) {
        let t = self.phone.queue[to].clone();
        let n = self.phone.voice_id();
        // (a next song that can't be opened is not tried again every tick)
        if !self.shell.open(n, &t) {
            self.phone.no_fade_from = Some(old);
            return;
        }
        self.drop_next();
        let from = self.phone.current();
        self.phone.fading = Some((old, from.as_ref().map(|s| s.uri.clone()).unwrap_or_default()));
        self.phone.cross_from = from;
        self.phone.cross_ready = false;
        self.phone.voice = Some(n);
        self.say_passed(self.phone.index, Some(to));
        self.phone.index = to;
        self.phone_apply();
        self.phone.fade_gen += 1;
        self.phone.watch_gen += 1;
        let role = Role::CrossIn {
            old,
            len,
            fade: self.phone.fade_gen,
            watch: self.phone.watch_gen,
        };
        self.announce(&t, 0, true);
        self.prepare(n, role, 0, false);
    }

    /// A crossfade whose incoming song has not started yet is undone: the song that still sounds is the playing one again,
    /// at its own level and place, and ends the normal way. False when there is nothing to undo.
    fn abort_crossfade(&mut self) -> bool {
        if self.phone.cross_ready {
            return false;
        }
        let Some((old, _)) = self.phone.fading.take() else {
            return false;
        };
        self.phone.fade_gen += 1;
        let from = self.phone.cross_from.take();
        let back = from.and_then(|f| self.phone.queue.iter().position(|s| *s == f));
        let Some(back) = back else {
            // (the queue changed under the fade and the old song is not in it any more: it stops, the new one stays)
            self.release(old);
            return false;
        };
        let n = self.phone.voice.replace(old);
        self.phone.index = back;
        self.phone.no_fade_from = Some(old);
        if let Some(n) = n {
            self.release(n);
        }
        let l = self.shell.look(old);
        let t = self.phone.queue[back].clone();
        self.announce(&t, l.position_ms, l.playing);
        self.phone_apply();
        self.phone.watch_gen += 1;
        self.watch(self.phone.watch_gen, old, -1, 0);
        self.phone_sync();
        true
    }

    pub(crate) fn fade_over(&mut self, generation: u32) {
        if generation == self.phone.fade_gen {
            self.end_fade();
        }
    }

    /// The old song is gone (faded out, ended, or the user moved on); the new one is at full level.
    fn end_fade(&mut self) {
        self.phone.fade_gen += 1;
        let Some((old, _)) = self.phone.fading.take() else {
            return;
        };
        self.phone.cross_from = None;
        self.phone.cross_ready = false;
        self.release(old);
        if !self.phone.pausing
            && let Some(v) = self.phone.voice
        {
            self.full(v);
        }
    }

    fn ramp_in(&mut self, v: u64) {
        self.phone.ramp_gen += 1;
        self.shell.fade(v, Curve::Smooth, Some(0.0), 1.0, PAUSE_FADE_MS);
    }

    /// Down over the fade's time, then paused; it counts as paused at once.
    fn ramp_out(&mut self, v: u64) {
        self.phone.pausing = true;
        self.phone.ramp_gen += 1;
        self.shell.fade(v, Curve::Smooth, None, 0.0, PAUSE_FADE_MS);
        let generation = self.phone.ramp_gen;
        self.later(i64::from(PAUSE_FADE_MS), Due::FadedOut { v, generation });
    }

    pub(crate) fn faded_out(&mut self, v: u64, generation: u32) {
        if self.phone.voice != Some(v) || !self.phone.pausing || generation != self.phone.ramp_gen {
            return;
        }
        self.phone.pausing = false;
        if self.shell.look(v).playing {
            self.shell.pause(v);
        }
        self.full(v);
        self.phone_sync();
    }

    // ---- focus and pulled-out headphones

    pub fn phone_focus(&mut self, change: Focus) {
        if !self.phone_owns() {
            return;
        }
        let resume_on = self.shell.flag("resume_after_focus", true);
        match focus_action(change, self.shown_playing(), self.phone.resume_on_gain, resume_on) {
            Some(FocusAction::Pause) => {
                self.pauses();
                self.phone_pause_now();
                self.phone.resume_on_gain = change == Focus::LossTransient;
                if change == Focus::Loss {
                    self.phone.lost = Some(self.moment());
                    self.back_soon();
                }
            }
            Some(FocusAction::Resume) => {
                self.phone.resume_on_gain = false;
                self.phone_toggle();
            }
            None if change == Focus::Loss => self.phone.resume_on_gain = false,
            None => {}
        }
    }

    /// A Spotify song of the app's own started late, over this player's, and was paused again. On Android its sound took
    /// the audio focus: this player's song, the last one asked for, plays on.
    pub(crate) fn phone_undisturbed(&mut self) {
        self.phone.hushed = Some(self.moment());
        self.back_soon();
    }

    /// The two are told in either order.
    fn back_soon(&mut self) {
        let both = self.phone.lost.zip(self.phone.hushed);
        if both.is_some_and(|(lost, hushed)| lost.near(hushed)) {
            self.later(BACK_MS, Due::TakeBack);
        } else if self.phone.late_look_at.is_none() {
            self.look_late();
        }
    }

    pub(crate) fn take_back(&mut self) {
        let Some(lost) = self.phone.lost.take() else { return };
        // (longer than BACK_MS after it only where the app is late again)
        let waited = self.shell.clock() - lost.clock;
        if waited < SAME_SOUND_MOST_MS + BACK_MS && self.phone_owns() && !self.shown_playing() {
            self.phone_toggle();
        }
    }

    fn moment(&self) -> Moment {
        let clock = self.shell.clock();
        // (a look that is due and has not come: the app is this late just now)
        let now = self.phone.late_look_at.map_or(0, |at| (clock - at).max(0));
        Moment {
            clock,
            own: clock - self.phone.late - now,
        }
    }

    fn look_late(&mut self) {
        self.phone.late_look_at = Some(self.shell.clock() + LATE_LOOK_MS);
        self.later(LATE_LOOK_MS, Due::LateLook);
    }

    /// A timer comes on the thread the focus's word and the page's come on: as late as it is, so are they.
    pub(crate) fn late_look(&mut self) {
        let now = self.moment();
        (self.phone.late, self.phone.late_look_at) = (now.clock - now.own, None);
        if [self.phone.lost, self.phone.hushed]
            .into_iter()
            .flatten()
            .any(|m| m.near(now))
        {
            self.look_late();
        }
    }

    /// Headphones pulled out: the song shouldn't come out of the speaker.
    pub fn phone_unplugged(&mut self) {
        if self.shell.flag("pause_on_unplug", true) && self.phone_owns() && self.shown_playing() {
            self.phone.resume_on_gain = false;
            self.pauses();
            self.phone_pause_now();
        }
    }

    /// The song plays on another device from now on: it stops here, and whatever it waited for to go on here (the end of a
    /// call, of the preview feed) does not start it again.
    pub fn phone_given_away(&mut self) {
        self.phone_pause_now();
        self.phone_stays_silent();
        self.stay_aside();
    }

    /// Another device plays now: the end of a call does not start this one's song again.
    pub fn phone_stays_silent(&mut self) {
        self.phone.resume_on_gain = false;
        (self.phone.lost, self.phone.hushed) = (None, None);
    }

    // ---- the queue kept across restarts

    /// Keeps where the queue is, and with `full` the queue.
    pub fn save(&mut self, full: bool) {
        // (a remote shows another device's place)
        if self.phone.queue.is_empty() || !self.phone_owns() || self.book.host.remote() {
            return;
        }
        self.phone.last_save = self.shell.clock();
        let p = &self.phone;
        let mut l = vec![
            Setting::Long(LQ_POS, self.position_now()),
            Setting::Flag(LQ_ACTIVE, true),
        ];
        if full {
            let shuffled = self.store.with(|s| s.shuffle);
            // (each around the song that plays, which stands elsewhere in the order the list was picked in)
            let around = |at: usize| at.saturating_sub(KEPT_MAX / 4);
            let from = around(p.index);
            let picked: &[_] = if shuffled { &p.original } else { &[] };
            let now = &p.queue[p.index.min(p.queue.len() - 1)];
            let first = around(picked.iter().position(|s| s == now).unwrap_or(0));
            let kept = [(&p.queue[..], from), (picked, first)];
            let kept = kept.iter().flat_map(|(l, from)| l.iter().skip(*from).take(KEPT_MAX));
            let ytm = ytm_list(kept, &p.auto);
            l.extend([
                Setting::Text(LQ_IDS, Some(id_list(&p.queue, from))),
                Setting::Int(LQ_INDEX, i32::try_from(p.index - from).unwrap_or(0)),
                Setting::Text(LQ_ORIG, Some(id_list(picked, first))),
                Setting::Text(LQ_YTM, Some(ytm)),
                Setting::Flag(LQ_SHUFFLE, shuffled),
                Setting::Text(LQ_SRC, p.source.uri.clone()),
                Setting::Text(LQ_SRC_TITLE, Some(p.source.name.clone())),
            ]);
        }
        self.shell.keep(l);
    }

    /// Once the library is read: with nothing playing yet and this player the last one that played, its queue is back,
    /// paused.
    pub fn phone_restore(&mut self) {
        let busy = self.store.with(|s| s.track.is_some() || s.playback.playing);
        if busy || !self.phone.queue.is_empty() || !self.shell.flag(LQ_ACTIVE, false) {
            return;
        }
        let ytm = ytm_of(self.shell.text(LQ_YTM).as_deref());
        let (ids, picked) = (
            tokens(self.shell.text(LQ_IDS).as_deref()),
            tokens(self.shell.text(LQ_ORIG).as_deref()),
        );
        let (mut files, mut net) = (Vec::new(), Vec::new());
        for t in ids.iter().chain(&picked) {
            match t {
                Kept::File(i) => files.push(*i),
                Kept::Net(n) => net.push(n.clone()),
                Kept::Ytm(_) => {}
            }
        }
        let mut found = HashMap::new();
        for s in self.shell.find(files, net) {
            let key = s.net.clone().map_or(Kept::File(s.id), Kept::Net);
            found.insert(key, Arc::new(s));
        }
        let songs = |l: &[Kept]| -> Vec<Arc<PhoneSong>> {
            let one = |t: &Kept| match t {
                Kept::Ytm(v) => ytm.get(v).map(|s| s.0.clone()),
                t => found.get(t).cloned(),
            };
            l.iter().filter_map(one).collect()
        };
        let q = Arc::new(songs(&ids));
        if q.is_empty() {
            return;
        }
        let picked = songs(&picked);
        // (the kept place counts the songs that are gone too: here it is counted in those that are left. The song it
        // was on gone as well: the one after it, from its start)
        let was = usize::try_from(self.shell.int(LQ_INDEX, 0))
            .unwrap_or(0)
            .min(ids.len() - 1);
        let i = songs(&ids[..was]).len().min(q.len() - 1);
        let t = q[i].clone();
        let pos = if songs(&ids[was..=was]).is_empty() {
            0
        } else {
            self.shell.long(LQ_POS, 0).max(0)
        };
        let title = self.shell.text(LQ_SRC_TITLE).unwrap_or_default();
        self.phone.new_list();
        self.phone.auto = ytm.iter().filter(|(_, s)| s.1).map(|(v, _)| v.clone()).collect();
        self.phone.source = context_of(self.shell.text(LQ_SRC).as_deref(), &title, &t.art, q.len());
        self.phone.original = if picked.is_empty() { q.clone() } else { Arc::new(picked) };
        self.phone.queue = q;
        self.phone.index = i;
        let shuffled = self.shell.flag(LQ_SHUFFLE, false);
        self.store.update(|s| s.shuffle = shuffled);
        let at_end = t.duration_ms > 0 && pos >= t.duration_ms - 1000;
        self.announce(&t, if at_end { 0 } else { pos }, false);
    }

    /// The codec of a song, read off the main thread.
    pub fn phone_quality(&mut self, track_id: &str, q: Option<crate::state::Quality>) {
        self.store.update(|s| {
            if s.is_on(track_id) {
                s.quality = q;
            }
        });
    }
}
