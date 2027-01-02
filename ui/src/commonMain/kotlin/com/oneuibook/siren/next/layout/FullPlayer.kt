package com.oneuibook.siren.next.layout

/** Where the whole window's player has its controls (Settings > 화면 > 플레이어, the PC's and the tablet's one setting; user 2027-01-02 22:14 KST "구상안 전부 띄워봐 커스터마이징으로 좀 놓저"). */
enum class FullControls(/** What is kept of it. */ val key: String) {
    /** In one row along the window's foot, the cover and the lyrics over it. */
    FOOT("foot"),
    /** In a block at the right, under the lyrics; the cover has the window's whole height. */
    UNDER("under"),
    /** That block in the middle of the right half, the sung line alone over it, until the lyrics or the queue want the place: then under them. */
    MIDDLE("middle");

    companion object {
        /** (user 22:30 KST "ㅇㅇ") */
        val DEFAULT = FOOT
        fun of(key: String?): FullControls = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

/**
 * Where the parts of the player over a whole window on its side stand, dp: one rule for the PC and the tablet (user 2027-01-02, docs/DESIGN.md).
 *
 * The picture's side, the cover with its mirrors and their melt into the ground, never has more than half the window ("아니 너무 크잖아 5대5이상은 안돼"):
 * the cover is whole, flush at the left edge, and as large as that and the height leave it. No letter stands on any of it ("자꾸 텍스트 침범으로 보야주면..."):
 * all that is written begins after an empty band past the half line, wherever the picture ends, so that it keeps its place whatever the picture is.
 *
 * With nothing [beside] the cover and the switch for it on ([centre]) the cover stands in the middle ([middle]), the song before and the next one at its
 * sides ([before], [after]), each with its names under it, and the controls are the row along the foot whatever was chosen (user 22:30 KST
 * "가사 껐을때 중앙정렬도 있으면 하고", "이런느낌으로 다음곡도 떴으면").
 */
class FullPlayer(
    val w: Float,
    val h: Float,
    controls: FullControls,
    /** The lyrics or the queue stand beside the cover. */
    val beside: Boolean,
    centre: Boolean,
    private val sizes: Sizes,
    /** What the system has at the window's top and its foot (the status bar, the gesture bar): a cover may go under the one, nothing that is written or pressed under either. */
    private val top: Float = 0f,
    private val bottom: Float = 0f,
) {
    /** What a device's own controls take, dp: the [row] along the foot, the [block] under the lyrics and the one in the [middle] of the right half; [end]: from the last letter to the window's right edge. */
    class Sizes(val row: Float, val block: Float, val middle: Float, val end: Float)

    /** The cover stands in the window's middle. */
    val middle = centre && !beside
    /** Where the controls are now. */
    val form = if (middle) FullControls.FOOT else if (beside && controls == FullControls.MIDDLE) FullControls.UNDER else controls
    /** The row along the foot begins here; without one the window's foot. */
    private val rowTop = if (form == FullControls.FOOT) h - bottom - sizes.row else h

    /** The playing song's cover, all of it. */
    val cover: Box
    /** The cover of the song before and of the next one, as they lie before they are turned away by [TURN]; null: there is no room for them. */
    val before: Box?
    val after: Box?

    init {
        if (middle) {
            val room = rowTop - NAMES - MIDDLE_GAP - (top + MIDDLE_GAP)
            val three = (w - 4f * MIDDLE_GAP) / (1f + 2f * SIDE)
            // (the two give way where the playing song's own would be a small one for their sake)
            val sides = three >= room * THREE_LEAST
            val size = (if (sides) minOf(room, three) else minOf(room, w - 2f * MIDDLE_GAP)).coerceAtLeast(LEAST)
            cover = Box.square((w - size) / 2f, top + MIDDLE_GAP + (room - size).coerceAtLeast(0f) / 2f, size)
            val small = size * SIDE
            val y = cover.cy - small / 2f
            before = if (sides) Box.square(cover.l - MIDDLE_GAP - small, y, small) else null
            after = if (sides) Box.square(cover.r + MIDDLE_GAP, y, small) else null
        } else {
            val size = minOf(w * MOST - MELT, rowTop).coerceAtLeast(LEAST)
            cover = Box.square(0f, (rowTop - size) / 2f, size)
            before = null
            after = null
        }
    }

    /** The picture's side ends here, its mirror melted away: at half the window at the furthest. In the middle there is none past the cover. */
    val pictureEnd = if (middle) cover.r else cover.r + MELT

    /** All that is written beside the cover, the lyrics, the titles, the buttons, stands from here ... */
    val left = w * MOST + maxOf(w * BAND, BAND_LEAST)
    /** ... to here. */
    val right = w - sizes.end

    /** Where the controls stand. */
    val controls: Box = when (form) {
        FullControls.FOOT -> Box(0f, rowTop, w, h - bottom)
        FullControls.UNDER -> Box(left, h - bottom - FOOT - sizes.block, right, h - bottom - FOOT)
        // (with the sung line over it the two are in the middle as one)
        FullControls.MIDDLE -> ((top + h - bottom - sizes.middle + LINE) / 2f).let { Box(left, it, right, it + sizes.middle) }
    }

    /** Where the lyrics or the queue stand, or with neither the sung line: between what is at the window's top and the controls, clear of both. */
    val words: Box = Box(left, if (form == FullControls.MIDDLE) this.controls.t - LINE else top, right, this.controls.t - if (form == FullControls.MIDDLE) 0f else GAP)

    /** The names under one of the three covers, as wide as it. */
    fun names(under: Box) = Box(under.l, under.b + NAMES_GAP, under.r, under.b + NAMES)

    companion object {
        /** The player over all of the phone app's window [win] stands so: a tablet's, on its side. (A foldable's is half and half, [WindowKind.whole].) */
        fun on(win: WindowSpec): Boolean = WindowKind.whole(win) == WindowKind.TABLET_WIDE

        /** Its settings are asked for on the display of [win]: a tablet's, however it is held. */
        fun offered(win: WindowSpec): Boolean = !win.nearSquare && win.displayShort >= WindowKind.WIDE_MIN_W

        /** The most of the window the picture's side has. */
        const val MOST = 0.5f
        /** The cover's mirror melts into the ground over this much, past its right edge. */
        const val MELT = 64f
        /** The empty band after the half line, of the window; at the least. */
        const val BAND = 0.05f
        const val BAND_LEAST = 48f
        /** Between the lyrics and the controls. */
        const val GAP = 48f
        /** Under the block. */
        const val FOOT = 20f
        /** The room of the sung line over the block in the middle. */
        const val LINE = 120f
        /** Three covers: the two at the sides, of the one in the middle, and how far they are turned away, degrees. */
        const val SIDE = 0.82f
        const val TURN = 28f
        /** Between them, at the window's sides and over them. */
        const val MIDDLE_GAP = 48f
        /** The names under a cover, with the gap over them. */
        const val NAMES = 84f
        const val NAMES_GAP = 12f
        /** Three stand there only while the middle one is at least this much of what it is alone. */
        const val THREE_LEAST = 0.6f
        private const val LEAST = 120f
    }
}
