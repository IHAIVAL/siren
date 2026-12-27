//! An answer without music says so (user 12-27 "뮤직 구독 없는 계정", "그냥 암것도 안됨": an empty home and an empty list that
//! said "nothing yet"). The answers are written by hand after the shapes of real ones: none of that account's was seen.

use siren_net::{Answer, Http, NetError, Request};
use siren_sources::ytm::catalog::{Account, Catalog};
use siren_sources::ytm::feed::{self, Feed, Feeds};
use siren_sources::ytm::{Kind, parse};
use siren_text::json;
use std::sync::Arc;

const MESSAGE: &str = r#"{"contents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[{"messageRenderer":{}}]}},{"musicTastebuilderShelfRenderer":{}},{"musicDescriptionShelfRenderer":{}}]}}}"#;
/// Two shelves, neither of them readable: a kind not known here, and one whose cards are of a kind not known here.
const NEW_SHAPE: &str = r#"{"contents":{"sectionListRenderer":{"contents":[{"musicMosaicShelfRenderer":{"contents":[{"x":1}]}},{"musicCarouselShelfRenderer":{"contents":[{"musicNewCardRenderer":{}}]}}]}}}"#;

fn card(title: &str) -> String {
    let nav = r#""navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_one"}}"#;
    format!(
        r#"{{"contents":{{"sectionListRenderer":{{"contents":[{{"musicCarouselShelfRenderer":{{"header":{{"musicCarouselShelfBasicHeaderRenderer":{{"title":{{"runs":[{{"text":"{title}"}}]}}}}}},"contents":[{{"musicTwoRowItemRenderer":{{"title":{{"runs":[{{"text":"One"}}]}},{nav}}}}}]}}}}]}}}}}}"#
    )
}

/// Answers by the page asked for; a page it has none of does not answer.
struct Pages(Vec<(&'static str, String)>);

impl Http for Pages {
    fn send(&self, r: &Request) -> Result<Answer, NetError> {
        let body = json::object(std::str::from_utf8(r.body.as_ref().unwrap()).unwrap()).unwrap();
        let asked = body.text("browseId") + &body.text("continuation");
        let found = self.0.iter().find(|(k, _)| *k == asked);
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

fn asked<T>(of: &[(&'static str, &str)], what: impl Fn(&Feeds) -> T) -> T {
    let of = of.iter().map(|(k, b)| (*k, b.to_string())).collect();
    let catalog = Catalog::new(Arc::new(Pages(of)), "ko", "KR", Arc::new(Nobody));
    what(&Feeds {
        catalog: &catalog,
        country: "",
    })
}

fn read(s: &str) -> Feed {
    feed::read(&json::object(s).unwrap())
}

#[test]
fn a_feed_tells_no_music_from_music_it_could_not_read() {
    let came = |s: &str| (read(s).shelves.len(), read(s).came);
    assert_eq!(came(MESSAGE), (0, 0));
    assert_eq!(came(NEW_SHAPE), (0, 2));
    assert_eq!(came(&card("새 앨범")), (1, 1));
    // (kept on disk and back; one kept before this has no count)
    let f = read(NEW_SHAPE);
    assert_eq!(feed::saved(&feed::write(&f)), Some(f));
    assert_eq!(feed::saved(r#"{"s":[]}"#).map(|f| f.came), Some(0));
}

#[test]
fn home_counts_what_came_on_every_page_it_asked() {
    let pages = [
        ("FEmusic_home", MESSAGE),
        ("FEmusic_new_releases", NEW_SHAPE),
        ("FEmusic_charts", MESSAGE),
    ];
    assert_eq!(asked(&pages, |f| f.home(None)).unwrap().came, 2);
    let none = [
        ("FEmusic_home", MESSAGE),
        ("FEmusic_new_releases", MESSAGE),
        ("FEmusic_charts", MESSAGE),
    ];
    assert_eq!(asked(&none, |f| f.home(None)), Ok(Feed::default()));
}

/// Explore and a listing swallowed a request that failed: the page looked empty.
#[test]
fn nothing_at_all_while_a_request_failed_is_a_failure() {
    let explore = |pages: &[(&'static str, &str)]| asked(pages, |f| f.explore());
    let all = |charts: Option<&'static str>| {
        let mut pages = vec![
            ("FEmusic_explore", MESSAGE),
            ("FEmusic_moods_and_genres", MESSAGE),
            ("FEmusic_home", MESSAGE),
        ];
        pages.extend(charts.map(|c| ("FEmusic_charts", c)));
        pages
    };
    assert!(explore(&all(None)).is_err());
    assert_eq!(explore(&all(Some(MESSAGE))), Ok(Feed::default()));
    // (what did come is shown, whatever did not)
    let one = card("새 앨범");
    assert_eq!(explore(&[("FEmusic_explore", &one)]).unwrap().shelves.len(), 1);

    let short = MESSAGE.replacen(
        r#""contents":[{"item"#,
        r#""continuations":[{"nextContinuationData":{"continuation":"NEXT"}}],"contents":[{"item"#,
        1,
    );
    assert_eq!(read(&short).continuation, "NEXT");
    let page = |pages: &[(&'static str, &str)]| asked(pages, |f| f.page("FEmusic_x", ""));
    assert!(page(&[("FEmusic_x", &short)]).is_err());
    assert_eq!(page(&[("FEmusic_x", &short), ("NEXT", &one)]).unwrap().shelves.len(), 1);
}

#[test]
fn a_list_page_says_whether_it_had_a_list_and_greyed_songs() {
    let detail = |s: &str| {
        let d = parse::detail(&json::object(s).unwrap(), "VLRDTMAK", Kind::Playlist, "다시보기 믹스");
        (d.tracks.len(), d.listed, d.rows_came, d.greyed)
    };
    let row = |policy: &str| {
        format!(
            r#"{{"musicResponsiveListItemRenderer":{{"musicItemRendererDisplayPolicy":"{policy}","flexColumns":[]}}}}"#
        )
    };
    let list = |rows: &str| format!(r#"{{"contents":[{{"musicPlaylistShelfRenderer":{{"contents":[{rows}]}}}}]}}"#);
    let grey = row("MUSIC_ITEM_RENDERER_DISPLAY_POLICY_GREY_OUT");
    assert_eq!(detail(MESSAGE), (0, false, 0, 0));
    assert_eq!(detail(&list("")), (0, true, 0, 0));
    assert_eq!(detail(&list(&format!("{grey},{grey}"))), (0, true, 2, 2));
    assert_eq!(detail(&list(&row(""))), (0, true, 1, 0));
}
