package com.oneuibook.siren.next.layout

/**
 * Where a Canvas clip stands in the player's stage (docs/CANVAS_PLAN.md 3; user 12-07: never cropped at the sides, from
 * the very top, the rest filled by the ambient glow). [stage]: the pane on one column, the left half on two.
 *
 *  - F1 a stage narrower than the clip: the clip as wide as the stage, from its top (under the status bar); the rest below.
 *  - F2 a wider one: the clip as tall as the stage, in the middle; the rest at both sides.
 *  - F3 where F2 would leave a side band of [THIN] of the stage's width or less, the clip fills the width instead and
 *    loses that little at its top and foot, evenly (폴드 울트라 on its side, 5:5: 1.7 % each).
 */
object CanvasFit {
    const val THIN = 0.04f

    fun box(stage: Box, clipW: Int, clipH: Int): Box {
        if (clipW <= 0 || clipH <= 0 || stage.w <= 0f || stage.h <= 0f) return stage
        val ar = clipW.toFloat() / clipH
        if (stage.w / stage.h <= ar) return Box.ltwh(stage.l, stage.t, stage.w, stage.w / ar)
        val w = stage.h * ar
        val band = (stage.w - w) / 2f
        if (band <= THIN * stage.w) {
            val h = stage.w / ar
            return Box.ltwh(stage.l, stage.cy - h / 2f, stage.w, h)
        }
        return Box.ltwh(stage.cx - w / 2f, stage.t, w, stage.h)
    }
}
