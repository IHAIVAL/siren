//! The Kotlin player's answers before the move (golden/play).

use siren_golden::{Map, Value, check, check_steps, json, list, long, text, without_empty};
use siren_play::device_names::resolve;
use siren_play::song::{Kept, PhoneSong, id_list, tokens, ytm_list, ytm_of};
use siren_play::spotify::Device;
use siren_play::spotify_answers::{self, SdkState};
use siren_play::state::{Change, Place, PlaceKind, Repeat, State, Track, on_phone_player};
use siren_play::{
    Curve, Focus, FocusAction, Look, Player, Setting, Settings, Shell, Store, Watcher, focus_action, nameless,
    stand_in_place,
};
use siren_text::json as read;
use std::collections::{BTreeMap, HashMap, HashSet};
use std::sync::{Arc, Mutex, MutexGuard, Weak};

fn song(v: &Value) -> PhoneSong {
    let some = |n: &str| v[n].as_str().map(str::to_owned);
    PhoneSong {
        id: long(v, "id"),
        uri: text(v, "uri"),
        title: text(v, "title"),
        artist: text(v, "artist"),
        album: text(v, "album"),
        album_id: long(v, "albumId"),
        duration_ms: long(v, "durationMs"),
        added: long(v, "added"),
        disc: long(v, "disc") as i32,
        track_no: long(v, "trackNo") as i32,
        album_key: text(v, "albumKey"),
        album_group: some("albumGroup"),
        art: text(v, "art"),
        ytm: some("ytm"),
        ytm_album: text(v, "ytmAlbum"),
        ytm_artist: text(v, "ytmArtist"),
        net: some("net"),
    }
}

fn song_json(s: &PhoneSong) -> Value {
    without_empty(json!({
        "id": s.id, "uri": s.uri, "title": s.title, "artist": s.artist, "album": s.album, "albumId": s.album_id,
        "durationMs": s.duration_ms, "added": s.added, "disc": s.disc, "trackNo": s.track_no, "albumKey": s.album_key,
        "albumGroup": s.album_group, "art": s.art, "ytm": s.ytm, "ytmAlbum": s.ytm_album, "ytmArtist": s.ytm_artist, "net": s.net,
    }))
}

fn kind(k: PlaceKind) -> &'static str {
    match k {
        PlaceKind::Album => "ALBUM",
        PlaceKind::Playlist => "PLAYLIST",
        PlaceKind::Artist => "ARTIST",
        PlaceKind::Autoplay => "AUTOPLAY",
        PlaceKind::Queue => "QUEUE",
        PlaceKind::None => "NONE",
    }
}

fn place(c: &Place) -> Value {
    without_empty(json!({ "kind": kind(c.kind), "name": c.name, "artUrl": c.art, "uri": c.uri, "count": c.count }))
}

fn repeat(r: Repeat) -> &'static str {
    match r {
        Repeat::Off => "OFF",
        Repeat::All => "ALL",
        Repeat::One => "ONE",
    }
}

struct Nobody;
impl Watcher for Nobody {
    fn changed(&self, _: Change) {}
}

/// A fade as it was written down: a crossfade was heard every 40 ms, a pause every 16.
#[derive(Clone, Copy)]
struct Fade {
    curve: Curve,
    from: f32,
    to: f32,
    at: i64,
    ms: i64,
}

impl Fade {
    fn level(&self, now: i64) -> f32 {
        let step = if self.curve == Curve::Smooth { 16 } else { 40 };
        let t = (now - self.at) / step * step;
        if now - self.at >= self.ms || t >= self.ms {
            return self.to;
        }
        let k = t as f32 / self.ms as f32;
        let half = std::f32::consts::FRAC_PI_2;
        let c = match self.curve {
            Curve::Smooth => k * k * (3.0 - 2.0 * k),
            Curve::CrossIn => (k * half).sin(),
            Curve::CrossOut => 1.0 - (k * half).cos(),
        };
        self.from + (self.to - self.from) * c
    }
}

struct Voice {
    id: u64,
    song: PhoneSong,
    from: i64,
    since: i64,
    on: bool,
    gone: bool,
    level: f32,
    fade: Fade,
    next: Option<u64>,
}

#[derive(Default)]
struct World {
    now: i64,
    calls: Vec<Value>,
    draws: Vec<usize>,
    due: Vec<(i64, u64)>,
    slow: bool,
    focus_refused: bool,
    broken: HashSet<String>,
    holds: bool,
    taken: bool,
    has_radio: bool,
    voices: Vec<Voice>,
    asked: Vec<u64>,
    songs: HashMap<String, PhoneSong>,
    library: Vec<String>,
    settings: HashMap<String, Setting>,
    player: Weak<Player>,
}

impl World {
    fn position(&self, v: &Voice) -> i64 {
        if v.on {
            (v.from + self.now - v.since).min(v.song.duration_ms)
        } else {
            v.from
        }
    }

    fn voice(&mut self, id: u64) -> &mut Voice {
        self.voices.iter_mut().find(|v| v.id == id).expect("a voice")
    }

    fn go(&mut self, id: u64) {
        let now = self.now;
        let v = self.voice(id);
        if !v.on {
            (v.since, v.on) = (now, true);
        }
    }

    fn put(&mut self, name: &str, v: &Value) {
        // (the kind is the setting's; only what is asked for matters here)
        let name: &'static str = Box::leak(name.to_owned().into_boxed_str());
        let s = match v {
            Value::Bool(b) => Setting::Flag(name, *b),
            Value::Number(n) => Setting::Int(name, n.as_i64().unwrap() as i32),
            v => Setting::Text(name, v.as_str().map(str::to_owned)),
        };
        self.settings.insert(name.to_owned(), s);
    }
}

struct Phone(Mutex<World>);

impl Phone {
    fn w(&self) -> MutexGuard<'_, World> {
        self.0.lock().unwrap()
    }
    fn call(&self, v: Value) {
        self.w().calls.push(v);
    }
    fn stop(&self, id: u64) {
        let mut w = self.w();
        let at = w.position(w.voices.iter().find(|v| v.id == id).unwrap());
        let v = w.voice(id);
        (v.from, v.on) = (at, false);
    }
}

impl Settings for Phone {
    fn text(&self, name: &str) -> Option<String> {
        match self.w().settings.get(name) {
            Some(Setting::Text(_, t)) => t.clone(),
            _ => None,
        }
    }
    fn flag(&self, name: &str, or: bool) -> bool {
        match self.w().settings.get(name) {
            Some(Setting::Flag(_, b)) => *b,
            _ => or,
        }
    }
    fn int(&self, name: &str, or: i32) -> i32 {
        match self.w().settings.get(name) {
            Some(Setting::Int(_, i)) => *i,
            _ => or,
        }
    }
    fn long(&self, name: &str, or: i64) -> i64 {
        match self.w().settings.get(name) {
            Some(Setting::Long(_, i)) => *i,
            _ => or,
        }
    }
    fn keep(&self, l: Vec<Setting>) {
        let mut w = self.w();
        for s in l {
            let name = match &s {
                Setting::Text(n, _) | Setting::Flag(n, _) | Setting::Int(n, _) | Setting::Long(n, _) => *n,
            };
            w.settings.insert(name.to_owned(), s);
        }
    }
}

impl Shell for Phone {
    fn clock(&self) -> i64 {
        self.w().now
    }
    fn later(&self, ms: i64, token: u64) {
        let mut w = self.w();
        let at = w.now + ms;
        w.due.push((at, token));
    }
    fn draws(&self, n: usize) -> Vec<usize> {
        let mut w = self.w();
        w.draws.drain(..n.saturating_sub(1)).collect()
    }
    fn open(&self, id: u64, song: &PhoneSong) -> bool {
        self.call(json!(["open", song.uri]));
        let mut w = self.w();
        if w.broken.contains(&song.uri) {
            return false;
        }
        let fade = Fade {
            curve: Curve::Smooth,
            from: 1.0,
            to: 1.0,
            at: 0,
            ms: 0,
        };
        w.voices.push(Voice {
            id,
            song: song.clone(),
            from: 0,
            since: 0,
            on: false,
            gone: false,
            level: 1.0,
            fade,
            next: None,
        });
        true
    }
    fn prepare(&self, id: u64, seek_to: i64, _play: bool) {
        let (slow, p) = {
            let mut w = self.w();
            w.voice(id).from = seek_to;
            (w.slow, w.player.upgrade())
        };
        if !slow {
            p.unwrap().prepared(id);
        }
    }
    fn start(&self, id: u64) {
        let mut w = self.w();
        let v = w.voices.iter().find(|v| v.id == id).unwrap();
        let c = json!(["start", v.song.uri, w.position(v)]);
        w.calls.push(c);
        w.go(id);
    }
    fn pause(&self, id: u64) {
        let uri = self.w().voice(id).song.uri.clone();
        self.call(json!(["pause", uri]));
        self.stop(id);
    }
    fn seek(&self, id: u64, ms: i64) {
        let mut w = self.w();
        let now = w.now;
        let v = w.voice(id);
        (v.from, v.since) = (ms, now);
        let c = json!(["seek", v.song.uri, ms]);
        w.calls.push(c);
    }
    fn level(&self, id: u64, _uri: &str, level: f32) {
        self.w().voice(id).level = level;
    }
    fn fade(&self, id: u64, curve: Curve, from: Option<f32>, to: f32, ms: i32) {
        let mut w = self.w();
        let now = w.now;
        let v = w.voice(id);
        let from = from.unwrap_or_else(|| v.fade.level(now));
        v.fade = Fade {
            curve,
            from,
            to,
            at: now,
            ms: ms.into(),
        };
    }
    fn follow(&self, id: u64, next: Option<u64>) -> bool {
        let mut w = self.w();
        w.voice(id).next = next;
        let uri = next.map(|n| w.voice(n).song.uri.clone());
        w.calls.push(json!(["follow", uri]));
        true
    }
    fn release(&self, id: u64) {
        self.stop(id);
        let mut w = self.w();
        let v = w.voice(id);
        v.gone = true;
        let c = json!(["release", v.song.uri]);
        w.calls.push(c);
    }
    fn look(&self, id: u64) -> Look {
        let w = self.w();
        let v = w.voices.iter().find(|v| v.id == id).unwrap();
        Look {
            playing: v.on,
            position_ms: w.position(v),
            duration_ms: v.song.duration_ms,
        }
    }
    fn request_focus(&self) -> bool {
        self.call(json!(["requestFocus"]));
        !self.w().focus_refused
    }
    fn abandon_focus(&self) {
        self.call(json!(["abandonFocus"]));
    }
    fn read_gains(&self, _: &str, _: bool) {}
    fn read_quality(&self, _: &PhoneSong) {}
    fn forget_stream(&self, _: &str) {}
    fn playable(&self, _: &PhoneSong) -> bool {
        true
    }
    fn library_size(&self) -> usize {
        self.w().library.len()
    }
    fn library(&self) -> Vec<PhoneSong> {
        let w = self.w();
        w.library.iter().map(|u| w.songs[u].clone()).collect()
    }
    fn find(&self, files: Vec<i64>, _: Vec<String>) -> Vec<PhoneSong> {
        self.library().into_iter().filter(|s| files.contains(&s.id)).collect()
    }
    fn ask_radio(&self, seed: &PhoneSong, cont: Option<String>, ticket: u64) {
        self.call(json!(["radio", seed.uri, cont]));
        self.w().asked.push(ticket);
    }
    fn has_radio(&self) -> bool {
        self.w().has_radio
    }
    fn take_over(&self) {
        self.call(json!(["takeOver"]));
    }
    fn say_failed(&self) {
        self.call(json!(["sayFailed"]));
    }
    fn say_held(&self) {
        self.call(json!(["sayHeld"]));
    }
    fn say_unreachable(&self, _: Option<&PhoneSong>) {}
    fn ahead(&self, _: &PhoneSong, _: Option<&PhoneSong>, _: Vec<String>) {}
    fn art_changed(&self, _: &PhoneSong) {}
    fn holds_next(&self) -> bool {
        self.w().holds
    }
    fn foreign(&self) -> bool {
        self.w().taken
    }
    fn end_of_song(&self) -> bool {
        std::mem::take(&mut self.w().holds)
    }
    fn ended(&self) -> bool {
        let taken = self.w().taken;
        if taken {
            self.call(json!(["endedToSharedPlaylist"]));
        }
        taken
    }
}

struct Case {
    phone: Arc<Phone>,
    store: Arc<Store>,
    player: Arc<Player>,
}

impl Case {
    fn of(start: &Value) -> Case {
        let mut w = World {
            has_radio: start["radio"] == true,
            library: list(start, "library", |u| u.as_str().unwrap().to_owned()),
            ..World::default()
        };
        for s in list(start, "songs", song) {
            w.songs.insert(s.uri.clone(), s);
        }
        let phone = Arc::new(Phone(Mutex::new(w)));
        let (store, player) = Self::player(&phone);
        let c = Case { phone, store, player };
        c.world(start);
        c
    }

    fn player(phone: &Arc<Phone>) -> (Arc<Store>, Arc<Player>) {
        let store = Arc::new(Store::new(State::default(), Arc::new(Nobody)));
        let player = Arc::new(Player::new(phone.clone(), store.clone()));
        phone.w().player = Arc::downgrade(&player);
        (store, player)
    }

    fn world(&self, o: &Value) {
        let mut w = self.phone.w();
        if let Some(p) = o["prefs"].as_object() {
            p.iter().for_each(|(k, v)| w.put(k, v));
        }
        let on = |n: &str| o[n].as_bool();
        w.slow = on("slow").unwrap_or(w.slow);
        w.focus_refused = on("focusRefused").unwrap_or(w.focus_refused);
        w.holds = on("sleepAtEnd").unwrap_or(w.holds);
        w.taken = on("sharedPlaylist").unwrap_or(w.taken);
        if o["broken"].is_array() {
            w.broken = list(o, "broken", |u| u.as_str().unwrap().to_owned())
                .into_iter()
                .collect();
        }
    }

    fn go_on(&self, until: i64) {
        loop {
            let token = {
                let mut w = self.phone.w();
                let next = w.due.iter().enumerate().filter(|(_, d)| d.0 <= until);
                let Some((i, _)) = next.min_by_key(|(i, d)| (d.0, *i)) else {
                    w.now = until;
                    return;
                };
                let (at, token) = w.due.remove(i);
                w.now = w.now.max(at);
                token
            };
            self.player.due(token);
        }
    }

    fn voice(&self, uri: &str) -> u64 {
        let w = self.phone.w();
        w.voices
            .iter()
            .rev()
            .find(|v| v.song.uri == uri && !v.gone)
            .expect("a voice")
            .id
    }

    fn step(&mut self, s: &Value) -> Value {
        {
            let mut w = self.phone.w();
            w.draws = list(s, "draws", |d| d.as_u64().unwrap() as usize);
            w.calls.clear();
        }
        self.go_on(long(s, "at"));
        self.world(s);
        let songs = |n: &str| list(s, n, |u| self.phone.w().songs[u.as_str().unwrap()].clone());
        let one = || self.phone.w().songs[&text(s, "song")].clone();
        let (p, index) = (&self.player, long(s, "index") as i32);
        let mut out = Map::new();
        match s["do"].as_str().unwrap() {
            "play" => {
                let l = songs("list").into_iter().map(Arc::new).collect();
                let (key, title) = (s["key"].as_str().map(str::to_owned), text(s, "title"));
                let shuffled = s["shuffle"] == true;
                p.run(move |b| b.phone_play(l, index, key.as_deref(), &title, shuffled));
            }
            "playRadio" => {
                let (seed, name) = (Arc::new(one()), text(s, "name"));
                p.run(move |b| b.phone_play_radio(seed, &name));
            }
            "playNext" => {
                out.insert("answer".into(), json!(p.phone_owns()));
                let song = Arc::new(one());
                p.run(move |b| b.phone_play_next(song));
            }
            "next" => p.run(|b| b.phone_next()),
            "previous" => p.run(|b| b.phone_previous()),
            "prevTrack" => p.run(|b| b.phone_previous_track()),
            "toggle" => p.run(|b| b.phone_toggle()),
            "seek" => {
                let ms = long(s, "ms");
                p.run(move |b| b.phone_seek(ms));
            }
            "jumpUpNext" => p.run(move |b| b.phone_jump(index)),
            "toggleShuffle" => p.run(|b| b.phone_toggle_shuffle()),
            "cycleRepeat" => p.run(|b| b.phone_cycle_repeat()),
            "focus" => {
                let change = focus(s);
                p.run(move |b| b.phone_focus(change));
            }
            "unplugged" => p.run(|b| b.phone_unplugged()),
            "stopForOther" => p.run(|b| b.phone_stop_for_other()),
            "settings" => p.run(|b| b.phone_sound_changed()),
            "level" => {
                let k = s["level"].as_f64().unwrap() as f32;
                p.run(move |b| b.phone_level(k));
            }
            "neighbor" | "wait" => {}
            "ready" => p.prepared(self.voice(&text(s, "song"))),
            "ended" => {
                let id = self.voice(&text(s, "song"));
                {
                    let mut w = self.phone.w();
                    let now = w.now;
                    let v = w.voice(id);
                    v.from = s["posMs"].as_i64().unwrap_or(v.song.duration_ms);
                    (v.since, v.on) = (now, false);
                    if let Some(n) = v.next {
                        w.go(n);
                    }
                }
                p.completed(id);
            }
            "broke" => {
                let id = self.voice(&text(s, "song"));
                self.phone.stop(id);
                p.failed(id);
            }
            "silent" => self.phone.stop(self.voice(&text(s, "song"))),
            "radioAnswer" => {
                let ticket = self.phone.w().asked[long(s, "nth") as usize];
                p.radio(ticket, songs("list"), s["page"].as_str().map(str::to_owned));
            }
            "restart" => {
                {
                    let mut w = self.phone.w();
                    w.voices.clear();
                    w.due.clear();
                    w.asked.clear();
                }
                (self.store, self.player) = Self::player(&self.phone);
                self.player.run(|b| b.phone_restore());
            }
            other => panic!("no step {other}"),
        }
        let mut w = self.phone.w();
        assert!(w.draws.is_empty(), "draws left");
        let mut put = |n: &str, v: Value| drop(out.insert(n.to_owned(), v));
        let calls = std::mem::take(&mut w.calls);
        if !calls.is_empty() {
            put("calls", json!(calls));
        }
        let st = self.store.get();
        put("song", json!(st.track.as_ref().map(|t| &t.id)));
        put("playing", json!(st.playback.playing));
        put("positionMs", json!(st.playback.position_at(w.now)));
        put("upNext", json!(st.up_next.iter().map(|t| &t.id).collect::<Vec<_>>()));
        put("from", place(&st.context));
        if st.shuffle {
            put("shuffle", json!(true));
        }
        if st.repeat != Repeat::Off {
            put("repeat", json!(repeat(st.repeat)));
        }
        if !self.player.phone_owns() {
            put("owns", json!(false));
        }
        if self.player.resumes_on_gain() {
            put("resumeOnGain", json!(true));
        }
        // (the gains over the level are Kotlin's: of them only the balance is in these cases)
        let balance = match w.settings.get("bp_balance") {
            Some(Setting::Int(_, b)) => f64::from(*b) / 100.0,
            _ => 0.0,
        };
        let heard = |v: &Voice| {
            let k = f64::from(v.level * v.fade.level(w.now));
            json!([
                v.song.uri,
                w.position(v),
                k * (1.0 - balance.max(0.0)),
                k * (1.0 + balance.min(0.0))
            ])
        };
        let on: Vec<_> = w.voices.iter().filter(|v| v.on).map(heard).collect();
        if !on.is_empty() {
            put("sounding", json!(on));
        }
        Value::Object(out)
    }
}

fn focus(s: &Value) -> Focus {
    match s["change"].as_str().unwrap() {
        "GAIN" => Focus::Gain,
        "LOSS" => Focus::Loss,
        "LOSS_TRANSIENT" => Focus::LossTransient,
        _ => Focus::Other,
    }
}

#[test]
fn local_queue() {
    check_steps("play/local-queue", Case::of, Case::step);
}

#[test]
fn local_saved() {
    check("play/local-saved", |o| {
        let library = list(o, "library", song);
        let ytm = ytm_of(o["ytm"].as_str());
        let find = |t: &Kept| match t {
            Kept::File(i) => library.iter().find(|s| s.id == *i).cloned().map(Arc::new),
            Kept::Ytm(v) => ytm.get(v).map(|s| s.0.clone()),
            Kept::Net(_) => None,
        };
        let l: Vec<_> = tokens(o["ids"].as_str()).iter().filter_map(find).collect();
        let auto = ytm.iter().filter(|(_, s)| s.1).map(|(v, _)| v.clone()).collect();
        let sorted: BTreeMap<_, _> = ytm
            .iter()
            .map(|(v, (s, auto))| (v, json!({ "song": song_json(s), "auto": auto })))
            .collect();
        json!({ "songs": l.iter().map(|s| &s.uri).collect::<Vec<_>>(), "ytm": sorted,
            "ids": id_list(&l, long(o, "from").max(0) as usize), "ytmAgain": ytm_list(&l, &auto) })
    });
}

#[test]
fn focus_changes() {
    check("play/focus", |o| {
        let on = |n: &str| o[n] == true;
        let a = focus_action(focus(o), on("playing"), on("pausedByFocus"), on("resumeOn"));
        json!(a.map(|a| if a == FocusAction::Pause { "pause" } else { "resume" }))
    });
}

#[test]
fn repeat_next() {
    check("play/repeat-next", |o| {
        let was = [Repeat::Off, Repeat::All, Repeat::One]
            .into_iter()
            .find(|r| repeat(*r) == text(o, "repeat"));
        json!(repeat(was.unwrap().next()))
    });
}

#[test]
fn place_of_a_stand_in() {
    check("play/stand-in-place", |o| {
        let known = list(o, "known", |p| Place {
            kind: [
                PlaceKind::Playlist,
                PlaceKind::Album,
                PlaceKind::Artist,
                PlaceKind::Autoplay,
                PlaceKind::Queue,
            ]
            .into_iter()
            .find(|k| kind(*k) == text(p, "kind"))
            .unwrap_or(PlaceKind::None),
            name: text(p, "name"),
            art: p["artUrl"].as_str().map(str::to_owned),
            uri: p["uri"].as_str().map(str::to_owned),
            count: long(p, "count") as i32,
        });
        let p = stand_in_place(o["uri"].as_str(), long(o, "count") as i32, &known);
        json!({ "place": place(&p), "nameless": nameless(&p) })
    });
}

// ---- Spotify's answers

fn answer(c: &Value) -> read::Value {
    read::read(&c["json"].to_string()).unwrap()
}

fn track(t: &Track) -> Value {
    without_empty(json!({
        "id": t.id, "title": t.title, "artist": t.artist, "album": t.album, "durationMs": t.duration_ms, "artUrl": t.art,
        "albumId": t.album_id, "artistId": t.artist_id,
    }))
}

fn sdk_state(s: &SdkState) -> Value {
    let images: Vec<_> = s.images.iter().map(|i| json!([i.url, i.width])).collect();
    let next: Vec<_> = s.next.iter().map(sdk_state).collect();
    without_empty(json!({
        "paused": s.paused, "positionMs": s.position_ms, "durationMs": s.duration_ms, "shuffle": s.shuffle,
        "repeatMode": s.repeat_mode, "contextUri": s.context_uri, "trackId": s.track_id, "trackUri": s.track_uri,
        "name": s.name, "album": s.album, "albumUri": s.album_uri, "artists": s.artists, "artistUris": s.artist_uris,
        "images": images, "next": next,
    }))
}

#[test]
fn what_spotify_says_is_playing() {
    check("sources/spotify-player", |c| {
        let Some(p) = spotify_answers::player(&answer(c), false) else {
            return Value::Null;
        };
        let mut o = without_empty(json!({
            "track": p.track.as_ref().map(track), "playing": p.playing, "positionMs": p.position_ms, "shuffle": p.shuffle,
            "contextUri": p.context_uri,
        }));
        o["repeat"] = repeat(p.repeat).into();
        if let Some(d) = p.device {
            o["device"] = without_empty(json!({
                "id": d.id, "name": d.name, "type": d.kind, "active": d.active, "restricted": d.restricted,
                "volume": d.volume,
            }));
        }
        o
    });
    check("sources/spotify-queue", |c| {
        spotify_answers::queue(&answer(c)).iter().map(track).collect()
    });
    check("sources/spotify-sdk", |c| {
        let Some(s) = SdkState::parse(&text(c, "text")) else {
            return Value::Null;
        };
        json!({ "state": sdk_state(&s), "track": s.track().as_ref().map(track) })
    });
    check("sources/spotify-devices", |c| {
        let of = |d: &Value| Device {
            id: text(d, "id"),
            name: text(d, "name"),
            kind: text(d, "type"),
            active: d["active"] == true,
            restricted: false,
            volume: -1,
        };
        let own = c["ownId"].as_str();
        let shown = |d: &Device| spotify_answers::is_shown(d, own, &text(c, "ownName"));
        let all = list(c, "devices", of);
        all.into_iter().filter(shown).map(|d| d.id).collect()
    });
}

#[test]
fn products_names() {
    for (raw, maker, korean, name) in [
        ("SM-F956N", "", false, "Galaxy Z Fold6"),
        ("SM-F956N", "", true, "갤럭시 Z 폴드6"),
        ("Samsung SM-S948N", "", false, "Galaxy S26 Ultra"),
        ("16Z90S-G.AA7BK", "", false, "LG gram 16"),
        ("UX3405MA", "", false, "ASUS Zenbook"),
        ("SM-X999", "samsung", false, "Samsung SM-X999"),
        ("Living room TV", "", false, "Living room TV"),
        ("Galaxy Book6 Ultra - PVAL", "", true, "갤럭시 북6 울트라"),
        ("unknown", "", false, ""),
    ] {
        assert_eq!(resolve(raw, maker, korean), name);
    }
}

#[test]
fn whose_song_it_is() {
    assert!(on_phone_player("local:1") && on_phone_player("ytm:abc") && !on_phone_player("spotify:x"));
}
