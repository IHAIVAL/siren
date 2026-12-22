package com.oneuibook.siren.next.core

import com.oneuibook.siren.next.core.ffi.coreVersion

/** Siren's Rust core (core/, docs/RUST_PC_PLAN.md), called through the bindings UniFFI writes ([com.oneuibook.siren.next.core.ffi]). */
object Core {
    /** The core's own version; a failure to load it instead, as text (nothing else in the app needs the core yet, RC0). */
    val version: String by lazy {
        // (a missing library or class is an Error, not an Exception)
        try { coreVersion() } catch (e: Throwable) { "not loaded: $e" }
    }
}
