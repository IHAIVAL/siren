//! What the search field proposes while it is typed in: YouTube's suggestions. The words typed so far are all it is told.

use siren_net::{Http, Request};
use siren_text::json::{self, Value};
use siren_text::{trim, web};

/// How many are shown.
const MOST: usize = 8;

/// Suggestions for [typed] in the phone's language, each once.
pub fn suggest(net: &dyn Http, typed: &str, language: &str) -> Vec<String> {
    let url = format!(
        "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl={}&q={}",
        web::encode(language),
        web::encode(typed)
    );
    let r = Request {
        connect_ms: 3500,
        read_ms: 4500,
        ..Request::api("GET", &url).only(&["suggestqueries.google.com"])
    };
    let answer = net.send(&r).ok().filter(|a| a.code == 200);
    let Some(Ok(Value::Array(a))) = answer.map(|a| json::read(&a.text())) else {
        return Vec::new();
    };
    let mut out: Vec<String> = Vec::new();
    for v in a.get(1).map_or(&[][..], Value::items) {
        let word = trim(&v.as_text()).to_string();
        if !word.is_empty() && !out.contains(&word) && out.len() < MOST {
            out.push(word);
        }
    }
    out
}
