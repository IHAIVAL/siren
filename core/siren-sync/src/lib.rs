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

/// When a change made here at `now` was made, over what was there since `known` (ms; 0: nothing): never before it. The
/// device that made that may have a clock that runs ahead, and would win over every change made here until this one's has
/// come as far, also once its own is put right. (A change not heard of yet is still told apart by the two clocks.)
pub fn after(now: i64, known: i64) -> i64 {
    if known == 0 {
        now
    } else {
        now.max(known.saturating_add(1))
    }
}

/// Kotlin's order of texts: by UTF-16 unit. (Two devices must agree on it, and one may still run the Kotlin.)
pub fn in_order(a: &str, b: &str) -> Ordering {
    a.encode_utf16().cmp(b.encode_utf16())
}
