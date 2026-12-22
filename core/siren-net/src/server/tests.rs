use std::net::TcpListener;
use std::thread;

use ring::rand::SystemRandom;
use ring::signature::{ECDSA_P256_SHA256_ASN1_SIGNING, EcdsaKeyPair, KeyPair};
use rustls::client::WebPkiServerVerifier;
use rustls::pki_types::PrivatePkcs8KeyDer;
use rustls::sign::{CertifiedKey, SingleCertAndKey};
use rustls::{RootCertStore, ServerConfig, ServerConnection};

use super::*;
use crate::Untrusted;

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

const EC: &[u8] = &[0x06, 7, 0x2A, 0x86, 0x48, 0xCE, 0x3D, 2, 1];
const P256: &[u8] = &[0x06, 8, 0x2A, 0x86, 0x48, 0xCE, 0x3D, 3, 1, 7];
const ECDSA_SHA256: &[u8] = &[0x06, 8, 0x2A, 0x86, 0x48, 0xCE, 0x3D, 4, 3, 2];
const COMMON_NAME: &[u8] = &[0x06, 3, 0x55, 4, 3];
const FOR_NAMES: &[u8] = &[0x06, 3, 0x55, 0x1D, 17];
const AUTHORITY: &[u8] = &[0x06, 3, 0x55, 0x1D, 19];

struct Pair {
    pkcs8: Vec<u8>,
    key: EcdsaKeyPair,
}

fn pair() -> Pair {
    let rng = SystemRandom::new();
    let alg = &ECDSA_P256_SHA256_ASN1_SIGNING;
    let pkcs8 = EcdsaKeyPair::generate_pkcs8(alg, &rng).unwrap().as_ref().to_vec();
    let key = EcdsaKeyPair::from_pkcs8(alg, &pkcs8, &rng).unwrap();
    Pair { pkcs8, key }
}

/// A certificate for `of`'s key, signed by `by`; `names`: the hosts it is for, None: an authority's; `old`: of the kind from
/// before extensions (v1), as some home servers make theirs.
fn cert(of: &Pair, name: &str, by: &Pair, by_name: &str, names: Option<&str>, old: bool) -> Vec<u8> {
    let called = |n: &str| {
        v(
            0x30,
            &[&v(0x31, &[&v(0x30, &[COMMON_NAME, &v(0x0C, &[n.as_bytes()])])])],
        )
    };
    let kind = v(0x30, &[ECDSA_SHA256]);
    let time = v(0x30, &[&v(0x17, &[b"200101000000Z"]), &v(0x18, &[b"21200101000000Z"])]);
    let key = v(
        0x30,
        &[&v(0x30, &[EC, P256]), &v(0x03, &[&[0], of.key.public_key().as_ref()])],
    );
    let ext = match names {
        Some(host) => v(
            0x30,
            &[FOR_NAMES, &v(0x04, &[&v(0x30, &[&v(0x82, &[host.as_bytes()])])])],
        ),
        None => v(
            0x30,
            &[AUTHORITY, &[1, 1, 0xFF], &v(0x04, &[&v(0x30, &[&[1, 1, 0xFF]])])],
        ),
    };
    let (version, ext) = match old {
        true => (Vec::new(), Vec::new()),
        false => (v(0xA0, &[&[2, 1, 2]]), v(0xA3, &[&v(0x30, &[&ext])])),
    };
    let said = v(
        0x30,
        &[
            &version,
            &[2, 1, 7],
            &kind,
            &called(by_name),
            &time,
            &called(name),
            &key,
            &ext,
        ],
    );
    let signed = by.key.sign(&SystemRandom::new(), &said).unwrap();
    v(0x30, &[&said, &kind, &v(0x03, &[&[0], signed.as_ref()])])
}

/// Trusts what one authority signed.
struct Phone(Arc<WebPkiServerVerifier>);

impl Trust for Phone {
    fn check(&self, chain: Vec<Vec<u8>>, host: String) -> Result<(), Untrusted> {
        let chain: Vec<CertificateDer<'_>> = chain.into_iter().map(CertificateDer::from).collect();
        let name = ServerName::try_from(host).map_err(|_| Untrusted)?;
        let judged = self
            .0
            .verify_server_cert(&chain[0], &chain[1..], &name, &[], UnixTime::now());
        judged.map(|_| ()).map_err(|_| Untrusted)
    }
}

fn phone(authority: &[u8]) -> Arc<dyn Trust> {
    let mut roots = RootCertStore::empty();
    roots.add(CertificateDer::from(authority.to_vec())).unwrap();
    let v = WebPkiServerVerifier::builder_with_provider(Arc::new(roots), Arc::new(provider()));
    Arc::new(Phone(v.build().unwrap()))
}

/// A server on this machine that shows these certificates and signs with this key, which need not belong together; its port.
fn serve(chain: &[&[u8]], key: &Pair) -> u16 {
    let chain = chain.iter().map(|c| CertificateDer::from(c.to_vec())).collect();
    let key = PrivatePkcs8KeyDer::from(key.pkcs8.clone()).into();
    let key = provider().key_provider.load_private_key(key).unwrap();
    let config = ServerConfig::builder_with_provider(Arc::new(provider()))
        .with_protocol_versions(&[&TLS13, &TLS12])
        .unwrap()
        .with_no_client_auth()
        .with_cert_resolver(Arc::new(SingleCertAndKey::from(CertifiedKey::new(chain, key))));
    let config = Arc::new(config);
    let door = TcpListener::bind("127.0.0.1:0").unwrap();
    let port = door.local_addr().unwrap().port();
    thread::spawn(move || {
        for s in door.incoming().flatten() {
            let mut s = StreamOwned::new(ServerConnection::new(config.clone()).unwrap(), s);
            let mut b = [0; 4];
            if s.read_exact(&mut b).is_ok() {
                let _ = s.write_all(&b);
            }
        }
    });
    port
}

/// None: connected, and what was said came back.
fn try_it(host: &str, port: u16, trust: Option<&Arc<dyn Trust>>, pin: &str, v: Versions) -> Option<(String, bool)> {
    let nobody = phone(&{
        let p = pair();
        cert(&p, "Nobody", &p, "Nobody", None, false)
    });
    let trust = trust.unwrap_or(&nobody).clone();
    let tls = ServerTls::judged(host, pin, v, Some(trust)).unwrap();
    match tls.wrap(connect("127.0.0.1", port).unwrap()) {
        Ok(mut s) => {
            s.write_all(b"ping").unwrap();
            let mut b = [0; 4];
            s.read_exact(&mut b).unwrap();
            assert_eq!(&b, b"ping");
            None
        }
        Err(TlsError::Cert { print, changed }) => Some((print, changed)),
        Err(e) => panic!("{e:?}"),
    }
}

#[test]
fn only_a_trusted_certificate_of_this_very_server() {
    let (ca, s) = (pair(), pair());
    let authority = cert(&ca, "Lab CA", &ca, "Lab CA", None, false);
    let own = cert(&s, "server", &ca, "Lab CA", Some("nas.example.com"), false);
    let port = serve(&[&own, &authority], &s);
    let (phone, print) = (phone(&authority), fingerprint(&own));
    let refused = |changed| Some((print.clone(), changed));
    for v in [Versions::Both, Versions::Old, Versions::New] {
        assert_eq!(try_it("nas.example.com", port, Some(&phone), "", v), None);
        // signed by a trusted authority, but for another name
        assert_eq!(try_it("other.example.com", port, Some(&phone), "", v), refused(false));
        // the right name, signed by nobody the phone knows: refused, with what the user is shown
        assert_eq!(try_it("nas.example.com", port, None, "", v), refused(false));
        // the user trusted this one: whatever its name, this and no other (not even one the phone trusts)
        assert_eq!(try_it("other.example.com", port, None, &print, v), None);
        assert_eq!(try_it("192.168.0.5", port, None, &print.to_uppercase(), v), None);
        let other = "00".repeat(32);
        assert_eq!(try_it("nas.example.com", port, Some(&phone), &other, v), refused(true));
    }
}

/// A certificate of the oldest kind works once it is trusted, and only for who holds its key.
#[test]
fn a_home_servers_old_certificate() {
    let (s, thief) = (pair(), pair());
    let own = cert(&s, "nas", &s, "nas", Some("nas"), true);
    let print = fingerprint(&own);
    let v = Versions::Both;
    assert_eq!(
        try_it("nas", serve(&[&own], &s), None, "", v),
        Some((print.clone(), false))
    );
    assert_eq!(try_it("nas", serve(&[&own], &s), None, &print, v), None);
    // (it shows the trusted certificate, but cannot sign as its owner)
    let port = serve(&[&own], &thief);
    for v in [Versions::Old, Versions::New] {
        let tls = ServerTls::judged("nas", &print, v, None).unwrap();
        assert!(matches!(
            tls.wrap(connect("127.0.0.1", port).unwrap()),
            Err(TlsError::No(_))
        ));
    }
}
