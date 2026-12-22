//! The official video's own captions on YouTube (ported from the old app, user 12-01 "유튜브에 공식이 있고 거기에 자막이
//! 있잖아"): the search page's videos, which of them is the song's own, the captions a video lists, their lines, and those
//! lines put beside the lyrics.

use crate::html::{self, Elements, decode};
use crate::page::PageLine;
use crate::song::{norm, same_artist};
use crate::{Line, Lyrics};
use regex::Regex;
use siren_text::json::{self, Value};
use siren_text::number::{double, long};
use siren_text::web::Uri;
use siren_text::{has_hangul, is_letter_unit, re, trim};
use std::sync::LazyLock;

const BASE: &str = "https://www.youtube.com";

/// A video of a search.
#[derive(Clone, Debug, PartialEq)]
pub struct YouTubeVideo {
    pub id: String,
    pub title: String,
    pub channel: String,
    pub length_ms: i64,
    pub verified: bool,
}

/// Captions a video has: [auto] YouTube's own hearing of it.
#[derive(Clone, Debug, PartialEq)]
pub struct CaptionTrack {
    pub lang: String,
    pub auto: bool,
    pub url: String,
}

/// One caption.
#[derive(Clone, Debug, PartialEq)]
pub struct CaptionCue {
    pub start_ms: i64,
    pub dur_ms: i64,
    pub text: String,
}

static ID: LazyLock<Regex> = LazyLock::new(|| re(r"^[A-Za-z0-9_-]{3,20}$"));

/// "https://youtu.be/ID", "…youtube.com/watch?v=ID", "/shorts/ID", "/live/ID", "/embed/ID" → ID.
pub fn video_id(url: &str) -> Option<String> {
    let u = Uri::parse(trim(url))?;
    let host = u.host_lowercase()?;
    let host = ["www.", "m.", "music."]
        .iter()
        .fold(&*host, |h, p| h.strip_prefix(p).unwrap_or(h));
    let path = u.raw_path.unwrap_or("");
    let id = match host {
        "youtu.be" => path.trim_matches('/').split('/').next()?,
        "youtube.com" if path == "/watch" => u.raw_query?.split('&').find_map(|p| p.strip_prefix("v="))?,
        "youtube.com" => match path.split('/').collect::<Vec<_>>()[..] {
            ["", "shorts" | "live" | "embed", id, ..] => id,
            _ => return None,
        },
        _ => return None,
    };
    ID.is_match(id).then(|| id.into())
}

static NOT_OFFICIAL: LazyLock<Regex> = LazyLock::new(|| {
    re("(?i)cover|歌ってみた|弾いてみた|reaction|リアクション|karaoke|カラオケ|piano|instrumental|off vocal|커버|반응")
});

/// The song's own videos, the likeliest first: only the artist's channel or a verified one, this title ([titles]: as
/// the service names it, and in its own script), about this length.
pub fn pick(all: &[YouTubeVideo], artist: &str, clean: &str, alt: Option<&str>, track_ms: i64) -> Vec<YouTubeVideo> {
    let names: Vec<String> = [Some(clean), alt]
        .into_iter()
        .flatten()
        .map(norm)
        .filter(|n| !n.is_empty())
        .collect();
    let other_wanted = NOT_OFFICIAL.is_match(clean);
    let score = |v: &YouTubeVideo| {
        if NOT_OFFICIAL.is_match(&v.title) && !other_wanted {
            return None;
        }
        let title = norm(&v.title);
        let own = !v.channel.ends_with(" - Topic") && same_artist(artist, &v.channel);
        let known = track_ms > 0 && v.length_ms > 0;
        // a music video may run longer than the recording (an intro, a scene after the song), not much shorter
        let long_enough = !known || (track_ms - 15_000..=track_ms + 150_000).contains(&v.length_ms);
        let fits = names.iter().any(|n| title.contains(n)) && (own || v.verified) && long_enough;
        let close = known && (v.length_ms - track_ms).abs() <= 5000;
        fits.then_some(own as i32 * 4 + v.verified as i32 * 2 + close as i32)
    };
    let mut out: Vec<(i32, &YouTubeVideo)> = all.iter().filter_map(|v| Some((score(v)?, v))).collect();
    out.sort_by_key(|(s, _)| -s);
    out.into_iter().map(|(_, v)| v.clone()).collect()
}

static FMT: LazyLock<Regex> = LazyLock::new(|| re("([?&])fmt=[^&#]*"));

/// [url] asking for captions in [fmt]: its own `fmt` replaced, or one added.
pub fn with_format(url: &str, fmt: &str) -> String {
    if FMT.is_match(url) {
        FMT.replace_all(url, format!("${{1}}fmt={fmt}")).into_owned()
    } else {
        format!("{url}&fmt={fmt}")
    }
}

/// "ko, en, ja (auto)": the tracks' languages for a trail line.
pub fn langs(tracks: &[CaptionTrack]) -> String {
    if tracks.is_empty() {
        return "no captions".into();
    }
    let l: Vec<String> = tracks
        .iter()
        .map(|t| t.lang.clone() + if t.auto { " (auto)" } else { "" })
        .collect();
    l.join(", ")
}

/// The uploader's own Korean captions.
pub fn korean_track(tracks: &[CaptionTrack]) -> Option<&CaptionTrack> {
    tracks.iter().find(|t| !t.auto && t.lang.starts_with("ko"))
}

/// The uploader's own track in the lyrics' language (never Korean); None when there is none.
pub fn original_track<'a>(tracks: &'a [CaptionTrack], lyrics: Option<&Lyrics>) -> Option<&'a CaptionTrack> {
    let own = || tracks.iter().filter(|t| !t.auto && !t.lang.starts_with("ko"));
    let of = |lang: &str| own().find(|t| t.lang.starts_with(lang));
    let has = |f: fn(char) -> bool| lyrics.is_some_and(|r| r.lines.iter().any(|l| l.text.contains(f)));
    let want = if has(|c| matches!(c, 'ぁ'..='ヺ')) {
        Some("ja")
    } else if has(|c| matches!(c, '一'..='鿿')) {
        Some("zh")
    } else {
        has(|_| true).then_some("en")
    };
    want.and_then(of).or_else(|| of("ja")).or_else(|| own().next())
}

// ---------------------------------------------------------------- the pages' data

/// The JSON object assigned after [name] in a page's scripts ("var ytInitialData = {...};").
pub fn json_after(html: &str, name: &str) -> Option<Value> {
    let after = |i: usize| &html[i + name.len()..];
    let places: Vec<usize> = html.match_indices(name).map(|(i, _)| i).collect();
    // the phone page's form, `var ytInitialData = '\x7b\x22…'`: a string of the JSON with `\xHH` escapes
    let quoted = places.iter().find_map(|i| {
        after(*i)
            .trim_start_matches(' ')
            .strip_prefix('=')?
            .trim_start_matches(' ')
            .strip_prefix('\'')
    });
    if let Some(v) = quoted.and_then(unquoted).and_then(|s| json::object(&s).ok()) {
        return Some(v);
    }
    places.iter().find_map(|i| {
        let rest = after(*i);
        let open = rest.find('=')?;
        let open = open + rest[open..].find('{')?;
        if !trim(&rest[..open]).ends_with('=') {
            return None;
        }
        json::object(&rest[open..=open + matching_brace(&rest[open..])?]).ok()
    })
}

fn unquoted(s: &str) -> Option<String> {
    let mut out: Vec<u16> = Vec::new();
    let mut c = s.chars();
    let code = |s: &str, n: usize| s.get(..n).and_then(|h| u16::from_str_radix(h, 16).ok());
    while let Some(x) = c.next() {
        match x {
            '\'' => return Some(String::from_utf16_lossy(&out)),
            '\\' => {
                let n = c.next()?;
                let digits = match n {
                    'x' => 2,
                    'u' => 4,
                    _ => 0,
                };
                if digits > 0 {
                    out.push(code(c.as_str(), digits)?);
                    c = c.as_str()[digits..].chars();
                } else {
                    out.extend(n.encode_utf16(&mut [0; 2]).iter());
                }
            }
            x => out.extend(x.encode_utf16(&mut [0; 2]).iter()),
        }
    }
    None
}

/// Where the brace that closes the one [s] begins with is.
fn matching_brace(s: &str) -> Option<usize> {
    let (mut depth, mut in_text, mut escaped) = (0, false, false);
    for (i, c) in s.bytes().enumerate() {
        match c {
            _ if escaped => escaped = false,
            b'\\' if in_text => escaped = true,
            b'"' => in_text = !in_text,
            b'{' if !in_text => depth += 1,
            b'}' if !in_text => {
                depth -= 1;
                if depth == 0 {
                    return Some(i);
                }
            }
            _ => {}
        }
    }
    None
}

fn runs_text(o: Option<&Value>) -> String {
    let Some(o) = o else { return String::new() };
    let simple = o.text("simpleText");
    if !simple.is_empty() {
        return simple;
    }
    o.array("runs")
        .unwrap_or_default()
        .iter()
        .map(|r| r.text("text"))
        .collect()
}

/// "4:21", "1:02:03" → ms.
fn clock_ms(s: &str) -> i64 {
    trim(s)
        .split(':')
        .filter_map(long)
        .fold(0i64, |sec, x| sec.wrapping_mul(60).wrapping_add(x))
        .wrapping_mul(1000)
}

/// The videos on a search page, in its order.
pub fn search(html: &str) -> Vec<YouTubeVideo> {
    fn walk(v: &Value, out: &mut Vec<YouTubeVideo>) {
        for (k, c) in v.entries() {
            if k == "videoRenderer"
                && let Some(video) = video(c).filter(|v| out.iter().all(|o| o.id != v.id))
            {
                out.push(video);
            }
            walk(c, out);
        }
        v.items().iter().for_each(|c| walk(c, out));
    }
    let mut out = Vec::new();
    if let Some(root) = json_after(html, "ytInitialData") {
        walk(&root, &mut out);
    }
    out
}

fn video(o: &Value) -> Option<YouTubeVideo> {
    let id = Some(o.text("videoId")).filter(|id| !id.is_empty())?;
    let owner = runs_text(o.child("ownerText"));
    let badges = o.array("ownerBadges").unwrap_or_default();
    Some(YouTubeVideo {
        id,
        title: runs_text(o.child("title")),
        channel: if owner.is_empty() {
            runs_text(o.child("longBylineText"))
        } else {
            owner
        },
        length_ms: o.child("lengthText").map_or(0, |l| clock_ms(&l.text("simpleText"))),
        verified: badges
            .iter()
            .filter_map(|b| b.child("metadataBadgeRenderer"))
            .any(|b| b.text("style").contains("VERIFIED")),
    })
}

/// A video's caption tracks and its length, in a player answer (the player API's, or a watch page's).
pub fn listed(player: &Value) -> (Vec<CaptionTrack>, i64) {
    let details = player.child("videoDetails");
    let length = details.and_then(|d| long(&d.text("lengthSeconds"))).unwrap_or(0);
    let tracks = player
        .child("captions")
        .and_then(|c| c.child("playerCaptionsTracklistRenderer"))
        .and_then(|c| c.array("captionTracks"))
        .unwrap_or_default();
    let tracks = tracks.iter().filter(|t| t.is_object()).filter_map(|t| {
        let url = t.text("baseUrl");
        let url = if url.starts_with("/api/timedtext") {
            BASE.to_owned() + &url
        } else {
            url
        };
        url.strip_prefix(BASE)?.starts_with('/').then(|| CaptionTrack {
            lang: t.text("languageCode"),
            auto: t.text("kind") == "asr" || t.text("vssId").starts_with("a."),
            url,
        })
    });
    (tracks.collect(), length.wrapping_mul(1000))
}

/// As [listed], of a watch page; None when the page has no player answer.
pub fn listed_on_page(html: &str) -> Option<(Vec<CaptionTrack>, i64)> {
    json_after(html, "ytInitialPlayerResponse").map(|p| listed(&p))
}

// ---------------------------------------------------------------- the captions

static NOT_LYRICS: LazyLock<Regex> = LazyLock::new(|| {
    re(r"(?i)^(?:[\s♪♫♬～~\-–—\[\]()（）【】『』「」]*|[\[(（【](?:音楽|music|음악|拍手|applause|박수|歓声)[\])）】])$")
});
static SPACES: LazyLock<Regex> = LazyLock::new(|| re(r"\s+"));

/// A caption's words; None for one without any ("♪", "[音楽]").
fn cue_text(s: &str) -> Option<String> {
    let s = SPACES.replace_all(s, " ");
    let s = trim(s.trim_matches(['♪', '♫', '♬', ' ']));
    (!s.is_empty() && !NOT_LYRICS.is_match(s)).then(|| s.into())
}

/// "json3" captions: events with tStartMs, dDurationMs and segs[].utf8.
pub fn json3(body: &str) -> Vec<CaptionCue> {
    if !body.trim_start_matches(siren_text::is_space).starts_with('{') {
        return Vec::new();
    }
    let root = json::object(body).ok();
    let events = root.as_ref().and_then(|r| r.array("events")).unwrap_or_default();
    let cue = |e: &Value| {
        let text: String = e.array("segs")?.iter().map(|s| s.text("utf8")).collect();
        Some(CaptionCue {
            start_ms: e.long("tStartMs", 0),
            dur_ms: e.long("dDurationMs", 0),
            text: cue_text(&text)?,
        })
    };
    events.iter().filter_map(cue).collect()
}

static XML_CUE: LazyLock<Elements> = LazyLock::new(|| Elements::new("text|p", "", false));
static ATTR: LazyLock<Regex> = LazyLock::new(|| re(r#"(?:^|\s)(start|dur|t|d)="([0-9.]+)""#));

/// The XML captions: the older `<text start="1.2" dur="3.4">…</text>` (seconds) and "srv3", the format a native client's
/// address names, `<p t="1200" d="3400">…</p>` (ms; a line's words may be `<s>` pieces inside it).
pub fn xml(body: &str) -> Vec<CaptionCue> {
    let cue = |e: html::Element| {
        let text = cue_text(&decode(&decode(&html::no_tags(e.inner, ""))))?;
        let (start, dur, unit) = if e.name == "p" {
            ("t", "d", 1.0)
        } else {
            ("start", "dur", 1000.0)
        };
        let number = |name: &str| {
            let mut all = ATTR.captures_iter(e.attrs);
            all.find(|m| &m[1] == name).and_then(|m| double(&m[2]))
        };
        Some(CaptionCue {
            start_ms: (number(start)? * unit) as i64,
            dur_ms: (number(dur).unwrap_or(0.0) * unit) as i64,
            text,
        })
    };
    XML_CUE.of(body).filter_map(cue).collect()
}

/// (original, Korean) by time: each original cue with the Korean cue that overlaps it most (at least half).
pub fn pair_cues(orig: &[CaptionCue], ko: &[CaptionCue]) -> Vec<PageLine> {
    let end = |c: &CaptionCue| c.start_ms + c.dur_ms.max(1);
    let mut out = Vec::new();
    for o in orig.iter().filter(|o| !has_hangul(&o.text)) {
        let overlap = |k: &CaptionCue| end(o).min(end(k)) - o.start_ms.max(k.start_ms);
        // (of two as long, the first)
        let Some(best) = ko.iter().rev().max_by_key(|k| overlap(k)).filter(|k| overlap(k) > 0) else {
            continue;
        };
        if overlap(best) * 2 >= o.dur_ms.max(1).min(best.dur_ms.max(1)) && has_hangul(&best.text) {
            out.push(PageLine {
                orig: o.text.clone(),
                ko: Some(best.text.clone()),
                pron: None,
            });
        }
    }
    out
}

/// How far into a video the song may start later (an intro) or earlier than the recording.
const SHIFT_LATE_MS: i64 = 90_000;
const SHIFT_EARLY_MS: i64 = 15_000;
/// A cue starts "with" a line when their starts are this close under the shift.
const NEAR_MS: i64 = 500;
/// The share of the cues (or of the lines, when they are fewer) that must start with a line.
const FIT: f32 = 0.6;
/// The last line takes cues for this long when its end is not known.
const LAST_LINE_MS: i64 = 10_000;

/// Korean caption cues on synced lyrics by their times (3.0.1: an official video with Korean captions and none in the
/// song's own language, as 米津玄師 Lemon's en / zh / ko, gave nothing: only the text of the original-language captions
/// paired the Korean ones with the lyrics). A video may start the song later than the recording (an intro), so first the
/// one shift under which the most cues start with a line; then every line not in Korean takes the cues that start within
/// it. None when under no shift [FIT] of them start with a line (another cut of the song, captions that are not its
/// lyrics), or the lyrics' own times are borrowed ([Lyrics::loose]).
pub fn by_time(base: &Lyrics, ko: &[CaptionCue]) -> Option<Lyrics> {
    if !base.synced || base.loose {
        return None;
    }
    let sung = |l: &Line| l.start_ms >= 0 && !l.credit() && l.text.chars().any(is_letter_unit);
    let idx: Vec<usize> = (0..base.lines.len()).filter(|i| sung(&base.lines[*i])).collect();
    let mut cues: Vec<&CaptionCue> = ko.iter().filter(|c| has_hangul(&c.text)).collect();
    cues.sort_by_key(|c| c.start_ms);
    let fewer = idx.len().min(cues.len());
    let starts: Vec<i64> = idx.iter().map(|i| base.lines[*i].start_ms).collect();
    if fewer < 5 || !starts.is_sorted() {
        return None;
    }
    // the shift: of every cue-to-line difference in range, the middle of the fullest run NEAR_MS wide
    let mut diffs: Vec<i64> = cues
        .iter()
        .flat_map(|c| starts.iter().map(|s| c.start_ms - s))
        .filter(|d| (-SHIFT_EARLY_MS..=SHIFT_LATE_MS).contains(d))
        .collect();
    diffs.sort_unstable();
    let (mut from, mut n, mut j) = (0, 0, 0);
    for i in 0..diffs.len() {
        while diffs[i] - diffs[j] > NEAR_MS {
            j += 1;
        }
        if i - j + 1 > n {
            (n, from) = (i - j + 1, j);
        }
    }
    let shift = diffs.get(from + n / 2)?;
    let near = |c: &&&CaptionCue| {
        let t = c.start_ms - shift;
        let k = starts.partition_point(|s| *s < t);
        starts.get(k).is_some_and(|s| s - t <= NEAR_MS) || k > 0 && t - starts[k - 1] <= NEAR_MS
    };
    if cues.iter().filter(near).count() < ((fewer as f32 * FIT) as f64).ceil().max(5.0) as usize {
        return None;
    }
    // each line's cues: those starting from just before it to just before the next line (its own end when that is known)
    let mut out = base.clone();
    let mut laid = 0;
    let mut cues = cues.into_iter().peekable();
    for (k, i) in idx.iter().enumerate() {
        let line = &mut out.lines[*i];
        let mut to = starts.get(k + 1).map_or(i64::MAX, |s| s - NEAR_MS);
        if line.explicit_end && line.end_ms > line.start_ms {
            to = to.min(line.end_ms + NEAR_MS);
        } else if k + 1 == idx.len() {
            to = starts[k] + LAST_LINE_MS;
        }
        while cues.next_if(|c| c.start_ms - shift < starts[k] - NEAR_MS).is_some() {}
        let mut mine: Vec<&str> = Vec::new();
        while let Some(c) = cues.next_if(|c| c.start_ms - shift < to) {
            mine.push(&c.text);
        }
        if !mine.is_empty() && !has_hangul(&line.text) {
            line.trans = Some(mine.join(" "));
            laid += 1;
        }
    }
    (laid >= 3).then_some(out)
}
