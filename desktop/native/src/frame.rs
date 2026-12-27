//! The window's own frame: Windows' title bar is taken away and the app's upper row reaches the window's edge, while Windows
//! still knows what lies where. It is asked what is under the pointer and told "the title bar", "the edge" or "the button that
//! fills the screen", so moving the window by mouse or finger, two presses to fill the screen, Windows 11's snap layouts, the
//! shadow and the round corners stay Windows' own. The app draws the three buttons itself, where [`frame_places`] says.

use crate::DesktopError;
use std::sync::Arc;

#[derive(Clone, Copy, Debug, PartialEq, uniffi::Enum)]
pub enum FrameButton {
    Minimize,
    /// Fills the screen, or gives the window its size back.
    Fill,
    Close,
}

/// Called on the window's own thread, within Windows' message: return at once.
#[uniffi::export(with_foreign)]
pub trait FrameListener: Send + Sync {
    /// The button the pointer is over now, and whether it is held down there. (The app hears nothing else of the pointer there.)
    fn over(&self, button: Option<FrameButton>, down: bool);
    /// Two presses on what moves the window, while it is the small one ([`frame_small`]).
    fn twice(&self);
    /// The user switched Windows' animations on or off ([`system_motion`]).
    fn motion(&self, on: bool);
}

/// In pixels, from the upper left corner of what the app draws; right and bottom are the first ones that no longer belong to it.
#[derive(Clone, Copy, Debug, Default, PartialEq, uniffi::Record)]
pub struct FramePlace {
    pub left: i32,
    pub top: i32,
    pub right: i32,
    pub bottom: i32,
}

/// What of the window's upper part is what.
#[derive(Clone, Debug, Default, PartialEq, uniffi::Record)]
pub struct FramePlaces {
    /// How far down the window can be held to move it, in pixels; 0: nowhere.
    pub height: i32,
    /// What the app wants to hear of itself in there: its buttons, its search field.
    pub kept: Vec<FramePlace>,
    pub minimize: Option<FramePlace>,
    pub fill: Option<FramePlace>,
    pub close: Option<FramePlace>,
}

/// What Windows is told of a place in the window.
#[derive(Clone, Copy, Debug, PartialEq, uniffi::Enum)]
pub enum FrameSpot {
    /// The app's own.
    App,
    /// Moves the window.
    Bar,
    /// Makes the window taller or lower, and at the corners wider too.
    Top,
    TopLeft,
    TopRight,
    Minimize,
    Fill,
    Close,
    /// Outside of all that: Windows' own answer.
    Other,
}

/// Takes the title bar of `window` (the app's, as Windows numbers it) away. Once for each window, before it is shown.
#[uniffi::export]
pub fn take_frame(window: i64, listener: Arc<dyn FrameListener>) -> Result<(), DesktopError> {
    os::take(window as isize, listener)
}

/// Where things are now. Asked for again whenever they move.
#[uniffi::export]
pub fn frame_places(places: FramePlaces) {
    os::places(places);
}

/// The thin line Windows draws around the window, and the menu of the title bar, for a dark or a light app.
#[uniffi::export]
pub fn frame_dark(window: i64, dark: bool) -> Result<(), DesktopError> {
    os::dark(window as isize, dark)
}

/// `window` is the small one now, which lies over the others and never fills its screen: not by two presses (the listener hears
/// of them), not by the edge of the screen it is drawn to, not by a key. Before it gets its size, and `false` before it has
/// the old one back: Windows fills a screen differently for a window that says it cannot.
#[uniffi::export]
pub fn frame_small(window: i64, small: bool) -> Result<(), DesktopError> {
    os::small(window as isize, small)
}

/// For the app's own check: what Windows hears when it asks for the place `x`, `y` (pixels of what the app draws).
#[uniffi::export]
pub fn frame_spot(window: i64, x: i32, y: i32) -> FrameSpot {
    os::spot(window as isize, x, y)
}

/// Whether the user wants things to move (Windows' Settings > Accessibility > Visual effects > Animation effects). Where
/// there is no such word: yes.
#[uniffi::export]
pub fn system_motion() -> bool {
    os::motion()
}

#[cfg_attr(not(windows), allow(dead_code))]
mod rules {
    use super::{FrameButton, FramePlace, FramePlaces, FrameSpot};

    impl FramePlace {
        fn has(&self, x: i32, y: i32) -> bool {
            x >= self.left && x < self.right && y >= self.top && y < self.bottom
        }
    }

    /// One of the mouse's buttons on the side, pressed over the title bar, as Windows says the same of the page: which one it is
    /// stays in the upper half, below it the title bar's place gives way to the button that is held.
    pub fn side_button(hit: usize) -> usize {
        let which = hit >> 16 & 0xffff;
        // (MK_XBUTTON1 and MK_XBUTTON2)
        let held = match which {
            1 => 0x20,
            2 => 0x40,
            _ => 0,
        };
        which << 16 | held
    }

    /// The rows of the title bar's menu that can be picked: giving the size back, moving, pulling at the edges, filling the
    /// screen. (Out of sight and shut always can.)
    pub fn menu_rows(full: bool, small: bool) -> [bool; 4] {
        [full, !full, !full, !full && !small]
    }

    impl FramePlaces {
        pub fn button(&self, x: i32, y: i32) -> Option<FrameButton> {
            let at = |p: &Option<FramePlace>| p.is_some_and(|p| p.has(x, y));
            if at(&self.close) {
                Some(FrameButton::Close)
            } else if at(&self.fill) {
                Some(FrameButton::Fill)
            } else if at(&self.minimize) {
                Some(FrameButton::Minimize)
            } else {
                None
            }
        }

        /// `width`: the window's. `edge`: how many pixels from the top it can be pulled at; 0: it fills its screen.
        /// A button reaches the very edge, so that a pointer thrown into the corner finds it.
        pub fn spot(&self, x: i32, y: i32, width: i32, edge: i32) -> FrameSpot {
            match self.button(x, y) {
                Some(FrameButton::Minimize) => return FrameSpot::Minimize,
                Some(FrameButton::Fill) => return FrameSpot::Fill,
                Some(FrameButton::Close) => return FrameSpot::Close,
                None => {}
            }
            if y < edge {
                // (as wide at the corners as Windows has them)
                return if x < edge * 2 {
                    FrameSpot::TopLeft
                } else if x >= width - edge * 2 {
                    FrameSpot::TopRight
                } else {
                    FrameSpot::Top
                };
            }
            if y < self.height && !self.kept.iter().any(|p| p.has(x, y)) {
                return FrameSpot::Bar;
            }
            FrameSpot::App
        }
    }

    #[cfg(test)]
    mod tests {
        use super::*;

        fn place(left: i32, top: i32, right: i32, bottom: i32) -> FramePlace {
            FramePlace {
                left,
                top,
                right,
                bottom,
            }
        }

        fn places() -> FramePlaces {
            FramePlaces {
                height: 44,
                kept: vec![place(8, 6, 120, 38), place(300, 6, 700, 38)],
                minimize: Some(place(862, 0, 908, 44)),
                fill: Some(place(908, 0, 954, 44)),
                close: Some(place(954, 0, 1000, 44)),
            }
        }

        #[test]
        fn the_free_part_of_the_row_moves_the_window_and_the_rest_is_the_apps() {
            let p = places();
            assert_eq!(p.spot(200, 20, 1000, 8), FrameSpot::Bar);
            assert_eq!(p.spot(780, 43, 1000, 8), FrameSpot::Bar);
            assert_eq!(p.spot(20, 20, 1000, 8), FrameSpot::App);
            assert_eq!(p.spot(500, 20, 1000, 8), FrameSpot::App);
            // (between the field and the row's lower edge it is free again)
            assert_eq!(p.spot(500, 40, 1000, 8), FrameSpot::Bar);
            assert_eq!(p.spot(200, 44, 1000, 8), FrameSpot::App);
        }

        #[test]
        fn a_side_button_over_the_row_is_the_same_button_over_the_page() {
            // (2: the title bar, 12: the upper edge)
            assert_eq!(side_button(1 << 16 | 2), 1 << 16 | 0x20);
            assert_eq!(side_button(2 << 16 | 12), 2 << 16 | 0x40);
        }

        #[test]
        fn the_whole_face_of_the_small_window_moves_it_but_not_its_buttons() {
            let p = FramePlaces {
                height: i32::MAX,
                kept: vec![place(260, 8, 286, 34), place(100, 250, 220, 290)],
                ..Default::default()
            };
            assert_eq!(p.spot(160, 160, 320, 8), FrameSpot::Bar);
            assert_eq!(p.spot(0, 319, 320, 8), FrameSpot::Bar);
            assert_eq!(p.spot(270, 20, 320, 8), FrameSpot::App);
            assert_eq!(p.spot(160, 270, 320, 8), FrameSpot::App);
            // (its upper edge is pulled at as the large one's is)
            assert_eq!(p.spot(270, 7, 320, 8), FrameSpot::Top);
            assert_eq!(p.spot(319, 7, 320, 8), FrameSpot::TopRight);
        }

        #[test]
        fn the_small_window_never_fills_its_screen_from_the_menu() {
            assert_eq!(menu_rows(false, false), [false, true, true, true]);
            assert_eq!(menu_rows(false, true), [false, true, true, false]);
            assert_eq!(menu_rows(true, false), [true, false, false, false]);
        }

        #[test]
        fn the_buttons_reach_the_edge_and_the_corner() {
            let p = places();
            assert_eq!(p.spot(870, 0, 1000, 8), FrameSpot::Minimize);
            assert_eq!(p.spot(930, 20, 1000, 8), FrameSpot::Fill);
            assert_eq!(p.spot(999, 0, 1000, 8), FrameSpot::Close);
            assert_eq!(p.spot(999, 43, 1000, 0), FrameSpot::Close);
            assert_eq!(p.spot(953, 10, 1000, 8), FrameSpot::Fill);
            assert_eq!(p.spot(954, 10, 1000, 8), FrameSpot::Close);
        }

        #[test]
        fn the_upper_edge_is_pulled_unless_the_window_fills_its_screen() {
            let p = places();
            assert_eq!(p.spot(500, 7, 1000, 8), FrameSpot::Top);
            assert_eq!(p.spot(3, 3, 1000, 8), FrameSpot::TopLeft);
            assert_eq!(p.spot(500, 3, 1000, 0), FrameSpot::Bar);
            let bare = FramePlaces::default();
            assert_eq!(bare.spot(995, 3, 1000, 8), FrameSpot::TopRight);
            // (nothing said yet, or a page over everything: no place moves the window)
            assert_eq!(bare.spot(500, 20, 1000, 8), FrameSpot::App);
        }
    }
}

#[cfg(windows)]
pub(crate) use os::passes;

#[cfg(windows)]
mod os {
    use super::{FrameButton, FrameListener, FramePlaces, FrameSpot};
    use crate::DesktopError;
    use std::ffi::c_void;
    use std::sync::atomic::{AtomicBool, AtomicIsize, Ordering::SeqCst};
    use std::sync::{Arc, Mutex, MutexGuard, PoisonError};
    use windows::Win32::Foundation::{HWND, LPARAM, LRESULT, POINT, RECT, WPARAM};
    use windows::Win32::Graphics::Dwm::{DWMWA_USE_IMMERSIVE_DARK_MODE, DwmSetWindowAttribute};
    use windows::Win32::Graphics::Gdi::{
        ClientToScreen, GetMonitorInfoW, InvalidateRect, MONITOR_DEFAULTTONEAREST, MONITORINFO, MonitorFromWindow,
        ScreenToClient, ValidateRect,
    };
    use windows::Win32::System::Threading::GetCurrentThreadId;
    use windows::Win32::UI::HiDpi::{GetDpiForWindow, GetSystemMetricsForDpi};
    use windows::Win32::UI::Input::KeyboardAndMouse::{TME_LEAVE, TME_NONCLIENT, TRACKMOUSEEVENT, TrackMouseEvent};
    use windows::Win32::UI::Shell::{
        ABE_BOTTOM, ABE_LEFT, ABE_RIGHT, ABE_TOP, ABM_GETAUTOHIDEBAREX, APPBARDATA, SHAppBarMessage,
    };
    use windows::Win32::UI::WindowsAndMessaging::{
        CallNextHookEx, CallWindowProcW, DefWindowProcW, EnableMenuItem, GA_ROOT, GWL_STYLE, GWLP_WNDPROC, GetAncestor,
        GetClientRect, GetSystemMenu, GetWindowLongPtrW, HHOOK, HTCAPTION, HTCLIENT, HTCLOSE, HTMAXBUTTON, HTMINBUTTON,
        HTTOP, HTTOPLEFT, HTTOPRIGHT, IsWindow, IsZoomed, KillTimer, MF_BYCOMMAND, MF_ENABLED, MF_GRAYED, MSG,
        NCCALCSIZE_PARAMS, PostMessageW, SC_CLOSE, SC_MAXIMIZE, SC_MINIMIZE, SC_MOVE, SC_RESTORE, SC_SIZE,
        SM_CXPADDEDBORDER, SM_CYSIZEFRAME, SPI_GETCLIENTAREAANIMATION, SWP_FRAMECHANGED, SWP_NOACTIVATE, SWP_NOMOVE,
        SWP_NOOWNERZORDER, SWP_NOSIZE, SWP_NOZORDER, SYSTEM_PARAMETERS_INFO_UPDATE_FLAGS, SendMessageW, SetTimer,
        SetWindowLongPtrW, SetWindowPos, SetWindowsHookExW, SystemParametersInfoW, TPM_RETURNCMD, TPM_RIGHTBUTTON,
        TrackPopupMenu, UnhookWindowsHookEx, WH_GETMESSAGE, WINDOWPOS, WM_CAPTURECHANGED, WM_ENTERSIZEMOVE,
        WM_EXITSIZEMOVE, WM_NCCALCSIZE, WM_NCDESTROY, WM_NCHITTEST, WM_NCLBUTTONDBLCLK, WM_NCLBUTTONDOWN,
        WM_NCLBUTTONUP, WM_NCMOUSEMOVE, WM_NCRBUTTONUP, WM_NCXBUTTONDBLCLK, WM_NCXBUTTONDOWN, WM_NCXBUTTONUP, WM_NULL,
        WM_PAINT, WM_SETTINGCHANGE, WM_SYSCOMMAND, WM_TIMER, WM_WINDOWPOSCHANGED, WM_XBUTTONDOWN, WM_XBUTTONUP,
        WNDPROC, WS_MAXIMIZEBOX, WS_THICKFRAME,
    };
    use windows::core::BOOL;

    /// (Windows' controls name it, which nothing else here needs)
    const WM_NCMOUSELEAVE: u32 = 0x02a2;
    /// (a number for this window's timer that Java has none by)
    const HAND_RESTS: usize = 0x5152;
    const HAND_RESTS_MS: u32 = 40;

    // One window has this frame: the app's.
    static WINDOW: AtomicIsize = AtomicIsize::new(0);
    static OWN: AtomicIsize = AtomicIsize::new(0);
    static LEAVE_ASKED: AtomicBool = AtomicBool::new(false);
    static SMALL: AtomicBool = AtomicBool::new(false);
    /// While the window is held to move or to size it: [`waits`], as Windows numbers it.
    static PULLED: AtomicIsize = AtomicIsize::new(0);
    /// It got another size just now.
    static SIZED: AtomicBool = AtomicBool::new(false);
    static PLACES: Mutex<Option<FramePlaces>> = Mutex::new(None);
    static LISTENER: Mutex<Option<Arc<dyn FrameListener>>> = Mutex::new(None);
    static OVER: Mutex<(Option<FrameButton>, bool)> = Mutex::new((None, false));
    static MOTION: AtomicBool = AtomicBool::new(true);

    fn held<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
        m.lock().unwrap_or_else(PoisonError::into_inner)
    }

    fn hwnd(window: isize) -> HWND {
        HWND(window as *mut c_void)
    }

    pub fn take(window: isize, listener: Arc<dyn FrameListener>) -> Result<(), DesktopError> {
        let w = hwnd(window);
        // SAFETY: the number is only looked up.
        if !unsafe { IsWindow(Some(w)) }.as_bool() {
            return Err(DesktopError::Missing {
                reason: "no such window".to_owned(),
            });
        }
        *held(&LISTENER) = Some(listener);
        if WINDOW.load(SeqCst) == window {
            return Ok(());
        }
        // SAFETY: the window belongs to this process; its own procedure is noted before the new one can be called.
        unsafe {
            let own = GetWindowLongPtrW(w, GWLP_WNDPROC);
            if own == 0 {
                return Err(DesktopError::Refused {
                    reason: "no procedure".to_owned(),
                });
            }
            OWN.store(own, SeqCst);
            WINDOW.store(window, SeqCst);
            SetWindowLongPtrW(w, GWLP_WNDPROC, before as *const () as isize);
            // (asks for the frame's size anew)
            SetWindowPos(
                w,
                None,
                0,
                0,
                0,
                0,
                SWP_FRAMECHANGED | SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOOWNERZORDER | SWP_NOACTIVATE,
            )
        }
        .map_err(|e| DesktopError::Refused { reason: e.to_string() })
    }

    pub fn motion() -> bool {
        let mut on = BOOL::from(true);
        // SAFETY: with this question Windows writes one BOOL, during the call; refused, it stays as it is.
        let _ = unsafe {
            SystemParametersInfoW(
                SPI_GETCLIENTAREAANIMATION,
                0,
                Some((&raw mut on).cast()),
                SYSTEM_PARAMETERS_INFO_UPDATE_FLAGS(0),
            )
        };
        MOTION.store(on.as_bool(), SeqCst);
        on.as_bool()
    }

    pub fn places(p: FramePlaces) {
        *held(&PLACES) = Some(p);
    }

    pub fn small(window: isize, small: bool) -> Result<(), DesktopError> {
        if WINDOW.load(SeqCst) != window {
            return Err(DesktopError::Missing {
                reason: "not the framed window".to_owned(),
            });
        }
        SMALL.store(small, SeqCst);
        let w = hwnd(window);
        let fills = WS_MAXIMIZEBOX.0 as isize;
        // SAFETY: a number of this process's own window, read and written back with one bit changed. (Without that bit there
        // is no filling the screen and no snapping to its halves; the frame one pulls at stays.)
        unsafe {
            let style = GetWindowLongPtrW(w, GWL_STYLE);
            SetWindowLongPtrW(w, GWL_STYLE, if small { style & !fills } else { style | fills });
        }
        Ok(())
    }

    pub fn dark(window: isize, dark: bool) -> Result<(), DesktopError> {
        let value = u32::from(dark);
        // SAFETY: it takes four bytes (a BOOL), read during the call.
        unsafe {
            DwmSetWindowAttribute(
                hwnd(window),
                DWMWA_USE_IMMERSIVE_DARK_MODE,
                (&raw const value).cast(),
                size_of::<u32>() as u32,
            )
        }
        .map_err(|e| DesktopError::Refused { reason: e.to_string() })
    }

    pub fn spot(window: isize, x: i32, y: i32) -> FrameSpot {
        let mut p = POINT { x, y };
        // SAFETY: the point is written during the call; the message carries numbers alone.
        let hit = unsafe {
            if !ClientToScreen(hwnd(window), &mut p).as_bool() {
                return FrameSpot::Other;
            }
            SendMessageW(
                hwnd(window),
                WM_NCHITTEST,
                None,
                Some(LPARAM((p.y as isize) << 16 | (p.x as isize & 0xffff))),
            )
        };
        match hit.0 as u32 {
            HTCLIENT => FrameSpot::App,
            HTCAPTION => FrameSpot::Bar,
            HTTOP => FrameSpot::Top,
            HTTOPLEFT => FrameSpot::TopLeft,
            HTTOPRIGHT => FrameSpot::TopRight,
            HTMINBUTTON => FrameSpot::Minimize,
            HTMAXBUTTON => FrameSpot::Fill,
            HTCLOSE => FrameSpot::Close,
            _ => FrameSpot::Other,
        }
    }

    /// How thick Windows' frame is for `w`, where its screen is; the title bar's upper edge had as much.
    fn edge(w: HWND) -> i32 {
        // SAFETY: numbers alone.
        unsafe {
            let dpi = GetDpiForWindow(w).max(96);
            GetSystemMetricsForDpi(SM_CYSIZEFRAME, dpi) + GetSystemMetricsForDpi(SM_CXPADDEDBORDER, dpi)
        }
    }

    fn zoomed(w: HWND) -> bool {
        // SAFETY: a question about a window.
        unsafe { IsZoomed(w) }.as_bool()
    }

    /// Whether the window has a frame now: over the whole screen (F11, fill.rs) it has none.
    fn framed(w: HWND) -> bool {
        // SAFETY: a number of the window's.
        let style = unsafe { GetWindowLongPtrW(w, GWL_STYLE) };
        style as u32 & WS_THICKFRAME.0 != 0
    }

    fn point(l: LPARAM) -> POINT {
        // (two signed halves: a screen left of the first one has places below zero)
        POINT {
            x: i32::from(l.0 as u16 as i16),
            y: i32::from((l.0 >> 16) as u16 as i16),
        }
    }

    /// What lies at the place `l` of the screen; None: outside of what the app draws, where the frame is still Windows'.
    fn under(w: HWND, l: LPARAM) -> Option<FrameSpot> {
        let mut p = point(l);
        let mut all = RECT::default();
        // SAFETY: both are written during the calls.
        unsafe {
            if !ScreenToClient(w, &mut p).as_bool() || GetClientRect(w, &mut all).is_err() {
                return None;
            }
        }
        if p.x < 0 || p.y < 0 || p.x >= all.right || p.y >= all.bottom {
            return None;
        }
        let edge = if zoomed(w) || !framed(w) { 0 } else { edge(w) };
        let places = held(&PLACES);
        let nothing = FramePlaces::default();
        Some(places.as_ref().unwrap_or(&nothing).spot(p.x, p.y, all.right, edge))
    }

    /// For Java's panes in the window, which lie over all of it (pointer.rs): whether they let the question through to the
    /// window itself, which then says what is there.
    pub(crate) fn passes(pane: HWND, l: LPARAM) -> bool {
        let window = WINDOW.load(SeqCst);
        // SAFETY: a question about a window.
        window != 0
            && unsafe { GetAncestor(pane, GA_ROOT) }.0 as isize == window
            && under(hwnd(window), l).is_some_and(|s| s != FrameSpot::App)
    }

    fn tell(button: Option<FrameButton>, down: bool) {
        let mut now = held(&OVER);
        if *now == (button, down) {
            return;
        }
        *now = (button, down);
        drop(now);
        let listener = held(&LISTENER).clone();
        if let Some(l) = listener {
            l.over(button, down);
        }
    }

    fn button(hit: WPARAM) -> Option<FrameButton> {
        match hit.0 as u32 {
            HTMINBUTTON => Some(FrameButton::Minimize),
            HTMAXBUTTON => Some(FrameButton::Fill),
            HTCLOSE => Some(FrameButton::Close),
            _ => None,
        }
    }

    /// A pane that hides itself still leaves a line for a pointer to call it back at; a window over that line would take it.
    fn leave_hidden_bars(w: HWND, r: &mut RECT) {
        let mut screen = MONITORINFO {
            cbSize: size_of::<MONITORINFO>() as u32,
            ..Default::default()
        };
        // SAFETY: filled during the call, and says how large it is.
        if !unsafe { GetMonitorInfoW(MonitorFromWindow(w, MONITOR_DEFAULTTONEAREST), &mut screen) }.as_bool() {
            return;
        }
        let hides = |side: u32| {
            let mut bar = APPBARDATA {
                cbSize: size_of::<APPBARDATA>() as u32,
                uEdge: side,
                rc: screen.rcMonitor,
                ..Default::default()
            };
            // SAFETY: read and written during the call.
            unsafe { SHAppBarMessage(ABM_GETAUTOHIDEBAREX, &mut bar) != 0 }
        };
        if hides(ABE_BOTTOM) {
            r.bottom -= 2;
        } else if hides(ABE_TOP) {
            r.top += 2;
        } else if hides(ABE_LEFT) {
            r.left += 2;
        } else if hides(ABE_RIGHT) {
            r.right -= 2;
        }
    }

    /// The title bar's menu, where its right button was let go.
    fn menu(w: HWND, at: POINT) {
        let [back, moved, pulled, filled] = super::rules::menu_rows(zoomed(w), SMALL.load(SeqCst));
        // SAFETY: Windows' own menu of this window, shown on the thread that owns it; the choice comes back as a number.
        unsafe {
            let menu = GetSystemMenu(w, false);
            for (what, on) in [
                (SC_RESTORE, back),
                (SC_MOVE, moved),
                (SC_SIZE, pulled),
                (SC_MAXIMIZE, filled),
                (SC_MINIMIZE, true),
                (SC_CLOSE, true),
            ] {
                let how = if on { MF_ENABLED } else { MF_GRAYED };
                let _ = EnableMenuItem(menu, what, MF_BYCOMMAND | how);
            }
            let chosen = TrackPopupMenu(menu, TPM_RETURNCMD | TPM_RIGHTBUTTON, at.x, at.y, None, w, None);
            if chosen.0 != 0 {
                let _ = PostMessageW(Some(w), WM_SYSCOMMAND, WPARAM(chosen.0 as usize), LPARAM(0));
            }
        }
    }

    /// On the window's own thread, before Java's. None: Java and Windows do with it what they always do.
    fn hear(w: HWND, message: u32, hit: WPARAM, l: LPARAM) -> Option<LRESULT> {
        match message {
            WM_NCCALCSIZE if hit.0 != 0 && framed(w) => {
                // SAFETY: with a true `hit` this message carries these, which belong to it until it is answered.
                let sizes = unsafe { &mut *(l.0 as *mut NCCALCSIZE_PARAMS) };
                let top = sizes.rgrc[0].top;
                let done = own(w, message, hit, l);
                // (the sides and the foot keep Windows' frame, which is out of sight and what one pulls at; above there is none)
                sizes.rgrc[0].top = top;
                if zoomed(w) {
                    // (a window that fills the screen reaches over its edge by the frame)
                    sizes.rgrc[0].top += edge(w);
                    leave_hidden_bars(w, &mut sizes.rgrc[0]);
                }
                Some(done)
            }
            // (somebody holds the window or an edge of it, until it is let go)
            WM_ENTERSIZEMOVE | WM_EXITSIZEMOVE => {
                pulled(message == WM_ENTERSIZEMOVE);
                None
            }
            WM_WINDOWPOSCHANGED if PULLED.load(SeqCst) != 0 => {
                // SAFETY: this message carries it, and it belongs to it until it is answered.
                let sized = !unsafe { &*(l.0 as *const WINDOWPOS) }.flags.contains(SWP_NOSIZE);
                let done = own(w, message, hit, l);
                if sized {
                    SIZED.store(true, SeqCst);
                    // SAFETY: numbers alone, to this process's own window. It begins anew when it goes already.
                    unsafe { SetTimer(Some(w), HAND_RESTS, HAND_RESTS_MS, None) };
                }
                Some(done)
            }
            WM_TIMER if hit.0 == HAND_RESTS => {
                SIZED.store(false, SeqCst);
                // SAFETY: numbers alone, to this process's own window.
                unsafe {
                    let _ = KillTimer(Some(w), HAND_RESTS);
                    let _ = InvalidateRect(Some(w), None, false);
                }
                Some(LRESULT(0))
            }
            WM_NCHITTEST => {
                let hit = match under(w, l)? {
                    FrameSpot::App => HTCLIENT,
                    FrameSpot::Bar => HTCAPTION,
                    FrameSpot::Top => HTTOP,
                    FrameSpot::TopLeft => HTTOPLEFT,
                    FrameSpot::TopRight => HTTOPRIGHT,
                    FrameSpot::Minimize => HTMINBUTTON,
                    FrameSpot::Fill => HTMAXBUTTON,
                    FrameSpot::Close => HTCLOSE,
                    FrameSpot::Other => return None,
                };
                Some(LRESULT(hit as isize))
            }
            WM_NCMOUSEMOVE => {
                let over = button(hit);
                let down = {
                    let now = held(&OVER);
                    now.1 && now.0 == over
                };
                tell(over, down);
                if over.is_some() && !LEAVE_ASKED.swap(true, SeqCst) {
                    let mut ask = TRACKMOUSEEVENT {
                        cbSize: size_of::<TRACKMOUSEEVENT>() as u32,
                        dwFlags: TME_LEAVE | TME_NONCLIENT,
                        hwndTrack: w,
                        dwHoverTime: 0,
                    };
                    // SAFETY: read during the call.
                    let _ = unsafe { TrackMouseEvent(&mut ask) };
                }
                // (Windows goes on: the snap layouts come from it)
                None
            }
            WM_NCMOUSELEAVE => {
                LEAVE_ASKED.store(false, SeqCst);
                tell(None, false);
                None
            }
            // (Windows would draw its old buttons there)
            WM_NCLBUTTONDOWN | WM_NCLBUTTONDBLCLK if button(hit).is_some() => {
                tell(button(hit), true);
                Some(LRESULT(0))
            }
            WM_NCLBUTTONDBLCLK if hit.0 as u32 == HTCAPTION && SMALL.load(SeqCst) => {
                let listener = held(&LISTENER).clone();
                if let Some(l) = listener {
                    l.twice();
                }
                Some(LRESULT(0))
            }
            WM_NCLBUTTONUP if button(hit).is_some() => {
                let now = *held(&OVER);
                tell(button(hit), false);
                if now == (button(hit), true) {
                    let what = match now.0? {
                        FrameButton::Minimize => SC_MINIMIZE,
                        FrameButton::Fill if zoomed(w) => SC_RESTORE,
                        FrameButton::Fill => SC_MAXIMIZE,
                        FrameButton::Close => SC_CLOSE,
                    };
                    // (the window is another one when the next word of the pointer comes)
                    tell(None, false);
                    // SAFETY: numbers alone, to this process's own window.
                    let _ = unsafe { PostMessageW(Some(w), WM_SYSCOMMAND, WPARAM(what as usize), LPARAM(0)) };
                }
                Some(LRESULT(0))
            }
            WM_NCRBUTTONUP if hit.0 as u32 == HTCAPTION => {
                menu(w, point(l));
                Some(LRESULT(0))
            }
            // (the mouse's buttons on the side go back and forward wherever the pointer is; Java hears only of those over the page)
            WM_NCXBUTTONDOWN | WM_NCXBUTTONDBLCLK | WM_NCXBUTTONUP if under(w, l).is_some() => {
                let mut p = point(l);
                let what = if message == WM_NCXBUTTONUP {
                    WM_XBUTTONUP
                } else {
                    WM_XBUTTONDOWN
                };
                // SAFETY: the point is written during the call; numbers alone go to this process's own window.
                unsafe {
                    let _ = ScreenToClient(w, &mut p);
                    let to = LPARAM((p.y as isize & 0xffff) << 16 | (p.x as isize & 0xffff));
                    let _ = PostMessageW(Some(w), what, WPARAM(super::rules::side_button(hit.0)), to);
                }
                Some(LRESULT(1))
            }
            WM_CAPTURECHANGED => {
                tell(None, false);
                None
            }
            // (said of every setting there is: which one it was is not always in it)
            WM_SETTINGCHANGE => {
                let before = MOTION.load(SeqCst);
                let now = motion();
                let listener = held(&LISTENER).clone();
                if let Some(l) = listener.filter(|_| now != before) {
                    l.motion(now);
                }
                None
            }
            _ => None,
        }
    }

    static SENT: AtomicIsize = AtomicIsize::new(0);
    extern "system" fn sent(code: i32, a: WPARAM, l: LPARAM) -> LRESULT {
        if code >= 0 {
            // SAFETY: with such a code it is the message.
            let m = unsafe { &*(l.0 as *const windows::Win32::UI::WindowsAndMessaging::CWPSTRUCT) };
            if matches!(m.message, WM_PAINT | 0x14 | 0x85 | WM_NCCALCSIZE) {
                // SAFETY: only asked.
                let open = unsafe { windows::Win32::Graphics::Gdi::GetUpdateRect(m.hwnd, None, false) }.as_bool();
                log(format!(
                    "SENT {:x} to {} open {open}",
                    m.message,
                    if m.hwnd.0 as isize == WINDOW.load(SeqCst) {
                        "us"
                    } else {
                        "another"
                    }
                ));
            }
        }
        // SAFETY: handed on as it came.
        unsafe { CallNextHookEx(None, code, a, l) }
    }

    /// The window is held, or let go: [`waits`] is asked only meanwhile.
    fn pulled(on: bool) {
        SIZED.store(false, SeqCst);
        // SAFETY: a hook on this thread alone, whose procedure is there as long as the process; it is taken away by the number it got.
        unsafe {
            let hook = if on {
                SetWindowsHookExW(WH_GETMESSAGE, Some(waits), None, GetCurrentThreadId()).map_or(0, |h| h.0 as isize)
            } else {
                0
            };
            let other = if on {
                SetWindowsHookExW(
                    windows::Win32::UI::WindowsAndMessaging::WH_CALLWNDPROC,
                    Some(sent),
                    None,
                    GetCurrentThreadId(),
                )
                .map_or(0, |h| h.0 as isize)
            } else {
                0
            };
            let first = SENT.swap(other, SeqCst);
            if first != 0 {
                let _ = UnhookWindowsHookEx(HHOOK(first as *mut c_void));
            }
            let before = PULLED.swap(hook, SeqCst);
            if before != 0 {
                let _ = UnhookWindowsHookEx(HHOOK(before as *mut c_void));
            }
        }
    }

    /// Each message on its way to the window. Skiko draws a new size before the window gets it (WindowFrame.together), and after it
    /// the same once more, for Java and Compose ask for that; the next size waited for that second picture, so there were half as many.
    /// While sizes come it is left out: the next one shows everything, and [`HAND_RESTS`] asks for it once none comes.
    extern "system" fn waits(code: i32, taken: WPARAM, l: LPARAM) -> LRESULT {
        if code >= 0 {
            // SAFETY: as below.
            let m = unsafe { &*(l.0 as *const MSG) };
            log(format!(
                "got {:x} for {} taken {}",
                m.message,
                if m.hwnd.0 as isize == WINDOW.load(SeqCst) {
                    "us"
                } else {
                    "another"
                },
                taken.0
            ));
        }
        if code >= 0 && SIZED.load(SeqCst) {
            // SAFETY: with such a code it is the message, which belongs to this procedure until it returns.
            let m = unsafe { &mut *(l.0 as *mut MSG) };
            if m.message == WM_PAINT && m.hwnd.0 as isize == WINDOW.load(SeqCst) {
                // SAFETY: this process's own window.
                let _ = unsafe { ValidateRect(Some(m.hwnd), None) };
                m.message = WM_NULL;
            }
        }
        // SAFETY: handed on as it came.
        unsafe { CallNextHookEx(None, code, taken, l) }
    }

    fn own(w: HWND, message: u32, a: WPARAM, l: LPARAM) -> LRESULT {
        let own = OWN.load(SeqCst);
        // SAFETY: the procedure this window had when [`before`] was put in front of it, or Windows' own.
        unsafe {
            if own == 0 {
                DefWindowProcW(w, message, a, l)
            } else {
                CallWindowProcW(std::mem::transmute::<isize, WNDPROC>(own), w, message, a, l)
            }
        }
    }

    // (for one run on CI's Windows, taken out again)
    static LOG: Mutex<Vec<String>> = Mutex::new(Vec::new());
    static DEPTH: AtomicIsize = AtomicIsize::new(0);
    fn log(what: String) {
        if PULLED.load(SeqCst) == 0 {
            return;
        }
        let t = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map_or(0.0, |d| (d.as_micros() % 1_000_000_000) as f64 / 1000.0);
        let deep = "  ".repeat(DEPTH.load(SeqCst).max(0) as usize);
        held(&LOG).push(format!("{t:.1} {deep}{what}"));
    }
    fn told() {
        let mut all = held(&LOG);
        all.retain(|l| !l.contains("c148"));
        let from = all.len() / 3;
        for line in all.iter().skip(from).take(160) {
            eprintln!("LOG {line}");
        }
        eprintln!("LOG ----- of {}", all.len());
        all.clear();
    }

    extern "system" fn before(w: HWND, message: u32, a: WPARAM, l: LPARAM) -> LRESULT {
        if message == WM_EXITSIZEMOVE {
            told();
        }
        let more = if message == WM_NCCALCSIZE && a.0 != 0 {
            // SAFETY: with a true `a` this message carries these.
            let r = unsafe { &*(l.0 as *const NCCALCSIZE_PARAMS) };
            // SAFETY: as Windows gives it, only read.
            let f = unsafe { &*r.lppos };
            format!(" {:?} was {:?} flags {:x}", r.rgrc[0], r.rgrc[1], f.flags.0)
        } else if message == WM_WINDOWPOSCHANGED || message == 0x46 {
            // SAFETY: this message carries it.
            let f = unsafe { &*(l.0 as *const WINDOWPOS) };
            format!(" {}x{} flags {:x}", f.cx, f.cy, f.flags.0)
        } else {
            String::new()
        };
        log(format!("{message:x}{more}"));
        DEPTH.fetch_add(1, SeqCst);
        let done = before2(w, message, a, l);
        DEPTH.fetch_sub(1, SeqCst);
        if matches!(message, WM_NCCALCSIZE | WM_WINDOWPOSCHANGED | 0x5 | 0xf | 0x214) {
            // SAFETY: only asked.
            let open = unsafe { windows::Win32::Graphics::Gdi::GetUpdateRect(w, None, false) }.as_bool();
            log(format!("{message:x} done, open {open}"));
        }
        done
    }

    extern "system" fn before2(w: HWND, message: u32, a: WPARAM, l: LPARAM) -> LRESULT {
        if WINDOW.load(SeqCst) == w.0 as isize {
            if message == WM_NCDESTROY {
                // (the number may be another window's later)
                WINDOW.store(0, SeqCst);
                *held(&LISTENER) = None;
            } else if let Some(done) = hear(w, message, a, l) {
                return done;
            }
        }
        own(w, message, a, l)
    }
}

#[cfg(not(windows))]
mod os {
    use super::{FrameListener, FramePlaces, FrameSpot};
    use crate::DesktopError;
    use std::sync::Arc;

    pub fn take(_: isize, _: Arc<dyn FrameListener>) -> Result<(), DesktopError> {
        Err(DesktopError::Missing {
            reason: "no Windows".to_owned(),
        })
    }

    pub fn motion() -> bool {
        true
    }

    pub fn places(_: FramePlaces) {}

    pub fn small(_: isize, _: bool) -> Result<(), DesktopError> {
        Err(DesktopError::Missing {
            reason: "no Windows".to_owned(),
        })
    }

    pub fn dark(_: isize, _: bool) -> Result<(), DesktopError> {
        Err(DesktopError::Missing {
            reason: "no Windows".to_owned(),
        })
    }

    pub fn spot(_: isize, _: i32, _: i32) -> FrameSpot {
        FrameSpot::Other
    }
}
