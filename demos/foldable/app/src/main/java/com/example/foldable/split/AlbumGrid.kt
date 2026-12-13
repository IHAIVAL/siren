package com.example.foldable.split

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.foldable.player.Track
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Album grid that goes straight from the wide home's columns to the narrow home's columns, with no in-between counts
 * (user, 2026-12-01: "no 3-column step, just move two at a time").
 *
 * The wide count is kept a multiple of the narrow count (4 and 2 on an unfolded Fold, 4 and 2 on a tablet), so each wide
 * row breaks into whole narrow rows. While the home's width moves between the two, every tile glides from its wide cell
 * to its narrow cell; neighbours that share a narrow row (1-2, 3-4, ...) travel together as one block.
 */
object AlbumGridLayout {
    data class Spec(val pad: Float, val gap: Float, val rowGap: Float, val minTile: Float, val label: Float)

    fun columns(width: Float, s: Spec): Int = max(1, ((width - 2 * s.pad + s.gap) / (s.minTile + s.gap)).toInt())

    /** Column counts for the wide (closed) and narrow (split) home; the wide one rounded down to a multiple of the narrow one. */
    fun counts(wide: Float, narrow: Float, s: Spec): Pair<Int, Int> {
        val b = columns(narrow, s)
        val a = columns(wide, s)
        return (if (a > b) a / b * b else b) to b
    }

    fun cells(n: Int, width: Float, cols: Int, s: Spec): List<Rect> {
        val tile = (width - 2 * s.pad - (cols - 1) * s.gap) / cols
        val h = tile + s.label
        return List(n) { i ->
            val x = s.pad + (i % cols) * (tile + s.gap)
            val y = s.pad + (i / cols) * (h + s.rowGap)
            Rect(x, y, x + tile, y + h)
        }
    }

    /**
     * Tile rectangles when the home is [width] wide. At [wide] (or wider) this is the wide grid, at [narrow] (or
     * narrower) the narrow grid, and in between each tile is part way along its own path.
     */
    fun place(n: Int, width: Float, wide: Float, narrow: Float, s: Spec): List<Rect> {
        val (ca, cb) = counts(wide, narrow, s)
        if (wide - narrow < 1f || ca == cb) return cells(n, width, columns(width, s).coerceAtLeast(1), s)
        val t = ((wide - width) / (wide - narrow)).coerceIn(0f, 1f)
        val a = cells(n, wide, ca, s)
        val b = cells(n, narrow, cb, s)
        return List(n) { i ->
            Rect(
                a[i].left + (b[i].left - a[i].left) * t, a[i].top + (b[i].top - a[i].top) * t,
                a[i].right + (b[i].right - a[i].right) * t, a[i].bottom + (b[i].bottom - a[i].bottom) * t,
            )
        }
    }
}

@Composable
fun AlbumGrid(count: Int, tracks: List<Track>, wide: Float, narrow: Float, onAlbum: (Int) -> Unit, modifier: Modifier = Modifier) {
    Layout(
        content = {
            for (i in 0 until count) {
                val t = tracks[i % tracks.size]
                Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable { onAlbum(i % tracks.size) }) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.linearGradient(listOf(Color(t.colorA), Color(t.colorB)), Offset.Zero, Offset(300f + i * 7f, 300f))),
                    )
                    Text(
                        "${t.album} ${i + 1}", color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Text(t.artist, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1)
                }
            }
        },
        modifier = modifier,
    ) { measurables, c ->
        val spec = AlbumGridLayout.Spec(16.dp.toPx(), 12.dp.toPx(), 16.dp.toPx(), 150.dp.toPx(), 46.dp.toPx())
        val cells = AlbumGridLayout.place(measurables.size, c.maxWidth.toFloat(), wide, narrow, spec)
        val placeables = measurables.mapIndexed { i, m ->
            m.measure(Constraints.fixed(cells[i].width.roundToInt().coerceAtLeast(0), cells[i].height.roundToInt().coerceAtLeast(0)))
        }
        val h = (cells.maxOfOrNull { it.bottom } ?: 0f) + spec.pad
        layout(c.maxWidth, h.roundToInt()) {
            placeables.forEachIndexed { i, p -> p.place(cells[i].left.roundToInt(), cells[i].top.roundToInt()) }
        }
    }
}
