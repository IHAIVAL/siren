//! A networked look at which synced lyrics a song gets and why (user 12-24 "싱크가사 최우선이 애플이어야 하는데 자꾸
//! 리릭플러스부터 잡냐"): the app's own providers asked for real, every answer kept, and the pick worked out as
//! `find/sync.rs` makes it. Only with SIREN_LIVE=1 (the lyrics-probe workflow: the cloud sessions cannot reach the hosts).
//! No lyric text is printed: counts, times and the sources' own labels.

use siren_lyrics::find::apple::{self, AppleTtml};
use siren_lyrics::find::isrc::IsrcFind;
use siren_lyrics::find::more::{self, BetterLyrics, LyricsPlus, Unison};
use siren_lyrics::find::providers::{Kugou, Lrclib, NetEase, QqMusic};
use siren_lyrics::find::sync::SyncPick;
use siren_lyrics::find::{Clock, Http, Provider, SongQuery, Web, WebAnswer};
use siren_lyrics::rank::{length_group, rank};
use siren_lyrics::{Line, Lyrics};
use siren_text::json;
use std::sync::mpsc::channel;
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

/// The songs as Spotify names them in the user's market (artist, title, album, ms).
const SONGS: [(&str, &str, &str, i64); 10] = [
    ("Vaundy", "イデアが溢れて眠れない", "イデアが溢れて眠れない", 262_997),
    ("Vaundy", "怪獣の花唄 - replica -", "replica", 222_880),
    ("Vaundy", "odoriko", "odoriko", 230_109),
    ("Vaundy", "再会", "再会", 260_829),
    ("tuki.", "晩餐歌 - Bansanka", "晩餐歌 - Bansanka", 215_853),
    ("Kenshi Yonezu", "KICK BACK", "KICK BACK", 193_495),
    ("Kenshi Yonezu, Hikaru Utada", "JANE DOE", "JANE DOE", 235_946),
    ("YOASOBI", "アイドル", "アイドル", 213_233),
    ("ROSÉ, Bruno Mars", "APT.", "APT.", 169_917),
    ("音田 雅則", "back shot", "back shot", 183_798),
];

struct Asked {
    host: String,
    code: i32,
    ms: u128,
    /// What a LyricsPlus mirror says of its answer.
    said: String,
}

/// The core's own client, every request written down.
struct Seen {
    web: Web,
    asked: Mutex<Vec<Asked>>,
}

fn host(url: &str) -> String {
    let rest = url.split("://").nth(1).unwrap_or(url);
    rest.split(['/', '?']).next().unwrap_or_default().to_string()
}

/// A LyricsPlus answer's own words about itself: its type and its metadata (short values only, never the lines).
fn said(body: &str) -> String {
    let Ok(o) = json::object(body) else {
        return "not JSON".into();
    };
    let short = |v: &json::Value| {
        let t = v.written();
        if t.chars().count() > 40 {
            format!("{}…", t.chars().take(40).collect::<String>())
        } else {
            t
        }
    };
    let top: Vec<String> = o
        .entries()
        .iter()
        .filter(|(k, _)| k != "lyrics" && k != "metadata")
        .map(|(k, v)| format!("{k}={}", short(v)))
        .collect();
    let meta: Vec<String> = o
        .child("metadata")
        .map(|m| {
            m.entries()
                .iter()
                .filter(|(k, _)| k != "title" && k != "songWriters")
                .map(|(k, v)| format!("{k}={}", short(v)))
                .collect()
        })
        .unwrap_or_default();
    let first = o.array("lyrics").and_then(|l| l.first());
    let line_keys: Vec<String> = first
        .map(|l| l.entries().iter().map(|(k, _)| k.clone()).collect())
        .unwrap_or_default();
    format!(
        "{} | metadata {} | a line has {}",
        top.join(" "),
        meta.join(" "),
        line_keys.join(",")
    )
}

impl Http for Seen {
    fn answer(&self, url: &str, headers: &[(&str, &str)], timeout_ms: u32) -> Option<WebAnswer> {
        let start = Instant::now();
        let a = self.web.answer(url, headers, timeout_ms);
        let host = host(url);
        let plus = more::MIRRORS.contains(&&*host);
        let said = match a.as_ref().and_then(|a| a.body.as_deref()) {
            Some(b) if plus => said(b),
            _ => String::new(),
        };
        self.asked.lock().unwrap().push(Asked {
            host,
            code: a.as_ref().map_or(0, |a| a.code),
            ms: start.elapsed().as_millis(),
            said,
        });
        a
    }
}

fn first_sung(l: &Lyrics) -> i64 {
    l.lines
        .iter()
        .find(|x| x.start_ms >= 0 && !x.credit())
        .map_or(-1, |x| x.start_ms)
}

fn worded(l: &Line) -> bool {
    l.words.as_ref().is_some_and(|w| !w.is_empty())
}

fn about(l: &Lyrics, track_ms: i64) -> String {
    let n = l.lines.len();
    let count = |f: &dyn Fn(&Line) -> bool| l.lines.iter().filter(|x| f(x)).count();
    let kind = match (l.word_synced(), l.synced) {
        (true, _) => "word",
        (_, true) => "line",
        _ => "plain",
    };
    format!(
        "{kind} sync, {n} lines ({} with words), made for {} s (group {}), first sung line {} ms, last line {} ms, \
         singers told on {}, backing on {}, own Korean on {}, own pron on {}",
        count(&worded),
        l.src_duration_ms / 1000,
        length_group(l.src_duration_ms, track_ms),
        first_sung(l),
        l.lines.last().map_or(-1, |x| x.start_ms),
        count(&|x| x.voice != 0),
        count(&|x| x.backing.is_some()),
        count(&|x| x.trans.is_some()),
        count(&|x| x.pron.is_some()),
    )
}

/// How many of [a]'s lines start within 60 ms of a line of [b], and how many have the same text.
fn alike(a: &Lyrics, b: &Lyrics) -> String {
    let near = |x: &Line| b.lines.iter().any(|y| (x.start_ms - y.start_ms).abs() <= 60);
    let bare = |t: &str| t.chars().filter(|c| !c.is_whitespace()).collect::<String>();
    let same = |x: &Line| b.lines.iter().any(|y| bare(&x.text) == bare(&y.text));
    format!(
        "{} of {} lines start within 60 ms of one of the other's, {} have the same text",
        a.lines.iter().filter(|x| near(x)).count(),
        a.lines.len(),
        a.lines.iter().filter(|x| same(x)).count()
    )
}

/// The pick as `SyncPick::find` makes it from answers that came at [ms], Apple the first of them (it is waited for up to
/// [top_ms], and its answer for this very recording is taken at once): the places in [got] waited for, and the best.
fn picked(
    providers: &[Arc<dyn Provider>],
    q: &SongQuery,
    got: &[(Option<Lyrics>, u64)],
    wait_ms: u64,
    grace_ms: u64,
    top_ms: u64,
) -> (Vec<usize>, Option<usize>) {
    let mut order: Vec<usize> = (0..got.len()).collect();
    order.sort_by_key(|i| got[*i].1);
    let (mut grace, mut seen, mut surely) = (None, Vec::new(), None);
    for i in order {
        let (l, ms) = &got[i];
        let end = match grace {
            Some(g) if !seen.contains(&0) => wait_ms.min(top_ms.max(g)),
            Some(g) => wait_ms.min(g),
            None => wait_ms,
        };
        if *ms > end {
            break;
        }
        seen.push(i);
        let Some(l) = l.as_ref().filter(|l| !l.lines.is_empty()) else {
            continue;
        };
        if i == 0 && providers[0].sure(q, l) {
            surely = Some(0);
            break;
        }
        if l.synced && length_group(l.src_duration_ms, q.duration_ms) != 2 {
            grace.get_or_insert(ms + grace_ms);
        }
    }
    let found: Vec<(Lyrics, i32)> = seen
        .iter()
        .filter_map(|i| {
            got[*i]
                .0
                .clone()
                .filter(|l| !l.lines.is_empty())
                .map(|l| (l, *i as i32))
        })
        .collect();
    let best = surely.or_else(|| rank(&found, q.duration_ms).first().map(|b| found[*b].1 as usize));
    (seen, best)
}

#[test]
fn which_synced_lyrics_real_songs_get() {
    if std::env::var("SIREN_LIVE").is_err() {
        return;
    }
    let now: Clock = Arc::new(|| SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_millis() as i64);
    for (n, (artist, title, album, ms)) in SONGS.iter().enumerate() {
        let seen = Arc::new(Seen {
            web: Web {
                agent: "SirenNext/3.16.0 (Android)".into(),
            },
            asked: Mutex::new(Vec::new()),
        });
        let http: Arc<dyn Http> = seen.clone();
        let isrcs = Arc::new(IsrcFind::open(http.clone(), None, 64, now.clone()));
        let apple = Arc::new(AppleTtml::new(
            http.clone(),
            None,
            None,
            Some(isrcs.clone()),
            now.clone(),
        ));
        let providers: Vec<Arc<dyn Provider>> = vec![
            apple.clone(),
            Arc::new(LyricsPlus {
                http: http.clone(),
                isrc_of: None,
                wait_ms: LyricsPlus::WAIT_MS,
            }),
            Arc::new(BetterLyrics {
                http: http.clone(),
                portato: false,
            }),
            Arc::new(BetterLyrics {
                http: http.clone(),
                portato: true,
            }),
            Arc::new(Unison(http.clone())),
            Arc::new(NetEase(http.clone())),
            Arc::new(Lrclib(http.clone())),
            Arc::new(QqMusic(http.clone())),
            Arc::new(Kugou(http.clone())),
        ];
        let q = SongQuery {
            artist: artist.to_string(),
            title: title.to_string(),
            album: album.to_string(),
            duration_ms: *ms,
            key: format!("probe:{n}"),
            alt: None,
            isrc: None,
        };
        println!("PROBE");
        println!("PROBE ===== {artist} - {title} ({} s)", ms / 1000);
        // every provider at once, as the app asks them; here all of them are waited for
        let start = Instant::now();
        let (tell, told) = channel();
        for (i, p) in providers.iter().enumerate() {
            let (p, q, tell) = (p.clone(), q.clone(), tell.clone());
            std::thread::spawn(move || {
                let r = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| p.lookup(&q, true)));
                let _ = tell.send((i, r.ok().flatten(), start.elapsed().as_millis() as u64));
            });
        }
        drop(tell);
        let mut got: Vec<(Option<Lyrics>, u64)> = vec![(None, u64::MAX); providers.len()];
        while let Ok((i, l, at)) = told.recv_timeout(Duration::from_secs(40)) {
            got[i] = (l, at);
        }
        for (i, p) in providers.iter().enumerate() {
            let (l, at) = &got[i];
            let sure = l.as_ref().is_some_and(|l| i == 0 && p.sure(&q, l));
            let what = l.as_ref().map_or("nothing".to_string(), |l| about(l, *ms));
            println!(
                "PROBE {:>12}: {at} ms, {what}{}",
                p.id(),
                if sure { ", SURE (ends the wait)" } else { "" }
            );
        }
        println!("PROBE apple's own account: {}", apple::diag(&q.key).unwrap_or_default());
        if let (Some(a), Some(p)) = (&got[0].0, &got[1].0) {
            println!("PROBE LyricsPlus against Apple: {}", alike(p, a));
        }
        for a in seen.asked.lock().unwrap().iter().filter(|a| !a.said.is_empty()) {
            println!("PROBE LyricsPlus mirror {} ({} ms): {}", a.host, a.ms, a.said);
        }
        let name = |i: Option<usize>| i.map_or("none".to_string(), |i| providers[i].id());
        let (waited, best) = picked(
            &providers,
            &q,
            &got,
            SyncPick::WAIT_MS,
            SyncPick::GRACE_MS,
            SyncPick::TOP_MS,
        );
        let (_, of_all) = picked(&providers, &q, &got, u64::MAX / 4, u64::MAX / 4, u64::MAX / 4);
        let late: Vec<String> = (0..providers.len())
            .filter(|i| !waited.contains(i))
            .map(|i| providers[i].id())
            .collect();
        println!(
            "PROBE the app's pick with these times: {} (not waited for: {}); with every answer in: {}",
            name(best),
            if late.is_empty() {
                "none".into()
            } else {
                late.join(", ")
            },
            name(of_all)
        );
        // what the list for linking by hand shows of Apple, and each of its first files
        let before = seen.asked.lock().unwrap().len();
        let cands = apple
            .candidates(&format!("{artist} {title}"), Some(&q))
            .unwrap_or_default();
        println!("PROBE apple by hand: {} in the list", cands.len());
        for c in cands.iter().take(4) {
            let file = apple.load(c, true);
            println!(
                "PROBE   \"{}\" by \"{}\", {} s, {}, on {} -> {}",
                c.title,
                c.artist,
                c.duration_ms / 1000,
                if c.extra == "word" { "word" } else { "line" },
                host(&c.id),
                file.as_ref().map_or("no file".to_string(), |l| about(l, *ms))
            );
        }
        let asked = seen.asked.lock().unwrap();
        let line: Vec<String> = asked
            .iter()
            .take(before)
            .map(|a| format!("{} {} {}ms", a.host, a.code, a.ms))
            .collect();
        println!("PROBE requests of the lookup ({}): {}", before, line.join(" | "));
        drop(asked);
        // (the hosts are volunteers': a pause between songs)
        std::thread::sleep(Duration::from_secs(2));
    }
}
