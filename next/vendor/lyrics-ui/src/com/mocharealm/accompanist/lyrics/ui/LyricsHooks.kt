package com.mocharealm.accompanist.lyrics.ui

/**
 * (Siren, 2.0.0 b68 item 13 K1–K2) What the app can see and switch inside the lyrics' drawing, for its frame record:
 *  - [begin] / [end]: the library's own trace points (measure, drawMesh, rasterizeLine, prefetchTexture, layerCache, …)
 *    also become the app's named frame sections. Unset, only android.os.Trace sees them, as published.
 *  - [probe]: one suspect switched off at a time, to measure what it costs on a device ([PROBE_NONE] = as published).
 */
object LyricsHooks {
    const val PROBE_NONE = 0
    /** The viewport's top / bottom fade and its own layer off (the lines drawn straight, SrcOver). */
    const val PROBE_NO_FADE = 1
    /** The sung line's translation caption drawn without its own layer (no lit part). */
    const val PROBE_NO_CAPTION_FILL = 2
    /** (2.0.1 b69 L4 b) The captions never read the clock: all drawn dim, nothing lit ("번역 고정"). */
    const val PROBE_CAPTION_FROZEN = 3
    /** (L4 b) The line bands drawn without a graphics layer each. */
    const val PROBE_NO_LINE_LAYERS = 4
    /** (L4 b) The lines' glow off. */
    const val PROBE_NO_GLOW = 5
    /** (L4 b) Switched by the app: no new hidden web page (lyrics search, video) while it is on. */
    const val PROBE_WEB_HOLD = 6
    /** How many probes there are, [PROBE_NONE] included. */
    const val PROBES = 7

    @JvmField @Volatile var begin: ((String) -> Long)? = null
    @JvmField @Volatile var end: ((String, Long) -> Unit)? = null
    /** (2.0.1 L4 b: Compose state, so lines already on screen follow a switch made while they are shown) */
    private val probeState = androidx.compose.runtime.mutableIntStateOf(PROBE_NONE)
    var probe: Int
        get() = probeState.intValue
        set(v) { probeState.intValue = v }

    /** (Siren 3.15.0) False: nothing of the lines is blurred (the sung words' glow, a caption coming and going), for a measurement. */
    private val blurState = androidx.compose.runtime.mutableStateOf(true)
    var blurs: Boolean
        get() = blurState.value
        set(v) { blurState.value = v }

    /**
     * (2.0.1 b69 item 2 L1/L4) Caption rows (translation or pronunciation) drawn since the app last read it: with the
     * clock read only for the sung line, a frame draws about as many as lines are sung. Main thread.
     */
    @JvmField var captionDraws: Long = 0
    /**
     * (2.0.1 b69 item 2 L1) Of [captionDraws], those that read the clock: each one is drawn again at the next frame, the
     * rest only when something else changes. Main thread.
     */
    @JvmField var captionClockReads: Long = 0

    /** (Siren 3.15.0) Waits until the app stands still for a while; asked before a line beyond the view's foot is made. Null: never waits. */
    @JvmField @Volatile var rest: (suspend () -> Unit)? = null

    /** (2.0.1 b69 item 2 L4 (a)) Line bands with their own graphics layer on screen now. Main thread. */
    @JvmField var lineLayers: Int = 0

    /** (L4 (a)) Lines rasterized (their glyph pages made) since the app last read it, and those pages' bytes. */
    @JvmField val rasterized = java.util.concurrent.atomic.AtomicLong()
    @JvmField val rasterBytes = java.util.concurrent.atomic.AtomicLong()
    /** (Siren 2.0.3 R4) Line rasters evicted before they were ever drawn (made for nothing). */
    @JvmField val evictedUnused = java.util.concurrent.atomic.AtomicLong()
    /** (Siren, 12-25) Times lines on screen gave way to the same lyrics laid out again with none of their pictures made: they blink. */
    @JvmField val blanked = java.util.concurrent.atomic.AtomicLong()
    /** (Siren 3.15.0) Bytes of line pictures held now, all pages together. */
    @JvmField val heldBytes = java.util.concurrent.atomic.AtomicLong()

    /** Every page's line pictures, for [letGo]; a page that is gone drops out by itself. */
    internal val pages: MutableSet<com.mocharealm.accompanist.lyrics.ui.internal.rendering.LyricsRenderResources> =
        java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(java.util.WeakHashMap()))

    /**
     * (Siren 3.15.0) The system wants memory: a page on screen keeps only the pictures of the lines it shows, one that
     * stands hidden keeps none, and the app must not show that one again (its lines would stay empty).
     */
    fun letGo() { synchronized(pages) { pages.toList() }.forEach { it.letGo() } }
}
