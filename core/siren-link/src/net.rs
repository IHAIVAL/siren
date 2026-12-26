//! The group on the same Wi-Fi: a Siren listens on a port it announces by name (the shell does that, with the system's own
//! service discovery), and of two that do the one with the lower id dials. One that opens no port dials every other. Every
//! frame is 4 bytes of length and as many bytes. Reading and writing have threads of their own.

use crate::hub::Way;
use crate::wire::valid_id;
use std::collections::HashMap;
use std::io::{self, BufReader, Read, Write};
use std::net::{Ipv4Addr, Ipv6Addr, Shutdown, SocketAddr, TcpListener, TcpStream};
use std::sync::atomic::{AtomicBool, Ordering::*};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError, mpsc};
use std::thread;
use std::time::Duration;

const MAX_FRAME: usize = 1 << 20;
const CONNECT: Duration = Duration::from_secs(6);
const FIRST: Duration = Duration::from_secs(10);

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
    listener: TcpListener,
    pub port: u16,
    shut: AtomicBool,
}

impl Door {
    pub fn open() -> io::Result<Arc<Self>> {
        // (one socket for both kinds of address, except on Windows)
        let both = if cfg!(windows) {
            Err(io::ErrorKind::Unsupported.into())
        } else {
            TcpListener::bind((Ipv6Addr::UNSPECIFIED, 0))
        };
        let listener = both.or_else(|_| TcpListener::bind((Ipv4Addr::UNSPECIFIED, 0)))?;
        let port = listener.local_addr()?.port();
        Ok(Arc::new(Self {
            listener,
            port,
            shut: AtomicBool::new(false),
        }))
    }

    /// Waits for the next one who dials; None once it is shut.
    pub fn accept(&self) -> Option<TcpStream> {
        let (s, _) = self.listener.accept().ok()?;
        if self.shut.load(Acquire) {
            return None;
        }
        let _ = s.set_nodelay(true);
        Some(s)
    }

    pub fn shut(&self) {
        if !self.shut.swap(true, AcqRel) {
            // (nothing else wakes the thread that waits in it)
            let _ = TcpStream::connect_timeout(&(Ipv4Addr::LOCALHOST, self.port).into(), Duration::from_secs(1));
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
