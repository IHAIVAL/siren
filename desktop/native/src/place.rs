//! Siren's place on this PC: its entry in the Start menu, its line in Windows' list of apps, and the name Windows knows its
//! windows by. All of it is this Windows user's own; nothing here needs an administrator.

use crate::DesktopError;

/// An entry in the Start menu.
#[derive(Clone, Debug, uniffi::Record)]
pub struct Entry {
    /// The entry's own file, ending in `.lnk`.
    pub file: String,
    pub target: String,
    pub args: String,
    /// The folder it starts in.
    pub folder: String,
    pub icon: String,
    /// The name [`name_process`] gives too: Windows puts the window and the entry together by it.
    pub id: String,
}

/// A line in Windows' settings, "Installed apps".
#[derive(Clone, Debug, uniffi::Record)]
pub struct Listed {
    pub name: String,
    pub version: String,
    pub maker: String,
    pub icon: String,
    pub folder: String,
    /// What Windows starts when the user presses "Uninstall" there.
    pub uninstall: String,
    pub kilobytes: u32,
}

/// The folder of this user's own entries in the Start menu.
#[uniffi::export]
pub fn entries_folder() -> Result<String, DesktopError> {
    os::entries_folder()
}

/// The user's own music folder, wherever they have it.
#[uniffi::export]
pub fn music_folder() -> Result<String, DesktopError> {
    os::music_folder()
}

/// Makes [`Entry::file`], in place of one that was there.
#[uniffi::export]
pub fn put_entry(entry: Entry) -> Result<(), DesktopError> {
    os::put_entry(entry)
}

/// Puts the app into Windows' list, or changes the line `key` that is there.
#[uniffi::export]
pub fn put_listed(key: String, app: Listed) -> Result<(), DesktopError> {
    os::put_listed(&key, &app)
}

/// Takes the line `key` out of Windows' list; none there is fine too.
#[uniffi::export]
pub fn drop_listed(key: String) -> Result<(), DesktopError> {
    os::drop_listed(&key)
}

/// Says to Windows whose windows this program's are. Before the first window.
#[uniffi::export]
pub fn name_process(id: String) -> Result<(), DesktopError> {
    os::name_process(&id)
}

#[cfg(windows)]
mod os {
    use super::{Entry, Listed};
    use crate::DesktopError;
    use windows::Win32::Foundation::{ERROR_FILE_NOT_FOUND, PROPERTYKEY, WIN32_ERROR};
    use windows::Win32::System::Com::StructuredStorage::PROPVARIANT;
    use windows::Win32::System::Com::{
        CLSCTX_INPROC_SERVER, COINIT_APARTMENTTHREADED, CoCreateInstance, CoInitializeEx, CoTaskMemFree,
        CoUninitialize, IPersistFile,
    };
    use windows::Win32::System::Registry::{
        HKEY, HKEY_CURRENT_USER, REG_DWORD, REG_SZ, REG_VALUE_TYPE, RegCloseKey, RegCreateKeyW, RegDeleteTreeW,
        RegSetValueExW,
    };
    use windows::Win32::UI::Shell::PropertiesSystem::IPropertyStore;
    use windows::Win32::UI::Shell::{
        FOLDERID_Music, FOLDERID_Programs, IShellLinkW, KF_FLAG_DEFAULT, SHGetKnownFolderPath, SetCurrentProcessExplicitAppUserModelID,
        ShellLink,
    };
    use windows_core::{BSTR, GUID, HSTRING, Interface};

    /// Windows' `PKEY_AppUserModel_ID`.
    const ID: PROPERTYKEY = PROPERTYKEY {
        fmtid: GUID::from_u128(0x9f4c2855_9f79_4b39_a8d0_e1d42de1d5f3),
        pid: 5,
    };

    fn refused(e: windows_core::Error) -> DesktopError {
        DesktopError::Refused { reason: e.to_string() }
    }

    fn list(key: &str) -> Result<HSTRING, DesktopError> {
        // (an empty name would mean the whole list)
        if key.is_empty() || key.contains('\\') {
            return Err(DesktopError::Refused {
                reason: format!("not a line's name: {key:?}"),
            });
        }
        Ok(HSTRING::from(format!(
            "Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\{key}"
        )))
    }

    pub fn entries_folder() -> Result<String, DesktopError> {
        known(&FOLDERID_Programs)
    }

    pub fn music_folder() -> Result<String, DesktopError> {
        known(&FOLDERID_Music)
    }

    fn known(folder: &GUID) -> Result<String, DesktopError> {
        // SAFETY: the name is COM's memory, read once and let go once.
        unsafe {
            let name = SHGetKnownFolderPath(folder, KF_FLAG_DEFAULT, None).map_err(refused)?;
            let path = name.to_string();
            CoTaskMemFree(Some(name.0.cast()));
            path.map_err(|e| DesktopError::Refused { reason: e.to_string() })
        }
    }

    pub fn put_entry(entry: Entry) -> Result<(), DesktopError> {
        std::thread::spawn(move || {
            // SAFETY: this thread is new, so nothing else set COM up on it, and `write` lets go of all of COM's before
            // CoUninitialize.
            unsafe {
                CoInitializeEx(None, COINIT_APARTMENTTHREADED).ok()?;
                let r = write(&entry);
                CoUninitialize();
                r
            }
        })
        .join()
        .unwrap_or_else(|_| Err(windows_core::Error::empty()))
        .map_err(refused)
    }

    /// SAFETY: on a thread COM is set up on.
    unsafe fn write(e: &Entry) -> windows_core::Result<()> {
        // SAFETY: plain COM calls on objects and texts that live through them.
        unsafe {
            let link: IShellLinkW = CoCreateInstance(&ShellLink, None, CLSCTX_INPROC_SERVER)?;
            link.SetPath(&HSTRING::from(&e.target))?;
            link.SetArguments(&HSTRING::from(&e.args))?;
            link.SetWorkingDirectory(&HSTRING::from(&e.folder))?;
            link.SetIconLocation(&HSTRING::from(&e.icon), 0)?;
            let more: IPropertyStore = link.cast()?;
            more.SetValue(&ID, &PROPVARIANT::from(BSTR::from(&e.id)))?;
            more.Commit()?;
            link.cast::<IPersistFile>()?.Save(&HSTRING::from(&e.file), true)
        }
    }

    pub fn put_listed(key: &str, app: &Listed) -> Result<(), DesktopError> {
        let name = list(key)?;
        let mut at = HKEY::default();
        // SAFETY: Windows writes one handle into `at`, closed once below.
        unsafe { RegCreateKeyW(HKEY_CURRENT_USER, &name, &mut at) }
            .ok()
            .map_err(refused)?;
        let text = |name: &str, text: &str| {
            let wide: Vec<u8> = text.encode_utf16().chain([0]).flat_map(u16::to_le_bytes).collect();
            set(at, name, REG_SZ, &wide)
        };
        let number = |name: &str, n: u32| set(at, name, REG_DWORD, &n.to_le_bytes());
        let r = text("DisplayName", &app.name)
            .and_then(|_| text("DisplayVersion", &app.version))
            .and_then(|_| text("Publisher", &app.maker))
            .and_then(|_| text("DisplayIcon", &app.icon))
            .and_then(|_| text("InstallLocation", &app.folder))
            .and_then(|_| text("UninstallString", &app.uninstall))
            .and_then(|_| number("EstimatedSize", app.kilobytes))
            .and_then(|_| number("NoModify", 1))
            .and_then(|_| number("NoRepair", 1));
        // SAFETY: opened above, and not used after.
        let _ = unsafe { RegCloseKey(at) };
        r.map_err(refused)
    }

    fn set(at: HKEY, name: &str, kind: REG_VALUE_TYPE, data: &[u8]) -> windows_core::Result<()> {
        // SAFETY: `at` is open; the name and the bytes live through the call.
        unsafe { RegSetValueExW(at, &HSTRING::from(name), None, kind, Some(data)) }.ok()
    }

    pub fn drop_listed(key: &str) -> Result<(), DesktopError> {
        let name = list(key)?;
        // SAFETY: the name lives through the call; it is one line of the list (`list`).
        match unsafe { RegDeleteTreeW(HKEY_CURRENT_USER, &name) } {
            ERROR_FILE_NOT_FOUND | WIN32_ERROR(0) => Ok(()),
            e => e.ok().map_err(refused),
        }
    }

    pub fn name_process(id: &str) -> Result<(), DesktopError> {
        // SAFETY: the text lives through the call.
        unsafe { SetCurrentProcessExplicitAppUserModelID(&HSTRING::from(id)) }.map_err(refused)
    }

    #[cfg(test)]
    mod tests {
        use super::super::{Entry, Listed};
        use super::*;
        use windows::Win32::System::Com::STGM_READ;
        use windows::Win32::System::Registry::{RRF_RT_REG_SZ, RegGetValueW};

        #[test]
        fn an_entry_holds_what_it_was_given() {
            let dir = std::env::temp_dir().join(format!("siren-entry-{}-한글", std::process::id()));
            std::fs::create_dir_all(&dir).expect("a folder");
            let file = dir.join("Siren.lnk");
            let there = |s: &std::path::Path| s.to_string_lossy().into_owned();
            let entry = Entry {
                file: there(&file),
                target: there(&std::env::current_exe().expect("this program")),
                args: "-Xshare:auto @app\\siren.args".into(),
                folder: there(&dir),
                icon: there(&dir.join("siren.ico")),
                id: "io.github.ihaival.siren.test".into(),
            };
            put_entry(entry.clone()).expect("written");
            put_entry(entry.clone()).expect("written over");
            let (folder, args, id) = std::thread::spawn(move || {
                // SAFETY: as in `put_entry`; the buffer is as long as it is said to be.
                unsafe {
                    CoInitializeEx(None, COINIT_APARTMENTTHREADED).ok().expect("COM");
                    let link: IShellLinkW = CoCreateInstance(&ShellLink, None, CLSCTX_INPROC_SERVER).expect("a link");
                    link.cast::<IPersistFile>()
                        .expect("a file")
                        .Load(&HSTRING::from(&entry.file), STGM_READ)
                        .expect("read");
                    let read = |b: &[u16]| String::from_utf16_lossy(b.split(|c| *c == 0).next().unwrap_or_default());
                    let (mut folder, mut args) = ([0u16; 1024], [0u16; 1024]);
                    link.GetWorkingDirectory(&mut folder).expect("its folder");
                    link.GetArguments(&mut args).expect("its arguments");
                    let id = link
                        .cast::<IPropertyStore>()
                        .expect("more")
                        .GetValue(&ID)
                        .expect("its id")
                        .to_string();
                    (read(&folder), read(&args), id)
                }
            })
            .join()
            .expect("read back");
            assert_eq!(folder, there(&dir));
            assert_eq!(args, "-Xshare:auto @app\\siren.args");
            assert_eq!(id, "io.github.ihaival.siren.test");
            let _ = std::fs::remove_dir_all(dir);
        }

        #[test]
        fn the_start_menu_has_a_folder() {
            assert!(std::path::Path::new(&entries_folder().expect("its name")).is_dir());
        }

        #[test]
        fn the_user_has_a_music_folder() {
            assert!(!music_folder().expect("its name").is_empty());
        }

        #[test]
        fn a_line_comes_into_the_list_and_goes() {
            let key = format!("Siren test {}", std::process::id());
            let app = Listed {
                name: "Siren".into(),
                version: "1.2.3".into(),
                maker: "Siren".into(),
                icon: "C:\\사이렌\\siren.ico".into(),
                folder: "C:\\사이렌".into(),
                uninstall: "\"C:\\사이렌\\Uninstall.cmd\"".into(),
                kilobytes: 5,
            };
            let read = |value: &str| {
                let (mut b, mut n) = ([0u16; 256], 512u32);
                // SAFETY: Windows writes at most `n` bytes into `b`, which has as many.
                let r = unsafe {
                    RegGetValueW(
                        HKEY_CURRENT_USER,
                        &list(&key).expect("a name"),
                        &HSTRING::from(value),
                        RRF_RT_REG_SZ,
                        None,
                        Some(b.as_mut_ptr().cast()),
                        Some(&mut n),
                    )
                };
                r.is_ok()
                    .then(|| String::from_utf16_lossy(&b[..(n as usize / 2).saturating_sub(1)]))
            };
            put_listed(&key, &app).expect("listed");
            assert_eq!(read("DisplayVersion").as_deref(), Some("1.2.3"));
            assert_eq!(read("InstallLocation").as_deref(), Some("C:\\사이렌"));
            drop_listed(&key).expect("gone");
            assert_eq!(read("DisplayVersion"), None);
            drop_listed(&key).expect("nothing to take out");
            assert!(drop_listed("").is_err(), "the whole list");
            assert!(drop_listed("a\\b").is_err(), "a line of another");
        }
    }
}

#[cfg(not(windows))]
mod os {
    use super::{Entry, Listed};
    use crate::DesktopError;

    fn missing() -> DesktopError {
        DesktopError::Missing {
            reason: "only Windows has it".into(),
        }
    }

    pub fn entries_folder() -> Result<String, DesktopError> {
        Err(missing())
    }

    pub fn music_folder() -> Result<String, DesktopError> {
        Err(missing())
    }

    pub fn put_entry(_: Entry) -> Result<(), DesktopError> {
        Err(missing())
    }

    pub fn put_listed(_: &str, _: &Listed) -> Result<(), DesktopError> {
        Err(missing())
    }

    pub fn drop_listed(_: &str) -> Result<(), DesktopError> {
        Err(missing())
    }

    pub fn name_process(_: &str) -> Result<(), DesktopError> {
        Err(missing())
    }
}
