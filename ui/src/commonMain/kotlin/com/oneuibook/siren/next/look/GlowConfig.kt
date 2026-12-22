package com.oneuibook.siren.next.look

/**
 * One radial glow: [color] at [alpha] in its middle, fading to nothing at [radius]. [x] and [y] are shares of the
 * background's width and height (they may lie outside 0..1: the glow's middle off the screen); [radius] is a share of
 * the background's longer side.
 */
data class GlowSpot(
    val color: Int,
    val x: Float,
    val y: Float,
    val radius: Float,
    val alpha: Float,
)

/**
 * The glows of one cover: primary, secondary and accent, placed once for an upright background ([portrait]) and once
 * for a wide one ([landscape]), so the wide one is not the upright one stretched.
 */
data class GlowConfig(
    val portrait: List<GlowSpot>,
    val landscape: List<GlowSpot>,
) {
    /** The set for a background [w] x [h]. */
    fun spots(w: Float, h: Float): List<GlowSpot> = if (w > h) landscape else portrait
}
