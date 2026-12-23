package android.graphics

import android.content.ContentResolver
import android.net.Uri
import java.io.File

/** Android's ImageDecoder over Skia, which turns a photo upright by its own note as Android does. */
class ImageDecoder private constructor() {
    class Source internal constructor(internal val bytes: () -> ByteArray)
    class Size internal constructor(val width: Int, val height: Int)
    class ImageInfo internal constructor(val size: Size)
    private var sample = 1
    var allocator: Int = 0
    fun setTargetSampleSize(n: Int) { sample = n.coerceAtLeast(1) }

    companion object {
        const val ALLOCATOR_SOFTWARE = 1
        fun createSource(f: File): Source = Source(f::readBytes)
        fun createSource(cr: ContentResolver, uri: Uri): Source = Source { cr.openInputStream(uri)!!.use { it.readBytes() } }
        fun decodeBitmap(s: Source, how: (ImageDecoder, ImageInfo, Source) -> Unit): Bitmap {
            val i = org.jetbrains.skia.Image.makeFromEncoded(s.bytes())
            val d = ImageDecoder(); how(d, ImageInfo(Size(i.width, i.height)), s)
            return Bitmap.of(i, (i.width / d.sample).coerceAtLeast(1), (i.height / d.sample).coerceAtLeast(1))
        }
    }
}
