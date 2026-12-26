//! The client itself: reqwest over rustls with ring, HTTP/1.1.

use std::collections::HashMap;
use std::error::Error as _;
use std::net::{IpAddr, Ipv4Addr, Ipv6Addr};
use std::pin::pin;
use std::sync::atomic::Ordering;
use std::sync::{Arc, LazyLock, Mutex, PoisonError};
use std::time::Duration;

use reqwest::header::{HeaderMap, HeaderName, HeaderValue};
use reqwest::{Client, ClientBuilder, Method, Url, redirect};
use rustls::ClientConfig;
use rustls::crypto::{CryptoProvider, ring};
use tokio::runtime::{Builder, Runtime};
use tokio::time::timeout;

use crate::trust::Asked;
use crate::{Answer, Family, NetError, Request, Trust};

/// As `HttpURLConnection`.
const MOST_REDIRECTS: usize = 20;
/// How long the one kind of address asked for ([`Request::over`]) is waited for before the other may be taken.
const OVER_MS: u64 = 4000;
/// How often a request looks whether it is still wanted ([`Request::stop`]).
pub(crate) const LOOK: Duration = Duration::from_millis(50);

#[derive(Default)]
struct Shared {
    agent: String,
    trust: Option<Arc<dyn Trust>>,
    /// One for each connect timeout and kind of address, which are a client's and not a request's.
    clients: HashMap<(u64, Option<Family>), Client>,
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

fn client(connect_ms: u64, over: Option<Family>) -> Result<Client, NetError> {
    let connect_ms = if over.is_some() {
        connect_ms.min(OVER_MS)
    } else {
        connect_ms
    };
    let mut s = SHARED.lock().unwrap_or_else(PoisonError::into_inner);
    if let Some(c) = s.clients.get(&(connect_ms, over)) {
        return Ok(c.clone());
    }
    let c = builder(&s, connect_ms, over)?.build().map_err(failed)?;
    s.clients.insert((connect_ms, over), c.clone());
    Ok(c)
}

fn builder(s: &Shared, connect_ms: u64, over: Option<Family>) -> Result<ClientBuilder, NetError> {
    let mut b = Client::builder()
        .https_only(true)
        .http1_only()
        .http1_title_case_headers()
        .redirect(redirect::Policy::none())
        .connect_timeout(Duration::from_millis(connect_ms))
        // (any address of that kind: only the server's addresses of the same kind are tried)
        .local_address(over.map(|f| match f {
            Family::V4 => IpAddr::V4(Ipv4Addr::UNSPECIFIED),
            Family::V6 => IpAddr::V6(Ipv6Addr::UNSPECIFIED),
        }));
    if let Ok(a) = HeaderValue::from_str(&s.agent)
        && !s.agent.is_empty()
    {
        b = b.user_agent(a);
    }
    let ring = Arc::new(provider());
    Ok(match &s.trust {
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
    })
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
    let mut over = r.over;
    let mut web = client(r.connect_ms, over)?;
    let runtime = RUNTIME.as_ref().map_err(|e| NetError::Failed(e.clone()))?;
    let read = Duration::from_millis(r.read_ms);
    let whole = async {
        for _ in 0..=MOST_REDIRECTS {
            let mut q = web.request(method.clone(), url.clone()).headers(headers.clone());
            if let Some(b) = &r.body {
                q = q.body(b.clone());
            }
            let sent = timeout(Duration::from_millis(r.connect_ms) + read, q.send());
            let mut a = match sent.await.map_err(|_| NetError::Timeout)? {
                // (no connection, so nothing was sent: over the other kind of address then)
                Err(e) if over.is_some() && e.is_connect() => {
                    over = None;
                    web = client(r.connect_ms, None)?;
                    continue;
                }
                a => a.map_err(failed)?,
            };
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
    };
    let Some(stop) = r.stop else {
        return runtime.block_on(whole);
    };
    runtime.block_on(async {
        let mut whole = pin!(whole);
        loop {
            if stop.load(Ordering::Relaxed) {
                return Err(NetError::Failed("stopped".into()));
            }
            if let Ok(answer) = timeout(LOOK, whole.as_mut()).await {
                return answer;
            }
        }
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

    /// A server of plain connections here, and how many came by now.
    fn here() -> (u16, impl Fn() -> usize) {
        let l = std::net::TcpListener::bind("127.0.0.1:0").unwrap();
        l.set_nonblocking(true).unwrap();
        let port = l.local_addr().unwrap().port();
        (port, move || std::iter::from_fn(|| l.accept().ok()).count())
    }

    #[test]
    fn only_the_kind_of_address_asked_for() {
        let (port, came) = here();
        let both = [([0, 0, 0, 0, 0, 0, 0, 1], port).into(), ([127, 0, 0, 1], port).into()];
        let ask = |over| {
            let b = builder(&Shared::default(), 1000, over).unwrap();
            let c = b.no_proxy().resolve_to_addrs("two.example", &both).build().unwrap();
            let sent = c.get(format!("https://two.example:{port}/")).send();
            // (nobody speaks TLS here: whether it connected is what counts)
            let sent = async { timeout(Duration::from_millis(1500), sent).await };
            let sent = RUNTIME.as_ref().unwrap().block_on(sent);
            sent.map(|a| a.unwrap_err().is_connect())
        };
        assert_eq!(ask(Some(Family::V6)), Ok(true));
        assert_eq!(came(), 0, "the server's other address is not tried");
        _ = ask(Some(Family::V4));
        assert_eq!(came(), 1);
    }

    #[test]
    fn the_other_kind_when_the_one_asked_for_does_not_connect() {
        let (port, came) = here();
        let url = format!("https://127.0.0.1:{port}/");
        let r = Request {
            over: Some(Family::V6),
            ..Request::get(&url, 500, 1)
        };
        assert!(send(&r).is_err());
        assert_eq!(came(), 1);
    }

    /// Nobody answers; whoever asked no longer wants it.
    #[test]
    fn a_request_ends_when_it_is_no_longer_wanted() {
        let (port, _came) = here();
        let url = format!("https://127.0.0.1:{port}/");
        let stop = std::sync::atomic::AtomicBool::new(false);
        let r = Request {
            stop: Some(&stop),
            ..Request::get(&url, 5000, 5000)
        };
        let began = std::time::Instant::now();
        std::thread::scope(|s| {
            s.spawn(|| {
                std::thread::sleep(Duration::from_millis(150));
                stop.store(true, Ordering::Relaxed);
            });
            assert_eq!(send(&r), Err(NetError::Failed("stopped".into())));
        });
        assert!(began.elapsed() < Duration::from_millis(2000));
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
