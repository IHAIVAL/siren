package com.oneuibook.siren.next.layout

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.abs

/**
 * Siren Next's resting player layout is the old app's (0.20.0): every window of the comparison set, against the old
 * player's own layout dumped by ScreenChangeTest.nextReferenceShots (ref_layout.tsv, dp, window coordinates; status
 * and navigation bars 0 there).
 */
class ClassicTest {
    private data class R(val l: Float, val t: Float, val r: Float, val b: Float)

    private val ref: Map<String, Map<String, R>> by lazy {
        val m = HashMap<String, HashMap<String, R>>()
        javaClass.getResourceAsStream("/ref_layout.tsv")!!.bufferedReader().forEachLine { line ->
            val p = line.split('\t')
            if (p.size < 6 || !(p[1].startsWith("view:") || p[1].startsWith("rect:"))) return@forEachLine
            if (p.size > 6 && p[6] == "shown=false") return@forEachLine
            m.getOrPut(p[0]) { HashMap() }[p[1]] = R(p[2].toFloat(), p[3].toFloat(), p[4].toFloat(), p[5].toFloat())
        }
        m
    }

    private fun check(shot: String, w: Float, h: Float, density: Float, side: Boolean = false, form: Classic.Form, preview: Boolean = true, screen: Pair<Float, Float>? = null) {
        val d = ref.getValue(shot)
        val pane = d.getValue("rect:rect")
        val win = screen?.let { R(0f, 0f, it.first, it.second) } ?: R(0f, 0f, pane.r, pane.b)
        val rest = Classic.rest(pane.r - pane.l, pane.b - pane.t, 0f, 0f, 0f, side, density, screenW = win.r - win.l, screenH = win.b - win.t)
        assertEquals("$shot form", form, rest.form)
        fun near(what: String, b: Box, r: R?, tol: Float = 1.2f) {
            if (r == null) return
            val ok = abs(b.l + pane.l - r.l) <= tol && abs(b.t + pane.t - r.t) <= tol && abs(b.r + pane.l - r.r) <= tol && abs(b.b + pane.t - r.b) <= tol
            assertEquals("$shot $what: Next $b vs old $r (pane at ${pane.l},${pane.t})", true, ok)
        }
        near("cover", rest.cover, d["rect:art"])
        // (two columns on its side: the card fills the window's right half exactly, not what is right of the cover's melt;
        // the user's 5:5 rule, b30 "가로에서도 5대5 안지켜짐", replaces the old left edge there)
        val oldCard = d["view:infoCard"]
        near("plateau", rest.card, if (form == Classic.Form.TWO_COL && oldCard != null)
            oldCard.copy(l = pane.l + (pane.r - pane.l) / 2f) else oldCard)
        val oldStrip = d["view:wideStrip"] ?: d["view:actionPill"]?.let { R(pane.l + Classic.PLATEAU_FLOAT, it.t, pane.r - Classic.PLATEAU_FLOAT, it.t + rest.strip.h) }
        near("strip", rest.strip, if (form == Classic.Form.TWO_COL && oldStrip != null) oldStrip.copy(l = pane.l + (pane.r - pane.l) / 2f) else oldStrip)
        near("more", rest.more.let { Box(it.l + pane.l, it.t, it.r + pane.l, it.b).offset(-pane.l, 0f) }, d["view:more"]?.let { R(it.l, it.t, it.r, it.b) })
        if (preview) near("preview", rest.preview, d["rect:nowLineRect"]?.let { r ->
            if (form == Classic.Form.TWO_COL) r.copy(l = pane.l + (pane.r - pane.l) / 2f + 24f) else r })
        // the card's rows (PlateauRows.classic), in the old card's coordinates
        val card = d.getValue("view:infoCard")
        val rows = PlateauRows.of(card.r - card.l, 0f, 0f, PlateauRows.Form.of(rest))
        assertEquals("$shot card height", card.b - card.t, rows.height, 1.2f)
        fun row(part: PlateauRows.Part, view: String, tol: Float = 1.5f, height: Boolean = true) {
            val r = d[view] ?: return
            val b = rows[part].box.offset(card.l, card.t)
            val ok = abs(b.cx - (r.l + r.r) / 2) <= tol && abs(b.cy - (r.t + r.b) / 2) <= tol && (!height || abs(b.h - (r.b - r.t)) <= tol)
            assertEquals("$shot $part: Next $b vs old $r", true, ok)
        }
        row(PlateauRows.Part.ACTIONS, "view:plus")
        for ((part, view) in listOf(PlateauRows.Part.SHUFFLE to "view:shuffleBtn", PlateauRows.Part.PREV to "view:prev", PlateauRows.Part.PLAY to "view:play",
            PlateauRows.Part.NEXT to "view:next", PlateauRows.Part.REPEAT to "view:repeatBtn")) row(part, view)
        // the times: their left / right edges and middles (their text width differs)
        for ((part, view) in listOf(PlateauRows.Part.ELAPSED to "view:elapsed", PlateauRows.Part.REMAIN to "view:remain")) {
            val r = d.getValue(view)
            val b = rows[part].box.offset(card.l, card.t)
            val edge = if (part == PlateauRows.Part.ELAPSED) abs(b.l - r.l) else abs(b.r - r.r)
            assertEquals("$shot $part: Next $b vs old $r", true, edge <= 1.5f && abs(b.cy - (r.t + r.b) / 2) <= 1.5f)
        }
        val t = d.getValue("view:title")
        val tb = rows[PlateauRows.Part.TITLE].box.offset(card.l, card.t)
        assertEquals("$shot title: Next $tb vs old $t", true, abs(tb.l - t.l) <= 1.5f && abs(tb.t - t.t) <= 1.5f && abs(tb.b - t.b) <= 1.5f)
        row(PlateauRows.Part.QUALITY, "view:audioBadge", height = false)
        assertEquals(w, pane.r - pane.l + (if (side) w - (pane.r - pane.l) else 0f), 1f)
        assertEquals(h, pane.b - pane.t, 1f)
    }

    @Test fun phone() = check("ref_phone_player", 410.7f, 890.7f, 2.625f, form = Classic.Form.BLEED)
    @Test fun phoneSide() = check("ref_phone_side_player", 890.7f, 410.7f, 2.625f, form = Classic.Form.PHONE_SIDE)
    @Test fun foldUltraCover() = check("ref_fold_ultra_cover_player", 368.8f, 904.8f, 2.625f, form = Classic.Form.BLEED)
    @Test fun foldUltraCoverSide() = check("ref_fold_ultra_cover_side_player", 904.8f, 368.8f, 2.625f, form = Classic.Form.PHONE_SIDE, preview = false)
    @Test fun foldUltraInner() = check("ref_fold_ultra_inner_player", 706.7f, 822.9f, 2.625f, form = Classic.Form.V4)
    @Test fun foldUltraInnerSide() = check("ref_fold_ultra_inner_side_player", 822.9f, 706.7f, 2.625f, form = Classic.Form.TWO_COL)
    @Test fun wideFoldCover() = check("ref_wide_fold_cover_player", 474.7f, 750.9f, 2.625f, form = Classic.Form.BLEED)
    @Test fun wideFoldCoverSide() = check("ref_wide_fold_cover_side_player", 750.9f, 474.7f, 2.625f, form = Classic.Form.PHONE_SIDE)
    @Test fun wideFoldInner() = check("ref_wide_fold_inner_player", 704f, 933f, 2.625f, form = Classic.Form.BLEED)
    @Test fun wideFoldInnerSplit() = check("ref_wide_fold_inner_side_player", 557.4f, 704f, 2.625f, side = true, form = Classic.Form.BLEED_SIDE, preview = false, screen = 933f to 704f)
    @Test fun wideFoldInnerSideFull() = check("ref_wide_fold_inner_side_full", 933f, 704f, 2.625f, form = Classic.Form.TWO_COL)
    @Test fun tablet() = check("ref_tablet_player", 876f, 1400f, 2f, form = Classic.Form.BLEED)
    @Test fun tabletSplit() = check("ref_tablet_side_player", 930.5f, 876f, 2f, side = true, form = Classic.Form.BLEED_SIDE, preview = false, screen = 1400f to 876f)
    @Test fun tabletSideFull() = check("ref_tablet_side_full", 1400f, 876f, 2f, form = Classic.Form.TWO_COL)
}
