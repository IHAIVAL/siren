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
 *    moves on from one to the other, so a stage that grows or shrinks never makes the clip jump.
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
    const val BANDED_FILL_AT = 0.90f
    /** (wide enough that the lyrics opening on the 폴드 split, the stage shrinking 3.4dp a step, moves the clip on, B65LayoutTest) */
    const val RAMP = 0.12f

    fun box(stage: Box, clipW: Int, clipH: Int, banded: Boolean = false, minW: Float = 0f): Box {
        if (clipW <= 0 || clipH <= 0 || stage.w <= 0f || stage.h <= 0f) return stage
        val ar = clipW.toFloat() / clipH
        val wideH = stage.w / ar
        // F1: the width reaches first
        if (wideH <= stage.h) return Box.ltwh(stage.l, stage.t, stage.w, wideH)
        val tallW = stage.h * ar
        val at = if (banded) BANDED_FILL_AT else FILL_AT
        // (the sides left, both together, against the ones shown: none up to (1 − at) of the stage, all of them from
        // RAMP more, straight between, so the clip's width never moves faster than the stage's own)
        val gap = stage.w - tallW
        val g0 = (1f - at) * stage.w
        val g1 = (1f - at + RAMP) * stage.w
        val shown = if (gap <= g0) 0f else if (gap >= g1) gap else g1 * (gap - g0) / (g1 - g0)
        val w = maxOf(stage.w - shown, minOf(minW, stage.w))
        return Box.ltwh(stage.l + (stage.w - w) / 2f, stage.t, w, w / ar)
    }

    /**
     * b68 item 1 B2' (user "커버는 자르지 않고 메인은 … 이쁘게"): which windows show a banded clip's picture alone — the
     * main screens (the unfolded inner screen whole or split, a tablet, a tall inner screen upright). The cover screen and
     * a phone, upright or on its side, keep the whole file, bands and all.
     */
    fun cropsBands(kind: WindowKind): Boolean = when (kind) {
        WindowKind.UPRIGHT_SINGLE, WindowKind.WIDE_SINGLE, WindowKind.WIDE_SIDE, WindowKind.FOLD_SPLIT, WindowKind.TABLET_SPLIT -> true
        else -> false
    }

    /** A clip's [pic]ture box and its whole [file]'s box (the same unless its bands are cut away, above and below it). */
    data class Placed(val pic: Box, val file: Box) {
        val cropped: Boolean get() = file.t < pic.t - 0.01f || file.b > pic.b + 0.01f
    }

    /** 2.0.1 F1: the width a clip on [stage] keeps at least: the [plateau]'s, where the plateau stands in the stage's column. */
    fun plateauFloor(stage: Box, plateau: Box): Float =
        if (plateau.w > 1f && plateau.l >= stage.l - 1f && plateau.r <= stage.r + 1f) plateau.w else 0f

    /**
     * Where a clip [w] × [h] with [cutTop] / [cutBottom] band rows stands on [stage]: on a window that [crops] them its
     * picture alone is fitted (C4, [banded]), the file laid round it so the bands fall outside; else the whole file.
     */
    fun placed(stage: Box, w: Int, h: Int, cutTop: Int, cutBottom: Int, crops: Boolean, minW: Float = 0f): Placed {
        val ph = h - cutTop - cutBottom
        if (!crops || cutTop <= 0 || cutBottom <= 0 || ph <= 0 || w <= 0) { val b = box(stage, w, h, minW = minW); return Placed(b, b) }
        val pic = box(stage, w, ph, banded = true, minW = minW)
        val s = pic.w / w
        return Placed(pic, Box(pic.l, pic.t - cutTop * s, pic.r, pic.b + cutBottom * s))
    }
}
