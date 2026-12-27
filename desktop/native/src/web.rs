//! Spotify's official Web Playback SDK in a hidden WebView2, as the phone plays it in a hidden WebView: the player (hidden,
//! Siren's own page) and Spotify's sign-in (a window, only while signing in). The rules of the phone's `WebPlaybackGuard`:
//! the player never leaves its page, every message carries the nonce, and the sign-in opens nothing but the hosts it needs.
//!
//! YouTube Music's two pages live in the same engine: Google's sign-in (the phone's `YtmLogin`) and the hidden page its
//! `YtmBotGuard` runs in, Siren's own text under YouTube's address; that page asks the network for nothing of YouTube's.
//!
//! And open.spotify.com, the phone's hidden page of it ([`WebPlayer::site`]), in a profile of its own: nobody's, or the user's once
//! they signed in on Spotify's own page there ([`WebPlayer::sign_in_site`]; the phone's `SpotifyOpen.signIn`). The session stays in the
//! engine: of its cookie the app is told only whether there is one. The one exception is its way to another of the user's own Sirens
//! or from one ([`WebPlayer::site_session`], [`WebPlayer::site_session_put`]; docs/ACCOUNT_HANDOVER_PLAN.md), when they ask for that.
//!
//! And Google's results for a lyrics search, as the phone's `GoogleSearch` reads them ([`WebPlayer::results`]): a hidden page that no
//! sign-in here is known to, and that keeps nothing.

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

/// A hidden page of the app's own ([`WebPlayer::page`]). Told on the browser's own thread: return quickly.
#[uniffi::export(with_foreign)]
pub trait PageListener: Send + Sync {
    fn loaded(&self);
    fn said(&self, message: String);
    /// It could not be made.
    fn failed(&self, reason: String);
}

/// Google's sign-in for YouTube Music. Told on the browser's own thread: return quickly.
#[uniffi::export(with_foreign)]
pub trait AccountListener: Send + Sync {
    /// Signed in: YouTube Music's cookie, a secret. The window is closed; the sign-in stays in a profile of its own in the
    /// engine, apart from Spotify's pages, so that it can be renewed there ([`WebPlayer::renew_youtube`]).
    fn signed_in(&self, cookie: String);
    fn closed(&self);
    /// The host only.
    fn host_refused(&self, host: String);
    fn failed(&self, reason: String);
}

/// open.spotify.com in a hidden page ([`WebPlayer::site`]). Told on the browser's own thread: return quickly.
#[uniffi::export(with_foreign)]
pub trait SiteListener: Send + Sync {
    /// The page said something: its nonce is the caller's to check.
    fn said(&self, message: String);
    /// What a script came to, as JSON ([`WebPlayer::site_run`]).
    fn answered(&self, ask: u32, value: String);
    /// The page wanted to go to another host, which it may not; the host only.
    fn host_refused(&self, host: String);
    /// The page is loaded, and somebody is signed in there or not.
    fn session(&self, there: bool);
    /// It could not be made, or its engine has ended.
    fn failed(&self, reason: String);
}

/// Spotify's sign-in for open.spotify.com ([`WebPlayer::sign_in_site`]). Told on the browser's own thread: return quickly.
#[uniffi::export(with_foreign)]
pub trait SessionListener: Send + Sync {
    /// A page of this host is loaded.
    fn at(&self, host: String);
    /// Signed in, and the window is closed. The session stays in the engine.
    fn signed_in(&self);
    /// The window was closed without it.
    fn closed(&self);
    /// The host only.
    fn host_refused(&self, host: String);
    fn failed(&self, reason: String);
}

/// The user's sign-in to Spotify for another of their devices ([`WebPlayer::sign_in_other`]). Told on the browser's own thread: return
/// quickly.
#[uniffi::export(with_foreign)]
pub trait GrantListener: Send + Sync {
    /// It came back; the whole address, with the one-use code. The window is closed.
    fn returned(&self, address: String);
    /// The window was closed without it.
    fn closed(&self);
    /// The host only.
    fn host_refused(&self, host: String);
    fn failed(&self, reason: String);
}

/// The session of open.spotify.com, on its way out of the engine or into it. Told once, on the browser's own thread: return quickly.
#[uniffi::export(with_foreign)]
pub trait PassListener: Send + Sync {
    /// The session that is there now, a secret; without `dc`: none.
    fn there(&self, dc: Option<String>, key: Option<String>);
    fn failed(&self, reason: String);
}

/// Google's results in a hidden page ([`WebPlayer::results`]). Told on the browser's own thread: return quickly.
#[uniffi::export(with_foreign)]
pub trait ResultsListener: Send + Sync {
    /// The page is loaded, and this is where it is.
    fn loaded(&self, address: String);
    /// What [`WebPlayer::results_read`]'s script came to, as JSON.
    fn answered(&self, value: String);
    /// The page wanted to go to another host, which it may not; the host only.
    fn host_refused(&self, host: String);
    /// It could not be made, or its engine has ended.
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

    /// Shows Spotify's sign-in at `address` for another of the user's devices, in a window of its own beside [`Self::sign_in`]'s. `kept`:
    /// as who is signed in to open.spotify.com here, so that nobody types it again; else with nothing kept of it. One that stands open
    /// is closed first, and its listener told nothing.
    pub fn sign_in_other(&self, address: String, title: String, kept: bool, listener: Arc<dyn GrantListener>) {
        self.0.sign_in_other(address, title, kept, listener);
    }

    /// Closes that window; its listener is told nothing.
    pub fn sign_in_other_end(&self) {
        self.0.sign_in_other_end();
    }

    /// Loads `page` (HTML) hidden as if it were `https://www.youtube.com/`; its scripts speak through `window.ipc`. `id`: the
    /// caller's own name for it.
    pub fn page(&self, id: u32, page: String, listener: Arc<dyn PageListener>) {
        self.0.page(id, page, listener);
    }

    pub fn page_run(&self, id: u32, script: String) {
        self.0.page_run(id, script);
    }

    pub fn page_end(&self, id: u32) {
        self.0.page_end(id);
    }

    /// Shows Google's sign-in from `address` on in a window of its own, until YouTube Music has an account.
    pub fn sign_in_youtube(&self, address: String, title: String, listener: Arc<dyn AccountListener>) {
        self.0.sign_in_youtube(address, title, listener);
    }

    /// Loads YouTube Music unseen where the user signed in to it, which has Google renew the sign-in as in any browser, and
    /// tells its cookie as it is then; `closed`: no account is there.
    pub fn renew_youtube(&self, listener: Arc<dyn AccountListener>) {
        self.0.renew_youtube(listener);
    }

    /// Forgets the sign-in to YouTube Music, its cookies and all its pages kept.
    pub fn forget_youtube(&self) {
        self.0.forget_youtube();
    }

    /// Makes a hidden page for `https://open.spotify.com/`, empty until [`Self::site_load`]. It shares nothing with the player, its
    /// sign-in and YouTube; its own sign-in is [`Self::sign_in_site`]. `script` runs first in every document of that site, and in
    /// nothing else. No sound, no pictures, no other site. `id`: the caller's own name for it.
    pub fn site(&self, id: u32, script: String, listener: Arc<dyn SiteListener>) {
        self.0.site(id, script, listener);
    }

    /// The page goes to `address`, if that is on its site.
    pub fn site_load(&self, id: u32, address: String) {
        self.0.site_load(id, address);
    }

    /// Runs a script in the page; `ask`: [`SiteListener::answered`] is told what it came to.
    pub fn site_run(&self, id: u32, script: String, ask: Option<u32>) {
        self.0.site_run(id, script, ask);
    }

    pub fn site_end(&self, id: u32) {
        self.0.site_end(id);
    }

    /// Shows Spotify's sign-in for open.spotify.com in a window of its own, until there is a session. One that stands open comes to
    /// the front, and `listener` is told nothing.
    pub fn sign_in_site(&self, title: String, listener: Arc<dyn SessionListener>) {
        self.0.sign_in_site(title, listener);
    }

    /// Forgets who signed in to open.spotify.com, its cookies and all that was kept of it; an open sign-in is closed. The hidden
    /// pages are the caller's to end first.
    pub fn forget_site(&self) {
        self.0.forget_site();
    }

    /// Tells the session of open.spotify.com, for the user's own way of it to another of their devices and for nothing else.
    pub fn site_session(&self, listener: Arc<dyn PassListener>) {
        self.0.site_session(listener);
    }

    /// Whoever was signed in to open.spotify.com is not any more, and the session of these two cookies is there instead; `listener` is
    /// told what is there then. The hidden pages are the caller's to end first.
    pub fn site_session_put(&self, dc: String, key: Option<String>, listener: Arc<dyn PassListener>) {
        if rules::is_cookie(&dc) && key.as_deref().is_none_or(rules::is_cookie) {
            self.0.site_session_put(dc, key, listener);
        } else {
            listener.failed("not a cookie".to_owned());
        }
    }

    /// Loads Google's results page at `address` unseen: www.google.com and no other site, no pictures, no sound, and no way from the page
    /// into the app. Nobody is signed in there: it shares nothing with the other pages, YouTube's sign-in least of all, and what it kept
    /// is gone with it ([`Self::results_end`]). `id`: the caller's own name for it.
    pub fn results(&self, id: u32, address: String, listener: Arc<dyn ResultsListener>) {
        self.0.results(id, address, listener);
    }

    /// Runs a script in that page, which reads it: [`ResultsListener::answered`] is told what it came to.
    pub fn results_read(&self, id: u32, script: String) {
        self.0.results_read(id, script);
    }

    pub fn results_end(&self, id: u32) {
        self.0.results_end(id);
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
pub(crate) mod rules {
    /// The browser's profiles besides its first one, which the player and the pages without a name here have.
    pub mod profile {
        /// Of open.spotify.com and its sign-in, where the session is kept.
        pub const OPEN_SPOTIFY: &str = "open-spotify";
        /// Where the sign-in to YouTube Music is kept.
        pub const YOUTUBE: &str = "youtube";
        /// Of Google's results, in private: nothing of it is written down, and it ends with its last page.
        pub const GOOGLE_RESULTS: &str = "google-results";
    }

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

    /// YouTube Music, whose cookie the app asks its lists with.
    pub const MUSIC: &str = "https://music.youtube.com/";

    pub fn is_youtube_page(address: &str) -> bool {
        host(address).as_deref() == Some("www.youtube.com")
    }

    /// Spotify's web player and no other page of Spotify's (the phone's `OpenReader.shouldAllowNavigation`).
    pub fn is_open_spotify(address: &str) -> bool {
        host(address).as_deref() == Some("open.spotify.com")
    }

    /// Where its sign-in starts (the phone's `SpotifyOpen.SIGN_IN`).
    pub const OPEN_SPOTIFY_LOGIN: &str =
        "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F";
    pub const OPEN_SPOTIFY: &str = "https://open.spotify.com/";

    /// Spotify's own pages only (the phone's `SpotifyOpen.allowedInSignIn`): not those of Google, Facebook or Apple.
    pub fn may_sign_in_to_site_at(address: &str) -> bool {
        host(address).is_some_and(|h| within(&h, "spotify.com"))
    }

    /// A cookie with a session of open.spotify.com in it (the phone's `SpotifyOpen.signedIn`).
    pub fn has_session(cookie: &str) -> bool {
        cookie
            .split("; ")
            .any(|c| c.split_once('=').is_some_and(|(n, v)| n == "sp_dc" && !v.is_empty()))
    }

    /// The two of `cookie` that a session is: the second may be missing, and without the first there is none.
    pub fn session(cookie: &str) -> (Option<String>, Option<String>) {
        let of = |name: &str| {
            cookie
                .split("; ")
                .filter_map(|c| c.split_once('='))
                .find(|(n, v)| *n == name && is_cookie(v))
                .map(|(_, v)| v.to_owned())
        };
        match of("sp_dc") {
            Some(dc) => (Some(dc), of("sp_key")),
            None => (None, None),
        }
    }

    /// What a cookie's value may be (RFC 6265).
    pub fn is_cookie(value: &str) -> bool {
        (1..=4000).contains(&value.len())
            && value
                .bytes()
                .all(|b| matches!(b, b'!'..=b'~') && !b"\",;\\".contains(&b))
    }

    /// `script` for the site's own page: the engine runs it in the frames of other sites within it, too.
    pub fn on_open_spotify(script: &str) -> String {
        format!("if (window === window.top && location.origin === 'https://open.spotify.com') {{\n{script}\n}}")
    }

    /// Google's own results page and no other site (the phone's `GoogleSearch.allowed`).
    pub fn is_google(address: &str) -> bool {
        host(address).as_deref() == Some("www.google.com")
    }

    fn within(host: &str, site: &str) -> bool {
        host == site || host.strip_suffix(site).is_some_and(|r| r.ends_with('.'))
    }

    /// The pages Google's sign-in may walk through (the phone's `YtmLogin.isAllowed`).
    pub fn may_sign_in_to_youtube_at(address: &str) -> bool {
        host(address).is_some_and(|h| {
            within(&h, "google.com")
                || within(&h, "youtube.com")
                || h.ends_with(".gstatic.com")
                || h.ends_with(".googleusercontent.com")
                || h.strip_prefix("accounts.google.").is_some_and(|r| {
                    !r.is_empty() && r.len() <= 6 && r.bytes().all(|b| b.is_ascii_lowercase() || b == b'.')
                })
        })
    }

    /// A page of YouTube after the sign-in: its cookie may be read there.
    pub fn on_youtube(address: &str) -> bool {
        host(address).is_some_and(|h| within(&h, "youtube.com"))
    }

    /// YouTube's own page with no account cookie yet: on to YouTube Music, whose page sets it.
    pub fn wants_music(address: &str) -> bool {
        on_youtube(address) && !address.starts_with(MUSIC) && !address.contains("/signin")
    }

    /// A cookie with an account in it (the phone's `YtmAuth.sapisid`).
    pub fn has_account(cookie: &str) -> bool {
        cookie.split("; ").any(|c| {
            c.split_once('=')
                .is_some_and(|(n, v)| (n == "SAPISID" || n == "__Secure-3PAPISID") && !v.is_empty())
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
        fn youtubes_sign_in_opens_googles_hosts_only() {
            for ok in [
                "https://accounts.google.com/ServiceLogin?x=1",
                "https://accounts.google.co.kr/x",
                "https://www.youtube.com/signin",
                "https://music.youtube.com/",
                "https://ssl.gstatic.com/x",
            ] {
                assert!(may_sign_in_to_youtube_at(ok), "{ok}");
            }
            for no in [
                "http://accounts.google.com/",
                "https://notgoogle.com/",
                "https://accounts.google.example.org/",
                "https://accounts.google.com@example.org/",
                "https://youtube.com.example.org/",
                "https://gstatic.com.example/",
                "file:///c:/x",
            ] {
                assert!(!may_sign_in_to_youtube_at(no), "{no}");
            }
        }

        #[test]
        fn an_account_is_looked_for_on_youtube_only() {
            assert!(on_youtube("https://m.youtube.com/"));
            assert!(!on_youtube(
                "https://accounts.google.com/?continue=https://music.youtube.com/"
            ));
            assert!(wants_music("https://www.youtube.com/"));
            assert!(!wants_music("https://www.youtube.com/signin?next=x"));
            assert!(!wants_music(MUSIC));
            assert!(has_account("YSC=a; SAPISID=b/c"));
            assert!(has_account("__Secure-3PAPISID=b"));
            assert!(!has_account("YSC=a; SAPISID="));
            assert!(!has_account("XSAPISID=a"));
        }

        #[test]
        fn the_web_player_stays_on_its_site() {
            assert!(is_open_spotify("https://open.spotify.com/"));
            assert!(is_open_spotify("https://OPEN.spotify.com/search?q=1"));
            for no in [
                "http://open.spotify.com/",
                "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F",
                "https://spotify.com/",
                "https://open.spotify.com.example.org/",
                "https://open.spotify.com@example.org/",
                "https://example.org/open.spotify.com",
                "https://example.org\\.open.spotify.com/",
                "about:blank",
                "file:///c:/x",
            ] {
                assert!(!is_open_spotify(no), "{no}");
            }
        }

        #[test]
        fn the_web_players_sign_in_opens_spotifys_hosts_only() {
            for ok in [
                OPEN_SPOTIFY_LOGIN,
                OPEN_SPOTIFY,
                "https://challenge.spotify.com/c/x",
                "https://www.spotify.com/kr-ko/password-reset/",
            ] {
                assert!(may_sign_in_to_site_at(ok), "{ok}");
            }
            for no in [
                "http://accounts.spotify.com/login",
                "https://accounts.google.com/o/oauth2/v2/auth",
                "https://www.facebook.com/v2.3/dialog/oauth",
                "https://appleid.apple.com/auth/authorize",
                "https://notspotify.com/",
                "https://accounts.spotify.com.example.org/",
                "https://accounts.spotify.com@example.org/",
                "https://example.org\\.spotify.com/",
                "sirenmusic://callback?code=1",
                "about:blank",
                "file:///c:/x",
            ] {
                assert!(!may_sign_in_to_site_at(no), "{no}");
            }
        }

        #[test]
        fn a_session_is_spotifys_own_cookie_with_something_in_it() {
            assert!(has_session("sp_t=a; sp_dc=b=c; sp_key=d"));
            assert!(has_session("sp_dc=b"));
            for no in ["", "sp_t=a", "sp_dc=", "xsp_dc=b", "sp_t=sp_dc=b", "SP_DC=b"] {
                assert!(!has_session(no), "{no}");
            }
        }

        #[test]
        fn of_the_cookies_only_the_session_is_passed_on() {
            let (dc, key) = (Some("b=c".to_owned()), Some("d".to_owned()));
            assert_eq!(session("sp_t=a; sp_dc=b=c; sp_key=d; sp_m=kr"), (dc.clone(), key));
            assert_eq!(session("sp_dc=b=c"), (dc.clone(), None));
            assert_eq!(session("sp_dc=b=c; sp_key=\"d\""), (dc, None));
            for no in ["", "sp_key=d", "sp_dc=", "xsp_dc=b", "sp_dc=a b"] {
                assert_eq!(session(no), (None, None), "{no}");
            }
        }

        #[test]
        fn nothing_else_of_a_cookie_is_written_with_its_value() {
            assert!(is_cookie("AQBx-_.~%2F+/="));
            let long = "a".repeat(4001);
            for no in [
                "",
                "a;b",
                "a; Domain=example.org",
                "a,b",
                "a\"",
                "a\\b",
                "a b",
                "a\r\nb",
                "é",
                &long,
            ] {
                assert!(!is_cookie(no), "{no}");
            }
        }

        #[test]
        fn its_script_is_for_its_own_page_only() {
            let s = on_open_spotify("a();");
            assert!(s.starts_with("if (window === window.top && location.origin === 'https://open.spotify.com') {"));
            assert!(s.ends_with("\na();\n}"));
        }

        #[test]
        fn the_results_page_shares_no_profile_with_a_sign_in() {
            use profile::{GOOGLE_RESULTS, OPEN_SPOTIFY, YOUTUBE};
            assert!(![OPEN_SPOTIFY, YOUTUBE, "Default", ""].contains(&GOOGLE_RESULTS));
        }

        #[test]
        fn the_results_page_stays_on_google() {
            for ok in [
                "https://www.google.com/search?hl=ko&num=10&q=x",
                "https://www.google.com/sorry/index?continue=x",
                "HTTPS://WWW.GOOGLE.COM/",
            ] {
                assert!(is_google(ok), "{ok}");
            }
            for no in [
                "http://www.google.com/search?q=x",
                "https://google.com/",
                "https://accounts.google.com/ServiceLogin",
                "https://consent.google.com/m?continue=x",
                "https://www.google.co.kr/",
                "https://www.google.com.example.org/",
                "https://www.google.com@example.org/",
                "https://example.org/www.google.com",
                "https://example.org\\.www.google.com/",
                "intent://www.google.com/#Intent;scheme=https;end",
                "about:blank",
                "javascript:alert(1)",
                "file:///c:/x",
                "",
            ] {
                assert!(!is_google(no), "{no}");
            }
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
pub(crate) mod os {
    use super::{
        AccountListener, GrantListener, PageListener, PassListener, ResultsListener, SessionListener, SiteListener,
        WebListener, rules, rules::profile,
    };
    use crate::DesktopError;
    use std::collections::HashMap;
    use std::sync::mpsc::{Sender, channel};
    use std::sync::{Arc, Mutex, PoisonError};
    use std::time::Duration;
    use tao::dpi::LogicalSize;
    use tao::event::{Event, WindowEvent};
    use tao::event_loop::{ControlFlow, EventLoop, EventLoopBuilder, EventLoopProxy, EventLoopWindowTarget};
    use tao::platform::run_return::EventLoopExtRunReturn;
    use tao::platform::windows::{EventLoopBuilderExtWindows, WindowBuilderExtWindows};
    use tao::window::{Window, WindowBuilder};
    use webview2_com::Microsoft::Web::WebView2::Win32::{
        COREWEBVIEW2_PDF_TOOLBAR_ITEMS_SAVE, COREWEBVIEW2_PDF_TOOLBAR_ITEMS_SAVE_AS, COREWEBVIEW2_PROCESS_FAILED_KIND,
        COREWEBVIEW2_PROCESS_FAILED_KIND_BROWSER_PROCESS_EXITED,
        COREWEBVIEW2_PROCESS_FAILED_KIND_RENDER_PROCESS_EXITED,
        COREWEBVIEW2_PROCESS_FAILED_KIND_RENDER_PROCESS_UNRESPONSIVE,
        COREWEBVIEW2_SERVER_CERTIFICATE_ERROR_ACTION_CANCEL, COREWEBVIEW2_WEB_RESOURCE_CONTEXT_IMAGE, ICoreWebView2_2,
        ICoreWebView2_8, ICoreWebView2_14, ICoreWebView2_18, ICoreWebView2Controller4, ICoreWebView2Cookie,
        ICoreWebView2CookieList, ICoreWebView2CookieManager, ICoreWebView2Settings7,
    };
    use webview2_com::{
        GetCookiesCompletedHandler, LaunchingExternalUriSchemeEventHandler, ProcessFailedEventHandler,
        ServerCertificateErrorDetectedEventHandler, WebResourceRequestedEventHandler, take_pwstr,
    };
    use windows_core::{BOOL, HSTRING, Interface, PWSTR, w};
    use wry::http::{Request, Response, header};
    use wry::{
        PageLoadEvent, PermissionResponse, WebContext, WebView, WebViewBuilder, WebViewBuilderExtWindows,
        WebViewExtWindows,
    };

    /// What an event loop of this process can be asked: the one here, and the lyrics window's own ([`Ask::Lyrics`]). See [`events`].
    pub(crate) enum Ask {
        Run(String),
        SignIn(String, String),
        SignedIn,
        Sounding(Sender<Option<bool>>),
        Page(u32, String, Arc<dyn PageListener>),
        PageRun(u32, String),
        PageEnd(u32),
        Site(u32, String, Arc<dyn SiteListener>),
        SiteLoad(u32, String),
        SiteRun(u32, String, Option<u32>),
        SiteEnd(u32),
        /// The hidden page with this number is loaded.
        SiteAt(u32),
        SiteSignIn(String, Arc<dyn SessionListener>),
        /// Spotify's sign-in for open.spotify.com came to this address.
        SiteSignInAt(String),
        SiteSignedIn,
        SiteForget,
        /// Another device's sign-in, with the session there is or as nobody.
        Grant(String, String, bool, Arc<dyn GrantListener>),
        GrantBack(u32, String),
        GrantEnd,
        /// The session of open.spotify.com is told, once this one is there, if one is given.
        SiteSession(Option<(String, Option<String>)>, Arc<dyn PassListener>),
        /// What there is of it is looked at through the page with this number, and put right if it is not what is to be there.
        SiteSessionLook(u32),
        /// That page has done its part.
        SiteSessionEnd(u32),
        Results(u32, String, Arc<dyn ResultsListener>),
        ResultsRead(u32, String),
        ResultsEnd(u32),
        Account(String, String, Arc<dyn AccountListener>),
        /// Google's sign-in came to this address.
        AccountAt(String),
        AccountToMusic,
        AccountKept(String),
        Renew(Arc<dyn AccountListener>),
        /// The page of the renewal with this number is there.
        RenewAt(u32),
        /// Its scripts had their time: the cookie is read.
        RenewRead(u32),
        RenewEnd(u32, String),
        Forget,
        Forgotten,
        Close,
        /// Of the window for a song's lyrics; never asked of the loop here.
        Lyrics(crate::browser::os::Ask),
    }

    /// The only place that makes an event loop, so that all of this process are asked in one type. Tao has Windows register its window
    /// classes once, with the code for the first loop's type: what a loop of another type was asked would be read as if it were the
    /// first one's (2026-12-26: its thread span for ever, and it is not sound).
    pub(crate) fn events() -> EventLoop<Ask> {
        EventLoopBuilder::<Ask>::with_user_event().with_any_thread(true).build()
    }

    /// Google's sign-in while it stands open.
    struct Account {
        view: WebView,
        window: Window,
        listener: Arc<dyn AccountListener>,
        sent_to_music: bool,
    }

    /// YouTube Music's page while the sign-in is renewed.
    struct Renewal {
        id: u32,
        view: WebView,
        _window: Window,
        listener: Arc<dyn AccountListener>,
    }

    /// open.spotify.com, hidden.
    struct Site {
        view: WebView,
        _window: Window,
        listener: Arc<dyn SiteListener>,
    }

    /// Its sign-in while it stands open.
    struct SiteSignIn {
        view: WebView,
        window: Window,
        listener: Arc<dyn SessionListener>,
    }

    /// Spotify's sign-in for another device while it stands open.
    struct Grant {
        id: u32,
        _view: WebView,
        window: Window,
        listener: Arc<dyn GrantListener>,
    }

    /// The empty page that a session of open.spotify.com goes in or out through.
    struct Pass {
        view: WebView,
        _window: Window,
        /// What is to be there; None: it is only told what is.
        put: Option<(String, Option<String>)>,
        looks: u32,
        listener: Arc<dyn PassListener>,
    }

    /// Google's results, hidden.
    struct Results {
        view: WebView,
        _window: Window,
        listener: Arc<dyn ResultsListener>,
    }

    /// How long the page has, once loaded, to have its cookies renewed (its scripts do that after the page itself is there).
    const SETTLE: Duration = Duration::from_secs(4);
    /// A page that never finishes loading is read, too.
    const RENEW: Duration = Duration::from_secs(25);

    /// The engine writes cookies down late, and a page opened in the profile soon after some went in had those of before (on Windows,
    /// 2026-12-27). So the page they went in through stays longer than that takes.
    const WRITTEN: Duration = Duration::from_secs(45);
    /// How long the engine has to do what it was told of its cookies, and how often that is looked at.
    const LOOK: Duration = Duration::from_millis(250);
    const LOOKS: u32 = 24;

    fn later(ask: &EventLoopProxy<Ask>, after: Duration, what: Ask) {
        let ask = ask.clone();
        let wait = move || {
            std::thread::sleep(after);
            let _ = ask.send_event(what);
        };
        let _ = std::thread::Builder::new()
            .name("siren-web-wait".to_owned())
            .spawn(wait);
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
                let mut events = events();
                let ask = events.create_proxy();
                let _ = tell.send(ask.clone());
                let mut context = WebContext::new(Some(data_dir.into()));
                let player = match player(&events, &mut context, page, nonce, listener.clone()) {
                    Ok(p) => p,
                    Err(e) => return listener.failed(e),
                };
                let mut sign_in: Option<(WebView, Window)> = None;
                let mut pages: HashMap<u32, (WebView, Window)> = HashMap::new();
                let mut sites: HashMap<u32, Site> = HashMap::new();
                let mut site_sign_in: Option<SiteSignIn> = None;
                let mut grant: Option<Grant> = None;
                let mut grants = 0;
                let mut passing: HashMap<u32, Pass> = HashMap::new();
                let mut passed = 0;
                let mut results: HashMap<u32, Results> = HashMap::new();
                let mut account: Option<Account> = None;
                let mut renewal: Option<Renewal> = None;
                let mut renewals = 0;
                let mut forgetting: Vec<(WebView, Window)> = Vec::new();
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
                        Event::UserEvent(Ask::Page(id, page, listener)) => {
                            match hidden(windows, &mut context, page, listener.clone()) {
                                Ok(p) => {
                                    pages.insert(id, p);
                                }
                                Err(e) => listener.failed(e),
                            }
                        }
                        Event::UserEvent(Ask::PageRun(id, script)) => {
                            // (one that ended answers nothing, which is what its caller waits for)
                            if let Some(p) = pages.get(&id) {
                                let _ = p.0.evaluate_script(&script);
                            }
                        }
                        Event::UserEvent(Ask::PageEnd(id)) => {
                            pages.remove(&id);
                        }
                        Event::UserEvent(Ask::Site(id, script, listener)) => {
                            match site(windows, &mut context, id, &script, &ask, listener.clone()) {
                                Ok((view, window)) => {
                                    let s = Site {
                                        view,
                                        _window: window,
                                        listener,
                                    };
                                    sites.insert(id, s);
                                }
                                Err(e) => listener.failed(e),
                            }
                        }
                        Event::UserEvent(Ask::SiteLoad(id, address)) => {
                            if let Some(s) = sites.get(&id).filter(|_| rules::is_open_spotify(&address)) {
                                let _ = s.view.load_url(&address);
                            }
                        }
                        Event::UserEvent(Ask::SiteRun(id, script, ask)) => {
                            // (as with the pages: one that ended answers nothing)
                            if let Some(s) = sites.get(&id) {
                                let _ = match ask {
                                    Some(ask) => {
                                        let listener = s.listener.clone();
                                        s.view
                                            .evaluate_script_with_callback(&script, move |v| listener.answered(ask, v))
                                    }
                                    None => s.view.evaluate_script(&script),
                                };
                            }
                        }
                        Event::UserEvent(Ask::SiteEnd(id)) => {
                            sites.remove(&id);
                        }
                        Event::UserEvent(Ask::SiteAt(id)) => {
                            if let Some(s) = sites.get(&id) {
                                let listener = s.listener.clone();
                                // (not known: nothing is said, and what was known stays)
                                let _ = cookie(&s.view, rules::OPEN_SPOTIFY, move |c| {
                                    listener.session(rules::has_session(&c));
                                });
                            }
                        }
                        Event::UserEvent(Ask::SiteSignIn(title, listener)) => {
                            if let Some(s) = &site_sign_in {
                                s.window.set_minimized(false);
                                s.window.set_focus();
                            } else {
                                match spotify(windows, &mut context, title, &ask, listener.clone()) {
                                    Ok((view, window)) => {
                                        // (Windows may open it behind the app's own, and then the button seems to do nothing)
                                        window.set_focus();
                                        site_sign_in = Some(SiteSignIn { view, window, listener });
                                    }
                                    Err(e) => listener.failed(e),
                                }
                            }
                        }
                        Event::UserEvent(Ask::SiteSignInAt(address)) => {
                            if let Some(s) = &site_sign_in {
                                s.listener.at(rules::host(&address).unwrap_or_default());
                                if rules::is_open_spotify(&address) {
                                    let ask = ask.clone();
                                    let read = cookie(&s.view, rules::OPEN_SPOTIFY, move |c| {
                                        if rules::has_session(&c) {
                                            let _ = ask.send_event(Ask::SiteSignedIn);
                                        }
                                    });
                                    if let Err(e) = read {
                                        s.listener.failed(e.to_string());
                                    }
                                }
                            }
                        }
                        Event::UserEvent(Ask::SiteSignedIn) => {
                            if let Some(s) = site_sign_in.take() {
                                s.listener.signed_in();
                            }
                        }
                        Event::UserEvent(Ask::SiteForget) => {
                            if let Some(s) = site_sign_in.take() {
                                s.listener.closed();
                            }
                            forgetting.extend(forget(windows, &mut context, profile::OPEN_SPOTIFY, &ask));
                        }
                        Event::UserEvent(Ask::Grant(address, title, kept, listener)) => {
                            grants += 1;
                            grant = None;
                            match other(
                                windows,
                                &mut context,
                                (grants, address, title, kept),
                                &ask,
                                listener.clone(),
                            ) {
                                Ok((view, window)) => {
                                    grant = Some(Grant {
                                        id: grants,
                                        _view: view,
                                        window,
                                        listener,
                                    });
                                }
                                Err(e) => listener.failed(e),
                            }
                        }
                        Event::UserEvent(Ask::GrantBack(id, address)) => {
                            if let Some(g) = grant.take_if(|g| g.id == id) {
                                g.listener.returned(address);
                            }
                        }
                        Event::UserEvent(Ask::GrantEnd) => grant = None,
                        Event::UserEvent(Ask::SiteSession(put, listener)) => {
                            passed += 1;
                            match empty(windows, &mut context, profile::OPEN_SPOTIFY) {
                                Ok((view, window)) => {
                                    let p = Pass {
                                        view,
                                        _window: window,
                                        put,
                                        looks: 0,
                                        listener,
                                    };
                                    passing.insert(passed, p);
                                    let _ = ask.send_event(Ask::SiteSessionLook(passed));
                                }
                                Err(e) => listener.failed(e),
                            }
                        }
                        Event::UserEvent(Ask::SiteSessionLook(id)) => {
                            if let Some(p) = passing.get_mut(&id) {
                                p.looks += 1;
                                if let Err(e) = look(p, id, &ask) {
                                    p.listener.failed(e.to_string());
                                    passing.remove(&id);
                                }
                            }
                        }
                        Event::UserEvent(Ask::SiteSessionEnd(id)) => {
                            passing.remove(&id);
                        }
                        Event::UserEvent(Ask::Results(id, address, listener)) => {
                            match google_results(windows, &mut context, &address, listener.clone()) {
                                Ok((view, window)) => {
                                    let r = Results {
                                        view,
                                        _window: window,
                                        listener,
                                    };
                                    results.insert(id, r);
                                }
                                Err(e) => listener.failed(e),
                            }
                        }
                        Event::UserEvent(Ask::ResultsRead(id, script)) => {
                            // (as with the pages: one that ended answers nothing)
                            if let Some(r) = results.get(&id) {
                                let listener = r.listener.clone();
                                let _ = r
                                    .view
                                    .evaluate_script_with_callback(&script, move |v| listener.answered(v));
                            }
                        }
                        Event::UserEvent(Ask::ResultsEnd(id)) => {
                            results.remove(&id);
                        }
                        Event::UserEvent(Ask::Account(address, title, listener)) => {
                            match google(windows, &mut context, address, title, &ask, listener.clone()) {
                                Ok((view, window)) => {
                                    account = Some(Account {
                                        view,
                                        window,
                                        listener,
                                        sent_to_music: false,
                                    });
                                }
                                Err(e) => listener.failed(e),
                            }
                        }
                        Event::UserEvent(Ask::AccountAt(address)) => {
                            if let Some(a) = account.as_ref().filter(|_| rules::on_youtube(&address)) {
                                let ask = ask.clone();
                                let read = cookie(&a.view, rules::MUSIC, move |cookie| {
                                    let _ = if rules::has_account(&cookie) {
                                        ask.send_event(Ask::AccountKept(cookie))
                                    } else if rules::wants_music(&address) {
                                        ask.send_event(Ask::AccountToMusic)
                                    } else {
                                        Ok(())
                                    };
                                });
                                if let Err(e) = read {
                                    a.listener.failed(e.to_string());
                                }
                            }
                        }
                        Event::UserEvent(Ask::AccountToMusic) => {
                            if let Some(a) = account.as_mut().filter(|a| !a.sent_to_music) {
                                a.sent_to_music = true;
                                let _ = a.view.load_url(rules::MUSIC);
                            }
                        }
                        Event::UserEvent(Ask::AccountKept(cookie)) => {
                            if let Some(a) = account.take() {
                                a.listener.signed_in(cookie);
                            }
                        }
                        Event::UserEvent(Ask::Renew(listener)) => {
                            renewals += 1;
                            let id = renewals;
                            if let Some(r) = renewal.take() {
                                r.listener.closed();
                            }
                            match music(windows, &mut context, id, &ask) {
                                Ok((view, window)) => {
                                    renewal = Some(Renewal {
                                        id,
                                        view,
                                        _window: window,
                                        listener,
                                    });
                                    later(&ask, RENEW, Ask::RenewRead(id));
                                }
                                Err(e) => listener.failed(e),
                            }
                        }
                        Event::UserEvent(Ask::RenewAt(id)) => later(&ask, SETTLE, Ask::RenewRead(id)),
                        Event::UserEvent(Ask::RenewRead(id)) => {
                            if let Some(r) = renewal.as_ref().filter(|r| r.id == id) {
                                let ask = ask.clone();
                                let read = cookie(&r.view, rules::MUSIC, move |cookie| {
                                    let _ = ask.send_event(Ask::RenewEnd(id, cookie));
                                });
                                if let Err(e) = read {
                                    r.listener.failed(e.to_string());
                                    renewal = None;
                                }
                            }
                        }
                        Event::UserEvent(Ask::RenewEnd(id, cookie)) => {
                            if let Some(r) = renewal.take_if(|r| r.id == id) {
                                if rules::has_account(&cookie) {
                                    r.listener.signed_in(cookie);
                                } else {
                                    r.listener.closed();
                                }
                            }
                        }
                        Event::UserEvent(Ask::Forget) => {
                            if let Some(r) = renewal.take() {
                                r.listener.closed();
                            }
                            forgetting.extend(forget(windows, &mut context, profile::YOUTUBE, &ask));
                        }
                        Event::UserEvent(Ask::Forgotten) => {
                            // (each has its own four seconds: the oldest is the one whose time is over)
                            if !forgetting.is_empty() {
                                forgetting.remove(0);
                            }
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
                        Event::WindowEvent {
                            event: WindowEvent::CloseRequested,
                            window_id,
                            ..
                        } if grant.as_ref().is_some_and(|g| g.window.id() == window_id) => {
                            if let Some(g) = grant.take() {
                                g.listener.closed();
                            }
                        }
                        Event::WindowEvent {
                            event: WindowEvent::CloseRequested,
                            window_id,
                            ..
                        } if account.as_ref().is_some_and(|a| a.window.id() == window_id) => {
                            if let Some(a) = account.take() {
                                a.listener.closed();
                            }
                        }
                        Event::WindowEvent {
                            event: WindowEvent::CloseRequested,
                            window_id,
                            ..
                        } if site_sign_in.as_ref().is_some_and(|s| s.window.id() == window_id) => {
                            if let Some(s) = site_sign_in.take() {
                                s.listener.closed();
                            }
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

        /// False: the engine has ended. (Then it does not answer, either, which is what most callers go by.)
        fn ask(&self, what: Ask) -> bool {
            let ask = self.0.lock().unwrap_or_else(PoisonError::into_inner);
            ask.as_ref().is_some_and(|p| p.send_event(what).is_ok())
        }

        pub fn run(&self, script: String) {
            self.ask(Ask::Run(script));
        }

        pub fn sign_in(&self, address: String, title: String) {
            self.ask(Ask::SignIn(address, title));
        }

        pub fn page(&self, id: u32, page: String, listener: Arc<dyn PageListener>) {
            self.ask(Ask::Page(id, page, listener));
        }

        pub fn page_run(&self, id: u32, script: String) {
            self.ask(Ask::PageRun(id, script));
        }

        pub fn page_end(&self, id: u32) {
            self.ask(Ask::PageEnd(id));
        }

        pub fn site(&self, id: u32, script: String, listener: Arc<dyn SiteListener>) {
            if !self.ask(Ask::Site(id, script, listener.clone())) {
                listener.failed("the engine has ended".to_owned());
            }
        }

        pub fn site_load(&self, id: u32, address: String) {
            self.ask(Ask::SiteLoad(id, address));
        }

        pub fn site_run(&self, id: u32, script: String, ask: Option<u32>) {
            self.ask(Ask::SiteRun(id, script, ask));
        }

        pub fn site_end(&self, id: u32) {
            self.ask(Ask::SiteEnd(id));
        }

        pub fn sign_in_site(&self, title: String, listener: Arc<dyn SessionListener>) {
            if !self.ask(Ask::SiteSignIn(title, listener.clone())) {
                listener.failed("the engine has ended".to_owned());
            }
        }

        pub fn forget_site(&self) {
            self.ask(Ask::SiteForget);
        }

        pub fn sign_in_other(&self, address: String, title: String, kept: bool, listener: Arc<dyn GrantListener>) {
            if !rules::may_sign_in_at(&address) {
                listener.failed("not Spotify's sign-in".to_owned());
            } else if !self.ask(Ask::Grant(address, title, kept, listener.clone())) {
                listener.failed("the engine has ended".to_owned());
            }
        }

        pub fn sign_in_other_end(&self) {
            self.ask(Ask::GrantEnd);
        }

        pub fn site_session(&self, listener: Arc<dyn PassListener>) {
            if !self.ask(Ask::SiteSession(None, listener.clone())) {
                listener.failed("the engine has ended".to_owned());
            }
        }

        pub fn site_session_put(&self, dc: String, key: Option<String>, listener: Arc<dyn PassListener>) {
            if !self.ask(Ask::SiteSession(Some((dc, key)), listener.clone())) {
                listener.failed("the engine has ended".to_owned());
            }
        }

        pub fn results(&self, id: u32, address: String, listener: Arc<dyn ResultsListener>) {
            if !rules::is_google(&address) {
                listener.failed("not Google's results".to_owned());
            } else if !self.ask(Ask::Results(id, address, listener.clone())) {
                listener.failed("the engine has ended".to_owned());
            }
        }

        pub fn results_read(&self, id: u32, script: String) {
            self.ask(Ask::ResultsRead(id, script));
        }

        pub fn results_end(&self, id: u32) {
            self.ask(Ask::ResultsEnd(id));
        }

        pub fn sign_in_youtube(&self, address: String, title: String, listener: Arc<dyn AccountListener>) {
            self.ask(Ask::Account(address, title, listener));
        }

        pub fn renew_youtube(&self, listener: Arc<dyn AccountListener>) {
            self.ask(Ask::Renew(listener));
        }

        pub fn forget_youtube(&self) {
            self.ask(Ask::Forget);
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

    /// All pages share one browser engine, which takes only one set of these.
    fn builder<'a>(context: &'a mut WebContext) -> WebViewBuilder<'a> {
        builder_of(context, ENGINE).with_autoplay(true)
    }

    /// A page that nobody sees. (A new page takes the keyboard to its window, and Windows lets it: the hidden window then stood in
    /// front, and what the user typed went nowhere, 2026-12-26.)
    fn unseen_page<'a>(context: &'a mut WebContext) -> WebViewBuilder<'a> {
        builder(context).with_focused(false)
    }

    /// A page that may ask for nothing of this PC's and download nothing. `engine`: the same for all pages of one [`WebContext`].
    pub(crate) fn builder_of<'a>(context: &'a mut WebContext, engine: &str) -> WebViewBuilder<'a> {
        WebViewBuilder::new_with_web_context(context)
            .with_devtools(false)
            .with_permission_handler(|_| PermissionResponse::Deny)
            .with_download_started_handler(|_, _| false)
            .with_general_autofill_enabled(false)
            .with_browser_accelerator_keys(false)
            .with_additional_browser_args(engine)
    }

    fn unseen(windows: &EventLoopWindowTarget<Ask>) -> Result<Window, String> {
        unseen_of(windows, LogicalSize::new(320, 240))
    }

    fn unseen_of(windows: &EventLoopWindowTarget<Ask>, size: LogicalSize<u32>) -> Result<Window, String> {
        WindowBuilder::new()
            .with_visible(false)
            .with_skip_taskbar(true)
            .with_inner_size(size)
            .build(windows)
            .map_err(|e| e.to_string())
    }

    pub(crate) fn html(page: &str) -> Response<std::borrow::Cow<'static, [u8]>> {
        Response::builder()
            .header(header::CONTENT_TYPE, "text/html; charset=utf-8")
            .body(page.as_bytes().to_vec().into())
            .unwrap_or_default()
    }

    fn player(
        windows: &EventLoopWindowTarget<Ask>,
        context: &mut WebContext,
        page: String,
        nonce: String,
        listener: Arc<dyn WebListener>,
    ) -> Result<(WebView, Window), String> {
        let window = unseen(windows)?;
        let view = unseen_page(context)
            .with_https_scheme(true)
            .with_custom_protocol("siren".to_owned(), move |_, _| html(&page))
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
        // (Windows may open it behind the app's own)
        window.set_focus();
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

    /// As [`window`], for another device: `kept`, in the profile of open.spotify.com, whose session answers for the user.
    fn other(
        windows: &EventLoopWindowTarget<Ask>,
        context: &mut WebContext,
        (id, address, title, kept): (u32, String, String, bool),
        ask: &EventLoopProxy<Ask>,
        listener: Arc<dyn GrantListener>,
    ) -> Result<(WebView, Window), String> {
        let window = WindowBuilder::new()
            .with_title(title)
            .with_inner_size(LogicalSize::new(520, 760))
            .build(windows)
            .map_err(|e| e.to_string())?;
        // (Windows may open it behind the app's own)
        window.set_focus();
        let ask = ask.clone();
        let page = builder(context);
        let page = if kept {
            page.with_profile_name(profile::OPEN_SPOTIFY)
        } else {
            page.with_incognito(true)
        };
        let view = page
            .with_https_scheme(true)
            .with_url(address)
            .with_navigation_handler(move |to| {
                if rules::is_return(&to) {
                    let _ = ask.send_event(Ask::GrantBack(id, to));
                    return false;
                }
                let ok = rules::may_sign_in_at(&to);
                if !ok {
                    listener.host_refused(rules::host(&to).unwrap_or_else(|| "not https".to_owned()));
                }
                ok
            })
            .with_new_window_req_handler(|_, _| wry::NewWindowResponse::Deny)
            .build(&window)
            .map_err(|e| e.to_string())?;
        Ok((view, window))
    }

    /// What there is of the session, through `p`; what is to be there is put there until it is. (The engine says of no cookie when it is
    /// gone or there: on Windows, 2026-12-27, one that was told to go was there still when it was asked the next moment.)
    fn look(p: &Pass, id: u32, ask: &EventLoopProxy<Ask>) -> windows_core::Result<()> {
        let jar = jar(&p.view)?;
        let (to, put, last) = (jar.clone(), p.put.clone(), p.looks >= LOOKS);
        let (ask, listener) = (ask.clone(), p.listener.clone());
        read(&jar, rules::OPEN_SPOTIFY, move |list| {
            let there = rules::session(&line(list));
            let stays = match put {
                None => Duration::ZERO,
                Some((dc, key)) if last || there == (Some(dc.clone()), key.clone()) => WRITTEN,
                Some((dc, key)) => {
                    // (all there are of the profile's: they may be another account's)
                    let again = ask.clone();
                    let puts = read(&to.clone(), "", move |old| {
                        // (what it came to is seen at the next look)
                        let _ = put_session(&to, old, &dc, key.as_deref());
                        later(&again, LOOK, Ask::SiteSessionLook(id));
                    });
                    if puts.is_err() {
                        later(&ask, LOOK, Ask::SiteSessionLook(id));
                    }
                    return;
                }
            };
            listener.there(there.0, there.1);
            later(&ask, stays, Ask::SiteSessionEnd(id));
        })
    }

    /// As Spotify's own page keeps it: for its hosts alone, never sent in the open, out of the reach of any script, and for a year. What
    /// was there of `old` goes.
    fn put_session(
        jar: &ICoreWebView2CookieManager,
        old: Vec<Cookie>,
        dc: &str,
        key: Option<&str>,
    ) -> windows_core::Result<()> {
        const YEAR: f64 = 31_536_000.0;
        let now = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map_or(0.0, |d| d.as_secs_f64());
        let new = [("sp_dc", Some(dc)), ("sp_key", key)];
        let new = new.into_iter().filter_map(|(n, v)| v.map(|v| (n, v)));
        // SAFETY: called on the engine's own thread, `jar` and the cookies hold their objects alive, and the engine copies every text.
        unsafe {
            for c in old {
                // (what is put in its place needs no going first)
                let same = c.domain == SPOTIFYS && c.path == "/" && new.clone().any(|(n, _)| n == c.name);
                if !same {
                    jar.DeleteCookie(&c.of)?;
                }
            }
            for (name, value) in new {
                let c = jar.CreateCookie(
                    &HSTRING::from(name),
                    &HSTRING::from(value),
                    &HSTRING::from(SPOTIFYS),
                    w!("/"),
                )?;
                c.SetIsHttpOnly(true)?;
                c.SetIsSecure(true)?;
                c.SetExpires(now + YEAR)?;
                jar.AddOrUpdateCookie(&c)?;
            }
        }
        Ok(())
    }

    const SPOTIFYS: &str = ".spotify.com";

    /// A page of the app's own that answers for `https://www.youtube.com/`: wry serves a "www" of ours in place of every
    /// `https://www.` address, so nothing of YouTube's is loaded into it. Its messages carry their caller's own nonce.
    fn hidden(
        windows: &EventLoopWindowTarget<Ask>,
        context: &mut WebContext,
        page: String,
        listener: Arc<dyn PageListener>,
    ) -> Result<(WebView, Window), String> {
        let window = unseen(windows)?;
        let told = listener.clone();
        let view = unseen_page(context)
            .with_https_scheme(true)
            .with_custom_protocol("www".to_owned(), move |_, _| html(&page))
            .with_url("www://youtube.com/")
            .with_navigation_handler(|to| rules::is_youtube_page(&to) || to == "www://youtube.com/")
            .with_new_window_req_handler(|_, _| wry::NewWindowResponse::Deny)
            .with_on_page_load_handler(move |e, _| {
                if matches!(e, PageLoadEvent::Finished) {
                    told.loaded();
                }
            })
            .with_ipc_handler(move |r: Request<String>| {
                if rules::is_youtube_page(&r.uri().to_string()) {
                    listener.said(r.into_body());
                }
            })
            .build(&window)
            .map_err(|e| e.to_string())?;
        Ok((view, window))
    }

    /// open.spotify.com as any browser gets it. (The size is the phone's for it: a list there asks for the rows a window shows.)
    fn site(
        windows: &EventLoopWindowTarget<Ask>,
        context: &mut WebContext,
        id: u32,
        script: &str,
        ask: &EventLoopProxy<Ask>,
        listener: Arc<dyn SiteListener>,
    ) -> Result<(WebView, Window), String> {
        let window = unseen_of(windows, LogicalSize::new(1280, 800))?;
        let (told, died) = (listener.clone(), listener.clone());
        let ask = ask.clone();
        let view = unseen_page(context)
            .with_profile_name(profile::OPEN_SPOTIFY)
            .with_initialization_script(rules::on_open_spotify(script))
            .with_navigation_handler(move |to| {
                let ok = rules::is_open_spotify(&to);
                if !ok && to != "about:blank" {
                    told.host_refused(rules::host(&to).unwrap_or_else(|| "not https".to_owned()));
                }
                ok
            })
            .with_new_window_req_handler(|_, _| wry::NewWindowResponse::Deny)
            .with_on_page_load_handler(move |e, address| {
                if matches!(e, PageLoadEvent::Finished) && rules::is_open_spotify(&address) {
                    let _ = ask.send_event(Ask::SiteAt(id));
                }
            })
            .with_ipc_handler(move |r: Request<String>| {
                if rules::is_open_spotify(&r.uri().to_string()) {
                    listener.said(r.into_body());
                }
            })
            .build(&window)
            .map_err(|e| e.to_string())?;
        still(&view, move |why| died.failed(why)).map_err(|e| e.to_string())?;
        Ok((view, window))
    }

    /// Google's results as anybody gets them who was never there. (The size is a PC's window: a narrow one gets the phone's page.)
    fn google_results(
        windows: &EventLoopWindowTarget<Ask>,
        context: &mut WebContext,
        address: &str,
        listener: Arc<dyn ResultsListener>,
    ) -> Result<(WebView, Window), String> {
        let window = unseen_of(windows, LogicalSize::new(1280, 800))?;
        let (told, died) = (listener.clone(), listener.clone());
        let view = unseen_page(context)
            .with_profile_name(profile::GOOGLE_RESULTS)
            .with_incognito(true)
            .with_navigation_handler(move |to| {
                let ok = rules::is_google(&to);
                if !ok && to != "about:blank" {
                    told.host_refused(rules::host(&to).unwrap_or_else(|| "not https".to_owned()));
                }
                ok
            })
            .with_new_window_req_handler(|_, _| wry::NewWindowResponse::Deny)
            .with_on_page_load_handler(move |e, address| {
                if matches!(e, PageLoadEvent::Finished) && rules::is_google(&address) {
                    listener.loaded(address);
                }
            })
            .build(&window)
            .map_err(|e| e.to_string())?;
        still(&view, move |why| died.failed(why))
            .and_then(|()| sealed(&view))
            .map_err(|e| e.to_string())?;
        // (only now: what `sealed` sets holds from the next page on)
        view.load_url(address).map_err(|e| e.to_string())?;
        Ok((view, window))
    }

    /// For a page that is only read: it cannot speak to the app, what is no web address is handed to no other program, a file dropped on
    /// it does not open, and a server whose certificate is not good is not gone on to. An engine too old for one of these: no page.
    pub(crate) fn sealed(view: &WebView) -> windows_core::Result<()> {
        let page = view.webview();
        let outside = LaunchingExternalUriSchemeEventHandler::create(Box::new(|_, what| {
            // SAFETY: called on the engine's own thread with the event it handed over.
            what.map_or(Ok(()), |w| unsafe { w.SetCancel(true) })
        }));
        let not_good = ServerCertificateErrorDetectedEventHandler::create(Box::new(|_, what| {
            // SAFETY: as above.
            what.map_or(Ok(()), |w| unsafe {
                w.SetAction(COREWEBVIEW2_SERVER_CERTIFICATE_ERROR_ACTION_CANCEL)
            })
        }));
        let mut token = 0;
        // SAFETY: `page` and its settings are alive (its WebView is borrowed), this is the thread that made it, `token` outlives the
        // calls, and the engine keeps both handlers itself.
        unsafe {
            let settings = page.Settings()?;
            settings.SetIsWebMessageEnabled(false)?;
            settings.SetAreHostObjectsAllowed(false)?;
            settings.cast::<ICoreWebView2Settings7>()?.SetHiddenPdfToolbarItems(
                COREWEBVIEW2_PDF_TOOLBAR_ITEMS_SAVE | COREWEBVIEW2_PDF_TOOLBAR_ITEMS_SAVE_AS,
            )?;
            view.controller()
                .cast::<ICoreWebView2Controller4>()?
                .SetAllowExternalDrop(false)?;
            page.cast::<ICoreWebView2_18>()?
                .add_LaunchingExternalUriScheme(&outside, &mut token)?;
            page.cast::<ICoreWebView2_14>()?
                .add_ServerCertificateErrorDetected(&not_good, &mut token)
        }
    }

    /// No sound and no pictures from the page, and `died` hears why when its process ends or hangs.
    fn still(view: &WebView, died: impl Fn(String) + 'static) -> windows_core::Result<()> {
        let (page, engine) = (view.webview(), view.environment());
        let blocked = WebResourceRequestedEventHandler::create(Box::new(move |_, request| {
            if let Some(r) = request {
                // SAFETY: called on the engine's own thread with the request it handed over; `engine` is the page's own.
                unsafe { r.SetResponse(&engine.CreateWebResourceResponse(None, 403, w!("Blocked"), w!(""))?)? };
            }
            Ok(())
        }));
        let mut token = 0;
        // SAFETY: `page` is alive (its WebView is borrowed), this is the thread that made it, `token` outlives the calls, and
        // the engine keeps the handler itself.
        unsafe {
            page.cast::<ICoreWebView2_8>()?.SetIsMuted(true)?;
            page.AddWebResourceRequestedFilter(w!("*"), COREWEBVIEW2_WEB_RESOURCE_CONTEXT_IMAGE)?;
            page.add_WebResourceRequested(&blocked, &mut token)?;
        }
        ends(view, true, died)
    }

    /// `died` hears why when the page's process ends, or, for one that nobody sees and that is only waited for, when it `hangs`.
    pub(crate) fn ends(view: &WebView, hangs: bool, died: impl Fn(String) + 'static) -> windows_core::Result<()> {
        let failed = ProcessFailedEventHandler::create(Box::new(move |_, what| {
            let mut kind = COREWEBVIEW2_PROCESS_FAILED_KIND::default();
            if let Some(w) = what {
                // SAFETY: called on the engine's own thread with the event it handed over, and `kind` outlives the call.
                unsafe { w.ProcessFailedKind(&mut kind)? };
            }
            // (the others, such as the graphics one, the engine starts again by itself)
            let over = kind == COREWEBVIEW2_PROCESS_FAILED_KIND_BROWSER_PROCESS_EXITED
                || kind == COREWEBVIEW2_PROCESS_FAILED_KIND_RENDER_PROCESS_EXITED
                || hangs && kind == COREWEBVIEW2_PROCESS_FAILED_KIND_RENDER_PROCESS_UNRESPONSIVE;
            if over {
                died(format!("its process ended ({})", kind.0));
            }
            Ok(())
        }));
        let mut token = 0;
        // SAFETY: the page is alive (its WebView is borrowed), this is the thread that made it, `token` outlives the call, and the
        // engine keeps the handler itself.
        unsafe { view.webview().add_ProcessFailed(&failed, &mut token) }
    }

    /// Spotify's sign-in for the page above, in the same profile. Nothing of it is passed to the app: no script, no messages.
    fn spotify(
        windows: &EventLoopWindowTarget<Ask>,
        context: &mut WebContext,
        title: String,
        ask: &EventLoopProxy<Ask>,
        listener: Arc<dyn SessionListener>,
    ) -> Result<(WebView, Window), String> {
        let window = WindowBuilder::new()
            .with_title(title)
            .with_inner_size(LogicalSize::new(520, 760))
            .build(windows)
            .map_err(|e| e.to_string())?;
        let ask = ask.clone();
        let view = builder(context)
            .with_profile_name(profile::OPEN_SPOTIFY)
            .with_url(rules::OPEN_SPOTIFY_LOGIN)
            .with_navigation_handler(move |to| {
                let ok = rules::may_sign_in_to_site_at(&to);
                if !ok {
                    listener.host_refused(rules::host(&to).unwrap_or_else(|| "not https".to_owned()));
                }
                ok
            })
            .with_new_window_req_handler(|_, _| wry::NewWindowResponse::Deny)
            .with_on_page_load_handler(move |e, address| {
                if matches!(e, PageLoadEvent::Finished) {
                    let _ = ask.send_event(Ask::SiteSignInAt(address));
                }
            })
            .build(&window)
            .map_err(|e| e.to_string())?;
        Ok((view, window))
    }

    fn google(
        windows: &EventLoopWindowTarget<Ask>,
        context: &mut WebContext,
        address: String,
        title: String,
        ask: &EventLoopProxy<Ask>,
        listener: Arc<dyn AccountListener>,
    ) -> Result<(WebView, Window), String> {
        let window = WindowBuilder::new()
            .with_title(title)
            .with_inner_size(LogicalSize::new(520, 700))
            .build(windows)
            .map_err(|e| e.to_string())?;
        // (Windows may open it behind the app's own)
        window.set_focus();
        let ask = ask.clone();
        let view = builder(context)
            .with_profile_name(profile::YOUTUBE)
            .with_url(address)
            .with_navigation_handler(move |to| {
                let ok = rules::may_sign_in_to_youtube_at(&to);
                if !ok {
                    listener.host_refused(rules::host(&to).unwrap_or_else(|| "not https".to_owned()));
                }
                ok
            })
            .with_new_window_req_handler(|_, _| wry::NewWindowResponse::Deny)
            .with_on_page_load_handler(move |e, address| {
                if matches!(e, PageLoadEvent::Finished) {
                    let _ = ask.send_event(Ask::AccountAt(address));
                }
            })
            .build(&window)
            .map_err(|e| e.to_string())?;
        Ok((view, window))
    }

    /// YouTube Music itself, unseen, as the user signed in to it.
    fn music(
        windows: &EventLoopWindowTarget<Ask>,
        context: &mut WebContext,
        id: u32,
        ask: &EventLoopProxy<Ask>,
    ) -> Result<(WebView, Window), String> {
        let window = unseen(windows)?;
        let ask = ask.clone();
        let view = unseen_page(context)
            .with_profile_name(profile::YOUTUBE)
            .with_url(rules::MUSIC)
            .with_navigation_handler(|to| rules::may_sign_in_to_youtube_at(&to))
            .with_new_window_req_handler(|_, _| wry::NewWindowResponse::Deny)
            .with_on_page_load_handler(move |e, address| {
                if matches!(e, PageLoadEvent::Finished) && rules::on_youtube(&address) {
                    let _ = ask.send_event(Ask::RenewAt(id));
                }
            })
            .build(&window)
            .map_err(|e| e.to_string())?;
        Ok((view, window))
    }

    /// Has all that `profile` keeps thrown away. It is reached through a page in it, which stays until that is done.
    fn forget(
        windows: &EventLoopWindowTarget<Ask>,
        context: &mut WebContext,
        profile: &str,
        ask: &EventLoopProxy<Ask>,
    ) -> Option<(WebView, Window)> {
        let page = empty(windows, context, profile).ok()?;
        let _ = page.0.clear_all_browsing_data();
        later(ask, SETTLE, Ask::Forgotten);
        Some(page)
    }

    /// An empty page in `profile`.
    fn empty(
        windows: &EventLoopWindowTarget<Ask>,
        context: &mut WebContext,
        profile: &str,
    ) -> Result<(WebView, Window), String> {
        let window = unseen(windows)?;
        let view = unseen_page(context)
            .with_profile_name(profile)
            .with_html("<!DOCTYPE html>")
            .with_new_window_req_handler(|_, _| wry::NewWindowResponse::Deny)
            .build(&window)
            .map_err(|e| e.to_string())?;
        Ok((view, window))
    }

    /// Hands `done` what `site` would be sent as a cookie by this page. (Not waited for here: the engine answers on
    /// this thread, once it is free again.)
    fn cookie(view: &WebView, site: &str, done: impl FnOnce(String) + 'static) -> windows_core::Result<()> {
        read(&jar(view)?, site, move |list| done(line(list)))
    }

    /// The cookies of the page's profile.
    fn jar(view: &WebView) -> windows_core::Result<ICoreWebView2CookieManager> {
        // SAFETY: the page is alive (its WebView is borrowed), and this is the thread that made it.
        unsafe { view.webview().cast::<ICoreWebView2_2>()?.CookieManager() }
    }

    struct Cookie {
        name: String,
        value: String,
        domain: String,
        path: String,
        of: ICoreWebView2Cookie,
    }

    fn line(list: Vec<Cookie>) -> String {
        let all: Vec<_> = list.into_iter().map(|c| format!("{}={}", c.name, c.value)).collect();
        all.join("; ")
    }

    /// Hands `done` the cookies for `site`; for "", all.
    fn read(
        jar: &ICoreWebView2CookieManager,
        site: &str,
        done: impl FnOnce(Vec<Cookie>) + 'static,
    ) -> windows_core::Result<()> {
        let told = GetCookiesCompletedHandler::create(Box::new(move |code, list| {
            code?;
            done(list.map(cookies).transpose()?.unwrap_or_default());
            Ok(())
        }));
        // SAFETY: `jar` holds its object alive, this is the thread that made it, and the engine keeps `told` itself.
        unsafe { jar.GetCookies(&HSTRING::from(site), &told) }
    }

    fn cookies(list: ICoreWebView2CookieList) -> windows_core::Result<Vec<Cookie>> {
        let mut all = Vec::new();
        // SAFETY: called on the engine's own thread with the list it handed over; every text it gives is freed by `take_pwstr`.
        unsafe {
            let mut n = 0;
            list.Count(&mut n)?;
            for i in 0..n {
                let c = list.GetValueAtIndex(i)?;
                let mut text = [PWSTR::null(); 4];
                c.Name(&mut text[0])?;
                c.Value(&mut text[1])?;
                c.Domain(&mut text[2])?;
                c.Path(&mut text[3])?;
                let [name, value, domain, path] = text.map(take_pwstr);
                all.push(Cookie {
                    name,
                    value,
                    domain,
                    path,
                    of: c,
                });
            }
        }
        Ok(all)
    }

    fn sounding(view: &WebView) -> Option<bool> {
        let page = view.webview().cast::<ICoreWebView2_8>().ok()?;
        let mut on = BOOL::default();
        // SAFETY: `page` is alive (its WebView is borrowed), this is the thread that made it, and `on` outlives the call.
        unsafe { page.IsDocumentPlayingAudio(&mut on) }.ok()?;
        Some(on.as_bool())
    }
}

/// The user goes on typing where they are while pages that nobody sees are made: none of their windows is ever the one in front.
/// (Until 2026-12-26 the player's own was, as the app started, and it took the keyboard out of any program.)
#[cfg(all(test, windows))]
#[test]
fn a_hidden_page_leaves_the_keyboard_alone() {
    use std::sync::mpsc::{Sender, TryRecvError, channel};
    use std::time::Duration;
    use windows::Win32::UI::WindowsAndMessaging::{GetForegroundWindow, GetWindowThreadProcessId, IsWindowVisible};

    struct Told(Sender<String>);
    impl WebListener for Told {
        fn said(&self, _: String) {
            let _ = self.0.send("the player is there".to_owned());
        }
        fn signed_in(&self, _: String) {}
        fn sign_in_closed(&self) {}
        fn host_refused(&self, _: String) {}
        fn failed(&self, reason: String) {
            let _ = self.0.send(reason);
        }
    }
    impl PageListener for Told {
        fn loaded(&self) {
            let _ = self.0.send("the page is there".to_owned());
        }
        fn said(&self, _: String) {}
        fn failed(&self, reason: String) {
            let _ = self.0.send(reason);
        }
    }

    let (stop, stopped) = channel::<()>();
    let eye = std::thread::spawn(move || {
        let mut unseen = 0;
        while stopped.try_recv() == Err(TryRecvError::Empty) {
            let mut owner = 0;
            // SAFETY: a handle that is gone or none belongs to nobody, and `owner` outlives the call.
            let hidden = unsafe {
                let front = GetForegroundWindow();
                GetWindowThreadProcessId(front, Some(&mut owner));
                !IsWindowVisible(front).as_bool()
            };
            unseen += u32::from(hidden && owner == std::process::id());
            std::thread::sleep(Duration::from_millis(3));
        }
        unseen
    });
    let soon = Duration::from_secs(60);
    let dir = std::env::temp_dir().join(format!("siren-keyboard-{}", std::process::id()));
    let (tell, told) = channel();
    let told_by = Arc::new(Told(tell));
    let page = "<!DOCTYPE html><script>window.ipc.postMessage('n\\there')</script>";
    let pages = os::Pages::open(
        dir.to_string_lossy().into_owned(),
        page.to_owned(),
        "n".to_owned(),
        told_by.clone(),
    );
    assert_eq!(told.recv_timeout(soon).unwrap(), "the player is there");
    pages.page(1, "<!DOCTYPE html>".to_owned(), told_by);
    assert_eq!(told.recv_timeout(soon).unwrap(), "the page is there");
    pages.forget_site();
    std::thread::sleep(Duration::from_secs(1));
    drop(stop);
    let unseen = eye.join().unwrap();
    pages.close();
    let _ = std::fs::remove_dir_all(dir);
    assert_eq!(unseen, 0, "times a window that nobody sees was the one in front");
}

/// A session put in is the one that is told, those of before it gone; made-up ones, and none of them is sent anywhere.
#[cfg(all(test, windows))]
#[test]
fn a_session_goes_in_and_comes_out() {
    use std::sync::mpsc::{Sender, channel};
    use std::time::Duration;

    type There = Result<(Option<String>, Option<String>), String>;
    struct Told(Sender<There>);
    impl PassListener for Told {
        fn there(&self, dc: Option<String>, key: Option<String>) {
            let _ = self.0.send(Ok((dc, key)));
        }
        fn failed(&self, reason: String) {
            let _ = self.0.send(Err(reason));
        }
    }
    struct Page(Sender<There>);
    impl WebListener for Page {
        fn said(&self, _: String) {}
        fn signed_in(&self, _: String) {}
        fn sign_in_closed(&self) {}
        fn host_refused(&self, _: String) {}
        fn failed(&self, reason: String) {
            let _ = self.0.send(Err(reason));
        }
    }

    let dir = std::env::temp_dir().join(format!("siren-session-{}", std::process::id()));
    let (tell, told) = channel();
    let pages = os::Pages::open(
        dir.to_string_lossy().into_owned(),
        "<!DOCTYPE html>".to_owned(),
        "n".to_owned(),
        Arc::new(Page(tell.clone())),
    );
    let next = || told.recv_timeout(Duration::from_secs(60)).unwrap();
    let some = |s: &str| Some(s.to_owned());
    pages.site_session(Arc::new(Told(tell.clone())));
    assert_eq!(next(), Ok((None, None)));
    pages.site_session_put("made-up-1".to_owned(), some("made-up-2"), Arc::new(Told(tell.clone())));
    assert_eq!(next(), Ok((some("made-up-1"), some("made-up-2"))));
    pages.site_session_put("made-up-3".to_owned(), None, Arc::new(Told(tell.clone())));
    assert_eq!(next(), Ok((some("made-up-3"), None)));
    pages.site_session(Arc::new(Told(tell.clone())));
    assert_eq!(next(), Ok((some("made-up-3"), None)));
    // (what goes and what comes must not cross on their way in the engine, however often)
    for i in 0..10 {
        let (dc, key) = (some(&format!("made-up-{i}")), some("k").filter(|_| i % 2 == 0));
        pages.site_session_put(dc.clone().unwrap(), key.clone(), Arc::new(Told(tell.clone())));
        assert_eq!(next(), Ok((dc.clone(), key.clone())), "{i}");
        pages.site_session(Arc::new(Told(tell.clone())));
        assert_eq!(next(), Ok((dc, key)), "{i}, read again");
    }
    pages.close();
    let _ = std::fs::remove_dir_all(dir);
}

#[cfg(not(windows))]
mod os {
    use super::{
        AccountListener, GrantListener, PageListener, PassListener, ResultsListener, SessionListener, SiteListener,
        WebListener,
    };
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

        pub fn page(&self, _: u32, _: String, listener: Arc<dyn PageListener>) {
            listener.failed("Windows only".to_owned());
        }

        pub fn page_run(&self, _: u32, _: String) {}

        pub fn page_end(&self, _: u32) {}

        pub fn site(&self, _: u32, _: String, listener: Arc<dyn SiteListener>) {
            listener.failed("Windows only".to_owned());
        }

        pub fn site_load(&self, _: u32, _: String) {}

        pub fn site_run(&self, _: u32, _: String, _: Option<u32>) {}

        pub fn site_end(&self, _: u32) {}

        pub fn sign_in_site(&self, _: String, listener: Arc<dyn SessionListener>) {
            listener.failed("Windows only".to_owned());
        }

        pub fn forget_site(&self) {}

        pub fn sign_in_other(&self, _: String, _: String, _: bool, listener: Arc<dyn GrantListener>) {
            listener.failed("Windows only".to_owned());
        }

        pub fn sign_in_other_end(&self) {}

        pub fn site_session(&self, listener: Arc<dyn PassListener>) {
            listener.failed("Windows only".to_owned());
        }

        pub fn site_session_put(&self, _: String, _: Option<String>, listener: Arc<dyn PassListener>) {
            listener.failed("Windows only".to_owned());
        }

        pub fn results(&self, _: u32, _: String, listener: Arc<dyn ResultsListener>) {
            listener.failed("Windows only".to_owned());
        }

        pub fn results_read(&self, _: u32, _: String) {}

        pub fn results_end(&self, _: u32) {}

        pub fn sign_in_youtube(&self, _: String, _: String, listener: Arc<dyn AccountListener>) {
            listener.failed("Windows only".to_owned());
        }

        pub fn renew_youtube(&self, listener: Arc<dyn AccountListener>) {
            listener.failed("Windows only".to_owned());
        }

        pub fn forget_youtube(&self) {}

        pub fn sounding(&self) -> Option<bool> {
            None
        }

        pub fn close(&self) {}
    }
}
