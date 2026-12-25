package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.ffi.seal
import com.oneuibook.siren.next.desktop.ffi.unseal
import java.io.File
import java.io.StringReader
import java.io.StringWriter
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
import java.util.Properties

/** Writes [text] to [f] whole or not at all. */
internal fun swapIn(f: File, text: String) {
    f.parentFile.mkdirs()
    val tmp = File(f.path + ".tmp")
    tmp.writeText(text)
    Files.move(tmp.toPath(), f.toPath(), REPLACE_EXISTING, ATOMIC_MOVE)
}

/** What the window remembers, by name; all else is in the app's SharedPreferences, by the phone's names. */
class PcSettings(private val file: File) {
    private val all = Properties().apply { runCatching { load(StringReader(file.readText())) } }

    @Synchronized operator fun get(name: String): String? = all.getProperty(name)
    fun int(name: String): Int? = get(name)?.toIntOrNull()

    /** null: forgotten. */
    @Synchronized operator fun set(name: String, value: String?) {
        if (all.getProperty(name) == value) return
        if (value == null) all.remove(name) else all.setProperty(name, value)
        // (a full disk must not stop the music)
        runCatching { swapIn(file, StringWriter().also { all.store(it, null) }.toString()) }
    }

}

/** Where 0.1.x kept its sign-in, each in a file only this Windows user can read; now the app's SecureVault has it ([takeOver]). */
class PcVault(private val dir: File, private val seal: (ByteArray) -> ByteArray = ::seal, private val unseal: (ByteArray) -> ByteArray = ::unseal) {
    operator fun get(name: String): String? = runCatching { unseal(file(name).readBytes()).decodeToString() }.getOrNull()

    /** null: forgotten. False: it could not be kept (it is not written down any other way). */
    fun set(name: String, secret: String?): Boolean = runCatching {
        if (secret == null) { file(name).delete(); return true }
        val b = seal(secret.encodeToByteArray())
        dir.mkdirs()
        file(name).writeBytes(b)
    }.isSuccess

    private fun file(name: String) = File(dir, "$name.sealed")
}

/** Siren runs once: two would write the same files and play over each other. */
class OnlyOne private constructor(private val channel: FileChannel, private val lock: FileLock, private val call: File) {
    private var seen = call.lastModified()

    enum class Call { SHOW, QUIT }

    /** What another Siren wants of this one since the last time asked: started once more, its window; or its end ([end]). null: nothing. */
    fun called(): Call? {
        val now = call.lastModified()
        if (now == seen) return null
        seen = now
        return if (runCatching { call.readText() }.getOrNull() == END) Call.QUIT else Call.SHOW
    }

    companion object {
        private const val END = "end"

        /** The Siren that runs in [dir] is asked to end, and waited for; true: none runs there (any more). */
        fun end(dir: File, ms: Long): Boolean {
            if (!File(dir, "running").exists()) return true
            val until = System.currentTimeMillis() + ms
            var told = false
            while (true) {
                val free = runCatching { FileChannel.open(File(dir, "running").toPath(), WRITE).use { c -> c.tryLock()?.also { it.release() } != null } }.getOrDefault(false)
                if (free) return true
                if (!told) { told = true; ask(dir, END) }
                if (System.currentTimeMillis() > until) return false
                Thread.sleep(200)
            }
        }

        private fun ask(dir: File, what: String) = File(dir, "show").run { writeText(what); setLastModified(System.currentTimeMillis()) }

        /** null: Siren already runs in [dir]; it is told to show itself. */
        fun of(dir: File): OnlyOne? {
            dir.mkdirs()
            val call = File(dir, "show")
            val c = FileChannel.open(File(dir, "running").toPath(), CREATE, WRITE)
            val l = runCatching { c.tryLock() }.getOrNull()
            if (l != null) return OnlyOne(c, l, call)
            c.close()
            ask(dir, "")
            return null
        }
    }
}
