package android.graphics

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/*
 * The PC's stand-ins for the few android.graphics classes the shared drawing uses (the mirror, the stage, the glyphs), over
 * Skia, which both Android and Compose's desktop window draw with. Only what ui/src/commonMain calls is here, with
 * Android's names and rules, so that drawing stays one piece of code for the phone and the PC (ui/README.md).
 */

/** Android's Bitmap (always ARGB_8888): a picture in memory. */
class Bitmap private constructor(private var px: org.jetbrains.skia.Bitmap) {
    enum class Config { ARGB_8888 }
    enum class CompressFormat(internal val skia: EncodedImageFormat) { PNG(EncodedImageFormat.PNG), JPEG(EncodedImageFormat.JPEG) }

    val width: Int = px.width
    val height: Int = px.height
    val allocationByteCount: Int get() = width * height * 4
    val config: Config get() = Config.ARGB_8888
    var isRecycled: Boolean = false
        private set

    /** Pixels are let go when nobody holds the bitmap any more: a picture made from it may still be on screen. */
    fun recycle() { isRecycled = true }

    // The pixels as they were when last drawn, which nobody writes, and what Skia and Compose draw of them: they share them.
    private var still: org.jetbrains.skia.Bitmap? = null
    private var image: Image? = null
    private var shown: ImageBitmap? = null
    // (a Canvas on this bitmap writes into [px] at any time, so its pixels are copied for [still], not shared)
    private var canvasOn = false

    private fun still() = still ?: (if (canvasOn) copyOf(px) else px).apply { setImmutable() }.also { still = it }

    /** This bitmap's pixels as they are now, for drawing. */
    @Synchronized internal fun image(): Image = image ?: Image.makeFromBitmap(still()).also { image = it }

    /** The same for Compose. */
    @Synchronized internal fun shown(): ImageBitmap = shown ?: still().asComposeImageBitmap().also { shown = it }

    /** What is copied the first time it is drawn is copied now: a large picture is made ready so on the thread that made it, not on the window's. */
    fun prepareToDraw() { image() }

    /** Called before anything writes the pixels. */
    @Synchronized internal fun writing(): org.jetbrains.skia.Bitmap {
        still = null; image = null; shown = null
        if (px.isImmutable) px = copyOf(px)
        return px
    }

    /** The pixels for a [Canvas]: the same ones for good. */
    @Synchronized internal fun forCanvas(): org.jetbrains.skia.Bitmap { canvasOn = true; return writing() }

    // (what is drawn small is smoothed on the way by Skia itself)
    fun setHasMipMap(@Suppress("UNUSED_PARAMETER") on: Boolean) {}
    private var alpha = true
    /** Whether anything of it may be seen through, as whoever made it says. */
    fun hasAlpha(): Boolean = alpha
    fun setHasAlpha(on: Boolean) { alpha = on }

    /** [f] reads or writes the pixels where they lie in memory: blue, green, red and a fourth, so many bytes from one line to the next. */
    fun <T> memory(f: (at: Long, pitch: Int) -> T): T = checkNotNull(forCanvas().peekPixels()) { "no pixels" }.use { f(it.addr, it.rowBytes) }

    fun getPixel(x: Int, y: Int): Int {
        require(x in 0 until width && y in 0 until height) { "($x, $y) outside $width x $height" }
        return px.getColor(x, y)
    }

    fun setPixel(x: Int, y: Int, color: Int) = setPixels(intArrayOf(color), 0, 1, x, y, 1, 1)

    fun getPixels(pixels: IntArray, offset: Int, stride: Int, x: Int, y: Int, width: Int, height: Int) {
        if (width == 0 || height == 0) return
        require(x >= 0 && y >= 0 && x + width <= this.width && y + height <= this.height) { "outside the bitmap" }
        val bytes = checkNotNull(px.readPixels(argb(width, height), width * 4, x, y)) { "no pixels" }
        val ints = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer()
        for (row in 0 until height) ints.get(pixels, offset + row * stride, width)
    }

    fun setPixels(pixels: IntArray, offset: Int, stride: Int, x: Int, y: Int, width: Int, height: Int) {
        if (width == 0 || height == 0) return
        require(x >= 0 && y >= 0 && x + width <= this.width && y + height <= this.height) { "outside the bitmap" }
        val bytes = ByteArray(width * height * 4)
        val ints = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer()
        for (row in 0 until height) ints.put(pixels, offset + row * stride, width)
        val from = org.jetbrains.skia.Bitmap()
        from.installPixels(argb(width, height), bytes, width * 4)
        org.jetbrains.skia.Canvas(writing()).writePixels(from, x, y)
    }

    /** The same size and the same pixels. */
    fun sameAs(other: Bitmap?): Boolean {
        if (other == null || other.width != width || other.height != height) return false
        val a = IntArray(width * height); val b = IntArray(width * height)
        getPixels(a, 0, width, 0, 0, width, height)
        other.getPixels(b, 0, width, 0, 0, width, height)
        return a.contentEquals(b)
    }

    fun eraseColor(color: Int) { writing().erase(color) }

    fun copy(config: Config, mutable: Boolean): Bitmap = Bitmap(copyOf(px))

    fun compress(format: CompressFormat, quality: Int, stream: OutputStream): Boolean {
        val data = image().encodeToData(format.skia, quality) ?: return false
        stream.write(data.bytes)
        return true
    }

    companion object {
        private fun argb(w: Int, h: Int) = ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL, ColorSpace.sRGB)
        private fun premul(w: Int, h: Int) = ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.PREMUL, ColorSpace.sRGB)

        private fun copyOf(b: org.jetbrains.skia.Bitmap): org.jetbrains.skia.Bitmap {
            val out = org.jetbrains.skia.Bitmap()
            check(out.allocPixels(premul(b.width, b.height))) { "no memory for ${b.width} x ${b.height}" }
            check(org.jetbrains.skia.Canvas(out).writePixels(b, 0, 0)) { "no pixels" }
            return out
        }

        /** [b]'s pixels, copied, as a bitmap (Compose's pictures and decoded files). */
        internal fun of(b: org.jetbrains.skia.Bitmap): Bitmap = Bitmap(copyOf(b))

        internal fun of(i: Image, w: Int = i.width, h: Int = i.height): Bitmap {
            val out = createBitmap(w, h, Config.ARGB_8888)
            org.jetbrains.skia.Canvas(out.px).drawImageRect(i, org.jetbrains.skia.Rect.makeWH(i.width.toFloat(), i.height.toFloat()),
                org.jetbrains.skia.Rect.makeWH(w.toFloat(), h.toFloat()), if (w == i.width && h == i.height) Canvas.NEAREST else Canvas.SHRINK, null, true)
            return out
        }

        @JvmStatic
        fun createBitmap(width: Int, height: Int, config: Config): Bitmap {
            require(width > 0 && height > 0) { "width and height must be > 0" }
            val b = org.jetbrains.skia.Bitmap()
            check(b.allocPixels(premul(width, height))) { "no memory for $width x $height" }
            b.erase(0)
            return Bitmap(b)
        }

        /** The part of [source] at ([x], [y]), [width] x [height]; the whole of it is [source] itself when nobody can change it. */
        @JvmStatic
        fun createBitmap(source: Bitmap, x: Int, y: Int, width: Int, height: Int): Bitmap {
            val px = IntArray(width * height)
            source.getPixels(px, 0, width, x, y, width, height)
            return createBitmap(px, width, height, Config.ARGB_8888)
        }

        @JvmStatic
        fun createBitmap(colors: IntArray, width: Int, height: Int, config: Config): Bitmap =
            createBitmap(width, height, config).also { it.setPixels(colors, 0, width, 0, 0, width, height) }

        @JvmStatic
        fun createScaledBitmap(src: Bitmap, dstWidth: Int, dstHeight: Int, filter: Boolean): Bitmap {
            if (src.width == dstWidth && src.height == dstHeight) return src
            val out = createBitmap(dstWidth, dstHeight, Config.ARGB_8888)
            org.jetbrains.skia.Canvas(out.px).drawImageRect(src.image(), org.jetbrains.skia.Rect.makeWH(src.width.toFloat(), src.height.toFloat()),
                org.jetbrains.skia.Rect.makeWH(dstWidth.toFloat(), dstHeight.toFloat()), if (filter) Canvas.LINEAR else Canvas.NEAREST, null, true)
            return out
        }
    }
}

/** Android's BitmapFactory: a file's or an answer's bytes as a [Bitmap] (PNG, JPEG, WebP, GIF's first frame), null when they are none. */
object BitmapFactory {
    class Options {
        @JvmField var inSampleSize: Int = 1
        @JvmField var inJustDecodeBounds: Boolean = false
        @JvmField var outWidth: Int = -1
        @JvmField var outHeight: Int = -1
    }

    @JvmStatic @JvmOverloads
    fun decodeByteArray(data: ByteArray, offset: Int, length: Int, opts: Options? = null): Bitmap? = runCatching {
        val bytes = if (offset == 0 && length == data.size) data else data.copyOfRange(offset, offset + length)
        val i = Image.makeFromEncoded(bytes)
        opts?.outWidth = i.width
        opts?.outHeight = i.height
        if (opts?.inJustDecodeBounds == true) return null
        val s = (opts?.inSampleSize ?: 1).coerceAtLeast(1)
        Bitmap.of(i, (i.width / s).coerceAtLeast(1), (i.height / s).coerceAtLeast(1))
    }.getOrNull()

    @JvmStatic @JvmOverloads
    fun decodeFile(path: String, opts: Options? = null): Bitmap? {
        val bytes = runCatching { java.io.File(path).readBytes() }.getOrNull() ?: return null
        return decodeByteArray(bytes, 0, bytes.size, opts)
    }

    @JvmStatic @JvmOverloads
    fun decodeStream(input: java.io.InputStream, outPadding: Rect? = null, opts: Options? = null): Bitmap? {
        val bytes = runCatching { input.readBytes() }.getOrNull() ?: return null
        return decodeByteArray(bytes, 0, bytes.size, opts)
    }
}
