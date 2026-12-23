//! The pairing, once per watch: the watch shows six digits, both make a key of them and of this very connection, and each
//! sends who it is sealed with it. Whoever does not know the digits, one in between too, gets nothing and is given nothing.

use crate::spake::Spake;
use crate::{Key, Trouble, dial, tls};
use ring::aead::{AES_128_GCM, Aad, LessSafeKey, Nonce, UnboundKey};
use ring::hkdf::{HKDF_SHA256, Salt};
use std::io::{self, Read, Write};
use std::net::SocketAddr;
use std::sync::Arc;

/// What is taken out of the TLS connection for the digits' key: a name with its closing zero, and how many bytes.
#[doc(hidden)]
pub const LABEL: &[u8] = b"adb-label\0";
#[doc(hidden)]
pub const EXPORTED: usize = 64;

const VERSION: u8 = 1;
const SPAKE2: u8 = 0;
const PEER_INFO: u8 = 1;
/// Who a side is: one byte for the kind, then the text, zeros after it.
const INFO: usize = 8192;
const PHONES_KEY: u8 = 0;
const WATCHES_NAME: u8 = 1;
const TAG: usize = 16;

/// Six digits, as the watch shows them.
fn six(code: &str) -> bool {
    code.len() == 6 && code.bytes().all(|b| b.is_ascii_digit())
}

/// Pairs with the watch that shows `code` at `to`: it knows `key` from now on. The watch's own name for itself, which it is
/// announced on the network under.
pub fn pair(to: SocketAddr, code: &str, key: &Arc<dyn Key>) -> Result<String, Trouble> {
    if !six(code) {
        return Err(Trouble::Code);
    }
    let line = key.line();
    if line.is_empty() || line.len() >= INFO - 1 {
        return Err(Trouble::Key);
    }
    let mut tls = tls::secure(dial(to)?, key)?;
    let exported = tls
        .conn
        .export_keying_material([0; EXPORTED], LABEL, None)
        .map_err(|_| Trouble::Cut("pairing"))?;
    let name = Side::phone(code, &exported).talk(&mut tls, &line)?;
    Ok(name)
}

/// One side of the talk inside the TLS connection. (The watch's is for the tests' made-up watch.)
#[doc(hidden)]
pub struct Side {
    phone: bool,
    spake: Spake,
}

impl Side {
    fn new(phone: bool, code: &str, exported: &[u8]) -> Self {
        Self {
            phone,
            spake: Spake::new(phone, &[code.as_bytes(), exported].concat()),
        }
    }

    pub fn phone(code: &str, exported: &[u8]) -> Self {
        Self::new(true, code, exported)
    }

    pub fn watch(code: &str, exported: &[u8]) -> Self {
        Self::new(false, code, exported)
    }

    /// Says `mine` (the phone's key or the watch's name) and gives what the other said.
    pub fn talk(self, to: &mut (impl Read + Write), mine: &[u8]) -> Result<String, Trouble> {
        let cut = |_: io::Error| Trouble::Cut("pairing");
        send(to, SPAKE2, &self.spake.message).map_err(cut)?;
        let theirs = receive(to, SPAKE2, 32).map_err(cut)?;
        let key = self
            .spake
            .key(&theirs.try_into().expect("32 bytes"))
            .ok_or(Trouble::Cut("pairing"))?;
        let key = sealing(&key);

        let (kind, wanted) = if self.phone {
            (PHONES_KEY, WATCHES_NAME)
        } else {
            (WATCHES_NAME, PHONES_KEY)
        };
        let mut info = vec![0; INFO];
        info[0] = kind;
        info[1..=mine.len()].copy_from_slice(mine);
        // (each side counts its own messages for the nonce, and sends one only)
        key.seal_in_place_append_tag(first(), Aad::empty(), &mut info)
            .expect("a short message");
        // (with other digits the watch hangs up as soon as it can't read this: before or after its own came)
        let wrong = |_: io::Error| Trouble::Code;
        send(to, PEER_INFO, &info).map_err(wrong)?;
        let mut theirs = receive(to, PEER_INFO, INFO + TAG).map_err(wrong)?;
        let theirs = key
            .open_in_place(first(), Aad::empty(), &mut theirs)
            .map_err(|_| Trouble::Code)?;
        if theirs[0] != wanted {
            return Err(Trouble::Cut("pairing"));
        }
        let text = theirs[1..].split(|b| *b == 0).next().unwrap_or_default();
        Ok(String::from_utf8_lossy(text).into_owned())
    }
}

fn first() -> Nonce {
    Nonce::assume_unique_for_key([0; 12])
}

fn sealing(key: &[u8; 64]) -> LessSafeKey {
    let from = Salt::new(HKDF_SHA256, &[]).extract(key);
    let info: [&[u8]; 1] = [b"adb pairing_auth aes-128-gcm key"];
    LessSafeKey::new(UnboundKey::from(from.expand(&info, &AES_128_GCM).expect("16 bytes")))
}

fn send(to: &mut impl Write, kind: u8, body: &[u8]) -> io::Result<()> {
    to.write_all(&[&[VERSION, kind][..], &(body.len() as u32).to_be_bytes(), body].concat())?;
    to.flush()
}

/// The next message, which has to be of `kind` and `len` bytes long.
fn receive(from: &mut impl Read, kind: u8, len: usize) -> io::Result<Vec<u8>> {
    let mut head = [0; 6];
    from.read_exact(&mut head)?;
    let n = u32::from_be_bytes(head[2..].try_into().expect("4 bytes")) as usize;
    if head[0] != VERSION || head[1] != kind || n != len {
        return Err(io::ErrorKind::InvalidData.into());
    }
    let mut body = vec![0; len];
    from.read_exact(&mut body)?;
    Ok(body)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_message_is_six_bytes_and_its_body() {
        let mut b = Vec::new();
        send(&mut b, PEER_INFO, &[7; 0x1234]).unwrap();
        assert_eq!(b[..6], [1, 1, 0, 0, 0x12, 0x34]);
        assert_eq!(b.len(), 6 + 0x1234);
        assert_eq!(receive(&mut &b[..], PEER_INFO, 0x1234).unwrap(), [7; 0x1234]);
        assert!(receive(&mut &b[..], SPAKE2, 0x1234).is_err());
        assert!(receive(&mut &b[..], PEER_INFO, 0x1233).is_err());
        assert!(receive(&mut &b[..80], PEER_INFO, 0x1234).is_err());
    }

    #[test]
    fn a_code_is_six_digits() {
        assert!(six("012345"));
        for no in ["", "12345", "1234567", "12345a", "１２３４５６", "12 456"] {
            assert!(!six(no), "{no}");
        }
    }
}
