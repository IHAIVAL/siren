package com.oneuibook.siren.next.desktop

import java.io.File

/** Where the Rust libraries lie: beside the installed app, put there by build.gradle.kts (`appLibraries`). */
object Libraries {
    /** Before the first call into either library. */
    fun find() {
        // (the start file, build.gradle.kts, names them from the app's folder; a library is only loaded by its whole path)
        for (p in listOf("compose.application.resources.dir", "skiko.library.path")) System.getProperty(p)?.let { System.setProperty(p, File(it).absolutePath) }
        System.getProperty("compose.application.resources.dir")?.let { System.setProperty("jna.library.path", it) }
    }
}
