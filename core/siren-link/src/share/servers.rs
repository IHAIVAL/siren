//! The user's music servers, each as a document `ns_<id>`, so that a server's songs have the same ids everywhere. The
//! password never goes along, nor does the trust in a certificate: both are given once on each device. The change made last
//! holds, taking a server away too.

use super::{Home, Kind};
use siren_sync::in_order;
use siren_sync::servers::Server;
use siren_text::json::{Object, Value};
use std::sync::Arc;

/// The kinds of server this version knows.
const KINDS: [&str; 3] = ["smb", "dav", "ftp"];

pub(super) struct Servers {
    home: Arc<dyn Home>,
    changed: Vec<String>,
}

impl Servers {
    pub fn new(home: Arc<dyn Home>) -> Self {
        Self {
            home,
            changed: Vec::new(),
        }
    }
}

fn is_id(s: &str) -> bool {
    s.len() == 8 && s.bytes().all(|b| matches!(b, b'0'..=b'9' | b'a'..=b'f'))
}

impl Kind for Servers {
    fn prefix(&self) -> &'static str {
        "ns_"
    }

    fn key(&self, doc: &Value) -> Option<String> {
        Some(doc.text("key")).filter(|k| is_id(k))
    }

    fn all(&mut self) -> Vec<String> {
        let mut ids: Vec<String> = self.home.servers().into_iter().map(|s| s.id).collect();
        for (id, at) in self.home.server_stamps() {
            if at < 0 && !ids.contains(&id) {
                ids.push(id);
            }
        }
        ids.retain(|id| is_id(id));
        ids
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
        let at = self.home.server_stamps().get(key).copied().unwrap_or(0);
        let s = self.home.servers().into_iter().find(|s| s.id == key);
        if s.is_none() && at >= 0 {
            return None;
        }
        let s = s.map(|s| {
            Server {
                pin: String::new(),
                ..s
            }
            .json()
        });
        Some(
            Object::new()
                .put("key", key)
                .put("at", at.saturating_abs())
                .put_some("s", s)
                .into(),
        )
    }

    fn merge(&self, a: &Value, b: &Value) -> Value {
        let (x, y) = (a.long("at", 0), b.long("at", 0));
        let first = x > y || x == y && in_order(&a.written(), &b.written()).is_ge();
        if first { a } else { b }.clone()
    }

    fn keep(&mut self, key: &str, doc: &Value) -> bool {
        let at = doc.long("at", 0);
        let Some(s) = doc.child("s") else {
            self.home.drop_server(key, at);
            return true;
        };
        // (a kind this version doesn't know, or no server at all: not taken in)
        let s = Server::from_json(s).filter(|s| s.id == key && KINDS.contains(&&*s.kind) && !s.host.is_empty());
        let Some(s) = s else { return false };
        self.home.put_server(
            Server {
                pin: String::new(),
                ..s
            },
            at,
        );
        true
    }
}
