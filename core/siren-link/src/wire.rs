//! What Sirens say to each other inside the sealed box (docs/SIREN_LINK_PLAN.md §4): JSON, read as leniently as org.json
//! does, since the other device may be of another version.
//!
//!  - `here`  who this device is and what it plays now ([`Peer`]): on connecting, and when it changes. With `sounds`, what its
//!    own Spotify player gets its song in, for a device that sees that player on Spotify Connect, where nobody tells it; and
//!    with `plays`, what that player does with the account's playback, so that such a device need not ask Spotify.
//!    The first on a connection has `r`, random bytes for that connection's keys ([`crate::hub`]).
//!    With `stays`, the port where this device can be dialled also while nobody uses it, and with `rests`, that nobody does
//!    now: then both sides say a word seldom.
//!  - `take`  "play this here": a [`Session`]; `back` when it answers a give-back; `hid` the hand-over's id, `watch` whether
//!    the sender becomes this device's remote.
//!  - `got`   "I have hand-over `hid`": the sender stops at once.
//!  - `went`  "what came with `hid` plays here", or does not (`ok`): of a device whose `here` says `went`. When it does not, the
//!    sender plays it on.
//!  - `add`   a remote to the device it controls: "these `songs` into your queue", right after its song (`next`) or after
//!    those put there before; `aid` is that asking's id. To a device whose `here` says `adds`.
//!  - `added` "the songs of `aid` are in my queue", or are not (`ok`). An `add` that comes again is answered again and adds
//!    nothing.
//!  - `hand`  a remote to the device it controls: "hand your song to `to`"; with `done`, that device to its remotes: "it went
//!    to `to`".
//!  - `watch` "I am your remote now" (on), or no longer: the device playing sends `state` to its watchers.
//!  - `state` the playing device's session as it is now, with `q`, the playing song's quality, and `vol`, how loud that device
//!    is, once they are known.
//!    A session has a name, `gen`: a new play is a new one, one handed over keeps it.
//!    Beside the session a `state` says which of its device's it is, `rev` counting up from when that one started (`boot`), and
//!    the last button of this remote that is carried out there (`ack`, the button's `n`).
//!    When its queue has more songs than a `take` or a `state` names, that says with `more` which queue it is (`q`), how
//!    many songs it has (`n`) and where the first one named stands in it (`at`).
//!    Of a longer list of Spotify's own the `take` has the ids of all songs along: `list`, with the `ids` and where the one
//!    playing stands among them (`at`).
//!  - `q`     "songs of your queue `q`, please": `count` from the `from`-th on.
//!  - `qs`    those, each with its place in the order as picked (`ord`); none: that queue is not known any more.
//!  - `cmd`   a remote's button: toggle, next, prev, seek (ms), shuffle, repeat, jump (a row of 이어서 재생), back. Toggle,
//!    shuffle and repeat say what is wanted (`arg`; 0, by an older one: the other way), and each button has its number, `n`.
//!    And `volume` (0 to 100), to a device that says its own in its `state`.
//!    And `yield`, of a device that lost this one and went on with its song, or that plays another by the time this one has
//!    its: this one pauses what sounds here.
//!    With `spotify` the button is for this device's own Spotify player, which the sender sees on Spotify Connect without
//!    being a remote: it is pressed only while that player is what plays here. `arg` then says what is wanted, and a device
//!    that is so already does nothing: toggle 1 plays, 2 paused; shuffle 1 on, 2 off; repeat 1 off, 2 all, 3 one; prev 1 the
//!    song before, wherever this one is. 0: the other way, the next, as a remote's. volume: 0 to 100 of that player's.
//!  - `dig`, `doc`  what the devices keep the same: every document's name and hash, and one document.
//!  - `docp`  a piece of a document too long for one word, for a device whose `dig` says that it takes them (`long`).
//!  - `want`, `part`  a piece of a cover's file asked for, and that piece.
//!  - `lane`  "dial me for songs, and say `w`": to the device that dialled the talk ([`crate::lane`]).
//!  - `give`  "keep these songs of mine": the parcel's id `g` and its songs; the other fetches the files over lanes.
//!  - `gave`  how far that is: `done`, `had` (it had them already), `failed`, the song on its way, its percent, `st`.
//!  - `nogive`  the parcel is off, from either side.
//!  - `acct`  a word of the exchange `t` in which the user's sign-ins go to another device, from either side: `m`, sealed or proven by
//!    itself ([`crate::acct`]). The one that takes them speaks first, to a device whose `here` says that it is `passing`.
//!  - `acctdone`  how that ended there: the kinds it `took`, and those that `failed`.

use crate::session::{BEFORE, repeat_name, repeat_of, window};
use siren_play::state::{Quality, Repeat};
use siren_sync::entry::{LOCAL, SPOTIFY, of_stand_in};
use siren_text::json::{Object, Value};
use siren_text::{is_letter_or_digit_unit, len, take, trim};

pub const HERE: &str = "here";
pub const TAKE: &str = "take";
pub const WATCH: &str = "watch";
pub const STATE: &str = "state";
pub const CMD: &str = "cmd";
pub const GOT: &str = "got";
pub const HAND: &str = "hand";
pub const WENT: &str = "went";
pub const ADD: &str = "add";
pub const ADDED: &str = "added";
pub const DIG: &str = "dig";
pub const DOC: &str = "doc";
pub const DOC_PIECE: &str = "docp";
pub const WANT: &str = "want";
pub const PART: &str = "part";
pub const LANE: &str = "lane";
pub const GIVE: &str = "give";
pub const GAVE: &str = "gave";
pub const NO_GIVE: &str = "nogive";
pub const ACCT: &str = "acct";
pub const ACCT_DONE: &str = "acctdone";
pub const ASK: &str = "q";
pub const SONGS: &str = "qs";

/// Most songs a session carries on its way, and a piece of its queue: the playing one and those around it.
pub const MAX_SONGS: usize = 200;
/// Most ids of a Spotify list: they go along at once, in one frame.
pub const IDS_MAX: usize = 10_000;
/// A queue said to have more songs than this is none.
const QUEUE_MAX: usize = 1_000_000;
/// Songs after the playing one a `state` carries (이어서 재생 on the remote).
pub const STATE_NEXT: usize = 50;

/// One song as another Siren must find it: its source, that source's id, and what it is (a song file is found by name).
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Song {
    /// "spotify", "ytm" or "local".
    pub src: String,
    /// The Spotify track id, the video id, or the sending device's number of its file.
    pub id: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub duration_ms: i64,
    pub art: String,
    pub isrc: String,
    pub album_id: String,
    pub artist_id: String,
    /// A song file's uri on the sending device: only that device can open it.
    pub uri: String,
    /// The device whose song file it is, when that is not the session's own ([`Session::device`]): one played from another
    /// device's file.
    pub dev: String,
}

impl Song {
    /// Spotify's song `id`, of which no more is known.
    pub(crate) fn of_spotify(id: &str) -> Self {
        Self {
            src: SPOTIFY.into(),
            id: id.into(),
            ..Self::default()
        }
    }

    pub fn json(&self) -> Value {
        Object::new()
            .put("src", &*self.src)
            .put("id", &*self.id)
            .put("title", &*self.title)
            .put("artist", &*self.artist)
            .put("album", &*self.album)
            .put("ms", self.duration_ms)
            .put("art", &*self.art)
            .put("isrc", &*self.isrc)
            .put("albumId", &*self.album_id)
            .put("artistId", &*self.artist_id)
            .put("uri", &*self.uri)
            .put_if(!self.dev.is_empty(), "dev", &*self.dev)
            .into()
    }

    pub fn read(o: &Value) -> Option<Self> {
        let (src, id) = (o.text("src"), o.text("id"));
        if !o.is_object() || !["spotify", "ytm", "local"].contains(&&*src) || id.is_empty() {
            return None;
        }
        // (a shared playlist's row of another device's file, from a Siren up to 27.0102.2: it did not say whose)
        let uri = o.text("uri");
        if let Some((dev, id)) = of_stand_in(&uri).filter(|(dev, _)| src == LOCAL && valid_id(dev)) {
            let (dev, id) = (dev.to_owned(), id.to_owned());
            return Some(Self {
                id,
                dev,
                uri: String::new(),
                ..Self::words(o, src)
            });
        }
        Some(Self {
            id,
            uri,
            dev: Some(o.text("dev")).filter(|d| valid_id(d)).unwrap_or_default(),
            ..Self::words(o, src)
        })
    }

    fn words(o: &Value, src: String) -> Self {
        Self {
            src,
            title: o.text("title"),
            artist: o.text("artist"),
            album: o.text("album"),
            duration_ms: o.long("ms", 0),
            art: o.text("art"),
            isrc: o.text("isrc"),
            album_id: o.text("albumId"),
            artist_id: o.text("artistId"),
            ..Self::default()
        }
    }
}

/// Whose queue a session is.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Owner {
    /// Spotify's list.
    Spotify,
    /// The device's own player: song files, YouTube Music songs, a song's radio.
    Device,
    /// A shared playlist, or the app's queue of songs of every source.
    Mixed,
}

impl Owner {
    pub fn name(self) -> &'static str {
        match self {
            Self::Spotify => "spotify",
            Self::Device => "device",
            Self::Mixed => "mixed",
        }
    }

    pub fn of(name: &str) -> Option<Self> {
        [Self::Spotify, Self::Device, Self::Mixed]
            .into_iter()
            .find(|o| o.name() == name)
    }
}

/// The whole queue a session's songs are a part of.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Whole {
    /// Another one for other songs, and for the same ones in another order.
    pub q: String,
    /// How many songs it has.
    pub n: usize,
    /// Where the first of the session's songs stands in it.
    pub at: usize,
}

impl Whole {
    fn json(&self) -> Value {
        Object::new()
            .put("q", &*self.q)
            .put("n", self.n as i64)
            .put("at", self.at as i64)
            .into()
    }

    fn read(o: &Value) -> Option<Self> {
        let q = take(&o.text("q"), 32).to_owned();
        let of = |name: &str| o.get(name).and_then(place);
        let w = Self {
            q,
            n: of("n")?,
            at: of("at")?,
        };
        Some(w).filter(|w| !w.q.is_empty() && w.at <= w.n && w.n <= QUEUE_MAX)
    }
}

/// A song of a queue, where it plays in it and where it was picked.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Placed {
    pub plays: usize,
    pub picked: usize,
    pub song: Song,
}

/// Some songs of the queue `q`, in a row.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Piece {
    pub q: String,
    pub from: usize,
    pub songs: Vec<Placed>,
}

impl Piece {
    pub fn json(&self) -> Object {
        let picked: Vec<usize> = self.songs.iter().map(|s| s.picked).collect();
        let is_so = self.songs.iter().all(|s| s.picked == s.plays);
        Object::new()
            .put("q", &*self.q)
            .put("from", self.from as i64)
            .put(
                "songs",
                Value::Array(self.songs.iter().map(|s| s.song.json()).collect()),
            )
            .put_if(!is_so, "ord", places(&picked))
    }

    pub fn read(o: &Value) -> Option<Self> {
        let from = o.get("from").and_then(place).filter(|f| *f <= QUEUE_MAX)?;
        let rows = o.array("songs")?;
        let ord = o.array("ord").filter(|l| l.len() == rows.len()).unwrap_or_default();
        let placed = |(i, v): (usize, &Value)| {
            let plays = from + i;
            Some(Placed {
                plays,
                picked: ord.get(i).and_then(place).unwrap_or(plays),
                song: Song::read(v)?,
            })
        };
        Some(Self {
            q: take(&o.text("q"), 32).to_owned(),
            from,
            songs: rows.iter().take(MAX_SONGS).enumerate().filter_map(placed).collect(),
        })
    }
}

/// A playback any Siren can start again: whose queue it is, where it plays from, its songs and the playing one, the time.
#[derive(Debug, Clone, PartialEq)]
pub struct Session {
    /// Which one it is: the same wherever it goes, until something else is played. Empty: an older Siren does not say.
    pub id: String,
    pub owner: Owner,
    /// The place's kind as Kotlin names it ("PLAYLIST").
    pub kind: String,
    pub name: String,
    pub place: String,
    pub art: String,
    pub playlist: String,
    /// Never empty.
    pub songs: Vec<Song>,
    pub index: usize,
    /// Of each song its place in the whole queue as that was picked, when they play in another order and it is known; else
    /// empty.
    pub picked: Vec<usize>,
    /// None: they are all there are, as far as is known.
    pub whole: Option<Whole>,
    pub position_ms: i64,
    pub playing: bool,
    pub shuffle: bool,
    /// "off", "all" or "one".
    pub repeat: String,
    /// When `position_ms` was read, by the wall clock of the device that has this; on the way, by the sender's
    /// ([`Session::came`]). 0: the place does not run on.
    pub at_ms: i64,
    /// A YouTube Music song's radio: the receiver starts the playing song's radio.
    pub radio: bool,
    /// The device whose files the "local" songs are.
    pub device: String,
    /// The playing song's quality as the device playing knows it, only in its `state`.
    pub quality: Option<Quality>,
    /// How loud the device playing is, 0 to 100, only in its `state`; -1: not known.
    pub volume: i32,
}

/// What a `state` says beside its session.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Stamp {
    /// The run of its device's link, and which of that one's states it is. Empty: an older Siren does not say.
    pub boot: String,
    pub rev: i64,
    /// The last button of this remote that is carried out there.
    pub ack: i64,
}

impl Stamp {
    pub(crate) fn on(&self, o: Object) -> Object {
        if self.boot.is_empty() {
            return o;
        }
        o.put("boot", &*self.boot).put("rev", self.rev).put("ack", self.ack)
    }

    pub(crate) fn read(o: &Value) -> Self {
        Self {
            boot: take(&o.text("boot"), 32).to_owned(),
            rev: o.long("rev", 0),
            ack: o.long("ack", 0),
        }
    }
}

/// No song's place is read this long before it is used.
const LONGEST: i64 = 6 * 3_600_000;

impl Session {
    /// The same without its songs.
    pub(crate) fn bare(&self) -> Self {
        Self {
            id: self.id.clone(),
            owner: self.owner,
            kind: self.kind.clone(),
            name: self.name.clone(),
            place: self.place.clone(),
            art: self.art.clone(),
            playlist: self.playlist.clone(),
            songs: Vec::new(),
            index: 0,
            picked: Vec::new(),
            whole: self.whole.clone(),
            position_ms: self.position_ms,
            playing: self.playing,
            shuffle: self.shuffle,
            repeat: self.repeat.clone(),
            at_ms: self.at_ms,
            radio: self.radio,
            device: self.device.clone(),
            quality: self.quality.clone(),
            volume: self.volume,
        }
    }

    pub fn current(&self) -> &Song {
        &self.songs[self.index]
    }

    /// The device that has `x`, one of its "local" songs.
    pub fn owner_of<'a>(&'a self, x: &'a Song) -> &'a str {
        if x.dev.is_empty() { &self.device } else { &x.dev }
    }

    /// Its `i`-th song is `x` of `of`, another device's session: by its id, or as a song file goes by another there by its name.
    pub(crate) fn has_at(&self, i: usize, of: &Self, x: &Song) -> bool {
        self.songs.get(i).is_some_and(|y| {
            let own = y.src != "local" || self.owner_of(y) == of.owner_of(x);
            ((&y.src, &y.id) == (&x.src, &x.id) && own)
                || (!x.title.is_empty() && (&y.title, &y.artist) == (&x.title, &x.artist))
        })
    }

    /// What came at `now` in a word sent at `sent` by the sender's clock: the place was so old when it was sent, and is as
    /// old by this device's clock. The two clocks need not agree.
    pub(crate) fn came(self, sent: i64, now: i64) -> Self {
        Self {
            at_ms: match self.at_ms {
                at if at > 0 => now - (sent - at).clamp(0, LONGEST),
                _ => 0,
            },
            ..self
        }
    }

    /// Where the playing song is at `now` (wall clock) on this device.
    pub fn position_at(&self, now: i64) -> i64 {
        let p = if self.playing && self.at_ms > 0 {
            self.position_ms + (now - self.at_ms).clamp(0, LONGEST)
        } else {
            self.position_ms
        };
        match self.current().duration_ms {
            d if d > 0 => p.clamp(0, d),
            _ => p,
        }
    }

    /// Its queue, when that has songs the session does not name.
    pub fn more(&self) -> Option<&Whole> {
        self.whole.as_ref().filter(|w| w.n > self.songs.len())
    }

    /// What a list of Spotify's own needs beside the songs it names: of each song the id, and the place of the one playing. It
    /// is asked for as a whole, so that they can't come later.
    fn ids(&self) -> Option<Value> {
        if self.owner != Owner::Spotify || self.songs.len() <= MAX_SONGS {
            return None;
        }
        let w = window(self.songs.len(), self.index, IDS_MAX, IDS_MAX / 4);
        let ids: Vec<&str> = self.songs[w.clone()].iter().map(|s| &*s.id).collect();
        Some(
            Object::new()
                .put("ids", ids.join(","))
                .put("at", (self.index - w.start) as i64)
                .into(),
        )
    }

    /// Those, with what is known of them by the `songs` that were named, and where the `index`-th of these is.
    fn with_ids(o: &Value, songs: &[Song], index: usize) -> Option<(Vec<Song>, usize)> {
        let at = o.get("at").and_then(place)?;
        let text = o.text("ids");
        let ids: Vec<&str> = text.split(',').take(IDS_MAX).collect();
        let is_id = |id: &&str| !id.is_empty() && id.bytes().all(|b| b.is_ascii_alphanumeric());
        if ids.get(at) != Some(&&*songs[index].id) || !ids.iter().all(is_id) {
            return None;
        }
        let song = |(i, id): (usize, &&str)| {
            let named = (i + index).checked_sub(at).and_then(|i| songs.get(i));
            named
                .filter(|s| s.id == *id)
                .cloned()
                .unwrap_or_else(|| Song::of_spotify(id))
        };
        Some((ids.iter().enumerate().map(song).collect(), at))
    }

    pub fn json(&self) -> Value {
        // (those of Spotify's own: the others are cut before)
        let w = if self.owner == Owner::Spotify {
            window(self.songs.len(), self.index, MAX_SONGS, BEFORE)
        } else {
            0..self.songs.len()
        };
        let songs = &self.songs[w.clone()];
        Object::new()
            .put_if(!self.id.is_empty(), "gen", &*self.id)
            .put("owner", self.owner.name())
            .put("ctxKind", &*self.kind)
            .put("ctxName", &*self.name)
            .put("ctxUri", &*self.place)
            .put("ctxArt", &*self.art)
            .put("plId", &*self.playlist)
            .put("songs", Value::Array(songs.iter().map(Song::json).collect()))
            .put("index", (self.index - w.start) as i64)
            .put_some("list", self.ids())
            .put_if(self.picked.len() == songs.len(), "ord", places(&self.picked))
            .put_some("more", self.more().map(Whole::json))
            .put("pos", self.position_ms)
            .put("playing", self.playing)
            .put("shuffle", self.shuffle)
            .put("repeat", &*self.repeat)
            .put("at", self.at_ms)
            .put("radio", self.radio)
            .put("device", &*self.device)
            .put_some("q", self.quality.as_ref().map(quality_json))
            .put_if(self.volume >= 0, "vol", self.volume)
            .into()
    }

    pub fn read(o: &Value) -> Option<Self> {
        let owner = Owner::of(&o.text("owner"))?;
        let rows = o.array("songs")?;
        let (at, songs): (Vec<usize>, Vec<Song>) = rows
            .iter()
            .take(MAX_SONGS)
            .enumerate()
            .filter_map(|(i, v)| Some((i, Song::read(v)?)))
            .unzip();
        let last = songs.len().checked_sub(1)?;
        let index = usize::try_from(o.int("index", 0)).unwrap_or(0);
        let picked = o.array("ord").filter(|l| l.len() == rows.len()).unwrap_or_default();
        let picked = at.iter().map(|i| picked.get(*i).and_then(place)).collect::<Option<_>>();
        // (a song this version can't read is not there: the others keep their places)
        let index = at.partition_point(|i| *i < index).min(last);
        let list = o.child("list").filter(|_| owner == Owner::Spotify);
        let list = list.and_then(|l| Self::with_ids(l, &songs, index));
        let (songs, index) = list.unwrap_or((songs, index));
        Some(Self {
            id: take(&o.text("gen"), 32).to_owned(),
            owner,
            kind: o.text("ctxKind"),
            name: o.text("ctxName"),
            place: o.text("ctxUri"),
            art: o.text("ctxArt"),
            playlist: o.text("plId"),
            songs,
            index,
            picked: picked.unwrap_or_default(),
            whole: o.child("more").and_then(Whole::read),
            position_ms: o.long("pos", 0).max(0),
            playing: o.bool("playing", false),
            shuffle: o.bool("shuffle", false),
            repeat: o.text_or("repeat", "off"),
            at_ms: o.long("at", 0),
            radio: o.bool("radio", false),
            device: o.text("device"),
            quality: o.child("q").and_then(quality),
            volume: o.int("vol", -1).clamp(-1, 100),
        })
    }
}

fn places(l: &[usize]) -> Value {
    Value::Array(l.iter().map(|i| Value::from(*i as i64)).collect())
}

fn place(v: &Value) -> Option<usize> {
    v.as_long().and_then(|i| usize::try_from(i).ok())
}

fn quality_json(q: &Quality) -> Value {
    // (44.1, not the double nearest to the float)
    let khz = (f64::from(q.khz) * 1000.0).round() / 1000.0;
    Object::new()
        .put("codec", &*q.codec)
        .put("kbps", q.kbps)
        .put("bits", q.bits)
        .put("khz", Value::Double(khz))
        .into()
}

/// None when it names no codec. A figure out of any reason is 0, not known.
fn quality(o: &Value) -> Option<Quality> {
    let codec = take(trim(&o.text("codec")), 12).to_owned();
    if codec.is_empty() {
        return None;
    }
    let within = |name: &str, most: i32| Some(o.int(name, 0)).filter(|n| (0..=most).contains(n)).unwrap_or(0);
    let khz = o.double("khz", 0.0);
    Some(Quality {
        codec,
        kbps: within("kbps", 100_000),
        bits: within("bits", 64),
        khz: if (0.0..=10_000.0).contains(&khz) {
            khz as f32
        } else {
            0.0
        },
    })
}

/// A Spotify song sounding from a Siren's own player there, and what it comes in.
#[derive(Debug, Clone, PartialEq)]
pub struct Sounds {
    /// The player's id of the song, and its length: another device may know it by another id.
    pub song: String,
    pub duration_ms: i64,
    pub quality: Quality,
}

impl Sounds {
    fn json(&self) -> Value {
        Object::new()
            .put("song", &*self.song)
            .put("len", self.duration_ms)
            .put("q", quality_json(&self.quality))
            .into()
    }

    fn read(o: &Value) -> Option<Self> {
        Some(Self {
            song: take(&o.text("song"), 80).to_owned(),
            duration_ms: o.long("len", 0).max(0),
            quality: o.child("q").and_then(quality)?,
        })
    }
}

/// What a Siren's own Spotify player, which has the account's playback, is doing; whether it plays is its [`Peer::playing`].
#[derive(Debug, Clone, PartialEq)]
pub struct Plays {
    /// The player's id of the song, and its length: another device may know it by another id.
    pub song: String,
    pub duration_ms: i64,
    /// Where the song was at `at_ms` by the wall clock of the device that has this. On the way it is where the song is as it is
    /// sent, and it was there when it came: the two clocks need not agree.
    pub position_ms: i64,
    pub at_ms: i64,
    pub shuffle: bool,
    pub repeat: Repeat,
    /// The player's own on Spotify Connect, 0 to 100; -1: not known.
    pub volume: i32,
}

impl Plays {
    pub fn position_at(&self, now: i64, playing: bool) -> i64 {
        let ran = if playing { (now - self.at_ms).max(0) } else { 0 };
        let most = if self.duration_ms > 0 {
            self.duration_ms
        } else {
            i64::MAX
        };
        (self.position_ms + ran).clamp(0, most)
    }

    fn json(&self, playing: bool, now: i64) -> Value {
        Object::new()
            .put("song", &*self.song)
            .put("len", self.duration_ms)
            .put("pos", self.position_at(now, playing))
            .put("shuffle", self.shuffle)
            .put("repeat", repeat_name(self.repeat))
            .put_if(self.volume >= 0, "vol", self.volume)
            .into()
    }

    fn read(o: &Value) -> Option<Self> {
        Some(Self {
            song: Some(take(&o.text("song"), 80).to_owned()).filter(|s| !s.is_empty())?,
            duration_ms: o.long("len", 0).max(0),
            position_ms: o.long("pos", 0).max(0),
            at_ms: 0,
            shuffle: o.bool("shuffle", false),
            repeat: repeat_of(&o.text("repeat")),
            volume: Some(o.int("vol", -1)).filter(|v| (0..=100).contains(v)).unwrap_or(-1),
        })
    }
}

/// The most devices one passes on.
const MAX_OTHERS: usize = 16;

/// A Siren of the group that another one has a way to, as that one passes it on: who its players on Spotify Connect are.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Friend {
    pub id: String,
    pub name: String,
    /// As [`Peer::form`].
    pub form: String,
    pub spotify_device: String,
    pub spotify_name: String,
}

impl Friend {
    fn json(&self) -> Value {
        Object::new()
            .put("id", &*self.id)
            .put("name", &*self.name)
            .put("form", &*self.form)
            .put_if(!self.spotify_device.is_empty(), "spotifyDevice", &*self.spotify_device)
            .put_if(!self.spotify_name.is_empty(), "spotifyName", &*self.spotify_name)
            .into()
    }

    /// It is read as the same device's own word is.
    fn read(o: &Value) -> Option<Self> {
        Peer::read(o)?.friend()
    }
}

/// Another Siren of the group as it said itself in `here`: who it is and what it plays.
#[derive(Debug, Clone, Default, PartialEq)]
pub struct Peer {
    pub id: String,
    pub name: String,
    /// "PHONE", "FOLDABLE", "TABLET", "PC".
    pub form: String,
    pub app: String,
    /// Its own Spotify Connect device id, when it has one: that row is not listed twice.
    pub spotify_device: String,
    /// What its players are called on Spotify Connect: one name, though a PC's two players have an id each.
    pub spotify_name: String,
    pub title: String,
    pub artist: String,
    pub playing: bool,
    /// Whose song that is: "spotify", "ytm" or "local"; "": it has none, or is of a version that does not say.
    pub source: String,
    /// It lends its song files and takes others' ([`crate::lane`]).
    pub files: bool,
    /// None: its own Spotify player has no song, or it is not known (yet) what that comes in.
    pub sounds: Option<Sounds>,
    /// None: the account's playback is not on its own Spotify player, or it is of a version that does not say.
    pub plays: Option<Plays>,
    /// It shows a code for the user's sign-ins ([`crate::acct`]).
    pub passing: bool,
    /// It says of a song handed to it whether that plays there ([`WENT`]).
    pub went: bool,
    /// It takes songs a remote puts into its queue ([`ADD`]).
    pub adds: bool,
    /// Where it listens, when its link goes on while nobody uses it; 0: it does not, or is of a version that does not say.
    pub stays: u16,
    /// It is on for the others alone now.
    pub rests: bool,
    /// What sounds, or stands paused, is its own, and began as the so manyth of all that began on the group's devices
    /// ([`crate::link`], `follow`); 0: it has nothing of its own, or is a remote. None: it is of a version that does not say.
    pub began: Option<i64>,
    /// The Sirens it has a way to itself. Two PCs never find each other (neither is announced), but both have a way to the phone.
    pub others: Vec<Friend>,
}

impl Peer {
    /// As it is passed on; None: it told no name to know it by, or nothing of its players on Spotify Connect.
    pub fn friend(self) -> Option<Friend> {
        let told = !self.name.is_empty() && !(self.spotify_device.is_empty() && self.spotify_name.is_empty());
        told.then_some(Friend {
            id: self.id,
            name: self.name,
            form: self.form,
            spotify_device: self.spotify_device,
            spotify_name: self.spotify_name,
        })
    }

    /// Of `peers`, what is passed on, always in the same order: only a change is told.
    pub fn friends(peers: &[Peer]) -> Vec<Friend> {
        let mut all: Vec<_> = peers.iter().cloned().filter_map(Peer::friend).collect();
        all.sort_by(|a, b| a.id.cmp(&b.id));
        all.truncate(MAX_OTHERS);
        all
    }

    /// As it is said at `now`, by the wall clock its [`Plays`] is of.
    pub fn json(&self, now: i64) -> Value {
        Object::new()
            .put("id", &*self.id)
            .put("name", &*self.name)
            .put("form", &*self.form)
            .put("app", &*self.app)
            .put("spotifyDevice", &*self.spotify_device)
            .put_if(!self.spotify_name.is_empty(), "spotifyName", &*self.spotify_name)
            .put("title", &*self.title)
            .put("artist", &*self.artist)
            .put("playing", self.playing)
            .put_if(!self.source.is_empty(), "source", &*self.source)
            .put_if(self.files, "files", true)
            .put_some("sounds", self.sounds.as_ref().map(Sounds::json))
            .put_some("plays", self.plays.as_ref().map(|p| p.json(self.playing, now)))
            .put_if(self.passing, "passing", true)
            .put_if(self.went, "went", true)
            .put_if(self.adds, "adds", true)
            .put_if(self.stays != 0, "stays", i64::from(self.stays))
            .put_if(self.rests, "rests", true)
            .put_some("began", self.began)
            .put_if(
                !self.others.is_empty(),
                "others",
                Value::Array(self.others.iter().map(Friend::json).collect()),
            )
            .into()
    }

    pub fn read(o: &Value) -> Option<Self> {
        let id = o.text("id");
        let short = |name: &str, n: usize| take(&o.text(name), n).to_owned();
        valid_id(&id).then(|| Self {
            name: short("name", 60),
            form: o.text_or("form", "PHONE"),
            app: short("app", 32),
            spotify_device: short("spotifyDevice", 80),
            spotify_name: short("spotifyName", 80),
            title: short("title", 200),
            artist: short("artist", 200),
            playing: o.bool("playing", false),
            files: o.bool("files", false),
            source: short("source", 16),
            sounds: o.child("sounds").and_then(Sounds::read),
            plays: o.child("plays").and_then(Plays::read),
            passing: o.bool("passing", false),
            went: o.bool("went", false),
            adds: o.bool("adds", false),
            stays: u16::try_from(o.int("stays", 0)).unwrap_or(0),
            rests: o.bool("rests", false),
            began: o.has("began").then(|| o.long("began", 0).max(0)),
            others: o
                .array("others")
                .unwrap_or_default()
                .iter()
                .take(MAX_OTHERS)
                .filter_map(Friend::read)
                .collect(),
            id,
        })
    }
}

/// A device's id: 8 to 32 letters and digits.
pub fn valid_id(id: &str) -> bool {
    (8..=32).contains(&len(id)) && id.chars().all(is_letter_or_digit_unit)
}

/// The Sirens that started or stopped playing, play another song, or got or lost the account's playback on their own player:
/// Spotify's playback may have moved. A device coming or going alone is not that, nor is one that went from one song to the
/// next in its own music.
pub fn moved<'a>(before: &'a [Peer], now: &'a [Peer]) -> impl Iterator<Item = &'a Peer> {
    let own_music = |p: &Peer| !p.source.is_empty() && p.source != "spotify";
    now.iter().filter(move |p| {
        before.iter().rfind(|o| o.id == p.id).is_some_and(|o| {
            let another = o.playing != p.playing || (p.playing && o.title != p.title);
            (another && !(own_music(o) && own_music(p))) || o.plays.is_some() != p.plays.is_some()
        })
    })
}

pub fn playback_moved(before: &[Peer], now: &[Peer]) -> bool {
    moved(before, now).next().is_some()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_session_says_how_loud_the_device_is_only_when_it_is_known() {
        let text = |more: &str| {
            format!(r#"{{"owner":"device","songs":[{{"src":"ytm","id":"a","title":"b"}}],"index":0{more}}}"#)
        };
        let read = |more: &str| Session::read(&siren_text::json::object(&text(more)).unwrap()).unwrap();
        for (said, volume) in [
            ("", -1),
            (r#","vol":0"#, 0),
            (r#","vol":55"#, 55),
            (r#","vol":1000"#, 100),
            (r#","vol":-7"#, -1),
            (r#","vol":"loud""#, -1),
        ] {
            let s = read(said);
            assert_eq!(s.volume, volume, "{said}");
            assert_eq!(s.json().has("vol"), volume >= 0, "{said}");
        }
    }
}
