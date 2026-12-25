//! Addresses and what is written in them, as Java reads and writes them: `URLEncoder`, `URLDecoder`, `java.net.URI` (the
//! phone's, which takes `_` in a host), base64 and its MIME decoder. Only for telling addresses apart: what may be asked
//! over the network is judged on the address as the client itself reads it (siren-net), never on this reading.

/// `URLEncoder.encode(s, "UTF-8")`: a space is `+`.
pub fn encode(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    for b in s.bytes() {
        match b {
            b'a'..=b'z' | b'A'..=b'Z' | b'0'..=b'9' | b'.' | b'-' | b'*' | b'_' => out.push(b as char),
            b' ' => out.push('+'),
            b => out.push_str(&format!("%{b:02X}")),
        }
    }
    out
}

/// `URLDecoder.decode(s, "UTF-8")`; None where it throws (a `%` without its two digits).
pub fn decode(s: &str) -> Option<String> {
    let mut out = Vec::with_capacity(s.len());
    let mut b = s.bytes();
    while let Some(c) = b.next() {
        match c {
            b'+' => out.push(b' '),
            b'%' => out.push((hex(b.next()?)? << 4) | hex(b.next()?)?),
            c => out.push(c),
        }
    }
    Some(String::from_utf8_lossy(&out).into_owned())
}

fn hex(b: u8) -> Option<u8> {
    (b as char).to_digit(16).map(|d| d as u8)
}

/// `Base64.getEncoder()`.
pub fn base64(b: &[u8]) -> String {
    const LETTERS: &[u8; 64] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    let mut out = String::with_capacity(b.len().div_ceil(3) * 4);
    for c in b.chunks(3) {
        let n = c.iter().fold(0u32, |n, b| n << 8 | *b as u32) << (8 * (3 - c.len()));
        for i in 0..4 {
            out.push(if i <= c.len() {
                LETTERS[(n >> (18 - 6 * i) & 63) as usize] as char
            } else {
                '='
            });
        }
    }
    out
}

/// `Base64.getMimeDecoder()`: what is no base64 is passed over; None where it throws (a letter left alone at the end).
pub fn mime_base64(s: &str) -> Option<Vec<u8>> {
    let value = |b: u8| match b {
        b'A'..=b'Z' => Some(b - b'A'),
        b'a'..=b'z' => Some(b - b'a' + 26),
        b'0'..=b'9' => Some(b - b'0' + 52),
        b'+' => Some(62),
        b'/' => Some(63),
        _ => None,
    };
    let b = s.as_bytes();
    let mut out = Vec::with_capacity(b.len() / 4 * 3);
    let (mut bits, mut have) = (0u32, 0);
    let mut i = 0;
    while i < b.len() {
        let c = b[i];
        i += 1;
        if c == b'=' {
            // (after two letters there are two of them, after three one)
            if have == 0 || have == 2 && b.get(i) != Some(&b'=') {
                return None;
            }
            i += (have == 2) as usize;
            break;
        }
        let Some(v) = value(c) else { continue };
        bits = bits << 6 | v as u32;
        have += 1;
        if have == 4 {
            out.extend_from_slice(&bits.to_be_bytes()[1..]);
            (bits, have) = (0, 0);
        }
    }
    match have {
        1 => return None,
        2 => out.push((bits >> 4) as u8),
        3 => out.extend_from_slice(&((bits >> 2) as u16).to_be_bytes()),
        _ => {}
    }
    b[i..].iter().all(|c| value(*c).is_none()).then_some(out)
}

/// `java.net.URI`: its parts as they are written, None for a part that is not there.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Uri<'a> {
    pub scheme: Option<&'a str>,
    pub user_info: Option<&'a str>,
    pub host: Option<&'a str>,
    /// −1: none given.
    pub port: i32,
    /// None only for an address without slashes after its scheme ("mailto:…").
    pub raw_path: Option<&'a str>,
    pub raw_query: Option<&'a str>,
}

const UNRESERVED: &str = "-_.!~*'()";

/// All of [s] is made of letters, digits, [more], `%XX` and what is neither ASCII nor a space or control character.
fn made_of(s: &str, more: &[&str]) -> bool {
    let b = s.as_bytes();
    s.char_indices().all(|(i, c)| match c {
        '%' => b.get(i + 1..i + 3).is_some_and(|h| h.iter().all(u8::is_ascii_hexdigit)),
        c if c.is_ascii() => c.is_ascii_alphanumeric() || more.iter().any(|m| m.contains(c)),
        c => c > '\u{9f}' && !crate::is_space(c),
    })
}

impl<'a> Uri<'a> {
    /// `URI(s)`; None where it throws.
    pub fn parse(s: &'a str) -> Option<Uri<'a>> {
        let mut u = Uri {
            port: -1,
            ..Uri::default()
        };
        let mut rest = s;
        if let Some(i) = s.find([':', '/', '?', '#'])
            && s[i..].starts_with(':')
        {
            let scheme = &s[..i];
            let mut c = scheme.chars();
            if !c.next()?.is_ascii_alphabetic() || !c.all(|c| c.is_ascii_alphanumeric() || "+-.".contains(c)) {
                return None;
            }
            u.scheme = Some(scheme);
            rest = &s[i + 1..];
            if !rest.starts_with('/') {
                let part = rest.split('#').next()?;
                return (!part.is_empty() && made_of(part, &[UNRESERVED, ";/?:@&=+$,[]"])).then_some(u);
            }
        }
        if let Some(r) = rest.strip_prefix("//") {
            let end = r.find(['/', '?', '#']).unwrap_or(r.len());
            if end > 0 {
                u.authority(&r[..end])?;
            } else if r.is_empty() {
                return None;
            }
            rest = &r[end..];
        }
        let (rest, fragment) = rest.split_once('#').unwrap_or((rest, ""));
        let (path, query) = match rest.split_once('?') {
            Some((p, q)) => (p, Some(q)),
            None => (rest, None),
        };
        u.raw_path = Some(path);
        u.raw_query = query;
        let text = |t: &str| made_of(t, &[UNRESERVED, ";/?:@&=+$,[]"]);
        (made_of(path, &[UNRESERVED, ":@&=+$,;/"]) && query.is_none_or(text) && text(fragment)).then_some(u)
    }

    /// `host.lowercase()`.
    pub fn host_lowercase(&self) -> Option<String> {
        self.host.map(str::to_lowercase)
    }

    /// A server's name and port, or only a name of some registry (no host then).
    fn authority(&mut self, a: &'a str) -> Option<()> {
        match server(a) {
            Some((user, host, port)) => (self.user_info, self.host, self.port) = (user, Some(host), port),
            None if made_of(a, &[UNRESERVED, "$,;:@&=+"]) => {}
            None => return None,
        }
        Some(())
    }
}

/// `URI(base).resolve(to).toString()`; None where either is no address.
pub fn resolve(base: &str, to: &str) -> Option<String> {
    let (b, t) = (Uri::parse(base)?, Uri::parse(to)?);
    let (Some(base_path), Some(path)) = (b.raw_path, t.raw_path) else {
        return Some(to.into());
    };
    let (Some(scheme), None) = (b.scheme, t.scheme) else {
        return Some(to.into());
    };
    if to.starts_with('#') {
        return Some(format!("{}{to}", base.split('#').next()?));
    }
    let tail = &to[to.find(['?', '#']).unwrap_or(to.len())..];
    if !to[..to.len() - tail.len()]
        .strip_suffix(path)?
        .trim_matches('/')
        .is_empty()
    {
        return Some(format!("{scheme}:{to}"));
    }
    let head = base.split(['?', '#']).next()?.strip_suffix(base_path)?;
    if path.starts_with('/') {
        return Some(format!("{head}{path}{tail}"));
    }
    let dir = &base_path[..base_path.rfind('/').map_or(0, |i| i + 1)];
    Some(format!("{head}{}{tail}", normal(&format!("{dir}{path}"))))
}

/// A path without its `.` and `..` steps; doubled slashes become one when there are any of those or of these.
fn normal(path: &str) -> String {
    let odd = |s: &str| s == "." || s == "..";
    if !path.contains("//") && !path.split('/').any(odd) {
        return path.into();
    }
    let mut out: Vec<&str> = Vec::new();
    for step in path.split_inclusive('/').filter(|s| *s != "/") {
        match step.trim_end_matches('/') {
            "." => {}
            ".." => drop(out.pop()),
            _ => out.push(step),
        }
    }
    format!("{}{}", if path.starts_with('/') { "/" } else { "" }, out.concat())
}

/// The host, in small letters, of an address that is https and names no port and no user; None for any other. What the
/// allow-lists are held against.
pub fn https_host(url: &str) -> Option<String> {
    let u = Uri::parse(url)?;
    if u.scheme == Some("https") && u.user_info.is_none() && u.port == -1 {
        u.host_lowercase()
    } else {
        None
    }
}

/// (user, host, port) of `user@host:port`.
fn server(a: &str) -> Option<(Option<&str>, &str, i32)> {
    let (user, a) = match a.split_once('@') {
        Some((u, h)) => (Some(u), h),
        None => (None, a),
    };
    if user.is_some_and(|u| !made_of(u, &[UNRESERVED, ";:&=+$,"])) {
        return None;
    }
    let end = if a.starts_with('[') {
        a.find(']')? + 1
    } else {
        a.find(':').unwrap_or(a.len())
    };
    let (host, port) = a.split_at(end);
    let port = match port.strip_prefix(':') {
        None if port.is_empty() => -1,
        Some("") => -1,
        Some(p) if p.bytes().all(|b| b.is_ascii_digit()) => p.parse().ok()?,
        _ => return None,
    };
    let known = match host.strip_prefix('[') {
        Some(h) => h.trim_end_matches(']').parse::<std::net::Ipv6Addr>().is_ok(),
        None => host.parse::<std::net::Ipv4Addr>().is_ok() || is_host_name(host),
    };
    known.then_some((user, host, port))
}

fn is_host_name(h: &str) -> bool {
    let labels: Vec<&str> = h.strip_suffix('.').unwrap_or(h).split('.').collect();
    let label = |l: &&str| {
        l.starts_with(|c: char| c.is_ascii_alphanumeric())
            && !l.ends_with('-')
            && l.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'-' || b == b'_')
    };
    // (the last of several begins with a letter, so that a wrong IPv4 address is no name)
    labels.iter().all(label)
        && (labels.len() == 1 || labels[labels.len() - 1].starts_with(|c: char| c.is_ascii_alphabetic()))
}

/// The values of a query (`a=1&b=2`), decoded; the later of two of one name, and none for what can't be decoded.
pub fn query(raw: Option<&str>, name: &str) -> Option<String> {
    raw?.split('&')
        .filter_map(|p| p.split_once('=').filter(|(k, _)| *k == name))
        .filter_map(|(_, v)| decode(v))
        .next_back()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn written_and_read_as_java_does() {
        assert_eq!(encode("夜 a+b~*"), "%E5%A4%9C+a%2Bb%7E*");
        assert_eq!(decode("%E5%A4%9C+a%2Bb").as_deref(), Some("夜 a+b"));
        assert_eq!([decode("100%"), decode("%zz")], [None, None]);
    }

    #[test]
    fn from_one_address_to_another() {
        let from = |to: &str| resolve("https://a.com/x/y/z.m3u8?q=1#f", to).unwrap();
        assert_eq!(from("v.m3u8?a=b"), "https://a.com/x/y/v.m3u8?a=b");
        assert_eq!(from("/v/../u"), "https://a.com/v/../u");
        assert_eq!(from("v/./w/../u"), "https://a.com/x/y/v/u");
        assert_eq!(from("../../../v//w/.."), "https://a.com/v/");
        assert_eq!(from("//b.com/v"), "https://b.com/v");
        assert_eq!(from("http://b.com/../v"), "http://b.com/../v");
        assert_eq!(from("#g"), "https://a.com/x/y/z.m3u8?q=1#g");
        assert_eq!(from("?r=2"), "https://a.com/x/y/?r=2");
        assert_eq!(from(""), "https://a.com/x/y/");
        assert_eq!(resolve("https://a.com/x", "a b"), None);
    }

    #[test]
    fn only_a_plain_https_address_has_a_host_to_allow() {
        assert_eq!(https_host("https://A.com/x").as_deref(), Some("a.com"));
        for no in [
            "http://a.com/",
            "https://a.com:443/",
            "https://u@a.com/",
            "https:a",
            "a.com",
        ] {
            assert_eq!(https_host(no), None, "{no}");
        }
    }

    #[test]
    fn addresses() {
        let host = |s: &str| Uri::parse(s).map(|u| u.host.map(String::from));
        assert_eq!(
            host("https://m.blog.naver.com/a/1?x=1#y"),
            Some(Some("m.blog.naver.com".into()))
        );
        assert_eq!(host("https://a_b.tistory.com/1"), Some(Some("a_b.tistory.com".into())));
        // a name of some registry: an address, with no host
        assert_eq!(host("https://가사.com/1"), Some(None));
        assert_eq!(host("https://-a.com/1"), Some(None));
        for wrong in [
            "https://a.com/a b",
            "https://a.com/<b>",
            "https://",
            "https://a.com/%z",
            ":a",
            "https:",
        ] {
            assert_eq!(host(wrong), None, "{wrong}");
        }
        assert_eq!(host("//a.com/x"), Some(Some("a.com".into())));
        assert_eq!(host("/watch?v=1"), Some(None));
        let u = Uri::parse("https://me@a.com:81/가?q=%EA#z").unwrap();
        assert_eq!(
            (u.user_info, u.port, u.raw_path, u.raw_query),
            (Some("me"), 81, Some("/가"), Some("q=%EA"))
        );
        assert_eq!(Uri::parse("mailto:a@b.c").unwrap().raw_path, None);
    }

    #[test]
    fn a_querys_values() {
        assert_eq!(query(Some("a=1&b=x+y&a=2&c"), "a").as_deref(), Some("2"));
        assert_eq!(query(Some("a=1&b=x+y"), "b").as_deref(), Some("x y"));
        assert_eq!([query(Some("a=%"), "a"), query(None, "a")], [None, None]);
    }

    #[test]
    fn base64_with_line_breaks() {
        let text = |s: &str| mime_base64(s).map(|b| String::from_utf8(b).unwrap());
        assert_eq!(text("aGVs\r\nbG8=").as_deref(), Some("hello"));
        assert_eq!(text("aGVsbG8").as_deref(), Some("hello"));
        assert_eq!(text("aA==\n").as_deref(), Some("h"));
        assert_eq!([text("a"), text("aA="), text("aGVsbG8=a")], [None, None, None]);
        assert_eq!(text("").as_deref(), Some(""));
    }
}
