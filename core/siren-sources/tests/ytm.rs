//! YouTube Music's rows, one at a time (what the app's tests asked of the same rules in Kotlin).

use siren_sources::ytm::{Item, Kind, Search, lyrics, parse, radio};
use siren_text::json::{self, Value};

fn read(s: &str) -> Value {
    json::object(s).unwrap()
}

fn column(text: &str, nav: &str) -> String {
    format!(r#"{{"musicResponsiveListItemFlexColumnRenderer":{{"text":{{"runs":[{{"text":"{text}"{nav}}}]}}}}}}"#)
}

const ALBUM: &str = r#""navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_BLOODY","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ALBUM"}}}}"#;
const BUTTON: &str = r#""overlay":{"musicItemThumbnailOverlayRenderer":{"content":{"musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"uz9NT98_ulk"}}}}}}"#;

/// User 12-13 on b105 "유튜브 뮤직 검색에 곡은 안나오고 앨범, 아티스트, 플리만 나옴" (signed in or out) and "ytm 수정은
/// 빗코드 보라고": a row that names its song (playlistItemData, or the play button) is that song even when its title leads
/// to its album; it was listed as an album. A row that is itself a link stays that album, with its play button.
#[test]
fn a_row_that_names_its_song_is_that_song_whatever_its_title_leads_to() {
    let titled = column("BLOODY STREAM", &format!(",{ALBUM}"));
    let sung = format!("{titled},{}", column("노래 • Coda • 4:22", ""));
    let song = read(&format!(
        r#"{{"playlistItemData":{{"videoId":"uz9NT98_ulk"}},"flexColumns":[{sung}]}}"#
    ));
    let a = parse::list_item(&song).unwrap();
    assert_eq!((a.kind, &*a.id, a.duration_ms), (Kind::Song, "uz9NT98_ulk", 262_000));
    // (named by its play button only)
    let by_button = read(&format!(r#"{{{BUTTON},"flexColumns":[{sung}]}}"#));
    assert_eq!(parse::list_item(&by_button).unwrap().kind, Kind::Song);
    // (an album's own row: the row is the link; its play button plays the album and does not make it a song)
    let own = format!("{},{}", column("BLOODY STREAM", ""), column("싱글 • Coda • 2013", ""));
    let album = read(&format!(r#"{{{ALBUM},{BUTTON},"flexColumns":[{own}]}}"#));
    let b = parse::list_item(&album).unwrap();
    assert_eq!((b.kind, &*b.id), (Kind::Album, "MPREb_BLOODY"));
    // (a row that names no song and whose title leads to an album is still that album, as before)
    let linked = format!("{titled},{}", column("싱글 • Coda", ""));
    let link_only = read(&format!(r#"{{"flexColumns":[{linked}]}}"#));
    assert_eq!(parse::list_item(&link_only).unwrap().kind, Kind::Album);
    // (the self test's line for a row: where it leads, what it names, what was made of it; no id)
    assert_eq!(
        parse::row_shape(&song),
        "'BLOODY STREAM' / '노래 • Coda • 4:22' row none, title browse ALBUM, item id yes, play none -> SONG"
    );
    let line = parse::row_shape(&album);
    let said = "row browse ALBUM, title none, item id no, play watch -> ALBUM";
    assert!(line.contains(said), "{line}");
}

#[test]
fn an_album_with_a_play_button_is_still_an_album() {
    let two = read(
        r#"{"title":{"runs":[{"text":"LILAC"}]},"subtitle":{"runs":[{"text":"앨범 • 아이유"}]},
        "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_YSzaOfn5zXc","browseEndpointContextSupportedConfigs":
        {"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ALBUM"}}}},
        "thumbnailOverlay":{"musicItemThumbnailOverlayRenderer":{"content":{"musicPlayButtonRenderer":
        {"playNavigationEndpoint":{"watchEndpoint":{"videoId":"v7bnOxV4jAc"}}}}}}}"#,
    );
    let a = parse::two_row_item(&two).unwrap();
    assert_eq!(
        (a.kind, &*a.id, a.playable()),
        (Kind::Album, "MPREb_YSzaOfn5zXc", false)
    );
}

/// b97 (user 12-13 "유튜브를 가져온건지 유튜브 뮤직이 맞는지"): what the play button says the video is, is kept.
#[test]
fn a_row_keeps_what_its_video_is() {
    let row = read(
        r#"{"musicResponsiveListItemRenderer":{"flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"怪獣の花唄"}]}}}],"playlistItemData":{"videoId":"uz9NT98_ulk"},
        "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{"musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":
        {"videoId":"uz9NT98_ulk","watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":{"musicVideoType":"MUSIC_VIDEO_TYPE_ATV"}}}}}}}}}}"#,
    );
    let items = parse::items(Some(&row), 5);
    let types: Vec<&str> = items.iter().map(|i| &*i.video_type).collect();
    assert_eq!(types, ["MUSIC_VIDEO_TYPE_ATV"]);
}

#[test]
fn shelf_titles_drop_the_account_name_and_see_all() {
    let shelf = read(
        r#"{"header":{"musicCarouselShelfBasicHeaderRenderer":{"strapline":{"runs":[{"text":"Jiho"}]},
        "title":{"runs":[{"text":"다시 듣기"}]},"moreContentButton":{"buttonRenderer":{"text":{"runs":[{"text":"더보기"}]}}}}}}"#,
    );
    assert_eq!(parse::shelf_title(&shelf), "다시 듣기");
    assert_eq!(parse::normalize_artist_id("MPLAUC1234567890"), "UC1234567890");
}

#[test]
fn videos_stand_in_when_there_are_no_songs() {
    let row = format!(
        r#"{{"musicResponsiveListItemRenderer":{{"playlistItemData":{{"videoId":"MVVID123456"}},"flexColumns":[{}]}}}}"#,
        column("LOVE DIVE MV", "")
    );
    let shelf = format!(r#"{{"musicShelfRenderer":{{"title":{{"runs":[{{"text":"동영상"}}]}},"contents":[{row}]}}}}"#);
    let r = Search::of([(&read(&shelf), false)]);
    let ids: Vec<&str> = r.songs.iter().map(|s| &*s.id).collect();
    assert_eq!(ids, ["MVVID123456"]);
    assert_eq!(r.videos, Vec::<Item>::new());
}

#[test]
fn lengths_and_subtitles() {
    assert_eq!(parse::duration("IVE • 2:57"), 177_000);
    assert_eq!(parse::duration("1:02:03"), 3_723_000);
    assert_eq!(parse::duration("IVE"), 0);
    assert_eq!(parse::subtitle_artist("Song • IVE • I've IVE • 2:57"), "IVE");
    let video = "동영상 • STARSHIP • 조회수 3.1억회 • 2:59";
    assert_eq!(parse::subtitle_artist(video), "STARSHIP");
    assert_eq!(parse::subtitle_artist(""), "");
}

#[test]
fn a_channels_topic_name_is_the_artist() {
    assert_eq!(radio::clean_artist("Rick Astley - 주제"), "Rick Astley");
    assert_eq!(radio::clean_artist("Rick Astley - Topic"), "Rick Astley");
    assert_eq!(radio::clean_artist("Hi-Fi - Set"), "Hi-Fi - Set");
}

#[test]
fn the_lyrics_tab_and_its_lines() {
    let next = read(
        r#"{"contents":{"singleColumnMusicWatchNextResultsRenderer":{"tabbedRenderer":{"watchNextTabbedResultsRenderer":{"tabs":[
        {"tabRenderer":{"title":"Up next"}},
        {"tabRenderer":{"title":"Lyrics","endpoint":{"browseEndpoint":{"browseId":"MPLYt_abc","params":"p1"}}}}]}}}}}"#,
    );
    let tab = lyrics::tab(&next).unwrap();
    assert_eq!((&*tab.browse_id, &*tab.params), ("MPLYt_abc", "p1"));
    assert_eq!(lyrics::tab(&read(r#"{"contents":{}}"#)), None);
    let timed = read(
        r#"{"contents":{"x":{"timedLyricsData":[
        {"lyricLine":"Hi","cueRange":{"startTimeMilliseconds":"61230"}},{"lyricLine":"","cueRange":{"startTimeMilliseconds":"62000"}}]}}}"#,
    );
    assert_eq!(lyrics::text(&timed).unwrap(), "[01:01.23]Hi\n");
    let plain = read(
        r#"{"contents":{"musicDescriptionShelfRenderer":{"description":{"runs":[{"text":"Hi\n"},{"text":"There"}]}}}}"#,
    );
    assert_eq!(lyrics::text(&plain).unwrap(), "Hi\nThere");
    assert_eq!(lyrics::text(&read("{}")), None);
}
