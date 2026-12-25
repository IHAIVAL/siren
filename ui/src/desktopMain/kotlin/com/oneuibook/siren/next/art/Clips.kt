package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.playback.image
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

/** A clip's picture alone, its sound track left out, and its first picture: what the phone's does, with the PC's [MediaClips.engine]. */
object ClipStrip {
    const val STILL_MAX = 720

    /** Writes [src]'s first picture to [dst] as a JPEG, its long side at most [maxPx]; false when it could not. */
    fun firstPicture(src: File, dst: File, maxPx: Int = STILL_MAX): Boolean = runCatching {
        checkNotNull(MediaClips.engine).open(src).use { p ->
            check(p.next() >= 0)
            val k = minOf(1f, maxPx / maxOf(p.w, p.h).toFloat())
            p.image((p.w * k).toInt().coerceAtLeast(1), (p.h * k).toInt().coerceAtLeast(1)).use { i ->
                checkNotNull(i.encodeToData(EncodedImageFormat.JPEG, 88)).use { dst.writeBytes(it.bytes) }
            }
        }
    }.isSuccess

    /** Copies [src]'s video track into [dst]; its picture's size as shown (rotation applied), or null. */
    fun videoOnly(src: File, dst: File): IntArray? = runCatching { checkNotNull(MediaClips.engine).bare(src, dst).let { intArrayOf(it.w, it.h) } }.getOrNull()
}

/** Reads what a video file is (its video track), for [MyMotionGate]; null: no video track could be read. */
object ClipProbe {
    fun read(f: File): MyMotionGate.Probe? = runCatching { checkNotNull(MediaClips.engine).facts(f) }.getOrNull()?.let {
        val mime = when (it.kind) { "avc1", "avc3" -> "video/avc"; "hvc1", "hev1" -> "video/hevc"; else -> "video/" + it.kind }
        MyMotionGate.Probe(mime, it.w, it.h, it.ms, it.pictures, it.hdr)
    }
}
