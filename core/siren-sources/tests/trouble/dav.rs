//! A WebDAV server on this machine, over TLS with a certificate of its own making, that wants the account as Basic or as
//! Digest (SHA-256).

use super::nas::Nas;
use ring::digest::{SHA256, digest};
use ring::rand::SystemRandom;
use ring::signature::{ECDSA_P256_SHA256_ASN1_SIGNING, EcdsaKeyPair, KeyPair};
use rustls::pki_types::{CertificateDer, PrivatePkcs8KeyDer};
use rustls::sign::{CertifiedKey, SingleCertAndKey};
use rustls::{ServerConfig, ServerConnection, StreamOwned};
use std::collections::HashMap;
use std::io::{BufRead, BufReader, Read, Write};
use std::net::TcpStream;
use std::sync::Arc;
use std::sync::atomic::Ordering::SeqCst;

/// One DER value.
fn v(tag: u8, parts: &[&[u8]]) -> Vec<u8> {
    let b = parts.concat();
    let mut out = vec![tag];
    match b.len() {
        n @ 0..0x80 => out.push(n as u8),
        n => out.extend([0x82, (n >> 8) as u8, n as u8]),
    }
    out.extend(b);
    out
}

/// How the server speaks TLS, and its certificate's fingerprint.
// (rustls' own word on it: no keys for the days of quantum computers, which a server in this test needs none of)
#[allow(deprecated)]
pub fn tls() -> (Arc<ServerConfig>, String) {
    const EC: &[u8] = &[0x06, 7, 0x2A, 0x86, 0x48, 0xCE, 0x3D, 2, 1];
    const P256: &[u8] = &[0x06, 8, 0x2A, 0x86, 0x48, 0xCE, 0x3D, 3, 1, 7];
    const ECDSA_SHA256: &[u8] = &[0x06, 8, 0x2A, 0x86, 0x48, 0xCE, 0x3D, 4, 3, 2];
    const COMMON_NAME: &[u8] = &[0x06, 3, 0x55, 4, 3];
    let (rng, alg) = (SystemRandom::new(), &ECDSA_P256_SHA256_ASN1_SIGNING);
    let pkcs8 = EcdsaKeyPair::generate_pkcs8(alg, &rng).unwrap().as_ref().to_vec();
    let key = EcdsaKeyPair::from_pkcs8(alg, &pkcs8, &rng).unwrap();
    let kind = v(0x30, &[ECDSA_SHA256]);
    let name = v(0x30, &[&v(0x31, &[&v(0x30, &[COMMON_NAME, &v(0x0C, &[b"nas"])])])]);
    let time = v(0x30, &[&v(0x17, &[b"200101000000Z"]), &v(0x18, &[b"21200101000000Z"])]);
    let own = v(
        0x30,
        &[&v(0x30, &[EC, P256]), &v(0x03, &[&[0], key.public_key().as_ref()])],
    );
    let said = v(0x30, &[&[2, 1, 7], &kind, &name, &time, &name, &own]);
    let signed = key.sign(&rng, &said).unwrap();
    let cert = v(0x30, &[&said, &kind, &v(0x03, &[&[0], signed.as_ref()])]);
    let print = siren_net::server::fingerprint(&cert);
    let provider = Arc::new(rustls::crypto::ring::default_provider());
    let key = provider
        .key_provider
        .load_private_key(PrivatePkcs8KeyDer::from(pkcs8).into());
    let own = CertifiedKey::new(vec![CertificateDer::from(cert)], key.unwrap());
    let config = ServerConfig::builder_with_provider(provider)
        .with_safe_default_protocol_versions()
        .unwrap()
        .with_no_client_auth()
        .with_cert_resolver(Arc::new(SingleCertAndKey::from(own)));
    (Arc::new(config), print)
}

fn sum(s: String) -> String {
    let d = digest(&SHA256, s.as_bytes());
    d.as_ref().iter().map(|b| format!("{b:02x}")).collect()
}

/// What the request said of the account: None nothing, else whether it was right.
fn account(nas: &Nas, method: &str, line: Option<&String>) -> Option<bool> {
    let line = line?;
    let pw = nas.password();
    if let Some(b) = line.strip_prefix("Basic ") {
        return Some(b == siren_text::web::base64(format!("me:{pw}").as_bytes()));
    }
    let of: HashMap<&str, &str> = line
        .strip_prefix("Digest ")?
        .split(", ")
        .filter_map(|p| p.split_once('='))
        .map(|(k, v)| (k, v.trim_matches('"')))
        .collect();
    let ha1 = sum(format!("me:nas:{pw}"));
    let ha2 = sum(format!("{method}:{}", of["uri"]));
    let (nonce, nc, cnonce) = (of["nonce"], of["nc"], of["cnonce"]);
    let right = sum(format!("{ha1}:{nonce}:{nc}:{cnonce}:auth:{ha2}"));
    Some(of["response"] == right)
}

pub fn serve(nas: &Arc<Nas>, s: TcpStream) -> std::io::Result<()> {
    let tls = ServerConnection::new(nas.tls.clone()).map_err(std::io::Error::other)?;
    let mut io = BufReader::new(StreamOwned::new(tls, s));
    loop {
        let mut first = String::new();
        if io.read_line(&mut first)? == 0 {
            return Ok(());
        }
        let mut h = HashMap::new();
        loop {
            let mut l = String::new();
            io.read_line(&mut l)?;
            let Some((k, v)) = l.trim_end().split_once(": ") else {
                break;
            };
            h.insert(k.to_ascii_lowercase(), v.to_owned());
        }
        let long = h.get("content-length").and_then(|n| n.parse().ok()).unwrap_or(0);
        io.read_exact(&mut vec![0; long])?;
        let mut words = first.split(' ');
        let (method, target) = (words.next().unwrap_or(""), words.next().unwrap_or(""));
        let path = target.trim_matches('/').replace("%20", " ");
        nas.asked_for(&path);
        let known = account(nas, method, h.get("authorization"));
        if let Some(right) = known {
            nas.count(right && !nas.closed(&path));
        }
        let (code, more, body) = if known != Some(true) || nas.closed(&path) {
            let n = nas.nonces.fetch_add(1, SeqCst);
            let ask = match nas.digest {
                true => format!("Digest realm=\"nas\", nonce=\"n{n}\", algorithm=SHA-256, qop=\"auth\""),
                false => "Basic realm=\"nas\"".into(),
            };
            (401, format!("WWW-Authenticate: {ask}\r\n"), Vec::new())
        } else {
            answer(nas, method, &path, &h)
        };
        let head = format!("HTTP/1.1 {code} X\r\n{more}Content-Length: {}\r\n\r\n", body.len());
        let out = io.get_mut();
        out.write_all(&[head.as_bytes(), &body].concat())?;
        out.flush()?;
    }
}

fn answer(nas: &Nas, method: &str, path: &str, h: &HashMap<String, String>) -> (u16, String, Vec<u8>) {
    let none = String::new;
    if method == "GET" {
        let Some(b) = nas.file(path) else {
            return (404, none(), Vec::new());
        };
        nas.reads.fetch_add(1, SeqCst);
        let r = h["range"].trim_start_matches("bytes=").split_once('-').unwrap();
        let (from, to): (usize, usize) = (r.0.parse().unwrap(), r.1.parse().unwrap());
        if from >= b.len() {
            return (416, none(), Vec::new());
        }
        let part = b[from..(to + 1).min(b.len())].to_vec();
        return (206, format!("Content-Range: bytes {from}-{to}/{}\r\n", b.len()), part);
    }
    let row = |path: &str, size: Option<usize>| {
        let kind = match size {
            Some(n) => format!("<D:getcontentlength>{n}</D:getcontentlength><D:resourcetype/>"),
            None => "<D:resourcetype><D:collection/></D:resourcetype>".into(),
        };
        let href = path.replace(' ', "%20");
        format!(
            "<D:response><D:href>/{href}</D:href><D:propstat><D:prop>{kind}</D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat></D:response>"
        )
    };
    let rows = match nas.file(path) {
        Some(b) => row(path, Some(b.len())),
        None if nas.has_dir(path) => {
            let below = nas.list(path);
            let deep = h.get("depth").is_some_and(|d| d == "1");
            let all = below.iter().filter(|_| deep);
            let all = all.map(|(name, size)| row(format!("{path}/{name}").trim_start_matches('/'), *size));
            row(path, None) + &all.collect::<String>()
        }
        None => return (404, none(), Vec::new()),
    };
    let xml = format!("<?xml version=\"1.0\"?><D:multistatus xmlns:D=\"DAV:\">{rows}</D:multistatus>");
    (207, none(), xml.into_bytes())
}
