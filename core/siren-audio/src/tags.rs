//! A song's own ReplayGain values: ID3v2 TXXX frames (also UTF-16), Vorbis comments, APEv2 items, MP4 "----" atoms, and
//! Opus' R128 gains. The words are looked for in the file's bytes, whatever the format, so the start and the end
//! of a file are enough.

#[derive(Debug, Clone, Copy, Default, PartialEq)]
pub struct Tags {
    pub track_gain: Option<f32>,
    pub track_peak: Option<f32>,
    pub album_gain: Option<f32>,
    pub album_peak: Option<f32>,
}

impl Tags {
    pub fn is_empty(&self) -> bool {
        self.track_gain.is_none() && self.album_gain.is_none()
    }
}

/// The values found in a part of an audio file.
pub fn parse(bytes: &[u8]) -> Tags {
    let raw = upper(bytes);
    // (UTF-16 text reads as ASCII once the zero bytes are gone)
    let packed: Vec<u8> = raw.iter().copied().filter(|b| *b != 0).collect();
    let find = |key: &str| value(&raw, key.as_bytes()).or_else(|| value(&packed, key.as_bytes()));
    // (R128: in 1/256 dB from -23 LUFS; ReplayGain's -18 LUFS is 5 dB louder)
    let gain = |key: &str, r128: &str| {
        find(key)
            .or_else(|| find(r128).map(|v| v / 256.0 + 5.0))
            .filter(|g| (-60.0..=30.0).contains(g))
    };
    let peak = |key: &str| find(key).filter(|p| *p > 0.0 && *p < 10.0);
    Tags {
        track_gain: gain("REPLAYGAIN_TRACK_GAIN", "R128_TRACK_GAIN"),
        track_peak: peak("REPLAYGAIN_TRACK_PEAK"),
        album_gain: gain("REPLAYGAIN_ALBUM_GAIN", "R128_ALBUM_GAIN"),
        album_peak: peak("REPLAYGAIN_ALBUM_PEAK"),
    }
}

/// The bytes as Latin-1 letters in capitals; ß becomes two.
fn upper(b: &[u8]) -> Vec<u8> {
    let mut out = Vec::with_capacity(b.len());
    for &c in b {
        match c {
            0xDF => out.extend(b"SS"),
            0xE0..=0xF6 | 0xF8..=0xFE => out.push(c - 0x20),
            c => out.push(c.to_ascii_uppercase()),
        }
    }
    out
}

fn find(s: &[u8], what: &[u8], from: usize) -> Option<usize> {
    let first = what[0];
    let mut at = from;
    while let Some(i) = s.get(at..)?.iter().position(|b| *b == first) {
        at += i;
        if s[at..].starts_with(what) {
            return Some(at);
        }
        at += 1;
    }
    None
}

/// The number written after `key`, its value in any of the tag formats.
fn value(s: &[u8], key: &[u8]) -> Option<f32> {
    let mut from = 0;
    loop {
        from = find(s, key, from)? + key.len();
        let mut w = &s[from..s.len().min(from + 48)];
        // MP4: the value sits in the "data" atom after the name, past its type and locale words
        if let Some(d) = find(w, b"DATA", 0).filter(|d| *d <= 16) {
            w = &w[d + 4..];
        }
        if let Some(n) = number(w) {
            return Some(n);
        }
    }
}

/// The number at the start of `w`, after at most 12 characters that are not a part of one.
fn number(w: &[u8]) -> Option<f32> {
    let skip = w
        .iter()
        .position(|b| b.is_ascii_digit() || b"+-.".contains(b))
        .filter(|i| *i <= 12)?;
    let w = &w[skip..];
    let digits = |from: usize| w[from..].iter().take_while(|b| b.is_ascii_digit()).count();
    let sign = usize::from(b"+-".contains(&w[0]));
    let whole = digits(sign);
    if whole == 0 {
        return None;
    }
    let mut end = sign + whole;
    if w.get(end).is_some_and(|b| b".,".contains(b)) && digits(end + 1) > 0 {
        end += 1 + digits(end + 1);
    }
    std::str::from_utf8(&w[..end]).ok()?.replace(',', ".").parse().ok()
}
