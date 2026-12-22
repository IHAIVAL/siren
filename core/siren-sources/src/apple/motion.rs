//! An album's moving cover, from the album's public page: the album by the iTunes search (the artist and the whole name
//! must be the same: a deluxe or a remaster is another album), its page's videos, and what their playlists give.
//! Blocking: for a worker thread.

use super::{
    DEPTH, Look, MAX_HTML, Value, add_new, first_in, get, moved_page, norm, once, page, search, server_data, store,
    video_allowed,
};
use siren_net::Http;
use siren_text::regex::Regex;
use siren_text::{contains_ignoring_case, is_letter_or_digit_unit, nfkc, number, re, take, trim, web};
use std::sync::LazyLock;

const MAX_LIST: usize = 256 << 10;
/// The widest variant a cover takes.
const MAX_W: i32 = 1080;

pub const NONE_ON_PAGE: &str = "none on the page";
pub const NO_SQUARE_ON_PAGE: &str = "no square one on the page";

/// One moving cover's address: its key on the page (such as motionDetailSquare) and the playlist.
#[derive(Clone, Debug, PartialEq)]
pub struct Motion {
    pub key: String,
    pub url: String,
}

/// A playlist's shape: its variants (resolution, codecs), and the one looked into.
#[derive(Clone, Debug, PartialEq)]
pub struct Shape {
    pub variants: Vec<String>,
    pub picked: String,
    pub pieces: i32,
    pub one_file: bool,
    pub bytes: i64,
    pub seconds: f64,
    pub ext: String,
}

impl Shape {
    pub fn line(&self) -> String {
        let mut s = format!("{} variants", self.variants.len());
        if !self.picked.is_empty() {
            s += &format!(", picked {}", self.picked);
        }
        s += &match self.one_file {
            true => ", one file".into(),
            false => format!(", {} pieces", self.pieces),
        };
        if !self.ext.is_empty() {
            s += &format!(" .{}", self.ext);
        }
        s += &format!(", {} s", one_decimal(self.seconds));
        s + &if self.bytes > 0 {
            format!(", {} KB", self.bytes / 1024)
        } else {
            ", size unknown".into()
        }
    }
}

/// Java's `%.1f`: halves of the number as it is written go up.
fn one_decimal(v: f64) -> String {
    let s = format!("{v}");
    let Some((whole, part)) = s.split_once('.') else {
        return format!("{s}.0");
    };
    let up = part.as_bytes().get(1).is_some_and(|b| *b >= b'5');
    let tenths = format!("{whole}{}", &part[..1]).parse::<i64>().unwrap_or(0) + i64::from(up);
    format!("{}.{}", tenths / 10, tenths % 10)
}

/// How a look at one song's album went, for the self test.
#[derive(Clone, Debug, PartialEq)]
pub struct Outcome {
    pub album: String,
    pub stage: String,
    pub note: String,
    pub keys: Vec<String>,
    pub motions: Vec<Motion>,
    pub shape: Option<Shape>,
}

impl Outcome {
    pub fn line(&self) -> String {
        let album = match &*self.album {
            "" => "no album".into(),
            a => format!("album {a}"),
        };
        let videos = || self.motions.iter().map(|m| &*m.key).collect::<Vec<_>>().join(", ");
        let said = match &self.shape {
            Some(shape) => format!("video on the page ({}), {}", videos(), shape.line()),
            None if !self.motions.is_empty() => format!("video on the page ({}), playlist: {}", videos(), self.note),
            None => {
                let mut s = self.stage.clone();
                if !self.note.is_empty() {
                    s += &format!(": {}", self.note);
                }
                if !self.keys.is_empty() {
                    s += &format!(" (keys: {})", self.keys.join(", "));
                }
                s
            }
        };
        format!("apple motion: {album}, {said}")
    }
}

/// The other way to an album, tried beside the search and the page: the catalogue ([super::catalog]).
pub trait Way {
    /// The album's id.
    fn album(&self, artist: &str, album: &str, store: &str) -> Look<String>;
    /// Its square moving cover's playlist.
    fn square(&self, id: &str, store: &str) -> Look<String>;
}

// ---- the album

/// The first of a song's artists as Spotify lists them ("A, B, C").
fn first_artist(s: &str) -> &str {
    trim(s.split(", ").next().unwrap_or(s))
}

/// Apple's album artist ("A & B" for two) and a song's or an album's own ("A, B, C"): the same whole, or the same first.
pub fn same_artist(apple: &str, mine: &str) -> bool {
    let (a, m) = (norm(apple), norm(mine));
    if a.is_empty() || m.is_empty() {
        return false;
    }
    if a == m {
        return true;
    }
    let end = [apple.find(" & "), apple.find(", ")].into_iter().flatten().min();
    let first = norm(first_artist(mine));
    !first.is_empty() && first == norm(&apple[..end.unwrap_or(apple.len())])
}

/// Letters and digits of any script, one space between.
pub fn words(s: &str) -> String {
    let spaced: String = nfkc(s)
        .chars()
        .map(|c| if is_letter_or_digit_unit(c) { c } else { ' ' })
        .collect();
    spaced
        .split(' ')
        .filter(|w| !w.is_empty())
        .collect::<Vec<_>>()
        .join(" ")
}

/// The searches for an album, in turn: the artist and the name, the name alone, the artist and the name without its
/// edition. A song's line has all its artists; the album's own is the first.
pub fn search_terms(artist: &str, album: &str) -> Vec<String> {
    let a = words(first_artist(artist));
    let whole = words(album);
    let bare = album.split(" - ").next().unwrap_or(album);
    let bare = words(bare.split(" – ").next().unwrap_or(bare));
    let terms = [format!("{a} {whole}"), whole, format!("{a} {bare}")];
    once(terms.iter().map(|t| trim(t).to_string()).filter(|t| !t.is_empty()))
}

fn pick_album(results: &[Value], artist: &str, name: &str) -> Option<String> {
    let r = results
        .iter()
        .filter(|r| r.is_object())
        .find(|r| same_artist(&r.text("artistName"), artist) && norm(&r.text("collectionName")) == name)?;
    Some(r.long("collectionId", 0))
        .filter(|id| *id > 0)
        .map(|id| id.to_string())
}

/// The album's id in one country's store.
pub fn album(net: &dyn Http, artist: &str, album: &str, country: &str) -> Look<String> {
    let (cc, name) = (store(country), norm(album));
    if norm(artist).is_empty() || name.is_empty() {
        return Look::not("no artist or album name", false);
    }
    let mut seen = 0;
    for term in search_terms(artist, album) {
        let (o, code) = search(
            net,
            &format!(
                "https://itunes.apple.com/search?term={}&entity=album&limit=25&country={cc}",
                web::encode(&term)
            ),
        );
        let Some(results) = o.as_ref().and_then(|o| o.array("results")) else {
            let why = code.map_or("search no answer".into(), |c| format!("search HTTP {c}"));
            return Look::not(why, true);
        };
        seen += results.len();
        if let Some(id) = pick_album(results, artist, &name) {
            return Look::Found(id);
        }
    }
    Look::not(
        format!("no album with the same artist and name ({seen} results)"),
        false,
    )
}

/// The stores an album is looked for in, in turn: the account's own, then the US and the Japanese one. An album's id is
/// the same in every store; which albums a store has, and under which spelling, is not.
pub fn stores(country: &str) -> Vec<String> {
    once([store(country), "us".into(), "jp".into()])
}

/// Why nothing was found: what every place asked said, and whether one of them is worth asking again.
#[derive(Default)]
struct Whys(Vec<String>, bool);

impl Whys {
    fn add<T>(&mut self, place: &str, look: Look<T>) -> Option<T> {
        match look {
            Look::Found(t) => Some(t),
            Look::Not { why, retry } => {
                self.0.push(format!("{place} {why}"));
                self.1 |= retry;
                None
            }
        }
    }

    fn not<T>(self) -> Look<T> {
        Look::not(self.0.join("; "), self.1)
    }
}

/// [album] in each of the [stores] until one has it, then the other way in the first two.
pub fn album_anywhere(net: &dyn Http, artist: &str, name: &str, country: &str, way: Option<&dyn Way>) -> Look<String> {
    let mut whys = Whys::default();
    for c in stores(country) {
        if let Some(id) = whys.add(&format!("{c}:"), album(net, artist, name, &c)) {
            return Look::Found(id);
        }
    }
    for c in stores(country).iter().take(2) {
        if let Some(id) = way.and_then(|w| whys.add(c, w.album(artist, name, c))) {
            return Look::Found(id);
        }
    }
    whys.not()
}

// ---- its page

/// A public album page's text: one redirect within the page hosts is followed.
pub(super) fn page_html(net: &dyn Http, url: &str) -> Look<String> {
    let mut got = page(net, url);
    if let Some(g) = got.as_ref().filter(|g| g.moved()) {
        let Some(next) = moved_page(url, g) else {
            return Look::not("redirect not followed", false);
        };
        got = page(net, &next);
    }
    let Some(g) = got else {
        return Look::not("page: no answer", true);
    };
    if g.too_big {
        return Look::not("page too big", false);
    }
    match g.text() {
        Some(html) => Look::Found(html),
        None => Look::not(format!("page HTTP {}", g.code), g.code >= 500 || g.code == 429),
    }
}

/// Every key whose name has "motion" (or is "editorialVideo"), to see what Apple calls things, and the playlists there.
fn walk(v: &Value, path: &str, keys: &mut Vec<String>, out: &mut Vec<Motion>, depth: u32) {
    if depth > DEPTH {
        return;
    }
    for (k, x) in v.entries() {
        let moves = contains_ignoring_case(k, "motion");
        if moves || k == "editorialVideo" {
            add_new(keys, k.clone());
        }
        if let Value::Text(url) = x
            && url.contains(".m3u8")
            && video_allowed(url)
        {
            out.push(Motion {
                key: if k == "video" { path } else { k }.into(),
                url: url.clone(),
            });
        }
        walk(x, if moves { k } else { path }, keys, out, depth + 1);
    }
    for x in v.items() {
        walk(x, path, keys, out, depth + 1);
    }
}

/// An album page's moving covers, and the keys that name them.
pub fn on_page(html: &str) -> (Vec<Motion>, Vec<String>) {
    static M3U8: LazyLock<Regex> = LazyLock::new(|| re(r#"https://[^"'\s\\]+\.m3u8[^"'\s\\]*"#));
    let (mut keys, mut out) = (Vec::new(), Vec::new());
    if let Some(root) = server_data(html) {
        walk(&root, "", &mut keys, &mut out, 0);
    }
    if out.is_empty() {
        // (no server data, or none under a motion key: any playlist of Apple's anywhere in the page)
        let any = M3U8.find_iter(html).map(|m| m.as_str().to_string());
        out = once(any.filter(|u| video_allowed(u)))
            .into_iter()
            .take(4)
            .map(|url| Motion {
                key: "page".into(),
                url,
            })
            .collect();
    }
    let mut each: Vec<Motion> = Vec::new();
    for m in out {
        if !each.iter().any(|e| e.url == m.url) {
            each.push(m);
        }
    }
    (each, keys)
}

/// The square one; a tall one alone is not used.
pub fn square(motions: &[Motion]) -> Option<&Motion> {
    motions.iter().find(|m| contains_ignoring_case(&m.key, "square"))
}

fn album_page(id: &str, country: &str) -> String {
    format!("https://music.apple.com/{}/album/{id}", store(country))
}

/// The album's square moving cover, from its public page.
pub fn page_square(net: &dyn Http, id: &str, country: &str) -> Look<String> {
    let html = match page_html(net, &album_page(id, country)) {
        Look::Found(html) => html,
        Look::Not { why, retry } => return Look::Not { why, retry },
    };
    let (motions, _) = on_page(&html);
    match square(&motions) {
        Some(m) => Look::Found(m.url.clone()),
        None if motions.is_empty() => Look::not(NONE_ON_PAGE, false),
        None => Look::not(NO_SQUARE_ON_PAGE, false),
    }
}

/// The album's square moving cover from the first of the [stores] that has the album: the other way, then its page. A
/// store whose page shows the album without a moving cover ends the look (the cover is the album's, not the store's).
pub fn square_anywhere(net: &dyn Http, id: &str, country: &str, way: Option<&dyn Way>) -> Look<String> {
    let mut whys = Whys::default();
    for c in stores(country) {
        if let Some(url) = way.and_then(|w| whys.add(&c, w.square(id, &c))) {
            return Look::Found(url);
        }
        let page = page_square(net, id, &c);
        let none = matches!(&page, Look::Not { why, .. } if why == NONE_ON_PAGE || why == NO_SQUARE_ON_PAGE);
        if let Some(url) = whys.add(&format!("{c} page:"), page) {
            return Look::Found(url);
        }
        if none {
            break;
        }
    }
    whys.not()
}

// ---- its playlist

fn playlist(net: &dyn Http, url: &str) -> Option<Vec<String>> {
    if !video_allowed(url) {
        return None;
    }
    let text = get(net, url, MAX_LIST, &[".apple.com"])?.text()?;
    let lines = text.split(['\n', '\r']).map(trim).filter(|l| !l.is_empty());
    Some(lines.map(String::from).collect())
}

/// A playlist line's `NAME=value` or `NAME="value"`.
fn attribute<'a>(line: &'a str, name: &str) -> &'a str {
    let Some(i) = line.find(&format!("{name}=")) else {
        return "";
    };
    let v = &line[i + name.len() + 1..];
    let end = match v.strip_prefix('"').and_then(|q| q.find('"')) {
        Some(quote) => quote + 2,
        None => v.find(',').unwrap_or(v.len()),
    };
    v[..end].trim_matches('"')
}

struct Variant {
    resolution: String,
    codecs: String,
    url: String,
}

impl Variant {
    fn width(&self) -> i32 {
        int(self.resolution.split('x').next().unwrap_or(""))
    }

    fn line(&self) -> String {
        format!("{} {}", self.resolution, self.codecs)
    }
}

fn int(s: &str) -> i32 {
    number::long(s).and_then(|n| n.try_into().ok()).unwrap_or(0)
}

/// A master playlist's variants. None: one of them has no address.
fn variants(lines: &[String], master: &str) -> Option<Vec<Variant>> {
    let mut out = Vec::new();
    for (i, l) in lines
        .iter()
        .enumerate()
        .filter(|(_, l)| l.starts_with("#EXT-X-STREAM-INF"))
    {
        let Some(to) = lines.get(i + 1).filter(|n| !n.starts_with('#')) else {
            continue;
        };
        out.push(Variant {
            resolution: attribute(l, "RESOLUTION").into(),
            codecs: attribute(l, "CODECS").into(),
            url: web::resolve(master, to)?,
        });
    }
    Some(out)
}

/// The variant a cover plays: H.264, at most [MAX_W] wide, the widest such; else the first.
fn pick(all: &[Variant]) -> Option<&Variant> {
    let mut best: Option<&Variant> = None;
    for v in all {
        if v.codecs.starts_with("avc1")
            && (1..=MAX_W).contains(&v.width())
            && best.is_none_or(|b| v.width() > b.width())
        {
            best = Some(v);
        }
    }
    best.or(all.first())
}

/// The variants and the one a cover would play, looked into: one file in byte ranges or pieces, its length, and the
/// bytes when the ranges say. With a note when a playlist could not be read.
pub fn shape(net: &dyn Http, master: &str) -> (Option<Shape>, &'static str) {
    let Some((lines, all)) = playlist(net, master).and_then(|l| variants(&l, master).map(|v| (l, v))) else {
        return (None, "master playlist not read");
    };
    let media = pick(&all).map_or(master, |v| &v.url);
    let picked = all.iter().find(|v| v.url == media);
    let mut shape = Shape {
        variants: all.iter().map(Variant::line).collect(),
        picked: picked.map_or(String::new(), |v| {
            format!("{} {}", v.resolution, v.codecs.split('.').next().unwrap_or(""))
        }),
        pieces: 0,
        one_file: false,
        bytes: 0,
        seconds: 0.0,
        ext: String::new(),
    };
    let lines = match media == master {
        true => lines,
        false => match playlist(net, media) {
            Some(l) => l,
            None => return (Some(shape), "variant not read"),
        },
    };
    let mut files: Vec<String> = Vec::new();
    let mut ranges = 0;
    for l in &lines {
        if let Some(x) = l.strip_prefix("#EXTINF:") {
            shape.seconds += x.split(',').next().and_then(number::double).unwrap_or(0.0);
            shape.pieces += 1;
        } else if let Some(x) = l.strip_prefix("#EXT-X-BYTERANGE:") {
            ranges += 1;
            let n = x.split('@').next().and_then(number::long).unwrap_or(0);
            shape.bytes = shape.bytes.wrapping_add(n);
        } else if l.starts_with("#EXT-X-MAP:") {
            let uri = attribute(l, "URI");
            if !uri.is_empty() {
                add_new(&mut files, uri.into());
            }
        } else if !l.starts_with('#') {
            add_new(&mut files, before_query(l).into());
        }
    }
    let ext = files.first().and_then(|f| f.rsplit_once('.')).map_or("", |(_, e)| e);
    shape.ext = take(ext, 5).into();
    shape.one_file = files.len() == 1 && ranges > 0;
    (Some(shape), "")
}

fn before_query(s: &str) -> &str {
    s.split('?').next().unwrap_or(s)
}

/// The moving cover's file and its picture's size.
#[derive(Clone, Debug, PartialEq)]
pub struct OneFile {
    pub url: String,
    pub w: i32,
    pub h: i32,
}

/// The one file the cover's variant plays from, when its playlist is byte ranges of one file on Apple's video hosts;
/// else why not (pieces are not taken).
pub fn one_file(net: &dyn Http, master: &str) -> Result<OneFile, String> {
    let lines = playlist(net, master).ok_or("master playlist not read")?;
    let all = variants(&lines, master).ok_or("variant not read")?;
    let v = pick(&all);
    if v.is_some_and(|v| !v.codecs.starts_with("avc1")) {
        return Err("no H.264 variant".into());
    }
    let media = v.map_or(master, |v| &v.url);
    let lines = match media == master {
        true => lines,
        false => playlist(net, media).ok_or("variant not read")?,
    };
    let mut files: Vec<&str> = Vec::new();
    let mut ranges = false;
    for l in &lines {
        if l.starts_with("#EXT-X-BYTERANGE:") {
            ranges = true;
        } else if l.starts_with("#EXT-X-MAP:") {
            let uri = attribute(l, "URI");
            if !uri.is_empty() {
                add_new(&mut files, before_query(uri));
            }
        } else if !l.starts_with('#') {
            add_new(&mut files, before_query(l));
        }
    }
    if files.is_empty() {
        return Err("empty playlist".into());
    }
    if files.len() != 1 || !ranges {
        return Err(format!("{} pieces", files.len()));
    }
    let url = web::resolve(media, files[0]).ok_or("bad address")?;
    if !video_allowed(&url) {
        return Err(format!("host {}", web::https_host(&url).unwrap_or("?".into())));
    }
    Ok(OneFile {
        url,
        w: v.map_or(0, Variant::width),
        h: v.and_then(|v| v.resolution.split_once('x')).map_or(0, |(_, h)| int(h)),
    })
}

// ---- the self test's look

/// One song's album, its page, the moving covers there, the first one's playlist.
pub fn look(net: &dyn Http, artist: &str, name: &str, country: &str) -> Outcome {
    let end = |album: &str, stage: &str, note: &str| Outcome {
        album: album.into(),
        stage: stage.into(),
        note: note.into(),
        keys: Vec::new(),
        motions: Vec::new(),
        shape: None,
    };
    let id = match album(net, artist, name, country) {
        Look::Found(id) => id,
        Look::Not { why, .. } => return end("", "album", &why),
    };
    let html = match page_html(net, &album_page(&id, country)) {
        Look::Found(html) => html,
        Look::Not { why, .. } => {
            let note = match &*why {
                "page: no answer" => "no answer".into(),
                "page too big" => format!("over {} MB", MAX_HTML >> 20),
                w => w.strip_prefix("page ").unwrap_or(w).to_string(),
            };
            return end(&id, "page", &note);
        }
    };
    let (motions, keys) = on_page(&html);
    let Some(first) = square(&motions).or(motions.first()) else {
        return Outcome {
            keys,
            ..end(&id, "none", "no video address on the album page")
        };
    };
    let (shape, note) = shape(net, &first.url);
    Outcome {
        shape,
        keys,
        motions,
        ..end(&id, "found", note)
    }
}

/// The first object of [v] that has [key].
pub(super) fn with_key<'a>(v: &'a Value, key: &str) -> Option<&'a Value> {
    first_in(v, &|o| o.has(key).then_some(o))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_number_with_one_decimal_as_java_writes_it() {
        assert_eq!(
            [0.0, 0.15, 0.25, 22.72, 9.96, 7.0].map(one_decimal),
            ["0.0", "0.2", "0.3", "22.7", "10.0", "7.0"]
        );
    }

    #[test]
    fn a_playlist_lines_values() {
        let l = r#"#EXT-X-STREAM-INF:BANDWIDTH=1,CODECS="avc1.64,mp4a",RESOLUTION=1080x1080"#;
        assert_eq!(attribute(l, "CODECS"), "avc1.64,mp4a");
        assert_eq!(attribute(l, "RESOLUTION"), "1080x1080");
        assert_eq!(attribute(l, "URI"), "");
        assert_eq!(attribute(r#"URI="a"#, "URI"), "a");
    }
}
