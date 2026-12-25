package com.oneuibook.siren.next.ui

/**
 * Where a line of lyrics too wide for its room is broken: one rule for the lyrics page, the preview over the plateau, the
 * pictures to share and the PC (3.16.0, user "줄바꿈 좀 손봐주면 안돼?", 輝いて消えない / ものに手を伸ばして;
 * docs/LYRICS_ROWS_PLAN.md §5). Each place has a rank, how well the line reads broken there; the best rank that gives even
 * rows without taking one more is used. A word is cut only where it is wider than the room by itself.
 *
 * Nothing here knows Compose or Android: the caller says where ICU lets a line be broken and how wide a piece of it is.
 */
object LineWrap {
    /** After a punctuation mark (and the spaces behind it). */
    const val MARK = 0
    /** After spaces. */
    const val SPACE = 1
    /** After a Japanese particle or て form, before a kanji, katakana or Latin letter. */
    const val PARTICLE = 2
    /** Another change of script. */
    const val SCRIPT = 3
    /** Wherever else ICU allows it. */
    const val LETTER = 4
    /** Inside a word, or where no row may end. */
    const val WORD = 5

    /** The shortest row is at least this much of the longest for a rank to be taken: no single word left on the last row. */
    private const val EVEN = 0.4f

    /** The marks a row may end at. None of them starts one. */
    private const val MARKS = "、。，．,.!?！？…‥・」』）)】〉》:;：；~〜～♪"
    private const val NO_START = MARKS + "ぁぃぅぇぉっゃゅょゎァィゥェォッャュョヮーゝゞ々"
    private const val NO_END = "「『（(【〈《"
    private const val PARTICLES = "はがをにへとでもてば"
    private val PARTICLES_2 = setOf("から", "まで", "より", "けど", "たら", "なら", "ので", "のに", "って", "だけ", "ほど", "など",
        "さえ", "こそ", "しか", "ても", "でも", "には", "では", "とは")
    /** The app's own mark between a caption's translation and its pronunciation (the lyrics library's CAPTION_PART). */
    private const val PART = 0x200B

    private fun hiragana(c: Int) = c in 0x3041..0x309F
    private fun katakana(c: Int) = c in 0x30A1..0x30FF || c in 0x31F0..0x31FF || c in 0xFF66..0xFF9F
    private fun kanji(c: Int) = c in 0x4E00..0x9FFF || c in 0x3400..0x4DBF || c in 0xF900..0xFAFF || c in 0x20000..0x323AF || c == 0x3005 || c == 0x3006
    private fun hangul(c: Int) = c in 0xAC00..0xD7A3 || c in 0x1100..0x11FF || c in 0x3130..0x318F
    /** Letters and digits of a word written in Latin letters, with its accents and apostrophes, full-width ones too. */
    private fun latin(c: Int) = c in 0x30..0x39 || c in 0x41..0x5A || c in 0x61..0x7A || c == 0x27 || c == 0x2019 ||
        c in 0xC0..0x24F && c != 0xD7 && c != 0xF7 || c in 0x1E00..0x1EFF || c in 0xFF10..0xFF19 || c in 0xFF21..0xFF3A || c in 0xFF41..0xFF5A

    private operator fun String.contains(c: Int) = c < 0x10000 && indexOf(c.toChar()) >= 0

    /** The rank of the place before each letter of [text] (and of its end); [legal]: where ICU lets a line be broken. */
    fun ranks(text: String, legal: IntArray): IntArray {
        val n = text.length
        val out = IntArray(n + 1) { WORD }
        val may = BooleanArray(n + 1)
        for (i in legal) if (i in 0..n) may[i] = true
        for (i in 1 until n) if (may[i]) out[i] = rank(text, i)
        // お願い, ご飯: broken before the お, not after it
        for (i in 1 until n - 1) if (out[i] == LETTER && text[i] in "おご" && kanji(text.codePointAt(i + 1)))
            out[i] = if (particleBefore(text, i)) PARTICLE else SCRIPT
        return out
    }

    private fun particleBefore(text: String, i: Int) =
        text[i - 1] in PARTICLES || i >= 2 && text.substring(i - 2, i) in PARTICLES_2

    private fun rank(text: String, i: Int): Int {
        val a = text.codePointBefore(i)
        val b = text.codePointAt(i)
        // (the place is after the spaces, not before them)
        if (text[i].isWhitespace() || b in NO_START || a in NO_END || a == PART) return WORD
        if (text[i - 1].isWhitespace()) {
            val word = text.substring(0, i).trimEnd()
            return if (word.isNotEmpty() && word.last() in MARKS) MARK else SPACE
        }
        // (「…」と言って: what a quote is followed by belongs to it)
        if (a in "」』" && (hiragana(b) || hangul(b))) return LETTER
        if (a in MARKS) return MARK
        if (hangul(a) && hangul(b) || latin(a) && latin(b) || katakana(a) && katakana(b)) return WORD
        if (a in "っッ") return WORD
        if (hangul(a) || hangul(b)) return SCRIPT
        if (a == 'を'.code) return PARTICLE
        if (hiragana(a) && (kanji(b) || katakana(b) || latin(b))) return when {
            a in "おご" && kanji(b) -> LETTER
            particleBefore(text, i) -> PARTICLE
            // (思い出, 振り返る, 受け取る: one word)
            i >= 2 && kanji(text.codePointBefore(i - 1)) && kanji(b) -> LETTER
            else -> SCRIPT
        }
        if (katakana(a) && kanji(b) || kanji(a) && katakana(b) || latin(a) != latin(b)) return SCRIPT
        return LETTER
    }

    /**
     * Where the rows of [text] end, none wider than [max]; null where a letter alone is. [legal]: where ICU lets a line be
     * broken; [letters]: the places between whole letters (graphemes); [width]: of the text from the first place up to the
     * second, which is never behind a space.
     */
    fun rows(text: String, legal: IntArray, letters: BooleanArray, max: Float, width: (Int, Int) -> Float): IntArray? {
        val rank = ranks(text, legal)
        for (i in rank.indices) if (!letters[i]) rank[i] = Int.MAX_VALUE
        return rows(text.length, rank, max) { from, to ->
            var end = to
            while (end > from && text[end - 1].isWhitespace()) end--
            width(from, end)
        }
    }

    /**
     * Where the rows of a line of [n] pieces end, none wider than [max]; null where a piece alone is. [rank]: of the place
     * after each piece (0..[n]; over [WORD]: not a place). [width]: of the pieces from the first up to, not with, the second,
     * without the spaces at its end.
     */
    fun rows(n: Int, rank: IntArray, max: Float, width: (Int, Int) -> Float): IntArray? {
        if (n <= 0) return intArrayOf(0)
        if (width(0, n) <= max) return intArrayOf(n)
        val least = even(ends(n, rank, max, width), max, width) ?: return null
        for (most in MARK until LETTER) {
            val got = even((1..n).filter { it == n || rank[it] <= most }, max, width) ?: continue
            if (got.size != least.size) continue
            val w = got.indices.map { width(if (it == 0) 0 else got[it - 1], got[it]) }
            if (w.min() >= EVEN * w.max()) return got
        }
        return least
    }

    /** Every place a row may end at, those inside a word only where that word is wider than [max]. */
    private fun ends(n: Int, rank: IntArray, max: Float, width: (Int, Int) -> Float): List<Int> {
        val out = ArrayList<Int>()
        var from = 0
        for (to in 1..n) {
            if (to < n && rank[to] > LETTER) continue
            if (width(from, to) > max) for (i in from + 1 until to) if (rank[i] == WORD) out += i
            out += to
            from = to
        }
        return out
    }

    /** The fewest rows that end at some of [ends], as even as those can be. */
    private fun even(ends: List<Int>, max: Float, width: (Int, Int) -> Float): IntArray? {
        val at = listOf(0) + ends
        val count = IntArray(at.size) { Int.MAX_VALUE }
        val slack = DoubleArray(at.size)
        val before = IntArray(at.size)
        count[0] = 0
        for (e in 1 until at.size) for (s in e - 1 downTo 0) {
            val w = width(at[s], at[e])
            if (w > max) break
            if (count[s] == Int.MAX_VALUE) continue
            val free = slack[s] + (max - w).toDouble().let { it * it }
            if (count[s] + 1 < count[e] || count[s] + 1 == count[e] && free < slack[e]) { count[e] = count[s] + 1; slack[e] = free; before[e] = s }
        }
        if (count.last() == Int.MAX_VALUE) return null
        val out = IntArray(count.last())
        var i = at.lastIndex
        for (r in out.indices.reversed()) { out[r] = at[i]; i = before[i] }
        return out
    }
}
