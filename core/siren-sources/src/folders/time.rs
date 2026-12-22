//! The few dates servers write, as ms since 1970.

/// Days since 1970 of a day of the Gregorian calendar; None when there is no such day.
pub(super) fn day(y: i64, m: i64, d: i64) -> Option<i64> {
    let leap = y % 4 == 0 && (y % 100 != 0 || y % 400 == 0);
    let long = match m {
        1 | 3 | 5 | 7 | 8 | 10 | 12 => 31,
        4 | 6 | 9 | 11 => 30,
        2 if leap => 29,
        2 => 28,
        _ => return None,
    };
    if !(1..=long).contains(&d) {
        return None;
    }
    // (years counted from March: the leap day is a year's last)
    let y = if m <= 2 { y - 1 } else { y };
    let era = y.div_euclid(400);
    let of_era = y.rem_euclid(400);
    let of_year = (153 * (m + if m > 2 { -3 } else { 9 }) + 2) / 5 + d - 1;
    Some(era * 146_097 + of_era * 365 + of_era / 4 - of_era / 100 + of_year - 719_468)
}

/// The year of a day since 1970.
pub(super) fn year(days: i64) -> i64 {
    let z = days + 719_468;
    let of_era = z.rem_euclid(146_097);
    let y = (of_era - of_era / 1460 + of_era / 36_524 - of_era / 146_096) / 365;
    let of_year = of_era - (365 * y + y / 4 - y / 100);
    let m = (5 * of_year + 2) / 153;
    y + z.div_euclid(146_097) * 400 + (m >= 10) as i64
}

pub(super) const DAY: i64 = 86_400_000;

/// ms since 1970; None when there is no such time.
pub(super) fn at(day: Option<i64>, h: i64, m: i64, s: i64) -> Option<i64> {
    let ok = (0..24).contains(&h) && (0..60).contains(&m) && (0..60).contains(&s);
    ok.then_some(day? * DAY + ((h * 60 + m) * 60 + s) * 1000)
}

pub(super) const MONTHS: [&str; 12] = [
    "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec",
];

/// "Tue, 22 Dec 2026 13:31:55 GMT".
pub(super) fn http(s: &str) -> Option<i64> {
    let s = s.trim();
    let s = s.split_once(',').map_or(s, |p| p.1);
    let mut p = s.split_ascii_whitespace();
    let d = p.next()?.parse().ok()?;
    let month = p.next()?;
    let m = MONTHS.iter().position(|n| n.eq_ignore_ascii_case(month))? as i64 + 1;
    let y = p.next()?.parse().ok()?;
    let mut t = p.next()?.split(':').map(|n| n.parse::<i64>());
    let (h, min) = (t.next()?.ok()?, t.next()?.ok()?);
    let sec = t.next().unwrap_or(Ok(0)).ok()?;
    let zone = p.next()?;
    let off = if zone == "GMT" {
        0
    } else {
        let (sign, digits) = zone.split_at_checked(1)?;
        let n: i64 = digits.parse().ok().filter(|_| digits.len() == 4)?;
        let off = (n / 100 * 60 + n % 100) * 60_000;
        match sign {
            "+" => off,
            "-" => -off,
            _ => return None,
        }
    };
    Some(at(day(y, m, d), h, min, sec)? - off)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn days_and_years() {
        assert_eq!(
            (day(1970, 1, 1), day(2000, 3, 1), day(2026, 12, 22)),
            (Some(0), Some(11_017), Some(20_809))
        );
        assert_eq!(
            (day(2026, 2, 29), day(2024, 2, 29), day(2026, 13, 1), day(2026, 1, 0)),
            (None, Some(19_782), None, None)
        );
        for d in [
            -800_000, -1, 0, 58, 59, 60, 364, 365, 11_016, 11_017, 20_809, 20_818, 20_819,
        ] {
            let y = year(d);
            assert!(day(y, 1, 1).unwrap() <= d && d < day(y + 1, 1, 1).unwrap(), "{d} {y}");
        }
        assert_eq!(http("Tue, 22 Dec 2026 13:31:55 GMT"), Some(20_809 * DAY + 48_715_000));
        assert_eq!(http(" 2 Jan 2026 00:00:00 +0900"), Some(20_455 * DAY - 9 * 3_600_000));
        assert_eq!((http("yesterday"), http("Tue, 32 Dec 2026 13:31:55 GMT")), (None, None));
    }
}
