//! The play history (siren-sync).

use crate::hold;
use siren_sync::recap::{Import, Month, Period, Play, Recap, SongStats, Summary};
use std::collections::HashMap;
use std::sync::{Arc, Mutex};

#[uniffi::remote(Record)]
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
    pub night: i32,
}

#[uniffi::remote(Record)]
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
    pub night: bool,
}

#[uniffi::remote(Record)]
pub struct Summary {
    pub plays: i32,
    pub ms: i64,
    pub tracks: Vec<Month>,
    pub artists: Vec<Month>,
    pub albums: Vec<Month>,
}

#[uniffi::remote(Record)]
pub struct Import {
    pub plays: i32,
    pub from: i64,
    pub until: i64,
    pub at: i64,
}

#[uniffi::remote(Enum)]
pub enum Period {
    Month,
    Year,
    All,
}

/// One song's own history ([siren_sync::recap::SongStats]).
#[derive(uniffi::Record)]
pub struct SongHistory {
    pub plays: i32,
    pub listened_ms: i64,
    pub first_ym: Option<String>,
    pub last_played_at: i64,
    pub months: Vec<i32>,
    pub rank_month: i32,
    pub rank_year: i32,
    pub artist_rank_month: i32,
    pub artist_rank_year: i32,
    pub artist_top: Vec<Month>,
    pub album_plays: HashMap<String, i32>,
}

/// files/recap_v1.json and files/recap_spotify.json.
#[derive(uniffi::Object)]
pub struct RecapFile(Mutex<Recap>);

#[uniffi::export]
impl RecapFile {
    /// Reads what is kept in the app's folder [dir]; [ym]: this month.
    #[uniffi::constructor]
    pub fn open(dir: String, ym: String) -> Arc<RecapFile> {
        Arc::new(RecapFile(Mutex::new(Recap::open(dir, &ym))))
    }

    pub fn record(&self, p: Play) {
        hold(&self.0).record(p);
    }

    /// The first [most] of each list.
    pub fn summary(&self, period: Period, local_only: bool, ym: String, most: u32) -> Summary {
        hold(&self.0).summary(period, local_only, &ym).top(most as usize)
    }

    pub fn history(&self, prefix: String, most: u32) -> Summary {
        hold(&self.0).history(&prefix).top(most as usize)
    }

    pub fn history_years(&self) -> Vec<String> {
        hold(&self.0).history_years()
    }

    pub fn stats(&self, id: String, artist: String, album: String, months: Vec<String>) -> SongHistory {
        let SongStats {
            plays,
            listened_ms,
            first_ym,
            last_played_at,
            months,
            rank_month,
            rank_year,
            artist_rank_month,
            artist_rank_year,
            artist_top,
            album_plays,
        } = hold(&self.0).stats(&id, &artist, &album, &months);
        SongHistory {
            plays,
            listened_ms,
            first_ym,
            last_played_at,
            months,
            rank_month,
            rank_year,
            artist_rank_month,
            artist_rank_year,
            artist_top,
            album_plays: album_plays.into_iter().collect(),
        }
    }

    pub fn recent(&self, n: u32) -> Vec<Month> {
        hold(&self.0).recent(n as usize)
    }

    pub fn often(&self, months: Vec<String>, n: u32) -> Vec<Month> {
        hold(&self.0).often(&months, n as usize)
    }

    pub fn missed(&self, before: i64, least: i32, n: u32) -> Vec<Month> {
        hold(&self.0).missed(before, least, n as usize)
    }

    pub fn at_night(&self, n: u32) -> Vec<Month> {
        hold(&self.0).at_night(n as usize)
    }

    pub fn by_artist(&self, artist: String, n: u32) -> Vec<Month> {
        hold(&self.0).by_artist(&artist, n as usize)
    }

    pub fn import(&self, plays: Vec<Play>, now: i64) -> i32 {
        hold(&self.0).import(plays, now)
    }

    pub fn clear_import(&self) {
        hold(&self.0).clear_import();
    }

    pub fn import_info(&self) -> Option<Import> {
        hold(&self.0).import_info()
    }
}
