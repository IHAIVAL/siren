//! org.json as Android has it: a lenient reader (single quotes, names without quotes, comments, `=` for `:`), and values
//! that turn into the type asked for (a number written as a text is a number; JSON's null read as a text is "null").

use crate::number::{double, double_text, long};
use std::collections::HashMap;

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
    Reader::of(s).value()
}

/// What can still be read of a broken array or object: a file cut short, or with a hole in it. Everything up to the
/// break is kept, less the object the break is in when that is one row of a list (half a song is no song). None when not
/// even its beginning is there.
pub fn salvage(s: &str) -> Option<Value> {
    let mut r = Reader::of(s);
    r.salvaging = true;
    r.value()
        .ok()
        .filter(|v| matches!(v, Value::Array(_) | Value::Object(_)))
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

    /// `has(name)`.
    pub fn has(&self, name: &str) -> bool {
        self.get(name).is_some()
    }

    /// The names and values of an object, in their order (none of anything else).
    pub fn entries(&self) -> &[(String, Value)] {
        match self {
            Value::Object(o) => o,
            _ => &[],
        }
    }

    /// The values of an array (none of anything else).
    pub fn items(&self) -> &[Value] {
        match self {
            Value::Array(a) => a,
            _ => &[],
        }
    }

    /// `optJSONObject(name)`.
    pub fn child(&self, name: &str) -> Option<&Value> {
        self.get(name).filter(|v| v.is_object())
    }

    /// `optString(name, "")`.
    pub fn text(&self, name: &str) -> String {
        self.get(name).map_or_else(String::new, Value::as_text)
    }

    /// `optString(name, or)`.
    pub fn text_or(&self, name: &str, or: &str) -> String {
        self.get(name).map_or_else(|| or.to_owned(), Value::as_text)
    }

    /// `optLong(name, or)`.
    pub fn long(&self, name: &str, or: i64) -> i64 {
        self.get(name).and_then(Value::as_long).unwrap_or(or)
    }

    /// `optInt(name, or)`.
    pub fn int(&self, name: &str, or: i32) -> i32 {
        self.get(name).and_then(Value::as_int).unwrap_or(or)
    }

    /// `optDouble(name, or)`.
    pub fn double(&self, name: &str, or: f64) -> f64 {
        self.get(name).and_then(Value::as_double).unwrap_or(or)
    }

    /// `optBoolean(name, or)`.
    pub fn bool(&self, name: &str, or: bool) -> bool {
        self.get(name).and_then(Value::as_bool).unwrap_or(or)
    }

    /// The value where a text is asked for.
    pub fn as_text(&self) -> String {
        match self {
            Value::Text(s) => s.clone(),
            Value::Double(d) => double_text(*d),
            v => v.written(),
        }
    }

    /// The value where a long is asked for (None: it is none, not even written as a text).
    pub fn as_long(&self) -> Option<i64> {
        match self {
            Value::Long(n) => Some(*n),
            Value::Double(d) => Some(*d as i64),
            Value::Text(s) => double(s).map(|d| d as i64),
            _ => None,
        }
    }

    pub fn as_int(&self) -> Option<i32> {
        match self {
            Value::Long(n) => Some(*n as i32),
            Value::Double(d) => Some(*d as i32),
            Value::Text(s) => double(s).map(|d| d as i32),
            _ => None,
        }
    }

    pub fn as_double(&self) -> Option<f64> {
        match self {
            Value::Long(n) => Some(*n as f64),
            Value::Double(d) => Some(*d),
            Value::Text(s) => double(s),
            _ => None,
        }
    }

    pub fn as_bool(&self) -> Option<bool> {
        match self {
            Value::Bool(b) => Some(*b),
            Value::Text(s) if s.eq_ignore_ascii_case("true") => Some(true),
            Value::Text(s) if s.eq_ignore_ascii_case("false") => Some(false),
            _ => None,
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

impl From<&str> for Value {
    fn from(s: &str) -> Value {
        Value::Text(s.to_owned())
    }
}

impl From<String> for Value {
    fn from(s: String) -> Value {
        Value::Text(s)
    }
}

impl From<i64> for Value {
    fn from(n: i64) -> Value {
        Value::Long(n)
    }
}

impl From<i32> for Value {
    fn from(n: i32) -> Value {
        Value::Long(n.into())
    }
}

impl From<bool> for Value {
    fn from(b: bool) -> Value {
        Value::Bool(b)
    }
}

/// An object written name by name (`JSONObject().put(..).put(..)`; no name is put twice).
#[derive(Default)]
pub struct Object(Vec<(String, Value)>);

impl Object {
    /// To put more into an object that was read; empty for anything else.
    pub fn of(v: Value) -> Object {
        match v {
            Value::Object(all) => Object(all),
            _ => Object::default(),
        }
    }

    pub fn new() -> Object {
        Object::default()
    }

    pub fn put(mut self, name: &str, v: impl Into<Value>) -> Object {
        self.0.push((name.to_owned(), v.into()));
        self
    }

    /// Put only when [here].
    pub fn put_if(self, here: bool, name: &str, v: impl Into<Value>) -> Object {
        if here { self.put(name, v) } else { self }
    }

    pub fn put_some<T: Into<Value>>(self, name: &str, v: Option<T>) -> Object {
        match v {
            Some(v) => self.put(name, v),
            None => self,
        }
    }
}

impl From<Object> for Value {
    fn from(o: Object) -> Value {
        Value::Object(o.0)
    }
}

struct Reader {
    s: Vec<char>,
    at: usize,
    deep: usize,
    /// What was read before an error is given instead of the error ([salvage]); [cut] once there was one.
    salvaging: bool,
    cut: bool,
}

/// From this many names on, an object's names are looked up in a table.
const MANY: usize = 32;

/// Arrays and objects inside one another beyond this are refused (the phone's own stack ends a while after).
const DEEPEST: usize = 500;

impl Reader {
    fn of(s: &str) -> Reader {
        Reader {
            s: s.strip_prefix('\u{feff}').unwrap_or(s).chars().collect(),
            at: 0,
            deep: 0,
            salvaging: false,
            cut: false,
        }
    }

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
        let mut out = Vec::new();
        let read = self.object_into(&mut out);
        self.kept(read, Value::Object(out))
    }

    fn array(&mut self) -> Read<Value> {
        let mut out = Vec::new();
        let read = self.array_into(&mut out);
        if self.cut && self.salvaging && out.last().is_some_and(half_a_row) {
            out.pop();
        }
        self.kept(read, Value::Array(out))
    }

    /// [v] when it was read whole, or when what there is of it will do.
    fn kept(&mut self, read: Read<()>, v: Value) -> Read<Value> {
        match read {
            Err(e) if !self.salvaging => Err(e),
            Err(_) => {
                self.cut = true;
                Ok(v)
            }
            Ok(()) => Ok(v),
        }
    }

    /// The error that ends everything around a value that was cut.
    fn whole(&self) -> Read<()> {
        if self.cut { Err(NotJson) } else { Ok(()) }
    }

    fn object_into(&mut self, out: &mut Vec<(String, Value)>) -> Read<()> {
        let mut places: HashMap<String, usize> = HashMap::new();
        match self.next()? {
            Some('}') => return Ok(()),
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
            if out.len() == MANY {
                places = out.iter().enumerate().map(|(i, (k, _))| (k.clone(), i)).collect();
            }
            let place = if out.len() < MANY {
                out.iter().position(|(k, _)| *k == name)
            } else {
                places.get(&name).copied()
            };
            match place {
                Some(i) => out[i].1 = v,
                None => {
                    if out.len() >= MANY {
                        places.insert(name.clone(), out.len());
                    }
                    out.push((name, v));
                }
            }
            self.whole()?;
            match self.next()? {
                Some('}') => return Ok(()),
                Some(';' | ',') => {}
                _ => return Err(NotJson),
            }
        }
    }

    fn array_into(&mut self, out: &mut Vec<Value>) -> Read<()> {
        let mut trailing = false;
        loop {
            match self.next()? {
                None => return Err(NotJson),
                Some(']') => {
                    if trailing {
                        out.push(Value::Null);
                    }
                    return Ok(());
                }
                Some(',' | ';') => {
                    // (nothing between two commas is a null)
                    out.push(Value::Null);
                    trailing = true;
                    continue;
                }
                Some(_) => self.at -= 1,
            }
            let v = self.value()?;
            out.push(v);
            self.whole()?;
            match self.next()? {
                Some(']') => return Ok(()),
                Some(',' | ';') => trailing = true,
                _ => return Err(NotJson),
            }
        }
    }
}

/// An object with nothing but plain values in it: a song's row, not the list it is in.
fn half_a_row(v: &Value) -> bool {
    matches!(v, Value::Object(o) if !o.iter().any(|(_, v)| matches!(v, Value::Array(_) | Value::Object(_))))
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

    #[test]
    fn a_broken_text_gives_what_was_whole() {
        let lists = r#"[{"id":"a","tracks":[{"uri":"1"},{"uri":"2"}],"at":5},{"id":"b","tracks":[{"uri":"3"},{"uri":"4","t":"x"}]}]"#;
        let kept = |end: &str| salvage(&lists[..lists.find(end).unwrap()]).map(|v| v.written());
        assert_eq!(salvage(lists).unwrap().written(), lists);
        assert_eq!(
            kept(r#","t""#).unwrap(),
            r#"[{"id":"a","tracks":[{"uri":"1"},{"uri":"2"}],"at":5},{"id":"b","tracks":[{"uri":"3"}]}]"#
        );
        assert_eq!(
            kept(r#"b","tr"#).unwrap(),
            r#"[{"id":"a","tracks":[{"uri":"1"},{"uri":"2"}],"at":5}]"#
        );
        assert_eq!(kept(r#"d":"a"#).unwrap(), "[]");
        assert_eq!(kept("["), None);
        // (a list of texts keeps those before the break; a row of the last object is not half a row)
        assert_eq!(
            salvage(r#"{"add":["a","b","c"#).unwrap().written(),
            r#"{"add":["a","b"]}"#
        );
        assert_eq!(
            salvage(r#"{"k":["t",5],"l":["u"#).unwrap().written(),
            r#"{"k":["t",5],"l":[]}"#
        );
        // (every cut of it is read without a word)
        for i in 0..lists.len() {
            salvage(&lists[..i]);
        }
        assert_eq!((salvage(""), salvage("\0\0\0"), salvage("\"x\"")), (None, None, None));
    }

    #[test]
    fn an_object_of_many_names_keeps_the_later_value() {
        let s: String = (0..100).map(|i| format!("\"n{}\":{i},", i % 50)).collect();
        let v = object(&format!("{{{s}\"z\":0}}")).unwrap();
        assert_eq!(v.entries().len(), 51);
        assert_eq!((v.long("n0", -1), v.long("n40", -1), v.long("n49", -1)), (50, 90, 99));
    }

    #[test]
    fn numbers_are_read_as_androids() {
        let v = object(r#"{"d":2.0,"i":4294967297,"t":"3.9","b":true}"#).unwrap();
        assert_eq!(
            (v.text("d"), v.text("b"), v.text_or("none", "x")),
            ("2.0".into(), "true".into(), "x".into())
        );
        assert_eq!((v.int("i", 0), v.int("t", 0), v.int("b", 7)), (1, 3, 7));
        assert_eq!((v.double("t", 0.0), v.double("none", 0.5)), (3.9, 0.5));
    }
}
