package com.oneuibook.siren.next.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.oneuibook.siren.next.ShareProvider
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BIcons
import com.oneuibook.siren.next.browse.ShareLine
import com.oneuibook.siren.next.look.Stage
import com.oneuibook.siren.next.state.Palette
import com.oneuibook.siren.next.ui.BareShade
import com.oneuibook.siren.next.ui.PLATEAU_R
import com.oneuibook.siren.next.ui.RIM
import com.oneuibook.siren.next.ui.glowFace
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * The pictures to share (docs/LYRICS_SHARE_PLAN.md; user 12-23 "셋 넣고 마지막에 이미지 선택기처럼"): a few lyric lines with the
 * song's cover, title and artist, or a song, album or playlist alone, in the player's three looks. They are drawn with the
 * player's own stage ([Stage]: the album background, the poured cover page, the mirror sheet) and the plateau's own face
 * ([glowFace]), so a picture is of the app as it stands. The sizes are the player's, a picture being a phone's width.
 *
 * [plan] lays a picture out (its height, for the place it will have), [draw] makes it. Both for a worker thread, and any
 * number at a time: nothing is shared between two of them.
 */
object ShareCard {
    /** [COVER]: the player with its cover, the lines on the mirror under it. [PAGE]: the lyrics page. [GLASS]: the plateau's card on the album background. */
    enum class Look { COVER, PAGE, GLASS }
    /** [CARD]: as tall as what is on it. [STORY]: a phone's whole screen. */
    enum class Size { CARD, STORY }

    /** What a picture says; no [lines]: the song, album or playlist alone. */
    data class Words(val title: String, val artist: String, val lines: List<ShareLine> = emptyList())

    /** A picture laid out. */
    class Plan internal constructor(val look: Look, val size: Size, val h: Int, internal val paint: Pen.() -> Unit)

    const val W = 1080
    const val STORY_H = 1920
    /** Px a dp, the picture being as wide as a phone (411dp). */
    private const val D = W / 411f
    /** The lyrics page's side inset (28dp), its header's cover (64dp, corners 12dp). */
    private const val PAD = 74
    private const val THUMB = 168
    private const val THUMB_R = 12f * D
    /** What a story's own buttons cover at its top and foot (about 14 % each). */
    private const val STORY_TOP = 250
    private const val STORY_FOOT = 270
    /** A line's letters (the lyrics page's 26sp nearly), and the steps a story goes through until its lines fit. */
    private const val LINE = 66f
    private val SMALLER = floatArrayOf(LINE, 60f, 54f, 48f, 42f)
    private val LARGER = floatArrayOf(80f, 72f) + SMALLER
    private const val GLASS_LINE = 62f
    private val GLASS_SIZES = floatArrayOf(72f, GLASS_LINE, 56f, 50f, 44f)
    /** The most rows a line and its translation take on a card; a story whose lines still do not fit cuts to the next. */
    private val ROWS = arrayOf(6 to 4, 3 to 2, 2 to 1, 1 to 1)
    /** A story's cover: its top edge, at most and, before the letters are at their smallest, at least this wide. */
    private const val COVER_TOP = 200
    private const val COVER_MIN = 600
    private const val COVER_MAX = 900
    /** The glass card's distance from the picture's edge and its own inset; the header's cover on it. */
    private const val OUT = 54
    private const val PIN = 62
    private const val HEAD = 150
    /** The dark under the letters on a bright cover, the plateau's own ([BareShade]) a little stronger. */
    private const val SHADE = 0.34f
    private const val SHADOW = 0x73000000
    private const val NO_COVER = 0xFF2A2A2E.toInt()

    /** The looks there are: the cover's own needs a cover. */
    fun looks(cover: Boolean): List<Look> = if (cover) Look.entries else Look.entries - Look.COVER

    fun plan(look: Look, size: Size, words: Words): Plan = when (look) {
        Look.COVER -> cover(size, words)
        Look.PAGE -> page(size, words)
        Look.GLASS -> glass(size, words)
    }

    fun draw(p: Plan, art: Art?): Bitmap {
        val b = Bitmap.createBitmap(W, p.h, Bitmap.Config.ARGB_8888)
        Pen(Canvas(b), art, p.h).run(p.paint)
        // (whole everywhere: written without transparency)
        b.setHasAlpha(false)
        // (shown at a third of its size in the picker: its letters stay smooth)
        b.setHasMipMap(true)
        return b
    }

    // ---- the letters ----

    private fun face(w: Int): Typeface = Typeface.create(Typeface.DEFAULT, w, false)

    private fun ink(px: Float, weight: Int, color: Int, shadow: Boolean) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face(weight); textSize = px; this.color = color
        if (shadow) setShadowLayer(px * 0.42f, 0f, px * 0.03f, SHADOW)
    }

    /**
     * [t] in [w], broken at spaces where every word fits (Korean breaks inside words otherwise), its rows evened; over
     * [rows] of them cut short.
     */
    private fun lay(t: String, p: TextPaint, w: Int, rows: Int, spacing: Float = 1.1f): StaticLayout {
        val s = words(t, p, w)?.takeIf { it.size <= rows }?.joinToString("\n") ?: t
        return StaticLayout.Builder.obtain(s, 0, s.length, p, w).setLineSpacing(0f, spacing).setIncludePad(false)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED).setMaxLines(rows).setEllipsize(TextUtils.TruncateAt.END).build()
    }

    /** The rows of [t]: as few as it takes, then as narrow as that count allows; null where a word alone is too wide. */
    internal fun words(t: String, p: TextPaint, w: Int): List<String>? {
        val parts = t.split(' ').filter { it.isNotEmpty() }
        if (parts.any { p.measureText(it) > w }) return null
        fun rows(limit: Float): List<String> {
            val out = ArrayList<String>()
            var row = ""
            for (x in parts) {
                val n = if (row.isEmpty()) x else "$row $x"
                if (row.isEmpty() || p.measureText(n) <= limit) row = n else { out += row; row = x }
            }
            if (row.isNotEmpty()) out += row
            return out
        }
        val n = rows(w.toFloat()).size
        if (n < 2) return rows(w.toFloat())
        var lo = 0f
        var hi = w.toFloat()
        repeat(12) { val mid = (lo + hi) / 2; if (rows(mid).size <= n) hi = mid else lo = mid }
        return rows(hi)
    }

    private fun Canvas.put(l: StaticLayout, x: Float, y: Float) { save(); translate(x, y); l.draw(this); restore() }

    /** The chosen lines, each with its translation under it. */
    private class Block(lines: List<ShareLine>, w: Int, size: Float, shadow: Boolean, most: Pair<Int, Int> = ROWS[0]) {
        private val main = ink(size, 700, Color.WHITE, shadow).apply { letterSpacing = -0.01f }
        private val sub = ink(size * 0.64f, 600, 0xD1FFFFFF.toInt(), shadow)
        private val rows = lines.map { l -> lay(l.text, main, w, most.first) to l.trans?.let { lay(it, sub, w, most.second) } }
        private val within = (size * 0.12f).toInt()
        private val between = (size * 0.56f).toInt()
        /** How many rows of letters there are in all. */
        val count = rows.sumOf { (a, b) -> a.lineCount + (b?.lineCount ?: 0) }
        val height = rows.sumOf { (a, b) -> a.height + if (b != null) b.height + within else 0 } + between * max(0, rows.size - 1)
        fun draw(c: Canvas, x: Float, top: Float) {
            var y = top
            for ((a, b) in rows) {
                c.put(a, x, y)
                y += a.height
                if (b != null) { c.put(b, x, y + within); y += b.height + within }
                y += between
            }
        }
    }

    /**
     * A story's lines: the largest of [sizes] at which they take no more than [room]. One over a card's own size [base]
     * only where it breaks no line that [base] leaves whole; where not even the smallest will do, rows are cut.
     */
    private fun fit(lines: List<ShareLine>, w: Int, shadow: Boolean, room: Int, sizes: FloatArray, base: Float): Block {
        val whole = Block(lines, w, base, shadow).count
        for (s in sizes) { val b = Block(lines, w, s, shadow); if (b.height <= room && (s <= base || b.count <= whole)) return b }
        for (r in ROWS) { val b = Block(lines, w, sizes.last(), shadow, r); if (b.height <= room) return b }
        return Block(lines, w, sizes.last(), shadow, ROWS.last())
    }

    /** Title over artist, the title on at most [rows] rows. */
    private class Names(words: Words, w: Int, title: Float, artist: Float, rows: Int, shadow: Boolean = false) {
        private val t = lay(words.title, ink(title, 700, Color.WHITE, shadow), w, rows, 1.08f)
        private val a = words.artist.takeIf { it.isNotBlank() }?.let { lay(it, ink(artist, 500, 0xBFFFFFFF.toInt(), shadow), w, 1) }
        private val gap = (artist * 0.3f).toInt()
        val height = t.height + if (a != null) gap + a.height else 0
        fun draw(c: Canvas, x: Float, top: Float) { c.put(t, x, top); if (a != null) c.put(a, x, top + t.height + gap) }
    }

    /** The names beside a header's cover: on one row, or smaller on two. */
    private fun header(words: Words, w: Int): Names =
        if (ink(46f, 700, 0, false).measureText(words.title) <= w) Names(words, w, 46f, 37f, 1) else Names(words, w, 42f, 34f, 2)

    // ---- what they stand on ----

    /** One picture being drawn, [h] tall. */
    internal class Pen(val c: Canvas, private val art: Art?, private val h: Int) {
        private val stage = Stage(still = true) {}
        private val pane = RectF(0f, 0f, W.toFloat(), h.toFloat())

        /** The lyrics page's ground: the album background and the cover's page poured over it. No cover: a dark grey. */
        fun back() {
            if (art != null) return stage.drawBack(c, art.cover, pane, D, pour = 1f, pourAt = RectF(0f, 0f, W.toFloat(), W.toFloat()))
            val dark = Color.rgb((Color.red(NO_COVER) * 0.65f).toInt(), (Color.green(NO_COVER) * 0.65f).toInt(), (Color.blue(NO_COVER) * 0.65f).toInt())
            c.drawRect(pane, Paint().apply { shader = LinearGradient(0f, 0f, 0f, pane.bottom, NO_COVER, dark, Shader.TileMode.CLAMP) })
        }

        /** The player's cover at [at] with its mirror all round, and the soft dark under the letters on a bright one. */
        fun player(at: RectF) {
            val art = art ?: return back()
            stage.draw(c, art.cover, art.sheet, pane, at, D, 0f, phone = true)
            val k = BareShade.of(art.palette) / BareShade.MAX * SHADE
            if (k <= 0.01f) return
            val n = 12
            val dark = IntArray(n + 1) { val t = it / n.toFloat(); (255 * k * t * t * (3f - 2f * t)).toInt() shl 24 }
            val top = at.bottom - 90f
            c.drawRect(0f, top, pane.right, pane.bottom, Paint().apply { shader = LinearGradient(0f, top, 0f, top + 210f, dark, null, Shader.TileMode.CLAMP) })
        }

        /** The plateau's card at [at]. */
        fun card(at: RectF) {
            val r = PLATEAU_R * D
            c.save()
            c.translate(at.left, at.top)
            CanvasDrawScope().draw(Density(D), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(c), androidx.compose.ui.geometry.Size(at.width(), at.height())) {
                val clip = androidx.compose.ui.graphics.Path().apply {
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, CornerRadius(r)))
                }
                drawContext.canvas.save()
                drawContext.canvas.clipPath(clip)
                glowFace((art?.palette ?: Palette.DEFAULT).corners.map { androidx.compose.ui.graphics.Color(it) }, 0.0, dark = true)
                drawContext.canvas.restore()
                drawRoundRect(androidx.compose.ui.graphics.Color(RIM), Offset(D / 2f, D / 2f), androidx.compose.ui.geometry.Size(size.width - D, size.height - D),
                    CornerRadius(r), Stroke(D))
            }
            c.restore()
        }

        /** The cover, [s] wide, its corners as round as the lyrics page's small one's for its size; none: its empty place. */
        fun cover(x: Float, y: Float, s: Float) {
            val at = RectF(x, y, x + s, y + s)
            val r = if (s <= THUMB) THUMB_R * s / THUMB else min(THUMB_R * 1.6f, s * 0.07f)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val b = art?.cover
            if (b == null) {
                p.color = 0x26FFFFFF
                c.drawRoundRect(at, r, r, p)
                return BIcons.draw(c, BIcon.NOTE, at.centerX(), at.centerY(), s * 0.42f, 0x80FFFFFF.toInt())
            }
            val k = max(s / b.width, s / b.height)
            p.shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(k, k); postTranslate(x + (s - b.width * k) / 2f, y + (s - b.height * k) / 2f) })
            }
            c.drawRoundRect(at, r, r, p)
        }

        /** The app's name, its letters standing on [base]; [right]: ending at [x]. */
        fun mark(x: Float, base: Float, right: Boolean = false, shadow: Boolean = false) {
            val p = ink(32f, 600, 0x99FFFFFF.toInt(), shadow)
            if (right) p.textAlign = Paint.Align.RIGHT
            c.drawText("Siren", x, base, p)
        }
    }

    // ---- the three looks ----

    /** Where what is [all] tall starts on a story: between the story's own buttons, a little over the middle. */
    private fun inStory(all: Int) = STORY_TOP + ((STORY_H - STORY_TOP - STORY_FOOT - all) * 0.45f).toInt()

    private fun page(size: Size, words: Words): Plan {
        if (words.lines.isEmpty()) return pageAlone(size, words)
        val w = W - 2 * PAD
        // (the header, the lines, the app's name)
        val rest = THUMB + 64 + 60 + 30
        val b = if (size == Size.CARD) Block(words.lines, w, LINE, false) else fit(words.lines, w, false, STORY_H - STORY_TOP - STORY_FOOT - rest, LARGER, LINE)
        val top = if (size == Size.CARD) PAD else inStory(rest + b.height)
        val names = header(words, W - 2 * PAD - THUMB - 36)
        return Plan(Look.PAGE, size, if (size == Size.CARD) rest + b.height + 2 * PAD else STORY_H) {
            back()
            cover(PAD.toFloat(), top.toFloat(), THUMB.toFloat())
            names.draw(c, PAD + THUMB + 36f, top + (THUMB - names.height) / 2f)
            b.draw(c, PAD.toFloat(), top + THUMB + 64f)
            mark(PAD.toFloat(), top + THUMB + 64f + b.height + 86f)
        }
    }

    /** No lines: the page's header alone, a wide one; on a story a large cover with the names under it. */
    private fun pageAlone(size: Size, words: Words): Plan {
        if (size == Size.CARD) {
            val s = 380
            val x = PAD + s + 52f
            val names = Names(words, (W - PAD - x).toInt(), 60f, 40f, 3)
            return Plan(Look.PAGE, size, s + 2 * PAD) {
                back()
                cover(PAD.toFloat(), PAD.toFloat(), s.toFloat())
                names.draw(c, x, PAD + (s - names.height) / 2f - 14f)
                mark((W - PAD).toFloat(), PAD + s - 4f, right = true)
            }
        }
        val s = 820
        val x = (W - s) / 2f
        val names = Names(words, s, 68f, 46f, 2)
        val top = inStory(s + 60 + names.height + 64 + 30)
        return Plan(Look.PAGE, size, STORY_H) {
            back()
            cover(x, top.toFloat(), s.toFloat())
            names.draw(c, x, top + s + 60f)
            mark(x, top + s + 60f + names.height + 90f)
        }
    }

    private fun cover(size: Size, words: Words): Plan {
        val w = W - 2 * PAD
        val alone = words.lines.isEmpty()
        val names = if (alone) Names(words, w, 68f, 46f, 2, shadow = true) else Names(words, w - 130, 40f, 34f, 1, shadow = true)
        // (over the first letters, under the last line, and the row of the app's name where the names alone fill the width)
        val rest = 52 + names.height + if (alone) 64 else 44
        fun Pen.letters(b: Block?, top: Float) {
            b?.draw(c, PAD.toFloat(), top)
            val y = top + if (b != null) b.height + 44 else 0
            names.draw(c, PAD.toFloat(), y)
            mark((W - PAD).toFloat(), y + names.height + if (alone) 56f else -8f, right = true, shadow = true)
        }
        if (size == Size.CARD) {
            val b = if (alone) null else Block(words.lines, w, LINE, true)
            return Plan(Look.COVER, size, W + rest + (b?.height ?: 0) + 56) { player(RectF(0f, 0f, W.toFloat(), W.toFloat())); letters(b, W + 52f) }
        }
        // (the cover stands whole in the middle, its mirror on every side; the letters go smaller before it does)
        val room = STORY_H - STORY_FOOT - COVER_TOP
        val b = if (alone) null else fit(words.lines, w, true, room - COVER_MIN - rest, SMALLER, LINE)
        val left = room - rest - (b?.height ?: 0)
        val s = left.coerceIn(COVER_MIN / 2, COVER_MAX)
        val top = COVER_TOP + ((left - s) * 0.45f).coerceAtLeast(0f)
        return Plan(Look.COVER, size, STORY_H) { player(RectF((W - s) / 2f, top, (W + s) / 2f, top + s)); letters(b, top + s + 52f) }
    }

    private fun glass(size: Size, words: Words): Plan {
        val cw = W - 2 * OUT
        val w = cw - 2 * PIN
        val alone = words.lines.isEmpty()
        val names = if (alone) Names(words, w, 60f, 42f, 2) else header(words, w - HEAD - 34)
        // (alone: the cover as wide as the card has room for, the names under it; else the header, the lines)
        val over = if (alone) w + 48 + names.height else HEAD + 56
        val rest = PIN + over + 56 + 28 + PIN
        val b = when {
            alone -> null
            size == Size.CARD -> Block(words.lines, w, GLASS_LINE, false)
            else -> fit(words.lines, w, false, STORY_H - STORY_TOP - STORY_FOOT - rest, GLASS_SIZES, GLASS_LINE)
        }
        val all = rest + (b?.height ?: 0)
        val top = if (size == Size.CARD) OUT else inStory(all)
        return Plan(Look.GLASS, size, if (size == Size.CARD) all + 2 * OUT else STORY_H) {
            back()
            val at = RectF(OUT.toFloat(), top.toFloat(), (OUT + cw).toFloat(), (top + all).toFloat())
            card(at)
            val x = at.left + PIN
            val y = at.top + PIN
            if (alone) { cover(x, y, w.toFloat()); names.draw(c, x, y + w + 48f) }
            else { cover(x, y, HEAD.toFloat()); names.draw(c, x + HEAD + 34f, y + (HEAD - names.height) / 2f); b?.draw(c, x, y + over) }
            mark(x, at.bottom - PIN - 4f)
        }
    }

    // ---- handing one over ----

    /** Writes [b] into the share folder (cache/share/[name].png); null when it can't be written. Off the main thread. */
    fun write(c: Context, b: Bitmap, name: String): File? = runCatching {
        File(ShareProvider.dir(c), "$name.png").also { f -> FileOutputStream(f).use { check(b.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
    }.getOrNull()

    /** The share sheet for a picture [write] made (read grant on the one picture only), [text] with it. */
    fun intent(c: Context, f: File, text: String, title: String): Intent {
        val u = ShareProvider.uriFor(c, f.name)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, u)
            putExtra(Intent.EXTRA_TEXT, text)
            clipData = ClipData.newRawUri("", u)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, title)
    }
}
