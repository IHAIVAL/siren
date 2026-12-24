//! The Korean rows under a line, from an article to the screen: what it means, and with Sing on how it sounds.
//! (user 12-24 "코인노래방도 아니고 왜 코노거려": この showed 코노 twice, its translation 이 thrown away as too short)

use siren_lyrics::page::{PageLine, from_sequential};
use siren_lyrics::timeline::shown;
use siren_lyrics::{Backing, Line, Lyrics, Word, namuwiki, pairs, reading, ttml};

/// A song's lines as an article has them: the original, how it sounds, what it means.
const SONG: [[&str; 3]; 5] = [
    ["この", "코노", "이"],
    ["夜の空に星が降る", "요루노 소라니 호시가 후루", "밤하늘에 별이 내려"],
    ["この", "코노", "이"],
    [
        "声は風よりも遠くへ",
        "코에와 카제요리모 토오쿠에",
        "목소리는 바람보다도 멀리",
    ],
    [
        "明日の朝を待っている",
        "아시타노 아사오 맛테이루",
        "내일 아침을 기다리고 있어",
    ],
];

fn line(orig: &str, ko: &str, pron: Option<&str>) -> PageLine {
    PageLine {
        orig: orig.into(),
        ko: Some(ko.into()),
        pron: pron.map(Into::into),
    }
}

fn article(lyrics: &str) -> String {
    format!("<html><body><h2>1. 개요</h2><p>노래</p><h2>2. 가사</h2>{lyrics}</body></html>")
}

/// One row per line, the original's cell coloured and in bold.
fn table() -> String {
    let row = |[orig, pron, ko]: &[&str; 3]| {
        format!(
            "<tr><td style=\"background-color:#111\"><strong>{orig}</strong></td></tr><tr><td>{pron}</td></tr><tr><td>{ko}</td></tr>"
        )
    };
    article(&format!("<table>{}</table>", SONG.iter().map(row).collect::<String>()))
}

/// Lines under one another.
fn list() -> String {
    article(&SONG.iter().flatten().map(|l| format!("<p>{l}</p>")).collect::<String>())
}

/// [SONG] with word timing, as Apple has it.
fn synced() -> Lyrics {
    let lines = SONG.iter().enumerate().map(|(i, [orig, ..])| {
        let start_ms = 1_000 + i as i64 * 4_000;
        let word = Word {
            start_ms,
            dur_ms: 3_000,
            text: (*orig).into(),
        };
        Line {
            words: Some(vec![word]),
            ..Line::new(start_ms, start_ms + 3_000, *orig)
        }
    });
    Lyrics {
        lines: lines.collect(),
        synced: true,
        source: "Apple Music (lrc.red)".into(),
        ..Lyrics::default()
    }
}

fn captions(l: &Lyrics, sing: bool) -> Vec<Option<String>> {
    shown(l, sing, false, true).into_iter().map(|s| s.caption).collect()
}

#[test]
fn a_translation_of_one_syllable_is_the_lines_translation() {
    let lines: Vec<String> = SONG.iter().flatten().map(|l| (*l).into()).collect();
    let got = from_sequential(&lines);
    assert_eq!(got.len(), SONG.len());
    assert_eq!(got[0], line("この", "이", Some("코노")));
    // a page without the pronunciations
    let short = ["なぜ", "왜", "夜の空に", "밤하늘에"].map(String::from);
    assert_eq!(
        from_sequential(&short),
        [line("なぜ", "왜", None), line("夜の空に", "밤하늘에", None)]
    );
    // a letter that is no Hangul syllable, or stands alone, is still no lyric
    let stray = ["なぜ", "ㅋ", "夜の空に", "밤하늘에"].map(String::from);
    assert_eq!(from_sequential(&stray), [line("夜の空に", "밤하늘에", None)]);
}

#[test]
fn every_way_an_article_is_written_keeps_it() {
    for html in [table(), list()] {
        let got = namuwiki::parse(&html, "イデア").pairs;
        let want: Vec<_> = SONG.map(|[orig, pron, ko]| line(orig, ko, Some(pron))).into();
        assert_eq!(got, want);
    }
    // an older article: the original's cell and the Korean one side by side
    let cell = |at: usize| SONG.map(|l| l[at]).join("<br>");
    let html = article(&format!(
        "<table><tr><td>{}</td><td>{}</td></tr></table>",
        cell(0),
        cell(2)
    ));
    let want: Vec<_> = SONG.map(|[orig, _, ko]| line(orig, ko, None)).into();
    assert_eq!(namuwiki::parse(&html, "イデア").pairs, want);
}

#[test]
fn it_shows_what_it_means_and_how_it_sounds_once_each() {
    for html in [table(), list()] {
        let page = namuwiki::parse(&html, "イデア").pairs;
        let laid = pairs::lay(&synced(), &page, true, pairs::Keep::All).lyrics.unwrap();
        // the machine reads what the page left without a pronunciation
        let laid = reading::lay(&laid, &[("この".into(), "코노".into())]).unwrap_or(laid);
        assert_eq!(captions(&laid, true)[0].as_deref(), Some("이\n코노"));
        assert_eq!(captions(&laid, false)[2].as_deref(), Some("이"));
    }
}

#[test]
fn how_it_sounds_is_not_shown_again_when_it_is_what_it_means() {
    let mut l = synced();
    l.lines[0].trans = Some("라라라, 라".into());
    l.lines[0].pron_made = Some("라라라 라".into());
    l.lines[1].trans = Some("별이".into());
    l.lines[1].pron = Some("호시가".into());
    l.lines[1].backing = Some(Backing {
        text: "ラララ".into(),
        trans: Some("라라라".into()),
        pron: Some("라라라".into()),
        ..Backing::default()
    });
    let s = shown(&l, true, false, true);
    assert_eq!((s[0].caption.as_deref(), s[0].pron_from), (Some("라라라, 라"), -1));
    assert_eq!((s[1].caption.as_deref(), s[1].pron_from), (Some("별이\n호시가"), 3));
    let behind = s[1].behind.as_ref().unwrap();
    assert_eq!((behind.caption.as_deref(), behind.pron_from), (Some("라라라"), -1));
}

/// Apple's file with a pronunciation of its own (romaji, read in Hangul), under a page's translation.
#[test]
fn apples_own_pronunciation_stands_once_under_the_translation() {
    let sung = |i: usize, t: &str| format!("<p begin=\"{i}0.000\" end=\"{i}4.000\" itunes:key=\"L{i}\">{t}</p>");
    let said = |i: usize, t: &str| format!("<text for=\"L{i}\">{t}</text>");
    let ttml = format!(
        "<tt xmlns=\"http://www.w3.org/ns/ttml\" xmlns:itunes=\"http://music.apple.com/lyric-ttml-internal\" itunes:timing=\"Line\" xml:lang=\"ja\"><head><metadata><iTunesMetadata><transliterations><transliteration xml:lang=\"ja-Latn\">{}</transliteration></transliterations></iTunesMetadata></metadata></head><body dur=\"1:00.000\"><div>{}</div></body></tt>",
        said(1, "kono") + &said(2, "rarara") + &said(3, "yoru no sora"),
        sung(1, "この") + &sung(2, "ラララ") + &sung(3, "夜の空"),
    );
    let apple = ttml::parse(&ttml, true).unwrap().lyrics;
    let page = [("この", "이"), ("ラララ", "라라라"), ("夜の空", "밤하늘")].map(|(o, k)| line(o, k, None));
    let laid = pairs::lay(&apple, &page, true, pairs::Keep::All).lyrics.unwrap();
    assert_eq!(
        captions(&laid, true),
        ["이\n코노", "라라라", "밤하늘\n요루 노 소라"].map(|c| Some(c.into()))
    );
}
