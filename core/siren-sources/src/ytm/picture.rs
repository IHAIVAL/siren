//! A YouTube video's picture (user card 12-23 17:29 KST "영상인 곡부터", docs/VIDEO_PLAN.md): the picture-only formats that
//! come in the same player answer as the sound, fetched under the sound's limits ([super::stream]): shown and never
//! saved, formats with DRM or without a plain address passed over, signed out, no cookie, no address in a log or a report.

use super::is_video_id;
use super::stream::{
    Answer, Audio, CLIENTS, Client, PROBE_BYTES, Probe, Streams, expires, fetch, is_media_url, ms, past,
};
use siren_text::json::Value;
use siren_text::number::long;
use std::collections::BTreeMap;
use std::time::Instant;

#[derive(Clone, Copy, Debug, PartialEq, Eq, PartialOrd, Ord)]
pub enum Codec {
    H264,
    Vp9,
    Av1,
}

impl Codec {
    fn of(mime: &str) -> Option<Codec> {
        let codecs = mime.split_once("codecs=\"")?.1;
        // (VP9's profile 2 and 3 and AV1's are for more than 8 bits a colour: HDR)
        match codecs.split(['.', '"']).next()? {
            "avc1" => Some(Codec::H264),
            "vp9" => Some(Codec::Vp9),
            "vp09" if codecs.starts_with("vp09.00") => Some(Codec::Vp9),
            "av01" => Some(Codec::Av1),
            _ => None,
        }
    }

    pub fn name(self) -> &'static str {
        match self {
            Codec::H264 => "H.264",
            Codec::Vp9 => "VP9",
            Codec::Av1 => "AV1",
        }
    }
}

/// One picture-only format of a video, as a player answer gave it.
#[derive(Clone, Debug, PartialEq)]
pub struct Picture {
    /// Where its bytes are and how they are fetched, as a song's.
    pub at: Audio,
    pub codec: Codec,
    pub width: i32,
    pub height: i32,
    pub fps: i32,
}

impl Picture {
    /// Its step on YouTube's ladder (1080 for "1080p"): the height of the 16:9 frame it fills, on its side for an upright one.
    pub fn step(&self) -> i32 {
        let (long, short) = (self.width.max(self.height), self.width.min(self.height));
        short.max((long * 9 + 8) / 16)
    }

    /// Bytes a second, 0 when the length is not known.
    pub fn rate(&self) -> i64 {
        match self.at.duration_ms {
            ms if ms > 0 => self.at.bytes.saturating_mul(1000) / ms,
            _ => 0,
        }
    }

    /// "720p H.264 1280x720 24fps, 746kbps, 20 MB, ANDROID_VR 1.65.10": no address.
    pub fn describe(&self) -> String {
        format!(
            "{}p {} {}x{} {}fps, {}kbps, {} MB, {}",
            self.step(),
            self.codec.name(),
            self.width,
            self.height,
            self.fps,
            self.at.kbps,
            self.at.bytes >> 20,
            self.at.client
        )
    }
}

/// The answer's picture-only formats that can be shown as they are, the largest first. Passed over: a format without a
/// plain address, with DRM, in HDR, or in a codec not known here.
pub fn pictures(player: &Value, video: &str, c: &Client, now: i64) -> Vec<Picture> {
    let Some(data) = player.child("streamingData") else {
        return Vec::new();
    };
    let expires_at_ms = expires(data, now);
    let details = player.child("videoDetails");
    let length = details.and_then(|d| long(&d.text("lengthSeconds"))).unwrap_or(0);
    let one = |f: &Value| {
        let (mime, url) = (f.text("mimeType"), f.text("url"));
        if !mime.starts_with("video/") || !is_media_url(&url) {
            return None;
        }
        if f.has("drmFamilies") || !f.text("drmFamily").is_empty() || is_hdr(f) {
            return None;
        }
        let (width, height) = (f.int("width", 0), f.int("height", 0));
        let bytes = long(&f.text("contentLength")).filter(|n| *n > 0 && width > 0 && height > 0)?;
        let rate = f.int("averageBitrate", f.int("bitrate", 0));
        Some(Picture {
            codec: Codec::of(&mime)?,
            width,
            height,
            fps: f.int("fps", 0),
            at: Audio {
                video_id: video.into(),
                url,
                itag: f.int("itag", 0),
                mime,
                kbps: rate.wrapping_add(500) / 1000,
                bytes,
                duration_ms: long(&f.text("approxDurationMs")).unwrap_or(length.wrapping_mul(1000)),
                client: c.label(),
                ua: c.ua.into(),
                expires_at_ms,
                ..Audio::default()
            },
        })
    };
    let formats = data.array("adaptiveFormats").unwrap_or_default();
    let mut out: Vec<Picture> = formats.iter().filter(|f| f.is_object()).filter_map(one).collect();
    out.sort_by_key(|p| (std::cmp::Reverse(p.step()), p.codec));
    out
}

fn is_hdr(f: &Value) -> bool {
    let curve = f.child("colorInfo").map(|c| c.text("transferCharacteristics"));
    curve.is_some_and(|c| c.contains("2084") || c.contains("ARIB")) || f.text("qualityLabel").contains("HDR")
}

/// "H.264 144p-1080p, VP9 144p-2160p".
fn offered(pictures: &[Picture]) -> String {
    let mut steps = BTreeMap::new();
    for p in pictures {
        let (low, high) = steps.entry(p.codec).or_insert((p.step(), p.step()));
        (*low, *high) = (p.step().min(*low), p.step().max(*high));
    }
    let one = |(c, (low, high)): (&Codec, &(i32, i32))| format!("{} {low}p-{high}p", c.name());
    steps.iter().map(one).collect::<Vec<_>>().join(", ")
}

/// The largest of [pictures] in [codec] up to the [step].
fn largest(pictures: &[Picture], codec: Codec, step: i32) -> Option<&Picture> {
    pictures.iter().find(|p| p.codec == codec && p.step() <= step)
}

/// "524288 bytes in 210 ms (2438 KB/s, 26 times what it needs)".
fn pace(bytes: usize, took: u128, p: &Picture) -> String {
    let a_second = bytes as u128 * 1000 / took.max(1);
    let times = match p.rate() {
        0 => String::new(),
        r => format!(", {} times what it needs", a_second / r as u128),
    };
    format!("{bytes} bytes in {took} ms ({} KB/s{times})", a_second / 1024)
}

impl Streams {
    /// docs/VIDEO_PLAN.md V0, the device probe: the picture formats every client offers for [video], and of each client's
    /// 720p H.264 (what most windows show) the first 64 KB, a range past the first megabyte and one three quarters in, as a
    /// skip asks for; then the other two sizes the player would take, from the first client whose bytes went on. Nothing is
    /// shown or kept, and the report names neither the video nor an address.
    pub fn probe_picture(&self, video: &str) -> Probe {
        let probe = |status, summary: String, detail: Vec<String>| Probe {
            status,
            summary,
            detail: detail.join("\n"),
        };
        if !is_video_id(video) {
            return probe("SKIP", "not a video id".into(), Vec::new());
        }
        let visitor = self.visitor(false);
        let answers: Vec<Answer> = CLIENTS.iter().map(|c| self.ask(video, c, visitor.as_deref())).collect();
        let mut lines = Vec::new();
        for a in &answers {
            lines.push(match &*offered(&a.pictures) {
                "" => format!("{}: {}, no picture formats", a.client, a.said()),
                o => format!("{}: {}, {o}", a.client, a.said()),
            });
        }
        let first = |a: &Answer| {
            largest(&a.pictures, Codec::H264, 720)
                .cloned()
                .map(|p| (p, a.pictures.clone()))
        };
        let tried: Vec<_> = answers.iter().filter_map(first).collect();
        if tried.is_empty() {
            return probe("FAIL", "no client gave a picture that can be shown".into(), lines);
        }
        let mut good = None;
        let mut began = false;
        for (p, all) in &tried {
            let (line, came) = self.look(p, true);
            began |= came.is_some();
            lines.push(line);
            if good.is_none()
                && let Some(Some(past)) = came
            {
                good = Some((p, past));
                for other in [largest(all, Codec::H264, 480), largest(all, Codec::Vp9, 1080)] {
                    if let Some(o) = other.filter(|o| *o != p) {
                        lines.push(self.look(o, false).0);
                    }
                }
            }
        }
        match good {
            Some((p, past)) => probe("PASS", format!("{}; past 1 MB: {past}", p.describe()), lines),
            None if began => probe("WARN", "only the first megabyte of the picture comes".into(), lines),
            None => probe("FAIL", "the picture's bytes were refused".into(), lines),
        }
    }

    /// What came of [p]'s bytes, as a line, and how fast those past the first megabyte did (None within: they were
    /// refused). None: not even the first ones came.
    fn look(&self, p: &Picture, whole: bool) -> (String, Option<Option<String>>) {
        let get = |from: i64, to: i64| {
            let t = Instant::now();
            match fetch(&*self.net, &p.at, from, to) {
                Ok(b) if b.len() as i64 == to - from + 1 => Ok(pace(b.len(), ms(t), p)),
                Ok(b) => Err(format!("short ({} of {} bytes)", b.len(), to - from + 1)),
                Err(f) => Err(format!("{f} after {} ms", ms(t))),
            }
        };
        let mut line = p.describe();
        let mut say = |what: &str, r: &Result<String, String>| {
            line += &match r {
                Ok(s) | Err(s) => format!("; {what}: {s}"),
            };
        };
        if whole {
            let first = get(0, p.at.bytes.min(PROBE_BYTES) - 1);
            say("first range", &first);
            if first.is_err() {
                return (line, None);
            }
        }
        let (from, to) = past(&p.at);
        let next = get(from, to);
        say("past 1 MB", &next);
        if whole && next.is_ok() && from > 0 {
            let far = p.at.bytes / 4 * 3;
            say("three quarters in", &get(far, p.at.bytes.min(far + PROBE_BYTES) - 1));
        }
        (line, Some(next.ok()))
    }
}
