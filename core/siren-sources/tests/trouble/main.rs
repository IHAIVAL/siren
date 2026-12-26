//! Music servers in trouble for a while (the audit of 12-25, group 6): a disk that is not there yet, a connection closed for
//! being quiet, a server that is away while its covers are shown, a password changed on the server. All against servers on
//! this machine.

mod app;
mod dav;
mod ftp;
mod nas;
mod others;

use app::{HOUR, ID, Phone};
use nas::{Nas, Way};
use std::sync::Arc;
use std::sync::atomic::Ordering::SeqCst;

const ALL: [Way; 3] = [Way::Ftp, Way::Basic, Way::Digest];

/// SRCB-5: the folder is there and nothing is in it, as when the disk with the music did not come up yet.
#[test]
fn a_disk_that_is_away_takes_no_songs_with_it() {
    for way in [Way::Ftp, Way::Basic] {
        let nas = Nas::new(way);
        let mut p = Phone::with(&nas);
        let one = p.net("LP1");
        // (picked to stay, still to be copied)
        p.app.full.store(true, SeqCst);
        p.music.keep_songs(std::slice::from_ref(&one), true);
        let disk = nas.empty("Music");
        p.music.scan(ID, false);
        assert_eq!(p.titles().len(), 3);
        assert_eq!(p.error().as_deref(), Some("emptied"));
        assert!(p.wants(&one));
        // the app is opened again with the disk still away, and then with it back: seen at once, not a day later
        p.restart(HOUR);
        assert_eq!((p.titles().len(), p.error().as_deref()), (3, Some("emptied")));
        assert!(p.wants(&one));
        nas.disk_back(disk);
        nas.put("Music/Band/LP4/04 - New.mp3", &[4; 3000]);
        p.restart(HOUR);
        assert_eq!((p.titles().len(), p.error()), (4, None));
        assert!(p.wants(&one));
        assert_eq!(p.net("LP1"), one);
    }
}

/// Songs that were taken off the server go as before.
#[test]
fn songs_that_are_really_gone_still_go() {
    let nas = Nas::new(Way::Ftp);
    let p = Phone::with(&nas);
    // some of them: at once
    let all = nas.empty("Music/Band/LP2");
    p.music.scan(ID, false);
    assert_eq!((p.titles().len(), p.error()), (2, None));
    nas.disk_back(all);
    p.music.scan(ID, false);
    assert_eq!(p.titles().len(), 3);
    // all of them: once the user scans again after being told
    let all = nas.empty("Music");
    p.music.scan(ID, true);
    assert_eq!((p.titles().len(), p.error().as_deref()), (3, Some("emptied")));
    p.music.scan(ID, true);
    assert_eq!((p.titles().len(), p.error()), (0, None));
    // or once they have been away for a day
    nas.disk_back(all);
    p.music.scan(ID, false);
    assert_eq!(p.titles().len(), 3);
    nas.empty("Music");
    p.music.scan(ID, false);
    p.pass(23 * HOUR);
    p.music.scan(ID, false);
    assert_eq!(p.titles().len(), 3);
    p.pass(2 * HOUR);
    p.music.scan(ID, false);
    assert_eq!((p.titles().len(), p.error()), (0, None));
}

/// SRCB-1: "421 Timeout" is the end of a connection, not the answer to what was asked next.
#[test]
fn a_connection_closed_for_being_quiet_is_made_again() {
    let nas = Nas::new(Way::Ftp);
    let p = Phone::with(&nas);
    nas.time_out();
    p.music.scan(ID, true);
    assert_eq!((p.error(), p.titles().len()), (None, 3));
    nas.time_out();
    assert!(p.plays(&p.net("LP2")));
}

#[test]
fn a_connection_closed_in_the_middle_of_a_scan_loses_no_folder() {
    let nas = Nas::new(Way::Ftp);
    let p = Phone::with(&nas);
    nas.shut_at("Music/Band/LP2");
    p.music.scan(ID, true);
    assert_eq!((p.error(), p.titles().len()), (None, 3));
}

#[test]
fn a_folder_that_is_not_there_is_still_said() {
    for way in ALL {
        let nas = Nas::new(way);
        let p = Phone::with(&nas);
        let mut s = nas.server();
        s.folders = vec!["Musik".into()];
        assert_eq!(p.music.failure(&s, Some("old")).unwrap().kind.word(), "no_folder");
    }
}

/// SRCB-2: a cover asked for while the server is away comes once it is back, without a scan in between.
#[test]
fn a_cover_comes_when_the_server_is_back() {
    for way in [Way::Ftp, Way::Basic] {
        let nas = Nas::new(way);
        let p = Phone::with(&nas);
        let art = p.art("LP1");
        nas.off();
        assert!(!p.music.make_art(&art));
        nas.on();
        p.pass(31_000);
        p.music.check(false);
        assert!(p.music.make_art(&art) && art.exists());

        // (it answers and hangs up)
        std::fs::remove_file(&art).unwrap();
        nas.hang_up(true);
        assert!(!p.music.make_art(&art));
        nas.hang_up(false);
        assert!(p.music.make_art(&art) && art.exists());
    }
}

/// An album that has none is asked about once.
#[test]
fn an_album_without_a_cover_is_not_asked_again() {
    for way in [Way::Ftp, Way::Basic] {
        let nas = Nas::new(way);
        let p = Phone::with(&nas);
        let art = p.art("LP2");
        assert!(!p.music.make_art(&art));
        let reads = nas.reads.load(SeqCst);
        assert!(!p.music.make_art(&art));
        assert_eq!(nas.reads.load(SeqCst), reads);
    }
}

/// "모바일 데이터에서도 재생" is off: no server is asked for a cover there.
#[test]
fn covers_leave_mobile_data_alone() {
    let nas = Nas::new(Way::Ftp);
    let p = Phone::with(&nas);
    p.music.on_network(Some("wifi".into()), true);
    let art = p.art("LP1");
    p.music.on_network(Some("cell".into()), false);
    std::thread::sleep(std::time::Duration::from_millis(100));
    let had = nas.connects.load(SeqCst);
    assert!(!p.music.make_art(&art));
    assert_eq!(nas.connects.load(SeqCst), had);
    p.music.on_network(Some("wifi".into()), true);
    assert!(p.music.make_art(&art));
}

/// SRCB-4: the password was changed on the server. The old one is not sent over and over (many a NAS locks out who does),
/// and the new one works at once.
#[test]
fn a_password_the_server_refused_is_not_sent_again() {
    for (way, most) in [(Way::Ftp, 1), (Way::Basic, 2), (Way::Digest, 3)] {
        let nas = Nas::new(way);
        let p = Phone::with(&nas);
        let (one, two, art) = (p.net("LP1"), p.net("LP2"), p.art("LP1"));
        nas.change_password("new");
        p.music.playing(Some(&one), Some(&two), &[]);
        assert!(!p.plays(&one));
        let first = nas.turned_away();
        assert!((1..=most).contains(&first), "{first} at first");
        assert_eq!(p.error().as_deref(), Some("sign_in"));
        for _ in 0..3 {
            p.pass(31_000);
            p.music.check(false);
            p.music.make_art(&art);
            p.music.words(&one);
            p.music.part(&one, 0, 100);
            p.music.scan(ID, false);
            assert!(!p.plays(&two));
        }
        p.music.on_network(Some("other wifi".into()), true);
        assert_eq!(nas.turned_away(), first);
        assert_eq!((p.titles().len(), p.error().as_deref()), (3, Some("sign_in")));
        // the user scans by hand: tried again, once
        p.music.scan(ID, true);
        assert_eq!(nas.turned_away(), first + 1);
        assert_eq!(p.error().as_deref(), Some("sign_in"));

        nas.refused.store(0, SeqCst);
        assert!(p.music.save(&nas.server(), Some("new")));
        assert_eq!((p.titles().len(), p.error()), (3, None));
        assert!(p.plays(&two) && p.music.make_art(&art));
        assert_eq!(nas.turned_away(), 0);
        // (what was to be copied goes on by itself)
        nas.off();
        assert!(p.plays(&one));
    }
}

/// The app starts with a password that is no longer right, and several readers want the server at the same moment.
#[test]
fn readers_that_come_together_send_a_wrong_password_once() {
    for way in ALL {
        let nas = Nas::new(way);
        let mut p = Phone::with(&nas);
        let nets = ["LP1", "LP2", "LP3"].map(|a| p.net(a));
        nas.change_password("new");
        p.restart(1000);
        let music = &p.music;
        std::thread::scope(|t| {
            for n in nets.iter().chain(&nets) {
                t.spawn(move || {
                    let s = music.song(n);
                    assert!(s.is_none_or(|s| s.read(0, &mut [0; 10]).is_err()));
                });
            }
        });
        assert_eq!(nas.turned_away(), 1);
    }
}

/// A folder of the server that is not for this account is no wrong password: the rest goes on.
#[test]
fn a_folder_closed_to_the_account_closes_nothing_else() {
    for way in [Way::Basic, Way::Digest] {
        let nas = Nas::new(way);
        let p = Phone::with(&nas);
        nas.close_to_me("Music/Band/LP2");
        for _ in 0..2 {
            p.music.scan(ID, false);
            assert_eq!((p.titles().len(), p.error()), (2, None));
        }
        assert!(p.plays(&p.net("LP3")));
    }
}

/// Six readers at once with the right password: nobody is turned away or kept waiting for good.
#[test]
fn the_right_password_lets_everybody_in() {
    for way in ALL {
        let nas = Nas::new(way);
        let mut p = Phone::with(&nas);
        let nets = ["LP1", "LP2", "LP3"].map(|a| p.net(a));
        p.restart(1000);
        let p = Arc::new(p);
        std::thread::scope(|t| {
            for n in nets.iter().chain(&nets) {
                let p = p.clone();
                t.spawn(move || assert!(p.plays(n)));
            }
        });
        assert_eq!(nas.turned_away(), 0);
    }
}

/// The password is changed while the server is scanned: the folders not seen yet are not taken for closed.
#[test]
fn a_password_changed_in_the_middle_of_a_scan_loses_nothing() {
    for way in ALL {
        let nas = Nas::new(way);
        let p = Phone::with(&nas);
        nas.change_password_at("Music/Band/LP3");
        if way == Way::Ftp {
            nas.shut_at("Music/Band/LP3");
        }
        p.music.scan(ID, false);
        assert_eq!((p.titles().len(), p.error().as_deref()), (3, Some("sign_in")));
        assert!(p.music.save(&nas.server(), Some("new")));
        assert_eq!((p.titles().len(), p.error()), (3, None));
    }
}

/// A server that is full for a moment did not refuse the password: it is asked again without the user.
#[test]
fn a_server_with_no_room_is_asked_again() {
    let nas = Nas::new(Way::Ftp);
    let p = Phone::with(&nas);
    let one = p.net("LP1");
    nas.cut();
    nas.crowded.store(true, SeqCst);
    assert!(!p.plays(&one));
    nas.crowded.store(false, SeqCst);
    assert!(p.plays(&one));
}
