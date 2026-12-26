//! YouTube Music's up-next (InnerTube `next`): the songs a song's radio plays after it, and more of them page by page (user
//! 12-12 "YTM 라디오 / 리스트 끝나면 이어서"). The same list YouTube Music's queue shows as "자동 재생" after a list ends and
//! as a song's radio ("RDAMVM" + the video id).

use super::catalog::{Answer, Catalog};
use super::parse::{self, at, nth, page_type, text, upscaled, video_picture, video_type_in};
use super::{Item, Kind, add_new, is_video_id};
use siren_text::json::{Object, Value};
use siren_text::regex::Regex;
use siren_text::{END, re, trim};
use std::sync::LazyLock;

/// One page of up-next songs, and the token for the next page (empty when there is none).
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Page {
    pub songs: Vec<Item>,
    pub continuation: String,
    pub playlist_id: String,
}

/// What a `next` answer says of its songs' videos, for the self test (docs/VIDEO_PLAN.md V0): how many rows it has, how
/// many of them come with their counterpart (a song's official video, or a video's song), and how many counterparts with a
/// table of which part of the one is which of the other, of how many parts at most. Counts only.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Pairs {
    pub rows: u32,
    pub counterparts: u32,
    pub tables: u32,
    pub parts: u32,
}

/// A song's radio.
pub fn radio_of(video_id: &str) -> String {
    format!("RDAMVM{video_id}")
}

impl Catalog {
    /// The radio of a song (or of [playlist], an automix list), its first page. The seed itself is left out.
    pub fn radio(&self, video_id: &str, playlist: Option<&str>) -> Answer<Page> {
        let list = playlist.map_or_else(|| radio_of(video_id), String::from);
        let body = Object::new()
            .put("videoId", video_id)
            .put("playlistId", list)
            .put("isAudioOnly", true)
            .put("enablePersistentPlaylistPanel", true)
            .put("tunerSettingValue", "AUTOMIX_SETTING_NORMAL");
        let mut p = page(&self.call("next", body, "")?);
        p.songs.retain(|s| s.id != video_id);
        Ok(p)
    }

    /// What this account's up-next of [video_id] says of the songs' videos ([Pairs]).
    pub fn pairs(&self, video_id: &str) -> Answer<Pairs> {
        // (named as the web app does when it plays a song: only then may a counterpart come)
        let shown = Object::new()
            .put("hasPersistentPlaylistPanel", true)
            .put("musicVideoType", "MUSIC_VIDEO_TYPE_ATV");
        let body = Object::new()
            .put("videoId", video_id)
            .put("playlistId", radio_of(video_id))
            .put("isAudioOnly", true)
            .put("enablePersistentPlaylistPanel", true)
            .put("tunerSettingValue", "AUTOMIX_SETTING_NORMAL")
            .put(
                "watchEndpointMusicSupportedConfigs",
                Object::new().put("watchEndpointMusicConfig", shown),
            );
        Ok(pairs(&self.call("next", body, "")?))
    }

    /// The page after the one that gave [token].
    pub fn more_radio(&self, token: &str) -> Answer<Page> {
        Ok(page(&self.more("next", token)?))
    }
}

/// A `next` answer read: the first page's panel, or a continuation's.
pub fn page(res: &Value) -> Page {
    let panel = at(res, &["continuationContents", "playlistPanelContinuation"]);
    let Some(panel) = panel.or_else(|| first_panel(res)) else {
        return Page::default();
    };
    let mut songs = Vec::new();
    for row in panel.array("contents").unwrap_or_default() {
        // (a list's own rows, or the one row inside a wrapper with the counterpart video of a song)
        let wrapped = [
            "playlistPanelVideoWrapperRenderer",
            "primaryRenderer",
            "playlistPanelVideoRenderer",
        ];
        let song = row
            .child("playlistPanelVideoRenderer")
            .or_else(|| at(row, &wrapped))
            .and_then(item);
        song.into_iter().for_each(|s| add_new(&mut songs, s));
    }
    let next = nth(panel.array("continuations"), 0).and_then(|c| {
        c.child("nextRadioContinuationData")
            .or_else(|| c.child("nextContinuationData"))
    });
    Page {
        songs,
        continuation: next.map(|n| n.text("continuation")).unwrap_or_default(),
        playlist_id: panel.text("playlistId"),
    }
}

/// [Pairs] of a `next` answer.
pub fn pairs(res: &Value) -> Pairs {
    let mut out = Pairs::default();
    let rows = first_panel(res).and_then(|p| p.array("contents")).unwrap_or_default();
    for row in rows {
        let wrapped = row.child("playlistPanelVideoWrapperRenderer");
        if wrapped.is_none() && !row.has("playlistPanelVideoRenderer") {
            continue;
        }
        out.rows += 1;
        let Some(c) = nth(wrapped.and_then(|w| w.array("counterpart")), 0) else {
            continue;
        };
        out.counterparts += 1;
        let parts = c
            .child("segmentMap")
            .and_then(|m| m.array("segment"))
            .unwrap_or_default();
        out.tables += u32::from(!parts.is_empty());
        out.parts = out.parts.max(parts.len() as u32);
    }
    out
}

fn first_panel(res: &Value) -> Option<&Value> {
    let tabs = [
        "contents",
        "singleColumnMusicWatchNextResultsRenderer",
        "tabbedRenderer",
        "watchNextTabbedResultsRenderer",
    ];
    let panel = [
        "tabRenderer",
        "content",
        "musicQueueRenderer",
        "content",
        "playlistPanelRenderer",
    ];
    at(nth(at(res, &tabs)?.array("tabs"), 0)?, &panel)
}

/// One row: a playable song, its artist and album from the byline's links, its length; None for anything else.
pub(super) fn item(r: &Value) -> Option<Item> {
    let id = r.text("videoId");
    let title = text(r.child("title"));
    // (unplayable rows are greyed out in the app's own queue)
    if !is_video_id(&id) || r.has("unplayableText") || title.is_empty() {
        return None;
    }
    let bylines = ["longBylineText", "shortBylineText"].map(|k| r.child(k));
    let runs = bylines.iter().flatten().find_map(|b| b.array("runs"));
    let mut artists = Vec::new();
    let (mut artist_id, mut album, mut album_id) = (String::new(), String::new(), String::new());
    let mut before_dot = true;
    let mut first = String::new();
    for run in runs.unwrap_or_default().iter().filter(|r| r.is_object()) {
        let said = run.text("text");
        if ["•", "·"].contains(&trim(&said)) {
            before_dot = false;
            continue;
        }
        if before_dot {
            first += &said;
        }
        let Some(be) = at(run, &["navigationEndpoint", "browseEndpoint"]) else {
            continue;
        };
        let (to, page) = (be.text("browseId"), page_type(be));
        let by = ["MUSIC_PAGE_TYPE_ARTIST", "MUSIC_PAGE_TYPE_USER_CHANNEL"];
        if page == "MUSIC_PAGE_TYPE_ALBUM" {
            if album.is_empty() {
                (album, album_id) = (said, to);
            }
        } else if by.contains(&&*page) || to.starts_with("UC") {
            artists.push(said);
            if artist_id.is_empty() {
                artist_id = to;
            }
        }
    }
    let sub = bylines
        .map(text)
        .into_iter()
        .find(|t| !t.is_empty())
        .unwrap_or_default();
    let named = [trim(&first).to_string(), artists.join(", ")];
    let artist = named.into_iter().find(|a| !a.is_empty());
    Some(Item {
        kind: Kind::Song,
        artist: clean_artist(&artist.unwrap_or_else(|| parse::subtitle_artist(&sub))),
        subtitle: sub,
        thumb: thumb(r, &id),
        id,
        title,
        album,
        album_id,
        artist_id,
        duration_ms: parse::duration(&text(r.child("lengthText"))),
        video_type: r.child("navigationEndpoint").map(video_type_in).unwrap_or_default(),
    })
}

/// A channel name as YouTube Music writes an artist: without " - Topic" (주제 / トピック).
pub fn clean_artist(name: &str) -> String {
    static TOPIC: LazyLock<Regex> = LazyLock::new(|| re(&format!(r"\s+-\s+(Topic|주제|トピック){END}")));
    trim(&TOPIC.replace_all(name, "")).to_string()
}

fn thumb(r: &Value, id: &str) -> String {
    let list = r.child("thumbnail").and_then(|t| t.array("thumbnails"));
    let mut best = (-1, String::new());
    for t in list.unwrap_or_default().iter().filter(|t| t.is_object()) {
        let (w, url) = (t.int("width", 0), t.text("url"));
        if !url.is_empty() && w > best.0 {
            best = (w, url);
        }
    }
    if best.1.is_empty() {
        return video_picture(id);
    }
    // (a song's square cover comes at any size: asked big, as the catalogue's rows)
    upscaled(&best.1)
}
