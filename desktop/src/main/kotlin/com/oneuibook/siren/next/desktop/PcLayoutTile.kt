package com.oneuibook.siren.next.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable

/** One layout to choose in the settings: a window of [WINDOW] dp laid out by [PcLayout]'s own numbers, small. */
@Composable
internal fun LayoutTile(kind: Int, name: String, on: Boolean, onClick: () -> Unit) {
    val look = LocalLook.current
    val outer = RoundedCornerShape(18.dp)
    val inner = RoundedCornerShape(10.dp)
    Column(Modifier.pressable(Press.BUTTON, onClick, name).lit(outer).then(if (on) Modifier.border(2.2.dp, look.accent, outer) else Modifier).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(TILE_W.dp, (TILE_W * WINDOW.height / WINDOW.width).dp).clip(inner).border(0.8.dp, look.text.copy(alpha = 0.14f), inner)) {
            window(kind, look.bg, look.text, look.accent)
        }
        BasicText(name, Modifier.padding(top = 8.dp).width(TILE_W.dp), style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
            color = if (on) look.accent else look.text, textAlign = TextAlign.Center), maxLines = 2)
    }
}

private fun DrawScope.window(kind: Int, ground: Color, ink: Color, accent: Color) {
    val k = size.width / WINDOW.width
    fun box(l: Float, t: Float, w: Float, h: Float, r: Float, c: Color) = drawRoundRect(c, Offset(l * k, t * k), Size(w * k, h * k), CornerRadius(r * k))
    fun dot(x: Float, y: Float, r: Float, c: Color) = drawCircle(c, r * k, Offset(x * k, y * k))
    val glass = ink.copy(alpha = 0.12f)
    val thing = ink.copy(alpha = 0.26f)
    val g = PcLayout.GAP
    drawRect(ground)
    // the player: the last third with its cover, name, line and buttons, or a row along the foot with the panel over it
    val row = kind == 3
    val pages = if (row) WINDOW.width - PcLayout.panel(WINDOW.width) else WINDOW.width * 2f / 3f
    val side = WINDOW.width - pages
    val foot = if (row) WINDOW.height - PlayRow.ROOM else WINDOW.height - g
    if (row) {
        box(pages + 4f, g, side - g - 4f, foot - g, 26f, accent.copy(alpha = 0.30f))
        for (i in 0..5) box(pages + 34f, 90f + i * 80f, (side - 90f) * (if (i % 2 == 0) 1f else 0.7f), 26f, 13f, if (i == 2) accent else thing)
        val b = PlayRow.box(WINDOW.width, WINDOW.height)
        box(b.l, b.t, b.w, b.h, 26f, glass)
        box(b.l + 12f, b.t + 12f, 56f, 56f, 12f, accent.copy(alpha = 0.75f))
        box(b.l + 82f, b.t + 31f, 150f, 18f, 9f, thing)
        for (i in 0..2) dot(b.cx + (i - 1) * 70f, b.t + 28f, if (i == 1) 18f else 13f, thing)
        box(b.cx - 200f, b.t + 58f, 400f, 8f, 4f, thing)
        for (i in 0..2) dot(b.r - 40f - i * 50f, b.cy, 14f, thing)
    } else {
        drawRect(accent.copy(alpha = 0.30f), Offset(pages * k, 0f), Size(side * k, size.height))
        box(pages + side * 0.13f, 60f, side * 0.74f, side * 0.74f, 26f, accent.copy(alpha = 0.75f))
        box(pages + 30f, 470f, side * 0.5f, 34f, 17f, thing)
        box(pages + 30f, 550f, side - 60f, 12f, 6f, thing)
        for (i in 0..2) dot(pages + side * (0.25f + i * 0.25f), 640f, if (i == 1) 34f else 24f, thing)
    }
    val left = if (kind >= 2) PcLayout.LIBRARY else 0f
    val top = if (kind >= 2) PcLayout.HEAD else 0f
    // what is on the page
    val wide = pages - left - 60f
    for (r in 0..1) for (c in 0..1) box(left + 30f + c * (wide / 2f + 10f), top + 70f + r * 90f, wide / 2f - 10f, 74f, 18f, thing)
    for (c in 0..2) box(left + 30f + c * (wide / 3f + 8f), top + 290f, wide / 3f - 16f, wide / 3f - 16f, 22f, thing)
    if (kind >= 2) {
        box(g, g, left - g - 4f, foot - g, 26f, glass)
        for (i in 0..(if (row) 6 else 7)) {
            box(g + 14f, 110f + i * 70f, 50f, 50f, 12f, if (i == 0) accent else thing)
            box(g + 78f, 126f + i * 70f, 130f, 18f, 9f, thing)
        }
        box(left + 4f, g, pages - left - g - 4f, PcLayout.ROW, 26f, glass)
        val y = g + PcLayout.ROW / 2f
        for (i in 0..1) dot(left + 40f + i * 54f, y, 20f, if (i == 0) accent else thing)
        box(left + 124f, y - 20f, pages - left - 210f, 40f, 20f, thing)
        dot(pages - 44f, y, 22f, thing)
    } else {
        box(pages / 2f - 210f, WINDOW.height - 84f, 420f, 64f, 32f, ink.copy(alpha = 0.2f))
        for (i in 0..3) dot(pages / 2f - 150f + i * 100f, WINDOW.height - 52f, 18f, if (i == 0) accent else thing)
    }
}

private val WINDOW = Size(1280f, 720f)
private const val TILE_W = 168f
