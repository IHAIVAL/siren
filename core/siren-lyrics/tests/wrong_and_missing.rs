//! The code audit's group 2 (user 12-25 "다음 수정도 하고"): another song's lyrics taken for this one's (LYRICSCORE-1,
//! LYRICSCORE-6), and what counts as a source that did not answer (LYRICSUI-4, LYRICSUI-5).

use siren_lyrics::Lyrics;
use siren_lyrics::find::fill::{Fill, FillSource, Filled, GeniusFill, Run, Source, Why};
use siren_lyrics::find::genius::Genius;
use siren_lyrics::find::isrc::{From, IsrcFind};
use siren_lyrics::find::misses::Misses;
use siren_lyrics::find::providers::{Kugou, Lrclib, NetEase, YtmTab};
use siren_lyrics::find::sync::SyncPick;
use siren_lyrics::find::web::{Once, WebSearch};
use siren_lyrics::find::{Http, Provider, Reach, SongQuery, WebAnswer};
use siren_lyrics::{Line, song};
use siren_store::Scratch;
use std::fs;
use std::sync::atomic::{AtomicBool, AtomicUsize, Ordering};
use std::sync::{Arc, Mutex};

/// A made-up web: the first of [says] whose words are in the address answers with its status and body; 404 otherwise.
/// [down]: nothing answers.
#[derive(Default)]
struct Net {
    says: Mutex<Vec<(&'static str, i32, String)>>,
    down: AtomicBool,
    asked: AtomicUsize,
}

impl Net {
    fn new(says: &[(&'static str, i32, &str)]) -> Arc<Net> {
        let says = says.iter().map(|(a, c, b)| (*a, *c, b.to_string())).collect();
        Arc::new(Net {
            says: Mutex::new(says),
            ..Net::default()
        })
    }
}

impl Http for Net {
    fn answer(&self, url: &str, _headers: &[(&str, &str)], _timeout_ms: u32) -> Option<WebAnswer> {
        self.asked.fetch_add(1, Ordering::Relaxed);
        if self.down.load(Ordering::Relaxed) {
            return None;
        }
        let says = self.says.lock().unwrap();
        let said = says.iter().find(|(a, ..)| url.contains(a));
        Some(
            said.map_or(WebAnswer { code: 404, body: None }, |(_, code, body)| WebAnswer {
                code: *code,
                body: (*code == 200).then(|| body.clone()),
            }),
        )
    }
}

fn q(artist: &str, title: &str, ms: i64) -> SongQuery {
    SongQuery {
        artist: artist.into(),
        title: title.into(),
        duration_ms: ms,
        key: format!("spotify:{artist}{title}"),
        ..SongQuery::default()
    }
}

// ---- a song's code (LYRICSCORE-1)

fn track(id: i64, title: &str, artist: &str, secs: i64, isrc: &str) -> String {
    format!(
        "{{\"id\":{id},\"title\":\"{title}\",\"artist\":{{\"name\":\"{artist}\"}},\"duration\":{secs},\"isrc\":\"{isrc}\"}}"
    )
}

fn data(l: &[String]) -> String {
    format!("{{\"data\":[{}]}}", l.join(","))
}

/// The code found when Deezer's search by title says [by_title] and the one by artist and length [by_length].
fn code(q: &SongQuery, by_title: &[String], by_length: &[String]) -> Option<String> {
    let net = Net::new(&[("dur_min", 200, &data(by_length)), ("/search", 200, &data(by_title))]);
    IsrcFind::open(net, None, 9, Arc::new(|| 0)).find(q).isrc
}

#[test]
fn another_song_of_the_artist_as_long_as_this_one_is_not_it() {
    let q = q("Vaundy", "Tokyo Flash", 214_000);
    let other = track(1, "Todome no Ichigeki", "Vaundy", 214, "JPP302200001");
    let own = track(2, "Tokyo Flash", "Vaundy", 213, "JPP302200002");
    assert_eq!(code(&q, std::slice::from_ref(&other), &[]), None);
    assert_eq!(code(&q, &[], std::slice::from_ref(&other)), None);
    let own_code = Some("JPP302200002".to_string());
    assert_eq!(code(&q, &[other.clone(), own.clone()], &[]), own_code);
    // (the one by length: the right title wins over a nearer length)
    assert_eq!(code(&q, &[], &[other, own]), own_code);
}

#[test]
fn a_title_written_another_way_still_gives_its_code() {
    let is = |artist: &str, title: &str, hit: &str| {
        code(
            &q(artist, title, 207_000),
            &[track(1, hit, artist, 207, "JPP302200003")],
            &[],
        )
        .is_some()
    };
    for (artist, title, hit) in [
        ("Vaundy", "花占い", "hanauranai"),
        ("Vaundy", "세계의 비밀", "世界の秘密"),
        ("Vaundy", "세계의 비밀", "Sekai no Himitsu"),
        ("Vaundy", "Yuukai Sink", "融解sink"),
        ("아이유", "좋은 날", "Good Day"),
        ("아이유", "좋은 날 (Good Day)", "Good Day"),
        ("아이유", "Love wins all", "Love Wins All"),
        ("윤하", "사건의 지평선", "Event Horizon"),
        ("ヨルシカ", "ただ君に晴れ", "Tada Kimi ni Hare"),
        (
            "AKMU",
            "어떻게 이별까지 사랑하겠어, 널 사랑하는 거지",
            "How can I love the heartbreak, you`re the one I love",
        ),
        ("Ado", "いばら", "イバラ"),
        ("Official髭男dism", "Pretender", "Pretender"),
        ("A", "1999", "1999"),
        ("A", "?", "?"),
    ] {
        assert!(is(artist, title, hit), "{title} / {hit}");
    }
    for (artist, title, hit) in [
        ("Vaundy", "花占い", "踊り子"),
        ("아이유", "좋은 날", "분홍신"),
        ("아이유", "Love wins all", "Shopper"),
        ("아이유", "봄 (Spring)", "Autumn"),
        ("Vaundy", "怪獣の花唄 - replica -", "Todome no Ichigeki"),
        ("A", "1999", "Tomorrow"),
        ("A", "?", "Tomorrow"),
    ] {
        assert!(!is(artist, title, hit), "{title} / {hit}");
    }
    // its title in its own script is known: that one is compared too
    let known = SongQuery {
        alt: Some("いばら".into()),
        ..q("Ado", "Ibara", 207_000)
    };
    let hit = |t: &str| code(&known, &[track(1, t, "Ado", 207, "JPP302200003")], &[]).is_some();
    assert!(hit("いばら") && hit("イバラ") && hit("Ibara"));
    assert!(!hit("新時代") && !hit("Show"));
}

#[test]
fn a_code_kept_before_titles_were_compared_is_looked_up_once_more() {
    let d = Scratch::new("codes");
    let f = d.path("lyrics_isrc.json");
    fs::write(
        &f,
        r#"{"spotify:VaundyTokyo Flash":["JPP302200001",5],"spotify:b":["-",5]}"#,
    )
    .unwrap();
    let net = Net::new(&[(
        "/search",
        200,
        &data(&[track(2, "Tokyo Flash", "Vaundy", 213, "JPP302200002")]),
    )]);
    let q = q("Vaundy", "Tokyo Flash", 214_000);
    let open = || IsrcFind::open(net.clone(), Some(f.clone()), 9, Arc::new(|| 9));
    let got = open().find(&q);
    assert_eq!((got.isrc.as_deref(), got.from), (Some("JPP302200002"), From::Deezer));
    let n = net.asked.load(Ordering::Relaxed);
    let again = open();
    assert_eq!(again.find(&q).from, From::Saved, "once");
    assert_eq!(net.asked.load(Ordering::Relaxed), n);
    // "다시 찾기": this song's code alone goes
    let other = SongQuery {
        key: "spotify:other".into(),
        ..q.clone()
    };
    again.find(&other);
    again.forget(&q.key);
    assert_eq!(
        (again.saved(&q.key), again.saved("spotify:other").is_some()),
        (None, true)
    );
    assert_eq!(open().saved(&q.key), None);
}

#[test]
fn a_search_by_length_that_did_not_answer_is_not_nothing_fits() {
    let net = Net::new(&[("dur_min", 503, ""), ("/search", 200, &data(&[]))]);
    let find = IsrcFind::open(net, None, 9, Arc::new(|| 0));
    let q = q("Vaundy", "Tokyo Flash", 214_000);
    assert_eq!(find.find(&q).isrc, None);
    assert_eq!(find.saved(&q.key), None);
}

// ---- a short title (LYRICSCORE-6)

const LRC: &str = "[00:10.00]first\\n[00:20.00]second\\n[00:30.00]third\\n[00:40.00]fourth";

/// The title of the hit NetEase takes out of (title, artist, ms).
fn net_ease(q: &SongQuery, hits: &[(&str, &str, i64)]) -> Option<usize> {
    let one = |(i, (t, a, ms)): (usize, &(&str, &str, i64))| {
        format!(
            "{{\"id\":{},\"name\":\"{t}\",\"artists\":[{{\"name\":\"{a}\"}}],\"duration\":{ms}}}",
            i + 1
        )
    };
    let songs: Vec<String> = hits.iter().enumerate().map(one).collect();
    let found = format!("{{\"result\":{{\"songs\":[{}]}}}}", songs.join(","));
    let words: Vec<String> = (1..=hits.len())
        .map(|i| {
            format!(
                "{{\"lrc\":{{\"lyric\":\"{}\"}}}}",
                LRC.replace("first", &format!("song {i}"))
            )
        })
        .collect();
    const IDS: [&str; 4] = ["lyric?id=1&", "lyric?id=2&", "lyric?id=3&", "lyric?id=4&"];
    let mut says: Vec<(&'static str, i32, &str)> = vec![("search/get/web", 200, &found)];
    says.extend(words.iter().enumerate().map(|(i, w)| (IDS[i], 200, &**w)));
    let l = NetEase(Net::new(&says)).lookup(q, false)?;
    l.lines[0].text.strip_prefix("song ")?.parse().ok()
}

#[test]
fn a_short_title_is_not_another_singers_longer_one() {
    let love = q("아이유", "Love", 236_000);
    assert_eq!(net_ease(&love, &[("Love Story", "Taylor Swift", 235_800)]), None);
    // the right one first, another song 0.2 s nearer
    let hits = [("Love", "아이유", 235_600), ("Love Story", "Taylor Swift", 235_900)];
    assert_eq!(net_ease(&love, &hits), Some(1));
    // the right singer before one whose name cannot be compared
    let hits = [("Love", "Keyshia Cole", 236_000), ("Love", "아이유", 235_600)];
    assert_eq!(net_ease(&love, &hits), Some(2));
    // the exact title before one that only holds it, the same singer's
    let hits = [("Love Poem", "아이유", 236_000), ("Love", "아이유", 235_000)];
    assert_eq!(net_ease(&love, &hits), Some(2));
    let view = q("샤이니", "View", 191_000);
    assert_eq!(net_ease(&view, &[("Interview", "Other", 191_000)]), None);
}

#[test]
fn a_name_in_another_script_still_finds_its_song() {
    for (artist, title, found, by) in [
        ("아이유", "Love wins all", "Love wins all", "IU"),
        ("아이유", "Celebrity", "Celebrity", "IU"),
        ("아이유", "좋은 날", "좋은 날 (Good Day)", "IU"),
        ("방탄소년단", "봄날", "봄날 (Spring Day)", "BTS"),
        ("뉴진스", "Ditto", "Ditto", "NewJeans"),
        ("윤하", "사건의 지평선", "사건의 지평선 Event Horizon", "YOUNHA"),
        ("요루시카", "ただ君に晴れ", "ただ君に晴れ", "ヨルシカ"),
        ("요아소비", "アイドル", "アイドル (Idol)", "YOASOBI"),
        ("켄시 요네즈", "Lemon", "Lemon", "米津玄師"),
        ("米津玄師", "KICK BACK", "KICK BACK", "Kenshi Yonezu"),
        (
            "즛토마요나카데이이노니",
            "秒針を噛む",
            "秒針を噛む",
            "ずっと真夜中でいいのに。",
        ),
    ] {
        assert_eq!(
            net_ease(&q(artist, title, 200_000), &[(found, by, 201_500)]),
            Some(1),
            "{title} / {found} by {by}"
        );
    }
    // the name reads the same: a title that only holds this one will do, as it does for one singer written one way
    assert!(!song::unrelated("요루시카", "春", "春 (2023)", "ヨルシカ", true));
}

#[test]
fn kugou_takes_the_song_itself_before_a_nearer_length() {
    let hit = |id: i32, song: &str, singer: &str, ms: i64| {
        format!("{{\"id\":\"{id}\",\"accesskey\":\"k\",\"song\":\"{song}\",\"singer\":\"{singer}\",\"duration\":{ms}}}")
    };
    let ask = |l: &[String]| {
        let found = format!("{{\"candidates\":[{}]}}", l.join(","));
        // "[00:01.00]one" and "[00:01.00]two", four lines each
        let words = |w: &str| {
            let text: String = (1..5).map(|i| format!("[00:0{i}.00]{w} {i}\n")).collect();
            format!("{{\"content\":\"{}\"}}", b64(&text))
        };
        let (one, two) = (words("one"), words("two"));
        let net = Net::new(&[("krcs.", 200, &found), ("id=1&", 200, &one), ("id=2&", 200, &two)]);
        let l = Kugou(net).lookup(&q("아이유", "Love", 236_000), false)?;
        Some(l.lines[0].text.clone())
    };
    let right = hit(1, "Love", "아이유", 235_600);
    let wrong = hit(2, "Love Story", "Taylor Swift", 235_900);
    assert_eq!(ask(&[right, wrong.clone()]).as_deref(), Some("one 1"));
    assert_eq!(ask(&[wrong]), None);
}

fn b64(s: &str) -> String {
    const T: &[u8; 64] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    let mut out = String::new();
    for c in s.as_bytes().chunks(3) {
        let n = c.iter().fold(0u32, |n, b| n << 8 | u32::from(*b)) << (8 * (3 - c.len()));
        for i in 0..4 {
            let on = i <= c.len();
            out.push(if on {
                T[(n >> (18 - 6 * i) & 63) as usize] as char
            } else {
                '='
            });
        }
    }
    out
}

#[test]
fn without_a_length_only_a_title_that_tells_is_enough() {
    let other = |artist: &str, title: &str, found: &str, by: &str| song::unrelated(artist, title, found, by, false);
    // (Genius gives no length)
    assert!(other("아이유", "Love", "Love Story", "Taylor Swift"));
    assert!(other("아이유", "Love", "Love", "Keyshia Cole"));
    assert!(other("아이유", "Go", "Let It Go", "Idina Menzel"));
    for (artist, title, found, by) in [
        ("아이유", "Love", "Love", "IU (아이유)"),
        ("아이유", "Love wins all", "Love wins all", "IU"),
        ("방탄소년단", "봄날", "봄날 (Spring Day)", "BTS"),
        ("켄시 요네즈", "春雷", "春雷 (Shunrai)", "Kenshi Yonezu"),
    ] {
        assert!(!other(artist, title, found, by), "{title}");
    }
}

// ---- who did not answer (LYRICSUI-4, LYRICSUI-5)

const NOBODY: Reach = Reach {
    answered: false,
    silent: true,
};
const ALL: Reach = Reach {
    answered: true,
    silent: false,
};

#[test]
fn no_connection_is_told_from_no_lyrics() {
    let net = Net::new(&[]);
    let pick = SyncPick::new(
        vec![
            Arc::new(Lrclib(net.clone())),
            Arc::new(NetEase(net.clone())),
            Arc::new(YtmTab(Arc::new(|_| None))),
        ],
        3000,
        100,
        1000,
    );
    let q = q("Vaundy", "Tokyo Flash", 214_000);
    assert_eq!(pick.find(&q, false, None, Some("a")), None);
    assert_eq!(pick.reach("a"), ALL, "each said it has none");
    net.down.store(true, Ordering::Relaxed);
    assert_eq!(pick.find(&q, false, None, Some("a")), None);
    assert_eq!(pick.reach("a"), NOBODY);
    net.down.store(false, Ordering::Relaxed);
    net.says.lock().unwrap().push(("lrclib.net", 503, String::new()));
    pick.find(&q, false, None, Some("a"));
    assert_eq!(
        pick.reach("a"),
        Reach {
            answered: true,
            silent: true
        }
    );
}

struct One(&'static str, Filled);

impl FillSource for One {
    fn id(&self) -> String {
        self.0.into()
    }

    fn fill(&self, _q: &SongQuery, _base: Option<&Lyrics>, _want_ko: bool) -> Filled {
        self.1.clone()
    }
}

fn japanese(trans: Option<&str>) -> Lyrics {
    let line = |(i, t): (usize, &str)| Line {
        trans: trans.map(String::from),
        ..Line::new(i as i64 * 5000, 0, t)
    };
    Lyrics {
        lines: ["夜の空に", "星が降る", "この声が", "届くように"]
            .into_iter()
            .enumerate()
            .map(line)
            .collect(),
        synced: true,
        source: "LRCLIB".into(),
        ..Lyrics::default()
    }
}

/// What the lookup of a translation leaves to be asked again.
fn left(want_ko: bool, sources: Vec<One>) -> (Option<Lyrics>, bool) {
    let all = sources.into_iter().map(|s| Source::Other(Arc::new(s))).collect();
    let fill = Fill::new(all, None);
    let how = Run {
        want_ko,
        key: "f",
        ids: None,
        loose: None,
        stop: &|| false,
    };
    let r = fill.run(&SongQuery::default(), Some(japanese(None)), &how);
    (r, fill.reach("f").silent)
}

#[test]
fn a_translation_that_could_not_be_asked_for_is_owed() {
    let bot_check = || One("namu", Err(Why::failed("bot check")));
    let none = || One("genius", Err(Why::none("")));
    let found = || One("youtube", Ok(japanese(Some("별이 내려"))));
    let (r, owed) = left(true, vec![bot_check(), none()]);
    assert!(owed && r.is_some_and(|r| r.lines[0].trans.is_none()));
    assert!(!left(true, vec![none()]).1, "each said it has none");
    assert!(!left(true, vec![bot_check(), found()]).1, "another had it");
    assert!(!left(false, vec![bot_check()]).1, "none wanted");
}

#[test]
fn genius_out_of_reach_is_not_a_song_without_lyrics() {
    let net = Net::new(&[]);
    let misses = Arc::new(Misses::open(None, 1000, Arc::new(|| 0)));
    let genius = Source::Other(Arc::new(GeniusFill(Arc::new(Genius(net.clone())))));
    let fill = Fill::new(vec![genius], Some(misses.clone()));
    let how = Run {
        want_ko: true,
        key: "g",
        ids: None,
        loose: None,
        stop: &|| false,
    };
    let q = q("Vaundy", "Tokyo Flash", 214_000);
    net.down.store(true, Ordering::Relaxed);
    assert_eq!(fill.run(&q, None, &how), None);
    assert_eq!((fill.reach("g"), misses.is_miss("g", "genius:plain")), (NOBODY, false));
    net.down.store(false, Ordering::Relaxed);
    fill.run(&q, None, &how);
    assert_eq!((fill.reach("g"), misses.is_miss("g", "genius:plain")), (ALL, true));
}

#[test]
fn a_web_search_that_did_not_answer_is_made_again() {
    let net = Net::new(&[]);
    let once = Once::new(Arc::new(WebSearch {
        http: net.clone(),
        google: None,
    }));
    let q = q("Vaundy", "Tokyo Flash", 214_000);
    net.down.store(true, Ordering::Relaxed);
    assert!(once.links("Vaundy", &q).is_none());
    net.down.store(false, Ordering::Relaxed);
    net.says.lock().unwrap().push(("", 200, "<html></html>".into()));
    assert!(once.links("Vaundy", &q).is_some());
    let n = net.asked.load(Ordering::Relaxed);
    once.links("Vaundy", &q);
    assert_eq!(net.asked.load(Ordering::Relaxed), n, "one that answered is kept");
}
