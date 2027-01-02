//! The user's devices have one playback: when one of them begins to sound, whatever the source, the others fall silent and are
//! its remotes by themselves (user 01-02: "같이 따라올것이지 왜 지 혼자 남아있냐고"). Nothing ever starts to sound by that.
//!
//! Every beginning has a number, higher than any its device has heard of ([`Peer::began`]), so two devices that compare
//! theirs agree on who began last, however far their clocks are apart; the same number twice goes by the devices' ids. Only
//! what a user starts, and a sound after a silence, is a beginning: a device does not take the playback back by going on to
//! its next song.

use super::{Desk, Due, UNFOLLOW_MS};
use crate::here::{Press, Queue};
use crate::wire::{Peer, Session};
use siren_play::state::{Output, OutputKind, State};
use siren_sync::entry::SPOTIFY;
use std::collections::{HashMap, HashSet, VecDeque};

/// A sound after a silence shorter than this is no beginning: the next song loads, or the network was slow.
const SILENCE_MS: i64 = 3_000;
/// A device that comes into reach takes the playback over from what sounds here when it began no longer ago than this: its
/// link came after its song. What began before then, while the two were apart, leaves this one's sound alone.
const MEET_MS: i64 = 60_000;
/// A device that was told to stop says so within this.
const STOPS_MS: i64 = 10_000;
/// A song asked for here sounds within this, or does not come: until then no other device is followed.
const LOADS_MS: i64 = 15_000;
/// What became of the last beginnings, for the self-test.
const TRAIL: usize = 24;

#[derive(Default)]
pub(super) struct Follow {
    /// The number of what plays here, or played last; 0: nothing did.
    mine: i64,
    /// The highest number heard or given.
    top: i64,
    /// What began up to this one is not followed: the user wanted something else since.
    refused: i64,
    /// [`crate::here::Here::starts`] as of the last beginning here, and that a song that came is to begin.
    starts: u64,
    came: bool,
    /// When it was asked for (the monotonic clock).
    came_at: i64,
    sounds: bool,
    /// What is shown here is still another device's song, of which this one was the remote.
    others: bool,
    /// When it fell silent here (the monotonic clock).
    silent_at: Option<i64>,
    /// The Sirens that do not number what they begin: it is counted here as it is heard.
    older: HashMap<String, Older>,
    /// The device that was told to stop, and when (the monotonic clock): what it still says of that song is not followed.
    stops: Option<(String, i64)>,
    /// Those in reach.
    met: HashSet<String>,
    trail: VecDeque<String>,
}

struct Older {
    sounds: bool,
    source: String,
    silent_at: i64,
    n: i64,
}

/// What an older Siren says it plays is its own sound, not another device's that it shows.
fn sounds_there(p: &Peer) -> bool {
    p.playing && (["ytm", "local"].contains(&&*p.source) || p.plays.is_some())
}

/// `o` is a Spotify player of `p`'s.
fn is_of(o: &Output, p: &Peer) -> bool {
    !p.spotify_name.is_empty() && o.name == p.spotify_name || !p.spotify_device.is_empty() && o.id == p.spotify_device
}

/// Enough of a device's id to know it by in a report.
fn short(id: &str) -> &str {
    id.get(..4).unwrap_or(id)
}

impl Desk {
    /// What is shown here is this device's own, playing or not.
    fn own(&self) -> bool {
        let of = |s: &State| {
            let t = s.track.as_ref().filter(|_| !s.output.remote())?;
            Some(t.id.starts_with("spotify:"))
        };
        self.remote.is_none()
            && self
                .me
                .store
                .with(of)
                .is_some_and(|spotify| !spotify || self.me.here.on_own_spotify())
    }

    fn own_sounds(&self) -> bool {
        self.own() && self.me.store.with(|s| s.playback.playing)
    }

    /// As it is told to the others.
    pub(super) fn began(&self) -> i64 {
        if self.own() { self.follow.mine } else { 0 }
    }

    /// The user wants something by hand, or a song came here: what began before that is not followed any more.
    pub(super) fn by_hand(&mut self) {
        self.follow.refused = self.follow.top;
    }

    /// What `start_here` starts is a beginning once it sounds.
    pub(super) fn is_to_begin(&mut self) {
        (self.follow.came, self.follow.came_at) = (true, self.me.shell.clock());
        self.by_hand();
    }

    /// `id` was told to stop, for what sounds here is wanted instead.
    pub(super) fn is_to_stop(&mut self, id: &str) {
        self.by_hand();
        self.follow.stops = Some((id.to_owned(), self.me.shell.clock()));
    }

    /// Another device told this one to stop: what sounds there is followed, though it began before.
    pub(super) fn gave_way(&mut self) {
        (self.follow.mine, self.follow.refused) = (0, 0);
    }

    /// What sounded here was stopped for another device.
    pub(super) fn is_silent(&mut self) {
        if std::mem::take(&mut self.follow.sounds) {
            self.follow.silent_at = Some(self.me.shell.clock());
        }
    }

    pub(super) fn shows_others(&mut self, on: bool) {
        self.follow.others = on;
    }

    pub(super) fn trail(&self) -> Vec<String> {
        self.follow.trail.iter().cloned().collect()
    }

    fn note(&mut self, what: String) {
        if self.follow.trail.len() >= TRAIL {
            self.follow.trail.pop_front();
        }
        self.follow.trail.push_back(format!("{} {what}", self.me.shell.wall()));
    }

    /// Looks whether something began here.
    pub(super) fn begins(&mut self) {
        let (starts, clock, sounds) = (self.me.here.starts(), self.me.shell.clock(), self.own_sounds());
        let asked = self.follow.came || starts != self.follow.starts;
        if asked && !self.follow.came {
            // (also while it still loads)
            self.is_to_begin();
            self.follow.starts = starts;
        }
        let f = &mut self.follow;
        let was = std::mem::replace(&mut f.sounds, sounds);
        if !sounds {
            if was {
                f.silent_at = Some(clock);
            }
            return;
        }
        f.others = false;
        let silence = !was && (f.mine == 0 || f.silent_at.is_none_or(|at| clock - at >= SILENCE_MS));
        if !asked && !silence {
            return;
        }
        (f.came, f.starts) = (false, starts);
        f.mine = self.me.shell.wall().max(f.top.saturating_add(1));
        f.top = f.mine;
        self.note(format!("began here, {}", self.follow.mine));
        // (a Siren that knows nothing of this is told to stop; it does not become a remote)
        let older = self.peers.iter().filter(|p| p.began.is_none() && sounds_there(p));
        for id in older.map(|p| p.id.clone()).collect::<Vec<_>>() {
            self.talk(|h, now| h.cmd(&id, "yield", 0, 0, now));
        }
    }

    /// The others say something else of themselves: what they began is numbered as they say, or as it is heard.
    pub(super) fn others_began(&mut self) {
        // (what was asked for here comes first: only what is heard from now on is newer than that)
        self.begins();
        let (clock, wall, sounds) = (self.me.shell.clock(), self.me.shell.wall(), self.own_sounds());
        let f = &mut self.follow;
        let in_reach = |id: &String| self.peers.iter().any(|p| p.id == *id);
        f.met.retain(in_reach);
        f.older.retain(|id, _| in_reach(id));
        f.stops.take_if(|(id, at)| {
            let silent = self.peers.iter().any(|p| p.id == *id && !p.playing);
            silent || clock - *at > STOPS_MS
        });
        for p in &self.peers {
            if let Some(n) = p.began {
                f.top = f.top.max(n);
                if f.met.insert(p.id.clone()) && sounds && wall - n > MEET_MS {
                    f.refused = f.refused.max(n);
                }
                continue;
            }
            let sounds = sounds_there(p);
            let Some(o) = f.older.get_mut(&p.id) else {
                // (it may play since yesterday: whatever else plays began later)
                let new = Older {
                    sounds,
                    source: p.source.clone(),
                    silent_at: clock,
                    n: i64::from(sounds),
                };
                f.older.insert(p.id.clone(), new);
                continue;
            };
            let another = !o.source.is_empty() && o.source != p.source;
            if sounds && (another || !o.sounds && (o.n == 0 || clock - o.silent_at >= SILENCE_MS)) {
                f.top += 1;
                o.n = f.top;
            }
            if o.sounds && !sounds {
                o.silent_at = clock;
            }
            o.sounds = sounds;
            if sounds {
                o.source.clone_from(&p.source);
            }
        }
    }

    /// The number of what sounds on `p`; 0: nothing of its own does.
    fn began_there(&self, p: &Peer) -> i64 {
        match p.began {
            Some(n) if p.playing => n,
            None if sounds_there(p) => self.follow.older.get(&p.id).map_or(0, |o| o.n),
            _ => 0,
        }
    }

    /// What Spotify Connect says plays is shown here, on a device that `is`.
    fn connect_plays(&self, is: impl Fn(&Output) -> bool) -> bool {
        let shown = |s: &State| s.output.kind == OutputKind::Connect && s.playback.playing && is(&s.output);
        self.remote.is_none() && self.me.store.with(shown)
    }

    fn shown_by_spotify(&self, p: &Peer) -> bool {
        p.source == SPOTIFY && self.connect_plays(|o| is_of(o, p))
    }

    fn on_a_speaker(&self) -> bool {
        self.connect_plays(|o| !self.peers.iter().any(|p| is_of(o, p)))
    }

    /// This device is the remote of the one that began last, if that is not itself.
    pub(super) fn follow(&mut self) {
        // (a song on its way to another device: that one has the playback in a moment, and is looked at then)
        if self.hub.is_none() || self.handing.is_some() {
            return;
        }
        // (a song is asked for here, and another device's beginning is heard before it sounds: the two were tapped within a
        // moment, and this one's number will be the higher)
        if self.follow.came && self.me.shell.clock() - self.follow.came_at < LOADS_MS {
            self.later(Due::Loads, LOADS_MS);
            return;
        }
        let stops = |p: &&Peer| self.follow.stops.as_ref().is_some_and(|(id, _)| *id == p.id);
        let all = self
            .peers
            .iter()
            .filter(|p| !stops(p))
            .map(|p| (self.began_there(p), p));
        let last = all.filter(|(n, _)| *n > self.follow.refused);
        let Some((n, p)) = last.max_by(|a, b| (a.0, &a.1.id).cmp(&(b.0, &b.1.id))) else {
            return;
        };
        match &self.remote {
            Some(r) if r.peer.id == p.id => {
                if !r.lost {
                    return;
                }
            }
            Some(r) => {
                let now = self.peers.iter().find(|p| p.id == r.peer.id);
                if now.is_some_and(|now| self.began_there(now) >= n) {
                    return;
                }
            }
            None if self.own_sounds() => {
                if (self.follow.mine, &self.me.my_id) >= (n, &p.id) {
                    return;
                }
            }
            // (nothing plays here and nobody looks: it follows once its app is opened)
            None if !self.me.shell.on_screen() => {
                if self.own() && n > self.follow.mine {
                    self.me.here.stay_silent();
                }
                return;
            }
            // (Spotify itself shows it here already, buttons and all)
            None if self.shown_by_spotify(p) => return,
            // (nor is what plays on a speaker of Spotify's put away)
            None if self.on_a_speaker() => return,
            None => {}
        }
        let to = p.clone();
        self.note(format!("follows {}, {n}", short(&to.id)));
        self.older_watchers_follow(&to.id);
        self.switch_to(to);
        if let Some(r) = &mut self.remote {
            r.by_itself = true;
        }
        self.may_end();
    }

    /// The remotes of this device go along. Those that number what begins do so by themselves.
    fn older_watchers_follow(&mut self, to: &str) {
        let older = |w: &String| self.peers.iter().any(|p| p.id == *w && p.began.is_none());
        let (go, stay): (Vec<_>, Vec<_>) = std::mem::take(&mut self.watchers)
            .into_iter()
            .filter(|w| w != to)
            .partition(older);
        self.watchers = stay;
        for w in go {
            self.talk(|h, now| h.hand_to(&w, to, true, now));
        }
    }

    /// This device has a playback of its own, which is kept while it is the remote of `to`.
    pub(super) fn keep_own(&mut self, to: &Peer) {
        let (title, elsewhere) = self.me.store.with(|s| {
            let title = s.track.as_ref().map(|t| t.title.clone());
            (title, s.output.remote())
        });
        // (Spotify plays one list for the account: this device's is gone once another one's plays)
        let is_kept = match self.me.here.queue() {
            Queue::Spotify => self.me.here.on_own_spotify() && to.source != SPOTIFY,
            _ => true,
        };
        if let Some(title) = title.filter(|_| is_kept && !elsewhere && !self.follow.others) {
            self.me.here.put_by();
            self.kept = Some(title);
        }
    }

    /// Where a new play of this remote plays: here, if it became one by itself and nothing of Spotify's plays there, as it would
    /// without following; else there.
    pub(super) fn plays_new_here(&self) -> bool {
        self.remote.as_ref().is_some_and(|r| {
            let src = r.last.as_ref().map(|s: &Session| &*s.current().src);
            r.by_itself && src.unwrap_or(&r.peer.source) != SPOTIFY
        })
    }

    /// Nothing sounds any more on the device this one follows by itself, or it is gone: after a while this one is as it was
    /// before.
    pub(super) fn may_end(&mut self) {
        let rests = self.kept.is_some()
            && self
                .remote
                .as_ref()
                .is_some_and(|r| r.by_itself && (r.lost || r.shown != Some(true)));
        if !rests {
            self.cancel(Due::Unfollow);
        } else if !self.timers.contains_key(&Due::Unfollow) {
            self.later(Due::Unfollow, UNFOLLOW_MS);
        }
    }

    pub(super) fn unfollow(&mut self) {
        self.note("is as before: nothing sounded there".into());
        self.end_as(true, true);
    }

    /// Spotify's own app, or another Connect device, had this one play: that began last.
    pub(super) fn spotify_came(&mut self) {
        if self.remote.is_some() {
            self.is_to_begin();
            self.end_remote(true);
        }
        self.me.here.spotify_takes();
    }

    /// What played here before this device followed another one plays on.
    pub(super) fn own_again(&mut self) {
        if self.remote.is_some() && self.kept.is_some() {
            self.is_to_begin();
            self.end_as(true, true);
            self.me.here.press(Press::Toggle);
        }
    }
}
