package com.oneuibook.siren.next.art

import java.io.File

// The PC reads and cuts no video yet, so no clip is taken (CanvasStore, MotionStore and MyMotionStore then keep the still cover).

object ClipStrip {
    const val STILL_MAX = 720
    @Suppress("UNUSED_PARAMETER") fun firstPicture(src: File, dst: File, maxPx: Int = STILL_MAX): Boolean = false
    @Suppress("UNUSED_PARAMETER") fun videoOnly(src: File, dst: File): IntArray? = null
}

object ClipProbe { @Suppress("UNUSED_PARAMETER") fun read(f: File): MyMotionGate.Probe? = null }
