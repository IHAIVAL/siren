//! What is known of the Spotify songs 폴백 모드 may have to play from YouTube Music: their names as the lists showed them,
//! which of them Spotify can't play here, and what looking for them on YouTube Music came to. Asked from any thread (every
//! row of a list asks), while a lookup waits for YouTube Music on another.

use crate::resolve::Source;
use siren_match::fallback::{self, Kind, Row};
use siren_match::links::{Links, Sure};
use siren_match::plain::{self, Official, Video};
use siren_text::{is_blank, take};
use std::collections::{BTreeMap, HashMap, HashSet};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};
use std::time::{SystemTime, UNIX_EPOCH};

/// A song not found is looked for again after this long.
pub const MISS_MS: i64 = 10 * 60_000;
/// A search that came without one song row is not asked again for this long.
pub const FAIL_MS: i64 = 60_000;
/// This many of the lists' songs are remembered by name, the ones seen or asked for last.
const KEEP: usize = 4000;
/// A song not taken: this many of the answered rows go to the log.
const NONE_ROWS: usize = 8;

const TRACK: &str = "spotify:track:";

/// A list's Spotify song.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct ListSong {
    pub uri: String,
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
    /// Its picture and album as its list showed them, for 이어서 재생 while a stand-in plays.
    pub art: Option<String>,
    pub album: String,
    pub album_id: String,
    /// False: the list itself says Spotify can't play this song for this account (the web player's "playability", the Web
    /// API's is_playable). Such a song is never asked of Spotify, and is looked up before its turn.
    pub playable: bool,
    /// The list said `playable` in so many words (a row without the field is taken as playable, and says nothing): such a
    /// song is not taken for one Spotify passed over by the order alone.
    pub listed: bool,
}

impl ListSong {
    fn searched(&self) -> fallback::Want {
        fallback::Want {
            title: self.title.clone(),
            artist: self.artist.clone(),
            album: self.album.clone(),
            duration_ms: self.duration_ms,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum RowKind {
    Song,
    Video,
    Album,
    Artist,
    Playlist,
}

impl RowKind {
    fn name(self) -> &'static str {
        match self {
            Self::Song => "SONG",
            Self::Video => "VIDEO",
            Self::Album => "ALBUM",
            Self::Playlist => "PLAYLIST",
            Self::Artist => "ARTIST",
        }
    }
}

/// A row of YouTube Music.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct YtmRow {
    pub kind: RowKind,
    pub id: String,
    pub title: String,
    pub subtitle: String,
    pub artist: String,
    pub album: String,
    pub album_id: String,
    pub artist_id: String,
    pub thumb: String,
    /// 0 when YouTube Music did not say.
    pub duration_ms: i64,
    pub video_type: String,
}

impl YtmRow {
    /// The song `w` as the player's song `id`, found another day: named as its list names it.
    fn known(id: &str, w: &ListSong) -> Self {
        Self {
            kind: RowKind::Song,
            id: id.strip_prefix("ytm:").unwrap_or(id).to_owned(),
            title: w.title.clone(),
            subtitle: String::new(),
            artist: w.artist.clone(),
            album: w.album.clone(),
            album_id: String::new(),
            artist_id: String::new(),
            thumb: w.art.clone().unwrap_or_default(),
            duration_ms: w.duration_ms,
            video_type: String::new(),
        }
    }

    fn playable(&self) -> bool {
        matches!(self.kind, RowKind::Song | RowKind::Video)
    }

    fn row(&self) -> Row {
        Row {
            kind: match self.kind {
                RowKind::Song => Kind::Song,
                RowKind::Video => Kind::Video,
                _ => Kind::Page,
            },
            id: self.id.clone(),
            title: self.title.clone(),
            subtitle: self.subtitle.clone(),
            artist: self.artist.clone(),
            album: self.album.clone(),
            duration_ms: self.duration_ms,
            video_type: self.video_type.clone(),
        }
    }

    fn line(&self) -> String {
        let what = match self
            .video_type
            .strip_prefix("MUSIC_VIDEO_TYPE_")
            .unwrap_or(&self.video_type)
        {
            "" => self.kind.name(),
            t => t,
        };
        format!(
            "{what} '{}' by '{}' {}s{}",
            take(&self.title, 40),
            take(&self.artist, 24),
            self.duration_ms / 1000,
            on_album(&self.album)
        )
    }
}

fn on_album(album: &str) -> String {
    if album.is_empty() {
        String::new()
    } else {
        format!(" on '{}'", take(album, 28))
    }
}

/// A request that failed: what was thrown and what it said.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Failed {
    pub name: String,
    pub message: String,
}

impl Failed {
    fn line(&self, n: usize) -> String {
        format!("{} {}", self.name, take(&self.message, n))
    }
}

pub type Answer = Result<Vec<YtmRow>, Failed>;

/// YouTube Music's searches (they wait for its answer).
pub trait Searches {
    /// The Songs search: songs' own audio, with their albums and lengths.
    fn songs(&self, query: &str) -> Answer;
    /// The plain search: the top result, songs without lengths, music videos.
    fn all(&self, query: &str) -> Answer;
    /// The songs of the albums that may hold it ([`Known::album_tracks`]).
    fn album_songs(&self, w: &ListSong) -> Answer;
    /// Ordinary YouTube's videos for `words` (docs/YT_PLAIN_PLAN.md); None: it is not asked.
    fn videos(&self, _words: &str) -> Option<Result<Vec<Video>, Failed>> {
        None
    }
    /// The channel and the description a video plays with; None: not learnt.
    fn credits(&self, _video: &str) -> Option<(String, String)> {
        None
    }
}

/// [`YtmRow::video_type`] of a video of ordinary YouTube that is no record company's audio: of the song's length, and the
/// artist's own of another length.
const ORDINARY: &str = "ORDINARY_VIDEO";
const ORDINARY_LONGER: &str = "ORDINARY_VIDEO_LONGER";

/// What a stand-in found on ordinary YouTube is, when it is not the recording itself.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Ordinary {
    /// A video of the song as released.
    Video,
    /// The artist's music video, of another length: synced lyrics may be off.
    Longer,
}

/// YouTube Music's albums (they wait for its answer).
pub trait Pages {
    fn albums(&self, query: &str) -> Answer;
    /// An album page's songs.
    fn tracks(&self, album: &str) -> Answer;
}

/// What a lookup came to.
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum Found {
    Song(Box<YtmRow>),
    /// YouTube Music answered and none of its rows surely is the song.
    None,
    /// The search itself failed (no network, YouTube Music refused): not kept, asked again next time.
    Failed,
}

/// What a list says of a Spotify song before it is played.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Ahead {
    /// On Spotify.
    Plays,
    /// Spotify can't and YouTube Music has it: 폴백 모드 will play it.
    StandIn,
    /// Spotify can't and it is being looked for.
    Looking,
    /// Spotify can't and nothing else will: 폴백 모드 off, or YouTube Music does not have it either.
    Cant,
}

/// Who is told of what is found out.
pub trait Listener: Send + Sync {
    /// What is known of a song changed: the rows showing it read again.
    fn changed(&self);
    /// The last lookups and what they came to, for the self test (song names; nothing of the account).
    fn log(&self, line: String);
}

/// The names, the ones used longest ago dropped first.
#[derive(Default)]
struct Names {
    of: HashMap<String, (u64, ListSong)>,
    order: BTreeMap<u64, String>,
    last: u64,
}

impl Names {
    fn use_now(&mut self, uri: &str) -> Option<&mut (u64, ListSong)> {
        let e = self.of.get_mut(uri)?;
        self.order.remove(&e.0);
        self.last += 1;
        e.0 = self.last;
        self.order.insert(self.last, uri.to_owned());
        Some(e)
    }

    fn get(&mut self, uri: &str) -> Option<ListSong> {
        self.use_now(uri).map(|e| e.1.clone())
    }

    fn put(&mut self, w: ListSong) {
        if let Some(e) = self.use_now(&w.uri) {
            e.1 = w;
            return;
        }
        self.last += 1;
        self.order.insert(self.last, w.uri.clone());
        self.of.insert(w.uri.clone(), (self.last, w));
        if self.of.len() > KEEP
            && let Some((_, uri)) = self.order.pop_first()
        {
            self.of.remove(&uri);
        }
    }
}

#[derive(Default)]
struct Notes {
    names: Names,
    /// Songs Spotify passed over or refused on this phone, while the app runs.
    cant_here: HashSet<String>,
    hits: HashMap<String, YtmRow>,
    /// The songs YouTube Music doesn't have that this device does.
    files: HashSet<String>,
    misses: HashMap<String, i64>,
    fails: HashMap<String, i64>,
    /// The player's songs that played in the place of a list's.
    stand_ins: HashSet<String>,
    /// The stand-in playing: the player's id of it, and the list's song it plays for.
    standing_for: Option<(String, String)>,
}

impl Notes {
    fn known(&self, uri: &str, now: i64) -> Option<bool> {
        let within = |l: &HashMap<String, i64>, ms| l.get(uri).is_some_and(|t| now - t < ms);
        if self.hits.contains_key(uri) || self.files.contains(uri) {
            Some(true)
        } else if within(&self.misses, MISS_MS) || within(&self.fails, FAIL_MS) {
            Some(false)
        } else {
            None
        }
    }
}

/// Nobody listens: before the app is there.
struct Deaf;

impl Listener for Deaf {
    fn changed(&self) {}
    fn log(&self, _line: String) {}
}

impl Default for Known {
    fn default() -> Self {
        Self::new(Arc::new(Deaf))
    }
}

/// The player's id of the song at `uri` ("spotify:track:…"); a song of another source is asked for by that id already.
fn id_of(uri: &str) -> String {
    match uri.strip_prefix(TRACK) {
        Some(id) => format!("spotify:{id}"),
        None => uri.to_owned(),
    }
}

/// The day's clock, as the pairs are kept by.
fn today() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map_or(0, |d| d.as_millis() as i64)
}

pub struct Known {
    notes: Mutex<Notes>,
    /// The songs of different sources found to be the same, when the app keeps them.
    links: Mutex<Option<Arc<Mutex<Links>>>>,
    listener: Arc<dyn Listener>,
}

impl Known {
    pub fn new(listener: Arc<dyn Listener>) -> Self {
        Self {
            notes: Mutex::default(),
            links: Mutex::default(),
            listener,
        }
    }

    pub fn keep_links(&self, links: Option<Arc<Mutex<Links>>>) {
        *self.links.lock().unwrap_or_else(PoisonError::into_inner) = links;
    }

    fn links<T>(&self, of: impl FnOnce(&mut Links) -> T) -> Option<T> {
        let links = self.links.lock().unwrap_or_else(PoisonError::into_inner).clone()?;
        let mut links = links.lock().unwrap_or_else(PoisonError::into_inner);
        Some(of(&mut links))
    }

    /// The songs `a` and `b` (the player's ids) are the same.
    pub fn pair(&self, a: &str, b: &str, sure: Sure) {
        self.links(|l| l.put(a, b, sure, today()));
    }

    /// The song `id` as `on` has it, when it was found lately: the player's id there.
    pub fn linked(&self, id: &str, on: Source) -> Option<String> {
        self.links(|l| l.on(id, on.name(), today()).map(str::to_owned))?
    }

    /// `a` and `b` were found to be the same, or the user took them for it.
    pub fn are_linked(&self, a: &str, b: &str) -> bool {
        self.links(|l| l.of(a).iter().any(|x| x.0 == b)).unwrap_or_default()
    }

    /// The user says the song `id` is not the one at `uri`: it is not taken for it again, and another is looked for.
    pub fn reject(&self, uri: &str, id: &str) {
        self.links(|l| l.reject(&id_of(uri), id, today()));
        {
            let n = &mut *self.notes();
            n.hits.remove(uri);
            n.files.remove(uri);
            n.misses.remove(uri);
            n.fails.remove(uri);
        }
        self.listener.changed();
    }

    fn notes(&self) -> MutexGuard<'_, Notes> {
        self.notes.lock().unwrap_or_else(PoisonError::into_inner)
    }

    pub fn log(&self, line: String) {
        self.listener.log(line);
    }

    /// A Spotify song's row was made: its name is kept. `playable`: what the list says of it, None when it says nothing.
    pub fn saw(&self, w: ListSong, playable: Option<bool>) {
        if !w.uri.starts_with(TRACK) || is_blank(&w.title) {
            return;
        }
        let names = &mut self.notes().names;
        let old = names.of.get(&w.uri).map(|e| e.1.clone());
        let mut w = w;
        // (a row with no picture, the player's own song, doesn't take the picture a list gave; a row that does not say
        // whether the song can play leaves what a list said)
        w.playable = playable.or(old.as_ref().map(|o| o.playable)).unwrap_or(true);
        w.listed = playable.is_some() || old.as_ref().is_some_and(|o| o.listed);
        if let Some(o) = old {
            if w.duration_ms <= 0 {
                w.duration_ms = o.duration_ms;
            }
            w.art = w.art.or(o.art);
            if w.album.is_empty() {
                w.album = o.album;
            }
            if w.album_id.is_empty() {
                w.album_id = o.album_id;
            }
        } else {
            w.duration_ms = w.duration_ms.max(0);
        }
        names.put(w);
    }

    pub fn wanted(&self, uri: &str) -> Option<ListSong> {
        self.notes().names.get(uri)
    }

    /// Spotify did not play `uri` on this phone.
    pub fn note_cant(&self, uri: &str) {
        let new = self.notes().cant_here.insert(uri.to_owned());
        if new {
            self.listener.changed();
        }
    }

    /// Spotify can't play `uri`: its list said so for this account, or it was passed over on this phone.
    pub fn unplayable(&self, uri: &str) -> bool {
        let n = &mut *self.notes();
        n.names.get(uri).is_some_and(|w| !w.playable) || n.cant_here.contains(uri)
    }

    /// `on`: 폴백 모드 works.
    pub fn ahead(&self, uri: &str, on: bool, now: i64) -> Ahead {
        if !self.unplayable(uri) {
            return Ahead::Plays;
        }
        match self.known(uri, now) {
            _ if !on => Ahead::Cant,
            Some(true) => Ahead::StandIn,
            Some(false) => Ahead::Cant,
            None => Ahead::Looking,
        }
    }

    /// What an earlier lookup of `uri` came to: true found, false not on YouTube Music (for a while) nor among this device's
    /// music, None not looked up.
    pub fn known(&self, uri: &str, now: i64) -> Option<bool> {
        self.notes().known(uri, now)
    }

    /// The song `uri` is among this device's music.
    pub fn on_phone(&self, uri: &str) {
        let new = self.notes().files.insert(uri.to_owned());
        if new {
            self.listener.changed();
        }
    }

    pub fn hit(&self, uri: &str) -> Option<YtmRow> {
        self.notes().hits.get(uri).cloned()
    }

    // ---- the stand-ins

    /// The player's song `id` plays in the place of the list's song `uri`.
    pub fn stands_in(&self, id: &str, uri: &str) {
        let n = &mut *self.notes();
        n.stand_ins.insert(id.to_owned());
        n.standing_for = Some((id.to_owned(), uri.to_owned()));
    }

    pub fn is_stand_in(&self, id: &str) -> bool {
        self.notes().stand_ins.contains(id)
    }

    /// The list's song the player's song `id` stands in for, when it is the stand-in.
    pub fn stands_for(&self, id: &str) -> Option<String> {
        self.notes()
            .standing_for
            .as_ref()
            .filter(|s| s.0 == id)
            .map(|s| s.1.clone())
    }

    /// The list's song the player's song `id` has stood in for: its names and length are what its lyrics are looked up
    /// with.
    pub fn list_song(&self, id: &str) -> Option<ListSong> {
        let n = &mut *self.notes();
        if !n.stand_ins.contains(id) {
            return None;
        }
        let uri = match &n.standing_for {
            Some((of, uri)) if of == id => uri.clone(),
            _ => {
                let video = id.strip_prefix("ytm:")?;
                n.hits.iter().find(|(_, y)| y.id == video)?.0.clone()
            }
        };
        n.names.get(&uri)
    }

    // ---- looking them up

    /// `w` on YouTube Music (waits for its answer). The plain search is asked only when the songs alone don't have it, and
    /// the albums only then: the phone's search can answer without one song row while the song's album is there and its
    /// page lists the song. What was found is kept, so a song met again starts at once, after a restart too.
    pub fn look_up(&self, w: &ListSong, now: i64, s: &dyn Searches) -> Found {
        {
            let n = self.notes();
            if let Some(y) = n.hits.get(&w.uri) {
                return Found::Song(Box::new(y.clone()));
            }
            if n.misses.get(&w.uri).is_some_and(|t| now - t < MISS_MS) {
                return Found::None;
            }
            if n.fails.get(&w.uri).is_some_and(|t| now - t < FAIL_MS) {
                return Found::Failed;
            }
        }
        let id = id_of(&w.uri);
        if let Some(y) = self.linked(&id, Source::Ytm) {
            self.log(format!("{}{y}, found before", wanted_line(w)));
            return self.found(w, YtmRow::known(&y, w));
        }
        let want = w.searched();
        let q = fallback::query(&want);
        let mut failed: Option<Failed> = None;
        let mut got = |a: Answer| {
            let mut rows = a.unwrap_or_else(|e| {
                failed.get_or_insert(e);
                Vec::new()
            });
            self.links(|l| rows.retain(|y| !l.is_rejected(&id, &format!("ytm:{}", y.id))));
            rows
        };
        let mut rows = got(s.songs(&q));
        let no_songs = rows.is_empty();
        let mut y = pick(&want, &rows);
        let mut via = "";
        if y.is_none() {
            rows.extend(got(s.all(&q)));
            y = pick(&want, &rows);
        }
        if y.is_none() {
            let more = got(s.album_songs(w));
            if !more.is_empty() {
                via = " (from its album's page)";
                y = pick(&want, &more);
                rows.extend(more);
            }
        }
        let Some(y) = y else {
            // (an account that gets songs has some for any title: for those nothing changes)
            if no_songs && failed.is_none() {
                match self.ordinary(w, &id, s) {
                    Some(Ok(Some(y))) => return self.found(w, y),
                    Some(Ok(None)) => {
                        self.notes().misses.insert(w.uri.clone(), now);
                        self.listener.changed();
                        return Found::None;
                    }
                    Some(Err(e)) => failed = Some(e),
                    None => {}
                }
            }
            return self.not_taken(w, now, &rows, failed.as_ref());
        };
        self.log(format!("{}took {}{via}", wanted_line(w), y.line()));
        self.pair(&id, &format!("ytm:{}", y.id), Sure::Name);
        self.found(w, y)
    }

    /// `w` on ordinary YouTube, for an account YouTube Music gives no songs (user 12-27 "아니 비공식으로 가다"): the record
    /// company's audio, asked for by each of the two sentences YouTube writes under it (a search does not always keep to
    /// one: 唱 in the self test of 12-28), then another video of it. None: ordinary YouTube is not asked.
    fn ordinary(&self, w: &ListSong, id: &str, s: &dyn Searches) -> Option<Result<Option<YtmRow>, Failed>> {
        let want = w.searched();
        let q = fallback::query(&want);
        let mut said = Vec::new();
        for words in [plain::official_query(&q), plain::provided_query(&q), q] {
            let mut found = match s.videos(&words)? {
                Ok(found) => found,
                Err(e) => {
                    self.log(format!("{}ordinary YouTube: {}", wanted_line(w), e.line(60)));
                    return Some(Err(e));
                }
            };
            self.links(|l| found.retain(|v| !l.is_rejected(id, &format!("ytm:{}", v.id))));
            said.push(found.len().to_string());
            let official = plain::official(&want, &found).filter(|o| match o {
                Official::Sure(_) => true,
                Official::IfCredited(i) => s
                    .credits(&found[*i].id)
                    .is_some_and(|(by, text)| plain::credited(&want, &by, &text)),
            });
            if let Some(o) = official {
                let y = self.video_row(w, &found[o.at()], "MUSIC_VIDEO_TYPE_ATV");
                self.pair(id, &format!("ytm:{}", y.id), Sure::Name);
                return Some(Ok(Some(y)));
            }
            // (the last search is the one for any video)
            if said.len() == 3
                && let Some(c) = plain::video(&want, &found)
            {
                // (not written down as the same song: anyone's upload, for this run of the app)
                let kind = if c.longer { ORDINARY_LONGER } else { ORDINARY };
                return Some(Ok(Some(self.video_row(w, &found[c.at], kind))));
            }
        }
        self.log(format!(
            "{}ordinary YouTube: none of {} videos",
            wanted_line(w),
            said.join(" + ")
        ));
        Some(Ok(None))
    }

    /// The video `v` as the song `w`, named as its list names it.
    fn video_row(&self, w: &ListSong, v: &Video, kind: &str) -> YtmRow {
        self.log(format!(
            "{}took '{}' by '{}' {}s {kind} (from ordinary YouTube)",
            wanted_line(w),
            take(&v.title, 40),
            take(&v.owner, 24),
            v.seconds
        ));
        YtmRow {
            duration_ms: v.seconds.saturating_mul(1000),
            video_type: kind.into(),
            ..YtmRow::known(&v.id, w)
        }
    }

    /// What the player's song `id` ("ytm:…") is, when it was found on ordinary YouTube and is not the recording itself.
    pub fn ordinary_of(&self, id: &str) -> Option<Ordinary> {
        let video = id.strip_prefix("ytm:")?;
        let n = self.notes();
        match &*n.hits.values().find(|y| y.id == video)?.video_type {
            ORDINARY => Some(Ordinary::Video),
            ORDINARY_LONGER => Some(Ordinary::Longer),
            _ => None,
        }
    }

    fn found(&self, w: &ListSong, y: YtmRow) -> Found {
        self.notes().hits.insert(w.uri.clone(), y.clone());
        self.listener.changed();
        Found::Song(Box::new(y))
    }

    fn not_taken(&self, w: &ListSong, now: i64, rows: &[YtmRow], failed: Option<&Failed>) -> Found {
        // (no row at all is not "YouTube Music has no such song": the search came back empty or without songs)
        if rows.is_empty() || failed.is_some() {
            // (an answer that came, without one row, is not asked again for a minute; a request that failed is, next time)
            if failed.is_none() {
                self.notes().fails.insert(w.uri.clone(), now);
                self.listener.changed();
            }
            let why = failed.map_or(String::new(), |e| format!(": {}", e.line(60)));
            self.log(format!(
                "search gave no song rows for '{}' / '{}'{why}",
                w.title, w.artist
            ));
            return Found::Failed;
        }
        let mut seen = HashSet::new();
        let some: Vec<String> = rows
            .iter()
            .filter(|y| seen.insert(&y.id))
            .take(NONE_ROWS)
            .map(YtmRow::line)
            .collect();
        self.log(format!(
            "{}none of {} rows [{}]",
            wanted_line(w),
            rows.len(),
            some.join("; ")
        ));
        self.notes().misses.insert(w.uri.clone(), now);
        self.listener.changed();
        Found::None
    }

    /// `w`'s song rows read from album pages (waits for them): the albums a search for the song and for its album answers,
    /// those by the song's artist or named as the song or its album, the likeliest three of them opened.
    pub fn album_tracks(&self, w: &ListSong, pages: &dyn Pages) -> Vec<YtmRow> {
        let want = w.searched();
        let mut asked = vec![fallback::query(&want)];
        asked.extend(fallback::album_query(&want).filter(|q| *q != asked[0]));
        let mut albums: Vec<YtmRow> = Vec::new();
        for a in asked.iter().flat_map(|q| pages.albums(q).unwrap_or_default()) {
            if a.kind == RowKind::Album && albums.iter().all(|b| b.id != a.id) {
                albums.push(a);
            }
        }
        let rows: Vec<Row> = albums.iter().map(YtmRow::row).collect();
        let mut out: Vec<YtmRow> = Vec::new();
        let mut opened = Vec::new();
        for a in fallback::albums(&want, &rows).into_iter().map(|i| &albums[i]) {
            let (list, what) = match pages.tracks(&a.id) {
                Ok(l) => {
                    let first: Vec<String> = l
                        .iter()
                        .take(3)
                        .map(|t| {
                            format!(
                                "'{}' by '{}' {}s",
                                take(&t.title, 28),
                                take(&t.artist, 16),
                                t.duration_ms / 1000
                            )
                        })
                        .collect();
                    let to_play = l.iter().filter(|t| t.playable()).count();
                    let what = format!("{} rows, {to_play} to play [{}]", l.len(), first.join("; "));
                    (l, what)
                }
                Err(e) => (Vec::new(), format!("failed: {}", e.line(50))),
            };
            opened.push(format!("'{}' {what}", take(&a.title, 36)));
            for t in list {
                if t.playable() && out.iter().all(|o| o.id != t.id) {
                    out.push(t);
                }
            }
        }
        let opened = if opened.is_empty() {
            "none".into()
        } else {
            opened.join(" | ")
        };
        self.log(format!(
            "album pages for '{}': {} albums answered, opened {opened}",
            w.title,
            albums.len()
        ));
        out
    }

    /// The account behind the searches changed (signed in or out): what was not found is looked for again.
    pub fn forget_misses(&self) {
        {
            let n = &mut *self.notes();
            n.misses.clear();
            n.fails.clear();
        }
        self.listener.changed();
    }

    /// Nothing is kept from the songs and lookups before (tests).
    pub fn forget(&self) {
        self.keep_links(None);
        *self.notes() = Notes::default();
    }
}

fn pick(w: &fallback::Want, found: &[YtmRow]) -> Option<YtmRow> {
    let rows: Vec<Row> = found.iter().map(YtmRow::row).collect();
    fallback::pick(w, &rows).map(|i| found[i].clone())
}

fn wanted_line(w: &ListSong) -> String {
    format!(
        "want '{}' / '{}' {}s{}: ",
        w.title,
        w.artist,
        w.duration_ms / 1000,
        on_album(&w.album)
    )
}

/// A Spotify account that can't play through Siren: the Web API's player needs Premium. Unknown: not said.
pub fn cant_play(product: Option<&str>) -> bool {
    product.is_some_and(|p| !p.is_empty() && p != "premium")
}

/// A refusal that is not about the song asked: the request limit (429), an account without Premium, no player to play on
/// (0). The songs after it go to YouTube Music without asking Spotify first, for a while.
pub fn wholesale(code: i32, reason: &str, message: &str) -> bool {
    let says = |s: &str| siren_text::contains_ignoring_case(s, "premium");
    code == 429 || code == 0 || (code == 403 && (says(reason) || says(message)))
}
