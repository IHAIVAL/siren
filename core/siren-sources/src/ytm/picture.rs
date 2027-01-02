//! A YouTube video's picture (user card 12-23 17:29 KST "영상인 곡부터", docs/VIDEO_PLAN.md): the picture-only formats that
//! come in the same player answer as the sound, fetched under the sound's limits ([super::stream]): shown and never
//! saved, formats with DRM or without a plain address passed over, no cookie, no address in a log or a report. Who is signed
//! in gets it as the sound comes: the app's player asks first ([super::stream::Host::film]), then the signed-out clients.

use super::is_video_id;
use super::range::{Fault, Range, Runner, Slot};
use super::stream::{
    AUTH_BOUNDARY, Answer, Audio, CHUNK, CLIENTS, Client, Denied, Head, ITX, LOGIN, PROBE_BYTES, Probe, REFUSED_MS,
    Streams, expires, fetch, fetch_until, hold, is_media_url, ms, past,
};
use siren_text::json::Value;
use siren_text::number::long;
use std::cmp::Reverse;
use std::collections::{BTreeMap, HashMap};
use std::sync::Arc;
use std::sync::atomic::{AtomicBool, Ordering};
use std::thread;
use std::time::{Duration, Instant};

/// The largest step taken in VP9.
const VP9_MOST: i32 = 1080;
/// What is held ahead of the picture shown: this long, in 512 KB ranges no fewer and no more than these (6 MB).
const AHEAD_S: i64 = 10;
const AHEAD: (i64, i64) = (2, 12);
/// YouTube gives some clients about the first minute of a stream and refuses the rest (self tests 12-29 to 01-02). Of a song's
/// sound that is a megabyte ([AUTH_BOUNDARY]), of a 720p picture about seven: a picture is looked at this far in.
const LIMIT_MS: i64 = 75_000;
/// Where the self test looks for a picture's end besides.
const LATER_MS: i64 = 90_000;
/// The videos whose pictures are remembered.
const KNOWN: usize = 4;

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
        let fps = match self.fps {
            0 => String::new(),
            n => format!(" {n}fps"),
        };
        format!(
            "{}p {} {}x{}{fps}, {}kbps, {} MB, {}",
            self.step(),
            self.codec.name(),
            self.width,
            self.height,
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
    out.sort_by_key(|p| (Reverse(p.step()), p.codec));
    out
}

fn is_hdr(f: &Value) -> bool {
    let curve = f.child("colorInfo").map(|c| c.text("transferCharacteristics"));
    curve.is_some_and(|c| c.contains("2084") || c.contains("ARIB")) || f.text("qualityLabel").contains("HDR")
}

/// What a picture is shown in.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct FilmWant {
    /// The box it is drawn in (px).
    pub width: i32,
    pub height: i32,
    /// No step above this (mobile data; a phone that fell behind).
    pub most: i32,
    /// The phone decodes VP9 in hardware.
    pub vp9: bool,
    /// No step above this in H.264: every phone decodes it with ease, but it is large above 720p. A PC, which has nothing else,
    /// takes 1080.
    pub h264: i32,
    /// Where the song is.
    pub at_ms: i64,
}

/// The picture to fetch for [w]: the smallest that is not drawn larger than it is, else the largest; H.264 up to its own
/// limit, VP9 above and where there is no H.264.
pub fn choose<'a>(all: &'a [Picture], w: &FilmWant) -> Option<&'a Picture> {
    let taken = |p: &&Picture| {
        let most = match p.codec {
            Codec::H264 => w.h264,
            Codec::Vp9 if w.vp9 => VP9_MOST,
            _ => return false,
        };
        p.step() <= most.min(w.most)
    };
    let sharp = |p: &&Picture| p.width >= w.width || p.height >= w.height;
    let taken = || all.iter().filter(taken);
    taken()
        .filter(sharp)
        .min_by_key(|p| (p.step(), p.codec, p.at.bytes))
        .or_else(|| taken().min_by_key(|p| (Reverse(p.step()), p.codec, p.at.bytes)))
}

/// The steps of YouTube's ladder a picture is asked for in.
const STEPS: [i32; 6] = [144, 240, 360, 480, 720, 1080];

/// The height to ask the app's player for, which gives one picture and no choice: the step [choose] would come to where a
/// video has them all. None: none is small enough.
pub fn tallest(w: &FilmWant) -> Option<i32> {
    let most = if w.vp9 { VP9_MOST.max(w.h264) } else { w.h264 }.min(w.most);
    let fills = |s: &i32| (s * 16 + 8) / 9 >= w.width || *s >= w.height;
    let taken = || STEPS.into_iter().filter(|s| *s <= most);
    taken().find(fills).or_else(|| taken().next_back())
}

/// A picture the app's player gave, and what it was asked for.
struct Mine {
    height: i32,
    vp9: bool,
    picture: Picture,
}

/// The pictures the last answers offered, by video, and the clients whose picture was refused: until when. A refusal of a
/// picture tells the song's sound nothing ([Streams::note_break] keeps its own).
#[derive(Default)]
pub(super) struct Shown {
    known: Vec<(String, Vec<Picture>)>,
    mine: Vec<Mine>,
    refused: HashMap<(String, String), i64>,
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

/// The range of [a] with what it shows at [at_ms]; the first one when its length is not known.
fn range_at(a: &Audio, at_ms: i64) -> i64 {
    match a.duration_ms {
        all if all > 0 => (a.bytes as i128 * at_ms.max(0) as i128 / all as i128) as i64 / CHUNK,
        _ => 0,
    }
}

/// What came of a picture's bytes for the self test.
struct Looked {
    line: String,
    began: bool,
    /// How fast those past the first megabyte came; None: they were refused.
    past: Option<String>,
    /// Every range asked for came.
    whole: bool,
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
    pub(super) fn note_pictures(&self, video: &str, pictures: Vec<Picture>) {
        if pictures.is_empty() {
            return;
        }
        let known = &mut hold(&self.shown).known;
        known.retain(|(v, _)| v != video);
        known.push((video.into(), pictures));
        if known.len() > KNOWN {
            known.remove(0);
        }
    }

    /// The picture for [w] of those an earlier answer offered, while its address is good.
    fn known_picture(&self, video: &str, w: &FilmWant) -> Option<Picture> {
        let known = {
            let shown = hold(&self.shown);
            shown.known.iter().find(|(v, _)| v == video)?.1.clone()
        };
        choose(&known, w)
            .filter(|p| self.is_good(&p.at) && !self.picture_refused(video, &p.at.client))
            .cloned()
    }

    fn picture_refused(&self, video: &str, client: &str) -> bool {
        let now = self.now();
        let refused = &mut hold(&self.shown).refused;
        refused.retain(|_, until| *until > now);
        refused.contains_key(&(video.to_string(), client.to_string()))
    }

    fn refuse_picture(&self, a: &Audio) {
        let until = self.now() + REFUSED_MS;
        let key = (a.video_id.clone(), a.client.clone());
        hold(&self.shown).refused.insert(key, until);
    }

    /// The signed-in account's picture of [video] as the app's player gives it, and whether a token could still help. An
    /// error: why none; None: nobody is signed in. What is said of it here tells the account's sound nothing.
    fn account_picture(
        &self,
        video: &str,
        height: i32,
        vp9: bool,
        refused: &[String],
    ) -> Option<Result<(Picture, bool), String>> {
        let said = self.host.film(video, height, vp9, refused)?;
        let Some((at, width, height)) = said.film else {
            return Some(Err(said.line.unwrap_or_else(|| "nothing".into())));
        };
        let Some(codec) = Codec::of(&at.mime).filter(|_| is_media_url(&at.url) && at.bytes > 0) else {
            return Some(Err("not a picture that can be shown".into()));
        };
        let at = Audio {
            video_id: video.into(),
            asked_at_ms: self.now(),
            ..at
        };
        let fps = 0;
        let p = Picture {
            at,
            codec,
            width,
            height,
            fps,
        };
        Some(Ok((p, said.tokenless)))
    }

    /// The profiles of the app's player refused for [video]'s picture.
    fn refused_profiles(&self, video: &str) -> Vec<String> {
        let shown = hold(&self.shown);
        let of_it = shown.refused.keys().filter(|(v, _)| v == video);
        of_it.filter_map(|(_, c)| profile(c)).collect()
    }

    fn note_mine(&self, height: i32, vp9: bool, picture: Picture) {
        let mine = &mut hold(&self.shown).mine;
        mine.retain(|m| m.picture.at.video_id != picture.at.video_id);
        mine.push(Mine { height, vp9, picture });
        if mine.len() > KNOWN {
            mine.remove(0);
        }
    }

    /// The account's own picture for [w], begun. As its sound is ([Streams::ask_premium]), one refused for want of a token is
    /// asked for once more, for one with a token. None: nobody is signed in, or none came ([why] says it).
    fn begin_account(
        self: &Arc<Streams>,
        video: &str,
        w: &FilmWant,
        ahead: &Runner,
        stop: &Arc<AtomicBool>,
        why: &mut Vec<String>,
    ) -> Option<(Picture, Range)> {
        let height = tallest(w)?;
        let kept = {
            let shown = hold(&self.shown);
            let asked = |m: &&Mine| m.picture.at.video_id == video && m.height == height && m.vp9 == w.vp9;
            shown.mine.iter().find(asked).map(|m| m.picture.clone())
        };
        if let Some(p) = kept.filter(|p| self.is_good(&p.at) && !self.picture_refused(video, &p.at.client)) {
            match self.begin(&p, w, ahead, stop) {
                Ok(range) => return Some((p, range)),
                Err(d) => why.push(d.why),
            }
        }
        for _ in 0..2 {
            wait(stop, || true).ok()?;
            let (p, tokenless) = match self.account_picture(video, height, w.vp9, &self.refused_profiles(video))? {
                Ok(given) => given,
                Err(e) => {
                    why.push(format!("{}: {e}", ITX.trim_end()));
                    return None;
                }
            };
            // (a wide or an upright one may be of another step than its height says)
            if choose(std::slice::from_ref(&p), w).is_none() {
                why.push(format!(
                    "{}: {}p {}, not shown here",
                    p.at.client,
                    p.step(),
                    p.codec.name()
                ));
                return None;
            }
            match self.begin(&p, w, ahead, stop) {
                Ok(range) => {
                    self.note_mine(height, w.vp9, p.clone());
                    return Some((p, range));
                }
                Err(d) => {
                    why.push(d.why);
                    if !(d.forbidden && tokenless) {
                        return None;
                    }
                }
            }
        }
        None
    }

    /// [video]'s picture for [w], to be read beside its song (V1): the signed-in account's own, else from the answer its
    /// sound came with when a signed-out client gave that, else asked for as such a client. The sound goes first
    /// ([super::range::SoundFirst]), and [stop], raised, ends all of it at once. An error says what each client answered;
    /// no address in it.
    pub fn film(
        self: &Arc<Streams>,
        video: &str,
        w: &FilmWant,
        ahead: &Runner,
        stop: &Arc<AtomicBool>,
    ) -> Result<(Picture, Range), String> {
        let mut why = Vec::new();
        match self.find(video, w, ahead, stop, &mut why)? {
            Some((p, range)) => Ok((p, range.after(why.join("; ")))),
            None => Err(why.join("; ")),
        }
    }

    /// The same; [why]: what each that was not taken answered.
    fn find(
        self: &Arc<Streams>,
        video: &str,
        w: &FilmWant,
        ahead: &Runner,
        stop: &Arc<AtomicBool>,
        why: &mut Vec<String>,
    ) -> Result<Option<(Picture, Range)>, String> {
        if !is_video_id(video) {
            return Err("not a video id".into());
        }
        // (the song's own address is being asked for: its answer may bring the picture)
        wait(stop, || self.known(video).is_some() || self.sound.quiet())?;
        if let Some(begun) = self.begin_account(video, w, ahead, stop, why) {
            return Ok(Some(begun));
        }
        wait(stop, || true)?;
        if let Some(p) = self.known_picture(video, w) {
            match self.begin(&p, w, ahead, stop) {
                Ok(range) => return Ok(Some((p, range))),
                Err(d) => why.push(d.why),
            }
        }
        let mut visitor = self.visitor(false);
        let mut renewed = false;
        for c in self.order() {
            wait(stop, || true)?;
            let label = c.label();
            if self.picture_refused(video, &label) {
                why.push(format!("{label}: passed over"));
                continue;
            }
            let mut answer = self.ask(video, c, visitor.as_deref());
            if answer.status == LOGIN && !renewed {
                renewed = true;
                if let Some(new) = self.visitor(true).filter(|n| Some(n) != visitor.as_ref()) {
                    answer = self.ask(video, c, Some(&new));
                    visitor = Some(new);
                }
            }
            let chosen = choose(&answer.pictures, w).cloned();
            let said = answer.said();
            self.note_pictures(video, answer.pictures);
            let Some(p) = chosen else {
                why.push(format!("{label}: {said}, no picture to show"));
                continue;
            };
            match self.begin(&p, w, ahead, stop) {
                Ok(range) => return Ok(Some((p, range))),
                Err(d) => why.push(d.why),
            }
        }
        Ok(None)
    }

    /// [p] open for reading, its first range and the one the song is at on their way. One past the first minute
    /// ([LIMIT_MS]), the song's own where that is further on, is waited for: it tells whether the client's address goes on
    /// there, before anything shows.
    fn begin(
        self: &Arc<Streams>,
        p: &Picture,
        w: &FilmWant,
        ahead: &Runner,
        stop: &Arc<AtomicBool>,
    ) -> Result<Range, Denied> {
        let over = |why| Denied { why, forbidden: false };
        wait(stop, || self.sound.quiet()).map_err(over)?;
        let a = &p.at;
        let here = range_at(a, w.at_ms);
        let there = here.max(range_at(a, LIMIT_MS)).max(AUTH_BOUNDARY / CHUNK);
        let there = there.min((a.bytes - 1) / CHUNK);
        let get = {
            let (net, a, stop) = (self.net.clone(), a.clone(), stop.clone());
            move |i: i64| {
                let from = i * CHUNK;
                fetch_until(&*net, &a, from, a.bytes.min(from + CHUNK) - 1, Some(&stop))
            }
        };
        let first = Arc::new(Slot::default());
        let mut head: Head = vec![(0, first.clone())];
        let of_first = get.clone();
        ahead(Box::new(move || first.fill(of_first(0))));
        if here > 0 && here < there {
            let (song, of_song) = (Arc::new(Slot::default()), get.clone());
            head.push((here * CHUNK, song.clone()));
            ahead(Box::new(move || song.fill(of_song(here))));
        }
        if there > 0 {
            match get(there) {
                Ok(b) => {
                    let came = Slot::default();
                    came.fill(Ok(b));
                    head.push((there * CHUNK, Arc::new(came)));
                }
                // (nothing learnt: asked for again as it is read)
                Err(Fault::Network(_)) => wait(stop, || true).map_err(over)?,
                Err(f) => {
                    self.refuse_picture(a);
                    return Err(Denied {
                        why: format!("{}: {f} at {} KB", a.client, there * CHUNK / 1024),
                        forbidden: f == Fault::Refused(403),
                    });
                }
            }
        }
        let (net, still, again, told) = (self.net.clone(), stop.clone(), self.clone(), self.clone());
        let was = a.clone();
        let ranges = (p.rate() * AHEAD_S / CHUNK).clamp(AHEAD.0, AHEAD.1) as usize;
        Ok(Range::new(
            a.clone(),
            Box::new(move |a, from, to| fetch_until(&*net, a, from, to, Some(&still))),
            Box::new(move || again.picture_again(&was)),
            ahead.clone(),
            self.clock(),
        )
        .until(stop.clone())
        .beside(self.sound.clone(), ranges, ranges + 4)
        .telling(Box::new(move |a, _, f, _| {
            if f.is_refusal() {
                told.refuse_picture(a);
            }
        }))
        .with_head(head))
    }

    /// A new address for the picture at [was], from the same client; the account's own from the app's player again.
    fn picture_again(&self, was: &Audio) -> Option<Audio> {
        if was.client.starts_with(ITX) {
            let (height, vp9) = {
                let shown = hold(&self.shown);
                let mut mine = shown.mine.iter();
                let m = mine.find(|m| m.picture.at.video_id == was.video_id && m.picture.at.itag == was.itag)?;
                (m.height, m.vp9)
            };
            let (p, _) = self
                .account_picture(&was.video_id, height, vp9, &self.refused_profiles(&was.video_id))?
                .ok()?;
            let same = (p.at.itag == was.itag).then(|| p.at.clone());
            if same.is_some() {
                self.note_mine(height, vp9, p);
            }
            return same;
        }
        let c = CLIENTS.iter().find(|c| c.label() == was.client)?;
        let answer = self.ask(&was.video_id, c, self.visitor(false).as_deref());
        let same = answer.pictures.iter().find(|p| p.at.itag == was.itag);
        let same = same.map(|p| p.at.clone());
        self.note_pictures(&was.video_id, answer.pictures);
        same
    }

    /// docs/VIDEO_PLAN.md V0, the device probe: the picture formats every client offers for [video], and of each client's
    /// 720p H.264 (what most windows show) the first 64 KB, a range past the first megabyte, one 90 seconds in and one three
    /// quarters in, as a skip asks for; then the other two sizes the player would take, from the first client whose bytes went on. Nothing is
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
            let looked = self.look(p, true);
            began |= looked.began;
            lines.push(looked.line);
            if good.is_none()
                && let Some(past) = looked.past
            {
                good = Some((p, past));
                for other in [largest(all, Codec::H264, 480), largest(all, Codec::Vp9, 1080)] {
                    if let Some(o) = other.filter(|o| *o != p) {
                        lines.push(self.look(o, false).line);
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

    /// The same for the picture the signed-in account's own request gives: what it is, and whether its bytes come at each of
    /// those places. One that stops without a token is asked for once more, for one with a token. Nothing is shown or kept.
    pub fn probe_account_picture(&self, video: &str, vp9: bool) -> Probe {
        let probe = |status, summary: String, lines: Vec<String>| Probe {
            status,
            summary,
            detail: lines.join("\n"),
        };
        if !is_video_id(video) {
            return probe("SKIP", "not a video id".into(), Vec::new());
        }
        let mut lines = Vec::new();
        let mut aside = Vec::new();
        for _ in 0..2 {
            let (p, tokenless) = match self.account_picture(video, 720, vp9, &aside) {
                None if lines.is_empty() => return probe("SKIP", "nobody is signed in".into(), lines),
                None => break,
                Some(Err(e)) => {
                    lines.push(format!("{}: {e}", ITX.trim_end()));
                    break;
                }
                Some(Ok(given)) => given,
            };
            let looked = self.look(&p, true);
            lines.push(looked.line);
            if looked.whole {
                return probe("PASS", format!("{}; every range came", p.describe()), lines);
            }
            match profile(&p.at.client).filter(|_| tokenless) {
                Some(p) => aside.push(p),
                None => break,
            }
        }
        probe("WARN", "the account's own picture does not come whole".into(), lines)
    }

    /// What came of [p]'s bytes; [whole]: looked at in every place, not past the first megabyte alone.
    fn look(&self, p: &Picture, whole: bool) -> Looked {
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
                return Looked {
                    line,
                    began: false,
                    past: None,
                    whole: false,
                };
            }
        }
        let (from, to) = past(&p.at);
        let next = get(from, to);
        say("past 1 MB", &next);
        let mut all = next.is_ok();
        if whole && next.is_ok() && from > 0 {
            let later = range_at(&p.at, LATER_MS) * CHUNK;
            let far = p.at.bytes / 4 * 3;
            for (what, from) in [("90 s in", later), ("three quarters in", far)] {
                // (a shorter video, or one whose length is not known)
                if from > 0 && from < p.at.bytes {
                    let came = get(from, p.at.bytes.min(from + PROBE_BYTES) - 1);
                    say(what, &came);
                    all &= came.is_ok();
                }
            }
        }
        Looked {
            line,
            began: true,
            past: next.ok(),
            whole: all,
        }
    }
}

/// "WEB_REMIX__po" of "InnerTubeX WEB_REMIX__po (signed in)"; None: a client of our own.
fn profile(client: &str) -> Option<String> {
    client.strip_prefix(ITX)?.split(" (").next().map(String::from)
}

/// Until [ready]; an error once [stop] is raised.
fn wait(stop: &AtomicBool, ready: impl Fn() -> bool) -> Result<(), String> {
    loop {
        if stop.load(Ordering::Relaxed) {
            return Err("stopped".into());
        }
        if ready() {
            return Ok(());
        }
        thread::sleep(Duration::from_millis(20));
    }
}
