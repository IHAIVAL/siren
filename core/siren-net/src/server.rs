//! An encrypted connection to a server of the user's own (docs/NETWORK_SOURCES_PLAN.md 7), for the protocols [`crate::send`]
//! does not speak (WebDAV, FTPS). Without a pin its certificate must be one the phone trusts and be made out to the host, as
//! everywhere else in the app. A home server usually has a certificate of its own making: it is refused
//! ([`TlsError::Cert`], with its fingerprint), and the user may then say "이 서버만 신뢰". The fingerprint is the pin, and from
//! then on this server, and no other connection of the app, must show exactly that certificate.
//!
//! TLS 1.2 or newer.

use std::io::{self, Read, Write};
use std::net::{TcpStream, ToSocketAddrs};
use std::sync::Arc;
use std::time::Duration;
use std::{error, fmt};

use ring::digest;
use rustls::client::Resumption;
use rustls::client::danger::{HandshakeSignatureValid, ServerCertVerified, ServerCertVerifier};
use rustls::crypto::WebPkiSupportedAlgorithms;
use rustls::pki_types::{CertificateDer, ServerName, UnixTime};
use rustls::version::{TLS12, TLS13};
use rustls::{
    CertificateError, ClientConfig, ClientConnection, DigitallySignedStruct, Error, OtherError, SignatureScheme,
    StreamOwned, SupportedProtocolVersion,
};

use crate::Trust;
use crate::trust::Asked;
use crate::wire::provider;

const CONNECT: Duration = Duration::from_secs(8);
const READ: Duration = Duration::from_secs(30);

/// A connection to `host`:`port`, with the times of the app's servers. `host`: an IPv6 address may be in [].
pub fn connect(host: &str, port: u16) -> io::Result<TcpStream> {
    let mut last = io::Error::from(io::ErrorKind::NotFound);
    for a in (host.trim_matches(['[', ']']), port).to_socket_addrs()? {
        match TcpStream::connect_timeout(&a, CONNECT) {
            Ok(s) => {
                s.set_read_timeout(Some(READ))?;
                s.set_write_timeout(Some(READ))?;
                s.set_nodelay(true)?;
                return Ok(s);
            }
            Err(e) => last = e,
        }
    }
    Err(last)
}

/// Whether anything answers at `host`:`port` within `within`.
pub fn answers(host: &str, port: u16, within: Duration) -> bool {
    let Ok(all) = (host.trim_matches(['[', ']']), port).to_socket_addrs() else {
        return false;
    };
    all.into_iter().any(|a| TcpStream::connect_timeout(&a, within).is_ok())
}

#[derive(Debug)]
pub enum TlsError {
    /// Its certificate is none the phone trusts, or is made out to another name; `changed`: it is not the pinned one.
    /// `print`: its fingerprint.
    Cert {
        print: String,
        changed: bool,
    },
    /// It does not speak TLS the way it was asked to.
    No(String),
    Io(io::Error),
}

/// The fingerprint of a certificate: SHA-256 of all of it, in small hexadecimal digits.
pub fn fingerprint(der: &[u8]) -> String {
    let d = digest::digest(&digest::SHA256, der);
    d.as_ref().iter().map(|b| format!("{b:02x}")).collect()
}

/// Which versions of TLS are offered.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Versions {
    Both,
    /// (the one in which a session may be gone on with many times: an FTP server's data connections)
    Old,
    New,
}

/// How to speak TLS with one server. Later connections go on with an earlier one's session.
pub struct ServerTls {
    config: Arc<ClientConfig>,
    name: ServerName<'static>,
}

impl ServerTls {
    /// `pin`: the certificate's fingerprint, "" for one the phone must trust.
    pub fn new(host: &str, pin: &str, versions: Versions) -> Result<ServerTls, TlsError> {
        Self::judged(host, pin, versions, crate::wire::trust())
    }

    /// As [`ServerTls::new`], the phone's word given by `trust` (none: the computer's own check).
    pub fn judged(
        host: &str,
        pin: &str,
        versions: Versions,
        trust: Option<Arc<dyn Trust>>,
    ) -> Result<ServerTls, TlsError> {
        let ring = Arc::new(provider());
        let host = host.trim_matches(['[', ']']);
        let name = ServerName::try_from(host.to_owned());
        let algorithms = ring.signature_verification_algorithms;
        let normal: Option<Arc<dyn ServerCertVerifier>> = match trust {
            // (a name that is none is nobody's, whatever the certificate says)
            _ if !pin.is_empty() || name.is_err() => None,
            Some(trust) => Some(Arc::new(Asked { trust, algorithms })),
            None => system(&ring)?,
        };
        let offered: &[&SupportedProtocolVersion] = match versions {
            Versions::Both => &[&TLS13, &TLS12],
            Versions::Old => &[&TLS12],
            Versions::New => &[&TLS13],
        };
        let mut config = ClientConfig::builder_with_provider(ring)
            .with_protocol_versions(offered)
            .map_err(|e| TlsError::No(e.to_string()))?
            .dangerous()
            .with_custom_certificate_verifier(Arc::new(Own {
                pin: pin.to_ascii_lowercase(),
                normal,
                algorithms,
            }))
            .with_no_client_auth();
        // (its own: an FTP server must see this very control connection's session on the data connections)
        config.resumption = Resumption::in_memory_sessions(8);
        Ok(ServerTls {
            config: Arc::new(config),
            name: name.unwrap_or_else(|_| ServerName::try_from("name.invalid").expect("a name")),
        })
    }

    /// `plain` with TLS on it, the handshake done.
    pub fn wrap(&self, plain: TcpStream) -> Result<Stream, TlsError> {
        let mut plain = plain;
        let mut c =
            ClientConnection::new(self.config.clone(), self.name.clone()).map_err(|e| TlsError::No(e.to_string()))?;
        while c.is_handshaking() {
            if let Err(e) = c.complete_io(&mut plain) {
                return Err(match refused(&e) {
                    Some(r) => TlsError::Cert {
                        print: r.print.clone(),
                        changed: r.changed,
                    },
                    None if matches!(e.kind(), io::ErrorKind::TimedOut | io::ErrorKind::WouldBlock) => TlsError::Io(e),
                    None => TlsError::No(e.to_string()),
                });
            }
        }
        Ok(Stream::Tls(Box::new(StreamOwned::new(c, plain))))
    }
}

fn refused(e: &io::Error) -> Option<&Refused> {
    match e.get_ref()?.downcast_ref::<Error>()? {
        Error::InvalidCertificate(CertificateError::Other(o)) => o.0.downcast_ref::<Refused>(),
        _ => None,
    }
}

#[cfg(target_os = "android")]
fn system(_: &Arc<rustls::crypto::CryptoProvider>) -> Result<Option<Arc<dyn ServerCertVerifier>>, TlsError> {
    // (nobody to judge it: only a pinned certificate will do)
    Ok(None)
}

#[cfg(not(target_os = "android"))]
fn system(ring: &Arc<rustls::crypto::CryptoProvider>) -> Result<Option<Arc<dyn ServerCertVerifier>>, TlsError> {
    let v = rustls_platform_verifier::Verifier::new(ring.clone()).map_err(|e| TlsError::No(e.to_string()))?;
    Ok(Some(Arc::new(v)))
}

#[derive(Debug)]
struct Refused {
    print: String,
    changed: bool,
}

impl fmt::Display for Refused {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str("the server's certificate is not trusted")
    }
}

impl error::Error for Refused {}

/// Believes the pinned certificate and no other; without a pin, what `normal` believes.
#[derive(Debug)]
struct Own {
    pin: String,
    normal: Option<Arc<dyn ServerCertVerifier>>,
    algorithms: WebPkiSupportedAlgorithms,
}

impl ServerCertVerifier for Own {
    fn verify_server_cert(
        &self,
        end_entity: &CertificateDer<'_>,
        intermediates: &[CertificateDer<'_>],
        server_name: &ServerName<'_>,
        ocsp_response: &[u8],
        now: UnixTime,
    ) -> Result<ServerCertVerified, Error> {
        let print = fingerprint(end_entity);
        let fine = if self.pin.is_empty() {
            self.normal.as_ref().is_some_and(|n| {
                n.verify_server_cert(end_entity, intermediates, server_name, ocsp_response, now)
                    .is_ok()
            })
        } else {
            print == self.pin
        };
        if fine {
            return Ok(ServerCertVerified::assertion());
        }
        let changed = !self.pin.is_empty();
        Err(Error::InvalidCertificate(CertificateError::Other(OtherError(
            Arc::new(Refused { print, changed }),
        ))))
    }

    fn verify_tls12_signature(
        &self,
        message: &[u8],
        cert: &CertificateDer<'_>,
        dss: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, Error> {
        self.signed(message, cert, dss)
    }

    fn verify_tls13_signature(
        &self,
        message: &[u8],
        cert: &CertificateDer<'_>,
        dss: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, Error> {
        // (TLS 1.3 knows no PKCS#1 and no SHA-1 signature here)
        if matches!(
            dss.scheme,
            SignatureScheme::RSA_PKCS1_SHA1
                | SignatureScheme::RSA_PKCS1_SHA256
                | SignatureScheme::RSA_PKCS1_SHA384
                | SignatureScheme::RSA_PKCS1_SHA512
                | SignatureScheme::ECDSA_SHA1_Legacy
        ) {
            return Err(Error::InvalidCertificate(CertificateError::BadSignature));
        }
        self.signed(message, cert, dss)
    }

    fn supported_verify_schemes(&self) -> Vec<SignatureScheme> {
        self.algorithms.supported_schemes()
    }
}

impl Own {
    /// That the server holds the certificate's key. rustls' own check of it wants a certificate of today's kind (X.509 v3);
    /// one a home server made for itself is often an older one, so the key is taken out of it here.
    fn signed(
        &self,
        message: &[u8],
        cert: &CertificateDer<'_>,
        dss: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, Error> {
        let bad = Error::InvalidCertificate(CertificateError::BadSignature);
        let (kind, key) = key_of(cert).ok_or(Error::InvalidCertificate(CertificateError::BadEncoding))?;
        let known = self
            .algorithms
            .mapping
            .iter()
            .find(|m| m.0 == dss.scheme)
            .map(|m| m.1)
            .unwrap_or_default();
        let good = known.iter().any(|a| {
            a.public_key_alg_id().as_ref() == kind && a.verify_signature(key, message, dss.signature()).is_ok()
        });
        if good {
            Ok(HandshakeSignatureValid::assertion())
        } else {
            Err(bad)
        }
    }
}

/// A certificate's public key: what kind it is (the contents of its AlgorithmIdentifier) and its bytes.
fn key_of(cert: &[u8]) -> Option<(&[u8], &[u8])> {
    const SEQUENCE: u8 = 0x30;
    let (_, whole, _) = der(cert)?;
    let (_, mut rest, _) = der(whole)?;
    // (the version, which the oldest kind has not)
    if rest.first() == Some(&0xA0) {
        rest = der(rest)?.2;
    }
    // serial number, signature, issuer, validity, subject
    for _ in 0..5 {
        rest = der(rest)?.2;
    }
    let (tag, spki, _) = der(rest)?;
    let (kind_tag, kind, rest) = der(spki)?;
    let (bits_tag, bits, _) = der(rest)?;
    if tag != SEQUENCE || kind_tag != SEQUENCE || bits_tag != 0x03 || bits.first() != Some(&0) {
        return None;
    }
    Some((kind, &bits[1..]))
}

/// The first value of `b`: its tag, its contents, and what comes after it.
fn der(b: &[u8]) -> Option<(u8, &[u8], &[u8])> {
    let (tag, len) = (*b.first()?, *b.get(1)?);
    let (len, at) = if len < 0x80 {
        (len as usize, 2)
    } else {
        let n = (len & 0x7F) as usize;
        if n == 0 || n > 3 {
            return None;
        }
        let len = b.get(2..2 + n)?.iter().fold(0, |l, b| l << 8 | *b as usize);
        (len, 2 + n)
    };
    Some((tag, b.get(at..at + len)?, &b[at + len..]))
}

/// A connection to a server, with TLS or without.
pub enum Stream {
    Plain(TcpStream),
    Tls(Box<StreamOwned<ClientConnection, TcpStream>>),
}

impl Stream {
    pub fn socket(&self) -> &TcpStream {
        match self {
            Stream::Plain(s) => s,
            Stream::Tls(s) => &s.sock,
        }
    }
}

impl Read for Stream {
    fn read(&mut self, buf: &mut [u8]) -> io::Result<usize> {
        match self {
            Stream::Plain(s) => s.read(buf),
            Stream::Tls(s) => match s.read(buf) {
                // (many a server ends a file without TLS' own goodbye; whether it was all is told by its length or by the
                // server's word on it)
                Err(e) if e.kind() == io::ErrorKind::UnexpectedEof => Ok(0),
                r => r,
            },
        }
    }
}

impl Write for Stream {
    fn write(&mut self, buf: &[u8]) -> io::Result<usize> {
        match self {
            Stream::Plain(s) => s.write(buf),
            Stream::Tls(s) => s.write(buf),
        }
    }

    fn flush(&mut self) -> io::Result<()> {
        match self {
            Stream::Plain(s) => s.flush(),
            Stream::Tls(s) => s.flush(),
        }
    }
}

impl Drop for Stream {
    fn drop(&mut self) {
        if let Stream::Tls(s) = self {
            s.conn.send_close_notify();
            let _ = s.sock.set_write_timeout(Some(Duration::from_millis(200)));
            while s.conn.wants_write() && s.conn.write_tls(&mut s.sock).is_ok_and(|n| n > 0) {}
        }
    }
}

#[cfg(test)]
mod tests;
