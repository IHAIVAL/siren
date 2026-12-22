//! Music in folders (docs/RUST_PC_PLAN.md PC1; the rules of docs/NETWORK_SOURCES_PLAN.md 5.1): [`scan`] walks them and
//! keeps what it found ([`index`]), [`tags`] reads the files, [`songs`] makes the app's songs and albums of it, with
//! [`names`] for what the tags leave out.

pub mod index;
pub mod names;
pub mod old_text;
pub mod scan;
pub mod songs;
pub mod tags;
