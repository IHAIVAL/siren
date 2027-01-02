package com.oneuibook.siren.next.browse

import java.text.Normalizer

/** Full-width letters as plain ones, no case, no accents on Latin letters (a kana's own marks stay). */
private fun plain(s: String): String {
    val t = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase()
    return if (t.all { it.code < 0x80 }) t else Normalizer.normalize(ACCENTS.replace(Normalizer.normalize(t, Normalizer.Form.NFD), ""), Normalizer.Form.NFC)
}

private val ACCENTS = Regex("[\\u0300-\\u036f]")
private val SPACES = Regex("\\s+")

/** A term as songs' names are looked in for it: [whole] its letters and digits in one, [words] them word by word. */
internal class SongTerm private constructor(val whole: String, val words: List<String>) {
    companion object {
        /** Null for a term of marks alone. */
        fun of(q: String): SongTerm? = plain(q).split(SPACES).map { w -> w.filter(Char::isLetterOrDigit) }.filter { it.isNotEmpty() }
            .takeIf { it.isNotEmpty() }?.let { SongTerm(it.joinToString(""), it) }
    }
}

/** A song's names, read once: what the likes ([SearchLiked]) and the songs on this device ([com.oneuibook.siren.next.local.LocalLibrary.search]) are searched by. */
internal class SongName(title: String, artist: String) {
    private val title = Name(title)
    private val artist = Name(artist)

    /** The title has [other] in it, from the start of a word. */
    fun says(other: String): Boolean = SongTerm.of(other)?.let { title.at(it.whole) >= 0 } == true

    /** How well the song fits: 0 its title is the term, 1 begins with it, 2 has it, 3 its artist has it, 4 title and artist have its words; null: not at all. */
    fun rank(q: SongTerm): Int? {
        val t = title.at(q.whole)
        return when {
            t == 0 -> if (title.text.length == q.whole.length) 0 else 1
            t > 0 -> 2
            artist.at(q.whole) >= 0 -> 3
            q.words.size > 1 && q.words.all { title.at(it) >= 0 || artist.at(it) >= 0 } -> 4
            else -> null
        }
    }

    /** A name to look in: without case, spaces and marks, and where in it a word begins. */
    private class Name(s: String) {
        val text: String
        private val starts = java.util.BitSet()
        init {
            val out = StringBuilder()
            var inWord = false
            for (c in plain(s)) {
                if (!c.isLetterOrDigit()) { inWord = false; continue }
                // (한글, kana and ideographs are written on without a space: a name is found from any of them)
                val open = c.code >= 0x1100
                if (!inWord || open) starts.set(out.length)
                out.append(c)
                inWord = !open
            }
            text = out.toString()
        }

        /** Where [t] stands in it from the start of a word; -1: nowhere. */
        fun at(t: String): Int {
            var i = text.indexOf(t)
            while (i >= 0 && !starts[i]) i = text.indexOf(t, i + 1)
            return i
        }
    }
}
