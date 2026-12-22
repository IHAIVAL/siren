package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.trailAdd
import com.oneuibook.siren.next.core.ffi.trailBegin
import com.oneuibook.siren.next.core.ffi.trailOf
import com.oneuibook.siren.next.core.ffi.trailSite
import com.oneuibook.siren.next.core.ffi.trailTally
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.core.ffi.Step as CoreStep
import com.oneuibook.siren.next.core.ffi.What as CoreWhat

/**
 * What each lyrics source answered for a song in this run (0.0.7 feedback 12, "가사출처 자세히": old Lyrics / LyricsWeb /
 * LyricsGenius diag, shown under "자세히 보기" in the lyrics source sheet). Kept in memory for the last 16 songs
 * (core/siren-lyrics, find/trail.rs: the core's lookups write it).
 */
object LyricsTrail {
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

    /** A new lookup of the song [key] starts: what was kept for it goes. */
    fun begin(key: String) = trailBegin(key.wire())

    fun add(key: String?, s: Step) {
        if (key != null) trailAdd(key.wire(), CoreStep(s.source.wire(), CoreWhat.valueOf(s.what.name), s.detail?.wire(), s.ms))
    }

    fun of(key: String): List<Step>? = trailOf(key.wire())?.map { Step(it.source, What.valueOf(it.what.name), it.detail, it.ms) }

    /**
     * Per source of [ids], over the songs kept (b84, user 12-12 "싱크 출처 제거해도 되는걸 찾아"): how often its answer
     * was shown, how often it answered but another's was better, found nothing, or was not waited for. One line each,
     * for the self-test.
     */
    fun tally(ids: List<String>): String = trailTally(ids)

    /** One step in a line for the self test: "namu: NONE · not this song's article · 2.1 s". */
    fun line(s: Step): String = s.source + ": " + s.what + (s.detail?.let { " · $it" } ?: "") + (if (s.ms >= 0) " · " + String.format(java.util.Locale.ROOT, "%.1f s", s.ms / 1000f) else "")

    /** A page's site for the sheet: its host and, on a blog host, the blog's own name ("blog.naver.com/someone"). */
    fun site(url: String?): String? = url?.let { trailSite(it.wire()) }
}
