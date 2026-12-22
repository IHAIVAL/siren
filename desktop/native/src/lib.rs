//! What Siren on the PC asks of Windows (docs/RUST_PC_PLAN.md stage PC0): a sound output the core's PCM goes into, and the
//! browser engine (WebView2) Spotify's own web player plays in. Built on every system so that the bindings are the same;
//! only Windows can open either.

mod output;
#[cfg(any(windows, test))]
mod ring;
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
