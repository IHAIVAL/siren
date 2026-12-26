//! The moving covers' files: Spotify's Canvas clips and Apple's album covers, each from its own hosts only, without
//! following a redirect; which songs have a Canvas ([CanvasRecord]); and the preview feed's 30 seconds ([preview]).

use crate::apple::video_allowed;
use siren_net::{Http, NetError, Request};
use siren_store::swap_in;
use siren_text::json::{self, Object};
use siren_text::web::Uri;
use std::collections::BTreeMap;
use std::fs;
use std::path::{Path, PathBuf};

/// The Canvas clips' only host.
const CANVAS: &[&str] = &["canvaz.scdn.co"];
/// The only host of the 30 seconds Spotify's embed page plays to everyone.
const PREVIEW: &[&str] = &["p.scdn.co"];
/// Half a minute at the best rate Spotify has for them, and room.
const PREVIEW_MOST: usize = 2 * 1024 * 1024;
/// How long "this song has none" holds.
const NONE_MS: i64 = 7 * 24 * 3600 * 1000;

/// An address a Canvas clip may be taken from.
pub fn canvas_allowed(url: &str) -> bool {
    Uri::parse(url).is_some_and(|u| {
        u.scheme.is_some_and(|s| s.eq_ignore_ascii_case("https"))
            && u.host_lowercase().is_some_and(|h| CANVAS.contains(&&*h))
            && (u.port == -1 || u.port == 443)
    })
}

#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Fetched {
    Ok,
    TooBig,
    Failed,
}

/// The clip at [url] into [to], when it is at most [most] bytes.
pub fn fetch(net: &dyn Http, url: &str, to: &Path, most: usize) -> Fetched {
    let hosts: &[&str] = if canvas_allowed(url) {
        CANVAS
    } else if video_allowed(url) {
        &[".apple.com"]
    } else {
        return Fetched::Failed;
    };
    let r = Request {
        read_ms: 20_000,
        most,
        ..Request::api("GET", url).only(hosts)
    };
    match net.send(&r) {
        Ok(a) if a.code == 200 && !a.body.is_empty() && fs::write(to, &a.body).is_ok() => Fetched::Ok,
        Err(NetError::TooLong) => Fetched::TooBig,
        _ => Fetched::Failed,
    }
}

/// An address the preview feed may take its 30 seconds from: that one folder of that one host, and nothing else.
pub fn preview_allowed(url: &str) -> bool {
    Uri::parse(url).is_some_and(|u| {
        let one = |p: &str| {
            p.strip_prefix("/mp3-preview/")
                .is_some_and(|f| !f.is_empty() && f.bytes().all(|b| b.is_ascii_alphanumeric()))
        };
        u.scheme.is_some_and(|s| s.eq_ignore_ascii_case("https"))
            && u.host_lowercase().is_some_and(|h| PREVIEW.contains(&&*h))
            && (u.port == -1 || u.port == 443)
            && u.user_info.is_none()
            && u.raw_path.is_some_and(one)
    })
}

/// The 30 seconds at [url], held in memory and written nowhere. The request says nothing of who asks: no header is put
/// to it (no account, token or cookie), and an address that leads elsewhere is not followed.
pub fn preview(net: &dyn Http, url: &str) -> Result<Vec<u8>, String> {
    if !preview_allowed(url) {
        return Err("not a preview's address".into());
    }
    let r = Request {
        most: PREVIEW_MOST,
        ..Request::api("GET", url).only(PREVIEW)
    };
    match net.send(&r) {
        Ok(a) if a.code == 200 && !a.body.is_empty() => Ok(a.body),
        Ok(a) => Err(format!("the preview answered {}", a.code)),
        Err(e) => Err(format!("the preview: {e:?}")),
    }
}

/// One song's Canvas, or that it has none.
#[derive(Clone, Debug, PartialEq)]
pub struct Canvas {
    pub has: bool,
    pub w: i32,
    pub h: i32,
    pub at: i64,
    /// The rows of black baked in above and below, at the file's size: −1 not judged yet, 0 none.
    pub above: i32,
    pub below: i32,
    /// What the judge said.
    pub note: Option<String>,
    /// The version of the judge's rules.
    pub rules: i32,
    /// How often its pictures could not be read (no verdict).
    pub tries: i32,
}

pub struct CanvasRecord {
    path: PathBuf,
    /// The judge's rules in force: a verdict under older ones counts as none.
    rules: i32,
    songs: BTreeMap<String, Canvas>,
}

impl CanvasRecord {
    pub fn open(path: PathBuf, rules: i32) -> CanvasRecord {
        let text = fs::read(&path).map(|b| String::from_utf8_lossy(&b).into_owned());
        let o = text.ok().and_then(|t| json::object(&t).ok());
        let mut songs = BTreeMap::new();
        for (k, e) in o.iter().flat_map(|o| o.entries()) {
            if !e.is_object() {
                break;
            }
            let c = Canvas {
                has: e.bool("c", false),
                w: e.int("w", 0),
                h: e.int("h", 0),
                at: e.long("t", 0),
                above: e.int("bt", -1),
                below: e.int("bb", -1),
                note: Some(e.text("bn")).filter(|n| !n.is_empty()),
                rules: e.int("bv", 1),
                tries: e.int("bx", 0),
            };
            songs.insert(k.clone(), c);
        }
        CanvasRecord { path, rules, songs }
    }

    fn judged(&self, c: &Canvas) -> bool {
        c.above >= 0 && c.below >= 0 && c.rules >= self.rules
    }

    fn save(&self) {
        let mut o = Object::new();
        for (k, c) in &self.songs {
            let mut e = Object::new().put("c", c.has).put("t", c.at);
            if c.has {
                e = e.put("w", c.w).put("h", c.h);
                if self.judged(c) {
                    e = e.put("bt", c.above).put("bb", c.below).put("bv", c.rules);
                    e = e.put_some("bn", c.note.as_deref());
                } else if c.tries > 0 {
                    e = e.put("bx", c.tries).put_some("bn", c.note.as_deref());
                }
            }
            o = o.put(k, e);
        }
        let _ = swap_in(&self.path, &json::Value::from(o).written(), false);
    }

    pub fn get(&self, song: &str) -> Option<&Canvas> {
        self.songs.get(song)
    }

    pub fn songs(&self) -> &BTreeMap<String, Canvas> {
        &self.songs
    }

    pub fn put(&mut self, song: String, c: Canvas) {
        self.songs.insert(song, c);
        self.save();
    }

    pub fn put_none(&mut self, song: String, now: i64) {
        let none = Canvas {
            has: false,
            w: 0,
            h: 0,
            at: now,
            above: -1,
            below: -1,
            note: None,
            rules: self.rules,
            tries: 0,
        };
        self.put(song, none);
    }

    /// Whether the song has a clip; None: not known, or found to have none too long ago.
    pub fn said(&self, song: &str, now: i64) -> Option<bool> {
        let c = self.get(song)?;
        (c.has || now - c.at < NONE_MS).then_some(c.has)
    }

    /// The songs without one are asked again.
    pub fn forget_none(&mut self) {
        self.songs.retain(|_, c| c.has);
        self.save();
    }

    /// Only [songs] stay written down.
    pub fn keep_only(&mut self, songs: &[String]) {
        self.songs.retain(|k, _| songs.contains(k));
        self.save();
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use siren_net::Answer;
    use siren_store::Scratch;

    /// Answers as the real network would: only within the hosts the request names.
    struct Hosts;
    impl Http for Hosts {
        fn send(&self, r: &Request<'_>) -> Result<Answer, NetError> {
            let host = Uri::parse(r.url).and_then(|u| u.host_lowercase()).unwrap_or_default();
            let fits = |h: &&str| host == *h || (h.starts_with('.') && host.ends_with(h));
            if !r.hosts.is_some_and(|h| h.iter().any(fits)) || r.follow {
                return Err(NetError::Refused("host".into()));
            }
            if r.most < 4 {
                return Err(NetError::TooLong);
            }
            Ok(Answer {
                code: 200,
                headers: Vec::new(),
                body: b"clip".to_vec(),
            })
        }
    }

    #[test]
    fn clips_come_from_spotifys_and_apples_hosts_and_no_other() {
        let dir = Scratch::new("clips");
        let to = dir.path("a.part");
        let get = |url: &str, most: usize| fetch(&Hosts, url, &to, most);
        assert_eq!(get("https://canvaz.scdn.co/a.mp4", 100), Fetched::Ok);
        assert_eq!(get("https://mvod.itunes.apple.com/a.mp4", 100), Fetched::Ok);
        assert_eq!(fs::read(&to).unwrap(), b"clip");
        assert_eq!(get("https://mvod.itunes.apple.com/a.mp4", 3), Fetched::TooBig);
        for no in [
            "https://evil.com/a.mp4",
            "http://canvaz.scdn.co/a.mp4",
            "https://canvaz.scdn.co:444/a.mp4",
            "https://amp-api.music.apple.com/a.mp4",
        ] {
            assert_eq!(get(no, 100), Fetched::Failed, "{no}");
        }
    }

    /// A preview's request, as it left.
    struct Seen(std::sync::Mutex<Vec<String>>, u16);
    impl Http for Seen {
        fn send(&self, r: &Request<'_>) -> Result<Answer, NetError> {
            let said = format!(
                "{} {:?} {:?} {} {}",
                r.method,
                r.headers,
                r.hosts,
                r.follow,
                r.body.is_some()
            );
            self.0.lock().unwrap().push(said);
            Ok(Answer {
                code: self.1,
                headers: Vec::new(),
                body: b"mp3".to_vec(),
            })
        }
    }

    #[test]
    fn a_preview_is_asked_of_its_one_folder_and_says_nothing_of_who_asks() {
        let net = Seen(Default::default(), 200);
        let good = "https://p.scdn.co/mp3-preview/0a1b2c3d4e5f";
        assert_eq!(preview(&net, good).unwrap(), b"mp3");
        assert_eq!(
            preview(&net, "https://p.scdn.co/mp3-preview/0a1b?cid=1").unwrap(),
            b"mp3"
        );
        assert_eq!(net.0.lock().unwrap()[0], "GET [] Some([\"p.scdn.co\"]) false false");
        let asked = net.0.lock().unwrap().len();
        for no in [
            "http://p.scdn.co/mp3-preview/0a1b",
            "https://p.scdn.co:444/mp3-preview/0a1b",
            "https://me@p.scdn.co/mp3-preview/0a1b",
            "https://p.scdn.co/audio/0a1b",
            "https://p.scdn.co/mp3-preview/",
            "https://p.scdn.co/mp3-preview/../audio/0a1b",
            "https://p.scdn.co/mp3-preview/%2e%2e",
            "https://audio-ak.spotifycdn.com/mp3-preview/0a1b",
            "https://p.scdn.co.evil.com/mp3-preview/0a1b",
        ] {
            assert!(preview(&net, no).is_err(), "{no}");
        }
        assert_eq!(net.0.lock().unwrap().len(), asked);
        assert!(preview(&Seen(Default::default(), 404), good).is_err());
    }
}
