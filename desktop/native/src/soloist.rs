//! For the check of Spotify's Soloist (docs/SOLOIST_PLAN.md stage S0): a program of the user's that never outlives Siren, who
//! signed a file, one program's own volume in Windows' mixer, and the format of the output Windows plays to.

use crate::DesktopError;
use std::sync::Arc;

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

/// Takes the programs `pids` down to silence and back up, `times` times, `ms` each way, a step every `step_ms`, in
/// Windows' own mixer (what the volume mixer shows): its sound is not touched otherwise. In the end each is as loud as
/// before. How many sounds of theirs Windows knew; 0: nothing to turn. Returns when done.
#[uniffi::export]
pub fn fade_programs(pids: Vec<u32>, times: u32, ms: u32, step_ms: u32) -> Result<u32, DesktopError> {
    os::fade_programs(pids, times, ms, step_ms)
}

#[derive(Debug, PartialEq, uniffi::Record)]
pub struct OutputFormat {
    pub rate: u32,
    pub channels: u32,
    /// "f32", "i16"…
    pub sample: String,
}

/// What Windows mixes to on the output it plays to now; None: there is no output.
#[uniffi::export]
pub fn output_format() -> Option<OutputFormat> {
    os::output_format()
}

/// How loud at `step` of `steps` of a way down and up again, 1 to 0 to 1.
#[cfg(any(windows, test))]
fn level_at(step: u32, steps: u32) -> f32 {
    let half = steps.max(1) as f32;
    ((step as f32 - half) / half).abs().min(1.0)
}

#[cfg(windows)]
mod os {
    use super::{OutputFormat, Signature, level_at};
    use crate::DesktopError;
    use cpal::traits::{DeviceTrait, HostTrait};
    use std::ffi::c_void;
    use std::mem::{size_of, zeroed};
    use std::time::Duration;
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
        CLSCTX_ALL, CLSCTX_INPROC_SERVER, COINIT_MULTITHREADED, CoCreateInstance, CoInitializeEx, CoUninitialize,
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

    pub fn fade_programs(pids: Vec<u32>, times: u32, ms: u32, step_ms: u32) -> Result<u32, DesktopError> {
        // (COM set up on a thread of its own: the caller's may have it another way)
        std::thread::spawn(move || {
            // SAFETY: this thread is new, and all that COM hands out in `fade` is let go before CoUninitialize.
            unsafe {
                CoInitializeEx(None, COINIT_MULTITHREADED).ok()?;
                let r = fade(&pids, times, ms, step_ms);
                CoUninitialize();
                r
            }
        })
        .join()
        .unwrap_or(Ok(0))
        .map_err(refused)
    }

    /// SAFETY: on a thread COM is set up on.
    unsafe fn fade(pids: &[u32], times: u32, ms: u32, step_ms: u32) -> windows_core::Result<u32> {
        // SAFETY: plain COM calls on objects that live through them.
        unsafe {
            let found = volumes(pids)?;
            let before: Vec<f32> = found.iter().map(|v| v.GetMasterVolume().unwrap_or(1.0)).collect();
            let set = |k: f32| {
                for (v, b) in found.iter().zip(&before) {
                    // (a sound that has just ended is no error of the others')
                    let _ = v.SetMasterVolume(b * k, std::ptr::null());
                }
            };
            if !found.is_empty() {
                let steps = (ms / step_ms.max(1)).max(1);
                for _ in 0..times {
                    for i in 1..=steps * 2 {
                        set(level_at(i, steps));
                        std::thread::sleep(Duration::from_millis(u64::from(step_ms)));
                    }
                }
                set(1.0);
            }
            Ok(found.len() as u32)
        }
    }

    /// The volume of every sound of `pids`, on every output there is.
    /// SAFETY: on a thread COM is set up on.
    unsafe fn volumes(pids: &[u32]) -> windows_core::Result<Vec<ISimpleAudioVolume>> {
        let mut found = Vec::new();
        // SAFETY: plain COM calls on objects that live through them.
        unsafe {
            let all: IMMDeviceEnumerator = CoCreateInstance(&MMDeviceEnumerator, None, CLSCTX_INPROC_SERVER)?;
            let outputs = all.EnumAudioEndpoints(eRender, DEVICE_STATE_ACTIVE)?;
            for i in 0..outputs.GetCount()? {
                let Ok(of) = outputs.Item(i)?.Activate::<IAudioSessionManager2>(CLSCTX_ALL, None) else {
                    continue;
                };
                let sounds = of.GetSessionEnumerator()?;
                for n in 0..sounds.GetCount()? {
                    let Ok(sound) = sounds.GetSession(n).and_then(|s| s.cast::<IAudioSessionControl2>()) else {
                        continue;
                    };
                    if sound.GetProcessId().is_ok_and(|p| pids.contains(&p)) {
                        found.push(sound.cast()?);
                    }
                }
            }
        }
        Ok(found)
    }

    pub fn output_format() -> Option<OutputFormat> {
        let mix = cpal::default_host()
            .default_output_device()?
            .default_output_config()
            .ok()?;
        Some(OutputFormat {
            rate: mix.sample_rate(),
            channels: u32::from(mix.channels()),
            sample: mix.sample_format().to_string(),
        })
    }

    #[cfg(test)]
    mod tests {
        use super::{Job, fade_programs, output_format, signature_of};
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
            // (a machine without the sound service says no instead)
            if output_format().is_some() {
                assert_eq!(fade_programs(vec![std::process::id()], 1, 10, 5), Ok(0));
            }
        }
    }
}

#[cfg(not(windows))]
mod os {
    use super::{OutputFormat, Signature};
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

    pub fn fade_programs(_: Vec<u32>, _: u32, _: u32, _: u32) -> Result<u32, DesktopError> {
        windows_only()
    }

    pub fn output_format() -> Option<OutputFormat> {
        None
    }
}

#[cfg(test)]
mod tests {
    use super::level_at;

    #[test]
    fn a_fade_goes_down_to_nothing_and_back() {
        let way: Vec<f32> = (1..=8).map(|i| level_at(i, 4)).collect();
        assert_eq!(way, [0.75, 0.5, 0.25, 0.0, 0.25, 0.5, 0.75, 1.0]);
    }
}
