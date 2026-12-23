//! The window's title bar in the app's colours. Windows draws it, and since Windows 11 lets an app say in which colour.

use crate::DesktopError;

/// `window`: the app's, as Windows numbers it. `dark`: a dark bar with light buttons. `bar` and `text`: its colours, 0xRRGGBB,
/// which only Windows 11 takes: an older Windows has a bar of its own, dark or light, and refuses the rest.
#[uniffi::export]
pub fn dress_title_bar(window: i64, dark: bool, bar: u32, text: u32) -> Result<(), DesktopError> {
    os::dress(window as isize, dark, bar, text)
}

/// Windows writes a colour the other way round: 0x00BBGGRR.
#[cfg_attr(not(windows), allow(dead_code))]
fn windows_colour(rgb: u32) -> u32 {
    (rgb & 0xff) << 16 | rgb & 0xff00 | rgb >> 16 & 0xff
}

#[cfg(windows)]
mod os {
    use super::windows_colour;
    use crate::DesktopError;
    use std::ffi::c_void;
    use windows::Win32::Foundation::HWND;
    use windows::Win32::Graphics::Dwm::{
        DWMWA_CAPTION_COLOR, DWMWA_TEXT_COLOR, DWMWA_USE_IMMERSIVE_DARK_MODE, DWMWINDOWATTRIBUTE, DwmSetWindowAttribute,
    };

    pub fn dress(window: isize, dark: bool, bar: u32, text: u32) -> Result<(), DesktopError> {
        let set = |what: DWMWINDOWATTRIBUTE, value: u32| {
            // SAFETY: each of the three takes four bytes (a BOOL or a COLORREF), read during the call.
            unsafe {
                DwmSetWindowAttribute(
                    HWND(window as *mut c_void),
                    what,
                    (&raw const value).cast(),
                    size_of::<u32>() as u32,
                )
            }
        };
        set(DWMWA_USE_IMMERSIVE_DARK_MODE, u32::from(dark))
            .and_then(|()| set(DWMWA_CAPTION_COLOR, windows_colour(bar)))
            .and_then(|()| set(DWMWA_TEXT_COLOR, windows_colour(text)))
            .map_err(|e| DesktopError::Refused { reason: e.to_string() })
    }
}

#[cfg(not(windows))]
mod os {
    use crate::DesktopError;

    pub fn dress(_: isize, _: bool, _: u32, _: u32) -> Result<(), DesktopError> {
        Err(DesktopError::Missing {
            reason: "no Windows".to_owned(),
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn red_and_blue_change_places() {
        assert_eq!(windows_colour(0xf2_f3_f5), 0xf5_f3_f2);
        assert_eq!(windows_colour(0x01_00_02), 0x02_00_01);
        assert_eq!(windows_colour(0xe9_2d_44), 0x44_2d_e9);
    }
}
