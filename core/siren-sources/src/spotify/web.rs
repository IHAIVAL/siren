//! The developer API's catalogue paths as the web player's own (pathfinder) queries, and their answers back in the
//! developer API's shape. The queries run inside the web player's page, which is the app's; here is only what is asked
//! and how it is read. Shapes read from open.spotify.com on CI, 2026-12-02.
//!
//! Covered: `/artists/{id}` (profile) with its `top-tracks`, `related-artists`, `albums` and Siren's own `overview`;
//! `/albums/{id}` and its `tracks`; `/playlists/{id}` and its `items` or `tracks`; `/search`; and, signed in to the web
//! player only, `/me/tracks`, `/me/playlists`, `/me/albums`, `/me/following?type=artist` and Siren's own `/me/home` (what
//! its home puts forward) and `/me/made` (its page of what is made for the listener). No query is known for a song.

use super::{encode_part, param, with};
use siren_text::json::{self, Object, Value};
use siren_text::regex::Regex;
use siren_text::{len, number, re, take, trim, web::Uri};
use std::collections::HashMap;
use std::sync::{LazyLock, Mutex, MutexGuard, PoisonError};

const API: &str = "https://api.spotify.com/v1";

/// The queries' names (hashes) seen on 2026-12-02; the page's own newer ones replace them. The library's were never seen
/// signed in: they are learned.
pub const DEFAULT_HASHES: [(&str, &str); 10] = [
    (
        "queryArtistOverview",
        "eafb1620d783ece118e72fbfede2b0064483e029d3c1aafafa1c2de0e25a89e7",
    ),
    (
        "queryArtistDiscographyAll",
        "5e07d323febb57b4a56a42abbf781490e58764aa45feb6e3dc0591564fc56599",
    ),
    (
        "getAlbum",
        "0b6ce3511e1b02e4a40fa95440f992acbe85080eb308af9194322d708fc1914f",
    ),
    (
        "queryAlbumTracks",
        "0b6ce3511e1b02e4a40fa95440f992acbe85080eb308af9194322d708fc1914f",
    ),
    (
        "searchDesktop",
        "dd4baf2c2759133c5422531bda654eadd8363589991778e0496abb8b9d9a40bc",
    ),
    (
        "searchAlbums",
        "202cb3305e31e5a0767ba7925f28bd728cf8f8b0217e6da43909056071cd70e9",
    ),
    (
        "searchTracks",
        "b02683192a98dde7966b5e6655a79eeb62713eab703eda9902c932818dd52751",
    ),
    // (docs/CANVAS_PLAN.md G1: the value two other clients carried in 2026-01)
    (
        "canvas",
        "575138ab27cd5c1b3e54da54d0a7cc8d85485402de26340c2145f0f6bb5e7a9f",
    ),
    (
        "fetchPlaylist",
        "21ea11a6ac75a5f3e01fd365d29c18e0a4a8b7dc09f89bbb5d73910190c6acaf",
    ),
    (
        "home",
        "e8cedfc1aa7cc8bad7a83a3f39456164fbca7eb92dd626640a5910991ec898c0",
    ),
];

/// Why an answer can't be read.
#[derive(Clone, Debug, PartialEq)]
pub struct Unread(pub String);

pub type Read = Result<Value, Unread>;

fn none<T>(what: &str) -> Result<T, Unread> {
    Err(Unread(format!("no {what}")))
}

// ---- Canvas

/// What the `canvas` query said for a song. [`url`](Self::url): its looping clip (https, an .mp4); None: the song has none
/// (no canvas, a still picture, or a clip given by file id alone).
#[derive(Clone, Debug, Default, PartialEq)]
pub struct CanvasAnswer {
    pub url: Option<String>,
    pub kind: String,
    pub file_id: String,
    pub raw: String,
}

static CANVAS_URI: LazyLock<Regex> = LazyLock::new(|| re("^spotify:track:[A-Za-z0-9]{22}$"));

pub fn is_canvas_uri(uri: &str) -> bool {
    CANVAS_URI.is_match(uri)
}

/// The `canvas` query's answer; None when it is no answer at all (an error, no such field: asked again later). Only a
/// canvas that is there and null means that the song has none.
pub fn canvas_answer(text: &str) -> Option<CanvasAnswer> {
    let o = json::object(text).ok()?;
    let track = o.child("data")?.child("trackUnion")?;
    if !track.has("canvas") {
        return None;
    }
    let Some(c) = track.child("canvas") else {
        return Some(CanvasAnswer::default());
    };
    let raw = match c.get("url") {
        Some(Value::Null) => String::new(),
        _ => c.text("url"),
    };
    Some(CanvasAnswer {
        url: is_clip(&raw).then(|| raw.clone()),
        kind: c.text("type"),
        file_id: c.text("fileId"),
        raw,
    })
}

fn is_clip(url: &str) -> bool {
    Uri::parse(url).is_some_and(|u| {
        u.scheme.is_some_and(|s| s.eq_ignore_ascii_case("https"))
            && u.host.is_some_and(|h| !h.is_empty())
            && u.raw_path.is_some_and(|p| p.to_lowercase().ends_with(".mp4"))
    })
}

/// The hash, where the web player's own scripts name it (`"canvas","query","<64 hex>"`). The page runs the same.
pub const CANVAS_HASH: &str = r#"["']canvas["']\s*,\s*["']query["']\s*,\s*["']([0-9a-f]{64})["']"#;

static CANVAS_HASH_RE: LazyLock<Regex> = LazyLock::new(|| re(CANVAS_HASH));

/// The `canvas` query's hash where the web player's own scripts name it.
pub fn canvas_hash(script: &str) -> Option<&str> {
    Some(CANVAS_HASH_RE.captures(script)?.get(1)?.as_str())
}

// ---- what is asked

/// `vars` are always sent; `defaults` only fill in when the page has not run this query yet (otherwise its own last
/// variables do). `learn`: where the page runs it itself.
#[derive(Clone, Debug)]
pub struct Query {
    pub op: &'static str,
    pub vars: Value,
    pub learn: String,
    pub defaults: Option<Value>,
}

type Make = Box<dyn Fn(&[Value]) -> Read + Send + Sync>;

/// `sign_in`: it needs the user's own session (their library).
pub struct Plan {
    pub queries: Vec<Query>,
    pub sign_in: bool,
    make: Make,
}

impl Plan {
    fn new(queries: Vec<Query>, make: impl Fn(&[Value]) -> Read + Send + Sync + 'static) -> Option<Plan> {
        Some(Plan {
            queries,
            sign_in: false,
            make: Box::new(make),
        })
    }

    fn library(query: Query, make: impl Fn(&[Value]) -> Read + Send + Sync + 'static) -> Option<Plan> {
        let plan = Plan::new(vec![query], make)?;
        Some(Plan { sign_in: true, ..plan })
    }

    /// The queries' answers as the developer API would give this path's. The first is enough: another only adds a name.
    pub fn build(&self, answers: &[Value]) -> Read {
        if answers.is_empty() {
            return none("answer");
        }
        (self.make)(answers)
    }
}

fn query(op: &'static str, vars: Object, learn: String) -> Query {
    Query {
        op,
        vars: vars.into(),
        learn,
        defaults: None,
    }
}

/// Artists' names seen in answers, so that a release page (which names no artist) can name its own.
static ARTIST_NAMES: LazyLock<Mutex<HashMap<String, String>>> = LazyLock::new(Mutex::default);

fn artist_names() -> MutexGuard<'static, HashMap<String, String>> {
    ARTIST_NAMES.lock().unwrap_or_else(PoisonError::into_inner)
}

static ID: LazyLock<Regex> = LazyLock::new(|| re("^[A-Za-z0-9]{22}$"));

/// The kinds of an artist's own releases; what they appear on comes from the profile.
pub const OWN_KINDS: [&str; 3] = ["album", "single", "compilation"];

/// What the web player is asked for a developer-API `path` (or a page's whole "next" address); None: it can't answer it.
pub fn plan(path: &str) -> Option<Plan> {
    let path = path.strip_prefix(API).unwrap_or(path);
    let p = path.split('?').next().unwrap_or(path);
    let number = |name: &str, or: i32| {
        let n = param(path, name).and_then(|v| number::long(&v));
        n.and_then(|n| i32::try_from(n).ok()).unwrap_or(or)
    };
    let limit = |or: i32, most: i32| number("limit", or).clamp(1, most);
    let offset = number("offset", 0).max(0);
    let seg: Vec<&str> = p.trim_matches('/').split('/').collect();
    match seg[..] {
        ["artists", id, ref rest @ ..] if ID.is_match(id) => {
            let overview = query(
                "queryArtistOverview",
                Object::new()
                    .put("uri", format!("spotify:artist:{id}"))
                    .put("locale", "")
                    .put("preReleaseV2", false)
                    .put("includeMusicVideoPreviews", false),
                format!("/artist/{id}"),
            );
            match rest.first().copied().unwrap_or_default() {
                "" => Plan::new(vec![overview], |a| artist(&a[0])),
                "top-tracks" => Plan::new(vec![overview], |a| top_tracks(&a[0])),
                "related-artists" => Plan::new(vec![overview], |a| related(&a[0])),
                "overview" => Plan::new(vec![overview], |a| self::overview(&a[0])),
                "albums" => {
                    let groups = param(path, "include_groups").unwrap_or_else(|| "album,single".into());
                    let kinds: Vec<&'static str> = OWN_KINDS
                        .into_iter()
                        .filter(|k| groups.split(',').any(|g| trim(g) == *k))
                        .collect();
                    let limit = limit(20, 50);
                    if kinds.is_empty() {
                        return Plan::new(vec![overview], move |a| appears_on(&a[0], limit, offset));
                    }
                    // (the query has every kind of release in one list, newest first. One kind alone is looked for in the
                    // newest 50, where the page asked would hold only what the other kinds left of it.)
                    let wide = !(kinds.contains(&"album") && kinds.contains(&"single"));
                    let all = query(
                        "queryArtistDiscographyAll",
                        Object::new()
                            .put("uri", format!("spotify:artist:{id}"))
                            .put("offset", if wide { 0 } else { offset })
                            .put("limit", if wide { 50 } else { limit })
                            .put("order", "DATE_DESC"),
                        format!("/artist/{id}/discography/all"),
                    );
                    let queries = if artist_names().contains_key(id) {
                        vec![all]
                    } else {
                        vec![all, overview]
                    };
                    let id = id.to_owned();
                    Plan::new(queries, move |a| releases(a, &id, limit, offset, &kinds, wide))
                }
                _ => None,
            }
        }
        ["albums", id] if ID.is_match(id) => {
            let vars = Object::new()
                .put("uri", format!("spotify:album:{id}"))
                .put("locale", "")
                .put("offset", 0)
                .put("limit", 50);
            let id = id.to_owned();
            Plan::new(vec![query("getAlbum", vars, format!("/album/{id}"))], move |a| {
                album(&a[0], &id)
            })
        }
        ["albums", id, "tracks"] if ID.is_match(id) => {
            let limit = limit(20, 50);
            let vars = Object::new()
                .put("uri", format!("spotify:album:{id}"))
                .put("offset", offset)
                .put("limit", limit);
            Plan::new(
                vec![query("queryAlbumTracks", vars, format!("/album/{id}"))],
                move |a| album_tracks(&a[0], limit, offset),
            )
        }
        ["playlists", id, ref rest @ ..] if ID.is_match(id) => {
            let limit = limit(if rest.is_empty() { 50 } else { 100 }, 100);
            let vars = Object::new()
                .put("uri", format!("spotify:playlist:{id}"))
                .put("offset", offset)
                .put("limit", limit);
            let content = Query {
                defaults: Some(Object::new().put("enableWatchFeedEntrypoint", false).into()),
                ..query("fetchPlaylist", vars, format!("/playlist/{id}"))
            };
            match rest {
                [] => {
                    let id = id.to_owned();
                    Plan::new(vec![content], move |a| playlist(&a[0], &id, limit, offset))
                }
                [part @ ("items" | "tracks")] => {
                    let base = format!("/playlists/{id}/{part}");
                    Plan::new(vec![content], move |a| playlist_items(&a[0], limit, offset, &base))
                }
                _ => None,
            }
        }
        // (Siren's own: the page asks this itself as it opens, so its own variables are there nearly always)
        ["me", "home"] => {
            let defaults = Object::new()
                .put("includeHomeChapterVideoCards", false)
                .put("homeEndUserIntegration", "INTEGRATION_WEB_PLAYER")
                .put("timeZone", "UTC")
                .put("sp_t", "")
                .put("facet", "")
                .put("sectionItemsLimit", 10)
                .put("includeEpisodeContentRatingsV2", true);
            let asked = Query {
                defaults: Some(defaults.into()),
                ..query("home", Object::new(), "/".into())
            };
            Plan::library(asked, |a| home(&a[0]))
        }
        // (Siren's own too: the home carries only some of what is made for the listener, this page all of it. Its query was
        // never seen: the name and the variables are guesses, the hash is learned where the page asks it)
        ["me", "made"] => {
            let page = |limit: i32| Object::new().put("offset", 0).put("limit", limit);
            let vars = Object::new()
                .put("uri", format!("spotify:page:{MADE_FOR_YOU}"))
                .put("pagePagination", page(10))
                .put("sectionPagination", page(20));
            let asked = query("browsePage", vars, format!("/genre/{MADE_FOR_YOU}"));
            Plan::library(asked, |a| made_for_you(&a[0]))
        }
        // (a question about some songs or artists by id, or a cursor page, stays with the developer API)
        ["me", _] if param(path, "ids").is_some() || param(path, "after").is_some() => None,
        ["me", list] => {
            let limit = limit(20, 50);
            let page = move |a: &[Value], kind: &str, base: &str| library_page(&a[0], kind, limit, offset, base);
            match list {
                "tracks" => {
                    let vars = Object::new().put("offset", offset).put("limit", limit);
                    let liked = query("fetchLibraryTracks", vars, "/collection/tracks".into());
                    Plan::library(liked, move |a| library_tracks(&a[0], limit, offset))
                }
                "playlists" => Plan::library(library("Playlists", limit, offset), move |a| {
                    page(a, "playlist", "/me/playlists")
                }),
                "albums" => Plan::library(library("Albums", limit, offset), move |a| {
                    page(a, "album", "/me/albums")
                }),
                "following" if param(path, "type").as_deref() == Some("artist") => {
                    Plan::library(library("Artists", limit, offset), move |a| {
                        let artists = page(a, "artist", "/me/following?type=artist")?;
                        Ok(Object::new().put("artists", artists).into())
                    })
                }
                _ => None,
            }
        }
        _ if p == "/search" => {
            let term = search_term(&param(path, "q")?);
            if term.is_empty() {
                return None;
            }
            let types = param(path, "type").unwrap_or_else(|| "track".into());
            let types: Vec<String> = types.split(',').map(|t| trim(t).to_owned()).collect();
            let limit = limit(10, 50);
            let learn = format!("/search/{}", encode_part(&term));
            let vars = Object::new()
                .put("searchTerm", term)
                .put("offset", offset)
                .put("limit", limit)
                .put("numberOfTopResults", 5)
                .put("includeAudiobooks", types.iter().any(|t| t == "audiobook"))
                .put("includePreReleases", false)
                .put("includeAlbumPreReleases", false)
                .put("includeAuthors", false)
                .put("includeEpisodeContentRatingsV2", false);
            let only = |kind: &str| types.iter().all(|t| t == kind);
            let asked = if only("album") {
                query("searchAlbums", vars, format!("{learn}/albums"))
            } else if only("track") {
                query("searchTracks", vars, format!("{learn}/tracks"))
            } else {
                let vars = vars
                    .put("includeArtistHasConcertsField", false)
                    .put("sectionFilters", Value::Array(vec!["GENERIC".into()]));
                query("searchDesktop", vars, learn)
            };
            Plan::new(vec![asked], move |a| {
                search(&a[0], &types.iter().map(|t| &**t).collect::<Vec<_>>(), limit, offset)
            })
        }
        _ => None,
    }
}

static FIELD: LazyLock<Regex> = LazyLock::new(|| re(r"\b(track|artist|album|year|genre|tag):"));
static SPACES: LazyLock<Regex> = LazyLock::new(|| re(r"\s+"));

/// `track:"X" artist:Y` (the developer API's field filters) as the plain words that the web player's search takes.
pub fn search_term(q: &str) -> String {
    let words = FIELD.replace_all(q, " ").replace('"', " ");
    trim(&SPACES.replace_all(&words, " ")).to_owned()
}

/// The sidebar's library list, one kind at a time, flat (no folders).
fn library(filter: &str, limit: i32, offset: i32) -> Query {
    let vars = Object::new()
        .put("filters", Value::Array(vec![filter.into()]))
        .put("textFilter", "")
        .put("limit", limit)
        .put("offset", offset)
        .put("folderUri", Value::Null)
        .put("flatten", true)
        .put("expandedFolders", Value::Array(vec![]));
    let defaults = Object::new()
        .put("order", Value::Null)
        .put(
            "features",
            Value::Array(vec!["LIKED_SONGS".into(), "YOUR_EPISODES".into()]),
        )
        .put("includeFoldersWhenFlattening", false);
    Query {
        defaults: Some(defaults.into()),
        ..query("libraryV3", vars, "/collection/playlists".into())
    }
}

// ---- the shapes

fn id_of(uri: &str) -> &str {
    uri.rsplit(':').next().unwrap_or(uri)
}

/// Its `id`, or the one at the end of its `uri`.
fn own_id(o: &Value) -> String {
    let id = o.text("id");
    if id.is_empty() {
        id_of(&o.text("uri")).to_owned()
    } else {
        id
    }
}

/// The objects of the list `name` of `o`.
fn rows<'a>(o: Option<&'a Value>, name: &str) -> impl Iterator<Item = &'a Value> {
    let list = o.and_then(|o| o.array(name)).unwrap_or_default();
    list.iter().filter(|v| v.is_object())
}

/// How many rows the page `list` has, whatever is in them.
fn read_in(list: &Value) -> usize {
    list.array("items").unwrap_or_default().len()
}

fn count(o: &Value, name: &str, or: usize) -> i32 {
    o.int(name, or as i32)
}

/// Its `sources` as the developer API's `images`, widest first.
fn images(o: Option<&Value>) -> Value {
    let mut l: Vec<&Value> = rows(o, "sources").collect();
    l.sort_by_key(|s| std::cmp::Reverse(s.int("width", 0)));
    let one = |s: &Value| {
        Object::new()
            .put("url", s.text("url"))
            .put("width", s.int("width", 0))
            .put("height", s.int("height", 0))
            .into()
    };
    Value::Array(l.into_iter().map(one).collect())
}

fn cover(o: &Value) -> Value {
    images(o.child("coverArt"))
}

fn avatar(o: &Value) -> Value {
    images(o.child("visuals").and_then(|v| v.child("avatarImage")))
}

fn profile_name(o: &Value) -> String {
    o.child("profile").map(|p| p.text("name")).unwrap_or_default()
}

fn artist_ref(a: &Value) -> Object {
    let (id, name) = (own_id(a), profile_name(a));
    if !id.is_empty() && !name.is_empty() {
        artist_names().insert(id.clone(), name.clone());
    }
    Object::new()
        .put("id", id)
        .put("name", name)
        .put("uri", a.text("uri"))
        .put("type", "artist")
}

fn artist_refs(o: Option<&Value>) -> Value {
    Value::Array(rows(o, "items").map(|a| artist_ref(a).into()).collect())
}

/// The developer API's album_type (an EP is a single there).
fn album_type(kind: &str) -> &'static str {
    match &*kind.to_uppercase() {
        "SINGLE" | "EP" => "single",
        "COMPILATION" => "compilation",
        _ => "album",
    }
}

fn released(a: Object, date: Option<&Value>, precision: Option<&str>) -> Object {
    let Some(d) = date else { return a };
    let iso = d.text("isoString");
    let precision = precision.map_or_else(|| d.text("precision").to_lowercase(), str::to_owned);
    let (date, precision) = match len(&iso) {
        10.. if precision == "day" => (take(&iso, 10).to_owned(), "day"),
        7.. if precision == "month" => (take(&iso, 7).to_owned(), "month"),
        _ if d.has("year") => (d.int("year", 0).to_string(), "year"),
        4.. => (take(&iso, 4).to_owned(), "year"),
        _ => return a,
    };
    a.put("release_date", date).put("release_date_precision", precision)
}

/// A release (discography, search, appears-on) as a simplified album.
fn album_of(r: &Value, owner: Option<&Value>, group: Option<&str>) -> Value {
    let kind = album_type(&r.text("type"));
    let a = Object::new()
        .put("id", own_id(r))
        .put("name", r.text("name"))
        .put("uri", r.text("uri"))
        .put("type", "album")
        .put("images", cover(r))
        .put("album_type", kind)
        .put("album_group", group.unwrap_or(kind));
    let a = released(a, r.child("date"), None);
    let artists = Some(artist_refs(r.child("artists"))).filter(|l| !l.items().is_empty());
    a.put_some("total_tracks", r.child("tracks").map(|t| t.int("totalCount", 0)))
        .put(
            "artists",
            artists.or_else(|| owner.cloned()).unwrap_or(Value::Array(vec![])),
        )
        .into()
}

fn duration(o: &Value, name: &str) -> i64 {
    o.child(name).map_or(0, |d| d.long("totalMilliseconds", 0))
}

fn track_of(t: &Value, album: Option<&Value>) -> Value {
    let explicit = t.child("contentRating").is_some_and(|c| c.text("label") == "EXPLICIT");
    let own_album = || {
        let ab = t.child("albumOfTrack")?;
        Some(
            Object::new()
                .put("id", own_id(ab))
                .put("name", ab.text("name"))
                .put("uri", ab.text("uri"))
                .put("type", "album")
                .put("images", cover(ab))
                .into(),
        )
    };
    // (only when the web player says: a row without it says nothing, siren-play's list.rs)
    let playable = t
        .child("playability")
        .filter(|p| p.has("playable"))
        .map(|p| p.bool("playable", true));
    let place = |name: &str| t.has(name).then(|| t.int(name, 0));
    Object::new()
        .put("id", own_id(t))
        .put("name", t.text("name"))
        .put("uri", t.text("uri"))
        .put("type", "track")
        .put("duration_ms", duration(t, "duration"))
        .put("explicit", explicit)
        .put("artists", artist_refs(t.child("artists")))
        .put_some("is_playable", playable)
        .put_some("track_number", place("trackNumber"))
        .put_some("disc_number", place("discNumber"))
        .put_some("album", album.cloned().or_else(own_album))
        .into()
}

fn data<'a>(o: &'a Value, name: &str) -> Result<&'a Value, Unread> {
    o.child("data")
        .and_then(|d| d.child(name))
        .map_or_else(|| none(name), Ok)
}

pub fn artist(o: &Value) -> Read {
    let a = data(o, "artistUnion")?;
    let (id, name) = (own_id(a), profile_name(a));
    if name.is_empty() {
        return none("artist");
    }
    artist_names().insert(id.clone(), name.clone());
    let followers = a.child("stats").map_or(0, |s| s.long("followers", 0));
    Ok(Object::new()
        .put("id", id)
        .put("name", name)
        .put("uri", a.text("uri"))
        .put("type", "artist")
        .put("images", avatar(a))
        .put("followers", Object::new().put("total", followers))
        .put("genres", Value::Array(vec![]))
        .into())
}

fn top_songs(o: &Value) -> Result<Value, Unread> {
    let top = data(o, "artistUnion")?
        .child("discography")
        .and_then(|d| d.child("topTracks"));
    let songs = rows(top, "items").filter_map(|i| i.child("track"));
    Ok(Value::Array(songs.map(|t| track_of(t, None)).collect()))
}

pub fn top_tracks(o: &Value) -> Read {
    Ok(Object::new().put("tracks", top_songs(o)?).into())
}

fn related_artists(o: &Value) -> Result<Value, Unread> {
    let like = data(o, "artistUnion")?
        .child("relatedContent")
        .and_then(|r| r.child("relatedArtists"));
    let one = |a: &Value| artist_ref(a).put("images", avatar(a)).into();
    Ok(Value::Array(rows(like, "items").map(one).collect()))
}

pub fn related(o: &Value) -> Read {
    Ok(Object::new().put("artists", related_artists(o)?).into())
}

/// Everything the artist page reads from the profile in one answer: `tracks` (their real top songs, which the developer
/// API no longer gives), `artists` (fans also like) and `about` (biography as Spotify's HTML, monthly listeners,
/// followers, world rank, top cities).
pub fn overview(o: &Value) -> Read {
    let a = data(o, "artistUnion")?;
    artist(o)?;
    let biography = a
        .child("profile")
        .and_then(|p| p.child("biography"))
        .map(|b| b.text("text"));
    let mut about = Object::new().put_some("biography", biography.filter(|b| !siren_text::is_blank(b)));
    if let Some(st) = a.child("stats") {
        let many = |name: &str| st.has(name).then(|| st.long(name, 0));
        let rank = st.int("worldRank", 0);
        let cities: Vec<Value> = rows(st.child("topCities"), "items")
            .filter(|c| !c.text("city").is_empty())
            .map(|c| {
                Object::new()
                    .put("city", c.text("city"))
                    .put("country", c.text("country"))
                    .put("listeners", c.long("numberOfListeners", 0))
                    .into()
            })
            .collect();
        about = about
            .put_some("monthly_listeners", many("monthlyListeners"))
            .put_some("followers", many("followers"))
            .put_if(rank > 0, "world_rank", rank)
            .put_if(!cities.is_empty(), "top_cities", Value::Array(cities));
    }
    Ok(Object::new()
        .put("tracks", top_songs(o)?)
        .put("artists", related_artists(o)?)
        .put("about", about)
        .into())
}

static RADIO: LazyLock<Regex> = LazyLock::new(|| re("spotify:playlist:([A-Za-z0-9]{22})"));

/// The playlist that a song's or artist's radio answer names, anywhere in it.
pub fn radio_id(text: &str) -> Option<&str> {
    Some(RADIO.captures(text)?.get(1)?.as_str())
}

/// The releases of a list whose rows each hold some.
fn all_releases(list: Option<&Value>) -> impl Iterator<Item = &Value> {
    rows(list, "items").flat_map(|i| rows(i.child("releases"), "items"))
}

/// The rows of `all` from `offset`, `limit` at most.
fn cut(all: Vec<Value>, limit: i32, offset: i32) -> Vec<Value> {
    all.into_iter().skip(offset as usize).take(limit as usize).collect()
}

/// One page of an artist's own releases (`answers[1]`, when there, is their profile, for the name), only the `kinds`
/// asked. `wide`: the answer is the newest 50 of every kind, and the page is cut from the kinds asked in it.
pub fn releases(answers: &[Value], artist_id: &str, limit: i32, offset: i32, kinds: &[&str], wide: bool) -> Read {
    if let Some(profile) = answers.get(1) {
        let _ = artist(profile);
    }
    let Some(first) = answers.first() else {
        return none("answer");
    };
    let Some(all) = data(first, "artistUnion")?
        .child("discography")
        .and_then(|d| d.child("all"))
    else {
        return none("discography");
    };
    let owner = Object::new()
        .put("id", artist_id)
        .put("name", artist_names().get(artist_id).cloned().unwrap_or_default())
        .put("uri", format!("spotify:artist:{artist_id}"))
        .put("type", "artist");
    let owner = Value::Array(vec![owner.into()]);
    let found: Vec<Value> = all_releases(Some(all))
        .map(|r| album_of(r, Some(&owner), None))
        .collect();
    let before = found.len();
    let found: Vec<Value> = found
        .into_iter()
        .filter(|a| kinds.contains(&&*a.text("album_group")))
        .collect();
    let left = (before - found.len()) as i32;
    if wide {
        let total = found.len() as i32;
        return Ok(page(cut(found, limit, offset), total, limit, offset));
    }
    // (every kind asked: the page is as Spotify gave it; else those of other kinds are left out of its count too)
    let total = count(all, "totalCount", all.array("items").unwrap_or_default().len());
    let total = if left == 0 {
        total
    } else {
        (total - left).max(found.len() as i32)
    };
    Ok(page(found, total, limit, offset))
}

/// The releases that the artist appears on (from their profile, first page only).
pub fn appears_on(o: &Value, limit: i32, offset: i32) -> Read {
    let list = data(o, "artistUnion")?
        .child("relatedContent")
        .and_then(|r| r.child("appearsOn"));
    let all: Vec<Value> = all_releases(list)
        .map(|r| album_of(r, None, Some("appears_on")))
        .collect();
    let total = all.len() as i32;
    Ok(page(cut(all, limit, offset), total, limit, offset))
}

/// `read`: how many rows Spotify's own page had, those among them that can't be shown and are not in `items` too: the next
/// page begins after them all.
fn page_of(items: Vec<Value>, read: usize, total: i32, limit: i32, offset: i32, next: impl Fn(i32) -> String) -> Value {
    let end = offset.saturating_add(read as i32);
    let more = end < total && read > 0;
    Object::new()
        .put("items", Value::Array(items))
        .put("total", total)
        .put("limit", limit)
        .put("offset", offset)
        .put("next", if more { next(end).into() } else { Value::Null })
        .into()
}

fn page(items: Vec<Value>, total: i32, limit: i32, offset: i32) -> Value {
    let read = items.len();
    page_of(items, read, total, limit, offset, |_| "open:next".into())
}

/// A page with the developer API's own "next" address, so that screens that follow it ask the next page (here or there).
fn page_with_next(items: Vec<Value>, read: usize, total: i32, limit: i32, offset: i32, base: &str) -> Value {
    let sep = if base.contains('?') { '&' } else { '?' };
    page_of(items, read, total, limit, offset, |end| {
        format!("{API}{base}{sep}offset={end}&limit={limit}")
    })
}

pub fn album(o: &Value, id: &str) -> Read {
    let a = data(o, "albumUnion")?;
    let name = a.text("name");
    if name.is_empty() {
        return none("album");
    }
    let uri = Some(a.text("uri")).filter(|u| !u.is_empty());
    let uri = uri.unwrap_or_else(|| format!("spotify:album:{id}"));
    let (kind, images) = (album_type(&a.text("type")), cover(a));
    let rights = rows(a.child("copyright"), "items")
        .map(|c| {
            Object::new()
                .put("text", c.text("text"))
                .put("type", c.text("type"))
                .into()
        })
        .collect();
    // the songs carry a small copy of the album (the developer API's album songs have none; screens read either)
    let small: Value = Object::new()
        .put("id", id)
        .put("name", &*name)
        .put("uri", &*uri)
        .put("type", "album")
        .put("images", images.clone())
        .put("album_type", kind)
        .into();
    let list = a.child("tracksV2");
    let songs: Vec<Value> = rows(list, "items")
        .filter_map(|i| i.child("track"))
        .map(|t| track_of(t, Some(&small)))
        .collect();
    let total = list.map_or(songs.len() as i32, |l| count(l, "totalCount", songs.len()));
    let al = Object::new()
        .put("id", id)
        .put("name", name)
        .put("uri", uri)
        .put("type", "album")
        .put("images", images)
        .put("artists", artist_refs(a.child("artists")))
        .put("label", a.text("label"))
        .put("album_type", kind)
        .put("album_group", kind);
    Ok(released(al, a.child("date"), None)
        .put("copyrights", Value::Array(rights))
        .put("total_tracks", total)
        .put("tracks", page(songs, total, 50, 0))
        .into())
}

pub fn album_tracks(o: &Value, limit: i32, offset: i32) -> Read {
    let Some(list) = data(o, "albumUnion")?.child("tracksV2") else {
        return none("tracks");
    };
    let songs: Vec<Value> = rows(Some(list), "items")
        .filter_map(|i| i.child("track"))
        .map(|t| track_of(t, None))
        .collect();
    let total = count(list, "totalCount", songs.len());
    Ok(page(songs, total, limit, offset))
}

/// Not one of the Web API's names: a search answer's top result, its uri.
pub const TOP: &str = "siren_top";

pub fn search(o: &Value, types: &[&str], limit: i32, offset: i32) -> Read {
    let s = data(o, "searchV2")?;
    // (tracks are wrapped as {item: {data: …}}, the rest as {data: …})
    let section = |name: &str, kind: &str, one: &dyn Fn(&Value) -> Value| {
        let sec = s.child(name);
        let found: Vec<Value> = rows(sec, "items")
            .filter_map(|w| {
                w.child("item")
                    .and_then(|i| i.child("data"))
                    .or_else(|| w.child("data"))
            })
            .filter(|d| d.text("__typename") == kind)
            .map(one)
            .collect();
        let total = sec.map_or(found.len() as i32, |s| count(s, "totalCount", found.len()));
        page(found, total, limit, offset)
    };
    let mut out = Object::new();
    let mut put = |kind: &str, name: &str, found: &dyn Fn() -> Value| {
        if types.contains(&kind) {
            out = std::mem::take(&mut out).put(name, found());
        }
    };
    put("track", "tracks", &|| {
        section("tracksV2", "Track", &|d| track_of(d, None))
    });
    put("artist", "artists", &|| {
        section("artists", "Artist", &|d| artist_ref(d).put("images", avatar(d)).into())
    });
    put("album", "albums", &|| {
        section("albumsV2", "Album", &|d| album_of(d, None, None))
    });
    put("playlist", "playlists", &|| {
        section("playlists", "Playlist", &|d| {
            let owner = d.child("ownerV2").and_then(|o| o.child("data"));
            let said = |name: &str| owner.map(|o| o.text(name)).unwrap_or_default();
            named(d, "playlist")
                .put("description", d.text("description"))
                .put("images", first_image(d))
                .put(
                    "owner",
                    Object::new()
                        .put("id", said("username"))
                        .put("display_name", said("name")),
                )
                .into()
        })
    });
    put("show", "shows", &|| {
        section("podcasts", "Podcast", &|d| {
            let publisher = d.child("publisher").map(|p| p.text("name")).unwrap_or_default();
            named(d, "show")
                .put("publisher", publisher)
                .put("images", cover(d))
                .into()
        })
    });
    put("episode", "episodes", &|| section("episodes", "Episode", &episode));
    // (the web player names an audiobook spotify:show:<id>; the developer API's id is the same, as an audiobook)
    put("audiobook", "audiobooks", &|| {
        section("audiobooks", "Audiobook", &|d| {
            let uri = d.text("uri");
            let id = id_of(&uri);
            let authors = rows(Some(d), "authorsV2")
                .map(|a| a.text("name"))
                .filter(|n| !n.is_empty());
            Object::new()
                .put("id", id)
                .put("name", d.text("name"))
                .put("uri", format!("spotify:audiobook:{id}"))
                .put("type", "audiobook")
                .put(
                    "authors",
                    Value::Array(authors.map(|n| Object::new().put("name", n).into()).collect()),
                )
                .put("images", cover(d))
                .into()
        })
    });
    let top = s
        .child("topResultsV2")
        .and_then(|t| t.array("itemsV2")?.first()?.child("item")?.child("data"))
        .map(|d| d.text("uri"));
    Ok(out.put_some(TOP, top.filter(|u| !u.is_empty())).into())
}

/// Its id (from its uri), name, uri and `kind`.
fn named(d: &Value, kind: &str) -> Object {
    let uri = d.text("uri");
    Object::new()
        .put("id", id_of(&uri))
        .put("name", d.text("name"))
        .put("uri", &*uri)
        .put("type", kind)
}

fn first_image(d: &Value) -> Value {
    let first = d.child("images").and_then(|i| i.array("items")?.first());
    images(first.filter(|i| i.is_object()))
}

fn episode(d: &Value) -> Value {
    let e = named(d, "episode")
        .put("duration_ms", duration(d, "duration"))
        .put("images", cover(d));
    let show = d.child("podcastV2").and_then(|p| p.child("data"));
    let show = show.filter(|s| s.text("__typename") == "Podcast");
    let place = d.child("playedState").map(|p| {
        Object::new()
            .put("resume_position_ms", p.long("playPositionMilliseconds", 0))
            .put("fully_played", p.text("state") == "COMPLETED")
    });
    released(e, d.child("releaseDate"), Some("day"))
        .put_some("show", show.map(|s| named(s, "show").put("images", cover(s))))
        .put_some("resume_point", place)
        .into()
}

// ---- the user's library (signed in), and playlists

/// `{data: …}` or a wrapper `{_uri, data: …}`: the object, with its uri from the wrapper when it has none.
fn unwrap(w: Option<&Value>) -> Option<Value> {
    let (w, d) = (w?, w?.child("data")?);
    let uri = Some(w.text("_uri")).filter(|u| !u.is_empty() && d.text("uri").is_empty());
    Some(match uri {
        Some(uri) => with(d, "uri", uri),
        None => d.clone(),
    })
}

fn added(w: &Value) -> String {
    w.child("addedAt").map(|a| a.text("isoString")).unwrap_or_default()
}

fn playlist_of(d: &Value) -> Object {
    let owner = d.child("ownerV2").and_then(|o| o.child("data"));
    let said = |name: &str| owner.map(|o| o.text(name)).unwrap_or_default();
    let (user, uri) = (said("username"), said("uri"));
    named(d, "playlist")
        .put("description", d.text("description"))
        .put("images", first_image(d))
        .put(
            "owner",
            Object::new()
                .put("id", if user.is_empty() { id_of(&uri) } else { &user })
                .put("display_name", said("name"))
                .put("type", "user")
                .put("uri", &*uri),
        )
        .put("collaborative", false)
        .put("public", Value::Null)
}

/// A song as it comes in a library or playlist (`duration` or `trackDuration`).
fn song_of(d: &Value) -> Option<Value> {
    if d.text_or("__typename", "Track") != "Track" {
        return None;
    }
    let t = match d.child("trackDuration") {
        Some(long) if !d.has("duration") => track_of(&with(d, "duration", long.clone()), None),
        _ => track_of(d, None),
    };
    (!t.text("id").is_empty()).then_some(t)
}

fn my_library<'a>(o: &'a Value, name: &str) -> Option<&'a Value> {
    o.child("data")?.child("me")?.child(name)
}

/// Liked songs (`fetchLibraryTracks`) as `/me/tracks`: `{items: [{added_at, track}]}`.
pub fn library_tracks(o: &Value, limit: i32, offset: i32) -> Read {
    let Some(lib) = my_library(o, "library").and_then(|l| l.child("tracks")) else {
        return none("library tracks");
    };
    let one = |w: &Value| {
        let song = song_of(&unwrap(w.child("track"))?)?;
        Some(Object::new().put("added_at", added(w)).put("track", song).into())
    };
    let out: Vec<Value> = rows(Some(lib), "items").filter_map(one).collect();
    let total = count(lib, "totalCount", out.len());
    let read = read_in(lib);
    Ok(page_with_next(out, read, total, limit, offset, "/me/tracks"))
}

/// One kind of the library list (`libraryV3`): playlists, albums (`{added_at, album}`) or artists.
pub fn library_page(o: &Value, kind: &str, limit: i32, offset: i32, base: &str) -> Read {
    let Some(lib) = my_library(o, "libraryV3") else {
        return none("libraryV3");
    };
    let one = |w: &Value| {
        let d = unwrap(w.child("item"))?;
        Some(match (&*d.text("__typename"), kind) {
            ("Playlist", "playlist") => playlist_of(&d).into(),
            ("Album", "album") => Object::new()
                .put("added_at", added(w))
                .put("album", album_of(&d, None, None))
                .into(),
            ("Artist", "artist") => artist_ref(&d).put("images", avatar(&d)).into(),
            _ => return None,
        })
    };
    let out: Vec<Value> = rows(Some(lib), "items").filter_map(one).collect();
    // (the list can hold rows of other kinds, such as Liked Songs: the total is the server's count)
    let end = offset.saturating_add(out.len() as i32);
    let total = count(lib, "totalCount", out.len()).max(end);
    let read = read_in(lib);
    Ok(page_with_next(out, read, total, limit, offset, base))
}

/// A playlist and its content.
fn playlist_content(o: &Value) -> Result<(&Value, &Value), Unread> {
    let pl = data(o, "playlistV2")?;
    let kind = pl.text_or("__typename", "Playlist");
    if kind != "Playlist" {
        return Err(Unread(format!("playlist {kind}")));
    }
    pl.child("content").map_or_else(|| none("content"), |c| Ok((pl, c)))
}

fn playlist_songs(content: &Value) -> Vec<Value> {
    let one = |w: &Value| {
        let song = song_of(&unwrap(w.child("itemV2"))?)?;
        Some(
            Object::new()
                .put("added_at", added(w))
                .put("track", song.clone())
                .put("item", song)
                .put("is_local", false)
                .into(),
        )
    };
    rows(Some(content), "items").filter_map(one).collect()
}

/// `/playlists/{id}`: the playlist with its first page of songs (under `items` and `tracks`, as the API has had both).
pub fn playlist(o: &Value, id: &str, limit: i32, offset: i32) -> Read {
    let (pl, content) = playlist_content(o)?;
    let out = if pl.text("uri").is_empty() {
        playlist_of(&with(pl, "uri", format!("spotify:playlist:{id}")))
    } else {
        playlist_of(pl)
    };
    let total = content.int("totalCount", 0);
    let base = format!("/playlists/{id}/items");
    let read = read_in(content);
    let page = page_with_next(playlist_songs(content), read, total, limit, offset, &base);
    Ok(out.put("items", page.clone()).put("tracks", page).into())
}

pub fn playlist_items(o: &Value, limit: i32, offset: i32, base: &str) -> Read {
    let (_, content) = playlist_content(o)?;
    let items = playlist_songs(content);
    let total = count(content, "totalCount", items.len());
    let read = read_in(content);
    Ok(page_with_next(items, read, total, limit, offset, base))
}

// ---- its home (docs/UNIFIED_GAPS_PLAN.md §4) and what it makes for the listener (docs/HOME_MIXES_PLAN.md)

/// The page "Made For You" (its id as in the web player's address, told by its users).
const MADE_FOR_YOU: &str = "0JQ5DAt0tbjZptfcdMSKl3";

/// What Spotify's own playlist is: made for the listener, made of what they have played already (On Repeat, Repeat
/// Rewind), or put forward to anyone.
#[derive(Clone, Copy, PartialEq)]
enum Put {
    Made,
    Again,
    Forward,
}

/// The `format`s of the ones that play again what was played. Not seen in an answer yet: a name that is not here is told
/// by its id.
const AGAIN: [&str; 4] = ["on-repeat", "repeat-rewind", "time-capsule", "your-top-songs"];

/// Told by its `format` where that is known and else by its id: the ones made for a listener and its editors' ones have ids
/// of their own (On Repeat and Repeat Rewind `37i9dQZF1Ep`, by what users have posted of theirs). `other`: what one that
/// neither tells is, by where it stands.
fn put_forward(d: &Value, other: Put) -> Option<Put> {
    let owner = d.child("ownerV2").and_then(|o| o.child("data"));
    let owner = owner.map(|o| o.text("uri")).unwrap_or_default();
    let (format, uri) = (d.text("format"), d.text("uri"));
    let id = id_of(&uri);
    let is = |prefixes: &[&str]| prefixes.iter().any(|p| id.starts_with(p));
    if owner != "spotify:user:spotify" && !(owner.is_empty() && is(&[super::SPOTIFYS])) {
        return None;
    }
    match &*format {
        // (a chart is the same for everyone, and has a row of its own)
        "chart" => None,
        "editorial" | "inspiredby-mix" => Some(Put::Forward),
        f if AGAIN.contains(&f) || is(&["37i9dQZF1Ep"]) => Some(Put::Again),
        _ if is(&["37i9dQZF1E", "37i9dQZEVX"]) => Some(Put::Made),
        _ => Some(other),
    }
}

/// The home's playlists (`home`): those made for the listener (`made`, `again`) and those put forward (`lists`). A kind of
/// section or playlist not known is no error.
pub fn home(o: &Value) -> Read {
    let all = data(o, "home")?
        .child("sectionContainer")
        .and_then(|c| c.child("sections"));
    let Some(all) = all else {
        return none("home sections");
    };
    Ok(put_apart(rows(Some(all), "items"), Put::Forward))
}

/// The page "Made For You" (`browsePage`), as [`home`]: whatever else than a chart or its editors' stands there is made for
/// the listener. Its answer was never seen: one without sections holds nothing, and its `shape` tells its names.
pub fn made_for_you(o: &Value) -> Read {
    let Some(data) = o.child("data") else {
        return none("data");
    };
    let sections = sections(data);
    let out = put_apart(sections.unwrap_or_default().iter(), Put::Made);
    Ok(match sections {
        Some(_) => out,
        None => with(&out, "shape", take(&skeleton(data, 5), 300)),
    })
}

/// The first list in `v` that is one of sections, wherever it stands.
fn sections(v: &Value) -> Option<&[Value]> {
    match v {
        Value::Array(a) if a.iter().any(|s| s.child("sectionItems").is_some()) => Some(a),
        Value::Array(a) => a.iter().find_map(sections),
        Value::Object(o) => o.iter().find_map(|(_, v)| sections(v)),
        _ => None,
    }
}

/// The sections' playlists by what they are ([`put_forward`]), in their order, each once. `shape`, for the self test: what
/// the sections hold, by kind and count alone, then of each one made for the listener its `format` and how its id begins.
fn put_apart<'a>(sections: impl Iterator<Item = &'a Value>, other: Put) -> Value {
    let (mut made, mut again, mut lists) = (Vec::<Value>::new(), Vec::<Value>::new(), Vec::<Value>::new());
    let (mut shape, mut ids) = (Vec::new(), Vec::new());
    for s in sections {
        let mut kinds: Vec<(String, i32)> = Vec::new();
        for i in rows(s.child("sectionItems"), "items") {
            let Some(d) = unwrap(i.child("content")) else {
                continue;
            };
            let format = d.text("format");
            let kind = trim(&[d.text("__typename"), format.clone()].join(" ")).to_owned();
            match kinds.iter_mut().find(|(k, _)| *k == kind) {
                Some((_, n)) => *n += 1,
                None => kinds.push((kind, 1)),
            }
            if d.text("__typename") != "Playlist" || d.text("name").is_empty() {
                continue;
            }
            let put = put_forward(&d, other);
            let to = match put {
                Some(Put::Made) => &mut made,
                Some(Put::Again) => &mut again,
                Some(Put::Forward) => &mut lists,
                None => continue,
            };
            let p: Value = playlist_of(&d).into();
            if to.iter().any(|x| x.text("uri") == p.text("uri")) {
                continue;
            }
            if put != Some(Put::Forward) {
                let format = if format.is_empty() { "-" } else { &format };
                ids.push(format!("{format} {}", take(&p.text("id"), 11)));
            }
            to.push(p);
        }
        let kinds: Vec<String> = kinds.iter().map(|(k, n)| format!("{k}×{n}")).collect();
        let name = s.child("data").map(|d| d.text("__typename")).unwrap_or_default();
        shape.push(format!("{name}: {}", kinds.join(", ")));
    }
    if !ids.is_empty() {
        shape.push(format!("ids: {}", ids.join(", ")));
    }
    let list = |items: Vec<Value>| Object::new().put("items", Value::Array(items));
    Object::new()
        .put("made", list(made))
        .put("again", list(again))
        .put("lists", list(lists))
        .put("shape", shape.join("; "))
        .into()
}

// ---- for the self test

/// The answer's names without its values (when an answer can't be read).
pub fn skeleton(v: &Value, depth: i32) -> String {
    match v {
        Value::Object(_) if depth <= 0 => "{…}".into(),
        Value::Object(o) => {
            let one = |(k, v): &(String, Value)| match &**k {
                "__typename" => format!("{k}={}", v.as_text()),
                _ => format!("{k}:{}", skeleton(v, depth - 1)),
            };
            format!("{{{}}}", o.iter().map(one).collect::<Vec<_>>().join(","))
        }
        Value::Array(a) => match a.first() {
            None => "[]".into(),
            Some(first) => format!("[{}×{}]", a.len(), skeleton(first, depth - 1)),
        },
        Value::Text(_) => "s".into(),
        Value::Long(_) | Value::Double(_) => "n".into(),
        Value::Bool(_) => "b".into(),
        Value::Null => "-".into(),
    }
}

/// Every list in the answer has at least one row with a name (a row, its song, album or artist): one without would show
/// as blank cards, and be kept.
pub fn is_sane(o: &Value) -> bool {
    let has_name = |r: &Value| !r.text("name").is_empty();
    let named = |r: &Value| {
        r.is_object()
            && (has_name(r)
                || ["track", "item", "album", "artist"]
                    .iter()
                    .any(|k| r.child(k).is_some_and(has_name)))
    };
    let named_list = |l: &[Value]| l.is_empty() || l.iter().any(named);
    let ok = |page: &Value| page.array("items").is_none_or(named_list);
    let lists = [
        "tracks",
        "artists",
        "albums",
        "playlists",
        "shows",
        "episodes",
        "audiobooks",
        "items",
    ];
    ok(o)
        && lists.iter().all(|k| o.child(k).is_none_or(ok))
        && o.array("tracks").or_else(|| o.array("artists")).is_none_or(named_list)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn list(id: &str, format: &str, owner: Option<&str>) -> String {
        let owner = owner.map(|o| format!(r#","ownerV2":{{"data":{{"uri":"spotify:user:{o}"}}}}"#));
        format!(
            r#"{{"content":{{"data":{{"__typename":"Playlist","name":"{id}","format":"{format}","uri":"spotify:playlist:{id}"{}}}}}}}"#,
            owner.unwrap_or_default()
        )
    }

    fn section(items: &[String]) -> String {
        let items = items.join(",");
        format!(r#"{{"data":{{"__typename":"BrowseGridSectionData"}},"sectionItems":{{"items":[{items}]}}}}"#)
    }

    fn at_home(sections: &str) -> Value {
        let o = format!(r#"{{"data":{{"home":{{"sectionContainer":{{"sections":{{"items":[{sections}]}}}}}}}}}}"#);
        home(&json::object(&o).unwrap()).unwrap()
    }

    fn ids(o: &Value, name: &str) -> Vec<String> {
        rows(o.child(name), "items").map(|p| p.text("id")).collect()
    }

    const SPOTIFY: Option<&str> = Some("spotify");
    const DAILY: &str = "37i9dQZF1E35aaaaaaaaaa";
    const WEEKLY: &str = "37i9dQZEVXcbbbbbbbbbbb";
    const REPEAT: &str = "37i9dQZF1Epccccccccccc";
    const EDITORS: &str = "37i9dQZF1DXddddddddddd";

    #[test]
    fn what_was_played_is_told_from_what_is_made() {
        let o = at_home(&section(&[
            list(DAILY, "daily-mix", SPOTIFY),
            list(REPEAT, "", SPOTIFY),
            list(WEEKLY, "a-format-of-tomorrow", SPOTIFY),
            // (its format goes before its id, and an id that is only Spotify's does without the owner)
            list("37i9dQZF1E3eeeeeeeeeee", "on-repeat", SPOTIFY),
            list("37i9dQZF1Epffffffffff1", "a-format-of-tomorrow", None),
            list(EDITORS, "editorial", SPOTIFY),
            list("37i9dQZF1DXggggggggggg", "", SPOTIFY),
            list("37i9dQZEVXhhhhhhhhhhhh", "chart", SPOTIFY),
            list("37i9dQZF1E4iiiiiiiiiii", "inspiredby-mix", SPOTIFY),
            // (someone else's, whatever it calls itself)
            list("1234567890123456789012", "on-repeat", Some("friend")),
            list("1234567890123456789013", "", None),
            list(DAILY, "daily-mix", SPOTIFY),
        ]));
        assert_eq!(ids(&o, "made"), [DAILY, WEEKLY]);
        assert_eq!(
            ids(&o, "again"),
            [REPEAT, "37i9dQZF1E3eeeeeeeeeee", "37i9dQZF1Epffffffffff1"]
        );
        let lists = [EDITORS, "37i9dQZF1DXggggggggggg", "37i9dQZF1E4iiiiiiiiiii"];
        assert_eq!(ids(&o, "lists"), lists);
        // (told in the self test, which anyone can read: no whole id)
        let shape = o.text("shape");
        assert!(
            shape.ends_with(
                "; ids: daily-mix 37i9dQZF1E3, - 37i9dQZF1Ep, a-format-of-tomorrow 37i9dQZEVXc, on-repeat 37i9dQZF1E3, \
                 a-format-of-tomorrow 37i9dQZF1Ep"
            ),
            "{shape}"
        );
    }

    #[test]
    fn the_page_made_for_you_is_asked_signed_in_and_learned_there() {
        let p = plan("/me/made").unwrap();
        assert!(p.sign_in);
        let q = &p.queries[0];
        assert_eq!((p.queries.len(), q.op), (1, "browsePage"));
        assert_eq!(q.learn, "/genre/0JQ5DAt0tbjZptfcdMSKl3");
        assert_eq!(q.vars.text("uri"), "spotify:page:0JQ5DAt0tbjZptfcdMSKl3");
        assert!(!DEFAULT_HASHES.iter().any(|(op, _)| *op == q.op));
    }

    #[test]
    fn the_page_made_for_you_is_read_wherever_its_sections_stand() {
        let made = section(&[
            list(DAILY, "", SPOTIFY),
            // (nothing tells it, but here it stands for the listener)
            list("37i9dQZF1DXggggggggggg", "", SPOTIFY),
            list(EDITORS, "editorial", SPOTIFY),
        ]);
        let again = section(&[list(REPEAT, "", SPOTIFY)]);
        for (before, after) in [
            (r#"{"browse":{"header":{"items":[1]},"sections":{"items":["#, "]}}}"),
            (r#"{"page":{"content":["#, "]}}"),
        ] {
            let o = format!(r#"{{"data":{before}{made},{again}{after}}}"#);
            let o = made_for_you(&json::object(&o).unwrap()).unwrap();
            assert_eq!(ids(&o, "made"), [DAILY, "37i9dQZF1DXggggggggggg"]);
            assert_eq!(ids(&o, "again"), [REPEAT]);
            assert_eq!(ids(&o, "lists"), [EDITORS]);
        }
    }

    #[test]
    fn another_answer_for_the_page_made_for_you_holds_nothing_and_no_error() {
        let o = json::object(r#"{"data":{"browse":{"__typename":"NotFound","message":"private"}}}"#).unwrap();
        let o = made_for_you(&o).unwrap();
        for name in ["made", "again", "lists"] {
            assert!(ids(&o, name).is_empty());
        }
        assert_eq!(o.text("shape"), "{browse:{__typename=NotFound,message:s}}");
        assert!(made_for_you(&json::object(r#"{"errors":[]}"#).unwrap()).is_err());
    }

    /// `n` rows of a page of songs, those of `hidden` without the song: what is not to be had any more, or not here.
    fn songs(wrap: &str, n: usize, hidden: &[usize]) -> String {
        let row = |i: usize| match hidden.contains(&i) {
            true => format!(r#"{{"{wrap}":{{"data":{{"__typename":"NotFound"}}}}}}"#),
            false => {
                format!(r#"{{"{wrap}":{{"data":{{"__typename":"Track","uri":"spotify:track:t{i}","name":"t{i}"}}}}}}"#)
            }
        };
        (0..n).map(row).collect::<Vec<_>>().join(",")
    }

    /// (audit SRCA-2: the next page was asked for from the row after as many as were left, so a song came twice)
    #[test]
    fn the_next_page_begins_after_every_row_of_this_one() {
        let next = |o: &Value| (o.array("items").unwrap().len(), o.text("next"));
        let liked = |n, hidden: &[usize], offset| {
            let rows = songs("track", n, hidden);
            let o = format!(r#"{{"data":{{"me":{{"library":{{"tracks":{{"totalCount":400,"items":[{rows}]}}}}}}}}}}"#);
            library_tracks(&json::object(&o).unwrap(), 50, offset).unwrap()
        };
        let at = |list: &str, n: i32| format!("{API}{list}?offset={n}&limit=50");
        assert_eq!(next(&liked(50, &[], 50)), (50, at("/me/tracks", 100)));
        assert_eq!(next(&liked(50, &[7, 8], 50)), (48, at("/me/tracks", 100)));
        // (the last page ends the list, whatever it hides)
        assert_eq!(liked(50, &[7, 49], 350).get("next"), Some(&Value::Null));

        let list = format!(
            r#"{{"data":{{"playlistV2":{{"__typename":"Playlist","uri":"spotify:playlist:p","content":{{"totalCount":120,"items":[{}]}}}}}}}}"#,
            songs("itemV2", 50, &[0, 1, 49])
        );
        let list = json::object(&list).unwrap();
        let whole = playlist(&list, "p", 50, 0).unwrap();
        let of = at("/playlists/p/items", 50);
        assert_eq!(next(whole.child("items").unwrap()), (47, of.clone()));
        assert_eq!(
            next(&playlist_items(&list, 50, 0, "/playlists/p/items").unwrap()),
            (47, of)
        );

        // (the sidebar's list has rows of other kinds between the playlists)
        let mine = format!(
            r#"{{"data":{{"me":{{"libraryV3":{{"totalCount":70,"items":[{}]}}}}}}}}"#,
            (0..50)
                .map(|i| match i {
                    0 | 1 => r#"{"item":{"data":{"__typename":"PseudoPlaylist"}}}"#.into(),
                    i => format!(
                        r#"{{"item":{{"_uri":"spotify:playlist:p{i}","data":{{"__typename":"Playlist","name":"p{i}"}}}}}}"#
                    ),
                })
                .collect::<Vec<String>>()
                .join(",")
        );
        let mine = library_page(&json::object(&mine).unwrap(), "playlist", 50, 0, "/me/playlists").unwrap();
        assert_eq!(next(&mine), (48, at("/me/playlists", 50)));
    }
}
