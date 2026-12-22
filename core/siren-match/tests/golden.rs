//! The matching rules answer as their Kotlin did (golden/match).

use siren_golden::{Value, check, json, list, long, text, without_empty};
use siren_match::fallback::{self, Kind, Row, Want};
use siren_match::kana;
use siren_match::names::{self, Match, Song};
use siren_match::ytm::{self, Candidate, Wanted};

fn song(v: &Value) -> Song {
    Song {
        title: text(v, "title"),
        artist: text(v, "artist"),
        isrc: text(v, "isrc"),
        duration_ms: long(v, "durationMs"),
    }
}

fn candidate(v: &Value) -> Candidate {
    Candidate {
        title: text(v, "title"),
        artist: text(v, "artist"),
        duration_ms: long(v, "durationMs"),
    }
}

fn want(v: &Value) -> Want {
    Want {
        title: text(v, "title"),
        artist: text(v, "artist"),
        album: text(v, "album"),
        duration_ms: long(v, "durationMs"),
    }
}

fn row(v: &Value) -> Row {
    let kind = match v["kind"].as_str() {
        Some("SONG") | None => Kind::Song,
        Some("VIDEO") => Kind::Video,
        _ => Kind::Page,
    };
    Row {
        kind,
        id: text(v, "id"),
        title: text(v, "title"),
        subtitle: text(v, "subtitle"),
        artist: text(v, "artist"),
        album: text(v, "album"),
        duration_ms: long(v, "durationMs"),
        video_type: text(v, "videoType"),
    }
}

fn wanted(item: &Value) -> Option<Wanted> {
    let r = row(item);
    (r.kind != Kind::Page)
        .then(|| ytm::wanted(r.kind == Kind::Video, &r.title, &r.artist, r.duration_ms))
        .flatten()
}

/// Asks Spotify's fake each text in turn until one of its answers is the song: its id; Err when a search fails.
fn on_spotify(case: &Value, w: &Wanted, asked: &mut Vec<String>) -> Result<Option<String>, ()> {
    for q in ytm::spotify_queries(w) {
        let answer = &case["answers"][&q];
        asked.push(q);
        if answer == "fails" {
            return Err(());
        }
        let ids: Vec<String> = answer
            .as_array()
            .map(|a| a.iter().map(|c| text(c, "id")).collect())
            .unwrap_or_default();
        let found: Vec<Candidate> = answer
            .as_array()
            .map(|a| a.iter().map(candidate).collect())
            .unwrap_or_default();
        if let Some(i) = ytm::pick_allowing_named_apart(w, &found) {
            return Ok(Some(ids[i].clone()));
        }
    }
    Ok(None)
}

#[test]
fn norm() {
    check("match/norm", |c| json!(names::norm(&text(c, "s"))));
}

#[test]
fn same_song() {
    check("match/same-song", |c| {
        json!(names::same_song(
            &text(c, "title1"),
            &text(c, "artist1"),
            &text(c, "title2"),
            &text(c, "artist2")
        ))
    });
}

#[test]
fn entry() {
    check("match/entry", |c| {
        json!(match names::match_of(&song(&c["want"]), &song(&c["found"])) {
            Match::Isrc => "ISRC",
            Match::Name => "NAME",
            Match::None => "NONE",
        })
    });
}

#[test]
fn best() {
    check("match/best", |c| {
        json!(names::best(&song(&c["want"]), &list(c, "found", song)))
    });
}

#[test]
fn ytm_wanted() {
    check("match/ytm-wanted", |c| {
        wanted(&c["item"]).map_or(Value::Null, |w| {
            let as_it_is = without_empty(json!({"title": w.title, "artist": w.artist, "durationMs": w.duration_ms, "videoId": text(&c["item"], "id")}));
            json!({"wanted": as_it_is, "spotifyQueries": ytm::spotify_queries(&w), "appleTerm": ytm::apple_term(&w)})
        })
    });
}

#[test]
fn ytm_elsewhere() {
    check("match/ytm-elsewhere", |c| {
        let mut asked = Vec::new();
        let mut find = || {
            let Some(w) = wanted(&c["item"]) else {
                return ("missing", "NOT_A_SONG".into());
            };
            if let Some(i) = ytm::pick_allowing_named_apart(&w, &list(c, "local", candidate)) {
                return ("local", text(&c["local"][i], "id"));
            }
            if c["signedIn"] != true {
                return ("missing", "SIGNED_OUT".into());
            }
            match on_spotify(c, &w, &mut asked) {
                Ok(Some(id)) => ("spotify", id),
                Ok(None) => ("missing", "NOT_FOUND".into()),
                Err(()) => ("missing", "SPOTIFY_FAILED".into()),
            }
        };
        let (k, v) = find();
        json!({"asked": asked, k: v})
    });
}

#[test]
fn ytm_spotify_id() {
    check("match/ytm-spotify-id", |c| {
        let w = Wanted {
            title: text(c, "title"),
            artist: text(c, "artist"),
            duration_ms: long(c, "durationMs"),
        };
        let mut asked = Vec::new();
        let id = on_spotify(c, &w, &mut asked).ok().map(Option::unwrap_or_default);
        json!({"asked": asked, "id": id})
    });
}

#[test]
fn fallback_pick() {
    check("match/fallback-pick", |c| {
        let found = list(c, "found", row);
        json!(fallback::pick(&want(&c["want"]), &found).map(|i| found[i].id.clone()))
    });
}

#[test]
fn fallback_version() {
    check("match/fallback-version", |c| {
        let (w, f) = (text(c, "want"), text(c, "found"));
        json!({"other": fallback::other_version(&w, &f), "lacks": fallback::lacks_version(&w, &f)})
    });
}

#[test]
fn fallback_queries() {
    check("match/fallback-queries", |c| {
        let w = want(&c["want"]);
        json!({"query": fallback::query(&w), "albumQuery": fallback::album_query(&w)})
    });
}

#[test]
fn kana_reading() {
    check("match/kana-reading", |c| {
        json!(kana::same(&text(c, "a"), &text(c, "b")))
    });
}
