//! A window with one web page in it, for finding a song's lyrics (the phone's `LyricsBrowser`): Siren's own bar on top, which shows
//! where the page is and has the button that links it, and the page below.
//!
//! The page is anybody's. It has no way into the app: what the app wants to know it reads itself ([`WebBrowser::read`]). Only https
//! opens, a new window opens in this one, nothing is downloaded and no file is handed over, and no address is passed on to another
//! program. It runs in an engine of its own, in a folder of its own and in private: it never sees a sign-in made in the app's other pages
//! ([`crate::web`]), and nothing of it is left once the window is shut.

use crate::DesktopError;
use std::sync::Arc;

/// Told on the window's own thread: return quickly.
#[uniffi::export(with_foreign)]
pub trait BrowserListener: Send + Sync {
    /// The bar said this (its own words, see `lyrics_bar.html`).
    fn said(&self, message: String);
    /// The page is here now, and whether there is a page before it.
    fn at(&self, address: String, back: bool);
    /// What [`WebBrowser::read`]'s script came to, as JSON, and the page's address when it was asked.
    fn answered(&self, address: String, value: String);
    /// The page wanted to go to what does not open here; only its scheme ("http", "intent").
    fn refused(&self, scheme: String);
    /// The window is shut: by the user or by [`WebBrowser::end`] (None), or because the page's process ended (`why`).
    fn closed(&self, why: Option<String>);
    /// It could not be opened, and there is no window.
    fn failed(&self, reason: String);
}

/// The window's own words and looks.
#[derive(uniffi::Record)]
pub struct BrowserLook {
    pub title: String,
    /// The file (.ico) with the app's own icon; None: Windows' for a window without one.
    pub icon: Option<String>,
    /// The bar's page (HTML). It says things with `nonce` in front.
    pub bar: String,
    pub nonce: String,
    pub dark: bool,
    /// The bar's colour, 0xRRGGBB: what stands there until it is drawn.
    pub ground: u32,
}

#[derive(uniffi::Object)]
pub struct WebBrowser(os::Shown);

#[uniffi::export]
impl WebBrowser {
    /// Opens it on `address`. `dir`: this browser's own folder, which no other page of the app may use.
    #[uniffi::constructor]
    pub fn open(
        dir: String,
        address: String,
        look: BrowserLook,
        listener: Arc<dyn BrowserListener>,
    ) -> Result<Arc<Self>, DesktopError> {
        let address = rules::in_app_target(&address).ok_or_else(|| DesktopError::Refused {
            reason: "not https".to_owned(),
        })?;
        os::Shown::open(dir, address, look, listener).map(|s| Arc::new(Self(s)))
    }

    /// Runs a script in the bar.
    pub fn show(&self, script: String) {
        self.0.show(script);
    }

    /// Runs a script in the page, which reads it: [`BrowserListener::answered`] is told what it came to.
    pub fn read(&self, script: String) {
        self.0.read(script);
    }

    /// The page before.
    pub fn back(&self) {
        self.0.back();
    }

    /// Shuts the window.
    pub fn end(&self) {
        self.0.end();
    }
}

#[cfg_attr(not(windows), allow(dead_code))]
mod rules {
    /// Where a link to `url` leads in here, as on the phone (`LyricsBrowser.inAppTarget`): https to itself, an app link to its https
    /// fallback, and nothing else anywhere.
    pub fn in_app_target(url: &str) -> Option<String> {
        if starts(url, "https://") {
            return Some(url.to_owned());
        }
        if !starts(url, "intent:") {
            return None;
        }
        let fallback = url
            .split("S.browser_fallback_url=")
            .skip(1)
            .map(|rest| rest.split(';').next().unwrap_or_default())
            .find(|a| !a.is_empty())?;
        decoded(fallback).filter(|a| starts(a, "https://"))
    }

    /// What `url` begins with, for the log: never the address itself.
    pub fn scheme(url: &str) -> String {
        let s = url.split(':').next().unwrap_or_default();
        let named = s.len() <= 32 && s.bytes().all(|b| b.is_ascii_alphanumeric() || b"+-.".contains(&b));
        if named && s.len() < url.len() {
            s.to_ascii_lowercase()
        } else {
            "?".to_owned()
        }
    }

    fn starts(text: &str, with: &str) -> bool {
        text.get(..with.len()).is_some_and(|t| t.eq_ignore_ascii_case(with))
    }

    /// As Java's URLDecoder: `+` is a space, and a broken `%` is no address.
    fn decoded(text: &str) -> Option<String> {
        let mut out = Vec::with_capacity(text.len());
        let mut bytes = text.bytes();
        while let Some(b) = bytes.next() {
            out.push(match b {
                b'+' => b' ',
                b'%' => {
                    let (a, b) = (hex(bytes.next()?)?, hex(bytes.next()?)?);
                    a << 4 | b
                }
                b => b,
            });
        }
        Some(String::from_utf8_lossy(&out).into_owned())
    }

    fn hex(b: u8) -> Option<u8> {
        char::from(b).to_digit(16).and_then(|d| u8::try_from(d).ok())
    }

    /// The window's size on a screen of `width` by `height` (both logical): room for a page, never the whole screen.
    pub fn size(width: f64, height: f64) -> (f64, f64) {
        ((width * 0.9).min(1040.0), (height * 0.82).min(780.0))
    }

    #[cfg(test)]
    mod tests {
        use super::*;

        /// The phone's own table (`LyricsBrowserTest`).
        #[test]
        fn only_https_opens() {
            for (url, to) in [
                (
                    "https://gall.dcinside.com/x?a=1",
                    Some("https://gall.dcinside.com/x?a=1"),
                ),
                ("HTTPS://namu.wiki/w/x", Some("HTTPS://namu.wiki/w/x")),
                (
                    "intent://www.youtube.com/watch?v=abc#Intent;scheme=https;package=com.google.android.youtube;\
                     S.browser_fallback_url=https%3A%2F%2Fwww.youtube.com%2Fwatch%3Fv%3Dabc;end",
                    Some("https://www.youtube.com/watch?v=abc"),
                ),
                ("intent://x#Intent;scheme=https;end", None),
                ("intent://x#Intent;S.browser_fallback_url=http%3A%2F%2Fx.com;end", None),
                ("intent://x#Intent;S.browser_fallback_url=intent%3A%2F%2Fx;end", None),
                ("intent://x#Intent;S.browser_fallback_url=https%3;end", None),
                ("vnd.youtube:abc", None),
                ("market://details?id=x", None),
                ("http://example.com/x", None),
                ("file:///c:/users/x.txt", None),
                ("javascript:alert(1)", None),
                ("data:text/html,x", None),
                ("blob:https://example.com/x", None),
                ("view-source:https://example.com/", None),
                ("ms-settings:privacy", None),
                ("siren://bar/", None),
                ("about:blank", None),
                ("//example.com", None),
                ("한글", None),
                ("", None),
            ] {
                assert_eq!(in_app_target(url).as_deref(), to, "{url}");
            }
        }

        #[test]
        fn only_the_scheme_is_told() {
            assert_eq!(scheme("intent://secret?token=1"), "intent");
            assert_eq!(scheme("HTTP://example.com/a"), "http");
            assert_eq!(scheme("no scheme at all"), "?");
            assert_eq!(scheme("a b:c"), "?");
            assert_eq!(scheme(""), "?");
        }

        /// (why: `web.rs`, `events`)
        #[test]
        fn one_place_makes_every_event_loop() {
            let made = concat!("EventLoop", "Builder::");
            let src = std::path::Path::new(env!("CARGO_MANIFEST_DIR")).join("src");
            let places: Vec<(String, usize)> = std::fs::read_dir(src)
                .unwrap()
                .map(|f| f.unwrap().path())
                .filter(|f| f.extension().is_some_and(|e| e == "rs"))
                .map(|f| {
                    let n = std::fs::read_to_string(&f).unwrap().matches(made).count();
                    (f.file_name().unwrap().to_string_lossy().into_owned(), n)
                })
                .filter(|(_, n)| *n > 0)
                .collect();
            assert_eq!(places, [("web.rs".to_owned(), 1)]);
        }

        #[test]
        fn the_window_fits_the_screen() {
            assert_eq!(size(2560.0, 1440.0), (1040.0, 780.0));
            // the ROG Ally at 150 %
            let (w, h) = size(1280.0, 720.0);
            assert!(w == 1040.0 && h < 600.0, "{w} {h}");
        }
    }
}

#[cfg(windows)]
pub(crate) mod os {
    use super::{BrowserListener, BrowserLook, rules};
    use crate::DesktopError;
    use crate::web::os::{Ask as Any, builder_of, ends, events, html, sealed};
    use crate::web::rules::message;
    use std::sync::Arc;
    use std::sync::mpsc::channel;
    use tao::dpi::{LogicalPosition, LogicalSize, PhysicalPosition};
    use tao::event::{Event, WindowEvent};
    use tao::event_loop::{ControlFlow, EventLoopProxy, EventLoopWindowTarget};
    use tao::platform::run_return::EventLoopExtRunReturn;
    use tao::platform::windows::IconExtWindows;
    use tao::window::{Icon, Theme, Window, WindowBuilder};
    use webview2_com::Microsoft::Web::WebView2::Win32::ICoreWebView2;
    use webview2_com::{
        HistoryChangedEventHandler, NewWindowRequestedEventHandler, SourceChangedEventHandler, take_pwstr,
    };
    use windows_core::{BOOL, PWSTR};
    use wry::http::Request;
    use wry::{Rect, WebContext, WebView, WebViewBuilderExtWindows, WebViewExtWindows};

    pub(crate) enum Ask {
        Show(String),
        Read(String),
        Load(String),
        Back,
        End,
        /// The page's process ended.
        Died(String),
    }

    /// The bar's height, as `lyrics_bar.html` has it.
    const BAR: f64 = 44.0;
    /// As the app's other pages ([`crate::web`]), but a page here is a stranger's: Windows' check for harmful sites stays on, and nothing
    /// plays before the user presses something.
    const ENGINE: &str = "--disable-features=msWebOOUI,msPdfOOUI,HardwareMediaKeyHandling";
    /// Both in private: neither is written down.
    const PAGES: &str = "lyrics-pages";
    const BAR_PROFILE: &str = "lyrics-bar";
    /// In every frame before the page's own scripts: no window to pick one of the user's files opens, and none to print.
    const NO_FILES: &str = r"(() => {
        const file = e => e instanceof HTMLInputElement && e.type === 'file';
        addEventListener('click', e => { if (e.composedPath().some(file)) { e.preventDefault(); e.stopImmediatePropagation(); } }, true);
        for (const name of ['click', 'showPicker']) {
            const own = HTMLInputElement.prototype[name] || HTMLElement.prototype[name];
            HTMLInputElement.prototype[name] = function () { if (!file(this)) return own.call(this); };
        }
        for (const name of ['showOpenFilePicker', 'showSaveFilePicker', 'showDirectoryPicker']) delete window[name];
        window.print = () => {};
    })()";

    /// The way to the window's thread. A window that is shut wants nothing.
    #[derive(Clone)]
    struct Asks(EventLoopProxy<Any>);

    impl Asks {
        fn send(&self, what: Ask) {
            let _ = self.0.send_event(Any::Lyrics(what));
        }
    }

    pub struct Shown(Asks);

    struct Views {
        bar: WebView,
        page: WebView,
        window: Window,
    }

    impl Shown {
        pub fn open(
            dir: String,
            address: String,
            look: BrowserLook,
            listener: Arc<dyn BrowserListener>,
        ) -> Result<Self, DesktopError> {
            let (made, proxy) = channel();
            std::thread::Builder::new()
                .name("siren-lyrics-web".to_owned())
                .spawn(move || run(dir, &address, look, &listener, |p| made.send(p).is_ok()))
                .map_err(|e| DesktopError::Refused { reason: e.to_string() })?;
            proxy.recv().map(Self).map_err(|_| DesktopError::Refused {
                reason: "the window's thread ended".to_owned(),
            })
        }

        pub fn show(&self, script: String) {
            self.0.send(Ask::Show(script));
        }

        pub fn read(&self, script: String) {
            self.0.send(Ask::Read(script));
        }

        pub fn back(&self) {
            self.0.send(Ask::Back);
        }

        pub fn end(&self) {
            self.0.send(Ask::End);
        }
    }

    impl Drop for Shown {
        fn drop(&mut self) {
            self.end();
        }
    }

    /// The window's life, on its own thread.
    fn run(
        dir: String,
        address: &str,
        look: BrowserLook,
        listener: &Arc<dyn BrowserListener>,
        made: impl FnOnce(Asks) -> bool,
    ) {
        let mut windows = events();
        let ask = Asks(windows.create_proxy());
        if !made(ask.clone()) {
            return;
        }
        let mut context = WebContext::new(Some(dir.into()));
        let views = match views(&windows, &mut context, address, look, &ask, listener) {
            Ok(v) => v,
            Err(e) => return listener.failed(e),
        };
        let mut why = None;
        windows.run_return(|event, _, flow| {
            *flow = ControlFlow::Wait;
            match event {
                Event::UserEvent(Any::Lyrics(Ask::Show(script))) => {
                    let _ = views.bar.evaluate_script(&script);
                }
                Event::UserEvent(Any::Lyrics(Ask::Read(script))) => {
                    let (listener, at) = (listener.clone(), source(&views.page.webview()));
                    let _ = views
                        .page
                        .evaluate_script_with_callback(&script, move |v| listener.answered(at.clone(), v));
                }
                Event::UserEvent(Any::Lyrics(Ask::Load(address))) => {
                    let _ = views.page.load_url(&address);
                }
                Event::UserEvent(Any::Lyrics(Ask::Back)) => {
                    let _ = views.page.go_back();
                    let _ = views.page.focus();
                }
                Event::UserEvent(Any::Lyrics(Ask::Died(reason))) => {
                    why = Some(reason);
                    *flow = ControlFlow::Exit;
                }
                Event::UserEvent(Any::Lyrics(Ask::End))
                | Event::WindowEvent {
                    event: WindowEvent::CloseRequested,
                    ..
                } => *flow = ControlFlow::Exit,
                Event::WindowEvent {
                    event: WindowEvent::Resized(_) | WindowEvent::ScaleFactorChanged { .. },
                    ..
                } => {
                    let (bar, page) = places(&views.window);
                    let _ = views.bar.set_bounds(bar);
                    let _ = views.page.set_bounds(page);
                }
                Event::WindowEvent {
                    event: WindowEvent::Focused(true),
                    ..
                } => {
                    let _ = views.page.focus();
                }
                _ => {}
            }
        });
        drop(views);
        listener.closed(why);
    }

    fn views(
        windows: &EventLoopWindowTarget<Any>,
        context: &mut WebContext,
        address: &str,
        look: BrowserLook,
        ask: &Asks,
        listener: &Arc<dyn BrowserListener>,
    ) -> Result<Views, String> {
        let window = window(windows, &look)?;
        let (bar_at, page_at) = places(&window);
        let bar = bar(&window, context, look, bar_at, listener.clone()).map_err(|e| e.to_string())?;
        let page = page(&window, context, page_at, ask, listener.clone()).map_err(|e| e.to_string())?;
        sealed(&page)
            .and_then(|()| follow(&page, ask, listener))
            .map_err(|e| e.to_string())?;
        // (only now: what `sealed` sets holds from the next page on)
        page.load_url(address).map_err(|e| e.to_string())?;
        let _ = page.focus();
        Ok(Views { bar, page, window })
    }

    /// In the middle of the screen the user is at.
    fn window(windows: &EventLoopWindowTarget<Any>, look: &BrowserLook) -> Result<Window, String> {
        let screen = windows
            .cursor_position()
            .ok()
            .and_then(|p| windows.monitor_from_point(p.x, p.y))
            .or_else(|| windows.primary_monitor());
        let mut builder = WindowBuilder::new()
            .with_title(&look.title)
            .with_window_icon(look.icon.as_ref().and_then(|f| Icon::from_path(f, None).ok()))
            .with_theme(Some(if look.dark { Theme::Dark } else { Theme::Light }))
            .with_background_color(rgb(look.ground))
            .with_min_inner_size(LogicalSize::new(480.0, 320.0));
        if let Some(s) = screen {
            let (scale, whole) = (s.scale_factor(), s.size());
            let (w, h) = rules::size(f64::from(whole.width) / scale, f64::from(whole.height) / scale);
            let at = PhysicalPosition::new(
                f64::from(s.position().x) + (f64::from(whole.width) - w * scale) / 2.0,
                f64::from(s.position().y) + (f64::from(whole.height) - (h + BAR) * scale) / 2.0,
            );
            builder = builder.with_inner_size(LogicalSize::new(w, h)).with_position(at);
        }
        let window = builder.build(windows).map_err(|e| e.to_string())?;
        // (Windows may open it behind the app's own)
        window.set_focus();
        Ok(window)
    }

    fn rgb(c: u32) -> (u8, u8, u8, u8) {
        let [_, r, g, b] = c.to_be_bytes();
        (r, g, b, 255)
    }

    /// Where the bar and the page stand.
    fn places(window: &Window) -> (Rect, Rect) {
        let all = window.inner_size().to_logical::<f64>(window.scale_factor());
        let place = |y: f64, height: f64| Rect {
            position: LogicalPosition::new(0.0, y).into(),
            size: LogicalSize::new(all.width, height).into(),
        };
        (place(0.0, BAR), place(BAR, (all.height - BAR).max(0.0)))
    }

    /// Siren's own: the only one of the two that is heard.
    fn bar(
        window: &Window,
        context: &mut WebContext,
        look: BrowserLook,
        at: Rect,
        listener: Arc<dyn BrowserListener>,
    ) -> wry::Result<WebView> {
        let is_bar = |to: &str| to == "siren://bar/" || to.starts_with("https://siren.bar/");
        builder_of(context, ENGINE)
            .with_profile_name(BAR_PROFILE)
            .with_incognito(true)
            .with_default_context_menus(false)
            .with_background_color(rgb(look.ground))
            .with_bounds(at)
            .with_https_scheme(true)
            .with_custom_protocol("siren".to_owned(), move |_, _| html(&look.bar))
            .with_url("siren://bar/")
            .with_navigation_handler(move |to| is_bar(&to))
            .with_ipc_handler(move |r: Request<String>| {
                let own = is_bar(&r.uri().to_string());
                if let Some(m) = message(&look.nonce, r.body()).filter(|_| own) {
                    listener.said(m.to_owned());
                }
            })
            .build_as_child(window)
    }

    /// The page, still empty.
    fn page(
        window: &Window,
        context: &mut WebContext,
        at: Rect,
        ask: &Asks,
        listener: Arc<dyn BrowserListener>,
    ) -> wry::Result<WebView> {
        let ask = ask.clone();
        // (no handler for new windows here: without one wry opens none, and `follow` brings them in here)
        builder_of(context, ENGINE)
            .with_profile_name(PAGES)
            .with_incognito(true)
            .with_default_context_menus(false)
            .with_hotkeys_zoom(true)
            .with_back_forward_navigation_gestures(true)
            .with_bounds(at)
            .with_initialization_script(NO_FILES)
            .with_navigation_handler(move |to| open(&to, false, &ask, &*listener))
            .build_as_child(window)
    }

    /// Whether the page itself may go to `to`. An app link's https address, and one a `new` window was for, are opened in its place.
    fn open(to: &str, new: bool, ask: &Asks, listener: &dyn BrowserListener) -> bool {
        match rules::in_app_target(to) {
            Some(t) if t == to && !new => return true,
            Some(t) => {
                ask.send(Ask::Load(t));
            }
            None if to == "about:blank" => {}
            None => listener.refused(rules::scheme(to)),
        }
        false
    }

    /// Has the listener told where the page is, brings a window it opens in here, and shuts this one when the page's process ends.
    fn follow(view: &WebView, ask: &Asks, listener: &Arc<dyn BrowserListener>) -> windows_core::Result<()> {
        let page = view.webview();
        let (one, other) = (listener.clone(), listener.clone());
        let moved = SourceChangedEventHandler::create(Box::new(move |page, _| {
            tell(page.as_ref(), &*one);
            Ok(())
        }));
        let turned = HistoryChangedEventHandler::create(Box::new(move |page, _| {
            tell(page.as_ref(), &*other);
            Ok(())
        }));
        let (window_ask, window_listener) = (ask.clone(), listener.clone());
        let window = NewWindowRequestedEventHandler::create(Box::new(move |_, what| {
            let Some(what) = what else { return Ok(()) };
            let (mut to, mut pressed) = (PWSTR::null(), BOOL::default());
            // SAFETY: called on the engine's own thread with the event it handed over; both outlive the calls, and `take_pwstr` frees
            // the text.
            let to = unsafe {
                what.SetHandled(true)?;
                what.IsUserInitiated(&mut pressed)?;
                what.Uri(&mut to)?;
                take_pwstr(to)
            };
            // (one the user did not ask for is an advertisement's)
            if pressed.as_bool() {
                open(&to, true, &window_ask, &*window_listener);
            }
            Ok(())
        }));
        let mut token = 0;
        // SAFETY: `page` is alive (its WebView is borrowed), this is the thread that made it, `token` outlives the calls, and the engine
        // keeps the handlers itself.
        unsafe {
            page.add_SourceChanged(&moved, &mut token)?;
            page.add_HistoryChanged(&turned, &mut token)?;
            page.add_NewWindowRequested(&window, &mut token)?;
        }
        let ask = ask.clone();
        ends(view, false, move |why| {
            ask.send(Ask::Died(why));
        })
    }

    fn tell(page: Option<&ICoreWebView2>, listener: &dyn BrowserListener) {
        let Some(page) = page else { return };
        let mut back = BOOL::default();
        // SAFETY: `page` is the one the engine called about, on its own thread, and `back` outlives the call.
        let known = unsafe { page.CanGoBack(&mut back) }.is_ok();
        listener.at(source(page), known && back.as_bool());
    }

    /// The address of the page that is shown.
    fn source(page: &ICoreWebView2) -> String {
        let mut at = PWSTR::null();
        // SAFETY: `page` is alive, this is the thread that made it, and `take_pwstr` frees the text.
        unsafe { page.Source(&mut at) }
            .map(|()| take_pwstr(at))
            .unwrap_or_default()
    }
}

/// The player's loop and this window's run side by side: each hears what it was asked itself.
#[cfg(all(test, windows))]
#[test]
fn two_event_loops_hear_their_own() {
    use crate::web::os::{Ask, events};
    use std::sync::mpsc::channel;
    use tao::event::Event;
    use tao::event_loop::ControlFlow;
    use tao::platform::run_return::EventLoopExtRunReturn;
    let start = || {
        let ((made, proxy), (heard, hears)) = (channel(), channel());
        std::thread::spawn(move || {
            let mut events = events();
            made.send(events.create_proxy()).unwrap();
            events.run_return(|event, _, flow| {
                *flow = ControlFlow::Wait;
                match event {
                    Event::UserEvent(Ask::Close) => *flow = ControlFlow::Exit,
                    Event::UserEvent(Ask::Run(what)) => heard.send(what).unwrap(),
                    Event::UserEvent(Ask::Lyrics(os::Ask::Show(what))) => heard.send(what + " in the window").unwrap(),
                    _ => {}
                }
            });
        });
        (proxy.recv().unwrap(), hears)
    };
    let ((player, player_hears), (window, window_hears)) = (start(), start());
    for i in 0..3 {
        window
            .send_event(Ask::Lyrics(os::Ask::Show(format!("w{i}"))))
            .ok()
            .unwrap();
        player.send_event(Ask::Run(format!("p{i}"))).ok().unwrap();
        let soon = std::time::Duration::from_secs(10);
        assert_eq!(window_hears.recv_timeout(soon).unwrap(), format!("w{i} in the window"));
        assert_eq!(player_hears.recv_timeout(soon).unwrap(), format!("p{i}"));
    }
    for one in [player, window] {
        one.send_event(Ask::Close).ok().unwrap();
    }
}

#[cfg(not(windows))]
mod os {
    use super::{BrowserListener, BrowserLook};
    use crate::DesktopError;
    use std::sync::Arc;

    pub struct Shown;

    impl Shown {
        pub fn open(_: String, _: String, _: BrowserLook, _: Arc<dyn BrowserListener>) -> Result<Self, DesktopError> {
            Err(DesktopError::Missing {
                reason: "Windows only".to_owned(),
            })
        }

        pub fn show(&self, _: String) {}
        pub fn read(&self, _: String) {}
        pub fn back(&self) {}
        pub fn end(&self) {}
    }
}
