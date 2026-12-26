package com.oneuibook.siren.next.share

/**
 * What kind of file a song is, told from its first bytes: what it was called is not known for a music server's song, and
 * another app opens it by its name's end ([ext]).
 */
enum class SongKind(val ext: String, val mime: String) {
    FLAC("flac", "audio/flac"), MP3("mp3", "audio/mpeg"), M4A("m4a", "audio/mp4"), THREE_GP("3gp", "audio/3gpp"), AAC("aac", "audio/aac"),
    OGG("ogg", "audio/ogg"), OPUS("opus", "audio/ogg"), WAV("wav", "audio/wav"), AIFF("aiff", "audio/aiff"), WMA("wma", "audio/x-ms-wma"),
    DSF("dsf", "audio/x-dsf"), DFF("dff", "audio/x-dff"), APE("ape", "audio/x-ape"), WV("wv", "audio/x-wavpack"), MKA("mka", "audio/x-matroska"),
    AMR("amr", "audio/amr"), AC3("ac3", "audio/ac3"), MIDI("mid", "audio/midi");

    companion object {
        /** Enough of a file's beginning for its kind. */
        private const val HEAD = 4_096
        /** Empty bytes there may be before an MP3's or AAC's first frame. */
        private const val ROOM = 65_536

        /** The kind of the file whose bytes [read] gives (from, how many; fewer at its end); null: none of these. */
        fun of(read: (Long, Int) -> ByteArray): SongKind? {
            var at = 0L
            // (tags stand before a song of nearly any kind, a large picture in them: over them, however many)
            while (true) {
                val b = read(at, HEAD)
                if (b.has(0, "ID3") && b.size >= 10) {
                    var n = 0
                    for (i in 6..9) n = n shl 7 or (b[i].toInt() and 0x7f)
                    at += 10 + n + if (b[5].toInt() and 0x10 != 0) 10 else 0
                    continue
                }
                return named(b) ?: framed(if (at == 0L && b.size == HEAD) read(0, ROOM) else b, at > 0)
            }
        }

        private fun ByteArray.has(at: Int, s: String) = size >= at + s.length && s.indices.all { this[at + it] == s[it].code.toByte() }

        private fun named(b: ByteArray): SongKind? = when {
            b.has(0, "fLaC") -> FLAC
            b.has(0, "OggS") -> if (b.has(28, "OpusHead")) OPUS else OGG
            b.has(4, "ftyp") -> if (b.has(8, "3g")) THREE_GP else M4A
            (b.has(0, "RIFF") || b.has(0, "RF64")) && b.has(8, "WAVE") -> WAV
            b.has(0, "FORM") && (b.has(8, "AIFF") || b.has(8, "AIFC")) -> AIFF
            b.has(0, "\u0030\u0026\u00b2\u0075") -> WMA
            b.has(0, "DSD ") -> DSF
            b.has(0, "FRM8") -> DFF
            b.has(0, "MAC ") -> APE
            b.has(0, "wvpk") -> WV
            b.has(0, "\u001a\u0045\u00df\u00a3") -> MKA
            b.has(0, "#!AMR") -> AMR
            b.has(0, "\u000b\u0077") -> AC3
            b.has(0, "MThd") -> MIDI
            else -> null
        }

        /** An MP3 or an AAC stream: no name of its own, but frames that follow one another. After [tags] the first alone tells. */
        private fun framed(b: ByteArray, tags: Boolean): SongKind? {
            for (i in 0 until b.size - 7) {
                if (b[i].toInt() and 0xff != 0xff || b[i + 1].toInt() and 0xe0 != 0xe0) continue
                val (kind, n) = frame(b, i) ?: continue
                if (frame(b, i + n)?.first == kind || tags && i == 0) return kind
            }
            return null
        }

        /** What a frame at [i] is of and how long it is; null: there is none. */
        private fun frame(b: ByteArray, i: Int): Pair<SongKind, Int>? {
            if (i + 6 >= b.size || b[i].toInt() and 0xff != 0xff) return null
            val x = b[i + 1].toInt() and 0xff
            val y = b[i + 2].toInt() and 0xff
            if (x and 0xf6 == 0xf0) {
                val n = (b[i + 3].toInt() and 3 shl 11) or (b[i + 4].toInt() and 0xff shl 3) or (b[i + 5].toInt() and 0xff shr 5)
                return if (n > 7) AAC to n else null
            }
            // (layer III; its version: 3 is MPEG-1, 2 is 2, 0 is 2.5)
            val version = x shr 3 and 3
            if (x and 0xe0 != 0xe0 || version == 1 || x shr 1 and 3 != 1) return null
            val rate = (RATES.getOrNull(y shr 2 and 3) ?: return null) shr (if (version == 3) 0 else if (version == 2) 1 else 2)
            val bits = (if (version == 3) BITS else BITS_2).getOrNull(y shr 4) ?: return null
            if (bits == 0) return null
            return MP3 to (if (version == 3) 144 else 72) * bits * 1000 / rate + (y shr 1 and 1)
        }

        private val RATES = intArrayOf(44_100, 48_000, 32_000)
        private val BITS = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)
        private val BITS_2 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)

        private val NOT_IN_NAMES = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+")

        /** "Artist - Title", without what a file's name can't have (Windows' rule, the strictest). */
        fun name(title: String, artist: String): String =
            listOf(artist, title).filter { it.isNotBlank() }.joinToString(" - ").replace(NOT_IN_NAMES, " ").replace(Regex("\\s+"), " ").trim().take(100).trim(' ', '.').ifEmpty { "Siren" }
    }
}
