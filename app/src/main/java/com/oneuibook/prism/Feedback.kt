package com.oneuibook.prism

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * A tester's own complaint, apart from the self test (user 2026-12-02, "진단 자동보내기 외에 테스터가 직접 불만 업로드 할수
 * 있게"): what they write and the pictures they pick (screenshots from the gallery) go up through the same relay as the
 * self-test reports and open a GitHub issue. With them go the app's version, the phone's model and window, the last
 * plays ([PlayWatch]) and window changes, scrubbed like the reports ([SelfTest.scrub]); no account names or tokens.
 * Builds without the relay share the same text and pictures instead.
 */
object Feedback {
    const val REQ_PICK = 81
    const val MAX_PHOTOS = 8
    private const val MAX_TEXT = 8000
    private const val LONG_SIDE = 1600

    /** The pictures picked so far (JPEGs in the app's files), the text being written, and the last send. */
    @JvmField val photos = java.util.concurrent.CopyOnWriteArrayList<File>()
    @JvmStatic @Volatile var draft = ""
    /** null (not sent), "sending", "ok", "preparing" or what went wrong. */
    @JvmStatic @Volatile var state: String? = null
        private set
    @JvmStatic @Volatile var url: String? = null
        private set
    @JvmField val listeners = ArrayList<Runnable>()

    private fun notifyUi() = Spotify.MAIN.post { for (r in ArrayList(listeners)) r.run() }

    private fun dir(c: Context): File = File(c.filesDir, "feedback").apply { mkdirs() }

    /** Opens the system's photo picker (no permission needed) for up to the pictures still allowed. */
    @JvmStatic fun pick(a: Activity) {
        val left = MAX_PHOTOS - photos.size
        if (left <= 0) return
        val i = if (Build.VERSION.SDK_INT >= 33) Intent(MediaStore.ACTION_PICK_IMAGES).apply {
            type = "image/*"
            if (left > 1) putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, left)
        } else Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        try { @Suppress("DEPRECATION") a.startActivityForResult(i, REQ_PICK) } catch (_: Exception) { Player.toast(R.string.action_failed) }
    }

    /** The picker's answer (MainActivity.onActivityResult): each picture made smaller and kept as a JPEG. */
    @JvmStatic fun picked(c: Context, data: Intent?) {
        if (data == null) return
        val uris = ArrayList<Uri>()
        data.clipData?.let { cd -> for (k in 0 until cd.itemCount) cd.getItemAt(k).uri?.let { uris.add(it) } }
        if (uris.isEmpty()) data.data?.let { uris.add(it) }
        if (uris.isEmpty()) return
        val app = c.applicationContext
        state = "preparing"
        notifyUi()
        Spotify.IO.execute {
            for (u in uris) {
                if (photos.size >= MAX_PHOTOS) break
                try { photos.add(shrink(app, u)) } catch (_: Throwable) { }
            }
            state = null
            notifyUi()
        }
    }

    private fun shrink(c: Context, u: Uri): File {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, u)) { d, info, _ ->
            val w = info.size.width; val h = info.size.height
            val k = Math.min(1f, LONG_SIDE.toFloat() / Math.max(w, h))
            if (k < 1f) d.setTargetSize(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)))
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val f = File(dir(c), "photo_" + System.currentTimeMillis() + "_" + photos.size + ".jpg")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        bmp.recycle()
        return f
    }

    @JvmStatic fun remove(f: File) {
        photos.remove(f)
        f.delete()
        notifyUi()
    }

    /** The issue's text: what the person wrote, then the phone and the app as they are now. */
    internal fun text(c: Context, words: String): String {
        val sb = StringBuilder()
        sb.append(words.trim().take(MAX_TEXT)).append("\n\n---\n\n")
        sb.append("- app ").append(MainActivity.VERSION).append(" · ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
            .append(" · Android ").append(Build.VERSION.RELEASE).append('\n')
        val a = Player.activity
        if (a != null) {
            val b = try { a.windowManager.currentWindowMetrics.bounds } catch (_: Throwable) { null }
            if (b != null) sb.append("- window ").append(Math.round(b.width() / Ui.density)).append('x').append(Math.round(b.height() / Ui.density))
                .append("dp").append(if (a.isInMultiWindowMode) ", split screen" else "").append('\n')
        }
        val t = Player.track
        sb.append("- playing: ").append(if (t == null) "nothing" else (if (Player.playing) "playing" else "paused") + " · " +
            when { Player.local() -> "on-device song"; AppleMusic.isApple(t) -> "Apple Music"; else -> "Spotify" }).append('\n')
        sb.append("- last self test: ").append(SelfTest.summaryLine(c)).append('\n')
        val plays = PlayWatch.recent().takeLast(8)
        if (plays.isNotEmpty()) sb.append("\nLast plays:\n").append(plays.joinToString("\n") { "    " + PlayWatch.line(it) }).append('\n')
        val ev = SelfTest.recentEvents().takeLast(8)
        if (ev.isNotEmpty()) sb.append("\nWindow changes:\n").append(ev.joinToString("\n") { "    $it" }).append('\n')
        return SelfTest.scrub(sb.toString())
    }

    /** Sends [words] and the pictures through the relay; with no relay in this build, shares them instead. */
    @JvmStatic fun send(a: Activity, words: String) {
        if (state == "sending" || words.isBlank()) return
        val app = a.applicationContext
        if (!SelfTest.hasRelay()) { share(a, words); return }
        state = "sending"
        url = null
        notifyUi()
        Thread({
            try {
                url = viaRelay(app, words)
                state = "ok"
                draft = ""
                for (f in photos) f.delete()
                photos.clear()
            } catch (e: SelfTest.RelayLimit) {
                state = app.getString(R.string.feedback_limit)
            } catch (e: Exception) {
                state = e.message ?: e.javaClass.simpleName
            }
            notifyUi()
        }, "siren-feedback").start()
    }

    private fun viaRelay(app: Context, words: String): String {
        val md = text(app, words)
        val shots = photos.filter { it.isFile }.take(MAX_PHOTOS)
        val names = shots.mapIndexed { i, _ -> "photo_" + (i + 1) + ".jpg" }
        val begin = SelfTest.relay("/v1/begin", "application/json", JSONObject()
            .put("kind", "feedback").put("app", MainActivity.VERSION).put("model", Build.MODEL).put("android", Build.VERSION.RELEASE)
            .put("md", md).put("shots", JSONArray(names)).toString())
        val ticket = begin.getString("ticket")
        val q = "?ticket=" + java.net.URLEncoder.encode(ticket, "UTF-8") + "&name="
        val files = JSONArray()
        for ((i, f) in shots.withIndex()) {
            val r = SelfTest.relay("/v1/file" + q + names[i], "text/plain", android.util.Base64.encodeToString(f.readBytes(), android.util.Base64.NO_WRAP))
            files.put(JSONObject().put("name", names[i]).put("sha", r.getString("sha")))
        }
        val fin = SelfTest.relay("/v1/finish", "application/json", JSONObject().put("ticket", ticket).put("files", files).toString())
        return fin.optString("issue").takeIf { it.startsWith("https://") } ?: fin.getString("url")
    }

    /** No relay: the text and the pictures go to the share sheet. */
    private fun share(a: Activity, words: String) {
        val app = a.applicationContext
        Thread {
            val out = File(app.cacheDir, "share").apply { mkdirs() }
            val uris = ArrayList<Uri>()
            for ((i, f) in photos.withIndex()) {
                val name = "siren_feedback_" + (i + 1) + ".jpg"
                try { f.copyTo(File(out, name), true); uris.add(ShareProvider.uriFor(app, name)) } catch (_: Exception) { }
            }
            val body = text(app, words)
            Spotify.MAIN.post {
                val send = if (uris.isEmpty()) Intent(Intent.ACTION_SEND).setType("text/plain")
                    else Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/jpeg").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                send.putExtra(Intent.EXTRA_TEXT, body).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (uris.isNotEmpty()) send.clipData = ClipData.newRawUri("feedback", uris[0]).apply { for (u in uris.drop(1)) addItem(ClipData.Item(u)) }
                try { a.startActivity(Intent.createChooser(send, a.getString(R.string.feedback_title))) } catch (_: Exception) { }
            }
        }.start()
    }
}
