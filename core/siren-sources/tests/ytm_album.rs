//! An album's page has all of its songs: YouTube Music's own list, page after page.

use siren_net::{Answer, Http, NetError, Request};
use siren_sources::ytm::Kind;
use siren_sources::ytm::catalog::{Account, Catalog};
use siren_text::json;
use std::sync::{Arc, Mutex};

const ALBUM: &str = "MPREb_J5zKmRO4m3x";

fn id(n: usize) -> String {
    format!("song{n:07}")
}

fn row(n: usize) -> String {
    let col = |t: &str| {
        format!(r#"{{"musicResponsiveListItemFlexColumnRenderer":{{"text":{{"runs":[{{"text":"{t}"}}]}}}}}}"#)
    };
    let (title, plays) = (col(&format!("Song {n}")), col(&format!("{n}만회 재생")));
    format!(
        r#"{{"musicResponsiveListItemRenderer":{{"playlistItemData":{{"videoId":"{}"}},"flexColumns":[{title},{},{plays}]}}}}"#,
        id(n),
        col("Vaundy")
    )
}

fn rows(of: std::ops::Range<usize>) -> String {
    of.map(row).collect::<Vec<_>>().join(",")
}

fn token(t: &str) -> String {
    match t {
        "" => String::new(),
        t => format!(r#","continuations":[{{"nextContinuationData":{{"continuation":"{t}"}}}}]"#),
    }
}

/// The page's first answer with the songs `of`; `next`: where they go on. A shelf of cards stands under them.
fn page(of: std::ops::Range<usize>, next: &str) -> String {
    let card = |n: usize| {
        format!(
            r#"{{"musicTwoRowItemRenderer":{{"title":{{"runs":[{{"text":"Other {n}"}}]}},"navigationEndpoint":{{"browseEndpoint":{{"browseId":"MPREb_other{n}"}}}}}}}}"#
        )
    };
    let cards = (0..40).map(card).collect::<Vec<_>>().join(",");
    format!(
        r#"{{"contents":[{{"musicResponsiveHeaderRenderer":{{"title":{{"runs":[{{"text":"Best"}}]}},"straplineTextOne":{{"runs":[{{"text":"Vaundy"}}]}}}}}},
        {{"musicShelfRenderer":{{"contents":[{}]{}}}}},{{"musicCarouselShelfRenderer":{{"contents":[{cards}]}}}}]}}"#,
        rows(of),
        token(next)
    )
}

fn more(of: std::ops::Range<usize>, next: &str) -> String {
    format!(
        r#"{{"continuationContents":{{"musicShelfContinuation":{{"contents":[{}]{}}}}}}}"#,
        rows(of),
        token(next)
    )
}

/// The newer form of a next page.
fn appended(of: std::ops::Range<usize>, next: &str) -> String {
    let end = format!(
        r#"{{"continuationItemRenderer":{{"continuationEndpoint":{{"continuationCommand":{{"token":"{next}"}}}}}}}}"#
    );
    format!(
        r#"{{"onResponseReceivedActions":[{{"appendContinuationItemsAction":{{"continuationItems":[{},{end}]}}}}]}}"#,
        rows(of)
    )
}

/// Answers by the token asked, "" the page itself; what it has none of does not answer.
struct Pages {
    of: Vec<(&'static str, String)>,
    asked: Arc<Mutex<Vec<String>>>,
}

impl Http for Pages {
    fn send(&self, r: &Request) -> Result<Answer, NetError> {
        let body = json::object(std::str::from_utf8(r.body.as_ref().unwrap()).unwrap()).unwrap();
        let t = body.text("continuation");
        self.asked.lock().unwrap().push(t.clone());
        let found = self.of.iter().find(|(k, _)| *k == t);
        Ok(Answer {
            code: if found.is_some() { 200 } else { 503 },
            headers: Vec::new(),
            body: found.map(|(_, b)| b.clone().into_bytes()).unwrap_or_default(),
        })
    }
}

struct Nobody;

impl Account for Nobody {
    fn headers(&self) -> Vec<(String, String)> {
        Vec::new()
    }
    fn searched(&self) {}
}

fn read(of: Vec<(&'static str, String)>) -> (siren_sources::ytm::Detail, Vec<String>) {
    let asked = Arc::new(Mutex::new(Vec::new()));
    let net = Pages {
        of,
        asked: asked.clone(),
    };
    let c = Catalog::new(Arc::new(net), "ko", "KR", Arc::new(Nobody));
    let d = c.detail(ALBUM, Some(Kind::Album), "").unwrap();
    let asked = asked.lock().unwrap().clone();
    (d, asked)
}

fn songs(d: &siren_sources::ytm::Detail) -> Vec<String> {
    d.tracks.iter().map(|t| t.id.clone()).collect()
}

/// (audit SRCA-1: 25 songs, whatever the album had)
#[test]
fn an_album_has_all_the_songs_of_its_page() {
    let (d, asked) = read(vec![("", page(0..40, ""))]);
    assert_eq!(songs(&d), (0..40).map(id).collect::<Vec<_>>());
    assert_eq!((d.whole, asked.len()), (true, 1));
    // (a shelf of cards keeps to what fits a shelf)
    assert_eq!(d.shelves.iter().map(|s| s.items.len()).collect::<Vec<_>>(), [25]);
}

#[test]
fn an_album_longer_than_a_page_is_read_to_its_end() {
    let (d, asked) = read(vec![
        ("", page(0..100, "a")),
        ("a", appended(100..200, "b")),
        // (a song that comes again is there once)
        ("b", more(199..230, "")),
    ]);
    assert_eq!(songs(&d), (0..230).map(id).collect::<Vec<_>>());
    assert_eq!((d.whole, asked), (true, vec!["".into(), "a".into(), "b".into()]));
    // (each with what the page says of it, as the first page's)
    assert_eq!(d.plays.len(), 230);
    assert_eq!((&*d.plays[3], &*d.plays[229]), ("3만회 재생", "229만회 재생"));
    assert_eq!((&*d.tracks[229].album, &*d.tracks[229].artist), ("Best", "Vaundy"));
}

#[test]
fn an_album_whose_rest_does_not_come_says_so() {
    let (d, _) = read(vec![("", page(0..100, "a")), ("a", more(100..200, "b"))]);
    assert_eq!((d.tracks.len(), d.whole), (200, false));
    // (an answer that is no page of songs)
    let (d, _) = read(vec![("", page(0..100, "a")), ("a", "{}".into())]);
    assert_eq!((d.tracks.len(), d.whole), (100, false));
}

#[test]
fn a_page_that_leads_to_itself_is_asked_once() {
    let (d, asked) = read(vec![("", page(0..100, "a")), ("a", more(100..200, "a"))]);
    assert_eq!((d.tracks.len(), d.whole, asked.len()), (200, false, 2));
}
