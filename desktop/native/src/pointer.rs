//! Whether a finger or the mouse is at the window. Windows hands an app that does not ask for touch every finger as the
//! mouse, and Java hands that on without a word; only Windows itself still knows, while the message is being heard. So a
//! small procedure is put in front of those of the panes Java lays in the window, which is where the mouse arrives; it notes
//! who sent each message of the mouse's and changes nothing.

/// The last message of the mouse's in a watched window.
#[derive(Clone, Copy, Debug, PartialEq, uniffi::Record)]
pub struct LastPointer {
    /// A finger or a pen made it, not the mouse.
    pub finger: bool,
    /// How long ago, in milliseconds.
    pub ago: u32,
}

/// Watches Java's panes in the app's window, which Windows numbers so; those already watched are left alone. How many are
/// watched now: Java may make new ones, so this is asked again when [`pointer`] knows nothing of a press. (The window itself
/// is left alone: the taskbar's buttons have a procedure there, and it hears of the mouse only at its frame.)
#[uniffi::export]
pub fn watch_pointer(window: i64) -> u32 {
    os::watch(window as isize)
}

/// None: no watched window has heard of the mouse yet, or this is no Windows.
#[uniffi::export]
pub fn pointer() -> Option<LastPointer> {
    os::pointer()
}

#[cfg_attr(not(windows), allow(dead_code))]
mod note {
    /// What Windows writes beside a message it made out of a pen or a finger (Microsoft, "Distinguishing Pen Input from
    /// Mouse and Touch"): the upper 24 bits; the lowest 8 say which one.
    pub fn by_hand(extra: isize) -> bool {
        extra as u32 & 0xffff_ff00 == 0xff51_5700
    }

    /// One message as one number, so that it is never read half: 0 is none yet.
    pub fn pack(ms: u32, finger: bool) -> u64 {
        1 << 33 | u64::from(ms) << 1 | u64::from(finger)
    }

    pub fn unpack(noted: u64, now: u32) -> Option<super::LastPointer> {
        (noted != 0).then(|| super::LastPointer {
            finger: noted & 1 == 1,
            ago: now.wrapping_sub((noted >> 1) as u32),
        })
    }

    #[cfg(test)]
    mod tests {
        use super::*;
        use crate::pointer::LastPointer;

        #[test]
        fn a_finger_and_a_pen_are_told_from_the_mouse() {
            // (Windows on 64 bit widens the number with ones or with zeros)
            for touch in [0xff51_5780u32, 0xff51_57ff, 0xff51_5700] {
                assert!(by_hand(touch as isize), "{touch:x}");
                assert!(by_hand(touch as i32 as isize), "{touch:x}");
            }
            for mouse in [0, 1, 0x1234, 0xff51_5600u32 as isize, -1] {
                assert!(!by_hand(mouse), "{mouse:x}");
            }
        }

        #[test]
        fn a_note_says_who_and_how_long_ago() {
            assert_eq!(unpack(0, 500), None);
            // (the very first millisecond is a note too)
            assert_eq!(unpack(pack(0, false), 0), Some(LastPointer { finger: false, ago: 0 }));
            assert_eq!(
                unpack(pack(400, true), 500),
                Some(LastPointer { finger: true, ago: 100 })
            );
            // (the clock starts anew after 49 days)
            assert_eq!(
                unpack(pack(u32::MAX, false), 4),
                Some(LastPointer { finger: false, ago: 5 })
            );
        }
    }
}

#[cfg(windows)]
mod os {
    use super::note::{by_hand, pack, unpack};
    use std::ffi::c_void;
    use std::sync::atomic::{AtomicU64, Ordering::Relaxed};
    use std::sync::{Mutex, MutexGuard, PoisonError};
    use windows::Win32::Foundation::{HWND, LPARAM, LRESULT, WPARAM};
    use windows::Win32::System::SystemInformation::GetTickCount;
    use windows::Win32::UI::WindowsAndMessaging::{
        CallWindowProcW, DefWindowProcW, EnumChildWindows, GWLP_WNDPROC, GetClassNameW, GetMessageExtraInfo,
        GetWindowLongPtrW, HTTRANSPARENT, IsWindow, SetWindowLongPtrW, WM_MOUSEFIRST, WM_MOUSELAST, WM_NCDESTROY,
        WM_NCHITTEST, WNDPROC,
    };
    use windows_core::BOOL;

    static LAST: AtomicU64 = AtomicU64::new(0);

    /// The watched windows, each with the procedure it had.
    static WATCHED: Mutex<Vec<(isize, isize)>> = Mutex::new(Vec::new());

    fn watched() -> MutexGuard<'static, Vec<(isize, isize)>> {
        WATCHED.lock().unwrap_or_else(PoisonError::into_inner)
    }

    fn now() -> u32 {
        // SAFETY: it only reads Windows' clock.
        unsafe { GetTickCount() }
    }

    pub fn pointer() -> Option<super::LastPointer> {
        unpack(LAST.load(Relaxed), now())
    }

    pub fn watch(window: isize) -> u32 {
        let window = HWND(window as *mut c_void);
        // SAFETY: the numbers are only looked up; `each` is called during the call alone and adds to `found`, which outlives it.
        unsafe {
            if !IsWindow(Some(window)).as_bool() {
                return 0;
            }
            let mut found: Vec<HWND> = Vec::new();
            let _ = EnumChildWindows(Some(window), Some(each), LPARAM(&raw mut found as isize));
            for w in found {
                in_front_of(w);
            }
        }
        watched().len() as u32
    }

    /// SAFETY: `l` is the list of [`watch`], which waits for this.
    unsafe extern "system" fn each(window: HWND, l: LPARAM) -> BOOL {
        let mut name = [0; 16];
        // SAFETY: Windows writes at most as many letters as `name` has.
        let n = unsafe { GetClassNameW(window, &mut name) };
        // (Java's own only: another library's pane may expect to find its procedure where it put it)
        if String::from_utf16_lossy(&name[..n.max(0) as usize]).starts_with("SunAwt") {
            // SAFETY: see above; nothing else reads the list meanwhile.
            unsafe { (*(l.0 as *mut Vec<HWND>)).push(window) };
        }
        true.into()
    }

    /// SAFETY: `window` is a window of this process.
    unsafe fn in_front_of(window: HWND) {
        let mut all = watched();
        let id = window.0 as isize;
        if all.iter().any(|(w, _)| *w == id) {
            return;
        }
        // SAFETY: the old procedure is in the list before the new one is called (which waits for the list).
        unsafe {
            let own = GetWindowLongPtrW(window, GWLP_WNDPROC);
            if own != 0 {
                all.push((id, own));
                SetWindowLongPtrW(window, GWLP_WNDPROC, noting as *const () as isize);
            }
        }
    }

    /// On the window's own thread, before Java's.
    extern "system" fn noting(window: HWND, message: u32, w: WPARAM, l: LPARAM) -> LRESULT {
        if (WM_MOUSEFIRST..=WM_MOUSELAST).contains(&message) {
            // SAFETY: it reads what came with the message this thread is hearing now.
            let extra = unsafe { GetMessageExtraInfo() };
            LAST.store(pack(now(), by_hand(extra.0)), Relaxed);
        }
        // (the window's upper row and its buttons: the window itself answers for them, frame.rs)
        if message == WM_NCHITTEST && crate::frame::passes(window, l) {
            return LRESULT(HTTRANSPARENT as isize);
        }
        let id = window.0 as isize;
        let own = {
            let mut all = watched();
            let at = all.iter().position(|(w, _)| *w == id);
            // (its last message: the number may be another window's later)
            if message == WM_NCDESTROY {
                at.map(|i| all.swap_remove(i).1)
            } else {
                at.map(|i| all[i].1)
            }
        };
        // SAFETY: `own` is the procedure this window had when this one was put in front of it; the list is let go before the call,
        // which may come back here.
        unsafe {
            match own {
                Some(own) => CallWindowProcW(std::mem::transmute::<isize, WNDPROC>(own), window, message, w, l),
                None => DefWindowProcW(window, message, w, l),
            }
        }
    }
}

#[cfg(not(windows))]
mod os {
    pub fn watch(_: isize) -> u32 {
        0
    }

    pub fn pointer() -> Option<super::LastPointer> {
        None
    }
}
