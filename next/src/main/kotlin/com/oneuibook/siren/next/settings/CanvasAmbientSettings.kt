package com.oneuibook.siren.next.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.GroupSeparator

/**
 * Settings > Spotify, under the Canvas group: the clip's ambient glow, how bright and how fast it follows the clip
 * ([CanvasLook]). Hidden while Canvas is off.
 */
@Composable
fun CanvasAmbientGroup(m: BrowseModel) {
    if (Looks.canvas == com.oneuibook.siren.next.art.CanvasStore.Mode.OFF) return
    Group(stringResource(R.string.canvas_ambient)) {
        val pct = CanvasLook.glowPct
        GroupRow(stringResource(R.string.canvas_ambient_strength), BIcon.APPEARANCE, "$pct%")
        val span = (CanvasLook.GLOW_MAX - CanvasLook.GLOW_MIN).toFloat()
        OneUiSlider((pct - CanvasLook.GLOW_MIN) / span, (span / CanvasLook.GLOW_STEP).toInt(), Modifier.padding(horizontal = 4.dp).testTag("canvas_glow")) { t ->
            CanvasLook.setGlow(m.prefs, Math.round(CanvasLook.GLOW_MIN + t * span))
        }
        GroupSeparator()
        val f = CanvasLook.follow
        GroupRow(stringResource(R.string.canvas_ambient_speed), BIcon.WAVE, followText(f))
        val last = CanvasLook.FADES.size - 1
        OneUiSlider(f / last.toFloat(), last, Modifier.padding(horizontal = 4.dp).testTag("canvas_follow")) { t ->
            CanvasLook.setFollow(m.prefs, Math.round(t * last))
        }
    }
    Caption(stringResource(R.string.canvas_ambient_note))
}

@Composable
private fun followText(i: Int): String = stringResource(when (i) {
    0 -> R.string.canvas_speed_slowest
    1 -> R.string.canvas_speed_slow
    2 -> R.string.canvas_speed_calm
    3 -> R.string.canvas_speed_normal
    else -> R.string.canvas_speed_fast
}) + " · " + stringResource(R.string.canvas_speed_s, "%.1f".format(java.util.Locale.ROOT, CanvasLook.FADES[i] / 1000f))
