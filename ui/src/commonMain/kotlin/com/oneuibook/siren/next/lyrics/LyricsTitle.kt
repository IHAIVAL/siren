package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.GeniusHit
import com.oneuibook.siren.next.core.ffi.titleIsJapanese
import com.oneuibook.siren.next.core.ffi.titleIsLatinOnly
import com.oneuibook.siren.next.core.ffi.titleOwn
import com.oneuibook.siren.next.core.ffi.titleOwnInGenius
import com.oneuibook.siren.next.core.ffi.titleReadsSame
import com.oneuibook.siren.next.core.wire
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import com.oneuibook.siren.next.core.ffi.Found

/**
 * A song's title in its own script when Spotify gives it in Latin letters (old LyricsTitle, user 12-01: "ado의 ibara면
 * 등록명은 일본어라 못읽거든? 이거 좀 어케 해봐"). Namuwiki names a Japanese song's article in Japanese, so "Ibara(Ado)"
 * finds nothing. The title is looked up once per song and remembered (`files/lyrics_titles.json`):
 *  1. Genius (when it is on): its song titles are written "原題 (Romanized)"; the part in brackets must be this title.
 *  2. NetEase, then QQ Music: a song by the same artist whose title is in kana or kanji, and either reads the same as this
 *     title (kana and romaji both turned into Hangul, [Romaji]) or is as long as this recording (within 2 s).
 * A song none of them knows is remembered as "none" for [NONE_TTL_MS], then asked again.
 *
 * Used by Namuwiki (the own-script title first), the web search and YouTube's (search words), the lyric-video reading,
 * and the link sheet's Namuwiki article guess.
 */
object LyricsTitle {
    const val NONE_TTL_MS = 14L * 24 * 3600 * 1000
    const val FILE = "lyrics_titles.json"

    /** Where the titles are asked: set by the app. */
    class Lookup(val genius: Genius?, val geniusOn: () -> Boolean, val netease: SyncProvider?, val qq: SyncProvider?)

    /** The remembered titles' file (the app's files folder); null: nothing kept (tests that don't care). */
    @Volatile var file: File? = null
    @Volatile var lookup: Lookup? = null
    @Volatile var now: () -> Long = System::currentTimeMillis

    private val lock = Any()
    /** id → [title, source] or ["", time] for none. */
    private var map: HashMap<String, Array<String>>? = null

    /** A title worth looking up: only Latin letters (and digits, spaces, punctuation). */
    fun isLatinOnly(title: String?): Boolean = titleIsLatinOnly(title.wire())

    fun isJapaneseTitle(s: String?): Boolean = titleIsJapanese(s.wire())

    /** The remembered title, null when not looked up yet (or "none" has expired), "" when there is none. */
    fun cached(trackId: String?): String? {
        if (trackId.isNullOrEmpty()) return null
        synchronized(lock) {
            val e = loaded()[trackId] ?: return null
            if (e[0].isNotEmpty()) return e[0]
            val at = e.getOrNull(1)?.toLongOrNull() ?: 0L
            return if (now() - at < NONE_TTL_MS) "" else null
        }
    }

    /** The remembered own-script title, or null (none, or not looked up yet). */
    fun known(trackId: String?): String? = cached(trackId)?.ifEmpty { null }

    /** Where the remembered title came from ("Genius", "NetEase", "QQ Music"). */
    fun cachedSource(trackId: String?): String? = synchronized(lock) {
        val e = loaded()[trackId ?: return null] ?: return null
        if (e[0].isEmpty()) null else e.getOrNull(1)
    }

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
        remember(trackId, found, src)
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
    fun reload() { synchronized(lock) { map = null } }

    /** Settings > Lyrics' "가사 캐시 비우기": the remembered titles go too. */
    fun clear() {
        synchronized(lock) {
            map = HashMap()
            runCatching { file?.delete() }
        }
    }

    private fun loaded(): HashMap<String, Array<String>> {
        map?.let { return it }
        val m = HashMap<String, Array<String>>()
        runCatching {
            val f = file
            if (f != null && f.isFile) {
                val o = JSONObject(f.readText())
                for (k in o.keys()) {
                    val a = o.optJSONArray(k) ?: continue
                    m[k] = arrayOf(a.optString(0, ""), a.optString(1, ""))
                }
            }
        }
        map = m
        return m
    }

    private fun remember(id: String, title: String?, src: String) = synchronized(lock) {
        val m = loaded()
        m[id] = if (title != null) arrayOf(title, src) else arrayOf("", now().toString())
        runCatching {
            val o = JSONObject()
            for ((k, v) in m) o.put(k, JSONArray().put(v[0]).put(v[1]))
            file?.let { it.parentFile?.mkdirs(); it.writeText(o.toString()) }
        }
    }
}
