//! The app's own play history, by song and month (files/recap_v1.json), and Spotify's own history brought in beside it
//! (files/recap_spotify.json). Everything that reads Spotify's plays reads both; where a song's month is in both, the
//! larger count only (the plays Siren counted are in Spotify's history as well). Spotify's short history names its songs by
//! artist and title only: they are the app's own Spotify songs of that name ([`Names`]).
//!
//! Months are "yyyy-MM" in the phone's own time zone: the caller gives them.

use siren_store::Kept;
use siren_text::json::{Object, Value};
use std::cmp::Reverse;
use std::collections::{HashMap, HashSet};
use std::path::PathBuf;
use std::sync::Arc;

pub const FILE: &str = "recap_v1.json";
pub const IMPORT_FILE: &str = "recap_spotify.json";
/// The most song-months kept; beyond it the [KEEP] played last stay.
const MAX: usize = 6000;
const KEEP: usize = 5000;
/// A play counts from this long (Spotify's own count of a stream); every play's time adds to the time listened.
const MIN_PLAY_MS: i64 = 30_000;
/// Ids of songs only known by name (Spotify's short history).
const NAME_PREFIX: &str = "spotifyname:";

/// One song in one month. The summaries reuse it for artists and albums (then [name] is theirs).
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Month {
    pub id: String,
    pub uri: String,
    pub name: String,
    pub artist: String,
    pub album: String,
    pub art: String,
    pub duration_ms: i64,
    pub plays: i32,
    pub listened_ms: i64,
    pub last_played_at: i64,
    pub ym: String,
    /// How many of the plays began at night ([Play::night]); 0 in the files of before.
    pub night: i32,
}

/// One play: of a song in the app, or one of Spotify's own history ([ms]: how long it played).
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Play {
    pub id: String,
    pub uri: String,
    pub name: String,
    pub artist: String,
    pub album: String,
    pub art: String,
    pub at: i64,
    pub ms: i64,
    pub ym: String,
    /// It began late in the evening or at night, where it was played.
    pub night: bool,
}

/// Totals, and the most played songs, artists and albums.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Summary {
    pub plays: i32,
    pub ms: i64,
    pub tracks: Vec<Month>,
    pub artists: Vec<Month>,
    pub albums: Vec<Month>,
}

impl Summary {
    /// The first [n] of each list.
    pub fn top(mut self, n: usize) -> Summary {
        self.tracks.truncate(n);
        self.artists.truncate(n);
        self.albums.truncate(n);
        self
    }
}

/// One song's own history.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct SongStats {
    pub plays: i32,
    pub listened_ms: i64,
    pub first_ym: Option<String>,
    pub last_played_at: i64,
    /// Plays in each of the months asked about.
    pub months: Vec<i32>,
    /// Its place among the most played songs, and its artist's among the artists, this month and this year (0: none).
    pub rank_month: i32,
    pub rank_year: i32,
    pub artist_rank_month: i32,
    pub artist_rank_year: i32,
    /// The most played songs by the same artist (up to 5).
    pub artist_top: Vec<Month>,
    /// Plays by song name (lower case) on the same album.
    pub album_plays: Vec<(String, i32)>,
}

/// What was brought in: plays, the first and last play, and when.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Import {
    pub plays: i32,
    pub from: i64,
    pub until: i64,
    pub at: i64,
}

#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Period {
    Month,
    Year,
    All,
}

impl Month {
    fn is_spotify(&self) -> bool {
        self.uri.starts_with("spotify:") || self.id.starts_with("spotify:") || self.id.starts_with(NAME_PREFIX)
    }

    /// Known by its name only.
    fn is_named(&self) -> bool {
        self.id.starts_with(NAME_PREFIX)
    }

    fn json(&self, art: bool) -> Value {
        Object::new()
            .put("id", &*self.id)
            .put("uri", &*self.uri)
            .put("name", &*self.name)
            .put("artist", &*self.artist)
            .put("album", &*self.album)
            .put_if(art, "art", &*self.art)
            .put("dur", self.duration_ms)
            .put("plays", self.plays)
            .put("ms", self.listened_ms)
            .put("ts", self.last_played_at)
            .put("ym", &*self.ym)
            .put_if(self.night > 0, "night", self.night)
            .into()
    }

    /// (No length, plays or month in the oldest files: 3 minutes, one play, this month.)
    fn from_json(o: &Value, ym: &str) -> Month {
        let dur = o.long("dur", 180_000);
        Month {
            art: o.text("art"),
            duration_ms: dur,
            plays: o.int("plays", 1),
            listened_ms: o.long("ms", dur),
            ym: o.text_or("ym", ym),
            ..Month::imported(o)
        }
    }

    fn imported(o: &Value) -> Month {
        Month {
            id: o.text("id"),
            uri: o.text("uri"),
            name: o.text("name"),
            artist: o.text("artist"),
            album: o.text("album"),
            art: String::new(),
            duration_ms: o.long("dur", 0),
            plays: o.int("plays", 0),
            listened_ms: o.long("ms", 0),
            last_played_at: o.long("ts", 0),
            ym: o.text("ym"),
            night: o.int("night", 0),
        }
    }
}

pub struct Recap {
    own_file: Kept,
    own: Vec<Month>,
    import_file: Kept,
    imported: Vec<Month>,
    import: Option<Import>,
    /// Both together, until one changes.
    all: Option<Arc<Vec<Month>>>,
}

impl Recap {
    /// Reads what is kept in the app's folder [dir]; [ym]: this month.
    pub fn open(dir: impl Into<PathBuf>, ym: &str) -> Recap {
        let dir = dir.into();
        let mut own_file = Kept::array(dir.join(FILE));
        let own = own_file.read();
        let mut import_file = Kept::object(dir.join(IMPORT_FILE));
        let import = import_file.read().filter(|o| o.array("items").is_some());
        let objects = |a: &[Value]| a.iter().filter(|o| o.is_object()).cloned().collect::<Vec<_>>();
        Recap {
            own: own
                .iter()
                .flat_map(|a| objects(a.items()))
                .map(|o| Month::from_json(&o, ym))
                .collect(),
            own_file,
            imported: import
                .iter()
                .flat_map(|o| objects(o.array("items").unwrap_or_default()))
                .map(|o| Month::imported(&o))
                .collect(),
            import: import.map(|o| Import {
                plays: o.int("plays", 0),
                from: o.long("from", 0),
                until: o.long("until", 0),
                at: o.long("at", 0),
            }),
            import_file,
            all: None,
        }
    }

    /// Counts one play of the song [p] in the month it is in.
    pub fn record(&mut self, p: Play) {
        if p.name.is_empty() {
            return;
        }
        let ms = if p.ms > 10_000 { p.ms } else { 195_000 };
        match self.own.iter_mut().find(|e| e.id == p.id && e.ym == p.ym) {
            Some(e) => {
                e.plays += 1;
                e.listened_ms += ms;
                e.last_played_at = p.at;
                e.night += i32::from(p.night);
                if e.art.is_empty() {
                    e.art = p.art;
                }
            }
            None => self.own.push(Month {
                id: p.id,
                uri: p.uri,
                name: p.name,
                artist: p.artist,
                album: p.album,
                art: p.art,
                duration_ms: ms,
                plays: 1,
                listened_ms: ms,
                last_played_at: p.at,
                ym: p.ym,
                night: i32::from(p.night),
            }),
        }
        self.all = None;
        if self.own.len() > MAX {
            self.own.sort_by_key(|e| Reverse(e.last_played_at));
            self.own.truncate(KEEP);
        }
        let a = Value::Array(self.own.iter().map(|e| e.json(true)).collect());
        // (not written: the file is what it was, and the next play writes it again)
        let _ = self.own_file.write(&a.written());
    }

    /// Siren's own plays and the ones brought in: a song's month in both is taken from the side with more plays (Siren's
    /// covers its art).
    fn all(&mut self) -> Arc<Vec<Month>> {
        if let Some(a) = &self.all {
            return a.clone();
        }
        let mut out: Vec<Month> = Vec::new();
        let mut places: HashMap<(&str, &str), usize> = HashMap::new();
        for e in &self.own {
            match places.get(&(&*e.id, &*e.ym)) {
                Some(i) if !self.imported.is_empty() => out[*i] = e.clone(),
                _ => {
                    places.insert((&e.id, &e.ym), out.len());
                    out.push(e.clone());
                }
            }
        }
        let names = if self.imported.iter().any(Month::is_named) {
            Names::of(&self.own)
        } else {
            Names::default()
        };
        for e in &self.imported {
            if e.is_named() {
                let key = name_key(&e.artist, &e.name);
                if let Some(here) = names.by_month.get(&(key.clone(), &*e.ym)) {
                    beside(&mut out, here.iter().map(|id| places[&(*id, &*e.ym)]).collect(), e);
                    continue;
                }
                if let Some(song) = names.songs.get(&key) {
                    match places.get(&(&*song.id, &*e.ym)) {
                        Some(i) => beside(&mut out, vec![*i], e),
                        None => {
                            places.insert((&song.id, &e.ym), out.len());
                            out.push(Month {
                                id: song.id.clone(),
                                uri: song.uri.clone(),
                                ..e.clone()
                            });
                        }
                    }
                    continue;
                }
            }
            match places.get(&(&*e.id, &*e.ym)) {
                Some(i) => {
                    let night = e.night.max(out[*i].night);
                    if e.plays > out[*i].plays {
                        let art = std::mem::take(&mut out[*i].art);
                        out[*i] = Month { art, ..e.clone() };
                    }
                    out[*i].night = night;
                }
                None => {
                    places.insert((&e.id, &e.ym), out.len());
                    out.push(e.clone());
                }
            }
        }
        let a = Arc::new(out);
        self.all = Some(a.clone());
        a
    }

    /// The totals of [period], [ym] being this month; [local_only]: of the plays not from Spotify.
    pub fn summary(&mut self, period: Period, local_only: bool, ym: &str) -> Summary {
        let year = siren_text::take(ym, 4);
        let within = |e: &&Month| match period {
            Period::Month => e.ym == ym,
            Period::Year => e.ym.starts_with(year),
            Period::All => true,
        };
        if local_only {
            sum(self.own.iter().filter(|e| !e.is_spotify()).filter(within), false)
        } else {
            sum(self.all().iter().filter(within), false)
        }
    }

    /// Spotify's plays of the months starting with [prefix].
    pub fn history(&mut self, prefix: &str) -> Summary {
        let all = self.all();
        let mut s = sum(all.iter().filter(|e| e.is_spotify() && e.ym.starts_with(prefix)), true);
        for l in [&mut s.tracks, &mut s.artists, &mut s.albums] {
            l.retain(|e| e.plays > 0);
        }
        s
    }

    /// The years Spotify's plays span, newest first.
    pub fn history_years(&mut self) -> Vec<String> {
        let mut years: Vec<String> = self
            .all()
            .iter()
            .filter(|e| e.is_spotify() && e.plays > 0)
            .map(|e| siren_text::take(&e.ym, 4).to_owned())
            .collect::<HashSet<_>>()
            .into_iter()
            .collect();
        years.sort_by(|a, b| b.cmp(a));
        years
    }

    /// The history of the song [id] by [artist] on [album]; [months]: those its plays are counted for, the last being now.
    pub fn stats(&mut self, id: &str, artist: &str, album: &str, months: &[String]) -> SongStats {
        let mut s = SongStats {
            months: vec![0; months.len()],
            ..SongStats::default()
        };
        let mut by_artist = Tops::default();
        let mut on_album: HashMap<String, usize> = HashMap::new();
        for e in self.all().iter() {
            if e.id == id {
                s.plays += e.plays;
                s.listened_ms += e.listened_ms;
                s.last_played_at = s.last_played_at.max(e.last_played_at);
                if s.first_ym.as_ref().is_none_or(|f| e.ym < *f) {
                    s.first_ym = Some(e.ym.clone());
                }
                if let Some(i) = months.iter().position(|m| *m == e.ym) {
                    s.months[i] += e.plays;
                }
            }
            if !artist.is_empty() && artist == e.artist {
                match by_artist.at(&e.id) {
                    Some(x) => x.plays += e.plays,
                    None => by_artist.put(&e.id, e.clone()),
                }
            }
            if !album.is_empty() && album == e.album && !e.name.is_empty() {
                let i = *on_album.entry(e.name.to_lowercase()).or_insert_with_key(|k| {
                    s.album_plays.push((k.clone(), 0));
                    s.album_plays.len() - 1
                });
                s.album_plays[i].1 += e.plays;
            }
        }
        s.artist_top = by_artist.sorted();
        s.artist_top.truncate(5);
        let now = months.last().map_or("", |m| m);
        let month = self.summary(Period::Month, false, now);
        let year = self.summary(Period::Year, false, now);
        let song = |l: &[Month]| place(l, id, |e| &e.id);
        let by = |l: &[Month]| place(l, artist, |e| &e.name);
        s.rank_month = song(&month.tracks);
        s.rank_year = song(&year.tracks);
        s.artist_rank_month = by(&month.artists);
        s.artist_rank_year = by(&year.artists);
        s
    }

    /// The [n] songs of the app played last, newest first.
    pub fn recent(&self, n: usize) -> Vec<Month> {
        let mut l: Vec<&Month> = self.own.iter().collect();
        l.sort_by_key(|e| Reverse(e.last_played_at));
        l.into_iter().take(n).cloned().collect()
    }

    // ---- what the app's own mixes are made of (docs/UNIFIED_GAPS_PLAN.md §3.2): songs of every source, by plays

    /// The [n] songs played most in the months [months].
    pub fn often(&mut self, months: &[String], n: usize) -> Vec<Month> {
        songs(self.all().iter().filter(|e| months.contains(&e.ym)), n, |e| e.plays)
    }

    /// The [n] songs once played most, at least [least] times, and not since [before].
    pub fn missed(&mut self, before: i64, least: i32, n: usize) -> Vec<Month> {
        let mut l = songs(self.all().iter(), usize::MAX, |e| e.plays);
        l.retain(|e| e.plays >= least && e.last_played_at < before);
        l.truncate(n);
        l
    }

    /// The [n] songs played most at night.
    pub fn at_night(&mut self, n: usize) -> Vec<Month> {
        songs(self.all().iter().filter(|e| e.night > 0), n, |e| e.night)
    }

    /// The [n] songs of [artist], alone or with others, played most.
    pub fn by_artist(&mut self, artist: &str, n: usize) -> Vec<Month> {
        if artist.is_empty() {
            return Vec::new();
        }
        let by = |e: &&Month| e.artist == artist || e.artist.split(", ").any(|a| a == artist);
        songs(self.all().iter().filter(by), n, |e| e.plays)
    }

    /// Spotify's own history, in place of any brought in before (a newer export holds all of an older one). The plays
    /// counted.
    pub fn import(&mut self, plays: Vec<Play>, now: i64) -> i32 {
        let mut list: Vec<Month> = Vec::new();
        let mut places: HashMap<(String, String), usize> = HashMap::new();
        let mut info = Import {
            from: i64::MAX,
            at: now,
            ..Import::default()
        };
        for p in plays {
            let counted = i32::from(p.ms >= MIN_PLAY_MS);
            if counted == 0 && p.ms <= 0 {
                continue;
            }
            info.plays += counted;
            info.from = info.from.min(p.at);
            info.until = info.until.max(p.at);
            match places.get(&(p.id.clone(), p.ym.clone())) {
                Some(i) => {
                    let e = &mut list[*i];
                    e.plays += counted;
                    e.listened_ms += p.ms;
                    e.last_played_at = e.last_played_at.max(p.at);
                    e.night += i32::from(p.night && counted > 0);
                    e.duration_ms = e.duration_ms.max(p.ms);
                    if e.album.is_empty() {
                        e.album = p.album;
                    }
                    if e.uri.is_empty() {
                        e.uri = p.uri;
                    }
                }
                None => {
                    places.insert((p.id.clone(), p.ym.clone()), list.len());
                    list.push(Month {
                        id: p.id,
                        uri: p.uri,
                        name: p.name,
                        artist: p.artist,
                        album: p.album,
                        art: String::new(),
                        duration_ms: p.ms,
                        plays: counted,
                        listened_ms: p.ms,
                        last_played_at: p.at,
                        ym: p.ym,
                        night: i32::from(p.night && counted > 0),
                    });
                }
            }
        }
        if info.plays == 0 {
            info.from = 0;
        }
        let o = Object::new()
            .put("plays", info.plays)
            .put("from", info.from)
            .put("until", info.until)
            .put("at", info.at)
            .put("items", Value::Array(list.iter().map(|e| e.json(false)).collect()));
        let _ = self.import_file.write(&Value::from(o).written());
        self.imported = list;
        self.import = Some(info);
        self.all = None;
        info.plays
    }

    pub fn clear_import(&mut self) {
        self.import_file.remove();
        self.imported.clear();
        self.import = None;
        self.all = None;
    }

    /// What was brought in (None: nothing).
    pub fn import_info(&self) -> Option<Import> {
        self.import
    }
}

/// A song's artist and title as Spotify's short history is matched by them.
fn name_key(artist: &str, name: &str) -> String {
    format!("{}\u{0}{}", artist.trim().to_lowercase(), name.trim().to_lowercase())
}

/// The app's own Spotify songs by [`name_key`].
#[derive(Default)]
struct Names<'a> {
    /// The ids played in a month.
    by_month: HashMap<(String, &'a str), Vec<&'a str>>,
    /// The one played most.
    songs: HashMap<String, &'a Month>,
}

impl<'a> Names<'a> {
    fn of(own: &'a [Month]) -> Names<'a> {
        let mut n = Names::default();
        let mut plays: HashMap<&str, i32> = HashMap::new();
        let songs = || {
            own.iter()
                .filter(|e| e.id.starts_with("spotify:") && !e.name.is_empty())
        };
        for e in songs() {
            *plays.entry(&e.id).or_default() += e.plays;
        }
        for e in songs() {
            // (Spotify names the first artist only, and "Tyler, The Creator" is one: every beginning is a name)
            let ends = e.artist.match_indices(", ").map(|(i, _)| i).chain([e.artist.len()]);
            for end in ends {
                let key = name_key(&e.artist[..end], &e.name);
                let best = n.songs.entry(key.clone()).or_insert(e);
                if plays[&*e.id] > plays[&*best.id] {
                    *best = e;
                }
                let ids = n.by_month.entry((key, &e.ym)).or_default();
                if !ids.contains(&&*e.id) {
                    ids.push(&e.id);
                }
            }
        }
        n
    }
}

/// Spotify's plays `e` of the month's songs at [places] (one name, more than one id: a single and its album): what Spotify
/// counted beyond them all goes to the one played most.
fn beside(out: &mut [Month], places: Vec<usize>, e: &Month) {
    let sum = |of: fn(&Month) -> i64| places.iter().map(|i| of(&out[*i])).sum::<i64>();
    let more = i64::from(e.plays) - sum(|m| m.plays.into());
    let longer = e.listened_ms - sum(|m| m.listened_ms);
    let night = i64::from(e.night) - sum(|m| m.night.into());
    let Some(most) = places.into_iter().min_by_key(|i| Reverse(out[*i].plays)) else {
        return;
    };
    let m = &mut out[most];
    if more > 0 {
        m.plays += more as i32;
        m.listened_ms += longer.max(0);
        m.last_played_at = m.last_played_at.max(e.last_played_at);
    }
    m.night += night.max(0) as i32;
}

/// The place of [key] in a list, from 1 (0: not there).
fn place(l: &[Month], key: &str, of: impl Fn(&Month) -> &str) -> i32 {
    if key.is_empty() {
        return 0;
    }
    l.iter().position(|e| of(e) == key).map_or(0, |i| i as i32 + 1)
}

/// Entries added up by a key, in the order the keys came.
#[derive(Default)]
struct Tops {
    list: Vec<Month>,
    places: HashMap<String, usize>,
}

impl Tops {
    fn at(&mut self, key: &str) -> Option<&mut Month> {
        self.places.get(key).map(|i| &mut self.list[*i])
    }

    fn put(&mut self, key: &str, e: Month) {
        self.places.insert(key.to_owned(), self.list.len());
        self.list.push(e);
    }

    /// The most played first.
    fn sorted(self) -> Vec<Month> {
        let mut l = self.list;
        l.sort_by_key(|e| Reverse(e.plays));
        l
    }
}

/// The songs of [entries], each once with its months added up and the last time it was played, the first [n] by [rank].
fn songs<'a>(entries: impl Iterator<Item = &'a Month>, n: usize, rank: impl Fn(&Month) -> i32) -> Vec<Month> {
    let mut by_song = Tops::default();
    for e in entries.filter(|e| e.plays > 0) {
        match by_song.at(&e.id) {
            Some(x) => {
                x.plays += e.plays;
                x.night += e.night;
                x.last_played_at = x.last_played_at.max(e.last_played_at);
                if x.art.is_empty() {
                    x.art.clone_from(&e.art);
                }
            }
            None => by_song.put(&e.id, e.clone()),
        }
    }
    let mut l = by_song.list;
    l.sort_by_key(|e| Reverse(rank(e)));
    l.truncate(n);
    l
}

/// [any_art]: a picture is taken from the first entry that has one, else from the first entry.
fn sum<'a>(entries: impl Iterator<Item = &'a Month>, any_art: bool) -> Summary {
    let (mut plays, mut ms) = (0, 0);
    let mut lists = [Tops::default(), Tops::default(), Tops::default()];
    for e in entries {
        plays += e.plays;
        ms += e.listened_ms;
        let keys = [(&e.id, &e.name), (&e.artist, &e.artist), (&e.album, &e.album)];
        for (i, (key, name)) in keys.into_iter().enumerate() {
            if i > 0 && key.is_empty() {
                continue;
            }
            match lists[i].at(key) {
                Some(x) => {
                    x.plays += e.plays;
                    x.listened_ms += e.listened_ms;
                    if any_art && x.art.is_empty() {
                        x.art.clone_from(&e.art);
                    }
                }
                None => lists[i].put(
                    key,
                    Month {
                        name: name.clone(),
                        ..e.clone()
                    },
                ),
            }
        }
    }
    let [tracks, artists, albums] = lists.map(Tops::sorted);
    Summary {
        plays,
        ms,
        tracks,
        artists,
        albums,
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use siren_store::Scratch;
    use std::fs;

    fn play(id: &str, at: i64, ym: &str) -> Play {
        Play {
            id: id.into(),
            uri: id.into(),
            name: format!("Song {id}"),
            artist: "A".into(),
            album: "L".into(),
            at,
            ms: 60_000,
            ym: ym.into(),
            ..Play::default()
        }
    }

    #[test]
    fn plays_are_counted_by_month_and_read_again() {
        let d = Scratch::new("recap");
        let mut r = Recap::open(d.path(""), "2026-12");
        for (id, at, ym) in [
            ("local:1", 1, "2026-11"),
            ("local:1", 2, "2026-12"),
            ("local:1", 3, "2026-12"),
            ("spotify:2", 4, "2026-12"),
        ] {
            r.record(play(id, at, ym));
        }
        let mut r = Recap::open(d.path(""), "2026-12");
        assert_eq!(r.own.len(), 3);
        let s = r.summary(Period::Month, true, "2026-12");
        assert_eq!((s.plays, s.ms, s.tracks.len()), (2, 120_000, 1));
        assert_eq!(r.summary(Period::Year, false, "2026-12").plays, 4);
        let s = r.stats("local:1", "A", "L", &["2026-11".into(), "2026-12".into()]);
        assert_eq!(
            (s.plays, s.months, s.rank_month, s.artist_top.len()),
            (3, vec![1, 2], 1, 2)
        );
        assert_eq!(
            s.album_plays,
            [("song local:1".into(), 3), ("song spotify:2".into(), 1)]
        );
        assert_eq!(r.recent(1)[0].id, "spotify:2");
    }

    #[test]
    fn a_history_cut_short_keeps_the_plays_before_the_break() {
        let d = Scratch::new("recap-cut");
        let mut r = Recap::open(d.path(""), "2026-12");
        for i in 0..50 {
            r.record(play(&format!("local:{i}"), i, "2026-12"));
        }
        let f = d.path(FILE);
        let text = fs::read_to_string(&f).unwrap();
        fs::write(&f, &text[..text.len() / 2]).unwrap();
        let mut r = Recap::open(d.path(""), "2026-12");
        assert!((20..26).contains(&r.own.len()), "{}", r.own.len());
        r.record(play("local:99", 99, "2026-12"));
        assert!(d.path(&format!("{FILE}.broken")).exists());
        assert!(Recap::open(d.path(""), "2026-12").own.len() > 20);
    }

    #[test]
    fn the_oldest_go_when_there_are_too_many() {
        let d = Scratch::new("recap-many");
        let mut r = Recap::open(d.path(""), "2026-12");
        r.own = (0..MAX as i64)
            .map(|i| Month {
                id: format!("local:{i}"),
                last_played_at: i,
                ..Month::default()
            })
            .collect();
        r.record(play("local:new", 1_000_000, "2026-12"));
        assert_eq!((r.own.len(), &*r.own[0].id), (KEEP, "local:new"));
    }

    #[test]
    fn the_apps_mixes_are_taken_from_every_sources_plays() {
        let d = Scratch::new("recap-mixes");
        let mut r = Recap::open(d.path(""), "2026-12");
        let at = |id: &str, at: i64, ym: &str, artist: &str, night: bool| Play {
            artist: artist.into(),
            night,
            ..play(id, at, ym)
        };
        for i in 0..5 {
            r.record(at("local:old", i, "2026-05", "A", i < 2));
        }
        for i in 0..4 {
            r.record(at("ytm:both", 10 + i, "2026-06", "B, A", false));
        }
        r.record(at("ytm:both", 100, "2026-12", "B, A", true));
        r.record(at("spotify:new", 101, "2026-12", "B", false));
        r.record(at("spotify:new", 102, "2026-12", "B", false));
        let ids = |l: Vec<Month>| l.into_iter().map(|e| (e.id, e.plays)).collect::<Vec<_>>();
        let is = |l: &[(&str, i32)]| l.iter().map(|(id, n)| ((*id).to_owned(), *n)).collect::<Vec<_>>();
        let months = ["2026-11".to_owned(), "2026-12".to_owned()];
        assert_eq!(ids(r.often(&months, 9)), is(&[("spotify:new", 2), ("ytm:both", 1)]));
        assert_eq!(ids(r.missed(50, 5, 9)), is(&[("local:old", 5)]));
        assert_eq!(ids(r.missed(50, 6, 9)), is(&[]));
        assert_eq!(ids(r.by_artist("A", 9)), is(&[("local:old", 5), ("ytm:both", 5)]));
        assert_eq!(ids(r.at_night(9)), is(&[("local:old", 5), ("ytm:both", 1)]));
        // (read again from the file, and with Spotify's own history beside it)
        let mut r = Recap::open(d.path(""), "2026-12");
        assert_eq!(r.at_night(1)[0].night, 2);
        let told = |n: i64, night: bool| Play {
            night,
            ..play("spotify:new", 200 + n, "2026-12")
        };
        r.import(vec![told(0, true), told(1, true), told(2, true), told(3, false)], 300);
        let new = &r.at_night(1)[0];
        assert_eq!((&*new.id, new.night, new.plays), ("spotify:new", 3, 4));
        assert_eq!(Recap::open(d.path(""), "2026-12").at_night(1)[0].night, 3);
    }

    /// A play of Spotify's short history: the song by its first artist and title only.
    fn named(artist: &str, name: &str, at: i64, ym: &str) -> Play {
        Play {
            id: format!("{NAME_PREFIX}{artist} — {name}"),
            uri: String::new(),
            name: name.into(),
            artist: artist.into(),
            album: String::new(),
            ..play("", at, ym)
        }
    }

    fn heard(id: &str, artist: &str, name: &str, at: i64, ym: &str) -> Play {
        Play {
            name: name.into(),
            artist: artist.into(),
            ..play(id, at, ym)
        }
    }

    #[test]
    fn a_play_brought_in_by_name_is_not_counted_beside_the_apps_own() {
        let d = Scratch::new("recap-named");
        let mut r = Recap::open(d.path(""), "2026-12");
        for at in 0..3 {
            r.record(heard("spotify:r", "Tyler, The Creator, Kali", "Rain", at, "2026-12"));
        }
        r.record(heard("local:r", "Kali", "Rain", 9, "2026-12"));
        // (the same three and two more, played in Spotify's own app; the month before, only there)
        let mut there: Vec<Play> = (0..5)
            .map(|at| named("Tyler, the creator", "RAIN", at, "2026-12"))
            .collect();
        there.push(named("Tyler, The Creator", "Rain", 0, "2026-11"));
        there.push(named("Kali", "Rain", 0, "2026-12"));
        r.import(there, 50);
        let s = r.summary(Period::Month, false, "2026-12");
        let of = |l: &[Month]| l.iter().map(|e| (e.id.clone(), e.plays)).collect::<Vec<_>>();
        assert_eq!(s.plays, 7, "5 of the song, one of the file, one of another's");
        assert_eq!(of(&s.tracks)[0], ("spotify:r".into(), 5));
        assert_eq!((&*s.tracks[0].name, &*s.tracks[0].uri), ("Rain", "spotify:r"));
        assert_eq!(s.tracks[0].listened_ms, 300_000);
        // (over the year it is one song too)
        let y = r.summary(Period::Year, false, "2026-12");
        assert_eq!((of(&y.tracks)[0].clone(), y.tracks.len()), (("spotify:r".into(), 6), 3));
        // (what is kept is as it was: without the import the app's own plays are left)
        r.clear_import();
        assert_eq!(r.summary(Period::Year, false, "2026-12").plays, 4);
    }

    #[test]
    fn a_song_known_by_two_ids_is_counted_once_against_its_name() {
        let d = Scratch::new("recap-two-ids");
        let mut r = Recap::open(d.path(""), "2026-12");
        for at in 0..3 {
            r.record(heard("spotify:single", "A", "Rain", at, "2026-12"));
        }
        r.record(heard("spotify:album", "A, B", "Rain", 5, "2026-12"));
        r.import((0..4).map(|at| named("A", "Rain", at, "2026-12")).collect(), 50);
        let s = r.summary(Period::Month, false, "2026-12");
        let of: Vec<_> = s.tracks.iter().map(|e| (&*e.id, e.plays)).collect();
        assert_eq!(of, [("spotify:single", 3), ("spotify:album", 1)]);
        assert_eq!((s.plays, s.ms), (4, 240_000));
        // (one more there than here goes to the one played most)
        r.import((0..5).map(|at| named("A", "Rain", at, "2026-12")).collect(), 50);
        let s = r.summary(Period::Month, false, "2026-12");
        assert_eq!((s.plays, s.ms, s.tracks[0].plays), (5, 300_000, 4));
    }
}
