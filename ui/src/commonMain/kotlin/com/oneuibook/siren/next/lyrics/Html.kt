package com.oneuibook.siren.next.lyrics

/** Web pages as text (ported from the old app's Lyrics.decodeHtmlEntities and LyricsWeb.pageLines). */
object Html {
    private val NAMED: Map<String, String> = listOf("amp", "&", "lt", "<", "gt", ">", "quot", "\"", "apos", "'", "nbsp", " ", "ensp", " ", "emsp", " ",
                "thinsp", " ", "zwnj", "", "zwj", "", "shy", "", "lsquo", "\u2018", "rsquo", "\u2019", "sbquo", "\u201A",
                "ldquo", "\u201C", "rdquo", "\u201D", "bdquo", "\u201E", "laquo", "\u00AB", "raquo", "\u00BB",
                "lsaquo", "\u2039", "rsaquo", "\u203A", "hellip", "\u2026", "middot", "\u00B7", "bull", "\u2022",
                "ndash", "\u2013", "mdash", "\u2014", "horbar", "\u2015", "prime", "\u2032", "Prime", "\u2033",
                "tilde", "~", "sim", "~", "times", "\u00D7", "divide", "\u00F7", "deg", "\u00B0", "plusmn", "\u00B1",
                "hearts", "\u2665", "spades", "\u2660", "clubs", "\u2663", "diams", "\u2666", "copy", "\u00A9",
                "reg", "\u00AE", "trade", "\u2122", "iexcl", "\u00A1", "iquest", "\u00BF", "sect", "\u00A7",
                "para", "\u00B6", "cent", "\u00A2", "pound", "\u00A3", "yen", "\u00A5", "euro", "\u20AC",
                "larr", "\u2190", "rarr", "\u2192", "uarr", "\u2191", "darr", "\u2193", "harr", "\u2194",
                "frasl", "\u2044", "micro", "\u00B5", "infin", "\u221E", "hearts", "\u2665", "star", "\u2606",
                "agrave", "\u00E0", "aacute", "\u00E1", "acirc", "\u00E2", "auml", "\u00E4", "ccedil", "\u00E7",
                "egrave", "\u00E8", "eacute", "\u00E9", "ecirc", "\u00EA", "euml", "\u00EB", "iacute", "\u00ED",
                "iuml", "\u00EF", "ntilde", "\u00F1", "oacute", "\u00F3", "ocirc", "\u00F4", "ouml", "\u00F6",
                "uacute", "\u00FA", "ugrave", "\u00F9", "uuml", "\u00FC", "szlig", "\u00DF", "Eacute", "\u00C9",
                "Agrave", "\u00C0", "Ouml", "\u00D6", "Uuml", "\u00DC", "Auml", "\u00C4").chunked(2).associate { it[0] to it[1] }
    private val ENTITY = Regex("&(#[xX][0-9a-fA-F]{1,6}|#[0-9]{1,7}|[A-Za-z][A-Za-z0-9]{1,8});")

    /** Named and numeric entities decoded; text escaped twice ("&amp;lsquo;") decoded again (at most three times). */
    fun decode(s: String?): String {
        var cur = s ?: return ""
        repeat(3) {
            if ('&' !in cur) return cur
            var changed = false
            cur = ENTITY.replace(cur) { m ->
                val g = m.groupValues[1]
                val rep = if (g[0] == '#') runCatching {
                    val cp = if (g[1] == 'x' || g[1] == 'X') g.substring(2).toInt(16) else g.substring(1).toInt()
                    if (cp == 0xA0) " " else String(Character.toChars(cp))
                }.getOrDefault("") else NAMED[g]
                if (rep == null) m.value else { changed = true; rep }
            }
            if (!changed) return cur
        }
        return cur
    }

    private val DROP = Regex("(?is)<(script|style|noscript|head|svg|button|select|textarea|template)\\b[^>]*>.*?</\\1\\s*>")
    private val COMMENT = Regex("(?s)<!--.*?-->")
    private val BREAK = Regex("(?i)<(?:br\\b[^>]*|/?p\\b[^>]*|/div\\s*|/li\\s*|/td\\s*|/th\\s*|/tr\\s*|/h[1-6]\\s*|/blockquote\\s*|/dd\\s*|/dt\\s*)>")
    val TAG = Regex("<[^>]+>")

    /** A page's text, one line per line break or paragraph, without scripts and empty lines. */
    fun lines(html: String?): List<String> {
        if (html.isNullOrEmpty()) return emptyList()
        var s = COMMENT.replace(html, "")
        s = DROP.replace(s, "\n")
        s = BREAK.replace(s, "\n")
        s = decode(TAG.replace(s, ""))
        return s.split('\n').map { it.replace('\u00A0', ' ').replace("\u200B", "").replace("\uFEFF", "").replace(Regex("\\s+"), " ").trim() }.filter { it.isNotEmpty() }
    }
}
