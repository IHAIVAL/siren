package com.oneuibook.siren.next.ci

import android.os.Build
import android.os.Handler
import android.view.SurfaceControl
import android.view.Window

/**
 * docs/STUTTER_ROUND5_PLAN.md W0-7: whose fault a late frame was as Android itself says (Android 16 on): the app's, or that of
 * what puts the windows together. It says so a while after the frame, by the frame's number ([android.view.FrameMetrics.FRAME_TIMELINE_VSYNC_ID]);
 * what the frame was of is kept until then.
 */
internal object SystemJank {
    /** What was said of the frames of the movements of one name. Guarded by [SystemJank]. */
    class Sum { var of = 0; var app = 0; var composer = 0; var other = 0 }

    const val APP = 2
    const val COMPOSER = 1
    const val OTHER = 4
    private const val KEPT = 512

    /** null: not asked yet; "" it is told; else why it is not. */
    @Volatile var why: String? = null
        private set
    private var window: Window? = null
    /** Android stops telling once this is let go. */
    private var asked: SurfaceControl.OnJankDataListenerRegistration? = null

    /** The frames that wait to be told of, and what was told of those not seen yet: by number. */
    private val frames = kept<List<Sum>>()
    private val told = kept<Int>()
    private fun <V> kept() = object : LinkedHashMap<Long, V>() { override fun removeEldestEntry(e: MutableMap.MutableEntry<Long, V>) = size > KEPT }

    /** Asks for [w]'s frames, once it has a surface; told on [h]'s thread. Main thread. */
    fun start(w: Window, h: Handler) {
        if (Build.VERSION.SDK_INT < 36) { why = "needs Android 16"; return }
        if (window === w) return
        val decor = w.decorView
        if (!decor.isAttachedToWindow) { decor.post { if (decor.isAttachedToWindow) start(w, h) }; return }
        window = w
        why = runCatching {
            asked?.removeAfter(0L)
            val root = w.rootSurfaceControl ?: return@runCatching "the window has no surface"
            asked = root.registerOnJankDataListener({ h.post(it) }) { l -> for (d in l) came(d.vsyncId, d.jankType) }
            ""
        }.getOrElse { it.javaClass.simpleName }
    }

    /** The frame [id] was of the movements [of]. */
    @Synchronized fun frame(id: Long, of: List<Sum>) {
        if (id <= 0L || of.isEmpty()) return
        val kind = told.remove(id)
        if (kind == null) frames[id] = of else for (s in of) count(s, kind)
    }

    /** Android says [kind] of the frame [id]. */
    @Synchronized internal fun came(id: Long, kind: Int) {
        val of = frames.remove(id)
        if (of == null) told[id] = kind else for (s in of) count(s, kind)
    }

    private fun count(s: Sum, kind: Int) {
        s.of++
        if (kind and APP != 0) s.app++
        if (kind and COMPOSER != 0) s.composer++
        if (kind and OTHER != 0) s.other++
    }

    /** "app 38, composer 2, other 0 of 45"; "" where nothing was told. */
    @Synchronized fun joined(sums: Collection<Sum>): Sum = Sum().also { all -> for (s in sums) { all.of += s.of; all.app += s.app; all.composer += s.composer; all.other += s.other } }

    @Synchronized fun line(s: Sum): String = if (s.of == 0) "" else "app ${s.app}, composer ${s.composer}, other ${s.other} of ${s.of}"

    /** For the record's head, where it is not told: "the system's word on late frames: not available (needs Android 16)". */
    fun head(): String = why?.takeIf { it.isNotEmpty() }?.let { "the system's word on late frames: not available ($it)\n" } ?: ""

    /** A new record begins: what still comes of the old one's frames counts nowhere. */
    @Synchronized fun reset() { frames.clear(); told.clear() }
}
