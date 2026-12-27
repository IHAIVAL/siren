//! What YouTube Music tells of a song (docs/UNIFIED_GAPS_PLAN.md §2): who made it, what is like it, which playlists have
//! it. A song's `next` answer says where: its "related" tab ("MPTR…") and the credits in its menu ("MPTC…"). What it tells
//! of an album or an artist is in their own pages ([`super::parse::detail`]).

use super::catalog::{Answer, Catalog};
use super::feed::{item, list, listed, saved_item};
use super::parse::{self, at, collect, normalize_artist_id, page_type, text};
use super::{Detail, Item, Kind, Shelf, add_new, is_video_id, radio};
use siren_text::json::{self, Object, Value};
use siren_text::trim;

/// Someone with a page of their own.
#[derive(Clone, Debug, PartialEq)]
pub struct Named {
    pub name: String,
    pub id: String,
}

/// A song as its `next` answer has it, and where more of it is told. A page that is not there is empty.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Leads {
    pub song: Option<Item>,
    /// Its artists that have a page, in the byline's order.
    pub artists: Vec<Named>,
    pub related: String,
    pub credits: String,
}

/// One line of a song's credits, in YouTube Music's words: what they did, and who.
#[derive(Clone, Debug, PartialEq)]
pub struct Credit {
    pub role: String,
    pub names: String,
}

/// The "related" tab.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Related {
    pub songs: Vec<Item>,
    pub playlists: Vec<Item>,
    pub artists: Vec<Item>,
}

/// The song [video_id] in its `next` answer.
pub fn leads(next: &Value, video_id: &str) -> Leads {
    let page = |end: &Value, prefix: &str| Some(end.text("browseId")).filter(|id| id.starts_with(prefix));
    let tabs = collect(next, "tabRenderer");
    let tabs = tabs.iter().filter_map(|t| at(t, &["endpoint", "browseEndpoint"]));
    let related = tabs.into_iter().find_map(|be| page(be, "MPTR"));
    let row = collect(next, "playlistPanelVideoRenderer")
        .into_iter()
        .find(|r| r.text("videoId") == video_id);
    let Some(row) = row else {
        return Leads {
            related: related.unwrap_or_default(),
            ..Leads::default()
        };
    };
    let menu = collect(row, "menuNavigationItemRenderer");
    let menu = menu
        .iter()
        .filter_map(|m| at(m, &["navigationEndpoint", "browseEndpoint"]));
    Leads {
        song: radio::item(row),
        artists: artists(row.child("longBylineText")),
        related: related.unwrap_or_default(),
        credits: menu.into_iter().find_map(|be| page(be, "MPTC")).unwrap_or_default(),
    }
}

/// The artists a byline leads to.
fn artists(byline: Option<&Value>) -> Vec<Named> {
    let runs = byline.and_then(|b| b.array("runs")).unwrap_or_default();
    let mut out: Vec<Named> = Vec::new();
    for r in runs {
        let Some(be) = at(r, &["navigationEndpoint", "browseEndpoint"]) else {
            continue;
        };
        let (id, name) = (normalize_artist_id(&be.text("browseId")), r.text("text"));
        let artist = page_type(be) == "MUSIC_PAGE_TYPE_ARTIST" || id.starts_with("UC");
        if artist && out.iter().all(|a| a.id != id) {
            let name = trim(&name).to_string();
            out.push(Named { name, id });
        }
    }
    out
}

/// The credits page's lines, in its order.
pub fn credits(page: &Value) -> Vec<Credit> {
    let line = |s: &&Value| {
        let (role, names) = (text(s.child("title")), text(s.child("subtitle")));
        (!role.is_empty() && !names.is_empty()).then_some(Credit { role, names })
    };
    let all = collect(page, "dismissableDialogContentSectionRenderer");
    all.iter().filter_map(line).collect()
}

/// The related tab's shelves by what is in them: their titles are the account's language's. A video is not a song like it.
pub fn related(page: &Value) -> Related {
    let mut r = Related::default();
    for i in parse::items(Some(page), 120) {
        let to = match i.kind {
            Kind::Song if i.video_type.is_empty() || i.video_type.ends_with("_ATV") => &mut r.songs,
            Kind::Playlist => &mut r.playlists,
            Kind::Artist => &mut r.artists,
            _ => continue,
        };
        add_new(to, i);
    }
    r
}

/// All that is told of a song: its own pages, its album's and its first artist's.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Facts {
    pub song: Option<Item>,
    pub artists: Vec<Named>,
    pub credits: Vec<Credit>,
    pub related: Related,
    pub album: Option<Detail>,
    pub artist: Option<Detail>,
    /// Every page it has answered.
    pub whole: bool,
}

impl Catalog {
    /// Where more is told of a song.
    fn leads(&self, video_id: &str) -> Answer<Leads> {
        let body = Object::new()
            .put("videoId", video_id)
            .put("playlistId", radio::radio_of(video_id))
            .put("isAudioOnly", true)
            .put("enablePersistentPlaylistPanel", true)
            .put("tunerSettingValue", "AUTOMIX_SETTING_NORMAL");
        Ok(leads(&self.call("next", body, "")?, video_id))
    }

    /// The song's own answer, then the pages it leads to, together: five requests at the most. A page that did not answer
    /// is empty; only without the song's own is there nothing.
    pub fn facts(&self, video_id: &str) -> Answer<Facts> {
        if !is_video_id(video_id) {
            return Ok(Facts::default());
        }
        let l = self.leads(video_id)?;
        let song = l.song.as_ref();
        let album = song.map(|s| s.album_id.clone()).unwrap_or_default();
        let artist = match l.artists.first() {
            Some(a) => a.id.clone(),
            None => song.map(|s| s.artist_id.clone()).unwrap_or_default(),
        };
        // (nothing to ask is an answer)
        fn page<T>(id: &str, ask: impl FnOnce(&str) -> Answer<T>) -> Option<Option<T>> {
            if id.is_empty() {
                Some(None)
            } else {
                ask(id).ok().map(Some)
            }
        }
        let (credits, related, album, artist) = std::thread::scope(|s| {
            let credits = s.spawn(|| page(&l.credits, |id| Ok(credits(&self.browse(id)?))));
            let related = s.spawn(|| page(&l.related, |id| Ok(related(&self.browse(id)?))));
            let album = s.spawn(|| page(&album, |id| self.detail(id, Some(Kind::Album), "")));
            let artist = page(&artist, |id| self.detail(id, Some(Kind::Artist), ""));
            (
                credits.join().unwrap_or(None),
                related.join().unwrap_or(None),
                album.join().unwrap_or(None),
                artist,
            )
        });
        Ok(Facts {
            whole: credits.is_some() && related.is_some() && album.is_some() && artist.is_some(),
            song: l.song,
            artists: l.artists,
            credits: credits.flatten().unwrap_or_default(),
            related: related.flatten().unwrap_or_default(),
            album: album.flatten(),
            artist: artist.flatten(),
        })
    }
}

// ---- kept answers

/// The facts as they are kept for the next look.
pub fn write(f: &Facts) -> String {
    fn named(n: &Named) -> Value {
        Object::new().put("n", &*n.name).put("i", &*n.id).into()
    }
    fn credit(c: &Credit) -> Value {
        Object::new().put("r", &*c.role).put("n", &*c.names).into()
    }
    fn shelf(s: &Shelf) -> Value {
        Object::new().put("t", &*s.title).put("i", list(&s.items, item)).into()
    }
    fn detail(d: &Option<Detail>) -> Value {
        let Some(d) = d else { return Value::Null };
        Object::new()
            .put("id", &*d.browse_id)
            .put("k", d.kind.name())
            .put("t", &*d.title)
            .put("s", &*d.subtitle)
            .put("im", &*d.image)
            .put("a", &*d.artist)
            .put("ai", &*d.artist_id)
            .put("ab", &*d.about)
            .put("su", &*d.subscribers)
            .put("li", &*d.listeners)
            .put("ch", &*d.channel_id)
            .put_some("on", d.subscribed)
            .put("pl", &*d.list_id)
            .put("tr", list(&d.tracks, item))
            .put("sh", list(&d.shelves, shelf))
            .put("n", list(&d.plays, |p| Object::new().put("n", &**p).into()))
            .into()
    }
    let o = Object::new()
        .put("song", f.song.as_ref().map_or(Value::Null, item))
        .put("artists", list(&f.artists, named))
        .put("credits", list(&f.credits, credit))
        .put("songs", list(&f.related.songs, item))
        .put("playlists", list(&f.related.playlists, item))
        .put("alike", list(&f.related.artists, item))
        .put("album", detail(&f.album))
        .put("artist", detail(&f.artist));
    Value::from(o).written()
}

/// What [`write`] wrote; None when it is not JSON.
pub fn saved(s: &str) -> Option<Facts> {
    fn detail(o: &Value) -> Option<Detail> {
        Some(Detail {
            browse_id: o.text("id"),
            kind: Kind::named(&o.text("k"))?,
            title: o.text("t"),
            subtitle: o.text("s"),
            meta: String::new(),
            image: o.text("im"),
            artist_id: o.text("ai"),
            tracks: listed(o, "tr", saved_item),
            shelves: listed(o, "sh", |s| {
                Some(Shelf {
                    title: s.text("t"),
                    items: listed(s, "i", saved_item),
                })
            }),
            artist: o.text("a"),
            more_songs: String::new(),
            channel_id: o.text("ch"),
            subscribed: o.get("on").and_then(Value::as_bool),
            about: o.text("ab"),
            subscribers: o.text("su"),
            listeners: o.text("li"),
            list_id: o.text("pl"),
            saved: None,
            cut: false,
            listed: true,
            rows_came: 0,
            greyed: 0,
            plays: listed(o, "n", |p| Some(p.text("n"))),
        })
    }
    let o = json::object(s).ok()?;
    let named = |n: &Value| {
        let (name, id) = (n.text("n"), n.text("i"));
        Some(Named { name, id })
    };
    let credit = |c: &Value| {
        let (role, names) = (c.text("r"), c.text("n"));
        Some(Credit { role, names })
    };
    Some(Facts {
        song: o.child("song").and_then(saved_item),
        artists: listed(&o, "artists", named),
        credits: listed(&o, "credits", credit),
        related: Related {
            songs: listed(&o, "songs", saved_item),
            playlists: listed(&o, "playlists", saved_item),
            artists: listed(&o, "alike", saved_item),
        },
        album: o.child("album").and_then(detail),
        artist: o.child("artist").and_then(detail),
        whole: true,
    })
}
