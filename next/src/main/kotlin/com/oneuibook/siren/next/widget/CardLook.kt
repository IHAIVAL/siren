package com.oneuibook.siren.next.widget

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.View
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
 *
 * The two buttons at the ends turn the card itself (user 12-13 18:04 KST "위젯에서 가사랑 재생중이 나오는거야": they do
 * not open the app): the cover's place shows the lyrics, the line sung now first ([Body.Lyrics]), or the songs that
 * come next ([Body.Queue]); the same button again turns it back to the cover.
 */
object CardLook {
    /** Glyph sizes, dp: ▶/⏸, ⏮ ⏭, and the two at the ends. */
    const val TOGGLE_DP = 34f
    const val SKIP_DP = 28f
    const val SIDE_DP = 23f
    const val INK = 0xFFFFFFFF.toInt()
    /** The two at the ends: quieter than the transport; white and a little larger while their face shows (the plateau's on / off). */
    const val INK_SIDE = 0xB3FFFFFF.toInt()
    const val SIDE_ON_SCALE = 1.12f
    /**
     * The lyrics face: the line sung now is the size set ([CardLyricSize], user 12-13 "가사크기 조절좀"; it was a fixed
     * 17), and its Korean line, the lines after it and theirs, and the gap between lines are these parts of it (at 17:
     * 13, 14, 12 and 7, as they were).
     */
    const val LYRIC_NOW_TRANS = 0.76f
    const val LYRIC_NEXT = 0.82f
    const val LYRIC_NEXT_TRANS = 0.70f
    const val LYRIC_GAP = 0.41f
    fun part(size: Int, of: Float) = Math.round(size * of)
    const val INK_LYRIC_TRANS = 0xD9FFFFFF.toInt()
    const val INK_LYRIC_NEXT = 0x8CFFFFFF.toInt()
    const val INK_LYRIC_NEXT_TRANS = 0x66FFFFFF
    /** How many lines the lyrics face is given from the one sung now (the view cuts what does not fit). */
    const val LYRIC_LINES = 8
    /** How many rows the list is given at most (songs that come next; lines of lyrics with no timing). */
    const val QUEUE_ROWS = 30
    const val PLAIN_LINES = 200
    /** The cover on the card, at most this many pixels a side; its corners as a share of its side. */
    const val COVER_PX = 256
    const val COVER_CORNER = 0.055f
    /** The backdrop: the cover's middle, this much larger than the card. */
    const val BACK_PX = 192
    const val BACK_ZOOM = 1.75f
    /** How much of the cover shows through the card's own dark surface. */
    const val BACK_SHOW = 0.13f
    const val BASE = 0xFF24272A.toInt()

    /**
     * What a tap does: each null leaves that part alone (a picture for the launcher's list has none). [open]: the cover
     * or the small song row; [lyrics], [queue]: the two buttons (they turn the card); [lyricsOpen], [queueOpen]: the
     * lyrics shown and the list's label (the app's own page of it); [row]: a song of the list, its place filled in
     * ([EXTRA_ROW]).
     */
    class Taps(val open: PendingIntent?, val lyrics: PendingIntent?, val previous: PendingIntent?, val toggle: PendingIntent?,
               val next: PendingIntent?, val queue: PendingIntent?, val lyricsOpen: PendingIntent? = null,
               val queueOpen: PendingIntent? = null, val row: PendingIntent? = null)

    const val EXTRA_ROW = "com.oneuibook.siren.next.widget.ROW"

    /** A line of lyrics as the card shows it: the line and its Korean line. */
    data class LyricLine(val text: String, val trans: String? = null)

    /** A song that comes next. */
    data class QueueRow(val title: String, val artist: String)

    /** What the card shows above its buttons. */
    sealed interface Body {
        /** The cover, the title and the artist (the user's picture). */
        data object Cover : Body

        /**
         * The lyrics. [synced]: [lines] from the one sung now ([at]; −1 before the first) follow the song, [flip]
         * naming which of the two text views shows them (the other one comes in over it at the next line); not
         * synced: all of [lines] in a list the user scrolls. [note]: said in their place when there are none.
         */
        data class Lyrics(val lines: List<LyricLine>, val at: Int, val synced: Boolean, val flip: Int = 0, val note: String = "",
            val size: Int = CardLyricSize.DEFAULT) : Body

        /** The songs that come next under [label]; [note] when there are none. */
        data class Queue(val label: String, val rows: List<QueueRow>, val note: String) : Body
    }

    /**
     * [g] as a bitmap. Main thread only, as everything that draws a glyph: [Glyphs] draws with one paint and path of
     * its own, the player's (a card drawn on another thread while the player draws its buttons spoils both).
     */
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
        val fit = if (w == src.width && h == src.height) src else Bitmap.createScaledBitmap(src, w, h, true)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(fit, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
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

    /** The bar widget's glyphs, dp: ▶/⏸ and ⏮ ⏭. */
    const val BAR_TOGGLE_DP = 28f
    const val BAR_SKIP_DP = 23f

    /**
     * The bar widget (4 x 1) in the card's look (user card 12-13 "같은 모양으로 바꾸기"): the same surface, dimmed
     * cover and glyphs; the cover, title and artist, then ⏮ ▶/⏸ ⏭. [taps]: open, previous, toggle and next are used.
     */
    fun bar(c: Context, w: WidgetSnapshot, art: Bitmap?, taps: Taps?): RemoteViews {
        val d = c.resources.displayMetrics.density
        val v = RemoteViews(c.packageName, R.layout.widget_now_playing)
        if (w.hasSong) {
            v.setTextViewText(R.id.widget_title, w.title)
            v.setTextViewText(R.id.widget_artist, w.artist)
        } else {
            v.setTextViewText(R.id.widget_title, c.getString(R.string.widget_nothing_playing))
            v.setTextViewText(R.id.widget_artist, c.getString(R.string.widget_open_app))
        }
        if (art != null) {
            v.setImageViewBitmap(R.id.widget_art, cover(art))
            v.setImageViewBitmap(R.id.widget_back, backdrop(art))
        } else {
            v.setImageViewResource(R.id.widget_art, R.drawable.widget_card_art_default)
            v.setImageViewResource(R.id.widget_back, android.R.color.transparent)
        }
        v.setImageViewBitmap(R.id.widget_prev, glyph(Glyph.PREV, (BAR_SKIP_DP * d).toInt(), INK))
        v.setImageViewBitmap(R.id.widget_toggle, glyph(if (w.playing) Glyph.PAUSE else Glyph.PLAY, (BAR_TOGGLE_DP * d).toInt(), INK))
        v.setImageViewBitmap(R.id.widget_next, glyph(Glyph.NEXT, (BAR_SKIP_DP * d).toInt(), INK))
        v.setContentDescription(R.id.widget_toggle, c.getString(if (w.playing) R.string.widget_pause else R.string.widget_play))
        if (taps != null) {
            taps.open?.let { v.setOnClickPendingIntent(R.id.widget_open, it) }
            taps.previous?.let { v.setOnClickPendingIntent(R.id.widget_prev, it) }
            taps.toggle?.let { v.setOnClickPendingIntent(R.id.widget_toggle, it) }
            taps.next?.let { v.setOnClickPendingIntent(R.id.widget_next, it) }
        }
        return v
    }

    /** "02:03", "1:02:03": as the elapsed time beside it is written. */
    fun time(ms: Long): String = android.text.format.DateUtils.formatElapsedTime(ms.coerceAtLeast(0) / 1000)

    /**
     * The lyrics face's text: the line sung now ([at]) large and white with its Korean line under it, then the lines
     * after it, smaller and dim, each with its own. Before the first line ([at] −1) all are dim. Spans a RemoteViews
     * can carry (size, colour, bold). [size]: the line sung now, in dp ([CardLyricSize.dp]).
     */
    fun lyricText(lines: List<LyricLine>, at: Int, size: Int = CardLyricSize.DEFAULT): CharSequence {
        val out = SpannableStringBuilder()
        fun put(t: String, dp: Int, ink: Int, bold: Boolean) {
            val from = out.length
            out.append(t)
            out.setSpan(AbsoluteSizeSpan(dp, true), from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            out.setSpan(ForegroundColorSpan(ink), from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (bold) out.setSpan(StyleSpan(android.graphics.Typeface.BOLD), from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val first = at.coerceAtLeast(0)
        for (i in first until minOf(lines.size, first + LYRIC_LINES)) {
            val l = lines[i]
            val now = i == at
            if (out.isNotEmpty()) { out.append("\n"); put("\n", part(size, LYRIC_GAP), 0, false) }
            put(l.text, if (now) size else part(size, LYRIC_NEXT), if (now) INK else INK_LYRIC_NEXT, now)
            if (!l.trans.isNullOrBlank()) {
                out.append("\n")
                put(l.trans, part(size, if (now) LYRIC_NOW_TRANS else LYRIC_NEXT_TRANS), if (now) INK_LYRIC_TRANS else INK_LYRIC_NEXT_TRANS, false)
            }
        }
        return out
    }

    private fun flipText(flip: Int) = if (flip % 2 == 0) R.id.widget_card_lyric_a else R.id.widget_card_lyric_b

    /**
     * Only the next line of the lyrics face, for a card that already shows it: the text goes into the view that is
     * not showing and that one comes in ([Body.Lyrics.flip] is the new one). Nothing else is sent again.
     */
    fun lyricStep(c: Context, b: Body.Lyrics): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_now_playing_card_panel)
        v.setTextViewText(flipText(b.flip), lyricText(b.lines, b.at, b.size))
        v.setDisplayedChild(R.id.widget_card_lyric_flip, b.flip % 2)
        return v
    }

    private fun row(c: Context, title: CharSequence, sub: String?): RemoteViews {
        val r = RemoteViews(c.packageName, R.layout.widget_card_row)
        r.setTextViewText(R.id.widget_card_row_title, title)
        r.setTextViewText(R.id.widget_card_row_sub, sub.orEmpty())
        r.setViewVisibility(R.id.widget_card_row_sub, if (sub.isNullOrBlank()) View.GONE else View.VISIBLE)
        return r
    }

    /** What is above the buttons on the lyrics and queue faces. */
    private fun panel(c: Context, v: RemoteViews, b: Body, taps: Taps?) {
        var text = false; var list = false; var note = ""
        var label = ""
        when (b) {
            is Body.Lyrics -> when {
                b.lines.isEmpty() -> note = b.note
                b.synced -> {
                    text = true
                    v.setTextViewText(flipText(b.flip), lyricText(b.lines, b.at, b.size))
                    v.setDisplayedChild(R.id.widget_card_lyric_flip, b.flip % 2)
                    taps?.lyricsOpen?.let { v.setOnClickPendingIntent(R.id.widget_card_lyric_flip, it) }
                }
                else -> {
                    list = true
                    val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
                    // (lyrics with no timing: every line the size of a line not sung yet)
                    b.lines.take(PLAIN_LINES).forEachIndexed { i, l ->
                        val r = row(c, l.text, l.trans)
                        r.setTextViewTextSize(R.id.widget_card_row_title, android.util.TypedValue.COMPLEX_UNIT_DIP, part(b.size, LYRIC_NEXT).toFloat())
                        r.setTextViewTextSize(R.id.widget_card_row_sub, android.util.TypedValue.COMPLEX_UNIT_DIP, part(b.size, LYRIC_NEXT_TRANS).toFloat())
                        items.addItem(i.toLong(), r)
                    }
                    v.setRemoteAdapter(R.id.widget_card_list, items.build())
                }
            }
            is Body.Queue -> {
                label = b.label
                if (b.rows.isEmpty()) note = b.note else {
                    list = true
                    val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(false).setViewTypeCount(1)
                    b.rows.take(QUEUE_ROWS).forEachIndexed { i, q ->
                        val r = row(c, q.title, q.artist)
                        r.setOnClickFillInIntent(R.id.widget_card_row, android.content.Intent().putExtra(EXTRA_ROW, i))
                        items.addItem(i.toLong(), r)
                    }
                    v.setRemoteAdapter(R.id.widget_card_list, items.build())
                    taps?.row?.let { v.setPendingIntentTemplate(R.id.widget_card_list, it) }
                }
            }
            Body.Cover -> {}
        }
        v.setViewVisibility(R.id.widget_card_lyric_flip, if (text) View.VISIBLE else View.GONE)
        v.setViewVisibility(R.id.widget_card_list, if (list) View.VISIBLE else View.GONE)
        v.setViewVisibility(R.id.widget_card_empty, if (!text && !list) View.VISIBLE else View.GONE)
        v.setTextViewText(R.id.widget_card_empty, note)
        v.setViewVisibility(R.id.widget_card_label, if (label.isEmpty()) View.GONE else View.VISIBLE)
        v.setTextViewText(R.id.widget_card_label, label)
        if (label.isNotEmpty()) taps?.queueOpen?.let { v.setOnClickPendingIntent(R.id.widget_card_label, it) }
    }

    /**
     * The card for [w] at [positionMs] ([nowMs]: the elapsed-realtime clock now; the elapsed time runs by itself while
     * it plays), showing [body] above its buttons. [art] null: no cover, the card's plain surface.
     */
    fun views(c: Context, w: WidgetSnapshot, art: Bitmap?, positionMs: Long, durationMs: Long, nowMs: Long, taps: Taps?, body: Body = Body.Cover): RemoteViews {
        val d = c.resources.displayMetrics.density
        val v = RemoteViews(c.packageName, if (body is Body.Cover) R.layout.widget_now_playing_card else R.layout.widget_now_playing_card_panel)
        if (body !is Body.Cover) panel(c, v, body, taps)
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
        fun side(on: Boolean, g: Glyph) = glyph(g, (SIDE_DP * d * (if (on) SIDE_ON_SCALE else 1f)).toInt(), if (on) INK else INK_SIDE)
        v.setImageViewBitmap(R.id.widget_card_lyrics, side(body is Body.Lyrics, Glyph.LYRICS))
        v.setImageViewBitmap(R.id.widget_card_prev, glyph(Glyph.PREV, (SKIP_DP * d).toInt(), INK))
        v.setImageViewBitmap(R.id.widget_card_toggle, glyph(if (w.playing) Glyph.PAUSE else Glyph.PLAY, (TOGGLE_DP * d).toInt(), INK))
        v.setImageViewBitmap(R.id.widget_card_next, glyph(Glyph.NEXT, (SKIP_DP * d).toInt(), INK))
        v.setImageViewBitmap(R.id.widget_card_queue, side(body is Body.Queue, Glyph.LIST))
        v.setContentDescription(R.id.widget_card_toggle, c.getString(if (w.playing) R.string.widget_pause else R.string.widget_play))
        // (no song: no times at all)
        v.setViewVisibility(R.id.widget_card_elapsed, if (w.hasSong) View.VISIBLE else View.INVISIBLE)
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
