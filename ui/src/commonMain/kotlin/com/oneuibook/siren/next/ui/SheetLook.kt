package com.oneuibook.siren.next.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.browse.AlbumWash
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.state.Palette
import kotlin.math.pow

/**
 * The phone's queue / song info sheet (docs/CIDER_MOTION_PLAN.md 4 and 4-1, user 12-23 "아래쪽 확장메뉴 이정도만 되면
 * 좋겠네", card "Cider처럼, Siren 줄 그대로"): one calm, opaque colour out of the cover's own, over the lower two thirds;
 * the cover or the clip stays above it, with a soft shade of the same colour behind the player's block. One look for every
 * one-column player, the upright split pane too.
 */
internal object SheetLook {
    /** Its top corners, dp. */
    const val R = 30f
    /** It is whole after this much of its way up; the strip's own glass leaves over the same part. */
    private const val FACE_IN = 0.25f
    /** The face is no lighter than this (relative luminance, about grey 69): the rows' 60 % white keeps 4.5:1 on it. */
    private const val LIGHTEST = 0.06
    /** The shade brings what is behind the block down to this grey (0..255): white on it has about 7:1. */
    private const val GREY = 87f
    private const val SHADE_MOST = 0.92f
    /** At least this over a clip, whose next picture may be a lighter one. */
    private const val SHADE_CLIP = 0.5f
    /**
     * The shade is whole [UP] of the way from the lyric line's foot to the foot of its first row ([ROW] tall; the line stands
     * over the block as large as over the cover), at least [INTO] over its foot, and comes in over [FADE] at least, from
     * [OVER] above the line. (Whole behind the first row too, a light cover looked cut off by a band.) It runs on [UNDER]
     * beneath the sheet's round corners.
     */
    private const val INTO = 4f
    private const val ROW = 34f
    private const val UP = 0.75f
    private const val OVER = 40f
    private const val FADE = 90f
    /** Under a status bar close over it, it still comes in over this much. */
    private const val FADE_MIN = 30f
    private const val UNDER = 40f

    /** The sheet's face, at [sheet] (0..1) of its way up. */
    fun faceK(sheet: Float): Float = (sheet / FACE_IN).coerceIn(0f, 1f)

    /** The face's colour: the cover's first glow colour, greyed and let down into near black, no lighter than [LIGHTEST]. */
    fun face(p: Palette): Int {
        val c = p.glow.firstOrNull() ?: p.base
        val rgb = floatArrayOf((c shr 16 and 255).toFloat(), (c shr 8 and 255).toFloat(), (c and 255).toFloat())
        val grey = rgb[0] * 0.3f + rgb[1] * 0.59f + rgb[2] * 0.11f
        val dark = floatArrayOf(42f, 42f, 46f)
        val f = FloatArray(3) { (rgb[it] * 0.55f + grey * 0.45f) * 0.42f + dark[it] * 0.58f }
        fun argb(k: Float): Int = (255 shl 24) or ((f[0] * k).toInt().coerceIn(0, 255) shl 16) or ((f[1] * k).toInt().coerceIn(0, 255) shl 8) or (f[2] * k).toInt().coerceIn(0, 255)
        if (AlbumWash.lum(argb(1f)) <= LIGHTEST) return argb(1f)
        var a = 0f; var b = 1f
        repeat(12) { val m = (a + b) / 2f; if (AlbumWash.lum(argb(m)) <= LIGHTEST) a = m else b = m }
        return argb(a)
    }

    /** A light (0..1, linear) as the grey (0..255) that has it. */
    fun grey(lum: Float): Float = 255f * (if (lum <= 0.0031308f) lum * 12.92f else 1.055f * lum.pow(1f / 2.4f) - 0.055f).coerceIn(0f, 1f)

    /** The shade's strength for the lightest tenth behind the block ([light], linear; null: not known, as over white), under [face]. */
    fun shade(light: Float?, clip: Boolean, face: Int): Float {
        val g = light?.let { grey(it) } ?: 255f
        val f = grey(AlbumWash.lum(face).toFloat())
        val a = if (g <= GREY) 0f else ((g - GREY) / (g - f).coerceAtLeast(1f)).coerceAtMost(SHADE_MOST)
        return if (clip) maxOf(a, SHADE_CLIP) else a
    }

    /**
     * Where the shade lies over a sheet's head at [head] (dp), the lyric line over the block [lyric] tall (0: none): its
     * start (never up in the status bar, [bar]), where it is whole, its foot.
     */
    fun shadeAt(head: Float, bar: Float, lyric: Float): Triple<Float, Float, Float> {
        val foot = head - com.oneuibook.siren.next.layout.Layout.FLOAT - PlateauRows.MINI_H + PlateauRows.MINI_LYRIC
        val whole = foot - maxOf(INTO, (lyric - ROW) * UP)
        val from = minOf(whole - FADE, foot - lyric - OVER)
        return Triple(maxOf(from, minOf(bar, whole - FADE_MIN)), whole, head + UNDER)
    }
}

/** [SheetLook]'s shade in a box from its start to its foot: [colourNow] coming in to the box's [wholeNow] (0..1), then [strong]; read as it is drawn. */
@Composable
internal fun SheetShade(modifier: Modifier, colourNow: () -> Color, wholeNow: () -> Float, strong: () -> Float) {
    Canvas(modifier) {
        val k = strong()
        if (k <= 0.004f) return@Canvas
        val colour = colourNow(); val whole = wholeNow()
        val stops = Array(10) { i ->
            if (i == 9) 1f to colour.copy(alpha = k)
            else { val t = i / 8f; whole * t to colour.copy(alpha = k * t * t * (3f - 2f * t)) }
        }
        drawRect(Brush.verticalGradient(*stops))
    }
}
