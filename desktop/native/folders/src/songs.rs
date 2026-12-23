//! A scan's files as the app's songs and albums (Kotlin's NetSongs). What the tags lack comes from the names: the title
//! from the file's ("01 - Title"), the album from its folder (a "CD 2" folder: the one above), the artist from the folder
//! above the album's.

use crate::index::{File, Index};
use crate::names;
use std::collections::BTreeMap;

pub const ALBUM_PREFIX: &str = "lalbumn:";

/// Where the folders are, for the ids and the names.
pub struct Place<'a> {
    /// 8 to 16 hex digits, the same for good.
    pub id: &'a str,
    /// The album name of songs that lie in no folder.
    pub label: &'a str,
    /// The folders the user chose ([`names::clean_path`]): their names are nobody's.
    pub folders: &'a [String],
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Song {
    /// Its [`File::key`]; the song's id in the app is "local:net.<place>.<key>".
    pub key: String,
    pub path: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    /// Every disc of an album has the same one.
    pub album_key: String,
    /// The album's name without its disc, when that was in it.
    pub album_group: Option<String>,
    /// 0: not known
    pub disc: i32,
    /// 0: not known
    pub track: i32,
    pub duration_ms: i64,
    pub added: i64,
}

impl Song {
    /// Its place in its album: the first disc's first track first, songs without a number last.
    pub fn order(&self) -> i64 {
        i64::from(self.disc) * 10_000 + if self.track == 0 { 9_999 } else { self.track.into() }
    }
}

/// An album's picture: the folder's own (`cover`), else the one in its first song.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct AlbumArt {
    pub cover: Option<String>,
    pub song: String,
}

#[derive(Debug, Default)]
pub struct Songs {
    pub songs: Vec<Song>,
    /// By [`Song::album_key`].
    pub art: BTreeMap<String, AlbumArt>,
}

/// `merge`: the discs of an album are one album. `unknown`: the artist of a song nothing is known of.
pub fn songs(place: &Place, index: &Index, merge: bool, unknown: &str) -> Songs {
    let songs: Vec<Song> = (index.files.iter()).map(|f| song(place, f, merge, unknown)).collect();
    let mut firsts: BTreeMap<&str, &Song> = BTreeMap::new();
    for s in &songs {
        let r = firsts.entry(&s.album_key).or_insert(s);
        if s.order() < r.order() {
            *r = s;
        }
    }
    let art = (firsts.into_iter())
        .map(|(k, s)| {
            let dir = names::parent(&s.path);
            let above = || (names::disc_dir(names::last(dir)) > 0).then(|| index.covers.get(names::parent(dir)))?;
            let art = AlbumArt {
                cover: index.covers.get(dir).or_else(above).cloned(),
                song: s.path.clone(),
            };
            (k.to_owned(), art)
        })
        .collect();
    Songs { songs, art }
}

fn song(place: &Place, f: &File, merge: bool, unknown: &str) -> Song {
    let or = |s: &str, other: &str| if s.is_empty() { other } else { s }.to_owned();
    let dir = names::parent(&f.path);
    let disc_dir = names::disc_dir(names::last(dir));
    let album_dir = if disc_dir > 0 && merge { names::parent(dir) } else { dir };
    let named = names::from_name(names::last(&f.path));
    let album = or(&f.album, &or(names::last(album_dir), place.label));
    let split = merge.then(|| names::split_disc(&album)).flatten();
    let base = split.as_ref().map_or(&album, |(b, _)| b);
    let who = if f.album_artist.is_empty() {
        format!("dir:{album_dir}")
    } else {
        f.album_artist.to_lowercase()
    };
    let album_key = format!(
        "{ALBUM_PREFIX}{}:{}",
        place.id,
        names::hash(&format!("{}\u{1}{who}", base.to_lowercase()))
    );
    let chosen = |d: &str| place.folders.iter().any(|f| f == d);
    let above = names::parent(album_dir);
    let folder_artist = if chosen(album_dir) || chosen(above) {
        ""
    } else {
        names::last(above)
    };
    let disc = [f.disc, named.disc, disc_dir, split.as_ref().map_or(0, |(_, d)| *d)];
    Song {
        key: f.key.clone(),
        path: f.path.clone(),
        title: or(&f.title, &named.title),
        artist: or(&f.artist, &or(&f.album_artist, &or(folder_artist, unknown))),
        album_group: split.as_ref().map(|(b, _)| b.clone()),
        album,
        album_key,
        disc: disc.into_iter().find(|d| *d > 0).unwrap_or(0),
        track: if f.track > 0 { f.track } else { named.track },
        duration_ms: f.duration_ms,
        added: f.added,
    }
}

/// The phone's own tests (NetSongsTest), with their expected values.
#[cfg(test)]
mod tests {
    use super::*;

    fn f(path: &str) -> File {
        File {
            key: names::hash(path),
            path: path.to_owned(),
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

    fn made(files: Vec<File>, covers: &[(&str, &str)], merge: bool) -> Songs {
        let index = Index {
            files,
            covers: covers.iter().map(|(k, v)| (k.to_string(), v.to_string())).collect(),
            scanned: 1,
        };
        let place = Place {
            id: "0a1b2c3d",
            label: "PC",
            folders: &["Albums".to_owned()],
        };
        songs(&place, &index, merge, "Unknown")
    }

    #[test]
    fn names_fill_what_the_tags_lack() {
        let r = made(
            vec![
                f("Albums/Artist/Album/03 - Three.flac"),
                f("Albums/Song.mp3"),
                f("x.mp3"),
            ],
            &[],
            true,
        );
        let t = &r.songs[0];
        assert_eq!((t.title.as_str(), t.track), ("Three", 3));
        assert_eq!((t.album.as_str(), t.artist.as_str()), ("Album", "Artist"));
        assert!(t.album_key.starts_with("lalbumn:0a1b2c3d:"));
        // (straight in a chosen folder: no artist from a folder name)
        assert_eq!(
            (r.songs[1].album.as_str(), r.songs[1].artist.as_str()),
            ("Albums", "Unknown")
        );
        assert_eq!(r.songs[2].album, "PC");
    }

    #[test]
    fn tags_win() {
        let file = File {
            artist: "Who".into(),
            track: 9,
            ..tagged("Albums/x/y/01 - a.flac", "Real", "LP", "")
        };
        let r = made(vec![file], &[], true);
        let t = &r.songs[0];
        assert_eq!(
            [t.title.as_str(), t.artist.as_str(), t.album.as_str()],
            ["Real", "Who", "LP"]
        );
        assert_eq!(t.track, 9);
    }

    #[test]
    fn albums_by_album_artist_across_folders_else_by_folder() {
        let a = made(
            vec![
                tagged("Albums/A/LP/1.flac", "1", "LP", "Band"),
                tagged("Albums/B/LP/2.flac", "2", "LP", "Band"),
                tagged("Albums/C/Hits/1.flac", "3", "Hits", ""),
                tagged("Albums/D/Hits/1.flac", "4", "Hits", ""),
            ],
            &[],
            true,
        )
        .songs;
        assert_eq!(a[0].album_key, a[1].album_key);
        assert_ne!(
            a[2].album_key, a[3].album_key,
            "the same name, no album artist, other folders: two albums"
        );
    }

    #[test]
    fn disc_folders_are_one_album_when_merging() {
        let files = || {
            vec![
                f("Albums/Band/Live/CD1/01 - a.flac"),
                f("Albums/Band/Live/CD2/01 - b.flac"),
            ]
        };
        let l = made(files(), &[("Albums/Band/Live", "Albums/Band/Live/cover.jpg")], true);
        let [a, b] = &l.songs[..] else { panic!("two") };
        assert_eq!(a.album_key, b.album_key);
        assert_eq!([a.disc, b.disc], [1, 2]);
        assert_eq!([a.album.as_str(), a.artist.as_str()], ["Live", "Band"]);
        let art = &l.art[&a.album_key];
        assert_eq!(art.cover.as_deref(), Some("Albums/Band/Live/cover.jpg"));
        assert_eq!(art.song, "Albums/Band/Live/CD1/01 - a.flac");
        let apart = made(files(), &[], false).songs;
        assert_ne!(apart[0].album_key, apart[1].album_key);
    }

    #[test]
    fn disc_names_in_album_tags_merge_too() {
        let l = made(
            vec![
                tagged("Albums/x/1.flac", "a", "Best (Disc 1)", "Z"),
                tagged("Albums/y/1.flac", "b", "Best (Disc 2)", "Z"),
            ],
            &[],
            true,
        )
        .songs;
        assert_eq!(l[0].album_key, l[1].album_key);
        assert_eq!(l[0].album_group.as_deref(), Some("Best"));
        assert_eq!([l[0].disc, l[1].disc], [1, 2]);
    }

    #[test]
    fn an_album_without_a_folder_picture_uses_its_first_song() {
        let r = made(
            vec![f("Albums/A/LP/02 - b.flac"), f("Albums/A/LP/01 - a.flac")],
            &[],
            true,
        );
        let art: Vec<_> = r.art.values().collect();
        assert_eq!(art.len(), 1);
        assert_eq!(
            (art[0].cover.as_deref(), art[0].song.as_str()),
            (None, "Albums/A/LP/01 - a.flac")
        );
    }

    /// An album's key is written into playlists and pictures' names: it must be the phone's, letter for letter.
    #[test]
    fn album_keys_are_the_phones() {
        let r = made(
            vec![
                tagged("Albums/x/1.flac", "a", "Best (Disc 1)", "Z"),
                f("Albums/A/LP/02 - b.flac"),
            ],
            &[],
            true,
        );
        assert_eq!(r.songs[0].album_key, "lalbumn:0a1b2c3d:248dcdd67a9d7d74");
        assert_eq!(r.songs[1].album_key, "lalbumn:0a1b2c3d:12173776d6151b06");
    }
}
