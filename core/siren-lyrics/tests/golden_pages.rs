//! Lyrics on web pages are read as their Kotlin read them (golden/lyrics; the pages are made up).

use siren_golden::{Value, check, json, list, long, text, without_empty};
use siren_lyrics::page::PageLine;
use siren_lyrics::web::{PageKind, SearchEngine};
use siren_lyrics::youtube::{CaptionCue, CaptionTrack};
use siren_lyrics::{Line, Lyrics, genius, html, namuwiki, web, youtube};

fn opt(v: &Value, name: &str) -> Option<String> {
    v[name].as_str().map(String::from)
}

fn texts(v: &Value, name: &str) -> Vec<String> {
    list(v, name, |t| t.as_str().unwrap_or_default().into())
}

fn pairs(p: &[PageLine]) -> Value {
    p.iter()
        .map(|p| without_empty(json!({"orig": p.orig, "ko": p.ko, "pron": p.pron})))
        .collect()
}

fn lyrics(v: &Value) -> Option<Lyrics> {
    let v = v.get("lyrics").filter(|l| !l.is_null())?;
    let line = |l: &Value| Line::new(long(l, "startMs"), long(l, "endMs"), text(l, "text"));
    Some(Lyrics {
        lines: list(v, "lines", line),
        synced: v["synced"].as_bool().unwrap_or_default(),
        source: text(v, "source"),
        loose: v["loose"].as_bool().unwrap_or_default(),
        ..Lyrics::default()
    })
}

fn cue(v: &Value) -> CaptionCue {
    CaptionCue {
        start_ms: long(v, "startMs"),
        dur_ms: long(v, "durMs"),
        text: text(v, "text"),
    }
}

fn cues(c: &[CaptionCue]) -> Value {
    c.iter()
        .map(|c| without_empty(json!({"startMs": c.start_ms, "durMs": c.dur_ms, "text": c.text})))
        .collect()
}

fn tracks(html: &str) -> Vec<CaptionTrack> {
    youtube::listed_on_page(html).map(|l| l.0).unwrap_or_default()
}

// ---- any page

#[test]
fn pages_as_text() {
    check("lyrics/html", |c| {
        let h = text(c, "html");
        json!({"decoded": html::decode(&h), "lines": html::lines(&h)})
    });
}

#[test]
fn search_links() {
    check("lyrics/search-links", |c| {
        let engine = match &*text(c, "engine") {
            "naver web" => SearchEngine::NaverWeb,
            "naver blog" => SearchEngine::NaverBlog,
            "daum blog" => SearchEngine::DaumBlog,
            "duckduckgo" => SearchEngine::DuckDuckGo,
            _ => SearchEngine::Bing,
        };
        let links = web::links(engine, &text(c, "html"));
        links
            .iter()
            .map(|l| without_empty(json!({"url": l.url, "title": l.title})))
            .collect()
    });
}

#[test]
fn page_url() {
    check("lyrics/page-url", |c| {
        let u = text(c, "url");
        let kind = match web::kind(&u) {
            PageKind::Yure => "yure",
            PageKind::Tistory => "tistory",
            PageKind::Other => "web",
        };
        json!({"fetch": web::page_url(&u), "kind": kind, "rank": web::place(Some(&u))})
    });
}

#[test]
fn web_page() {
    check("lyrics/web-page", |c| pairs(&web::page_pairs(&text(c, "html"))));
    check("lyrics/web-page-fits", |c| {
        let h = text(c, "html");
        let titles: Vec<String> = [opt(c, "title"), opt(c, "alt")].into_iter().flatten().collect();
        json!(web::plain_fits(&h, &web::page_pairs(&h), &text(c, "artist"), &titles))
    });
}

// ---- Namuwiki

#[test]
fn namuwiki_article() {
    check("lyrics/namu-page", |c| {
        let (h, t) = (text(c, "html"), text(c, "title"));
        let m = namuwiki::parse(&h, &t);
        json!({"pairs": pairs(&m.pairs), "plain": m.plain, "options": m.options.iter().map(|o| pairs(o)).collect::<Value>(),
            "challenge": namuwiki::is_challenge(&h), "part": namuwiki::has_part_named(&h, &t)})
    });
    check("lyrics/namu-article", |c| {
        let (h, a) = (text(c, "html"), text(c, "artist"));
        let song = |by| namuwiki::is_song_article(&h, &a, &text(c, "title"), &text(c, "clean"), by);
        json!({"song": song(true), "songByText": song(false), "names": namuwiki::names_artist(&h, &a)})
    });
}

#[test]
fn namuwiki_names() {
    check("lyrics/namu-names", |c| {
        let a = text(c, "artist");
        json!({"candidates": namuwiki::candidates(&a, &text(c, "title"), &text(c, "clean")),
            "aliases": namuwiki::artist_aliases(&a), "reading": namuwiki::artist_reading(&a)})
    });
    check("lyrics/namu-doc", |c| {
        let d = namuwiki::doc_of(&text(c, "url"));
        let d = d.as_deref();
        json!({"doc": d, "url": d.map(namuwiki::article_url), "fits": d.map(|d| namuwiki::doc_fits(d, &text(c, "title")))})
    });
}

// ---- Genius

#[test]
fn genius_answers() {
    check("lyrics/genius-search", |c| {
        let song = |h: &genius::GeniusSong| {
            without_empty(json!({"id": h.id, "title": h.title, "artists": h.artists, "url": h.url,
                "translation": h.translation, "instrumental": h.instrumental}))
        };
        genius::search(&text(c, "body")).iter().map(song).collect()
    });
    check("lyrics/genius-korean", |c| {
        json!(genius::korean_translation(&text(c, "body")))
    });
    check("lyrics/genius-page", |c| json!(genius::page_lines(&text(c, "html"))));
    check("lyrics/genius-pair", |c| {
        pairs(&genius::pair(&texts(c, "orig"), &texts(c, "korean")))
    });
}

// ---- YouTube's captions

#[test]
fn youtube_search() {
    check("lyrics/youtube-search", |c| {
        let all = youtube::search(&text(c, "html"));
        let video = |v: &youtube::YouTubeVideo| {
            without_empty(
                json!({"id": v.id, "title": v.title, "channel": v.channel, "lengthMs": v.length_ms, "verified": v.verified}),
            )
        };
        let alt = opt(c, "alt");
        let picked = youtube::pick(
            &all,
            &text(c, "artist"),
            &text(c, "title"),
            alt.as_deref(),
            long(c, "trackMs"),
        );
        json!({"videos": all.iter().map(video).collect::<Value>(), "picked": picked.iter().map(|v| &*v.id).collect::<Vec<_>>()})
    });
}

#[test]
fn youtube_tracks() {
    check("lyrics/youtube-tracks", |c| {
        let t = tracks(&text(c, "html"));
        let written = |t: &CaptionTrack| without_empty(json!({"lang": t.lang, "auto": t.auto, "url": t.url}));
        let original = youtube::original_track(&t, lyrics(c).as_ref());
        json!({"tracks": t.iter().map(written).collect::<Value>(), "original": original.map(|t| &*t.lang)})
    });
}

#[test]
fn youtube_cues() {
    check("lyrics/youtube-cues", |c| {
        let b = text(c, "body");
        json!({"json3": cues(&youtube::json3(&b)), "xml": cues(&youtube::xml(&b))})
    });
    check("lyrics/youtube-pair-cues", |c| {
        pairs(&youtube::pair_cues(&list(c, "orig", cue), &list(c, "korean", cue)))
    });
    check("lyrics/youtube-by-time", |c| {
        let line = |l: &Line| {
            without_empty(json!({"startMs": l.start_ms, "endMs": l.end_ms, "text": l.text, "trans": l.trans}))
        };
        let l = lyrics(c).and_then(|l| youtube::by_time(&l, &list(c, "korean", cue)));
        json!(l.map(
            |l| json!({"lines": l.lines.iter().map(line).collect::<Value>(), "synced": l.synced, "source": l.source})
        ))
    });
}

#[test]
fn youtube_address() {
    check("lyrics/youtube-address", |c| {
        let u = text(c, "url");
        json!({"id": youtube::video_id(&u), "json3": youtube::with_format(&u, "json3")})
    });
}
