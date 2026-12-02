package com.oneuibook.prism

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

/**
 * Settings backup (F1 #29, user 2026-12-01): the app's settings to a JSON file the user picks, and back.
 *
 * Never in the file, and never taken from one: sign-ins and keys (Spotify tokens, Last.fm / ListenBrainz, lyrics and
 * translation API keys, anything SecureVault encrypted), the Spotify account and app id, and playback state that
 * belongs to this device (the saved queue, scrobbles not yet sent). After an import the user signs in again.
 * An import only sets the keys it has (a merge), so nothing is lost when the file is older.
 */
object SettingsBackup {
    const val REQ_EXPORT = 79
    const val REQ_IMPORT = 80
    private const val FORMAT = "siren-settings"
    private const val MAX_BYTES = 4 * 1024 * 1024

    private val EXCLUDED = setOf(
        "access_token", "refresh_token", "expires_at", "granted_scope", "pkce_state", "pkce_verifier",
        "user_id", "user_name", "user_image", "user_product", "user_country", "client_id",
        Scrobbler.K_LF_KEY, Scrobbler.K_LF_SECRET, Scrobbler.K_LF_SESSION, Scrobbler.K_LB_TOKEN, "scrobble_pending",
        Lyrics.PREF_MXM_KEY, LyricsTranslate.KEY_DEEPL, LyricsTranslate.KEY_GOOGLE,
        LyricsTranslate.KEY_PAPAGO_ID, LyricsTranslate.KEY_PAPAGO_SECRET,
    )
    private val APP_KEYS = listOf("client_id_", "expires_at_", "granted_scope_", "rate_cool", "rate_quota")
    private val SECRET_NAME = Regex("token|secret|session|password|passwd|api_?key|_key$|pkce|cookie|credential")

    /** Whether [key] (with [value]) may go in a backup or come out of one. Pure, for tests. */
    @JvmStatic
    fun allowed(key: String, value: Any?): Boolean {
        if (key.isEmpty() || key in EXCLUDED || key.startsWith("lq_")) return false
        // (the other developer apps' ids, sign-in times and waits (SpotifyApps): this device's, like app 1's)
        if (APP_KEYS.any { key.startsWith(it) }) return false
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
            val ok = try {
                val text = export(MainActivity.prefs(app)).toString(1)
                app.contentResolver.openOutputStream(u, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
            } catch (_: Exception) { false }
            Spotify.MAIN.post { Toast.makeText(app, if (ok) R.string.backup_saved else R.string.action_failed, Toast.LENGTH_SHORT).show() }
        }
    }

    /** Reads the backup the user picked, puts it in, and redraws the app with it. */
    @JvmStatic
    fun read(a: Activity, u: Uri) {
        val app = a.applicationContext
        Spotify.IO.execute {
            val n = try {
                val bytes = app.contentResolver.openInputStream(u)?.use { s ->
                    val buf = java.io.ByteArrayOutputStream()
                    val b = ByteArray(16 * 1024)
                    while (true) {
                        val r = s.read(b)
                        if (r <= 0) break
                        buf.write(b, 0, r)
                        if (buf.size() > MAX_BYTES) throw IllegalArgumentException("too big")
                    }
                    buf.toByteArray()
                }
                if (bytes == null) -1 else import(MainActivity.prefs(app), JSONObject(String(bytes, Charsets.UTF_8)))
            } catch (_: Exception) { -1 }
            Spotify.MAIN.post {
                if (n < 0) { Toast.makeText(app, R.string.backup_bad_file, Toast.LENGTH_LONG).show(); return@post }
                Toast.makeText(app, app.getString(R.string.backup_restored, n), Toast.LENGTH_SHORT).show()
                if (!a.isFinishing && !a.isDestroyed) a.recreate()
            }
        }
    }
}
