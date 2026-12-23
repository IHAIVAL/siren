//! A made-up watch: the other side of the pairing and of the connection, as Android's adbd has them, with rustls for its
//! TLS. Android's own `adb` pairs with it and talks to it (examples/made-up-watch.rs), so what it says is what a watch says.
//!
//! phone.pk8 and watch.pk8 are made up for it (openssl genpkey) and open nothing.
#![allow(dead_code)]

use ring::rand::SystemRandom;
use ring::rsa::PublicKeyComponents;
use ring::signature::{RSA_PKCS1_SHA256, RSA_PSS_SHA256, RsaKeyPair};
use rustls::crypto::{CryptoProvider, verify_tls13_signature};
use rustls::pki_types::{CertificateDer, PrivatePkcs8KeyDer, UnixTime};
use rustls::server::danger::{ClientCertVerified, ClientCertVerifier};
use rustls::{
    CertificateError, DigitallySignedStruct, DistinguishedName, Error, ServerConfig, ServerConnection, SignatureScheme,
    StreamOwned,
};
use siren_adb::{Key, Message, Side};
use std::collections::HashMap;
use std::io;
use std::net::{IpAddr, Ipv4Addr, SocketAddr, TcpListener, TcpStream};
use std::sync::{Arc, Mutex};
use std::thread;

pub const PACKAGE: &str = "io.github.ihaival.siren.next";
/// The name it gives itself and is announced under.
pub const GUID: &str = "adb-R5MADEUP-x7Qw2e";

// ---------------------------------------------------------------- a key and what is made of it

pub struct TestKey(RsaKeyPair, Vec<u8>);

impl TestKey {
    pub fn phone() -> Self {
        Self::of(include_bytes!("phone.pk8"))
    }
    pub fn watch() -> Self {
        Self::of(include_bytes!("watch.pk8"))
    }
    fn of(pkcs8: &[u8]) -> Self {
        Self(RsaKeyPair::from_pkcs8(pkcs8).unwrap(), pkcs8.to_vec())
    }

    fn modulus(&self) -> Vec<u8> {
        PublicKeyComponents::<Vec<u8>>::from(self.0.public()).n
    }
}

/// One DER value.
fn v(tag: u8, parts: &[&[u8]]) -> Vec<u8> {
    let b = parts.concat();
    let mut out = vec![tag];
    match b.len() {
        n @ 0..0x80 => out.push(n as u8),
        n @ 0x80..0x100 => out.extend([0x81, n as u8]),
        n => out.extend([0x82, (n >> 8) as u8, n as u8]),
    }
    out.extend(b);
    out
}

impl Key for TestKey {
    /// Signed by itself, as Android's keystore and adb's own (x509_generator.cpp) are.
    fn certificate(&self) -> Vec<u8> {
        const RSA: &[u8] = &[0x06, 9, 0x2A, 0x86, 0x48, 0x86, 0xF7, 0x0D, 1, 1, 1, 5, 0];
        const RSA_SHA256: &[u8] = &[0x06, 9, 0x2A, 0x86, 0x48, 0x86, 0xF7, 0x0D, 1, 1, 11, 5, 0];
        const COMMON_NAME: &[u8] = &[0x06, 3, 0x55, 4, 3];
        const AUTHORITY: &[u8] = &[0x06, 3, 0x55, 0x1D, 19];
        const USAGE: &[u8] = &[0x06, 3, 0x55, 0x1D, 15];
        let name = v(0x30, &[&v(0x31, &[&v(0x30, &[COMMON_NAME, &v(0x0C, &[b"Adb"])])])]);
        let time = v(0x30, &[&v(0x17, &[b"200101000000Z"]), &v(0x18, &[b"21200101000000Z"])]);
        let kind = v(0x30, &[RSA_SHA256]);
        let numbers = v(0x30, &[&v(2, &[&[0], &self.modulus()]), &[2, 3, 1, 0, 1]]);
        let key = v(0x30, &[&v(0x30, &[RSA]), &v(3, &[&[0], &numbers])]);
        let yes = [1, 1, 0xFF];
        let authority = v(0x30, &[AUTHORITY, &yes, &v(4, &[&v(0x30, &[&yes])])]);
        let usage = v(0x30, &[USAGE, &yes, &v(4, &[&v(3, &[&[1, 0x86]])])]);
        let more = v(0xA3, &[&v(0x30, &[&authority, &usage])]);
        let said = v(
            0x30,
            &[&[0xA0, 3, 2, 1, 2], &[2, 1, 1], &kind, &name, &time, &name, &key, &more],
        );
        let mut sign = vec![0; self.0.public().modulus_len()];
        self.0
            .sign(&RSA_PKCS1_SHA256, &SystemRandom::new(), &said, &mut sign)
            .unwrap();
        v(0x30, &[&said, &kind, &v(3, &[&[0], &sign])])
    }

    /// adb's own form (libcrypto_utils' android_pubkey): how many words, -1/n mod 2^32, n, 2^4096 mod n, the exponent, all with
    /// the small end first.
    fn line(&self) -> Vec<u8> {
        let mut n = self.modulus();
        n.reverse();
        let low = u32::from_le_bytes(n[..4].try_into().unwrap());
        let inverse = (0..5).fold(1u32, |x, _| x.wrapping_mul(2u32.wrapping_sub(low.wrapping_mul(x))));
        let mut rr = vec![0u8; 256];
        rr[0] = 1;
        for _ in 0..4096 {
            let mut carry = 0;
            for b in &mut rr {
                (*b, carry) = (*b << 1 | carry, *b >> 7);
            }
            if carry == 1 || rr.iter().rev().ge(n.iter().rev()) {
                let mut borrow = 0;
                for (a, b) in rr.iter_mut().zip(&n) {
                    let d = *a as i16 - *b as i16 - borrow;
                    (*a, borrow) = (d as u8, (d < 0) as i16);
                }
            }
        }
        let words = [
            &64u32.to_le_bytes()[..],
            &inverse.wrapping_neg().to_le_bytes(),
            &n,
            &rr,
            &65537u32.to_le_bytes(),
        ];
        format!("{} Siren", base64(&words.concat())).into_bytes()
    }

    fn sign(&self, message: &[u8]) -> Option<Vec<u8>> {
        let mut out = vec![0; self.0.public().modulus_len()];
        self.0
            .sign(&RSA_PSS_SHA256, &SystemRandom::new(), message, &mut out)
            .ok()?;
        Some(out)
    }
}

const DIGITS: &[u8; 64] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";

fn base64(b: &[u8]) -> String {
    let mut out = String::new();
    for c in b.chunks(3) {
        let n = c.iter().fold(0u32, |n, b| n << 8 | *b as u32) << (8 * (3 - c.len()));
        for i in 0..4 {
            out.push(if i <= c.len() {
                DIGITS[(n >> (18 - 6 * i) & 63) as usize] as char
            } else {
                '='
            });
        }
    }
    out
}

fn unbase64(s: &str) -> Vec<u8> {
    let six: Vec<u32> = s
        .bytes()
        .map_while(|c| DIGITS.iter().position(|d| *d == c))
        .map(|n| n as u32)
        .collect();
    let bytes =
        |c: &[u32]| (c.iter().fold(0u32, |n, b| n << 6 | b) << (6 * (4 - c.len()))).to_be_bytes()[1..c.len()].to_vec();
    six.chunks(4).flat_map(bytes).collect()
}

// ---------------------------------------------------------------- the watch

/// What it has and how it behaves.
#[derive(Clone)]
pub struct Way {
    pub code: String,
    /// "true" to the question whether it is one.
    pub is_watch: bool,
    /// Its answer to an app, instead of "Success".
    pub refuses: Option<String>,
    /// Hangs up after so many bytes of the app.
    pub cut_after: Option<usize>,
    /// Wireless debugging stays on whatever is said.
    pub stays_on: bool,
    /// A phone's key it does not know is just hung up on, no reason given.
    pub mute: bool,
}

impl Default for Way {
    fn default() -> Self {
        Self {
            code: "314159".into(),
            is_watch: true,
            refuses: None,
            cut_after: None,
            stays_on: false,
            mute: false,
        }
    }
}

#[derive(Default)]
pub struct Has {
    /// The keys it was paired with, as they came.
    pub keys: Vec<String>,
    /// Its apps' builds, and what was last installed.
    pub apps: HashMap<String, i64>,
    pub apk: Vec<u8>,
    /// Every command, in order.
    pub ran: Vec<String>,
    pub off: bool,
}

pub struct MadeUpWatch {
    pub way: Way,
    pub has: Mutex<Has>,
    pub pairing: SocketAddr,
    pub connecting: SocketAddr,
}

impl MadeUpWatch {
    pub fn start(way: Way) -> Arc<Self> {
        Self::at(Ipv4Addr::LOCALHOST.into(), way)
    }

    pub fn at(ip: IpAddr, way: Way) -> Arc<Self> {
        let (pairing, connecting) = (TcpListener::bind((ip, 0)).unwrap(), TcpListener::bind((ip, 0)).unwrap());
        let it = Arc::new(Self {
            way,
            has: Mutex::default(),
            pairing: pairing.local_addr().unwrap(),
            connecting: connecting.local_addr().unwrap(),
        });
        for (listener, pairs) in [(pairing, true), (connecting, false)] {
            let it = it.clone();
            thread::spawn(move || {
                for s in listener.incoming().flatten() {
                    let it = it.clone();
                    thread::spawn(move || if pairs { it.pair(s).err() } else { it.serve(s).err() });
                }
            });
        }
        it
    }

    fn tls(
        &self,
        stream: TcpStream,
        known: Option<Vec<String>>,
    ) -> io::Result<StreamOwned<ServerConnection, TcpStream>> {
        let key = TestKey::watch();
        #[allow(deprecated)]
        let provider = Arc::new(rustls::crypto::ring::default_provider());
        let config = ServerConfig::builder_with_provider(provider.clone())
            .with_protocol_versions(&[&rustls::version::TLS13])
            .unwrap()
            .with_client_cert_verifier(Arc::new(Knows(known, provider)))
            .with_single_cert(
                vec![CertificateDer::from(key.certificate())],
                PrivatePkcs8KeyDer::from(key.1).into(),
            )
            .unwrap();
        let mut stream = stream;
        let mut tls = ServerConnection::new(Arc::new(config)).unwrap();
        while tls.is_handshaking() {
            if let Err(e) = tls.complete_io(&mut stream) {
                if !self.way.mute {
                    let _ = tls.write_tls(&mut stream);
                }
                return Err(e);
            }
        }
        Ok(StreamOwned::new(tls, stream))
    }

    fn pair(&self, stream: TcpStream) -> io::Result<()> {
        let mut tls = self.tls(stream, None)?;
        let exported = tls.conn.export_keying_material([0; 64], b"adb-label\0", None).unwrap();
        if let Ok(line) = Side::watch(&self.way.code, &exported).talk(&mut tls, GUID.as_bytes()) {
            self.has.lock().unwrap().keys.push(line);
        }
        tls.conn.send_close_notify();
        tls.conn.complete_io(&mut tls.sock)?;
        Ok(())
    }

    fn serve(&self, mut plain: TcpStream) -> io::Result<()> {
        let is = |m: &Message, what: &[u8; 4]| m.what == u32::from_le_bytes(*what);
        let say = |what: &[u8; 4], a, b, body: &[u8]| Message::new(u32::from_le_bytes(*what), a, b, body);
        if !is(&Message::read(&mut plain)?, b"CNXN") || self.has.lock().unwrap().off {
            return Ok(());
        }
        say(b"STLS", 0x0100_0000, 0, b"").write(&mut plain)?;
        if !is(&Message::read(&mut plain)?, b"STLS") {
            return Ok(());
        }
        let known = self.has.lock().unwrap().keys.clone();
        let mut line = self.tls(plain, Some(known))?;
        let banner = b"device::ro.product.name=made-up;ro.product.model=Made-up Watch;ro.product.device=made-up;features=cmd,shell_v2";
        say(b"CNXN", 0x0100_0001, 1 << 20, banner).write(&mut line)?;
        let mut mine = 100;
        loop {
            let m = Message::read(&mut line)?;
            if !is(&m, b"OPEN") {
                continue;
            }
            mine += 1;
            let theirs = m.a;
            let command = String::from_utf8_lossy(&m.body)
                .trim_end_matches('\0')
                .replace('\'', "");
            say(b"OKAY", mine, theirs, b"").write(&mut line)?;
            let mut apk = Vec::new();
            // (as the package manager: it reads as many bytes as it was told)
            let size = command
                .contains(" install ")
                .then(|| command.rsplit("-S ").next().unwrap().trim().parse::<usize>().unwrap());
            while size.is_some_and(|n| apk.len() < n) {
                let m = Message::read(&mut line)?;
                assert!(is(&m, b"WRTE") && m.body.len() <= 1 << 20);
                apk.extend(m.body);
                if self.way.cut_after.is_some_and(|n| apk.len() >= n) {
                    return Ok(());
                }
                // (as a real watch's adbd: said again while the package manager is at the piece)
                for _ in 0..3 {
                    say(b"OKAY", mine, theirs, b"").write(&mut line)?;
                }
            }
            let answer = self.run(&command, apk);
            if self.has.lock().unwrap().off && !self.way.stays_on {
                return Ok(());
            }
            for piece in answer.as_bytes().chunks(20) {
                say(b"WRTE", mine, theirs, piece).write(&mut line)?;
                while !is(&Message::read(&mut line)?, b"OKAY") {}
            }
            say(b"CLSE", mine, theirs, b"").write(&mut line)?;
        }
    }

    fn run(&self, command: &str, apk: Vec<u8>) -> String {
        let mut has = self.has.lock().unwrap();
        has.ran.push(command.to_owned());
        let last = command.rsplit(' ').next().unwrap_or_default().to_owned();
        if command.contains(" has-feature ") {
            return format!("{}\n", self.way.is_watch);
        }
        if command.contains(" list packages ") {
            let lines = has.apps.iter().filter(|(p, _)| p.contains(&last));
            return lines.map(|(p, b)| format!("package:{p} versionCode:{b}\n")).collect();
        }
        if command.contains(" uninstall ") {
            return if has.apps.remove(&last).is_some() {
                "Success\n"
            } else {
                "Failure [DELETE_FAILED_INTERNAL_ERROR]\n"
            }
            .into();
        }
        if command.contains(" install ") {
            if let Some(why) = &self.way.refuses {
                return format!("Failure [{why}]\n");
            }
            // (the tests' "app": its build in its first eight bytes)
            let build = apk.first_chunk().map_or(0, |b| i64::from_le_bytes(*b));
            has.apps.insert(PACKAGE.into(), build);
            has.apk = apk;
            return "Success\n".into();
        }
        if command.starts_with("exec:am start ") {
            return format!("Starting: Intent {{ cmp={last} }}\n");
        }
        if command.ends_with("adb_wifi_enabled 0") {
            has.off = true;
            return String::new();
        }
        "unknown command\n".into()
    }
}

/// Takes any phone while pairing, else those whose key it was given.
#[derive(Debug)]
struct Knows(Option<Vec<String>>, Arc<CryptoProvider>);

impl ClientCertVerifier for Knows {
    fn root_hint_subjects(&self) -> &[DistinguishedName] {
        &[]
    }

    fn verify_client_cert(
        &self,
        cert: &CertificateDer<'_>,
        _: &[CertificateDer<'_>],
        _: UnixTime,
    ) -> Result<ClientCertVerified, Error> {
        let has = |line: &String| {
            let mut n = unbase64(line)[8..8 + 256].to_vec();
            n.reverse();
            cert.windows(n.len()).any(|w| w == n)
        };
        match &self.0 {
            Some(known) if !known.iter().any(has) => Err(Error::InvalidCertificate(CertificateError::UnknownIssuer)),
            _ => Ok(ClientCertVerified::assertion()),
        }
    }

    fn verify_tls12_signature(
        &self,
        _: &[u8],
        _: &CertificateDer<'_>,
        _: &DigitallySignedStruct,
    ) -> Result<rustls::client::danger::HandshakeSignatureValid, Error> {
        unreachable!("TLS 1.3 only")
    }

    fn verify_tls13_signature(
        &self,
        message: &[u8],
        cert: &CertificateDer<'_>,
        dss: &DigitallySignedStruct,
    ) -> Result<rustls::client::danger::HandshakeSignatureValid, Error> {
        verify_tls13_signature(message, cert, dss, &self.1.signature_verification_algorithms)
    }

    fn supported_verify_schemes(&self) -> Vec<SignatureScheme> {
        self.1.signature_verification_algorithms.supported_schemes()
    }
}
