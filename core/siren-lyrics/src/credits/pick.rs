//! Which of the recordings MusicBrainz answered with is the song. One that is not surely it is not taken: nothing is
//! guessed from a song like it.

use crate::find::SongQuery;
use crate::song::{
    by_the_artist, clean_title, norm, scripts, titled, version_mismatch, whole_title, written_otherwise,
};
use siren_text::json::Value;

/// The length a recording may differ from the song's.
const LENGTH_MS: i64 = 3000;
/// Recordings read of one song.
const MOST: usize = 2;

/// The recordings under the song's ISRC that are it, in their order.
pub fn by_isrc(answer: &Value, q: &SongQuery) -> Vec<String> {
    let titles: Vec<String> = std::iter::once(q.clean()).chain(q.alt.clone()).collect();
    // (the code names the recording: a title or an artist that cannot be compared does not speak against it)
    let is = |r: &&Value| {
        let title = r.text("title");
        length(r, q) != Some(false)
            && by(r, q.primary(), true)
            && !version_mismatch(&q.title, &named(r))
            && (titled(&titles, &title)
                || titles
                    .iter()
                    .any(|t| whole_title(t, &title) || written_otherwise(t, &title)))
    };
    let l = recordings(answer).filter(is);
    l.map(|r| r.text("id")).take(MOST).collect()
}

/// The recordings a search by title and artist found that are it: those whose title is nearest, one with an ISRC first,
/// then the one that came out first.
pub fn by_name(answer: &Value, q: &SongQuery) -> Vec<String> {
    let known = q.duration_ms > 0;
    let one = |r: &Value| {
        let near =
            title(&q.title, &r.text("title")).min(q.alt.as_ref().map_or(u8::MAX, |t| title(t, &r.text("title"))));
        let is = if known {
            near <= 3 && length(r, q) == Some(true)
        } else {
            near <= 1
        };
        let other = version_mismatch(&q.title, &named(r)) || version_mismatch(&named(r), &q.title);
        if !is || other || !by(r, q.primary(), false) {
            return None;
        }
        let date = r.text("first-release-date");
        let coded = r.array("isrcs").is_some_and(|l| !l.is_empty());
        Some((near, !coded, date.is_empty(), date, r.text("id")))
    };
    let mut l: Vec<_> = recordings(answer).filter_map(one).collect();
    l.sort_by(|a, b| (a.0, a.1, a.2, &a.3).cmp(&(b.0, b.1, b.2, &b.3)));
    let near = l.first().map(|x| x.0);
    l.retain(|x| Some(x.0) == near);
    l.into_iter().map(|x| x.4).take(MOST).collect()
}

/// (a video's recording is not the song's)
fn recordings(answer: &Value) -> impl Iterator<Item = &Value> {
    let l = answer.array("recordings").unwrap_or_default().iter();
    l.filter(|r| r.is_object() && !r.bool("video", false) && !r.text("id").is_empty())
}

/// Title and what tells it from others of the title ("live, 2019-08-02").
fn named(r: &Value) -> String {
    format!("{} {}", r.text("title"), r.text("disambiguation"))
}

/// None: one of the two is not known.
fn length(r: &Value, q: &SongQuery) -> Option<bool> {
    let ms = r.get("length").and_then(Value::as_long).filter(|ms| *ms > 0)?;
    (q.duration_ms > 0).then(|| (ms - q.duration_ms).abs() <= LENGTH_MS)
}

/// How near two titles are: 0 the same, 1 the same without "(feat. …)", 2 one of a title's names ("좋은 날 (Good Day)"), 3
/// another script's, which cannot be compared. "X - replica -" is another recording of X.
fn title(own: &str, found: &str) -> u8 {
    let (a, b) = (clean_title(own), clean_title(found));
    if norm(own) == norm(found) {
        0
    } else if norm(&a) == norm(&b) {
        1
    } else if tail(&a) == tail(&b) && whole_title(&a, found) {
        2
    } else if scripts(&a) & scripts(&b) == 0 && written_otherwise(&a, &b) {
        3
    } else {
        u8::MAX
    }
}

fn tail(title: &str) -> String {
    let at = [" - ", " – "].iter().filter_map(|d| title.find(d)).min();
    at.map_or_else(String::new, |i| norm(&title[i..]))
}

/// [artist] is one of the recording's: by the name on it, the artist's own, that name in Latin letters or another they go
/// by. [unlike]: also when no name of theirs can be compared with it.
fn by(r: &Value, artist: &str, unlike: bool) -> bool {
    let mut names = Vec::new();
    for c in r.array("artist-credit").unwrap_or_default() {
        names.push(c.text("name"));
        let Some(a) = c.child("artist") else { continue };
        names.push(a.text("name"));
        let sorted = a.text("sort-name");
        if let Some((last, first)) = sorted.split_once(", ") {
            names.push(format!("{first} {last}"));
            names.push(format!("{last} {first}"));
        }
        names.push(sorted);
        names.extend(a.array("aliases").unwrap_or_default().iter().map(|x| x.text("name")));
    }
    names.retain(|n| !norm(n).is_empty());
    let own = scripts(artist);
    names.iter().any(|n| by_the_artist(artist, n))
        || unlike && own != 0 && !names.is_empty() && names.iter().all(|n| scripts(n) & own == 0)
}
