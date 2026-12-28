//! Ordinary YouTube's search (docs/YT_PLAIN_PLAN.md, user 12-27 17:02 KST "어차피 폴백용 무료아이디용이니까 괜찮지 않나"): YouTube
//! Music gives an account without a membership no song in Korea, while www.youtube.com answers anyone. Signed out, always:
//! only the words looked for are sent, no cookie, account or visitor id. And the self test's look at whether the sound of
//! what is found there goes on past the first megabyte, which only the user's phone can tell.

use super::catalog::Error;
use super::stream::{API_HOST, Audio, ITX, LOGIN, Probe, Streams, Tried, WEB_VERSION, WITH_TOKEN, YT, ms};
use siren_match::fallback::{self, Want};
use siren_match::plain::{self, Official, Video};
use siren_net::{Http, Request};
use siren_text::json::{self, Object, Value};
use siren_text::number::long;
use siren_text::{take, trim};
use std::time::Instant;

pub const SEARCH: &str = "https://www.youtube.com/youtubei/v1/search?prettyPrint=false";
/// How many of a search's rows the self test writes down.
const ROWS: usize = 3;

/// The videos YouTube answers [words] with, in its order. Blocks.
pub fn search(net: &dyn Http, words: &str) -> Result<Vec<Video>, Error> {
    let failed = |code, message: String| Error::Failed { code, message };
    let client = Object::new()
        .put("clientName", "WEB")
        .put("clientVersion", WEB_VERSION)
        .put("hl", "ko")
        .put("gl", "KR");
    let body = Object::new()
        .put("context", Object::new().put("client", client))
        .put("query", words);
    let mut r = Request::api("POST", SEARCH)
        .only(&[API_HOST])
        .header("Content-Type", "application/json")
        .header("Origin", YT);
    r.body = Some(Value::from(body).written().into_bytes());
    let a = net.send(&r).map_err(|e| failed(-1, e.to_string()))?;
    if a.code != 200 {
        return Err(failed(a.code.into(), format!("HTTP {}", a.code)));
    }
    let answer = json::object(&a.text()).map_err(|_| failed(200, "not JSON".into()))?;
    Ok(videos(&answer))
}

/// The videos of a search's answer; its other rows (shorts, playlists, channels, advertisements) are passed over.
pub fn videos(answer: &Value) -> Vec<Video> {
    fn walk(v: &Value, out: &mut Vec<Video>) {
        for (k, c) in v.entries() {
            if k != "videoRenderer" {
                walk(c, out);
            } else if let Some(v) = video(c).filter(|v| out.iter().all(|o| o.id != v.id)) {
                out.push(v);
            }
        }
        v.items().iter().for_each(|c| walk(c, out));
    }
    let mut out = Vec::new();
    if let Some(rows) = answer.child("contents") {
        walk(rows, &mut out);
    }
    out
}

fn video(v: &Value) -> Option<Video> {
    let id = Some(v.text("videoId")).filter(|id| super::is_video_id(id))?;
    let owner = v.child("ownerText");
    let channel = owner
        .and_then(|o| {
            o.array("runs")?
                .first()?
                .child("navigationEndpoint")?
                .child("browseEndpoint")
        })
        .map(|b| b.text("browseId"));
    let badges = v.array("ownerBadges").unwrap_or_default();
    let snippets = v.array("detailedMetadataSnippets").unwrap_or_default();
    Some(Video {
        id,
        title: words(v.child("title")),
        owner: words(owner),
        owner_id: channel.unwrap_or_default(),
        seconds: seconds(&words(v.child("lengthText"))),
        artist_badge: badges
            .iter()
            .filter_map(|b| b.child("metadataBadgeRenderer"))
            .any(|b| b.text("style") == "BADGE_STYLE_TYPE_VERIFIED_ARTIST"),
        snippet: snippets
            .first()
            .map(|s| words(s.child("snippetText")))
            .unwrap_or_default(),
    })
}

/// A text of YouTube's: in one piece or in several.
fn words(v: Option<&Value>) -> String {
    let Some(v) = v else { return String::new() };
    match v.array("runs") {
        Some(runs) => runs.iter().map(|r| r.text("text")).collect(),
        None => v.text("simpleText"),
    }
}

/// "4:21", "1:02:03"; 0 for what is no length.
fn seconds(s: &str) -> i64 {
    let parts: Option<Vec<i64>> = trim(s).split(':').map(long).collect();
    parts.map_or(0, |p| {
        p.iter().fold(0i64, |s, x| s.saturating_mul(60).saturating_add(*x))
    })
}

/// "'BLOODY STREAM' by 'Coda - Topic' 262s, official".
fn line(v: &Video) -> String {
    let official = if v.official() { ", official" } else { "" };
    format!(
        "'{}' by '{}' {}s{official}",
        take(&v.title, 48),
        take(&v.owner, 32),
        v.seconds
    )
}

fn probe(status: &'static str, summary: String, detail: Vec<String>) -> Probe {
    Probe {
        status,
        summary,
        detail: detail.join("\n"),
    }
}

impl Streams {
    /// Ordinary YouTube's videos for [words] ([search]).
    pub fn videos(&self, words: &str) -> Result<Vec<Video>, Error> {
        search(&*self.net, words)
    }

    /// The channel and the description [video] plays with: what tells a record company's audio ([plain::credited]).
    pub fn credits(&self, video: &str) -> Option<(String, String)> {
        let said = self.details(video)?;
        let d = said.child("videoDetails")?;
        Some((d.text("author"), d.text("shortDescription")))
    }

    /// The self test's look at a known song on ordinary YouTube: [w] searched for as an official recording, which row is
    /// taken for it, and that one's bytes ([Streams::probe_past]). Nothing is played or kept.
    pub fn probe_plain(&self, w: &Want) -> Probe {
        let q = fallback::query(w);
        let (mut lines, mut rows, mut hit) = (Vec::new(), 0, None);
        for words in [plain::official_query(&q), plain::provided_query(&q)] {
            let t = Instant::now();
            let found = match self.videos(&words) {
                Ok(found) => found,
                Err(e) => return probe("FAIL", format!("search failed: {e}"), lines),
            };
            let of = found.iter().filter(|v| v.official()).count();
            lines.push(format!("search: {} rows, {of} official, {} ms", found.len(), ms(t)));
            lines.extend(found.iter().take(ROWS).map(|v| format!("- {}", line(v))));
            rows += found.len();
            hit = plain::official(w, &found).map(|o| (o, found[o.at()].clone()));
            if hit.is_some() {
                break;
            }
        }
        let Some((taken, v)) = hit else {
            return probe("WARN", format!("none of {rows} rows is the song"), lines);
        };
        let how = match taken {
            Official::Sure(_) => "taken",
            Official::IfCredited(_) => "taken by its length, the title in another language",
        };
        lines.push(format!("{how}: {} {}", v.id, line(&v)));
        let p = self.probe_past(&v.id);
        lines.push(p.detail);
        probe(p.status, p.summary, lines)
    }

    /// Whether [video]'s sound goes on past the first megabyte, by whom, asked as a play asks: the app's own player with
    /// and without a token, and the signed-out clients until one's does. No address, token or account in a line.
    pub fn probe_past(&self, video: &str) -> Probe {
        let mut lines = Vec::new();
        let (mut on, mut began) = (Vec::new(), false);
        let mut note = |t: Tried, who: String, lines: &mut Vec<String>| {
            lines.push(t.line);
            began |= t.began;
            if t.goes_on {
                on.push(who);
            }
            t.goes_on
        };
        let visitor = self.visitor(false);
        // (the account is first taken for a Premium one, asked without a token; less that profile, with one)
        let mut refused: Vec<String> = Vec::new();
        for _ in 0..2 {
            let Some(said) = self.host.premium(video, &refused, visitor.as_deref()) else {
                lines.push("InnerTubeX: not set up".into());
                break;
            };
            let Some(a) = said.audio else {
                lines.push(format!("InnerTubeX: {}", said.line.as_deref().unwrap_or("nothing")));
                break;
            };
            let profile = profile(&a).to_owned();
            let token = profile.ends_with(WITH_TOKEN);
            let who = format!("InnerTubeX {} a token", if token { "with" } else { "without" });
            lines.push(format!("{who}: {}", a.describe()));
            note(self.tried(&a), who, &mut lines);
            if token {
                break;
            }
            refused.push(profile);
        }
        let mut asked_to_sign_in = 0;
        for c in self.order() {
            let answer = self.ask(video, c, visitor.as_deref());
            lines.push(answer.line());
            asked_to_sign_in += (answer.status == LOGIN) as u32;
            if let Some(a) = answer.audio.first()
                && note(self.tried(a), format!("{} signed out", c.label()), &mut lines)
            {
                break;
            }
        }
        let login = match asked_to_sign_in {
            0 => String::new(),
            n => format!("; asked to sign in {n} times"),
        };
        let (status, said) = match (on.is_empty(), began) {
            (false, _) => ("PASS", format!("the sound goes on past 1 MB: {}", on.join(", "))),
            (true, true) => ("FAIL", "only the first megabyte comes, whoever asks".into()),
            (true, false) => ("FAIL", "no sound came at all".into()),
        };
        probe(status, said + &login, lines)
    }
}

/// The profile of an answer of the app's player: "WEB_REMIX__po".
fn profile(a: &Audio) -> &str {
    let label = a.client.strip_prefix(ITX).unwrap_or(&a.client);
    label.split(" (").next().unwrap_or(label)
}
