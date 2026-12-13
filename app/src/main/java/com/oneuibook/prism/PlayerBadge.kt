package com.oneuibook.prism

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.ComposeView
import kotlinx.coroutines.delay
import kotlin.math.ceil
import kotlin.math.max

/**
 * Player Compose migration, phase 1 (docs/PLAYER_COMPOSE.md): the quality line (codec and BPM) under the progress bar,
 * drawn by Compose. `NowPlaying.AudioBadge` stays the View the player's layout and the tests know (its size, the step
 * that fits, its tap that opens the Sound sheet); the letters inside it are this [ComposeView]'s.
 *
 * They are drawn with the same platform text paint, typeface, size and colours as the View drew them, so the badge looks
 * the same to the pixel (compared in PlayerComposeTest). What changed: the moving light of a lossless tier and the
 * setting's rainbow are one shader per look, only moved each frame (the View made a new gradient every frame), and the
 * frames come from Compose's clock while the badge is shown, 20 a second as before.
 */
internal class PlayerBadge {
    /** The player, for its ink on the light plateau (null in a bare test). */
    @JvmField var np: NowPlaying? = null

    var text by mutableStateOf("")
    var tier by mutableIntStateOf(AudioInfo.TIER_NONE)
    var rainbow by mutableStateOf(false)
    /** Shown on screen (the letters move only then). */
    var shown by mutableStateOf(true)
    /** Bumped when something the drawing reads outside this state changes (the player's ink). */
    private var looks by mutableIntStateOf(0)
    /** The moving letters' clock: read by the drawing, so a tick redraws without composing again. */
    private var tick by mutableLongStateOf(0L)

    fun redraw() { looks++ }

    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val m = Matrix()
    private var shader: LinearGradient? = null
    private var shaderKey = ""
    private var cutText = ""
    private var cutW = -1f
    private var cutFor = ""

    fun view(c: Context): ComposeView = ComposeView(c).apply { setContent { Badge() } }

    @Composable
    private fun Badge() {
        val moving = shown && text.isNotEmpty() && (rainbow || tier > AudioInfo.TIER_NONE)
        LaunchedEffect(moving) {
            while (moving) {
                withFrameMillis { tick = it }
                delay(FRAME_MS)
            }
        }
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                looks; tick
                drawIntoCanvas { draw(it.nativeCanvas, size.width, size.height) }
            }
        )
    }

    /** The letters, as the View drew them. */
    fun draw(c: Canvas, w: Float, h: Float) {
        val text = text
        if (text.isEmpty() || w <= 0f) return
        val np = np
        tp.typeface = Ui.medium
        tp.textSize = Ui.sp(12f)
        if (rainbow) {
            // (the setting wins over every tier: a muted moving rainbow, see the View's notes of 12-03)
            val t = now() / 1000.0
            val k = if (np != null) Ui.clamp(np.ink, 0f, 1f) else 0f
            val v = Ui.lerp(1f, 0.7f, k)
            val base = np?.ink(0xD9FFFFFF.toInt()) ?: 0xD9FFFFFF.toInt()
            tp.shader = gradient("r$w/$base/$v") {
                val cols = IntArray(RAINBOW_HUES.size) {
                    Ui.mix(base, Color.HSVToColor(0xE6, floatArrayOf(RAINBOW_HUES[it], 0.5f, v)), RAINBOW_MIX)
                }
                LinearGradient(0f, 0f, max(1f, w * 1.2f), 0f, cols, null, Shader.TileMode.REPEAT)
            }.also {
                m.setTranslate(((t * w * 0.35) % (w * 1.2f)).toFloat(), 0f)
                it.setLocalMatrix(m)
            }
            tp.color = 0xFFFFFFFF.toInt()
        } else if (tier > AudioInfo.TIER_NONE) {
            // (a lossless or Hi-Res tier shines quietly: a soft band of light passing over its own colour, a faint glow)
            val t = now() / 1000.0
            val dark = np != null && np.ink > 0.5f
            val base = np?.ink(0xD9FFFFFF.toInt()) ?: 0xD9FFFFFF.toInt()
            val lit = if (dark) 0xFF6B5A2E.toInt() else 0xFFFFF4DC.toInt()
            tp.shader = gradient("t$w/$base/$lit") {
                LinearGradient(0f, 0f, w * 2f, 0f, intArrayOf(base, base, lit, base, base),
                    floatArrayOf(0f, 0.38f, 0.5f, 0.62f, 1f), Shader.TileMode.REPEAT)
            }.also {
                m.setTranslate(((t * w * 0.25) % (w * 2f)).toFloat(), 0f)
                it.setLocalMatrix(m)
            }
            tp.color = 0xFFFFFFFF.toInt()
            tp.setShadowLayer(Ui.dpf(5f), 0f, 0f, if (dark) 0x00000000 else 0x55FFF4DC)
        } else {
            tp.shader = null
            tp.color = np?.ink(0x99FFFFFF.toInt()) ?: 0x99FFFFFF.toInt()
        }
        val room = max(0f, w - Ui.dpf(4f))
        if (room != cutW || text != cutFor) {
            cutText = TextUtils.ellipsize(text, tp, room, TextUtils.TruncateAt.END).toString()
            cutW = room
            cutFor = text
        }
        val fm = tp.fontMetrics
        val ty = h / 2f - (fm.ascent + fm.descent) / 2f
        c.drawText(cutText, w / 2f, ty, tp)
        tp.shader = null
        tp.clearShadowLayer()
    }

    private fun now(): Long = if (testMs >= 0L) testMs else SystemClock.uptimeMillis()

    /** The gradient for this look, made again only when the look (width, colours) changes. */
    private inline fun gradient(key: String, make: () -> LinearGradient): LinearGradient {
        val s = shader
        if (s != null && key == shaderKey) return s
        return make().also { shader = it; shaderKey = key }
    }

    /** The width the View asks for this text: the letters and 4dp each side. */
    fun widthOf(t: String): Int {
        if (t.isEmpty()) return 0
        tp.typeface = Ui.medium
        tp.textSize = Ui.sp(12f)
        return ceil(tp.measureText(t)).toInt() + Ui.dp(8f)
    }

    companion object {
        /** The setting's rainbow: red, orange, yellow, green, cyan, blue, violet, magenta and back to red. */
        @JvmField val RAINBOW_HUES = floatArrayOf(0f, 30f, 55f, 130f, 190f, 225f, 275f, 320f, 360f)
        /** How much of each hue the muted rainbow carries over the letters' own colour. */
        const val RAINBOW_MIX = 0.8f
        /** The moving letters' frame time (the View's 50ms). */
        const val FRAME_MS = 50L
        /** Tests: the moving light held at this time (ms), so a picture can be compared with the View's; -1: the clock. */
        @JvmField var testMs = -1L
    }
}
