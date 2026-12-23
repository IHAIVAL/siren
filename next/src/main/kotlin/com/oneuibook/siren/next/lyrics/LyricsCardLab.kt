package com.oneuibook.siren.next.lyrics

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.oneuibook.siren.next.art.CoverPalette
import com.oneuibook.siren.next.look.MirrorCanvas
import com.oneuibook.siren.next.look.Stage
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * MOCK ONLY (가사 공유 시안, 12-23; /mnt/project-files/lyrics-share/): the candidate looks of the lyrics card, drawn with the
 * player's own stage ([Stage]: the album background, the poured cover page, the mirror sheet) so that the pictures are
 * what the phone would make. Never merged: the coded card goes into [LyricsCard] after the user's pick.
 */
object LyricsCardLab {
    const val W = 1080
    const val STORY_H = 1920
    /** Px a dp where the card is as wide as a phone (411dp): the stage's own sizes fall as they do on the phone. */
    const val D = W / 411f
    /** The lyrics page's side inset (PlayerLayout.THUMB_IN, 28dp). */
    private const val PAD = 74
    /** The lyrics page's header cover (PlayerLayout.THUMB, THUMB_R). */
    private const val THUMB = 168
    private const val THUMB_R = 12f * D
    /** What a story's own buttons cover at its top and foot (Instagram: about 14 % each). */
    const val STORY_TOP = 250
    const val STORY_FOOT = 270
    /** A card's line (today's card: 66 px, the lyrics page's 26sp nearly) and the steps a story goes down to fit. */
    private const val LINE = 66f
    private val SIZES = floatArrayOf(LINE, 60f, 54f, 48f, 42f)
    /** A story with few lines has them larger. */
    private val STORY_SIZES = floatArrayOf(80f, 72f) + SIZES

    enum class Look { FLAT, PAGE, MIRROR, GLASS }
    enum class Size { CARD, STORY }
    class Row(val text: String, val trans: String? = null)

    private val stage = Stage {}

    private fun face(w: Int): Typeface = Typeface.create(Typeface.DEFAULT, w, false)

    private class Pair2(val main: StaticLayout, val sub: StaticLayout?)
    private class Block(val rows: List<Pair2>, val size: Float) {
        val within = (size * 0.12f).toInt()
        val between = (size * 0.56f).toInt()
        /** How many rows of letters the lines take in all. */
        val count: Int = rows.sumOf { it.main.lineCount + (it.sub?.lineCount ?: 0) }
        val height: Int = rows.sumOf { it.main.height + (it.sub?.let { s -> s.height + within } ?: 0) } + between * max(0, rows.size - 1)
        fun draw(c: Canvas, x: Float, y0: Float) {
            var y = y0
            for (r in rows) {
                c.save(); c.translate(x, y); r.main.draw(c); c.restore()
                y += r.main.height
                r.sub?.let { c.save(); c.translate(x, y + within); it.draw(c); c.restore(); y += it.height + within }
                y += between
            }
        }
    }

    private fun lay(t: String, p: TextPaint, w: Int): StaticLayout = StaticLayout.Builder.obtain(t, 0, t.length, p, w)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.1f).setIncludePad(false)
        .setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED).build()

    /** Rows that break at spaces where every word fits (Korean breaks inside words otherwise). */
    private fun words(t: String, p: TextPaint, w: Int): String {
        val parts = t.split(' ').filter { it.isNotEmpty() }
        if (parts.size < 2 || parts.any { p.measureText(it) > w } || p.measureText(t) <= w) return t
        // (as few rows as it takes, then evened: the widest row as narrow as that count allows)
        fun rows(limit: Float): List<String> {
            val out = ArrayList<String>(); var cur = ""
            for (x in parts) { val n = if (cur.isEmpty()) x else "$cur $x"; if (p.measureText(n) <= limit || cur.isEmpty()) cur = n else { out += cur; cur = x } }
            if (cur.isNotEmpty()) out += cur
            return out
        }
        val n = rows(w.toFloat()).size
        var lo = p.measureText(t) / n; var hi = w.toFloat()
        repeat(12) { val mid = (lo + hi) / 2; if (rows(mid).size <= n) hi = mid else lo = mid }
        return rows(hi).joinToString("\n")
    }

    private fun block(rows: List<Row>, width: Int, size: Float, shadow: Boolean): Block {
        val main = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = face(700); textSize = size; color = Color.WHITE; letterSpacing = -0.01f
            if (shadow) setShadowLayer(size * 0.42f, 0f, size * 0.03f, 0x73000000)
        }
        val sub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = face(600); textSize = size * 0.64f; color = 0xD1FFFFFF.toInt()
            if (shadow) setShadowLayer(size * 0.36f, 0f, size * 0.03f, 0x73000000)
        }
        return Block(rows.map { r -> Pair2(lay(words(r.text, main, width), main, width), r.trans?.takeIf { it.isNotBlank() }?.let { lay(words(it, sub, width), sub, width) }) }, size)
    }

    /**
     * The largest of [sizes] at which [total] of the block fits [room]; the smallest when none does. A size over a card's
     * own ([base]) is taken only where it breaks no line that [base] leaves whole.
     */
    private fun fit(rows: List<Row>, width: Int, shadow: Boolean, room: Int, sizes: FloatArray = STORY_SIZES, base: Float = LINE, total: (Block) -> Int): Block {
        val plain = block(rows, width, base, shadow).count
        var b = block(rows, width, sizes[0], shadow)
        for (s in sizes) { b = block(rows, width, s, shadow); if (total(b) <= room && (s <= base || b.count <= plain)) break }
        return b
    }

    private fun thumb(c: Canvas, art: Bitmap, r: RectF, radius: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val sh = BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val s = max(r.width() / art.width, r.height() / art.height)
        sh.setLocalMatrix(Matrix().apply { setScale(s, s); postTranslate(r.left + (r.width() - art.width * s) / 2f, r.top + (r.height() - art.height * s) / 2f) })
        p.shader = sh
        c.drawRoundRect(r, radius, radius, p)
    }

    /**
     * Title over artist beside a picture [h] tall at [x], [top]; as the lyrics page's header has them. A title too long
     * for one row takes a second (a card is read away from the app: the name is not to be cut short).
     */
    private fun names(c: Canvas, title: String, artist: String, x: Float, top: Float, h: Float, w: Float, shadow: Boolean = false) {
        val t = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face(700); textSize = 46f; color = Color.WHITE; if (shadow) setShadowLayer(18f, 0f, 2f, 0x73000000) }
        val a = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face(500); textSize = 37f; color = 0xBFFFFFFF.toInt(); if (shadow) setShadowLayer(16f, 0f, 2f, 0x73000000) }
        val cy = top + h / 2f
        if (t.measureText(title) <= w) {
            c.drawText(title, x, cy - 8f, t)
            c.drawText(TextUtils.ellipsize(artist, a, w, TextUtils.TruncateAt.END).toString(), x, cy + 46f, a)
            return
        }
        t.textSize = 42f
        val broken = words(title, t, w.toInt())
        val two = StaticLayout.Builder.obtain(broken, 0, broken.length, t, w.toInt()).setIncludePad(false).setLineSpacing(0f, 1.08f)
            .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build()
        a.textSize = 34f
        val all = two.height + 10f + 36f
        val y = cy - all / 2f
        c.save(); c.translate(x, y); two.draw(c); c.restore()
        c.drawText(TextUtils.ellipsize(artist, a, w, TextUtils.TruncateAt.END).toString(), x, y + two.height + 10f + 30f, a)
    }

    private fun mark(c: Canvas, x: Float, base: Float, right: Boolean = false, shadow: Boolean = false) {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face(600); textSize = 32f; color = 0x99FFFFFF.toInt(); if (shadow) setShadowLayer(14f, 0f, 2f, 0x66000000) }
        if (right) p.textAlign = Paint.Align.RIGHT
        c.drawText("Siren", x, base, p)
    }

    fun render(look: Look, size: Size, title: String, artist: String, cover: Bitmap, sheet: MirrorCanvas.Sheet?, rows: List<Row>): Bitmap = when (look) {
        Look.FLAT -> LyricsCard.render(title, artist, cover, rows.map { it.text })
        Look.PAGE -> page(size, title, artist, cover, rows)
        Look.MIRROR -> mirror(size, title, artist, cover, sheet, rows)
        Look.GLASS -> glass(size, title, artist, cover, rows)
    }

    /**
     * 가 "가사 화면": the phone's lyrics page as it is behind the lines (the album background, the cover's page poured
     * over it, the darkening), the page's header (small cover, title, artist) and the lines in the page's own letters.
     */
    private fun page(size: Size, title: String, artist: String, cover: Bitmap, rows: List<Row>): Bitmap {
        val inner = W - 2 * PAD
        fun total(b: Block) = THUMB + 64 + b.height + 60 + 30
        val b: Block; val h: Int; val top: Int
        if (size == Size.CARD) { b = block(rows, inner, LINE, false); h = PAD + total(b) + PAD; top = PAD }
        else {
            val room = STORY_H - STORY_TOP - STORY_FOOT
            b = fit(rows, inner, false, room, total = ::total); h = STORY_H; top = STORY_TOP + ((room - total(b)) * 0.45f).toInt()
        }
        val bmp = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        stage.drawBack(c, cover, RectF(0f, 0f, W.toFloat(), h.toFloat()), D, 1f, true, 1f, RectF(0f, 0f, W.toFloat(), W.toFloat()))
        thumb(c, cover, RectF(PAD.toFloat(), top.toFloat(), (PAD + THUMB).toFloat(), (top + THUMB).toFloat()), THUMB_R)
        names(c, title, artist, PAD + THUMB + 36f, top.toFloat(), THUMB.toFloat(), (W - PAD - (PAD + THUMB + 36)).toFloat())
        val y = top + THUMB + 64
        b.draw(c, PAD.toFloat(), y.toFloat())
        mark(c, PAD.toFloat(), (y + b.height + 60 + 26).toFloat())
        return bmp
    }

    /**
     * 나 "커버 화면": the phone's player as it stands with the card's face off: the cover whole and sharp, its mirror
     * running on under it, the lines over the mirror, the song's names under them. A story with many lines gives the
     * cover less room: it stands smaller in the middle, its mirror on every side.
     */
    private fun mirror(size: Size, title: String, artist: String, cover: Bitmap, sheet: MirrorCanvas.Sheet?, rows: List<Row>): Bitmap {
        val inner = W - 2 * PAD
        val meta = 104
        fun total(b: Block) = 52 + b.height + 44 + meta
        val b: Block; val h: Int; val art: RectF; val textTop: Int
        if (size == Size.CARD) {
            b = block(rows, inner, LINE, true); h = W + total(b) + 56
            art = RectF(0f, 0f, W.toFloat(), W.toFloat()); textTop = W + 52
        } else {
            h = STORY_H
            // (the cover stands whole under the story's own top row, its mirror on every side; it keeps at least
            // COVER_MIN of the width, the lines go smaller before it does)
            val room = STORY_H - STORY_FOOT - COVER_TOP
            b = fit(rows, inner, true, room - COVER_MIN, SIZES, total = ::total)
            val s = min(COVER_MAX, room - total(b)).toFloat()
            art = RectF((W - s) / 2f, COVER_TOP.toFloat(), (W + s) / 2f, COVER_TOP + s)
            textTop = (art.bottom + 52).toInt()
        }
        val bmp = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        stage.draw(c, cover, sheet, RectF(0f, 0f, W.toFloat(), h.toFloat()), art, D, 0f, true)
        shade(c, cover, art.bottom, h.toFloat())
        b.draw(c, PAD.toFloat(), textTop.toFloat())
        val my = textTop + b.height + 44
        val t = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face(700); textSize = 40f; color = Color.WHITE; setShadowLayer(18f, 0f, 2f, 0x73000000) }
        val a = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face(500); textSize = 34f; color = 0xBFFFFFFF.toInt(); setShadowLayer(16f, 0f, 2f, 0x73000000) }
        val tw = inner - 130f
        c.drawText(TextUtils.ellipsize(title, t, tw, TextUtils.TruncateAt.END).toString(), PAD.toFloat(), my + 40f, t)
        c.drawText(TextUtils.ellipsize(artist, a, tw, TextUtils.TruncateAt.END).toString(), PAD.toFloat(), my + 88f, a)
        mark(c, (W - PAD).toFloat(), my + 88f, right = true, shadow = true)
        return bmp
    }

    /**
     * 다 "유리 카드": the plateau's face (its dark card with the cover's four corner colours as lights, 80 % over what is
     * behind, the thin light rim, 22dp corners) holding the header and the lines, afloat on the album background.
     */
    private fun glass(size: Size, title: String, artist: String, cover: Bitmap, rows: List<Row>): Bitmap {
        val out = 54; val pin = 62
        val cardW = W - 2 * out
        val inner = cardW - 2 * pin
        val head = 150
        fun total(b: Block) = pin + head + 56 + b.height + 56 + 28 + pin
        val b: Block; val h: Int; val top: Int
        if (size == Size.CARD) { b = block(rows, inner, GLASS_LINE, false); h = out + total(b) + out; top = out }
        else {
            val room = STORY_H - STORY_TOP - STORY_FOOT
            b = fit(rows, inner, false, room, GLASS_SIZES, GLASS_LINE, ::total); h = STORY_H; top = STORY_TOP + ((room - total(b)) * 0.45f).toInt()
        }
        val bmp = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val pane = RectF(0f, 0f, W.toFloat(), h.toFloat())
        stage.drawBack(c, cover, pane, D, 1f, true, 1f, RectF(0f, 0f, W.toFloat(), W.toFloat()))
        val card = RectF(out.toFloat(), top.toFloat(), (out + cardW).toFloat(), (top + total(b)).toFloat())
        glowFace(c, card, 22f * D, CoverPalette.corners(cover))
        val x = card.left + pin; val y = card.top + pin
        thumb(c, cover, RectF(x, y, x + head, y + head), 12f * D * head / THUMB)
        names(c, title, artist, x + head + 34f, y, head.toFloat(), card.right - pin - (x + head + 34f))
        b.draw(c, x, y + head + 56f)
        mark(c, x, y + head + 56f + b.height + 56f + 24f)
        return bmp
    }

    /** The glass card's own line (the card being narrower than the picture) and a story's steps. */
    private const val GLASS_LINE = 62f
    private val GLASS_SIZES = floatArrayOf(72f, GLASS_LINE, 56f, 50f, 44f)

    private const val COVER_TOP = 200
    private const val COVER_MIN = 600
    private const val COVER_MAX = 900

    /**
     * Under the lines on a bright cover, a soft dark with no edge: the rule of the plateau with its face off (ui/Plateau.kt
     * BareShade: by the brightness of the cover's lower corners, none at 0.35, whole from 0.7), a little stronger, a card
     * being read at a glance. From nothing a little over the cover's foot to whole by the first line under it.
     */
    private fun shade(c: Canvas, cover: Bitmap, from: Float, foot: Float) {
        val cs = CoverPalette.corners(cover)
        val l = (com.oneuibook.siren.next.browse.AlbumWash.lum(cs[2]) + com.oneuibook.siren.next.browse.AlbumWash.lum(cs[3])) / 2
        val k = (((l - 0.35) / 0.35).coerceIn(0.0, 1.0) * 0.34).toFloat()
        if (k <= 0.01f) return
        val n = 12
        val cols = IntArray(n + 1) { i -> val t = i / n.toFloat(); ((255 * k * t * t * (3f - 2f * t)).toInt() shl 24) }
        val p = Paint().apply { shader = android.graphics.LinearGradient(0f, from - 90f, 0f, from + 120f, cols, null, Shader.TileMode.CLAMP) }
        c.drawRect(0f, from - 90f, W.toFloat(), foot, p)
    }

    private val GLOW_AT = arrayOf(floatArrayOf(0.05f, 0.1f), floatArrayOf(0.95f, 0f), floatArrayOf(0.1f, 1f), floatArrayOf(0.9f, 0.95f))
    private val GLOW_SPEED = doubleArrayOf(0.31, 0.23, 0.27, 0.19)

    /** ui/Plateau.kt's glowFace and its rim, at rest (the lights where a paused song leaves them at its start). */
    private fun glowFace(c: Canvas, r: RectF, radius: Float, corners: IntArray) {
        val path = Path().apply { addRoundRect(r, radius, radius, Path.Direction.CW) }
        val ly = c.saveLayerAlpha(r, (0.8f * 255).toInt())
        c.clipPath(path)
        val mean = Color.rgb(corners.sumOf { Color.red(it) } / 4, corners.sumOf { Color.green(it) } / 4, corners.sumOf { Color.blue(it) } / 4)
        c.drawColor(mix(0xFF1C1C1E.toInt(), mean, 0.12f))
        val w = r.width(); val h = r.height()
        val rad = max(w, h) * 0.62f
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        val t = 0.0
        for (i in 0 until 4) {
            val col = glowColor(corners[i])
            val ph = i * 1.7; val sp = GLOW_SPEED[i]
            val fx = GLOW_AT[i][0] + 0.22f * sin(t * sp + ph).toFloat() * (if (GLOW_AT[i][0] < 0.5f) 1f else -1f)
            val fy = GLOW_AT[i][1] + 0.22f * 1.4f * cos(t * sp * 0.8 + ph * 1.3).toFloat() * (if (GLOW_AT[i][1] < 0.5f) 1f else -1f)
            val rr = rad * (1f + 0.12f * sin(t * sp * 0.6 + ph * 0.7).toFloat())
            p.shader = RadialGradient(r.left + w * fx, r.top + h * fy, rr,
                intArrayOf(col, (col and 0xFFFFFF) or (0x8C shl 24), col and 0xFFFFFF), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(r, p)
        }
        c.restoreToCount(ly)
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = D; color = 0x5CFFFFFF }
        val k = D / 2f
        c.drawRoundRect(RectF(r.left + k, r.top + k, r.right - k, r.bottom - k), radius, radius, rim)
    }

    private fun glowColor(c: Int): Int {
        val hsv = FloatArray(3)
        Color.RGBToHSV(Color.red(c), Color.green(c), Color.blue(c), hsv)
        hsv[1] = min(1f, hsv[1] * 1.5f + 0.1f)
        hsv[2] = hsv[2].coerceIn(0.35f, 0.6f)
        return Color.HSVToColor(hsv)
    }

    private fun mix(a: Int, b: Int, k: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt())
}
