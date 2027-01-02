package com.oneuibook.siren.next.browse

/** The list goes along under a row that is held near its top or its foot, the faster the nearer the edge. */
internal object EdgeScroll {
    const val EDGE_DP = 56f
    private const val SLOW_DP = 90f
    private const val FAST_DP = 1100f

    /** How fast, px/s, with the finger at [y] in a list seen from [top] to [foot] (px); less than none: up. */
    fun speed(y: Float, top: Float, foot: Float, density: Float): Float {
        val edge = EDGE_DP * density
        fun near(d: Float) = ((edge - d) / edge).coerceIn(0f, 1f).let { if (it <= 0f) 0f else (SLOW_DP + (FAST_DP - SLOW_DP) * it * it) * density }
        return if (y < (top + foot) / 2) -near(y - top) else near(foot - y)
    }
}
