//! Genius (ported from the old app, user 12-01): its Korean translation page (`translation_songs`, ko) paired with the
//! original page by section ([crate::genius]). Its terms forbid scraping: on by default in a Korean app by the user's
//! choice (12-01), to revisit before a public release.

use super::{Http, SongQuery, enc};
use crate::Lyrics;
use crate::genius::{self as pages, GeniusSong};
use crate::song::{same_artist, same_title};
use siren_text::{len, take, trim};
use std::sync::Arc;

const BASE: &str = "https://genius.com";

pub struct Genius(pub Arc<dyn Http>);

impl Genius {
    fn get(&self, url: &str, timeout: u32) -> Option<String> {
        self.0.get(url, &[], timeout)
    }

    pub fn search(&self, words: &str) -> Vec<GeniusSong> {
        let url = format!("{BASE}/api/search/multi?per_page=5&q={}", enc(trim(words)));
        self.get(&url, 6000).map(|b| pages::search(&b)).unwrap_or_default()
    }

    pub fn korean_translation_url(&self, id: i64) -> Option<String> {
        pages::korean_translation(&self.get(&format!("{BASE}/api/songs/{id}?text_format=plain"), 6000)?)
    }

    pub fn lines(&self, url: &str) -> Vec<String> {
        self.get(url, 7000).map(|h| pages::page_lines(&h)).unwrap_or_default()
    }

    /// Song candidates for a translation: by artist and title, then by artist and a line of the lyrics.
    pub fn candidates(&self, q: &SongQuery, r: &Lyrics) -> Vec<GeniusSong> {
        let (artist, clean) = (q.primary(), q.clean());
        let own = |words: String| {
            let l = self.search(&words).into_iter();
            l.filter(|s| !s.translation && !s.instrumental)
        };
        let l: Vec<GeniusSong> = own(format!("{artist} {clean}"))
            .filter(|s| same_artist(artist, &s.artists) || same_title(&clean, &s.title))
            .collect();
        if !l.is_empty() {
            return l;
        }
        // the longest of the first lines (the first of several such)
        let lines = r.lines.iter().take(12).map(|l| trim(&l.text)).filter(|t| len(t) >= 6);
        let Some(line) = lines.rev().max_by_key(|t| len(t)) else {
            return l;
        };
        own(format!("{artist} {}", take(line, 60)))
            .filter(|s| same_artist(artist, &s.artists))
            .collect()
    }
}
