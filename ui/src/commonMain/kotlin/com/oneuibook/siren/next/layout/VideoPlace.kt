package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress

/**
 * A video's picture in the player (docs/VIDEO_PLAN.md 4), user card 12-23 17:29 KST "영상인 곡부터": the whole picture in its
 * own shape, never cut and never stretched, its middle on the cover's middle and as wide as the cover's column. The cover
 * is the picture's middle square, so it only shrinks where it stands until the picture round it fits; the plateau, the
 * lyric line, the strip and ⋮ stay. In the whole window ([At.big]) the small plateau floats over the picture's foot.
 */
object VideoPlace {
    /** The shape taken until the picture's own is known. */
    const val WIDE = 16f / 9f
    /** The whole window: the small plateau at most this wide, its foot this far over the gesture bar, the lyric line over it. */
    const val PLATE_W = 460f
    const val PLATE_FOOT = 14f
    const val LINE_GAP = 10f
    /** The lyric line's text this far in from the small plateau's edges, where its title starts; with its face off [PlateauRows.BARE_SIDE], as the title. */
    const val LINE_IN = 24f
    /** The lyric line is up from here on ([Progress.controls]), and the small plateau is gone from here down. */
    private const val LINE_UP = 0.6f
    private const val PLATE_OUT = 0.5f

    /** How the video shows: [on] 0 the cover … 1 the whole picture; [big] 0 in the cover's column … 1 the whole window; [aspect] its width over its height. */
    data class At(
        val on: Float, val big: Float = 0f, val aspect: Float = WIDE,
        /**
         * How much the song's own cover may stand whole, a picture [wideAs] times as wide as high whose middle square it is (a
         * video's still, the user's wide photo): only where the player has the room for it ([Layout.wholeRoom], [roomy]).
         */
        val whole: Float = 0f, val wideAs: Float = WIDE,
    )

    /** [at] where a wide cover has [room] (0..1) to stand whole: it is in the video's own place there, the one going over into the other where it stands. */
    fun roomy(at: At?, room: Float): At? {
        if (at == null) return null
        val still = at.whole * room * (1f - at.on)
        return if (still <= 0f) at else at.copy(on = at.on + still, aspect = lerp(at.wideAs, at.aspect, at.on / (at.on + still)))
    }

    /** The picture whose middle square is [cover], [shape] its width over its height. */
    fun picture(cover: Box, shape: Float): Box {
        val w = cover.h * shape
        return Box(cover.cx - w / 2f, cover.t, cover.cx + w / 2f, cover.b)
    }

    /** A picture of [shape] filling [pic], which may stand in another shape on its way: its middle is what shows. */
    fun file(pic: Box, shape: Float): Box {
        val w = maxOf(pic.w, pic.h * shape); val h = w / shape
        return Box(pic.cx - w / 2f, pic.cy - h / 2f, pic.cx + w / 2f, pic.cy + h / 2f)
    }

    /** A picture's place: its middle square and its shape there. */
    data class Placed(val cover: Box, val shape: Float)

    /**
     * [cover] in its column [col], shrunk in place until the picture round it is whole ([At.on] of the way). The picture's
     * width goes straight from the cover's to its own, so on a phone it stays as wide as the window all the way.
     */
    fun place(cover: Box, col: Box, at: At?): Placed {
        if (at == null || at.on <= 0f || cover.h < 1f) return Placed(cover, 1f)
        val side = minOf(cover.h, col.w / maxOf(at.aspect, 1f))
        val w = maxOf(side, side * at.aspect)
        val cx = if (w >= col.w - 0.5f) col.cx else cover.cx.coerceIn(col.l + w / 2f, col.r - w / 2f)
        val s = lerp(cover.h, side, at.on)
        return Placed(Box.square(lerp(cover.cx, cx, at.on) - s / 2f, cover.cy - s / 2f, s), lerp(cover.w, side * at.aspect, at.on) / s)
    }

    /**
     * [l], the player over the whole window, with the picture as large as the window has room for and what is on the right
     * gone over to its foot: the small plateau and the lyric line, which stands lower once the controls have left
     * ([Progress.controls], as on the lyrics page). The line's way down is through the title's place: it goes when they are
     * all but gone, and is up again before they come. An open pane takes the picture back into its column.
     */
    fun big(l: PlayerLayout, win: WindowSpec, p: Progress, at: At?, face: Boolean = true): PlayerLayout {
        val k = (at?.big ?: 0f) * (1f - maxOf(p.lyrics, p.sheet))
        if (at == null || k <= 0f) return l
        val pane = l.pane
        val side = minOf(pane.h, pane.w / at.aspect)
        val cover = lerp(l.cover, Box.square(pane.cx - side / 2f, pane.cy - side / 2f, side), k)
        val shape = lerp(l.picture.w, lerp(side, side * at.aspect, at.on), k) / cover.h.coerceAtLeast(1f)
        val w = minOf(l.plateau.w, PLATE_W)
        val foot = pane.b - win.insets.bottom - PLATE_FOOT
        val plate = Box(pane.cx - w / 2f, foot - PlateauRows.compactH(0f), pane.cx + w / 2f, foot)
        val inset = if (face) LINE_IN else PlateauRows.BARE_SIDE
        val line = lerp(foot, plate.t - LINE_GAP, part(p.controls, 0f, LINE_UP))
        val there = part(p.controls, PLATE_OUT, 1f)
        val shown = lerp(1f, there, k)
        return l.copy(
            cover = cover, sheet = Layout.sheetOf(cover), shape = shape,
            plateau = lerp(l.plateau, plate, k).offset(0f, Layout.CONTROLS_DROP * (1f - there) * k),
            plateauCompact = lerp(l.plateauCompact, 1f, k), plateauAlpha = l.plateauAlpha * shown,
            preview = lerp(l.preview, Box(plate.l + inset, line - l.preview.h, plate.r - inset, line), k),
            stripAlpha = l.stripAlpha * (1f - k), moreAlpha = l.moreAlpha * shown,
            stage = l.stage?.let { lerp(it, pane, k) }, stageMelt = lerp(l.stageMelt, 0f, k),
        )
    }

    /** How much of the way from [a] to [b] is done at [x], starting and ending softly. */
    private fun part(x: Float, a: Float, b: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
}
