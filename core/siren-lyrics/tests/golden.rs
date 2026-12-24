//! The lyrics' rules answer as their Kotlin did (golden/lyrics). `line-at` and the slots of `timeline` are still
//! Kotlin's.

use siren_golden::{Value, check, check_part, json, list, long, text, without_empty};
use siren_lyrics::page::{self, PageLine};
use siren_lyrics::pairs::{self, Keep};
use siren_lyrics::rank::{self, Hit, Query};
use siren_lyrics::song::{self, Found, GeniusHit};
use siren_lyrics::{Backing, Line, Lyrics, Word, borrow, credit, ends, formats, hangul, korean, lrc, timeline, ttml};

// ---- the files' data classes

fn opt(v: &Value, name: &str) -> Option<String> {
    v[name].as_str().map(String::from)
}

fn is(v: &Value, name: &str) -> bool {
    v[name].as_bool().unwrap_or_default()
}

fn float(v: &Value, name: &str) -> f32 {
    v[name].as_f64().unwrap_or_default() as f32
}

fn word(v: &Value) -> Word {
    Word {
        start_ms: long(v, "startMs"),
        dur_ms: long(v, "durMs"),
        text: text(v, "text"),
    }
}

fn backing(v: &Value) -> Backing {
    Backing {
        start_ms: long(v, "startMs"),
        end_ms: long(v, "endMs"),
        text: text(v, "text"),
        words: list(v, "words", word),
        trans: opt(v, "trans"),
        pron: opt(v, "pron"),
        pron_made: None,
    }
}

fn line(v: &Value) -> Line {
    Line {
        start_ms: long(v, "startMs"),
        end_ms: long(v, "endMs"),
        text: text(v, "text"),
        words: v["words"].as_array().map(|w| w.iter().map(word).collect()),
        trans: opt(v, "trans"),
        pron: opt(v, "pron"),
        pron_made: None,
        explicit_end: is(v, "explicitEnd"),
        note: is(v, "note"),
        voice: long(v, "voice") as i32,
        backing: v.get("backing").map(backing),
    }
}

fn read(v: &Value) -> Lyrics {
    Lyrics {
        lines: list(v, "lines", line),
        synced: is(v, "synced"),
        source: text(v, "source"),
        src_duration_ms: long(v, "srcDurationMs"),
        page: opt(v, "page"),
        loose: is(v, "loose"),
        src_bpm: float(v, "srcBpm"),
        trans_by: opt(v, "transBy"),
    }
}

fn lyrics(c: &Value) -> Lyrics {
    read(&c["lyrics"])
}

/// (what is null or, where it can't be null, empty is left out: an empty translation is written)
fn written(l: &Lyrics) -> Value {
    let word = |w: &Word| without_empty(json!({"startMs": w.start_ms, "durMs": w.dur_ms, "text": w.text}));
    let words = |w: &[Word]| w.iter().map(word).collect::<Value>();
    let backing = |b: &Backing| {
        without_empty(json!({
            "startMs": b.start_ms, "endMs": b.end_ms, "text": b.text, "words": words(&b.words), "trans": b.trans, "pron": b.pron,
        }))
    };
    let line = |l: &Line| {
        let mut o = without_empty(json!({
            "startMs": l.start_ms, "endMs": l.end_ms, "text": l.text, "explicitEnd": l.explicit_end, "note": l.note,
            "voice": l.voice, "backing": l.backing.as_ref().map(backing),
        }));
        for (name, v) in [("trans", &l.trans), ("pron", &l.pron)] {
            if let Some(t) = v {
                o[name] = json!(t);
            }
        }
        if let Some(w) = &l.words {
            o["words"] = words(w);
        }
        o
    };
    without_empty(json!({
        "lines": l.lines.iter().map(line).collect::<Value>(), "synced": l.synced, "source": l.source, "srcDurationMs": l.src_duration_ms,
        "page": l.page, "loose": l.loose, "srcBpm": l.src_bpm, "transBy": l.trans_by,
    }))
}

fn maybe(l: Option<Lyrics>) -> Value {
    l.map_or(Value::Null, |l| written(&l))
}

fn page_line(v: &Value) -> PageLine {
    PageLine {
        orig: text(v, "orig"),
        ko: opt(v, "ko"),
        pron: opt(v, "pron"),
    }
}

fn page_lines(c: &Value) -> Vec<PageLine> {
    list(c, "pairs", page_line)
}

fn written_pages(p: &[PageLine]) -> Value {
    let one = |p: &PageLine| {
        let mut o = without_empty(json!({"orig": p.orig}));
        for (name, v) in [("ko", &p.ko), ("pron", &p.pron)] {
            if let Some(t) = v {
                o[name] = json!(t);
            }
        }
        o
    };
    p.iter().map(one).collect()
}

fn keep(c: &Value) -> Keep {
    match c["keep"].as_str() {
        Some("NONE") => Keep::None,
        Some("ALL") => Keep::All,
        Some("BETWEEN") => Keep::Between,
        Some("BETWEEN_LYRIC") => Keep::BetweenLyric,
        k => panic!("keep {k:?}"),
    }
}

// ---- the files the providers answer with

#[test]
fn lrc() {
    check("lyrics/lrc", |c| {
        maybe(lrc::parse(&text(c, "synced"), &text(c, "plain")))
    });
}

#[test]
fn yrc() {
    check("lyrics/yrc", |c| maybe(lrc::parse_yrc(&text(c, "text"))));
}

#[test]
fn any() {
    check("lyrics/any", |c| {
        maybe(formats::parse_any(&text(c, "raw"), is(c, "wantKorean")))
    });
}

#[test]
fn lyrics_plus() {
    check("lyrics/lyrics-plus", |c| maybe(formats::lyrics_plus(&text(c, "body"))));
}

#[test]
fn unison() {
    check("lyrics/unison", |c| {
        maybe(formats::unison(&text(c, "body"), is(c, "wantKorean")))
    });
}

#[test]
fn ttml() {
    check("lyrics/ttml", |c| {
        ttml::parse(&text(c, "xml"), is(c, "wantKorean")).map_or(Value::Null, |p| {
            let mut o =
                json!({"lyrics": written(&p.lyrics), "transLangs": p.trans_langs, "translitLangs": p.translit_langs});
            if p.agents != 0 {
                o["agents"] = json!(p.agents);
            }
            o
        })
    });
}

#[test]
fn ttml_time() {
    check("lyrics/ttml-time", |c| json!(ttml::time(&text(c, "s"))));
}

// ---- which answer is taken

#[test]
fn rank() {
    check("lyrics/rank", |c| {
        let found = list(c, "cands", |v| (lyrics(v), long(v, "order") as i32));
        rank::rank(&found, long(c, "trackMs"))
            .into_iter()
            .map(|i| found[i].1)
            .collect()
    });
}

#[test]
fn title() {
    check("lyrics/title", |c| {
        let s = text(c, "s");
        json!({"clean": song::clean_title(&s), "norm": song::norm(&s), "scripts": song::scripts(&s), "latinOnly": song::is_latin_only(&s),
            "japanese": song::is_japanese_title(&s), "speedVersion": borrow::is_speed_version(&s)})
    });
}

#[test]
fn same_title() {
    check("lyrics/same-title", |c| {
        let (w, f) = (text(c, "want"), text(c, "found"));
        json!({"same": song::same_title(&w, &f), "otherVersion": song::version_mismatch(&w, &f)})
    });
}

#[test]
fn same_artist() {
    check("lyrics/same-artist", |c| {
        let w = text(c, "want");
        let p = song::primary_artist(&w);
        json!({"primary": p, "same": song::same_artist(p, &text(c, "found"))})
    });
}

#[test]
fn unrelated() {
    check("lyrics/unrelated", |c| {
        json!(song::unrelated(
            &text(c, "artist"),
            &text(c, "title"),
            &text(c, "foundTitle"),
            &text(c, "foundArtists"),
            is(c, "lengthsClose")
        ))
    });
}

#[test]
fn apple_ranked() {
    check("lyrics/apple-ranked", |c| {
        let q = &c["query"];
        let q = Query {
            artist: text(q, "artist"),
            title: text(q, "title"),
            alt: opt(q, "alt"),
            duration_ms: long(q, "durationMs"),
        };
        let hits = list(c, "hits", |h| Hit {
            title: text(h, "title"),
            artist: text(h, "artist"),
            duration_ms: long(h, "durationMs"),
            word: is(h, "word"),
        });
        let (ranked, dropped) = rank::apple_hits(&hits, &q);
        let ranked: Value = ranked
            .iter()
            .map(|r| without_empty(json!({"hit": c["hits"][r.index], "romanized": r.romanized})))
            .collect();
        json!({"ranked": ranked, "dropped": dropped})
    });
}

#[test]
fn apple_file_fits() {
    check("lyrics/apple-file-fits", |c| {
        json!(rank::file_fits(
            long(c, "fileMs"),
            long(&c["cand"]["hit"], "durationMs"),
            is(&c["cand"], "romanized"),
            long(&c["query"], "durationMs")
        ))
    });
}

#[test]
fn original_title() {
    check("lyrics/original-title", |c| {
        let found = list(c, "cands", |v| Found {
            title: text(v, "title"),
            artist: text(v, "artist"),
            duration_ms: long(v, "durationMs"),
        });
        json!(song::own_title(
            &text(c, "title"),
            &text(c, "artist"),
            long(c, "durationMs"),
            &found
        ))
    });
}

#[test]
fn original_title_genius() {
    check("lyrics/original-title-genius", |c| {
        let hits = list(c, "hits", |v| GeniusHit {
            title: text(v, "title"),
            artists: text(v, "artists"),
            translation: is(v, "translation"),
        });
        json!(song::own_title_in_genius(&text(c, "artist"), &text(c, "title"), &hits))
    });
}

#[test]
fn reads_same() {
    check("lyrics/reads-same", |c| {
        json!(song::reads_same(&text(c, "latin"), &text(c, "japanese")))
    });
}

// ---- the lines themselves

#[test]
fn credit() {
    check("lyrics/credit", |c| {
        let s = text(c, "s");
        json!({"credit": credit::is_credit_line(&s), "korean": credit::credit_in_korean(&s)})
    });
}

#[test]
fn vocal_ms() {
    check("lyrics/vocal-ms", |c| json!(ends::vocal_ms(&text(c, "s"))));
}

#[test]
fn fit_ends() {
    check("lyrics/fit-ends", |c| {
        written(&ends::fit_ends(lyrics(c), long(c, "trackMs")))
    });
}

#[test]
fn dual_korean() {
    check("lyrics/dual-korean", |c| {
        let l = lyrics(c);
        json!({"mixed": korean::mixed_korean(&l), "needsKorean": korean::needs_korean(&l), "merged": written(&korean::merge_dual_korean(l))})
    });
}

#[test]
fn merge_translation() {
    check("lyrics/merge-translation", |c| {
        written(&korean::merge_translation(lyrics(c), &read(&c["trans"])))
    });
}

// ---- a page's lines beside them

#[test]
fn page_line_kind() {
    check("lyrics/page-line-kind", |c| {
        let s = text(c, "s");
        json!({"text": page::no_footnotes(&s), "meta": page::is_meta_line(&s), "romaji": page::is_romaji_line(&s), "junk": page::is_junk_line(&s),
            "letters": page::has_letters(&s)})
    });
}

#[test]
fn page_pairs() {
    check("lyrics/page-pairs", |c| {
        written_pages(&page::from_sequential(&list(c, "lines", |l| {
            l.as_str().unwrap_or_default().to_string()
        })))
    });
}

#[test]
fn page_ordered() {
    check("lyrics/page-ordered", |c| written_pages(&page::ordered(&page_lines(c))));
}

#[test]
fn page_retime() {
    check("lyrics/page-retime", |c| {
        maybe(pairs::retime(&lyrics(c), &page_lines(c), is(c, "wantKorean"), keep(c)).lyrics)
    });
}

#[test]
fn page_lay() {
    check("lyrics/page-lay", |c| {
        maybe(pairs::lay(&lyrics(c), &page_lines(c), is(c, "wantKorean"), keep(c)).lyrics)
    });
}

#[test]
fn page_overlay() {
    check("lyrics/page-overlay", |c| {
        maybe(pairs::overlay(&lyrics(c), &page_lines(c), is(c, "wantKorean")))
    });
}

#[test]
fn page_apply() {
    check("lyrics/page-apply", |c| {
        let (l, n) = pairs::apply(lyrics(c), &page_lines(c));
        json!([written(&l), n])
    });
}

#[test]
fn repeats() {
    check("lyrics/repeats", |c| written(&pairs::repeats(lyrics(c))));
}

#[test]
fn similarity() {
    check("lyrics/similarity", |c| {
        json!(pairs::similarity(&text(c, "a"), &text(c, "b")))
    });
}

// ---- how they sound in Hangul

#[test]
fn kana_to_hangul() {
    check("lyrics/kana-to-hangul", |c| {
        json!(hangul::kana_to_hangul(&text(c, "s")))
    });
}

#[test]
fn romaji_to_hangul() {
    check("lyrics/romaji-to-hangul", |c| {
        json!(hangul::romaji_to_hangul(&text(c, "s")))
    });
}

#[test]
fn romaji_fill() {
    check("lyrics/romaji-fill", |c| {
        let romaji = c["romaji"].as_object().map(|_| read(&c["romaji"]));
        json!({"japanese": hangul::is_japanese(&lyrics(c)), "filled": written(&hangul::fill(lyrics(c), romaji.as_ref()))})
    });
}

// ---- another recording's timing

#[test]
fn borrow() {
    check("lyrics/borrow", |c| {
        if !c["lyrics"].is_object() {
            return Value::Null;
        }
        let saved = c["savedStartMs"].as_i64().unwrap_or(-1);
        let l = lyrics(c);
        written(
            &borrow::for_track(
                l.clone(),
                &text(c, "title"),
                long(c, "trackMs"),
                saved,
                &text(c, "note"),
                float(c, "trackBpm"),
            )
            .unwrap_or(l),
        )
    });
}

#[test]
fn borrow_rate() {
    check("lyrics/borrow-rate", |c| {
        let (src, track) = (long(c, "srcMs"), long(c, "trackMs"));
        let rate = borrow::rate_for(&text(c, "title"), src, track, float(c, "trackBpm"), float(c, "srcBpm"));
        json!({"rate": rate, "startMs": borrow::guess_start_ms(long(c, "firstMs"), src, track, rate), "otherLength": borrow::other_length(track, src),
            "loose": borrow::is_loose_length(track, src)})
    });
}

// ---- what the page draws

#[test]
fn timeline() {
    let span =
        |s: &timeline::Span| without_empty(json!({"toChar": s.to_char, "startMs": s.start_ms, "endMs": s.end_ms}));
    let spans = |s: &[timeline::Span]| s.iter().map(span).collect::<Value>();
    let behind = |b: &timeline::Behind| {
        without_empty(json!({
            "startMs": b.start_ms, "endMs": b.end_ms, "text": b.text, "caption": b.caption, "spans": spans(&b.spans),
            "pronFrom": b.pron_from,
        }))
    };
    let shown = |s: &timeline::Shown| {
        without_empty(json!({
            "startMs": s.start_ms, "endMs": s.end_ms, "text": s.text, "caption": s.caption, "credit": s.credit,
            "spans": spans(&s.spans), "pronFrom": s.pron_from, "right": s.right, "behind": s.behind.as_ref().map(behind),
        }))
    };
    check_part("lyrics/timeline", "lines", |c| {
        timeline::shown(&lyrics(c), is(c, "sing"), is(c, "preview"), is(c, "koreanCredits"))
            .iter()
            .map(shown)
            .collect()
    });
}

#[test]
fn tag_line() {
    check("lyrics/tag-line", |c| json!(timeline::is_tag_line(&text(c, "s"))));
}

#[test]
fn store() {
    check("lyrics/store", |c| {
        let o = siren_text::json::read(&c["json"].to_string()).expect("JSON");
        let l = Lyrics::from_json(&o).expect("lyrics");
        let json: Value = l.json().written().parse().expect("JSON");
        json!({ "lyrics": written(&l), "json": json })
    });
}
