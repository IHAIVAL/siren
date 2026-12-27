//! YouTube Music's catalogue (user 12-11 "prism에서 제거한 유튜브 뮤직 복구", 12-12 "유튜브 뮤직 메인 소스").
//!
//! There is no public API: this speaks the web app's own InnerTube requests, which carry no support promise and can change
//! or stop without notice. Search and browse, and for a signed-in account its library, likes and playlist edits. Never
//! `player`: a song's stream is asked for elsewhere, by requests of its own.

pub mod about;
pub mod art;
pub mod catalog;
pub mod feed;
pub mod library;
pub mod lyrics;
pub mod parse;
pub mod picture;
pub mod plain;
pub mod radio;
pub mod range;
pub mod stream;

pub use catalog::{Account, Catalog, Error};

/// What a row is. A song or a video plays; the rest open a page.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Kind {
    Song,
    Video,
    Album,
    Artist,
    Playlist,
}

impl Kind {
    pub fn name(self) -> &'static str {
        match self {
            Kind::Song => "SONG",
            Kind::Video => "VIDEO",
            Kind::Album => "ALBUM",
            Kind::Artist => "ARTIST",
            Kind::Playlist => "PLAYLIST",
        }
    }

    pub fn named(name: &str) -> Option<Kind> {
        let all = [Kind::Song, Kind::Video, Kind::Album, Kind::Artist, Kind::Playlist];
        all.into_iter().find(|k| k.name() == name)
    }
}

/// One row. What YouTube Music did not say is empty (a length: 0).
#[derive(Clone, Debug, PartialEq)]
pub struct Item {
    pub kind: Kind,
    /// A video id for songs and videos, else a browse id.
    pub id: String,
    pub title: String,
    pub subtitle: String,
    /// Songs and videos: the artist read from the subtitle.
    pub artist: String,
    pub album: String,
    pub album_id: String,
    pub artist_id: String,
    pub thumb: String,
    pub duration_ms: i64,
    /// Songs and videos: what YouTube Music says the video is ("MUSIC_VIDEO_TYPE_ATV" a song's official audio, "…_OMV" an
    /// official music video, "…_UGC" a user's upload).
    pub video_type: String,
}

impl Item {
    pub fn playable(&self) -> bool {
        matches!(self.kind, Kind::Song | Kind::Video)
    }
}

/// A shelf's rows under its title.
#[derive(Clone, Debug, PartialEq)]
pub struct Shelf {
    pub title: String,
    pub items: Vec<Item>,
}

/// A search's answer.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Search {
    pub top: Option<Item>,
    pub songs: Vec<Item>,
    pub videos: Vec<Item>,
    pub artists: Vec<Item>,
    pub albums: Vec<Item>,
    pub playlists: Vec<Item>,
}

/// An album, playlist or artist page.
#[derive(Clone, Debug, PartialEq)]
pub struct Detail {
    pub browse_id: String,
    pub kind: Kind,
    pub title: String,
    pub subtitle: String,
    pub meta: String,
    pub image: String,
    pub artist_id: String,
    pub tracks: Vec<Item>,
    pub shelves: Vec<Shelf>,
    /// The album's or artist's own name (the header's strapline).
    pub artist: String,
    /// An artist page: the playlist of all its songs (its songs shelf's own link).
    pub more_songs: String,
    /// The channel its subscribe button names, empty when the page has none.
    pub channel_id: String,
    /// Whether the signed-in account subscribes to it; None without a subscribe button.
    pub subscribed: Option<bool>,
    /// What YouTube Music tells of the album or artist, with where it is from.
    pub about: String,
    /// An artist's subscribers and listeners of a month, in YouTube Music's words ("구독자 262만명").
    pub subscribers: String,
    pub listeners: String,
    /// An album's songs as a playlist ("OLAK5uy_…"): what is liked to keep the album.
    pub list_id: String,
    /// Whether the signed-in account keeps the album; None on a page without that button.
    pub saved: Option<bool>,
    /// How often each of [tracks] was played, in YouTube Music's words; none when the page says it of no song.
    pub plays: Vec<String>,
    /// [tracks] end before the album does: a next page did not come.
    pub cut: bool,
    /// The answer had a list of songs, be it empty.
    pub listed: bool,
    /// How many rows that list came with, and how many of them YouTube Music greyed out (they cannot be played).
    pub rows_came: u32,
    pub greyed: u32,
}

/// The eleven characters of a video's id.
pub fn is_video_id(id: &str) -> bool {
    id.len() == 11 && id.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_' || b == b'-')
}

/// Adds [i] unless its id is there.
fn add_new(to: &mut Vec<Item>, i: Item) {
    if to.iter().all(|x| x.id != i.id) {
        to.push(i);
    }
}
