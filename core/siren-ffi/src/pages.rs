//! Lyrics on web pages: what a search finds, and the lines read off a blog, Namuwiki, Genius and YouTube (siren-lyrics).

use siren_lyrics::Lyrics;
use siren_lyrics::genius::{self, GeniusSong};
use siren_lyrics::html;
use siren_lyrics::namuwiki::{self, NamuArticle};
use siren_lyrics::page::PageLine;
use siren_lyrics::web::{self, PageKind, SearchEngine, WebLink};
use siren_lyrics::youtube::{self, CaptionCue, CaptionTrack, YouTubeVideo};

// ---- any page

#[uniffi::export]
pub fn html_decode(s: String) -> String {
    html::decode(&s)
}

#[uniffi::export]
pub fn html_lines(html: String) -> Vec<String> {
    html::lines(&html)
}

#[uniffi::remote(Enum)]
pub enum SearchEngine {
    NaverWeb,
    NaverBlog,
    DaumBlog,
    DuckDuckGo,
    Bing,
}

#[uniffi::remote(Record)]
pub struct WebLink {
    pub url: String,
    pub title: String,
}

#[uniffi::export]
pub fn search_links(engine: SearchEngine, html: String) -> Vec<WebLink> {
    web::links(engine, &html)
}

#[uniffi::remote(Enum)]
pub enum PageKind {
    Yure,
    Tistory,
    Other,
}

#[uniffi::export]
pub fn web_page_url(url: String) -> Option<String> {
    web::page_url(&url)
}

#[uniffi::export]
pub fn web_page_kind(url: String) -> PageKind {
    web::kind(&url)
}

/// The order among answers about as good; no address is Namuwiki's article.
#[uniffi::export]
pub fn web_page_place(url: Option<String>) -> i32 {
    web::place(url.as_deref())
}

#[uniffi::export]
pub fn web_page_pairs(html: String) -> Vec<PageLine> {
    web::page_pairs(&html)
}

#[uniffi::export]
pub fn web_page_plain_fits(html: String, pairs: Vec<PageLine>, artist: String, titles: Vec<String>) -> bool {
    web::plain_fits(&html, &pairs, &artist, &titles)
}

// ---- Namuwiki

#[uniffi::remote(Record)]
pub struct NamuArticle {
    pub pairs: Vec<PageLine>,
    pub plain: Vec<String>,
    pub options: Vec<Vec<PageLine>>,
}

#[uniffi::export]
pub fn namu_parse(html: String, title: String) -> NamuArticle {
    namuwiki::parse(&html, &title)
}

#[uniffi::export]
pub fn namu_candidates(artist: String, title: String, clean: String) -> Vec<String> {
    namuwiki::candidates(&artist, &title, &clean)
}

#[uniffi::export]
pub fn namu_article_url(doc: String) -> String {
    namuwiki::article_url(&doc)
}

#[uniffi::export]
pub fn namu_doc_of(url: String) -> Option<String> {
    namuwiki::doc_of(&url)
}

#[uniffi::export]
pub fn namu_doc_fits(doc: String, title: String) -> bool {
    namuwiki::doc_fits(&doc, &title)
}

#[uniffi::export]
pub fn namu_pick_docs(links: Vec<String>, artist: String, title: String, others: bool) -> Vec<String> {
    namuwiki::pick_docs(links.iter().map(|l| &**l), &artist, &title, others)
}

#[uniffi::export]
pub fn namu_is_challenge(html: String) -> bool {
    namuwiki::is_challenge(&html)
}

#[uniffi::export]
pub fn namu_has_part_named(html: String, title: String) -> bool {
    namuwiki::has_part_named(&html, &title)
}

#[uniffi::export]
pub fn namu_is_translation_layout(lines: Vec<String>) -> bool {
    namuwiki::is_translation_layout(&lines)
}

#[uniffi::export]
pub fn namu_is_song_article(html: String, artist: String, title: String, clean: String, check_artist: bool) -> bool {
    namuwiki::is_song_article(&html, &artist, &title, &clean, check_artist)
}

#[uniffi::export]
pub fn page_names_artist(html: String, artist: String) -> bool {
    namuwiki::names_artist(&html, &artist)
}

#[uniffi::export]
pub fn artist_aliases(artist: String) -> Vec<String> {
    namuwiki::artist_aliases(&artist)
}

#[uniffi::export]
pub fn artist_reading(artist: String) -> Option<String> {
    namuwiki::artist_reading(&artist)
}

// ---- Genius

#[uniffi::remote(Record)]
pub struct GeniusSong {
    pub id: i64,
    pub title: String,
    pub artists: String,
    pub url: String,
    pub translation: bool,
    pub instrumental: bool,
}

#[uniffi::export]
pub fn genius_search(body: String) -> Vec<GeniusSong> {
    genius::search(&body)
}

#[uniffi::export]
pub fn genius_korean_translation(body: String) -> Option<String> {
    genius::korean_translation(&body)
}

#[uniffi::export]
pub fn genius_page_lines(html: String) -> Vec<String> {
    genius::page_lines(&html)
}

#[uniffi::export]
pub fn genius_is_section(line: String) -> bool {
    genius::is_section(&line)
}

#[uniffi::export]
pub fn genius_pair(orig: Vec<String>, tr: Vec<String>) -> Vec<PageLine> {
    genius::pair(&orig, &tr)
}

// ---- YouTube's captions

#[uniffi::remote(Record)]
pub struct YouTubeVideo {
    pub id: String,
    pub title: String,
    pub channel: String,
    pub length_ms: i64,
    pub verified: bool,
}

#[uniffi::remote(Record)]
pub struct CaptionTrack {
    pub lang: String,
    pub auto: bool,
    pub url: String,
}

#[uniffi::remote(Record)]
pub struct CaptionCue {
    pub start_ms: i64,
    pub dur_ms: i64,
    pub text: String,
}

/// The captions a video has, and its length.
#[derive(uniffi::Record)]
pub struct CaptionList {
    pub tracks: Vec<CaptionTrack>,
    pub length_ms: i64,
}

impl From<(Vec<CaptionTrack>, i64)> for CaptionList {
    fn from((tracks, length_ms): (Vec<CaptionTrack>, i64)) -> CaptionList {
        CaptionList { tracks, length_ms }
    }
}

#[uniffi::export]
pub fn youtube_video_id(url: String) -> Option<String> {
    youtube::video_id(&url)
}

#[uniffi::export]
pub fn youtube_search(html: String) -> Vec<YouTubeVideo> {
    youtube::search(&html)
}

#[uniffi::export]
pub fn youtube_pick(
    all: Vec<YouTubeVideo>,
    artist: String,
    clean: String,
    alt: Option<String>,
    track_ms: i64,
) -> Vec<YouTubeVideo> {
    youtube::pick(&all, &artist, &clean, alt.as_deref(), track_ms)
}

/// Of the player API's answer (its JSON).
#[uniffi::export]
pub fn youtube_listed(player: String) -> Option<CaptionList> {
    siren_text::json::object(&player)
        .ok()
        .map(|p| youtube::listed(&p).into())
}

/// Of a watch page.
#[uniffi::export]
pub fn youtube_listed_on_page(html: String) -> Option<CaptionList> {
    youtube::listed_on_page(&html).map(Into::into)
}

#[uniffi::export]
pub fn youtube_original_track(tracks: Vec<CaptionTrack>, lyrics: Option<Lyrics>) -> Option<CaptionTrack> {
    youtube::original_track(&tracks, lyrics.as_ref()).cloned()
}

#[uniffi::export]
pub fn youtube_with_format(url: String, fmt: String) -> String {
    youtube::with_format(&url, &fmt)
}

#[uniffi::export]
pub fn youtube_json3(body: String) -> Vec<CaptionCue> {
    youtube::json3(&body)
}

#[uniffi::export]
pub fn youtube_xml(body: String) -> Vec<CaptionCue> {
    youtube::xml(&body)
}

#[uniffi::export]
pub fn youtube_pair_cues(orig: Vec<CaptionCue>, ko: Vec<CaptionCue>) -> Vec<PageLine> {
    youtube::pair_cues(&orig, &ko)
}

#[uniffi::export]
pub fn youtube_by_time(lyrics: Lyrics, ko: Vec<CaptionCue>) -> Option<Lyrics> {
    youtube::by_time(&lyrics, &ko)
}
