package com.oneuibook.siren.next.ui

/**
 * 2.0.1 b69 item 1 R1–R5 (user "canvas 상황 롱프레스 앨범전환 개선 필요"): what a frame of a long-press turn draws, worked
 * out in that frame from the turn's own value, never from an effect a frame later (R1: the frame the turning slab went
 * the clip was still hidden, and the cover with its mirror showed whole for one frame).
 *
 *  - the slab turns while the turn is past [FLAT] (R5: under 1°, the slab is flat to the eye; the live clip is back and
 *    plays on from there, the curve's long tail is not waited for);
 *  - with the clip's picture turning ([face]), the clip outside the turning region (below it) and its glow stay and fade
 *    with the turn, 1 − turn (R2 / R3: 0.4 s, never in one frame); the bed behind the slab crosses from the clip's glow
 *    to the cover's ground the same way;
 *  - with no picture (X4), the old way: [away] (the clip's switch time) takes the clip away before the turn.
 */
object FlipFrame {
    /** 1° of the half turn's 180°. */
    const val FLAT = 1f / 180f

    fun turning(fk: Float): Boolean = fk > FLAT

    /** The clip's strength (0..1, before the clip's own) outside the slab, at turn [fk]. */
    fun clipK(fk: Float, face: Boolean, away: Float): Float =
        if (face) (1f - fk).coerceIn(0f, 1f) else (1f - away).coerceIn(0f, 1f)

    /** The clip's glow behind the slab (over the cover's bed), at turn [fk]: with the picture turning only. */
    fun bedGlow(fk: Float, face: Boolean): Float = if (face) (1f - fk).coerceIn(0f, 1f) else 0f

    enum class Region { CLIP, PICTURE, COVER, ALBUM }

    /** What fills the turning region (the cover's place) at turn [fk] with a clip shown whole before the turn. */
    fun region(fk: Float, face: Boolean, away: Float): Region = when {
        turning(fk) && fk >= 0.5f -> Region.ALBUM
        turning(fk) -> if (face) Region.PICTURE else Region.COVER
        clipK(fk, face, away) >= 0.99f -> Region.CLIP
        else -> Region.COVER
    }
}
