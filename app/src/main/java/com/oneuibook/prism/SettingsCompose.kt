package com.oneuibook.prism

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material.ripple.createRippleModifierNode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.text.BasicText

/**
 * The settings list in Compose (code modernization, user 2026-12-02: "compose로 바꿀 예정이잖아"). These draw exactly
 * what [Widgets.Group], its rows, [Settings.toggleRow] and [Widgets.caption] draw (same sizes, colours, typefaces and
 * One UI press), so a page moved over looks the same. Pages move one at a time; the About page is the first.
 * The icons and the One UI switch are the existing Views, hosted as they are.
 */
internal object SettingsCompose {
    /** The About page's content (was Settings.AboutPage.build()). */
    @JvmStatic fun about(m: MainActivity): ComposeView = ComposeView(m).apply { setContent { About(m) } }
}

private fun Int.c() = Color(this)

private fun style(sizeSp: Float, tf: Typeface, color: Int) = TextStyle(
    fontSize = sizeSp.sp, fontFamily = FontFamily(tf), color = color.c(),
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

/** [Ui.text]: one line, cut with an ellipsis. */
@Composable
private fun Line(text: String, sizeSp: Float, tf: Typeface, color: Int, modifier: Modifier = Modifier) =
    BasicText(text, modifier, style(sizeSp, tf, color), overflow = TextOverflow.Ellipsis, maxLines = 1)

/** [Widgets.Group]: an optional header and a rounded card that holds the rows. */
@Composable
internal fun SettingsGroup(header: String?, rows: @Composable ColumnScope.() -> Unit) {
    if (header != null) {
        Line(header, 13.5f, Ui.semibold, Ui.text2(),
            Modifier.fillMaxWidth().padding(start = 28.dp, top = 26.dp, end = 28.dp, bottom = 10.dp))
    } else {
        Spacer(Modifier.height(20.dp))
    }
    val shape = RoundedCornerShape(Ui.cardRadius().dp)
    val stroke = with(LocalDensity.current) { maxOf(1f, 0.6.dp.toPx()).toDp() }
    Column(
        Modifier.padding(horizontal = 18.dp).fillMaxWidth()
            .clip(shape)
            .background(Ui.card().c(), shape)
            .border(stroke, (if (Ui.dark) 0x18FFFFFF else 0x0E000000).c(), shape)
            .padding(vertical = 4.dp),
        content = rows,
    )
}

/** The One UI press of [Ui.press]: 0.99 in 100 ms, back in 350 ms, with the same curves. */
@Composable
private fun pressScale(source: InteractionSource, scale: Float): Float {
    val down by source.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (down) scale else 1f,
        if (down) tween(100, easing = Easing { Ui.ONEUI_RECOIL_PRESS.getInterpolation(it) })
        else tween(350, easing = Easing { Ui.ONEUI_RECOIL_RELEASE.getInterpolation(it) }),
        label = "press",
    )
    return s
}

/** The row's ripple, like [Widgets.ripple]: bounded, in [Ui.pressed]. */
private object RowRipple : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        createRippleModifierNode(interactionSource, true, Dp.Unspecified, { Ui.pressed().c() }) {
            RippleAlpha(1f, 1f, 1f, 1f)
        }
    override fun hashCode() = 1
    override fun equals(other: Any?) = other === this
}

/**
 * A row of [Widgets.Group.row]. With a value and a click, the value sits under the title in the accent colour;
 * with a value and no click it sits at the right in grey. [trailing] is put at the end (a switch).
 */
@Composable
internal fun SettingsRow(
    icon: Int, title: String, value: String? = null, onClick: (() -> Unit)? = null,
    separatorAbove: Boolean = false, trailing: (@Composable () -> Unit)? = null,
) {
    if (separatorAbove && icon == 0) {
        val h = with(LocalDensity.current) { maxOf(1f, 0.5.dp.toPx()).toDp() }
        Box(Modifier.padding(horizontal = 22.dp).fillMaxWidth().height(h).background(Ui.separator().c()))
    }
    val source = remember { MutableInteractionSource() }
    val scale = if (onClick != null) pressScale(source, 0.99f) else 1f
    var m = Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
    if (onClick != null) m = m.clickable(source, RowRipple, onClick = onClick)
    Row(
        m.heightIn(min = 60.dp).padding(start = 20.dp, top = 6.dp, end = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != 0) {
            // One UI: a full circle in the item's own colour with a white icon
            Box(Modifier.padding(end = 12.dp).size(34.dp).background(Icons.settingsColor(icon).c(), CircleShape),
                contentAlignment = Alignment.Center) {
                AndroidView({ Icons.IconView(it, icon, 18f, -0x1) }, Modifier.size(20.dp))
            }
        }
        if (value != null && onClick != null) {
            Column(Modifier.weight(1f)) {
                Line(title, 16.5f, Ui.medium, Ui.text(), Modifier.fillMaxWidth())
                Line(value, 14f, Ui.regular, Ui.ACCENT, Modifier.fillMaxWidth().padding(top = 2.dp))
            }
        } else {
            Line(title, 16.5f, Ui.medium, Ui.text(), Modifier.weight(1f))
            if (value != null) Line(value, 15f, Ui.regular, Ui.text2(), Modifier.padding(start = 8.dp).widthIn(max = 180.dp))
        }
        trailing?.invoke()
    }
}

/** [Settings.toggleRow]: a row with the One UI switch, saved under [key]. */
@Composable
internal fun SettingsToggleRow(icon: Int, title: String, key: String, def: Boolean, after: Runnable? = null) {
    SettingsRow(icon, title) {
        AndroidView({ c: Context ->
            Widgets.Toggle(c, Settings.pref(c, key, def)).apply {
                change = java.util.function.Consumer { on ->
                    MainActivity.prefs(c).edit().putBoolean(key, on).apply()
                    after?.run()
                }
            }
        })
    }
}

/** [Widgets.caption]: grey note text under the groups. */
@Composable
internal fun SettingsCaption(text: String) =
    BasicText(text, Modifier.fillMaxWidth().padding(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 12.dp),
        style(13f, Ui.regular, Ui.text2()))

@Composable
private fun About(m: MainActivity) {
    Column(Modifier.fillMaxWidth()) {
        SettingsGroup(null) {
            SettingsRow(Icons.INFO, m.getString(R.string.version), MainActivity.VERSION)
            SettingsRow(Icons.NOTE, m.getString(R.string.music_service), "Spotify · " + m.getString(R.string.source_local))
            SettingsRow(Icons.LYRICS, m.getString(R.string.lyrics_source), "LRCLIB · NetEase · QQ · 벅스 · Kugou")
        }
        // updates from the GitHub releases
        SettingsGroup(m.getString(R.string.upd_group)) {
            var check by remember { mutableStateOf(MainActivity.VERSION) }
            SettingsRow(Icons.DOWNLOAD, m.getString(R.string.upd_check), check, onClick = {
                check = m.getString(R.string.loading)
                Updater.check { r, err ->
                    check = if (err != null) m.getString(R.string.upd_failed)
                    else if (r == null) m.getString(R.string.upd_latest)
                    else m.getString(R.string.upd_available, r.version)
                    if (r != null) Updater.offer(m, r)
                }
            })
            SettingsToggleRow(Icons.CLOCK, m.getString(R.string.upd_auto), Updater.PREF_AUTO, true)
        }
        if (FrameStats.enabled) {
            // debug builds: share where frames dropped since the last report (then a new recording starts)
            SettingsGroup(null) {
                SettingsRow(Icons.WAVE, m.getString(R.string.frame_report), FrameStats.summaryLine(), onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, FrameStats.report(true))
                    m.startActivity(Intent.createChooser(send, m.getString(R.string.frame_report)))
                })
            }
        }
        SettingsCaption(m.getString(R.string.about_note))
        SettingsCaption(m.getString(R.string.about_based_on))
    }
}
