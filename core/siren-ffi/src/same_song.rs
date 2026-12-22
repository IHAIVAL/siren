//! Which songs are the same (siren-match).

use siren_match::fallback::{self, Kind, Row, Want};
use siren_match::kana;
use siren_match::names::{self, Match, Named, Song};
use siren_match::ytm::{self, Candidate, Wanted};

#[uniffi::remote(Record)]
pub struct Song {
    pub title: String,
    pub artist: String,
    pub isrc: String,
    pub duration_ms: i64,
}

#[uniffi::remote(Enum)]
pub enum Match {
    Isrc,
    Name,
    None,
}

/// Title or artist as the shared playlists compare them.
#[uniffi::export]
pub fn song_norm(s: String) -> String {
    names::norm(&s)
}

#[uniffi::export]
pub fn same_song(title1: String, artist1: String, title2: String, artist2: String) -> bool {
    names::same_song(&title1, &artist1, &title2, &artist2)
}

/// The places in [titles] and [artists] (a song's title and artist at the same place) of those that are the same song: a
/// whole library in one call.
#[uniffi::export]
pub fn same_songs(title: String, artist: String, titles: Vec<String>, artists: Vec<String>) -> Vec<u32> {
    let want = Named::new(&title, &artist);
    let at = titles
        .iter()
        .zip(&artists)
        .enumerate()
        .filter(|(_, (t, a))| want.is(t, a));
    at.map(|(i, _)| i as u32).collect()
}

#[uniffi::export]
pub fn song_match(want: Song, found: Song) -> Match {
    names::match_of(&want, &found)
}

#[uniffi::export]
pub fn song_best(want: Song, found: Vec<Song>) -> Option<u32> {
    names::best(&want, &found).map(|i| i as u32)
}

// ---- a YouTube Music song on another source

#[uniffi::remote(Record)]
pub struct Wanted {
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
}

#[uniffi::remote(Record)]
pub struct Candidate {
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
}

#[uniffi::export]
pub fn ytm_wanted(video: bool, title: String, artist: String, duration_ms: i64) -> Option<Wanted> {
    ytm::wanted(video, &title, &artist, duration_ms)
}

#[uniffi::export]
pub fn ytm_spotify_queries(want: Wanted) -> Vec<String> {
    ytm::spotify_queries(&want)
}

#[uniffi::export]
pub fn ytm_apple_term(want: Wanted) -> String {
    ytm::apple_term(&want)
}

#[uniffi::export]
pub fn ytm_pick(want: Wanted, found: Vec<Candidate>) -> Option<u32> {
    ytm::pick(&want, &found).map(|i| i as u32)
}

#[uniffi::export]
pub fn ytm_pick_allowing_named_apart(want: Wanted, found: Vec<Candidate>) -> Option<u32> {
    ytm::pick_allowing_named_apart(&want, &found).map(|i| i as u32)
}

// ---- a Spotify song on YouTube Music (폴백 모드)

#[uniffi::remote(Record)]
pub struct Want {
    pub title: String,
    pub artist: String,
    pub album: String,
    pub duration_ms: i64,
}

#[uniffi::remote(Enum)]
pub enum Kind {
    Song,
    Video,
    Page,
}

#[uniffi::remote(Record)]
pub struct Row {
    pub kind: Kind,
    pub id: String,
    pub title: String,
    pub subtitle: String,
    pub artist: String,
    pub album: String,
    pub duration_ms: i64,
    pub video_type: String,
}

#[uniffi::export]
pub fn fallback_query(want: Want) -> String {
    fallback::query(&want)
}

#[uniffi::export]
pub fn fallback_album_query(want: Want) -> Option<String> {
    fallback::album_query(&want)
}

#[uniffi::export]
pub fn fallback_pick(want: Want, found: Vec<Row>) -> Option<u32> {
    fallback::pick(&want, &found).map(|i| i as u32)
}

/// The places in [found] of the albums to open, the likeliest first.
#[uniffi::export]
pub fn fallback_albums(want: Want, found: Vec<Row>) -> Vec<u32> {
    fallback::albums(&want, &found).into_iter().map(|i| i as u32).collect()
}

#[uniffi::export]
pub fn fallback_other_version(want: String, found: String) -> bool {
    fallback::other_version(&want, &found)
}

#[uniffi::export]
pub fn fallback_lacks_version(want: String, found: String) -> bool {
    fallback::lacks_version(&want, &found)
}

#[uniffi::export]
pub fn kana_same(a: String, b: String) -> bool {
    kana::same(&a, &b)
}
