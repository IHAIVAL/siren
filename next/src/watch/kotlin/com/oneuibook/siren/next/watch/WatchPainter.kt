package com.oneuibook.siren.next.watch

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.oneuibook.siren.next.art.Art
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * The song's picture for a watch, made here so it is the player's own look (the cover with its mirrors, [Art.sheet]) and
 * the watch only lays it down: the cover ([WatchLook]), the mirrors running on from it to the round edge.
 */
object WatchPainter {
    /** Watch screens are 384 to 480 px wide; a wrong number from the other side makes no huge picture. */
    private val SIZES = 200..600

    fun picture(art: Art, px: Int): Bitmap {
        val w = px.coerceIn(SIZES).toFloat()
        val out = Bitmap.createBitmap(w.toInt(), w.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG or Paint.ANTI_ALIAS_FLAG)
        c.drawColor(art.palette.base or (0xFF shl 24))
        val side = w * WatchLook.COVER
        val l = (w - side) / 2
        val t = w * WatchLook.COVER_TOP
        art.sheet?.let { s ->
            val k = side / s.cell
            val m = s.margin * k
            c.drawBitmap(s.bitmap, null, RectF(l - m, t - m, l + side + m, t + side + m), p)
        }
        // (the cover itself, its middle square, crisp over the sheet's own small one)
        val b = art.cover
        val q = minOf(b.width, b.height)
        val from = android.graphics.Rect((b.width - q) / 2, (b.height - q) / 2, (b.width + q) / 2, (b.height + q) / 2)
        val small = if (q > side * 2) Bitmap.createScaledBitmap(Bitmap.createBitmap(b, from.left, from.top, q, q), max(1, side.toInt()), max(1, side.toInt()), true) else null
        if (small != null) c.drawBitmap(small, null, RectF(l, t, l + side, t + side), p) else c.drawBitmap(b, from, RectF(l, t, l + side, t + side), p)
        return out
    }

    /** [picture] as a JPEG that fits one message. */
    fun jpeg(art: Art, px: Int): ByteArray {
        val b = picture(art, px)
        var q = 88
        while (true) {
            val o = ByteArrayOutputStream()
            b.compress(Bitmap.CompressFormat.JPEG, q, o)
            if (o.size() < WatchWire.MAX_BYTES || q <= 40) { b.recycle(); return o.toByteArray() }
            q -= 12
        }
    }

    /** A row's picture: the middle square of [b], small. */
    fun thumb(b: Bitmap): ByteArray {
        val q = minOf(b.width, b.height)
        val s = Bitmap.createScaledBitmap(Bitmap.createBitmap(b, (b.width - q) / 2, (b.height - q) / 2, q, q), THUMB, THUMB, true)
        return ByteArrayOutputStream().also { s.compress(Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray()
    }
    /** 40 dp and a little on the sharpest watch screens. */
    const val THUMB = 96
}
