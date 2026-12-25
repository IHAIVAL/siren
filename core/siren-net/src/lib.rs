//! The core's way to the network (docs/RUST_PC_PLAN.md RC5). Android's `network_security_config` does not reach the
//! sockets opened here, so its rules are made again in this crate, for every request:
//!
//! - https only, also after a redirect. There is no way to ask for anything else.
//! - a request that carries a key, a token or a cookie names the hosts it may go to ([`Request::hosts`]). The check is made
//!   on the address the client itself connects to, not on another reading of the same text.
//! - redirects are followed only where the caller says so ([`Request::follow`]), and a cookie or an `Authorization` does
//!   not go along to another host.
//! - on Android the certificates are judged by the phone ([`Trust`]), as for any other connection of the app.
//!
//! A request blocks the thread that makes it, as the Kotlin it replaces did.

pub mod server;
mod trust;
mod wire;

pub use trust::{Trust, Untrusted};
pub use wire::{open, send};

use std::fmt;
use std::sync::atomic::AtomicBool;

/// One request. [`Request::get`] and [`Request::api`] start from the times and rules of the two kinds the app makes.
#[derive(Clone, Debug)]
pub struct Request<'a> {
    pub method: &'a str,
    pub url: &'a str,
    pub headers: Vec<(&'a str, &'a str)>,
    pub body: Option<Vec<u8>>,
    /// The hosts it may go to, each exactly or, with a dot in front, with everything under it; none: any.
    pub hosts: Option<&'a [&'a str]>,
    /// Redirects are followed, within https.
    pub follow: bool,
    pub connect_ms: u64,
    /// How long the answer may keep silent: before its first byte and between any two pieces.
    pub read_ms: u64,
    /// A longer answer is not taken ([`NetError::TooLong`]).
    pub most: usize,
    /// The kind of address it leaves from; none: whichever connects first. Where that kind does not connect, the other is
    /// taken after all.
    pub over: Option<Family>,
    /// Raised by another thread, it ends the request within [`wire::LOOK`]: its connection is closed.
    pub stop: Option<&'a AtomicBool>,
}

/// The two kinds of internet address. A phone often has both, and which one a new connection takes changes from one to the
/// next.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub enum Family {
    V4,
    V6,
}

/// More than any answer the core reads whole.
pub const MOST_BYTES: usize = 64 << 20;

impl<'a> Request<'a> {
    /// A page: redirects followed.
    pub fn get(url: &'a str, connect_ms: u64, read_ms: u64) -> Request<'a> {
        Request {
            method: "GET",
            url,
            headers: Vec::new(),
            body: None,
            hosts: None,
            follow: true,
            connect_ms,
            read_ms,
            most: MOST_BYTES,
            over: None,
            stop: None,
        }
    }

    /// An API's: no redirects (an answer never moves us to another host).
    pub fn api(method: &'a str, url: &'a str) -> Request<'a> {
        Request {
            method,
            follow: false,
            ..Request::get(url, 8000, 15_000)
        }
    }

    pub fn header(mut self, name: &'a str, value: &'a str) -> Request<'a> {
        self.headers.push((name, value));
        self
    }

    pub fn only(mut self, hosts: &'a [&'a str]) -> Request<'a> {
        self.hosts = Some(hosts);
        self
    }
}

#[derive(Clone, Debug, PartialEq)]
pub struct Answer {
    pub code: u16,
    /// Names in small letters.
    pub headers: Vec<(String, String)>,
    pub body: Vec<u8>,
}

impl Answer {
    pub fn header(&self, name: &str) -> Option<&str> {
        self.headers
            .iter()
            .find(|h| h.0.eq_ignore_ascii_case(name))
            .map(|h| &*h.1)
    }

    pub fn text(&self) -> String {
        String::from_utf8_lossy(&self.body).into_owned()
    }
}

/// Why there is no answer. None of them holds the address: it may carry a key.
#[derive(Clone, Debug, PartialEq)]
pub enum NetError {
    /// Not sent: not https, a host that is not allowed, or an address or a header that is none.
    Refused(String),
    /// Nobody answered in time.
    Timeout,
    /// The answer is longer than [`Request::most`].
    TooLong,
    /// No connection, or it broke.
    Failed(String),
}

impl fmt::Display for NetError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            NetError::Refused(why) => write!(f, "refused: {why}"),
            NetError::Timeout => f.write_str("timeout"),
            NetError::TooLong => f.write_str("the answer is too long"),
            NetError::Failed(why) => f.write_str(why),
        }
    }
}

impl std::error::Error for NetError {}

/// The seam: the app asks the network ([`Net`]), tests answer by themselves.
pub trait Http: Send + Sync {
    fn send(&self, request: &Request<'_>) -> Result<Answer, NetError>;
}

/// The real network.
pub struct Net;

impl Http for Net {
    fn send(&self, request: &Request<'_>) -> Result<Answer, NetError> {
        send(request)
    }
}
