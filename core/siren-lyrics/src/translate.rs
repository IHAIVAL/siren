//! Lyrics machine translation (old LyricsTranslate, 9.5.31, off by default). Only lines whose source has no translation of
//! its own are translated, into the app's language, and the lyrics say which engine did it. What was translated is kept
//! ([Translations]) and not asked for again.
//!
//! The engines asked over the network are in [engines]; the phone's own is the app's. No engine is asked before the app
//! says so, and each lyric line goes only to the one the user chose.

pub mod engines;

use crate::memory::Translations;
use crate::{Line, Lyrics};
use siren_text::{is_blank, is_letter_unit, len, same_ignoring_case, trim};
use std::collections::HashMap;
use std::sync::{Mutex, PoisonError};

fn is_syllable(c: char) -> bool {
    ('가'..='힣').contains(&c)
}

fn is_kana(c: char) -> bool {
    ('\u{3040}'..='\u{30FF}').contains(&c)
}

fn is_han(c: char) -> bool {
    ('一'..='\u{9FFF}').contains(&c)
}

fn is_latin(c: char) -> bool {
    is_letter_unit(c) && c < '\u{250}'
}

/// Most of the letters are the ones [lang] is written with.
pub fn already_in(s: &str, lang: &str) -> bool {
    let (mut letters, mut hits) = (0, 0);
    for c in s.chars().filter(|c| is_letter_unit(*c)) {
        letters += 1;
        hits += i32::from(match lang {
            "ko" => is_syllable(c),
            "ja" => is_kana(c) || is_han(c),
            "en" => is_latin(c),
            _ => false,
        });
    }
    letters > 0 && hits * 2 > letters
}

/// The lines an engine would be asked for: no translation yet, not a credit, letters, not in [target] already.
fn wanted(l: &Line, target: &str) -> bool {
    let t = trim(&l.text);
    !translated(l) && len(t) >= 2 && t.chars().any(is_letter_unit) && !already_in(t, target) && !l.credit()
}

fn translated(l: &Line) -> bool {
    l.trans.as_deref().is_some_and(|t| !is_blank(t))
}

/// Every line that could be translated has a translation.
pub fn all_translated(l: &Lyrics, target: &str) -> bool {
    !l.lines.iter().any(|l| wanted(l, target))
}

/// The language of a song by its script, for the engines that need one.
pub fn guess_lang(lines: &[String]) -> &'static str {
    let (mut kana, mut hangul, mut han, mut latin) = (0, 0, 0, 0);
    for c in lines.iter().flat_map(|l| l.chars()) {
        kana += u32::from(is_kana(c));
        hangul += u32::from(is_syllable(c));
        han += u32::from(is_han(c));
        latin += u32::from(is_latin(c));
    }
    if kana > 0 && kana + han >= latin {
        "ja"
    } else if hangul > latin && hangul > han {
        "ko"
    } else if han > latin {
        "zh"
    } else {
        "en"
    }
}

/// A line's own language (old LocalTranslate.lineLang, L1-E1): Hangul → ko; kana → ja; Han only → the song's language when
/// that is ja or zh, else zh; Latin letters only → en; anything else → the song's language.
pub fn line_lang<'a>(line: &str, song: &'a str) -> &'a str {
    let is_hangul =
        |c| is_syllable(c) || ('\u{1100}'..='\u{11FF}').contains(&c) || ('\u{3130}'..='\u{318F}').contains(&c);
    let is_kana = |c| is_kana(c) || ('\u{31F0}'..='\u{31FF}').contains(&c);
    let is_han = |c| is_han(c) || ('\u{3400}'..='\u{4DBF}').contains(&c);
    if line.chars().any(is_hangul) {
        return "ko";
    }
    if line.chars().any(is_kana) {
        return "ja";
    }
    let han = line.chars().any(is_han);
    let latin = line.chars().any(is_latin);
    let other = line.chars().any(|c| is_letter_unit(c) && !is_han(c) && !is_latin(c));
    match (han, latin, other) {
        (true, false, false) if song == "ja" || song == "zh" => song,
        (true, false, false) => "zh",
        (false, true, false) => "en",
        _ => song,
    }
}

/// Source texts from one language → their translations (as many), or None on failure.
pub type Translate<'a> = dyn Fn(&[String], &str) -> Option<Vec<String>> + 'a;

/// [texts] into [target] group by group, each group in its own language (a Japanese song's English lines go as English);
/// lines already in [target] are skipped; a failed group leaves only its own lines untranslated. One entry per text, in
/// order (old LocalTranslate.byLine).
pub fn by_line(texts: &[String], song: &str, target: &str, translate: &Translate) -> Vec<Option<String>> {
    let mut out = vec![None; texts.len()];
    let mut groups: Vec<(&str, Vec<usize>)> = Vec::new();
    for (i, t) in texts.iter().enumerate() {
        let lang = line_lang(t, song);
        if lang == target {
            continue;
        }
        match groups.iter_mut().find(|(l, _)| *l == lang) {
            Some((_, g)) => g.push(i),
            None => groups.push((lang, vec![i])),
        }
    }
    for (lang, group) in groups {
        let of: Vec<String> = group.iter().map(|i| texts[*i].clone()).collect();
        let got = translate(&of, lang).filter(|g| g.len() == group.len());
        for (i, t) in group.into_iter().zip(got.into_iter().flatten()) {
            out[i] = Some(t);
        }
    }
    out
}

/// [l]'s lines without a translation translated by [engine] into [target]: those in [kept] first, the rest from [ask] (one
/// entry per text); None when nothing changed. The site's own translations stay (user 2026-12-01: original > the site's
/// translation > pronunciation > the engine for the rest). [name]: the engine's, as the lyrics say it.
pub fn fill(
    l: &Lyrics,
    engine: &str,
    target: &str,
    name: &str,
    kept: &Mutex<Translations>,
    ask: impl FnOnce(&[String], &[String]) -> Option<Vec<Option<String>>>,
) -> Option<Lyrics> {
    let kept = || kept.lock().unwrap_or_else(PoisonError::into_inner);
    let mut done: HashMap<&str, String> = HashMap::new();
    let mut to_ask: Vec<String> = Vec::new();
    for l in l.lines.iter().filter(|l| wanted(l, target)) {
        let t = trim(&l.text);
        if done.contains_key(t) || to_ask.iter().any(|a| a == t) {
            continue;
        }
        match kept().get(engine, target, t) {
            Some(tr) => _ = done.insert(t, tr),
            None => to_ask.push(t.into()),
        }
    }
    let useful = |text: &str, tr: &str| !tr.is_empty() && !same_ignoring_case(tr, text);
    if !to_ask.is_empty() {
        let all: Vec<String> = l.lines.iter().map(|l| l.text.clone()).collect();
        if let Some(got) = ask(&to_ask, &all).filter(|g| g.len() == to_ask.len()) {
            let pairs = to_ask.iter().zip(got);
            let pairs = pairs.filter_map(|(t, tr)| Some((t.clone(), trim(&tr?).to_string())));
            let made: Vec<(String, String)> = pairs.filter(|(t, tr)| useful(t, tr)).collect();
            kept().put(engine, target, &made);
            for l in &l.lines {
                let t = trim(&l.text);
                if let Some((_, tr)) = made.iter().find(|(m, _)| m == t) {
                    done.insert(t, tr.clone());
                }
            }
        }
    }
    let mut out = l.clone();
    let mut any = false;
    for l in out.lines.iter_mut().filter(|l| !translated(l)) {
        let t = trim(&l.text);
        let tr = done.get(t).map(|tr| trim(tr)).filter(|tr| useful(t, tr));
        if let Some(tr) = tr.filter(|_| !l.credit()) {
            l.trans = Some(tr.into());
            any = true;
        }
    }
    out.trans_by = Some(name.into());
    any.then_some(out)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_line_has_its_own_language() {
        assert_eq!(line_lang("つくった歌の一行目", "en"), "ja");
        assert_eq!(line_lang("世界", "ja"), "ja");
        assert_eq!(line_lang("世界", "zh"), "zh");
        assert_eq!(line_lang("世界", "en"), "zh");
        assert_eq!(line_lang("Made up line in English", "ja"), "en");
        assert_eq!(line_lang("만든 노래 first line", "ja"), "ko");
        assert_eq!(line_lang("♪ ~ !!", "ja"), "ja");
        assert_eq!(line_lang("Made up 世界", "ja"), "ja");
    }

    #[test]
    fn scripts() {
        assert!(already_in("이미 한국어 line", "ko"));
        assert!(!already_in("日本語の歌詞", "ko"));
        let guess = |l: &[&str]| guess_lang(&l.iter().map(|l| l.to_string()).collect::<Vec<_>>());
        assert_eq!(guess(&["君の声が聞こえる", "Hello"]), "ja");
        assert_eq!(guess(&["Hello there"]), "en");
    }
}
