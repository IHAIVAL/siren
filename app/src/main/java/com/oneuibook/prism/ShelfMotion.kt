package com.oneuibook.prism

import android.content.Context
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.conflate
import kotlin.math.abs
import kotlin.math.exp

/**
 * Shelf motion (user 2026-12-02 directive "Album Shelf Motion", first Compose in Siren): with "titles under the
 * artwork" off, the album and playlist shelves are drawn in Compose with the titles on the covers, and the covers move
 * with the scroll: the one nearest the middle of the shelf is full size and the others a little smaller and lower (the
 * shelf bends), and while the shelf or the page scrolls the cards lean with the movement, settling flat when it stops.
 * A card opens its page growing out of the card ([MainActivity.openItemFrom]). Values are kept small and clamped
 * ([MAX_TILT_X] etc.), and with the system's animations off the cards stay flat and full size.
 *
 * With the setting on (the default) nothing changes: each page keeps its own View cards ([fill] returns false).
 */
object ShelfMotion {
    /** true (default): titles under the artwork, the pages' own View shelves; false: Compose shelves with the motion. */
    const val PREF = "shelf_titles_below"

    // (user 12-03 on the bending, leaning shelf, against a recording of the model player's shelves: "완전...다른
    // 애니메이션인데....?": there the cards stay flat and the same size, side by side, the titles on the covers, and only
    // slide with the finger and glide to a stop. The bend, the lean and the sinking are set to none; the code that would
    // apply them stays, so the directive's values can come back by these numbers alone.)
    const val MAX_SCALE = 1f
    const val MIN_SCALE = 1f
    const val MAX_TILT_X = 0f        // degrees, from the page's vertical scroll
    const val MAX_TILT_Y = 0f        // degrees, from the shelf's own scroll
    const val MAX_SINK_DP = 0f       // the cards away from the middle sit this much lower
    const val CAMERA_DP = 16f
    const val MIN_ALPHA = 1f
    /** Scroll speed (dp/s) at which the lean is full. */
    const val FULL_LEAN_DP_PER_S = 1600f
    /** Smoothing of the measured speed (1/s): higher follows the finger closer, lower settles softer. */
    const val SMOOTHING = 12f
    /** One position change bigger than this (dp) is a relayout (fold, rotation), not a scroll. */
    const val JUMP_DP = 160f

    @JvmStatic fun titlesBelow(c: Context): Boolean = Settings.pref(c, PREF, true)

    private val hosts = java.util.WeakHashMap<View, ComposeView>()

    /**
     * Shows [items] in the shelf whose View row is [rail] (inside its HorizontalScrollView), as Compose cards of
     * [sizePx], when the titles-under-artwork setting is off; returns false (and puts the View row back) when it is on,
     * for the caller to fill the row as before.
     */
    // (internal: Widgets.Item is package-private Java; the JVM name stays plain for the Java callers)
    @JvmStatic @JvmName("fill") internal fun fill(m: MainActivity, rail: LinearLayout, items: List<Widgets.Item>, sizePx: Int): Boolean {
        val scroller = rail.parent as? View ?: return false
        val parent = scroller.parent as? ViewGroup ?: return false
        if (titlesBelow(m) || items.isEmpty()) {
            clear(rail)
            return false
        }
        val cv = hosts[scroller] ?: ComposeView(m).also { v ->
            v.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            parent.addView(v, parent.indexOfChild(scroller) + 1,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            hosts[scroller] = v
        }
        rail.removeAllViews()
        scroller.visibility = View.GONE
        cv.visibility = View.VISIBLE
        val gapPx = (rail.tag as? Int ?: 8).let { Ui.dp(it.toFloat()) }
        val list = ArrayList(items)
        val dark = Ui.dark
        cv.setContent {
            Shelf(list, sizePx, gapPx, rail.paddingLeft, dark) { it, at -> m.openItemFrom(it, at) }
        }
        return true
    }

    /** The View row comes back in place of a Compose shelf (setting on, or the shelf emptied). */
    @JvmStatic fun clear(rail: LinearLayout) {
        val scroller = rail.parent as? View ?: return
        val cv = hosts.remove(scroller) ?: return
        (cv.parent as? ViewGroup)?.removeView(cv)
        scroller.visibility = View.VISIBLE
    }

    /** A Compose shelf stands in for [rail] (shown). */
    @JvmStatic fun showing(rail: LinearLayout): Boolean {
        val scroller = rail.parent as? View ?: return false
        return hosts[scroller]?.visibility == View.VISIBLE
    }

    // ------------------------------------------------------------------ motion state

    /** Scroll speeds shared by a shelf's cards (px/s, smoothed), fed by the shelf's and the page's scrolling. */
    @Stable
    internal class MotionState {
        var vx by mutableFloatStateOf(0f)
        var vy by mutableFloatStateOf(0f)
        var kick by mutableIntStateOf(0)
        var rawX = 0f
        var rawY = 0f

        fun push(dx: Float, dy: Float) {
            rawX += dx
            rawY += dy
            kick++
        }

        /** One frame of [dt] seconds: the movement since the last frame becomes speed; false once it is still. */
        fun step(dt: Float): Boolean {
            val ix = rawX / dt
            val iy = rawY / dt
            rawX = 0f
            rawY = 0f
            val k = 1f - exp(-dt * SMOOTHING)
            vx += (ix - vx) * k
            vy += (iy - vy) * k
            if (ix == 0f && iy == 0f && abs(vx) < 4f && abs(vy) < 4f) {
                vx = 0f
                vy = 0f
                return false
            }
            return true
        }
    }

    /** Per card, from its place in the shelf and the speeds; all clamped. */
    class CardPose(val scale: Float, val tiltX: Float, val tiltY: Float, val sinkPx: Float, val alpha: Float)

    /**
     * [centre] and [half] in px along the shelf (the card's middle, half the viewport); [vx], [vy] in px/s; [density]
     * px per dp. Exposed for the tests.
     */
    @JvmStatic fun pose(centre: Float, viewportCentre: Float, half: Float, vx: Float, vy: Float, density: Float,
                                 on: Boolean): CardPose {
        if (!on) return CardPose(1f, 0f, 0f, 0f, 1f)
        val signed = ((centre - viewportCentre) / half.coerceAtLeast(1f)).coerceIn(-1f, 1f)
        val n = abs(signed)
        val full = FULL_LEAN_DP_PER_S * density
        val leanX = (vx / full).coerceIn(-1f, 1f)
        val leanY = (vy / full).coerceIn(-1f, 1f)
        val scale = MAX_SCALE + (MIN_SCALE - MAX_SCALE) * n
        // (the shelf turns about the middle as it moves, more at its ends; flat once it stops)
        val tiltY = (-signed * abs(leanX) * MAX_TILT_Y - leanX * MAX_TILT_Y * 0.5f).coerceIn(-MAX_TILT_Y, MAX_TILT_Y)
        val tiltX = (leanY * MAX_TILT_X).coerceIn(-MAX_TILT_X, MAX_TILT_X)
        val sink = n * MAX_SINK_DP * density
        val alpha = 1f + (MIN_ALPHA - 1f) * n
        return CardPose(scale, tiltX, tiltY, sink, alpha)
    }

    // ------------------------------------------------------------------ Compose

    @Composable
    private fun Shelf(items: List<Widgets.Item>, sizePx: Int, gapPx: Int, padPx: Int, dark: Boolean,
                      open: (Widgets.Item, RectF) -> Unit) {
        val density = LocalDensity.current
        val size = with(density) { sizePx.toDp() }
        val gap = with(density) { gapPx.toDp() }
        val pad = with(density) { padPx.toDp() }
        val state = rememberLazyListState()
        val motion = remember { MotionState() }
        val on = remember { Motion.enabled() }
        val jumpPx = with(density) { JUMP_DP.dp.toPx() }
        // (the speeds die down over a few frames once nothing moves: no frame loop while the shelf is still)
        LaunchedEffect(motion) {
            snapshotFlow { motion.kick }.conflate().collect {
                var last = 0L
                while (true) {
                    val now = withFrameNanos { it }
                    val dt = if (last == 0L) 1f / 60f else ((now - last) / 1e9f).coerceIn(1f / 240f, 1f / 20f)
                    last = now
                    if (!motion.step(dt)) break
                }
            }
        }
        val scrolls = remember {
            object : NestedScrollConnection {
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (consumed.x != 0f) motion.push(consumed.x, 0f)
                    return Offset.Zero
                }
            }
        }
        var lastTop by remember { mutableFloatStateOf(Float.NaN) }
        Box(
            Modifier
                .fillMaxWidth()
                .nestedScroll(scrolls)
                .onGloballyPositioned { c ->
                    // (the page scrolling under the shelf: its place in the window moves)
                    val top = c.positionInWindow().y
                    val d = top - lastTop
                    if (!lastTop.isNaN() && d != 0f && abs(d) < jumpPx) motion.push(0f, d)
                    lastTop = top
                }
        ) {
            LazyRow(
                state = state,
                contentPadding = PaddingValues(start = pad, end = pad),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.Top,
            ) {
                itemsIndexed(items) { index, it ->
                    Card(it, size, dark, Modifier.graphicsLayer {
                        val info = state.layoutInfo
                        val item = info.visibleItemsInfo.firstOrNull { v -> v.index == index }
                        val vpStart = info.viewportStartOffset.toFloat()
                        val vpEnd = info.viewportEndOffset.toFloat()
                        val p = pose(
                            if (item == null) vpEnd else item.offset + item.size / 2f,
                            (vpStart + vpEnd) / 2f, (vpEnd - vpStart) / 2f,
                            motion.vx, motion.vy, density.density, on,
                        )
                        scaleX = p.scale
                        scaleY = p.scale
                        rotationX = p.tiltX
                        rotationY = p.tiltY
                        translationY = p.sinkPx
                        alpha = p.alpha
                        cameraDistance = CAMERA_DP * density.density
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.5f)
                    }, open)
                }
            }
        }
    }

    @Composable
    private fun Card(it: Widgets.Item, size: Dp, dark: Boolean, motion: Modifier, open: (Widgets.Item, RectF) -> Unit) {
        val circle = it.type == "artist" || it.type == "lartist"
        val press = remember { MutableInteractionSource() }
        val pressed by press.collectIsPressedAsState()
        val where = remember { arrayOfNulls<LayoutCoordinates>(1) }
        val art by produceState<ImageBitmap?>(Img.cached(it.image)?.asImageBitmap(), it.image) {
            if (value == null && it.image != null) Img.load(it.image) { b -> if (b != null) value = b.asImageBitmap() }
        }
        val shape = if (circle) CircleShape else RoundedCornerShape(16.dp)
        val title = it.title ?: ""
        val sub = it.subtitle ?: ""
        Column(
            motion
                .graphicsLayer {
                    // (a press sinks the card a little, as the View cards do)
                    val s = if (pressed) 0.95f else 1f
                    scaleX = s
                    scaleY = s
                }
                .width(size)
                .onGloballyPositioned { c -> where[0] = c }
                .semantics { contentDescription = title + if (sub.isEmpty()) "" else ", $sub" }
                .clickable(interactionSource = press, indication = null) {
                    val c = where[0]
                    val r = c?.takeIf { l -> l.isAttached }?.boundsInWindow()
                    open(it, if (r == null) RectF() else RectF(r.left, r.top, r.right, r.bottom))
                }
        ) {
            Box(Modifier.size(size).clip(shape).background(Color(Ui.chip()))) {
                art?.let { b -> Image(b, null, Modifier.size(size), contentScale = ContentScale.Crop) }
                if (!circle) {
                    Box(Modifier.size(size).background(Brush.verticalGradient(
                        0f to Color.Transparent, 0.5f to Color.Transparent, 0.75f to Color(0x59000000), 1f to Color(0xD9000000))))
                    Box(Modifier.size(size).border(0.7.dp, Color(if (dark) 0x1EFFFFFF else 0x12000000), shape))
                    val small = size < 130.dp
                    Column(Modifier.align(Alignment.BottomStart).padding(start = if (small) 8.dp else 11.dp,
                        end = if (small) 8.dp else 11.dp, bottom = if (small) 7.dp else 10.dp)) {
                        val shadow = Shadow(Color(0x66000000), Offset(0f, 1f), 6f)
                        BasicText(title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(
                            color = Color.White, fontSize = if (small) 12.sp else 13.5.sp,
                            fontFamily = FontFamily(Ui.bold), letterSpacing = (-0.01).sp, shadow = shadow))
                        if (sub.isNotEmpty()) BasicText(sub, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp), style = TextStyle(
                                color = Color(0xCCFFFFFF), fontSize = if (small) 10.5.sp else 11.5.sp,
                                fontFamily = FontFamily(Ui.medium), shadow = shadow))
                    }
                }
            }
            // (an artist keeps the round picture with the name under it, as on the View shelves)
            if (circle) BasicText(title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(size).padding(top = 8.dp), style = TextStyle(
                    color = Color(Ui.text()), fontSize = 13.5.sp, fontFamily = FontFamily(Ui.semibold),
                    textAlign = TextAlign.Center))
        }
    }
}
