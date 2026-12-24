//! Lyrics: their files read, chosen, timed and laid out (siren-lyrics).

use siren_lyrics::page::{self, PageLine};
use siren_lyrics::pairs::{self, Keep, Laid};
use siren_lyrics::rank::{self, Hit, Query};
use siren_lyrics::song::{self, Found, GeniusHit};
use siren_lyrics::timeline::{self, Behind, Shown, Span};
use siren_lyrics::ttml::{self, Parsed};
use siren_lyrics::{Backing, Line, Lyrics, Word, borrow, credit, ends, formats, hangul, korean, lrc};

#[uniffi::remote(Record)]
pub struct Word {
    pub start_ms: i64,
    pub dur_ms: i64,
    pub text: String,
}

#[uniffi::remote(Record)]
pub struct Backing {
    pub start_ms: i64,
    pub end_ms: i64,
    pub text: String,
    pub words: Vec<Word>,
    pub trans: Option<String>,
    pub pron: Option<String>,
    pub pron_made: Option<String>,
}

#[uniffi::remote(Record)]
pub struct Line {
    pub start_ms: i64,
    pub end_ms: i64,
    pub text: String,
    pub words: Option<Vec<Word>>,
    pub trans: Option<String>,
    pub pron: Option<String>,
    pub pron_made: Option<String>,
    pub explicit_end: bool,
    pub note: bool,
    pub voice: i32,
    pub backing: Option<Backing>,
}

#[uniffi::remote(Record)]
pub struct Lyrics {
    pub lines: Vec<Line>,
    pub synced: bool,
    pub source: String,
    pub src_duration_ms: i64,
    pub page: Option<String>,
    pub loose: bool,
    pub src_bpm: f32,
    pub trans_by: Option<String>,
}

// ---- the files the sources answer with

#[uniffi::export]
pub fn lyrics_parse(synced: String, plain: String) -> Option<Lyrics> {
    lrc::parse(&synced, &plain)
}

#[uniffi::export]
pub fn lyrics_parse_yrc(yrc: String) -> Option<Lyrics> {
    lrc::parse_yrc(&yrc)
}

#[uniffi::export]
pub fn lyrics_parse_any(raw: String, want_korean: bool) -> Option<Lyrics> {
    formats::parse_any(&raw, want_korean)
}

#[uniffi::export]
pub fn lyrics_parse_karaoke(text: String) -> Option<Lyrics> {
    formats::karaoke(&text)
}

#[uniffi::export]
pub fn lyrics_parse_lyrics_plus(body: String) -> Option<Lyrics> {
    formats::lyrics_plus(&body)
}

#[uniffi::export]
pub fn lyrics_parse_unison(body: String, want_korean: bool) -> Option<Lyrics> {
    formats::unison(&body, want_korean)
}

#[uniffi::remote(Record)]
pub struct Parsed {
    pub lyrics: Lyrics,
    pub trans_langs: Vec<String>,
    pub translit_langs: Vec<String>,
    pub agents: i32,
}

#[uniffi::export]
pub fn ttml_parse(xml: String, want_korean: bool) -> Option<Parsed> {
    ttml::parse(&xml, want_korean)
}

#[uniffi::export]
pub fn ttml_time(s: String) -> i64 {
    ttml::time(&s)
}

// ---- which answer is taken

/// The places in [found] of the synced lyrics, the best first; [orders]: each one's place in the source order.
#[uniffi::export]
pub fn lyrics_rank(found: Vec<Lyrics>, orders: Vec<i32>, track_ms: i64) -> Vec<u32> {
    let found: Vec<_> = found.into_iter().zip(orders).collect();
    rank::rank(&found, track_ms).into_iter().map(|i| i as u32).collect()
}

#[uniffi::remote(Record)]
pub struct Query {
    pub artist: String,
    pub title: String,
    pub alt: Option<String>,
    pub duration_ms: i64,
}

#[uniffi::remote(Record)]
pub struct Hit {
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
    pub word: bool,
}

/// Apple Music's files that may be the song: the hits' places, the best first, whether each one's title is only the
/// song's in Latin letters (at the same place in [romanized]), and why the others are not (the self test's).
#[derive(uniffi::Record)]
pub struct AppleHits {
    pub ranked: Vec<u32>,
    pub romanized: Vec<bool>,
    pub dropped: Vec<String>,
}

#[uniffi::export]
pub fn apple_hits(hits: Vec<Hit>, query: Query) -> AppleHits {
    let (ranked, dropped) = rank::apple_hits(&hits, &query);
    AppleHits {
        ranked: ranked.iter().map(|r| r.index as u32).collect(),
        romanized: ranked.iter().map(|r| r.romanized).collect(),
        dropped,
    }
}

#[uniffi::export]
pub fn apple_file_fits(file_ms: i64, hit_ms: i64, romanized: bool, track_ms: i64) -> bool {
    rank::file_fits(file_ms, hit_ms, romanized, track_ms)
}

// ---- is this answer the song?

#[uniffi::export]
pub fn lyrics_primary_artist(artist: String) -> String {
    song::primary_artist(&artist).into()
}

#[uniffi::export]
pub fn lyrics_norm(s: String) -> String {
    song::norm(&s)
}

#[uniffi::export]
pub fn lyrics_clean_title(title: String) -> String {
    song::clean_title(&title)
}

#[uniffi::export]
pub fn lyrics_version_mismatch(target: String, found: String) -> bool {
    song::version_mismatch(&target, &found)
}

#[uniffi::export]
pub fn lyrics_same_title(clean: String, found: String) -> bool {
    song::same_title(&clean, &found)
}

#[uniffi::export]
pub fn lyrics_same_artist(artist: String, found: String) -> bool {
    song::same_artist(&artist, &found)
}

#[uniffi::export]
pub fn lyrics_scripts(s: String) -> i32 {
    song::scripts(&s).into()
}

#[uniffi::export]
pub fn lyrics_unrelated(
    artist: String,
    clean: String,
    found_title: String,
    found_artists: String,
    lengths_close: bool,
) -> bool {
    song::unrelated(&artist, &clean, &found_title, &found_artists, lengths_close)
}

// ---- a title in its own script

#[uniffi::remote(Record)]
pub struct Found {
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
}

#[uniffi::remote(Record)]
pub struct GeniusHit {
    pub title: String,
    pub artists: String,
    pub translation: bool,
}

#[uniffi::export]
pub fn title_is_latin_only(title: String) -> bool {
    song::is_latin_only(&title)
}

#[uniffi::export]
pub fn title_is_japanese(title: String) -> bool {
    song::is_japanese_title(&title)
}

#[uniffi::export]
pub fn title_reads_same(latin: String, japanese: String) -> bool {
    song::reads_same(&latin, &japanese)
}

#[uniffi::export]
pub fn title_own(title: String, artist: String, duration_ms: i64, found: Vec<Found>) -> Option<String> {
    song::own_title(&title, &artist, duration_ms, &found)
}

#[uniffi::export]
pub fn title_own_in_genius(artist: String, title: String, hits: Vec<GeniusHit>) -> Option<String> {
    song::own_title_in_genius(&artist, &title, &hits)
}

// ---- the lines themselves

#[uniffi::export]
pub fn lyrics_is_credit_line(text: String) -> bool {
    credit::is_credit_line(&text)
}

#[uniffi::export]
pub fn lyrics_credit_in_korean(text: String) -> String {
    credit::credit_in_korean(&text)
}

#[uniffi::export]
pub fn lyrics_vocal_ms(text: String) -> i64 {
    ends::vocal_ms(&text)
}

#[uniffi::export]
pub fn lyrics_fit_ends(lyrics: Lyrics, track_ms: i64) -> Lyrics {
    ends::fit_ends(lyrics, track_ms)
}

#[uniffi::export]
pub fn lyrics_needs_korean(lyrics: Lyrics) -> bool {
    korean::needs_korean(&lyrics)
}

#[uniffi::export]
pub fn lyrics_mixed_korean(lyrics: Lyrics) -> bool {
    korean::mixed_korean(&lyrics)
}

#[uniffi::export]
pub fn lyrics_merge_dual_korean(lyrics: Lyrics) -> Lyrics {
    korean::merge_dual_korean(lyrics)
}

#[uniffi::export]
pub fn lyrics_merge_translation(lyrics: Lyrics, trans: Lyrics) -> Lyrics {
    korean::merge_translation(lyrics, &trans)
}

// ---- how they sound in Hangul

#[uniffi::export]
pub fn lyrics_is_japanese(lyrics: Lyrics) -> bool {
    hangul::is_japanese(&lyrics)
}

#[uniffi::export]
pub fn kana_to_hangul(text: String) -> Option<String> {
    hangul::kana_to_hangul(&text)
}

#[uniffi::export]
pub fn romaji_to_hangul(text: String) -> Option<String> {
    hangul::romaji_to_hangul(&text)
}

#[uniffi::export]
pub fn lyrics_fill_pron(lyrics: Lyrics, romaji: Option<Lyrics>) -> Lyrics {
    hangul::fill(lyrics, romaji.as_ref())
}

// ---- another recording's timing

#[uniffi::export]
pub fn borrow_is_speed_version(title: String) -> bool {
    borrow::is_speed_version(&title)
}

#[uniffi::export]
pub fn borrow_other_length(track_ms: i64, src_ms: i64) -> bool {
    borrow::other_length(track_ms, src_ms)
}

#[uniffi::export]
pub fn borrow_is_loose_length(track_ms: i64, src_ms: i64) -> bool {
    borrow::is_loose_length(track_ms, src_ms)
}

#[uniffi::export]
pub fn borrow_applies(lyrics: Lyrics, track_ms: i64) -> bool {
    borrow::applies(&lyrics, track_ms)
}

#[uniffi::export]
pub fn borrow_guess_start_ms(first_ms: i64, src_ms: i64, track_ms: i64, rate: f64) -> i64 {
    borrow::guess_start_ms(first_ms, src_ms, track_ms, rate)
}

#[uniffi::export]
pub fn borrow_rate_from_bpm(track_bpm: f32, src_bpm: f32) -> Option<f64> {
    borrow::rate_from_bpm(track_bpm, src_bpm)
}

#[uniffi::export]
pub fn borrow_rate_for(title: String, src_ms: i64, track_ms: i64, track_bpm: f32, src_bpm: f32) -> f64 {
    borrow::rate_for(&title, src_ms, track_ms, track_bpm, src_bpm)
}

/// None: the lyrics don't borrow timing and are shown as they are.
#[uniffi::export]
pub fn borrow_for_track(
    lyrics: Lyrics,
    title: String,
    track_ms: i64,
    saved_start_ms: i64,
    note: String,
    track_bpm: f32,
) -> Option<Lyrics> {
    borrow::for_track(lyrics, &title, track_ms, saved_start_ms, &note, track_bpm)
}

// ---- a page's lines

#[uniffi::remote(Record)]
pub struct PageLine {
    pub orig: String,
    pub ko: Option<String>,
    pub pron: Option<String>,
}

#[uniffi::remote(Enum)]
pub enum Keep {
    None,
    All,
    Between,
    BetweenLyric,
}

#[uniffi::remote(Record)]
pub struct Laid {
    pub lyrics: Option<Lyrics>,
    pub log: Option<String>,
}

/// The lyrics with a page's lines put on them by their text, and how many lines were.
#[derive(uniffi::Record)]
pub struct Applied {
    pub lyrics: Lyrics,
    pub lines: i32,
}

#[uniffi::export]
pub fn page_is_footnote_line(s: String) -> bool {
    page::is_footnote_line(&s)
}

#[uniffi::export]
pub fn page_no_footnotes(s: String) -> String {
    page::no_footnotes(&s)
}

#[uniffi::export]
pub fn page_is_meta_line(s: String) -> bool {
    page::is_meta_line(&s)
}

#[uniffi::export]
pub fn page_is_romaji_line(s: String) -> bool {
    page::is_romaji_line(&s)
}

#[uniffi::export]
pub fn page_is_junk_line(s: String) -> bool {
    page::is_junk_line(&s)
}

#[uniffi::export]
pub fn page_from_sequential(lines: Vec<String>) -> Vec<PageLine> {
    page::from_sequential(&lines)
}

#[uniffi::export]
pub fn page_ordered(pairs: Vec<PageLine>) -> Vec<PageLine> {
    page::ordered(&pairs)
}

#[uniffi::export]
pub fn page_retime(lyrics: Lyrics, pairs: Vec<PageLine>, want_ko: bool, keep: Keep) -> Laid {
    pairs::retime(&lyrics, &pairs, want_ko, keep)
}

#[uniffi::export]
pub fn page_lay(lyrics: Lyrics, pairs: Vec<PageLine>, want_ko: bool, keep: Keep) -> Laid {
    pairs::lay(&lyrics, &pairs, want_ko, keep)
}

#[uniffi::export]
pub fn page_overlay(lyrics: Lyrics, pairs: Vec<PageLine>, want_ko: bool) -> Option<Lyrics> {
    pairs::overlay(&lyrics, &pairs, want_ko)
}

#[uniffi::export]
pub fn page_apply(lyrics: Lyrics, pairs: Vec<PageLine>) -> Applied {
    let (lyrics, n) = pairs::apply(lyrics, &pairs);
    Applied {
        lyrics,
        lines: n as i32,
    }
}

#[uniffi::export]
pub fn page_enough(lyrics: Lyrics, pairs: Vec<PageLine>) -> Option<Lyrics> {
    pairs::enough(&lyrics, &pairs)
}

#[uniffi::export]
pub fn lyrics_repeats(lyrics: Lyrics) -> Lyrics {
    pairs::repeats(lyrics)
}

#[uniffi::export]
pub fn lyrics_similarity(a: String, b: String) -> f32 {
    pairs::similarity(&a, &b)
}

/// The share of the lines wanting a Korean line that have one.
#[uniffi::export]
pub fn lyrics_korean_share(lyrics: Lyrics) -> f32 {
    pairs::share(&lyrics)
}

// ---- what the page draws

#[uniffi::remote(Record)]
pub struct Shown {
    pub start_ms: i64,
    pub end_ms: i64,
    pub text: String,
    pub caption: Option<String>,
    pub credit: bool,
    pub spans: Vec<Span>,
    pub pron_from: i32,
    pub right: bool,
    pub behind: Option<Behind>,
}

#[uniffi::remote(Record)]
pub struct Behind {
    pub start_ms: i64,
    pub end_ms: i64,
    pub text: String,
    pub caption: Option<String>,
    pub spans: Vec<Span>,
    pub pron_from: i32,
}

#[uniffi::remote(Record)]
pub struct Span {
    pub to_char: i32,
    pub start_ms: i64,
    pub end_ms: i64,
}

#[uniffi::export]
pub fn timeline_shown(lyrics: Lyrics, sing: bool, preview: bool, korean_credits: bool) -> Vec<Shown> {
    timeline::shown(&lyrics, sing, preview, korean_credits)
}

#[uniffi::export]
pub fn timeline_is_tag_line(text: String) -> bool {
    timeline::is_tag_line(&text)
}
