package com.oneuibook.siren.next.desktop.shell

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.node.requireLayoutDirection
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import com.oneuibook.siren.next.desktop.design.Motion
import com.oneuibook.siren.next.desktop.design.Times
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.skia.Picture
import org.jetbrains.skia.PictureRecorder

/** The look something had before the last step, the pages or the left menu, while it goes over into the one it has now. */
internal class PageStep {
    var old by mutableStateOf<Picture?>(null)
        internal set
    /** How much of it there still is. */
    var much by mutableFloatStateOf(0f)
        internal set
    /** Where the sheet began when [old] was taken, px. */
    internal var at = 0
}

/**
 * The pages in a sheet whose edges go along with the panes beside it: they are laid out once, [wide] px, as they will stand, in the frame
 * in which a pane is told to move ([out], which of them are there, changes), and the sheet shows as much of them as there is of it. The
 * sheet begins at [now] in the window and will begin at [at]: what is in it stands where it will all the way. Their look from before goes
 * over into the new one in [Times.PAGE] ms: a picture of it, drawn by the graphics card like the rest ([step] has it, and only that
 * long). A width that changes without such a move, by a hand at an edge, is followed at once.
 */
internal fun Modifier.pageStep(step: PageStep, out: Any, wide: Int, at: Int = 0, now: () -> Int = { at }): Modifier = this then PageStepElement(step, out, wide, now) then Modifier.layout { m, c ->
    val p = m.measure(Constraints.fixed(wide, c.maxHeight))
    // (in a layer of its own: the pages are not drawn anew when only their sheet changes)
    layout(c.maxWidth, c.maxHeight) { p.placeWithLayer(at - now(), 0) }
}

private data class PageStepElement(val step: PageStep, val out: Any, val wide: Int, val at: () -> Int) : ModifierNodeElement<PageStepNode>() {
    override fun create() = PageStepNode(step, out, wide, at)
    override fun update(node: PageStepNode) = node.set(step, out, wide, at)
    override fun InspectorInfo.inspectableProperties() { name = "pageStep" }
}

private class PageStepNode(private var step: PageStep, private var out: Any, private var wide: Int, private var at: () -> Int) : Modifier.Node(), DrawModifierNode {
    private var layer: GraphicsLayer? = null
    private var going: Job? = null
    /** Where the sheet began in the last frame. */
    private var drawn = 0

    override fun onAttach() { layer = requireGraphicsContext().createGraphicsLayer() }

    override fun onDetach() {
        layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        layer = null
        drop()
    }

    // (the layer still has what the last frame showed: nothing of this one is laid out yet)
    fun set(step: PageStep, out: Any, wide: Int, at: () -> Int) {
        if (out != this.out && wide != this.wide && Motion.on) keep()
        this.step = step
        this.out = out
        this.wide = wide
        this.at = at
    }

    private fun keep() {
        val from = layer?.takeIf { it.size.width > 0 && it.size.height > 0 } ?: return
        // (one that is still going over is kept as it is in the middle of that)
        val now = picture(from.size) { both(from, drawn) }
        going?.cancel()
        step.old?.close()
        step.old = now
        step.at = drawn
        step.much = 1f
        going = coroutineScope.launch {
            animate(1f, 0f, animationSpec = tween(Times.PAGE)) { v, _ -> step.much = v }
            drop()
        }
    }

    private fun drop() {
        step.much = 0f
        step.old?.close()
        step.old = null
    }

    private fun picture(size: IntSize, draw: DrawScope.() -> Unit): Picture {
        val to = PictureRecorder()
        val canvas = to.beginRecording(org.jetbrains.skia.Rect.makeWH(size.width.toFloat(), size.height.toFloat())).asComposeCanvas()
        CanvasDrawScope().draw(requireDensity(), requireLayoutDirection(), canvas, size.toSize(), draw)
        return to.finishRecordingAsPicture().also { to.close() }
    }

    override fun ContentDrawScope.draw() {
        val to = layer ?: return drawContent()
        to.record(size = IntSize(maxOf(wide, size.width.toInt()), size.height.toInt())) { this@draw.drawContent() }
        drawn = at()
        both(to, drawn)
    }

    /** What the pages look like in [now], and over it what is left of the old, in its place: what is the same in both does not change at all meanwhile. [at]: where the sheet begins. */
    private fun DrawScope.both(now: GraphicsLayer, at: Int) {
        val was = step.old
        val a = step.much
        if (was == null || a <= 0f) { drawLayer(now); return }
        val all = Rect(0f, 0f, size.width, size.height)
        drawIntoCanvas { c ->
            c.saveLayer(all, Paint())
            c.saveLayer(all, Paint().apply { alpha = 1f - a })
            drawLayer(now)
            c.restore()
            c.saveLayer(all, Paint().apply { alpha = a; blendMode = BlendMode.Plus })
            c.translate((step.at - at).toFloat(), 0f)
            c.nativeCanvas.drawPicture(was)
            c.restore()
            c.restore()
        }
    }
}
