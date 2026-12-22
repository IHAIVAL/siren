package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.GeniusHit
import com.oneuibook.siren.next.core.ffi.TitleFile
import com.oneuibook.siren.next.core.ffi.titleIsJapanese
import com.oneuibook.siren.next.core.ffi.titleIsLatinOnly
import com.oneuibook.siren.next.core.ffi.titleOwn
import com.oneuibook.siren.next.core.ffi.titleOwnInGenius
import com.oneuibook.siren.next.core.ffi.titleReadsSame
import com.oneuibook.siren.next.core.wire
import java.io.File
import com.oneuibook.siren.next.core.ffi.Found

/**
 * A song's title in its own script when Spotify gives it in Latin letters (old LyricsTitle, user 12-01: "ado의 ibara면
 * 등록명은 일본어라 못읽거든? 이거 좀 어케 해봐"). Namuwiki names a Japanese song's article in Japanese, so "Ibara(Ado)"
 * finds nothing. The title is looked up once per song and remembered (`files/lyrics_titles.json`):
 *  1. Genius (when it is on): its song titles are written "原題 (Romanized)"; the part in brackets must be this title.
 *  2. NetEase, then QQ Music: a song by the same artist whose title is in kana or kanji, and either reads the same as this
 *     title (kana and romaji both turned into Hangul, [Romaji]) or is as long as this recording (within 2 s).
 * A song none of them knows is remembered as "none" for two weeks, then asked again.
 *
 * Used by Namuwiki (the own-script title first), the web search and YouTube's (search words), the lyric-video reading,
 * and the link sheet's Namuwiki article guess.
 */
object LyricsTitle {
    const val FILE = "lyrics_titles.json"

    /** Where the titles are asked: set by the app. */
    class Lookup(val genius: Genius?, val geniusOn: () -> Boolean, val netease: SyncProvider?, val qq: SyncProvider?)

    private val lock = Any()
    /** The remembered titles' file (the app's files folder); null: nothing kept (tests that don't care). */
    @Volatile var file: File? = null
        set(f) = synchronized(lock) { field = f; kept = null }
    @Volatile var lookup: Lookup? = null
    @Volatile var now: () -> Long = System::currentTimeMillis

    /** The titles and their file (core/siren-lyrics, memory.rs); null: not read yet. */
    private var kept: TitleFile? = null
    private fun open(): TitleFile = synchronized(lock) { kept ?: TitleFile.open(file?.path?.wire()).also { kept = it } }

    /** A title worth looking up: only Latin letters (and digits, spaces, punctuation). */
    fun isLatinOnly(title: String?): Boolean = titleIsLatinOnly(title.wire())

    fun isJapaneseTitle(s: String?): Boolean = titleIsJapanese(s.wire())

    /** The remembered title, null when not looked up yet (or "none" has expired), "" when there is none. */
    fun cached(trackId: String?): String? = if (trackId.isNullOrEmpty()) null else open().get(trackId.wire(), now())

    /** The remembered own-script title, or null (none, or not looked up yet). */
    fun known(trackId: String?): String? = cached(trackId)?.ifEmpty { null }

    /** Where the remembered title came from ("Genius", "NetEase", "QQ Music"). */
    fun cachedSource(trackId: String?): String? = trackId?.let { open().source(it.wire()) }

    /**
     * Looks the title up (worker thread) and remembers the answer. Null when nothing matched. Only for a Latin title;
     * a remembered answer is returned without asking again.
     */
    fun resolve(trackId: String, title: String, artist: String, durationMs: Long, log: StringBuilder? = null): String? {
        if (trackId.isEmpty()) return null
        cached(trackId)?.let { return it.ifEmpty { null } }
        val clean = LyricsText.cleanTitle(title)
        if (!isLatinOnly(clean)) return null
        val l = lookup ?: return null
        val a = LyricsText.primaryArtist(artist)
        var found: String? = null
        var src = ""
        try {
            if (l.genius != null && l.geniusOn()) {
                found = originalTitleIn(a, clean, l.genius.search("$a $clean"))
                if (found != null) src = "Genius"
            }
            if (found == null && l.netease != null) {
                found = pick(clean, a, durationMs, l.netease.candidates("$a $clean"))
                if (found != null) src = "NetEase"
            }
            if (found == null && l.qq != null) {
                found = pick(clean, a, durationMs, l.qq.candidates("$a $clean"))
                if (found != null) src = "QQ Music"
            }
        } catch (e: Exception) {
            log?.append("title lookup: no answer (" + e.message + ")\n")
            return null   // not remembered: no answer is not "none"
        }
        open().put(trackId.wire(), found?.wire(), src, now())
        log?.append("title: " + clean + " → " + (found ?: "not found") + (if (found != null) " ($src)" else "") + "\n")
        return found
    }

    /** [resolve] for a lookup's query ([LyricsQuery.key] is the song). */
    fun resolve(q: LyricsQuery, log: StringBuilder? = null): String? = resolve(q.key, q.title, q.artist, q.durationMs, log)

    /** The search hit that is this song in its own script, or null. */
    fun pick(title: String, artist: String, durMs: Long, cands: List<LyricsCand>): String? =
        titleOwn(title.wire(), artist.wire(), durMs, cands.map { Found(it.title.wire(), it.artist.wire(), it.durationMs) })

    /** "Ibara" and "イバラ": the same in Hangul. Kanji can't be read, so only kana titles compare. */
    fun readsSame(latin: String, japanese: String): Boolean = titleReadsSame(latin.wire(), japanese.wire())

    /** Genius's "原題 (Romanized)" hit by the same artist whose bracketed part is [title] (old LyricsGenius.originalTitleIn). */
    fun originalTitleIn(artist: String, title: String, hits: List<Genius.Hit>): String? =
        titleOwnInGenius(artist.wire(), title.wire(), hits.map { GeniusHit(it.title.wire(), it.artists.wire(), it.translation) })

    /** Read again from the file next time (a backup was put in). */
    fun reload() = synchronized(lock) { kept = null }

    /** Settings > Lyrics' "가사 캐시 비우기": the remembered titles go too. */
    fun clear() = open().clear()
}
