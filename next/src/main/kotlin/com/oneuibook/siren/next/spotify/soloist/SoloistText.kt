package com.oneuibook.siren.next.spotify.soloist

import java.io.IOException
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale
import org.json.JSONObject

/** Why Soloist does not run; [number]: the system's own, or the program's exit code. */
data class SoloistTrouble(val kind: Kind, val number: Int = 0) {
    enum class Kind {
        /** The file is the one for another system; is not Soloist's, or not a safe one; or is not signed by Spotify (where their files are signed). */
        OTHER_SYSTEM, NOT_SOLOIST, NOT_SPOTIFYS,
        /** The program is past its 90 days. */
        OLD,
        /** The system would not start it; or it was gone once it was unpacked. */
        BLOCKED, GONE,
        /** It ended by itself; does not answer; its socket broke. */
        ENDED, SILENT, CUT,
        /** It would not take the key. */
        KEY,
        /** Fetching it: Spotify's server does not answer, or not with the file; it is not at its address any more; it broke off halfway; the disk does not take it. */
        NO_ANSWER, MOVED, HALF, NO_ROOM,
    }
}

/** What Soloist writes, read, and what it is given. */
object SoloistText {
    /** A build works this long (Spotify's downloads page). */
    const val LIFE_DAYS = 90L
    /**
     * Spotify's own evening out of how loud its songs are, at the level Spotify's app calls normal, or none of it. It is always
     * said, for Soloist keeps the last word it was given and would go on with that.
     */
    fun leveling(on: Boolean): List<String> = listOf("--volume-normalization", if (on) "normal" else "off")

    /** Soloist's own exit code for a build past its 90 days. */
    const val OLD = 10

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

    private val ERROR = Regex("""\berror[=:] ?(\d{1,6})\b""")

    /** The system's number for a program it would not start (225 on Windows: Defender), 0 when it gave none. */
    fun refused(e: IOException): Int = generateSequence<Throwable>(e) { it.cause }.firstNotNullOfOrNull { t -> t.message?.let { ERROR.find(it) }?.groupValues?.get(1)?.toInt() } ?: 0

    /** [key] as Soloist takes it, a line of up to 4096 printable characters; null: it cannot be one. */
    fun keyLine(key: String): ByteArray? = if (key.length !in 1..4096 || key.any { it !in '!'..'~' }) null else (key + "\n").toByteArray(Charsets.US_ASCII)

    /** [command] as its socket takes it, with [value] as [name] when it needs one. */
    fun command(command: String, name: String? = null, value: Any = 0): String =
        JSONObject().put("type", "command").put("command", command).apply { if (name != null) put(name, value) }.toString()
}
