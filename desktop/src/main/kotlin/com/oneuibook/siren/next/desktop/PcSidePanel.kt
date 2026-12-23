package com.oneuibook.siren.next.desktop

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.LyricsLook
import com.oneuibook.siren.next.lyrics.LyricsBorrow
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsInfo
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.settings.LyricsPrefs
import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.ui.Chips
import com.oneuibook.siren.next.ui.LocalMenus
import com.oneuibook.siren.next.ui.LyricsPage
import com.oneuibook.siren.next.ui.LyricsSourceLine
import com.oneuibook.siren.next.ui.LyricsStyle
import com.oneuibook.siren.next.ui.LyricsWord
import com.oneuibook.siren.next.ui.PlateauActions
import com.oneuibook.siren.next.ui.PlayerMotion
import com.oneuibook.siren.next.ui.Queue
import com.oneuibook.siren.next.ui.queueList
import com.oneuibook.siren.next.ui.START_NOW_MS
import com.oneuibook.siren.next.ui.SongInfo
import com.oneuibook.siren.next.ui.StageBack
import com.oneuibook.siren.next.ui.WAIT_SP
import com.oneuibook.siren.next.ui.aaEntries
import com.oneuibook.siren.next.ui.startLyricsHere
import com.oneuibook.siren.next.ui.stillSame
import kotlin.math.abs

/** What of the player is open beside the pages while it is shut (layout 3): the same lyrics, queue or song info it opens with; null: none. */
internal fun PlayerMotion.panel(): Panel? = when {
    sheet.targetValue > 0.5f -> if (info) Panel.INFO else Panel.QUEUE
    lyrics.targetValue > 0.5f -> Panel.LYRICS
    else -> null
}

/** Opens [p] in the panel, or shuts the panel where it is open already. */
internal fun PlayerMotion.show(p: Panel) = when {
    p == panel() -> shutPanel()
    p == Panel.LYRICS -> toggleLyrics()
    p == Panel.INFO -> openInfo()
    else -> openQueue()
}

/** Both: the song info may have the queue or the lyrics under it. */
internal fun PlayerMotion.shutPanel() {
    if (sheet.targetValue > 0f) run(sheet, 0f)
    if (lyrics.targetValue > 0f) runLyrics(0f)
}

/**
 * Layout 3's panel at the pages' right, over [foot] dp of the window's foot: the playing song's lyrics, queue or song info,
 * the player's own parts on the player's own background. [width] dp with its margins, [now] of them in view.
 */
@Composable
internal fun BoxScope.SidePanel(app: PcApp, motion: PlayerMotion, actions: PlateauActions, width: Float, now: () -> Float, foot: Float, leave: () -> Unit) {
    val open = motion.panel()
    // (what was open goes out with it)
    var last by remember { mutableStateOf(open ?: Panel.LYRICS) }
    if (open != null) last = open
    if (open == null && now() <= 0.5f) return
    val s by app.store.state.collectAsState()
    val ready by app.art.ready.collectAsState()
    var art by remember { mutableStateOf<Art?>(null) }
    // (the next song's cover may still be on its way: the last one's stays)
    s.track?.let { ready[it.id] }?.let { art = it }
    val dark = LocalLook.current.dark
    BoxWithConstraints(Modifier.align(Alignment.TopEnd).offset { IntOffset((width - now()).dp.roundToPx(), 0) }.requiredWidth(width.dp)
        .padding(start = 4.dp, top = PcLayout.GAP.dp, end = PcLayout.GAP.dp, bottom = foot.dp).fillMaxSize().clip(SHAPE).testTag(TAG_PANEL)) {
        val w = maxWidth.value
        StageBack(art, dark = dark, pour = 1f, pourAt = LBox(0f, 0f, w, w))
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    PanelTab(stringResource(R.string.set_lyrics), last == Panel.LYRICS) { if (last != Panel.LYRICS) motion.show(Panel.LYRICS) }
                    PanelTab(stringResource(R.string.lyrics_queue), last == Panel.QUEUE) { if (last != Panel.QUEUE) motion.show(Panel.QUEUE) }
                    PanelTab(stringResource(R.string.pc_song_info), last == Panel.INFO) { if (last != Panel.INFO) motion.show(Panel.INFO) }
                }
                Box(Modifier.size(44.dp).pressable(Press.ICON, { motion.shutPanel() }, stringResource(R.string.close)), contentAlignment = Alignment.Center) { Icon(BIcon.CLOSE, Color.White, Modifier.size(20.dp), size = 18f) }
            }
            Crossfade(last, Modifier.weight(1f).fillMaxWidth(), tween(200), label = "panel") { p ->
                when (p) {
                    Panel.LYRICS -> PanelLyrics(app, motion, leave)
                    Panel.INFO -> SongInfo(Modifier.fillMaxSize().padding(top = 4.dp), app, s.track) { motion.shutPanel(); leave() }
                    Panel.QUEUE -> Queue(app, queueList(app, s), Int.MAX_VALUE, rememberScrollState(), actions,
                        top = 6f, end = Layout.QUEUE_SIDE, toLyrics = null) { leave() }
                }
            }
        }
    }
}

@Composable
private fun PanelTab(name: String, on: Boolean, onClick: () -> Unit) = Box(Modifier.height(44.dp).pressable(Press.ICON, onClick, name, tip = null).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
    BasicText(name, style = TextStyle(fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = Color.White.copy(alpha = if (on) 1f else 0.6f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The player's lyrics page in the panel: its lines, its clock, its buttons at the foot. */
@Composable
private fun PanelLyrics(app: PcApp, motion: PlayerMotion, leave: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val s by app.store.state.collectAsState()
    val found by app.lyrics.lyrics.collectAsState()
    val version by app.browse.lyrics.version.collectAsState()
    val t = s.track
    val state = t?.let { found[it.id] }
    val raw = (state as? LyricsFor.Found)?.lyrics
    val marked = app.lyricOffsets.startOf(t?.id)
    val borrowed = stringResource(R.string.lyr_other_version_timed)
    val words = remember(raw, marked, t?.durationMs, s.bpm) { LyricsBorrow.forTrack(raw, t?.title, t?.durationMs ?: 0L, marked, borrowed, s.bpm ?: 0f) }
    val off = app.lyricOffsets.shiftOf(t?.id)
    val size = LyricsPrefs.Size.of(LyricsPrefs.mainSizes(maxWidth.value, maxHeight.value, foldSplit = false, expanded = false), page = true)
    val style = remember(version, size) { LyricsStyle.ofSp(app.browse.lyrics.sp(size)) }
    val top = maxHeight.value
    if (words != null) {
        val korean = java.util.Locale.getDefault().language == "ko"
        val lines = stillSame(remember(words, s.singOn, korean) { LyricsTimeline.shown(words, s.singOn, preview = false, koreanCredits = korean) })
        val source = remember(words) { LyricsInfo.sourceLine(words, { app.getString(R.string.lyrics_top_lyrics, it) }, { app.getString(R.string.lyrics_top_trans, it) }) }
        val line: ((Boolean) -> (@Composable () -> Unit)?) = { first -> source?.let { l -> { LyricsSourceLine(l, top = first) { app.lyricsInfo = t } } } }
        LyricsPage(lines, { app.lyricClock.at(s.playback, t?.id, android.os.SystemClock.elapsedRealtime()) - off }, { app.play.seek(it + off) },
            Modifier.fillMaxSize().padding(start = LyricsLook.PAD.dp, end = LyricsLook.PAD.dp, bottom = (Layout.CHIPS_H + 4f).dp).testTag(TAG_PANEL_LYRICS),
            anchor = (top * LyricsLook.ANCHOR).dp, style = style, header = line(true), footer = line(false))
    } else if (state == LyricsFor.Looking || state == LyricsFor.None)
        LyricsWord(stringResource(if (state == LyricsFor.None) R.string.lyrics_not_found else R.string.lyrics_looking), Modifier.align(Alignment.Center).padding(horizontal = 20.dp), LyricsStyle.ofSp(WAIT_SP), center = true)
    val here = { startLyricsHere(app, t, raw, s.playback.positionAt(android.os.SystemClock.elapsedRealtime())) }
    val startNow = words != null && words.synced && words.srcDurationMs > 0 && (t?.durationMs ?: 0L) > 0 && abs(words.srcDurationMs - t!!.durationMs) > START_NOW_MS && off == 0L && marked < 0
    val menus = LocalMenus.current
    Chips(Modifier.align(Alignment.BottomEnd).fillMaxWidth().height(Layout.CHIPS_H.dp).padding(end = 10.dp, bottom = 8.dp), words?.hasPron == true, s.singOn, startNow, here, motion, app, queue = false) {
        menus?.pop(aaEntries(app, app, t?.id, words, here, size, leave), heading = app.getString(R.string.set_lyrics), anchor = menus.anchor("chip_Aa"))
    }
}

internal const val TAG_PANEL = "pc_panel"
internal const val TAG_PANEL_LYRICS = "pc_panel_lyrics"
