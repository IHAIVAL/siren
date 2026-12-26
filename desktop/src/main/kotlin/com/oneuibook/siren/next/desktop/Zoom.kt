package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.R
import kotlin.math.roundToInt

/**
 * How large everything in the window is, in hundredths of what Windows' own scale makes of it. This PC's alone: in no backup, and
 * not part of the look the user's devices share. The letters' size ([com.oneuibook.siren.next.settings.Fonts]) is on top of it.
 */
@Stable
class Zoom(private val settings: PcSettings, private val say: (Int) -> Unit = {}) {
    var now by mutableIntStateOf(of(settings))
        private set

    fun step(way: Int) = put(now + way * STEP)

    fun put(to: Int) {
        val v = to.coerceIn(LEAST, MOST)
        if (v != now) { now = v; settings[KEY] = "$v" }
        // (at its end too: the key was heard)
        say(v)
    }

    companion object {
        const val LEAST = 80
        const val MOST = 150
        const val USUAL = 100
        const val STEP = 10
        private const val KEY = "window_zoom"

        fun of(settings: PcSettings): Int = settings.int(KEY)?.let { (it / STEP.toFloat()).roundToInt() * STEP }?.coerceIn(LEAST, MOST) ?: USUAL

        /** [px] of Windows' own for the same room inside at [zoom]. */
        fun smallest(px: Int, zoom: Int): Int = (px * zoom / 100f).roundToInt()
    }
}

/** [content] [zoom] hundredths as large as it is. */
@Composable
internal fun Zoomed(zoom: Int, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides if (zoom == Zoom.USUAL) d else Density(d.density * zoom / 100f, d.fontScale), content)
}
