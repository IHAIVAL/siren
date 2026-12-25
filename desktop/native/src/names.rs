//! The names on the local network (DNS-SD) by Windows' own service discovery, for Siren link: what the phone asks NsdManager.
//! Windows' DNS service does the talking on the network, not this program.

use std::sync::Arc;

/// Where a found name is.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct NamePlace {
    /// 4 or 16 bytes.
    pub address: Vec<u8>,
    /// The network interface an address of one link belongs to; else 0.
    pub scope: u32,
    pub port: u16,
}

/// Told on threads of Windows'. `kind`: "_name._tcp".
#[uniffi::export(with_foreign)]
pub trait NamesHeard: Send + Sync {
    fn found(&self, kind: String, name: String);
    fn lost(&self, kind: String, name: String);
    /// What was announced is known as `name`: another one than asked for when that was taken.
    fn announced(&self, kind: String, name: String);
    fn trouble(&self, kind: String, problem: String, looking: bool);
    /// An address of this computer came, went or changed.
    fn moved(&self);
}

#[derive(uniffi::Object)]
pub struct Names(os::Names);

#[uniffi::export]
impl Names {
    #[uniffi::constructor]
    pub fn new(heard: Arc<dyn NamesHeard>) -> Arc<Self> {
        Arc::new(Self(os::Names::new(heard)))
    }

    /// This computer is at `port` under `name`, in place of what was announced of `kind` before.
    pub fn announce(&self, kind: String, name: String, port: u16) {
        self.0.announce(&kind, &name, port);
    }

    /// Names of `kind` are looked for, from the beginning.
    pub fn look(&self, kind: String) {
        self.0.look(&kind);
    }

    /// Neither announced nor looked for any more.
    pub fn quiet(&self, kind: String) {
        self.0.quiet(&kind);
    }

    /// Waits for the answer, some seconds at most.
    pub fn resolve(&self, kind: String, name: String) -> Option<NamePlace> {
        self.0.resolve(&kind, &name)
    }

    /// Whether [`NamesHeard::moved`] is told.
    pub fn watch(&self, on: bool) {
        self.0.watch(on);
    }
}

/// "x" of "x._name._tcp.local".
#[cfg(any(windows, test))]
fn plain<'a>(full: &'a str, kind: &str) -> Option<&'a str> {
    let n = full.strip_suffix('.').unwrap_or(full);
    let n = n.strip_suffix(".local")?.strip_suffix(kind)?.strip_suffix('.')?;
    (!n.is_empty()).then_some(n)
}

#[cfg(windows)]
mod os {
    use super::{NamePlace, NamesHeard, plain};
    use std::collections::HashMap;
    use std::ffi::c_void;
    use std::ptr;
    use std::sync::atomic::{AtomicUsize, Ordering::Relaxed};
    use std::sync::{Arc, Mutex, MutexGuard, PoisonError, mpsc};
    use std::time::Duration;
    use windows::Win32::Foundation::{ERROR_CANCELLED, HANDLE, NO_ERROR};
    use windows::Win32::NetworkManagement::Dns::*;
    use windows::Win32::NetworkManagement::IpHelper::{
        CancelMibChangeNotify2, MIB_NOTIFICATION_TYPE, MIB_UNICASTIPADDRESS_ROW, NotifyUnicastIpAddressChange,
    };
    use windows::Win32::Networking::WinSock::AF_UNSPEC;
    use windows_core::{HSTRING, PCWSTR, PWSTR};

    const RESOLVE: Duration = Duration::from_secs(8);
    /// What the calls answer when they went well: the rest comes to the callback.
    const PENDING: i32 = 9506;

    type Heard = Arc<dyn NamesHeard>;

    /// What a callback belongs to. Windows is given its number, not its place in memory, so one that comes late finds nothing.
    enum Asked {
        Look {
            heard: Heard,
            kind: String,
        },
        Announce {
            heard: Heard,
            kind: String,
            entry: Entry,
            stage: Stage,
        },
        Resolve(mpsc::Sender<NamePlace>),
        Watch(Heard),
    }

    #[derive(Clone, Copy, PartialEq)]
    enum Stage {
        Asked,
        /// To be taken back once Windows has it.
        Unwanted,
        There,
        Leaving,
    }

    /// Windows' own record of an announced service, let go of when Windows is done with it.
    #[derive(Clone, Copy)]
    struct Entry(*mut DNS_SERVICE_INSTANCE);
    // SAFETY: it belongs to no thread, and it is only read after it is made.
    unsafe impl Send for Entry {}

    struct Cancel(Box<DNS_SERVICE_CANCEL>);
    // SAFETY: a handle that any thread may give back.
    unsafe impl Send for Cancel {}

    static ASKED: Mutex<Option<HashMap<usize, Asked>>> = Mutex::new(None);
    static LAST: AtomicUsize = AtomicUsize::new(0);

    fn hold<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
        m.lock().unwrap_or_else(PoisonError::into_inner)
    }

    fn asked<T>(f: impl FnOnce(&mut HashMap<usize, Asked>) -> T) -> T {
        f(hold(&ASKED).get_or_insert_default())
    }

    fn keep(a: Asked) -> usize {
        let n = LAST.fetch_add(1, Relaxed) + 1;
        asked(|m| m.insert(n, a));
        n
    }

    fn full(kind: &str, name: &str) -> HSTRING {
        HSTRING::from(format!("{name}.{kind}.local"))
    }

    /// SAFETY: `s` is null or a text that ends.
    unsafe fn text(s: PWSTR) -> Option<String> {
        if s.is_null() {
            return None;
        }
        // SAFETY: the caller's.
        unsafe { s.to_string() }.ok()
    }

    pub struct Names {
        heard: Heard,
        looks: Mutex<HashMap<String, (usize, Cancel)>>,
        announced: Mutex<HashMap<String, usize>>,
        /// The number asked with, and Windows' handle (as a number: it belongs to no thread).
        watch: Mutex<Option<(usize, usize)>>,
    }

    impl Names {
        pub fn new(heard: Heard) -> Self {
            Self {
                heard,
                looks: Mutex::default(),
                announced: Mutex::default(),
                watch: Mutex::default(),
            }
        }

        pub fn announce(&self, kind: &str, name: &str, port: u16) {
            self.take_back(kind);
            let host = std::env::var("COMPUTERNAME").unwrap_or_else(|_| "siren".into());
            let (full, host) = (full(kind, name), HSTRING::from(format!("{host}.local")));
            // SAFETY: both texts end and outlive the call, which copies them; there are no properties.
            let entry = unsafe {
                DnsServiceConstructInstance(&full, &host, None, None, port, 0, 0, 0, ptr::null(), ptr::null())
            };
            if entry.is_null() {
                self.heard.trouble(kind.into(), "register: no instance".into(), false);
                return;
            }
            let n = keep(Asked::Announce {
                heard: self.heard.clone(),
                kind: kind.into(),
                entry: Entry(entry),
                stage: Stage::Asked,
            });
            // SAFETY: `entry` lives until the callback has let go of it; Windows copies the request.
            let said = unsafe { DnsServiceRegister(&request(entry, n), None) };
            if said as i32 != PENDING {
                forget(n);
                self.heard.trouble(kind.into(), format!("register {said}"), false);
                return;
            }
            hold(&self.announced).insert(kind.into(), n);
        }

        fn take_back(&self, kind: &str) {
            let Some(n) = hold(&self.announced).remove(kind) else {
                return;
            };
            let there = asked(|m| match m.get_mut(&n) {
                Some(Asked::Announce { stage, .. }) if *stage == Stage::There => {
                    *stage = Stage::Leaving;
                    true
                }
                Some(Asked::Announce { stage, .. }) => {
                    *stage = Stage::Unwanted;
                    false
                }
                _ => false,
            });
            if there {
                leave(n);
            }
        }

        pub fn look(&self, kind: &str) {
            self.stop_looking(kind);
            let n = keep(Asked::Look {
                heard: self.heard.clone(),
                kind: kind.into(),
            });
            let what = HSTRING::from(format!("{kind}.local"));
            let request = DNS_SERVICE_BROWSE_REQUEST {
                Version: DNS_QUERY_REQUEST_VERSION1.0,
                InterfaceIndex: 0,
                QueryName: PCWSTR(what.as_ptr()),
                Anonymous: DNS_SERVICE_BROWSE_REQUEST_0 {
                    pBrowseCallback: Some(browsed),
                },
                pQueryContext: n as *mut c_void,
            };
            let mut cancel = Box::<DNS_SERVICE_CANCEL>::default();
            // SAFETY: the request and its text outlive the call; the handle stays where it is until the browsing is cancelled.
            let said = unsafe { DnsServiceBrowse(&request, &mut *cancel) };
            if said != PENDING {
                asked(|m| m.remove(&n));
                self.heard.trouble(kind.into(), format!("discover {said}"), true);
                return;
            }
            let before = hold(&self.looks).insert(kind.into(), (n, Cancel(cancel)));
            end(before);
        }

        fn stop_looking(&self, kind: &str) {
            let l = hold(&self.looks).remove(kind);
            end(l);
        }

        pub fn quiet(&self, kind: &str) {
            self.take_back(kind);
            self.stop_looking(kind);
        }

        pub fn resolve(&self, kind: &str, name: &str) -> Option<NamePlace> {
            let (tell, told) = mpsc::channel();
            let n = keep(Asked::Resolve(tell));
            let what = full(kind, name);
            let request = DNS_SERVICE_RESOLVE_REQUEST {
                Version: DNS_QUERY_REQUEST_VERSION1.0,
                InterfaceIndex: 0,
                // (only read, though its type says otherwise)
                QueryName: PWSTR(what.as_ptr().cast_mut()),
                pResolveCompletionCallback: Some(resolved),
                pQueryContext: n as *mut c_void,
            };
            let mut cancel = Box::<DNS_SERVICE_CANCEL>::default();
            // SAFETY: the request, its text and the handle outlive the wait below, after which it is over or cancelled.
            let said = unsafe { DnsServiceResolve(&request, &mut *cancel) };
            let place = (said == PENDING).then(|| told.recv_timeout(RESOLVE).ok()).flatten();
            let waits = asked(|m| m.remove(&n)).is_some();
            if said == PENDING && waits {
                // SAFETY: the handle Windows filled in above.
                unsafe { DnsServiceResolveCancel(&*cancel) };
            }
            place
        }

        pub fn watch(&self, on: bool) {
            let mut w = hold(&self.watch);
            if on == w.is_some() {
                return;
            }
            if let Some((n, handle)) = w.take() {
                asked(|m| m.remove(&n));
                // SAFETY: the handle of the call below, given back once. (It waits for a callback that runs: that one takes no
                // lock held here.)
                let _ = unsafe { CancelMibChangeNotify2(HANDLE(handle as *mut c_void)) };
                return;
            }
            let n = keep(Asked::Watch(self.heard.clone()));
            let mut handle = HANDLE::default();
            // SAFETY: the callback takes the number for what it is.
            let said = unsafe {
                NotifyUnicastIpAddressChange(AF_UNSPEC, Some(moved), Some(n as *const c_void), false, &mut handle)
            };
            if said == NO_ERROR {
                *w = Some((n, handle.0 as usize));
            } else {
                asked(|m| m.remove(&n));
            }
        }
    }

    impl Drop for Names {
        fn drop(&mut self) {
            let kinds: Vec<String> = {
                let (l, a) = (hold(&self.looks), hold(&self.announced));
                l.keys().chain(a.keys()).cloned().collect()
            };
            for k in kinds {
                self.quiet(&k);
            }
            self.watch(false);
        }
    }

    fn end(l: Option<(usize, Cancel)>) {
        if let Some((n, c)) = l {
            asked(|m| m.remove(&n));
            // SAFETY: the handle of a browsing that goes on.
            unsafe { DnsServiceBrowseCancel(&*c.0) };
        }
    }

    fn request(entry: *mut DNS_SERVICE_INSTANCE, n: usize) -> DNS_SERVICE_REGISTER_REQUEST {
        DNS_SERVICE_REGISTER_REQUEST {
            Version: DNS_QUERY_REQUEST_VERSION1.0,
            InterfaceIndex: 0,
            pServiceInstance: entry,
            pRegisterCompletionCallback: Some(registered),
            pQueryContext: n as *mut c_void,
            ..Default::default()
        }
    }

    /// An announced service is taken back; its callback comes once more.
    fn leave(n: usize) {
        let entry = asked(|m| match m.get(&n) {
            Some(Asked::Announce { entry, .. }) => Some(*entry),
            _ => None,
        });
        let Some(Entry(entry)) = entry else { return };
        // SAFETY: as in `announce`: `entry` lives until the callback of this call.
        if unsafe { DnsServiceDeRegister(&request(entry, n), None) } as i32 != PENDING {
            forget(n);
        }
    }

    fn forget(n: usize) {
        if let Some(Asked::Announce { entry, .. }) = asked(|m| m.remove(&n)) {
            // SAFETY: made by `announce`, and out of the list now: let go of once.
            unsafe { DnsServiceFreeInstance(entry.0) };
        }
    }

    unsafe extern "system" fn browsed(status: u32, n: *const c_void, records: *const DNS_RECORDW) {
        let to = asked(|m| match m.get(&(n as usize)) {
            Some(Asked::Look { heard, kind }) => Some((heard.clone(), kind.clone())),
            _ => None,
        });
        let mut names = Vec::new();
        let mut at = records;
        // SAFETY: a list of Windows' that ends with null and is ours until it is freed below; a PTR record has a name.
        unsafe {
            while let Some(r) = at.as_ref() {
                if r.wType == DNS_TYPE_PTR.0
                    && let Some(name) = text(r.Data.PTR.pNameHost)
                {
                    names.push((name, r.dwTtl > 0));
                }
                at = r.pNext;
            }
            if !records.is_null() {
                DnsFree(Some(records.cast()), DnsFreeRecordList);
            }
        }
        let Some((heard, kind)) = to else { return };
        if status != 0 && status != ERROR_CANCELLED.0 {
            heard.trouble(kind.clone(), format!("discover {status}"), true);
        }
        for (name, there) in names {
            let Some(name) = plain(&name, &kind).map(str::to_owned) else {
                continue;
            };
            // (a device that leaves says so with a record that is valid for no time)
            if there {
                heard.found(kind.clone(), name);
            } else {
                heard.lost(kind.clone(), name);
            }
        }
    }

    unsafe extern "system" fn registered(status: u32, n: *const c_void, entry: *const DNS_SERVICE_INSTANCE) {
        let n = n as usize;
        // SAFETY: null, or a record that is ours until it is freed here.
        let name = unsafe {
            let name = entry.as_ref().and_then(|e| text(e.pszInstanceName));
            if !entry.is_null() {
                DnsServiceFreeInstance(entry);
            }
            name
        };
        let (was, to) = asked(|m| match m.get_mut(&n) {
            Some(Asked::Announce { heard, kind, stage, .. }) => {
                let was = *stage;
                *stage = match was {
                    Stage::Asked if status == 0 => Stage::There,
                    _ => Stage::Leaving,
                };
                (Some(was), Some((heard.clone(), kind.clone())))
            }
            _ => (None, None),
        });
        let (Some(was), Some((heard, kind))) = (was, to) else {
            return;
        };
        match was {
            Stage::Asked if status == 0 => {
                if let Some(name) = name.as_deref().and_then(|x| plain(x, &kind)) {
                    heard.announced(kind.clone(), name.to_owned());
                }
            }
            Stage::Asked => {
                forget(n);
                heard.trouble(kind, format!("register {status}"), false);
            }
            Stage::Unwanted if status == 0 => leave(n),
            _ => forget(n),
        }
    }

    unsafe extern "system" fn resolved(_status: u32, n: *const c_void, entry: *const DNS_SERVICE_INSTANCE) {
        // SAFETY: null, or a record that is ours until it is freed here; its addresses are null or there.
        let place = unsafe {
            let place = entry.as_ref().and_then(|e| {
                // (as the bytes stand in memory: the network's order)
                let v4 = e
                    .ip4Address
                    .as_ref()
                    .filter(|a| **a != 0)
                    .map(|a| a.to_ne_bytes().to_vec());
                let v6 = || e.ip6Address.as_ref().map(|a| a.IP6Byte.to_vec());
                let address = v4.or_else(v6)?;
                let scope = if address.starts_with(&[0xfe, 0x80]) && address.len() == 16 {
                    e.dwInterfaceIndex
                } else {
                    0
                };
                Some(NamePlace {
                    address,
                    scope,
                    port: e.wPort,
                })
            });
            if !entry.is_null() {
                DnsServiceFreeInstance(entry);
            }
            place
        };
        // (it stays asked for: one answer may be without an address, and the next has it)
        let to = asked(|m| match m.get(&(n as usize)) {
            Some(Asked::Resolve(t)) => Some(t.clone()),
            _ => None,
        });
        if let (Some(t), Some(p)) = (to, place) {
            let _ = t.send(p);
        }
    }

    unsafe extern "system" fn moved(n: *const c_void, _: *const MIB_UNICASTIPADDRESS_ROW, _: MIB_NOTIFICATION_TYPE) {
        let to = asked(|m| match m.get(&(n as usize)) {
            Some(Asked::Watch(h)) => Some(h.clone()),
            _ => None,
        });
        if let Some(h) = to {
            h.moved();
        }
    }
}

#[cfg(not(windows))]
mod os {
    use super::{NamePlace, NamesHeard};
    use std::sync::Arc;

    pub struct Names;

    impl Names {
        pub fn new(_: Arc<dyn NamesHeard>) -> Self {
            Self
        }
        pub fn announce(&self, _: &str, _: &str, _: u16) {}
        pub fn look(&self, _: &str) {}
        pub fn quiet(&self, _: &str) {}
        pub fn resolve(&self, _: &str, _: &str) -> Option<NamePlace> {
            None
        }
        pub fn watch(&self, _: bool) {}
    }
}

#[cfg(test)]
mod tests {
    use super::plain;

    #[test]
    fn a_name_is_what_stands_before_its_kind() {
        let kind = "_sirenlink._tcp";
        assert_eq!(plain("siren-g-id._sirenlink._tcp.local", kind), Some("siren-g-id"));
        assert_eq!(
            plain("siren-g-id (2)._sirenlink._tcp.local.", kind),
            Some("siren-g-id (2)")
        );
        assert_eq!(plain("x._sirenpair._tcp.local", kind), None);
        assert_eq!(plain("_sirenlink._tcp.local", kind), None);
    }

    /// Windows itself, on one computer: what is announced is found at its port and address, and lost when it is taken back.
    #[cfg(windows)]
    #[test]
    fn windows_finds_what_is_announced() {
        use super::{Names, NamesHeard};
        use std::net::UdpSocket;
        use std::sync::{Arc, mpsc};
        use std::time::{Duration, Instant};

        struct Says(mpsc::Sender<String>);
        impl NamesHeard for Says {
            fn found(&self, _: String, name: String) {
                let _ = self.0.send(format!("found {name}"));
            }
            fn lost(&self, _: String, name: String) {
                let _ = self.0.send(format!("lost {name}"));
            }
            fn announced(&self, _: String, name: String) {
                let _ = self.0.send(format!("announced {name}"));
            }
            fn trouble(&self, _: String, problem: String, _: bool) {
                let _ = self.0.send(format!("trouble {problem}"));
            }
            fn moved(&self) {}
        }

        let kind = "_sirentest._tcp";
        let name = format!("siren-test-{}", std::process::id());
        let (tell, told) = mpsc::channel();
        let names = Names::new(Arc::new(Says(tell)));
        let until = |what: String| {
            let end = Instant::now() + Duration::from_secs(30);
            let mut all = Vec::new();
            while let Ok(s) = told.recv_timeout(end.saturating_duration_since(Instant::now())) {
                if s == what {
                    return;
                }
                all.push(s);
            }
            panic!("not told \"{what}\", but {all:?}");
        };
        names.watch(true);
        names.announce(kind.into(), name.clone(), 41234);
        until(format!("announced {name}"));
        names.look(kind.into());
        until(format!("found {name}"));
        let at = names.resolve(kind.into(), name.clone()).expect("its place");
        assert_eq!(at.port, 41234);
        // (no packet goes out: Windows only says which of its addresses it would use)
        let s = UdpSocket::bind("0.0.0.0:0").unwrap();
        s.connect("8.8.8.8:53").unwrap();
        let own = match s.local_addr().unwrap().ip() {
            std::net::IpAddr::V4(a) => a.octets(),
            other => panic!("{other}"),
        };
        println!("resolved {at:?}, own {own:?}");
        if at.address.len() == 4 {
            let back = [own[3], own[2], own[1], own[0]];
            assert_ne!(at.address, back, "the bytes are the wrong way round");
        }
        // (right after the other: Windows may still have that one, and call this "name (2)")
        names.announce(kind.into(), name.clone(), 41235);
        let again = told.recv_timeout(Duration::from_secs(30)).unwrap();
        println!("the second time: {again}");
        names.quiet(kind.into());
        assert_eq!(names.resolve(kind.into(), "siren-test-nobody".into()), None);
        names.watch(false);
    }
}
