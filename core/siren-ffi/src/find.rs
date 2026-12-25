//! Finding a song's lyrics (siren-lyrics, find): the providers, the web's pages and the order they are asked in. What the
//! app alone can do (a search in a hidden page, a video's captions by the player API, a song's ISRC) is asked back of it,
//! and so is whatever a test makes up in place of a source or of the network.

use crate::kept::TitleFile;
use crate::net::NetHeader;
use siren_lyrics::Lyrics;
use siren_lyrics::find::apple::{self, AppleHit, AppleTtml};
use siren_lyrics::find::fill::{self, Fill, FillSource, Filled, NamuFill, Run, Source, WebFill, WebTop, Why, YureFill};
use siren_lyrics::find::genius::Genius;
use siren_lyrics::find::isrc::{self, DeezerHit, From as IsrcFrom, IsrcFind};
use siren_lyrics::find::misses::Misses;
use siren_lyrics::find::more::{self, BetterLyrics, LyricsPlus, Unison};
use siren_lyrics::find::namu::{self, Article, Find, Log, Namuwiki};
use siren_lyrics::find::providers::{Kugou, Lrclib, NetEase, QqMusic, YtmTab};
use siren_lyrics::find::sync::{FirstAnswer, SyncPick};
use siren_lyrics::find::tempo::{self, Tempos};
use siren_lyrics::find::trail::{self, Step, What};
use siren_lyrics::find::web::{self, Google, Once, WebSearch};
use siren_lyrics::find::youtube::{self, YouTube};
use siren_lyrics::find::{Ask, Clock, Http, LyricsCand, Provider, Reach, SongQuery, Web, WebAnswer, loose, titles};
use siren_lyrics::genius::GeniusSong;
use siren_lyrics::namuwiki::NamuArticle;
use siren_lyrics::page::PageLine;
use siren_lyrics::pairs::Keep;
use siren_lyrics::web::WebLink;
use siren_lyrics::youtube::{CaptionCue, CaptionTrack, YouTubeVideo};
use siren_text::json;
use std::path::PathBuf;
use std::sync::Arc;
use std::time::{SystemTime, UNIX_EPOCH};

// ---- what a lookup is made of

#[uniffi::remote(Record)]
pub struct SongQuery {
    pub artist: String,
    pub title: String,
    pub album: String,
    pub duration_ms: i64,
    pub key: String,
    pub alt: Option<String>,
    pub isrc: Option<String>,
}

#[uniffi::remote(Record)]
pub struct LyricsCand {
    pub provider: String,
    pub id: String,
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
    pub synced: Option<bool>,
    pub extra: String,
    pub synced_text: Option<String>,
    pub plain_text: Option<String>,
}

#[uniffi::remote(Record)]
pub struct WebAnswer {
    pub code: i32,
    pub body: Option<String>,
}

/// Whether those asked for a song answered.
#[uniffi::remote(Record)]
pub struct Reach {
    pub answered: bool,
    pub silent: bool,
}

/// A made-up web, for tests. None: no answer.
#[uniffi::export(with_foreign)]
pub trait LyricsWeb: Send + Sync {
    fn answer(&self, url: String, headers: Vec<NetHeader>, timeout_ms: i32) -> Option<WebAnswer>;
}

struct MadeUp(Arc<dyn LyricsWeb>);

impl Http for MadeUp {
    fn answer(&self, url: &str, headers: &[(&str, &str)], timeout_ms: u32) -> Option<WebAnswer> {
        let header = |(name, value): &(&str, &str)| NetHeader {
            name: name.to_string(),
            value: value.to_string(),
        };
        self.0
            .answer(url.to_string(), headers.iter().map(header).collect(), timeout_ms as i32)
    }
}

/// Where the lyrics' requests go.
#[derive(uniffi::Object)]
pub struct LyricsNet(Arc<dyn Http>);

#[uniffi::export]
impl LyricsNet {
    /// The core's own client.
    #[uniffi::constructor]
    pub fn core(agent: String) -> Arc<LyricsNet> {
        Arc::new(LyricsNet(Arc::new(Web { agent })))
    }

    #[uniffi::constructor]
    pub fn made_up(web: Arc<dyn LyricsWeb>) -> Arc<LyricsNet> {
        Arc::new(LyricsNet(Arc::new(MadeUp(web))))
    }
}

/// Something only the app knows, asked by a name: a song's ISRC by its key, a YouTube Music song's own lyrics or the player
/// API's answer by a video's id.
#[uniffi::export(with_foreign)]
pub trait LyricsAsk: Send + Sync {
    fn ask(&self, name: String) -> Option<String>;
}

fn asking(ask: Arc<dyn LyricsAsk>) -> Ask {
    Arc::new(move |name| ask.ask(name.to_string()))
}

/// The app's Google search in a hidden page. None: no answer.
#[uniffi::export(with_foreign)]
pub trait GoogleLinks: Send + Sync {
    fn links(&self, words: String) -> Option<Vec<String>>;
}

/// A song's title in its own script, looked up.
#[uniffi::export(with_foreign)]
pub trait OwnTitleAsk: Send + Sync {
    fn resolve(&self, query: SongQuery) -> Option<String>;
}

#[uniffi::export(with_foreign)]
pub trait LyricsClock: Send + Sync {
    fn now(&self) -> i64;
}

/// None: the system's.
pub(crate) fn clock(c: Option<Arc<dyn LyricsClock>>) -> Clock {
    let system = || {
        SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map_or(0, |d| d.as_millis() as i64)
    };
    match c {
        Some(c) => Arc::new(move || c.now()),
        None => Arc::new(system),
    }
}

// ---- what need not be asked again

/// "Nothing there" per song and source.
#[derive(uniffi::Object)]
pub struct MissFile(Arc<Misses>);

#[uniffi::export]
impl MissFile {
    #[uniffi::constructor]
    pub fn open(path: Option<String>, ttl_ms: i64, now: Option<Arc<dyn LyricsClock>>) -> Arc<MissFile> {
        let m = Misses::open(path.map(PathBuf::from), ttl_ms, clock(now));
        Arc::new(MissFile(Arc::new(m)))
    }

    /// [ttl_ms]: a shorter time than the file's own; none: that.
    pub fn is_miss(&self, key: String, what: String, ttl_ms: Option<i64>) -> bool {
        match ttl_ms {
            Some(ttl) => self.0.is_miss_within(&key, &what, ttl),
            None => self.0.is_miss(&key, &what),
        }
    }

    pub fn miss(&self, key: String, what: String) {
        self.0.miss(&key, &what);
    }

    pub fn drop_what(&self, what: String) {
        self.0.drop_what(&what);
    }

    pub fn drop_before_301(&self) {
        self.0.drop_before_301();
    }

    pub fn forget(&self, key: String) {
        self.0.forget(&key);
    }
}

// ---- a song's ISRC

/// Where an ISRC came from.
#[uniffi::remote(Enum)]
pub enum IsrcFrom {
    Kept,
    Saved,
    Deezer,
    None,
}

#[derive(uniffi::Record)]
pub struct IsrcGot {
    pub isrc: Option<String>,
    pub from: IsrcFrom,
    pub why: String,
}

#[derive(uniffi::Object)]
pub struct IsrcSearch(Arc<IsrcFind>);

#[uniffi::export]
impl IsrcSearch {
    #[uniffi::constructor]
    pub fn open(
        net: Arc<LyricsNet>,
        path: Option<String>,
        most: u32,
        now: Option<Arc<dyn LyricsClock>>,
    ) -> Arc<IsrcSearch> {
        let f = IsrcFind::open(net.0.clone(), path.map(PathBuf::from), most as usize, clock(now));
        Arc::new(IsrcSearch(Arc::new(f)))
    }

    pub fn saved(&self, key: String) -> Option<String> {
        self.0.saved(&key)
    }

    pub fn forget(&self, key: String) {
        self.0.forget(&key);
    }

    pub fn find(&self, query: SongQuery) -> IsrcGot {
        let g = self.0.find(&query);
        IsrcGot {
            isrc: g.isrc,
            from: g.from,
            why: g.why,
        }
    }
}

/// Songs' tempos, one JSON file.
#[derive(uniffi::Object)]
pub struct TempoFile(Tempos);

#[uniffi::export]
impl TempoFile {
    #[uniffi::constructor]
    pub fn open(net: Arc<LyricsNet>, path: Option<String>) -> Arc<TempoFile> {
        Arc::new(TempoFile(Tempos::open(net.0.clone(), path.map(PathBuf::from))))
    }

    /// 0: looked for lately, there is none. None: to be looked for.
    pub fn known(&self, song: String, now: i64) -> Option<f32> {
        self.0.known(&song, now)
    }

    pub fn of_file(&self, song: String, head: Vec<u8>, now: i64) -> f32 {
        self.0.of_file(&song, &head, now)
    }

    pub fn find(
        &self,
        song: String,
        isrc: Option<String>,
        artist: String,
        title: String,
        duration_ms: i64,
        now: i64,
    ) -> f32 {
        self.0.find(&song, isrc.as_deref(), &artist, &title, duration_ms, now)
    }

    pub fn of_version(&self, artist: String, title: String, duration_ms: i64, now: i64) -> f32 {
        self.0.of_version(&artist, &title, duration_ms, now)
    }
}

#[uniffi::export]
pub fn tempo_tag(head: Vec<u8>) -> f32 {
    tempo::tag(&head)
}

#[uniffi::remote(Record)]
pub struct DeezerHit {
    pub id: i64,
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
    pub isrc: Option<String>,
}

#[uniffi::export]
pub fn deezer_pick(body: String, query: SongQuery) -> Option<DeezerHit> {
    isrc::pick(&json::object(&body).ok()?, &query)
}

#[uniffi::export]
pub fn deezer_by_length_pick(body: String, query: SongQuery) -> Option<DeezerHit> {
    isrc::by_length_pick(&json::object(&body).ok()?, &query)
}

#[uniffi::export]
pub fn deezer_by_length(artist: String, duration_ms: i64) -> String {
    isrc::by_length(&artist, duration_ms)
}

#[uniffi::export]
pub fn deezer_allowed(url: String) -> bool {
    siren_lyrics::find::only_on(&url, &[isrc::HOST])
}

// ---- the providers of synced lyrics

/// A provider of the app's own (a made-up one in tests).
#[uniffi::export(with_foreign)]
pub trait LyricsSource: Send + Sync {
    fn id(&self) -> String;
    fn name(&self) -> String;
    fn lookup(&self, query: SongQuery, want_korean: bool) -> Option<Lyrics>;
    /// None: it failed.
    fn candidates(&self, keyword: String, query: Option<SongQuery>) -> Option<Vec<LyricsCand>>;
    fn load(&self, cand: LyricsCand, want_korean: bool) -> Option<Lyrics>;
    fn sure(&self, query: SongQuery, lyrics: Lyrics) -> bool;
    fn no_answer(&self, query: SongQuery) -> bool;
}

struct Own(Arc<dyn LyricsSource>);

impl Provider for Own {
    fn id(&self) -> String {
        self.0.id()
    }

    fn name(&self) -> String {
        self.0.name()
    }

    fn lookup(&self, q: &SongQuery, want_korean: bool) -> Option<Lyrics> {
        self.0.lookup(q.clone(), want_korean)
    }

    fn candidates(&self, keyword: &str, q: Option<&SongQuery>) -> Option<Vec<LyricsCand>> {
        self.0.candidates(keyword.to_string(), q.cloned())
    }

    fn load(&self, c: &LyricsCand, want_korean: bool) -> Option<Lyrics> {
        self.0.load(c.clone(), want_korean)
    }

    fn sure(&self, q: &SongQuery, l: &Lyrics) -> bool {
        self.0.sure(q.clone(), l.clone())
    }

    fn no_answer(&self, q: &SongQuery) -> bool {
        self.0.no_answer(q.clone())
    }
}

#[derive(uniffi::Object)]
pub struct LyricsProvider(Arc<dyn Provider>);

fn provider(p: impl Provider + 'static) -> Arc<LyricsProvider> {
    Arc::new(LyricsProvider(Arc::new(p)))
}

#[uniffi::export]
impl LyricsProvider {
    #[uniffi::constructor]
    pub fn lrclib(net: Arc<LyricsNet>) -> Arc<LyricsProvider> {
        provider(Lrclib(net.0.clone()))
    }

    #[uniffi::constructor]
    pub fn net_ease(net: Arc<LyricsNet>) -> Arc<LyricsProvider> {
        provider(NetEase(net.0.clone()))
    }

    #[uniffi::constructor]
    pub fn qq_music(net: Arc<LyricsNet>) -> Arc<LyricsProvider> {
        provider(QqMusic(net.0.clone()))
    }

    #[uniffi::constructor]
    pub fn kugou(net: Arc<LyricsNet>) -> Arc<LyricsProvider> {
        provider(Kugou(net.0.clone()))
    }

    #[uniffi::constructor]
    pub fn lyrics_plus(net: Arc<LyricsNet>, isrc_of: Option<Arc<dyn LyricsAsk>>) -> Arc<LyricsProvider> {
        provider(LyricsPlus {
            http: net.0.clone(),
            isrc_of: isrc_of.map(asking),
            wait_ms: LyricsPlus::WAIT_MS,
        })
    }

    #[uniffi::constructor]
    pub fn better_lyrics(net: Arc<LyricsNet>, portato: bool) -> Arc<LyricsProvider> {
        let http = net.0.clone();
        provider(BetterLyrics { http, portato })
    }

    #[uniffi::constructor]
    pub fn unison(net: Arc<LyricsNet>) -> Arc<LyricsProvider> {
        provider(Unison(net.0.clone()))
    }

    /// [read]: a YouTube Music video's own Lyrics tab.
    #[uniffi::constructor]
    pub fn ytm_tab(read: Arc<dyn LyricsAsk>) -> Arc<LyricsProvider> {
        provider(YtmTab(asking(read)))
    }

    #[uniffi::constructor]
    pub fn apple(
        net: Arc<LyricsNet>,
        isrc_of: Option<Arc<dyn LyricsAsk>>,
        misses: Option<Arc<MissFile>>,
        isrcs: Option<Arc<IsrcSearch>>,
        now: Option<Arc<dyn LyricsClock>>,
    ) -> Arc<LyricsProvider> {
        provider(AppleTtml::new(
            net.0.clone(),
            isrc_of.map(asking),
            misses.map(|m| m.0.clone()),
            isrcs.map(|i| i.0.clone()),
            clock(now),
        ))
    }

    #[uniffi::constructor]
    pub fn own(source: Arc<dyn LyricsSource>) -> Arc<LyricsProvider> {
        provider(Own(source))
    }

    pub fn id(&self) -> String {
        self.0.id()
    }

    pub fn name(&self) -> String {
        self.0.name()
    }

    pub fn lookup(&self, query: SongQuery, want_korean: bool) -> Option<Lyrics> {
        self.0.lookup(&query, want_korean)
    }

    pub fn candidates(&self, keyword: String, query: Option<SongQuery>) -> Vec<LyricsCand> {
        self.0.candidates(&keyword, query.as_ref()).unwrap_or_default()
    }

    pub fn load(&self, cand: LyricsCand, want_korean: bool) -> Option<Lyrics> {
        self.0.load(&cand, want_korean)
    }

    pub fn sure(&self, query: SongQuery, lyrics: Lyrics) -> bool {
        self.0.sure(&query, &lyrics)
    }

    pub fn no_answer(&self, query: SongQuery) -> bool {
        self.0.no_answer(&query)
    }
}

fn all(l: Vec<Arc<LyricsProvider>>) -> Vec<Arc<dyn Provider>> {
    l.iter().map(|p| p.0.clone()).collect()
}

#[uniffi::remote(Record)]
pub struct FirstAnswer {
    pub lyrics: Option<Lyrics>,
    pub answered: bool,
}

/// Every provider asked at once, the best answer kept.
#[derive(uniffi::Object)]
pub struct ProviderPick(SyncPick);

#[uniffi::export]
impl ProviderPick {
    /// [wait_ms], [grace_ms], [top_ms]: None for the app's own times.
    #[uniffi::constructor]
    pub fn new(
        providers: Vec<Arc<LyricsProvider>>,
        wait_ms: Option<u64>,
        grace_ms: Option<u64>,
        top_ms: Option<u64>,
    ) -> Arc<ProviderPick> {
        Arc::new(ProviderPick(SyncPick::new(
            all(providers),
            wait_ms.unwrap_or(SyncPick::WAIT_MS),
            grace_ms.unwrap_or(SyncPick::GRACE_MS),
            top_ms.unwrap_or(SyncPick::TOP_MS),
        )))
    }

    pub fn find(
        &self,
        query: SongQuery,
        want_korean: bool,
        ids: Option<Vec<String>>,
        key: Option<String>,
    ) -> Option<Lyrics> {
        self.0.find(&query, want_korean, ids.as_deref(), key.as_deref())
    }

    /// Apple alone, while it is the first source.
    pub fn first_alone(
        &self,
        query: SongQuery,
        want_korean: bool,
        ids: Option<Vec<String>>,
        key: Option<String>,
    ) -> Option<FirstAnswer> {
        self.0.first_alone(&query, want_korean, ids.as_deref(), key.as_deref())
    }

    pub fn top_missed(&self, key: String) -> bool {
        self.0.top_missed(&key)
    }

    /// Whether the providers answered at the last [ProviderPick::find] for the song.
    pub fn reach(&self, key: String) -> Reach {
        self.0.reach(&key)
    }
}

#[uniffi::export]
pub fn more_sync_allowed(url: String) -> bool {
    siren_lyrics::find::only_on(&url, &more::hosts())
}

/// LyricsPlus's mirrors: in the order they are asked now, or as they are listed.
#[uniffi::export]
pub fn lyrics_plus_mirrors(as_asked: bool) -> Vec<String> {
    let l = if as_asked {
        more::mirrors()
    } else {
        more::MIRRORS.to_vec()
    };
    l.into_iter().map(String::from).collect()
}

#[uniffi::export]
pub fn lyrics_plus_last_good() -> Option<String> {
    more::last_good()
}

#[uniffi::export]
pub fn lyrics_plus_set_last_good(host: Option<String>) {
    more::set_last_good(host);
}

// ---- Apple Music's lyrics file

#[uniffi::remote(Record)]
pub struct AppleHit {
    pub url: String,
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
    pub word: bool,
}

/// Of a search answer (its JSON).
#[uniffi::export]
pub fn apple_found(body: String) -> Vec<AppleHit> {
    json::object(&body).map(|o| apple::hits(&o)).unwrap_or_default()
}

#[uniffi::export]
pub fn apple_isrc(s: String) -> Option<String> {
    apple::isrc(&s)
}

#[uniffi::export]
pub fn apple_allowed(url: String) -> bool {
    apple::allowed(&url)
}

#[uniffi::export]
pub fn apple_diag(key: String) -> Option<String> {
    apple::diag(&key)
}

#[uniffi::export]
pub fn apple_trans_langs(key: String) -> Option<Vec<String>> {
    apple::trans_langs(&key)
}

#[uniffi::export]
pub fn apple_probe(net: Arc<LyricsNet>) -> String {
    apple::probe(&*net.0, &clock(None))
}

// ---- another version's lyrics

#[derive(uniffi::Record)]
pub struct LooseLyrics {
    pub lyrics: Lyrics,
    pub cand: LyricsCand,
}

#[uniffi::export]
pub fn loose_find(
    providers: Vec<Arc<LyricsProvider>>,
    query: SongQuery,
    want_ko: bool,
    ids: Option<Vec<String>>,
) -> Option<LooseLyrics> {
    loose::find(&all(providers), &query, want_ko, ids.as_deref()).map(|(lyrics, cand)| LooseLyrics { lyrics, cand })
}

#[uniffi::export]
pub fn loose_base_title(title: String) -> String {
    loose::base_title(&title)
}

/// Candidates by how well they are the song, ties in the providers' order.
#[uniffi::export]
pub fn lyrics_rank_cands(query: SongQuery, order: Vec<String>, cands: Vec<LyricsCand>) -> Vec<LyricsCand> {
    loose::rank(&query, &order, cands)
}

#[uniffi::export]
pub fn lyrics_cand_score(title: String, artist: String, duration_ms: i64, cand: LyricsCand) -> i32 {
    loose::score(&title, &artist, duration_ms, &cand)
}

// ---- the web

#[derive(uniffi::Record)]
pub struct WebLinks {
    /// None: nobody answered.
    pub links: Option<Vec<WebLink>>,
    pub log: String,
}

#[derive(uniffi::Object)]
pub struct WebSearcher(Arc<WebSearch>);

fn logged(find: impl FnOnce(&mut String) -> Option<Vec<WebLink>>) -> WebLinks {
    let mut log = String::new();
    WebLinks {
        links: find(&mut log),
        log,
    }
}

#[uniffi::export]
impl WebSearcher {
    #[uniffi::constructor]
    pub fn new(net: Arc<LyricsNet>, google: Option<Arc<dyn GoogleLinks>>) -> Arc<WebSearcher> {
        let google = google.map(|g| Arc::new(move |words: &str| g.links(words.to_string())) as Google);
        let http = net.0.clone();
        Arc::new(WebSearcher(Arc::new(WebSearch { http, google })))
    }

    pub fn blogs(&self, words: String) -> WebLinks {
        logged(|log| self.0.blogs(&words, log))
    }
}

/// One song's web search, asked once for all who read its pages.
#[derive(uniffi::Object)]
pub struct SearchOnce(Arc<Once>);

#[uniffi::export]
impl SearchOnce {
    #[uniffi::constructor]
    pub fn new(web: Arc<WebSearcher>) -> Arc<SearchOnce> {
        Arc::new(SearchOnce(Arc::new(Once::new(web.0.clone()))))
    }
}

#[derive(uniffi::Record)]
pub struct NamuFound {
    pub article: Option<NamuArticle>,
    pub url: Option<String>,
    pub log: String,
    /// An answer was missing: nothing found may not mean none there.
    pub flaky: bool,
}

fn namu_found(find: impl FnOnce(&mut Log) -> Option<Article>) -> NamuFound {
    let mut log = Log::default();
    let (article, url) = find(&mut log).map(|a| (a.lines, a.url)).unzip();
    NamuFound {
        article,
        url,
        log: log.text,
        flaky: log.flaky,
    }
}

#[derive(uniffi::Object)]
pub struct NamuReader(Arc<Namuwiki>);

#[uniffi::export]
impl NamuReader {
    #[uniffi::constructor]
    pub fn new(net: Arc<LyricsNet>, web: Option<Arc<WebSearcher>>) -> Arc<NamuReader> {
        Arc::new(NamuReader(Arc::new(Namuwiki {
            http: net.0.clone(),
            web: web.map(|w| w.0.clone()),
        })))
    }

    pub fn find(&self, query: SongQuery) -> NamuFound {
        namu_found(|log| self.0.find(&query, &mut Find::default(), log))
    }

    pub fn document(&self, doc: String, artist: Option<String>, title: Option<String>) -> NamuFound {
        namu_found(|log| self.0.document(&doc, artist.as_deref(), title.as_deref(), log))
    }
}

/// An article's lyrics read from its page as it is at hand.
#[uniffi::export]
pub fn namu_read(html: String, doc: String, artist: Option<String>, title: Option<String>) -> NamuFound {
    namu_found(|log| namu::read(&html, &doc, artist.as_deref(), title.as_deref(), log))
}

#[derive(uniffi::Object)]
pub struct GeniusReader(Arc<Genius>);

#[uniffi::export]
impl GeniusReader {
    #[uniffi::constructor]
    pub fn new(net: Arc<LyricsNet>) -> Arc<GeniusReader> {
        Arc::new(GeniusReader(Arc::new(Genius(net.0.clone()))))
    }

    pub fn search(&self, words: String) -> Vec<GeniusSong> {
        self.0.search(&words)
    }

    pub fn korean_translation_url(&self, id: i64) -> Option<String> {
        self.0.korean_translation_url(id)
    }

    pub fn lines(&self, url: String) -> Vec<String> {
        self.0.lines(&url)
    }
}

#[derive(uniffi::Record)]
pub struct YouTubeProbe {
    pub status: String,
    pub summary: String,
    pub by_player: String,
    pub by_page: String,
}

/// A video's caption tracks and length, and where they were listed.
#[derive(uniffi::Record)]
pub struct ListedCaptions {
    pub tracks: Vec<CaptionTrack>,
    pub length_ms: i64,
    pub via: String,
}

#[derive(uniffi::Object)]
pub struct YouTubeReader(Arc<YouTube>);

#[uniffi::export]
impl YouTubeReader {
    /// [player]: the player API's answer for a video, in JSON.
    #[uniffi::constructor]
    pub fn new(net: Arc<LyricsNet>, player: Option<Arc<dyn LyricsAsk>>) -> Arc<YouTubeReader> {
        Arc::new(YouTubeReader(Arc::new(YouTube {
            http: net.0.clone(),
            player: player.map(asking),
        })))
    }

    pub fn listed(&self, video: String) -> Option<ListedCaptions> {
        self.0.listed(&video).map(|l| ListedCaptions {
            tracks: l.tracks,
            length_ms: l.length_ms,
            via: l.via.into(),
        })
    }

    pub fn cues(&self, url: String) -> Vec<CaptionCue> {
        self.0.cues(&url)
    }

    pub fn captions(&self, video: YouTubeVideo, base: Option<Lyrics>, want_ko: bool) -> Filling {
        self.0.captions(&video, base.as_ref(), want_ko).into()
    }

    pub fn probe(&self) -> YouTubeProbe {
        let p = self.0.probe();
        YouTubeProbe {
            status: p.status.into(),
            summary: p.summary,
            by_player: p.by_player,
            by_page: p.by_page,
        }
    }
}

/// YouTube's search page for [words].
#[uniffi::export]
pub fn youtube_search_page(net: Arc<LyricsNet>, words: String, timeout_ms: u32) -> Option<String> {
    youtube::search_page(&*net.0, &words, timeout_ms)
}

// ---- the sources that fill in

/// The lyrics with a source's lines, or why it had none.
#[derive(uniffi::Record)]
pub struct Filling {
    pub lyrics: Option<Lyrics>,
    pub why: String,
    /// It may be different soon: not remembered as the song having none.
    pub flaky: bool,
}

impl From<Filled> for Filling {
    fn from(f: Filled) -> Filling {
        match f {
            Ok(r) => Filling {
                lyrics: Some(r),
                why: String::new(),
                flaky: false,
            },
            Err(w) => Filling {
                lyrics: None,
                why: w.text,
                flaky: w.flaky,
            },
        }
    }
}

/// A source of the app's own (a made-up one in tests).
#[uniffi::export(with_foreign)]
pub trait LyricsFiller: Send + Sync {
    fn id(&self) -> String;
    fn fill(&self, query: SongQuery, base: Option<Lyrics>, want_ko: bool) -> Filling;
}

struct OwnFiller(Arc<dyn LyricsFiller>);

impl FillSource for OwnFiller {
    fn id(&self) -> String {
        self.0.id()
    }

    fn fill(&self, q: &SongQuery, base: Option<&Lyrics>, want_ko: bool) -> Filled {
        let f = self.0.fill(q.clone(), base.cloned(), want_ko);
        f.lyrics.ok_or(Why {
            text: f.why,
            flaky: f.flaky,
        })
    }
}

/// One source's turn.
#[derive(uniffi::Object)]
pub struct FillTurn {
    source: Source,
    /// Namuwiki's own, which the web's turn takes in.
    namu: Option<Arc<NamuFill>>,
}

fn turn(s: impl FillSource + 'static) -> Arc<FillTurn> {
    Arc::new(FillTurn {
        source: Source::Other(Arc::new(s)),
        namu: None,
    })
}

#[uniffi::export]
impl FillTurn {
    /// The web's pages of [kinds] in one turn, with Namuwiki's article when it is given and named among them.
    #[uniffi::constructor]
    pub fn web_top(
        net: Arc<LyricsNet>,
        found: Arc<SearchOnce>,
        kinds: Vec<String>,
        namu: Option<Arc<FillTurn>>,
    ) -> Arc<FillTurn> {
        let top = WebTop {
            http: net.0.clone(),
            found: found.0.clone(),
            kinds,
            namu: namu.and_then(|n| n.namu.clone()),
        };
        Arc::new(FillTurn {
            source: Source::Web(Arc::new(top)),
            namu: None,
        })
    }

    #[uniffi::constructor]
    pub fn namu(reader: Arc<NamuReader>, own_title: Option<Arc<dyn OwnTitleAsk>>) -> Arc<FillTurn> {
        let n = Arc::new(NamuFill {
            namu: reader.0.clone(),
            own_title: own_title.map(|t| Arc::new(move |q: &SongQuery| t.resolve(q.clone())) as fill::OwnTitle),
        });
        Arc::new(FillTurn {
            source: Source::Other(n.clone()),
            namu: Some(n),
        })
    }

    #[uniffi::constructor]
    pub fn you_tube(reader: Arc<YouTubeReader>) -> Arc<FillTurn> {
        turn(fill::YouTubeFill(reader.0.clone()))
    }

    #[uniffi::constructor]
    pub fn genius(reader: Arc<GeniusReader>) -> Arc<FillTurn> {
        turn(fill::GeniusFill(reader.0.clone()))
    }

    /// The Tistory posts alone, or the other pages.
    #[uniffi::constructor]
    pub fn web(net: Arc<LyricsNet>, found: Arc<SearchOnce>, tistory: bool) -> Arc<FillTurn> {
        turn(WebFill {
            http: net.0.clone(),
            found: found.0.clone(),
            which: if tistory { fill::TISTORY } else { fill::OTHERS },
        })
    }

    #[uniffi::constructor]
    pub fn yure(net: Arc<LyricsNet>, found: Arc<SearchOnce>) -> Arc<FillTurn> {
        turn(YureFill {
            http: net.0.clone(),
            found: found.0.clone(),
        })
    }

    #[uniffi::constructor]
    pub fn own(filler: Arc<dyn LyricsFiller>) -> Arc<FillTurn> {
        turn(OwnFiller(filler))
    }

    pub fn fill(&self, query: SongQuery, base: Option<Lyrics>, want_ko: bool) -> Filling {
        self.source.get().fill(&query, base.as_ref(), want_ko).into()
    }
}

#[uniffi::export(with_foreign)]
pub trait LooseAsk: Send + Sync {
    fn find(&self, query: SongQuery) -> Option<Lyrics>;
}

/// True once the song is no longer wanted.
#[uniffi::export(with_foreign)]
pub trait LyricsStop: Send + Sync {
    fn stopped(&self) -> bool;
}

/// The sources in turn.
#[derive(uniffi::Object)]
pub struct FillOrder(Fill);

#[uniffi::export]
impl FillOrder {
    #[uniffi::constructor]
    pub fn new(turns: Vec<Arc<FillTurn>>, misses: Option<Arc<MissFile>>) -> Arc<FillOrder> {
        let sources = turns.iter().map(|t| t.source.clone()).collect();
        Arc::new(FillOrder(Fill::new(sources, misses.map(|m| m.0.clone()))))
    }

    /// Whether the sources answered at the last [FillOrder::run] for the song. `silent`: it still lacks lyrics, or its
    /// Korean lines, that one which did not answer may have.
    pub fn reach(&self, key: String) -> Reach {
        self.0.reach(&key)
    }

    #[allow(clippy::too_many_arguments)]
    pub fn run(
        &self,
        query: SongQuery,
        start: Option<Lyrics>,
        want_ko: bool,
        key: String,
        ids: Option<Vec<String>>,
        loose: Option<Arc<dyn LooseAsk>>,
        stop: Arc<dyn LyricsStop>,
    ) -> Option<Lyrics> {
        let find = loose.map(|l| move |q: &SongQuery| l.find(q.clone()));
        let how = Run {
            want_ko,
            key: &key,
            ids: ids.as_deref(),
            loose: find.as_ref().map(|f| f as fill::Loose),
            stop: &|| stop.stopped(),
        };
        self.0.run(&query, start, &how)
    }
}

/// A page's lines on lyrics: laid on synced ones, else matched line by line.
#[uniffi::export]
pub fn page_on_lyrics(base: Lyrics, pairs: Vec<PageLine>, source: String, keep: Keep) -> Option<Lyrics> {
    web::on_lyrics(&base, &pairs, &source, keep)
}

#[uniffi::export]
pub fn web_kind_id(url: String) -> String {
    fill::kind_id(&url).into()
}

// ---- what each source said

#[uniffi::remote(Enum)]
pub enum What {
    Used,
    Other,
    None,
    Timeout,
    Skipped,
    Cut,
}

#[uniffi::remote(Record)]
pub struct Step {
    pub source: String,
    pub what: What,
    pub detail: Option<String>,
    pub ms: i64,
}

#[uniffi::export]
pub fn trail_begin(key: String) {
    trail::begin(&key);
}

#[uniffi::export]
pub fn trail_add(key: String, step: Step) {
    trail::add(Some(&key), step);
}

#[uniffi::export]
pub fn trail_of(key: String) -> Option<Vec<Step>> {
    trail::of(&key)
}

#[uniffi::export]
pub fn trail_tally(ids: Vec<String>) -> String {
    trail::tally(&ids)
}

#[uniffi::export]
pub fn trail_site(url: String) -> Option<String> {
    trail::site(&url)
}

// ---- a title in the song's own script

#[derive(uniffi::Record)]
pub struct TitleGot {
    pub title: Option<String>,
    pub log: String,
}

#[uniffi::export]
impl TitleFile {
    /// Looks the title of [query] up and remembers the answer; a remembered one is given without asking.
    pub fn resolve(
        &self,
        query: SongQuery,
        now: i64,
        genius: Option<Arc<GeniusReader>>,
        netease: Option<Arc<LyricsProvider>>,
        qq: Option<Arc<LyricsProvider>>,
    ) -> TitleGot {
        let from = titles::Sources {
            genius: genius.as_ref().map(|g| &*g.0),
            netease: netease.as_ref().map(|p| &*p.0),
            qq: qq.as_ref().map(|p| &*p.0),
        };
        let mut log = String::new();
        let title = titles::resolve(&self.0, &query, now, from, &mut log);
        TitleGot { title, log }
    }
}
