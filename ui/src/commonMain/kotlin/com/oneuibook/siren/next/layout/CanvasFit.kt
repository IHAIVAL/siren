package com.oneuibook.siren.next.layout

/**
 * Where a Canvas clip stands in the player's stage (docs/CANVAS_PLAN.md 3). [stage]: the pane on one column, the left
 * half on two.
 *
 * b68 item 16 (user 12-08 01:08–01:09 "캔버스 왜 모든게 전체 전체화면으로 나오지" / "그건 블랙바 들어간거만 하기로
 * 했잖아"), back to the plan's rule of 12-07 11:18 (D2 "좌우를 안자르고", D3 the YouTube full-screen ambient round it):
 *  - F1 a stage narrower than the clip's shape: as wide as the stage, from its very top (under the status bar); the rest
 *    below is the ambient glow, its seam behind the plateau (b65 "플래토를 좀 내려서 가리자").
 *  - F2 a wider one: as tall as the stage, in its middle, never cropped; the sides are the clip's own ambient glow.
 *  - F3 when that leaves only thin sides (the clip at least [FILL_AT] of the stage's width) it fills the width and loses
 *    a little of its foot instead (폴드 울트라 on its side: 3.4 %). Between [FILL_AT] − [RAMP] and [FILL_AT] the width
 *    moves on from one to the other, so a stage that grows or shrinks never makes the clip jump. b84 (user 12-12,
 *    폴드 울트라 main on its side, a tall clip 0.78 of its column with blurred sides: "캔버스 이정도면 좌우 블러넣지말고
 *    위아래를 잘라"): on a stage with no plateau under the clip (the cover's column of two) from [COLUMN_FILL_AT], and the
 *    clip then loses as much of its top as of its foot ([box] centre).
 *  - C4 a clip with black bands baked in ([banded], judged on its picture only, 2.0.0 b68 item 1): the same, but it fills
 *    the width from [BANDED_FILL_AT] (HERO's 0.82 picture on the 폴드 울트라 main screen: 715 of 750dp → 750).
 * The box may reach past the stage's foot; it is placed from the stage's top (b68 C2: never centred up and down), so
 * only the foot is cut.
 *  - 2.0.1 b69 item 5 (user "영상 조금 더 넓혀", 폴드 울트라 main): F2's clip is never narrower than [minW] (the plateau
 *    under it): 490 → 543dp there, its edges on the plateau's; the foot it gains is cut (it is behind the plateau and
 *    the strip), the top stays at the stage's top.
 */
object CanvasFit {
    const val FILL_AT = 0.92f
    /**
     * b84 (user 12-12 "캔버스 이정도면 좌우 블러넣지말고 위아래를 잘라"): [FILL_AT] on a stage with no plateau under the clip
     * (the cover's column of two: 폴드 울트라 main on its side, the tablet's full window), the clip then centred.
     */
    const val COLUMN_FILL_AT = 0.75f
    const val BANDED_FILL_AT = 0.90f
    /** (wide enough that the lyrics opening on the 폴드 split, the stage shrinking 3.4dp a step, moves the clip on, B65LayoutTest) */
    const val RAMP = 0.12f

    fun box(stage: Box, clipW: Int, clipH: Int, banded: Boolean = false, minW: Float = 0f, centre: Boolean = false,
            fillAt: Float = FILL_AT): Box {
        if (clipW <= 0 || clipH <= 0 || stage.w <= 0f || stage.h <= 0f) return stage
        val ar = clipW.toFloat() / clipH
        val wideH = stage.w / ar
        // F1: the width reaches first
        if (wideH <= stage.h) return Box.ltwh(stage.l, stage.t, stage.w, wideH)
        val tallW = stage.h * ar
        val at = if (banded) BANDED_FILL_AT else fillAt
        // (the sides left, both together, against the ones shown: none up to (1 − at) of the stage, all of them from
        // RAMP more, straight between, so the clip's width never moves faster than the stage's own)
        val gap = stage.w - tallW
        val g0 = (1f - at) * stage.w
        val g1 = (1f - at + RAMP) * stage.w
        val shown = if (gap <= g0) 0f else if (gap >= g1) gap else g1 * (gap - g0) / (g1 - g0)
        val w = maxOf(stage.w - shown, minOf(minW, stage.w))
        val h = w / ar
        return Box.ltwh(stage.l + (stage.w - w) / 2f, if (centre && h > stage.h) stage.t - (h - stage.h) / 2f else stage.t, w, h)
    }

    /**
     * b68 item 1 B2' (user "커버는 자르지 않고 메인은 … 이쁘게"): which windows show a banded clip's picture alone — the
     * main screens (the unfolded inner screen whole or split, a tablet, a tall inner screen upright). The cover screen and
     * a phone keep the whole file, bands and all, but for the bar-shaped ones ([toTitleLine], 3.8.2).
     */
    fun cropsBands(kind: WindowKind): Boolean = when (kind) {
        WindowKind.UPRIGHT_SINGLE, WindowKind.WIDE_SINGLE, WindowKind.WIDE_SIDE, WindowKind.FOLD_SPLIT, WindowKind.TABLET_SPLIT, WindowKind.TABLET_WIDE -> true
        else -> false
    }

    /**
     * 2.5.0 round item 1 (user 12-09 "커버 스플릿에서도 자르기보단, 좌우 조금 확대해주는게 낫지 않나"): a banded clip's picture
     * grows past its column's width until its foot meets the line above the title, its sides cut by at most this share of
     * its width each (whichever comes first); one up to a square may lose more ([titleCut]).
     */
    const val SPLIT_ZOOM = 0.12f

    /**
     * The windows whose full end ([ClipPlace.Rest.split] false) gives an ordinary clip the least width [fullWidth]: the
     * 폴드 울트라 main screen (the split's other end, or its window without a split). The other windows keep [sharpFloor].
     */
    fun plateFloor(kind: WindowKind): Boolean = kind == WindowKind.FOLD_SPLIT || kind == WindowKind.WIDE_SINGLE

    /** 3.7.3: the shape (width to height) an ordinary clip takes at least of a [plateFloor] window, [fullWidth]. */
    const val FULL_SHAPE = 3f / 4f

    /**
     * 3.7.3 (docs/CANVAS_ROUND_PLAN.md 6-2, user 12-22 08:28 KST "전체화면 너무 좁다. 다시 3:4까진 확장"): the least width there
     * is three quarters of the [stage]'s height, inside the stage and never under the [plate]au's: 654dp of 750 on the
     * 폴드 울트라 main (3.7.2 had the plateau's 544, "가: 플래토 폭에 맞춤"). From the top; the foot past the screen is the
     * cost: 25 % of a 9:16 clip, 38 % of a 9:19.5 one (a 3:4 one stands at [box]'s own 690, 5 %, as before).
     */
    fun fullWidth(stage: Box, plate: Box): Float = maxOf(plate.w, minOf(stage.w, stage.h * FULL_SHAPE))

    /**
     * 3.8.2 (user 12-22 16:41 KST on HERO, 폴드 울트라 cover screen: "바형에서도 3:4로 하기보다던 구분선에 제목 위까진 븥여야할듯";
     * replaces 12-07's "커버는 자르지 않고" there): the windows where a banded clip's picture alone fills the space from the
     * top of the screen down to the line above the title ([ClipPlace.toTitle]): a bar phone and the 폴드 울트라 cover screen.
     */
    fun toTitleLine(kind: WindowKind): Boolean = kind == WindowKind.PHONE

    /**
     * The window where a banded clip's picture alone fills the cover's column from its top to its foot
     * ([ClipPlace.fillColumn]): the 와이드 폴드 cover screen on its side. (A phone on its side has no Canvas at all.)
     */
    fun fillsColumn(kind: WindowKind): Boolean = kind == WindowKind.SHORT_SIDE

    /**
     * 3.8.2: the most of its width a banded picture may lose each side there. HERO loses 11.4 % on the 폴드 울트라 cover
     * screen (13.7 % with the plateau's face on), a square one 18.4 % (20.2 %): up to a square it always reaches the line.
     * A wider one could not without losing a third a side: it keeps to [SPLIT_ZOOM].
     */
    fun titleCut(ar: Float): Float = if (ar <= 1.05f) TITLE_CUT else SPLIT_ZOOM
    const val TITLE_CUT = 0.21f

    /** [SPLIT_ZOOM] on the windows with a split pane, for their column beside the lyrics ([ClipPlace.Rest.inColumn]), else 0. */
    fun splitZoom(kind: WindowKind): Float =
        if (kind == WindowKind.FOLD_SPLIT || kind.tablet) SPLIT_ZOOM else 0f

    /**
     * 3.7.2 (docs/CANVAS_ROUND_PLAN.md 1, user 12-21 "가상의 선", "선을 여러개 두는 발상", card 12-22 00:02 KST "12% 안에서
     * 가장 먼 선"): the most of an ordinary clip's width a divider line may cut away on each side.
     */
    const val LINE_CUT = 0.12f

    /** After 3.13.0: a clip's foot past a divider line by at most this share of its height counts as on the line ([toLines]). */
    const val LINE_SLACK = 0.02f

    /**
     * After 3.13.0 (user 12-23 09:51 KST "와이드는 9:16보다 긴건 다 짤리는데 어디부터 자르지?", answered as the Spotify app does it): the
     * upright cover screens and phones (and every split pane, [ClipPlace.Rest.split]), where an ordinary clip taller than the
     * window at the window's width fills that width and loses as much of its top as of its foot ([tall]): on the 와이드 폴드
     * cover a 9:16 one 5.5 % each, 9:18 10.5 %, 9:19.5 13.5 %. (It stood at the top and lost all of it at the foot.) The full
     * windows of an inner screen keep a width of their own and are cut alike too, [centred].
     */
    fun centresTall(kind: WindowKind): Boolean = kind == WindowKind.PHONE || kind == WindowKind.SHORT_COVER

    /** A picture at least this share of its column's width fills it ([centred]): 678 of the 와이드 폴드 main's 704dp. */
    const val THIN_SIDES = 0.95f

    /**
     * After 3.13.0 (user's card 12-23 10:54 KST "똑같이 자르기", in place of 12-07's "맨 위부터"): an ordinary clip placed as [p]
     * and taller than its column [col] stands with its middle in the column's, its top and foot cut alike, its width as it
     * was (폴드 울트라 main 654dp: a 9:16 one 12.5 % each, was 25 % of its foot), or the column's where only thin sides are
     * left ([THIN_SIDES]). One that is not taller stays where it is.
     */
    fun centred(p: Placed, col: Box): Placed {
        if (p.pic.h <= col.h + 0.5f) return p
        val k = if (p.pic.w >= THIN_SIDES * col.w) maxOf(1f, col.w / p.pic.w) else 1f
        val h = p.pic.h * k
        val b = Box.ltwh(col.cx - p.pic.w * k / 2f, col.t - (h - col.h) / 2f, p.pic.w * k, h)
        return Placed(b, b)
    }

    /** An ordinary clip [w] × [h] as wide as [col] and taller than it, its middle in the column's; null: not taller. */
    fun tall(col: Box, w: Int, h: Int): Placed? {
        if (w <= 0 || h <= 0 || col.w <= 0f) return null
        val hh = col.w * h / w
        if (hh <= col.h + 0.5f) return null
        val b = Box.ltwh(col.l, col.t - (hh - col.h) / 2f, col.w, hh)
        return Placed(b, b)
    }

    /**
     * 3.7.2 (docs/CANVAS_ROUND_PLAN.md 1): an ordinary clip [w] × [h] in [col] grown from the column's top down to one of the
     * plateau's divider [lines] (the content's y, any order). After 3.13.0 (user 12-23 09:28 KST "9:16 놨을때 넘으면 바로 다음 선까지
     * 확장", in place of 3.7.2's "12% 안에서 가장 먼 선"): the first one at or below the clip's own foot at the column's width,
     * never a further one, if that cuts at most [LINE_CUT] of its width on each side. It only grows, never shrinks. Its
     * picture box is the column's width down to the line, its file wider, centred, the sides cut. A clip a hair longer than
     * a line (by at most [LINE_SLACK] of its height) counts as on it: its width kept, that hair cut off its foot (9:16 on a
     * 411 × 891 phone is 0.6dp past the line over the buttons; the next one down would cost it 5 % a side).
     *
     * 3.7.3 (docs/CANVAS_ROUND_PLAN.md 6-3, user 12-22 08:28 KST "스플릿뷰에서 잘리는데 이상하네"): a clip whose own foot is
     * past the last line but short of the column's foot (a 9:19.5 one in the 폴드 울트라 split pane: 808 of 872dp, half
     * way through the 재생 중 strip) keeps its width and is cut at the last line (765). Null else (a foot at or past the
     * column's own, where no edge shows; or a clip no line reaches within the cap): the rule before.
     *
     * A foot on a line is in the open, so it fades over [OPEN_SOFT] of the column's width (47dp on the cover screen;
     * 3.7.2's 10dp still read as an edge, 6-1).
     */
    fun toLines(col: Box, w: Int, h: Int, lines: List<Float>, cap: Float = LINE_CUT): Placed? {
        if (w <= 0 || h <= 0 || col.w <= 0f || lines.isEmpty()) return null
        val ar = w.toFloat() / h
        val own = col.w / ar
        val y = lines.filter { y ->
            val hh = y - col.t
            hh >= own * (1f - LINE_SLACK) && (1f - col.w / (hh * ar)) / 2f <= cap + 0.0005f
        }.minOrNull() ?: run {
            val last = lines.max()
            if (col.t + own <= last || col.t + own >= col.b - 0.5f) return null
            return Placed(Box(col.l, col.t, col.r, last), Box.ltwh(col.l, col.t, col.w, own), SOFT * col.w, OPEN_SOFT * col.w)
        }
        val hh = y - col.t
        val fw = maxOf(col.w, hh * ar)
        val file = Box.ltwh(col.l + (col.w - fw) / 2f, col.t, fw, fw / ar)
        return Placed(Box(col.l, col.t, col.r, y), file, SOFT * col.w, OPEN_SOFT * col.w)
    }

    /** The soft band's share of the clip's short side where it meets its glow (0.0.16 C3). */
    const val SOFT = 0.06f
    /** b68 B3: the foot's soft band where it is in the open, above the plateau (a banded clip's picture on a main screen). */
    const val OPEN_SOFT = 0.12f
    /** 2.0.3 C3: a banded picture's side soft band at least this wide (dp) where it is narrowed to keep the sharp part the plateau's. */
    const val MIN_SOFT = 12f

    /**
     * A clip's [pic]ture box and its whole [file]'s box (the same unless its bands are cut away, above and below it), with
     * the width of its soft bands (dp): [soft] at the sides, [foot] at its foot (where the glow meets it), [top] at its top
     * where that is in the open (3.8.4).
     */
    data class Placed(val pic: Box, val file: Box,
                      val soft: Float = SOFT * minOf(pic.w, pic.h), val foot: Float = SOFT * minOf(pic.w, pic.h),
                      val top: Float = soft) {
        /**
         * Under the phone's queue / info sheet, [k] up, its raised block at [mini]: the clip's picture goes up as the cover does
         * ([Layout.sheetLift]), its middle into the room over the sheet.
         */
        fun raised(k: Float, mini: Box): Placed {
            val up = -k * Layout.sheetLift(pic, 0f, mini)
            return if (up == 0f) this else copy(pic = pic.offset(0f, up), file = file.offset(0f, up))
        }

        val cropped: Boolean get() = file.t < pic.t - 0.01f || file.b > pic.b + 0.01f || file.l < pic.l - 0.01f || file.r > pic.r + 0.01f
    }

    /** The [plateau] where it stands in [stage]'s column (the clip's floor and, for a banded picture, its foot), else null. */
    fun plateauIn(stage: Box, plateau: Box?): Box? =
        plateau?.takeIf { it.w > 1f && it.l >= stage.l - 1f && it.r <= stage.r + 1f }

    /**
     * 2.0.3 G1 (user "전체화면 캔버스 여전히 플래토보다 좁은데. 더 넓히고"): the width of a clip shaped [ar] whose sharp
     * part, inside its side soft bands, is [sharp] wide: the bands lie outside the plateau's width, never on it.
     */
    fun sharpFloor(sharp: Float, ar: Float): Float = sharp / (1f - 2f * SOFT * minOf(1f, 1f / ar))

    /**
     * Where a clip [w] × [h] with [cutTop] / [cutBottom] band rows stands on [stage]: on a window that [crops] them its
     * picture alone is fitted (C4, [banded]), the file laid round it so the bands fall outside; else the whole file.
     * [plateau]: the plateau's box (taken where it stands in the stage's column, [plateauIn]).
     *  - 2.0.3 G1: an ordinary clip's sharp part (the box less its side soft bands) is at least the plateau's width
     *    (폴드 울트라 main 543 → 618dp, the foot it gains behind the plateau and the strip).
     *  - 2.0.3 C3 (user's card 12-08 14:27 KST "플래토 위에 전부 보임"): a banded picture on a main screen with the plateau
     *    under it stands from the stage's top, the biggest whose foot stays above the plateau's top (a square one on the
     *    폴드 울트라 main: 590 × 590dp); C4 never narrower than the plateau (a tall one's foot goes
     *    behind it); C5 never wider than the stage (a wide one fills the width, above the plateau). Its side soft bands
     *    narrow (to [MIN_SOFT] at least) so the sharp part keeps the plateau's width where it can.
     */
    fun placed(stage: Box, w: Int, h: Int, cutTop: Int, cutBottom: Int, crops: Boolean, plateau: Box? = null,
               /** 2.5.0 V1: where the picture stands in the open space above the plateau, 0 = top … 1 = on the plateau ([shift]). */
               pos: Float = 0f,
               /** b84: [stage] is one column of two (the plateau may come into it with the lyrics). */
               inColumn: Boolean = false,
               /** 3.7.3: an ordinary clip's least width is [fullWidth] ([plateFloor]), not [sharpFloor]. */
               plateWide: Boolean = false): Placed {
        val plate = plateauIn(stage, plateau)
        val ph = h - cutTop - cutBottom
        val cut = cutTop > 0 && cutBottom > 0 && ph > 0 && w > 0 && h > 0
        if (!crops || !cut) {
            val floor = if (plate != null && w > 0 && h > 0) (if (plateWide) fullWidth(stage, plate) else sharpFloor(plate.w, w.toFloat() / h)) else 0f
            // (b84, user 12-12 "이거 왜 축소되는거지?", HERO on the 폴드 울트라 main: with the plateau in the clip's column
            // (lyrics open) a narrow clip stood 404dp wide at the top, without it 436dp centred; now the same either way)
            val column = !cut && (plate == null || inColumn)
            val b = box(stage, w, h, minW = floor, centre = column, fillAt = if (column) COLUMN_FILL_AT else FILL_AT)
            // (b84: filled and centred, it loses its top and foot alike; the position setting has no room to move it)
            if (b.t < stage.t - 0.01f) return Placed(b, b)
            // (2.0.0: these windows show the whole file, bands and all; the picture inside it is what is placed)
            val s = if (w > 0) b.w / w else 0f
            val top = if (cut) cutTop * s else 0f
            val bottom = if (cut) cutBottom * s else 0f
            val dy = shift(stage, plate, b.t + top, b.h - top - bottom, pos)
            if (kotlin.math.abs(dy) < 0.01f) return Placed(b, b)
            val f = b.offset(0f, dy)
            return Placed(f, f)
        }
        val ar = w.toFloat() / ph
        val pic0 = if (plate == null) box(stage, w, ph, banded = true) else {
            val above = (plate.t - stage.t) * ar
            // (3.8.1, user 12-22 "이렇게 나옴" on HERO: held to the plateau's width with its foot behind it already, the
            // picture left 8dp strips at a split pane's sides; thin sides are filled, as F3 / C4)
            val pw = minOf(stage.w, maxOf(above, plate.w)).let { if (it > above && it >= BANDED_FILL_AT * stage.w) stage.w else it }
            Box.ltwh(stage.l + (stage.w - pw) / 2f, stage.t, pw, pw / ar)
        }
        val pic = pic0.offset(0f, shift(stage, plate, pic0.t, pic0.h, pos))
        val s = pic.w / w
        val file = Box(pic.l, pic.t - cutTop * s, pic.r, pic.b + cutBottom * s)
        val short = minOf(pic.w, pic.h)
        val soft = if (plate == null) SOFT * short else ((pic.w - plate.w) / 2f).coerceIn(MIN_SOFT, maxOf(MIN_SOFT, SOFT * short))
        // (b68 B3: a picture's foot in the open, above the plateau or short of the stage's foot, gets the wider soft band)
        val open = if (plate != null) pic.b <= plate.t + 1f else pic.b < stage.b - 1f
        return Placed(pic, file, soft, (if (open) OPEN_SOFT else SOFT) * short)
    }

    /** 2.5.0 V2: the setting's defaults, the cover screen and phones (whole file) and the main screens (picture alone). */
    const val POS_COVER = 0.5f
    const val POS_MAIN = 0f

    /**
     * 2.5.0 V1 (user "커버에서도 조금은 위로 올려야겠다. 위치 배분이 이상해" / "이 위치배분 문제를 앱내 설정값으로"): how far
     * (dp, + down) a picture now at [picT], [picH] high moves so it stands at [pos] of the open space between the stage's
     * top and the plateau's top (the stage's foot without one): 0 at the top, 1 on the plateau. A picture taller than that
     * space stands at its top (a banded one's top band goes above the stage; an ordinary clip filling it is not moved).
     * Vaundy HERO on the 폴드 울트라 cover screen: its picture 186 → 104dp at 50 %, as much dark above it as below.
     */
    fun shift(stage: Box, plate: Box?, picT: Float, picH: Float, pos: Float): Float {
        val openB = plate?.t ?: stage.b
        val free = openB - stage.t - picH
        return stage.t + pos.coerceIn(0f, 1f) * maxOf(0f, free) - picT
    }

    /**
     * 2.5.2 M4: an Apple Music moving cover (square, the album's own cover moving) stands exactly on the [cover]: no soft
     * bands, nothing cut, the cover's mirror round it.
     */
    fun onCover(cover: Box): Placed = Placed(cover, cover, 0f, 0f)

    /** 2.0.3 K1: [a] and [b] mixed straight by [k], every edge and band alike. */
    fun blend(a: Placed, b: Placed, k: Float): Placed =
        Placed(lerp(a.pic, b.pic, k), lerp(a.file, b.file, k), lerp(a.soft, b.soft, k), lerp(a.foot, b.foot, k), lerp(a.top, b.top, k))
}

/**
 * 2.0.3 K1 / K2 (user "전환 애니메이션 꿀렁이는거 없애기"; 폴드 울트라 main, lyrics opening: 546 → 496 → 531 → 377dp):
 * while the player changes its form (the lyrics, the queue / info pane, split ↔ full, the tablet's second pane) the clip's
 * place is never fitted again from the stage of that frame (the plateau floor came and went, the fill ramp grew it on the
 * way); it is its resting places at either end mixed straight by the one progress the plateau and the lyrics move by. The
 * ramp and the floor work at rest and while the split handle is dragged (the progress is at rest then, the share moves).
 * The controls' dip on the lyrics page is left out: the clip stands where the plateau rests.
 */
object ClipPlace {
    private const val EPS = 0.0005f

    private class Field(val get: (com.oneuibook.siren.next.state.Progress) -> Float,
                        val set: (com.oneuibook.siren.next.state.Progress, Float) -> com.oneuibook.siren.next.state.Progress)

    private val FIELDS = listOf(
        Field({ it.lyrics }, { p, v -> p.copy(lyrics = v) }),
        Field({ it.sheet }, { p, v -> p.copy(sheet = v) }),
        Field({ it.expand }, { p, v -> p.copy(expand = v) }),
        Field({ it.pane2 }, { p, v -> p.copy(pane2 = v) }),
    )

    /** The resting progresses round [p], each with its weight (summing to 1): every form value on its way at its two ends. */
    fun rests(p: com.oneuibook.siren.next.state.Progress): List<Pair<com.oneuibook.siren.next.state.Progress, Float>> {
        var out = listOf(p.copy(controls = 1f) to 1f)
        for (f in FIELDS) {
            val v = f.get(p)
            if (v <= EPS || v >= 1f - EPS) continue
            out = out.flatMap { (q, wt) -> listOf(f.set(q, 0f) to wt * (1f - v), f.set(q, 1f) to wt * v) }
        }
        return out
    }

    /** One resting end: the clip's column and the plateau (the content's coordinates) and its weight. */
    class Rest(val col: Box, val plateau: Box, val weight: Float,
               /**
                * The split pane beside the pages (not the full window it expands to). After 3.13.0 (user 12-23 09:57 KST
                * "스플릿뷰를 왜 자꾸 어려워하는지 모르겠네. 세로는 커버랑 같잖아?", and the inner screen on its side by the card of
                * 10:54): the cover screen's player, so a clip stands by the cover screen's rules ([CanvasFit.toTitleLine],
                * [CanvasFit.centresTall]), none of its own.
                */
               val split: Boolean = false,
               /** One column of two ([CanvasFit.placed]'s inColumn). */
               val inColumn: Boolean = false,
               /** The cover's box there (the content's coordinates): a still photo's top ([stillCol]). */
               val cover: Box? = null,
               /**
                * 3.7.2 (docs/CANVAS_ROUND_PLAN.md 1): the plateau's divider lines there (the content's y, top first): above
                * the lyrics' preview, and half way between the preview and the title, the artist and the bar, the quality row
                * and the buttons, the buttons and the 재생 중 strip ([linesOf]). Empty where the plateau is not in the
                * clip's column.
                */
               val lines: List<Float> = emptyList(),
               /** The one of [lines] between the lyrics' preview and the title ([titleLine]); null: the plateau's top is the line. */
               val title: Float? = null,
               /**
                * A tablet's pane beside the pages in its wide form (12-25): it stands as the 폴드 울트라's whole window does, so a clip
                * does too ([CanvasFit.plateFloor]). By [split]'s rule a 9:16 one filled 931dp and showed half of its height.
                */
               val wide: Boolean = false) {
        internal fun of(share: Float) = Rest(col, plateau, weight * share, split, inColumn, cover, lines, title, wide)
    }

    /** The resting ends round [p]: [now] where it is at rest, else each laid out by [layout]. */
    fun restsOf(p: com.oneuibook.siren.next.state.Progress, now: PlayerLayout,
                /** 3.8.1: the window has a split ([WindowKind.split]); without one it is always the full window ([Rest.split]). */
                splits: Boolean = true,
                /** 3.8.3: the plateau's face is on ([underButtons]). */
                face: Boolean = false,
                layout: (com.oneuibook.siren.next.state.Progress) -> PlayerLayout): List<Rest> = rests(p).map { (q, wt) ->
        val r0 = if (q == p) now else layout(q)
        // (docs/CIDER_MOTION_PLAN.md 4: the phone's queue / info sheet comes up over the clip, which stays where it is)
        val r = if (r0.sheetTravel > 1f && q.sheet > 0f) layout(q.copy(sheet = 0f)) else r0
        val o = r.content
        val col = (r.clipStage ?: r.stage)?.offset(-o.l, -o.t) ?: Box(0f, 0f, o.w, o.h)
        val pl = r.plateau.offset(-o.l, -o.t)
        val here = CanvasFit.plateauIn(col, pl) != null
        val beside = splits && q.expand < 0.5f
        // (12-27: but where the cover fills that pane from side to side it is a phone's, as the one column's: the tablet's own place)
        val filled = col.w >= o.w - 1f && r.cover.w >= col.w - 1f
        val wide = beside && r.form.kind == Classic.Form.V4 && !filled
        Rest(col, pl, wt, split = beside && !wide, wide = wide, inColumn = col.w < o.w - 1f, cover = r.cover.offset(-o.l, -o.t),
            lines = if (here) linesOf(r, pl, face, col.w) else emptyList(), title = if (here) titleLine(r, pl, face, col.w) else null)
    }

    /** The same for a pane that is itself between two places it rests in ([ends], SplitShare.ends). */
    fun restsOf(p: com.oneuibook.siren.next.state.Progress, now: PlayerLayout, splits: Boolean, face: Boolean, ends: List<SplitShare.End>,
                layout: (com.oneuibook.siren.next.state.Progress, SplitShare.End) -> PlayerLayout): List<Rest> =
        ends.flatMap { e -> restsOf(p, if (ends.size == 1) now else layout(p, e), splits, face) { q -> layout(q, e) }.map { it.of(e.weight) } }

    /** The same on the way of a panel that widens the pane ([widened]): the player alone where it stood and with the panel at 2/3, as [Layout.compute] goes. */
    fun restsOf(p: com.oneuibook.siren.next.state.Progress, now: PlayerLayout, splits: Boolean, face: Boolean, ends: () -> List<SplitShare.End>, widened: SplitShare.Widened?,
                layout: (com.oneuibook.siren.next.state.Progress, SplitShare.End) -> PlayerLayout): List<Rest> {
        val k = maxOf(p.lyrics, p.sheet)
        if (widened == null || !widened.straight || k <= 0f || k >= 1f) return restsOf(p, now, splits, face, ends(), layout)
        fun at(q: com.oneuibook.siren.next.state.Progress, share: Float, weight: Float) = SplitShare.End(share, null, weight).let { e ->
            restsOf(q, layout(q, e), splits, face) { layout(it, e) }.map { it.of(weight) } }
        return at(p.copy(lyrics = 0f, sheet = 0f), widened.from, 1f - k) + at(p.copy(lyrics = p.lyrics / k, sheet = p.sheet / k), widened.to, k)
    }

    /**
     * 3.8.3 (user 12-22 17:56 KST "분할선 말인데 버튼 아래보단 그 아래요소와의 중앙점이 더 맞지 않나"): the last line, where a clip
     * is seen to end half way between the buttons' foot (the volume bar's where it is on) and the top of what comes next,
     * the 재생 중 strip: its glass with the plateau's [face] on, else its grabber or its cover. A clip's foot fades over
     * [CanvasFit.OPEN_SOFT] of the column's width [colW], all of it above the foot, so what is seen to end is the fade's
     * middle: the foot stands half a fade under the middle, never past the strip's top. (Was the middle of the card's foot
     * and the strip's box, 853 on the 폴드 울트라 cover screen: the fade's middle, 830, right under the buttons at 822.)
     * With the strip off, or not under the card, the same distance under the buttons as if it stood there.
     */
    private fun underButtons(r: PlayerLayout, pl: Box, rows: PlateauRows.Rows, face: Boolean, colW: Float): Float {
        val play = rows[PlateauRows.Part.PLAY]
        val volume = rows[PlateauRows.Part.VOLUME]
        val foot = pl.t + (if (volume.alpha > 0.5f) volume.box.cy + VOLUME_HALF else play.box.cy + play.sp * PLAY_INK_HALF)
        val stripT = (r.strip.t - r.content.t).let { if (it > pl.b) it else pl.b + Classic.STRIP_DOCK_GAP }
        val next = stripT + (if (face) 0f else if (r.stripWide >= 0.5f) (r.strip.h - 40f) / 2f else 7f)
        return minOf((minOf(foot, pl.b) + next) / 2f + CanvasFit.OPEN_SOFT * colW / 2f, next)
    }

    /** The ⏯ glyph's ink from its middle down, a share of its size (its bars span 16 of 24, Glyph.PAUSE). */
    private const val PLAY_INK_HALF = 8f / 24f
    /** The volume bar's from its line down (its speakers, 18dp). */
    private const val VOLUME_HALF = 9f

    /**
     * The letters' ink against their row's middle, shares of the text size, as the device draws them (폴드 울트라 cover,
     * 12-23): the title's top 7.8dp over it at 24sp, the artist's foot (with a tail, "g") 9.5 under it at 16.5sp, the
     * quality's mark 6.9 under it at 12sp.
     */
    private const val TITLE_INK = 7.8f / 24f
    private const val ARTIST_INK = 9.5f / 16.5f
    private const val QUALITY_INK = 6.9f / 12f
    /** Half the bar's line. */
    private const val BAR_INK = 2f
    /** The most the lyrics' preview stands over the plateau (a further one is not the plateau's own: the lyrics are open). */
    private const val PREVIEW_OVER = 12f

    /**
     * 3.7.2: [Rest.lines] of the layout [r] whose plateau is [pl] (the content's coordinates). After 3.13.0 (user 12-23 09:28 KST
     * "모든 선을 그 요소간에 중간위치로 적용하고"): each is where a clip's foot stands so it is seen to end half way between the two
     * things around the line, as 3.8.3 did for the last one ([underButtons]): half its fade under that middle. The one above
     * the lyrics has nothing over it and stays: a clip there has faded out where their room begins.
     */
    fun linesOf(r: PlayerLayout, pl: Box, face: Boolean = false, colW: Float = pl.w): List<Float> {
        val o = r.content
        val rows = PlateauRows.of(pl.w, 0f, r.form)
        val artist = rows[PlateauRows.Part.ARTIST]
        val quality = rows[PlateauRows.Part.QUALITY]
        val play = rows[PlateauRows.Part.PLAY]
        fun between(foot: Float, top: Float) = pl.t + (foot + top) / 2f + CanvasFit.OPEN_SOFT * colW / 2f
        return listOfNotNull(
            r.preview.takeIf { it.h > 1f }?.let { it.t - o.t },
            titleLine(r, pl, face, colW),
            between(artist.box.cy + artist.sp * ARTIST_INK, rows[PlateauRows.Part.BAR].box.cy - BAR_INK),
            between(quality.box.cy + quality.sp * QUALITY_INK, play.box.cy - play.sp * PLAY_INK_HALF),
            underButtons(r, pl, rows, face, colW).coerceAtMost(o.h)).sorted()
    }

    /** The line between the lyrics' preview and the title; with the plateau's [face] on, its top edge comes first. */
    private fun titleLine(r: PlayerLayout, pl: Box, face: Boolean, colW: Float): Float {
        val title = PlateauRows.of(pl.w, 0f, r.form)[PlateauRows.Part.TITLE]
        val words = maxOf(if (r.preview.h > 1f) r.preview.b - r.content.t else pl.t, pl.t - PREVIEW_OVER).coerceAtMost(pl.t)
        val top = pl.t + if (face) 0f else title.box.cy - title.sp * TITLE_INK
        return (words + top) / 2f + CanvasFit.OPEN_SOFT * colW / 2f
    }

    /**
     * 3.6.1 (user 12-20 "커스텀 커버 3:4이미지인데 맨 위부터 시작하네. 위쪽 미러도 있어야할듯"): the column a user's own
     * tall cover photo (a still with no clip) is placed in: from the cover's top down, so it stands where the cover
     * stands with the glow above it as the cover has its mirror (폴드 울트라 split pane: 39dp down, was the pane's top
     * under the status bar). A clip keeps the stage's top (F1).
     */
    fun stillCol(col: Box, cover: Box?): Box =
        if (cover == null || cover.t <= col.t + 0.01f || cover.t >= col.b - 1f) col else Box(col.l, cover.t, col.r, col.b)

    /** A clip [w] × [h] (its band rows cut where the window [crops] them) placed at each rest and mixed. */
    fun place(rests: List<Rest>, w: Int, h: Int, cutTop: Int, cutBottom: Int, crops: Boolean, pos: Float = 0f,
              /** [CanvasFit.splitZoom] of the window, used in its column beside the lyrics. */
              zoom: Float = 0f,
              /** 3.6.1: a user's own tall cover photo, no clip: placed from the cover's top ([stillCol]). */
              still: Boolean = false,
              /** 3.7.2: [CanvasFit.plateFloor] of the window, used at its full window ends. */
              plateWide: Boolean = false,
              /** 3.8.2: [CanvasFit.toTitleLine] of the window. */
              toTitle: Boolean = false,
              /** [CanvasFit.fillsColumn] of the window. */
              fillColumn: Boolean = false,
              /** After 3.13.0: [CanvasFit.centresTall] of the window. */
              centreTall: Boolean = false): CanvasFit.Placed =
        mix(rests.map { r ->
            val plateWide = plateWide || r.wide
            if (!still && cutTop <= 0 && cutBottom <= 0) return@map clip(r, w, h, centreTall || r.split, plateWide, crops, pos) to r.weight
            if (!still && fillColumn) fillColumn(r, w, h, cutTop, cutBottom, pos)?.let { return@map it to r.weight }
            if (!still && (toTitle || r.split)) toTitle(r, w, h, cutTop, cutBottom, pos, seen = true)?.let { return@map it to r.weight }
            // (3.8.2: one column of two, HERO beside the lyrics on the 폴드 울트라 main, 457 → 575dp: down to the line above the
            // title too, as beside the pages by at most [zoom] a side; one that reaches it uncut stays as it was. 3.9.1, user
            // 12-22 22:29 KST on HERO, 폴드 울트라 split view: "접었을땬 상단 블러 둘어가는데 스플릿에선 없네": both seen to end on the
            // line under a blurred status bar as on the bar screens. After 3.13.0 the split pane is one of those, above)
            if (!still && crops && zoom > 0f && r.inColumn && r.col.w * (h - cutTop - cutBottom) / w < r.plateau.t - r.col.t)
                toTitle(r, w, h, cutTop, cutBottom, pos, zoom, seen = true)?.let { return@map it to r.weight }
            if (!still && crops && !r.split) nearlyFull(r, w, h, cutTop, cutBottom, plateWide)?.let { return@map it to r.weight }
            // (on one column of two the cover stands in the column's middle, not under the status bar: the photo stands
            // with its middle on the cover's, inside the column; elsewhere from the cover's top)
            if (still && r.inColumn && r.cover != null) {
                val p = CanvasFit.placed(r.col, w, h, cutTop, cutBottom, crops, r.plateau, pos, r.inColumn)
                onCoverMiddle(p, r.col, r.cover) to r.weight
            } else CanvasFit.placed(if (still) stillCol(r.col, r.cover) else r.col, w, h, cutTop, cutBottom, crops, r.plateau, pos,
                r.inColumn, plateWide = plateWide && !r.split) to r.weight })

    /**
     * An ordinary clip [w] × [h] at the rest [r]. [asCover], a cover screen, a phone or a split pane: one taller than the
     * column fills its width ([CanvasFit.tall]). Else its foot is on a divider line where one fits ([CanvasFit.toLines],
     * 3.7.2), else it stands as wide as the window gives it, cut alike at top and foot where it is taller
     * ([CanvasFit.centred]).
     */
    private fun clip(r: Rest, w: Int, h: Int, asCover: Boolean, plateWide: Boolean, crops: Boolean, pos: Float = 0f): CanvasFit.Placed =
        (if (asCover) CanvasFit.tall(r.col, w, h) else null)
            ?: CanvasFit.toLines(r.col, w, h, r.lines)
            ?: CanvasFit.centred(CanvasFit.placed(r.col, w, h, 0, 0, crops, r.plateau, pos, r.inColumn, plateWide = plateWide && !r.split), r.col)

    /**
     * 3.8.1 (user 12-22 10:14 KST on Vaundy HERO, 폴드 울트라 main's full window: "hero는 자르고 나면 거의 풀스크린인데 이렇게
     * 나옴"): a banded clip whose picture alone, as wide as the window, reaches past the last divider line has no room above
     * the plateau to be shown whole in, so it is placed as an ordinary clip of its own shape: HERO's 1080 × 1317 fills the
     * 750dp (4.7 % of its foot off the screen; after 3.13.0 2.3 % at top and foot each). It was held to the plateau's
     * width, 544dp (2.0.3 C3's "플래토 위에 전부 보임" and its least width). A shorter picture (a square one) still stands whole above the plateau. Null: not such a clip.
     */
    fun nearlyFull(r: Rest, w: Int, h: Int, cutTop: Int, cutBottom: Int, plateWide: Boolean): CanvasFit.Placed? {
        val ph = h - cutTop - cutBottom
        if (cutTop <= 0 || cutBottom <= 0 || ph <= 0 || w <= 0 || r.lines.isEmpty()) return null
        if (r.col.t + r.col.w * ph / w <= r.lines.max()) return null
        return ownShape(r, w, h, cutTop, cutBottom, asCover = false, plateWide = plateWide)
    }

    /**
     * 3.8.2 ([CanvasFit.toTitleLine]): a banded clip's picture from the top of its column down to the plateau's top, the
     * line above the title, as wide as that takes, its sides cut by at most [cap] each. Short of the line
     * then (a wide one), it stands at [pos] of the space above it. One that already reaches further at the column's own
     * width (a short phone) is an ordinary clip of its own shape. Null: no bands, or no plateau in the column.
     *
     * 3.8.4 (user 12-22 19:56 KST on HERO, 폴드 울트라 cover: "영상크기는 딱 좋고 상단바에 블러 넣어서 제목 바로 위까지 맞추자는거였으"):
     * [seen], the bar screens (3.9.1: and the split pane, and the column beside the lyrics): the same size, moved down by half its foot's fade, so what is seen to end (the fade's middle,
     * as [underButtons]) is on the line and the fade is out at the title; the room that opens at the top is the glow, and
     * the picture comes out of it over as wide a band as its foot's (폴드 울트라 cover: 23dp of glow, 47dp of fade, the status
     * bar's 36 to 44dp behind them). After 3.13.0 that line is [Rest.title], half way between the lyrics and the title (the
     * cover screen: 8dp lower, the size as it was).
     */
    fun toTitle(r: Rest, w: Int, h: Int, cutTop: Int, cutBottom: Int, pos: Float,
                cap: Float = CanvasFit.titleCut(w.toFloat() / maxOf(1, h - cutTop - cutBottom)), seen: Boolean = false): CanvasFit.Placed? {
        val ph = h - cutTop - cutBottom
        if (cutTop <= 0 || cutBottom <= 0 || ph <= 0 || w <= 0 || r.lines.isEmpty() || r.col.w <= 0f) return null
        val open = r.plateau.t - r.col.t
        val ar = w.toFloat() / ph
        if (r.col.w / ar > open + TITLE_SLACK) return ownShape(r, w, h, cutTop, cutBottom, asCover = !r.inColumn, plateWide = false)
        val fw = maxOf(r.col.w, minOf(open * ar, r.col.w / (1f - 2f * cap)))
        val hh = fw / ar
        val fade = CanvasFit.OPEN_SOFT * r.col.w
        val soft = CanvasFit.SOFT * r.col.w
        val free = open - hh
        val down = seen && free < 0.5f
        val t = r.col.t + if (down) free + (r.title ?: (r.plateau.t + fade / 2f)) - r.plateau.t else if (free < 0.5f) 0f else pos.coerceIn(0f, 1f) * free
        val l = r.col.l + (r.col.w - fw) / 2f
        val s = fw / w
        return CanvasFit.Placed(Box(r.col.l, t, r.col.r, t + hh), Box(l, t - cutTop * s, l + fw, t + hh + cutBottom * s),
            soft, fade, if (down) fade else soft)
    }

    /**
     * [CanvasFit.fillsColumn] (user 12-22 22:30 KST "폴드8 커버 가로 어떻게 뜨지 지금?": HERO stood there with its black bands,
     * its picture 210 × 267dp of a 300 × 475dp column): a banded clip's picture fills its column from the top to the foot,
     * its sides cut by at most [CanvasFit.titleCut] each (HERO 11.4 %, a square one 18.4 %). Short of the foot then (a wide
     * one), it stands at [pos] of the column, its top and foot soft; a tall one fills the width, its middle in the column's.
     * The lyrics' small plateau at the column's foot is not looked at: the clip stands still while they open. Null: no bands.
     */
    fun fillColumn(r: Rest, w: Int, h: Int, cutTop: Int, cutBottom: Int, pos: Float): CanvasFit.Placed? {
        val ph = h - cutTop - cutBottom
        if (cutTop <= 0 || cutBottom <= 0 || ph <= 0 || w <= 0 || r.col.w <= 0f || r.col.h <= 0f) return null
        val ar = w.toFloat() / ph
        val fw = maxOf(r.col.w, minOf(r.col.h * ar, r.col.w / (1f - 2f * CanvasFit.titleCut(ar))))
        val hh = fw / ar
        val free = r.col.h - hh
        val t = r.col.t + free * (if (free > 0f) pos.coerceIn(0f, 1f) else 0.5f)
        val l = r.col.l + (r.col.w - fw) / 2f
        val s = fw / w
        val fade = CanvasFit.OPEN_SOFT * r.col.w
        return CanvasFit.Placed(Box(r.col.l, t, r.col.r, t + hh), Box(l, t - cutTop * s, l + fw, t + hh + cutBottom * s),
            CanvasFit.SOFT * r.col.w, fade, fade)
    }

    /** (a foot this little past the line above the title is on it: HERO on a 360 × 780 phone, 1dp) */
    private const val TITLE_SLACK = 8f

    /** A banded clip's picture placed as an ordinary clip of its own shape, the file laid round it. */
    private fun ownShape(r: Rest, w: Int, h: Int, cutTop: Int, cutBottom: Int, asCover: Boolean, plateWide: Boolean): CanvasFit.Placed {
        val ph = h - cutTop - cutBottom
        val p = clip(r, w, ph, asCover, plateWide, crops = true)
        // (the file round its picture, the bands outside the picture's box)
        val s = p.file.w / w
        return CanvasFit.Placed(p.pic, Box(p.file.l, p.file.t - cutTop * s, p.file.r, p.file.b + cutBottom * s), p.soft, p.foot, p.top)
    }

    /** [p] moved up or down so its picture's middle is [cover]'s, kept inside [col] where it fits (else from its top). */
    fun onCoverMiddle(p: CanvasFit.Placed, col: Box, cover: Box): CanvasFit.Placed {
        val lo = col.t - p.pic.t
        val hi = maxOf(lo, col.b - p.pic.b)
        val dy = (cover.cy - p.pic.cy).coerceIn(lo, hi)
        if (kotlin.math.abs(dy) < 0.01f) return p
        return CanvasFit.Placed(p.pic.offset(0f, dy), p.file.offset(0f, dy), p.soft, p.foot, p.top)
    }

    /** [parts] mixed by their weights. */
    fun mix(parts: List<Pair<CanvasFit.Placed, Float>>): CanvasFit.Placed {
        if (parts.size == 1) return parts[0].first
        fun sum(f: (CanvasFit.Placed) -> Float) = parts.fold(0f) { a, (pl, wt) -> a + f(pl) * wt }
        return CanvasFit.Placed(
            Box(sum { it.pic.l }, sum { it.pic.t }, sum { it.pic.r }, sum { it.pic.b }),
            Box(sum { it.file.l }, sum { it.file.t }, sum { it.file.r }, sum { it.file.b }),
            sum { it.soft }, sum { it.foot }, sum { it.top })
    }
}
