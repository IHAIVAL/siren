package com.oneuibook.siren.next.browse

/**
 * What the search page asks while a term is typed and not yet sent (b83 round item 2, "결과 미리보기", like Apple
 * Music), and the order of its rows ([SearchUi] puts the page together). No drawing here.
 *
 * Asking is kept light (API diet): this device's songs at once; the other sources once, [WAIT_MS] after the last key
 * (Spotify's developer API [WAIT_DEVELOPER_MS]), only from [asks], and Spotify not while [ENOUGH] rows it gave for the
 * letters before still fit; a newer term drops what an older one still waits for. Spotify is asked with the same address as
 * the search sent with Enter ([SearchState.PATH]), so its kept answer serves that search too; YouTube
 * Music's answers are kept here ([ytm]) for the same reason.
 */
object SearchPeek {
    /** After the last key, how long the page waits before asking a source over the network. */
    const val WAIT_MS = 400L

    /** As [WAIT_MS], when Spotify's developer API would be asked: its web player's page is not up (search speed plan R3). */
    const val WAIT_DEVELOPER_MS = 600L

    /** So many rows of a shorter term's kept answer that fit the letters typed since are the preview: nothing is asked. */
    const val ENOUGH = 5

    /** The shorter terms [q] was typed over whose answers may be kept, the longest first. */
    fun shorter(q: String): List<String> = q.trim().let { t -> (t.length - 1 downTo 1).map { t.take(it).trim() }.distinct().filter(::asks) }

    /** Whether [q] is in one of a row's [names] (its title, its artist), case and spaces ignored. */
    fun fits(q: String, vararg names: String): Boolean {
        fun flat(s: String) = s.lowercase().filterNot(Char::isWhitespace)
        val t = flat(q)
        return names.any { flat(it).contains(t) }
    }

    /** Suggested terms over the typing list's rows. */
    const val SUGGESTIONS = 2

    /**
     * Whether [q] is long enough to ask a source over the network: two letters, or one Hangul syllable, kana or CJK
     * ideograph (a lone Korean consonant still being composed is not asked).
     */
    fun asks(q: String): Boolean {
        val t = q.trim()
        return t.length >= 2 || t.any(::wide)
    }

    private fun wide(c: Char): Boolean = when (Character.UnicodeBlock.of(c)) {
        Character.UnicodeBlock.HANGUL_SYLLABLES, Character.UnicodeBlock.HIRAGANA, Character.UnicodeBlock.KATAKANA,
        Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS, Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A -> true
        else -> false
    }

    /**
     * The suggestion rows: the first suggestions other than the typed term (it is in the field already, S2), once each,
     * case ignored; while there are too few, the typed term leads.
     */
    fun suggestions(q: String, found: List<String>): List<String> {
        val t = q.trim()
        val others = found.map { it.trim() }.filter { it.isNotEmpty() && !it.equals(t, ignoreCase = true) }.distinctBy { it.lowercase() }.take(SUGGESTIONS)
        return if (others.size == SUGGESTIONS || t.isEmpty()) others else listOf(t) + others
    }

    /** How many of each kind a source shows. */
    data class Shape(val songs: Int, val albums: Int, val artists: Int)

    /** Under the typing list's songs: an album and an artist of one source; in all, an album. */
    fun shape(scope: SearchScope): Shape = if (scope == SearchScope.ALL) Shape(2, 1, 0) else Shape(4, 1, 1)

    /**
     * The rows in the order shown: an artist or album named exactly as typed first (the top hit, as Apple Music puts
     * it), then the songs, the album, the artist.
     */
    fun <T> order(q: String, songs: List<T>, albums: List<T>, artists: List<T>, shape: Shape, name: (T) -> String): List<T> {
        val s = songs.take(shape.songs)
        val al = albums.take(shape.albums)
        val ar = artists.take(shape.artists)
        val term = q.trim()
        val top = (ar + al).firstOrNull { name(it).trim().equals(term, ignoreCase = true) }
        return listOfNotNull(top) + (s + al + ar).filter { it !== top }
    }

    /** Answers kept for a while by their address or term, the newest [max]. */
    class Memo<T>(private val max: Int = 16, private val keepMs: Long = 10 * 60_000L, private val now: () -> Long = System::currentTimeMillis) {
        private val kept = LinkedHashMap<String, Pair<Long, T>>()

        @Synchronized fun get(key: String): T? {
            val e = kept[key] ?: return null
            if (now() - e.first > keepMs) { kept.remove(key); return null }
            return e.second
        }

        @Synchronized fun put(key: String, value: T) {
            kept.remove(key)
            kept[key] = now() to value
            while (kept.size > max) kept.remove(kept.keys.first())
        }

        @Synchronized fun clear() = kept.clear()
    }

    /** YouTube Music's search answers by term. */
    val ytm = Memo<com.oneuibook.siren.next.ytm.YtmSearch>()
}
