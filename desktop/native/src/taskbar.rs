//! Siren's icon in Windows' tray, with its menu, and the three buttons under the window's picture over the taskbar. Both
//! are asked of Windows' shell from one hidden window on a thread of its own, which is also where they are pressed.

use crate::DesktopError;
use std::sync::Arc;

#[derive(Clone, Copy, Debug, PartialEq, uniffi::Enum)]
pub enum TaskbarButton {
    Previous,
    Toggle,
    Next,
    /// The tray icon itself, or its menu: the window is wanted.
    Show,
    /// The window small and over the others, or as it was.
    Mini,
    Quit,
}

/// Called on the icon's own thread: return quickly.
#[uniffi::export(with_foreign)]
pub trait TaskbarListener: Send + Sync {
    fn pressed(&self, button: TaskbarButton);
}

/// What the buttons and the menu say.
#[derive(Clone, Debug, uniffi::Record)]
pub struct TaskbarWords {
    pub app: String,
    pub previous: String,
    pub play: String,
    pub pause: String,
    pub next: String,
    pub show: String,
    pub mini: String,
    pub quit: String,
}

/// Square pictures of `size` by `size` pixels, four bytes each: blue, green, red, how opaque. The buttons' own colour does
/// not matter: they are white over a dark taskbar and black over a light one.
#[derive(Clone, Debug, uniffi::Record)]
pub struct TaskbarPictures {
    pub size: u32,
    pub app: Vec<u8>,
    pub previous: Vec<u8>,
    pub play: Vec<u8>,
    pub pause: Vec<u8>,
    pub next: Vec<u8>,
}

#[derive(uniffi::Object)]
pub struct Taskbar(os::Bar);

#[uniffi::export]
impl Taskbar {
    /// `window`: the app's window, as Windows numbers it; it may not be shown yet. One of these at a time.
    #[uniffi::constructor]
    pub fn open(
        window: i64,
        words: TaskbarWords,
        pictures: TaskbarPictures,
        listener: Arc<dyn TaskbarListener>,
    ) -> Result<Arc<Self>, DesktopError> {
        let bytes = pictures.size as usize * pictures.size as usize * 4;
        let all = [
            &pictures.app,
            &pictures.previous,
            &pictures.play,
            &pictures.pause,
            &pictures.next,
        ];
        if bytes == 0 || all.iter().any(|p| p.len() != bytes) {
            return Err(DesktopError::Refused {
                reason: "a picture of another size".to_owned(),
            });
        }
        os::Bar::open(window, words, pictures, listener).map(|b| Arc::new(Self(b)))
    }

    /// `song`: what the menu and the icon name; None: nothing to play, and the buttons are grey.
    pub fn state(&self, song: Option<String>, playing: bool) {
        self.0.state(song, playing);
    }

    /// Whether the window is the small one: the menu's row for it has a tick then.
    pub fn mini(&self, on: bool) {
        self.0.mini(on);
    }

    /// Whether the icon is in the tray now: without it a hidden window could not be brought back.
    pub fn in_tray(&self) -> bool {
        self.0.in_tray()
    }

    /// For the report: what Windows made of both.
    pub fn report(&self) -> String {
        self.0.report()
    }

    /// For the app's own check: presses it the way Windows says that it was pressed.
    pub fn press(&self, button: TaskbarButton) {
        self.0.press(button);
    }

    /// Takes the icon away. (`close` is what UniFFI calls letting go of this object.)
    pub fn end(&self) {
        self.0.end();
    }
}

#[cfg_attr(not(windows), allow(dead_code))]
mod words {
    /// `text` as Windows takes it into a field of `N` letters, the last of them the end: cut where a letter ends.
    pub fn field<const N: usize>(text: &str) -> [u16; N] {
        let mut out = [0; N];
        let mut at = 0;
        for c in text.chars() {
            let mut two = [0; 2];
            let units = c.encode_utf16(&mut two);
            if at + units.len() >= N {
                break;
            }
            out[at..at + units.len()].copy_from_slice(units);
            at += units.len();
        }
        out
    }

    const LONGEST: usize = 60;

    /// A song's name as a row of a menu: there `&` underlines a letter and a tab starts the keys' column.
    pub fn row(song: &str) -> String {
        let mut short: String = song.chars().take(LONGEST).collect();
        if song.chars().nth(LONGEST).is_some() {
            short.pop();
            short.push('…');
        }
        short.replace('&', "&&").replace(char::is_control, " ")
    }

    #[cfg(test)]
    mod tests {
        use super::*;

        #[test]
        fn a_long_name_is_cut_between_two_letters() {
            let f: [u16; 6] = field("abcdefgh");
            assert_eq!(String::from_utf16(&f[..5]).expect("whole letters"), "abcde");
            assert_eq!(f[5], 0);
            // (four units of room left for two of these, which take two each and need one more for the end)
            let f: [u16; 5] = field("a🎵🎵");
            assert_eq!(String::from_utf16(&f[..3]).expect("whole letters"), "a🎵");
            assert_eq!(&f[3..], [0, 0]);
            let f: [u16; 8] = field("곡");
            assert_eq!(f[1..], [0; 7]);
        }

        #[test]
        fn a_songs_name_is_only_text_in_the_menu() {
            assert_eq!(row("Tom & Jerry\tCtrl+Q"), "Tom && Jerry Ctrl+Q");
            assert_eq!(row(&"가".repeat(60)), "가".repeat(60));
            assert_eq!(row(&"가".repeat(61)), format!("{}…", "가".repeat(59)));
        }
    }
}

#[cfg(windows)]
mod os {
    use super::words::{field, row};
    use super::{TaskbarButton, TaskbarListener, TaskbarPictures, TaskbarWords};
    use crate::DesktopError;
    use std::cell::{Cell, RefCell};
    use std::ffi::c_void;
    use std::sync::atomic::{AtomicBool, AtomicIsize, AtomicU32, Ordering::SeqCst};
    use std::sync::mpsc::{Sender, channel};
    use std::sync::{Arc, Mutex, MutexGuard, PoisonError};
    use std::thread::JoinHandle;
    use windows::Win32::Foundation::{HINSTANCE, HWND, LPARAM, LRESULT, WPARAM};
    use windows::Win32::System::Com::{
        CLSCTX_INPROC_SERVER, COINIT_APARTMENTTHREADED, CoCreateInstance, CoInitializeEx, CoUninitialize,
    };
    use windows::Win32::System::LibraryLoader::GetModuleHandleW;
    use windows::Win32::System::Registry::{HKEY_CURRENT_USER, RRF_RT_REG_DWORD, RegGetValueW};
    use windows::Win32::UI::Shell::{
        ITaskbarList3, NIF_ICON, NIF_MESSAGE, NIF_SHOWTIP, NIF_TIP, NIM_ADD, NIM_DELETE, NIM_MODIFY, NIM_SETVERSION,
        NIN_SELECT, NINF_KEY, NOTIFYICON_VERSION_4, NOTIFYICONDATAW, NOTIFYICONIDENTIFIER, Shell_NotifyIconGetRect,
        Shell_NotifyIconW, THB_FLAGS, THB_ICON, THB_TOOLTIP, THBF_DISABLED, THBF_ENABLED, THBN_CLICKED, THUMBBUTTON,
        TaskbarList,
    };
    use windows::Win32::UI::WindowsAndMessaging::{
        AppendMenuW, CallWindowProcW, CreateIcon, CreatePopupMenu, CreateWindowExW, DefWindowProcW, DestroyIcon,
        DestroyMenu, DestroyWindow, DispatchMessageW, EndMenu, FindWindowW, GWLP_USERDATA, GWLP_WNDPROC, GetMessageW,
        GetWindowLongPtrW, HICON, IsWindow, KillTimer, MF_CHECKED, MF_GRAYED, MF_SEPARATOR, MF_STRING, MF_UNCHECKED,
        MSG, PostMessageW, PostQuitMessage, RegisterClassW, RegisterWindowMessageW, SetForegroundWindow,
        SetMenuDefaultItem, SetTimer, SetWindowLongPtrW, TPM_BOTTOMALIGN, TPM_RETURNCMD, TPM_RIGHTBUTTON,
        TrackPopupMenuEx, WINDOW_EX_STYLE, WM_APP, WM_COMMAND, WM_CONTEXTMENU, WM_DESTROY, WM_NULL, WM_SETTINGCHANGE,
        WM_TIMER, WNDCLASSW, WNDPROC, WS_POPUP,
    };
    use windows_core::{HSTRING, PCWSTR, w};

    // What the hidden window is told, beside Windows' own messages.
    /// The tray icon was used.
    const TRAY: u32 = WM_APP + 1;
    /// One of the three buttons, by its number.
    const PRESSED: u32 = WM_APP + 2;
    /// The app's window has a place in the taskbar, a new one.
    const PLACED: u32 = WM_APP + 3;
    const CHANGED: u32 = WM_APP + 4;
    const END: u32 = WM_APP + 5;

    /// The rows of the menu and the buttons, by number.
    const PREVIOUS: u32 = 1;
    const TOGGLE: u32 = 2;
    const NEXT: u32 = 3;
    const SHOW: u32 = 4;
    const QUIT: u32 = 5;
    const MINI: u32 = 6;

    const ICON: u32 = 1;
    const TRY_AGAIN: usize = 1;
    const ASK_AGAIN: usize = 2;
    const TRY_AGAIN_MS: u32 = 2000;
    const TRIES: u32 = 15;

    // The app's window has one procedure in front of its own ([`before`]), which finds the rest here.
    static BAR: AtomicIsize = AtomicIsize::new(0);
    static OWN: AtomicIsize = AtomicIsize::new(0);
    static HAS_PLACE: AtomicU32 = AtomicU32::new(0);

    fn refused(e: windows_core::Error) -> DesktopError {
        DesktopError::Refused { reason: e.to_string() }
    }

    fn held<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
        m.lock().unwrap_or_else(PoisonError::into_inner)
    }

    #[derive(Default)]
    struct Shared {
        now: Mutex<(Option<String>, bool)>,
        mini: AtomicBool,
        in_tray: AtomicBool,
        /// How often the buttons were put under the window's picture, and what Windows said when it would not have them.
        placed: AtomicU32,
        trouble: Mutex<Option<String>>,
    }

    pub struct Bar {
        hidden: isize,
        app: isize,
        shared: Arc<Shared>,
        thread: Mutex<Option<JoinHandle<()>>>,
    }

    impl Bar {
        pub fn open(
            app: i64,
            words: TaskbarWords,
            pictures: TaskbarPictures,
            listener: Arc<dyn TaskbarListener>,
        ) -> Result<Self, DesktopError> {
            let app = app as isize;
            // SAFETY: the number is only looked up.
            if !unsafe { IsWindow(Some(HWND(app as *mut c_void))) }.as_bool() {
                return Err(DesktopError::Missing {
                    reason: "no such window".to_owned(),
                });
            }
            let shared = Arc::new(Shared::default());
            let (tell, told) = channel();
            let here = shared.clone();
            let thread = std::thread::Builder::new()
                .name("siren-taskbar".to_owned())
                .spawn(move || live(app, words, &pictures, listener, here, &tell))
                .map_err(|e| DesktopError::Refused { reason: e.to_string() })?;
            let hidden = told
                .recv()
                .unwrap_or_else(|e| Err(DesktopError::Refused { reason: e.to_string() }))?;
            Ok(Self {
                hidden,
                app,
                shared,
                thread: Mutex::new(Some(thread)),
            })
        }

        /// To the hidden window; one that is gone hears nothing.
        fn tell(&self, message: u32, l: isize) {
            if held(&self.thread).is_some() {
                post(self.hidden, message, 0, l);
            }
        }

        pub fn state(&self, song: Option<String>, playing: bool) {
            *held(&self.shared.now) = (song, playing);
            self.tell(CHANGED, 0);
        }

        /// (the menu asks when it opens)
        pub fn mini(&self, on: bool) {
            self.shared.mini.store(on, SeqCst);
        }

        pub fn in_tray(&self) -> bool {
            self.shared.in_tray.load(SeqCst)
        }

        pub fn report(&self) -> String {
            let tray = if self.in_tray() {
                "in the tray"
            } else {
                "not in the tray"
            };
            // SAFETY: Windows looks its own icon up by the window's number and ours; it writes into nothing of this app's.
            let at = unsafe {
                Shell_NotifyIconGetRect(&NOTIFYICONIDENTIFIER {
                    cbSize: size_of::<NOTIFYICONIDENTIFIER>() as u32,
                    hWnd: HWND(self.hidden as *mut c_void),
                    uID: ICON,
                    ..Default::default()
                })
            };
            let at = match at {
                Ok(r) => format!(" at {},{} {}x{}", r.left, r.top, r.right - r.left, r.bottom - r.top),
                Err(e) => format!(", no place: {}", e.message()),
            };
            let placed = self.shared.placed.load(SeqCst);
            let trouble = held(&self.shared.trouble)
                .as_ref()
                .map(|t| format!(", {t}"))
                .unwrap_or_default();
            format!("{tray}{at}, buttons placed {placed}{trouble}")
        }

        pub fn press(&self, button: TaskbarButton) {
            match button {
                TaskbarButton::Previous => self.click(PREVIOUS),
                TaskbarButton::Toggle => self.click(TOGGLE),
                TaskbarButton::Next => self.click(NEXT),
                TaskbarButton::Show => self.tell(TRAY, NIN_SELECT as isize),
                TaskbarButton::Mini | TaskbarButton::Quit => {}
            }
        }

        fn click(&self, button: u32) {
            post(self.app, WM_COMMAND, (button | THBN_CLICKED << 16) as usize, 0);
        }

        pub fn end(&self) {
            // (taken out first: the thread may be in the middle of telling the app something)
            let thread = held(&self.thread).take();
            if let Some(t) = thread {
                BAR.store(0, SeqCst);
                post(self.hidden, END, 0, 0);
                let _ = t.join();
                self.shared.in_tray.store(false, SeqCst);
            }
        }
    }

    impl Drop for Bar {
        fn drop(&mut self) {
            self.end();
        }
    }

    fn post(window: isize, message: u32, w: usize, l: isize) {
        // SAFETY: only numbers go with it, and a window that is no more is an error of no interest.
        let _ = unsafe { PostMessageW(Some(HWND(window as *mut c_void)), message, WPARAM(w), LPARAM(l)) };
    }

    // ---- the thread

    /// What the hidden window knows. All of it stays on its thread.
    struct Inner {
        hidden: HWND,
        app: HWND,
        words: TaskbarWords,
        icons: Icons,
        /// None: Windows has not handed it out ([`Self::ask`]).
        list: RefCell<Option<ITaskbarList3>>,
        asked: Cell<u32>,
        listener: Arc<dyn TaskbarListener>,
        shared: Arc<Shared>,
        /// The taskbar was started anew (Explorer had ended): the icon is to be put there again.
        began: u32,
        tries: Cell<u32>,
        placed: Cell<bool>,
    }

    fn live(
        app: isize,
        words: TaskbarWords,
        pictures: &TaskbarPictures,
        listener: Arc<dyn TaskbarListener>,
        shared: Arc<Shared>,
        tell: &Sender<Result<isize, DesktopError>>,
    ) {
        // SAFETY: this thread is new and all that COM hands out here is let go before CoUninitialize (`run` returns nothing).
        unsafe {
            if let Err(e) = CoInitializeEx(None, COINIT_APARTMENTTHREADED).ok() {
                let _ = tell.send(Err(refused(e)));
                return;
            }
            if let Err(e) = run(app, words, pictures, listener, shared, tell) {
                let _ = tell.send(Err(refused(e)));
            }
            CoUninitialize();
        }
    }

    /// SAFETY: on a thread of its own that COM is set up on.
    unsafe fn run(
        app: isize,
        words: TaskbarWords,
        pictures: &TaskbarPictures,
        listener: Arc<dyn TaskbarListener>,
        shared: Arc<Shared>,
        tell: &Sender<Result<isize, DesktopError>>,
    ) -> windows_core::Result<()> {
        // SAFETY: `inner` outlives the window that points at it (the loop ends when the window has gone), and is only read
        // through shared references, also when a menu's own loop calls the window again.
        unsafe {
            let module = HINSTANCE(GetModuleHandleW(None)?.0);
            let name = w!("SirenTaskbar");
            // (a second one after the first ended finds the class there already)
            RegisterClassW(&WNDCLASSW {
                lpfnWndProc: Some(hidden),
                hInstance: module,
                lpszClassName: name,
                ..Default::default()
            });
            // (not a message-only window: those are not told that the taskbar began anew, or that its colour changed)
            let window = CreateWindowExW(
                WINDOW_EX_STYLE(0),
                name,
                &HSTRING::from(&words.app),
                WS_POPUP,
                0,
                0,
                0,
                0,
                None,
                None,
                Some(module),
                None,
            )?;
            let inner = Box::new(Inner {
                hidden: window,
                app: HWND(app as *mut c_void),
                words,
                icons: Icons::of(pictures)?,
                list: RefCell::new(None),
                asked: Cell::new(0),
                listener,
                shared,
                began: RegisterWindowMessageW(w!("TaskbarCreated")),
                tries: Cell::new(0),
                placed: Cell::new(false),
            });
            SetWindowLongPtrW(window, GWLP_USERDATA, &raw const *inner as isize);
            BAR.store(window.0 as isize, SeqCst);
            HAS_PLACE.store(RegisterWindowMessageW(w!("TaskbarButtonCreated")), SeqCst);
            in_front_of(inner.app);
            inner.put();
            inner.place();
            let _ = tell.send(Ok(window.0 as isize));
            let mut m = MSG::default();
            while GetMessageW(&mut m, None, 0, 0).0 > 0 {
                DispatchMessageW(&m);
            }
            Ok(())
        }
    }

    /// Puts [`before`] in front of the app's window's own procedure, once. It stays there: another program's may come after it.
    ///
    /// SAFETY: `app` is a window of this process.
    unsafe fn in_front_of(app: HWND) {
        // SAFETY: the old procedure is known before the new one can be called.
        unsafe {
            let own = GetWindowLongPtrW(app, GWLP_WNDPROC);
            if own != 0 && own != before as *const () as isize {
                OWN.store(own, SeqCst);
                SetWindowLongPtrW(app, GWLP_WNDPROC, before as *const () as isize);
            }
        }
    }

    /// On the app window's own thread, before Java's: a press of one of the buttons, and word that there is a place for them.
    extern "system" fn before(window: HWND, message: u32, w: WPARAM, l: LPARAM) -> LRESULT {
        let bar = BAR.load(SeqCst);
        if bar != 0 {
            if message == WM_COMMAND && (w.0 >> 16) & 0xffff == THBN_CLICKED as usize {
                post(bar, PRESSED, w.0 & 0xffff, 0);
                return LRESULT(0);
            }
            if message == HAS_PLACE.load(SeqCst) {
                post(bar, PLACED, 0, 0);
            }
        }
        // SAFETY: OWN is the procedure this window had, set before this one was put in front of it.
        unsafe {
            let own = std::mem::transmute::<isize, WNDPROC>(OWN.load(SeqCst));
            CallWindowProcW(own, window, message, w, l)
        }
    }

    extern "system" fn hidden(window: HWND, message: u32, w: WPARAM, l: LPARAM) -> LRESULT {
        // SAFETY: the number is null or the `Inner` that `run` keeps until this window is gone; it is only read.
        unsafe {
            let inner = GetWindowLongPtrW(window, GWLP_USERDATA) as *const Inner;
            match inner.as_ref() {
                Some(i) if i.hear(message, w, l) => LRESULT(0),
                _ => DefWindowProcW(window, message, w, l),
            }
        }
    }

    impl Inner {
        /// False: Windows does with it what it always does.
        ///
        /// SAFETY: on the window's thread, from its procedure.
        unsafe fn hear(&self, message: u32, w: WPARAM, l: LPARAM) -> bool {
            // SAFETY: plain calls about this window and its icon.
            unsafe {
                match message {
                    TRAY => match l.0 as u32 & 0xffff {
                        n if n == NIN_SELECT || n == NIN_SELECT | NINF_KEY => self.pressed(SHOW),
                        WM_CONTEXTMENU => self.menu(w.0 as u16 as i16, (w.0 >> 16) as u16 as i16),
                        _ => {}
                    },
                    PRESSED => self.pressed(w.0 as u32),
                    PLACED => {
                        self.placed.set(false);
                        self.place();
                    }
                    CHANGED => {
                        self.put();
                        self.place();
                    }
                    WM_TIMER => {
                        let _ = KillTimer(Some(self.hidden), w.0);
                        if w.0 == ASK_AGAIN {
                            self.place();
                        } else {
                            self.put();
                        }
                    }
                    WM_SETTINGCHANGE => {
                        self.place();
                        return false;
                    }
                    END => {
                        let _ = EndMenu();
                        let _ = Shell_NotifyIconW(NIM_DELETE, &self.icon());
                        let _ = DestroyWindow(self.hidden);
                    }
                    WM_DESTROY => PostQuitMessage(0),
                    m if m == self.began => {
                        self.shared.in_tray.store(false, SeqCst);
                        self.tries.set(0);
                        self.put();
                        // (the list was of the taskbar that is gone)
                        self.list.replace(None);
                        self.asked.set(0);
                        self.placed.set(false);
                        self.place();
                    }
                    _ => return false,
                }
            }
            true
        }

        fn pressed(&self, number: u32) {
            self.listener.pressed(match number {
                PREVIOUS => TaskbarButton::Previous,
                TOGGLE => TaskbarButton::Toggle,
                NEXT => TaskbarButton::Next,
                SHOW => TaskbarButton::Show,
                MINI => TaskbarButton::Mini,
                QUIT => TaskbarButton::Quit,
                _ => return,
            });
        }

        fn icon(&self) -> NOTIFYICONDATAW {
            let song = held(&self.shared.now).0.clone();
            let mut d = NOTIFYICONDATAW {
                cbSize: size_of::<NOTIFYICONDATAW>() as u32,
                hWnd: self.hidden,
                uID: ICON,
                uFlags: NIF_MESSAGE | NIF_ICON | NIF_TIP | NIF_SHOWTIP,
                uCallbackMessage: TRAY,
                hIcon: self.icons.app,
                szTip: field(song.as_ref().unwrap_or(&self.words.app)),
                ..Default::default()
            };
            d.Anonymous.uVersion = NOTIFYICON_VERSION_4;
            d
        }

        /// The icon as it is now; put into the tray when it is not there.
        fn put(&self) {
            let d = self.icon();
            // SAFETY: `d` lives through the calls and names this app's own window and picture.
            unsafe {
                // (a busy taskbar may have taken it and answered too late: it is changed before it is put there again)
                let there = Shell_NotifyIconW(NIM_MODIFY, &d).as_bool() || {
                    let new = Shell_NotifyIconW(NIM_ADD, &d).as_bool();
                    if new {
                        let _ = Shell_NotifyIconW(NIM_SETVERSION, &d);
                    }
                    new
                };
                self.shared.in_tray.store(there, SeqCst);
                if there {
                    self.tries.set(0);
                } else if self.tries.get() < TRIES {
                    self.tries.set(self.tries.get() + 1);
                    SetTimer(Some(self.hidden), TRY_AGAIN, TRY_AGAIN_MS, None);
                }
            }
        }

        /// Windows' list of what is in its taskbar. Now and then it says "not implemented" to `HrInit` (on a user's PC 12-26 at
        /// Siren's start, though the tray took the icon at the same time; Wine's own tests saw it on Windows 10),
        /// and without the list there are no buttons. So it is asked for again whenever there is something to tell them, and by
        /// itself for a while.
        fn ask(&self) -> Option<ITaskbarList3> {
            if let Some(list) = &*self.list.borrow() {
                return Some(list.clone());
            }
            // SAFETY: COM is set up on this thread, where the list is made, used and let go.
            let list: windows_core::Result<ITaskbarList3> = unsafe {
                CoCreateInstance(&TaskbarList, None, CLSCTX_INPROC_SERVER)
                    .and_then(|l: ITaskbarList3| l.HrInit().map(|()| l))
            };
            match list {
                Ok(l) => {
                    self.list.replace(Some(l.clone()));
                    Some(l)
                }
                Err(e) => {
                    // SAFETY: the name is only looked up.
                    let there = match unsafe { FindWindowW(w!("Shell_TrayWnd"), None) } {
                        Ok(_) => "",
                        Err(_) => ", no taskbar",
                    };
                    let asked = self.asked.get() + 1;
                    self.asked.set(asked);
                    *held(&self.shared.trouble) =
                        Some(format!("no list of the taskbar's, asked {asked} times: {e}{there}"));
                    if asked < TRIES {
                        // SAFETY: a timer of this thread's own window.
                        unsafe { SetTimer(Some(self.hidden), ASK_AGAIN, TRY_AGAIN_MS, None) };
                    }
                    None
                }
            }
        }

        /// The three buttons as they are now; put under the window's picture when they are not there. A window that is not
        /// shown has none, and says so when it has one ([`PLACED`]).
        fn place(&self) {
            let Some(list) = self.ask() else { return };
            let (song, playing) = held(&self.shared.now).clone();
            let icons = if light() { &self.icons.black } else { &self.icons.white };
            let button = |id: u32, icon: HICON, tip: &str| THUMBBUTTON {
                dwMask: THB_ICON | THB_TOOLTIP | THB_FLAGS,
                iId: id,
                hIcon: icon,
                szTip: field(tip),
                dwFlags: if song.is_some() { THBF_ENABLED } else { THBF_DISABLED },
                ..Default::default()
            };
            let w = &self.words;
            let all = [
                button(PREVIOUS, icons[0], &w.previous),
                if playing {
                    button(TOGGLE, icons[2], &w.pause)
                } else {
                    button(TOGGLE, icons[1], &w.play)
                },
                button(NEXT, icons[3], &w.next),
            ];
            // SAFETY: the list was made on this thread, and `all` lives through the calls.
            unsafe {
                if self.placed.get() {
                    let _ = list.ThumbBarUpdateButtons(self.app, &all);
                    return;
                }
                // (a place that has them already takes no new ones, only what they are now)
                match list.ThumbBarAddButtons(self.app, &all) {
                    Ok(()) => {
                        self.shared.placed.fetch_add(1, SeqCst);
                    }
                    Err(e) => {
                        if list.ThumbBarUpdateButtons(self.app, &all).is_err() {
                            *held(&self.shared.trouble) = Some(format!("buttons: {}", e.message()));
                            return;
                        }
                    }
                }
                self.placed.set(true);
                *held(&self.shared.trouble) = None;
            }
        }

        /// The tray icon's menu at `x`, `y` of the screen.
        ///
        /// SAFETY: on the window's thread.
        unsafe fn menu(&self, x: i16, y: i16) {
            let (song, playing) = held(&self.shared.now).clone();
            let w = &self.words;
            // SAFETY: the menu is made, shown and let go here. Its loop calls this window again, which reads `self` only.
            unsafe {
                let Ok(menu) = CreatePopupMenu() else { return };
                let row_of = |id: u32, text: &str| {
                    let _ = AppendMenuW(menu, MF_STRING, id as usize, &HSTRING::from(text));
                };
                if let Some(s) = &song {
                    let _ = AppendMenuW(menu, MF_STRING | MF_GRAYED, 0, &HSTRING::from(row(s)));
                    let _ = AppendMenuW(menu, MF_SEPARATOR, 0, PCWSTR::null());
                    row_of(PREVIOUS, &w.previous);
                    row_of(TOGGLE, if playing { &w.pause } else { &w.play });
                    row_of(NEXT, &w.next);
                    let _ = AppendMenuW(menu, MF_SEPARATOR, 0, PCWSTR::null());
                }
                row_of(SHOW, &w.show);
                let tick = if self.shared.mini.load(SeqCst) {
                    MF_CHECKED
                } else {
                    MF_UNCHECKED
                };
                let _ = AppendMenuW(menu, MF_STRING | tick, MINI as usize, &HSTRING::from(&w.mini));
                row_of(QUIT, &w.quit);
                let _ = SetMenuDefaultItem(menu, SHOW, 0);
                // (or the menu would stay when the user turns to something else)
                let _ = SetForegroundWindow(self.hidden);
                let flags = (TPM_RETURNCMD | TPM_RIGHTBUTTON | TPM_BOTTOMALIGN).0;
                let picked = TrackPopupMenuEx(menu, flags, x.into(), y.into(), self.hidden, None).0;
                post(self.hidden.0 as isize, WM_NULL, 0, 0);
                let _ = DestroyMenu(menu);
                self.pressed(picked as u32);
            }
        }
    }

    /// Whether the taskbar is light (Windows 11's and 10's own setting; without it a taskbar is dark).
    fn light() -> bool {
        let mut on = 0u32;
        let mut size = size_of::<u32>() as u32;
        // SAFETY: Windows writes the four bytes it is told of into `on`.
        let read = unsafe {
            RegGetValueW(
                HKEY_CURRENT_USER,
                w!("Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize"),
                w!("SystemUsesLightTheme"),
                RRF_RT_REG_DWORD,
                None,
                Some((&raw mut on).cast()),
                Some(&mut size),
            )
        };
        read.is_ok() && on == 1
    }

    /// The pictures as Windows holds them, let go together.
    struct Icons {
        app: HICON,
        /// Previous, play, pause, next.
        white: [HICON; 4],
        black: [HICON; 4],
    }

    impl Icons {
        fn of(p: &TaskbarPictures) -> windows_core::Result<Self> {
            let made = |pixels: &[u8]| {
                let side = p.size as i32;
                // (the older mask of one bit a pixel, in rows of two whole bytes: nothing of it is cut away)
                let mask = vec![0u8; p.size.div_ceil(16) as usize * 2 * p.size as usize];
                // SAFETY: both hold what a picture of this size takes (checked in `Taskbar::open`) and are copied.
                unsafe { CreateIcon(None, side, side, 1, 32, mask.as_ptr(), pixels.as_ptr()) }
            };
            let four = |c: u8| -> windows_core::Result<[HICON; 4]> {
                let one = |p: &[u8]| {
                    made(
                        &p.as_chunks::<4>()
                            .0
                            .iter()
                            .flat_map(|b| [c, c, c, b[3]])
                            .collect::<Vec<u8>>(),
                    )
                };
                Ok([one(&p.previous)?, one(&p.play)?, one(&p.pause)?, one(&p.next)?])
            };
            Ok(Self {
                app: made(&p.app)?,
                white: four(255)?,
                black: four(0)?,
            })
        }
    }

    impl Drop for Icons {
        fn drop(&mut self) {
            for i in [&[self.app][..], &self.white, &self.black].concat() {
                // SAFETY: made in `of`, let go once, when no window shows it any more.
                let _ = unsafe { DestroyIcon(i) };
            }
        }
    }
}

#[cfg(not(windows))]
mod os {
    use super::{TaskbarButton, TaskbarListener, TaskbarPictures, TaskbarWords};
    use crate::DesktopError;
    use std::sync::Arc;

    pub struct Bar;

    impl Bar {
        pub fn open(
            _: i64,
            _: TaskbarWords,
            _: TaskbarPictures,
            _: Arc<dyn TaskbarListener>,
        ) -> Result<Self, DesktopError> {
            Err(DesktopError::Missing {
                reason: "Windows only".to_owned(),
            })
        }

        pub fn state(&self, _: Option<String>, _: bool) {}

        pub fn mini(&self, _: bool) {}

        pub fn in_tray(&self) -> bool {
            false
        }

        pub fn report(&self) -> String {
            String::new()
        }

        pub fn press(&self, _: TaskbarButton) {}

        pub fn end(&self) {}
    }
}
