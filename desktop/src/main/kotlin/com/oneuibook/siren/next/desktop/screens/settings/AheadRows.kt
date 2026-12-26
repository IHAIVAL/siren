package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.KeptPics
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.ClipPicture
import com.oneuibook.siren.next.desktop.design.Dialog
import com.oneuibook.siren.next.desktop.design.DialogFound
import com.oneuibook.siren.next.desktop.design.DialogHead
import com.oneuibook.siren.next.desktop.design.DialogLine
import com.oneuibook.siren.next.desktop.design.DialogRow
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.WIDE_DIALOG
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.pregen.Pregen
import com.oneuibook.siren.next.settings.PregenWords
import com.oneuibook.siren.next.state.TrackId
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal const val TAG_AHEAD = "pc_ahead_run"
internal const val TAG_AHEAD_SONG = "pc_ahead_song"

/** The liked songs made ready ahead: whether, when, how far, at once, and what came of it (the phone's PregenGroup). */
internal fun aheadRows(app: PcApp): List<Settings> = listOf(Settings(R.string.pregen_group,
    Setting.Switch(Pregen.PREF_ON, true, R.string.pregen_on, R.string.pregen_note) { Pregen.schedule(app) },
    Setting.Switch(Pregen.PREF_CHARGING, true, R.string.pregen_charging, R.string.pc_ahead_mains_note) { Pregen.reschedule(app) },
    Setting.Own(R.string.pregen_status, R.string.pregen_run_now, R.string.pregen_stop, R.string.pregen_gaps, R.string.pregen_made) { AheadNow(app) }))

/** What was made ahead takes room, too, and is made again by the next run. */
internal fun aheadCaches(app: PcApp): List<PcCache> = listOf(
    PcCache(R.string.pc_ahead_mirrors, R.string.pc_ahead_mirrors_note, app.art::aheadBytes) { Pregen.clearMirrors(app) },
    PcCache(R.string.pc_ahead_clips, R.string.pc_ahead_clips_note, app.canvas::aheadBytes, app.canvas::clearAhead))

@Composable
private fun AheadNow(app: PcApp) {
    var tick by remember { mutableIntStateOf(0) }
    var gaps by remember { mutableStateOf("…") }
    LaunchedEffect(tick) {
        gaps = withContext(Dispatchers.IO) { PregenWords.gaps(app) }
        // (one that begins by itself is seen too)
        delay(if (Pregen.running) 1000 else 5000)
        tick++
    }
    val running = remember(tick) { Pregen.running }
    SettingRow(stringResource(R.string.pregen_status), remember(tick) { PregenWords.state(app) }) {
        WordButton(stringResource(if (running) R.string.pregen_stop else R.string.pregen_run_now), Modifier.testTag(TAG_AHEAD)) {
            if (running) Pregen.stop() else app.ahead.runNow()
            tick++
        }
    }
    SettingRow(stringResource(R.string.pregen_gaps), gaps) { WordButton(stringResource(R.string.pc_set_open)) { app.shell.ahead = AheadList.GAPS } }
    SettingRow(stringResource(R.string.pregen_made)) { WordButton(stringResource(R.string.pc_set_open)) { app.shell.ahead = AheadList.MADE } }
}

/** The two lists of liked songs: those whose lyrics lack something, and all with what was made for them. */
internal enum class AheadList(val title: Int) { GAPS(R.string.pregen_gaps), MADE(R.string.pregen_made) }

@Composable
internal fun AheadDialog(app: PcApp, list: AheadList) = Dialog("ahead:$list", stringResource(list.title), "", null, { app.shell.ahead = null }, WIDE_DIALOG) {
    when (list) { AheadList.GAPS -> GapSongs(app); AheadList.MADE -> MadeSongs(app) }
}

@Composable
private fun GapSongs(app: PcApp) {
    val all by produceState<List<Pregen.Gap>?>(null) { value = withContext(Dispatchers.IO) { Pregen.gaps(Pregen.dir(app)) } }
    val l = all ?: return
    if (l.isEmpty()) { DialogLine(stringResource(R.string.pregen_gaps_none)); return }
    DialogLine(stringResource(R.string.pregen_gaps_hint), faint = true)
    Part(app, l.filter { it.gap and Pregen.GAP_SYNC != 0 }, R.string.pregen_gaps_sync) { if (it.gap and Pregen.GAP_LYRICS != 0) R.string.pregen_gap_lyrics else R.string.pregen_gap_plain }
    Part(app, l.filter { it.gap and (Pregen.GAP_TRANS or Pregen.GAP_ENGINE) != 0 }, R.string.pregen_gaps_trans) { if (it.gap and Pregen.GAP_ENGINE != 0) R.string.pregen_gap_engine else R.string.pregen_gap_no_trans }
}

/** Songs that lack the same; one opens the window its lyrics are linked in. */
@Composable
private fun Part(app: PcApp, songs: List<Pregen.Gap>, title: Int, lacks: (Pregen.Gap) -> Int) {
    if (songs.isEmpty()) return
    DialogHead(stringResource(title, songs.size))
    Paged(songs) { g -> DialogFound(PregenWords.song(g.name, g.artist), stringResource(lacks(g)), Modifier.testTag(TAG_AHEAD_SONG)) { app.linking = g.track() } }
}

/** [PAGE] of [all] at a time: there may be thousands. */
@Composable
private fun <T> Paged(all: List<T>, row: @Composable (T) -> Unit) {
    var shown by remember { mutableIntStateOf(PAGE) }
    for (x in all.take(shown)) row(x)
    if (all.size > shown) DialogRow(stringResource(R.string.pregen_made_more, minOf(PAGE, all.size - shown)), BIcon.PLUS, null, null) { shown += PAGE }
}

private const val PAGE = 100

private class MadeSong(val it: Pregen.Made, val clip: File?)

@Composable
private fun MadeSongs(app: PcApp) {
    val all by produceState<List<MadeSong>?>(null) {
        value = withContext(Dispatchers.IO) { Pregen.made(Pregen.dir(app)).map { MadeSong(it, app.canvas.aheadFile(TrackId(it.id).local)) } }
    }
    val l = all ?: return
    if (l.isEmpty()) { DialogLine(stringResource(R.string.pregen_made_none)); return }
    var open by remember { mutableStateOf<String?>(null) }
    DialogLine(stringResource(R.string.pregen_made_hint, l.size, l.count { it.it.lyrics == true }, l.count { it.it.mirror }, l.count { it.clip != null }), faint = true)
    Paged(l) { m ->
        DialogFound(PregenWords.song(m.it.name, m.it.artist), stringResource(R.string.pregen_made_row, PregenWords.mark(m.it.lyrics), PregenWords.mark(m.it.mirror), PregenWords.mark(m.clip != null)), Modifier.testTag(TAG_AHEAD_SONG)) {
            open = if (open == m.it.id) null else m.it.id
        }
        if (open == m.it.id) MadeLook(app, m)
    }
}

/** One song opened: its lyrics as they are kept, its mirror and its clip. */
@Composable
private fun MadeLook(app: PcApp, m: MadeSong) {
    val look = LocalLook.current
    val text by produceState<String?>(null) { value = withContext(Dispatchers.IO) { app.lyrics.kept(TrackId(m.it.id))?.lines?.joinToString("\n") { it.text }?.ifBlank { null } } }
    val sheet by produceState<ImageBitmap?>(null) { withContext(Dispatchers.IO) { app.art.aheadFile(m.it.art) }?.let { f -> KeptPics.load(f, 480) { value = it } } }
    Words(text ?: stringResource(if (m.it.lyrics == null) R.string.pregen_made_waiting else R.string.pregen_made_no_lyrics), ink(13f, if (text == null) look.text2 else look.text, line = 1.45f),
        Modifier.padding(horizontal = 10.dp, vertical = 6.dp), lines = Int.MAX_VALUE)
    if (sheet != null || m.clip != null) Row(Modifier.padding(start = 10.dp, top = 6.dp, bottom = 12.dp)) {
        sheet?.let { Image(it, null, Modifier.padding(end = 12.dp).height(CLIP_H.dp), contentScale = ContentScale.Fit) }
        if (m.clip != null && MediaClips.engine != null) ClipPicture(app.clips, Clip(m.clip, 9, 16), true, Modifier.width((CLIP_H * 9 / 16).dp).height(CLIP_H.dp).clip(RoundedCornerShape(8.dp))) {}
    }
}

private const val CLIP_H = 240
