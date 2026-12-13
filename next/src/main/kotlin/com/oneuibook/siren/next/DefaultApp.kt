package com.oneuibook.siren.next

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Siren as the phone's music app (12-12 item 4, upstream Prism's manifest filters + MainActivity.handleIntent, MIT):
 * the manifest names it a music app (APP_MUSIC, MUSIC_PLAYER), an audio file opened from another app plays here as 내 기기
 * 음악, and a voice or assistant "play …" (MEDIA_PLAY_FROM_SEARCH) opens the search with what was said.
 */
object DefaultApp {
    const val PLAY_FROM_SEARCH = "android.media.action.MEDIA_PLAY_FROM_SEARCH"

    /** What an intent from outside asks. */
    sealed interface Ask {
        /** Play this audio file. */
        data class PlayFile(val uri: Uri) : Ask
        /** Search for [query] (empty: just open the app). */
        data class Search(val query: String) : Ask
    }

    /** [action], [data], [query] (SearchManager.QUERY) read as an [Ask], or null when it is none (a launch, the sign-in return). */
    fun ask(action: String?, data: Uri?, query: String?): Ask? = when {
        action == Intent.ACTION_VIEW && data != null && (data.scheme == "content" || data.scheme == "file") -> Ask.PlayFile(data)
        action == PLAY_FROM_SEARCH -> Ask.Search(query?.trim().orEmpty())
        else -> null
    }

    /** The player should open (a file was handed over and plays); the shell opens it and calls [opened]. */
    private val open = MutableStateFlow(false)
    val openPlayer: StateFlow<Boolean> = open
    fun opened() { open.value = false }

    /**
     * Plays the file [uri]: the library's own song when it is one (same uri, or MediaStore's audio id), else a song of
     * its own named by its tags or file name. Blocking reads on [SirenApp.io]; the player opens once it plays.
     */
    fun playFile(app: SirenApp, uri: Uri) {
        // (a document's grant can be kept; a plain one lasts while the app runs, enough to play it)
        runCatching { app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        app.io.execute {
            val song = runCatching { app.library.songs.firstOrNull { it.uri == uri.toString() || it.id == mediaId(uri) } }.getOrNull()
                ?: oneOff(app, uri)
            app.main.post {
                app.play.playLocal(listOf(song), 0, SOURCE_KEY, song.title)
                open.value = true
            }
        }
    }

    /** The source the player names for a file opened from outside. */
    const val SOURCE_KEY = "local:external"

    /** MediaStore's audio id in [uri] (content://media/…/audio/media/42), or −1. */
    fun mediaId(uri: Uri): Long =
        if (uri.scheme == "content" && uri.authority == "media" && uri.pathSegments.let { p -> p.size >= 2 && p[p.size - 2] == "media" && "audio" in p })
            uri.lastPathSegment?.toLongOrNull() ?: -1L else -1L

    /** A song for a file the library doesn't list: its tags when it has them, else its file name. */
    private fun oneOff(app: SirenApp, uri: Uri): com.oneuibook.siren.next.local.LocalSong {
        var title: String? = null; var artist: String? = null; var album: String? = null; var ms = 0L
        runCatching {
            val r = android.media.MediaMetadataRetriever()
            try {
                r.setDataSource(app, uri)
                title = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)
                artist = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST)
                album = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ms = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } finally { r.release() }
        }
        return song(uri, title?.takeIf { it.isNotBlank() } ?: fileName(app, uri), artist?.takeIf { it.isNotBlank() } ?: app.getString(R.string.source_local),
            album.orEmpty(), ms)
    }

    /** A file's song (no MediaStore row): a negative id of its own, so it is no library song's. */
    fun song(uri: Uri, title: String, artist: String, album: String, durationMs: Long) = com.oneuibook.siren.next.local.LocalSong(
        -1L - (uri.toString().hashCode().toLong() and 0x7fffffffL), uri.toString(), title, artist, album, 0, durationMs, 0, 0, 0, "")

    /** The file's display name without its extension ("Audio" when none). */
    fun fileName(c: Context, uri: Uri): String {
        var n = uri.lastPathSegment
        runCatching {
            c.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cur ->
                if (cur.moveToFirst()) cur.getString(0)?.takeIf { it.isNotEmpty() }?.let { n = it }
            }
        }
        return bare(n)
    }

    /** [name] without a path or an extension ("Audio" when nothing is left). */
    fun bare(name: String?): String {
        val n = name?.substringAfterLast('/').orEmpty()
        val dot = n.lastIndexOf('.')
        return (if (dot > 0) n.substring(0, dot) else n).ifEmpty { "Audio" }
    }
}
