//! A page's lines (Namuwiki, a blog, a lyric site) read as an original and its Korean line.

use crate::hangul::{is_han, kana_to_hangul, one_space};
use regex::Regex;
use siren_text::{has_hangul, is_digit_unit, is_hangul, is_letter_unit, len, re, trim};
use std::collections::HashMap;
use std::sync::LazyLock;

/// [ko] the translation, [pron] how it sounds in Hangul when the page gives both (the first of two Korean lines, user 12-01).
#[derive(Clone, Debug, PartialEq)]
pub struct PageLine {
    pub orig: String,
    pub ko: Option<String>,
    pub pron: Option<String>,
}

/// A footnote mark in a line ("속[6]", "[주 3]", "[*]", "(주1)"; b84, user 12-12 "주석도 텍스트로 가져오네"), and on any web page
/// a bare one ("판단*이라네", "※", "†", "¹"; b87, user 12-12 風神 "여기도 주석 딸려옴"). A star between two Latin letters
/// ("f*ck") is part of the word and stays.
static FOOTNOTE: LazyLock<Regex> =
    LazyLock::new(|| re(r"\s*\[(?:[0-9]{1,3}|주\s*[0-9]{1,3}|\*{1,3}|[a-z])\]|\s*\(주\s*[0-9]{1,3}\)|[¹²³⁴⁵⁶⁷⁸⁹⁰]+"));
static STARS: LazyLock<Regex> = LazyLock::new(|| re(r"[*＊※†‡]+"));
static MARKS: &[char] = &[
    '[', '(', '*', '＊', '※', '†', '‡', '¹', '²', '³', '⁴', '⁵', '⁶', '⁷', '⁸', '⁹', '⁰',
];
static FOOTNOTE_LINE: LazyLock<Regex> =
    LazyLock::new(|| re(r"^\s*(?:\[(?:[0-9]{1,3}|주\s*[0-9]{1,3}|\*{1,3})\]|\(주\s*[0-9]{1,3}\)|[*＊※†‡]{1,3}\s)"));
static PART: LazyLock<Regex> = LazyLock::new(|| re(r"^\[[^\[\]]{1,24}\]$"));
static NOT_ROMAJI: LazyLock<Regex> = LazyLock::new(|| re(r"[^a-zāīūēō']+"));

/// A footnote's own line at a page's foot ("[6] 夢の中: …", "* 판단: …", "※ 의역").
pub fn is_footnote_line(s: &str) -> bool {
    FOOTNOTE_LINE.is_match(s)
}

/// [s] without its footnote marks.
pub fn no_footnotes(s: &str) -> String {
    if !s.contains(MARKS) {
        return s.into();
    }
    let u = FOOTNOTE.replace_all(s, "");
    let latin = |c: Option<char>| c.is_some_and(|c| c.is_ascii_alphabetic());
    let mut t = String::with_capacity(u.len());
    let mut from = 0;
    for m in STARS.find_iter(&u) {
        let in_word = latin(u[..m.start()].chars().next_back()) && latin(u[m.end()..].chars().next());
        t.push_str(&u[from..if in_word { m.end() } else { m.start() }]);
        from = m.end();
    }
    t.push_str(&u[from..]);
    one_space(&t)
}

pub fn has_letters(s: &str) -> bool {
    s.chars().filter(|c| is_letter_unit(*c)).nth(1).is_some()
}

/// A heading in a lyrics article (작사, 번역, 출처 …), not a lyric; also a part's mark on a line of its own ("[Intro]",
/// "[Verse 1]", "[후렴]"; 3.0.1 N6, back shot's article).
pub fn is_meta_line(s: &str) -> bool {
    let t = trim(s);
    PART.is_match(t)
        || [
            "작사", "작곡", "편곡", "가수", "발매", "수록", "번역", "출처", "원문", "해석", "편집", "분류:",
        ]
        .iter()
        .any(|h| t.starts_with(h))
}

/// A Japanese line's sound in Latin letters ("kakusanaide oshiete"): Latin only, at least two words, nearly every word
/// romaji syllables (English words such as "your back shot" are not). 3.0.1 N6: such a line between an original and its
/// Korean line is its pronunciation, not the next original.
pub fn is_romaji_line(s: &str) -> bool {
    if s.chars()
        .any(|c| is_letter_unit(c) && !c.is_ascii() && !"āīūēōĀĪŪĒŌ".contains(c))
    {
        return false;
    }
    let s = s.to_lowercase();
    let words: Vec<String> = NOT_ROMAJI
        .split(&s)
        .map(|w| w.replace('\'', ""))
        .filter(|w| !w.is_empty())
        .collect();
    words.len() >= 2 && words.iter().filter(|w| is_romaji_word(w)).count() * 10 >= words.len() * 9
}

/// The whole of [w] is romaji syllables: a doubled consonant's first letter or not, a consonant or none, a vowel; or an n
/// with no vowel after it.
pub(crate) fn is_romaji_word(w: &str) -> bool {
    let c: Vec<char> = w.chars().collect();
    let at = |i: usize| c.get(i).copied().unwrap_or(' ');
    let vowel = |i: usize| "aeiouāīūēō".contains(at(i));
    let mut ends = vec![false; c.len() + 1];
    ends[0] = true;
    for i in 0..c.len() {
        if !ends[i] {
            continue;
        }
        if at(i) == 'n' && !"aeiouy".contains(at(i + 1)) {
            ends[i + 1] = true;
        }
        let doubled = ("kgsztdbphfjmr".contains(at(i)) && at(i + 1) == at(i))
            || (at(i) == 't' && at(i + 1) == 'c' && at(i + 2) == 'h');
        for from in i..=i + doubled as usize {
            let two = [at(from), at(from + 1)];
            let consonants = [
                Some(0),
                "jfkgsztdnhbpmyrwv".contains(at(from)).then_some(1),
                matches!(
                    two,
                    ['k' | 'g' | 'n' | 'h' | 'b' | 'p' | 'm' | 'r', 'y'] | ['s' | 'c', 'h'] | ['t', 's']
                )
                .then_some(2),
            ];
            for n in consonants.into_iter().flatten().filter(|n| vowel(from + n)) {
                ends[from + n + 1] = true;
            }
        }
    }
    !c.is_empty() && ends[c.len()]
}

/// Kana or kanji in [s] (a Japanese or Chinese line).
pub fn has_cjk(s: &str) -> bool {
    s.chars().any(|c| matches!(c, 'ぁ'..='ヿ') || is_han(c))
}

const CHROME: [&str; 26] = [
    "조회수",
    "구독자",
    "재생목록",
    "추천 영상",
    "추천 문서",
    "광고",
    "최근 변경",
    "최근 토론",
    "문서로",
    "편집 요청",
    "분류:",
    "틀:",
    "각주",
    "댓글",
    "알고리즘",
    "관련 영상",
    "다음 동영상",
    "앨범 정보",
    "수록곡",
    "트랙리스트",
    "뮤직비디오",
    "ⓒ",
    "©",
    "▶",
    "|",
    "[편집]",
];

/// A page's other text (links, menus, view counts …).
pub fn is_junk_line(s: &str) -> bool {
    let t = trim(s);
    let l = t.to_lowercase();
    let n = len(t);
    let digits = t.chars().filter(|c| is_digit_unit(*c)).count();
    n < 2
        || ["http", "www.", ".com", "youtube", "유튜브"]
            .iter()
            .any(|x| l.contains(x))
        || CHROME.iter().any(|x| t.contains(x))
        || digits >= 5
        || (n > 3 && digits * 2 > n)
}

/// A Korean line under its original (or beside it): there one syllable is a translation too (この 이, なぜ 왜), which anywhere
/// else on a page is no lyric ([is_junk_line]).
pub(crate) fn is_korean_row(s: &str) -> bool {
    let one_syllable = len(trim(s)) == 1;
    has_hangul(s) && !is_meta_line(s) && (one_syllable || !is_junk_line(s))
}

/// Lines in a row as pairs: a non-Korean line and the one or two Korean lines after it (two: how it sounds, then what it
/// means).
pub fn from_sequential(lines: &[String]) -> Vec<PageLine> {
    let is_orig = |s: &str| (2..=180).contains(&len(s)) && !is_meta_line(s) && !is_junk_line(s);
    let mut out = Vec::new();
    let mut i = 0;
    while let Some(a) = lines.get(i) {
        let mut next = i + 1;
        if is_orig(a) && !has_hangul(a) && has_letters(a) {
            let mut j = i + 1;
            // (3.0.1 N6) a Japanese line's romaji under it, then its Korean line: the romaji is how it sounds
            let mut romaji = None;
            if let [r, ko, ..] = &lines[j..]
                && has_cjk(a)
                && is_romaji_line(r)
                && has_hangul(ko)
            {
                romaji = Some(trim(r).to_string());
                j += 1;
            }
            let ko: Vec<&String> = lines[j..]
                .iter()
                .take(i + 3 - j)
                .take_while(|c| len(c) <= 180 && is_korean_row(c))
                .collect();
            if let Some((last, first)) = ko.split_last() {
                out.push(PageLine {
                    orig: a.clone(),
                    ko: Some((*last).clone()),
                    pron: first.last().map(|p| (*p).clone()).or(romaji),
                });
                next = j + ko.len();
            }
        }
        i = next;
    }
    out
}

/// A page's two Korean lines the right way round (2.5.0 round TR2, user 12-09, You & 合図: the site writes what it means
/// first and how it sounds second, so Siren showed the sound as the translation and the other way round). The pages are
/// read "first how it sounds, then what it means" ([from_sequential], Namuwiki's rows); here each line whose original has
/// kana is read in Hangul (kanji left out) and set beside both: when most lines that tell say the second is the sound,
/// the two change places on the whole page. Pages with one Korean line, or where the lines don't tell, stay as they are.
pub fn ordered(pairs: &[PageLine]) -> Vec<PageLine> {
    let clean = |s: &Option<String>| s.as_deref().map(no_footnotes);
    let mut out: Vec<PageLine> = pairs
        .iter()
        .map(|p| PageLine {
            orig: no_footnotes(&p.orig),
            ko: clean(&p.ko),
            pron: clean(&p.pron),
        })
        .collect();
    let (mut keep, mut swap) = (0, 0);
    for p in &out {
        let (Some(a), Some(b)) = (&p.pron, &p.ko) else { continue };
        let Some(sound) = sound_of_kana(&p.orig) else { continue };
        let (sa, sb) = (sounds_like(&sound, a), sounds_like(&sound, b));
        if sa - sb >= ORDER_MARGIN {
            keep += 1;
        } else if sb - sa >= ORDER_MARGIN {
            swap += 1;
        }
    }
    if swap >= 2 && swap > keep {
        out.iter_mut()
            .filter(|p| p.pron.is_some() && p.ko.is_some())
            .for_each(|p| std::mem::swap(&mut p.ko, &mut p.pron));
    }
    out
}

/// How far apart the two lines' likeness to the sound must be for a line to tell ([ordered]).
const ORDER_MARGIN: f32 = 0.2;

fn sound_of_kana(orig: &str) -> Option<String> {
    kana_to_hangul(&orig.chars().filter(|c| !is_han(*c)).collect::<String>())
}

/// How [orig]'s kana sound in Hangul (kanji left out), or None when fewer than 2 syllables tell (a line in kanji, a line
/// in Latin letters).
pub fn kana_sound(orig: &str) -> Option<String> {
    sound_of_kana(orig).filter(|s| s.chars().filter(|c| is_hangul(*c)).nth(1).is_some())
}

/// The share of [sound]'s Hangul syllables found in [line] (each used once).
pub fn sounds_like(sound: &str, line: &str) -> f32 {
    let mut have: HashMap<char, u32> = HashMap::new();
    line.chars()
        .filter(|c| is_hangul(*c))
        .for_each(|c| *have.entry(c).or_default() += 1);
    let (mut want, mut hit) = (0, 0);
    for c in sound.chars().filter(|c| is_hangul(*c)) {
        want += 1;
        if let Some(n) = have.get_mut(&c).filter(|n| **n > 0) {
            *n -= 1;
            hit += 1;
        }
    }
    if want == 0 { 0.0 } else { hit as f32 / want as f32 }
}
