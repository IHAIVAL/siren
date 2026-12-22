//! What the player does to a song's samples, as numbers: as its Kotlin did (golden/audio).

use siren_audio::gain::{Curve, balance, balance_of, curve, replay_gain};
use siren_audio::tags::{Tags, parse};
use siren_golden::{Value, check, json};

fn f(v: &Value) -> Option<f32> {
    v.as_f64().map(|v| v as f32)
}

#[test]
fn balance_and_its_slider() {
    check("audio/balance", |c| {
        json!(balance(c["balance"].as_i64().expect("a number") as i32))
    });
    check("audio/balance-slider", |c| {
        json!(balance_of(f(&c["x"]).expect("a number")))
    });
}

#[test]
fn fade_curves() {
    check("audio/fade-curves", |c| {
        let k = f(&c["k"]).expect("a number");
        json!({ "pause": curve(Curve::Smooth, k), "in": curve(Curve::CrossIn, k), "out": curve(Curve::CrossOut, k) })
    });
}

#[test]
fn replay_gain_tags() {
    check("audio/replay-gain-tags", |c| {
        let latin1: Vec<u8> = c["latin1"].as_str().expect("text").chars().map(|c| c as u8).collect();
        let t = parse(&latin1);
        json!({ "trackGain": t.track_gain, "trackPeak": t.track_peak, "albumGain": t.album_gain, "albumPeak": t.album_peak })
    });
}

#[test]
fn replay_gain_factor() {
    check("audio/replay-gain-factor", |c| {
        let t = Tags {
            track_gain: f(&c["trackGain"]),
            track_peak: f(&c["trackPeak"]),
            album_gain: f(&c["albumGain"]),
            album_peak: f(&c["albumPeak"]),
        };
        json!(replay_gain(&t, c["mode"] == "album"))
    });
}
