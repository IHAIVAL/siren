//! Apple Music's lyrics file (TTML), as unofficial community hosts serve it. One `<p>` is a line, its `<span begin end>`s
//! are the words or syllables; the head may carry translations and transliterations keyed to the lines
//! (`<text for="L1">`, the `<p>`'s `key`).
//!
//! - Words are spaced only where the file puts a space between them (Japanese syllables run together). Whitespace with a
//!   line break in it is the file's own indentation: a space only between two non-CJK letters.
//! - Background vocals (`ttm:role="x-bg"`) are left out of the line's text for now; who sings (`ttm:agent`) is kept as a
//!   count only.
//! - A translation becomes [Line::trans] only when it is Korean; English and others are not shown. A Japanese
//!   transliteration (`ja-Latn`) becomes [Line::pron] through [romaji_to_hangul], attached by the line's key.
//! - At most [MAX_CHARS]; a file with a DOCTYPE or ENTITY is refused (no entities are read).

use crate::hangul::{fill, has_kana, romaji_to_hangul};
use crate::{Line, Lyrics, Word};
use quick_xml::events::{BytesStart, Event};
use quick_xml::name::ResolveResult;
use quick_xml::{NsReader, XmlVersion};
use regex::Regex;
use siren_text::number::{double, round};
use siren_text::{contains_ignoring_case, has_hangul, is_blank, is_space, len, re, trim};
use std::collections::HashMap;
use std::sync::LazyLock;

pub const MAX_CHARS: usize = 512 * 1024;

static SPACES: LazyLock<Regex> = LazyLock::new(|| re(r"\s+"));

/// The lyrics with what the head carried: the languages of its translations and transliterations, how many sing.
#[derive(Clone, Debug)]
pub struct Parsed {
    pub lyrics: Lyrics,
    pub trans_langs: Vec<String>,
    pub translit_langs: Vec<String>,
    pub agents: i32,
}

/// "11.783", "1:01.557", "1:02:03.5", "12.5s", "500ms" → ms; −1 when it is none of them.
pub fn time(s: &str) -> i64 {
    let t = trim(s);
    let ms = if let Some(n) = t.strip_suffix("ms") {
        double(n)
    } else if let Some(n) = t.strip_suffix('s') {
        double(n).map(|x| x * 1_000.0)
    } else if t.split(':').count() > 3 {
        None
    } else {
        t.split(':')
            .try_fold(0.0, |sec, x| Some(sec * 60.0 + double(x)?))
            .map(|x| x * 1_000.0)
    };
    ms.map(round).filter(|x| *x >= 0).unwrap_or(-1)
}

/// A piece of a line: a timed span's text ([begin] ≥ 0) or text between spans.
struct Seg {
    begin: i64,
    end: i64,
    /// Whitespace between spans.
    gap: bool,
    text: String,
}

/// A line's pieces, by their places among all of them.
type Segs = Vec<usize>;

struct Paragraph {
    begin: i64,
    end: i64,
    key: String,
    segs: Segs,
}

fn is_cjk(c: char) -> bool {
    matches!(c, '\u{3040}'..='\u{30ff}' | '一'..='鿿' | '㐀'..='䶿' | '가'..='힣' | 'ㄱ'..='ㆎ' | '々' | '\u{ff00}'..='\u{ffef}' | '\u{3000}'..='\u{303f}')
}

/// Whether the whitespace [gap] between [before] and [after] is a space of the lyrics.
fn is_a_space(gap: &str, before: char, after: char) -> bool {
    !is_space(before) && (!gap.contains(['\n', '\r']) || !(is_cjk(before) || is_cjk(after) || is_space(after)))
}

/// The segments joined: the text, and the words (none when no segment is timed).
fn join(segs: &[&Seg], timed: bool) -> (String, Vec<Word>) {
    let mut text = String::new();
    let mut words: Vec<Word> = Vec::new();
    for (i, s) in segs.iter().enumerate() {
        if s.gap {
            let after = segs[i + 1..]
                .iter()
                .find(|x| !x.gap && !x.text.is_empty())
                .and_then(|x| x.text.chars().next());
            if let (Some(b), Some(a)) = (text.chars().next_back(), after)
                && is_a_space(&s.text, b, a)
            {
                text.push(' ');
                if let Some(w) = words.last_mut() {
                    w.text.push(' ');
                }
            }
            continue;
        }
        let clean = SPACES.replace_all(&s.text, " ");
        let piece = if text.ends_with(' ') {
            clean.trim_start_matches(is_space)
        } else {
            &clean
        };
        if piece.is_empty() {
            continue;
        }
        text.push_str(piece);
        if timed && s.begin >= 0 {
            words.push(Word {
                start_ms: s.begin,
                dur_ms: (s.end - s.begin).max(1),
                text: piece.into(),
            });
        } else if let Some(w) = words.last_mut() {
            w.text.push_str(piece);
        }
    }
    words.retain(|w| !is_blank(&w.text));
    (trim(&text).into(), words)
}

/// [xml] read as lyrics, or None (not TTML, too large, no lines).
pub fn parse(xml: &str, want_korean: bool) -> Option<Parsed> {
    if is_blank(xml) || len(xml) > MAX_CHARS {
        return None;
    }
    let declares = |(i, _): (usize, &str)| {
        ["<!DOCTYPE", "<!ENTITY"]
            .iter()
            .any(|d| xml.get(i..i + d.len()).is_some_and(|x| contains_ignoring_case(x, d)))
    };
    if xml.match_indices("<!").any(declares) {
        return None;
    }
    File::read(xml)?.lyrics(want_korean)
}

/// Whether the phone's XML reader takes [s] as a tag's or attribute's name.
fn is_name(s: &str) -> bool {
    let first = |c: char| c.is_ascii_alphabetic() || matches!(c, '_' | ':' | '\u{c0}'..);
    s.starts_with(first)
        && s.chars()
            .all(|c| first(c) || c.is_ascii_digit() || matches!(c, '-' | '.' | '\u{b7}'..))
}

/// A start tag's attributes by their names without a prefix.
struct Attrs(Vec<(String, String)>);

impl Attrs {
    /// None when the tag, or an attribute of it, is not well formed.
    fn of(tag: &BytesStart, x: &NsReader<&[u8]>) -> Option<Attrs> {
        let known = |ns: ResolveResult| !matches!(ns, ResolveResult::Unknown(_));
        if !is_name(tag.name().into_inner()) || !known(x.resolver().resolve_element(tag.name()).0) {
            return None;
        }
        let mut out = Vec::new();
        for a in tag.attributes().with_checks(false) {
            let a = a.ok()?;
            if !is_name(a.key.into_inner()) || a.value.contains('<') {
                return None;
            }
            let value = a.normalized_value(XmlVersion::Implicit1_0).ok()?;
            if a.key.as_namespace_binding().is_none() {
                let (ns, name) = x.resolver().resolve_attribute(a.key);
                if !known(ns) {
                    return None;
                }
                out.push((name.into_inner().to_string(), value.into_owned()));
            }
        }
        Some(Attrs(out))
    }

    fn get(&self, name: &str) -> Option<&str> {
        self.0.iter().find(|(k, _)| k == name).map(|(_, v)| v.as_str())
    }

    fn text(&self, name: &str) -> String {
        self.get(name).unwrap_or_default().into()
    }

    fn time(&self, name: &str) -> i64 {
        time(self.get(name).unwrap_or_default())
    }
}

/// The head's lines in one language: language → (line key → its segments).
type ByLang = Vec<(String, HashMap<String, Segs>)>;

/// The file as it is read, tag by tag.
#[derive(Default)]
struct File {
    segs: Vec<Seg>,
    is_tt: bool,
    timing: String,
    dur_ms: i64,
    agents: i32,
    in_body: bool,
    done: Vec<Paragraph>,
    now: Option<Paragraph>,
    trans: ByLang,
    translit: ByLang,
    /// The head's translation (true) or transliteration being read, and its language.
    head: Option<(bool, String)>,
    /// The head's line being read: its key and segments.
    text: Option<(Option<String>, Segs)>,
    /// The spans open, the innermost last.
    spans: Segs,
    /// How deep inside background vocals.
    skip: usize,
}

impl File {
    /// None when it is not well-formed XML; one cut off after a tag or in a text is read as far as it goes.
    fn read(xml: &str) -> Option<File> {
        let mut x = NsReader::from_str(xml);
        x.config_mut().expand_empty_elements = true;
        let mut f = File::default();
        let mut depth = 0;
        // (a text is one piece up to the next tag: references and comments in it do not divide it)
        let mut text = String::new();
        loop {
            match x.read_event().ok()? {
                Event::Text(t) => text.push_str(&t.xml_content(XmlVersion::Implicit1_0)),
                Event::CData(t) => text.push_str(&t.xml_content(XmlVersion::Implicit1_0)),
                Event::GeneralRef(r) => match r.resolve_char_ref().ok()? {
                    Some(c) => text.push(c),
                    None => text.push_str(quick_xml::escape::resolve_xml_entity(&r)?),
                },
                Event::Start(tag) => {
                    f.text(&std::mem::take(&mut text), depth)?;
                    depth += 1;
                    f.start(tag.local_name().into_inner(), &Attrs::of(&tag, &x)?);
                }
                Event::End(tag) => {
                    f.text(&std::mem::take(&mut text), depth)?;
                    depth -= 1;
                    f.end(tag.local_name().into_inner());
                }
                Event::Eof => {
                    f.text(&text, depth)?;
                    return Some(f);
                }
                Event::Empty(_) | Event::Comment(_) | Event::Decl(_) | Event::PI(_) | Event::DocType(_) => {}
            }
        }
    }

    /// Where a line's pieces go now, if anywhere.
    fn target(&mut self) -> Option<&mut Segs> {
        self.now
            .as_mut()
            .map(|p| &mut p.segs)
            .or(self.text.as_mut().map(|(_, s)| s))
    }

    fn add(&mut self, begin: i64, end: i64, text: &str) {
        let at = self.segs.len();
        if let Some(t) = self.target() {
            t.push(at);
            self.segs.push(Seg {
                begin,
                end,
                gap: begin < 0 && !text.is_empty() && is_blank(text),
                text: text.into(),
            });
        }
    }

    fn start(&mut self, name: &str, a: &Attrs) {
        if self.skip > 0 {
            self.skip += 1;
            return;
        }
        match name {
            "tt" => {
                self.is_tt = true;
                self.timing = a.text("timing");
            }
            "agent" if !self.in_body => self.agents += 1,
            "body" => {
                self.in_body = true;
                self.dur_ms = a.time("dur").max(0);
            }
            "p" if self.in_body => {
                self.now = Some(Paragraph {
                    begin: a.time("begin"),
                    end: a.time("end"),
                    key: a.text("key"),
                    segs: Vec::new(),
                })
            }
            "translation" | "transliteration" => self.head = Some((name == "translation", a.text("lang"))),
            "text" if self.head.is_some() && !self.in_body => {
                self.text = Some((a.get("for").map(String::from), Vec::new()))
            }
            "span" if self.target().is_some() => {
                if a.get("role") == Some("x-bg") {
                    self.skip = 1;
                    return;
                }
                let (begin, end) = self
                    .spans
                    .last()
                    .map_or((-1, -1), |s| (self.segs[*s].begin, self.segs[*s].end));
                let or = |t: i64, outer: i64| if t >= 0 { t } else { outer };
                self.add(or(a.time("begin"), begin), or(a.time("end"), end), "");
                self.spans.push(self.segs.len() - 1);
            }
            _ => {}
        }
    }

    /// None for a text outside the file's one element.
    fn text(&mut self, t: &str, depth: i32) -> Option<()> {
        if depth == 0 {
            return t.chars().all(|c| c <= ' ').then_some(());
        }
        if t.is_empty() || self.skip > 0 || self.target().is_none() {
            return Some(());
        }
        match self.spans.last() {
            Some(s) => self.segs[*s].text.push_str(t),
            None => self.add(-1, -1, t),
        }
        Some(())
    }

    fn end(&mut self, name: &str) {
        if self.skip > 0 {
            self.skip -= 1;
            return;
        }
        match name {
            "span" => {
                self.spans.pop();
            }
            "p" => {
                self.done.extend(self.now.take());
                self.spans.clear();
            }
            "text" => {
                if let (Some((Some(key), segs)), Some((is_trans, lang))) = (self.text.take(), &self.head) {
                    let all = if *is_trans { &mut self.trans } else { &mut self.translit };
                    let i = all.iter().position(|(l, _)| l == lang).unwrap_or_else(|| {
                        all.push((lang.clone(), HashMap::new()));
                        all.len() - 1
                    });
                    all[i].1.insert(key, segs);
                }
                self.spans.clear();
            }
            "translation" | "transliteration" => self.head = None,
            "body" => self.in_body = false,
            _ => {}
        }
    }

    fn join(&self, segs: &Segs, timed: bool) -> (String, Vec<Word>) {
        join(&segs.iter().map(|i| &self.segs[*i]).collect::<Vec<_>>(), timed)
    }

    /// A line of the head in the first language that begins so, by the line's key.
    fn of_head(&self, all: &ByLang, lang: &str, key: &str) -> Option<String> {
        let (_, lines) = all.iter().find(|(l, _)| l.to_lowercase().starts_with(lang))?;
        lines.get(key).map(|s| self.join(s, false).0)
    }

    fn lyrics(self, want_korean: bool) -> Option<Parsed> {
        if !self.is_tt {
            return None;
        }
        let word_timing = !["line", "none"].iter().any(|t| self.timing.eq_ignore_ascii_case(t));
        let mut lines = Vec::new();
        for p in &self.done {
            let (text, words) = self.join(&p.segs, word_timing);
            if text.is_empty() {
                continue;
            }
            let start = if p.begin >= 0 {
                p.begin
            } else {
                words.first().map_or(-1, |w| w.start_ms)
            };
            let end = if p.end > start {
                p.end
            } else {
                words.last().map_or(0, Word::end_ms)
            };
            let trans = if want_korean {
                self.of_head(&self.trans, "ko", &p.key).filter(|t| has_hangul(t))
            } else {
                None
            };
            // (only a Japanese transliteration reads as Hangul: romaji is Hepburn → kana → Hangul)
            let japanese = has_kana(&text) || text.chars().any(|c| matches!(c, '一'..='鿿' | '々'));
            let pron = if japanese {
                self.of_head(&self.translit, "ja", &p.key)
                    .and_then(|t| romaji_to_hangul(&t))
                    .filter(|t| *t != text)
            } else {
                None
            };
            let line = if start >= 0 {
                Line::new(start, end, text).with(words)
            } else {
                Line::new(start, 0, text)
            };
            lines.push(Line { trans, pron, ..line });
        }
        let synced = lines.iter().any(|l| l.start_ms >= 0);
        if synced {
            lines.sort_by_key(|l| l.start_ms);
        }
        let lyrics = Lyrics {
            src_duration_ms: self.dur_ms,
            ..Lyrics::of(lines, synced)?
        };
        let langs = |all: ByLang| all.into_iter().map(|(l, _)| l).collect();
        // (kana-only lines the transliteration left out still get theirs, as for every source)
        Some(Parsed {
            lyrics: fill(lyrics, None),
            trans_langs: langs(self.trans),
            translit_langs: langs(self.translit),
            agents: self.agents,
        })
    }
}
