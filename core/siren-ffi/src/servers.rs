//! The user's music servers as the app keeps them (siren-sync's servers.rs).

use siren_sources::folders::names;
use siren_sync::servers::{self, Server};
use siren_text::json;
use std::collections::HashMap;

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

/// A folder as the user typed it, the way a server's paths are written.
#[uniffi::export]
pub fn server_clean_path(path: String) -> String {
    servers::clean_path(&path)
}

/// An album whose name ends in a disc's ("Best (Disc 2)").
#[derive(uniffi::Record)]
pub struct AlbumDisc {
    pub album: String,
    pub disc: i32,
}

#[uniffi::export]
pub fn album_disc(album: String) -> Option<AlbumDisc> {
    names::split_disc(&album).map(|(a, disc)| AlbumDisc { album: a.into(), disc })
}
