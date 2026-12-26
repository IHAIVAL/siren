//! What waits for Spotify, sent to one made up here.

use siren_store::Scratch;
use siren_sync::entry::{Entry, LIKED};
use siren_sync::playlists::{Now, Playlists};
use siren_sync::send::{Api, ENOUGH, Refusal, Sent, send};
use siren_sync::sending::Sending;
use siren_text::json::{Object, Value};
use std::sync::Mutex;

/// Refuses what a path holds with a code; a playlist made is "NEW".
#[derive(Default)]
struct Spotify {
    user: Mutex<String>,
    no: Mutex<Vec<(&'static str, i32, &'static str)>>,
    asked: Mutex<Vec<String>>,
}

impl Api for Spotify {
    fn ask(&self, method: &str, path: &str, _: Option<String>) -> Result<Value, Refusal> {
        self.asked.lock().unwrap().push(format!("{method} {path}"));
        match self.no.lock().unwrap().iter().find(|(p, ..)| path.contains(p)) {
            Some((_, code, name)) => Err(Refusal {
                code: *code,
                name: (*name).into(),
            }),
            None => Ok(Object::new().put("id", "NEW").into()),
        }
    }
    fn user(&self) -> String {
        self.user.lock().unwrap().clone()
    }
    fn now(&self) -> i64 {
        5
    }
}

struct App {
    dir: Scratch,
    waiting: Mutex<Sending>,
    lists: Mutex<Playlists>,
    spotify: Spotify,
}

fn now() -> Now {
    Now {
        ms: 1,
        device: "d".into(),
        liked_name: "Likes".into(),
    }
}

fn uri(id: &str) -> String {
    format!("spotify:track:{id}")
}

impl App {
    fn new(name: &str) -> App {
        let dir = Scratch::new(name);
        App {
            waiting: Mutex::new(Sending::open(dir.path(""))),
            lists: Mutex::new(Playlists::open(dir.path(""), &now()).0),
            spotify: Spotify::default(),
            dir,
        }
    }
    fn send(&self) -> Sent {
        send(&self.waiting, &self.lists, &self.spotify)
    }
    fn asked(&self) -> Vec<String> {
        std::mem::take(&mut self.spotify.asked.lock().unwrap())
    }
    fn refuse(&self, no: &[(&'static str, i32, &'static str)]) {
        *self.spotify.no.lock().unwrap() = no.to_vec();
    }
    fn sign_in(&self, user: &str) {
        *self.spotify.user.lock().unwrap() = user.into();
    }
    fn add(&self, target: &str, id: &str) {
        self.waiting.lock().unwrap().added(target, &[uri(id)], 1);
    }
    fn like(&self, id: &str, on: bool) {
        self.waiting.lock().unwrap().liked(&[uri(id)], on, 1);
    }
    /// A shared playlist with one song.
    fn playlist(&self, name: &str) -> String {
        let mut l = self.lists.lock().unwrap();
        let id = l.create(name, "", &now()).id;
        let e = Entry {
            source: "spotify".into(),
            id: "s".into(),
            uri: uri("s"),
            ..Entry::default()
        };
        l.add(&id, vec![e], &now());
        id
    }
    fn waits(&self, target: &str) -> usize {
        self.waiting.lock().unwrap().state().waiting_for(target).len()
    }
    fn copy_of(&self, id: &str) -> Option<String> {
        self.waiting.lock().unwrap().state().copy_of(id).map(str::to_owned)
    }
    fn restart(&mut self) {
        self.waiting = Mutex::new(Sending::open(self.dir.path("")));
    }
}

const ERROR: &str = "ApiError";

#[test]
fn a_playlist_that_is_refused_does_not_keep_the_others_waiting() {
    let mut a = App::new("send-refused");
    a.refuse(&[("/playlists/BAD/", 403, ERROR)]);
    a.add("sp:BAD", "1");
    a.add("sp:GOOD", "2");
    a.like("3", true);
    let s = a.send();
    assert_eq!((s.songs, s.left, &*s.error), (2, 1, "403"));
    assert_eq!((a.waits("sp:BAD"), a.waits("sp:GOOD")), (1, 0));
    // (its song is kept; what comes later does not wait for it, and it is asked about last, once a send)
    a.restart();
    a.asked();
    a.add("sp:GOOD", "4");
    let s = a.send();
    assert_eq!((s.songs, s.left), (1, 1));
    assert_eq!(a.asked(), ["POST /playlists/GOOD/items", "POST /playlists/BAD/items"]);
    // taken again: its song goes
    a.refuse(&[]);
    let s = a.send();
    assert_eq!((s.songs, s.left, &*s.error), (1, 0, ""));
}

#[test]
fn many_songs_for_a_refused_playlist_do_not_send_every_change_at_once() {
    let a = App::new("send-enough");
    a.refuse(&[("/playlists/BAD/", 403, ERROR)]);
    for i in 0..ENOUGH {
        a.add("sp:BAD", &i.to_string());
    }
    assert!(a.waiting.lock().unwrap().is_enough());
    a.send();
    a.like("x", true);
    let w = a.waiting.lock().unwrap();
    assert_eq!(w.state().pending(), ENOUGH + 1, "all of it still waits");
    assert!(!w.is_enough() && !w.is_due(2), "one like is no batch");
    assert!(w.is_due(1 + 60 * 60 * 1000));
}

#[test]
fn a_sign_in_without_the_rights_still_ends_the_send() {
    for (path, code, name) in [
        ("/me/library", 401, ERROR),
        ("/me/library", 403, ERROR),
        ("/playlists/A/", 401, ERROR),
        ("/playlists/A/", 403, "scope"),
    ] {
        let a = App::new("send-scope");
        a.refuse(&[(path, code, name)]);
        a.like("1", true);
        a.add("sp:A", "2");
        a.add("sp:B", "3");
        let s = a.send();
        assert_eq!(s.error, "scope", "{path} {code} {name}");
        assert_eq!(a.waits("sp:B"), 1);
    }
}

#[test]
fn another_account_gets_nothing_that_was_for_the_one_before_which_finds_it_again() {
    let mut a = App::new("send-account");
    a.sign_in("one");
    let p = a.playlist("Mix");
    a.add(&p, "s");
    a.send();
    assert_eq!(a.copy_of(&p).as_deref(), Some("NEW"));
    a.asked();
    a.like("gone", false);
    a.like("new", true);
    a.add("sp:ONES", "1");
    a.add(&p, "2");
    a.sign_in("two");
    a.restart();
    a.send();
    assert_eq!(a.asked(), ["PUT /me/library?uris=spotify%3Atrack%3Anew"]);
    assert_eq!(a.copy_of(&p), None, "the copy is in the other account");
    // (nor by way of a device that is still signed in there)
    a.waiting.lock().unwrap().adopt(&p, "NEW", 1);
    assert_eq!(a.copy_of(&p), None);
    // its own copy, made when a song comes
    a.add(&p, "3");
    a.send();
    assert_eq!(a.asked(), ["POST /me/playlists", "POST /playlists/NEW/items"]);
    // back: what waited goes now, and nothing is made twice
    a.sign_in("one");
    a.restart();
    let s = a.send();
    assert_eq!((s.songs, s.left), (3, 0));
    let mut asked = a.asked();
    asked.sort();
    let took_back = "DELETE /me/library?uris=spotify%3Atrack%3Agone";
    assert_eq!(
        asked,
        [took_back, "POST /playlists/NEW/items", "POST /playlists/ONES/items"]
    );
}

#[test]
fn a_song_liked_again_under_another_account_is_not_taken_back_when_the_first_returns() {
    let a = App::new("send-again");
    a.sign_in("one");
    a.like("x", true);
    a.send();
    a.like("x", false);
    a.sign_in("two");
    a.send();
    a.like("x", true);
    a.send();
    a.asked();
    a.sign_in("one");
    a.send();
    assert!(a.asked().is_empty(), "no take-back");
    assert!(a.lists.lock().unwrap().get(LIKED).is_none());
}
