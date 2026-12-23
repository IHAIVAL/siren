//! The tests' made-up watch, for Android's own adb: `adb pair <address> 314159`, then `adb connect` (.github/watch-check).

#[path = "../tests/watch/mod.rs"]
mod watch;

use std::thread;
use watch::{MadeUpWatch, Way};

fn main() {
    let w = MadeUpWatch::start(Way::default());
    println!("{} {} {}", w.pairing, w.connecting, w.way.code);
    loop {
        thread::park();
    }
}
