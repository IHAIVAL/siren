//! What plays, as far as it is known: one value, whatever the source. The app draws from it (Kotlin's `PlayerState` is this
//! and the screen's own parts: the cover's colours).

use std::sync::Arc;

/// "spotify:4uLU…", "ytm:dQw4…", "local:1234": where a song is from, a colon, the source's own id.
pub type TrackId = String;

/// Played by this device's own player: a song file, or a YouTube Music song from its stream.
pub fn on_phone_player(id: &str) -> bool {
    id.starts_with("local:") || id.starts_with("ytm:")
}

/// How the player is playing from: album as it is, playlist, or what follows by itself.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum PlaceKind {
    Album,
    Playlist,
    Artist,
    Autoplay,
    Queue,
    None,
}

/// Where the song plays from.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Place {
    pub kind: PlaceKind,
    pub name: String,
    pub art: Option<String>,
    /// A Spotify uri, or a key of the app's own.
    pub uri: Option<String>,
    /// How many songs it has, 0 unknown.
    pub count: i32,
}

impl Place {
    pub fn none() -> Self {
        Self {
            kind: PlaceKind::None,
            name: String::new(),
            art: None,
            uri: None,
            count: 0,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Track {
    pub id: TrackId,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub duration_ms: i64,
    pub art: Option<String>,
    /// Spotify's own ♡.
    pub liked: bool,
    /// Ids of the album and the first artist, "" unknown.
    pub album_id: String,
    pub artist_id: String,
    /// Liked in the app (＋).
    pub app_liked: bool,
}

/// A song file's own codec and figures, 0 unknown.
#[derive(Debug, Clone, PartialEq)]
pub struct Quality {
    pub codec: String,
    pub kbps: i32,
    pub bits: i32,
    pub khz: f32,
}

#[derive(Debug, Clone, PartialEq)]
pub struct Playback {
    pub playing: bool,
    pub position_ms: i64,
    /// The clock (ms) when `position_ms` was so.
    pub reported_at_ms: i64,
    pub speed: f32,
    pub duration_ms: i64,
    /// One more for every seek the user asked for: the lyrics take the new place at once.
    pub seek_mark: i32,
    /// What the player said at `heard_at_ms` where `position_ms` kept the bar's own clock; -1: `position_ms` is that.
    pub heard_ms: i64,
    pub heard_at_ms: i64,
}

impl Default for Playback {
    fn default() -> Self {
        Self {
            playing: false,
            position_ms: 0,
            reported_at_ms: 0,
            speed: 1.0,
            duration_ms: 0,
            seek_mark: 0,
            heard_ms: -1,
            heard_at_ms: 0,
        }
    }
}

impl Playback {
    pub fn position_at(&self, now: i64) -> i64 {
        self.run_on(self.position_ms, self.reported_at_ms, now)
    }

    /// Where the player itself last said it was, run on to `now`.
    pub fn heard_at(&self, now: i64) -> i64 {
        if self.heard_ms < 0 || self.heard_at_ms != self.reported_at_ms {
            return self.position_at(now);
        }
        self.run_on(self.heard_ms, self.heard_at_ms, now)
    }

    fn run_on(&self, from: i64, at: i64, now: i64) -> i64 {
        let p = if self.playing {
            from + ((now - at).max(0) as f32 * self.speed) as i64
        } else {
            from
        };
        if self.duration_ms > 0 {
            p.clamp(0, self.duration_ms)
        } else {
            p.max(0)
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Repeat {
    Off,
    All,
    One,
}

impl Repeat {
    /// Off, all, one, and off again.
    pub fn next(self) -> Self {
        match self {
            Self::Off => Self::All,
            Self::All => Self::One,
            Self::One => Self::Off,
        }
    }

    /// Spotify's names, which the settings use too.
    pub fn of(name: Option<&str>) -> Self {
        match name {
            Some("track") => Self::One,
            Some("context") => Self::All,
            _ => Self::Off,
        }
    }

    pub fn name(self) -> &'static str {
        match self {
            Self::Off => "off",
            Self::All => "context",
            Self::One => "track",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum OutputKind {
    ThisPhone,
    Bluetooth,
    Wired,
    Usb,
    /// A Spotify Connect device.
    Connect,
    /// Another Siren of the user's.
    Siren,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Output {
    pub id: String,
    pub name: String,
    pub kind: OutputKind,
    /// The device's kind as Spotify names it ("Speaker"), for its icon.
    pub form: String,
}

impl Output {
    pub fn this_phone() -> Self {
        Self {
            id: "local".into(),
            name: String::new(),
            kind: OutputKind::ThisPhone,
            form: String::new(),
        }
    }

    /// Another device plays.
    pub fn remote(&self) -> bool {
        matches!(self.kind, OutputKind::Connect | OutputKind::Siren)
    }
}

#[derive(Debug, Clone, PartialEq)]
pub struct State {
    pub track: Option<Track>,
    pub up_next: Arc<Vec<Track>>,
    pub context: Place,
    pub playback: Playback,
    pub shuffle: bool,
    pub repeat: Repeat,
    pub output: Output,
    /// Sing is on for this song only.
    pub sing_for: Option<TrackId>,
    /// The song's tempo, None until a source knows it.
    pub bpm: Option<f32>,
    /// A song file's own codec, read once it plays.
    pub quality: Option<Quality>,
}

impl Default for State {
    fn default() -> Self {
        Self {
            track: None,
            up_next: Arc::default(),
            context: Place::none(),
            playback: Playback::default(),
            shuffle: false,
            repeat: Repeat::Off,
            output: Output::this_phone(),
            sing_for: None,
            bpm: None,
            quality: None,
        }
    }
}

impl State {
    pub fn is_on(&self, id: &str) -> bool {
        self.track.as_ref().is_some_and(|t| t.id == id)
    }

    /// Moves to another song: what was of the one before is gone with it.
    pub fn go_to(&mut self, next: Track, up_next: Vec<Track>) {
        if self.sing_for.as_ref() != Some(&next.id) {
            self.sing_for = None;
        }
        self.bpm = None;
        self.quality = None;
        self.playback.position_ms = 0;
        self.playback.duration_ms = next.duration_ms;
        self.track = Some(next);
        self.up_next = Arc::new(up_next);
    }
}

/// The parts of a [`State`] that are other than before; None: as it was.
#[derive(Debug, Clone, Default, PartialEq)]
pub struct Change {
    pub track: Option<Option<Track>>,
    pub up_next: Option<Arc<Vec<Track>>>,
    pub context: Option<Place>,
    pub playback: Option<Playback>,
    pub shuffle: Option<bool>,
    pub repeat: Option<Repeat>,
    pub output: Option<Output>,
    pub sing_for: Option<Option<TrackId>>,
    pub bpm: Option<Option<f32>>,
    pub quality: Option<Option<Quality>>,
}

impl Change {
    pub fn between(was: &State, now: &State) -> Self {
        fn part<T: PartialEq + Clone>(was: &T, now: &T) -> Option<T> {
            (was != now).then(|| now.clone())
        }
        let same_list = Arc::ptr_eq(&was.up_next, &now.up_next) || was.up_next == now.up_next;
        Self {
            track: part(&was.track, &now.track),
            up_next: (!same_list).then(|| now.up_next.clone()),
            context: part(&was.context, &now.context),
            playback: part(&was.playback, &now.playback),
            shuffle: part(&was.shuffle, &now.shuffle),
            repeat: part(&was.repeat, &now.repeat),
            output: part(&was.output, &now.output),
            sing_for: part(&was.sing_for, &now.sing_for),
            bpm: part(&was.bpm, &now.bpm),
            quality: part(&was.quality, &now.quality),
        }
    }

    pub fn is_none(&self) -> bool {
        *self == Self::default()
    }

    pub fn put_in(self, s: &mut State) {
        fn part<T>(to: &mut T, v: Option<T>) {
            if let Some(v) = v {
                *to = v;
            }
        }
        part(&mut s.track, self.track);
        part(&mut s.up_next, self.up_next);
        part(&mut s.context, self.context);
        part(&mut s.playback, self.playback);
        part(&mut s.shuffle, self.shuffle);
        part(&mut s.repeat, self.repeat);
        part(&mut s.output, self.output);
        part(&mut s.sing_for, self.sing_for);
        part(&mut s.bpm, self.bpm);
        part(&mut s.quality, self.quality);
    }
}
