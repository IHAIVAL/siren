package com.oneuibook.siren.next.browse

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.ui.Dock

/**
 * The search page's source picker as one segmented control (b105 item 9, user "검색 상단 필터 UI 고도화", card 12-13
 * option A "한 줄 세그먼트 + 미끄러지는 강조"): the four sources in one translucent track across the page, the picked
 * one under a soft accent capsule that slides from the one it was on with the bottom bar's tab spring ([Dock.LENS_DAMPING],
 * [Dock.LENS_STIFFNESS]), its label in the accent. Each segment is as wide as its label plus the same room, the track's
 * room left over shared out evenly, so the long "YouTube Music" fits beside the short "전체" in a half page.
 */
object ScopeSegments {
    /** The track's height and its inset around the capsule, dp. */
    const val HEIGHT = 42f
    const val INSET = 3f
    /** Room each side of a label, dp: at most [PAD], at least [MIN_PAD] where the track is narrow. */
    const val PAD = 14f
    const val MIN_PAD = 6f

    /**
     * Each segment's width for labels [labels] wide in a track [track] wide (both dp, the inset taken off): the labels
     * plus even room ([PAD], less down to [MIN_PAD] when they do not fit), then what is left shared out evenly. Where even
     * the least room does not fit, the widths are cut in proportion (the labels end in "…").
     */
    fun widths(labels: List<Float>, track: Float): List<Float> {
        if (labels.isEmpty()) return emptyList()
        val inner = track - INSET * 2
        val sum = labels.sum()
        val pad = ((inner - sum) / (labels.size * 2)).coerceIn(MIN_PAD, PAD)
        val base = labels.map { it + pad * 2 }
        val total = base.sum()
        if (total > inner) return base.map { it * inner / total }
        val extra = (inner - total) / labels.size
        return base.map { it + extra }
    }

    /** The left edge of segment [i] (dp from the track's left) for [widths]. */
    fun left(widths: List<Float>, i: Int): Float = INSET + widths.take(i.coerceIn(0, widths.size)).sum()

    /** The capsule's left and width at [at] (a segment's index, between two while it slides). */
    fun thumb(widths: List<Float>, at: Float): Pair<Float, Float> {
        if (widths.isEmpty()) return INSET to 0f
        val a = at.coerceIn(0f, (widths.size - 1).toFloat())
        val i = kotlin.math.floor(a).toInt().coerceAtMost(widths.size - 1)
        val j = (i + 1).coerceAtMost(widths.size - 1)
        val k = a - i
        val l = left(widths, i) + (left(widths, j) - left(widths, i)) * k
        val w = widths[i] + (widths[j] - widths[i]) * k
        return l to w
    }
}

/** [labels] in one segmented track, [on] picked; a tap on another picks it ([pick]). */
@Composable
fun SegmentedPicker(labels: List<String>, on: Int, modifier: Modifier = Modifier, pick: (Int) -> Unit) {
    val look = LocalLook.current
    val at by animateFloatAsState(on.coerceAtLeast(0).toFloat(), spring(Dock.LENS_DAMPING, Dock.LENS_STIFFNESS), label = "segment")
    val capsule = look.accent.copy(alpha = if (look.dark) 0.26f else 0.15f)
    val rim = if (look.dark) Color(0x29FFFFFF) else Color(0x1A000000)
    // (the segments' widths as last measured, for the capsule drawn behind them)
    val measured = androidx.compose.runtime.remember { Measured() }
    Layout(
        content = {
            labels.forEachIndexed { i, label ->
                val picked = i == on
                val ink by animateColorAsState(if (picked) look.accent else look.text, tween(180), label = "segmentInk")
                BasicText(label, Modifier
                    .semantics { selected = picked; role = Role.Tab }
                    .pressable(Press.BUTTON, { if (i != on) pick(i) }),
                    style = TextStyle(fontSize = 14.sp, fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium, color = ink, textAlign = TextAlign.Center),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        modifier = modifier
            .drawBehind {
                // (the track: the chips' frosted plate, a hairline rim; the capsule over it where [at] is now)
                val r = CornerRadius(size.height / 2)
                drawRoundRect(look.chip, cornerRadius = r)
                val ws = measured.widths
                if (ws.isNotEmpty() && on >= 0) {
                    val (l, w) = ScopeSegments.thumb(ws, at)
                    val inset = ScopeSegments.INSET.dp.toPx()
                    drawRoundRect(capsule, Offset(l.dp.toPx(), inset), Size(w.dp.toPx(), size.height - inset * 2), CornerRadius((size.height - inset * 2) / 2))
                }
            }
            .border(0.8.dp, rim, androidx.compose.foundation.shape.RoundedCornerShape(50)),
    ) { ms, c ->
        val h = ScopeSegments.HEIGHT.dp.roundToPx()
        val trackW = if (c.hasBoundedWidth) c.maxWidth else ms.sumOf { it.maxIntrinsicWidth(h) } + (ScopeSegments.PAD * 2 * ms.size + ScopeSegments.INSET * 2).dp.roundToPx()
        val natural = ms.map { it.maxIntrinsicWidth(h).toFloat() / density }
        val ws = ScopeSegments.widths(natural, trackW / density)
        measured.widths = ws
        val padPx = ScopeSegments.MIN_PAD.dp.roundToPx()
        val ps = ms.mapIndexed { i, m ->
            val segW = (ws[i] * density).toInt()
            m.measure(Constraints(minWidth = 0, maxWidth = (segW - padPx * 2).coerceAtLeast(0), minHeight = 0, maxHeight = h))
        }
        layout(trackW, h) {
            ps.forEachIndexed { i, p ->
                val l = (ScopeSegments.left(ws, i) * density).toInt()
                val segW = (ws[i] * density).toInt()
                p.place(l + (segW - p.width) / 2, (h - p.height) / 2)
            }
        }
    }
}

private class Measured { var widths: List<Float> = emptyList() }
