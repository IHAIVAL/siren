//! The group on the same Wi-Fi: a Siren listens on a port it announces by name (the shell does that, with the system's own
//! service discovery), and of two that do the one with the lower id dials. One that opens no port dials every other. Every
//! frame is 4 bytes of length and as many bytes. Reading and writing have threads of their own.

use crate::hub::Way;
use crate::wire::valid_id;
use std::collections::HashMap;
use std::io::{self, BufReader, Read, Write};
use std::net::{IpAddr, Ipv4Addr, Ipv6Addr, Shutdown, SocketAddr, TcpListener, TcpStream};
use std::sync::atomic::{AtomicBool, Ordering::*};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError, mpsc};
use std::thread;
use std::time::Duration;

const MAX_FRAME: usize = 1 << 20;
const CONNECT: Duration = Duration::from_secs(6);
const FIRST: Duration = Duration::from_secs(10);
/// Who dialled and has not said a word of the group yet: at most so many at once, and so many from one address, unless a
/// device of the group talks from there (it may ask for many songs' covers at once). More are hung up on.
const STRANGERS: usize = 16;
const STRANGERS_OF_ONE: usize = 4;

/// What brings frames to another device: the Wi-Fi's sockets ([`Lines`]), or a test's own way.
pub trait Carrier: Send + Sync {
    fn frame(&self, way: Way, frame: Vec<u8>);
    fn close(&self, way: Way);
}

/// The name a device of `group` is announced under.
pub fn service_name(group: &str, id: &str) -> String {
    format!("siren-{group}-{id}")
}

/// The device a service name of this group names; None for this device's own.
pub fn peer_id(name: &str, group: &str, my_id: &str) -> Option<String> {
    // (two devices of one name: the system adds " (2)")
    let n = name.split(' ').next()?;
    let id = n.strip_prefix("siren-")?.strip_prefix(group)?.strip_prefix('-')?;
    (valid_id(id) && id != my_id).then(|| id.to_owned())
}

pub fn dials(my_id: &str, other: &str) -> bool {
    my_id < other
}

pub(crate) fn dial(to: SocketAddr) -> io::Result<TcpStream> {
    let s = TcpStream::connect_timeout(&to, CONNECT)?;
    s.set_nodelay(true)?;
    Ok(s)
}

/// A port others can dial, until it is shut.
pub(crate) struct Door {
    /// Held while it is waited at; none once it is shut.
    listener: Mutex<Option<TcpListener>>,
    pub port: u16,
    shut: AtomicBool,
    came: Arc<Mutex<Came>>,
}

/// How many of each address are let in now.
#[derive(Default)]
struct Came {
    strangers: HashMap<IpAddr, usize>,
    known: HashMap<IpAddr, usize>,
}

impl Came {
    fn has_room(&self, from: &IpAddr) -> bool {
        let of_one = self.strangers.get(from).copied().unwrap_or(0);
        self.strangers.values().sum::<usize>() < STRANGERS
            && (of_one < STRANGERS_OF_ONE || self.known.contains_key(from))
    }
}

/// One that is let in, for as long as this is kept: a stranger until [`Guest::known`].
pub(crate) struct Guest {
    from: IpAddr,
    known: bool,
    came: Arc<Mutex<Came>>,
}

impl Guest {
    /// None: there are enough of them.
    fn let_in(came: &Arc<Mutex<Came>>, from: IpAddr) -> Option<Self> {
        // (an IPv4 address reaches a socket for both kinds as an IPv6 one)
        let from = from.to_canonical();
        let mut c = came.lock().unwrap_or_else(PoisonError::into_inner);
        c.has_room(&from).then(|| *c.strangers.entry(from).or_default() += 1)?;
        Some(Self {
            from,
            known: false,
            came: came.clone(),
        })
    }

    pub fn from(&self) -> IpAddr {
        self.from
    }

    /// It is a device of the group.
    pub fn known(&mut self) {
        if !self.known {
            self.leave();
            self.known = true;
            let mut c = self.came.lock().unwrap_or_else(PoisonError::into_inner);
            *c.known.entry(self.from).or_default() += 1;
        }
    }

    fn leave(&self) {
        let mut c = self.came.lock().unwrap_or_else(PoisonError::into_inner);
        let all = if self.known { &mut c.known } else { &mut c.strangers };
        if let Some(n) = all.get_mut(&self.from) {
            *n -= 1;
            if *n == 0 {
                all.remove(&self.from);
            }
        }
    }
}

impl Drop for Guest {
    fn drop(&mut self) {
        self.leave();
    }
}

impl Door {
    /// At `port` when that is free, so that who knows where it was finds it there again; 0: anywhere.
    pub fn open(port: u16) -> io::Result<Arc<Self>> {
        // (one socket for both kinds of address, except on Windows)
        let at = |port| {
            let both = if cfg!(windows) {
                Err(io::ErrorKind::Unsupported.into())
            } else {
                TcpListener::bind((Ipv6Addr::UNSPECIFIED, port))
            };
            both.or_else(|_| TcpListener::bind((Ipv4Addr::UNSPECIFIED, port)))
        };
        let listener = at(port).or_else(|_| at(0))?;
        let port = listener.local_addr()?.port();
        Ok(Arc::new(Self {
            listener: Mutex::new(Some(listener)),
            port,
            shut: AtomicBool::new(false),
            came: Arc::default(),
        }))
    }

    /// Waits for the next one who dials; None once it is shut.
    pub fn accept(&self) -> Option<(TcpStream, Guest)> {
        let held = self.listener();
        let listener = held.as_ref()?;
        loop {
            let (s, from) = listener.accept().ok()?;
            if self.shut.load(Acquire) {
                return None;
            }
            if let Some(g) = Guest::let_in(&self.came, from.ip()) {
                let _ = s.set_nodelay(true);
                return Some((s, g));
            }
        }
    }

    fn listener(&self) -> MutexGuard<'_, Option<TcpListener>> {
        self.listener.lock().unwrap_or_else(PoisonError::into_inner)
    }

    /// The port is free again when this returns.
    pub fn shut(&self) {
        if !self.shut.swap(true, AcqRel) {
            // (nothing else wakes the thread that waits in it; not woken, it is not waited for either)
            let here = (Ipv4Addr::LOCALHOST, self.port).into();
            if TcpStream::connect_timeout(&here, Duration::from_secs(1)).is_ok() {
                *self.listener() = None;
            }
        }
    }
}

/// The first four bytes one who dialled sends, which tell a talk ([`Lines`]) from a [`crate::lane`]. It says something at
/// once, whichever it is.
pub(crate) fn begun(s: &TcpStream) -> io::Result<[u8; 4]> {
    let mut b = [0; 4];
    s.set_read_timeout(Some(FIRST))?;
    let mut from = s;
    from.read_exact(&mut b)?;
    s.set_read_timeout(None)?;
    Ok(b)
}

/// What a line says, on its own thread.
pub(crate) enum Said {
    Frame(Vec<u8>),
    Closed,
}

struct Line {
    stream: TcpStream,
    /// The writer ends when this goes.
    out: mpsc::Sender<Vec<u8>>,
}

/// The open connections.
#[derive(Default)]
pub(crate) struct Lines(Mutex<HashMap<Way, Line>>);

impl Lines {
    fn all(&self) -> MutexGuard<'_, HashMap<Way, Line>> {
        self.0.lock().unwrap_or_else(PoisonError::into_inner)
    }

    /// `stream` is way `way` now; `say` is told what comes on it, `Closed` last. `begun`: what was read of it already.
    pub fn open(
        &self,
        way: Way,
        stream: TcpStream,
        begun: Vec<u8>,
        say: impl Fn(Said) + Send + 'static,
    ) -> io::Result<()> {
        let (mut write, read) = (stream.try_clone()?, stream.try_clone()?);
        let (out, frames) = mpsc::channel::<Vec<u8>>();
        thread::Builder::new().name("siren-link-write".into()).spawn(move || {
            for f in frames {
                let whole = [&(f.len() as u32).to_be_bytes()[..], &f].concat();
                if write.write_all(&whole).is_err() {
                    break;
                }
            }
            let _ = write.shutdown(Shutdown::Both);
        })?;
        thread::Builder::new().name("siren-link-read".into()).spawn(move || {
            let mut read = BufReader::new(io::Cursor::new(begun).chain(read));
            while let Ok(f) = next_frame(&mut read) {
                say(Said::Frame(f));
            }
            say(Said::Closed);
        })?;
        self.all().insert(way, Line { stream, out });
        Ok(())
    }
}

fn next_frame(read: &mut impl Read) -> io::Result<Vec<u8>> {
    let mut n = [0; 4];
    read.read_exact(&mut n)?;
    let n = u32::from_be_bytes(n) as usize;
    if n == 0 || n > MAX_FRAME {
        return Err(io::ErrorKind::InvalidData.into());
    }
    let mut f = vec![0; n];
    read.read_exact(&mut f)?;
    Ok(f)
}

impl Carrier for Lines {
    fn frame(&self, way: Way, frame: Vec<u8>) {
        if let Some(l) = self.all().get(&way) {
            let _ = l.out.send(frame);
        }
    }

    fn close(&self, way: Way) {
        if let Some(l) = self.all().remove(&way) {
            let _ = l.stream.shutdown(Shutdown::Both);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// User's spec 01-02 §8.4.
    /// The link switched off and on again: who knows the address finds it there.
    #[test]
    fn a_door_that_is_shut_gives_its_port_back_at_once() {
        for _ in 0..200 {
            let d = Door::open(0).unwrap();
            let waits = d.clone();
            let t = thread::spawn(move || while waits.accept().is_some() {});
            thread::yield_now();
            d.shut();
            assert_eq!(Door::open(d.port).unwrap().port, d.port);
            t.join().unwrap();
        }
    }

    #[test]
    fn the_door_takes_sixteen_strangers_and_no_more() {
        let came = Arc::default();
        let of = |n: u8| Guest::let_in(&came, Ipv4Addr::new(192, 168, 0, n).into());
        let mut inside: Vec<Guest> = Vec::new();
        for n in 1..=4 {
            for _ in 0..4 {
                inside.push(of(n).expect("one of sixteen"));
            }
            assert!(of(n).is_none(), "a fifth of one address");
        }
        assert!(of(9).is_none(), "the seventeenth");
        // one of them is a device of the group: it takes no stranger's place, and may come as often as it likes
        inside[0].known();
        inside.push(of(1).expect("there is room again"));
        assert!(of(1).is_none() && of(9).is_none());
        inside.truncate(8);
        inside.extend((0..9).map(|_| of(1).expect("a known address")));
        assert!(of(1).is_none() && of(9).is_none(), "sixteen in all, known or not");
        inside.clear();
        let c = came.lock().unwrap();
        assert!(c.strangers.is_empty() && c.known.is_empty());
    }

    #[test]
    fn who_is_too_many_is_hung_up_on_and_the_next_one_is_let_in() {
        let door = Door::open(0).unwrap();
        let at = SocketAddr::from((Ipv4Addr::LOCALHOST, door.port));
        let calls = || TcpStream::connect_timeout(&at, CONNECT).unwrap();
        let mut theirs: Vec<TcpStream> = (0..STRANGERS_OF_ONE).map(|_| calls()).collect();
        let mut ours: Vec<_> = theirs.iter().map(|_| door.accept().unwrap()).collect();
        let waits = thread::spawn({
            let door = door.clone();
            move || door.accept().is_some()
        });
        let mut fifth = calls();
        fifth.set_read_timeout(Some(CONNECT)).unwrap();
        assert!(matches!(fifth.read(&mut [0]), Ok(0) | Err(_)) && !waits.is_finished());
        // (one of them goes)
        theirs.pop();
        ours.pop();
        theirs.push(calls());
        assert!(waits.join().unwrap());
    }
}
