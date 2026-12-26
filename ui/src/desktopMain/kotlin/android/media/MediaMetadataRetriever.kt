package android.media

import android.graphics.Bitmap
import com.oneuibook.siren.next.playback.ClipFacts
import com.oneuibook.siren.next.playback.ClipPictures
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.playback.image
import java.io.File

/** Reads a video's pictures one by one, as the phone's, with the PC's [MediaClips.engine]. Not for the screen's thread. */
class MediaMetadataRetriever {
    private var facts: ClipFacts? = null
    private var open: ClipPictures? = null
    /** The time of the picture at hand, and how far apart two are; -1: none. */
    private var at = -1L
    private var step = 0L

    fun setDataSource(path: String) {
        release()
        val e = MediaClips.engine ?: throw UnsupportedOperationException("no decoder here")
        facts = e.facts(File(path)).also { step = it.ms / it.pictures.coerceAtLeast(1) }
        open = e.open(File(path))
    }

    fun extractMetadata(key: Int): String? = facts?.let {
        when (key) {
            METADATA_KEY_DURATION -> "${it.ms}"
            METADATA_KEY_VIDEO_WIDTH -> "${it.w}"
            METADATA_KEY_VIDEO_HEIGHT -> "${it.h}"
            // (the size above is the turned video's)
            METADATA_KEY_VIDEO_ROTATION -> "0"
            else -> null
        }
    }

    /** The picture nearest to [us], [w] times [h]; asked for in their order, the clip is gone through once. */
    @Suppress("UNUSED_PARAMETER")
    fun getScaledFrameAtTime(us: Long, option: Int, w: Int, h: Int): Bitmap? = runCatching {
        val p = open ?: return null
        val wanted = us / 1000 - step / 2
        if (at < 0 || at - wanted > step || wanted - at > FAR_MS) { p.seek(us / 1000); at = -1 }
        while (at < 0 || at < wanted) {
            val n = p.next()
            // (past the last one: the one before was drawn already, so it is gone back to)
            if (n < 0) { at = -1; return null }
            at = n
        }
        p.image(w, h).use(Bitmap::of)
    }.getOrNull()

    fun release() {
        open?.close()
        open = null
        facts = null
        at = -1
    }

    companion object {
        const val METADATA_KEY_DURATION = 9
        const val METADATA_KEY_VIDEO_WIDTH = 18
        const val METADATA_KEY_VIDEO_HEIGHT = 19
        const val METADATA_KEY_VIDEO_ROTATION = 24
        const val OPTION_CLOSEST = 3
        private const val FAR_MS = 1000L
    }
}
