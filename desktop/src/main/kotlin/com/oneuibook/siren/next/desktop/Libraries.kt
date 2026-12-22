package com.oneuibook.siren.next.desktop

/** Where the Rust libraries lie: beside the installed app, put there by build.gradle.kts (`appLibraries`). */
object Libraries {
    /** Before the first call into either library. */
    fun find() {
        System.getProperty("compose.application.resources.dir")?.let { System.setProperty("jna.library.path", it) }
    }
}
