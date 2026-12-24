package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import com.oneuibook.siren.next.look.glass
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.lerp
import com.oneuibook.siren.next.ci.ciMark

/**
 * The now-playing strip under the plateau, as the old player drew it (NowPlaying GlassChip actionPill / wideStrip and
 * layoutBleed / layoutWide):
 *  - phone ([wide] 0): a card as wide as the plateau, radius 24, the plateau's dark glass (light theme: its light frost
 *    and ink); a grabber 36×5 at its top; the cover 40dp (radius 6) 12dp in; "Playing from" 12sp over the playlist /
 *    album 16sp semibold; the output's icon (24dp in a 44dp box) 8dp from the right end. Where the playlist and the
 *    output's name (13sp, this phone's speaker named too) fit on one line, the name sits on the playlist's line 6dp into
 *    the icon's box, the icon on that line too; else the name follows "Playing from · " on the top line (old
 *    layoutBleed stripOneLine / stripLabelFor, user 12-02 and 12-03);
 *  - wide ([wide] 1): the same glass as a capsule; one row: the cover, the playlist / album, the output's name by
 *    its icon at the right end, in the phone strip's styles (folded away when both do not fit, the playlist first).
 * [sheet] brightens the grabber as the queue sheet comes up. A tap on the text opens the queue, on the icon the outputs.
 */
/**
 * 2.5.0 round BB1 (user 12-09, 폴드 울트라 split: the "33" after the playlist's name squeezed the song's title): the count
 * of songs goes up to the strip's top line when the name [nameW] and the count [countW] (its gap included) don't fit [textW].
 */
internal fun countOnTop(nameW: Float, countW: Float, textW: Float, hasCount: Boolean): Boolean = hasCount && nameW + countW > textW

@Composable
fun NowStrip(
    box: LBox,
    alpha: Float,
    wide: Float,
    sheet: Float,
    art: Bitmap?,
    from: String,
    name: String,
    output: OutputLabel,
    dark: Boolean,
    /** A tap on the strip's text (old queueText) and on the output's icon. */
    onTap: () -> Unit,
    onOutput: () -> Unit,
    /** What is behind the strip (the player's background, cover and mirror). */
    back: dev.chrisbanes.haze.HazeState? = null,
    /** The cover's two wash colours (old Glass.wash). */
    wash: List<Int>? = null,
    /** How many songs the playlist / album has (shown after its name on the phone's strip), or 0. */
    count: Int = 0,
    /** A tap on the strip beside its text (old toggleSheet: the sheet's handle). */
    onPill: () -> Unit = onTap,
    /** The cover, texts and output icon (2.0.0 b68 P3: the lyrics page shows only the glass and the handle peeking). */
    content: Float = 1f,
    /**
     * Its glass (now-playing bar §3, user's card 12-20 02:55 KST "2: 바의 판도 같이 끔": off with the plateau's, one switch):
     * off, the cover, texts, grabber and output icon stay over the mirror, white with the lyric preview's letter shadow.
     */
    face: Boolean = true,
    /** The player it is in is on its way out of the music bar, or back ([pictureWhile]). */
    moves: () -> Boolean = { false },
    modifier: Modifier = Modifier,
) {
    if (alpha <= 0.01f || box.w <= 1f || box.h <= 1f) return
    // (the sheet up: the strip is the dark sheet's head, white on it, its own face gone as the sheet's comes in)
    val sk = SheetLook.faceK(sheet)
    val ink = if (dark || !face || sk >= 0.5f) Color.White else Color(INK)
    val faceTint = if (dark) Color(0x6B101014) else Color(LIGHT_FACE)
    val r = lerp(SHEET_R, squircleRadius(box.w, box.h), wide)
    val one = wide >= 0.5f
    Box(
        modifier.offset(box.l.dp, box.t.dp).requiredSize(box.w.dp, box.h.dp).ciMark("strip").graphicsLayer { this.alpha = alpha }
            .clickable(remember { MutableInteractionSource() }, null, onClick = onPill),
    ) {
        // (old GlassChip card / sheet: the plateau's dark glass, light frost in the light theme, over what is behind
        // blurred 28dp, the cover's wash, a soft shadow; no light rim, a hairline in the light theme only)
        if (face) Box(Modifier.fillMaxSize().glass(back, RoundedCornerShape(r.dp), faceTint, dark, blurDp = 28f, alpha = { 1f - sk }, wash = wash,
            shadow = 0.30f, rawTint = true))
        // (§3: the rest over the mirror with the lyric preview's letter shadow while the strip is not the sheet's head)
        Box(Modifier.fillMaxSize().then(if (face || sk >= 0.5f) Modifier.pictureWhile(moves) else Modifier.testTag(TAG_STRIP_BARE).graphicsLayer { renderEffect = if (com.oneuibook.siren.next.look.Without.BLUR.now) null else previewShadow(density) })) {
        Canvas(Modifier.fillMaxSize()) {
            val g = 1f - wide
            if (g > 0.01f) {
                val gw = 36.dp.toPx(); val gh = 5.dp.toPx(); val gy = 7.dp.toPx()
                drawRoundRect(ink.copy(alpha = 0.8f * (0.35f + 0.65f * sheet.coerceIn(0f, 1f)) * g),
                    Offset(size.width / 2 - gw / 2, gy), Size(gw, gh), CornerRadius(gh / 2))
            }
        }
        val ck = content.coerceIn(0f, 1f)
        if (ck > 0.01f) Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = ck }) {
        // the cover, 12dp in, centred on the strip
        if (art != null) Image(art.asImageBitmap(), null, Modifier.offset(12.dp, ((box.h - 40f) / 2f).dp).size(40.dp).clip(RoundedCornerShape(6.dp)),
            contentScale = ContentScale.Crop)
        val textL = TEXT_L
        val iconR = if (one) StripWide.ICON_R else 8f
        val iconL = box.w - iconR - StripOut.TOUCH
        // (phone: the playlist and the output's name on one line where both fit, old stripOneLine)
        val measure = androidx.compose.ui.text.rememberTextMeasurer()
        val nameStyle = NAME_STYLE.copy(color = ink)
        val labelStyle = TextStyle(color = ink.copy(alpha = 0.6f), fontSize = 12.sp)
        val outStyle = OUT_STYLE.copy(color = ink.copy(alpha = 0.9f))
        val dpx = androidx.compose.ui.platform.LocalDensity.current.density
        val nameM = remember(name, dpx) { measure.measure(name, nameStyle, maxLines = 1) }
        val outW = remember(output.name, dpx) { measure.measure(output.name, outStyle, maxLines = 1).size.width / dpx }
        val avail = iconL - 8f - textL
        val countStyle = TextStyle(color = ink.copy(alpha = 0.6f), fontSize = 14.sp)
        val countText = if (count > 0 && !one) count.toString() else ""
        val countW = remember(countText, dpx) { if (countText.isEmpty()) 0f else measure.measure(countText, countStyle, maxLines = 1).size.width / dpx + 8f }
        val oneLine = !one && output.name.isNotEmpty() && nameM.size.width / dpx + countW + 12f + outW <= avail
        // (3.2.0 now-playing bar §5, user 12-20 02:55 KST "재생 기기 중앙 정렬 아니지 않냐?" → "ㅇㅇ": the output's name and
        // icon on the strip's middle, as its cover, whatever its face; they sat on the playlist's lower line, ~7dp under it,
        // the icon's touch box shortened to keep its foot)
        val iconCy = StripOut.cy(box.h)
        if (oneLine) BasicText(output.name, Modifier.offset((iconL + STRIP_OUT_INTO_ICON - outW).dp, (iconCy - (measure.measure(output.name, outStyle).size.height / dpx) / 2f).dp)
            .testTag(TAG_STRIP_OUT), style = outStyle, maxLines = 1)
        Box(Modifier.offset(iconL.dp, (iconCy - StripOut.TOUCH / 2f).dp).size(StripOut.TOUCH.dp, StripOut.TOUCH.dp).testTag(TAG_STRIP_ICON).ciMark("strip_out").menuAnchor("strip_out")
            .clickable(remember { MutableInteractionSource() }, null, onClick = onOutput),
            contentAlignment = Alignment.Center) { GlyphIcon(output.glyph, ink.copy(alpha = 0.9f), Modifier.size(24.dp)) }
        val textW = (iconL - textL - 4f).coerceAtLeast(10f)
        if (!one) {
            Column(Modifier.offset(textL.dp, 0.dp).requiredSize(textW.dp, box.h.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                // (old fromLabel: brighter when it names the output too, and a tap on it then opens the outputs)
                val names = !oneLine && output.name.isNotEmpty()
                // (2.5.0 round BB1, user 12-09 "33이 제목을 밀어냄": when the name and the count don't fit the row, the count
                // goes up to the top line, after the playlist and the output)
                val countUp = countOnTop(nameM.size.width / dpx, countW, textW, countText.isNotEmpty())
                val topStyle = if (names) labelStyle.copy(color = ink.copy(alpha = 0.8f)) else labelStyle
                androidx.compose.foundation.layout.Row {
                    BasicText(if (names) "$from · ${output.name}" else from,
                        Modifier.weight(1f, fill = false).clickable(remember { MutableInteractionSource() }, null, onClick = if (names) onOutput else onTap),
                        style = topStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (countUp) BasicText(" · $countText", style = topStyle, maxLines = 1)
                }
                // (old fromCount: the number of songs after the name, on its baseline, 8dp on)
                androidx.compose.foundation.layout.Row(Modifier.clickable(remember { MutableInteractionSource() }, null, onClick = onTap)) {
                    BasicText(name, Modifier.weight(1f, fill = false).alignByBaseline(), style = nameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (countText.isNotEmpty() && !countUp) BasicText(countText, Modifier.padding(start = 8.dp).alignByBaseline(), style = countStyle, maxLines = 1)
                }
            }
        } else {
            // one row: the playlist at the left, the output's name at the right end by its icon; the playlist first, the
            // name takes what is left or folds away (old measureWide; b106 "재생기기가 왼쪽으로 붙는것, 폰트 바뀌는것": the
            // name was laid right after a short playlist, and in a lighter weight than the phone strip's)
            val room = StripWide.room(box.w)
            // (the same two styles as the phone strip's playlist and output, so the text does not change as the strip widens)
            val fit = StripWide.fit(nameM.size.width / dpx, if (output.name.isEmpty()) 0f else outW, room)
            Box(Modifier.offset(textL.dp, 0.dp).requiredSize(fit.name.dp, box.h.dp).clickable(remember { MutableInteractionSource() }, null, onClick = onTap),
                contentAlignment = Alignment.CenterStart) {
                BasicText(name, Modifier.testTag(TAG_STRIP_NAME), style = nameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (fit.out > 0f) Box(Modifier.offset((textL + room - fit.out).dp, 0.dp).requiredSize(fit.out.dp, box.h.dp)
                .clickable(remember { MutableInteractionSource() }, null, onClick = onOutput), contentAlignment = Alignment.CenterEnd) {
                BasicText(output.name, Modifier.testTag(TAG_STRIP_OUT), style = outStyle.copy(textAlign = TextAlign.End), maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        }
        }
    }
}

/**
 * How much of the output's name is read on [lay]'s strip, 0 to 1 ([Plateau]'s `named`): as much as the strip and its
 * content are there. The phone's strip always has it (on the playlist's line or after "재생 중"), the wide one while there is
 * room for it beside [name] ([StripWide]).
 */
@Composable
internal fun stripNamed(lay: com.oneuibook.siren.next.layout.PlayerLayout, name: String, output: String): Float {
    if (output.isEmpty()) return 0f
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val dpx = androidx.compose.ui.platform.LocalDensity.current.density
    val there = lay.stripWide < 0.5f || remember(measure, name, output, lay.strip.w) {
        fun w(text: String, style: TextStyle) = measure.measure(text, style, maxLines = 1).size.width / dpx
        StripWide.fit(w(name, NAME_STYLE), w(output, OUT_STYLE), StripWide.room(lay.strip.w)).out > 0f
    }
    return if (there) (lay.stripAlpha * lay.stripContent).coerceIn(0f, 1f) else 0f
}

/**
 * The wide strip's one row (old measureWide): the playlist's name at the left, never cut for the output's name; the output's
 * name, right-aligned at the row's end by its icon, takes what is left after a [GAP] (all of it when both fit), or folds away
 * when that is under [MIN_OUT] (user 12-01 "모자라면 뭐 하나 접는 식으로", 12-02 "무조건 플리 우선이야").
 */
internal object StripWide {
    const val GAP = 12f
    const val MIN_OUT = 72f
    const val MIN_NAME = 30f
    /** The output icon's box from the strip's right end. */
    const val ICON_R = 2f

    /** The row's width in a strip [w] wide: from its cover to into the output icon's box. */
    fun room(w: Float): Float = w - ICON_R - StripOut.TOUCH - TEXT_L + WIDE_INTO_ICON

    /** Widths shown for the playlist's [name] and the output's [out] name, measured [nameW] and [outW], in a row [room] wide. */
    data class Fit(val name: Float, val out: Float)

    fun fit(nameW: Float, outW: Float, room: Float): Fit {
        var ow = outW
        if (ow > 0f && nameW + GAP + ow > room) {
            val left = room - nameW - GAP
            ow = if (left >= MIN_OUT) left else 0f
        }
        val nw = maxOf(MIN_NAME, minOf(nameW, room - if (ow > 0f) ow + GAP else 0f))
        return Fit(nw, ow)
    }
}

internal const val TAG_STRIP_NAME = "strip_name"
internal const val TAG_STRIP_OUT = "strip_out_name"
internal const val TAG_STRIP_ICON = "strip_out_icon"
/** The strip drawn without its glass (§3), for the checks. */
internal const val TAG_STRIP_BARE = "strip_bare"

/** The strip's output (name and icon): on the strip's middle, its icon in a 44dp touch box (now-playing bar §5). */
internal object StripOut {
    const val TOUCH = 44f
    fun cy(stripH: Float): Float = stripH / 2f
}

private const val SHEET_R = 24f
/** The texts begin after the cover: 12 + 40 + 12. */
private const val TEXT_L = 64f
/** The playlist's name and the output's, the same on both strips. */
private val NAME_STYLE = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
private val OUT_STYLE = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
private const val WIDE_INTO_ICON = 8f
/** The phone strip's output name sits this far into the output icon's own box (old STRIP_OUT_INTO_ICON_DP). */
private const val STRIP_OUT_INTO_ICON = 6f
private const val INK = 0xFF1C1C1E
/** The old LIGHT_PLATEAU frost under the strip's ink in the light theme. */
private const val LIGHT_FACE = 0x8CF6F6F8
