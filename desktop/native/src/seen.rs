//! Whether anybody can see the window: a moving cover rests while it is minimized, wholly under other windows or on another
//! desktop, and while the screen is off or the PC locked. Asked now and then, as Windows does not say when it changes.

/// Whether any of the window's own points are on a screen that is on. A window there is none of is not seen.
#[uniffi::export]
pub fn window_seen(window: i64) -> bool {
    os::seen(window)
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

#[cfg(windows)]
mod os {
    use super::{Place, Rest};
    use std::ffi::c_void;
    use std::sync::Once;
    use std::sync::atomic::{AtomicBool, Ordering};
    use windows::Win32::Foundation::{COLORREF, HANDLE, HWND, RECT};
    use windows::Win32::Graphics::Dwm::{DWMWA_CLOAKED, DWMWA_EXTENDED_FRAME_BOUNDS, DwmGetWindowAttribute};
    use windows::Win32::System::Power::{
        DEVICE_NOTIFY_SUBSCRIBE_PARAMETERS, ES_DISPLAY_REQUIRED, ES_SYSTEM_REQUIRED, GetSystemPowerStatus,
        POWERBROADCAST_SETTING, PowerSettingRegisterNotification, SYSTEM_POWER_STATUS, SetThreadExecutionState,
    };
    use windows::Win32::System::StationsAndDesktops::{
        CloseDesktop, DESKTOP_CONTROL_FLAGS, DESKTOP_READOBJECTS, OpenInputDesktop,
    };
    use windows::Win32::System::SystemServices::GUID_CONSOLE_DISPLAY_STATE;
    use windows::Win32::UI::WindowsAndMessaging::{
        DEVICE_NOTIFY_CALLBACK, GW_HWNDPREV, GWL_EXSTYLE, GetLayeredWindowAttributes, GetSystemMetrics, GetWindow,
        GetWindowLongW, IsIconic, IsWindow, IsWindowVisible, LAYERED_WINDOW_ATTRIBUTES_FLAGS, LWA_ALPHA,
        PBT_POWERSETTINGCHANGE, SM_CXVIRTUALSCREEN, SM_CYVIRTUALSCREEN, SM_XVIRTUALSCREEN, SM_YVIRTUALSCREEN,
        WS_EX_LAYERED, WS_EX_TRANSPARENT,
    };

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
            .ok()?;
            Some(Place(r.left, r.top, r.right, r.bottom)).filter(|p| !p.is_empty())
        }
    }

    /// Nothing behind it can be seen.
    fn solid(w: HWND) -> bool {
        // SAFETY: only asks.
        unsafe {
            let style = GetWindowLongW(w, GWL_EXSTYLE) as u32;
            if style & WS_EX_TRANSPARENT.0 != 0 {
                return false;
            }
            if style & WS_EX_LAYERED.0 == 0 {
                return true;
            }
            let (mut key, mut alpha, mut said) = (COLORREF(0), 0_u8, LAYERED_WINDOW_ATTRIBUTES_FLAGS(0));
            GetLayeredWindowAttributes(w, Some(&mut key), Some(&mut alpha), Some(&mut said)).is_ok()
                && said == LWA_ALPHA
                && alpha == 255
        }
    }

    pub fn seen(window: i64) -> bool {
        let w = HWND(window as usize as *mut c_void);
        // SAFETY: only asks; the number may be of no window.
        if window == 0 || !unsafe { IsWindow(Some(w)) }.as_bool() || dark() || locked() {
            return false;
        }
        let Some(own) = place(w) else { return false };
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
        let mut rest = Rest(vec![own.within(all)]);
        if rest.0[0].is_empty() {
            return false;
        }
        // (those in front, one after another; at most so many, as they may change places meanwhile)
        let mut at = w;
        for _ in 0..500 {
            // SAFETY: only asks; none in front is an error.
            let Ok(next) = (unsafe { GetWindow(at, GW_HWNDPREV) }) else {
                return true;
            };
            at = next;
            if let Some(p) = place(at).filter(|_| solid(at))
                && !rest.cover(p)
            {
                return false;
            }
        }
        true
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
    pub fn seen(_: i64) -> bool {
        true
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

    #[cfg(windows)]
    #[test]
    fn no_window_is_not_seen() {
        assert!(!window_seen(0));
        assert!(!window_seen(0x7fff_fff0));
    }
}
