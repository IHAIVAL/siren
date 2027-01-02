package com.oneuibook.siren.next.layout

import kotlin.math.abs

/**
 * Where the grip of the panel beside the pages catches on its way (user 2027-01-02 17:34 KST "몇몇 주류 사이즈에 달라 붙었으면 좋겠는데",
 * "중간에 말이야", 17:36 "미디어 화면비를 보라고"): at the widths that show a tall clip whole, and at the widest. Everywhere between it stays
 * where it is let go. All in dp of the picture, which is as high in every width.
 */
object PaneStops {
    /** A Spotify Canvas. Some are narrower, 9:18 (17:37 "18:9도 가끔 있다"): the stop is then at that clip's own shape. */
    const val TALL = 9f / 16f
    /** Apple's tall moving cover. */
    const val COVER = 3f / 4f
    private const val NARROWEST = 0.4f
    /** The edge stands still on a stop while the finger is this near it, and goes there if it is let go here. */
    const val HOLD = 12f
    /** From here on the edge is at the finger again; between the two it is drawn from the one to the other, without a jump. */
    const val REACH = 28f
    /** Two nearer to each other than this are one: the end stays, then the narrow one. */
    const val APART = 36f

    /** The stops of a picture [h] high that can be [least] to [most] wide, the narrowest first; [clip]: the shape of the one it shows now, NaN none. */
    fun of(least: Float, most: Float, h: Float, clip: Float = Float.NaN): List<Float> {
        val tall = ((if (clip >= NARROWEST && clip < TALL) clip else TALL) * h).coerceAtLeast(least)
        return buildList {
            if (tall < most - APART) add(tall)
            if (COVER * h in tall + APART..most - APART) add(COVER * h)
            add(most)
        }
    }

    /** Where the edge is with the finger at [to]. [free]: the stop the finger took it from, which holds it again once it has been away ([away]). */
    fun edge(stops: List<Float>, to: Float, free: Float = Float.NaN): Float {
        val s = nearest(stops, to)
        val off = abs(to - s); val reach = reach(stops, s, to)
        return if (s == free || off >= reach) to else if (off <= HOLD) s else s + (off - HOLD) * reach / (reach - HOLD) * (if (to > s) 1f else -1f)
    }

    /** The finger at [to] is out of the reach of [s]. */
    fun away(stops: List<Float>, s: Float, to: Float): Boolean = abs(to - s) >= reach(stops, s, to)

    /** Let go at [to] it goes there; null: it stays. */
    fun rest(stops: List<Float>, to: Float): Float? = nearest(stops, to).takeIf { abs(to - it) <= HOLD }

    private fun nearest(stops: List<Float>, to: Float): Float = stops.minBy { abs(it - to) }
    /** Halfway to the next one at most. */
    private fun reach(stops: List<Float>, s: Float, to: Float): Float =
        minOf(REACH, stops.filter { if (to > s) it > s else it < s }.minOfOrNull { abs(it - s) / 2f } ?: REACH)
}
