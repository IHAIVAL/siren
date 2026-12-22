//! Whether a title in Latin letters can be the reading of a title in Japanese (2.8.5, user 12-13 "없는건 아닌데 못잡네":
//! 폴백 모드 marked ジョジョ〜その血の運命 재생 불가 while YouTube Music lists it as "JOJO SONO CHINO SADAME").
//!
//! A kanji's reading is only in a dictionary, so this does not read the title; it checks what can be checked without
//! one. The Japanese title's hiragana have one reading each, its Latin words are themselves, and both must stand in the
//! Latin title in the same order, with room between them for the kanji and the katakana (a loanword is spelt its own
//! way: レクイエム, "Requiem") and no more room than those could fill: その血の運命 is "… sono … no …" and so
//! "jojo sono chi no sadame", and not "JoJo Sonochino Kioku～end of THE WORLD～", which is too long after its "no". A
//! title with too little to check ([MIN_SURE] letters) is not said to be the same.

use siren_text::{is_letter_unit, nfd, nfkc};

/// At least this many Latin letters must be known for sure (hiragana read, Latin words) before a title is said to fit.
const MIN_SURE: usize = 4;

/// One of [a] and [b] is written in Japanese, the other in Latin letters only, and the Latin one can be its reading.
pub fn same(a: &str, b: &str) -> bool {
    let (x, y) = (nfkc(a), nfkc(b));
    let (jp, latin) = if japanese(&x) && latin_only(&y) {
        (x, y)
    } else if japanese(&y) && latin_only(&x) {
        (y, x)
    } else {
        return false;
    };
    read(&jp).is_some_and(|(pieces, sure)| sure >= MIN_SURE && fits(&pieces, letters(&latin).as_bytes()))
}

fn hira(c: char) -> bool {
    matches!(c, 'ぁ'..='ゖ')
}

fn kata(c: char) -> bool {
    matches!(c, 'ァ'..='ヺ')
}

fn han(c: char) -> bool {
    matches!(c, '一'..='鿿' | '㐀'..='䶿' | '々')
}

fn japanese(s: &str) -> bool {
    s.chars().any(|c| hira(c) || kata(c) || han(c))
}

fn latin_only(s: &str) -> bool {
    let mut letters = s.chars().filter(|c| is_letter_unit(*c)).peekable();
    letters.peek().is_some() && letters.all(|c| c <= '\u{24f}')
}

/// A Latin title as its letters and digits: lowercase, without accents.
fn letters(s: &str) -> String {
    nfd(s)
        .to_lowercase()
        .chars()
        .filter(|c| matches!(c, 'a'..='z' | '0'..='9'))
        .collect()
}

/// What a part of the Japanese title is in Latin letters.
enum Piece {
    /// One of these.
    Any(&'static [&'static str]),
    /// This letter or digit.
    One(u8),
    /// Any letters, so many.
    Room(usize, usize),
}

/// The ways one hiragana is written (は and へ as words are said "wa" and "e").
fn kana(c: char) -> Option<&'static [&'static str]> {
    Some(match c {
        'あ' => &["a"],
        'い' => &["i"],
        'え' => &["e"],
        'お' => &["o"],
        'か' => &["ka"],
        'き' => &["ki"],
        'く' => &["ku"],
        'け' => &["ke"],
        'こ' => &["ko"],
        'が' => &["ga"],
        'ぎ' => &["gi"],
        'ぐ' => &["gu"],
        'げ' => &["ge"],
        'ご' => &["go"],
        'さ' => &["sa"],
        'し' => &["shi", "si"],
        'す' => &["su"],
        'せ' => &["se"],
        'そ' => &["so"],
        'ざ' => &["za"],
        'じ' => &["ji", "zi"],
        'ず' => &["zu"],
        'ぜ' => &["ze"],
        'ぞ' => &["zo"],
        'た' => &["ta"],
        'ち' => &["chi", "ti"],
        'つ' => &["tsu", "tu"],
        'て' => &["te"],
        'と' => &["to"],
        'だ' => &["da"],
        'ぢ' => &["ji", "di"],
        'づ' => &["zu", "du"],
        'で' => &["de"],
        'ど' => &["do"],
        'な' => &["na"],
        'に' => &["ni"],
        'ぬ' => &["nu"],
        'ね' => &["ne"],
        'の' => &["no"],
        'は' => &["ha", "wa"],
        'ひ' => &["hi"],
        'ふ' => &["fu", "hu"],
        'へ' => &["he", "e"],
        'ほ' => &["ho"],
        'ば' => &["ba"],
        'び' => &["bi"],
        'ぶ' => &["bu"],
        'べ' => &["be"],
        'ぼ' => &["bo"],
        'ぱ' => &["pa"],
        'ぴ' => &["pi"],
        'ぷ' => &["pu"],
        'ぺ' => &["pe"],
        'ぽ' => &["po"],
        'ま' => &["ma"],
        'み' => &["mi"],
        'む' => &["mu"],
        'め' => &["me"],
        'も' => &["mo"],
        'や' => &["ya"],
        'ゆ' => &["yu"],
        'よ' => &["yo"],
        'ら' => &["ra"],
        'り' => &["ri"],
        'る' => &["ru"],
        'れ' => &["re"],
        'ろ' => &["ro"],
        'わ' => &["wa"],
        'を' => &["o", "wo"],
        'ん' => &["n", "m"],
        _ => return None,
    })
}

/// The sound before a small ゃ ゅ ょ.
fn before_y(c: char) -> Option<&'static [&'static str]> {
    Some(match c {
        'き' => &["ky"],
        'ぎ' => &["gy"],
        'し' => &["sh", "sy"],
        'じ' => &["j", "jy", "zy"],
        'ち' => &["ch", "ty"],
        'に' => &["ny"],
        'ひ' => &["hy"],
        'び' => &["by"],
        'ぴ' => &["py"],
        'み' => &["my"],
        'り' => &["ry"],
        _ => return None,
    })
}

fn small_y(c: char) -> Option<u8> {
    match c {
        'ゃ' => Some(b'a'),
        'ゅ' => Some(b'u'),
        'ょ' => Some(b'o'),
        _ => None,
    }
}

/// [jp] as what a Latin title's letters must be, and how many of them are sure; None when it has what can't be checked (Hangul).
fn read(jp: &str) -> Option<(Vec<Piece>, usize)> {
    let s: Vec<char> = jp.chars().collect();
    let (mut out, mut sure, mut i) = (Vec::new(), 0, 0);
    while i < s.len() {
        let c = s[i];
        if c.is_ascii_alphanumeric() {
            out.push(Piece::One(c.to_ascii_lowercase() as u8));
            sure += 1;
            i += 1;
        } else if hira(c) {
            if let (Some(y), Some(before)) = (s.get(i + 1).copied().and_then(small_y), before_y(c)) {
                out.extend([Piece::Any(before), Piece::One(y)]);
                sure += 2;
                i += 1;
            } else if c == 'う' {
                // (a long sound's う is written or not: とう "to", "tou")
                out.push(Piece::Any(&["", "u"]));
            } else if c == 'っ' {
                // (doubles the next sound's first letter)
                out.push(Piece::Room(0, 1));
            } else if let Some(k) = kana(c) {
                out.push(Piece::Any(k));
                sure += 2;
            } else {
                out.push(Piece::Room(0, 2));
            }
            i += 1;
        } else if kata(c) || c == 'ー' {
            // (katakana: a name is read as it is written, a loanword is spelt its own way)
            let n = s[i..].iter().take_while(|c| kata(**c) || **c == 'ー').count();
            out.push(Piece::Room(1, 3 * n + 2));
            i += n;
        } else if han(c) {
            // (kanji: a reading of a few letters each, a long one now and then: 魂 "tamashii")
            let n = s[i..].iter().take_while(|c| han(**c)).count();
            out.push(Piece::Room(1, 4 * n + 5));
            i += n;
        } else if is_letter_unit(c) {
            return None;
        } else {
            i += 1;
        }
    }
    Some((out, sure))
}

/// Whether the whole of [latin] can be [pieces]: the places reached after each of them.
fn fits(pieces: &[Piece], latin: &[u8]) -> bool {
    let mut at = vec![false; latin.len() + 1];
    at[0] = true;
    for p in pieces {
        let mut next = vec![false; at.len()];
        for from in (0..at.len()).filter(|i| at[*i]) {
            let rest = &latin[from..];
            match p {
                Piece::Any(ways) => ways
                    .iter()
                    .filter(|w| rest.starts_with(w.as_bytes()))
                    .for_each(|w| next[from + w.len()] = true),
                Piece::One(c) if rest.first() == Some(c) => next[from + 1] = true,
                Piece::One(_) => {}
                Piece::Room(least, most) => {
                    let room = rest.iter().take(*most).take_while(|b| b.is_ascii_alphabetic()).count();
                    (*least..=room).for_each(|n| next[from + n] = true);
                }
            }
        }
        at = next;
    }
    at[latin.len()]
}
