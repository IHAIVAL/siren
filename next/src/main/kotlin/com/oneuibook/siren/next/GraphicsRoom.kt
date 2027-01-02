package com.oneuibook.siren.next

import android.content.Context
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.hardware.HardwareBuffer
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Build
import android.os.SystemClock
import android.view.Display
import com.oneuibook.siren.next.look.Moving
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * docs/STUTTER_ROUND5_PLAN.md §11-5 F3. Android keeps what an app's screens are drawn from on the graphics side, up to a limit that goes by
 * the largest display it knows of as the app starts, and for good by any larger surface the app draws on later (AOSP's CacheManager).
 * Started while a foldable is folded, that is the small screen's: on the 폴드 울트라 as much as 110 MB, where the same app once
 * unfolded has 192. Over the limit every frame makes its pictures anew, which is what the lyrics' way seems to do there (a guess
 * from its record, not proven).
 *
 * So once a process, at a rest after its first frame, one empty frame as large as the largest built-in display is drawn where
 * nobody sees it, and let go. Public API only; where Android does not tell of a display that is off, or the frame fails, nothing
 * else happens and the frame record says so. It takes no memory of its own but for that moment: a limit, not a size.
 */
internal object GraphicsRoom {
    data class Size(val w: Int, val h: Int) {
        val area: Long get() = w.toLong() * h
        override fun toString() = "$w x $h"
    }

    /** The largest built-in display, off ones too (null: not told, [why]), and the largest of those that are on: the system has counted these. */
    internal class Displays(val builtIn: Size?, val on: Size?, val why: String = "")

    private val begun = AtomicBoolean()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var displays: Displays? = null
    @Volatile private var window: Size? = null
    @Volatile private var widest: Size? = null
    @Volatile private var did = "not yet"

    /** The app's window is this large now. */
    fun window(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val now = Size(w, h)
        window = now
        if (now.area > (widest?.area ?: 0L)) widest = now
    }

    /** The first frame is on the screen: the empty one follows at the first rest. Once a process, however often it is said. */
    fun shown(c: Context, then: (Context) -> Unit = ::make) {
        if (!begun.compareAndSet(false, true)) return
        val app = c.applicationContext
        if (outThisTime(app)) { did = "left out, its turn"; return }
        scope.launch { delay(AFTER_MS); Moving.rest(); then(app) }
    }

    /** Settings > Debug, test builds: every other start goes without the frame, for [FirstWays][com.oneuibook.siren.next.ci.FirstWays] to compare. Off as ever. */
    @Volatile var turns = false
        private set
    private fun prefs(c: Context) = c.getSharedPreferences("graphics_room", Context.MODE_PRIVATE)
    fun turns(c: Context): Boolean = prefs(c).getBoolean(TURNS, false).also { turns = it }
    /** From the next start on, which goes without. */
    fun setTurns(c: Context, on: Boolean) { turns = on; prefs(c).edit().putBoolean(TURNS, on).putBoolean(DRAWN, true).apply() }
    private fun outThisTime(c: Context): Boolean {
        if (BuildConfig.BUILD_TYPE == "release" || !turns(c)) return false
        val out = prefs(c).getBoolean(DRAWN, true)
        prefs(c).edit().putBoolean(DRAWN, !out).apply()
        return out
    }

    /** What was done about it, in a word or two: "drawn", "not yet", "left out". */
    val state: String get() = did.substringBefore(',')

    /** The one frame of this process is kept back: [GraphicsCheck][com.oneuibook.siren.next.ci.GraphicsCheck] measures before it and after it. False: it is too late. */
    fun hold(): Boolean = begun.compareAndSet(false, true).also { if (it) did = "kept back for the comparison" }

    /** In a process begun as the phone is now, the frame would be drawn: a larger built-in display is off. */
    fun matters(c: Context): Boolean = runCatching { look(c).let { d -> (d.builtIn?.area ?: 0L) > (d.on?.area ?: 0L) } }.getOrDefault(false)

    /** It was drawn in this process. */
    val drawn: Boolean get() = did.startsWith("drawn")

    /** For the frame record: what there is, and what was done about it. */
    fun line(): String {
        val d = displays
        return "graphics room: largest built-in display ${d?.builtIn ?: "not told"}, of those on ${d?.on ?: "not told"}, window ${window ?: "not told"}, " +
            "largest drawn by this process ${widest ?: "not told"}; a frame of the largest display's size: $did\n"
    }

    internal fun make(c: Context, look: (Context) -> Displays = ::look, draw: (Size) -> Unit = ::emptyFrame) {
        did = try {
            val d = look(c).also { displays = it }
            val most = d.builtIn
            when {
                most == null -> "not possible, ${d.why}"
                most.area <= maxOf(d.on?.area ?: 0L, widest?.area ?: 0L) -> "not needed"
                else -> {
                    val t = SystemClock.elapsedRealtimeNanos()
                    draw(most)
                    String.format(Locale.US, "drawn, in %.1f ms", (SystemClock.elapsedRealtimeNanos() - t) / 1e6)
                }
            }
        } catch (e: Throwable) { "not possible, ${e.javaClass.simpleName}" }
    }

    private fun largest(all: Array<Display>): Size? = all.flatMap { it.supportedModes.toList() + it.mode }.map { Size(it.physicalWidth, it.physicalHeight) }.maxByOrNull { it.area }

    private fun look(c: Context): Displays {
        val m = c.getSystemService(DisplayManager::class.java) ?: return Displays(null, null, "no displays")
        val on = largest(m.displays)
        if (Build.VERSION.SDK_INT < 36 || Build.VERSION.SDK_INT_FULL < Build.VERSION_CODES_FULL.BAKLAVA_1) return Displays(null, on, "Android tells of a display that is off from 16 QPR2 on")
        val all = largest(m.getDisplays(DisplayManager.DISPLAY_CATEGORY_BUILT_IN_DISPLAYS))
        return Displays(all, on, if (all == null) "no built-in display told" else "")
    }

    /** (All renderers of a process draw on one thread and share its limit, the window's too.) */
    private fun emptyFrame(s: Size) {
        val to = ImageReader.newInstance(s.w, s.h, PixelFormat.RGBA_8888, 2, HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT)
        try {
            val r = HardwareRenderer()
            try {
                r.setContentRoot(RenderNode("room").apply { setPosition(0, 0, s.w, s.h) })
                r.setSurface(to.surface)
                r.start()
                val said = r.createRenderRequest().setWaitForPresent(true).syncAndDraw()
                check(said and (HardwareRenderer.SYNC_LOST_SURFACE_REWARD_IF_FOUND or HardwareRenderer.SYNC_CONTEXT_IS_STOPPED) == 0)
            } finally { r.destroy() }
        } finally { to.close() }
    }

    /** The app's own first moments go before it. */
    private const val AFTER_MS = 2_000L
    private const val TURNS = "turns"
    /** The last start that took a turn drew it. */
    private const val DRAWN = "drawn_last"

    internal fun clearForTest() { begun.set(false); displays = null; window = null; widest = null; did = "not yet"; turns = false }
}
