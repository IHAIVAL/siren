//! A try: does Spotify's own PC app let a screen reader see its "Lossless" label? Only what the app shows on the screen is
//! asked for, through Windows' interface for screen readers (UI Automation). Nothing in Spotify is changed, pressed or
//! read otherwise, and no text but the label's leaves this file.

use crate::DesktopError;

/// The label as Spotify writes it, by language.
#[cfg_attr(not(any(windows, test)), allow(dead_code))]
const WORDS: [&str; 3] = ["Lossless", "무손실", "ロスレス"];

#[derive(uniffi::Record)]
pub struct SpotifyLabel {
    /// Spotify's window is there; without it the rest is empty.
    pub window: bool,
    pub minimized: bool,
    /// How many things of the window a screen reader sees: a handful means that Spotify tells it nothing.
    pub elements: u32,
    /// Until the label was there, or until giving up.
    pub waited_ms: u32,
    pub found: Vec<LabelPlace>,
}

/// Something in the window with the label's word in it.
#[derive(uniffi::Record)]
pub struct LabelPlace {
    pub word: String,
    /// The word alone. Not: a song or playlist may be called so, or the label says more; `letters` long.
    pub exact: bool,
    pub letters: u32,
    /// What it is: UI Automation's number (50020 text, 50000 button, 50005 link).
    pub kind: i32,
    /// Its middle in the window, from 0 at the left and top to 1. The playing bar is at the foot.
    pub across: f32,
    pub down: f32,
}

/// Looks for the label for up to `for_ms` (Spotify starts telling only once it is asked). Not on the screen's thread.
#[uniffi::export]
pub fn spotify_label(for_ms: u32) -> Result<SpotifyLabel, DesktopError> {
    os::look(for_ms)
}

/// The word in `name`, and whether it is all of it.
#[cfg(any(windows, test))]
fn word(name: &str) -> Option<(&'static str, bool)> {
    let name = name.trim().to_lowercase();
    WORDS
        .into_iter()
        .find(|w| name.contains(&w.to_lowercase()))
        .map(|w| (w, name == w.to_lowercase()))
}

#[cfg(windows)]
mod os {
    use super::{LabelPlace, SpotifyLabel, WORDS, word};
    use crate::DesktopError;
    use std::time::{Duration, Instant};
    use windows::Win32::Foundation::{CloseHandle, HWND, RECT};
    use windows::Win32::System::Com::{
        CLSCTX_INPROC_SERVER, COINIT_MULTITHREADED, CoCreateInstance, CoInitializeEx, CoUninitialize,
    };
    use windows::Win32::System::Threading::{
        OpenProcess, PROCESS_NAME_WIN32, PROCESS_QUERY_LIMITED_INFORMATION, QueryFullProcessImageNameW,
    };
    use windows::Win32::System::Variant::VARIANT;
    use windows::Win32::UI::Accessibility::{
        CUIAutomation, IUIAutomation, IUIAutomationCondition, IUIAutomationElement, PropertyConditionFlags,
        PropertyConditionFlags_IgnoreCase, PropertyConditionFlags_MatchSubstring, TreeScope_Descendants,
        UIA_NamePropertyId,
    };
    use windows::Win32::UI::WindowsAndMessaging::{
        FindWindowExW, GetWindowRect, GetWindowTextLengthW, GetWindowThreadProcessId, IsIconic, IsWindowVisible,
    };
    use windows_core::{BSTR, PWSTR, w};

    pub fn look(for_ms: u32) -> Result<SpotifyLabel, DesktopError> {
        std::thread::spawn(move || {
            // SAFETY: this thread is new, so nothing else set COM up on it, and all that COM hands out in `find` is let go
            // before CoUninitialize (`find` returns plain values only).
            unsafe {
                CoInitializeEx(None, COINIT_MULTITHREADED).ok()?;
                let r = find(Duration::from_millis(for_ms.into()));
                CoUninitialize();
                r
            }
        })
        .join()
        .unwrap_or_else(|_| Err(windows_core::Error::empty()))
        .map_err(|e: windows_core::Error| DesktopError::Refused { reason: e.to_string() })
    }

    /// Spotify's main window: Chromium's kind, on the screen, with a title, of a program called Spotify.exe.
    fn window() -> Option<HWND> {
        let mut last = None;
        // SAFETY: plain questions about windows; one that closed meanwhile is answered with an error or with nothing.
        unsafe {
            while let Ok(w) = FindWindowExW(None, last, w!("Chrome_WidgetWin_1"), None) {
                if IsWindowVisible(w).as_bool() && GetWindowTextLengthW(w) > 0 && is_spotify(w) {
                    return Some(w);
                }
                last = Some(w);
            }
        }
        None
    }

    fn is_spotify(w: HWND) -> bool {
        let mut id = 0;
        let mut name = [0u16; 1024];
        let mut n = name.len() as u32;
        // SAFETY: the program is opened to ask for its file's name only, and closed once; `name` has room for `n` and
        // outlives the call.
        let ok = unsafe {
            GetWindowThreadProcessId(w, Some(&mut id));
            let Ok(p) = OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, false, id) else {
                return false;
            };
            let r = QueryFullProcessImageNameW(p, PROCESS_NAME_WIN32, PWSTR(name.as_mut_ptr()), &mut n);
            let _ = CloseHandle(p);
            r.is_ok()
        };
        ok && String::from_utf16_lossy(&name[..n as usize])
            .to_lowercase()
            .ends_with("\\spotify.exe")
    }

    /// SAFETY: on a thread COM is set up on.
    unsafe fn find(time: Duration) -> windows_core::Result<SpotifyLabel> {
        let mut told = SpotifyLabel {
            window: false,
            minimized: false,
            elements: 0,
            waited_ms: 0,
            found: Vec::new(),
        };
        let Some(w) = window() else { return Ok(told) };
        told.window = true;
        // SAFETY: plain COM calls on objects that live through them.
        unsafe {
            told.minimized = IsIconic(w).as_bool();
            let mut frame = RECT::default();
            GetWindowRect(w, &mut frame)?;
            let uia: IUIAutomation = CoCreateInstance(&CUIAutomation, None, CLSCTX_INPROC_SERVER)?;
            let all = uia.CreateTrueCondition()?;
            let mut named: Option<IUIAutomationCondition> = None;
            for word in WORDS {
                let flags = PropertyConditionFlags(
                    PropertyConditionFlags_IgnoreCase.0 | PropertyConditionFlags_MatchSubstring.0,
                );
                let one = uia.CreatePropertyConditionEx(UIA_NamePropertyId, &VARIANT::from(BSTR::from(word)), flags)?;
                named = Some(match named {
                    Some(n) => uia.CreateOrCondition(&n, &one)?,
                    None => one,
                });
            }
            let named = named.expect("there are words");
            let from = Instant::now();
            loop {
                let root = uia.ElementFromHandle(w)?;
                // (a window that changes meanwhile may refuse one look; the next one is taken)
                if let Ok(l) = root.FindAll(TreeScope_Descendants, &named) {
                    told.found = (0..l.Length()?)
                        .filter_map(|i| place(&l.GetElement(i).ok()?, &frame))
                        .collect();
                }
                if let Ok(l) = root.FindAll(TreeScope_Descendants, &all) {
                    told.elements = l.Length()? as u32;
                }
                told.waited_ms = from.elapsed().as_millis() as u32;
                if !told.found.is_empty() || from.elapsed() >= time {
                    return Ok(told);
                }
                std::thread::sleep(Duration::from_millis(500));
            }
        }
    }

    /// SAFETY: on a thread COM is set up on.
    unsafe fn place(e: &IUIAutomationElement, frame: &RECT) -> Option<LabelPlace> {
        // SAFETY: plain COM calls on an object that lives through them.
        let (name, kind, r) = unsafe {
            (
                e.CurrentName().ok()?.to_string(),
                e.CurrentControlType().ok()?,
                e.CurrentBoundingRectangle().ok()?,
            )
        };
        let (word, exact) = word(&name)?;
        let part = |a: i32, b: i32, from: i32, to: i32| ((a + b) / 2 - from) as f32 / (to - from).max(1) as f32;
        Some(LabelPlace {
            word: word.to_owned(),
            exact,
            letters: name.trim().chars().count() as u32,
            kind: kind.0,
            across: part(r.left, r.right, frame.left, frame.right),
            down: part(r.top, r.bottom, frame.top, frame.bottom),
        })
    }
}

#[cfg(not(windows))]
mod os {
    use super::SpotifyLabel;
    use crate::DesktopError;

    pub fn look(_: u32) -> Result<SpotifyLabel, DesktopError> {
        Err(DesktopError::Missing {
            reason: "Windows only".to_owned(),
        })
    }
}

#[cfg(test)]
mod tests {
    use super::word;

    #[test]
    fn the_label_is_known_in_each_language_and_told_from_a_longer_text() {
        assert_eq!(word(" LOSSLESS "), Some(("Lossless", true)));
        assert_eq!(word("무손실"), Some(("무손실", true)));
        assert_eq!(word("무손실 음원 모음"), Some(("무손실", false)));
        assert_eq!(word("Very high"), None);
    }
}
