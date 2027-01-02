//! Spotify's answers about what plays, read: the Web API's `/me/player`, its queue and devices, and the in-app player's
//! own states (the Web Playback SDK's).

use crate::device_names::connect_name;
use crate::spotify::{Device, Heard, is_sibling};
use crate::state::{Repeat, Track};
use siren_text::json::{self, Value};
use std::cmp::Reverse;

/// The cover size asked for the player (px wide).
const ART_PX: i32 = 640;

fn repeat_of(s: &str) -> Repeat {
    match s {
        "context" => Repeat::All,
        "track" => Repeat::One,
        _ => Repeat::Off,
    }
}

/// A picture's address and how wide it is.
#[derive(Debug, Clone, PartialEq)]
pub struct Image {
    pub url: String,
    pub width: i32,
}

/// The image closest to `px` wide, not narrower where one is.
pub fn image(mut images: Vec<Image>, px: i32) -> Option<String> {
    images.sort_by_key(|i| i.width);
    let i = images.iter().position(|i| i.width >= px);
    let i = i.unwrap_or(images.len().saturating_sub(1));
    images.into_iter().nth(i).map(|i| i.url)
}

/// The list `images` of `o`.
fn images(o: &Value) -> Vec<Image> {
    let one = |i: &Value| Image {
        url: i.text("url"),
        width: i.int("width", 0),
    };
    objects(o, "images").map(one).filter(|i| !i.url.is_empty()).collect()
}

fn objects<'a>(o: &'a Value, name: &str) -> impl Iterator<Item = &'a Value> {
    let list = o.array(name).unwrap_or_default();
    list.iter().filter(|v| v.is_object())
}

fn not_empty(s: String) -> Option<String> {
    Some(s).filter(|s| !s.is_empty())
}

/// A Web API track (or episode).
pub fn track(o: &Value) -> Option<Track> {
    let id = not_empty(o.text("id"))?;
    let artists = o.array("artists").unwrap_or_default();
    let names: Vec<String> = artists.iter().map(|a| a.text("name")).collect();
    let album = o.child("album");
    let said = |name: &str| album.map(|a| a.text(name)).unwrap_or_default();
    let pictures = album.filter(|a| a.array("images").is_some()).unwrap_or(o);
    Some(Track {
        id: format!("spotify:{id}"),
        title: o.text("name"),
        artist: names.join(", "),
        album: said("name"),
        duration_ms: o.long("duration_ms", 0),
        art: image(images(pictures), ART_PX),
        liked: false,
        album_id: said("id"),
        artist_id: artists.first().map(|a| a.text("id")).unwrap_or_default(),
        app_liked: false,
    })
}

/// `korean`: the language of its product's name.
pub fn device(o: &Value, korean: bool) -> Option<Device> {
    Some(Device {
        id: not_empty(o.text("id"))?,
        name: connect_name(&o.text("name"), korean),
        kind: o.text("type"),
        active: o.bool("is_active", false),
        restricted: o.bool("is_restricted", false),
        // (one that can't be made louder from afar says so; an answer without the word is from before there was one)
        volume: if o.bool("supports_volume", true) {
            o.int("volume_percent", -1).clamp(-1, 100)
        } else {
            -1
        },
    })
}

/// A `/me/player` answer; empty: no session anywhere.
pub fn player(o: &Value, korean: bool) -> Option<Heard> {
    if o.entries().is_empty() {
        return None;
    }
    Some(Heard {
        track: o.child("item").and_then(track),
        playing: o.bool("is_playing", false),
        position_ms: o.long("progress_ms", 0),
        shuffle: o.bool("shuffle_state", false),
        repeat: repeat_of(&o.text("repeat_state")),
        context_uri: o.child("context").and_then(|c| not_empty(c.text("uri"))),
        device: o.child("device").and_then(|d| device(d, korean)),
    })
}

/// The songs of a `/me/player/queue` answer.
pub fn queue(o: &Value) -> Vec<Track> {
    objects(o, "queue").filter_map(track).collect()
}

/// The devices of a `/me/player/devices` answer.
pub fn devices(o: &Value, korean: bool) -> Vec<Device> {
    objects(o, "devices").filter_map(|d| device(d, korean)).collect()
}

/// The Connect list without the official Spotify app on phones and tablets: one that is not a Siren player is left out
/// unless it is the one playing, so that where the sound is stays visible. So is this phone's other Siren app: no place to
/// send music to.
pub fn is_shown(d: &Device, own_id: Option<&str>, own_name: &str) -> bool {
    let handheld = ["Smartphone", "Tablet"].iter().any(|k| d.kind.eq_ignore_ascii_case(k));
    d.active || !is_sibling(&d.id, &d.name, own_id, own_name) && (!handheld || d.name.starts_with("Siren"))
}

/// One `player_state_changed` of the in-app player, as its page sends it.
#[derive(Debug, Clone, PartialEq)]
pub struct SdkState {
    pub paused: bool,
    pub position_ms: i64,
    pub duration_ms: i64,
    pub shuffle: bool,
    /// 0 off, 1 context, 2 track.
    pub repeat_mode: i32,
    pub context_uri: String,
    pub track_id: String,
    pub track_uri: String,
    pub name: String,
    pub album: String,
    pub album_uri: String,
    pub artists: Vec<String>,
    pub artist_uris: Vec<String>,
    /// Widest first.
    pub images: Vec<Image>,
    /// The songs it plays next (up to two: queued songs, the place's next ones, autoplay's), each as a state of its own.
    pub next: Vec<SdkState>,
}

impl SdkState {
    pub fn parse(json: &str) -> Option<SdkState> {
        json::object(json).ok().map(|o| SdkState::of(&o))
    }

    fn of(o: &Value) -> SdkState {
        let artists = || objects(o, "artists");
        let mut images = images(o);
        images.sort_by_key(|i| Reverse(i.width));
        SdkState {
            paused: o.bool("paused", true),
            position_ms: o.long("position", 0),
            duration_ms: o.long("duration", 0),
            shuffle: o.bool("shuffle", false),
            repeat_mode: o.int("repeat_mode", 0),
            context_uri: o.text("context_uri"),
            track_id: o.text("id"),
            track_uri: o.text("uri"),
            name: o.text("name"),
            album: o.text("album_name"),
            album_uri: o.text("album_uri"),
            artists: artists().map(|a| a.text("name")).collect(),
            artist_uris: artists().filter_map(|a| not_empty(a.text("uri"))).collect(),
            images,
            next: objects(o, "next")
                .map(SdkState::of)
                .filter(|s| !s.track_id.is_empty())
                .collect(),
        }
    }

    /// Its song; None: it names none.
    pub fn track(self) -> Option<Track> {
        let id = not_empty(self.track_id)?;
        let after = |uri: &str, kind: &str| uri.split_once(kind).map_or("", |(_, id)| id).to_owned();
        let artist = self.artist_uris.first();
        Some(Track {
            id: format!("spotify:{id}"),
            title: self.name,
            artist: self.artists.join(", "),
            album: self.album,
            duration_ms: self.duration_ms,
            art: image(self.images, ART_PX),
            liked: false,
            album_id: after(&self.album_uri, "spotify:album:"),
            artist_id: artist.map(|a| after(a, "spotify:artist:")).unwrap_or_default(),
            app_liked: false,
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_device_that_takes_no_volume_from_afar_has_none() {
        for (said, volume) in [
            (r#""volume_percent":64"#, 64),
            (r#""volume_percent":64,"supports_volume":true"#, 64),
            (r#""volume_percent":64,"supports_volume":false"#, -1),
            (r#""volume_percent":null,"supports_volume":true"#, -1),
        ] {
            let o = json::object(&format!(r#"{{"id":"a","name":"TV",{said}}}"#)).unwrap();
            assert_eq!(device(&o, false).unwrap().volume, volume, "{said}");
        }
    }
}
