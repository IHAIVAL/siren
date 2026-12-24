package com.oneuibook.siren.next.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.Type

/**
 * A release's notes drawn ([ReleaseNotes]) in the app's own text styles, all of them one under the other: the caller
 * scrolls. [sizes]: the pictures' own ([ReleaseNotes.sizes]); one that is not in it is not shown. [tallest]: no picture is
 * higher (a phone's screen alone in its row, as wide as the text, would be more than the window). [breaks]: how its
 * paragraphs' lines are broken (which ways there are, the phone and the PC each say for themselves).
 */
@Composable
fun ReleaseNotesView(blocks: List<ReleaseNotes.Block>, sizes: Map<String, IntSize>, modifier: Modifier = Modifier, tallest: Dp = 340.dp,
                     breaks: LineBreak = LineBreak.Simple) {
    val look = LocalLook.current
    val body = TextStyle(fontSize = 15.sp, lineHeight = 15.sp * 1.45f, lineBreak = breaks)
    Column(modifier) {
        blocks.forEachIndexed { i, b ->
            when (b) {
                is ReleaseNotes.Block.Heading -> BasicText(styled(b.text, look),
                    Modifier.padding(top = if (i == 0) 0.dp else if (b.level <= 3) 24.dp else 18.dp).semantics { heading() }, style = when {
                        b.level <= 2 -> Type.section
                        b.level == 3 -> Type.section.copy(fontSize = 18.sp)
                        else -> Type.rowTitle.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }.copy(color = look.text))
                is ReleaseNotes.Block.Words -> Row(Modifier.fillMaxWidth().padding(start = (b.depth * 18).dp, top = if (i == 0) 0.dp else 8.dp)) {
                    if (b.mark != null) BasicText(b.mark, Modifier.width(if (b.mark == "•") 14.dp else 24.dp).alignByBaseline(), style = body.copy(color = look.text2), maxLines = 1)
                    BasicText(styled(b.text, look), Modifier.weight(1f).alignByBaseline(), style = body.copy(color = look.text))
                }
                is ReleaseNotes.Block.Pictures -> Pictures(b.row.filter { it.url in sizes }, sizes, tallest, first = i == 0)
                ReleaseNotes.Block.Rule -> Box(Modifier.padding(vertical = 14.dp).fillMaxWidth().height(1.dp).background(look.separator))
            }
        }
    }
}


/** A row of pictures: as wide as the text, shared out as their tags ask for, each in its own shape from the start. */
@Composable
private fun Pictures(row: List<ReleaseNotes.Picture>, sizes: Map<String, IntSize>, tallest: Dp, first: Boolean) {
    if (row.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = if (first) 0.dp else 14.dp, bottom = 2.dp)) {
        val gap = 8.dp
        val shares = if (row.all { it.share != null }) row.map { it.share!! } else row.map { 1f }
        val room = maxWidth - gap * (row.size - 1)
        val wide = shares.map { room * (it / shares.sum()) }
        val high = row.mapIndexed { i, p -> sizes.getValue(p.url).let { wide[i] * (it.height.toFloat() / it.width) } }
        val fit = (tallest / high.max()).coerceAtMost(1f)
        val d = LocalDensity.current
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            row.forEachIndexed { i, p ->
                val w = wide[i] * fit; val h = high[i] * fit
                Art(p.url, Modifier.size(w, h).semantics { contentDescription = p.alt }, RoundedCornerShape(14.dp), px = with(d) { maxOf(w, h).roundToPx() }, glyph = null, rim = true)
            }
        }
    }
}

@Composable
private fun styled(spans: List<ReleaseNotes.Span>, look: Look): AnnotatedString = remember(spans, look) {
    buildAnnotatedString {
        for (s in spans) withStyle(SpanStyle(fontWeight = if (s.bold) FontWeight.Bold else null, fontStyle = if (s.italic) FontStyle.Italic else null,
            fontFamily = if (s.code) FontFamily.Monospace else null)) {
            // (a page no app opens is no fault: Compose lets the tap go)
            if (s.link != null) withLink(LinkAnnotation.Url(s.link, TextLinkStyles(SpanStyle(color = look.accent)))) { append(s.text) } else append(s.text)
        }
    }
}
