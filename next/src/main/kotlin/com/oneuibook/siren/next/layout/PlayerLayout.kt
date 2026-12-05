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
 *  - [header]: the lyrics page's title row beside the cover's thumbnail (title, artist, ＋; the one ⋮ comes down beside it), shown by [headerAlpha];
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
    /** 1: the card folded to one row beside the strip (old two-column lyrics on a phone on its side: title, artist, time, ⏯). */
    val plateauFold: Float = 0f,
    /** How much the mirror shows (old: off on the lyrics page; kept beside the lyrics on two columns). */
    val mirror: Float = 1f,
    /** The phone's lyrics background (old pourCover): the cover page at [pourAt] blurred over the pane, by this much. */
    val pour: Float = 0f,
    val pourAt: Box = Box(0f, 0f, 0f, 0f),
    /** How far the plateau turns into the raised block (the phone's sheet); 0 where the queue opens in a column. */
    val raise: Float = 1f,
    /** The queue / info list's opacity in [sheetPanel] (the right column on two columns). */
    val queueAlpha: Float = 0f,
    /** The phone's queue / info sheet up: the stage washed with the blurred cover (old drawSheetWash), by this much. */
    val wash: Float = 0f,
    /** The old card the full plateau is ([PlateauRows.Form]), moving to [formTo] by [formK] while a split expands. */
    val form: PlateauRows.Form = PlateauRows.Form(),
    val formTo: PlateauRows.Form = form,
    val formK: Float = 0f,
    /** The now-playing strip under the plateau (old actionPill / wideStrip) and ⋮ at the player's top right (old more). */
    val strip: Box = Box(0f, 0f, 0f, 0f),
    val stripAlpha: Float = 0f,
    /** The strip's look: the phone's sheet head (grabber, two lines) or the wide capsule (one line). */
    val stripWide: Float = 0f,
    val more: Box = Box(0f, 0f, 0f, 0f),
    val moreAlpha: Float = 0f,
    val preview: Box,
    /** Where the lyrics' lines run (their text edges). */
    val lyrics: Box,
    val lyricsAlpha: Float,
    /**
     * The lines' look (old LyricsView.setBig): 26sp, 22dp apart, the sung line 22 % down the viewport; beside the cover or
     * in the unfolded split, the pane's width over 22 letters (22–26sp), 24dp apart, 30 % down.
     */
    val lyricsSp: Float = LyricsLook.SP,
    val lyricsGap: Float = LyricsLook.GAP,
    /** The sung line's place below [lyrics]' top (dp). */
    val lyricsAnchor: Float = 0f,
    val chips: Box,
    val mini: Box,
    val sheetPanel: Box,
    /** How far the sheet's head rises (old travel = stripTop − sheetTop), dp; 0 where the queue opens in a column. */
    val sheetTravel: Float = 0f,
    val panels: List<Pair<Panel, Box>> = emptyList(),
    val header: Box = Box(0f, 0f, 0f, 0f),
    val headerAlpha: Float = 0f,
    val chipsAlpha: Float = 0f,
    val coverAlpha: Float = 1f,
    /** The pane's corner radius (dp): round while a split's pane rises out of the bottom, square at rest. */
    val paneR: Float = 0f,
    /**
     * Where the cover and its mirror are drawn (null: the whole pane). With the lyrics open on the unfolded screen upright
     * the left half is the cover screen's player and its mirror stays in that half (b30, user "걍 커버랑 같은 화면을 렌더").
     */
    val stage: Box? = null,
    val ghosts: List<Ghost> = emptyList(),
)

/**
 * The old lyrics view's two looks and its text insets (LyricsView pad / setBig / syncLyricsPlace): the phone's 26sp
 * lines 28dp in; the big look beside the cover (26dp in, panel width / 22 letters); on the unfolded screen (not the
 * tablet's thirds) the lines sit where the full screen has them, the window's right half 8 + 26dp in from each side,
 * in the split too (user 12-03 "가사 고정은 개뿔").
 */
object LyricsLook {
    const val SP = 26f
    const val GAP = 22f
    const val BIG_GAP = 24f
    const val PAD = 28f
    const val BIG_PAD = 26f
    const val ANCHOR = 0.22f
    const val BIG_ANCHOR = 0.30f
    /** The unfolded screen's lines: 8dp + 26dp in from the window's right half's sides. */
    const val FULL_IN = 34f

    fun bigSp(paneW: Float) = (paneW / 22f).coerceIn(22f, 26f)
}

/** An element drawn a second time, in place, fading ([PlayerLayout.ghosts]). */
data class Ghost(val part: Part, val box: Box, val alpha: Float) {
    enum class Part { COVER, CHIPS }
}

/** Parts that leave fade out in the first 40 % of a movement, parts that come fade in over the last 40 % (as the plateau rows). */
internal fun fadeOut(t: Float) = (1f - t / 0.4f).coerceIn(0f, 1f)
internal fun fadeIn(t: Float) = ((t - 0.6f) / 0.4f).coerceIn(0f, 1f)

/** The plateau's heights in its compact and raised forms ([PlateauRows]); the full card's comes from [Classic]. */
data class PlateauMetrics(
    val mini: Float = PlateauRows.MINI_H,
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
    /** The lyrics page's header cover (old artSmall): 64dp, 28dp in, 12dp under the status bar. */
    const val THUMB = 64f
    const val THUMB_IN = 28f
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
    /** The lyrics buttons' row ends this far inside its box (PlayerScreen's Chips padding). */
    const val CHIP_END = 4f
    /** The lyrics buttons (old LYRICS_CHIP_H_DP), this far over their row's foot; on ⋮'s row their top is 8dp under the panel's (old LYRICS_CHIP_TOP_DP). */
    const val CHIP_H = 30f
    const val CHIP_FOOT = 2f
    const val CHIP_ROW_UP = 8f + CHIP_H / 2f
    /** A window under this height on its side is a short one (old LAND_FOLD_MAX_H_DP: a phone on its side). */
    const val SHORT_WINDOW = 480f
    /** The handle's touch strip, centred on the band (old SplitHandle: 24dp wide to touch, the whole height). */
    const val HANDLE_W = 24f
    /**
     * In the full window the handle waits at the left edge, its centre this far in (old MainActivity.PARKED_X_DP), over
     * [HANDLE_PARKED_H] in the middle that the system's back swipe leaves to it.
     */
    const val PARKED_X = 14f
    const val HANDLE_PARKED_H = 200f
    /** The split pane's rise: from this far under the window's bottom, with corners this round (old riseSpan, 28dp). */
    const val RISE_GAP = 8f
    const val RISE_R = 28f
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
            plateauFold = lerp(a.plateauFold, b.plateauFold, e),
            mirror = lerp(a.mirror, b.mirror, e),
            pour = lerp(a.pour, b.pour, e), pourAt = lerp(a.pourAt, b.pourAt, e), wash = lerp(a.wash, b.wash, e),
            raise = lerp(a.raise, b.raise, e), queueAlpha = lerp(a.queueAlpha, b.queueAlpha, e),
            form = if (e >= 1f) b.form else a.form, formTo = b.form, formK = if (e >= 1f) 0f else e,
            strip = lerp(a.strip, b.strip, e),
            stripAlpha = lerp(a.stripAlpha, b.stripAlpha, e),
            stripWide = lerp(a.stripWide, b.stripWide, e),
            more = lerp(a.more, b.more, e),
            moreAlpha = lerp(a.moreAlpha, b.moreAlpha, e),
            preview = lerp(a.preview, b.preview, e),
            lyrics = lerp(a.lyrics, b.lyrics, e),
            lyricsAlpha = lerp(a.lyricsAlpha, b.lyricsAlpha, e),
            // (the look snaps at half way, as old setBig did, so the lines are not measured again every frame)
            lyricsSp = if (e >= 0.5f) b.lyricsSp else a.lyricsSp, lyricsGap = if (e >= 0.5f) b.lyricsGap else a.lyricsGap,
            lyricsAnchor = lerp(a.lyricsAnchor, b.lyricsAnchor, e),
            chips = lerp(a.chips, b.chips, e),
            mini = lerp(a.mini, b.mini, e), sheetTravel = lerp(a.sheetTravel, b.sheetTravel, e),
            sheetPanel = lerp(a.sheetPanel, b.sheetPanel, e),
            panels = if (e >= 1f) b.panels else emptyList(),
            stage = if (a.stage == null && b.stage == null) null else lerp(a.stage ?: a.pane, b.stage ?: b.pane, e),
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
        // (b25, user "전체화면일때 핸들 항상 나타나게": a 4dp strip at x 0 was under the back swipe; old: 24dp, centre 14dp)
        val hx = maxOf(band.l + SplitShare.BAND / 2f, PARKED_X)
        val hh = if (band.l + SplitShare.BAND / 2f < PARKED_X) minOf(HANDLE_PARKED_H, win.h) else win.h
        out = out.copy(handle = Box(hx - HANDLE_W / 2f, win.h / 2f - hh / 2f, hx + HANDLE_W / 2f, win.h / 2f + hh / 2f))
        // opening: the pane rises whole out of the bottom, laid out as it will be, while the pages make room; its corners
        // round off on the way (old NowPlaying SPLIT_RISE: dy = (1 − p) × (window + 8dp), radius 28dp → 0 by p²;
        // b27 user "위로 올라오면서 열려야지", it slid in from the right)
        if (p.open < 1f) {
            val dy = (1f - p.open) * (win.h + RISE_GAP)
            out = out.moved(0f, dy).copy(pages = Box(0f, 0f, lerp(win.w, pagesSplit.r, p.open), win.h), paneR = lerp(RISE_R, 0f, p.open * p.open))
        }
        return out
    }

    private fun PlayerLayout.moved(dx: Float, dy: Float) = copy(
        pane = pane.offset(dx, dy), band = band?.offset(dx, dy), handle = handle?.offset(dx, dy),
        cover = cover.offset(dx, dy), sheet = sheet.offset(dx, dy), plateau = plateau.offset(dx, dy),
        preview = preview.offset(dx, dy), lyrics = lyrics.offset(dx, dy), chips = chips.offset(dx, dy),
        mini = mini.offset(dx, dy), sheetPanel = sheetPanel.offset(dx, dy), strip = strip.offset(dx, dy), more = more.offset(dx, dy),
        panels = panels.map { it.first to it.second.offset(dx, dy) },
        header = header.offset(dx, dy), ghosts = ghosts.map { it.copy(box = it.box.offset(dx, dy)) },
        stage = stage?.offset(dx, dy),
    )

    /** The player's content in [pane] for the window's arrangement (split pane, full window): the old app's resting layout. */
    private fun content(
        kind: WindowKind, pane: Box, win: WindowSpec, p: Progress, m: PlateauMetrics, panels: List<Panel>, inSplit: Boolean,
    ): PlayerLayout {
        if (!inSplit && kind == WindowKind.TABLET_SPLIT && panels.isNotEmpty()) return withPanels(kind, pane, win, p, m, panels)
        val r = rest(kind, pane, win, inSplit)
        return when (r.form) {
            Classic.Form.TWO_COL, Classic.Form.PHONE_SIDE, Classic.Form.V4 -> twoColumn(kind, pane, win, p, m, r)
            else -> oneColumn(kind, pane, win, p, m, r, inSplit)
        }
    }

    /** [Classic.rest] for [pane], in window coordinates, with the user's two changes to the 와이드 폴드 cover screen. */
    fun rest(kind: WindowKind, pane: Box, win: WindowSpec, inSplit: Boolean): Classic.Rest {
        val top = if (pane.t <= 0.5f) win.insets.top else 0f
        val r0 = Classic.rest(pane.w, pane.h, top, win.insets.bottom, win.insets.gesture, inSplit, win.density,
            screenW = win.w, screenH = win.h, coverShare = if (kind == WindowKind.SHORT_SIDE && !inSplit) SHORT_SIDE_COVER else 0f)
        var r = r0.copy(cover = r0.cover.offset(pane.l, pane.t), card = r0.card.offset(pane.l, pane.t), strip = r0.strip.offset(pane.l, pane.t),
            preview = r0.preview.offset(pane.l, pane.t), more = r0.more.offset(pane.l, pane.t))
        // the 와이드 폴드 cover screen upright (user 12-05): the cover shrinks just enough that the plateau no longer covers
        // it, the side mirrors filling the gaps
        if (kind == WindowKind.SHORT_COVER && !inSplit && r.cover.b > r.card.t) {
            val s = (r.card.t - r.cover.t).coerceAtLeast(r.cover.w * 0.5f)
            r = r.copy(cover = Box.square(r.cover.cx - s / 2f, r.cover.t, s))
        }
        return r
    }

    /** A phone on its side: the cover's column, of the window (old stageShare there). */
    const val PHONE_SIDE_COL = 0.4f

    /** The 와이드 폴드 cover screen on its side: the cover's column (user 12-05, 4:6). */
    const val SHORT_SIDE_COVER = 0.4f

    private fun oneColumn(kind: WindowKind, pane: Box, win: WindowSpec, p: Progress, m: PlateauMetrics, r: Classic.Rest, inSplit: Boolean = false): PlayerLayout {
        val top = pane.t + win.insets.top
        val bottom = pane.b - win.insets.bottom - FLOAT
        val plateauFull = r.card
        // (old miniTop..miniBottom: the card's lower part, its own height per card, at the foot; diff item 28)
        val plateauCompact = Box(pane.l + FLOAT, bottom - PlateauRows.compactH(PlateauRows.Form.of(r)), pane.r - FLOAT, bottom)
        val coverBig = r.cover
        val thumb = Box.square(pane.l + THUMB_IN, top + 12f, THUMB)
        val l = p.lyrics
        // one ⋮ at the player's top right that never fades for the lyrics: on the lyrics page it comes down to the small
        // cover's middle and ＋ sits just left of it (old NowPlaying moreDy / plusDx; b27 user "삼점메뉴도 사라졌다 나타나게")
        val more = r.more.offset(0f, l * (thumb.cy - r.more.cy))
        val cover = lerp(coverBig, thumb, l)
        val plateau = lerp(plateauFull, plateauCompact, l)
        // the lines: 28dp in (old pad); in the unfolded split, where the full screen has them, in the big look (diff
        // items 26-27)
        val likeFull = inSplit && kind == WindowKind.FOLD_SPLIT
        val textL = if (likeFull) win.w / 2f + LyricsLook.FULL_IN else pane.l + LyricsLook.PAD
        val textR = if (likeFull) win.w - LyricsLook.FULL_IN else pane.r - LyricsLook.PAD
        // queue · Aa · Sing: their foot 10dp over the small plateau, their right end max(12, the lines' left inset + 1)
        // in from the pane's edge (old drawSing0: t = viewport foot − 2 − h, viewport foot = miniTop − 8; r = w − max(12, pad + 1))
        val chipsR = pane.r - maxOf(12f, textL - pane.l + 1f) + CHIP_END
        val chips = Box(pane.l + FLOAT, plateau.t - 8f - CHIPS_H, chipsR, plateau.t - 8f)
        val lyricsBox = Box(textL, thumb.b + 14f, textR, plateauCompact.t - 8f - CHIPS_H)
        // the sung line where the old viewport (to 8dp over the small plateau) had it, 22 % down (30 % big; on the
        // unfolded screen 30 % of the window under the status bar)
        val anchorY = if (likeFull) win.insets.top + LyricsLook.BIG_ANCHOR * (win.h - win.insets.top - win.insets.bottom)
            else lyricsBox.t + (plateauCompact.t - 8f - lyricsBox.t) * LyricsLook.ANCHOR
        val preview = r.preview
        // the queue / info sheet: the player's block goes up to the top on the plateau's background, the strip at the
        // sheet's head under it (old phone sheet), the list under that
        val s = p.sheet
        // (old cLineTop.. / sheetTop: the sheet's head 156dp under the status bar, the block over it)
        val mini = Box(pane.l + FLOAT, top + PlateauRows.MINI_TOP, pane.r - FLOAT, top + PlateauRows.MINI_TOP + m.mini)
        val stripUp = r.strip.offset(0f, top + PlateauRows.SHEET_TOP - r.strip.t)
        val strip = lerp(r.strip, stripUp, s)
        val sheetPanel = Box(pane.l, lerp(pane.b, stripUp.b, s), pane.r, pane.b)
        return PlayerLayout(
            kind = kind, pages = null, pane = pane, band = null, handle = null,
            cover = cover, sheet = sheetOf(cover),
            plateau = lerp(plateau, mini, s), plateauCompact = l, form = PlateauRows.Form.of(r),
            preview = lerp(preview, preview.offset(0f, mini.b - preview.b), s),
            lyrics = lyricsBox, lyricsAlpha = l,
            lyricsSp = if (likeFull) LyricsLook.bigSp(win.w / 2f - 16f) else LyricsLook.SP,
            lyricsGap = if (likeFull) LyricsLook.BIG_GAP else LyricsLook.GAP, lyricsAnchor = anchorY - lyricsBox.t,
            chips = chips, mini = mini, sheetPanel = sheetPanel, sheetTravel = r.strip.t - stripUp.t,
            header = Box(thumb.r + 14f, thumb.t, more.l - 2f, thumb.b), headerAlpha = fadeIn(l), chipsAlpha = fadeIn(l),
            strip = strip, stripAlpha = 1f - l, stripWide = if (r.form == Classic.Form.V4) 1f else 0f, mirror = 1f - l,
            pour = l, pourAt = coverBig, wash = s, queueAlpha = s,
            more = more, moreAlpha = 1f - s,
        )
    }

    /**
     * Cover column | plateau column: the old landStage. Lyrics open (old values, ref_layout.tsv *_lyrics):
     *  - wide ([Classic.Form.TWO_COL]): the cover at the top left at half the window, the whole card under it (user
     *    item 8: the plateau stays whole and the mirror on), the lyrics on the right above the strip at the right's foot;
     *  - phone on its side ([Classic.Form.PHONE_SIDE]): the cover stays, the card folds to one row at the cover's foot
     *    beside the strip, which stays; the lyrics fill the right above them.
     */
    private fun twoColumn(kind: WindowKind, pane: Box, win: WindowSpec, p: Progress, m: PlateauMetrics, r: Classic.Rest): PlayerLayout {
        val top = pane.t + win.insets.top
        // (old panelRect.top with the buttons on ⋮'s row: 23dp over ⋮'s middle (the buttons' 8dp + half their 30), at most
        // 30dp under the status bar; the lines show from 40dp under it (old chipBand: 8 + 30 + 2), just under the buttons;
        // on a short window (old shortWindow, under 480dp: a phone on its side) from the panel's own top, the lines
        // reaching up beside the buttons. Ally QA 12-06: Next's lines started 7dp lower, 47 on a phone on its side)
        val panelTop = minOf(top + 30f, r.more.cy - CHIP_ROW_UP)
        val lyricsTop = panelTop + if (pane.h < SHORT_WINDOW) 0f else CHIP_ROW_UP + CHIP_H / 2f + CHIP_FOOT
        // (the queue / info open in the right column as the lyrics do: old panelRect, no sheet on two columns)
        val l = maxOf(p.lyrics, p.sheet)
        val cover: Box
        val card: Box
        val strip: Box
        val lyricsBox: Box
        var formTo = PlateauRows.Form.of(r)
        var stage: Box? = null
        if (r.form == Classic.Form.V4) {
            // (b30, user "5:5도 안맞잖아" / "이 상황에서는 걍 커버랑 같은 화면을 렌더하면 되는건데": the left half is the cover
            // screen's player, the same one-column composition the split's pane shows, laid out for that half; the lyrics
            // or the queue take the right half; the mirror stays in the left half)
            val half = pane.w / 2f
            val left = Box(pane.l, pane.t, pane.l + half, pane.b)
            val h = rest(kind, left, win, inSplit = true)
            cover = h.cover
            card = h.card
            strip = h.strip
            stage = Box(pane.l, pane.t, lerp(pane.r, left.r, l), pane.b)
            lyricsBox = Box(left.r, lyricsTop, pane.r, pane.b - win.insets.bottom - 20f)
            formTo = PlateauRows.Form.of(h)
        } else if (r.form == Classic.Form.TWO_COL) {
            val half = pane.w / 2f
            val stripB = pane.b - win.insets.bottom - 20f
            // (under the status bar, never onto the card)
            val c = Box.square(pane.l, maxOf(pane.t, minOf(top, stripB - r.card.h - half)), half)
            strip = Box(pane.l + half + 16f, stripB - r.strip.h, pane.r - 16f, stripB)
            card = Box(c.l + 31.2f, stripB - r.card.h, c.r - 8f, stripB)
            cover = c
            lyricsBox = Box(pane.l + half, lyricsTop, pane.r, strip.t - 8f)
        } else {
            cover = r.cover
            strip = r.strip
            // (old phoneSide: the folded card as wide as the strip, at most the cover's column (0.4 of the window) less 24dp
            // a side, centred in that column. Ally QA 12-06, 폴드 울트라 cover screen on its side: tied to the cover's own
            // right edge it came 48dp narrower than old there)
            val col = pane.w * PHONE_SIDE_COL
            val lw = minOf(r.strip.w, col - 48f)
            card = Box(pane.l + col / 2f - lw / 2f, r.strip.t, pane.l + col / 2f + lw / 2f, r.strip.t + PlateauRows.FOLD_H)
            // (old paneInset on a phone's side: the panel 16dp outside the strip's edges, which stand in the right column
            // (at most PHONE_STRIP_MAX wide); tied to the window's right edge it came 14dp further right than old on
            // 폴드 울트라's cover screen, and Aa / Sing with it: Ally QA 12-06)
            lyricsBox = Box(strip.l - PANEL_IN, lyricsTop, strip.r + PANEL_IN, strip.t - 8f)
        }
        // (old wide lyrics: ≡ Aa Sing in one row with the player's ⋮, ending just left of its dots, on its middle;
        // diff item 25: Sing ran under ⋮)
        // (lyricsBox so far is the right column's panel; the lines run 26dp inside it, the big look, or on the unfolded
        // screen where its full screen has them: diff items 26-27)
        val panel = lyricsBox
        val unfolded = kind == WindowKind.FOLD_SPLIT
        val textL = if (unfolded) maxOf(panel.l + PANEL_IN, win.w / 2f + LyricsLook.FULL_IN) else panel.l + LyricsLook.BIG_PAD
        val textR = if (unfolded) win.w - LyricsLook.FULL_IN else panel.r - LyricsLook.BIG_PAD
        val text = Box(textL, panel.t, textR, panel.b)
        val chipsR = minOf(textR - 1f, r.more.l + 4f) + CHIP_END
        // (the buttons themselves on ⋮'s middle: they stand CHIP_FOOT over their row's foot. Ally QA 12-06: the row was
        // centred there, the buttons 3dp under it)
        val chipsB = r.more.cy + CHIP_H / 2f + CHIP_FOOT
        val chipsTop = Box(text.l, chipsB - CHIPS_H, chipsR, chipsB)
        // (old anchorY: 0.30 of the panel from its own top, the buttons' band included)
        val anchorY = if (unfolded) win.insets.top + LyricsLook.BIG_ANCHOR * (win.h - win.insets.top - win.insets.bottom)
            else panelTop + (panel.b - panelTop) * LyricsLook.BIG_ANCHOR
        val fold = if (r.form == Classic.Form.PHONE_SIDE) l else 0f
        val form = PlateauRows.Form.of(r)
        return PlayerLayout(
            kind = kind, pages = null, pane = pane, band = null, handle = null,
            cover = lerp(r.cover, cover, l), sheet = sheetOf(lerp(r.cover, cover, l)),
            plateau = lerp(r.card, card, l), plateauCompact = 0f, plateauFold = fold,
            form = if (l >= 1f) formTo else form, formTo = formTo, formK = if (l >= 1f) 0f else l,
            // (b30, user "가사창 계속 재생창 위 버튼 전부 겹쳐짐": the queue opened from the lyrics takes their place in the right
            // column, as old setPanel(2) did; the lyrics and their buttons go while it comes, and come back as it goes)
            preview = r.preview, lyrics = text, lyricsAlpha = p.lyrics * (1f - p.sheet),
            lyricsSp = LyricsLook.bigSp(if (unfolded) win.w / 2f - 16f else panel.w + 2f * PANEL_IN), lyricsGap = LyricsLook.BIG_GAP,
            lyricsAnchor = (anchorY - text.t).coerceIn(0f, text.h),
            chips = chipsTop, chipsAlpha = fadeIn(p.lyrics) * (1f - p.sheet),
            mini = Box(panel.l + PANEL_IN, top + FLOAT, panel.r - PANEL_IN, top + FLOAT + m.mini),
            sheetPanel = Box(panel.l, top + 4f, panel.r, panel.b), queueAlpha = p.sheet, raise = 0f,
            strip = lerp(r.strip, strip, l), stripAlpha = 1f, stripWide = 1f,
            more = r.more, moreAlpha = 1f,
            // (b30 "5대5": on two columns the cover's half keeps its mirror; the right half is the block's)
            stage = stage ?: if (r.form == Classic.Form.TWO_COL) Box(pane.l, pane.t, pane.l + pane.w / 2f, pane.b) else null,
        )
    }

    /** Full-width tablet with side panels (§3.5): one panel = player 4 : panel 6, two = 1:1:1. */
    private fun withPanels(
        kind: WindowKind, pane: Box, win: WindowSpec, p: Progress, m: PlateauMetrics, panels: List<Panel>,
    ): PlayerLayout {
        val shares = if (panels.size == 1) listOf(0.4f) else listOf(1f / 3f, 2f / 3f)
        val cuts = listOf(pane.l) + shares.map { pane.l + pane.w * it } + pane.r
        val player = Box(cuts[0], pane.t, cuts[1], pane.b)
        val base = oneColumn(kind, player, win, p.copy(lyrics = 0f), m, rest(kind, player, win, inSplit = true))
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
