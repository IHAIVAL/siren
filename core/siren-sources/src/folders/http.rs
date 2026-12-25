//! The few HTTP/1.1 requests [`super::dav`] makes, on TLS connections of its own (the app's client knows no PROPFIND and
//! trusts no home server's certificate). Connections are kept and used again; one the server closed meanwhile is made anew.
//!
//! The account goes only to this server: a redirect to another host or port is not followed. It is sent when the server asks
//! for it, as Basic or Digest. Once it was turned away the server is not asked any more ([`Http::refused`]).

use super::fs::{Asked, Failure, Kind};
use super::{locked, tls};
use crate::md5::md5;
use ring::digest;
use ring::rand::{SecureRandom, SystemRandom};
use siren_net::server::{ServerTls, Stream, Versions, connect};
use siren_text::re;
use siren_text::regex::Regex;
use siren_text::web::base64;
use std::collections::{HashMap, VecDeque};
use std::io::{self, BufRead, BufReader, Read, Write};
use std::sync::{LazyLock, Mutex, MutexGuard, PoisonError};

/// Connections kept for the next request (the player's three readers and a scan).
const IDLE_MAX: usize = 4;

pub(super) struct Http {
    host: String,
    port: u16,
    user: String,
    password: String,
    tls: ServerTls,
    state: Mutex<State>,
    /// Held while the account is sent and nobody knows yet whether it is taken: a wrong password is sent once, however many
    /// ask at the same time.
    trying: Mutex<()>,
}

#[derive(Default)]
struct State {
    idle: VecDeque<Conn>,
    closed: bool,
    /// How the server wants the account, once it has asked.
    auth: Option<Challenge>,
    nonces: u32,
    /// An address the server wanted the account for, and took it.
    taken: Option<String>,
    /// It turned the account away.
    refused: bool,
}

struct Conn {
    io: BufReader<Stream>,
    used: bool,
}

/// How a server wants the account: "scheme" ("basic" or "digest") and a digest's parts, by their names in small letters.
pub(super) type Challenge = HashMap<String, String>;

/// An answer: its body is read from it; [`Http::done`] with it, the connection is used again when all of it was read.
pub(super) struct Reply {
    pub code: u16,
    headers: HashMap<String, String>,
    conn: Conn,
    body: Body,
    keep: bool,
}

enum Body {
    Rest,
    Sized(u64),
    Chunked { left: u64, first: bool, end: bool },
}

impl Reply {
    pub fn header(&self, name: &str) -> Option<&str> {
        self.headers.get(name).map(|h| &**h)
    }

    /// The body, when it is not longer than `most`.
    pub fn whole(&mut self, most: u64) -> io::Result<Vec<u8>> {
        let mut b = Vec::new();
        self.take(most + 1).read_to_end(&mut b)?;
        if b.len() as u64 > most {
            return Err(io::Error::other("the answer is too long"));
        }
        Ok(b)
    }

    /// Reads up to `most` bytes that are left; true when that was all.
    fn finish(&mut self, most: usize) -> bool {
        let mut b = [0; 8192];
        let mut n = 0;
        while n <= most {
            match self.read(&mut b) {
                Ok(0) => return true,
                Ok(g) => n += g,
                Err(_) => return false,
            }
        }
        false
    }
}

fn broke_off<T>() -> io::Result<T> {
    Err(io::Error::new(io::ErrorKind::UnexpectedEof, "the answer broke off"))
}

impl Read for Reply {
    fn read(&mut self, b: &mut [u8]) -> io::Result<usize> {
        let io = &mut self.conn.io;
        if b.is_empty() {
            return Ok(0);
        }
        let left = match &mut self.body {
            Body::Rest => return io.read(b),
            Body::Sized(left) => left,
            Body::Chunked { end: true, .. } => return Ok(0),
            Body::Chunked { left, first, end } => {
                if *left == 0 {
                    if !*first {
                        line(io)?;
                    }
                    *first = false;
                    let size = line(io)?;
                    let size = size.split(';').next().unwrap_or_default().trim();
                    *left = u64::from_str_radix(size, 16).map_err(|_| io::Error::other("broken answer"))?;
                    if *left == 0 {
                        while !line(io)?.is_empty() {}
                        *end = true;
                        return Ok(0);
                    }
                }
                left
            }
        };
        if *left == 0 {
            return Ok(0);
        }
        let most = b.len().min(usize::try_from(*left).unwrap_or(usize::MAX));
        let n = io.read(&mut b[..most])?;
        if n == 0 {
            return broke_off();
        }
        *left -= n as u64;
        Ok(n)
    }
}

impl Http {
    pub fn new(host: &str, port: u16, user: &str, password: Option<&str>, tls: ServerTls) -> Http {
        Http {
            host: host.into(),
            port,
            user: user.into(),
            password: password.unwrap_or_default().into(),
            tls,
            state: Mutex::default(),
            trying: Mutex::default(),
        }
    }

    /// Whether the server turned the account away: nothing is asked of it any more.
    pub fn refused(&self) -> bool {
        self.state().refused
    }

    fn state(&self) -> MutexGuard<'_, State> {
        self.state.lock().unwrap_or_else(PoisonError::into_inner)
    }

    pub fn send(&self, method: &str, target: &str, headers: &[(&str, &str)], content: Option<&[u8]>) -> Asked<Reply> {
        let mut at = target.to_owned();
        let (mut hops, mut asked) = (0, false);
        loop {
            let one = {
                let s = self.state();
                s.auth.is_some() && (asked || s.taken.is_none())
            };
            let one = one.then(|| locked(&self.trying));
            let sent = {
                let s = self.state();
                if s.refused {
                    return Err(Failure::refused());
                }
                s.auth.clone()
            };
            let r = self.once(method, &at, headers, content, sent.as_ref())?;
            match r.code {
                401 if !self.user.is_empty() => {
                    let c = challenge(r.header("www-authenticate").unwrap_or_default());
                    self.done(r);
                    let c = c.ok_or_else(|| Failure::new(Kind::SignIn, "no known way to sign in"))?;
                    // (the account goes once more only when it had not gone, or as the answer to a number that is over)
                    let new = sent.is_none_or(|s| c["scheme"] == "digest" && c.get("nonce") != s.get("nonce"));
                    self.state().auth = Some(c);
                    if asked || !new {
                        self.turned_away(&at, one.is_some());
                        return Err(Failure::new(Kind::SignIn, "sign-in refused (401)"));
                    }
                    asked = true;
                }
                301 | 302 | 303 | 307 | 308 => {
                    let to = r.header("location").map(str::to_owned);
                    self.done(r);
                    hops += 1;
                    let Some(to) = to.filter(|_| hops <= 3) else {
                        return Err(Failure::broken("redirected without an end"));
                    };
                    at = self
                        .here(&to)
                        .ok_or_else(|| Failure::new(Kind::Other, "redirected to another server"))?;
                }
                _ => {
                    if asked && r.code < 500 {
                        self.state().taken = Some(at);
                    }
                    return Ok(r);
                }
            }
        }
    }

    /// The account was turned away at `at`: with a password that is wrong, or only there (some servers answer the same for a
    /// folder that is not for this account), which is told by asking for what it was taken for before. `held`: by a caller
    /// that holds [`Http::trying`].
    fn turned_away(&self, at: &str, held: bool) {
        let _one = (!held).then(|| locked(&self.trying));
        let (taken, auth) = {
            let s = self.state();
            if s.refused {
                return;
            }
            (s.taken.clone(), s.auth.clone())
        };
        if let Some(t) = taken.filter(|t| t != at) {
            match self.once("PROPFIND", &t, &[("Depth", "0")], None, auth.as_ref()) {
                Ok(r) if r.code == 401 => self.done(r),
                Ok(r) => return self.done(r),
                // (the connection broke: nothing is known by that)
                Err(_) => return,
            }
        }
        self.state().refused = true;
    }

    /// An address as a path of this server; None when it is another's.
    fn here(&self, location: &str) -> Option<String> {
        static ADDRESS: LazyLock<Regex> =
            LazyLock::new(|| re(r"^(?i-u:https)://([^/:?#@]+|\[[^\]]+\])(?::([0-9]+))?(/[^#]*)?$"));
        if location.contains(['\r', '\n']) {
            return None;
        }
        if location.starts_with('/') && !location.starts_with("//") {
            return Some(location.into());
        }
        let m = ADDRESS.captures(location)?;
        let port = m.get(2).map_or(Some(443), |p| p.as_str().parse().ok()).unwrap_or(443);
        if !m[1].eq_ignore_ascii_case(&self.host) || port != self.port {
            return None;
        }
        Some(m.get(3).map_or("/", |p| p.as_str()).into())
    }

    fn once(
        &self,
        method: &str,
        target: &str,
        headers: &[(&str, &str)],
        content: Option<&[u8]>,
        auth: Option<&Challenge>,
    ) -> Asked<Reply> {
        loop {
            let c = self.borrow()?;
            let used = c.used;
            match self.exchange(c, method, target, headers, content, auth) {
                // (kept too long: the server had closed it)
                Err(_) if used => {}
                r => return Ok(r?),
            }
        }
    }

    fn exchange(
        &self,
        mut c: Conn,
        method: &str,
        target: &str,
        headers: &[(&str, &str)],
        content: Option<&[u8]>,
        auth: Option<&Challenge>,
    ) -> io::Result<Reply> {
        let mut b = format!("{method} {target} HTTP/1.1\r\nHost: {}", self.host);
        if self.port != 443 {
            b += &format!(":{}", self.port);
        }
        b += "\r\nUser-Agent: Siren\r\nAccept-Encoding: identity\r\n";
        if let Some(a) = auth.and_then(|a| self.authorization(a, method, target)) {
            b += &format!("Authorization: {a}\r\n");
        }
        for (k, v) in headers {
            b += &format!("{k}: {v}\r\n");
        }
        if let Some(content) = content {
            b += &format!("Content-Length: {}\r\n", content.len());
        }
        b += "\r\n";
        let mut b = b.into_bytes();
        b.extend_from_slice(content.unwrap_or_default());
        c.io.get_mut().write_all(&b)?;
        c.io.get_mut().flush()?;
        answer(c)
    }

    fn borrow(&self) -> Asked<Conn> {
        {
            let mut s = self.state();
            if s.closed {
                return Err(Failure::broken("closed"));
            }
            if let Some(c) = s.idle.pop_back() {
                return Ok(c);
            }
        }
        let plain = connect(&self.host, self.port).map_err(|_| tls::unreachable())?;
        let io = BufReader::with_capacity(64 * 1024, self.tls.wrap(plain).map_err(tls::failure)?);
        Ok(Conn { io, used: false })
    }

    /// The answer was read as far as it was wanted. (What little is left is read, so the connection can be used again.)
    pub fn done(&self, mut r: Reply) {
        if !r.keep || !r.finish(32 * 1024) {
            return;
        }
        let mut c = r.conn;
        c.used = true;
        let mut s = self.state();
        let out = if s.closed {
            Some(c)
        } else {
            s.idle.push_back(c);
            if s.idle.len() > IDLE_MAX {
                s.idle.pop_front()
            } else {
                None
            }
        };
        drop(s);
        drop(out);
    }

    pub fn reset(&self) {
        let l = std::mem::take(&mut self.state().idle);
        drop(l);
    }

    pub fn close(&self) {
        self.state().closed = true;
        self.reset();
    }

    fn authorization(&self, a: &Challenge, method: &str, target: &str) -> Option<String> {
        let (user, pw) = (&self.user, &self.password);
        if a["scheme"] == "basic" {
            return Some(format!("Basic {}", base64(format!("{user}:{pw}").as_bytes())));
        }
        let count = {
            let mut s = self.state();
            s.nonces += 1;
            s.nonces
        };
        let mut random = [0; 16];
        SystemRandom::new().fill(&mut random).ok()?;
        Some(digest_line(a, user, pw, method, target, count, &hex(&random)))
    }
}

/// The `Authorization` that answers a Digest challenge.
fn digest_line(a: &Challenge, user: &str, pw: &str, method: &str, target: &str, count: u32, cnonce: &str) -> String {
    let part = |k: &str| a.get(k).map_or("", |v| &**v);
    let algorithm = a.get("algorithm");
    let alg = algorithm.map_or("MD5", |v| &**v);
    let sha = alg.to_ascii_uppercase().starts_with("SHA-256");
    let h = |s: String| {
        if sha {
            hex(digest::digest(&digest::SHA256, s.as_bytes()).as_ref())
        } else {
            md5(&s)
        }
    };
    let (realm, nonce) = (part("realm"), part("nonce"));
    let nc = format!("{count:08x}");
    let mut ha1 = h(format!("{user}:{realm}:{pw}"));
    if alg.to_ascii_lowercase().ends_with("-sess") {
        ha1 = h(format!("{ha1}:{nonce}:{cnonce}"));
    }
    let ha2 = h(format!("{method}:{target}"));
    let qop = part("qop")
        .split(',')
        .map(str::trim)
        .find(|q| q.eq_ignore_ascii_case("auth"));
    let response = h(match qop {
        Some(q) => format!("{ha1}:{nonce}:{nc}:{cnonce}:{q}:{ha2}"),
        None => format!("{ha1}:{nonce}:{ha2}"),
    });
    let mut s = format!(
        "Digest username=\"{}\", realm=\"{}\", nonce=\"{nonce}\", uri=\"{target}\", response=\"{response}\"",
        quote(user),
        quote(realm)
    );
    if algorithm.is_some() {
        s += &format!(", algorithm={alg}");
    }
    if let Some(o) = a.get("opaque") {
        s += &format!(", opaque=\"{o}\"");
    }
    if let Some(q) = qop {
        s += &format!(", qop={q}, nc={nc}, cnonce=\"{cnonce}\"");
    }
    s
}

fn quote(s: &str) -> String {
    s.replace('\\', "\\\\").replace('"', "\\\"")
}

/// Reads an answer's head.
fn answer(mut c: Conn) -> io::Result<Reply> {
    let no = || io::Error::other("not an HTTP answer");
    let (status, code, h) = loop {
        let status = line(&mut c.io)?;
        if !status.starts_with("HTTP/1.") {
            return Err(no());
        }
        let code: u16 = status.split(' ').nth(1).and_then(|n| n.parse().ok()).ok_or_else(no)?;
        let mut h: HashMap<String, String> = HashMap::new();
        loop {
            let l = line(&mut c.io)?;
            if l.is_empty() {
                break;
            }
            if h.len() > 200 {
                return Err(io::Error::other("too many headers"));
            }
            let (k, v) = l.split_once(':').unwrap_or((&l, ""));
            let v = v.trim();
            h.entry(k.trim().to_ascii_lowercase())
                .and_modify(|had| {
                    had.push_str(", ");
                    had.push_str(v);
                })
                .or_insert_with(|| v.to_owned());
        }
        if !(100..200).contains(&code) {
            break (status, code, h);
        }
    };
    let says = |name: &str, what: &str| h.get(name).is_some_and(|v| v.to_ascii_lowercase().contains(what));
    let body = if code == 204 || code == 304 {
        Body::Sized(0)
    } else if says("transfer-encoding", "chunked") {
        Body::Chunked {
            left: 0,
            first: true,
            end: false,
        }
    } else {
        h.get("content-length")
            .and_then(|n| n.parse().ok())
            .map_or(Body::Rest, Body::Sized)
    };
    let keep = !matches!(body, Body::Rest) && !says("connection", "close") && !status.starts_with("HTTP/1.0");
    Ok(Reply {
        code,
        headers: h,
        conn: c,
        body,
        keep,
    })
}

/// One line, without its end.
pub(super) fn line(i: &mut impl BufRead) -> io::Result<String> {
    Ok(String::from_utf8_lossy(&line_bytes(i)?).into_owned())
}

pub(super) fn line_bytes(i: &mut impl BufRead) -> io::Result<Vec<u8>> {
    const MOST: u64 = 64 * 1024;
    let mut b = Vec::new();
    i.take(MOST + 1).read_until(b'\n', &mut b)?;
    if b.pop() != Some(b'\n') {
        return Err(if b.len() as u64 >= MOST {
            io::Error::other("line too long")
        } else {
            io::Error::new(io::ErrorKind::UnexpectedEof, "the connection was closed")
        });
    }
    while b.last() == Some(&b'\r') {
        b.pop();
    }
    Ok(b)
}

/// The way to sign in picked from a WWW-Authenticate header: Digest (one this can do) before Basic.
pub(super) fn challenge(header: &str) -> Option<Challenge> {
    static SCHEME: LazyLock<Regex> =
        LazyLock::new(|| re(r"(?:^|,)(?-u:\s)*(?i-u:(Basic|Digest|Negotiate|NTLM|Bearer))(?-u:\b)"));
    static PARAM: LazyLock<Regex> =
        LazyLock::new(|| re(r#"([A-Za-z0-9_-]+)(?-u:\s)*=(?-u:\s)*(?:"((?:[^"\\]|\\.)*)"|([^\s,"]+))"#));
    // (a parameter of that name is no scheme)
    let is_name = |rest: &str| {
        rest.trim_start_matches([' ', '\t', '\n', '\x0B', '\x0C', '\r'])
            .starts_with('=')
    };
    let starts: Vec<_> = SCHEME
        .captures_iter(header)
        .filter(|m| !is_name(&header[m.get_match().end()..]))
        .collect();
    let all: Vec<Challenge> = starts
        .iter()
        .enumerate()
        .map(|(i, m)| {
            let end = starts.get(i + 1).map_or(header.len(), |n| n.get_match().start());
            let mut c: Challenge = PARAM
                .captures_iter(&header[m.get_match().end()..end])
                .map(|p| {
                    let v = p
                        .get(2)
                        .filter(|v| !v.is_empty())
                        .or(p.get(3))
                        .map_or("", |v| v.as_str());
                    (p[1].to_ascii_lowercase(), v.replace("\\\"", "\""))
                })
                .collect();
            c.insert("scheme".into(), m[1].to_ascii_lowercase());
            c
        })
        .collect();
    let known = |c: &&Challenge| {
        let alg = c.get("algorithm").map_or("MD5".into(), |a| a.to_ascii_uppercase());
        c["scheme"] == "digest"
            && matches!(alg.strip_suffix("-SESS").unwrap_or(&alg), "MD5" | "SHA-256")
            && c.get("qop")
                .is_none_or(|q| q.split(',').any(|q| q.trim().eq_ignore_ascii_case("auth")))
    };
    all.iter()
        .find(known)
        .or_else(|| all.iter().find(|c| c["scheme"] == "basic"))
        .cloned()
}

fn hex(b: &[u8]) -> String {
    b.iter().map(|b| format!("{b:02x}")).collect()
}

/// (the versions of TLS a WebDAV server is offered)
pub(super) const VERSIONS: Versions = Versions::Both;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn ways_to_sign_in() {
        assert_eq!(challenge("Basic realm=\"a, b\"").unwrap()["scheme"], "basic");
        let c = challenge(
            "Negotiate, Basic realm=\"x\", Digest realm=\"n=1, \\\"q\\\"\", nonce=\"abc=\", qop=\"auth,auth-int\", algorithm=SHA-256, stale=FALSE",
        )
        .unwrap();
        let got = ["scheme", "realm", "nonce", "qop", "algorithm"].map(|k| &*c[k]);
        assert_eq!(got, ["digest", "n=1, \"q\"", "abc=", "auth,auth-int", "SHA-256"]);
        let c = challenge("Digest realm=\"x\", nonce=\"1\", algorithm=SHA-512-256, Basic realm=\"x\"").unwrap();
        assert_eq!(c["scheme"], "basic");
        assert_eq!((challenge("Negotiate, NTLM"), challenge("")), (None, None));
    }

    #[test]
    fn sums_are_the_known_ones() {
        assert_eq!(md5(""), "d41d8cd98f00b204e9800998ecf8427e");
        assert_eq!(md5("abc"), "900150983cd24fb0d6963f7d28e17f72");
        let long = "12345678901234567890123456789012345678901234567890123456789012345678901234567890";
        assert_eq!(md5(long), "57edf4a22be3c955ac49da2e2107b67a");
        assert_eq!(
            ["", "f", "fo", "foo", "foob"].map(|s| base64(s.as_bytes())),
            ["", "Zg==", "Zm8=", "Zm9v", "Zm9vYg=="]
        );
    }

    /// The examples of RFC 2617 and RFC 7616.
    #[test]
    fn a_digest_answers_its_challenge() {
        let line = |alg: Option<&str>, qop: &str, nonce: &str, opaque: &str, realm: &str, cnonce: &str, pw: &str| {
            let mut c = Challenge::from(
                [
                    ("scheme", "digest"),
                    ("realm", realm),
                    ("nonce", nonce),
                    ("qop", qop),
                    ("opaque", opaque),
                ]
                .map(|(k, v)| (k.to_owned(), v.to_owned())),
            );
            if let Some(a) = alg {
                c.insert("algorithm".into(), a.into());
            }
            digest_line(&c, "Mufasa", pw, "GET", "/dir/index.html", 1, cnonce)
        };
        let old = line(
            None,
            "auth,auth-int",
            "dcd98b7102dd2f0e8b11d0f600bfb0c093",
            "5ccc069c403ebaf9f0171e9517f40e41",
            "testrealm@host.com",
            "0a4f113b",
            "Circle Of Life",
        );
        assert!(old.contains("response=\"6629fae49393a05397450978507c4ef1\""), "{old}");
        assert!(
            old.ends_with(", opaque=\"5ccc069c403ebaf9f0171e9517f40e41\", qop=auth, nc=00000001, cnonce=\"0a4f113b\"")
        );
        let new = line(
            Some("SHA-256"),
            "auth, auth-int",
            "7ypf/xlj9XXwfDPEoM4URrv/xwf94BcCAzFZH4GiTo0v",
            "FQhe/qaU925kfnzjCev0ciny7QMkPqMAFRtzCUYo5tdS",
            "http-auth@example.org",
            "f2/wE4q74E6zIJEtWaHKaf5wv/H5QzzpXusqGemxURZJ",
            "Circle of Life",
        );
        assert!(
            new.contains("response=\"753927fa0e85d155564e2e272a28d1802ca10daf4496794697cf8db5856cb6c1\""),
            "{new}"
        );
    }
}
