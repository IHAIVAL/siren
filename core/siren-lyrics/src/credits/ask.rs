//! Asking MusicBrainz: one request at a time in the whole app, the next one [GAP_MS] after the last has ended (its rule is
//! one a second); "busy" and no answer are asked again after a while, and a song that failed is let be for ten minutes.

use super::keep::{Folder, Known};
use super::{SongCredits, pick, read};
use crate::find::{Clock, SongQuery};
use siren_net::{Answer, Http, NetError, Request};
use siren_store::sha1_name;
use siren_text::json::{self, Value};
use siren_text::web::encode;
use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::{Arc, Mutex, MutexGuard};

pub const HOST: &str = "musicbrainz.org";
const API: &str = "https://musicbrainz.org/ws/2";
const CONNECT_MS: u64 = 6000;
const READ_MS: u64 = 10_000;
/// A work with every cover of "Yesterday" is about 2 MB.
const MOST_BYTES: usize = 8 << 20;
pub const GAP_MS: i64 = 1100;
/// Before the second and the third try.
const AGAIN_MS: [i64; 2] = [2000, 4000];
/// No longer than this, whatever the server says.
const LONGEST_MS: i64 = 10_000;
/// A step that failed is not asked again sooner.
const REST_MS: i64 = 10 * 60 * 1000;
/// What is waited for is looked at this often: the song may have changed.
const LOOK_MS: i64 = 100;

const SEARCHED: u32 = 10;
const RECORDING: &str = "artist-credits+isrcs+artist-rels+work-rels+work-level-rels+recording-rels";
const WORK: &str = "recording-rels+artist-credits";

/// The one way out to MusicBrainz: when the last request ended.
pub type Door = Arc<Mutex<i64>>;

/// Waits so many milliseconds.
pub type Sleep = Arc<dyn Fn(i64) + Send + Sync>;

/// Whether the song is no longer wanted.
pub type Stop<'a> = &'a dyn Fn() -> bool;

/// [left]: a step is still to be asked (it failed, or this was only the first part).
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Told {
    pub credits: SongCredits,
    pub left: bool,
}

/// For the self-test: how it went since the app started.
#[derive(Default)]
struct Tally {
    asked: u32,
    busy: u32,
    silent: u32,
    last: String,
}

pub struct Finder {
    pub http: Arc<dyn Http>,
    /// "Siren/26.1227.1".
    pub agent: String,
    folder: Folder,
    door: Door,
    now: Clock,
    sleep: Sleep,
    /// The songs a step of which failed, and when.
    failed: Mutex<HashMap<String, i64>>,
    tally: Mutex<Tally>,
}

/// Why there is no answer to go on with.
enum Lost {
    Failed,
    Stopped,
}

fn hold<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(|e| e.into_inner())
}

fn isrc(q: &SongQuery) -> Option<String> {
    crate::find::apple::isrc(q.isrc.as_deref()?)
}

/// What a song's file must be of.
fn song(q: &SongQuery) -> String {
    format!("{} / {}", q.primary(), q.title)
}

impl Finder {
    pub fn new(
        http: Arc<dyn Http>,
        agent: String,
        folder: Option<PathBuf>,
        door: Door,
        now: Clock,
        sleep: Sleep,
    ) -> Finder {
        Finder {
            http,
            agent,
            folder: Folder(folder),
            door,
            now,
            sleep,
            failed: Mutex::default(),
            tally: Mutex::default(),
        }
    }

    // ---- what is kept

    fn known(&self, q: &SongQuery) -> Option<Known> {
        let now = (self.now)();
        let code = isrc(q);
        let by_code = code.as_ref().and_then(|c| self.folder.get(c, "", now));
        by_code.or_else(|| {
            let k = self.folder.get(&sha1_name(&q.key), &song(q), now)?;
            // (looked for by its name alone and not found: its code may do)
            (!k.none || code.is_none()).then_some(k)
        })
    }

    fn keep(&self, q: &SongQuery, k: &Known) {
        let now = (self.now)();
        match isrc(q) {
            Some(code) => self.folder.put(&code, "", k, now),
            None if !q.key.is_empty() => self.folder.put(&sha1_name(&q.key), &song(q), k, now),
            None => {}
        }
    }

    /// What is kept of the song; nothing is asked. None: nothing yet.
    pub fn kept(&self, q: &SongQuery) -> Option<Told> {
        self.known(q).map(told)
    }

    // ---- asking

    /// Who made the song, and the songs its own recording names: up to four requests where nothing is kept.
    pub fn people(&self, q: &SongQuery, stop: Stop) -> Told {
        self.go(q, stop, false)
    }

    /// The rest too: other artists' versions.
    pub fn all(&self, q: &SongQuery, stop: Stop) -> Told {
        self.go(q, stop, true)
    }

    fn go(&self, q: &SongQuery, stop: Stop, all: bool) -> Told {
        let mut k = self.known(q);
        if k.as_ref().is_some_and(|k| k.done() || !all && k.recordings.is_empty()) {
            return k.map(told).unwrap_or_default();
        }
        // (one song at a time: a second one that asks for the same finds it kept)
        let mut door = hold(&self.door);
        k = self.known(q);
        let resting = hold(&self.failed).get(&q.key).is_some_and(|at| {
            let since = (self.now)() - at;
            (0..REST_MS).contains(&since)
        });
        if !resting {
            let r = self.steps(q, stop, all, &mut k, &mut door);
            let mut failed = hold(&self.failed);
            match r {
                Ok(()) => drop(failed.remove(&q.key)),
                Err(Lost::Failed) => drop(failed.insert(q.key.clone(), (self.now)())),
                Err(Lost::Stopped) => {}
            }
        }
        k.map(told).unwrap_or(Told {
            left: true,
            ..Told::default()
        })
    }

    /// Goes on from where [k] stands, keeping each step that is done.
    fn steps(&self, q: &SongQuery, stop: Stop, all: bool, k: &mut Option<Known>, door: &mut i64) -> Result<(), Lost> {
        let k = match k {
            Some(k) => k,
            None => {
                let recordings = self.find(q, stop, door)?;
                let none = recordings.is_empty();
                self.says(if none { "no such recording" } else { "found" });
                let new = Known {
                    recordings,
                    none,
                    ..Known::default()
                };
                self.keep(q, &new);
                k.insert(new)
            }
        };
        while let Some(id) = k.recordings.first() {
            let o = self.get(&format!("recording/{id}?inc={RECORDING}&fmt=json"), stop, door)?;
            k.read(o.as_ref().map(read::recording).unwrap_or_default());
            self.says(&format!("{} rows", k.credits.rows.len()));
            self.keep(q, k);
        }
        if let Some(id) = k.work.as_ref().filter(|_| all) {
            let o = self.get(&format!("work/{id}?inc={WORK}&fmt=json"), stop, door)?;
            let others = o.map(|o| read::others(&o, &k.title, &k.by, k.cover));
            k.heard(others.unwrap_or_default());
            self.says(&format!("{} versions", k.credits.versions.len()));
            self.keep(q, k);
        }
        Ok(())
    }

    /// The song's recordings: by its ISRC, else by its title and artist.
    fn find(&self, q: &SongQuery, stop: Stop, door: &mut i64) -> Result<Vec<String>, Lost> {
        if let Some(code) = isrc(q) {
            let o = self.get(&format!("isrc/{code}?inc=artist-credits&fmt=json"), stop, door)?;
            let l = o.map(|o| pick::by_isrc(&o, q)).unwrap_or_default();
            if !l.is_empty() {
                return Ok(l);
            }
        }
        // (inside a phrase only these two mean something)
        let words = |s: &str| s.replace(['"', '\\'], " ");
        let (title, artist) = (words(&q.clean()), words(q.primary()));
        if title.trim().is_empty() || artist.trim().is_empty() {
            return Ok(Vec::new());
        }
        let query = encode(&format!("recording:\"{title}\" AND artist:\"{artist}\""));
        let o = self.get(
            &format!("recording?query={query}&limit={SEARCHED}&fmt=json"),
            stop,
            door,
        )?;
        Ok(o.map(|o| pick::by_name(&o, q)).unwrap_or_default())
    }

    /// An answer of the API; None: it is not there (404).
    fn get(&self, path: &str, stop: Stop, door: &mut i64) -> Result<Option<Value>, Lost> {
        let url = format!("{API}/{path}");
        let mut again = AGAIN_MS.iter();
        loop {
            // (a clock that was set back does not hold it up)
            self.wait((*door + GAP_MS - (self.now)()).clamp(0, GAP_MS), stop)?;
            let r = self.send(&url);
            *door = (self.now)();
            let (code, busy) = match &r {
                Ok(a) => (a.code, matches!(a.code, 429 | 503)),
                Err(e) => (0, matches!(e, NetError::Timeout | NetError::Failed(_))),
            };
            {
                let mut t = hold(&self.tally);
                t.asked += 1;
                t.busy += u32::from(busy && code != 0);
                t.silent += u32::from(code == 0);
            }
            match r {
                Ok(a) if a.code == 200 => {
                    let read = json::object(&a.text()).ok();
                    return read.map(Some).ok_or_else(|| self.lost("an answer that cannot be read"));
                }
                Ok(a) if a.code == 404 => return Ok(None),
                r if busy => {
                    let Some(ms) = again.next() else {
                        return Err(self.lost(if code == 0 { "no answer" } else { "busy" }));
                    };
                    let asked = r.ok().and_then(|a| a.header("retry-after")?.trim().parse::<i64>().ok());
                    let ms = asked.map_or(*ms, |s| s.saturating_mul(1000).clamp(0, LONGEST_MS));
                    self.wait(ms, stop)?;
                }
                _ => return Err(self.lost(&format!("answer {code}"))),
            }
        }
    }

    fn send(&self, url: &str) -> Result<Answer, NetError> {
        let mut r = Request::api("GET", url)
            .only(&[HOST])
            .header("User-Agent", &self.agent)
            .header("Accept", "application/json");
        (r.connect_ms, r.read_ms, r.most) = (CONNECT_MS, READ_MS, MOST_BYTES);
        self.http.send(&r)
    }

    fn wait(&self, ms: i64, stop: Stop) -> Result<(), Lost> {
        let mut left = ms;
        loop {
            if stop() {
                return Err(Lost::Stopped);
            }
            if left <= 0 {
                return Ok(());
            }
            (self.sleep)(left.min(LOOK_MS));
            left -= LOOK_MS;
        }
    }

    // ---- the self-test's line

    fn says(&self, what: &str) {
        hold(&self.tally).last = what.into();
    }

    fn lost(&self, why: &str) -> Lost {
        self.says(why);
        Lost::Failed
    }

    /// How often it was asked and how often it was busy, since the app started. No song is named.
    pub fn line(&self) -> String {
        let t = hold(&self.tally);
        if t.asked == 0 {
            return "nothing asked yet".into();
        }
        format!(
            "asked {}, busy {}, no answer {}, last: {}",
            t.asked, t.busy, t.silent, t.last
        )
    }
}

fn told(k: Known) -> Told {
    Told {
        left: !k.done(),
        credits: k.credits,
    }
}
