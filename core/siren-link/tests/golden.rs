//! What the Kotlin link said before the move (golden/link).

use siren_golden::{Value, check, check_steps, json, list, long, text, without_empty};
use siren_link::hub::{Heard, Hub, Out};
use siren_link::seal::Seal;
use siren_link::session::{
    BEFORE, List, Now, SharedQueue, device, mixed, part, spotify, spotify_list, track, view, window,
};
use siren_link::wire::{MAX_SONGS, Owner, Peer, Session, Song, Stamp, playback_moved};
use siren_link::{code, pair};
use siren_play::song::PhoneSong;
use siren_play::state::{Place, PlaceKind, Playback, Quality, Repeat, State, Track};
use siren_sync::Entry;
use siren_text::json::{self as org, Object};
use std::collections::BTreeMap;
use std::sync::Arc;

fn hex(b: &[u8]) -> String {
    b.iter().map(|b| format!("{b:02x}")).collect()
}

fn unhex(s: &str) -> Vec<u8> {
    (0..s.len() / 2)
        .map(|i| u8::from_str_radix(&s[2 * i..2 * i + 2], 16).unwrap())
        .collect()
}

fn some(v: &Value, name: &str) -> Option<String> {
    v[name].as_str().map(str::to_owned)
}

fn whole(v: &Value, name: &str, or: usize) -> usize {
    v[name].as_i64().map_or(or, |n| n.max(0) as usize)
}

/// A case's JSON as the core reads it.
fn read(v: &Value) -> org::Value {
    org::read(&v.to_string()).unwrap()
}

/// The core's JSON as a case has it.
fn said(v: &org::Value) -> Value {
    siren_golden::parse(&v.written())
}

fn song(v: &Value) -> Song {
    Song {
        src: text(v, "src"),
        id: text(v, "id"),
        title: text(v, "title"),
        artist: text(v, "artist"),
        album: text(v, "album"),
        duration_ms: long(v, "durationMs"),
        art: text(v, "art"),
        isrc: text(v, "isrc"),
        album_id: text(v, "albumId"),
        artist_id: text(v, "artistId"),
        uri: text(v, "uri"),
        ..Song::default()
    }
}

fn song_json(s: &Song) -> Value {
    without_empty(
        json!({ "src": s.src, "id": s.id, "title": s.title, "artist": s.artist, "album": s.album,
        "durationMs": s.duration_ms, "art": s.art, "isrc": s.isrc, "albumId": s.album_id, "artistId": s.artist_id, "uri": s.uri }),
    )
}

fn quality(v: &Value) -> Option<Quality> {
    v.is_object().then(|| Quality {
        codec: text(v, "codec"),
        kbps: long(v, "kbps") as i32,
        bits: long(v, "bits") as i32,
        khz: v["khz"].as_f64().unwrap_or_default() as f32,
    })
}

/// (A float by its own shortest digits, as the files have it.)
fn short(f: f32) -> f64 {
    f.to_string().parse().unwrap()
}

fn session(v: &Value) -> Session {
    Session {
        id: String::new(),
        owner: Owner::of(&text(v, "owner")).unwrap(),
        kind: text(v, "contextKind"),
        name: text(v, "contextName"),
        place: text(v, "contextUri"),
        art: text(v, "contextArt"),
        playlist: text(v, "playlistId"),
        songs: list(v, "songs", song),
        index: whole(v, "index", 0),
        picked: Vec::new(),
        whole: None,
        position_ms: long(v, "positionMs"),
        playing: v["playing"] == true,
        shuffle: v["shuffle"] == true,
        repeat: text(v, "repeat"),
        at_ms: long(v, "atMs"),
        radio: v["radio"] == true,
        device: text(v, "device"),
        quality: quality(&v["quality"]),
        volume: -1,
    }
}

fn session_json(s: &Session) -> Value {
    let q = s
        .quality
        .as_ref()
        .map(|q| without_empty(json!({ "codec": q.codec, "kbps": q.kbps, "bits": q.bits, "khz": short(q.khz) })));
    without_empty(
        json!({ "owner": s.owner.name(), "contextKind": s.kind, "contextName": s.name, "contextUri": s.place,
        "contextArt": s.art, "playlistId": s.playlist, "songs": s.songs.iter().map(song_json).collect::<Vec<_>>(), "index": s.index,
        "positionMs": s.position_ms, "playing": s.playing, "shuffle": s.shuffle, "repeat": s.repeat, "atMs": s.at_ms,
        "radio": s.radio, "device": s.device, "quality": q }),
    )
}

fn peer(v: &Value) -> Peer {
    Peer {
        id: text(v, "id"),
        name: text(v, "name"),
        form: text(v, "form"),
        app: text(v, "app"),
        spotify_device: text(v, "spotifyDevice"),
        spotify_name: text(v, "spotifyName"),
        title: text(v, "title"),
        artist: text(v, "artist"),
        playing: v["playing"] == true,
        ..Peer::default()
    }
}

fn peer_json(p: &Peer) -> Value {
    without_empty(json!({ "id": p.id, "name": p.name, "form": p.form, "app": p.app,
        "spotifyDevice": p.spotify_device, "spotifyName": p.spotify_name, "title": p.title, "artist": p.artist, "playing": p.playing }))
}

const KINDS: [(PlaceKind, &str); 6] = [
    (PlaceKind::Album, "ALBUM"),
    (PlaceKind::Playlist, "PLAYLIST"),
    (PlaceKind::Artist, "ARTIST"),
    (PlaceKind::Autoplay, "AUTOPLAY"),
    (PlaceKind::Queue, "QUEUE"),
    (PlaceKind::None, "NONE"),
];

fn a_track(v: &Value) -> Track {
    Track {
        id: text(v, "id"),
        title: text(v, "title"),
        artist: text(v, "artist"),
        album: text(v, "album"),
        duration_ms: long(v, "durationMs"),
        art: some(v, "artUrl"),
        liked: v["liked"] == true,
        album_id: text(v, "albumId"),
        artist_id: text(v, "artistId"),
        app_liked: v["appLiked"] == true,
    }
}

fn track_json(t: &Track) -> Value {
    without_empty(
        json!({ "id": t.id, "title": t.title, "artist": t.artist, "album": t.album, "durationMs": t.duration_ms,
        "artUrl": t.art, "liked": t.liked, "albumId": t.album_id, "artistId": t.artist_id, "appLiked": t.app_liked }),
    )
}

fn state(v: &Value) -> State {
    let (c, p) = (&v["context"], &v["playback"]);
    let kind = text(c, "kind");
    State {
        track: v["track"].is_object().then(|| a_track(&v["track"])),
        up_next: Arc::new(list(v, "upNext", a_track)),
        context: Place {
            kind: KINDS.iter().find(|k| k.1 == kind).map_or(PlaceKind::None, |k| k.0),
            name: text(c, "name"),
            art: some(c, "artUrl"),
            uri: some(c, "uri"),
            count: long(c, "count") as i32,
        },
        // (no playback at all: the one of nothing playing; a figure left out of one: 0)
        playback: if p.is_object() {
            Playback {
                playing: p["playing"] == true,
                position_ms: long(p, "positionMs"),
                reported_at_ms: long(p, "reportedAtMs"),
                speed: p["speed"].as_f64().unwrap_or_default() as f32,
                duration_ms: long(p, "durationMs"),
                seek_mark: long(p, "seekMark") as i32,
                heard_ms: long(p, "heardMs"),
                heard_at_ms: long(p, "heardAtMs"),
            }
        } else {
            Playback::default()
        },
        shuffle: v["shuffle"] == true,
        repeat: match v["repeat"].as_str() {
            Some("ALL") => Repeat::All,
            Some("ONE") => Repeat::One,
            _ => Repeat::Off,
        },
        ..State::default()
    }
}

fn shown(s: &State) -> Value {
    let (c, p, o) = (&s.context, &s.playback, &s.output);
    json!({
        "track": s.track.as_ref().map(track_json),
        "upNext": s.up_next.iter().map(track_json).collect::<Vec<_>>(),
        "context": without_empty(json!({ "kind": KINDS.iter().find(|k| k.0 == c.kind).unwrap().1, "name": c.name, "artUrl": c.art,
            "uri": c.uri, "count": c.count })),
        "playback": without_empty(json!({ "playing": p.playing, "positionMs": p.position_ms, "reportedAtMs": p.reported_at_ms,
            "speed": p.speed, "durationMs": p.duration_ms, "seekMark": p.seek_mark, "heardMs": p.heard_ms, "heardAtMs": p.heard_at_ms })),
        "shuffle": s.shuffle,
        "repeat": match s.repeat { Repeat::Off => "OFF", Repeat::All => "ALL", Repeat::One => "ONE" },
        "output": without_empty(json!({ "id": o.id, "name": o.name, "kind": "SIREN", "type": o.form })),
    })
}

fn phone_song(v: &Value) -> PhoneSong {
    PhoneSong {
        id: long(v, "id"),
        uri: text(v, "uri"),
        title: text(v, "title"),
        artist: text(v, "artist"),
        album: text(v, "album"),
        duration_ms: long(v, "durationMs"),
        album_group: some(v, "albumGroup"),
        art: text(v, "art"),
        ytm: some(v, "ytm"),
        ytm_album: text(v, "ytmAlbum"),
        ytm_artist: text(v, "ytmArtist"),
        net: some(v, "net"),
        ..PhoneSong::default()
    }
}

fn entry(v: &Value) -> Entry {
    Entry {
        source: text(v, "source"),
        id: text(v, "id"),
        uri: text(v, "uri"),
        title: text(v, "title"),
        artist: text(v, "artist"),
        album: text(v, "album"),
        art: text(v, "art"),
        artist_uri: text(v, "artistUri"),
        album_uri: text(v, "albumUri"),
        isrc: text(v, "isrc"),
        duration_ms: long(v, "durationMs"),
        ..Entry::default()
    }
}

/// The wall clock, the monotonic one and the device of a case.
fn now<'a>(v: &Value, device: &'a str) -> Now<'a> {
    Now {
        wall: long(v, "wall"),
        clock: long(v, "clock"),
        device,
    }
}

/// (new in the core) A song this version can't read falls out: the one it is on stays that one, and the order the others were
/// picked in is theirs still.
#[test]
fn a_song_that_can_not_be_read_moves_no_other() {
    let at = |index: usize, ord: Value| {
        let song = |id: &str| json!({ "src": "spotify", "id": id, "t": id });
        let mut songs: Vec<Value> = ["a", "b", "c", "d"].map(song).into();
        songs[1] = json!("from a later version");
        let s = json!({ "owner": "mixed", "songs": songs, "index": index, "shuffle": true, "ord": ord });
        let s = Session::read(&read(&s)).unwrap();
        (s.current().id.clone(), s.picked)
    };
    let ord = || json!([3, 0, 2, 1]);
    assert_eq!(at(0, ord()), ("a".into(), vec![3, 2, 1]));
    assert_eq!(at(3, ord()), ("d".into(), vec![3, 2, 1]));
    assert_eq!(at(1, ord()).0, "c", "the next one");
    // not one for each song, or no places at all: as if nothing was said
    for ord in [json!([3, 0, 2]), json!([3, 0, -2, 1]), json!("x"), json!(null)] {
        assert_eq!(at(3, ord), ("d".into(), vec![]));
    }
}

#[test]
fn wire() {
    check("link/wire-session", |v| {
        let s = v["json"]
            .is_object()
            .then(|| Session::read(&read(&v["json"])))
            .flatten();
        json!(s.map(|s| json!({ "session": session_json(&s), "json": said(&s.json()) })))
    });
    check("link/wire-peer", |v| {
        let p = v["json"].is_object().then(|| Peer::read(&read(&v["json"]))).flatten();
        json!(p.map(|p| json!({ "peer": peer_json(&p), "json": said(&p.json(0)) })))
    });
    check("link/playback-moved", |v| {
        json!(playback_moved(&list(v, "before", peer), &list(v, "now", peer)))
    });
    check("link/position-at", |v| {
        let s = session(&v["session"]);
        json!(list(v, "at", |a| s.position_at(a.as_i64().unwrap())))
    });
}

#[test]
fn codes_and_keys() {
    check("link/code", |v| {
        json!(code::normalize(&text(v, "typed")).map(|c| {
            json!({ "code": c, "key": hex(&code::key(c.as_bytes())), "group": code::group(c.as_bytes()) })
        }))
    });
    check("link/hkdf", |v| {
        let s = unhex(&text(v, "secret"));
        let salt = some(v, "salt").map_or(b"siren-link-v1 salt".to_vec(), |s| unhex(&s));
        json!({ "hkdf": hex(&code::hkdf(&s, &text(v, "info"), whole(v, "length", 0), &salt)), "key": hex(&code::key(&s)),
            "group": code::group(&s) })
    });
    check("link/seal", |v| {
        let of = |key: Option<String>, group: Option<String>| {
            Seal::new(
                &unhex(&key.unwrap_or_else(|| text(v, "key"))).try_into().unwrap(),
                &group.unwrap_or_else(|| text(v, "group")),
            )
        };
        let sealed = of(None, None).seal_with(
            unhex(&text(v, "nonce")).try_into().unwrap(),
            &text(v, "from"),
            &unhex(&text(v, "plain")),
        );
        let given = some(v, "box").map_or_else(|| sealed.clone(), |b| unhex(&b));
        let opened = of(some(v, "openKey"), some(v, "openGroup"))
            .open(&some(v, "openFrom").unwrap_or_else(|| text(v, "from")), &given);
        json!({ "box": hex(&sealed), "opened": opened.map(|o| hex(&o)) })
    });
    check("link/pair", |v| {
        let c = pair::normalize(&text(v, "typed"));
        let commits = |_: &String| {
            let (n, a, b) = (
                unhex(&text(v, "nonce")),
                unhex(&text(v, "own")),
                unhex(&text(v, "other")),
            );
            [("H", 0), ("H", 1), ("J", 0), ("J", 1)].map(|(r, bit)| hex(&pair::commit(&n, r, &a, &b, bit)))
        };
        let bits = |c: &String| pair::bits(c).unwrap().iter().map(u8::to_string).collect::<String>();
        json!({ "code": c, "shown": c.as_deref().map(pair::shown), "bits": c.as_ref().map(bits), "commits": c.as_ref().map(commits) })
    });
}

#[test]
fn sessions() {
    let json_of = |s: Option<Session>| json!(s.as_ref().map(session_json));
    check("link/window", |v| {
        let w = window(
            whole(v, "n", 0),
            whole(v, "index", 0),
            whole(v, "max", MAX_SONGS),
            whole(v, "before", BEFORE),
        );
        if w.is_empty() {
            json!([])
        } else {
            json!([w.start, w.end - 1])
        }
    });
    check("link/session-spotify", |v| {
        json_of(spotify(
            &state(&v["state"]),
            whole(v, "next", MAX_SONGS - 1),
            now(v, &text(v, "device")),
        ))
    });
    check("link/session-device", |v| {
        let queue: Vec<_> = list(v, "queue", |s| Arc::new(phone_song(s)));
        let most = (whole(v, "max", MAX_SONGS), whole(v, "before", BEFORE));
        json_of(device(
            &queue,
            &[],
            whole(v, "index", 0),
            &state(&v["state"]),
            v["radio"] == true,
            most,
            now(v, &text(v, "device")),
        ))
    });
    check("link/session-mixed", |v| {
        let q = SharedQueue {
            queue: &list(v, "queue", entry),
            index: whole(v, "index", 0),
            picked: &[],
            of: List::Playlist {
                id: &text(v, "playlistId"),
                name: &text(v, "name"),
                art: some(v, "art"),
            },
        };
        let most = (whole(v, "max", MAX_SONGS), whole(v, "before", BEFORE));
        json_of(mixed(&q, &state(&v["state"]), most, now(v, &text(v, "device"))))
    });
    check("link/session-spotify-list", |v| {
        let uris = list(v, "uris", |u| u.as_str().unwrap().to_owned());
        let s = spotify_list(
            some(v, "contextUri").as_deref(),
            &uris,
            long(v, "index") as i32,
            now(v, &text(v, "device")),
        );
        // (the whole list; what goes in one message is as it was)
        json_of(s.map(|s| part(&s, MAX_SONGS, BEFORE)))
    });
}

#[test]
fn a_remote_shows() {
    let mine = |v: &Value| {
        let m = v["mine"].clone();
        move |s: &Song| some(&m, &s.id)
    };
    check("link/remote-track", |v| {
        let s = song(&v["song"]);
        // (one without an id is not read from the wire)
        json!((!s.id.is_empty()).then(|| track_json(&track(&s, &text(v, "peer"), &mine(v)))))
    });
    check("link/remote-view", |v| {
        shown(&view(
            &state(&v["state"]),
            &session(&v["session"]),
            &peer(&v["peer"]),
            now(v, ""),
            &mine(v),
        ))
    });
}

struct Talk {
    hub: Hub,
    id: String,
    code: String,
    now: i64,
    ways: BTreeMap<String, u64>,
}

fn seal(code: &str) -> Seal {
    Seal::new(&code::key(code.as_bytes()), &code::group(code.as_bytes()))
}

impl Talk {
    fn did(&self, o: Out) -> Option<Value> {
        let name = |w: u64| self.ways.iter().find(|(_, n)| **n == w).unwrap().0;
        Some(match o {
            Out::Frame(w, f) => {
                let n = usize::from(f[0]);
                let from = std::str::from_utf8(&f[1..=n]).unwrap();
                let mut m =
                    siren_golden::parse(&String::from_utf8(seal(&self.code).open(from, &f[1 + n..]).unwrap()).unwrap());
                assert_eq!((from, m["ts"].as_i64()), (&*self.id, Some(self.now)));
                let o = m.as_object_mut().unwrap();
                o.remove("ts");
                o.remove("mid");
                // (random bytes, which the old link sends none of)
                o.remove("r");
                json!(["sent", name(w), m])
            }
            Out::Close(w) => json!(["close", name(w)]),
            Out::Peers | Out::NewWay(_) | Out::Clock(..) => return None,
            Out::Heard(h) => match *h {
                Heard::Take {
                    from,
                    session: s,
                    back,
                    hid,
                    watch,
                } => json!(["take", from.id, session_json(&s), back, hid, watch]),
                Heard::Got { from, hid } => json!(["got", from.id, hid]),
                Heard::Hand { from, to, done } => json!(["hand", from.id, to, done]),
                Heard::State { from, session: s, .. } => json!(["state", from.id, session_json(&s)]),
                Heard::Watch { from, on } => json!(["watch", from.id, on]),
                Heard::Cmd {
                    from,
                    cmd,
                    arg,
                    spotify: false,
                    ..
                } => json!(["cmd", from.id, cmd, arg]),
                Heard::Cmd { from, cmd, arg, .. } => json!(["cmd", from.id, cmd, arg, "spotify"]),
                Heard::Sync { from, kind, body } => json!(["sync", from.id, kind, said(&body)]),
                Heard::Gone(p) => json!(["gone", p.id]),
                // (words the old link had not)
                Heard::Lane { .. }
                | Heard::Add { .. }
                | Heard::Added { .. }
                | Heard::Parcel { .. }
                | Heard::Acct { .. }
                | Heard::AcctDone { .. }
                | Heard::Went { .. }
                | Heard::Ask { .. }
                | Heard::Songs { .. } => unreachable!(),
            },
        })
    }

    fn frame(&self, s: &Value) -> Vec<u8> {
        if let Some(raw) = some(s, "raw") {
            return unhex(&raw);
        }
        let from = text(s, "from");
        let plain = some(s, "text").unwrap_or_else(|| s["say"].to_string());
        let sealed = seal(&some(s, "code").unwrap_or_else(|| self.code.clone()))
            .seal(&some(s, "sealedAs").unwrap_or_else(|| from.clone()), plain.as_bytes());
        let mut f = [&[from.len() as u8], from.as_bytes(), &sealed].concat();
        f.truncate(f.len() - whole(s, "cut", 0));
        f
    }

    fn step(&mut self, s: &Value) -> Value {
        let (now, to) = (self.now, text(s, "to"));
        let way = || self.ways[&text(s, "way")];
        let mut ok = None;
        match &*text(s, "do") {
            "open" => {
                let n = self.ways.len() as u64;
                self.ways.insert(text(s, "way"), n);
                self.hub.opened(n, now);
            }
            "closed" => self.hub.closed(way()),
            "hear" => {
                let f = self.frame(s);
                self.hub.received(way(), &f, now);
            }
            "me" => self.hub.set_me(peer(&s["me"]), now),
            "send" => {
                let o = read(&s["body"]);
                let body = o.entries().iter().fold(Object::new(), |b, (k, v)| b.put(k, v.clone()));
                ok = Some(self.hub.send(&to, &text(s, "kind"), body, now));
            }
            "take" => {
                let watch = s["watch"] != false;
                ok = Some(
                    self.hub
                        .take(&to, &session(&s["s"]), s["back"] == true, &text(s, "hid"), watch, now),
                );
            }
            "got" => ok = Some(self.hub.got(&to, &text(s, "hid"), now)),
            "hand" => ok = Some(self.hub.hand_to(&to, &text(s, "target"), s["done"] == true, now)),
            "state" => ok = Some(self.hub.state(&to, &session(&s["s"]), &Stamp::default(), now)),
            "watch" => ok = Some(self.hub.watch(&to, s["on"] == true, now)),
            "cmd" if s["spotify"] == true => {
                ok = Some(self.hub.cmd_spotify(&to, &text(s, "cmd"), long(s, "arg"), now));
            }
            "cmd" => ok = Some(self.hub.cmd(&to, &text(s, "cmd"), long(s, "arg"), 0, now)),
            "pass" => self.now += long(s, "ms"),
            "tick" => self.hub.tick(now),
            "check" => self.hub.check(&text(s, "id"), long(s, "ms"), now),
            "closeAll" => self.hub.close_all(),
            x => panic!("no such step: {x}"),
        }
        let did: Vec<Value> = self.hub.out().into_iter().filter_map(|o| self.did(o)).collect();
        let mut then = json!({ "did": did, "peers": self.hub.peers().iter().map(peer_json).collect::<Vec<_>>() });
        if let Some(ok) = ok {
            then["ok"] = json!(ok);
        }
        then
    }
}

fn talk(v: &Value) -> Talk {
    Talk {
        hub: Hub::new(&text(v, "id"), seal(&text(v, "code"))),
        id: text(v, "id"),
        code: text(v, "code"),
        now: long(v, "now"),
        ways: BTreeMap::new(),
    }
}

#[test]
fn hub() {
    check_steps("link/hub", talk, Talk::step);
}

/// Not in `golden/`: the old link, which answers from there too, knows no such button (it hears the plain one).
#[test]
fn a_button_for_the_spotify_player_says_so() {
    let mut t = talk(&json!({"id": "aaaaaaaa1", "code": "23456789ABCDEFGHJKLM", "now": 5_000_000}));
    t.step(&json!({"do": "open", "way": "w"}));
    let mut hears = |mid: i64, say: Value| {
        let mut m = json!({"ts": 5_000_000, "mid": mid});
        m.as_object_mut().unwrap().extend(say.as_object().unwrap().clone());
        let then = t.step(&json!({"do": "hear", "way": "w", "from": "bbbbbbbb2", "say": m}));
        then["did"].clone()
    };
    hears(1, json!({"k": "here", "p": {"id": "bbbbbbbb2", "name": "탭"}}));
    assert_eq!(
        hears(2, json!({"k": "cmd", "c": "toggle", "arg": 1, "spotify": true})),
        json!([["cmd", "bbbbbbbb2", "toggle", 1, "spotify"]])
    );
    assert_eq!(
        hears(3, json!({"k": "cmd", "c": "toggle"})),
        json!([["cmd", "bbbbbbbb2", "toggle", 0]])
    );
    let sent = t.step(&json!({"do": "cmd", "to": "bbbbbbbb2", "cmd": "toggle", "arg": 2, "spotify": true}));
    assert_eq!(
        sent["did"],
        json!([["sent", "w", {"k": "cmd", "c": "toggle", "arg": 2, "spotify": true}]])
    );
}
