package com.oneuibook.siren.next.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Through
import com.oneuibook.siren.next.desktop.design.WindowGround
import com.oneuibook.siren.next.desktop.shell.ShellState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.core.ffi.coreVersion
import com.oneuibook.siren.next.desktop.ffi.memory
import com.oneuibook.siren.next.desktop.frame.WindowButtons
import com.oneuibook.siren.next.desktop.frame.WindowFrame
import java.awt.Color
import kotlin.concurrent.thread

/**
 * The first moments of the window (docs/PC_FOUNDATION_PLAN.md, F1): it shows its bare frame, and the accounts, the library and
 * the players are made behind it.
 */
internal object Opening {
    /** The shell's ground, the menu, the page's sheet, the panel's and the play bar as empty shapes, as the window had them last. Nothing here needs a font, a picture or the app. */
    @Composable
    fun Frame(settings: PcSettings, frame: WindowFrame? = null, filled: Boolean = false) {
        val kept = settings[KEPT]?.split(' ')
        val look = Look(kept?.getOrNull(0)?.let { it == "dark" } ?: isSystemInDarkTheme())
        val folded = kept?.getOrNull(1) == "folded"
        val auto = kept?.getOrNull(1) == "auto"
        val wide = kept?.getOrNull(2)?.toFloatOrNull()
        val menu = kept?.getOrNull(3)?.toIntOrNull() ?: Sizes.SIDE
        BoxWithConstraints(Modifier.fillMaxSize().background(look.bg)) {
            val w = maxWidth.value
            if (frame != null) WindowButtons(frame, look.text, filled, Modifier.align(Alignment.TopEnd))
            @Composable fun sheet(left: Float, width: Float, ground: androidx.compose.ui.graphics.Color = look.card) =
                Box(Modifier.offset(left.dp, Sizes.TOP.dp).width(width.dp).fillMaxHeight().padding(bottom = (Sizes.TOP + Sizes.FOOT).dp).background(ground, SHEET).border(1.dp, look.cardRim, SHEET))
            val side = ShellState.side(w, folded, menu, wide != null, auto)
            val pane = WindowGround.plain(look.dark, Through.PANE)
            val left = side.toFloat()
            val panel = wide?.coerceAtMost(ShellState.panelMost(w, side))
            if (!auto) sheet(Sizes.GAP.toFloat(), left - Sizes.GAP - ShellState.beside(side), pane)
            Box(Modifier.align(Alignment.BottomCenter).padding(Sizes.GAP.dp).fillMaxWidth().height(Sizes.BAR.dp).background(pane, SHEET).border(1.dp, look.cardRim, SHEET))
            val page = ShellState.page(w, side, panel)
            sheet(left, page)
            if (panel != null && w >= ShellState.BESIDE) sheet(left + page + Sizes.GAP, panel)
        }
    }

    /** What shows of the window before anything is drawn in it, and at its edge while it grows. */
    fun ground(window: ComposeWindow, settings: PcSettings) {
        val dark = settings[KEPT]?.substringBefore(' ')?.let { it == "dark" } ?: return
        window.background = Color(Look(dark).bg.toArgb())
    }

    /** [folded]: the left menu is icons; [auto]: it hides itself; [menu]: how wide it is else; [panel]: how wide the panel at the right is, null: away. */
    fun keep(settings: PcSettings, dark: Boolean, folded: Boolean, panel: Float?, menu: Int = Sizes.SIDE, auto: Boolean = false) { settings[KEPT] = "${if (dark) "dark" else "light"} ${if (auto) "auto" else if (folded) "folded" else "open"} ${panel?.toInt() ?: "-"} $menu" }

    /** On a thread beside the window's, while that one makes the window: the two native libraries, which the app asks for first of all. */
    fun ahead() {
        thread(name = "siren-ahead", isDaemon = true) {
            // (what goes wrong here goes wrong again where it is needed, and is told there)
            runCatching { coreVersion() }
            runCatching { memory() }
        }
    }

    private const val KEPT = "window_frame"
    private val SHEET = RoundedCornerShape(Sizes.SHEET.dp)
}
