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

    /** A page's site as the source line names it (old LyricsWeb.siteName): its host, a Naver blog with its id. */
    fun siteName(url: String?): String? {
        if (url == null) return null
        val u = runCatching { java.net.URI(url) }.getOrNull() ?: return null
        val host = (u.host ?: return null).lowercase(java.util.Locale.ROOT).removePrefix("www.").removePrefix("m.")
        if (host == "blog.naver.com") {
            val id = (u.rawPath ?: "").trim('/').substringBefore('/')
            if (id.isNotEmpty()) return "$host/$id"
        }
        return host
    }

    /**
     * The one quiet line above the first lyric and under the last (old Lyrics.sourceLine, user 12-02 "가사 맨 위에 출처
     * 표기하게 하자", "가사 끝날때도 출처 표기"): "가사 LRCLIB · 번역 tistory.com"; the translation part left out when there
     * is none or it is the lyrics' own source. [lyricsLabel] / [transLabel]: "가사 %s" / "번역 %s". Null: no source.
     */
    fun sourceLine(l: Lyrics?, lyricsLabel: (String) -> String, transLabel: (String) -> String): String? {
        if (l == null || l.source.isEmpty()) return null
        val name = siteName(l.page)
        var lyr = l.source.split(" · ").last()
        if (name != null && (lyr == "Web" || lyr == "Tistory")) lyr = name
        var ts = translationSource(l)
        if (ts != null && name != null) ts = ts.replaceFirst(Regex("^(?:Web|Tistory)(?= \\+|$)"), Regex.escapeReplacement(name))
        var line = lyricsLabel(lyr)
        if (ts != null && ts != lyr && ts != l.source) line += " · " + transLabel(ts)
        return line
    }

    /** [picked]: [LyricsLink.picked], the synced lyrics and the filled lines picked by hand. */
    fun of(l: Lyrics, picked: Pair<String?, String?>): Info =
        Info(l.source.ifEmpty { "?" }, translationSource(l), listOfNotNull(picked.first, picked.second).joinToString(" / ").ifEmpty { null })

    /** What "이 내용 복사" copies: the song, then the sheet's lines. */
    fun text(title: String, artist: String, lines: List<String>): String = (listOf("$title / $artist") + lines).joinToString("\n") + "\n"
}
