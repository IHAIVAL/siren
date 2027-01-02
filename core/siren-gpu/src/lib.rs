//! What opening Vulkan directly costs on this phone (docs/PROGRESS.md "Vulkan"): the time to open it, the memory it takes, how
//! fast its driver hands out memory. Nothing is drawn. Test builds only.
//!
//! A driver may fail by ending its process, so this never runs in the app's own: the app starts a second process for it
//! (`next/src/testapp/…/ci/GpuProbe.kt`), which loads this library. Every step is written down before it is begun and as it
//! ends, so what is written tells where a process that ended stood.

#[cfg(any(target_os = "android", target_os = "linux"))]
mod probe;
#[cfg(any(target_os = "android", target_os = "linux"))]
mod vk;

#[cfg(any(target_os = "android", target_os = "linux"))]
pub use probe::{Opened, open};

/// The middle and the longest of `ns`, in ms: "0.21, longest 1.40 ms".
#[cfg_attr(not(any(target_os = "android", target_os = "linux")), allow(dead_code))]
fn middle_and_longest(ns: &mut [u128]) -> String {
    ns.sort_unstable();
    match ns {
        [] => "none".to_owned(),
        [.., most] => {
            let most = *most;
            format!("{}, longest {} ms", ms(ns[(ns.len() - 1) / 2]), ms(most))
        }
    }
}

#[cfg_attr(not(any(target_os = "android", target_os = "linux")), allow(dead_code))]
#[allow(clippy::cast_precision_loss)]
fn ms(ns: u128) -> String {
    format!("{:.2}", ns as f64 / 1e6)
}

/// What Kotlin calls (`GpuNative`): plain numbers in and out, so nothing of the JVM is touched here. `fd` is an open file the
/// caller keeps; `opened` is what `open` gave, 0 if it failed.
#[cfg(target_os = "android")]
mod jni {
    use std::ffi::c_void;
    use std::fs::File;
    use std::mem::ManuallyDrop;
    use std::os::fd::FromRawFd;

    use crate::Opened;

    fn with_file<T>(fd: i32, f: impl FnOnce(&mut File) -> T) -> T {
        // SAFETY: the caller holds the file open until this returns; ManuallyDrop leaves the closing to it.
        let mut file = ManuallyDrop::new(unsafe { File::from_raw_fd(fd) });
        f(&mut file)
    }

    #[unsafe(no_mangle)]
    extern "C" fn Java_com_oneuibook_siren_next_ci_GpuNative_open(_: *mut c_void, _: *mut c_void, fd: i32) -> i64 {
        with_file(fd, |out| crate::open(out)).map_or(0, |o| Box::into_raw(Box::new(o)) as i64)
    }

    #[unsafe(no_mangle)]
    extern "C" fn Java_com_oneuibook_siren_next_ci_GpuNative_allocate(
        _: *mut c_void,
        _: *mut c_void,
        fd: i32,
        opened: i64,
    ) {
        // SAFETY: `opened` is 0 or what `open` gave and `close` has not had yet; one thread makes all these calls.
        if let Some(o) = unsafe { (opened as *const Opened).as_ref() } {
            with_file(fd, |out| o.allocate(out));
        }
    }

    #[unsafe(no_mangle)]
    extern "C" fn Java_com_oneuibook_siren_next_ci_GpuNative_close(
        _: *mut c_void,
        _: *mut c_void,
        fd: i32,
        opened: i64,
    ) {
        if opened != 0 {
            // SAFETY: made by `Box::into_raw` in `open`, and given back once.
            let o = unsafe { Box::from_raw(opened as *mut Opened) };
            with_file(fd, |out| o.close(out));
        }
    }
}

#[cfg(test)]
mod tests {
    #[test]
    fn the_middle_and_the_longest() {
        assert_eq!(super::middle_and_longest(&mut []), "none");
        assert_eq!(
            super::middle_and_longest(&mut [1_400_000, 210_000, 200_000, 300_000]),
            "0.21, longest 1.40 ms"
        );
    }
}
