//! Siren 링크 (docs/SIREN_LINK_PLAN.md): one person's Sirens on the same Wi-Fi find each other, hand a playback from one
//! to another and keep their lists the same. No account and no server; every word between them is sealed ([`seal`]) with a key
//! made from the group's secret ([`code`]), which a new device gets once by a six-digit code ([`pair`]).

pub mod acct;
pub mod code;
mod find;
pub mod here;
pub mod hub;
pub mod lane;
pub mod link;
pub mod net;
pub mod pair;
pub mod seal;
pub mod session;
pub mod share;
pub mod wire;

pub use find::same_file;
pub use link::Link;

use ring::rand::{SecureRandom, SystemRandom};

/// `N` random bytes. The system's own randomness never runs out once it is up; without it nothing may be sealed.
fn random<const N: usize>() -> [u8; N] {
    let mut b = [0; N];
    SystemRandom::new().fill(&mut b).expect("the system's randomness");
    b
}

/// Bytes as two small hexadecimal digits each.
fn hex(bytes: &[u8]) -> String {
    bytes.iter().map(|b| format!("{b:02x}")).collect()
}
