//! Pairing a Siren into the group with a one-time six-digit code. Six digits are too few to be a key (a recorded message
//! would give them away in a second), so the code only proves, once, that the two devices are the ones the person holds; the
//! group's secret then goes from the device showing the code (host) to the one it was typed on (joiner) under a fresh key.
//!
//! The way is Bluetooth's "passkey entry" (Core spec, LE Secure Connections): a P-256 key agreement, then the code's 20 bits
//! one at a time, each side committing to a bit with a random nonce before either shows its nonce. A device in the middle has to
//! guess each bit before it learns it: it gets through once in 2^20 tries, and a failed try ends the code. A device only
//! listening learns nothing. The session key is HKDF of the agreed secret salted with the hash of everything sent; the joiner
//! proves it holds it before the host sends the group's secret.
//!
//! Every message is 4 bytes of length and as many bytes.

use crate::code::{hkdf, hmac};
use crate::random;
use crate::seal::{cipher, shut, unshut};
use ring::agreement::{ECDH_P256, EphemeralPrivateKey, UnparsedPublicKey, agree_ephemeral};
use ring::digest::{Context, SHA256};
use ring::rand::SystemRandom;
use siren_text::is_space;
use std::io::{Read, Write};
use std::ops::RangeInclusive;

/// How long a code shown on the host can be used.
pub const CODE_MS: i64 = 180_000;
const DIGITS: usize = 6;
const BITS: usize = 20;
const NONCE: usize = 16;
const MAX_MESSAGE: usize = 4096;
/// What the sealed secret has around it: a nonce and a tag.
const BOX: usize = 28;
/// A P-256 public key travels as X.509 writes it: this, then the point's 65 bytes.
const SPKI: [u8; 26] = [
    0x30, 0x59, 0x30, 0x13, 0x06, 0x07, 0x2a, 0x86, 0x48, 0xce, 0x3d, 0x02, 0x01, 0x06, 0x08, 0x2a, 0x86, 0x48, 0xce,
    0x3d, 0x03, 0x01, 0x07, 0x03, 0x42, 0x00,
];

/// What an exchange by a six-digit code is for. Everything in it goes into what both sides prove to each other, so that a word
/// of one kind of exchange is worth nothing in another.
pub(crate) struct Kind {
    pub magic: &'static [u8],
    pub commit: &'static [u8],
    pub key: &'static str,
    pub proof: &'static [u8],
    pub secret: &'static [u8],
    /// How many bytes the secret may have.
    pub size: RangeInclusive<usize>,
}

const PAIR: Kind = Kind {
    magic: b"SLP1",
    commit: b"siren-pair-v1 commit ",
    key: "siren-pair-v1 key",
    proof: b"siren-pair-v1 joiner",
    secret: b"siren-pair-v1 secret",
    // (a group's secret: 32 random bytes, or an old group's 20-character code)
    size: 16..=64,
};

/// Why it ended without the secret: the code was another one, the other side left, or what came was not a Siren's.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Failed(pub &'static str);

type Done<T> = Result<T, Failed>;

pub fn make_code() -> String {
    // (of 2^32 numbers the first 4,294,000,000 are a million of each code)
    loop {
        let n = u32::from_le_bytes(random());
        if n < 4_294_000_000 {
            return format!("{:06}", n % 1_000_000);
        }
    }
}

/// What was typed as a code, spaces and dashes ignored.
pub fn normalize(typed: &str) -> Option<String> {
    let c: String = typed.chars().filter(|c| !is_space(*c) && *c != '-').collect();
    (c.len() == DIGITS && c.bytes().all(|b| b.is_ascii_digit())).then_some(c)
}

/// "123 456", as it is shown.
pub fn shown(code: &str) -> String {
    match code.split_at_checked(3) {
        Some((a, b)) if code.len() == DIGITS => format!("{a} {b}"),
        _ => code.to_owned(),
    }
}

/// The code's bits, lowest first.
pub fn bits(code: &str) -> Option<[u8; BITS]> {
    let v: u32 = normalize(code)?.parse().ok()?;
    Some(std::array::from_fn(|i| (v >> i & 1) as u8))
}

/// A commitment to `bit` by `role` with `nonce` over both public keys, the committer's first.
pub fn commit(nonce: &[u8], role: &str, own: &[u8], other: &[u8], bit: u8) -> Vec<u8> {
    PAIR.commit(nonce, role, own, other, bit)
}

impl Kind {
    fn commit(&self, nonce: &[u8], role: &str, own: &[u8], other: &[u8], bit: u8) -> Vec<u8> {
        hmac(nonce, &[self.commit, role.as_bytes(), own, other, &[bit]])
    }

    fn hello(&self, public: &[u8]) -> Vec<u8> {
        [self.magic, public].concat()
    }

    /// The other side's public key.
    fn heard(&self, m: &[u8]) -> Done<Vec<u8>> {
        m.strip_prefix(self.magic)
            .filter(|k| k.len() >= 64)
            .map(<[u8]>::to_vec)
            .ok_or(Failed("hello"))
    }

    fn session_key(&self, mine: EphemeralPrivateKey, theirs: &[u8], all: &[u8]) -> Done<[u8; 32]> {
        let point = theirs.strip_prefix(&SPKI).ok_or(Failed("key"))?;
        agree_ephemeral(mine, &UnparsedPublicKey::new(&ECDH_P256, point), |z| {
            hkdf(z, self.key, 32, all)
        })
        .ok()
        .and_then(|k| k.try_into().ok())
        .ok_or(Failed("key"))
    }

    fn proof(&self, key: &[u8], all: &[u8]) -> Vec<u8> {
        hmac(key, &[self.proof, all])
    }

    fn secret_aad(&self, all: &[u8]) -> Vec<u8> {
        [self.secret, all].concat()
    }
}

/// The device showing `code` and holding `secret`: comes back once the other side, on which the same code was typed, has it.
pub fn host(way: &mut (impl Read + Write), code: &str, secret: &[u8]) -> Done<()> {
    host_of(&PAIR, way, code, secret)
}

/// The device `code` was typed on: the group's secret.
pub fn join(way: &mut (impl Read + Write), code: &str) -> Done<Vec<u8>> {
    join_of(&PAIR, way, code)
}

pub(crate) fn host_of(kind: &Kind, way: &mut (impl Read + Write), code: &str, secret: &[u8]) -> Done<()> {
    if !kind.size.contains(&secret.len()) {
        return Err(Failed("secret"));
    }
    let bits = bits(code).ok_or(Failed("not a code"))?;
    let mut t = Talk::new(way);
    let (mine, public) = key_pair()?;
    let theirs = kind.heard(&t.hear()?)?;
    t.say(&kind.hello(&public))?;
    if theirs == public {
        return Err(Failed("same key"));
    }
    for bit in bits {
        let theirs_first = t.hear()?;
        let nonce: [u8; NONCE] = random();
        t.say(&kind.commit(&nonce, "H", &public, &theirs, bit))?;
        let shown = t.hear()?;
        same(&theirs_first, &kind.commit(&shown, "J", &theirs, &public, bit), "code")?;
        t.say(&nonce)?;
    }
    let all = t.hash();
    let key = kind.session_key(mine, &theirs, &all)?;
    let proof = read(t.way, MAX_MESSAGE)?;
    same(&proof, &kind.proof(&key, &all), "proof")?;
    write(t.way, &shut(&cipher(&key), random(), &kind.secret_aad(&all), secret))
}

pub(crate) fn join_of(kind: &Kind, way: &mut (impl Read + Write), code: &str) -> Done<Vec<u8>> {
    let bits = bits(code).ok_or(Failed("not a code"))?;
    let mut t = Talk::new(way);
    let (mine, public) = key_pair()?;
    t.say(&kind.hello(&public))?;
    let theirs = kind.heard(&t.hear()?)?;
    if theirs == public {
        return Err(Failed("same key"));
    }
    for bit in bits {
        let nonce: [u8; NONCE] = random();
        t.say(&kind.commit(&nonce, "J", &public, &theirs, bit))?;
        let theirs_first = t.hear()?;
        t.say(&nonce)?;
        let shown = t.hear()?;
        same(&theirs_first, &kind.commit(&shown, "H", &theirs, &public, bit), "code")?;
    }
    let all = t.hash();
    let key = kind.session_key(mine, &theirs, &all)?;
    write(t.way, &kind.proof(&key, &all))?;
    unshut(
        &cipher(&key),
        &kind.secret_aad(&all),
        &read(t.way, kind.size.end() + BOX)?,
    )
    .filter(|s| kind.size.contains(&s.len()))
    .ok_or(Failed("secret"))
}

fn key_pair() -> Done<(EphemeralPrivateKey, Vec<u8>)> {
    let mine = EphemeralPrivateKey::generate(&ECDH_P256, &SystemRandom::new()).map_err(|_| Failed("key"))?;
    let public = mine.compute_public_key().map_err(|_| Failed("key"))?;
    Ok((mine, [&SPKI, public.as_ref()].concat()))
}

/// In the same time wherever they differ.
fn same(a: &[u8], b: &[u8], what: &'static str) -> Done<()> {
    let differ = a
        .iter()
        .zip(b)
        .fold(a.len() ^ b.len(), |d, (x, y)| d | usize::from(x ^ y));
    if std::hint::black_box(differ) == 0 {
        Ok(())
    } else {
        Err(Failed(what))
    }
}

/// Everything said and heard, in order, hashed: both sides have the same order.
struct Talk<'a, W> {
    way: &'a mut W,
    all: Context,
}

impl<'a, W: Read + Write> Talk<'a, W> {
    fn new(way: &'a mut W) -> Self {
        Self {
            way,
            all: Context::new(&SHA256),
        }
    }

    fn add(&mut self, m: &[u8]) {
        self.all.update(&(m.len() as u16).to_be_bytes());
        self.all.update(m);
    }

    fn say(&mut self, m: &[u8]) -> Done<()> {
        self.add(m);
        write(self.way, m)
    }

    fn hear(&mut self) -> Done<Vec<u8>> {
        let m = read(self.way, MAX_MESSAGE)?;
        self.add(&m);
        Ok(m)
    }

    fn hash(&self) -> Vec<u8> {
        self.all.clone().finish().as_ref().to_vec()
    }
}

fn write(way: &mut impl Write, m: &[u8]) -> Done<()> {
    let whole = [&(m.len() as u32).to_be_bytes(), m].concat();
    way.write_all(&whole)
        .and_then(|()| way.flush())
        .map_err(|_| Failed("closed"))
}

fn read(way: &mut impl Read, longest: usize) -> Done<Vec<u8>> {
    let mut n = [0; 4];
    way.read_exact(&mut n).map_err(|_| Failed("closed"))?;
    let n = u32::from_be_bytes(n) as usize;
    if n == 0 || n > longest {
        return Err(Failed("size"));
    }
    let mut m = vec![0; n];
    way.read_exact(&mut m).map_err(|_| Failed("closed"))?;
    Ok(m)
}
