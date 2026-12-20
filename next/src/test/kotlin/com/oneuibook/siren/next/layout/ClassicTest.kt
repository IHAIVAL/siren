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

    private fun check(shot: String, w: Float, h: Float, density: Float, side: Boolean = false, form: Classic.Form, preview: Boolean = true, screen: Pair<Float, Float>? = null, fit: Boolean = false) {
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
        // (b32, the user's word 12-06, two places where Next leaves the old layout on purpose:
        //  - "접은화면 플래토 … 시간줄이랑 버튼줄이랑 간격 너무 넓지 않나?": the phone-shaped card's title, bar and times
        //    stand DOWN lower (66 → 52dp over the transport), the card that much thinner; the cover has that much more room
        //    and stands up to that much lower in it;
        //  - "전체화면에서 플래토가 앨범 좀 가리지 않나?" → A: the v4 cover ends at the card's top, centred.)
        //  (0.0.7 feedback 15, "커버 가로에서 음질표기 좀 너무 붙네": a phone-sized window on its side has its card
        //  PlateauRows.PHONE_SIDE_ROOM taller, its title, bar and times that much higher, the buttons where the old ones are)
        val down = if (rest.form == Classic.Form.BLEED && !rest.shortCover) 66f - Classic.BLEED_TIMES_UP
            else if (rest.form == Classic.Form.PHONE_SIDE) -PlateauRows.PHONE_SIDE_ROOM else 0f
        // (b67, the user's word 12-07 "스와이프 제스처-재생중바-플래토 사이 간격은 줄여", a fourth place: the strip's foot 16dp
        // over the navigation area where the old one had 20 (wide windows; here no gesture area), and the card's foot
        // STRIP_DOCK_GAP over the strip on every window. The card and everything over it come down by [lift], the strip by
        // [stripDown]; the cover, sized as before, stands up to [lift] lower)
        val stripDown = if (form == Classic.Form.V4 || form == Classic.Form.TWO_COL || form == Classic.Form.PHONE_SIDE) 20f - Classic.STRIP_NAV_GAP else 0f
        val oldStrip0 = d["view:wideStrip"] ?: d["view:actionPill"]
        val oldGap = if (oldStrip0 != null) oldStrip0.t - d.getValue("view:infoCard").b else Classic.STRIP_DOCK_GAP
        // (two columns centre their block in the window: it comes down half the strip's way)
        // (user 12-12 "플래토 아래 여백 좀 좁지 않나": the gap 8 → STRIP_DOCK_GAP; the card that much higher, half of it
        // where the block is centred)
        val gapMore = Classic.STRIP_DOCK_GAP - 8f
        val lift = if (form == Classic.Form.TWO_COL) (stripDown - gapMore) / 2f else stripDown + maxOf(0f, oldGap - 8f) - gapMore
        // (the cover of two columns sits in its own column, not on the card: it keeps the strip's half way down)
        val coverLift = if (form == Classic.Form.TWO_COL) stripDown / 2f else lift
        // (b67, the user's word 12-07 "플래토 상하 좀 더 줄이지? 아티스트 탭 뒤로 재생바 물결 지나가게 하고 여타 여백좀
        // 줄이면", a fifth place, the phone-shaped cards: the buttons [ft] lower (less foot), the bar and times with them,
        // the title [ft] lower and the card's top [trim] lower in all (less room over the title); the cover has that much
        // more room. User 12-12 "재생바와 아티스트 사이 간격 복구": the bar 72dp under the title again, as 0.20.0)
        val bleed = form == Classic.Form.BLEED || form == Classic.Form.BLEED_SIDE
        val bs = form == Classic.Form.BLEED_SIDE
        // (the short-cover card's buttons stood stripH − 110dp under the strip's top; now the one rule)
        val ft = if (!bleed) 0f else if (rest.shortCover) 68f - rest.strip.h else (if (bs) 32f else 40f) - Classic.bleedFoot(bs)
        val trim = if (bleed) ft + (if (bs) 11f else 20f) - Classic.bleedPad(bs) else 0f
        val oldArt = d["rect:art"]
        // (b42, the user's word 12-06 "와이드 폴드 내부(4:3 에뮬레이팅)인데 커버 왜 꽉 차지..?", a third place: the wide upright
        // window too short for the whole cover over the card. The cover ends at the card's top, whole and centred; the
        // card, the strip and the lines are the cover's width, where the old ones are otherwise.)
        val fitTo: R? = if (fit) d.getValue("view:infoCard").let { c -> val size = c.t + down + lift + trim - pane.t; val mid = (pane.l + pane.r) / 2f
            R(mid - size / 2f, pane.t, mid + size / 2f, pane.t + size) } else null
        if (fitTo != null) {
            near("cover", rest.cover, fitTo)
            assertEquals("$shot cover whole, inside the window", true, rest.cover.w < pane.r - pane.l - 2f * Classic.PLATEAU_FLOAT && abs(rest.cover.w - rest.cover.h) < 0.01f)
        } else if (form == Classic.Form.BLEED_SIDE && lift + trim > 0f && oldArt != null) {
            // (the split's side: the cover takes the room down to the card, so it is [lift] + [trim] bigger, centred, from the top)
            val size = oldArt.b - oldArt.t + lift + trim
            val mid = (oldArt.l + oldArt.r) / 2f
            near("cover", rest.cover, R(mid - size / 2f, oldArt.t, mid + size / 2f, oldArt.t + size))
        } else if ((down > 0f || coverLift > 0f || trim > 0f) && form != Classic.Form.V4 && oldArt != null) {
            val c = rest.cover
            val most = maxOf(0f, down) + coverLift + trim
            assertEquals("$shot cover: Next $c vs old $oldArt, at most $most lower", true, abs(c.l + pane.l - oldArt.l) <= 1.2f && abs(c.w - (oldArt.r - oldArt.l)) <= 1.2f &&
                abs(c.h - (oldArt.b - oldArt.t)) <= 1.2f && c.t + pane.t >= oldArt.t - 1.2f && c.t + pane.t <= oldArt.t + most + 1.2f)
        } else if (form == Classic.Form.V4 && oldArt != null) {
            val top = d.getValue("view:infoCard").t + lift
            val size = minOf(oldArt.b - oldArt.t, top - oldArt.t)
            val mid = (oldArt.l + oldArt.r) / 2f
            near("cover", rest.cover, R(mid - size / 2f, oldArt.t, mid + size / 2f, oldArt.t + size))
        } else near("cover", rest.cover, oldArt)
        // (two columns on its side: the card fills the window's right half exactly, not what is right of the cover's melt;
        // the user's 5:5 rule, b30 "가로에서도 5대5 안지켜짐", replaces the old left edge there)
        val oldCard = d["view:infoCard"]?.let { it.copy(t = it.t + lift, b = it.b + lift) }?.let {
            // (the split's side: a card as wide as the cover and 12dp each side widens with the cover)
            if (form == Classic.Form.BLEED_SIDE && pane.r - pane.l >= 560f && it.r - it.l < pane.r - pane.l - 2f * Classic.PLATEAU_FLOAT - 0.5f)
                it.copy(l = it.l - (lift + trim) / 2f, r = it.r + (lift + trim) / 2f) else it }
        // (now-playing bar §4, the user's card 12-20 02:20 KST "1안", a sixth place: on two columns the right block no longer
        // stands centred in the window; its strip's foot is on the cover's foot line, the card right over the strip and the
        // lyric preview right over the card. Their sizes and sides are the old ones; their heights follow the cover's foot)
        val foot = rest.cover.b + pane.t
        // (2.0.0 b68 V3: and 8dp from the middle and from the window's edge, 0 / 16 before; 2.5.0 round Q1: TWO_COL_M from both)
        near("plateau", rest.card, if (form == Classic.Form.TWO_COL && oldCard != null)
            oldCard.copy(l = pane.l + (pane.r - pane.l) / 2f + Classic.TWO_COL_M, r = pane.r - Classic.TWO_COL_M,
                t = foot - rest.strip.h - Classic.STRIP_DOCK_GAP - (oldCard.b - oldCard.t), b = foot - rest.strip.h - Classic.STRIP_DOCK_GAP)
            else oldCard?.copy(t = oldCard.t + down + trim)?.let { if (fitTo != null) it.copy(l = fitTo.l, r = fitTo.r) else it })
        val oldStrip = (d["view:wideStrip"] ?: d["view:actionPill"]?.let { R(pane.l + Classic.PLATEAU_FLOAT, it.t, pane.r - Classic.PLATEAU_FLOAT, it.t + rest.strip.h) })
            ?.let { val k = if (form == Classic.Form.TWO_COL) (stripDown + gapMore) / 2f else stripDown; it.copy(t = it.t + k, b = it.b + k) }
        near("strip", rest.strip, if (form == Classic.Form.TWO_COL && oldStrip != null) oldStrip.copy(l = pane.l + (pane.r - pane.l) / 2f + Classic.TWO_COL_M, r = pane.r - Classic.TWO_COL_M,
                t = foot - (oldStrip.b - oldStrip.t), b = foot)
            else if (fitTo != null) oldStrip?.copy(l = fitTo.l, r = fitTo.r) else oldStrip)
        near("more", rest.more.let { Box(it.l + pane.l, it.t, it.r + pane.l, it.b).offset(-pane.l, 0f) }, d["view:more"]?.let { R(it.l, it.t, it.r, it.b) })
        if (preview) near("preview", rest.preview, d["rect:nowLineRect"]?.let { r ->
            if (form == Classic.Form.TWO_COL) r.copy(l = pane.l + (pane.r - pane.l) / 2f + Classic.TWO_COL_M + 24f, r = pane.r - Classic.TWO_COL_M - 24f,
                t = rest.card.t + pane.t - 12f - (r.b - r.t), b = rest.card.t + pane.t - 12f)
            else r.copy(t = r.t + down + lift + trim, b = r.b + down + lift + trim).let { if (fitTo != null) it.copy(l = fitTo.l + 16f, r = fitTo.r - 16f) else it } })
        // the card's rows (PlateauRows.classic), in the old card's coordinates (the card's top DOWN lower, see above: the
        // title, the bar and the times with it, the buttons where the old ones are)
        val card = d.getValue("view:infoCard").let { it.copy(t = it.t + down + lift + trim, b = it.b + lift) }
        val rows = PlateauRows.of(card.r - card.l, 0f, PlateauRows.Form.of(rest))
        assertEquals("$shot card height", card.b - card.t, rows.height, 1.2f)
        val buttons = setOf("view:shuffleBtn", "view:prev", "view:play", "view:next", "view:repeatBtn")
        val upper = setOf("view:title", "view:artist", "view:plus", "view:heart", "view:more")
        fun old(view: String): R? = d[view]?.let { val k = if (view in buttons) lift + ft else if (view in upper) down + lift + ft else down + lift + ft
            it.copy(t = it.t + k, b = it.b + k) }
        fun row(part: PlateauRows.Part, view: String, tol: Float = 1.5f, height: Boolean = true) {
            val r = old(view) ?: return
            val b = rows[part].box.offset(card.l, card.t)
            val ok = abs(b.cx - (r.l + r.r) / 2) <= tol && abs(b.cy - (r.t + r.b) / 2) <= tol && (!height || abs(b.h - (r.b - r.t)) <= tol)
            assertEquals("$shot $part: Next $b vs old $r", true, ok)
        }
        // (＋: the old card's height and middle row; 3.6.0, user 12-20 "플러스 버튼 정렬 안맞는거 아니여?": its ink ends on the
        // bar's right end, where the old card had it 8dp inside)
        old("view:plus")?.let { r ->
            val b = rows[PlateauRows.Part.ACTIONS].box.offset(card.l, card.t)
            assertEquals("$shot ＋ middle row: Next $b vs old $r", true, abs(b.cy - (r.t + r.b) / 2) <= 1.5f && abs(b.h - (r.b - r.t)) <= 1.5f)
            assertEquals("$shot ＋ ink's right end on the bar's", rows[PlateauRows.Part.BAR].box.r, rows[PlateauRows.Part.ACTIONS].box.cx + PlateauRows.PLUS_INK_HALF, 0.5f)
        }
        for ((part, view) in listOf(PlateauRows.Part.SHUFFLE to "view:shuffleBtn", PlateauRows.Part.PREV to "view:prev", PlateauRows.Part.PLAY to "view:play",
            PlateauRows.Part.NEXT to "view:next", PlateauRows.Part.REPEAT to "view:repeatBtn"))
            // (with the times nearer, ⏯'s touch box stops 4dp into their row, old `clear`: 82dp for the old 88, the glyph the same)
            row(part, view, height = !(down > 0f && part == PlateauRows.Part.PLAY))
        if (down > 0f) assertEquals("$shot ⏯ box", 82f, rows[PlateauRows.Part.PLAY].box.h, 0.01f)
        // the times: their left / right edges and middles (their text width differs)
        for ((part, view) in listOf(PlateauRows.Part.ELAPSED to "view:elapsed", PlateauRows.Part.REMAIN to "view:remain")) {
            val r = old(view)!!
            val b = rows[part].box.offset(card.l, card.t)
            val edge = if (part == PlateauRows.Part.ELAPSED) abs(b.l - r.l) else abs(b.r - r.r)
            assertEquals("$shot $part: Next $b vs old $r", true, edge <= 1.5f && abs(b.cy - (r.t + r.b) / 2) <= 1.5f)
        }
        val t = old("view:title")!!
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
    @Test fun wideFoldInner() = check("ref_wide_fold_inner_player", 704f, 933f, 2.625f, form = Classic.Form.BLEED, fit = true)
    @Test fun wideFoldInnerSplit() = check("ref_wide_fold_inner_side_player", 557.4f, 704f, 2.625f, side = true, form = Classic.Form.BLEED_SIDE, preview = false, screen = 933f to 704f)
    @Test fun wideFoldInnerSideFull() = check("ref_wide_fold_inner_side_full", 933f, 704f, 2.625f, form = Classic.Form.TWO_COL)
    @Test fun tablet() = check("ref_tablet_player", 876f, 1400f, 2f, form = Classic.Form.BLEED)
    @Test fun tabletSplit() = check("ref_tablet_side_player", 930.5f, 876f, 2f, side = true, form = Classic.Form.BLEED_SIDE, preview = false, screen = 1400f to 876f)
    @Test fun tabletSideFull() = check("ref_tablet_side_full", 1400f, 876f, 2f, form = Classic.Form.TWO_COL)
}
