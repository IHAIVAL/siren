//! YouTube Music's Home and Explore as shelves (user 12-12 "유튜브 뮤직 메인 소스"): the home feed (quick picks, mixes,
//! recommended albums and playlists, its mood chips), the explore page (new releases, music videos, its buttons), the moods
//! & genres buttons and the charts. Signed out the pages are YouTube Music's public ones; signed in they are the account's.

use super::catalog::{Answer, Catalog, Error, needs_account};
use super::parse::{self, at, find, text, text_at};
use super::{Item, Kind, add_new};
use siren_text::json::{self, Object, Value};
use siren_text::trim;

/// A link to another page: a home chip (a mood filter of home), a mood or genre button, a shelf's "more".
#[derive(Clone, Debug, PartialEq)]
pub struct Link {
    pub title: String,
    pub browse_id: String,
    pub params: String,
    /// A mood or genre button's stripe colour (ARGB), 0 when it has none.
    pub color: i64,
}

/// One shelf. [rows]: songs listed as rows (quick picks, a chart's songs) and not as covers. [more]: its "more" page.
#[derive(Clone, Debug, PartialEq)]
pub struct Shelf {
    pub title: String,
    pub items: Vec<Item>,
    pub rows: bool,
    pub more: Option<Link>,
}

/// A group of buttons under its title (explore's buttons, moods & genres).
#[derive(Clone, Debug, PartialEq)]
pub struct Group {
    pub title: String,
    pub links: Vec<Link>,
}

/// A page of shelves: the shelves, home's mood chips, button groups and the next page.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Feed {
    pub shelves: Vec<Shelf>,
    pub chips: Vec<Link>,
    pub groups: Vec<Group>,
    pub continuation: String,
    /// How many shelves the answer had, read or not: none in a feed without any says that YouTube Music sent no music,
    /// some that they could not be read.
    pub came: u32,
}

impl Feed {
    /// Nothing in it to show.
    fn nothing(&self) -> bool {
        self.shelves.is_empty() && self.chips.is_empty() && self.groups.is_empty()
    }

    /// This page with [next] after it. Shelves of one title are one.
    pub fn plus(mut self, next: Feed) -> Feed {
        for s in next.shelves {
            match self.shelves.iter_mut().find(|x| x.title == s.title) {
                Some(x) => {
                    let mut items = Vec::new();
                    let both = std::mem::take(&mut x.items).into_iter().chain(s.items);
                    both.for_each(|i| add_new(&mut items, i));
                    x.items = items;
                }
                None => self.shelves.push(s),
            }
        }
        if self.chips.is_empty() {
            self.chips = next.chips;
        }
        self.groups.extend(next.groups);
        self.continuation = next.continuation;
        self.came = self.came.saturating_add(next.came);
        self
    }

    /// [more]'s shelves after its own, but those whose title it has.
    fn fill(&mut self, more: Feed) {
        self.came = self.came.saturating_add(more.came);
        let new = |s: &Shelf| self.shelves.iter().all(|x| x.title != s.title);
        let new: Vec<Shelf> = more.shelves.into_iter().filter(new).collect();
        self.shelves.extend(new);
    }
}

// ---- an answer read

/// Podcast pages and chips (the YouTube Music mode is music; podcasts are their own app section).
const PODCAST_PAGES: &[&str] = &[
    "FEmusic_non_music_audio",
    "FEmusic_top_non_music_audio_episodes",
    "FEmusic_podcasts",
];
const PODCAST_WORDS: &[&str] = &["팟캐스트", "podcast", "ポッドキャスト"];

fn is_podcast(l: &Link) -> bool {
    let title = l.title.to_lowercase();
    PODCAST_PAGES.contains(&&*l.browse_id) || PODCAST_WORDS.iter().any(|w| title.contains(w))
}

/// Shelves that are known to hold no music: the "pick artists you like" card, a page's description.
const NO_MUSIC: &[&str] = &["musicTastebuilderShelfRenderer", "musicDescriptionShelfRenderer"];

/// The shelves in [v], those of a kind not known here too.
fn shelves_in(v: &Value) -> u32 {
    let named = |(k, v): &(_, Value)| {
        let k: &str = AsRef::<str>::as_ref(k);
        if NO_MUSIC.contains(&k) {
            0
        } else if k == "gridRenderer" || k.ends_with("Renderer") && k.contains("Shelf") {
            1
        } else {
            shelves_in(v)
        }
    };
    let own: u32 = v.entries().iter().map(named).sum();
    own + v.items().iter().map(shelves_in).sum::<u32>()
}

pub fn read(res: &Value) -> Feed {
    let mut f = Feed {
        came: shelves_in(res),
        ..Feed::default()
    };
    let list = find(res, "sectionListRenderer").or_else(|| find(res, "sectionListContinuation"));
    let Some(list) = list else { return f };
    f.continuation = parse::nth(list.array("continuations"), 0)
        .map(|c| text_at(c, &["nextContinuationData"], "continuation"))
        .unwrap_or_default();
    for c in list.array("contents").unwrap_or_default() {
        let Some((kind, v)) = c.entries().first().filter(|(_, v)| v.is_object()) else {
            continue;
        };
        // (what is not here is not music: podcasts, the "pick artists you like" card, a description)
        match &**kind {
            "musicCarouselShelfRenderer" | "musicImmersiveCarouselShelfRenderer" => {
                f.shelves.extend(shelf(v, "contents", false));
            }
            "musicShelfRenderer" => f.shelves.extend(shelf(v, "contents", true)),
            "gridRenderer" => {
                let links = buttons(v.array("items"));
                if links.is_empty() {
                    f.shelves.extend(shelf(v, "items", false));
                } else {
                    let title = header_title(v);
                    f.groups.push(Group { title, links });
                }
            }
            "continuationItemRenderer" if f.continuation.is_empty() => {
                f.continuation = text_at(v, &["continuationEndpoint", "continuationCommand"], "token");
            }
            _ => {}
        }
    }
    f.chips = chips(list.child("header"));
    f
}

/// One shelf, or None when nothing in it is music.
fn shelf(v: &Value, items: &str, always_rows: bool) -> Option<Shelf> {
    let list = v.get(items).filter(|_| v.array(items).is_some());
    let found = parse::items(list, 40);
    if found.is_empty() {
        return None;
    }
    let listed = |i: &Value| i.has("musicResponsiveListItemRenderer");
    let columns = v.text("numItemsPerColumn");
    let rows = always_rows || list.is_some_and(|l| l.items().iter().any(listed)) || !["", "1"].contains(&&*columns);
    let songs = found.iter().filter(|i| i.playable()).count();
    let title = Some(header_title(v)).filter(|t| !t.is_empty());
    Some(Shelf {
        title: title.unwrap_or_else(|| "YouTube Music".into()),
        rows: rows && songs * 2 >= found.len(),
        items: found,
        more: more_of(v),
    })
}

/// What is in a shelf's header, whatever kind it is.
fn header(v: &Value) -> Option<&Value> {
    let (_, h) = v.child("header")?.entries().first()?;
    Some(h).filter(|h| h.is_object())
}

/// A shelf's own title (the account name over it and "더보기" dropped); the strapline when it has none.
fn header_title(v: &Value) -> String {
    let own = parse::shelf_title(v);
    if !own.is_empty() {
        return own;
    }
    let h = header(v);
    let named = ["title", "strapline"].map(|k| text(h.and_then(|h| h.child(k))));
    let t = named.into_iter().find(|t| !t.is_empty()).unwrap_or_default();
    trim(&t).to_string()
}

fn link(title: Option<&Value>, browse: &Value, color: i64) -> Link {
    Link {
        title: text(title),
        browse_id: browse.text("browseId"),
        params: browse.text("params"),
        color,
    }
}

/// A shelf's "more" button (carousels) or its bottom link (list shelves), when it opens a page.
fn more_of(v: &Value) -> Option<Link> {
    let button = header(v).and_then(|h| at(h, &["moreContentButton", "buttonRenderer"]));
    let browse = button
        .and_then(|b| at(b, &["navigationEndpoint", "browseEndpoint"]))
        .or_else(|| at(v, &["bottomEndpoint", "browseEndpoint"]))?;
    let l = link(button.and_then(|b| b.child("text")), browse, 0);
    (!l.browse_id.is_empty() && !needs_account(&l.browse_id)).then_some(l)
}

fn opens_music(l: &Link) -> bool {
    !l.title.is_empty() && !l.browse_id.is_empty() && !is_podcast(l)
}

/// Home's chips (mood filters of home: browse FEmusic_home with the chip's params); podcasts left out.
pub fn chips(header: Option<&Value>) -> Vec<Link> {
    let chips = header.and_then(|h| h.child("chipCloudRenderer")?.array("chips"));
    let chip = |c: &Value| {
        let c = c.child("chipCloudChipRenderer")?;
        let browse = at(c, &["navigationEndpoint", "browseEndpoint"])?;
        Some(link(c.child("text"), browse, 0)).filter(opens_music)
    };
    chips.unwrap_or_default().iter().filter_map(chip).collect()
}

/// A grid's buttons (explore's new releases / charts / moods, a moods & genres group), podcasts left out.
fn buttons(items: Option<&[Value]>) -> Vec<Link> {
    let button = |b: &Value| {
        let b = b.child("musicNavigationButtonRenderer")?;
        let browse = at(b, &["clickCommand", "browseEndpoint"])?;
        let color = b.child("solid").map_or(0, |s| s.long("leftStripeColor", 0));
        Some(link(b.child("buttonText"), browse, color)).filter(opens_music)
    };
    items.unwrap_or_default().iter().filter_map(button).collect()
}

// ---- kept answers (a feed drawn at once on the next visit, then asked again)

pub(super) fn list<T>(l: &[T], each: impl Fn(&T) -> Value) -> Value {
    Value::Array(l.iter().map(each).collect())
}

/// The list [name] of [o], without what is not one of its kind.
pub(super) fn listed<T>(o: &Value, name: &str, each: impl Fn(&Value) -> Option<T>) -> Vec<T> {
    let l = o.array(name).unwrap_or_default();
    l.iter().filter(|v| v.is_object()).filter_map(each).collect()
}

pub(super) fn item(i: &Item) -> Value {
    Object::new()
        .put("k", i.kind.name())
        .put("id", &*i.id)
        .put("t", &*i.title)
        .put("s", &*i.subtitle)
        .put("a", &*i.artist)
        .put("al", &*i.album)
        .put("ai", &*i.album_id)
        .put("ar", &*i.artist_id)
        .put("th", &*i.thumb)
        .put("d", i.duration_ms)
        .into()
}

pub(super) fn saved_item(o: &Value) -> Option<Item> {
    Some(Item {
        kind: Kind::named(&o.text("k"))?,
        id: o.text("id"),
        title: o.text("t"),
        subtitle: o.text("s"),
        artist: o.text("a"),
        album: o.text("al"),
        album_id: o.text("ai"),
        artist_id: o.text("ar"),
        thumb: o.text("th"),
        duration_ms: o.long("d", 0),
        video_type: String::new(),
    })
}

pub fn write(f: &Feed) -> String {
    fn link(l: &Link) -> Value {
        let o = Object::new().put("t", &*l.title).put("b", &*l.browse_id);
        o.put("p", &*l.params).put("c", l.color).into()
    }
    let shelf = |s: &Shelf| {
        let o = Object::new().put("t", &*s.title).put("r", s.rows);
        let more = s.more.as_ref().map_or(Value::Null, link);
        o.put("m", more).put("i", list(&s.items, item)).into()
    };
    let group = |g: &Group| Object::new().put("t", &*g.title).put("l", list(&g.links, link)).into();
    let o = Object::new()
        .put("shelves", list(&f.shelves, shelf))
        .put("chips", list(&f.chips, link))
        .put("groups", list(&f.groups, group))
        .put("c", &*f.continuation)
        .put("n", i64::from(f.came));
    Value::from(o).written()
}

/// What [`write`] wrote; None when it is not JSON.
pub fn saved(s: &str) -> Option<Feed> {
    fn link(o: &Value) -> Link {
        Link {
            title: o.text("t"),
            browse_id: o.text("b"),
            params: o.text("p"),
            color: o.long("c", 0),
        }
    }
    let o = json::object(s).ok()?;
    Some(Feed {
        shelves: listed(&o, "shelves", |s| {
            Some(Shelf {
                title: s.text("t"),
                items: listed(s, "i", saved_item),
                rows: s.bool("r", false),
                more: s.child("m").map(link),
            })
        }),
        chips: listed(&o, "chips", |l| Some(link(l))),
        groups: listed(&o, "groups", |g| {
            Some(Group {
                title: g.text("t"),
                links: listed(g, "l", |l| Some(link(l))),
            })
        }),
        continuation: o.text("c"),
        came: u32::try_from(o.long("n", 0)).unwrap_or(0),
    })
}

// ---- the pages Home and Explore read

const HOME: &str = "FEmusic_home";
const EXPLORE: &str = "FEmusic_explore";
const MOODS: &str = "FEmusic_moods_and_genres";
const CHARTS: &str = "FEmusic_charts";
const NEW_RELEASES: &str = "FEmusic_new_releases";

/// Fewer music shelves than this on home: it is filled from new releases and the charts (a new or signed-out visitor).
const THIN: usize = 3;

/// The feeds, asked with [catalog]; [country]: the charts' country menu.
pub struct Feeds<'a> {
    pub catalog: &'a Catalog,
    pub country: &'a str,
}

impl Feeds<'_> {
    /// One browse page ([params]: a chip's or a mood's filter).
    fn browse(&self, id: &str, params: &str) -> Answer<Feed> {
        let country = if id == CHARTS { self.country } else { "" };
        let menu = Object::new().put("selectedValues", Value::Array(vec![country.into()]));
        let body = Object::new()
            .put("browseId", id)
            .put_if(!params.is_empty(), "params", params)
            .put_if(!country.is_empty(), "formData", menu);
        Ok(read(&self.catalog.call("browse", body, "")?))
    }

    /// The page after [token] (home scrolled to its end).
    pub fn more(&self, token: &str) -> Answer<Feed> {
        Ok(read(&self.catalog.more("browse", token)?))
    }

    /// [f] with its next page read too when it is short, and why that page did not come.
    fn longer(&self, f: Feed) -> (Feed, Option<Error>) {
        if f.shelves.len() >= 4 || f.continuation.is_empty() {
            return (f, None);
        }
        match self.more(&f.continuation) {
            Ok(next) => (f.plus(next), None),
            Err(e) => (f, Some(e)),
        }
    }

    /// Home's first page ([chip]: the params of one of its mood chips). A thin home (signed out, nothing heard yet: YouTube
    /// Music then offers podcasts and a "pick artists" card) gets the new releases' and the charts' shelves after its own,
    /// so the page is music. With no shelf at all while one of those did not come, home is not empty but failed (12-24).
    pub fn home(&self, chip: Option<&str>) -> Answer<Feed> {
        let (mut f, mut failed) = self.longer(self.browse(HOME, chip.unwrap_or_default())?);
        if chip.is_none() && f.shelves.len() < THIN {
            for id in [NEW_RELEASES, CHARTS] {
                match self.browse(id, "") {
                    Ok(x) => f.fill(x),
                    Err(e) => failed = failed.or(Some(e)),
                }
            }
        }
        match failed {
            Some(e) if f.shelves.is_empty() => Err(e),
            _ => Ok(f),
        }
    }

    /// Explore: the moods & genres buttons (their own page; when YouTube Music does not answer it, home's mood chips stand
    /// in), explore's shelves (new releases, music videos…) and the charts' shelves in this country. Explore's own buttons
    /// (new releases, charts) open pages shown here already: they are not repeated. With nothing at all while one of them did
    /// not come, explore has failed, as [`Feeds::home`] has.
    pub fn explore(&self) -> Answer<Feed> {
        let own = self.browse(EXPLORE, "")?;
        let mut f = Feed {
            shelves: own.shelves,
            came: own.came,
            ..Feed::default()
        };
        let mut failed = None;
        let mut beside = |id: &str| {
            let page = self.browse(id, "");
            page.unwrap_or_else(|e| {
                failed.get_or_insert(e);
                Feed::default()
            })
        };
        let moods = beside(MOODS);
        f.groups = moods.groups;
        f.came += moods.came;
        if f.groups.is_empty() {
            let home = beside(HOME);
            f.chips = home.chips;
            f.came += home.came;
        }
        f.fill(beside(CHARTS));
        match failed {
            Some(e) if f.nothing() => Err(e),
            _ => Ok(f),
        }
    }

    /// A mood, genre or chip's page, or a shelf's "more" page; failed when it has nothing and its next page did not come.
    pub fn page(&self, browse_id: &str, params: &str) -> Answer<Feed> {
        match self.longer(self.browse(browse_id, params)?) {
            (f, Some(e)) if f.nothing() => Err(e),
            (f, _) => Ok(f),
        }
    }
}
