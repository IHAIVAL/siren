//! Temporary: the lyrics browser on a page of our own, on CI's Windows.
use crate::browser::{BrowserListener, BrowserLook, WebBrowser};
use std::sync::Arc;
use std::time::{Duration, Instant};

struct Told(Instant);
impl Told {
    fn say(&self, what: String) {
        println!("PROBE {:>6} ms {what}", self.0.elapsed().as_millis());
    }
}
impl BrowserListener for Told {
    fn said(&self, m: String) {
        self.say(format!("said {m}"));
    }
    fn at(&self, a: String, back: bool) {
        self.say(format!("at {a} back {back}"));
    }
    fn answered(&self, a: String, v: String) {
        self.say(format!("answered {a} {v}"));
    }
    fn refused(&self, s: String) {
        self.say(format!("refused {s}"));
    }
    fn closed(&self, why: Option<String>) {
        self.say(format!("closed {why:?}"));
    }
    fn failed(&self, r: String) {
        self.say(format!("failed {r}"));
    }
}

#[test]
#[ignore = "temporary"]
fn probe() {
    let told = Arc::new(Told(Instant::now()));
    let look = BrowserLook {
        title: "Probe".to_owned(),
        icon: None,
        bar: "<body style='background:#def'>bar<script>chrome.webview.postMessage('n\\tready')</script>".to_owned(),
        nonce: "n".to_owned(),
        dark: false,
        ground: 0x00dd_eeff,
    };
    let dir = std::env::var("PROBE_DIR").unwrap();
    let b = WebBrowser::open(dir, std::env::var("PROBE_URL").unwrap(), look, told.clone()).unwrap();
    for _ in 0..6 {
        std::thread::sleep(Duration::from_secs(3));
        told.say("asking".to_owned());
        b.read("[document.readyState, document.visibilityState, location.href, (document.getElementById('to-app') || {}).textContent, (document.getElementById('words') || {}).textContent, (document.body || {}).innerText].join(' | ')".to_owned());
    }
    b.end();
    std::thread::sleep(Duration::from_secs(2));
}
