//! Which servers are believed. On a computer the system's own check is used (rustls-platform-verifier, reqwest's own). On
//! Android the app's trust manager is asked, through the bindings: the one its other connections use, with the
//! `network_security_config` applied.

use std::fmt;
use std::sync::Arc;

use rustls::client::danger::{HandshakeSignatureValid, ServerCertVerified, ServerCertVerifier};
use rustls::client::verify_server_name;
use rustls::crypto::{WebPkiSupportedAlgorithms, verify_tls12_signature, verify_tls13_signature};
use rustls::pki_types::{CertificateDer, ServerName, UnixTime};
use rustls::server::ParsedCertificate;
use rustls::{CertificateError, DigitallySignedStruct, Error, SignatureScheme};

/// The phone's word on a server's certificates.
pub trait Trust: Send + Sync {
    /// `chain`: the server's certificate and those it sent with it, in DER. Anything but `Ok` ends the connection.
    fn check(&self, chain: Vec<Vec<u8>>, host: String) -> Result<(), Untrusted>;
}

/// The phone does not believe the server, or could not be asked.
#[derive(Clone, Debug, PartialEq)]
pub struct Untrusted;

/// Asks [`Trust`] about the certificates; that the name is the server's own and that it holds the key is checked here.
pub(crate) struct Asked {
    pub trust: Arc<dyn Trust>,
    pub algorithms: WebPkiSupportedAlgorithms,
}

impl fmt::Debug for Asked {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str("Asked")
    }
}

impl ServerCertVerifier for Asked {
    fn verify_server_cert(
        &self,
        end_entity: &CertificateDer<'_>,
        intermediates: &[CertificateDer<'_>],
        server_name: &ServerName<'_>,
        _ocsp_response: &[u8],
        _now: UnixTime,
    ) -> Result<ServerCertVerified, Error> {
        verify_server_name(&ParsedCertificate::try_from(end_entity)?, server_name)?;
        let chain = std::iter::once(end_entity)
            .chain(intermediates)
            .map(|c| c.to_vec())
            .collect();
        let host = server_name.to_str().trim_end_matches('.').to_owned();
        match self.trust.check(chain, host) {
            Ok(()) => Ok(ServerCertVerified::assertion()),
            Err(Untrusted) => Err(Error::InvalidCertificate(CertificateError::UnknownIssuer)),
        }
    }

    fn verify_tls12_signature(
        &self,
        message: &[u8],
        cert: &CertificateDer<'_>,
        dss: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, Error> {
        verify_tls12_signature(message, cert, dss, &self.algorithms)
    }

    fn verify_tls13_signature(
        &self,
        message: &[u8],
        cert: &CertificateDer<'_>,
        dss: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, Error> {
        verify_tls13_signature(message, cert, dss, &self.algorithms)
    }

    fn supported_verify_schemes(&self) -> Vec<SignatureScheme> {
        self.algorithms.supported_schemes()
    }
}
