//! The group's secret, and what is made from it by HKDF-SHA256: the group's public tag (how its devices find each other on
//! the Wi-Fi) and the AES-256 key every message is sealed with.
//!
//! The secret is 32 random bytes made on the first device. In a group from before pairing (2.9.0) it is the 20 characters of
//! the 연결 코드 that was typed on every device, which goes on working.

use crate::{hex, random};
use ring::hmac::{HMAC_SHA256, Key, sign};
use siren_text::is_space;

const ALPHABET: &str = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
const LENGTH: usize = 20;
const SALT: &[u8] = b"siren-link-v1 salt";

/// An old group's code as it was typed or kept: case, dashes and spaces ignored; None when it is none.
pub fn normalize(typed: &str) -> Option<String> {
    let c: String = typed
        .to_uppercase()
        .chars()
        .filter(|c| !is_space(*c) && *c != '-')
        .collect();
    (c.chars().count() == LENGTH && c.chars().all(|x| ALPHABET.contains(x))).then_some(c)
}

pub fn new_secret() -> [u8; 32] {
    random()
}

/// Seals every message of the group.
pub fn key(secret: &[u8]) -> [u8; 32] {
    hkdf(secret, "siren-link-v1 key", 32, SALT)
        .try_into()
        .expect("as long as asked")
}

/// The group's tag in each device's Wi-Fi service name; it tells nothing about the key.
pub fn group(secret: &[u8]) -> String {
    hex(&hkdf(secret, "siren-link-v1 group", 6, SALT))
}

/// RFC 5869 with HMAC-SHA256.
pub fn hkdf(secret: &[u8], info: &str, length: usize, salt: &[u8]) -> Vec<u8> {
    let prk = hmac(salt, &[secret]);
    let (mut out, mut last) = (Vec::new(), Vec::new());
    for i in 1u8.. {
        if out.len() >= length {
            break;
        }
        last = hmac(&prk, &[&last, info.as_bytes(), &[i]]);
        out.extend_from_slice(&last);
    }
    out.truncate(length);
    out
}

/// HMAC-SHA256 over `parts` one after another.
pub(crate) fn hmac(key: &[u8], parts: &[&[u8]]) -> Vec<u8> {
    sign(&Key::new(HMAC_SHA256, key), &parts.concat()).as_ref().to_vec()
}
