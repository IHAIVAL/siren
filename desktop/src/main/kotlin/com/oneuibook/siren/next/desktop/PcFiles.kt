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

/** What the app remembers on this PC, by name: the PC's SharedPreferences (screens use the phone's names). */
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

    /** Several values as one (folders: a line each, no folder's name has a line end in it). */
    fun list(name: String): List<String> = get(name)?.lines()?.filter { it.isNotEmpty() }.orEmpty()
    fun setList(name: String, l: List<String>) = set(name, l.joinToString("\n").ifEmpty { null })
}

/** Sign-ins, each in a file only this Windows user can read (DPAPI): the phone's SecureVault. */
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

    /** Siren was started once more since the last time asked: its window is wanted. */
    fun called(): Boolean { val now = call.lastModified(); return (now != seen).also { seen = now } }

    companion object {
        /** null: Siren already runs in [dir]; it is told to show itself. */
        fun of(dir: File): OnlyOne? {
            dir.mkdirs()
            val call = File(dir, "show")
            val c = FileChannel.open(File(dir, "running").toPath(), CREATE, WRITE)
            val l = runCatching { c.tryLock() }.getOrNull()
            if (l != null) return OnlyOne(c, l, call)
            c.close()
            call.writeText("")
            call.setLastModified(System.currentTimeMillis())
            return null
        }
    }
}
