//! The sources' libraries as one (docs/UNIFIED_MODE_PLAN.md §4.4): which of their songs, albums and artists are the same
//! and stand in one row. Songs are told by the rule that finds a song on YouTube Music ([fallback]), by their ISRC, and by
//! what was found before ([links]); albums and artists by their names. Nothing is asked of a source.

use crate::fallback::{self, CLOSE_MS, Kind, Row, Want, artist_names, holds, latin, plain, words};
use crate::kana;
use crate::links::{Links, Sure};
use crate::names::norm;
use crate::ytm::LENGTH_SLACK_MS;
use regex::Regex;
use siren_text::{END, re};
use std::collections::{BTreeSet, HashMap, HashSet};
use std::sync::LazyLock;

/// A row of a source's list.
#[derive(Clone, Debug, Default, PartialEq, Eq)]
pub struct Item {
    /// The player's id of a song ("spotify:…", "ytm:…", "local:…"); an album or artist: the source's name, ":" and its id.
    pub id: String,
    /// A song's or album's title, an artist's name.
    pub title: String,
    pub artist: String,
    pub album: String,
    pub isrc: String,
    pub duration_ms: i64,
}

impl Item {
    fn source(&self) -> &str {
        self.id.split_once(':').map_or("", |(s, _)| s)
    }
}

/// The sources in the order their songs are held against one another: a Spotify song has the surest names, a file the
/// least sure. One not named here comes last.
const SOURCES: [&str; 3] = ["spotify", "ytm", "local"];

fn rank(source: &str) -> usize {
    SOURCES.iter().position(|s| *s == source).unwrap_or(SOURCES.len())
}

/// The rows to show for `rows`: each the places of one song, album or artist, in the order of [SOURCES], and standing where
/// the first of them stood.
///
/// A row joins the first of an earlier source's that it is the same as, so two rows of one source stay two, and none
/// brings two of them together.
fn together(rows: &[Item], same: impl Fn(&[usize], &[usize]) -> Vec<Option<usize>>) -> Vec<Vec<usize>> {
    let mut of: Vec<Vec<usize>> = vec![Vec::new(); SOURCES.len() + 1];
    for (i, r) in rows.iter().enumerate() {
        of[rank(r.source())].push(i);
    }
    let mut group: Vec<usize> = (0..rows.len()).collect();
    for (k, later) in of.iter().enumerate() {
        let mut left = later.clone();
        for earlier in of[..k].iter().filter(|e| !e.is_empty()) {
            if left.is_empty() {
                break;
            }
            let to = same(earlier, &left);
            for (i, e) in left.iter().zip(&to) {
                if let Some(e) = e {
                    group[*i] = group[*e];
                }
            }
            left = left
                .iter()
                .zip(&to)
                .filter(|(_, e)| e.is_none())
                .map(|(i, _)| *i)
                .collect();
        }
    }
    let mut at: HashMap<usize, usize> = HashMap::new();
    let mut out: Vec<Vec<usize>> = Vec::new();
    for (i, g) in group.iter().enumerate() {
        let n = *at.entry(*g).or_insert_with(|| {
            out.push(Vec::new());
            out.len() - 1
        });
        out[n].push(i);
    }
    for g in &mut out {
        g.sort_by_key(|i| (rank(rows[*i].source()), *i));
    }
    out
}

/// A song with its names read once.
struct Read {
    /// Its [norm]alised title and album; two with the same number have the same one, 0 has none.
    title: u32,
    album: u32,
    latin: bool,
    words: String,
    isrc: String,
}

/// The songs of `rows` as the unified library shows them.
pub fn songs(rows: &[Item], links: Option<&Links>) -> Vec<Vec<usize>> {
    let mut numbers: HashMap<String, u32> = HashMap::from([(String::new(), 0)]);
    let mut number = |s: &str| {
        let n = numbers.len() as u32;
        *numbers.entry(norm(s)).or_insert(n)
    };
    let read: Vec<Read> = rows
        .iter()
        .map(|r| Read {
            title: number(&r.title),
            album: number(&r.album),
            latin: latin(&r.title),
            words: words(&r.title),
            isrc: r.isrc.to_uppercase(),
        })
        .collect();
    let (linked, rejected) = known(rows, links);

    // (what [fallback::pick] could take at all, so that it reads only those: the whole of a library is held against
    // another's)
    let may_be = |e: usize, l: usize| {
        let (a, b) = (&read[e], &read[l]);
        let (x, y) = (rows[e].duration_ms, rows[l].duration_ms);
        let gap = (x > 0 && y > 0).then(|| x.abs_diff(y));
        if gap.is_some_and(|g| g > LENGTH_SLACK_MS as u64) {
            return false;
        }
        (a.title == b.title && a.title != 0)
            || (a.latin != b.latin
                && gap.is_some_and(|g| g <= fallback::CLOSE_MS)
                && ((a.album == b.album && a.album != 0) || kana::same(&rows[e].title, &rows[l].title)))
            || (a.words.len() > 2 && b.words.contains(&a.words))
    };

    together(rows, |earlier, later| {
        let mut to: Vec<Option<usize>> = vec![None; later.len()];
        let mut isrcs: HashMap<&str, usize> = HashMap::new();
        for e in earlier.iter().rev().filter(|e| !read[**e].isrc.is_empty()) {
            isrcs.insert(&read[*e].isrc, *e);
        }
        let there: HashSet<usize> = earlier.iter().copied().collect();
        for (t, l) in to.iter_mut().zip(later) {
            let mut before = linked.get(l).into_iter().flatten().filter(|e| there.contains(&e.0));
            let sure = before.clone().find(|e| e.1 == Sure::Isrc);
            *t = sure.or_else(|| before.next()).map(|e| e.0).or_else(|| {
                let e = isrcs.get(&*read[*l].isrc)?;
                (!rejected.contains(&(*e, *l))).then_some(*e)
            });
        }
        for e in earlier {
            let mut left: Vec<usize> = (0..later.len())
                .filter(|j| to[*j].is_none() && may_be(*e, later[*j]) && !rejected.contains(&(*e, later[*j])))
                .collect();
            if left.is_empty() {
                continue;
            }
            let r = &rows[*e];
            let want = Want {
                title: r.title.clone(),
                artist: r.artist.clone(),
                album: r.album.clone(),
                duration_ms: r.duration_ms,
            };
            let mut found: Vec<Row> = left.iter().map(|j| song_row(&rows[later[*j]])).collect();
            // (every row of the song: a source may have it on a single and on its album)
            while let Some(i) = fallback::pick(&want, &found) {
                to[left.remove(i)] = Some(*e);
                found.remove(i);
            }
        }
        to
    })
}

fn song_row(r: &Item) -> Row {
    Row {
        kind: Kind::Song,
        id: r.id.clone(),
        title: r.title.clone(),
        subtitle: r.artist.clone(),
        artist: r.artist.clone(),
        album: r.album.clone(),
        duration_ms: r.duration_ms,
        video_type: String::new(),
    }
}

/// What is written down of `rows`: each row's songs found before to be it, and the pairs the user said are not.
#[allow(clippy::type_complexity)]
fn known(rows: &[Item], links: Option<&Links>) -> (HashMap<usize, Vec<(usize, Sure)>>, HashSet<(usize, usize)>) {
    let (mut linked, mut rejected): (HashMap<usize, Vec<(usize, Sure)>>, _) = Default::default();
    let Some(links) = links.filter(|l| !l.is_empty()) else {
        return (linked, rejected);
    };
    let at: HashMap<&str, usize> = rows.iter().enumerate().rev().map(|(i, r)| (&*r.id, i)).collect();
    // (the one found last first)
    for p in links.pairs().iter().rev() {
        let (Some(a), Some(b)) = (at.get(&*p.ids[0]), at.get(&*p.ids[1])) else {
            continue;
        };
        for (x, y) in [(*a, *b), (*b, *a)] {
            if p.rejected {
                rejected.insert((x, y));
            } else {
                linked.entry(x).or_default().push((y, p.sure));
            }
        }
    }
    (linked, rejected)
}

static RELEASE: LazyLock<Regex> = LazyLock::new(|| re(&format!(r"(?i)\s-\s(?:EP|Single){END}")));

/// The albums of `rows` as the unified library shows them: the same title by the same artist. Another edition ("(Deluxe)",
/// "(Taylor's Version)") is another album: it has other songs.
pub fn albums(rows: &[Item]) -> Vec<Vec<usize>> {
    let read: Vec<(String, BTreeSet<String>)> = rows
        .iter()
        .map(|r| {
            let title = fallback::without_as_released(&r.title);
            (plain(&RELEASE.replace(&title, "")), artist_names(&r.artist))
        })
        .collect();
    let by_title = by_key(rows.len(), |i| vec![&*read[i].0]);
    together(rows, |earlier, later| {
        let there: HashSet<usize> = earlier.iter().copied().collect();
        let same = |e: usize, l: usize| {
            read[e]
                .1
                .iter()
                .any(|a| read[l].1.iter().any(|b| a == b || holds(a, b) || holds(b, a)))
        };
        later
            .iter()
            .map(|l| {
                let of = by_title.get(&*read[*l].0)?;
                of.iter().copied().find(|e| there.contains(e) && same(*e, *l))
            })
            .collect()
    })
}

static BRACKETED: LazyLock<Regex> = LazyLock::new(|| re(&format!(r"^\s*([^(（]+?)\s*[(（]([^)）]+)[)）]\s*{END}")));

/// The artists of `rows` as the unified library shows them: the same name, or one of a name's two when it is given in two
/// scripts ("IU (아이유)").
pub fn artists(rows: &[Item]) -> Vec<Vec<usize>> {
    let read: Vec<Vec<String>> = rows.iter().map(|r| names_of(&r.title)).collect();
    let by_name = by_key(rows.len(), |i| read[i].iter().map(|n| &**n).collect());
    together(rows, |earlier, later| {
        let there: HashSet<usize> = earlier.iter().copied().collect();
        let first = |n: &String| by_name.get(&**n)?.iter().copied().find(|e| there.contains(e));
        later.iter().map(|l| read[*l].iter().find_map(first)).collect()
    })
}

/// The places in `found` of the albums that may be `want` though [albums] can't tell: the same title, by one artist
/// written in the other script (IU / 아이유). Their songs say it ([same_tracks]).
pub fn maybe_album(want: &Item, found: &[Item]) -> Vec<usize> {
    let title = |r: &Item| plain(&RELEASE.replace(&fallback::without_as_released(&r.title), ""));
    let wanted = title(want);
    if wanted.is_empty() {
        return Vec::new();
    }
    let other_script = |r: &Item| {
        latin(&r.artist) != latin(&want.artist)
            && artist_names(&r.artist).len() == 1
            && artist_names(&want.artist).len() == 1
    };
    (0..found.len())
        .filter(|i| title(&found[*i]) == wanted && other_script(&found[*i]))
        .collect()
}

/// Two albums' songs, in order, are the same: three in four of them have one title, or one length when the titles are
/// written differently.
pub fn same_tracks(a: &[Item], b: &[Item]) -> bool {
    let (mut named, mut hit) = (0, 0);
    for (x, y) in a.iter().zip(b) {
        let gap = (x.duration_ms > 0 && y.duration_ms > 0).then(|| x.duration_ms.abs_diff(y.duration_ms));
        let title = plain(&x.title);
        if !title.is_empty() && title == plain(&y.title) && gap.is_none_or(|g| g <= LENGTH_SLACK_MS as u64) {
            named += 1;
            hit += 1;
        } else if gap.is_some_and(|g| g <= CLOSE_MS) {
            hit += 1;
        }
    }
    // (lengths alone need a few songs to say anything)
    (named > 0 || hit >= 4) && hit * 4 >= a.len().max(b.len()) * 3
}

/// The place in `found`, another source's songs, of one that is `song` and whose artist is the artist `name`: the same
/// name, or one name written in the other script. Two artists of one name have different songs, so a song tells them
/// apart where the name can't.
pub fn artist_by_song(name: &str, song: &Item, found: &[Item]) -> Option<usize> {
    let want = Want {
        title: song.title.clone(),
        artist: song.artist.clone(),
        album: song.album.clone(),
        duration_ms: song.duration_ms,
    };
    let mut left: Vec<usize> = (0..found.len()).collect();
    let mut rows: Vec<Row> = found.iter().map(song_row).collect();
    while let Some(i) = fallback::pick(&want, &rows) {
        rows.remove(i);
        let at = left.remove(i);
        if one_artist(name, &found[at].artist) {
            return Some(at);
        }
    }
    None
}

fn one_artist(a: &str, b: &str) -> bool {
    let (x, y) = (names_of(a), names_of(b));
    x.iter().any(|n| !n.is_empty() && y.contains(n))
        || (latin(a) != latin(b) && artist_names(a).len() == 1 && artist_names(b).len() == 1)
}

/// An artist's name; both of them when it is given in two scripts.
fn names_of(name: &str) -> Vec<String> {
    let mut names = vec![plain(name)];
    if let Some(m) = BRACKETED.captures(name)
        && latin(&m[1]) != latin(&m[2])
    {
        names.extend([plain(&m[1]), plain(&m[2])]);
    }
    names
}

/// The places under each of their keys; a place without a name is under none.
fn by_key<'a>(n: usize, keys: impl Fn(usize) -> Vec<&'a str>) -> HashMap<&'a str, Vec<usize>> {
    let mut out: HashMap<&str, Vec<usize>> = HashMap::new();
    for i in 0..n {
        for k in keys(i).into_iter().filter(|k| !k.is_empty()) {
            out.entry(k).or_default().push(i);
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;
    use siren_store::Scratch;

    fn song(id: &str, title: &str, artist: &str, seconds: i64) -> Item {
        Item {
            id: id.into(),
            title: title.into(),
            artist: artist.into(),
            duration_ms: seconds * 1000,
            ..Item::default()
        }
    }

    fn named(id: &str, name: &str) -> Item {
        song(id, name, "", 0)
    }

    fn shown(rows: &[Item], groups: Vec<Vec<usize>>) -> Vec<String> {
        groups
            .iter()
            .map(|g| g.iter().map(|i| &*rows[*i].id).collect::<Vec<_>>().join("+"))
            .collect()
    }

    #[test]
    fn a_song_of_several_sources_is_one_row_where_the_first_of_them_stood() {
        let rows = [
            song("ytm:a", "SPIN", "Kroi", 215),
            song("spotify:x", "Other", "Kroi", 200),
            song("local:1", "Spin", "Kroi", 214),
            song("spotify:s", "SPIN", "Kroi", 214),
            song("ytm:b", "SPIN", "Kurt Darren", 214),
        ];
        assert_eq!(
            shown(&rows, songs(&rows, None)),
            ["spotify:s+ytm:a+local:1", "spotify:x", "ytm:b"]
        );
    }

    #[test]
    fn versions_and_songs_of_another_length_stay_apart() {
        let rows = [
            song("spotify:1", "Lemon", "米津玄師", 255),
            song("ytm:live", "Lemon (Live)", "米津玄師", 256),
            song("ytm:cover", "Lemon (Cover)", "米津玄師", 255),
            song("ytm:long", "Lemon", "米津玄師", 300),
            song("ytm:1", "Lemon", "米津玄師", 255),
        ];
        assert_eq!(
            shown(&rows, songs(&rows, None)),
            ["spotify:1+ytm:1", "ytm:live", "ytm:cover", "ytm:long"]
        );
    }

    #[test]
    fn a_name_in_another_script_is_the_same_song() {
        let rows = [
            song("spotify:1", "ジョジョ〜その血の運命", "富永TOMMY弘明", 263),
            song("spotify:2", "チーム友達", "千葉雄喜", 150),
            song("ytm:1", "JOJO SONO CHINO SADAME", "Hiroaki TOMMY Tominaga", 264),
            song("ytm:2", "チーム友達", "Yuki Chiba", 151),
        ];
        assert_eq!(shown(&rows, songs(&rows, None)), ["spotify:1+ytm:1", "spotify:2+ytm:2"]);
    }

    #[test]
    fn two_rows_of_one_source_stay_two() {
        let mut rows = [
            song("spotify:single", "Loom", "A", 200),
            song("spotify:album", "Loom", "A", 200),
            song("ytm:1", "Loom", "A", 200),
            song("ytm:2", "Loom", "A", 201),
        ];
        assert_eq!(
            shown(&rows, songs(&rows, None)),
            ["spotify:single+ytm:1+ytm:2", "spotify:album"]
        );
        rows[1].isrc = "krA".into();
        rows[2].isrc = "KRa".into();
        assert_eq!(
            shown(&rows, songs(&rows, None)),
            ["spotify:single+ytm:2", "spotify:album+ytm:1"]
        );
    }

    #[test]
    fn what_was_found_before_and_what_the_user_said_come_first() {
        let d = Scratch::new("library");
        let mut l = Links::open(d.path(""));
        let rows = [
            song("spotify:1", "One", "A", 200),
            song("spotify:2", "Two", "A", 200),
            song("ytm:1", "One", "A", 200),
            song("ytm:2", "둘", "B", 0),
        ];
        l.reject("spotify:1", "ytm:1", 1);
        l.put("ytm:2", "spotify:2", Sure::Name, 1);
        assert_eq!(
            shown(&rows, songs(&rows, Some(&l))),
            ["spotify:1", "spotify:2+ytm:2", "ytm:1"]
        );
    }

    #[test]
    fn a_whole_library_is_put_together_at_once() {
        let mut rows = Vec::new();
        for i in 0..3000i64 {
            let (t, a) = (format!("曲の{i}番目"), format!("Artist {}", i % 40));
            rows.push(song(&format!("spotify:{i}"), &t, &a, 150 + i % 150));
            let t = if i % 2 == 0 { t } else { format!("Song {i}") };
            rows.push(song(&format!("ytm:{i}"), &t, &a, 151 + i % 150));
        }
        let start = std::time::Instant::now();
        let n = songs(&rows, None).len();
        println!("{:?}", start.elapsed());
        assert_eq!(n, 4500);
    }

    #[test]
    fn an_album_is_one_row_and_another_edition_is_another() {
        let rows = [
            song("spotify:1", "1989 (Taylor's Version)", "Taylor Swift", 0),
            song("ytm:1", "1989", "Taylor Swift", 0),
            song("local:1", "1989", "Taylor Swift & Others", 0),
            song("spotify:2", "Lemon", "米津玄師", 0),
            song("local:2", "Lemon - EP", "米津玄師", 0),
            song("ytm:3", "Lemon", "Fool's Garden", 0),
            song("local:3", "", "", 0),
            song("ytm:4", "", "", 0),
        ];
        assert_eq!(
            shown(&rows, albums(&rows)),
            [
                "spotify:1",
                "ytm:1+local:1",
                "spotify:2+local:2",
                "ytm:3",
                "local:3",
                "ytm:4"
            ]
        );
    }

    #[test]
    fn an_artist_is_one_row_by_either_of_its_names() {
        let rows = [
            named("spotify:1", "IU"),
            named("ytm:1", "IU (아이유)"),
            named("local:1", "iu"),
            named("spotify:2", "Nirvana"),
            named("ytm:2", "Nirvana (UK)"),
            named("spotify:3", "Simon & Garfunkel"),
            named("local:3", "Simon"),
        ];
        assert_eq!(
            shown(&rows, artists(&rows)),
            ["spotify:1+ytm:1+local:1", "spotify:2", "ytm:2", "spotify:3", "local:3"]
        );
    }

    #[test]
    fn an_album_by_a_name_in_the_other_script_is_told_by_its_songs() {
        let want = song("spotify:1", "Palette", "IU", 0);
        let found = [
            song("ytm:1", "Palette", "아이유", 0),
            song("ytm:2", "Palette", "Kaskade", 0),
            song("ytm:3", "Palette (Live)", "아이유", 0),
            song("ytm:4", "Palette", "아이유 & 지드래곤", 0),
        ];
        assert_eq!(maybe_album(&want, &found), [0]);

        let album = |rows: &[(&str, i64)]| rows.iter().map(|(t, s)| song("", t, "", *s)).collect::<Vec<_>>();
        let ours = album(&[
            ("dlwlrma", 188),
            ("Palette", 217),
            ("Ending Scene", 210),
            ("Can't Love You Anymore", 200),
        ]);
        let theirs = album(&[
            ("이 지금", 188),
            ("팔레트", 217),
            ("이런 엔딩", 211),
            ("사랑이 잘", 200),
        ]);
        assert!(same_tracks(&ours, &theirs));
        assert!(!same_tracks(&ours, &theirs[..2]), "another edition");
        let other = album(&[("One", 150), ("Two", 240), ("Three", 190), ("Four", 233)]);
        assert!(!same_tracks(&ours, &other));
        assert!(!same_tracks(&ours[..1], &theirs[..1]), "one length says nothing");
        assert!(same_tracks(&ours[..1], &ours[..1]));
        assert!(!same_tracks(&[], &[]));
    }

    #[test]
    fn a_song_tells_an_artist_from_another_of_the_name() {
        let want = song("spotify:1", "Good Day", "IU", 233);
        let found = [
            song("ytm:cover", "Good Day (Cover)", "IU", 233),
            song("ytm:other", "Good Day", "Nappy Roots", 233),
            song("ytm:1", "Good Day", "아이유", 234),
        ];
        assert_eq!(artist_by_song("IU", &want, &found), Some(2));
        assert_eq!(artist_by_song("IU", &want, &found[..2]), None);
        // (two artists named "Vaundy": the other one has no such song)
        let want = song("ytm:1", "怪獣の花唄", "Vaundy", 224);
        let found = [
            song("spotify:other", "Another", "Vaundy", 224),
            song("spotify:1", "怪獣の花唄", "Vaundy", 224),
        ];
        assert_eq!(artist_by_song("Vaundy", &want, &found), Some(1));
        assert_eq!(artist_by_song("Vaundy", &want, &found[..1]), None);
        // (a song they made together is no page of the one asked for)
        let want = song("spotify:1", "eight", "IU, SUGA", 167);
        let found = [song("ytm:1", "eight", "SUGA", 167), song("ytm:2", "eight", "IU", 168)];
        assert_eq!(artist_by_song("IU", &want, &found), Some(1));
    }
}
