//! What the user keeps in the app and shares between devices: the shared playlists and likes ([playlists]), the likes given
//! in the services' own apps ([likes]), two devices' copies put together ([merge]), what still has to go to Spotify
//! ([sending]), and the play history ([recap]). The files are the ones the Kotlin app wrote, in the same form. Nothing here
//! fetches.

pub mod entry;
pub mod likes;
pub mod merge;
pub mod playlists;
pub mod recap;
pub mod send;
pub mod sending;
pub mod servers;

pub use entry::{Entry, Playlist};

use std::cmp::Ordering;

/// Kotlin's order of texts: by UTF-16 unit. (Two devices must agree on it, and one may still run the Kotlin.)
pub fn in_order(a: &str, b: &str) -> Ordering {
    a.encode_utf16().cmp(b.encode_utf16())
}
