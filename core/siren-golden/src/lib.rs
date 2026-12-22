//! For the tests only, never in the app: `golden/<area>/<topic>.json` at the repository root, what the Kotlin code
//! answered before the move (golden/README.md). Kotlin's own reader of the same files is next's `golden/Golden.kt`.

pub use serde_json::{Map, Value, json};
use std::path::PathBuf;

/// Runs every case of the file through [answer]; panics with the ones that answer otherwise.
pub fn check(path: &str, answer: impl Fn(&Value) -> Value) {
    check_of(path, |out| out, answer);
}

/// As [check], for the [part] of each answer that is the core's (the rest is still Kotlin's).
pub fn check_part(path: &str, part: &str, answer: impl Fn(&Value) -> Value) {
    check_of(path, |out| &out[part], answer);
}

/// Runs every case of a file of steps: [start] makes what a case begins with, which then does each step in turn and
/// answers how things are after it.
pub fn check_steps<P>(path: &str, start: impl Fn(&Value) -> P, step: impl Fn(&mut P, &Value) -> Value) {
    let (cases, tolerance) = cases_of(path);
    let mut wrong = Vec::new();
    for c in &cases {
        let mut p = start(&c["in"]);
        for (i, s) in c["steps"].as_array().expect("steps").iter().enumerate() {
            let got = step(&mut p, s);
            if !same(&s["then"], &got, tolerance) {
                let (name, what) = (&c["name"], &s["do"]);
                wrong.push(format!(
                    "{name}, step {i} ({what})\n    written down: {}\n    now:          {got}",
                    s["then"]
                ));
                // (what comes after it follows from it)
                break;
            }
        }
    }
    answered(path, &wrong, cases.len());
}

fn cases_of(path: &str) -> (Vec<Value>, f64) {
    let file = PathBuf::from(env!("CARGO_MANIFEST_DIR")).join(format!("../../golden/{path}.json"));
    let mut root: Value = serde_json::from_str(&std::fs::read_to_string(&file).expect("the file")).expect("its JSON");
    let tolerance = root["tolerance"].as_f64().unwrap_or(0.0);
    let ok = root["format"] == 1;
    let Value::Array(cases) = root["cases"].take() else {
        panic!("{path}: no cases")
    };
    assert!(ok && !cases.is_empty(), "{path}: not a file of cases");
    (cases, tolerance)
}

fn answered(path: &str, wrong: &[String], of: usize) {
    assert!(
        wrong.is_empty(),
        "{path}: {} of {of} differ\n{}",
        wrong.len(),
        wrong[..wrong.len().min(5)].join("\n")
    );
}

fn check_of(path: &str, of: impl Fn(&Value) -> &Value, answer: impl Fn(&Value) -> Value) {
    let (cases, tolerance) = cases_of(path);
    let mut wrong = Vec::new();
    for c in &cases {
        let want = of(&c["out"]);
        let got = answer(&c["in"]);
        if !same(want, &got, tolerance) {
            wrong.push(format!(
                "{}\n    written down: {want}\n    now:          {got}",
                c["name"]
            ));
        }
    }
    answered(path, &wrong, cases.len());
}

fn same(a: &Value, b: &Value, tolerance: f64) -> bool {
    match (a, b) {
        (Value::Object(x), Value::Object(y)) => {
            x.len() == y.len() && x.iter().all(|(k, v)| y.get(k).is_some_and(|w| same(v, w, tolerance)))
        }
        (Value::Array(x), Value::Array(y)) => x.len() == y.len() && x.iter().zip(y).all(|(v, w)| same(v, w, tolerance)),
        (Value::Number(x), Value::Number(y)) => match (x.as_i64(), y.as_i64()) {
            (Some(m), Some(n)) => m == n,
            _ => (x.as_f64().unwrap() - y.as_f64().unwrap()).abs() <= tolerance,
        },
        _ => a == b,
    }
}

/// JSON as the code under test wrote it.
pub fn parse(s: &str) -> Value {
    serde_json::from_str(s).expect("JSON")
}

/// A text of a case, "" when it is left out.
pub fn text(v: &Value, name: &str) -> String {
    v[name].as_str().unwrap_or_default().into()
}

/// A whole number of a case, 0 when it is left out.
pub fn long(v: &Value, name: &str) -> i64 {
    v[name].as_i64().unwrap_or_default()
}

/// The items of a case's list, none when it is left out.
pub fn list<'a, T>(v: &'a Value, name: &str, of: impl Fn(&'a Value) -> T) -> Vec<T> {
    v[name]
        .as_array()
        .map(|a| a.iter().map(of).collect())
        .unwrap_or_default()
}

/// [v] without what a data class's empty properties are: Kotlin leaves null, false, 0 and "" out of the files.
pub fn without_empty(v: Value) -> Value {
    match v {
        Value::Object(o) => Value::Object(
            o.into_iter()
                .filter(|(_, v)| {
                    !(v.is_null()
                        || *v == json!(false)
                        || v.as_f64() == Some(0.0)
                        || *v == json!("")
                        || *v == json!([])
                        || *v == json!({}))
                })
                .collect(),
        ),
        v => v,
    }
}
