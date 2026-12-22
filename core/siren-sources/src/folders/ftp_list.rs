//! An FTP server's folder listing, line by line (docs/NETWORK_SOURCES_PLAN.md 3): MLSD's, which is the same everywhere, and
//! LIST's, which each server writes its own way (as `ls -l` does, with its several dates, or as Windows' `dir`). Lines are
//! bytes each read as a letter, so a name keeps its bytes whatever its encoding is.

use super::names;
use super::time::{self, DAY, day};
use siren_text::re;
use siren_text::regex::Regex;
use std::sync::LazyLock;

/// [name]: each byte a letter. [modified]: ms since 1970 in the server's time, 0 not known.
#[derive(Debug, PartialEq)]
pub(super) struct Row {
    pub name: String,
    pub dir: bool,
    pub size: i64,
    pub modified: i64,
}

fn usable(name: &str) -> bool {
    !matches!(name, "" | "." | "..") && !name.contains('/')
}

/// "type=file;size=123;modify=20261222133155; name"
pub(super) fn mlsd(line: &str) -> Option<Row> {
    let (facts, name) = line.split_once(' ')?;
    let fact = |k: &str| {
        let mut of = facts.split(';').filter_map(|f| f.split_once('='));
        of.rfind(|f| f.0.eq_ignore_ascii_case(k)).map(|f| f.1)
    };
    let name = name.trim_end_matches('\r').trim_end_matches('/');
    let name = name.rsplit('/').next().unwrap_or_default();
    let dir = match fact("type")?.to_ascii_lowercase().as_str() {
        "dir" => true,
        "file" => false,
        _ => return None,
    };
    if !usable(name) {
        return None;
    }
    let modified = fact("modify").and_then(|d| {
        let n = |from: usize, to: usize| d.get(from..to)?.parse::<i64>().ok();
        time::at(day(n(0, 4)?, n(4, 6)?, n(6, 8)?), n(8, 10)?, n(10, 12)?, n(12, 14)?)
    });
    Some(Row {
        name: name.into(),
        dir,
        size: if dir {
            0
        } else {
            fact("size").and_then(|s| s.parse().ok()).unwrap_or(0)
        },
        modified: modified.unwrap_or(0),
    })
}

// (only ASCII's own spaces and digits: the letters here are bytes)
static UNIX: LazyLock<Regex> = LazyLock::new(|| {
    re(concat!(
        r"^([-dl])[-rwxsStTlL]{9}[.+@]?(?-u:\s)+(?:[0-9]+(?-u:\s)+)?(?:[^\t-\r ](?s:.)*?(?-u:\s)+)?([0-9]+)(?-u:\s)+",
        r"(?:([0-9]{4})-([0-9]{2})-([0-9]{2})(?:(?-u:\s)+[0-9]{2}:[0-9]{2}(?::[0-9]{2}(?:\.[0-9]+)?)?(?:(?-u:\s)+[+-][0-9]{4})?)?",
        r"|([^\t-\r ]{1,8})(?-u:\s)+([0-9]{1,2})[^\t-\r ]{0,4}(?-u:\s)+([0-9]{4}|[0-9]{1,2}:[0-9]{2}))(?-u:\s)((?s:.)+)$",
    ))
});
static DOS: LazyLock<Regex> = LazyLock::new(|| {
    re(concat!(
        r"^([0-9]{2})-([0-9]{2})-([0-9]{4}|[0-9]{2})(?-u:\s)+([0-9]{1,2}):([0-9]{2})(?-u:\s)*([AaPp][Mm])?(?-u:\s)+",
        r"(?:(<DIR>)(?-u:\s)+|([0-9,.]+)(?-u:\s))((?s:.)+)$",
    ))
});

/// One LIST line, or None when it is none (a total, "."). `ls` shows a file's time of day for half a year and its year after
/// that, so only the day is taken: else every file would look changed once. [today] (days since 1970): for the year it leaves
/// out.
pub(super) fn list(line: &str, today: i64) -> Option<Row> {
    let line = line.trim_end_matches('\r');
    if let Some(m) = UNIX.captures(line) {
        let g = |i: usize| m.get(i).map_or("", |g| g.as_str());
        let n = |i: usize| g(i).parse::<i64>().unwrap_or(0);
        let link = g(1) == "l";
        let name = if link {
            g(9).split(" -> ").next().unwrap_or_default()
        } else {
            g(9)
        };
        // (a link to a folder may lead round in a circle: only a link that is a song or a picture is taken)
        if !usable(name) || link && !names::is_audio(name) && !names::is_image(name) {
            return None;
        }
        let at = if !g(3).is_empty() {
            day(n(3), n(4), n(5))
        } else {
            let start: String = g(6).chars().take(3).collect::<String>().to_ascii_lowercase();
            let digits = g(6).bytes().take_while(u8::is_ascii_digit).count();
            let month = match time::MONTHS.iter().position(|m| *m == start) {
                Some(i) => i as i64 + 1,
                None => g(6)[..digits].parse().unwrap_or(0),
            };
            if g(8).contains(':') {
                // (no year: the last such day, not one to come)
                let year = time::year(today);
                day(year, month, n(7)).and_then(|d| {
                    if d > today + 1 {
                        day(year - 1, month, n(7))
                    } else {
                        Some(d)
                    }
                })
            } else {
                day(n(8), month, n(7))
            }
        };
        let dir = g(1) == "d";
        return Some(Row {
            name: name.into(),
            dir,
            size: if dir { 0 } else { n(2) },
            modified: at.unwrap_or(0) * DAY,
        });
    }
    let m = DOS.captures(line)?;
    let g = |i: usize| m.get(i).map_or("", |g| g.as_str());
    let n = |i: usize| g(i).parse::<i64>().unwrap_or(0);
    if !usable(g(9)) {
        return None;
    }
    let year = match n(3) {
        y @ ..70 => 2000 + y,
        y @ ..100 => 1900 + y,
        y => y,
    };
    let hour = match g(6) {
        "" => n(4),
        half => n(4) % 12 + if half.eq_ignore_ascii_case("PM") { 12 } else { 0 },
    };
    let dir = !g(7).is_empty();
    let digits: String = g(8).chars().filter(char::is_ascii_digit).collect();
    Some(Row {
        name: g(9).into(),
        dir,
        size: digits.parse().unwrap_or(0),
        modified: time::at(day(year, n(1), n(2)), hour, n(5), 0).unwrap_or(0),
    })
}

#[cfg(test)]
mod tests {
    use super::super::fs::latin;
    use super::*;

    fn at(y: i64, m: i64, d: i64, h: i64, min: i64, s: i64) -> i64 {
        time::at(day(y, m, d), h, min, s).unwrap()
    }

    fn row(name: &str, dir: bool, size: i64, modified: i64) -> Option<Row> {
        Some(Row {
            name: name.into(),
            dir,
            size,
            modified,
        })
    }

    #[test]
    fn listings_of_every_kind_of_server() {
        let today = day(2026, 12, 22).unwrap();
        let l = |s: &str| list(s, today);
        let on = |y, m, d| at(y, m, d, 0, 0, 0);
        assert_eq!(
            l("-rw-r--r--    1 1000  100     31457280 Dec  1 09:30 01 - Song.flac"),
            row("01 - Song.flac", false, 31_457_280, on(2026, 12, 1))
        );
        // (no year: the last such day, not one to come)
        assert_eq!(
            l("-rw-r--r-- 1 u g 5 Dec 30 09:30 a.mp3").unwrap().modified,
            on(2025, 12, 30)
        );
        assert_eq!(
            l("drwxr-xr-x+  2 nas users   4096 Mar 05  2019 Two  spaces "),
            row("Two  spaces ", true, 0, on(2019, 3, 5))
        );
        // no group; an owner with a space; a long ISO date
        assert_eq!(
            l("-rwxrwxrwx 1 Domain Users 12 2024-01-02 03:04 a b.mp3"),
            row("a b.mp3", false, 12, on(2024, 1, 2))
        );
        assert_eq!(l("drwxrwxrwx   1 owner   0 Jan 10 2020 x").unwrap().name, "x");
        // Korean "ls": "12월 1"
        let month = latin("12월".as_bytes());
        assert_eq!(
            l(&format!("-rw-r--r-- 1 u g 5 {month} 1 09:30 a.mp3"))
                .unwrap()
                .modified,
            on(2026, 12, 1)
        );
        // the byte 0x85 is no end of a line
        let name = latin("明日.mp3".as_bytes());
        assert_eq!(l(&format!("-rw-r--r-- 1 u g 5 Dec 1 09:30 {name}")).unwrap().name, name);
        let mac = latin(siren_text::nfd("맥에서").as_bytes());
        assert!(mac.contains('\u{85}'));
        assert_eq!(l(&format!("-rw-r--r-- 1 u g 5 Dec 1 09:30 {mac}")).unwrap().name, mac);
        // links: to a song, not to a folder
        assert_eq!(
            l("lrwxrwxrwx 1 u g 5 Dec 1 09:30 s.mp3 -> ../s.mp3").unwrap().name,
            "s.mp3"
        );
        assert_eq!(l("lrwxrwxrwx 1 u g 5 Dec 1 09:30 up -> .."), None);
        // Windows (IIS)
        assert_eq!(
            l("12-22-26  01:05PM       <DIR>          Music"),
            row("Music", true, 0, at(2026, 12, 22, 13, 5, 0))
        );
        assert_eq!(
            l("12-22-2026  00:05            1,234,567 a.mp3").unwrap().size,
            1_234_567
        );
        for s in [
            "total 12",
            "",
            "drwxr-xr-x 1 u g 5 Dec 1 09:30 .",
            "drwxr-xr-x 1 u g 5 Dec 1 09:30 ..",
        ] {
            assert_eq!(l(s), None, "{s}");
        }
        assert_eq!(
            mlsd("Type=file;Size=5;Modify=20260102030405.123;UNIX.mode=0644; a; b.mp3"),
            row("a; b.mp3", false, 5, at(2026, 1, 2, 3, 4, 5))
        );
        assert_eq!(mlsd("type=cdir;modify=20260102030405; /Music"), None);
        assert_eq!(mlsd("type=dir; .."), None);
    }
}
