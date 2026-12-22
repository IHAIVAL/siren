//! 폴백 모드's answers before the move (golden/play).

use siren_golden::{Value, check_steps, json, list, long, text};
use siren_play::list::{Act, Heard, ListFallback, Named, Songs, UP_NEXT_MAX};
use std::cell::{Cell, RefCell};
use std::collections::HashMap;

#[derive(Default)]
struct World {
    now: Cell<i64>,
    songs: RefCell<HashMap<String, Named>>,
    known: RefCell<HashMap<String, Option<bool>>>,
    noted: RefCell<Vec<String>>,
    checks: Cell<i32>,
}

impl World {
    /// `known` / `songs` of the case hold until a step brings others; a null in `known` is "not looked up".
    fn read(&self, v: &Value) {
        for s in v["songs"].as_array().into_iter().flatten() {
            let named = Named {
                title: text(s, "title"),
                artist: text(s, "artist"),
                playable: s["playable"] == true,
                listed: s["listed"] == true,
            };
            self.songs.borrow_mut().insert(text(s, "uri"), named);
        }
        for (k, v) in v["known"].as_object().into_iter().flatten() {
            self.known.borrow_mut().insert(k.clone(), v.as_bool());
        }
    }
}

impl Songs for World {
    fn now(&self) -> i64 {
        self.now.get()
    }
    fn named(&self, uri: &str) -> Option<Named> {
        self.songs.borrow().get(uri).cloned()
    }
    fn known(&self, uri: &str) -> Option<bool> {
        self.known.borrow().get(uri).copied().flatten()
    }
    fn noted(&self, uri: &str) {
        self.noted.borrow_mut().push(uri.into());
    }
    fn say(&self, _: String) {}
    fn check(&self) {
        self.checks.set(self.checks.get() + 1);
    }
}

fn act(a: Option<Act>) -> Value {
    match a {
        None => Value::Null,
        Some(Act::StandIn { index, dir, parked }) => json!({ "standIn": index, "dir": dir, "parked": parked }),
        Some(Act::Spotify { index, dir }) => json!({ "spotify": index, "dir": dir }),
    }
}

struct Player {
    world: World,
    list: ListFallback,
    context: Option<String>,
    uris: Vec<String>,
}

fn step(p: &mut Player, s: &Value) -> Value {
    let (w, l) = (&p.world, &mut p.list);
    let int = |name: &str| long(s, name) as i32;
    let yes = |name: &str| s[name] == true;
    let texts = |name: &str| list(s, name, |u| u.as_str().unwrap().to_owned());
    let some = |name: &str| s[name].as_str().map(str::to_owned);
    w.now.set(long(s, "at"));
    w.read(s);
    w.noted.borrow_mut().clear();
    w.checks.set(0);
    let mut out = json!({});
    match s["do"].as_str().unwrap() {
        "asked" => l.asked(
            some("context"),
            texts("uris"),
            int("index"),
            int("dir"),
            yes("exact"),
            w,
        ),
        "moved" => l.moved(int("dir"), w),
        "clear" => l.clear(),
        "away" => l.away(),
        "standingIn" => l.standing_in(int("index")),
        "spotify" => {
            let heard = Heard {
                uri: text(s, "uri"),
                title: text(s, "title"),
                artist: text(s, "artist"),
                playing: yes("playing"),
                pos_ms: long(s, "posMs"),
                dur_ms: long(s, "durMs"),
                heard_ms: long(s, "heardMs"),
                shuffle: yes("shuffle"),
                repeat_one: yes("repeatOne"),
                context: some("context"),
                up_next: texts("upNext"),
            };
            out["act"] = act(l.spotify(&heard, w));
        }
        "refused" => out["act"] = act(l.refused(yes("wholesale"), w)),
        "from" => out["act"] = act(l.from(int("index"), int("dir"), yes("repeatAll"), yes("always"), w)),
        "notFound" => {
            out["act"] = act(l.not_found(
                int("index"),
                int("dir"),
                yes("parked"),
                yes("repeatAll"),
                yes("always"),
                w,
            ));
        }
        "at" => out["act"] = act(l.at(int("index"), int("dir"), yes("always"), w)),
        "step" => out["act"] = act(l.step(int("dir"), yes("shuffle"), w)),
        "after" => out["uris"] = json!(l.after(int("index"), s["max"].as_u64().map_or(UP_NEXT_MAX, |m| m as usize))),
        "ahead" => out["uris"] = json!(l.ahead(int("from"), s["max"].as_u64().unwrap_or(2) as usize, w)),
        "cant" => out["cant"] = json!(l.cant(&text(s, "uri"), w)),
        what => panic!("no step {what}"),
    }
    let noted = w.noted.borrow();
    if !noted.is_empty() {
        out["noted"] = json!(*noted);
    }
    if w.checks.get() > 0 {
        out["checked"] = json!(w.checks.get());
    }
    out["standIn"] = json!(l.stand_in());
    out["spotifyAt"] = json!(l.spotify_at());
    if l.down(w) {
        out["down"] = json!(true);
    }
    if l.uris() != p.uris || l.context() != p.context.as_deref() {
        p.uris = l.uris().to_vec();
        p.context = l.context().map(str::to_owned);
        out["list"] = json!({ "context": p.context, "uris": p.uris });
    }
    out
}

#[test]
fn list_fallback() {
    let start = |v: &Value| {
        let world = World::default();
        world.read(v);
        Player {
            world,
            list: ListFallback::default(),
            context: None,
            uris: Vec::new(),
        }
    };
    check_steps("play/list-fallback", start, step);
}
