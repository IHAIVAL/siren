//! What goes wrong with a server's encryption, as the app says it.

use super::fs::{Failure, Kind};
use siren_net::server::TlsError;

pub(super) fn unreachable() -> Failure {
    Failure::new(Kind::Unreachable, "cannot reach the server")
}

pub(super) fn failure(e: TlsError) -> Failure {
    match e {
        TlsError::Cert { print, changed } => Failure {
            kind: if changed { Kind::CertChanged } else { Kind::Cert },
            why: "the server's certificate is not trusted".into(),
            cert: Some(print),
        },
        TlsError::No(why) => Failure::broken(why),
        TlsError::Io(e) => e.into(),
    }
}
