//! The official video's own captions on YouTube (ported from the old app, user 12-01 "유튜브에 공식이 있고 거기에 자막이
//! 있잖아"): its uploader's Korean captions as the translation, or its original-language captions as timed lyrics when nobody
//! had any. Only the artist's channel or a verified one, this title, about this length ([crate::youtube]).
//!
//! 3.0.1 (user 12-17 "유튜브 자막을 못가져오던데"): the caption addresses a watch page lists are served empty (HTTP 200, no
//! bytes) without a token made in YouTube's own player, so no video gave captions any more. [YouTube::player] (the player
//! API asked as a song's audio is) lists addresses that are served as they are; the watch page is asked only when it gave no
//! answer.

use super::fill::{Filled, Why};
use super::{Ask, Http, SongQuery, enc, joined};
use crate::pairs::enough;
use crate::youtube::{
    CaptionCue, CaptionTrack, YouTubeVideo, by_time, json3, korean_track, langs, listed, listed_on_page,
    original_track, pair_cues, pick, search, with_format, xml,
};
use crate::{Line, Lyrics};
use siren_text::json;
use std::sync::Arc;

const BASE: &str = "https://www.youtube.com";
/// The app's name without "(Android)": YouTube sends a phone page (m.youtube.com, no `videoRenderer`) to it (0.9.53).
const HEADERS: [(&str, &str); 2] = [("Accept-Language", "ko-KR,ko;q=0.9"), ("User-Agent", "SirenNext")];

pub const VIA_PLAYER: &str = "player API";
pub const VIA_PAGE: &str = "watch page";

/// YouTube's search page for [query], the desktop one; None when it did not answer. One search for the captions and the
/// lyric video reading (3.0.0, back shot: the reading's own search went out with the app's default UA, was sent to
/// m.youtube.com and found 0 videos for every song).
pub fn search_page(http: &dyn Http, query: &str, timeout_ms: u32) -> Option<String> {
    http.get(
        &format!("{BASE}/results?search_query={}&hl=ko", enc(query)),
        &HEADERS,
        timeout_ms,
    )
}

pub struct YouTube {
    pub http: Arc<dyn Http>,
    /// The player API's answer for a video (JSON).
    pub player: Option<Ask>,
}

/// A video's caption tracks and length, and where they were listed.
#[derive(Clone, Debug, PartialEq)]
pub struct Listed {
    pub tracks: Vec<CaptionTrack>,
    pub length_ms: i64,
    pub via: &'static str,
}

impl YouTube {
    fn get(&self, url: &str) -> Option<String> {
        self.http.get(url, &HEADERS, 7000)
    }

    /// The song's videos, best first; or why there is none.
    pub fn videos(&self, q: &SongQuery) -> Result<Vec<YouTubeVideo>, Why> {
        let words = format!("{} {}", q.primary(), q.searched());
        let page = search_page(&*self.http, &words, 7000).ok_or_else(|| Why::failed("search: no answer"))?;
        let all = search(&page);
        let l = pick(&all, q.primary(), &q.clean(), q.alt.as_deref(), q.duration_ms);
        if l.is_empty() {
            let why = format!(
                "search: {} videos, none the artist's own of this title and length",
                all.len()
            );
            return Err(Why::none(&why));
        }
        Ok(l)
    }

    /// The tracks as the player API lists them; None: it did not answer.
    pub fn listed_by_player(&self, id: &str) -> Option<Listed> {
        let p = json::object(&self.player.as_ref()?(id)?).ok()?;
        let (tracks, length_ms) = listed(&p);
        Some(Listed {
            tracks,
            length_ms,
            via: VIA_PLAYER,
        })
    }

    /// The tracks the video's watch page lists (their addresses want the player's token: the player API is asked first).
    pub fn listed_on_page(&self, id: &str) -> Option<Listed> {
        let (tracks, length_ms) = listed_on_page(&self.get(&format!("{BASE}/watch?v={id}&hl=ko"))?)?;
        Some(Listed {
            tracks,
            length_ms,
            via: VIA_PAGE,
        })
    }

    /// The video's caption tracks: the player API's when it answers, else the watch page's; None when neither answered.
    pub fn listed(&self, id: &str) -> Option<Listed> {
        self.listed_by_player(id).or_else(|| self.listed_on_page(id))
    }

    /// A track's cues, asked for as "json3" whatever format its address names (a native client's address names "srv3", and a
    /// second `fmt` after it is not heard), else in the address's own format.
    pub fn cues(&self, url: &str) -> Vec<CaptionCue> {
        let l = self
            .get(&with_format(url, "json3"))
            .map(|b| json3(&b))
            .unwrap_or_default();
        if !l.is_empty() {
            return l;
        }
        self.get(url).map(|b| xml(&b)).unwrap_or_default()
    }

    /// One video's captions: on [base] its Korean lines when they pair with it, with no [base] the captions as synced
    /// lyrics (with their Korean lines when [want_ko]); or why there are none that fit.
    pub fn captions(&self, v: &YouTubeVideo, base: Option<&Lyrics>, want_ko: bool) -> Filled {
        let say = |what: String| format!("video {}: {what}", v.id);
        let none = |what: String| Err(Why::none(&say(what)));
        let Some(l) = self.listed(&v.id) else {
            return Err(Why::failed(&say("no answer about its captions".into())));
        };
        let ko = korean_track(&l.tracks).filter(|_| want_ko);
        let orig = original_track(&l.tracks, base);
        // (captions listed that come empty are not "this video has none": asked again at the next lookup)
        let empty = |t: &CaptionTrack| {
            let what = format!("its {} captions are listed ({}) but came empty", t.lang, l.via);
            Err(Why::failed(&say(what)))
        };
        if let Some(base) = base {
            let Some(ko) = ko else {
                return none(format!("no Korean captions ({})", langs(&l.tracks)));
            };
            let kc = self.cues(&ko.url);
            if kc.is_empty() {
                return empty(ko);
            }
            // by their text: the uploader's captions in the song's own language pair the Korean ones with the lyrics' lines
            let pairs = orig.map(|t| pair_cues(&self.cues(&t.url), &kc)).unwrap_or_default();
            let by_text = (pairs.len() >= 3).then(|| enough(base, &pairs)).flatten();
            // by their times: no captions in the song's language, or theirs are cut another way than the lyrics' lines
            return match by_text.or_else(|| by_time(base, &kc)) {
                Some(r) => Ok(Lyrics {
                    source: joined("YouTube", &base.source),
                    ..r
                }),
                None => none("its Korean captions fit the lyrics neither by text nor by time".into()),
            };
        }
        let Some(orig) = orig else {
            return none(format!("no captions of its uploader's ({})", langs(&l.tracks)));
        };
        let oc = self.cues(&orig.url);
        if oc.is_empty() {
            return empty(orig);
        }
        if oc.len() < 4 {
            return none(format!("{} caption lines only", oc.len()));
        }
        let pairs = ko.map(|t| pair_cues(&oc, &self.cues(&t.url))).unwrap_or_default();
        let line = |c: &CaptionCue| Line {
            trans: pairs.iter().find(|p| p.orig == c.text).and_then(|p| p.ko.clone()),
            ..Line::new(c.start_ms, c.start_ms + c.dur_ms, c.text.clone())
        };
        Ok(Lyrics {
            lines: oc.iter().map(line).collect(),
            synced: true,
            source: "YouTube".into(),
            src_duration_ms: if v.length_ms > 0 { v.length_ms } else { l.length_ms },
            ..Lyrics::default()
        })
    }
}

/// The Korean captions of a video known to have them, for [probe]: 米津玄師 Lemon's official video.
pub const PROBE_VIDEO: &str = "SX_ViT4Ra7k";

/// The self test's look at the captions ([YouTube::probe]).
#[derive(Clone, Debug, PartialEq)]
pub struct Probe {
    pub status: &'static str,
    pub summary: String,
    /// The player API's way, and the watch page's.
    pub by_player: String,
    pub by_page: String,
}

impl YouTube {
    /// A known video's tracks and Korean cues by the player API (the way they are read) and by its watch page (the way they
    /// were read, served empty since YouTube wants its player's token). FAIL when neither way gives cues.
    pub fn probe(&self) -> Probe {
        let look = |l: Option<Listed>| {
            let Some(l) = l else {
                return (None, "no answer".to_string());
            };
            let said = format!("{} tracks ({})", l.tracks.len(), langs(&l.tracks));
            let Some(ko) = korean_track(&l.tracks) else {
                return (Some(0), format!("{said}, none Korean"));
            };
            let n = self.cues(&ko.url).len();
            let empty = if n == 0 { " (served empty)" } else { "" };
            (Some(n), format!("{said}, Korean cues {n}{empty}"))
        };
        let (by_player, player_line) = look(self.listed_by_player(PROBE_VIDEO));
        let (by_page, page_line) = look(self.listed_on_page(PROBE_VIDEO));
        let (status, summary) = match (by_player, by_page) {
            (Some(n @ 1..), Some(1..)) => ("PASS", format!("{n} Korean cues by the {VIA_PLAYER}")),
            (Some(n @ 1..), p) => {
                let page = if p.is_none() { "no answer" } else { "none" };
                (
                    "PASS",
                    format!("{n} Korean cues by the {VIA_PLAYER}, the {VIA_PAGE}'s: {page}"),
                )
            }
            (_, Some(n @ 1..)) => (
                "WARN",
                format!("the {VIA_PLAYER} gave none, {n} Korean cues by the {VIA_PAGE}"),
            ),
            _ => ("FAIL", "no Korean cues either way".into()),
        };
        Probe {
            status,
            summary,
            by_player: format!("{VIA_PLAYER}: {player_line}"),
            by_page: format!("{VIA_PAGE}: {page_line}"),
        }
    }
}
