//! The accent colour the user gave Windows (Settings > Personalization > Colors), for Siren's own to be the same.

/// As 0xRRGGBB. None: not Windows, or Windows does not say.
#[uniffi::export]
pub fn windows_colour() -> Option<u32> {
    os::colour()
}

/// Windows keeps it as 0xAABBGGRR.
#[cfg(any(windows, test))]
fn of_abgr(c: u32) -> u32 {
    ((c & 0xFF) << 16) | (c & 0xFF00) | ((c >> 16) & 0xFF)
}

#[cfg(windows)]
mod os {
    use windows::Win32::Graphics::Dwm::DwmGetColorizationColor;
    use windows::Win32::System::Registry::{HKEY_CURRENT_USER, RRF_RT_REG_DWORD, RegGetValueW};
    use windows::core::{BOOL, w};

    pub fn colour() -> Option<u32> {
        kept().map(super::of_abgr).or_else(painted)
    }

    fn kept() -> Option<u32> {
        let mut colour = 0u32;
        let mut size = size_of::<u32>() as u32;
        // SAFETY: Windows writes the four bytes it is told of into `colour`.
        let read = unsafe {
            RegGetValueW(
                HKEY_CURRENT_USER,
                w!("Software\\Microsoft\\Windows\\DWM"),
                w!("AccentColor"),
                RRF_RT_REG_DWORD,
                None,
                Some((&raw mut colour).cast()),
                Some(&mut size),
            )
        };
        read.is_ok().then_some(colour)
    }

    /// What Windows paints the windows' edges with: the accent, a little mixed. (Already as 0xAARRGGBB.)
    fn painted() -> Option<u32> {
        let mut colour = 0u32;
        let mut opaque = BOOL::default();
        // SAFETY: both are written to only within the call.
        unsafe { DwmGetColorizationColor(&mut colour, &mut opaque) }.ok()?;
        Some(colour & 0xFF_FFFF)
    }
}

#[cfg(not(windows))]
mod os {
    pub fn colour() -> Option<u32> {
        None
    }
}

#[cfg(test)]
mod tests {
    #[test]
    fn windows_own_order_is_turned_around() {
        // (Windows 11's own blue, #0078D4)
        assert_eq!(super::of_abgr(0xFFD4_7800), 0x0078D4);
        assert_eq!(super::of_abgr(0x0000_00FF), 0xFF0000);
    }
}
