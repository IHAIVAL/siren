package com.oneuibook.siren.next.desktop.frame

import com.oneuibook.siren.next.desktop.ffi.cardLose
import com.oneuibook.siren.next.desktop.ffi.cardLost
import org.jetbrains.skiko.SkiaLayer
import javax.swing.SwingUtilities

/**
 * Direct3D takes the graphics card away from an app that runs: when its driver is updated or starts itself again, when the PC wakes
 * up, when a laptop goes over to its other card. Skiko does not look at what Windows answers to a frame (0.156.1, `swap`): it goes
 * on, each frame is done at once, and the window keeps the picture it had, for good. So it is asked after every frame, and what
 * draws the window is made anew, on the same card; lost again and again, by the next way Skiko has.
 *
 * Everything on the window's thread, where Skiko makes its frames and lets go of the card.
 */
class LostCard internal constructor(private val why: () -> String?, private val anew: (same: Boolean) -> Unit,
                                    private val later: (() -> Unit) -> Unit = { SwingUtilities.invokeLater(it) }, private val now: () -> Long = System::nanoTime) {
    constructor(layer: () -> SkiaLayer?) : this({ layer()?.let(SkikoInside::device)?.let(::cardLost) }, { same -> layer()?.let { SkikoInside.anew(it, same); it.renderImmediately() } })

    private val times = ArrayList<Long>()
    private val reasons = LinkedHashSet<String>()
    private var waits = false
    private var failed: Throwable? = null

    /** After a frame. What it finds is mended after it: a frame's drawing is not taken away from under it. */
    fun look() {
        if (waits || failed != null) return
        // (without the names inside Skiko it is as it was before: said once, and not asked again)
        val reason = try { why() } catch (e: Throwable) { failed = e; null } ?: return
        waits = true
        times += now()
        reasons += reason
        later {
            waits = false
            runCatching { anew(times.count { now() - it < WITHIN_NS } < OFTEN) }.onFailure { failed = it }
        }
    }

    /** How often; for the app's own check. */
    val count: Int get() = times.size

    /** For the report; null: never lost. */
    fun says(): String? = listOfNotNull(
        if (times.isEmpty()) null else "the card was lost ${times.size} times: ${reasons.joinToString()}",
        failed?.let { "a lost card is not seen: $it" },
    ).joinToString("; ").ifEmpty { null }

    companion object {
        /** As often as this [WITHIN_NS]: the card is not to be had, or what is drawn breaks it. */
        private const val OFTEN = 3
        private const val WITHIN_NS = 60_000_000_000L

        /** For the app's own check: the card of [layer] breaks. */
        fun lose(layer: SkiaLayer) = cardLose(SkikoInside.device(layer) ?: error("Direct3D does not draw"))
    }
}

/** What Skiko keeps to itself, by its names in 0.156.1 (LostCardTest looks whether they are there). */
internal object SkikoInside {
    private val ways = SkiaLayer::class.java.getDeclaredField("frameDriverManager").apply { isAccessible = true }
    private val driver = ways.type.getMethod("getCurrent").apply { isAccessible = true }
    private val next = ways.type.getMethod("findNextWorkingRenderApi", Boolean::class.javaPrimitiveType).apply { isAccessible = true }
    private val producer = Class.forName("org.jetbrains.skiko.renderer.FrameDriver").getDeclaredField("producer").apply { isAccessible = true }
    private val renderer = producer.type.getDeclaredField("renderer").apply { isAccessible = true }
    private val direct = Class.forName("org.jetbrains.skiko.renderer.Direct3DRenderer")
    private val held = direct.getDeclaredField("device").apply { isAccessible = true }
    private val device = direct.getDeclaredMethod("getDirectXDevice", Long::class.javaPrimitiveType).apply { isAccessible = true }

    /** Direct3D's device that draws [layer] now; null: nothing draws it, or something else does. */
    fun device(layer: SkiaLayer): Long? {
        val r = driver.invoke(ways.get(layer))?.let { renderer.get(producer.get(it)) } ?: return null
        if (!direct.isInstance(r)) return null
        return held.getLong(r).takeIf { it != 0L }?.let { device.invoke(r, it) as Long }
    }

    /** Lets go of what draws [layer] and makes it again, the [same] way first, else from the next one on: as Skiko does after a frame that failed. */
    fun anew(layer: SkiaLayer, same: Boolean) { next.invoke(ways.get(layer), same) }
}
