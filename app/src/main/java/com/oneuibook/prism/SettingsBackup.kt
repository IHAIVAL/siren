package com.oneuibook.prism

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.util.JsonReader
import android.util.JsonToken
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Settings backup (F1 #29, user 2026-12-01): the app's settings to a JSON file the user picks, and back.
 *
 * Never in the file, and never taken from one: sign-ins and keys (Spotify tokens, Last.fm / ListenBrainz, lyrics and
 * translation API keys, anything SecureVault encrypted), the Spotify account and app id, and playback state that
 * belongs to this device (the saved queue, scrobbles not yet sent). After an import the user signs in again.
 * An import only sets the keys it has (a merge), so nothing is lost when the file is older.
 *
 * With "가사도 함께 저장" on (user 2026-12-02, "설정 저장할때 가사데이터도 저장 가능하게") the file also holds the lyrics
 * data: lyrics found ([Lyrics] disk cache), lyrics picked or linked by hand ([LyricsPin]), the burned-in translations read
 * from lyric videos ([LyricsVideoOcr]), machine translations ([LyricsTransMemory]) and original titles ([LyricsTitle]).
 * They go under "lyrics" as file name → text; on the way back only those places and names are written, a song's file only
 * when it is that song's (its id gives its name), and the two shared files are merged into the ones on the phone.
 * The file is read as a stream, so a large lyrics backup is never one string in memory.
 */
object SettingsBackup {
    const val REQ_EXPORT = 79
    const val REQ_IMPORT = 80
    private const val FORMAT = "siren-settings"
    /** Whether a backup holds the lyrics data too (on by default). */
    const val PREF_WITH_LYRICS = "backup_lyrics"
    private const val MAX_BYTES = 512L * 1024 * 1024
    private const val MAX_FILE_CHARS = 4 * 1024 * 1024

    private val EXCLUDED = setOf(
        "access_token", "refresh_token", "expires_at", "granted_scope", "pkce_state", "pkce_verifier",
        "user_id", "user_name", "user_image", "user_product", "user_country", "client_id",
        Scrobbler.K_LF_KEY, Scrobbler.K_LF_SECRET, Scrobbler.K_LF_SESSION, Scrobbler.K_LB_TOKEN, "scrobble_pending",
        "mxm_api_key", LyricsTranslate.KEY_DEEPL, LyricsTranslate.KEY_GOOGLE,
        LyricsTranslate.KEY_PAPAGO_ID, LyricsTranslate.KEY_PAPAGO_SECRET,
    )
    private val SECRET_NAME = Regex("token|secret|session|password|passwd|api_?key|_key$|pkce|cookie|credential")

    /** Whether [key] (with [value]) may go in a backup or come out of one. Pure, for tests. */
    @JvmStatic
    fun allowed(key: String, value: Any?): Boolean {
        if (key.isEmpty() || key in EXCLUDED || key.startsWith("lq_")) return false
        if (SECRET_NAME.containsMatchIn(key.lowercase())) return false
        if (value is String && value.startsWith("enc:")) return false
        return true
    }

    /** The settings in [p] as the backup's JSON. */
    @JvmStatic
    fun export(p: SharedPreferences): JSONObject {
        val out = JSONObject()
        for ((k, v) in p.all.toSortedMap()) {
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
        return JSONObject().put("format", FORMAT).put("version", 1).put("exported", System.currentTimeMillis()).put("prefs", out)
    }

    // ------------------------------------------------------------------------------------------- lyrics data

    /** A folder of per-song files: its name in a backup, where it is on the phone, which file names it holds. */
    private class Folder(val prefix: String, val inCache: Boolean, val dir: String, val names: Regex, val perSong: Boolean)

    private val SONG_FILE = Regex("[0-9a-f]{1,8}_[0-9]{1,5}\\.json")
    private val FOLDERS = listOf(
        Folder("cache/lyrics_v10/", true, "lyrics_v10", SONG_FILE, true),     // lyrics found (Lyrics disk cache)
        Folder("files/lyrics_pin/", false, "lyrics_pin", SONG_FILE, true),    // picked or linked by hand (LyricsPin)
        Folder("cache/lyrics_ocr/", true, "lyrics_ocr", Regex("[A-Za-z0-9_-]{1,200}\\.json"), false),   // LyricsVideoOcr
    )
    /** Single files, merged key by key on the way back. */
    private val SHARED = listOf("lyrics_trans_mem.json", "lyrics_titles.json")

    private fun root(c: Context, inCache: Boolean): File = if (inCache) c.cacheDir else c.filesDir

    /** The lyrics data on the phone: name in a backup → file. */
    @JvmStatic
    fun lyricsFiles(c: Context): List<Pair<String, File>> {
        val out = ArrayList<Pair<String, File>>()
        for (f in FOLDERS) {
            val list = File(root(c, f.inCache), f.dir).listFiles() ?: continue
            for (file in list.sortedBy { it.name }) if (file.isFile && f.names.matches(file.name)) out.add(f.prefix + file.name to file)
        }
        for (n in SHARED) File(c.filesDir, n).let { if (it.isFile) out.add("files/$n" to it) }
        return out
    }

    /** Where a backup's lyrics entry [name] goes on the phone, or null when it is not one of the lyrics places. Pure. */
    @JvmStatic
    fun lyricsTarget(c: Context, name: String): File? {
        for (f in FOLDERS) {
            if (!name.startsWith(f.prefix)) continue
            val n = name.substring(f.prefix.length)
            return if (f.names.matches(n)) File(File(root(c, f.inCache), f.dir), n) else null
        }
        for (n in SHARED) if (name == "files/$n") return File(c.filesDir, n)
        return null
    }

    /** Songs with lyrics in [names] (found or picked; a song with both counts once). */
    private fun songs(names: Collection<String>): Int =
        names.filter { n -> FOLDERS.any { it.perSong && n.startsWith(it.prefix) } }.map { it.substringAfterLast('/') }.toSet().size

    /** Writes the backup to [out]: the settings, and with [withLyrics] the lyrics data. Songs with lyrics in it. */
    @JvmStatic
    fun writeTo(c: Context, out: OutputStream, withLyrics: Boolean): Int {
        val w = out.bufferedWriter(Charsets.UTF_8)
        val head = export(MainActivity.prefs(c)).toString()
        if (!withLyrics) { w.write(head); w.flush(); return 0 }
        w.write(head, 0, head.length - 1)   // (without its closing brace)
        w.write(",\"lyrics\":{")
        val names = ArrayList<String>()
        for ((name, file) in lyricsFiles(c)) {
            val text = try { if (file.length() > MAX_FILE_CHARS) continue else file.readText(Charsets.UTF_8) } catch (_: Exception) { continue }
            if (names.isNotEmpty()) w.write(",")
            w.write(JSONObject.quote(name)); w.write(":"); w.write(JSONObject.quote(text))
            names.add(name)
        }
        w.write("}}")
        w.flush()
        return songs(names)
    }

    /** What an import put in. */
    class Restored(@JvmField val settings: Int, @JvmField val songs: Int)

    /** Reads a backup from [input] into [p] and the lyrics places; null when it isn't a Siren backup. Worker thread. */
    @JvmStatic
    fun readFrom(c: Context, p: SharedPreferences, input: InputStream): Restored? {
        val r = JsonReader(Capped(input).reader(Charsets.UTF_8))
        r.beginObject()
        // (a backup starts with its format, so nothing is written from a file that isn't one)
        if (!r.hasNext() || r.nextName() != "format" || r.peek() != JsonToken.STRING || r.nextString() != FORMAT) return null
        var prefs: JSONObject? = null
        val names = ArrayList<String>()
        while (r.hasNext()) {
            when (r.nextName()) {
                "prefs" -> prefs = readValue(r) as? JSONObject
                "lyrics" -> if (r.peek() == JsonToken.BEGIN_OBJECT) readLyrics(c, r, names) else r.skipValue()
                else -> r.skipValue()
            }
        }
        if (prefs == null && names.isEmpty()) return null
        val n = if (prefs != null) import(p, JSONObject().put("format", FORMAT).put("prefs", prefs)) else 0
        if (names.isNotEmpty()) {
            Lyrics.reloadFromDisk()
            LyricsTransMemory.dropLoaded()
            LyricsTitle.reload()
        }
        return Restored(Math.max(0, n), songs(names))
    }

    private fun readLyrics(c: Context, r: JsonReader, names: MutableList<String>) {
        r.beginObject()
        while (r.hasNext()) {
            val name = r.nextName()
            if (r.peek() != JsonToken.STRING) { r.skipValue(); continue }
            val text = r.nextString()
            val target = lyricsTarget(c, name) ?: continue
            if (text.length > MAX_FILE_CHARS) continue
            try {
                val o = JSONObject(text)
                val body = if (name.startsWith("files/") && SHARED.any { name == "files/$it" }) {
                    // merged: the phone's own entries stay, the backup's are added (and win on the same key)
                    val mine = try { if (target.isFile) JSONObject(target.readText(Charsets.UTF_8)) else JSONObject() } catch (_: Exception) { JSONObject() }
                    for (k in o.keys()) mine.put(k, o.get(k))
                    mine.toString()
                } else {
                    // a song's file only under its own name (its id gives the name)
                    if (FOLDERS.any { it.perSong && name.startsWith(it.prefix) }) {
                        val id = o.optString("id", "")
                        if (id.isEmpty() || Lyrics.fileName(id) != target.name) continue
                    }
                    text
                }
                target.parentFile?.mkdirs()
                val tmp = File(target.parentFile, target.name + ".part")
                tmp.writeText(body, Charsets.UTF_8)
                if (!tmp.renameTo(target)) { tmp.delete(); continue }
                names.add(name)
            } catch (_: Exception) {}
        }
        r.endObject()
    }

    /** One JSON value read from [r] as org.json would give it. */
    private fun readValue(r: JsonReader): Any? = when (r.peek()) {
        JsonToken.BEGIN_OBJECT -> {
            val o = JSONObject()
            r.beginObject()
            while (r.hasNext()) { val k = r.nextName(); o.put(k, readValue(r) ?: JSONObject.NULL) }
            r.endObject()
            o
        }
        JsonToken.BEGIN_ARRAY -> {
            val a = JSONArray()
            r.beginArray()
            while (r.hasNext()) a.put(readValue(r) ?: JSONObject.NULL)
            r.endArray()
            a
        }
        JsonToken.STRING -> r.nextString()
        JsonToken.NUMBER -> r.nextString().let { s -> s.toLongOrNull() ?: s.toDouble() }
        JsonToken.BOOLEAN -> r.nextBoolean()
        JsonToken.NULL -> { r.nextNull(); null }
        else -> { r.skipValue(); null }
    }

    /** Stops a file larger than [MAX_BYTES]. */
    private class Capped(s: InputStream) : FilterInputStream(s) {
        private var n = 0L
        private fun count(k: Int): Int { if (k > 0) { n += k; if (n > MAX_BYTES) throw IOException("too big") }; return k }
        override fun read(): Int = super.read().also { if (it >= 0) count(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = count(super.read(b, off, len))
    }

    /** Puts the settings of a backup [json] into [p]; how many were set, or -1 when it isn't a Siren backup. */
    @JvmStatic
    fun import(p: SharedPreferences, json: JSONObject): Int {
        if (json.optString("format") != FORMAT) return -1
        val src = json.optJSONObject("prefs") ?: return -1
        val ed = p.edit()
        var n = 0
        val keys = src.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val e = src.optJSONObject(k) ?: continue
            if (!e.has("v")) continue
            try {
                when (e.optString("t")) {
                    "b" -> { val v = e.get("v"); if (v !is Boolean || !allowed(k, v)) continue; ed.putBoolean(k, v) }
                    "i" -> { val v = e.get("v"); if (v !is Number || !allowed(k, v)) continue; ed.putInt(k, v.toInt()) }
                    "l" -> { val v = e.get("v"); if (v !is Number || !allowed(k, v)) continue; ed.putLong(k, v.toLong()) }
                    "f" -> { val v = e.get("v"); if (v !is Number || !allowed(k, v)) continue; ed.putFloat(k, v.toFloat()) }
                    "s" -> { val v = e.get("v"); if (v !is String || !allowed(k, v)) continue; ed.putString(k, v) }
                    "set" -> {
                        val a = e.optJSONArray("v") ?: continue
                        val s = HashSet<String>()
                        for (i in 0 until a.length()) a.opt(i).let { if (it is String) s.add(it) }
                        if (!allowed(k, s)) continue
                        ed.putStringSet(k, s)
                    }
                    else -> continue
                }
                n++
            } catch (_: Exception) {}
        }
        ed.commit()
        return n
    }

    /** Asks where to save the backup (the result comes back to MainActivity with [REQ_EXPORT]). */
    @JvmStatic
    fun pickExport(a: Activity) {
        val day = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json").putExtra(Intent.EXTRA_TITLE, "siren-settings-$day.json")
        try { @Suppress("DEPRECATION") a.startActivityForResult(i, REQ_EXPORT) } catch (_: Exception) { Player.toast(R.string.action_failed) }
    }

    /** Asks for a backup file to read ([REQ_IMPORT]). */
    @JvmStatic
    fun pickImport(a: Activity) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream"))
        try { @Suppress("DEPRECATION") a.startActivityForResult(i, REQ_IMPORT) } catch (_: Exception) { Player.toast(R.string.action_failed) }
    }

    /** Writes the backup to the file the user picked. */
    @JvmStatic
    fun write(c: Context, u: Uri) {
        val app = c.applicationContext
        Spotify.IO.execute {
            val withLyrics = MainActivity.prefs(app).getBoolean(PREF_WITH_LYRICS, true)
            val songs = try {
                app.contentResolver.openOutputStream(u, "wt")?.use { writeTo(app, it, withLyrics) } ?: -1
            } catch (_: Exception) { -1 }
            Spotify.MAIN.post {
                val msg = when {
                    songs < 0 -> app.getString(R.string.action_failed)
                    songs > 0 -> app.getString(R.string.backup_saved_lyrics, songs)
                    else -> app.getString(R.string.backup_saved)
                }
                Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Reads the backup the user picked, puts it in, and redraws the app with it. */
    @JvmStatic
    fun read(a: Activity, u: Uri) {
        val app = a.applicationContext
        Spotify.IO.execute {
            val got = try {
                app.contentResolver.openInputStream(u)?.use { readFrom(app, MainActivity.prefs(app), it) }
            } catch (_: Exception) { null }
            Spotify.MAIN.post {
                if (got == null) { Toast.makeText(app, R.string.backup_bad_file, Toast.LENGTH_LONG).show(); return@post }
                val msg = if (got.songs > 0) app.getString(R.string.backup_restored_lyrics, got.settings, got.songs)
                    else app.getString(R.string.backup_restored, got.settings)
                Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
                if (!a.isFinishing && !a.isDestroyed) a.recreate()
            }
        }
    }
}
