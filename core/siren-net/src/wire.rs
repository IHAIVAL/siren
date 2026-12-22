//! The client itself: reqwest over rustls with ring, HTTP/1.1.

use std::collections::HashMap;
use std::error::Error as _;
use std::sync::{Arc, LazyLock, Mutex, PoisonError};
use std::time::Duration;

use reqwest::header::{HeaderMap, HeaderName, HeaderValue};
use reqwest::{Client, Method, Url, redirect};
use rustls::ClientConfig;
use rustls::crypto::{CryptoProvider, ring};
use tokio::runtime::{Builder, Runtime};
use tokio::time::timeout;

use crate::trust::Asked;
use crate::{Answer, NetError, Request, Trust};

/// As `HttpURLConnection`.
const MOST_REDIRECTS: usize = 20;

#[derive(Default)]
struct Shared {
    agent: String,
    trust: Option<Arc<dyn Trust>>,
    /// One for each connect timeout, which is a client's and not a request's.
    clients: HashMap<u64, Client>,
}

static SHARED: LazyLock<Mutex<Shared>> = LazyLock::new(Mutex::default);

/// The connections live here; a request itself runs on the thread that asks.
static RUNTIME: LazyLock<Result<Runtime, String>> = LazyLock::new(|| {
    Builder::new_multi_thread()
        .worker_threads(2)
        .thread_name("siren-net")
        .enable_io()
        .enable_time()
        .build()
        .map_err(|e| e.to_string())
});

/// Before the first request: the `User-Agent` of a request that names none, and who judges the servers' certificates. On
/// Android there is no connection without `trust`.
pub fn open(agent: &str, trust: Option<Arc<dyn Trust>>) {
    let mut s = SHARED.lock().unwrap_or_else(PoisonError::into_inner);
    *s = Shared {
        agent: agent.to_owned(),
        trust,
        clients: HashMap::new(),
    };
}

/// Who judges the servers' certificates.
pub(crate) fn trust() -> Option<Arc<dyn Trust>> {
    let s = SHARED.lock().unwrap_or_else(PoisonError::into_inner);
    s.trust.clone()
}

/// (rustls calls it deprecated because it has no post-quantum key exchange; ring is what the core carries, for the Siren
/// link too)
#[allow(deprecated)]
pub(crate) fn provider() -> CryptoProvider {
    ring::default_provider()
}

fn client(connect_ms: u64) -> Result<Client, NetError> {
    let mut s = SHARED.lock().unwrap_or_else(PoisonError::into_inner);
    if let Some(c) = s.clients.get(&connect_ms) {
        return Ok(c.clone());
    }
    let mut b = Client::builder()
        .https_only(true)
        .http1_only()
        .http1_title_case_headers()
        .redirect(redirect::Policy::none())
        .connect_timeout(Duration::from_millis(connect_ms));
    if let Ok(a) = HeaderValue::from_str(&s.agent)
        && !s.agent.is_empty()
    {
        b = b.user_agent(a);
    }
    let ring = Arc::new(provider());
    b = match &s.trust {
        Some(trust) => {
            let algorithms = ring.signature_verification_algorithms;
            let mut config = ClientConfig::builder_with_provider(ring)
                .with_safe_default_protocol_versions()
                .map_err(|e| NetError::Failed(e.to_string()))?
                .dangerous()
                .with_custom_certificate_verifier(Arc::new(Asked {
                    trust: trust.clone(),
                    algorithms,
                }))
                .with_no_client_auth();
            config.alpn_protocols = vec![b"http/1.1".to_vec()];
            b.tls_backend_preconfigured(config)
        }
        None if cfg!(target_os = "android") => {
            return Err(NetError::Refused("nobody to judge the servers' certificates".into()));
        }
        None => {
            // (reqwest builds the system's check on the process's provider; Err: it is set already, by the same line)
            let _ = provider().install_default();
            b
        }
    };
    let c = b.build().map_err(failed)?;
    s.clients.insert(connect_ms, c.clone());
    Ok(c)
}

/// The deepest reason, without the address.
fn failed(e: reqwest::Error) -> NetError {
    if e.is_timeout() {
        return NetError::Timeout;
    }
    let e = e.without_url();
    let mut why = e.to_string();
    let mut at = e.source();
    while let Some(s) = at {
        why = s.to_string();
        at = s.source();
    }
    NetError::Failed(why)
}

fn refused<T>(why: &str) -> Result<T, NetError> {
    Err(NetError::Refused(why.into()))
}

/// The address as it is connected to, when it may be.
pub(crate) fn allowed(url: &Url, hosts: Option<&[&str]>) -> Result<(), NetError> {
    if url.scheme() != "https" {
        return refused("https only");
    }
    if !url.username().is_empty() || url.password().is_some() {
        return refused("a name or a password in the address");
    }
    let Some(host) = url.host_str() else {
        return refused("no host");
    };
    let Some(hosts) = hosts else {
        return Ok(());
    };
    if url.port().is_some() {
        return refused("another port");
    }
    let fits = |h: &&str| match h.strip_prefix('.') {
        Some(under) => host == under || host.strip_suffix(under).is_some_and(|s| s.ends_with('.')),
        None => host == *h,
    };
    if hosts.iter().any(fits) {
        Ok(())
    } else {
        refused("a host that is not allowed")
    }
}

fn headers(r: &Request<'_>) -> Result<HeaderMap, NetError> {
    let mut m = HeaderMap::new();
    for (name, value) in &r.headers {
        let (Ok(n), Ok(v)) = (
            HeaderName::from_bytes(name.as_bytes()),
            HeaderValue::from_bytes(value.as_bytes()),
        ) else {
            return refused("a header that is none");
        };
        // (the last of one name, as setRequestProperty)
        m.insert(n, v);
    }
    Ok(m)
}

/// Sends it and reads the whole answer, on this thread.
pub fn send(r: &Request<'_>) -> Result<Answer, NetError> {
    let Ok(mut url) = Url::parse(r.url) else {
        return refused("not an address");
    };
    allowed(&url, r.hosts)?;
    let Ok(method) = Method::from_bytes(r.method.as_bytes()) else {
        return refused("a method that is none");
    };
    let mut headers = headers(r)?;
    let client = client(r.connect_ms)?;
    let runtime = RUNTIME.as_ref().map_err(|e| NetError::Failed(e.clone()))?;
    let read = Duration::from_millis(r.read_ms);
    runtime.block_on(async {
        for _ in 0..=MOST_REDIRECTS {
            let mut q = client.request(method.clone(), url.clone()).headers(headers.clone());
            if let Some(b) = &r.body {
                q = q.body(b.clone());
            }
            let sent = timeout(Duration::from_millis(r.connect_ms) + read, q.send());
            let mut a = sent.await.map_err(|_| NetError::Timeout)?.map_err(failed)?;
            if r.follow
                && let Some(next) = moved(&url, &a)
            {
                allowed(&next, r.hosts)?;
                if next.host_str() != url.host_str() {
                    headers.remove("cookie");
                    headers.remove("authorization");
                }
                url = next;
                continue;
            }
            if a.content_length().is_some_and(|n| n > r.most as u64) {
                return Err(NetError::TooLong);
            }
            let mut body = Vec::new();
            while let Some(piece) = timeout(read, a.chunk())
                .await
                .map_err(|_| NetError::Timeout)?
                .map_err(failed)?
            {
                if body.len() + piece.len() > r.most {
                    return Err(NetError::TooLong);
                }
                body.extend_from_slice(&piece);
            }
            let text = |v: &HeaderValue| String::from_utf8_lossy(v.as_bytes()).into_owned();
            return Ok(Answer {
                code: a.status().as_u16(),
                headers: a
                    .headers()
                    .iter()
                    .map(|(n, v)| (n.as_str().to_owned(), text(v)))
                    .collect(),
                body,
            });
        }
        Err(NetError::Failed("too many redirects".into()))
    })
}

/// Where the answer sends us, when it does.
fn moved(from: &Url, a: &reqwest::Response) -> Option<Url> {
    if !matches!(a.status().as_u16(), 300..=303 | 307 | 308) {
        return None;
    }
    from.join(a.headers().get("location")?.to_str().ok()?).ok()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn ok(url: &str, hosts: Option<&[&str]>) -> bool {
        Url::parse(url).is_ok_and(|u| allowed(&u, hosts).is_ok())
    }

    #[test]
    fn only_https() {
        assert!(ok("https://a.example/x", None));
        assert!(ok("HTTPS://A.example/x", None));
        for u in [
            "http://a.example/",
            "ftp://a.example/",
            "file:///etc/passwd",
            "ws://a.example/",
            "a.example",
            "",
        ] {
            assert!(!ok(u, None), "{u}");
        }
        assert_eq!(send(&Request::get("http://a.example/", 1, 1)), refused("https only"));
        assert_eq!(send(&Request::api("GET", "http://a.example/")), refused("https only"));
    }

    #[test]
    fn only_the_hosts_named() {
        let spotify: Option<&[&str]> = Some(&["api.spotify.com"]);
        assert!(ok("https://api.spotify.com/v1/me", spotify));
        assert!(ok("https://API.Spotify.com:443/v1/me", spotify));
        for u in [
            "https://api.spotify.com.evil.example/",
            "https://evil.example/api.spotify.com",
            "https://xapi.spotify.com/",
            "https://a.api.spotify.com/",
            "https://api.spotify.com@evil.example/",
            "https://evil.example#@api.spotify.com/",
            "https://evil.example\\@api.spotify.com/",
            "https://api.spotify.com:8443/",
            "https://user:pw@api.spotify.com/",
            "https://api.spotify.com%2eevil.example/",
            "https:evil.example/https://api.spotify.com/",
        ] {
            assert!(!ok(u, spotify), "{u}");
        }
    }

    #[test]
    fn a_host_and_what_is_under_it() {
        let google: Option<&[&str]> = Some(&[".googlevideo.com"]);
        assert!(ok("https://googlevideo.com/", google));
        assert!(ok("https://rr1---sn.googlevideo.com/videoplayback", google));
        assert!(!ok("https://notgooglevideo.com/", google));
        assert!(!ok("https://googlevideo.com.evil.example/", google));
    }

    #[test]
    fn a_header_cannot_carry_another() {
        let r = Request::get("https://a.example/", 1, 1).header("X-A", "1\r\nCookie: x");
        assert_eq!(send(&r), refused("a header that is none"));
        assert_eq!(
            headers(&Request::get("https://a.example/", 1, 1).header("X-A", "밤")).map(|m| m.len()),
            Ok(1)
        );
    }
}
