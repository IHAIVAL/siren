//! org.json as Android has it: a lenient reader (single quotes, names without quotes, comments, `=` for `:`), and values
//! that turn into the type asked for (a number written as a text is a number; JSON's null read as a text is "null").

use crate::number::{double, double_text, long};

#[derive(Clone, Debug, PartialEq)]
pub enum Value {
    Null,
    Bool(bool),
    Long(i64),
    Double(f64),
    Text(String),
    Array(Vec<Value>),
    /// The names in their order; a name read again takes the later value.
    Object(Vec<(String, Value)>),
}

/// Not JSON, even leniently.
#[derive(Debug, PartialEq)]
pub struct NotJson;

type Read<T> = Result<T, NotJson>;

/// The first value of [s] (org.json's `JSONTokener(s).nextValue()`: what comes after it is not looked at).
pub fn read(s: &str) -> Read<Value> {
    Reader {
        s: s.strip_prefix('\u{feff}').unwrap_or(s).chars().collect(),
        at: 0,
        deep: 0,
    }
    .value()
}

/// [s] as an object (`JSONObject(s)`).
pub fn object(s: &str) -> Read<Value> {
    read(s).and_then(|v| {
        if matches!(v, Value::Object(_)) {
            Ok(v)
        } else {
            Err(NotJson)
        }
    })
}

impl Value {
    pub fn get(&self, name: &str) -> Option<&Value> {
        match self {
            Value::Object(o) => o.iter().find(|(k, _)| k == name).map(|(_, v)| v),
            _ => None,
        }
    }

    /// `optJSONArray`.
    pub fn array(&self, name: &str) -> Option<&[Value]> {
        match self.get(name) {
            Some(Value::Array(a)) => Some(a),
            _ => None,
        }
    }

    pub fn is_object(&self) -> bool {
        matches!(self, Value::Object(_))
    }

    /// `optString(name, "")`.
    pub fn text(&self, name: &str) -> String {
        match self.get(name) {
            None => String::new(),
            Some(Value::Text(s)) => s.clone(),
            Some(v) => v.written(),
        }
    }

    /// `optLong(name, or)`.
    pub fn long(&self, name: &str, or: i64) -> i64 {
        match self.get(name) {
            Some(Value::Long(n)) => *n,
            Some(Value::Double(d)) => *d as i64,
            Some(Value::Text(s)) => double(s).map_or(or, |d| d as i64),
            _ => or,
        }
    }

    /// `optBoolean(name, or)`.
    pub fn bool(&self, name: &str, or: bool) -> bool {
        match self.get(name) {
            Some(Value::Bool(b)) => *b,
            Some(Value::Text(s)) if s.eq_ignore_ascii_case("true") => true,
            Some(Value::Text(s)) if s.eq_ignore_ascii_case("false") => false,
            _ => or,
        }
    }

    /// The value as `toString()` writes it (a text in an array or object in quotes, alone as it is).
    pub fn written(&self) -> String {
        match self {
            Value::Text(s) => s.clone(),
            v => {
                let mut b = String::new();
                v.write(&mut b);
                b
            }
        }
    }

    fn write(&self, b: &mut String) {
        match self {
            Value::Null => b.push_str("null"),
            Value::Bool(x) => b.push_str(if *x { "true" } else { "false" }),
            Value::Long(n) => b.push_str(&n.to_string()),
            Value::Double(d) if *d == d.trunc() && d.abs() < 9e18 && (*d != 0.0 || d.is_sign_positive()) => {
                b.push_str(&(*d as i64).to_string())
            }
            Value::Double(d) => b.push_str(&if *d == 0.0 { "-0".into() } else { double_text(*d) }),
            Value::Text(s) => quote(b, s),
            Value::Array(a) => {
                b.push('[');
                for (i, v) in a.iter().enumerate() {
                    if i > 0 {
                        b.push(',');
                    }
                    v.write(b);
                }
                b.push(']');
            }
            Value::Object(o) => {
                b.push('{');
                for (i, (k, v)) in o.iter().enumerate() {
                    if i > 0 {
                        b.push(',');
                    }
                    quote(b, k);
                    b.push(':');
                    v.write(b);
                }
                b.push('}');
            }
        }
    }
}

fn quote(b: &mut String, s: &str) {
    b.push('"');
    for c in s.chars() {
        match c {
            '"' | '\\' | '/' => {
                b.push('\\');
                b.push(c);
            }
            '\t' => b.push_str("\\t"),
            '\u{8}' => b.push_str("\\b"),
            '\n' => b.push_str("\\n"),
            '\r' => b.push_str("\\r"),
            '\u{c}' => b.push_str("\\f"),
            c if c <= '\u{1f}' => b.push_str(&format!("\\u{:04x}", c as u32)),
            c => b.push(c),
        }
    }
    b.push('"');
}

struct Reader {
    s: Vec<char>,
    at: usize,
    deep: usize,
}

/// Arrays and objects inside one another beyond this are refused (the phone's own stack ends a while after).
const DEEPEST: usize = 500;

impl Reader {
    /// The next character that is not a space or a comment.
    fn next(&mut self) -> Read<Option<char>> {
        while let Some(&c) = self.s.get(self.at) {
            self.at += 1;
            match c {
                '\t' | ' ' | '\n' | '\r' => {}
                '/' => match self.s.get(self.at) {
                    Some('*') => {
                        self.at += 1;
                        let end = self.s[self.at..]
                            .windows(2)
                            .position(|w| w == ['*', '/'])
                            .ok_or(NotJson)?;
                        self.at += end + 2;
                    }
                    Some('/') => {
                        self.at += 1;
                        self.skip_line();
                    }
                    _ => return Ok(Some(c)),
                },
                '#' => self.skip_line(),
                _ => return Ok(Some(c)),
            }
        }
        Ok(None)
    }

    fn skip_line(&mut self) {
        while let Some(&c) = self.s.get(self.at) {
            self.at += 1;
            if c == '\r' || c == '\n' {
                break;
            }
        }
    }

    fn value(&mut self) -> Read<Value> {
        match self.next()? {
            None => Err(NotJson),
            Some(c @ ('{' | '[')) => {
                self.deep += 1;
                if self.deep > DEEPEST {
                    return Err(NotJson);
                }
                let v = if c == '{' { self.object() } else { self.array() };
                self.deep -= 1;
                v
            }
            Some(q @ ('\'' | '"')) => Ok(Value::Text(self.text(q)?)),
            Some(_) => {
                self.at -= 1;
                self.literal()
            }
        }
    }

    fn text(&mut self, quote: char) -> Read<String> {
        // (in UTF-16 units: an escaped emoji is two)
        let mut out: Vec<u16> = Vec::new();
        loop {
            let c = *self.s.get(self.at).ok_or(NotJson)?;
            self.at += 1;
            if c == quote {
                return Ok(String::from_utf16_lossy(&out));
            }
            let c = if c == '\\' {
                let e = *self.s.get(self.at).ok_or(NotJson)?;
                self.at += 1;
                match e {
                    'u' => {
                        let hex: String = self.s.get(self.at..self.at + 4).ok_or(NotJson)?.iter().collect();
                        self.at += 4;
                        out.push(u16::from_str_radix(&hex, 16).map_err(|_| NotJson)?);
                        continue;
                    }
                    't' => '\t',
                    'b' => '\u{8}',
                    'n' => '\n',
                    'r' => '\r',
                    'f' => '\u{c}',
                    e => e,
                }
            } else {
                c
            };
            out.extend_from_slice(c.encode_utf16(&mut [0; 2]));
        }
    }

    fn literal(&mut self) -> Read<Value> {
        let from = self.at;
        while self
            .s
            .get(self.at)
            .is_some_and(|c| !"{}[]/\\:,=;# \t\u{c}\r\n".contains(*c))
        {
            self.at += 1;
        }
        let s: String = self.s[from..self.at].iter().collect();
        if s.is_empty() {
            return Err(NotJson);
        }
        if s.eq_ignore_ascii_case("null") {
            return Ok(Value::Null);
        }
        if s.eq_ignore_ascii_case("true") || s.eq_ignore_ascii_case("false") {
            return Ok(Value::Bool(s.eq_ignore_ascii_case("true")));
        }
        if !s.contains('.') {
            let n = if let Some(h) = s.strip_prefix("0x").or_else(|| s.strip_prefix("0X")) {
                i64::from_str_radix(h, 16).ok()
            } else if s.len() > 1 && s.starts_with('0') {
                i64::from_str_radix(&s[1..], 8).ok()
            } else {
                long(&s)
            };
            if let Some(n) = n {
                return Ok(Value::Long(n));
            }
        }
        Ok(double(&s).map_or(Value::Text(s), Value::Double))
    }

    fn object(&mut self) -> Read<Value> {
        let mut out: Vec<(String, Value)> = Vec::new();
        match self.next()? {
            Some('}') => return Ok(Value::Object(out)),
            Some(_) => self.at -= 1,
            None => {}
        }
        loop {
            let Value::Text(name) = self.value()? else {
                return Err(NotJson);
            };
            if !matches!(self.next()?, Some(':' | '=')) {
                return Err(NotJson);
            }
            if self.s.get(self.at) == Some(&'>') {
                self.at += 1;
            }
            let v = self.value()?;
            if matches!(v, Value::Double(d) if !d.is_finite()) {
                return Err(NotJson);
            }
            match out.iter_mut().find(|(k, _)| *k == name) {
                Some(old) => old.1 = v,
                None => out.push((name, v)),
            }
            match self.next()? {
                Some('}') => return Ok(Value::Object(out)),
                Some(';' | ',') => {}
                _ => return Err(NotJson),
            }
        }
    }

    fn array(&mut self) -> Read<Value> {
        let mut out = Vec::new();
        let mut trailing = false;
        loop {
            match self.next()? {
                None => return Err(NotJson),
                Some(']') => {
                    if trailing {
                        out.push(Value::Null);
                    }
                    return Ok(Value::Array(out));
                }
                Some(',' | ';') => {
                    // (nothing between two commas is a null)
                    out.push(Value::Null);
                    trailing = true;
                    continue;
                }
                Some(_) => self.at -= 1,
            }
            out.push(self.value()?);
            match self.next()? {
                Some(']') => return Ok(Value::Array(out)),
                Some(',' | ';') => trailing = true,
                _ => return Err(NotJson),
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_what_org_json_reads() {
        let v = read("{a: 'x', \"b\" = 1; c => [1,,2,], 'd': 0x10, e: 010, f: 1.50, g: nUll, h: bare /* c */} rest")
            .unwrap();
        assert_eq!(
            v.written(),
            r#"{"a":"x","b":1,"c":[1,null,2,null],"d":16,"e":8,"f":1.5,"g":null,"h":"bare"}"#
        );
        assert_eq!(read("\"\\ud83c\\udfb5\\/\\q\"").unwrap(), Value::Text("🎵/q".into()));
        for bad in [
            "",
            "{",
            "{\"a\"}",
            "{\"a\":1,}",
            "[1",
            "\"x",
            "{1:2}",
            "{null:1}",
            "/* x",
        ] {
            assert_eq!(read(bad), Err(NotJson), "{bad}");
        }
        assert_eq!(object("[1]"), Err(NotJson));
        assert!(read(&"[".repeat(100_000)).is_err());
    }

    #[test]
    fn values_turn_into_the_type_asked_for() {
        let v = object(r#"{"n":"12.7","t":5,"null":null,"b":"TRUE","d":2.0,"o":{"a/b":"x\"y"}}"#).unwrap();
        assert_eq!(
            (v.long("n", 0), v.long("none", 7), v.long("b", 3), v.long("d", 0)),
            (12, 7, 3, 2)
        );
        assert_eq!(
            (v.text("t"), v.text("null"), v.text("none")),
            ("5".into(), "null".into(), String::new())
        );
        assert_eq!((v.bool("b", false), v.bool("t", true)), (true, true));
        assert_eq!(v.text("o"), r#"{"a\/b":"x\"y"}"#);
    }
}
