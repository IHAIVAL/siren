//! Is a search hit this song, and what is a song called in its own script (the old app's rules, each with the user's
//! reason).

use crate::hangul::{kana_to_hangul, romaji_to_hangul};
use crate::lrc::group;
use regex::Regex;
use siren_text::{DOT, END, has_hangul, is_letter, is_letter_unit, re, script, trim};
use std::sync::LazyLock;

static NOT_LETTERS: LazyLock<Regex> = LazyLock::new(|| re(r"[^\p{L}\p{N}]"));
static VERSION_IN_BRACKETS: LazyLock<Regex> = LazyLock::new(|| {
    re(r"(?i)\s*[(\[](?:feat\.?|ft\.?|with|prod\.?|ver\.?|version|remaster|live|ost|from\s)[^)\]]*[)\]]")
});
static VERSION_AFTER_DASH: LazyLock<Regex> = LazyLock::new(|| {
    re(&format!(
        r"(?i)\s+-\s+{DOT}*(?:remaster|version|edit|live|mix|mono|stereo|ver\.|tour|concert|session|acoustic|unplugged|ライブ){DOT}*{END}"
    ))
});
static ARTISTS: LazyLock<Regex> = LazyLock::new(|| re(r"[,&/、]| feat\.? | ft\.? "));
static IN_BRACKETS: LazyLock<Regex> = LazyLock::new(|| re(r"[(\[（［【]([^)\]）］】]*)[)\]）］】]"));
static TITLE_PARTS: LazyLock<Regex> = LazyLock::new(|| re(r"\s[-–/|]\s|[／｜]"));
static BRACKETED: LazyLock<Regex> = LazyLock::new(|| re(&format!(r"^({DOT}*?)\s*[(（]([^()（）]+)[)）]\s*{END}")));

/// The first artist of "A, B & C".
pub fn primary_artist(a: &str) -> &str {
    trim(a.split([',', '&']).next().unwrap_or(a))
}

/// A text's letters and digits, lowercase.
pub fn norm(s: &str) -> String {
    NOT_LETTERS.replace_all(&s.to_lowercase(), "").into_owned()
}

/// A title without its "(feat. …)", "(Live)", " - Remastered 2011".
pub fn clean_title(s: &str) -> String {
    let r = VERSION_IN_BRACKETS.replace_all(s, "");
    let r = VERSION_AFTER_DASH.replace(&r, "");
    let r = trim(&r);
    if r.is_empty() { s.into() } else { r.into() }
}

/// A live / remix / acoustic / cover … hit for a track that is not one.
pub fn version_mismatch(target: &str, found: &str) -> bool {
    let (t, c) = (target.to_lowercase(), found.to_lowercase());
    [
        "live",
        "remix",
        "acoustic",
        "instrumental",
        "karaoke",
        "sped up",
        "slowed",
        "nightcore",
        "cover",
        "piano ver",
    ]
    .iter()
    .any(|v| c.contains(v) && !t.contains(v))
}

/// Both hold letters, and one holds the other.
fn hold(a: &str, b: &str) -> bool {
    !a.is_empty() && !b.is_empty() && (b.contains(a) || a.contains(b))
}

/// [clean]: the wanted title as [clean_title] gives it.
pub fn same_title(clean: &str, found: &str) -> bool {
    hold(&norm(clean), &norm(&clean_title(found)))
}

pub fn same_artist(artist: &str, found: &str) -> bool {
    hold(&norm(artist), &norm(found))
}

/// [artist] is one of the artists of "A, B & C feat. D".
pub(crate) fn among(artist: &str, found: &str) -> bool {
    ARTISTS.split(found).any(|a| same_artist(artist, trim(a)))
}

/// Writing systems in [s]: 1 Latin, 2 Han or kana, 4 Hangul, 8 other letters.
pub fn scripts(s: &str) -> u8 {
    s.chars().filter(|c| is_letter(*c)).fold(0, |m, c| m | script(c))
}

fn same_script(a: &str, b: &str) -> bool {
    scripts(a) & scripts(b) != 0
}

/// [s] as it sounds, in Hangul: kana and romaji read, Hangul as it is. None: kanji, or no name to read.
fn sound(s: &str) -> Option<String> {
    let read = match scripts(s) {
        1 => romaji_to_hangul(s),
        2 => kana_to_hangul(s),
        4 => Some(s.into()),
        _ => None,
    };
    read.map(|r| norm(&r)).filter(|r| !r.is_empty())
}

/// "요루시카", "ヨルシカ" and "Yorushika". False when either cannot be read.
fn sounds_same(a: &str, b: &str) -> bool {
    sound(a).is_some_and(|a| sound(b) == Some(a))
}

/// [artist] is one of the found ones, written the same or read the same.
pub(crate) fn by_the_artist(artist: &str, found: &str) -> bool {
    among(artist, found) || ARTISTS.split(found).any(|a| sounds_same(artist, trim(a)))
}

/// What a title may be called whole: itself, what stands before its brackets, what is in them, and the parts of
/// "좋은 날 - Good Day" or "좋은 날 / Good Day".
fn names(title: &str) -> Vec<String> {
    let title = clean_title(title);
    let mut l = vec![norm(&title), norm(&IN_BRACKETS.replace_all(&title, " "))];
    l.extend(IN_BRACKETS.captures_iter(&title).map(|m| norm(group(&m, 1))));
    l.extend(TITLE_PARTS.split(&title).map(norm));
    l.retain(|n| !n.is_empty());
    l
}

/// The found title is this one, not only one that holds it ("Love" in "Love Story"). [clean]: as in [same_title].
pub fn whole_title(clean: &str, found: &str) -> bool {
    let found = names(found);
    names(clean).iter().any(|n| found.contains(n))
}

/// A title few songs share: ten Latin letters, or two of any other script.
fn telling(title: &str) -> bool {
    let n = norm(title);
    n.chars().filter(|c| script(*c) != 1 && is_letter(*c)).count() >= 2 || n.chars().count() >= 10
}

/// The found title may be this one in another script: "花占い" and "hanauranai", "Yuukai Sink" and "融解sink". Not when
/// they can be compared and differ, nor for titles without a letter ("1999").
pub(crate) fn written_otherwise(title: &str, found: &str) -> bool {
    let (a, b) = (scripts(title), scripts(found));
    let both = a & b;
    if a == 0 || b == 0 || both == a && both == b {
        return false;
    }
    let part = |s: &str| -> String {
        let l = s.chars().filter(|c| is_letter(*c) && script(*c) & both != 0);
        l.flat_map(char::to_lowercase).collect()
    };
    both == 0 || hold(&part(title), &part(found))
}

/// The found title is one of [titles]: written the same, or read the same ("いばら", "イバラ").
pub(crate) fn titled(titles: &[String], found: &str) -> bool {
    let raw = trim(found);
    let is = |t: &String| same_title(t, found) || t == raw || sounds_same(t, &clean_title(found));
    titles.iter().any(is)
}

/// Not this song (user 12-01: a live track got a Chinese song's lyrics; a file got another song by the same artist): same
/// title and artist → this song; same title, artist unknown or in another script → this song when the title is the whole
/// one or a telling one, with close lengths, or (lengths unknown) both (12-25: "Love" by 아이유 got "Love Story"); same
/// title, another artist in the same script → only the exact title with close lengths (a cover); same artist, title in
/// another script → only with close lengths; otherwise not. No lyrics beat another song's.
pub fn unrelated(artist: &str, clean: &str, found_title: &str, found_artists: &str, lengths_close: bool) -> bool {
    if !same_title(clean, found_title) {
        return !among(artist, found_artists) || !lengths_close || same_script(clean, &clean_title(found_title));
    }
    if by_the_artist(artist, found_artists) {
        return false;
    }
    let found = clean_title(found_title);
    if !norm(found_artists).is_empty() && same_script(artist, found_artists) {
        return !(lengths_close && norm(clean) == norm(&found));
    }
    let whole = whole_title(clean, found_title);
    let shorter = if norm(clean).len() <= norm(&found).len() {
        clean
    } else {
        &found
    };
    !(if lengths_close {
        whole || telling(shorter)
    } else {
        whole && telling(clean)
    })
}

/// How much a hit that is not [unrelated] is less surely this song than one of the same title and artist, in ms of length:
/// the title only holds this one, or neither holds the other; the artist's name cannot be compared, or is another's.
pub fn doubt(artist: &str, clean: &str, found_title: &str, found_artists: &str) -> i64 {
    let title = if whole_title(clean, found_title) {
        0
    } else if same_title(clean, found_title) {
        2000
    } else {
        3000
    };
    title + if by_the_artist(artist, found_artists) { 0 } else { 1500 }
}

// ---- the title in its own script (user 12-01: "ado의 ibara면 등록명은 일본어라 못읽거든?")

/// Two lengths this close are the same recording's.
const SAME_MS: i64 = 2_000;

/// A title worth looking up: only Latin letters (and digits, spaces, punctuation).
pub fn is_latin_only(title: &str) -> bool {
    let letters = || title.chars().filter(|c| is_letter_unit(*c));
    letters().nth(1).is_some() && letters().all(|c| script(c) == 1)
}

pub fn is_japanese_title(s: &str) -> bool {
    s.chars().any(|c| matches!(c, 'ぁ'..='ヺ' | '一'..='鿿' | '㐀'..='䶿')) && !has_hangul(s)
}

/// "Ibara" and "イバラ": the same in Hangul. Kanji can't be read, so only kana titles compare.
pub fn reads_same(latin: &str, japanese: &str) -> bool {
    match (romaji_to_hangul(latin), kana_to_hangul(japanese)) {
        (Some(a), Some(b)) => norm(&a) == norm(&b),
        _ => false,
    }
}

/// A song a provider's search found.
#[derive(Clone, Debug)]
pub struct Found {
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
}

/// The title of the search hit that is this song in its own script: a song by the same artist whose title is in kana or
/// kanji, and either reads the same as this title or, the first such, is as long as this recording.
pub fn own_title(title: &str, artist: &str, duration_ms: i64, found: &[Found]) -> Option<String> {
    let mut by_length = None;
    for c in found
        .iter()
        .filter(|c| is_japanese_title(&c.title) && by_artist(artist, &c.artist))
    {
        let own = clean_title(&c.title);
        if reads_same(title, &own) {
            return Some(own);
        }
        if by_length.is_none() && duration_ms > 0 && c.duration_ms > 0 && (duration_ms - c.duration_ms).abs() <= SAME_MS
        {
            by_length = Some(own);
        }
    }
    by_length
}

/// (providers join a song's artists with commas or with spaces)
fn by_artist(artist: &str, names: &str) -> bool {
    same_artist(artist, names)
        || names
            .split(", ")
            .flat_map(|n| n.split(' '))
            .any(|n| same_artist(artist, n))
}

/// A song Genius's search found.
#[derive(Clone, Debug)]
pub struct GeniusHit {
    pub title: String,
    pub artists: String,
    /// A translation's page, not a song's.
    pub translation: bool,
}

/// Genius's "原題 (Romanized)" hit by the same artist whose bracketed part is [title].
pub fn own_title_in_genius(artist: &str, title: &str, hits: &[GeniusHit]) -> Option<String> {
    let want = norm(title);
    hits.iter()
        .filter(|h| !h.translation && same_artist(artist, &h.artists))
        .find_map(|h| {
            let whole = trim(&h.title);
            let (own, is) = match BRACKETED.captures(whole) {
                Some(m) => {
                    let own = trim(group(&m, 1));
                    (
                        own,
                        is_japanese_title(own) && (norm(trim(group(&m, 2))) == want || reads_same(title, own)),
                    )
                }
                None => (whole, is_japanese_title(whole) && reads_same(title, whole)),
            };
            is.then(|| own.into())
        })
}
