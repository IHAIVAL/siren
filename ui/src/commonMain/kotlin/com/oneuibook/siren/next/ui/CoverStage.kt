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
import com.oneuibook.siren.next.look.CoverLook
import com.oneuibook.siren.next.look.Stage
import com.oneuibook.siren.next.look.androidCanvas
import com.oneuibook.siren.next.settings.Looks

/**
 * How the stage stands: read as it is drawn, so a movement composes nothing for it (docs/STUTTER_ROUND3_PLAN.md U1).
 * [inset] (dp): the status bar over the pane's top. [phone]: a one-column player (old fullBleed). [mirror] fades the mirrors
 * (the lyrics page keeps the cover alone). [pour]: the phone's lyrics background, the cover page at [pourAt] blurred over the
 * pane (old pourCover).
 */
data class StageNow(
    val inset: Float = 0f, val phone: Boolean = false, val mirror: Float = 1f,
    val pour: Float = 0f, val pourAt: Box? = null,
    /** [pourAt] is on its way from one place it rests in to another (look/Stage). */
    val pourMoves: Boolean = false,
    /** The cover's corners, dp. */
    val radius: Float = 0f,
    /** The cover's own strength: a Canvas clip over it takes its place (docs/CANVAS_PLAN.md 4.1); 1 without one. */
    val coverK: Float = 1f,
    /** ≥ 0: the cover is on its way to the album side, or there: only its blur in its place (look/Stage). */
    val left: Float = -1f,
    /**
     * How far the cover stands over its resting place, dp (PlayerLayout.coverLift): the whole stage is drawn as it rests, once,
     * and only moved, so the cover, its mirror and the mirror's melting are one piece.
     */
    val lift: Float = 0f,
    /** How much of the user's look ([com.oneuibook.siren.next.look.CoverLook]) the cover stands in; 0: the full cover, with [mirror]. */
    val look: Float = 0f,
    /** The share of the cover's height, from its foot up, that the lyrics' line has, and how many of its widths there is room for: a record and a frame stand in the rest. */
    val foot: Float = 0f, val wide: Float = 1f,
)

/**
 * The player's stage (look/Stage: album background, the track's mirror sheet, the cover) in the pane the
 * canvas fills, the cover at [cover] (dp, in the pane's coordinates) and standing as [at] says; both are read as it is drawn,
 * so a cover on its way composes nothing.
 */
@Composable
fun CoverStage(
    art: Art?, cover: () -> Box, at: () -> StageNow = { StageNow() },
    modifier: Modifier = Modifier.fillMaxSize(), coverOnly: Boolean = false,
    /** The app's theme: the background is made for it (old fxState: Ui.dark). */
    dark: Boolean = true,
    /** What stands in the cover's place where it is wider than the cover (a song's own video, a wide cover, whole; look/Stage), read as it is drawn. */
    edges: () -> Box? = { null },
    /** With [coverOnly], a cover shown [shown] times this size is read from its halves (look/Halves). */
    halves: com.oneuibook.siren.next.look.Halves? = null, shown: () -> Float = { 1f },
    rests: PaneRests = PaneRests.NONE,
    /** What turns a record's label here ([RecordLabel]); null: it is part of the picture, turned by [turn]. */
    turns: Turntable? = null, turn: () -> Float = { 0f },
) {
    var tick by remember { mutableIntStateOf(0) }
    val stage = remember { Stage { tick++ } }
    stage.rests = restsOf(rests)
    val pane = remember { RectF() }
    val box = remember { RectF() }
    val pourBox = remember { RectF() }
    val edgeBox = remember { RectF() }
    // (a stage only lifted is drawn once: neither how it stands nor where it rests is another then)
    val stands by live { at().copy(lift = 0f) }
    val lift by live { at().lift }
    // (to a 64th of a dp, so the resting place is the same number all the way and nothing is drawn again on it)
    val rest by live { cover().atRest(at().lift) }
    val restEdges by live { edges()?.atRest(at().lift) }
    Canvas(if (coverOnly) modifier else modifier.graphicsLayer { translationY = -lift * density }) {
        tick
        val a = art ?: return@Canvas
        val d = density
        val n = stands
        stage.coverRadius = n.radius * d
        val look = if (n.look > 0f) Looks.coverLook else CoverLook.FULL
        stage.look(look, n.look, if (look != CoverLook.LP) 0f else if (turns != null) Float.NaN else turn(), n.foot, n.wide)
        rest.let { box.set(it.l * d, it.t * d, it.r * d, it.b * d) }
        drawIntoCanvas { cv ->
            val c = cv.androidCanvas
            if (coverOnly) {
                val frame = restEdges
                if (frame != null && a.wide != null) stage.drawWider(c, a.wide, box, edgeBox.apply { set(frame.l * d, frame.t * d, frame.r * d, frame.b * d) }, 1f, halves, shown())
                else if (look == CoverLook.FULL) stage.drawCover(c, a.cover, box, 1f, halves, shown())
                else stage.drawAlone(c, a.cover, box, n.coverK, n.inset * d, d, halves, shown())
                return@drawIntoCanvas
            }
            pane.set(0f, 0f, size.width, size.height)
            val pourR = n.pourAt?.let { pourBox.set(it.l * d, it.t * d, it.r * d, it.b * d); pourBox }
            stage.draw(c, a.cover, a.sheet, pane, box, d, n.inset * d, n.phone, mirrorK = n.mirror, pour = n.pour, pourAt = pourR, dark = dark, coverK = n.coverK, left = n.left,
                edges = restEdges?.let { edgeBox.set(it.l * d, it.t * d, it.r * d, it.b * d); edgeBox }, pourMoves = n.pourMoves, wide = a.wide)
        }
    }
    if (turns != null && art != null && Looks.coverLook == CoverLook.LP) RecordLabel(art.cover, turns, { rest }, { stands }, { lift })
}

/**
 * The places a pane goes between while a finger or a spring moves it (look/Stage.rests), the narrowest first: their [boxes], dp,
 * and the room [beside] the cover, left and right, in the one of that number, as the panels are now.
 */
class PaneRests(val boxes: List<Box>, private val beside: (Int) -> Pair<Float, Float>) {
    internal fun px(density: Float): List<Stage.Rest> = boxes.mapIndexed { i, b -> Stage.Rest(b.w * density, b.h * density) { beside(i) } }
    companion object { val NONE = PaneRests(emptyList()) { 0f to 0f } }
}

@Composable
private fun restsOf(rests: PaneRests): List<Stage.Rest> {
    val d = androidx.compose.ui.platform.LocalDensity.current.density
    return remember(rests, d) { rests.px(d) }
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
 * as they lie at the card's place; [pane], [cover] and [at] in dp from this canvas' corner, read as it is drawn.
 */
@Composable
fun StageGround(art: Art?, pane: () -> Box, cover: () -> Box, dark: Boolean, edges: () -> Box? = { null }, modifier: Modifier = Modifier.fillMaxSize(),
                rests: PaneRests = PaneRests.NONE, at: () -> StageNow) {
    var tick by remember { mutableIntStateOf(0) }
    val stage = remember { Stage { tick++ } }
    stage.rests = restsOf(rests)
    val paneR = remember { RectF() }
    val box = remember { RectF() }
    val pourBox = remember { RectF() }
    val edgeBox = remember { RectF() }
    Canvas(modifier) {
        tick
        val a = art ?: return@Canvas
        val d = density
        val n = at()
        stage.look(if (n.look > 0f) Looks.coverLook else CoverLook.FULL, n.look)
        pane().let { paneR.set(it.l * d, it.t * d, it.r * d, it.b * d) }
        cover().let { box.set(it.l * d, it.t * d, it.r * d, it.b * d) }
        val pourR = n.pourAt?.let { pourBox.set(it.l * d, it.t * d, it.r * d, it.b * d); pourBox }
        drawIntoCanvas { stage.drawGround(it.androidCanvas, a.cover, a.sheet, paneR, box, d, n.phone, n.mirror, dark, n.pour, pourR,
            edges()?.let { e -> edgeBox.set(e.l * d, e.t * d, e.r * d, e.b * d); edgeBox }, n.pourMoves) }
    }
}

/**
 * The album background alone (look/Stage.drawBack, old drawImmersiveBack) over the whole of [modifier]'s box: the page
 * under a two-column player, so the right half (lyrics, queue) sits on the same background as the left (old: the immersive
 * background spans the whole player, b30 "5대5").
 */
@Composable
fun StageBack(art: Art?, modifier: Modifier = Modifier.fillMaxSize(), dark: Boolean = true, rests: PaneRests = PaneRests.NONE,
              /** b84 T1: the poured cover, as the cover's layer over this has it, while that layer fades; read as it is drawn. */
              at: () -> StageNow = { StageNow() }) {
    var tick by remember { mutableIntStateOf(0) }
    val stage = remember { Stage { tick++ } }
    stage.rests = restsOf(rests)
    val pane = remember { RectF() }
    val pourBox = remember { RectF() }
    val stands by live(at)
    Canvas(modifier) {
        tick
        val a = art ?: return@Canvas
        val d = density
        val n = stands
        pane.set(0f, 0f, size.width, size.height)
        val pourR = n.pourAt?.let { pourBox.set(it.l * d, it.t * d, it.r * d, it.b * d); pourBox }
        drawIntoCanvas { stage.drawBack(it.androidCanvas, a.cover, pane, d, dark = dark, pour = if (pourR == null) 0f else n.pour, pourAt = pourR, pourMoves = n.pourMoves) }
    }
}

/**
 * 3.7.2 (docs/CANVAS_ROUND_PLAN.md 3, user 12-21 "움직이는 커버도 전용 미러 필요"): the player's stage of the song's own
 * [album] art, and over it, while an Apple moving cover shows ([k], the clip's strength, read as it is drawn), the stage of that
 * clip's own art [own] (made from its first picture), so the cover and its mirror change as one piece and no seam shows at the
 * cover's foot. The album's layer stays in place (its caches kept) and is skipped while [own] covers it whole.
 */
@Composable
fun CrossArt(album: Art?, own: Art?, k: () -> Float, draw: @Composable (Art?) -> Unit) {
    val kk = { if (own == null) 0f else k().coerceIn(0f, 1f) }
    val over by live { kk() > 0.001f }
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (kk() >= 0.999f) 0f else 1f }) { draw(album) }
    if (own != null && over) androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().graphicsLayer { alpha = kk() }) { draw(own) }
}

/** 3.7.2: the art the stage stands on at clip strength [k]: the moving cover's own past half way, else the album's. */
fun stageArt(album: Art?, own: Art?, k: Float): Art? = if (own != null && k >= 0.5f) own else album
