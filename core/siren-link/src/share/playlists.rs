//! The shared playlists and the app's likes as documents `pl_<id>` ([`merge::Doc`]).
//!
//! As sent, a playlist is the same on every device: the liked songs' name is not sent (each device names them in its own
//! language), nor a photo chosen as the cover (it stays where it is), and a song on a phone is its own device's file. Here
//! another device's file becomes this one's of the same song, or is played from there ([`in_link`]: the one form of such a
//! song, in a playlist, a queue and a session); it is looked for again before every exchange, so a song copied here later
//! turns up.

use super::{Home, Kind};
use siren_match::names::Named;
use siren_play::song::PhoneSong;
use siren_sync::entry::{Entry, LIKED, Playlist, in_link, of_link, of_server};
use siren_sync::merge::{self, Doc};
use siren_sync::playlists::{Playlists, is_photo};
use siren_sync::sending::Sending;
use siren_text::json::Value;
use std::cell::OnceCell;
use std::collections::HashSet;
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};

/// The liked songs' name as sent: a playlist needs one.
const LIKED_NAME: &str = "liked";
/// Another device's file is this one's when their lengths are this near.
const NEAR_MS: i64 = 3_000;

pub(super) struct Lists {
    me: String,
    lists: Arc<Mutex<Playlists>>,
    sending: Arc<Mutex<Sending>>,
    home: Arc<dyn Home>,
    changed: Vec<String>,
}

fn hold<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

fn is_id(s: &str) -> bool {
    (1..=64).contains(&s.len()) && s.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_' || b == b'-')
}

impl Lists {
    pub fn new(me: &str, lists: Arc<Mutex<Playlists>>, sending: Arc<Mutex<Sending>>, home: Arc<dyn Home>) -> Self {
        Self {
            me: me.into(),
            lists,
            sending,
            home,
            changed: Vec::new(),
        }
    }

    fn around(&self) -> Around {
        Around {
            me: self.me.clone(),
            home: self.home.clone(),
            files: OnceCell::new(),
            servers: OnceCell::new(),
            ids: OnceCell::new(),
        }
    }
}

pub(super) const PREFIX: &str = "pl_";

impl Kind for Lists {
    fn prefix(&self) -> &'static str {
        PREFIX
    }

    fn key(&self, doc: &Value) -> Option<String> {
        Some(doc.text("id")).filter(|k| is_id(k))
    }

    fn all(&mut self) -> Vec<String> {
        let mut ids = hold(&self.lists).sync_ids();
        ids.retain(|id| is_id(id));
        ids
    }

    fn changed(&mut self) -> Vec<String> {
        std::mem::take(&mut self.changed)
    }

    fn change(&mut self, key: &str) {
        if is_id(key) && !self.changed.iter().any(|k| k == key) {
            self.changed.push(key.into());
        }
    }

    fn here(&mut self, key: &str) -> Option<Value> {
        let doc = {
            let l = hold(&self.lists);
            Doc {
                id: key.into(),
                playlist: l.get(key).map(|p| sent(p, &self.me)),
                dropped_at: l.dropped_at(key),
                spotify: String::new(),
            }
        };
        if doc.playlist.is_none() && doc.dropped_at == 0 {
            return None;
        }
        let spotify = hold(&self.sending).state().copy_of(key).unwrap_or_default().into();
        Some(Doc { spotify, ..doc }.json())
    }

    fn merge(&self, a: &Value, b: &Value) -> Value {
        match (Doc::from_json(a), Doc::from_json(b)) {
            (None, _) => b.clone(),
            (Some(x), Some(y)) if x.id == y.id => merge::docs(&x, &y).json(),
            _ => a.clone(),
        }
    }

    fn keep(&mut self, key: &str, doc: &Value) -> bool {
        let Some(theirs) = Doc::from_json(doc) else {
            return false;
        };
        let copy = Arc::new(Mutex::new(String::new()));
        let (id, copied, around) = (key.to_owned(), copy.clone(), self.around());
        self.home.edit(Box::new(move |lists, now| {
            let (mine, dropped_at) = (lists.get(&id).cloned(), lists.dropped_at(&id));
            // (a change made here since this playlist was read is kept: put together once more)
            let d = if mine.is_none() && dropped_at == 0 {
                theirs
            } else {
                let mine = Doc {
                    id: id.clone(),
                    playlist: mine.as_ref().map(|p| sent(p, &around.me)),
                    dropped_at,
                    spotify: theirs.spotify.clone(),
                };
                merge::docs(&mine, &theirs)
            };
            if d.playlist.is_some() {
                *hold(&copied) = d.spotify;
            }
            let p = d.playlist.map(|p| around.here(p, mine.as_ref()));
            lists.apply(&id, p, d.dropped_at, now)
        }));
        let copy = std::mem::take(&mut *hold(&copy));
        if !copy.is_empty() && key != LIKED {
            hold(&self.sending).adopt(key, &copy, self.home.now());
        }
        true
    }

    /// Another device's files, and this one's that are not where they were, are looked for again: the library may have been
    /// read since, or a server added.
    fn prepare(&mut self) {
        let around = self.around();
        let ids = hold(&self.lists).sync_ids();
        for id in ids {
            let Some(p) = hold(&self.lists).get(&id).cloned() else {
                continue;
            };
            let look = |e: &Arc<Entry>| {
                let own = || e.dev.is_empty() || e.dev == around.me;
                !e.oid.is_empty()
                    || if e.is_net() {
                        !of_server(&e.id) && e.dev.is_empty() || !around.has(e)
                    } else {
                        e.is_local() && own() && !around.is_there(e)
                    }
            };
            if !p.tracks.iter().any(look) {
                continue;
            }
            let found = around.here(sent(&p, &self.me), Some(&p));
            if found
                .tracks
                .iter()
                .zip(&p.tracks)
                .all(|(a, b)| a.id == b.id && a.uri == b.uri && a.dev == b.dev)
            {
                continue;
            }
            let around = self.around();
            self.home.edit(Box::new(move |lists, now| {
                let p = lists.get(&id).cloned();
                let dropped_at = lists.dropped_at(&id);
                let p = p.map(|p| around.here(sent(&p, &around.me), Some(&p)));
                lists.apply(&id, p, dropped_at, now)
            }));
        }
    }
}

/// `p` as sent: the same on every device.
fn sent(p: &Playlist, me: &str) -> Playlist {
    let tracks = p.tracks.iter().map(|e| {
        if !e.oid.is_empty() {
            Arc::new(Entry {
                id: e.oid.clone(),
                uri: e.ouri.clone(),
                oid: String::new(),
                ouri: String::new(),
                ..Entry::clone(e)
            })
        } else if let Some((dev, id)) = of_link(&e.id).filter(|_| e.is_local()) {
            // (put in while it played from another device's file: that device's song)
            Arc::new(Entry {
                id: id.into(),
                dev: dev.into(),
                ..Entry::clone(e)
            })
        } else if of_server(&e.id) && !e.dev.is_empty() {
            // (a song of a music server is the same one on every device)
            Arc::new(Entry {
                dev: String::new(),
                ..Entry::clone(e)
            })
        } else if e.is_local() && !e.is_net() && e.dev.is_empty() {
            Arc::new(Entry {
                dev: me.into(),
                ..Entry::clone(e)
            })
        } else {
            e.clone()
        }
    });
    Playlist {
        name: if p.id == LIKED {
            LIKED_NAME.into()
        } else {
            p.name.clone()
        },
        cover: if is_photo(&p.cover) {
            String::new()
        } else {
            p.cover.clone()
        },
        tracks: tracks.collect(),
        ..p.clone()
    }
}

/// This device's own files and servers, asked for once.
struct Around {
    me: String,
    home: Arc<dyn Home>,
    files: OnceCell<Vec<PhoneSong>>,
    servers: OnceCell<Vec<String>>,
    /// The files' ids, as the players have them.
    ids: OnceCell<HashSet<String>>,
}

impl Around {
    /// `id`: "net.<server>.<key>".
    fn has_server(&self, id: &str) -> bool {
        let ids = self
            .servers
            .get_or_init(|| self.home.servers().into_iter().map(|s| s.id).collect());
        let server = id.strip_prefix("net.").and_then(|r| r.split('.').next());
        server.is_some_and(|s| ids.iter().any(|i| i == s))
    }

    /// A music server's song whose server is here, or a file in this PC's own folders.
    fn has(&self, e: &Entry) -> bool {
        let own = |f: &PhoneSong| f.net.as_deref() == e.id.strip_prefix("net.") && f.title == e.title;
        self.has_server(&e.id) || !of_server(&e.id) && self.all().iter().any(own)
    }

    fn all(&self) -> &[PhoneSong] {
        self.files.get_or_init(|| self.home.files())
    }

    /// The file `e` names is among this device's (all are taken as there while none was read).
    fn is_there(&self, e: &Entry) -> bool {
        let ids = self
            .ids
            .get_or_init(|| self.all().iter().map(PhoneSong::track_id).collect());
        ids.is_empty() || e.track_id().is_some_and(|id| ids.contains(&id))
    }

    /// This device's file of the song: the title, the first artist and the length. Of several, the one of the same album, then
    /// the one nearest in length (a song and its other versions often share the names).
    fn file(&self, e: &Entry) -> Option<&PhoneSong> {
        let song = Named::new(&e.title, &e.artist);
        let gap = |f: &PhoneSong| {
            if e.duration_ms <= 0 || f.duration_ms <= 0 {
                0
            } else {
                (e.duration_ms - f.duration_ms).abs()
            }
        };
        self.all()
            .iter()
            .filter(|f| f.ytm.is_none() && gap(f) <= NEAR_MS && song.is(&f.title, &f.artist))
            .min_by_key(|f| (f.album != e.album, gap(f)))
    }

    /// `p` as sent made this device's: other devices' files, and its own chosen photo kept.
    fn here(&self, p: Playlist, mine: Option<&Playlist>) -> Playlist {
        let tracks = p.tracks.iter().map(|e| self.row(e)).collect();
        let photo = mine.map(|m| &m.cover).filter(|c| p.cover.is_empty() && is_photo(c));
        Playlist {
            tracks,
            cover: photo.cloned().unwrap_or(p.cover),
            ..p
        }
    }

    fn row(&self, e: &Arc<Entry>) -> Arc<Entry> {
        let mine = !e.is_local() || e.dev.is_empty() || e.dev == self.me;
        let known = if e.is_net() {
            self.has(e)
        } else {
            // (a file of this device's that was put in anew has another number)
            mine && (!e.is_local() || self.is_there(e))
        };
        let of = |dev: &str| {
            Arc::new(Entry {
                dev: dev.into(),
                ..Entry::clone(e)
            })
        };
        let elsewhere = |id: String, uri: String| {
            Arc::new(Entry {
                id,
                uri,
                oid: e.id.clone(),
                ouri: e.uri.clone(),
                ..Entry::clone(e)
            })
        };
        if let Some(f) = (!known).then(|| self.file(e)).flatten() {
            let id = f.track_id();
            return elsewhere(id.split_once(':').map_or("", |(_, i)| i).into(), f.uri.clone());
        }
        if of_server(&e.id) {
            // (without the server the row stays as it is, for when it is there)
            return if e.dev.is_empty() { e.clone() } else { of("") };
        }
        if known && e.is_net() && e.dev.is_empty() {
            // (put in by a Siren that did not say whose folders it is in: only the PC that has the file can)
            return of(&self.me);
        }
        if known || mine {
            return e.clone();
        }
        let (id, uri) = in_link(&e.dev, &e.id);
        elsewhere(id, uri)
    }
}
