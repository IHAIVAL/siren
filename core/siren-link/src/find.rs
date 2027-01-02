//! The songs of another device's session as this device can play them: its own files, then those of the device that has them,
//! read from there while they play ([`crate::lane`]), YouTube Music for the rest. A song that can't be had keeps its place as
//! the song file it is on its device, which the players pass over while that device is not in reach.

use crate::link::Shell;
use crate::wire::{Owner, Placed, Session, Song, valid_id};
use siren_play::entry_of;
use siren_play::song::PhoneSong;
use siren_sync::entry::{Entry, LOCAL, SPOTIFY, YTM, of_server};
use siren_text::is_letter_or_digit_unit;
use std::cell::OnceCell;
use std::collections::HashMap;

/// Looking the songs up on YouTube Music stops after this long.
const LOOK_MS: i64 = 6_000;
/// Songs after the playing one that are looked up there; those further on when they come as near ([`again`]).
pub(crate) const AHEAD: usize = 10;

/// A song of the session in the queue here.
#[derive(Debug, Clone, PartialEq)]
pub(crate) struct Row<T> {
    /// Its place in the session.
    pub at: usize,
    pub song: T,
    /// False: it only keeps its place, until the device that has its file is in reach.
    pub plays: bool,
}

#[derive(Debug, Clone, PartialEq)]
pub(crate) enum Rows {
    Songs(Vec<Row<PhoneSong>>),
    Entries(Vec<Row<Entry>>),
}

/// A song that only keeps its place and was not looked for on YouTube Music yet.
#[derive(Debug, Clone, PartialEq)]
pub(crate) struct Sought {
    /// The player's id of the song in its place.
    pub id: String,
    owner: String,
    song: Song,
}

#[derive(Debug, Clone, PartialEq)]
pub(crate) struct Found {
    pub rows: Rows,
    /// How many of the session's songs can't be played here now.
    pub missing: usize,
    pub sought: Vec<Sought>,
}

/// Looks for the songs of one session, in this order of places.
struct Search<'a> {
    shell: &'a dyn Shell,
    my_id: &'a str,
    /// The devices in reach that lend their songs.
    lends: &'a dyn Fn(&str) -> bool,
    files: OnceCell<Vec<PhoneSong>>,
    /// Those that are files, by title and artist as [`plain`] has them.
    names: OnceCell<HashMap<(String, String), Vec<usize>>>,
    until: i64,
}

impl<'a> Search<'a> {
    fn new(shell: &'a dyn Shell, my_id: &'a str, lends: &'a dyn Fn(&str) -> bool) -> Self {
        Self {
            shell,
            my_id,
            lends,
            files: OnceCell::new(),
            names: OnceCell::new(),
            until: shell.clock() + LOOK_MS,
        }
    }

    fn files(&self) -> &[PhoneSong] {
        self.files.get_or_init(|| self.shell.files())
    }

    /// As [`same_file`], of a queue's songs one after another.
    fn same_file(&self, x: &Song) -> Option<&PhoneSong> {
        let files = self.files();
        let names = self.names.get_or_init(|| {
            let mut names = HashMap::<_, Vec<usize>>::new();
            for (i, s) in files.iter().enumerate().filter(|(_, s)| s.ytm.is_none()) {
                names.entry((plain(&s.title), plain(&s.artist))).or_default().push(i);
            }
            names
        });
        let title = Some(plain(&x.title)).filter(|t| !t.is_empty())?;
        let of_name = names.get(&(title, plain(&x.artist)))?;
        of_name.iter().map(|i| &files[*i]).find(|s| as_long(x, s))
    }

    /// The song `x` of `owner`'s from this device's music, or from the device that has it.
    fn file(&self, x: &Song, owner: &str) -> Option<PhoneSong> {
        // (a music server's song has the same id on every device that has the server)
        let known = (owner == self.my_id || of_server(&x.id))
            .then(|| self.shell.file(&x.id))
            .flatten();
        known.or_else(|| self.same_file(x).cloned()).or_else(|| {
            (owner != self.my_id && (self.lends)(owner))
                .then(|| self.lent(x, owner))
                .flatten()
        })
    }

    /// It is played from `owner`'s file, when that device is in reach. (A server's song is that server's to give, and only a
    /// plain id can be asked for.)
    fn lent(&self, x: &Song, owner: &str) -> Option<PhoneSong> {
        let can = valid_id(owner) && is_plain(&x.id) && !of_server(&x.id);
        can.then(|| self.shell.borrowed(borrowed(x, owner)))
    }

    /// What keeps the place of the song `x`, which can't be had now: it can be once its device, or its server, is there.
    /// None: no song goes by such an id.
    fn place_of(&self, x: &Song, owner: &str) -> Option<PhoneSong> {
        if !of_server(&x.id) {
            return self.lent(x, owner);
        }
        let id = format!("{LOCAL}:{}", x.id);
        let known = self.files().iter().find(|f| f.track_id() == id).cloned();
        known.or_else(|| {
            let net = x.id.strip_prefix("net.").filter(|_| is_plain(&x.id))?;
            Some(of_net(x, net))
        })
    }

    fn in_time(&self) -> bool {
        self.shell.clock() <= self.until
    }

    fn on_ytm(&self, x: &Song) -> Option<PhoneSong> {
        self.shell.on_ytm(&x.title, &x.artist, x.duration_ms)
    }
}

/// May take seconds: on a thread of its own. `lends`: the devices in reach that lend their songs.
pub(crate) fn find(shell: &dyn Shell, s: &Session, my_id: &str, lends: &dyn Fn(&str) -> bool) -> Found {
    let search = Search::new(shell, my_id, lends);
    let near = |at: usize| (s.index..=s.index + AHEAD).contains(&at);
    look(&search, s, s.songs.iter().enumerate(), near)
}

/// Songs a remote puts into the queue here ([`crate::session::added`]): those that can be played here now, in their order.
/// Nothing is asked of YouTube Music; its own files and a music server's are read, so a list with such a song is looked
/// through on a thread of its own.
pub(crate) fn added(shell: &dyn Shell, s: &Session, my_id: &str, lends: &dyn Fn(&str) -> bool) -> Vec<Entry> {
    let search = Search::new(shell, my_id, lends);
    match look(&search, s, s.songs.iter().enumerate(), |_| false).rows {
        Rows::Entries(rows) => rows.into_iter().filter(|r| r.plays).map(|r| r.song).collect(),
        Rows::Songs(_) => Vec::new(),
    }
}

/// The same for more songs of the queue `s` is of: the places are those among `songs`. None of them is near.
pub(crate) fn rest(
    shell: &dyn Shell,
    s: &Session,
    songs: &[Placed],
    my_id: &str,
    lends: &dyn Fn(&str) -> bool,
) -> Found {
    let search = Search::new(shell, my_id, lends);
    look(&search, s, songs.iter().map(|x| &x.song).enumerate(), |_| false)
}

fn look<'a>(
    search: &Search,
    s: &Session,
    songs: impl Iterator<Item = (usize, &'a Song)>,
    near: impl Fn(usize) -> bool,
) -> Found {
    let (mut missing, mut sought) = (0, Vec::new());
    let mut file = |at: usize, x: &Song| -> Option<Row<PhoneSong>> {
        let owner = s.owner_of(x);
        let asks = near(at) && search.in_time();
        let found = search
            .file(x, owner)
            .or_else(|| asks.then(|| search.on_ytm(x)).flatten());
        if let Some(song) = found {
            return Some(Row { at, song, plays: true });
        }
        missing += 1;
        let song = search.place_of(x, owner)?;
        if !asks {
            sought.push(Sought {
                id: song.track_id(),
                owner: owner.into(),
                song: x.clone(),
            });
        }
        Some(Row { at, song, plays: false })
    };
    let rows = match s.owner {
        Owner::Device => Rows::Songs(
            songs
                .filter_map(|(at, x)| match &*x.src {
                    YTM => Some(Row {
                        at,
                        song: streamed(x),
                        plays: true,
                    }),
                    LOCAL => file(at, x),
                    _ => None,
                })
                .collect(),
        ),
        _ => Rows::Entries(
            songs
                .filter_map(|(at, x)| {
                    if x.src != LOCAL {
                        return Some(Row {
                            at,
                            song: entry(x),
                            plays: true,
                        });
                    }
                    let r = file(at, x)?;
                    Some(Row {
                        at,
                        song: entry_of(&r.song),
                        plays: r.plays,
                    })
                })
                .collect(),
        ),
    };
    Found { rows, missing, sought }
}

/// Songs that kept their places are near their turn: what plays in them now, by the ids there, and those still to be looked
/// for. May take seconds, as [`find`].
pub(crate) fn again(
    shell: &dyn Shell,
    near: Vec<Sought>,
    my_id: &str,
    lends: &dyn Fn(&str) -> bool,
) -> (Vec<(String, PhoneSong)>, Vec<Sought>) {
    let search = Search::new(shell, my_id, lends);
    let (mut found, mut left) = (Vec::new(), Vec::new());
    for s in near {
        // (its device is back: it plays from there, and is looked for should that device leave again)
        if lends(&s.owner) || !search.in_time() {
            left.push(s);
        } else if let Some(song) = search.file(&s.song, &s.owner).or_else(|| search.on_ytm(&s.song)) {
            found.push((s.id, song));
        }
    }
    (found, left)
}

fn streamed(x: &Song) -> PhoneSong {
    PhoneSong {
        ytm_album: x.album_id.clone(),
        ytm_artist: x.artist_id.clone(),
        ..PhoneSong::of_ytm(
            &x.id,
            x.title.clone(),
            x.artist.clone(),
            x.album.clone(),
            x.duration_ms,
            x.art.clone(),
        )
    }
}

/// The song `x`, played from `owner`'s file.
fn borrowed(x: &Song, owner: &str) -> PhoneSong {
    of_net(x, &format!("link.{owner}.{}", x.id))
}

fn of_net(x: &Song, net: &str) -> PhoneSong {
    PhoneSong {
        uri: format!("net:{net}"),
        title: x.title.clone(),
        artist: x.artist.clone(),
        album: x.album.clone(),
        duration_ms: x.duration_ms,
        net: Some(net.into()),
        ..PhoneSong::default()
    }
}

/// An id as the players make them: a number, or a server's or folder's place and a key.
pub(crate) fn is_plain(id: &str) -> bool {
    (1..=80).contains(&id.len()) && id.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'.')
}

fn entry(x: &Song) -> Entry {
    let of_ytm = x.src == YTM;
    let page = |kind: &str, id: &str| {
        if of_ytm || id.is_empty() {
            String::new()
        } else {
            format!("spotify:{kind}:{id}")
        }
    };
    Entry {
        source: if of_ytm { YTM } else { SPOTIFY }.into(),
        id: x.id.clone(),
        uri: format!("{}:{}", if of_ytm { "ytm" } else { "spotify:track" }, x.id),
        title: x.title.clone(),
        artist: x.artist.clone(),
        album: x.album.clone(),
        art: x.art.clone(),
        artist_uri: page("artist", &x.artist_id),
        album_uri: page("album", &x.album_id),
        isrc: if of_ytm { String::new() } else { x.isrc.clone() },
        duration_ms: x.duration_ms,
        ..Entry::default()
    }
}

fn plain(s: &str) -> String {
    s.to_lowercase()
        .chars()
        .filter(|c| is_letter_or_digit_unit(*c))
        .collect()
}

/// Another device's song file among this one's: the same title and artist, the length within 2 s.
pub fn same_file<'a>(x: &Song, songs: &'a [PhoneSong]) -> Option<&'a PhoneSong> {
    let (title, artist) = (plain(&x.title), plain(&x.artist));
    if title.is_empty() {
        return None;
    }
    songs
        .iter()
        .find(|s| s.ytm.is_none() && plain(&s.title) == title && plain(&s.artist) == artist && as_long(x, s))
}

fn as_long(x: &Song, s: &PhoneSong) -> bool {
    x.duration_ms <= 0 || s.duration_ms <= 0 || (s.duration_ms - x.duration_ms).abs() <= 2_000
}
