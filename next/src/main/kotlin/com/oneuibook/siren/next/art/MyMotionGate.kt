package com.oneuibook.siren.next.art

/**
 * 3.2.0 C1, the user's own moving cover (docs/CUSTOM_MOTION_PLAN.md 2; user 12-19 "움직이는 커버-특정 규격 만족하면 셀프로
 * 코스텀 가능하게?"): which picked videos are taken. Pure: what the device read of the file ([Probe]) in, one line per rule
 * out ([Verdict]); the confirm sheet shows every line with the file's own value, and "넣기" only when all pass.
 *
 *  - two shapes: square 1:1 (within [SQUARE_TOL]), shown in the cover's own place; tall from 9:16 (within [TALL_TOL]) to
 *    just under square (3.3.0 E1, docs/COVER_EDIT_PLAN.md 2.5: was up to 3:4, a 4:5 video was refused), shown where a
 *    Canvas is. A wide (16:9) or taller than 9:16 one is not taken.
 *  - H.264 or HEVC, 8-bit SDR (an HLG / PQ video's colours come out washed in a TextureView), [MIN_MS]–[MAX_MS], at most
 *    [MAX_FPS], square [MIN_SIDE]–[MAX_SIDE] a side, tall [MIN_SIDE]–[MAX_SIDE] wide and at most [MAX_TALL_H] high,
 *    at most [MAX_BYTES] after its sound track is taken off, and its first picture read on this device ([Probe.plays]).
 */
object MyMotionGate {
    const val SQUARE_TOL = 0.03f
    /** Tall: width / height from 9:16 up to (not into) the square's tolerance. */
    const val TALL_MIN = 9f / 16f
    const val TALL_MAX = 1f - SQUARE_TOL
    const val TALL_TOL = 0.02f
    const val MIN_SIDE = 480
    const val MAX_SIDE = 1080
    const val MAX_TALL_H = 1920
    const val MIN_MS = 3_000L
    const val MAX_MS = 40_000L
    /** Up to this over [MAX_MS] still reads "40.0 s" and is taken. */
    const val MS_SLACK = 50L
    const val MAX_FPS = 60f
    /** The same as Apple's moving covers' cap (MotionStore.MAX_BYTES). */
    const val MAX_BYTES = MotionStore.MAX_BYTES
    /** The picked file is read up to this much; a larger one is refused before anything else. */
    const val MAX_READ = 100L * 1024 * 1024
    /** All of the user's moving covers together (the same as the liked songs' Canvas clips, CanvasStore.LIKED_CAP). */
    const val TOTAL_CAP = 1024L * 1024 * 1024
    val CODECS = setOf("video/avc", "video/hevc")

    enum class Shape(val key: String) {
        SQUARE("square"), TALL("tall");
        companion object { fun of(k: String?) = entries.firstOrNull { it.key == k } }
    }

    /**
     * What was read of a file: its video codec ([mime]), its picture's size as shown (rotation applied), length, number
     * of pictures, whether its colours are HDR, its bytes once the sound is off (-1: could not be made) and whether its
     * first picture could be read here.
     */
    data class Probe(
        val mime: String, val w: Int, val h: Int, val ms: Long, val frames: Int, val hdr: Boolean,
        val bytes: Long = -1L, val plays: Boolean = false,
    ) {
        val fps: Float get() = if (ms <= 0L) 0f else frames * 1000f / ms
    }

    enum class Rule { FORMAT, SHAPE, SIZE, LENGTH, FPS, COLOUR, BYTES, PLAYS }

    data class Line(val rule: Rule, val ok: Boolean)

    class Verdict(val shape: Shape?, val lines: List<Line>) {
        val ok: Boolean get() = shape != null && lines.all { it.ok }
        val failed: List<Rule> get() = lines.filter { !it.ok }.map { it.rule }
    }

    fun shapeOf(w: Int, h: Int): Shape? {
        if (w <= 0 || h <= 0) return null
        val r = w.toFloat() / h
        if (kotlin.math.abs(r - 1f) <= SQUARE_TOL) return Shape.SQUARE
        if (r >= TALL_MIN * (1f - TALL_TOL) && r < TALL_MAX) return Shape.TALL
        return null
    }

    fun sizeOk(shape: Shape?, w: Int, h: Int): Boolean = when (shape) {
        Shape.SQUARE -> minOf(w, h) >= MIN_SIDE && maxOf(w, h) <= MAX_SIDE
        Shape.TALL -> w in MIN_SIDE..MAX_SIDE && h <= MAX_TALL_H
        null -> minOf(w, h) >= MIN_SIDE && w <= MAX_SIDE && h <= MAX_TALL_H
    }

    fun check(p: Probe): Verdict {
        val shape = shapeOf(p.w, p.h)
        return Verdict(shape, listOf(
            Line(Rule.FORMAT, p.mime in CODECS),
            Line(Rule.SHAPE, shape != null),
            Line(Rule.SIZE, sizeOk(shape, p.w, p.h)),
            Line(Rule.LENGTH, p.ms >= MIN_MS && p.ms <= MAX_MS + MS_SLACK),
            Line(Rule.FPS, p.frames > 0 && p.fps <= MAX_FPS + 0.5f),
            Line(Rule.COLOUR, !p.hdr),
            Line(Rule.BYTES, p.bytes in 1..MAX_BYTES),
            Line(Rule.PLAYS, p.plays),
        ))
    }

    /** HEVC's 10-bit profiles (MediaCodecInfo.CodecProfileLevel), read as HDR here: one is never taken. */
    private val TEN_BIT_HEVC = setOf(2, 0x1000, 0x2000)
    /** MediaFormat.COLOR_TRANSFER_ST2084 (PQ) and COLOR_TRANSFER_HLG. */
    private val HDR_TRANSFER = setOf(6, 7)

    /** Whether a video track's colour transfer or HEVC profile says HDR / 10-bit (-1: not given). */
    fun hdr(mime: String, transfer: Int, profile: Int): Boolean =
        transfer in HDR_TRANSFER || (mime == "video/hevc" && profile in TEN_BIT_HEVC)
}
