//! Spotify's official Web Playback SDK in a hidden WebView2, as the phone plays it in a hidden WebView. Two pages at most:
//! the player (hidden, Siren's own page, the only one that can talk to the app) and Spotify's sign-in (a window, only while
//! signing in). The rules of the phone's `WebPlaybackGuard`: the player never leaves its page, every message carries the
//! nonce, and the sign-in opens nothing but the hosts it needs.

use crate::DesktopError;
use std::sync::Arc;

/// Told on the browser's own thread: return quickly.
#[uniffi::export(with_foreign)]
pub trait WebListener: Send + Sync {
    /// The player page said something ([`WebPlayer::open`]'s nonce already checked and taken off).
    fn said(&self, message: String);
    /// Spotify's sign-in came back; the whole address, with the one-use code. The window is closed.
    fn signed_in(&self, address: String);
    /// The user closed the sign-in window.
    fn sign_in_closed(&self);
    /// The sign-in wanted to go to a host that is not on the list; the host only.
    fn host_refused(&self, host: String);
    /// The browser engine could not be started or a page could not be made.
    fn failed(&self, reason: String);
}

/// The version of the WebView2 on this PC.
#[uniffi::export]
pub fn web_engine_version() -> Result<String, DesktopError> {
    os::version()
}

#[derive(uniffi::Object)]
pub struct WebPlayer(os::Pages);

#[uniffi::export]
impl WebPlayer {
    /// Starts the browser engine and loads `page` (HTML) hidden. `data_dir`: where the engine keeps its files. `nonce`: what
    /// the page puts, with a tab, in front of every message.
    #[uniffi::constructor]
    pub fn open(data_dir: String, page: String, nonce: String, listener: Arc<dyn WebListener>) -> Arc<Self> {
        Arc::new(Self(os::Pages::open(data_dir, page, nonce, listener)))
    }

    /// Runs a script in the player page.
    pub fn run(&self, script: String) {
        self.0.run(script);
    }

    /// Shows Spotify's sign-in page in a window of its own, with nothing kept of it afterwards.
    pub fn sign_in(&self, address: String, title: String) {
        self.0.sign_in(address, title);
    }

    /// Whether the player page is making sound, as the browser engine itself sees it. None when it does not answer.
    pub fn sounding(&self) -> Option<bool> {
        self.0.sounding()
    }

    /// Ends both pages and the engine's thread. (`close` is what UniFFI calls letting go of this object.)
    pub fn end(&self) {
        self.0.close();
    }
}

#[cfg_attr(not(windows), allow(dead_code))]
mod rules {
    /// Where the player page lives: a name that is never looked up, answered by the app itself.
    const PLAYER: &str = "siren.player";
    /// The return address the users' own Spotify developer apps already have (the phone's).
    pub const RETURN: &str = "sirenmusic://callback";
    /// Spotify's sign-in and the accounts it can be signed in with.
    const SIGN_IN: [&str; 5] = ["spotify.com", "google.com", "youtube.com", "apple.com", "facebook.com"];

    /// The host of an https address, lower case; none for anything else.
    pub fn host(address: &str) -> Option<String> {
        let (scheme, rest) = address.split_once("://")?;
        if !scheme.eq_ignore_ascii_case("https") {
            return None;
        }
        let authority = rest.split(['/', '?', '#', '\\']).next()?;
        // ("https://spotify.com@elsewhere/" goes elsewhere)
        let host = authority.rsplit('@').next()?.split(':').next()?;
        (!host.is_empty()).then(|| host.to_ascii_lowercase())
    }

    pub fn is_player(address: &str) -> bool {
        host(address).as_deref() == Some(PLAYER)
    }

    pub fn may_sign_in_at(address: &str) -> bool {
        host(address).is_some_and(|h| {
            SIGN_IN
                .iter()
                .any(|s| h == *s || h.strip_suffix(s).is_some_and(|r| r.ends_with('.')))
        })
    }

    pub fn is_return(address: &str) -> bool {
        address
            .strip_prefix(RETURN)
            .is_some_and(|r| r.is_empty() || r.starts_with(['?', '/', '#']))
    }

    /// The message without its nonce; none when the nonce is not `nonce`.
    pub fn message<'a>(nonce: &str, said: &'a str) -> Option<&'a str> {
        let (n, rest) = said.split_once('\t')?;
        let same = n.len() == nonce.len() && n.bytes().zip(nonce.bytes()).fold(0, |d, (a, b)| d | (a ^ b)) == 0;
        (same && !nonce.is_empty()).then_some(rest)
    }

    #[cfg(test)]
    mod tests {
        use super::*;

        #[test]
        fn the_player_stays_on_its_page() {
            assert!(is_player("https://siren.player/"));
            assert!(!is_player("http://siren.player/"));
            assert!(!is_player("https://siren.player.example.com/"));
            assert!(!is_player("https://siren.player@example.com/"));
            assert!(!is_player("about:blank"));
        }

        #[test]
        fn signing_in_opens_the_listed_hosts_only() {
            assert!(may_sign_in_at("https://accounts.spotify.com/authorize?x=1"));
            assert!(may_sign_in_at("https://ACCOUNTS.google.com/"));
            assert!(may_sign_in_at("https://spotify.com"));
            assert!(!may_sign_in_at("http://accounts.spotify.com/"));
            assert!(!may_sign_in_at("https://notspotify.com/"));
            assert!(!may_sign_in_at("https://spotify.com.example.org/"));
            assert!(!may_sign_in_at("https://spotify.com@example.org/"));
            assert!(!may_sign_in_at("https://example.org\\.spotify.com/"));
            assert!(!may_sign_in_at("file:///c:/x"));
        }

        #[test]
        fn only_spotifys_return_counts_as_one() {
            assert!(is_return("sirenmusic://callback?code=1&state=2"));
            assert!(is_return("sirenmusic://callback/?code=1"));
            assert!(!is_return("sirenmusic://callback.example.org/?code=1"));
            assert!(!is_return("https://callback?code=1"));
        }

        #[test]
        fn a_message_needs_the_nonce() {
            assert_eq!(message("abc", "abc\tready"), Some("ready"));
            assert_eq!(message("abc", "abc\ta\tb"), Some("a\tb"));
            assert_eq!(message("abc", "abd\tready"), None);
            assert_eq!(message("abc", "ready"), None);
            assert_eq!(message("", "\tready"), None);
        }
    }
}

#[cfg(windows)]
mod os {
    use super::{WebListener, rules};
    use crate::DesktopError;
    use std::sync::mpsc::{Sender, channel};
    use std::sync::{Arc, Mutex, PoisonError};
    use std::time::Duration;
    use tao::dpi::LogicalSize;
    use tao::event::{Event, WindowEvent};
    use tao::event_loop::{ControlFlow, EventLoopBuilder, EventLoopProxy, EventLoopWindowTarget};
    use tao::platform::run_return::EventLoopExtRunReturn;
    use tao::platform::windows::{EventLoopBuilderExtWindows, WindowBuilderExtWindows};
    use tao::window::{Window, WindowBuilder};
    use webview2_com::Microsoft::Web::WebView2::Win32::ICoreWebView2_8;
    use windows_core::{BOOL, Interface};
    use wry::http::{Request, Response, header};
    use wry::{PermissionResponse, WebContext, WebView, WebViewBuilder, WebViewBuilderExtWindows, WebViewExtWindows};

    enum Ask {
        Run(String),
        SignIn(String, String),
        SignedIn,
        Sounding(Sender<Option<bool>>),
        Close,
    }

    /// The pages live on a thread of their own: WebView2 answers only the thread that made it.
    pub struct Pages(Mutex<Option<EventLoopProxy<Ask>>>);

    pub fn version() -> Result<String, DesktopError> {
        wry::webview_version().map_err(|e| DesktopError::Missing { reason: e.to_string() })
    }

    impl Pages {
        pub fn open(data_dir: String, page: String, nonce: String, listener: Arc<dyn WebListener>) -> Self {
            let (tell, told) = channel();
            let said = listener.clone();
            let thread = std::thread::Builder::new().name("siren-web".to_owned()).spawn(move || {
                let mut events = EventLoopBuilder::<Ask>::with_user_event().with_any_thread(true).build();
                let ask = events.create_proxy();
                let _ = tell.send(ask.clone());
                let mut context = WebContext::new(Some(data_dir.into()));
                let player = match player(&events, &mut context, page, nonce, listener.clone()) {
                    Ok(p) => p,
                    Err(e) => return listener.failed(e),
                };
                let mut sign_in: Option<(WebView, Window)> = None;
                events.run_return(move |event, windows, flow| {
                    *flow = ControlFlow::Wait;
                    match event {
                        Event::UserEvent(Ask::Run(script)) => {
                            if let Err(e) = player.0.evaluate_script(&script) {
                                listener.failed(e.to_string());
                            }
                        }
                        Event::UserEvent(Ask::SignIn(address, title)) => {
                            match window(windows, &mut context, address, title, &ask, listener.clone()) {
                                Ok(w) => sign_in = Some(w),
                                Err(e) => listener.failed(e),
                            }
                        }
                        Event::UserEvent(Ask::SignedIn) => sign_in = None,
                        Event::UserEvent(Ask::Sounding(tell)) => {
                            let _ = tell.send(sounding(&player.0));
                        }
                        Event::UserEvent(Ask::Close) => *flow = ControlFlow::Exit,
                        Event::WindowEvent {
                            event: WindowEvent::CloseRequested,
                            window_id,
                            ..
                        } if sign_in.as_ref().is_some_and(|(_, w)| w.id() == window_id) => {
                            sign_in = None;
                            listener.sign_in_closed();
                        }
                        _ => {}
                    }
                });
            });
            if let Err(e) = thread {
                said.failed(e.to_string());
            }
            Self(Mutex::new(told.recv().ok()))
        }

        fn ask(&self, what: Ask) {
            if let Some(p) = self.0.lock().unwrap_or_else(PoisonError::into_inner).as_ref() {
                // (an engine that has ended does not answer, which is what its caller sees)
                let _ = p.send_event(what);
            }
        }

        pub fn run(&self, script: String) {
            self.ask(Ask::Run(script));
        }

        pub fn sign_in(&self, address: String, title: String) {
            self.ask(Ask::SignIn(address, title));
        }

        pub fn sounding(&self) -> Option<bool> {
            let (tell, told) = channel();
            self.ask(Ask::Sounding(tell));
            told.recv_timeout(Duration::from_secs(2)).ok().flatten()
        }

        pub fn close(&self) {
            self.ask(Ask::Close);
            *self.0.lock().unwrap_or_else(PoisonError::into_inner) = None;
        }
    }

    /// wry's own, and without the media keys: Siren answers them itself (`controls.rs`), and Windows would show the page as a
    /// second player beside it.
    const ENGINE: &str = "--disable-features=msWebOOUI,msPdfOOUI,msSmartScreenProtection,HardwareMediaKeyHandling \
                          --autoplay-policy=no-user-gesture-required";

    /// Both pages share one browser engine, which takes only one set of these.
    fn builder<'a>(context: &'a mut WebContext) -> WebViewBuilder<'a> {
        WebViewBuilder::new_with_web_context(context)
            .with_autoplay(true)
            .with_devtools(false)
            .with_permission_handler(|_| PermissionResponse::Deny)
            .with_download_started_handler(|_, _| false)
            .with_general_autofill_enabled(false)
            .with_browser_accelerator_keys(false)
            .with_additional_browser_args(ENGINE)
    }

    fn player(
        windows: &EventLoopWindowTarget<Ask>,
        context: &mut WebContext,
        page: String,
        nonce: String,
        listener: Arc<dyn WebListener>,
    ) -> Result<(WebView, Window), String> {
        let window = WindowBuilder::new()
            .with_visible(false)
            .with_skip_taskbar(true)
            .with_inner_size(LogicalSize::new(320, 240))
            .build(windows)
            .map_err(|e| e.to_string())?;
        let view = builder(context)
            .with_https_scheme(true)
            .with_custom_protocol("siren".to_owned(), move |_, _| {
                Response::builder()
                    .header(header::CONTENT_TYPE, "text/html; charset=utf-8")
                    .body(page.clone().into_bytes().into())
                    .unwrap_or_default()
            })
            .with_url("siren://player/")
            .with_navigation_handler(|to| rules::is_player(&to) || to == "siren://player/")
            .with_new_window_req_handler(|_, _| wry::NewWindowResponse::Deny)
            .with_ipc_handler(move |r: Request<String>| {
                let own = rules::is_player(&r.uri().to_string());
                if let Some(m) = rules::message(&nonce, r.body()).filter(|_| own) {
                    listener.said(m.to_owned());
                }
            })
            .build(&window)
            .map_err(|e| e.to_string())?;
        Ok((view, window))
    }

    fn window(
        windows: &EventLoopWindowTarget<Ask>,
        context: &mut WebContext,
        address: String,
        title: String,
        ask: &EventLoopProxy<Ask>,
        listener: Arc<dyn WebListener>,
    ) -> Result<(WebView, Window), String> {
        let window = WindowBuilder::new()
            .with_title(title)
            .with_inner_size(LogicalSize::new(520, 760))
            .build(windows)
            .map_err(|e| e.to_string())?;
        let ask = ask.clone();
        let view = builder(context)
            .with_https_scheme(true)
            .with_incognito(true)
            .with_url(address)
            .with_navigation_handler(move |to| {
                if rules::is_return(&to) {
                    listener.signed_in(to);
                    let _ = ask.send_event(Ask::SignedIn);
                    return false;
                }
                let ok = rules::may_sign_in_at(&to);
                if !ok {
                    listener.host_refused(rules::host(&to).unwrap_or_else(|| "not https".to_owned()));
                }
                ok
            })
            .build(&window)
            .map_err(|e| e.to_string())?;
        Ok((view, window))
    }

    fn sounding(view: &WebView) -> Option<bool> {
        let page = view.webview().cast::<ICoreWebView2_8>().ok()?;
        let mut on = BOOL::default();
        // SAFETY: `page` is alive (its WebView is borrowed), this is the thread that made it, and `on` outlives the call.
        unsafe { page.IsDocumentPlayingAudio(&mut on) }.ok()?;
        Some(on.as_bool())
    }
}

#[cfg(not(windows))]
mod os {
    use super::WebListener;
    use crate::DesktopError;
    use std::sync::Arc;

    pub struct Pages;

    pub fn version() -> Result<String, DesktopError> {
        Err(DesktopError::Missing {
            reason: "Windows only".to_owned(),
        })
    }

    impl Pages {
        pub fn open(_: String, _: String, _: String, listener: Arc<dyn WebListener>) -> Self {
            listener.failed("Windows only".to_owned());
            Self
        }

        pub fn run(&self, _: String) {}

        pub fn sign_in(&self, _: String, _: String) {}

        pub fn sounding(&self) -> Option<bool> {
            None
        }

        pub fn close(&self) {}
    }
}
