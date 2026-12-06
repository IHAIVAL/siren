package com.oneuibook.siren.next.lyrics

/**
 * "가사 출처" (old NowPlaying.lyricsInfo's head lines): where a song's lyrics and their translation come from, and what
 * the user linked by hand. Pure; the sheet words the lines.
 */
object LyricsInfo {
    class Info(val lyrics: String, val translation: String?, val linked: String?)

    /**
     * Where the shown translation comes from (old Lyrics.translationSource): the page that filled it in, else the
     * lyrics' own source, with the engine that filled the rest ("Namuwiki + DeepL"), or null for none.
     */
    fun translationSource(l: Lyrics): String? {
        if (!l.hasTrans) return null
        val s = l.source
        val web = when {
            s.contains("Namuwiki") -> "Namuwiki"
            s.startsWith("yure.me") -> "yure.me"
            s.startsWith("YouTube") -> "YouTube"
            s.startsWith("Genius") -> "Genius"
            s.startsWith("Web") -> "Web"
            s.startsWith("Tistory") -> "Tistory"
            s.startsWith("Bugs · ") -> "Bugs"
            else -> null
        }
        l.transBy?.let { return if (web != null) "$web + $it" else it }
        return web ?: s.ifEmpty { null }
    }

    /** [picked]: [LyricsLink.picked], the synced lyrics and the filled lines picked by hand. */
    fun of(l: Lyrics, picked: Pair<String?, String?>): Info =
        Info(l.source.ifEmpty { "?" }, translationSource(l), listOfNotNull(picked.first, picked.second).joinToString(" / ").ifEmpty { null })

    /** What "이 내용 복사" copies: the song, then the sheet's lines. */
    fun text(title: String, artist: String, lines: List<String>): String = (listOf("$title / $artist") + lines).joinToString("\n") + "\n"
}
