//! [`Session`]s made from what plays here, and what a remote shows of another device's.

use crate::wire::{IDS_MAX, Owner, Peer, Piece, Placed, Plays, STATE_NEXT, Session, Song, Sounds, Whole};
use siren_play::list::SpotifyList;
use siren_play::mixed;
use siren_play::song::{self, PhoneSong};
use siren_play::spotify::is_siren_name;
use siren_play::state::{Output, OutputKind, Place, PlaceKind, Playback, Quality, Repeat, State, Track};
use siren_sync::entry::{Entry, LOCAL, SPOTIFY, YTM, of_link};
use std::collections::HashMap;
use std::hash::{DefaultHasher, Hash, Hasher};
use std::ops::Range;
use std::sync::Arc;

/// Songs kept before the playing one when a long queue is cut to [`crate::wire::MAX_SONGS`].
pub const BEFORE: usize = 20;
/// The place of a shared playlist.
const SHARED: &str = "upl:";
/// What the id of a shared playlist's copy begins with, as a hand-over brings it.
pub(crate) const COPY: &str = "link.";

/// No song of a queue is cut off.
pub(crate) const ALL: (usize, usize) = (usize::MAX, usize::MAX);

/// The wall clock and the monotonic one, read together, and who says it.
#[derive(Clone, Copy)]
pub struct Now<'a> {
    pub wall: i64,
    pub clock: i64,
    pub device: &'a str,
}

impl From<&Track> for Song {
    fn from(t: &Track) -> Self {
        let (src, id) = t.id.split_once(':').unwrap_or_default();
        Self {
            src: src.into(),
            id: id.into(),
            title: t.title.clone(),
            artist: t.artist.clone(),
            album: t.album.clone(),
            duration_ms: t.duration_ms,
            art: t.art.clone().unwrap_or_default(),
            album_id: t.album_id.clone(),
            artist_id: t.artist_id.clone(),
            ..Self::default()
        }
    }
}

impl From<&PhoneSong> for Song {
    fn from(s: &PhoneSong) -> Self {
        let what = Self {
            title: s.title.clone(),
            artist: s.artist.clone(),
            album: s.album_group.as_ref().unwrap_or(&s.album).clone(),
            duration_ms: s.duration_ms,
            ..Self::default()
        };
        match &s.ytm {
            Some(v) => Self {
                src: YTM.into(),
                id: v.clone(),
                art: s.art.clone(),
                album_id: s.ytm_album.clone(),
                artist_id: s.ytm_artist.clone(),
                ..what
            },
            // (a music server's song has the same id on every device)
            None => {
                let id = s.net.as_ref().map_or_else(|| s.id.to_string(), |n| format!("net.{n}"));
                file_of(id, s.uri.clone(), what)
            }
        }
    }
}

/// `what` as the song file `id`; one played from another device's file is told as that device's.
fn file_of(id: String, uri: String, what: Song) -> Song {
    let there = of_link(&id).map(|(dev, id)| (dev.to_owned(), id.to_owned()));
    let (dev, id, uri) = match there {
        Some((dev, id)) => (dev, id, String::new()),
        None => (String::new(), id, uri),
    };
    Song {
        src: LOCAL.into(),
        id,
        uri,
        dev,
        ..what
    }
}

/// None for a song of a shared playlist with neither an id nor a uri.
fn of_entry(e: &Entry) -> Option<Song> {
    let last = |uri: &str| uri.rsplit_once(':').map_or("", |(_, id)| id).to_owned();
    let (_, id) = e
        .track_id()?
        .split_once(':')
        .map(|(s, i)| (s.to_owned(), i.to_owned()))?;
    let local = e.is_local();
    let what = Song {
        src: if e.source == YTM { YTM } else { SPOTIFY }.into(),
        title: e.title.clone(),
        artist: e.artist.clone(),
        album: e.album.clone(),
        duration_ms: e.duration_ms,
        art: if local { String::new() } else { e.art.clone() },
        isrc: e.isrc.clone(),
        album_id: last(&e.album_uri),
        artist_id: last(&e.artist_uri),
        ..Song::default()
    };
    Some(if local {
        file_of(id, e.uri.clone(), what)
    } else {
        Song { id, ..what }
    })
}

/// Songs a remote puts into the queue of the device that plays, as they go there.
pub fn songs_of(songs: &[Entry]) -> Vec<Song> {
    songs.iter().filter_map(of_entry).collect()
}

/// Those as they came from the remote `from`, to be looked for here: its files are its own.
pub(crate) fn added(songs: Vec<Song>, from: &str, now: Now) -> Session {
    Session {
        device: from.into(),
        ..asked(Owner::Mixed, songs, 0, now)
    }
}

/// The part of a queue of `n` songs that goes with the `index`-th: at most `max`, from `before` songs before it.
pub fn window(n: usize, index: usize, max: usize, before: usize) -> Range<usize> {
    let from = index
        .min(n.saturating_sub(1))
        .saturating_sub(before)
        .min(n.saturating_sub(max));
    from..n.min(from + max)
}

pub(crate) fn repeat_name(r: Repeat) -> &'static str {
    match r {
        Repeat::All => "all",
        Repeat::One => "one",
        Repeat::Off => "off",
    }
}

pub fn repeat_of(name: &str) -> Repeat {
    match name {
        "all" => Repeat::All,
        "one" => Repeat::One,
        _ => Repeat::Off,
    }
}

const KINDS: [(PlaceKind, &str); 6] = [
    (PlaceKind::Album, "ALBUM"),
    (PlaceKind::Playlist, "PLAYLIST"),
    (PlaceKind::Artist, "ARTIST"),
    (PlaceKind::Autoplay, "AUTOPLAY"),
    (PlaceKind::Queue, "QUEUE"),
    (PlaceKind::None, "NONE"),
];

fn kind_name(k: PlaceKind) -> &'static str {
    KINDS.iter().find(|(x, _)| *x == k).map_or("NONE", |(_, n)| n)
}

fn kind_of(name: &str) -> PlaceKind {
    KINDS
        .iter()
        .find(|(_, n)| *n == name)
        .map_or(PlaceKind::None, |(k, _)| *k)
}

/// Where `s` says it plays from.
pub(crate) fn place_of(s: &Session) -> Place {
    let some = |t: &String| (!t.is_empty()).then(|| t.clone());
    Place {
        kind: kind_of(&s.kind),
        name: s.name.clone(),
        art: some(&s.art),
        uri: some(&s.place),
        count: 0,
    }
}

fn session(owner: Owner, st: &State, place: &Place, songs: Vec<Song>, index: usize, now: Now) -> Session {
    Session {
        id: String::new(),
        owner,
        kind: kind_name(place.kind).into(),
        name: place.name.clone(),
        place: place.uri.clone().unwrap_or_default(),
        art: place.art.clone().unwrap_or_default(),
        playlist: String::new(),
        songs,
        index,
        picked: Vec::new(),
        whole: None,
        position_ms: st.playback.position_at(now.clock),
        playing: st.playback.playing,
        shuffle: st.shuffle,
        repeat: repeat_name(st.repeat).into(),
        at_ms: now.wall,
        radio: false,
        device: now.device.into(),
        quality: None,
        volume: -1,
    }
}

/// Spotify plays (in Siren's own player, or 폴백 모드's stand-in for its list): the playing song and the `next` after it;
/// the place's uri lets the other device play the whole playlist or album from this song.
pub fn spotify(st: &State, next: usize, now: Now) -> Option<Session> {
    let is_spotify = |t: &&Track| t.id.starts_with("spotify:");
    let t = st.track.as_ref().filter(is_spotify)?;
    let songs = [t]
        .into_iter()
        .chain(st.up_next.iter().filter(is_spotify).take(next))
        .map(Song::from)
        .collect();
    Some(session(Owner::Spotify, st, &st.context, songs, 0, now))
}

/// Spotify's own list, which the other device reads there: a playlist or an album.
pub(crate) fn is_read_there(place: &str) -> bool {
    [":playlist:", ":album:"].iter().any(|k| place.contains(k))
}

/// And one that is that only where the same account is signed in: the liked songs.
pub(crate) fn is_liked(place: &str) -> bool {
    place.ends_with(":collection")
}

/// `s`, what Spotify plays and the songs it says come next, with all the others of the list it was asked to play. As it is
/// when that is no list of the app's, or not the one playing.
pub(crate) fn with_list(s: Session, l: &SpotifyList) -> Session {
    let is_place = l.context.as_ref().is_none_or(|c| s.place.is_empty() || *c == s.place);
    if is_read_there(&s.place) || !is_place {
        return s;
    }
    let named: HashMap<&str, &Song> = s.songs.iter().rev().map(|x| (&*x.id, x)).collect();
    let (rows, songs): (Vec<usize>, Vec<Song>) = (0..)
        .zip(l.uris.iter())
        .filter_map(|(i, u)| {
            let id = u.strip_prefix("spotify:track:")?;
            Some((i, named.get(id).map_or_else(|| Song::of_spotify(id), |x| (*x).clone())))
        })
        .unzip();
    let near = rows.partition_point(|i| *i < l.at.unwrap_or(0));
    let all = Session {
        songs,
        index: near,
        whole: None,
        ..s.clone()
    };
    let Some(index) = place_in(&all, &s) else { return s };
    // (the same song in a list that was played before this one)
    let next = s.songs.get(s.index + 1..).unwrap_or_default();
    if !next.is_empty() && !next.iter().any(|x| all.songs.contains(x)) {
        return s;
    }
    let mut told = s.clone();
    if s.shuffle {
        // (the player there shuffles the list itself: it has it in its own order, and what was queued by hand comes first)
        let (at, mut i) = (s.index, 0..);
        told.songs
            .retain(|x| i.next().is_some_and(|i| i <= at) || !all.songs.contains(x));
    }
    Session {
        picked: Vec::new(),
        ..filled(&told, &Session { index, ..all })
    }
}

/// The device's own player plays: its queue as it is. `picked`: as in [`SharedQueue`].
pub fn device<S: AsRef<PhoneSong>>(
    queue: &[S],
    picked: &[usize],
    index: usize,
    st: &State,
    radio: bool,
    (max, before): (usize, usize),
    now: Now,
) -> Option<Session> {
    let at = index.min(queue.len().checked_sub(1)?);
    let w = window(queue.len(), at, max, before);
    let songs = queue[w.clone()].iter().map(|s| s.as_ref().into()).collect();
    Some(Session {
        radio,
        picked: picks(picked, w.clone()),
        whole: Some(Whole {
            q: name_of(queue.iter().map(|s| s.as_ref()).map(|s| (&s.ytm, &s.net, s.id)), picked),
            n: queue.len(),
            at: w.start,
        }),
        ..session(Owner::Device, st, &st.context, songs, at - w.start, now)
    })
}

/// How many songs of a queue of another device's a player here takes, and of those how many before the one it is on: what it
/// keeps of its own when the app is closed, so that none go then. Of Spotify's what goes over at once.
pub(crate) fn keeps(owner: Owner) -> (usize, usize) {
    match owner {
        Owner::Spotify => (IDS_MAX, IDS_MAX / 4),
        Owner::Mixed => (mixed::KEPT_MAX, mixed::KEPT_BEFORE),
        _ => (song::KEPT_MAX, song::KEPT_MAX / 4),
    }
}

/// What the queue of these songs is called, which were picked in this order.
fn name_of(songs: impl Iterator<Item = impl Hash>, picked: &[usize]) -> String {
    let mut h = DefaultHasher::new();
    songs.for_each(|s| s.hash(&mut h));
    picked.hash(&mut h);
    format!("{:x}", h.finish())
}

/// The part of `s` around its song that goes on its way at once: at most `max` songs, from `before` ones before it.
pub fn part(s: &Session, max: usize, before: usize) -> Session {
    let w = window(s.songs.len(), s.index, max, before);
    Session {
        index: s.index - w.start,
        picked: s.picked.get(w.clone()).unwrap_or_default().to_vec(),
        whole: s.whole.as_ref().map(|q| Whole {
            at: q.at + w.start,
            ..q.clone()
        }),
        songs: s.songs[w].to_vec(),
        ..s.bare()
    }
}

/// The songs of `s` at `rows`, and where they stand in its queue.
pub(crate) fn placed(s: &Session, rows: Range<usize>) -> Vec<Placed> {
    let from = s.whole.as_ref().map_or(0, |q| q.at);
    let one = |i: usize| Placed {
        plays: from + i,
        picked: s.picked.get(i).copied().unwrap_or(from + i),
        song: s.songs[i].clone(),
    };
    rows.map(one).collect()
}

/// `n` songs of its queue `q` from the `from`-th on, as far as `s` has them.
pub(crate) fn piece(s: Option<&Session>, q: &str, from: usize, n: usize) -> Piece {
    let of = |s: &Session| {
        let first = s.whole.as_ref().map_or(0, |q| q.at);
        let at = |place: usize| place.saturating_sub(first).min(s.songs.len());
        // (one before the first it has: none, as that place is not known)
        (from >= first).then(|| placed(s, at(from)..at(from.saturating_add(n))))
    };
    Piece {
        q: q.into(),
        from,
        songs: s.and_then(of).unwrap_or_default(),
    }
}

/// The queue `songs`, in the order they play, as a session; `s` was a part of it.
pub(crate) fn joined(s: &Session, songs: Vec<Placed>) -> Option<Session> {
    let first = songs.first()?.plays;
    let on = s.whole.as_ref()?.at + s.index;
    Some(Session {
        index: songs.iter().position(|x| x.plays == on)?,
        picked: if s.shuffle {
            songs.iter().map(|x| x.picked).collect()
        } else {
            Vec::new()
        },
        whole: s.whole.as_ref().map(|q| Whole { at: first, ..q.clone() }),
        songs: songs.into_iter().map(|x| x.song).collect(),
        ..s.bare()
    })
}

/// Of the songs at `rows` of a queue their places in the order they were picked in, which `picked` has for all of it; empty
/// when it has not.
fn picks(picked: &[usize], rows: impl Iterator<Item = usize>) -> Vec<usize> {
    rows.map(|i| picked.get(i).copied())
        .collect::<Option<_>>()
        .unwrap_or_default()
}

/// A shared playlist, or the app's queue of songs of every source.
pub struct SharedQueue<'a> {
    /// In the order it plays.
    pub queue: &'a [Entry],
    pub index: usize,
    /// Of each song its place in the order they were picked in; empty: the one they play in.
    pub picked: &'a [usize],
    pub of: List<'a>,
}

/// What the songs of a [`SharedQueue`] are.
pub enum List<'a> {
    Playlist {
        id: &'a str,
        name: &'a str,
        art: Option<String>,
    },
    /// Songs of any source, from this place.
    Place(&'a Place),
}

pub fn mixed(q: &SharedQueue, st: &State, (max, before): (usize, usize), now: Now) -> Option<Session> {
    let at = q.index.min(q.queue.len().checked_sub(1)?);
    let w = window(q.queue.len(), at, max, before);
    let from = w.start;
    let (rows, songs): (Vec<usize>, Vec<Song>) = w.filter_map(|i| Some((i, of_entry(&q.queue[i])?))).unzip();
    if songs.is_empty() {
        return None;
    }
    let index = rows.iter().position(|i| *i == at).unwrap_or(0);
    let place = match &q.of {
        List::Playlist { id, name, art } => Place {
            kind: PlaceKind::Playlist,
            name: (*name).into(),
            art: art.clone(),
            uri: Some(format!("{SHARED}{id}")),
            count: 0,
        },
        List::Place(p) => (*p).clone(),
    };
    Some(Session {
        playlist: match q.of {
            List::Playlist { id, .. } => id.into(),
            List::Place(_) => String::new(),
        },
        picked: picks(q.picked, rows.into_iter()),
        whole: Some(Whole {
            q: name_of(q.queue.iter().map(|e| (&e.source, &e.id, &e.uri)), q.picked),
            n: q.queue.len(),
            at: from,
        }),
        ..session(Owner::Mixed, st, &place, songs, index, now)
    })
}

/// `s` with the quality of what `st` plays (`own_spotify`: what this device's own Spotify player gets), for this device's
/// remotes. Not while the two name different songs (a shared playlist on its way to its next song): the last song's figures
/// never go out with the next one. `stand_in`: the player's id of what plays in place of the session's song.
pub fn with_quality(s: Session, st: &State, own_spotify: Option<Quality>, stand_in: Option<&str>) -> Session {
    let x = s.current();
    let same = st.track.as_ref().is_some_and(|t| {
        t.id.split_once(':') == Some((&x.src, &x.id))
            || stand_in == Some(&*t.id)
            || (x.src == LOCAL && t.id.starts_with("local:") && t.title == x.title && t.artist == x.artist)
            || (x.src == SPOTIFY && t.id.starts_with("spotify:") && is_edition(x, t))
    });
    let quality = if same { quality_of(st, own_spotify) } else { None };
    Session { quality, ..s }
}

/// Spotify may play a list's song under the id of another edition of the same recording.
fn is_edition(x: &Song, t: &Track) -> bool {
    const OFF_MS: i64 = 2_000;
    x.title == t.title && x.duration_ms > 0 && (x.duration_ms - t.duration_ms).abs() <= OFF_MS
}

/// What this device's own Spotify player gets the song of `st` in, for the devices that see it on Spotify Connect.
pub(crate) fn sounds(st: &State, own_spotify: Option<Quality>) -> Option<Sounds> {
    let t = st.track.as_ref().filter(|t| t.id.starts_with("spotify:"))?;
    let elsewhere = matches!(st.output.kind, OutputKind::Connect | OutputKind::Siren);
    Some(Sounds {
        song: t.id.clone(),
        duration_ms: t.duration_ms,
        quality: own_spotify.filter(|_| !elsewhere)?,
    })
}

/// What this device's own Spotify player, which has the account's playback, does. `volume`: that player's.
pub(crate) fn plays(st: &State, volume: i32, now: Now) -> Option<Plays> {
    let t = st.track.as_ref().filter(|t| t.id.starts_with("spotify:"))?;
    Some(Plays {
        song: t.id.clone(),
        duration_ms: t.duration_ms,
        position_ms: st.playback.position_at(now.clock).max(0),
        at_ms: now.wall,
        shuffle: st.shuffle,
        repeat: st.repeat,
        volume,
    })
}

/// The quality of what `st` plays; None when it cannot be known. (Spotify tells no other device's. What the Siren there told
/// is in `st`; one that told nothing plays through the same web player, all but a PC's Soloist, which is a "Speaker".)
pub(crate) fn quality_of(st: &State, own_spotify: Option<Quality>) -> Option<Quality> {
    let web = || Quality {
        codec: "AAC".into(),
        kbps: 256,
        bits: 0,
        khz: 44.1,
    };
    let of_spotify = st.track.as_ref()?.id.starts_with("spotify:");
    match st.output.kind {
        OutputKind::Siren => st.quality.clone(),
        OutputKind::Connect => {
            let by_web = is_siren_name(&st.output.name) && !st.output.form.eq_ignore_ascii_case("speaker");
            let told = || st.quality.clone().or_else(|| by_web.then(web));
            of_spotify.then(told).flatten()
        }
        _ if of_spotify => own_spotify,
        _ => st.quality.clone(),
    }
}

/// A list asked for here while this device is another's remote, to play over there from its first moment.
fn asked(owner: Owner, songs: Vec<Song>, index: usize, now: Now) -> Session {
    let st = State {
        playback: Playback {
            playing: true,
            ..Playback::default()
        },
        ..State::default()
    };
    Session {
        kind: String::new(),
        position_ms: 0,
        ..session(owner, &st, &Place::none(), songs, index, now)
    }
}

/// The place in a list of `n` songs; None: it has none.
fn at(index: i32, n: usize) -> Option<usize> {
    Some(usize::try_from(index).unwrap_or(0).min(n.checked_sub(1)?))
}

pub fn spotify_list(place: Option<&str>, uris: &[String], index: i32, now: Now) -> Option<Session> {
    let index = at(index, uris.len())?;
    let place = place.unwrap_or_default();
    let kind = if place.contains(":album:") {
        PlaceKind::Album
    } else if place.contains(":playlist:") {
        PlaceKind::Playlist
    } else {
        PlaceKind::None
    };
    let song = |uri: &String| Song::of_spotify(uri.rsplit(':').next().unwrap_or_default());
    Some(Session {
        kind: kind_name(kind).into(),
        place: place.into(),
        ..asked(Owner::Spotify, uris.iter().map(song).collect(), index, now)
    })
}

/// `key`, `title`: the album or artist they are played from. `picked`: as in [`SharedQueue`], for a list to play shuffled.
pub fn device_list(
    list: &[PhoneSong],
    picked: &[usize],
    index: i32,
    key: Option<String>,
    title: Option<String>,
    radio: bool,
    now: Now,
) -> Option<Session> {
    let index = at(index, list.len())?;
    Some(Session {
        kind: if radio { "PLAYLIST".into() } else { String::new() },
        name: title.unwrap_or_default(),
        place: key.unwrap_or_default(),
        radio,
        shuffle: !picked.is_empty(),
        picked: picked.to_vec(),
        ..asked(Owner::Device, list.iter().map(Song::from).collect(), index, now)
    })
}

pub fn mixed_list(q: &SharedQueue, shuffle: bool, now: Now) -> Option<Session> {
    let s = mixed(q, &State::default(), ALL, now)?;
    Some(Session {
        position_ms: 0,
        playing: true,
        shuffle,
        picked: if shuffle { s.picked } else { Vec::new() },
        ..s
    })
}

/// The place of the playlist itself, also where it plays as the copy that came with a hand-over.
fn of_list(place: &str) -> &str {
    place
        .strip_prefix(SHARED)
        .map_or(place, |id| id.strip_prefix(COPY).unwrap_or(id))
}

/// Whether `whole` is the queue `q`, which `state` is of, song for song as far as that names them.
pub(crate) fn is_of(whole: &Session, state: &Session, q: &Whole) -> bool {
    let first = whole.whole.as_ref().map_or(0, |q| q.at);
    let Some(at) = q.at.checked_sub(first) else {
        return false;
    };
    let as_picked = |i: usize| {
        state.picked.is_empty() || whole.picked.get(at + i).copied().unwrap_or(first + at + i) == state.picked[i]
    };
    whole.owner == state.owner
        && first + whole.songs.len() == q.n
        && of_list(&whole.place) == of_list(&state.place)
        && (0..state.songs.len()).all(|i| whole.has_at(at + i, state, &state.songs[i]) && as_picked(i))
}

/// Where in `whole` the song is that `state` plays; None: it is another queue's. Of a song that stands there more than once
/// the one followed by the song that follows, then the nearest to where `whole` was, then the later one.
pub(crate) fn place_in(whole: &Session, state: &Session) -> Option<usize> {
    if whole.owner != state.owner || of_list(&whole.place) != of_list(&state.place) {
        return None;
    }
    let now = state.current();
    let next = state.songs.get(state.index + 1);
    let off = |i: usize| (i.abs_diff(whole.index), i < whole.index);
    (0..whole.songs.len())
        .filter(|i| whole.has_at(*i, state, now))
        .min_by_key(|i| (!next.is_some_and(|n| whole.has_at(i + 1, state, n)), off(*i)))
}

/// `state`, which names the songs that come next alone, as the whole queue it is a part of: `whole` is that as it was known
/// before, on the same song. What comes next is as the state says, and after the songs it names as it was.
pub(crate) fn filled(state: &Session, whole: &Session) -> Session {
    let (at, n) = (whole.index, whole.songs.len());
    let told = &state.songs[state.index..];
    // (Spotify names as many as it likes)
    let ends = state.owner != Owner::Spotify && (state.index > 0 || state.songs.len() <= STATE_NEXT);
    let mut used = vec![false; n];
    let mut places = Vec::new();
    let mut next = Vec::with_capacity(told.len());
    for x in told {
        let i = (at..n).chain(0..at).find(|i| !used[*i] && whole.has_at(*i, state, x));
        let song = match i {
            // (by this device's own name of it)
            Some(i) => whole.songs[i].clone(),
            None if x.src == LOCAL => Song {
                dev: state.owner_of(x).into(),
                ..x.clone()
            },
            None => x.clone(),
        };
        next.push((i, song));
        if let Some(i) = i {
            used[i] = true;
            places.push(i);
        }
    }
    // (shuffled anew there, or moved: then what was not named may still come)
    let after = if places.is_sorted() {
        places.last().map_or(n, |i| i + 1)
    } else {
        at + 1
    };
    let left = |r: Range<usize>| r.filter(|i| !used[*i]).map(|i| (Some(i), whole.songs[i].clone()));
    let mut rows: Vec<(Option<usize>, Song)> = left(0..at).collect();
    let index = rows.len();
    rows.append(&mut next);
    if !ends {
        rows.extend(left(after..n));
    }
    let (rows, songs): (Vec<_>, Vec<_>) = rows.into_iter().unzip();
    Session {
        songs,
        index,
        picked: if state.shuffle {
            picks_of(&rows, whole)
        } else {
            Vec::new()
        },
        whole: None,
        position_ms: state.position_ms,
        playing: state.playing,
        shuffle: state.shuffle,
        repeat: state.repeat.clone(),
        at_ms: state.at_ms,
        quality: None,
        volume: -1,
        id: state.id.clone(),
        ..whole.clone()
    }
}

/// The places of a shuffled queue's songs in the order they were picked in: `rows` says which of `whole`'s each is. One it has
/// not was put in there after the song before it.
fn picks_of(rows: &[Option<usize>], whole: &Session) -> Vec<usize> {
    let mut last = (0, 0);
    let keys: Vec<(usize, usize)> = rows
        .iter()
        .map(|row| {
            last = match row {
                Some(i) => (whole.picked.get(*i).unwrap_or(i) + 1, 0),
                None => (last.0, last.1 + 1),
            };
            last
        })
        .collect();
    let mut by_pick: Vec<usize> = (0..keys.len()).collect();
    by_pick.sort_by_key(|i| keys[*i]);
    let mut picked = vec![0; keys.len()];
    for (place, i) in by_pick.into_iter().enumerate() {
        picked[i] = place;
    }
    picked
}

/// How a song of `peer`'s shows on a remote: a song file of that device is not this one's, so it gets an id of its own (no
/// lyrics, likes or picture of this device's file of the same number are taken for it), unless `mine` says which file of this
/// device it is.
pub fn track(s: &Song, peer: &str, mine: &dyn Fn(&Song) -> Option<String>) -> Track {
    let local = s.src == LOCAL;
    let id = match &*s.src {
        LOCAL => mine(s).unwrap_or_else(|| {
            let of = if s.dev.is_empty() { peer } else { &s.dev };
            format!("local:link.{of}.{}", s.id)
        }),
        YTM => format!("ytm:{}", s.id),
        _ => format!("spotify:{}", s.id),
    };
    Track {
        id,
        title: s.title.clone(),
        artist: s.artist.clone(),
        album: s.album.clone(),
        duration_ms: s.duration_ms,
        art: Some(s.art.clone()).filter(|a| !a.is_empty() && !local),
        liked: false,
        album_id: s.album_id.clone(),
        artist_id: s.artist_id.clone(),
        app_liked: false,
    }
}

/// `st` as the remote of `peer` shows it: that device's song, list, place, time, shuffle and repeat.
pub fn view(st: &State, s: &Session, peer: &Peer, now: Now, mine: &dyn Fn(&Song) -> Option<String>) -> State {
    /// Farther from where it was shown than this, the song was moved.
    const SEEK_MS: i64 = 2500;
    let mut tracks = s.songs[s.index..].iter().map(|x| track(x, &peer.id, mine));
    let t = tracks.next().expect("a session has its playing song");
    let next: Vec<Track> = tracks.take(STATE_NEXT).collect();
    let place = s.position_at(now.wall);
    let mut v = st.clone();
    let duration_ms = t.duration_ms;
    // (once told of this song there, its figures stay until others are)
    let told = v
        .quality
        .take()
        .filter(|_| v.is_on(&t.id) && v.output.kind == OutputKind::Siren && v.output.id == peer.id);
    if v.is_on(&t.id) {
        if (v.playback.position_at(now.clock) - place).abs() > SEEK_MS {
            v.playback.seek_mark += 1;
        }
        v.up_next = Arc::new(next);
    } else {
        v.go_to(t, next);
    }
    v.context = place_of(s);
    v.playback = Playback {
        playing: s.playing,
        position_ms: place,
        reported_at_ms: now.clock,
        duration_ms,
        seek_mark: v.playback.seek_mark,
        ..Playback::default()
    };
    v.shuffle = s.shuffle;
    v.repeat = repeat_of(&s.repeat);
    v.output = Output {
        id: peer.id.clone(),
        name: peer.name.clone(),
        kind: OutputKind::Siren,
        form: peer.form.clone(),
    };
    v.quality = s.quality.clone().or(told);
    v
}
