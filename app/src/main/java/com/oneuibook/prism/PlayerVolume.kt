package com.oneuibook.prism

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.ComposeView

/**
 * Player Compose migration, phase 1 (docs/PLAYER_COMPOSE.md): the volume bar (an option; hidden in the full player)
 * drawn by Compose. `NowPlaying.VolumeBar` stays the View the player and the tests know (its place, the volume it shows,
 * the drag); the quiet and loud speakers, the line and the knob are this [ComposeView]'s, drawn with the same icons and
 * paint as the View drew them (PlayerComposeTest).
 */
internal class PlayerVolume(private val src: Source) {
    /** What the bar shows, from its View. */
    interface Source {
        /** The volume 0..1, or below 0 when it is not known. */
        fun volume(): Float
        fun dragging(): Boolean
        /** `white` as the player inks it. */
        fun inked(white: Int): Int
    }

    private var looks by mutableIntStateOf(0)

    fun redraw() { looks++ }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    fun view(c: Context): ComposeView = ComposeView(c).apply { setContent { Bar() } }

    @Composable
    private fun Bar() {
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                looks
                drawIntoCanvas { draw(it.nativeCanvas, size.width, size.height) }
            }
        )
    }

    fun draw(c: Canvas, w: Float, h: Float) {
        val value = src.volume()
        val dragging = src.dragging()
        val cy = h / 2f
        val known = value >= 0
        val dim = src.inked(if (known) 0xB3FFFFFF.toInt() else 0x4DFFFFFF)
        Icons.draw(c, Icons.VOLUME_LOW, Ui.dpf(12f), cy, Ui.dpf(18f), dim)
        Icons.draw(c, Icons.VOLUME, w - Ui.dpf(12f), cy, Ui.dpf(20f), dim)
        val th = Ui.dpf(if (dragging) 7f else 5f)
        val left = left()
        val right = right(w)
        r.set(left, cy - th / 2, right, cy + th / 2)
        p.color = src.inked(0x3DFFFFFF)
        c.drawRoundRect(r, th / 2, th / 2, p)
        if (!known) return
        r.right = left + (right - left) * value
        p.color = Ui.ACCENT
        c.drawRoundRect(r, th / 2, th / 2, p)
        p.color = src.inked(0xFFFFFFFF.toInt())
        c.drawCircle(r.right, cy, Ui.dpf(if (dragging) 10f else 8f), p)
    }

    companion object {
        /** The bar's line runs between the two speakers. */
        @JvmStatic fun left(): Float = Ui.dpf(34f)
        @JvmStatic fun right(w: Float): Float = w - Ui.dpf(34f)
    }
}
