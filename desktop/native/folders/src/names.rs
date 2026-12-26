//! What file and folder names say before the tags are read, and the names a scan looks for (Kotlin's NetNames).

use siren_text::regex::Regex;
use siren_text::{digit, is_digit_unit, is_space, re, trim};
use std::sync::LazyLock;

pub const AUDIO: [&str; 15] = [
    "mp3", "flac", "m4a", "mp4", "aac", "ogg", "oga", "opus", "wav", "aif", "aiff", "mka", "ape", "wv", "3gp",
];
const IMAGE: [&str; 4] = ["jpg", "jpeg", "png", "webp"];
/// A folder's picture names, best first.
const COVER: [&str; 4] = ["cover", "folder", "front", "album"];
/// Folders never walked: Windows' and NAS' own.
const SKIP: [&str; 7] = [
    "$recycle.bin",
    "system volume information",
    "@eadir",
    "#recycle",
    "#snapshot",
    "@recycle",
    "lost+found",
];

pub fn ext(name: &str) -> String {
    name.rsplit_once('.').map_or("", |(_, e)| e).to_lowercase()
}

pub fn is_audio(name: &str) -> bool {
    !name.starts_with("._") && AUDIO.contains(&ext(name).as_str())
}

pub fn is_image(name: &str) -> bool {
    !name.starts_with("._") && IMAGE.contains(&ext(name).as_str())
}

pub fn skip_dir(name: &str) -> bool {
    name.starts_with('.') || SKIP.contains(&name.to_lowercase().as_str())
}

fn stem(name: &str) -> &str {
    name.rsplit_once('.').map_or(name, |(s, _)| s)
}

/// The picture among a folder's that is named as its cover.
pub fn named_cover(images: &[String]) -> Option<&String> {
    COVER
        .iter()
        .find_map(|c| images.iter().find(|i| stem(i).to_lowercase() == *c))
}

/// The folder's cover among its pictures' names: a cover name first, else its only picture.
pub fn cover(images: &[String]) -> Option<&String> {
    named_cover(images).or(match images {
        [only] => Some(only),
        _ => None,
    })
}

/// Disc and track (0: not said) and title read off a file name: "01 - Title.flac", "1-03 Title.mp3", "2.05. Title.m4a".
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct FromName {
    pub disc: i32,
    pub track: i32,
    pub title: String,
}

pub fn from_name(file: &str) -> FromName {
    let base = trim(stem(file));
    let plain = || FromName {
        disc: 0,
        track: 0,
        title: if base.is_empty() { file } else { base }.to_owned(),
    };
    let Some((disc, track, rest)) = numbers(base) else {
        return plain();
    };
    let title = trim(trim(trim(rest).trim_start_matches(is_mark)).trim_start_matches(|c| is_mark(c) || c == ' '));
    if title.is_empty() {
        return plain();
    }
    FromName {
        disc,
        track,
        title: title.to_owned(),
    }
}

fn is_mark(c: char) -> bool {
    matches!(c, '-' | '.' | '_' | ')')
}

/// The numbers at the start, and what is after them. (Two digits or more, or one followed by a mark: "7 rings" stays a
/// title.)
fn numbers(s: &str) -> Option<(i32, i32, &str)> {
    let ends = |s: &str| s.starts_with(|c| is_mark(c) || is_space(c));
    let (n, count, rest) = number(s)?;
    if count <= 2
        && let Some(after) = rest.strip_prefix(['-', '.'])
        && let Some((t, 1..=3, rest)) = number(after)
        && ends(rest)
    {
        return Some((n, t, rest));
    }
    match count {
        2 | 3 if ends(rest) => Some((0, n, rest)),
        1 if trim(rest).starts_with(is_mark) => Some((0, n, rest)),
        _ => None,
    }
}

/// The digits at the start: their value, how many, and the rest.
fn number(s: &str) -> Option<(i32, usize, &str)> {
    let end = s.find(|c| !is_digit_unit(c)).unwrap_or(s.len());
    let count = s[..end].chars().count();
    let n = s[..end]
        .chars()
        .take(4)
        .fold(0, |n, c| n * 10 + digit(c).unwrap_or(0) as i32);
    (count > 0).then_some((n, count, &s[end..]))
}

/// The disc number when a folder holds one disc of an album ("CD1", "Disc 2", "디스크 3"), else 0.
pub fn disc_dir(name: &str) -> i32 {
    static DISC: LazyLock<Regex> =
        LazyLock::new(|| re(r"(?i)^\s*(?:disc|disk|cd|디스크)\s*[.#_-]?\s*([0-9]{1,2})\s*$"));
    DISC.captures(name).and_then(|c| c[1].parse().ok()).unwrap_or(0)
}

/// An album's name without the disc marker at its end, and the disc: "Best (Disc 2)", "Live CD 1", "Hits: Disk II".
/// (Kotlin's LocalLibrary.splitDisc)
pub fn split_disc(album: &str) -> Option<(String, i32)> {
    static DISC: LazyLock<Regex> = LazyLock::new(|| {
        re(r"(?i)^(.*?)[\s\-–—:_,]*[(\[]?\s*(?:disc|disk|cd|디스크)\s*[.#]?\s*([0-9]{1,2}|[ivx]{1,4})\s*[)\]]?\s*$")
    });
    let c = DISC.captures(trim(album))?;
    let base = trim(&c[1]);
    let n = &c[2];
    let disc = n.parse().unwrap_or_else(|_| roman(n));
    (!base.is_empty() && disc > 0).then(|| (base.to_owned(), disc))
}

fn roman(s: &str) -> i32 {
    let (mut total, mut prev) = (0, 0);
    for c in s.chars().rev() {
        let v = match c.to_ascii_uppercase() {
            'I' => 1,
            'V' => 5,
            'X' => 10,
            _ => 0,
        };
        if v < prev {
            total -= v;
        } else {
            total += v;
            prev = v;
        }
    }
    total
}

/// A folder as the user typed it, the way paths are written here: "/" between names, none at either end.
pub fn clean_path(p: &str) -> String {
    p.replace('\\', "/")
        .split('/')
        .map(trim)
        .filter(|n| !n.is_empty() && *n != ".")
        .collect::<Vec<_>>()
        .join("/")
}

pub fn join(dir: &str, name: &str) -> String {
    if dir.is_empty() {
        name.to_owned()
    } else {
        format!("{dir}/{name}")
    }
}

/// The folder a path is in; "" for the root.
pub fn parent(path: &str) -> &str {
    path.rsplit_once('/').map_or("", |(d, _)| d)
}

/// The last name in a path.
pub fn last(path: &str) -> &str {
    path.rsplit_once('/').map_or(path, |(_, n)| n)
}

/// The first 16 hex digits of SHA-1: songs' and albums' ids (a name for things, no secret).
pub fn hash(s: &str) -> String {
    sha1(s.as_bytes())[..2].iter().map(|w| format!("{w:08x}")).collect()
}

fn sha1(data: &[u8]) -> [u32; 5] {
    let mut h: [u32; 5] = [0x6745_2301, 0xefcd_ab89, 0x98ba_dcfe, 0x1032_5476, 0xc3d2_e1f0];
    let mut m = data.to_vec();
    m.push(0x80);
    m.resize((m.len() + 8).next_multiple_of(64), 0);
    let end = m.len() - 8;
    m[end..].copy_from_slice(&(data.len() as u64 * 8).to_be_bytes());
    for block in m.as_chunks::<64>().0 {
        let mut w = [0u32; 80];
        for (w, b) in w.iter_mut().zip(block.as_chunks::<4>().0) {
            *w = u32::from_be_bytes(*b);
        }
        for i in 16..80 {
            w[i] = (w[i - 3] ^ w[i - 8] ^ w[i - 14] ^ w[i - 16]).rotate_left(1);
        }
        let [mut a, mut b, mut c, mut d, mut e] = h;
        for (i, w) in w.iter().enumerate() {
            let (f, k) = match i {
                0..20 => ((b & c) | (!b & d), 0x5a82_7999),
                20..40 => (b ^ c ^ d, 0x6ed9_eba1),
                40..60 => ((b & c) | (b & d) | (c & d), 0x8f1b_bcdc),
                _ => (b ^ c ^ d, 0xca62_c1d6u32),
            };
            let t = a
                .rotate_left(5)
                .wrapping_add(f)
                .wrapping_add(e)
                .wrapping_add(k)
                .wrapping_add(*w);
            (e, d, c, b, a) = (d, c, b.rotate_left(30), a, t);
        }
        for (h, v) in h.iter_mut().zip([a, b, c, d, e]) {
            *h = h.wrapping_add(v);
        }
    }
    h
}

#[cfg(test)]
mod tests {
    use super::*;

    fn named(disc: i32, track: i32, title: &str) -> FromName {
        FromName {
            disc,
            track,
            title: title.to_owned(),
        }
    }

    // ---- the phone's own tests (NetNamesTest), with their expected values

    #[test]
    fn numbers_come_off_titles() {
        assert_eq!(from_name("01 - Title.flac"), named(0, 1, "Title"));
        assert_eq!(from_name("1-03 Title.mp3"), named(1, 3, "Title"));
        assert_eq!(from_name("2.05. Title.m4a"), named(2, 5, "Title"));
        assert_eq!(from_name("07. Title.mp3"), named(0, 7, "Title"));
        assert_eq!(from_name("3 - Title.mp3"), named(0, 3, "Title"));
        assert_eq!(from_name("12 봄날.flac"), named(0, 12, "봄날"));
    }

    #[test]
    fn titles_that_start_with_a_number_stay() {
        for (file, title) in [
            ("7 rings.mp3", "7 rings"),
            ("1979.mp3", "1979"),
            ("24K Magic.flac", "24K Magic"),
            ("Title.mp3", "Title"),
            ("01 -.mp3", "01 -"),
            (".mp3", ".mp3"),
        ] {
            assert_eq!(from_name(file), named(0, 0, title));
        }
    }

    #[test]
    fn music_and_pictures_by_extension() {
        assert!(is_audio("a.FLAC") && is_audio("b.m4a") && is_audio("c.opus"));
        assert!(!is_audio("cover.jpg") && !is_audio("._a.flac") && !is_audio("notes.txt") && !is_audio("mp3"));
        assert!(is_image("Folder.JPG"));
    }

    #[test]
    fn cover_picture_pick() {
        let pick = |l: &[&str]| cover(&l.iter().map(|s| s.to_string()).collect::<Vec<_>>()).cloned();
        assert_eq!(
            pick(&["back.jpg", "Cover.jpg", "folder.png"]).as_deref(),
            Some("Cover.jpg")
        );
        assert_eq!(pick(&["back.jpg", "folder.png"]).as_deref(), Some("folder.png"));
        assert_eq!(pick(&["scan.jpg"]).as_deref(), Some("scan.jpg"));
        assert_eq!(pick(&["back.jpg", "inlay.jpg"]), None);
        assert_eq!(pick(&[]), None);
    }

    #[test]
    fn disc_folders_and_skipped_folders() {
        assert_eq!(
            [
                disc_dir("CD2"),
                disc_dir("Disc 1"),
                disc_dir("디스크 3"),
                disc_dir("Abbey Road")
            ],
            [2, 1, 3, 0]
        );
        assert!(skip_dir(".git") && skip_dir("$RECYCLE.BIN") && skip_dir("@eaDir"));
        assert!(!skip_dir("Music"));
    }

    #[test]
    fn typed_folders_are_cleaned() {
        assert_eq!(clean_path("\\Music\\Albums\\"), "Music/Albums");
        assert_eq!(clean_path("/"), "");
        assert_eq!(clean_path(" a / b "), "a/b");
    }

    // ---- the port's own

    #[test]
    fn ids_are_sha_1() {
        // (from Java's MessageDigest, by way of Python's hashlib)
        assert_eq!(hash(""), "da39a3ee5e6b4b0d");
        assert_eq!(hash("abc"), "a9993e364706816a");
        assert_eq!(hash("Music/Artist/Album/01 - One.flac"), "658eabc064143689");
        for (n, h) in [
            (55, "c1c8bbdc22796e28"),
            (56, "c2db330f6083854c"),
            (57, "f08f24908d682555"),
            (63, "03f09f5b158a7a8c"),
            (64, "0098ba824b5c1642"),
            (119, "ee971065aaa017e0"),
            (120, "f34c1488385346a5"),
            (1000, "291e9a6c66994949"),
        ] {
            assert_eq!(hash(&"a".repeat(n)), h, "{n} letters");
        }
    }

    #[test]
    fn disc_markers_come_off_album_names() {
        let split = |s: &str| split_disc(s).map(|(b, n)| format!("{b}|{n}"));
        assert_eq!(split("Best (Disc 1)").as_deref(), Some("Best|1"));
        assert_eq!(split("Live - CD 12").as_deref(), Some("Live|12"));
        assert_eq!(split("Hits: Disk IV").as_deref(), Some("Hits|4"));
        assert_eq!(split("겨울 [디스크 2]").as_deref(), Some("겨울|2"));
        assert_eq!(
            [split("Disc 1"), split("Album"), split("Best (Disc 0)")],
            [None, None, None]
        );
    }
}
