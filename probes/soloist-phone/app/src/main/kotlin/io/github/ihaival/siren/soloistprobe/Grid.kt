package io.github.ihaival.siren.soloistprobe

/**
 * How much of the sound sits on whole 24-bit steps, and on whole 16-bit steps: lossless music that nobody changed does,
 * music that was scaled, mixed or decoded from a lossy file does not. Counted in memory while it plays; no sound is kept.
 */
class Grid {
    var samples = 0L; private set
    var on24 = 0L; private set
    var on16 = 0L; private set
    var silent = 0L; private set
    /** Whole seconds, and those of them with 99.9 % on the 24-bit grid: joins between songs show up in a few seconds only. */
    var seconds = 0; private set
    var cleanSeconds = 0; private set
    private var inSecond = 0
    private var on24InSecond = 0

    fun add(b: FloatArray, n: Int, samplesPerSecond: Int) {
        for (i in 0 until n) {
            val v = b[i]
            val a = v * 8388608f // (a power of two: exact)
            samples++
            if (v == 0f) silent++
            if (a == Math.rint(a.toDouble()).toFloat()) {
                on24++
                on24InSecond++
                val c = v * 32768f
                if (c == Math.rint(c.toDouble()).toFloat()) on16++
            }
            if (++inSecond >= samplesPerSecond) {
                seconds++
                if (on24InSecond >= inSecond * 0.999) cleanSeconds++
                inSecond = 0
                on24InSecond = 0
            }
        }
    }

    private fun share(n: Long) = if (samples == 0L) "-" else "%.3f%%".format(100.0 * n / samples)
    override fun toString() = "24비트 격자 ${share(on24)}, 16비트 격자 ${share(on16)}, 무음 ${share(silent)}, 온전한 초 $cleanSeconds/$seconds"
}
