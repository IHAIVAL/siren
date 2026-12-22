//! The loose lookup (old LyricsSearch.loose, L1-B4; user 12-01: a live recording showed "no lyrics"): when nothing had
//! lyrics for the song, the lyrics of another version of the same song, of any length. Same base title ([base_title]) and
//! the same main artist only; up to three candidates are loaded in score order (the studio version before versions tagged
//! live, remix, acoustic…), the first synced one wins, else the first plain one. Synced lyrics of another length are
//! marked [Lyrics::loose] and shown with borrowed timing ([crate::borrow]). Never for karaoke / instrumental titles.

use super::sync::chosen;
use super::{Later, LyricsCand, Provider, SongQuery};
use crate::Lyrics;
use crate::borrow::is_loose_length;
use crate::ends::fit_ends;
use crate::korean::merge_dual_korean;
use crate::song::{clean_title, norm, primary_artist, version_mismatch};
use siren_text::regex::Regex;
use siren_text::{re, trim};
use std::sync::{Arc, LazyLock};
use std::time::{Duration, Instant};

/// Each provider's search gets this long (old L1-B2).
pub const SEARCH_MS: u64 = 6000;

/// 0 same title key, 1 one contains the other, 2 otherwise.
pub fn title_level(a: &str, b: &str) -> i32 {
    let (a, b) = (norm(&clean_title(a)), norm(&clean_title(b)));
    match a == b {
        true => 0,
        _ if !a.is_empty() && !b.is_empty() && (a.contains(&b) || b.contains(&a)) => 1,
        _ => 2,
    }
}

/// 0 same main artist or one contains the other (both known), 1 otherwise.
pub fn artist_level(a: &str, b: &str) -> i32 {
    let (a, b) = (norm(primary_artist(a)), norm(primary_artist(b)));
    let same = !a.is_empty() && !b.is_empty() && (a.contains(&b) || b.contains(&a));
    if same { 0 } else { 1 }
}

/// Old L1-B3, smaller is better: title level × 400 + artist level × 400 + min(length difference in s, 600) (30 when a
/// length is unknown) + 150 for plain-only lyrics + 100 for a version mismatch.
pub fn score(title: &str, artist: &str, duration_ms: i64, c: &LyricsCand) -> i32 {
    let off = if duration_ms > 0 && c.duration_ms > 0 {
        (c.duration_ms - duration_ms).abs() / 1000
    } else {
        30
    };
    title_level(title, &c.title) * 400
        + artist_level(artist, &c.artist) * 400
        + off.min(600) as i32
        + if c.synced == Some(false) { 150 } else { 0 }
        + if version_mismatch(title, &c.title) { 100 } else { 0 }
}

/// [l] by [score], ties in the providers' [order] and then as each provider gave them.
pub fn rank(q: &SongQuery, order: &[String], mut l: Vec<LyricsCand>) -> Vec<LyricsCand> {
    let place = |c: &LyricsCand| order.iter().position(|id| *id == c.provider).unwrap_or(order.len());
    l.sort_by_cached_key(|c| (score(&q.title, &q.artist, q.duration_ms, c), place(c)));
    l
}

static BRACKETS: LazyLock<Vec<Regex>> = LazyLock::new(|| {
    let pairs = ["()", "[]", "{}", "（）", "［］", "【】", "〈〉", "《》"];
    let one = |p: &&str| {
        let c: Vec<String> = p.chars().map(|c| siren_text::regex::escape(&c.to_string())).collect();
        re(&format!("{0}[^{0}{1}]*{1}", c[0], c[1]))
    };
    pairs.iter().map(one).collect()
});
static TILDES: LazyLock<Regex> = LazyLock::new(|| re("[~〜～][^~〜～]*[~〜～]"));
static SPACES: LazyLock<Regex> = LazyLock::new(|| re(r"\s+"));
static INSTRUMENTAL: LazyLock<Regex> = LazyLock::new(|| {
    re(r"(?i)\b(instrumental|inst\.?|off\s?vocal|karaoke|backing track)\b|カラオケ|インスト|반주|노래방")
});

/// The base title: everything in brackets — (), [], {}, （）, ［］, 【】, 〈〉, 《》 — or between tildes removed, then
/// everything after a spaced dash (" - "). 「」 and 『』 stay (often part of the title).
pub fn base_title(title: &str) -> String {
    let mut s = title.to_string();
    loop {
        let t = BRACKETS
            .iter()
            .chain([&*TILDES])
            .fold(s.clone(), |t, r| r.replace_all(&t, " ").into_owned());
        if t == s {
            break;
        }
        s = t;
    }
    let s = s.split_once(" - ").map_or(&*s, |(a, _)| a);
    trim(&SPACES.replace_all(s, " ")).to_string()
}

/// A karaoke / instrumental title: the loose lookup never looks for lyrics of these.
pub fn is_instrumental_title(title: &str) -> bool {
    INSTRUMENTAL.is_match(title)
}

/// [ids]: the switched-on synced providers in the user's order (None: all). The answer with the candidate it is from.
pub fn find(
    all: &[Arc<dyn Provider>],
    q: &SongQuery,
    want_ko: bool,
    ids: Option<&[String]>,
) -> Option<(Lyrics, LyricsCand)> {
    if is_instrumental_title(&q.title) {
        return None;
    }
    let base = base_title(&q.title);
    let artist = q.primary();
    let key = norm(&base);
    if key.is_empty() || artist.is_empty() {
        return None;
    }
    let providers = chosen(all, ids);
    let searches: Vec<_> = providers
        .iter()
        .map(|p| {
            let (p, base) = (p.clone(), base.clone());
            let q = SongQuery {
                title: base.clone(),
                ..q.clone()
            };
            // (old collect: Kugou's own keyword is "artist-title")
            let words = format!("{artist}{}{base}", if p.id() == "kugou" { "-" } else { " " });
            Later::start(move || p.candidates(&words, Some(&q)).unwrap_or_default())
        })
        .collect();
    let end = Instant::now() + Duration::from_millis(SEARCH_MS);
    let mut found = Vec::new();
    for s in searches {
        let left = end.saturating_duration_since(Instant::now());
        found.extend(s.wait_for(left).flatten().unwrap_or_default());
    }
    found.retain(|c| norm(&base_title(&c.title)) == key && artist_level(&q.artist, &c.artist) == 0);
    let order: Vec<String> = providers.iter().map(|p| p.id()).collect();
    // (user 12-01, borrowed timing): the studio version first; another live recording's timing helps less
    let mut found = rank(q, &order, found);
    found.sort_by_key(|c| version_mismatch(&base, &c.title));
    let mut plain = None;
    for c in found.into_iter().take(3) {
        let Some(p) = providers.iter().find(|p| p.id() == c.provider) else {
            continue;
        };
        let Some(mut r) = p.load(&c, want_ko).filter(|r| !r.lines.is_empty()) else {
            continue;
        };
        if want_ko && c.provider == "lrclib" {
            r = merge_dual_korean(r);
        }
        r.src_duration_ms = c.duration_ms.max(0);
        r = fit_ends(r, c.duration_ms);
        r.loose = is_loose_length(q.duration_ms, c.duration_ms);
        r.src_bpm = 0.0;
        if r.synced {
            return Some((r, c));
        }
        plain = plain.or(Some((r, c)));
    }
    plain
}
