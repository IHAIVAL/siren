//! What Kotlin sees of Siren's core. Android and the PC load the same bindings (UniFFI + JNA).

mod app;
mod apple;
mod credits;
mod find;
mod folders;
mod kept;
mod library;
mod link;
mod lyrics;
mod net;
mod output_test;
mod pages;
mod pictures;
mod play;
mod playlists;
mod recap;
mod same_song;
mod scrobble;
mod sending;
mod servers;
mod share;
mod sound;
mod sound_file;
mod spotify;
mod spotify_answers;
mod spotify_browse;
mod translate;
mod watch;
mod ytm;
mod ytm_play;

use std::sync::{Mutex, MutexGuard, PoisonError};

uniffi::setup_scaffolding!();

/// What is in [m], also after a call that panicked while it held it: every change is made in memory first and saved as a
/// whole.
fn hold<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

/// The core's version (core/Cargo.toml), shown in Settings > About and in the self test.
#[uniffi::export]
pub fn core_version() -> String {
    env!("CARGO_PKG_VERSION").to_owned()
}

#[cfg(test)]
mod tests {
    #[test]
    fn the_version_is_three_numbers() {
        let v = super::core_version();
        assert_eq!(v.split('.').filter(|p| p.parse::<u32>().is_ok()).count(), 3, "{v}");
    }
}
