//! Spotify as a catalogue: the developer API's requests and their limits ([`api`]), what is kept of its answers and when
//! it is asked again ([`browse`]), and the web player's own queries as a second way to the same answers ([`web`]). The
//! sign-in and the web player's page are the app's.

pub mod api;
pub mod browse;
pub mod web;

use siren_text::json::Value;
use siren_text::web::encode;

/// How the ids of the playlists that Spotify makes itself begin (its editors', its charts, those made for a listener).
pub(crate) const SPOTIFYS: &str = "37i9dQZ";

/// `Uri.getQueryParameter(name)` of an API path: the first of that name, "" without a value.
pub(crate) fn param(path: &str, name: &str) -> Option<String> {
    let path = path.split('#').next().unwrap_or(path);
    let (_, query) = path.split_once('?')?;
    query.split('&').find_map(|p| {
        let (k, v) = p.split_once('=').unwrap_or((p, ""));
        (k == name).then(|| decode(v))
    })
}

/// Android's decoding of a query's value: what can't be read is the replacement character.
fn decode(v: &str) -> String {
    let b = v.as_bytes();
    let mut out = Vec::with_capacity(b.len());
    let mut i = 0;
    while i < b.len() {
        match b[i] {
            b'+' => out.push(b' '),
            b'%' => {
                let digits = b.get(i + 1..i + 3).and_then(|d| std::str::from_utf8(d).ok());
                match digits.and_then(|d| u8::from_str_radix(d, 16).ok()) {
                    Some(x) => out.push(x),
                    None => out.extend("\u{fffd}".bytes()),
                }
                i += 2;
            }
            c => out.push(c),
        }
        i += 1;
    }
    String::from_utf8_lossy(&out).into_owned()
}

/// `Uri.encode(s)`: a space is `%20`.
fn encode_part(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    for c in s.chars() {
        match c {
            c if c.is_ascii_alphanumeric() || "_-!.~'()*".contains(c) => out.push(c),
            ' ' => out.push_str("%20"),
            c => out.push_str(&encode(c.encode_utf8(&mut [0; 4]))),
        }
    }
    out
}

/// `o` with `name` said anew.
pub(crate) fn with(o: &Value, name: &str, v: impl Into<Value>) -> Value {
    let mut entries = o.entries().to_vec();
    let v = v.into();
    match entries.iter_mut().find(|(k, _)| k == name) {
        Some(e) => e.1 = v,
        None => entries.push((name.to_owned(), v)),
    }
    Value::Object(entries)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_paths_parameters() {
        let p = "/search?type=track,artist&q=%EB%B0%A4+a%2Bb&empty&q=2#x&limit=3";
        assert_eq!(param(p, "q").as_deref(), Some("밤 a+b"));
        assert_eq!(param(p, "type").as_deref(), Some("track,artist"));
        assert_eq!(param(p, "empty").as_deref(), Some(""));
        assert_eq!(param(p, "limit"), None);
        assert_eq!(param("/search?q=100%", "q").as_deref(), Some("100\u{fffd}"));
        assert_eq!(encode_part("밤 a+b~*"), "%EB%B0%A4%20a%2Bb~*");
    }
}
