//! An album's editor's notes, from its public page in the phone's language.

use super::{DEPTH, Look, Value, add_new, first_in, page_language, server_data, store};
use siren_net::Http;
use siren_text::regex::{Captures, Regex};
use siren_text::{len, re, trim};
use std::sync::LazyLock;

/// The notes as plain text: the short ones (may be empty) and the whole; where they were.
#[derive(Clone, Debug, PartialEq)]
pub struct Notes {
    pub short: String,
    pub full: String,
    pub key: String,
}

/// Apple's markup (`<i>`, `<br />`, entities) as plain text: paragraphs kept, other white space one space.
pub fn plain(s: &str) -> String {
    static BREAK: LazyLock<Regex> = LazyLock::new(|| re(r"(?i)<br\s*/?>|</p>\s*<p>"));
    static PARAGRAPH: LazyLock<Regex> = LazyLock::new(|| re(r"(?i)</?p>"));
    static TAG: LazyLock<Regex> = LazyLock::new(|| re(r"<[^>]*>"));
    static ENTITY: LazyLock<Regex> = LazyLock::new(|| re(r"&(#x?[0-9a-fA-F]+|[a-zA-Z]+);"));
    static SPACE: LazyLock<Regex> = LazyLock::new(|| re(r"\s+"));
    let s = BREAK.replace_all(s, "\n");
    let s = PARAGRAPH.replace_all(&s, "\n");
    let s = TAG.replace_all(&s, "");
    let s = ENTITY.replace_all(&s, |m: &Captures<'_>| match &m[1] {
        "amp" => "&".into(),
        "lt" => "<".into(),
        "gt" => ">".into(),
        "quot" => "\"".into(),
        "apos" => "'".into(),
        "nbsp" => " ".into(),
        e => {
            let code = match (e.strip_prefix("#x"), e.strip_prefix('#')) {
                (Some(hex), _) => u32::from_str_radix(hex, 16).ok(),
                (_, Some(n)) => n.parse().ok(),
                _ => None,
            };
            code.and_then(char::from_u32).map_or(m[0].to_string(), String::from)
        }
    });
    let lines = s.split('\n').map(|l| trim(&SPACE.replace_all(l, " ")).to_string());
    lines.filter(|l| !l.is_empty()).collect::<Vec<_>>().join("\n")
}

/// An `editorialNotes` object ({short, standard}); None when it has no text.
pub(super) fn read(o: &Value, key: &str) -> Option<Notes> {
    let (full, short) = (plain(&o.text("standard")), plain(&o.text("short")));
    match (full.is_empty(), short.is_empty()) {
        (true, true) => None,
        (true, _) => Some((String::new(), short)),
        _ => Some((short, full)),
    }
    .map(|(short, full)| Notes {
        short,
        full,
        key: key.into(),
    })
}

/// The notes in a page: `editorialNotes` (the name Apple's API documents) wherever it stands; else the text of a
/// description's own window.
pub fn on_page(html: &str) -> Option<Notes> {
    let data = server_data(html)?;
    first_in(&data, &|o| read(o.child("editorialNotes")?, "editorialNotes")).or_else(|| {
        first_in(&data, &|o| {
            let full = plain(&o.child("modalPresentationDescriptor")?.text("paragraphText"));
            (!full.is_empty()).then(|| Notes {
                short: String::new(),
                full,
                key: "modalPresentationDescriptor.paragraphText".into(),
            })
        })
    })
}

/// The page's keys whose names speak of notes or a description, each with the length of its text and never the text.
pub fn keys(html: &str) -> Vec<String> {
    const MOST: usize = 12;
    fn walk(v: &Value, out: &mut Vec<String>, depth: u32) {
        if depth > DEPTH || out.len() >= MOST {
            return;
        }
        for (k, x) in v.entries() {
            let l = k.to_lowercase();
            if ["note", "descri", "paragraph"].iter().any(|w| l.contains(w)) || l == "tagline" {
                let what = match x {
                    Value::Text(t) => format!("({})", len(t)),
                    Value::Object(o) => {
                        let names: Vec<&str> = o.iter().take(6).map(|(n, _)| &**n).collect();
                        format!("{{{}}}", names.join(","))
                    }
                    _ => String::new(),
                };
                add_new(out, format!("{k}{what}"));
            }
            walk(x, out, depth + 1);
        }
        for x in v.items() {
            walk(x, out, depth + 1);
        }
    }
    let mut out = Vec::new();
    if let Some(data) = server_data(html) {
        walk(&data, &mut out, 0);
    }
    out
}

fn page(net: &dyn Http, id: &str, country: &str, language: &str) -> Look<String> {
    let url = format!(
        "https://music.apple.com/{}/album/{id}?l={}",
        store(country),
        page_language(language)
    );
    super::motion::page_html(net, &url)
}

/// Album [id]'s notes from its public page.
pub fn of_album(net: &dyn Http, id: &str, country: &str, language: &str) -> Look<Notes> {
    match page(net, id, country, language) {
        Look::Found(html) => on_page(&html).map_or(Look::not("none on the page", false), Look::Found),
        Look::Not { why, retry } => Look::Not { why, retry },
    }
}

/// The self test's look at one album's page: what was read, and the keys that might hold notes.
pub fn probe(net: &dyn Http, id: &str, country: &str, language: &str) -> String {
    let html = match page(net, id, country, language) {
        Look::Found(html) => html,
        Look::Not { why, .. } => return format!("album {id}: {why}"),
    };
    let read = on_page(&html).map_or("no notes read".into(), |n| {
        let (short, full) = (len(&n.short), len(&n.full));
        format!("notes from {} (short {short}, whole {full} chars)", n.key)
    });
    let keys = keys(&html);
    let keys = if keys.is_empty() {
        "none".into()
    } else {
        keys.join(", ")
    };
    format!("album {id}: {read}; keys: {keys}")
}
