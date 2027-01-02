package com.oneuibook.siren.next.desktop.shell

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.raised
import com.oneuibook.siren.next.desktop.design.small
import com.oneuibook.siren.next.layout.LyricsLook
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsBorrow
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsInfo
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.settings.LyricsPrefs
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.ui.LocalMenus
import com.oneuibook.siren.next.ui.LyricsPage
import com.oneuibook.siren.next.ui.LyricsSourceLine
import com.oneuibook.siren.next.ui.LyricsStyle
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.START_NOW_MS
import com.oneuibook.siren.next.ui.aaEntries
import com.oneuibook.siren.next.ui.menuAnchor
import com.oneuibook.siren.next.ui.shareLine
import com.oneuibook.siren.next.ui.startLyricsHere
import com.oneuibook.siren.next.ui.stillSame
import kotlin.math.abs

internal const val TAG_LYRICS = "pc_lyrics"

/** The playing song's words as they are shown and timed here. [raw]: as they were found. */
internal class SongWords(val state: LyricsFor?, val raw: Lyrics?, val words: Lyrics?, val off: Long, val marked: Long)

@Composable
internal fun rememberSongWords(app: PcApp, s: PlayerState): SongWords {
    val found by app.lyrics.lyrics.collectAsState()
    val t = s.track
    val state = t?.let { found[it.id] }
    val raw = (state as? LyricsFor.Found)?.lyrics
    val marked = app.lyricOffsets.startOf(t?.id)
    val borrowed = stringResource(R.string.lyr_other_version_timed)
    val words = remember(raw, marked, t?.durationMs, s.bpm) { LyricsBorrow.forTrack(raw, t?.title, t?.durationMs ?: 0L, marked, borrowed, s.bpm ?: 0f) }
    return SongWords(state, raw, words, app.lyricOffsets.shiftOf(t?.id), marked)
}

/** Where the song is in its words. */
internal fun SongWords.now(app: PcApp, s: PlayerState): Long = app.lyricClock.at(s.playback, s.track?.id, SystemClock.elapsedRealtime()) - off

/**
 * The playing song's lyrics, their lines drawn by the player's own part, in the colour of the ground they stand on, with what belongs to
 * them at the foot. [whole]: over the whole window, in its size. [few]: a few lines under the small window's cover, as much smaller and
 * with nothing at the foot, and only words that are timed; [none] stands there without them. They are no way through the song: a
 * press there moves the window.
 */
@Composable
internal fun LyricsSide(p: Player, s: PlayerState, modifier: Modifier = Modifier, whole: Boolean = false, few: Boolean = false, none: @Composable () -> Unit = {}) = BoxWithConstraints(modifier.fillMaxSize()) {
    val app = p.app
    val look = LocalLook.current
    val sizes by app.browse.lyrics.sizes.collectAsState()
    val t = s.track
    val song = rememberSongWords(app, s)
    val (state, raw, words) = Triple(song.state, song.raw, song.words)
    val off = song.off
    val size = if (whole) LyricsPrefs.Size.MAIN_PAGE else LyricsPrefs.Size.COVER_PAGE
    val style = remember(sizes, size, few) { LyricsStyle.ofSp(app.browse.lyrics.sp(size).let { if (few) (it * FEW).coerceIn(14f, 22f) else it }) }
    val h = maxHeight.value
    if (few && words?.synced != true) { none(); return@BoxWithConstraints }
    if (words == null) {
        if (state == LyricsFor.Looking || state == LyricsFor.None || t == null)
            Note(stringResource(if (t == null) R.string.pc_nothing else if (state == LyricsFor.None) R.string.lyrics_not_found else R.string.lyrics_looking), Modifier.align(Alignment.Center).padding(horizontal = 20.dp))
        return@BoxWithConstraints
    }
    val korean = java.util.Locale.getDefault().language == "ko"
    val lines = stillSame(remember(words, s.singOn, korean) { LyricsTimeline.shown(words, s.singOn, preview = false, koreanCredits = korean) })
    val source = remember(words) { LyricsInfo.sourceLine(words, { app.getString(R.string.lyrics_top_lyrics, it) }, { app.getString(R.string.lyrics_top_trans, it) }) }
    val line: ((Boolean) -> (@Composable () -> Unit)?) = { first -> source?.let { l -> { LyricsSourceLine(l, top = first) { app.lyricsInfo = t } } } }
    // (the lines are drawn in white for the phone's dark player: on a light ground each keeps its strength in the ground's ink)
    val tint = remember(look.dark) { if (look.dark) null else ColorFilter.tint(look.text) }
    if (few) {
        LyricsPage(lines, { song.now(app, s) }, {}, Modifier.fillMaxSize().graphicsLayer { colorFilter = tint }.testTag(TAG_LYRICS), anchor = minOf(h * FEW_ANCHOR, h / 2f - FEW_LINE).coerceAtLeast(0f).dp, style = style)
        return@BoxWithConstraints
    }
    // (the line's own menu, at the mouse)
    val menus = LocalMenus.current
    val share: (List<LyricsTimeline.Shown>, Int) -> Unit = { page, i -> menus?.pop(listOf(MenuEntry(app.getString(R.string.lyrics_share), BIcon.LINK) { shareLine(app, t, words, page, i) })) }
    LyricsPage(lines, { song.now(app, s) }, { app.play.seek(it + off) },
        Modifier.fillMaxSize().graphicsLayer { colorFilter = tint }.testTag(TAG_LYRICS), anchor = (h * if (whole) LyricsLook.BIG_ANCHOR else LyricsLook.ANCHOR).dp, style = style, header = line(true), footer = line(false), onShare = share)
    val here = { startLyricsHere(app, t, raw, s.playback.positionAt(SystemClock.elapsedRealtime())) }
    Row(Modifier.align(Alignment.BottomEnd).padding(end = if (whole) 0.dp else 12.dp, bottom = if (whole && FS) (FS_CTRL + 4f).dp else if (whole) 20.dp else 12.dp).then(if (FS && whole) Modifier.graphicsLayer { alpha = 0f } else Modifier), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (words.synced && words.srcDurationMs > 0 && (t?.durationMs ?: 0L) > 0 && abs(words.srcDurationMs - t!!.durationMs) > START_NOW_MS && off == 0L && song.marked < 0)
            Small(stringResource(R.string.lyrics_start_now), false, onClick = here)
        Small("Aa", false, Modifier.menuAnchor("chip_Aa")) { menus?.pop(aaEntries(app, app, t?.id, words, here, size) { p.shell.leave() }, heading = app.getString(R.string.set_lyrics), anchor = menus.anchor("chip_Aa")) }
        if (words.hasPron) Small("Sing", s.singOn) { app.toggleSing() }
    }
}

/** How large the small window's lines are beside the panel's, and how far down of their place the sung one stands; in the middle where there is room for it alone. */
private const val FEW = 17f / LyricsLook.SP
private const val FEW_ANCHOR = 0.34f
/** Half a line with its translation, dp. */
private const val FEW_LINE = 26f

/** A small word to press over the lines, or beside a heart. */
@Composable
internal fun Small(name: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val look = LocalLook.current
    val ground = if (on) look.text else if (look.dark) look.text.copy(alpha = 0.16f) else look.small(look.raised)
    Box(modifier.height(28.dp).hit(onClick, mark = Mark.BUTTON).background(ground, SquircleShape).background(look.text.copy(alpha = if (on) 0f else 0.06f), SquircleShape).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
        Words(name, ink(12.5f, if (on) look.bg else look.text, STRONG))
    }
}
