package com.oneuibook.siren.next.widget

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.widget.RemoteViews
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.Glyphs

/**
 * How the card widget looks (user 12-13, from the user's own picture: "이거 베이스에 버튼 다 사이렌걸로 바꾸고 다음재생,
 * 가사버튼 추가"): the dimmed cover behind everything, the cover, title and artist in the middle, the player's own
 * glyphs in one row (lyrics, ⏮ ▶/⏸ ⏭, 이어서 재생; no circle behind ▶, as on the plateau) and the times in the lower
 * corners. Everything a RemoteViews cannot draw itself (the glyphs, the cover's corners, the backdrop) is a bitmap
 * made here, from the same [Glyphs] the player draws. No player, no app state: values in, views out.
 */
object CardLook {
    /** Glyph sizes, dp: ▶/⏸, ⏮ ⏭, and the two at the ends. */
    const val TOGGLE_DP = 34f
    const val SKIP_DP = 28f
    const val SIDE_DP = 23f
    const val INK = 0xFFFFFFFF.toInt()
    /** The two at the ends are a little quieter than the transport. */
    const val INK_SIDE = 0xD9FFFFFF.toInt()
    /** The cover on the card, at most this many pixels a side; its corners as a share of its side. */
    const val COVER_PX = 256
    const val COVER_CORNER = 0.055f
    /** The backdrop: the cover's middle, this much larger than the card. */
    const val BACK_PX = 192
    const val BACK_ZOOM = 1.75f
    /** How much of the cover shows through the card's own dark surface. */
    const val BACK_SHOW = 0.13f
    const val BASE = 0xFF24272A.toInt()

    /** What a tap does: each null leaves that part alone (a picture for the launcher's list has none). */
    class Taps(val open: PendingIntent?, val lyrics: PendingIntent?, val previous: PendingIntent?, val toggle: PendingIntent?,
               val next: PendingIntent?, val queue: PendingIntent?)

    fun glyph(g: Glyph, px: Int, color: Int): Bitmap {
        val b = Bitmap.createBitmap(maxOf(1, px), maxOf(1, px), Bitmap.Config.ARGB_8888)
        Glyphs.draw(Canvas(b), g, b.width / 2f, b.height / 2f, b.width.toFloat(), color)
        return b
    }

    /** [src] at most [COVER_PX] a side, its corners rounded. */
    fun cover(src: Bitmap): Bitmap {
        val side = minOf(COVER_PX, maxOf(src.width, src.height)).coerceAtLeast(1)
        val k = side.toFloat() / maxOf(src.width, src.height)
        val w = maxOf(1, (src.width * k).toInt()); val h = maxOf(1, (src.height * k).toInt())
        val scaled = if (w == src.width && h == src.height) src else Bitmap.createScaledBitmap(src, w, h, true)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        val r = minOf(w, h) * COVER_CORNER
        Canvas(out).drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, p)
        return out
    }

    /** The card's backdrop for [src]: its middle, enlarged and soft, mostly under the card's dark surface. */
    fun backdrop(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(BACK_PX, BACK_PX, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(BASE)
        val side = minOf(src.width, src.height) / BACK_ZOOM
        val l = (src.width - side) / 2f; val t = (src.height - side) / 2f
        val from = android.graphics.Rect(l.toInt(), t.toInt(), (l + side).toInt(), (t + side).toInt())
        val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (BACK_SHOW * 255).toInt() }
        c.drawBitmap(src, from, RectF(0f, 0f, BACK_PX.toFloat(), BACK_PX.toFloat()), p)
        return out
    }

    /** "02:03", "1:02:03": as the elapsed time beside it is written. */
    fun time(ms: Long): String = android.text.format.DateUtils.formatElapsedTime(ms.coerceAtLeast(0) / 1000)

    /**
     * The card for [w] at [positionMs] ([nowMs]: the elapsed-realtime clock now; the elapsed time runs by itself while
     * it plays). [art] null: no cover, the card's plain surface.
     */
    fun views(c: Context, w: WidgetSnapshot, art: Bitmap?, positionMs: Long, durationMs: Long, nowMs: Long, taps: Taps?): RemoteViews {
        val d = c.resources.displayMetrics.density
        val v = RemoteViews(c.packageName, R.layout.widget_now_playing_card)
        if (w.hasSong) {
            v.setTextViewText(R.id.widget_card_title, w.title)
            v.setTextViewText(R.id.widget_card_artist, w.artist)
        } else {
            v.setTextViewText(R.id.widget_card_title, c.getString(R.string.widget_nothing_playing))
            v.setTextViewText(R.id.widget_card_artist, c.getString(R.string.widget_open_app))
        }
        if (art != null) {
            v.setImageViewBitmap(R.id.widget_card_art, cover(art))
            v.setImageViewBitmap(R.id.widget_card_back, backdrop(art))
        } else {
            v.setImageViewResource(R.id.widget_card_art, R.drawable.widget_card_art_default)
            v.setImageViewResource(R.id.widget_card_back, android.R.color.transparent)
        }
        v.setImageViewBitmap(R.id.widget_card_lyrics, glyph(Glyph.LYRICS, (SIDE_DP * d).toInt(), INK_SIDE))
        v.setImageViewBitmap(R.id.widget_card_prev, glyph(Glyph.PREV, (SKIP_DP * d).toInt(), INK))
        v.setImageViewBitmap(R.id.widget_card_toggle, glyph(if (w.playing) Glyph.PAUSE else Glyph.PLAY, (TOGGLE_DP * d).toInt(), INK))
        v.setImageViewBitmap(R.id.widget_card_next, glyph(Glyph.NEXT, (SKIP_DP * d).toInt(), INK))
        v.setImageViewBitmap(R.id.widget_card_queue, glyph(Glyph.LIST, (SIDE_DP * d).toInt(), INK_SIDE))
        v.setContentDescription(R.id.widget_card_toggle, c.getString(if (w.playing) R.string.widget_pause else R.string.widget_play))
        // (no song: no times at all)
        v.setViewVisibility(R.id.widget_card_elapsed, if (w.hasSong) android.view.View.VISIBLE else android.view.View.INVISIBLE)
        v.setChronometer(R.id.widget_card_elapsed, nowMs - positionMs.coerceAtLeast(0), null, w.hasSong && w.playing)
        v.setTextViewText(R.id.widget_card_total, if (w.hasSong && durationMs > 0) time(durationMs) else "")
        if (taps != null) {
            taps.open?.let { v.setOnClickPendingIntent(R.id.widget_card_open, it) }
            taps.lyrics?.let { v.setOnClickPendingIntent(R.id.widget_card_lyrics, it) }
            taps.previous?.let { v.setOnClickPendingIntent(R.id.widget_card_prev, it) }
            taps.toggle?.let { v.setOnClickPendingIntent(R.id.widget_card_toggle, it) }
            taps.next?.let { v.setOnClickPendingIntent(R.id.widget_card_next, it) }
            taps.queue?.let { v.setOnClickPendingIntent(R.id.widget_card_queue, it) }
        }
        return v
    }
}
