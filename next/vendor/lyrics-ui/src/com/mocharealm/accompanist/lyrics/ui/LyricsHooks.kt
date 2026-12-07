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
}
