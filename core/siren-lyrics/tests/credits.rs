//! Who made a song (docs/SONG_CREDITS_PLAN.md 6), from what MusicBrainz really answered on 2026-12-27 (tests/credits/).

use siren_lyrics::credits::ask::GAP_MS;
use siren_lyrics::credits::{Finder, OtherSong, Role, SongCredits, pick, read};
use siren_lyrics::find::SongQuery;
use siren_net::{Answer, Http, NetError, Request};
use siren_store::Scratch;
use siren_text::json::{self, Value};
use std::sync::atomic::{AtomicI64, Ordering};
use std::sync::{Arc, Mutex};

const ISRC: &str = include_str!("credits/isrc_JPU902203702.json");
const RECORDING: &str = include_str!("credits/recording_kick_back.json");
const WORK: &str = include_str!("credits/work_kick_back.json");
const SEARCH: &str = include_str!("credits/search_kaiju_no_hanauta.json");
const KICK_BACK: &str = "d3b47582-8395-4b55-b428-b64eca7761d0";
const KICK_BACK_WORK: &str = "c81cf639-6e92-4132-bd5d-c460a71f72b0";
const YONEZU: &str = "09d4a85c-4916-4b4e-bc96-c4cfcf371046";
const DAY: i64 = 24 * 3600 * 1000;

fn o(s: &str) -> Value {
    json::object(s).unwrap()
}

fn q(title: &str, artist: &str, ms: i64, isrc: Option<&str>) -> SongQuery {
    SongQuery {
        title: title.into(),
        artist: artist.into(),
        duration_ms: ms,
        key: format!("spotify:{title}"),
        isrc: isrc.map(String::from),
        ..SongQuery::default()
    }
}

fn kick_back() -> SongQuery {
    q("KICK BACK", "米津玄師", 193_000, Some("JPU902203702"))
}

// ---- reading

#[test]
fn everybody_who_made_kick_back() {
    let r = read::recording(&o(RECORDING));
    let rows: Vec<String> = r
        .rows
        .iter()
        .map(|r| format!("{:?} {}: {}", r.role, r.instrument, r.names.join(", ")))
        .collect();
    assert_eq!(
        rows,
        [
            "Writer : 米津玄師",
            "Arranger : 米津玄師, 常田大希",
            "Producer : 米津玄師, 常田大希",
            "Vocals : 米津玄師",
            "Chorus : halca",
            "Instrument guitar: 常田大希",
            "Instrument bass: 常田大希",
            "Instrument drums (drum set): 石若駿",
            "Instrument organ: 宮川純",
            "Instrument violin: 常田俊太郎",
            "Instrument cello: 村岡苑子",
            "Instrument other instruments: 放生多加男, 石川猛",
            "Mix : 小森雅仁",
            "Recording : 安中龍磨, 小森雅仁",
        ]
    );
    // (房 wrote an arrangement that hangs on the recording as its "cover", 北村優一 is a drum technician)
    assert!(!format!("{r:?}").contains('房') && !format!("{r:?}").contains("北村"));
    assert_eq!(r.work.as_deref(), Some(KICK_BACK_WORK));
    assert!(!r.cover);
}

#[test]
fn the_songs_around_it() {
    let r = read::recording(&o(RECORDING));
    let names = |l: &[OtherSong]| {
        l.iter()
            .map(|s| format!("{} / {}", s.title, s.artist))
            .collect::<Vec<_>>()
    };
    assert_eq!(names(&r.samples), ["そうだ! We’re ALIVE / モーニング娘。"]);
    assert_eq!(
        names(&r.remixes),
        [
            "KICK BACK (Frost Children Remix) / 米津玄師",
            "KICK BACK (Hudson Mohawke Remix) / 米津玄師",
            "KICK BACK (Tomggg Remix) / 米津玄師",
        ]
    );
    assert!(r.sampled_by.is_empty());
}

#[test]
fn other_artists_versions_in_their_order() {
    let v = read::others(&o(WORK), "KICK BACK", &[YONEZU.into()], false).versions;
    let by: Vec<&str> = v.iter().map(|s| &*s.artist).collect();
    assert_eq!(v.len(), 14, "{by:?}");
    assert_eq!(by[..3], ["Studio Megaane", "J‐POP CHANNEL PROJECT", "Unnämed"]);
    assert_eq!(
        by[10..],
        ["Sou", "Rosco Graves", "Dizzy, Bibi, Airi & Erina", "Piano Echoes"]
    );
    assert!(!by.contains(&"米津玄師"));
    assert!(by.contains(&"赤じゃむ × ちゃげぽよ。"));
    assert!(v[0].same_title && !v[0].live && v[10].live && v[13].instrumental);
    // (written without the space it is still the same title)
    assert!(v[12].same_title && v[12].title == "KICKBACK" && !v[12].live);
    assert!(!v[13].same_title);
}

/// The song is the cover: whose song it is, and nobody else's versions.
#[test]
fn a_cover_names_the_original() {
    let r = read::recording(&o(
        r#"{"title":"KICK BACK","artist-credit":[{"name":"Sou","artist":{"id":"sou","name":"Sou"}}],
        "relations":[{"type":"performance","direction":"forward","attributes":["cover"],"work":{"id":"w","title":"KICK BACK",
        "relations":[{"type":"writer","artist":{"id":"y","name":"米津玄師"}}]}}]}"#,
    ));
    assert!(r.cover && r.work.as_deref() == Some("w"));
    assert_eq!((r.rows[0].role, &*r.rows[0].names[0]), (Role::Writer, "米津玄師"));
    // (in the real answer Unnämed's is not marked as a cover, so there are two it may be: neither is named)
    let mixed = read::others(&o(WORK), &r.title, &r.by, true);
    assert_eq!(mixed, read::Others::default());
    let clean = WORK.replace("bd90025e-707f-4d2f-a9e5-6423680747c4", YONEZU);
    let one = read::others(&o(&clean), &r.title, &r.by, true);
    assert_eq!(
        one.original.map(|s| (s.title, s.artist)),
        Some(("KICK BACK".into(), "米津玄師".into()))
    );
    assert!(one.versions.is_empty());
}

#[test]
fn words_and_music_by_others_are_two_rows_and_how_one_played_is_no_instrument() {
    let r = read::recording(&o(
        r#"{"title":"T","artist-credit":[{"name":"S","artist":{"id":"s","name":"S"}}],"relations":[
        {"type":"instrument","attributes":["additional","electric bass guitar"],"artist":{"id":"a","name":"A"}},
        {"type":"instrument","attributes":["guest"],"artist":{"id":"b","name":"B"}},
        {"type":"instrument","attributes":["shamisen"],"artist":{"id":"c","name":"C"}},
        {"type":"misc","artist":{"id":"d","name":"D"}},
        {"type":"performance","work":{"id":"w","relations":[{"type":"lyricist","artist":{"id":"e","name":"E"}},
        {"type":"composer","artist":{"id":"f","name":"F"}},{"type":"composer","artist":{"id":"s","name":"S"}}]}}]}"#,
    ));
    let rows: Vec<_> = r
        .rows
        .iter()
        .map(|r| (r.role, &*r.instrument, r.names.join(" ")))
        .collect();
    assert_eq!(
        rows,
        [
            (Role::Lyricist, "", "E".to_string()),
            (Role::Composer, "", "S F".into()),
            (Role::Instrument, "bass", "A".into()),
            (Role::Instrument, "shamisen", "C".into()),
            (Role::Performer, "", "B".into()),
        ]
    );
}

// ---- which recording

#[test]
fn the_recording_of_the_songs_length_and_name() {
    let find = |title: &str, ms: i64| pick::by_name(&o(SEARCH), &q(title, "Vaundy", ms, None));
    let first = "ffa02d1d-455c-4088-b440-a0eb1539d334";
    let again = "54d15780-0d0c-460f-b15b-5e54baf794f0";
    let replica = "f40c38ac-d778-4905-9783-a64e2cd10fe0";
    assert_eq!(find("怪獣の花唄", 224_000), [first]);
    assert_eq!(find("怪獣の花唄", 235_000), [again]);
    assert_eq!(find("怪獣の花唄 - replica -", 222_880), [replica]);
    assert_eq!(find("怪獣の花唄", 180_000), [""; 0]);
    // (of unknown length: the title's own, the older first; never the talk about it)
    assert_eq!(find("怪獣の花唄", 0), [first, again]);
    assert_eq!(find("怪獣の花唄 - replica -", 0), [replica]);
    assert_eq!(find("怪獣の花唄", 759_000), [""; 0]);
    let another = q("怪獣の花唄", "Ado", 224_000, None);
    assert!(pick::by_name(&o(SEARCH), &another).is_empty());
}

#[test]
fn the_recording_of_the_code() {
    let id = |q: &SongQuery| pick::by_isrc(&o(ISRC), q);
    assert_eq!(id(&kick_back()), [KICK_BACK]);
    // (Spotify names him in Latin letters or in 한글)
    assert_eq!(id(&q("KICK BACK", "Kenshi Yonezu", 194_000, None)), [KICK_BACK]);
    assert_eq!(id(&q("KICK BACK", "요네즈 켄시", 194_000, None)), [KICK_BACK]);
    assert!(
        id(&q("KICK BACK", "米津玄師", 227_000, None)).is_empty(),
        "another length"
    );
    assert!(id(&q("Lemon", "米津玄師", 194_000, None)).is_empty(), "another song");
    assert!(
        id(&q("KICK BACK", "常田大希", 194_000, None)).is_empty(),
        "another artist"
    );
}

// ---- asking

/// A made-up MusicBrainz and its clock, which only waiting and asking move. [busy]: so many answers of 503 to come for an
/// address that holds the word.
struct Mb {
    now: Arc<AtomicI64>,
    busy: Mutex<Vec<(&'static str, usize)>>,
    /// The address, and when it was asked and had answered.
    asked: Mutex<Vec<(String, i64, i64)>>,
    retry_after: Option<&'static str>,
    isrc: u16,
}

impl Mb {
    fn new() -> Mb {
        Mb {
            now: Arc::new(AtomicI64::new(1_800_000_000_000)),
            busy: Mutex::default(),
            asked: Mutex::default(),
            retry_after: None,
            isrc: 200,
        }
    }

    fn paths(&self) -> Vec<String> {
        let l = std::mem::take(&mut *self.asked.lock().unwrap());
        l.into_iter()
            .map(|a| a.0["https://musicbrainz.org/ws/2/".len()..].to_string())
            .collect()
    }

    fn later(&self, ms: i64) {
        self.now.fetch_add(ms, Ordering::Relaxed);
    }

    fn busy(&self, word: &'static str, times: usize) {
        *self.busy.lock().unwrap() = vec![(word, times)];
    }
}

impl Http for Mb {
    fn send(&self, r: &Request) -> Result<Answer, NetError> {
        assert_eq!(r.hosts, Some(&["musicbrainz.org"][..]));
        assert_eq!(r.headers, [("User-Agent", "Siren/1.2"), ("Accept", "application/json")]);
        assert!(r.url.starts_with("https://musicbrainz.org/ws/2/") && !r.follow && r.body.is_none());
        let at = self.now.fetch_add(300, Ordering::Relaxed);
        self.asked.lock().unwrap().push((r.url.into(), at, at + 300));
        let mut busy = self.busy.lock().unwrap();
        let (mut code, mut headers) = (200, Vec::new());
        if let Some(b) = busy.iter_mut().find(|b| b.1 > 0 && r.url.contains(b.0)) {
            b.1 -= 1;
            code = 503;
            headers.extend(self.retry_after.map(|s| ("retry-after".to_string(), s.to_string())));
        }
        let body = match r.url {
            u if u.contains("/isrc/") => {
                code = if code == 200 { self.isrc } else { code };
                ISRC
            }
            u if u.contains("/work/") => WORK,
            u if u.contains("/recording/") => RECORDING,
            _ => SEARCH,
        };
        Ok(Answer {
            code,
            headers,
            body: body.into(),
        })
    }
}

fn finder(mb: &Arc<Mb>, dir: &Scratch) -> Finder {
    let (now, slept) = (mb.now.clone(), mb.now.clone());
    Finder::new(
        mb.clone(),
        "Siren/1.2".into(),
        Some(dir.path("song_credits")),
        Arc::default(),
        Arc::new(move || now.load(Ordering::Relaxed)),
        Arc::new(move |ms| {
            slept.fetch_add(ms, Ordering::Relaxed);
        }),
    )
}

const GO: &dyn Fn() -> bool = &|| false;

#[test]
fn three_requests_apart_and_then_none() {
    let (mb, dir) = (Arc::new(Mb::new()), Scratch::new("credits"));
    let f = finder(&mb, &dir);
    assert_eq!(f.kept(&kick_back()), None);
    let first = f.people(&kick_back(), GO);
    assert!(first.left && first.credits.rows.len() == 14 && first.credits.versions.is_empty());
    let all = f.all(&kick_back(), GO);
    assert!(!all.left && all.credits.versions.len() == 14);
    {
        let l = mb.asked.lock().unwrap();
        assert!(l.windows(2).all(|w| w[1].1 - w[0].2 >= GAP_MS), "{l:?}");
    }
    let p = mb.paths();
    assert_eq!(p[0], "isrc/JPU902203702?inc=artist-credits&fmt=json");
    assert!(p[1].starts_with(&format!("recording/{KICK_BACK}?inc=")));
    assert!(p[2].starts_with(&format!("work/{KICK_BACK_WORK}?inc=")));
    assert_eq!(p.len(), 3);
    // (after the app was started again too, and under another name of the same recording)
    let f = finder(&mb, &dir);
    assert_eq!(f.kept(&kick_back()), Some(all.clone()));
    assert_eq!(f.all(&kick_back(), GO), all);
    mb.later(29 * DAY);
    assert_eq!(f.all(&kick_back(), GO), all);
    assert!(mb.paths().is_empty());
    mb.later(2 * DAY);
    assert_eq!(f.all(&kick_back(), GO), all);
    assert_eq!(mb.paths().len(), 3, "a month later it is asked anew");
}

#[test]
fn a_song_without_a_code_or_with_an_unknown_one_is_searched_for() {
    let mut mb = Mb::new();
    mb.isrc = 404;
    let (mb, dir) = (Arc::new(mb), Scratch::new("credits"));
    let f = finder(&mb, &dir);
    let song = q("怪獣の花唄 (feat. \"X\")", "Vaundy", 224_000, Some("JPR652000112"));
    f.people(&song, GO);
    let p = mb.paths();
    assert_eq!(p.len(), 3, "{p:?}");
    let words = "recording?query=recording%3A%22%E6%80%AA%E7%8D%A3%E3%81%AE%E8%8A%B1%E5%94%84%22+AND+artist%3A%22Vaundy%22&limit=10";
    assert!(p[1].starts_with(words), "{}", p[1]);
    assert!(p[2].starts_with("recording/ffa02d1d-"));
}

#[test]
fn busy_is_asked_again_and_a_failure_is_not_kept() {
    let (mb, dir) = (Arc::new(Mb::new()), Scratch::new("credits"));
    let f = finder(&mb, &dir);
    mb.busy("/isrc/", 2);
    assert_eq!(f.people(&kick_back(), GO).credits.rows.len(), 14);
    assert_eq!(mb.paths().len(), 4);

    let dir = Scratch::new("credits");
    let f = finder(&mb, &dir);
    mb.busy("/isrc/", 3);
    let told = f.people(&kick_back(), GO);
    assert!(told.left && told.credits == SongCredits::default());
    assert_eq!(mb.paths().len(), 3);
    assert!(!dir.path("song_credits").exists(), "nothing is written");
    assert_eq!(f.line(), "asked 3, busy 3, no answer 0, last: busy");
    // (let be for ten minutes, then asked)
    f.all(&kick_back(), GO);
    assert!(mb.paths().is_empty());
    mb.later(10 * 60 * 1000);
    assert!(!f.all(&kick_back(), GO).left);
    assert_eq!(mb.paths().len(), 3);
}

#[test]
fn what_came_in_stays_and_only_the_missing_step_is_asked() {
    let (mb, dir) = (Arc::new(Mb::new()), Scratch::new("credits"));
    let f = finder(&mb, &dir);
    mb.busy("/work/", 3);
    let told = f.all(&kick_back(), GO);
    assert!(told.left && told.credits.rows.len() == 14);
    assert_eq!(mb.paths().len(), 5);
    let f = finder(&mb, &dir);
    assert_eq!(f.kept(&kick_back()), Some(told));
    assert_eq!(f.all(&kick_back(), GO).credits.versions.len(), 14);
    let p = mb.paths();
    assert!(p.len() == 1 && p[0].starts_with("work/"), "{p:?}");
}

#[test]
fn a_song_it_does_not_have_is_asked_again_after_three_days() {
    let (mb, dir) = (Arc::new(Mb::new()), Scratch::new("credits"));
    let f = finder(&mb, &dir);
    let song = q("怪獣の花唄", "Vaundy", 300_000, None);
    let told = f.all(&song, GO);
    assert!(!told.left && told.credits == SongCredits::default());
    assert_eq!(mb.paths().len(), 1);
    mb.later(3 * DAY - 60_000);
    f.all(&song, GO);
    assert!(mb.paths().is_empty());
    // (its code came to be known: that is another question)
    let coded = SongQuery {
        isrc: Some("JPU902203702".into()),
        ..song.clone()
    };
    f.all(&coded, GO);
    assert_eq!(mb.paths().len(), 2);
    mb.later(60_000);
    f.all(&song, GO);
    assert_eq!(mb.paths().len(), 1);
}

#[test]
fn the_server_says_how_long_to_wait() {
    let gap = |after: &'static str| {
        let mut mb = Mb::new();
        mb.retry_after = Some(after);
        let (mb, dir) = (Arc::new(mb), Scratch::new("credits"));
        mb.busy("/isrc/", 1);
        finder(&mb, &dir).people(&kick_back(), GO);
        let l = mb.asked.lock().unwrap();
        l[1].1 - l[0].2
    };
    assert!((7000..8500).contains(&gap("7")));
    assert!((10_000..11_500).contains(&gap("600")), "ten seconds at most");
    assert!((GAP_MS..2000).contains(&gap("0")));
}

#[test]
fn a_song_that_is_no_longer_wanted_asks_nothing_more() {
    let (mb, dir) = (Arc::new(Mb::new()), Scratch::new("credits"));
    let f = finder(&mb, &dir);
    let seen = mb.clone();
    let told = f.all(&kick_back(), &|| !seen.asked.lock().unwrap().is_empty());
    assert!(told.left);
    assert_eq!(mb.paths().len(), 1);
    // (that is no failure: it goes on at once when the song is back, from the recording it had found)
    assert!(!f.all(&kick_back(), GO).left);
    assert_eq!(mb.paths().len(), 2);
}

#[test]
fn another_file_under_the_same_number_is_another_song() {
    let (mb, dir) = (Arc::new(Mb::new()), Scratch::new("credits"));
    let f = finder(&mb, &dir);
    let mut song = q("怪獣の花唄", "Vaundy", 224_000, None);
    song.key = "local:4".into();
    f.people(&song, GO);
    assert!(f.kept(&song).is_some());
    song.title = "踊り子".into();
    assert_eq!(f.kept(&song), None);
}
