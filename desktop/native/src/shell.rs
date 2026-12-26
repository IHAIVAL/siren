//! Small things only Windows has: its windows for folders and files, keeping a secret for this Windows user, how much memory the app takes.

use crate::DesktopError;

/// Windows' own window for choosing a folder; None: the user closed it. Returns when that is done: not on the screen's
/// thread.
#[uniffi::export]
pub fn pick_folder(title: String) -> Result<Option<String>, DesktopError> {
    os::pick_folder(&title)
}

/// Windows' own window for opening files, as [`pick_folder`]: only those whose names end in one of `ends` ("json") are
/// listed, under the word `kind`. `many`: more than one can be taken. Empty: the user closed it.
#[uniffi::export]
pub fn pick_files(title: String, kind: String, ends: Vec<String>, many: bool) -> Result<Vec<String>, DesktopError> {
    os::pick_files(title, kind, ends, many)
}

/// Windows' own window for where to save a file, as [`pick_folder`]: `name` is written in it already, and one that ends
/// otherwise than in `end` ("json") gets that. It has asked whether a file that is there may go. None: the user closed it.
#[uniffi::export]
pub fn pick_save(title: String, name: String, kind: String, end: String) -> Result<Option<String>, DesktopError> {
    os::pick_save(title, name, kind, end)
}

/// `secret` (a sign-in) so that only this Windows user on this PC can read it again (DPAPI): the PC's SecureVault.
#[uniffi::export]
pub fn seal(secret: Vec<u8>) -> Result<Vec<u8>, DesktopError> {
    os::crypt(&secret, true)
}

/// What [`seal`] made, as it was. An error: another user's, another PC's, or broken.
#[uniffi::export]
pub fn unseal(sealed: Vec<u8>) -> Result<Vec<u8>, DesktopError> {
    os::crypt(&sealed, false)
}

/// What this program takes of the PC's memory, in bytes (the browser engine's own programs are not in it).
#[derive(Clone, Copy, Debug, uniffi::Record)]
pub struct Memory {
    /// Its own, whether in the PC's memory now or moved out of it: what the task manager calls the commit size.
    pub own: u64,
    /// In the PC's memory now, with what it shares with other programs.
    pub here: u64,
}

#[uniffi::export]
pub fn memory() -> Result<Memory, DesktopError> {
    os::memory()
}

#[cfg(windows)]
mod os {
    use super::Memory;
    use crate::DesktopError;
    use windows::Win32::Foundation::{ERROR_CANCELLED, HLOCAL, LocalFree};
    use windows::Win32::Security::Cryptography::{
        CRYPT_INTEGER_BLOB, CRYPTPROTECT_UI_FORBIDDEN, CryptProtectData, CryptUnprotectData,
    };
    use windows::Win32::System::Com::{
        CLSCTX_INPROC_SERVER, COINIT_APARTMENTTHREADED, CoCreateInstance, CoInitializeEx, CoTaskMemFree, CoUninitialize,
    };
    use windows::Win32::System::ProcessStatus::{GetProcessMemoryInfo, PROCESS_MEMORY_COUNTERS};
    use windows::Win32::System::Threading::GetCurrentProcess;
    use windows::Win32::UI::Shell::Common::COMDLG_FILTERSPEC;
    use windows::Win32::UI::Shell::{
        FILEOPENDIALOGOPTIONS, FOS_ALLOWMULTISELECT, FOS_FILEMUSTEXIST, FOS_FORCEFILESYSTEM, FOS_NOCHANGEDIR,
        FOS_OVERWRITEPROMPT, FOS_PICKFOLDERS, FileOpenDialog, FileSaveDialog, IFileDialog, IFileOpenDialog,
        IFileSaveDialog, IShellItem, SIGDN_FILESYSPATH,
    };
    use windows::Win32::UI::WindowsAndMessaging::GetForegroundWindow;
    use windows_core::{HRESULT, HSTRING, PCWSTR};

    fn refused(e: windows_core::Error) -> DesktopError {
        DesktopError::Refused { reason: e.to_string() }
    }

    pub fn memory() -> Result<Memory, DesktopError> {
        let mut m = PROCESS_MEMORY_COUNTERS::default();
        // SAFETY: Windows writes as many bytes into `m` as it is told there are.
        unsafe { GetProcessMemoryInfo(GetCurrentProcess(), &mut m, size_of::<PROCESS_MEMORY_COUNTERS>() as u32) }
            .map_err(refused)?;
        Ok(Memory {
            own: m.PagefileUsage as u64,
            here: m.WorkingSetSize as u64,
        })
    }

    /// What `f` answers on a thread that is COM's in its own way, as such a window needs it; the caller's may not be.
    /// `f` returns text only, so that all COM hands out in it is let go before that ends.
    fn on_com<T: Send + 'static>(
        none: T,
        f: impl FnOnce() -> windows_core::Result<T> + Send + 'static,
    ) -> Result<T, DesktopError> {
        let asked = std::thread::spawn(move || {
            // SAFETY: this thread is new, so nothing else set COM up on it, and nothing of COM outlives `f`.
            unsafe {
                CoInitializeEx(None, COINIT_APARTMENTTHREADED).ok()?;
                let r = f();
                CoUninitialize();
                r
            }
        });
        asked.join().unwrap_or(Ok(none)).map_err(refused)
    }

    pub fn pick_folder(title: &str) -> Result<Option<String>, DesktopError> {
        let title = HSTRING::from(title);
        on_com(None, move || {
            // SAFETY: plain COM calls on an object that lives through them, on a thread COM is set up on.
            unsafe {
                let d: IFileOpenDialog = CoCreateInstance(&FileOpenDialog, None, CLSCTX_INPROC_SERVER)?;
                if !shown(&d, &title, FOS_PICKFOLDERS)? {
                    return Ok(None);
                }
                path(&d.GetResult()?)
            }
        })
    }

    pub fn pick_files(title: String, kind: String, ends: Vec<String>, many: bool) -> Result<Vec<String>, DesktopError> {
        on_com(Vec::new(), move || {
            // SAFETY: as in `pick_folder`; the list's items are asked for by numbers it says it has.
            unsafe {
                let d: IFileOpenDialog = CoCreateInstance(&FileOpenDialog, None, CLSCTX_INPROC_SERVER)?;
                only(&d, &kind, &ends)?;
                let more = if many {
                    FOS_ALLOWMULTISELECT
                } else {
                    FILEOPENDIALOGOPTIONS(0)
                };
                if !shown(&d, &HSTRING::from(title), FOS_FILEMUSTEXIST | more)? {
                    return Ok(Vec::new());
                }
                let all = d.GetResults()?;
                let mut out = Vec::new();
                for i in 0..all.GetCount()? {
                    out.extend(path(&all.GetItemAt(i)?)?);
                }
                Ok(out)
            }
        })
    }

    pub fn pick_save(title: String, name: String, kind: String, end: String) -> Result<Option<String>, DesktopError> {
        on_com(None, move || {
            // SAFETY: as in `pick_folder`; Windows copies the texts it is given.
            unsafe {
                let d: IFileSaveDialog = CoCreateInstance(&FileSaveDialog, None, CLSCTX_INPROC_SERVER)?;
                only(&d, &kind, std::slice::from_ref(&end))?;
                d.SetDefaultExtension(&HSTRING::from(end))?;
                d.SetFileName(&HSTRING::from(name))?;
                if !shown(&d, &HSTRING::from(title), FOS_OVERWRITEPROMPT)? {
                    return Ok(None);
                }
                path(&d.GetResult()?)
            }
        })
    }

    /// Only files whose names end in one of `ends` are listed.
    ///
    /// SAFETY: on a thread COM is set up on.
    unsafe fn only(d: &IFileDialog, kind: &str, ends: &[String]) -> windows_core::Result<()> {
        let kind = HSTRING::from(kind);
        let spec = HSTRING::from(ends.iter().map(|e| format!("*.{e}")).collect::<Vec<_>>().join(";"));
        // SAFETY: both texts outlive the call, and Windows copies them.
        unsafe {
            d.SetFileTypes(&[COMDLG_FILTERSPEC {
                pszName: PCWSTR(kind.as_ptr()),
                pszSpec: PCWSTR(spec.as_ptr()),
            }])
        }
    }

    /// The window over the one in front, until the user is done with it; false: closed.
    ///
    /// SAFETY: on a thread COM is set up on.
    unsafe fn shown(d: &IFileDialog, title: &HSTRING, more: FILEOPENDIALOGOPTIONS) -> windows_core::Result<bool> {
        // SAFETY: plain COM calls on an object that lives through them.
        unsafe {
            d.SetOptions(d.GetOptions()? | FOS_FORCEFILESYSTEM | FOS_NOCHANGEDIR | more)?;
            d.SetTitle(title)?;
            match d.Show(Some(GetForegroundWindow())) {
                Err(e) if e.code() == HRESULT::from_win32(ERROR_CANCELLED.0) => Ok(false),
                r => r.map(|()| true),
            }
        }
    }

    /// Where `i` lies on the disk.
    ///
    /// SAFETY: on a thread COM is set up on.
    unsafe fn path(i: &IShellItem) -> windows_core::Result<Option<String>> {
        // SAFETY: the name is COM's memory, read once and let go once.
        unsafe {
            let name = i.GetDisplayName(SIGDN_FILESYSPATH)?;
            let path = name.to_string();
            CoTaskMemFree(Some(name.0.cast()));
            Ok(path.ok())
        }
    }

    pub fn crypt(data: &[u8], seal: bool) -> Result<Vec<u8>, DesktopError> {
        let input = CRYPT_INTEGER_BLOB {
            cbData: data.len() as u32,
            pbData: data.as_ptr().cast_mut(),
        };
        let mut out = CRYPT_INTEGER_BLOB::default();
        let quiet = CRYPTPROTECT_UI_FORBIDDEN;
        // SAFETY: `input` points at `data`, which outlives the call and is only read; `out` is Windows' own memory of the length
        // it says, copied before it is let go, once.
        unsafe {
            if seal {
                CryptProtectData(&input, PCWSTR::null(), None, None, None, quiet, &mut out)
            } else {
                CryptUnprotectData(&input, None, None, None, None, quiet, &mut out)
            }
            .map_err(refused)?;
            let bytes = std::slice::from_raw_parts(out.pbData, out.cbData as usize).to_vec();
            LocalFree(Some(HLOCAL(out.pbData.cast())));
            Ok(bytes)
        }
    }

    #[cfg(test)]
    mod tests {
        use super::crypt;

        #[test]
        fn a_secret_comes_back_and_a_broken_one_does_not() {
            let sealed = crypt(b"secret", true).expect("sealed");
            assert!(!sealed.windows(6).any(|w| w == b"secret"));
            assert_eq!(crypt(&sealed, false).expect("read"), b"secret");
            assert!(crypt(&sealed[1..], false).is_err());
        }
    }
}

#[cfg(not(windows))]
mod os {
    use super::Memory;
    use crate::DesktopError;

    fn windows_only<T>() -> Result<T, DesktopError> {
        Err(DesktopError::Missing {
            reason: "Windows only".to_owned(),
        })
    }

    pub fn memory() -> Result<Memory, DesktopError> {
        windows_only()
    }

    pub fn pick_folder(_: &str) -> Result<Option<String>, DesktopError> {
        windows_only()
    }

    pub fn pick_files(_: String, _: String, _: Vec<String>, _: bool) -> Result<Vec<String>, DesktopError> {
        windows_only()
    }

    pub fn pick_save(_: String, _: String, _: String, _: String) -> Result<Option<String>, DesktopError> {
        windows_only()
    }

    pub fn crypt(_: &[u8], _: bool) -> Result<Vec<u8>, DesktopError> {
        windows_only()
    }
}
