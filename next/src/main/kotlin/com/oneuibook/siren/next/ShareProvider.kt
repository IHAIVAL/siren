package com.oneuibook.siren.next

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.oneuibook.siren.next.share.SongKind
import java.io.File
import java.io.FileNotFoundException

/**
 * Hands one picture or film Siren made (of lyrics or of a song) to the app the user shares it with (old ShareProvider, as it was),
 * and a copy of the user's own song file when they say so ([SONG], docs/SHARE_SOUND_PLAN.md 6). Not
 * exported: the other app reads it only through the one-time read grant on the share intent. Read-only, only plain file
 * names inside cache/share, nothing else of the app's files.
 */
class ShareProvider : ContentProvider() {
    companion object {
        private val NAME = Regex("^[A-Za-z0-9_-]{1,64}\\.(png|mp4|zip|" + SongKind.entries.joinToString("|") { it.ext } + ")$")

        /** The copy of a song file is called this here, whatever it is of; the name others see is kept in a file beside it, which is not handed out. */
        const val SONG = "audio"
        const val SONG_NAME = "$SONG.name"

        @JvmStatic fun authority(c: Context): String = c.packageName + ".share"

        @JvmStatic fun dir(c: Context): File = File(c.cacheDir, "share").apply { mkdirs() }

        @JvmStatic fun uriFor(c: Context, name: String): Uri =
            Uri.Builder().scheme("content").authority(authority(c)).appendPath(name).build()

        /** What a file of this [name] is. */
        fun typeOf(name: String): String = when (name.substringAfterLast('.')) { "zip" -> "application/zip"; "mp4" -> "video/mp4"; "png" -> "image/png"
            else -> SongKind.entries.firstOrNull { name.endsWith("." + it.ext) }?.mime ?: "application/octet-stream" }

        /** What [f] is called where it goes. */
        private fun shown(f: File): String = if (f.nameWithoutExtension != SONG) f.name else runCatching { File(f.parentFile, SONG_NAME).readText() }.getOrNull()?.ifBlank { null } ?: f.name

        /** The file for [uri], or null when it isn't one this provider serves (a plain name of a file in [dir]). */
        @JvmStatic
        fun fileFor(c: Context, uri: Uri): File? {
            val segs = uri.pathSegments
            if (segs.size != 1) return null
            val name = segs[0]
            if (!NAME.matches(name)) return null
            val d = dir(c).canonicalFile
            val f = File(d, name).canonicalFile
            return if (f.parentFile == d && f.isFile) f else null
        }
    }

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = typeOf(uri.lastPathSegment.orEmpty())

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("read-only")
        val f = fileFor(context ?: throw FileNotFoundException(), uri) ?: throw FileNotFoundException()
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        val f = fileFor(context ?: return null, uri) ?: return null
        val cols = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(cols, 1).apply { addRow(arrayOf<Any>(shown(f), f.length())) }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
