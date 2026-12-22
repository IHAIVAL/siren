//! The user's music servers as the app keeps them (siren-sync's servers.rs).

use siren_sync::servers::{self, File, Index, Server};
use siren_text::json;
use std::collections::HashMap;
use std::path::Path;

#[uniffi::remote(Record)]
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

/// One music file of a server ([File]).
#[derive(uniffi::Record)]
pub struct ServerFile {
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

/// What one scan of a server found ([Index]).
#[derive(uniffi::Record)]
pub struct ServerIndex {
    pub files: Vec<ServerFile>,
    pub covers: HashMap<String, String>,
    pub scanned: i64,
}

/// A song picked to stay on the phone: "<server>.<key>" and its file.
#[derive(uniffi::Record)]
pub struct StayingSong {
    pub net: String,
    pub file: ServerFile,
}

impl From<File> for ServerFile {
    fn from(f: File) -> ServerFile {
        ServerFile {
            key: f.key,
            path: f.path,
            size: f.size,
            modified: f.modified,
            added: f.added,
            tagged: f.tagged,
            title: f.title,
            artist: f.artist,
            album: f.album,
            album_artist: f.album_artist,
            track: f.track,
            disc: f.disc,
            duration_ms: f.duration_ms,
            lrc: f.lrc,
            failed: f.failed,
        }
    }
}

impl From<ServerFile> for File {
    fn from(f: ServerFile) -> File {
        File {
            key: f.key,
            path: f.path,
            size: f.size,
            modified: f.modified,
            added: f.added,
            tagged: f.tagged,
            title: f.title,
            artist: f.artist,
            album: f.album,
            album_artist: f.album_artist,
            track: f.track,
            disc: f.disc,
            duration_ms: f.duration_ms,
            lrc: f.lrc,
            failed: f.failed,
        }
    }
}

#[uniffi::export]
pub fn server_json(s: Server) -> String {
    s.json().written()
}

#[uniffi::export]
pub fn server_of_json(text: String) -> Option<Server> {
    Server::from_json(&json::read(&text).ok()?)
}

#[uniffi::export]
pub fn servers_json(l: Vec<Server>) -> String {
    servers::servers_text(&l)
}

#[uniffi::export]
pub fn servers_of_json(text: String) -> Vec<Server> {
    servers::servers_of(&text)
}

/// When each server was last changed; one taken away as a negative time.
#[uniffi::export]
pub fn server_stamps_of(text: String) -> HashMap<String, i64> {
    servers::stamps_of(&text).into_iter().collect()
}

#[uniffi::export]
pub fn server_stamps_json(m: HashMap<String, i64>) -> String {
    servers::stamps_text(&m.into_iter().collect())
}

#[uniffi::export]
pub fn server_index_read(path: String) -> ServerIndex {
    let i = Index::load(Path::new(&path));
    ServerIndex {
        files: i.files.into_iter().map(ServerFile::from).collect(),
        covers: i.covers.into_iter().collect(),
        scanned: i.scanned,
    }
}

#[uniffi::export]
pub fn server_index_write(path: String, i: ServerIndex) -> bool {
    let i = Index {
        files: i.files.into_iter().map(File::from).collect(),
        covers: i.covers.into_iter().collect(),
        scanned: i.scanned,
    };
    i.save(Path::new(&path)).is_ok()
}

#[uniffi::export]
pub fn server_index_remove(path: String) {
    Index::remove(Path::new(&path));
}

#[uniffi::export]
pub fn staying_songs_read(path: String) -> Vec<StayingSong> {
    servers::kept_songs(Path::new(&path))
        .into_iter()
        .map(|(net, f)| StayingSong { net, file: f.into() })
        .collect()
}

#[uniffi::export]
pub fn staying_songs_write(path: String, l: Vec<StayingSong>) -> bool {
    let l: Vec<_> = l.into_iter().map(|s| (s.net, s.file.into())).collect();
    servers::keep_songs(Path::new(&path), &l).is_ok()
}
