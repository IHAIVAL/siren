//! The box around every message: AES-256-GCM with the group's key and a random nonce, the sender's id in what it vouches
//! for. A device of no such group on the same Wi-Fi can neither read a message nor make or change one.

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

pub struct Seal {
    key: LessSafeKey,
    group: String,
}

impl Seal {
    pub fn new(key: &[u8; 32], group: &str) -> Self {
        Self {
            key: cipher(key),
            group: group.to_owned(),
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

/// Messages carry their time and a random number: one that came already, or from another time, is dropped.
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
