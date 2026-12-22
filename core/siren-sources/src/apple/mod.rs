//! What Apple shows anyone about an album or an artist, with no sign-in: the iTunes search, music.apple.com's public pages
//! ([motion], [notes], [artist]) and, with the token its web player carries, the catalogue behind them ([catalog]). Each
//! asks its own few hosts and no other, over https, with a limit on what is taken.

pub mod artist;
pub mod catalog;
pub mod kept;
pub mod motion;
pub mod notes;

use siren_net::{Http, NetError, Request};
use siren_text::json::{self, Value};
use siren_text::regex::Regex;
use siren_text::web::https_host;
use siren_text::{is_letter_or_digit_unit, nfkc, re, trim, web};
use std::sync::LazyLock;

/// The hosts of the search and of the pages.
pub const PAGE_HOSTS: &[&str] = &["itunes.apple.com", "music.apple.com"];
/// The catalogue's: the token's only one.
pub const API_HOST: &str = "amp-api.music.apple.com";
pub const MAX_HTML: usize = 3 << 20;
pub const MAX_JSON: usize = 1 << 20;
const UA: &str =
    "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";

/// How deep a page's data is looked into.
const DEPTH: u32 = 40;

/// An answer: what was found, or why not, and whether that is a fault worth asking again after (not "there is none").
#[derive(Clone, Debug, PartialEq)]
pub enum Look<T> {
    Found(T),
    Not { why: String, retry: bool },
}

impl<T> Look<T> {
    fn not(why: impl Into<String>, retry: bool) -> Look<T> {
        Look::Not { why: why.into(), retry }
    }
}

/// One answer of a page's or a file's.
struct Got {
    code: u16,
    /// None: none, or over the limit.
    body: Option<Vec<u8>>,
    location: Option<String>,
    too_big: bool,
}

impl Got {
    fn moved(&self) -> bool {
        (300..400).contains(&self.code)
    }

    fn text(&self) -> Option<String> {
        self.body
            .as_ref()
            .filter(|_| self.code == 200)
            .map(|b| String::from_utf8_lossy(b).into_owned())
    }
}

fn send(net: &dyn Http, mut r: Request<'_>, most: usize) -> Option<Got> {
    r.most = most;
    match net.send(&r) {
        Ok(a) => Some(Got {
            code: a.code,
            location: a.header("location").map(String::from),
            body: (a.code == 200).then_some(a.body),
            too_big: false,
        }),
        Err(NetError::TooLong) => Some(Got {
            code: 200,
            body: None,
            location: None,
            too_big: true,
        }),
        Err(_) => None,
    }
}

/// Something of Apple's read without a token.
fn get(net: &dyn Http, url: &str, most: usize, hosts: &[&str]) -> Option<Got> {
    let r = Request::api("GET", url)
        .header("User-Agent", UA)
        .header("Accept-Language", "en")
        .only(hosts);
    send(net, r, most)
}

fn page(net: &dyn Http, url: &str) -> Option<Got> {
    page_allowed(url).then(|| get(net, url, MAX_HTML, PAGE_HOSTS))?
}

/// The iTunes search's answer, and its status when there was one.
fn search(net: &dyn Http, url: &str) -> (Option<Value>, Option<u16>) {
    let got = get(net, url, MAX_JSON, PAGE_HOSTS);
    let read = got.as_ref().and_then(Got::text).and_then(|t| json::object(&t).ok());
    (read, got.map(|g| g.code))
}

/// A page of music.apple.com's or of the iTunes search's.
pub fn page_allowed(url: &str) -> bool {
    https_host(url).is_some_and(|h| PAGE_HOSTS.contains(&&*h))
}

/// Apple's video hosts (a playlist and its pieces), such as mvod.itunes.apple.com.
pub fn video_allowed(url: &str) -> bool {
    https_host(url).is_some_and(|h| h.ends_with(".apple.com") && !PAGE_HOSTS.contains(&&*h) && h != API_HOST)
}

/// A name as it is compared: letters and digits of any script, in small letters.
pub fn norm(s: &str) -> String {
    nfkc(s)
        .to_lowercase()
        .chars()
        .filter(|c| is_letter_or_digit_unit(*c))
        .collect()
}

/// A country's store: "us" when it is no country's two letters.
pub fn store(country: &str) -> String {
    let c = country.to_lowercase();
    if c.len() == 2 && c.bytes().all(|b| b.is_ascii_lowercase()) {
        c
    } else {
        "us".into()
    }
}

/// Apple's `l` for the phone's language.
pub fn page_language(language: &str) -> &'static str {
    match &*language.to_lowercase() {
        "ko" => "ko",
        "ja" => "ja",
        _ => "en-US",
    }
}

/// An Apple id is digits only.
fn is_id(id: &str) -> bool {
    !id.is_empty() && id.chars().all(siren_text::is_digit_unit)
}

/// The data a page of music.apple.com's carries for its own scripts.
fn server_data(html: &str) -> Option<Value> {
    static DATA: LazyLock<Regex> =
        LazyLock::new(|| re(r#"(?s)<script[^>]*\bid="serialized-server-data"[^>]*>(.*?)</script>"#));
    let raw = trim(DATA.captures(html)?.get(1)?.as_str());
    let read = json::read(raw).ok()?;
    let array = matches!(read, Value::Array(_));
    (if raw.starts_with('[') { array } else { read.is_object() }).then_some(read)
}

/// The first of [v]'s objects, from the outside in and in their order, that [f] finds something in.
fn first_in<'a, T>(v: &'a Value, f: &dyn Fn(&'a Value) -> Option<T>) -> Option<T> {
    fn at<'a, T>(v: &'a Value, f: &dyn Fn(&'a Value) -> Option<T>, depth: u32) -> Option<T> {
        if depth > DEPTH {
            return None;
        }
        match v {
            Value::Object(o) => f(v).or_else(|| o.iter().find_map(|(_, x)| at(x, f, depth + 1))),
            Value::Array(a) => a.iter().find_map(|x| at(x, f, depth + 1)),
            _ => None,
        }
    }
    at(v, f, 0)
}

fn add_new<T: PartialEq>(list: &mut Vec<T>, one: T) {
    if !list.contains(&one) {
        list.push(one);
    }
}

/// `take` for a look's places: the parts of [all], each once.
fn once(all: impl IntoIterator<Item = String>) -> Vec<String> {
    let mut out = Vec::new();
    for a in all {
        add_new(&mut out, a);
    }
    out
}

/// Where [from] sends us, when it is still a page we may read.
fn moved_page(from: &str, got: &Got) -> Option<String> {
    web::resolve(from, got.location.as_deref()?).filter(|n| page_allowed(n))
}
