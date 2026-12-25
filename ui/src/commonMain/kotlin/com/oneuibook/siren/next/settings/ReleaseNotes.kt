package com.oneuibook.siren.next.settings

import android.graphics.BitmapFactory
import androidx.compose.ui.unit.IntSize
import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.lyrics.Html

/**
 * A release's notes (the Markdown of its GitHub page) as what the update window draws (user 12-24 16:07 KST: the window
 * showed the marks and the pictures' tags as they are written). Headings, paragraphs, lists, bold, italic, code, links and
 * pictures; of HTML only `<img>`, any other tag is left out. The text comes from the network, so nothing in it is trusted:
 * a link is https, a picture lies in this project's own repository ([own]).
 */
object ReleaseNotes {
    /** Words in one style; [link]: the page a tap opens. */
    data class Span(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false, val link: String? = null)

    /** A picture; [share]: the width its tag asks for, which counts beside its row's others only. */
    data class Picture(val url: String, val share: Float?, val alt: String)

    sealed interface Block {
        data class Heading(val level: Int, val text: List<Span>) : Block
        /** A paragraph, or a list's item: its [mark] ("•", "1.") and how deep in lists it stands. */
        data class Words(val text: List<Span>, val mark: String? = null, val depth: Int = 0) : Block
        /** Pictures side by side. */
        data class Pictures(val row: List<Picture>) : Block
        data object Rule : Block
    }

    /** The heading what changed begins at, in the notes of every version since 2.7.0 ("3.15.0 새로 바뀐 점"). */
    private const val CHANGES = "새로 바뀐 점"
    /** next-release.yml ends the page with a line and the APK's sums: the app checks the APK itself (settings/Updater). */
    private const val SUMS = "APK SHA-256:"

    /**
     * What the update window shows: from [CHANGES] on, for what stands before it tells what Siren is, to someone who has
     * it. The pictures from there stay, at the top. Notes without that heading are shown whole. [SUMS] are left out.
     */
    fun shown(notes: String): List<Block> {
        val all = parse(notes).let { l ->
            val sums = l.indexOfLast { it is Block.Words && plain(it.text).startsWith(SUMS) }
            if (sums < 0) l else l.take(sums).dropLastWhile { it == Block.Rule }
        }
        val at = all.indexOfFirst { it is Block.Heading && CHANGES in plain(it.text) }
        return if (at <= 0) all else all.take(at).filterIsInstance<Block.Pictures>() + all.drop(at)
    }

    fun plain(s: List<Span>): String = s.joinToString("") { it.text }

    // ---- pictures

    private const val HOST = "raw.githubusercontent.com"
    private const val OWN = "https://$HOST/IHAIVAL/siren/"
    private val PATH = Regex("[A-Za-z0-9._~/-]+")

    /** A file of this project's repository, over https; its path plainly written, so that it cannot lead out of there. */
    fun own(url: String): Boolean = url.startsWith(OWN, ignoreCase = true) && url.drop(OWN.length).let { p ->
        PATH.matches(p) && p.split('/').none { it.isEmpty() || it == "." || it == ".." }
    }

    /** A picture's first bytes, its size among them. Tests answer in the network's place. */
    @Volatile var head: (String) -> ByteArray? = { url ->
        CoreNet.send("GET", url, mapOf("Range" to "bytes=0-${HEAD - 1}"), hosts = listOf(HOST), connectMs = 2000, readMs = 2000, most = 2 shl 20)
            .takeIf { it.code == 206 || it.code == 200 }?.body
    }
    private const val HEAD = 16 * 1024
    private const val PATIENCE = 3000L
    private const val MOST_PICTURES = 12

    /**
     * How large the pictures of [notes]' window are, so that each has its place before it is there and nothing moves when
     * it comes. One without an answer (offline, or gone) is not in it and is left out of the window. Off the main thread;
     * the window waits for it, so no longer than [PATIENCE] and the request then on its way.
     */
    fun sizes(notes: String): Map<String, IntSize> {
        val end = System.currentTimeMillis() + PATIENCE
        val out = HashMap<String, IntSize>()
        for (url in shown(notes).filterIsInstance<Block.Pictures>().flatMap { it.row }.map { it.url }.distinct().take(MOST_PICTURES)) {
            if (System.currentTimeMillis() > end) break
            val b = runCatching { head(url) }.getOrNull() ?: continue
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(b, 0, b.size, o)
            if (o.outWidth > 0 && o.outHeight > 0) out[url] = IntSize(o.outWidth, o.outHeight)
        }
        return out
    }

    // ---- the text

    /** No notes are nearly this long. */
    private const val MOST = 40_000
    private val COMMENT = Regex("<!--.*?(?:-->|$)", RegexOption.DOT_MATCHES_ALL)
    private val HASHES = Regex(" {0,3}(#{1,6})[ \\t]+(.*?)[ \\t]*#*[ \\t]*")
    private val UNDER = Regex(" {0,3}(=+|-{2,})[ \\t]*")
    private val ITEM = Regex("([ \\t]*)([-*+]|\\d{1,3}[.)])[ \\t]+(.*)")
    private val FENCE = Regex(" {0,3}```.*")

    fun parse(notes: String): List<Block> {
        val out = ArrayList<Block>()
        // the paragraph or item being read, and the indents of the lists it stands in
        val lines = ArrayList<String>()
        var mark: String? = null
        val lists = ArrayList<Int>()
        fun flush() {
            if (lines.isNotEmpty()) out += words(lines.joinToString("\n"), mark, (lists.size - 1).coerceAtLeast(0))
            lines.clear(); mark = null
        }
        var fenced = false
        for (raw in COMMENT.replace(notes.take(MOST), "").lineSequence()) {
            val line = raw.removeSuffix("\r")
            if (FENCE.matches(line)) { flush(); fenced = !fenced; continue }
            if (fenced) { out += Block.Words(listOf(Span(line, code = true))); continue }
            if (line.isBlank()) { flush(); continue }
            val head = HASHES.matchEntire(line)
            val item = ITEM.matchEntire(line)
            when {
                head != null -> { flush(); lists.clear(); out += heading(head.groupValues[1].length, head.groupValues[2]) }
                // (a line of = or - under words makes them a heading: the way to write one that reads well unrendered too)
                lines.isNotEmpty() && mark == null && UNDER.matches(line) -> {
                    val text = lines.joinToString(" ")
                    lines.clear(); lists.clear()
                    out += heading(if (line.trim().startsWith("=")) 1 else 2, text)
                }
                rule(line) -> { flush(); lists.clear(); out += Block.Rule }
                item != null -> {
                    flush()
                    val indent = item.groupValues[1].fold(0) { n, c -> n + if (c == '\t') 4 else 1 }
                    while (lists.isNotEmpty() && lists.last() >= indent) lists.removeAt(lists.size - 1)
                    lists += indent
                    mark = item.groupValues[2].let { if (it[0].isDigit()) it else "•" }
                    lines += item.groupValues[3].trimEnd()
                }
                else -> {
                    if (lines.isEmpty() && !line[0].isWhitespace()) lists.clear()
                    lines += line.trim().removePrefix(">").trimStart()
                }
            }
        }
        flush()
        return out
    }

    /** A line of three or more of the same sign. */
    private fun rule(line: String): Boolean = line.filterNot { it == ' ' || it == '\t' }.let { it.length >= 3 && it[0] in "-*_" && it.all { c -> c == it[0] } }

    private fun heading(level: Int, text: String) = Block.Heading(level, inline(text).filterIsInstance<Span>())

    /** A paragraph's words and its pictures in turn; pictures next to each other make a row, a line break ends it. */
    private fun words(text: String, mark: String?, depth: Int): List<Block> {
        val out = ArrayList<Block>()
        val spans = ArrayList<Span>()
        val row = ArrayList<Picture>()
        var m = mark
        fun endWords() {
            val t = trimmed(spans)
            if (t.isNotEmpty()) { out += Block.Words(t, m, if (mark == null) 0 else depth); m = null }
            spans.clear()
        }
        fun endRow() { if (row.isNotEmpty()) out += Block.Pictures(row.toList()); row.clear() }
        for (p in inline(text)) when (p) {
            is Picture -> { endWords(); row += p }
            is Span -> { if (p.text.isNotBlank() || '\n' in p.text) endRow(); spans += p }
        }
        endWords(); endRow()
        return out
    }

    private fun trimmed(s: List<Span>): List<Span> {
        val l = s.toMutableList()
        while (l.isNotEmpty() && l.first().text.isBlank()) l.removeAt(0)
        while (l.isNotEmpty() && l.last().text.isBlank()) l.removeAt(l.size - 1)
        if (l.isNotEmpty()) { l[0] = l[0].let { it.copy(text = it.text.trimStart()) }; l[l.size - 1] = l.last().let { it.copy(text = it.text.trimEnd()) } }
        return l
    }

    private val IMG = Regex("<img\\b([^<>]*)>", RegexOption.IGNORE_CASE)
    private val ATTR = Regex("([a-zA-Z-]+)\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s\"'>]+)")
    private val BR = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
    private val ANY_TAG = Regex("</?[a-zA-Z][^<>]*>")
    private val MD_IMG = Regex("!\\[([^\\[\\]\\n]{0,300})]\\(([^\\s()]{1,1000}(?:\\([^\\s()]{0,200}\\)[^\\s()]{0,200}){0,2})(?:[ \\t]+\"[^\"\\n]*\")?\\)")
    private val MD_LINK = Regex("\\[([^\\[\\]\\n]{1,300})]\\(([^\\s()]{1,1000}(?:\\([^\\s()]{0,200}\\)[^\\s()]{0,200}){0,2})(?:[ \\t]+\"[^\"\\n]*\")?\\)")
    private val BARE = Regex("https://[A-Za-z0-9\\-._~:/?#@!$&'*+,;=%]+")
    private val ENTITY = Regex("&(?:#\\d{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z][a-zA-Z0-9]{1,30});")

    /** [Span]s and [Picture]s in their order. */
    private fun inline(s: String): List<Any> {
        val out = ArrayList<Any>()
        val now = StringBuilder()
        var bold = false; var italic = false
        fun flush() { if (now.isNotEmpty()) out += Span(now.toString(), bold, italic); now.setLength(0) }
        fun picture(url: String, share: Float?, alt: String) { if (own(url)) { flush(); out += Picture(url, share, alt) } }
        fun link(text: String, url: String) {
            if (!url.startsWith("https://", ignoreCase = true)) { now.append(text); return }
            flush()
            out += Span(text, bold, italic, link = url)
        }
        fun toBold() { flush(); bold = !bold }
        fun toItalic() { flush(); italic = !italic }

        /** What stands at [i] other than a plain letter is taken: where the text goes on after it (null: a plain letter). */
        fun taken(i: Int): Int? {
            fun at(r: Regex) = r.matchAt(s, i)
            fun MatchResult.after() = range.last + 1
            when (s[i]) {
                '\\' -> if (i + 1 < s.length && s[i + 1] in "\\`*_{}[]()#+-.!<>~|") { now.append(s[i + 1]); return i + 2 }
                '`' -> {
                    val end = s.indexOf('`', i + 1)
                    if (end > i + 1) { flush(); out += Span(s.substring(i + 1, end), bold, italic, code = true); return end + 1 }
                }
                '!' -> at(MD_IMG)?.let { picture(it.groupValues[2], null, it.groupValues[1]); return it.after() }
                '[' -> at(MD_LINK)?.let { link(plain(inline(it.groupValues[1]).filterIsInstance<Span>()), it.groupValues[2]); return it.after() }
                '<' -> {
                    at(IMG)?.let { tag ->
                        val a = ATTR.findAll(tag.groupValues[1]).associate { it.groupValues[1].lowercase() to Html.decode(it.groupValues[2].trim('"', '\'')) }
                        picture(a["src"].orEmpty(), a["width"]?.removeSuffix("%")?.removeSuffix("px")?.toFloatOrNull()?.takeIf { it > 0f && it.isFinite() }, a["alt"].orEmpty())
                        return tag.after()
                    }
                    at(BR)?.let { now.append('\n'); return it.after() }
                    at(ANY_TAG)?.let { return it.after() }
                }
                '&' -> at(ENTITY)?.let { now.append(Html.decode(it.value)); return it.after() }
                'h' -> if (i == 0 || !s[i - 1].isLetterOrDigit()) at(BARE)?.let {
                    val u = it.value.trimEnd('.', ',', ';', ':', '!', '?', '\'', '*', '_')
                    link(u, u); return i + u.length
                }
                '*' -> {
                    if (s.startsWith("**", i)) { if (bold || closes(s, i, 2)) toBold() else now.append("**"); return i + 2 }
                    if (if (italic) !s[i - 1].isWhitespace() else closes(s, i, 1)) { toItalic(); return i + 1 }
                }
                '_' -> {
                    if (s.startsWith("__", i)) { if (!inWord(s, i, 2) && (bold || closes(s, i, 2))) toBold() else now.append("__"); return i + 2 }
                    if (!inWord(s, i, 1) && (if (italic) !s[i - 1].isWhitespace() else closes(s, i, 1))) { toItalic(); return i + 1 }
                }
            }
            return null
        }
        var i = 0
        while (i < s.length) i = taken(i) ?: run { now.append(s[i]); i + 1 }
        flush()
        return out
    }

    /** The mark of [n] signs at [i] stands right before a word, and one like it right after a word further on. */
    private fun closes(s: String, i: Int, n: Int): Boolean {
        if (i + n >= s.length || s[i + n].isWhitespace()) return false
        var e = s.indexOf(s[i], i + n)
        while (e > 0) {
            var end = e
            while (end < s.length && s[end] == s[i]) end++
            val signs = end - e
            if (e > i + n && !s[e - 1].isWhitespace() && (if (n == 2) signs >= 2 else signs != 2)) return true
            e = s.indexOf(s[i], end)
        }
        return false
    }

    /** Letters on both sides, as in a file's_name. */
    private fun inWord(s: String, i: Int, n: Int) = i > 0 && i + n < s.length && s[i - 1].isLetterOrDigit() && s[i + n].isLetterOrDigit()
}
