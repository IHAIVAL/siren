package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.layout.Box
import com.oneuibook.siren.next.layout.lerp

/**
 * 2.0.1 b69 item 1 R1–R5 (user "canvas 상황 롱프레스 앨범전환 개선 필요"): what a frame of a long press's way to the album side
 * and back draws, worked out in that frame from its own value `fk` (0 the cover, 1 the album side), never from an effect a
 * frame later (R1: the frame the picture went the clip was still hidden, and the cover with its mirror showed whole).
 *
 * Since the user's card of 12-23 11:24 KST ("다: 작은 커버로 줄어듦", docs/COVER_TURN_PLAN.md 3-2) nothing turns over: the
 * picture shrinks into the album side's small cover and grows back out of it ([Flight]).
 *
 *  - it is on its way while fk is past [FLAT] (R5: under that it stands where the live one does; the live clip is back
 *    and plays on from there, the curve's long tail is not waited for);
 *  - with the clip's picture going ([face]) nothing of the standing clip fades ([clipK]): its picture covers it, and the
 *    bed bared behind it crosses from the clip's glow to the cover's ground (R3: 0.4 s, never in one frame);
 *  - with no picture (X4), the old way: [away] (the clip's switch time) takes the clip away.
 */
object FlipFrame {
    /** Under this nothing has moved to the eye (1° of the half turn it was). */
    const val FLAT = 1f / 180f

    fun turning(fk: Float): Boolean = fk > FLAT

    /** The standing clip's strength (0..1, before the clip's own) at [fk]: whole with its picture on its way. */
    @Suppress("UNUSED_PARAMETER")
    fun clipK(fk: Float, face: Boolean, away: Float): Float =
        if (face) 1f else (1f - away).coerceIn(0f, 1f)

    /**
     * Where the way to the album side starts: just past [FLAT], so the frame that first builds the shrinking picture, its
     * bed and the album side is drawn before the clock starts (3.7.2: the first turn's first frame jumped a quarter of
     * the way, the 30–50 ms that frame took counted as its time). Nothing has moved there ([shrink] 0).
     */
    const val PREP = FLAT * 1.1f

    /**
     * How far the picture has shrunk (0 where it stood, 1 the small cover) at [fk]: from [PREP] on, so the frames held
     * there show no move (read from 0 they shrank it by 0.5 % and then stood still for two frames, a hitch).
     */
    fun shrink(fk: Float): Float = ((fk - PREP) / (1f - PREP)).coerceIn(0f, 1f)

    /** The album side's ground over the mirror that stays (a song's square art alone going), at [shrink] [m]: whole by 40 % of the way. */
    fun bedK(m: Float): Float = smooth(m / 0.4f)

    /** The blur the art leaves in its place, out over the mirror round it, at [shrink] [m]: there before a gap is seen. */
    fun leftK(m: Float): Float = smooth(m / 0.06f)

    /** The album side's songs, at [shrink] [m]. */
    fun listK(m: Float): Float = smooth((m - 0.05f) / 0.45f)

    private fun smooth(x: Float): Float { val a = x.coerceIn(0f, 1f); return a * a * (3f - 2f * a) }

    /** The clip's glow over the cover's bed, at [fk]: with the clip's picture going only. */
    fun bedGlow(fk: Float, face: Boolean): Float = if (face) (1f - fk).coerceIn(0f, 1f) else 0f

    enum class Region { CLIP, PICTURE, COVER, ALBUM }

    /** What the player shows at [fk] with a clip shown whole before the long press: past half way the album side. */
    fun region(fk: Float, face: Boolean, away: Float): Region = when {
        turning(fk) && fk >= 0.5f -> Region.ALBUM
        turning(fk) -> if (face) Region.PICTURE else Region.COVER
        clipK(fk, face, away) >= 0.99f -> Region.CLIP
        else -> Region.COVER
    }
}

/**
 * The picture on its way between where it stands and the album side's small cover (docs/COVER_TURN_PLAN.md 3-2 and 4), in
 * the player's own dp. [whole]: a Canvas song's, the clip's picture with its glow as it fills [from] (the pane); else the
 * square art alone, [from] = [cover], its mirror staying behind (user 12-23 10:28 KST "앨범은 아트만 움직이지?"). Every value
 * is of one progress m ([FlipFrame.shrink]).
 */
data class Flight(val whole: Boolean, val from: Box, val cover: Box, val thumb: Box, val coverRadius: Float) {
    /** What shows of the picture: each side straight from where it was to the small cover's. */
    fun frame(m: Float): Box = lerp(from, thumb, m)

    /** The picture's one scale: the cover's place on it lands on the small cover's box. */
    fun scale(m: Float): Float = lerp(cover.w, thumb.w, m) / cover.w.coerceAtLeast(1f)

    /** The picture's move, its scale taken from the player's top left corner. */
    fun dx(m: Float): Float = lerp(cover.l, thumb.l, m) - scale(m) * cover.l
    fun dy(m: Float): Float = lerp(cover.t, thumb.t, m) - scale(m) * cover.t

    /** The frame's corners on the screen: a whole pane's go round as soon as it leaves the edges; the art's from the cover's own. */
    fun radius(m: Float): Float =
        if (whole) lerp(WHOLE_RADIUS, THUMB_RADIUS, m) * (m * 8f).coerceIn(0f, 1f) else lerp(coverRadius, THUMB_RADIUS, m)

    /** [frame] in the picture's own places, before its scale and move. */
    fun frameInside(m: Float): Box {
        val f = frame(m); val s = scale(m)
        return Box((f.l - dx(m)) / s, (f.t - dy(m)) / s, (f.r - dx(m)) / s, (f.b - dy(m)) / s)
    }

    /** A hair of light on a whole picture's edge while it is under way, so a dark clip reads on the dark ground. */
    fun rim(m: Float): Float = if (whole) 0.16f * (m * 6f).coerceIn(0f, 1f) * ((1f - m) * 6f).coerceIn(0f, 1f) else 0f

    companion object {
        /** The small cover's size and corners (dp). */
        const val THUMB = 64f
        const val THUMB_RADIUS = 8f
        private const val WHOLE_RADIUS = 28f
    }
}
