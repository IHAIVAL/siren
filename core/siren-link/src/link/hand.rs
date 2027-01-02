//! What plays, on its way from one device to another, and this device as another's remote.

use super::{
    BEFORE_MS, Before, Came, Desk, Due, GOT_MS, HEAR_EVERY_MS, HELD_MS, Handing, Held, KEEP_MS, LATE_MS, LOOK_AGAIN_MS,
    MOVE_MS, NO_WORD_MS, Note, QUIET_MS, Remote, START_MS, STATE_EVERY_MS, STATE_SOON_MS, Sent, Starting, TAKEN,
    UNSURE_MS, VOLUME_MINE_MS, VOLUME_MS, Volume, WENT_ON_MS, WentOn, Why, named, new_id, one_of,
};
use crate::find::{self, AHEAD, Found, Row, Rows, Sought};
use crate::here::{Play, Press, Queue};
use crate::hub::Heard;
use crate::session::{self, ALL, BEFORE, List, SharedQueue, repeat_of};
use crate::wire::{MAX_SONGS, Owner, Peer, STATE_NEXT, Session, Song, Stamp};
use siren_play::host::Far;
use siren_play::spotify;
use siren_play::state::{Output, Repeat, State};
use siren_play::{Order, RADIO_PREFIX, Stand, places_in};
use siren_sync::entry::{Entry, LOCAL, Playlist, SPOTIFY, of_server};
use std::collections::HashSet;
use std::sync::Arc;
use std::sync::atomic::Ordering::*;

/// Where the `index`-th of `songs` stands to play first over there; `shuffled`: in front, the others in a random order after
/// it (the other device plays them as they come), and of each its place before.
fn started_at<T>(songs: &mut [T], index: i32, shuffled: bool) -> (usize, Vec<usize>) {
    let at = usize::try_from(index).unwrap_or(0).min(songs.len().saturating_sub(1));
    if !shuffled || songs.is_empty() {
        return (at, Vec::new());
    }
    let n = songs.len();
    let mut was: Vec<usize> = (0..n).collect();
    let mut swap = |a: usize, b: usize| {
        songs.swap(a, b);
        was.swap(a, b);
    };
    swap(0, at);
    for i in (2..n).rev() {
        swap(i, 1 + one_of(i));
    }
    (0, was)
}

/// The ids of the songs that come next in `queue` after the `index`-th, from its start again at its end.
fn next_of<T>(queue: &[T], index: usize, id: impl Fn(&T) -> Option<String>) -> Vec<String> {
    let after = (1..queue.len()).take(AHEAD).map(|i| (index + i) % queue.len());
    after.filter_map(|i| id(&queue[i])).collect()
}

/// What `cmd` says of something wanted on or off; 0, by an older Siren: the other way than it is.
fn yes(on: bool) -> i64 {
    if on { 1 } else { 2 }
}

/// And of a repeat mode.
fn repeat_arg(r: Repeat) -> i64 {
    match r {
        Repeat::Off => 1,
        Repeat::All => 2,
        Repeat::One => 3,
    }
}

/// `cmd`'s for a button of another Siren's Spotify player.
pub(super) fn button(b: spotify::Press) -> (&'static str, i64) {
    use spotify::Press::*;
    match b {
        Play => ("toggle", 1),
        Pause => ("toggle", 2),
        Next => ("next", 0),
        Previous => ("prev", 1),
        Seek(ms) => ("seek", ms),
        Shuffle(on) => ("shuffle", yes(on)),
        Repeat(r) => ("repeat", repeat_arg(r)),
        Volume(pct) => ("volume", i64::from(pct)),
    }
}

impl Desk {
    // ---- what plays here

    pub(super) fn state_changed(&mut self) {
        let playing = self.me.store.with(|s| s.playback.playing);
        if playing != self.was_playing {
            self.was_playing = playing;
            if playing {
                self.wake();
            }
        }
        self.begins();
        self.tell_of_me();
        self.started();
        self.song_changed();
        self.started_here();
        if self.watchers.is_empty() {
            return;
        }
        let own = self.me.shell.spotify_quality();
        let sent = self.me.store.with(|st| Sent::of(st, own));
        if sent != self.sent {
            self.sent = sent;
            self.later(Due::PushState, STATE_SOON_MS);
        }
    }

    pub(super) fn push_state(&mut self) {
        self.cancel(Due::PushState);
        if self.hub.is_none() || self.watchers.is_empty() {
            return;
        }
        if let Some(s) = self.current((STATE_NEXT + 1, 0)) {
            let own = self.me.shell.spotify_quality();
            let stand_in = match self.me.here.queue() {
                Queue::Shared { stand_in, .. } => stand_in,
                _ => None,
            };
            let s = self
                .me
                .store
                .with(|st| session::with_quality(s, st, own, stand_in.as_deref()));
            let volume = self.volume();
            self.sent_volume = volume;
            self.cancel(Due::PushVolume);
            let s = Session { volume, ..s };
            self.rev += 1;
            for w in self.watchers.clone() {
                let stamp = Stamp {
                    boot: self.boot.clone(),
                    rev: self.rev,
                    ack: self.carried_out.get(&w).copied().unwrap_or(0),
                };
                self.talk(|h, now| h.state(&w, &s, &stamp, now));
            }
        }
        // (the time runs on by itself over there; once in a while it is put right)
        self.later(Due::PushState, STATE_EVERY_MS);
    }

    /// How loud what plays is: here, or on the device this one is the remote of.
    fn volume(&self) -> i32 {
        match &self.remote {
            Some(r) => r.volume.shown,
            None => self.me.shell.volume().clamp(-1, 100),
        }
    }

    /// While it is moved the remotes hear of it now and then, and as it is in the end.
    pub(super) fn volume_changed(&mut self) {
        if !self.watchers.is_empty() && !self.timers.contains_key(&Due::PushVolume) {
            self.later(Due::PushVolume, VOLUME_MS);
        }
    }

    pub(super) fn push_volume(&mut self) {
        if self.volume() != self.sent_volume {
            self.push_state();
        }
    }

    /// What plays here as a session, its queue cut as by [`session::window`]; while this device is a remote, the other device's
    /// as last heard.
    pub(super) fn current(&self, cut: (usize, usize)) -> Option<Session> {
        let now = self.me.times();
        if let Some(r) = &self.remote {
            return r.last.as_ref().map(|s| s.moved_to(now.wall));
        }
        let queue = self.me.here.queue();
        let s = self.me.store.with(|st| match &queue {
            Queue::Shared {
                queue,
                index,
                playlist,
                picked,
                ..
            } => {
                let q = SharedQueue {
                    queue,
                    index: *index,
                    picked: if st.shuffle { picked } else { &[] },
                    of: if playlist.is_empty() {
                        List::Place(&st.context)
                    } else {
                        List::Playlist {
                            id: playlist,
                            name: &st.context.name,
                            art: st.context.art.clone(),
                        }
                    },
                };
                session::mixed(&q, st, cut, now)
            }
            Queue::Phone {
                queue,
                index,
                picked,
                radio,
            } => {
                let picked = Some(picked).filter(|p| st.shuffle && p.len() == queue.len());
                let picked = picked.and_then(|p| places_in(queue, p)).unwrap_or_default();
                session::device(queue, &picked, *index, st, *radio, cut, now)
            }
            Queue::Spotify => {
                let s = session::spotify(st, cut.0 - 1, now)?;
                Some(if cut == ALL {
                    session::with_list(s, &self.me.here.spotify_list())
                } else {
                    s
                })
            }
        })?;
        Some(Session {
            id: self.session_id(),
            ..s
        })
    }

    /// The name of what plays here: a new one for every list that is started, and its own for what was handed over.
    fn session_id(&self) -> String {
        let lists = self.me.here.lists();
        match &self.session {
            Some((id, at)) if *at == lists => id.clone(),
            _ => format!("{}.{lists}", self.boot),
        }
    }

    // ---- handing over

    /// `s` goes to `to`: it answers "got" at once, and only then does this device stop.
    pub(super) fn send(&mut self, to: Peer, s: Session, why: Why) {
        if self.hub.is_none() {
            return;
        }
        let (session, s) = self.first_part(s);
        let (hid, id) = (new_id(), to.id.clone());
        self.unsure = None;
        self.handing = Some(Handing {
            hid: hid.clone(),
            to,
            session,
            why,
            starts: self.me.here.starts(),
            song: self.song_here(),
            new_way: false,
        });
        let watch = matches!(why, Why::Picked | Why::Play);
        if self.talk(|h, now| h.take(&id, &s, why == Why::Back, &hid, watch, now)) == Some(true) {
            self.later(Due::HandFailed, GOT_MS);
            self.wake();
        } else {
            self.later(Due::HandFailed, 0);
        }
    }

    fn song_here(&self) -> Option<String> {
        self.me.store.with(|s| s.track.as_ref().map(|t| t.id.clone()))
    }

    /// `to` has the song: nothing plays here any more. This device becomes its remote when it was picked here.
    fn handed(&mut self, to: Peer, s: Session, why: Why) {
        // (the song that came here is on its way again, as someone wanted)
        self.came_out(true);
        self.went_on = None;
        self.me.here.empty();
        // (the remotes of this device follow the song there)
        for w in std::mem::take(&mut self.watchers) {
            if w != to.id {
                self.talk(|hub, now| hub.hand_to(&w, &to.id, true, now));
            }
        }
        if why == Why::Picked {
            self.begin_remote(to, Some(s));
        }
    }

    /// The other device has the song; `tells`: it will say whether that plays there.
    fn answered(&mut self, mut h: Handing, tells: bool) {
        if matches!(h.why, Why::Picked | Why::Play) {
            self.say_cut(&h.session, tells);
        }
        if h.why != Why::Play {
            let on = self.me.here.starts() != h.starts || self.remote.is_some();
            if on {
                self.keeps_own(&h);
                return;
            }
            let s = h.session.clone();
            // (taken back, it goes on from where it is now)
            h.session = Session {
                at_ms: 0,
                ..s.moved_to(self.me.shell.wall())
            };
            self.handed(h.to.clone(), s, h.why);
            h.starts = self.me.here.starts();
        }
        if tells {
            self.gave = Some(h);
            self.later(Due::NoWord, NO_WORD_MS);
        }
        self.follow();
    }

    /// Something was started here while the other device was asked to take the song before: that stays, and the old one is not
    /// to sound over there either, unless its user asked for it.
    fn keeps_own(&mut self, h: &Handing) {
        let to = &h.to.id;
        if h.why == Why::Back {
            self.watchers.retain(|w| w != to);
            return;
        }
        self.talk(|hub, now| hub.cmd(to, "yield", 0, 0, now));
        self.is_to_stop(to);
        if h.why == Why::Picked {
            self.talk(|hub, now| hub.watch(to, false, now));
        }
    }

    /// No answer: nothing changed here, it plays on.
    pub(super) fn hand_failed(&mut self) {
        let Some(h) = self.handing.take() else { return };
        let name = h.to.name.clone();
        match h.why {
            Why::Play => {
                self.me.shell.log(format!(
                    "link pick {}: no answer from {}",
                    h.session.told(),
                    tag(&h.to.id)
                ));
                if self.controls(&h.to.id) {
                    self.me.shell.say(Note::NotThere(name));
                }
                return;
            }
            // (said on the remote that asked)
            Why::Sent => {}
            Why::Picked | Why::Back => self.me.shell.say(Note::HandFailed(name)),
        }
        self.unsure = Some(h);
        self.later(Due::Unsure, UNSURE_MS);
        self.came_after_all();
        self.follow();
    }

    /// The song did get to the other device, and only its answer was lost with the way: back in reach it plays it, and it
    /// plays here too. The hand-over is finished. Whatever else was done here or there meanwhile, both stay as they are.
    pub(super) fn came_after_all(&mut self) {
        let there = |h: &Handing| {
            let p = self.peers.iter().find(|p| p.id == h.to.id);
            h.new_way && p.is_some_and(|p| p.playing && p.title == h.session.current().title)
        };
        if !self.unsure.as_ref().is_some_and(there) {
            return;
        }
        let Some(h) = self.unsure.take() else { return };
        if self.me.here.starts() == h.starts && self.song_here() == h.song && self.sounds_here() {
            self.handed(h.to, h.session, h.why);
        }
    }

    /// The other device can't play what it was given: it plays on here, if nothing else was done since.
    fn came_back(&mut self, h: Handing) {
        let controls = self.controls(&h.to.id);
        if h.why == Why::Play {
            let what = h.session.told();
            self.me
                .shell
                .log(format!("link pick {what}: {} says it can't play it", tag(&h.to.id)));
            if controls {
                self.me.shell.say(self.why_not(h));
            }
            return;
        }
        let as_it_was = if h.why == Why::Picked {
            controls
        } else {
            self.remote.is_none()
        };
        if as_it_was && self.me.here.starts() == h.starts {
            self.end_remote(true);
            self.start_here(h.session, false, None, None);
            self.me.shell.say(Note::CameBack(h.to.name));
        }
    }

    /// A device that says how it went said nothing. In reach and without a song it can't have started it; out of reach it is a
    /// lost remote's matter.
    pub(super) fn no_word(&mut self) {
        let Some(h) = self.gave.take() else { return };
        if self.peer(&h.to.id).is_some_and(|p| p.title.is_empty()) {
            self.came_back(h);
        }
    }

    /// This device is the remote of `id`, and that is in reach.
    /// Why the song picked here did not start there: the device that has its file is away, or the other one can't play it.
    fn why_not(&self, h: Handing) -> Note {
        let x = h.session.current();
        let owner = h.session.owner_of(x);
        let a_third = owner != self.me.my_id && owner != h.to.id;
        if x.src == LOCAL && !of_server(&x.id) && a_third && !self.me.lanes.is_there(owner) {
            return Note::AwayThere(owner.to_owned());
        }
        Note::NotThere(h.to.name)
    }

    fn controls(&self, id: &str) -> bool {
        self.remote.as_ref().is_some_and(|r| r.peer.id == id && !r.lost)
    }

    pub(super) fn hand(&mut self, to: Peer) {
        if self.hub.is_none() {
            return;
        }
        self.by_hand();
        if self.remote.is_some() {
            self.move_to(to);
            return;
        }
        self.forget_remote();
        self.hand_on(to, Why::Picked);
        self.tell_of_me();
    }

    pub(super) fn attach(&mut self, to: Peer) {
        self.by_hand();
        self.switch_to(to);
        if let Some(r) = &mut self.remote {
            r.by_itself = false;
        }
    }

    /// The remote of `to`, of whichever it was before.
    pub(super) fn switch_to(&mut self, to: Peer) {
        self.forget_remote();
        self.moving = None;
        self.cancel(Due::MoveFailed);
        if let Some(r) = self.remote.as_mut().filter(|r| r.peer.id != to.id) {
            let (id, lost) = (r.peer.id.clone(), r.lost);
            // (what was heard of that one is not of this one)
            (r.last, r.shown) = (None, None);
            if !lost {
                self.talk(|h, now| h.watch(&id, false, now));
            }
        } else if self.remote.is_none() {
            self.keep_own(&to);
        }
        self.begin_remote(to, None);
    }

    // ---- what the others say

    pub(super) fn heard(&mut self, h: Heard) {
        match h {
            Heard::Take {
                from,
                session,
                back,
                hid,
                watch,
            } => {
                // (both were picked on each other at once: neither gets an answer, and each plays its own song on)
                let crosses = |h: &Handing| h.to.id == from.id && h.why != Why::Play;
                if !back && self.handing.as_ref().is_some_and(crosses) {
                    return;
                }
                let far = self.watchers.contains(&from.id);
                let came = (from.went && !hid.is_empty()).then(|| Came {
                    from: from.clone(),
                    hid: hid.clone(),
                    starts: self.me.here.starts(),
                    pauses: self.me.here.pauses(),
                    far,
                    back: back && self.is_remote_of(&from.id),
                    others: self.watchers.clone(),
                    tried: None,
                });
                // (answered at once, before anything starts: the sender stops on it)
                if !hid.is_empty() {
                    self.talk(|h, now| h.got(&from.id, &hid, now));
                    if self.taken.contains(&hid) {
                        return;
                    }
                    self.taken.push_back(hid);
                    if self.taken.len() > TAKEN {
                        self.taken.pop_front();
                    }
                }
                if !back {
                    self.end_remote(true);
                } else if self.is_remote_of(&from.id) {
                    self.end_remote(false);
                }
                // (what waited here to go to another device is of no use now)
                self.handing = None;
                self.cancel(Due::HandFailed);
                if watch {
                    self.watched_by(from.id.clone());
                }
                let asked = came.as_ref().is_some_and(|c| c.back);
                if asked {
                    self.say_cut(&session, true);
                }
                self.start_here(session, far, came, Some(&from.id));
                self.wake();
            }
            Heard::Got { from, hid } => {
                let of_it = |h: &mut Handing| h.hid == hid && h.to.id == from.id;
                let waits = self.handing.take_if(of_it);
                if waits.is_some() {
                    self.cancel(Due::HandFailed);
                }
                // (or later than it was waited for)
                if let Some(h) = waits.or_else(|| self.unsure.take_if(of_it)) {
                    self.answered(h, from.went);
                }
            }
            Heard::Went { from, hid, ok } => {
                if let Some(h) = self.gave.take_if(|h| h.hid == hid && h.to.id == from.id) {
                    self.cancel(Due::NoWord);
                    if !ok {
                        self.came_back(h);
                    }
                }
            }
            Heard::Hand { from, to, done: true } => {
                if self.is_remote_of(&from.id) {
                    self.followed(&to);
                }
            }
            // (a remote of this device picked `to`: what plays here goes there, and that remote follows it)
            Heard::Hand { from, to, .. } => {
                if self.watchers.contains(&from.id)
                    && let Some(target) = self.peer(&to)
                {
                    let back = to == from.id;
                    self.hand_on(target, if back { Why::Back } else { Why::Sent });
                }
            }
            Heard::State { from, session, stamp } => {
                if self.is_remote_of(&from.id) {
                    self.state_came(from, session, stamp);
                }
            }
            Heard::Ask { from, q, at, n } => self.asked_for(&from.id, &q, at, n),
            Heard::Songs { from, piece } => self.songs_came(&from.id, piece),
            Heard::Watch { from, on: true } => {
                let back = self
                    .sent_back
                    .as_ref()
                    .filter(|(to, at)| *to != from.id && self.me.shell.clock() - at <= LATE_MS && !self.sounds_here());
                if let Some(to) = back.map(|(to, _)| to.clone()) {
                    // (it followed a song here that is gone again by now)
                    self.talk(|h, now| h.hand_to(&from.id, &to, true, now));
                    return;
                }
                self.watched_by(from.id);
                self.sent = Sent::default();
                self.later(Due::PushState, 0);
            }
            Heard::Watch { from, .. } => self.watchers.retain(|w| *w != from.id),
            Heard::Cmd {
                from,
                cmd,
                arg,
                n,
                spotify: false,
            } => {
                self.pressed(&from, &cmd, arg);
                if n != 0 {
                    // (also when it changed nothing: that remote shows it already)
                    self.carried_out.insert(from.id, n);
                    self.later(Due::PushState, STATE_SOON_MS);
                }
            }
            Heard::Cmd { cmd, arg, .. } => self.spotify_pressed(&cmd, arg),
            Heard::Add { from, id, next, songs } => self.add_here(&from, id, songs, next),
            Heard::Added { from, id, ok } => self.added_there(&from, &id, ok),
            Heard::Sync { from, kind, body } => {
                if let Some(s) = self.me.share.get() {
                    s.heard(from, kind, body);
                }
            }
            // (it dialled the talk, so this device can't dial it; it can)
            Heard::Lane { from, word } => {
                let me = self.me.clone();
                let _ = named("siren-link-answer", move || {
                    let _ = me.lanes.come(&from.id, &word);
                });
            }
            Heard::Parcel { from, kind, body } => self.parcel_heard(from, kind, &body),
            h @ (Heard::Acct { .. } | Heard::AcctDone { .. }) => self.acct_heard(h),
            Heard::Gone(p) => {
                self.acct_gone(&p.id);
                self.parcels_wait(&p.id);
                self.watchers.retain(|w| *w != p.id);
                if self.is_remote_of(&p.id) {
                    self.lose_remote();
                }
                if self.handing.as_ref().is_some_and(|h| h.to.id == p.id) {
                    self.later(Due::HandFailed, 0);
                }
            }
        }
    }

    fn pressed(&mut self, from: &Peer, cmd: &str, arg: i64) {
        match cmd {
            "jump" => self.jump(arg as i32),
            "yield" if self.came.as_ref().is_some_and(|c| c.from.id == from.id) => {
                // (the song it gave away is not wanted any more, and has not started yet)
                if let Some(c) = self.came.take() {
                    self.not_started_any_more(&c);
                }
            }
            "yield" if self.sounds_here() => {
                self.me.here.press(Press::Toggle);
                self.gave_way();
            }
            "volume" => self.set_volume(arg.clamp(0, 100) as i32),
            "back" => {
                // (handed over as any song: this device is empty once the other answers)
                if let Some(to) = self.peer(&from.id) {
                    self.hand_on(to, Why::Back);
                }
            }
            _ => self.press_as(cmd, arg),
        }
    }

    /// A button for this device's own Spotify player, by a device that sees it on Spotify Connect. Never handed on to another
    /// device's, nor to a song of another source.
    fn spotify_pressed(&self, cmd: &str, arg: i64) {
        if self.remote.is_some() || !self.me.here.on_own_spotify() {
            return;
        }
        match cmd {
            "volume" => self.me.here.volume(arg.clamp(0, 100) as i32),
            _ => self.press_as(cmd, arg),
        }
    }

    /// A button pressed elsewhere says what is wanted: what is so already, as another was quicker, is left as it is.
    fn press_as(&self, cmd: &str, arg: i64) {
        let here = &self.me.here;
        let (playing, shuffled, repeat) = self.me.store.with(|s| (s.playback.playing, s.shuffle, s.repeat));
        let is_so = |now: bool| arg == yes(now);
        match cmd {
            "toggle" if !is_so(playing) => here.press(Press::Toggle),
            "next" => here.press(Press::Next),
            "prev" => here.press(if arg == 1 { Press::PreviousSong } else { Press::Previous }),
            "seek" => here.press(Press::Seek(arg.max(0))),
            "shuffle" if !is_so(shuffled) => here.press(Press::Shuffle),
            "repeat" => {
                let presses = if (1..=3).contains(&arg) {
                    (arg - repeat_arg(repeat)).rem_euclid(3)
                } else {
                    1
                };
                for _ in 0..presses {
                    here.press(Press::Repeat);
                }
            }
            _ => {}
        }
    }

    fn peer(&self, id: &str) -> Option<Peer> {
        self.peers.iter().find(|p| p.id == id).cloned()
    }

    fn is_remote_of(&self, id: &str) -> bool {
        self.remote.as_ref().is_some_and(|r| r.peer.id == id)
    }

    fn watched_by(&mut self, id: String) {
        if !self.watchers.contains(&id) {
            self.watchers.push(id);
        }
    }

    // ---- starting a session here

    /// `tapped`: it is asked for as if it was tapped here, and plays with the shuffle and repeat this device is set to, unless
    /// it was asked for shuffled; else it goes on as it was there. `came`: another device handed it over, and hears how it
    /// went. `from`: the device that has the rest of its queue.
    pub(super) fn start_here(&mut self, s: Session, tapped: bool, came: Option<Came>, from: Option<&str>) {
        // (what came before this is of no account any more, here or there)
        self.came_out(true);
        self.is_to_begin();
        self.forget_remote();
        (self.unsure, self.gave, self.sent_back) = (None, None, None);
        self.went_on = None;
        self.turn += 1;
        self.sought.clear();
        self.came = came;
        if self.came.is_some() {
            self.later(Due::NotStarted, START_MS);
        }
        let s = self.begun(s, from);
        if s.owner == Owner::Spotify {
            self.start_spotify(&s, tapped);
            return;
        }
        let me = self.me.clone();
        let (turn, starts) = (self.turn, me.here.starts());
        let looks = move || {
            let found = find::find(&*me.shell, &s, &me.my_id, &|dev| me.lanes.is_there(dev));
            me.post(move |d| {
                // (another song came meanwhile, or one was started here: that one stays)
                if d.turn != turn {
                    return;
                }
                if d.me.here.starts() == starts {
                    d.start_found(&s, tapped, found);
                } else {
                    d.came_out(true);
                }
            });
        };
        if named("siren-link-find", looks).is_err() {
            self.came_out(false);
        }
    }

    /// A player here is told to play what came.
    fn play_here(&mut self, p: Play) {
        self.me.here.play(p);
        if let Some(c) = &mut self.came {
            c.tried = Some(self.me.shell.clock());
            self.later(Due::NotStarted, START_MS);
        }
    }

    /// The song handed over here plays, or can't be had (`ok`): the device it came from hears that, and what could not play
    /// is as it was before, for everyone who followed it here.
    fn came_out(&mut self, ok: bool) {
        let Some(c) = self.came.take() else { return };
        self.cancel(Due::NotStarted);
        self.talk(|h, now| h.went(&c.from.id, &c.hid, ok, now));
        if ok {
            return;
        }
        // (a remote's own new play: it stays this device's remote)
        if c.far {
            self.turn += 1;
            self.starting = None;
            return;
        }
        self.not_started_any_more(&c);
        let (stay, followed) = std::mem::take(&mut self.watchers)
            .into_iter()
            .filter(|w| *w != c.from.id)
            .partition::<Vec<_>, _>(|w| c.others.contains(w));
        self.watchers = stay;
        for w in followed {
            self.talk(|h, now| h.hand_to(&w, &c.from.id, true, now));
        }
        self.sent_back = Some((c.from.id.clone(), self.me.shell.clock()));
        if c.back {
            self.begin_remote(c.from, None);
        }
    }

    /// Nor does it start later.
    fn not_started_any_more(&mut self, c: &Came) {
        self.cancel(Due::NotStarted);
        self.turn += 1;
        self.starting = None;
        if c.tried.is_some() {
            self.me.here.empty();
        }
    }

    /// What was handed over here should play by now.
    pub(super) fn not_started(&mut self) {
        let Some(c) = &self.came else { return };
        let here = &self.me.here;
        // (or another was started here, or it was paused before it began: that is how it is wanted)
        let wanted = here.starts() != c.starts || here.pauses() != c.pauses;
        let on = self.song_here().filter(|_| self.sounds_here());
        let plays = on.is_some_and(|id| match id.strip_prefix("spotify:") {
            Some(id) => c.tried.is_some_and(|at| here.plays_here(id, at)),
            None => c.tried.is_some(),
        });
        self.came_out(wanted || plays);
    }

    /// On this device's own player: Spotify may name another device playing, the one the song just came from. From the
    /// session's place in the play itself: a seek sent after it comes while the song still loads, and is lost.
    fn start_spotify(&mut self, s: &Session, tapped: bool) {
        let is_spotify = |x: &&Song| x.src == SPOTIFY;
        let songs: Vec<&Song> = s.songs.iter().filter(is_spotify).collect();
        let place = is_spotify(&s.current()).then(|| s.songs[..s.index].iter().filter(is_spotify).count());
        let at = place.unwrap_or(0);
        let Some(first) = songs.get(at) else {
            self.came_out(false);
            return;
        };
        let uris: Vec<String> = songs.iter().map(|x| format!("spotify:track:{}", x.id)).collect();
        let ms = place.map_or(0, |_| s.position_at(self.me.shell.wall()).max(0));
        let index = at as i32;
        // (the liked songs as a tap on them plays them: of another account, they are these songs)
        let play = if session::is_read_there(&s.place) || session::is_liked(&s.place) {
            Play::Context {
                context: s.place.clone(),
                offset: uris[at].clone(),
                uris,
                index,
                ms,
            }
        } else {
            Play::Uris { uris, index, ms }
        };
        let id = format!("spotify:{}", first.id);
        self.play_here(play);
        self.put_right_later(id, s, tapped, true, true);
    }

    /// From the session's song, or the first after it that can be had.
    fn start_found(&mut self, s: &Session, tapped: bool, found: Found) {
        fn first<T>(rows: &[Row<T>], from: usize) -> Option<usize> {
            rows.iter().position(|r| r.plays && r.at >= from)
        }
        let at = match &found.rows {
            Rows::Songs(l) => first(l, s.index),
            Rows::Entries(l) => first(l, s.index),
        };
        let place = |at: usize| match &found.rows {
            Rows::Songs(l) => l[at].at,
            Rows::Entries(l) => l[at].at,
        };
        // (a song picked by hand is never another one: a list's first song or a random one is no such pick)
        let other = tapped && !s.shuffle && s.index > 0 && at.is_some_and(|at| place(at) != s.index);
        let title = |at: usize| match &found.rows {
            Rows::Songs(l) => format!("\"{}\" as {}", l[at].song.title, l[at].song.track_id()),
            Rows::Entries(l) => format!(
                "\"{}\" as {}",
                l[at].song.title,
                l[at].song.track_id().unwrap_or_default()
            ),
        };
        let by = if tapped { "a remote's pick" } else { "handed over" };
        self.me.shell.log(match at {
            Some(_) if other => format!("link {by} {}: its song can't play here, refused", s.told()),
            Some(at) => format!(
                "link {by} {}: begins row {} {}, {} can't play here",
                s.told(),
                place(at) + 1,
                title(at),
                found.missing
            ),
            None => format!("link {by} {}: nothing of it can play here", s.told()),
        });
        let Some(at) = at.filter(|_| !other) else {
            // (a remote's pick: it hears that from `came_out`, and says it)
            if self.came.is_none() || !other {
                self.me.shell.say(Note::NothingPlayable);
            }
            self.filling = None;
            self.came_out(false);
            return;
        };
        match found.rows {
            Rows::Songs(rows) => {
                let same = rows[at].at == s.index;
                let (places, list): (Vec<_>, Vec<_>) = rows.into_iter().map(|r| (r.at, r.song)).unzip();
                let first = &list[at];
                let id = first.track_id();
                let some = |s: &String| (!s.is_empty()).then(|| s.clone());
                // (a radio that goes over has its songs along, and goes on with more of them here)
                self.play_here(if s.radio && list.len() == 1 && first.ytm.is_some() {
                    Play::Radio {
                        seed: first.clone(),
                        name: s.name.clone(),
                    }
                } else {
                    Play::Phone {
                        list,
                        index: at as i32,
                        key: some(&s.place),
                        title: some(&s.name),
                        order: s.order(&places, tapped),
                    }
                });
                self.put_right_later(id, s, tapped, same, false);
            }
            Rows::Entries(rows) => {
                let first = &rows[at].song;
                let (same, id) = (rows[at].at == s.index, first.track_id());
                // (as `start_spotify`)
                let placed = first.source == SPOTIFY;
                let ms = if placed && same {
                    s.position_at(self.me.shell.wall()).max(0)
                } else {
                    0
                };
                let (places, songs): (Vec<_>, Vec<_>) = rows.into_iter().map(|r| (r.at, r.song)).unzip();
                let order = s.order(&places, tapped);
                let index = at as i32;
                self.play_here(if s.playlist.is_empty() {
                    Play::List {
                        songs,
                        at: session::place_of(s),
                        index,
                        ms,
                        order,
                    }
                } else {
                    let playlist = Playlist {
                        id: format!("{}{}", session::COPY, s.playlist),
                        name: s.name.clone(),
                        tracks: songs.into_iter().map(Arc::new).collect(),
                        ..Playlist::default()
                    };
                    Play::Shared {
                        playlist,
                        index,
                        ms,
                        order,
                    }
                });
                if let Some(id) = id {
                    self.put_right_later(id, s, tapped, same, placed);
                }
            }
        }
        self.say_missing(found.missing);
        self.sought = found.sought;
        self.sought_on = None;
        self.fill();
    }

    /// Another song plays: songs of the queue handed over here may be near their turn. (Not at every press of ⏭.)
    fn song_changed(&mut self) {
        if self.sought.is_empty() {
            return;
        }
        let on = self.me.store.with(|s| s.track.as_ref().map(|t| t.id.clone()));
        if on != self.sought_on {
            self.sought_on = on;
            self.later(Due::LookAgain, LOOK_AGAIN_MS);
        }
    }

    /// The next songs that only keep their places are looked for once more, and play from where they are found.
    pub(super) fn look_again(&mut self) {
        let near = match self.me.here.queue() {
            Queue::Phone { queue, index, .. } => next_of(&queue, index, |s| Some(s.track_id())),
            Queue::Shared { queue, index, .. } => next_of(&queue, index, |e| e.track_id()),
            Queue::Spotify => return,
        };
        let sought = std::mem::take(&mut self.sought);
        let (mut near, left): (Vec<Sought>, Vec<Sought>) = sought.into_iter().partition(|s| near.contains(&s.id));
        self.sought = left;
        if near.is_empty() {
            return;
        }
        // (a song that stands there twice)
        let mut ids = HashSet::new();
        near.retain(|s| ids.insert(s.id.clone()));
        let (me, turn) = (self.me.clone(), self.turn);
        let _ = named("siren-link-find", move || {
            let (found, left) = find::again(&*me.shell, near, &me.my_id, &|dev| me.lanes.is_there(dev));
            me.post(move |d| {
                // (the queue of another hand-over)
                if d.turn != turn {
                    return;
                }
                d.sought.extend(left);
                if !found.is_empty() {
                    d.me.here.replace(found);
                }
            });
        });
    }

    /// Once `id` plays here it goes to the session's time, unless the play itself started there (`placed`), is paused if it
    /// was, and repeats as it did, unless it was `tapped`. `same`: it is the song the session was on.
    fn put_right_later(&mut self, id: String, s: &Session, tapped: bool, same: bool, placed: bool) {
        self.starting = Some(Starting {
            id,
            placed,
            ms: if same { s.position_at(self.me.shell.wall()) } else { 0 },
            playing: s.playing,
            // (this device's own queues have it from the start)
            shuffle: (!tapped && s.owner == Owner::Spotify).then_some(s.shuffle),
            repeat: (!tapped).then(|| repeat_of(&s.repeat)),
            since: self.me.shell.clock(),
        });
        let id = if tapped || s.id.is_empty() {
            format!("{}.r{}", self.boot, self.turn)
        } else {
            s.id.clone()
        };
        self.session = Some((id, self.me.here.lists()));
    }

    /// Looks whether it plays now. A Spotify song does once this device's own player says so: the state names it playing at
    /// once, before the play even went out.
    fn started(&mut self) {
        let Some(s) = &self.starting else { return };
        if self.me.shell.clock() > s.since + START_MS {
            self.starting = None;
            return;
        }
        let plays = self.me.store.with(|st| st.is_on(&s.id) && st.playback.playing)
            && s.id
                .strip_prefix("spotify:")
                .is_none_or(|id| self.me.here.plays_here(id, s.since));
        if plays {
            self.settling = self.starting.take();
            self.later(Due::Settle, 0);
            if self.came.as_ref().is_some_and(|c| c.tried.is_some()) {
                self.came_out(true);
            }
        }
    }

    pub(super) fn settle(&mut self) {
        /// Nearer to its start than this, the song is left alone.
        const NEAR_MS: i64 = 1_500;
        let Some(s) = self.settling.take() else { return };
        let here = &self.me.here;
        if !s.placed && s.ms > NEAR_MS {
            here.press(Press::Seek(s.ms));
        }
        if !s.playing {
            here.press(Press::Toggle);
        }
        let (shuffle, mut r) = self.me.store.with(|st| (st.shuffle, st.repeat));
        if s.shuffle.is_some_and(|on| on != shuffle) {
            here.press(Press::Shuffle);
        }
        for _ in 0..2 {
            if s.repeat.is_some_and(|as_there| as_there != r) {
                here.press(Press::Repeat);
                r = r.next();
            }
        }
    }

    /// So loud, by a remote of this device: here, or on the device this one is the remote of itself.
    fn set_volume(&mut self, pct: i32) {
        if self.remote.is_some() {
            self.far(Far::Volume(pct));
        } else {
            self.me.shell.set_volume(pct);
        }
        self.volume_changed();
    }

    // ---- this device as a remote

    /// A remote plays nothing itself and has nothing waiting to play: it has the other device's view and its buttons.
    fn begin_remote(&mut self, to: Peer, s: Option<Session>) {
        self.came_out(true);
        (self.went_on, self.gave) = (None, None);
        // (a song still looked for here is not to start over there)
        self.turn += 1;
        self.sought.clear();
        self.me.here.empty();
        self.is_silent();
        let id = to.id.clone();
        match &mut self.remote {
            Some(r) => {
                let same = r.peer.id == id;
                if !same {
                    r.volume = Volume::NONE;
                    (r.whole, r.asking, r.held) = (None, None, None);
                    r.asked.clear();
                    r.stamp = Stamp::default();
                }
                r.peer = to.clone();
                r.lost = false;
                // (the one that is picked; who follows says so after this)
                r.by_itself &= same;
            }
            None => {
                self.remote = Some(Remote {
                    peer: to.clone(),
                    last: None,
                    whole: None,
                    asking: None,
                    asked: String::new(),
                    stamp: Stamp::default(),
                    held: None,
                    lost: false,
                    shown: None,
                    playing_from: 0,
                    volume: Volume::NONE,
                    by_itself: false,
                });
            }
        }
        self.me.is_remote.store(true, Release);
        self.keep_remote();
        self.left = false;
        self.later(Due::Hear, HEAR_EVERY_MS);
        self.talk(|h, now| h.watch(&id, true, now));
        if let Some(s) = s {
            if let Some(r) = &mut self.remote {
                r.whole = Some(s.clone());
            }
            // (its figures are the last device's: this one says its own)
            self.show_session(to, Session { quality: None, ..s });
        }
        self.tell_of_me();
        self.wake();
    }

    fn show_session(&mut self, from: Peer, s: Session) {
        let now = self.me.times();
        let my_id = &self.me.my_id;
        let mine = |x: &Song| (x.src == "local" && s.owner_of(x) == *my_id).then(|| format!("local:{}", x.id));
        let shown = self.me.store.show(|st| session::view(st, &s, &from, now, &mine));
        if let Some(r) = &mut self.remote {
            r.peer = from;
            r.last = Some(s);
            r.shows(&shown, now.clock);
        }
        self.may_end();
    }

    /// Shown at once, before the other device answers with its own state.
    fn show_already(&mut self, f: impl FnOnce(&mut State, i64)) {
        let clock = self.me.shell.clock();
        if let Some(r) = &mut self.remote
            && r.shown.is_some()
        {
            let shown = self.me.store.show(|s| {
                let mut s = s.clone();
                f(&mut s, clock);
                s
            });
            r.shows(&shown, clock);
        }
    }

    pub(super) fn hear(&mut self) {
        let clock = self.me.shell.clock();
        let quiet = |r: &&Remote| !r.lost && r.shown == Some(true) && clock - r.playing_from > QUIET_MS;
        if let Some(id) = self.remote.as_ref().filter(quiet).map(|r| r.peer.id.clone()) {
            self.talk(|h, now| h.check(&id, QUIET_MS, now));
        }
    }

    pub(super) fn far(&mut self, what: Far) {
        let now = self.me.times();
        let s = match what {
            Far::Toggle => return self.press("toggle", 0),
            Far::Next => return self.press("next", 0),
            Far::Previous => return self.press("prev", 0),
            Far::Seek(ms) => return self.press("seek", ms),
            Far::Shuffle => return self.press("shuffle", 0),
            Far::Repeat => return self.press("repeat", 0),
            Far::Volume(pct) => return self.move_volume(pct.clamp(0, 100)),
            Far::Add { songs, next } => return self.add_there(&songs, next),
            Far::Spotify { context, uris, index } => session::spotify_list(context.as_deref(), &uris, index, now),
            Far::Phone {
                mut list,
                index,
                key,
                title,
                shuffled,
            } => {
                let index = if shuffled { one_of(list.len()) as i32 } else { index };
                let (at, picked) = started_at(&mut list, index, shuffled);
                session::device_list(&list, &picked, at as i32, key, title, false, now)
            }
            Far::Radio { seed, name } => {
                let key = format!("{RADIO_PREFIX}{}", seed.ytm.as_deref().unwrap_or_default());
                session::device_list(&[*seed], &[], 0, Some(key), Some(name), true, now)
            }
            Far::Queue {
                mut songs,
                at,
                index,
                shuffled,
            } => {
                let (index, picked) = started_at(&mut songs, index, shuffled);
                let q = SharedQueue {
                    index,
                    queue: &songs,
                    picked: &picked,
                    of: List::Place(&at),
                };
                session::mixed_list(&q, shuffled, now)
            }
        };
        self.play_far(s);
    }

    fn press(&mut self, button: &str, arg: i64) {
        self.remote_again();
        let Some(r) = &self.remote else { return };
        if r.lost {
            if button == "toggle" {
                self.resume_here();
            }
            return;
        }
        let id = r.peer.id.clone();
        // (what is wanted, going by what is shown)
        let (known, shown) = (r.shown.is_some(), self.me.store.get());
        let arg = match button {
            "toggle" if known => yes(!shown.playback.playing),
            "shuffle" if known => yes(!shown.shuffle),
            "repeat" if known => repeat_arg(shown.repeat.next()),
            _ => arg,
        };
        if let Some(h) = self.gave.as_mut().filter(|_| button == "toggle") {
            // (should it come back)
            h.session.playing = !h.session.playing;
        }
        match button {
            "toggle" => self.show_already(|s, clock| {
                s.playback.position_ms = s.playback.position_at(clock);
                s.playback.reported_at_ms = clock;
                s.playback.playing = !s.playback.playing;
            }),
            "seek" => self.show_already(|s, clock| {
                s.playback.position_ms = arg;
                s.playback.reported_at_ms = clock;
                s.playback.seek_mark += 1;
            }),
            "shuffle" => self.show_already(|s, _| s.shuffle = !s.shuffle),
            "repeat" => self.show_already(|s, _| s.repeat = s.repeat.next()),
            _ => {}
        }
        self.button += 1;
        let n = self.button;
        if ["toggle", "seek", "shuffle", "repeat"].contains(&button)
            && let Some(r) = &mut self.remote
        {
            let said = r.held.take().and_then(|h| h.said);
            let until = self.me.shell.clock() + HELD_MS;
            r.held = Some(Held { n, until, said });
            self.later(Due::Believe, HELD_MS);
        }
        self.talk(|h, now| h.cmd(&id, button, arg, n, now));
    }

    /// The device playing says what it does.
    fn state_came(&mut self, from: Peer, session: Session, stamp: Stamp) {
        let clock = self.me.shell.clock();
        let Some(r) = &mut self.remote else { return };
        let tells = !stamp.boot.is_empty();
        // (on a way that was replaced, and passed by what came after it)
        if tells && r.stamp.boot == stamp.boot && stamp.rev <= r.stamp.rev {
            return;
        }
        let id = r.last.as_ref().map_or("", |l| &l.id);
        if !id.is_empty() && !session.id.is_empty() && *id != *session.id {
            // (something else is played there: what was known of the other, and pressed for it, is over)
            (r.whole, r.asking, r.held) = (None, None, None);
            r.asked.clear();
        }
        r.held.take_if(|h| !tells || stamp.ack >= h.n || clock >= h.until);
        r.stamp = stamp;
        self.volume_said(session.volume);
        // (it is this state's alone: the session goes on without it, wherever it is handed)
        let session = Session { volume: -1, ..session };
        let (said, knows) = (session.clone(), from.went);
        let session = self.as_pressed(session);
        self.show_session(from, session);
        self.queue_said(&said, knows);
    }

    /// `s`, which may be from before the button pressed here last, with what that changed.
    fn as_pressed(&mut self, s: Session) -> Session {
        let now = self.me.times();
        let Some(r) = &mut self.remote else { return s };
        let Some(h) = &mut r.held else { return s };
        h.said = Some(s.clone());
        let (is, was) = (s.current(), r.last.as_ref().map(Session::current));
        let same = was.is_some_and(|x| (&x.src, &x.id) == (&is.src, &is.id));
        self.me.store.with(|shown| Session {
            playing: shown.playback.playing,
            shuffle: shown.shuffle,
            repeat: session::repeat_name(shown.repeat).into(),
            position_ms: if same {
                shown.playback.position_at(now.clock)
            } else {
                s.position_at(now.wall)
            },
            at_ms: now.wall,
            ..s
        })
    }

    /// The button may have done nothing there.
    pub(super) fn believe(&mut self) {
        let Some(r) = self.remote.as_mut().filter(|r| !r.lost) else {
            return;
        };
        if let Some(s) = r.held.take().and_then(|h| h.said) {
            let from = r.peer.clone();
            self.show_session(from, s);
        }
    }

    /// The device playing says how loud it is. Just after the user moved it here that may still be from before.
    fn volume_said(&mut self, pct: i32) {
        let moved = self.timers.contains_key(&Due::VolumeHeard);
        if let Some(r) = &mut self.remote {
            r.volume.said = pct;
            if !moved {
                r.volume.shown = pct;
            }
        }
    }

    pub(super) fn volume_heard(&mut self) {
        if let Some(r) = &mut self.remote {
            r.volume.shown = r.volume.said;
        }
    }

    /// The user moves the volume of the device playing: shown at once, sent at most every [`VOLUME_MS`] and as it is in the end.
    /// A device that does not say how loud it is can't be made louder from here either.
    fn move_volume(&mut self, pct: i32) {
        let sent = self.timers.contains_key(&Due::SendVolume);
        let Some(r) = self.remote.as_mut().filter(|r| !r.lost && r.volume.shown >= 0) else {
            return;
        };
        r.volume.shown = pct;
        r.volume.due = true;
        if !sent {
            self.send_volume();
        }
        self.volume_changed();
    }

    pub(super) fn send_volume(&mut self) {
        let Some(r) = self.remote.as_mut().filter(|r| !r.lost) else {
            return;
        };
        if std::mem::take(&mut r.volume.due) {
            let (id, pct) = (r.peer.id.clone(), r.volume.shown);
            self.talk(|h, now| h.cmd(&id, "volume", i64::from(pct), 0, now));
            self.later(Due::SendVolume, VOLUME_MS);
            self.later(Due::VolumeHeard, VOLUME_MINE_MS);
        }
    }

    pub(super) fn jump(&mut self, row: i32) {
        match &self.remote {
            Some(r) => {
                let id = r.peer.id.clone();
                self.talk(|h, now| h.cmd(&id, "jump", i64::from(row), 0, now));
            }
            None => self.me.here.press(Press::Jump(row)),
        }
    }

    pub(super) fn play_shared(&mut self, p: &Playlist, index: i32, shuffled: bool) {
        let mut queue: Vec<Entry> = p.tracks.iter().map(|e| (**e).clone()).collect();
        let (index, picked) = started_at(&mut queue, index, shuffled);
        let q = SharedQueue {
            index,
            queue: &queue,
            picked: &picked,
            of: List::Playlist {
                id: &p.id,
                name: &p.name,
                art: Some(p.cover_art().to_owned()).filter(|a| !a.is_empty()),
            },
        };
        let s = session::mixed_list(&q, shuffled, self.me.times());
        self.play_far(s);
    }

    /// A new play while this device is a remote: over there, or here when that device is gone, which is said. An older device
    /// is not asked for an answer: it would say nothing of a song it can't play.
    fn play_far(&mut self, s: Option<Session>) {
        let Some(s) = s else { return };
        let what = s.told();
        let here = self.plays_new_here();
        let Some(r) = &mut self.remote else {
            // (it was one when this was tapped: the queue has come back meanwhile)
            self.me
                .shell
                .log(format!("link pick {what}: plays here, no remote any more"));
            self.start_here(s, true, None, None);
            return;
        };
        if r.lost {
            let (id, name) = (r.peer.id.clone(), r.peer.name.clone());
            if let Some(p) = self.peer(&id) {
                // (in reach again, with a song or without: what is picked plays on the device shown, not here)
                let to = tag(&id);
                self.me.shell.log(format!(
                    "link pick {what}: {to} was lost and is in reach, its remote again"
                ));
                self.begin_remote(p, None);
                return self.play_far(Some(s));
            }
            // (gone: here, and said)
            self.me
                .shell
                .log(format!("link pick {what}: {} is gone, plays here", tag(&id)));
            self.end_remote(false);
            self.me.shell.say(Note::CameBack(name));
            self.start_here(s, true, None, None);
        } else if here {
            self.me
                .shell
                .log(format!("link pick {what}: plays here, this device followed by itself"));
            self.end_remote(true);
            self.start_here(s, true, None, None);
        } else {
            // (from now on it is the one this user plays on)
            r.by_itself = false;
            let to = r.peer.clone();
            let asked = if to.went {
                ""
            } else {
                ", an older Siren: no answer asked"
            };
            self.me
                .shell
                .log(format!("link pick {what}: sent to {}{asked}", tag(&to.id)));
            if to.went {
                self.send(to, s, Why::Play);
            } else {
                let s = session::part(&s, MAX_SONGS, BEFORE);
                self.talk(|h, now| h.take(&to.id, &s, false, "", true, now));
            }
        }
    }

    /// Another Siren picked while this one is a remote: the device playing is asked to hand its song there, and this remote
    /// then follows the song ([`Self::followed`]).
    fn move_to(&mut self, to: Peer) {
        let Some(r) = &self.remote else { return };
        let id = r.peer.id.clone();
        if r.lost {
            if to.id == id {
                // (it is in the list again but has no song, else this were its remote already: picked by hand, it is)
                self.begin_remote(to, None);
            } else if let Some(s) = r.plays(self.me.shell.wall()) {
                self.end_remote(false);
                self.send(to, s, Why::Picked);
            }
            return;
        }
        if to.id == id {
            return;
        }
        if self.talk(|h, now| h.hand_to(&id, &to.id, false, now)) == Some(true) {
            self.moving = Some(to.id);
            self.later(Due::MoveFailed, MOVE_MS);
        } else {
            self.lose_remote();
        }
    }

    /// The device this one controlled handed its song to `to`: this is that one's remote now, the song shown as last heard.
    fn followed(&mut self, to: &str) {
        self.moving = None;
        self.cancel(Due::MoveFailed);
        let wall = self.me.shell.wall();
        let plays = self.remote.as_ref().and_then(|r| r.plays(wall));
        match (self.peer(to), plays) {
            (Some(p), Some(s)) if to != self.me.my_id => self.begin_remote(p, Some(s)),
            (Some(p), None) if to != self.me.my_id => self.switch_to(p),
            // (not in reach from here: what this device had is its own again)
            _ => self.end_as(false, to != self.me.my_id),
        }
    }

    /// The other device left without a word: what it played stays shown, paused, and ▶ plays it here.
    pub(super) fn lose_remote(&mut self) {
        let name = match &mut self.remote {
            Some(r) if !r.lost => {
                r.lost = true;
                r.peer.name.clone()
            }
            _ => return,
        };
        self.keep_remote();
        self.cancel(Due::Hear);
        self.left = true;
        // (known before the player's state is: the notification of a remote goes by both)
        self.publish();
        self.show_already(|s, clock| {
            s.playback.position_ms = s.playback.position_at(clock);
            s.playback.reported_at_ms = clock;
            s.playback.playing = false;
        });
        self.may_end();
        self.me.shell.say(Note::Lost(name));
    }

    /// The device that was lost, or the one this was the remote of when its app was closed, is in reach again and has a song:
    /// this one is its remote again, as if picked in the list. Nothing starts or stops by that on either of them.
    pub(super) fn remote_again(&mut self) {
        let id = match &self.remote {
            Some(r) => r.lost.then(|| r.peer.id.clone()),
            None => self.before_closed(),
        };
        let back = id.and_then(|id| self.peer(&id));
        let Some(p) = back.filter(|p| !p.title.is_empty()) else {
            return;
        };
        if self.remote.is_none() && self.plays_elsewhere(&p) {
            self.forget_remote();
        } else {
            if self.remote.is_none() {
                self.keep_own(&p);
            }
            self.begin_remote(p, None);
        }
    }

    /// Whose remote this device was when its app was closed, if that is not long ago and its user has the app open now.
    fn before_closed(&self) -> Option<String> {
        let b = self.before.as_ref().filter(|_| self.me.shell.on_screen())?;
        let ago = self.me.shell.wall() - b.at;
        (ago.abs() < BEFORE_MS).then(|| b.id.clone())
    }

    /// Something plays as far as this device knows, here or on another than `p`.
    fn plays_elsewhere(&self, p: &Peer) -> bool {
        self.me.store.with(|s| {
            let named = !p.spotify_name.is_empty() && s.output.name == p.spotify_name;
            let on_it =
                named || s.output.id == p.spotify_device || s.track.as_ref().is_some_and(|t| t.title == p.title);
            s.playback.playing && !(s.output.remote() && on_it)
        })
    }

    /// Its user wants a song of this device: that the app was a remote when it was closed is of no account any more.
    fn started_here(&mut self) {
        if self.before.is_some()
            && self.remote.is_none()
            && (self.me.here.starts() != self.starts || self.sounds_here())
        {
            self.forget_remote();
        }
    }

    fn keep_remote(&mut self) {
        let Some(r) = &self.remote else { return };
        let b = Before {
            id: r.peer.id.clone(),
            at: self.me.shell.wall(),
        };
        self.me.shell.remember(&b.written());
        self.before = Some(b);
    }

    pub(super) fn still_remote(&mut self) {
        let wall = self.me.shell.wall();
        if self.before.as_ref().is_none_or(|b| (wall - b.at).abs() >= KEEP_MS) {
            self.keep_remote();
        }
    }

    fn forget_remote(&mut self) {
        if self.before.take().is_some() {
            self.me.shell.remember("");
        }
    }

    /// `id`, which this device may be the remote of, has a new way here: it took this one for gone if its end of the old way
    /// closed, and then says nothing of its song any more.
    pub(super) fn watch_again(&mut self, id: &str) {
        if self.remote.as_ref().is_some_and(|r| !r.lost && r.peer.id == id) {
            self.talk(|h, now| h.watch(id, true, now));
        }
    }

    /// The device whose song the user went on with here is back: still at that song, it is told to stop, so that not both
    /// sound. Only the first time it is seen: what its user starts there later is meant.
    pub(super) fn quiet_there(&mut self) {
        let Some(w) = self.went_on.take_if(|w| self.peers.iter().any(|p| p.id == w.from)) else {
            return;
        };
        let soon = self.me.shell.clock() - w.at <= WENT_ON_MS;
        let same = self.peer(&w.from).is_some_and(|p| p.playing && p.title == w.title);
        if soon && same && self.sounds_here() {
            self.talk(|h, now| h.cmd(&w.from, "yield", 0, 0, now));
            self.is_to_stop(&w.from);
        }
    }

    /// What plays is this device's own sound, not another one's shown here.
    fn sounds_here(&self) -> bool {
        self.remote.is_none() && self.me.store.with(|s| s.playback.playing && !s.output.remote())
    }

    /// What was last heard plays here.
    pub(super) fn resume_here(&mut self) {
        let left = self.remote.as_ref().filter(|r| !r.peer.title.is_empty());
        let went_on = left.filter(|r| self.peer(&r.peer.id).is_none()).map(|r| WentOn {
            from: r.peer.id.clone(),
            title: r.peer.title.clone(),
            at: self.me.shell.clock(),
        });
        let wall = self.me.shell.wall();
        let plays = self.remote.as_ref().and_then(|r| r.plays(wall));
        let s = plays.map(|s| Session {
            at_ms: 0,
            playing: true,
            ..s
        });
        self.end_remote(false);
        if let Some(s) = s {
            self.start_here(s, false, None, None);
            self.went_on = went_on;
        }
    }

    pub(super) fn end_remote(&mut self, tell: bool) {
        self.end_as(tell, false);
    }

    /// `back`: what was put by when this device became a remote stands here again, paused; else something else plays next.
    pub(super) fn end_as(&mut self, tell: bool, back: bool) {
        self.forget_remote();
        let Some(r) = self.remote.take() else { return };
        self.me.is_remote.store(false, Release);
        if tell && !r.lost {
            self.talk(|h, now| h.watch(&r.peer.id, false, now));
        }
        self.moving = None;
        self.left = false;
        self.cancel(Due::Hear);
        self.cancel(Due::MoveFailed);
        self.cancel(Due::SendVolume);
        self.cancel(Due::VolumeHeard);
        self.me.store.unshow(|s| {
            s.output = Output::this_phone();
            s.playback.playing = false;
            s.quality = None;
        });
        self.cancel(Due::Unfollow);
        match self.kept.take() {
            Some(_) if back => self.me.here.bring_back(),
            Some(_) => self.me.here.forget_put_by(),
            None => {}
        }
        self.shows_others(!back);
        self.tell_of_me();
    }
}

impl Before {
    fn written(&self) -> String {
        format!("{} {}", self.at, self.id)
    }

    pub(super) fn read(s: &str) -> Option<Self> {
        let (at, id) = s.split_once(' ')?;
        Some(Self {
            id: id.into(),
            at: at.parse().ok()?,
        })
    }
}

impl Remote {
    /// What plays there as far as it is known here, its songs before too, at its place at `wall`.
    pub(super) fn plays(&self, wall: i64) -> Option<Session> {
        let last = self.last.as_ref()?;
        let whole = self.whole.as_ref().map(|w| session::filled(last, w));
        Some(whole.unwrap_or_else(|| last.clone()).moved_to(wall))
    }

    fn shows(&mut self, s: &State, clock: i64) {
        let playing = s.playback.playing;
        if playing && self.shown != Some(true) {
            self.playing_from = clock;
        }
        self.shown = Some(playing);
    }
}

/// A device in the self-test's record: the first letters of its id, never its name (a name can carry its owner's).
fn tag(id: &str) -> String {
    id.chars().take(4).collect()
}

impl Session {
    /// For the self-test's record: the song wanted, its row among so many, the order.
    fn told(&self) -> String {
        let x = self.current();
        let order = if self.shuffle { ", shuffled" } else { "" };
        format!(
            "\"{}\" ({}) row {} of {}{order}",
            x.title,
            x.src,
            self.index + 1,
            self.songs.len()
        )
    }

    /// The order its songs at `places` play in here; `tapped` as in [`Desk::start_here`].
    fn order(&self, places: &[usize], tapped: bool) -> Order {
        let first = self.whole.as_ref().map_or(0, |w| w.at);
        let stand = |at: &usize| Stand {
            plays: first + at,
            picked: self.picked.get(*at).copied().unwrap_or(first + at),
        };
        Order {
            shuffle: (self.shuffle || !tapped).then_some(self.shuffle),
            stands: places.iter().map(stand).collect(),
        }
    }

    /// The same with its place as it is at `wall`.
    fn moved_to(&self, wall: i64) -> Self {
        Self {
            position_ms: self.position_at(wall),
            at_ms: wall,
            ..self.clone()
        }
    }
}
