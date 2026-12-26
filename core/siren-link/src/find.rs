//! The songs of another device's session as this device can play them: its own files, then those of the device that has them,
//! read from there while they play ([`crate::lane`]), YouTube Music for the rest.

use crate::link::Shell;
use crate::wire::{Owner, Session, Song};
use siren_play::entry_of;
use siren_play::song::PhoneSong;
use siren_sync::entry::{Entry, LOCAL, SPOTIFY, YTM, of_server};
use siren_text::is_letter_or_digit_unit;
use std::cell::OnceCell;

/// Looking the songs up on YouTube Music stops after this long.
const LOOK_MS: i64 = 6_000;
/// Songs after the playing one that are looked up there; the rest are passed over.
const AHEAD: usize = 10;

/// Each song with its place in the session.
#[derive(Debug, Clone, PartialEq)]
pub(crate) enum Found {
    Songs(Vec<(usize, PhoneSong)>),
    Entries(Vec<(usize, Entry)>),
}

/// May take seconds: on a thread of its own. `lends`: the devices in reach that lend their songs.
pub(crate) fn find(shell: &dyn Shell, s: &Session, my_id: &str, lends: &dyn Fn(&str) -> bool) -> Found {
    let until = shell.clock() + LOOK_MS;
    let files = OnceCell::new();
    let file = |i: usize, x: &Song| {
        // (a music server's song has the same id on every device that has the server)
        let owner = s.owner_of(x);
        let known = (owner == my_id || of_server(&x.id))
            .then(|| shell.file(&x.id))
            .flatten();
        let there = || {
            // (a server's song is that server's to give, and only a plain id can be asked for)
            let can = owner != my_id && !of_server(&x.id) && is_plain(&x.id) && lends(owner);
            can.then(|| shell.borrowed(borrowed(x, owner)))
        };
        known
            .or_else(|| same_file(x, files.get_or_init(|| shell.files())).cloned())
            .or_else(there)
            .or_else(|| {
                let near = (s.index..=s.index + AHEAD).contains(&i) && shell.clock() <= until;
                near.then(|| shell.on_ytm(&x.title, &x.artist, x.duration_ms)).flatten()
            })
    };
    let songs = s.songs.iter().enumerate();
    match s.owner {
        Owner::Device => Found::Songs(
            songs
                .filter_map(|(i, x)| {
                    let here = match &*x.src {
                        YTM => Some(streamed(x)),
                        LOCAL => file(i, x),
                        _ => None,
                    };
                    Some((i, here?))
                })
                .collect(),
        ),
        _ => Found::Entries(
            songs
                .filter_map(|(i, x)| {
                    let here = match &*x.src {
                        LOCAL => entry_of(&file(i, x)?),
                        _ => entry(x),
                    };
                    Some((i, here))
                })
                .collect(),
        ),
    }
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
    let net = format!("link.{owner}.{}", x.id);
    PhoneSong {
        uri: format!("net:{net}"),
        title: x.title.clone(),
        artist: x.artist.clone(),
        album: x.album.clone(),
        duration_ms: x.duration_ms,
        net: Some(net),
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
    songs.iter().find(|s| {
        s.ytm.is_none()
            && plain(&s.title) == title
            && plain(&s.artist) == artist
            && (x.duration_ms <= 0 || s.duration_ms <= 0 || (s.duration_ms - x.duration_ms).abs() <= 2_000)
    })
}
