package com.oneuibook.siren.next.settings

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.pregen.Pregen
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * What was made ahead for the liked songs (2.0.0 b68 item 31, user 12-08 "미리만든 가사 미러 캔버스 조회 가능하게"):
 * every song of the runs, newest liked first, with its lyrics / mirror / Canvas state (✓ made, ✗ none found, … not
 * yet); a tap opens the song's lyrics text, its mirror sheet and its clip (looping, silent) under it. [PAGE] songs at a
 * time.
 */
@Composable
fun PregenMadePage() {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as? SirenApp
    var rows by remember { mutableStateOf<List<Row>?>(null) }
    LaunchedEffect(Unit) {
        rows = withContext(Dispatchers.IO) {
            runCatching { Pregen.made(Pregen.dir(ctx)).map { Row(it, clip = app?.let { a -> canvasFile(a, it.id) } != null) } }.getOrDefault(emptyList())
        }
    }
    val all = rows ?: return
    if (all.isEmpty()) { Caption(stringResource(R.string.pregen_made_none)); return }
    var shown by remember { mutableIntStateOf(PAGE) }
    var open by remember { mutableStateOf<String?>(null) }
    Caption(stringResource(R.string.pregen_made_hint, all.size, all.count { it.made.lyrics == true }, all.count { it.made.mirror }, all.count { it.clip }))
    Group(null) {
        for (r in all.take(shown)) {
            val m = r.made
            GroupRow(m.name + if (m.artist.isEmpty()) "" else " — " + m.artist, null,
                stringResource(R.string.pregen_made_row, mark(m.lyrics), mark(m.mirror), mark(r.clip)),
                { open = if (open == m.id) null else m.id })
            if (open == m.id && app != null) Look(app, r)
        }
        if (all.size > shown) GroupRow(stringResource(R.string.pregen_made_more, minOf(PAGE, all.size - shown)), BIcon.PLUS, onClick = { shown += PAGE })
    }
}

private const val PAGE = 100

private class Row(val made: Pregen.Made, val clip: Boolean)

private fun mark(b: Boolean?) = when (b) { true -> "✓"; false -> "✗"; null -> "…" }

private fun canvasFile(app: SirenApp, id: String): File? =
    if (!id.startsWith("spotify:")) null else runCatching { app.canvas.aheadFile(id.removePrefix("spotify:")) }.getOrNull()

/** One song opened: its lyrics as kept, its mirror sheet, its clip. */
@Composable
private fun Look(app: SirenApp, r: Row) {
    val look = LocalLook.current
    val m = r.made
    var text by remember(m.id) { mutableStateOf<String?>(null) }
    var sheet by remember(m.id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(m.id) {
        withContext(Dispatchers.IO) {
            text = runCatching { app.lyrics.kept(TrackId(m.id)) }.getOrNull()?.lines?.joinToString("\n") { it.text }?.ifBlank { null }
            sheet = runCatching {
                app.art.aheadFile(m.art)?.let { f ->
                    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(f.path, b)
                    var s = 1
                    while (b.outWidth / (s * 2) >= 720) s *= 2
                    BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
                }
            }.getOrNull()
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        BasicText(text ?: app.getString(if (m.lyrics == null) R.string.pregen_made_waiting else R.string.pregen_made_no_lyrics),
            style = TextStyle(fontSize = 13.sp, lineHeight = 19.sp, color = if (text == null) look.text2 else look.text))
        sheet?.let { b ->
            Image(b.asImageBitmap(), null, Modifier.fillMaxWidth().padding(top = 12.dp).height(260.dp), contentScale = ContentScale.Fit)
        }
        canvasFile(app, m.id)?.let { f ->
            AndroidView({ c ->
                VideoView(c).apply {
                    setOnPreparedListener { p -> p.isLooping = true; p.setVolume(0f, 0f); start() }
                    setVideoPath(f.path)
                }
            }, Modifier.fillMaxWidth().padding(top = 12.dp).height(320.dp), onRelease = { it.stopPlayback() })
        }
    }
}
