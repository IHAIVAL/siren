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

    @JvmField @Volatile var begin: ((String) -> Long)? = null
    @JvmField @Volatile var end: ((String, Long) -> Unit)? = null
    @JvmField @Volatile var probe: Int = PROBE_NONE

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

    /** (2.0.1 b69 item 2 L4 (a)) Line bands with their own graphics layer on screen now. Main thread. */
    @JvmField var lineLayers: Int = 0

    /** (L4 (a)) Lines rasterized (their glyph pages made) since the app last read it, and those pages' bytes. */
    @JvmField val rasterized = java.util.concurrent.atomic.AtomicLong()
    @JvmField val rasterBytes = java.util.concurrent.atomic.AtomicLong()
}
