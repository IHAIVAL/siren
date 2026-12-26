//! What every way of reaching a music server does (docs/NETWORK_SOURCES_PLAN.md 4.1): scanning, playing and the covers are
//! written once on top of it. Nothing is ever written to a server.

use std::fmt;
use std::io;

/// A file or folder on a server. [path] is relative to the server's root, "/"-separated, no leading slash; "" is the root.
/// [modified] is ms since 1970.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Entry {
    pub path: String,
    pub name: String,
    pub dir: bool,
    pub size: i64,
    pub modified: i64,
}

/// Why a server did not do what it was asked.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Kind {
    Unreachable,
    SignIn,
    NoShare,
    NoFolder,
    /// Its certificate is none the phone trusts, or is made out to another name.
    Cert,
    /// It shows another certificate than the one the user trusted.
    CertChanged,
    /// It has no encryption to offer (an FTP server; only the user may go on without).
    NoTls,
    /// Something answers, but it is no WebDAV server (or that address of it is none).
    NoDav,
    /// The server came from another of the user's devices, its password was never typed on this one.
    NoPassword,
    /// A folder that had songs is there and has none: its disk is most likely not connected.
    Emptied,
    Other,
    /// The connection broke, or the answer was none: nothing the server said about itself.
    Broken,
}

impl Kind {
    /// The word the app shows a sentence for.
    pub fn word(self) -> &'static str {
        match self {
            Kind::Unreachable => "unreachable",
            Kind::SignIn => "sign_in",
            Kind::NoShare => "no_share",
            Kind::NoFolder => "no_folder",
            Kind::Cert => "cert",
            Kind::CertChanged => "cert_changed",
            Kind::NoTls => "no_tls",
            Kind::NoDav => "no_dav",
            Kind::NoPassword => "no_password",
            Kind::Emptied => "emptied",
            Kind::Other | Kind::Broken => "other",
        }
    }

    /// The other way round; None: no such word.
    pub fn of(word: &str) -> Option<Kind> {
        use Kind::*;
        let all = [
            Unreachable,
            SignIn,
            NoShare,
            NoFolder,
            Cert,
            CertChanged,
            NoTls,
            NoDav,
            NoPassword,
            Emptied,
            Other,
        ];
        all.into_iter().find(|k| k.word() == word)
    }
}

#[derive(Clone, Debug, PartialEq)]
pub struct Failure {
    pub kind: Kind,
    pub why: String,
    /// The fingerprint of the certificate it was about.
    pub cert: Option<String>,
}

impl Failure {
    pub fn new(kind: Kind, why: impl Into<String>) -> Failure {
        Failure {
            kind,
            why: why.into(),
            cert: None,
        }
    }

    pub fn broken(why: impl Into<String>) -> Failure {
        Failure::new(Kind::Broken, why)
    }

    /// The account was turned away before, the server is not asked ([`Folder::refused`]).
    pub(super) fn refused() -> Failure {
        Failure::new(Kind::SignIn, "sign-in refused before")
    }

    /// The server's own word on it, not a broken connection.
    pub fn told(&self) -> bool {
        self.kind != Kind::Broken
    }
}

impl fmt::Display for Failure {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str(&self.why)
    }
}

impl std::error::Error for Failure {}

impl From<io::Error> for Failure {
    fn from(e: io::Error) -> Failure {
        Failure::broken(e.to_string())
    }
}

pub type Asked<T> = Result<T, Failure>;

/// A server's folder. It connects again by itself after a dropped connection.
pub trait Folder: Send + Sync {
    fn list(&self, dir: &str) -> Asked<Vec<Entry>>;

    /// None when it is not there.
    fn stat(&self, path: &str) -> Asked<Option<Entry>>;

    /// Bytes of [path] from [pos] on into [buf]: how many, 0 at the end. They may come back short.
    fn read(&self, path: &str, pos: i64, buf: &mut [u8]) -> Asked<usize>;

    /// Lets the connection go; the next call makes another (the phone changed networks).
    fn reset(&self) {}

    /// A file is read best in order, from one place on (FTP: every other place is a new connection).
    fn in_order(&self) -> bool {
        false
    }

    /// The server turned the account away: it is not asked again (many a NAS locks out who keeps trying), until the user
    /// types the password or scans, which opens the server anew.
    fn refused(&self) -> bool {
        false
    }

    /// No more is asked of it.
    fn close(&self) {}
}

/// Text in an encoding from before UTF-8: the likeliest of Korean and Japanese ones, None when it is whole in none. (The
/// phone knows their tables, so it is asked.)
pub trait OldText: Send + Sync {
    fn old(&self, bytes: &[u8]) -> Option<String>;
}

/// Text from files and servers that don't say how it is written: UTF-8 when it is whole UTF-8, UTF-16 by its mark, else the
/// likeliest old encoding, else each byte a letter.
pub fn decode(b: &[u8], old: &dyn OldText) -> String {
    let utf16 = |b: &[u8], unit: fn([u8; 2]) -> u16| {
        let units: Vec<u16> = b.as_chunks::<2>().0.iter().map(|c| unit(*c)).collect();
        String::from_utf16_lossy(&units)
    };
    match b {
        [0xEF, 0xBB, 0xBF, rest @ ..] => return String::from_utf8_lossy(rest).into_owned(),
        [0xFF, 0xFE, rest @ ..] => return utf16(rest, u16::from_le_bytes),
        [0xFE, 0xFF, rest @ ..] => return utf16(rest, u16::from_be_bytes),
        _ => {}
    }
    match std::str::from_utf8(b) {
        Ok(s) => s.to_owned(),
        Err(_) => old.old(b).unwrap_or_else(|| latin(b)),
    }
}

/// Each byte a letter (ISO-8859-1).
pub(super) fn latin(b: &[u8]) -> String {
    b.iter().map(|b| *b as char).collect()
}

/// A folder and a name in it, the way [Entry::path] is written.
pub fn join(dir: &str, name: &str) -> String {
    if dir.is_empty() {
        name.to_owned()
    } else {
        format!("{dir}/{name}")
    }
}

/// [path]'s folder ("" for the root).
pub fn parent(path: &str) -> &str {
    path.rfind('/').map_or("", |i| &path[..i])
}

pub fn last(path: &str) -> &str {
    path.rfind('/').map_or(path, |i| &path[i + 1..])
}

/// A file whole; None when it isn't there or bigger than [max].
pub fn read_all(fs: &dyn Folder, path: &str, max: i64) -> Asked<Option<Vec<u8>>> {
    let Some(e) = fs.stat(path)? else {
        return Ok(None);
    };
    if e.size <= 0 || e.size > max {
        return Ok(None);
    }
    let mut b = vec![0; e.size as usize];
    let got = fill(fs, path, 0, &mut b)?;
    Ok((got == b.len()).then_some(b))
}

/// Reads on until [b] is full or the file ends.
pub(super) fn fill(fs: &dyn Folder, path: &str, from: i64, b: &mut [u8]) -> Asked<usize> {
    let mut got = 0;
    while got < b.len() {
        match fs.read(path, from + got as i64, &mut b[got..])? {
            0 => break,
            n => got += n,
        }
    }
    Ok(got)
}

#[cfg(test)]
mod tests {
    use super::*;

    struct Old(Option<&'static str>);
    impl OldText for Old {
        fn old(&self, _: &[u8]) -> Option<String> {
            self.0.map(str::to_owned)
        }
    }

    #[test]
    fn text_says_how_it_is_written_or_the_phone_does() {
        let text = "가사 歌詞";
        let mark = |mark: [u8; 2], unit: fn(u16) -> [u8; 2]| {
            [mark.to_vec(), text.encode_utf16().flat_map(unit).collect()].concat()
        };
        let all = [
            text.as_bytes().to_vec(),
            [b"\xEF\xBB\xBF", text.as_bytes()].concat(),
            mark([0xFF, 0xFE], u16::to_le_bytes),
            mark([0xFE, 0xFF], u16::to_be_bytes),
        ];
        for b in all {
            assert_eq!(decode(&b, &Old(Some("not asked"))), text);
        }
        assert_eq!(decode(b"\xBE\xC6", &Old(Some("아"))), "아");
        assert_eq!(decode(b"\xBE\xC6", &Old(None)), "\u{BE}\u{C6}");
    }
}
