//! What Siren on the PC asks of Windows (docs/RUST_PC_PLAN.md stage PC1): a sound output the core's sound goes into, the
//! browser engine (WebView2) Spotify's own web player plays in, the user's music folders, and a few small things
//! ([`shell`]). Built on every system so that the bindings are the same; most of it only works on Windows.

mod browser;
mod card;
mod clip;
mod colour;
mod controls;
#[cfg(test)]
mod counting;
#[cfg_attr(not(windows), allow(dead_code))]
mod exclusive;
#[cfg_attr(not(windows), allow(dead_code))]
mod feed;
mod fill;
#[cfg(windows)]
mod film;
mod filming;
mod frame;
mod label;
mod mp4;
mod music;
mod names;
#[cfg_attr(not(windows), allow(dead_code))]
mod nv12;
mod opens;
mod output;
mod place;
mod pointer;
#[cfg_attr(not(windows), allow(dead_code))]
mod ring;
mod seen;
mod shell;
mod soloist;
mod taskbar;
mod web;

use std::fmt;

uniffi::setup_scaffolding!();

#[derive(Debug, PartialEq, uniffi::Error)]
pub enum DesktopError {
    /// This computer has none of it: no sound output, no WebView2.
    Missing { reason: String },
    /// Windows said no; its own words.
    Refused { reason: String },
}

impl fmt::Display for DesktopError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Self::Missing { reason } => write!(f, "missing: {reason}"),
            Self::Refused { reason } => write!(f, "refused: {reason}"),
        }
    }
}

impl std::error::Error for DesktopError {}
