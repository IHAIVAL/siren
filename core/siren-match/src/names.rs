//! The shared playlists' rule for the same song.

use crate::apart;
use regex::Regex;
use siren_text::{DOT, END, is_letter_or_digit_unit, re, same_ignoring_case};
use std::sync::LazyLock;

static BRACKETS: LazyLock<Regex> = LazyLock::new(|| re(r"[(\[（【][^)\]）】]*[)\]）】]"));
static FEAT: LazyLock<Regex> = LazyLock::new(|| re(&format!(r"\b(?:feat|ft)\.?\s{DOT}*{END}")));
static ARTISTS: LazyLock<Regex> = LazyLock::new(|| re(r"\s*(?:,|&|;|/|×| x | feat\.? | ft\.? |、)\s*"));

/// Title or artist without brackets, "feat." parts, " - Remastered" tails, case, spaces and punctuation.
pub fn norm(s: &str) -> String {
    let lower = s.to_lowercase();
    let mut x = BRACKETS.replace_all(&lower, " ");
    if let Some(dash) = x.find(" - ").filter(|i| *i > 0) {
        x = x[..dash].to_string().into();
    }
    FEAT.replace(&x, "")
        .chars()
        .filter(|c| is_letter_or_digit_unit(*c))
        .collect()
}

/// What stands before the first match of [separator].
pub(crate) fn before<'a>(s: &'a str, separator: &Regex) -> &'a str {
    separator.find(s).map_or(s, |m| &s[..m.start()])
}

fn first_artist(a: &str) -> String {
    norm(before(a, &ARTISTS))
}

/// A song's names as they are compared, so that one song held against a whole library is read once.
pub struct Named {
    title: String,
    artist: String,
    first: String,
}

impl Named {
    pub fn new(title: &str, artist: &str) -> Named {
        Named {
            title: norm(title),
            artist: norm(artist),
            first: first_artist(artist),
        }
    }

    /// The same song: the same title and first artist, the artists may hold one another.
    pub fn is(&self, title: &str, artist: &str) -> bool {
        if self.title.is_empty() || self.first.is_empty() || self.title != norm(title) {
            return false;
        }
        let first = first_artist(artist);
        !first.is_empty()
            && (self.first.contains(&first)
                || first.contains(&self.first)
                || self.artist.contains(&first)
                || norm(artist).contains(&self.first))
    }
}

pub fn same_song(title1: &str, artist1: &str, title2: &str, artist2: &str) -> bool {
    Named::new(title1, artist1).is(title2, artist2)
}

/// A same-name song this much longer or shorter is taken as another version (a live take, an edit, a remix).
const NAME_GAP_MS: i64 = 15_000;

#[derive(Clone, Debug)]
pub struct Song {
    pub title: String,
    pub artist: String,
    pub isrc: String,
    pub duration_ms: i64,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Match {
    /// The same recording.
    Isrc,
    /// The same title and first artist, and lengths that agree when both are known.
    Name,
    None,
}

pub fn match_of(want: &Song, found: &Song) -> Match {
    if !want.isrc.is_empty() && same_ignoring_case(&want.isrc, &found.isrc) {
        Match::Isrc
    } else if same_song(&want.title, &want.artist, &found.title, &found.artist)
        && !apart(want.duration_ms, found.duration_ms, NAME_GAP_MS)
    {
        Match::Name
    } else {
        Match::None
    }
}

/// The place in [found] of the best stand-in for [want]: the first ISRC match, else the first name match.
pub fn best(want: &Song, found: &[Song]) -> Option<usize> {
    let all: Vec<Match> = found.iter().map(|f| match_of(want, f)).collect();
    all.iter()
        .position(|m| *m == Match::Isrc)
        .or_else(|| all.iter().position(|m| *m == Match::Name))
}
