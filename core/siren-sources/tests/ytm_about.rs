//! What YouTube Music tells of a song, read off real answers of 12-23 (signed out, Korean, cut to a few rows a shelf).

use siren_net::{Answer, Http, NetError, Request};
use siren_sources::ytm::catalog::{Account, Catalog};
use siren_sources::ytm::{Kind, about, parse};
use siren_text::json::{self, Value};
use std::sync::{Arc, Mutex};

fn file(name: &str) -> Value {
    let dir = concat!(env!("CARGO_MANIFEST_DIR"), "/../../next/src/test/resources/ytm/");
    json::object(&std::fs::read_to_string(format!("{dir}{name}.json")).unwrap()).unwrap()
}

#[test]
fn a_songs_answer_says_where_more_of_it_is() {
    let l = about::leads(&file("song_next"), "ENQANfv2ANQ");
    assert_eq!((&*l.related, &*l.credits), ("MPTRt_J5zKmRO4m3x-1", "MPTCENQANfv2ANQ"));
    let song = l.song.unwrap();
    assert_eq!(
        (&*song.title, &*song.album_id, song.duration_ms),
        ("怪獣の花唄", "MPREb_J5zKmRO4m3x", 225_000)
    );
    let artists: Vec<_> = l.artists.iter().map(|a| (&*a.name, &*a.id)).collect();
    assert_eq!(artists, [("Vaundy", "UC8_Ag6BVp43Vmrx6eillK9g")]);
    // (another song's answer: its tab may be, its credits are not this song's)
    let other = about::leads(&file("song_next"), "aaaaaaaaaaa");
    assert_eq!((other.song, &*other.credits), (None, ""));
    assert_eq!(
        about::leads(&file("song_credits"), "ENQANfv2ANQ"),
        about::Leads::default()
    );
}

#[test]
fn credits_are_the_pages_own_words() {
    let all = about::credits(&file("song_credits"));
    let said: Vec<_> = all.iter().map(|c| (&*c.role, &*c.names)).collect();
    assert_eq!(
        said,
        [
            ("연주", "Vaundy"),
            ("작곡", "Vaundy"),
            ("음악 메타데이터 제공", "SDR Inc.")
        ]
    );
    assert_eq!(about::credits(&file("song_next")), []);
}

#[test]
fn related_is_told_apart_by_what_it_is() {
    let r = about::related(&file("song_related"));
    let counts = [r.songs.len(), r.playlists.len(), r.artists.len()];
    assert!(counts.iter().all(|n| *n >= 3), "{counts:?}");
    let good = |l: &[siren_sources::ytm::Item], k: Kind| {
        l.iter()
            .all(|i| i.kind == k && !i.title.is_empty() && !i.thumb.is_empty())
    };
    assert!(good(&r.songs, Kind::Song) && good(&r.playlists, Kind::Playlist) && good(&r.artists, Kind::Artist));
    assert!(
        r.songs
            .iter()
            .all(|s| s.video_type != "MUSIC_VIDEO_TYPE_OMV" && !s.artist.is_empty()),
        "{:?}",
        r.songs
    );
    assert_eq!(about::related(&file("song_credits")), about::Related::default());
}

#[test]
fn an_artists_page_tells_of_the_artist() {
    let d = parse::detail(&file("artist_about"), "UCx", Kind::Artist, "");
    assert!(d.about.starts_with("이요와는 일본의 음악가이자"), "{}", d.about);
    assert!(d.about.contains("Creative Commons"), "where it is from stays");
    assert_eq!(
        (&*d.subscribers, &*d.listeners),
        ("구독자 68.7만명", "월간 시청자 662만명")
    );
    assert_eq!((d.subscribed, &*d.list_id, d.saved), (Some(false), "", None));
}

#[test]
fn an_albums_page_tells_of_the_album() {
    let d = parse::detail(&file("album_about"), "MPREb_x", Kind::Album, "");
    assert!(d.about.starts_with("《Night Visions》는"), "{}", d.about);
    assert_eq!(
        (&*d.list_id, d.saved),
        ("OLAK5uy_k9PV-um_nEVOhSlzu0Zs4k5BsJn40wLGE", Some(false))
    );
    assert_eq!(d.plays, ["24억회 재생", "2942만회 재생", "8.8억회 재생"]);
    // (an album nobody wrote of; a page of another making)
    let bare = parse::detail(&file("song_album"), "MPREb_x", Kind::Album, "");
    assert_eq!(
        (&*bare.about, &*bare.subtitle, &bare.plays[..]),
        ("", "Vaundy · 싱글 • 2020년", &["3.8억회 재생".to_string()][..])
    );
    let old = parse::detail(&file("album_detail"), "MPREb_x", Kind::Album, "");
    assert_eq!(
        (&*old.about, &*old.list_id, old.saved, old.plays.len()),
        ("", "", None, 0)
    );
}

/// YouTube Music with the song of these answers. [asked]: the pages asked for; [down]: one that does not answer.
#[derive(Default)]
struct Music {
    asked: Mutex<Vec<String>>,
    down: Mutex<Option<&'static str>>,
}

struct Shared(Arc<Music>);

impl Http for Shared {
    fn send(&self, r: &Request) -> Result<Answer, NetError> {
        let body = json::object(std::str::from_utf8(r.body.as_ref().unwrap()).unwrap()).unwrap();
        let page = match body.text("browseId") {
            id if id.is_empty() => body.text("videoId"),
            id => id,
        };
        let (code, name) = match &*page {
            p if Some(p) == *self.0.down.lock().unwrap() => (503, ""),
            "ENQANfv2ANQ" => (200, "song_next"),
            "MPTCENQANfv2ANQ" => (200, "song_credits"),
            "MPTRt_J5zKmRO4m3x-1" => (200, "song_related"),
            "MPREb_J5zKmRO4m3x" => (200, "song_album"),
            "UC8_Ag6BVp43Vmrx6eillK9g" => (200, "artist_about"),
            _ => (404, ""),
        };
        self.0.asked.lock().unwrap().push(page);
        let body = if name.is_empty() {
            "{}".into()
        } else {
            file(name).written()
        };
        Ok(Answer {
            code,
            headers: Vec::new(),
            body: body.into_bytes(),
        })
    }
}

struct Nobody;

impl Account for Nobody {
    fn headers(&self) -> Vec<(String, String)> {
        Vec::new()
    }
    fn searched(&self) {}
}

#[test]
fn a_songs_facts_are_five_requests_and_are_kept_whole() {
    let net = Arc::new(Music::default());
    let c = Catalog::new(Arc::new(Shared(net.clone())), "ko", "KR", Arc::new(Nobody));
    let f = c.facts("ENQANfv2ANQ").unwrap();
    assert_eq!(net.asked.lock().unwrap().len(), 5);
    assert!(f.whole);
    let (album, artist) = (f.album.as_ref().unwrap(), f.artist.as_ref().unwrap());
    assert_eq!((&*album.browse_id, album.tracks.len()), ("MPREb_J5zKmRO4m3x", 1));
    assert_eq!(&*artist.subscribers, "구독자 68.7만명");
    assert_eq!((f.credits.len(), f.related.songs.is_empty()), (3, false));

    // (as it is read back: all but whose account asked, and what kind of video a song is)
    let mut back = about::saved(&about::write(&f)).unwrap();
    let (was, is) = (f.artist.as_ref().unwrap(), back.artist.as_mut().unwrap());
    assert_eq!((was.subscribed, is.subscribed), (Some(false), Some(false)));
    assert_eq!((&was.about, &was.tracks.len()), (&is.about, &is.tracks.len()));
    assert_eq!((back.credits, back.related.playlists), (f.credits, f.related.playlists));
    assert_eq!(back.album.unwrap().plays, ["3.8억회 재생"]);
    assert_eq!(back.song.unwrap().title, "怪獣の花唄");
    assert_eq!(about::saved("nothing"), None);

    // (a page that does not answer leaves the others)
    *net.down.lock().unwrap() = Some("MPTRt_J5zKmRO4m3x-1");
    let f = c.facts("ENQANfv2ANQ").unwrap();
    assert!(!f.whole && f.related == about::Related::default() && f.album.is_some());
    // (without the song's own there is nothing; what is no video is not asked for)
    *net.down.lock().unwrap() = Some("ENQANfv2ANQ");
    assert!(c.facts("ENQANfv2ANQ").is_err());
    let asked = net.asked.lock().unwrap().len();
    assert_eq!(c.facts("no video").unwrap(), about::Facts::default());
    assert_eq!(net.asked.lock().unwrap().len(), asked);
}

/// Takes every request; [sent]: the address and the playlist named in it.
#[derive(Default)]
struct Taker(Mutex<Vec<(String, String)>>);

struct SharedTaker(Arc<Taker>);

impl Http for SharedTaker {
    fn send(&self, r: &Request) -> Result<Answer, NetError> {
        let body = json::object(std::str::from_utf8(r.body.as_ref().unwrap()).unwrap()).unwrap();
        let of = body.get("target").map(|t| t.text("playlistId")).unwrap_or_default();
        let path = r
            .url
            .split('?')
            .next()
            .unwrap()
            .rsplit("/v1/")
            .next()
            .unwrap()
            .to_string();
        self.0.0.lock().unwrap().push((path, of));
        Ok(Answer {
            code: 200,
            headers: Vec::new(),
            body: b"{}".to_vec(),
        })
    }
}

struct SignedIn;

impl Account for SignedIn {
    fn headers(&self) -> Vec<(String, String)> {
        vec![("Cookie".into(), "SID=x".into())]
    }
    fn searched(&self) {}
}

#[test]
fn an_album_is_kept_by_its_own_list_and_nothing_else_is() {
    let net = Arc::new(Taker::default());
    let list = "OLAK5uy_k9PV-um_nEVOhSlzu0Zs4k5BsJn40wLGE";
    let out = Catalog::new(Arc::new(SharedTaker(net.clone())), "ko", "KR", Arc::new(Nobody));
    assert!(out.save_album(list, true).is_err(), "signed out there is no library");
    let c = Catalog::new(Arc::new(SharedTaker(net.clone())), "ko", "KR", Arc::new(SignedIn));
    c.save_album(list, true).unwrap();
    c.save_album(list, false).unwrap();
    for other in ["", "MPREb_J5zKmRO4m3x", "PLabcdefghijk", "LM"] {
        assert!(c.save_album(other, true).is_err(), "{other}");
    }
    let want = [("like/like", list), ("like/removelike", list)].map(|(p, l)| (p.to_string(), l.to_string()));
    assert_eq!(*net.0.lock().unwrap(), want);
}
