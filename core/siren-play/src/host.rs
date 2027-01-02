//! What the brain asks of the app around the players: the user's other device this one is the remote of, YouTube Music's
//! searches, the shared playlists' files, and what is said on screen. Called with the brain busy, as [`crate::Shell`] is;
//! an answer that takes its time comes back under its ticket.

use crate::known::ListSong;
use crate::mixed::Note;
use crate::resolve::{ORDER, Order};
use crate::song::PhoneSong;
use crate::spotify::Problem;
use crate::state::Place;
use siren_sync::Entry;

/// What the other device is asked to do.
#[derive(Clone, Debug, PartialEq)]
pub enum Far {
    Toggle,
    Next,
    Previous,
    Seek(i64),
    Shuffle,
    Repeat,
    /// 0 to 100.
    Volume(i32),
    Spotify {
        context: Option<String>,
        uris: Vec<String>,
        index: i32,
    },
    Phone {
        list: Vec<PhoneSong>,
        index: i32,
        key: Option<String>,
        title: Option<String>,
        shuffled: bool,
    },
    Radio {
        seed: Box<PhoneSong>,
        name: String,
    },
    /// Songs of any source, `at` where they say they play from.
    Queue {
        songs: Vec<Entry>,
        at: Place,
        index: i32,
        shuffled: bool,
    },
    /// Songs of any source into what plays there: right after its song (`next`), or after those put there before.
    Add {
        songs: Vec<Entry>,
        next: bool,
    },
}

/// Said of a Spotify song looked for on YouTube Music.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Said {
    Looking,
    NotThere,
    NoAnswer,
}

pub trait Host: Send + Sync {
    /// Another Siren plays and this one is its remote.
    fn remote(&self) -> bool {
        false
    }
    fn far(&self, _what: Far) {}

    /// The order the user wants the sources asked in.
    fn order(&self) -> Order {
        ORDER
    }

    // ---- 폴백 모드

    /// 폴백 모드 is on and YouTube Music signed in to.
    fn fallback_on(&self) -> bool {
        false
    }
    /// The Spotify account's kind, as last read.
    fn product(&self) -> Option<String> {
        None
    }
    /// Songs may be looked up before their turn.
    fn looks_ahead(&self) -> bool {
        false
    }
    /// Looks `w` up on YouTube Music: [`crate::Player::looked_up`] with `ticket`, when there is one. `prepare`: when it is
    /// found, its stream is asked for too.
    fn look_up(&self, _w: ListSong, _ticket: Option<u64>, _prepare: bool) {}
    /// Reads a playlist's or album's name and picture: [`crate::Player::place_named`].
    fn name_place(&self, _uri: &str, _ticket: u64) {}
    fn say(&self, _what: Said, _title: &str) {}
    /// A row of 이어서 재생 is played from: the rows before it and itself go.
    fn played_from(&self, _row: i32) {}
    /// A play Spotify could not start, and nothing else plays the song instead.
    fn problem(&self, _p: Problem) {}

    // ---- a shared playlist's songs

    fn note(&self, _n: Note) {}
    fn library_read(&self) -> bool {
        false
    }
    fn file(&self, _e: &Entry) -> Option<PhoneSong> {
        None
    }
    fn logged_in(&self) -> bool {
        true
    }
    /// The same song among the phone's music.
    fn find_local(&self, _e: &Entry) -> Option<Entry> {
        None
    }
    /// Looks for the same song on Spotify: [`crate::Player::found_on_spotify`].
    fn find_on_spotify(&self, _e: &Entry, _ticket: u64) {}
    /// Asks whether `same` may play in `e`'s place: [`crate::Player::answered`].
    fn confirm(&self, _e: &Entry, _same: &Entry, _ticket: u64) {}

    // ---- the sleep timer

    /// The level (0..1) of Spotify's sound on this device.
    fn page_level(&self, _k: f32) {}
}

/// Before the app is there, and in tests of one player alone.
pub(crate) struct Nobody;

impl Host for Nobody {}
