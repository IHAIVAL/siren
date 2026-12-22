package com.oneuibook.siren.next.net

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream

/**
 * Album pictures of server songs (plan 5.2), kept on the phone in filesDir/netart/<server>/<album hash>.jpg: made the
 * first time the album is shown ([make]), then read from the phone only. The folder's own picture first, else the one
 * in the album's first song; at most 1200 a side, its centre square, JPEG 92 (as a picked cover,
 * [com.oneuibook.siren.next.local.LocalLibrary.setCover]).
 */
object NetArt {
    const val DIR = "netart"

    /** [albumKey]'s ("lalbumn:<server>:<hash>") picture key: a file key [com.oneuibook.siren.next.local.LocalArt] reads. */
    fun key(filesDir: File, albumKey: String): String = file(filesDir, albumKey)?.let { "file://" + it.absolutePath } ?: ""

    fun file(filesDir: File, albumKey: String): File? {
        if (!albumKey.startsWith(NetSongs.ALBUM_PREFIX)) return null
        val rest = albumKey.removePrefix(NetSongs.ALBUM_PREFIX)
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
    /** A folder picture bigger than this is not fetched. */
    const val MAX_IMAGE_BYTES = 24L * 1024 * 1024

    /**
     * Makes [out] from [src]: the folder picture read whole, else [embedded] (the song's own picture bytes). False when
     * there was no picture to be had.
     */
    fun make(out: File, fs: NetFs, src: NetSongs.AlbumArt, embedded: (NetFs, String) -> ByteArray?): Boolean {
        val bytes = src.cover?.let { p -> runCatching { readAll(fs, p) }.getOrNull() } ?: runCatching { embedded(fs, src.song) }.getOrNull() ?: return false
        val b = decode(bytes) ?: return false
        val side = minOf(b.width, b.height)
        val sq = Bitmap.createBitmap(b, (b.width - side) / 2, (b.height - side) / 2, side, side)
        val s = if (side > MAX_PX) Bitmap.createScaledBitmap(sq, MAX_PX, MAX_PX, true) else sq
        out.parentFile?.mkdirs()
        val tmp = File(out.parentFile, out.name + ".tmp")
        FileOutputStream(tmp).use { s.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        return tmp.renameTo(out)
    }

    /** A small file whole; null when it isn't there or bigger than [max]. */
    internal fun readAll(fs: NetFs, path: String, max: Long = MAX_IMAGE_BYTES): ByteArray? {
        val e = fs.stat(path) ?: return null
        if (e.size <= 0 || e.size > max) return null
        val b = ByteArray(e.size.toInt())
        var got = 0
        while (got < b.size) {
            val n = fs.read(path, got.toLong(), b, got, b.size - got)
            if (n <= 0) break
            got += n
        }
        return if (got == b.size) b else null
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
