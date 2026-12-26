//! Whether anybody can see the window: a moving cover rests while it is minimized, wholly under other windows or on another
//! desktop, and while the screen is off or the PC locked. Asked now and then, as Windows does not say when it changes.

/// Whether any of the window's own points are on a screen that is on.
#[derive(Clone, Debug, Default, PartialEq, uniffi::Record)]
pub struct Sight {
    /// Why nobody can see it, for the report; nothing: somebody may. A window there is none of is not seen.
    pub unseen: Option<String>,
    /// What spoke against it and did not count, for the report.
    pub though: Option<String>,
}

#[uniffi::export]
pub fn window_sight(window: i64) -> Sight {
    os::sight(window)
}

/// Whether Windows saves the battery now (its own switch, or the battery is low).
#[uniffi::export]
pub fn saving_battery() -> bool {
    os::saving()
}

/// The screen stays on, and the PC awake, as long as from the last touch of a key: asked for again and again while a video plays.
/// Nothing is left behind once it is not.
#[uniffi::export]
pub fn stay_awake() {
    os::awake();
}

/// Left, top, right, bottom; right and bottom are the first ones outside.
#[cfg(any(windows, test))]
#[derive(Clone, Copy, Debug, PartialEq)]
struct Place(i32, i32, i32, i32);

#[cfg(any(windows, test))]
impl Place {
    fn is_empty(self) -> bool {
        self.2 <= self.0 || self.3 <= self.1
    }

    fn within(self, o: Self) -> Self {
        Self(self.0.max(o.0), self.1.max(o.1), self.2.min(o.2), self.3.min(o.3))
    }

    /// What of this `over` leaves: up to four places.
    fn without(self, over: Self, left: &mut Vec<Self>) {
        let hid = self.within(over);
        if hid.is_empty() {
            left.push(self);
            return;
        }
        let parts = [
            Self(self.0, self.1, self.2, hid.1),
            Self(self.0, hid.3, self.2, self.3),
            Self(self.0, hid.1, hid.0, hid.3),
            Self(hid.2, hid.1, self.2, hid.3),
        ];
        left.extend(parts.into_iter().filter(|p| !p.is_empty()));
    }
}

/// Takes one place after another away; false once nothing is left.
#[cfg(any(windows, test))]
struct Rest(Vec<Place>);

#[cfg(any(windows, test))]
impl Rest {
    fn cover(&mut self, over: Place) -> bool {
        let was = std::mem::take(&mut self.0);
        was.into_iter().for_each(|p| p.without(over, &mut self.0));
        !self.0.is_empty()
    }
}

/// What a window says of itself.
#[cfg(any(windows, test))]
#[derive(Clone, Copy, Debug, Default, PartialEq)]
struct Look {
    /// Clicks go through it.
    through: bool,
    /// A floating tool, or one that is never used itself: often larger than what is seen of it.
    tool: bool,
    /// Laid over what is behind it, and not said to be opaque.
    clear: bool,
    /// Cut into a shape that is no single place.
    cut: bool,
    titled: bool,
    /// The one in use.
    used: bool,
}

#[cfg(any(windows, test))]
impl Look {
    /// Nothing behind it can be seen, as far as Windows tells. Programs, and Windows itself, keep windows over the whole screen
    /// that are clear without saying so. They have no title and nobody uses them, so one without a title counts only while it is
    /// in use, as a game or a film over the whole screen is. A clip that moves unseen costs little; one that stands is broken.
    fn hides(self) -> bool {
        !(self.through || self.tool || self.clear || self.cut) && (self.titled || self.used)
    }

    /// For the report: never whose it is.
    fn words(self, p: Place) -> String {
        let kind = match self {
            Self { through: true, .. } => "clicks go through",
            Self { tool: true, .. } => "a tool",
            Self { clear: true, .. } => "clear",
            Self { cut: true, .. } => "cut out",
            Self { titled: true, .. } => "titled",
            Self { used: true, .. } => "untitled, in use",
            _ => "untitled",
        };
        format!("under another window ({kind}, {}x{})", p.2 - p.0, p.3 - p.1)
    }
}

#[cfg(windows)]
mod os {
    use super::{Look, Place, Rest, Sight};
    use std::ffi::c_void;
    use std::sync::Once;
    use std::sync::atomic::{AtomicBool, Ordering};
    use windows::Win32::Foundation::{COLORREF, HANDLE, HWND, RECT};
    use windows::Win32::Graphics::Dwm::{DWMWA_CLOAKED, DWMWA_EXTENDED_FRAME_BOUNDS, DwmGetWindowAttribute};
    use windows::Win32::Graphics::Gdi::{COMPLEXREGION, GetWindowRgnBox, RGN_ERROR};
    use windows::Win32::System::Power::{
        DEVICE_NOTIFY_SUBSCRIBE_PARAMETERS, ES_DISPLAY_REQUIRED, ES_SYSTEM_REQUIRED, GetSystemPowerStatus,
        POWERBROADCAST_SETTING, PowerSettingRegisterNotification, SYSTEM_POWER_STATUS, SetThreadExecutionState,
    };
    use windows::Win32::System::StationsAndDesktops::{
        CloseDesktop, DESKTOP_CONTROL_FLAGS, DESKTOP_READOBJECTS, OpenInputDesktop,
    };
    use windows::Win32::System::SystemInformation::GetTickCount;
    use windows::Win32::System::SystemServices::GUID_CONSOLE_DISPLAY_STATE;
    use windows::Win32::UI::Input::KeyboardAndMouse::{GetLastInputInfo, LASTINPUTINFO};
    use windows::Win32::UI::WindowsAndMessaging::{
        DEVICE_NOTIFY_CALLBACK, GW_HWNDPREV, GWL_EXSTYLE, GWL_STYLE, GetForegroundWindow, GetLayeredWindowAttributes,
        GetSystemMetrics, GetWindow, GetWindowLongW, GetWindowRect, IsIconic, IsWindow, IsWindowVisible,
        LAYERED_WINDOW_ATTRIBUTES_FLAGS, LWA_ALPHA, PBT_POWERSETTINGCHANGE, SM_CXVIRTUALSCREEN, SM_CYVIRTUALSCREEN,
        SM_XVIRTUALSCREEN, SM_YVIRTUALSCREEN, WS_CAPTION, WS_EX_LAYERED, WS_EX_NOACTIVATE, WS_EX_TOOLWINDOW,
        WS_EX_TRANSPARENT,
    };

    /// So long after the last key or touch of the mouse nobody may be there any more.
    const TOUCHED_MS: u32 = 30_000;

    static DARK: AtomicBool = AtomicBool::new(false);

    /// Windows says it at once and at every change: 0 the screen is off, 1 on, 2 dimmed.
    unsafe extern "system" fn screen(_: *const c_void, kind: u32, setting: *const c_void) -> u32 {
        if kind == PBT_POWERSETTINGCHANGE && !setting.is_null() {
            // SAFETY: with that kind it is such a setting, there until this returns; the one asked for is a number.
            let data = unsafe { (*setting.cast::<POWERBROADCAST_SETTING>()).Data[0] };
            DARK.store(data == 0, Ordering::Relaxed);
        }
        0
    }

    fn dark() -> bool {
        static ASKED: Once = Once::new();
        ASKED.call_once(|| {
            let mut to = DEVICE_NOTIFY_SUBSCRIBE_PARAMETERS {
                Callback: Some(screen),
                Context: std::ptr::null_mut(),
            };
            let mut kept = std::ptr::null_mut();
            // SAFETY: `to` is copied during the call; the function is there as long as the program. Without it: the screen is on.
            let _ = unsafe {
                PowerSettingRegisterNotification(
                    &GUID_CONSOLE_DISPLAY_STATE,
                    DEVICE_NOTIFY_CALLBACK,
                    HANDLE((&raw mut to).cast()),
                    &mut kept,
                )
            };
        });
        DARK.load(Ordering::Relaxed)
    }

    /// The lock screen, or Windows asking for an administrator, stands on a desktop of its own that no program may open.
    fn locked() -> bool {
        // SAFETY: opened to see whether it can be, and closed.
        unsafe {
            match OpenInputDesktop(DESKTOP_CONTROL_FLAGS(0), false, DESKTOP_READOBJECTS) {
                Ok(d) => {
                    let _ = CloseDesktop(d);
                    false
                }
                Err(_) => true,
            }
        }
    }

    /// Where a window is drawn, if it is: not hidden, minimized or on another desktop.
    fn place(w: HWND) -> Option<Place> {
        // SAFETY: only asks; a window that is gone by now answers with nothing.
        unsafe {
            if !IsWindowVisible(w).as_bool() || IsIconic(w).as_bool() {
                return None;
            }
            let mut cloaked = 0_u32;
            let _ = DwmGetWindowAttribute(w, DWMWA_CLOAKED, (&raw mut cloaked).cast(), size_of::<u32>() as u32);
            if cloaked != 0 {
                return None;
            }
            let mut r = RECT::default();
            DwmGetWindowAttribute(
                w,
                DWMWA_EXTENDED_FRAME_BOUNDS,
                (&raw mut r).cast(),
                size_of::<RECT>() as u32,
            )
            .or_else(|_| GetWindowRect(w, &mut r))
            .ok()?;
            Some(Place(r.left, r.top, r.right, r.bottom)).filter(|p| !p.is_empty())
        }
    }

    /// What of a window drawn at `p` there is, and what it says of itself.
    fn look(w: HWND, p: Place, used: HWND) -> (Place, Look) {
        // SAFETY: only asks; a window that is gone by now answers with nothing.
        unsafe {
            let (style, more) = (
                GetWindowLongW(w, GWL_STYLE) as u32,
                GetWindowLongW(w, GWL_EXSTYLE) as u32,
            );
            let (mut key, mut alpha, mut said) = (COLORREF(0), 0_u8, LAYERED_WINDOW_ATTRIBUTES_FLAGS(0));
            let opaque = more & WS_EX_LAYERED.0 == 0
                || GetLayeredWindowAttributes(w, Some(&mut key), Some(&mut alpha), Some(&mut said)).is_ok()
                    && said == LWA_ALPHA
                    && alpha == 255;
            // (one that is cut to a shape: only what is left of it, said from its own corner)
            let (mut cut, mut all) = (RECT::default(), RECT::default());
            let shape = GetWindowRgnBox(w, &mut cut);
            let left = if shape != RGN_ERROR && GetWindowRect(w, &mut all).is_ok() {
                p.within(Place(
                    all.left + cut.left,
                    all.top + cut.top,
                    all.left + cut.right,
                    all.top + cut.bottom,
                ))
            } else {
                p
            };
            let is = Look {
                through: more & WS_EX_TRANSPARENT.0 != 0,
                tool: more & (WS_EX_TOOLWINDOW.0 | WS_EX_NOACTIVATE.0) != 0,
                clear: !opaque,
                cut: shape == COMPLEXREGION,
                titled: style & WS_CAPTION.0 == WS_CAPTION.0,
                used: w == used,
            };
            (left, is)
        }
    }

    /// A key or the mouse was touched just now.
    fn touched() -> bool {
        let mut last = LASTINPUTINFO {
            cbSize: size_of::<LASTINPUTINFO>() as u32,
            dwTime: 0,
        };
        // SAFETY: written during the call.
        unsafe { GetLastInputInfo(&mut last).as_bool() && GetTickCount().wrapping_sub(last.dwTime) < TOUCHED_MS }
    }

    pub fn sight(window: i64) -> Sight {
        let w = HWND(window as usize as *mut c_void);
        // SAFETY: only asks; the number may be of no window.
        let (there, used) = unsafe { (window != 0 && IsWindow(Some(w)).as_bool(), GetForegroundWindow()) };
        let mut though = None;
        let unseen = if !there {
            Some("no window".to_owned())
        } else if let Some(own) = place(w) {
            let over = covered(w, own, used, &mut though);
            if dark() {
                Some("the screen is off".to_owned())
            } else if locked() {
                Some("the PC is locked".to_owned())
            } else {
                over
            }
        } else {
            return Sight {
                unseen: Some("minimized, hidden or on another desktop".to_owned()),
                though,
            };
        };
        // (somebody works in it: they see it, whatever else Windows says)
        if there && unseen.is_some() && w == used && touched() {
            return Sight {
                unseen: None,
                though: unseen,
            };
        }
        Sight { unseen, though }
    }

    /// Why nothing of it is left to see; `though`: a window over all of it that does not count.
    fn covered(w: HWND, own: Place, used: HWND, though: &mut Option<String>) -> Option<String> {
        // SAFETY: only asks for four numbers.
        let all = unsafe {
            let (x, y) = (GetSystemMetrics(SM_XVIRTUALSCREEN), GetSystemMetrics(SM_YVIRTUALSCREEN));
            Place(
                x,
                y,
                x + GetSystemMetrics(SM_CXVIRTUALSCREEN),
                y + GetSystemMetrics(SM_CYVIRTUALSCREEN),
            )
        };
        let own = own.within(all);
        if own.is_empty() {
            return Some("outside the screens".to_owned());
        }
        let mut rest = Rest(vec![own]);
        // (those in front, one after another; at most so many, as they may change places meanwhile)
        let mut at = w;
        for _ in 0..500 {
            // SAFETY: only asks; none in front is an error.
            let Ok(next) = (unsafe { GetWindow(at, GW_HWNDPREV) }) else {
                return None;
            };
            at = next;
            let Some(p) = place(at) else { continue };
            let (left, is) = look(at, p, used);
            if !is.hides() {
                if own.within(p) == own {
                    though.get_or_insert_with(|| is.words(p));
                }
            } else if !rest.cover(left) {
                return Some(is.words(left));
            }
        }
        None
    }

    pub fn saving() -> bool {
        let mut is = SYSTEM_POWER_STATUS::default();
        // SAFETY: written during the call.
        unsafe { GetSystemPowerStatus(&mut is) }.is_ok() && is.SystemStatusFlag == 1
    }

    pub fn awake() {
        // SAFETY: no memory; without ES_CONTINUOUS it only sets Windows' two clocks back.
        unsafe { SetThreadExecutionState(ES_DISPLAY_REQUIRED | ES_SYSTEM_REQUIRED) };
    }
}

#[cfg(not(windows))]
mod os {
    /// Elsewhere nobody asks.
    pub fn sight(_: i64) -> super::Sight {
        super::Sight::default()
    }

    pub fn saving() -> bool {
        false
    }

    pub fn awake() {}
}

#[cfg(test)]
mod tests {
    use super::*;

    fn left(own: Place, over: &[Place]) -> bool {
        let mut r = Rest(vec![own]);
        over.iter().all(|o| r.cover(*o))
    }

    #[test]
    fn a_window_is_seen_as_long_as_a_point_of_it_is() {
        let own = Place(100, 100, 900, 700);
        assert!(left(own, &[]));
        assert!(left(own, &[Place(0, 0, 100, 1080), Place(900, 0, 1920, 1080)]));
        // (one in the middle, one over a corner, all but the last line)
        assert!(left(own, &[Place(200, 200, 300, 300), Place(0, 0, 500, 500)]));
        assert!(left(own, &[Place(0, 0, 1920, 699)]));
        assert!(!left(own, &[Place(0, 0, 1920, 1080)]));
        assert!(!left(own, &[own]));
        // (two side by side, and four corners that meet)
        assert!(!left(own, &[Place(0, 0, 500, 1080), Place(500, 0, 1920, 1080)]));
        assert!(!left(
            own,
            &[
                Place(0, 0, 500, 400),
                Place(500, 0, 1000, 400),
                Place(0, 400, 501, 800),
                Place(499, 400, 1000, 800)
            ]
        ));
        assert!(left(
            own,
            &[
                Place(0, 0, 500, 400),
                Place(501, 0, 1000, 400),
                Place(0, 400, 500, 800),
                Place(500, 400, 1000, 800)
            ]
        ));
    }

    #[test]
    fn a_window_hides_what_is_behind_it_only_when_that_is_sure() {
        let titled = Look {
            titled: true,
            ..Look::default()
        };
        assert!(titled.hides());
        // (a game, or a film over the whole screen)
        let film = Look {
            used: true,
            ..Look::default()
        };
        assert!(film.hides());
        // (Windows' own and other programs' over the whole screen: as large, never used, and clear, which they do not say)
        assert!(!Look::default().hides());
        for of in [titled, film] {
            assert!(!Look { through: true, ..of }.hides());
            assert!(!Look { tool: true, ..of }.hides());
            assert!(!Look { clear: true, ..of }.hides());
            assert!(!Look { cut: true, ..of }.hides());
        }
        let said = Look::default().words(Place(-10, 0, 2550, 1600));
        assert_eq!("under another window (untitled, 2560x1600)", said);
    }

    #[cfg(windows)]
    #[test]
    fn no_window_is_not_seen() {
        assert_eq!(Some("no window"), window_sight(0).unseen.as_deref());
        assert_eq!(Some("no window"), window_sight(0x7fff_fff0).unseen.as_deref());
    }
}
