package com.oneuibook.siren.next.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.RecapStore
import com.oneuibook.siren.next.selftest.SelfTest
import com.oneuibook.siren.next.state.Source
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A tester's own complaint, apart from the self test (old Feedback.kt, user 12-02 "진단 자동보내기 외에 테스터가 직접 불만
 * 업로드 할수 있게"): what they write and the pictures they pick (screenshots from the gallery) go up through the same
 * relay as the self-test reports (kind "feedback") and open a GitHub issue. With them go the app's version, the phone's
 * model and window, what plays and the last plays, scrubbed like the reports ([SelfTest.scrub]); no account names or
 * tokens. A build without the relay shares the text instead (0.20.0 shared the pictures too, through its own file
 * provider, which Next does not have).
 */
object Feedback {
    const val MAX_PHOTOS = 8
    const val MAX_TEXT = 8000
    private const val LONG_SIDE = 1600

    /** The pictures picked so far (JPEGs in the app's files), the text being written (kept while away), the last send. */
    val photos = mutableStateListOf<File>()
    var draft by mutableStateOf("")
    /** null (not sent), "sending", "preparing", "ok" or what went wrong. */
    var state by mutableStateOf<String?>(null)
        private set
    var url by mutableStateOf<String?>(null)
        private set

    private val main = Handler(Looper.getMainLooper())

    private fun dir(c: Context): File = File(c.filesDir, "feedback").apply { mkdirs() }

    /** The picker's answer: each picture made smaller (long side 1600px) and kept as a JPEG. */
    fun picked(c: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        val app = c.applicationContext
        state = "preparing"
        Thread({
            val made = ArrayList<File>()
            for ((i, u) in uris.withIndex()) {
                if (photos.size + made.size >= MAX_PHOTOS) break
                runCatching { made += shrink(app, u, i) }
            }
            main.post { photos.addAll(made); state = null }
        }, "siren-feedback-pics").start()
    }

    private fun shrink(c: Context, u: Uri, i: Int): File {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, u)) { d, info, _ ->
            val w = info.size.width; val h = info.size.height
            val k = minOf(1f, LONG_SIDE.toFloat() / maxOf(w, h))
            if (k < 1f) d.setTargetSize(maxOf(1, Math.round(w * k)), maxOf(1, Math.round(h * k)))
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val f = File(dir(c), "photo_" + System.currentTimeMillis() + "_" + i + ".jpg")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        bmp.recycle()
        return f
    }

    fun remove(f: File) { photos.remove(f); f.delete() }

    /** The issue's text: what the person wrote, then the phone and the app as they are now (scrubbed). */
    fun text(c: Context, words: String, a: Activity?): String {
        val sb = StringBuilder()
        sb.append(words.trim().take(MAX_TEXT)).append("\n\n---\n\n")
        sb.append("- app ").append(SelfTest.APP).append(" · ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
            .append(" · Android ").append(Build.VERSION.RELEASE).append('\n')
        if (a != null) {
            val b = runCatching { a.windowManager.currentWindowMetrics.bounds }.getOrNull()
            val d = a.resources.displayMetrics.density
            if (b != null) sb.append("- window ").append(Math.round(b.width() / d)).append('x').append(Math.round(b.height() / d))
                .append("dp").append(if (a.isInMultiWindowMode) ", split screen" else "").append('\n')
        }
        val s = (c.applicationContext as? SirenApp)?.let { app -> runCatching { app.store.value }.getOrNull() }
        val t = s?.track
        sb.append("- playing: ").append(if (t == null) "nothing" else (if (s.playback.playing) "playing" else "paused") + " · " +
            when (t.id.source) { Source.LOCAL -> "on-device song"; Source.SPOTIFY -> "Spotify"; else -> t.id.source.name }).append('\n')
        sb.append("- last self test: ").append(SelfTest.summaryLine(c)).append('\n')
        // (Fable 0.0.13 b62 analysis, fix 1: the app's last crashes and freezes go with what the person writes)
        runCatching {
            sb.append("- ").append(com.oneuibook.siren.next.ci.FrameStats.shortLine()).append(" · ").append(com.oneuibook.siren.next.ci.Startup.shortLine(c)).append('\n')
            val ex = com.oneuibook.siren.next.selftest.Exits.system(c)
            sb.append("- ").append(com.oneuibook.siren.next.selftest.Exits.summary(ex, System.currentTimeMillis())).append('\n')
            if (ex.any { com.oneuibook.siren.next.selftest.Exits.bad(it.reason) })
                sb.append("\nCrashes and freezes:\n").append(com.oneuibook.siren.next.selftest.Exits.text(ex.filter { com.oneuibook.siren.next.selftest.Exits.bad(it.reason) }.take(3),
                    com.oneuibook.siren.next.selftest.Exits.kept(SelfTest.dir(c)).take(1)).prependIndent("    ")).append('\n')
        }
        // (old PlayWatch: Next keeps no play log of its own; the recap's count of plays stands in)
        val plays = runCatching { RecapStore.recent(c, 8) }.getOrDefault(emptyList())
        if (plays.isNotEmpty()) {
            val f = SimpleDateFormat("MM-dd HH:mm", Locale.US)
            sb.append("\nLast plays:\n").append(plays.joinToString("\n") { e ->
                "    " + f.format(Date(e.lastPlayedAt)) + " · " + (if (e.id.startsWith("local:")) "on-device" else "Spotify") + " · " + e.artist + " - " + e.name
            }).append('\n')
        }
        return SelfTest.scrub(sb.toString())
    }

    /** Sends [words] and the pictures through the relay; with no relay in this build, shares the text instead. */
    fun send(a: Activity, words: String) {
        if (state == "sending" || words.isBlank()) return
        val app = a.applicationContext
        if (!SelfTest.hasRelay()) { share(a, words); return }
        state = "sending"
        url = null
        val md = text(app, words, a)
        val shots = photos.filter { it.isFile }.take(MAX_PHOTOS)
        Thread({
            val out = try {
                val u = send(md, shots.map { f -> { f.readBytes() } }, SelfTest::relay)
                Result.success(u)
            } catch (e: SelfTest.RelayLimit) {
                Result.failure(IllegalStateException(app.getString(R.string.feedback_limit)))
            } catch (e: Exception) {
                Result.failure(e)
            }
            main.post {
                out.onSuccess { u ->
                    url = u; state = "ok"; draft = ""
                    for (f in photos) f.delete()
                    photos.clear()
                }.onFailure { e -> state = e.message ?: e.javaClass.simpleName }
            }
        }, "siren-feedback").start()
    }

    /**
     * The relay's three steps with kind "feedback" (relay/src/index.js): begin with the text, one request per picture,
     * finish (opens the issue). Returns the issue's address. [post]: one request (path, content type, body) → its JSON.
     */
    internal fun send(md: String, shots: List<() -> ByteArray>, post: (String, String, String) -> JSONObject): String {
        val names = shots.indices.map { "photo_" + (it + 1) + ".jpg" }
        val begin = post("/v1/begin", "application/json", JSONObject()
            .put("kind", "feedback").put("app", SelfTest.APP).put("model", Build.MODEL ?: "").put("android", Build.VERSION.RELEASE ?: "")
            .put("md", md).put("shots", JSONArray(names)).toString())
        val ticket = begin.getString("ticket")
        val q = "?ticket=" + java.net.URLEncoder.encode(ticket, "UTF-8") + "&name="
        val files = JSONArray()
        for ((i, bytes) in shots.withIndex()) {
            val r = post("/v1/file" + q + names[i], "text/plain", java.util.Base64.getEncoder().encodeToString(bytes()))
            files.put(JSONObject().put("name", names[i]).put("sha", r.getString("sha")))
        }
        val fin = post("/v1/finish", "application/json", JSONObject().put("ticket", ticket).put("files", files).toString())
        return fin.optString("issue").takeIf { it.startsWith("https://") } ?: fin.getString("url")
    }

    /** No relay: the text goes to the share sheet. */
    private fun share(a: Activity, words: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text(a, words, a))
        runCatching { a.startActivity(Intent.createChooser(send, a.getString(R.string.feedback_title))) }
    }
}

/**
 * Settings > 의견·문제 보내기 (old FeedbackPage): a box to write in, pictures from the gallery (the system's photo picker,
 * no permission), and one send row. What was written stays while the person goes off to take a screenshot.
 */
@Composable
internal fun FeedbackPage() {
    val ctx = LocalContext.current
    val act = ctx as? Activity
    val look = LocalLook.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Feedback.MAX_PHOTOS)) { uris ->
        Feedback.picked(ctx, uris.take(Feedback.MAX_PHOTOS - Feedback.photos.size))
    }
    Column(Modifier.fillMaxWidth()) {
        Group(stringResource(R.string.feedback_what)) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
                val style = TextStyle(fontSize = 16.sp, color = look.text)
                if (Feedback.draft.isEmpty()) BasicText(stringResource(R.string.feedback_hint), style = style.copy(color = look.text2))
                BasicTextField(Feedback.draft, { Feedback.draft = it.take(Feedback.MAX_TEXT) },
                    Modifier.fillMaxWidth().heightIn(min = 140.dp).semantics { contentDescription = "feedback_box" },
                    textStyle = style, cursorBrush = SolidColor(look.accent), minLines = 6, maxLines = 14)
            }
        }
        Group(stringResource(R.string.feedback_photos)) {
            GroupRow(stringResource(R.string.feedback_add_photos), BIcon.PLUS, "${Feedback.photos.size} / ${Feedback.MAX_PHOTOS}", {
                if (Feedback.photos.size < Feedback.MAX_PHOTOS)
                    runCatching { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            })
            if (Feedback.photos.isNotEmpty()) {
                LazyRow(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                    items(Feedback.photos.toList(), key = { it.path }) { f -> Thumb(f, act) }
                }
            }
        }
        val empty = stringResource(R.string.feedback_empty)
        var note by androidx.compose.runtime.remember { mutableStateOf<String?>(null) }
        val value = note ?: when (val s = Feedback.state) {
            "sending" -> stringResource(R.string.feedback_sending)
            "preparing" -> stringResource(R.string.feedback_preparing)
            "ok" -> stringResource(if (Feedback.draft.isBlank()) R.string.feedback_sent else R.string.feedback_ready)
            null -> if (Feedback.draft.isBlank()) "" else stringResource(R.string.feedback_ready)
            else -> s
        }
        Group(null) {
            GroupRow(stringResource(R.string.feedback_send), BIcon.LINK, value.ifEmpty { null }, {
                val u = Feedback.url
                if (Feedback.state == "ok" && u != null && Feedback.draft.isBlank()) {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
                } else if (Feedback.draft.isBlank()) note = empty
                else if (act != null) { note = null; Feedback.send(act, Feedback.draft) }
            })
        }
        Caption(stringResource(R.string.feedback_note, SelfTest.REPO))
    }
}

@Composable
private fun Thumb(f: File, act: Activity?) {
    val look = LocalLook.current
    val pic by produceState<ImageBitmap?>(null, f) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() }.getOrNull()
        }
    }
    val desc = stringResource(R.string.feedback_remove)
    val yes = stringResource(R.string.feedback_remove_yes)
    val no = stringResource(R.string.cancel)
    Box(Modifier.padding(4.dp).size(84.dp, 120.dp).clip(RoundedCornerShape(14.dp)).background(look.chip)
        .semantics { contentDescription = desc }
        .pressable(Press.BUTTON, {
            if (act != null) AlertDialog.Builder(act).setMessage(desc).setPositiveButton(yes) { _, _ -> Feedback.remove(f) }.setNegativeButton(no, null).show()
        })) {
        pic?.let { Image(it, null, Modifier.size(84.dp, 120.dp), contentScale = ContentScale.Crop) }
    }
}

