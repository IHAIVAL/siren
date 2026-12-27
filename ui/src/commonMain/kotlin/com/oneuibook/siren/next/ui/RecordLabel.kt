package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.oneuibook.siren.next.layout.Box
import com.oneuibook.siren.next.look.CoverForm
import com.oneuibook.siren.next.look.RecordLabelFace
import com.oneuibook.siren.next.look.androidCanvas
import kotlin.math.ceil

/**
 * The label of the record a [CoverStage] draws, over it: [cover] in a layer of its own, of which nothing but the angle changes as
 * [turns] turns it, so neither it nor the stage is drawn again. The layer is laid where the record is, too: [rest], the cover's box
 * where it rests (dp), as [stands] says and [lift] over it, the very numbers the stage was drawn by.
 */
@Composable
internal fun RecordLabel(cover: Bitmap, turns: Turntable, rest: () -> Box, stands: () -> StageNow, lift: () -> Float) {
    val face = remember { RecordLabelFace() }
    Canvas(Modifier.layout { m, room ->
        // (about as many dots as it has where it is largest; it is drawn as lines and one picture, sharp at any size)
        val side = if (!room.hasBoundedWidth || !room.hasBoundedHeight) SIDE else minOf(room.maxWidth, room.maxHeight) * CoverForm.LABEL * WIDE
        val px = (ceil(side / STEP) * STEP).toInt().coerceAtLeast(STEP)
        val p = m.measure(Constraints.fixed(px, px))
        layout(0, 0) { p.place(0, 0) }
    }.graphicsLayer {
        val n = stands(); val b = rest()
        val top = CoverForm.top(b.t, n.inset); val foot = CoverForm.foot(b.t, b.b, n.foot)
        val k = CoverForm.disc(b.w * n.wide, foot - top).coerceAtLeast(0f) * CoverForm.LABEL * density / (size.width * ROUND)
        scaleX = k; scaleY = k
        rotationZ = turns.angle
        translationX = b.cx * density - size.width / 2f
        translationY = ((top + foot) / 2f - lift()) * density - size.height / 2f
        alpha = if (n.left >= 0f) 0f else (n.look * n.coverK).coerceIn(0f, 1f)
        // (no picture of it is made to fade it, and no more than its own square is another as it turns)
        compositingStrategy = CompositingStrategy.ModulateAlpha
        clip = true
    }) {
        drawIntoCanvas { face.draw(it.androidCanvas, cover, size.width / 2f, size.height / 2f, size.width / 2f * ROUND, 0f, 1f, size.width) }
    }
}

/** The cover's place is at most about this much of the pane's shorter side. */
private const val WIDE = 0.9f
private const val STEP = 64
/** The label's width of its layer's, whose sides would cut into its edge. */
private const val ROUND = 0.98f
private const val SIDE = 512f
