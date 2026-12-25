package com.oneuibook.siren.next.ui

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.layout.Box
import com.oneuibook.siren.next.look.Stage
import com.oneuibook.siren.next.look.androidCanvas

/**
 * The player's stage (look/Stage: album background, the track's mirror sheet, the cover) in the pane the
 * canvas fills, the cover at [cover] (dp, in the pane's coordinates; read as it is drawn, so a cover on its way composes nothing). [statusInset] (dp): the status bar over the pane's
 * top. [phone]: a one-column player (old fullBleed). [mirror] fades the mirrors (the lyrics page keeps the cover alone).
 * [pour]: the phone's lyrics background, the cover page at [pourAt] blurred over the pane (old pourCover).
 */
@Composable
fun CoverStage(
    art: Art?, cover: () -> Box, statusInset: Float, phone: Boolean,
    modifier: Modifier = Modifier.fillMaxSize(), coverOnly: Boolean = false, mirror: Float = 1f,
    pour: Float = 0f, pourAt: Box? = null,
    /** [pourAt] is on its way from one place it rests in to another (look/Stage). */
    pourMoves: Boolean = false,
    /** The app's theme: the background is made for it (old fxState: Ui.dark). */
    dark: Boolean = true,
    /** The cover's corners, dp. */
    radius: Float = 0f,
    /** The cover's own strength: a Canvas clip over it takes its place (docs/CANVAS_PLAN.md 4.1); 1 without one. */
    coverK: Float = 1f,
    /** ≥ 0: the cover is on its way to the album side, or there: only its blur in its place (look/Stage). */
    left: Float = -1f,
    /**
     * How far the cover stands over its resting place, dp (PlayerLayout.coverLift): the whole stage is drawn as it rests, once,
     * and only moved, so the cover, its mirror and the mirror's melting are one piece.
     */
    lift: Float = 0f,
    /** What stands in the cover's place where it is wider than the cover (a song's own video, whole; look/Stage), read as it is drawn. */
    edges: () -> Box? = { null },
    /** With [coverOnly], a cover shown [shown] times this size is read from its halves (look/Halves). */
    halves: com.oneuibook.siren.next.look.Halves? = null, shown: () -> Float = { 1f },
) {
    var tick by remember { mutableIntStateOf(0) }
    val stage = remember { Stage { tick++ } }
    val pane = remember { RectF() }
    val box = remember { RectF() }
    val pourBox = remember { RectF() }
    val edgeBox = remember { RectF() }
    Canvas(if (coverOnly) modifier else modifier.graphicsLayer { translationY = -lift * density }) {
        tick
        val a = art ?: return@Canvas
        val d = density
        stage.coverRadius = radius * d
        // (to a 64th of a dp, so the resting place is the same number all the way and nothing is drawn again on it)
        val rest = cover().atRest(lift)
        box.set(rest.l * d, rest.t * d, rest.r * d, rest.b * d)
        drawIntoCanvas { cv ->
            val c = cv.androidCanvas
            if (coverOnly) { stage.drawCover(c, a.cover, box, 1f, halves, shown()); return@drawIntoCanvas }
            pane.set(0f, 0f, size.width, size.height)
            val at = pourAt?.let { pourBox.set(it.l * d, it.t * d, it.r * d, it.b * d); pourBox }
            stage.draw(c, a.cover, a.sheet, pane, box, d, statusInset * d, phone, mirrorK = mirror, pour = pour, pourAt = at, dark = dark, coverK = coverK, left = left,
                edges = edges()?.atRest(lift)?.let { edgeBox.set(it.l * d, it.t * d, it.r * d, it.b * d); edgeBox }, pourMoves = pourMoves)
        }
    }
}

/** This box where the stage rests, [lift] under where it stands ([CoverStage]). */
internal fun Box.atRest(lift: Float): Box = if (lift == 0f) this else Box(l, near(t + lift), r, near(b + lift))
private fun near(v: Float) = Math.round(v * 64f) / 64f

/** What the album side lies on (look/Stage.drawBed, old drawFlipBed): the cover's deep blur, darkened, over [modifier]'s box. */
@Composable
fun FlipBed(art: Art?, modifier: Modifier = Modifier.fillMaxSize(),
            /** 3.7.2: the player's own, made ready while the long press counts ([Stage.warmBed]), so the first frame has it. */
            stage: Stage = remember { Stage { } }) {
    val r = remember { RectF() }
    Canvas(modifier) {
        val a = art ?: return@Canvas
        r.set(0f, 0f, size.width, size.height)
        drawIntoCanvas { stage.drawBed(it.androidCanvas, a.cover, r) }
    }
}

/**
 * The plateau's ground inside the card (look/Stage.drawGround): the player's background and, on one column, the mirror,
 * as they lie at the card's place; [pane] and [cover] in dp from this canvas' corner, the cover's read as it is drawn.
 */
@Composable
fun StageGround(art: Art?, pane: Box, cover: () -> Box, phone: Boolean, mirror: Float, dark: Boolean, pour: Float = 0f, pourAt: Box? = null, edges: () -> Box? = { null }, pourMoves: Boolean = false,
                modifier: Modifier = Modifier.fillMaxSize()) {
    var tick by remember { mutableIntStateOf(0) }
    val stage = remember { Stage { tick++ } }
    val paneR = remember { RectF() }
    val box = remember { RectF() }
    val pourBox = remember { RectF() }
    val edgeBox = remember { RectF() }
    Canvas(modifier) {
        tick
        val a = art ?: return@Canvas
        val d = density
        paneR.set(pane.l * d, pane.t * d, pane.r * d, pane.b * d)
        cover().let { box.set(it.l * d, it.t * d, it.r * d, it.b * d) }
        val at = pourAt?.let { pourBox.set(it.l * d, it.t * d, it.r * d, it.b * d); pourBox }
        drawIntoCanvas { stage.drawGround(it.androidCanvas, a.cover, a.sheet, paneR, box, d, phone, mirror, dark, pour, at,
            edges()?.let { e -> edgeBox.set(e.l * d, e.t * d, e.r * d, e.b * d); edgeBox }, pourMoves) }
    }
}

/**
 * The album background alone (look/Stage.drawBack, old drawImmersiveBack) over the whole of [modifier]'s box: the page
 * under a two-column player, so the right half (lyrics, queue) sits on the same background as the left (old: the immersive
 * background spans the whole player, b30 "5대5").
 */
@Composable
fun StageBack(art: Art?, modifier: Modifier = Modifier.fillMaxSize(), dark: Boolean = true,
              /** b84 T1: the poured cover, as the cover's layer over this has it, while that layer fades. */
              pour: Float = 0f, pourAt: Box? = null, pourMoves: Boolean = false) {
    var tick by remember { mutableIntStateOf(0) }
    val stage = remember { Stage { tick++ } }
    val pane = remember { RectF() }
    val pourBox = remember { RectF() }
    Canvas(modifier) {
        tick
        val a = art ?: return@Canvas
        val d = density
        pane.set(0f, 0f, size.width, size.height)
        val at = pourAt?.let { pourBox.set(it.l * d, it.t * d, it.r * d, it.b * d); pourBox }
        drawIntoCanvas { stage.drawBack(it.androidCanvas, a.cover, pane, d, dark = dark, pour = if (at == null) 0f else pour, pourAt = at, pourMoves = pourMoves) }
    }
}

/**
 * 3.7.2 (docs/CANVAS_ROUND_PLAN.md 3, user 12-21 "움직이는 커버도 전용 미러 필요"): the player's stage of the song's own
 * [album] art, and over it, while an Apple moving cover shows ([k], the clip's strength), the stage of that clip's own art
 * [own] (made from its first picture), so the cover and its mirror change as one piece and no seam shows at the cover's
 * foot. The album's layer stays in place (its caches kept) and is skipped while [own] covers it whole.
 */
@Composable
fun CrossArt(album: Art?, own: Art?, k: Float, draw: @Composable (Art?) -> Unit) {
    val kk = if (own == null) 0f else k.coerceIn(0f, 1f)
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (kk >= 0.999f) 0f else 1f }) { draw(album) }
    if (own != null && kk > 0.001f) androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().graphicsLayer { alpha = kk }) { draw(own) }
}

/** 3.7.2: the art the stage stands on at clip strength [k]: the moving cover's own past half way, else the album's. */
fun stageArt(album: Art?, own: Art?, k: Float): Art? = if (own != null && k >= 0.5f) own else album
