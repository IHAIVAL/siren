//! The music sources' own talk (docs/RUST_PC_PLAN.md RC5): what is asked of YouTube Music and Spotify, and their answers
//! read into the app's rows and pages. Which hosts may be asked is decided here, for every request.

pub mod apple;
pub mod clips;
pub mod folders;
mod md5;
pub mod pictures;
pub mod scrobble;
pub mod spotify;
pub mod suggest;
pub mod ytm;
