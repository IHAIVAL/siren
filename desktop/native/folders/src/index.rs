//! What a scan found, kept as a file in the format of the phone's (Kotlin's NetIndex: `index.json`).

use siren_store::Kept;
use siren_text::json::{Object, Value};
use siren_text::trim;
use std::collections::BTreeMap;
use std::io;
use std::path::Path;

/// One music file. The tag fields are "" / 0 until the tags were read ([`File::tagged`]) and where they say nothing.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct File {
    /// The song's lasting id (16 hex digits): it stays when the file is moved.
    pub key: String,
    pub path: String,
    pub size: i64,
    /// ms since 1970
    pub modified: i64,
    /// When it came (s since 1970).
    pub added: i64,
    pub tagged: bool,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub album_artist: String,
    pub track: i32,
    pub disc: i32,
    pub duration_ms: i64,
}

/// A file's tags. Blank / 0: not in them.
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Tags {
    pub title: String,
    pub artist: String,
    pub album: String,
    pub album_artist: String,
    pub track: i32,
    pub disc: i32,
    pub duration_ms: i64,
}

impl File {
    /// None: it was looked at and could not be read.
    pub fn with_tags(self, t: Option<&Tags>) -> File {
        let Some(t) = t else {
            return File { tagged: true, ..self };
        };
        File {
            tagged: true,
            title: trim(&t.title).to_owned(),
            artist: trim(&t.artist).to_owned(),
            album: trim(&t.album).to_owned(),
            album_artist: trim(&t.album_artist).to_owned(),
            track: t.track,
            disc: t.disc,
            duration_ms: t.duration_ms,
            ..self
        }
    }

    fn json(&self) -> Object {
        Object::new()
            .put("k", self.key.as_str())
            .put("p", self.path.as_str())
            .put("s", self.size)
            .put("m", self.modified)
            .put("a", self.added)
            .put("tg", self.tagged)
            .put("t", self.title.as_str())
            .put("ar", self.artist.as_str())
            .put("al", self.album.as_str())
            .put("aa", self.album_artist.as_str())
            .put("tr", self.track)
            .put("dc", self.disc)
            .put("d", self.duration_ms)
    }

    fn of(v: &Value) -> Option<File> {
        let f = File {
            key: v.text("k"),
            path: v.text("p"),
            size: v.long("s", 0),
            modified: v.long("m", 0),
            added: v.long("a", 0),
            tagged: v.bool("tg", false),
            title: v.text("t"),
            artist: v.text("ar"),
            album: v.text("al"),
            album_artist: v.text("aa"),
            track: v.int("tr", 0),
            disc: v.int("dc", 0),
            duration_ms: v.long("d", 0),
        };
        (!f.key.is_empty() && !f.path.is_empty()).then_some(f)
    }
}

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Index {
    pub files: Vec<File>,
    /// Each folder's cover picture: the folder's path → the picture's.
    pub covers: BTreeMap<String, String>,
    /// When the listing ended (ms since 1970), 0: never.
    pub scanned: i64,
}

impl Index {
    pub fn written(&self) -> String {
        let covers = (self.covers.iter()).fold(Object::new(), |o, (k, v)| o.put(k, v.as_str()));
        let files: Vec<Value> = self.files.iter().map(|f| f.json().into()).collect();
        let all = Object::new()
            .put("v", 1)
            .put("scanned", self.scanned)
            .put("covers", covers)
            .put("files", Value::Array(files));
        Value::from(all).written()
    }

    pub fn of(v: &Value) -> Index {
        Index {
            files: (v.array("files").unwrap_or_default().iter())
                .filter_map(File::of)
                .collect(),
            covers: (v.get("covers").map(Value::entries).unwrap_or_default().iter())
                .map(|(k, v)| (k.clone(), v.as_text()))
                .collect(),
            scanned: v.long("scanned", 0),
        }
    }

    /// The index kept in `path`; empty when there is none or it cannot be read.
    pub fn load(path: &Path) -> Index {
        Kept::object(path).read().as_ref().map(Index::of).unwrap_or_default()
    }

    pub fn save(&self, path: &Path) -> io::Result<()> {
        siren_store::swap_in(path, &self.written(), true)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use siren_store::Scratch;

    #[test]
    fn an_index_survives_its_file() {
        let i = Index {
            files: vec![
                File {
                    key: "00112233445566aa".into(),
                    path: "Music/A/01 - 봄 \"날\".flac".into(),
                    size: 1 << 33,
                    modified: 5000,
                    added: 5,
                    ..File::default()
                }
                .with_tags(Some(&Tags {
                    title: " t ".into(),
                    artist: "a".into(),
                    album: "b".into(),
                    album_artist: "c".into(),
                    track: 1,
                    disc: 2,
                    duration_ms: 3,
                })),
            ],
            covers: [("Music/A".to_owned(), "Music/A/cover.jpg".to_owned())].into(),
            scanned: 5000,
        };
        assert_eq!(i.files[0].title, "t");
        let dir = Scratch::new("folders-index");
        let path = dir.path("index.json");
        i.save(&path).expect("saved");
        assert_eq!(Index::load(&path), i);
        assert_eq!(Index::load(&dir.path("none.json")), Index::default());
    }

    /// Written by the phone's NetIndex.save (org.json escapes the slashes on Android).
    #[test]
    fn the_phones_file_is_read() {
        let text = r#"{"v":1,"scanned":1000000,"covers":{"M\/A":"M\/A\/cover.jpg"},"files":[{"k":"a1","p":"M\/A\/x.mp3","s":100,"m":1000,"a":1000,"tg":true,"t":"T","ar":"","al":"","aa":"","tr":3,"dc":0,"d":61000},{"k":"","p":"y"}]}"#;
        let i = Index::of(&siren_text::json::read(text).expect("json"));
        assert_eq!(i.covers["M/A"], "M/A/cover.jpg");
        assert_eq!(i.files.len(), 1);
        let f = &i.files[0];
        assert_eq!(
            (f.path.as_str(), f.track, f.duration_ms, f.tagged),
            ("M/A/x.mp3", 3, 61_000, true)
        );
    }
}
