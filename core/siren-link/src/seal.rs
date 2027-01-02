//! The box around every message. A device of no such group on the same Wi-Fi can neither read a message nor make or change
//! one.
//!
//! The first word on a connection: AES-256-GCM with the group's key and a random nonce, the sender's id in what it vouches
//! for. Each side puts random bytes of its own into it, and from both and the group's key comes a key for each direction of
//! this one connection ([`Talk`]), as for the songs ([`crate::lane`]): what was said on another connection opens nothing here,
//! whatever the clocks say. With a Siren that sends no such bytes (before 2027-01) every word is sealed as the first, and one
//! from another time, or that came already, is dropped ([`Replay`]).

use crate::code::hkdf;
use crate::random;
use ring::aead::{AES_256_GCM, Aad, LessSafeKey, NONCE_LEN, Nonce, UnboundKey};
use std::collections::{HashSet, VecDeque};

const TAG: usize = 16;

pub(crate) fn cipher(key: &[u8; 32]) -> LessSafeKey {
    LessSafeKey::new(UnboundKey::new(&AES_256_GCM, key).expect("a key of 32 bytes"))
}

/// The nonce, then `plain` sealed.
pub(crate) fn shut(key: &LessSafeKey, nonce: [u8; NONCE_LEN], aad: &[u8], plain: &[u8]) -> Vec<u8> {
    let mut sealed = plain.to_vec();
    key.seal_in_place_append_tag(Nonce::assume_unique_for_key(nonce), Aad::from(aad), &mut sealed)
        .expect("no message is that long");
    [&nonce[..], &sealed].concat()
}

/// What [`shut`] sealed; None when it was another key, or anything of it changed.
pub(crate) fn unshut(key: &LessSafeKey, aad: &[u8], sealed: &[u8]) -> Option<Vec<u8>> {
    let (nonce, rest) = sealed.split_at_checked(NONCE_LEN)?;
    let mut rest = rest.to_vec();
    let n = key
        .open_in_place(Nonce::try_assume_unique_for_key(nonce).ok()?, Aad::from(aad), &mut rest)
        .ok()?
        .len();
    rest.truncate(n);
    Some(rest)
}

/// The random bytes a side puts into its first word.
pub const FIRST: usize = 16;

/// A key for one direction of one connection, and how many words it sealed.
pub(crate) struct Counted {
    pub key: LessSafeKey,
    n: u64,
}

impl Counted {
    /// From the group's key; `salt` has random bytes of both sides.
    pub fn new(group_key: &[u8; 32], info: &str, salt: &[u8]) -> Self {
        let key = hkdf(group_key, info, 32, salt).try_into().expect("as long as asked");
        Self {
            key: cipher(&key),
            n: 0,
        }
    }

    pub fn nonce(&mut self) -> Nonce {
        let n = self.this_one();
        self.n += 1;
        n
    }

    fn this_one(&self) -> Nonce {
        let mut b = [0; NONCE_LEN];
        b[4..].copy_from_slice(&self.n.to_be_bytes());
        // (a key of this connection's own, and no number twice)
        Nonce::assume_unique_for_key(b)
    }
}

/// The words of one connection after the first, as one side has them.
pub struct Talk {
    other: String,
    out: Counted,
    in_: Counted,
}

impl Talk {
    /// The device at the other end: the words are its.
    pub fn other(&self) -> &str {
        &self.other
    }

    pub fn seal(&mut self, plain: &[u8]) -> Vec<u8> {
        let mut sealed = plain.to_vec();
        let nonce = self.out.nonce();
        self.out
            .key
            .seal_in_place_append_tag(nonce, Aad::empty(), &mut sealed)
            .expect("no message is that long");
        sealed
    }

    /// The next word of the other side's; None for anything else, which changes nothing.
    pub fn open(&mut self, sealed: &[u8]) -> Option<Vec<u8>> {
        let mut plain = sealed.to_vec();
        let nonce = self.in_.this_one();
        let n = self.in_.key.open_in_place(nonce, Aad::empty(), &mut plain).ok()?.len();
        self.in_.n += 1;
        plain.truncate(n);
        Some(plain)
    }
}

pub struct Seal {
    key: LessSafeKey,
    raw: [u8; 32],
    group: String,
}

impl Seal {
    pub fn new(key: &[u8; 32], group: &str) -> Self {
        Self {
            key: cipher(key),
            raw: *key,
            group: group.to_owned(),
        }
    }

    /// What device `me` says and hears on a connection to `other` after the first words; each with its random bytes.
    pub fn talk(&self, me: (&str, &[u8; FIRST]), other: (&str, &[u8; FIRST])) -> Talk {
        let way = |from: (&str, &[u8; FIRST]), to: (&str, &[u8; FIRST])| {
            let info = format!("siren-link-talk-v2|{}|{}|{}", self.group, from.0, to.0);
            Counted::new(&self.raw, &info, &[&from.1[..], to.1].concat())
        };
        Talk {
            other: other.0.to_owned(),
            out: way(me, other),
            in_: way(other, me),
        }
    }

    /// `plain` as device `from` says it.
    pub fn seal(&self, from: &str, plain: &[u8]) -> Vec<u8> {
        self.seal_with(random(), from, plain)
    }

    /// A nonce may seal one message only: this is [`Seal::seal`]'s, and the tests'.
    #[doc(hidden)]
    pub fn seal_with(&self, nonce: [u8; NONCE_LEN], from: &str, plain: &[u8]) -> Vec<u8> {
        shut(&self.key, nonce, &self.aad(from), plain)
    }

    /// What `from` said; None when it was not sealed with this group's key by that device.
    pub fn open(&self, from: &str, sealed: &[u8]) -> Option<Vec<u8>> {
        if sealed.len() < NONCE_LEN + TAG {
            return None;
        }
        unshut(&self.key, &self.aad(from), sealed)
    }

    fn aad(&self, from: &str) -> Vec<u8> {
        format!("siren-link-v1|{}|{from}", self.group).into_bytes()
    }
}

/// A message this far (ms) from this device's clock is too old, or a trick.
const WINDOW_MS: i64 = 60_000;

/// A message sent at `ts` can be taken at `now`.
pub(crate) fn in_time(ts: i64, now: i64) -> bool {
    now.abs_diff(ts) <= WINDOW_MS as u64
}

/// Messages sealed with the group's key carry their time and a random number: one that came already, or from another time,
/// is dropped.
#[derive(Default)]
pub(crate) struct Replay {
    order: VecDeque<(i64, i64)>,
    seen: HashSet<i64>,
}

impl Replay {
    pub fn fresh(&mut self, id: i64, ts: i64, now: i64) -> bool {
        if !in_time(ts, now) {
            return false;
        }
        while let Some(&(old, at)) = self.order.front()
            && now - at > 2 * WINDOW_MS
        {
            self.order.pop_front();
            self.seen.remove(&old);
        }
        let new = self.seen.insert(id);
        if new {
            self.order.push_back((id, now));
        }
        new
    }
}
