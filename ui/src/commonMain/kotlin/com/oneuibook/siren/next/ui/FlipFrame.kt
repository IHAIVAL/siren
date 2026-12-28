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
 *  - on that way the clip's picture turns into the album's own cover ([coverK]), which is what lands;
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

    /**
     * The album's own cover over the clip's picture on its way, at [shrink] [m] (user 12-23 20:48 KST "맨 위는 앨범을
     * 보여줘야지"): none of it where the clip stands, whole well before it lands, so nothing is changed there; the same way
     * back, the clip's picture alone again before the live clip takes over from it.
     */
    fun coverK(m: Float): Float = smooth((m - 0.12f) / 0.68f)

    internal fun smooth(x: Float): Float { val a = x.coerceIn(0f, 1f); return a * a * (3f - 2f * a) }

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
 * square art alone, its mirror staying behind (user 12-23 10:28 KST "앨범은 아트만 움직이지?"): [from] = [cover], or the whole
 * picture's place where that is wider. Every value is of one progress m ([FlipFrame.shrink]).
 */
data class Flight(val whole: Boolean, val from: Box, val cover: Box, val thumb: Box, val coverRadius: Float) {
    /** What shows of the picture, on the screen: [frameInside] by its scale and move. */
    fun frame(m: Float): Box {
        val i = frameInside(m); val s = scale(m); val x = dx(m); val y = dy(m)
        return Box(x + s * i.l, y + s * i.t, x + s * i.r, y + s * i.b)
    }

    /** The picture's one scale: the cover's place on it lands on the small cover's box. */
    fun scale(m: Float): Float = lerp(cover.w, thumb.w, m) / cover.w.coerceAtLeast(1f)

    /** The picture's move, its scale taken from the player's top left corner. */
    fun dx(m: Float): Float = lerp(cover.l, thumb.l, m) - scale(m) * cover.l
    fun dy(m: Float): Float = lerp(cover.t, thumb.t, m) - scale(m) * cover.t

    /** The frame's corners on the screen: a whole pane's go round as soon as it leaves the edges; the art's from the cover's own. */
    fun radius(m: Float): Float =
        if (whole) lerp(WHOLE_RADIUS, THUMB_RADIUS, m) * (m * 8f).coerceIn(0f, 1f) else lerp(coverRadius, THUMB_RADIUS, m)

    /**
     * What shows of the picture in its own places, before its scale and move: a whole pane draws in to the cover's place, and
     * is all but there while it still flies, so the album's cover that fills it ([FlipFrame.coverK]) comes down as the square
     * it is. (Its sides going straight to the small cover's it came down a tall strip of the cover, that opened out only as
     * it landed.) The art alone is its own place all the way.
     */
    fun frameInside(m: Float): Box = lerp(from, cover, FlipFrame.smooth(m))

    /** A hair of light on a whole picture's edge while it is under way, so a dark clip reads on the dark ground. */
    fun rim(m: Float): Float = if (whole) 0.16f * (m * 6f).coerceIn(0f, 1f) * ((1f - m) * 6f).coerceIn(0f, 1f) else 0f

    /**
     * How the art alone stands on its way: in the user's [look] where it starts, the square cover it lands as well before it is
     * there. Its corners are then its own, a record's shadow has none.
     */
    fun stands(m: Float, look: Float, inset: Float, foot: Float): StageNow = if (look <= 0f || m >= 1f) StageNow() else
        StageNow(inset = inset, radius = radius(m) / scale(m), look = look * (1f - FlipFrame.coverK(m)), foot = foot)

    companion object {
        /** The small cover's size and corners (dp). */
        const val THUMB = 64f
        const val THUMB_RADIUS = 8f
        private const val WHOLE_RADIUS = 28f
    }
}
