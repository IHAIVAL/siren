//! Who made a song, and the songs around it: what it samples, what samples it, its remixes, other artists' versions
//! (docs/SONG_CREDITS_PLAN.md; user 2026-12-27 "일단 뭐 이거라도 참고해보지"). MusicBrainz's public data, with no key, no
//! account and no cookie; only the song's ISRC, or its title and artist, is sent.
//!
//! A new song takes three requests, one after another ([ask]): the recording ([pick]), the recording's people and songs, and
//! its work's other recordings ([read]). MusicBrainz answers "busy" more often than not, so a request is made again
//! twice, what came in is kept ([keep]) and only the step that is missing is asked for the next time. A failure is not kept.

pub mod ask;
mod keep;
pub mod pick;
pub mod read;

pub use ask::{Door, Finder, HOST, Told};

/// What a person did for the song; the rows stand in this order.
#[derive(Clone, Copy, Debug, PartialEq, Eq, PartialOrd, Ord)]
pub enum Role {
    /// Words and music by the same people, or MusicBrainz does not tell them apart.
    Writer,
    Lyricist,
    Composer,
    Arranger,
    Producer,
    Vocals,
    Chorus,
    /// [CreditRow::instrument] says which.
    Instrument,
    /// Played, and nobody wrote down what.
    Performer,
    Programming,
    Mix,
    Recording,
    Engineer,
    Mastering,
}

#[derive(Clone, Debug, PartialEq)]
pub struct CreditRow {
    pub role: Role,
    /// For [Role::Instrument] MusicBrainz's own name of it ("drums (drum set)"); the basses are all "bass".
    pub instrument: String,
    pub names: Vec<String>,
}

/// Another recording.
#[derive(Clone, Debug, PartialEq)]
pub struct OtherSong {
    pub title: String,
    /// As the recording names them ("Dizzy, Bibi & Erina").
    pub artist: String,
    /// It is called what this song is called.
    pub same_title: bool,
    pub live: bool,
    pub instrumental: bool,
}

#[derive(Clone, Debug, Default, PartialEq)]
pub struct SongCredits {
    pub rows: Vec<CreditRow>,
    pub samples: Vec<OtherSong>,
    pub sampled_by: Vec<OtherSong>,
    /// Those that carry the song's artist's name.
    pub remixes: Vec<OtherSong>,
    /// Whose song it is, when this is a cover.
    pub original: Option<OtherSong>,
    /// Other artists' versions: studio ones, then live ones and videos, then instrumentals.
    pub versions: Vec<OtherSong>,
}
