//! The covers the user gave songs and albums (docs/CUSTOM_MOTION_PLAN.md C7) as documents `mc_<hash>`: what was given (a
//! video, or a crop of a photo) or that it was taken off, whichever was last, and the album's own picture addresses. The
//! files themselves come apart from this ([`super::files`]).

use super::{Cover, CoverCrop, CoverPhoto, GivenCover, Home, Kind, hash};
use siren_sync::in_order;
use siren_text::json::{Object, Value};
use std::sync::Arc;

/// Most characters of a key: a title or an album's name with its artist.
const MAX_KEY: usize = 2_000;
/// Most picture addresses of one album that go along.
const PICTURES: usize = 8;

pub(super) struct Covers {
    home: Arc<dyn Home>,
    changed: Vec<String>,
}

impl Covers {
    pub fn new(home: Arc<dyn Home>) -> Self {
        Self {
            home,
            changed: Vec::new(),
        }
    }
}

/// What a clip, a crop or a photo is named by: the start of a SHA-1. It is a part of file names.
fn is_id(s: &str) -> bool {
    s.len() == 24 && s.bytes().all(|b| matches!(b, b'0'..=b'9' | b'a'..=b'f'))
}

fn crop_json(c: &CoverCrop) -> Value {
    let sides = [c.left, c.top, c.right, c.bottom, c.square];
    Value::Array(sides.into_iter().map(Value::from).collect())
}

fn crop(v: &Value) -> Option<CoverCrop> {
    let sides: Vec<i32> = v.items().iter().filter_map(Value::as_int).collect();
    let [left, top, right, bottom, square] = sides[..] else {
        return None;
    };
    Some(CoverCrop {
        left,
        top,
        right,
        bottom,
        square,
    })
}

fn json(key: &str, c: Cover) -> Value {
    let given = c.given.map(|g| {
        let photo = g.photo.map(|p| {
            Object::new()
                .put("shape", &*p.shape)
                .put("src", &*p.src)
                .put("crop", crop_json(&p.crop))
                .put_some("narrow", p.narrow.as_ref().map(crop_json))
        });
        Object::new()
            .put("id", &*g.id)
            .put("label", &*g.label)
            .put("ms", g.ms)
            .put("bytes", g.bytes)
            .put_some("photo", photo)
    });
    // (of a cover taken off nothing shows in the lists)
    let mut pictures = if given.is_some() { c.pictures } else { Vec::new() };
    pictures.sort_unstable();
    pictures.dedup();
    pictures.truncate(PICTURES);
    let pictures = pictures.iter().map(|p| p.as_str().into()).collect();
    Object::new()
        .put("key", key)
        .put("at", c.at)
        .put_some("given", given)
        .put("pictures", Value::Array(pictures))
        .into()
}

/// None: a document that names what is no file's name.
fn cover(doc: &Value) -> Option<Cover> {
    let given = match doc.child("given") {
        Some(g) => {
            let photo = match g.child("photo") {
                Some(p) => Some(CoverPhoto {
                    shape: p.text("shape"),
                    src: Some(p.text("src")).filter(|s| is_id(s))?,
                    crop: crop(p.get("crop")?)?,
                    narrow: p.get("narrow").and_then(crop),
                }),
                None => None,
            };
            Some(GivenCover {
                id: Some(g.text("id")).filter(|s| is_id(s))?,
                label: g.text("label"),
                ms: g.long("ms", 0),
                bytes: g.long("bytes", 0),
                photo,
            })
        }
        None => None,
    };
    let pictures = doc.array("pictures").unwrap_or_default();
    Some(Cover {
        at: doc.long("at", 0),
        given,
        pictures: pictures.iter().map(Value::as_text).collect(),
    })
}

/// What was given or taken off last holds; an album's picture addresses of both.
fn merge(key: &str, a: Cover, b: Cover) -> Value {
    let bare = |c: &Cover| {
        json(
            key,
            Cover {
                pictures: Vec::new(),
                ..c.clone()
            },
        )
        .written()
    };
    let first = a.at > b.at || a.at == b.at && in_order(&bare(&a), &bare(&b)).is_ge();
    let (mut last, other) = if first { (a, b) } else { (b, a) };
    last.pictures.extend(other.pictures);
    json(key, last)
}

impl Kind for Covers {
    fn prefix(&self) -> &'static str {
        "mc_"
    }

    fn name(&self, key: &str) -> String {
        format!("mc_{}", &hash(key)[..24])
    }

    fn key(&self, doc: &Value) -> Option<String> {
        cover(doc)?;
        Some(doc.text("key")).filter(|k| !k.is_empty() && k.len() <= MAX_KEY)
    }

    fn all(&mut self) -> Vec<String> {
        self.home.covers()
    }

    fn changed(&mut self) -> Vec<String> {
        std::mem::take(&mut self.changed)
    }

    fn change(&mut self, key: &str) {
        if !self.changed.iter().any(|k| k == key) {
            self.changed.push(key.into());
        }
    }

    fn here(&mut self, key: &str) -> Option<Value> {
        Some(json(key, self.home.cover(key)?))
    }

    fn merge(&self, a: &Value, b: &Value) -> Value {
        match (cover(a), cover(b)) {
            (Some(x), Some(y)) => merge(&a.text("key"), x, y),
            _ => a.clone(),
        }
    }

    fn keep(&mut self, key: &str, doc: &Value) -> bool {
        cover(doc).is_some_and(|c| self.home.put_cover(key, c))
    }
}
