package com.oneuibook.siren.next.desktop

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.layout.BarSpot
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.Classic
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.look.frosted
import com.oneuibook.siren.next.outputLabel
import com.oneuibook.siren.next.ui.PlateauActions
import com.oneuibook.siren.next.ui.Plateau
import com.oneuibook.siren.next.ui.PlayerAccent
import com.oneuibook.siren.next.ui.PlayerMotion
import dev.chrisbanes.haze.HazeState

/** Layout 3's row along the window's foot. */
internal object PlayRow {
    private val FORM = PlateauRows.Form(Classic.Form.LINE, PlateauRows.LINE_H)
    /** What it keeps of the window's foot, with the gaps under and over it. */
    const val ROOM = PlateauRows.LINE_H + 2f * PcLayout.GAP

    fun box(w: Float, h: Float) = LBox(PcLayout.GAP, h - PcLayout.GAP - PlateauRows.LINE_H, w - PcLayout.GAP, h - PcLayout.GAP)

    /** Where the player grows out of. */
    fun spot(w: Float, h: Float): BarSpot {
        val b = box(w, h)
        val rows = PlateauRows.of(b.w, 0f, FORM)
        return BarSpot(b, rows[PlateauRows.Part.COVER].box.offset(b.l, b.t), names = b.l + rows[PlateauRows.Part.TITLE].box.r)
    }

    /** The one Plateau as one row on the window's glass. [k]: 0 … 1 there. [lift] and [letGo]: a drag up opens the player with the finger, as on the music bar. */
    @Composable
    fun BoxScope.Row(app: PcApp, motion: PlayerMotion, w: Float, h: Float, back: HazeState, k: () -> Float, actions: PlateauActions, lift: (Float) -> Unit, letGo: (Float) -> Unit, open: () -> Unit) {
        val s by app.store.state.collectAsState()
        val look = LocalLook.current
        val b = box(w, h)
        val up by rememberUpdatedState(lift)
        val end by rememberUpdatedState(letGo)
        Box(Modifier.offset(b.l.dp, b.t.dp).requiredSize(b.w.dp, b.h.dp).graphicsLayer { alpha = k(); translationY = (1f - k()) * 24.dp.toPx() }.testTag(TAG)
            .frosted(back, SHAPE, look.dark, wash = rememberGlow(app))
            .pointerInput(Unit) {
                val v = VelocityTracker()
                var y = 0f
                detectVerticalDragGestures(onDragStart = { v.resetTracking(); y = 0f }, onDragEnd = { end(v.calculateVelocity().y / density) }, onDragCancel = { end(0f) }) { c, d ->
                    y += d
                    v.addPosition(c.uptimeMillis, Offset(0f, y))
                    up(d / density)
                }
            }) {
            Plateau(s, LBox(0f, 0f, b.w, b.h), 0f, FORM, outputLabel(app), actions, dark = look.dark, face = false, bare = false, onFoldTap = open, panel = motion.panel(),
                accent = PlayerAccent.animated(app.browse.app, true, look.dark, s.palette.corners.firstOrNull() ?: 0),
                cover = { m -> Art(s.track?.artUrl, m, RoundedCornerShape(12.dp), px = 320, rim = true) })
            CloseAccount(app.browse)
        }
    }

    const val TAG = "pc_play_row"
}
