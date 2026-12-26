//! A folder of a WebDAV server (a NAS, Nextcloud; docs/NETWORK_SOURCES_PLAN.md 3, 7), always over TLS ([`super::http`]).
//! A folder is listed with PROPFIND, a file read with GET and a Range. Read-only: no other request is ever made.

use super::fs::{Asked, Entry, Failure, Folder, Kind, OldText, decode, join, last};
use super::http::{Http, Reply, VERSIONS};
use super::{time, tls};
use quick_xml::Reader;
use quick_xml::events::Event;
use siren_net::server::ServerTls;
use siren_text::re;
use siren_text::regex::Regex;
use std::io::Read;
use std::sync::{Arc, LazyLock};

const ASK: &str = "<?xml version=\"1.0\" encoding=\"utf-8\"?><D:propfind xmlns:D=\"DAV:\"><D:prop><D:resourcetype/><D:getcontentlength/><D:getlastmodified/></D:prop></D:propfind>";
/// (a folder of some 100,000 files)
const MOST: u64 = 128 << 20;

pub struct Dav {
    http: Http,
    /// The address' path, the root of everything here.
    base: String,
    old: Arc<dyn OldText>,
}

/// One entry of an answer; [path]: decoded, no slash at either end.
#[derive(Debug, PartialEq)]
struct Found {
    path: String,
    dir: bool,
    size: i64,
    modified: i64,
}

fn trimmed(p: &str) -> &str {
    p.trim_matches('/')
}

fn refused(code: u16) -> Failure {
    match code {
        401 | 403 => Failure::new(Kind::SignIn, format!("sign-in refused ({code})")),
        404 | 410 => Failure::new(Kind::NoFolder, "not found"),
        _ => Failure::broken(format!("the server said {code}")),
    }
}

impl Dav {
    pub fn new(
        host: &str,
        port: u16,
        base: &str,
        user: &str,
        password: Option<&str>,
        pin: &str,
        old: Arc<dyn OldText>,
    ) -> Asked<Dav> {
        let tls = ServerTls::new(host, pin, VERSIONS).map_err(tls::failure)?;
        Ok(Dav {
            http: Http::new(host, port, user, password, tls),
            base: base.into(),
            old,
        })
    }

    fn url(&self, path: &str, dir: bool) -> String {
        let p = join(&self.base, path);
        let p = trimmed(&p);
        if p.is_empty() {
            return "/".into();
        }
        let mut s = String::new();
        for part in p.split('/') {
            s.push('/');
            s += &encode(part);
        }
        if dir {
            s.push('/');
        }
        s
    }

    fn find(&self, path: &str, dir: bool, depth: &str) -> Asked<Vec<Found>> {
        let headers = [("Depth", depth), ("Content-Type", "application/xml; charset=utf-8")];
        let mut r = self
            .http
            .send("PROPFIND", &self.url(path, dir), &headers, Some(ASK.as_bytes()))?;
        match r.code {
            207 => {
                let b = r.whole(MOST)?;
                self.http.done(r);
                parse(&b, &*self.old).ok_or_else(|| Failure::new(Kind::NoDav, "not a WebDAV answer"))
            }
            code => {
                self.http.done(r);
                Err(match code {
                    200 | 400 | 405 | 415 | 501 => Failure::new(Kind::NoDav, format!("no WebDAV here ({code})")),
                    _ => refused(code),
                })
            }
        }
    }

    /// The part of the file that came, into [b].
    fn part(&self, r: &mut Reply, pos: i64, b: &mut [u8]) -> Asked<usize> {
        static RANGE: LazyLock<Regex> = LazyLock::new(|| re(r"bytes(?-u:\s)+([0-9]+)-"));
        match r.code {
            206 => {
                // (another part than asked for would be played as noise)
                let from = r
                    .header("content-range")
                    .and_then(|h| RANGE.captures(h))
                    .and_then(|m| m[1].parse::<i64>().ok());
                if from.is_some_and(|f| f != pos) {
                    return Err(Failure::broken("the server sent another part"));
                }
            }
            // (a server that knows no ranges sends the whole file: what is before [pos] is let go by)
            200 => {
                let mut left = pos;
                while left > 0 {
                    let most = b.len().min(usize::try_from(left).unwrap_or(usize::MAX));
                    match r.read(&mut b[..most])? {
                        0 => return Ok(0),
                        n => left -= n as i64,
                    }
                }
            }
            416 => return Ok(0),
            code => return Err(refused(code)),
        }
        let mut got = 0;
        while got < b.len() {
            match r.read(&mut b[got..])? {
                0 => break,
                n => got += n,
            }
        }
        Ok(got)
    }
}

impl Folder for Dav {
    fn list(&self, dir: &str) -> Asked<Vec<Entry>> {
        let l = self.find(dir, true, "1")?;
        let me = join(&self.base, dir);
        let me = trimmed(&me);
        // (the folder itself is in the answer: known by its path, or, behind a proxy that renames paths, as the one above
        // the rest)
        let depth = |f: &Found| f.path.matches('/').count() + !f.path.is_empty() as usize;
        let own = l.iter().position(|f| f.path == me).or_else(|| {
            let top = l.iter().map(depth).min()?;
            let mut at = l.iter().enumerate().filter(|(_, f)| depth(f) == top).map(|(i, _)| i);
            at.next().filter(|_| at.next().is_none())
        });
        let rest = l.into_iter().enumerate().filter(|(i, _)| Some(*i) != own);
        Ok(rest
            .filter_map(|(_, f)| {
                let name = last(&f.path);
                if matches!(name, "" | "." | "..") {
                    return None;
                }
                Some(Entry {
                    path: join(dir, name),
                    name: name.into(),
                    dir: f.dir,
                    size: if f.dir { 0 } else { f.size },
                    modified: f.modified,
                })
            })
            .collect())
    }

    fn stat(&self, path: &str) -> Asked<Option<Entry>> {
        match self.find(path, false, "0") {
            Ok(l) => Ok(l.into_iter().next().map(|f| Entry {
                path: path.into(),
                name: last(path).into(),
                dir: f.dir,
                size: if f.dir { 0 } else { f.size },
                modified: f.modified,
            })),
            Err(e) if e.kind == Kind::NoFolder => Ok(None),
            Err(e) => Err(e),
        }
    }

    fn read(&self, path: &str, pos: i64, buf: &mut [u8]) -> Asked<usize> {
        if buf.is_empty() {
            return Ok(0);
        }
        let range = format!("bytes={pos}-{}", pos + buf.len() as i64 - 1);
        let mut r = self
            .http
            .send("GET", &self.url(path, false), &[("Range", &range)], None)?;
        let got = self.part(&mut r, pos, buf);
        self.http.done(r);
        got
    }

    fn reset(&self) {
        self.http.reset();
    }

    fn refused(&self) -> bool {
        self.http.refused()
    }

    fn close(&self) {
        self.http.close();
    }
}

/// A path part as an address has it: everything but letters, digits and "-._~" as %XX of its UTF-8.
pub(super) fn encode(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    for b in s.bytes() {
        if b.is_ascii_alphanumeric() || b"-._~".contains(&b) {
            out.push(b as char);
        } else {
            out += &format!("%{b:02X}");
        }
    }
    out
}

/// What is written as %XX read back.
pub fn unescape(s: &str, old: &dyn OldText) -> String {
    if !s.contains('%') {
        return s.into();
    }
    let b = s.as_bytes();
    let mut out = Vec::with_capacity(b.len());
    let mut i = 0;
    let digit = |i: usize| b.get(i).and_then(|c| (*c as char).to_digit(16));
    while i < b.len() {
        match (b[i], digit(i + 1), digit(i + 2)) {
            (b'%', Some(h), Some(l)) => {
                out.push((h << 4 | l) as u8);
                i += 3;
            }
            (c, ..) => {
                out.push(c);
                i += 1;
            }
        }
    }
    decode(&out, old)
}

/// The path in an address the server gave ("https://nas/dav/a%20b/", "/dav/a%20b"): decoded part by part.
fn href_path(href: &str, old: &dyn OldText) -> String {
    let mut s = siren_text::trim(href);
    if let Some(i) = s.find("://").filter(|i| *i > 0) {
        let rest = &s[i + 3..];
        s = rest.find('/').map_or("", |p| &rest[p..]);
    }
    let s = s.split(['?', '#']).next().unwrap_or_default();
    let parts: Vec<String> = s
        .split('/')
        .filter(|p| !p.is_empty())
        // (a "/" written as %2F in a name would make a path of it: such a name is not taken apart, it is left out)
        .map(|p| Some(unescape(p, old)).filter(|d| !d.contains('/')).unwrap_or_default())
        .collect();
    parts.join("/")
}

/// The entries of a PROPFIND's answer; None when it is none.
fn parse(body: &[u8], old: &dyn OldText) -> Option<Vec<Found>> {
    let whole = String::from_utf8_lossy(body);
    let mut r = Reader::from_str(whole.trim_start_matches('\u{FEFF}'));
    r.config_mut().expand_empty_elements = true;
    let mut out = Vec::new();
    let mut seen = false;
    let (mut href, mut in_type) = (String::new(), false);
    let mut f = Found {
        path: String::new(),
        dir: false,
        size: 0,
        modified: 0,
    };
    let mut text = String::new();
    loop {
        match r.read_event().ok()? {
            Event::Eof => break,
            Event::Start(e) => {
                text.clear();
                match e.local_name().as_ref() {
                    "multistatus" => seen = true,
                    "response" => {
                        href.clear();
                        (f.dir, f.size, f.modified) = (false, 0, 0);
                    }
                    "resourcetype" => in_type = true,
                    "collection" if in_type => f.dir = true,
                    _ => {}
                }
            }
            Event::Text(t) => text += &t,
            Event::CData(t) => text += &t,
            // (a page's own words, which may name a file of this phone, are not looked up)
            Event::GeneralRef(e) => match e.resolve_char_ref().ok()? {
                Some(c) => text.push(c),
                None => text += quick_xml::escape::resolve_xml_entity(&e).unwrap_or_default(),
            },
            Event::End(e) => {
                match e.local_name().as_ref() {
                    "href" if href.is_empty() => href.clone_from(&text),
                    "resourcetype" => in_type = false,
                    "getcontentlength" => {
                        if let Ok(n) = siren_text::trim(&text).parse() {
                            f.size = n;
                        }
                    }
                    "getlastmodified" => {
                        if let Some(t) = time::http(&text) {
                            f.modified = t;
                        }
                    }
                    "response" => out.push(Found {
                        path: href_path(&href, old),
                        ..f
                    }),
                    _ => {}
                }
                text.clear();
            }
            _ => {}
        }
    }
    seen.then_some(out)
}

#[cfg(test)]
mod tests {
    use super::*;

    struct None_;
    impl OldText for None_ {
        fn old(&self, _: &[u8]) -> Option<String> {
            None
        }
    }

    #[test]
    fn answers() {
        let x = r#"<?xml version="1.0"?><d:multistatus xmlns:d="DAV:" xmlns:o="urn:x">
            <d:response><d:href>/dav/Music%20%26/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype><d:getlastmodified>Tue, 22 Dec 2026 13:31:55 GMT</d:getlastmodified></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
              <d:propstat><d:prop><d:getcontentlength/></d:prop><d:status>HTTP/1.1 404 Not Found</d:status></d:propstat></d:response>
            <d:response><d:href>https://nas:5006/dav/Music%20%26/%EA%B0%80+100%25%3F.mp3</d:href><d:propstat><d:prop><d:resourcetype/><d:getcontentlength>42</d:getcontentlength><o:collection/></d:prop></d:propstat></d:response>
            </d:multistatus>"#;
        let l = parse(x.as_bytes(), &None_).unwrap();
        assert_eq!(
            l.iter().map(|f| &*f.path).collect::<Vec<_>>(),
            ["dav/Music &", "dav/Music &/가+100%?.mp3"]
        );
        assert_eq!(l.iter().map(|f| f.dir).collect::<Vec<_>>(), [true, false]);
        assert_eq!(l[1].size, 42);
        assert_eq!(l[0].modified, 1_797_946_315_000);
        assert_eq!(encode("a b?#%가/"), "a%20b%3F%23%25%EA%B0%80%2F");
        assert_eq!(unescape(&encode("a b?#%가/"), &None_), "a b?#%가/");
        assert_eq!(parse(b"<html><body>hi</body></html>", &None_), None);
        assert_eq!(parse(b"hi <", &None_), None);
        // a page that is asked for a secret of the phone's gives none
        let bomb = r#"<?xml version="1.0"?><!DOCTYPE a [<!ENTITY s SYSTEM "file:///etc/hostname">]><d:multistatus xmlns:d="DAV:"><d:response><d:href>/&s;</d:href></d:response></d:multistatus>"#;
        assert!(
            parse(bomb.as_bytes(), &None_)
                .unwrap_or_default()
                .iter()
                .all(|f| f.path.is_empty())
        );
    }
}
