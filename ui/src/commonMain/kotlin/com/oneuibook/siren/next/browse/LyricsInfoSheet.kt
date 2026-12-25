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
import com.oneuibook.siren.next.lyrics.LyricsTrail.What
import com.oneuibook.siren.next.lyrics.VideoOcr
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
    var videoLog by remember(t.id) { mutableStateOf(emptyList<String>()) }
    if (VideoOcr.HERE) LaunchedEffect(t.id) {
        while (true) {
            percent = VideoOcr.progress(t.id.value)
            videoNote = VideoOcr.diag(t.id.value)?.lineSequence()?.firstOrNull()
            videoLog = VideoOcr.diag(t.id.value)?.lineSequence()?.drop(1)?.filter { it.isNotBlank() }?.toList()?.takeLast(12).orEmpty()
            kotlinx.coroutines.delay(1000)
        }
    }
    LaunchedEffect(t.id, shown) { withContext(Dispatchers.IO) { val p = app.lyricsLink.picked(t); val has = app.lyricsLink.pinned(t); picked = p; pinned = has } }
    var details by remember(t.id) { mutableStateOf(false) }
    val trail = remember(t.id, shown) { com.oneuibook.siren.next.lyrics.LyricsTrail.of(t.id.value) }
    Sheet(key = "lyrics_info:" + t.id.value, title = stringResource(R.string.lyrics_info), subtitle = t.title, art = t.artUrl, onClose = { app.lyricsInfo = null }, wide = true) { dismiss ->
        val none = stringResource(R.string.lyrics_info_none)
        val info = shown?.let { LyricsInfo.of(it, picked) }
        // (0.0.7 feedback 12, "가사출처 자세히", old lyricsInfo: a web page named by its site, "blog.naver.com/someone";
        // each source's answer in this run, the used ones and one line of those without a result, everything under
        // "자세히 보기")
        val site = com.oneuibook.siren.next.lyrics.LyricsTrail.site(shown?.page)
        fun named(s: String?) = s?.let { if (site != null && (it.startsWith("Web") || it.startsWith("Tistory"))) "$it · $site" else it }
        val steps = trail.orEmpty().map { st -> st to stepText(st) }
        val missed = trail.orEmpty().filter { it.what != com.oneuibook.siren.next.lyrics.LyricsTrail.What.USED }.map { it.source }.distinct()
            .filter { id -> trail.orEmpty().none { it.source == id && it.what == com.oneuibook.siren.next.lyrics.LyricsTrail.What.USED } }
        val missedNames = missed.map { com.oneuibook.siren.next.settings.providerName(it) }
        val savedNote = if (trail == null && shown != null && !pinned) stringResource(R.string.lyrics_trail_saved) else null
        val lines = listOfNotNull(
            stringResource(R.string.lyrics_info_lyrics, named(info?.lyrics) ?: none),
            stringResource(R.string.lyrics_info_trans, named(info?.translation) ?: none),
            shown?.takeIf { it.pronMadeLines > 0 }?.let { stringResource(R.string.lyrics_info_pron_made) },
            // (2.0.0 b68 M3: the languages Apple's own file has; only Korean is shown, so "영어" says why another's is)
            shown?.takeIf { it.source.contains(com.oneuibook.siren.next.lyrics.AppleTtml.NAME) }
                ?.let { com.oneuibook.siren.next.lyrics.AppleTtml.transLangs(t.id.value) }
                ?.let { l -> if (l.isEmpty()) stringResource(R.string.lyrics_info_apple_trans_none)
                    else stringResource(R.string.lyrics_info_apple_trans, com.oneuibook.siren.next.lyrics.AppleTtml.langNames(l)) },
            info?.linked?.let { stringResource(R.string.lyrics_info_pinned, it) },
            // (a lyric video read for this song: how far it is, or what the last look at it came to)
            (if (percent >= 0) stringResource(R.string.lyrics_video_progress, percent) else videoNote)?.let { stringResource(R.string.lyrics_info_video_ocr, it) },
            savedNote,
        ) + (if (details) steps.map { it.second } else steps.filter { it.first.what == com.oneuibook.siren.next.lyrics.LyricsTrail.What.USED }.map { it.second } +
            listOfNotNull(if (missedNames.isEmpty()) null else stringResource(R.string.lyrics_info_missed, missedNames.joinToString(", ")))) +
            (if (details) videoLog.map { "  $it" } else emptyList())
        val desk = LocalDesk.current
        if (desk != null) lines.forEach { desk.AskLine(it, Modifier.testTag(TAG_INFO_LINE), false) }
        else lines.forEach {
            BasicText(it, Modifier.testTag(TAG_INFO_LINE).padding(horizontal = 20.dp, vertical = 10.dp),
                style = TextStyle(fontSize = 16.sp, color = look.text), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (!details && (steps.isNotEmpty() || videoLog.isNotEmpty())) SheetRow(stringResource(R.string.lyrics_info_details), BIcon.LYRICS) { details = true }
        // (the page the lines were read from, in the browser)
        shown?.page?.takeIf { it.startsWith("https://") }?.let { page ->
            SheetRow(stringResource(R.string.lyrics_info_open_page, site ?: page), BIcon.GLOBE) {
                runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(page)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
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

/** One source's answer as a line: "NetEase Cloud Music: 사용함 · 단어 싱크". */
@Composable
private fun stepText(st: com.oneuibook.siren.next.lyrics.LyricsTrail.Step): String {
    val what = stringResource(when (st.what) {
        What.USED -> R.string.lyrics_trail_used; What.OTHER -> R.string.lyrics_trail_other; What.NONE -> R.string.lyrics_trail_none
        What.TIMEOUT -> R.string.lyrics_trail_timeout; What.SKIPPED -> R.string.lyrics_trail_skipped; What.CUT -> R.string.lyrics_trail_cut
    })
    val detail = when (st.detail) {
        null -> null
        "word" -> stringResource(R.string.lyrics_trail_word); "line" -> stringResource(R.string.lyrics_trail_line); "plain" -> stringResource(R.string.lyrics_trail_plain)
        else -> st.detail
    }
    // (2.0.0 b68 Q6: how long each source took)
    val took = if (st.ms >= 0) stringResource(R.string.lyrics_trail_secs, String.format(java.util.Locale.ROOT, "%.1f", st.ms / 1000f)) else null
    return com.oneuibook.siren.next.settings.providerName(st.source) + ": " + what + (detail?.let { " · $it" } ?: "") + (took?.let { " · $it" } ?: "")
}
