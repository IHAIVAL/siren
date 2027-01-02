//! Whether two rows of different sources are the same song: the shared playlists' rule ([names]), a YouTube Music song
//! looked for elsewhere ([ytm]), a Spotify song looked for on YouTube Music ([fallback]) and on ordinary YouTube
//! ([plain]); the pairs found
//! ([links]); and the sources' libraries put together ([library]). Nothing here fetches.

pub mod fallback;
pub mod kana;
pub mod library;
pub mod links;
pub mod names;
pub mod plain;
pub mod ytm;

/// Two lengths in ms are both known and further apart than [slack].
fn apart(a: i64, b: i64, slack: i64) -> bool {
    a > 0 && b > 0 && a.abs_diff(b) > slack as u64
}
