package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.viewinterop.AndroidView
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.art.PreviewInk
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.look.Ambient
import com.oneuibook.siren.next.playback.ClipPlayer
import com.oneuibook.siren.next.playback.ClipPlayers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The Canvas clip on the player's stage (docs/CANVAS_PLAN.md 4): its player, how strongly it shows, its ambient glow and
 * the lyrics preview's ink over it. One per player; the stage draws the clip and the glow ([CanvasLayer]), the plateau's
 * card the glow alone ([drawAmbient]).
 *
 * [k] = [shown] (0 until the clip's first picture, then up over [SHOW_MS], P1) × [want] (the user's cover / clip
 * choice, over [SWITCH_MS]). The player screen multiplies it by what hides it (lyrics page, sheet, turn, swipe).
 */
class ClipShow(private val scope: CoroutineScope, private val players: ClipPlayers) {
    val shown = Animatable(0f)
    val want = Animatable(1f)
    val k: Float get() = shown.value * want.value

    /** The clip being played (null: none), and its glow now and the one it fades from. */
    var clip by mutableStateOf<Clip?>(null)
        private set
    var glow by mutableStateOf<Ambient.Glow?>(null)
        private set
    var glowWas by mutableStateOf<Ambient.Glow?>(null)
        private set
    val glowIn = Animatable(1f)
    /** V8: the lyrics preview dark over this clip (decided after one loop; null: not yet, white with its shadow). */
    var inkDark by mutableStateOf<Boolean?>(null)
        private set

    var view: TextureView? = null
    private var player: ClipPlayer? = null
    private var surface: Surface? = null
    private var texture: SurfaceTexture? = null
    private var playing = false
    private var lastCover = false
    private var lumRead: ((Double) -> Unit)? = null
    private var firstAt = 0L
    private val lums = ArrayList<Double>()
    /** For the tests: the clip's player is open now. */
    val open: Boolean get() = player != null

    /** What should play: [c] while [active] (the player open, the app in front, not saving power), playing with the song. */
    fun set(c: Clip?, active: Boolean, playing: Boolean, cover: Boolean, lumRead: ((Double) -> Unit)? = null) {
        this.lumRead = lumRead
        val f = if (active) c else null
        if (f?.file != clip?.file) {
            close()
            // (each clip gets a view of its own, empty until its first picture: never the last song's last frame)
            surface?.release(); surface = null; texture = null
            clip = f
            glow = null; glowWas = null; lums.clear()
            // (read over an earlier loop and kept with the clip: right from its first picture)
            inkDark = f?.lum?.let { PreviewInk.whiteOn(it) < PreviewInk.MIN_CONTRAST }
            scope.launch { shown.snapTo(0f) }
            scope.launch { want.snapTo(if (cover) 0f else 1f) }
            lastCover = cover
            openIfReady()
        } else if (cover != lastCover) {
            lastCover = cover
            pick(cover)
        }
        this.playing = playing
        player?.play(playing)
    }

    /** The user's choice for this song: its cover (true) or its clip, turned over [SWITCH_MS]. */
    private fun pick(cover: Boolean) {
        scope.launch { want.animateTo(if (cover) 0f else 1f, tween(SWITCH_MS, easing = LinearEasing)) }
    }

    fun surfaceReady(st: SurfaceTexture) {
        if (st === texture) return
        close()
        surface?.release()
        texture = st
        surface = Surface(st)
        openIfReady()
    }

    /** A view's surface went: its player stops (an old view's going leaves the new clip alone). */
    fun surfaceGone(st: SurfaceTexture) {
        if (st !== texture) return
        close()
        surface?.release(); surface = null; texture = null
    }

    /** The player screen left: everything let go. */
    fun dispose() {
        close()
        surface?.release(); surface = null; texture = null
    }

    private fun openIfReady() {
        val c = clip ?: return
        if (player != null || (players.needsSurface && surface == null)) return
        val p = players.make()
        player = p
        p.open(c.file, surface) {
            if (player !== p) return@open
            firstAt = android.os.SystemClock.elapsedRealtime()
            scope.launch { shown.animateTo(1f, tween(SHOW_MS, easing = LinearEasing)) }
        }
        p.play(playing)
    }

    fun close() {
        player?.release(); player = null
        scope.launch { shown.snapTo(0f) }
    }

    /**
     * Reads a tiny frame: the glow for [stage] (px, this canvas) with the clip at [fit], and, until the ink is decided,
     * the preview's place [preview] over it (px; null: no preview).
     */
    fun sample(stageW: Float, stageH: Float, fit: android.graphics.RectF, preview: android.graphics.RectF?) {
        val c = clip ?: return
        if (shown.targetValue <= 0f) return
        val fw = FRAME_W; val fh = (FRAME_W * c.h / c.w.toFloat()).toInt().coerceIn(4, 96)
        val b: Bitmap = players.frame(view, fw, fh) ?: return
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        val g = Ambient.make(px, b.width, b.height, stageW, stageH, fit.left, fit.top, fit.right, fit.bottom)
        glowWas = glow ?: g
        glow = g
        scope.launch { glowIn.snapTo(0f); glowIn.animateTo(1f, tween(Ambient.FADE_MS.toInt(), easing = LinearEasing)) }
        if (inkDark == null && preview != null) {
            PreviewInk.region(px, b.width, b.height, (preview.left - fit.left) / fit.width(), (preview.top - fit.top) / fit.height(),
                (preview.right - fit.left) / fit.width(), (preview.bottom - fit.top) / fit.height())?.let { lums += it }
            val loop = player?.durationMs ?: 0L
            if (loop > 0 && firstAt > 0 && android.os.SystemClock.elapsedRealtime() - firstAt >= loop && lums.isNotEmpty())
            {
                inkDark = PreviewInk.lightOver(lums)
                lumRead?.invoke(lums.average())
            }
        }
    }

    companion object {
        const val SHOW_MS = 400
        const val SWITCH_MS = 250
        const val FRAME_W = 18
    }
}

@Composable
fun rememberClipShow(players: ClipPlayers): ClipShow {
    val scope = rememberCoroutineScope()
    val s = remember(players) { ClipShow(scope, players) }
    DisposableEffect(s) { onDispose { s.dispose() } }
    return s
}

/**
 * The glow over [stage] (px, this canvas), [k] strong: the last glow fading into the new one. Also the plateau card's
 * ground while the clip shows (it stands in for the mirror there).
 */
fun DrawScope.drawAmbient(show: ClipShow, stage: android.graphics.RectF, k: Float) {
    if (k <= 0.004f) return
    val g = show.glow ?: return
    val was = show.glowWas
    val t = show.glowIn.value
    drawIntoCanvas { cv ->
        val c = cv.nativeCanvas
        if (was != null && was !== g && t < 1f) paintGlow(c, was, stage, k)
        paintGlow(c, g, stage, k * (if (was != null && was !== g) t else 1f))
    }
}

private val glowPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.DITHER_FLAG)
private val glowBitmaps = java.util.WeakHashMap<Ambient.Glow, Bitmap>()

private fun paintGlow(c: android.graphics.Canvas, g: Ambient.Glow, stage: android.graphics.RectF, a: Float) {
    if (a <= 0.004f) return
    val b = glowBitmaps.getOrPut(g) { Bitmap.createBitmap(g.px, g.w, g.h, Bitmap.Config.ARGB_8888) }
    glowPaint.alpha = (255f * a.coerceIn(0f, 1f)).toInt()
    c.drawBitmap(b, null, stage, glowPaint)
}

/**
 * The stage's Canvas layer: the glow over [stage] and the clip at [fit] (dp, this box's coordinates), [k] strong. The
 * clip is a TextureView in the stage's own box, so the pane's scale, the cover's fade, a song change's slide and the
 * two-column clip and melt apply to it as to the cover (a SurfaceView would float apart, 4.1).
 */
@Composable
fun CanvasLayer(show: ClipShow, stage: LBox, fit: LBox, k: Float, preview: LBox?) {
    val c = show.clip ?: return
    val stageR = remember { android.graphics.RectF() }
    Canvas(androidx.compose.ui.Modifier.place(stage)) {
        stageR.set(0f, 0f, size.width, size.height)
        drawAmbient(show, stageR, k)
    }
    // (drawn whole until its first picture, when it is still empty: a view never drawn gets no surface to play into)
    Box(Modifier.place(fit).graphicsLayer { alpha = if (show.shown.value < 0.001f) 1f else k.coerceIn(0f, 1f) }) {
      androidx.compose.runtime.key(c.file) {
        AndroidView(factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) = show.surfaceReady(st)
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { show.surfaceGone(st); return true }
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                }
                show.view = this
                // (a view made again after its surface went: the clip opens on the new one)
                surfaceTexture?.let { show.surfaceReady(it) }
            }
        }, modifier = Modifier.place(LBox(0f, 0f, fit.w, fit.h)), onRelease = { v -> if (show.view === v) show.view = null })
      }
    }
    // (the glow and the preview ink: a tiny frame every quarter second while the clip shows)
    val d = androidx.compose.ui.platform.LocalDensity.current.density
    val fitNow = androidx.compose.runtime.rememberUpdatedState(fit)
    val stageNow = androidx.compose.runtime.rememberUpdatedState(stage)
    val previewNow = androidx.compose.runtime.rememberUpdatedState(preview)
    LaunchedEffect(show, c) {
        val fr = android.graphics.RectF(); val pr = android.graphics.RectF()
        while (true) {
            val s = stageNow.value; val f = fitNow.value
            fr.set((f.l - s.l) * d, (f.t - s.t) * d, (f.r - s.l) * d, (f.b - s.t) * d)
            val p = previewNow.value?.let { pr.set((it.l - s.l) * d, (it.t - s.t) * d, (it.r - s.l) * d, (it.b - s.t) * d); pr }
            if (show.shown.targetValue > 0f) show.sample(s.w * d, s.h * d, fr, p)
            delay(Ambient.EVERY_MS)
        }
    }
}
