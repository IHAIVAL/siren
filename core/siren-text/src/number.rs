//! Numbers as Java reads, rounds and writes them.

use crate::digit;

/// Java's `Long.parseLong`: an optional sign and digits of any script; None when it is none or too large.
pub fn long(s: &str) -> Option<i64> {
    let (minus, digits) = match s.strip_prefix('-') {
        Some(r) => (true, r),
        None => (false, s.strip_prefix('+').unwrap_or(s)),
    };
    if digits.is_empty() {
        return None;
    }
    // (counted below zero, so that the smallest number fits)
    let mut n = 0i64;
    for c in digits.chars() {
        n = n.checked_mul(10)?.checked_sub(digit(c)? as i64)?;
    }
    if minus { Some(n) } else { n.checked_neg() }
}

/// Java's `Double.parseDouble`: spaces around it and a last `d` or `f` are taken, Rust's `inf` is not.
pub fn double(s: &str) -> Option<f64> {
    let s = s.trim_matches(|c| c <= ' ');
    let (sign, body) = match s.as_bytes().first()? {
        b'-' => (-1.0, &s[1..]),
        b'+' => (1.0, &s[1..]),
        _ => (1.0, s),
    };
    match body {
        "NaN" => return Some(f64::NAN),
        "Infinity" => return Some(sign * f64::INFINITY),
        _ => {}
    }
    let body = body.strip_suffix(['d', 'D', 'f', 'F']).unwrap_or(body);
    if !body.bytes().next()?.is_ascii_digit() && !body.starts_with('.')
        || !body
            .bytes()
            .all(|b| matches!(b, b'0'..=b'9' | b'.' | b'e' | b'E' | b'+' | b'-'))
    {
        return None;
    }
    body.parse::<f64>().ok().map(|v| sign * v)
}

/// Java's `Math.round`: halves go up; NaN is 0, what does not fit is the nearest that does.
pub fn round(x: f64) -> i64 {
    let f = x.floor();
    (if x - f >= 0.5 { f + 1.0 } else { f }) as i64
}

/// Java's `Double.toString`.
pub fn double_text(v: f64) -> String {
    if v.is_nan() {
        return "NaN".into();
    }
    if v.is_infinite() {
        return if v > 0.0 { "Infinity" } else { "-Infinity" }.into();
    }
    let a = v.abs();
    if a == 0.0 || (1e-3..1e7).contains(&a) {
        return format!("{v:?}");
    }
    let s = format!("{v:e}");
    let (m, e) = s.split_once('e').unwrap_or((&s, "0"));
    if m.contains('.') {
        format!("{m}E{e}")
    } else {
        format!("{m}.0E{e}")
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn longs() {
        assert_eq!(
            [long("12"), long("-3"), long("+4"), long("０１"), long("")],
            [Some(12), Some(-3), Some(4), Some(1), None]
        );
        assert_eq!(
            [long("9223372036854775807"), long("9223372036854775808")],
            [Some(i64::MAX), None]
        );
        assert_eq!(long("-9223372036854775808"), Some(i64::MIN));
    }

    #[test]
    fn doubles() {
        assert_eq!(
            [
                double(" 1.5 "),
                double("1d"),
                double("-.5"),
                double("1e3"),
                double("5.")
            ],
            [Some(1.5), Some(1.0), Some(-0.5), Some(1000.0), Some(5.0)]
        );
        assert_eq!(
            [double("inf"), double(""), double("1,5"), double("--1"), double("abc")],
            [None; 5]
        );
        assert_eq!(double("-Infinity"), Some(f64::NEG_INFINITY));
    }

    #[test]
    fn rounding_and_writing() {
        assert_eq!(
            [
                round(2.5),
                round(-2.5),
                round(0.49999999999999994),
                round(f64::NAN),
                round(1e300)
            ],
            [3, -2, 0, 0, i64::MAX]
        );
        assert_eq!(
            [1.0, 0.1, 1e7, 1.25e-5].map(double_text),
            ["1.0", "0.1", "1.0E7", "1.25E-5"]
        );
    }
}
