package com.oneuibook.siren.next.desktop.shell

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.Length
import com.oneuibook.siren.next.desktop.design.MovingCover
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.PlainSheet
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.Segments
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.SmallRow
import com.oneuibook.siren.next.desktop.design.WordLink
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.named
import com.oneuibook.siren.next.desktop.design.rememberCoverClip
import com.oneuibook.siren.next.desktop.design.wheel
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.SongInfo
import com.oneuibook.siren.next.ui.StageBack
import com.oneuibook.siren.next.ui.menuAnchor

internal const val TAG_PANEL = "pc_panel"

/** The panel at the right: what plays now, its lyrics, the queue; the song's info over them, for as long as it is asked for. */
@Composable
internal fun RightPanel(p: Player, s: PlayerState, tab: PanelTab, art: com.oneuibook.siren.next.art.Art?, modifier: Modifier = Modifier) = PlainSheet(modifier.testTag(TAG_PANEL)) {
    val shell = p.shell
    val look = LocalLook.current
    if (tab == PanelTab.INFO) {
        // (the phone's page, white on the cover's own ground)
        StageBack(art, dark = true)
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Words(stringResource(R.string.pc_song_info), ink(Sizes.BODY, androidx.compose.ui.graphics.Color.White, STRONG), Modifier.weight(1f))
                IconButton(BIcon.CLOSE, stringResource(R.string.close), ink = androidx.compose.ui.graphics.Color.White, size = 12) { shell.open(PanelTab.NOW) }
            }
            SongInfo(Modifier.fillMaxSize().padding(top = 6.dp), p.app, s.track) { shell.leave() }
        }
        return@PlainSheet
    }
    Column(Modifier.fillMaxSize()) {
        Segments(listOf(PanelTab.NOW to stringResource(R.string.pc_now), PanelTab.LYRICS to stringResource(R.string.set_lyrics), PanelTab.QUEUE to stringResource(R.string.pc_queue)), tab,
            Modifier.padding(start = 12.dp, top = 12.dp, end = 12.dp)) { shell.open(it) }
        when (tab) {
            PanelTab.NOW -> NowSide(p, s)
            PanelTab.LYRICS -> {
                s.track?.let { t -> SmallRow(t.title, t.artist, t.artUrl, Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp), now = true) { Length(t.durationMs) } }
                LyricsSide(p, s)
            }
            else -> QueueView(p, s)
        }
    }
}

/** The playing song's cover, whole, with its names, what it sounds like, and what comes next. */
@Composable
private fun NowSide(p: Player, s: PlayerState) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val look = LocalLook.current
    val t = s.track
    if (t == null) { Note(stringResource(R.string.pc_nothing), Modifier.align(Alignment.Center)); return@BoxWithConstraints }
    // (three songs under it have their place)
    val cover = minOf(maxWidth.value - 24f, maxHeight.value - 278f).coerceAtLeast(120f)
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().wheel(scroll).verticalScroll(scroll).padding(horizontal = 12.dp)) {
        Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
            val form = RoundedCornerShape(12.dp)
            Art(t.artUrl, Modifier.size(cover.dp).hit({}, stringResource(R.string.pc_whole_twice), Mark.NONE, twice = { p.shell.whole(true) }).named(stringResource(R.string.pc_whole)), form, px = 640, rim = true)
            // (under what plays over the whole window it stands still)
            MovingCover(p.app.clips, rememberCoverClip(p.app, t.id), s.playback.playing && !p.shell.whole, Modifier.size(cover.dp), Modifier.clip(form).border(0.7.dp, look.coverRim, form))
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Words(t.title, ink(Sizes.SECTION, look.text, STRONG, -0.01f, 1.25f), lines = 2)
                Row(Modifier.padding(top = 1.dp)) {
                    Words(t.artist, ink(13f, look.text2), Modifier.weight(1f, fill = false).hit(p::artist, mark = Mark.BUTTON))
                    if (t.album.isNotEmpty()) {
                        Words(" · ", ink(13f, look.text2))
                        Words(t.album, ink(13f, look.text2), Modifier.weight(1f, fill = false).hit(p::album, mark = Mark.BUTTON))
                    }
                }
            }
            Heart(p, s, look.text, look.accent)
            IconButton(BIcon.MORE, stringResource(R.string.pc_more), Modifier.menuAnchor("more"), onClick = p.menus::more)
        }
        Row(Modifier.padding(top = 8.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            QualityTag(p, s, look.text2, Modifier.padding(end = 6.dp))
            val from = when (Quality.source(s)) { Source.SPOTIFY -> R.string.nav_source_spotify; Source.YTM -> R.string.nav_source_ytm; Source.LOCAL -> R.string.pc_music; else -> null }
            if (from != null) Words(stringResource(from), ink(11.5f, look.text2))
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, start = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Words(stringResource(R.string.pc_next_songs), ink(Sizes.BODY, look.text, STRONG), Modifier.weight(1f))
            WordLink(stringResource(R.string.pc_queue_open), size = 12f) { p.shell.open(PanelTab.QUEUE) }
        }
        if (s.upNext.isEmpty()) Note(stringResource(R.string.queue_empty), Modifier.padding(start = 4.dp, bottom = 8.dp))
        s.upNext.take(3).forEachIndexed { i, n ->
            SmallRow(n.title, n.artist, n.artUrl, play = { p.app.playFromQueue(i) }) { Length(n.durationMs) }
        }
    }
}
