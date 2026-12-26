package com.oneuibook.siren.next.desktop.frame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.desktop.ffi.FrameButton
import kotlin.math.floor
import kotlin.math.roundToInt

/** The names a screen reader says. */
class WindowButtonNames(val minimize: String, val fill: String, val close: String)

/**
 * The window's three buttons, for the right end of its upper row; nothing where the window has its system's title bar. Windows does
 * what they are for (it hears the pointer there, not the app); [press] is for a screen reader. [filled]: the window fills its screen.
 */
@Composable
fun WindowButtons(frame: WindowFrame, color: Color, filled: Boolean, modifier: Modifier = Modifier, names: WindowButtonNames? = null, press: (FrameButton) -> Unit = {}) {
    if (!frame.on) return
    Row(modifier) {
        for (b in FrameButton.entries) {
            DisposableEffect(frame) { onDispose { frame.button(b, null) } }
            val over = frame.over == b
            val held = over && frame.down
            val close = b == FrameButton.CLOSE
            val ground = when {
                !over -> Color.Transparent
                close -> CLOSE.copy(alpha = if (held) 0.9f else 1f)
                else -> color.copy(alpha = if (held) 0.05f else 0.09f)
            }
            Box(
                Modifier.size(FrameSize.BUTTON.dp, FrameSize.ROW.dp).onGloballyPositioned { frame.button(b, it.boundsInWindow()) }.background(ground)
                    .then(names?.let { n -> Modifier.semantics {
                        role = Role.Button
                        contentDescription = when (b) { FrameButton.MINIMIZE -> n.minimize; FrameButton.FILL -> n.fill; FrameButton.CLOSE -> n.close }
                        onClick { press(b); true }
                    } } ?: Modifier),
                contentAlignment = Alignment.Center,
            ) { Canvas(Modifier.size(10.dp)) { glyph(b, filled, if (close && over) Color.White else color.copy(alpha = if (held) 0.6f else color.alpha)) } }
        }
    }
}

object FrameSize {
    /** The upper row's height and a button's width, in dp: Windows 11's own are 46 × 32 to 48. */
    const val ROW = 44
    const val BUTTON = 46
}

/** Thin lines as Windows draws them, on whole pixels. */
private fun DrawScope.glyph(b: FrameButton, filled: Boolean, color: Color) {
    val line = density.roundToInt().coerceAtLeast(1).toFloat()
    val half = line / 2f
    val (w, h) = floor(size.width) to floor(size.height)
    when (b) {
        FrameButton.MINIMIZE -> { val y = floor(h / 2f) + half; drawLine(color, Offset(0f, y), Offset(w, y), line) }
        FrameButton.FILL -> if (!filled) drawRoundRect(color, Offset(half, half), Size(w - line, h - line), cornerRadius(1.dp.toPx()), Stroke(line)) else {
            val back = floor(w * 0.2f)
            drawRoundRect(color, Offset(half, back + half), Size(w - back - line, h - back - line), cornerRadius(1.dp.toPx()), Stroke(line))
            // (of the window behind only what looks out)
            drawPath(Path().apply { moveTo(back + half, half); lineTo(w - half, half); lineTo(w - half, h - back - half) }, color, style = Stroke(line, cap = StrokeCap.Square))
        }
        FrameButton.CLOSE -> {
            drawLine(color, Offset(half, half), Offset(w - half, h - half), line)
            drawLine(color, Offset(w - half, half), Offset(half, h - half), line)
        }
    }
}

private fun cornerRadius(r: Float) = androidx.compose.ui.geometry.CornerRadius(r, r)

/** Windows' own red. */
private val CLOSE = Color(0xFFC42B1C)
