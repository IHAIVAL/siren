//! A shared playlist and its songs, and their JSON: files/unified_playlists_v1.json and what goes to the user's other
//! devices.

use siren_text::json::{Object, Value};
use std::collections::BTreeMap;
use std::sync::Arc;

/// The liked songs' playlist.
pub const LIKED: &str = "upl_liked";
pub const SPOTIFY: &str = "spotify";
pub const LOCAL: &str = "local";
pub const YTM: &str = "ytm";
/// A YouTube Music song's uri: this and its video id.
const YTM_URI: &str = "ytm:";

/// One song of a shared playlist.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Entry {
    pub source: String,
    /// The source's own id: a Spotify track id, MediaStore's number, a YouTube Music video id.
    pub id: String,
    pub uri: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub art: String,
    pub artist_uri: String,
    pub album_uri: String,
    pub isrc: String,
    pub duration_ms: i64,
    /// The row's own id, the same on every device; when it was put in; for a song on a phone, the device whose file it is,
    /// and, for another device's file, its number and uri there.
    pub rid: String,
    pub at: i64,
    pub dev: String,
    pub oid: String,
    pub ouri: String,
}

/// The place a file in one of a PC's own folders has in its id ("net.<this>.<key>"), where a music server's song has the server.
const FOLDERS: &str = "net.00000000.";

/// The place a file on another of the user's devices has there, before that device's id: this device plays it from there.
const LINK: &str = "net.link.";
/// The same in its uri.
const LINK_URI: &str = "net:link.";

/// A song id of a music server's: the same song on every device that has the server. A file in a PC's folders is that PC's
/// alone, and one on another device ([`of_link`]) that device's.
pub fn of_server(id: &str) -> bool {
    id.starts_with("net.") && !id.starts_with(FOLDERS) && !id.starts_with(LINK)
}

/// The device whose file it is and its id there, when the song is played from another of the user's devices
/// ("net.link.<device>.<id>").
pub fn of_link(id: &str) -> Option<(&str, &str)> {
    id.strip_prefix(LINK)?.split_once('.')
}

/// The song file `id` of the device `dev` as it is played on another: its id there and its uri ([`of_link`] reads the id).
pub fn in_link(dev: &str, id: &str) -> (String, String) {
    (format!("{LINK}{dev}.{id}"), format!("{LINK_URI}{dev}.{id}"))
}

/// Such a file in a playlist of a Siren up to 27.0102.2, where nothing could play it: "sirenlink://<device>/<id>".
pub fn of_stand_in(uri: &str) -> Option<(&str, &str)> {
    uri.strip_prefix("sirenlink://")?
        .split_once('/')
        .filter(|(dev, id)| !dev.is_empty() && !id.is_empty())
}

impl Entry {
    pub fn is_local(&self) -> bool {
        self.source == LOCAL
    }

    /// A song of a music server ("net.<server>.<key>"): the same id on every device that has the server. A file in a PC's own
    /// folders and one of another device's go by such an id too ([`of_server`] tells them apart).
    pub fn is_net(&self) -> bool {
        self.is_local() && self.id.starts_with("net.")
    }

    /// The player's id of this song; None when it has none.
    pub fn track_id(&self) -> Option<String> {
        let id = if self.id.is_empty() {
            self.uri.rsplit(':').next().unwrap_or_default()
        } else {
            &self.id
        };
        let source = match self.source.as_str() {
            LOCAL => LOCAL,
            YTM => YTM,
            _ => SPOTIFY,
        };
        (!id.is_empty()).then(|| format!("{source}:{id}"))
    }

    pub fn json(&self) -> Value {
        Object::new()
            .put("source", &*self.source)
            .put("id", &*self.id)
            .put("uri", &*self.uri)
            .put("title", &*self.title)
            .put("artist", &*self.artist)
            .put("album", &*self.album)
            .put("art", &*self.art)
            .put("artistUri", &*self.artist_uri)
            .put("albumUri", &*self.album_uri)
            .put("isrc", &*self.isrc)
            .put("durationMs", self.duration_ms)
            .put_if(!self.rid.is_empty(), "rid", &*self.rid)
            .put_if(self.at != 0, "at", self.at)
            .put_if(!self.dev.is_empty(), "dev", &*self.dev)
            .put_if(!self.oid.is_empty(), "oid", &*self.oid)
            .put_if(!self.oid.is_empty(), "ouri", &*self.ouri)
            .into()
    }

    /// None for a row without a uri, or a YouTube Music song whose video id is not whole.
    pub fn from_json(o: &Value) -> Option<Entry> {
        if !o.is_object() {
            return None;
        }
        let mut e = Entry {
            source: o.text_or("source", SPOTIFY),
            id: o.text("id"),
            uri: o.text("uri"),
            title: o.text("title"),
            artist: o.text("artist"),
            album: o.text("album"),
            art: o.text("art"),
            artist_uri: o.text("artistUri"),
            album_uri: o.text("albumUri"),
            isrc: o.text("isrc"),
            duration_ms: o.long("durationMs", 0),
            rid: o.text("rid"),
            at: o.long("at", 0),
            dev: o.text("dev"),
            oid: o.text("oid"),
            ouri: o.text("ouri"),
        };
        if e.uri.is_empty() {
            return None;
        }
        if e.source == YTM || e.uri.starts_with(YTM_URI) {
            let v = if e.id.is_empty() {
                e.uri.strip_prefix(YTM_URI).unwrap_or(&e.uri).to_owned()
            } else {
                e.id
            };
            if !is_video_id(&v) {
                return None;
            }
            e.source = YTM.into();
            e.uri = format!("{YTM_URI}{v}");
            e.id = v;
        } else if e.is_local()
            && let Some((dev, id)) = of_stand_in(&e.uri)
        {
            (e.id, e.uri) = in_link(dev, id);
        }
        Some(e)
    }
}

/// A YouTube video's id: 11 characters.
pub fn is_video_id(s: &str) -> bool {
    s.len() == 11 && s.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_' || b == b'-')
}

/// One shared playlist.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Playlist {
    pub id: String,
    pub name: String,
    pub desc: String,
    /// The chosen picture: a photo's key ("file://…/covers/<id>.jpg?v=…") or one of the songs' pictures; "" the first song's.
    pub cover: String,
    pub tracks: Vec<Arc<Entry>>,
    /// When the name and description were set, the cover chosen, and the songs last put in another order (and where).
    pub name_at: i64,
    pub cover_at: i64,
    pub order_at: i64,
    pub order_by: String,
    /// The rows taken out: row id → when.
    pub gone: BTreeMap<String, i64>,
}

impl Playlist {
    /// The playlist's picture, "" none.
    pub fn cover_art(&self) -> &str {
        let of_song = || self.tracks.iter().map(|e| &*e.art).find(|a| !a.is_empty());
        if self.cover.is_empty() {
            of_song().unwrap_or_default()
        } else {
            &self.cover
        }
    }

    pub fn json(&self) -> Value {
        let gone = Value::Object(self.gone.iter().map(|(k, v)| (k.clone(), Value::Long(*v))).collect());
        Object::new()
            .put("id", &*self.id)
            .put("name", &*self.name)
            .put("desc", &*self.desc)
            .put("cover", &*self.cover)
            .put("tracks", Value::Array(self.tracks.iter().map(|e| e.json()).collect()))
            .put_if(self.name_at != 0, "nameAt", self.name_at)
            .put_if(self.cover_at != 0, "coverAt", self.cover_at)
            .put_if(self.order_at != 0, "orderAt", self.order_at)
            .put_if(self.order_at != 0, "orderBy", &*self.order_by)
            .put_if(!self.gone.is_empty(), "gone", gone)
            .into()
    }

    /// None without an id or a name.
    pub fn from_json(o: &Value) -> Option<Playlist> {
        let (id, name) = (o.text("id"), o.text("name"));
        if id.is_empty() || name.is_empty() {
            return None;
        }
        Some(Playlist {
            id,
            name,
            desc: o.text("desc"),
            cover: o.text("cover"),
            tracks: o
                .array("tracks")
                .unwrap_or_default()
                .iter()
                .filter_map(Entry::from_json)
                .map(Arc::new)
                .collect(),
            name_at: o.long("nameAt", 0),
            cover_at: o.long("coverAt", 0),
            order_at: o.long("orderAt", 0),
            order_by: o.text("orderBy"),
            gone: o
                .child("gone")
                .map(|g| {
                    g.entries()
                        .iter()
                        .map(|(k, v)| (k.clone(), v.as_long().unwrap_or(0)))
                        .collect()
                })
                .unwrap_or_default(),
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_row_nothing_could_play_is_the_song_on_its_device() {
        let old = r#"{"source":"local","id":"xdevAdevA_12","uri":"sirenlink://devAdevA1/12","title":"Snow","dev":"devAdevA1","oid":"12","ouri":"content://12"}"#;
        let e = Entry::from_json(&siren_text::json::object(old).unwrap()).unwrap();
        assert_eq!((&*e.id, &*e.uri), ("net.link.devAdevA1.12", "net:link.devAdevA1.12"));
        assert_eq!((&*e.dev, &*e.oid, &*e.ouri), ("devAdevA1", "12", "content://12"));
        assert_eq!(of_link(&e.id), Some(("devAdevA1", "12")));
        assert_eq!(Entry::from_json(&e.json()), Some(e));
    }
}
