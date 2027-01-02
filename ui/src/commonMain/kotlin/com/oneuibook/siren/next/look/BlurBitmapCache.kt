package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.util.LruCache
import java.util.Collections
import java.util.WeakHashMap

/**
 * MusicBackgroundEffect's caches: blurred covers (by bytes), colours, glows, tints and whole states (by count), all
 * keyed on the cover's picture ([contentKey]) and, where the size matters, the size. A cover played again, or the same
 * cover under another song, is ready at once.
 *
 * Bitmaps dropped from the cache are not recycled: one may still be in a frame being drawn (a display list); dropping
 * the reference lets the system free it.
 */
object BlurBitmapCache {
    /** At most this many bytes of blurred covers (a 1/32 share of the app's heap, 4 to 12 MB). */
    @JvmStatic
    val blurBytes: Int = (Runtime.getRuntime().maxMemory() / 32).coerceIn(4L shl 20, 12L shl 20).toInt()

    val blurs: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(blurBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }
    val colors = LruCache<String, ExtractedColors>(96)
    val glows = LruCache<String, GlowConfig>(96)
    val tints = LruCache<String, TintConfig>(96)
    val states = LruCache<String, BackgroundState>(12)

    /** Counts for the tests and the performance report: work done and work saved. */
    @JvmField @Volatile var blurBuilds = 0
    @JvmField @Volatile var colorBuilds = 0
    @JvmField @Volatile var stateHits = 0
    @JvmField @Volatile var stateBuilds = 0

    /** Keys already worked out, per bitmap object (the key reads 256 pixels: once per bitmap, not per frame). */
    private val keys: MutableMap<Bitmap, String> = Collections.synchronizedMap(WeakHashMap())

    /**
     * A name for the picture in [b]: its size and a 16 x 16 grid of its pixels. The same cover, whichever song or bitmap
     * it comes in, has the same name; another cover (almost surely) another.
     */
    @JvmStatic
    fun contentKey(b: Bitmap): String {
        keys[b]?.let { return it }
        val t = com.oneuibook.siren.next.ci.FrameStats.begin("cover.key")
        val w = b.width
        val h = b.height
        var x = 1125899906842597L xor (w.toLong() shl 20) xor h.toLong()
        for (j in 0 until 16) for (i in 0 until 16) {
            x = 31 * x + b.getPixel(minOf(w - 1, (2 * i + 1) * w / 32), minOf(h - 1, (2 * j + 1) * h / 32))
        }
        val k = java.lang.Long.toHexString(x)
        keys[b] = k
        com.oneuibook.siren.next.ci.FrameStats.end("cover.key", t)
        return k
    }

    /** Bytes held by the blurred covers now (the performance report). */
    @JvmStatic
    fun blurBytesUsed(): Int = blurs.size()

    /** Everything dropped, counts back to 0 (tests). */
    @JvmStatic
    fun clear() {
        blurs.evictAll(); colors.evictAll(); glows.evictAll(); tints.evictAll(); states.evictAll()
        keys.clear()
        blurBuilds = 0; colorBuilds = 0; stateHits = 0; stateBuilds = 0
    }
}
