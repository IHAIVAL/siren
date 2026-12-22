//! Which source a song plays from (docs/UNIFIED_MODE_PLAN.md §4.2). A row that several sources have plays from the first of
//! them in the user's order; a row of one source plays from that one, and only when it can't is the same song looked for in
//! the others, in the same order.

use siren_match::names::{Match, Song, match_of};
use siren_sync::entry::{Entry, LOCAL, SPOTIFY, YTM};

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub enum Source {
    Spotify,
    Ytm,
    /// A file on this device, or on one of the user's music servers.
    Phone,
}

impl Source {
    /// The name it is kept under in the settings and in the shared playlists.
    pub fn name(self) -> &'static str {
        match self {
            Self::Spotify => SPOTIFY,
            Self::Ytm => YTM,
            Self::Phone => LOCAL,
        }
    }

    pub fn named(name: &str) -> Option<Self> {
        ORDER.into_iter().find(|s| s.name() == name)
    }

    /// The source of the player's song `id` ("spotify:…", "ytm:…", "local:…").
    pub fn of(id: &str) -> Option<Self> {
        Self::named(id.split_once(':')?.0)
    }

    pub fn of_entry(e: &Entry) -> Self {
        Self::named(&e.source).unwrap_or(Self::Spotify)
    }
}

/// The user's own order (12-13 "스포티-유튭뮤-내기기").
pub const ORDER: Order = [Source::Spotify, Source::Ytm, Source::Phone];

pub type Order = [Source; 3];

/// The order kept as names with commas between them; what it does not name comes after what it does, as in [`ORDER`].
pub fn order(kept: &str) -> Order {
    let mut out: Vec<Source> = Vec::new();
    for s in kept.split(',').filter_map(|n| Source::named(n.trim())).chain(ORDER) {
        if !out.contains(&s) {
            out.push(s);
        }
    }
    [out[0], out[1], out[2]]
}

/// The sources that can play a song now.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct Usable {
    /// Signed in, with an account that plays, and not refusing everything for now.
    pub spotify: bool,
    /// Signed in, and allowed to play in another's place.
    pub ytm: bool,
    /// The device's music may be read.
    pub phone: bool,
    /// The sound comes out of a Connect device that is not the user's other Siren: only Spotify's songs play there.
    pub elsewhere: bool,
}

impl Usable {
    pub fn can(&self, s: Source) -> bool {
        match s {
            Source::Spotify => self.spotify,
            Source::Ytm => self.ytm && !self.elsewhere,
            Source::Phone => self.phone && !self.elsewhere,
        }
    }
}

/// Of the sources a row `has`, the one it plays from: the first in the order that can play now, else the first in the order
/// (it says itself why it can't, and the others are looked in then). None: the row has none.
pub fn first(has: &[Source], order: Order, now: Usable) -> Option<Source> {
    let mut had = order.into_iter().filter(|s| has.contains(s));
    let any = had.clone().next();
    had.find(|s| now.can(*s)).or(any)
}

/// Where the same song is looked for when it can't play from the ones `tried`.
pub fn others(tried: &[Source], order: Order, now: Usable) -> Vec<Source> {
    order
        .into_iter()
        .filter(|s| !tried.contains(s) && now.can(*s))
        .collect()
}

pub(crate) fn song(e: &Entry) -> Song {
    Song {
        title: e.title.clone(),
        artist: e.artist.clone(),
        isrc: e.isrc.clone(),
        duration_ms: e.duration_ms,
    }
}

/// How far apart the lengths of the same recording may be.
const SAME_LENGTH_MS: i64 = 3_000;

/// `same` is `e`'s recording, sure enough to play in its place without asking: the same ISRC, or the same name and length.
pub fn surely(e: &Entry, same: &Entry) -> bool {
    match match_of(&song(e), &song(same)) {
        Match::Isrc => true,
        Match::Name => {
            e.duration_ms > 0 && same.duration_ms > 0 && (e.duration_ms - same.duration_ms).abs() <= SAME_LENGTH_MS
        }
        Match::None => false,
    }
}
