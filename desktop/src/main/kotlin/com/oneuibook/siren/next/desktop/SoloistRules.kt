package com.oneuibook.siren.next.desktop

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.zip.ZipException
import java.util.zip.ZipFile

/** The zip of Soloist the user got from Spotify's page ([SoloistFiles]). */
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

    /** Whether [f] is a file that Windows can run or load as part of a program, whatever its name; one that cannot be read may be. */
    fun runs(f: File): Boolean = runCatching { f.inputStream().use { it.read() == 'M'.code && it.read() == 'Z'.code } }.getOrDefault(true)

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

    private val ERROR = Regex("""\berror[=:] ?(\d{1,6})\b""")

    /** Windows' number for a program it would not start (225: Defender), 0 when it gave none. */
    fun refused(e: IOException): Int = generateSequence<Throwable>(e) { it.cause }.firstNotNullOfOrNull { t -> t.message?.let { ERROR.find(it) }?.groupValues?.get(1)?.toInt() } ?: 0
}
