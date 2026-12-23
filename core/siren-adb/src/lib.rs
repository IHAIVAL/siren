//! Siren's own watch app put on the watch by the phone (docs/WATCH_INSTALL_PLAN.md): the pairing and the connection of
//! Android's wireless debugging, written after Android's own adb.
//!
//! This is no shell. What it can ask of a watch is the few fixed commands in [`install`], and all they are filled with is the
//! app's package name and a number of bytes.
//!
//! In this protocol the watch has no certificate of its own to be known by (it makes a new key for every pairing and every
//! start), so [`tls`] takes any: the one place in Siren that does, by the user's word (2026-12-23, CLAUDE.md). In its place
//! the six digits prove the watch when it is paired, nothing secret is ever sent, and the app counts as installed only when it
//! has said so over the watch's Bluetooth link, which this crate has nothing to do with.

mod install;
mod pairing;
mod spake;
mod tls;
mod wire;

pub use install::{App, Done, Step, install};
pub use pairing::pair;
#[doc(hidden)]
pub use {pairing::Side, wire::Message};

use std::io;
use std::net::{IpAddr, Ipv6Addr, SocketAddr, TcpStream};
use std::time::Duration;

/// The phone's key for watches. It never leaves where it is kept: this crate gets its public half and signatures.
pub trait Key: Send + Sync {
    /// A certificate of the key by itself (DER). The watch looks at the key in it only.
    fn certificate(&self) -> Vec<u8>;
    /// The public key as adb writes it: what the watch keeps, and the name it lists it by.
    fn line(&self) -> Vec<u8>;
    /// `message` signed as TLS's rsa_pss_rsae_sha256; None: the key could not be used.
    fn sign(&self, message: &[u8]) -> Option<Vec<u8>>;
}

/// Why it did not work.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Trouble {
    /// Not an address of the home's own network: nothing was sent.
    Outside,
    /// Nobody answered at that address.
    Unreached,
    /// The six digits are others.
    Code,
    /// The watch does not know the phone's key (any more).
    Unknown,
    /// The phone's key could not be used.
    Key,
    /// What answered is no watch.
    NotAWatch,
    /// The watch has a newer Siren: this build of it.
    Newer(i64),
    /// The Siren on the watch was signed with another key.
    OtherKey,
    /// The watch did not take the app: its own reason.
    Refused(String),
    /// The connection was cut, or what came was not to be understood: where.
    Cut(&'static str),
    /// The caller wanted it no longer.
    Left,
}

/// A home network's own address, or this very device: Siren's app is for a watch beside it, never for the internet.
pub fn at_home(ip: IpAddr) -> bool {
    match ip {
        IpAddr::V4(ip) => ip.is_private() || ip.is_link_local() || ip.is_loopback(),
        IpAddr::V6(ip) => match ip.to_ipv4_mapped() {
            Some(ip) => at_home(ip.into()),
            None => ip.is_unique_local() || ip.is_unicast_link_local() || ip == Ipv6Addr::LOCALHOST,
        },
    }
}

const CONNECT: Duration = Duration::from_secs(6);
/// Between two bytes of anything that needs no work on the watch.
const ANSWER: Duration = Duration::from_secs(10);

fn dial(to: SocketAddr) -> Result<TcpStream, Trouble> {
    if !at_home(to.ip()) {
        return Err(Trouble::Outside);
    }
    let open = || {
        let s = TcpStream::connect_timeout(&to, CONNECT)?;
        s.set_nodelay(true)?;
        s.set_read_timeout(Some(ANSWER))?;
        s.set_write_timeout(Some(ANSWER))?;
        io::Result::Ok(s)
    };
    open().map_err(|_| Trouble::Unreached)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn only_a_home_network_is_dialed() {
        for ip in [
            "192.168.0.12",
            "10.0.2.2",
            "172.16.4.1",
            "172.31.255.1",
            "169.254.7.7",
            "127.0.0.1",
            "::1",
            "fe80::1",
            "fd12::5",
            "::ffff:192.168.1.2",
        ] {
            assert!(at_home(ip.parse().unwrap()), "{ip}");
        }
        for ip in [
            "8.8.8.8",
            "172.32.0.1",
            "192.169.0.1",
            "100.64.0.1",
            "0.0.0.0",
            "2001:db8::1",
            "::",
            "::ffff:8.8.8.8",
        ] {
            assert!(!at_home(ip.parse().unwrap()), "{ip}");
            let there = SocketAddr::new(ip.parse().unwrap(), 5555);
            assert_eq!(dial(there).err(), Some(Trouble::Outside));
        }
    }
}
