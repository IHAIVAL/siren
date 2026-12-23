//! Sing: a Hangul pronunciation line under Japanese lyric lines.
//!
//! Kanji have several readings that only a dictionary knows, so a line gets a pronunciation only when one can be worked
//! out without guessing: from the provider's own romaji line (NetEase `romalrc`), or from the line itself when it is
//! written in kana only. Other lines get none.

use crate::Lyrics;
use regex::Regex;
use siren_text::{is_blank, is_letter_unit, len, re, trim};
use std::sync::LazyLock;

static SPACES: LazyLock<Regex> = LazyLock::new(|| re(r"\s+"));

pub fn is_han(c: char) -> bool {
    matches!(c, '一'..='鿿' | '㐀'..='䶿' | '々')
}

/// Kana in [s]; a long vowel's mark alone is none.
pub fn has_kana(s: &str) -> bool {
    s.chars().any(|c| matches!(c, 'ぁ'..='ゖ' | 'ァ'..='ヺ' | 'ゝ' | 'ゞ'))
}

/// Lyrics sung (at least partly) in Japanese: a few lines with kana.
pub fn is_japanese(r: &Lyrics) -> bool {
    let n = r.lines.iter().filter(|l| has_kana(&l.text)).count();
    n >= 2 || (n >= 1 && r.lines.len() <= 3)
}

// ---------------------------------------------------------------- kana → Hangul

/// Katakana as the hiragana of the same sound, the rest as it is.
pub(crate) fn to_hiragana(c: char) -> char {
    match c {
        'ァ'..='ヶ' => char::from_u32(c as u32 - 0x60).unwrap_or(c),
        _ => c,
    }
}

/// The syllable a kana is written as.
fn syllable(c: char) -> Option<char> {
    Some(match to_hiragana(c) {
        'あ' | 'ぁ' => '아',
        'い' | 'ぃ' | 'ゐ' => '이',
        'う' | 'ぅ' => '우',
        'え' | 'ぇ' | 'ゑ' => '에',
        'お' | 'ぉ' | 'を' => '오',
        'か' => '카',
        'き' => '키',
        'く' => '쿠',
        'け' => '케',
        'こ' => '코',
        'が' => '가',
        'ぎ' => '기',
        'ぐ' => '구',
        'げ' => '게',
        'ご' => '고',
        'さ' => '사',
        'し' => '시',
        'す' => '스',
        'せ' => '세',
        'そ' => '소',
        'ざ' => '자',
        'じ' | 'ぢ' => '지',
        'ず' | 'づ' => '즈',
        'ぜ' => '제',
        'ぞ' => '조',
        'た' => '타',
        'ち' => '치',
        'つ' => '츠',
        'て' => '테',
        'と' => '토',
        'だ' => '다',
        'で' => '데',
        'ど' => '도',
        'な' => '나',
        'に' => '니',
        'ぬ' => '누',
        'ね' => '네',
        'の' => '노',
        'は' => '하',
        'ひ' => '히',
        'ふ' => '후',
        'へ' => '헤',
        'ほ' => '호',
        'ば' | 'ヷ' => '바',
        'び' | 'ヸ' => '비',
        'ぶ' | 'ゔ' => '부',
        'べ' | 'ヹ' => '베',
        'ぼ' | 'ヺ' => '보',
        'ぱ' => '파',
        'ぴ' => '피',
        'ぷ' => '푸',
        'ぺ' => '페',
        'ぽ' => '포',
        'ま' => '마',
        'み' => '미',
        'む' => '무',
        'め' => '메',
        'も' => '모',
        'や' => '야',
        'ゆ' => '유',
        'よ' => '요',
        'ら' => '라',
        'り' => '리',
        'る' => '루',
        'れ' => '레',
        'ろ' => '로',
        'わ' | 'ゎ' => '와',
        _ => return None,
    })
}

const HANGUL: u32 = 0xAC00;

// places in the Hangul table's rows of first letters, vowels and last letters
const K_NONE: u32 = 11;
const K_J: u32 = 12;
const K_CH: u32 = 14;
const K_P: u32 = 17;
const K_H: u32 = 18;
const V_U: u32 = 13;
const T_N: u32 = 4;
const T_S: u32 = 19;

/// A Hangul syllable's first letter, vowel and last letter.
fn parts(c: char) -> Option<(u32, u32, u32)> {
    let n = (c as u32).checked_sub(HANGUL).filter(|n| *n <= 11_171)?;
    Some((n / 588, n % 588 / 28, n % 28))
}

fn join(first: u32, vowel: u32, last: u32) -> char {
    char::from_u32(HANGUL + first * 588 + vowel * 28 + last).unwrap_or(' ')
}

/// The vowel of a small ゃ (あ), ゅ (う) or ょ (お).
fn small_y(c: char) -> Option<char> {
    match to_hiragana(c) {
        'ゃ' => Some('a'),
        'ゅ' => Some('u'),
        'ょ' => Some('o'),
        _ => None,
    }
}

fn small_vowel(c: char) -> Option<char> {
    match to_hiragana(c) {
        'ぁ' => Some('a'),
        'ぃ' => Some('i'),
        'ぅ' => Some('u'),
        'ぇ' => Some('e'),
        'ぉ' => Some('o'),
        _ => None,
    }
}

fn vowel(v: char) -> u32 {
    match v {
        'a' => 0,
        'i' => 20,
        'u' => V_U,
        'e' => 5,
        _ => 8,
    }
}

/// The syllable before a small kana with its sound (きゃ 캬, ファ 파, ウィ 위), None when there is none to change.
fn with_small(before: char, small: char, y: bool) -> Option<char> {
    let (first, v, last) = parts(before)?;
    if last != 0 {
        return None;
    }
    Some(if y {
        // ち・じ・し + ゃ: 차, 자, 샤 (ㅊ and ㅈ take the plain vowel)
        let v = match small {
            _ if first == K_CH || first == K_J => vowel(small),
            'a' => 2,
            'u' => 17,
            _ => 12,
        };
        join(first, v, 0)
    } else if first == K_NONE && v == V_U {
        let v = match small {
            'a' => 9,
            'i' => 16,
            'e' => 15,
            'o' => 14,
            _ => V_U,
        };
        join(first, v, 0)
    } else {
        // ファ 파 (ふ alone is 후)
        join(if first == K_H { K_P } else { first }, vowel(small), 0)
    })
}

/// Adds a final consonant to the last syllable of [out]; false when there is none to add to.
fn add_final(out: &mut String, last: u32) -> bool {
    match out.chars().next_back().and_then(parts) {
        Some((first, v, 0)) => {
            out.pop();
            out.push(join(first, v, last));
            true
        }
        _ => false,
    }
}

/// Kana to Hangul, the way Korean listeners usually write Japanese lyrics (か 카, が 가, つ 츠, ん ㄴ받침, っ ㅅ받침). None
/// when the text has kanji (their reading is unknown) or no kana at all. Other characters are kept.
pub fn kana_to_hangul(text: &str) -> Option<String> {
    if !has_kana(text) || text.chars().any(is_han) {
        return None;
    }
    let mut out = String::new();
    let mut before = None;
    let mut after_kana = false;
    let mut rest = text.chars().peekable();
    while let Some(c) = rest.next() {
        let sounds = after_kana && !out.is_empty();
        let v_takes = before.is_some_and(|b| "ふフヴゔてテでデうウつツ".contains(b));
        let small = if !sounds {
            None
        } else {
            small_y(c)
                .map(|v| (v, true))
                .or_else(|| small_vowel(c).filter(|_| v_takes).map(|v| (v, false)))
        };
        let mut kana = true;
        if matches!(c, 'ん' | 'ン') {
            if !add_final(&mut out, T_N) {
                out.push('응');
            }
        } else if matches!(c, 'っ' | 'ッ') {
            // a doubled consonant: ㅅ on the syllable before, unless the line ends there
            if rest.peek().is_some_and(|n| syllable(*n).is_some()) {
                add_final(&mut out, T_S);
            }
        } else if c == 'ー' {
            // a long vowel: not written
        } else if let Some((v, y)) = small {
            match out.chars().next_back().and_then(|b| with_small(b, v, y)) {
                Some(s) => {
                    out.pop();
                    out.push(s);
                }
                None => out.extend(syllable(c)),
            }
        } else if let Some(s) = syllable(c) {
            out.push(s);
        } else {
            // Japanese punctuation and spaces the Korean way
            match c {
                '、' => out.push_str(", "),
                '。' => out.push_str(". "),
                '　' => out.push(' '),
                '！' => out.push('!'),
                '？' => out.push('?'),
                '～' => out.push('~'),
                c => out.push(c),
            }
            kana = false;
        }
        after_kana = kana;
        before = Some(c);
    }
    let s = one_space(&out);
    if s.is_empty() { None } else { Some(s) }
}

/// Trimmed, spaces in a row as one.
pub(crate) fn one_space(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    for c in s.chars() {
        if c != ' ' || !out.ends_with(' ') {
            out.push(c);
        }
    }
    trim(&out).into()
}

// ---------------------------------------------------------------- romaji → kana → Hangul

/// (each length's own list: the longest that fits is read)
const ROMAJI: [&[(&str, &str)]; 3] = [
    &[
        ("kya", "きゃ"),
        ("kyu", "きゅ"),
        ("kyo", "きょ"),
        ("gya", "ぎゃ"),
        ("gyu", "ぎゅ"),
        ("gyo", "ぎょ"),
        ("sha", "しゃ"),
        ("shu", "しゅ"),
        ("sho", "しょ"),
        ("she", "しぇ"),
        ("shi", "し"),
        ("cha", "ちゃ"),
        ("chu", "ちゅ"),
        ("cho", "ちょ"),
        ("che", "ちぇ"),
        ("chi", "ち"),
        ("tsu", "つ"),
        ("nya", "にゃ"),
        ("nyu", "にゅ"),
        ("nyo", "にょ"),
        ("hya", "ひゃ"),
        ("hyu", "ひゅ"),
        ("hyo", "ひょ"),
        ("bya", "びゃ"),
        ("byu", "びゅ"),
        ("byo", "びょ"),
        ("pya", "ぴゃ"),
        ("pyu", "ぴゅ"),
        ("pyo", "ぴょ"),
        ("mya", "みゃ"),
        ("myu", "みゅ"),
        ("myo", "みょ"),
        ("rya", "りゃ"),
        ("ryu", "りゅ"),
        ("ryo", "りょ"),
    ],
    &[
        ("ja", "じゃ"),
        ("ju", "じゅ"),
        ("jo", "じょ"),
        ("je", "じぇ"),
        ("ji", "じ"),
        ("fa", "ふぁ"),
        ("fi", "ふぃ"),
        ("fe", "ふぇ"),
        ("fo", "ふぉ"),
        ("fu", "ふ"),
        ("ti", "てぃ"),
        ("di", "でぃ"),
        ("ka", "か"),
        ("ki", "き"),
        ("ku", "く"),
        ("ke", "け"),
        ("ko", "こ"),
        ("ga", "が"),
        ("gi", "ぎ"),
        ("gu", "ぐ"),
        ("ge", "げ"),
        ("go", "ご"),
        ("sa", "さ"),
        ("si", "し"),
        ("su", "す"),
        ("se", "せ"),
        ("so", "そ"),
        ("za", "ざ"),
        ("zi", "じ"),
        ("zu", "ず"),
        ("ze", "ぜ"),
        ("zo", "ぞ"),
        ("ta", "た"),
        ("tu", "つ"),
        ("te", "て"),
        ("to", "と"),
        ("da", "だ"),
        ("du", "づ"),
        ("de", "で"),
        ("do", "ど"),
        ("na", "な"),
        ("ni", "に"),
        ("nu", "ぬ"),
        ("ne", "ね"),
        ("no", "の"),
        ("ha", "は"),
        ("hi", "ひ"),
        ("hu", "ふ"),
        ("he", "へ"),
        ("ho", "ほ"),
        ("ba", "ば"),
        ("bi", "び"),
        ("bu", "ぶ"),
        ("be", "べ"),
        ("bo", "ぼ"),
        ("pa", "ぱ"),
        ("pi", "ぴ"),
        ("pu", "ぷ"),
        ("pe", "ぺ"),
        ("po", "ぽ"),
        ("ma", "ま"),
        ("mi", "み"),
        ("mu", "む"),
        ("me", "め"),
        ("mo", "も"),
        ("ya", "や"),
        ("yu", "ゆ"),
        ("yo", "よ"),
        ("ra", "ら"),
        ("ri", "り"),
        ("ru", "る"),
        ("re", "れ"),
        ("ro", "ろ"),
        ("wa", "わ"),
        ("wo", "を"),
        ("va", "ゔぁ"),
        ("vi", "ゔぃ"),
        ("vu", "ゔ"),
        ("ve", "ゔぇ"),
        ("vo", "ゔぉ"),
    ],
    &[("a", "あ"), ("i", "い"), ("u", "う"), ("e", "え"), ("o", "お")],
];

fn without_macrons(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    for c in s.chars() {
        match c {
            'ā' | 'â' => out.push_str("aa"),
            'ī' | 'î' => out.push_str("ii"),
            'ū' | 'û' => out.push_str("uu"),
            'ē' | 'ê' => out.push_str("ee"),
            'ō' | 'ô' => out.push_str("ou"),
            c => out.push(c),
        }
    }
    out
}

/// Hepburn romaji (NetEase `romalrc`) to Hangul. NetEase often splits it syllable by syllable ("me n do u"), so the romaji
/// tokens of a run are read together ("멘도우"); a token that is not romaji (an English word) is kept as it is and ends the
/// run. None when nothing could be read.
pub fn romaji_to_hangul(text: &str) -> Option<String> {
    if is_blank(text) {
        return None;
    }
    let tokens: Vec<&str> = SPACES.split(trim(text)).collect();
    // split syllable by syllable (most tokens one kana long): read the run together; else word by word
    let syllables = tokens.iter().filter(|t| len(t) <= 3).count() * 5 >= tokens.len() * 4 && tokens.len() > 2;
    let mut out: Vec<String> = Vec::new();
    let mut run = String::new();
    let mut any = false;
    let mut flush = |run: &mut String, out: &mut Vec<String>| {
        if let Some(h) = kana_to_hangul(run) {
            out.push(h);
            any = true;
        }
        run.clear();
    };
    for raw in tokens {
        let w = without_macrons(&raw.to_lowercase());
        let w = w.trim_matches(|c| !is_letter_unit(c) && c != '\'' && c != '-');
        if w.is_empty() {
            continue;
        }
        if let Some(kana) = romaji_word(w) {
            run.push_str(&kana);
            if !syllables {
                flush(&mut run, &mut out);
            }
        } else {
            flush(&mut run, &mut out);
            out.push(raw.into());
        }
    }
    flush(&mut run, &mut out);
    any.then(|| out.join(" "))
}

/// A romaji word in kana, None when it is not one.
fn romaji_word(w: &str) -> Option<String> {
    let mut out = String::new();
    let mut rest = w;
    while !rest.is_empty() {
        let (kana, after) = romaji_step(rest)?;
        out.push_str(kana);
        rest = after;
    }
    Some(out)
}

/// The kana [rest], romaji, starts with, and what is after it; None when it starts with something else.
pub(crate) fn romaji_step(rest: &str) -> Option<(&'static str, &str)> {
    let c = rest.chars().next()?;
    let after = &rest[c.len_utf8()..];
    let next = after.chars().next().unwrap_or(' ');
    if matches!(c, '\'' | '-') {
        Some(("", after))
    } else if (c == 'n' && !"aeiouy".contains(next)) || (c == 'm' && "bpm".contains(next)) {
        // ん: n at the end or before a consonant (or an apostrophe); m before b, p, m (shimbun)
        Some(("ん", after))
    } else if (c == next && !"aeioun".contains(c)) || rest.starts_with("tch") {
        // a doubled consonant (kk, tt, ss, pp, tch): small っ
        Some(("っ", after))
    } else {
        let (r, k) = ROMAJI
            .iter()
            .find_map(|l| l.iter().find(|(r, _)| rest.starts_with(r)))?;
        Some((k, &rest[r.len()..]))
    }
}

// ---------------------------------------------------------------- filling a result

/// [r] with the pronunciation line on the lines that can have one. [romaji]: the provider's romaji lyrics as timed lines;
/// a line takes the romaji line timed closest to it, within 1.2 s.
pub fn fill(mut r: Lyrics, romaji: Option<&Lyrics>) -> Lyrics {
    if !is_japanese(&r) {
        return r;
    }
    let timed: Vec<_> = romaji
        .filter(|m| r.synced && m.synced)
        .map(|m| m.lines.iter().filter(|l| !is_blank(&l.text)).collect())
        .unwrap_or_default();
    for l in &mut r.lines {
        if let Some(b) = l.backing.as_mut().filter(|b| b.pron.is_none() && has_kana(&b.text)) {
            b.pron = kana_to_hangul(&b.text).filter(|p| *p != b.text);
        }
        if l.pron.is_some() || !(has_kana(&l.text) || l.text.chars().any(is_han)) {
            continue;
        }
        let off = |t: &i64| (t - l.start_ms).abs();
        let near = timed
            .iter()
            .min_by_key(|t| off(&t.start_ms))
            .filter(|t| off(&t.start_ms) <= 1_200);
        let p = near
            .and_then(|t| romaji_to_hangul(&t.text))
            .or_else(|| kana_to_hangul(&l.text));
        if p.as_ref().is_some_and(|p| *p != l.text) {
            l.pron = p;
        }
    }
    r
}
