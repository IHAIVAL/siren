package com.oneuibook.siren.next.desktop

import java.util.concurrent.TimeUnit

/** What this computer is, for the report. */
object Pc {
    val windows: Boolean = System.getProperty("os.name").startsWith("Windows")

    /** "Windows 11 (10.0.26200.1234)"; the name Java has when Windows does not say. */
    fun system(): String {
        val name = System.getProperty("os.name")
        if (!windows) return "$name ${System.getProperty("os.version")}"
        val build = runCatching {
            val p = ProcessBuilder("cmd", "/c", "ver").redirectErrorStream(true).start()
            val said = p.inputStream.bufferedReader().readText()
            p.waitFor(5, TimeUnit.SECONDS)
            Regex("""\d+(\.\d+){2,3}""").find(said)?.value
        }.getOrNull()
        return "$name (${build ?: System.getProperty("os.version")}, ${System.getProperty("os.arch")})"
    }
}
