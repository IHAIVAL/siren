package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.state.Progress

/**
 * Layout = f(window, page, progress values) (docs/APP_REWRITE.md §2.2). Every element's place comes from here; the UI
 * animates only the [Progress] values and draws what this returns. One function, no per-element animators.
 *
 * Elements (dp, window coordinates):
 *  - [pages]: the browse pages (null when the player covers them). They never move while the player expands (§3.5).
 *  - [pane]: the player's area. [band] / [handle]: the boundary beside the pages on split windows.
 *  - [cover]: the original cover, always whole. [sheet]: the cover-plus-four-mirrors canvas (§3.2), the cover scaled up
 *    by a fixed factor around it, so cover and mirror move and resize as one unit.
 *  - [plateau]: the plateau, its full ↔ compact form given by [plateauCompact] (0 full, 1 compact).
 *  - [preview]: the lyrics preview over the plateau (zero height: no room); [lyrics]: the lyrics page, shown by
 *    [lyricsAlpha]; [chips]: queue · Aa · Sing row, shown with the lyrics.
 *  - [mini]: the block raised to the top while the queue / info [sheetPanel] is up (with the plateau background, user
 *    12-05), shown by Progress.sheet.
 *  Every element always has a box, so moving between any two states never jumps.
 *  - [panels]: the full-width tablet's side panels.
 *  - [header]: the lyrics page's title row beside the cover's thumbnail (title, artist, ＋ ⋮), shown by [headerAlpha];
 *    [chipsAlpha] shows [chips]; [coverAlpha] the cover.
 *  - [ghosts]: copies that fade in place while the player expands with the lyrics open (§3.5: the header cover and
 *    title fade where they are, queue · Aa · Sing fade out at the bottom and in at the top), never flying across.
 */
data class PlayerLayout(
    val kind: WindowKind,
    val pages: Box?,
    val pane: Box,
    val band: Box?,
    val handle: Box?,
    val cover: Box,
    val sheet: Box,
    val plateau: Box,
    val plateauCompact: Float,
    /** 1 where the plateau's rows close up for a short window on its side ([PlateauRows.of]). */
    val plateauShort: Float = 0f,
    val preview: Box,
    val lyrics: Box,
    val lyricsAlpha: Float,
    val chips: Box,
    val mini: Box,
    val sheetPanel: Box,
    val panels: List<Pair<Panel, Box>> = emptyList(),
    val header: Box = Box(0f, 0f, 0f, 0f),
    val headerAlpha: Float = 0f,
    val chipsAlpha: Float = 0f,
    val coverAlpha: Float = 1f,
    val ghosts: List<Ghost> = emptyList(),
)

/** An element drawn a second time, in place, fading ([PlayerLayout.ghosts]). */
data class Ghost(val part: Part, val box: Box, val alpha: Float) {
    enum class Part { COVER, CHIPS }
}

/** Parts that leave fade out in the first 40 % of a movement, parts that come fade in over the last 40 % (as the plateau rows). */
internal fun fadeOut(t: Float) = (1f - t / 0.4f).coerceIn(0f, 1f)
internal fun fadeIn(t: Float) = ((t - 0.6f) / 0.4f).coerceIn(0f, 1f)

/** The plateau's heights, from its rows ([PlateauRows], measured on the old plateau in N4). */
data class PlateauMetrics(
    val full: Float = PlateauRows.FULL_H,
    val compact: Float = PlateauRows.COMPACT_H,
    val mini: Float = PlateauRows.MINI_H,
    /** On a short window on its side the plateau's rows close up by this much (old SHORT_CARD_CUT 30 + 16). */
    val shortCut: Float = PlateauRows.SHORT_CUT,
)

object Layout {
    /** The plateau floats this far inside the cover's / column's edges, and above the gesture bar (§3.1). */
    const val FLOAT = 8f
    /** Free height beside the cover under which nothing goes above it (old TOP_SHARE_MIN_FREE_DP). */
    const val TOP_MIN_FREE = 48f
    /** Splits keep at least this much above the cover once there is free height (old SPLIT_TOP_MIN_DP). */
    const val SPLIT_TOP_MIN = 24f
    /** Phone ratios at least this tall are a foldable's cover screen: free height shared 1:1 above and below. */
    const val COVER_SCREEN_RATIO = 2.3f
    /** The lyrics page's header thumbnail and its inset (old THUMB_DP). */
    const val THUMB = 48f
    const val THUMB_IN = 16f
    /** queue · Aa · Sing row above the compact plateau (old SING_ROW_DP). */
    const val CHIPS_H = 40f
    /** Lyrics preview: at most this tall (three lines all visible, pending bug 1). */
    const val PREVIEW_MAX = 132f
    /** ... and at least this tall wherever it is shown (two lines). */
    const val PREVIEW_MIN = 72f
    /** The right column's plateau and preview keep this from the column's edges (old LAND_COL_MARGIN_DP). */
    const val COL_MARGIN = 32f
    /** Side panels' and the split's right pane's inner margins (small, user 12-03). */
    const val PANEL_IN = 16f
    /** The handle's grip, centred on the band. */
    const val HANDLE_H = 64f
    /** The mirror canvas: the cover plus this many cover sizes on every side (§3.2, one sheet per track). */
    const val SHEET_EXTENT = 1.25f

    /**
     * [share]: the player's share on split windows (SplitShare.resolve); [panels]: side panels open on the full-width
     * tablet player.
     */
    fun compute(
        win: WindowSpec,
        p: Progress,
        share: Float = SplitShare.default(WindowKind.of(win), win.w),
        panels: List<Panel> = emptyList(),
        m: PlateauMetrics = PlateauMetrics(),
    ): PlayerLayout {
        val kind = WindowKind.of(win)
        val full = win.box
        if (!kind.split) {
            val content = content(kind, full, win, p, m, panels, inSplit = false)
            // opening: the player rises from the bottom (the bottom bar's morph is drawn by the bar, N8)
            return content.moved(0f, (1f - p.open) * win.h).copy(pages = if (p.open < 1f) full else null)
        }
        val span = win.w - SplitShare.BAND
        val paneW = span * share
        val split = Box(win.w - paneW, 0f, win.w, win.h)
        val bandBox = Box(split.l - SplitShare.BAND, 0f, split.l, win.h)
        val pagesSplit = Box(0f, 0f, bandBox.l, win.h)
        // beside the pages ↔ the whole window: both ends laid out, everything moves between them (§3.5: nothing teleports,
        // the plateau moves as one block, the pages stay still under the player)
        val a = content(kind, split, win, p, m, emptyList(), inSplit = true)
        val b = content(kind, full, win, p, m, panels, inSplit = false)
        val e = p.expand
        var out = PlayerLayout(
            kind = kind,
            pages = pagesSplit,
            pane = lerp(a.pane, b.pane, e),
            band = lerp(bandBox, Box(0f, 0f, 0f, win.h), e),
            handle = null,
            cover = lerp(a.cover, b.cover, e),
            sheet = lerp(a.sheet, b.sheet, e),
            plateau = lerp(a.plateau, b.plateau, e),
            plateauCompact = lerp(a.plateauCompact, b.plateauCompact, e),
            plateauShort = lerp(a.plateauShort, b.plateauShort, e),
            preview = lerp(a.preview, b.preview, e),
            lyrics = lerp(a.lyrics, b.lyrics, e),
            lyricsAlpha = lerp(a.lyricsAlpha, b.lyricsAlpha, e),
            chips = lerp(a.chips, b.chips, e),
            mini = lerp(a.mini, b.mini, e),
            sheetPanel = lerp(a.sheetPanel, b.sheetPanel, e),
            panels = if (e >= 1f) b.panels else emptyList(),
        )
        // with the lyrics open the header cover and title fade where they are and the big cover fades in at its place;
        // queue · Aa · Sing fade out at the bottom and in at the top of the lyrics column (§3.5, old rule 12-03)
        // (the hand-over happens as the movement starts: the drawn picture does not move, only which copy draws it)
        val wl = a.lyricsAlpha
        val leaving = if (e > 0f) wl else 0f
        val coverBox = lerp(lerp(a.cover, b.cover, e), b.cover, leaving)
        // at the end the real header/chips of the full layout take over (ghosts are drawn, never touched)
        if (e >= 1f) out = out.copy(header = b.header, headerAlpha = b.headerAlpha, chipsAlpha = b.chipsAlpha)
        else out = out.copy(
            cover = coverBox,
            sheet = sheetOf(coverBox),
            coverAlpha = 1f - leaving + leaving * fadeIn(e),
            header = a.header,
            headerAlpha = a.headerAlpha * fadeOut(e),
            chips = a.chips,
            chipsAlpha = a.chipsAlpha * fadeOut(e),
            ghosts = listOfNotNull(
                Ghost(Ghost.Part.COVER, a.cover, leaving * fadeOut(e)).takeIf { it.alpha > 0f },
                Ghost(Ghost.Part.CHIPS, b.chips, b.chipsAlpha * fadeIn(e)).takeIf { it.alpha > 0f },
            ),
        )
        // the handle stays on the band, and parked at the window's edge once expanded (§3.5)
        val band = out.band!!
        out = out.copy(handle = Box(band.l, win.h / 2f - HANDLE_H / 2f, band.l + SplitShare.BAND, win.h / 2f + HANDLE_H / 2f))
        // opening: the pane comes in from the right edge while the pages make room
        if (p.open < 1f) {
            val dx = (1f - p.open) * (win.w - band.l)
            out = out.moved(dx, 0f).copy(pages = Box(0f, 0f, lerp(win.w, pagesSplit.r, p.open), win.h))
        }
        return out
    }

    private fun PlayerLayout.moved(dx: Float, dy: Float) = copy(
        pane = pane.offset(dx, dy), band = band?.offset(dx, dy), handle = handle?.offset(dx, dy),
        cover = cover.offset(dx, dy), sheet = sheet.offset(dx, dy), plateau = plateau.offset(dx, dy),
        preview = preview.offset(dx, dy), lyrics = lyrics.offset(dx, dy), chips = chips.offset(dx, dy),
        mini = mini.offset(dx, dy), sheetPanel = sheetPanel.offset(dx, dy),
        panels = panels.map { it.first to it.second.offset(dx, dy) },
        header = header.offset(dx, dy), ghosts = ghosts.map { it.copy(box = it.box.offset(dx, dy)) },
    )

    /** The player's content in [pane] for the window's arrangement (split pane, full window). */
    private fun content(
        kind: WindowKind, pane: Box, win: WindowSpec, p: Progress, m: PlateauMetrics, panels: List<Panel>, inSplit: Boolean,
    ): PlayerLayout {
        // a split pane too short for the cover above the plateau shrinks it, the side mirrors filling the gaps (와이드 폴드
        // on its side, user 12-05 "울트라 가로처럼"; replaces 12-01 "wide splits never shrink")
        if (inSplit) return oneColumn(kind, pane, win, p, m, shrinkToFit = true, inSplit = true)
        return when (kind) {
            WindowKind.PHONE, WindowKind.UPRIGHT_SINGLE -> oneColumn(kind, pane, win, p, m, shrinkToFit = false, inSplit = false)
            WindowKind.SHORT_COVER -> oneColumn(kind, pane, win, p, m, shrinkToFit = true, inSplit = false)
            WindowKind.PHONE_SIDE -> twoColumn(kind, pane, win, p, m, coverShare = 0.5f, fullHeight = true)
            WindowKind.SHORT_SIDE -> twoColumn(kind, pane, win, p, m, coverShare = 0.4f, fullHeight = false)
            // the full window of a split screen: 5:5 columns (the 폴드 울트라 either way up, user 12-02/12-03), side panels
            // on the tablet
            WindowKind.FOLD_SPLIT, WindowKind.TABLET_SPLIT ->
                if (kind == WindowKind.TABLET_SPLIT && panels.isNotEmpty()) withPanels(kind, pane, win, p, m, panels)
                else twoColumn(kind, pane, win, p, m, coverShare = 0.5f, fullHeight = false)
        }
    }

    /** The share of the free height above the cover (old rule, user 12-01): 1/3, or 1/2 on a cover screen. */
    private fun topShare(win: WindowSpec) = if (win.h / win.w >= COVER_SCREEN_RATIO) 0.5f else 1f / 3f

    private fun oneColumn(
        kind: WindowKind, pane: Box, win: WindowSpec, p: Progress, m: PlateauMetrics, shrinkToFit: Boolean, inSplit: Boolean,
    ): PlayerLayout {
        val top = pane.t + win.insets.top
        val bottom = pane.b - win.insets.bottom - FLOAT
        val plateauFull = Box(pane.l + FLOAT, bottom - m.full, pane.r - FLOAT, bottom)
        val plateauCompact = Box(pane.l + FLOAT, bottom - m.compact, pane.r - FLOAT, bottom)
        // cover: edge to edge across the pane; a short window shrinks it until the plateau no longer covers it (와이드 폴드
        // cover, user 12-05), the side gaps filled by the side mirrors
        val avail = plateauFull.t - top
        val size = if (shrinkToFit) minOf(pane.w, avail).coerceAtLeast(pane.w * 0.5f) else pane.w
        val free = avail - size
        val band = if (free < TOP_MIN_FREE) 0f
        else minOf(free, maxOf(if (inSplit) SPLIT_TOP_MIN else 0f, free * topShare(win)))
        val coverBig = Box.square(pane.cx - size / 2f, top + band, size)
        val thumb = Box.square(pane.l + THUMB_IN, top + 12f, THUMB)
        val l = p.lyrics
        val cover = lerp(coverBig, thumb, l)
        val plateau = lerp(plateauFull, plateauCompact, l)
        val chips = Box(pane.l + FLOAT, plateau.t - CHIPS_H, pane.r - FLOAT, plateau.t)
        val lyricsBox = Box(pane.l + PANEL_IN, thumb.b + 12f, pane.r - PANEL_IN, plateauCompact.t - CHIPS_H)
        // the preview sits on the mirror under the cover; where the cover runs under the plateau (edge-to-edge cover on a
        // short window, the old rule "the mirror shows through under the plateau") it lies over the cover's foot
        val underCover = plateauFull.t - coverBig.b
        val previewTop = if (underCover >= PREVIEW_MIN) maxOf(coverBig.b, plateauFull.t - PREVIEW_MAX) else plateauFull.t - PREVIEW_MAX
        // its text edge is the lyrics page's (pending bug 1)
        val preview = Box(lyricsBox.l, previewTop, lyricsBox.r, plateauFull.t)
        // the queue / info sheet: the player's block goes up to the top on the plateau's background, the sheet under it
        val s = p.sheet
        val mini = Box(pane.l + FLOAT, top + FLOAT, pane.r - FLOAT, top + FLOAT + m.mini)
        val sheetPanel = Box(pane.l, lerp(pane.b, mini.b + FLOAT, s), pane.r, pane.b)
        return PlayerLayout(
            kind = kind, pages = null, pane = pane, band = null, handle = null,
            cover = cover, sheet = sheetOf(cover),
            plateau = lerp(plateau, mini, s), plateauCompact = l,
            preview = lerp(preview, preview.offset(0f, mini.b - preview.b), s),
            lyrics = lyricsBox, lyricsAlpha = l,
            chips = chips, mini = mini, sheetPanel = sheetPanel,
            header = Box(thumb.r + 12f, thumb.t, pane.r - PANEL_IN, thumb.b), headerAlpha = fadeIn(l), chipsAlpha = fadeIn(l),
        )
    }

    /**
     * Cover column | plateau column. Lyrics closed: the plateau and the preview above it centred in the right column
     * (layout B, user 12-03). Lyrics open: the lyrics fill the right column, the compact plateau goes under the cover.
     */
    private fun twoColumn(
        kind: WindowKind, pane: Box, win: WindowSpec, p: Progress, m: PlateauMetrics, coverShare: Float, fullHeight: Boolean,
    ): PlayerLayout {
        val mid = pane.l + pane.w * coverShare
        val colL = Box(pane.l, pane.t, mid, pane.b)
        val colR = Box(mid, pane.t, pane.r, pane.b)
        val top = pane.t + win.insets.top
        val bottom = pane.b - win.insets.bottom
        val coverBox = if (fullHeight) {
            // phone on its side: the cover at the full screen height, flush with the middle; the leftover strip at the far
            // left (user 12-03; the punch hole ignored)
            val s = minOf(pane.h, colL.w)
            Box(mid - s, pane.cy - s / 2f, mid, pane.cy + s / 2f)
        } else {
            val s = minOf(colL.w, bottom - top)
            Box.square(colL.cx - s / 2f, (top + bottom) / 2f - s / 2f, s)
        }
        val inner = Box(colR.l + COL_MARGIN, top + FLOAT, colR.r - COL_MARGIN, bottom - FLOAT)
        // queue · Aa · Sing at the top of the lyrics column, the lines under them
        // the lyrics' text edge is the plateau's text edge, clear of the middle (user 12-05: the preview ran into the
        // cover's side); the preview shares it (pending bug 1)
        val textL = inner.l + PlateauRows.PAD
        val textR = inner.r - PlateauRows.PAD
        val chipsTop = Box(textL, top + FLOAT, textR, top + FLOAT + CHIPS_H)
        val lyricsBox = Box(textL, chipsTop.b, textR, bottom - FLOAT)
        val short = if (win.h < WindowKind.WIDE_MIN_H) 1f else 0f
        val plateauH = m.full - m.shortCut * short
        val previewH = minOf(PREVIEW_MAX, (inner.h - plateauH).coerceAtLeast(0f))
        val blockH = previewH + plateauH
        val blockT = inner.cy - blockH / 2f
        val preview = Box(lyricsBox.l, blockT, lyricsBox.r, blockT + previewH)
        val plateauRight = Box(inner.l, blockT + previewH, inner.r, blockT + blockH)
        val compactLeft = Box(colL.l + FLOAT, bottom - FLOAT - m.compact, colL.r - FLOAT, bottom - FLOAT)
        val l = p.lyrics
        val plateau = lerp(plateauRight, compactLeft, l)
        // lyrics open: the cover shrinks into the room above the compact plateau, so it stays whole (§3.2)
        val roomB = compactLeft.t - FLOAT
        val fitS = minOf(colL.w - 2 * FLOAT, roomB - top).coerceAtLeast(0f)
        val coverLyrics = Box.square(colL.cx - fitS / 2f, (top + roomB) / 2f - fitS / 2f, fitS)
        val cover = lerp(coverBox, coverLyrics, l)
        return PlayerLayout(
            kind = kind, pages = null, pane = pane, band = null, handle = null,
            cover = cover, sheet = sheetOf(cover),
            plateau = plateau, plateauCompact = l, plateauShort = short,
            preview = preview, lyrics = lyricsBox, lyricsAlpha = l,
            chips = chipsTop, chipsAlpha = fadeIn(l),
            // (no sheet on two columns: the queue / info open in the right column)
            mini = Box(colR.l + FLOAT, top + FLOAT, colR.r - FLOAT, top + FLOAT + m.mini),
            sheetPanel = Box(colR.l, pane.b, colR.r, pane.b),
        )
    }

    /** Full-width tablet with side panels (§3.5): one panel = player 4 : panel 6, two = 1:1:1. */
    private fun withPanels(
        kind: WindowKind, pane: Box, win: WindowSpec, p: Progress, m: PlateauMetrics, panels: List<Panel>,
    ): PlayerLayout {
        val shares = if (panels.size == 1) listOf(0.4f) else listOf(1f / 3f, 2f / 3f)
        val cuts = listOf(pane.l) + shares.map { pane.l + pane.w * it } + pane.r
        val player = Box(cuts[0], pane.t, cuts[1], pane.b)
        val base = oneColumn(kind, player, win, p.copy(lyrics = 0f), m, shrinkToFit = true, inSplit = false)
        val boxes = panels.mapIndexed { i, kindOf ->
            kindOf to Box(cuts[i + 1] + PANEL_IN, pane.t + win.insets.top + FLOAT, cuts[i + 2] - PANEL_IN, pane.b - win.insets.bottom - FLOAT)
        }
        return base.copy(pane = pane, panels = boxes, preview = if (Panel.LYRICS in panels) base.preview.copy(t = base.preview.b) else base.preview)
    }

    /** The mirror canvas around a cover: the same factor everywhere, so it is never rebuilt for a new size. */
    fun sheetOf(cover: Box): Box {
        val e = cover.w * SHEET_EXTENT
        return Box(cover.l - e, cover.t - e, cover.r + e, cover.b + e)
    }
}
