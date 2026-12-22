package android.media

import android.graphics.Bitmap

/** Reads a video's pictures on a phone. The PC reads none yet, so a clip is taken as one that could not be read. */
class MediaMetadataRetriever {
    fun setDataSource(@Suppress("UNUSED_PARAMETER") path: String): Unit = throw UnsupportedOperationException("no video on the PC yet")
    fun extractMetadata(@Suppress("UNUSED_PARAMETER") key: Int): String? = null
    @Suppress("UNUSED_PARAMETER")
    fun getScaledFrameAtTime(us: Long, option: Int, w: Int, h: Int): Bitmap? = null
    fun release() {}

    companion object {
        const val METADATA_KEY_DURATION = 9
        const val METADATA_KEY_VIDEO_WIDTH = 18
        const val METADATA_KEY_VIDEO_HEIGHT = 19
        const val METADATA_KEY_VIDEO_ROTATION = 24
        const val OPTION_CLOSEST = 3
    }
}
