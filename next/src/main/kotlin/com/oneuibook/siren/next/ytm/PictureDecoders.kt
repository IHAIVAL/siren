package com.oneuibook.siren.next.ytm

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat

/** The phone's own decoders for a video's picture (docs/VIDEO_PLAN.md): what it shows without working hard. */
object PictureDecoders {
    /** A hardware decoder: its name, the largest picture it takes, and whether it keeps up with 1080p at 60 pictures a second. */
    class Hardware(val name: String, val width: Int, val height: Int, val full: Boolean)

    val h264: Hardware? by lazy { best(MediaFormat.MIMETYPE_VIDEO_AVC) }
    val vp9: Hardware? by lazy { best(MediaFormat.MIMETYPE_VIDEO_VP9) }

    private fun best(mime: String): Hardware? {
        val all = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos }.getOrNull().orEmpty()
        return all.filter { !it.isEncoder && it.isHardwareAccelerated }.mapNotNull { runCatching { read(it, mime) }.getOrNull() }
            .maxByOrNull { it.width.toLong() * it.height }
    }

    private fun read(info: MediaCodecInfo, mime: String): Hardware? {
        if (info.supportedTypes.none { it.equals(mime, true) }) return null
        val v = info.getCapabilitiesForType(mime).videoCapabilities ?: return null
        val w = v.supportedWidths.upper
        return Hardware(info.name, w, v.getSupportedHeightsFor(w).upper, v.areSizeAndRateSupported(1920, 1080, 60.0))
    }
}
