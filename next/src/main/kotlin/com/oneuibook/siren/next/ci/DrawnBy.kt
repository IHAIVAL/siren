package com.oneuibook.siren.next.ci

import android.os.Handler
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * What Android draws the app's windows by, OpenGL or Vulkan, as far as an app can tell, for the frame record's head (docs/PROGRESS.md
 * "그래픽 확인"). No public call says it: what there is are the phone's own settings (often kept from apps) and which driver files are
 * in this process. Hints, and the line says so: a web page may have brought a driver too.
 */
internal object DrawnBy {
    private val SETTINGS = listOf("debug.hwui.renderer", "ro.hwui.use_vulkan", "ro.hardware.vulkan", "ro.hardware.egl")
    /** The windows are drawn and the hidden pages up by then. */
    private const val AFTER_MS = 5_000L
    @Volatile private var said = "not read yet"

    fun start(h: Handler) { h.postDelayed({ said = read() }, AFTER_MS) }

    fun line(): String = "drawn by (hints): $said\n"

    internal fun read(setting: (String) -> String? = ::setting, maps: () -> Sequence<String>? = ::maps): String =
        SETTINGS.joinToString { s -> "$s ${when (val v = setting(s)) { null -> "not readable"; "" -> "empty"; else -> v }}" } +
            "; drivers here: " + (runCatching { maps()?.let(::drivers) }.getOrNull()?.let { if (it.isEmpty()) "none" else it.joinToString() } ?: "not readable")

    /** The names of the graphics drivers among the files of `maps`' [lines] (names of the phone's own files only). */
    internal fun drivers(lines: Sequence<String>): List<String> = lines.mapNotNull { l -> l.indexOf('/').takeIf { it >= 0 }?.let { l.substring(it) } }
        .filter { p -> DIRS.any { p.startsWith(it) } }.map { it.substringAfterLast('/').removeSuffix(" (deleted)") }.filter { n -> n.endsWith(".so") && NAMES.any { it in n } }.distinct().sorted().toList()

    private val DIRS = listOf("/vendor/", "/system/vendor/", "/odm/", "/apex/", "/system/lib", "/product/")
    private val NAMES = listOf("vulkan", "libGLES", "libEGL", "GLESv", "angle")

    private fun maps(): Sequence<String>? = File("/proc/self/maps").let { f -> if (f.canRead()) f.readLines().asSequence() else null }

    /** One of the phone's settings by its own program; "" where it is not set or kept from apps (the two look alike), null: it did not run. */
    private fun setting(name: String): String? = runCatching {
        val p = ProcessBuilder("/system/bin/getprop", name).redirectErrorStream(true).start()
        try { if (p.waitFor(2, TimeUnit.SECONDS)) p.inputStream.bufferedReader().readText().trim().replace('\n', ' ').take(40) else null } finally { p.destroy() }
    }.getOrNull()
}
