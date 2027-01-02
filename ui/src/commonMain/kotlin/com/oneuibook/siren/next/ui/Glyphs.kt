package com.oneuibook.siren.next.ui

import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import com.oneuibook.siren.next.look.androidCanvas

/**
 * The player's icons, hand-drawn on a 24×24 grid (the old app's own glyphs, same shapes; no icon library, no Material).
 * Drawn straight into the canvas so a glyph can be any size and colour on any frame of a movement.
 */
enum class Glyph {
    PLAY, PAUSE, NEXT, PREV, SHUFFLE, REPEAT, REPEAT_ONE, PLUS, HEART, HEART_FILL, MORE_V, CHECK,
    HEADPHONES, EARBUDS, DAC, SPEAKER, CAR, DEVICE_PHONE, DEVICE_FOLDABLE, DEVICE_TABLET, DEVICE_PC, BLUETOOTH, LIST, LYRICS,
    /** Old Icons INFINITY (autoplay), DRAG (a queue row's grip), PLAYLIST_GO (go to the place it plays from). */
    INFINITY, DRAG, PLAYLIST_GO,
    /** The Galaxy Buds by model (old Icons BUDS = Buds3, BUDS4, BUDS2 = Buds2 / Pro / FE / +, BUDS_LIVE, BUDS_ON = open-ear). */
    BUDS3, BUDS4, BUDS2, BUDS_LIVE, BUDS_ON,
    /** 3.6.4: the volume bar's ends (old Icons VOLUME_LOW / VOLUME): a speaker, one wave or two. */
    VOLUME_LOW, VOLUME,
    /** The quality line's mark while another device plays and this one is its remote: a remote control sending. */
    REMOTE,
    /** The panel beside the pages (the PC's right one): a window with its right part marked, filled while the panel is there. */
    PANEL, PANEL_ON,
}

@Composable
fun GlyphIcon(g: Glyph, color: Color, modifier: Modifier) = GlyphIcon(g, { color }, modifier)

/** The same in a colour asked as it is drawn. */
@Composable
fun GlyphIcon(g: Glyph, color: () -> Color, modifier: Modifier) {
    Canvas(modifier) { drawGlyph(g, size.width / 2, size.height / 2, minOf(size.width, size.height), color()) }
}

/** ⏯ [k] of the way to the two bars; at rest it is the glyph itself, to the pixel. */
internal fun DrawScope.drawPlayPause(k: Float, cx: Float, cy: Float, size: Float, color: Color) {
    if (k <= 0.001f) return drawGlyph(Glyph.PLAY, cx, cy, size, color)
    if (k >= 0.999f) return drawGlyph(Glyph.PAUSE, cx, cy, size, color)
    if (size <= 0f || color.alpha <= 0f) return
    drawIntoCanvas { Glyphs.playPause(it.androidCanvas, k, cx, cy, size, color.toArgb()) }
}

/** Draws [g] centred at ([cx], [cy]) [size] px wide. */
fun DrawScope.drawGlyph(g: Glyph, cx: Float, cy: Float, size: Float, color: Color) {
    if (size <= 0f || color.alpha <= 0f) return
    drawIntoCanvas { Glyphs.draw(it.androidCanvas, g, cx, cy, size, color.toArgb()) }
}

/** One paint and path for every glyph, so one thread draws at a time: the player's buttons, the widgets on their own thread. */
internal object Glyphs {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val r = RectF()
    private val round2 = CornerPathEffect(2.2f)
    private val round1 = CornerPathEffect(1.2f)

    @Synchronized
    fun draw(c: Canvas, g: Glyph, cx: Float, cy: Float, size: Float, color: Int) {
        c.save()
        c.translate(cx - size / 2f, cy - size / 2f)
        c.scale(size / 24f, size / 24f)
        p.reset()
        p.isAntiAlias = true
        p.color = color
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        path.reset()
        render(c, g)
        c.restore()
    }

    /**
     * ⏯ between the triangle ([k] 0) and the two bars (1) as one shape: the outline goes from the triangle to the
     * bars' box and is cut in two down its middle, the cut opening into the gap between the bars. Each half is its
     * outline drawn in by the corner's radius and stroked round, so no corner jumps on the way (a short edge only rounds
     * off); the corners on the cut are square while the halves touch, so the two make one clean outline.
     */
    @Synchronized
    fun playPause(c: Canvas, k: Float, cx: Float, cy: Float, size: Float, color: Int) {
        c.save()
        c.translate(cx - size / 2f, cy - size / 2f)
        c.scale(size / 24f, size / 24f)
        // (the halves overlap while they touch: drawn solid and laid over as one, so a see-through ink is not doubled)
        val alpha = color ushr 24
        if (alpha < 255) c.saveLayerAlpha(0f, 0f, 24f, 24f, alpha)
        p.reset()
        p.isAntiAlias = true
        p.color = color or (0xFF shl 24)
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.pathEffect = null
        fun mix(a: Float, b: Float) = a + (b - a) * k
        val rho = mix(1.28f, 1.3f)
        val lx = mix(6.5f, 5.6f); val ty = mix(3.8f, 4f); val by = mix(20.2f, 20f)
        val rx = mix(20.4f, 18.4f); val rty = mix(12f, 4f); val rby = mix(12f, 20f)
        val w = rx - lx
        val tm = (rty - ty) / w; val bm = (rby - by) / w
        val tl = kotlin.math.hypot(w, rty - ty); val bl = kotlin.math.hypot(w, rby - by)
        fun top0(x: Float) = ty + tm * (x - lx)
        fun bot0(x: Float) = by + bm * (x - lx)
        // the top and bottom lines moved in by the radius
        fun top(x: Float) = top0(x) + rho * tl / w
        fun bot(x: Float) = bot0(x) - rho * bl / w
        // the cut: the left half's right edge and the right half's left edge (they overlap a little while closed)
        val a = mix(12.5f, 9.9f); val b = mix(11.5f, 14.1f)
        val square = (1f - (b - a) / (2f * rho)).coerceIn(0f, 1f)
        val t = path
        t.reset()
        fun piece(x0: Float, x1: Float) {
            val l = x0 + rho
            var r = x1 - rho
            if (r <= l) return
            t.moveTo(l, top(l))
            if (top(r) >= bot(r)) {
                // (the two lines meet before the right edge: one corner there, the triangle's tip)
                r = if (kotlin.math.abs(tm - bm) < 1e-4f) r else lx + (by - ty - rho * (tl + bl) / w) / (tm - bm)
                if (r > l) t.lineTo(r, top(r))
            } else { t.lineTo(r, top(r)); t.lineTo(r, bot(r)) }
            t.lineTo(l, bot(l))
            t.close()
        }
        piece(lx, a)
        piece(b, rx)
        p.style = Paint.Style.FILL_AND_STROKE
        p.strokeWidth = rho * 2f
        c.drawPath(t, p)
        if (square > 0f) {
            t.reset()
            val xs = a - rho * (1f - square)
            t.moveTo(a - rho, top0(a - rho)); t.lineTo(xs, top0(xs)); t.lineTo(xs, bot0(xs)); t.lineTo(a - rho, bot0(a - rho)); t.close()
            val xe = b + rho * (1f - square)
            t.moveTo(xe, top0(xe)); t.lineTo(b + rho, top0(b + rho)); t.lineTo(b + rho, bot0(b + rho)); t.lineTo(xe, bot0(xe)); t.close()
            p.style = Paint.Style.FILL
            c.drawPath(t, p)
        }
        if (alpha < 255) c.restore()
        c.restore()
    }

    private fun stroke(w: Float) { p.style = Paint.Style.STROKE; p.strokeWidth = w; p.pathEffect = null }
    private fun fill() { p.style = Paint.Style.FILL; p.pathEffect = null }

    private fun render(c: Canvas, g: Glyph) {
        val t = path
        when (g) {
            Glyph.PLAY -> {
                fill(); p.pathEffect = round2
                t.moveTo(6.5f, 3.8f); t.lineTo(20.4f, 12f); t.lineTo(6.5f, 20.2f); t.close()
                c.drawPath(t, p)
            }
            Glyph.PAUSE -> {
                fill()
                r.set(5.6f, 4f, 9.9f, 20f); c.drawRoundRect(r, 1.3f, 1.3f, p)
                r.set(14.1f, 4f, 18.4f, 20f); c.drawRoundRect(r, 1.3f, 1.3f, p)
            }
            Glyph.NEXT, Glyph.PREV -> {
                fill()
                if (g == Glyph.PREV) c.scale(-1f, 1f, 12f, 12f)
                p.pathEffect = round1
                t.moveTo(2.2f, 5.6f); t.lineTo(12f, 12f); t.lineTo(2.2f, 18.4f); t.close()
                t.moveTo(11.8f, 5.6f); t.lineTo(21.6f, 12f); t.lineTo(11.8f, 18.4f); t.close()
                c.drawPath(t, p)
            }
            Glyph.SHUFFLE -> {
                stroke(1.8f)
                t.moveTo(3f, 17f); t.lineTo(6.5f, 17f); t.cubicTo(11f, 17f, 12.5f, 7f, 17f, 7f); t.lineTo(20.5f, 7f)
                t.moveTo(3f, 7f); t.lineTo(6.5f, 7f); t.cubicTo(8.6f, 7f, 9.9f, 9.2f, 10.9f, 11.2f)
                t.moveTo(13.1f, 12.8f); t.cubicTo(14.1f, 14.8f, 15.4f, 17f, 17f, 17f); t.lineTo(20.5f, 17f)
                c.drawPath(t, p)
                t.reset()
                t.moveTo(18f, 4.4f); t.lineTo(20.8f, 7f); t.lineTo(18f, 9.6f)
                t.moveTo(18f, 14.4f); t.lineTo(20.8f, 17f); t.lineTo(18f, 19.6f)
                c.drawPath(t, p)
            }
            Glyph.REPEAT, Glyph.REPEAT_ONE -> {
                stroke(1.8f)
                t.moveTo(4f, 12.5f); t.lineTo(4f, 10f); t.cubicTo(4f, 8.3f, 5.3f, 7f, 7f, 7f); t.lineTo(19.5f, 7f)
                t.moveTo(17f, 4.5f); t.lineTo(19.5f, 7f); t.lineTo(17f, 9.5f)
                t.moveTo(20f, 11.5f); t.lineTo(20f, 14f); t.cubicTo(20f, 15.7f, 18.7f, 17f, 17f, 17f); t.lineTo(4.5f, 17f)
                t.moveTo(7f, 14.5f); t.lineTo(4.5f, 17f); t.lineTo(7f, 19.5f)
                c.drawPath(t, p)
                if (g == Glyph.REPEAT_ONE) {
                    fill()
                    p.textSize = 7.5f; p.textAlign = Paint.Align.CENTER; p.isFakeBoldText = true
                    c.drawText("1", 12f, 14.6f, p)
                }
            }
            Glyph.PLUS -> {
                stroke(2.2f)
                c.drawLine(12f, 4.5f, 12f, 19.5f, p); c.drawLine(4.5f, 12f, 19.5f, 12f, p)
            }
            Glyph.HEART, Glyph.HEART_FILL -> {
                if (g == Glyph.HEART) stroke(1.8f) else fill()
                t.moveTo(12f, 20.4f)
                t.cubicTo(5f, 15.6f, 2.4f, 12.2f, 2.4f, 8.6f)
                t.cubicTo(2.4f, 5.6f, 4.8f, 3.6f, 7.4f, 3.6f)
                t.cubicTo(9.4f, 3.6f, 11f, 4.8f, 12f, 6.6f)
                t.cubicTo(13f, 4.8f, 14.6f, 3.6f, 16.6f, 3.6f)
                t.cubicTo(19.2f, 3.6f, 21.6f, 5.6f, 21.6f, 8.6f)
                t.cubicTo(21.6f, 12.2f, 19f, 15.6f, 12f, 20.4f)
                t.close()
                c.drawPath(t, p)
            }
            Glyph.MORE_V -> {
                fill()
                c.drawCircle(12f, 4.6f, 1.9f, p); c.drawCircle(12f, 12f, 1.9f, p); c.drawCircle(12f, 19.4f, 1.9f, p)
            }
            Glyph.LYRICS -> {
                stroke(1.7f)
                r.set(3f, 3.6f, 21f, 17f); t.addRoundRect(r, 4.5f, 4.5f, Path.Direction.CW)
                c.drawPath(t, p)
                fill()
                t.reset()
                t.moveTo(7.6f, 16.2f); t.lineTo(7.2f, 21f); t.lineTo(12.4f, 16.2f); t.close()
                c.drawPath(t, p)
                c.drawCircle(9.2f, 10.1f, 1.6f, p); c.drawCircle(14.8f, 10.1f, 1.6f, p)
                stroke(1.3f)
                c.drawLine(10.6f, 10.1f, 9.6f, 13f, p); c.drawLine(16.2f, 10.1f, 15.2f, 13f, p)
            }
            Glyph.PANEL, Glyph.PANEL_ON -> {
                stroke(1.8f)
                r.set(3.2f, 4.6f, 20.8f, 19.4f); c.drawRoundRect(r, 3.4f, 3.4f, p)
                if (g == Glyph.PANEL) { p.strokeCap = Paint.Cap.BUTT; c.drawLine(14.6f, 5f, 14.6f, 19f, p) }
                else { fill(); r.set(14.4f, 7.2f, 18.2f, 16.8f); c.drawRoundRect(r, 1.2f, 1.2f, p) }
            }
            Glyph.INFINITY -> {
                stroke(2f)
                t.moveTo(12f, 12f)
                t.cubicTo(9.5f, 8.5f, 4f, 8.2f, 4f, 12f); t.cubicTo(4f, 15.8f, 9.5f, 15.5f, 12f, 12f)
                t.cubicTo(14.5f, 8.5f, 20f, 8.2f, 20f, 12f); t.cubicTo(20f, 15.8f, 14.5f, 15.5f, 12f, 12f)
                c.drawPath(t, p)
            }
            Glyph.DRAG -> {
                stroke(1.8f)
                c.drawLine(5f, 8.5f, 19f, 8.5f, p); c.drawLine(5f, 12f, 19f, 12f, p); c.drawLine(5f, 15.5f, 19f, 15.5f, p)
            }
            Glyph.PLAYLIST_GO -> {
                stroke(1.85f)
                c.drawLine(3.5f, 6.5f, 14.5f, 6.5f, p); c.drawLine(3.5f, 11.5f, 12f, 11.5f, p); c.drawLine(3.5f, 16.5f, 10.5f, 16.5f, p)
                c.drawLine(14f, 14.5f, 20.4f, 14.5f, p)
                t.moveTo(17.4f, 11.4f); t.lineTo(20.6f, 14.5f); t.lineTo(17.4f, 17.6f)
                c.drawPath(t, p)
            }
            Glyph.LIST -> {
                fill()
                c.drawCircle(4.4f, 6f, 1.4f, p); c.drawCircle(4.4f, 12f, 1.4f, p); c.drawCircle(4.4f, 18f, 1.4f, p)
                stroke(1.8f)
                c.drawLine(8.6f, 6f, 20.6f, 6f, p); c.drawLine(8.6f, 12f, 20.6f, 12f, p); c.drawLine(8.6f, 18f, 20.6f, 18f, p)
            }
            Glyph.CHECK -> {
                stroke(2.2f)
                t.moveTo(4.4f, 12.6f); t.lineTo(9.4f, 17.6f); t.lineTo(19.6f, 6.6f)
                c.drawPath(t, p)
            }
            Glyph.HEADPHONES -> {
                stroke(1.8f)
                t.moveTo(4f, 15f); t.lineTo(4f, 12f); t.cubicTo(4f, 7.4f, 7.6f, 3.8f, 12f, 3.8f)
                t.cubicTo(16.4f, 3.8f, 20f, 7.4f, 20f, 12f); t.lineTo(20f, 15f)
                c.drawPath(t, p)
                fill()
                r.set(3f, 13f, 8f, 20.6f); c.drawRoundRect(r, 2f, 2f, p)
                r.set(16f, 13f, 21f, 20.6f); c.drawRoundRect(r, 2f, 2f, p)
            }
            Glyph.EARBUDS -> {
                fill()
                t.fillType = Path.FillType.EVEN_ODD
                t.moveTo(6.6f, 3.6f); t.cubicTo(9.1f, 3.6f, 10.9f, 5.4f, 10.9f, 8.0f); t.lineTo(10.9f, 18.9f); t.cubicTo(10.9f, 19.8f, 10.3f, 20.4f, 9.5f, 20.4f); t.cubicTo(8.7f, 20.4f, 8.1f, 19.8f, 8.1f, 18.9f); t.lineTo(8.1f, 12.1f)
                t.cubicTo(7.6f, 12.3f, 7.1f, 12.4f, 6.6f, 12.4f); t.cubicTo(4.0f, 12.4f, 2.2f, 10.5f, 2.2f, 8.0f); t.cubicTo(2.2f, 5.5f, 4.0f, 3.6f, 6.6f, 3.6f); t.close()
                t.moveTo(17.4f, 3.6f); t.cubicTo(14.9f, 3.6f, 13.1f, 5.4f, 13.1f, 8.0f); t.lineTo(13.1f, 18.9f); t.cubicTo(13.1f, 19.8f, 13.7f, 20.4f, 14.5f, 20.4f); t.cubicTo(15.3f, 20.4f, 15.9f, 19.8f, 15.9f, 18.9f); t.lineTo(15.9f, 12.1f)
                t.cubicTo(16.4f, 12.3f, 16.9f, 12.4f, 17.4f, 12.4f); t.cubicTo(20.0f, 12.4f, 21.8f, 10.5f, 21.8f, 8.0f); t.cubicTo(21.8f, 5.5f, 20.0f, 3.6f, 17.4f, 3.6f); t.close()
                t.addCircle(5.5f, 8.0f, 1.25f, Path.Direction.CW); t.addCircle(18.5f, 8.0f, 1.25f, Path.Direction.CW)
                c.drawPath(t, p)
                t.fillType = Path.FillType.WINDING
            }
            // (old Icons BUDS, BUDS4, BUDS_ON, BUDS2, BUDS_LIVE: the Galaxy Buds by model, same strokes)
            Glyph.BUDS3 -> {
                stroke(1.55f)
                r.set(3.95f, 5.15f, 10.85f, 12.05f); c.drawArc(r, 64f, -320f, false, p)
                t.moveTo(6.5f, 9.7f); t.lineTo(6.5f, 19.25f); t.lineTo(7.65f, 20.2f); t.lineTo(8.8f, 19.25f); t.lineTo(8.8f, 11.75f)
                c.drawPath(t, p)
                t.reset()
                t.moveTo(4.05f, 8.2f); t.cubicTo(1.75f, 8.7f, 1.75f, 11.85f, 3.65f, 12.75f); t.cubicTo(4.65f, 13.2f, 5.65f, 12.65f, 6.15f, 11.9f)
                c.drawPath(t, p)
                c.drawLine(7.85f, 8.05f, 8.75f, 7.25f, p)
                r.set(13.15f, 5.15f, 20.05f, 12.05f); c.drawArc(r, 116f, 320f, false, p)
                t.reset()
                t.moveTo(17.5f, 9.7f); t.lineTo(17.5f, 19.25f); t.lineTo(16.35f, 20.2f); t.lineTo(15.2f, 19.25f); t.lineTo(15.2f, 11.75f)
                c.drawPath(t, p)
                t.reset()
                t.moveTo(19.95f, 8.2f); t.cubicTo(22.25f, 8.7f, 22.25f, 11.85f, 20.35f, 12.75f); t.cubicTo(19.35f, 13.2f, 18.35f, 12.65f, 17.85f, 11.9f)
                c.drawPath(t, p)
                c.drawLine(16.15f, 8.05f, 15.25f, 7.25f, p)
            }
            Glyph.BUDS4 -> {
                stroke(1.6f)
                t.moveTo(9.7f, 12.75f)
                t.cubicTo(7.45f, 11.35f, 7.35f, 7.35f, 9.45f, 5.45f)
                t.cubicTo(11.65f, 3.55f, 16.45f, 3.65f, 18.35f, 6.55f)
                t.cubicTo(19.85f, 8.85f, 18.95f, 12.25f, 16.05f, 13.45f)
                t.cubicTo(15.25f, 13.8f, 14.35f, 13.95f, 13.65f, 13.9f)
                c.drawPath(t, p)
                t.reset()
                t.moveTo(9.45f, 5.45f); t.cubicTo(6.35f, 5.15f, 4.65f, 7.45f, 4.95f, 10.05f); t.cubicTo(5.2f, 12.0f, 7.15f, 13.15f, 9.55f, 12.75f)
                c.drawPath(t, p)
                c.save()
                c.rotate(24.5f, 11.4f, 14.0f)
                r.set(9.4f, 6.25f, 13.4f, 21.15f); c.drawRoundRect(r, 2.0f, 2.0f, p)
                stroke(1.65f)
                c.drawLine(11.4f, 8.55f, 11.4f, 9.55f, p)
                c.restore()
            }
            Glyph.BUDS_ON -> {
                fill()
                t.moveTo(4.7f, 10.35f)
                t.cubicTo(7.9f, 5.9f, 13.4f, 2.95f, 17.4f, 3.95f); t.cubicTo(20.3f, 4.7f, 21.1f, 8.1f, 20.5f, 11.55f)
                t.lineTo(17.55f, 10.65f)
                t.cubicTo(17.9f, 7.85f, 16.85f, 6.7f, 14.8f, 6.6f); t.cubicTo(11.6f, 6.45f, 8.4f, 8.35f, 6.85f, 10.65f)
                t.close(); c.drawPath(t, p)
                t.reset()
                t.moveTo(7.25f, 20.35f)
                t.cubicTo(10.05f, 20.25f, 11.55f, 18.25f, 11.45f, 15.6f); t.cubicTo(11.35f, 13.0f, 9.65f, 11.35f, 7.25f, 11.55f)
                t.cubicTo(4.75f, 11.75f, 3.35f, 13.45f, 3.85f, 16.05f); t.cubicTo(4.15f, 17.85f, 4.8f, 19.35f, 5.95f, 19.95f)
                t.lineTo(5.65f, 17.85f); t.cubicTo(5.55f, 17.1f, 6.55f, 17.0f, 6.75f, 17.75f); t.lineTo(7.25f, 20.35f)
                t.close(); c.drawPath(t, p)
                t.reset()
                t.moveTo(16.75f, 11.6f)
                t.cubicTo(14.1f, 11.7f, 12.35f, 13.8f, 12.55f, 16.5f); t.cubicTo(12.75f, 19.0f, 14.45f, 20.7f, 16.85f, 20.8f)
                t.cubicTo(16.75f, 18.0f, 17.65f, 14.3f, 18.95f, 12.1f); t.cubicTo(18.25f, 11.7f, 17.55f, 11.55f, 16.75f, 11.6f)
                t.close(); c.drawPath(t, p)
                t.reset()
                t.moveTo(19.9f, 12.8f)
                t.cubicTo(18.9f, 14.8f, 18.2f, 17.8f, 18.2f, 20.4f); t.cubicTo(18.2f, 20.9f, 18.75f, 21.0f, 19.05f, 20.5f)
                t.cubicTo(20.4f, 18.6f, 21.0f, 15.6f, 20.5f, 13.0f); t.cubicTo(20.4f, 12.5f, 20.1f, 12.45f, 19.9f, 12.8f)
                t.close(); c.drawPath(t, p)
            }
            Glyph.BUDS2 -> {
                stroke(1.55f)
                c.save(); c.rotate(-14f, 7.6f, 12.1f)
                r.set(4.15f, 7.25f, 10.65f, 16.75f); c.drawRoundRect(r, 3.25f, 3.85f, p)
                c.drawLine(7.65f, 10.15f, 7.65f, 11.35f, p)
                c.restore()
                t.moveTo(4.35f, 11.05f); t.cubicTo(1.75f, 11.55f, 1.75f, 15.15f, 4.15f, 15.85f); t.cubicTo(4.95f, 16.08f, 5.75f, 15.75f, 6.2f, 15.25f)
                c.drawPath(t, p)
                c.save(); c.rotate(14f, 16.4f, 12.1f)
                r.set(13.35f, 7.25f, 19.85f, 16.75f); c.drawRoundRect(r, 3.25f, 3.85f, p)
                c.drawLine(16.35f, 10.15f, 16.35f, 11.35f, p)
                c.restore()
                t.reset()
                t.moveTo(19.65f, 11.05f); t.cubicTo(22.25f, 11.55f, 22.25f, 15.15f, 19.85f, 15.85f); t.cubicTo(19.05f, 16.08f, 18.25f, 15.75f, 17.8f, 15.25f)
                c.drawPath(t, p)
            }
            Glyph.BUDS_LIVE -> {
                stroke(1.55f)
                t.moveTo(7.15f, 5.2f)
                t.cubicTo(4.15f, 5.2f, 2.75f, 8.15f, 3.05f, 11.9f); t.cubicTo(3.35f, 15.8f, 5.25f, 18.85f, 7.95f, 18.75f)
                t.cubicTo(10.05f, 18.65f, 10.85f, 16.55f, 9.75f, 14.55f); t.cubicTo(8.95f, 13.15f, 8.95f, 10.95f, 9.85f, 9.55f)
                t.cubicTo(10.9f, 7.85f, 9.65f, 5.2f, 7.15f, 5.2f)
                t.close(); c.drawPath(t, p)
                t.reset()
                t.moveTo(16.85f, 5.2f)
                t.cubicTo(19.85f, 5.2f, 21.25f, 8.15f, 20.95f, 11.9f); t.cubicTo(20.65f, 15.8f, 18.75f, 18.85f, 16.05f, 18.75f)
                t.cubicTo(13.95f, 18.65f, 13.15f, 16.55f, 14.25f, 14.55f); t.cubicTo(15.05f, 13.15f, 15.05f, 10.95f, 14.15f, 9.55f)
                t.cubicTo(13.1f, 7.85f, 14.35f, 5.2f, 16.85f, 5.2f)
                t.close(); c.drawPath(t, p)
                fill()
                c.drawCircle(6.55f, 8.35f, 0.9f, p); c.drawCircle(17.45f, 8.35f, 0.9f, p)
            }
            Glyph.DAC -> {
                // (its plug, the cable round, and the DAC with its jack)
                stroke(1.6f)
                r.set(4.5f, 2.6f, 8.5f, 6.2f); c.drawRoundRect(r, 0.9f, 0.9f, p)
                r.set(3.3f, 6.2f, 9.7f, 12.6f); c.drawRoundRect(r, 1.8f, 1.8f, p)
                t.moveTo(6.5f, 12.6f); t.lineTo(6.5f, 16.0f); t.cubicTo(6.5f, 19.2f, 8.5f, 21.2f, 11.7f, 21.2f); t.cubicTo(14.9f, 21.2f, 16.9f, 19.2f, 16.9f, 16.4f)
                c.drawPath(t, p)
                r.set(13.1f, 5.0f, 20.7f, 16.2f); c.drawRoundRect(r, 2.4f, 2.4f, p)
                c.drawCircle(16.9f, 9.0f, 1.45f, p)
            }
            Glyph.CAR -> {
                stroke(1.7f)
                t.moveTo(5.0f, 10.6f); t.lineTo(6.6f, 6.2f); t.cubicTo(7.0f, 5.0f, 7.9f, 4.3f, 9.2f, 4.3f); t.lineTo(14.8f, 4.3f); t.cubicTo(16.1f, 4.3f, 17.0f, 5.0f, 17.4f, 6.2f); t.lineTo(19.0f, 10.6f)
                c.drawPath(t, p)
                r.set(3.0f, 10.6f, 21.0f, 17.6f); c.drawRoundRect(r, 2.4f, 2.4f, p)
                fill()
                r.set(4.3f, 17.0f, 7.7f, 20.9f); c.drawRoundRect(r, 1.1f, 1.1f, p)
                r.set(16.3f, 17.0f, 19.7f, 20.9f); c.drawRoundRect(r, 1.1f, 1.1f, p)
                c.drawCircle(7.0f, 14.1f, 1.25f, p); c.drawCircle(17.0f, 14.1f, 1.25f, p)
            }
            Glyph.VOLUME, Glyph.VOLUME_LOW -> {
                fill(); p.pathEffect = round1
                t.moveTo(3f, 9f); t.lineTo(7f, 9f); t.lineTo(12f, 4.5f); t.lineTo(12f, 19.5f); t.lineTo(7f, 15f); t.lineTo(3f, 15f); t.close()
                c.drawPath(t, p)
                stroke(1.9f)
                r.set(10.5f, 8.5f, 17.5f, 15.5f); c.drawArc(r, -50f, 100f, false, p)
                if (g == Glyph.VOLUME) { r.set(10f, 5f, 21.5f, 19f); c.drawArc(r, -52f, 104f, false, p) }
            }
            Glyph.REMOTE -> {
                stroke(1.9f)
                r.set(7.6f, 9.6f, 16.4f, 22.4f); c.drawRoundRect(r, 2.6f, 2.6f, p)
                r.set(8.2f, 4.6f, 15.8f, 12.2f); c.drawArc(r, -140f, 100f, false, p)
                r.set(4.6f, 1f, 19.4f, 15.8f); c.drawArc(r, -138f, 96f, false, p)
                fill()
                c.drawCircle(12f, 14f, 1.7f, p)
            }
            Glyph.SPEAKER -> {
                stroke(1.8f)
                r.set(5.5f, 2.5f, 18.5f, 21.5f); c.drawRoundRect(r, 2.8f, 2.8f, p)
                c.drawCircle(12f, 14.6f, 3.4f, p)
                fill()
                c.drawCircle(12f, 6.8f, 1.3f, p)
            }
            Glyph.DEVICE_PHONE -> {
                stroke(1.75f)
                r.set(6.8f, 2.6f, 17.2f, 21.4f); c.drawRoundRect(r, 2.5f, 2.5f, p)
                fill()
                r.set(10.3f, 4.4f, 13.7f, 5.4f); c.drawRoundRect(r, 0.5f, 0.5f, p)
                stroke(1.4f)
                c.drawLine(9.8f, 19.2f, 14.2f, 19.2f, p)
            }
            Glyph.DEVICE_FOLDABLE -> {
                stroke(1.75f)
                r.set(3.2f, 4.2f, 20.8f, 19.8f); c.drawRoundRect(r, 2.3f, 2.3f, p)
                stroke(1.25f)
                c.drawLine(12f, 4.4f, 12f, 19.6f, p)
                fill()
                r.set(11.1f, 3.3f, 12.9f, 5f); c.drawRoundRect(r, 0.6f, 0.6f, p)
                r.set(11.1f, 19f, 12.9f, 20.7f); c.drawRoundRect(r, 0.6f, 0.6f, p)
                c.drawCircle(17.8f, 6.2f, 0.7f, p)
            }
            Glyph.DEVICE_TABLET -> {
                stroke(1.75f)
                r.set(2.8f, 4.8f, 21.2f, 19.2f); c.drawRoundRect(r, 2.2f, 2.2f, p)
                fill()
                c.drawCircle(12f, 6.5f, 0.65f, p)
                stroke(1.3f)
                c.drawLine(9.5f, 17.3f, 14.5f, 17.3f, p)
            }
            Glyph.DEVICE_PC -> {
                stroke(1.75f)
                r.set(2.8f, 3.6f, 21.2f, 16f); c.drawRoundRect(r, 2.1f, 2.1f, p)
                c.drawLine(12f, 16f, 12f, 19.6f, p)
                c.drawLine(7.6f, 20f, 16.4f, 20f, p)
            }
            Glyph.BLUETOOTH -> {
                // the rune: a vertical stroke with two closed loops to the right, crossed to the left
                stroke(1.8f)
                t.moveTo(6.6f, 7.6f); t.lineTo(16.6f, 16.2f); t.lineTo(12f, 20.2f); t.lineTo(12f, 3.8f)
                t.lineTo(16.6f, 7.8f); t.lineTo(6.6f, 16.4f)
                c.drawPath(t, p)
            }
        }
    }
}
