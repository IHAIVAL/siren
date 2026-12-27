//! Who made a song, and the songs around it, from MusicBrainz (siren-lyrics, credits).

use crate::find::{LyricsClock, LyricsStop, clock};
use crate::net::SourceNet;
use siren_lyrics::credits::{CreditRow, Door, Finder, OtherSong, Role, SongCredits, Told};
use siren_lyrics::find::SongQuery;
use std::path::PathBuf;
use std::sync::{Arc, LazyLock};
use std::time::Duration;

#[uniffi::remote(Enum)]
pub enum Role {
    Writer,
    Lyricist,
    Composer,
    Arranger,
    Producer,
    Vocals,
    Chorus,
    Instrument,
    Performer,
    Programming,
    Mix,
    Recording,
    Engineer,
    Mastering,
}

#[uniffi::remote(Record)]
pub struct CreditRow {
    pub role: Role,
    pub instrument: String,
    pub names: Vec<String>,
}

#[uniffi::remote(Record)]
pub struct OtherSong {
    pub title: String,
    pub artist: String,
    pub same_title: bool,
    pub live: bool,
    pub instrumental: bool,
}

#[uniffi::remote(Record)]
pub struct SongCredits {
    pub rows: Vec<CreditRow>,
    pub samples: Vec<OtherSong>,
    pub sampled_by: Vec<OtherSong>,
    pub remixes: Vec<OtherSong>,
    pub original: Option<OtherSong>,
    pub versions: Vec<OtherSong>,
}

#[derive(uniffi::Record)]
pub struct CreditsTold {
    pub credits: SongCredits,
    /// A step is still to be asked: it failed, or was not asked for.
    pub left: bool,
}

impl From<Told> for CreditsTold {
    fn from(t: Told) -> CreditsTold {
        CreditsTold {
            credits: t.credits,
            left: t.left,
        }
    }
}

/// The app's one way out to MusicBrainz, whoever asks.
static DOOR: LazyLock<Door> = LazyLock::new(Door::default);

#[derive(uniffi::Object)]
pub struct CreditsFinder(Finder);

#[uniffi::export]
impl CreditsFinder {
    /// [version]: the app's. [dir]: its cache folder for them.
    #[uniffi::constructor]
    pub fn open(net: Arc<SourceNet>, version: String, dir: Option<String>) -> Arc<CreditsFinder> {
        let sleep = |ms: i64| std::thread::sleep(Duration::from_millis(ms.max(0) as u64));
        Arc::new(CreditsFinder(Finder::new(
            net.0.clone(),
            format!("Siren/{version}"),
            dir.map(PathBuf::from),
            DOOR.clone(),
            clock(None),
            Arc::new(sleep),
        )))
    }

    /// For tests: a door and a [now] of its own, and nothing is waited for.
    #[uniffi::constructor]
    pub fn unhurried(
        net: Arc<SourceNet>,
        dir: Option<String>,
        now: Option<Arc<dyn LyricsClock>>,
    ) -> Arc<CreditsFinder> {
        Arc::new(CreditsFinder(Finder::new(
            net.0.clone(),
            "Siren/test".into(),
            dir.map(PathBuf::from),
            Door::default(),
            clock(now),
            Arc::new(|_| {}),
        )))
    }

    /// What is kept; nothing is asked.
    pub fn kept(&self, query: SongQuery) -> Option<CreditsTold> {
        self.0.kept(&query).map(CreditsTold::from)
    }

    /// Who made the song. Blocks its thread, for seconds.
    pub fn people(&self, query: SongQuery, stop: Arc<dyn LyricsStop>) -> CreditsTold {
        self.0.people(&query, &|| stop.stopped()).into()
    }

    /// Other artists' versions too.
    pub fn all(&self, query: SongQuery, stop: Arc<dyn LyricsStop>) -> CreditsTold {
        self.0.all(&query, &|| stop.stopped()).into()
    }

    /// The self-test's line.
    pub fn line(&self) -> String {
        self.0.line()
    }
}
