//! 폴백 모드 (2.8.0): a Spotify song that can't play is looked for on YouTube Music, and the row that surely is it is
//! taken. What a search came to and what is kept of it stays with the caller.

use crate::kana;
use crate::names::{before, norm};
use crate::ytm::LENGTH_SLACK_MS;
use regex::Regex;
use siren_text::{contains_ignoring_case, is_letter_or_digit_unit, is_letter_unit, len, re, trim};
use std::cmp::Reverse;
use std::collections::BTreeSet;
use std::sync::LazyLock;

/// The Spotify song looked for.
#[derive(Clone, Debug)]
pub struct Want {
    pub title: String,
    pub artist: String,
    pub album: String,
    pub duration_ms: i64,
}

/// What a YouTube Music row is; songs and videos play, the rest open a page.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Kind {
    Song,
    Video,
    Page,
}

/// A row of YouTube Music's answer.
#[derive(Clone, Debug)]
pub struct Row {
    pub kind: Kind,
    pub id: String,
    pub title: String,
    pub subtitle: String,
    pub artist: String,
    pub album: String,
    /// 0 when YouTube Music did not say.
    pub duration_ms: i64,
    /// What YouTube Music says the video is ("MUSIC_VIDEO_TYPE_ATV": a song's own audio).
    pub video_type: String,
}

impl Row {
    fn artist(&self) -> &str {
        if self.artist.is_empty() {
            &self.subtitle
        } else {
            &self.artist
        }
    }

    /// 0 for a song's own audio, 1 for a video.
    fn own_audio_first(&self) -> u8 {
        !self.video_type.ends_with("_ATV") as u8
    }

    /// A user's own upload (a lyric video, a cover, an edit), by what YouTube Music says the video is; a podcast's episode.
    fn upload(&self) -> bool {
        self.video_type.ends_with("_UGC") || self.video_type.contains("PODCAST")
    }
}

/// A song this close in length, by the same artist or of the same title, is the same song.
pub(crate) const CLOSE_MS: u64 = 3_000;

/// At most this many album pages are opened for one song.
const MAX_ALBUMS: usize = 3;

static FIRST_ARTIST: LazyLock<Regex> = LazyLock::new(|| re(r"\s*(?:,|&|·| feat\.? )\s*"));
pub(crate) static ARTISTS: LazyLock<Regex> =
    LazyLock::new(|| re(r"\s*(?:,|&|;|/|×| x | feat\.? | ft\.? |、| 및 | and )\s*"));
pub(crate) static NAME_IN_BRACKETS: LazyLock<Regex> = LazyLock::new(|| re(r"[(（\[]([^)）\]]+)[)）\]]"));
static BRACKETS: LazyLock<Regex> = LazyLock::new(|| re(r"[(（\[【]([^)）\]】]*)[)）\]】]"));
static GAPS: LazyLock<Regex> = LazyLock::new(|| re(r"[^\p{L}\p{N}]+"));
static VERSION_WORDS: LazyLock<Regex> = LazyLock::new(|| {
    re(concat!(
        r"(?i)\b(?:cover(?:ed)?|remix(?:ed)?|mix|live|slowed|reverb|sped ?up|nightcore|karaoke|instrumental|inst|acoustic|",
        r"off ?vocal|tv ?size|8d|lyrics?|reaction|amv|mad|piano|guitar|drum|orgel|music ?box|lo-?fi|arrange(?:d|ment)?|edit|demo|ver(?:sion)?|",
        // (01-02, the search set: 怪獣の花唄 was one row with its "- replica -" and its "(DOME TOUR 2026 …)")
        r"replica|tour|concert|unplugged|rehearsal|outtake|(?:first|home) take)\b"
    ))
});
/// (原曲歌手 "original singer: …": a karaoke label's take, b106's log: その血の運命 played as 歌っちゃ王's)
const VERSION_MARKS: [&str; 20] = [
    "커버",
    "라이브",
    "가사",
    "자막",
    "カバー",
    "ライブ",
    "歌ってみた",
    "弾いてみた",
    "叩いてみた",
    "カラオケ",
    "歌詞",
    "原曲歌手",
    "オルゴール",
    "ガイド",
    "インスト",
    "リミックス",
    "アレンジ",
    "콘서트",
    "コンサート",
    "ツアー",
];
/// Words of a part that only says it is the song as released.
const PLAIN_VERSION: [&str; 7] = ["single", "album", "original", "version", "ver", "mix", "the"];

/// Words of a live take's part that say nothing of which concert.
const CONCERT_PLAIN: [&str; 17] = [
    "live",
    "version",
    "ver",
    "recording",
    "recorded",
    "performance",
    "audio",
    "video",
    "official",
    "remaster",
    "remastered",
    "at",
    "in",
    "on",
    "from",
    "the",
    "a",
];

/// The title and the first artist, as they are searched for.
fn searched(title: &str, artist: &str) -> String {
    trim(&format!("{title} {}", before(artist, &FIRST_ARTIST))).into()
}

/// What to search YouTube Music for: the title and the first artist.
pub fn query(w: &Want) -> String {
    searched(&w.title, &w.artist)
}

/// What to search YouTube Music's albums for: the song's album and its first artist, when the album is known and is not
/// the song's own name.
pub fn album_query(w: &Want) -> Option<String> {
    let album = trim(&w.album);
    (!album.is_empty() && norm(album) != norm(&w.title)).then(|| searched(album, &w.artist))
}

/// The place in [found] of the row that is [w], None when none surely is. User 12-12 "풀백되는 노래 가끔 딴거 나옴" (a
/// stranger's cover video "Coda - Bloody Stream A…" played for Coda's BLOODY STREAM) and 12-13 "곡 누르면 정식곡 안나오고
/// 다른거 나옴". What YouTube Music's search really answers (CI probe 12-13): every row comes as a "song", uploads by
/// anyone included ("SPIN (Cover)", "SPIN - Kroi (slowed + reverb)"), told apart only by its video type. So:
/// - an upload by a user is never taken, nor a row whose title names another version ([other_version]: cover, live,
///   remix, slowed, karaoke, …) that the wanted title does not;
/// - a song's own audio comes before a music video;
///
/// and of what is left, in this order:
/// 1. the same title and artist, lengths within 15 s when both known;
/// 2. the same title within [CLOSE_MS], when the artist is written in another script (千葉雄喜 / Yuki Chiba); or the same
///    artist and the same album within [CLOSE_MS] with the title in another script, when one row only is so; or a title
///    that is the other's reading (2b, below);
/// 3. a video by the same artist whose title holds the song's as whole words, lengths within 15 s (an official music
///    video).
///
/// 2.8.2, user 12-13 on b106 "블러디 스트림 대체곡인데 왜 죠죠 그 피의 운명이 나오는거야": Coda's BLOODY STREAM played as
/// ジョジョ その血の記憶〜END OF THE WORLD by JO☆STARS ～TOMMY,Coda,JIN～. Rule 2 took "the same artist at the same length,
/// the title in another script" for the same song with no word that the titles were one: any other song of the
/// artist's, or of a group the artist sings in, of that length. Now the album has to be the same too; a song not surely
/// found is not played.
///
/// 2.8.5, user 12-13 on b108 "없는건 아닌데 못잡네" (ジョジョ〜その血の運命 and 裏切り者のレクイエム - Giorno Ver. marked 재생
/// 불가; YouTube has both). The live probe's rows for the two (run 49096664320): the songs are the first row of their
/// searches, as 'JOJO SONO CHINO SADAME' by '富永TOMMY弘明' and 'Uragirimonono Requiem Giorno Ver.' by '菅野祐悟', a
/// second later each: the title in Latin letters and the artist in kanji, the other way round from Spotify's list, so
/// neither name was the same and no rule took them. Rule 2b: a title that is the other's reading ([kana]), within
/// [CLOSE_MS], by the same artist or by one artist written in the other script; of several, the row of the song's album,
/// else none unless they are one song. ジョジョ その血の記憶 ("JoJo Sonochino Kioku～end of THE WORLD～", four artists) does
/// not read as その血の運命, and no Japanese title reads as BLOODY STREAM.
pub fn pick(w: &Want, found: &[Row]) -> Option<usize> {
    let mut seen = BTreeSet::new();
    let playable = |y: &Row| {
        y.kind != Kind::Page && !y.upload() && !other_version(&w.title, &y.title) && !lacks_version(&w.title, &y.title)
    };
    let mut rows: Vec<Read> = found
        .iter()
        .enumerate()
        .filter(|(_, y)| playable(y) && seen.insert(&y.id))
        .map(|(at, row)| Read::new(at, row))
        .collect();
    rows.sort_by_key(|y| y.row.own_audio_first());

    let title = norm(&w.title);
    let album = norm(&w.album);
    let artists = artist_names(&w.artist);
    let gap =
        |y: &Read| (w.duration_ms > 0 && y.row.duration_ms > 0).then(|| w.duration_ms.abs_diff(y.row.duration_ms));
    let near = |y: &Read| gap(y).unwrap_or(0) <= LENGTH_SLACK_MS as u64;
    let close = |y: &Read| gap(y).is_some_and(|g| g <= CLOSE_MS);
    let same_artist = |y: &Read| {
        artists
            .iter()
            .any(|a| y.artists.iter().any(|b| a == b || holds(a, b) || holds(b, a)))
    };
    let same_title = |y: &Read| !title.is_empty() && y.title == title;
    let same_album = |y: &Read| !album.is_empty() && norm(&y.row.album) == album;
    // (the same name written in another script, never another name in the same one: "SPIN" by Kroi is not "Spin" by Kurt
    // Darren of the same length, nor is an artist's other song of the same length this one)
    let other_script = |a: &str, b: &str| latin(a) != latin(b);
    // (a row that says which concert it is, when the wanted song does not: only at the same length)
    rows.retain(|y| close(y) || !names_a_concert(w, &y.row.title));
    let songs = || rows.iter().filter(|y| y.row.kind == Kind::Song);

    // (of several, the song's own audio first, then the nearest in length; a row of no known length after those)
    let itself = || {
        songs()
            .filter(|y| near(y) && same_title(y) && same_artist(y))
            .min_by_key(|y| (y.row.own_audio_first(), gap(y).unwrap_or(LENGTH_SLACK_MS as u64)))
    };
    // (the artist under another script's name: the row of the song's album, else the one artist so named; two artists
    // with that title at that length, one is a cover and which is not known)
    let artist_elsewhere = || {
        let c: Vec<&Read> = songs()
            .filter(|y| close(y) && same_title(y) && other_script(&w.artist, y.row.artist()))
            .collect();
        c.iter()
            .find(|y| same_album(y))
            .or_else(|| c.first().filter(|f| c.iter().all(|y| y.artists == f.artists)))
            .copied()
    };
    let title_elsewhere = || {
        let mut c =
            songs().filter(|y| close(y) && same_artist(y) && same_album(y) && other_script(&w.title, &y.row.title));
        c.next().filter(|_| c.next().is_none())
    };
    // (the title's reading, by the same artist or by one artist under the other script's name)
    let by_reading = || {
        let c: Vec<&Read> = songs()
            .filter(|y| {
                close(y)
                    && kana::same(&w.title, &y.row.title)
                    && (same_artist(y) || (other_script(&w.artist, y.row.artist()) && artists.len() == y.artists.len()))
            })
            .collect();
        c.iter()
            .find(|y| same_album(y))
            .or_else(|| {
                c.first()
                    .filter(|f| c.iter().all(|y| y.title == f.title && y.artists == f.artists))
            })
            .copied()
    };
    // (the title's words whole in a video's: "SPIN" is not in "Spinning Around")
    let its_video = || {
        let words_wanted = words(&w.title);
        rows.iter().find(|y| {
            near(y) && same_artist(y) && !trim(&words_wanted).is_empty() && words(&y.row.title).contains(&words_wanted)
        })
    };
    itself()
        .or_else(artist_elsewhere)
        .or_else(title_elsewhere)
        .or_else(by_reading)
        .or_else(its_video)
        .map(|y| y.at)
}

/// A row with its names read once.
struct Read<'a> {
    /// Its place in the answer.
    at: usize,
    row: &'a Row,
    title: String,
    artists: BTreeSet<String>,
}

impl Read<'_> {
    fn new(at: usize, row: &Row) -> Read<'_> {
        Read {
            at,
            row,
            title: norm(&row.title),
            artists: artist_names(row.artist()),
        }
    }
}

/// An artist's name holds another's.
pub(crate) fn holds(a: &str, b: &str) -> bool {
    len(b) >= 3 && a.contains(b)
}

/// A title as its words, a space each side of every one: lowercase, whatever is not a letter or digit a gap.
pub(crate) fn words(t: &str) -> String {
    format!(" {} ", GAPS.replace_all(&t.to_lowercase(), " ").trim_matches(' '))
}

/// Written in Latin letters only (no kana, kanji or Hangul).
pub(crate) fn latin(s: &str) -> bool {
    !s.chars().any(|c| c > '\u{24f}' && is_letter_unit(c))
}

/// [found] names a version (a cover, a live take, a remix, …) that the [want]ed title does not. 3.8.1: a part that only
/// says it is the song as released ("(Original Mix)", "- Single Version", "- Album Ver.") names none.
pub fn other_version(want: &str, found: &str) -> bool {
    let f = without_as_released(found);
    VERSION_WORDS
        .find_iter(&f)
        .any(|m| !contains_ignoring_case(want, m.as_str()))
        || VERSION_MARKS.iter().any(|m| f.contains(m) && !want.contains(m))
}

/// [t] with a space for each of its parts (in brackets, or after " - " up to the next part) that says only it is the
/// song as released.
pub(crate) fn without_as_released(t: &str) -> String {
    const DASH: &str = " - ";
    let opens = |c: char| "(（[【".contains(c);
    let mut out = String::with_capacity(t.len());
    let mut rest = t;
    while let Some(c) = rest.chars().next() {
        let part = if opens(c) {
            rest.find([')', '）', ']', '】'])
                .map(|i| i + rest[i..].chars().next().map_or(0, char::len_utf8))
        } else if let Some(after) = rest.strip_prefix(DASH) {
            let end = after
                .char_indices()
                .find(|(i, c)| opens(*c) || after[*i..].starts_with(DASH))
                .map_or(after.len(), |(i, _)| i);
            Some(DASH.len() + end)
        } else {
            None
        };
        let n = part.unwrap_or(c.len_utf8());
        out.push_str(if part.is_some() && as_released(&rest[..n]) {
            " "
        } else {
            &rest[..n]
        });
        rest = &rest[n..];
    }
    out
}

/// Every word of [part] is [PLAIN_VERSION]'s and one says which release ("Mix" or "Ver." alone does not).
fn as_released(part: &str) -> bool {
    let w = words(part);
    let mut ws = w.trim_matches(' ').split(' ');
    ws.clone().all(|x| PLAIN_VERSION.contains(&x)) && ws.any(|x| matches!(x, "single" | "album" | "original"))
}

/// The [want]ed title names a version of its own (after " - ", or in brackets: "- Giorno Ver.", "(EDM ARRANGE VER.)")
/// and [found] does not hold every word of it. b106's log: 裏切り者のレクイエム - Giorno Ver. played as the Diavolo Ver.,
/// CRAZY NOISY BIZARRE TOWN - EDM ARRANGE VER. as the song without it.
pub fn lacks_version(want: &str, found: &str) -> bool {
    let tail = want.find(" - ").filter(|i| *i > 0).map(|i| &want[i + 3..]);
    let parts = tail.into_iter().chain(
        BRACKETS
            .captures_iter(want)
            .filter_map(|m| m.get(1))
            .map(|m| m.as_str()),
    );
    let have = words(found);
    // ("- Single Version", "(Original Mix)", "- Album Ver.": the song as it is everywhere, nothing to hold)
    parts
        .filter(|p| VERSION_WORDS.is_match(p) || VERSION_MARKS.iter().any(|m| p.contains(m)))
        .any(|p| {
            let ws = words(p);
            let ws = ws.split(' ').filter(|x| !x.is_empty());
            ws.clone().any(|x| !PLAIN_VERSION.contains(&x)) && ws.clone().any(|x| !have.contains(&format!(" {x} ")))
        })
}

/// A live take whose title says where or when it was played ("(Live at The Forum, Los Angeles, CA, 1976)"), by words
/// that [w], a live take too, has in neither its title nor its album. "(Live)" alone is any of an artist's concerts:
/// 01-02, a file "Hotel California (Live)" was one row with three concerts of 1976, 1980 and 2018.
fn names_a_concert(w: &Want, found: &str) -> bool {
    let known = words(&format!("{} {}", w.title, w.album));
    let tail = found.find(" - ").filter(|i| *i > 0).map(|i| &found[i + 3..]);
    let mut parts = tail.into_iter().chain(
        BRACKETS
            .captures_iter(found)
            .filter_map(|m| m.get(1))
            .map(|m| m.as_str()),
    );
    parts.any(|p| {
        let p = words(p);
        p.contains(" live ")
            && p.trim_matches(' ')
                .split(' ')
                .any(|x| !CONCERT_PLAIN.contains(&x) && !known.contains(&format!(" {x} ")))
    })
}

/// An artist line's names: each artist, and for "sana (sajou no hana)" both the name and the one in brackets (YouTube
/// Music and Spotify each list such an artist under either).
pub(crate) fn artist_names(a: &str) -> BTreeSet<String> {
    let mut out = BTreeSet::new();
    for part in ARTISTS.split(a) {
        out.insert(norm(part));
        out.extend(
            NAME_IN_BRACKETS
                .captures_iter(part)
                .filter_map(|m| m.get(1))
                .map(|m| plain(m.as_str())),
        );
    }
    out.remove("");
    out
}

/// A text as letters and digits only (its brackets kept: 「夜に駆ける」).
pub(crate) fn plain(t: &str) -> String {
    t.to_lowercase()
        .chars()
        .filter(|c| is_letter_or_digit_unit(*c))
        .collect()
}

/// The places in [found] of the albums whose pages are worth opening for [w], the likeliest first and at most
/// [MAX_ALBUMS]: those by the song's artist, or named as the song or its album.
pub fn albums(w: &Want, found: &[Row]) -> Vec<usize> {
    let (title, album, artists) = (norm(&w.title), norm(&w.album), artist_names(&w.artist));
    let score = |a: &Row| {
        let by = plain(&format!("{} {}", a.artist, a.subtitle));
        let t = norm(&a.title);
        let named = if (!album.is_empty() && t == album) || t == title {
            2
        } else if len(&title) >= 3 && plain(&a.title).contains(&title) {
            1
        } else {
            0
        };
        named
            + if artists.iter().any(|x| len(x) >= 2 && by.contains(x.as_str())) {
                3
            } else {
                0
            }
    };
    let mut out: Vec<(usize, i32)> = found.iter().map(score).enumerate().filter(|(_, s)| *s >= 2).collect();
    out.sort_by_key(|(_, s)| Reverse(*s));
    out.into_iter().take(MAX_ALBUMS).map(|(i, _)| i).collect()
}
