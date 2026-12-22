//! A song's Lyrics tab (upstream Prism YouTubeMusic.lyricsText, MIT, 2787891): the song's `next` answer names the tab's
//! page (browse id "MPLY…" and its params); that page holds the lines, timed (`timedLyricsData`, given back as LRC) or as
//! plain text (`musicDescriptionShelfRenderer`).

use super::catalog::Catalog;
use super::is_video_id;
use super::parse::{collect, find};
use siren_text::json::{Object, Value};
use siren_text::trim;

/// The Lyrics tab's page.
#[derive(Clone, Debug, PartialEq)]
pub struct Tab {
    pub browse_id: String,
    pub params: String,
}

/// The tab in a `next` answer, or None when the song has none.
pub fn tab(next: &Value) -> Option<Tab> {
    let ends = collect(next, "tabRenderer")
        .into_iter()
        .filter_map(|t| find(t, "browseEndpoint"));
    ends.map(|be| Tab {
        browse_id: be.text("browseId"),
        params: be.text("params"),
    })
    .find(|t| t.browse_id.starts_with("MPLY"))
}

fn list<'a>(node: &'a Value, name: &str) -> Option<&'a [Value]> {
    let within = || {
        let named = node.entries().iter().map(|(_, v)| v);
        named.chain(node.items()).find_map(|v| list(v, name))
    };
    node.array(name).or_else(within)
}

/// The lyrics page's lines: LRC when timed, else the plain text; None when it has none.
pub fn text(page: &Value) -> Option<String> {
    let mut lrc = String::new();
    for l in list(page, "timedLyricsData").unwrap_or_default() {
        let line = l.text("lyricLine");
        let ms = l.child("cueRange").map_or(-1, |c| c.long("startTimeMilliseconds", -1));
        if trim(&line).is_empty() || ms < 0 {
            continue;
        }
        let (min, s, hundredths) = (ms / 60000, ms / 1000 % 60, ms % 1000 / 10);
        lrc += &format!("[{min:02}:{s:02}.{hundredths:02}]{}\n", trim(&line));
    }
    if !lrc.is_empty() {
        return Some(lrc);
    }
    let shelf = find(page, "musicDescriptionShelfRenderer")?;
    let runs = shelf.child("description")?.array("runs")?;
    let plain: String = runs.iter().map(|r| r.text("text")).collect();
    Some(trim(&plain).to_string()).filter(|t| !t.is_empty())
}

impl Catalog {
    /// None when the song has no lyrics or a call failed.
    pub fn lyrics(&self, video_id: &str) -> Option<String> {
        if !is_video_id(video_id) {
            return None;
        }
        let body = Object::new().put("videoId", video_id).put("isAudioOnly", true);
        let tab = tab(&self.call("next", body, "").ok()?)?;
        let body =
            Object::new()
                .put("browseId", &*tab.browse_id)
                .put_if(!tab.params.is_empty(), "params", &*tab.params);
        text(&self.call("browse", body, "").ok()?)
    }
}
