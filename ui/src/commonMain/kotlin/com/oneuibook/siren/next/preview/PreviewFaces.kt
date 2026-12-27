package com.oneuibook.siren.next.preview

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.playback.VideoClip
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.share.ShareClip
import com.oneuibook.siren.next.state.Track
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a song of the feed looks like: its cover with the mirror, and what moves over it, once each is there. */
internal class PreviewFace(song: PreviewSong) {
    /** The song as the player would have it; null: nothing the player knows. */
    val track: Track? = Entry.fromItem(song.item.bigImage?.let { song.item.copy(image = it) } ?: song.item)?.toTrack()
    val image: String? = song.item.bigImage ?: song.item.image
    var art by mutableStateOf<Art?>(null)
    /** Its Canvas or moving cover, the very one the player shows. */
    var clip by mutableStateOf<Clip?>(null)
    /** Its own video, where the song is one and has no clip, and the picture that stands there until it comes. */
    var video by mutableStateOf<VideoClip?>(null)
    var still by mutableStateOf<Bitmap?>(null)
    /** Everything there is of it is there. */
    var whole by mutableStateOf(false)
    internal var job: Job? = null
}

/**
 * Makes the faces of the song on the screen and the next one (docs/PREVIEW_FEED_PLAN.md 2.4: no further ahead), as the player
 * makes a song's: a Canvas, then the moving cover, then the song's own video, by the settings the player goes by; a few that
 * were seen are kept. Main thread.
 */
internal class PreviewFaces(
    private val scope: CoroutineScope,
    private val art: (Track?, String?) -> Art?,
    private val clip: (Track) -> Clip?,
    private val video: (PreviewSong, Track, gone: () -> Unit) -> VideoClip?,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val kept = object : LinkedHashMap<String, PreviewFace>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PreviewFace>): Boolean = (size > KEEP).also { if (it) eldest.value.job?.cancel() }
    }

    fun of(s: PreviewSong): PreviewFace = kept.getOrPut(s.key) { PreviewFace(s) }

    /** Looks for what [s] shows, once. */
    fun ready(s: PreviewSong): Job {
        val f = of(s)
        f.job?.let { return it }
        return scope.launch {
            f.art = withContext(io) { runCatching { art(f.track, f.image) }.getOrNull() }
            val t = f.track
            if (t != null) {
                f.clip = withContext(io) { runCatching { clip(t) }.getOrNull() }
                if (f.clip == null) video(s, t) { f.video = null }?.let { v ->
                    f.still = withContext(io) { runCatching { v.picture() }.getOrNull() }
                    f.video = v
                }
            }
            f.whole = true
        }.also { f.job = it }
    }

    companion object {
        /** The one on the screen, those beside it, and two that were seen. */
        private const val KEEP = 5

        fun of(app: SirenApp, feed: PreviewFeed, scope: CoroutineScope) = PreviewFaces(scope, app.art::once, { ShareClip.of(app, it) },
            { s, t, gone -> app.videos.let { v -> if (v.has(t) && v.allowed) v.beside(t, { feed.whereIn(s) }, gone) else null } })
    }
}
