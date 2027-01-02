//! The shared playlist queue's answers before the move (golden/play).

use siren_golden::{Value, check, check_steps, json, long, text, without_empty};
use siren_play::mixed::{Do, Mixed, Note, Saved, World};
use siren_play::state::{Place, PlaceKind, Repeat, State};
use siren_sync::{Entry, Playlist};
use std::cell::RefCell;
use std::collections::{HashMap, HashSet, VecDeque};
use std::sync::Arc;

fn entry(v: &Value) -> Entry {
    let mut e = Entry {
        source: text(v, "source"),
        id: text(v, "id"),
        uri: text(v, "uri"),
        title: text(v, "title"),
        artist: text(v, "artist"),
        album: text(v, "album"),
        art: text(v, "art"),
        isrc: text(v, "isrc"),
        duration_ms: long(v, "durationMs"),
        ..Entry::default()
    };
    if e.source.is_empty() {
        e.source = "spotify".into();
    }
    e
}

/// The world is a case's (or a step's) `world`; a search on Spotify and a question to the user are answered by a later
/// step ("found", "answer", by their place among those asked), and so is a move put off ("later").
#[derive(Default)]
struct Around {
    now: i64,
    draws: RefCell<VecDeque<usize>>,
    gone: HashSet<String>,
    signed_out: bool,
    local_same: HashMap<String, Entry>,
    spotify_same: HashMap<String, Entry>,
    position: i64,
    repeat: Option<Repeat>,
}

impl World for Around {
    fn now(&self) -> i64 {
        self.now
    }
    fn draws(&self, n: usize) -> Vec<usize> {
        let mut left = self.draws.borrow_mut();
        (1..n).map(|_| left.pop_front().expect("a draw")).collect()
    }
    fn local_playable(&self, e: &Entry) -> bool {
        !self.gone.contains(&e.id)
    }
    fn logged_in(&self) -> bool {
        !self.signed_out
    }
    fn find_local(&self, e: &Entry) -> Option<Entry> {
        self.local_same.get(&e.id).cloned()
    }
    fn position(&self) -> i64 {
        self.position
    }
    fn repeat(&self) -> Repeat {
        self.repeat.unwrap_or(Repeat::Off)
    }
}

impl Around {
    fn read(&mut self, w: &Value) {
        let same = |v: &Value| {
            v.as_object()
                .map(|o| o.iter().map(|(k, v)| (k.clone(), entry(v))).collect())
        };
        if let Some(gone) = w["gone"].as_array() {
            self.gone = gone.iter().map(|g| g.as_str().unwrap().to_owned()).collect();
        }
        if let Some(out) = w["signedOut"].as_bool() {
            self.signed_out = out;
        }
        if let Some(s) = same(&w["localSame"]) {
            self.local_same = s;
        }
        if let Some(s) = same(&w["spotifySame"]) {
            self.spotify_same = s;
        }
        if let Some(p) = w["position"].as_i64() {
            self.position = p;
        }
        match w["repeat"].as_str() {
            Some("ONE") => self.repeat = Some(Repeat::One),
            Some("ALL") => self.repeat = Some(Repeat::All),
            Some(_) => self.repeat = Some(Repeat::Off),
            None => {}
        }
    }
}

struct Player {
    playlists: HashMap<String, Playlist>,
    around: Around,
    queue: Mixed,
    searches: Vec<(Arc<Entry>, u32, Option<Entry>)>,
    questions: Vec<(Arc<Entry>, u32, bool)>,
    put_off: Vec<u32>,
    kept: Option<Saved>,
    shown: Vec<String>,
    calls: Vec<Value>,
}

fn place(c: &Place) -> Value {
    assert_eq!(c.kind, PlaceKind::Playlist);
    without_empty(json!({ "kind": "PLAYLIST", "name": c.name, "artUrl": c.art, "uri": c.uri, "count": c.count }))
}

impl Player {
    fn new(v: &Value) -> Player {
        let playlists = v["playlists"].as_array().into_iter().flatten().map(|p| {
            let tracks = p["tracks"]
                .as_array()
                .into_iter()
                .flatten()
                .map(|t| Arc::new(entry(t)))
                .collect();
            let (id, name, cover) = (text(p, "id"), text(p, "name"), text(p, "cover"));
            (
                id.clone(),
                Playlist {
                    id,
                    name,
                    cover,
                    tracks,
                    ..Playlist::default()
                },
            )
        });
        let mut around = Around::default();
        around.read(&v["world"]);
        Player {
            playlists: playlists.collect(),
            around,
            queue: Mixed::default(),
            searches: Vec::new(),
            questions: Vec::new(),
            put_off: Vec::new(),
            kept: None,
            shown: Vec::new(),
            calls: Vec::new(),
        }
    }

    fn act(&mut self, todo: Vec<Do>) {
        for d in todo {
            let call = match d {
                Do::PlayPhone { .. } | Do::PlaySpotify { .. } => {
                    // (every play puts another queue away, as the app's router does)
                    self.queue.dispatching = true;
                    assert!(self.queue.clear().is_empty() && self.queue.is_active());
                    self.queue.dispatching = false;
                    match d {
                        Do::PlayPhone { song: e, .. } => {
                            let how = if e.source == "ytm" { "playYtm" } else { "playLocal" };
                            json!([how, e.id, self.queue.source(), self.queue.name()])
                        }
                        Do::PlaySpotify { uri, from_ms, .. } => json!(["playSpotify", uri, from_ms]),
                        _ => unreachable!(),
                    }
                }
                Do::FindOnSpotify { entry, generation } => {
                    let call = json!(["findOnSpotify", entry.id]);
                    let same = self.around.spotify_same.get(&entry.id).cloned();
                    self.searches.push((entry, generation, same));
                    call
                }
                Do::FindOnYtm { entry, .. } => json!(["findOnYtm", entry.id]),
                Do::Confirm {
                    entry,
                    same,
                    generation,
                    on_spotify,
                } => {
                    let call = json!(["confirm", entry.id, same.id]);
                    self.questions.push((same, generation, on_spotify));
                    call
                }
                Do::Keep(saved) => {
                    self.kept = saved;
                    let what = self
                        .kept
                        .as_ref()
                        .map(|s| json!({ "index": s.index, "slots": s.slots, "shuffle": s.shuffle }));
                    json!(["keep", what])
                }
                Do::ShowPaused(e) => json!(["showPaused", e.id]),
                Do::Say(n) => json!([
                    "say",
                    match n {
                        Note::LoginNeeded => "login_needed",
                        Note::NotFound => "upl_not_found",
                        Note::FromPhone { named: false } => "upl_fallback_local",
                        Note::FromPhone { named: true } => "upl_fallback_local_name",
                        Note::FromSpotify { named: false } => "upl_fallback_spotify",
                        Note::FromSpotify { named: true } => "upl_fallback_spotify_name",
                        Note::FromYtm => "upl_fallback_ytm",
                        Note::OnlySpotify => "queue_only_spotify",
                    }
                ]),
                Do::PassedOver(e) => json!(["passedOver", e.id]),
                Do::Seek(ms) => json!(["seek", ms]),
                Do::Stopped => json!(["stopped"]),
                Do::Changed => json!(["changed"]),
                Do::Later(g) => {
                    self.put_off.push(g);
                    json!(["later"])
                }
                Do::PhoneAfter(l) => json!(["after", l.iter().map(|e| e.id.clone()).collect::<Vec<_>>()]),
                Do::KeepWhole(_) | Do::Look { .. } => unreachable!("a playlist as it is"),
            };
            self.calls.push(call);
        }
    }
}

fn step(p: &mut Player, s: &Value) -> Value {
    p.around.now = long(s, "at");
    p.around.read(&s["world"]);
    let draws = s["draws"]
        .as_array()
        .into_iter()
        .flatten()
        .map(|d| d.as_u64().unwrap() as usize)
        .collect();
    p.around.draws.replace(draws);
    p.calls.clear();
    let mut out = json!({});
    let nth = long(s, "nth") as usize;
    let on = |name: &str| s[name] == true;
    let (q, w) = (&mut p.queue, &p.around);
    let list = || &p.playlists[s["playlist"].as_str().unwrap()];
    let mut answer = |d: Option<Vec<Do>>| {
        out["answer"] = json!(d.is_some());
        d.unwrap_or_default()
    };
    let todo = match s["do"].as_str().unwrap() {
        "play" => q.play(list(), long(s, "start") as i32, on("shuffle"), long(s, "startMs"), w),
        "restore" => answer(q.restore(
            &Saved::decode(&text(s, "saved")).unwrap(),
            list(),
            s["playerOn"].as_str(),
            w,
        )),
        "resume" => answer(q.resume(w)),
        "follow" => q.follow(s["id"].as_str(), on("playing")),
        "setShuffle" => q.set_shuffle(on("on"), w),
        "toggleShuffle" => q.toggle_shuffle(w),
        "jumpTo" => q.jump_to(long(s, "index") as i32, w),
        "next" => q.next(w),
        "prev" => q.prev(w),
        "prevTrack" => q.prev_track(w),
        "ended" => answer(q.ended(w)),
        "spotifyState" => q.spotify_state(&text(s, "id"), on("paused"), long(s, "posMs"), long(s, "durMs"), w),
        "later" => q.song_over(p.put_off[nth], w),
        "found" => {
            let (e, g, same) = p.searches[nth].clone();
            q.found(e, g, same, w)
        }
        "answer" => {
            let (same, g, on_spotify) = p.questions[nth].clone();
            q.answered(same, g, on_spotify, on("yes"), w)
        }
        "clear" => q.clear(),
        "world" => Vec::new(),
        "place" => {
            let shown = q.place().map(|(c, after)| {
                let after: Vec<Value> = after
                    .iter()
                    .map(|t| {
                        without_empty(json!({
                            "id": t.id, "title": t.title, "artist": t.artist, "album": t.album,
                            "durationMs": t.duration_ms, "artUrl": t.art,
                        }))
                    })
                    .collect();
                json!({ "context": place(&c), "upNext": after })
            });
            out["place"] = json!(shown);
            Vec::new()
        }
        "overlay" => {
            let mut track = siren_play::mixed::track(&Entry {
                source: "spotify".into(),
                id: "x".into(),
                ..Entry::default()
            })
            .unwrap();
            track.id = text(s, "track");
            let was = State {
                track: Some(track),
                shuffle: on("shuffle"),
                ..State::default()
            };
            let mut now = was.clone();
            q.overlay(&mut now);
            out["same"] = json!(now == was);
            if now != was {
                out["context"] = place(&now.context);
                out["upNext"] = json!(now.up_next.iter().map(|t| &t.id).collect::<Vec<_>>());
                out["shuffle"] = json!(now.shuffle);
            }
            Vec::new()
        }
        "saved" => {
            out["text"] = json!(p.kept.as_ref().map(Saved::encode));
            Vec::new()
        }
        what => panic!("no step {what}"),
    };
    p.act(todo);
    assert!(p.around.draws.borrow().is_empty(), "draws left");
    if !p.calls.is_empty() {
        out["calls"] = json!(p.calls);
    }
    let q = &p.queue;
    out["active"] = json!(q.is_active());
    if q.waiting() {
        out["waiting"] = json!(true);
    }
    out["index"] = json!(q.index());
    if q.shuffled() {
        out["shuffled"] = json!(true);
    }
    let ids: Vec<String> = q.queue().map(|e| e.id.clone()).collect();
    if ids != p.shown {
        out["queue"] = json!(ids);
        p.shown = ids;
    }
    out
}

#[test]
fn mixed_queue() {
    check_steps("play/mixed-queue", Player::new, step);
}

#[test]
fn mixed_saved() {
    check("play/mixed-saved", |v| {
        json!(v["text"].as_str().and_then(Saved::decode).map(|s| {
            let saved = json!({ "playlistId": s.playlist, "uris": s.uris, "slots": s.slots, "index": s.index, "shuffle": s.shuffle });
            json!({ "saved": without_empty(saved), "again": s.encode() })
        }))
    });
}
