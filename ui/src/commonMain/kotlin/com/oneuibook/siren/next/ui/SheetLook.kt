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
     * Whole from this far down the block, the foot of its first row (the lyric line, large and with its own shadow), coming
     * in over [FADE] so no band shows on a light cover; it runs on [UNDER] beneath the sheet's round corners.
     */
    private const val INTO = 33f
    private const val FADE = 90f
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

    /** Where the shade lies over a sheet's head at [head] (dp): its start (never up in the status bar, [bar]), where it is whole, its foot. */
    fun shadeAt(head: Float, bar: Float): Triple<Float, Float, Float> {
        val whole = head - com.oneuibook.siren.next.layout.Layout.FLOAT - PlateauRows.MINI_H + INTO
        return Triple(maxOf(whole - FADE, minOf(bar, whole - FADE / 3f)), whole, head + UNDER)
    }
}

/** [SheetLook]'s shade in a box from its start to its foot: [colour] coming in to the box's [whole] (0..1), then [k] strong. */
@Composable
internal fun SheetShade(modifier: Modifier, colour: Color, whole: Float, k: Float) {
    if (k <= 0.004f) return
    Canvas(modifier) {
        val stops = Array(10) { i ->
            if (i == 9) 1f to colour.copy(alpha = k)
            else { val t = i / 8f; whole * t to colour.copy(alpha = k * t * t * (3f - 2f * t)) }
        }
        drawRect(Brush.verticalGradient(*stops))
    }
}
