//! The group's talk, whatever carries it: who is there, sealing and opening every message, dropping what is not the
//! group's or comes again. The carrier brings what came and carries out what [`Out`] says.
//!
//! A frame is the sender's device id (one byte of length, then the id) and the sealed box ([`crate::seal`]). Each side says
//! `here` as its first word. When the other's has random bytes (`r`), that only tells this connection's keys: who is there
//! counts once it is said again with them, for the first word may be one that somebody on the Wi-Fi recorded.

use crate::acct;
use crate::random;
use crate::seal::{FIRST, Replay, Seal, Talk, in_time};
use crate::wire::{
    ACCT, ACCT_DONE, ADD, ADDED, ASK, CMD, DIG, DOC, DOC_PIECE, Friend, GAVE, GIVE, GOT, HAND, HERE, LANE, MAX_SONGS,
    NO_GIVE, PART, Peer, Piece, SONGS, STATE, Session, Song, Stamp, TAKE, WANT, WATCH, WENT, valid_id,
};
use siren_text::json::{Object, Value, object};
use siren_text::web::{base64, mime_base64};
use siren_text::{take, units};
use std::collections::HashSet;

const PING: &str = "ping";
/// Every so often each device hears a word, so that a way that died without closing is found.
pub const TICK_MS: i64 = 15_000;
/// A way nothing came on for this long is closed.
const SILENT_MS: i64 = 50_000;
/// To and from a device that rests ([`Peer::rests`]) a word goes only this often, for each one wakes it up. A little less
/// than four ticks.
const SELDOM_MS: i64 = 4 * TICK_MS - 5_000;
/// And so long nothing may come from it, or to it.
const SILENT_AT_REST_MS: i64 = 200_000;
/// A device whose link stays on while nobody uses it answers a `ping` when it has said nothing for this long: its own clock
/// stands still while it sleeps, and what comes in is what wakes it.
const ANSWER_MS: i64 = 10_000;
/// The longest word of an `acct` exchange: a piece, sealed, and its length.
const ACCT_WORD: usize = acct::MAX + 64;
/// More kinds of sign-ins than there are.
const KINDS: usize = 16;

/// One way to one other device.
pub type Way = u64;

#[derive(Debug, PartialEq)]
pub enum Out {
    Frame(Way, Vec<u8>),
    Close(Way),
    /// The devices in reach are others now, or say something else of themselves.
    Peers,
    /// The way to this device is a new one, maybe in place of one that only this end still had: what it was told before may be
    /// forgotten there.
    NewWay(String),
    /// This device of the group is not heard, its clock being so far (ms) ahead of this one's, or behind: one with an older
    /// Siren, for the others the clocks don't matter. Once for each, until it is in reach.
    Clock(String, i64),
    Heard(Box<Heard>),
}

/// What another device said, or that it is there no more.
#[derive(Debug, PartialEq)]
pub enum Heard {
    /// `hid`: the hand-over's id, to be answered with `got` ("" from an older version's remote, for its own new play).
    Take {
        from: Peer,
        session: Session,
        back: bool,
        hid: String,
        watch: bool,
    },
    Got {
        from: Peer,
        hid: String,
    },
    /// What it answered `hid` for plays there, or does not (`ok`).
    Went {
        from: Peer,
        hid: String,
        ok: bool,
    },
    /// A remote's songs for this device's queue; `id` names the asking, which may come again.
    Add {
        from: Peer,
        id: String,
        next: bool,
        songs: Vec<Song>,
    },
    /// The songs of its asking `id` are in that device's queue, or are not (`ok`).
    Added {
        from: Peer,
        id: String,
        ok: bool,
    },
    Hand {
        from: Peer,
        to: String,
        done: bool,
    },
    State {
        from: Peer,
        session: Session,
        stamp: Stamp,
    },
    /// It wants `n` songs of this device's queue `q`, from the `at`-th on.
    Ask {
        from: Peer,
        q: String,
        at: usize,
        n: usize,
    },
    /// Songs of its queue; none: it does not know that queue any more.
    Songs {
        from: Peer,
        piece: Piece,
    },
    Watch {
        from: Peer,
        on: bool,
    },
    Cmd {
        from: Peer,
        cmd: String,
        arg: i64,
        /// Counts up with that device's buttons; 0: an older one does not say.
        n: i64,
        /// For the Spotify player alone ([`crate::wire`]).
        spotify: bool,
    },
    /// `dig`, `doc`, `want` or `part` ([`crate::wire`]).
    Sync {
        from: Peer,
        kind: &'static str,
        body: Value,
    },
    /// It wants to be dialled, and to hear `word` first ([`crate::lane`]).
    Lane {
        from: Peer,
        word: String,
    },
    /// `give`, `gave` or `nogive` ([`crate::wire`]).
    Parcel {
        from: Peer,
        kind: &'static str,
        body: Value,
    },
    /// A word of the exchange `id` ([`crate::acct`]).
    Acct {
        from: Peer,
        id: String,
        word: Vec<u8>,
    },
    /// How that ended there, by the names of the kinds.
    AcctDone {
        from: Peer,
        id: String,
        took: Vec<String>,
        failed: Vec<String>,
    },
    Gone(Peer),
}

struct Line {
    way: Way,
    /// The random bytes of this side's first word.
    mine: [u8; FIRST],
    /// Once the other side's are known; none with an older Siren.
    talk: Option<Talk>,
    peer: Option<Peer>,
    heard_at: i64,
    said_at: i64,
}

pub struct Hub {
    my_id: String,
    seal: Seal,
    lines: Vec<Line>,
    replay: Replay,
    /// The devices said to have another time.
    off: HashSet<String>,
    me: Peer,
    peers: Vec<Peer>,
    out: Vec<Out>,
}

impl Hub {
    pub fn new(my_id: &str, seal: Seal) -> Self {
        Self {
            my_id: my_id.to_owned(),
            seal,
            lines: Vec::new(),
            replay: Replay::default(),
            off: HashSet::new(),
            me: Peer {
                id: my_id.to_owned(),
                form: "PHONE".into(),
                ..Peer::default()
            },
            peers: Vec::new(),
            out: Vec::new(),
        }
    }

    /// What there is to do since the last time.
    pub fn out(&mut self) -> Vec<Out> {
        std::mem::take(&mut self.out)
    }

    /// The other devices of the group in reach, by name.
    pub fn peers(&self) -> &[Peer] {
        &self.peers
    }

    pub fn peer(&self, id: &str) -> Option<&Peer> {
        self.peers.iter().find(|p| p.id == id)
    }

    /// As this device tells of itself.
    pub fn me(&self) -> &Peer {
        &self.me
    }

    /// When something was heard of `id` last.
    pub fn heard_at(&self, id: &str) -> Option<i64> {
        self.lines.iter().filter(|l| l.is_to(id)).map(|l| l.heard_at).max()
    }

    /// How this device tells of itself; a change goes to everyone.
    pub fn set_me(&mut self, me: Peer, now: i64) {
        if me == self.me {
            return;
        }
        if self.me.rests != me.rests {
            // (silence was longer until now, or may be from now on)
            self.lines.iter_mut().for_each(|l| l.heard_at = now);
        }
        self.me = me;
        for i in 0..self.lines.len() {
            if self.lines[i].peer.is_some() {
                self.say(self.lines[i].way, HERE, Object::new().put("p", self.me.json(now)), now);
            }
        }
    }

    /// The devices this one has a way to are others, or told something else of themselves.
    pub fn set_others(&mut self, others: Vec<Friend>, now: i64) {
        self.set_me(
            Peer {
                others,
                ..self.me.clone()
            },
            now,
        );
    }

    /// A new way to a device (dialled or taken): it is told who this one is at once.
    pub fn opened(&mut self, way: Way, now: i64) {
        self.lines.push(Line {
            way,
            mine: random(),
            talk: None,
            peer: None,
            heard_at: now,
            said_at: now,
        });
        self.say(way, HERE, Object::new().put("p", self.me.json(now)), now);
    }

    pub fn closed(&mut self, way: Way) {
        let Some(i) = self.lines.iter().position(|l| l.way == way) else {
            return;
        };
        let Some(p) = self.lines.remove(i).peer else { return };
        if !self.lines.iter().any(|l| l.is_to(&p.id)) {
            self.publish();
            self.out.push(Out::Heard(Heard::Gone(p).into()));
        }
    }

    pub fn received(&mut self, way: Way, frame: &[u8], now: i64) {
        if let Some(h) = self.read(way, frame, now) {
            self.out.push(Out::Heard(h.into()));
        }
    }

    fn read(&mut self, way: Way, frame: &[u8], now: i64) -> Option<Heard> {
        let at = self.lines.iter().position(|l| l.way == way)?;
        let (n, rest) = frame.split_first()?;
        let (from, sealed) = rest.split_at_checked(usize::from(*n))?;
        let from = std::str::from_utf8(from).ok()?;
        if !valid_id(from) || from == self.my_id {
            return None;
        }
        let line = &mut self.lines[at];
        let of_this_way = line.talk.is_some();
        let plain = match &mut line.talk {
            Some(t) => Some(t).filter(|t| t.other() == from)?.open(sealed)?,
            None => self.seal.open(from, sealed)?,
        };
        let o = object(&String::from_utf8_lossy(&plain)).ok()?;
        let (kind, sent) = (o.text("k"), o.long("ts", 0));
        if !of_this_way {
            if kind == HERE && o.has("r") {
                let theirs = mime_base64(&o.text("r")).and_then(|r| r.try_into().ok());
                let theirs = theirs.filter(|_| line.peer.is_none())?;
                line.talk = Some(self.seal.talk((&self.my_id, &line.mine), (from, &theirs)));
                self.say(way, HERE, Object::new().put("p", self.me.json(now)), now);
                return None;
            }
            if !in_time(sent, now) {
                self.other_time(way, from, sent - now);
                return None;
            }
            if !self.replay.fresh(o.long("mid", 0), sent, now) {
                return None;
            }
        }
        if kind == HERE {
            let p = o.child("p").and_then(Peer::read).filter(|p| p.id == from)?;
            self.here(at, p, now);
            return None;
        }
        let line = &mut self.lines[at];
        let from = line.peer.clone().filter(|p| p.id == from)?;
        line.heard_at = now;
        if kind == PING {
            if self.me.stays != 0 && !(0..ANSWER_MS).contains(&(now - line.said_at)) {
                self.say(way, PING, Object::new(), now);
            }
            return None;
        }
        let session = || Some(o.child("s").and_then(Session::read)?.came(sent, now));
        let short = |name: &str| take(&o.text(name), 32).to_owned();
        Some(match &*kind {
            TAKE => Heard::Take {
                from,
                session: session()?,
                back: o.bool("back", false),
                hid: short("hid"),
                watch: o.bool("watch", true),
            },
            GOT => Heard::Got {
                from,
                hid: Some(short("hid")).filter(|h| !h.is_empty())?,
            },
            WENT => Heard::Went {
                from,
                hid: Some(short("hid")).filter(|h| !h.is_empty())?,
                ok: o.bool("ok", true),
            },
            ADD => Heard::Add {
                from,
                id: Some(short("aid")).filter(|a| !a.is_empty())?,
                next: o.bool("next", false),
                songs: {
                    let rows = o.array("songs")?;
                    rows.iter().take(MAX_SONGS).filter_map(Song::read).collect()
                },
            },
            ADDED => Heard::Added {
                from,
                id: Some(short("aid")).filter(|a| !a.is_empty())?,
                ok: o.bool("ok", false),
            },
            HAND => Heard::Hand {
                from,
                to: Some(o.text("to")).filter(|t| valid_id(t))?,
                done: o.bool("done", false),
            },
            STATE => Heard::State {
                from,
                session: session()?,
                stamp: Stamp::read(&o),
            },
            ASK => Heard::Ask {
                from,
                q: Some(short("q")).filter(|q| !q.is_empty())?,
                at: usize::try_from(o.int("from", 0)).ok()?,
                n: usize::try_from(o.int("count", 0)).ok()?,
            },
            SONGS => Heard::Songs {
                from,
                piece: Piece::read(&o)?,
            },
            WATCH => Heard::Watch {
                from,
                on: o.bool("on", false),
            },
            CMD => Heard::Cmd {
                from,
                cmd: o.text("c"),
                arg: o.long("arg", 0),
                n: o.long("n", 0),
                spotify: o.bool("spotify", false),
            },
            LANE => Heard::Lane {
                from,
                word: Some(short("w")).filter(|w| !w.is_empty())?,
            },
            ACCT => Heard::Acct {
                from,
                id: Some(short("t")).filter(|t| !t.is_empty())?,
                word: mime_base64(&o.text("m")).filter(|w| (1..=ACCT_WORD).contains(&w.len()))?,
            },
            ACCT_DONE => {
                let names = |name: &str| {
                    let all = o.array(name).unwrap_or_default().iter().take(KINDS);
                    all.map(|n| take(&n.as_text(), 24).to_owned()).collect()
                };
                Heard::AcctDone {
                    from,
                    id: short("t"),
                    took: names("took"),
                    failed: names("failed"),
                }
            }
            k if let Some(kind) = [GIVE, GAVE, NO_GIVE].into_iter().find(|s| *s == k) => {
                Heard::Parcel { from, kind, body: o }
            }
            k => Heard::Sync {
                from,
                kind: [DIG, DOC, DOC_PIECE, WANT, PART].into_iter().find(|s| *s == k)?,
                body: o,
            },
        })
    }

    /// A word of `from` came on `way` from another time. Not when it is heard on another way: then somebody on the Wi-Fi sends
    /// again what it said once.
    fn other_time(&mut self, way: Way, from: &str, by: i64) {
        if !self.lines.iter().any(|l| l.way != way && l.is_to(from)) && self.off.insert(from.to_owned()) {
            self.out.push(Out::Clock(from.to_owned(), by));
        }
    }

    fn here(&mut self, at: usize, mut p: Peer, now: i64) {
        let id = p.id.clone();
        // (its place is where the song is now)
        if let Some(x) = &mut p.plays {
            x.at_ms = now;
        }
        let line = &mut self.lines[at];
        let (way, first) = (line.way, line.peer.is_none());
        line.peer = Some(p);
        line.heard_at = now;
        // (one way per device: an older one to the same device goes)
        if first {
            for old in self.lines.extract_if(.., |l| l.way != way && l.is_to(&id)) {
                self.out.push(Out::Close(old.way));
            }
            self.off.remove(&id);
            self.out.push(Out::NewWay(id));
        }
        self.publish();
    }

    pub fn take(&mut self, to: &str, s: &Session, back: bool, hid: &str, watch: bool, now: i64) -> bool {
        let body = Object::new()
            .put("s", s.json())
            .put("back", back)
            .put("hid", hid)
            .put("watch", watch);
        self.send(to, TAKE, body, now)
    }

    pub fn got(&mut self, to: &str, hid: &str, now: i64) -> bool {
        self.send(to, GOT, Object::new().put("hid", hid), now)
    }

    pub fn went(&mut self, to: &str, hid: &str, ok: bool, now: i64) -> bool {
        self.send(to, WENT, Object::new().put("hid", hid).put("ok", ok), now)
    }

    pub fn add(&mut self, to: &str, id: &str, songs: &[Song], next: bool, now: i64) -> bool {
        let body = Object::new()
            .put("aid", id)
            .put("next", next)
            .put("songs", Value::Array(songs.iter().map(Song::json).collect()));
        self.send(to, ADD, body, now)
    }

    pub fn added(&mut self, to: &str, id: &str, ok: bool, now: i64) -> bool {
        self.send(to, ADDED, Object::new().put("aid", id).put("ok", ok), now)
    }

    pub fn hand_to(&mut self, to: &str, target: &str, done: bool, now: i64) -> bool {
        self.send(to, HAND, Object::new().put("to", target).put("done", done), now)
    }

    pub fn state(&mut self, to: &str, s: &Session, stamp: &Stamp, now: i64) -> bool {
        self.send(to, STATE, stamp.on(Object::new().put("s", s.json())), now)
    }

    pub fn ask(&mut self, to: &str, q: &str, from: usize, n: usize, now: i64) -> bool {
        let body = Object::new()
            .put("q", q)
            .put("from", from as i64)
            .put("count", n as i64);
        self.send(to, ASK, body, now)
    }

    pub fn songs(&mut self, to: &str, p: &Piece, now: i64) -> bool {
        self.send(to, SONGS, p.json(), now)
    }

    pub fn watch(&mut self, to: &str, on: bool, now: i64) -> bool {
        self.send(to, WATCH, Object::new().put("on", on), now)
    }

    /// `n`: the number of the button, 0 for what is none.
    pub fn cmd(&mut self, to: &str, cmd: &str, arg: i64, n: i64, now: i64) -> bool {
        let body = Object::new().put("c", cmd).put("arg", arg).put_if(n != 0, "n", n);
        self.send(to, CMD, body, now)
    }

    /// A button for the Spotify player of `to`.
    pub fn cmd_spotify(&mut self, to: &str, cmd: &str, arg: i64, now: i64) -> bool {
        let body = Object::new().put("c", cmd).put("arg", arg).put("spotify", true);
        self.send(to, CMD, body, now)
    }

    /// False when `to` is not in reach now.
    pub fn send(&mut self, to: &str, kind: &str, body: Object, now: i64) -> bool {
        let way = self.way_to(to);
        if let Some(way) = way {
            self.say(way, kind, body, now);
        }
        way.is_some()
    }

    /// The way frames to device `id` go.
    pub fn way_to(&self, id: &str) -> Option<Way> {
        self.lines.iter().rfind(|l| l.is_to(id)).map(|l| l.way)
    }

    /// Every [`TICK_MS`].
    pub fn tick(&mut self, now: i64) {
        let i_rest = self.me.rests;
        let rests = |l: &Line| i_rest || l.peer.as_ref().is_some_and(|p| p.rests);
        self.close_where(|l| now - l.heard_at > if rests(l) { SILENT_AT_REST_MS } else { SILENT_MS });
        let due = |l: &&Line| l.peer.is_some() && !(rests(l) && (0..SELDOM_MS).contains(&(now - l.said_at)));
        let there: Vec<Way> = self.lines.iter().filter(due).map(|l| l.way).collect();
        for way in there {
            self.say(way, PING, Object::new(), now);
        }
    }

    /// The way to `id` is closed when nothing came on it for `ms`: a device shown playing sends its state every few
    /// seconds, so its silence tells much sooner than [`SILENT_MS`] that it left the Wi-Fi without a word.
    pub fn check(&mut self, id: &str, ms: i64, now: i64) {
        self.close_where(|l| l.is_to(id) && now - l.heard_at > ms);
    }

    /// Every way closed: the link switched off, the Wi-Fi gone.
    pub fn close_all(&mut self) {
        self.close_where(|_| true);
    }

    fn close_where(&mut self, which: impl Fn(&Line) -> bool) {
        let these: Vec<Way> = self.lines.iter().filter(|l| which(l)).map(|l| l.way).collect();
        for way in these {
            self.out.push(Out::Close(way));
            self.closed(way);
        }
    }

    fn say(&mut self, way: Way, kind: &str, body: Object, now: i64) {
        let Some(line) = self.lines.iter_mut().find(|l| l.way == way) else {
            return;
        };
        line.said_at = now;
        let body = body.put("k", kind).put("ts", now);
        let sealed = match &mut line.talk {
            Some(t) => t.seal(Value::from(body).written().as_bytes()),
            None => {
                // (every `here` to an older Siren has them too: a newer one that hears it again then knows better)
                let said = body
                    .put("mid", i64::from_le_bytes(random()))
                    .put_if(kind == HERE, "r", base64(&line.mine));
                self.seal.seal(&self.my_id, Value::from(said).written().as_bytes())
            }
        };
        let id = self.my_id.as_bytes();
        let frame = [&[id.len() as u8], id, &sealed].concat();
        self.out.push(Out::Frame(way, frame));
    }

    fn publish(&mut self) {
        let mut all: Vec<Peer> = Vec::new();
        for p in self.lines.iter().filter_map(|l| l.peer.as_ref()) {
            if !all.iter().any(|o| o.id == p.id) {
                all.push(p.clone());
            }
        }
        all.sort_by_cached_key(|p| units(&p.name.to_lowercase()));
        if all != self.peers {
            self.peers = all;
            self.out.push(Out::Peers);
        }
    }
}

impl Line {
    fn is_to(&self, id: &str) -> bool {
        self.peer.as_ref().is_some_and(|p| p.id == id)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::wire::{Owner, Song};

    const NOW: i64 = 1_700_000_000_000;
    const WAY: Way = 1;

    fn hub(id: &str) -> Hub {
        Hub::new(id, Seal::new(&[7; 32], "group"))
    }

    /// What `h` says, each word as it goes over the way.
    fn frames(h: &mut Hub) -> Vec<Vec<u8>> {
        let of = |o| if let Out::Frame(_, f) = o { Some(f) } else { None };
        h.out().into_iter().filter_map(of).collect()
    }

    /// Two hubs on one way, the clock of the second `skew` ahead of the first's.
    fn two(skew: i64) -> (Hub, Hub) {
        let (mut a, mut b) = (hub("phonephone"), hub("tabtabtab1"));
        a.opened(WAY, NOW);
        b.opened(WAY, NOW + skew);
        loop {
            let (of_a, of_b) = (frames(&mut a), frames(&mut b));
            if of_a.is_empty() && of_b.is_empty() {
                return (a, b);
            }
            of_b.iter().for_each(|f| a.received(WAY, f, NOW));
            of_a.iter().for_each(|f| b.received(WAY, f, NOW + skew));
        }
    }

    fn song(at_ms: i64) -> Session {
        let song = Song {
            src: "ytm".into(),
            id: "abcdefghijk".into(),
            ..Song::default()
        };
        Session {
            id: String::new(),
            owner: Owner::Device,
            kind: String::new(),
            name: String::new(),
            place: String::new(),
            art: String::new(),
            playlist: String::new(),
            songs: vec![song],
            index: 0,
            picked: Vec::new(),
            whole: None,
            position_ms: 30_000,
            playing: true,
            shuffle: false,
            repeat: "off".into(),
            at_ms,
            radio: false,
            device: "phonephone".into(),
            quality: None,
            volume: -1,
        }
    }

    /// What goes back and forth in `ms`, `a` ticking and `b` asleep: the words each said, and whether they still have each
    /// other.
    fn goes_on(a: &mut Hub, b: &mut Hub, ms: i64) -> (usize, usize, bool) {
        let (mut of_a, mut of_b) = (0, 0);
        for at in 1..=ms / TICK_MS {
            let now = NOW + at * TICK_MS;
            a.tick(now);
            loop {
                let (x, y) = (frames(a), frames(b));
                if x.is_empty() && y.is_empty() {
                    break;
                }
                (of_a, of_b) = (of_a + x.len(), of_b + y.len());
                x.iter().for_each(|f| b.received(WAY, f, now));
                y.iter().for_each(|f| a.received(WAY, f, now));
            }
        }
        (of_a, of_b, a.peers().len() == 1 && b.peers().len() == 1)
    }

    #[test]
    fn a_device_that_rests_is_woken_once_a_minute_and_answers() {
        let rests = |h: &mut Hub, stays, rests| {
            let me = Peer {
                stays,
                rests,
                ..h.me().clone()
            };
            h.set_me(me, NOW);
        };
        let tell = |a: &mut Hub, b: &mut Hub| frames(b).iter().for_each(|f| a.received(WAY, f, NOW));
        // neither stays on: one asleep is gone
        let (mut a, mut b) = two(0);
        assert!(!goes_on(&mut a, &mut b, 120_000).2);
        // (an older Siren is not told that it rests: it asks as often as before, and is answered)
        let (mut a, mut b) = two(0);
        rests(&mut b, 40_000, false);
        tell(&mut a, &mut b);
        assert_eq!(goes_on(&mut a, &mut b, 600_000), (40, 40, true));
        let (mut a, mut b) = two(0);
        rests(&mut b, 40_000, true);
        tell(&mut a, &mut b);
        assert_eq!(goes_on(&mut a, &mut b, 600_000), (10, 10, true));
    }

    #[test]
    fn a_place_is_as_old_as_it_was_when_it_was_sent() {
        for skew in [0, 40_000, -40_000, 86_400_000] {
            let (mut a, mut b) = two(skew);
            let now = NOW + skew + 250;
            for (at, there) in [
                (NOW - 7_000, now - 7_000),
                (NOW, now),
                // (no place runs on from a time to come, nor longer than any song)
                (NOW + 5_000, now),
                (1, now - 6 * 3_600_000),
                // (the place does not run on)
                (0, 0),
            ] {
                a.take("tabtabtab1", &song(at), false, "hid", true, NOW);
                a.state("tabtabtab1", &song(at), &Stamp::default(), NOW);
                for f in frames(&mut a) {
                    b.received(WAY, &f, now);
                }
                let heard: Vec<i64> = b
                    .out()
                    .into_iter()
                    .map(|o| match o {
                        Out::Heard(h) => match *h {
                            Heard::Take { session, .. } | Heard::State { session, .. } => session.at_ms,
                            h => panic!("{h:?}"),
                        },
                        o => panic!("{o:?}"),
                    })
                    .collect();
                assert_eq!(heard, [there, there], "{skew}, {at}");
            }
        }
    }
}
