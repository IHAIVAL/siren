use crate::credit::is_credit_line;
use siren_text::is_blank;

/// One word of word-synced lyrics (ms).
#[derive(Clone, Debug, PartialEq)]
pub struct Word {
    pub start_ms: i64,
    pub dur_ms: i64,
    pub text: String,
}

impl Word {
    pub fn end_ms(&self) -> i64 {
        self.start_ms + self.dur_ms
    }
}

/// What sounds behind a line (background vocals), sung along with it or after it.
#[derive(Clone, Debug, PartialEq, Default)]
pub struct Backing {
    pub start_ms: i64,
    pub end_ms: i64,
    /// Without the brackets it is written in.
    pub text: String,
    /// None when only the line is timed.
    pub words: Vec<Word>,
    pub trans: Option<String>,
    pub pron: Option<String>,
    /// As [Line::pron_made].
    pub pron_made: Option<String>,
}

impl Backing {
    /// Two behind one line, in a row with a space between.
    pub(crate) fn and(mut self, mut next: Backing) -> Backing {
        // (the words of both, or of neither)
        if self.words.is_empty() || next.words.is_empty() {
            self.words.clear();
        } else {
            if let Some(w) = self.words.last_mut() {
                w.text.push(' ');
            }
            self.words.append(&mut next.words);
        }
        let both = |a: Option<String>, b: Option<String>| match (a, b) {
            (Some(a), Some(b)) => Some(format!("{a} {b}")),
            (a, b) => a.or(b),
        };
        Backing {
            start_ms: self.start_ms.min(next.start_ms),
            end_ms: self.end_ms.max(next.end_ms),
            text: format!("{} {}", self.text, next.text),
            words: self.words,
            trans: both(self.trans, next.trans),
            pron: both(self.pron, next.pron),
            pron_made: both(self.pron_made, next.pron_made),
        }
    }
}

/// [Line::voice] of a line the singers sing together.
pub const TOGETHER: i32 = -1;

/// One lyric line.
#[derive(Clone, Debug, PartialEq)]
pub struct Line {
    /// −1: unsynced.
    pub start_ms: i64,
    pub end_ms: i64,
    pub text: String,
    pub words: Option<Vec<Word>>,
    /// The source's own Korean line.
    pub trans: Option<String>,
    /// How it sounds in Hangul.
    pub pron: Option<String>,
    /// The same from a machine, which guesses how the kanji are read ([crate::reading]): shown only where there is no
    /// [Line::pron], and never taken for one.
    pub pron_made: Option<String>,
    /// The end came with the lyrics (word timing, YRC, a blank marker), not estimated.
    pub explicit_end: bool,
    /// A note of the app's own over the lyrics ("다른 버전 가사 · 시간은 대략"): shown as a credit line.
    pub note: bool,
    /// Who sings it: the song's singers numbered from 1 as the lyrics name them, [TOGETHER], or 0 when they do not say.
    pub voice: i32,
    pub backing: Option<Backing>,
}

impl Line {
    pub fn new(start_ms: i64, end_ms: i64, text: impl Into<String>) -> Line {
        Line {
            start_ms,
            end_ms,
            text: text.into(),
            words: None,
            trans: None,
            pron: None,
            pron_made: None,
            explicit_end: end_ms > start_ms,
            note: false,
            voice: 0,
            backing: None,
        }
    }

    /// The line with its words, if there are any.
    pub(crate) fn with(self, words: Vec<Word>) -> Line {
        Line {
            words: (!words.is_empty()).then_some(words),
            ..self
        }
    }

    pub fn credit(&self) -> bool {
        self.note || is_credit_line(&self.text)
    }

    /// Its words, none for a line that is not word-synced.
    pub(crate) fn sung(&self) -> &[Word] {
        self.words.as_deref().unwrap_or_default()
    }
}

/// A song's lyrics.
#[derive(Clone, Debug, PartialEq, Default)]
pub struct Lyrics {
    pub lines: Vec<Line>,
    pub synced: bool,
    pub source: String,
    /// The length of the recording these lyrics belong to (0 unknown).
    pub src_duration_ms: i64,
    /// The web page the lines (or the Korean ones) were read from, if any.
    pub page: Option<String>,
    /// Synced lyrics of another recording of the song, shown with borrowed timing ([crate::borrow]).
    pub loose: bool,
    /// The lyric version's tempo when it is known (0 unknown), to space its lines on this recording's.
    pub src_bpm: f32,
    /// The engine that translated the lines without a translation of their own, if any.
    pub trans_by: Option<String>,
}

impl Lyrics {
    /// The lines, synced or not; None when there is none.
    pub(crate) fn of(lines: Vec<Line>, synced: bool) -> Option<Lyrics> {
        (!lines.is_empty()).then(|| Lyrics {
            lines,
            synced,
            ..Lyrics::default()
        })
    }

    pub fn word_synced(&self) -> bool {
        self.lines.iter().any(|l| !l.sung().is_empty())
    }

    /// The first sung line's start (credit lines skipped), or −1.
    pub(crate) fn first_start_ms(&self) -> i64 {
        self.lines
            .iter()
            .find(|l| l.start_ms >= 0 && !l.credit())
            .map_or(-1, |l| l.start_ms)
    }
}

/// The pronunciation shown: the lyrics' own, else the machine's.
pub(crate) fn sound<'a>(pron: &'a Option<String>, made: &'a Option<String>) -> Option<&'a str> {
    told(pron).or(told(made))
}

/// An optional text that is there and not blank.
pub(crate) fn told(s: &Option<String>) -> Option<&str> {
    s.as_deref().filter(|t| !is_blank(t))
}

/// An optional text that is there and not empty.
pub(crate) fn some(s: &Option<String>) -> Option<&str> {
    s.as_deref().filter(|t| !t.is_empty())
}
