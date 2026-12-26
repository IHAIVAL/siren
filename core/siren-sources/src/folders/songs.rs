//! A server's scanned files as the phone's songs (docs/NETWORK_SOURCES_PLAN.md 4.2, 4.3): no new source, ids
//! "net:<server>.<key>", albums "lalbumn:<server>:<hash>" (an album key, so every page treats them as the phone's albums).
//!
//! What a file's tags lack comes from its names: the title from the file name ("01 - Title"), the album from its folder (a
//! "CD 2" folder: the one above it), the artist from the folder above the album's.

use super::fs::{last, parent};
use super::names;
use siren_play::song::PhoneSong;
use siren_sync::servers::{File, Server};
use siren_text::is_blank;
use std::collections::{BTreeMap, HashMap};

const ALBUM: &str = "lalbumn:";

/// An album's picture: the folder's own `cover`, else the one in its first song.
#[derive(Clone, Debug, Default, PartialEq)]
pub(super) struct Picture {
    pub server: String,
    pub cover: Option<String>,
    pub song: String,
}

/// How the songs are named.
pub(super) struct Naming {
    /// The words for an artist nobody knows.
    pub unknown: String,
    /// The discs of an album are one album.
    pub merge: bool,
}

fn or<'a>(a: &'a str, b: &'a str) -> &'a str {
    if is_blank(a) { b } else { a }
}

/// What the user sees for a server: its name, else "host/share".
fn label(s: &Server) -> String {
    match (is_blank(&s.name), s.share.is_empty()) {
        (false, _) => s.name.clone(),
        (true, true) => s.host.clone(),
        (true, false) => format!("{}/{}", s.host, s.share),
    }
}

/// An album key's picture on the phone: its server and its name there.
pub(super) fn picture_of(album: &str) -> Option<(&str, &str)> {
    let (server, hash) = album.strip_prefix(ALBUM)?.split_once(':')?;
    let safe = |s: &str| (8..=16).contains(&s.len()) && s.bytes().all(|b| matches!(b, b'0'..=b'9' | b'a'..=b'f'));
    (safe(server) && safe(hash)).then_some((server, hash))
}

pub(super) fn album_key(server: &str, hash: &str) -> String {
    format!("{ALBUM}{server}:{hash}")
}

/// Where a song stands on its album.
fn order(t: &PhoneSong) -> i64 {
    i64::from(t.disc) * 10_000 + i64::from(if t.track_no == 0 { 9999 } else { t.track_no })
}

/// The server's songs into `out`, their albums' pictures into `pictures`; `art`: an album key's picture key.
pub(super) fn of<'a>(
    s: &Server,
    files: impl Iterator<Item = &'a File>,
    covers: &BTreeMap<String, String>,
    naming: &Naming,
    art: &dyn Fn(&str) -> String,
    out: &mut Vec<PhoneSong>,
    pictures: &mut HashMap<String, Picture>,
) {
    let chosen = |dir: &str| s.folders.iter().any(|f| f == dir);
    let mut firsts: HashMap<String, (i64, &File)> = HashMap::new();
    for f in files {
        let dir = parent(&f.path);
        let disc_dir = names::disc_dir(last(dir));
        let album_dir = if disc_dir > 0 && naming.merge { parent(dir) } else { dir };
        let named = names::from_name(last(&f.path));
        let folder = Some(names::shown(last(album_dir)))
            .filter(|n| !n.is_empty())
            .unwrap_or_else(|| label(s));
        let album = or(&f.album, &folder);
        let split = names::split_disc(album).filter(|_| naming.merge);
        let base = split.map_or(album, |s| s.0);
        let who = or(&f.album_artist, "");
        let of = if who.is_empty() {
            format!("dir:{album_dir}")
        } else {
            who.to_lowercase()
        };
        let key = album_key(&s.id, &names::hash(&format!("{}\u{1}{of}", base.to_lowercase())));
        let above = parent(album_dir);
        let by_folder = names::shown(last(above));
        let by_folder = if by_folder.is_empty() || chosen(album_dir) || chosen(above) {
            &naming.unknown
        } else {
            &by_folder
        };
        let disc = [f.disc, named.disc, disc_dir].into_iter().find(|d| *d > 0);
        let net = format!("{}.{}", s.id, f.key);
        let song = PhoneSong {
            uri: format!("net:{net}"),
            title: or(&f.title, &named.title).into(),
            artist: or(or(&f.artist, &f.album_artist), by_folder).into(),
            album: album.into(),
            duration_ms: f.duration_ms,
            added: f.added,
            disc: disc.unwrap_or(split.map_or(0, |s| s.1)),
            track_no: if f.track > 0 { f.track } else { named.track },
            album_group: split.map(|s| s.0.into()),
            art: art(&key),
            net: Some(net),
            album_key: key.clone(),
            ..PhoneSong::default()
        };
        let at = order(&song);
        out.push(song);
        let first = firsts.entry(key).or_insert((at, f));
        if at < first.0 {
            *first = (at, f);
        }
    }
    for (key, (_, f)) in firsts {
        let dir = parent(&f.path);
        let above = || covers.get(parent(dir)).filter(|_| names::disc_dir(last(dir)) > 0);
        let picture = Picture {
            server: s.id.clone(),
            cover: covers.get(dir).or_else(above).cloned(),
            song: f.path.clone(),
        };
        pictures.insert(key, picture);
    }
}

/// What stands before the id of another of the user's devices where a server's id is: its song is played from there.
const OTHER: &str = "link.";

/// "<server>.<key>" into its parts, "link.<device>.<id there>" too; None when it is not one.
pub(super) fn split(net: &str) -> Option<(&str, &str)> {
    let from = if net.starts_with(OTHER) { OTHER.len() } else { 0 };
    let dot = from + net[from..].find('.')?;
    let (server, key) = (&net[..dot], &net[dot + 1..]);
    (dot > from && !key.is_empty()).then_some((server, key))
}

/// The device a `server` of [`split`] is, when it is one.
pub(super) fn other(server: &str) -> Option<&str> {
    server.strip_prefix(OTHER)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn f(path: &str) -> File {
        File {
            key: names::hash(path),
            path: path.into(),
            size: 100,
            modified: 1,
            added: 500,
            duration_ms: 1000,
            ..File::default()
        }
    }

    fn tagged(path: &str, title: &str, album: &str, album_artist: &str) -> File {
        File {
            tagged: true,
            title: title.into(),
            album: album.into(),
            album_artist: album_artist.into(),
            ..f(path)
        }
    }

    fn songs_as(files: &[File], covers: &[(&str, &str)], merge: bool) -> (Vec<PhoneSong>, HashMap<String, Picture>) {
        let s = Server {
            id: "0a1b2c3d".into(),
            name: "PC".into(),
            host: "pc".into(),
            share: "Music".into(),
            folders: vec!["Albums".into()],
            ..Server::default()
        };
        let naming = Naming {
            unknown: "Unknown".into(),
            merge,
        };
        let covers = covers.iter().map(|c| (c.0.into(), c.1.into())).collect();
        let (mut out, mut pics) = (Vec::new(), HashMap::new());
        of(
            &s,
            files.iter(),
            &covers,
            &naming,
            &|k| format!("art:{k}"),
            &mut out,
            &mut pics,
        );
        (out, pics)
    }

    fn songs(files: &[File]) -> Vec<PhoneSong> {
        songs_as(files, &[], true).0
    }

    #[test]
    fn ids_are_the_servers_and_the_keys() {
        let t = &songs(&[File {
            key: "00112233445566aa".into(),
            ..f("Albums/Artist/Album/01 - One.flac")
        }])[0];
        assert_eq!(t.net.as_deref(), Some("0a1b2c3d.00112233445566aa"));
        assert_eq!(t.uri, "net:0a1b2c3d.00112233445566aa");
        assert_eq!(t.id, 0);
        assert!(t.album_key.starts_with("lalbumn:0a1b2c3d:"));
        assert_eq!(t.art, format!("art:{}", t.album_key));
        assert_eq!(picture_of(&t.album_key).unwrap().0, "0a1b2c3d");
        assert_eq!(
            split("0a1b2c3d.00112233445566aa"),
            Some(("0a1b2c3d", "00112233445566aa"))
        );
    }

    #[test]
    fn names_fill_what_the_tags_lack() {
        let t = &songs(&[f("Albums/Artist/Album/03 - Three.flac")])[0];
        assert_eq!(
            (&*t.title, t.track_no, &*t.album, &*t.artist),
            ("Three", 3, "Album", "Artist")
        );
        // (straight in a chosen folder: no artist from a folder name)
        let u = &songs(&[f("Albums/Song.mp3")])[0];
        assert_eq!((&*u.artist, &*u.album), ("Unknown", "Albums"));
    }

    #[test]
    fn tags_win() {
        let t = &songs(&[File {
            artist: "Who".into(),
            track: 9,
            ..tagged("Albums/x/y/01 - a.flac", "Real", "LP", "")
        }])[0];
        assert_eq!((&*t.title, &*t.artist, &*t.album, t.track_no), ("Real", "Who", "LP", 9));
    }

    #[test]
    fn albums_by_album_artist_across_folders_else_by_folder() {
        let a = songs(&[
            tagged("Albums/A/LP/1.flac", "1", "LP", "Band"),
            tagged("Albums/B/LP/2.flac", "2", "LP", "Band"),
            tagged("Albums/C/Hits/1.flac", "3", "Hits", ""),
            tagged("Albums/D/Hits/1.flac", "4", "Hits", ""),
        ]);
        assert_eq!(a[0].album_key, a[1].album_key);
        // (same name, no album artist, other folders: two albums)
        assert_ne!(a[2].album_key, a[3].album_key);
    }

    #[test]
    fn disc_folders_are_one_album_when_merging() {
        let l = [
            f("Albums/Band/Live/CD1/01 - a.flac"),
            f("Albums/Band/Live/CD2/01 - b.flac"),
        ];
        let (s, pics) = songs_as(&l, &[("Albums/Band/Live", "Albums/Band/Live/cover.jpg")], true);
        assert_eq!(s[0].album_key, s[1].album_key);
        assert_eq!((s[0].disc, s[1].disc), (1, 2));
        assert_eq!((&*s[0].album, &*s[0].artist), ("Live", "Band"));
        let p = &pics[&s[0].album_key];
        assert_eq!(p.cover.as_deref(), Some("Albums/Band/Live/cover.jpg"));
        assert_eq!(p.song, "Albums/Band/Live/CD1/01 - a.flac");
        let apart = songs_as(&l, &[], false).0;
        assert_ne!(apart[0].album_key, apart[1].album_key);
    }

    #[test]
    fn disc_names_in_album_tags_merge_too() {
        let l = songs(&[
            tagged("Albums/x/1.flac", "a", "Best (Disc 1)", "Z"),
            tagged("Albums/y/1.flac", "b", "Best (Disc 2)", "Z"),
        ]);
        assert_eq!(l[0].album_key, l[1].album_key);
        assert_eq!(l[0].album_group.as_deref(), Some("Best"));
        assert_eq!((l[0].disc, l[1].disc), (1, 2));
    }

    #[test]
    fn an_album_without_a_folder_picture_uses_its_first_song() {
        let (_, pics) = songs_as(&[f("Albums/A/LP/02 - b.flac"), f("Albums/A/LP/01 - a.flac")], &[], true);
        let p = pics.values().next().unwrap();
        assert_eq!((pics.len(), &p.cover, &*p.song), (1, &None, "Albums/A/LP/01 - a.flac"));
    }

    #[test]
    fn split_refuses_odd_tokens() {
        for n in ["nodot", ".x", "x.", "link.", "link.abc", "link..1", "link.abc."] {
            assert_eq!(split(n), None);
        }
        assert_eq!(split("link.abc.net.00000000.12"), Some(("link.abc", "net.00000000.12")));
        assert_eq!((other("link.abc"), other("0a1b2c3d")), (Some("abc"), None));
    }
}
