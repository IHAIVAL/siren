package com.oneuibook.siren.next.ui

/**
 * 2.0.1 b69 item 1 R1–R5 (user "canvas 상황 롱프레스 앨범전환 개선 필요"): what a frame of a long-press turn draws, worked
 * out in that frame from the turn's own value, never from an effect a frame later (R1: the frame the turning slab went
 * the clip was still hidden, and the cover with its mirror showed whole for one frame).
 *
 *  - the slab turns while the turn is past [FLAT] (R5: under 1°, the slab is flat to the eye; the live clip is back and
 *    plays on from there, the curve's long tail is not waited for);
 *  - with the clip's picture turning ([face]), the clip outside the turning region (below it) and its glow stay as they
 *    are, the whole turn and on the album side (3.7.2, docs/CANVAS_ROUND_PLAN.md 4, user card 12-22 01:37 KST "가: 아래는
 *    그대로 둠": they faded with 1 − turn (2.0.1 R2), which bared the cover's stage below the region, a mauve flash on a
 *    grey clip, and hard lines at the region's end and the clip's foot); the bed behind the slab crosses from the clip's
 *    glow to the cover's ground with the turn (R3: 0.4 s, never in one frame), the same rule as the cover's own turn;
 *  - with no picture (X4), the old way: [away] (the clip's switch time) takes the clip away before the turn.
 */
object FlipFrame {
    /** 1° of the half turn's 180°. */
    const val FLAT = 1f / 180f

    fun turning(fk: Float): Boolean = fk > FLAT

    /** The clip's strength (0..1, before the clip's own) outside the slab, at turn [fk]: whole with its picture turning. */
    @Suppress("UNUSED_PARAMETER")
    fun clipK(fk: Float, face: Boolean, away: Float): Float =
        if (face) 1f else (1f - away).coerceIn(0f, 1f)

    /**
     * Where a turn toward the album side starts: just past [FLAT], so the frame that first builds the slab, its bed and
     * its picture is drawn before the turn's clock starts (3.7.2: the first turn's first frame jumped a quarter of the way,
     * the 30–50 ms that frame took counted as turn time). Under 1.1°, flat to the eye.
     */
    const val PREP = FLAT * 1.1f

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
