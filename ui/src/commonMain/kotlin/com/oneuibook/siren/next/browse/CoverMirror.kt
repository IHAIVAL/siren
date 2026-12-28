package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.LruCache
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.art.Art as SongArt
import com.oneuibook.siren.next.art.EdgeLine
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.look.MirrorCanvas
import com.oneuibook.siren.next.look.Moving
import com.oneuibook.siren.next.state.Palette
import com.oneuibook.siren.next.ui.CoverStage
import com.oneuibook.siren.next.ui.StageNow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

internal const val TAG_COVER_MIRROR = "cover_mirror"

/**
 * How far down a page a cover that fills its width starts, beside the tablet's column: under the status bar, where the player's
 * beside it does (user 12-28 "상단바 영역 들어가는것도 다르지"), with its mirror over it ([CoverMirror]). Nowhere else: there
 * it goes up to the very top (12-25).
 */
@Composable
internal fun coverLead(): Dp {
    val head = LocalPageHead.current
    return if (head.startNow == null) 0.dp else WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + head.room
}

/** The mirrors made last, each by the picture it is of: a page opened again has its at once. */
private object Mirrors {
    private val kept = LruCache<Bitmap, SongArt>(3)
    fun of(b: Bitmap): SongArt? = kept[b]
    /** Off the main thread. [quick]: at less detail, in a few ms ([MirrorCanvas.QUICK_CELL]). */
    fun make(b: Bitmap, quick: Boolean): SongArt = EdgeLine.without(b).let { c ->
        SongArt(c, Palette.DEFAULT, MirrorCanvas.build(c, if (quick) MirrorCanvas.QUICK_CELL else MirrorCanvas.CELL), whole = !quick).also { if (!quick) kept.put(b, it) }
    }
}

/**
 * The strip [h] high over a cover [w] wide and high that stands right under it: what the player has over its own, drawn by the
 * same stage (look/Stage), its ground made for a pane as wide in a window [win] high. [cover] null: nothing, the page's own colour.
 */
@Composable
internal fun CoverMirror(cover: Bitmap?, w: Dp, h: Dp, win: Float, modifier: Modifier = Modifier) {
    var art by remember(cover) { mutableStateOf(cover?.let(Mirrors::of)) }
    if (cover != null && art?.whole != true) LaunchedEffect(cover) {
        if (art == null) art = withContext(Dispatchers.Default) { Mirrors.make(cover, quick = true) }
        // (the fine one takes tens of ms of a core: not while a page is on its way)
        Moving.rest()
        art = withContext(Dispatchers.Default) { Mirrors.make(cover, quick = false) }
    }
    Box(modifier.clipToBounds().testTag(TAG_COVER_MIRROR).wrapContentSize(Alignment.TopStart, unbounded = true)) {
        val at = remember(w, h) { LBox(0f, h.value, w.value, h.value + w.value) }
        val now = remember(h) { StageNow(inset = h.value, phone = true, coverK = 0f) }
        if (art != null) CoverStage(art, { at }, { now }, Modifier.requiredSize(w, max(win, h.value).dp))
    }
}

/** What of [b] an artist's head [w] × [h] shows (its middle, from its top), as a square picture that wide, for its mirror: only its first rows are ever seen in one. */
internal fun topSquare(b: Bitmap, w: Float, h: Float): Bitmap {
    val s = max(w / b.width, h / b.height)
    val sw = (w / s).coerceAtMost(b.width.toFloat()); val sh = (h / s).coerceAtMost(b.height.toFloat())
    val x = ((b.width - sw) / 2f).toInt()
    val src = Rect(x, 0, x + sw.toInt().coerceAtLeast(1), sh.toInt().coerceAtLeast(1))
    val n = TOP_PX
    val out = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
    val c = Canvas(out); val p = Paint(Paint.FILTER_BITMAP_FLAG)
    c.drawBitmap(b, src, RectF(0f, 0f, n.toFloat(), n.toFloat()), p)
    if (h < w) c.drawBitmap(b, src, RectF(0f, 0f, n.toFloat(), n * h / w), p)
    return out
}
private const val TOP_PX = 640
