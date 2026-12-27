//! The user's own sign-ins from one of their Sirens to another (docs/ACCOUNT_HANDOVER_PLAN.md): in one piece, by a six-digit
//! code shown on the device that gives them and typed on the one that takes them. Both are in the group already, but a word of
//! the group could be any of its devices', under any name; the code proves that these two are the ones the person holds.
//!
//! The way is pairing's ([`crate::pair`]) under words of its own, so neither can be taken for the other. The piece is sealed with
//! the key made for this one exchange: the group's key, should it come out some day, opens no recorded one.
//!
//! What is in the piece is the app's: the core neither reads nor keeps it.

use crate::pair::{Failed, Kind, host_of, join_of};
use std::io::{Read, Write};

/// The most a piece may have.
pub const MAX: usize = 64 * 1024;

const SIGN_INS: Kind = Kind {
    magic: b"SLA1",
    commit: b"siren-acct-v1 commit ",
    key: "siren-acct-v1 key",
    proof: b"siren-acct-v1 joiner",
    secret: b"siren-acct-v1 secret",
    size: 1..=MAX,
};

/// The device showing `code`: comes back once the other side proved that it has the same code, and `piece` is on its way there.
pub fn give(way: &mut (impl Read + Write), code: &str, piece: &[u8]) -> Result<(), Failed> {
    host_of(&SIGN_INS, way, code, piece)
}

/// The device `code` was typed on: the piece.
pub fn take(way: &mut (impl Read + Write), code: &str) -> Result<Wiped, Failed> {
    join_of(&SIGN_INS, way, code).map(Wiped)
}

/// Bytes that are written over once they are of no more use. Says nothing of them when it is written out.
pub struct Wiped(Vec<u8>);

impl Wiped {
    pub fn new(b: Vec<u8>) -> Self {
        Self(b)
    }

    pub fn bytes(&self) -> &[u8] {
        &self.0
    }
}

impl Drop for Wiped {
    fn drop(&mut self) {
        self.0.fill(0);
        // (or the compiler leaves out what nobody reads)
        std::hint::black_box(&self.0);
    }
}

impl std::fmt::Debug for Wiped {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        write!(f, "{} bytes", self.0.len())
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::pair;
    use std::io;
    use std::sync::mpsc::{Receiver, Sender, channel};
    use std::sync::{Arc, Mutex};
    use std::thread;

    /// Something done to what is written.
    type Change = fn(&mut Vec<u8>);

    /// One end of a way in this process; `heard` keeps all that came out of it, and `change` may do something to the n-th
    /// thing written.
    struct End {
        to: Sender<Vec<u8>>,
        from: Receiver<Vec<u8>>,
        rest: Vec<u8>,
        said: Arc<Mutex<Vec<Vec<u8>>>>,
        change: Option<(usize, Change)>,
    }

    impl Read for End {
        fn read(&mut self, b: &mut [u8]) -> io::Result<usize> {
            if self.rest.is_empty() {
                self.rest = self.from.recv().map_err(|_| io::ErrorKind::UnexpectedEof)?;
            }
            let n = b.len().min(self.rest.len());
            b[..n].copy_from_slice(&self.rest[..n]);
            self.rest.drain(..n);
            Ok(n)
        }
    }

    impl Write for End {
        fn write(&mut self, b: &[u8]) -> io::Result<usize> {
            let mut m = b.to_vec();
            let mut said = self.said.lock().unwrap();
            if let Some((_, change)) = self.change.filter(|(n, _)| *n == said.len()) {
                change(&mut m);
            }
            said.push(m.clone());
            let _ = self.to.send(m);
            Ok(b.len())
        }
        fn flush(&mut self) -> io::Result<()> {
            Ok(())
        }
    }

    fn ends() -> (End, End) {
        let ((a, b), (c, d)) = (channel(), channel());
        let end = |to, from| End {
            to,
            from,
            rest: Vec::new(),
            said: Arc::default(),
            change: None,
        };
        (end(a, d), end(c, b))
    }

    type Went = (Result<(), Failed>, Result<Vec<u8>, Failed>);

    fn go(mut a: End, mut b: End, shown: &'static str, typed: &'static str, piece: &[u8]) -> Went {
        let piece = piece.to_vec();
        let gives = thread::spawn(move || give(&mut a, shown, &piece));
        let took = take(&mut b, typed).map(|p| p.bytes().to_vec());
        drop(b);
        (gives.join().unwrap(), took)
    }

    #[test]
    fn the_piece_goes_over_whole_by_the_same_code_only() {
        for n in [1, 700, MAX] {
            let piece: Vec<u8> = (0..n).map(|i| i as u8).collect();
            let (a, b) = ends();
            assert_eq!(go(a, b, "123456", "123456", &piece), (Ok(()), Ok(piece)));
        }
        for typed in ["123457", "023456", "000000"] {
            let (a, b) = ends();
            let said = a.said.clone();
            let (gave, took) = go(a, b, "123456", typed, b"MARK");
            assert!(gave.is_err() && took.is_err(), "{typed}");
            // (the piece did not even leave, sealed or not: hello, and two words for each bit until the wrong one)
            assert!(said.lock().unwrap().len() < 1 + 2 * 20, "{typed}");
        }
    }

    #[test]
    fn nothing_or_too_much_is_no_piece() {
        for n in [0, MAX + 1] {
            let (a, b) = ends();
            let (gave, took) = go(a, b, "123456", "123456", &vec![7; n]);
            assert!(gave.is_err() && took.is_err());
        }
    }

    #[test]
    fn a_pairing_and_this_are_never_taken_for_each_other() {
        let (mut a, mut b) = ends();
        let gives = thread::spawn(move || give(&mut a, "123456", &[7; 32]).is_ok());
        assert!(pair::join(&mut b, "123456").is_err());
        drop(b);
        assert!(!gives.join().unwrap());

        let (mut a, mut b) = ends();
        let hosts = thread::spawn(move || pair::host(&mut a, "123456", &[7; 32]).is_ok());
        assert!(take(&mut b, "123456").is_err());
        drop(b);
        assert!(!hosts.join().unwrap());
    }

    #[test]
    fn nothing_of_it_can_be_changed_on_its_way() {
        // (each of the giving side's words: hello, forty for the bits, the piece)
        for n in [0, 1, 2, 20, 40, 41] {
            let (mut a, b) = ends();
            a.change = Some((n, |m| *m.last_mut().unwrap() ^= 1));
            let (_, took) = go(a, b, "123456", "123456", b"MARK");
            assert!(took.is_err(), "word {n}");
        }
    }

    #[test]
    fn a_recorded_exchange_opens_nothing() {
        let (a, b) = ends();
        let (said, answers) = (a.said.clone(), b.said.clone());
        assert!(go(a, b, "123456", "123456", b"MARK-of-a-token").1.is_ok());
        let said = std::mem::take(&mut *said.lock().unwrap());
        assert!(!said.concat().windows(4).any(|w| w == b"MARK"));

        // played to a device that takes by the same code
        let (a, mut b) = ends();
        said.iter().for_each(|m| a.to.send(m.clone()).unwrap());
        assert!(take(&mut b, "123456").is_err());
        // and the other side of it to one that gives by the same code
        let (mut a, b) = ends();
        let first = a.said.clone();
        answers
            .lock()
            .unwrap()
            .iter()
            .for_each(|m| b.to.send(m.clone()).unwrap());
        drop(b.to);
        assert!(give(&mut a, "123456", b"MARK").is_err());
        assert!(first.lock().unwrap().len() < 42);
    }

    #[test]
    fn a_piece_is_never_written_out() {
        assert_eq!(format!("{:?}", Wiped::new(b"MARK".to_vec())), "4 bytes");
    }
}
