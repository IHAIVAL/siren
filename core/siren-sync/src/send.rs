//! What waits for Spotify ([`crate::sending`]) sent there: likes, then take-backs, then the songs of playlists, written down
//! after every request so that nothing goes twice. It ends at Spotify's wait (429) or at a sign-in without the rights; a
//! playlist that is refused by itself (another account's) is passed over, and whatever else goes wrong keeps the rest for
//! the next time.

use crate::entry::{LIKED, Playlist};
use crate::playlists::Playlists;
use crate::sending::{PICKED, Sending, sendable};
use siren_text::json::{Object, Value};
use siren_text::web::encode;
use std::collections::HashSet;
use std::sync::{Mutex, MutexGuard, PoisonError};

/// Changes that wait are sent once there are this many, or this long after the first (at the app's start and end).
pub const ENOUGH: usize = 20;
const LONG_MS: i64 = 60 * 60 * 1000;
/// Songs in one request.
const LIKES: usize = 40;
const ADDS: usize = 100;
/// Where likes went before `/me/library` (2026), by the uri's beginning.
const OLD_LIBRARY: [(&str, &str); 2] = [("spotify:track:", "/me/tracks"), ("spotify:episode:", "/me/episodes")];

/// Spotify's answer to what the account may not do.
const FORBIDDEN: i32 = 403;
/// A [`Refusal::name`]: the sign-in was not given the rights for it.
pub const SCOPE: &str = "scope";

/// Why a request gave nothing: Spotify's answer (0 none), and what else is known of it.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Refusal {
    pub code: i32,
    pub name: String,
}

impl Refusal {
    fn why(&self) -> String {
        if self.code > 0 {
            self.code.to_string()
        } else {
            self.name.clone()
        }
    }

    /// It ends the whole send.
    fn end(&self) -> Option<&'static str> {
        match self.code {
            429 => Some("429"),
            401 | FORBIDDEN => Some(SCOPE),
            _ => None,
        }
    }
}

/// Spotify's Web API. May take seconds.
pub trait Api {
    fn ask(&self, method: &str, path: &str, body: Option<String>) -> Result<Value, Refusal>;
    /// Who is signed in, "" unknown.
    fn user(&self) -> String;
    /// The wall clock (ms).
    fn now(&self) -> i64;
}

/// What one send did.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Sent {
    pub songs: u64,
    pub left: u64,
    /// Why not all went, "" nothing.
    pub error: String,
}

fn hold<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

impl Sending {
    pub fn is_enough(&self) -> bool {
        self.state().ready() >= ENOUGH
    }

    pub fn is_due(&self, now: i64) -> bool {
        self.is_enough() || self.state().ready() > 0 && now - self.state().since >= LONG_MS
    }
}

/// Once, and again with `force` (the setting was switched back on): every Spotify song already liked in the app, and every
/// playlist with a Spotify song that has no copy there yet, wait to be sent.
pub fn backfill(waiting: &Mutex<Sending>, lists: &Mutex<Playlists>, force: bool, now: i64) {
    let (likes, ids) = {
        let l = hold(lists);
        // (oldest first, so that the newest like ends up on top there too)
        let likes = l
            .get(LIKED)
            .map(|p| p.tracks.iter().rev().map(|e| e.uri.clone()).collect::<Vec<_>>());
        let ids = l.lists().iter().filter(|p| p.id != LIKED && goes(p).next().is_some());
        (likes.unwrap_or_default(), ids.map(|p| p.id.clone()).collect::<Vec<_>>())
    };
    hold(waiting).backfill(&likes, &ids, force, now);
}

fn goes(p: &Playlist) -> impl Iterator<Item = &String> {
    p.tracks.iter().map(|e| &e.uri).filter(|u| sendable(u))
}

/// One at a time.
pub fn send(waiting: &Mutex<Sending>, lists: &Mutex<Playlists>, api: &dyn Api) -> Sent {
    let mut s = Send {
        waiting,
        lists,
        api,
        songs: 0,
        error: String::new(),
    };
    hold(waiting).signed_in(&api.user(), api.now());
    if let Err(end) = s.all() {
        s.error = end;
    }
    let left = hold(waiting).ended(&s.error);
    Sent {
        songs: s.songs as u64,
        left: left as u64,
        error: s.error,
    }
}

struct Send<'a> {
    waiting: &'a Mutex<Sending>,
    lists: &'a Mutex<Playlists>,
    api: &'a dyn Api,
    songs: usize,
    error: String,
}

/// The end of the whole send, or of one part.
enum Failed {
    End(String),
    Part(Refusal),
}

impl From<Refusal> for Failed {
    fn from(r: Refusal) -> Self {
        match r.end() {
            Some(why) => Self::End(why.into()),
            None => Self::Part(r),
        }
    }
}

impl Send<'_> {
    fn waiting(&self) -> MutexGuard<'_, Sending> {
        hold(self.waiting)
    }

    fn note(&mut self, why: String) {
        if self.error.is_empty() {
            self.error = why;
        }
    }

    fn ask(&self, method: &str, path: &str, body: Option<String>) -> Result<Value, Failed> {
        Ok(self.api.ask(method, path, body)?)
    }

    fn all(&mut self) -> Result<(), String> {
        for on in [true, false] {
            // (what the older requests did not take waits for the next send)
            let mut passed: HashSet<String> = HashSet::new();
            loop {
                let part: Vec<String> = {
                    let w = self.waiting();
                    let l = if on { &w.state().like_add } else { &w.state().like_del };
                    l.iter().filter(|u| !passed.contains(*u)).take(LIKES).cloned().collect()
                };
                if part.is_empty() {
                    break;
                }
                let (went, why) = self.like(on, &part).map_err(|f| match f {
                    Failed::End(why) => why,
                    Failed::Part(r) => r.why(),
                })?;
                self.waiting().likes_sent(&went, on, self.api.now());
                self.songs += went.len();
                passed.extend(part.into_iter().filter(|u| !went.contains(u)));
                self.note(why);
            }
        }
        let (refused, targets): (Vec<String>, Vec<String>) = {
            let w = self.waiting();
            let targets = w.state().adds.iter().map(|(t, _)| t.clone());
            targets.partition(|t| w.state().is_refused(t))
        };
        let mut no = None;
        for t in targets.into_iter().chain(refused) {
            match self.fill(&t) {
                Ok(()) => {}
                Err(Failed::End(why)) => return Err(why),
                Err(Failed::Part(r)) if r.code == FORBIDDEN => {
                    self.waiting().target_refused(&t);
                    no = Some(r.why());
                }
                Err(Failed::Part(r)) => {
                    if r.code == 404 {
                        self.waiting().target_gone(&t);
                    }
                    self.note(r.why());
                }
            }
        }
        // (last: what may go better next time is told first)
        self.note(no.unwrap_or_default());
        Ok(())
    }

    /// Likes `uris` or takes them back: those that went, and why the others did not.
    fn like(&self, on: bool, uris: &[String]) -> Result<(Vec<String>, String), Failed> {
        let method = if on { "PUT" } else { "DELETE" };
        let path = format!("/me/library?uris={}", encode(&uris.join(",")));
        let mut why = match self.ask(method, &path, None) {
            Ok(_) => return Ok((uris.to_vec(), String::new())),
            Err(Failed::Part(r)) => r,
            Err(end) => return Err(end),
        };
        let mut went = Vec::new();
        for (kind, path) in OLD_LIBRARY {
            let part: Vec<&String> = uris.iter().filter(|u| u.starts_with(kind)).collect();
            if part.is_empty() {
                continue;
            }
            let ids: Vec<&str> = part.iter().map(|u| &u[kind.len()..]).collect();
            match self.ask(method, &format!("{path}?ids={}", encode(&ids.join(","))), None) {
                Ok(_) => went.extend(part.into_iter().cloned()),
                Err(Failed::Part(r)) => why = r,
                Err(end) => return Err(end),
            }
        }
        if went.is_empty() {
            return Err(Failed::Part(why));
        }
        let why = if went.len() == uris.len() {
            String::new()
        } else {
            why.why()
        };
        Ok((went, why))
    }

    /// The songs waiting for `target` go to its playlist; an app playlist without a copy gets one first.
    fn fill(&mut self, target: &str) -> Result<(), Failed> {
        let picked = target.strip_prefix(PICKED).map(str::to_owned);
        let copy = picked.or_else(|| self.waiting().state().copy_of(target).map(str::to_owned));
        let (id, uris) = match copy {
            Some(id) => (id, self.waiting().state().waiting_for(target).to_vec()),
            None => match self.made(target)? {
                Some(made) => made,
                None => {
                    self.waiting().drop_target(target);
                    return Ok(());
                }
            },
        };
        for part in uris.chunks(ADDS) {
            self.add(&id, part)?;
            self.songs += part.len();
            self.waiting().adds_sent(target, part.len(), self.api.now());
        }
        self.waiting().target_done(target);
        Ok(())
    }

    /// The app playlist `id` made on Spotify, and what goes in it: None when nothing can.
    fn made(&self, id: &str) -> Result<Option<(String, Vec<String>)>, Failed> {
        let (body, uris) = {
            let l = hold(self.lists);
            let Some(p) = l.get(id) else { return Ok(None) };
            let body = Object::new()
                .put("name", &*p.name)
                .put("description", &*p.desc)
                .put("public", false);
            (Value::from(body).written(), goes(p).cloned().collect::<Vec<_>>())
        };
        if uris.is_empty() {
            return Ok(None);
        }
        let made = match self.ask("POST", "/me/playlists", Some(body.clone())) {
            Err(Failed::Part(r)) => {
                let user = self.api.user();
                if user.is_empty() {
                    return Err(Failed::Part(r));
                }
                self.ask("POST", &format!("/users/{}/playlists", encode(&user)), Some(body))
            }
            made => made,
        }?;
        let copy = made.text("id");
        if copy.is_empty() {
            return Err(Failed::Part(Refusal {
                code: 0,
                name: "IllegalStateException".into(),
            }));
        }
        // (all its songs wait for the copy now, so a send cut short goes on from where it stopped)
        self.waiting().copy_made(id, &copy, &uris);
        Ok(Some((copy, uris)))
    }

    /// A song for one playlist: that this one is not to be changed says nothing of the others.
    fn ask_of_one(&self, path: &str, body: String) -> Result<(), Failed> {
        match self.api.ask("POST", path, Some(body)) {
            Err(r) if r.code == FORBIDDEN && r.name != SCOPE => Err(Failed::Part(r)),
            r => Ok(r.map(|_| ())?),
        }
    }

    /// At the end of the Spotify playlist `id`: `/items` (2026), `/tracks` where that is not known.
    fn add(&self, id: &str, uris: &[String]) -> Result<(), Failed> {
        let uris = Value::Array(uris.iter().map(|u| u.as_str().into()).collect());
        let body = Value::from(Object::new().put("uris", uris)).written();
        let path = format!("/playlists/{}", encode(id));
        match self.ask_of_one(&format!("{path}/items"), body.clone()) {
            Err(Failed::Part(r)) if ![404, FORBIDDEN].contains(&r.code) => {
                self.ask_of_one(&format!("{path}/tracks"), body)
            }
            r => r,
        }
    }
}
