package com.oneuibook.siren.next.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import com.mocharealm.accompanist.lyrics.ui.composable.list.LyricsScrollChain
import com.mocharealm.accompanist.lyrics.ui.composable.list.rememberLyricsLazyListState
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeBreathingDots
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeLineText
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeLyricsView
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsAnchor
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsFade
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.lyrics.LyricsTimeline.Shown
import com.oneuibook.siren.next.lyrics.LyricsTimeline.Slot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The lyrics, drawn by Accompanist lyrics-ui (b32, user 12-06 "가사 애니메이션 직접 판거 너무 이상한데 걍 외부 라이브러리
 * 써"; replaces the renderer written here on 12-05): the page and the preview over the plateau are the library's own
 * lines, set up as the old app's PlayerLyricsAcc and PlayerLineAcc had them. What is ours is only what goes in
 * ([LyricsTimeline.shown]: which lines, their captions and timing) and where the views sit.
 */
data class LyricsStyle(val lineSp: Float = 26f, val captionSp: Float = 17f) {
    /** The same look [k] times larger (Settings > Lyrics > size, Aa). */
    fun scaled(k: Float) = LyricsStyle(lineSp * k, captionSp * k)

    companion object {
        val DEFAULT = LyricsStyle()
        val SHADOW = Shadow(Color(0x99000000), Offset(0f, 2f), 16f)
        /**
         * The lines' follow springs (old PlayerLyricsAcc.CHAIN, user 12-03 20:37 "줄 올라갈때 튀는거만 조금 줄여서"):
         * damping 18 at stiffness 100, a ratio of 0.9 where the library's own 12 overshoots, a looser pull between lines.
         */
        val CHAIN = LyricsScrollChain(stiffness = 100f, damping = 18f, coupling = 0.5f)
    }
}

/**
 * Our lines as the library's (old LyricsLab.toAccompanist + captionsBright): word timing as syllables, a line timed
 * only as a whole filled letter by letter over its span; a credit line has no time span, so it is never the sung one,
 * and its text is never lit;
 * the caption (translation, then the pronunciation with Sing) goes in the row the library draws at full strength (its
 * "phonetic" row; its "translation" row is drawn at 20 %).
 */
object LyricsAcc {
    /** A time no song reaches (a day in). */
    const val NEVER = 86_400_000

    fun convert(lines: List<Shown>, title: String = ""): SyncedLyrics = SyncedLyrics(lines.map(::line), title)

    fun line(l: Shown): ISyncedLine {
        val start = l.startMs.coerceAtLeast(0).toInt()
        // (b42, "가사 시작할때 … 밝게": the library draws a line whose text's time has come at full strength, and a line
        // without a span is past from its first moment, so a credit stood out over the lines not sung yet. Its text is
        // timed at a moment that never comes: it keeps the look of a line still to be sung, and with no span of its
        // own it is never the sung one)
        if (l.credit) return KaraokeLine.MainKaraokeLine(
            listOf(KaraokeSyllable(l.text, NEVER, NEVER + 1)), null, KaraokeAlignment.Unspecified, start, start, null,
        )
        val end = max(l.endMs, l.startMs + 1).toInt()
        val syl = syllables(l)
        return if (syl.isEmpty()) SyncedLine(l.text, null, start, end, l.caption)
        else KaraokeLine.MainKaraokeLine(syl, null, KaraokeAlignment.Unspecified, start, max(end, syl.last().end), l.caption)
    }

    /** The timed pieces of a line: its words, or its letters one by one where only the line is timed (a space goes with the letter before it). */
    fun syllables(l: Shown): List<KaraokeSyllable> {
        if (l.spans.isEmpty()) return emptyList()
        if (l.spans.size > 1) {
            val out = ArrayList<KaraokeSyllable>(l.spans.size)
            var from = 0
            for (s in l.spans) {
                val to = s.toChar.coerceIn(from, l.text.length)
                if (to > from) out += KaraokeSyllable(l.text.substring(from, to), s.startMs.toInt(), max(s.endMs, s.startMs).toInt())
                from = to
            }
            return out
        }
        val s = l.spans[0]
        val parts = ArrayList<String>()
        val lead = StringBuilder()
        var at = 0
        while (at < l.text.length) {
            val cp = l.text.codePointAt(at)
            val ch = String(Character.toChars(cp))
            at += ch.length
            if (Character.isWhitespace(cp)) { if (parts.isEmpty()) lead.append(ch) else parts[parts.size - 1] = parts[parts.size - 1] + ch }
            else parts.add(if (parts.isEmpty()) lead.toString() + ch else ch)
        }
        if (parts.isEmpty()) return emptyList()
        val each = (s.endMs - s.startMs).coerceAtLeast(1).toDouble() / parts.size
        return parts.mapIndexed { n, text ->
            val a = s.startMs + (each * n).roundToInt()
            val b = s.startMs + (each * (n + 1)).roundToInt()
            KaraokeSyllable(text, a.toInt(), max(a + 1, b).toInt())
        }
    }
}

/** The time as Compose state, set every frame: the library reads it through a snapshot flow (old 12-03 21:18, "추적가사 안되고"). */
@Composable
private fun clock(position: () -> Long): () -> Int {
    val pos by rememberUpdatedState(position)
    val now = remember { mutableIntStateOf(pos().toInt()) }
    LaunchedEffect(Unit) { while (true) withFrameMillis { now.intValue = pos().toInt() } }
    return remember { { now.intValue } }
}

private fun styles(s: LyricsStyle, shadow: Boolean): Pair<TextStyle, TextStyle> {
    val sh = if (shadow) LyricsStyle.SHADOW else null
    return TextStyle(fontSize = s.lineSp.sp, fontWeight = FontWeight.Bold, textMotion = TextMotion.Animated, shadow = sh) to
        TextStyle(fontSize = s.captionSp.sp, fontWeight = FontWeight.Bold, textMotion = TextMotion.Animated, shadow = sh)
}

/**
 * The lyrics page's lines. [anchor]: where the sung line sits from the top. A tap on a line seeks there; a drag scrolls
 * the lines and they come back to the sung one after a moment (the library's own). Lyrics without timing are a plain
 * list to scroll.
 */
@Composable
fun LyricsPage(
    lines: List<Shown>,
    position: () -> Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    anchor: Dp = 160.dp,
    style: LyricsStyle = LyricsStyle.DEFAULT,
) {
    val (main, sub) = remember(style) { styles(style, shadow = false) }
    if (lines.none { !it.credit && it.startMs >= 0 }) {
        Column(modifier.verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 48.dp)) {
            for (l in lines) {
                BasicText(l.text, Modifier.fillMaxWidth().padding(top = 14.dp), style = main.copy(color = Color.White.copy(alpha = if (l.credit) 0.45f else 1f)))
                l.caption?.let { BasicText(it, Modifier.fillMaxWidth().padding(top = 3.dp), style = sub.copy(color = Color.White.copy(alpha = 0.9f))) }
            }
        }
        return
    }
    val lyrics = remember(lines) { LyricsAcc.convert(lines) }
    val seek by rememberUpdatedState(onSeek)
    KaraokeLyricsView(
        rememberLyricsLazyListState(), lyrics, clock(position),
        { line -> seek(line.start.toLong()) }, {},
        modifier = modifier,
        normalLineTextStyle = main,
        translationTextStyle = sub,
        phoneticTextStyle = sub.copy(fontWeight = FontWeight.SemiBold, textMotion = TextMotion.Static),
        // (old 12-03 21:37, "가사 올라가는게 겁나 버벅댐": no blur by distance, the lines keep their dimming)
        useBlurEffect = false,
        // (old 12-03 21:48, "아래 가사 너무 안보인다": a short fade at the foot only)
        bottomFade = LyricsFade.Fixed(48.dp),
        showTranslation = false,
        showPhonetic = true,
        anchor = LyricsAnchor.Fixed(anchor.coerceAtLeast(0.dp)),
        scrollChain = LyricsStyle.CHAIN,
    )
}

/**
 * The preview over the plateau (old PlayerLineAcc): only the sung line (no next line), bottom-aligned, the library's
 * own line at the page's size, never the pronunciation (lines from [LyricsTimeline.shown] with preview = true). A line
 * too tall for the room is drawn smaller, down to 70 %, so it is never cut. A break shows the library's breathing dots.
 */
@Composable
fun LyricsPreview(lines: List<Shown>, position: () -> Long, modifier: Modifier = Modifier, style: LyricsStyle = LyricsStyle.DEFAULT) {
    val now = clock(position)
    val lyrics = remember(lines) { LyricsAcc.convert(lines) }
    val slot by remember(lines) { derivedStateOf { LyricsTimeline.slot(lines, now().toLong()) } }
    val (main, sub) = remember(style) { styles(style, shadow = true) }
    Crossfade(slot.key(), animationSpec = tween(320), label = "preview", modifier = modifier) { key ->
        // (old 12-03 22:24: the library keeps 16dp each side of a line; the line is laid out 32dp wider than the box and
        // 16dp to its left, so its text starts at the box's edge, under the plateau's title)
        Fitted(Modifier.fillMaxSize()) {
            if (key <= -2) {
                val b = slot as? Slot.Break
                if (b != null) KaraokeBreathingDots(
                    alignment = KaraokeAlignment.Start, startTimeMs = b.fromMs.toInt(), endTimeMs = b.toMs.toInt(), currentTimeProvider = now,
                    lineHeight = (style.lineSp * 1.3f).dp,
                )
            } else when (val line = lyrics.lines.getOrNull(key)) {
                is KaraokeLine -> KaraokeLineText(
                    line, now,
                    normalLineTextStyle = main, translationTextStyle = sub, accompanimentLineTextStyle = sub, phoneticTextStyle = sub,
                    blendMode = BlendMode.Plus, showTranslation = false, showPhonetic = true,
                )
                is SyncedLine -> Column(Modifier.padding(horizontal = 16.dp)) {
                    BasicText(line.content, Modifier.fillMaxWidth(), style = main.copy(color = Color.White))
                    line.phonetic?.let { BasicText(it, Modifier.fillMaxWidth().padding(top = 2.dp), style = sub.copy(color = Color.White)) }
                }
                else -> {}
            }
        }
    }
}

/** The library's inset on each side of a line. */
private const val LINE_INSET = 16f
private const val FIT_MIN = 0.7f

/** One line at the box's bottom, 16dp wider than the box on each side; smaller, about its text's bottom left, when it is too tall. */
@Composable
private fun Fitted(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { ms, c ->
        val inset = LINE_INSET.dp.roundToPx()
        val w = c.maxWidth + 2 * inset
        val p = ms.firstOrNull()?.measure(Constraints(minWidth = w, maxWidth = w))
        layout(c.maxWidth, c.maxHeight) {
            if (p == null) return@layout
            val k = if (p.height > c.maxHeight && p.height > 0) max(FIT_MIN, c.maxHeight.toFloat() / p.height) else 1f
            p.placeWithLayer(-inset, c.maxHeight - p.height) {
                scaleX = k; scaleY = k
                transformOrigin = TransformOrigin(if (p.width > 0) inset.toFloat() / p.width else 0f, 1f)
            }
        }
    }
}

/** The crossfade key of a slot: the line index, −2 − k for the break before line k, −1 quiet. */
private fun Slot.key(): Int = when (this) { is Slot.Sung -> index; is Slot.Break -> -2 - next; Slot.Quiet -> -1 }
