//! The songs of a long queue that a hand-over or a state does not name ([`Session::more`]). They are asked for a piece at a
//! time of the device that has them, once what came first plays; then they go into the queue here, or a remote knows them.

use super::*;
use crate::find::{self, Found, Rows};
use crate::session::{ALL, BEFORE, joined, keeps, part, piece, placed, window};
use crate::wire::{MAX_SONGS, Owner, Piece, Placed, Whole};
use siren_play::{More, Stand};
use std::ops::Range;

/// A piece that did not come is asked for again after this long,
const ASK_AGAIN_MS: i64 = 5_000;
/// and so many times at most: a device that left may be back by then.
const ASKS: u32 = 12;
/// A remote asks for a queue that is the same for this long: songs are often put in one after another.
const ASK_WHOLE_MS: i64 = 3_000;
/// What is to be handed on waits this long for the rest of its queue.
pub const REST_MS: i64 = 3_000;
/// A queue that was handed over can be asked for this long,
const GIVEN_MS: i64 = 10 * 60_000;
/// the last few of them.
const GIVEN: usize = 3;
/// The songs wait for the one that begins to sound, which is looked at this often.
const OPENING_MS: i64 = 500;

/// Songs of another device's queue on their way here.
pub(super) struct Fetch {
    peer: String,
    q: String,
    /// The places still to be asked for, the songs that come next first.
    left: VecDeque<Range<usize>>,
    songs: Vec<Placed>,
    /// How often the first of those was asked for.
    asked: u32,
}

impl Fetch {
    /// The songs at `want` of the queue `q`, without those at `have`.
    fn new(peer: &str, q: &str, want: Range<usize>, have: Range<usize>) -> Self {
        let mut left = VecDeque::new();
        let mut from = have.end.max(want.start);
        while from < want.end {
            let to = want.end.min(from + MAX_SONGS);
            left.push_back(from..to);
            from = to;
        }
        let mut to = have.start.min(want.end);
        while to > want.start {
            let from = to.saturating_sub(MAX_SONGS).max(want.start);
            left.push_back(from..to);
            to = from;
        }
        Self {
            peer: peer.into(),
            q: q.into(),
            left,
            songs: Vec::new(),
            asked: 0,
        }
    }

    /// Who is to be asked now, and for what; None: that is all there is, or will be.
    fn asks(&mut self) -> Option<(String, String, Range<usize>)> {
        let next = self.left.front().filter(|_| self.asked < ASKS)?.clone();
        self.asked += 1;
        Some((self.peer.clone(), self.q.clone(), next))
    }

    /// False: that is not what was asked for.
    fn took(&mut self, from: &str, p: &mut Piece) -> bool {
        let is_it = self.peer == from && self.q == p.q && self.left.front().is_some_and(|l| l.start == p.from);
        if is_it {
            self.asked = 0;
            self.left.pop_front();
            // (that device does not know this queue any more)
            if p.songs.is_empty() {
                self.left.clear();
            }
            self.songs.append(&mut p.songs);
        }
        is_it
    }
}

/// The rest of the queue that was handed over here.
pub(super) struct Filling {
    /// [`Desk::turn`] of that hand-over.
    turn: u64,
    /// Its session, without the songs.
    of: Session,
    fetch: Fetch,
    /// They are looked for among what this device has.
    looks: bool,
    found: Option<(Found, Vec<Stand>)>,
    /// How many of the songs it began with can't be had.
    missing: usize,
    /// It is to go on to this device then.
    then: Option<(Peer, Why)>,
}

impl Filling {
    /// What plays here is to be handed on when it is done.
    pub fn waits(&self) -> bool {
        self.then.is_some()
    }
}

/// A queue others may ask for.
pub(super) struct Given {
    session: Session,
    until: i64,
}

/// `s` as a queue of its own, to be asked for.
fn anew(s: Session) -> Session {
    let whole = Whole {
        q: new_id(),
        n: s.songs.len(),
        at: 0,
    };
    Session {
        whole: Some(whole),
        ..s
    }
}

impl Desk {
    // ---- what goes from here

    /// What plays here with its whole queue, or on the device this one is the remote of, as far as that is known.
    pub(super) fn whole(&self) -> Option<Session> {
        match &self.remote {
            Some(r) => r.plays(self.me.shell.wall()),
            None => self.current(ALL),
        }
    }

    /// What plays here goes to `to`, its queue as it came, if that is still on its way.
    pub(super) fn hand_on(&mut self, to: Peer, why: Why) {
        if let Some(f) = self.fills() {
            if f.then.replace((to, why)).is_none() {
                self.later(Due::Rest, REST_MS);
            }
            return;
        }
        match self.whole() {
            Some(s) => self.send(to, s, why),
            None if why == Why::Picked => self.attach(to),
            None => {}
        }
    }

    /// It waited long enough: with what there is.
    pub(super) fn give_now(&mut self) {
        if let Some(f) = self.fills() {
            f.fetch.left.clear();
            self.fill();
        }
    }

    /// `s`, and the part of it that goes on its way at once. The others are there to be asked for.
    pub(super) fn first_part(&mut self, s: Session) -> (Session, Session) {
        if s.owner == Owner::Spotify || s.songs.len() <= MAX_SONGS {
            let s = Session { whole: None, ..s };
            return (s.clone(), s);
        }
        let s = anew(s);
        self.keep_given(s.clone());
        let p = part(&s, MAX_SONGS, BEFORE);
        (s, p)
    }

    fn keep_given(&mut self, session: Session) {
        let until = self.me.shell.clock() + GIVEN_MS;
        self.given.push_back(Given { session, until });
        if self.given.len() > GIVEN {
            self.given.pop_front();
        }
        self.later(Due::Given, GIVEN_MS);
    }

    pub(super) fn forget_given(&mut self) {
        let clock = self.me.shell.clock();
        self.given.retain(|g| g.until > clock);
    }

    /// `to` asks for `n` songs of the queue `q`.
    pub(super) fn asked_for(&mut self, to: &str, q: &str, from: usize, n: usize) {
        let is_it = |s: &Session| s.whole.as_ref().is_some_and(|w| w.q == q);
        if !self.given.iter().any(|g| is_it(&g.session)) {
            let now = match &self.remote {
                Some(r) => r.whole.clone(),
                None => self.current(ALL),
            };
            if let Some(s) = now.filter(is_it) {
                self.keep_given(s);
            }
        }
        let of = self.given.iter().map(|g| &g.session).find(|s| is_it(s));
        let p = piece(of, q, from, n.min(MAX_SONGS));
        self.talk(|h, now| h.songs(to, &p, now));
    }

    /// The other device has `s`, and keeps no more songs than it does of its own queues; an older one takes only what came
    /// first.
    pub(super) fn say_cut(&self, s: &Session, asks: bool) {
        let n = s.whole.as_ref().map_or(0, |w| w.n).max(s.songs.len());
        let most = if asks { keeps(s.owner).0 } else { MAX_SONGS };
        // (what Spotify itself reads there is whole)
        let is_read = session::is_read_there(&s.place) || (asks && session::is_liked(&s.place));
        if n > most && !(s.owner == Owner::Spotify && is_read) {
            self.me.shell.say(Note::Cut(most, n));
        }
    }

    // ---- what came here

    /// What is on its way for the queue that plays here.
    fn fills(&mut self) -> Option<&mut Filling> {
        let turn = self.turn;
        self.filling.take_if(|f| f.turn != turn);
        self.filling.as_mut()
    }

    /// The songs `s` begins with here. The others go into its queue later; `from` has those it does not name.
    pub(super) fn begun(&mut self, s: Session, from: Option<&str>) -> Session {
        self.filling = None;
        let (s, fetch) = if s.owner == Owner::Spotify {
            return s;
        } else if s.songs.len() > MAX_SONGS {
            let s = anew(s);
            let p = part(&s, MAX_SONGS, BEFORE);
            let at = p.whole.as_ref().map_or(0, |w| w.at);
            let mut all = Fetch::new("", "", 0..0, 0..0);
            all.songs = placed(&s, at + p.songs.len()..s.songs.len());
            all.songs.extend(placed(&s, 0..at));
            (p, all)
        } else if let (Some(peer), Some(w)) = (from, s.more()) {
            let (most, before) = keeps(s.owner);
            let want = window(w.n, w.at + s.index, most, before);
            let fetch = Fetch::new(peer, &w.q, want, w.at..w.at + s.songs.len());
            (s, fetch)
        } else {
            return s;
        };
        self.filling = Some(Filling {
            turn: self.turn,
            of: s.bare(),
            fetch,
            looks: false,
            found: None,
            missing: 0,
            then: None,
        });
        s
    }

    /// So many of the songs it began with can't be had: said once, when all of them were looked for.
    pub(super) fn say_missing(&mut self, n: usize) {
        if let Some(f) = self.fills() {
            f.missing = n;
        } else if n > 0 {
            self.me.shell.say(Note::Missing(n));
        }
    }

    /// The next piece is asked for; when they are there, they are looked for here as those before were.
    pub(super) fn fill(&mut self) {
        let Some(f) = self.fills().filter(|f| !f.looks) else {
            return;
        };
        if let Some((to, q, at)) = f.fetch.asks() {
            self.talk(|h, now| h.ask(&to, &q, at.start, at.len(), now));
            self.later(Due::Fill, ASK_AGAIN_MS);
            return;
        }
        f.looks = true;
        let (of, songs, turn) = (f.of.clone(), std::mem::take(&mut f.fetch.songs), f.turn);
        self.cancel(Due::Fill);
        let me = self.me.clone();
        let looks = move || {
            let found = find::rest(&*me.shell, &of, &songs, &me.my_id, &|dev| me.lanes.is_there(dev));
            let stand = |s: &Placed| Stand {
                plays: s.plays,
                picked: s.picked,
            };
            let stands: Vec<Stand> = songs.iter().map(stand).collect();
            me.post(move |d| {
                if let Some(f) = d.fills().filter(|f| f.turn == turn) {
                    f.found = Some((found, stands));
                    d.put_in();
                }
            });
        };
        if thread::Builder::new()
            .name("siren-link-find".into())
            .spawn(looks)
            .is_err()
        {
            self.filling = None;
        }
    }

    /// The songs go into the queue, once the one that begins sounds.
    pub(super) fn put_in(&mut self) {
        let clock = self.me.shell.clock();
        let opening = self.starting.as_ref().is_some_and(|s| clock <= s.since + START_MS);
        if self.fills().is_none_or(|f| f.found.is_none()) {
            return;
        }
        let Some(f) = self.filling.take_if(|f| !opening || f.then.is_some()) else {
            self.later(Due::PutIn, OPENING_MS);
            return;
        };
        if let Some((found, stands)) = f.found {
            self.sought.extend(found.sought);
            let (at, songs): (Vec<usize>, More) = match found.rows {
                Rows::Songs(l) => {
                    let (at, l) = l.into_iter().map(|r| (r.at, r.song)).unzip();
                    (at, More::Songs(l))
                }
                Rows::Entries(l) => {
                    let (at, l) = l.into_iter().map(|r| (r.at, r.song)).unzip();
                    (at, More::Entries(l))
                }
            };
            if !at.is_empty() {
                self.me.here.more(songs, at.into_iter().map(|i| stands[i]).collect());
            }
            self.say_missing(f.missing + found.missing);
        }
        if let Some((to, why)) = f.then {
            self.cancel(Due::Rest);
            self.hand_on(to, why);
        }
    }

    pub(super) fn songs_came(&mut self, from: &str, mut p: Piece) {
        if self.fills().is_some_and(|f| !f.looks && f.fetch.took(from, &mut p)) {
            self.fill();
        } else if let Some(r) = &mut self.remote
            && let Some(f) = &mut r.asking
            && f.took(from, &mut p)
        {
            if f.left.is_empty() {
                let mut songs = std::mem::take(&mut f.songs);
                songs.sort_by_key(|s| s.plays);
                let last = r.last.as_ref().filter(|s| s.more().is_some_and(|w| w.q == p.q));
                if let Some(s) = last.and_then(|s| joined(s, songs)) {
                    r.whole = Some(s);
                }
                r.asking = None;
                self.cancel(Due::AskWhole);
                self.wants_whole();
            } else {
                self.ask_whole();
            }
        }
    }

    // ---- what a remote knows

    /// The device playing says what comes next, and `tells` how much more there is.
    pub(super) fn queue_said(&mut self, s: &Session, tells: bool) {
        let Some(r) = &mut self.remote else { return };
        let all = (tells && s.whole.is_none() && s.owner != Owner::Spotify).then(|| Whole {
            n: s.songs.len(),
            ..Whole::default()
        });
        let is_all = all.is_some();
        r.whole = match (r.whole.take(), s.more().cloned().or(all)) {
            // (as it is known: with this device's own names of its songs)
            (Some(w), Some(q)) if session::is_of(&w, s, &q) => {
                let first = w.whole.as_ref().map_or(0, |w| w.at);
                Some(Session {
                    index: q.at + s.index - first,
                    whole: Some(Whole { at: first, ..q }),
                    ..w
                })
            }
            _ if is_all => Some(s.clone()),
            (w, _) => w.and_then(|w| {
                let index = session::place_in(&w, s)?;
                Some(Session { index, ..w })
            }),
        };
        self.wants_whole();
    }

    /// Once for each queue.
    fn wants_whole(&mut self) {
        let wants = |r: &Remote| {
            let more = r.last.as_ref().and_then(Session::more);
            r.asking.is_none() && more.is_some_and(|q| q.q != r.asked && !r.knows(q))
        };
        if self.remote.as_ref().is_some_and(wants) && !self.timers.contains_key(&Due::AskWhole) {
            self.later(Due::AskWhole, ASK_WHOLE_MS);
        }
    }

    pub(super) fn ask_whole(&mut self) {
        let Some(r) = self.remote.as_mut().filter(|r| !r.lost) else {
            return;
        };
        if r.asking.is_none() {
            let Some((s, q)) = r.last.as_ref().and_then(|s| Some((s, s.more()?))) else {
                return;
            };
            if r.knows(q) {
                return;
            }
            let (most, before) = keeps(s.owner);
            let want = window(q.n, q.at + s.index, most, before);
            let fetch = Fetch::new(&r.peer.id, &q.q, want, 0..0);
            r.asked.clone_from(&q.q);
            r.asking = Some(fetch);
        }
        match r.asking.as_mut().and_then(Fetch::asks) {
            Some((to, q, at)) => {
                self.talk(|h, now| h.ask(&to, &q, at.start, at.len(), now));
                self.later(Due::AskWhole, ASK_AGAIN_MS);
            }
            None => r.asking = None,
        }
    }
}

impl Remote {
    fn knows(&self, q: &Whole) -> bool {
        let known = self.whole.as_ref().and_then(|w| w.whole.as_ref());
        known.is_some_and(|k| k.q == q.q)
    }
}
