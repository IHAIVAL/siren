//! Sing where no source says how a line sounds: a machine's reading. Google's keyless endpoint writes a Japanese line in
//! Latin letters ([engines::sound](crate::translate::engines::sound)), and those are read into Hangul here. A kanji's
//! reading is a guess of its (哉 is "kana" even in a name), so what comes of it is kept apart from the lyrics' own
//! pronunciation ([Line::pron_made](crate::Line)) and shown only where there is none.
//!
//! Only the Japanese parts of a line are asked: Latin words and Hangul stand as they are written ("Hello" would come back
//! as "haro"). A line with a part that could not be read gets nothing.

use crate::Lyrics;
use crate::hangul::{is_han, is_japanese, kana_to_hangul, one_space, romaji_step, to_hiragana};
use crate::memory::Translations;
use crate::model::sound;
use siren_text::{digit, is_digit_unit, is_letter, is_letter_or_digit_unit};
use std::collections::HashMap;
use std::sync::{Mutex, PoisonError};

/// The names the machine's answers are kept under, beside its translations ([Translations]).
const ENGINE: &str = "gweb";
const SCRIPT: &str = "ja-Latn";
/// The answer of a text the machine cannot read: kept, so that it is not asked again.
pub const UNREAD: &str = "?";

// ---------------------------------------------------------------- what is asked

fn is_kana(c: char) -> bool {
    matches!(c, 'ぁ'..='ゖ' | 'ァ'..='ヺ' | 'ゝ' | 'ゞ' | 'ヽ' | 'ヾ')
}

fn is_japanese_letter(c: char) -> bool {
    is_kana(c) || is_han(c) || c == '〆' || other_form(c).is_some()
}

/// A part of a line in one kind of letters.
struct Part {
    text: String,
    japanese: bool,
}

/// [line] cut where Japanese letters and others meet, and a Japanese part at every space and sign too: the machine takes
/// what is after one for a name's ending (君, "kun"). Others keep the ones inside them. A number written onto a Japanese
/// letter goes with it (2人).
fn parts(line: &str) -> Vec<Part> {
    let chars: Vec<char> = line.chars().collect();
    let mut out: Vec<Part> = Vec::new();
    // a Japanese part goes on with the next letter
    let mut open = false;
    for (i, &c) in chars.iter().enumerate() {
        let next = || chars[i..].iter().find(|c| !is_digit_unit(**c));
        let japanese = is_japanese_letter(c)
            || open && (c == 'ー' || is_digit_unit(c))
            || is_digit_unit(c) && next().is_some_and(|n| is_japanese_letter(*n));
        let letter = japanese || is_letter_or_digit_unit(c) && c != 'ー';
        match out.last_mut() {
            Some(p) if japanese && open || !japanese && !p.japanese => p.text.push(c),
            _ if letter => out.push(Part {
                text: c.into(),
                japanese,
            }),
            _ => {}
        }
        open = japanese;
    }
    out
}

/// Kanji the machine does not know, and the ones it does: the other form of the same letter. One it does not know spoils
/// its answer to everything asked with it.
const OTHER_FORM: &[(char, char)] = &[
    ('噓', '嘘'),
    ('頰', '頬'),
    ('剝', '剥'),
    ('塡', '填'),
    ('繫', '繋'),
    ('摑', '掴'),
    ('瘦', '痩'),
    ('蟬', '蝉'),
    ('吞', '呑'),
    ('啞', '唖'),
    ('嚙', '噛'),
    ('囊', '嚢'),
    ('搔', '掻'),
    ('焰', '焔'),
    ('禱', '祷'),
    ('醬', '醤'),
    ('鷗', '鴎'),
    ('麵', '麺'),
    ('蠟', '蝋'),
    ('軀', '躯'),
    ('俱', '倶'),
    ('𠮟', '叱'),
    ('﨑', '崎'),
];

fn other_form(c: char) -> Option<char> {
    OTHER_FORM.iter().find(|(a, _)| *a == c).map(|(_, b)| *b)
}

/// A Japanese part as the machine is asked for it, with the numbers it reads digit by digit written as they sound: 1人,
/// 2人 and 1つ to 9つ in kanji, 人 after another number にん.
fn asked(part: &str) -> String {
    let mut out = String::with_capacity(part.len());
    let chars: Vec<char> = part.chars().collect();
    let mut number = false;
    for (i, &c) in chars.iter().enumerate() {
        let few = match chars.get(i + 1) {
            Some('人') => 2,
            Some('つ') => 9,
            _ => 0,
        };
        let digit = digit(c);
        match digit {
            Some(n) if !number && (1..=few).contains(&n) => {
                out.push(['一', '二', '三', '四', '五', '六', '七', '八', '九'][n as usize - 1]);
            }
            Some(n) => out.push((b'0' + n as u8).into()),
            None if number && c == '人' => out.push_str("にん"),
            None => out.push(other_form(c).unwrap_or(c)),
        }
        number = digit.is_some() && out.ends_with(|c: char| c.is_ascii_digit());
    }
    out
}

/// The lines and the background vocals with no pronunciation of any kind, each text once.
fn wanted(l: &Lyrics) -> Vec<&str> {
    let mut out: Vec<&str> = Vec::new();
    if !is_japanese(l) {
        return out;
    }
    for l in l.lines.iter().filter(|l| !l.credit()) {
        let behind = l.backing.iter().map(|b| (&b.text, sound(&b.pron, &b.pron_made)));
        for (t, sound) in behind.chain([(&l.text, sound(&l.pron, &l.pron_made))]) {
            if sound.is_none() && t.chars().any(is_japanese_letter) && !out.contains(&&**t) {
                out.push(t);
            }
        }
    }
    out
}

/// Japanese lyrics with a line whose pronunciation no source gave.
pub fn wants(l: &Lyrics) -> bool {
    !wanted(l).is_empty()
}

/// How the lines without a pronunciation sound, as (the line's text, Hangul); one the machine could not read is not among
/// them. What it said before is in [kept]; the rest [ask] asks, one entry per text (None: no answer, asked again next time).
pub fn sounds(
    l: &Lyrics,
    kept: &Mutex<Translations>,
    ask: impl FnOnce(&[String]) -> Vec<Option<String>>,
) -> Vec<(String, String)> {
    let kept = || kept.lock().unwrap_or_else(PoisonError::into_inner);
    let lines: Vec<(&str, Vec<Part>)> = wanted(l).into_iter().map(|t| (t, parts(t))).collect();
    let mut said: HashMap<String, String> = HashMap::new();
    let mut to_ask: Vec<String> = Vec::new();
    for p in lines.iter().flat_map(|(_, p)| p).filter(|p| p.japanese) {
        let t = asked(&p.text);
        if said.contains_key(&t) || to_ask.contains(&t) {
            continue;
        }
        match kept().get(ENGINE, SCRIPT, &t) {
            Some(s) => _ = said.insert(t, s),
            None => to_ask.push(t),
        }
    }
    if !to_ask.is_empty() {
        let got = ask(&to_ask);
        let new: Vec<(String, String)> = to_ask.into_iter().zip(got).filter_map(|(t, s)| Some((t, s?))).collect();
        kept().put(ENGINE, SCRIPT, &new);
        said.extend(new);
    }
    lines
        .iter()
        .filter_map(|(t, p)| Some(((*t).into(), line_in_hangul(p, &said)?)))
        .collect()
}

/// [l] with the machine's pronunciations ([sounds]) on the lines that still have none. None: nothing changed.
pub fn lay(l: &Lyrics, said: &[(String, String)]) -> Option<Lyrics> {
    let said: HashMap<&str, &str> = said.iter().map(|(t, s)| (&**t, &**s)).collect();
    let mut out = l.clone();
    let mut any = false;
    let mut put = |text: &str, pron: &Option<String>, made: &mut Option<String>| {
        if let Some(s) = said.get(text).filter(|_| sound(pron, made).is_none()) {
            *made = Some((*s).into());
            any = true;
        }
    };
    for l in out.lines.iter_mut().filter(|l| !l.credit()) {
        put(&l.text, &l.pron, &mut l.pron_made);
        if let Some(b) = &mut l.backing {
            put(&b.text, &b.pron, &mut b.pron_made);
        }
    }
    any.then_some(out)
}

// ---------------------------------------------------------------- what it said, in Hangul

fn line_in_hangul(parts: &[Part], said: &HashMap<String, String>) -> Option<String> {
    let mut out = Vec::new();
    for p in parts {
        out.push(if p.japanese {
            in_hangul(said.get(&asked(&p.text))?, &p.text)?
        } else {
            p.text.trim_matches(|c| !is_letter_or_digit_unit(c)).into()
        });
    }
    out.retain(|p| !p.is_empty());
    (!out.is_empty()).then(|| out.join(" "))
}

/// The machine's Latin letters for [text] in Hangul; None when it left something it could not read.
fn in_hangul(romaji: &str, text: &str) -> Option<String> {
    // (君 is "kimi" in a song, also where the machine takes it for a name's ending)
    let mut said = if text.contains('君') {
        kana(&romaji.replace("-kun", " kimi "))?
    } else {
        kana(romaji)?
    };
    // (at the end of what it is asked it may read the particles は and へ as they are written)
    if let Some(last) = said.last_mut() {
        let particle = |c: char| text.ends_with(c) && !text.ends_with(&*format!("{c}{c}"));
        *last = match last.0 {
            'は' if particle('は') => ('わ', 'わ'),
            'へ' if particle('へ') => ('え', 'え'),
            _ => *last,
        };
    }
    kana_to_hangul(&written(&said, text)).map(|h| one_space(&h))
}

/// A kana as the machine said it, and as it is written when the line does not say: a long vowel is a "ー" and a vowel.
type Kana = (char, char);

/// The machine's way with small kana that are not part of a syllable it knows: fu~yū is ふゅう, I~tsu is いっ.
const SMALL: &[(&str, char)] = &[
    ("ya", 'ゃ'),
    ("yu", 'ゅ'),
    ("yo", 'ょ'),
    ("tsu", 'っ'),
    ("wa", 'ゎ'),
    ("a", 'ぁ'),
    ("i", 'ぃ'),
    ("u", 'ぅ'),
    ("e", 'ぇ'),
    ("o", 'ぉ'),
];

/// Words that Korean listeners write onto the word before them (소라니, 키미가).
const PARTICLES: &[&str] = &["no", "ni", "o", "ga", "wa", "e", "to", "mo", "de", "yo", "ne", "ka"];

/// Its romaji in kana, words apart; None when there is anything else in it (a kanji left as it is, a Chinese tone).
fn kana(romaji: &str) -> Option<Vec<Kana>> {
    let mut out = Vec::new();
    let mut word = String::new();
    for c in romaji.to_lowercase().chars().chain([' ']) {
        let long = match c {
            'ā' => 'a',
            'ī' => 'i',
            'ū' => 'u',
            'ē' => 'e',
            'ō' => 'o',
            _ => ' ',
        };
        if long != ' ' {
            word.extend([long, 'ー']);
        } else if c == '\u{304}' && word.ends_with(['a', 'i', 'u', 'e', 'o']) {
            word.push('ー');
        } else if c == '’' {
            word.push('\'');
        } else if c.is_ascii_alphanumeric() || matches!(c, '~' | '-' | '\'') {
            word.push(c);
        } else if is_letter(c) || ('\u{300}'..='\u{36f}').contains(&c) && c != '\u{304}' {
            return None;
        } else {
            let next = word_kana(&word)?;
            // (it cuts words apart inside a sound too: "teru nda", "I~tsu Ta")
            let goes_on =
                PARTICLES.contains(&&*word) || next.first().is_some_and(|(c, _)| "っんゃゅょゎぁぃぅぇぉ".contains(*c));
            word.clear();
            let cut = !next.is_empty() && !goes_on && out.last().is_some_and(|(c, _)| *c != 'っ');
            out.extend(cut.then_some((' ', ' ')));
            out.extend(next);
        }
    }
    Some(out)
}

fn word_kana(word: &str) -> Option<Vec<Kana>> {
    let mut out: Vec<Kana> = Vec::new();
    let mut rest = word;
    let mut vowel = ' ';
    while let Some(c) = rest.chars().next() {
        let after = &rest[c.len_utf8()..];
        let small = SMALL.iter().find(|(r, _)| c == '~' && after.starts_with(r));
        let (kana, next) = if c == 'ー' {
            let written = match vowel {
                'a' => 'あ',
                'i' => 'い',
                'e' => 'え',
                _ => 'う',
            };
            out.push((c, written));
            ("", after)
        } else if c.is_ascii_digit() {
            out.push((c, c));
            ("", after)
        } else if let Some((r, k)) = small {
            out.push((*k, *k));
            ("", &after[r.len()..])
        } else if c == '~' {
            ("", after)
        } else if let Some(after) = rest.strip_prefix("dzu") {
            ("づ", after)
        } else if let Some(after) = rest.strip_prefix("dji") {
            ("ぢ", after)
        } else {
            romaji_step(rest)?
        };
        out.extend(kana.chars().map(|k| (k, k)));
        vowel = rest[..rest.len() - next.len()].chars().next_back().unwrap_or(' ');
        rest = next;
    }
    Some(out)
}

/// [said] as text. Its long vowels are written out ("kyō" 쿄우), but where [text] has a "ー" itself they stay one, which
/// Hangul leaves out (コーヒー 코히).
fn written(said: &[Kana], text: &str) -> String {
    let at: Vec<usize> = (0..said.len()).filter(|i| said[*i].0 != ' ').collect();
    let mut stays = vec![false; said.len()];
    let mut from = 0;
    for word in with_long_mark(text) {
        let here = |k: &usize| at[*k..*k + word.len()].iter().zip(&word).all(|(i, c)| said[*i].0 == *c);
        if let Some(k) = (from..(at.len() + 1).saturating_sub(word.len())).find(here) {
            from = k + word.len();
            at[k..from].iter().for_each(|i| stays[*i] = true);
        }
    }
    let letter = |((said, written), stays): (&Kana, bool)| if stays { *said } else { *written };
    said.iter().zip(stays).map(letter).collect()
}

/// The words of [text] in one kind of kana that have a "ー", in hiragana.
fn with_long_mark(text: &str) -> Vec<Vec<char>> {
    let mut words: Vec<Vec<char>> = vec![Vec::new()];
    let mut kind = 0;
    for c in text.chars() {
        let k = match c {
            'ー' => kind,
            'ァ'..='ヺ' => 1,
            'ぁ'..='ゖ' => 2,
            _ => 0,
        };
        if k != kind {
            words.push(Vec::new());
            kind = k;
        }
        if k != 0 {
            words.last_mut().expect("a word").push(to_hiragana(c));
        }
    }
    words.retain(|w| w.contains(&'ー'));
    words
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::timeline::shown;
    use crate::{Backing, Line};

    /// How [text] reads by what the machine answers to its parts ([said]: the answers it really gave, 2026-12-23).
    fn read(text: &str, said: &[&str]) -> Option<String> {
        let parts = parts(text);
        let japanese = parts.iter().filter(|p| p.japanese).map(|p| asked(&p.text));
        let said: HashMap<String, String> = japanese.zip(said.iter().map(|s| s.to_string())).collect();
        line_in_hangul(&parts, &said)
    }

    fn cut(text: &str) -> Vec<String> {
        let part = |p: Part| {
            if p.japanese {
                format!("{}:", asked(&p.text))
            } else {
                p.text
            }
        };
        parts(text).into_iter().map(part).collect()
    }

    #[test]
    fn only_the_japanese_parts_are_asked() {
        assert_eq!(cut("夜の空に"), ["夜の空に:"]);
        assert_eq!(
            cut("「Hello, my」君の world へ!"),
            ["Hello, my」", "君の:", "world ", "へ:"]
        );
        assert_eq!(cut("ねえ、聞いて。 コーヒー～"), ["ねえ:", "聞いて:", "コーヒー:"]);
        assert_eq!(cut("사랑해 時々ー 2024"), ["사랑해 ", "時々ー:", "2024"]);
        assert_eq!(cut("ー Ahー"), ["Ahー"]);
    }

    #[test]
    fn numbers_and_letters_the_machine_does_not_know_are_asked_in_another_way() {
        assert_eq!(cut("2人だけの１つの"), ["二人だけの一つの:"]);
        assert_eq!(cut("１２人と3人 21つ 2024年"), ["12にんと3にん:", "21つ:", "2024年:"]);
        assert_eq!(cut("噓を摑んだ 𠮟られて"), ["嘘を掴んだ:", "叱られて:"]);
    }

    #[test]
    fn its_letters_read_as_korean_listeners_write_them() {
        for (text, said, hangul) in [
            (
                "夜の空に星が降る",
                "Yoru no sora ni hoshigafuru",
                "요루노 소라니 호시가후루",
            ),
            (
                "今日は東京へ帰ろう",
                "kyō wa Tōkyō e kaerou",
                "쿄우와 토우쿄우에 카에로우",
            ),
            ("美しい世界を", "utsukushī sekai o", "우츠쿠시이 세카이오"),
            ("続く道の先", "tsudzuku michi no saki", "츠즈쿠 미치노 사키"),
            ("泣いてるんだ", "nai teru nda", "나이 테룬다"),
            ("新聞", "shinbun", "신분"),
            ("2024年", "2024-nen", "2024넨"),
            ("行った", "I~tsu Ta", "잇타"),
            ("時を超えてフュージョン", "toki o koete fu~yūjon", "토키오 코에테 휴존"),
        ] {
            assert_eq!(read(text, &[said]).as_deref(), Some(hangul), "{text}");
        }
        assert_eq!(read("Hello 君の world", &["kimi no"]).unwrap(), "Hello 키미노 world");
    }

    #[test]
    fn a_long_vowel_written_with_its_mark_stays_one() {
        assert_eq!(read("コーヒーは冷めた", &["kōhī wa sameta"]).unwrap(), "코히와 사메타");
        // (高 has none: only the word that has it)
        assert_eq!(read("高校のコーヒー", &["kōkō no kōhī"]).unwrap(), "코우코우노 코히");
        assert_eq!(read("あー", &["a \u{304}"]).unwrap(), "아");
    }

    #[test]
    fn what_it_reads_wrong_in_songs_is_put_right() {
        assert_eq!(read("走る僕らは", &["hashiru bokuraha"]).unwrap(), "하시루 보쿠라와");
        assert_eq!(read("夢の中へ", &["yumenonakahe"]).unwrap(), "유메노나카에");
        assert_eq!(read("君と二人", &["-kun to futari"]).unwrap(), "키미토 후타리");
        assert_eq!(read("どくんと", &["do-kun to"]).unwrap(), "도쿤토");
    }

    #[test]
    fn a_line_it_could_not_read_has_none() {
        for said in [UNREAD, "náng o akete", "hashiru 囊", "xyz"] {
            assert_eq!(read("囊を開けて", &[said]), None, "{said}");
        }
        assert_eq!(read("夜に 囊を", &["yoru ni", UNREAD]), None);
        assert_eq!(read("夜に 朝に", &["yoru ni"]), None);
    }

    fn song() -> Lyrics {
        let line = |i: i64, text: &str| Line::new(i * 1000, i * 1000 + 900, text);
        let mut lines = vec![
            line(0, "作詞：誰か"),
            line(1, "夜の空"),
            line(2, "ずっと"),
            line(3, "Hello"),
            line(4, "君の声"),
            line(5, "夜の空"),
        ];
        lines[2].pron = Some("즛토".into());
        lines[4].pron = Some("사람이 쓴 발음".into());
        lines[4].backing = Some(Backing {
            text: "星が".into(),
            ..Backing::default()
        });
        Lyrics {
            lines,
            synced: true,
            ..Lyrics::default()
        }
    }

    fn memory() -> Mutex<Translations> {
        Mutex::new(Translations::open(None, 100))
    }

    #[test]
    fn it_is_asked_only_for_what_no_source_gave_and_only_once() {
        let (l, kept) = (song(), memory());
        assert!(wants(&l));
        let said = sounds(&l, &kept, |t| {
            assert_eq!(t, ["夜の空", "星が"]);
            vec![Some("yoru no sora".into()), None]
        });
        assert_eq!(said, [("夜の空".to_string(), "요루노 소라".to_string())]);
        // what did not come is asked again, and what it could not read is not
        let said = sounds(&l, &kept, |t| {
            assert_eq!(t, ["星が"]);
            vec![Some(UNREAD.into())]
        });
        assert_eq!(said.len(), 1);
        sounds(&l, &kept, |_| panic!("asked"));
    }

    #[test]
    fn a_pronunciation_from_a_source_always_wins() {
        let said = [
            ("夜の空", "요루노 소라"),
            ("君の声", "기계"),
            ("星が", "호시가"),
            ("ずっと", "기계"),
        ];
        let said: Vec<(String, String)> = said.map(|(t, s)| (t.into(), s.into())).into();
        let l = lay(&song(), &said).unwrap();
        // the machine's is beside the others, never in their place
        let prons: Vec<_> = l.lines.iter().map(|l| l.pron.as_deref()).collect();
        assert_eq!(
            prons,
            song().lines.iter().map(|l| l.pron.as_deref()).collect::<Vec<_>>()
        );
        let made: Vec<_> = l.lines.iter().map(|l| l.pron_made.as_deref()).collect();
        let sky = Some("요루노 소라");
        assert_eq!(made, [None, sky, None, None, None, sky]);
        assert_eq!(
            l.lines[4].backing.as_ref().unwrap().pron_made.as_deref(),
            Some("호시가")
        );
        assert!(!wants(&l) && lay(&l, &said).is_none());
        // one a source gives later is shown over it
        let mut l = l;
        let caption = |l: &Lyrics, sing| shown(l, sing, false, false)[1].caption.clone();
        assert_eq!((caption(&l, true).as_deref(), caption(&l, false)), (sky, None));
        l.lines[1].pron = Some("사람".into());
        assert_eq!(caption(&l, true).as_deref(), Some("사람"));
    }

    #[test]
    fn songs_not_in_japanese_are_left_alone() {
        let mut l = song();
        l.lines = (0..4).map(|i| Line::new(i, 0, "月亮代表我的心")).collect();
        assert!(!wants(&l) && sounds(&l, &memory(), |_| panic!("asked")).is_empty());
    }
}
