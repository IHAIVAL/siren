package com.oneuibook.prism

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * A song's title in its own script when Spotify gives it in Latin letters (user 2026-12-01: "ado의 ibara면 등록명은
 * 일본어라 못읽거든? 이거 좀 어케 해봐"). Namuwiki names a Japanese song's article in Japanese, so "Ibara(Ado)" finds
 * nothing. The title is looked up once per song and remembered (`files/lyrics_titles.json`):
 *  1. Genius (when it is on): its song titles are written "原題 (Romanized)"; the part in brackets must be this title.
 *  2. NetEase, then QQ Music: a song by the same artist whose title is in kana or kanji, and either reads the same as this
 *     title (kana and romaji both turned into Hangul, [LyricsPron]) or is as long as this recording (within [SAME_MS]).
 * A song none of them knows is remembered as "none" for [NONE_TTL_MS], then asked again.
 */
object LyricsTitle {
    const val SAME_MS = 2000L
    const val NONE_TTL_MS = 14L * 24 * 3600 * 1000
    private const val FILE = "lyrics_titles.json"
    private val lock = Any()
    /** id → [title, source] or ["", time] for none. */
    private var map: HashMap<String, Array<String>>? = null
    @JvmStatic var dirForTest: File? = null

    /** A title worth looking up: only Latin letters (and digits, spaces, punctuation). */
    @JvmStatic
    fun isLatinOnly(title: String?): Boolean {
        if (title.isNullOrBlank()) return false
        var letters = 0
        for (ch in title) {
            if (!Character.isLetter(ch)) continue
            letters++
            if (Character.UnicodeScript.of(ch.code) != Character.UnicodeScript.LATIN) return false
        }
        return letters >= 2
    }

    @JvmStatic
    fun isJapaneseTitle(s: String?): Boolean =
        s != null && s.any { (it in 'ぁ'..'ヺ') || (it in '一'..'鿿') || (it in '㐀'..'䶿') } && !Lyrics.hasHangul(s)

    /** The remembered title, null when not looked up yet (or "none" has expired), "" when there is none. */
    @JvmStatic
    fun cached(trackId: String?): String? {
        if (trackId == null) return null
        synchronized(lock) {
            val e = loaded()[trackId] ?: return null
            if (e[0].isNotEmpty()) return e[0]
            val at = e.getOrNull(1)?.toLongOrNull() ?: 0L
            return if (System.currentTimeMillis() - at < NONE_TTL_MS) "" else null
        }
    }

    /** Where the remembered title came from ("Genius", "NetEase", "QQ Music"), for the diagnostic. */
    @JvmStatic
    fun cachedSource(trackId: String?): String? = synchronized(lock) {
        val e = loaded()[trackId ?: return null] ?: return null
        if (e[0].isEmpty()) null else e.getOrNull(1)
    }

    /**
     * Looks the title up (worker thread) and remembers the answer. Null when nothing matched. Only for a Latin title;
     * a remembered answer is returned without asking again.
     */
    @JvmStatic
    fun resolve(t: Player.Track, log: StringBuilder?): String? {
        val id = t.id ?: return null
        cached(id)?.let { return it.ifEmpty { null } }
        val title = Lyrics.cleanTitle(t.name ?: "")
        if (!isLatinOnly(title)) return null
        val artist = Lyrics.primaryArtist(t.artist)
        var found: String? = null
        var src = ""
        try {
            if (LyricsGenius.enabled(Img.appContext)) {
                found = LyricsGenius.originalTitle(artist, title)
                if (found != null) src = "Genius"
            }
            if (found == null) {
                found = pick(title, artist, t.duration, LyricsSearch.netEaseSongs("$artist $title"))
                if (found != null) src = "NetEase"
            }
            if (found == null) {
                found = pick(title, artist, t.duration, LyricsSearch.qqParse(LyricsNet.get(
                    "https://c.y.qq.com/soso/fcgi-bin/client_search_cp?w=" + Spotify.enc("$artist $title") + "&p=1&n=8&format=json", 5500)))
                if (found != null) src = "QQ Music"
            }
        } catch (e: Exception) {
            log?.append("title lookup: no answer (" + e.message + ")\n")
            return null   // not remembered: no answer is not "none"
        }
        remember(id, found, src)
        log?.append("title: " + title + " → " + (found ?: "not found") + (if (found != null) " ($src)" else "") + "\n")
        return found
    }

    /** The search hit that is this song in its own script, or null. */
    @JvmStatic
    fun pick(title: String, artist: String, durMs: Long, cands: List<LyricsCandidate>): String? {
        var byLength: String? = null
        for (c in cands) {
            if (!isJapaneseTitle(c.title) || !c.artist.split(", ").any { Lyrics.sameArtist(artist, it) }) continue
            val own = Lyrics.cleanTitle(c.title)
            if (readsSame(title, own)) return own
            if (byLength == null && durMs > 0 && c.durationMs > 0 && Math.abs(durMs - c.durationMs) <= SAME_MS) byLength = own
        }
        return byLength
    }

    /** "Ibara" and "イバラ": the same in Hangul. Kanji can't be read, so only kana titles compare. */
    @JvmStatic
    fun readsSame(latin: String, japanese: String): Boolean {
        val a = LyricsPron.romajiToHangul(latin) ?: return false
        val b = LyricsPron.kanaToHangul(japanese) ?: return false
        return Lyrics.norm(a) == Lyrics.norm(b)
    }

    /** Read again from the file next time (a backup was put in). */
    @JvmStatic
    fun reload() { synchronized(lock) { map = null } }

    @JvmStatic
    fun clear(c: Context?) {
        synchronized(lock) {
            map = HashMap()
            file(c)?.delete()
        }
    }

    private fun file(c: Context?): File? {
        dirForTest?.let { return File(it, FILE) }
        val ctx = c ?: Img.appContext ?: return null
        return File(ctx.filesDir, FILE)
    }

    private fun loaded(): HashMap<String, Array<String>> {
        map?.let { return it }
        val m = HashMap<String, Array<String>>()
        try {
            val f = file(null)
            if (f != null && f.exists()) {
                val o = JSONObject(f.readText())
                for (k in o.keys()) {
                    val a = o.optJSONArray(k) ?: continue
                    m[k] = arrayOf(a.optString(0, ""), a.optString(1, ""))
                }
            }
        } catch (_: Exception) {}
        map = m
        return m
    }

    private fun remember(id: String, title: String?, src: String) = synchronized(lock) {
        val m = loaded()
        m[id] = if (title != null) arrayOf(title, src) else arrayOf("", System.currentTimeMillis().toString())
        try {
            val o = JSONObject()
            for ((k, v) in m) o.put(k, org.json.JSONArray().put(v[0]).put(v[1]))
            file(null)?.writeText(o.toString())
        } catch (_: Exception) {}
    }
}
