//! Song files sent to another of the user's devices to be kept there. The sender names the songs; the other device fetches
//! the files it has not, one after another over [`crate::lane`], and says how far it is. What was fetched of a file stays
//! until the rest came, so a parcel goes on where it stopped when the two find each other again.

use super::{Desk, Due, Note, Shared, hold, named, new_id};
use crate::find::{is_plain, same_file};
use crate::lane::{About, PIECE, Trouble, What};
use crate::wire::{GAVE, GIVE, NO_GIVE, Peer, Song};
use siren_play::song::PhoneSong;
use siren_sync::entry::{of_link, of_server};
use siren_text::json::{Object, Value};
use siren_text::{is_blank, take, trim};
use std::fs::{self, File};
use std::io::{Seek, SeekFrom, Write};
use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::sync::atomic::{AtomicBool, Ordering::*};
use std::thread;
use std::time::{Duration, Instant};

/// Most songs in one parcel.
pub const PARCEL_MAX: usize = 1000;
/// A device that went away is waited for this long.
pub const BACK_MS: i64 = 10 * 60_000;
/// Left free on the device.
const SPARE: i64 = 300 << 20;
/// A device that is said to be there and does not answer for this long: the song is passed over. (One that left without a
/// word is known to be away before that.)
const PATIENCE: Duration = Duration::from_secs(60);
const PAUSE: Duration = Duration::from_millis(500);
/// How far a file came is told this often at the most.
const TELL: Duration = Duration::from_millis(500);
/// A file bigger than this is no song.
const SONG_MAX: i64 = 4 << 30;
const ART_MAX: i64 = 16 << 20;
const WORDS_MAX: i64 = 512 * 1024;
/// What was half fetched and not asked for again in this time goes.
const OLD: Duration = Duration::from_secs(24 * 3600);
/// The music files a Siren plays.
const AUDIO: [&str; 15] = [
    "mp3", "flac", "m4a", "mp4", "aac", "ogg", "oga", "opus", "wav", "aif", "aiff", "mka", "ape", "wv", "3gp",
];

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ParcelState {
    Going,
    /// The other device is away: it goes on when it is back.
    Waiting,
    Done,
    /// Called off on one of the two.
    Stopped,
    /// The device that keeps them has no room left.
    Full,
    /// The other device did not come back.
    Lost,
}

impl ParcelState {
    pub fn is_over(self) -> bool {
        !matches!(self, Self::Going | Self::Waiting)
    }

    fn name(self) -> &'static str {
        match self {
            Self::Going | Self::Waiting => "going",
            Self::Done => "done",
            Self::Stopped | Self::Lost => "stopped",
            Self::Full => "full",
        }
    }

    fn of(name: &str) -> Self {
        match name {
            "done" => Self::Done,
            "stopped" => Self::Stopped,
            "full" => Self::Full,
            _ => Self::Going,
        }
    }
}

/// Songs on their way to be kept, as the screens show them.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Parcel {
    pub id: String,
    /// The other device.
    pub peer: String,
    pub name: String,
    /// From here to there; false: coming here.
    pub sent: bool,
    pub total: u32,
    /// Kept now, there before, and not to be had.
    pub done: u32,
    pub had: u32,
    pub failed: u32,
    /// The song on its way, and how much of it came.
    pub title: String,
    pub percent: u32,
    pub state: ParcelState,
}

impl Parcel {
    fn through(&self) -> u32 {
        self.done + self.had + self.failed
    }

    fn json(&self) -> Object {
        Object::new()
            .put("g", &*self.id)
            .put("done", i64::from(self.done))
            .put("had", i64::from(self.had))
            .put("failed", i64::from(self.failed))
            .put("title", &*self.title)
            .put("pct", i64::from(self.percent))
            .put("st", self.state.name())
    }
}

/// A whole file to be put among this device's songs.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Kept {
    pub file: PathBuf,
    /// Its file name, safe on every system, and the folders it is to stand in below Siren's own: the artist's and the album's.
    pub name: String,
    pub folders: Vec<String>,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub duration_ms: i64,
    /// The album's picture there, and the words that lie beside the song.
    pub art: Option<Vec<u8>>,
    pub words: Option<String>,
}

pub(super) struct Moving {
    pub shown: Parcel,
    songs: Vec<Song>,
    /// Raised when the thread that fetches them is to end; None: none runs.
    fetching: Option<Arc<AtomicBool>>,
}

/// What the thread that fetches says.
enum Came {
    Song(String),
    Percent(u32),
    Kept,
    Had,
    Failed,
    /// The other device is away.
    Away,
    Full,
}

impl Desk {
    pub(super) fn give(&mut self, to: Peer, songs: Vec<PhoneSong>) {
        let songs: Vec<Song> = songs
            .iter()
            .filter(|s| is_file(s))
            .take(PARCEL_MAX)
            .map(Song::from)
            .collect();
        if songs.is_empty() || self.hub.is_none() {
            self.me.shell.say(Note::HandFailed(to.name));
            return;
        }
        let same = |m: &Moving| m.shown.sent && m.shown.peer == to.id;
        if self
            .parcels
            .iter()
            .any(|m| same(m) && !m.shown.state.is_over() && m.songs == songs)
        {
            return;
        }
        self.parcels.retain(|m| !(same(m) && m.shown.state.is_over()));
        let id = new_id();
        self.add(id.clone(), &to, true, songs);
        self.offer(&id);
        self.wake();
    }

    fn add(&mut self, id: String, peer: &Peer, sent: bool, songs: Vec<Song>) {
        self.parcels.push(Moving {
            shown: Parcel {
                id,
                peer: peer.id.clone(),
                name: peer.name.clone(),
                sent,
                total: songs.len() as u32,
                done: 0,
                had: 0,
                failed: 0,
                title: songs.first().map(|s| s.title.clone()).unwrap_or_default(),
                percent: 0,
                state: ParcelState::Going,
            },
            songs,
            fetching: None,
        });
    }

    fn moving(&mut self, id: &str) -> Option<&mut Moving> {
        self.parcels.iter_mut().find(|m| m.shown.id == id)
    }

    /// The parcel `id`, sent from here, is told to the device that is to keep it (again, after that was away).
    fn offer(&mut self, id: &str) {
        let Some(m) = self.moving(id) else { return };
        let (to, songs) = (m.shown.peer.clone(), m.songs.iter().map(Song::json).collect());
        let body = Object::new().put("g", id).put("songs", Value::Array(songs));
        let told = self.talk(|h, now| h.send(&to, GIVE, body, now)) == Some(true);
        if let Some(m) = self.moving(id) {
            m.shown.state = if told { ParcelState::Going } else { ParcelState::Waiting };
        }
        if !told {
            self.later(Due::ParcelLost, BACK_MS);
        }
    }

    pub(super) fn stop_parcel(&mut self, id: &str) {
        let Some(m) = self.parcels.iter().find(|m| m.shown.id == id) else {
            return;
        };
        if m.shown.state.is_over() {
            self.parcels.retain(|m| m.shown.id != id);
            return;
        }
        let to = m.shown.peer.clone();
        self.over(id, ParcelState::Stopped, false);
        self.talk(|h, now| h.send(&to, NO_GIVE, Object::new().put("g", id), now));
    }

    pub(super) fn parcels_seen(&mut self) {
        self.parcels.retain(|m| !m.shown.state.is_over());
    }

    /// `tell`: the person hears of it.
    fn over(&mut self, id: &str, state: ParcelState, tell: bool) {
        let Some(m) = self.moving(id).filter(|m| !m.shown.state.is_over()) else {
            return;
        };
        m.shown.state = state;
        m.shown.percent = 0;
        if let Some(f) = m.fetching.take() {
            f.store(true, Release);
        }
        let shown = m.shown.clone();
        if tell {
            self.me.shell.say(Note::Parcel(shown));
        }
    }

    /// The link is off: what was on its way ends.
    pub(super) fn parcels_off(&mut self) {
        let all: Vec<String> = self.parcels.iter().map(|m| m.shown.id.clone()).collect();
        for id in all {
            self.over(&id, ParcelState::Stopped, false);
        }
    }

    /// `peer` went away.
    pub(super) fn parcels_wait(&mut self, peer: &str) {
        let mut any = false;
        for m in &mut self.parcels {
            // (what comes from there is found out by the thread that fetches it, which may still get the rest)
            if m.shown.peer == peer && m.shown.sent && m.shown.state == ParcelState::Going {
                m.shown.state = ParcelState::Waiting;
                any = true;
            }
        }
        if any {
            self.later(Due::ParcelLost, BACK_MS);
        }
    }

    /// `peer` is there (again).
    pub(super) fn parcels_go_on(&mut self, peer: &Peer) {
        let of: Vec<(String, bool)> = self
            .parcels
            .iter()
            .filter(|m| m.shown.peer == peer.id && !m.shown.state.is_over())
            .map(|m| (m.shown.id.clone(), m.shown.sent))
            .collect();
        for (id, sent) in of {
            if sent {
                self.offer(&id);
            } else {
                self.fetch(&id);
            }
        }
    }

    /// Those that waited for a device in vain. (One that began to wait after another put this off, for both.)
    pub(super) fn parcels_lost(&mut self) {
        let waiting = |m: &&Moving| m.shown.state == ParcelState::Waiting;
        let all: Vec<String> = self
            .parcels
            .iter()
            .filter(waiting)
            .map(|m| m.shown.id.clone())
            .collect();
        for id in all {
            self.over(&id, ParcelState::Lost, true);
        }
    }

    // ---- what the other device says

    pub(super) fn parcel_heard(&mut self, from: Peer, kind: &str, body: &Value) {
        let id = take(&body.text("g"), 32).to_owned();
        let of = |m: &&mut Moving| m.shown.id == id && m.shown.peer == from.id;
        match kind {
            GIVE => {
                let known = self
                    .parcels
                    .iter()
                    .any(|m| m.shown.id == id && m.shown.peer == from.id && !m.shown.sent);
                if !known {
                    let songs: Vec<Song> = body
                        .array("songs")
                        .unwrap_or_default()
                        .iter()
                        .take(PARCEL_MAX)
                        .filter_map(Song::read)
                        .collect();
                    if id.is_empty() || songs.is_empty() {
                        return;
                    }
                    self.parcels
                        .retain(|m| m.shown.sent || m.shown.peer != from.id || !m.shown.state.is_over());
                    self.add(id.clone(), &from, false, songs);
                    self.wake();
                }
                self.fetch(&id);
                self.tell_sender(&id);
            }
            GAVE => {
                let Some(m) = self.parcels.iter_mut().find(of) else {
                    return;
                };
                let p = &mut m.shown;
                if !p.sent || p.state.is_over() {
                    return;
                }
                let n = |name: &str| u32::try_from(body.long(name, 0)).unwrap_or(0).min(p.total);
                (p.done, p.had, p.failed, p.percent) = (n("done"), n("had"), n("failed"), n_percent(body));
                p.title = take(&body.text("title"), 200).to_owned();
                let state = ParcelState::of(&body.text("st"));
                p.state = ParcelState::Going;
                if state.is_over() {
                    self.over(&id, state, true);
                }
            }
            _ => {
                if self.parcels.iter_mut().any(|m| of(&m)) {
                    self.over(&id, ParcelState::Stopped, true);
                }
            }
        }
    }

    fn tell_sender(&mut self, id: &str) {
        let Some(m) = self.moving(id) else { return };
        let (to, body) = (m.shown.peer.clone(), m.shown.json());
        self.talk(|h, now| h.send(&to, GAVE, body, now));
    }

    // ---- keeping them here

    /// The songs of parcel `id` that are not through yet are fetched, unless that is being done.
    fn fetch(&mut self, id: &str) {
        let me = self.me.clone();
        let Some(m) = self.moving(id) else { return };
        if m.fetching.is_some() || m.shown.state.is_over() {
            return;
        }
        m.shown.state = ParcelState::Going;
        let off = Arc::new(AtomicBool::new(false));
        m.fetching = Some(off.clone());
        let (from, songs) = (
            m.shown.peer.clone(),
            m.songs[(m.shown.through() as usize).min(m.songs.len())..].to_vec(),
        );
        let id = id.to_owned();
        let _ = named("siren-link-keep", move || {
            let _one = hold(&me.fetching);
            let f = Fetch { me: &me, id, from, off };
            f.all(&songs);
        });
    }

    fn came(&mut self, id: &str, off: &Arc<AtomicBool>, what: Came) {
        let Some(m) = self.moving(id) else { return };
        // (of a thread that was told to end)
        if !m.fetching.as_ref().is_some_and(|f| Arc::ptr_eq(f, off)) {
            return;
        }
        let p = &mut m.shown;
        match what {
            Came::Song(title) => (p.title, p.percent) = (title, 0),
            Came::Percent(n) => p.percent = n,
            Came::Kept => p.done += 1,
            Came::Had => p.had += 1,
            Came::Failed => p.failed += 1,
            Came::Away => {
                p.state = ParcelState::Waiting;
                m.fetching = None;
                // (it came back in the meantime: nobody says so again)
                let peer = p.peer.clone();
                if self.me.lanes.is_there(&peer) {
                    self.fetch(id);
                } else {
                    self.later(Due::ParcelLost, BACK_MS);
                }
                return;
            }
            Came::Full => self.over(id, ParcelState::Full, true),
        }
        if self.moving(id).is_some_and(|m| m.shown.through() >= m.shown.total) {
            self.over(id, ParcelState::Done, true);
        }
        self.tell_sender(id);
    }
}

fn n_percent(body: &Value) -> u32 {
    u32::try_from(body.long("pct", 0)).unwrap_or(0).min(100)
}

/// A song file of this device, not one played from a server, from another device or from YouTube Music.
fn is_file(s: &PhoneSong) -> bool {
    let net = s.net.as_ref().map(|n| format!("net.{n}"));
    s.ytm.is_none() && net.is_none_or(|n| !of_server(&n) && of_link(&n).is_none())
}

/// One thread's fetching of a parcel's songs.
struct Fetch<'a> {
    me: &'a Arc<Shared>,
    id: String,
    from: String,
    off: Arc<AtomicBool>,
}

/// Why a song is not kept.
enum Not {
    Failed,
    Away,
    Full,
    Off,
}

impl Fetch<'_> {
    fn say(&self, what: Came) {
        let (id, off) = (self.id.clone(), self.off.clone());
        self.me.post(move |d| d.came(&id, &off, what));
    }

    fn is_off(&self) -> bool {
        self.off.load(Acquire)
    }

    fn all(&self, songs: &[Song]) {
        let Some(dir) = self.me.shell.parts() else {
            return self.say(Came::Full);
        };
        let _ = fs::create_dir_all(&dir);
        tidy(&dir);
        let mut here: Vec<PhoneSong> = self.me.shell.files().into_iter().filter(is_file).collect();
        for s in songs {
            if self.is_off() {
                return;
            }
            self.say(Came::Song(s.title.clone()));
            if same_file(s, &here).is_some() {
                self.say(Came::Had);
                continue;
            }
            match self.one(s, &dir) {
                Ok(song) => {
                    here.push(song);
                    self.say(Came::Kept);
                }
                Err(Not::Failed) => self.say(Came::Failed),
                Err(Not::Away) => return self.say(Came::Away),
                Err(Not::Full) => return self.say(Came::Full),
                Err(Not::Off) => return,
            }
        }
    }

    /// `f` until it works, the device is away, or nothing helps.
    fn asked<T>(&self, mut f: impl FnMut() -> Result<T, Trouble>) -> Result<T, Not> {
        let end = Instant::now() + PATIENCE;
        for n in 1.. {
            match f() {
                Ok(t) => return Ok(t),
                Err(Trouble::None) => return Err(Not::Failed),
                Err(Trouble::Away) => return Err(Not::Away),
                Err(Trouble::Broken(_)) if self.is_off() => return Err(Not::Off),
                Err(Trouble::Broken(_)) if Instant::now() > end => break,
                Err(Trouble::Broken(_)) => thread::sleep(PAUSE * n.min(6)),
            }
        }
        Err(Not::Failed)
    }

    fn one(&self, s: &Song, dir: &Path) -> Result<PhoneSong, Not> {
        let lanes = &self.me.lanes;
        if !is_plain(&s.id) {
            return Err(Not::Failed);
        }
        let stat = || self.asked(|| lanes.stat(&self.from, What::Song, &s.id));
        let about = stat()?;
        let Some(name) = file_name(&about.name, &s.title).filter(|_| (1..=SONG_MAX).contains(&about.size)) else {
            return Err(Not::Failed);
        };
        let part = dir.join(part_name(&self.from, &s.id, &about));
        let have = fs::metadata(&part).map_or(0, |m| m.len() as i64);
        // (fetched first and put among the songs then: on a phone that is a copy)
        if self.me.shell.free() < 2 * about.size - have + SPARE {
            return Err(Not::Full);
        }
        self.file(s, &about, &part)?;
        // (changed there while it was fetched: the pieces are of two files)
        if stat()? != about {
            let _ = fs::remove_file(&part);
            return Err(Not::Failed);
        }
        let whole = |what, most| self.whole(what, &s.id, most);
        let kept = Kept {
            name,
            folders: [&s.artist, &s.album].into_iter().filter_map(|n| safe(n, 80)).collect(),
            title: s.title.clone(),
            artist: s.artist.clone(),
            album: s.album.clone(),
            duration_ms: s.duration_ms,
            art: whole(What::Art, ART_MAX),
            words: whole(What::Words, WORDS_MAX).and_then(|b| String::from_utf8(b).ok()),
            file: part,
        };
        if self.is_off() {
            return Err(Not::Off);
        }
        let done = self.me.shell.keep(&kept);
        let _ = fs::remove_file(&kept.file);
        if !done {
            return Err(Not::Failed);
        }
        Ok(PhoneSong {
            title: s.title.clone(),
            artist: s.artist.clone(),
            duration_ms: s.duration_ms,
            ..PhoneSong::default()
        })
    }

    /// The song's bytes into `part`, on from what is there.
    fn file(&self, s: &Song, about: &About, part: &Path) -> Result<(), Not> {
        let mut out = File::options()
            .create(true)
            .write(true)
            .truncate(false)
            .open(part)
            .map_err(|_| Not::Full)?;
        let mut at = out.seek(SeekFrom::End(0)).map_err(|_| Not::Full)? as i64;
        let mut b = vec![0; PIECE];
        let mut told = Instant::now();
        while at < about.size {
            if self.is_off() {
                return Err(Not::Off);
            }
            let most = b.len().min(usize::try_from(about.size - at).unwrap_or(usize::MAX));
            let n = self.asked(|| self.me.lanes.read(&self.from, What::Song, &s.id, at, &mut b[..most]))?;
            if n == 0 {
                break;
            }
            out.write_all(&b[..n]).map_err(|_| Not::Full)?;
            at += n as i64;
            if told.elapsed() >= TELL {
                told = Instant::now();
                self.say(Came::Percent((at * 100 / about.size) as u32));
            }
        }
        // (shorter or longer than it was said to be: another file)
        if at != about.size {
            drop(out);
            let _ = fs::remove_file(part);
            return Err(Not::Failed);
        }
        out.sync_all().map_err(|_| Not::Full)
    }

    /// What goes with the song, when it is there and small enough; the song is kept without it as well.
    fn whole(&self, what: What, id: &str, most: i64) -> Option<Vec<u8>> {
        let size = self.me.lanes.stat(&self.from, what, id).ok()?.size;
        if !(1..=most).contains(&size) {
            return None;
        }
        let mut b = vec![0; size as usize];
        let mut at = 0;
        while at < b.len() {
            match self.me.lanes.read(&self.from, what, id, at as i64, &mut b[at..]).ok()? {
                0 => return None,
                n => at += n,
            }
        }
        Some(b)
    }
}

const PART: &str = ".part";

fn part_name(from: &str, id: &str, a: &About) -> String {
    format!("{from}-{id}-{}-{}{PART}", a.modified, a.size)
}

/// Half-fetched files nobody went on with.
fn tidy(dir: &Path) {
    let Ok(l) = fs::read_dir(dir) else { return };
    for e in l.flatten() {
        let old = || e.metadata().ok()?.modified().ok()?.elapsed().ok().map(|t| t > OLD);
        if e.file_name().to_string_lossy().ends_with(PART) && old() == Some(true) {
            let _ = fs::remove_file(e.path());
        }
    }
}

/// `name` as one name of a file or folder on any system; None when nothing is left of it.
fn safe(name: &str, most: usize) -> Option<String> {
    /// Windows' own devices.
    const TAKEN: [&str; 6] = ["con", "prn", "aux", "nul", "com", "lpt"];
    let plain: String = name
        .chars()
        .map(|c| {
            if c.is_control() || r#"<>:"/\|?*"#.contains(c) {
                '_'
            } else {
                c
            }
        })
        .collect();
    let plain = take(trim(&plain), most)
        .trim_end_matches(['.', ' '])
        .trim_start_matches('.');
    let first = plain.split('.').next().unwrap_or_default().to_lowercase();
    let first = first.trim_end_matches(|c: char| c.is_ascii_digit());
    match plain {
        p if is_blank(p) => None,
        p if TAKEN.contains(&first) => Some(format!("_{p}")),
        p => Some(p.to_owned()),
    }
}

/// The file name a song is kept under: its own there, or its title when that is none; None when it is no music file.
fn file_name(there: &str, title: &str) -> Option<String> {
    let there = there.rsplit(['/', '\\']).next().unwrap_or_default();
    let (stem, ext) = there.rsplit_once('.')?;
    let ext = ext.to_lowercase();
    if !AUDIO.contains(&&*ext) {
        return None;
    }
    let stem = safe(stem, 120).or_else(|| safe(title, 120))?;
    Some(format!("{stem}.{ext}"))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_kept_file_has_a_name_every_system_takes_and_stays_in_its_folder() {
        let name = |n: &str| file_name(n, "제목");
        assert_eq!(name("01 - Idol.FLAC").as_deref(), Some("01 - Idol.flac"));
        assert_eq!(name("../../etc/a.mp3").as_deref(), Some("a.mp3"));
        assert_eq!(name(r"C:\Windows\b.mp3").as_deref(), Some("b.mp3"));
        assert_eq!(name("What?: \"A/B\".mp3").as_deref(), Some("B_.mp3"));
        assert_eq!(name("...mp3").as_deref(), Some("제목.mp3"));
        assert_eq!(name("CON.mp3").as_deref(), Some("_CON.mp3"));
        assert_eq!(name("com1.x.mp3").as_deref(), Some("_com1.x.mp3"));
        for n in ["setup.exe", "song", "song.mp3.lnk", ""] {
            assert_eq!(name(n), None, "{n}");
        }
        assert_eq!(safe("..", 80), None);
        assert_eq!(safe(" AC/DC. ", 80).as_deref(), Some("AC_DC"));
        assert_eq!(safe("a\n\u{0}b", 80).as_deref(), Some("a__b"));
    }
}
