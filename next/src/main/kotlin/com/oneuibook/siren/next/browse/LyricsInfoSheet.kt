package com.oneuibook.siren.next.browse

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsInfo
import com.oneuibook.siren.next.state.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val TAG_INFO_LINE = "lyrics_info_line"

/**
 * "가사 출처" (old NowPlaying.lyricsInfo, a bottom sheet as there): the lyrics' source, the translation's, what was
 * linked by hand; "다시 찾기" asks every source again (not for lyrics linked by hand), "이 내용 복사" copies the lines.
 */
@Composable
fun LyricsInfoSheet(app: SirenApp, t: Track) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val all by app.lyrics.lyrics.collectAsState()
    val shown = (all[t.id] as? LyricsFor.Found)?.lyrics
    var picked by remember(t.id) { mutableStateOf<Pair<String?, String?>>(null to null) }
    var pinned by remember(t.id) { mutableStateOf(false) }
    var percent by remember(t.id) { mutableStateOf(-1) }
    var videoNote by remember(t.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(t.id) {
        while (true) {
            percent = com.oneuibook.siren.next.lyrics.VideoOcr.progress(t.id.value)
            videoNote = com.oneuibook.siren.next.lyrics.VideoOcr.diag(t.id.value)?.lineSequence()?.firstOrNull()
            kotlinx.coroutines.delay(1000)
        }
    }
    LaunchedEffect(t.id, shown) { withContext(Dispatchers.IO) { val p = app.lyricsLink.picked(t); val has = app.lyricsLink.pinned(t); picked = p; pinned = has } }
    Sheet(key = "lyrics_info:" + t.id.value, title = stringResource(R.string.lyrics_info), subtitle = t.title, art = t.artUrl, onClose = { app.lyricsInfo = null }) { dismiss ->
        val none = stringResource(R.string.lyrics_info_none)
        val info = shown?.let { LyricsInfo.of(it, picked) }
        val lines = listOfNotNull(
            stringResource(R.string.lyrics_info_lyrics, info?.lyrics ?: none),
            stringResource(R.string.lyrics_info_trans, info?.translation ?: none),
            info?.linked?.let { stringResource(R.string.lyrics_info_pinned, it) },
            // (a lyric video read for this song: how far it is, or what the last look at it came to)
            (if (percent >= 0) stringResource(R.string.lyrics_video_progress, percent) else videoNote)?.let { stringResource(R.string.lyrics_info_video_ocr, it) },
        )
        lines.forEach {
            BasicText(it, Modifier.testTag(TAG_INFO_LINE).padding(horizontal = 20.dp, vertical = 10.dp),
                style = TextStyle(fontSize = 16.sp, color = look.text), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        // (old: every source asked again for this song, misses forgotten; not for lyrics linked by hand)
        if (!pinned) SheetRow(stringResource(R.string.lyrics_info_search_again), BIcon.REPEAT) { app.lyrics.searchAgain(t); dismiss() }
        SheetRow(stringResource(R.string.lyrics_info_copy), BIcon.LINK) {
            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                ?.setPrimaryClip(ClipData.newPlainText("lyrics", LyricsInfo.text(t.title, t.artist, lines)))
            dismiss()
        }
    }
}
