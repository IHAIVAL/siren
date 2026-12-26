package com.oneuibook.siren.next.layout

/**
 * Where everything of the preview feed's page stands (docs/PREVIEW_FEED_PLAN.md 2.2), dp. [w] × [h] is the page, [top] the
 * status bar and [foot] what the bottom bar covers. [start] and [end]: what stands beside the page's own room (a camera's
 * hole, the bar standing at the right); [desk]: a PC's sheet. [type]: how much larger than usual the user has the letters.
 *
 * One column: the words stand over the bar, the picture above them. Two: the picture at the left, as high as the page above
 * the bar, the words beside it and the next songs under them; three where the next songs have room beside the words.
 */
class PreviewPlaces(val w: Float, val h: Float, val top: Float, val foot: Float, val start: Float = 0f, val end: Float = 0f, desk: Boolean = false, type: Float = 1f) {
    /** The page's own room. */
    private val room = w - start - end
    val wide = room >= WIDE || h < LOW && room > h
    val desk = desk && wide
    private val big = type.coerceIn(1f, 2f)

    // ---- one column
    private val blockB = h - foot - 16f
    private val btnY = blockB - BUTTON
    private val lineY = btnY - 28f
    private val artistB = lineY - 20f
    private val titleT = artistB - (21f + 35f) * big
    private val whyT = titleT - 26f * big
    /** A clip's foot: half way between the artist and the 30 seconds' line (DESIGN.md §6). */
    private val clipFoot = (artistB + lineY - 8f) / 2f

    // ---- two and three columns
    private val colT = if (this.desk) 24f else 0f
    private val colH = if (this.desk) h - 48f else h - foot - 10f
    private val colW = minOf(colH * 9f / 16f, room * 0.6f)
    private val gap = if (this.desk) 44f else 30f
    private val beside = room - colW - gap - (if (this.desk) 80f else 30f)
    /** The next songs stand beside the words, not under them. */
    val three = wide && beside > WORDS + BETWEEN + 250f
    private val wordsW = if (three) WORDS else if (this.desk) minOf(beside, WORDS) else beside
    private val nextW = if (three) minOf(beside - wordsW - BETWEEN, 300f) else wordsW
    /** On a PC the group stands in the middle of the sheet; on a phone the picture begins at the page's corner. */
    private val colL = start + if (this.desk) maxOf(32f, (room - (colW + gap + wordsW + (if (three) BETWEEN + nextW else 0f))) / 2f) else 0f

    /** The words' left, top and width; what is beside or over them is in [picture]. */
    val words: Box = if (!wide) Box.ltwh(start + MARGIN, whyT, room - 2 * MARGIN, blockB - whyT)
        else Box.ltwh(colL + colW + gap, if (this.desk) colT + 70f else minOf(top + 104f, h - foot - 16f - WORDS_H * big).coerceAtLeast(top + 52f), wordsW, WORDS_H * big)

    /** A clip's place, whole: from the top down to its line, or the left column. */
    val picture: Box = if (!wide) Box(start, 0f, w - end, clipFoot) else Box.ltwh(colL, colT, colW, colH)

    /** What of [picture] nothing is written on: a finger's tap there stops the song. */
    val tap: Box = if (!wide) Box(start, top + 56f, w - end, maxOf(top + 57f, whyT - 12f)) else picture

    /** The dark under the words that stand over a clip; null: they stand beside it. */
    val shade: Box? = if (wide) null else Box(start, whyT - 90f, w - end, clipFoot)

    /** The column a song's own video has for its whole picture. */
    val column: Box = if (!wide) Box(start, top + 62f, w - end, whyT - 14f) else picture

    /** The cover's place; [under] a clip on a PC it is smaller than the card, so that nothing of it looks out beside it. */
    fun cover(under: Boolean = false): Box = if (!wide) {
        val from = top + 62f; val to = whyT - 14f
        val side = minOf(room, to - from).coerceAtLeast(0f)
        Box.square(start + (room - side) / 2f, from + (to - from - side) * 0.42f, side)
    } else {
        val side = (if (desk) colW * (if (under) 0.5f else 1f) else minOf(colW - 32f, colH - top - 32f)).coerceAtLeast(0f)
        Box.square(colL + (colW - side) / 2f, if (desk) colT + (colH - side) / 2f else top + (colH - top - side) / 2f, side)
    }

    /** How the clip's edges melt into the cover's mirror. */
    val melt: Float get() = 0.06f * minOf(picture.w, picture.h)

    // ---- the page's own line at the top
    val backX = start + 16f
    val headY = if (this.desk) colT - 4f else top + 10f
    /** The title's left, with a button to go back before it or not. */
    fun titleX(back: Boolean): Float = if (wide) words.l else start + if (back) 70f else MARGIN
    val moreX = w - end - (if (wide) 22f else 16f) - (if (this.desk) 40f else ROUND)

    /** "영상" on the picture's corner. */
    val badgeX = if (this.desk) colL + 14f else if (wide) start + 16f + ROUND + 10f else start + 16f
    val badgeY = if (this.desk) colT + 14f else if (wide) top + 16f else top + 62f

    /** The next songs' list and how many of [count] have room; one column has none. */
    fun next(count: Int): Pair<Box, Int>? {
        if (!wide) return null
        val t = if (three) words.t - 6f else words.t + 77f + WORDS_H * big
        val n = minOf(count, ((colT + colH - t - NEXT_HEAD - (if (desk) 0f else 14f)) / NEXT_ROW).toInt(), if (three) 6 else 9)
        return if (n <= 0) null else Box.ltwh(if (three) words.r + BETWEEN else words.l, t, nextW, NEXT_HEAD + n * NEXT_ROW) to n
    }

    companion object {
        /** From here on two columns; and on their side the low windows, whose one column would have no room for a picture. */
        const val WIDE = 600f
        const val LOW = 480f
        const val MARGIN = 24f
        const val BUTTON = 52f
        const val ROUND = 42f
        const val NEXT_HEAD = 32f
        const val NEXT_ROW = 62f
        private const val WORDS = 400f
        private const val BETWEEN = 48f
        /** The words beside the picture, with a title of two lines, down to the buttons' foot. */
        private const val WORDS_H = 209f
    }
}
