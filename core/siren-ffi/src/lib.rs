//! What Kotlin sees of Siren's core. Android and the PC load the same bindings (UniFFI + JNA).

mod lyrics;
mod output_test;
mod same_song;

uniffi::setup_scaffolding!();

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
