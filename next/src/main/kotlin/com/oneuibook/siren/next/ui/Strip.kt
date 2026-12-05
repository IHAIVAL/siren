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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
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
 *    and ink); a grabber 36×5 at its top; the cover 40dp (radius 6) 12dp in; "Playing from · <output>" 12sp over the
 *    playlist / album 16sp semibold; the output's icon (24dp in a 44dp box) 8dp from the right end;
 *  - wide ([wide] 1): the same glass as a capsule; one row: the cover, the playlist / album, the output's name 14sp by
 *    its icon at the right end (folded away when both do not fit, the playlist first).
 * [sheet] brightens the grabber as the queue sheet comes up. A tap on the text opens the queue, on the icon the outputs.
 */
@Composable
fun NowStrip(
    box: LBox,
    alpha: Float,
    wide: Float,
    sheet: Float,
    art: Bitmap?,
    label: String,
    name: String,
    output: OutputLabel,
    dark: Boolean,
    onTap: () -> Unit,
    onOutput: () -> Unit,
) {
    if (alpha <= 0.01f || box.w <= 1f || box.h <= 1f) return
    // (the sheet up: the strip is the dark sheet's head, white on it, its own face gone into the sheet's)
    val sk = sheet.coerceIn(0f, 1f)
    val ink = if (dark || sk >= 0.5f) Color.White else Color(INK)
    val face = (if (dark) Color(0x6B101014) else Color(LIGHT_FACE)).let { it.copy(alpha = it.alpha * (1f - sk)) }
    val r = lerp(SHEET_R, squircleRadius(box.w, box.h), wide)
    val one = wide >= 0.5f
    Box(
        Modifier.offset(box.l.dp, box.t.dp).requiredSize(box.w.dp, box.h.dp).ciMark("strip").graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(r.dp)).clickable(remember { MutableInteractionSource() }, null, onClick = onTap),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val rp = r.dp.toPx()
            drawRoundRect(face, cornerRadius = CornerRadius(rp))
            drawRoundRect(Color(RIM), cornerRadius = CornerRadius(rp), style = Stroke(1.dp.toPx()),
                topLeft = Offset(0.5f.dp.toPx(), 0.5f.dp.toPx()), size = Size(size.width - 1.dp.toPx(), size.height - 1.dp.toPx()))
            val g = 1f - wide
            if (g > 0.01f) {
                val gw = 36.dp.toPx(); val gh = 5.dp.toPx(); val gy = 7.dp.toPx()
                drawRoundRect(ink.copy(alpha = 0.8f * (0.35f + 0.65f * sheet.coerceIn(0f, 1f)) * g),
                    Offset(size.width / 2 - gw / 2, gy), Size(gw, gh), CornerRadius(gh / 2))
            }
        }
        // the cover, 12dp in, centred on the strip
        if (art != null) Image(art.asImageBitmap(), null, Modifier.offset(12.dp, ((box.h - 40f) / 2f).dp).size(40.dp).clip(RoundedCornerShape(6.dp)),
            contentScale = ContentScale.Crop)
        val textL = 12f + 40f + 12f
        val iconR = if (one) 2f else 8f
        val iconL = box.w - iconR - 44f
        Box(Modifier.offset(iconL.dp, ((box.h - 44f) / 2f).dp).size(44.dp).ciMark("strip_out").menuAnchor("strip_out").clickable(remember { MutableInteractionSource() }, null, onClick = onOutput),
            contentAlignment = Alignment.Center) { GlyphIcon(output.glyph, ink.copy(alpha = 0.9f), Modifier.size(24.dp)) }
        val textW = (iconL - textL - 4f).coerceAtLeast(10f)
        if (!one) {
            Column(Modifier.offset(textL.dp, 0.dp).requiredSize(textW.dp, box.h.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                BasicText(label, style = TextStyle(color = ink.copy(alpha = 0.8f), fontSize = 12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(name, style = TextStyle(color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            // one row: the playlist first; the output's name takes what is left at the right, or folds away (old measureWide)
            Box(Modifier.offset(textL.dp, 0.dp).requiredSize((textW + WIDE_INTO_ICON).dp, box.h.dp), contentAlignment = Alignment.CenterStart) {
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(name, Modifier.weight(1f, fill = false), style = TextStyle(color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (output.name.isNotEmpty()) BasicText(output.name, Modifier.offset(12.dp, 0.dp).weight(1f, fill = false),
                        style = TextStyle(color = ink.copy(alpha = 0.7f), fontSize = 14.sp, textAlign = TextAlign.End), maxLines = 1, overflow = TextOverflow.Clip)
                }
            }
        }
    }
}

private const val SHEET_R = 24f
private const val WIDE_INTO_ICON = 8f
private const val RIM = 0x5CFFFFFF
private const val INK = 0xFF1C1C1E
/** The old LIGHT_PLATEAU frost under the strip's ink in the light theme. */
private const val LIGHT_FACE = 0x8CF6F6F8
