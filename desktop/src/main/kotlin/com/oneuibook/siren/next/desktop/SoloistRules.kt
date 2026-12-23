package com.oneuibook.siren.next.desktop

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.zip.ZipException
import java.util.zip.ZipFile

/** The zip the user got from Spotify's page, for the check of Soloist ([SoloistCheck]). */
object SoloistZip {
    const val EXE = "soloist.exe"
    /** Unpacked, all together. */
    const val MAX_BYTES = 300L shl 20

    enum class Why { NOT_A_ZIP, NOT_FOR_WINDOWS, BAD_NAME, LINK, TOO_BIG, NO_EXE }
    class Refused(val why: Why) : Exception(why.name)

    /** Unpacks [zip] into [into], which is emptied first, and gives the program in it. [Refused]: nothing of it is left there. */
    fun unpack(zip: File, into: File, max: Long = MAX_BYTES): File {
        into.deleteRecursively()
        try {
            if (zip.length() > max) throw Refused(Why.TOO_BIG)
            // (Spotify gives a .tar.gz for Linux and the Mac only)
            if (zip.inputStream().use { it.read() == 0x1f && it.read() == 0x8b }) throw Refused(Why.NOT_FOR_WINDOWS)
            if (!onlyFiles(zip)) throw Refused(Why.LINK)
            into.mkdirs()
            val root = into.canonicalFile.toPath()
            var left = max
            ZipFile(zip).use { z ->
                for (e in z.entries()) {
                    if (!plain(e.name)) throw Refused(Why.BAD_NAME)
                    val to = root.resolve(e.name).normalize()
                    if (!to.startsWith(root) || to == root) throw Refused(Why.BAD_NAME)
                    if (e.isDirectory) { Files.createDirectories(to); continue }
                    Files.createDirectories(to.parent)
                    if (Files.exists(to)) throw Refused(Why.BAD_NAME)
                    Files.newOutputStream(to, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE).use { out ->
                        // (what comes out counts, not what the zip says of itself)
                        z.getInputStream(e).use { from ->
                            val part = ByteArray(1 shl 16)
                            while (true) {
                                val n = from.read(part)
                                if (n < 0) break
                                left -= n
                                if (left < 0) throw Refused(Why.TOO_BIG)
                                out.write(part, 0, n)
                            }
                        }
                    }
                }
            }
            return program(into) ?: throw Refused(Why.NO_EXE)
        } catch (e: Exception) {
            into.deleteRecursively()
            throw if (e is ZipException) Refused(Why.NOT_A_ZIP) else e
        }
    }

    /** The program among the unpacked files, or null. */
    fun program(bin: File): File? = bin.walkTopDown().filter { it.isFile && it.name.equals(EXE, true) }.minByOrNull { it.path.length }

    private fun plain(name: String): Boolean {
        if (name.isEmpty() || name.any { it < ' ' || it in "\\:*?\"<>|" }) return false
        return name.removeSuffix("/").split('/').none { it.isEmpty() || it == "." || it == ".." || it.endsWith('.') || it.endsWith(' ') }
    }

    /** False: the zip has a link or something else that is neither a file nor a folder (Java's own reader does not tell). */
    private fun onlyFiles(zip: File): Boolean = RandomAccessFile(zip, "r").use { f ->
        val tail = ByteArray(minOf(f.length(), 65_557L).toInt())
        f.seek(f.length() - tail.size); f.readFully(tail)
        val end = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)
        val at = (tail.size - 22 downTo 0).firstOrNull { end.getInt(it) == 0x06054b50 } ?: throw Refused(Why.NOT_A_ZIP)
        val size = end.getInt(at + 12).toLong() and 0xffffffffL
        val start = end.getInt(at + 16).toLong() and 0xffffffffL
        if (size > 1 shl 24 || start + size > f.length()) throw Refused(Why.NOT_A_ZIP)
        val list = ByteArray(size.toInt())
        f.seek(start); f.readFully(list)
        val b = ByteBuffer.wrap(list).order(ByteOrder.LITTLE_ENDIAN)
        var i = 0
        while (i + 46 <= list.size && b.getInt(i) == 0x02014b50) {
            val kind = (b.getInt(i + 38) ushr 16) and 0xf000
            if (kind != 0 && kind != 0x8000 && kind != 0x4000) return@use false
            i += 46 + (b.getShort(i + 28).toInt() and 0xffff) + (b.getShort(i + 30).toInt() and 0xffff) + (b.getShort(i + 32).toInt() and 0xffff)
        }
        true
    }

    fun sha256(f: File): String {
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val part = ByteArray(1 shl 16); while (true) { val n = s.read(part); if (n < 0) break; d.update(part, 0, n) } }
        return d.digest().joinToString("") { "%02x".format(it) }
    }
}

/** What Soloist writes, read. */
object SoloistText {
    /** A build works this long (Spotify's downloads page). */
    const val LIFE_DAYS = 90L

    class Version(val number: String?, val built: LocalDate?) {
        fun daysLeft(today: LocalDate): Long? = built?.let { ChronoUnit.DAYS.between(today, it.plusDays(LIFE_DAYS)) }
    }

    private val NUMBER = Regex("""(?<![\d.])(?!20\d\d\.)\d{1,3}\.\d{1,4}\.\d{1,6}(?:\.\d{1,6})?(?![\d.])""")
    private val YMD = Regex("""(?<!\d)(20\d\d)([-/.]?)(0[1-9]|1[0-2])\2(0[1-9]|[12]\d|3[01])(?!\d{3,})""")
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val MDY = Regex("""\b(${MONTHS.joinToString("|")})[a-z]*\.?\s+(\d{1,2}),?\s+(?:\d\d:\d\d:\d\d\s+(?:[A-Z]{3,4}\s+)?)?(20\d\d)\b""", RegexOption.IGNORE_CASE)
    private val DMY = Regex("""\b(\d{1,2})\s+(${MONTHS.joinToString("|")})[a-z]*\.?\s+(20\d\d)\b""", RegexOption.IGNORE_CASE)
    private val EPOCH = Regex("""(?<!\d)1[789]\d{8}(?!\d)""")

    /** `--version`: the version, and the day it was built in whichever way that is written. */
    fun version(text: String): Version {
        fun day(y: String, m: Int, d: String) = try { LocalDate.of(y.toInt(), m, d.toInt()) } catch (_: DateTimeException) { null }
        val built = YMD.find(text)?.groupValues?.let { day(it[1], it[3].toInt(), it[4]) }
            ?: MDY.find(text)?.groupValues?.let { day(it[3], MONTHS.indexOf(it[1].lowercase(Locale.ROOT)) + 1, it[2]) }
            ?: DMY.find(text)?.groupValues?.let { day(it[3], MONTHS.indexOf(it[2].lowercase(Locale.ROOT)) + 1, it[1]) }
            ?: EPOCH.find(text)?.value?.toLong()?.let { Instant.ofEpochSecond(it).atZone(ZoneOffset.UTC).toLocalDate() }
        return Version(NUMBER.find(text)?.value, built)
    }

    private val CODECS = Regex("""\b(flac|vorbis|aac|opus|mp3|lossless)\b""", RegexOption.IGNORE_CASE)
    private val SAMPLES = Regex("""\b(f32|s16|s24|s32|i16|i24|i32|float32|float|pcm)(?:le)?\b""", RegexOption.IGNORE_CASE)
    private val WHERE = Regex("""\b(output|decoder|source|wasapi|exclusive|shared|resampling|resampler)\b""", RegexOption.IGNORE_CASE)
    private val HZ = listOf(Regex("""(?<![\d.])(\d{4,6})\s*hz\b""", RegexOption.IGNORE_CASE), Regex("""rate\W{1,4}(\d{4,6})(?!\d)""", RegexOption.IGNORE_CASE))
    private val KHZ = Regex("""(?<![\d.])(\d{2,3}(?:\.\d{1,3})?)\s*khz\b""", RegexOption.IGNORE_CASE)
    private val RATES = setOf(22050, 32000, 44100, 48000, 88200, 96000, 176400, 192000)
    private val BITS = listOf(Regex("""(?<![\d.])(8|16|24|32)[\s-]*bits?\b""", RegexOption.IGNORE_CASE), Regex("""(?:depth|bits(?:_per_sample)?)\W{1,4}(8|16|24|32)(?!\d)""", RegexOption.IGNORE_CASE))
    private val KBPS = Regex("""(?<![\d.])(\d{2,4})\s*(?:kbps|kbit/s|kb/s)""", RegexOption.IGNORE_CASE)
    private val BITRATE = Regex("""bit_?\s?rate\W{1,4}(\d{2,7})(?!\d)""", RegexOption.IGNORE_CASE)
    private val CHANNELS = Regex("""(?<![\d.])([1-8])\s*(?:ch|channels?)\b|channels?\W{1,4}([1-8])(?!\d)""", RegexOption.IGNORE_CASE)

    /**
     * The sound's figures and format names in a line of `--verbose`, as "flac 44100 Hz 24 bit": only words and figures this
     * knows, whatever else the line says. Null: there are none.
     */
    fun format(line: String): String? {
        val codec = CODECS.find(line)?.value?.lowercase(Locale.ROOT)
        val sample = SAMPLES.find(line)?.groupValues?.get(1)?.lowercase(Locale.ROOT)
        val hz = HZ.firstNotNullOfOrNull { r -> r.find(line)?.groupValues?.get(1)?.toInt()?.takeIf { it in RATES } }
            ?: KHZ.find(line)?.groupValues?.get(1)?.toDouble()?.let { Math.round(it * 1000).toInt() }?.takeIf { it in RATES }
        val bits = BITS.firstNotNullOfOrNull { it.find(line)?.groupValues?.get(1) }
        val kbps = KBPS.find(line)?.groupValues?.get(1)?.toInt()
            ?: BITRATE.find(line)?.groupValues?.get(1)?.toInt()?.let { if (it >= 8000) it / 1000 else it }
        val channels = CHANNELS.find(line)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }
        if (hz == null && bits == null && kbps == null && codec == null) return null
        // (a song may be called Opus)
        if (codec != null && hz == null && bits == null && kbps == null && !Regex("codec|format|encod|decod|quality", RegexOption.IGNORE_CASE).containsMatchIn(line)) return null
        val where = WHERE.findAll(line).map { it.value.lowercase(Locale.ROOT) }.distinct().toList()
        return (where + listOfNotNull(codec, sample, hz?.let { "$it Hz" }, bits?.let { "$it bit" }, kbps?.let { "$it kbps" }, channels?.let { "$it ch" })).joinToString(" ")
    }

    private val ERROR = Regex("""\berror[=:] ?(\d{1,6})\b""")

    /** Windows' number for a program it would not start (225: Defender), 0 when it gave none. */
    fun refused(e: IOException): Int = generateSequence<Throwable>(e) { it.cause }.firstNotNullOfOrNull { t -> t.message?.let { ERROR.find(it) }?.groupValues?.get(1)?.toInt() } ?: 0
}

/** An event of Soloist's WebSocket API (developer.spotify.com, "WebSocket API"), as far as the check asks. */
sealed interface SoloistSays {
    data class Auth(val loggedIn: Boolean, val active: Boolean) : SoloistSays
    /** [uri], [durationMs]: only for asking Spotify to play the same song, never told. */
    data class Playback(val status: String, val tier: String?, val bits: Int?, val uri: String?, val durationMs: Long, val volume: Int?) : SoloistSays
    data class Status(val status: String) : SoloistSays
    data class Volume(val volume: Int) : SoloistSays
    data class Song(val uri: String?, val durationMs: Long) : SoloistSays
    data object Refused : SoloistSays
    data object Other : SoloistSays

    companion object {
        private val STATUS = setOf("idle", "playing", "paused", "buffering")
        private val TIERS = setOf("low", "normal", "high", "very_high", "lossless", "unknown")
        private fun known(s: String, of: Set<String>) = if (s in of) s else "other"
        private fun duration(item: JSONObject?) = item?.optJSONObject("decorations")?.optJSONObject("playback")?.optLong("duration_ms") ?: 0

        /** null: no JSON object. */
        fun read(text: String): SoloistSays? {
            val o = runCatching { JSONObject(text) }.getOrNull() ?: return null
            return when (o.optString("type")) {
                "auth_state" -> Auth(o.optBoolean("logged_in"), o.optBoolean("is_active"))
                "playback_state" -> {
                    val q = o.optJSONObject("audio_quality")
                    val item = o.optJSONObject("item")
                    Playback(known(o.optString("status"), STATUS), q?.optString("tier")?.ifEmpty { null }?.let { known(it, TIERS) }, q?.optInt("source_bit_depth")?.takeIf { it in 1..64 },
                        item?.optString("uri")?.ifEmpty { null }, duration(item), if (o.has("volume")) o.optInt("volume").coerceIn(0, 100) else null)
                }
                "playback_changed" -> Status(known(o.optString("status"), STATUS))
                "volume_changed" -> Volume(o.optInt("volume").coerceIn(0, 100))
                "track_changed" -> o.optJSONObject("item").let { Song(it?.optString("uri")?.ifEmpty { null }, duration(it)) }
                "error" -> Refused
                else -> Other
            }
        }
    }
}
