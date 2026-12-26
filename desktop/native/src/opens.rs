//! Siren in Explorer's "Open with": what Windows is told of it, and the files it is started with. Only this Windows user's own
//! settings; it never becomes what opens a file by itself, which is the user's to choose.

use crate::DesktopError;

/// Who opens a kind of file.
#[derive(Clone, Debug, uniffi::Record)]
pub struct Opener {
    /// Letters, digits and dots: its name in the registry.
    pub id: String,
    /// The name and the picture in the list. (Windows would show Java's otherwise, the program that runs.)
    pub name: String,
    pub icon: String,
    /// What Windows starts, `"%1"` in it for the file.
    pub command: String,
    /// The name [`crate::place::name_process`] gives too.
    pub app: String,
    /// What the files end in, without the dot.
    pub kinds: Vec<String>,
}

/// Puts it into the list of each kind, or changes the one that is there.
#[uniffi::export]
pub fn put_opener(opener: Opener) -> Result<(), DesktopError> {
    for name in opener.kinds.iter().chain([&opener.id]) {
        plain(name)?;
    }
    os::put_opener(&opener)
}

/// Takes it out of the lists of `kinds` again; none there is fine too.
#[uniffi::export]
pub fn drop_opener(id: String, kinds: Vec<String>) -> Result<(), DesktopError> {
    for name in kinds.iter().chain([&id]) {
        plain(name)?;
    }
    os::drop_opener(&id, &kinds)
}

/// The words this program was started with after `word`, letter by letter: Java's own have lost those the PC's code page lacks.
#[uniffi::export]
pub fn started_with(word: String) -> Vec<String> {
    after(&word, std::env::args_os())
}

/// This program's own folder is `folder` from now on: the one it was started in is let go.
#[uniffi::export]
pub fn stand_in(folder: String) -> Result<(), DesktopError> {
    std::env::set_current_dir(folder).map_err(|e| DesktopError::Refused { reason: e.to_string() })
}

fn after(word: &str, args: impl Iterator<Item = std::ffi::OsString>) -> Vec<String> {
    args.skip_while(|a| a != word)
        .skip(1)
        .filter_map(|a| a.into_string().ok())
        .collect()
}

/// (another sign would lead to another place in the registry, an empty name to everybody's)
fn plain(name: &str) -> Result<(), DesktopError> {
    if !name.is_empty() && !name.starts_with('.') && name.chars().all(|c| c.is_ascii_alphanumeric() || c == '.') {
        return Ok(());
    }
    Err(DesktopError::Refused {
        reason: format!("not a name for it: {name:?}"),
    })
}

#[cfg(windows)]
mod os {
    use super::Opener;
    use crate::DesktopError;
    use windows::Win32::Foundation::{ERROR_FILE_NOT_FOUND, WIN32_ERROR};
    use windows::Win32::System::Registry::{
        HKEY, HKEY_CURRENT_USER, REG_NONE, REG_SZ, REG_VALUE_TYPE, RegCloseKey, RegCreateKeyW, RegDeleteKeyValueW,
        RegDeleteKeyW, RegDeleteTreeW, RegOpenKeyW, RegQueryInfoKeyW, RegSetValueExW,
    };
    use windows::Win32::UI::Shell::{SHCNE_ASSOCCHANGED, SHCNF_IDLIST, SHChangeNotify};
    use windows_core::HSTRING;

    const CLASSES: &str = "Software\\Classes";

    fn refused(e: windows_core::Error) -> DesktopError {
        DesktopError::Refused { reason: e.to_string() }
    }

    /// Fine when there was none.
    fn gone(e: WIN32_ERROR) -> windows_core::Result<()> {
        if e == ERROR_FILE_NOT_FOUND { Ok(()) } else { e.ok() }
    }

    fn list(kind: &str) -> String {
        format!("{CLASSES}\\.{kind}\\OpenWithProgids")
    }

    /// `name` "": the key's own value.
    fn set(key: &str, name: &str, kind: REG_VALUE_TYPE, data: &[u8]) -> windows_core::Result<()> {
        let mut at = HKEY::default();
        // SAFETY: Windows writes one handle into `at`, closed once below; the texts and the bytes live through the calls.
        unsafe {
            RegCreateKeyW(HKEY_CURRENT_USER, &HSTRING::from(key), &mut at).ok()?;
            let r = RegSetValueExW(at, &HSTRING::from(name), None, kind, Some(data)).ok();
            let _ = RegCloseKey(at);
            r
        }
    }

    fn told() {
        // SAFETY: nothing is handed over with it.
        unsafe { SHChangeNotify(SHCNE_ASSOCCHANGED, SHCNF_IDLIST, None, None) }
    }

    pub fn put_opener(o: &Opener) -> Result<(), DesktopError> {
        let own = format!("{CLASSES}\\{}", o.id);
        let text = |key: &str, name: &str, text: &str| {
            let wide: Vec<u8> = text.encode_utf16().chain([0]).flat_map(u16::to_le_bytes).collect();
            set(&format!("{own}{key}"), name, REG_SZ, &wide)
        };
        let all = || {
            text("\\DefaultIcon", "", &o.icon)?;
            // (the name for older lists, and the one Windows 11 reads with the picture)
            text("\\shell\\open", "FriendlyAppName", &o.name)?;
            text("\\Application", "ApplicationName", &o.name)?;
            text("\\Application", "ApplicationIcon", &format!("{},0", o.icon))?;
            text("\\Application", "AppUserModelID", &o.app)?;
            text("\\shell\\open\\command", "", &o.command)?;
            // (last: it is in a list only once it can be started)
            o.kinds.iter().try_for_each(|k| set(&list(k), &o.id, REG_NONE, &[]))
        };
        let r = all().map_err(refused);
        told();
        r
    }

    pub fn drop_opener(id: &str, kinds: &[String]) -> Result<(), DesktopError> {
        let mut r = Ok(());
        for k in kinds {
            let list = list(k);
            // SAFETY: the names live through the call.
            let one = unsafe { RegDeleteKeyValueW(HKEY_CURRENT_USER, &HSTRING::from(&list), &HSTRING::from(id)) };
            r = r.and(gone(one));
            tidy(&list);
            tidy(&format!("{CLASSES}\\.{k}"));
        }
        // SAFETY: the name lives through the call; it is one name below the classes (`plain`).
        let own = unsafe { RegDeleteTreeW(HKEY_CURRENT_USER, &HSTRING::from(format!("{CLASSES}\\{id}"))) };
        told();
        r.and(gone(own)).map_err(refused)
    }

    /// A key nothing is in goes: it was made for ours.
    fn tidy(key: &str) {
        let name = HSTRING::from(key);
        let (mut at, mut keys, mut values) = (HKEY::default(), 1, 1);
        // SAFETY: Windows writes one handle, closed once, and two numbers; the name lives through the calls.
        unsafe {
            if RegOpenKeyW(HKEY_CURRENT_USER, &name, &mut at).is_err() {
                return;
            }
            let asked = RegQueryInfoKeyW(
                at,
                None,
                None,
                None,
                Some(&mut keys),
                None,
                None,
                Some(&mut values),
                None,
                None,
                None,
                None,
            );
            let _ = RegCloseKey(at);
            if asked.is_ok() && keys == 0 && values == 0 {
                let _ = RegDeleteKeyW(HKEY_CURRENT_USER, &name);
            }
        }
    }

    #[cfg(test)]
    mod tests {
        use super::super::{Opener, drop_opener, put_opener};
        use super::*;
        use windows::Win32::UI::Shell::{
            ASSOCF_NONE, ASSOCSTR, ASSOCSTR_APPICONREFERENCE, ASSOCSTR_COMMAND, ASSOCSTR_FRIENDLYAPPNAME,
            AssocQueryStringW,
        };
        use windows_core::PWSTR;

        fn asked(id: &str, what: ASSOCSTR) -> Option<String> {
            let (mut b, mut n) = ([0u16; 1024], 1024u32);
            // SAFETY: Windows writes at most `n` letters into `b`, which has as many.
            let r = unsafe {
                AssocQueryStringW(
                    ASSOCF_NONE,
                    what,
                    &HSTRING::from(id),
                    None,
                    Some(PWSTR(b.as_mut_ptr())),
                    &mut n,
                )
            };
            r.is_ok()
                .then(|| String::from_utf16_lossy(b.split(|c| *c == 0).next().unwrap_or_default()))
        }

        fn there(key: &str) -> bool {
            let mut at = HKEY::default();
            // SAFETY: as in `tidy`.
            unsafe {
                let r = RegOpenKeyW(HKEY_CURRENT_USER, &HSTRING::from(format!("{CLASSES}\\{key}")), &mut at);
                if r.is_ok() {
                    let _ = RegCloseKey(at);
                }
                r.is_ok()
            }
        }

        /// Windows names Siren, not Java, for a command that starts Java; and nothing of it is left after.
        #[test]
        fn siren_comes_into_the_lists_under_its_own_name_and_goes() {
            let id = format!("Siren.Test{}", std::process::id());
            let kind = format!("sirentest{}", std::process::id());
            let java = std::env::current_exe().expect("this program");
            let command = format!("\"{}\" \"@C:\\사이렌 a\\open.args\" --open \"%1\"", java.display());
            put_opener(Opener {
                id: id.clone(),
                name: "Siren".into(),
                icon: "C:\\사이렌 a\\siren.ico".into(),
                command: command.clone(),
                app: "io.github.ihaival.siren.test".into(),
                kinds: vec![kind.clone()],
            })
            .expect("put");
            assert_eq!(asked(&id, ASSOCSTR_FRIENDLYAPPNAME).as_deref(), Some("Siren"));
            assert_eq!(
                asked(&id, ASSOCSTR_APPICONREFERENCE).as_deref(),
                Some("C:\\사이렌 a\\siren.ico,0")
            );
            assert_eq!(asked(&id, ASSOCSTR_COMMAND), Some(command));
            assert!(there(&format!(".{kind}\\OpenWithProgids")));
            // (another program's entry for the same kind stays, and the list with it)
            let other = format!("{CLASSES}\\.{kind}\\OpenWithProgids");
            set(&other, "Other.Music", REG_NONE, &[]).expect("another's");
            drop_opener(id.clone(), vec![kind.clone()]).expect("dropped");
            assert!(!there(&id));
            assert!(there(&format!(".{kind}\\OpenWithProgids")), "another's list");
            drop_opener("Other.Music".into(), vec![kind.clone()]).expect("dropped");
            assert!(!there(&format!(".{kind}")), "nothing is left");
            drop_opener(id, vec![kind]).expect("nothing to take out");
        }
    }
}

#[cfg(not(windows))]
mod os {
    use super::Opener;
    use crate::DesktopError;

    fn missing() -> DesktopError {
        DesktopError::Missing {
            reason: "only Windows has it".into(),
        }
    }

    pub fn put_opener(_: &Opener) -> Result<(), DesktopError> {
        Err(missing())
    }

    pub fn drop_opener(_: &str, _: &[String]) -> Result<(), DesktopError> {
        Err(missing())
    }
}

#[cfg(test)]
mod names {
    use super::*;

    #[test]
    fn only_what_comes_after_the_word_is_a_file() {
        let of = |l: &[&str]| after("--open", l.iter().map(Into::into).collect::<Vec<_>>().into_iter());
        assert_eq!(
            of(&["java", "--within", "C:\\a", "--open", "C:\\夜 🎵.mp3", "--open"]),
            ["C:\\夜 🎵.mp3", "--open"]
        );
        assert!(of(&["java", "C:\\a.mp3"]).is_empty());
        assert!(of(&["java", "--open"]).is_empty());
    }

    #[test]
    fn a_name_leads_to_no_other_place() {
        for wrong in ["", ".", "..", "a\\b", "a b", ".mp3", "*", "음악"] {
            assert!(plain(wrong).is_err(), "{wrong:?}");
            assert!(drop_opener(wrong.into(), vec![]).is_err(), "{wrong:?}");
            assert!(
                drop_opener("Siren.Test".into(), vec![wrong.into()]).is_err(),
                "{wrong:?}"
            );
        }
        assert!(plain("Siren.Music").is_ok() && plain("3gp").is_ok());
    }
}
