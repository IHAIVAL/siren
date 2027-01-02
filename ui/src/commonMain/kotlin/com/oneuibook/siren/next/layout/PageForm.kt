package com.oneuibook.siren.next.layout

import kotlin.math.max
import kotlin.math.min

/** How an album's or a playlist's page is laid out (user card 12-24 23:45 KST "가로 ①+② 먼저"). */
enum class PageForm {
    /** The cover, the names and the buttons over the songs, one column. */
    NARROW,
    /** An upright window's wide page: the cover left of the names, the songs under both; all of it scrolls. */
    WIDE,
    /** On its side with height to spare: the head stands in a column at the left, the songs scroll at its right. */
    TALL,
    /** On its side and low: the round buttons in a strip, the cover beside them, then one row with the names and the buttons over the songs. */
    LOW;

    /** The songs scroll beside the head. */
    val columns: Boolean get() = this == TALL || this == LOW

    companion object {
        /** Under this height of the page two columns are the low ones, dp. */
        const val LOW_UNDER = 480f

        /** The form of a page [pageW] × [pageH] dp (its own width, beside the player or the bar standing at the right) in the window [winW] × [winH]; [sides]: [WindowSpec.sideForms]. */
        fun of(pageW: Float, pageH: Float, winW: Float, winH: Float, sides: Boolean): PageForm = when {
            pageW < WindowKind.WIDE_MIN_W -> NARROW
            !sides || winW <= winH -> WIDE
            pageH >= LOW_UNDER -> TALL
            else -> LOW
        }
    }
}

/**
 * Where a head's parts stand, in dp from its page's top left corner: the [cover] with its corners [round], how high it
 * stands off the page ([lift]) and how much of its foot melts into the page's colour ([melt]); the names from [namesX],
 * [namesY] down; the [buttons]' row and what tells its shape ([gap] between them, [slot] how much of the place for a ＋
 * that isn't there is kept); the editor's [notes], where they have room; [foot] the end of it all.
 */
data class HeadSpots(
    val cover: Box, val round: Float, val lift: Float, val melt: Float,
    val namesX: Float, val namesY: Float, val buttons: Box, val gap: Float, val slot: Float, val notes: Box?, val foot: Float,
)

/** [k] of the way from [a] to [b]. The notes are each form's own: they don't travel. */
fun lerp(a: HeadSpots, b: HeadSpots, k: Float) = HeadSpots(
    lerp(a.cover, b.cover, k), lerp(a.round, b.round, k), lerp(a.lift, b.lift, k), lerp(a.melt, b.melt, k),
    lerp(a.namesX, b.namesX, k), lerp(a.namesY, b.namesY, k), lerp(a.buttons, b.buttons, k), lerp(a.gap, b.gap, k), lerp(a.slot, b.slot, k), null,
    lerp(a.foot, b.foot, k))

/** The numbers of a page in two columns ([PageForm.TALL], [PageForm.LOW]), dp: the head at the left, the songs at its right. */
object SidePage {
    /** TALL: the head's column as a share of the page, the cover's place in it, its largest and smallest side. */
    const val SHARE = 0.4f
    const val COVER_X = 30f
    const val COVER_TOP = 72f
    const val COVER_TRIM = 44f
    const val COVER_MAX = 380f
    const val COVER_MIN = 160f
    const val NAMES_GAP = 18f
    const val NOTES_GAP = 6f
    const val BUTTONS_GAP = 14f
    /** Between the buttons, and the least room their row asks for. */
    const val GAP = 8f
    const val BUTTONS_MIN = 232f
    /** Between the head's foot and the bottom bar. */
    const val FOOT_GAP = 8f
    /** The songs' column starts this far right of the head's, its first line this far under the status bar. */
    const val LIST_GAP = 4f
    const val LIST_TOP = 64f

    /** LOW: the cover (right of the strip of round buttons), its foot's room, its largest share of the page. */
    const val LOW_X = 69f
    const val LOW_TOP = 15f
    const val LOW_FOOT = 16f
    const val LOW_SHARE = 0.36f
    /** The row with the names and the buttons: from the cover, from the page's right edge, over the cover's top, its height. */
    const val LOW_GAP = 24f
    const val LOW_END = 16f
    const val LOW_ROW_UP = 4f
    const val ROW_H = 52f
    const val LOW_PLAY = 110f
    /** The least room the names are to have there, and play's least width with its word: narrower it is a round one. */
    const val LOW_NAMES = 140f
    const val LOW_PLAY_WORD = 84f
    const val LOW_LIST_TOP = 49f
    const val LOW_NAMES_END = 12f

    /** The cover's corners and how high it stands off the page, as in the wide head. */
    const val ROUND = 14f
    const val LIFT = 12f

    /** The line over an album's first song and the room under it. */
    const val LINE_ROOM = 7f

    fun column(w: Float): Float = w * SHARE

    /** The width TALL's names and buttons are laid out for: the cover's as the column alone would have it. */
    fun wish(w: Float): Float = min(column(w) - COVER_TRIM, COVER_MAX)

    /**
     * TALL in a page [w] × [h]: under the status bar [top] and over the bottom bar, which covers [bar] of the page's foot.
     * [names] and [note] are how tall the names and the editor's notes came out (0: no notes), [row] the buttons' row.
     * All of it stays between the two bars: the cover gives way first; the notes are there only where nothing has to.
     */
    fun tall(w: Float, h: Float, top: Float, bar: Float, names: Float, note: Float, row: Float = ROW_H): HeadSpots {
        val wish = wish(w)
        val y = top + COVER_TOP
        val fits = h - bar - FOOT_GAP - y - NAMES_GAP - names - BUTTONS_GAP - row
        val side = min(wish, max(COVER_MIN, fits))
        val noted = note > 0f && wish + NOTES_GAP + note <= fits
        val namesY = y + side + NAMES_GAP
        val under = namesY + names
        val rowY = under + (if (noted) NOTES_GAP + note else 0f) + BUTTONS_GAP
        val rowW = max(side, min(wish, BUTTONS_MIN))
        return HeadSpots(Box.square(COVER_X, y, side), ROUND, LIFT, 0f, COVER_X, namesY, Box.ltwh(COVER_X, rowY, rowW, row), GAP, 0f,
            // (the notes keep their own margins: their words start under the names)
            if (noted) Box.ltwh(COVER_X - NOTES_PAD, under + NOTES_GAP, wish + 2 * NOTES_PAD, note) else null, rowY + row)
    }

    /** What the notes keep clear at each side of their words ([com.oneuibook.siren.next.browse.AlbumNotesView.Lines]). */
    const val NOTES_PAD = 20f

    /** LOW in a page [w] × [h]; [bar]: what a bottom bar covers of its foot where it doesn't stand at the right; [rowW] the buttons' width. */
    fun low(w: Float, h: Float, top: Float, bar: Float, names: Float, rowW: Float): HeadSpots {
        val y = top + LOW_TOP
        val side = max(0f, min(h - y - max(LOW_FOOT, if (bar > 0f) bar + FOOT_GAP else 0f), w * LOW_SHARE))
        val x = LOW_X + side + LOW_GAP
        val row = Box.ltwh(w - LOW_END - rowW, y - LOW_ROW_UP, rowW, ROW_H)
        return HeadSpots(Box.square(LOW_X, y, side), ROUND, LIFT, 0f, x, row.cy - names / 2f, row, GAP, 0f, null, h)
    }

    /**
     * The cover over the songs in a page [w] wide, by how far under it ([top], the status bar's part of that) there is room over the bottom bar ([room], null: not
     * asked): from edge to edge; in a window so low that the names [names] high and the buttons would be out of sight (a pop-up of 860 × 500, 2027-01-02: nothing
     * but the cover until it was scrolled) as large as leaves them in it, in the middle, standing off the page as it does beside them. [small]: 0 the one, 1 the other;
     * between the two over [SMALL_OVER] of the window's height, so that nothing jumps as one is drawn larger.
     */
    class OverCover(w: Float, names: Float, room: Float?, top: Float) {
        val small: Float = if (room == null) 0f else ((w + NAMES_UNDER + names + BUTTONS_UNDER + ROW_H - SMALL_FROM - room) / SMALL_OVER).coerceIn(0f, 1f)
        val y: Float = small * (top + LOW_TOP)
        val side: Float = if (small == 0f) w else lerp(w, min(w, max(SMALL_LEAST, room!! - top - LOW_TOP - SMALL_NAMES - names - BUTTONS_UNDER - ROW_H - SMALL_FOOT)), small)
        /** Where the names begin. */
        val under: Float = y + side + lerp(NAMES_UNDER, SMALL_NAMES, small)
    }

    /** Under the cover to the names, under them to the buttons. */
    private const val NAMES_UNDER = 6f
    private const val BUTTONS_UNDER = 16f
    /** So much of the head out of sight is no reason for a smaller cover (the folds' halves with a name in two lines, larger letters), and over so much more it gets to be one; its room to the names, the buttons' to the bar, its least side. */
    private const val SMALL_FROM = 90f
    private const val SMALL_OVER = 40f
    private const val SMALL_NAMES = 12f
    private const val SMALL_FOOT = 12f
    private const val SMALL_LEAST = 120f

    /**
     * An album's head over its songs ([PageForm.NARROW]) in a page [w] wide: the cover from edge to edge ([OverCover]), the names (their
     * widest line [namesW]) and the buttons ([rowW]) in the middle, then the notes and a thin line [line] high. [lead]: how far
     * down the page all of it starts ([com.oneuibook.siren.next.browse.coverLead]); [room], [top]: over the bottom bar, and under the status bar, from there.
     */
    fun over(w: Float, namesW: Float, names: Float, rowW: Float, note: Float, line: Float, lead: Float = 0f, room: Float? = null, top: Float = 0f): HeadSpots {
        val cover = OverCover(w, names, room, top)
        val namesY = lead + cover.under
        val rowY = namesY + names + BUTTONS_UNDER
        val noteY = rowY + ROW_H + 10f
        return HeadSpots(Box.square((w - cover.side) / 2f, lead + cover.y, cover.side), ROUND * cover.small, LIFT * cover.small, 1f - cover.small, (w - namesW) / 2f, namesY, Box.ltwh((w - rowW) / 2f, rowY, rowW, ROW_H), OVER_GAP, 1f,
            if (note > 0f) Box.ltwh(0f, noteY, w, note) else null, noteY + note + 4f + line + 6f)
    }

    /** Between the buttons there. */
    const val OVER_GAP = 18f

    /** How wide LOW's buttons are together: shuffle, [play] and, with [more], a third. */
    fun lowRow(more: Boolean, play: Float = LOW_PLAY): Float = ROW_H + GAP + play + if (more) GAP + ROW_H else 0f

    /** Play's width in LOW ([low]): it gives way where the names have less than [LOW_NAMES], down to a round one ([ROW_H]) without its word. */
    fun lowPlay(w: Float, h: Float, top: Float, bar: Float, more: Boolean): Float {
        val s = low(w, h, top, bar, 0f, lowRow(more))
        val play = LOW_PLAY - max(0f, LOW_NAMES - (s.buttons.l - LOW_NAMES_END - s.namesX))
        return if (play >= LOW_PLAY_WORD) play else ROW_H
    }

    /** Where the songs' column starts. [pad]: how far in its rows start: an album's numbers stand where the wide page's do (28 in), LOW's under the names. */
    fun listX(form: PageForm, w: Float, h: Float, top: Float, bar: Float, pad: Float, wideRows: Boolean): Float = when (form) {
        PageForm.TALL -> column(w) + LIST_GAP + if (pad == SONG_PAD && !wideRows) WIDE_PAD - SONG_PAD else 0f
        PageForm.LOW -> low(w, h, top, bar, 0f, 0f).namesX - pad
        else -> 0f
    }

    /** How far down the page its first song (or the line over it) starts. */
    fun listTop(form: PageForm, top: Float): Float = top + if (form == PageForm.LOW) LOW_TOP + LOW_LIST_TOP else LIST_TOP

    /** An album's song's own start, in a row and in the wide page's columns. */
    const val SONG_PAD = 16f
    const val WIDE_PAD = 28f

    /**
     * The scroll of a head that goes over the songs (NARROW, [head] tall) against the songs' own beside it (their first one
     * [rest] down the page): [hid] is what of the head is out of sight above the page with the songs at their top, so that
     * the first of them is still seen over the bottom bar once the head stands over it.
     */
    fun hid(head: Float, rest: Float, h: Float, bar: Float, song: Float = SONG_H): Float =
        (head + song - (h - bar)).coerceIn(0f, max(0f, head - rest))

    /** A song's row. */
    const val SONG_H = 65f
}
