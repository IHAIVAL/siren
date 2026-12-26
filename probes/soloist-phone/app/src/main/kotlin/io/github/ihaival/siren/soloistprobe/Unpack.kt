package io.github.ihaival.siren.soloistprobe

import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream

/**
 * Takes Soloist, its list of changes and its licence texts out of a .tar.gz, by name and as ordinary files only: no
 * links, no folders above, nothing else (docs/SOLOIST_PHONE_PLAN.md 8). Everything lands directly in [to].
 */
object Unpack {
    class Out(val taken: List<String>, val left: Int)

    private const val MOST = 600L shl 20
    private val PAPERS = Regex("(CHANGELOG|LICEN[CS]E|NOTICE|COPYING|THIRD[-_]PARTY)[A-Za-z0-9._-]*", RegexOption.IGNORE_CASE)

    fun tarGz(file: InputStream, to: File): Out {
        val s = GZIPInputStream(file, 65536)
        to.mkdirs()
        val taken = mutableListOf<String>()
        var left = 0
        var total = 0L
        var longName: String? = null
        val h = ByteArray(512)
        while (true) {
            if (!s.full(h) || h.all { it == 0.toByte() }) break
            if (number(h, 148, 8) != h.indices.sumOf { if (it in 148..155) 32L else (h[it].toLong() and 255) }) throw IOException("압축이 깨져 있음")
            val size = number(h, 124, 12)
            total += size
            if (size < 0 || total > MOST) throw IOException("압축 안의 파일이 너무 큼")
            val kind = h[156].toInt().toChar()
            if (kind == 'L' || kind == 'x') { // a longer name for the next file: GNU's way, and POSIX's
                if (size > 65536) throw IOException("압축 안의 이름이 너무 김")
                val b = s.exactly(size.toInt())
                s.skipFill(size)
                longName = if (kind == 'L') text(b, 0, b.size) else paxPath(b) ?: longName
                continue
            }
            val prefix = if (text(h, 257, 5) == "ustar") text(h, 345, 155) else ""
            val name = longName ?: if (prefix.isEmpty()) text(h, 0, 100) else "$prefix/${text(h, 0, 100)}"
            longName = null
            val parts = name.split('/').filter { it.isNotEmpty() && it != "." }
            if (name.startsWith("/") || ".." in parts || name.contains('\\')) throw IOException("압축 안에 밖으로 나가는 경로가 있음")
            val base = parts.lastOrNull().orEmpty()
            val wanted = base == "soloist" || PAPERS.matches(base)
            if (wanted && (kind == '1' || kind == '2')) throw IOException("압축 안의 $base 가 링크임: 쓰지 않음")
            if (wanted && (kind == '0' || kind == '\u0000')) {
                if (base in taken) throw IOException("압축 안에 $base 가 둘임")
                val f = File(to, base)
                f.delete()
                f.outputStream().use { out -> s.copy(size) { b, n -> out.write(b, 0, n) } }
                taken += base
            } else {
                s.copy(size) { _, _ -> }
                if (kind != '5' && kind != 'g') left++
            }
            s.skipFill(size)
        }
        if ("soloist" !in taken) throw IOException("압축 안에 soloist가 없음")
        return Out(taken, left)
    }

    private fun InputStream.full(b: ByteArray): Boolean {
        val n = readNBytes(b, 0, b.size)
        if (n != 0 && n != b.size) throw EOFException()
        return n == b.size
    }
    private fun InputStream.exactly(n: Int) = readNBytes(n).also { if (it.size != n) throw EOFException() }
    private fun InputStream.copy(n: Long, to: (ByteArray, Int) -> Unit) {
        val b = ByteArray(65536)
        var left = n
        while (left > 0) {
            val k = read(b, 0, minOf(left, b.size.toLong()).toInt())
            if (k < 0) throw EOFException()
            to(b, k)
            left -= k
        }
    }
    private fun InputStream.skipFill(n: Long) { exactly(((512 - n % 512) % 512).toInt()) }

    private fun text(b: ByteArray, at: Int, n: Int): String {
        var e = at
        while (e < at + n && b[e] != 0.toByte()) e++
        return String(b, at, e - at, Charsets.UTF_8)
    }
    private fun number(b: ByteArray, at: Int, n: Int): Long =
        if (b[at].toInt() and 0x80 != 0) (at + 1 until at + n).fold(0L) { v, i -> v shl 8 or (b[i].toLong() and 255) } // GNU's large sizes
        else text(b, at, n).trim().let { if (it.isEmpty()) 0 else it.toLongOrNull(8) ?: throw IOException("압축이 깨져 있음") }

    /** "LENGTH path=NAME\n" among the records of a POSIX header. */
    private fun paxPath(b: ByteArray): String? {
        var at = 0
        while (at < b.size) {
            val space = (at until b.size).firstOrNull { b[it] == ' '.code.toByte() } ?: break
            val n = String(b, at, space - at, Charsets.US_ASCII).toIntOrNull() ?: break
            if (n <= space - at || at + n > b.size) break
            val record = String(b, space + 1, at + n - space - 2, Charsets.UTF_8)
            if (record.startsWith("path=")) return record.removePrefix("path=")
            at += n
        }
        return null
    }
}
