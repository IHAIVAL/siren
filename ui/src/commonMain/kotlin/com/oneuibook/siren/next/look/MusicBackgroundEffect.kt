package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.function.BooleanSupplier
import java.util.function.Consumer

/**
 * MusicBackgroundEffect: the module's entry. A player hands it a song's id and cover and the background's size; it
 * gives back a [BackgroundState] with everything made from that cover (blur for that size, colours, glows, tint), and
 * draws it with a [MusicBackgroundRenderer].
 *
 * The order for a new song: the cover's key ([BlurBitmapCache.contentKey]); the blur from the cache or made; the colours
 * from the cache or extracted; the glows; the tint, worked out from a small drawing of blur and glow; then the state,
 * which is cached by cover and size. All of it on one worker thread below the UI's priority, never in a draw, and
 * asked for once however many callers wait for it. A cover already done (played before, the same album) is ready at
 * once ([cached]).
 *
 * The caller keeps what it shows until the new state is there and checks the answer is still wanted (the song may have
 * changed again meanwhile); [MusicBackgroundView] does that with request ids, [NowPlaying] with the cover on screen.
 */
object MusicBackgroundEffect {
    private val WORK: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "siren-bg-effect").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }
    }
    private val MAIN = Handler(Looper.getMainLooper())
    /** States on their way, by key, with the callers waiting (main thread only). */
    private val pending = HashMap<String, MutableList<Consumer<BackgroundState?>>>()

    /** Build at once on the calling thread (the unit tests, which look at a frame right after asking). */
    @JvmField var inline = false

    /** Side of the small drawing the tint is worked out from (its short side). */
    private const val SAMPLE = 36

    /** The key of the state for [cover] at [w] x [h] px, [density], theme. */
    @JvmStatic
    fun key(cover: Bitmap, w: Int, h: Int, density: Float, dark: Boolean): String =
        AlbumBlurGenerator.key(BlurBitmapCache.contentKey(cover), w, h, density) + if (dark) "|d" else "|l"

    /** The state if it is ready (no work); for [trackId]. */
    @JvmStatic
    fun cached(trackId: String?, cover: Bitmap, w: Int, h: Int, density: Float, dark: Boolean): BackgroundState? {
        if (cover.isRecycled) return null
        val s = BlurBitmapCache.states.get(key(cover, w, h, density, dark)) ?: return null
        BlurBitmapCache.stateHits++
        return s.copy(trackId = trackId ?: "", artwork = cover)
    }

    /**
     * Asks for the state: [done] gets it on the main thread (null when the cover could not be read). At once when it is
     * cached (or [inline]). [stillWanted] is asked on the worker before the work starts: false (a song skipped past)
     * and nothing is made.
     */
    @JvmStatic
    @JvmOverloads
    fun request(trackId: String?, cover: Bitmap, w: Int, h: Int, density: Float, dark: Boolean,
                done: Consumer<BackgroundState?>, stillWanted: BooleanSupplier? = null) {
        cached(trackId, cover, w, h, density, dark)?.let { done.accept(it); return }
        if (inline) { done.accept(runCatching { build(trackId, cover, w, h, density, dark) }.getOrNull()); return }
        val key = key(cover, w, h, density, dark)
        val waiting = pending[key]
        if (waiting != null) { waiting += done; return }
        pending[key] = mutableListOf(done)
        WORK.execute {
            val s = if (stillWanted != null && !stillWanted.asBoolean) null
                    else runCatching { build(trackId, cover, w, h, density, dark) }.getOrNull()
            MAIN.post {
                val list = pending.remove(key) ?: return@post
                for (cb in list) cb.accept(s)
            }
        }
    }

    /**
     * Makes the state now, on this thread (the worker; tests). Not [keep]: for one drawing only (a [Stage] that is still);
     * the twelve states kept stay the player's.
     */
    @JvmStatic
    @JvmOverloads
    fun build(trackId: String?, cover: Bitmap, w: Int, h: Int, density: Float, dark: Boolean, keep: Boolean = true): BackgroundState {
        val ww = w.coerceAtLeast(1)
        val hh = h.coerceAtLeast(1)
        val coverKey = BlurBitmapCache.contentKey(cover)
        val key = AlbumBlurGenerator.key(coverKey, ww, hh, density) + if (dark) "|d" else "|l"
        BlurBitmapCache.states.get(key)?.let { BlurBitmapCache.stateHits++; return it.copy(trackId = trackId ?: "", artwork = cover) }
        val colors = AlbumColorExtractor.extract(cover, coverKey)
        val blurred = AlbumBlurGenerator.blurFor(cover, coverKey, ww, hh, density, colors)
        val glow = GlowGradientGenerator.generate(colors, coverKey)
        val tint = BlurBitmapCache.tints.get(key) ?: BackgroundTintLayer.compute(sample(blurred, glow, ww, hh), colors, dark)
            .also { BlurBitmapCache.tints.put(key, it) }
        // (kept without the cover: the cache holds the small pictures only, the cover is the caller's)
        val s = BackgroundState("", null, blurred, colors, glow, tint, key)
        if (keep) { BlurBitmapCache.states.put(key, s); BlurBitmapCache.stateBuilds++ }
        return s.copy(trackId = trackId ?: "", artwork = cover)
    }

    /** Blur and glow drawn small, in the background's shape: what the tint is measured on. */
    @JvmStatic
    fun sample(blurred: Bitmap, glow: GlowConfig, w: Int, h: Int): Bitmap {
        val sw: Int
        val sh: Int
        if (w <= h) { sw = SAMPLE; sh = (SAMPLE * h / w.toFloat()).toInt().coerceIn(SAMPLE, SAMPLE * 4) }
        else { sh = SAMPLE; sw = (SAMPLE * w / h.toFloat()).toInt().coerceIn(SAMPLE, SAMPLE * 4) }
        val out = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val r = RectF(0f, 0f, sw.toFloat(), sh.toFloat())
        // (the glows placed for the real size's shape: the drawing is the same shape)
        BlurBackgroundLayer().draw(c, r, blurred, 1f)
        GlowBackgroundLayer().draw(c, r, glow, 1f)
        return out
    }
}
