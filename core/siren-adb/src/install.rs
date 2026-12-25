//! The connection to a paired watch and the one thing done with it: Siren's own app put on it, allowed to put a newer one in
//! its own place later, opened once, and wireless debugging switched off again. The commands below are all there are; there is no way to pass another.

use crate::tls::{self, Line};
use crate::wire::{self, CLSE, CNXN, MOST, Message, OKAY, OPEN, STLS, WRTE};
use crate::{ANSWER, Key, Trouble, dial};
use std::io::{self, Read};
use std::net::SocketAddr;
use std::sync::Arc;
use std::time::{Duration, Instant};

/// "true": this is a watch. (The phone's own wireless debugging, or a tablet's, answers the same way, and there the watch
/// app would take the place of the phone's: the two have one name and one key.)
const IS_WATCH: &str = "exec:cmd package has-feature android.hardware.type.watch";
/// The app's build there, among others whose names begin the same.
const VERSIONS: &str = "exec:cmd package list packages --show-versioncode ";
/// Then the app itself follows, that many bytes.
const INSTALL: &str = "exec:cmd package install -r -S ";
const UNINSTALL: &str = "exec:cmd package uninstall ";
/// The watch's "install unknown apps" for Siren alone: from here on it takes its updates from the phone over Bluetooth and
/// installs them itself (wear/, SelfUpdate), and wireless debugging is not needed again.
const ALLOW: (&str, &str) = ("exec:cmd appops set ", " REQUEST_INSTALL_PACKAGES allow");
/// (a new app has to be opened once before the phone can ask it anything)
const START: &str = "exec:am start -n ";
const SCREEN: &str = "/com.oneuibook.siren.next.wear.WatchActivity";
const WIRELESS_OFF: &str = "exec:settings put global adb_wifi_enabled 0";

/// How much of the app goes at once: each piece is answered, and is a step of what the phone shows.
const PIECE: usize = 64 << 10;
/// The watch looks through the whole app before it answers.
const INSTALLING: Duration = Duration::from_secs(180);
/// How often a wait looks whether it is still wanted.
const LOOK: Duration = Duration::from_millis(300);
const LONGEST_ANSWER: usize = 64 << 10;

pub struct App<'a> {
    /// Siren's package, the phone app's own.
    pub package: &'a str,
    pub build: i64,
    pub apk: &'a [u8],
    /// Take the Siren that is there away first (it was signed with another key). By the user's own tap only.
    pub anew: bool,
    /// Switch the watch's wireless debugging off at the end.
    pub switch_off: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Step {
    Connected,
    /// So many of the app's bytes are there.
    Sent(u64),
    /// All are; the watch installs it.
    Installing,
    Opening,
    SwitchingOff,
}

/// What came of it, all by the word of what answered: the app itself has the last one, over Bluetooth.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Done {
    /// The build that was there before.
    pub before: Option<i64>,
    pub opened: bool,
    /// The connection went away after wireless debugging was switched off.
    pub switched_off: bool,
}

/// Puts `app` on the watch at `to`, which has to know `key`. `told` hears of each step and says whether to go on.
pub fn install(
    to: SocketAddr,
    key: &Arc<dyn Key>,
    app: &App,
    told: &dyn Fn(Option<Step>) -> bool,
) -> Result<Done, Trouble> {
    if !named(app.package) || app.apk.is_empty() {
        return Err(Trouble::Refused("not an app".into()));
    }
    let mut watch = Watch::connect(to, key, told)?;
    watch.step(Step::Connected)?;
    if watch.ask(IS_WATCH)?.trim() != "true" {
        return Err(Trouble::NotAWatch);
    }
    let before = watch.build(app.package)?;
    if let Some(there) = before.filter(|b| *b > app.build && !app.anew) {
        return Err(Trouble::Newer(there));
    }
    if app.anew && before.is_some() {
        done(&watch.ask(&format!("{UNINSTALL}{}", app.package))?)?;
    }
    let command = format!("{INSTALL}{}", app.apk.len());
    done(&watch.run(&command, app.apk, INSTALLING)?).map_err(|e| match e {
        Trouble::Refused(r) if r.contains("INSTALL_FAILED_UPDATE_INCOMPATIBLE") => Trouble::OtherKey,
        Trouble::Refused(r) if r.contains("INSTALL_FAILED_VERSION_DOWNGRADE") => Trouble::Newer(before.unwrap_or(0)),
        e => e,
    })?;
    if watch.build(app.package)? != Some(app.build) {
        return Err(Trouble::Refused("another build is there".into()));
    }

    // (it is there now: whatever fails from here on is no failure of it. A watch that does not allow it says so itself when
    // an update comes)
    let _ = watch.ask(&format!("{}{}{}", ALLOW.0, app.package, ALLOW.1));
    watch.step(Step::Opening)?;
    let opened = watch
        .ask(&format!("{START}{}{SCREEN}", app.package))
        .is_ok_and(|a| a.starts_with("Starting") && !a.contains("Error"));
    let mut switched_off = false;
    if app.switch_off {
        watch.step(Step::SwitchingOff)?;
        switched_off = watch.switch_off();
    }
    Ok(Done {
        before,
        opened,
        switched_off,
    })
}

/// A package's name, and nothing a shell would read as more than a word.
fn named(package: &str) -> bool {
    !package.is_empty()
        && package
            .bytes()
            .all(|b| matches!(b, b'a'..=b'z' | b'0'..=b'9' | b'_' | b'.'))
}

/// The package manager's own word for it.
fn done(answer: &str) -> Result<(), Trouble> {
    let answer = answer.trim();
    match answer.lines().any(|l| l.trim() == "Success") {
        true => Ok(()),
        false => {
            let why = answer.split_once('[').map_or(answer, |(_, r)| r.trim_end_matches(']'));
            Err(Trouble::Refused(why.chars().take(200).collect()))
        }
    }
}

/// The connection, its TLS done and the watch's hello come.
struct Watch<'a> {
    line: Line,
    told: &'a dyn Fn(Option<Step>) -> bool,
    /// The most a message to it may hold.
    most: usize,
    /// The last command's number.
    id: u32,
}

impl<'a> Watch<'a> {
    fn connect(to: SocketAddr, key: &Arc<dyn Key>, told: &'a dyn Fn(Option<Step>) -> bool) -> Result<Self, Trouble> {
        let mut plain = dial(to)?;
        let hello = |_: io::Error| Trouble::Cut("hello");
        Message::new(CNXN, wire::VERSION, MOST as u32, &b"host::features=cmd"[..])
            .write(&mut plain)
            .map_err(hello)?;
        // (anything but the step to TLS is the old way without it, and not taken)
        if Message::read(&mut plain).map_err(hello)?.what != STLS {
            return Err(Trouble::Cut("hello"));
        }
        Message::new(STLS, wire::STLS_VERSION, 0, vec![])
            .write(&mut plain)
            .map_err(hello)?;
        let line = tls::secure(plain, key)?;
        line.sock.set_read_timeout(Some(LOOK)).map_err(hello)?;
        let mut watch = Self {
            line,
            told,
            most: PIECE,
            id: 0,
        };
        // (a key it does not know: it says so, or just hangs up, once it has seen the certificate)
        let hello = watch.next(ANSWER).map_err(|e| match e.kind() {
            io::ErrorKind::Interrupted => Trouble::Left,
            io::ErrorKind::TimedOut => Trouble::Cut("hello"),
            _ if tls::disowned(&e) || hung_up(&e) => Trouble::Unknown,
            _ => Trouble::Cut("hello"),
        })?;
        if hello.what != CNXN {
            return Err(Trouble::Cut("hello"));
        }
        watch.most = PIECE.min(hello.b as usize).max(1);
        Ok(watch)
    }

    fn step(&self, s: Step) -> Result<(), Trouble> {
        if (self.told)(Some(s)) {
            Ok(())
        } else {
            Err(Trouble::Left)
        }
    }

    /// The next message, waited for as long as `patience`. Interrupted: no longer wanted.
    fn next(&mut self, patience: Duration) -> io::Result<Message> {
        struct Patient<'b, 'a>(&'b mut Watch<'a>, Instant);
        impl Read for Patient<'_, '_> {
            fn read(&mut self, buf: &mut [u8]) -> io::Result<usize> {
                loop {
                    match self.0.line.read(buf) {
                        Err(e) if matches!(e.kind(), io::ErrorKind::WouldBlock | io::ErrorKind::TimedOut) => {
                            if !(self.0.told)(None) {
                                return Err(io::Error::other(NoLonger));
                            }
                            if Instant::now() > self.1 {
                                return Err(io::ErrorKind::TimedOut.into());
                            }
                        }
                        r => return r,
                    }
                }
            }
        }
        Message::read(&mut Patient(self, Instant::now() + patience)).map_err(|e| {
            if e.get_ref().is_some_and(|e| e.is::<NoLonger>()) {
                io::ErrorKind::Interrupted.into()
            } else {
                e
            }
        })
    }

    fn ask(&mut self, command: &str) -> Result<String, Trouble> {
        self.run(command, &[], ANSWER * 2)
    }

    /// Runs `command`, gives it `body` to read, and waits for all it has to say.
    fn run(&mut self, command: &str, body: &[u8], patience: Duration) -> Result<String, Trouble> {
        self.id += 1;
        let id = self.id;
        let cut = |e: io::Error| {
            if e.kind() == io::ErrorKind::Interrupted {
                Trouble::Left
            } else {
                Trouble::Cut("command")
            }
        };
        Message::new(OPEN, id, 0, format!("{command}\0"))
            .write(&mut self.line)
            .map_err(cut)?;
        let mut answer = Vec::new();
        let mut pieces = body.chunks(self.most);
        let mut sent = 0;
        // (how far [told] knows; the watch says OKAY many times over)
        let (mut known, mut all) = (0, body.is_empty());
        loop {
            // (between two pieces a short wait, after the last one the command's own time)
            let wait = if sent < body.len() { ANSWER * 2 } else { patience };
            let m = self.next(wait).map_err(cut)?;
            if m.b != id {
                continue;
            }
            match m.what {
                // (the command runs, or has the last piece: now the next)
                OKAY => {
                    if sent > known {
                        known = sent;
                        self.step(Step::Sent(sent as u64))?;
                    }
                    if let Some(piece) = pieces.next() {
                        Message::new(WRTE, id, m.a, piece).write(&mut self.line).map_err(cut)?;
                        sent += piece.len();
                    } else if !all {
                        all = true;
                        self.step(Step::Installing)?;
                    }
                }
                WRTE => {
                    if answer.len() < LONGEST_ANSWER {
                        answer.extend(&m.body);
                    }
                    Message::new(OKAY, id, m.a, vec![]).write(&mut self.line).map_err(cut)?;
                }
                CLSE => {
                    // (said back; that it does not arrive any more changes nothing)
                    let _ = Message::new(CLSE, id, m.a, vec![]).write(&mut self.line);
                    return Ok(String::from_utf8_lossy(&answer).into_owned());
                }
                _ => return Err(Trouble::Cut("command")),
            }
        }
    }

    /// The build of `package` on the watch.
    fn build(&mut self, package: &str) -> Result<Option<i64>, Trouble> {
        let list = self.ask(&format!("{VERSIONS}{package}"))?;
        Ok(build_in(&list, package))
    }

    /// True once the watch has let go of the connection.
    fn switch_off(mut self) -> bool {
        let _ = self.ask(WIRELESS_OFF);
        let until = Instant::now() + ANSWER;
        loop {
            match self.next(ANSWER) {
                Err(e) if e.kind() == io::ErrorKind::Interrupted => return false,
                Err(e) if e.kind() == io::ErrorKind::TimedOut => return false,
                Err(_) => return true,
                Ok(_) if Instant::now() > until => return false,
                Ok(_) => {}
            }
        }
    }
}

/// "package:<name> versionCode:<n>", a line for each.
fn build_in(list: &str, package: &str) -> Option<i64> {
    list.lines().find_map(|l| {
        let (name, build) = l.trim().strip_prefix("package:")?.split_once(" versionCode:")?;
        (name == package).then(|| build.trim().parse().ok())?
    })
}

fn hung_up(e: &io::Error) -> bool {
    use io::ErrorKind::*;
    matches!(
        e.kind(),
        UnexpectedEof | ConnectionReset | ConnectionAborted | BrokenPipe
    )
}

#[derive(Debug)]
struct NoLonger;

impl std::fmt::Display for NoLonger {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.write_str("no longer wanted")
    }
}

impl std::error::Error for NoLonger {}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_package_name_is_no_command() {
        assert!(named("io.github.ihaival.siren.next"));
        for no in ["", "a b", "a;reboot", "a$(b)", "a/b", "A.b", "a\nb", "a'b", "-a"] {
            assert!(!named(no), "{no}");
        }
    }

    #[test]
    fn the_build_is_the_very_packages() {
        let list =
            "package:io.github.ihaival.siren.next versionCode:190\npackage:io.github.ihaival.siren versionCode:172\n";
        assert_eq!(build_in(list, "io.github.ihaival.siren"), Some(172));
        assert_eq!(build_in(list, "io.github.ihaival.siren.next"), Some(190));
        assert_eq!(build_in(list, "io.github.ihaival"), None);
        assert_eq!(build_in("", "io.github.ihaival.siren"), None);
    }

    #[test]
    fn the_package_managers_word() {
        assert_eq!(done("Success\n"), Ok(()));
        assert_eq!(
            done("Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE: no room]\n"),
            Err(Trouble::Refused("INSTALL_FAILED_INSUFFICIENT_STORAGE: no room".into()))
        );
        assert_eq!(done(""), Err(Trouble::Refused(String::new())));
        assert!(done("cmd: Can't find service: package").is_err());
    }
}
