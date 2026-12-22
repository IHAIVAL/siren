//! YouTube Music's pictures at the size they are drawn. A song's cover (googleusercontent) takes its size in its address;
//! a video's (i.ytimg.com) is there in a few sizes, the largest not for every video. Addresses only: nothing is asked here.

use super::is_video_id;
use siren_text::re;
use siren_text::regex::Regex;
use std::sync::LazyLock;

/// About how large a tablet draws the player's cover.
const COVER_PX: i32 = 1200;
/// A video's pictures, largest first: the last two are 4:3 with the video between black bars.
const STEPS: [&str; 4] = ["maxresdefault", "hq720", "sddefault", "hqdefault"];

/// The video a picture's address is of.
pub fn video_id(url: &str) -> Option<&str> {
    static VIDEO: LazyLock<Regex> = LazyLock::new(|| re(r"^https://i\.ytimg\.com/vi(?:_webp)?/([A-Za-z0-9_-]{6,20})/"));
    Some(VIDEO.captures(url)?.get(1)?.as_str())
}

fn of(id: &str, name: &str) -> String {
    format!("https://i.ytimg.com/vi/{id}/{name}.jpg")
}

/// A video's own 16:9 picture for a list's row, there for every video.
pub fn wide(id: &str) -> Option<String> {
    is_video_id(id).then(|| of(id, "mqdefault"))
}

/// A page head's picture: a video's largest, else the one given.
pub fn big(url: &str) -> String {
    video_id(url).map_or(url.into(), |id| of(id, STEPS[0]))
}

/// What to ask for a page's picture in turn until one answers: a video's largest down to its smallest, else it alone.
pub fn steps(url: &str) -> Vec<String> {
    match video_id(url) {
        Some(id) if url == of(id, STEPS[0]) => STEPS.map(|s| of(id, s)).into(),
        _ => vec![url.into()],
    }
}

/// What to ask for the player's cover in turn, the largest first and [url] itself among them.
pub fn best(url: &str) -> Vec<String> {
    static SIZED: LazyLock<Regex> = LazyLock::new(|| re(r"=w\d+-h\d+"));
    static SIDE: LazyLock<Regex> = LazyLock::new(|| re(r"=s\d+"));
    if let Some(id) = video_id(url) {
        let mut all: Vec<String> = STEPS.map(|s| of(id, s)).into();
        if !all.iter().any(|a| a == url) {
            // (a row's own cut of the picture comes after the two 16:9 ones and before the 4:3 ones)
            all.insert(2, url.into());
        }
        return all;
    }
    if !url.contains("googleusercontent.com") && !url.contains("ggpht.com") {
        return vec![url.into()];
    }
    let mut large = SIZED.replace_all(url, format!("=w{COVER_PX}-h{COVER_PX}"));
    if large == url {
        large = SIDE.replace_all(url, format!("=s{COVER_PX}"));
    }
    if large == url {
        return vec![url.into()];
    }
    vec![large.into_owned(), url.into()]
}

/// The middle square of a video's picture (left, top, side): the whole height of a 16:9 one; of a 4:3 one the 16:9 band
/// in its middle, without the black bars above and under it.
pub fn square(w: i32, h: i32) -> (i32, i32, i32) {
    let side = h.min(w.wrapping_mul(9) / 16).max(1);
    ((w - side) / 2, (h - side) / 2, side)
}
