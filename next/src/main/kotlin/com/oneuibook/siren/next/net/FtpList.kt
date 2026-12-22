package com.oneuibook.siren.next.net

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * An FTP server's folder listing, line by line (plan 3): MLSD's, which is the same everywhere, and LIST's, which each
 * server writes its own way (as `ls -l` does, with its several dates, or as Windows' `dir`). Lines are bytes read as
 * ISO-8859-1, so a name keeps its bytes whatever its encoding is.
 */
internal object FtpList {
    /** [name]: the bytes as ISO-8859-1. [modified]: ms since 1970 in the server's time, 0 not known. */
    data class Row(val name: String, val dir: Boolean, val size: Long, val modified: Long)

    /** "type=file;size=123;modify=20261222133155; name" */
    fun mlsd(line: String): Row? {
        val sp = line.indexOf(' ')
        if (sp < 0) return null
        val facts = line.substring(0, sp).split(';').filter { '=' in it }.associate { it.substringBefore('=').lowercase() to it.substringAfter('=') }
        val name = line.substring(sp + 1).trimEnd('\r').trimEnd('/').substringAfterLast('/')
        val type = facts["type"]?.lowercase() ?: return null
        if (type == "cdir" || type == "pdir" || !usable(name)) return null
        val dir = type == "dir"
        if (!dir && type != "file") return null
        val m = facts["modify"]?.takeIf { it.length >= 14 }?.let { d ->
            runCatching {
                LocalDateTime.of(d.substring(0, 4).toInt(), d.substring(4, 6).toInt(), d.substring(6, 8).toInt(), d.substring(8, 10).toInt(),
                    d.substring(10, 12).toInt(), d.substring(12, 14).toInt()).toInstant(ZoneOffset.UTC).toEpochMilli()
            }.getOrNull()
        } ?: 0L
        return Row(name, dir, if (dir) 0 else facts["size"]?.toLongOrNull() ?: 0L, m)
    }

    private const val MONTHS = "janfebmaraprmayjunjulaugsepoctnovdec"
    // ((?s): the byte 0x85, in the middle of many a Korean or Japanese letter, counts as the end of a line otherwise)
    private val UNIX = Regex("(?s)^([-dl])[-rwxsStTlL]{9}[.+@]?\\s+(?:\\d+\\s+)?(?:\\S.*?\\s+)?(\\d+)\\s+" +
        "(?:(\\d{4})-(\\d{2})-(\\d{2})(?:\\s+\\d{2}:\\d{2}(?::\\d{2}(?:\\.\\d+)?)?(?:\\s+[+-]\\d{4})?)?|(\\S{1,8})\\s+(\\d{1,2})\\S{0,4}\\s+(\\d{4}|\\d{1,2}:\\d{2}))\\s(.+)$")
    private val DOS = Regex("(?s)^(\\d{2})-(\\d{2})-(\\d{2}|\\d{4})\\s+(\\d{1,2}):(\\d{2})\\s*([AaPp][Mm])?\\s+(<DIR>|[\\d,.]+)(?:(?<=>)\\s+|\\s)(.+)$")

    /**
     * One LIST line, or null when it is none (a total, "."). `ls` shows a file's time of day for half a year and its year
     * after that, so only the day is taken: else every file would look changed once. [today]: for the year it leaves out.
     */
    fun list(line0: String, today: LocalDate = LocalDate.now(ZoneOffset.UTC)): Row? {
        val line = line0.trimEnd('\r')
        UNIX.matchEntire(line)?.let { m ->
            val g = m.groupValues
            val link = g[1] == "l"
            val name = (if (link) g[9].substringBefore(" -> ") else g[9])
            // (a link to a folder may lead round in a circle: only a link that is a song or a picture is taken)
            if (!usable(name) || link && !NetNames.isAudio(name) && !NetNames.isImage(name)) return null
            val day = if (g[3].isNotEmpty()) date(g[3].toInt(), g[4].toInt(), g[5].toInt()) else {
                val i = MONTHS.indexOf(g[6].take(3).lowercase())
                val month = if (i >= 0 && i % 3 == 0) i / 3 + 1 else g[6].takeWhile { it.isDigit() }.toIntOrNull() ?: 0
                val d = g[7].toInt()
                if (':' !in g[8]) date(g[8].toInt(), month, d)
                else date(today.year, month, d)?.let { if (it.isAfter(today.plusDays(1))) date(today.year - 1, month, d) else it }
            }
            val dir = g[1] == "d"
            return Row(name, dir, if (dir) 0 else g[2].toLongOrNull() ?: 0L, day?.atStartOfDay()?.toInstant(ZoneOffset.UTC)?.toEpochMilli() ?: 0L)
        }
        DOS.matchEntire(line)?.let { m ->
            val g = m.groupValues
            if (!usable(g[8])) return null
            val year = g[3].toInt().let { if (it < 70) 2000 + it else if (it < 100) 1900 + it else it }
            var hour = g[4].toInt()
            if (g[6].isNotEmpty()) hour = hour % 12 + if (g[6].equals("PM", true)) 12 else 0
            val t = date(year, g[1].toInt(), g[2].toInt())?.let { d -> runCatching { d.atTime(LocalTime.of(hour, g[5].toInt())) }.getOrNull() }
            val dir = g[7] == "<DIR>"
            return Row(g[8], dir, if (dir) 0 else g[7].filter { it.isDigit() }.toLongOrNull() ?: 0L, t?.toInstant(ZoneOffset.UTC)?.toEpochMilli() ?: 0L)
        }
        return null
    }

    private fun date(y: Int, m: Int, d: Int): LocalDate? = runCatching { LocalDate.of(y, m, d) }.getOrNull()
    private fun usable(name: String) = name.isNotEmpty() && name != "." && name != ".." && '/' !in name
}
