package com.oneuibook.siren.next.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Size
import java.io.File

/**
 * On-device artwork (old Img.localArt). A key is "file://…?v=…" = a cover the user picked, or
 * "file://…/netart/…" = a music server album's picture, or
 * "content://…albums/ID#song=URI" = the album's MediaStore thumbnail (one decode per album), else that song's embedded
 * picture; a plain content URI = a song.
 */
object LocalArt {
    /**
     * The sample cover in the app itself (res/drawable-nodpi/preview_cover, drawn for Siren, no album's), for the settings'
     * player preview while no song has been played (docs/START_DESIGN_PLAN.md 3). Its v goes up with the picture: the
     * mirror sheet on the disk is kept under this key.
     */
    const val SAMPLE = "file://sample/preview_cover?v=1"

    fun isLocal(key: String?): Boolean = key != null && (key.startsWith("content://") || key.startsWith("file://"))

    /**
     * Where the user's cover for an album is kept: plain albums "<id>.jpg", merged disc albums a hash of their key (old
     * LocalMusic.coverFile).
     */
    fun coverFile(filesDir: File, albumKey: String): File {
        val name = if (albumKey.startsWith("lalbum:")) albumKey.substring(7) + ".jpg"
            else "x_" + Integer.toHexString(albumKey.hashCode()) + "_" + albumKey.length + ".jpg"
        return File(File(filesDir, "covers"), name)
    }

    /**
     * Makes a music server album's picture file that is not there yet (fetched from the server); false when it could not
     * be had. Set by the app ([com.oneuibook.siren.next.net.NetMusic]).
     */
    @Volatile var netMissing: ((File) -> Boolean)? = null

    /** The picture of [key], at most about [px] a side (old: 640); null when there is none. Not the main thread. */
    fun load(c: Context, key: String, px: Int = 640,
             /** 3.7.2: the folder a file key must be in (Apple's moving covers' first pictures); the user's covers' by default. */
             within: File = File(c.filesDir, "covers")): Bitmap? = runCatching {
        if (key == SAMPLE) return@runCatching BitmapFactory.decodeResource(c.resources, com.oneuibook.siren.next.R.drawable.preview_cover)
        if (key.startsWith("file://")) {
            // (only the covers this app keeps: nothing else is read by a file key)
            val path = key.substring(7).substringBefore('?')
            val f = File(path)
            // (or a music server album's picture, made from the server the first time it is asked for: plan 5.2)
            val net = com.oneuibook.siren.next.net.NetArt.owns(c.filesDir, f)
            if (!net && f.parentFile?.canonicalPath != within.canonicalPath) return@runCatching null
            if (net && !f.exists() && netMissing?.invoke(f) != true) return@runCatching null
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, o)
            var s = 1
            while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= px) s *= 2
            return@runCatching BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
        }
        if (!key.startsWith("content://media/")) return@runCatching null
        val h = key.indexOf("#song=")
        val main = if (h >= 0) key.substring(0, h) else key
        val song = if (h >= 0) key.substring(h + 6) else null
        val sz = Size(px, px)
        runCatching { c.contentResolver.loadThumbnail(Uri.parse(main), sz, null) }.getOrNull()
            ?: song?.takeIf { it.startsWith("content://media/") }?.let { c.contentResolver.loadThumbnail(Uri.parse(it), sz, null) }
    }.getOrNull()
}
