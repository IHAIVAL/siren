package com.oneuibook.siren.next.share

import com.oneuibook.siren.next.core.ffi.SoundFile
import com.oneuibook.siren.next.local.LocalSong
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * How this device gets at the user's own songs, for sharing (docs/SHARE_SOUND_PLAN.md 5, 6): the phone's
 * share/PhoneFiles, the PC's desktop/…/share/PcFiles. Only [barred] is for the main thread.
 */
interface ShareFiles {
    enum class Barred {
        /** Music servers are not asked on the network there is now. */
        WIFI,
        /** Its server can't be had. */
        AWAY,
    }

    /** Why [song] can't be read now; null: it can. */
    fun barred(song: LocalSong): Barred?

    /** [song] open for its sound. */
    fun sound(song: LocalSong): Sounding

    /** [song]'s bytes, to be sent on. */
    fun bytes(song: LocalSong): SongBytes

    /** [shut] ends whatever waits for its bytes. */
    class Sounding(val file: SoundFile, val shut: () -> Unit)
}

/** A song file as it is. */
interface SongBytes : AutoCloseable {
    val size: Long

    /** Up to [n] bytes from [at] on; none at the end. */
    fun read(at: Long, n: Int): ByteArray
}

/** [size] bytes of [c] from [from] on; closing it closes [file]. */
internal class FileBytes(private val c: FileChannel, private val from: Long, override val size: Long, private val file: AutoCloseable) : SongBytes {
    override fun read(at: Long, n: Int): ByteArray {
        val b = ByteBuffer.allocate(minOf(n.toLong(), size - at).coerceAtLeast(0).toInt())
        while (b.hasRemaining()) if (c.read(b, from + at + b.position()) < 0) break
        return b.array().copyOf(b.position())
    }
    override fun close() = file.close()

    companion object {
        fun of(f: File): SongBytes = FileInputStream(f).let { FileBytes(it.channel, 0, it.channel.size(), it) }
    }
}

/** There is no room for a copy of the song. */
internal class NoRoom : IOException()

/** What stays free on this device. */
private const val SPARE = 50_000_000L

/** All of it copied [to] a file; if that fails, or [done] (how far it is, 0..1) throws to stop it, no half of one is left. Off the main thread. */
internal fun SongBytes.into(to: File, room: (File) -> Long = File::getUsableSpace, done: (Float) -> Unit = {}) {
    if (room(to.parentFile!!) < size + SPARE) throw NoRoom()
    var whole = false
    try {
        to.outputStream().use { out ->
            var at = 0L
            while (at < size) {
                val b = read(at, 256 * 1024)
                if (b.isEmpty()) throw IOException("ended at $at of $size")
                out.write(b)
                at += b.size
                done((at.toFloat() / size).coerceAtMost(1f))
            }
        }
        whole = true
    } finally { if (!whole) to.delete() }
}
