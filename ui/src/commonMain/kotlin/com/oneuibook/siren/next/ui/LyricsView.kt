package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.browse.DeskSide
import com.oneuibook.siren.next.browse.mark
import com.oneuibook.siren.next.layout.LyricsLook
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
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
import com.mocharealm.accompanist.lyrics.ui.internal.rendering.BackingAlpha
import com.mocharealm.accompanist.lyrics.ui.internal.text.RowEndSpaces
import com.mocharealm.accompanist.lyrics.ui.internal.text.wrapTextWithBalancedLineBreaks
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.settings.Fonts
import com.oneuibook.siren.next.settings.OwnSizes
import com.oneuibook.siren.next.lyrics.LyricsTimeline.Shown
import com.oneuibook.siren.next.lyrics.LyricsTimeline.Slot
import kotlinx.coroutines.flow.first
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The lyrics, drawn by Accompanist lyrics-ui (b32, user 12-06 "가사 애니메이션 직접 판거 너무 이상한데 걍 외부 라이브러리
 * 써"; replaces the renderer written here on 12-05): the page and the preview over the plateau are the library's own
 * lines, set up as the old app's PlayerLyricsAcc and PlayerLineAcc had them. What is ours is only what goes in
 * ([LyricsTimeline.shown]: which lines, their captions and timing) and where the views sit.
 */
data class LyricsStyle(val lineSp: Float = 26f, val captionSp: Float = 17f, val weight: Fonts.Weight = Fonts.Weight.BOLD,
                       /** Their own font; null: the app's. */
                       val font: FontFamily? = null) {
    /** The same look [k] times larger (Settings > Lyrics > size, Aa). */
    fun scaled(k: Float) = copy(lineSp = lineSp * k, captionSp = captionSp * k)
    /** The background vocals under a line. */
    val backSp get() = lineSp * BACK

    companion object {
        val DEFAULT = LyricsStyle()
        /** How large background vocals are to their line; how strong: BackingAlpha (the library). */
        const val BACK = 0.7f
        /** Lines [sp] large, their captions in the default proportion, or as much smaller or larger as is set; in the lyrics' font and weight. */
        fun ofSp(sp: Float) = LyricsStyle(sp, sp * DEFAULT.captionSp / DEFAULT.lineSp * Fonts.caption.k, Fonts.weight, Fonts.lyricsFont)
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
 * "phonetic" row; its "translation" row is drawn at 20 %). The other singer's lines of a duet stand on the right, their
 * captions too, and a line's background vocals go under it, smaller ([LyricsStyle.BACK]), with their own caption.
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
            listOf(KaraokeSyllable(l.text, NEVER, NEVER + 1)), null, side(l.right), start, start, null,
        )
        val end = max(l.endMs, l.startMs + 1).toInt()
        val syl = syllables(l)
        val caption = caption(l)
        return if (syl.isEmpty()) SyncedLine(l.text, null, start, end, caption)
        else KaraokeLine.MainKaraokeLine(syl, null, side(l.right), start, max(end, syl.last().end), caption, listOfNotNull(l.behind?.let { back(it, l.right) }))
    }

    /** Background vocals as the library's, on their line's side; null: nothing in them to draw. */
    fun back(b: LyricsTimeline.Behind, right: Boolean): KaraokeLine.AccompanimentKaraokeLine? {
        val syl = pieces(b.text, b.spans)
        if (syl.isEmpty()) return null
        val start = b.startMs.coerceAtLeast(0).toInt()
        return KaraokeLine.AccompanimentKaraokeLine(syl, null, side(right), start, maxOf(start + 1, b.endMs.toInt(), syl.last().end), caption(b.caption, b.pronFrom))
    }

    /** (Unspecified is the left as the text reads: what every line had before there were duets) */
    private fun side(right: Boolean) = if (right) KaraokeAlignment.End else KaraokeAlignment.Unspecified

    /**
     * [l]'s caption for the library: the pronunciation, where there is one after the translation, marked where it begins
     * (CAPTION_PART), so each fills on its own and a translation on two rows fills as one (2.11.3).
     */
    fun caption(l: Shown): String? = caption(l.caption, l.pronFrom)

    private fun caption(c: String?, pronFrom: Int): String? {
        if (c == null || pronFrom <= 0 || pronFrom >= c.length) return c
        return c.substring(0, pronFrom) + com.mocharealm.accompanist.lyrics.ui.internal.rendering.CAPTION_PART + c.substring(pronFrom)
    }

    /** The timed pieces of a line: its words as timed, or, where only the line is timed, its [units] sharing the line's span. */
    fun syllables(l: Shown): List<KaraokeSyllable> = pieces(l.text, l.spans)

    private fun pieces(text: String, spans: List<LyricsTimeline.Span>): List<KaraokeSyllable> {
        if (spans.isEmpty()) return emptyList()
        if (spans.size > 1) {
            val out = ArrayList<KaraokeSyllable>(spans.size)
            var from = 0
            for (s in spans) {
                val to = s.toChar.coerceIn(from, text.length)
                if (to > from) out += KaraokeSyllable(text.substring(from, to), s.startMs.toInt(), max(s.endMs, s.startMs).toInt())
                from = to
            }
            return out
        }
        val s = spans[0]
        val parts = units(text)
        if (parts.isEmpty()) return emptyList()
        // (each piece's share of the span is its letters' share, spaces not counted)
        val weights = parts.map { p -> p.count { !it.isWhitespace() }.coerceAtLeast(1) }
        val total = weights.sum().toDouble()
        val span = (s.endMs - s.startMs).coerceAtLeast(1).toDouble()
        var acc = 0
        return parts.mapIndexed { n, part ->
            val a = s.startMs + (span * acc / total).roundToInt()
            acc += weights[n]
            val b = s.startMs + (span * acc / total).roundToInt()
            KaraokeSyllable(part, a.toInt(), max(a + 1, b).toInt())
        }
    }

    /**
     * A line timed only as a whole in the pieces the library may break it at (0.0.7 feedback 2, "가사 세줄째 줄바꿈
     * 이상한"): its words, a space with the word before it; a Chinese character, kana or a fullwidth mark alone, as the
     * library breaks those anywhere. Until 0.0.7 every letter was a piece, and a long line broke inside a word.
     */
    fun units(text: String): List<String> {
        val parts = ArrayList<String>()
        val cur = StringBuilder()
        val lead = StringBuilder()
        fun flush() { if (cur.isNotEmpty()) { parts.add(lead.toString() + cur); lead.setLength(0); cur.setLength(0) } }
        var at = 0
        while (at < text.length) {
            val cp = text.codePointAt(at)
            val ch = String(Character.toChars(cp))
            at += ch.length
            when {
                Character.isWhitespace(cp) -> {
                    if (cur.isNotEmpty()) { cur.append(ch); flush() }
                    else if (parts.isEmpty()) lead.append(ch) else parts[parts.size - 1] = parts[parts.size - 1] + ch
                }
                breaksAnywhere(cp) -> { flush(); cur.append(ch); flush() }
                else -> cur.append(ch)
            }
        }
        flush()
        return parts
    }

    private fun breaksAnywhere(cp: Int): Boolean {
        val b = Character.UnicodeBlock.of(cp)
        return Character.isIdeographic(cp) || b == Character.UnicodeBlock.HIRAGANA || b == Character.UnicodeBlock.KATAKANA ||
            b == Character.UnicodeBlock.CJK_SYMBOLS_AND_PUNCTUATION || b == Character.UnicodeBlock.HALFWIDTH_AND_FULLWIDTH_FORMS ||
            b == Character.UnicodeBlock.KATAKANA_PHONETIC_EXTENSIONS
    }

    /** How much of [line] is lit at [t]: its letters' share, 0..1 (the caption follows it, 0.0.7 feedback 1). */
    fun progress(line: KaraokeLine, t: Int): Float {
        var lit = 0.0
        var all = 0
        for (y in line.syllables) {
            val n = y.content.count { !it.isWhitespace() }.coerceAtLeast(1)
            all += n
            lit += n * ((t - y.start).toDouble() / max(1, y.end - y.start)).coerceIn(0.0, 1.0)
        }
        return if (all == 0) 0f else (lit / all).toFloat()
    }
}

/**
 * The time as Compose state, set every frame: the library reads it through a snapshot flow (old 12-03 21:18, "추적가사
 * 안되고"). [marks]: the page is hidden, and only the moments its sung line changes matter ([LyricsRest]).
 */
@Composable
private fun clock(position: () -> Long, marks: IntArray? = null): () -> Int {
    val pos by rememberUpdatedState(position)
    val now = remember { mutableIntStateOf(pos().toInt()) }
    // (shown again: the song's time from the first frame on, not that of the clock's last look)
    remember(marks == null) { if (marks == null) now.intValue = pos().toInt() }
    // (0.0.15 frame report A: paused, the clock rests, never asking for a frame each vsync for a time that stands still)
    LaunchedEffect(marks) {
        while (marks != null) {
            withFrameMillis { now.intValue = pos().toInt() }
            kotlinx.coroutines.delay(LyricsRest.wait(marks, now.intValue))
        }
        var still = 0
        while (true) {
            withFrameMillis { val p = pos().toInt(); if (p == now.intValue) still++ else { still = 0; now.intValue = p } }
            if (still > 2) kotlinx.coroutines.delay(CLOCK_REST_MS)
        }
    }
    return remember { { now.intValue } }
}

private fun styles(s: LyricsStyle): Pair<TextStyle, TextStyle> {
    return TextStyle(fontSize = s.lineSp.sp, fontWeight = s.weight.line, fontFamily = s.font, textMotion = TextMotion.Animated) to
        TextStyle(fontSize = s.captionSp.sp, fontWeight = s.weight.line, fontFamily = s.font, textMotion = TextMotion.Animated)
}

/** Background vocals' letters; their caption is as much smaller than a line's (the library, LyricsPreparation.kt). */
private fun backStyle(s: LyricsStyle) = TextStyle(fontSize = s.backSp.sp, fontWeight = s.weight.line, fontFamily = s.font, textMotion = TextMotion.Animated)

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
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    /**
     * (2.0.0 b68 item 13 K3) Where the lines end, from the view's top, over the floating controls; they fade out over
     * [Layout.LYRICS_FOOT_FADE] above it inside the library's own layer (the page drew a second whole-view layer for it).
     */
    footEdge: (() -> Dp)? = null,
    /** Not on its way in and not shown ([LyricsKeep]): its clock only looks when the sung line changes. */
    resting: Boolean = false,
    /** Not seen yet: the lines stand at the sung one, moving with it at once. */
    unseen: Boolean = resting,
    /** A long press on line n of these, or the mouse's right button, a credit line but for (a picture of it to share, docs/LYRICS_SHARE_PLAN.md). */
    onShare: ((List<Shown>, Int) -> Unit)? = null,
    /** [anchor], dp, where it goes with the player: read as the lines are laid out, so nothing is composed for it. */
    anchorNow: (() -> Float)? = null,
    /**
     * The page's strength on its way in and out, given to the one layer its lines are in anyway ([LyricsKeep.Page.inOneLayer]); null:
     * the box round the page has it. Read as it is drawn.
     */
    strength: (() -> Float)? = null,
    /** What the lines that are not sung now have of their strength. */
    others: Float = 0.4f,
): Unit = OwnSizes {
    val (main, sub) = remember(style) { styles(style) }
    if (lines.none { !it.credit && it.startMs >= 0 }) {
        // (b68 item 15, user "가사 중침 조건: 싱크 없음": the library keeps LIB_INSET inside its view on either side for its
        // lines, header and footer; the plain list does the same, so its letters start where synced ones do)
        val scroll = rememberScrollState()
        // (the width before the lines: each is broken where it pauses, [LineWrap], as the library breaks synced ones)
        BoxWithConstraints(modifier, propagateMinConstraints = true) {
            Plain(scroll, lines, constraints.maxWidth, style, header, footer, onShare)
        }
        DeskSide(scroll, modifier)
        return@OwnSizes
    }
    val lyrics = remember(lines) { LyricsAcc.convert(lines) }
    val seek by rememberUpdatedState(onSeek)
    val share by rememberUpdatedState(onShare)
    val marks = remember(lyrics) { LyricsRest.marks(lyrics) }
    KaraokeLyricsView(
        rememberLyricsLazyListState(), lyrics, clock(position, marks.takeIf { resting }),
        { line -> com.oneuibook.siren.next.ci.FrameStats.seeked(); seek(line.start.toLong()) },
        { line -> val i = lyrics.lines.indexOfFirst { it === line }; if (i >= 0 && !lines[i].credit) share?.invoke(lines, i) },
        modifier = modifier.probeNote(),
        normalLineTextStyle = main,
        accompanimentLineTextStyle = remember(style) { backStyle(style) },
        translationTextStyle = sub,
        phoneticTextStyle = sub.copy(fontWeight = style.weight.under, textMotion = TextMotion.Static),
        textColor = LocalInk.current,
        // (old 12-03 21:37, "가사 올라가는게 겁나 버벅댐": no blur by distance, the lines keep their dimming)
        useBlurEffect = false,
        // (old 12-03 21:48, "아래 가사 너무 안보인다": a short fade at the foot only)
        bottomFade = LyricsFade.Fixed(48.dp),
        // (b67, user "가사 위쪽 블러 시작점 더 위로": the library's top fade ran from the page's top down to 16dp over
        // the sung line, so the lines just over it were already faint; now only a band under the header fades)
        topFade = LyricsFade.Fixed(TOP_FADE.dp),
        showTranslation = false,
        showPhonetic = true,
        anchor = if (anchorNow != null) remember(anchorNow) { LyricsAnchor.Moving { anchorNow().coerceAtLeast(0f).dp } } else LyricsAnchor.Fixed(anchor.coerceAtLeast(0.dp)),
        scrollChain = LyricsStyle.CHAIN,
        header = header,
        footer = footer,
        // (with a foot the lines were drawn into the app's own layer first, so the library's Plus fell on nothing and
        // they showed as SrcOver; the same look in the one layer)
        blendMode = if (footEdge != null || LocalInk.current != Color.White) androidx.compose.ui.graphics.BlendMode.SrcOver else androidx.compose.ui.graphics.BlendMode.Plus,
        footEdge = footEdge,
        footFade = com.oneuibook.siren.next.layout.Layout.LYRICS_FOOT_FADE.dp,
        standing = unseen,
        strength = strength,
        inactiveAlpha = others,
    )
}

/** Lyrics without timing: a plain list to scroll, in a view [width] px wide. */
@Composable
private fun Plain(scroll: androidx.compose.foundation.ScrollState, lines: List<Shown>, width: Int, style: LyricsStyle, header: (@Composable () -> Unit)?, footer: (@Composable () -> Unit)?,
                  onShare: ((List<Shown>, Int) -> Unit)?) {
    val (main, sub) = remember(style) { styles(style) }
    Column(Modifier.verticalScroll(scroll)
        .padding(start = LyricsLook.LIB_INSET.dp, end = LyricsLook.LIB_INSET.dp, top = 8.dp, bottom = 48.dp)) {
        header?.let { Box(Modifier.padding(top = 14.dp)) { it() } }
        val back = backStyle(style)
        // (a duet's lines leave a fifth of the width free on the other side, as the library's do)
        val wide = if (lines.any { it.right } && lines.any { !it.right }) 0.8f else 1f
        val inset = with(LocalDensity.current) { LyricsLook.LIB_INSET.dp.roundToPx() }
        val room = ((width - 2 * inset) * wide).roundToInt()
        val share by rememberUpdatedState(onShare)
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        for ((i, l) in lines.withIndex()) {
            val side = if (l.right) TextAlign.Right else TextAlign.Unspecified
            // (a line without a time has nothing to tap for: only the long press)
            val at = Modifier.align(if (l.right) androidx.compose.ui.AbsoluteAlignment.Right else androidx.compose.ui.AbsoluteAlignment.Left).fillMaxWidth(wide)
                .then(if (onShare == null || l.credit) Modifier else Modifier.mark(null, menu = { share?.invoke(lines, i) }).pointerInput(lines) {
                    detectTapGestures(onLongPress = { if (com.oneuibook.siren.next.settings.Looks.haptics) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); share?.invoke(lines, i) })
                })
            BasicText(wrapped(l.text, main, room), at.padding(top = 14.dp), style = main.copy(color = LocalInk.current.copy(alpha = if (l.credit) 0.45f else 1f), textAlign = side))
            l.caption?.let { BasicText(wrapped(it, sub, room), at.padding(top = 3.dp), style = sub.copy(color = LocalInk.current.copy(alpha = 0.9f), textAlign = side)) }
            l.behind?.let { b ->
                BasicText(wrapped(b.text, back, room), at.padding(top = 6.dp), style = back.copy(color = LocalInk.current.copy(alpha = BackingAlpha), textAlign = side))
                b.caption?.let {
                    val small = sub.copy(fontSize = sub.fontSize * LyricsStyle.BACK)
                    BasicText(wrapped(it, small, room), at.padding(top = 2.dp), style = small.copy(color = LocalInk.current.copy(alpha = BackingAlpha), textAlign = side))
                }
            }
        }
        footer?.let { Box(Modifier.padding(top = 14.dp)) { it() } }
    }
}

/** [text] in rows no wider than [room] px, broken where the lyrics library breaks its own lines and captions ([LineWrap]). */
@Composable
internal fun wrapped(text: String, style: TextStyle, room: Int): String {
    val measurer = rememberTextMeasurer(0)
    return remember(text, style, room, measurer) { wrapTextWithBalancedLineBreaks(text, style, room.toFloat(), measurer).replace(RowEndSpaces, "") }
}

/** A text of the preview's, in the width it is given: [content] draws it as [wrapped]. */
@Composable
private fun Wrapped(text: String, style: TextStyle, modifier: Modifier = Modifier, content: @Composable (String) -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) { content(wrapped(text, style, constraints.maxWidth)) }
}

/**
 * 2.0.1 b69 item 8 T1: while a lyrics measurement switch is on (Settings > Debug, or the automatic measurement), the
 * page says so in its top-right corner, small, over the lines ("측정 중: 번역 채움 끔"); nothing when it is off.
 */
@Composable
private fun Modifier.probeNote(): Modifier {
    val p = com.oneuibook.siren.next.ci.LyricsProbe.state.intValue
    // (3.15.0: and what a frame record is taken without, look/Without)
    val out = com.oneuibook.siren.next.look.Without.entries.filter { it.now }.map { com.oneuibook.siren.next.settings.withoutLabel(it) }
    if (p == com.mocharealm.accompanist.lyrics.ui.LyricsHooks.PROBE_NONE && out.isEmpty()) return this
    val text = androidx.compose.ui.res.stringResource(com.oneuibook.siren.next.R.string.lyrics_probe_on,
        ((if (p == com.mocharealm.accompanist.lyrics.ui.LyricsHooks.PROBE_NONE) emptyList() else listOf(com.oneuibook.siren.next.settings.probeLabel(p))) + out).joinToString(", "))
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = LocalInk.current.copy(alpha = 0.7f))
    return this.drawWithContent {
        drawContent()
        val t = measurer.measure(text, style)
        drawText(t, topLeft = Offset(size.width - t.size.width - 8.dp.toPx(), 4.dp.toPx()))
    }
}

/**
 * The lyrics' source over the first line and under the last (old drawSourceLine / drawEndSource: 13sp, white at half
 * strength; the top one on one line, the bottom one wraps to two). A tap opens the lyrics' source sheet.
 */
@Composable
fun LyricsSourceLine(text: String, top: Boolean, onTap: () -> Unit) {
    BasicText(text, Modifier.fillMaxWidth().tap(onTap),
        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = LocalInk.current.copy(alpha = 0.5f)),
        maxLines = if (top) 1 else 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}

/**
 * The preview over the plateau (old PlayerLineAcc): only the sung line (no next line), bottom-aligned, the library's
 * own line, never the pronunciation (lines from [LyricsTimeline.shown] with preview = true). Its caption (the
 * translation) is ours, under it, lit from the left as the line is (0.0.7 feedback 1, "번역 가사는 추종 안되는"): the
 * library draws a caption at full strength from the line's first moment. A line taller than the room grows upward,
 * never smaller (0.0.7 feedback 2, "작아지는 문제"); with [fit] (the raised block's line, at the window's top) it is
 * drawn smaller instead, all of it. [captions] false: the original line only (0.0.7 feedback 4). A break shows the
 * library's breathing dots. [onTop] hears where the drawn line starts, px from the box's top (b83 item 6). [rise]: the
 * queue / info sheet coming up under it ([LineRise]).
 * [ends]: the player goes between its pane and the full window here, and the line with it, each end's own line made once
 * and drawn at the size of the moment ([PreviewEnds]); [style] and [rise] are the ends' then. Null: one line, in [style].
 */
@Composable
fun LyricsPreview(
    lines: List<Shown>, position: () -> Long, modifier: Modifier = Modifier, style: LyricsStyle = LyricsStyle.DEFAULT,
    fit: Boolean = false, captions: Boolean = true, onTop: ((Float) -> Unit)? = null,
    rise: LineRise? = null,
    /** Kept ready under the open lyrics page, not shown: its clock only looks when the sung line changes. */
    resting: Boolean = false,
    ends: PreviewEnds? = null,
): Unit = OwnSizes {
    val lyrics = remember(lines) { LyricsAcc.convert(lines.map { it.copy(caption = null) }) }
    val marks = remember(lyrics) { LyricsRest.marks(lyrics) }
    val now = clock(position, marks.takeIf { resting })
    val slotNow = remember(lines) { computedStateOf { LyricsTimeline.slot(lines, now().toLong()) } }
    val slot by slotNow
    SlotFade(slot.key(), modifier, still = resting) { key, fade ->
        // (old 12-03 22:24: the library keeps 16dp each side of a line; the line is laid out 32dp wider than the box and
        // 16dp to its left, so its text starts at the box's edge, under the plateau's title)
        val sides = rememberSides(ends, fade, resting)
        Fitted(Modifier.fillMaxSize(), fit, sides, ends, alpha = fade, onTop = onTop, rise = rise) { side ->
            // (with [ends] the line does not look at [style] and [rise]: the player's opening changes them)
            PreviewLine(side, ends, key, lines, lyrics, slotNow, now, captions, if (ends == null) style else LyricsStyle.DEFAULT, if (ends == null) rise else null)
        }
    }
}

/**
 * One line of the preview as laid out at [side]: slot [key]'s of [lyrics], or a break's dots. Composed again only as one of
 * these changes, not whenever the preview is (as the player starts to open: both ends' lines are there then).
 */
@Composable
private fun PreviewLine(side: EndLine, ends: PreviewEnds?, key: Int, lines: List<Shown>, lyrics: SyncedLyrics, slot: androidx.compose.runtime.State<Slot>,
                        now: () -> Int, captions: Boolean, style: LyricsStyle, rise: LineRise?) {
    // (user 12-07 "그럼 가사 색변경 대신 그걸로": one look everywhere — white lines, drawn as they are (SrcOver), with a
    // strong soft shadow, over a light cover and over a Canvas clip alike. The dark-ink rule on light covers and the
    // per-clip ink reading are gone; no dark band under the lines. 0.0.9 feedback 1 and 0.0.15 b65 G3.)
    // (the shadow is the line layer's own drop shadow, [previewShadow]: the lyrics library draws its lines without the
    // text style's shadow, so on a white cover the sung line had none and was lost)
    val ink = LocalInk.current
    val look = side.of(ends)?.style ?: style
    val (main, sub) = remember(look) { styles(look) }
    val under = side.under
    val up = side.rise(ends, rise)
    if (key <= -2) {
        val b = slot.value as? Slot.Break
        if (b != null) KaraokeBreathingDots(
            alignment = KaraokeAlignment.Start, startTimeMs = b.fromMs.toInt(), endTimeMs = b.toMs.toInt(), currentTimeProvider = now,
            lineHeight = (look.lineSp * 1.3f).dp,
            defaults = com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeBreathingDotsDefaults(breathingDotsColor = ink),
        )
        side.There()
    } else {
        val caption = if (captions) lines.getOrNull(key)?.caption else null
        when (val line = lyrics.lines.getOrNull(key)) {
            is KaraokeLine -> LineAndCaption(Modifier, up, under, KARAOKE_FOOT.dp, side.size(ends)) {
                KaraokeLineText(
                    line, now,
                    normalLineTextStyle = main, translationTextStyle = sub, accompanimentLineTextStyle = sub, phoneticTextStyle = sub,
                    activeColor = ink, blendMode = BlendMode.SrcOver,
                    showTranslation = false, showPhonetic = false, onPictured = side.pictured,
                )
                if (caption != null) Wrapped(caption, sub, Modifier.padding(horizontal = LINE_INSET.dp)) {
                    FollowingCaption(it, { LyricsAcc.progress(line, now()) }, sub.copy(color = ink), Modifier.fillMaxWidth())
                }
            }
            is SyncedLine -> LineAndCaption(Modifier.padding(horizontal = LINE_INSET.dp), up, under, if (caption != null) CAPTION_GAP.dp else 0.dp, side.size(ends)) {
                Wrapped(line.content, main) { BasicText(it, Modifier.fillMaxWidth(), style = main.copy(color = ink)) }
                if (caption != null) Wrapped(caption, sub, Modifier.padding(top = CAPTION_GAP.dp)) { BasicText(it, Modifier.fillMaxWidth(), style = sub.copy(color = ink)) }
                side.There()
            }
            else -> {}
        }
    }
}

/**
 * The one-line lyric pill on a phone on its side (b83 item 1, user 12-12 "그건 괜찮고"): the raised block's line (the
 * sung line only, drawn smaller to stay in its box), "♪" before the first line and after a line ends, [note] ("가사
 * 보기") for lyrics without times.
 */
@Composable
fun LyricPill(lines: List<Shown>, position: () -> Long, modifier: Modifier, style: LyricsStyle, note: String, resting: Boolean = false) {
    val timed = remember(lines) { lines.any { !it.credit && it.startMs >= 0 } }
    if (!timed) { LyricsWord(note, modifier, style); return }
    val marks = remember(lines) { LyricsRest.marks(LyricsAcc.convert(lines)) }
    val now = clock(position, marks.takeIf { resting })
    val quiet by remember(lines) { computedStateOf { LyricsTimeline.slot(lines, now().toLong()) == Slot.Quiet } }
    Box(modifier) {
        LyricsPreview(lines, position, Modifier.fillMaxSize(), style, fit = true, captions = false, resting = resting)
        if (quiet) LyricsWord(PILL_NOTE, Modifier.fillMaxSize(), style)
    }
}

/**
 * A word in the lyrics' place, dim, on one line (b83 items 1 and 13: "♪", "가사 보기", "가사 찾는 중"): at the box's
 * foot and its text edge as a preview line, or in its middle with [center].
 */
@Composable
fun LyricsWord(text: String, modifier: Modifier, style: LyricsStyle, center: Boolean = false, ends: PreviewEnds? = null): Unit = OwnSizes {
    if (ends != null) {
        // (12-25: one text on the way between the pane and the full window, that of the end it last stood at, as large as a
        // line of the preview would be)
        val end = ends.stood()
        Box(modifier, contentAlignment = androidx.compose.ui.Alignment.BottomStart) {
            LyricsWord(text, Modifier.wrapContentWidth(androidx.compose.ui.Alignment.Start, unbounded = true).width(end.w.dp).graphicsLayer {
                val k = ends.scale(end); scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 1f)
            }, end.style)
        }
        return@OwnSizes
    }
    Box(modifier, contentAlignment = if (center) androidx.compose.ui.Alignment.Center else androidx.compose.ui.Alignment.BottomStart) {
        BasicText(text, style = styles(style).first.copy(color = LocalInk.current.copy(alpha = WORD_DIM),
            shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.35f), blurRadius = 12f)),
            maxLines = if (center) 3 else 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

internal const val PILL_NOTE = "♪"
/** The words in the lyrics' place are at this strength. */
private const val WORD_DIM = 0.55f

/** A caption not yet reached by the line's fill (old PlayerLineAcc's unsung look). */
private const val CAPTION_DIM = 0.4f
private const val CAPTION_EDGE = 14f

/**
 * [text] lit from its first letter to the share [progress] of its letters, in reading order across its rows, the rest
 * at [CAPTION_DIM], a soft edge between (0.0.7 feedback 1).
 */
@Composable
private fun FollowingCaption(text: String, progress: () -> Float, style: TextStyle, modifier: Modifier) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    BasicText(text, modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val l = layout ?: return@drawWithContent
        val lit = progress().coerceIn(0f, 1f) * text.length
        val edge = CAPTION_EDGE.dp.toPx()
        for (i in 0 until l.lineCount) {
            val from = l.getLineStart(i)
            val to = l.getLineEnd(i, visibleEnd = true)
            if (lit >= to) continue
            val x = if (lit <= from) l.getLineLeft(i) - edge else {
                val c = lit.toInt().coerceIn(from, to - 1)
                val a = l.getHorizontalPosition(c, true)
                val b = if (c + 1 < to) l.getHorizontalPosition(c + 1, true) else l.getLineRight(i)
                a + (b - a) * (lit - c)
            }
            drawRect(
                Brush.horizontalGradient(0f to Color.Black, 1f to Color.Black.copy(alpha = CAPTION_DIM), startX = x - edge / 2f, endX = x + edge / 2f),
                topLeft = Offset(0f, l.getLineTop(i)), size = Size(size.width, l.getLineBottom(i) - l.getLineTop(i)), blendMode = BlendMode.DstIn,
            )
        }
    }, style = style, onTextLayout = { layout = it })
}

/** The library's inset on each side of a line. */
private const val LINE_INSET = com.oneuibook.siren.next.layout.LyricsLook.LINE_IN
/** The room the library leaves under a sung row (PreparedLineText), and ours over a plain line's caption, dp: the same at every size of letters. */
private const val KARAOKE_FOOT = 8f
private const val CAPTION_GAP = 2f
/** The raised block's line is drawn at least this large (its whole text stays in its box). */
private const val FIT_MIN = 0.5f

/**
 * The queue / song info sheet coming up under the preview (user 12-23 "이라믄 가사 작아질필요 없지 않나"): the line goes up
 * with the player's block as large as it is, its translation with it. [k]: how far (0..1); [room]: from the box's foot up
 * to the status bar there (dp). A translation with no room leaves on the way, the line coming down onto its place; only a
 * line that is taller than the room by itself is drawn smaller.
 */
class LineRise(val room: () -> Float, val k: () -> Float) {
    constructor(room: Float, k: () -> Float) : this({ room }, k)
}

/** The height of the caption under a line, as last measured (px): what the line comes down by when the caption leaves. */
private class CaptionRoom { var h = 0 }

/**
 * A line with its caption under it, a plain column until [rise] has no room for both ([LineRise]). [size]: how much larger
 * than laid out it is drawn now ([PreviewEnds.scale]); the room under the line ([foot]) does not grow with its letters, so
 * the line stands where one laid out at that size would, and the two ends' lines are one picture where one takes over.
 */
@Composable
private fun LineAndCaption(modifier: Modifier, rise: LineRise?, under: CaptionRoom, foot: Dp, size: (() -> Float)?, content: @Composable () -> Unit) {
    Layout(content, modifier) { ms, c ->
        val ps = ms.map { it.measure(c.copy(minWidth = 0, minHeight = 0)) }
        val h = ps.sumOf { it.height }
        under.h = if (ps.size > 1) ps.last().height else 0
        layout(ps.maxOfOrNull { it.width } ?: 0, h) {
            val gone = rise.gone(h, under.h, density)
            var y = (under.h * gone).roundToInt()
            ps.forEachIndexed { i, p ->
                if (i == 0 && size != null) p.placeWithLayer(0, y) { translationY = foot.toPx() * (1f - 1f / size()) }
                else if (i == 0 || gone <= 0f) p.place(0, y) else p.placeWithLayer(0, h - p.height) { alpha = (1f - 2f * gone).coerceAtLeast(0f) }
                y += p.height
            }
        }
    }
}

/** How far a caption [caption] px tall has left a line of [h] px in all: with the rise where the two have no room, else not. */
private fun LineRise?.gone(h: Int, caption: Int, density: Float): Float =
    if (this == null || caption == 0) 0f else k().coerceIn(0f, 1f).let { if (it <= 0f || h <= room() * density) 0f else it }

/** One laid out line of the preview's: the pane's end's or ([full]) the full window's of [PreviewEnds], or the only one there is. */
private class EndLine(val full: Boolean) {
    val under = CaptionRoom()
    /** There is something of it to draw: the lyrics library makes a line's picture off the main thread. */
    var there by mutableStateOf(false)
    val pictured = { there = true }

    fun of(ends: PreviewEnds?): PreviewEnds.End? = if (ends == null) null else if (full) ends.full else ends.pane
    fun rise(ends: PreviewEnds?, alone: LineRise?): LineRise? = of(ends)?.let { ends!!.rise(it) } ?: alone

    /** How much larger than laid out it is drawn now; null: always as laid out. */
    fun size(ends: PreviewEnds?): (() -> Float)? = of(ends)?.let { ends!!.size(it) }

    /** What is drawn as it is composed. */
    @Composable fun There() = androidx.compose.runtime.SideEffect(pictured)
}

/**
 * The lines a slot has: one, or with [ends] each end's. The one of the end the player stands at is there first, the other
 * is made ahead once the slot has faded in ([fade]) and nothing moves, or at once where a way begins before that.
 */
@Composable
private fun rememberSides(ends: PreviewEnds?, fade: () -> Float, resting: Boolean): List<EndLine> {
    // (the lists are kept: a new one would have the lines composed again whenever the preview is, as at the first frame of the
    // player's opening)
    val two = remember { listOf(EndLine(full = false), EndLine(full = true)) }
    val pane = remember { listOf(two[0]) }
    val full = remember { listOf(two[1]) }
    var both by remember { mutableStateOf(false) }
    if (ends == null) return pane
    if (both) return two
    val stood = ends.stood()
    val moves = ends.moves && !resting
    val shown by rememberUpdatedState(fade)
    LaunchedEffect(moves, resting) {
        if (resting) return@LaunchedEffect
        if (!moves) {
            androidx.compose.runtime.snapshotFlow { shown() }.first { it >= 1f }
            // (nobody waits for it: no way is so long that it is made on it)
            do com.oneuibook.siren.next.look.Moving.rest() while (!com.oneuibook.siren.next.look.Moving.resting)
        }
        both = true
    }
    return if (moves) two else if (stood === ends.full) full else pane
}

/** The end the player last stood at: on the way, the one it has come from. */
@Composable
private fun PreviewEnds.stood(): PreviewEnds.End {
    val atFull = remember { booleanArrayOf(near === full) }
    if (!moves) atFull[0] = near === full
    return if (atFull[0]) full else pane
}

/**
 * The slot's line at the box's bottom, 16dp wider than the box on each side. Taller than the box, it reaches over the box's
 * top; with [fit], it is drawn smaller about its text's bottom left instead. With [ends] each of [sides] is as wide as its
 * end's box and drawn at the size of the moment about the same corner, as strong as the way has it ([PreviewEnds.strength]).
 */
@Composable
private fun Fitted(modifier: Modifier, fit: Boolean, sides: List<EndLine>, ends: PreviewEnds?, alpha: () -> Float, onTop: ((Float) -> Unit)?,
                   rise: LineRise?, content: @Composable (EndLine) -> Unit) {
    val at = remember { Drawn() }
    // (the lines in a layer of their own, as large as they get on the way: it has their one shadow, the same at every size)
    Layout({
        Layout({ for (side in sides) key(side.full) { Box(Modifier.layoutId(side), propagateMinConstraints = true) { content(side) } } }) { ms, c ->
            val inset = LINE_INSET.dp.roundToPx()
            val which = ms.map { it.layoutId as EndLine }
            val ps = ms.mapIndexed { i, m ->
                val w = which[i].of(ends)?.let { it.w.dp.roundToPx() + 2 * inset } ?: c.maxWidth
                m.measure(Constraints(minWidth = w, maxWidth = w))
            }
            val tall = ps.indices.maxOfOrNull { i -> ceil(ps[i].height * (which[i].of(ends)?.let { ends!!.most(it) } ?: 1f)).toInt() } ?: 0
            val wide = ps.indices.maxOfOrNull { i -> ceil(ps[i].width * (which[i].of(ends)?.let { ends!!.most(it) } ?: 1f)).toInt() } ?: 0
            layout(wide, max(tall, c.minHeight)) {
                val foot = max(tall, c.minHeight)
                var high = 0f; var shown = 0f
                ps.forEachIndexed { i, p ->
                    if (p.height == 0) return@forEachIndexed
                    val end = which[i].of(ends)
                    val up = which[i].rise(ends, rise)
                    val upK = up?.k()?.coerceIn(0f, 1f) ?: 0f
                    val caption = which[i].under.h
                    val gone = up.gone(p.height, caption, density)
                    val line = p.height - if (gone > 0f) caption else 0
                    val room = if (fit && p.height > c.minHeight) max(FIT_MIN, c.minHeight.toFloat() / p.height)
                        else if (upK > 0f && line > up!!.room() * density) 1f - (1f - max(FIT_MIN, up.room() * density / line)) * upK
                        else 1f
                    val k = if (end != null) room * ends!!.scale(end) else room
                    val strong = if (end == null) 1f
                        else ends!!.strength(end, which.any { it.there && it.of(ends) === ends.carrier }, which.any { it.there && it.of(ends) === ends.other })
                    high += (p.height - caption * gone) * k * strong; shown += strong
                    if (strong > 0f) p.placeWithLayer(0, foot - p.height) {
                        scaleX = k; scaleY = k
                        this.alpha = strong
                        transformOrigin = TransformOrigin(if (p.width > 0) inset.toFloat() / p.width else 0f, 1f)
                    }
                }
                // (b83 item 6: where the line's drawing starts, px from the box's top, over it when negative; of two lines, by
                // how much of each shows)
                if (shown > 0f) { at.high = high / shown; onTop?.invoke(at.room - at.high) }
            }
        }
    }, modifier) { ms, c ->
        val inset = LINE_INSET.dp.roundToPx()
        at.room = c.maxHeight
        // (with [ends] the box as it is on the way is no business of the lines': they are not measured again for it)
        val p = ms.single().measure(if (ends != null) Constraints()
            else Constraints(minWidth = c.maxWidth + 2 * inset, maxWidth = c.maxWidth + 2 * inset, minHeight = if (fit) c.maxHeight else 0))
        layout(c.maxWidth, c.maxHeight) {
            p.placeWithLayer(-inset, c.maxHeight - p.height) {
                // (the lines' own layer, overflow above the box included: the shadow never cuts the line, b65 G9)
                renderEffect = if (com.oneuibook.siren.next.look.Without.LYRIC_BLUR.now) null else previewShadow(density)
                // (the slot's fade, on this layer: it holds the whole line, so fading it never cuts what is over the top)
                this.alpha = alpha()
            }
            if (!at.high.isNaN()) onTop?.invoke(c.maxHeight - at.high)
        }
    }
}

/** What [Fitted]'s two layouts tell each other, px: the box's height, and how far over its foot the line is drawn. */
private class Drawn { var room = 0; var high = Float.NaN }

/**
 * One slot fading into the next over [FADE_MS] (0.0.15 b65 item G9, recording `e3a2dd54`, "가사 줄 바뀔 때 반 줄만 보임"):
 * both are drawn where they are, and each one's opacity is handed to its content ([Fitted] sets it on the line's own
 * layer, which holds the whole line). Compose's own Crossfade puts each slot in a layer the size of the box, which cut
 * off the part of a line that reaches over the box's top for the length of the change; a box-sized layer here, even
 * one that only modulates alpha, did the same in a software drawing. [still]: nobody sees it, and the next slot is simply there.
 */
@Composable
private fun SlotFade(key: Int, modifier: Modifier, still: Boolean, content: @Composable (Int, () -> Float) -> Unit) {
    var cur by remember { mutableIntStateOf(key) }
    var prev by remember { mutableStateOf<Int?>(null) }
    val k = remember { androidx.compose.animation.core.Animatable(1f) }
    val unseen by rememberUpdatedState(still)
    LaunchedEffect(key) {
        if (key == cur) return@LaunchedEffect
        if (unseen) { cur = key; k.snapTo(1f); prev = null; return@LaunchedEffect }
        prev = cur
        cur = key
        k.snapTo(0f)
        k.animateTo(1f, tween(FADE_MS))
        prev = null
    }
    Box(modifier) {
        val leaving = prev
        // each slot keyed by its own index: the leaving line keeps its composition, and with it the lyrics library's
        // finished layout (laid out off the main thread), so it does not go blank for the frames a new one would take
        for (s in if (leaving != null) listOf(leaving, cur) else listOf(cur)) key(s) {
            // (which way a slot goes is what this composition drew, not [prev] read while drawing: that changes a frame
            // before the slots do, and the line blinked out as the fade began and the last one flashed back at its end)
            val out = s == leaving
            content(s, if (leaving == null) { { 1f } } else if (out) { { 1f - k.value } } else { { k.value } })
        }
    }
}

/**
 * The preview's drop shadow (b65 G3, user "가사 색변경 대신 그걸로", example g3-shadow-example.png): the lines' own shapes
 * in near black, blurred [SHADOW_BLUR] dp and [SHADOW_DROP] dp down, under the white lines. One effect on the line's layer,
 * so the library's karaoke line, its caption and a plain line all get it alike.
 */
internal fun previewShadow(density: Float): androidx.compose.ui.graphics.RenderEffect {
    val r = SHADOW_BLUR * density
    val black = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(floatArrayOf(
        0f, 0f, 0f, 0f, 0f,
        0f, 0f, 0f, 0f, 0f,
        0f, 0f, 0f, 0f, 0f,
        0f, 0f, 0f, SHADOW_ALPHA, 0f,
    )))
    val dark = android.graphics.RenderEffect.createColorFilterEffect(black, android.graphics.RenderEffect.createOffsetEffect(0f, SHADOW_DROP * density))
    val soft = android.graphics.RenderEffect.createBlurEffect(r, r, dark, android.graphics.Shader.TileMode.DECAL)
    return android.graphics.RenderEffect.createBlendModeEffect(soft, android.graphics.RenderEffect.createOffsetEffect(0f, 0f),
        android.graphics.BlendMode.SRC_OVER).asComposeRenderEffect()
}

internal const val SHADOW_BLUR = 4f
internal const val SHADOW_DROP = 1.5f
internal const val SHADOW_ALPHA = 0.85f

/** The lyrics page's fade under the header, dp (b67). */
internal const val TOP_FADE = 56f

/** How often a standing lyrics clock looks again (paused). */
private const val CLOCK_REST_MS = 100L

/** The old Crossfade's length. */
private const val FADE_MS = 320

/** The fade's key of a slot: the line index, −2 − k for the break before line k, −1 quiet. */
private fun Slot.key(): Int = when (this) { is Slot.Sung -> index; is Slot.Break -> -2 - next; Slot.Quiet -> -1 }

/** What the player's parts are written in: white on its own ground, the theme's where they stand on the pages' ([SidePane]). */
internal val LocalInk = androidx.compose.runtime.staticCompositionLocalOf { Color.White }
/** This ink is for a light ground. */
internal val Color.dark: Boolean get() = red + green + blue < 1.5f
/** What is written on a face of it. */
internal val Color.on: Color get() = if (dark) Color.White else Color(0xFF1C1C1E)
