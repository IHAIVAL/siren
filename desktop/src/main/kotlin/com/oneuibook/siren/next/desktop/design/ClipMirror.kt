package com.oneuibook.siren.next.desktop.design

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.look.MirrorCanvas
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The mirror round a tall [clip] that fills a box of [w] times [h] (docs/PC_FEATURES_PLAN.md 6.1): the covers' own ([MirrorCanvas]), of
 * the clip's first picture as that box shows it. A cover is square, so the picture is pressed into a square for it; drawn over the box
 * it has its own shape again. A coarse one comes at once and the fine one after it, as a cover's; null: there is none yet.
 */
@Composable
internal fun rememberClipMirror(clip: Clip, w: Float, h: Float): MirrorCanvas.Sheet? {
    // (how much of the picture the box shows: a window being drawn larger does not ask for a new mirror with each point)
    val across = step(w / h / clip.shape)
    val down = step(clip.shape * h / w)
    return produceState<MirrorCanvas.Sheet?>(null, clip.file, clip.cut, across, down) {
        if (value != null) delay(SETTLED_MS)
        withContext(Dispatchers.Default) {
            val p = pressed(clip, across, down) ?: return@withContext
            if (value == null) value = MirrorCanvas.build(p, MirrorCanvas.QUICK_CELL)
            value = MirrorCanvas.build(p)
        }
    }.value
}

private fun step(part: Float) = (part.coerceIn(0.1f, 1f) * STEPS).roundToInt() / STEPS

/** The middle of [c]'s first picture, so much of it [across] and [down], as a square. */
internal fun pressed(c: Clip, across: Float, down: Float): Bitmap? = runCatching {
    val b = BitmapFactory.decodeFile(c.still?.path ?: return null) ?: return null
    val k = b.height / c.h.toFloat()
    val w = b.width * across
    val h = c.picH * k * down
    val top = (c.cut?.top ?: 0) * k + (c.picH * k - h) / 2f
    val part = Bitmap.createBitmap(b, ((b.width - w) / 2f).toInt(), top.toInt(), w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
    Bitmap.createScaledBitmap(part, MirrorCanvas.CELL, MirrorCanvas.CELL, true)
}.getOrNull()

private const val STEPS = 50f
private const val SETTLED_MS = 150L
