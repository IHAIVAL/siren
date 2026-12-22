//! The shared playlists' file and merge, and the list for Spotify, answer as their Kotlin did (golden/sync).

use siren_golden::{Value, check, json, without_empty};
use siren_sync::merge::{self, Doc};
use siren_sync::sending::State;
use siren_sync::{Entry, Playlist};
use siren_text::json::{self as org, Value as Org};

fn org(v: &Value) -> Org {
    org::read(&v.to_string()).expect("JSON")
}

fn written(v: Org) -> Value {
    serde(&v.written())
}

fn serde(s: &str) -> Value {
    s.parse().expect("JSON")
}

fn entry(e: &Entry) -> Value {
    without_empty(json!({
        "source": e.source, "id": e.id, "uri": e.uri, "title": e.title, "artist": e.artist, "album": e.album, "art": e.art,
        "artistUri": e.artist_uri, "albumUri": e.album_uri, "isrc": e.isrc, "durationMs": e.duration_ms, "rid": e.rid,
        "at": e.at, "dev": e.dev, "oid": e.oid, "ouri": e.ouri,
    }))
}

fn playlist(p: &Playlist) -> Value {
    without_empty(json!({
        "id": p.id, "name": p.name, "desc": p.desc, "tracks": p.tracks.iter().map(|e| entry(e)).collect::<Vec<_>>(),
        "cover": p.cover, "nameAt": p.name_at, "coverAt": p.cover_at, "orderAt": p.order_at, "orderBy": p.order_by,
        "gone": p.gone,
    }))
}

#[test]
fn shared_playlist_file() {
    check("sync/shared-playlist-file", |c| {
        let Some(p) = Playlist::from_json(&org(&c["json"])) else {
            return Value::Null;
        };
        let first = p.tracks.iter().find(|e| !e.art.is_empty()).map_or("", |e| &e.art);
        json!({
            "playlist": playlist(&p),
            "json": written(p.json()),
            "cover": if p.cover.is_empty() { first } else { &p.cover },
        })
    });
}

#[test]
fn playlist_merge() {
    check("sync/playlist-merge", |c| {
        let doc = |name| Doc::from_json(&org(&c[name])).expect("a document");
        let (a, b) = (doc("a"), doc("b"));
        let (ab, ba) = (merge::docs(&a, &b), merge::docs(&b, &a));
        json!({ "merged": written(ab.json()), "sameOtherWay": ab == ba })
    });
}

#[test]
fn liked_queue_file() {
    check("sync/liked-queue-file", |c| {
        let s = State::from_json(&org(&c["json"]));
        json!({ "json": written(s.json()), "pending": s.pending() })
    });
}
