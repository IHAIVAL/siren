//! What a recording and its work say on MusicBrainz, as the cards' rows (docs/SONG_CREDITS_PLAN.md 3.1, 3.2).

use super::{CreditRow, OtherSong, Role};
use crate::song::norm;
use siren_text::json::Value;

/// No more songs than this are taken into one group.
const MOST_SONGS: usize = 100;

/// The instruments in the order their rows stand in, as MusicBrainz calls them; one that is not here comes after these, under
/// its own name.
const INSTRUMENTS: [&str; 23] = [
    "guitar",
    "electric guitar",
    "acoustic guitar",
    BASS,
    "double bass",
    "drums (drum set)",
    "percussion",
    "piano",
    "Rhodes piano",
    "keyboard",
    "synthesizer",
    "bass synthesizer",
    "organ",
    "violin",
    "viola",
    "cello",
    "strings",
    "flute",
    "trumpet",
    "trombone",
    "saxophone",
    "drum machine",
    "talkbox",
];
const BASS: &str = "bass";
/// The last of them all.
const OTHERS: &str = "other instruments";
/// Said of how somebody played, not of what.
const HOW: [&str; 8] = [
    "additional",
    "assistant",
    "associate",
    "co",
    "executive",
    "guest",
    "minor",
    "solo",
];

/// One recording, read.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Recording {
    pub title: String,
    /// Its artists' ids.
    pub by: Vec<String>,
    pub rows: Vec<CreditRow>,
    pub samples: Vec<OtherSong>,
    pub sampled_by: Vec<OtherSong>,
    pub remixes: Vec<OtherSong>,
    /// The work it is a recording of, and whether it covers it.
    pub work: Option<String>,
    pub cover: bool,
}

/// Other recordings of a work.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Others {
    pub original: Option<OtherSong>,
    pub versions: Vec<OtherSong>,
}

pub fn recording(o: &Value) -> Recording {
    let (title, by) = (o.text("title"), artists(o));
    let rels = relations(o);
    let works = || {
        rels.iter()
            .filter(|r| r.text("type") == "performance" && r.child("work").is_some())
    };
    // (somebody's arrangement can hang on the song's own recording as its "cover": its people are not this song's. Where
    // there is nothing else, the recording is the cover)
    let own = works().find(|r| !says(r, "cover"));
    let cover = own.is_none() && works().next().is_some();
    let work = own.or_else(|| works().next()).and_then(|r| r.child("work"));

    let mut people = People::default();
    for r in rels {
        people.did(r);
    }
    for r in work.map(relations).unwrap_or_default() {
        people.wrote(r);
    }
    let songs = |kind: &str, direction: &str, own: bool| {
        let l = rels
            .iter()
            .filter(|r| r.text("type") == kind && r.text("direction") == direction);
        let l = l.filter_map(|r| r.child("recording"));
        let l = l.filter(|x| !own || shared(&artists(x), &by));
        distinct(l.map(|x| song(x, &title, false, false)).collect())
    };
    Recording {
        rows: people.rows(&by),
        samples: songs("samples material", "forward", false),
        sampled_by: songs("samples material", "backward", false),
        remixes: songs("remix", "backward", true),
        work: work.map(|w| w.text("id")).filter(|id| !id.is_empty()),
        cover,
        title,
        by,
    }
}

/// Of a work's recordings, those that are not by [by], the artists of the song called [title]. [cover]: the song is itself a
/// cover, so only whose it is matters.
pub fn others(o: &Value, title: &str, by: &[String], cover: bool) -> Others {
    let l = relations(o)
        .iter()
        .filter(|r| r.text("type") == "performance" && !says(r, "karaoke"));
    let l = l.filter_map(|r| r.child("recording").map(|x| (r, x)));
    let l = l.filter(|(_, x)| !shared(&artists(x), by));
    if cover {
        let first: Vec<_> = l.filter(|(r, _)| !says(r, "cover")).collect();
        let whose = first.first().map(|(_, x)| artists(x)).unwrap_or_default();
        let one = first.iter().all(|(_, x)| artists(x) == whose);
        // (its studio recording, where there is one)
        let pick = first.iter().min_by_key(|(r, x)| rank(r, x)).filter(|_| one);
        return Others {
            original: pick.map(|(_, x)| song(x, title, false, false)),
            versions: Vec::new(),
        };
    }
    let mut l: Vec<_> = l.collect();
    l.sort_by_key(|(r, x)| rank(r, x));
    let l = l
        .into_iter()
        .map(|(r, x)| song(x, title, says(r, "live"), says(r, "instrumental")));
    Others {
        original: None,
        versions: distinct(l.collect()),
    }
}

/// 0 a studio recording, 1 a live one or a video, 2 an instrumental.
fn rank(r: &Value, recording: &Value) -> u8 {
    if says(r, "instrumental") {
        2
    } else {
        u8::from(says(r, "live") || recording.bool("video", false))
    }
}

fn relations(o: &Value) -> &[Value] {
    o.array("relations").unwrap_or_default()
}

fn attributes(r: &Value) -> impl Iterator<Item = String> {
    r.array("attributes").unwrap_or_default().iter().map(Value::as_text)
}

fn says(r: &Value, attribute: &str) -> bool {
    attributes(r).any(|a| a == attribute)
}

fn artists(recording: &Value) -> Vec<String> {
    let l = recording.array("artist-credit").unwrap_or_default().iter();
    l.filter_map(|c| Some(c.child("artist")?.text("id"))).collect()
}

fn shared(a: &[String], b: &[String]) -> bool {
    a.iter().any(|id| b.contains(id))
}

fn song(recording: &Value, own_title: &str, live: bool, instrumental: bool) -> OtherSong {
    let title = recording.text("title");
    let mut artist = String::new();
    for c in recording.array("artist-credit").unwrap_or_default() {
        artist += &c.text("name");
        artist += &c.text("joinphrase");
    }
    OtherSong {
        same_title: norm(&title) == norm(own_title),
        title,
        artist,
        live,
        instrumental,
    }
}

fn distinct(l: Vec<OtherSong>) -> Vec<OtherSong> {
    let mut r: Vec<OtherSong> = Vec::new();
    for s in l {
        if r.len() < MOST_SONGS && !s.title.is_empty() && !r.contains(&s) {
            r.push(s);
        }
    }
    r
}

/// Who did what: an artist's id and name under each thing, in MusicBrainz's order.
#[derive(Default)]
struct People(Vec<(Role, String, Vec<Person>)>);

/// Their id and name.
type Person = (String, String);

impl People {
    fn put(&mut self, role: Role, instrument: &str, r: &Value) {
        let Some(a) = r.child("artist") else { return };
        let who = (a.text("id"), a.text("name"));
        if who.1.is_empty() {
            return;
        }
        let i = self.0.iter().position(|x| x.0 == role && x.1 == instrument);
        let i = i.unwrap_or_else(|| {
            self.0.push((role, instrument.into(), Vec::new()));
            self.0.len() - 1
        });
        let l = &mut self.0[i].2;
        if !l.contains(&who) {
            l.push(who);
        }
    }

    /// Something done for a recording. What is not named here (a technician, a video's director) is not shown.
    fn did(&mut self, r: &Value) {
        let role = match &*r.text("type") {
            "arranger" | "instrument arranger" | "vocal arranger" | "orchestrator" => Role::Arranger,
            "producer" => Role::Producer,
            "performer" => Role::Performer,
            "programming" => Role::Programming,
            "mix" => Role::Mix,
            "recording" => Role::Recording,
            "engineer" => Role::Engineer,
            "mastering" => Role::Mastering,
            "vocal" => {
                let behind = says(r, "background vocals");
                if behind {
                    self.put(Role::Chorus, "", r);
                }
                if !behind || says(r, "lead vocals") {
                    self.put(Role::Vocals, "", r);
                }
                return;
            }
            "instrument" => {
                let mut none = true;
                for a in attributes(r).filter(|a| !HOW.contains(&&**a)) {
                    none = false;
                    let a = match &*a {
                        "bass guitar" | "electric bass guitar" => BASS,
                        a => a,
                    };
                    self.put(Role::Instrument, a, r);
                }
                if none {
                    self.put(Role::Performer, "", r);
                }
                return;
            }
            _ => return,
        };
        self.put(role, "", r);
    }

    /// Something done for a work.
    fn wrote(&mut self, r: &Value) {
        let role = match &*r.text("type") {
            "writer" => Role::Writer,
            "lyricist" => Role::Lyricist,
            "composer" => Role::Composer,
            "arranger" => Role::Arranger,
            _ => return,
        };
        self.put(role, "", r);
    }

    fn take(&mut self, role: Role) -> Option<Vec<(String, String)>> {
        let i = self.0.iter().position(|x| x.0 == role)?;
        Some(self.0.remove(i).2)
    }

    /// Words and music by the same people are one row.
    fn join_writers(&mut self) {
        let ids = |p: &People, role| {
            let l = p.0.iter().find(|x| x.0 == role);
            let mut l: Vec<_> = l.iter().flat_map(|x| &x.2).map(|w| w.0.clone()).collect();
            l.sort();
            l
        };
        let words = ids(self, Role::Lyricist);
        if words.is_empty() || words != ids(self, Role::Composer) {
            return;
        }
        self.take(Role::Lyricist);
        let both = self.take(Role::Composer).unwrap_or_default();
        let mut l = self.take(Role::Writer).unwrap_or_default();
        l.extend(both);
        let mut one: Vec<(String, String)> = Vec::new();
        for w in l {
            if !one.contains(&w) {
                one.push(w);
            }
        }
        self.0.push((Role::Writer, String::new(), one));
    }

    /// The rows in their order; in each the song's own artists first.
    fn rows(mut self, by: &[String]) -> Vec<CreditRow> {
        self.join_writers();
        let place = |instrument: &str| match INSTRUMENTS.iter().position(|i| *i == instrument) {
            Some(i) => i,
            None if instrument == OTHERS => usize::MAX,
            None => INSTRUMENTS.len(),
        };
        self.0.sort_by_key(|x| (x.0, place(&x.1)));
        let row = |(role, instrument, mut who): (Role, String, Vec<(String, String)>)| {
            who.sort_by_key(|w| !by.contains(&w.0));
            CreditRow {
                role,
                instrument,
                names: who.into_iter().map(|w| w.1).collect(),
            }
        };
        self.0.into_iter().map(row).collect()
    }
}
