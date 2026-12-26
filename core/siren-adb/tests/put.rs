//! The whole way with a made-up watch: paired by its six digits, then Siren's app put on it.

mod watch;

use siren_adb::{App, Done, Key, Step, Trouble, install, pair};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::{Duration, Instant};
use watch::{GUID, MadeUpWatch, PACKAGE, TestKey, Way};

fn phone() -> Arc<dyn Key> {
    Arc::new(TestKey::phone())
}

/// An "app" of this build, longer than some pieces.
fn apk(build: i64) -> Vec<u8> {
    let mut b = build.to_le_bytes().to_vec();
    b.extend((0..200_000u32).map(|i| ((i * 31) >> 3) as u8));
    b
}

fn app(apk: &[u8]) -> App<'_> {
    App {
        package: PACKAGE,
        build: 190,
        apk,
        anew: false,
        switch_off: true,
    }
}

fn paired(way: Way) -> Arc<MadeUpWatch> {
    let w = MadeUpWatch::start(way);
    assert_eq!(pair(w.pairing, "314159", &phone()).as_deref(), Ok(GUID));
    // (the watch keeps the key a moment after the phone is told)
    while w.has.lock().unwrap().keys.is_empty() {
        thread::sleep(Duration::from_millis(5));
    }
    w
}

const GO_ON: &dyn Fn(Option<Step>) -> bool = &|_| true;

#[test]
fn paired_and_put() {
    let w = paired(Way::default());
    // (what the watch keeps: the key as adb writes it, and the name it is listed by)
    let line = w.has.lock().unwrap().keys[0].clone();
    assert_eq!(line.as_bytes(), phone().line());
    assert!(line.ends_with(" Siren"));

    let apk = apk(190);
    let steps = Mutex::new(Vec::new());
    let told = |s: Option<Step>| {
        steps.lock().unwrap().extend(s);
        true
    };
    let done = install(w.connecting, &phone(), &app(&apk), &told);
    assert_eq!(
        done,
        Ok(Done {
            before: None,
            opened: true,
            switched_off: true
        })
    );
    let has = w.has.lock().unwrap();
    assert!(has.apk == apk);
    assert_eq!(
        has.ran,
        [
            "exec:cmd package has-feature android.hardware.type.watch".to_owned(),
            format!("exec:cmd package list packages --show-versioncode {PACKAGE}"),
            format!("exec:cmd package install -r -S {}", apk.len()),
            format!("exec:cmd package list packages --show-versioncode {PACKAGE}"),
            format!("exec:cmd appops set {PACKAGE} REQUEST_INSTALL_PACKAGES allow"),
            format!("exec:am start -n {PACKAGE}/com.oneuibook.siren.next.wear.WatchActivity"),
            "exec:settings put global adb_wifi_enabled 0".to_owned(),
        ]
    );
    let all = apk.len() as u64;
    let steps = steps.into_inner().unwrap();
    let sent = [65536, 131072, 196608, all].map(Step::Sent);
    assert_eq!(
        steps,
        [
            &[Step::Connected][..],
            &sent,
            &[Step::Installing, Step::Opening, Step::SwitchingOff]
        ]
        .concat()
    );
}

#[test]
fn other_digits_give_the_watch_no_key() {
    let w = MadeUpWatch::start(Way::default());
    for code in ["314158", "000000", "31415", "abcdef"] {
        assert_eq!(pair(w.pairing, code, &phone()), Err(Trouble::Code), "{code}");
    }
    assert!(w.has.lock().unwrap().keys.is_empty());
}

#[test]
fn a_watch_that_does_not_know_the_phone() {
    for mute in [false, true] {
        let w = MadeUpWatch::start(Way { mute, ..Way::default() });
        assert_eq!(
            install(w.connecting, &phone(), &app(&apk(190)), GO_ON),
            Err(Trouble::Unknown),
            "mute {mute}"
        );
        assert!(w.has.lock().unwrap().ran.is_empty());
    }
}

#[test]
fn a_phone_or_tablet_gets_nothing() {
    let w = paired(Way {
        is_watch: false,
        ..Way::default()
    });
    assert_eq!(
        install(w.connecting, &phone(), &app(&apk(190)), GO_ON),
        Err(Trouble::NotAWatch)
    );
    let has = w.has.lock().unwrap();
    assert_eq!(has.ran.len(), 1);
    assert!(has.apk.is_empty() && !has.off);
}

#[test]
fn the_siren_that_was_there() {
    let w = paired(Way::default());
    w.has.lock().unwrap().apps.insert(format!("{PACKAGE}.other"), 999);
    // (an older one is replaced, its build told)
    w.has.lock().unwrap().apps.insert(PACKAGE.into(), 180);
    let (old, new) = (apk(190), apk(191));
    let old = App {
        switch_off: false,
        ..app(&old)
    };
    assert_eq!(install(w.connecting, &phone(), &old, GO_ON).unwrap().before, Some(180));
    // (a newer one is left alone, nothing sent)
    w.has.lock().unwrap().apps.insert(PACKAGE.into(), 200);
    w.has.lock().unwrap().ran.clear();
    let newer = App {
        build: 191,
        ..app(&new)
    };
    assert_eq!(install(w.connecting, &phone(), &newer, GO_ON), Err(Trouble::Newer(200)));
    assert_eq!(w.has.lock().unwrap().ran.len(), 2);
}

#[test]
fn what_the_watch_refuses() {
    let refused = |why: &str| {
        let w = paired(Way {
            refuses: Some(why.into()),
            ..Way::default()
        });
        let e = install(w.connecting, &phone(), &app(&apk(190)), GO_ON).unwrap_err();
        // (nothing after it: no start, wireless debugging as it was)
        assert!(w.has.lock().unwrap().ran.last().unwrap().contains(" install "));
        e
    };
    assert_eq!(
        refused("INSTALL_FAILED_UPDATE_INCOMPATIBLE: other signatures"),
        Trouble::OtherKey
    );
    assert_eq!(refused("INSTALL_FAILED_VERSION_DOWNGRADE"), Trouble::Newer(0));
    assert_eq!(
        refused("INSTALL_FAILED_INSUFFICIENT_STORAGE"),
        Trouble::Refused("INSTALL_FAILED_INSUFFICIENT_STORAGE".into())
    );
}

#[test]
fn anew_takes_the_old_one_away_first() {
    let w = paired(Way::default());
    w.has.lock().unwrap().apps.insert(PACKAGE.into(), 300);
    let apk = apk(190);
    let anew = App {
        anew: true,
        ..app(&apk)
    };
    assert_eq!(install(w.connecting, &phone(), &anew, GO_ON).unwrap().before, Some(300));
    let has = w.has.lock().unwrap();
    assert_eq!(has.ran[2], format!("exec:cmd package uninstall {PACKAGE}"));
    assert_eq!(has.apps[PACKAGE], 190);
}

#[test]
fn another_build_than_was_sent_is_no_success() {
    let w = paired(Way::default());
    assert!(matches!(
        install(w.connecting, &phone(), &app(&apk(189)), GO_ON),
        Err(Trouble::Refused(_))
    ));
}

#[test]
fn wireless_debugging_left_on_is_told() {
    let w = paired(Way {
        stays_on: true,
        ..Way::default()
    });
    let begun = Instant::now();
    // (the wait for it ends when nobody wants it any more: here after a second, so that the test does not wait ten)
    let told = |s: Option<Step>| s.is_some() || begun.elapsed().as_millis() < 1000;
    let done = install(w.connecting, &phone(), &app(&apk(190)), &told).unwrap();
    assert!(done.opened && !done.switched_off);
    // (and when it is not to be switched off, nothing is said of it)
    let w = paired(Way::default());
    let apk = apk(190);
    let left_on = App {
        switch_off: false,
        ..app(&apk)
    };
    assert!(!install(w.connecting, &phone(), &left_on, GO_ON).unwrap().switched_off);
    assert!(!w.has.lock().unwrap().off);
}

#[test]
fn cut_in_the_middle_or_left() {
    let w = paired(Way {
        cut_after: Some(100_000),
        ..Way::default()
    });
    assert_eq!(
        install(w.connecting, &phone(), &app(&apk(190)), GO_ON),
        Err(Trouble::Cut("command"))
    );
    let w = paired(Way::default());
    let told = |s: Option<Step>| !matches!(s, Some(Step::Sent(n)) if n > 70_000);
    assert_eq!(
        install(w.connecting, &phone(), &app(&apk(190)), &told),
        Err(Trouble::Left)
    );
    assert!(w.has.lock().unwrap().apps.is_empty());
}

#[test]
fn nobody_there_and_a_key_that_cannot_sign() {
    let shut = std::net::TcpListener::bind("127.0.0.1:0")
        .unwrap()
        .local_addr()
        .unwrap();
    assert_eq!(pair(shut, "314159", &phone()), Err(Trouble::Unreached));
    assert_eq!(install(shut, &phone(), &app(&apk(190)), GO_ON), Err(Trouble::Unreached));

    struct Locked;
    impl Key for Locked {
        fn certificate(&self) -> Vec<u8> {
            TestKey::phone().certificate()
        }
        fn line(&self) -> Vec<u8> {
            TestKey::phone().line()
        }
        fn sign(&self, _: &[u8]) -> Option<Vec<u8>> {
            None
        }
    }
    let locked: Arc<dyn Key> = Arc::new(Locked);
    let w = MadeUpWatch::start(Way::default());
    assert_eq!(pair(w.pairing, "314159", &locked), Err(Trouble::Key));
}

/// Something that speaks no adb: an old watch's plain port, or another service of the home.
#[test]
fn what_is_no_wireless_debugging() {
    use std::io::{Read, Write};
    let l = std::net::TcpListener::bind("127.0.0.1:0").unwrap();
    let there = l.local_addr().unwrap();
    thread::spawn(move || {
        for mut s in l.incoming().flatten() {
            let _ = s.read(&mut [0; 100]);
            let _ = s.write_all(b"HTTP/1.1 400 Bad Request\r\n\r\n");
        }
    });
    assert_eq!(
        install(there, &phone(), &app(&apk(190)), GO_ON),
        Err(Trouble::Cut("hello"))
    );
    assert_eq!(pair(there, "314159", &phone()), Err(Trouble::Cut("tls")));
}
