//! What fills in after the synced providers (§3.3): Korean lines for lyrics that have none, or the lyrics themselves when no
//! provider had any. The order (0.0.7 feedback 18, 12-07; b84, user 12-12 "걍 웹 최상단. 근데 읽기쉬운 순으로"; 3.0.1, user card
//! 12-19 "yure·나무위키 먼저"): the web's pages and Namuwiki in one turn ([WebTop]) → YouTube → Genius. A source is asked only
//! while the lyrics still want it: none yet, or a foreign song without its Korean lines. A source that found nothing for a
//! song is not asked again for three days ([super::misses]).

use super::genius::Genius;
use super::misses::Misses;
use super::namu::{Article, Find, Log, Namuwiki};
use super::trail::{self, Step, What, site, sync_kind};
use super::web::{Once, Pages, artist_names, is_of, on_lyrics, plain, yure_pages};
use super::youtube::YouTube;
use super::{Heard, Http, Later, Reach, Recent, SongQuery, hold, joined};
use crate::borrow::other_length;
use crate::genius::{is_section, pair};
use crate::korean::needs_korean;
use crate::namuwiki::doc_of;
use crate::page::PageLine;
use crate::pairs::{Keep, apply, enough, lay, share};
use crate::song::{unrelated, version_mismatch};
use crate::web::{PageKind, kind, page_pairs, page_url, place, plain_fits};
use crate::{Line, Lyrics};
use siren_text::{has_hangul, take, trim};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

/// Why a source had nothing (3.0.1 N9: the source sheet and the self test said only "없음", so a Namuwiki miss could not be
/// told from a bot check).
#[derive(Clone, Debug, PartialEq)]
pub struct Why {
    pub text: String,
    /// It may be different soon (N3): a bot check, a time-out, a server error or a search that did not answer is not
    /// remembered as the song having none.
    pub flaky: bool,
}

impl Why {
    const MOST: usize = 90;

    /// Nothing there for this song: remembered three days.
    pub fn none(why: &str) -> Why {
        Why {
            text: take(why, Why::MOST).to_string(),
            flaky: false,
        }
    }

    /// Nothing this time (no answer, a bot check, a server error): asked again at the next lookup.
    pub fn failed(why: &str) -> Why {
        Why {
            flaky: true,
            ..Why::none(why)
        }
    }
}

/// The lyrics with a source's lines, or why it had nothing usable.
pub type Filled = Result<Lyrics, Why>;

pub trait FillSource: Send + Sync {
    fn id(&self) -> String;

    /// [base]: the lyrics so far (None: none).
    fn fill(&self, q: &SongQuery, base: Option<&Lyrics>, want_ko: bool) -> Filled;
}

pub const YURE: &str = "yure";
pub const TISTORY: &str = "tistory";
pub const OTHERS: &str = "web";
pub const NAMU: &str = "namu";
/// The web's page kinds, as Settings > Lyrics names them.
pub const KINDS: [&str; 3] = [YURE, TISTORY, OTHERS];

/// The loose lookup's id in the trail (the source sheet's "다른 버전 가사").
pub const LOOSE: &str = "loose";
/// A source's Korean lines are taken when they cover this share of the lines that want one (user 12-07).
pub const ENOUGH: f32 = 0.6;

pub fn kind_id(url: &str) -> &'static str {
    match kind(url) {
        PageKind::Yure => YURE,
        PageKind::Tistory => TISTORY,
        PageKind::Other => OTHERS,
    }
}

fn label(kind: &str) -> &'static str {
    match kind {
        YURE => "yure.me",
        TISTORY => "Tistory",
        _ => "Web",
    }
}

fn at(url: &str, r: Lyrics) -> Lyrics {
    Lyrics {
        page: Some(url.to_string()),
        ..r
    }
}

// ---- the sources in turn

/// One of [Fill]'s sources. The web's pages are told apart, because their turn is made of the kinds switched on.
#[derive(Clone)]
pub enum Source {
    Web(Arc<WebTop>),
    Other(Arc<dyn FillSource>),
}

impl Source {
    pub fn get(&self) -> &dyn FillSource {
        match self {
            Source::Web(w) => &**w,
            Source::Other(s) => &**s,
        }
    }

    fn asks_namu(&self) -> bool {
        match self {
            Source::Web(w) => w.asks_namu(),
            Source::Other(s) => s.id() == NAMU,
        }
    }

    /// The source a step is named after: the web's turn that took Namuwiki's article is Namuwiki's step (3.0.1).
    fn step_id(&self, got: &Lyrics) -> String {
        match self {
            Source::Web(_) if got.page.as_deref().and_then(doc_of).is_some() => NAMU.into(),
            _ => self.get().id(),
        }
    }
}

pub struct Fill {
    pub sources: Vec<Source>,
    pub misses: Option<Arc<Misses>>,
    /// Whether those asked for a song answered ([Fill::reach]).
    reach: Mutex<Recent<Reach>>,
}

/// A lookup of another version's lyrics.
pub type Loose<'a> = &'a dyn Fn(&SongQuery) -> Option<Lyrics>;

/// How one lookup goes.
#[derive(Clone, Copy)]
pub struct Run<'a> {
    pub want_ko: bool,
    /// The song.
    pub key: &'a str,
    /// Settings > Lyrics' switched-on fill sources in the user's order (None: all, the built-in order).
    pub ids: Option<&'a [String]>,
    /// The lyrics of another version of the song ([super::loose]), asked when nothing had lyrics, right after Namuwiki, or
    /// after the last source when Namuwiki is off.
    pub loose: Option<Loose<'a>>,
    /// True once the song is no longer wanted (Q3): no further source is asked.
    pub stop: &'a dyn Fn() -> bool,
}

fn used(source: String, got: &Lyrics, base: Option<&Lyrics>, what: What, ms: i64) -> Step {
    let page = got
        .page
        .as_deref()
        .filter(|p| base.and_then(|b| b.page.as_deref()) != Some(p));
    Step {
        source,
        what,
        detail: page.and_then(site),
        ms,
    }
}

impl Fill {
    pub fn new(sources: Vec<Source>, misses: Option<Arc<Misses>>) -> Fill {
        Fill {
            sources,
            misses,
            reach: Mutex::new(Recent::new(64)),
        }
    }

    /// Whether the sources answered at the last [Fill::run] for the song [key]. [Reach::silent] only when that matters:
    /// the song still has no lyrics, or lacks its Korean lines, and one that did not answer may have them.
    pub fn reach(&self, key: &str) -> Reach {
        hold(&self.reach).get(key).copied().unwrap_or_default()
    }

    /// The sources in the order they are asked, the web's page kinds (and Namuwiki, when the web's turn reads it) as one
    /// turn at the first of them; the web's pages switched off, Namuwiki is asked alone.
    fn order(&self, ids: Option<&[String]>) -> Vec<Source> {
        let top = self.sources.iter().find_map(|s| match s {
            Source::Web(w) => Some(w),
            Source::Other(_) => None,
        });
        let all: Vec<String> = self.sources.iter().map(|s| s.get().id()).collect();
        let ids = ids.unwrap_or(&all);
        let pooled = |id: &str| KINDS.contains(&id) || id == NAMU && top.is_some_and(|t| t.namu.is_some());
        let kinds: Vec<String> = ids.iter().filter(|id| pooled(id)).cloned().collect();
        let alone = !kinds.is_empty() && kinds.iter().all(|k| k == NAMU);
        let mut web_done = false;
        let mut l = Vec::new();
        for id in ids {
            match top.filter(|_| pooled(id) && !alone) {
                Some(_) if web_done => {}
                Some(top) => {
                    web_done = true;
                    l.push(Source::Web(Arc::new(top.only(kinds.clone()))));
                }
                None => {
                    let own = |s: &&Source| matches!(s, Source::Other(o) if o.id() == *id);
                    l.extend(self.sources.iter().find(own).cloned());
                }
            }
        }
        l
    }

    /// [start] with what the sources add to it.
    pub fn run(&self, q: &SongQuery, start: Option<Lyrics>, how: &Run) -> Option<Lyrics> {
        let mut r = start;
        let mut loose = how.loose;
        let mut try_loose = |r: &mut Option<Lyrics>| {
            if (how.stop)() {
                return;
            }
            let Some(find) = loose.take().filter(|_| r.is_none()) else {
                return;
            };
            *r = find(q);
            let step = Step {
                source: LOOSE.into(),
                what: if r.is_some() { What::Used } else { What::None },
                detail: r.as_ref().map(|r| sync_kind(r).into()),
                ms: -1,
            };
            trail::add(Some(how.key), step);
        };
        let done = |r: &Lyrics| !how.want_ko || !needs_korean(r) || share(r) >= ENOUGH;
        // (user 12-07, "출처 우선에 yure.me도 추가", "가중치는 성능 먹으니 단순하게"): the sources in their fixed order, and the
        // FIRST whose Korean lines cover [ENOUGH] of the lines is taken; one that covers less is kept only as the best so
        // far, and the next source is asked on the lyrics as they were (no scoring, no reading of several at once)
        let mut base = r.clone();
        let mut reach = Reach::default();
        let mut best: Option<(f32, String, Lyrics)> = None;
        for s in self.order(how.ids) {
            // (2.0.0 b68 Q3: the song was skipped past: no further source; what was found is kept)
            if (how.stop)() {
                break;
            }
            let Some(cur) = &r else {
                if let Some((got, ms)) = self.ask(s.get(), q, None, how, &mut reach) {
                    trail::add(Some(how.key), used(s.step_id(&got), &got, None, What::Used, ms));
                    base = Some(got.clone());
                    r = Some(got);
                }
                if s.asks_namu() {
                    try_loose(&mut r);
                }
                if r.as_ref().is_some_and(done) {
                    break;
                }
                continue;
            };
            if done(cur) {
                break;
            }
            let Some((got, ms)) = self.ask(s.get(), q, base.as_ref(), how, &mut reach) else {
                continue;
            };
            let (sh, id) = (share(&got), s.step_id(&got));
            let what = if sh >= ENOUGH { What::Used } else { What::Other };
            trail::add(Some(how.key), used(id.clone(), &got, base.as_ref(), what, ms));
            if what == What::Used {
                (r, best) = (Some(got), None);
                break;
            }
            if best.as_ref().is_none_or(|(b, ..)| sh > *b) {
                best = Some((sh, id, got));
            }
        }
        // none covered enough: the one that covered the most (over what the lyrics had of their own)
        if let Some((sh, id, got)) = best
            && sh > share(r.as_ref().unwrap_or(&got))
        {
            r = Some(got);
            trail::mark(how.key, &id);
        }
        try_loose(&mut r);
        reach.silent &= !r.as_ref().is_some_and(done);
        hold(&self.reach).put(how.key, reach);
        r
    }

    /// One source's turn: its lyrics and how long it took, or None (remembered as a miss, or skipped as one). Only a real
    /// "nothing there" is remembered (3.0.1 N3: a bot check, a time-out or a search that did not answer was kept three days
    /// as "this song has none", "나무위키 가사 있는데 못가져올때 있음"); why it had nothing goes in the trail.
    fn ask(
        &self,
        s: &dyn FillSource,
        q: &SongQuery,
        base: Option<&Lyrics>,
        how: &Run,
        reach: &mut Reach,
    ) -> Option<(Lyrics, i64)> {
        let what = s.id() + if base.is_none() { ":plain" } else { ":ko" };
        let step = |what: What, detail: Option<String>, ms: i64| {
            let source = s.id();
            trail::add(
                Some(how.key),
                Step {
                    source,
                    what,
                    detail,
                    ms,
                },
            );
        };
        if self.misses.as_ref().is_some_and(|m| m.is_miss(how.key, &what)) {
            step(What::Skipped, None, -1);
            return None;
        }
        let start = Instant::now();
        let got = s.fill(q, base, how.want_ko);
        let ms = start.elapsed().as_millis() as i64;
        let silent = got.as_ref().is_err_and(|why| why.flaky);
        reach.add(Reach {
            answered: !silent,
            silent,
        });
        match got {
            Ok(r) => Some((r, ms)),
            Err(why) => {
                if !why.flaky
                    && let Some(m) = &self.misses
                {
                    m.miss(how.key, &what);
                }
                step(What::None, Some(why.text).filter(|t| !t.is_empty()), ms);
                None
            }
        }
    }
}

// ---- the web's pages

fn lines_on(base: &Lyrics, pairs: &[PageLine], kind: &str) -> Option<Lyrics> {
    // (a yure.me page is the song's lines alone between its head and foot; between a blog's lines other text may sit)
    let keep = if kind == YURE {
        Keep::Between
    } else {
        Keep::BetweenLyric
    };
    if pairs.len() < 3 {
        return None;
    }
    on_lyrics(base, pairs, label(kind), keep)
}

/// The first of [pages] that fits.
fn first_fit(
    pages: impl Iterator<Item = (String, Option<String>)>,
    q: &SongQuery,
    titles: &[String],
    base: Option<&Lyrics>,
    want_ko: bool,
    kind: &str,
) -> Filled {
    for (url, html) in pages {
        let Some(html) = html else { continue };
        let pairs = page_pairs(&html);
        let r = match base {
            Some(b) => lines_on(b, &pairs, kind),
            None => is_of(&html, &pairs, q, titles).then(|| plain(&pairs, label(kind), want_ko)),
        };
        if let Some(r) = r {
            return Ok(at(&url, r));
        }
    }
    Err(Why::none(""))
}

/// Blogs and lyric pages a web search finds, in the search's own rank order (user 12-02): the Tistory posts ([TISTORY]) or
/// the others ([OTHERS]) alone.
pub struct WebFill {
    pub http: Arc<dyn Http>,
    pub found: Arc<Once>,
    pub which: &'static str,
}

impl FillSource for WebFill {
    fn id(&self) -> String {
        self.which.into()
    }

    /// The first search's pages, then (a romaji artist) those found with the name in Hangul.
    fn fill(&self, q: &SongQuery, base: Option<&Lyrics>, want_ko: bool) -> Filled {
        let (found, query, which) = (self.found.clone(), q.clone(), self.which);
        let mut seen: Vec<String> = Vec::new();
        let urls = artist_names(q).into_iter().flat_map(move |artist| {
            let mut own: Vec<String> = Vec::new();
            for l in found.links(&artist, &query).unwrap_or_default() {
                if let Some(u) = page_url(&l.url)
                    && kind_id(&u) == which
                    && !own.contains(&u)
                {
                    own.push(u);
                }
            }
            own.truncate(5);
            own.retain(|u| !seen.contains(u));
            seen.extend(own.iter().cloned());
            own
        });
        let pages = Pages::new(self.http.clone(), urls);
        first_fit(pages, q, &[q.clean()], base, want_ko, self.which)
    }
}

/// yure.me (user 12-07, "출처 우선에 yure.me도 추가") alone: a site of Japanese and English songs with the original, the
/// pronunciation and the Korean line of each lyric line. Its pages come from the song's web search; only a foreign song
/// with no Korean lines yet asks the search once more, for "site:yure.me".
pub struct YureFill {
    pub http: Arc<dyn Http>,
    pub found: Arc<Once>,
}

impl FillSource for YureFill {
    fn id(&self) -> String {
        YURE.into()
    }

    fn fill(&self, q: &SongQuery, base: Option<&Lyrics>, want_ko: bool) -> Filled {
        let mut urls = yure_pages(self.found.links(q.primary(), q).unwrap_or_default());
        if urls.is_empty() {
            urls = self.found.yure(q, base);
        }
        let mut seen: Vec<String> = Vec::new();
        urls.retain(|u| {
            let new = !seen.contains(u);
            seen.push(u.clone());
            new
        });
        let titles: Vec<String> = std::iter::once(q.clean()).chain(q.alt.clone()).collect();
        let pages = Pages::new(self.http.clone(), urls.into_iter());
        first_fit(pages, q, &titles, base, want_ko, YURE)
    }
}

/// The web's pages as one turn (b84, user 12-12 "가사 출처우선도 재조정"): the song's web search's top pages of the kinds switched
/// on ([WebTop::kinds]), at most [PAGES] read, and (3.0.1) Namuwiki's article in the same turn when [NAMU] is among them.
///
/// One search (3.0.1 P2): its namu.wiki links go to Namuwiki, the rest are the pages; Namuwiki's own article names are asked
/// while it runs (P7). For Korean lines on lyrics every answer is laid on them and the one covering the most lines
/// ([share]) is taken; one that covers [CLEAN] ends the reading; of answers within [TIE] of the best the first in
/// [place] (yure.me and Namuwiki, Tistory, Naver blogs, the others), then the higher in the search. With no lyrics yet, only
/// a page that is plainly this song's lyrics ([plain_fits], P6), by the same order. A Japanese or English song with no
/// yure.me page among them asks for one ("site:yure.me") as before.
#[derive(Clone)]
pub struct WebTop {
    pub http: Arc<dyn Http>,
    pub found: Arc<Once>,
    pub kinds: Vec<String>,
    pub namu: Option<Arc<NamuFill>>,
}

const PAGES: usize = 6;
const CLEAN: f32 = 0.95;
const TIE: f32 = 0.05;
/// How long the turn waits for Namuwiki once the pages are read.
const NAMU_WAIT: Duration = Duration::from_secs(15);

/// The search, once: the pages of the kinds switched on and the namu.wiki links, in its order.
#[derive(Clone, Default)]
struct Searched {
    pages: Vec<String>,
    namu: Vec<String>,
    no_answer: bool,
}

/// One answer: its lyrics, how much it covers, its place among the kinds and in the search.
struct Cand {
    r: Lyrics,
    share: f32,
    rank: i32,
    at: usize,
}

impl WebTop {
    /// This source with only [kinds] (Settings > Lyrics' switched-on ones).
    pub fn only(&self, kinds: Vec<String>) -> WebTop {
        WebTop { kinds, ..self.clone() }
    }

    fn asks_namu(&self) -> bool {
        self.namu.is_some() && self.kinds.iter().any(|k| k == NAMU)
    }

    fn reads_pages(&self) -> bool {
        self.kinds.iter().any(|k| KINDS.contains(&&**k))
    }

    fn search(&self, q: &SongQuery) -> Searched {
        let mut s = Searched::default();
        for artist in artist_names(q) {
            let Some(links) = self.found.links(&artist, q) else {
                s.no_answer = true;
                continue;
            };
            for l in links {
                if doc_of(&l.url).is_some() {
                    if !s.namu.contains(&l.url) {
                        s.namu.push(l.url);
                    }
                    continue;
                }
                let Some(u) = page_url(&l.url) else { continue };
                let on = self.kinds.iter().any(|k| k == kind_id(&u));
                if on && !s.pages.contains(&u) && s.pages.len() < PAGES {
                    s.pages.push(u);
                }
            }
        }
        s.no_answer &= s.pages.is_empty() && s.namu.is_empty();
        s
    }

    /// The search's pages, then (a foreign song without yure.me among them) yure.me's own search.
    fn urls<'a>(
        &'a self,
        q: &'a SongQuery,
        base: Option<&'a Lyrics>,
        s: &'a Searched,
    ) -> impl Iterator<Item = String> + 'a {
        let on = self.kinds.iter().any(|k| k == YURE) && s.pages.iter().all(|u| kind_id(u) != YURE);
        let more = std::iter::once_with(move || {
            let mut l = if on { self.found.yure(q, base) } else { Vec::new() };
            l.dedup();
            l.retain(|u| !s.pages.contains(u));
            l
        });
        s.pages.iter().cloned().chain(more.flatten())
    }
}

/// The answer covering the most; of those within [TIE] of it, the first by its kind, then by the search's order.
fn pick(l: Vec<Cand>) -> Option<Lyrics> {
    let top = l.iter().map(|c| c.share).max_by(f32::total_cmp)?;
    let near = l.into_iter().filter(|c| c.share >= top - TIE);
    near.min_by_key(|c| (c.rank, c.at)).map(|c| c.r)
}

impl FillSource for WebTop {
    fn id(&self) -> String {
        OTHERS.into()
    }

    fn fill(&self, q: &SongQuery, base: Option<&Lyrics>, want_ko: bool) -> Filled {
        let namu = self.namu.clone().filter(|_| self.asks_namu());
        if !self.reads_pages() {
            return match namu {
                Some(n) => n.fill(q, base, want_ko),
                None => Err(Why::none("")),
            };
        }
        let search = {
            let (me, q) = (self.clone(), q.clone());
            Later::start(move || me.search(&q))
        };
        // (P7) Namuwiki's article names asked while the search runs; the search's namu.wiki links after them
        let namu = namu.map(|n| {
            let (q, base, search) = (q.clone(), base.cloned(), search.clone());
            Later::start(move || n.fill_with(&q, base.as_ref(), want_ko, Some(&|| search.wait().map(|s| s.namu))))
        });
        let s = search.wait().unwrap_or(Searched {
            no_answer: true,
            ..Searched::default()
        });
        let mut cands = Vec::new();
        let (mut asked, mut read) = (0, 0);
        for (at_place, (url, html)) in Pages::new(self.http.clone(), self.urls(q, base, &s)).enumerate() {
            asked += 1;
            let Some(html) = html else { continue };
            read += 1;
            let pairs = page_pairs(&html);
            let (kind, rank) = (kind_id(&url), place(Some(&url)));
            let r = match base {
                Some(b) => lines_on(b, &pairs, kind),
                None => {
                    let titles: Vec<String> = std::iter::once(q.clean()).chain(q.alt.clone()).collect();
                    plain_fits(&html, &pairs, q.primary(), &titles).then(|| plain(&pairs, label(kind), want_ko))
                }
            };
            let Some(r) = r.map(|r| at(&url, r)) else { continue };
            let share = if base.is_some() { share(&r) } else { 1.0 };
            // nearly every line: the reading ends; Namuwiki, asked at the same time and first on a tie (user card 12-19), is
            // still waited for unless this page is as early in the order
            let clean = base.is_some() && share >= CLEAN;
            if clean && (namu.is_none() || rank == 0) {
                return Ok(r);
            }
            cands.push(Cand {
                r,
                share,
                rank,
                at: at_place,
            });
            if clean {
                break;
            }
        }
        let namu = namu.map(|n| {
            let late = || Err(Why::failed("Namuwiki: no answer in time"));
            n.wait_for(NAMU_WAIT).flatten().unwrap_or_else(late)
        });
        let namu_why = match namu {
            Some(Ok(r)) => {
                let share = if base.is_some() { share(&r) } else { 1.0 };
                cands.push(Cand {
                    r,
                    share,
                    rank: 0,
                    at: usize::MAX,
                });
                None
            }
            Some(Err(why)) => Some(why),
            None => None,
        };
        pick(cands).ok_or_else(|| {
            let namu = namu_why
                .as_ref()
                .map(|w| format!("; Namuwiki: {}", w.text))
                .unwrap_or_default();
            if s.no_answer {
                Why::failed(&format!("search: no answer{namu}"))
            } else if namu_why.is_some_and(|w| w.flaky) {
                Why::failed(&format!("{read} pages read, none fit{namu}"))
            } else if asked > 0 && read == 0 {
                Why::failed(&format!("{asked} pages: no answer{namu}"))
            } else if asked == 0 {
                Why::none(&format!("search: no page of these kinds{namu}"))
            } else {
                Why::none(&format!("{read} pages read, none fit{namu}"))
            }
        })
    }
}

// ---- Namuwiki

/// The app's lookup of a title in the song's own script ([super::titles]).
pub type OwnTitle = Arc<dyn Fn(&SongQuery) -> Option<String> + Send + Sync>;

/// Namuwiki's article (old resolveWithNamuPriority, as a fill source).
pub struct NamuFill {
    pub namu: Arc<Namuwiki>,
    pub own_title: Option<OwnTitle>,
}

impl NamuFill {
    /// [searched]: the namu.wiki links the song's web search found, asked when needed.
    pub fn fill_with(
        &self,
        q: &SongQuery,
        base: Option<&Lyrics>,
        want_ko: bool,
        searched: Option<&dyn Fn() -> Option<Vec<String>>>,
    ) -> Filled {
        // (3.0.1 N1, back shot: lyrics say by their text whether an article is this song's; its artist's name, written another
        // way there, is not looked for. N7: plain lyrics too, by a quarter of their lines)
        let mut laid: Option<Lyrics> = None;
        let mut accept = |a: &Article| {
            laid = base.and_then(|b| article_on(b, a, want_ko));
            laid.is_some()
        };
        let own = || self.own_title.as_ref().and_then(|f| f(q));
        let mut how = Find {
            own_title: Some(&own),
            accept: if base.is_some_and(|b| !b.lines.is_empty()) {
                Some(&mut accept)
            } else {
                None
            },
            searched,
        };
        let mut log = Log::default();
        let Some(a) = self.namu.find(q, &mut how, &mut log) else {
            // (the last step that says something: "no such article" for each name says less than one article that did not fit)
            let said = log.text.lines().filter(|l| !l.trim_end().ends_with("HTTP 404"));
            let why = said.map(trim).rfind(|l| !l.is_empty()).unwrap_or(match &*log.text {
                "" => "no article",
                _ => "no article of these names",
            });
            return Err(if log.flaky { Why::failed(why) } else { Why::none(why) });
        };
        if let Some(r) = laid {
            return Ok(at(&a.url, r));
        }
        let (pairs, lines) = (&a.lines.pairs, &a.lines.plain);
        if pairs.len() >= 3 {
            return match base {
                Some(_) => Err(Why::none("article lines did not fit")),
                None => Ok(at(&a.url, plain(pairs, "Namuwiki", want_ko))),
            };
        }
        // plain lines (a Korean song): lyrics only when nobody had any
        if base.is_none() && lines.len() >= 4 {
            let r = Lyrics {
                lines: lines.iter().map(|l| Line::new(-1, 0, l.clone())).collect(),
                source: "Namuwiki".into(),
                ..Lyrics::default()
            };
            return Ok(at(&a.url, r));
        }
        Err(Why::none(&format!("no translated lines ({} plain lines)", lines.len())))
    }
}

impl FillSource for NamuFill {
    fn id(&self) -> String {
        NAMU.into()
    }

    fn fill(&self, q: &SongQuery, base: Option<&Lyrics>, want_ko: bool) -> Filled {
        self.fill_with(q, base, want_ko, None)
    }
}

/// An article's lines on [base]: synced lyrics laid on, else matched line by line on a quarter of them ([enough]); of several
/// foldouts (TV ver. / Full ver., 3.0.1 N5) the one that covers the most lines. None: another song or version.
fn article_on(base: &Lyrics, a: &Article, want_ko: bool) -> Option<Lyrics> {
    let one = |pairs: &Vec<PageLine>| {
        if !base.synced {
            return enough(base, pairs);
        }
        lay(base, pairs, want_ko, Keep::All).lyrics.or_else(|| {
            let need = (base.lines.len().min(pairs.len()) / 4).max(2);
            let (r, n) = apply(base.clone(), pairs);
            (n >= need).then_some(r)
        })
    };
    let mut best: Option<(f32, Lyrics)> = None;
    for r in a.lines.options.iter().filter(|p| p.len() >= 3).filter_map(one) {
        let sh = share(&r);
        if best.as_ref().is_none_or(|(b, _)| sh > *b) {
            best = Some((sh, r));
        }
    }
    best.map(|(_, r)| Lyrics {
        source: joined("Namuwiki", &base.source),
        ..r
    })
}

// ---- YouTube and Genius

/// YouTube as a fill source (after the web and Namuwiki, before Genius).
pub struct YouTubeFill(pub Arc<YouTube>);

impl FillSource for YouTubeFill {
    fn id(&self) -> String {
        "youtube".into()
    }

    fn fill(&self, q: &SongQuery, base: Option<&Lyrics>, want_ko: bool) -> Filled {
        // (3.0.1: a video whose captions could not be read this time is not "nothing there": one such among them and the song
        // is asked again at the next lookup)
        let mut why: Option<Why> = None;
        for v in self.0.videos(q)?.iter().take(2) {
            match self.0.captions(v, base, want_ko) {
                // (old LyricsYouTube: a video of another length gives its timing loosely)
                Ok(r) if base.is_none() => {
                    let loose = other_length(q.duration_ms, r.src_duration_ms);
                    return Ok(Lyrics { loose, ..r });
                }
                Ok(r) => return Ok(r),
                Err(w) => why = why.filter(|first| first.flaky).or(Some(w)),
            }
        }
        Err(why.unwrap_or(Why::none("")))
    }
}

/// Genius as the last fill source: its Korean translation put on lyrics by their text, or its plain lyrics when nobody had
/// any.
pub struct GeniusFill(pub Arc<Genius>);

impl FillSource for GeniusFill {
    fn id(&self) -> String {
        "genius".into()
    }

    /// (a page or a search that did not answer is not "nothing there")
    fn fill(&self, q: &SongQuery, base: Option<&Lyrics>, want_ko: bool) -> Filled {
        let heard = Heard::over(&self.0.0);
        let r = GeniusFill::read(&Genius(heard.clone()), q, base, want_ko);
        r.map_err(|why| {
            if heard.reach().silent {
                Why::failed("no answer")
            } else {
                why
            }
        })
    }
}

impl GeniusFill {
    fn read(g: &Genius, q: &SongQuery, base: Option<&Lyrics>, want_ko: bool) -> Filled {
        let nothing = || Why::none("");
        if let Some(base) = base {
            for s in g.candidates(q, base).iter().take(2) {
                let Some(ko) = g.korean_translation_url(s.id) else {
                    continue;
                };
                let pairs = pair(&g.lines(&s.url), &g.lines(&ko));
                if pairs.len() < 3 {
                    continue;
                }
                if let Some(r) = enough(base, &pairs) {
                    return Ok(Lyrics {
                        source: joined("Genius", &base.source),
                        ..r
                    });
                }
            }
            return Err(nothing());
        }
        let (artist, clean) = (q.primary(), q.clean());
        let own = g.search(&format!("{artist} {clean}")).into_iter().find(|s| {
            !s.translation
                && !s.instrumental
                && !version_mismatch(&q.title, &s.title)
                && !unrelated(artist, &clean, &s.title, &s.artists, false)
        });
        let s = own.ok_or_else(nothing)?;
        let orig = g.lines(&s.url);
        let lines: Vec<&String> = orig.iter().filter(|l| !is_section(l)).collect();
        if lines.len() < 4 {
            return Err(nothing());
        }
        let foreign = want_ko && !lines.iter().any(|l| has_hangul(l));
        let ko = foreign.then(|| g.korean_translation_url(s.id)).flatten();
        // the pairs follow the original's lines in order (lines without a Korean line are not in them)
        let mut pairs = ko
            .map(|u| pair(&orig, &g.lines(&u)))
            .unwrap_or_default()
            .into_iter()
            .peekable();
        let line = |l: &String| Line {
            trans: pairs.next_if(|p| p.orig == *l).and_then(|p| p.ko),
            ..Line::new(-1, 0, l.clone())
        };
        Ok(Lyrics {
            lines: lines.into_iter().map(line).collect(),
            source: "Genius".into(),
            ..Lyrics::default()
        })
    }
}
