//! The translation engines asked over the network, https only and no redirects:
//!  • deepl / google / papago — the official APIs with the user's own key, sent only to that service, never in an address.
//!  • gweb — Google's keyless web translation (translate.googleapis.com, the one the browser add-on uses; no key, no
//!    token, unofficial, so it may stop answering). A song goes in a few batches, each line followed by a marker. It also
//!    writes how Japanese sounds in Latin letters ([sound]), which is asked without a translation.

use super::{Translate, already_in, by_line, guess_lang};
use crate::reading::UNREAD;
use regex::Regex;
use siren_net::{Http, Request};
use siren_text::json::{self, Object, Value};
use siren_text::{is_blank, len, re, take, trim, web};
use std::sync::atomic::{AtomicBool, AtomicUsize, Ordering};
use std::sync::{Arc, LazyLock, mpsc};
use std::thread;
use std::time::{Duration, Instant};

const DEEPL_FREE: &str = "https://api-free.deepl.com/v2/translate";
const DEEPL_PRO: &str = "https://api.deepl.com/v2/translate";
const GOOGLE: &str = "https://translation.googleapis.com/language/translate/v2";
const PAPAGO: &str = "https://papago.apigw.ntruss.com/nmt/v1/translation";
const GWEB: &str = "https://translate.googleapis.com/translate_a/single";
/// The only hosts the engines talk to.
const HOSTS: &[&str] = &[
    "api-free.deepl.com",
    "api.deepl.com",
    "translation.googleapis.com",
    "papago.apigw.ntruss.com",
    "translate.googleapis.com",
];
const FORM: &str = "application/x-www-form-urlencoded; charset=UTF-8";
/// The most characters of one text sent.
const TEXT: usize = 4800;

/// The user's own keys, for the engine that is asked.
#[derive(Clone, Default)]
pub struct Keys {
    pub deepl: Option<String>,
    pub google: Option<String>,
    pub papago_id: Option<String>,
    pub papago_secret: Option<String>,
}

fn key(k: &Option<String>) -> Option<&str> {
    k.as_deref().map(trim).filter(|k| !k.is_empty())
}

/// [engine]'s translations of [texts] ([all]: every line of the song, for its language), one entry per text.
pub fn ask(
    net: &Arc<dyn Http>,
    engine: &str,
    keys: &Keys,
    texts: &[String],
    all: &[String],
    target: &str,
) -> Option<Vec<Option<String>>> {
    let grouped = |f: &Translate| by_line(texts, guess_lang(all), target, f);
    match engine {
        "deepl" => Some(grouped(&|t, from| deepl(&**net, key(&keys.deepl)?, t, from, target))),
        "google" => Some(grouped(&|t, from| google(&**net, key(&keys.google)?, t, from, target))),
        "papago" => papago(&**net, key(&keys.papago_id)?, key(&keys.papago_secret)?, texts, target),
        "gweb" => gweb(net, texts, target),
        _ => None,
    }
}

fn post(
    net: &dyn Http,
    url: &str,
    kind: &str,
    body: String,
    headers: &[(&str, &str)],
    connect_ms: u64,
    read_ms: u64,
) -> Option<String> {
    let mut r = Request {
        connect_ms,
        read_ms,
        body: Some(body.into_bytes()),
        ..Request::api("POST", url).only(HOSTS)
    }
    .header("Content-Type", kind)
    .header("User-Agent", "SirenNext (Android)");
    for (k, v) in headers {
        r = r.header(k, v);
    }
    net.send(&r).ok().filter(|a| a.code == 200).map(|a| a.text())
}

/// The lines as one newline-joined text (the engine then translates each line knowing the ones around it), split back into
/// lines; None when the line count came back different (then they go in a batch).
fn as_one_text(lines: &[String], translate: impl Fn(&str) -> Option<String>) -> Option<Vec<String>> {
    if lines.len() < 2 {
        return None;
    }
    let text = lines
        .iter()
        .map(|l| l.replace('\n', " "))
        .collect::<Vec<_>>()
        .join("\n");
    if len(&text) > TEXT {
        return None;
    }
    let got = translate(&text)?;
    let got: Vec<String> = got.split('\n').map(|l| trim(l).to_string()).collect();
    (got.len() == lines.len()).then_some(got)
}

fn list(l: &[String]) -> Value {
    Value::Array(l.iter().map(|t| Value::from(&**t)).collect())
}

fn deepl(net: &dyn Http, key: &str, lines: &[String], from: &str, target: &str) -> Option<Vec<String>> {
    let url = if key.ends_with(":fx") { DEEPL_FREE } else { DEEPL_PRO };
    let auth = format!("DeepL-Auth-Key {key}");
    let ask = |texts: Value, whole: bool| {
        let body = Object::new()
            .put("text", texts)
            .put("target_lang", target.to_uppercase())
            .put_if(whole, "split_sentences", "nonewlines")
            .put("source_lang", from.to_uppercase());
        let body = Value::from(body).written();
        let headers = [("Authorization", &*auth)];
        json::object(&post(net, url, "application/json", body, &headers, 6000, 15000)?).ok()
    };
    let one = |text: &str| {
        let o = ask(Value::Array(vec![text.into()]), true)?;
        text_of(o.array("translations")?.first()?, "text")
    };
    as_one_text(lines, one).or_else(|| {
        in_parts(lines, 50, |part| {
            let o = ask(list(part), false)?;
            o.array("translations")?.iter().map(|t| text_of(t, "text")).collect()
        })
    })
}

fn google(net: &dyn Http, key: &str, lines: &[String], from: &str, target: &str) -> Option<Vec<String>> {
    // (the key goes in a header, not the address)
    let ask = |texts: Value| {
        let body = Object::new()
            .put("q", texts)
            .put("target", target)
            .put("format", "text")
            .put("source", from);
        let body = Value::from(body).written();
        let headers = [("X-Goog-Api-Key", key)];
        let o = json::object(&post(net, GOOGLE, "application/json", body, &headers, 6000, 15000)?).ok()?;
        o.child("data")?.array("translations").map(<[Value]>::to_vec)
    };
    let one = |text: &str| text_of(ask(Value::Array(vec![text.into()]))?.first()?, "translatedText");
    as_one_text(lines, one).or_else(|| {
        in_parts(lines, 100, |part| {
            ask(list(part))?.iter().map(|t| text_of(t, "translatedText")).collect()
        })
    })
}

fn text_of(o: &Value, name: &str) -> Option<String> {
    o.is_object().then(|| o.text(name))
}

fn in_parts(lines: &[String], most: usize, ask: impl Fn(&[String]) -> Option<Vec<String>>) -> Option<Vec<String>> {
    let parts: Option<Vec<Vec<String>>> = lines.chunks(most).map(ask).collect();
    Some(parts?.concat())
}

/// NAVER Cloud Papago: one text per call, so the lines go as one newline-joined text.
fn papago(net: &dyn Http, id: &str, secret: &str, lines: &[String], target: &str) -> Option<Vec<Option<String>>> {
    let from = match guess_lang(lines) {
        "zh" => "zh-CN",
        l => l,
    };
    let mut out = Vec::new();
    let mut i = 0;
    while i < lines.len() {
        let start = i;
        let mut text = String::new();
        while i < lines.len() && len(&text) + len(&lines[i]) + 1 < TEXT {
            if !text.is_empty() {
                text.push('\n');
            }
            text.push_str(&lines[i]);
            i += 1;
        }
        if i == start {
            text.push_str(take(&lines[i], TEXT));
            i += 1;
        }
        let form = format!(
            "source={}&target={}&text={}",
            web::encode(from),
            web::encode(target),
            web::encode(&text)
        );
        let headers = [("X-NCP-APIGW-API-KEY-ID", id), ("X-NCP-APIGW-API-KEY", secret)];
        let o = json::object(&post(net, PAPAGO, FORM, form, &headers, 6000, 15000)?).ok()?;
        let got = o.child("message")?.child("result")?.text("translatedText");
        let got: Vec<Option<String>> = got.split('\n').map(|l| Some(l.into())).collect();
        if got.len() != i - start {
            return None; // (line count changed: no translation on a wrong line)
        }
        out.extend(got);
    }
    Some(out)
}

// ---- gweb

/// Characters per call, calls at once, and the time the whole answer may take.
const GWEB_BATCH: usize = 3500;
const GWEB_PARALLEL: usize = 2;
const GWEB_LIMIT: Duration = Duration::from_secs(12);

/// The marker after line [i] of a batch: U+E000, the index in 4 digits, U+E001 (private use, left alone by the engine
/// where it translates).
fn marker(i: usize) -> String {
    format!("\u{E000}{i:04}\u{E001}")
}

/// A batch's text: every line followed by a newline, its marker and a newline (the last one too, so every line ends).
fn marked(lines: &[String], marker: fn(usize) -> String) -> String {
    let line = |(i, l): (usize, &String)| format!("{}\n{}\n", l.replace('\n', " "), marker(i));
    lines.iter().enumerate().map(line).collect()
}

/// Lines split into batches of at most [GWEB_BATCH] characters each (a longer line goes alone).
fn batches(lines: &[String]) -> Vec<&[String]> {
    let mut out = Vec::new();
    let (mut start, mut size) = (0, 0);
    for (i, l) in lines.iter().enumerate() {
        let n = len(l) + 8;
        if i > start && size + n > GWEB_BATCH {
            out.push(&lines[start..i]);
            (start, size) = (i, 0);
        }
        size += n;
    }
    if start < lines.len() {
        out.push(&lines[start..]);
    }
    out
}

/// The engine's answer (`root[0][i][0]` joined) split back into [count] lines on the markers (the closing one may come back
/// as U+E000 too); None when it is not an answer or the line count differs (nothing is laid on wrong lines).
fn split(body: &str, count: usize) -> Option<Vec<String>> {
    static MARK: LazyLock<Regex> = LazyLock::new(|| re("\\s*\u{E000}\\s*\\d{4}\\s*[\u{E000}\u{E001}]\\s*"));
    cut(&said(body, 0)?, &MARK, count)
}

/// The answer's text: the pieces (`root[0][i]`) joined, [at] its place in each (0 the translation, 3 the sound).
fn said(body: &str, at: usize) -> Option<String> {
    let Ok(Value::Array(root)) = json::read(body) else {
        return None;
    };
    let Value::Array(pieces) = root.first()? else {
        return None;
    };
    let piece = |p: &Value| {
        p.items()
            .get(at)
            .filter(|t| !matches!(t, Value::Null))
            .map(Value::as_text)
    };
    Some(pieces.iter().filter_map(piece).collect())
}

/// [text] cut at the markers [mark]; None when there are not [count] lines.
fn cut(text: &str, mark: &Regex, count: usize) -> Option<Vec<String>> {
    let mut parts: Vec<String> = mark.split(text).map(|p| trim(p).to_string()).collect();
    // (every line ends with a marker: what follows the last one is empty)
    if parts.last().is_some_and(|p| is_blank(p)) {
        parts.pop();
    }
    (parts.len() == count).then_some(parts)
}

/// [texts] into [target]: lines already in it are not sent (None for them); None when nothing came back.
fn gweb(net: &Arc<dyn Http>, texts: &[String], target: &str) -> Option<Vec<Option<String>>> {
    let sent: Vec<usize> = (0..texts.len())
        .filter(|i| !is_blank(&texts[*i]) && !already_in(&texts[*i], target))
        .collect();
    let lines: Vec<String> = sent.iter().map(|i| texts[*i].clone()).collect();
    let target = target.to_string();
    let call = move |net: &dyn Http, b: &[String]| {
        let got = split(&gweb_call(net, &marked(b, marker), "auto", &target, "t")?, b.len())?;
        Some(got.into_iter().map(Some).collect())
    };
    let got = in_batches(net, &lines, Arc::new(call));
    let mut out = vec![None; texts.len()];
    for (i, t) in sent.into_iter().zip(got) {
        out[i] = t;
    }
    out.iter().any(Option::is_some).then_some(out)
}

/// What [call] says of a batch of lines, one entry per line.
type Call = dyn Fn(&dyn Http, &[String]) -> Option<Vec<Option<String>>> + Send + Sync;

/// [lines] in batches, [GWEB_PARALLEL] at once, all within [GWEB_LIMIT]. A batch that failed leaves only its own lines out
/// (None, as an empty answer).
fn in_batches(net: &Arc<dyn Http>, lines: &[String], call: Arc<Call>) -> Vec<Option<String>> {
    let batches: Vec<Vec<String>> = batches(lines).into_iter().map(<[String]>::to_vec).collect();
    let starts: Vec<usize> = batches
        .iter()
        .scan(0, |at, b| Some(std::mem::replace(at, *at + b.len())))
        .collect();
    let until = Instant::now() + GWEB_LIMIT;
    let work = Arc::new((batches, AtomicUsize::new(0), AtomicBool::new(false)));
    let (tell, told) = mpsc::channel();
    for _ in 0..GWEB_PARALLEL.min(work.0.len()) {
        let (net, work, tell, call) = (net.clone(), work.clone(), tell.clone(), call.clone());
        thread::spawn(move || {
            let (batches, next, over) = &*work;
            while !over.load(Ordering::Relaxed)
                && let k = next.fetch_add(1, Ordering::Relaxed)
                && let Some(b) = batches.get(k)
            {
                let _ = tell.send((k, call(&*net, b)));
            }
        });
    }
    drop(tell);
    let mut out = vec![None; lines.len()];
    // (over when every worker is done, or the time is)
    while let Ok((k, got)) = told.recv_timeout(until.saturating_duration_since(Instant::now())) {
        for (j, t) in got.into_iter().flatten().enumerate() {
            out[starts[k] + j] = t.filter(|t| !t.is_empty());
        }
    }
    work.2.store(true, Ordering::Relaxed);
    out
}

/// One batch to the keyless engine: a form POST, no key, no cookie. [want]: t the translation, rm how it sounds.
fn gweb_call(net: &dyn Http, text: &str, from: &str, target: &str, want: &str) -> Option<String> {
    let form = format!(
        "client=dict-chrome-ex&sl={from}&tl={}&dt={want}&q={}",
        web::encode(target),
        web::encode(text)
    );
    post(net, GWEB, FORM, form, &[], 5000, GWEB_LIMIT.as_millis() as u64)
}

/// The times a batch is asked how it sounds: once more without the lines that spoiled its answer, and once to spare.
const SOUND_ROUNDS: usize = 3;

/// How the Japanese [texts] sound, in Latin letters ("Yoru no sora ni"): one entry per text, [UNREAD] for one the engine
/// has no reading of, None where no answer came.
pub fn sound(net: &Arc<dyn Http>, texts: &[String]) -> Vec<Option<String>> {
    in_batches(net, texts, Arc::new(sound_call))
}

/// The marker after line [i] where the sound is asked: there the private-use ones do not come back, and after these a line
/// is read as the beginning of one.
fn sound_marker(i: usize) -> String {
    format!("[{i:04}];")
}

/// A kanji the engine does not know (囊) changes its answer to the whole batch: every word is read by itself, its first
/// letter a capital, the spaces are in other places, and that kanji is in Chinese (náng). So the lines with one of those
/// are [UNREAD], and the others are asked again without them.
fn sound_call(net: &dyn Http, lines: &[String]) -> Option<Vec<Option<String>>> {
    static MARK: LazyLock<Regex> = LazyLock::new(|| re(r"\s*\[\s*\d{4}\s*\]\s*;\s*"));
    static BY_WORD: LazyLock<Regex> = LazyLock::new(|| re(r"\[\s+\d{4}"));
    static CHINESE: LazyLock<Regex> = LazyLock::new(|| re(r"(?:^|\s)[a-z]*[\p{Ll}--a-z]"));
    let mut out = vec![None; lines.len()];
    let mut left: Vec<usize> = (0..lines.len()).collect();
    for _ in 0..SOUND_ROUNDS {
        let asked: Vec<String> = left.iter().map(|i| lines[*i].clone()).collect();
        let body = gweb_call(net, &marked(&asked, sound_marker), "ja", "ko", "rm");
        let Some(text) = body.and_then(|b| said(&b, 3)) else {
            break;
        };
        let Some(got) = cut(&text, &MARK, left.len()) else {
            break;
        };
        let by_word = BY_WORD.is_match(&text);
        let unread = |t: &str| by_word && CHINESE.is_match(t);
        let again = got.iter().any(|t| unread(t));
        for (i, t) in std::mem::take(&mut left).into_iter().zip(got) {
            if unread(&t) {
                out[i] = Some(UNREAD.into());
            } else if again {
                left.push(i);
            } else {
                out[i] = Some(t);
            }
        }
        if left.is_empty() {
            break;
        }
    }
    Some(out)
}

#[cfg(test)]
mod tests {
    use super::*;
    use siren_net::{Answer, NetError};
    use std::sync::Mutex;

    /// The engine's answer shape: [[[translated, original, …], …], …]; [pieces] are the translated ones.
    fn answer<S: Into<String>>(pieces: impl IntoIterator<Item = S>) -> String {
        let pieces = pieces
            .into_iter()
            .map(|p| Value::Array(vec![Value::from(p.into()), "src".into(), Value::Null]));
        Value::Array(vec![Value::Array(pieces.collect()), Value::Null, "ja".into()]).written()
    }

    /// Answers a batch's text; what was sent is kept.
    struct Fake<F>(F, Mutex<Vec<String>>);

    impl<F: Fn(&str) -> Option<String> + Send + Sync> Http for Fake<F> {
        fn send(&self, r: &Request) -> Result<Answer, NetError> {
            assert_eq!((r.method, r.url), ("POST", GWEB));
            let form = String::from_utf8(r.body.clone().unwrap()).unwrap();
            let text = web::query(Some(&form), "q").unwrap();
            self.1.lock().unwrap().push(text.clone());
            Ok(Answer {
                code: 200,
                headers: Vec::new(),
                body: self.0(&text).ok_or(NetError::Timeout)?.into_bytes(),
            })
        }
    }

    fn asked(
        texts: &[&str],
        f: impl Fn(&str) -> Option<String> + Send + Sync + 'static,
    ) -> (Option<Vec<Option<String>>>, Vec<String>) {
        let fake = Arc::new(Fake(f, Mutex::default()));
        let net: Arc<dyn Http> = fake.clone();
        let texts: Vec<String> = texts.iter().map(|t| t.to_string()).collect();
        let got = ask(&net, "gweb", &Keys::default(), &texts, &texts, "ko");
        let sent = fake.1.lock().unwrap().clone();
        (got, sent)
    }

    fn lines_of(q: &str) -> usize {
        q.matches('\u{E000}').count()
    }

    #[test]
    fn every_line_ends_with_its_marker() {
        let q = marked(&["一行目".into(), "二\n行目".into()], marker);
        assert_eq!(q, "一行目\n\u{E000}0000\u{E001}\n二 行目\n\u{E000}0001\u{E001}\n");
    }

    #[test]
    fn the_answer_is_split_on_the_markers_either_closing_one() {
        // (the engine cuts the text into sentences on its own: the pieces are joined first)
        let body = answer([
            "첫 줄\n\u{E000}0000\u{E001}\n",
            "둘째 줄\n\u{E000} 0001\u{E000}\n",
            "셋째 줄\n\u{E000}0002\u{E001}\n",
        ]);
        assert_eq!(split(&body, 3).unwrap(), ["첫 줄", "둘째 줄", "셋째 줄"]);
    }

    #[test]
    fn an_answer_with_another_line_count_is_not_used() {
        let lost = answer(["첫 줄 둘째 줄\n\u{E000}0001\u{E001}\n"]);
        assert_eq!(split(&lost, 2), None);
        assert_eq!(split("<html>429</html>", 1), None);
        assert_eq!(asked(&["一行目", "二行目"], move |_| Some(lost.clone())).0, None);
    }

    #[test]
    fn lines_already_in_korean_are_not_sent_and_the_order_stays() {
        let number = |q: &str| Some(answer((0..lines_of(q)).map(|i| format!("번역{i}\n{}\n", marker(i)))));
        let (got, sent) = asked(&["夜の空に星が降る", "이미 한국어 가사", "君の声", " "], number);
        assert_eq!(sent.len(), 1);
        assert!(!sent[0].contains("한국어"));
        assert_eq!(got.unwrap(), [Some("번역0".into()), None, Some("번역1".into()), None]);
        let (got, sent) = asked(&["이미 한국어"], |_| panic!("asked"));
        assert!(got.is_none() && sent.is_empty());
    }

    #[test]
    fn batches_stay_under_the_limit_and_a_failed_one_leaves_only_its_lines() {
        let long = "行".repeat(1000);
        let lines: Vec<String> = (0..10).map(|i| format!("{long}{i}")).collect();
        let b = batches(&lines);
        assert_eq!(b.concat(), lines);
        assert!(b.iter().all(|b| len(&marked(b, marker)) <= GWEB_BATCH || b.len() == 1));
        assert!(b.len() > 1);
        let first = format!("{long}0");
        let texts: Vec<&str> = lines.iter().map(|l| &**l).collect();
        let (got, sent) = asked(&texts, move |q| {
            let line = |i| format!("줄\n{}\n", marker(i));
            (!q.contains(&first)).then(|| answer((0..lines_of(q)).map(line)))
        });
        assert_eq!(sent.len(), b.len());
        let got = got.unwrap();
        let (lost, came) = got.split_at(b[0].len());
        assert!(lost.iter().all(Option::is_none));
        assert!(came.iter().all(|t| t.as_deref() == Some("줄")));
    }

    /// The answer to how a text sounds: [[[null, null, null, sound]], …].
    fn sounding(text: String) -> String {
        let piece = Value::Array(vec![Value::Null, Value::Null, Value::Null, text.into()]);
        Value::Array(vec![Value::Array(vec![piece]), Value::Null, "ja".into()]).written()
    }

    fn sounds(
        texts: &[&str],
        f: impl Fn(&str) -> Option<String> + Send + Sync + 'static,
    ) -> (Vec<Option<String>>, Vec<String>) {
        let fake = Arc::new(Fake(f, Mutex::default()));
        let net: Arc<dyn Http> = fake.clone();
        let texts: Vec<String> = texts.iter().map(|t| t.to_string()).collect();
        let got = sound(&net, &texts);
        let sent = fake.1.lock().unwrap().clone();
        (got, sent)
    }

    #[test]
    fn how_lines_sound_is_split_on_its_own_markers() {
        let (got, sent) = sounds(&["夜の空", "君の声", "2024年"], |_| {
            Some(sounding(
                "Yoru no sora [0000]; kimi no koe [0001]; 2024-nen [0002];".into(),
            ))
        });
        assert_eq!(sent, ["夜の空\n[0000];\n君の声\n[0001];\n2024年\n[0002];\n"]);
        assert_eq!(
            got.into_iter().flatten().collect::<Vec<_>>(),
            ["Yoru no sora", "kimi no koe", "2024-nen"]
        );
    }

    #[test]
    fn a_kanji_it_does_not_know_costs_only_its_own_line() {
        // (its real answers: one 囊 has every line read word by word)
        let (got, sent) = sounds(&["嘘をついた", "囊を開けて", "一つの"], |q| {
            Some(sounding(if q.contains('囊') {
                "Uso O Tsui Ta [ 0000 ] ; náng O Ake Te [ 0001 ] ; Ichi Tsu no [ 0002 ] ;".into()
            } else {
                "uso o tsuita [0000]; hitotsu no [0001];".into()
            }))
        });
        assert_eq!(sent.len(), 2);
        let some = |t: &str| Some(t.to_string());
        assert_eq!(got, [some("uso o tsuita"), some(UNREAD), some("hitotsu no")]);
        // read word by word for a reason not to be seen: taken as it is
        let (got, sent) = sounds(&["嘘をついた"], |_| {
            Some(sounding("Uso O Tsui Ta [ 0000 ] ;".into()))
        });
        assert_eq!((got, sent.len()), (vec![some("Uso O Tsui Ta")], 1));
    }

    #[test]
    fn no_answer_or_another_line_count_gives_no_sound() {
        for a in [
            None,
            Some("<html>429</html>".to_string()),
            Some("[]".into()),
            Some("[[]]".into()),
            Some(answer(["번역"])),
            Some(sounding("yoru kimi [0001];".into())),
        ] {
            let (got, sent) = sounds(&["夜", "君"], move |_| a.clone());
            assert_eq!((got, sent.len()), (vec![None, None], 1));
        }
        assert_eq!(sounds(&[], |_| panic!("asked")).0, []);
    }

    #[test]
    fn only_their_hosts_over_https() {
        for url in [DEEPL_FREE, DEEPL_PRO, GOOGLE, PAPAGO, GWEB] {
            assert!(HOSTS.contains(&&*web::https_host(url).unwrap()));
        }
        for url in [
            "http://translate.googleapis.com/translate_a/single",
            "https://translate.google.com/translate_a/single",
            "https://translate.googleapis.com.evil.example/x",
        ] {
            assert_eq!(post(&siren_net::Net, url, FORM, String::new(), &[], 1000, 1000), None);
        }
    }
}
