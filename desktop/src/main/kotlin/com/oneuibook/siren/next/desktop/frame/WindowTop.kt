package com.oneuibook.siren.next.desktop.frame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.desktop.design.AtHand
import com.oneuibook.siren.next.desktop.ffi.FrameButton
import com.oneuibook.siren.next.ui.LocalMenus
import kotlin.math.roundToInt

/**
 * What the window's upper right corner holds over every page: its three buttons, or, while it covers the whole screen (F11,
 * [covers]) and has none, the way back out, there once the mouse nears it ([AtHand]). The small window ([mini]) has buttons of its own. It
 * also keeps [frame] told how high the row is; all of the small one's face is.
 */
@Composable
fun BoxScope.WindowTop(frame: WindowFrame, filled: Boolean, covers: Boolean, leave: () -> Unit, mini: Boolean = false, press: (FrameButton) -> Unit) {
    val look = LocalLook.current
    val row = with(LocalDensity.current) { FrameSize.ROW.dp.roundToPx() }
    val menu = LocalMenus.current?.open == true
    SideEffect { frame.height(if (mini) Int.MAX_VALUE else if (covers) 0 else row); frame.covered(menu) }
    if (mini) return
    if (!covers) {
        val names = WindowButtonNames(stringResource(R.string.pc_window_minimize), stringResource(if (filled) R.string.pc_window_restore else R.string.pc_window_fill), stringResource(R.string.close))
        WindowButtons(frame, look.text, filled, Modifier.align(Alignment.TopEnd), names, press)
        return
    }
    AtHand(Alignment.TopEnd, PaddingValues(start = 64.dp, top = 6.dp, end = 6.dp, bottom = 64.dp)) {
        Box(Modifier.size(32.dp).testTag(TAG_LEAVE).pressable(Press.ICON, leave, stringResource(R.string.pc_full_leave))
            .background(look.text.copy(alpha = 0.08f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(14.dp)) {
                val line = (density * 1.4f).roundToInt().coerceAtLeast(1).toFloat()
                val w = size.width
                // (two corners that point inwards)
                fun corner(at: Offset, out: Float) = Path().apply { moveTo(at.x, at.y + out); lineTo(at.x, at.y); lineTo(at.x + out, at.y) }
                for ((at, out) in listOf(Offset(w * 0.4f, w * 0.4f) to -w * 0.4f, Offset(w * 0.6f, w * 0.6f) to w * 0.4f)) drawPath(corner(at, out), look.text, style = Stroke(line))
            }
        }
    }
}

const val TAG_LEAVE = "pc_full_leave"
