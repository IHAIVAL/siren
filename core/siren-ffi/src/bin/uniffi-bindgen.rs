use std::path::Path;
use std::{env, fs};

fn main() {
    uniffi::uniffi_bindgen_main();
    let args: Vec<String> = env::args().collect();
    let out = args.iter().position(|a| a == "--out-dir").and_then(|i| args.get(i + 1));
    if let Some(out) = out.filter(|_| args.iter().any(|a| a == "kotlin")) {
        stay_attached(&Path::new(out).join("com/oneuibook/siren/next/core/ffi/siren_ffi.kt"));
    }
}

/// What Kotlin's side of every call from the core begins with. JNA joins a thread of the core's to the Java machine for such
/// a call and lets it go after. When what is called asks the core for something, and that calls Kotlin again, JNA lets
/// it go after the inner call, with the outer one still running: Android ends the app for that ("attempting to detach
/// while still running code"; YouTube Music's first search did, 3.13.0). So the thread stays joined until it ends.
///
/// Not on Windows: there JNA lets a thread go that ends from its DllMain, where Windows has every other thread that starts
/// or ends wait. Letting it go waits for Java, Java at a rest for its threads waits for one of those, and the whole app
/// stands still for good. Java on the PC only says no to the inner "let go", so there it is after every call.
const STAYS: &str = "    if (!com.sun.jna.Platform.isWindows()) Native.detach(false)\n";

fn stay_attached(file: &Path) {
    let code = fs::read_to_string(file).expect("the bindings");
    let call = "    try {\n        writeReturn(makeCall())\n";
    assert_eq!(
        code.matches(call).count(),
        2,
        "uniffi writes its calls into Kotlin in another way now"
    );
    assert!(
        code.contains("import com.sun.jna.Native\n"),
        "uniffi's imports are others now"
    );
    fs::write(file, code.replace(call, &format!("{STAYS}{call}"))).expect("the bindings, written");
}
