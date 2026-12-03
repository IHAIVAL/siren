package com.oneuibook.prism

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dokar.amlv.FadingEdges
import com.dokar.amlv.LyricsView
import com.dokar.amlv.rememberLyricsViewState
import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeLyricsView
import com.mocharealm.accompanist.lyrics.ui.composable.list.rememberLyricsLazyListState

/**
 * Two open-source lyrics views tried on the playing song (user 2026-12-03, "이런느낌의 오픈소스중에 애니메이션 포크해올만한거
 * 있나 체크좀" / "다 써봐"), Settings > Debug > 가사 애니메이션 비교:
 *  - Accompanist lyrics-ui (github.com/6xingyv/accompanist-lyrics-ui, Apache-2.0, Maven `com.mocharealm.accompanist:lyrics-ui`):
 *    word fill, translation and pronunciation lines, blur and spring scrolling in the Apple Music manner;
 *  - amlv (github.com/dokar3/amlv, Apache-2.0, last changed 2023, vendored in `com.dokar.amlv`): line scale and fade with
 *    a staggered spring, lines only (no words, translation or pronunciation).
 * Both follow the player's position with this song's nudge and borrowed timing ([Lyrics.forDisplay]). Nothing in the
 * player changes until the user picks one.
 */
internal object LyricsLab {
    const val ACCOMPANIST = 0
    const val AMLV = 1
    /** The view shown first (tests take a picture of each). */
    @JvmField var startWith = ACCOMPANIST

    @JvmStatic fun view(m: MainActivity): ComposeView = ComposeView(m).apply { setContent { Lab(m) } }

    /** Our synced lyrics as amlv's lines: each to the next line's start (or its own end). */
    @JvmStatic
    fun toAmlv(r: Lyrics.Result, title: String, durationMs: Long): com.dokar.amlv.Lyrics {
        val lines = r.lines.filter { !it.text.isNullOrBlank() }
        val out = lines.mapIndexed { i, l ->
            val end = when {
                l.endTime > l.time -> l.endTime
                i + 1 < lines.size -> lines[i + 1].time
                else -> l.time + 4000
            }
            com.dokar.amlv.Lyrics.Line(l.text, Math.max(0L, l.time), Math.max(0L, end - l.time))
        }
        return com.dokar.amlv.Lyrics(title, null, null, if (durationMs > 0) durationMs else null, out)
    }

    /** Our synced lyrics as Accompanist's: word timing as syllables where there is any; translation and pronunciation kept. */
    @JvmStatic
    fun toAccompanist(r: Lyrics.Result, title: String): SyncedLyrics {
        val lines = r.lines.filter { !it.text.isNullOrBlank() }
        val out = ArrayList<ISyncedLine>(lines.size)
        for ((i, l) in lines.withIndex()) {
            val start = l.time.toInt()
            val end = when {
                l.endTime > l.time -> l.endTime
                i + 1 < lines.size -> Math.max(l.time + 1, lines[i + 1].time)
                else -> l.time + 4000
            }.toInt()
            val trans = l.trans?.takeIf { it.isNotBlank() }
            val pron = l.pron?.takeIf { it.isNotBlank() }
            val words = l.words
            if (!words.isNullOrEmpty()) {
                val syl = words.map { w -> KaraokeSyllable(w.text, w.start.toInt(), (w.start + w.duration).toInt()) }
                out.add(KaraokeLine.MainKaraokeLine(syl, trans, KaraokeAlignment.Unspecified, start, Math.max(end, syl.last().end), pron))
            } else {
                out.add(SyncedLine(l.text, trans, start, end, pron))
            }
        }
        return SyncedLyrics(out, title)
    }
}

@Composable
private fun Lab(m: MainActivity) {
    val t = Player.track
    var which by remember { mutableIntStateOf(LyricsLab.startWith) }
    var res by remember { mutableStateOf<Lyrics.Result?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(t?.id) {
        loaded = false
        Lyrics.fetch(t) { r -> res = if (r == null || t == null) null else Lyrics.forDisplay(m, t.id, r); loaded = true }
    }
    var pos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(t?.id) {
        while (true) {
            withFrameMillis { }
            pos = Math.max(0L, Player.position() + Lyrics.syncOffsetMs(m, t?.id))
        }
    }
    // (the bottom bar and the mini player sit over the page's foot: the box ends above them)
    val h = (LocalConfiguration.current.screenHeightDp * 0.58f).dp
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color(0xFF2A2A35)).padding(4.dp)) {
            for ((k, name) in listOf(LyricsLab.ACCOMPANIST to "Accompanist", LyricsLab.AMLV to "amlv")) {
                val on = which == k
                Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) Color(0xEBFFFFFF) else Color.Transparent)
                    .clickable { which = k }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    BasicText(name, style = TextStyle(color = if (on) Color(0xFF1C1C1E) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
                }
            }
        }
        BasicText(m.getString(if (which == LyricsLab.ACCOMPANIST) R.string.lyrics_lab_accompanist else R.string.lyrics_lab_amlv),
            style = TextStyle(color = Color(0xFF8E8E93), fontSize = 13.sp))   // (gray: readable on the light and the dark theme)
        val bg = Brush.verticalGradient(listOf(Color(0xFF2A2A35), Color(0xFF101014)))
        Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(28.dp)).background(bg)) {
            val r = res
            when {
                t == null || (loaded && (r == null || !r.synced)) -> Note(m.getString(R.string.lyrics_lab_none))
                r == null -> Note(m.getString(R.string.lyrics_lab_loading))
                which == LyricsLab.ACCOMPANIST -> AccompanistPane(r, t, { pos })
                else -> AmlvPane(r, t, { pos })
            }
        }
    }
}

@Composable
private fun Note(text: String) = Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
    BasicText(text, style = TextStyle(color = Color(0xB3FFFFFF), fontSize = 15.sp, textAlign = TextAlign.Center))
}

@Composable
private fun AccompanistPane(r: Lyrics.Result, t: Player.Track, pos: () -> Long) {
    val lyrics = remember(r) { LyricsLab.toAccompanist(r, t.name ?: "") }
    val state = rememberLyricsLazyListState()
    KaraokeLyricsView(state, lyrics, { pos().toInt() }, { line -> Player.seek(line.start.toLong()) }, {},
        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp))
}

@Composable
private fun AmlvPane(r: Lyrics.Result, t: Player.Track, pos: () -> Long) {
    val lyrics = remember(r) { LyricsLab.toAmlv(r, t.name ?: "", t.duration) }
    val state = rememberLyricsViewState(lyrics)
    // (amlv keeps its own clock: kept on the player's, playing and paused with it)
    LaunchedEffect(state) {
        while (true) {
            withFrameMillis { }
            val p = pos()
            if (Math.abs(state.position - p) > 400) state.seekTo(p)
            if (Player.playing && !state.isPlaying) state.play()
            else if (!Player.playing && state.isPlaying) state.pause()
        }
    }
    LyricsView(state, Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 120.dp, bottom = 240.dp), darkTheme = true,
        fadingEdges = FadingEdges(top = 24.dp, bottom = 96.dp))
}
