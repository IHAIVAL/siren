//! How the user made Siren look, one document `lk_<key>` for each setting: of each, what was set last holds. Which settings
//! those are and what they may hold the app says ([`super::Home::put_look`]); while it keeps none the same it names none, and
//! takes none. One of its own for each, so that a device that does not know one of them just leaves that one.

use super::{Home, Kind, LookValue, hash};
use siren_sync::in_order;
use siren_text::json::{Object, Value};
use std::sync::Arc;

const MAX_KEY: usize = 64;
/// The longest is an order of the home's rows.
const MAX_VALUE: usize = 4_000;

pub(super) struct Looks {
    home: Arc<dyn Home>,
    changed: Vec<String>,
}

impl Looks {
    pub fn new(home: Arc<dyn Home>) -> Self {
        Self {
            home,
            changed: Vec::new(),
        }
    }
}

fn json(key: &str, l: &LookValue) -> Value {
    Object::new()
        .put("key", key)
        .put("at", l.at)
        .put_some("v", l.value.as_deref())
        .into()
}

/// None: a value that is none of a setting's.
fn look(doc: &Value) -> Option<LookValue> {
    let value = doc.get("v").map(|_| doc.text("v"));
    (value.as_ref().is_none_or(|v| v.len() <= MAX_VALUE)).then(|| LookValue {
        at: doc.long("at", 0),
        value,
    })
}

impl Kind for Looks {
    fn prefix(&self) -> &'static str {
        "lk_"
    }

    fn name(&self, key: &str) -> String {
        format!("lk_{}", &hash(key)[..24])
    }

    fn key(&self, doc: &Value) -> Option<String> {
        look(doc)?;
        Some(doc.text("key")).filter(|k| !k.is_empty() && k.len() <= MAX_KEY)
    }

    fn all(&mut self) -> Vec<String> {
        self.home.looks()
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
        Some(json(key, &self.home.look(key)?))
    }

    fn merge(&self, a: &Value, b: &Value) -> Value {
        let (Some(x), Some(y)) = (look(a), look(b)) else {
            return a.clone();
        };
        let key = a.text("key");
        let (a, b) = (json(&key, &x), json(&key, &y));
        let first = x.at > y.at || x.at == y.at && in_order(&a.written(), &b.written()).is_ge();
        if first { a } else { b }
    }

    fn keep(&mut self, key: &str, doc: &Value) -> bool {
        look(doc).is_some_and(|l| self.home.put_look(key, l))
    }
}
