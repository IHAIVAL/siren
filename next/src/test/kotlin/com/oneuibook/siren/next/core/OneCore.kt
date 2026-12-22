package com.oneuibook.siren.next.core

import org.robolectric.config.AndroidConfigurer
import org.robolectric.internal.bytecode.InstrumentationConfiguration
import org.robolectric.internal.bytecode.Interceptors
import org.robolectric.internal.bytecode.ShadowProviders

/**
 * The core's bindings are loaded once for all the tests of a process (META-INF/services). Robolectric gives each set of
 * shadows its own copy of the app's classes, but the native library is there once and calls back only the copy that came
 * last: a song opened by another copy never heard that it was ready.
 */
class OneCore(shadows: ShadowProviders) : AndroidConfigurer(shadows) {
    override fun configure(builder: InstrumentationConfiguration.Builder, interceptors: Interceptors) {
        super.configure(builder, interceptors)
        builder.doNotAcquirePackage("com.oneuibook.siren.next.core.ffi.").doNotAcquirePackage("com.sun.jna.")
    }
}
