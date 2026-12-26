package com.oneuibook.siren.next.local

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.oneuibook.siren.next.core.ffi.KeptFile
import java.io.File
import java.security.MessageDigest

/**
 * Song files another of the user's devices sent here, put among the phone's music for good (docs/SIREN_LINK_PLAN.md L4): in
 * Music/Siren/<artist>/<album>/ of the phone's shared storage, where every music app has them and they stay when Siren goes.
 * Not on the main thread.
 */
class KeptSongs(private val app: Context, private val library: PhoneLibrary) {
    /** Pictures of albums whose files have none in them, by the MediaStore id of one of their songs: given once the library has them. */
    private val pictures = HashMap<Long, ByteArray>()
    /** The folder a picture is here for already: one is enough for an album. */
    private var pictured: String? = null

    /** Bytes free where [keep] puts songs. */
    val room: Long get() = (app.getExternalFilesDir(null) ?: app.filesDir).usableSpace

    /** [song]'s file, copied; false: it could not be put there, and nothing of it is left. */
    fun keep(song: KeptFile): Boolean {
        val cr = app.contentResolver
        val folder = (listOf(ROOT) + song.folders).joinToString("/")
        val ext = song.name.substringAfterLast('.')
        val uri = cr.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, song.name)
            // (the system knows no type for some of them, and takes a file here only with one of sound)
            put(MediaStore.MediaColumns.MIME_TYPE, MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.takeIf { it.startsWith("audio/") } ?: "audio/x-$ext")
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }) ?: return false
        val ok = runCatching {
            cr.openOutputStream(uri, "w")!!.use { out -> File(song.file).inputStream().use { it.copyTo(out, 1 shl 18) } }
            // (the system reads its tags now)
            cr.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) == 1
        }.getOrDefault(false)
        if (!ok) { runCatching { cr.delete(uri, null, null) }; return false }
        runCatching { rest(song, uri, folder) }
        return true
    }

    /** What came with the file and is not in it. */
    private fun rest(song: KeptFile, uri: Uri, folder: String) {
        song.words?.let { w -> wordsOf(uri)?.let { it.parentFile?.mkdirs(); it.writeText(w) } }
        val art = song.art ?: return
        synchronized(pictures) { if (pictured == folder) return }
        val r = MediaMetadataRetriever()
        val own = try { r.setDataSource(app, uri); r.embeddedPicture != null } finally { r.release() }
        if (!own) synchronized(pictures) { pictures[ContentUris.parseId(uri)] = art; pictured = folder }
    }

    /** What was kept is to be among the library's songs. */
    fun read() = library.reload {
        val l = synchronized(pictures) { HashMap(pictures).also { pictures.clear(); pictured = null } }
        if (l.isEmpty()) return@reload
        val by = library.byId()
        for ((id, art) in l) by["local:$id"]?.albumKey?.let { library.giveCover(it, art) }
    }

    /** The words that came with the phone's song [id], a track's; null: none did. */
    fun words(id: String): String? = id.removePrefix("local:").toLongOrNull()?.let { n ->
        if (!File(app.filesDir, WORDS).isDirectory) return null
        runCatching { wordsOf(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, n))?.takeIf { it.isFile }?.readText() }.getOrNull()
    }

    /** Where the words of the song at [uri] are: by its place and size, since the system's number may be another song's one day. */
    private fun wordsOf(uri: Uri): File? = app.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DISPLAY_NAME,
        MediaStore.MediaColumns.SIZE), null, null, null)?.use { c ->
        if (!c.moveToFirst()) null
        else File(app.filesDir, WORDS + "/" + MessageDigest.getInstance("SHA-1").digest("${c.getString(0)}${c.getString(1)}|${c.getLong(2)}".toByteArray()).joinToString("") { "%02x".format(it) } + ".lrc")
    }

    companion object {
        const val ROOT = "Music/Siren"
        private const val WORDS = "kept_words"
    }
}
