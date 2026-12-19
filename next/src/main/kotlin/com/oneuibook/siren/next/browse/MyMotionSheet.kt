package com.oneuibook.siren.next.browse

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.art.MyMotionGate
import com.oneuibook.siren.next.art.MyMotionStore
import com.oneuibook.siren.next.state.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val TAG_MY_MOTION_PREVIEW = "my_motion_preview"
internal const val TAG_MY_MOTION_LINE = "my_motion_line"

/**
 * Where "내 움직이는 커버" was asked: the player's ⋮ (a song, and its album) or an album page's menu ([track] null: the
 * album only, square videos only, as the page shows only those).
 */
class MyMotionAsk(val track: Track?, val artist: String, val album: String, val art: String?)

/**
 * 3.2.0 C3 (docs/CUSTOM_MOTION_PLAN.md 3): the user's own moving cover for a song or its album. With none: "이 곡에 넣기" /
 * "이 앨범 전체에 넣기"; with one: it plays here, "바꾸기", "빼기". Putting one in opens the system's own pickers (the
 * photo picker for the gallery, the document picker for files; no storage permission), then every rule of
 * [MyMotionGate] as a line with ✓ / ✗ and the file's own value, the video playing in its real shape, and "넣기" only
 * when every line passes.
 */
@Composable
fun MyMotionSheet(app: SirenApp, ask: MyMotionAsk) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val store = app.myMotion
    val changes by store.changes.collectAsState()
    val t = ask.track
    val key = "my_motion:" + (t?.id?.value ?: ("album:" + ask.artist + "|" + ask.album))
    val squareOnly = t == null
    val hasAlbum = MyMotionStore.Keys.album(ask.artist, ask.album) != null
    // (which bind a pick is for: true the album, false the song; null: no pick asked)
    var forAlbum by remember(key) { mutableStateOf<Boolean?>(null) }
    var staged by remember(key) { mutableStateOf<MyMotionStore.Staged?>(null) }
    var busy by remember(key) { mutableStateOf(false) }
    var status by remember(key) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val songClip = remember(changes, key) { t?.let { store.songClip(it) } }
    val albumClip = remember(changes, key) { store.albumClip(ask.artist, ask.album) }

    fun take(uri: android.net.Uri?) {
        if (uri == null) return
        busy = true; status = null
        scope.launch {
            val cr = ctx.applicationContext.contentResolver
            staged = withContext(Dispatchers.IO) { store.stage { cr.openInputStream(uri) } }
            busy = false
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { take(it) }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { take(it) }

    Sheet(key = key, title = stringResource(R.string.my_motion),
        subtitle = if (t != null) listOf(t.title, t.artist).filter { it.isNotEmpty() }.joinToString(" · ") else listOf(ask.album, ask.artist).filter { it.isNotEmpty() }.joinToString(" · "),
        art = ask.art, onClose = { store.cancel(); app.myMotionAsk = null }) { dismiss ->
        val st = staged
        when {
            busy -> Note(stringResource(R.string.my_motion_reading))
            st != null -> {
                val refused = st.refused
                if (refused != null) Note(stringResource(when (refused) {
                    MyMotionStore.Refusal.READ -> R.string.my_motion_refused_read
                    MyMotionStore.Refusal.TOO_LARGE -> R.string.my_motion_refused_large
                    MyMotionStore.Refusal.NOT_VIDEO, MyMotionStore.Refusal.NOT_PICTURE -> R.string.my_motion_refused_video
                }))
                else {
                    st.clip?.let { Preview(it) }
                    val p = st.probe!!
                    val v = st.verdict!!
                    val tallOnAlbumPage = squareOnly && v.shape == MyMotionGate.Shape.TALL
                    for (line in v.lines) {
                        val ok = line.ok && !(line.rule == MyMotionGate.Rule.SHAPE && tallOnAlbumPage)
                        Line(ok, lineText(ctx, line.rule, p, v.shape, squareOnly))
                    }
                    if (tallOnAlbumPage) Note(stringResource(R.string.my_motion_square_only))
                    status?.let { Note(it) }
                    if (st.ok && !tallOnAlbumPage) SheetRow(stringResource(R.string.my_motion_put), BIcon.CHECK) {
                        val album = forAlbum == true
                        scope.launch {
                            val put = withContext(Dispatchers.IO) {
                                if (album || t == null) store.bindAlbum(ask.artist, ask.album, st) else store.bindSong(t, st)
                            }
                            when (put) {
                                MyMotionStore.Put.OK -> { app.browse.menu.say(R.string.my_motion_added); staged = null; forAlbum = null; dismiss() }
                                MyMotionStore.Put.FULL -> status = ctx.getString(R.string.my_motion_full)
                                MyMotionStore.Put.NOT_STAGED -> status = ctx.getString(R.string.action_failed)
                            }
                        }
                    }
                }
                SheetRow(stringResource(R.string.my_motion_other), BIcon.VIDEO) { store.cancel(); staged = null }
            }
            forAlbum != null -> {
                SheetRow(stringResource(R.string.my_motion_pick_gallery), BIcon.VIDEO) {
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                }
                SheetRow(stringResource(R.string.my_motion_pick_file), BIcon.STORAGE) { file.launch(arrayOf("video/*")) }
            }
            else -> {
                if (t != null) {
                    Heading(stringResource(R.string.my_motion_song))
                    if (songClip != null) {
                        Preview(songClip)
                        SheetRow(stringResource(R.string.my_motion_song_change), BIcon.VIDEO) { forAlbum = false }
                        SheetRow(stringResource(R.string.my_motion_song_remove), BIcon.CLOSE) {
                            scope.launch { withContext(Dispatchers.IO) { store.unbindSong(t) }; app.browse.menu.say(R.string.my_motion_removed) }
                        }
                    } else SheetRow(stringResource(R.string.my_motion_song_add), BIcon.PLUS) { forAlbum = false }
                }
                if (hasAlbum) {
                    Heading(stringResource(R.string.my_motion_album_of, ask.album))
                    if (albumClip != null) {
                        // (the song's own clip already played above; the album's is not played twice)
                        if (songClip == null) Preview(albumClip)
                        SheetRow(stringResource(R.string.my_motion_album_change), BIcon.VIDEO) { forAlbum = true }
                        SheetRow(stringResource(R.string.my_motion_album_remove), BIcon.CLOSE) {
                            scope.launch { withContext(Dispatchers.IO) { store.unbindAlbum(ask.artist, ask.album) }; app.browse.menu.say(R.string.my_motion_removed) }
                        }
                    } else SheetRow(stringResource(R.string.my_motion_album_add), BIcon.ALBUM) { forAlbum = true }
                } else Note(stringResource(R.string.my_motion_no_album))
                Note(stringResource(R.string.my_motion_note))
            }
        }
    }
}

/** The clip playing silent and looping in its own shape (the album page's player, [AlbumMotion]). */
@Composable
private fun Preview(c: Clip) {
    val look = LocalLook.current
    val ratio = if (c.w > 0 && c.picH > 0) c.w.toFloat() / c.h else 1f
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.height(if (ratio < 0.9f) 220.dp else 180.dp).aspectRatio(ratio).clip(RoundedCornerShape(12.dp)).background(look.chip).testTag(TAG_MY_MOTION_PREVIEW)) {
            AlbumMotion.Layer(c, Modifier.matchParentSize())
        }
    }
}

@Composable
private fun Heading(text: String) {
    val look = LocalLook.current
    BasicText(text, Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 2.dp),
        style = TextStyle(fontSize = 13.5.sp, color = look.text2))
}

@Composable
private fun Note(text: String) {
    val look = LocalLook.current
    BasicText(text, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), style = TextStyle(fontSize = 13.sp, color = look.text2))
}

@Composable
private fun Line(ok: Boolean, text: String) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 5.dp).testTag(TAG_MY_MOTION_LINE + if (ok) ":ok" else ":no"), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (ok) BIcon.CHECK else BIcon.CLOSE, if (ok) look.accent else Color(0xFFE5484D), Modifier.padding(end = 12.dp).size(18.dp), size = 16f)
        BasicText(text, Modifier.weight(1f), style = TextStyle(fontSize = 14.sp, color = if (ok) look.text else Color(0xFFE5484D)))
    }
}

/** One rule's line: the file's own value and the rule. */
internal fun lineText(ctx: android.content.Context, rule: MyMotionGate.Rule, p: MyMotionGate.Probe, shape: MyMotionGate.Shape?, squareOnly: Boolean): String = when (rule) {
    MyMotionGate.Rule.FORMAT -> ctx.getString(R.string.my_motion_line_format, when (p.mime) {
        "video/avc" -> "H.264"; "video/hevc" -> "HEVC"; else -> p.mime.removePrefix("video/").uppercase()
    })
    MyMotionGate.Rule.SHAPE -> ctx.getString(if (squareOnly) R.string.my_motion_line_shape_album else R.string.my_motion_line_shape, when (shape) {
        MyMotionGate.Shape.SQUARE -> ctx.getString(R.string.my_motion_shape_square)
        MyMotionGate.Shape.TALL -> ctx.getString(R.string.my_motion_shape_tall)
        null -> { val g = gcd(p.w, p.h).coerceAtLeast(1); ctx.getString(R.string.my_motion_shape_other, p.w / g, p.h / g) }
    })
    MyMotionGate.Rule.SIZE -> ctx.getString(if (shape == MyMotionGate.Shape.TALL) R.string.my_motion_line_size_tall else R.string.my_motion_line_size_square, p.w, p.h)
    MyMotionGate.Rule.LENGTH -> ctx.getString(R.string.my_motion_line_length, String.format(java.util.Locale.ROOT, "%.1f", p.ms / 1000f))
    MyMotionGate.Rule.FPS -> ctx.getString(R.string.my_motion_line_fps, p.fps.let { f -> if (kotlin.math.abs(f - Math.round(f)) < 0.05f) Math.round(f).toString() else String.format(java.util.Locale.ROOT, "%.1f", f) })
    MyMotionGate.Rule.COLOUR -> ctx.getString(R.string.my_motion_line_colour, if (p.hdr) "HDR" else "SDR")
    MyMotionGate.Rule.BYTES -> if (p.bytes > 0L) ctx.getString(R.string.my_motion_line_bytes, String.format(java.util.Locale.ROOT, "%.1f MB", p.bytes / (1024.0 * 1024.0)))
        else ctx.getString(R.string.my_motion_line_bytes_none)
    MyMotionGate.Rule.PLAYS -> ctx.getString(if (p.plays) R.string.my_motion_line_plays else R.string.my_motion_line_plays_no)
}

private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
