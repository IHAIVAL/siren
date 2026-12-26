//! Lyrics on the disk: their JSON, the cache's file of one song ([read], [write]), and the ones linked to a song by hand
//! ([Pin]).

use crate::find::apple;
use crate::{Backing, Line, Lyrics, Word};
use siren_store::swap_in;
use siren_text::json::{self, Object, Value};
use std::fs;
use std::path::Path;

/// The rule a page's lines were laid on synced lyrics with; kept lyrics from a page under an older one are looked up again,
/// and laid again where they were picked by hand ([Pin::laid_before]).
/// 1: the lines a page has between found ones are kept. 2: word-synced lyrics keep their lines, page lines timed inside
/// their line's span. 3: a page line over several synced lines, and the page's two Korean lines the right way round.
/// 5: a line's translation of one syllable.
const LAID: i32 = 5;
/// The first rule who sings a line and what sounds behind it were kept under ([Kept::no_singers]).
const SUNG_BY: i32 = 4;
/// What is kept now. 5: the first source's lyrics come before all others' ([Kept::ask_first]).
pub const RULES: i32 = 5;
pub const FOUND_KEEP_MS: i64 = 30 * 24 * 3600 * 1000;
pub const NONE_KEEP_MS: i64 = 24 * 3600 * 1000;
/// How long it is not asked again what a source that did not answer might have ([Kept::unanswered], my default): long
/// enough that a song on repeat does not press a server that is down.
pub const UNANSWERED_KEEP_MS: i64 = 10 * 60 * 1000;
/// The rule a recording's code is looked up by now ([Kept::old_code]). 1: with its title compared (12-25).
const CODES: i32 = 1;
/// How long after the first source was last asked it is asked again for a song kept with another's lyrics (my default).
pub const FIRST_AGAIN_MS: i64 = 7 * 24 * 3600 * 1000;

fn words_json(w: &[Word]) -> Value {
    Value::Array(
        w.iter()
            .map(|w| Value::Array(vec![w.start_ms.into(), w.dur_ms.into(), (*w.text).into()]))
            .collect(),
    )
}

/// None when one of them is none.
fn words(w: &[Value]) -> Option<Vec<Word>> {
    w.iter().map(word).collect()
}

fn some_text(o: &Value, name: &str) -> Option<String> {
    Some(o.text(name)).filter(|t| !t.is_empty())
}

impl Backing {
    fn json(&self) -> Object {
        Object::new()
            .put("s", self.start_ms)
            .put("e", self.end_ms)
            .put("t", &*self.text)
            .put_some("tr", self.trans.as_deref())
            .put_some("pr", self.pron.as_deref())
            .put_some("pm", self.pron_made.as_deref())
            .put_if(!self.words.is_empty(), "w", words_json(&self.words))
    }

    fn from_json(o: &Value) -> Option<Backing> {
        Some(Backing {
            start_ms: o.get("s")?.as_long()?,
            end_ms: o.get("e")?.as_long()?,
            text: o.get("t")?.as_text(),
            words: words(o.array("w").unwrap_or_default())?,
            trans: some_text(o, "tr"),
            pron: some_text(o, "pr"),
            pron_made: some_text(o, "pm"),
        })
    }
}

impl Lyrics {
    pub fn json(&self) -> Value {
        let lines = self.lines.iter().map(|l| {
            Object::new()
                .put("s", l.start_ms)
                .put("e", l.end_ms)
                .put("t", &*l.text)
                .put("x", l.explicit_end)
                .put_some("tr", l.trans.as_deref())
                .put_some("pr", l.pron.as_deref())
                .put_some("pm", l.pron_made.as_deref())
                .put_some("w", l.words.as_deref().map(words_json))
                .put_if(l.voice != 0, "v", l.voice)
                .put_some("b", l.backing.as_ref().map(Backing::json))
                .into()
        });
        Object::new()
            .put("synced", self.synced)
            .put("source", &*self.source)
            .put("dur", self.src_duration_ms)
            .put_some("page", self.page.as_deref())
            .put_if(self.loose, "lz", true)
            .put_if(self.src_bpm > 0.0, "sb", Value::Double(self.src_bpm.into()))
            .put_some("tb", self.trans_by.as_deref())
            .put("lines", Value::Array(lines.collect()))
            .into()
    }

    /// None when a line lacks its times or its text, or there is no list of lines.
    pub fn from_json(o: &Value) -> Option<Lyrics> {
        let line = |x: &Value| {
            let words = match x.array("w") {
                None => None,
                Some(w) => Some(words(w)?),
            };
            Some(Line {
                start_ms: x.get("s")?.as_long()?,
                end_ms: x.get("e")?.as_long()?,
                text: x.get("t")?.as_text(),
                words,
                trans: some_text(x, "tr"),
                pron: some_text(x, "pr"),
                pron_made: some_text(x, "pm"),
                explicit_end: x.get("x")?.as_bool()?,
                note: false,
                voice: x.int("v", 0),
                backing: x.child("b").and_then(Backing::from_json),
            })
        };
        Some(Lyrics {
            lines: o.array("lines")?.iter().map(line).collect::<Option<_>>()?,
            synced: o.get("synced")?.as_bool()?,
            source: o.text("source"),
            src_duration_ms: o.long("dur", 0),
            page: some_text(o, "page"),
            loose: o.bool("lz", false),
            src_bpm: o.double("sb", 0.0) as f32,
            trans_by: some_text(o, "tb"),
        })
    }
}

fn word(w: &Value) -> Option<Word> {
    let w = w.items();
    Some(Word {
        start_ms: w.first()?.as_long()?,
        dur_ms: w.get(1)?.as_long()?,
        text: w.get(2)?.as_text(),
    })
}

fn object(path: &Path) -> Option<Value> {
    json::object(&String::from_utf8_lossy(&fs::read(path).ok()?)).ok()
}

/// What the cache has of a song.
#[derive(Clone, Debug, PartialEq)]
pub struct Kept {
    /// None: looked for, and there are none.
    pub lyrics: Option<Lyrics>,
    /// They are another source's than the first one's, which did not answer when they were found, or was not asked since
    /// it comes first, or not for [FIRST_AGAIN_MS]: it alone is asked before they show.
    pub ask_first: bool,
    /// What a lookup cut short had found: shown, and the song looked up again.
    pub partial: bool,
    /// Apple's lines kept under a rule before 4: nothing of who sings them and what sounds behind them.
    pub no_singers: bool,
    /// A source did not answer when they were looked for: "none" holds only [UNANSWERED_KEEP_MS] then, and lyrics lack
    /// Korean lines it may have.
    pub unanswered: bool,
    /// Those Korean lines are to be asked for again now.
    pub fill_again: bool,
    /// Apple's, from when a recording's code was taken without a look at its title: they may be another song's.
    pub old_code: bool,
}

/// The song's file in the cache; None: nothing, or nothing that still holds at [now]. [first]: the name of the source that
/// comes before all others now, if there is one.
pub fn read(file: &Path, now: i64, first: Option<&str>) -> Option<Kept> {
    let o = object(file)?;
    let age = now - o.long("at", 0);
    let Some(l) = o.child("lyrics") else {
        let unanswered = o.bool("un", false);
        let holds = if unanswered { UNANSWERED_KEEP_MS } else { NONE_KEEP_MS };
        return (age <= holds).then_some(Kept {
            lyrics: None,
            ask_first: false,
            partial: false,
            no_singers: false,
            unanswered,
            fill_again: false,
            old_code: false,
        });
    };
    let source = l.text("source");
    // (lyrics laid on a page's lines under an older rule are laid again once: every filled one, whose source names two)
    let laid = l.has("page") || source.contains(" · ");
    if age > FOUND_KEEP_MS || laid && o.int("r", 0) < LAID || from_bugs(&source) {
        return None;
    }
    // (what a lookup cut short had found is looked up again, the first source with it. "ni", before rule 5: found while the
    // song's ISRC was unknown)
    let partial = o.bool("part", false);
    let asked = age.min(now - o.long("fa", 0));
    let owed = o.bool("fl", false) || o.bool("ni", false) || o.int("r", 0) < RULES || asked >= FIRST_AGAIN_MS;
    let unanswered = o.bool("un", false);
    let filled = age.min(now - o.long("ua", 0));
    Some(Kept {
        lyrics: Some(Lyrics::from_json(l)?),
        ask_first: !partial && owed && first.is_some_and(|f| !source.contains(f)),
        partial,
        no_singers: o.int("r", 0) < SUNG_BY && source.contains(apple::NAME),
        unanswered,
        fill_again: !partial && unanswered && filled >= UNANSWERED_KEEP_MS,
        old_code: o.int("c", 0) < CODES && source.contains(apple::NAME),
    })
}

/// The first source, asked alone, has none of the song kept in [file]: what is kept stays, as long as it would have.
pub fn first_had_none(file: &Path, now: i64) -> bool {
    let o = Object::new()
        .put("r", RULES)
        .put("fl", false)
        .put("ni", false)
        .put("fa", now);
    siren_store::merge(file, &Value::from(o).written())
}

/// The Korean lines of the song kept in [file] were asked for again: [l] is what it shows now, as long as it would have
/// been kept. [unanswered]: a source did not answer this time either.
pub fn filled_again(file: &Path, l: &Lyrics, unanswered: bool, now: i64) -> bool {
    let o = Object::new()
        .put("lyrics", l.json())
        .put("un", unanswered)
        .put("ua", now);
    siren_store::merge(file, &Value::from(o).written())
}

/// Lyrics Bugs gave or filled, from before it was removed: they are looked up again.
pub fn from_bugs(source: &str) -> bool {
    source == "Bugs" || source.starts_with("Bugs ·")
}

pub fn write(file: &Path, k: &Kept, now: i64) -> bool {
    let o = Object::new()
        .put("at", now)
        .put("r", RULES)
        .put("c", if k.old_code { 0 } else { CODES })
        .put_if(k.partial, "part", true)
        .put_if(k.unanswered, "un", true)
        .put_some("lyrics", k.lyrics.as_ref().map(Lyrics::json))
        .put_if(k.lyrics.is_some() && k.ask_first, "fl", true);
    swap_in(file, &Value::from(o).written(), false).is_ok()
}

/// The cache's files in [dir] go: all of them, or only the "none" answers (and what cannot be read).
pub fn forget(dir: &Path, all: bool) {
    for f in fs::read_dir(dir).into_iter().flatten().flatten() {
        if all || object(&f.path()).is_none_or(|o| o.child("lyrics").is_none()) {
            let _ = fs::remove_file(f.path());
        }
    }
}

/// Lyrics the user picked for a song. The synced ones and the lines filled in on them are picked apart, and either may be
/// missing (picked automatically).
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Pin {
    /// Where they are from: [NONE] for "no lyrics for this song".
    pub picked: Pick,
    /// The two together.
    pub lyrics: Option<Lyrics>,
    /// What was picked for the timing, and its lyrics as loaded.
    pub sync: Option<Pick>,
    pub sync_lyrics: Option<Lyrics>,
    /// The page or pasted text whose lines were put on them.
    pub fill: Option<Fill>,
    /// They were put on them under an older rule ([LAID]).
    pub laid_before: bool,
}

#[derive(Clone, Debug, Default, PartialEq)]
pub struct Pick {
    pub provider: String,
    pub id: String,
    pub title: String,
    pub artist: String,
    pub duration_ms: i64,
}

/// A page (its name or address) or pasted text.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Fill {
    pub provider: String,
    pub id: String,
    pub label: String,
    pub text: Option<String>,
}

/// The provider of "no lyrics for this song".
pub const NONE: &str = "none";

impl Pick {
    fn from_json(o: &Value) -> Pick {
        Pick {
            provider: o.text("provider"),
            id: o.text("id"),
            title: o.text("title"),
            artist: o.text("artist"),
            duration_ms: o.long("durationMs", 0),
        }
    }

    fn object(&self) -> Object {
        Object::new()
            .put("provider", &*self.provider)
            .put("id", &*self.id)
            .put("title", &*self.title)
            .put("artist", &*self.artist)
            .put("durationMs", self.duration_ms)
    }
}

/// The song [key]'s link in its file; None: none, or a file that is not this song's.
pub fn read_pin(file: &Path, key: &str) -> Option<Pin> {
    let o = object(file).filter(|o| o.text("id") == key)?;
    let picked = Pick::from_json(o.child("pin")?);
    let none = picked.provider == NONE;
    let lyrics = match o.child("lyrics") {
        None => None,
        Some(l) => Some(Lyrics::from_json(l)?).filter(|l| !l.lines.is_empty()),
    };
    if !none && lyrics.is_none() {
        return None;
    }
    Some(Pin {
        picked,
        lyrics: lyrics.filter(|_| !none),
        sync: o.child("sync").map(Pick::from_json),
        sync_lyrics: o.child("syncLyrics").and_then(Lyrics::from_json),
        fill: o.child("fill").map(|f| Fill {
            provider: f.text("provider"),
            id: f.text("id"),
            label: f.text("label"),
            text: f.get("text").map(Value::as_text),
        }),
        laid_before: !none && o.int("r", 0) < LAID,
    })
}

pub fn write_pin(file: &Path, key: &str, p: &Pin, now: i64) -> bool {
    let fill = p.fill.as_ref().map(|f| {
        Object::new()
            .put("provider", &*f.provider)
            .put("id", &*f.id)
            .put("label", &*f.label)
            .put_some("text", f.text.as_deref())
    });
    let o = Object::new()
        .put("id", key)
        .put("pin", p.picked.object().put("at", now))
        .put("r", RULES)
        .put_some("lyrics", p.lyrics.as_ref().map(Lyrics::json))
        .put_some("sync", p.sync.as_ref().map(Pick::object))
        .put_some("syncLyrics", p.sync_lyrics.as_ref().map(Lyrics::json))
        .put_some("fill", fill);
    swap_in(file, &Value::from(o).written(), true).is_ok()
}

/// The link as the user's other devices are sent it: the file's text; None when it is not the song [key]'s.
pub fn raw_pin(file: &Path, key: &str) -> Option<String> {
    object(file).filter(|o| o.text("id") == key).map(|o| o.written())
}

/// Another device's link, kept as it came.
pub fn put_raw_pin(file: &Path, key: &str, text: &str) -> bool {
    json::object(text).is_ok_and(|o| o.text("id") == key && swap_in(file, &o.written(), true).is_ok())
}

/// Every song linked in the folder [dir].
pub fn pinned(dir: &Path) -> Vec<String> {
    fs::read_dir(dir)
        .into_iter()
        .flatten()
        .flatten()
        .map(|f| f.path())
        .filter(|f| f.extension().is_some_and(|e| e == "json"))
        .filter_map(|f| object(&f))
        .map(|o| o.text("id"))
        .filter(|id| !id.is_empty())
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;
    use siren_store::Scratch;

    fn lyrics(source: &str) -> Lyrics {
        Lyrics {
            lines: vec![Line::new(1, 2, "a").with(vec![Word {
                start_ms: 1,
                dur_ms: 1,
                text: "a/b".into(),
            }])],
            synced: true,
            source: source.into(),
            src_bpm: 128.5,
            ..Lyrics::default()
        }
    }

    fn found(source: &str) -> Kept {
        Kept {
            lyrics: Some(lyrics(source)),
            ask_first: false,
            partial: false,
            no_singers: false,
            unanswered: false,
            fill_again: false,
            old_code: false,
        }
    }

    #[test]
    fn found_lyrics_hold_a_month_and_none_a_day() {
        let d = Scratch::new("lyrics");
        let f = d.path("in/a.json");
        assert_eq!(read(&f, 0, None), None);
        assert!(write(&f, &found("LRCLIB"), 5));
        assert_eq!(read(&f, 5 + FOUND_KEEP_MS, None), Some(found("LRCLIB")));
        assert_eq!(read(&f, 6 + FOUND_KEEP_MS, None), None);
        let none = Kept {
            lyrics: None,
            ask_first: false,
            partial: false,
            no_singers: false,
            unanswered: false,
            fill_again: false,
            old_code: false,
        };
        write(&f, &none, 5);
        assert_eq!(
            (read(&f, 5 + NONE_KEEP_MS, None), read(&f, 6 + NONE_KEEP_MS, None)),
            (Some(none), None)
        );
        // the "none" answers go alone, or all
        write(&d.path("in/b.json"), &found("LRCLIB"), 5);
        forget(&d.path("in"), false);
        assert!(!f.exists() && d.path("in/b.json").exists());
        forget(&d.path("in"), true);
        assert!(!d.path("in/b.json").exists());
    }

    #[test]
    fn a_machines_pronunciation_is_kept_apart() {
        let mut l = lyrics("LRCLIB");
        assert!(!l.json().written().contains("\"pm\""));
        l.lines[0].pron_made = Some("기계".into());
        l.lines[0].backing = Some(Backing {
            pron: Some("사람".into()),
            pron_made: Some("기계".into()),
            ..Backing::default()
        });
        assert_eq!(Lyrics::from_json(&l.json()), Some(l));
    }

    #[test]
    fn lyrics_of_an_older_rule_or_from_bugs_are_not_taken() {
        let d = Scratch::new("rules");
        let f = d.path("a.json");
        for (source, taken) in [("Bugs", false), ("Bugs · LRCLIB", false), ("Namuwiki · LRCLIB", true)] {
            write(&f, &found(source), 1);
            assert_eq!(read(&f, 1, None).is_some(), taken, "{source}");
        }
        let now = fs::read_to_string(&f).unwrap();
        for rule in 0..5 {
            fs::write(&f, now.replace("\"r\":5", &format!("\"r\":{rule}"))).unwrap();
            assert_eq!(read(&f, 1, None), None, "{rule}");
        }
    }

    #[test]
    fn the_first_source_is_asked_alone_for_a_song_kept_with_anothers_lyrics() {
        let d = Scratch::new("first");
        let f = d.path("a.json");
        let first = Some(apple::NAME);
        let owed = |now, first| read(&f, now, first).is_some_and(|k| k.ask_first);
        // it did not answer: marked, and "ni" of an older file is the same mark
        let late = Kept {
            ask_first: true,
            ..found("LyricsPlus")
        };
        write(&f, &late, 5);
        assert_eq!(read(&f, 6, first), Some(late.clone()));
        assert!(!owed(6, None), "no source comes first");
        let ni = fs::read_to_string(&f).unwrap().replace("\"fl\"", "\"ni\"");
        fs::write(&f, ni).unwrap();
        assert!(owed(6, first));
        // it has none: not asked for a week, and what is kept grows no younger
        assert!(first_had_none(&f, 1_000));
        assert!(!owed(999 + FIRST_AGAIN_MS, first) && owed(1_000 + FIRST_AGAIN_MS, first));
        assert_eq!(read(&f, 5, first).unwrap().lyrics, late.lyrics);
        assert_eq!(read(&f, 6 + FOUND_KEEP_MS, first), None);
        // it answered with the others: the same week
        write(&f, &found("LyricsPlus"), 5);
        assert!(!owed(4 + FIRST_AGAIN_MS, first) && owed(5 + FIRST_AGAIN_MS, first));
        // kept before it came first: once; its own lyrics, and half a lookup's, never
        let older = |k: &Kept| {
            write(&f, k, 5);
            let old = fs::read_to_string(&f).unwrap().replace("\"r\":5", "\"r\":4");
            fs::write(&f, old).unwrap();
        };
        older(&found("LyricsPlus"));
        assert!(owed(6, first));
        older(&found(apple::NAME));
        assert!(!owed(6, first) && !owed(5 + FIRST_AGAIN_MS, first));
        older(&Kept {
            partial: true,
            ..found("LyricsPlus")
        });
        assert!(!owed(6, first));
    }

    #[test]
    fn none_where_a_source_did_not_answer_holds_ten_minutes() {
        let d = Scratch::new("unanswered");
        let f = d.path("a.json");
        let none = Kept {
            lyrics: None,
            unanswered: true,
            ..found("")
        };
        write(&f, &none, 5);
        assert_eq!(read(&f, 5 + UNANSWERED_KEEP_MS, None), Some(none));
        assert_eq!(read(&f, 6 + UNANSWERED_KEEP_MS, None), None);
    }

    #[test]
    fn korean_lines_a_source_did_not_answer_for_are_asked_for_again() {
        let d = Scratch::new("owed");
        let f = d.path("a.json");
        let owed = Kept {
            unanswered: true,
            ask_first: true,
            ..found("LRCLIB")
        };
        write(&f, &owed, 5);
        let again = |now| read(&f, now, None).is_some_and(|k| k.fill_again);
        assert!(!again(4 + UNANSWERED_KEEP_MS) && again(5 + UNANSWERED_KEEP_MS));
        // still no answer: asked again after as long, and the first source is still owed its question
        assert!(filled_again(&f, &lyrics("LRCLIB"), true, UNANSWERED_KEEP_MS));
        assert!(!again(UNANSWERED_KEEP_MS * 2 - 1) && again(UNANSWERED_KEEP_MS * 2));
        assert!(read(&f, 6, Some(apple::NAME)).unwrap().ask_first);
        // answered: no more, and what is kept grows no younger
        assert!(filled_again(
            &f,
            &lyrics("Namuwiki · LRCLIB"),
            false,
            UNANSWERED_KEEP_MS * 2
        ));
        let k = read(&f, 5 + FOUND_KEEP_MS, None).unwrap();
        assert_eq!(
            (k.lyrics.unwrap().source.as_str(), k.unanswered),
            ("Namuwiki · LRCLIB", false)
        );
        assert_eq!(read(&f, 6 + FOUND_KEEP_MS, None), None);
        // half a lookup's are looked up again whole
        write(&f, &Kept { partial: true, ..owed }, 5);
        assert!(!again(5 + UNANSWERED_KEEP_MS));
    }

    #[test]
    fn apples_lyrics_by_a_code_whose_title_was_not_compared_are_told() {
        let d = Scratch::new("codes");
        let f = d.path("a.json");
        let old = |source: &str| {
            write(&f, &found(source), 5);
            let k = read(&f, 6, None).unwrap().old_code;
            let text = fs::read_to_string(&f).unwrap().replace("\"c\":1,", "");
            fs::write(&f, text).unwrap();
            (k, read(&f, 6, None).unwrap().old_code)
        };
        assert_eq!((old(apple::NAME), old("LRCLIB")), ((false, true), (false, false)));
    }

    #[test]
    fn a_link_is_read_as_written() {
        let d = Scratch::new("pin");
        let f = d.path("a.json");
        let p = Pin {
            picked: Pick {
                provider: "lrclib".into(),
                id: "7".into(),
                duration_ms: 9,
                ..Pick::default()
            },
            lyrics: Some(lyrics("LRCLIB")),
            sync: Some(Pick::default()),
            sync_lyrics: Some(lyrics("x")),
            fill: Some(Fill {
                text: Some(String::new()),
                ..Fill::default()
            }),
            laid_before: false,
        };
        assert!(write_pin(&f, "spotify:1", &p, 3));
        assert_eq!((read_pin(&f, "spotify:1"), read_pin(&f, "spotify:2")), (Some(p), None));
        let raw = raw_pin(&f, "spotify:1").unwrap();
        assert_eq!(raw, fs::read_to_string(&f).unwrap());
        assert!(put_raw_pin(&d.path("b.json"), "spotify:1", &raw) && !put_raw_pin(&d.path("c.json"), "other", &raw));
        assert_eq!(pinned(&d.path("")), ["spotify:1", "spotify:1"]);
        // one made before the links had a rule, or under an older one
        for old in ["", "\"r\":3,"] {
            fs::write(&f, raw.replace("\"r\":5,", old)).unwrap();
            assert!(read_pin(&f, "spotify:1").unwrap().laid_before, "{old}");
        }
        // half a file is no link
        fs::write(&f, &raw[..raw.len() / 2]).unwrap();
        assert_eq!((read_pin(&f, "spotify:1"), raw_pin(&f, "spotify:1")), (None, None));
    }

    #[test]
    fn no_lyrics_is_a_link_too() {
        let d = Scratch::new("none");
        let f = d.path("a.json");
        let none = Pin {
            picked: Pick {
                provider: NONE.into(),
                ..Pick::default()
            },
            ..Pin::default()
        };
        write_pin(&f, "k", &none, 1);
        assert_eq!(read_pin(&f, "k"), Some(none));
    }
}
