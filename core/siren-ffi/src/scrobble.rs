//! Scrobbling (siren-sources, scrobble).

use std::sync::{Arc, Mutex};

use siren_sources::scrobble::{
    self, Follow, Refused as ScrobbleRefused, Send, Services as ScrobbleKeys, Song as ScrobbleSong,
    Step as ScrobbleStep,
};

use crate::hold;
use crate::net::SourceNet;

#[uniffi::remote(Record)]
pub struct ScrobbleSong {
    pub id: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub duration_ms: i64,
}

#[uniffi::remote(Enum)]
pub enum ScrobbleStep {
    Nothing,
    NowPlaying(String),
    Listened(String),
}

/// The services' keys, the user's own. None: it could not be read.
#[uniffi::remote(Record)]
pub struct ScrobbleKeys {
    pub lastfm: bool,
    pub key: Option<String>,
    pub secret: Option<String>,
    pub session: Option<String>,
    pub listenbrainz: bool,
    pub token: Option<String>,
}

/// What came of the listens that waited. `left`: those that wait still; none: nothing waited. `signed_out`: Last.fm's
/// session is gone.
#[derive(uniffi::Record)]
pub struct ScrobbleSent {
    pub left: Option<String>,
    pub signed_out: bool,
}

#[derive(uniffi::Record)]
pub struct LastFmSession {
    pub session: String,
    pub user: String,
}

#[derive(Debug, uniffi::Error)]
pub enum ScrobbleFailure {
    Refused { why: String, signed_out: bool },
}

impl std::fmt::Display for ScrobbleFailure {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        let ScrobbleFailure::Refused { why, .. } = self;
        f.write_str(why)
    }
}

impl From<ScrobbleRefused> for ScrobbleFailure {
    fn from(e: ScrobbleRefused) -> ScrobbleFailure {
        ScrobbleFailure::Refused {
            why: e.why,
            signed_out: e.signed_out,
        }
    }
}

#[uniffi::export]
impl SourceNet {
    /// True: Last.fm's session is gone.
    pub fn scrobble_now_playing(&self, listen: String, to: ScrobbleKeys) -> bool {
        Send { net: &*self.0, to }.now_playing(&listen)
    }

    pub fn scrobble_waiting(&self, waiting: Option<String>, to: ScrobbleKeys) -> ScrobbleSent {
        let s = Send { net: &*self.0, to }.waiting(waiting.as_deref());
        ScrobbleSent {
            left: s.left,
            signed_out: s.signed_out,
        }
    }

    pub fn lastfm_session(
        &self,
        key: String,
        secret: String,
        user: String,
        password: String,
    ) -> Result<LastFmSession, ScrobbleFailure> {
        let (session, user) = scrobble::lastfm_session(&*self.0, &key, &secret, &user, &password)?;
        Ok(LastFmSession { session, user })
    }

    /// The user's name for a good ListenBrainz token.
    pub fn listenbrainz_user(&self, token: String) -> Result<String, ScrobbleFailure> {
        Ok(scrobble::listenbrainz_user(&*self.0, &token)?)
    }
}

/// How long the player's song has played.
#[derive(uniffi::Object)]
pub struct ScrobbleFollow(Mutex<Follow>);

#[uniffi::export]
impl ScrobbleFollow {
    #[uniffi::constructor]
    pub fn new() -> Arc<ScrobbleFollow> {
        Arc::new(ScrobbleFollow(Mutex::default()))
    }

    pub fn stop(&self) {
        hold(&self.0).stop();
    }

    pub fn on_state(
        &self,
        song: Option<ScrobbleSong>,
        playing: bool,
        spotify: bool,
        now: i64,
        wall: i64,
    ) -> ScrobbleStep {
        hold(&self.0).on_state(song, playing, spotify, now, wall)
    }
}

#[uniffi::export]
pub fn scrobble_queued(waiting: Option<String>, listen: String, lastfm: bool, listenbrainz: bool) -> String {
    scrobble::queued(waiting.as_deref(), &listen, lastfm, listenbrainz)
}

#[uniffi::export]
pub fn scrobble_count(waiting: Option<String>) -> u32 {
    scrobble::count(waiting.as_deref()) as u32
}
