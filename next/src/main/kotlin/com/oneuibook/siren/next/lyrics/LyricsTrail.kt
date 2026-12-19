package com.oneuibook.siren.next.lyrics

/**
 * What each lyrics source answered for a song in this run (0.0.7 feedback 12, "가사출처 자세히": old Lyrics / LyricsWeb /
 * LyricsGenius diag, shown under "자세히 보기" in the lyrics source sheet). Kept in memory for the last [KEEP] songs.
 */
object LyricsTrail {
    const val KEEP = 16

    enum class What {
        /** Its answer is what the song shows. */
        USED,
        /** It had lyrics, another source's were better. */
        OTHER,
        NONE,
        TIMEOUT,
        /** It found nothing for this song lately and was not asked ([Misses]). */
        SKIPPED,
        /** Not waited for: another source's answer settled it first (2.0.0 b68 Q2). */
        CUT,
    }

    /**
     * [source]: the provider's id (as in Settings > Lyrics); [detail]: "word" / "line" / "plain" sync, or a web page's
     * site; [ms]: how long it took (2.0.0 b68 Q6; −1 unknown).
     */
    data class Step(val source: String, val what: What, val detail: String? = null, val ms: Long = -1) {
        // (the time is not part of what a source answered: two answers alike are the same step whatever they took)
        override fun equals(other: Any?): Boolean = other is Step && other.source == source && other.what == what && other.detail == detail
        override fun hashCode(): Int = (source.hashCode() * 31 + what.hashCode()) * 31 + (detail?.hashCode() ?: 0)
    }

    private val kept = object : LinkedHashMap<String, MutableList<Step>>(KEEP, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, MutableList<Step>>) = size > KEEP
    }

    /** A new lookup of the song [key] starts: what was kept for it goes. */
    fun begin(key: String) = synchronized(kept) { kept[key] = ArrayList() }

    fun add(key: String?, s: Step) {
        if (key == null) return
        synchronized(kept) { kept.getOrPut(key) { ArrayList() } += s }
    }

    /** [source]'s last answer becomes the one the song shows (the best of several that covered too little, [Fill.run]). */
    fun mark(key: String?, source: String) {
        if (key == null) return
        synchronized(kept) {
            val l = kept[key] ?: return
            val i = l.indexOfLast { it.source == source && it.what == What.OTHER }
            if (i >= 0) l[i] = l[i].copy(what = What.USED)
        }
    }

    fun of(key: String): List<Step>? = synchronized(kept) { kept[key]?.toList() }

    /**
     * Per source of [ids], over the songs kept (b84, user 12-12 "싱크 출처 제거해도 되는걸 찾아"): how often its answer
     * was shown, how often it answered but another's was better, found nothing, or was not waited for. One line each,
     * for the self-test.
     */
    fun tally(ids: List<String>): String = synchronized(kept) {
        val songs = kept.values.filter { l -> l.any { it.source in ids } }
        if (songs.isEmpty()) return ""
        ids.joinToString("\n") { id ->
            val st = songs.map { l -> l.lastOrNull { it.source == id }?.what }
            fun n(w: What) = st.count { it == w }
            "$id: shown ${n(What.USED)}, answered ${n(What.USED) + n(What.OTHER)}, nothing ${n(What.NONE)}, " +
                "not waited for ${n(What.CUT) + n(What.TIMEOUT)}, skipped ${n(What.SKIPPED)} (of ${songs.size} songs)"
        }
    }

    /** One step in a line for the self test: "namu: NONE · not this song's article · 2.1 s". */
    fun line(s: Step): String = s.source + ": " + s.what + (s.detail?.let { " · $it" } ?: "") + (if (s.ms >= 0) " · " + String.format(java.util.Locale.ROOT, "%.1f s", s.ms / 1000f) else "")

    /** A synced provider's answer in a word: word sync, line sync, or plain lyrics. */
    fun syncKind(l: Lyrics): String = when { l.wordSynced -> "word"; l.synced -> "line"; else -> "plain" }

    /** A page's site for the sheet: its host and, on a blog host, the blog's own name ("blog.naver.com/someone"). */
    fun site(url: String?): String? {
        url ?: return null
        val u = runCatching { java.net.URI(url) }.getOrNull() ?: return null
        val host = u.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return null
        val first = (u.rawPath ?: "").trim('/').substringBefore('/')
        return if (host == "blog.naver.com" && first.isNotEmpty()) "$host/$first" else host
    }
}
