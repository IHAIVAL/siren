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
 */
object CanvasFit {
    const val FILL_AT = 0.92f
    const val BANDED_FILL_AT = 0.90f
    /** (wide enough that the lyrics opening on the 폴드 split, the stage shrinking 3.4dp a step, moves the clip on, B65LayoutTest) */
    const val RAMP = 0.12f

    fun box(stage: Box, clipW: Int, clipH: Int, banded: Boolean = false): Box {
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
        val w = stage.w - shown
        return Box.ltwh(stage.l + (stage.w - w) / 2f, stage.t, w, w / ar)
    }
}
