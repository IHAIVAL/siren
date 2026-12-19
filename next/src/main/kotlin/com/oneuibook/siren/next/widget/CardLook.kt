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
import androidx.compose.ui.graphics.toArgb
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.Glyphs

/**
 * How the card widget looks (user 12-13, from the user's own picture: "이거 베이스에 버튼 다 사이렌걸로 바꾸고 다음재생,
 * 가사버튼 추가"): the dimmed cover behind everything, the cover, title and artist in the middle, the player's own
 * glyphs in one row (lyrics, ⏮ ▶/⏸ ⏭, 이어서 재생; no circle behind ▶, as on the plateau), and the time left at the
 * end of the artist's line (the place in the song is the surface's fill). Everything a RemoteViews cannot draw itself (the glyphs, the cover's corners, the backdrop) is a bitmap
 * made here, from the same [Glyphs] the player draws. No player, no app state: values in, views out.
 *
 * The two buttons at the ends turn the card itself (user 12-13 18:04 KST "위젯에서 가사랑 재생중이 나오는거야": they do
 * not open the app): the cover's place shows the lyrics ([Body.Lyrics]) or the songs that come next ([Body.Queue]);
 * the same button again turns it back to the cover.
 *
 * (user 12-13 20:30–20:33 KST, on the 폴드 울트라: "가사크기 조절좀", a recording of the faces cutting over with "전환
 * 애니메이션도", "가사 띄웅때도 스크롤 되게") The lyrics are a list the user scrolls, all of the song's lines with the one
 * sung now large and white, and the list follows the song; every face is in ONE layout, so the launcher keeps the
 * views and a face fades in after the other ([Shown], [show]).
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
    /** How many rows a list is given at most: songs that come next, lines of lyrics. */
    const val QUEUE_ROWS = 30
    const val LYRIC_ROWS = 300
    const val LYRIC_SIDE_DP = 6
    /**
     * What of the card's height is not the lyrics, dp (the small song row and the buttons with their gaps), and a
     * line's height for its size: how many lines the lyrics have room for is worked out from these ([ahead]).
     */
    const val PANEL_CHROME_DP = 130
    const val LINE_HEIGHT = 1.33f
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
     * What a tap does: each null leaves that part alone (a picture for the launcher's list has none). [open]: the cover,
     * or the small song row over the list; [lyrics], [queue]: the two buttons (they turn the card); [lyricsOpen],
     * [queueOpen]: the small song row over the lyrics and the list's label (the app's own page of it; the lyric lines
     * themselves take no tap, they are scrolled); [row]: a song of the list, its place filled in ([EXTRA_ROW]).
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
         * The lyrics: all of [lines] in a list the user scrolls. [synced]: the one sung now ([at]; −1 before the
         * first) is large and white and the list follows it; not synced: [at] −1, all alike. [note]: said in their
         * place when there are none. [size]: the line sung now, dp ([CardLyricSize.dp]).
         */
        data class Lyrics(val lines: List<LyricLine>, val at: Int, val synced: Boolean, val note: String = "",
            val size: Int = CardLyricSize.DEFAULT) : Body

        /** The songs that come next under [label]; [note] when there are none. */
        data class Queue(val label: String, val rows: List<QueueRow>, val note: String) : Body
    }

    /**
     * Which of the layout's children a body shows: [face] of widget_card_faces (the cover, the panel) and, on the
     * panel, [part] of widget_card_parts (the lyrics, the songs that come next, a note).
     */
    data class Shown(val face: Int, val part: Int)

    const val FACE_COVER = 0
    const val FACE_PANEL = 1
    const val PART_LYRICS = 0
    const val PART_QUEUE = 1
    const val PART_NOTE = 2

    fun shown(b: Body): Shown = when (b) {
        Body.Cover -> Shown(FACE_COVER, -1)
        is Body.Lyrics -> Shown(FACE_PANEL, if (b.lines.isEmpty()) PART_NOTE else PART_LYRICS)
        is Body.Queue -> Shown(FACE_PANEL, if (b.rows.isEmpty()) PART_NOTE else PART_QUEUE)
    }

    /**
     * [g] as a bitmap. Main thread only, as everything that draws a glyph: [Glyphs] draws with one paint and path of
     * its own, the player's (a card drawn on another thread while the player draws its buttons spoils both).
     */
    fun glyph(g: Glyph, px: Int, color: Int): Bitmap = keep(listOf("glyph", g, px, color)) {
        val b = Bitmap.createBitmap(maxOf(1, px), maxOf(1, px), Bitmap.Config.ARGB_8888)
        Glyphs.draw(Canvas(b), g, b.width / 2f, b.height / 2f, b.width.toFloat(), color)
        b
    }

    /**
     * The pictures drawn for the widgets, kept a while (plan 10.4 가, 12-20): each update is now a whole drawing with a
     * look for every size ([WidgetShape.KEYS]), sent every 1–5 s while a song plays. One picture object serves every
     * look that has it (a RemoteViews carries each bitmap object once) and is not drawn again for the next update.
     * Keyed by what it is drawn from (a cover by its object). Main thread, as [glyph].
     */
    private const val KEPT = 48
    private val kept = object : LinkedHashMap<Any, Bitmap>(KEPT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Any, Bitmap>?): Boolean = size > KEPT
    }

    private fun keep(key: Any, make: () -> Bitmap): Bitmap =
        synchronized(kept) { kept[key] } ?: make().also { b -> synchronized(kept) { kept[key] = b } }

    /**
     * A button's backing (plan H, 12-19): behind the glyph a squircle ([WidgetStyle.Backing] shape 1) or a circle (2) of
     * the glyph's own colour at [BACKING_SHOW], [BACKING_SCALE] the glyph's size; 0: the glyph alone ([glyph], the
     * plateau's rule).
     */
    const val BACKING_SCALE = 1.38f
    const val BACKING_SHOW = 0.18f

    fun glyph(g: Glyph, px: Int, color: Int, backing: Int): Bitmap =
        if (backing == 0) glyph(g, px, color) else keep(listOf("glyph", g, px, color, backing)) { backed(g, px, color, backing) }

    private fun backed(g: Glyph, px: Int, color: Int, backing: Int): Bitmap {
        val side = maxOf(1, (px * BACKING_SCALE).toInt())
        val b = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = (color and 0xFFFFFF) or (Math.round(BACKING_SHOW * 255) shl 24) }
        if (backing == 2) cv.drawCircle(side / 2f, side / 2f, side / 2f, p) else cv.drawPath(squircle(0f, 0f, side.toFloat(), side.toFloat()), p)
        Glyphs.draw(cv, g, side / 2f, side / 2f, px.toFloat(), color)
        return b
    }

    /** A squircle (superellipse, |x|^4 + |y|^4 = 1, the app's own shape for covers and buttons) filling the box. */
    fun squircle(l: Float, t: Float, r: Float, b: Float): android.graphics.Path {
        val path = android.graphics.Path()
        val cx = (l + r) / 2f; val cy = (t + b) / 2f; val a = (r - l) / 2f; val h = (b - t) / 2f
        val n = 64
        for (i in 0..n) {
            val th = 2 * Math.PI * i / n
            val c = Math.cos(th); val s = Math.sin(th)
            val x = cx + a * Math.signum(c) * Math.pow(Math.abs(c), 0.5)
            val y = cy + h * Math.signum(s) * Math.pow(Math.abs(s), 0.5)
            if (i == 0) path.moveTo(x.toFloat(), y.toFloat()) else path.lineTo(x.toFloat(), y.toFloat())
        }
        path.close()
        return path
    }

    /** The record (plan H): the black disc, its grooves' light, and the label (the cover) this part of its width. */
    const val RECORD_LABEL = 0.52f
    const val RECORD_DISC = 0xFF111214.toInt()

    /**
     * [src] as [shape] has it (plan H, 12-19): rounded as before ([cover]); a squircle, a circle; or a record, the black
     * disc with the cover as its label (it does not turn: a widget would have to be sent a picture every moment). All
     * but the rounded one are square, the cover's middle.
     */
    fun cover(src: Bitmap, shape: WidgetStyle.CoverShape): Bitmap =
        if (shape == WidgetStyle.CoverShape.ROUNDED) cover(src) else keep(listOf("cover", src, shape)) { shaped(src, shape) }

    private fun shaped(src: Bitmap, shape: WidgetStyle.CoverShape): Bitmap {
        val side = minOf(COVER_PX, maxOf(src.width, src.height)).coerceAtLeast(1)
        val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        // (the cover's middle square, at [into]'s size)
        fun paint(into: RectF) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            val m = minOf(src.width, src.height).toFloat()
            val sh = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val k = into.width() / m
            sh.setLocalMatrix(android.graphics.Matrix().apply {
                setTranslate(-(src.width - m) / 2f, -(src.height - m) / 2f); postScale(k, k); postTranslate(into.left, into.top)
            })
            shader = sh
        }
        val all = RectF(0f, 0f, side.toFloat(), side.toFloat())
        val r = side / 2f
        when (shape) {
            WidgetStyle.CoverShape.SQUIRCLE -> cv.drawPath(squircle(0f, 0f, side.toFloat(), side.toFloat()), paint(all))
            WidgetStyle.CoverShape.CIRCLE -> cv.drawCircle(r, r, r, paint(all))
            WidgetStyle.CoverShape.RECORD -> {
                cv.drawCircle(r, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = RECORD_DISC })
                // (the grooves: faint rings between the edge and the label, and a sheen across them)
                val groove = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(1f, side / 256f); color = 0x1FFFFFFF }
                var g = r * 0.94f
                while (g > r * RECORD_LABEL + side * 0.02f) { cv.drawCircle(r, r, g, groove); g -= side * 0.035f }
                val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.SweepGradient(r, r, intArrayOf(0x00FFFFFF, 0x14FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x14FFFFFF, 0x00FFFFFF),
                        floatArrayOf(0f, 0.12f, 0.25f, 0.5f, 0.62f, 0.75f))
                }
                cv.drawCircle(r, r, r, sheen)
                val lr = r * RECORD_LABEL
                cv.drawCircle(r, r, lr, paint(RectF(r - lr, r - lr, r + lr, r + lr)))
                // (the hole: the widget's surface shows through)
                cv.drawCircle(r, r, side * 0.022f, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) })
            }
            WidgetStyle.CoverShape.ROUNDED -> {}
        }
        return out
    }

    /** [src] at most [COVER_PX] a side, its corners rounded. */
    fun cover(src: Bitmap): Bitmap = keep(listOf("cover", src)) { rounded(src) }

    private fun rounded(src: Bitmap): Bitmap {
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
    fun backdrop(src: Bitmap): Bitmap = keep(listOf("back", src)) { dimmed(src) }

    private fun dimmed(src: Bitmap): Bitmap {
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

    /**
     * The backdrop for [look] (plan G): the look before 12-19 as [backdrop]; else only the cover's middle at
     * [WidgetLook.coverShow] of [WidgetLook.alpha] on nothing, over the widget's own surface ([dress]); null when no cover
     * shows through.
     */
    fun backdrop(src: Bitmap, look: WidgetLook): Bitmap? {
        if (look == WidgetLook.DEFAULT) return backdrop(src)
        val show = look.coverShow * look.alpha
        if (show <= 0f) return null
        return keep(listOf("back", src, show)) { faint(src, show) }
    }

    private fun faint(src: Bitmap, show: Float): Bitmap {
        val out = Bitmap.createBitmap(BACK_PX, BACK_PX, Bitmap.Config.ARGB_8888)
        val side = minOf(src.width, src.height) / BACK_ZOOM
        val l = (src.width - side) / 2f; val t = (src.height - side) / 2f
        val from = android.graphics.Rect(l.toInt(), t.toInt(), (l + side).toInt(), (t + side).toInt())
        Canvas(out).drawBitmap(src, from, RectF(0f, 0f, BACK_PX.toFloat(), BACK_PX.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (show * 255).toInt() })
        return out
    }

    private fun back(v: RemoteViews, id: Int, art: Bitmap?, look: WidgetLook) {
        val b = art?.let { backdrop(it, look) }
        if (b != null) v.setImageViewBitmap(id, b) else v.setImageViewResource(id, android.R.color.transparent)
    }

    /**
     * The widget's surface and words in [look]'s colours (plan G): the surface's colour and how much of it shows (the
     * frame drawable's tint), and the ink of each text ([text]: the main words, [dim], [faint]). Said in every drawing,
     * the look before 12-19 too, so a look changed back is drawn back (a launcher keeps a widget's views and applies a new
     * drawing of the same layout over them). Only values, safe to be said again.
     */
    private fun dress(c: Context, v: RemoteViews, look: WidgetLook, text: IntArray, dim: IntArray, faint: IntArray = IntArray(0)) {
        frame(c, v, look)
        val a = Math.round(look.alpha * 255).coerceIn(0, 255)
        v.setColorStateList(android.R.id.background, "setBackgroundTintList",
            android.content.res.ColorStateList.valueOf((look.surface and 0xFFFFFF) or (a shl 24)))
        for (id in text) v.setTextColor(id, look.ink.text)
        for (id in dim) v.setTextColor(id, look.ink.dim)
        for (id in faint) v.setTextColor(id, look.ink.faint)
    }

    /** The square frame's way in from the widget's edge, dp (@dimen/widget_frame_inset). */
    const val FRAME_INSET_DP = 6

    /**
     * The widget's outline (plan H, 12-19): the launcher's own corner (as before), a larger corner, or square a little
     * inside the widget. The frame's drawable is the root's background, which the root clips everything to (the dimmed
     * cover, the played part's fill), so nothing is drawn outside it. Said in every drawing, the padding too, so a frame
     * changed back is drawn back; only values.
     */
    private fun frame(c: Context, v: RemoteViews, look: WidgetLook) {
        v.setInt(android.R.id.background, "setBackgroundResource", when (look.style.frame) {
            WidgetStyle.Frame.DEFAULT -> R.drawable.widget_card_bg
            WidgetStyle.Frame.SQUIRCLE -> R.drawable.widget_frame_squircle
            WidgetStyle.Frame.SQUARE -> R.drawable.widget_frame_square
        })
        val p = if (look.style.frame == WidgetStyle.Frame.SQUARE) Math.round(FRAME_INSET_DP * c.resources.displayMetrics.density) else 0
        v.setViewPadding(android.R.id.background, p, p, p, p)
    }

    /** The bar widget's glyphs, dp: ▶/⏸ and ⏮ ⏭. */
    const val BAR_TOGGLE_DP = 28f
    const val BAR_SKIP_DP = 23f

    /**
     * The bar widget (4 x 1) in the card's look (user card 12-13 "같은 모양으로 바꾸기"): the same surface, dimmed
     * cover and glyphs; the cover, title and artist, then ⏮ ▶/⏸ ⏭. [taps]: open, previous, toggle and next are used.
     */
    fun bar(c: Context, w: WidgetSnapshot, art: Bitmap?, taps: Taps?, positionMs: Long = w.positionMs, look: WidgetLook = WidgetLook.DEFAULT): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_now_playing)
        barRow(c, v, w, art, taps, positionMs, look, BAR_TOGGLE_DP, BAR_SKIP_DP)
        return v
    }

    /**
     * The bar's parts, in the bar and in the cover-left look (the same ids): the dimmed cover behind, the cover, title,
     * the source's mark and the artist, ⏮ ▶/⏸ ⏭ ([toggleDp], [skipDp]) and the played part.
     */
    private fun barRow(c: Context, v: RemoteViews, w: WidgetSnapshot, art: Bitmap?, taps: Taps?, positionMs: Long, look: WidgetLook,
                       toggleDp: Float, skipDp: Float) {
        val d = c.resources.displayMetrics.density
        val ink = look.ink.text
        dress(c, v, look, intArrayOf(R.id.widget_title), intArrayOf(R.id.widget_artist))
        if (w.hasSong) {
            v.setTextViewText(R.id.widget_title, w.title)
            v.setTextViewText(R.id.widget_artist, w.artist)
        } else {
            v.setTextViewText(R.id.widget_title, c.getString(R.string.widget_nothing_playing))
            v.setTextViewText(R.id.widget_artist, c.getString(R.string.widget_open_app))
        }
        if (art != null) v.setImageViewBitmap(R.id.widget_art, cover(art, look.style.cover)) else v.setImageViewResource(R.id.widget_art, R.drawable.widget_card_art_default)
        back(v, R.id.widget_back, art, look)
        val backs = look.style.buttons
        v.setImageViewBitmap(R.id.widget_prev, glyph(Glyph.PREV, (skipDp * d).toInt(), ink, backs.on(false)))
        // (where it plays from: the round mark before the artist; nothing when it is not known)
        from(v, c, R.id.widget_from, w, FROM_SMALL_DP)
        played(v, R.id.widget_played, w, positionMs, w.durationMs, look)
        v.setImageViewBitmap(R.id.widget_toggle, glyph(if (w.playing) Glyph.PAUSE else Glyph.PLAY, (toggleDp * d).toInt(), ink, backs.on(true)))
        v.setImageViewBitmap(R.id.widget_next, glyph(Glyph.NEXT, (skipDp * d).toInt(), ink, backs.on(false)))
        v.setContentDescription(R.id.widget_toggle, c.getString(if (w.playing) R.string.widget_pause else R.string.widget_play))
        if (taps != null) {
            taps.open?.let { v.setOnClickPendingIntent(R.id.widget_open, it) }
            taps.previous?.let { v.setOnClickPendingIntent(R.id.widget_prev, it) }
            taps.toggle?.let { v.setOnClickPendingIntent(R.id.widget_toggle, it) }
            taps.next?.let { v.setOnClickPendingIntent(R.id.widget_next, it) }
        }
    }

    // ---- the looks two cells wide (plan B, 12-19)

    /** The 2 x 2 look's glyphs, dp: ▶/⏸ and ⏭. */
    const val SQUARE_TOGGLE_DP = 26f
    const val SQUARE_SKIP_DP = 22f
    /** The 2 x 2 look's played part, a band along its foot: the cover's colour, nearly whole (it lies on the cover). */
    const val BAND_SHOW = 0.90f

    /** The band's colour for the cover's [tint] (0: none known, a light band). */
    fun bandInk(tint: Int): Int {
        val a = (BAND_SHOW * 255).toInt()
        if (tint == 0) return android.graphics.Color.argb(a, 255, 255, 255)
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(tint, hsv)
        hsv[1] = hsv[1].coerceAtMost(0.80f); hsv[2] = hsv[2].coerceIn(0.70f, 0.95f)
        return android.graphics.Color.HSVToColor(a, hsv)
    }

    /**
     * The widget two cells wide and two rows high or more (plan B): the cover fills it, darkened at its foot, with the
     * title, the source's mark and the artist, ▶/⏸ and ⏭; the played part a band along the foot. [taps]: open (the
     * rest of the widget), toggle and next.
     */
    fun square(c: Context, w: WidgetSnapshot, art: Bitmap?, taps: Taps?, positionMs: Long = w.positionMs, look: WidgetLook = WidgetLook.DEFAULT): RemoteViews {
        val d = c.resources.displayMetrics.density
        val v = RemoteViews(c.packageName, R.layout.widget_now_playing_square)
        v.setTextViewText(R.id.widget_title, if (w.hasSong) w.title else c.getString(R.string.widget_nothing_playing))
        v.setTextViewText(R.id.widget_artist, if (w.hasSong) w.artist else c.getString(R.string.widget_open_app))
        if (art != null) v.setImageViewBitmap(R.id.widget_art, art) else v.setImageViewResource(R.id.widget_art, R.drawable.widget_card_art_default)
        from(v, c, R.id.widget_from, w, FROM_SMALL_DP - 1)
        v.setProgressBar(R.id.widget_played, PLAYED_MAX, if (w.hasSong) played(positionMs, w.durationMs) else 0, false)
        v.setColorStateList(R.id.widget_played, "setProgressTintList", android.content.res.ColorStateList.valueOf(bandInk(w.tint)))
        // (the cover is the surface here: the frame's shape only, and the words lie on its darkened foot, white whatever
        // the surface's colour)
        frame(c, v, look)
        smallButtons(c, v, w, taps, SQUARE_TOGGLE_DP * d, SQUARE_SKIP_DP * d, Ink.WHITE.text, look.style.buttons)
        return v
    }

    /**
     * The widget two cells wide and one row high (plan B): the cover, ▶/⏸ and ⏭ on the card's surface with the dimmed
     * cover behind and the played part filling it, as the bar.
     */
    fun mini(c: Context, w: WidgetSnapshot, art: Bitmap?, taps: Taps?, positionMs: Long = w.positionMs, look: WidgetLook = WidgetLook.DEFAULT): RemoteViews {
        val d = c.resources.displayMetrics.density
        val v = RemoteViews(c.packageName, R.layout.widget_now_playing_mini)
        dress(c, v, look, IntArray(0), IntArray(0))
        if (art != null) v.setImageViewBitmap(R.id.widget_art, cover(art, look.style.cover)) else v.setImageViewResource(R.id.widget_art, R.drawable.widget_card_art_default)
        back(v, R.id.widget_back, art, look)
        if (w.hasSong) v.setContentDescription(R.id.widget_art, w.title + ", " + w.artist)
        played(v, R.id.widget_played, w, positionMs, w.durationMs, look)
        smallButtons(c, v, w, taps, BAR_TOGGLE_DP * d, BAR_SKIP_DP * d, look.ink.text, look.style.buttons)
        return v
    }

    private fun smallButtons(c: Context, v: RemoteViews, w: WidgetSnapshot, taps: Taps?, togglePx: Float, skipPx: Float, ink: Int, backs: WidgetStyle.Backing) {
        v.setImageViewBitmap(R.id.widget_toggle, glyph(if (w.playing) Glyph.PAUSE else Glyph.PLAY, togglePx.toInt(), ink, backs.on(true)))
        v.setImageViewBitmap(R.id.widget_next, glyph(Glyph.NEXT, skipPx.toInt(), ink, backs.on(false)))
        v.setContentDescription(R.id.widget_toggle, c.getString(if (w.playing) R.string.widget_pause else R.string.widget_play))
        if (taps != null) {
            taps.open?.let { v.setOnClickPendingIntent(R.id.widget_open, it) }
            taps.toggle?.let { v.setOnClickPendingIntent(R.id.widget_toggle, it) }
            taps.next?.let { v.setOnClickPendingIntent(R.id.widget_next, it) }
        }
    }

    // ---- the cover-left look (user 12-20 "4×2에선 앨범이 왼쪽으로 빠져서 공간 확보", plan 10.4 나; it took the place of
    // 3.1.0's two-row bar, plan A, which One UI never drew)

    /**
     * The lyric line of the cover-left look: [text] and its Korean line [trans] (null: none), or the interlude's dots,
     * [dots] of them lit (1–3; 0: a line). Equal values draw the same, so the widget is drawn again only for another.
     */
    data class LineNow(val text: String, val trans: String?, val dots: Int = 0)

    /**
     * How the lyric line is set in a widget: the line's size, dp, whether its Korean line is shown, and whether there
     * is room for a line at all (else no line: the title, the artist and the buttons sit in the middle).
     */
    data class LineFit(val size: Int, val trans: Boolean, val room: Boolean)

    /**
     * What of the cover-left look's column is not the lyric line, dp: its padding (8 + 6), the title's line, the
     * artist's line and the buttons (40 + 2) (widget_now_playing_side.xml).
     */
    const val SIDE_CHROME_DP = 96
    /** Below this size the Korean line is left out (the line sung now keeps the room). */
    const val LINE_TRANS_MIN = 13
    const val LINE_MIN = 11
    /** The interlude's dots, a part of the line's size. */
    const val LINE_DOTS = 0.62f
    /** A widget's height when it is not known, dp (the 폴드 울트라's two rows, 12-20: 173). */
    const val SIDE_HEIGHT_DP = 170

    /**
     * The lyric line set for a widget [heightDp] high (0: not known, [SIDE_HEIGHT_DP]): the size set for the widget's
     * lyrics ([CardLyricSize], user 12-13 "가사크기 조절좀") at most, smaller where the column is lower; the Korean line
     * when the lyrics have one ([hasTrans]) and both fit at [LINE_TRANS_MIN] or more; no room under [LINE_MIN]. Pure, for
     * tests.
     */
    fun lineFit(heightDp: Int, setSize: Int, hasTrans: Boolean): LineFit {
        val room = (if (heightDp <= 0) SIDE_HEIGHT_DP else heightDp) - SIDE_CHROME_DP
        val one = (room / LINE_HEIGHT).toInt()
        val two = (room / (LINE_HEIGHT * (1 + LYRIC_NOW_TRANS))).toInt()
        if (one < LINE_MIN) return LineFit(LINE_MIN, false, false)
        val trans = hasTrans && two >= LINE_TRANS_MIN
        return LineFit(minOf(setSize, if (trans) two else one).coerceAtLeast(LINE_MIN), trans, true)
    }

    /**
     * The lyric line at [posMs] (the lyrics' own time) of [lines] as the player's preview over the plateau has them
     * ([com.oneuibook.siren.next.lyrics.LyricsTimeline.shown] with preview: no credit lines, the Korean line as the
     * caption): the line sung, the interlude's dots in a break ([com.oneuibook.siren.next.lyrics.LyricsTimeline.slot],
     * a dot lit for each third of it gone), and between lines the line sung last (before the first, the first). Null
     * when the lines have no timing. Pure, for tests.
     */
    fun lineAt(lines: List<com.oneuibook.siren.next.lyrics.LyricsTimeline.Shown>, posMs: Long): LineNow? {
        val timed = lines.indices.filter { !lines[it].credit && lines[it].startMs >= 0 }
        if (timed.isEmpty()) return null
        fun of(i: Int) = lines[i].let { LineNow(it.text, it.caption) }
        return when (val slot = com.oneuibook.siren.next.lyrics.LyricsTimeline.slot(lines, posMs)) {
            is com.oneuibook.siren.next.lyrics.LyricsTimeline.Slot.Sung -> of(slot.index)
            is com.oneuibook.siren.next.lyrics.LyricsTimeline.Slot.Break -> {
                val span = (slot.toMs - slot.fromMs).coerceAtLeast(1)
                LineNow("", null, (1 + 3 * (posMs - slot.fromMs).coerceAtLeast(0) / span).toInt().coerceIn(1, 3))
            }
            com.oneuibook.siren.next.lyrics.LyricsTimeline.Slot.Quiet -> of(timed.lastOrNull { lines[it].startMs <= posMs } ?: timed.first())
        }
    }

    /** The interlude's dots: [lit] of three white, the rest dim (as the app's breathing dots). */
    fun dots(lit: Int, size: Int, ink: Ink = Ink.WHITE): CharSequence {
        val out = SpannableStringBuilder()
        for (i in 0 until 3) {
            if (i > 0) out.append("  ")
            val from = out.length
            out.append("●")
            out.setSpan(ForegroundColorSpan(if (i < lit) ink.text else ink.lyricNext), from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        out.setSpan(AbsoluteSizeSpan(part(size, LINE_DOTS), true), 0, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return out
    }

    /** The cover-left look's cover, at most this part of the widget's width (plan 10.4 나), and its glyphs, dp. */
    const val SIDE_COVER_PART = 0.42f
    const val SIDE_TOGGLE_DP = 28f
    const val SIDE_SKIP_DP = 23f
    /** The glyphs with no lyric line (the buttons have its room). */
    const val SIDE_TOGGLE_BIG_DP = 32f
    const val SIDE_SKIP_BIG_DP = 26f
    /** A widget's width when it is not known, dp. */
    const val SIDE_WIDTH_DP = 250

    /** The cover's largest side in a cover-left widget [widthDp] wide (0: not known), dp. Pure, for tests. */
    fun sideCoverDp(widthDp: Int): Int = ((if (widthDp <= 0) SIDE_WIDTH_DP else widthDp) * SIDE_COVER_PART).toInt()

    /**
     * The widget two rows high and four cells wide or more (user 12-20, plan 10.4 나): the cover on the left as high as
     * the widget lets it be, at most [sideCoverDp] of [widthDp] wide; on the right the title, the source's mark, the
     * artist and the time left at the end of its line ([nowMs]: the elapsed-realtime clock now), the lyric line [now]
     * set as [fit] has it, and ⏮ ▶/⏸ ⏭. With no line (no timed lyrics, or no room) the line's place goes, the rest sits
     * in the middle of the column (user 12-20 "4×2 가사 없으면 제목 내려야지") and the glyphs are larger. The played part
     * fills the column only. [taps]: as the bar's (the cover opens the app too), and [Taps.lyricsOpen] for the line.
     * Every value is said in every drawing (the line's visibility, the sizes): safe to be said again ([show]).
     */
    fun side(c: Context, w: WidgetSnapshot, art: Bitmap?, taps: Taps?, now: LineNow?, fit: LineFit, widthDp: Int = 0,
             positionMs: Long = w.positionMs, nowMs: Long = android.os.SystemClock.elapsedRealtime(), look: WidgetLook = WidgetLook.DEFAULT): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_now_playing_side)
        val line = now != null && fit.room
        barRow(c, v, w, art, taps, positionMs, look, if (line) SIDE_TOGGLE_DP else SIDE_TOGGLE_BIG_DP, if (line) SIDE_SKIP_DP else SIDE_SKIP_BIG_DP)
        v.setInt(R.id.widget_art, "setMaxWidth", Math.round(sideCoverDp(widthDp) * c.resources.displayMetrics.density))
        v.setTextColor(R.id.widget_line_text, look.ink.text)
        for (id in intArrayOf(R.id.widget_left, R.id.widget_line_trans)) v.setTextColor(id, look.ink.dim)
        val endAt = nowMs + (w.durationMs - positionMs.coerceIn(0, w.durationMs.coerceAtLeast(0))).coerceAtLeast(0)
        left(v, R.id.widget_left, w, w.durationMs, endAt)
        v.setTextViewTextSize(R.id.widget_line_text, android.util.TypedValue.COMPLEX_UNIT_DIP, fit.size.toFloat())
        v.setTextViewTextSize(R.id.widget_line_trans, android.util.TypedValue.COMPLEX_UNIT_DIP, part(fit.size, LYRIC_NOW_TRANS).toFloat())
        v.setViewVisibility(R.id.widget_line_area, if (line) View.VISIBLE else View.GONE)
        if (line) {
            now!!
            v.setTextViewText(R.id.widget_line_text, if (now.dots > 0) dots(now.dots, fit.size, look.ink) else now.text)
            val trans = now.dots == 0 && fit.trans && !now.trans.isNullOrBlank()
            v.setTextViewText(R.id.widget_line_trans, if (trans) now.trans else "")
            v.setViewVisibility(R.id.widget_line_trans, if (trans) View.VISIBLE else View.GONE)
        }
        taps?.open?.let { v.setOnClickPendingIntent(R.id.widget_art, it) }
        (taps?.lyricsOpen ?: taps?.open)?.let { v.setOnClickPendingIntent(R.id.widget_line_area, it) }
        return v
    }

    /** The source's round mark before the artist, dp: under the cover, and in the small song row and on the bar. */
    const val FROM_DP = 15
    const val FROM_SMALL_DP = 13

    /**
     * The played part (user 12-13 "내가 준 레퍼런스 위젯은 우리 하단바 동작처럼 앨범색 채우기로 재생 시간 보여줌"): the
     * widget's surface fills from its left end in the cover's colour as the song goes, as the app's music bar does.
     * [PLAYED_MAX]: the fill's steps; [PLAYED_SHOW]: how much of the colour shows over the dark surface.
     */
    const val PLAYED_MAX = 1000
    const val PLAYED_SHOW = 0.30f

    /**
     * How often the played part is moved on (plan C, 12-19, from Music Widget's README): the time the fill takes to move
     * one pixel on the widest widget, [durationMs] long over [widthPx], kept between these. A minute's song on a wide
     * widget is moved each second as before; a long song or a small widget waits up to five seconds, as nothing would
     * change on the screen in between.
     */
    const val PLAYED_TICK_MIN_MS = 1000L
    const val PLAYED_TICK_MAX_MS = 5000L

    fun playedTickMs(durationMs: Long, widthPx: Int): Long =
        if (durationMs <= 0 || widthPx <= 0) PLAYED_TICK_MIN_MS else (durationMs / widthPx).coerceIn(PLAYED_TICK_MIN_MS, PLAYED_TICK_MAX_MS)

    /**
     * [per] (of [PLAYED_MAX]) as the pixels filled on a widget [widthPx] wide (0: not known, each step counts): a step
     * that fills no new pixel is not sent.
     */
    fun playedPx(per: Int, widthPx: Int): Int = (per.toLong() * (if (widthPx <= 0) PLAYED_MAX else widthPx) / PLAYED_MAX).toInt()

    /** How far the song is, of [PLAYED_MAX] (0 with no length). */
    fun played(positionMs: Long, durationMs: Long): Int =
        if (durationMs <= 0) 0 else (positionMs.coerceIn(0, durationMs) * PLAYED_MAX / durationMs).toInt()

    /**
     * The fill's colour for the cover's [tint] (0: none known, a plain light wash): the cover's hue, never too dark to
     * be seen on the card's dark surface nor a glare, let through at [PLAYED_SHOW].
     */
    fun playedInk(tint: Int): Int {
        val a = (PLAYED_SHOW * 255).toInt()
        if (tint == 0) return android.graphics.Color.argb(a / 2, 255, 255, 255)
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(tint, hsv)
        hsv[1] = hsv[1].coerceAtMost(0.80f); hsv[2] = hsv[2].coerceIn(0.62f, 0.90f)
        return android.graphics.Color.HSVToColor(a, hsv)
    }

    /**
     * The fill's colour under [ink] (plan G): on a surface that takes white words as [playedInk]; on a light one (dark
     * words) the cover's hue deeper, so it shows on the light surface.
     */
    fun playedInk(tint: Int, ink: Ink): Int {
        if (ink.light) return playedInk(tint)
        val a = (PLAYED_SHOW * 255).toInt()
        if (tint == 0) return android.graphics.Color.argb(a / 2, 0, 0, 0)
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(tint, hsv)
        hsv[1] = hsv[1].coerceIn(0.35f, 0.85f); hsv[2] = hsv[2].coerceIn(0.30f, 0.55f)
        return android.graphics.Color.HSVToColor(a, hsv)
    }

    private fun played(v: RemoteViews, id: Int, w: WidgetSnapshot, positionMs: Long, durationMs: Long, look: WidgetLook) {
        v.setProgressBar(id, PLAYED_MAX, if (w.hasSong) played(positionMs, durationMs) else 0, false)
        v.setColorStateList(id, "setProgressTintList", android.content.res.ColorStateList.valueOf(playedInk(w.tint, look.ink)))
    }

    /** The layout a widget in [shape]'s look is drawn with (one for each look, the same for all its drawings). */
    fun layout(shape: WidgetShape): Int = when (shape) {
        WidgetShape.CARD -> R.layout.widget_now_playing_card
        WidgetShape.SIDE -> R.layout.widget_now_playing_side
        WidgetShape.SQUARE -> R.layout.widget_now_playing_square
        WidgetShape.MINI -> R.layout.widget_now_playing_mini
        WidgetShape.BAR -> R.layout.widget_now_playing
    }

    private fun from(v: RemoteViews, c: Context, id: Int, w: WidgetSnapshot, dp: Int) {
        val mark = if (w.hasSong) fromMark(w.from, (dp * c.resources.displayMetrics.density).toInt()) else null
        v.setViewVisibility(id, if (mark != null) View.VISIBLE else View.GONE)
        if (mark != null) {
            v.setImageViewBitmap(id, mark)
            v.setContentDescription(id, fromName(c, w.from))
        }
    }

    /**
     * Where the song plays from ([WidgetSnapshot.from]) as the plateau's quality line marks it: the service's colour
     * with its glyph ([com.oneuibook.siren.next.browse.SourceMark], one look for the app). Null when it is not known.
     */
    fun fromMark(from: String, px: Int): Bitmap? {
        val src = com.oneuibook.siren.next.state.Source.ofPrefix(if (from == WidgetSnapshot.FROM_FALLBACK) com.oneuibook.siren.next.state.Source.YTM.prefix else from) ?: return null
        return keep(listOf("from", src, px)) { mark(src, px) }
    }

    private fun mark(src: com.oneuibook.siren.next.state.Source, px: Int): Bitmap {
        val m = com.oneuibook.siren.next.browse.SourceMark.of(src)
        val side = maxOf(1, px)
        val b = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        cv.drawCircle(side / 2f, side / 2f, side / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = m.bg.toArgb() })
        com.oneuibook.siren.next.browse.BIcons.draw(cv, m.icon, side / 2f, side / 2f, side * com.oneuibook.siren.next.browse.SourceMark.GLYPH, m.ink.toArgb())
        return b
    }

    /** The source's name as the app says it elsewhere (the navigation's source names, the plateau's fallback words); "" not known. */
    fun fromName(c: Context, from: String): String = when (from) {
        com.oneuibook.siren.next.state.Source.SPOTIFY.prefix -> c.getString(R.string.nav_source_spotify)
        com.oneuibook.siren.next.state.Source.YTM.prefix -> c.getString(R.string.nav_source_ytm)
        WidgetSnapshot.FROM_FALLBACK -> c.getString(R.string.playing_from_fallback)
        com.oneuibook.siren.next.state.Source.LOCAL.prefix -> c.getString(R.string.nav_source_local)
        else -> ""
    }

    /** The time left as it is written: "-01:16". */
    const val LEFT_FORMAT = "-%s"

    /**
     * The time left on [id] (user 12-13 "그냥 남은 시간만 어디 한쪽에 표기하는게", "시간 아티스트 줄로"): it ends at [endAt]
     * (elapsedRealtime) and counts down by itself while the song plays; none with no song or no length.
     */
    private fun left(v: RemoteViews, id: Int, w: WidgetSnapshot, durationMs: Long, endAt: Long) {
        val timed = w.hasSong && durationMs > 0
        v.setViewVisibility(id, if (timed) View.VISIBLE else View.GONE)
        v.setChronometerCountDown(id, true)
        // The format goes in BEFORE the base: a Chronometer writes its text when the base is set, not when the format
        // is (RemoteViews.setChronometer sets the base first, so a paused card fresh from its layout had no "-").
        v.setString(id, "setFormat", LEFT_FORMAT)
        v.setLong(id, "setBase", endAt)
        v.setBoolean(id, "setStarted", timed && w.playing)
    }

    /**
     * One line of the lyrics as its row shows it: the line and its Korean line under it, large and white when it is
     * the one sung now, smaller and dim otherwise. Spans a RemoteViews can carry.
     */
    fun lyricLine(l: LyricLine, now: Boolean, size: Int = CardLyricSize.DEFAULT, ink: Ink = Ink.WHITE): CharSequence {
        val out = SpannableStringBuilder()
        fun put(t: String, dp: Int, ink: Int, bold: Boolean) {
            val from = out.length
            out.append(t)
            out.setSpan(AbsoluteSizeSpan(dp, true), from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            out.setSpan(ForegroundColorSpan(ink), from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (bold) out.setSpan(StyleSpan(android.graphics.Typeface.BOLD), from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        put(l.text, if (now) size else part(size, LYRIC_NEXT), if (now) ink.text else ink.lyricNext, now)
        if (!l.trans.isNullOrBlank()) {
            out.append("\n")
            put(l.trans, part(size, if (now) LYRIC_NOW_TRANS else LYRIC_NEXT_TRANS), if (now) ink.lyricTrans else ink.lyricNextTrans, false)
        }
        return out
    }

    /**
     * How many lines after the one sung now the list is asked to show. A widget's list can only be told "bring this
     * row into view" (it stops as soon as the row is inside, at the foot when it came from below), so the row asked for
     * is the one this many after the line sung now: the sung line then rests near the top, one line already sung over
     * it when there is room for four or more. [heightDp]: the card's height (0: not known, room for four is taken);
     * [trans]: the lines have Korean lines under them.
     */
    fun ahead(heightDp: Int, size: Int, trans: Boolean): Int {
        val row = size * LINE_HEIGHT + (if (trans) part(size, LYRIC_NEXT_TRANS) * LINE_HEIGHT else 0f) + part(size, LYRIC_GAP)
        val fit = if (heightDp <= 0) 4 else ((heightDp - PANEL_CHROME_DP) / row).toInt().coerceAtLeast(1)
        return (fit - 1 - (if (fit >= 4) 1 else 0)).coerceAtLeast(0)
    }

    /** The row the lyrics list is brought to for [b] on a card [heightDp] high: see [ahead]; lyrics with no timing start at their top. */
    fun scrollTo(b: Body.Lyrics, heightDp: Int): Int = when {
        b.lines.isEmpty() -> -1
        !b.synced || b.at < 0 -> 0
        else -> (b.at + ahead(heightDp, b.size, b.lines.any { !it.trans.isNullOrBlank() })).coerceAtMost(minOf(b.lines.size, LYRIC_ROWS) - 1)
    }

    private fun lyricRows(c: Context, b: Body.Lyrics, ink: Ink): RemoteViews.RemoteCollectionItems {
        val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
        // (the gap between lines grows with them: half of it over and under each)
        val d = c.resources.displayMetrics.density
        val side = (LYRIC_SIDE_DP * d).toInt()
        val gap = (part(b.size, LYRIC_GAP) * d / 2f).toInt()
        b.lines.take(LYRIC_ROWS).forEachIndexed { i, l ->
            val r = RemoteViews(c.packageName, R.layout.widget_card_lyric_row)
            r.setTextViewText(R.id.widget_card_lyric_row, lyricLine(l, b.synced && i == b.at, b.size, ink))
            r.setViewPadding(R.id.widget_card_lyric_row, side, gap, side, gap)
            items.addItem(i.toLong(), r)
        }
        return items.build()
    }

    private fun row(c: Context, title: CharSequence, sub: String?, ink: Ink): RemoteViews {
        val r = RemoteViews(c.packageName, R.layout.widget_card_row)
        r.setTextColor(R.id.widget_card_row_title, ink.text); r.setTextColor(R.id.widget_card_row_sub, ink.faint)
        r.setTextViewText(R.id.widget_card_row_title, title)
        r.setTextViewText(R.id.widget_card_row_sub, sub.orEmpty())
        r.setViewVisibility(R.id.widget_card_row_sub, if (sub.isNullOrBlank()) View.GONE else View.VISIBLE)
        return r
    }

    /** What the panel shows over the buttons: the lyrics or the songs that come next, or a note in their place. */
    private fun panel(c: Context, v: RemoteViews, b: Body, taps: Taps?, scrollTo: Int, ink: Ink) {
        when (b) {
            is Body.Lyrics -> {
                if (b.lines.isEmpty()) v.setTextViewText(R.id.widget_card_empty, b.note) else {
                    v.setRemoteAdapter(R.id.widget_card_lyric_list, lyricRows(c, b, ink))
                    if (scrollTo >= 0) v.setScrollPosition(R.id.widget_card_lyric_list, scrollTo)
                }
                (taps?.lyricsOpen ?: taps?.open)?.let { v.setOnClickPendingIntent(R.id.widget_card_small, it) }
            }
            is Body.Queue -> {
                v.setTextViewText(R.id.widget_card_label, b.label)
                if (b.rows.isEmpty()) v.setTextViewText(R.id.widget_card_empty, b.note) else {
                    val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(false).setViewTypeCount(1)
                    b.rows.take(QUEUE_ROWS).forEachIndexed { i, q ->
                        val r = row(c, q.title, q.artist, ink)
                        r.setOnClickFillInIntent(R.id.widget_card_row, android.content.Intent().putExtra(EXTRA_ROW, i))
                        items.addItem(i.toLong(), r)
                    }
                    v.setRemoteAdapter(R.id.widget_card_list, items.build())
                    taps?.row?.let { v.setPendingIntentTemplate(R.id.widget_card_list, it) }
                }
                taps?.queueOpen?.let { v.setOnClickPendingIntent(R.id.widget_card_label, it) }
                taps?.open?.let { v.setOnClickPendingIntent(R.id.widget_card_small, it) }
            }
            Body.Cover -> {}
        }
    }

    private val FACES = intArrayOf(R.id.widget_card_open, R.id.widget_card_panel)
    private val PARTS = intArrayOf(R.id.widget_card_lyric_list, R.id.widget_card_queue_part, R.id.widget_card_empty)

    /**
     * One of [kids] shown, the others hidden. Only visibilities: each kid sits alone in a frame that animates its coming
     * and going (user 12-13 "전환 애니메이션도"), and a visibility set again to what it is does nothing.
     * Hidden as INVISIBLE, NEVER GONE: to the frame's transition a child going to or from GONE is a change of layout,
     * and it then animates the place and scroll of every view above the card as well, up to the launcher's page: each
     * tap of an end button slid the whole home page aside and back (2.8.7, user 12-14 recording, "버튼 누르면 홈 페이지를
     * 밀어내잖아"). Alone in its frame, because one frame's transition ends its other children's fades as soon as one
     * comes while another goes: the cover popped in under the lyrics still fading out, and went at once before the list
     * faded in (the same recording; widget_now_playing_card.xml).
     *
     * EVERYTHING a card's views say must be safe to say again. A launcher is not handed a small update alone: the
     * system adds it to the card's last whole drawing and hands over all of it, so whatever that drawing told the
     * card to DO is done again on every played-part step, once a second. 2.8.6 told a flipper to turn to the new
     * face; after one turn the card blinked every second (user 12-13, a recording, "야 그냥 자꾸 깜빡인다고").
     * The one thing left that is done and not said, the lyrics list's scroll ([views]' scrollTo), is taken out of the
     * kept drawing by drawing the card again without it ([NowPlayingWidget]'s settle).
     */
    private fun show(v: RemoteViews, kids: IntArray, index: Int) =
        kids.forEachIndexed { i, id -> v.setViewVisibility(id, if (i == index) View.VISIBLE else View.INVISIBLE) }

    /**
     * The card for [w] at [positionMs] ([nowMs]: the elapsed-realtime clock now; the time left runs down by itself while
     * it plays), showing [body] above its buttons. [art] null: no cover, the card's plain surface. [scrollTo]: the
     * row the lyrics are brought to (−1: left where the user has them); a card drawn with one is to be drawn again
     * without it soon after, or the launcher brings the list back there on every later update ([show]).
     */
    fun views(c: Context, w: WidgetSnapshot, art: Bitmap?, positionMs: Long, durationMs: Long, nowMs: Long, taps: Taps?, body: Body = Body.Cover,
              scrollTo: Int = -1, look: WidgetLook = WidgetLook.DEFAULT): RemoteViews {
        val d = c.resources.displayMetrics.density
        val v = RemoteViews(c.packageName, R.layout.widget_now_playing_card)
        val ink = look.ink
        dress(c, v, look, intArrayOf(R.id.widget_card_title, R.id.widget_card_small_title),
            intArrayOf(R.id.widget_card_artist, R.id.widget_card_small_artist, R.id.widget_card_left, R.id.widget_card_small_left),
            intArrayOf(R.id.widget_card_label, R.id.widget_card_empty))
        // (what the new face shows first, then the face: it fades in with its words in place)
        panel(c, v, body, taps, scrollTo, ink)
        val title = if (w.hasSong) w.title else c.getString(R.string.widget_nothing_playing)
        val artist = if (w.hasSong) w.artist else c.getString(R.string.widget_open_app)
        v.setTextViewText(R.id.widget_card_title, title); v.setTextViewText(R.id.widget_card_small_title, title)
        v.setTextViewText(R.id.widget_card_artist, artist); v.setTextViewText(R.id.widget_card_small_artist, artist)
        if (art != null) {
            // (one bitmap for both covers: a RemoteViews carries the same bitmap once)
            val cover = cover(art, look.style.cover)
            v.setImageViewBitmap(R.id.widget_card_art, cover); v.setImageViewBitmap(R.id.widget_card_small_art, cover)
        } else {
            v.setImageViewResource(R.id.widget_card_art, R.drawable.widget_card_art_default)
            v.setImageViewResource(R.id.widget_card_small_art, R.drawable.widget_card_art_default)
        }
        back(v, R.id.widget_card_back, art, look)
        val to = shown(body)
        if (to.face == FACE_PANEL) show(v, PARTS, to.part)
        show(v, FACES, to.face)
        val backs = look.style.buttons
        fun side(on: Boolean, g: Glyph) = glyph(g, (SIDE_DP * d * (if (on) SIDE_ON_SCALE else 1f)).toInt(), if (on) ink.text else ink.side, backs.on(false))
        v.setImageViewBitmap(R.id.widget_card_lyrics, side(body is Body.Lyrics, Glyph.LYRICS))
        v.setImageViewBitmap(R.id.widget_card_prev, glyph(Glyph.PREV, (SKIP_DP * d).toInt(), ink.text, backs.on(false)))
        v.setImageViewBitmap(R.id.widget_card_toggle, glyph(if (w.playing) Glyph.PAUSE else Glyph.PLAY, (TOGGLE_DP * d).toInt(), ink.text, backs.on(true)))
        v.setImageViewBitmap(R.id.widget_card_next, glyph(Glyph.NEXT, (SKIP_DP * d).toInt(), ink.text, backs.on(false)))
        v.setImageViewBitmap(R.id.widget_card_queue, side(body is Body.Queue, Glyph.LIST))
        v.setContentDescription(R.id.widget_card_toggle, c.getString(if (w.playing) R.string.widget_pause else R.string.widget_play))
        // (the time left at the end of the artist's line, on the cover face and in the small song row)
        val endAt = nowMs + (durationMs - positionMs.coerceIn(0, durationMs.coerceAtLeast(0))).coerceAtLeast(0)
        left(v, R.id.widget_card_left, w, durationMs, endAt)
        left(v, R.id.widget_card_small_left, w, durationMs, endAt)
        // (where it plays from: the plateau's round mark before the artist, under the cover and in the small song row)
        from(v, c, R.id.widget_card_from, w, FROM_DP)
        from(v, c, R.id.widget_card_small_from, w, FROM_SMALL_DP)
        played(v, R.id.widget_card_played, w, positionMs, durationMs, look)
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
