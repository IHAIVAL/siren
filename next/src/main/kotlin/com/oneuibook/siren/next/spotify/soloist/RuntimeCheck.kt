package com.oneuibook.siren.next.spotify.soloist

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread

/**
 * Does this phone run a Linux program out of Siren (Settings > 디버그 > 리눅스 런타임 확인, test builds)? Starts our own small one
 * (soloist-runtime/native/check.c) both ways and collects what it could do. Its tone comes through the pipe, is counted and
 * thrown away: nothing is heard, nothing of Spotify's is there, nothing is fetched.
 */
object RuntimeCheck {
    /** One start. [bad]: what did not work, as the program says it ("names errno 22"); [whole]: it came to its end. */
    class Way(val how: LinuxRuntime.How, val good: List<String>, val bad: List<String>, val whole: Boolean, val ended: LinuxRuntime.Ended, val sound: Taken) {
        val well get() = whole && bad.isEmpty() && ended.well && sound.well
        /** For who looks into it: names and numbers, nothing of the phone's or the user's. */
        val said get() = "${how.word} ${if (well) "ok" else "failed"} good=${good.size} bad=$bad whole=$whole exit=${ended.code} late=${ended.late} sound=$sound"
    }

    /** What the last check found (nothing: it could not even begin), and whether one is under way; for the settings' row. */
    var found: List<Way>? by mutableStateOf(null); private set
    var running by mutableStateOf(false); private set

    @Synchronized fun start(app: Context) {
        if (running) return
        running = true
        thread(name = "linux-check") {
            found = try { run(LinuxRuntime(app.applicationContext, FOLDER)) } catch (e: Exception) { Log.w("SirenLinux", "the check", e); emptyList() }
            running = false
        }
    }

    /** Waits for the program; [linux] is all its own and is gone afterwards. */
    fun run(linux: LinuxRuntime): List<Way> = try {
        linux.prepare()
        listOf(LinuxRuntime.How.FILE, LinuxRuntime.How.MEMORY).map { how ->
            val lines = ConcurrentLinkedQueue<String>()
            val sound = Taken(linux.pipe)
            val ended = try { LinuxRuntime.finish(linux.start(LinuxRuntime.Program.CHECK, how = how), SECONDS) { lines += it.trim() } } finally { sound.close() }
            val told = lines.filter { it.startsWith("check ") }.map { it.removePrefix("check ") }
            val (good, others) = told.filterNot { it.startsWith("done ") }.partition { it.endsWith(" ok") }
            // (no word of the program: glibc's loader or the launcher says why)
            val why = if (told.isEmpty()) lines.filterNot { it.endsWith(" ok") }.takeLast(3).map { SOMEWHERE.replace(it, "") } else emptyList()
            Way(how, good.map { it.removeSuffix(" ok") }, others + why, told.any { it.startsWith("done ") }, ended, sound)
        }
    } finally { linux.eraseAll() }

    /** Takes all that the sound stand-in writes into [pipe] and keeps only how much it was. */
    class Taken(pipe: File) : AutoCloseable {
        // (for reading and writing: opening does not wait for the other side, and its going is no end of the file)
        private val end = RandomAccessFile(pipe, "rw")
        private val from = FileInputStream(end.fd)
        @Volatile private var last = false
        private var rate = 0
        private var channels = 0
        private var float = false
        private var bytes = 0L
        private var lost = false

        private val worker = thread(name = "linux-check-sound") {
            val head = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            val sound = ByteArray(8192)
            var left = 0 // of a DATA's sound
            while (true) {
                val here = runCatching { from.available() }.getOrDefault(0)
                if (here == 0) { if (last) break; Thread.sleep(5); continue }
                if (left > 0) {
                    val n = from.read(sound, 0, minOf(here, left, sound.size))
                    left -= n
                    bytes += n
                    continue
                }
                if (from.read(head.array(), head.position(), 1) == 1) head.position(head.position() + 1)
                if (head.hasRemaining()) continue
                head.clear()
                if (head.getInt(0) != MAGIC) { lost = true; break }
                when (head.getInt(4) and 0xFFFF) {
                    OPENED -> { rate = head.getInt(8); channels = head.getInt(12) and 255; float = head.getInt(12) ushr 8 == FLOAT }
                    SOUND -> left = head.getInt(8)
                }
            }
        }

        /** After the program's end: what is still in the pipe is taken too. */
        override fun close() {
            last = true
            worker.join(5000)
            end.close()
        }

        /** The second of sound that the check program plays, whole. */
        val well get() = !lost && float && rate == 44100 && channels == 2 && bytes == 44100L * 2 * 4
        override fun toString() = "$rate/$channels${if (float) "f" else ""}/$bytes${if (lost) " lost" else ""}"
    }

    internal const val FOLDER = "linux-check"
    private const val SECONDS = 30L
    private const val MAGIC = 0x31524C53
    private const val OPENED = 1
    private const val SOUND = 2
    private const val FLOAT = 5
    private val SOMEWHERE = Regex("/\\S+/")
}
