//! Siren's watch app put on the watch by the phone (docs/WATCH_INSTALL_PLAN.md). Each call keeps the thread it is made on until
//! it is done, and asks its key and its listener on that very thread.

use crate::link::Address;
use siren_adb::{App, Key, Step, Trouble};
use std::fmt;
use std::sync::Arc;

/// The phone's key for watches, where the phone keeps it. Nothing here may throw.
#[uniffi::export(with_foreign)]
pub trait WatchKey: Send + Sync {
    /// A certificate of the key by itself (DER); empty: there is no key.
    fn certificate(&self) -> Vec<u8>;
    /// The public key as adb writes it, with the name the watch lists it by.
    fn line(&self) -> Vec<u8>;
    /// `message` signed: RSA-PSS with SHA-256, the salt as long as the hash. None: it could not be.
    fn sign(&self, message: Vec<u8>) -> Option<Vec<u8>>;
}

/// Hears how far it is. Nothing here may throw.
#[uniffi::export(with_foreign)]
pub trait WatchListener: Send + Sync {
    fn step(&self, now: WatchStep);
    /// False: no longer wanted; the call ends soon after.
    fn goes_on(&self) -> bool;
}

#[derive(uniffi::Enum)]
pub enum WatchStep {
    Connected,
    Sent { bytes: u64 },
    Installing,
    Opening,
    SwitchingOff,
}

/// Siren's watch app. The one who calls has looked at `apk`: it is of this package, this build and the phone app's own key.
#[derive(uniffi::Record)]
pub struct WatchApp {
    pub package: String,
    pub build: i64,
    pub apk: Vec<u8>,
    /// Take the Siren that is there away first: only when the user said so.
    pub anew: bool,
    /// Switch the watch's wireless debugging off at the end.
    pub switch_off: bool,
}

/// What came of it, by the word of what answered: the app itself has the last one, over Bluetooth.
#[derive(uniffi::Record)]
pub struct WatchPut {
    /// The build that was there before.
    pub before: Option<i64>,
    pub opened: bool,
    /// The connection went away after wireless debugging was switched off.
    pub switched_off: bool,
}

/// Why it did not work (siren-adb's `Trouble`).
#[derive(Debug, uniffi::Error)]
pub enum WatchTrouble {
    Outside,
    Unreached,
    WrongCode,
    UnknownPhone,
    NoKey,
    NotAWatch,
    Newer { there: i64 },
    OtherKey,
    Refused { why: String },
    Cut { at: String },
    Left,
}

impl fmt::Display for WatchTrouble {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        fmt::Debug::fmt(self, f)
    }
}

impl From<Trouble> for WatchTrouble {
    fn from(t: Trouble) -> Self {
        match t {
            Trouble::Outside => Self::Outside,
            Trouble::Unreached => Self::Unreached,
            Trouble::Code => Self::WrongCode,
            Trouble::Unknown => Self::UnknownPhone,
            Trouble::Key => Self::NoKey,
            Trouble::NotAWatch => Self::NotAWatch,
            Trouble::Newer(there) => Self::Newer { there },
            Trouble::OtherKey => Self::OtherKey,
            Trouble::Refused(why) => Self::Refused { why },
            Trouble::Cut(at) => Self::Cut { at: at.to_owned() },
            Trouble::Left => Self::Left,
        }
    }
}

struct PhoneKey(Arc<dyn WatchKey>);

impl Key for PhoneKey {
    fn certificate(&self) -> Vec<u8> {
        self.0.certificate()
    }
    fn line(&self) -> Vec<u8> {
        self.0.line()
    }
    fn sign(&self, message: &[u8]) -> Option<Vec<u8>> {
        self.0.sign(message.to_vec())
    }
}

/// Pairs with the watch showing the six digits `code` at `at`. The name it is announced under from now on.
#[uniffi::export]
pub fn watch_pair(at: Address, code: String, key: Arc<dyn WatchKey>) -> Result<String, WatchTrouble> {
    let at = at.socket().ok_or(WatchTrouble::Unreached)?;
    let key: Arc<dyn Key> = Arc::new(PhoneKey(key));
    Ok(siren_adb::pair(at, &code, &key)?)
}

/// Puts `app` on the paired watch at `at`, opens it once and switches wireless debugging off.
#[uniffi::export]
pub fn watch_put(
    at: Address,
    key: Arc<dyn WatchKey>,
    app: WatchApp,
    listener: Arc<dyn WatchListener>,
) -> Result<WatchPut, WatchTrouble> {
    let at = at.socket().ok_or(WatchTrouble::Unreached)?;
    let key: Arc<dyn Key> = Arc::new(PhoneKey(key));
    let what = App {
        package: &app.package,
        build: app.build,
        apk: &app.apk,
        anew: app.anew,
        switch_off: app.switch_off,
    };
    let told = |s: Option<Step>| {
        if let Some(s) = s {
            listener.step(match s {
                Step::Connected => WatchStep::Connected,
                Step::Sent(bytes) => WatchStep::Sent { bytes },
                Step::Installing => WatchStep::Installing,
                Step::Opening => WatchStep::Opening,
                Step::SwitchingOff => WatchStep::SwitchingOff,
            });
        }
        listener.goes_on()
    };
    let done = siren_adb::install(at, &key, &what, &told)?;
    Ok(WatchPut {
        before: done.before,
        opened: done.opened,
        switched_off: done.switched_off,
    })
}
