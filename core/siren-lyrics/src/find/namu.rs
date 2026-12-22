//! Namuwiki song articles (ported from the old app): the article named after the song (or one a web search finds), its
//! lyrics foldout or "가사" section ([crate::namuwiki]). Asked under the app's own name; a bot check stops the lookup at once
//! (never bypassed).

use super::web::WebSearch;
use super::{Http, SongQuery};
use crate::namuwiki::{self as wiki, NamuArticle};
use crate::song::{clean_title, is_latin_only};
use siren_text::regex::Regex;
use siren_text::{END, is_blank, len, re, trim};
use std::sync::{Arc, LazyLock};

/// What an article gave, and its address (3.0.1: the source sheet names namu.wiki when the web's turn took it).
#[derive(Clone, Debug, PartialEq)]
pub struct Article {
    pub lines: NamuArticle,
    pub url: String,
}

/// [web]: None where only named articles are read.
pub struct Namuwiki {
    pub http: Arc<dyn Http>,
    pub web: Option<Arc<WebSearch>>,
}

/// What a lookup did, step by step, and whether an answer was missing (no answer, a server error, a bot check, a search
/// that did not answer): nothing found may not mean none there.
#[derive(Default)]
pub struct Log {
    pub text: String,
    pub flaky: bool,
}

impl Log {
    fn say(&mut self, doc: &str, what: &str) {
        self.text += &format!("{doc}: {what}\n");
    }
}

/// How the song's article is told from others.
#[derive(Default)]
pub struct Find<'a> {
    /// A Latin title nobody has looked up yet is looked up, and asked by that.
    pub own_title: Option<&'a dyn Fn() -> Option<String>>,
    /// The lyrics there are this song's by their text (3.0.1 N1, back shot: the page writes 音田 雅則 as "오토다 마사노리", so
    /// looking for the name as Spotify spells it threw the right article away). With it the article need not name the artist,
    /// and an article whose lyrics are not accepted is passed over for the next one. Without it the artist's name must be on
    /// the page (spaces and marks left out).
    pub accept: Option<&'a mut dyn FnMut(&Article) -> bool>,
    /// The namu.wiki links the song's own web search found (3.0.1 P2): Namuwiki's own search only without them.
    pub searched: Option<&'a dyn Fn() -> Option<Vec<String>>>,
}

impl Find<'_> {
    fn takes(&mut self, doc: &str, a: &Article, log: &mut Log) -> bool {
        let Some(accept) = &mut self.accept else { return true };
        let ok = accept(a);
        if !ok {
            log.say(doc, "lyrics did not fit");
        }
        ok
    }
}

/// Namuwiki asked for a bot check: the lookup ends.
struct Bot;

static BRACKETS: LazyLock<Regex> = LazyLock::new(|| re(&format!(r"\s*\([^)]*\)\s*{END}")));

fn told(lines: &NamuArticle) -> String {
    format!(
        "{} translated lines, {} plain lines",
        lines.pairs.len(),
        lines.plain.len()
    )
}

/// [doc]'s lyrics read from its page as it is at hand: fetched, or the page the user has open in Siren's own browser (b106,
/// user 12-13 "나무위키 가사 있는데 못불러옴"). [artist]: the page must name them. [title]: an article named otherwise is read
/// only at a part named after the song, never its one foldout.
pub fn read(html: &str, doc: &str, artist: Option<&str>, title: Option<&str>, log: &mut Log) -> Option<Article> {
    if wiki::is_challenge(html) {
        log.say(doc, "bot check");
        return None;
    }
    if artist.is_some_and(|a| !a.is_empty() && !wiki::names_artist(html, a)) {
        log.say(doc, "does not name the artist");
        return None;
    }
    if title.is_some_and(|t| !wiki::has_part_named(html, t)) {
        log.say(doc, "no part named after the song");
        return None;
    }
    let own = || clean_title(trim(&BRACKETS.replace_all(doc, "")));
    let lines = wiki::parse(html, &title.map_or_else(own, str::to_string));
    log.say(doc, &format!("{} chars, {}", len(html), told(&lines)));
    lines.has_lyrics().then(|| Article {
        lines,
        url: wiki::article_url(doc),
    })
}

impl Namuwiki {
    /// [doc]'s page, or None (logged).
    fn get(&self, doc: &str, timeout: u32, log: &mut Log) -> Option<String> {
        let a = self.http.answer(&wiki::article_url(doc), &[], timeout);
        let code = a.as_ref().map(|a| a.code);
        let body = a.and_then(|a| a.body).filter(|b| !b.is_empty());
        if body.is_none() {
            log.say(
                doc,
                &format!("HTTP {}", code.map_or("failed".into(), |c| c.to_string())),
            );
            // (not a plain "no such article")
            log.flaky |= code.is_none_or(|c| c == 403 || c == 429 || c >= 500);
        }
        body
    }

    /// One article by its name; with [artist] the article must name the artist (one a web search found).
    pub fn document(&self, doc: &str, artist: Option<&str>, title: Option<&str>, log: &mut Log) -> Option<Article> {
        let html = self.get(trim(doc), 7000, log)?;
        log.flaky |= wiki::is_challenge(&html);
        read(&html, doc, artist, title, log)
    }

    /// The song's article: by its own-script title first when it is known, then by the title; a Latin title nobody has
    /// looked up yet is looked up and asked by that; then the article a web search finds.
    pub fn find(&self, q: &SongQuery, how: &mut Find, log: &mut Log) -> Option<Article> {
        self.search(q, how, log).unwrap_or(None)
    }

    fn search(&self, q: &SongQuery, how: &mut Find, log: &mut Log) -> Result<Option<Article>, Bot> {
        if let Some(alt) = &q.alt
            && let Some(a) = self.by_name(&q.titled(alt.clone()), how, log)?
        {
            return Ok(Some(a));
        }
        if let Some(a) = self.by_name(q, how, log)? {
            return Ok(Some(a));
        }
        let clean = q.clean();
        if q.alt.is_none()
            && is_latin_only(&clean)
            && let Some(own) = how.own_title.and_then(|f| f())
            && let Some(a) = self.by_name(&q.titled(own), how, log)?
        {
            return Ok(Some(a));
        }
        // (user 12-01, "구글에 서치를 해서 나무위키를 후크 하면"): the article a web search finds
        // (3.0.1 N4: when the lyrics are judged by their text, also an article named otherwise (the album's, the singer's, an
        // anime's "…/음악") read at the part named after the song)
        let artist = q.primary();
        let others = how.accept.is_some();
        let links = how.searched.and_then(|f| f()).unwrap_or_default();
        let mut docs = wiki::pick_docs(links.iter().map(|l| &**l), artist, &clean, others);
        if docs.is_empty() {
            docs = self.docs(artist, &clean, others, log);
        }
        for doc in docs {
            let title = (!wiki::doc_fits(&doc, &clean)).then_some(&*clean);
            let named = (!others).then_some(artist);
            let Some(a) = self.document(&doc, named, title, log) else {
                continue;
            };
            if how.takes(&doc, &a, log) {
                return Ok(Some(a));
            }
        }
        Ok(None)
    }

    /// The articles named after the song ("title(artist)" and the like).
    fn by_name(&self, q: &SongQuery, how: &mut Find, log: &mut Log) -> Result<Option<Article>, Bot> {
        let (artist, title, clean) = (q.primary(), trim(&q.title), q.clean());
        for doc in wiki::candidates(artist, title, &clean).into_iter().take(4) {
            let Some(html) = self.get(&doc, 5500, log) else {
                continue;
            };
            if wiki::is_challenge(&html) {
                log.say(&doc, "bot check");
                log.flaky = true;
                return Err(Bot);
            }
            if !wiki::is_song_article(&html, artist, title, &clean, how.accept.is_none()) {
                log.say(&doc, "not this song's article");
                continue;
            }
            let lines = wiki::parse(&html, if clean.is_empty() { title } else { &clean });
            log.say(&doc, &told(&lines));
            if !lines.has_lyrics() {
                continue;
            }
            let url = wiki::article_url(&doc);
            let a = Article { lines, url };
            if how.takes(&doc, &a, log) {
                return Ok(Some(a));
            }
        }
        Ok(None)
    }

    /// Article names a web search finds for the song, named after it (search order), at most three; with [others] those
    /// named otherwise after them (3.0.1 N4), the artist's own article left out.
    fn docs(&self, artist: &str, title: &str, others: bool, log: &mut Log) -> Vec<String> {
        let Some(web) = self.web.as_ref().filter(|_| !is_blank(title)) else {
            return Vec::new();
        };
        match web.pages(&format!("site:namu.wiki {title} {artist}"), &mut log.text) {
            Some(l) => wiki::pick_docs(l.iter().map(|l| &*l.url), artist, title, others),
            None => {
                log.text += "search: no answer\n";
                log.flaky = true;
                Vec::new()
            }
        }
    }
}
