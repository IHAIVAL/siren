package com.oneuibook.siren.next.playlist

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * A photo the user picked made into a shared playlist's cover (b83 item 9; 3.3.0 E7: the square chosen on the edit
 * screen, [read] and [cut], where it was its centre square), at most [MAX_PX] a side,
 * as a JPEG in the app's own folder (a copy: the photo itself may go away, and no permission to read it later is kept).
 * The same way the phone albums' own covers are made (LocalLibrary.setCover).
 */
object CoverImage {
    const val MAX_PX = 1024
    const val QUALITY = 90
    /** One photo after another, off the main thread. */
    val io: Executor = Executors.newSingleThreadExecutor()

    /** The centre square of a [w]×[h] picture: left, top, side. */
    fun centreSquare(w: Int, h: Int): IntArray {
        val side = minOf(w, h)
        return intArrayOf((w - side) / 2, (h - side) / 2, side)
    }

    /**
     * How much a [w]×[h] photo can be thinned while it is read (a power of two), so its short side still has [max]
     * pixels or more: a 12-megapixel photo is not read whole.
     */
    fun sampleSize(w: Int, h: Int, max: Int = MAX_PX): Int {
        var s = 1
        while (minOf(w, h) / (s * 2) >= max) s *= 2
        return s
    }

    /** [b]'s centre square, scaled down to [max] a side when bigger. */
    fun square(b: Bitmap, max: Int = MAX_PX): Bitmap {
        val (l, t, side) = centreSquare(b.width, b.height).let { Triple(it[0], it[1], it[2]) }
        val sq = if (l == 0 && t == 0 && side == b.width && side == b.height) b else Bitmap.createBitmap(b, l, t, side, side)
        return if (side <= max) sq else Bitmap.createScaledBitmap(sq, max, max, true)
    }

    /** [b] as a JPEG at [out]: written beside it first, then swapped in (no half file is ever read). */
    fun write(b: Bitmap, out: File): Boolean = runCatching {
        out.parentFile?.mkdirs()
        val tmp = File(out.parentFile, out.name + ".tmp")
        FileOutputStream(tmp).use { if (!b.compress(Bitmap.CompressFormat.JPEG, QUALITY, it)) return@runCatching false }
        if (!tmp.renameTo(out)) { tmp.copyTo(out, overwrite = true); tmp.delete() }
        true
    }.getOrDefault(false)

    /**
     * 3.3.0 E7 (docs/COVER_EDIT_PLAN.md 6 E7): the picked [image] read upright for the edit screen, its long side kept at
     * [com.oneuibook.siren.next.art.MyCoverGate.SRC_LONG] or more (thinned by powers of two); null: not a picture here.
     */
    fun read(cr: ContentResolver, image: Uri): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr, image)) { dec, info, _ ->
            dec.setTargetSampleSize(com.oneuibook.siren.next.art.MyCoverGate.sample(info.size.width, info.size.height))
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }.getOrNull()

    /** [b]'s square [box] (as the edit screen gave it), at most [max] a side. */
    fun cut(b: Bitmap, box: com.oneuibook.siren.next.art.CropBox, max: Int = MAX_PX): Bitmap {
        val r = box.px(b.width, b.height)
        val side = minOf(r[2], r[3])
        val sq = Bitmap.createBitmap(b, r[0], r[1], side, side)
        return if (side <= max) sq else Bitmap.createScaledBitmap(sq, max, max, true)
    }
}
