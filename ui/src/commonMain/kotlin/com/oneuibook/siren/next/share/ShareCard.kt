package com.oneuibook.siren.next.share

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.mocharealm.accompanist.lyrics.ui.internal.text.graphemeBoundaries
import com.mocharealm.accompanist.lyrics.ui.internal.text.lineBreakBoundaries
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BIcons
import com.oneuibook.siren.next.browse.ShareLine
import com.oneuibook.siren.next.look.Blur
import com.oneuibook.siren.next.look.Stage
import com.oneuibook.siren.next.state.Palette
import com.oneuibook.siren.next.ui.BareShade
import com.oneuibook.siren.next.ui.LineWrap
import com.oneuibook.siren.next.ui.PLATEAU_R
import com.oneuibook.siren.next.ui.RIM
import com.oneuibook.siren.next.ui.glowFace
import java.text.Bidi
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * The pictures to share (docs/LYRICS_SHARE_PLAN.md; user 12-23 "셋 넣고 마지막에 이미지 선택기처럼"): a few lyric lines with the
 * song's cover, title and artist, or a song, album or playlist alone, in the player's three looks. They are drawn with the
 * player's own stage ([Stage]: the album background, the poured cover page, the mirror sheet) and the plateau's own face
 * ([glowFace]), so a picture is of the app as it stands. The sizes are the player's, a picture being a phone's width.
 *
 * [plan] lays a picture out (its height, for the place it will have), [draw] makes it, [parts] makes what a moving one is
 * put together from ([ShareMotion]). All for a worker thread, and any number at a time: nothing is shared between two of them.
 */
object ShareCard {
    /** [COVER]: the player with its cover, the lines on the mirror under it. [PAGE]: the lyrics page. [GLASS]: the plateau's card on the album background. */
    enum class Look { COVER, PAGE, GLASS }
    /** [CARD]: as tall as what is on it. [STORY]: a phone's whole screen. */
    enum class Size { CARD, STORY }

    /** What a picture says; no [lines]: the song, album or playlist alone. */
    data class Words(val title: String, val artist: String, val lines: List<ShareLine> = emptyList())

    /** A picture laid out. */
    class Plan internal constructor(val look: Look, val size: Size, val h: Int, internal val tall: Boolean = false, internal val paint: Pen.() -> Unit)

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
    /** A line's letters (the lyrics page's 26sp nearly), and the steps they go down by until the lines fit: on a story, or on a card no taller than [CARD_MAX]. */
    private const val LINE = 66f
    private val SMALLER = floatArrayOf(LINE, 60f, 54f, 48f, 42f)
    private val LARGER = floatArrayOf(80f, 72f) + SMALLER
    private const val GLASS_LINE = 62f
    private val GLASS_SIZES = floatArrayOf(72f, GLASS_LINE, 56f, 50f, 44f, 42f)
    /** A card with many lines is as tall as a phone's screen (19.5:9), its letters smaller; only at their smallest does it grow on. */
    internal const val CARD_MAX = 2340
    /** Between two lines, of their letters' size; closer where the smallest letters alone don't make a story's lines fit. */
    private const val BETWEEN = 0.56f
    private const val CLOSER = 0.38f
    /** A duet's lines leave a fifth of the width free on the other singer's side; background vocals are smaller and weaker than their line (the lyrics page's: LyricsStyle.BACK, BackingAlpha). */
    private const val DUET = 0.8f
    private const val BACK = 0.7f
    private const val BACK_INK = 0xB3FFFFFF.toInt()
    /** The most rows a line and its translation take on a card; a story whose lines still do not fit cuts to the next. */
    private val ROWS = arrayOf(6 to 4, 3 to 2, 2 to 1, 1 to 1)
    /** A story's cover: its top edge, at most and, before the lines stand closer, at least this wide... */
    private const val COVER_TOP = 200
    private const val COVER_MIN = 600
    /** ...and before a line is cut. */
    private const val COVER_LEAST = 420
    private const val COVER_MAX = 900
    /** The glass card's distance from the picture's edge and its own inset; the header's cover on it. */
    private const val OUT = 54
    private const val PIN = 62
    private const val HEAD = 150
    /** With a tall clip: a card's height (4:5), how far a clip that ends on the picture melts into the ground, the dark under the letters. */
    private const val TALL_H = 1350
    private const val MELT = 200f
    private const val TALL_SHADE = 0.74f
    /** Lines over a tall clip (docs/SHARE_SOUND_PLAN.md 7): where that dark begins above them, the even dark behind the lyrics page's, the dark under the glass card; the clip is seen above the cover's lines for at least this much. */
    private const val SHADE_TALL = 520f
    private const val TALL_VEIL = 0.64f
    private const val TALL_UNDER = 0.45f
    private const val TALL_FREE = 240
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

    fun draw(p: Plan, art: Art?): Bitmap = paint(p, art, ALL).first

    /** What a picture is painted of, from the ground up: the background or the player's cover, the glass card, the small cover with the names and the app's name, the lines. */
    private const val GROUND = 1
    private const val FACE = 2
    private const val HEADER = 4
    private const val LINES = 8
    private const val ALL = GROUND or FACE or HEADER or LINES

    /** The parts [which] of [p], and the pen that painted them. [clip]: its clip's place is left open, a square one's in the cover's place, a tall one's ([tall]) as the plan has it. */
    private fun paint(p: Plan, art: Art?, which: Int, clip: Boolean = false): Pair<Bitmap, Pen> {
        val b = Bitmap.createBitmap(W, p.h, Bitmap.Config.ARGB_8888)
        val pen = Pen(Canvas(b), art, p.h, which, open = clip && !p.tall).apply(p.paint)
        // (whole everywhere: written without transparency)
        if (which and GROUND != 0 && !clip) b.setHasAlpha(false)
        // (shown at a third of its size in the picker: its letters stay smooth)
        b.setHasMipMap(true)
        return b to pen
    }

    /** [b] for a screen that shows it [wide] px wide: a copy of that size, read from its halves so that its letters stay smooth. No larger than that ([wide] null: whatever it is), itself. */
    internal fun shown(b: Bitmap, wide: Int?): Bitmap = if (wide == null || wide >= b.width) b else Blur.downscale(b, Rect(0, 0, b.width, b.height), wide.coerceAtLeast(1))

    /** A picture with its clip's place [at] left open, to lie over the clip; [at] may go past the picture's edges, which cut it. */
    internal class Over(val picture: Bitmap, val at: RectF)

    /** [p] over its clip. All but the clip's place is as [draw] has it. */
    internal fun over(p: Plan, art: Art?): Over = paint(p, art, ALL, clip = true).let { (b, pen) -> Over(b, checkNotNull(pen.clipAt)) }

    /** A line's place on a picture: its letters [main] at [x], [y], its translation [sub] at [subY], its background vocals [behind] at [behindY]. */
    internal class Spot(val x: Float, val y: Float, val main: StaticLayout, val sub: StaticLayout?, val subY: Float, val behind: StaticLayout?, val behindY: Float)

    /**
     * A picture without its lines, and their places. The glass card, whose lights drift, is not in it either: it goes [at]
     * its place between [under] and [over] ([face]). The other looks are [under] alone. [hole]: a square clip's place in the
     * glass card, to be cut out of all of these ([cut]); any other clip's is open in [under] already.
     */
    internal class Parts(val under: Bitmap, val over: Bitmap?, val at: RectF?, val spots: List<Spot>, val hole: RectF? = null)

    /** [clip]: with its clip's place open, as [over] has it. */
    internal fun parts(p: Plan, art: Art?, clip: Boolean = false): Parts {
        if (p.look != Look.GLASS) return paint(p, art, ALL - LINES, clip).let { (b, pen) -> Parts(b, null, null, pen.spots) }
        val (under, pen) = paint(p, art, GROUND, clip)
        val (over, head) = paint(p, art, HEADER, clip)
        return Parts(under, over, pen.cardAt, pen.spots, head.clipAt.takeIf { clip && !p.tall })
    }

    /** How round the corners of a small cover [s] wide are: as the lyrics page's one's for its size. */
    private fun round(s: Float) = if (s <= THUMB) THUMB_R * s / THUMB else min(THUMB_R * 1.6f, s * 0.07f)

    /** Opens a clip's place [at], its corners [r] round. */
    internal fun cut(c: Canvas, at: RectF, r: Float = round(at.width())) =
        c.drawRoundRect(at, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })

    /** The plateau's card at [at], its lights as they stand at [t] s. [small]: they are drawn on it, [fine] times smaller, and from there (they have no edges; a software canvas takes 40 ms for them at full size). */
    internal fun face(c: Canvas, at: RectF, art: Art?, t: Double, small: Bitmap? = null, fine: Float = SMALL) {
        val r = PLATEAU_R * D
        val colours = (art?.palette ?: Palette.DEFAULT).corners.map { androidx.compose.ui.graphics.Color(it) }
        fun on(c: Canvas, draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) =
            CanvasDrawScope().draw(Density(D), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(c), androidx.compose.ui.geometry.Size(at.width(), at.height()), draw)
        c.save()
        c.translate(at.left, at.top)
        if (small != null) {
            small.eraseColor(0)
            on(Canvas(small).apply { scale(1f / fine, 1f / fine) }) { glowFace(colours, t, dark = true) }
            c.drawRoundRect(0f, 0f, at.width(), at.height(), r, r, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                shader = BitmapShader(small, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(fine, fine) }) }
            })
        }
        on(c) {
            if (small == null) {
                val clip = androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, CornerRadius(r))) }
                drawContext.canvas.save()
                drawContext.canvas.clipPath(clip)
                glowFace(colours, t, dark = true)
                drawContext.canvas.restore()
            }
            drawRoundRect(androidx.compose.ui.graphics.Color(RIM), Offset(D / 2f, D / 2f), androidx.compose.ui.geometry.Size(size.width - D, size.height - D),
                CornerRadius(r), Stroke(D))
        }
        c.restore()
    }

    /** What [face] draws the lights of a card at [at] on. */
    internal fun small(at: RectF, fine: Float = SMALL): Bitmap = Bitmap.createBitmap(ceil(at.width() / fine).toInt(), ceil(at.height() / fine).toInt(), Bitmap.Config.ARGB_8888)
    internal const val SMALL = 4f
    internal const val COARSE = 8f

    // ---- the letters ----

    private fun face(w: Int): Typeface = Typeface.create(Typeface.DEFAULT, w, false)

    private fun ink(px: Float, weight: Int, color: Int, shadow: Boolean) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face(weight); textSize = px; this.color = color
        if (shadow) setShadowLayer(px * 0.42f, 0f, px * 0.03f, SHADOW)
    }

    /** [t] in [w], broken where the lyrics page breaks its lines ([rows]); over [most] rows of them cut short. [right]: against the right edge, whichever way it is read. */
    private fun lay(t: String, p: TextPaint, w: Int, most: Int, spacing: Float = 1.1f, right: Boolean = false): StaticLayout {
        val s = rows(t, p, w)?.takeIf { it.size <= most }?.joinToString("\n") ?: t
        return StaticLayout.Builder.obtain(s, 0, s.length, p, w).setLineSpacing(0f, spacing).setIncludePad(false)
            .setAlignment(if (right && Bidi(t, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseIsLeftToRight()) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED).setMaxLines(most).setEllipsize(TextUtils.TruncateAt.END).build()
    }

    /** The rows of [t] by the lyrics' one rule ([LineWrap]), without the spaces between them; null where a letter alone is too wide. */
    internal fun rows(t: String, p: TextPaint, w: Int): List<String>? {
        val wide = FloatArray(t.length).also { p.getTextWidths(t, it) }
        val upTo = FloatArray(t.length + 1)
        for (i in wide.indices) upTo[i + 1] = upTo[i] + wide[i]
        val ends = LineWrap.rows(t, lineBreakBoundaries(t, null), graphemeBoundaries(t), w.toFloat()) { a, b -> upTo[b] - upTo[a] } ?: return null
        var from = 0
        return ends.map { to -> t.substring(from, to).trim().also { from = to } }
    }

    private fun Canvas.put(l: StaticLayout, x: Float, y: Float) { save(); translate(x, y); l.draw(this); restore() }

    /** The chosen lines, each with its translation and its background vocals under it; a duet's on their two sides, [narrow]: with room free on the other. */
    internal class Block(lines: List<ShareLine>, private val w: Int, val size: Float, shadow: Boolean, most: Pair<Int, Int> = ROWS[0], apart: Float = BETWEEN, narrow: Boolean = true) {
        private class Row(val main: StaticLayout, val sub: StaticLayout?, val behind: StaticLayout?, val right: Boolean)
        private val main = ink(size, 700, Color.WHITE, shadow).apply { letterSpacing = -0.01f }
        private val sub = ink(size * 0.64f, 600, 0xD1FFFFFF.toInt(), shadow)
        private val back = ink(size * BACK, 700, BACK_INK, shadow)
        private val lw = if (narrow && ShareLine.duet(lines)) (w * DUET).toInt() else w
        private val rows = lines.map { l ->
            Row(lay(l.text, main, lw, most.first, right = l.right), l.trans?.let { lay(it, sub, lw, most.second, right = l.right) }, l.behind?.let { lay(it, back, lw, most.second, right = l.right) }, l.right)
        }
        private val within = (size * 0.12f).toInt()
        private val under = (size * 0.2f).toInt()
        private val between = (size * apart).toInt()
        private fun tall(r: Row) = r.main.height + (if (r.sub != null) r.sub.height + within else 0) + if (r.behind != null) r.behind.height + under else 0
        /** How many rows of letters there are in all. */
        val count = rows.sumOf { it.main.lineCount + (it.sub?.lineCount ?: 0) + (it.behind?.lineCount ?: 0) }
        val height = rows.sumOf(::tall) + between * max(0, rows.size - 1)
        /** Where each line stands, the first at [x], [top]. */
        fun spots(x: Float, top: Float): List<Spot> {
            var y = top
            return rows.map { r ->
                val subY = y + r.main.height + within
                Spot(if (r.right) x + w - lw else x, y, r.main, r.sub, subY, r.behind, (if (r.sub != null) subY + r.sub.height else y + r.main.height) + under).also { y += tall(r) + between }
            }
        }
    }

    /**
     * A story's lines: the largest of [sizes] at which they take no more than [room]. One over a card's own size [base]
     * only where it breaks no line that [base] leaves whole. Where not even the smallest will do they stand closer, in
     * [last] if there is more room to give, and a duet's take the whole width; then the background vocals go, then the
     * translations, and only then are rows cut.
     */
    private fun fit(lines: List<ShareLine>, w: Int, shadow: Boolean, room: Int, sizes: FloatArray, base: Float, last: Int = room): Block {
        fun whole(l: List<ShareLine>): Block? {
            val rows = Block(l, w, base, shadow).count
            return sizes.toList().firstNotNullOfOrNull { s -> Block(l, w, s, shadow).takeIf { it.height <= room && (s <= base || it.count <= rows) } }
        }
        fun close(l: List<ShareLine>, most: Pair<Int, Int> = ROWS[0], narrow: Boolean = false) = Block(l, w, sizes.last(), shadow, most, CLOSER, narrow).takeIf { it.height <= last }
        fun all(l: List<ShareLine>) = whole(l) ?: close(l, narrow = true) ?: close(l)
        all(lines)?.let { return it }
        val bare = lines.map { it.copy(behind = null) }
        if (bare != lines) all(bare)?.let { return it }
        close(bare.map { it.copy(trans = null) })?.let { return it }
        return ROWS.drop(1).firstNotNullOfOrNull { close(bare, it) } ?: Block(bare, w, sizes.last(), shadow, ROWS.last(), CLOSER, narrow = false)
    }

    /** A card's lines: at its own size [base], or the largest of [sizes] at which they take no more than [room]; never cut to fit it. */
    private fun onCard(lines: List<ShareLine>, w: Int, shadow: Boolean, room: Int, sizes: FloatArray, base: Float): Block {
        for (s in sizes) if (s <= base) { val b = Block(lines, w, s, shadow); if (b.height <= room || s == sizes.last()) return b }
        error("no sizes")
    }

    /** Title over artist, the title on at most [rows] rows. */
    internal class Names(words: Words, w: Int, title: Float, artist: Float, rows: Int, shadow: Boolean = false) {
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

    /** One picture being drawn, [h] tall: the parts of it that are [which]. */
    internal class Pen(private val c: Canvas, private val art: Art?, private val h: Int, private val which: Int, private val open: Boolean = false) {
        /** The lines' places, and the glass card's, whether they are drawn or not. */
        var spots: List<Spot> = emptyList()
            private set
        var cardAt: RectF? = null
            private set
        /** Where the clip goes: the cover's place if the pen leaves that [open], or a tall clip's. */
        var clipAt: RectF? = null
            private set
        private val stage = Stage(still = true) {}
        private val pane = RectF(0f, 0f, W.toFloat(), h.toFloat())

        /** The lyrics page's ground: the album background and the cover's page poured over it. No cover: a dark grey. */
        fun back() {
            if (which and GROUND == 0) return
            if (art != null) return stage.drawBack(c, art.cover, pane, D, pour = 1f, pourAt = RectF(0f, 0f, W.toFloat(), W.toFloat()))
            val dark = Color.rgb((Color.red(NO_COVER) * 0.65f).toInt(), (Color.green(NO_COVER) * 0.65f).toInt(), (Color.blue(NO_COVER) * 0.65f).toInt())
            c.drawRect(pane, Paint().apply { shader = LinearGradient(0f, 0f, 0f, pane.bottom, NO_COVER, dark, Shader.TileMode.CLAMP) })
        }

        /** A tall clip's place at the picture's width, [ch] tall: the picture's middle row its own where it is the taller, else from the top, melting into the ground at its foot. */
        fun tall(ch: Float) {
            val top = min(0f, (h - ch) / 2f)
            clipAt = RectF(0f, top, W.toFloat(), top + ch)
            if (which and GROUND == 0) return
            val to = min(top + ch, h.toFloat())
            c.drawRect(0f, 0f, W.toFloat(), to, Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
                if (to < h) shader = LinearGradient(0f, to - MELT, 0f, to, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            })
        }

        /** The soft dark under the letters over a clip, from [top] down: always at its strongest, as a clip can turn bright at any moment. */
        fun shade(top: Float) { if (which and GROUND != 0) dark(top, SHADE_TALL, TALL_SHADE) }

        /** The same all over a clip, for lines from its head to its foot; and under the glass card at [at], which lets a clip through. */
        fun veil() { if (which and GROUND != 0) c.drawRect(pane, Paint().apply { color = (255 * TALL_VEIL).toInt() shl 24 }) }
        fun under(at: RectF) { if (which and GROUND != 0) c.drawRoundRect(at, PLATEAU_R * D, PLATEAU_R * D, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (255 * TALL_UNDER).toInt() shl 24 }) }

        private fun dark(top: Float, over: Float, k: Float) {
            val n = 12
            val dark = IntArray(n + 1) { val t = it / n.toFloat(); (255 * k * t * t * (3f - 2f * t)).toInt() shl 24 }
            c.drawRect(0f, top, pane.right, pane.bottom, Paint().apply { shader = LinearGradient(0f, top, 0f, top + over, dark, null, Shader.TileMode.CLAMP) })
        }

        private fun open(at: RectF, r: Float) { clipAt = at; cut(c, at, r) }

        /** The player's cover at [at] with its mirror all round, and the soft dark under the letters on a bright one. */
        fun player(at: RectF) {
            if (which and GROUND == 0) return
            val art = art ?: return back()
            stage.draw(c, art.cover, art.sheet, pane, at, D, 0f, phone = true)
            if (open) open(at, 0f)
            val k = BareShade.of(art.palette) / BareShade.MAX * SHADE
            if (k > 0.01f) dark(at.bottom - 90f, 210f, k)
        }

        /** The plateau's card at [at]. */
        fun card(at: RectF) {
            cardAt = at
            if (which and FACE != 0) face(c, at, art, 0.0)
        }

        fun lines(b: Block, x: Float, top: Float) {
            spots = b.spots(x, top)
            if (which and LINES != 0) for (l in spots) { c.put(l.main, l.x, l.y); l.sub?.let { c.put(it, l.x, l.subY) }; l.behind?.let { c.put(it, l.x, l.behindY) } }
        }

        fun names(n: Names, x: Float, top: Float) { if (which and HEADER != 0) n.draw(c, x, top) }

        /** The cover, [s] wide, its corners as round as the lyrics page's small one's for its size; none: its empty place. */
        fun cover(x: Float, y: Float, s: Float) {
            if (which and HEADER == 0) return
            val at = RectF(x, y, x + s, y + s)
            val r = round(s)
            if (open) return open(at, r)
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
            if (which and HEADER == 0) return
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
        val b = if (size == Size.CARD) onCard(words.lines, w, false, CARD_MAX - rest - 2 * PAD, SMALLER, LINE) else fit(words.lines, w, false, STORY_H - STORY_TOP - STORY_FOOT - rest, LARGER, LINE)
        val top = if (size == Size.CARD) PAD else inStory(rest + b.height)
        val names = header(words, W - 2 * PAD - THUMB - 36)
        return Plan(Look.PAGE, size, if (size == Size.CARD) rest + b.height + 2 * PAD else STORY_H) {
            back()
            cover(PAD.toFloat(), top.toFloat(), THUMB.toFloat())
            names(names, PAD + THUMB + 36f, top + (THUMB - names.height) / 2f)
            lines(b, PAD.toFloat(), top + THUMB + 64f)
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
                names(names, x, PAD + (s - names.height) / 2f - 14f)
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
            names(names, x, top + s + 60f)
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
            if (b != null) lines(b, PAD.toFloat(), top)
            val y = top + if (b != null) b.height + 44 else 0
            names(names, PAD.toFloat(), y)
            mark((W - PAD).toFloat(), y + names.height + if (alone) 56f else -8f, right = true, shadow = true)
        }
        if (size == Size.CARD) {
            val b = if (alone) null else onCard(words.lines, w, true, CARD_MAX - W - rest - 56, SMALLER, LINE)
            return Plan(Look.COVER, size, W + rest + (b?.height ?: 0) + 56) { player(RectF(0f, 0f, W.toFloat(), W.toFloat())); letters(b, W + 52f) }
        }
        // (the cover stands whole in the middle, its mirror on every side; the letters go smaller before it does)
        val room = STORY_H - STORY_FOOT - COVER_TOP
        val b = if (alone) null else fit(words.lines, w, true, room - COVER_MIN - rest, SMALLER, LINE, room - COVER_LEAST - rest)
        val left = room - rest - (b?.height ?: 0)
        val s = left.coerceIn(COVER_LEAST, COVER_MAX)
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
            size == Size.CARD -> onCard(words.lines, w, false, CARD_MAX - rest - 2 * OUT, GLASS_SIZES, GLASS_LINE)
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
            if (alone) { cover(x, y, w.toFloat()); names(names, x, y + w + 48f) }
            else { cover(x, y, HEAD.toFloat()); names(names, x + HEAD + 34f, y + (HEAD - names.height) / 2f); if (b != null) lines(b, x, y + over) }
            mark(x, at.bottom - PIN - 4f)
        }
    }

    // ---- a song with a tall clip ----

    /** The looks a song with a tall clip has: the lyrics page has only a small cover, no place for one. */
    val TALL: List<Look> = Look.entries - Look.PAGE

    /**
     * A song with a tall clip (a Canvas, the user's own), [cw] × [ch] its picture: it stands as on the player's cover screen,
     * at the picture's width; [Look.COVER]: the names on it; [Look.GLASS]: the names on the plateau's card.
     */
    fun tall(look: Look, size: Size, words: Words, cw: Int, ch: Int): Plan {
        val h = if (size == Size.STORY) STORY_H else TALL_H
        val clip = W * ch / cw.toFloat()
        if (words.lines.isNotEmpty()) return tallLines(look, size, words, h, clip)
        if (look == Look.GLASS) {
            val foot = if (size == Size.STORY) STORY_H - STORY_FOOT else h - OUT
            val at = RectF(OUT.toFloat(), (foot - 2 * PIN - HEAD).toFloat(), (W - OUT).toFloat(), foot.toFloat())
            // (the app's name at its right end)
            val names = header(words, (at.width() - 2 * PIN - HEAD - 34 - 120).toInt())
            return Plan(look, size, h, tall = true) {
                back()
                tall(clip)
                card(at)
                cover(at.left + PIN, at.top + PIN, HEAD.toFloat())
                names(names, at.left + PIN + HEAD + 34f, at.top + PIN + (HEAD - names.height) / 2f)
                mark(at.right - PIN, at.bottom - PIN - 4f, right = true)
            }
        }
        val names = Names(words, W - 2 * PAD, 68f, 46f, 2, shadow = true)
        val foot = if (size == Size.STORY) STORY_H - STORY_FOOT else h - 64
        val y = foot - 56f - names.height
        return Plan(Look.COVER, size, h, tall = true) {
            back()
            tall(clip)
            shade(y - 430f)
            names(names, PAD.toFloat(), y)
            mark((W - PAD).toFloat(), foot.toFloat(), right = true, shadow = true)
        }
    }

    /**
     * A song's lines over its tall clip (user 12-26 "가사공유할때 클립성도 되나?"), [clip] px tall on a picture [h] tall, in
     * all three looks: the lyrics page's head and lines over an even dark; the lines and the names at the foot, as on the
     * cover screen; the glass card at the foot. As large as there is room for between the picture's ends.
     */
    private fun tallLines(look: Look, size: Size, words: Words, h: Int, clip: Float): Plan {
        val w = W - 2 * PAD
        val story = size == Size.STORY
        val head = if (story) STORY_TOP else PAD
        if (look == Look.PAGE) {
            val rest = THUMB + 64 + 60 + 30
            val b = fit(words.lines, w, true, h - head - (if (story) STORY_FOOT else PAD) - rest, LARGER, LINE)
            val top = if (story) inStory(rest + b.height) else (h - rest - b.height) / 2
            val names = header(words, w - THUMB - 36)
            return Plan(look, size, h, tall = true) {
                back()
                tall(clip)
                veil()
                cover(PAD.toFloat(), top.toFloat(), THUMB.toFloat())
                names(names, PAD + THUMB + 36f, top + (THUMB - names.height) / 2f)
                lines(b, PAD.toFloat(), top + THUMB + 64f)
                mark(PAD.toFloat(), top + THUMB + 64f + b.height + 86f)
            }
        }
        if (look == Look.COVER) {
            val names = Names(words, w - 130, 40f, 34f, 1, shadow = true)
            val foot = if (story) STORY_H - STORY_FOOT else h - 64
            val b = fit(words.lines, w, true, foot - head - 44 - names.height - TALL_FREE, SMALLER, LINE)
            val y = (foot - names.height).toFloat()
            return Plan(look, size, h, tall = true) {
                back()
                tall(clip)
                shade(y - 44f - b.height - SHADE_TALL)
                lines(b, PAD.toFloat(), y - 44f - b.height)
                names(names, PAD.toFloat(), y)
                mark((W - PAD).toFloat(), y + names.height - 8f, right = true, shadow = true)
            }
        }
        val wide = W - 2 * OUT - 2 * PIN
        val names = header(words, wide - HEAD - 34)
        val over = HEAD + 56
        val rest = PIN + over + 56 + 28 + PIN
        val foot = if (story) STORY_H - STORY_FOOT else h - OUT
        val b = fit(words.lines, wide, false, foot - (if (story) STORY_TOP else OUT) - rest, GLASS_SIZES, GLASS_LINE)
        val at = RectF(OUT.toFloat(), (foot - rest - b.height).toFloat(), (W - OUT).toFloat(), foot.toFloat())
        return Plan(look, size, h, tall = true) {
            back()
            tall(clip)
            under(at)
            card(at)
            val x = at.left + PIN
            val y = at.top + PIN
            cover(x, y, HEAD.toFloat())
            names(names, x + HEAD + 34f, y + (HEAD - names.height) / 2f)
            lines(b, x, y + over)
            mark(x, at.bottom - PIN - 4f)
        }
    }
}
