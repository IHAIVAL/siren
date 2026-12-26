//! Whether the graphics card still draws for the app. Direct3D takes its device away from a program that runs when the card's
//! driver is updated, starts again or gives up; what is drawn from then on goes nowhere, and Direct3D only says so when asked.

use crate::DesktopError;

/// Why the device at `device` (an `ID3D12Device`, as Skiko holds it) is gone; None: it draws. Only while whoever holds it does so,
/// and on the thread that would let go of it.
#[uniffi::export]
pub fn card_lost(device: i64) -> Option<String> {
    os::lost(device).map(name)
}

/// For the app's own check: Direct3D is told that the device broke, which is how it wants a program to try this.
#[uniffi::export]
pub fn card_lose(device: i64) -> Result<(), DesktopError> {
    os::lose(device)
}

#[cfg_attr(not(windows), allow(dead_code))]
fn name(code: u32) -> String {
    let known = match code {
        0x887a_0001 => "invalid call",
        0x887a_0005 => "removed",
        0x887a_0006 => "hung",
        0x887a_0007 => "reset",
        0x887a_0020 => "error in the driver",
        0x8007_000e => "out of memory",
        _ => "unknown",
    };
    format!("{known} (0x{code:08x})")
}

#[cfg(windows)]
mod os {
    use crate::DesktopError;
    use std::ffi::c_void;
    use windows::Win32::Graphics::Direct3D12::{ID3D12Device, ID3D12Device5};
    use windows_core::Interface;

    pub fn lost(device: i64) -> Option<u32> {
        let at = device as usize as *mut c_void;
        // SAFETY: the caller holds the device during the call (see [`super::card_lost`]); none is None. Asking changes nothing.
        unsafe { ID3D12Device::from_raw_borrowed(&at)?.GetDeviceRemovedReason() }
            .err()
            .map(|e| e.code().0 as u32)
    }

    pub fn lose(device: i64) -> Result<(), DesktopError> {
        let at = device as usize as *mut c_void;
        // SAFETY: as above.
        let device = unsafe { ID3D12Device::from_raw_borrowed(&at) }.ok_or_else(|| DesktopError::Missing {
            reason: "no device".to_owned(),
        })?;
        let device: ID3D12Device5 = device
            .cast()
            .map_err(|e| DesktopError::Missing { reason: e.to_string() })?;
        // SAFETY: made for this: what is under way is given up, and every later call answers that the device is gone.
        unsafe { device.RemoveDevice() };
        Ok(())
    }
}

#[cfg(not(windows))]
mod os {
    use crate::DesktopError;

    pub fn lost(_: i64) -> Option<u32> {
        None
    }

    pub fn lose(_: i64) -> Result<(), DesktopError> {
        Err(DesktopError::Missing {
            reason: "no Windows".to_owned(),
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_lost_card_says_why_and_with_which_number() {
        assert_eq!(name(0x887a_0006), "hung (0x887a0006)");
        assert_eq!(name(0x8000_4005), "unknown (0x80004005)");
    }

    #[test]
    fn no_device_is_none_that_is_lost() {
        assert_eq!(card_lost(0), None);
        assert!(card_lose(0).is_err());
    }
}
