package com.oneuibook.siren.next.browse

import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import com.oneuibook.siren.next.look.androidCanvas
import kotlin.math.PI

/**
 * The browse pages' icons: Siren's own hand-drawn 24x24 icons (old Icons.java, no third-party assets), drawn the same way.
 * The player's glyphs stay in ui/Glyphs.kt.
 */
enum class BIcon { HOME, EXPLORE, LIBRARY, SETTINGS, SEARCH, QUEUE, PROFILE, PLAY, PLAY_SMALL, PAUSE, MORE, MORE_V, LYRICS, SHUFFLE, LIST, CHEVRON, BACK, CHECK, REPEAT, REPEAT_ONE, DEVICE, NOTE, CLOCK, HEART, HEART_FILL, GLOBE, APPEARANCE, CONTENT, WAVE, DOWNLOAD, STORAGE, INFO, LOGOUT, ALBUM, ARTIST, CLOSE, PLUS, HEADPHONES, KEY, LINK, EXPAND, COLLAPSE, CHEVRON_UP, INFINITY, DRAG, VIDEO, RECAP, SLIDERS, PLAYLIST_GO, SPOTIFY, PRISM, SIDEBAR, COLUMN, UNIFIED, EYE, EYE_OFF, WATCH }

/** [icon] drawn [size] wide in the middle of [modifier]'s box (size 0: the box's short side). */
@Composable
fun Icon(icon: BIcon, color: Color, modifier: Modifier, size: Float = 0f) {
    ComposeCanvas(modifier) {
        val s = if (size > 0f) size * density else minOf(this.size.width, this.size.height)
        drawIntoCanvas { BIcons.draw(it.androidCanvas, icon, this.size.width / 2f, this.size.height / 2f, s, color.toArgb()) }
    }
}

/** The colour of a settings row's icon circle (One UI: each kind keeps its own colour; old Icons.settingsColor). */
fun settingsColor(icon: BIcon, accent: Color): Color = Color(
    when (icon) {
        BIcon.PROFILE, BIcon.SPOTIFY -> 0xFF3E82F7
        BIcon.SETTINGS, BIcon.CHEVRON_UP -> 0xFF6B7A90
        BIcon.APPEARANCE -> 0xFF7CB342
        BIcon.EXPLORE -> 0xFFE5508A
        BIcon.CONTENT, BIcon.LIST, BIcon.QUEUE, BIcon.WATCH -> 0xFF1FAF9F
        BIcon.WAVE, BIcon.PLAY, BIcon.REPEAT, BIcon.INFINITY -> 0xFF8B5CF6
        BIcon.HEADPHONES -> 0xFF6E5CF2
        BIcon.SLIDERS, BIcon.COLUMN -> 0xFF4F6BED
        BIcon.LYRICS, BIcon.NOTE -> 0xFFF48A1F
        BIcon.GLOBE, BIcon.LINK -> 0xFF2E9BEF
        BIcon.KEY -> 0xFFE0A100
        BIcon.STORAGE, BIcon.DOWNLOAD, BIcon.CHECK -> 0xFF34B565
        BIcon.CLOCK, BIcon.RECAP -> 0xFFF4671F
        BIcon.ALBUM, BIcon.ARTIST, BIcon.HEART -> 0xFFEF4F6B
        BIcon.CLOSE, BIcon.LOGOUT -> 0xFFE5484D
        BIcon.INFO -> 0xFF8E8E93
        else -> accent.toArgb().toLong() and 0xFFFFFFFFL
    }
)

internal object BIcons {
    private val P = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ROUND2 = CornerPathEffect(2.2f)
    private val ROUND1 = CornerPathEffect(1.2f)
    private val T = Path()
    private val T2 = Path()
    private val R = RectF()

    @Synchronized
    fun draw(c: Canvas, id: BIcon, cx: Float, cy: Float, size: Float, color: Int) {
        c.save()
        c.translate(cx - size / 2f, cy - size / 2f)
        c.scale(size / 24f, size / 24f)
        P.reset()
        P.isAntiAlias = true
        P.color = color
        P.strokeCap = Paint.Cap.ROUND
        P.strokeJoin = Paint.Join.ROUND
        render(c, id)
        c.restore()
    }

    private fun stroke(w: Float) { P.style = Paint.Style.STROKE; P.strokeWidth = w; P.pathEffect = null }
    private fun fill() { P.style = Paint.Style.FILL; P.pathEffect = null }

    private fun render(c: Canvas, id: BIcon) {
        val p = T
        p.reset()
        when (id) {
            BIcon.HOME -> {
                fill();
                P.pathEffect = ROUND1;
                p.moveTo(12f, 2.6f); p.lineTo(22.4f, 11.6f); p.lineTo(19.6f, 11.6f); p.lineTo(19.6f, 21f);
                p.lineTo(14.4f, 21f); p.lineTo(14.4f, 15.2f); p.lineTo(9.6f, 15.2f); p.lineTo(9.6f, 21f);
                p.lineTo(4.4f, 21f); p.lineTo(4.4f, 11.6f); p.lineTo(1.6f, 11.6f); p.close();
                c.drawPath(p, P);
            }
            BIcon.EXPLORE -> {
                fill();
                p.fillType = Path.FillType.EVEN_ODD;
                p.addCircle(12f, 12f, 10f, Path.Direction.CW);
                p.moveTo(16.6f, 7.4f); p.lineTo(13.9f, 13.9f); p.lineTo(7.4f, 16.6f); p.lineTo(10.1f, 10.1f); p.close();
                c.drawPath(p, P);
                p.fillType = Path.FillType.WINDING;
            }
            BIcon.LIBRARY -> {
                fill();
                R.set(4.5f, 8f, 19.5f, 21.5f);
                p.addRoundRect(R, 2.6f, 2.6f, Path.Direction.CW);
                T2.reset();
                T2.addCircle(10.4f, 17.2f, 2.1f, Path.Direction.CW);
                R.set(11.3f, 10.6f, 12.9f, 17.2f); T2.addRect(R, Path.Direction.CW);
                R.set(11.3f, 10.6f, 15.6f, 12.4f); T2.addRect(R, Path.Direction.CW);
                val note = Path(T2);
                note.op(Path(), Path.Op.UNION);
                p.op(note, Path.Op.DIFFERENCE);
                c.drawPath(p, P);
                R.set(6.5f, 5f, 17.5f, 6.5f); c.drawRoundRect(R, .75f, .75f, P);
                R.set(8.5f, 2.2f, 15.5f, 3.7f); c.drawRoundRect(R, .75f, .75f, P);
            }
            BIcon.SETTINGS -> {
                stroke(1.8f);
                var teeth = 12
                for (i in 0 until teeth * 2) {
                    var a = PI * 2 * i / (teeth * 2) - PI / 2
                    val r = if (i % 2 == 0) 10.2f else 8.6f
                    var a1 = a - PI / (teeth * 2) * 0.55
                    var a2 = a + PI / (teeth * 2) * 0.55
                    var x1 = 12 + Math.cos(a1).toFloat() * r
                    var y1 = 12 + Math.sin(a1).toFloat() * r
                    var x2 = 12 + Math.cos(a2).toFloat() * r
                    var y2 = 12 + Math.sin(a2).toFloat() * r
                    if (i == 0) p.moveTo(x1, y1); else p.lineTo(x1, y1);
                    p.lineTo(x2, y2);
                }
                p.close();
                c.drawPath(p, P);
                for (i in 0 until 3) {
                    var a = -PI / 2 + i * PI * 2 / 3 + PI / 3
                    c.drawLine(12f, 12f, 12f + Math.cos(a).toFloat() * 8.2f, 12f + Math.sin(a).toFloat() * 8.2f, P);
                }
            }
            BIcon.SEARCH -> {
                stroke(2.5f);
                c.drawCircle(10.4f, 10.4f, 6.6f, P);
                P.strokeWidth = 3f;
                c.drawLine(15.4f, 15.4f, 20.6f, 20.6f, P);
            }
            BIcon.QUEUE -> {
                stroke(2.1f);
                c.drawLine(3f, 6f, 11.5f, 6f, P);
                c.drawLine(3f, 10.6f, 11.5f, 10.6f, P);
                c.drawLine(3f, 15.2f, 8.5f, 15.2f, P);
                P.strokeWidth = 2.3f;
                c.drawLine(16.4f, 3.8f, 16.4f, 17.2f, P);
                c.drawLine(16.4f, 3.8f, 20.6f, 5.4f, P);
                fill();
                c.drawCircle(13.9f, 17.6f, 2.8f, P);
            }
            BIcon.PROFILE -> {
                stroke(2f);
                c.drawCircle(12f, 12f, 9.8f, P);
                fill();
                c.drawCircle(12f, 9.6f, 3.6f, P);
                R.set(5.2f, 14.6f, 18.8f, 25f);
                p.addOval(R, Path.Direction.CW);
                T2.reset();
                T2.addCircle(12f, 12f, 8.6f, Path.Direction.CW);
                p.op(T2, Path.Op.INTERSECT);
                c.drawPath(p, P);
            }
            BIcon.PLAY, BIcon.PLAY_SMALL -> {
                fill();
                P.pathEffect = ROUND2;
                p.moveTo(6.5f, 3.8f); p.lineTo(20.4f, 12f); p.lineTo(6.5f, 20.2f); p.close();
                c.drawPath(p, P);
            }
            BIcon.PAUSE -> {
                fill();
                R.set(5.6f, 4f, 9.9f, 20f); c.drawRoundRect(R, 1.3f, 1.3f, P);
                R.set(14.1f, 4f, 18.4f, 20f); c.drawRoundRect(R, 1.3f, 1.3f, P);
            }
            BIcon.MORE -> {
                fill();
                c.drawCircle(4.6f, 12f, 1.9f, P);
                c.drawCircle(12f, 12f, 1.9f, P);
                c.drawCircle(19.4f, 12f, 1.9f, P);
            }
            BIcon.MORE_V -> {
                fill();
                c.drawCircle(12f, 4.6f, 1.9f, P);
                c.drawCircle(12f, 12f, 1.9f, P);
                c.drawCircle(12f, 19.4f, 1.9f, P);
            }
            BIcon.LYRICS -> {
                stroke(1.7f);
                R.set(3f, 3.6f, 21f, 17f);
                p.addRoundRect(R, 4.5f, 4.5f, Path.Direction.CW);
                c.drawPath(p, P);
                fill();
                p.reset();
                p.moveTo(7.6f, 16.2f); p.lineTo(7.2f, 21f); p.lineTo(12.4f, 16.2f); p.close();
                c.drawPath(p, P);
                c.drawCircle(9.2f, 10.1f, 1.6f, P);
                c.drawCircle(14.8f, 10.1f, 1.6f, P);
                stroke(1.3f);
                c.drawLine(10.6f, 10.1f, 9.6f, 13f, P);
                c.drawLine(16.2f, 10.1f, 15.2f, 13f, P);
            }
            BIcon.SHUFFLE -> {
                stroke(1.8f);
                p.moveTo(3f, 17f); p.lineTo(6.5f, 17f); p.cubicTo(11f, 17f, 12.5f, 7f, 17f, 7f); p.lineTo(20.5f, 7f);
                p.moveTo(3f, 7f); p.lineTo(6.5f, 7f); p.cubicTo(8.6f, 7f, 9.9f, 9.2f, 10.9f, 11.2f);
                p.moveTo(13.1f, 12.8f); p.cubicTo(14.1f, 14.8f, 15.4f, 17f, 17f, 17f); p.lineTo(20.5f, 17f);
                c.drawPath(p, P);
                p.reset();
                p.moveTo(18f, 4.4f); p.lineTo(20.8f, 7f); p.lineTo(18f, 9.6f);
                p.moveTo(18f, 14.4f); p.lineTo(20.8f, 17f); p.lineTo(18f, 19.6f);
                c.drawPath(p, P);
            }
            BIcon.LIST -> {
                fill();
                c.drawCircle(4.4f, 6f, 1.4f, P); c.drawCircle(4.4f, 12f, 1.4f, P); c.drawCircle(4.4f, 18f, 1.4f, P);
                stroke(1.8f);
                c.drawLine(8.6f, 6f, 20.6f, 6f, P); c.drawLine(8.6f, 12f, 20.6f, 12f, P); c.drawLine(8.6f, 18f, 20.6f, 18f, P);
            }
            BIcon.CHEVRON -> {
                stroke(2f);
                p.moveTo(9.2f, 5f); p.lineTo(16f, 12f); p.lineTo(9.2f, 19f);
                c.drawPath(p, P);
            }
            BIcon.BACK -> {
                stroke(2.4f);
                p.moveTo(15.2f, 4.6f); p.lineTo(7.8f, 12f); p.lineTo(15.2f, 19.4f);
                c.drawPath(p, P);
            }
            BIcon.CHECK -> {
                stroke(2.2f);
                p.moveTo(4.4f, 12.6f); p.lineTo(9.4f, 17.6f); p.lineTo(19.6f, 6.6f);
                c.drawPath(p, P);
            }
            BIcon.REPEAT, BIcon.REPEAT_ONE -> {
                stroke(1.8f);
                p.moveTo(4f, 12.5f); p.lineTo(4f, 10f); p.cubicTo(4f, 8.3f, 5.3f, 7f, 7f, 7f); p.lineTo(19.5f, 7f);
                p.moveTo(17f, 4.5f); p.lineTo(19.5f, 7f); p.lineTo(17f, 9.5f);
                p.moveTo(20f, 11.5f); p.lineTo(20f, 14f); p.cubicTo(20f, 15.7f, 18.7f, 17f, 17f, 17f); p.lineTo(4.5f, 17f);
                p.moveTo(7f, 14.5f); p.lineTo(4.5f, 17f); p.lineTo(7f, 19.5f);
                c.drawPath(p, P);
                if (id == BIcon.REPEAT_ONE) {
                    fill();
                    P.textSize = 7.5f;
                    P.textAlign = Paint.Align.CENTER;
                    P.isFakeBoldText = true;
                    c.drawText("1", 12f, 14.6f, P);
                }
            }
            BIcon.DEVICE -> {
                stroke(1.8f);
                R.set(5.5f, 2.5f, 18.5f, 21.5f);
                c.drawRoundRect(R, 2.8f, 2.8f, P);
                c.drawCircle(12f, 14.6f, 3.4f, P);
                fill();
                c.drawCircle(12f, 6.8f, 1.3f, P);
            }
            BIcon.NOTE -> {
                stroke(2.6f);
                c.drawLine(14.6f, 3.6f, 14.6f, 16.4f, P);
                c.drawLine(14.6f, 3.6f, 19.4f, 5.6f, P);
                fill();
                c.drawCircle(11.4f, 16.8f, 3.4f, P);
            }
            BIcon.CLOCK -> {
                stroke(1.8f);
                c.drawCircle(12f, 12f, 9.2f, P);
                p.moveTo(12f, 6.8f); p.lineTo(12f, 12f); p.lineTo(15.6f, 14.2f);
                c.drawPath(p, P);
            }
            BIcon.HEART, BIcon.HEART_FILL -> {
                if (id == BIcon.HEART) stroke(1.8f) else fill()
                p.moveTo(12f, 20.4f);
                p.cubicTo(5f, 15.6f, 2.4f, 12.2f, 2.4f, 8.6f);
                p.cubicTo(2.4f, 5.6f, 4.8f, 3.6f, 7.4f, 3.6f);
                p.cubicTo(9.4f, 3.6f, 11f, 4.8f, 12f, 6.6f);
                p.cubicTo(13f, 4.8f, 14.6f, 3.6f, 16.6f, 3.6f);
                p.cubicTo(19.2f, 3.6f, 21.6f, 5.6f, 21.6f, 8.6f);
                p.cubicTo(21.6f, 12.2f, 19f, 15.6f, 12f, 20.4f);
                p.close();
                c.drawPath(p, P);
            }
            BIcon.GLOBE -> {
                stroke(1.7f);
                c.drawCircle(12f, 12f, 9.2f, P);
                R.set(8f, 2.8f, 16f, 21.2f);
                c.drawOval(R, P);
                c.drawLine(3f, 12f, 21f, 12f, P);
            }
            BIcon.APPEARANCE -> {
                stroke(1.7f);
                p.moveTo(14.5f, 3.4f); p.lineTo(20.6f, 9.5f); p.lineTo(11.5f, 18.6f); p.lineTo(5.4f, 12.5f); p.close();
                c.drawPath(p, P);
                fill();
                p.reset();
                p.moveTo(5.6f, 15.2f); p.lineTo(8.8f, 18.4f); p.cubicTo(7.6f, 20.4f, 5f, 21.2f, 3f, 21f);
                p.cubicTo(3.6f, 19.4f, 3.4f, 16.8f, 5.6f, 15.2f); p.close();
                c.drawPath(p, P);
            }
            BIcon.CONTENT -> {
                stroke(1.8f);
                R.set(3.4f, 4f, 20.6f, 10.4f); c.drawRoundRect(R, 1.8f, 1.8f, P);
                R.set(3.4f, 13.6f, 20.6f, 20f); c.drawRoundRect(R, 1.8f, 1.8f, P);
            }
            BIcon.WAVE -> {
                stroke(1.9f);
                val h = floatArrayOf(3f, 7f, 11f, 6f, 9f, 4f)
                for (i in 0 until h.size) {
                    var x = 3f + i * 3.6f
                    c.drawLine(x, 12f - h[i] / 2f, x, 12f + h[i] / 2f, P);
                }
            }
            BIcon.DOWNLOAD -> {
                stroke(1.8f);
                c.drawCircle(12f, 12f, 9.2f, P);
                c.drawLine(12f, 6.8f, 12f, 16f, P);
                p.moveTo(8.4f, 12.6f); p.lineTo(12f, 16.2f); p.lineTo(15.6f, 12.6f);
                c.drawPath(p, P);
            }
            BIcon.STORAGE -> {
                fill();
                R.set(2.6f, 11f, 21.4f, 20.4f); c.drawRoundRect(R, 2.6f, 2.6f, P);
                P.pathEffect = ROUND1;
                p.moveTo(5.4f, 4f); p.lineTo(18.6f, 4f); p.lineTo(21.2f, 10f); p.lineTo(2.8f, 10f); p.close();
                c.drawPath(p, P);
            }
            BIcon.INFO -> {
                stroke(1.8f);
                c.drawCircle(12f, 12f, 9.2f, P);
                P.strokeWidth = 2.1f;
                c.drawLine(12f, 11f, 12f, 16.6f, P);
                fill();
                c.drawCircle(12f, 7.6f, 1.3f, P);
            }
            BIcon.LOGOUT -> {
                stroke(1.8f);
                p.moveTo(10f, 3.6f); p.lineTo(5.6f, 3.6f); p.cubicTo(4.4f, 3.6f, 3.6f, 4.4f, 3.6f, 5.6f);
                p.lineTo(3.6f, 18.4f); p.cubicTo(3.6f, 19.6f, 4.4f, 20.4f, 5.6f, 20.4f); p.lineTo(10f, 20.4f);
                p.moveTo(9.6f, 12f); p.lineTo(20.4f, 12f);
                p.moveTo(16.4f, 8f); p.lineTo(20.4f, 12f); p.lineTo(16.4f, 16f);
                c.drawPath(p, P);
            }
            BIcon.ALBUM -> {
                stroke(1.8f);
                c.drawCircle(12f, 12f, 9.2f, P);
                c.drawCircle(12f, 12f, 3f, P);
                fill();
                c.drawCircle(12f, 12f, 0.9f, P);
            }
            BIcon.ARTIST -> {
                stroke(1.8f);
                c.drawCircle(12f, 8f, 4.2f, P);
                p.moveTo(4f, 20.6f); p.cubicTo(4.6f, 16.4f, 8f, 14.2f, 12f, 14.2f); p.cubicTo(16f, 14.2f, 19.4f, 16.4f, 20f, 20.6f);
                c.drawPath(p, P);
            }
            BIcon.CLOSE -> {
                stroke(2.2f);
                c.drawLine(6f, 6f, 18f, 18f, P);
                c.drawLine(18f, 6f, 6f, 18f, P);
            }
            BIcon.PLUS -> {
                // two round-capped strokes, like CLOSE without the turn
                stroke(2.2f);
                c.drawLine(12f, 4.5f, 12f, 19.5f, P);
                c.drawLine(4.5f, 12f, 19.5f, 12f, P);
            }
            BIcon.HEADPHONES -> {
                stroke(1.8f);
                p.moveTo(4f, 15f); p.lineTo(4f, 12f); p.cubicTo(4f, 7.4f, 7.6f, 3.8f, 12f, 3.8f);
                p.cubicTo(16.4f, 3.8f, 20f, 7.4f, 20f, 12f); p.lineTo(20f, 15f);
                c.drawPath(p, P);
                fill();
                R.set(3f, 13f, 8f, 20.6f); c.drawRoundRect(R, 2f, 2f, P);
                R.set(16f, 13f, 21f, 20.6f); c.drawRoundRect(R, 2f, 2f, P);
            }
            BIcon.KEY -> {
                stroke(1.8f);
                c.drawCircle(8f, 15.6f, 4.4f, P);
                p.moveTo(11.2f, 12.4f); p.lineTo(20.4f, 3.4f);
                p.moveTo(16.8f, 7f); p.lineTo(19.4f, 9.6f);
                p.moveTo(14.6f, 9.2f); p.lineTo(16.6f, 11.2f);
                c.drawPath(p, P);
            }
            BIcon.EYE, BIcon.EYE_OFF -> {
                stroke(1.8f);
                p.moveTo(2.6f, 12f); p.cubicTo(6.4f, 4.8f, 17.6f, 4.8f, 21.4f, 12f);
                p.cubicTo(17.6f, 19.2f, 6.4f, 19.2f, 2.6f, 12f); p.close();
                c.drawPath(p, P);
                c.drawCircle(12f, 12f, 3f, P);
                if (id == BIcon.EYE_OFF) c.drawLine(4.4f, 20f, 19.6f, 4f, P);
            }
            BIcon.WATCH -> {
                // the strap above and below a round case with its hands
                fill();
                p.moveTo(8.6f, 7f); p.lineTo(9.4f, 2.2f); p.lineTo(14.6f, 2.2f); p.lineTo(15.4f, 7f); p.close();
                p.moveTo(8.6f, 17f); p.lineTo(9.4f, 21.8f); p.lineTo(14.6f, 21.8f); p.lineTo(15.4f, 17f); p.close();
                c.drawPath(p, P);
                stroke(1.9f);
                c.drawCircle(12f, 12f, 6.2f, P);
                P.strokeWidth = 1.6f;
                c.drawLine(12f, 12.4f, 12f, 8.8f, P);
                c.drawLine(12f, 12.4f, 14.2f, 13.6f, P);
            }
            BIcon.LINK -> {
                stroke(1.9f);
                p.moveTo(10.4f, 13.6f); p.cubicTo(11.6f, 15f, 13.8f, 15.2f, 15.2f, 13.8f); p.lineTo(18.6f, 10.4f);
                p.cubicTo(20f, 9f, 20f, 6.8f, 18.6f, 5.4f); p.cubicTo(17.2f, 4f, 15f, 4f, 13.6f, 5.4f); p.lineTo(12.4f, 6.6f);
                p.moveTo(13.6f, 10.4f); p.cubicTo(12.4f, 9f, 10.2f, 8.8f, 8.8f, 10.2f); p.lineTo(5.4f, 13.6f);
                p.cubicTo(4f, 15f, 4f, 17.2f, 5.4f, 18.6f); p.cubicTo(6.8f, 20f, 9f, 20f, 10.4f, 18.6f); p.lineTo(11.6f, 17.4f);
                c.drawPath(p, P);
            }
            BIcon.EXPAND -> {
                // two corner arrows pointing out: make the player fill the window
                stroke(2f);
                c.drawLine(13.6f, 10.4f, 19.4f, 4.6f, P);
                c.drawLine(10.4f, 13.6f, 4.6f, 19.4f, P);
                p.moveTo(13.4f, 4.6f); p.lineTo(19.4f, 4.6f); p.lineTo(19.4f, 10.6f);
                p.moveTo(4.6f, 13.4f); p.lineTo(4.6f, 19.4f); p.lineTo(10.6f, 19.4f);
                c.drawPath(p, P);
            }
            BIcon.COLLAPSE -> {
                // two corner arrows pointing in: back to the side panel
                stroke(2f);
                c.drawLine(19.6f, 4.4f, 14f, 10f, P);
                c.drawLine(4.4f, 19.6f, 10f, 14f, P);
                p.moveTo(14f, 4.8f); p.lineTo(14f, 10f); p.lineTo(19.2f, 10f);
                p.moveTo(4.8f, 14f); p.lineTo(10f, 14f); p.lineTo(10f, 19.2f);
                c.drawPath(p, P);
            }
            BIcon.CHEVRON_UP -> {
                stroke(2f);
                c.drawLine(12f, 20f, 12f, 5f, P);
                p.moveTo(5.5f, 11f); p.lineTo(12f, 4.5f); p.lineTo(18.5f, 11f);
                c.drawPath(p, P);
            }
            BIcon.INFINITY -> {
                stroke(2f);
                p.moveTo(12f, 12f);
                p.cubicTo(9.5f, 8.5f, 4f, 8.2f, 4f, 12f); p.cubicTo(4f, 15.8f, 9.5f, 15.5f, 12f, 12f);
                p.cubicTo(14.5f, 8.5f, 20f, 8.2f, 20f, 12f); p.cubicTo(20f, 15.8f, 14.5f, 15.5f, 12f, 12f);
                c.drawPath(p, P);
            }
            BIcon.DRAG -> {
                stroke(1.8f);
                c.drawLine(5f, 8.5f, 19f, 8.5f, P); c.drawLine(5f, 12f, 19f, 12f, P); c.drawLine(5f, 15.5f, 19f, 15.5f, P);
            }
            BIcon.VIDEO -> {
                // Sleek rounded screen frame with inner play triangle (Switch to video pill)
                stroke(1.8f);
                R.set(2.8f, 4.8f, 21.2f, 19.2f);
                c.drawRoundRect(R, 3.2f, 3.2f, P);
                fill();
                P.pathEffect = ROUND1;
                p.moveTo(10.0f, 8.8f); p.lineTo(15.6f, 12.0f); p.lineTo(10.0f, 15.2f); p.close();
                c.drawPath(p, P);
            }
            BIcon.RECAP -> {
                // Bar-chart + sparkle badge (Recap statistics)
                fill();
                R.set(4.0f, 12.6f, 7.2f, 19.6f); c.drawRoundRect(R, 1.4f, 1.4f, P);
                R.set(10.4f, 7.8f, 13.6f, 19.6f); c.drawRoundRect(R, 1.4f, 1.4f, P);
                R.set(16.8f, 4.4f, 20.0f, 19.6f); c.drawRoundRect(R, 1.4f, 1.4f, P);
            }
            BIcon.SLIDERS -> {
                // Horizontal audio tuning faders
                stroke(1.8f);
                c.drawLine(3.5f, 7f, 20.5f, 7f, P);
                c.drawLine(3.5f, 12f, 20.5f, 12f, P);
                c.drawLine(3.5f, 17f, 20.5f, 17f, P);
                fill();
                c.drawCircle(8.5f, 7f, 2.2f, P);
                c.drawCircle(15.5f, 12f, 2.2f, P);
                c.drawCircle(10.5f, 17f, 2.2f, P);
            }
            BIcon.PLAYLIST_GO -> {
                // Playlist lines + arrow-right jump indicator
                stroke(1.85f);
                c.drawLine(3.5f, 6.5f, 14.5f, 6.5f, P);
                c.drawLine(3.5f, 11.5f, 12.0f, 11.5f, P);
                c.drawLine(3.5f, 16.5f, 10.5f, 16.5f, P);
                c.drawLine(14.0f, 14.5f, 20.4f, 14.5f, P);
                p.moveTo(17.4f, 11.4f); p.lineTo(20.6f, 14.5f); p.lineTo(17.4f, 17.6f);
                c.drawPath(p, P);
            }
            BIcon.SPOTIFY -> {
                // Spotify-style 3 curved sound arcs inside a circle ring
                stroke(1.8f);
                c.drawCircle(12f, 12f, 9.6f, P);
                stroke(1.85f);
                p.moveTo(6.8f, 9.5f); p.quadTo(12f, 7.6f, 17.5f, 10.1f); c.drawPath(p, P);
                p.reset();
                stroke(1.65f);
                p.moveTo(7.7f, 12.6f); p.quadTo(12f, 11.1f, 16.4f, 13.1f); c.drawPath(p, P);
                p.reset();
                stroke(1.5f);
                p.moveTo(8.7f, 15.5f); p.quadTo(12f, 14.4f, 15.3f, 16.0f); c.drawPath(p, P);
            }
            BIcon.UNIFIED -> {
                // Every source as one: three rings over each other, one for each source that plays
                stroke(2f);
                c.drawCircle(12f, 7.7f, 6.4f, P); c.drawCircle(7.2f, 15.6f, 6.4f, P); c.drawCircle(16.8f, 15.6f, 6.4f, P);
            }
            BIcon.PRISM -> {
                // The local-files source: the Siren mark (same silhouette as the launcher's and the notification's
                // ic_stat_siren), not Prism's (user 2026-12-01 "로컬 파일 재생 아이콘 아직 프리즘이더라")
                fill();
                p.moveTo(9.12f, 20.40f);
                p.cubicTo(9.60f, 17.16f, 10.20f, 14.76f, 10.56f, 12.60f);
                p.cubicTo(7.20f, 11.64f, 3.84f, 8.28f, 3.12f, 2.52f);
                p.cubicTo(7.20f, 3.00f, 10.56f, 5.88f, 12.00f, 9.00f);
                p.cubicTo(13.44f, 5.88f, 16.80f, 3.00f, 20.88f, 2.52f);
                p.cubicTo(20.16f, 8.28f, 16.80f, 11.64f, 13.44f, 12.60f);
                p.cubicTo(13.80f, 15.00f, 14.28f, 17.64f, 14.83f, 20.52f);
                p.cubicTo(12.96f, 19.68f, 11.04f, 19.68f, 9.12f, 20.40f);
                p.close();
                c.drawPath(p, P);
                p.reset();
                stroke(1.68f);
                P.strokeCap = Paint.Cap.ROUND;
                p.moveTo(2.88f, 21.72f);
                p.cubicTo(5.28f, 20.52f, 6.24f, 22.44f, 9.12f, 21.24f);
                p.cubicTo(12.00f, 20.04f, 12.48f, 20.04f, 15.36f, 21.24f);
                p.cubicTo(18.24f, 22.44f, 19.20f, 22.44f, 21.12f, 21.48f);
                c.drawPath(p, P);
            }
            BIcon.COLUMN -> {
                // (a window with a column at its left: the button that folds the library's)
                stroke(1.8f);
                R.set(2.5f, 4.5f, 21.5f, 19.5f);
                c.drawRoundRect(R, 3.4f, 3.4f, P);
                c.drawLine(9f, 4.5f, 9f, 19.5f, P);
            }
            BIcon.SIDEBAR -> {
                // (the bottom bar: a screen with its bar along the bottom; it had no drawing and showed as an empty dot)
                stroke(1.8f);
                R.set(4.5f, 3.5f, 19.5f, 20.5f);
                c.drawRoundRect(R, 3f, 3f, P);
                fill();
                R.set(7f, 15.2f, 17f, 18f);
                c.drawRoundRect(R, 1.4f, 1.4f, P);
            }
        }
    }
}
