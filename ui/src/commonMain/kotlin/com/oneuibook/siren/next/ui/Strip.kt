package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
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
import com.oneuibook.siren.next.browse.Mark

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
 * Between the two (a tablet's pane, 12-27) nothing switches: the playlist's name is one name and moves from its line to the
 * middle; the top line and the count go out over the first half of the way ([firstHalf]), the output's name by its icon comes
 * in over the second, or only moves where it stood there already.
 * [sheet] brightens the grabber as the queue sheet comes up. A tap on the text opens the queue, on the icon the outputs.
 */
/**
 * 2.5.0 round BB1 (user 12-09, 폴드 울트라 split: the "33" after the playlist's name squeezed the song's title): the count
 * of songs goes up to the strip's top line when the name [nameW] and the count [countW] (its gap included) don't fit [textW].
 */
internal fun countOnTop(nameW: Float, countW: Float, textW: Float, hasCount: Boolean): Boolean = hasCount && nameW + countW > textW

/**
 * Where the strip is and how much of it is there: read as it is laid out and drawn, so a movement composes nothing for it
 * (docs/STUTTER_ROUND3_PLAN.md U1).
 */
data class StripAt(
    val box: LBox, val alpha: Float = 1f, val wide: Float = 0f, val sheet: Float = 0f,
    /** The cover, texts and output icon. */
    val content: Float = 1f,
)

@Composable
fun NowStrip(
    at: () -> StripAt,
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
    /**
     * Its glass (now-playing bar §3, user's card 12-20 02:55 KST "2: 바의 판도 같이 끔": off with the plateau's, one switch):
     * off, the cover, texts, grabber and output icon stay over the mirror, white with the lyric preview's letter shadow.
     */
    face: Boolean = true,
    /** The player it is in is on its way out of the music bar, or back ([pictureWhile]). */
    moves: () -> Boolean = { false },
) {
    val there by live { at().let { it.alpha > 0.01f && it.box.w > 1f && it.box.h > 1f } }
    if (!there) return
    // (the sheet up: the strip is the dark sheet's head, white on it, its own face gone as the sheet's comes in)
    val sk = { SheetLook.faceK(at().sheet) }
    val head by live { sk() >= 0.5f }
    val ink = if (dark || !face || head) Color.White else Color(INK)
    val faceTint = if (dark) Color(0x6B101014) else Color(LIGHT_FACE)
    val r = { at().let { lerp(SHEET_R, squircleRadius(it.box.w, it.box.h), it.wide) } }
    val one by live { at().wide >= 0.5f }
    Box(
        Modifier.goes { at().box }.ciMark("strip").graphicsLayer { alpha = at().alpha }
            .tap(Mark.NONE, stringResource(R.string.lyrics_queue), onPill),
    ) {
        // (old GlassChip card / sheet: the plateau's dark glass, light frost in the light theme, over what is behind
        // blurred 28dp, the cover's wash, a soft shadow; no light rim, a hairline in the light theme only)
        if (face) Box(Modifier.fillMaxSize().glass(back, remember(r) { RoundShape(r) }, faceTint, dark, blurDp = 28f, alpha = { 1f - sk() }, wash = wash,
            shadow = 0.30f, rawTint = true, part = com.oneuibook.siren.next.look.Without.STRIP_GLASS))
        // (§3: the rest over the mirror with the lyric preview's letter shadow while the strip is not the sheet's head)
        Box(Modifier.fillMaxSize().then(if (face || head) Modifier.pictureWhile(com.oneuibook.siren.next.look.Without.STRIP_PICTURE, moves) else Modifier.testTag(TAG_STRIP_BARE).graphicsLayer { renderEffect = if (letterShadowOff) null else previewShadow(density) })) {
        // (its two numbers alone: read out of [at], the strip and its shadow's blur were drawn anew on each frame of a way
        // on which only its place is another, docs/STUTTER_ROUND5_PLAN.md §10-4)
        val grip by live { 1f - at().wide }
        val gripUp by live { at().sheet.coerceIn(0f, 1f) }
        Canvas(Modifier.fillMaxSize()) {
            if (com.oneuibook.siren.next.look.Trial.STRIP_AGAIN.now) at()
            val g = grip
            if (g > 0.01f) {
                val gw = 36.dp.toPx(); val gh = 5.dp.toPx(); val gy = 7.dp.toPx()
                drawRoundRect(ink.copy(alpha = 0.8f * (0.35f + 0.65f * gripUp) * g),
                    Offset(size.width / 2 - gw / 2, gy), Size(gw, gh), CornerRadius(gh / 2))
            }
        }
        // (its height, to a 64th of a dp: a box on its way has another last digit on every frame, and what stands at half a pixel by
        // it hopped to and fro, the strip and its shadow's blur drawn anew each time)
        val tall by live { kotlin.math.round(at().box.h * 64f) / 64f }
        val filled by live { at().content > 0.01f }
        if (filled) Box(Modifier.fillMaxSize().graphicsLayer { alpha = at().content.coerceIn(0f, 1f) }) {
        // the cover, 12dp in, centred on the strip
        if (art != null) Image(art.asImageBitmap(), null, Modifier.off({ 12f }, { (tall - 40f) / 2f }).size(40.dp).clip(RoundedCornerShape(6.dp)),
            contentScale = ContentScale.Crop)
        val textL = TEXT_L
        val iconL = { at().let { it.box.w - lerp(8f, StripWide.ICON_R, it.wide) - StripOut.TOUCH } }
        // (phone: the playlist and the output's name on one line where both fit, old stripOneLine)
        val measure = androidx.compose.ui.text.rememberTextMeasurer()
        val nameStyle = NAME_STYLE.copy(color = ink)
        val labelStyle = TextStyle(color = ink.copy(alpha = 0.6f), fontSize = 12.sp)
        val outStyle = OUT_STYLE.copy(color = ink.copy(alpha = 0.9f))
        val dpx = androidx.compose.ui.platform.LocalDensity.current.density
        // (the measurer comes anew with another font or size of the letters)
        val nameM = remember(name, measure, dpx) { measure.measure(name, nameStyle, maxLines = 1) }
        val outW = remember(output.name, measure, dpx) { measure.measure(output.name, outStyle, maxLines = 1).size.width / dpx }
        val outH = remember(output.name, measure, dpx) { measure.measure(output.name, outStyle).size.height / dpx }
        val countStyle = TextStyle(color = ink.copy(alpha = 0.6f), fontSize = 14.sp)
        val countText = if (count > 0) count.toString() else ""
        val countW = remember(countText, measure, dpx) { if (countText.isEmpty()) 0f else measure.measure(countText, countStyle, maxLines = 1).size.width / dpx + 8f }
        // (the same answer all the way to the one row)
        val oneLine by live { output.name.isNotEmpty() && nameM.size.width / dpx + countW + 12f + outW <= at().box.w - 8f - StripOut.TOUCH - 8f - textL }
        // (3.2.0 now-playing bar §5, user 12-20 02:55 KST "재생 기기 중앙 정렬 아니지 않냐?" → "ㅇㅇ": the output's name and
        // icon on the strip's middle, as its cover, whatever its face; they sat on the playlist's lower line, ~7dp under it,
        // the icon's touch box shortened to keep its foot)
        val iconCy = { StripOut.cy(tall) }
        if (oneLine && !one) BasicText(output.name, Modifier.off({ iconL() + lerp(STRIP_OUT_INTO_ICON, WIDE_INTO_ICON, at().wide) - outW }, { iconCy() - outH / 2f })
            .testTag(TAG_STRIP_OUT), style = outStyle, maxLines = 1)
        Box(Modifier.off(iconL, { iconCy() - StripOut.TOUCH / 2f }).size(StripOut.TOUCH.dp, StripOut.TOUCH.dp).testTag(TAG_STRIP_ICON).ciMark("strip_out").menuAnchor("strip_out")
            .tap(Mark.PLAYER_ICON, stringResource(R.string.output_title), onOutput),
            contentAlignment = Alignment.Center) { GlyphIcon(output.glyph, ink.copy(alpha = 0.9f), Modifier.size(24.dp)) }
        val textW = { (iconL() - textL - 4f).coerceAtLeast(10f) }
        // (the playlist's name stands half the top line's height under the middle, and goes there as that line goes)
        val under = remember(from, measure, dpx) { measure.measure(from, labelStyle, maxLines = 1).size.height / 2f }
        if (!one) {
            Column(Modifier.goes { LBox(textL, 0f, textL + textW(), tall) }.graphicsLayer { translationY = -under * at().wide }, verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                // (old fromLabel: brighter when it names the output too, and a tap on it then opens the outputs)
                val names = !oneLine && output.name.isNotEmpty()
                // (2.5.0 round BB1, user 12-09 "33이 제목을 밀어냄": when the name and the count don't fit the row, the count
                // goes up to the top line, after the playlist and the output)
                val countUp by live { countOnTop(nameM.size.width / dpx, countW, textW(), countText.isNotEmpty()) }
                val topStyle = if (names) labelStyle.copy(color = ink.copy(alpha = 0.8f)) else labelStyle
                androidx.compose.foundation.layout.Row(Modifier.testTag(TAG_STRIP_LABEL).graphicsLayer { alpha = firstHalf(at().wide) }) {
                    BasicText(if (names) "$from · ${output.name}" else from,
                        Modifier.weight(1f, fill = false).tap(if (names) onOutput else onTap),
                        style = topStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (countUp) BasicText(" · $countText", style = topStyle, maxLines = 1)
                }
                // (old fromCount: the number of songs after the name, on its baseline, 8dp on)
                androidx.compose.foundation.layout.Row(Modifier.tap(onTap)) {
                    BasicText(name, Modifier.weight(1f, fill = false).alignByBaseline().testTag(TAG_STRIP_LINE), style = nameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (countText.isNotEmpty() && !countUp) BasicText(countText, Modifier.padding(start = 8.dp).alignByBaseline().graphicsLayer { alpha = firstHalf(at().wide) }, style = countStyle, maxLines = 1)
                }
            }
        } else {
            // one row: the playlist at the left, the output's name at the right end by its icon; the playlist first, the
            // name takes what is left or folds away (old measureWide; b106 "재생기기가 왼쪽으로 붙는것, 폰트 바뀌는것": the
            // name was laid right after a short playlist, and in a lighter weight than the phone strip's)
            val room = { StripWide.room(at().box.w) }
            // (the same two styles as the phone strip's playlist and output, so the text does not change as the strip widens)
            val fit = { StripWide.fit(nameM.size.width / dpx, if (output.name.isEmpty()) 0f else outW, room()) }
            // (as wide as it was on its own line, then as wide as this row has it)
            Box(Modifier.goes { LBox(textL, 0f, textL + lerp(fit().name, textW(), firstHalf(1f - at().wide).let { 1f - it }), tall) }.tap(onTap)
                .graphicsLayer { translationY = under * (1f - at().wide) },
                contentAlignment = Alignment.CenterStart) {
                BasicText(name, Modifier.testTag(TAG_STRIP_NAME), style = nameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val outToo by live { fit().out > 0f }
            if (outToo) Box(Modifier.goes { val end = iconL() + lerp(STRIP_OUT_INTO_ICON, WIDE_INTO_ICON, at().wide); LBox(end - fit().out, 0f, end, tall) }
                .graphicsLayer { alpha = if (oneLine) 1f else firstHalf(1f - at().wide) }
                .tap(onOutput), contentAlignment = Alignment.CenterEnd) {
                BasicText(output.name, Modifier.testTag(TAG_STRIP_OUT), style = outStyle.copy(textAlign = TextAlign.End), maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        }
        }
    }
}

/** How much is there of what goes out over the first half of a way, [k] of it; with 1 − [k]: of what comes in over the second. */
private fun firstHalf(k: Float): Float = (1f - 2f * k).coerceIn(0f, 1f)

/** [r] dp round every corner, asked each time it is drawn. */
private class RoundShape(val r: () -> Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density) =
        RoundedCornerShape(r().dp).createOutline(size, layoutDirection, density)
}

/** The strip standing still, as [StripAt]'s fields say. */
@Composable
fun NowStrip(
    box: LBox, alpha: Float, wide: Float, sheet: Float, art: Bitmap?, from: String, name: String, output: OutputLabel, dark: Boolean,
    onTap: () -> Unit, onOutput: () -> Unit, back: dev.chrisbanes.haze.HazeState? = null, wash: List<Int>? = null, count: Int = 0,
    content: Float = 1f, face: Boolean = true,
) = NowStrip({ StripAt(box, alpha, wide, sheet, content) }, art, from, name, output, dark, onTap, onOutput, back, wash, count, face = face)

/**
 * How much of the output's name is read on [lay]'s strip, 0 to 1 ([PlateauAt.named]): as much as the strip and its
 * content are there. The phone's strip always has it (on the playlist's line or after "재생 중"), the wide one while there is
 * room for it beside [name] ([StripWide]). Asked as the player is on its way, [lay] and the answer alike.
 */
@Composable
internal fun stripNamed(name: String, output: String, lay: () -> com.oneuibook.siren.next.layout.PlayerLayout): () -> Float {
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val dpx = androidx.compose.ui.platform.LocalDensity.current.density
    val wide = remember(measure, name, output, dpx) {
        fun w(text: String, style: TextStyle) = measure.measure(text, style, maxLines = 1).size.width / dpx
        lazy(LazyThreadSafetyMode.NONE) { w(name, NAME_STYLE) to w(output, OUT_STYLE) }
    }
    return {
        val l = lay()
        val there = if (output.isEmpty()) 0f else if (l.stripWide <= 0f || wide.value.let { (n, o) -> StripWide.fit(n, o, StripWide.room(l.strip.w)).out > 0f }) 1f else 1f - l.stripWide
        (there * l.stripAlpha * l.stripContent).coerceIn(0f, 1f)
    }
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
/** The phone strip's two lines: what it plays from, and the playlist's name. */
internal const val TAG_STRIP_LABEL = "strip_label"
internal const val TAG_STRIP_LINE = "strip_line"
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
