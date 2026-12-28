package com.oneuibook.siren.next.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * The black band between two panes from [l] to [r] px, over both, from [t] down to [f]: at its head and foot it opens into their
 * round corners of [c] px, the right one's [corners] strong ([left]: the left pane's, where it is another). The one between the pages and the
 * player, and the one between the tablet's column and the pages.
 */
internal fun DrawScope.paneBand(path: Path, l: Float, r: Float, t: Float, f: Float, c: Float, corners: Float = 1f, left: Float = c) {
    drawRect(Color.Black, Offset(l, t), Size(maxOf(0f, r - l), f - t))
    // the four corners, each the square between a pane's corner and its arc
    for (side in 0..1) {
      val q = if (side == 0) left else c
      val k = if (side == 0) 1f else corners
      if (q < 0.5f || k <= 0.004f) continue
      path.rewind()
      for (end in 0..1) {
        val x = if (side == 0) l else r
        val y = if (end == 0) t else f
        val sx = if (side == 0) -1f else 1f
        val sy = if (end == 0) 1f else -1f
        val cx = x + sx * q
        val cy = y + sy * q
        path.moveTo(x, y)
        path.lineTo(x, cy)
        path.arcTo(Rect(cx - q, cy - q, cx + q, cy + q), if (side == 0) 0f else 180f, 90f * sx * sy, false)
        path.close()
      }
      drawPath(path, Color.Black, alpha = k)
    }
}
