package android.text

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.mocharealm.accompanist.lyrics.ui.internal.text.graphemeBoundaries
import com.mocharealm.accompanist.lyrics.ui.internal.text.lineBreakBoundaries
import kotlin.math.roundToInt
import org.jetbrains.skia.FontEdging
import org.jetbrains.skia.FontHinting
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontSlant
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.FontWeight
import org.jetbrains.skia.FontWidth
import org.jetbrains.skia.paragraph.Alignment
import org.jetbrains.skia.paragraph.Direction
import org.jetbrains.skia.paragraph.FontCollection
import org.jetbrains.skia.paragraph.Paragraph
import org.jetbrains.skia.paragraph.ParagraphBuilder
import org.jetbrains.skia.paragraph.ParagraphStyle
import org.jetbrains.skia.paragraph.RectHeightMode
import org.jetbrains.skia.paragraph.RectWidthMode
import org.jetbrains.skia.paragraph.TextStyle

/*
 * Android's laid-out texts for the PC, over Skia's paragraphs: each letter from the first of Windows' fonts that has it, as in the
 * window. Only what the pictures to share ask for (ui/src/commonMain/…/share), with Android's names and rules.
 */

/** Android's TextPaint. Unlike a plain [Paint]'s, its measures are those of the letters as [StaticLayout] draws them. */
class TextPaint(flags: Int) : Paint(flags) {
    constructor() : this(ANTI_ALIAS_FLAG)

    override fun measureText(text: String): Float = Row(text, this, false).use { it.width }

    /** How far each of [text]'s letters goes; of one made of several characters the first has all of it. */
    fun getTextWidths(text: String, widths: FloatArray): Int {
        if (text.isNotEmpty()) Row(text, this, false).use { r -> r.letters { from, _, box -> widths[from] = box?.let { it.rect.right - it.rect.left } ?: 0f } }
        return text.length
    }
}

/** One row of letters laid out by Skia: from left to right at 0, wherever its line stands. */
private class Row(val text: String, p: Paint, rightToLeft: Boolean) : AutoCloseable {
    private val row: Paragraph
    /** Its letters' own width. */
    val width: Float

    init {
        val letters = TextStyle().apply {
            setFontFamilies(Typeface.FAMILIES.toTypedArray())
            fontSize = p.textSize
            fontStyle = FontStyle(FontWeight(p.typeface?.weight ?: 400), FontWidth.NORMAL, FontSlant.UPRIGHT)
            letterSpacing = p.letterSpacing * p.textSize
            color = p.color
            // (no pixels of the window's three colours in a picture, and letters where they belong to a fraction)
            fontEdging = FontEdging.ANTI_ALIAS
            fontHinting = FontHinting.NONE
            subpixel = true
            p.textShadow()?.let(::addShadow)
        }
        val style = ParagraphStyle().apply {
            textStyle = letters
            direction = if (rightToLeft) Direction.RTL else Direction.LTR
            alignment = Alignment.LEFT
        }
        row = ParagraphBuilder(style, FONTS.get()).use { it.pushStyle(letters).addText(text).build() }
        row.layout(Float.POSITIVE_INFINITY)
        width = row.maxIntrinsicWidth
    }

    /** (Skia finishes a paragraph as it is first painted: one thread at a time.) */
    @Synchronized fun paint(c: Canvas, x: Float, base: Float) { row.paint(c.raw(), x, base - row.alphabeticBaseline) }

    /** Each whole letter: from its first character to its last, and where it stands. */
    fun letters(f: (Int, Int, org.jetbrains.skia.paragraph.TextBox?) -> Unit) {
        val ends = graphemeBoundaries(text)
        var from = 0
        for (to in 1..text.length) if (ends[to]) {
            f(from, to, row.getRectsForRange(from, to, RectHeightMode.TIGHT, RectWidthMode.TIGHT).firstOrNull())
            from = to
        }
    }

    override fun close() = row.close()

    private companion object {
        // (Skia's list of fonts found is not for two threads at a time)
        val FONTS: ThreadLocal<FontCollection> = ThreadLocal.withInitial { FontCollection().setDefaultFontManager(FontMgr.default) }
    }
}

/** Android's Layout: a text in rows no wider than [width]. */
abstract class Layout internal constructor(val text: CharSequence, val paint: TextPaint, val width: Int) {
    abstract val height: Int
    abstract val lineCount: Int
    abstract fun getLineTop(line: Int): Int
    fun getLineBottom(line: Int): Int = getLineTop(line + 1)
    abstract fun draw(c: Canvas)

    /** NORMAL: at the side its words are read from; OPPOSITE: at the other. */
    enum class Alignment { ALIGN_NORMAL, ALIGN_OPPOSITE }

    companion object {
        const val DIR_LEFT_TO_RIGHT = 1
        const val DIR_RIGHT_TO_LEFT = -1
    }
}

object TextUtils { enum class TruncateAt { END } }

class StaticLayout private constructor(b: Builder) : Layout(b.text, b.paint, b.width) {
    /** [from] to [end] of the text, [seen] of it without the spaces at its end; from [cut] on "…" stands for the rest (-1: all is there). */
    private class Line(val from: Int, val end: Int, val seen: Int, val cut: Int, val back: Boolean, val row: Row, val left: Float, val at: FloatArray)

    // (the height of Android's own letters, so that a picture is as tall here as on the phone, whichever font a row has)
    private val above = (ASCENT * paint.textSize).roundToInt()
    private val below = (DESCENT * paint.textSize).roundToInt()
    private val step = above + below + ((above + below) * (b.spacing - 1f) + 0.5f).toInt()
    private val across = b.align == Alignment.ALIGN_OPPOSITE
    private val lines = ArrayList<Line>()

    init {
        val all = text.toString()
        var from = 0
        while (true) {
            val end = all.indexOf('\n', from).let { if (it < 0) all.length else it }
            val back = backwards(all.substring(from, end))
            for ((a, z) in rows(all.substring(from, end))) {
                val last = lines.size == b.most - 1 && (from + z < all.length)
                lines += if (last) cut(all, from + a, end, back, b.cut) else line(all, from + a, from + z, back)
                if (last) break
            }
            if (lines.size == b.most || end == all.length) break
            from = end + 1
        }
    }

    override val lineCount: Int get() = lines.size
    // (the room between two rows is not under the last)
    override val height: Int get() = getLineTop(lineCount)
    override fun getLineTop(line: Int): Int = if (line < lineCount) line * step else (lineCount - 1) * step + above + below

    fun getLineStart(line: Int): Int = lines[line].from
    fun getLineVisibleEnd(line: Int): Int = lines[line].seen
    fun getLineLeft(line: Int): Float = lines[line].left
    fun getLineRight(line: Int): Float = lines[line].let { it.left + it.row.width }
    fun getParagraphDirection(line: Int): Int = if (lines[line].back) DIR_RIGHT_TO_LEFT else DIR_LEFT_TO_RIGHT
    /** Where the characters left out start, counted from the line's own first, and how many they are. */
    fun getEllipsisStart(line: Int): Int = lines[line].let { if (it.cut < 0) 0 else it.cut - it.from }
    fun getEllipsisCount(line: Int): Int = lines[line].let { if (it.cut < 0) 0 else it.end - it.cut }
    fun getLineForOffset(offset: Int): Int = lines.indexOfLast { it.from <= offset }.coerceAtLeast(0)
    /** Where a letter starts, on the side its own words are read from. */
    fun getPrimaryHorizontal(offset: Int): Float = lines[getLineForOffset(offset)].let { it.left + it.at[(offset - it.from).coerceIn(0, it.at.size - 1)] }

    override fun draw(c: Canvas) { for ((i, l) in lines.withIndex()) l.row.paint(c, l.left, getLineTop(i) + above.toFloat()) }

    /** The rows of [t]: as many whole words in each as there is room for, a word wider than that parted at its letters. */
    private fun rows(t: String): List<Pair<Int, Int>> {
        val wide = FloatArray(t.length).also { paint.getTextWidths(t, it) }
        val upTo = FloatArray(t.length + 1)
        for (i in wide.indices) upTo[i + 1] = upTo[i] + wide[i]
        // (a row that was measured as fitting may come out a hair wider by itself)
        if (upTo[t.length] <= width + 1f) return listOf(0 to t.length)
        fun fits(a: Int, z: Int): Boolean { var e = z; while (e > a && t[e - 1].isWhitespace()) e--; return upTo[e] - upTo[a] <= width }
        val words = lineBreakBoundaries(t, null)
        val letters = graphemeBoundaries(t).let { g -> (0..t.length).filter { g[it] }.toIntArray() }
        val out = ArrayList<Pair<Int, Int>>()
        var a = 0
        while (a < t.length) {
            val z = words.lastOrNull { it > a && fits(a, it) } ?: letters.lastOrNull { it > a && fits(a, it) } ?: letters.first { it > a }
            out += a to z
            a = z
        }
        return out
    }

    private fun line(all: String, from: Int, end: Int, back: Boolean): Line {
        val seen = seen(all, from, end)
        return made(all.substring(from, seen), from, end, seen, -1, back)
    }

    /** The last row there is room for, as much of what is left as goes before "…". */
    private fun cut(all: String, from: Int, end: Int, back: Boolean, dots: Boolean): Line {
        if (!dots) return line(all, from, end, back)
        val t = all.substring(from, end)
        val whole = graphemeBoundaries(t).let { g -> (0..t.length).filter { g[it] } }
        fun wide(n: Int) = paint.measureText(t.take(n) + DOTS)
        var a = 0; var z = whole.size - 1
        while (a < z) { val m = (a + z + 1) / 2; if (wide(whole[m]) <= width) a = m else z = m - 1 }
        val n = whole[a]
        return made(t.take(n) + DOTS, from, end, seen(all, from, end), from + n, back)
    }

    private fun made(shown: String, from: Int, end: Int, seen: Int, cut: Int, back: Boolean): Line {
        val row = Row(shown, paint, back)
        val at = FloatArray(shown.length + 1) { if (back) 0f else row.width }
        row.letters { a, z, box -> if (box != null) at.fill(if (box.direction == Direction.RTL) box.rect.right else box.rect.left, a, z) }
        return Line(from, end, seen, cut, back, row, if (back != across) width - row.width else 0f, at)
    }

    private fun seen(all: String, from: Int, end: Int): Int { var e = end; while (e > from && all[e - 1].isWhitespace()) e--; return e }

    /** Whether [t] is read from the right: its first letter that says so decides. */
    private fun backwards(t: String): Boolean {
        for (c in t.codePoints()) when (Character.getDirectionality(c)) {
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false
            Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true
            else -> {}
        }
        return false
    }

    /** ([obtain]'s start and end are always the whole text here.) */
    class Builder private constructor(internal val text: String, internal val paint: TextPaint, internal val width: Int) {
        internal var spacing = 1f; internal var most = Int.MAX_VALUE; internal var cut = false; internal var align = Alignment.ALIGN_NORMAL
        fun setLineSpacing(@Suppress("UNUSED_PARAMETER") add: Float, times: Float) = apply { spacing = times }
        fun setIncludePad(@Suppress("UNUSED_PARAMETER") on: Boolean) = this
        /** (Whoever asks has broken the text already; what is over is cut, and that row is a full one.) */
        fun setBreakStrategy(@Suppress("UNUSED_PARAMETER") how: Int) = this
        fun setAlignment(at: Alignment) = apply { align = at }
        fun setMaxLines(n: Int) = apply { most = n }
        fun setEllipsize(at: TextUtils.TruncateAt?) = apply { cut = at != null }
        fun build() = StaticLayout(this)

        companion object {
            fun obtain(text: CharSequence, start: Int, end: Int, paint: TextPaint, width: Int) = Builder(text.substring(start, end), paint, width)
        }
    }

    private companion object {
        const val DOTS = "…"
        /** Roboto's, of a letter's size. */
        const val ASCENT = 0.9277f
        const val DESCENT = 0.2441f
    }
}
