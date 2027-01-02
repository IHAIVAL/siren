package com.oneuibook.siren.next.settings

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupSeparator
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.widget.CardLook
import com.oneuibook.siren.next.widget.CardLyricSize
import com.oneuibook.siren.next.widget.NowPlayingCard
import com.oneuibook.siren.next.widget.NowPlayingCard22
import com.oneuibook.siren.next.widget.NowPlayingCard42
import com.oneuibook.siren.next.widget.NowPlayingWidget
import com.oneuibook.siren.next.widget.WidgetLook
import com.oneuibook.siren.next.widget.WidgetShape
import com.oneuibook.siren.next.widget.WidgetStyle
import com.oneuibook.siren.next.widget.WidgetSnapshot

/**
 * Settings > 화면 > 홈 화면 위젯 (plan F, G, H, 12-19; the user's pick "크기 + 색 + 모양 전부"): a picture of the real
 * widget at the size picked ([CardLook] drawn here as on the home screen, with the last song), the widget's lyric size
 * (moved here from Settings > Lyrics), and "홈 화면에 추가" for the size picked. Everything here is the same for every
 * Siren widget.
 */
@Composable
fun WidgetSettings() {
    val ctx = LocalContext.current
    var size by remember { mutableStateOf(PreviewSize.SIDE) }
    // (a change of anything below draws the picture again)
    var tick by remember { mutableIntStateOf(0) }
    fun changed() { tick++ }
    Group(null) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (s in PreviewSize.entries) SizeChip(s.label, s == size, Modifier.weight(1f)) { size = s }
        }
        WidgetPicture(ctx, size, tick)
        val pin = remember { pinSupported(ctx) }
        if (pin) GroupRow(stringResource(R.string.widget_add_home), BIcon.PLUS, size.label, {
            runCatching { AppWidgetManager.getInstance(ctx).requestPinAppWidget(ComponentName(ctx, size.provider), null, null) }
        })
    }
    Caption(stringResource(if (remember { pinSupported(ctx) }) R.string.widget_page_note else R.string.widget_add_unsupported))
    // (plan G, user 12-19 "색도 고려해": the surface's colour, how much of it shows, the dimmed cover; the words' ink by contrast)
    var style by remember { mutableStateOf(WidgetStyle.read(ctx)) }
    fun set(s: WidgetStyle) { style = s; WidgetStyle.write(ctx, s); changed() }
    Group(stringResource(R.string.widget_colour)) {
        val names = listOf(WidgetStyle.Surface.DARK to R.string.widget_surface_dark, WidgetStyle.Surface.ALBUM to R.string.widget_surface_album,
            WidgetStyle.Surface.LIGHT to R.string.widget_surface_light, WidgetStyle.Surface.SYSTEM to R.string.widget_surface_system,
            WidgetStyle.Surface.CUSTOM to R.string.widget_surface_custom)
        names.forEachIndexed { i, (k, label) ->
            if (i > 0) GroupSeparator()
            Option(stringResource(label), style.surface == k) { set(style.copy(surface = k)) }
        }
        if (style.surface == WidgetStyle.Surface.CUSTOM) Rgb(style.custom) { set(style.copy(custom = it)) }
    }
    Group(null) {
        GroupRow(stringResource(R.string.widget_opacity), BIcon.APPEARANCE, "${style.opacity}%")
        OneUiSlider(style.opacity / 100f, 20, Modifier.padding(horizontal = 4.dp).testTag("widget_opacity"), name = stringResource(R.string.widget_opacity)) { t ->
            val to = Math.round(t * 20) * 5
            if (to != style.opacity) set(style.copy(opacity = to))
        }
        GroupSeparator()
        Toggle(BIcon.ALBUM, stringResource(R.string.widget_dim_cover), style.dimCover) { set(style.copy(dimCover = it)) }
    }
    Caption(stringResource(R.string.widget_colour_note))
    // (plan H, user 12-19 "모양도": the outline, the cover's shape, what is behind the buttons; no stars or flowers)
    Choices(R.string.widget_frame, listOf(WidgetStyle.Frame.DEFAULT to R.string.widget_shape_default, WidgetStyle.Frame.SQUIRCLE to R.string.widget_shape_squircle,
        WidgetStyle.Frame.SQUARE to R.string.widget_shape_square), style.frame) { set(style.copy(frame = it)) }
    Caption(stringResource(R.string.widget_frame_note))
    Choices(R.string.widget_cover, listOf(WidgetStyle.CoverShape.ROUNDED to R.string.widget_shape_rounded, WidgetStyle.CoverShape.SQUIRCLE to R.string.widget_shape_squircle,
        WidgetStyle.CoverShape.CIRCLE to R.string.widget_shape_circle, WidgetStyle.CoverShape.RECORD to R.string.widget_shape_record), style.cover) { set(style.copy(cover = it)) }
    Choices(R.string.widget_buttons, listOf(WidgetStyle.Backing.NONE to R.string.widget_backing_none,
        WidgetStyle.Backing.SQUIRCLE_TOGGLE to R.string.widget_backing_squircle_toggle, WidgetStyle.Backing.CIRCLE_TOGGLE to R.string.widget_backing_circle_toggle,
        WidgetStyle.Backing.SQUIRCLE_ALL to R.string.widget_backing_squircle_all, WidgetStyle.Backing.CIRCLE_ALL to R.string.widget_backing_circle_all), style.buttons) { set(style.copy(buttons = it)) }
    // (user 12-13 "가사크기 조절좀": the widget's lyric line, sung now; moved from Settings > Lyrics, plan F)
    Group(null) {
        var card by remember { mutableIntStateOf(CardLyricSize.read(NowPlayingWidget.prefs(ctx))) }
        GroupRow(stringResource(R.string.widget_lyric_size), BIcon.LYRICS, "${card}sp")
        val span = CardLyricSize.MAX - CardLyricSize.MIN
        OneUiSlider((card - CardLyricSize.MIN) / span.toFloat(), span, Modifier.padding(horizontal = 4.dp).testTag("lyrics_size_widget"), name = stringResource(R.string.widget_lyric_size)) { t ->
            val to = Math.round(CardLyricSize.MIN + t * span)
            if (to != card) { card = to; CardLyricSize.write(ctx, to); changed() }
        }
    }
}

/** One of [of] picked, under [title]. */
@Composable
private fun <T> Choices(title: Int, of: List<Pair<T, Int>>, now: T, pick: (T) -> Unit) = Group(stringResource(title)) {
    of.forEachIndexed { i, (k, label) ->
        if (i > 0) GroupSeparator()
        Option(stringResource(label), now == k) { pick(k) }
    }
}

private fun pinSupported(c: Context) = runCatching { AppWidgetManager.getInstance(c).isRequestPinAppWidgetSupported }.getOrDefault(false)

/** The sizes the page shows the widget at, each with the entry of the widget list it is put down from. */
enum class PreviewSize(val label: String, val shape: WidgetShape, val provider: Class<*>, val wide: Float, val high: Float) {
    SQUARE("2×2", WidgetShape.SQUARE, NowPlayingCard22::class.java, 0.5f, 0.5f),
    BAR("4×1", WidgetShape.BAR, NowPlayingWidget::class.java, 1f, 0.22f),
    SIDE("4×2", WidgetShape.SIDE, NowPlayingCard42::class.java, 1f, 0.5f),
    CARD("4×4", WidgetShape.CARD, NowPlayingCard::class.java, 0.9f, 0.9f);
}

@Composable
private fun SizeChip(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val look = LocalLook.current
    Box(modifier.height(36.dp).pressable(Press.BUTTON, onClick).background(if (on) look.accent else look.chip, SquircleShape)
        .testTag("widget_size:$label").semantics { selected = on }, contentAlignment = Alignment.Center) {
        BasicText(label, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on) androidx.compose.ui.graphics.Color.White else look.text))
    }
}

/**
 * The widget as the home screen would show it at [size], drawn by the widget's own code ([previewViews]) into a host
 * view as a launcher does.
 */
@Composable
private fun WidgetPicture(ctx: Context, size: PreviewSize, tick: Int) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), contentAlignment = Alignment.Center) {
        val w: Dp = minOf(maxWidth, 360.dp)
        key(size, tick) {
            AndroidView({ AppWidgetHostView(it) }, Modifier.size(w * size.wide, w * size.high).testTag("widget_picture"), update = { host ->
                host.removeAllViews()
                runCatching { previewViews(ctx, size.shape).let { host.addView(it.apply(ctx, host)) } }
            })
        }
    }
}

/**
 * The widget in [shape]'s look for the page's picture: the last song (shown paused), its cover, no buttons that do
 * anything; the cover-left look with a line of words in the lyric line's place.
 */
fun previewViews(c: Context, shape: WidgetShape, style: WidgetStyle = WidgetStyle.read(c)): RemoteViews {
    val w = WidgetSnapshot.read(NowPlayingWidget.prefs(c)).copy(playing = false)
    val art = NowPlayingWidget.cover(c, w)
    val look = WidgetLook.of(c, w, style)
    return when (shape) {
        WidgetShape.CARD -> CardLook.views(c, w, art, w.positionMs, w.durationMs, android.os.SystemClock.elapsedRealtime(), null, look = look)
        WidgetShape.SIDE -> CardLook.side(c, w, art, null, CardLook.LineNow(c.getString(R.string.widget_preview_line), c.getString(R.string.widget_preview_trans)),
            CardLook.lineFit(0, CardLyricSize.dp(c), true), 330, look = look)
        WidgetShape.SQUARE -> CardLook.square(c, w, art, null, look = look)
        WidgetShape.MINI -> CardLook.mini(c, w, art, null, look = look)
        WidgetShape.BAR -> CardLook.bar(c, w, art, null, look = look)
    }
}
