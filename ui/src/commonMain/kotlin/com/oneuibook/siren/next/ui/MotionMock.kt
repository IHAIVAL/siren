package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * MOCK ONLY (small-motion round, user 12-23 "탐색" → "ㅇㅇ"): one switch between today's small movements ([mode] 0) and
 * the candidates filmed beside them (1): the source toggle, the ⋮ menu, the ⏯ icon, the title at a song change. Never to main.
 */
object MotionMock {
    var mode by mutableIntStateOf(0)
    /** 0: the two icons cross in size and light; 1: the bars turn into the triangle. */
    var icon by mutableIntStateOf(0)
    /** Whether the title turns to the incoming song as a slide starts (1), or when the song is shown (0). */
    var early by mutableIntStateOf(1)
    /** Filming only: the blotch dissolve's mask from the CPU (a software canvas cannot draw a runtime shader). */
    @Volatile var softMask = false
    /** The curve of the candidates: fast at first, no overshoot. */
    val OUT = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val IN_OUT = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
    const val MS = 250
    const val CLOSE_MS = 150
    /** A way out: slow at first. */
    val IN = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    /** The title's way out ([IN]) and in ([OUT]), and how far it moves (dp). */
    @Volatile var TEXT_OUT_MS = 120
    @Volatile var TEXT_IN_MS = 180
    const val TEXT_DP = 4f
    /** ⏯'s time: the two glyphs crossing (ease in and out), and the one shape turning ([OUT]). */
    @Volatile var ICON_MS = 250
    @Volatile var MORPH_MS = 200
}
