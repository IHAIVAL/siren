package com.oneuibook.prism

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.ComposeView
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Player Compose migration, phase 1 (docs/PLAYER_COMPOSE.md): the progress bar drawn by Compose. `NowPlaying.Seek`
 * stays the View the layout, the player and the tests know: its place, the played share ([NowPlaying.Seek.frac]), the
 * scrub under the finger, the thumb's spring and the waves' strength. The bar inside it (the G wave bar, or the flat
 * line of Settings > Seek bar > Line) is this [ComposeView]'s, drawn with the same platform paint and paths as the View
 * drew it, so it looks the same to the pixel (PlayerComposeTest). The waves roll on Compose's frame clock, every frame
 * while a song plays (or while they settle), and only while the bar is on screen, as before.
 */
internal class PlayerSeek(private val s: NowPlaying.Seek) {
    /** Shown on screen (the waves roll only then). */
    var shown by mutableStateOf(true)
    private var looks by mutableIntStateOf(0)
    private var tick by mutableLongStateOf(0L)
    /** The last picture wants another frame (the waves rolling or settling). */
    private var rolling = false

    fun redraw() { looks++ }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private val wavePath = Path()
    private val slope = FloatArray(1)

    fun view(c: Context): ComposeView = ComposeView(c).apply { setContent { Bar() } }

    @Composable
    private fun Bar() {
        val wake = looks
        // (each change wakes the clock for a frame; it runs on while the picture asks for more)
        LaunchedEffect(shown, wake) {
            var still = 0
            while (shown) {
                withFrameNanos { tick = it }
                if (rolling) still = 0 else if (++still > 2) break
            }
        }
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                looks; tick
                drawIntoCanvas { draw(it.nativeCanvas, size.width, size.height) }
            }
        )
    }

    fun draw(c: Canvas, w: Float, h: Float) {
        if (s.thin) { drawThin(c, w, h); rolling = false; return }
        rolling = drawOneUi(c, w, h)
    }

    /** Settings > Seek bar > Line: a flat 3dp line, no thumb at rest; 6dp with a thumb while scrubbing. */
    private fun drawThin(c: Canvas, w: Float, h: Float) {
        val k = s.thick.value
        val pad = Ui.dpf(8f)
        val th = Ui.lerp(Ui.dpf(3f), Ui.dpf(6f), k)
        val cy = max(Ui.dpf(6f), h - Ui.dpf(7f))
        r.set(pad, cy - th / 2, w - pad, cy + th / 2)
        p.color = s.ink(0x3DFFFFFF)
        c.drawRoundRect(r, th / 2, th / 2, p)
        val x = r.left + r.width() * Ui.clamp(s.frac, 0f, 1f)
        c.save()
        c.clipRect(r.left, r.top, x, r.bottom)
        p.color = s.ink(if (s.scrubbing) 0xFFFFFFFF.toInt() else 0xE6FFFFFF.toInt())
        c.drawRoundRect(r, th / 2, th / 2, p)
        c.restore()
        if (k > 0.01f) {
            p.color = Ui.alpha(s.ink(0xFFFFFFFF.toInt()), k)
            c.drawCircle(x, cy, Ui.dpf(7f) * k, p)
        }
    }

    /** Closed wave shape over [x0, x0+length], rising from the baseline, cubic segments keeping tangents. */
    private fun waveShape(out: Path, x0: Float, length: Float, base: Float, amp: Float, phase: Double, layer: Int) {
        out.reset()
        val samples = max(16, min(64, ceil(length / Ui.dpf(20f)).toInt()))
        val step = 1f / samples
        NowPlaying.Seek.waveHeight(0.0, phase, layer, slope)
        var prevSlope = slope[0]
        var px = x0
        var py = base
        out.moveTo(px, py)
        for (i in 1..samples) {
            val t = i * step
            val lv = NowPlaying.Seek.waveHeight(t.toDouble(), phase, layer, slope)
            val nx = x0 + length * t
            val ny = base - amp * lv
            val c1x = px + length * step / 3f
            val c1y = Ui.clamp(py - amp * prevSlope * step / 3f, base - amp, base)
            val c2x = nx - length * step / 3f
            val c2y = Ui.clamp(ny + amp * slope[0] * step / 3f, base - amp, base)
            out.cubicTo(c1x, c1y, c2x, c2y, nx, ny)
            px = nx; py = ny; prevSlope = slope[0]
        }
        out.close()
    }

    /** G style bar: grey track, accent played part with three rolling translucent waves, glowing round thumb. */
    private fun drawOneUi(c: Canvas, w: Float, h: Float): Boolean {
        val now = if (testMs >= 0L) testMs else SystemClock.uptimeMillis()
        val dt = if (s.waveLast == 0L) 0f else (now - s.waveLast) / 1000f
        s.waveLast = now
        val target = if (Player.playing && !s.scrubbing) 1f else 0f
        s.waveK += (target - s.waveK) * min(1f, dt / 0.26f * 1.6f)
        if (abs(target - s.waveK) < 0.002f) s.waveK = target
        val pad = Ui.dpf(10f)
        val span = max(0f, w - pad * 2)
        val y = max(Ui.dpf(6f), h - Ui.dpf(7f))
        val len = span * Ui.clamp(s.frac, 0f, 1f)
        val x = pad + len
        val acc = Ui.ACCENT
        val light = Ui.mix(acc, 0xFFFFFFFF.toInt(), 0.5f)
        // track
        p.color = 0x608E9695
        r.set(pad, y - Ui.dpf(1.6f), pad + span, y + Ui.dpf(1.6f))
        c.drawRoundRect(r, Ui.dpf(1.6f), Ui.dpf(1.6f), p)
        // waves over the played part
        if (s.waveK > 0.001f && len > 0) {
            val phase = (now - s.waveT0) / 1000.0 * 2.7
            val cols = intArrayOf(Ui.alpha(light, 112 / 255f), Ui.alpha(0xFFFFFFFF.toInt(), 144 / 255f), Ui.alpha(acc, 144 / 255f))
            for (layer in 0 until 3) {
                val amp = NowPlaying.Seek.waveAmp(max(0f, y - Ui.dpf(3f)) * (1 - layer * .14f) * s.waveK * (1f - 0.7f * s.flat), len)
                waveShape(wavePath, pad, len, y, amp, phase, layer)
                p.color = cols[layer]
                c.drawPath(wavePath, p)
            }
        }
        if (len > 0) {
            p.color = acc
            r.set(pad, y - Ui.dpf(1.8f), x, y + Ui.dpf(1.8f))
            c.drawRoundRect(r, Ui.dpf(1.8f), Ui.dpf(1.8f), p)
        }
        // thumb: soft glow rings, white disc, accent core
        val grow = 1f + 0.25f * s.thick.value
        for (i in 0 until 3) {
            p.color = Ui.alpha(acc, (if (i == 0) 15 else if (i == 1) 36 else 64) / 255f)
            c.drawCircle(x, y, Ui.dpf((10 - i * 2).toFloat()) * grow, p)
        }
        p.color = 0xFFFFFFFF.toInt()
        c.drawCircle(x, y, Ui.dpf(6f) * grow, p)
        p.color = acc
        c.drawCircle(x, y, Ui.dpf(4.4f) * grow, p)
        // keep rolling while playing (or while the waves settle)
        if (s.waveK > 0.001f || target > 0) return true
        s.waveLast = 0
        return false
    }

    companion object {
        /** Tests: the waves held at this time (ms), so a picture can be compared with the View's; -1: the clock. */
        @JvmField var testMs = -1L
    }
}
