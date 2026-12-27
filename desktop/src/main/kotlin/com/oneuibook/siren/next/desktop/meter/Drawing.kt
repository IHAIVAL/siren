package com.oneuibook.siren.next.desktop.meter

import androidx.compose.ui.awt.ComposeWindow
import com.oneuibook.siren.next.desktop.frame.LostCard
import org.jetbrains.skia.Canvas
import org.jetbrains.skiko.ExperimentalSkikoApi
import org.jetbrains.skiko.GraphicsApi
import org.jetbrains.skiko.OS
import org.jetbrains.skiko.SkiaLayer
import org.jetbrains.skiko.SkiaLayerAnalytics
import org.jetbrains.skiko.SkiaLayerAnalytics.DeviceAnalytics
import org.jetbrains.skiko.SkiaLayerAnalytics.RendererAnalytics
import org.jetbrains.skiko.SkikoRenderDelegate
import java.awt.Component
import java.awt.Container
import java.awt.GraphicsConfiguration
import java.util.Locale

/**
 * What draws the window: by which of Windows' ways and on which graphics card, given to the window when it is made
 * ([com.oneuibook.siren.next.desktop.SirenWindow]). Skia tries the ways one after the other and ends with drawing on the processor,
 * which is slow whatever the app does.
 */
@OptIn(ExperimentalSkikoApi::class)
class Drawing(private val thread: WindowThread, private val frames: FrameMeter) : SkiaLayerAnalytics {
    @Volatile private var way: GraphicsApi? = null
    @Volatile private var card: String? = null
    private val tried = LinkedHashSet<GraphicsApi>()
    @Volatile private var window: ComposeWindow? = null
    private var pictures = 0
    /** What was recorded last, in pixels. */
    private var size = 0 to 0
    private var rated = 0L
    /** What draws the window can go away under it. */
    val lost = LostCard { window?.let(::layer) }

    /** Called with the first frame that is on the screen, on the window's thread. */
    var onFirst: () -> Unit = {}

    /** For the app's own check: called with the size of each picture once it is on the screen. */
    @Volatile internal var each: ((Int, Int) -> Unit)? = null

    override fun renderer(skikoVersion: String, os: OS, api: GraphicsApi): RendererAnalytics {
        synchronized(tried) { tried += api }
        way = api
        card = null
        return RendererAnalytics.Empty
    }

    override fun device(skikoVersion: String, os: OS, api: GraphicsApi, deviceName: String?): DeviceAnalytics {
        way = api
        card = deviceName
        return object : DeviceAnalytics {
            override fun beforeFrameRender() = thread.drawing()
            override fun afterFrameRender() {
                thread.drawn()
                // (a window that is not shown yet is drawn once for itself)
                if (window?.isShowing == true && pictures++ == 0) onFirst()
                each?.invoke(size.first, size.second)
                lost.look()
            }
        }
    }

    /** null: nothing drew yet. */
    val software: Boolean? get() = way?.let { it == GraphicsApi.SOFTWARE_COMPAT || it == GraphicsApi.SOFTWARE_FAST || card.orEmpty().contains("Basic Render", ignoreCase = true) }

    /** Times what is laid out and recorded in [w] from now on, and reads how often its screen changes. */
    fun on(w: ComposeWindow) {
        window = w
        layer(w)?.let { l ->
            val whole = l.renderDelegate ?: return@let
            l.renderDelegate = object : SkikoRenderDelegate {
                override fun onRender(canvas: Canvas, width: Int, height: Int, nanoTime: Long) {
                    // (a screen can be given another rate while the window stays on it)
                    if (nanoTime - rated > RATED) { rated = nanoTime; rate(w.graphicsConfiguration) }
                    if (each != null) size = width to height
                    thread.making()
                    try { whole.onRender(canvas, width, height, nanoTime) } finally { thread.made() }
                }
            }
        }
        rate(w.graphicsConfiguration)
        w.addPropertyChangeListener("graphicsConfiguration") { rate(w.graphicsConfiguration) }
    }

    /** For the app's own check: the graphics card goes away. */
    fun lose() = LostCard.lose(layer(window!!)!!)

    private fun rate(g: GraphicsConfiguration?) { g?.device?.displayMode?.refreshRate?.takeIf { it > 0 }?.let { frames.period = 1_000_000_000L / it } }

    private fun layer(c: Component): SkiaLayer? = c as? SkiaLayer ?: (c as? Container)?.components?.firstNotNullOfOrNull(::layer)

    fun lines(): List<String> {
        val before = synchronized(tried) { tried.filter { it != way } }
        val w = window
        val g = w?.graphicsConfiguration
        val k = g?.defaultTransform?.scaleX ?: 1.0
        fun px(dp: Int) = Math.round(dp * k)
        return listOf(
            "drawn by: ${way ?: "nothing yet"}, ${card ?: "no graphics card"}" + (if (before.isEmpty()) "" else ", not by ${before.joinToString()}") + lost.says()?.let { "; $it" }.orEmpty(),
            if (w == null || g == null) "window: none" else String.format(Locale.ROOT, "window: %dx%d dp, %dx%d px, scale %.2f, screen %dx%d px, %d Hz, %d screens",
                w.contentPane.width, w.contentPane.height, px(w.contentPane.width), px(w.contentPane.height), k, g.device.displayMode.width, g.device.displayMode.height, g.device.displayMode.refreshRate,
                java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.size),
        )
    }

    private companion object {
        /** How long what the screen said of its rate is believed, ns. */
        const val RATED = 2_000_000_000L
    }
}
