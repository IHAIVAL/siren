//! Tags of old Korean files. Before UTF-16 came to ID3 they were written in the system's own letters (EUC-KR) and marked
//! as Latin-1, so a reader that goes by the mark shows "¾ÆÀÌÀ¯". The phone's own reader knows them again; so does this.

/// KS X 1001: 94 rows of 94 characters, "." where there is none (Python's "euc-kr").
const ROWS: &str = include_str!("ks_x_1001.txt");

/// `s`, read again as Korean when it can only be that: its bytes above ASCII come in pairs, all of them characters of
/// KS X 1001, at least one a Hangul syllable. ("Beyoncé", "Motörhead": not in pairs.)
pub fn mended(s: String) -> String {
    match korean(&s) {
        Some(k) => k,
        None => s,
    }
}

fn korean(s: &str) -> Option<String> {
    if s.is_ascii() {
        return None;
    }
    let mut out = String::with_capacity(s.len());
    let mut hangul = false;
    let mut chars = s.chars();
    while let Some(c) = chars.next() {
        if c.is_ascii() {
            out.push(c);
            continue;
        }
        let place = |c: char| (c as u32).checked_sub(0xa1).filter(|n| *n < 94).map(|n| n as usize);
        let (row, col) = (place(c)?, place(chars.next()?)?);
        let k = ROWS.lines().nth(row)?.chars().nth(col).filter(|k| *k != '.')?;
        hangul |= siren_text::is_hangul(k);
        out.push(k);
    }
    hangul.then_some(out)
}

#[cfg(test)]
mod tests {
    use super::mended;

    /// As a reader that takes the bytes for Latin-1 hands them over.
    fn latin(bytes: &[u8]) -> String {
        bytes.iter().map(|b| *b as char).collect()
    }

    #[test]
    fn korean_marked_as_latin_is_read_again() {
        // "아이유 - 좋은 날" and "李文世 이문세", by Python's "euc-kr"
        let iu = b"\xbe\xc6\xc0\xcc\xc0\xaf - \xc1\xc1\xc0\xba \xb3\xaf";
        assert_eq!(mended(latin(iu)), "아이유 - 좋은 날");
        let lee = b"\xd7\xdd\xd9\xfe\xe1\xa6 \xc0\xcc\xb9\xae\xbc\xbc";
        assert_eq!(mended(latin(lee)), "李文世 이문세");
    }

    #[test]
    fn everything_else_stays() {
        for s in [
            "Beyoncé",
            "Motörhead",
            "Sigur Rós",
            "Ænima",
            "아이유",
            "宇多田ヒカル",
            "À la Carte",
            "AC/DC",
            "",
        ] {
            assert_eq!(mended(s.to_owned()), s);
        }
    }
}
