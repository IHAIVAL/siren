//! SPAKE2 as BoringSSL has it (crypto/curve25519/spake25519.cc), which is what the watch speaks: two sides that know the
//! same few digits come to the same key, and one that has to guess them gets one guess for each try. Other SPAKE2s have
//! other points and hash in another order.

use curve25519_dalek::edwards::{CompressedEdwardsY, EdwardsPoint};
use curve25519_dalek::scalar::Scalar;
use ring::digest::{Context, SHA512, digest};
use ring::rand::{SecureRandom, SystemRandom};

/// The two points the digits are multiplied with: M for the phone's side ("alice"), N for the watch's.
const M: [u8; 32] = hex(b"5ada7e4bf6ddd9adb6626d32131c6b5c51a1e347a3478f53cfcf441b88eed12e");
const N: [u8; 32] = hex(b"10e3df0ae37d8e7a99b5fe74b44672103dbddcbd06af680d71329a11693bc778");
const PHONE: &[u8] = b"adb pair client\0";
const WATCH: &[u8] = b"adb pair server\0";

const fn hex(s: &[u8; 64]) -> [u8; 32] {
    const fn digit(c: u8) -> u8 {
        match c {
            b'0'..=b'9' => c - b'0',
            _ => c - b'a' + 10,
        }
    }
    let (mut out, mut i) = ([0; 32], 0);
    while i < 32 {
        out[i] = digit(s[2 * i]) << 4 | digit(s[2 * i + 1]);
        i += 1;
    }
    out
}

pub(crate) struct Spake {
    phone: bool,
    /// An eighth of the secret number: see [`times`].
    secret: Scalar,
    /// The digits' hash, and an eighth of the number made from it.
    hash: [u8; 64],
    digits: Scalar,
    /// What this side says to the other.
    pub message: [u8; 32],
}

/// `8k·p`. Every number of this protocol is a multiple of eight, which takes the points' part of small order away; so eight
/// goes to the point, and what is left of the number can be counted modulo the prime order. (BoringSSL makes the digits'
/// number such a multiple by adding the order to it up to seven times: the same number modulo the order.)
fn times(k: &Scalar, p: &EdwardsPoint) -> EdwardsPoint {
    k * p.mul_by_cofactor()
}

fn point(encoded: &[u8; 32]) -> Option<EdwardsPoint> {
    CompressedEdwardsY(*encoded).decompress()
}

fn known(encoded: &[u8; 32]) -> EdwardsPoint {
    point(encoded).expect("a point of the curve")
}

impl Spake {
    /// This side of it: the phone's, or (tests) the watch's.
    pub fn new(phone: bool, password: &[u8]) -> Self {
        let mut random = [0; 64];
        SystemRandom::new().fill(&mut random).expect("the system's randomness");
        Self::with(phone, password, Scalar::from_bytes_mod_order_wide(&random))
    }

    fn with(phone: bool, password: &[u8], secret: Scalar) -> Self {
        let hash: [u8; 64] = digest(&SHA512, password).as_ref().try_into().expect("64 bytes");
        let digits = Scalar::from_bytes_mod_order_wide(&hash) * Scalar::from(8u8).invert();
        let mine = EdwardsPoint::mul_base(&(secret * Scalar::from(8u8)));
        let mask = times(&digits, &known(if phone { &M } else { &N }));
        Self {
            phone,
            secret,
            hash,
            digits,
            message: (mine + mask).compress().to_bytes(),
        }
    }

    /// The key both sides have if both know the digits. None: `theirs` is no point of the curve.
    pub fn key(&self, theirs: &[u8; 32]) -> Option<[u8; 64]> {
        let mask = times(&self.digits, &known(if self.phone { &N } else { &M }));
        let shared = times(&self.secret, &(point(theirs)? - mask)).compress();
        let (from_phone, from_watch) = if self.phone {
            (&self.message, theirs)
        } else {
            (theirs, &self.message)
        };
        let mut all = Context::new(&SHA512);
        for part in [PHONE, WATCH, from_phone, from_watch, shared.as_bytes(), &self.hash] {
            all.update(&(part.len() as u64).to_le_bytes());
            all.update(part);
        }
        Some(all.finish().as_ref().try_into().expect("64 bytes"))
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use curve25519_dalek::traits::Identity;
    use ring::digest::SHA256;

    /// The points are the first two of the curve that the hashes of these words lead to, as BoringSSL's comment says.
    #[test]
    fn the_points_are_made_from_their_words() {
        for (word, point) in [("M", M), ("N", N)] {
            let seed = format!("edwards25519 point generation seed ({word})");
            let mut v = digest(&SHA256, seed.as_bytes());
            while CompressedEdwardsY(v.as_ref().try_into().unwrap())
                .decompress()
                .is_none()
            {
                v = digest(&SHA256, v.as_ref());
            }
            assert_eq!(v.as_ref(), point, "{word}");
        }
    }

    #[test]
    fn the_same_digits_make_the_same_key() {
        for i in 0..20 {
            let word = format!("12345{i} and 64 bytes of the connection");
            let (phone, watch) = (Spake::new(true, word.as_bytes()), Spake::new(false, word.as_bytes()));
            let key = phone.key(&watch.message).unwrap();
            assert_eq!(key, watch.key(&phone.message).unwrap());
            let other = Spake::new(false, b"other digits");
            assert_ne!(phone.key(&other.message), other.key(&phone.message));
        }
    }

    #[test]
    fn what_is_no_point_makes_no_key() {
        // (y = 2 is on no point of the curve)
        let mut none = [0; 32];
        none[0] = 2;
        assert_eq!(Spake::new(true, b"123456").key(&none), None);
    }

    /// `n·p`, by adding: any whole number, the point's part of small order with it.
    fn slowly(n: &[u8], p: EdwardsPoint) -> EdwardsPoint {
        n.iter()
            .rev()
            .flat_map(|b| (0..8).rev().map(move |i| b >> i & 1))
            .fold(EdwardsPoint::identity(), |sum, bit| {
                let twice = sum + sum;
                if bit == 1 { twice + p } else { twice }
            })
    }

    /// The numbers as BoringSSL has them, in whole: the secret's reduced and then shifted by three bits, the digits' reduced
    /// and then the order added until its last three bits are 0. Both give what [`times`] gives, in all eight cases.
    #[test]
    fn the_numbers_are_boringssls() {
        // (l, the order of the curve's large part, little-endian)
        let mut order = [0u8; 40];
        order[..32].copy_from_slice(&(-Scalar::ONE).to_bytes());
        order[0] += 1;
        let add = |a: &mut [u8; 40], b: &[u8; 40]| {
            let mut carry = 0;
            for (a, b) in a.iter_mut().zip(b) {
                let s = *a as u16 + *b as u16 + carry;
                (*a, carry) = (s as u8, s >> 8);
            }
        };
        let mut seen = [false; 8];
        for i in 0u32.. {
            let password = i.to_le_bytes();
            let hash: [u8; 64] = digest(&SHA512, &password).as_ref().try_into().unwrap();
            let mut whole = [0; 40];
            whole[..32].copy_from_slice(&Scalar::from_bytes_mod_order_wide(&hash).to_bytes());
            let case = &mut seen[(whole[0] & 7) as usize];
            if *case {
                continue;
            }
            *case = true;
            let mut l = order;
            for bit in 0..3 {
                if whole[0] >> bit & 1 == 1 {
                    add(&mut whole, &l);
                }
                let same = l;
                add(&mut l, &same);
            }
            assert_eq!(whole[0] & 7, 0);
            let secret = Scalar::from_bytes_mod_order_wide(&[i as u8 + 1; 64]);
            // (three times doubled: the secret shifted by three bits)
            let mut shifted = [0; 40];
            shifted[..32].copy_from_slice(&secret.to_bytes());
            for _ in 0..3 {
                let same = shifted;
                add(&mut shifted, &same);
            }
            for (phone, mine, theirs) in [(true, M, N), (false, N, M)] {
                let s = Spake::with(phone, &password, secret);
                let base = curve25519_dalek::constants::ED25519_BASEPOINT_POINT;
                let message = slowly(&shifted, base) + slowly(&whole, known(&mine));
                assert_eq!(s.message, message.compress().to_bytes());
                let other = Spake::new(!phone, &password).message;
                let shared = slowly(&shifted, known(&other) - slowly(&whole, known(&theirs)));
                assert_eq!(
                    times(&s.secret, &(known(&other) - times(&s.digits, &known(&theirs)))),
                    shared
                );
            }
            if seen == [true; 8] {
                return;
            }
        }
    }
}
