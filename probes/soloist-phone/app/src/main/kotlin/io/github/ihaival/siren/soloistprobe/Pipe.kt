package io.github.ihaival.siren.soloistprobe

import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Reads what the sound stand-in writes (native/pulse.c): a head of 16 bytes, and after DATA the sound itself. */
class Pipe(private val from: InputStream, private val stopped: () -> Boolean) {
    enum class Kind { OPEN, DATA, PAUSE, FLUSH, CLOSE, VOLUME, UNDERRUN }
    var stream = 0; private set
    var a = 0; private set
    var b = 0; private set
    /** The sound of the last DATA, [a] bytes from the start. Used again for the next one: nothing keeps it. */
    val sound: ByteBuffer = ByteBuffer.allocate(MOST).order(ByteOrder.LITTLE_ENDIAN)
    private val head = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)

    /** The next message, or null when [stopped]. */
    fun next(): Kind? {
        if (!fill(head.array(), 16)) return null
        if (head.getInt(0) != MAGIC) throw IOException("the pipe lost its step")
        val k = head.getInt(4)
        stream = k ushr 16
        a = head.getInt(8)
        b = head.getInt(12)
        val kind = Kind.entries.getOrNull((k and 0xFFFF) - 1) ?: throw IOException("the pipe lost its step")
        if (kind == Kind.DATA) {
            if (a !in 0..MOST) throw IOException("the pipe lost its step")
            if (!fill(sound.array(), a)) return null
        }
        return kind
    }

    private fun fill(to: ByteArray, n: Int): Boolean {
        var at = 0
        while (at < n) {
            val k = from.read(to, at, n - at)
            if (k < 0 || stopped()) return false
            at += k
        }
        return true
    }

    companion object {
        const val MAGIC = 0x31524C53
        const val MOST = 1 shl 20
    }
}
