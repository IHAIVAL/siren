//! The music in the user's folders on this PC: siren-folders on this computer's own disks, its scan kept in the app's
//! folder, for Kotlin to show and to play.

use siren_folders::index::{File, Index, Tags};
use siren_folders::scan::{Entry, Files, Scan};
use siren_folders::songs::{self, AlbumArt, Place, Songs};
use siren_folders::{names, tags};
use siren_store::Kept;
use std::collections::BTreeMap;
use std::fs::{self, Metadata};
use std::io;
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, Ordering::Relaxed};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

/// This PC's folders among the places songs come from: song ids are "local:net.<this>.<key>", as a music server's are.
const PLACE: &str = "00000000";
/// Looked after this many files' tags whether it is time to tell, each telling being a copy of the whole index; and the
/// scan so far is kept this often: a scan cut short goes on where it was.
const BATCH: usize = 25;
const TELL_EVERY: Duration = Duration::from_millis(200);
const KEEP_EVERY: Duration = Duration::from_secs(10);
/// A folder picture bigger than this is not read.
const PICTURE_MAX: u64 = 24 * 1024 * 1024;

#[derive(Debug, PartialEq, uniffi::Error)]
pub enum MusicError {
    /// `stop` was called.
    Stopped,
    /// The songs found could not be written down.
    NotKept { reason: String },
}

impl std::fmt::Display for MusicError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            Self::Stopped => f.write_str("stopped"),
            Self::NotKept { reason } => write!(f, "not kept: {reason}"),
        }
    }
}

impl std::error::Error for MusicError {}

/// Told on the thread [`MusicFolders::scan`] runs on.
#[uniffi::export(with_foreign)]
pub trait MusicProgress: Send + Sync {
    /// Of `songs` songs, the tags of `read` were read; [`MusicFolders::songs`] has them.
    fn found(&self, songs: u32, read: u32);
}

#[derive(Debug, uniffi::Record)]
pub struct MusicSong {
    /// "<place>.<key>": LocalSong.net on the phone.
    pub id: String,
    /// The file, for the sound engine.
    pub file: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub album_key: String,
    /// The album's name without its disc, when that was in it.
    pub album_group: Option<String>,
    /// 0: not known
    pub disc: i32,
    /// 0: not known
    pub track: i32,
    pub duration_ms: i64,
    /// s since 1970
    pub added: i64,
}

impl MusicSong {
    fn of(s: &songs::Song) -> Self {
        Self {
            id: format!("{PLACE}.{}", s.key),
            file: on_disk(&s.path).to_string_lossy().into_owned(),
            title: s.title.clone(),
            artist: s.artist.clone(),
            album: s.album.clone(),
            album_key: s.album_key.clone(),
            album_group: s.album_group.clone(),
            disc: s.disc,
            track: s.track,
            duration_ms: s.duration_ms,
            added: s.added,
        }
    }
}

/// What a file has to end in to be music here, in small letters.
#[uniffi::export]
pub fn music_kinds() -> Vec<String> {
    names::AUDIO.map(str::to_owned).to_vec()
}

#[derive(Debug, uniffi::Error)]
pub enum SongReadError {
    Failed { why: String },
}

impl std::fmt::Display for SongReadError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        let Self::Failed { why } = self;
        f.write_str(why)
    }
}

impl std::error::Error for SongReadError {}

impl From<uniffi::UnexpectedUniFFICallbackError> for SongReadError {
    fn from(e: uniffi::UnexpectedUniFFICallbackError) -> Self {
        Self::Failed { why: e.reason }
    }
}

/// A song, or a video, that is no file here: a music server's, or YouTube's, which the core reads.
#[uniffi::export(with_foreign)]
pub trait SongBytes: Send + Sync {
    fn size(&self) -> u64;
    /// At most `len` bytes from `at` on; none at the end.
    fn read(&self, at: u64, len: u32) -> Result<Vec<u8>, SongReadError>;
}

struct Read(Arc<dyn SongBytes>);

impl tags::Bytes for Read {
    fn size(&self) -> u64 {
        self.0.size()
    }

    fn read(&self, at: u64, to: &mut [u8]) -> io::Result<usize> {
        let len = u32::try_from(to.len()).unwrap_or(u32::MAX);
        let got = self.0.read(at, len).map_err(io::Error::other)?;
        let n = got.len().min(to.len());
        to[..n].copy_from_slice(&got[..n]);
        Ok(n)
    }
}

fn elsewhere(song: Arc<dyn SongBytes>) -> tags::Elsewhere {
    tags::Elsewhere(Arc::new(Read(song)))
}

/// What a song says of itself; "" or 0: nothing.
#[derive(Debug, uniffi::Record)]
pub struct SongTags {
    pub title: String,
    pub artist: String,
    pub album: String,
    pub album_artist: String,
    pub track: i32,
    pub disc: i32,
    pub duration_ms: i64,
}

/// None: not a song that can be read here.
#[uniffi::export]
pub fn song_tags_of(song: Arc<dyn SongBytes>) -> Option<SongTags> {
    let t = tags::read(elsewhere(song))?;
    Some(SongTags {
        title: t.title,
        artist: t.artist,
        album: t.album,
        album_artist: t.album_artist,
        track: t.track,
        disc: t.disc,
        duration_ms: t.duration_ms,
    })
}

/// The picture in it.
#[uniffi::export]
pub fn song_picture_of(song: Arc<dyn SongBytes>) -> Option<Vec<u8>> {
    tags::picture(elsewhere(song))
}

#[uniffi::export]
pub fn song_quality_of(song: Arc<dyn SongBytes>) -> Option<SongQuality> {
    tags::quality(elsewhere(song)).map(SongQuality::of)
}

/// What a song file is made of; 0 or "": not known.
#[derive(Debug, uniffi::Record)]
pub struct SongQuality {
    pub codec: String,
    pub kbps: u32,
    pub bits: u32,
    pub hz: u32,
}

impl SongQuality {
    fn of(q: tags::Quality) -> Self {
        Self {
            codec: q.codec.to_owned(),
            kbps: q.kbps,
            bits: q.bits,
            hz: q.hz,
        }
    }
}

/// `file`: [`MusicSong::file`]. Reads its head.
#[uniffi::export]
pub fn song_quality(file: String) -> Option<SongQuality> {
    tags::quality(file).map(SongQuality::of)
}

/// Whether `file` has a picture in it. Reads its head.
#[uniffi::export]
pub fn song_pictured(file: String) -> bool {
    tags::picture(file).is_some()
}

#[derive(uniffi::Object)]
pub struct MusicFolders {
    index: Mutex<Index>,
    kept: Mutex<Kept>,
    /// The folders' pictures as [`MusicFolders::songs`] last had them.
    art: Mutex<Songs>,
    /// The pictures of the files opened by themselves ([`MusicFolders::open`]), by their albums.
    opened: Mutex<BTreeMap<String, AlbumArt>>,
    folders: Mutex<Vec<String>>,
    scanning: Mutex<()>,
    stop: AtomicBool,
}

fn hold<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

#[uniffi::export]
impl MusicFolders {
    /// `keep`: the file the scan is kept in. `folders`: the ones the user chose, as Windows writes them.
    #[uniffi::constructor]
    pub fn new(keep: String, folders: Vec<String>) -> Arc<Self> {
        let mut kept = Kept::object(keep);
        let index = kept.read().as_ref().map(Index::of).unwrap_or_default();
        Arc::new(Self {
            index: Mutex::new(index),
            kept: Mutex::new(kept),
            art: Mutex::default(),
            opened: Mutex::default(),
            folders: Mutex::new(clean(&folders)),
            scanning: Mutex::new(()),
            stop: AtomicBool::new(false),
        })
    }

    /// The songs as far as they are known. `merge`: an album's discs are one album; `unknown`: the artist nobody named.
    pub fn songs(&self, merge: bool, unknown: String) -> Vec<MusicSong> {
        let folders = hold(&self.folders).clone();
        let place = Place {
            id: PLACE,
            label: "PC",
            folders: &folders,
        };
        let made = songs::songs(&place, &hold(&self.index), merge, &unknown);
        let out = (made.songs.iter()).map(MusicSong::of).collect();
        *hold(&self.art) = made;
        out
    }

    /// Looks through `folders`, which are the user's from now on; returns when all is read. Not on the screen's thread.
    /// A folder that is not there (a disk taken out) keeps its songs.
    pub fn scan(&self, folders: Vec<String>, progress: Arc<dyn MusicProgress>) -> Result<(), MusicError> {
        self.stop.store(true, Relaxed);
        let _one = hold(&self.scanning);
        self.stop.store(false, Relaxed);
        let folders = clean(&folders);
        *hold(&self.folders) = folders.clone();
        let stop = || self.stop.load(Relaxed);
        let (there, away): (Vec<_>, Vec<_>) = folders.into_iter().partition(|f| on_disk(f).is_dir());
        let is_away = |path: &str| away.iter().any(|d| within(path, d));

        let old = hold(&self.index).clone();
        let (left, old_files) = old.files.into_iter().partition(|f| is_away(&f.path));
        let (left_covers, old_covers) = old.covers.into_iter().partition(|(dir, _)| is_away(dir));
        let old = Index {
            files: old_files,
            covers: old_covers,
            scanned: old.scanned,
        };
        let disks = Disks;
        let mut scan = Scan::new(&disks, &there);
        let mut index = match scan.list(&old, now_ms(), &stop) {
            Ok(i) => i,
            Err(e) if e.kind() == io::ErrorKind::Interrupted => return Err(MusicError::Stopped),
            // (it went away just now, or may not be read: the next scan looks again)
            Err(_) => return Ok(()),
        };
        let left: Vec<_> = left;
        index.files.extend(left);
        index.covers.extend(left_covers);

        let mut kept_at = Instant::now();
        let mut told_at: Option<Instant> = None;
        let mut tell = |index: &Index, last: bool| {
            if !last && told_at.is_some_and(|t| t.elapsed() < TELL_EVERY) {
                return Ok(());
            }
            *hold(&self.index) = index.clone();
            let read = index.files.iter().filter(|f| f.tagged).count();
            progress.found(index.files.len() as u32, read as u32);
            told_at = Some(Instant::now());
            if last || kept_at.elapsed() > KEEP_EVERY {
                kept_at = Instant::now();
                return hold(&self.kept).write(&index.written());
            }
            Ok(())
        };
        let _ = tell(&index, false);
        scan.tag(&mut index, &read_tags, BATCH, &stop, &mut |i| {
            let _ = tell(i, false);
        });
        tell(&index, true).map_err(|e| MusicError::NotKept { reason: e.to_string() })?;
        if stop() { Err(MusicError::Stopped) } else { Ok(()) }
    }

    /// The one file at `path`, in none of the folders, as a song to play; None: it is no music file that is there. Reads it.
    pub fn open(&self, path: String, unknown: String) -> Option<MusicSong> {
        let path = if cfg!(windows) { path.replace('\\', "/") } else { path };
        let path = path.trim_start_matches('/');
        let there = fs::metadata(on_disk(path)).ok()?;
        if !there.is_file() || !names::is_audio(names::last(path)) {
            return None;
        }
        let file = File {
            // (never a folder's song's: that one keeps its key when it is moved, and this may be what lies there now)
            key: names::hash(&format!("opened:{path}")),
            path: path.to_owned(),
            size: there.len() as i64,
            ..File::default()
        };
        let dir = names::parent(path);
        // (only one that is named so: any picture may lie among what was downloaded)
        let images: Vec<String> = Disks
            .list(dir)
            .unwrap_or_default()
            .into_iter()
            .map(|e| e.name)
            .collect();
        let images: Vec<String> = images.into_iter().filter(|n| names::is_image(n)).collect();
        let covers = names::named_cover(&images).map(|c| (dir.to_owned(), names::join(dir, c)));
        let index = Index {
            files: vec![file.with_tags(tags::read(on_disk(path)).as_ref())],
            covers: covers.into_iter().collect(),
            ..Index::default()
        };
        // (as if its folder was chosen: the name of the one above says nothing of the artist)
        let place = Place {
            id: PLACE,
            label: "PC",
            folders: &[dir.to_owned()],
        };
        let made = songs::songs(&place, &index, false, &unknown);
        hold(&self.opened).extend(made.art);
        made.songs.first().map(MusicSong::of)
    }

    /// The scan under way ends soon, with what it has.
    pub fn stop(&self) {
        self.stop.store(true, Relaxed);
    }

    /// The picture of an album of [`MusicFolders::songs`], or of a file that was opened, as its file has it (JPEG, PNG, WebP). Reads files.
    pub fn picture(&self, album_key: String) -> Option<Vec<u8>> {
        let known = hold(&self.art).art.get(&album_key).cloned();
        let AlbumArt { cover, song } = known.or_else(|| hold(&self.opened).get(&album_key).cloned())?;
        let own = || {
            let path = on_disk(&cover?);
            (fs::metadata(&path).ok()?.len() <= PICTURE_MAX).then(|| fs::read(path).ok())?
        };
        own().or_else(|| tags::picture(on_disk(&song)))
    }
}

fn clean(folders: &[String]) -> Vec<String> {
    folders.iter().map(|f| names::clean_path(f)).collect()
}

fn within(path: &str, dir: &str) -> bool {
    path.strip_prefix(dir)
        .is_some_and(|rest| rest.is_empty() || rest.starts_with('/'))
}

fn now_ms() -> i64 {
    since_1970(SystemTime::now()).as_millis() as i64
}

fn since_1970(t: SystemTime) -> Duration {
    t.duration_since(UNIX_EPOCH).unwrap_or_default()
}

fn read_tags(path: &str) -> Option<Tags> {
    let path = on_disk(path);
    (!only_online(&fs::metadata(&path).ok()?))
        .then(|| tags::read(&path))
        .flatten()
}

/// Where a scan's path is: "C:/Music", "//nas/music" (its two first strokes are not in the scan's), "/home" elsewhere.
fn on_disk(path: &str) -> PathBuf {
    if cfg!(not(windows)) {
        format!("/{path}").into()
    } else if path.as_bytes().get(1) == Some(&b':') {
        // ("C:" alone is where the program stands on that disk)
        if path.len() == 2 {
            format!("{path}/")
        } else {
            path.to_owned()
        }
        .into()
    } else {
        format!("//{path}").into()
    }
}

/// A file OneDrive shows and does not hold here: reading it would fetch all of it.
#[cfg(windows)]
fn only_online(m: &Metadata) -> bool {
    use std::os::windows::fs::MetadataExt;
    // FILE_ATTRIBUTE_OFFLINE, FILE_ATTRIBUTE_RECALL_ON_DATA_ACCESS
    m.file_attributes() & (0x1000 | 0x40_0000) != 0
}

#[cfg(not(windows))]
fn only_online(_: &Metadata) -> bool {
    false
}

struct Disks;

impl Files for Disks {
    fn list(&self, dir: &str) -> io::Result<Vec<Entry>> {
        let mut out = Vec::new();
        for e in fs::read_dir(on_disk(dir))? {
            let Ok(e) = e else { continue };
            // (a name that is no text cannot be asked for again)
            let Ok(name) = e.file_name().into_string() else {
                continue;
            };
            // (on Windows these come with the listing)
            let Ok(mut m) = e.metadata() else { continue };
            if m.file_type().is_symlink() {
                // (a link to a folder may lead back up)
                match fs::metadata(e.path()) {
                    Ok(to) if to.is_file() => m = to,
                    _ => continue,
                }
            }
            let ms = |t: io::Result<SystemTime>| t.map(since_1970).unwrap_or_default();
            out.push(Entry {
                path: names::join(dir, &name),
                name,
                dir: m.is_dir(),
                size: m.len() as i64,
                // (0 as long as it is not here: once it is, it counts as changed and its tags are read)
                modified: if only_online(&m) {
                    0
                } else {
                    ms(m.modified()).as_millis() as i64
                },
                added: m.created().ok().map(|t| since_1970(t).as_secs() as i64),
            });
        }
        Ok(out)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use siren_store::Scratch;
    use std::path::Path;

    #[derive(Default)]
    struct Heard(Mutex<Vec<(u32, u32)>>);

    impl MusicProgress for Heard {
        fn found(&self, songs: u32, read: u32) {
            hold(&self.0).push((songs, read));
        }
    }

    fn put(from: &str, to: &Path) {
        let media = Path::new(env!("CARGO_MANIFEST_DIR")).join("folders/tests/media");
        fs::create_dir_all(to.parent().expect("a folder")).expect("made");
        fs::copy(media.join(from), to).expect("copied");
    }

    fn text(p: &Path) -> String {
        p.to_string_lossy().into_owned()
    }

    #[test]
    fn folders_on_the_disk_become_songs_and_stay_known() {
        let dir = Scratch::new("music");
        let (a, b, keep) = (dir.path("a"), dir.path("b"), text(&dir.path("index.json")));
        put("song.flac", &a.join("Artist/Album/07 - x.flac"));
        put("plain.wav", &a.join("Artist/Album/08 - Plain.wav"));
        put("song.opus", &b.join("song.opus"));
        let folders = vec![text(&a), text(&b)];
        let m = MusicFolders::new(keep.clone(), folders.clone());
        assert!(m.songs(true, "?".into()).is_empty());
        let heard = Arc::new(Heard::default());
        m.scan(folders.clone(), heard.clone()).expect("scanned");
        assert_eq!(*hold(&heard.0), [(3, 0), (3, 3)]);

        let songs = m.songs(true, "?".into());
        let at = |l: &[MusicSong], end: &str| l.iter().position(|s| s.file.ends_with(end)).expect("there");
        let flac = &songs[at(&songs, "x.flac")];
        assert_eq!(
            [&*flac.title, &*flac.artist, &*flac.album],
            ["봄날", "방탄소년단", "You Never Walk Alone"]
        );
        assert!(Path::new(&flac.file).is_file() && flac.added > 0);
        let plain = &songs[at(&songs, "Plain.wav")];
        assert_eq!(
            [&*plain.title, &*plain.artist, &*plain.album],
            ["Plain", "Artist", "Album"]
        );
        assert_eq!((plain.track, plain.duration_ms), (8, 500));
        // (no picture in the folder: the one in the song)
        let picture = |k: &str| m.picture(k.to_owned());
        assert!(picture(&flac.album_key).is_some_and(|p| p.starts_with(b"\x89PNG")));
        assert_eq!(picture("lalbumn:none"), None);
        fs::write(a.join("Artist/Album/cover.jpg"), b"jpg").expect("written");

        // a disk taken out keeps its songs; the next start knows them all without a look
        fs::rename(&b, dir.path("c")).expect("moved");
        let m = MusicFolders::new(keep, folders.clone());
        assert_eq!(m.songs(true, "?".into()).len(), 3);
        m.scan(folders, Arc::new(Heard::default())).expect("scanned");
        let again = m.songs(true, "?".into());
        assert_eq!(again.len(), 3);
        assert_eq!(again[at(&again, "x.flac")].id, flac.id);
        assert_eq!(m.picture(flac.album_key.clone()).as_deref(), Some(&b"jpg"[..]));

        // a folder the user took off the list goes with its songs
        m.scan(vec![text(&a)], Arc::new(Heard::default())).expect("scanned");
        assert_eq!(m.songs(true, "?".into()).len(), 2);
    }

    #[test]
    fn a_file_by_itself_is_a_song_and_its_folder_stays_out() {
        let dir = Scratch::new("music-open");
        let down = dir.path("Down loads/받은 것");
        put("song.flac", &down.join(" 07 - x.FLAC"));
        put("plain.wav", &down.join("08 - Plain.wav"));
        fs::write(down.join("notes.txt"), b"x").expect("written");
        fs::write(down.join("holiday.jpg"), b"jpg").expect("written");
        fs::create_dir_all(down.join("folder.mp3")).expect("made");
        let m = MusicFolders::new(text(&dir.path("index.json")), vec![]);
        let open = |n: &str| m.open(text(&down.join(n)), "?".into());

        let flac = open(" 07 - x.FLAC").expect("a song");
        assert_eq!([&*flac.title, &*flac.artist], ["봄날", "방탄소년단"]);
        assert!(Path::new(&flac.file).is_file());
        // (the one in it, not whatever picture lies beside it)
        assert!(
            m.picture(flac.album_key.clone())
                .is_some_and(|p| p.starts_with(b"\x89PNG"))
        );
        let plain = open("08 - Plain.wav").expect("a song");
        assert_eq!([&*plain.title, &*plain.artist], ["Plain", "?"]);
        assert_eq!(m.picture(plain.album_key.clone()), None);
        assert_ne!(plain.id, flac.id);

        for not in ["notes.txt", "holiday.jpg", "folder.mp3", "gone.mp3", ""] {
            assert!(open(not).is_none(), "{not}");
        }
        assert!(m.songs(true, "?".into()).is_empty(), "the folder is not the user's");

        // once its folder is chosen, the song there is another than the one that was opened
        m.scan(vec![text(&down)], Arc::new(Heard::default())).expect("scanned");
        assert!(m.songs(true, "?".into()).iter().all(|s| s.id != flac.id));
        assert!(music_kinds().contains(&"flac".to_owned()));
    }

    #[test]
    fn a_long_scan_is_told_now_and_then_and_whole_at_its_end() {
        const SONGS: u32 = 400;
        let dir = Scratch::new("music-long");
        let a = dir.path("a");
        for i in 0..SONGS {
            put("plain.wav", &a.join(format!("{i}.wav")));
        }
        let m = MusicFolders::new(text(&dir.path("index.json")), vec![]);
        let heard = Arc::new(Heard::default());
        let from = Instant::now();
        m.scan(vec![text(&a)], heard.clone()).expect("scanned");
        let most = 2 + (from.elapsed().as_millis() / TELL_EVERY.as_millis()) as usize;
        let heard = hold(&heard.0);
        assert!(heard.len() <= most, "{} times, not {most}", heard.len());
        assert_eq!(heard.first(), Some(&(SONGS, 0)));
        assert_eq!(heard.last(), Some(&(SONGS, SONGS)));
        assert_eq!(m.songs(true, "?".into()).len(), SONGS as usize);
    }

    #[test]
    fn a_stopped_scan_goes_on_the_next_time() {
        struct Stops(Arc<MusicFolders>);
        impl MusicProgress for Stops {
            fn found(&self, _: u32, _: u32) {
                self.0.stop();
            }
        }
        let dir = Scratch::new("music-stop");
        let a = dir.path("a");
        put("song.flac", &a.join("1.flac"));
        let m = MusicFolders::new(text(&dir.path("index.json")), vec![]);
        assert_eq!(
            m.scan(vec![text(&a)], Arc::new(Stops(m.clone()))),
            Err(MusicError::Stopped)
        );
        assert_eq!(m.songs(true, "?".into())[0].title, "1");
        m.scan(vec![text(&a)], Arc::new(Heard::default())).expect("scanned");
        assert_eq!(m.songs(true, "?".into())[0].title, "봄날");
    }

    #[cfg(windows)]
    #[test]
    fn windows_paths() {
        for (typed, there) in [
            ("C:\\Music\\", "C:/Music"),
            ("D:\\", "D:/"),
            ("\\\\nas\\music", "//nas/music"),
        ] {
            assert_eq!(on_disk(&names::clean_path(typed)), PathBuf::from(there));
        }
    }
}
