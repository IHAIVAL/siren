//! For Spotify's Soloist, which plays Spotify for Siren as a program of its own (docs/SOLOIST_PLAN.md): it never outlives
//! Siren, who signed it, and its own volume in Windows' mixer.

use crate::DesktopError;
use std::sync::mpsc::{Receiver, RecvTimeoutError, Sender, channel};
use std::sync::{Arc, Mutex, PoisonError};
use std::time::{Duration, Instant};

/// Holds a started program: Windows ends it, and what it started, when this goes, also when Siren is ended by force.
#[derive(uniffi::Object)]
pub struct Leash(#[allow(dead_code)] os::Job);

#[uniffi::export]
impl Leash {
    #[uniffi::constructor]
    pub fn hold(pid: u32) -> Result<Arc<Self>, DesktopError> {
        os::Job::hold(pid).map(|j| Arc::new(Self(j)))
    }
}

#[derive(Debug, PartialEq, uniffi::Record)]
pub struct Signature {
    /// Windows' answer (WinVerifyTrust): 0 is a good signature, 0x800B0100 none at all.
    pub code: u32,
    /// The name on the certificate, where there is one.
    pub signer: Option<String>,
}

/// Who signed the file at `path` (Authenticode), as Windows sees it. Shows nothing; may ask Microsoft for a certificate.
#[uniffi::export]
pub fn signature_of(path: String) -> Result<Signature, DesktopError> {
    os::signature_of(&path)
}

/// How often a program that plays is looked at for a sound it has begun since, and how old at most the list of its sounds
/// is while its volume moves.
const WATCH: Duration = Duration::from_millis(400);
const FRESH: Duration = Duration::from_millis(100);
/// The same for its very first sound, which comes in a moment: Windows gives it the loudness it remembers for that output,
/// on a new one all there is. After so long without one it is waited for no more.
const FIRST: Duration = Duration::from_millis(15);
const COMES: Duration = Duration::from_secs(10);

/// A program's own volume in Windows' mixer (what the volume mixer shows); its sound is not touched otherwise. A thread of
/// its own talks to Windows: no call here waits for it.
#[derive(uniffi::Object)]
pub struct ProgramVolume {
    ask: Mutex<Sender<Ask>>,
}

enum Ask {
    Level(f32),
    Watch(bool),
}

#[uniffi::export]
impl ProgramVolume {
    /// Of the programs `pids`, until this goes.
    #[uniffi::constructor]
    pub fn of(pids: Vec<u32>) -> Arc<Self> {
        let (ask, asked) = channel();
        std::thread::spawn(move || os::with_mixer(pids, |m| keep(&asked, m)));
        Arc::new(Self { ask: Mutex::new(ask) })
    }

    /// From now on `level` (0 to 1), whatever it was; of several at once the last.
    pub fn set(&self, level: f32) {
        self.send(Ask::Level(level.clamp(0.0, 1.0)));
    }

    /// While the program plays: a sound it begins (a new song's, another output's) is as loud as the last `set` from its
    /// start on. What the user moves in Windows' mixer meanwhile stays.
    pub fn watch(&self, on: bool) {
        self.send(Ask::Watch(on));
    }
}

impl ProgramVolume {
    fn send(&self, a: Ask) {
        // (nobody there: the thread could not talk to Windows, and there is nothing to turn)
        let _ = self.ask.lock().unwrap_or_else(PoisonError::into_inner).send(a);
    }
}

/// The sounds of one program in Windows' mixer.
trait Mixer {
    type Sound;
    /// All there are now, each with the name Windows has for it alone.
    fn sounds(&mut self) -> Vec<(String, Self::Sound)>;
    fn turn(sound: &Self::Sound, level: f32);
}

/// Between two looks for a sound begun since, of a program that has played for `played`. `none`: it has had no sound yet.
fn pause(none: bool, played: Duration) -> Duration {
    if none && played < COMES { FIRST } else { WATCH }
}

/// Does what is asked until nobody asks any more.
fn keep<M: Mixer>(asked: &Receiver<Ask>, mut mixer: M) {
    let mut sounds: Vec<(String, M::Sound)> = Vec::new();
    let mut looked: Option<Instant> = None;
    let mut level = 1.0;
    // (since when, while it plays)
    let mut watch: Option<Instant> = None;
    loop {
        let first = if let Some(since) = watch {
            asked.recv_timeout(pause(sounds.is_empty(), since.elapsed()))
        } else {
            asked.recv().map_err(|_| RecvTimeoutError::Disconnected)
        };
        let mut moved = false;
        match first {
            Err(RecvTimeoutError::Disconnected) => return,
            Err(RecvTimeoutError::Timeout) => {}
            Ok(a) => {
                for a in std::iter::once(a).chain(asked.try_iter()) {
                    match a {
                        Ask::Level(l) => (level, moved) = (l, true),
                        Ask::Watch(on) => watch = on.then(|| watch.unwrap_or_else(Instant::now)),
                    }
                }
            }
        }
        let fresh = looked.is_some_and(|t| t.elapsed() < FRESH) && !(sounds.is_empty() && watch.is_some());
        if !fresh {
            let now = mixer.sounds();
            for (_, s) in now
                .iter()
                .filter(|(n, _)| !moved && !sounds.iter().any(|(k, _)| k == n))
            {
                M::turn(s, level);
            }
            (sounds, looked) = (now, Some(Instant::now()));
        }
        if moved {
            for (_, s) in &sounds {
                M::turn(s, level);
            }
        }
    }
}

#[cfg(windows)]
mod os {
    use super::{Mixer, Signature};
    use crate::DesktopError;
    use std::ffi::c_void;
    use std::mem::{size_of, zeroed};
    use windows::Win32::Foundation::{CloseHandle, HANDLE, HWND};
    use windows::Win32::Media::Audio::{
        DEVICE_STATE_ACTIVE, IAudioSessionControl2, IAudioSessionManager2, IMMDeviceEnumerator, ISimpleAudioVolume,
        MMDeviceEnumerator, eRender,
    };
    use windows::Win32::Security::Cryptography::{CERT_NAME_SIMPLE_DISPLAY_TYPE, CertGetNameStringW};
    use windows::Win32::Security::WinTrust::{
        WINTRUST_ACTION_GENERIC_VERIFY_V2, WINTRUST_DATA, WINTRUST_DATA_0, WINTRUST_FILE_INFO, WTD_CHOICE_FILE,
        WTD_REVOKE_NONE, WTD_STATEACTION_CLOSE, WTD_STATEACTION_VERIFY, WTD_UI_NONE, WTHelperGetProvCertFromChain,
        WTHelperGetProvSignerFromChain, WTHelperProvDataFromStateData, WinVerifyTrust,
    };
    use windows::Win32::System::Com::{
        CLSCTX_ALL, CLSCTX_INPROC_SERVER, COINIT_MULTITHREADED, CoCreateInstance, CoInitializeEx, CoTaskMemFree,
        CoUninitialize,
    };
    use windows::Win32::System::JobObjects::{
        AssignProcessToJobObject, CreateJobObjectW, JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE,
        JOBOBJECT_EXTENDED_LIMIT_INFORMATION, JobObjectExtendedLimitInformation, SetInformationJobObject,
    };
    use windows::Win32::System::Threading::{OpenProcess, PROCESS_SET_QUOTA, PROCESS_TERMINATE};
    use windows_core::{HSTRING, Interface, PCWSTR};

    fn refused(e: windows_core::Error) -> DesktopError {
        DesktopError::Refused { reason: e.to_string() }
    }

    pub struct Job(HANDLE);

    // SAFETY: a job's handle belongs to the process, not to a thread; it is only closed, once.
    unsafe impl Send for Job {}
    // SAFETY: as above; nothing is changed through a shared one.
    unsafe impl Sync for Job {}

    impl Drop for Job {
        fn drop(&mut self) {
            // SAFETY: the handle is this one's own and not used after.
            let _ = unsafe { CloseHandle(self.0) };
        }
    }

    impl Job {
        pub fn hold(pid: u32) -> Result<Self, DesktopError> {
            Self::made(pid).map_err(refused)
        }

        fn made(pid: u32) -> windows_core::Result<Self> {
            let mut limits = JOBOBJECT_EXTENDED_LIMIT_INFORMATION::default();
            limits.BasicLimitInformation.LimitFlags = JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE;
            // SAFETY: `limits` lives through the call and its own size is given; the process's handle is closed once here,
            // the job's by `Job` (made before anything can fail).
            unsafe {
                let job = Self(CreateJobObjectW(None, PCWSTR::null())?);
                SetInformationJobObject(
                    job.0,
                    JobObjectExtendedLimitInformation,
                    (&raw const limits).cast::<c_void>(),
                    size_of::<JOBOBJECT_EXTENDED_LIMIT_INFORMATION>() as u32,
                )?;
                let program = OpenProcess(PROCESS_SET_QUOTA | PROCESS_TERMINATE, false, pid)?;
                let held = AssignProcessToJobObject(job.0, program);
                let _ = CloseHandle(program);
                held.map(|()| job)
            }
        }
    }

    pub fn signature_of(path: &str) -> Result<Signature, DesktopError> {
        let path = HSTRING::from(path);
        let mut file = WINTRUST_FILE_INFO {
            cbStruct: size_of::<WINTRUST_FILE_INFO>() as u32,
            pcwszFilePath: PCWSTR(path.as_ptr()),
            ..Default::default()
        };
        let mut action = WINTRUST_ACTION_GENERIC_VERIFY_V2;
        // SAFETY: `path`, `file` and `data` outlive both calls; what Windows keeps between them (the state) is only read
        // before it is let go by the second call, and every pointer in it is looked at before it is followed.
        unsafe {
            let mut data: WINTRUST_DATA = zeroed();
            data.cbStruct = size_of::<WINTRUST_DATA>() as u32;
            data.dwUIChoice = WTD_UI_NONE;
            data.fdwRevocationChecks = WTD_REVOKE_NONE;
            data.dwUnionChoice = WTD_CHOICE_FILE;
            data.Anonymous = WINTRUST_DATA_0 { pFile: &raw mut file };
            data.dwStateAction = WTD_STATEACTION_VERIFY;
            let code = WinVerifyTrust(HWND::default(), &raw mut action, (&raw mut data).cast()) as u32;
            let signer = signer(data.hWVTStateData);
            data.dwStateAction = WTD_STATEACTION_CLOSE;
            WinVerifyTrust(HWND::default(), &raw mut action, (&raw mut data).cast());
            Ok(Signature { code, signer })
        }
    }

    /// SAFETY: `state` is what WinVerifyTrust left and has not let go yet.
    unsafe fn signer(state: HANDLE) -> Option<String> {
        if state.is_invalid() {
            return None;
        }
        // SAFETY: each of these is null or lives as long as `state`.
        unsafe {
            let all = WTHelperProvDataFromStateData(state);
            if all.is_null() {
                return None;
            }
            let one = WTHelperGetProvSignerFromChain(all, 0, false, 0);
            if one.is_null() {
                return None;
            }
            let cert = WTHelperGetProvCertFromChain(one, 0);
            if cert.is_null() || (*cert).pCert.is_null() {
                return None;
            }
            let mut name = [0u16; 256];
            let n = CertGetNameStringW((*cert).pCert, CERT_NAME_SIMPLE_DISPLAY_TYPE, 0, None, Some(&mut name));
            // (counted with the zero at its end; 1: no name)
            (n > 1).then(|| String::from_utf16_lossy(&name[..n as usize - 1]))
        }
    }

    /// The sounds of the programs `pids`, on every output there is.
    pub struct Sounds {
        all: IMMDeviceEnumerator,
        pids: Vec<u32>,
    }

    impl Mixer for Sounds {
        type Sound = ISimpleAudioVolume;

        fn sounds(&mut self) -> Vec<(String, ISimpleAudioVolume)> {
            // SAFETY: made only by `with_mixer`, on the thread COM is set up on.
            unsafe { self.found() }.unwrap_or_default()
        }

        fn turn(sound: &ISimpleAudioVolume, level: f32) {
            // (a sound that has just ended is no error of the others')
            // SAFETY: a plain call on an object that lives through it; no context is given.
            let _ = unsafe { sound.SetMasterVolume(level, std::ptr::null()) };
        }
    }

    impl Sounds {
        /// SAFETY: on a thread COM is set up on.
        unsafe fn found(&self) -> windows_core::Result<Vec<(String, ISimpleAudioVolume)>> {
            let mut found = Vec::new();
            // SAFETY: plain COM calls on objects that live through them; the name is freed once, here, after it was copied.
            unsafe {
                let outputs = self.all.EnumAudioEndpoints(eRender, DEVICE_STATE_ACTIVE)?;
                for i in 0..outputs.GetCount()? {
                    let of = outputs
                        .Item(i)
                        .and_then(|o| o.Activate::<IAudioSessionManager2>(CLSCTX_ALL, None));
                    let Ok(sounds) = of.and_then(|m| m.GetSessionEnumerator()) else {
                        continue;
                    };
                    for n in 0..sounds.GetCount()? {
                        let Ok(sound) = sounds.GetSession(n).and_then(|s| s.cast::<IAudioSessionControl2>()) else {
                            continue;
                        };
                        if !sound.GetProcessId().is_ok_and(|p| self.pids.contains(&p)) {
                            continue;
                        }
                        let (Ok(name), Ok(volume)) = (sound.GetSessionInstanceIdentifier(), sound.cast()) else {
                            continue;
                        };
                        found.push((String::from_utf16_lossy(name.as_wide()), volume));
                        CoTaskMemFree(Some(name.as_ptr().cast()));
                    }
                }
            }
            Ok(found)
        }
    }

    /// Runs `job` with the sounds of `pids`, on this thread, which is `job`'s alone.
    pub fn with_mixer(pids: Vec<u32>, job: impl FnOnce(Sounds)) {
        // SAFETY: this thread is new, and all that COM hands out goes with `job` before CoUninitialize.
        unsafe {
            if CoInitializeEx(None, COINIT_MULTITHREADED).is_err() {
                return;
            }
            if let Ok(all) = CoCreateInstance(&MMDeviceEnumerator, None, CLSCTX_INPROC_SERVER) {
                job(Sounds { all, pids });
            }
            CoUninitialize();
        }
    }

    #[cfg(test)]
    mod tests {
        use super::{Job, Mixer, signature_of, with_mixer};
        use std::process::{Command, Stdio};

        #[test]
        fn a_held_program_ends_with_its_leash() {
            let mut waits = Command::new("ping")
                .args(["-n", "60", "127.0.0.1"])
                .stdout(Stdio::null())
                .spawn()
                .expect("started");
            let job = Job::hold(waits.id()).expect("held");
            assert!(waits.try_wait().expect("asked").is_none());
            drop(job);
            let began = std::time::Instant::now();
            waits.wait().expect("ended");
            assert!(began.elapsed().as_secs() < 20);
        }

        #[test]
        fn a_file_nobody_signed_is_told_from_a_signed_one() {
            let me = std::env::current_exe().expect("a path");
            let none = signature_of(&me.to_string_lossy()).expect("asked");
            assert_eq!(none.code, 0x800B_0100);
            assert_eq!(none.signer, None);
            // (GitHub's machine has it; Windows' own programs are signed in a list beside them, which is another question)
            let edge = r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe";
            if std::path::Path::new(edge).exists() {
                let s = signature_of(edge).expect("asked");
                assert_eq!((s.code, s.signer.as_deref()), (0, Some("Microsoft Corporation")));
            }
        }

        #[test]
        fn a_program_without_a_sound_has_nothing_to_turn() {
            // (a machine without the sound service has no mixer at all)
            with_mixer(vec![std::process::id()], |mut m| assert!(m.sounds().is_empty()));
        }
    }
}

#[cfg(not(windows))]
mod os {
    use super::{Mixer, Signature};
    use crate::DesktopError;

    fn windows_only<T>() -> Result<T, DesktopError> {
        Err(DesktopError::Missing {
            reason: "Windows only".to_owned(),
        })
    }

    pub struct Job;

    impl Job {
        pub fn hold(_: u32) -> Result<Self, DesktopError> {
            windows_only()
        }
    }

    pub fn signature_of(_: &str) -> Result<Signature, DesktopError> {
        windows_only()
    }

    /// No program has a sound here.
    pub struct Sounds;

    impl Mixer for Sounds {
        type Sound = ();

        fn sounds(&mut self) -> Vec<(String, ())> {
            Vec::new()
        }

        fn turn((): &(), _: f32) {}
    }

    pub fn with_mixer(_: Vec<u32>, job: impl FnOnce(Sounds)) {
        job(Sounds);
    }
}

#[cfg(test)]
mod tests {
    use super::{Ask, COMES, FIRST, Mixer, WATCH, keep, pause};
    use std::collections::BTreeMap;
    use std::sync::mpsc::channel;
    use std::sync::{Arc, Mutex};
    use std::time::{Duration, Instant};

    /// A mixer whose sounds the test begins and ends; each has its level.
    #[derive(Clone, Default)]
    struct Fake(Arc<Mutex<BTreeMap<String, Arc<Mutex<f32>>>>>);

    impl Fake {
        fn begin(&self, name: &str, level: f32) {
            self.0.lock().unwrap().insert(name.into(), Arc::new(Mutex::new(level)));
        }
        fn level(&self, name: &str) -> f32 {
            *self.0.lock().unwrap()[name].lock().unwrap()
        }
        fn wait(&self, name: &str, level: f32) {
            let began = Instant::now();
            while self.level(name) != level {
                assert!(
                    began.elapsed() < Duration::from_secs(10),
                    "{name} at {}",
                    self.level(name)
                );
                std::thread::sleep(Duration::from_millis(5));
            }
        }
    }

    impl Mixer for Fake {
        type Sound = Arc<Mutex<f32>>;
        fn sounds(&mut self) -> Vec<(String, Self::Sound)> {
            self.0
                .lock()
                .unwrap()
                .iter()
                .map(|(n, l)| (n.clone(), l.clone()))
                .collect()
        }
        fn turn(sound: &Self::Sound, level: f32) {
            *sound.lock().unwrap() = level;
        }
    }

    #[test]
    fn a_programs_first_sound_is_looked_for_far_more_often() {
        let soon = Duration::from_secs(1);
        assert_eq!(pause(true, Duration::ZERO), FIRST);
        assert_eq!(pause(true, soon), FIRST);
        // (one that brings none is not looked for all the time)
        assert_eq!(pause(true, COMES), WATCH);
        assert_eq!(pause(false, soon), WATCH);
        assert!(FIRST * 10 < WATCH);
    }

    #[test]
    fn a_sound_begun_while_it_plays_is_as_loud_as_was_asked_and_the_users_own_stays() {
        let mixer = Fake::default();
        let (ask, asked) = channel();
        let keeps = std::thread::spawn({
            let mixer = mixer.clone();
            move || keep(&asked, mixer)
        });
        mixer.begin("a", 1.0);
        ask.send(Ask::Level(0.5)).unwrap();
        mixer.wait("a", 0.5);
        ask.send(Ask::Watch(true)).unwrap();
        // (the next song's sound, as loud as Windows remembers it from a fade's end)
        mixer.begin("b", 0.0);
        mixer.wait("b", 0.5);
        // (moved in Windows' mixer: not fought over)
        *mixer.0.lock().unwrap()["a"].lock().unwrap() = 0.2;
        std::thread::sleep(WATCH * 2);
        assert_eq!((mixer.level("a"), mixer.level("b")), (0.2, 0.5));
        // (until Siren's own level moves)
        for l in [0.1, 0.4, 0.8] {
            ask.send(Ask::Level(l)).unwrap();
        }
        mixer.wait("a", 0.8);
        mixer.wait("b", 0.8);
        drop(ask);
        keeps.join().unwrap();
    }
}
