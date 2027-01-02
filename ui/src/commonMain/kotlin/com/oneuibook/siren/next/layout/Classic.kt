package com.oneuibook.siren.next.layout

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * The old player's resting layout (0.20.0, NowPlaying.computeSlots → bleedSlots / coverFit / wideSlots and the card
 * placement in layoutBleed / layoutWide), ported value for value so Siren Next places the cover, the plateau, the
 * strip under it, the lyric preview and ⋮ where the old app does (user 12-05: "옛 앱 그대로"). All dp, in the player
 * pane's coordinates (0,0 at its top-left). Checked against the old app's own layout dump (test resources
 * ref_layout.tsv) by ClassicTest.
 */
object Classic {
    /** Which of the old layouts a pane gets. */
    enum class Form {
        /** Portrait phone-shaped pane (old fullBleed): cover from the top across the pane, card, strip at the foot. */
        BLEED,
        /** The same in a split's player pane (old fullBleed with side): thinner card rows. */
        BLEED_SIDE,
        /**
         * A wide pane not wide enough for two columns (old wideSlots v4): cover ≤ 560dp centred, card and strip under it. A
         * tablet's pane beside the pages rests so when it is wide, whatever its shape (12-25).
         */
        V4,
        /** A wide pane on its side (old landStage, landB): cover left half, preview · card · strip on the right, the strip's foot on the cover's (§4). */
        TWO_COL,
        /** A phone-sized window on its side (old landStage + phoneSide): cover at full height, the block at the foot. */
        PHONE_SIDE,
        /** One row along the window's foot ([com.oneuibook.siren.next.ui.PlayBar]): no cover or strip of its own, laid out by [PlateauRows] alone. */
        LINE,
        /**
         * The card under the cover at the left half while lyrics or the queue fill the right (old layoutWide stage 3 on a
         * v4 window): 16sp title, rows 12dp in, [STAGE_CARD_H] tall.
         */
        STAGE,
    }

    /** Old stage-3 card: 62 + 18 + 10 + 10 + CARD_TRANSPORT 66 + foot 40 + 6 (no volume). */
    const val STAGE_CARD_H = 212f
    /** Old stage-3 card: at most this wide, [STAGE_SIDE] from the half's edges. */
    const val STAGE_CARD_MAX = 420f
    const val STAGE_SIDE = 8f

    data class Rest(
        val form: Form,
        val cover: Box,
        val card: Box,
        val strip: Box,
        val preview: Box,
        val more: Box,
        /** Rows of the card, from its top: see [PlateauRows.classic]. */
        val cardCut: Float,
        /** The old Ui.cover() (short cover screen): its own strip and transport sizes. */
        val shortCover: Boolean,
        /**
         * The 재생 중 strip shows (§1). Off, [card] stands on the strip's foot line and [preview] with it, the cover where it
         * was; [strip] is the strip's box as far under the card as it would stand under it, for the ways it comes and goes.
         */
        val stripOn: Boolean = true,
        /**
         * 3.6.2: the card's face is off ([BARE_LIFT], [BARE_TITLE_GAP], [BARE_CTRL_GAP]): its rows spread up and down and
         * the transport stands higher over the strip (phone-shaped cards only, [Form.BLEED] / [Form.BLEED_SIDE]).
         */
        val faceOff: Boolean = false,
        /** 3.6.4: the volume bar under the transport ([VOL_ROW] more card; [Form.BLEED], [Form.BLEED_SIDE], [Form.V4], [Form.TWO_COL]). */
        val volume: Boolean = false,
    )

    // ---- old constants (NowPlaying, ScreenClass) ----
    const val WIDE_MIN_W = 600f
    const val WIDE_MIN_H = 480f
    const val FOLD_UPRIGHT_MIN_RATIO = 1.25f
    const val FOLD_UPRIGHT_MAX_RATIO = 1.45f
    const val EXPANDED_MIN_W = 840f
    const val TWO_COLUMN_MIN_W = 780f
    const val SIDE_SPLIT_MIN_W = 640f
    const val SIDE_SPLIT_MAX_H = 480f
    const val PLATEAU_FLOAT = 8f
    const val STRIP_H = 72f
    const val STRIP_H_COVER = 64f
    const val STRIP_GAP = 4f
    /** (b67, user "스와이프 제스처-재생중바-플래토 사이 간격은 줄여": 18 → 12, the strip's foot 16dp over the window's edge) */
    const val STRIP_GESTURE_MAX = 12f
    /** The strip's foot over the navigation area on wide windows (b67: 20 → 16, as the gesture one). */
    const val STRIP_NAV_GAP = 16f
    const val CIDER_TOP_SHARE = 0.2f
    const val TOP_SHARE_MIN_FREE = 48f
    const val MIN_REFLECTION = 40f
    const val V4_CARD_MAX = 560f
    const val WIDE_STRIP_H_TABLET = 56f
    const val WIDE_STRIP_H_TALL = 66f
    const val SHORT_STRIP_H = 54f
    const val SHORT_CARD_CUT = 30f
    const val PHONE_SIDE_CARD_CUT = 16f
    const val TITLE_TO_SEEK = 82f
    /**
     * The card's foot over the 재생 중 strip (b67, user "…재생중바-플래토 사이 간격은 줄여": 14 → 8; user 12-12 "플래토 아래
     * 여백 좀 좁지 않나": 8 → 12, between the two).
     */
    const val STRIP_DOCK_GAP = 12f
    const val LAND_COL_MARGIN = 32f
    const val LAND_BLEED_SHARE = 0.05f
    /**
     * Two columns on an unfolded screen (2.5.0 round Q1, user 12-09 "ㅇㅇ"): the card and the strip stand this far from
     * the window's edge and from its middle, in both columns, at rest and with the lyrics open; and the cover's melt
     * past the middle is at most [TWO_COL_MELT], so it ends before the card (it was 5 % of the cover, ~22dp, under it).
     */
    const val TWO_COL_M = 16f
    const val TWO_COL_MELT = 12f
    const val LAND_FOLD_MAX_H = 480f
    /** The card under the cover is never narrower than this (old STAGE_CARD_MIN_W). */
    const val STAGE_CARD_MIN_W = 280f
    /** The least room between a cover and the card under it in its column (old STAGE_CARD_GAP_DP). */
    const val STAGE_CARD_GAP = 14f
    const val PHONE_STRIP_MAX = 420f
    /** Three 22sp lines at 1.3, or two and a two-line 15sp translation (old NOW_LINE_ROOM_SP). */
    fun lineRoom(fontScale: Float = 1f) = max(22f * 1.3f * 3f, 22f * 1.3f * 2f + 15f * 1.3f * 2f) * fontScale
    /** ⋮ at the top right of the player (old placeMoreTop): its box. */
    const val MORE = 48f
    const val MORE_WIDE = 38f

    private fun wide(w: Float, h: Float) = w >= WIDE_MIN_W && h >= WIDE_MIN_H
    fun landscapePlayer(w: Float, h: Float) = w >= h && h < WIDE_MIN_H
    fun shortCover(w: Float, h: Float): Boolean { val r = h / max(1f, w); return w < WIDE_MIN_W && r > 1f && r <= 1.75f }
    fun uprightSingle(w: Float, h: Float) = wide(w, h) && h >= FOLD_UPRIGHT_MIN_RATIO * w
    fun foldUpright(w: Float, h: Float) = wide(w, h) && h >= FOLD_UPRIGHT_MIN_RATIO * w && h < FOLD_UPRIGHT_MAX_RATIO * w
    fun phoneOnItsSide(w: Float, h: Float) = landscapePlayer(w, h) && w >= SIDE_SPLIT_MIN_W && h <= SIDE_SPLIT_MAX_H && w >= 1.5f * h
    fun twoColumnPlayer(w: Float, h: Float) = (wide(w, h) && w >= TWO_COLUMN_MIN_W && w >= 1.1f * h) || phoneOnItsSide(w, h)
    fun splitPlayerWindow(w: Float, h: Float) = wide(w, h) || phoneOnItsSide(w, h)
    /**
     * The player beside the pages (old ScreenClass.splitPlayer): any wide window (600 × 480dp) under 1.3 times as tall as
     * wide and not a tall unfolded inner screen held upright. The 폴드 울트라 inner (707 × 823dp, 1.16) splits (b25, user
     * "폴드 울트라 스플릿뷰로 열리지도 않고": the 840dp Expanded rule is only the pages' tablet look, old browseTablet).
     */
    fun splitWindow(w: Float, h: Float) = wide(w, h) && h < 1.3f * w && !foldUpright(w, h)
    /** The old Dock.tabletFor: the wide strip's height. */
    fun tabletDock(w: Float, h: Float) = ShellForm.foot(w, h) == ShellForm.Bar.TABLET_ROW

    /** The old autoTopBand: [share] of the free height above the cover, none under [threshold]. */
    fun autoTopBand(free: Float, share: Float, minTop: Float, threshold: Float): Float =
        if (free < threshold || free <= 0f) 0f else min(free, max(minTop, free * share))

    /**
     * The resting layout of a [w] × [h] pane. [top]: the status bar over it; [nav] / [gesture]: the navigation bar and the
     * gesture area under it; [side]: the pane is beside the pages; [density]: px per dp (the old app floored a few
     * lengths to whole pixels).
     */
    fun rest(w: Float, h: Float, top: Float, nav: Float, gesture: Float, side: Boolean, density: Float, fontScale: Float = 1f,
             screenW: Float = w, screenH: Float = h, translation: Boolean = false, coverShare: Float = 0f, strip: Boolean = true,
             /** 3.6.2: the card's face is on (Looks.plateauFace); off, the phone-shaped card spreads ([Rest.faceOff]). */
             face: Boolean = true,
             /** 3.6.4: the volume bar (Looks.volumeBar), [Rest.volume]. */
             volume: Boolean = false,
             /** A tablet's pane beside the pages in its wide form (12-25): [Form.V4] whatever its shape. */
             wide: Boolean = false): Rest {
        // (12-27: in a window with lines the strip is as tall at every width of the pane as in the player's own place; from 840dp on
        // it was the tablet's, and the card and the strip went 10dp in one frame of the handle's way to 2/3)
        if (wide) return v4(w, h, top, nav, fontScale, translation, volume, tall = screenW >= SplitShare.THIRDS_MIN_W).stripOff(strip)
        val isWide = !side && splitPlayerWindow(w, h) && !uprightSingle(w, h)
        // (old Ui.cover(): the short cover screen is a property of the whole screen, not of the pane)
        if (!isWide) return bleed(w, h, top, nav, gesture, side, density, fontScale, shortCover(screenW, screenH), !face, volume).stripOff(strip)
        return if (twoColumnPlayer(w, h) && w > h) twoCol(w, h, top, nav, fontScale, coverShare, strip, volume)
            else v4(w, h, top, nav, fontScale, translation, volume).stripOff(strip)
    }

    /**
     * §1, the strip off (user 12-20 "끄면 …"): the card and the preview come down by the strip's height and the gap over it,
     * the card's foot on the strip's; the cover stays, the room under it grows. The strip's box goes as far down, hidden.
     */
    private fun Rest.stripOff(on: Boolean): Rest {
        if (on) return this
        // (3.6.2: a spread card keeps its lift over the window's foot)
        val d = strip.b - card.b - (if (faceOff) BARE_LIFT else 0f)
        return copy(card = card.offset(0f, d), preview = preview.offset(0f, d), strip = strip.offset(0f, d), stripOn = false)
    }

    internal fun floorPx(v: Float, d: Float) = floor(v * d) / d

    /** bleedSlots + coverFit + layoutBleed's card. */
    private fun bleed(W: Float, H: Float, s: Float, nav: Float, gesture: Float, side: Boolean, d: Float, fs: Float, c: Boolean,
                      spread0: Boolean = false, volume: Boolean = false): Rest {
        val vr = if (volume) VOL_ROW else 0f
        val stripH = if (c) STRIP_H_COVER else STRIP_H
        val stripTop = H - max(nav, min(gesture, STRIP_GESTURE_MAX)) - (STRIP_GAP + stripH)
        // (3.6.2: not where the cover is fitted to end at the card's top (the 와이드 폴드's inner screen upright): it would
        // shrink by the whole spread, the card and the strip with it)
        val ct0 = stripTop - STRIP_DOCK_GAP - bleedFoot(side) - vr - (if (c) 62f else if (side) 47f else BLEED_TIMES_UP) - 28f - 72f - bleedPad(side)
        val spread = spread0 && !(!c && !side && W >= WIDE_MIN_W && ct0 - s < W)
        // (b67, user "스와이프 제스처-재생중바-플래토 사이 간격은 줄여": the card's foot STRIP_DOCK_GAP over the strip on
        // every window, as two columns have it; it was 20dp upright, 12 on the split's side. Everything above the card
        // comes down with it)
        val ctrlY0 = stripTop - STRIP_DOCK_GAP - bleedFoot(side) - vr
        // (3.6.2: the face off, the transport higher, the rows spread, BARE_LIFT)
        val ctrlY = ctrlY0 - (if (spread) BARE_LIFT else 0f)
        // (b32, user "접은화면 플래토 두깨말인데 시간줄이랑 버튼줄이랑 간격 너무 넓지 않나?" → "ㅇㅇ": the phone-shaped card's
        // times stand BLEED_TIMES_UP above the transport's middle, 52dp; 0.20.0 has 66 there, 38dp of air over the buttons
        // against 23 under them. The buttons and the card's foot stay; title, bar and times come down 14dp)
        val timesUp = if (c) 62f else if (side) 47f else BLEED_TIMES_UP
        val timesY = ctrlY - timesUp - (if (spread) BARE_CTRL_GAP else 0f)
        val seekY = timesY - 28f
        // (b67, user "… 여타 여백좀 줄이면": less room over the title and under the buttons, one rule for every
        // phone-shaped card. The bar 72dp under the title's top, as 0.20.0: user 12-12 "재생바와 아티스트 사이 간격 복구"
        // took back b67's 20dp lift that ran the wave behind the artist's line)
        val titleY = seekY - 72f - (if (spread) BARE_TITLE_GAP else 0f)
        val padTop = bleedPad(side)
        val dotsY0 = titleY - 22f
        val limit = dotsY0 - (if (c) 40f else 64f)
        // coverFit
        val room = limit - s
        val ct = titleY - padTop
        val fit = !c && !side && W >= WIDE_MIN_W && ct0 - s < W
        val cover: Box = when {
            c && s > 0f && room - W < MIN_REFLECTION -> Box(0f, 0f, W, W)
            side -> {
                val roomS = titleY - (padTop + 8f) - s
                if (roomS < W) {
                    val hs = max(96f, roomS)
                    Box((W - hs) / 2f, s, (W + hs) / 2f, s + hs)
                } else {
                    val band = floorPx(min(roomS - W, autoTopBand(max(0f, room - W), CIDER_TOP_SHARE, 0f, TOP_SHARE_MIN_FREE)), d)
                    Box(0f, s + band, W, s + band + W)
                }
            }
            // (b42, user "와이드 폴드 내부(4:3 에뮬레이팅)인데 커버 왜 꽉 차지..?" → the 폴드 울트라's way: a wide upright
            // window too short for the whole cover over the card has the cover end at the card's top, whole and centred,
            // the side mirrors beside it; the card and the strip are the cover's width. 0.20.0 has the cover edge to
            // edge there, its foot under the card.)
            fit -> { val hs = max(96f, ct - s); Box((W - hs) / 2f, s, (W + hs) / 2f, s + hs) }
            else -> {
                val band = floorPx(autoTopBand(max(0f, room - W), CIDER_TOP_SHARE, 0f, TOP_SHARE_MIN_FREE), d)
                var hh = max(96f, min(W, room - band))
                if (room - band - hh < MIN_REFLECTION) hh = W
                if (hh < W * 0.88f) hh = W * 0.88f
                // (a height under the width: the slot is a crop of the cover, drawn centre-cropped)
                Box(0f, s + band, W, s + band + hh)
            }
        }
        val cb = min(ctrlY + bleedFoot(side) + vr, stripTop - STRIP_DOCK_GAP)
        // (old bleedColW: beside a cover narrower than a wide pane the card's column is the cover's width and 12dp each side)
        val colW = if (cover.w < W - 0.5f && W >= 560f) min(W, cover.w + 24f) else W
        val colX = (W - colW) / 2f
        val card = if (fit) Box(cover.l, ct, cover.r, ct + max(40f, cb - ct))
            else Box(colX + PLATEAU_FLOAT, ct, colX + colW - PLATEAU_FLOAT, ct + max(40f, cb - ct))
        val strip = if (fit) Box(cover.l, stripTop, cover.r, stripTop + stripH) else Box(PLATEAU_FLOAT, stripTop, W - PLATEAU_FLOAT, stripTop + stripH)
        val lineBottom = titleY - (padTop + 8f)
        val preview = if (fit) Box(card.l + 16f, lineBottom - lineRoom(fs), card.r - 16f, lineBottom) else Box(24f, lineBottom - lineRoom(fs), W - 24f, lineBottom)
        val more = Box(W - 12f - MORE, s + 8f, W - 12f, s + 8f + MORE)
        return Rest(if (side) Form.BLEED_SIDE else Form.BLEED, cover, card, strip, preview, more, 0f, c, faceOff = spread, volume = volume)
    }

    /**
     * The widest the cover of a tablet's pane beside the pages can be in a window [h] tall ([v4]: it ends at the card's top), the
     * status bar [top] over it and the navigation bar [nav] under it. With the volume bar's row counted in whether it is on or
     * not: a pane as wide as this ([SplitShare.lines]) is filled by the cover either way, and does not go wider or narrower as the
     * bar is turned on.
     */
    fun wideCover(h: Float, top: Float, nav: Float): Float = v4(V4_CARD_MAX, h, top, nav, 1f, translation = false, volume = true, tall = true).cover.w

    /** The [Form.V4] card's height: 13 over the title, 72 to the bar, 68 to the buttons and 40 under them, the volume bar's row. */
    fun v4CardH(volume: Boolean): Float = 13f + 72f + 68f + 40f + if (volume) VOL_ROW else 0f

    /** The cover over a card in its column keeps at least this share of the column's width, or the card is the small one. */
    const val COLUMN_COVER_MIN = 2f / 3f

    /**
     * Whether a tablet's cover column holds the whole card under its cover: the cover still [COLUMN_COVER_MIN] of the column
     * [col] wide in the [room] between the status bar and the card's foot, and the card, [cardW] wide where the column is at
     * its narrowest, never under [STAGE_CARD_MIN_W], its five buttons apart. One answer for one pane and for two, so the card
     * stays the same one as the second comes and goes.
     */
    fun columnCardFits(col: Float, cardW: Float, room: Float, volume: Boolean): Boolean =
        cardW >= STAGE_CARD_MIN_W && room - v4CardH(volume) - STAGE_CARD_GAP >= col * COLUMN_COVER_MIN

    /** wideSlots, not two columns (v4): the cover ≤ 560dp centred from the top, the card and the strip under it. */
    private fun v4(W: Float, H: Float, s: Float, nav: Float, fs: Float, translation: Boolean, volume: Boolean = false, tall: Boolean = false): Rest {
        val vr = if (volume) VOL_ROW else 0f
        val stripH = if (tabletDock(W, H) && !tall) WIDE_STRIP_H_TABLET else WIDE_STRIP_H_TALL
        val bottomY = H - nav - STRIP_NAV_GAP
        val rowCy = bottomY - stripH / 2f
        // (b67: the card's foot STRIP_DOCK_GAP over the strip, was 14)
        val ctrl = rowCy - (stripH / 2f + STRIP_DOCK_GAP + 40f + vr)
        val vol = ctrl - 12f
        val seek = ctrl - 68f
        val title = seek - 72f
        val padT = 13f
        val size0 = max(120f, min(W, bottomY - s))
        val cov0 = min(size0, V4_CARD_MAX)
        val rw = cov0 - 2f * PLATEAU_FLOAT
        val cx = W / 2f
        val card = Box(cx - rw / 2f, title - padT, cx + rw / 2f, vol + 52f + vr)
        // (b32, user "전체화면에서 플래토가 앨범 좀 가리지 않나?" → "A": the cover ends at the card's top, never under it, the
        // side mirrors fill what it gives up; the card, the strip and the lines keep the old cover's width. 0.20.0 has
        // the card over the cover's foot by status + nav + 853 − H, 17dp on the 폴드 울트라)
        val cov = min(cov0, max(120f, card.t - s))
        val cover = Box((W - cov) / 2f, s, (W + cov) / 2f, s + cov)
        val strip = Box(cx - rw / 2f, rowCy - stripH / 2f, cx + rw / 2f, rowCy + stripH / 2f)
        val lineBottom = title - (padT + 10f)
        val seekW = rw - 48f
        val preview = Box(cx - seekW / 2f, lineBottom - (if (translation) lineRoom(fs) else 22f * 1.3f * 2f * fs), cx + seekW / 2f, lineBottom)
        val m = MORE_WIDE * V4_SCALE
        val more = Box(W - 12f - m, s + 8f, W - 12f, s + 8f + m)
        return Rest(Form.V4, cover, card, strip, preview, more, 0f, false, volume = volume)
    }

    /** b67: the phone-shaped card's room over its title (0.20.0: 20, beside the pages 11). */
    fun bleedPad(side: Boolean) = if (side) 8f else 14f
    /** b67: the phone-shaped card's foot under the transport's middle (0.20.0: 40, beside the pages 32). */
    fun bleedFoot(side: Boolean) = if (side) 28f else 34f

    /** The phone-shaped card: its times row's top above the transport's middle (0.20.0: 66; the user's word 12-06). */
    const val BLEED_TIMES_UP = 52f

    /**
     * 3.6.2 (user 12-20 "플래토 껐을땐 플레이어 UI가 조금 더 위아래로 퍼져도 될거같은데... 아래 블러랑 걸려서 별로네",
     * 폴드 울트라 cover screen, a tall Canvas clip whose soft foot ran through the buttons): with the card's face off the
     * phone-shaped card's transport stands [BARE_LIFT] higher over the strip (or the window's foot), [BARE_CTRL_GAP] more
     * between the times and the transport and [BARE_TITLE_GAP] more between the title and the bar; the title, the
     * preview over it and the card's top go up by all three, and the cover is fitted over them as ever (never under the
     * rows: on a tall window its top band is a little smaller).
     */
    const val BARE_LIFT = 18f

    /**
     * 3.6.4 (user 12-20 "플레이어에 음량바 넣을수 있는 옵션"): with the volume bar on, the card is this much taller at its
     * foot, the bar's line [PlateauRows.VOL_AT] under the transport's middle; everything over the transport goes up by it.
     * Not on a phone on its side ([Form.PHONE_SIDE]) nor the tablet's stage card ([Form.STAGE]): no room there.
     */
    const val VOL_ROW = 36f
    const val BARE_CTRL_GAP = 10f
    const val BARE_TITLE_GAP = 10f

    /** The v4 card's contents at this scale (old v4Scale). */
    const val V4_SCALE = 0.92f

    /** wideSlots, two columns on its side (landStage): landB, or phoneSide for a phone-sized window. */
    private fun twoCol(W: Float, H: Float, s: Float, nav: Float, fs: Float, coverShare: Float, stripOn: Boolean = true,
                       volume0: Boolean = false): Rest {
        val phoneSide = H < LAND_FOLD_MAX_H
        val volume = volume0 && !phoneSide
        var stripH = if (tabletDock(W, H)) WIDE_STRIP_H_TABLET else WIDE_STRIP_H_TALL
        val bottomY = H - nav - STRIP_NAV_GAP
        var row2Y = bottomY - stripH / 2f
        val lineH = 22f * 1.3f * 3f * fs
        var cardH = 18f + TITLE_TO_SEEK + 4f + 82f + 44f + (if (volume) VOL_ROW else 0f)
        var cut = 0f
        if (row2Y - 40f - cardH < s + 24f + lineH + 10f) {
            cut = SHORT_CARD_CUT
            cardH -= cut
            stripH = SHORT_STRIP_H
            row2Y = bottomY - stripH / 2f
        }
        // (0.0.7 feedback 15: the card PlateauRows.PHONE_SIDE_ROOM taller for the room over its transport)
        if (phoneSide) cardH -= PHONE_SIDE_CARD_CUT - PlateauRows.PHONE_SIDE_ROOM
        val half = W / 2f
        // (2.5.0 round T3–T5, user 12-12 "계속 1:2 연속성으로": the tablet's full window gives the cover a third, [coverShare],
        // the column it keeps with a pane open and beside the pages; elsewhere half)
        val col = if (!phoneSide && coverShare > 0f) W * coverShare else half
        // the cover: as tall as the window lets it be in the left half
        val coverH: Float
        val coverW: Float
        if (phoneSide) {
            coverH = min(H, W * (if (coverShare > 0f) coverShare else 0.5f)); coverW = coverH
        } else {
            coverW = col; coverH = col
        }
        // (the 와이드 폴드 cover screen on its side, user 12-05: a 40 % cover column, the cover centred in it; the block in the
        // other 60 %)
        val seam = if (coverShare > 0f) W * coverShare else coverW + coverW * LAND_BLEED_SHARE
        val room = lineRoom(fs)
        val more = Box(W - 12f - MORE_WIDE, s + 8f, W - 12f, s + 8f + MORE_WIDE)
        if (phoneSide) {
            var l = seam + LAND_COL_MARGIN
            var r = W - LAND_COL_MARGIN
            if (r - l > PHONE_STRIP_MAX) { val cx = (l + r) / 2f; l = cx - PHONE_STRIP_MAX / 2f; r = cx + PHONE_STRIP_MAX / 2f }
            // (§1: the strip off, the card's foot on the strip's line, the strip's box as far under it, hidden)
            val dock = if (stripOn) STRIP_DOCK_GAP + stripH else 0f
            val card = Box(l, bottomY - dock - cardH, r, bottomY - dock)
            val strip = Box(l, card.b + STRIP_DOCK_GAP, r, card.b + STRIP_DOCK_GAP + stripH)
            val pb = card.t - 4f
            val preview = Box(l + 24f, max(pb - room, min(pb - 24f, s + 4f)), r - 24f, pb)
            val cx = if (coverShare > 0f) seam / 2f else coverW / 2f
            val cover = Box(cx - coverW / 2f, (H - coverH) / 2f, cx + coverW / 2f, (H + coverH) / 2f)
            return Rest(Form.PHONE_SIDE, cover, card, strip, preview, more, cut, false, stripOn)
        }
        // landB: the card as wide as the room right of the cover's melt, at the right; preview above, strip under
        // (b30, user "가로에서도 5대5 안지켜짐": the right column is the window's right half exactly, not what is left
        // right of the cover's melt; the mirror stays in the left half, PlayerLayout.stage)
        // (2.0.0 b68 V3, user "침범시발 침범": 8dp from the middle and 8dp from the window's edge, as the card under the cover
        // with the lyrics open; it began right on the middle line, 0 / 16, over the cover's melt and the clip's edge)
        // (2.5.0 round Q1: TWO_COL_M from the middle and from the edge, the same as the card under the cover)
        // (T3–T5, b84: right of the tablet's narrower cover column (4 : 6) the block keeps the width it has right of a half, centred in its column)
        val colW = W - col - 2f * TWO_COL_M
        val rw = min(colW, W - half - 2f * TWO_COL_M)
        val l = col + TWO_COL_M + (colW - rw) / 2f
        // (now-playing bar §4, user's card 12-20 02:20 KST "1안", replacing 12-03's "가로 오른쪽 단 = B": the cover centred
        // in the window, the block's foot (the strip's) on the cover's foot line, the card right over it and the lyric
        // preview right over the card, growing up. Was: the block centred in the window, the cover centred on the block,
        // so neither line of the two matched. On a window too short the block stops under the status bar + 8 as before,
        // and never goes under the strip's own foot line)
        // (§1: the strip off, the card's foot on that line; the strip's box under it, hidden)
        val dock = if (stripOn) STRIP_DOCK_GAP + stripH else 0f
        val blockH = room + 12f + cardH + dock
        val mid = (s + bottomY) / 2f
        val cover = Box(0f, mid - coverH / 2f, coverW, mid + coverH / 2f)
        val foot = min(bottomY, max(cover.b, s + 8f + blockH))
        val card = Box(l, foot - dock - cardH, l + rw, foot - dock)
        val strip = Box(l, card.b + STRIP_DOCK_GAP, l + rw, card.b + STRIP_DOCK_GAP + stripH)
        val preview = Box(l + 24f, card.t - 12f - room, l + rw - 24f, card.t - 12f)
        return Rest(Form.TWO_COL, cover, card, strip, preview, more, cut, false, stripOn, volume = volume)
    }
}
