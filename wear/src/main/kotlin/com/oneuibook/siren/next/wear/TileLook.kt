package com.oneuibook.siren.next.wear

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders as L
import androidx.wear.protolayout.ModifiersBuilders as M
import androidx.wear.protolayout.ResourceBuilders as R9
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.Glyphs
import com.oneuibook.siren.next.watch.WatchAsk
import com.oneuibook.siren.next.watch.WatchNow
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** The tile as the watch app's main screen (WatchScreen.kt), the same places and sizes: the song's cover, its name, three buttons. */
class TileLook(private val c: Context, private val dev: DeviceParameters) {
    private val d = dev.screenWidthDp.toFloat()

    /** [stamp]: makes each drawn tile's buttons their own, so that one tap is never taken twice. */
    fun song(n: WatchNow, stamp: Long): L.LayoutElement = page(open(),
        line(0.652f, text(n.title, 0.72f, 0.074f, L.FONT_WEIGHT_BOLD, 1)),
        line(0.728f, text(n.artist, 0.64f, 0.057f, L.FONT_WEIGHT_NORMAL, 1, 0xB8FFFFFF.toInt())), layer(d * (ROW - TOUCH / 2),
        L.Row.Builder().setHeight(dp(d * TOUCH))
            .addContent(button(Glyph.PREV, c.getString(R.string.previous), 0.115f, WatchAsk.PREVIOUS, stamp))
            .addContent(button(if (n.playing) Glyph.PAUSE else Glyph.PLAY, c.getString(if (n.playing) R.string.pause else R.string.play), 0.155f, WatchAsk.TOGGLE, stamp))
            .addContent(button(Glyph.NEXT, c.getString(R.string.next), 0.115f, WatchAsk.NEXT, stamp))
            .build()))

    /** What was seen is too old to be shown as playing: the cover stays, a tap looks again. */
    fun old(): L.LayoutElement = page(again(), layer(d * 0.66f, text(c.getString(R.string.tile_old), 0.7f, 0.06f, L.FONT_WEIGHT_MEDIUM, 2)))

    /** No song, and why. */
    fun note(link: WatchModel.Link): L.LayoutElement = L.Box.Builder().setWidth(expand()).setHeight(expand())
        .setModifiers(M.Modifiers.Builder().setClickable(again()).setBackground(M.Background.Builder().setColor(argb(Color.BLACK)).build()).build())
        .addContent(text(c.getString(noteOf(link)), 0.76f, 0.06f, L.FONT_WEIGHT_NORMAL, 4)).build()

    private fun page(tap: M.Clickable, vararg on: L.LayoutElement): L.LayoutElement {
        val b = L.Box.Builder().setWidth(expand()).setHeight(expand()).setVerticalAlignment(L.VERTICAL_ALIGN_TOP)
            .setModifiers(M.Modifiers.Builder().setClickable(tap).setBackground(M.Background.Builder().setColor(argb(Color.BLACK)).build()).build())
            .addContent(L.Image.Builder().setResourceId(COVER).setWidth(expand()).setHeight(expand()).setContentScaleMode(L.CONTENT_SCALE_MODE_FILL_BOUNDS).build())
        on.forEach { b.addContent(it) }
        return b.build()
    }

    /** [x] with its head [top] dp down the screen, in the middle. */
    private fun layer(top: Float, x: L.LayoutElement): L.LayoutElement = L.Column.Builder().setWidth(expand()).setHorizontalAlignment(L.HORIZONTAL_ALIGN_CENTER)
        .addContent(L.Spacer.Builder().setHeight(dp(top)).build()).addContent(x).build()

    /** One line of text round the height [mid], with room for its tallest letters. */
    private fun line(mid: Float, x: L.LayoutElement) = layer(d * (mid - LINE / 2), L.Box.Builder().setHeight(dp(d * LINE)).setVerticalAlignment(L.VERTICAL_ALIGN_CENTER).addContent(x).build())

    private fun text(s: String, w: Float, size: Float, weight: Int, lines: Int, color: Int = Color.WHITE): L.LayoutElement =
        L.Box.Builder().setWidth(dp(d * w)).setHorizontalAlignment(L.HORIZONTAL_ALIGN_CENTER).addContent(
            L.Text.Builder().setText(s).setMaxLines(lines).setOverflow(L.TEXT_OVERFLOW_ELLIPSIZE_END).setMultilineAlignment(L.TEXT_ALIGN_CENTER)
                // (the places are fixed, so the letters are too: WatchScreen.fixed)
                .setFontStyle(L.FontStyle.Builder().setSize(sp(d * size / dev.fontScale.let { if (it > 0f) it else 1f })).setWeight(weight).setColor(argb(color)).build()).build()).build()

    private fun button(g: Glyph, name: String, size: Float, what: String, stamp: Long): L.LayoutElement = L.Box.Builder().setWidth(dp(d * STEP)).setHeight(dp(d * TOUCH))
        .setModifiers(M.Modifiers.Builder().setSemantics(M.Semantics.Builder().setContentDescription(name).setRole(M.SEMANTICS_ROLE_BUTTON).build())
            .setClickable(M.Clickable.Builder().setId("$what:$stamp").setOnClick(ActionBuilders.LoadAction.Builder().build()).build()).build())
        .addContent(L.Image.Builder().setResourceId(g.name).setWidth(dp(d * size)).setHeight(dp(d * size)).build()).build()

    private fun open() = M.Clickable.Builder().setId("open").setOnClick(ActionBuilders.LaunchAction.Builder().setAndroidActivity(
        ComponentName(c, WatchActivity::class.java).let { ActionBuilders.AndroidActivity.Builder().setPackageName(it.packageName).setClassName(it.className).build() }).build()).build()

    private fun again() = M.Clickable.Builder().setId("again").setOnClick(ActionBuilders.LoadAction.Builder().build()).build()

    /** The pictures the layouts name: the cover with the app's darkening ([jpeg]: the phone's), and the buttons. */
    fun resources(version: String, jpeg: ByteArray?, base: Int): R9.Resources {
        val b = R9.Resources.Builder().setVersion(version).addIdToImageMapping(COVER, image(cover(jpeg, base), Bitmap.CompressFormat.JPEG))
        for ((g, s) in listOf(Glyph.PREV to 0.115f, Glyph.NEXT to 0.115f, Glyph.PLAY to 0.155f, Glyph.PAUSE to 0.155f)) {
            val px = (d * s * dev.screenDensity).roundToInt().coerceAtLeast(1)
            val p = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            Glyphs.draw(Canvas(p), g, px / 2f, px / 2f, px.toFloat(), Color.WHITE)
            b.addIdToImageMapping(g.name, image(p, Bitmap.CompressFormat.PNG))
        }
        return b.build()
    }

    private fun cover(jpeg: ByteArray?, base: Int): Bitmap {
        val px = (d * dev.screenDensity).roundToInt().coerceAtLeast(1)
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val k = Canvas(b)
        k.drawColor(base or (0xFF shl 24))
        jpeg?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.let { k.drawBitmap(it, null, Rect(0, 0, px, px), Paint(Paint.FILTER_BITMAP_FLAG)) }
        // (as WatchScreen.Picture)
        k.drawRect(0f, 0f, px.toFloat(), px.toFloat(), Paint().apply {
            shader = LinearGradient(0f, px * 0.5f, 0f, px.toFloat(), intArrayOf(0, 0x8F000000.toInt(), 0xA3000000.toInt()), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        })
        return b
    }

    private fun image(b: Bitmap, f: Bitmap.CompressFormat) = R9.ImageResource.Builder().setInlineResource(R9.InlineImageResource.Builder()
        .setData(ByteArrayOutputStream().also { b.compress(f, 90, it) }.toByteArray()).setWidthPx(b.width).setHeightPx(b.height).build()).build()

    companion object {
        const val COVER = "cover"
        /** The buttons' middle line, their touch height and how far apart they are, as in the app. */
        private const val ROW = 0.842f
        private const val TOUCH = 0.215f
        private const val STEP = 0.22f
        private const val LINE = 0.12f
    }
}
