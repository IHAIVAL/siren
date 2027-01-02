//! Siren's sound: songs decoded, mixed and handed to the output as samples (docs/RUST_PC_PLAN.md RC3). The output itself
//! is opened by the app: an AudioTrack on Android.

mod decode;
mod engine;
pub mod gain;
mod mixer;
mod mp4;
pub mod part;
mod resample;
mod ring;
pub mod source;
pub mod tags;

pub use decode::{Decoder, Info, OpenError};
pub use engine::{Came, Engine, Events, Voice};
pub use mixer::{Filled, Mixer};
