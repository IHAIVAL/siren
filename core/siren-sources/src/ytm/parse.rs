//! InnerTube's answers read into rows and pages, by the old app's rules. Kept apart from the network: tests feed it files.

use super::{Detail, Item, Kind, Search, Shelf, add_new};
use siren_text::json::Value;
use siren_text::regex::Regex;
use siren_text::{END, len, re, same_ignoring_case, take, trim};
use std::sync::LazyLock;

// ---- finding one's way in an answer

/// The object at the end of [path], every step an object.
pub(super) fn at<'a>(node: &'a Value, path: &[&str]) -> Option<&'a Value> {
    path.iter().try_fold(node, |v, name| v.child(name))
}

/// The text [name] of the object at [path], empty when there is none.
pub(super) fn text_at(node: &Value, path: &[&str], name: &str) -> String {
    at(node, path).map(|v| v.text(name)).unwrap_or_default()
}

/// The [i]th value of an array when it is an object.
pub(super) fn nth(list: Option<&[Value]>, i: usize) -> Option<&Value> {
    list?.get(i).filter(|v| v.is_object())
}

/// What is inside a value, by name (an array's values have none).
fn inside(node: &Value) -> impl Iterator<Item = (&str, &Value)> {
    let named = node.entries().iter().map(|(k, v)| (&**k, v));
    named.chain(node.items().iter().map(|v| ("", v)))
}

/// Every object called [name], in the answer's order.
pub(super) fn collect<'a>(node: &'a Value, name: &str) -> Vec<&'a Value> {
    fn go<'a>(node: &'a Value, name: &str, out: &mut Vec<&'a Value>) {
        out.extend(node.child(name));
        for (_, v) in inside(node) {
            go(v, name, out);
        }
    }
    let mut out = Vec::new();
    go(node, name, &mut out);
    out
}

/// The first object called [name].
pub(super) fn find<'a>(node: &'a Value, name: &str) -> Option<&'a Value> {
    node.child(name)
        .or_else(|| inside(node).find_map(|(_, v)| find(v, name)))
}

/// The first text [name] that [good] takes, not looked for under the names in [but].
fn first_text(node: &Value, name: &str, but: &[&str], good: &impl Fn(&str) -> bool) -> Option<String> {
    let here = node.text(name);
    if good(&here) {
        return Some(here);
    }
    inside(node)
        .filter(|(k, _)| !but.contains(k))
        .find_map(|(_, v)| first_text(v, name, but, good))
}

fn browse_id_in(node: &Value) -> String {
    first_text(node, "browseId", &["menu"], &|b| len(b) >= 4 && !b.starts_with("FE")).unwrap_or_default()
}

/// The first "musicVideoType" (a row's play endpoint carries it).
pub(super) fn video_type_in(node: &Value) -> String {
    first_text(node, "musicVideoType", &[], &|v| !v.is_empty()).unwrap_or_default()
}

fn video_id_in(node: &Value) -> String {
    first_text(node, "videoId", &[], &|v| len(v) == 11).unwrap_or_default()
}

/// The visible text of a runs / simpleText node.
pub fn text(node: Option<&Value>) -> String {
    fn go(node: &Value, out: &mut String) {
        if let Some(runs) = node.array("runs") {
            out.extend(runs.iter().filter(|r| r.is_object()).map(|r| r.text("text")));
        } else if node.has("simpleText") {
            *out += &node.text("simpleText");
        } else {
            for (k, v) in inside(node) {
                if !["accessibility", "navigationEndpoint", "menu"].contains(&k) {
                    go(v, out);
                }
            }
        }
    }
    let mut out = String::new();
    if let Some(n) = node {
        go(n, &mut out);
    }
    trim(&out).to_string()
}

/// Where the first run of a text leads.
fn first_run_nav(node: Option<&Value>) -> Option<&Value> {
    let node = node?;
    let t = node
        .child("text")
        .or_else(|| at(node, &["musicResponsiveListItemFlexColumnRenderer", "text"]))
        .unwrap_or(node);
    nth(t.array("runs"), 0)?.child("navigationEndpoint")
}

pub(super) fn page_type(browse: &Value) -> String {
    let path = [
        "browseEndpointContextSupportedConfigs",
        "browseEndpointContextMusicConfig",
    ];
    text_at(browse, &path, "pageType")
}

/// The next page's token, empty when there is none.
pub fn continuation(node: &Value) -> String {
    fn go(node: &Value) -> Option<String> {
        // (the second is the newer form: continuationItemRenderer > continuationEndpoint > continuationCommand.token)
        let here = [
            ("nextContinuationData", "continuation"),
            ("continuationCommand", "token"),
        ];
        here.into_iter()
            .map(|(under, name)| text_at(node, &[under], name))
            .find(|t| !t.is_empty())
            .or_else(|| {
                inside(node)
                    .filter(|(k, _)| !["header", "menu"].contains(k))
                    .find_map(|(_, v)| go(v))
            })
    }
    go(node).unwrap_or_default()
}

// ---- texts

/// The artist in a song's subtitle, past "Song" / "노래", the length and the play count.
pub fn subtitle_artist(sub: &str) -> String {
    static LENGTH: LazyLock<Regex> = LazyLock::new(|| re(r"^\d+:\d+(?::\d+)?$"));
    let other = |t: &str| {
        t.is_empty()
            || LENGTH.is_match(t)
            || same_ignoring_case(t, "Song")
            || same_ignoring_case(t, "Video")
            || ["노래", "동영상"].contains(&t)
            || ["views", "조회", "plays", "재생"].iter().any(|w| t.contains(w))
    };
    let mut parts = sub.split(['•', '·']).map(trim);
    parts.find(|t| !other(t)).unwrap_or(trim(sub)).to_string()
}

/// "3:12" or "1:02:03" anywhere in [s], in milliseconds; 0 when none.
pub fn duration(s: &str) -> i64 {
    static LENGTH: LazyLock<Regex> = LazyLock::new(|| re(r"(\d+):(\d{2})(?::(\d{2}))?"));
    let Some(m) = LENGTH.captures(s) else { return 0 };
    let part = |i: usize| m.get(i).and_then(|p| siren_text::number::long(p.as_str()));
    let (a, b) = (part(1).unwrap_or(0), part(2).unwrap_or(0));
    1000 * part(3).map_or(a * 60 + b, |c| a * 3600 + b * 60 + c)
}

/// A shelf's own title, without the account name above it or "더보기" / "See all".
pub fn shelf_title(shelf: &Value) -> String {
    static MORE: LazyLock<Regex> =
        LazyLock::new(|| re(&format!(r"\s*(더보기|모두 재생|모두 보기|More|Play all|See all){END}")));
    let head = shelf.child("header");
    let title = |path: &[&str]| text(head.and_then(|h| at(h, path)));
    let t = [
        title(&["musicCarouselShelfBasicHeaderRenderer", "title"]),
        title(&["gridHeaderRenderer", "title"]),
        title(&["title"]),
        text(shelf.child("title")),
    ]
    .into_iter()
    .find(|t| !t.is_empty())
    .unwrap_or_default();
    trim(&MORE.replace_all(&t, "")).to_string()
}

// ---- pictures

/// The widest of a thumbnail list with its width; of equals the last.
fn widest(list: &[Value], mut best: (i32, String)) -> (i32, String) {
    for t in list.iter().filter(|t| t.is_object()) {
        let (w, url) = (t.int("width", 0), t.text("url"));
        if !url.is_empty() && w >= best.0 {
            best = (w, url);
        }
    }
    best
}

/// A song's cover comes at any size: asked big.
pub(super) fn upscaled(url: &str) -> String {
    static SIZE: LazyLock<Regex> = LazyLock::new(|| re(r"=w\d+-h\d+"));
    SIZE.replace_all(url, "=w544-h544").into_owned()
}

pub(super) fn video_picture(id: &str) -> String {
    format!("https://i.ytimg.com/vi/{id}/hqdefault.jpg")
}

/// The largest picture inside one thumbnail node, never crossing into another.
fn direct_thumb(node: Option<&Value>) -> String {
    let list = node.and_then(|n| {
        let inner = at(n, &["musicThumbnailRenderer", "thumbnail"]).or_else(|| n.child("thumbnail"));
        inner
            .and_then(|t| t.array("thumbnails"))
            .or_else(|| n.array("thumbnails"))
    });
    upscaled(&widest(list.unwrap_or_default(), (0, String::new())).1)
}

/// The row's own thumbnail, else any but the strapline, menu and badges; else the video's.
fn best_thumb(row: &Value, video: &str) -> String {
    fn renderers<'a>(node: &'a Value, out: &mut Vec<&'a Value>) {
        out.extend(node.child("musicThumbnailRenderer"));
        for (k, v) in inside(node) {
            if !["straplineThumbnail", "menu", "badges", "thumbnailOverlay"].contains(&k) {
                renderers(v, out);
            }
        }
    }
    let own = ["thumbnailRenderer", "thumbnail"].map(|k| direct_thumb(row.child(k)));
    if let Some(t) = own.into_iter().find(|t| !t.is_empty()) {
        return t;
    }
    let mut found = Vec::new();
    renderers(row, &mut found);
    let lists = found.iter().filter_map(|t| t.child("thumbnail")?.array("thumbnails"));
    let best = lists.fold((0, String::new()), |b, l| widest(l, b)).1;
    match (best.is_empty(), video.is_empty()) {
        (false, _) => upscaled(&best),
        (true, true) => String::new(),
        (true, false) => video_picture(video),
    }
}

// ---- what a link opens

pub fn kind_of(browse_id: &str, page_type: &str) -> Kind {
    match page_type {
        "MUSIC_PAGE_TYPE_ALBUM" => Kind::Album,
        "MUSIC_PAGE_TYPE_ARTIST" | "MUSIC_PAGE_TYPE_USER_CHANNEL" => Kind::Artist,
        "MUSIC_PAGE_TYPE_PLAYLIST" => Kind::Playlist,
        _ if browse_id.starts_with("MPREb_") || browse_id.starts_with("OLAK") => Kind::Album,
        _ if is_channel(browse_id) => Kind::Artist,
        _ => Kind::Playlist,
    }
}

fn is_channel(browse_id: &str) -> bool {
    browse_id.starts_with("UC") || browse_id.starts_with("MPLA")
}

/// A library artist id (MPLAUC…) as the public channel (UC…), so its page holds every album.
pub fn normalize_artist_id(id: &str) -> String {
    let bare = id.strip_prefix("MPLA").filter(|_| len(id) > 6);
    bare.unwrap_or(id).to_string()
}

fn is_podcast(page_type: &str, browse_id: &str) -> bool {
    [
        "MUSIC_PAGE_TYPE_NON_MUSIC_AUDIO_TRACK_PAGE",
        "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE",
    ]
    .contains(&page_type)
        || browse_id.starts_with("MPED")
        || browse_id.starts_with("MPSP")
}

/// The album and artist a song's subtitle or menu links to.
#[derive(Default)]
struct Links {
    album: String,
    album_id: String,
    artist_id: String,
}

impl Links {
    fn read(&mut self, node: &Value) {
        if let Some(runs) = node.array("runs") {
            for r in runs {
                let Some(be) = at(r, &["navigationEndpoint", "browseEndpoint"]) else {
                    continue;
                };
                let name = r.text("text");
                if !trim(&name).is_empty() {
                    self.link(be, trim(&name));
                }
            }
        } else if let Some(m) = node.child("menuNavigationItemRenderer") {
            if let Some(be) = at(m, &["navigationEndpoint", "browseEndpoint"]) {
                self.link(be, "");
            }
        } else {
            for (k, v) in inside(node) {
                if k != "overlay" && k != "thumbnailOverlay" {
                    self.read(v);
                }
            }
        }
    }

    fn link(&mut self, browse: &Value, name: &str) {
        let (id, page) = (browse.text("browseId"), page_type(browse));
        if id.is_empty() {
            return;
        }
        if page == "MUSIC_PAGE_TYPE_ALBUM" || id.starts_with("MPREb_") {
            if self.album_id.is_empty() {
                self.album_id = id;
                self.album = name.to_string();
            }
        } else if (page == "MUSIC_PAGE_TYPE_ARTIST" || is_channel(&id)) && self.artist_id.is_empty() {
            self.artist_id = normalize_artist_id(&id);
        }
    }

    fn of(nodes: &[Option<&Value>]) -> Links {
        let mut l = Links::default();
        nodes.iter().flatten().for_each(|n| l.read(n));
        l
    }
}

fn artist_id_in_runs(node: Option<&Value>) -> Option<String> {
    let runs = node?.array("runs")?;
    let ends = runs
        .iter()
        .filter_map(|r| at(r, &["navigationEndpoint", "browseEndpoint"]));
    ends.map(|be| (be.text("browseId"), page_type(be)))
        .find(|(id, page)| page == "MUSIC_PAGE_TYPE_ARTIST" || is_channel(id))
        .map(|(id, _)| id)
        .filter(|id| !id.is_empty())
}

// ---- rows

fn song(id: String, title: String, sub: String, thumb: String, links: Links) -> Item {
    Item {
        kind: Kind::Song,
        artist: subtitle_artist(&sub),
        thumb: if thumb.is_empty() { video_picture(&id) } else { thumb },
        id,
        title,
        subtitle: sub,
        album: links.album,
        album_id: links.album_id,
        artist_id: links.artist_id,
        duration_ms: 0,
        video_type: String::new(),
    }
}

fn page(id: String, page_type: &str, title: String, sub: String, thumb: String) -> Item {
    Item {
        kind: kind_of(&id, page_type),
        id,
        title,
        subtitle: sub,
        artist: String::new(),
        album: String::new(),
        album_id: String::new(),
        artist_id: String::new(),
        thumb,
        duration_ms: 0,
        video_type: String::new(),
    }
}

/// What a browse link makes of its row: a page; Some(None) for a podcast (the row is left out); None: it says nothing.
fn linked(browse: Option<&Value>, row: &Value, title: &str, sub: &str) -> Option<Option<Item>> {
    let be = browse?;
    let (id, of) = (be.text("browseId"), page_type(be));
    if is_podcast(&of, &id) {
        return Some(None);
    }
    if id.is_empty() || id.starts_with("FE") || title.is_empty() {
        return None;
    }
    Some(Some(page(id, &of, title.into(), sub.into(), best_thumb(row, ""))))
}

/// A row that names no page of its own kind: the first page id anywhere in it.
fn linked_anywhere(row: &Value, title: String, sub: String) -> Option<Item> {
    let id = browse_id_in(row);
    if id.is_empty() || is_podcast("", &id) || title.is_empty() {
        return None;
    }
    Some(page(id, "", title, sub, best_thumb(row, "")))
}

/// A list row: its browse link first, so an album with a play button stays an album.
///
/// (2.8.2, user 12-13 on b105 "유튜브 뮤직 검색에 곡은 안나오고 앨범, 아티스트, 플리만 나옴": a row that is itself a link (its
/// own navigationEndpoint) is that album, artist or playlist; else a row that names its song (playlistItemData, the play
/// button) is that song; only then is a link inside its title looked at. Before, a link in the title came before the
/// song's own id, so a song row whose title led to its album was listed as an album.)
pub fn list_item(row: &Value) -> Option<Item> {
    let cols = row.array("flexColumns");
    let (title, sub) = (text(nth(cols, 0)), text(nth(cols, 1)));
    if let Some(page) = linked(at(row, &["navigationEndpoint", "browseEndpoint"]), row, &title, &sub) {
        return page;
    }
    let named = named_video(row);
    if !named.is_empty() && !title.is_empty() {
        return Some(list_song(row, title, sub, named));
    }
    let in_title = first_run_nav(nth(cols, 0));
    if let Some(page) = linked(in_title.and_then(|n| n.child("browseEndpoint")), row, &title, &sub) {
        return page;
    }
    let watch = in_title.map(|n| text_at(n, &["watchEndpoint"], "videoId"));
    let id = watch.filter(|v| !v.is_empty()).unwrap_or_else(|| video_id_in(row));
    if !id.is_empty() && !title.is_empty() {
        return Some(list_song(row, title, sub, id));
    }
    linked_anywhere(row, title, sub)
}

fn play_button(row: &Value) -> Option<&Value> {
    let path = [
        "overlay",
        "musicItemThumbnailOverlayRenderer",
        "content",
        "musicPlayButtonRenderer",
        "playNavigationEndpoint",
    ];
    at(row, &path)
}

/// The video a list row says it is: its playlistItemData, else its play button's; empty when it names none.
fn named_video(row: &Value) -> String {
    let own = text_at(row, &["playlistItemData"], "videoId");
    if !own.is_empty() {
        return own;
    }
    play_button(row).map_or_else(String::new, |p| text_at(p, &["watchEndpoint"], "videoId"))
}

fn list_song(row: &Value, title: String, sub: String, id: String) -> Item {
    let list = |name: &str| row.get(name).filter(|_| row.array(name).is_some());
    let length = Some(duration(&sub)).filter(|d| *d > 0);
    let length = length.unwrap_or_else(|| duration(&text(list("fixedColumns"))));
    let links = Links::of(&[list("flexColumns"), row.child("menu")]);
    let thumb = best_thumb(row, &id);
    Item {
        duration_ms: length,
        video_type: video_type_in(row),
        ..song(id, title, sub, thumb, links)
    }
}

/// A card: its browse link first, so an album card with a play button opens the album.
pub fn two_row_item(card: &Value) -> Option<Item> {
    let (title, sub) = (text(card.child("title")), text(card.child("subtitle")));
    let browse = at(card, &["navigationEndpoint", "browseEndpoint"])
        .or_else(|| first_run_nav(card.child("title"))?.child("browseEndpoint"));
    if let Some(page) = linked(browse, card, &title, &sub) {
        return page;
    }
    let watch = text_at(card, &["navigationEndpoint", "watchEndpoint"], "videoId");
    let id = if watch.is_empty() { video_id_in(card) } else { watch };
    if !id.is_empty() && !title.is_empty() {
        let links = Links::of(&[card.child("subtitle"), card.child("menu")]);
        let thumb = best_thumb(card, &id);
        return Some(Item {
            video_type: video_type_in(card),
            ..song(id, title, sub, thumb, links)
        });
    }
    linked_anywhere(card, title, sub)
}

/// Every list row and card under [node], each id once, until [out] has [limit].
pub fn items_into(node: &Value, out: &mut Vec<Item>, limit: usize) {
    if out.len() >= limit {
        return;
    }
    let row = node
        .child("musicResponsiveListItemRenderer")
        .map(list_item)
        .or_else(|| node.child("musicTwoRowItemRenderer").map(two_row_item));
    match row {
        Some(row) => row.into_iter().for_each(|i| add_new(out, i)),
        None => inside(node).for_each(|(_, v)| items_into(v, out, limit)),
    }
}

pub fn items(node: Option<&Value>, limit: usize) -> Vec<Item> {
    let mut out = Vec::new();
    if let Some(n) = node {
        items_into(n, &mut out, limit);
    }
    out
}

// ---- a search

/// The "Top result" card.
fn top_card(card: &Value) -> Option<Item> {
    let title = text(card.child("title"));
    if title.is_empty() {
        return None;
    }
    let sub = text(card.child("subtitle"));
    let thumb = best_thumb(card, "");
    let tap = card.child("onTap").or_else(|| first_run_nav(card.child("title")))?;
    if let Some(be) = tap.child("browseEndpoint") {
        let (id, of) = (be.text("browseId"), page_type(be));
        if !id.is_empty() && !id.starts_with("FE") && !is_podcast(&of, &id) {
            return Some(page(id, &of, title, sub, thumb));
        }
    }
    let id = text_at(tap, &["watchEndpoint"], "videoId");
    if id.is_empty() {
        return None;
    }
    let links = Links::of(&[card.child("subtitle"), card.child("menu")]);
    Some(Item {
        duration_ms: duration(&sub),
        video_type: video_type_in(tap),
        ..song(id, title, sub, thumb, links)
    })
}

fn is_video_shelf(low: &str) -> bool {
    ["동영상", "뮤직비디오"].contains(&low) || low.contains("video")
}

fn is_non_music_shelf(low: &str) -> bool {
    ["에피소드", "팟캐스트", "프로필", "episodes", "podcasts", "profiles"]
        .iter()
        .any(|w| low.contains(w))
}

/// What a row of the other answer knows and this one does not.
fn filled(mut a: Item, o: Item) -> Item {
    let fill = |a: &mut String, o: String| {
        if a.is_empty() {
            *a = o;
        }
    };
    fill(&mut a.artist, o.artist);
    fill(&mut a.album, o.album);
    fill(&mut a.album_id, o.album_id);
    fill(&mut a.artist_id, o.artist_id);
    fill(&mut a.thumb, o.thumb);
    fill(&mut a.video_type, o.video_type);
    if a.duration_ms <= 0 {
        a.duration_ms = o.duration_ms;
    }
    a
}

impl Search {
    /// A song found as a song is taken out of the videos.
    fn add(&mut self, i: Item, as_video: bool) {
        match i.kind {
            Kind::Song | Kind::Video if as_video => {
                if self.songs.iter().all(|s| s.id != i.id) {
                    add_new(&mut self.videos, Item { kind: Kind::Video, ..i });
                }
            }
            Kind::Song | Kind::Video => {
                self.videos.retain(|v| v.id != i.id);
                // (a song listed already keeps its place and takes what the other answer's row knows of it and it did
                // not: its album's page, its length)
                match self.songs.iter_mut().find(|s| s.id == i.id) {
                    Some(s) => *s = filled(s.clone(), i),
                    None => self.songs.push(i),
                }
            }
            Kind::Artist => add_new(&mut self.artists, i),
            Kind::Album => add_new(&mut self.albums, i),
            Kind::Playlist => add_new(&mut self.playlists, i),
        }
    }

    /// The top result card, then each shelf by its own title so songs and videos never mix. [songs_only]: the answer of
    /// the Songs filter.
    pub fn read(&mut self, res: &Value, songs_only: bool) {
        if !songs_only {
            for card in collect(res, "musicCardShelfRenderer") {
                if self.top.is_none()
                    && let Some(top) = top_card(card)
                {
                    self.top = Some(top.clone());
                    self.add(top, false);
                }
                let under = card.get("contents").filter(|_| card.array("contents").is_some());
                items(under, 6).into_iter().for_each(|i| self.add(i, false));
            }
        }
        let shelves = collect(res, "musicShelfRenderer");
        for shelf in &shelves {
            let title = text(shelf.child("title")).to_lowercase();
            if !songs_only && is_non_music_shelf(&title) {
                continue;
            }
            let rows = shelf.get("contents").filter(|_| shelf.array("contents").is_some());
            for i in items(rows, if songs_only { 18 } else { 15 }) {
                if !songs_only {
                    self.add(i, is_video_shelf(&title));
                } else if i.playable() && self.songs.len() < 20 {
                    self.add(i, false);
                }
            }
        }
        if shelves.is_empty() {
            for i in items(Some(res), if songs_only { 18 } else { 35 }) {
                if !songs_only || i.playable() {
                    self.add(i, false);
                }
            }
        }
    }

    /// One search out of its answers, in the order given. No songs but videos: the videos stand in as the songs.
    pub fn of<'a>(answers: impl IntoIterator<Item = (&'a Value, bool)>) -> Search {
        let mut s = Search::default();
        answers.into_iter().for_each(|(res, songs)| s.read(res, songs));
        if s.songs.is_empty() {
            s.songs = std::mem::take(&mut s.videos);
        }
        s
    }
}

// ---- pages

/// How much of a shelf is read.
const SHELF: usize = 25;

/// Carousel, list and grid shelves by their clean titles; the shelves of one title are one.
pub fn shelves_into(res: &Value, out: &mut Vec<Shelf>) {
    shelves_with(res, out, SHELF);
}

/// [`shelves_into`] with `rows` of a list shelf at most: where that is the page's own songs, all of them.
fn shelves_with(res: &Value, out: &mut Vec<Shelf>, rows: usize) {
    let kinds = [
        ("musicCarouselShelfRenderer", SHELF),
        ("musicShelfRenderer", rows),
        ("gridRenderer", SHELF),
    ];
    for (shelf, most) in kinds
        .iter()
        .flat_map(|(k, n)| collect(res, k).into_iter().map(|s| (s, *n)))
    {
        let list = items(Some(shelf), most);
        if list.is_empty() {
            continue;
        }
        let title = Some(shelf_title(shelf)).filter(|t| !t.is_empty());
        let to = named(out, title.unwrap_or_else(|| "YouTube Music".into()));
        list.into_iter().for_each(|i| add_new(&mut to.items, i));
    }
}

fn named(shelves: &mut Vec<Shelf>, title: String) -> &mut Shelf {
    let i = shelves.iter().position(|s| s.title == title).unwrap_or_else(|| {
        let items = Vec::new();
        shelves.push(Shelf { title, items });
        shelves.len() - 1
    });
    &mut shelves[i]
}

/// The header, then each shelf's tracks and cards.
pub fn detail(res: &Value, browse_id: &str, kind: Kind, fallback_title: &str) -> Detail {
    let mut d = Detail {
        browse_id: browse_id.into(),
        kind,
        title: fallback_title.into(),
        subtitle: String::new(),
        meta: String::new(),
        image: String::new(),
        artist_id: String::new(),
        tracks: Vec::new(),
        shelves: Vec::new(),
        artist: String::new(),
        more_songs: String::new(),
        channel_id: String::new(),
        subscribed: None,
        about: String::new(),
        subscribers: String::new(),
        listeners: String::new(),
        list_id: String::new(),
        saved: None,
        plays: Vec::new(),
        cut: false,
        listed: false,
        rows_came: 0,
        greyed: 0,
    };
    for list in ["musicPlaylistShelfRenderer", "musicShelfRenderer"]
        .iter()
        .flat_map(|k| collect(res, k))
    {
        let rows = rows_of(list);
        let grey = |r: &&&Value| r.text("musicItemRendererDisplayPolicy").ends_with("GREY_OUT");
        d.listed = true;
        d.rows_came += rows.len() as u32;
        d.greyed += rows.iter().filter(grey).count() as u32;
    }
    let headers = [
        "musicResponsiveHeaderRenderer",
        "musicDetailHeaderRenderer",
        "musicImmersiveHeaderRenderer",
        "musicVisualHeaderRenderer",
    ];
    if let Some(h) = headers.iter().find_map(|k| find(res, k)) {
        read_header(&mut d, h);
    }
    if kind == Kind::Artist && d.artist_id.is_empty() {
        d.artist_id = normalize_artist_id(browse_id);
    }
    if d.artist.is_empty() || d.artist == "YouTube Music" {
        d.artist = if kind == Kind::Artist {
            d.title.clone()
        } else {
            subtitle_artist(&d.subtitle)
        };
    }
    if d.artist == "YouTube Music" {
        d.artist.clear();
    }

    if kind == Kind::Artist {
        // (YTM pages 12-12) an artist's songs are its list shelf, not the first shelf that can play (its videos'
        // carousel comes first in the answer); the shelf's title links to the playlist of all of them
        if let Some(shelf) = find(res, "musicShelfRenderer") {
            for i in items(Some(shelf), SHELF) {
                add_track(&mut d, i);
            }
            let all = first_run_nav(shelf.child("title"))
                .and_then(|n| n.child("browseEndpoint"))
                .or_else(|| at(shelf, &["bottomEndpoint", "browseEndpoint"]));
            d.more_songs = all.map(|be| be.text("browseId")).unwrap_or_default();
        }
    }
    let mut raw = Vec::new();
    shelves_with(res, &mut raw, if kind == Kind::Artist { SHELF } else { usize::MAX });
    for Shelf { title, items } in raw {
        let (songs, cards): (Vec<Item>, Vec<Item>) = items.into_iter().partition(Item::playable);
        if !cards.is_empty() {
            let to = named(&mut d.shelves, title.clone());
            cards.into_iter().for_each(|c| add_new(&mut to.items, c));
        }
        let known = |s: &Item| d.tracks.iter().any(|t| t.id == s.id);
        if songs.is_empty() || kind == Kind::Artist && songs.iter().all(known) {
            continue;
        }
        if d.tracks.is_empty() || kind != Kind::Artist {
            songs.into_iter().for_each(|s| add_track(&mut d, s));
        } else {
            let songs = songs.into_iter().map(|s| decorated(&d, s)).collect();
            named(&mut d.shelves, title).items = songs;
        }
    }
    if d.tracks.is_empty() {
        items(Some(res), 100).into_iter().for_each(|i| add_track(&mut d, i));
    }
    // (12-12 item 3, upstream Prism B1A2: an artist's or channel's subscribe button, and whether it is on)
    if let Some(b) = find(res, "subscribeButtonRenderer") {
        let id = b.text("channelId");
        d.channel_id = if id.is_empty() && browse_id.starts_with("UC") {
            browse_id.into()
        } else {
            id
        };
        d.subscribed = (!d.channel_id.is_empty()).then(|| b.bool("subscribed", false));
        d.subscribers = text(b.child("longSubscriberCountText"));
    }
    if kind == Kind::Album {
        d.plays = plays(res, &d.tracks);
    }
    d
}

/// The songs of `part`, a page of the album's list, that `d` has not yet, with what the page says of them.
pub(super) fn more_tracks(d: &mut Detail, part: &Value) {
    let had = d.tracks.len();
    items(Some(part), usize::MAX).into_iter().for_each(|i| add_track(d, i));
    let new = plays(part, &d.tracks[had..]);
    if !new.is_empty() || !d.plays.is_empty() {
        d.plays.resize(had, String::new());
        d.plays.extend(new);
        d.plays.resize(d.tracks.len(), String::new());
    }
}

/// How often each of [tracks] was played: the text of its row after the title and the artist.
fn plays(res: &Value, tracks: &[Item]) -> Vec<String> {
    let rows = rows_of(res);
    let of = |t: &Item| {
        let row = rows.iter().find(|r| video_id_in(r) == t.id)?;
        row.array("flexColumns")?.get(2).map(|c| text(Some(c)))
    };
    let all: Vec<String> = tracks.iter().map(|t| of(t).unwrap_or_default()).collect();
    if all.iter().all(String::is_empty) {
        Vec::new()
    } else {
        all
    }
}

fn read_header(d: &mut Detail, h: &Value) {
    let title = text(h.child("title"));
    if !title.is_empty() {
        d.title = title;
    }
    let sub = text(h.child("subtitle"));
    let strap = text(h.child("straplineTextOne"));
    let artist = ["straplineTextOne", "subtitle"]
        .iter()
        .find_map(|k| artist_id_in_runs(h.child(k)));
    d.artist_id = artist.map(|id| normalize_artist_id(&id)).unwrap_or_default();
    d.artist = subtitle_artist(if strap.is_empty() { &sub } else { &strap });
    d.subtitle = match (strap.is_empty(), sub.is_empty()) {
        (false, false) => format!("{strap} · {sub}"),
        (false, true) => strap,
        _ => sub,
    };
    d.meta = text(h.child("secondSubtitle"));
    if d.meta.is_empty() {
        d.meta = text(h.child("description"));
    }
    // the header's own thumbnail first: the artist's strapline picture never replaces an album cover
    let mut image = direct_thumb(h.child("thumbnail"));
    if image.is_empty() && d.kind == Kind::Artist {
        image = direct_thumb(h.child("foregroundThumbnail"));
    }
    if image.is_empty() {
        image = best_thumb(h, "");
    }
    if !image.ends_with("/hqdefault.jpg") {
        d.image = image;
    }
    if d.kind != Kind::Playlist {
        // (an album's is a shelf of its own inside the header)
        let about = h.child("description");
        let shelf = about.and_then(|a| a.child("musicDescriptionShelfRenderer"));
        d.about = text(shelf.and_then(|s| s.child("description")).or(about));
        d.listeners = text(h.child("monthlyListenerCount"));
    }
    if d.kind == Kind::Album {
        let lists = collect(h, "watchPlaylistEndpoint");
        let lists = lists.iter().map(|w| w.text("playlistId"));
        d.list_id = lists.into_iter().find(|id| id.starts_with("OLAK")).unwrap_or_default();
        let kept = collect(h, "toggleButtonRenderer");
        let kept = kept
            .iter()
            .find(|b| text_at(b, &["defaultIcon"], "iconType") == "BOOKMARK_BORDER");
        d.saved = kept.map(|b| b.bool("isToggled", false));
    }
}

/// A song of the page [d] with what its row leaves to the page: the artist, and on an album the album and its cover.
fn decorated(d: &Detail, mut i: Item) -> Item {
    if i.artist.is_empty() {
        i.artist = d.artist.clone();
    }
    if i.artist_id.is_empty() {
        i.artist_id = d.artist_id.clone();
    }
    if d.kind == Kind::Album {
        if i.album.is_empty() {
            i.album = d.title.clone();
        }
        if i.album_id.is_empty() {
            i.album_id = d.browse_id.clone();
        }
        if !d.image.is_empty() && (i.thumb.is_empty() || i.thumb.contains("i.ytimg.com/vi/")) {
            i.thumb = d.image.clone();
        }
    }
    i
}

fn add_track(d: &mut Detail, i: Item) {
    if i.playable() {
        let i = decorated(d, i);
        add_new(&mut d.tracks, i);
    }
}

// ---- for the self test

/// An answer's shape: each shelf's title with its rows, and how many list rows carry no video id (rows YouTube Music shows
/// and does not let play). Titles are YouTube Music's own shelf names, never the search.
pub fn shape(res: &Value) -> String {
    let cards = collect(res, "musicCardShelfRenderer").len();
    let shelves: Vec<String> = collect(res, "musicShelfRenderer")
        .iter()
        .map(|s| {
            let n = s.array("contents").map_or(0, <[Value]>::len);
            format!("{} {n}", take(&text(s.child("title")), 16))
        })
        .collect();
    let rows = rows_of(res);
    let page = |r: &Value| r.child("navigationEndpoint").map(browse_id_in).unwrap_or_default();
    let bare = rows
        .iter()
        .filter(|r| video_id_in(r).is_empty() && page(r).is_empty())
        .count();
    let (shelves, rows) = (shelves.join(", "), rows.len());
    format!("{cards} card, shelves [{shelves}], {rows} rows ({bare} without an id)")
}

/// Every list row of an answer, in its order.
pub fn rows_of(res: &Value) -> Vec<&Value> {
    collect(res, "musicResponsiveListItemRenderer")
}

/// One list row as it came: its title and subtitle (YouTube Music's own words), where the row itself and its title lead
/// (browse with the page type, watch, or nothing), whether it names a video (playlistItemData, the play button), its display
/// policy and video type, and what [`list_item`] makes of it.
pub fn row_shape(row: &Value) -> String {
    let nav = |n: Option<&Value>| {
        let Some(n) = n else { return "none".to_string() };
        if n.has("browseEndpoint") {
            let of = n.child("browseEndpoint").map(page_type).unwrap_or_default();
            let of = of.strip_prefix("MUSIC_PAGE_TYPE_").unwrap_or(&of);
            return format!("browse {}", if of.is_empty() { "?" } else { of });
        }
        for (k, said) in [("watchEndpoint", "watch"), ("watchPlaylistEndpoint", "watchPlaylist")] {
            if n.has(k) {
                return said.into();
            }
        }
        n.entries().first().map_or("none", |(k, _)| k).to_string()
    };
    let named = |name: &str, s: String, prefix: &str| {
        let s = s.strip_prefix(prefix).unwrap_or(&s);
        if s.is_empty() {
            String::new()
        } else {
            format!(", {name} {s}")
        }
    };
    let cols = row.array("flexColumns");
    let id = text_at(row, &["playlistItemData"], "videoId");
    let made = match list_item(row) {
        None => "left out".to_string(),
        Some(i) if i.playable() => i.kind.name().to_string(),
        Some(i) => format!("{} (not playable)", i.kind.name()),
    };
    format!(
        "'{}' / '{}' row {}, title {}, item id {}, play {}{}{} -> {made}",
        take(&text(nth(cols, 0)), 28),
        take(&text(nth(cols, 1)), 36),
        nav(row.child("navigationEndpoint")),
        nav(first_run_nav(nth(cols, 0))),
        if id.is_empty() { "no" } else { "yes" },
        nav(play_button(row)),
        named(
            "policy",
            row.text("musicItemRendererDisplayPolicy"),
            "MUSIC_ITEM_RENDERER_DISPLAY_POLICY_"
        ),
        named("type", video_type_in(row), "MUSIC_VIDEO_TYPE_"),
    )
}
