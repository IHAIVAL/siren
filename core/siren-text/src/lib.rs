//! Text as the app's Kotlin treats it, in one place: what is a letter, a space, a text's length (in UTF-16 units), the
//! phone's regular expressions, and org.json's lenient reading ([json]). The rules moved here give the answers they
//! gave in Kotlin on the phone (docs/RUST_PC_PLAN.md §5.1), and most differences between the two are in these functions.

pub mod json;
pub mod number;
pub mod web;

pub use regex;
use regex::Regex;
use std::sync::LazyLock;
use unicode_normalization::UnicodeNormalization;

/// `.` of the phone's regular expressions: every character but the line ends (Rust's `.` leaves out only `\n`).
pub const DOT: &str = r"[^\n-\r\x{85}\x{2028}\x{2029}]";

/// `$` of the phone's regular expressions: the end, or the last line end before it (Rust's `$` is the end only). What it
/// matches of that line end is part of the match here.
pub const END: &str = r"(?:\r\n|[\n-\r\x{85}\x{2028}\x{2029}])?$";

/// A pattern of the source code, made once.
pub fn re(pattern: &str) -> Regex {
    Regex::new(pattern).unwrap_or_else(|e| panic!("{e}"))
}

/// Characters of a Unicode class, as ranges in order.
pub struct Class(Vec<(char, char)>);

impl Class {
    /// `\p{..}` in the regular expressions' own spelling.
    fn new(class: &str) -> Class {
        match regex_syntax::parse(class).expect("a class").kind() {
            regex_syntax::hir::HirKind::Class(regex_syntax::hir::Class::Unicode(c)) => {
                Class(c.ranges().iter().map(|r| (r.start(), r.end())).collect())
            }
            k => panic!("not a class: {k:?}"),
        }
    }

    pub fn has(&self, c: char) -> bool {
        self.range(c).is_some()
    }

    fn range(&self, c: char) -> Option<(char, char)> {
        let i = self.0.partition_point(|r| r.1 < c);
        self.0.get(i).copied().filter(|r| r.0 <= c)
    }
}

static LETTERS: LazyLock<Class> = LazyLock::new(|| Class::new(r"\p{L}"));
static DIGITS: LazyLock<Class> = LazyLock::new(|| Class::new(r"\p{Nd}"));
static LATIN: LazyLock<Class> = LazyLock::new(|| Class::new(r"\p{Latin}"));
static HAN_KANA: LazyLock<Class> = LazyLock::new(|| Class::new(r"[\p{Han}\p{Hiragana}\p{Katakana}]"));
static HANGUL: LazyLock<Class> = LazyLock::new(|| Class::new(r"\p{Hangul}"));

/// A letter of any script (Java's `Character.isLetter(codePoint)`).
pub fn is_letter(c: char) -> bool {
    if c.is_ascii() {
        c.is_ascii_alphabetic()
    } else {
        LETTERS.has(c)
    }
}

/// A character of one UTF-16 unit. Kotlin's `Char` tests look at one unit at a time, so what lies beyond (emoji, 𠮷) is
/// neither a letter nor a digit to them.
fn one_unit(c: char) -> bool {
    (c as u32) < 0x10000
}

/// Kotlin's `Char.isLetter()`.
pub fn is_letter_unit(c: char) -> bool {
    one_unit(c) && is_letter(c)
}

/// Kotlin's `Char.isDigit()`.
pub fn is_digit_unit(c: char) -> bool {
    if c.is_ascii() {
        c.is_ascii_digit()
    } else {
        one_unit(c) && DIGITS.has(c)
    }
}

/// Kotlin's `Char.isLetterOrDigit()`.
pub fn is_letter_or_digit_unit(c: char) -> bool {
    is_letter_unit(c) || is_digit_unit(c)
}

/// The value of a decimal digit of any script (each script's ten stand in a row from its zero).
pub fn digit(c: char) -> Option<u32> {
    if c.is_ascii() {
        c.to_digit(10)
    } else {
        DIGITS.range(c).map(|(zero, _)| (c as u32 - zero as u32) % 10)
    }
}

/// Kotlin's `Char.isWhitespace()`.
pub fn is_space(c: char) -> bool {
    matches!(c, '\t'..='\r' | '\u{1c}'..=' ' | '\u{a0}' | '\u{1680}' | '\u{2000}'..='\u{200a}' | '\u{2028}' | '\u{2029}' | '\u{202f}' | '\u{205f}' | '\u{3000}')
}

/// Kotlin's `trim()`.
pub fn trim(s: &str) -> &str {
    s.trim_matches(is_space)
}

/// Kotlin's `isBlank()`.
pub fn is_blank(s: &str) -> bool {
    s.chars().all(is_space)
}

/// Writing systems of a letter: 1 Latin, 2 Han or kana, 4 Hangul, 8 others.
pub fn script(c: char) -> u8 {
    if c.is_ascii() || LATIN.has(c) {
        1
    } else if HAN_KANA.has(c) {
        2
    } else if HANGUL.has(c) {
        4
    } else {
        8
    }
}

/// Kotlin's `length`: UTF-16 units.
pub fn len(s: &str) -> usize {
    s.chars().map(char::len_utf16).sum()
}

/// The UTF-16 units of a text: where Kotlin counts places in it.
pub fn units(s: &str) -> Vec<u16> {
    s.encode_utf16().collect()
}

/// Kotlin's `indexOf(part, from)`.
pub fn find_units(s: &[u16], part: &[u16], from: usize) -> Option<usize> {
    if part.is_empty() {
        return Some(from.min(s.len()));
    }
    s.get(from..)?
        .windows(part.len())
        .position(|w| w == part)
        .map(|i| from + i)
}

/// Kotlin's `take(n)`, not cutting a character in two.
pub fn take(s: &str, n: usize) -> &str {
    let mut left = n;
    for (i, c) in s.char_indices() {
        if c.len_utf16() > left {
            return &s[..i];
        }
        left -= c.len_utf16();
    }
    s
}

pub fn nfkc(s: &str) -> String {
    s.nfkc().collect()
}

pub fn nfc(s: &str) -> String {
    s.nfc().collect()
}

pub fn nfd(s: &str) -> String {
    s.nfd().collect()
}

/// Two characters the same but for case, as Java compares them one by one.
fn same_letter(a: char, b: char) -> bool {
    fn one(mut i: impl Iterator<Item = char>, or: char) -> char {
        match (i.next(), i.next()) {
            (Some(c), None) => c,
            _ => or,
        }
    }
    if a == b {
        return true;
    }
    let (a, b) = (one(a.to_uppercase(), a), one(b.to_uppercase(), b));
    a == b || one(a.to_lowercase(), a) == one(b.to_lowercase(), b)
}

/// Kotlin's `equals(ignoreCase = true)`.
pub fn same_ignoring_case(a: &str, b: &str) -> bool {
    let (mut x, mut y) = (a.chars(), b.chars());
    loop {
        match (x.next(), y.next()) {
            (None, None) => return true,
            (Some(p), Some(q)) if same_letter(p, q) => {}
            _ => return false,
        }
    }
}

/// Kotlin's `contains(part, ignoreCase = true)`.
pub fn contains_ignoring_case(s: &str, part: &str) -> bool {
    let starts = |t: &str| {
        let mut c = t.chars();
        part.chars().all(|p| c.next().is_some_and(|q| same_letter(p, q)))
    };
    starts(s) || s.char_indices().any(|(i, c)| starts(&s[i + c.len_utf8()..]))
}

/// A Hangul syllable.
pub fn is_hangul(c: char) -> bool {
    matches!(c, '가'..='힣')
}

pub fn has_hangul(s: &str) -> bool {
    s.chars().any(is_hangul)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn letters_and_digits_are_kotlins() {
        assert!(
            is_letter_unit('ー')
                && is_letter_unit('가')
                && is_letter_unit('ª')
                && !is_letter_unit('Ⅳ')
                && !is_letter_unit('①')
        );
        // beyond one UTF-16 unit: a letter by its code point, not to a Kotlin Char
        assert!(is_letter('𠮷') && !is_letter_unit('𠮷'));
        assert!(is_digit_unit('９') && !is_digit_unit('²'));
        assert_eq!(
            [digit('7'), digit('７'), digit('٣'), digit('x')],
            [Some(7), Some(7), Some(3), None]
        );
    }

    #[test]
    fn spaces_are_kotlins() {
        assert_eq!(trim("\u{3000}\u{a0} a\u{1f}\n"), "a");
        // (Rust's own whitespace has the next line, Java's has not)
        assert_eq!(trim("\u{85}a"), "\u{85}a");
        assert!(is_blank("") && !is_blank("\u{200b}"));
    }

    #[test]
    fn lengths_are_utf16() {
        assert_eq!(len("a가🎵"), 4);
        assert_eq!(take("a🎵b", 2), "a");
        assert_eq!(take("a🎵b", 3), "a🎵");
        assert_eq!(take("ab", 5), "ab");
    }

    #[test]
    fn case_is_ignored_a_character_at_a_time() {
        assert!(
            contains_ignoring_case("a COVER song", "cover")
                && contains_ignoring_case("", "")
                && !contains_ignoring_case("cove", "cover")
        );
        assert!(same_ignoring_case("Éa", "éA") && !same_ignoring_case("a", "ab") && !same_ignoring_case("ß", "ss"));
    }

    #[test]
    fn scripts() {
        assert_eq!(
            ['a', 'é', 'あ', '漢', '가', 'я', 'ー'].map(script),
            [1, 1, 2, 2, 4, 8, 8]
        );
    }
}
