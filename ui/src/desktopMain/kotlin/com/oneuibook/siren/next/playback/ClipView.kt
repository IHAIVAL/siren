package com.oneuibook.siren.next.playback

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorInfo
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import java.awt.EventQueue
import java.util.concurrent.atomic.AtomicReference

/**
 * What a clip is played onto: its picture now, and how large that stands on the screen. All but [post] by the window's thread.
 * A picture given to it is its own; the one before is let go at once, not when Java comes round to it, as each has megabytes.
 */
class ClipTarget {
    // (read where it is drawn and nowhere else: a new picture draws this again and measures or composes nothing)
    private var shown by mutableStateOf<Image?>(null)
    private val coming = AtomicReference<Image?>()
    private var closed = false

    /** In the screen's points; 0 before it stands anywhere. Read by the clip's own thread. */
    @Volatile var w = 0
        private set
    @Volatile var h = 0
        private set
    internal var updated: () -> Unit = {}

    val picture: Image? get() = shown

    internal fun sized(w: Int, h: Int) { this.w = w; this.h = h }

    /** Any thread: [p] is shown as soon as the window's thread is free. One that it was too busy for is never shown. */
    fun post(p: Image) {
        val missed = coming.getAndSet(p)
        if (missed != null) missed.close() else EventQueue.invokeLater { coming.getAndSet(null)?.let(::show) }
    }

    fun show(p: Image) {
        if (closed) { p.close(); return }
        val was = shown
        shown = p
        // (what still draws it holds it itself)
        was?.close()
        updated()
    }

    /** The picture, for another one to show. */
    fun take(): Image? = shown.also { shown = null }

    fun close() { closed = true; take()?.close() }

    internal fun draw(on: DrawScope) {
        val p = shown ?: return
        on.drawIntoCanvas {
            it.nativeCanvas.drawImageRect(p, Rect.makeWH(p.width.toFloat(), p.height.toFloat()), Rect.makeWH(on.size.width, on.size.height), SMOOTH, null, true)
        }
    }

    companion object {
        private val SMOOTH = FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE)
    }
}

/**
 * The one place a clip is drawn on the PC: [target]'s picture over all of its own size, nothing before there is one. [sizes]: its
 * pictures are made as large as they stand here; false: another view of the same [target] says how large.
 */
@Composable
fun ClipView(target: ClipTarget?, modifier: Modifier = Modifier, sizes: Boolean = true) {
    val size = remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(target, sizes, size.value) { if (sizes && size.value != IntSize.Zero) target?.sized(size.value.width, size.value.height) }
    Layout(modifier.onSizeChanged { size.value = it; if (sizes) target?.sized(it.width, it.height) }.drawBehind { target?.draw(this) }) { _, c ->
        // (as a phone's view: all it can have)
        layout(if (c.hasBoundedWidth) c.maxWidth else c.minWidth, if (c.hasBoundedHeight) c.maxHeight else c.minHeight) {}
    }
}

/** The picture at hand as Skia's own, [w] times [h]: drawn straight into its memory, nothing of it passes through Java's. */
internal fun ClipPictures.image(w: Int, h: Int): Image {
    val info = ImageInfo(ColorInfo(ColorType.BGRA_8888, ColorAlphaType.OPAQUE, ColorSpace.sRGB), w, h)
    return Data.makeUninitialized(w * h * 4).use {
        draw(it.writableData(), w * 4, w, h)
        Image.makeRaster(info, it, w * 4)
    }
}
