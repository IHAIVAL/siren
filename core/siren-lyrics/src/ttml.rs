//! Apple Music's lyrics file (TTML), as unofficial community hosts serve it. One `<p>` is a line, its `<span begin end>`s
//! are the words or syllables; the head may carry translations and transliterations keyed to the lines
//! (`<text for="L1">`, the `<p>`'s `key`).
//!
//! - Words are spaced only where the file puts a space between them (Japanese syllables run together). Whitespace with a
//!   line break in it is the file's own indentation: a space only between two non-CJK letters.
//! - Background vocals (`ttm:role="x-bg"`) are the line's [Backing], without the brackets around them; a `<p>` of nothing
//!   else is left out.
//! - Who sings a line (`ttm:agent`, on the `<p>` or the `<div>` around it) becomes [Line::voice]: the agents of the head
//!   numbered in its order, those of the type "group" [TOGETHER]. A line that names none is the first one's.
//! - A translation becomes [Line::trans] only when it is Korean; English and others are not shown. A Japanese
//!   transliteration (`ja-Latn`) becomes [Line::pron] through [romaji_to_hangul], attached by the line's key.
//! - At most [MAX_CHARS]; a file with a DOCTYPE or ENTITY is refused (no entities are read).

use crate::hangul::{fill, has_kana, romaji_to_hangul};
use crate::{Backing, Line, Lyrics, TOGETHER, Word};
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

/// A line's own pieces, and those of the background vocals.
#[derive(Default)]
struct Pieces {
    line: Segs,
    backing: Segs,
}

struct Paragraph {
    begin: i64,
    end: i64,
    key: String,
    agent: Option<String>,
    pieces: Pieces,
}

/// The background vocals' span open now.
struct Behind {
    begin: i64,
    end: i64,
    /// How many spans are open around it.
    outside: usize,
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

/// [text] without the brackets it is written in, if it is all in brackets: "(ooh) (ah)" → "ooh ah".
fn without_brackets(text: String, mut words: Vec<Word>) -> (String, Vec<Word>) {
    if !(text.starts_with(['(', '（']) && text.ends_with([')', '）'])) {
        return (text, words);
    }
    let bare = |s: &str| s.replace(['(', ')', '（', '）'], "");
    for w in &mut words {
        w.text = bare(&w.text);
    }
    words.retain(|w| !is_blank(&w.text));
    (trim(&bare(&text)).into(), words)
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

/// The head's lines in one language: language → (line key → its pieces).
type ByLang = Vec<(String, HashMap<String, Pieces>)>;

/// The file as it is read, tag by tag.
#[derive(Default)]
struct File {
    segs: Vec<Seg>,
    is_tt: bool,
    timing: String,
    dur_ms: i64,
    /// The head's singers: their ids, and whether it is all of them together.
    agents: Vec<(String, bool)>,
    /// Who sings the `<div>`s open now, the innermost last.
    parts: Vec<Option<String>>,
    in_body: bool,
    done: Vec<Paragraph>,
    now: Option<Paragraph>,
    trans: ByLang,
    translit: ByLang,
    /// The head's translation (true) or transliteration being read, and its language.
    head: Option<(bool, String)>,
    /// The head's line being read: its key and pieces.
    text: Option<(Option<String>, Pieces)>,
    /// The spans open, the innermost last (without the background vocals' own).
    spans: Segs,
    behind: Option<Behind>,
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
        let pieces = match &mut self.now {
            Some(p) => &mut p.pieces,
            None => &mut self.text.as_mut()?.1,
        };
        Some(if self.behind.is_some() {
            &mut pieces.backing
        } else {
            &mut pieces.line
        })
    }

    /// The innermost span open that the next text belongs to.
    fn span(&self) -> Option<usize> {
        let outside = self.behind.as_ref().map_or(0, |b| b.outside);
        self.spans.get(outside..)?.last().copied()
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
        match name {
            "tt" => {
                self.is_tt = true;
                self.timing = a.text("timing");
            }
            "agent" if !self.in_body => self.agents.push((a.text("id"), a.get("type") == Some("group"))),
            "body" => {
                self.in_body = true;
                self.dur_ms = a.time("dur").max(0);
            }
            "div" if self.in_body => {
                let around = self.parts.last().cloned().flatten();
                self.parts.push(a.get("agent").map(String::from).or(around));
            }
            "p" if self.in_body => {
                self.now = Some(Paragraph {
                    begin: a.time("begin"),
                    end: a.time("end"),
                    key: a.text("key"),
                    agent: a
                        .get("agent")
                        .map(String::from)
                        .or(self.parts.last().cloned().flatten()),
                    pieces: Pieces::default(),
                })
            }
            "translation" | "transliteration" => self.head = Some((name == "translation", a.text("lang"))),
            "text" if self.head.is_some() && !self.in_body => {
                self.text = Some((a.get("for").map(String::from), Pieces::default()))
            }
            "span" if self.target().is_some() => {
                if a.get("role") == Some("x-bg") && self.behind.is_none() {
                    self.behind = Some(Behind {
                        begin: a.time("begin"),
                        end: a.time("end"),
                        outside: self.spans.len(),
                    });
                    // (a second one behind the same line goes after the first)
                    if self.target().is_some_and(|t| !t.is_empty()) {
                        self.add(-1, -1, " ");
                    }
                    return;
                }
                let (begin, end) = match (self.span(), &self.behind) {
                    (Some(s), _) => (self.segs[s].begin, self.segs[s].end),
                    (None, Some(b)) => (b.begin, b.end),
                    (None, None) => (-1, -1),
                };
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
        if t.is_empty() || self.target().is_none() {
            return Some(());
        }
        match (self.span(), &self.behind) {
            (Some(s), _) => self.segs[s].text.push_str(t),
            (None, Some(b)) if !is_blank(t) => self.add(b.begin, b.end, t),
            _ => self.add(-1, -1, t),
        }
        Some(())
    }

    fn end(&mut self, name: &str) {
        match name {
            "span" => {
                if self.behind.as_ref().is_some_and(|b| b.outside == self.spans.len()) {
                    self.behind = None;
                } else {
                    self.spans.pop();
                }
            }
            "div" if self.in_body => {
                self.parts.pop();
            }
            "p" => {
                self.done.extend(self.now.take());
                self.spans.clear();
                self.behind = None;
            }
            "text" => {
                if let (Some((Some(key), pieces)), Some((is_trans, lang))) = (self.text.take(), &self.head) {
                    let all = if *is_trans { &mut self.trans } else { &mut self.translit };
                    let i = all.iter().position(|(l, _)| l == lang).unwrap_or_else(|| {
                        all.push((lang.clone(), HashMap::new()));
                        all.len() - 1
                    });
                    all[i].1.insert(key, pieces);
                }
                self.spans.clear();
                self.behind = None;
            }
            "translation" | "transliteration" => self.head = None,
            "body" => self.in_body = false,
            _ => {}
        }
    }

    fn join(&self, segs: &Segs, timed: bool) -> (String, Vec<Word>) {
        join(&segs.iter().map(|i| &self.segs[*i]).collect::<Vec<_>>(), timed)
    }

    /// A line of the head in the first language that begins so, by the line's key: its text, and the background vocals'.
    fn of_head(&self, all: &ByLang, lang: &str, key: &str) -> (Option<String>, Option<String>) {
        let line = |segs: &Segs| self.join(segs, false).0;
        let all = all.iter().find(|(l, _)| l.to_lowercase().starts_with(lang));
        match all.and_then(|(_, lines)| lines.get(key)) {
            None => (None, None),
            Some(p) => {
                let (behind, _) = without_brackets(line(&p.backing), Vec::new());
                (Some(line(&p.line)), Some(behind).filter(|t| !t.is_empty()))
            }
        }
    }

    /// Who sings each line ([Line::voice]). An agent the head does not name is another singer.
    fn voices(&self) -> Vec<i32> {
        if self.done.iter().all(|p| p.agent.is_none()) {
            return vec![0; self.done.len()];
        }
        let mut singers: Vec<&str> = self
            .agents
            .iter()
            .filter(|(_, all)| !all)
            .map(|(id, _)| &**id)
            .collect();
        let mut out = Vec::with_capacity(self.done.len());
        for p in &self.done {
            let Some(id) = p.agent.as_deref() else {
                out.push(1);
                continue;
            };
            if self.agents.iter().any(|(x, all)| *all && x == id) {
                out.push(TOGETHER);
                continue;
            }
            let at = singers.iter().position(|x| *x == id).unwrap_or(singers.len());
            if at == singers.len() {
                singers.push(id);
            }
            out.push(at as i32 + 1);
        }
        out
    }

    fn lyrics(self, want_korean: bool) -> Option<Parsed> {
        if !self.is_tt {
            return None;
        }
        let word_timing = !["line", "none"].iter().any(|t| self.timing.eq_ignore_ascii_case(t));
        let mut lines = Vec::new();
        for (p, voice) in self.done.iter().zip(self.voices()) {
            let (text, words) = self.join(&p.pieces.line, word_timing);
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
            let (trans, behind_trans) = if want_korean {
                self.of_head(&self.trans, "ko", &p.key)
            } else {
                (None, None)
            };
            let (romaji, behind_romaji) = self.of_head(&self.translit, "ja", &p.key);
            let (behind, behind_words) = self.join(&p.pieces.backing, word_timing);
            let (behind, behind_words) = without_brackets(behind, behind_words);
            // (their own time, also in a file whose lines are timed as a whole)
            let own = || p.pieces.backing.iter().map(|i| &self.segs[*i]).filter(|s| s.begin >= 0);
            let backing = (!behind.is_empty()).then(|| Backing {
                start_ms: own().map(|s| s.begin).min().unwrap_or(start),
                end_ms: own().map(|s| s.end.max(s.begin + 1)).max().unwrap_or(end),
                words: behind_words,
                trans: behind_trans.filter(|t| has_hangul(t)),
                pron: behind_romaji.and_then(|t| read_in_hangul(&behind, &t)),
                pron_made: None,
                text: behind,
            });
            let line = if start >= 0 {
                Line::new(start, end, text).with(words)
            } else {
                Line::new(start, 0, text)
            };
            lines.push(Line {
                trans: trans.filter(|t| has_hangul(t)),
                pron: romaji.and_then(|t| read_in_hangul(&line.text, &t)),
                voice,
                backing,
                ..line
            });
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
            agents: self.agents.len() as i32,
        })
    }
}

/// [text] in Hangul by its [romaji]; only a Japanese one reads so (Hepburn → kana → Hangul).
fn read_in_hangul(text: &str, romaji: &str) -> Option<String> {
    let japanese = has_kana(text) || text.chars().any(|c| matches!(c, '一'..='鿿' | '々'));
    romaji_to_hangul(romaji).filter(|t| japanese && t != text)
}
