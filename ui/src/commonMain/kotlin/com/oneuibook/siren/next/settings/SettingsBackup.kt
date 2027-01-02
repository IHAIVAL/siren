package com.oneuibook.siren.next.settings

import android.content.SharedPreferences
import com.oneuibook.siren.next.core.JsonIn
import com.oneuibook.siren.next.core.JsonIn.Kind
import com.oneuibook.siren.next.core.ffi.fileMerge
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.keep.swapIn
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Settings backup (old SettingsBackup, F1 #29 user 12-01): the app's settings to a JSON file the user picks, and back.
 *
 * Never in the file and never taken from one: sign-ins and keys (Spotify tokens and app id, Last.fm / ListenBrainz,
 * anything [com.oneuibook.siren.next.SecureVault] encrypted, any name that looks like a secret), the accounts' names,
 * and what is this device's own and nobody's choice ([OWN]: its id in Siren 링크, the queue it played, likes and scrobbles
 * not yet sent, rate limits). The phone and the PC read each other's: what only the other kind has stays out ([BackupHere]).
 * After an import the user signs in again. An import only sets the keys it has (a merge), so
 * nothing is lost when the file is older.
 *
 * With "가사도 함께 저장" on (user 12-02) the file also holds the lyrics found (the player's lyrics folder, one file per
 * song named by its id's SHA-1) under "lyrics", file name → text. On the way back only that folder and such names are
 * written, each only when it is JSON. The file is read as a stream, capped at [MAX_BYTES].
 */
class SettingsBackup(
    private val prefs: SharedPreferences,
    private val lyricsDir: File?,
    /** The app's files folder: its lyrics files that are not one per song ([SHARED]) go in the backup too. */
    private val filesDir: File? = null,
) {
    companion object {
        const val FORMAT = "siren-settings"
        const val PREF_WITH_LYRICS = "backup_lyrics"
        const val LYRICS = "cache/lyrics/"
        /**
         * Single files in the files folder (old SHARED): the kept machine translations and the songs' own-script titles.
         * Merged key by key on the way back (the phone's entries stay, the backup's win on the same key).
         */
        val SHARED = listOf(com.oneuibook.siren.next.lyrics.TransMemory.FILE, com.oneuibook.siren.next.lyrics.LyricsTitle.FILE)
        private const val MAX_BYTES = 512L * 1024 * 1024
        private const val MAX_FILE_CHARS = 4 * 1024 * 1024
        private val SONG_FILE = Regex("[0-9a-f]{40}\\.json")

        private val EXCLUDED = setOf(
            "access_token", "refresh_token", "expires_at", "granted_scope", "pkce_state", "pkce_verifier", "give_pkce_state", "give_pkce_verifier", "client_id",
            "update_notified",   // (UpdateNotice.PREF_TOLD: only the phone has it)
            "lastfm_api_key", "lastfm_secret", "mt_deepl_key", "mt_google_key", "mt_papago_id", "mt_papago_secret", "lastfm_session", "lastfm_user", "listenbrainz_token", "listenbrainz_user", "scrobble_pending",
        )

        /**
         * This device's own state among the settings, no choice of the user's (12-25): files made before then have it, so it
         * is left out on the way back too. A new key that is no choice goes here.
         */
        private val OWN = setOf(
            // Siren 링크: two devices with one id take each other for themselves, and neither lists the other
            "link_id", "link_name",
            // the device it is the remote of
            "link_remote",
            // the devices of its group, as they told of themselves, when it was last the same as one of them, and where each was
            "link_friends", "link_met", "link_synced", "link_places",
            // whether this PC waits for others to come to it (it opens a port, and Windows asks about that)
            "link_listen",
            // whether this phone is in reach while nobody uses it (a notification stays, and it costs battery)
            "link_stays",
            // whether this device looks as the others do, and when each look was set here
            LookShare.PREF, LookShare.TIMES,
            // the queue it played last and what was heard on it (a song of the phone is a number that is another song elsewhere)
            "mixed_queue", "home_seen", "home_heard_app", "home_heard_all",
            // the signed-in accounts: likes not yet sent, what is known of their likes, who they are, what they were told
            "pending_likes", "ytm_likes_pending", "liked_known", "likes_taken_from_spotify", "likes_ytm_at",
            "ytm_account_name", "ytm_account_photo", "asked_streaming", "genre_covers",
            // Spotify's limits as met here
            "api_refused",
            // when something last ran here, and what was done or shown once
            "update_last", "pregen_last", "selftest_last", "browse_reset", "artist_releases_reset", "tour_seen_v2", "news_seen", com.oneuibook.siren.next.browse.StartPage.SEEN,
            // the names of the user's font files, which stay on this device, and the mark while one is read
            *Fonts.OWN.toTypedArray(),
            // the permission was refused on this phone
            "output_nearby_denied",
            // Spotify 무손실 (the phone's own code: its names are held to these by LosslessRowTest): when its age was told, and whether a song ever came lossless to this phone
            "lossless_age_told", "lossless_came",
            // (and its switch: the program, the key and the account are on this phone alone)
            "spotify_lossless", "spotify_lossless_id", "spotify_lossless_even",
        )
        /** The same by the start of the name: the phone's queue, Spotify's limits, what its web page last asked, how often sign-ins went over. */
        private val OWN_START = listOf("lq_", "api_day", "rate_", "open_hash_", "open_vars_", "handover_")

        private val SECRET_NAME = Regex("token|secret|session|password|passwd|api_?key|_key$|pkce|cookie|credential")

        /** Whether [key] (with [value]) may go in a backup or come out of one. */
        fun allowed(key: String, value: Any?): Boolean {
            if (key.isEmpty() || key in EXCLUDED || key in OWN || OWN_START.any(key::startsWith)) return false
            if (SECRET_NAME.containsMatchIn(key.lowercase())) return false
            // (the phone's SecureVault and the PC's)
            if (value is String && (value.startsWith("enc:") || value.startsWith("pc1:"))) return false
            return BackupHere.has(key)
        }
    }

    class Restored(val settings: Int, val songs: Int)

    fun withLyrics() = prefs.getBoolean(PREF_WITH_LYRICS, true)
    fun setWithLyrics(on: Boolean) = prefs.edit().putBoolean(PREF_WITH_LYRICS, on).apply()

    /** The settings as the backup's JSON. */
    fun export(now: Long = System.currentTimeMillis()): JSONObject {
        val out = JSONObject()
        for ((k, v) in prefs.all.toSortedMap()) {
            if (!allowed(k, v)) continue
            val e = JSONObject()
            when (v) {
                is Boolean -> e.put("t", "b").put("v", v)
                is Int -> e.put("t", "i").put("v", v)
                is Long -> e.put("t", "l").put("v", v)
                is Float -> e.put("t", "f").put("v", v.toDouble())
                is String -> e.put("t", "s").put("v", v)
                is Set<*> -> e.put("t", "set").put("v", JSONArray(v.filterIsInstance<String>().sorted()))
                else -> continue
            }
            out.put(k, e)
        }
        return JSONObject().put("format", FORMAT).put("version", 1).put("exported", now).put("prefs", out)
    }

    private fun lyricsFiles(): List<File> = lyricsDir?.listFiles()?.filter { it.isFile && SONG_FILE.matches(it.name) }?.sortedBy { it.name }.orEmpty()

    /** Writes the backup to [out]: the settings and, with [withLyrics], the lyrics. Songs with lyrics in it. */
    fun writeTo(out: OutputStream, withLyrics: Boolean = withLyrics()): Int {
        val w = out.bufferedWriter(Charsets.UTF_8)
        val head = export().toString()
        if (!withLyrics) { w.write(head); w.flush(); return 0 }
        w.write(head, 0, head.length - 1)   // (without its closing brace)
        w.write(",\"lyrics\":{")
        var n = 0
        var wrote = false
        for (f in lyricsFiles()) {
            val text = runCatching { if (f.length() > MAX_FILE_CHARS) null else f.readText() }.getOrNull() ?: continue
            if (wrote) w.write(",")
            w.write(JSONObject.quote(LYRICS + f.name)); w.write(":"); w.write(JSONObject.quote(text))
            n++; wrote = true
        }
        // (the shared files are no song's: they don't count)
        for (name in SHARED) {
            val f = filesDir?.let { File(it, name) }?.takeIf { it.isFile && it.length() <= MAX_FILE_CHARS } ?: continue
            val text = runCatching { f.readText() }.getOrNull() ?: continue
            if (wrote) w.write(",")
            w.write(JSONObject.quote("files/$name")); w.write(":"); w.write(JSONObject.quote(text))
            wrote = true
        }
        w.write("}}")
        w.flush()
        return n
    }

    /** Reads a backup from [input]; null when it isn't a Siren backup. Off the main thread. */
    fun readFrom(input: InputStream): Restored? {
        val r = JsonIn(Capped(input).reader(Charsets.UTF_8))
        return runCatching {
            r.beginObject()
            if (!r.hasNext() || r.nextName() != "format" || r.peek() != Kind.STRING || r.nextString() != FORMAT) return null
            var p: JSONObject? = null
            var songs = 0
            while (r.hasNext()) when (r.nextName()) {
                "prefs" -> p = readValue(r) as? JSONObject
                "lyrics" -> if (r.peek() == Kind.OBJECT) songs = readLyrics(r) else r.skipValue()
                else -> r.skipValue()
            }
            if (p == null && songs == 0) return null
            Restored(if (p != null) maxOf(0, import(JSONObject().put("format", FORMAT).put("prefs", p))) else 0, songs)
        }.getOrNull()
    }

    private fun readLyrics(r: JsonIn): Int {
        var n = 0
        r.beginObject()
        while (r.hasNext()) {
            val name = r.nextName()
            if (r.peek() != Kind.STRING) { r.skipValue(); continue }
            val text = r.nextString()
            if (name.startsWith("files/")) { shared(name.removePrefix("files/"), text); continue }
            val dir = lyricsDir ?: continue
            if (!name.startsWith(LYRICS) || !SONG_FILE.matches(name.removePrefix(LYRICS)) || text.length > MAX_FILE_CHARS) continue
            if (runCatching { JSONObject(text) }.isFailure) continue
            val target = File(dir, name.removePrefix(LYRICS))
            runCatching {
                dir.mkdirs()
                val tmp = File(dir, target.name + ".part")
                tmp.writeText(text)
                // (over the one that is there: renameTo does not on Windows)
                if (runCatching { tmp.swapIn(target) }.isSuccess) n++ else tmp.delete()
            }
        }
        r.endObject()
        return n
    }

    /** A shared file from a backup, merged into the phone's ([SHARED]); then read again by its owner. */
    private fun shared(name: String, text: String) {
        val dir = filesDir ?: return
        if (name !in SHARED || text.length > MAX_FILE_CHARS) return
        if (!fileMerge(File(dir, name).absolutePath.wire(), text.wire())) return
        if (name == com.oneuibook.siren.next.lyrics.LyricsTitle.FILE) com.oneuibook.siren.next.lyrics.LyricsTitle.reload()
        if (name == com.oneuibook.siren.next.lyrics.TransMemory.FILE) com.oneuibook.siren.next.lyrics.TransMemory.reload()
    }

    private fun readValue(r: JsonIn): Any? = when (r.peek()) {
        Kind.OBJECT -> JSONObject().also { o -> r.beginObject(); while (r.hasNext()) { val k = r.nextName(); o.put(k, readValue(r) ?: JSONObject.NULL) }; r.endObject() }
        Kind.ARRAY -> JSONArray().also { a -> r.beginArray(); while (r.hasNext()) a.put(readValue(r) ?: JSONObject.NULL); r.endArray() }
        Kind.STRING -> r.nextString()
        Kind.NUMBER -> r.nextString().let { s -> s.toLongOrNull() ?: s.toDouble() }
        Kind.BOOLEAN -> r.nextBoolean()
        Kind.NULL -> { r.nextNull(); null }
        else -> { r.skipValue(); null }
    }

    private class Capped(s: InputStream) : FilterInputStream(s) {
        private var n = 0L
        private fun count(k: Int): Int { if (k > 0) { n += k; if (n > MAX_BYTES) throw IOException("too big") }; return k }
        override fun read(): Int = super.read().also { if (it >= 0) count(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = count(super.read(b, off, len))
    }

    /** Puts the settings of a backup [json] in; how many were set, or -1 when it isn't a Siren backup. */
    fun import(json: JSONObject): Int {
        if (json.optString("format") != FORMAT) return -1
        val src = json.optJSONObject("prefs") ?: return -1
        val ed = prefs.edit()
        var n = 0
        for (k in src.keys()) {
            val e = src.optJSONObject(k) ?: continue
            if (!e.has("v")) continue
            val v = e.get("v")
            if (k == Ground.OLD) { if (!src.has(Ground.PREF)) { Ground.fromOld(ed, v); n++ }; continue }
            val ok = runCatching {
                when (e.optString("t")) {
                    "b" -> (v is Boolean && allowed(k, v)).also { if (it) ed.putBoolean(k, v as Boolean) }
                    "i" -> (v is Number && allowed(k, v)).also { if (it) ed.putInt(k, (v as Number).toInt()) }
                    "l" -> (v is Number && allowed(k, v)).also { if (it) ed.putLong(k, (v as Number).toLong()) }
                    "f" -> (v is Number && allowed(k, v)).also { if (it) ed.putFloat(k, (v as Number).toFloat()) }
                    "s" -> (v is String && allowed(k, v)).also { if (it) ed.putString(k, v as String) }
                    "set" -> {
                        val a = v as? JSONArray
                        val s = HashSet<String>()
                        if (a != null) for (i in 0 until a.length()) a.opt(i).let { if (it is String) s.add(it) }
                        (a != null && allowed(k, s)).also { if (it) ed.putStringSet(k, s) }
                    }
                    else -> false
                }
            }.getOrDefault(false)
            if (ok) n++
        }
        ed.commit()
        return n
    }
}
