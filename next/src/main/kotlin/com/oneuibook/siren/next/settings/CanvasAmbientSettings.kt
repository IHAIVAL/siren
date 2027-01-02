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
 * Settings > Spotify, under the Canvas group: the clip's ambient glow and how bright it is
 * ([CanvasLook]); one still glow from the clip's average colours (b84: it no longer follows the clip). Hidden while Canvas is off.
 */
@Composable
fun CanvasAmbientGroup(m: BrowseModel) {
    if (Looks.canvas == com.oneuibook.siren.next.art.CanvasStore.Mode.OFF) return
    Group(stringResource(R.string.canvas_ambient)) {
        val pct = CanvasLook.glowPct
        GroupRow(stringResource(R.string.canvas_ambient_strength), BIcon.APPEARANCE, "$pct%")
        val span = (CanvasLook.GLOW_MAX - CanvasLook.GLOW_MIN).toFloat()
        OneUiSlider((pct - CanvasLook.GLOW_MIN) / span, (span / CanvasLook.GLOW_STEP).toInt(), Modifier.padding(horizontal = 4.dp).testTag("canvas_glow"), name = stringResource(R.string.canvas_ambient_strength)) { t ->
            CanvasLook.setGlow(m.prefs, Math.round(CanvasLook.GLOW_MIN + t * span))
        }
    }
    Caption(stringResource(R.string.canvas_ambient_note))
}

