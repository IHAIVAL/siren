//! Covers and photos: asked once, then read from the disk. Whatever host the source's own answer names, over https.
//! Blocking: for a worker thread.

use crate::ytm::art;
use siren_net::{Http, Request};
use siren_store::sha1_name;
use std::fs;
use std::path::Path;

/// The largest picture of a page's that is taken.
const MAX_BYTES: usize = 12 << 20;

/// A page's picture: its bytes from [dir], or asked for and kept there.
pub fn picture(net: &dyn Http, url: &str, dir: Option<&Path>) -> Option<Vec<u8>> {
    kept(net, url, &art::steps(url), dir, MAX_BYTES)
}

/// The player's cover: a YouTube one as large as YouTube has it. It is kept under the largest one's name, so that a
/// smaller copy is not taken for it.
pub fn cover(net: &dyn Http, url: &str, dir: Option<&Path>) -> Option<Vec<u8>> {
    kept(net, url, &art::best(url), dir, siren_net::MOST_BYTES)
}

/// The first of [asks] that answers.
fn kept(net: &dyn Http, url: &str, asks: &[String], dir: Option<&Path>, most: usize) -> Option<Vec<u8>> {
    if !url.starts_with("https://") {
        return None;
    }
    let file = dir.map(|d| d.join(sha1_name(&asks[0])));
    if let Some(b) = file.as_ref().and_then(|f| fs::read(f).ok()).filter(|b| !b.is_empty()) {
        return Some(b);
    }
    let bytes = asks.iter().find_map(|a| {
        let r = Request {
            most,
            ..Request::api("GET", a)
        };
        net.send(&r).ok().filter(|a| a.code == 200).map(|a| a.body)
    })?;
    if let (Some(d), Some(f)) = (dir, file) {
        let part = f.with_extension("tmp");
        // (not kept on a full disk: asked again)
        let _ = fs::create_dir_all(d)
            .and_then(|_| fs::write(&part, &bytes))
            .and_then(|_| fs::rename(&part, &f));
    }
    Some(bytes)
}
