//! The window over the whole screen and back (F11). Java's own full screen puts the window away as soon as another one is
//! used, on another screen too, and leaves the title bar on; so the frame is taken off here instead, as a browser does.

use crate::DesktopError;

/// `window`: the app's, as Windows numbers it. `on`: without its frame over all of the screen it is on; false: as it was.
#[uniffi::export]
pub fn fill_screen(window: i64, on: bool) -> Result<(), DesktopError> {
    os::fill(window as isize, on)
}

#[cfg(windows)]
mod os {
    use crate::DesktopError;
    use std::ffi::c_void;
    use std::sync::Mutex;
    use windows::Win32::Foundation::HWND;
    use windows::Win32::Graphics::Gdi::{GetMonitorInfoW, MONITOR_DEFAULTTONEAREST, MONITORINFO, MonitorFromWindow};
    use windows::Win32::UI::WindowsAndMessaging::{
        GWL_STYLE, GetWindowLongPtrW, GetWindowPlacement, HWND_TOP, SWP_FRAMECHANGED, SWP_NOMOVE, SWP_NOOWNERZORDER,
        SWP_NOSIZE, SWP_NOZORDER, SetWindowLongPtrW, SetWindowPlacement, SetWindowPos, WINDOWPLACEMENT,
        WS_OVERLAPPEDWINDOW,
    };

    /// The window that fills its screen, and how it was before.
    struct Was {
        window: isize,
        style: isize,
        place: WINDOWPLACEMENT,
    }

    static WAS: Mutex<Option<Was>> = Mutex::new(None);

    pub fn fill(window: isize, on: bool) -> Result<(), DesktopError> {
        let mut was = WAS.lock().unwrap_or_else(|e| e.into_inner());
        if on == was.as_ref().is_some_and(|w| w.window == window) {
            return Ok(());
        }
        let hwnd = HWND(window as *mut c_void);
        let done = if on {
            cover(hwnd).map(|w| *was = Some(w))
        } else {
            match was.take() {
                Some(w) => back(hwnd, &w),
                None => Ok(()),
            }
        };
        done.map_err(|e| DesktopError::Refused { reason: e.to_string() })
    }

    fn cover(hwnd: HWND) -> windows::core::Result<Was> {
        let mut place = WINDOWPLACEMENT {
            length: size_of::<WINDOWPLACEMENT>() as u32,
            ..Default::default()
        };
        let mut screen = MONITORINFO {
            cbSize: size_of::<MONITORINFO>() as u32,
            ..Default::default()
        };
        // SAFETY: both are filled during the calls, and say how large they are.
        unsafe {
            GetWindowPlacement(hwnd, &mut place)?;
            GetMonitorInfoW(MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST), &mut screen).ok()?;
        }
        // SAFETY: a number of the window's.
        let style = unsafe { GetWindowLongPtrW(hwnd, GWL_STYLE) };
        let r = screen.rcMonitor;
        // SAFETY: numbers alone; the window belongs to this process.
        unsafe {
            SetWindowLongPtrW(hwnd, GWL_STYLE, style & !(WS_OVERLAPPEDWINDOW.0 as isize));
            let put = SetWindowPos(
                hwnd,
                Some(HWND_TOP),
                r.left,
                r.top,
                r.right - r.left,
                r.bottom - r.top,
                SWP_NOOWNERZORDER | SWP_FRAMECHANGED,
            );
            if put.is_err() {
                SetWindowLongPtrW(hwnd, GWL_STYLE, style);
            }
            put?;
        }
        Ok(Was {
            window: hwnd.0 as isize,
            style,
            place,
        })
    }

    fn back(hwnd: HWND, was: &Was) -> windows::core::Result<()> {
        // SAFETY: numbers alone, and a placement Windows wrote itself.
        unsafe {
            SetWindowLongPtrW(hwnd, GWL_STYLE, was.style);
            SetWindowPlacement(hwnd, &was.place)?;
            SetWindowPos(
                hwnd,
                None,
                0,
                0,
                0,
                0,
                SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOOWNERZORDER | SWP_FRAMECHANGED,
            )
        }
    }
}

#[cfg(not(windows))]
mod os {
    use crate::DesktopError;

    pub fn fill(_: isize, _: bool) -> Result<(), DesktopError> {
        Err(DesktopError::Missing {
            reason: "no Windows".to_owned(),
        })
    }
}
