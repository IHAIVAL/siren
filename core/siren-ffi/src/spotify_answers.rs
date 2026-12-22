//! What Spotify says is playing and where (siren-play, spotify_answers), and the devices' names.

use siren_play::device_names;
use siren_play::spotify::{Device, Heard};
use siren_play::spotify_answers::{self as answers, Image as CoverImage, SdkState as PlayerState};
use siren_play::state::Track;
use siren_text::json;

#[uniffi::remote(Record)]
pub struct CoverImage {
    pub url: String,
    pub width: i32,
}

#[uniffi::remote(Record)]
pub struct PlayerState {
    pub paused: bool,
    pub position_ms: i64,
    pub duration_ms: i64,
    pub shuffle: bool,
    pub repeat_mode: i32,
    pub context_uri: String,
    pub track_id: String,
    pub track_uri: String,
    pub name: String,
    pub album: String,
    pub album_uri: String,
    pub artists: Vec<String>,
    pub artist_uris: Vec<String>,
    pub images: Vec<CoverImage>,
    pub next: Vec<PlayerState>,
}

/// The image closest to `px` wide, not narrower where one is.
#[uniffi::export]
pub fn cover_of_width(images: Vec<CoverImage>, px: i32) -> Option<String> {
    answers::image(images, px)
}

/// One `player_state_changed` of the in-app player, as its page sends it.
#[uniffi::export]
pub fn spotify_player_state(json: String) -> Option<PlayerState> {
    PlayerState::parse(&json)
}

/// The song of such a state.
#[uniffi::export]
pub fn spotify_player_song(state: PlayerState) -> Option<Track> {
    state.track()
}

/// A Web API track (or episode).
#[uniffi::export]
pub fn spotify_track(json: String) -> Option<Track> {
    answers::track(&json::object(&json).ok()?)
}

/// A `/me/player` answer.
#[uniffi::export]
pub fn spotify_heard(json: String, korean: bool) -> Option<Heard> {
    answers::player(&json::object(&json).ok()?, korean)
}

/// A `/me/player/queue` answer.
#[uniffi::export]
pub fn spotify_queue(json: String) -> Vec<Track> {
    json::object(&json).map(|o| answers::queue(&o)).unwrap_or_default()
}

/// A `/me/player/devices` answer.
#[uniffi::export]
pub fn spotify_devices(json: String, korean: bool) -> Vec<Device> {
    json::object(&json)
        .map(|o| answers::devices(&o, korean))
        .unwrap_or_default()
}

/// Those of them that the Connect list shows.
#[uniffi::export]
pub fn spotify_shown_devices(all: Vec<Device>, own_id: Option<String>, own_name: String) -> Vec<Device> {
    let is_shown = |d: &Device| answers::is_shown(d, own_id.as_deref(), &own_name);
    all.into_iter().filter(is_shown).collect()
}

/// A product's official name, of its model code.
#[uniffi::export]
pub fn device_official_name(raw: String, manufacturer: String, korean: bool) -> String {
    device_names::resolve(&raw, &manufacturer, korean)
}
