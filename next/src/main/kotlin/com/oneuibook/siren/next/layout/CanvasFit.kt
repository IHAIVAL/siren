package com.oneuibook.siren.next.layout

/**
 * Where a Canvas clip stands in the player's stage (docs/CANVAS_PLAN.md 3). [stage]: the pane on one column, the left
 * half on two.
 *
 * Always as wide as the stage, from the very top (under the status bar), never cropped at the sides (user 12-07).
 *  - A stage narrower than the clip: the rest below is the ambient glow, its seam behind the plateau (0.0.15 b65 user
 *    "캔버스와 앰비언트 구분선 안보이게 플래토를 좀 내려서 가리자").
 *  - A wider one: the clip loses its foot, never a band at the sides (b65 G6, user "영상 폭 = 플래토 폭 이상, 위아래
 *    자름" and "가로는 위아래만 자르면 되겠네"; cut from the foot, which is behind the plateau anyway: the user's default,
 *    "위 기준").
 */
object CanvasFit {
    fun box(stage: Box, clipW: Int, clipH: Int): Box {
        if (clipW <= 0 || clipH <= 0 || stage.w <= 0f || stage.h <= 0f) return stage
        val ar = clipW.toFloat() / clipH
        return Box.ltwh(stage.l, stage.t, stage.w, stage.w / ar)
    }
}
