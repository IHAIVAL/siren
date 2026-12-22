//! Web pages as text.

use regex::Regex;
use siren_text::{re, trim};
use std::ops::Range;
use std::sync::LazyLock;

/// (a few names stand for a plain space or for nothing)
const NAMED: &[(&str, &str)] = &[
    ("amp", "&"),
    ("lt", "<"),
    ("gt", ">"),
    ("quot", "\""),
    ("apos", "'"),
    ("nbsp", " "),
    ("ensp", " "),
    ("emsp", " "),
    ("thinsp", " "),
    ("zwnj", ""),
    ("zwj", ""),
    ("shy", ""),
    ("lsquo", "‘"),
    ("rsquo", "’"),
    ("sbquo", "‚"),
    ("ldquo", "“"),
    ("rdquo", "”"),
    ("bdquo", "„"),
    ("laquo", "«"),
    ("raquo", "»"),
    ("lsaquo", "‹"),
    ("rsaquo", "›"),
    ("hellip", "…"),
    ("middot", "·"),
    ("bull", "•"),
    ("ndash", "–"),
    ("mdash", "—"),
    ("horbar", "―"),
    ("prime", "′"),
    ("Prime", "″"),
    ("tilde", "~"),
    ("sim", "~"),
    ("times", "×"),
    ("divide", "÷"),
    ("deg", "°"),
    ("plusmn", "±"),
    ("hearts", "♥"),
    ("spades", "♠"),
    ("clubs", "♣"),
    ("diams", "♦"),
    ("copy", "©"),
    ("reg", "®"),
    ("trade", "™"),
    ("iexcl", "¡"),
    ("iquest", "¿"),
    ("sect", "§"),
    ("para", "¶"),
    ("cent", "¢"),
    ("pound", "£"),
    ("yen", "¥"),
    ("euro", "€"),
    ("larr", "←"),
    ("rarr", "→"),
    ("uarr", "↑"),
    ("darr", "↓"),
    ("harr", "↔"),
    ("frasl", "⁄"),
    ("micro", "µ"),
    ("infin", "∞"),
    ("star", "☆"),
    ("agrave", "à"),
    ("aacute", "á"),
    ("acirc", "â"),
    ("auml", "ä"),
    ("ccedil", "ç"),
    ("egrave", "è"),
    ("eacute", "é"),
    ("ecirc", "ê"),
    ("euml", "ë"),
    ("iacute", "í"),
    ("iuml", "ï"),
    ("ntilde", "ñ"),
    ("oacute", "ó"),
    ("ocirc", "ô"),
    ("ouml", "ö"),
    ("uacute", "ú"),
    ("ugrave", "ù"),
    ("uuml", "ü"),
    ("szlig", "ß"),
    ("Eacute", "É"),
    ("Agrave", "À"),
    ("Ouml", "Ö"),
    ("Uuml", "Ü"),
    ("Auml", "Ä"),
];
static ENTITY: LazyLock<Regex> =
    LazyLock::new(|| re(r"&(#[xX][0-9a-fA-F]{1,6}|#[0-9]{1,7}|[A-Za-z][A-Za-z0-9]{1,8});"));
static DROP: LazyLock<Elements> = LazyLock::new(|| {
    Elements::new(
        "script|style|noscript|head|svg|button|select|textarea|template",
        r"\s*",
        true,
    )
});
static COMMENT: LazyLock<Regex> = LazyLock::new(|| re(r"(?s)<!--.*?-->"));
static BREAK: LazyLock<Regex> = LazyLock::new(|| {
    re(r"(?i)<(?:br\b[^>]*|/?p\b[^>]*|/div\s*|/li\s*|/td\s*|/th\s*|/tr\s*|/h[1-6]\s*|/blockquote\s*|/dd\s*|/dt\s*)>")
});
static TAG: LazyLock<Regex> = LazyLock::new(|| re(r"<[^>]+>"));
static SPACES: LazyLock<Regex> = LazyLock::new(|| re(r"\s+"));

/// Elements by their tags' names, each from its opening tag to the first closing tag of the same name (what is inside is
/// not looked at: one within another ends the outer one early, as the old app's `<(a|b)…>(.*?)</\1>` did).
pub(crate) struct Elements {
    open: Regex,
    close: Regex,
    any_case: bool,
}

pub(crate) struct Element<'a> {
    pub at: Range<usize>,
    pub name: &'a str,
    pub attrs: &'a str,
    pub inner: &'a str,
}

impl Elements {
    /// [names]: `a|b|h[1-6]`; [end]: what may stand between the closing tag's name and its `>`.
    pub fn new(names: &str, end: &str, any_case: bool) -> Elements {
        let i = if any_case { "(?i)" } else { "" };
        Elements {
            open: re(&format!(r"{i}<({names})\b([^>]*)>")),
            close: re(&format!("{i}</({names}){end}>")),
            any_case,
        }
    }

    pub fn of<'a>(&'a self, s: &'a str) -> impl Iterator<Item = Element<'a>> + 'a {
        let mut from = 0;
        std::iter::from_fn(move || {
            loop {
                let open = self.open.captures_at(s, from)?;
                let (at, name) = (open.get(0)?, open.get(1)?);
                let same = |n: &str| n == name.as_str() || self.any_case && n.eq_ignore_ascii_case(name.as_str());
                let mut to = at.end();
                while let Some(close) = self.close.captures_at(s, to) {
                    let (end, n) = (close.get(0)?, close.get(1)?);
                    if same(n.as_str()) {
                        from = end.end();
                        return Some(Element {
                            at: at.start()..end.end(),
                            name: name.as_str(),
                            attrs: open.get(2)?.as_str(),
                            inner: &s[at.end()..end.start()],
                        });
                    }
                    to = end.end();
                }
                // (never closed: from the next tag on)
                from = at.start() + 1;
            }
        })
    }

    /// [s] with [with] in each one's place.
    pub fn replace(&self, s: &str, with: &str) -> String {
        let mut out = String::with_capacity(s.len());
        let mut from = 0;
        for e in self.of(s) {
            out.push_str(&s[from..e.at.start]);
            out.push_str(with);
            from = e.at.end;
        }
        out + &s[from..]
    }
}

/// [s] with [with] in place of its tags.
pub(crate) fn no_tags(s: &str, with: &str) -> String {
    TAG.replace_all(s, with).into_owned()
}

/// Named and numeric entities decoded; text escaped twice ("&amp;lsquo;") decoded again (at most three times).
pub fn decode(s: &str) -> String {
    let mut cur = s.to_owned();
    for _ in 0..3 {
        let mut changed = false;
        // (in UTF-16: an emoji may be written as the two halves of its pair)
        let mut out: Vec<u16> = Vec::with_capacity(cur.len());
        let mut from = 0;
        for m in ENTITY.captures_iter(&cur) {
            let (Some(whole), Some(name)) = (m.get(0), m.get(1)) else {
                continue;
            };
            let name = name.as_str();
            out.extend(cur[from..whole.start()].encode_utf16());
            from = whole.end();
            if let Some(number) = name.strip_prefix('#') {
                push_number(&mut out, number);
            } else if let Some((_, text)) = NAMED.iter().find(|(n, _)| *n == name) {
                out.extend(text.encode_utf16());
            } else {
                out.extend(whole.as_str().encode_utf16());
                continue;
            }
            changed = true;
        }
        if !changed {
            break;
        }
        out.extend(cur[from..].encode_utf16());
        cur = String::from_utf16_lossy(&out);
    }
    cur
}

/// `#8217`, `#x2019`: its character, nothing for a number that has none.
fn push_number(out: &mut Vec<u16>, n: &str) {
    let code = match n.strip_prefix(['x', 'X']) {
        Some(h) => u32::from_str_radix(h, 16),
        None => n.parse(),
    };
    match code {
        Ok(0xa0) => out.push(' ' as u16),
        Ok(c @ 0..=0xffff) => out.push(c as u16),
        Ok(c) => out.extend(
            char::from_u32(c)
                .into_iter()
                .flat_map(|c| c.encode_utf16(&mut [0; 2]).to_vec()),
        ),
        Err(_) => {}
    }
}

/// A page's text, one line per line break or paragraph, without scripts and empty lines.
pub fn lines(html: &str) -> Vec<String> {
    let s = COMMENT.replace_all(html, "");
    let s = DROP.replace(&s, "\n");
    let s = BREAK.replace_all(&s, "\n");
    decode(&no_tags(&s, ""))
        .split('\n')
        .map(|l| trim(&SPACES.replace_all(&l.replace(['\u{200b}', '\u{feff}'], ""), " ")).to_owned())
        .filter(|l| !l.is_empty())
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn entities() {
        assert_eq!(decode("a&amp;lsquo;b&#8217;&#x41;&nbsp;&zwj;c"), "a‘b’A c");
        assert_eq!(decode("&bogus; &#1114112;x & y"), "&bogus; x & y");
        assert_eq!(decode("&#55357;&#56842;"), "😊");
    }

    #[test]
    fn an_element_ends_at_the_first_closing_tag_of_its_name() {
        let e = Elements::new("rt|rp", r"\s*", true);
        assert_eq!(e.replace("a<rt>b<rp>c</rp>d</RT >e<rt>f", ""), "ae<rt>f");
        // (the first is never closed, the one in it is)
        assert_eq!(e.replace("<rt>a<rp>b</rp>c", "-"), "<rt>a-c");
        let names: Vec<String> = e
            .of("<rtc><RP x=1></rp>")
            .map(|e| e.name.to_owned() + e.attrs)
            .collect();
        assert_eq!(names, ["RP x=1"]);
    }

    #[test]
    fn a_pages_lines() {
        let page = "<head><title>x</title></head><p>夜に&nbsp;駆ける<!-- <p> --></p><br/>a <b>b</b>\u{200b}<script>var a = '<p>';</script><div> </div>c";
        assert_eq!(lines(page), ["夜に 駆ける", "a b", "c"]);
    }
}
