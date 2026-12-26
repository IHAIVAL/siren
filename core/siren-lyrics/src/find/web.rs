//! Web search (ported from the old app's LyricsWeb, user 12-01/12-02): blog searches (Naver, Daum, then DuckDuckGo and
//! Bing), result links in the engines' own rank order; and the pages found read in turn ([Pages]) and laid on lyrics.

use super::{Http, Later, Recent, SongQuery, enc, hold, joined};
use crate::Lyrics;
use crate::namuwiki::{artist_aliases, artist_reading};
use crate::page::PageLine;
use crate::pairs::{Keep, enough, lay};
use crate::song::norm;
use crate::web::{PageKind, SearchEngine, WebLink, kind, links, page_url};
use crate::{Line, korean::needs_korean};
use siren_text::{has_hangul, len};
use std::collections::VecDeque;
use std::sync::{Arc, Mutex};

const NAVER_BLOG: &str = "https://search.naver.com/search.naver?ssc=tab.blog.all&query=";
const DAUM_BLOG: &str = "https://search.daum.net/search?w=fusion&col=blog&q=";
/// Naver's web search (it keeps "site:", 2026-12-02: "site:namu.wiki いばら Ado" lists the article).
const NAVER_WEB: &str = "https://search.naver.com/search.naver?ssc=tab.web.all&query=";
const DDG: &str = "https://html.duckduckgo.com/html/?q=";
const BING: &str = "https://www.bing.com/search?setlang=ko&q=";
/// Naver's and DuckDuckGo's search pages answer a browser; Siren's own User-Agent gets a bot page from some. Daum and Bing
/// are asked as Siren: to a phone browser they send a phone page without the result links (0.9.53 on the phone: HTTP 200, 0
/// links), as Siren the full page.
const BROWSER_UA: &str = "Mozilla/5.0 (Linux; Android 14; SM-F956N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36";
/// Naver's blog search as a desktop browser (3.0.1 P4): a phone is sent to m.search.naver.com, whose page was not seen to
/// carry the posts' `data-url`; the desktop page does (6 posts for back shot).
const DESKTOP_UA: &str =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36";

/// The app's own Google search in a hidden page: its links, or None for no answer.
pub type Google = Arc<dyn Fn(&str) -> Option<Vec<String>> + Send + Sync>;

/// [google]: None where the app has no such search.
pub struct WebSearch {
    pub http: Arc<dyn Http>,
    pub google: Option<Google>,
}

impl WebSearch {
    fn get(&self, url: &str, agent: Option<&str>) -> Option<String> {
        let ua = agent.map(|a| [("User-Agent", a)]);
        self.http.get(url, ua.as_ref().map_or(&[], |u| &u[..]), 7000)
    }

    fn links(engine: SearchEngine, page: Option<&str>) -> Vec<WebLink> {
        page.map(|p| links(engine, p)).unwrap_or_default()
    }

    fn google(&self, q: &str, log: &mut String) -> Option<Vec<WebLink>> {
        let g = self.google.as_ref()?(q);
        let Some(l) = g.as_ref().filter(|l| !l.is_empty()) else {
            *log += if g.is_none() {
                "search: Google no answer\n"
            } else {
                "search: Google no result\n"
            };
            return None;
        };
        let link = |url: &String| WebLink {
            url: url.clone(),
            title: String::new(),
        };
        Some(distinct(l.iter().map(link).collect()))
    }

    /// Blog posts for [q] (user 2026-12-02: a Tistory post Google listed first was not found): Naver's blog search, then
    /// Daum's (both list Naver blogs and Tistory, the two hosts most Korean lyric posts are on), then [WebSearch::search].
    /// None when none answered.
    pub fn blogs(&self, q: &str, log: &mut String) -> Option<Vec<WebLink>> {
        // (3.0.1 P3: Google's answer was the whole list even with no page to read in it (videos, music shops): with fewer
        // than 3 pages Naver's or Daum's posts come after it)
        let g = self.google(q, log);
        if let Some(g) = &g
            && g.iter().filter(|l| page_url(&l.url).is_some()).count() >= 3
        {
            return Some(g.clone());
        }
        let after_google = |l: Vec<WebLink>| match &g {
            Some(g) => distinct(g.iter().cloned().chain(l).collect()),
            None => l,
        };
        let naver = self.get(&format!("{NAVER_BLOG}{}", enc(q)), Some(DESKTOP_UA));
        let l = Self::links(SearchEngine::NaverBlog, naver.as_deref());
        if !l.is_empty() {
            return Some(after_google(l));
        }
        let daum = self.get(&format!("{DAUM_BLOG}{}", enc(q)), None);
        let l = Self::links(SearchEngine::DaumBlog, daum.as_deref());
        if !l.is_empty() {
            return Some(after_google(l));
        }
        let said = |page: &Option<String>| if page.is_none() { "no answer" } else { "no post" };
        *log += &format!("search: Naver {}, Daum {}\n", said(&naver), said(&daum));
        g.or_else(|| self.search(q, log))
            .or_else(|| (naver.is_some() || daum.is_some()).then(Vec::new))
    }

    /// Web pages for [q] (the Namuwiki article search): Google, Naver's web search, then [WebSearch::search]. None when
    /// none answered.
    pub fn pages(&self, q: &str, log: &mut String) -> Option<Vec<WebLink>> {
        if let Some(g) = self.google(q, log) {
            return Some(g);
        }
        let naver = self.get(&format!("{NAVER_WEB}{}", enc(q)), Some(BROWSER_UA));
        let l = Self::links(SearchEngine::NaverWeb, naver.as_deref());
        if !l.is_empty() {
            return Some(l);
        }
        self.search(q, log).or_else(|| naver.is_some().then(Vec::new))
    }

    /// DuckDuckGo's results, else Bing's.
    pub fn search(&self, q: &str, log: &mut String) -> Option<Vec<WebLink>> {
        let ddg = self.get(&format!("{DDG}{}", enc(q)), Some(BROWSER_UA));
        let l = Self::links(SearchEngine::DuckDuckGo, ddg.as_deref());
        if !l.is_empty() {
            return Some(l);
        }
        let bing = self.get(&format!("{BING}{}", enc(q)), None);
        let l = Self::links(SearchEngine::Bing, bing.as_deref());
        if !l.is_empty() {
            return Some(l);
        }
        if ddg.is_none() && bing.is_none() {
            *log += "search: no answer\n";
            return None;
        }
        Some(Vec::new())
    }
}

fn distinct(l: Vec<WebLink>) -> Vec<WebLink> {
    let mut out: Vec<WebLink> = Vec::new();
    for w in l {
        if out.iter().all(|o| o.url != w.url) {
            out.push(w);
        }
    }
    out
}

/// One song's web search, asked once for all who read its pages: the last few queries' links are kept.
pub struct Once {
    pub web: Arc<WebSearch>,
    kept: Mutex<Recent<Vec<WebLink>>>,
}

impl Once {
    pub fn new(web: Arc<WebSearch>) -> Once {
        let kept = Mutex::new(Recent::new(8));
        Once { web, kept }
    }

    /// The song's pages with its Korean lines: "artist title 가사 번역".
    pub fn links(&self, artist: &str, q: &SongQuery) -> Option<Vec<WebLink>> {
        let words = format!("{artist} {} 가사 번역", q.searched());
        if let Some(l) = hold(&self.kept).get(&words) {
            return Some(l.clone());
        }
        // (no answer is not kept: the next lookup of the song searches again)
        let l = self.web.blogs(&words, &mut String::new())?;
        hold(&self.kept).put(&words, l.clone());
        Some(l)
    }

    /// yure.me's own pages of the song, for a Japanese or English one still without its Korean lines: one search of the site.
    pub(super) fn yure(&self, q: &SongQuery, base: Option<&Lyrics>) -> Vec<String> {
        let foreign = match base {
            Some(b) => needs_korean(b) && !has_trans(b),
            None => !has_hangul(&format!("{}{}", q.title, q.artist)),
        };
        if !foreign {
            return Vec::new();
        }
        let words = format!("site:yure.me {} {}", q.primary(), q.searched());
        yure_pages(self.web.pages(&words, &mut String::new()).unwrap_or_default())
    }
}

/// The first two pages of yure.me among [l].
pub(super) fn yure_pages(l: Vec<WebLink>) -> Vec<String> {
    l.iter()
        .filter(|l| kind(&l.url) == PageKind::Yure)
        .filter_map(|l| page_url(&l.url))
        .take(2)
        .collect()
}

pub(super) fn has_trans(l: &Lyrics) -> bool {
    l.lines.iter().any(|l| l.trans.as_ref().is_some_and(|t| !t.is_empty()))
}

/// The artist's name as it is, and a romaji one as Korean pages write it (user 12-02, 星街すいせい).
pub(super) fn artist_names(q: &SongQuery) -> Vec<String> {
    let a = q.primary();
    std::iter::once(a.to_string()).chain(artist_reading(a)).collect()
}

/// How many pages are fetched together (2.0.0 b68 Q4, "가사 매칭속도도 좀": one after another, up to 7 s each, before).
const AT_ONCE: usize = 3;
const PAGE_MS: u32 = 4000;

/// Pages in their rank order, [AT_ONCE] fetched together: each address with its page, None for no answer. The next address
/// is made only when there is room for it, so whoever takes the first page that fits asked for at most [AT_ONCE] − 1 more.
pub struct Pages<I> {
    http: Arc<dyn Http>,
    urls: I,
    asked: VecDeque<(String, Later<Option<String>>)>,
}

impl<I: Iterator<Item = String>> Pages<I> {
    pub fn new(http: Arc<dyn Http>, urls: I) -> Pages<I> {
        let mut p = Pages {
            http,
            urls,
            asked: VecDeque::new(),
        };
        p.more();
        p
    }

    fn more(&mut self) {
        while self.asked.len() < AT_ONCE
            && let Some(url) = self.urls.next()
        {
            let (http, u) = (self.http.clone(), url.clone());
            self.asked
                .push_back((url, Later::start(move || http.get(&u, &[], PAGE_MS))));
        }
    }
}

impl<I: Iterator<Item = String>> Iterator for Pages<I> {
    type Item = (String, Option<String>);

    fn next(&mut self) -> Option<Self::Item> {
        let (url, page) = self.asked.pop_front()?;
        let page = page.wait().flatten();
        self.more();
        Some((url, page))
    }
}

/// A page's lines on lyrics: laid on synced ones (word-synced keep their lines, line-synced take the page's, the page's
/// other text left out), else matched line by line.
pub fn on_lyrics(base: &Lyrics, pairs: &[PageLine], source: &str, keep: Keep) -> Option<Lyrics> {
    let laid = if base.synced {
        lay(base, pairs, true, keep).lyrics
    } else {
        None
    };
    let r = laid.filter(has_trans).or_else(|| enough(base, pairs))?;
    Some(Lyrics {
        source: joined(source, &base.source),
        ..r
    })
}

/// Lyrics from a page alone (no synced lyrics anywhere): its lines unsynced, with their Korean lines when [want_ko].
pub(super) fn plain(pairs: &[PageLine], source: &str, want_ko: bool) -> Lyrics {
    let line = |p: &PageLine| Line {
        trans: p.ko.clone().filter(|_| want_ko),
        pron: p.pron.clone(),
        ..Line::new(-1, 0, p.orig.clone())
    };
    Lyrics {
        lines: pairs.iter().map(line).collect(),
        source: source.to_string(),
        ..Lyrics::default()
    }
}

/// A page names the song (one of [titles]) and its artist, and has lines enough to be its lyrics.
pub(super) fn is_of(html: &str, pairs: &[PageLine], q: &SongQuery, titles: &[String]) -> bool {
    if pairs.len() < 6 {
        return false;
    }
    let page = norm(html);
    let on = |name: &str| {
        let n = norm(name);
        len(&n) >= 2 && page.contains(&n)
    };
    titles.iter().any(|t| on(t)) && artist_aliases(q.primary()).iter().any(|a| on(a))
}

#[cfg(test)]
mod tests {
    use super::super::WebAnswer;
    use super::*;
    use std::time::{Duration, Instant};

    struct Slow;

    impl Http for Slow {
        fn answer(&self, url: &str, _headers: &[(&str, &str)], timeout_ms: u32) -> Option<WebAnswer> {
            assert_eq!(timeout_ms, 4000);
            std::thread::sleep(Duration::from_millis(300));
            let body = Some(format!("body of {url}"));
            Some(WebAnswer { code: 200, body })
        }
    }

    /// 2.0.0 b68 Q4.
    #[test]
    fn pages_are_fetched_three_at_a_time_and_read_in_order() {
        let urls: Vec<String> = (1..=5).map(|i| format!("https://example.tistory.com/{i}")).collect();
        let start = Instant::now();
        let got: Vec<_> = Pages::new(Arc::new(Slow), urls.iter().cloned()).take(3).collect();
        let took = start.elapsed();
        assert_eq!(
            got.iter().map(|(u, _)| u.clone()).collect::<Vec<_>>(),
            urls[..3],
            "in their rank order"
        );
        assert_eq!(got[2].1.as_deref(), Some(&*format!("body of {}", urls[2])));
        assert!(
            took < Duration::from_millis(800),
            "three pages in about one page's time: {took:?}"
        );
    }
}
