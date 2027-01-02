package com.oneuibook.siren.next.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path

/** The bit of a square pane's corner at ([x], [y]) that is left outside once it is round by [r] px; the pane goes on from there to [sx], [sy] (1 or -1). */
private fun Path.outside(x: Float, y: Float, sx: Float, sy: Float, r: Float) {
    if (r < 0.5f) return
    val cx = x + sx * r; val cy = y + sy * r
    moveTo(x, y)
    lineTo(x, cy)
    arcTo(Rect(cx - r, cy - r, cx + r, cy + r), if (sx > 0f) 180f else 0f, 90f * sx * sy, false)
    close()
}

/** The gap between the pages, which end at [l] px, and the player at [p], as high as that, and the corners the pages have there, round by [r] px. */
internal fun Path.gap(l: Float, p: Rect, r: Float) {
    if (p.left > l) addRect(Rect(l, p.top, p.left, p.bottom))
    outside(l, p.top, -1f, 1f, r)
    outside(l, p.bottom, -1f, -1f, r)
}

/** What is outside the round corners of the player at [p]: by [l] px at the gap, by [r] px at the window's edge. */
internal fun Path.round(p: Rect, l: Float, r: Float) {
    outside(p.left, p.top, 1f, 1f, l)
    outside(p.left, p.bottom, 1f, -1f, l)
    outside(p.right, p.top, -1f, 1f, r)
    outside(p.right, p.bottom, -1f, -1f, r)
}

/** The rest of a window of [size] px round the player at [p] and the gap before it, from [l] px on. */
internal fun Path.over(l: Float, p: Rect, size: Size) {
    if (p.top > 0f) addRect(Rect(l, 0f, size.width, p.top))
    if (p.right < size.width) addRect(Rect(p.right, p.top, size.width, p.bottom))
    if (p.bottom < size.height) addRect(Rect(l, p.bottom, size.width, size.height))
}

/** The right side of the pages' card, with its two corners round by [r] px, [d] px within its edge at [l]: from [t] down to [f]. */
internal fun Path.pageEnd(l: Float, t: Float, f: Float, r: Float, d: Float) {
    val x = l - d
    moveTo(x - r, t + d)
    arcTo(Rect(x - 2f * r, t + d, x, t + d + 2f * r), 270f, 90f, false)
    lineTo(x, f - d - r)
    arcTo(Rect(x - 2f * r, f - d - 2f * r, x, f - d), 0f, 90f, false)
}
