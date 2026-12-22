package com.oneuibook.siren.next.lyrics

/**
 * The words that lie beside a song on the user's own music server ("01 - Song.lrc"; docs/NETWORK_SOURCES_PLAN.md 8): the
 * first source for that song when they are timed, since the user put them there for this very file; without times they
 * are used only when no provider has synced ones.
 */
object FileWords {
    private val TIME = Regex("(?m)^\\s*\\[\\d{1,3}:\\d{1,2}([.:]\\d{1,3})?]")

    /** [text]'s lyrics, named [label]; [wantKorean]: a Korean line at the same time as a line is its translation. */
    fun of(text: String?, label: String, durationMs: Long, wantKorean: Boolean): Lyrics? {
        if (text.isNullOrBlank()) return null
        val timed = TIME.containsMatchIn(text)
        val r = (if (timed) LyricsText.parse(text, null) else LyricsText.parse(null, text))?.takeIf { it.lines.isNotEmpty() } ?: return null
        val l = r.copy(source = label, srcDurationMs = durationMs)
        return if (wantKorean && l.synced) LyricsText.mergeDualKorean(l) else l
    }

    /** [file]'s timed words, else what [find] gets, else [file]'s words without times. */
    fun first(file: Lyrics?, find: () -> Lyrics?): Lyrics? = file?.takeIf { it.synced } ?: find() ?: file
}
