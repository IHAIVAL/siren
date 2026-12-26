//! An FTP server on this machine, as far as the reader uses one: MLSD, RETR with REST, EPSV.

use super::nas::Nas;
use std::io::{BufRead, BufReader, Read, Write};
use std::net::{TcpListener, TcpStream};
use std::sync::Arc;
use std::sync::atomic::Ordering::SeqCst;

pub fn serve(nas: &Arc<Nas>, control: TcpStream) -> std::io::Result<()> {
    let mut say = control.try_clone()?;
    let mut lines = BufReader::new(control);
    let (mut signed, mut dir, mut rest) = (false, String::new(), 0);
    let mut data: Option<TcpListener> = None;
    write!(say, "220 hello\r\n")?;
    loop {
        let mut line = String::new();
        if lines.read_line(&mut line)? == 0 {
            return Ok(());
        }
        let line = line.trim_end();
        let (word, arg) = line.split_once(' ').unwrap_or((line, ""));
        if !signed && !matches!(word, "USER" | "PASS") {
            write!(say, "530 sign in\r\n")?;
            continue;
        }
        match word {
            "USER" => write!(say, "331 and the password\r\n")?,
            "PASS" if nas.crowded.load(SeqCst) => {
                write!(
                    say,
                    "530 Sorry, the maximum number of allowed clients (3) are already connected.\r\n"
                )?;
            }
            "PASS" => {
                signed = nas.sign_in(arg);
                write!(say, "{}\r\n", if signed { "230 in" } else { "530 Login incorrect." })?;
            }
            "FEAT" => write!(say, "211-has\r\n MLST type*;size*;modify*;\r\n UTF8\r\n211 end\r\n")?,
            "PWD" => write!(say, "257 \"/\"\r\n")?,
            "CWD" => {
                let to = arg.trim_matches('/').to_owned();
                nas.asked_for(&to);
                if nas.shuts(&to) {
                    write!(say, "421 Timeout.\r\n")?;
                    return Ok(());
                }
                if nas.has_dir(&to) {
                    dir = to;
                    write!(say, "250 there\r\n")?;
                } else {
                    write!(say, "550 no such folder\r\n")?;
                }
            }
            "EPSV" => {
                let l = TcpListener::bind("127.0.0.1:0")?;
                write!(say, "229 come (|||{}|)\r\n", l.local_addr()?.port())?;
                data = Some(l);
            }
            "REST" => {
                rest = arg.parse().unwrap_or(0);
                write!(say, "350 from there\r\n")?;
            }
            "MLSD" => {
                let mut to = data.take().unwrap().accept()?.0;
                write!(say, "150 here it is\r\n")?;
                for (name, size) in nas.list(&dir) {
                    match size {
                        Some(n) => write!(to, "type=file;size={n};modify=20250101000000; {name}\r\n")?,
                        None => write!(to, "type=dir;modify=20250101000000; {name}\r\n")?,
                    }
                }
                drop(to);
                write!(say, "226 done\r\n")?;
            }
            "RETR" => {
                let door = data.take().unwrap();
                let from = std::mem::take(&mut rest);
                match nas.file(arg.trim_matches('/')) {
                    Some(b) => {
                        nas.reads.fetch_add(1, SeqCst);
                        let mut to = door.accept()?.0;
                        write!(say, "150 here it is\r\n")?;
                        let whole = to.write_all(&b[from.min(b.len())..]).is_ok();
                        drop(to);
                        write!(say, "{}\r\n", if whole { "226 done" } else { "426 left" })?;
                    }
                    None => write!(say, "550 no such file\r\n")?,
                }
            }
            _ => write!(say, "200 fine\r\n")?,
        }
    }
}

/// Reads until the other side has closed.
pub fn drain(mut s: TcpStream) {
    let _ = s.read_to_end(&mut Vec::new());
}
