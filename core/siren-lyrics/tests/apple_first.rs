//! Apple's lyrics before every other source's while it stands first (user 12-24 "싱크가사 최우선이 애플이어야 하는데 자꾸
//! 리릭플러스부터 잡냐"): when its answer is surely this recording's, and what counts as no answer.

use siren_lyrics::Lyrics;
use siren_lyrics::find::apple::{AppleTtml, ttml_url};
use siren_lyrics::find::{Http, Provider, SongQuery, WebAnswer};
use std::sync::Arc;

const ISRC: &str = "JPP302200001";
const HIT: &str = "https://lrc.red/s/hit.ttml";

/// A web of made-up answers: [file] for the ISRC's file, [search] for the search, [hit] for the file it names. None: no
/// answer at all.
struct Net {
    file: Option<WebAnswer>,
    search: Option<WebAnswer>,
    hit: Option<WebAnswer>,
}

impl Http for Net {
    fn answer(&self, url: &str, _headers: &[(&str, &str)], _timeout_ms: u32) -> Option<WebAnswer> {
        match url {
            u if u == ttml_url(ISRC) => self.file.clone(),
            HIT => self.hit.clone(),
            _ => self.search.clone(),
        }
    }
}

fn ok(body: String) -> Option<WebAnswer> {
    Some(WebAnswer {
        code: 200,
        body: Some(body),
    })
}

fn code(code: i32) -> Option<WebAnswer> {
    Some(WebAnswer { code, body: None })
}

/// A file synced by line, [secs] long.
fn ttml(secs: u32) -> String {
    let line = |i: u32, t: &str| format!("<p begin=\"{}.000\" end=\"{}.000\">{t}</p>", i * 10, i * 10 + 8);
    let lines = line(1, "夜の空に") + &line(2, "星が降る") + &line(3, "この声が") + &line(4, "届くように");
    format!(
        "<tt xmlns=\"http://www.w3.org/ns/ttml\" xmlns:itunes=\"http://music.apple.com/lyric-ttml-internal\" itunes:timing=\"Line\" xml:lang=\"ja\"><body dur=\"{}:{:02}.000\"><div>{lines}</div></body></tt>",
        secs / 60,
        secs % 60
    )
}

fn found(artist: &str) -> String {
    format!(
        "{{\"results\":[{{\"track_name\":\"花占い\",\"artist_name\":\"{artist}\",\"duration\":207,\"timing_type\":\"line\",\"lyricsUrl\":\"{HIT}\"}}]}}"
    )
}

/// What Apple answers for a song of 207 s, whether it is surely the song's, and whether something did not answer.
fn ask(key: &str, isrc: bool, net: Net) -> (Option<Lyrics>, bool, bool) {
    let apple = AppleTtml::new(Arc::new(net), None, None, None, Arc::new(|| 0));
    let q = SongQuery {
        artist: "Vaundy".into(),
        title: "花占い".into(),
        duration_ms: 207_000,
        key: key.into(),
        isrc: isrc.then(|| ISRC.into()),
        ..SongQuery::default()
    };
    let l = apple.lookup(&q, false);
    let sure = l.as_ref().is_some_and(|l| apple.sure(&q, l));
    (l, sure, apple.no_answer(&q))
}

#[test]
fn the_isrcs_own_file_is_surely_this_recording() {
    let net = |secs| Net {
        file: ok(ttml(secs)),
        search: None,
        hit: None,
    };
    let (l, sure, silent) = ask("af:isrc", true, net(207));
    assert!(l.is_some_and(|l| l.synced && !l.word_synced()));
    assert_eq!((sure, silent), (true, false), "synced by line is enough");
    let (l, sure, _) = ask("af:long", true, net(290));
    assert!(l.is_some());
    assert!(!sure, "another cut's length: weighed against the others' answers");
}

#[test]
fn a_file_found_by_search_is_sure_only_under_the_songs_own_artist() {
    let net = |artist: &str| Net {
        file: None,
        search: ok(found(artist)),
        hit: ok(ttml(207)),
    };
    let (l, sure, silent) = ask("af:own", false, net("Vaundy"));
    assert_eq!((l.is_some(), sure, silent), (true, true, false));
    // (花占い's search by title once found only a cover: same title, same length)
    let (l, sure, silent) = ask("af:cover", false, net("Some Cover Band"));
    assert_eq!((l.is_some(), sure, silent), (true, false, false));
}

#[test]
fn not_there_is_an_answer_an_error_or_silence_is_not() {
    let nothing = || ok("{\"results\":[]}".into());
    let net = |file, search| Net {
        file,
        search,
        hit: None,
    };
    let (l, _, silent) = ask("af:404", true, net(code(404), nothing()));
    assert_eq!((l, silent), (None, false), "it said it has none");
    for (key, file, search) in [
        ("af:down", None, None),
        ("af:503", code(503), nothing()),
        ("af:search down", code(404), None),
    ] {
        let (l, _, silent) = ask(key, true, net(file, search));
        assert_eq!((l, silent), (None, true), "{key}");
    }
}
