package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.playback.ClipEngine
import com.oneuibook.siren.next.playback.ClipFacts
import com.oneuibook.siren.next.playback.ClipPictures
import com.sun.jna.Pointer
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** Windows' decoder made up: a file's clip is [count] pictures [every] ms apart, the n-th one all of [colour] n. */
class FakeClips(val w: Int = 200, val h: Int = 200, val count: Int = 5, val every: Long = 40L) : ClipEngine {
    /** The files opened, how many of them are open now, and the sizes the pictures were drawn in. */
    val opened = CopyOnWriteArrayList<String>()
    val open = AtomicInteger()
    val sizes = CopyOnWriteArrayList<Pair<Int, Int>>()
    val read = AtomicInteger()
    /** Every picture is the last one's colour: nothing in it changes. */
    @Volatile var still = false
    /** Every picture is of this colour instead of its number's. */
    @Volatile var all: Int? = null
    /** So many tries more fail. */
    val broken = AtomicInteger()

    override fun facts(file: File) = ClipFacts("avc1", w, h, count * every, count, hdr = false)

    override fun bare(from: File, to: File): ClipFacts { from.copyTo(to, overwrite = true); return facts(from) }

    override fun open(file: File): ClipPictures {
        opened += file.name
        if (broken.getAndUpdate { maxOf(0, it - 1) } > 0) throw IOException("broken")
        open.incrementAndGet()
        return object : ClipPictures {
            private var n = -1
            private var shut = false
            override val w = this@FakeClips.w
            override val h = this@FakeClips.h
            override fun next(): Long {
                check(!shut)
                n++
                if (n == count) { n = -1; return -1 }
                read.incrementAndGet()
                return n * every
            }
            override fun seek(ms: Long) { n = -1 }
            override fun draw(at: Long, pitch: Int, w: Int, h: Int) {
                check(!shut && n >= 0)
                sizes += w to h
                val line = IntArray(w) { all ?: colour(if (still) count - 1 else n) }
                for (y in 0 until h) Pointer(at).write(y.toLong() * pitch, line, 0, w)
            }
            override fun close() { shut = true; open.decrementAndGet() }
        }
    }

    companion object {
        /** (a green no cover here has) */
        fun colour(n: Int): Int = 0xFF000000.toInt() or ((60 + 40 * n) shl 8)
        /** Which picture has [c]; -1: none. */
        fun number(c: Int): Int = if (c and 0xFF00FF == 0 && c shr 8 and 0xFF >= 60) ((c shr 8 and 0xFF) - 60) / 40 else -1
    }
}
