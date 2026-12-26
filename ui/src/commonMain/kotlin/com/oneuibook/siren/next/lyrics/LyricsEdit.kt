package com.oneuibook.siren.next.lyrics

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale

/**
 * A song's lyrics written or edited by hand (old LyricsEdit, from Prism 9.5 A1A6 "local lyrics & templates"): the
 * editor starts from the lyrics saved before, or from what is shown now; a .lrc / .txt file or one provider's lyrics can
 * be loaded as a template; the text is saved on the song as a hand pick ([LyricsPins], provider [SRC_LOCAL]), so it wins
 * over every online source, and "delete" sends the song back to automatic ([LyricsLink.saveLocal]).
 *
 * Text format: `[mm:ss.xx] line` for synced lyrics (any line with a time tag makes them synced; untimed lines are then
 * left out), plain lines otherwise; `original || translation` puts a translation under a line; `[offset:±ms]` moves
 * the times.
 */
object LyricsEdit {
    const val SRC_LOCAL = "local"
    /** A file past this is not read (old 2 MB). */
    const val MAX_FILE_BYTES = 2 * 1024 * 1024

    private val TAG = Regex("""\[(\d+):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET = Regex("""\[offset:\s*([+-]?\d+)]""", RegexOption.IGNORE_CASE)
    private val META = Regex("""^\[[a-zA-Z]+:[^\]]*]$""")

    /** Lyrics as editor text: timed lines with their tags, a translation after `||`. Notes of the app's own left out. */
    fun toText(r: Lyrics?): String {
        if (r == null) return ""
        val sb = StringBuilder()
        for (l in r.lines) {
            if (l.note || (l.text.isBlank() && l.trans.isNullOrBlank())) continue
            if (r.synced && l.startMs >= 0) sb.append('[').append(stamp(l.startMs)).append("] ")
            sb.append(l.text)
            val tr = l.trans
            if (!tr.isNullOrBlank()) sb.append(" || ").append(tr.trim())
            sb.append('\n')
        }
        return sb.toString().trimEnd()
    }

    private fun stamp(ms: Long): String {
        val t = maxOf(0L, ms)
        return String.format(Locale.US, "%02d:%02d.%02d", t / 60000, (t / 1000) % 60, (t % 1000) / 10)
    }

    /** Editor text as lyrics (null when nothing is left). */
    fun parse(raw: String?): Lyrics? {
        if (raw.isNullOrBlank()) return null
        val text = raw.replace("\r\n", "\n").replace('\r', '\n')
        val offset = OFFSET.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val synced = text.lineSequence().any { TAG.find(it.trim())?.range?.first == 0 }
        val lines = ArrayList<Line>()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || META.matches(line) && TAG.find(line) == null) continue
            val cut = line.indexOf("||")
            var orig = if (cut >= 0) line.substring(0, cut).trim() else line
            val trans = if (cut >= 0) line.substring(cut + 2).trim().ifEmpty { null } else null
            if (synced) {
                val times = ArrayList<Long>()
                var m = TAG.find(orig)
                while (m != null && m.range.first == 0) {
                    times.add(maxOf(0L, ms(m) - offset))
                    orig = orig.substring(m.range.last + 1).trimStart()
                    m = TAG.find(orig)
                }
                if (times.isEmpty()) continue
                for (tm in times) lines.add(Line(tm, 0, orig, trans = trans))
            } else {
                if (orig.isEmpty() && trans == null) continue
                lines.add(Line(-1, 0, orig, trans = trans))
            }
        }
        if (lines.isEmpty()) return null
        if (synced) lines.sortBy { it.startMs }
        return Lyrics(lines, synced)
    }

    private fun ms(m: MatchResult): Long {
        val min = m.groupValues[1].toLong()
        val sec = m.groupValues[2].toLong()
        val f = m.groupValues[3]
        val frac = when (f.length) { 0 -> 0L; 1 -> f.toLong() * 100; 2 -> f.toLong() * 10; else -> f.substring(0, 3).toLong() }
        return min * 60000 + sec * 1000 + frac
    }

    /** A file's text: UTF-8, else EUC-KR (old Korean .lrc files); null past [MAX_FILE_BYTES]. */
    fun decode(bytes: ByteArray): String? {
        if (bytes.size > MAX_FILE_BYTES) return null
        return try {
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString().removePrefix("﻿")
        } catch (_: Exception) {
            runCatching { String(bytes, Charset.forName("EUC-KR")) }.getOrNull()
        }
    }

    /** The editor's check line: (synced?, lines, translated lines), or null when there is nothing to save. */
    fun check(raw: String?): Triple<Boolean, Int, Int>? {
        val r = parse(raw) ?: return null
        return Triple(r.synced, r.lines.size, r.lines.count { !it.trans.isNullOrBlank() })
    }

    /** Template sources (old TEMPLATES): Namuwiki's lines go on NetEase's timing when it has the song. */
    val TEMPLATES = listOf("netease", "lrclib", "qq", "kugou", "namu")
}
