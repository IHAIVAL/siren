//! The user's own music servers as the app keeps them: their list ([servers_of], in the app's preferences; a password is
//! never part of it), what a scan of one found ([Index], files/net/<server>/index.json) and the songs picked to stay on
//! the phone ([kept_songs], net_keep/list.json). A song's key is in no other place: a list lost here would leave likes and
//! playlists with songs no server has.

use siren_store::Kept;
use siren_text::json::{self, Object, Value};
use siren_text::trim;
use std::collections::BTreeMap;
use std::io;
use std::path::Path;

const SMB: &str = "smb";
const SMB_PORT: i32 = 445;

/// Where a server is and which of its folders hold music ("" = all of it). [plain]: FTP without encryption, turned on by
/// the user; [pin]: the fingerprint of the server's own certificate, once trusted.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Server {
    pub id: String,
    pub kind: String,
    pub name: String,
    pub host: String,
    pub port: i32,
    pub share: String,
    pub folders: Vec<String>,
    pub user: String,
    pub domain: String,
    pub plain: bool,
    pub pin: String,
}

impl Server {
    pub fn json(&self) -> Value {
        Object::new()
            .put("id", &*self.id)
            .put("kind", &*self.kind)
            .put("name", &*self.name)
            .put("host", &*self.host)
            .put("port", self.port)
            .put("share", &*self.share)
            .put("folders", texts(&self.folders))
            .put("user", &*self.user)
            .put("domain", &*self.domain)
            .put_if(self.plain, "plain", true)
            .put_if(!self.pin.is_empty(), "pin", &*self.pin)
            .into()
    }

    /// None without an id of 8 hex digits. (A kind a newer Siren knows is left as it is, not taken for a shared folder.)
    pub fn from_json(o: &Value) -> Option<Server> {
        let id = o.text("id");
        if id.len() != 8 || !id.bytes().all(|b| matches!(b, b'0'..=b'9' | b'a'..=b'f')) {
            return None;
        }
        let mut folders: Vec<String> = Vec::new();
        for f in o.array("folders").unwrap_or_default() {
            let f = clean_path(&f.as_text());
            if !folders.contains(&f) {
                folders.push(f);
            }
        }
        if folders.is_empty() {
            folders.push(String::new());
        }
        Some(Server {
            id,
            kind: o.text_or("kind", SMB),
            name: o.text("name"),
            host: trim(&o.text("host")).into(),
            port: o.int("port", SMB_PORT),
            share: trim(&o.text("share")).into(),
            folders,
            user: o.text("user"),
            domain: o.text("domain"),
            plain: o.bool("plain", false),
            pin: o.text("pin"),
        })
    }
}

fn texts(l: &[String]) -> Value {
    Value::Array(l.iter().map(|s| Value::Text(s.clone())).collect())
}

/// A folder as the user typed it: "/", "\" and spaces trimmed, "\" made "/".
pub fn clean_path(p: &str) -> String {
    let parts: Vec<&str> = p
        .split(['\\', '/'])
        .map(trim)
        .filter(|s| !s.is_empty() && *s != ".")
        .collect();
    parts.join("/")
}

/// The servers of a kept list, as far as it can be read.
pub fn servers_of(text: &str) -> Vec<Server> {
    let list = json::read(text).ok().or_else(|| json::salvage(text));
    let Some(Value::Array(rows)) = list else {
        return Vec::new();
    };
    rows.iter().filter_map(Server::from_json).collect()
}

pub fn servers_text(l: &[Server]) -> String {
    Value::Array(l.iter().map(Server::json).collect()).written()
}

/// When each server was last changed, on whichever device; one taken away as a negative time.
pub fn stamps_of(text: &str) -> BTreeMap<String, i64> {
    match json::object(text) {
        Ok(o) => o
            .entries()
            .iter()
            .map(|(k, v)| (k.clone(), v.as_long().unwrap_or(0)))
            .collect(),
        Err(_) => BTreeMap::new(),
    }
}

pub fn stamps_text(m: &BTreeMap<String, i64>) -> String {
    Value::Object(m.iter().map(|(k, v)| (k.clone(), Value::Long(*v))).collect()).written()
}

/// One music file of a server as the scan found it. [key]: its lasting id there; the tags are "" and 0 until they were
/// read ([tagged]); [lrc]: the words beside it; [failed]: how many times its tags could not be read.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct File {
    pub key: String,
    pub path: String,
    pub size: i64,
    pub modified: i64,
    pub added: i64,
    pub tagged: bool,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub album_artist: String,
    pub track: i32,
    pub disc: i32,
    pub duration_ms: i64,
    pub lrc: String,
    pub failed: i32,
}

impl File {
    fn json(&self) -> Value {
        Object::new()
            .put("k", &*self.key)
            .put("p", &*self.path)
            .put("s", self.size)
            .put("m", self.modified)
            .put("a", self.added)
            .put("tg", self.tagged)
            .put("t", &*self.title)
            .put("ar", &*self.artist)
            .put("al", &*self.album)
            .put("aa", &*self.album_artist)
            .put("tr", self.track)
            .put("dc", self.disc)
            .put("d", self.duration_ms)
            .put_if(!self.lrc.is_empty(), "l", &*self.lrc)
            .put_if(self.failed > 0, "x", self.failed)
            .into()
    }

    fn from_json(o: &Value) -> Option<File> {
        let (key, path) = (o.text("k"), o.text("p"));
        if key.is_empty() || path.is_empty() {
            return None;
        }
        Some(File {
            key,
            path,
            size: o.long("s", 0),
            modified: o.long("m", 0),
            added: o.long("a", 0),
            tagged: o.bool("tg", false),
            title: o.text("t"),
            artist: o.text("ar"),
            album: o.text("al"),
            album_artist: o.text("aa"),
            track: o.int("tr", 0),
            disc: o.int("dc", 0),
            duration_ms: o.long("d", 0),
            lrc: o.text("l"),
            failed: o.int("x", 0),
        })
    }
}

/// What one scan of a server found: its music files, and each folder's cover picture. [scanned]: when the listing ended.
/// [emptied]: the chosen folders that had songs and have none since (ms); their songs are still in [files].
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Index {
    pub files: Vec<File>,
    pub covers: BTreeMap<String, String>,
    pub scanned: i64,
    pub emptied: BTreeMap<String, i64>,
}

impl Index {
    fn json(&self) -> Value {
        let covers = self
            .covers
            .iter()
            .map(|(k, v)| (k.clone(), Value::Text(v.clone())))
            .collect();
        let emptied = self.emptied.iter().map(|(k, v)| (k.clone(), Value::Long(*v))).collect();
        Object::new()
            .put("v", 1)
            .put("scanned", self.scanned)
            .put_if(!self.emptied.is_empty(), "emptied", Value::Object(emptied))
            .put("covers", Value::Object(covers))
            .put("files", Value::Array(self.files.iter().map(File::json).collect()))
            .into()
    }

    fn from_json(o: &Value) -> Index {
        Index {
            files: o
                .array("files")
                .unwrap_or_default()
                .iter()
                .filter_map(File::from_json)
                .collect(),
            covers: o
                .child("covers")
                .map(|c| c.entries())
                .unwrap_or_default()
                .iter()
                .map(|(k, v)| (k.clone(), v.as_text()))
                .collect(),
            scanned: o.long("scanned", 0),
            emptied: o
                .child("emptied")
                .map(|c| c.entries())
                .unwrap_or_default()
                .iter()
                .map(|(k, v)| (k.clone(), v.as_long().unwrap_or(0)))
                .collect(),
        }
    }

    /// The scan kept in [path]; empty when there is none.
    pub fn load(path: &Path) -> Index {
        read(Kept::object(path)).map_or_else(Index::default, |v| Index::from_json(&v))
    }

    pub fn save(&self, path: &Path) -> io::Result<()> {
        Kept::object(path).write(&self.json().written())
    }

    /// The scan goes, and what a write left beside it (it would come back as another place's).
    pub fn remove(path: &Path) {
        Kept::object(path).remove();
    }
}

/// The songs picked to stay on the phone, in their order: "<server>.<key>" and the file.
pub fn kept_songs(path: &Path) -> Vec<(String, File)> {
    let Some(Value::Array(rows)) = read(Kept::array(path)) else {
        return Vec::new();
    };
    rows.iter()
        .filter_map(|r| {
            let net = r.text("n");
            let dot = net.find('.')?;
            if dot == 0 || dot + 1 == net.len() {
                return None;
            }
            Some((net, File::from_json(r.child("f")?)?))
        })
        .collect()
}

pub fn keep_songs(path: &Path, l: &[(String, File)]) -> io::Result<()> {
    let rows = l
        .iter()
        .map(|(n, f)| Object::new().put("n", &**n).put("f", f.json()).into())
        .collect();
    Kept::array(path).write(&Value::Array(rows).written())
}

/// What [k] holds. A broken file is put aside at once, what could be read of it in its place: nothing remembers it until
/// the next write.
fn read(mut k: Kept) -> Option<Value> {
    let v = k.read();
    if let (true, Some(v)) = (k.is_broken(), &v) {
        // (not written: the broken file stays, and is read the same way next time)
        let _ = k.write(&v.written());
    }
    v
}

#[cfg(test)]
mod tests {
    use super::*;
    use siren_store::Scratch;
    use std::fs;

    fn file(n: i64) -> File {
        File {
            key: format!("{n:016x}"),
            path: format!("음악/{n}.flac"),
            size: 100 + n,
            ..File::default()
        }
    }

    #[test]
    fn a_list_reads_as_it_did() {
        let text = r#"[{"id":"0a1b2c3d","host":" nas ","folders":["\\A\\ B /","A/B"],"plain":true},
            {"id":"0A1B2C3D","host":"x"},{"id":"00000000","kind":"nfs","port":"2049","share":"s","pin":"aa"},7]"#;
        let l = servers_of(text);
        assert_eq!(l.len(), 2);
        assert_eq!(
            (&*l[0].host, &*l[0].kind, l[0].port, l[0].plain),
            ("nas", "smb", 445, true)
        );
        assert_eq!(l[0].folders, ["A/B"]);
        assert_eq!((&*l[1].kind, l[1].port, &*l[1].pin), ("nfs", 2049, "aa"));
        assert_eq!(l[1].folders, [""]);
        assert_eq!(servers_of(&servers_text(&l)), l);
        assert_eq!((servers_of("no").len(), servers_of("{}").len()), (0, 0));
    }

    #[test]
    fn stamps_come_back() {
        let m = stamps_of(r#"{"0a1b2c3d":5,"00000000":-7}"#);
        assert_eq!((m["0a1b2c3d"], m["00000000"]), (5, -7));
        assert_eq!(stamps_of(&stamps_text(&m)), m);
        assert!(stamps_of("").is_empty());
    }

    #[test]
    fn a_scan_cut_short_keeps_its_songs_and_the_broken_copy() {
        let d = Scratch::new("net");
        let p = d.path("index.json");
        let i = Index {
            files: (0..4).map(file).collect(),
            covers: BTreeMap::from([("음악".into(), "음악/cover.jpg".into())]),
            scanned: 9,
            emptied: BTreeMap::from([(String::new(), 7)]),
        };
        i.save(&p).unwrap();
        assert_eq!(Index::load(&p), i);
        let whole = fs::read_to_string(&p).unwrap();
        let cut = &whole[..whole.find(&file(3).key).unwrap()];
        fs::write(&p, cut).unwrap();
        let back = Index::load(&p);
        assert_eq!((&back.files[..], &back.covers), (&i.files[..3], &i.covers));
        assert_eq!(fs::read_to_string(d.path("index.json.broken")).unwrap(), cut);
        assert_eq!(Index::load(&p), back);
        fs::write(d.path("index.json.tmp"), &whole).unwrap();
        Index::remove(&p);
        assert_eq!(Index::load(&p), Index::default());
    }

    #[test]
    fn the_songs_picked_keep_their_order() {
        let d = Scratch::new("net_keep");
        let p = d.path("list.json");
        let l: Vec<_> = [3, 1, 2].map(|n| (format!("0a1b2c3d.{n:016x}"), file(n))).into();
        keep_songs(&p, &l).unwrap();
        assert_eq!(kept_songs(&p), l);
        fs::write(
            &p,
            r#"[{"n":"x"},{"n":".a","f":{"k":"a","p":"b"}},{"n":"a.b","f":{"k":"a","p":"b"}},{"n":"a.c"}]"#,
        )
        .unwrap();
        assert_eq!(kept_songs(&p).len(), 1);
    }
}
