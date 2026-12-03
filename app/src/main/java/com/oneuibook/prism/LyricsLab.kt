package com.oneuibook.prism

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeLyricsView
import com.mocharealm.accompanist.lyrics.ui.composable.list.rememberLyricsLazyListState

/**
 * An open-source lyrics view tried on the playing song (user 2026-12-03, "이런느낌의 오픈소스중에 애니메이션 포크해올만한거
 * 있나 체크좀" / "다 써봐"), Settings > Debug > 가사 애니메이션 비교: Accompanist lyrics-ui
 * (github.com/6xingyv/accompanist-lyrics-ui, Apache-2.0, Maven `com.mocharealm.accompanist:lyrics-ui`): word fill,
 * translation and pronunciation lines, blur and spring scrolling in the Apple Music manner. amlv was tried too and dropped
 * (lines only). On 0.14.0 the user saw no word fill ("단어단위 지원을 안하는걸로 보였음"): the song was timed by the line,
 * which our lyrics page fills by letters ([NowPlaying.estimatedProgress]); Accompanist now gets the same estimate as
 * syllables ("ㅇㅇ", 2026-12-03). It follows the player's position with this song's nudge and borrowed timing
 * ([Lyrics.forDisplay]). Nothing in the player changes until the user picks it.
 */
internal object LyricsLab {
    @JvmStatic fun view(m: MainActivity): ComposeView = ComposeView(m).apply { setContent { Lab(m) } }

    /** Our synced lyrics as Accompanist's: word timing as syllables where there is any; translation and pronunciation kept. */
    /**
     * The lyrics page's caption under each line (user 12-03 21:58 / 22:01, "셋 다 밝아도 되잖아"): the translation right
     * under the line, then the pronunciation with Sing on, both in the row Accompanist draws at full strength (its
     * "phonetic" row; its "translation" row is drawn at 20%).
     */
    @JvmStatic
    fun captionsBright(s: SyncedLyrics, sing: Boolean): SyncedLyrics = s.copy(lines = s.lines.map { l ->
        fun cap(trans: String?, pron: String?): String? =
            listOfNotNull(trans?.takeIf { it.isNotBlank() }, pron?.takeIf { sing && it.isNotBlank() }).joinToString("\n").ifEmpty { null }
        when (l) {
            is KaraokeLine.MainKaraokeLine -> l.copy(translation = null, phonetic = cap(l.translation, l.phonetic))
            is SyncedLine -> l.copy(translation = null, phonetic = cap(l.translation, l.phonetic))
            else -> l
        }
    })

    @JvmStatic
    @JvmOverloads
    fun toAccompanist(r: Lyrics.Result, title: String, keepCredits: Boolean = false): SyncedLyrics {
        val out = ArrayList<ISyncedLine>(r.lines.size)
        // (user 12-03 22:47, "음표랑 저 맨위 작사작곡 이런게 겹침": credit lines (作词 : …, and the tags before the first
        // lyric such as "Anime ver. MV") are not lyrics; they are left out, so they are never the sung line and the time
        // before the first lyric is the intro, with its dots)
        val firstLyric = r.lines.indexOfFirst { l -> !l.text.isNullOrBlank() && !Lyrics.isCreditLine(l) && !isTagLine(l.text) }
        // (the lyrics page keeps them in view (keepCredits), dimmed: a line with no time span is never the focused one;
        // the preview leaves them out)
        fun credit(i: Int, l: Lyrics.Line) = Lyrics.isCreditLine(l) || (i < firstLyric && isTagLine(l.text))
        if (keepCredits) {
            val all = r.lines.withIndex().filter { !it.value.text.isNullOrBlank() }
            val lyricsOnly = toAccompanist(r, title, false).lines
            val out = ArrayList<ISyncedLine>(all.size)
            var k = 0
            for ((i, l) in all) {
                if (credit(i, l)) out.add(SyncedLine(l.text, null, l.time.toInt(), l.time.toInt(), null))
                else if (k < lyricsOnly.size) out.add(lyricsOnly[k++])
            }
            return SyncedLyrics(out, title)
        }
        val lines = r.lines.withIndex().filter { (i, l) -> !l.text.isNullOrBlank() && !credit(i, l) }
        for ((k, iv) in lines.withIndex()) {
            val (i, l) = iv
            val start = l.time.toInt()
            val end = when {
                l.endTime > l.time -> l.endTime
                k + 1 < lines.size -> Math.max(l.time + 1, lines[k + 1].value.time)
                else -> l.time + 4000
            }.toInt()
            val trans = l.trans?.takeIf { it.isNotBlank() }
            val pron = l.pron?.takeIf { it.isNotBlank() }
            val words = l.words
            val syl = if (!words.isNullOrEmpty()) words.map { w -> KaraokeSyllable(w.text, w.start.toInt(), (w.start + w.duration).toInt()) }
                else estimatedSyllables(r, i)
            if (syl.isNotEmpty()) {
                out.add(KaraokeLine.MainKaraokeLine(syl, trans, KaraokeAlignment.Unspecified, start, Math.max(end, syl.last().end), pron))
            } else {
                out.add(SyncedLine(l.text, trans, start, end, pron))
            }
        }
        return SyncedLyrics(out, title)
    }

    private val TAG_LINE = Regex("(?i)(\\bver\\.|\\bversion\\b|\\bM/?V\\b|music video|\\bTV size\\b|\\bfull size\\b|^\\s*[(\\[【].*[)\\]】]\\s*$)")

    /** A tag before the first lyric ("Anime ver. MV", "(TV size)"), not a lyric. */
    @JvmStatic
    fun isTagLine(t: String?): Boolean = t != null && TAG_LINE.containsMatchIn(t)

    /**
     * A line timed by the line only, as syllables of one letter each over the time our lyrics page fills it in
     * ([NowPlaying.estimatedProgress]: evenly by letters, at most 0.45 s a letter, to the line's end or the next line's
     * start); spaces go with the letter before them. Empty where the page does not fill (♪, no time).
     */
    @JvmStatic
    fun estimatedSyllables(r: Lyrics.Result, i: Int): List<KaraokeSyllable> {
        val line = r.lines[i]
        val t = line.text?.trim() ?: return emptyList()
        if (t.isEmpty() || t == "♪") return emptyList()
        val end = if (line.explicitEnd) line.endTime else if (i + 1 < r.lines.size) r.lines[i + 1].time else line.time + 5000L
        val letters = t.count { !it.isWhitespace() }
        if (letters == 0) return emptyList()
        val span = Math.min(end - line.time, Math.max(800L, letters * 450L))
        if (span <= 0) return emptyList()
        val each = span.toDouble() / letters
        // (the letters' texts first, a space joined to the letter before it, then their times)
        val parts = ArrayList<String>(letters)
        val lead = StringBuilder()
        var at = 0
        while (at < t.length) {
            val cp = t.codePointAt(at)
            val ch = String(Character.toChars(cp))
            at += ch.length
            if (Character.isWhitespace(cp)) {
                if (parts.isEmpty()) lead.append(ch) else parts[parts.size - 1] = parts[parts.size - 1] + ch
            } else {
                parts.add(if (parts.isEmpty()) lead.toString() + ch else ch)
            }
        }
        val out = ArrayList<KaraokeSyllable>(parts.size)
        for ((n, text) in parts.withIndex()) {
            val s0 = line.time + Math.round(each * n)
            val s1 = line.time + Math.round(each * (n + 1))
            out.add(KaraokeSyllable(text, s0.toInt(), Math.max(s0 + 1, s1).toInt()))
        }
        return out
    }
}

@Composable
private fun Lab(m: MainActivity) {
    val t = Player.track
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
    val h = (LocalConfiguration.current.screenHeightDp * 0.62f).dp
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BasicText(m.getString(R.string.lyrics_lab_accompanist),
            style = TextStyle(color = Color(0xFF8E8E93), fontSize = 13.sp))   // (gray: readable on the light and the dark theme)
        val bg = Brush.verticalGradient(listOf(Color(0xFF2A2A35), Color(0xFF101014)))
        Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(28.dp)).background(bg)) {
            val r = res
            when {
                t == null || (loaded && (r == null || !r.synced)) -> Note(m.getString(R.string.lyrics_lab_none))
                r == null -> Note(m.getString(R.string.lyrics_lab_loading))
                else -> AccompanistPane(r, t, { pos })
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
