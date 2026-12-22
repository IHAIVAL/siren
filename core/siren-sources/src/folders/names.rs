//! What a server's file names say before the tags are read (docs/NETWORK_SOURCES_PLAN.md 5.1 step 1), and the names the scan
//! looks for.

use siren_text::regex::Regex;
use siren_text::{digit, nfc, re, trim};
use std::sync::LazyLock;

/// The music files the phone's player plays (by extension, case ignored).
const AUDIO: [&str; 15] = [
    "mp3", "flac", "m4a", "mp4", "aac", "ogg", "oga", "opus", "wav", "aif", "aiff", "mka", "ape", "wv", "3gp",
];
const IMAGE: [&str; 4] = ["jpg", "jpeg", "png", "webp"];
/// A folder's picture names, best first.
const COVER: [&str; 4] = ["cover", "folder", "front", "album"];
/// Folders never walked: hidden ones, Windows' and NAS' own.
const SKIP: [&str; 7] = [
    "$recycle.bin",
    "system volume information",
    "@eadir",
    "#recycle",
    "#snapshot",
    "@recycle",
    "lost+found",
];

fn ext(name: &str) -> String {
    name.rfind('.')
        .map_or_else(String::new, |i| name[i + 1..].to_lowercase())
}

/// A name without its ending.
pub(super) fn stem(name: &str) -> &str {
    name.rfind('.').map_or(name, |i| &name[..i])
}

fn is(name: &str, kinds: &[&str]) -> bool {
    !name.starts_with("._") && kinds.contains(&&*ext(name))
}

pub fn is_audio(name: &str) -> bool {
    is(name, &AUDIO)
}

pub fn is_image(name: &str) -> bool {
    is(name, &IMAGE)
}

pub fn is_lyrics(name: &str) -> bool {
    is(name, &["lrc"])
}

pub fn skip_dir(name: &str) -> bool {
    name.starts_with('.') || SKIP.contains(&&*name.to_lowercase())
}

/// The folder's cover among its pictures, or None: a cover name first, else its only picture.
pub fn cover(images: &[String]) -> Option<&String> {
    COVER
        .iter()
        .find_map(|c| images.iter().find(|i| stem(i).to_lowercase() == *c))
        .or(if let [one] = images { Some(one) } else { None })
}

/// Read off a file name: "01 - Title.flac", "1-03 Title.mp3", "2.05. Title.m4a".
#[derive(Debug, PartialEq)]
pub struct FromName {
    pub disc: i32,
    pub track: i32,
    pub title: String,
}

/// A name for people: a Mac writes 한 as ㅎ+ㅏ+ㄴ in file names, which no search finds.
pub fn shown(name: &str) -> String {
    nfc(name)
}

pub fn from_name(file: &str) -> FromName {
    // (two digits or more, or one followed by a mark: "7 rings" stays a title)
    static NUMBERED: LazyLock<[Regex; 3]> = LazyLock::new(|| {
        [
            r"^(\d{1,2})[-.](\d{1,3})([\s._)-].*)$",
            r"^()(\d{2,3})([\s._)-].*)$",
            r"^()(\d)(\s*[-._)].*)$",
        ]
        .map(re)
    });
    const MARKS: [char; 5] = ['-', '.', '_', ')', ' '];
    let whole = shown(file);
    let base = trim(stem(&whole));
    let plain = |title: &str| FromName {
        disc: 0,
        track: 0,
        title: title.into(),
    };
    let numbered = NUMBERED.iter().find_map(|r| {
        let m = r.captures(base)?;
        let rest = m.get(3)?.as_str().trim_start_matches(char::is_whitespace);
        let rest = rest
            .trim_start_matches(['-', '.', '_', ')'])
            .trim_start_matches(char::is_whitespace);
        // (something must be left: the last mark, when there is nothing else)
        let title = trim(rest).trim_start_matches(MARKS);
        Some((int(&m[1]), int(&m[2]), title.to_owned()))
    });
    match numbered {
        None => plain(if base.is_empty() { &whole } else { base }),
        Some((.., title)) if title.is_empty() => plain(base),
        Some((disc, track, title)) => FromName { disc, track, title },
    }
}

/// Digits of any script as a number.
fn int(s: &str) -> i32 {
    s.chars().fold(0, |n, c| n * 10 + digit(c).unwrap_or(0) as i32)
}

/// The disc number when the folder holds one disc of an album ("CD1", "Disc 2", "디스크 3"), else 0.
pub fn disc_dir(name: &str) -> i32 {
    static DISC: LazyLock<Regex> = LazyLock::new(|| re(r"^\s*(?i:disc|disk|cd|디스크)\s*[.#_-]?\s*(\d{1,2})\s*$"));
    DISC.captures(name).map_or(0, |m| int(&m[1]))
}

/// "Name (Disc 2)" into its name and disc; None when an album's name ends in no disc marker.
pub fn split_disc(album: &str) -> Option<(&str, i32)> {
    static DISC: LazyLock<Regex> = LazyLock::new(|| {
        re(r"^(.*?)[\s\-–—:_,]*[(\[]?\s*(?i:disc|disk|cd|디스크)\s*[.#]?\s*(\d{1,2}|(?i:[ivx]{1,4}))\s*[)\]]?\s*$")
    });
    let m = DISC.captures(trim(album))?;
    let base = trim(m.get(1)?.as_str());
    let n = &m[2];
    let disc = if n.chars().all(|c| digit(c).is_some()) {
        int(n)
    } else {
        roman(n)
    };
    (!base.is_empty() && disc > 0).then_some((base, disc))
}

fn roman(s: &str) -> i32 {
    let (mut total, mut before) = (0, 0);
    for c in s.bytes().rev() {
        let v = match c.to_ascii_uppercase() {
            b'I' => 1,
            b'V' => 5,
            b'X' => 10,
            _ => 0,
        };
        if v < before {
            total -= v;
        } else {
            total += v;
            before = v;
        }
    }
    total
}

/// The first 16 hexadecimal digits of the SHA-1 of a text: songs' and albums' ids.
pub fn hash(s: &str) -> String {
    let d = ring::digest::digest(&ring::digest::SHA1_FOR_LEGACY_USE_ONLY, s.as_bytes());
    d.as_ref()[..8].iter().map(|b| format!("{b:02x}")).collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn named(disc: i32, track: i32, title: &str) -> FromName {
        FromName {
            disc,
            track,
            title: title.into(),
        }
    }

    #[test]
    fn numbers_come_off_titles() {
        assert_eq!(from_name("01 - Title.flac"), named(0, 1, "Title"));
        assert_eq!(from_name("1-03 Title.mp3"), named(1, 3, "Title"));
        assert_eq!(from_name("2.05. Title.m4a"), named(2, 5, "Title"));
        assert_eq!(from_name("07. Title.mp3"), named(0, 7, "Title"));
        assert_eq!(from_name("3 - Title.mp3"), named(0, 3, "Title"));
        assert_eq!(from_name("12 봄날.flac"), named(0, 12, "봄날"));
        assert_eq!(from_name("０１　봄날.flac"), named(0, 1, "봄날"));
        assert_eq!(from_name(&siren_text::nfd("12 봄날.flac")), named(0, 12, "봄날"));
        assert_eq!(from_name("1-2..mp3"), named(0, 0, "1-2."));
    }

    #[test]
    fn titles_that_start_with_a_number_stay() {
        for t in ["7 rings", "1979", "24K Magic", "Title"] {
            assert_eq!(from_name(&format!("{t}.mp3")), named(0, 0, t));
        }
        assert_eq!(from_name(".mp3"), named(0, 0, ".mp3"));
    }

    #[test]
    fn music_and_pictures_by_extension() {
        assert!(["a.FLAC", "b.m4a", "c.opus"].iter().all(|n| is_audio(n)));
        assert!(
            !["cover.jpg", "._a.flac", "notes.txt", "mp3"]
                .iter()
                .any(|n| is_audio(n))
        );
        assert!(is_image("Folder.JPG"));
    }

    #[test]
    fn a_cover_is_picked() {
        let pick = |l: &[&str]| cover(&l.iter().map(|s| s.to_string()).collect::<Vec<_>>()).cloned();
        assert_eq!(
            pick(&["back.jpg", "Cover.jpg", "folder.png"]).as_deref(),
            Some("Cover.jpg")
        );
        assert_eq!(pick(&["back.jpg", "folder.png"]).as_deref(), Some("folder.png"));
        assert_eq!(pick(&["scan.jpg"]).as_deref(), Some("scan.jpg"));
        assert_eq!((pick(&["back.jpg", "inlay.jpg"]), pick(&[])), (None, None));
    }

    #[test]
    fn disc_folders_and_skipped_folders() {
        assert_eq!(["CD2", "Disc 1", "디스크 3", "Abbey Road"].map(disc_dir), [2, 1, 3, 0]);
        assert_eq!(
            [".git", "$RECYCLE.BIN", "@eaDir", "Music"].map(skip_dir),
            [true, true, true, false]
        );
    }

    #[test]
    fn a_disc_comes_off_an_album() {
        let l = [
            "Best (Disc 2)",
            "Best - CD1",
            "앨범 디스크 2",
            "Best [Disc III]",
            "Best",
            "Disc 1",
        ];
        let want = [
            Some(("Best", 2)),
            Some(("Best", 1)),
            Some(("앨범", 2)),
            Some(("Best", 3)),
            None,
            None,
        ];
        assert_eq!(l.map(split_disc), want);
    }

    #[test]
    fn a_hash_is_the_first_half_of_sha_1() {
        assert_eq!(hash("abc"), "a9993e364706816a");
        assert_eq!(hash("a/b.flac"), hash("a/b.flac"));
        assert_ne!(hash("a/b.flac"), hash("a/c.flac"));
    }
}
