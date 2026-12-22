//! For the tests only, never in the app: `golden/<area>/<topic>.json` at the repository root, what the Kotlin code
//! answered before the move (golden/README.md). Kotlin's own reader of the same files is next's `golden/Golden.kt`.

pub use serde_json::{Value, json};
use std::path::PathBuf;

/// Runs every case of the file through [answer]; panics with the ones that answer otherwise.
pub fn check(path: &str, answer: impl Fn(&Value) -> Value) {
    check_of(path, |out| out, answer);
}

/// As [check], for the [part] of each answer that is the core's (the rest is still Kotlin's).
pub fn check_part(path: &str, part: &str, answer: impl Fn(&Value) -> Value) {
    check_of(path, |out| &out[part], answer);
}

fn check_of(path: &str, of: impl Fn(&Value) -> &Value, answer: impl Fn(&Value) -> Value) {
    let file = PathBuf::from(env!("CARGO_MANIFEST_DIR")).join(format!("../../golden/{path}.json"));
    let root: Value = serde_json::from_str(&std::fs::read_to_string(&file).expect("the file")).expect("its JSON");
    let tolerance = root["tolerance"].as_f64().unwrap_or(0.0);
    let cases = root["cases"].as_array().expect("cases");
    assert!(root["format"] == 1 && !cases.is_empty(), "{path}: not a file of cases");
    let mut wrong = Vec::new();
    for c in cases {
        let want = of(&c["out"]);
        let got = answer(&c["in"]);
        if !same(want, &got, tolerance) {
            wrong.push(format!(
                "{}\n    written down: {want}\n    now:          {got}",
                c["name"]
            ));
        }
    }
    assert!(
        wrong.is_empty(),
        "{path}: {} of {} differ\n{}",
        wrong.len(),
        cases.len(),
        wrong[..wrong.len().min(5)].join("\n")
    );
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
