//! RC0's sound output comparison (docs/RUST_PC_PLAN.md, chapter 6 "Android 출력"): one WAV played either by AAudio
//! opened here, or by Kotlin's AudioTrack fed from [`WavFile::read`]. A test screen only, in test builds; the audio
//! engine (RC3) replaces all of it.

mod aaudio;
mod tone;
mod wav;

use std::fmt;

#[derive(Debug, PartialEq, uniffi::Error)]
pub enum OutputTestError {
    /// The file could not be read or written.
    File { reason: String },
    /// Not a WAV this reader takes (16-bit PCM, one or two channels).
    Format { reason: String },
    /// AAudio said no; its own name for the reason.
    Output { reason: String },
}

impl fmt::Display for OutputTestError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Self::File { reason } => write!(f, "file: {reason}"),
            Self::Format { reason } => write!(f, "WAV: {reason}"),
            Self::Output { reason } => write!(f, "output: {reason}"),
        }
    }
}

impl std::error::Error for OutputTestError {}
