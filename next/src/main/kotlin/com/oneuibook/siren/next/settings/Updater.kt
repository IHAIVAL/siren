package com.oneuibook.siren.next.settings

import android.app.Activity
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.ui.unit.IntSize
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.R
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

/**
 * In-app updates from the project's GitHub releases (old Updater, same security: the APK must come from this project's
 * releases over HTTPS, and the downloaded file must carry this app's package name and signing certificate before the
 * system installer sees it). Siren Next's releases are tagged `next-v<version>` until it takes over the old package, so
 * the old app's releases are never offered here. Checks are off the main thread; answers come back on it.
 */
object Updater {
    const val REPO = "IHAIVAL/siren"
    const val TAG_PREFIX = "next-v"
    const val PREF_AUTO = "update_auto"
    private const val DAY = 24L * 60 * 60 * 1000

    /** [sizes]: how large the pictures of its notes are ([ReleaseNotes.sizes]). */
    data class Release(val version: String, val notes: String, val apkUrl: String?, val pageUrl: String?, val sizes: Map<String, IntSize> = emptyMap())

    /** A newer release the last check found: the account popup's update tile shows a dot. */
    @Volatile var known: Release? = null

    /** Tests replace the fetch. */
    @Volatile var fetch: (String) -> String = ::get

    private val main = Handler(Looper.getMainLooper())

    /** Background check, at most once a day, when automatic checks are on (debug builds never: their key differs). */
    fun autoCheck(a: Activity, p: android.content.SharedPreferences, offer: (Release) -> Unit) {
        if (BuildConfig.BUILD_TYPE != "release" || !p.getBoolean(PREF_AUTO, true)) return
        val now = System.currentTimeMillis()
        if (now - p.getLong("update_last", 0) < DAY) return
        p.edit().putLong("update_last", now).apply()
        check { r, _ -> known = r; if (r != null && !a.isFinishing) offer(r) }
    }

    /** [done](newer release or null, error or null). [window]: it is to be offered ([offer]), so its pictures' sizes are asked for. */
    fun check(current: String = BuildConfig.VERSION_NAME, window: Boolean = true, done: (Release?, String?) -> Unit) {
        Thread({
            val res = runCatching { pick(JSONArray(fetch("https://api.github.com/repos/$REPO/releases?per_page=30")), current) }
                .map { r -> if (window) r?.copy(sizes = ReleaseNotes.sizes(r.notes)) else r }
            main.post { done(res.getOrNull(), res.exceptionOrNull()?.let { it.message ?: "error" }) }
        }, "siren-update").start()
    }

    /** The newest `next-v…` release with an APK that is newer than [current]; null when none. */
    fun pick(list: JSONArray, current: String): Release? {
        var best: JSONObject? = null
        var bestV = ""
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            if (o.optBoolean("draft")) continue
            val tag = o.optString("tag_name")
            if (!tag.startsWith(TAG_PREFIX)) continue
            val v = tag.removePrefix(TAG_PREFIX)
            if (parse(v) == null) continue
            if (best == null || newer(v, bestV)) { best = o; bestV = v }
        }
        val o = best ?: return null
        if (!newer(bestV, current)) return null
        val assets = o.optJSONArray("assets") ?: JSONArray()
        val apk = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
            .firstOrNull { it.optString("name").lowercase(Locale.ROOT).endsWith(".apk") }?.optString("browser_download_url")
        return Release(bestV, o.optString("body"), apk, o.optString("html_url"))
    }

    /** "0.1.2" or "0.1.2-alpha.3" → numbers and the pre-release part. */
    private val VER = Regex("^(\\d+)\\.(\\d+)(?:\\.(\\d+))?(?:-([0-9A-Za-z.\\-]+))?(?:\\+.*)?$")

    fun parse(v: String): Pair<List<Long>, String?>? {
        val m = VER.matchEntire(v.trim().removePrefix("v")) ?: return null
        return listOf(m.groupValues[1].toLong(), m.groupValues[2].toLong(), m.groupValues[3].ifEmpty { "0" }.toLong()) to m.groupValues[4].ifEmpty { null }
    }

    /** Semantic order: numbers first, then a release beats its pre-releases, pre-releases by their dot parts. */
    fun newer(a: String, b: String): Boolean {
        val pa = parse(a) ?: return false
        val pb = parse(b) ?: return true
        for (i in 0..2) if (pa.first[i] != pb.first[i]) return pa.first[i] > pb.first[i]
        val xa = pa.second; val xb = pb.second
        if (xa == xb) return false
        if (xa == null) return true
        if (xb == null) return false
        val sa = xa.split('.'); val sb = xb.split('.')
        for (i in 0 until maxOf(sa.size, sb.size)) {
            val u = sa.getOrNull(i) ?: return false
            val w = sb.getOrNull(i) ?: return true
            val nu = u.toLongOrNull(); val nw = w.toLongOrNull()
            val c = when { nu != null && nw != null -> nu.compareTo(nw); nu != null -> -1; nw != null -> 1; else -> u.compareTo(w) }
            if (c != 0) return c > 0
        }
        return false
    }

    /** Only this project's GitHub releases over HTTPS. */
    fun trusted(url: String?): Boolean {
        if (url == null || !url.startsWith("https://")) return false
        val u = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val h = u.host?.lowercase(Locale.ROOT) ?: return false
        if (h == "github.com") return u.path?.lowercase(Locale.ROOT)?.startsWith("/" + REPO.lowercase(Locale.ROOT) + "/") == true
        return h == "objects.githubusercontent.com" || h == "release-assets.githubusercontent.com"
    }

    /** The downloaded APK has this app's package name and one of its signing certificates. */
    fun verify(c: Context, file: File): Boolean = runCatching {
        val pm = c.packageManager
        val arch = pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES) ?: return false
        if (arch.packageName != c.packageName) return false
        val mine = signers(pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES))
        val theirs = signers(arch)
        mine.isNotEmpty() && theirs.any { it in mine }
    }.getOrDefault(false)

    /** The SHA-256 of its signing certificates. */
    internal fun signers(pi: PackageInfo?): Set<String> {
        val si = pi?.signingInfo ?: return emptySet()
        val sigs = (if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory) ?: return emptySet()
        val md = MessageDigest.getInstance("SHA-256")
        return sigs.map { s -> md.digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    private var pending = -1L
    private var receiver: BroadcastReceiver? = null

    /** Downloads the release APK, checks it, then opens the system installer (the user confirms there). */
    fun install(a: Activity, r: Release) {
        if (!trusted(r.apkUrl)) {
            val page = r.pageUrl?.takeIf { trusted(it) } ?: "https://github.com/$REPO/releases"
            runCatching { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page))) }
            return
        }
        if (!a.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(a, R.string.upd_allow, Toast.LENGTH_LONG).show()
            runCatching { a.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.packageName))) }
            return
        }
        val dm = a.getSystemService(DownloadManager::class.java) ?: run { Toast.makeText(a, R.string.upd_failed, Toast.LENGTH_LONG).show(); return }
        val name = "SirenNext-" + r.version.replace(Regex("[^A-Za-z0-9._-]"), "") + ".apk"
        val dest = File(a.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), name).also { it.delete() }
        pending = dm.enqueue(DownloadManager.Request(Uri.parse(r.apkUrl)).setTitle("Siren Next " + r.version)
            .setMimeType("application/vnd.android.package-archive").setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalFilesDir(a, Environment.DIRECTORY_DOWNLOADS, name))
        Toast.makeText(a, R.string.upd_downloading, Toast.LENGTH_SHORT).show()
        val app = a.applicationContext
        val rx = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val id = i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                if (id != pending) return
                runCatching { app.unregisterReceiver(this) }
                if (receiver === this) receiver = null
                val apk = dm.getUriForDownloadedFile(id)
                if (apk == null || !verify(app, dest)) {
                    dest.delete()
                    Toast.makeText(app, if (apk == null) R.string.upd_failed else R.string.upd_bad_signature, Toast.LENGTH_LONG).show()
                    return
                }
                runCatching {
                    app.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(apk, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure { Toast.makeText(app, R.string.upd_failed, Toast.LENGTH_LONG).show() }
            }
        }
        receiver?.let { runCatching { app.unregisterReceiver(it) } }
        receiver = rx
        // the download manager is a system app, so its broadcast needs an exported receiver
        app.registerReceiver(rx, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), Context.RECEIVER_EXPORTED)
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "Siren-Android-Updater")
        if (c.responseCode != 200) throw IllegalStateException("HTTP " + c.responseCode)
        return c.inputStream.use { s ->
            val b = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192); var total = 0
            while (true) { val n = s.read(buf); if (n <= 0) break; total += n; check(total <= 1024 * 1024) { "Response too large" }; b.write(buf, 0, n) }
            b.toString("UTF-8")
        }
    }
}
