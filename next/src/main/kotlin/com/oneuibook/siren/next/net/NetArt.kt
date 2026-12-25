package com.oneuibook.siren.next.net

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Album pictures of server songs (plan 5.2), kept on the phone in filesDir/netart/<server>/<album hash>.jpg: made the
 * first time the album is shown ([make]), then read from the phone only. The folder's own picture first, else the one
 * in the album's first song; at most 1200 a side, its centre square, JPEG 92 (as a picked cover,
 * [com.oneuibook.siren.next.local.PhoneLibrary.setCover]).
 */
object NetArt {
    const val DIR = "netart"
    private const val ALBUM_PREFIX = "lalbumn:"

    /** [albumKey]'s ("lalbumn:<server>:<hash>") picture key: a file key [com.oneuibook.siren.next.local.LocalArt] reads. */
    fun key(filesDir: File, albumKey: String): String = file(filesDir, albumKey)?.let { "file://" + it.absolutePath } ?: ""

    fun file(filesDir: File, albumKey: String): File? {
        if (!albumKey.startsWith(ALBUM_PREFIX)) return null
        val rest = albumKey.removePrefix(ALBUM_PREFIX)
        val server = rest.substringBefore(':')
        val hash = rest.substringAfter(':', "")
        if (!SAFE.matches(server) || !SAFE.matches(hash)) return null
        return File(File(File(filesDir, DIR), server), "$hash.jpg")
    }

    /** True when [f] is a picture file of this kind (inside filesDir/netart/<server>/). */
    fun owns(filesDir: File, f: File): Boolean = runCatching {
        f.parentFile?.parentFile?.canonicalPath == File(filesDir, DIR).canonicalPath && f.name.endsWith(".jpg")
    }.getOrDefault(false)

    private val SAFE = Regex("[0-9a-f]{8,16}")

    /** Largest side of a kept picture. */
    const val MAX_PX = 1200

    /**
     * Makes [out] from [bytes], a folder's picture or the one in a song; false when they are none. One at a time: two places
     * that show an album at once would write the same file, and Windows does not replace one that is being read.
     */
    @Synchronized fun make(out: File, bytes: ByteArray): Boolean {
        val b = decode(bytes) ?: return false
        val side = minOf(b.width, b.height)
        val sq = Bitmap.createBitmap(b, (b.width - side) / 2, (b.height - side) / 2, side, side)
        val s = if (side > MAX_PX) Bitmap.createScaledBitmap(sq, MAX_PX, MAX_PX, true) else sq
        out.parentFile?.mkdirs()
        val tmp = File(out.parentFile, out.name + ".tmp")
        FileOutputStream(tmp).use { s.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        // (made again over the one there: renameTo does not replace a file on Windows)
        return runCatching { Files.move(tmp.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING) }.isSuccess ||
            out.isFile.also { tmp.delete() }
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var s = 1
        while (minOf(o.outWidth, o.outHeight) / (s * 2) >= MAX_PX) s *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })
    }
}
