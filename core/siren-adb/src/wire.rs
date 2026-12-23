//! adb's own messages: 24 bytes of head, then the body.

use std::io::{self, Read, Write};

const fn name(n: &[u8; 4]) -> u32 {
    u32::from_le_bytes(*n)
}

pub const CNXN: u32 = name(b"CNXN");
pub const STLS: u32 = name(b"STLS");
pub const OPEN: u32 = name(b"OPEN");
pub const OKAY: u32 = name(b"OKAY");
pub const WRTE: u32 = name(b"WRTE");
pub const CLSE: u32 = name(b"CLSE");

/// The version from which on nobody looks at the sums any more, and the one of the step to TLS.
pub const VERSION: u32 = 0x0100_0001;
pub const STLS_VERSION: u32 = 0x0100_0000;
/// The most a message's body may hold.
pub const MOST: usize = 1 << 20;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Message {
    pub what: u32,
    pub a: u32,
    pub b: u32,
    pub body: Vec<u8>,
}

impl Message {
    pub fn new(what: u32, a: u32, b: u32, body: impl Into<Vec<u8>>) -> Self {
        Self {
            what,
            a,
            b,
            body: body.into(),
        }
    }

    pub fn write(&self, to: &mut impl Write) -> io::Result<()> {
        // (the first message goes out before the versions are agreed on: its sum has to be right)
        let sum = self.body.iter().fold(0u32, |s, b| s.wrapping_add(*b as u32));
        let mut all = Vec::with_capacity(24 + self.body.len());
        for n in [self.what, self.a, self.b, self.body.len() as u32, sum, !self.what] {
            all.extend(n.to_le_bytes());
        }
        all.extend(&self.body);
        to.write_all(&all)?;
        to.flush()
    }

    pub fn read(from: &mut impl Read) -> io::Result<Self> {
        let mut head = [0; 24];
        from.read_exact(&mut head)?;
        let n = |i: usize| u32::from_le_bytes([head[i], head[i + 1], head[i + 2], head[i + 3]]);
        let [what, a, b, len, _, not] = [n(0), n(4), n(8), n(12), n(16), n(20)];
        if not != !what || len as usize > MOST {
            return Err(io::ErrorKind::InvalidData.into());
        }
        let mut body = vec![0; len as usize];
        from.read_exact(&mut body)?;
        Ok(Self { what, a, b, body })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_message_is_its_head_and_its_body() {
        let m = Message::new(OPEN, 1, 0, &b"exec:x\0"[..]);
        let mut b = Vec::new();
        m.write(&mut b).unwrap();
        let sum = b"exec:x".iter().map(|b| *b as u32).sum::<u32>() as u8;
        assert_eq!(b[..16], *b"OPEN\x01\0\0\0\0\0\0\0\x07\0\0\0");
        assert_eq!(b[16], sum);
        assert_eq!(b[20..24], [!b'O', !b'P', !b'E', !b'N']);
        assert_eq!(Message::read(&mut &b[..]).unwrap(), m);
        b[20] ^= 1;
        assert!(Message::read(&mut &b[..]).is_err());
    }

    #[test]
    fn a_body_longer_than_any_is_not_waited_for() {
        let mut b = Vec::new();
        Message::new(WRTE, 1, 1, vec![]).write(&mut b).unwrap();
        b[15] = 0x7F;
        assert_eq!(
            Message::read(&mut &b[..]).unwrap_err().kind(),
            io::ErrorKind::InvalidData
        );
    }
}
