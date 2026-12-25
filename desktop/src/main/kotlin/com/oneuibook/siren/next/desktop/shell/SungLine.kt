package com.oneuibook.siren.next.desktop.shell

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.Times
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.ui.stillSame
import kotlinx.coroutines.delay

internal const val TAG_SUNG = "pc_sung_line"

/**
 * The line that is sung, with its translation, for who watches a song's video without the lyrics beside it; nothing between the lines and
 * for words without times. [plate]: what it lies on.
 */
@Composable
internal fun SungLine(app: PcApp, s: PlayerState, modifier: Modifier, plate: @Composable () -> Modifier) {
    val song = rememberSongWords(app, s)
    val lines = stillSame(remember(song.words) { song.words?.let { LyricsTimeline.shown(it, sing = false, preview = true) }.orEmpty() })
    var sung by remember { mutableStateOf<LyricsTimeline.Shown?>(null) }
    LaunchedEffect(lines, s.playback, song.off) {
        do {
            sung = (LyricsTimeline.slot(lines, song.now(app, s)) as? LyricsTimeline.Slot.Sung)?.let { lines.getOrNull(it.index) }
            delay(TICK_MS)
        } while (s.playback.playing && lines.isNotEmpty())
    }
    Crossfade(sung, modifier, tween(Times.PANEL), label = "sung") { l ->
        if (l != null) Column(Modifier.testTag(TAG_SUNG).then(plate()).background(PLATE, SHAPE).padding(horizontal = 14.dp, vertical = 9.dp)) {
            Words(l.text, ink(19f, Color.White, STRONG), lines = 2)
            l.caption?.let { Words(it, ink(13f, Color.White.copy(alpha = 0.86f), STRONG), Modifier.padding(top = 2.dp), lines = 2) }
        }
    }
}

internal val SHAPE = RoundedCornerShape(14.dp)
private const val TICK_MS = 60L
