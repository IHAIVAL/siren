//! The network for what is still Kotlin's (siren-net): every request of the app that is not a player's or a WebView's.

use std::sync::Arc;

use siren_net::{Answer, Http, Net, NetError, Request, Trust, Untrusted};

/// The phone's word on a server's certificates (its trust manager, with the app's network_security_config).
#[uniffi::export(with_foreign)]
pub trait ServerTrust: Send + Sync {
    /// `chain`: the server's certificate and those it sent with it, in DER. Whatever it throws ends the connection.
    fn check(&self, chain: Vec<Vec<u8>>, host: String) -> Result<(), NotTrusted>;
}

#[derive(Debug, uniffi::Error)]
pub enum NotTrusted {
    Refused,
}

impl std::fmt::Display for NotTrusted {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.write_str("the server is not trusted")
    }
}

impl From<uniffi::UnexpectedUniFFICallbackError> for NotTrusted {
    fn from(_: uniffi::UnexpectedUniFFICallbackError) -> NotTrusted {
        NotTrusted::Refused
    }
}

struct Phone(Arc<dyn ServerTrust>);

impl Trust for Phone {
    fn check(&self, chain: Vec<Vec<u8>>, host: String) -> Result<(), Untrusted> {
        self.0.check(chain, host).map_err(|_| Untrusted)
    }
}

/// Before the first request: the User-Agent of a request that names none, and who judges the servers' certificates (none
/// on a computer: its system does).
#[uniffi::export]
pub fn net_open(agent: String, trust: Option<Arc<dyn ServerTrust>>) {
    siren_net::open(&agent, trust.map(|t| Arc::new(Phone(t)) as Arc<dyn Trust>));
}

#[derive(uniffi::Record)]
pub struct NetRequest {
    pub method: String,
    pub url: String,
    pub headers: Vec<NetHeader>,
    pub body: Option<Vec<u8>>,
    /// The hosts it may go to (one with a dot in front: and everything under it); none: any.
    pub hosts: Option<Vec<String>>,
    /// Redirects are followed, within https.
    pub follow: bool,
    pub connect_ms: u64,
    pub read_ms: u64,
    /// A longer answer is not taken; none: the core's own limit.
    pub most: Option<u32>,
}

#[derive(uniffi::Record)]
pub struct NetHeader {
    pub name: String,
    pub value: String,
}

#[derive(uniffi::Record)]
pub struct NetAnswer {
    pub code: i32,
    pub headers: Vec<NetHeader>,
    pub body: Vec<u8>,
}

#[derive(Debug, uniffi::Error)]
pub enum NetFailure {
    Refused { why: String },
    Timeout,
    TooLong,
    Failed { why: String },
}

impl std::fmt::Display for NetFailure {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            NetFailure::Refused { why } | NetFailure::Failed { why } => f.write_str(why),
            NetFailure::Timeout => f.write_str("timeout"),
            NetFailure::TooLong => f.write_str("the answer is too long"),
        }
    }
}

impl From<uniffi::UnexpectedUniFFICallbackError> for NetFailure {
    fn from(e: uniffi::UnexpectedUniFFICallbackError) -> NetFailure {
        NetFailure::Failed { why: e.reason }
    }
}

impl From<NetFailure> for NetError {
    fn from(e: NetFailure) -> NetError {
        match e {
            NetFailure::Refused { why } => NetError::Refused(why),
            NetFailure::Timeout => NetError::Timeout,
            NetFailure::TooLong => NetError::TooLong,
            NetFailure::Failed { why } => NetError::Failed(why),
        }
    }
}

impl From<NetError> for NetFailure {
    fn from(e: NetError) -> NetFailure {
        match e {
            NetError::Refused(why) => NetFailure::Refused { why },
            NetError::Timeout => NetFailure::Timeout,
            NetError::TooLong => NetFailure::TooLong,
            NetError::Failed(why) => NetFailure::Failed { why },
        }
    }
}

/// Sends it and waits for the whole answer. https only.
#[uniffi::export]
pub fn net_send(request: NetRequest) -> Result<NetAnswer, NetFailure> {
    let hosts: Option<Vec<&str>> = request.hosts.as_ref().map(|h| h.iter().map(|h| &**h).collect());
    let answer = siren_net::send(&Request {
        method: &request.method,
        url: &request.url,
        headers: request.headers.iter().map(|h| (&*h.name, &*h.value)).collect(),
        body: request.body,
        hosts: hosts.as_deref(),
        follow: request.follow,
        connect_ms: request.connect_ms,
        read_ms: request.read_ms,
        most: request.most.map_or(siren_net::MOST_BYTES, |n| n as usize),
        over: None,
        stop: None,
    })?;
    Ok(NetAnswer {
        code: answer.code.into(),
        headers: answer
            .headers
            .into_iter()
            .map(|(name, value)| NetHeader { name, value })
            .collect(),
        body: answer.body,
    })
}

// ---- where the sources' requests go

/// A made-up web, for tests.
#[uniffi::export(with_foreign)]
pub trait SourceWeb: Send + Sync {
    fn send(&self, request: NetRequest) -> Result<NetAnswer, NetFailure>;
}

struct MadeUp(Arc<dyn SourceWeb>);

impl Http for MadeUp {
    fn send(&self, r: &Request) -> Result<Answer, NetError> {
        let header = |(name, value): &(&str, &str)| NetHeader {
            name: name.to_string(),
            value: value.to_string(),
        };
        let sent = self.0.send(NetRequest {
            method: r.method.into(),
            url: r.url.into(),
            headers: r.headers.iter().map(header).collect(),
            body: r.body.clone(),
            hosts: r.hosts.map(|h| h.iter().map(|h| h.to_string()).collect()),
            follow: r.follow,
            connect_ms: r.connect_ms,
            read_ms: r.read_ms,
            most: Some(r.most as u32),
        })?;
        Ok(Answer {
            code: sent.code as u16,
            headers: sent.headers.into_iter().map(|h| (h.name, h.value)).collect(),
            body: sent.body,
        })
    }
}

/// Where the sources' requests go.
#[derive(uniffi::Object)]
pub struct SourceNet(pub(crate) Arc<dyn Http>);

#[uniffi::export]
impl SourceNet {
    /// The core's own client.
    #[uniffi::constructor]
    pub fn core() -> Arc<SourceNet> {
        Arc::new(SourceNet(Arc::new(Net)))
    }

    #[uniffi::constructor]
    pub fn made_up(web: Arc<dyn SourceWeb>) -> Arc<SourceNet> {
        Arc::new(SourceNet(Arc::new(MadeUp(web))))
    }
}
