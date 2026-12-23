//! The TLS 1.3 both the pairing and the connection run in, and nothing older. The phone shows its key's certificate; the
//! watch's can't be known beforehand (lib.rs) and any is taken, but the watch has to hold the key of the one it shows.

use crate::{Key, Trouble};
use rustls::client::danger::{HandshakeSignatureValid, ServerCertVerified, ServerCertVerifier};
use rustls::client::{ClientConnection, ResolvesClientCert};
use rustls::crypto::{CryptoProvider, WebPkiSupportedAlgorithms, ring, verify_tls13_signature};
use rustls::pki_types::{CertificateDer, ServerName, UnixTime};
use rustls::sign::{CertifiedKey, Signer, SigningKey};
use rustls::version::TLS13;
use rustls::{
    AlertDescription, ClientConfig, DigitallySignedStruct, Error, SignatureAlgorithm, SignatureScheme, StreamOwned,
};
use std::fmt;
use std::io;
use std::net::TcpStream;
use std::sync::Arc;
use std::sync::atomic::{AtomicBool, Ordering::Relaxed};

pub(crate) type Line = StreamOwned<ClientConnection, TcpStream>;

const SCHEME: SignatureScheme = SignatureScheme::RSA_PSS_SHA256;

/// Takes any certificate, for the watch alone; that whoever shows it holds its key is checked as ever.
#[derive(Debug)]
struct AnyWatch(WebPkiSupportedAlgorithms);

impl ServerCertVerifier for AnyWatch {
    fn verify_server_cert(
        &self,
        _: &CertificateDer<'_>,
        _: &[CertificateDer<'_>],
        _: &ServerName<'_>,
        _: &[u8],
        _: UnixTime,
    ) -> Result<ServerCertVerified, Error> {
        Ok(ServerCertVerified::assertion())
    }

    fn verify_tls12_signature(
        &self,
        _: &[u8],
        _: &CertificateDer<'_>,
        _: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, Error> {
        Err(Error::General("TLS 1.3 only".into()))
    }

    fn verify_tls13_signature(
        &self,
        message: &[u8],
        cert: &CertificateDer<'_>,
        dss: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, Error> {
        verify_tls13_signature(message, cert, dss, &self.0)
    }

    fn supported_verify_schemes(&self) -> Vec<SignatureScheme> {
        self.0.supported_schemes()
    }
}

/// The phone's key, signing where it is kept.
#[derive(Clone)]
struct PhoneKey {
    key: Arc<dyn Key>,
    failed: Arc<AtomicBool>,
}

impl fmt::Debug for PhoneKey {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str("the phone's key")
    }
}

impl SigningKey for PhoneKey {
    fn choose_scheme(&self, offered: &[SignatureScheme]) -> Option<Box<dyn Signer>> {
        offered
            .contains(&SCHEME)
            .then(|| Box::new(self.clone()) as Box<dyn Signer>)
    }
    fn algorithm(&self) -> SignatureAlgorithm {
        SignatureAlgorithm::RSA
    }
}

impl Signer for PhoneKey {
    fn sign(&self, message: &[u8]) -> Result<Vec<u8>, Error> {
        self.key.sign(message).ok_or_else(|| {
            self.failed.store(true, Relaxed);
            Error::General("the phone's key could not sign".into())
        })
    }
    fn scheme(&self) -> SignatureScheme {
        SCHEME
    }
}

#[derive(Debug)]
struct Shown(Arc<CertifiedKey>);

impl ResolvesClientCert for Shown {
    fn resolve(&self, _: &[&[u8]], _: &[SignatureScheme]) -> Option<Arc<CertifiedKey>> {
        Some(self.0.clone())
    }
    fn has_certs(&self) -> bool {
        true
    }
}

/// (deprecated for having no post-quantum key exchange: the watch knows none either, and ring is what the core carries)
#[allow(deprecated)]
fn provider() -> CryptoProvider {
    ring::default_provider()
}

/// TLS over `stream`, its handshake done.
pub(crate) fn secure(mut stream: TcpStream, key: &Arc<dyn Key>) -> Result<Line, Trouble> {
    let certificate = key.certificate();
    if certificate.is_empty() {
        return Err(Trouble::Key);
    }
    let failed = Arc::new(AtomicBool::new(false));
    let phone = PhoneKey {
        key: key.clone(),
        failed: failed.clone(),
    };
    let provider: Arc<CryptoProvider> = Arc::new(provider());
    let any = AnyWatch(provider.signature_verification_algorithms);
    let mut config = ClientConfig::builder_with_provider(provider)
        .with_protocol_versions(&[&TLS13])
        .expect("TLS 1.3 is built in")
        .dangerous()
        .with_custom_certificate_verifier(Arc::new(any))
        .with_client_cert_resolver(Arc::new(Shown(Arc::new(CertifiedKey::new(
            vec![CertificateDer::from(certificate)],
            Arc::new(phone),
        )))));
    // (each connection by itself: no earlier one is taken up again)
    config.resumption = rustls::client::Resumption::disabled();
    let there = stream.peer_addr().map_err(|_| Trouble::Cut("tls"))?;
    let mut tls = ClientConnection::new(Arc::new(config), there.ip().into()).map_err(|_| Trouble::Cut("tls"))?;
    while tls.is_handshaking() {
        tls.complete_io(&mut stream).map_err(|_| {
            if failed.load(Relaxed) {
                Trouble::Key
            } else {
                Trouble::Cut("tls")
            }
        })?;
    }
    Ok(StreamOwned::new(tls, stream))
}

/// The watch ended the connection because of the certificate it was shown.
pub(crate) fn disowned(e: &io::Error) -> bool {
    use AlertDescription::*;
    matches!(
        e.get_ref().and_then(|e| e.downcast_ref::<Error>()),
        Some(Error::AlertReceived(
            BadCertificate
                | UnsupportedCertificate
                | CertificateRevoked
                | CertificateExpired
                | CertificateUnknown
                | UnknownCA
                | AccessDenied
                | CertificateRequired
        ))
    )
}
