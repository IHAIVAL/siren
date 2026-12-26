package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.ffi.dropOpener
import com.oneuibook.siren.next.desktop.ffi.musicKinds
import com.oneuibook.siren.next.desktop.ffi.Opener
import com.oneuibook.siren.next.desktop.ffi.putOpener
import java.io.File
import java.nio.charset.Charset

/**
 * The music files the user opens with Siren in Explorer, on their way from the Siren that was started with them ([ask]) to the one
 * that runs ([taken]), itself or another ([OnlyOne]). Windows starts one Siren for each file; each leaves its own in a folder there.
 */
class PcOpens(dir: File, private val now: () -> Long = System::currentTimeMillis) {
    private val box = File(dir, "open")

    fun ask(files: List<String>, started: Long = ProcessHandle.current().info().startInstant().map { it.toEpochMilli() }.orElseGet(now), who: Long = ProcessHandle.current().pid()) {
        if (files.isEmpty()) return
        // (a line each: no file's name has a line end in it)
        runCatching { swapIn(File(box, "%015d-%d".format(started, who)), files.joinToString("\n")) }
    }

    private fun asked(): List<File> = box.listFiles { f -> ASKED.matches(f.name) }.orEmpty().sortedWith(compareBy({ it.name.substringBefore('-') }, { it.name.substringAfter('-').toLong() }))

    /** Files wait, though perhaps not all of them yet. */
    val waiting: Boolean get() = box.list()?.any(ASKED::matches) == true

    /** The files asked for since the last time, in the order Windows started a Siren with each; null: none, or more of them may be coming. */
    fun taken(): List<File>? {
        val all = asked()
        val ages = all.map { now() - it.lastModified() }
        if (all.isEmpty() || (ages.min() in 0 until STILL_MS && ages.max() < LONGEST_MS)) return null
        val said = all.zip(ages).mapNotNull { (f, age) ->
            (if (age < OLD_MS && f.length() <= MOST) runCatching { f.readLines() }.getOrNull() else null).also { f.delete() }
        }
        return if (said.isEmpty()) null else said.flatten().mapNotNull(::music).distinct()
    }

    companion object {
        /** Before the files, the last of what Siren is started with. */
        const val WORD = "--open"

        /** What the app reads as music (the core's list, one for all who ask). */
        val KINDS: Set<String> by lazy { Libraries.find(); musicKinds().toSet() }
        /** Where Siren offers itself: not for what is a film nearly always. */
        internal val OFFERED get() = KINDS - setOf("mp4", "3gp")

        private val ASKED = Regex("\\d{15}-\\d{1,10}")
        private const val STILL_MS = 600L
        private const val LONGEST_MS = 5_000L
        /** Left by one that ended before it was asked: nobody waits for it any more. */
        private const val OLD_MS = 300_000L
        private const val MOST = 1L shl 20

        /** [path] is a word from outside: only a music file that is there is taken for one. */
        internal fun music(path: String): File? = File(path).takeIf { it.isAbsolute && it.extension.lowercase() in KINDS && it.isFile }

        /** [app]'s `siren.args` with whole paths, as Windows starts what opens a file in that file's folder. */
        internal fun wholePaths(args: String, app: File): String = Regex("(?<=[\"=;])app(?=[/;\"])").replace(args) { File(app, "app").path.replace('\\', '/') }

        /** As Java reads such a file: in the letters of the PC's code page, byte by byte, "\\" before the next one (some Japanese letters end in that very byte). */
        internal fun bytes(args: String, letters: Charset): ByteArray =
            args.toByteArray(letters).flatMap { b -> if (b == BACK) listOf(b, b) else listOf(b) }.toByteArray()
        private const val BACK = '\\'.code.toByte()

        /** What Windows starts for a file. [more]: as in [PcPlace]. */
        internal fun command(app: File, more: List<String> = emptyList()): String =
            (listOf(PcPlace.java(app).path, "@" + File(app, ARGS).path) + more + WORD + "%1").joinToString(" ") { if (it.startsWith("--")) it else "\"$it\"" }
        private const val ARGS = "app/open.args"

        /** Java finds that file only by a path its code page has every letter of; elsewhere Siren would stand in the list and not start. */
        internal fun reads(app: File, letters: Charset): Boolean = letters.newEncoder().canEncode(app.path)

        /** Siren in [app] comes into "Open with" of each kind of music under [id], beside what is there: what opens a file by itself stays as it is. */
        fun offer(app: File, id: String, more: List<String> = emptyList()) {
            val letters = Charset.forName(System.getProperty("sun.jnu.encoding"))
            if (!reads(app, letters)) return
            File(app, ARGS).writeBytes(bytes(wholePaths(File(app, "app/siren.args").readText(), app), letters))
            putOpener(Opener(id, "Siren", File(app, "app/siren.ico").path, command(app, more), PcPlace.ID, OFFERED.toList()))
        }

        fun withdraw(id: String) = dropOpener(id, KINDS.toList())
    }
}
