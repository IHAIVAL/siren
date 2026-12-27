//! What the sources answer is read as their Kotlin read it (golden/sources).

use siren_golden::{Map, Value, check, json, text, without_empty};
use siren_sources::spotify::{api, web};
use siren_sources::ytm::{self, Item, Kind, catalog, feed, parse, radio, stream};
use siren_text::json as read;

/// A whole answer, kept as a file: a path from the repository's root.
fn file(c: &Value, name: &str) -> read::Value {
    let root = concat!(env!("CARGO_MANIFEST_DIR"), "/../../");
    let s = std::fs::read_to_string(format!("{root}{}", text(c, name))).unwrap();
    read::object(&s).unwrap()
}

fn all<T>(l: &[T], one: impl Fn(&T) -> Value) -> Value {
    l.iter().map(one).collect()
}

fn item(i: &Item) -> Value {
    without_empty(json!({
        "kind": i.kind.name(), "id": i.id, "title": i.title, "subtitle": i.subtitle, "artist": i.artist, "album": i.album,
        "albumId": i.album_id, "artistId": i.artist_id, "thumb": i.thumb, "durationMs": i.duration_ms, "videoType": i.video_type,
    }))
}

fn shelves(l: &[ytm::Shelf]) -> Value {
    let one = |s: &ytm::Shelf| (s.title.clone(), all(&s.items, item));
    l.iter().map(one).collect::<Map<String, Value>>().into()
}

#[test]
fn ytm_search() {
    check("sources/ytm-search", |c| {
        let songs_only = c["songsOnly"].as_bool().unwrap_or_default();
        let s = ytm::Search::of([(&file(c, "file"), songs_only)]);
        without_empty(json!({
            "top": s.top.as_ref().map(item), "songs": all(&s.songs, item), "videos": all(&s.videos, item),
            "albums": all(&s.albums, item), "artists": all(&s.artists, item), "playlists": all(&s.playlists, item),
        }))
    });
}

#[test]
fn ytm_detail() {
    check("sources/ytm-detail", |c| {
        let kind = Kind::named(&text(c, "kind")).unwrap();
        let d = parse::detail(&file(c, "file"), &text(c, "id"), kind, &text(c, "fallbackTitle"));
        let mut o = without_empty(json!({
            "browseId": d.browse_id, "kind": d.kind.name(), "title": d.title, "subtitle": d.subtitle, "meta": d.meta,
            "image": d.image, "artistId": d.artist_id, "tracks": all(&d.tracks, item), "shelves": shelves(&d.shelves),
            "listed": d.listed, "rowsCame": d.rows_came, "greyed": d.greyed,
            "artist": d.artist, "moreSongs": d.more_songs, "channelId": d.channel_id, "about": d.about,
            "subscribers": d.subscribers, "listeners": d.listeners, "listId": d.list_id, "plays": d.plays,
        }));
        if let Some(on) = d.subscribed {
            o["subscribed"] = json!(on);
        }
        if let Some(on) = d.saved {
            o["saved"] = json!(on);
        }
        o
    });
}

#[test]
fn ytm_shelves() {
    check("sources/ytm-shelves", |c| {
        let res = file(c, "file");
        let mut found = Vec::new();
        parse::shelves_into(&res, &mut found);
        json!({"shelves": shelves(&found), "continuation": parse::continuation(&res)})
    });
}

#[test]
fn ytm_feed() {
    let link = |l: &feed::Link| {
        without_empty(json!({"title": l.title, "browseId": l.browse_id, "params": l.params, "color": l.color}))
    };
    let shelf = |s: &feed::Shelf| {
        without_empty(
            json!({"title": s.title, "items": all(&s.items, item), "rows": s.rows, "more": s.more.as_ref().map(link)}),
        )
    };
    check("sources/ytm-feed", |c| {
        let f = feed::read(&file(c, "file"));
        assert_eq!(feed::saved(&feed::write(&f)), Some(untyped(&f)), "as it is kept");
        without_empty(json!({
            "shelves": all(&f.shelves, shelf), "chips": all(&f.chips, link),
            "groups": all(&f.groups, |g| json!([g.title, all(&g.links, link)])), "continuation": f.continuation, "came": f.came,
        }))
    });
}

/// (what a video is, is not kept)
fn untyped(f: &feed::Feed) -> feed::Feed {
    let mut f = f.clone();
    let items = f.shelves.iter_mut().flat_map(|s| &mut s.items);
    items.for_each(|i| i.video_type.clear());
    f
}

#[test]
fn ytm_radio() {
    check("sources/ytm-radio", |c| {
        let p = radio::page(&file(c, "file"));
        without_empty(
            json!({"songs": all(&p.songs, item), "continuation": p.continuation, "playlistId": p.playlist_id}),
        )
    });
}

#[test]
fn ytm_addresses() {
    check("sources/ytm-url-allowed", |c| {
        json!(catalog::is_allowed_url(&text(c, "url")))
    });
    check("sources/ytm-needs-account", |c| {
        json!(catalog::needs_account(&text(c, "id")))
    });
    check("sources/ytm-video-id", |c| json!(ytm::is_video_id(&text(c, "id"))));
    check("sources/media-url-allowed", |c| {
        json!(stream::is_media_url(&text(c, "url")))
    });
}

#[test]
fn ytm_stream_pick() {
    let audio = |a: &stream::Audio| {
        without_empty(json!({
            "videoId": a.video_id, "url": a.url, "itag": a.itag, "mime": a.mime, "kbps": a.kbps, "bytes": a.bytes, "khz": a.khz.to_string().parse::<f64>().unwrap(),
            "durationMs": a.duration_ms, "client": a.client, "ua": a.ua, "expiresAtMs": a.expires_at_ms,
        }))
    };
    check("sources/ytm-stream-pick", |c| {
        let player = read::object(&c["player"].to_string()).unwrap();
        let client = &stream::CLIENTS[c["client"].as_u64().unwrap_or(0) as usize];
        all(
            &stream::pick(&player, &text(c, "videoId"), client, c["now"].as_i64().unwrap()),
            audio,
        )
    });
}

// ---- Spotify

/// A golden answer's own reader, for what is JSON itself.
fn as_json(v: &read::Value) -> Value {
    siren_golden::parse(&v.written())
}

#[test]
fn spotify_requests() {
    check("sources/spotify-url-allowed", |c| {
        api::is_allowed_url(&text(c, "url")).into()
    });
    check("sources/spotify-request", |c| {
        let (method, path) = (text(c, "method"), text(c, "path"));
        json!({
            "kind": api::kind(&path), "bucket": api::bucket(&path), "refusalKey": api::refusal_key(&path),
            "play": api::is_play_command(&method, &path), "browsing": api::is_browsing(&method, &path),
        })
    });
}

#[test]
fn spotify_web_player() {
    // (first: the plans were written down with these artists' names known, so their profiles are not asked)
    check("sources/spotify-web-answer", |c| {
        let plan = web::plan(&text(c, "path")).unwrap();
        let files = c["files"].as_array().unwrap();
        let answers: Vec<_> = files.iter().map(|f| file(&json!({"file": f}), "file")).collect();
        as_json(&plan.build(&answers).unwrap())
    });
    check("sources/spotify-web-plan", |c| {
        let Some(plan) = web::plan(&text(c, "path")) else {
            return Value::Null;
        };
        let query = |q: &web::Query| json!({"op": q.op, "vars": as_json(&q.vars), "learnPath": q.learn});
        json!({"signIn": plan.sign_in, "queries": all(&plan.queries, query)})
    });
}
