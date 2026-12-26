package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.spotify.soloist.SoloistText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.Files
import java.time.LocalDate
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The zip the user gives, and what Soloist and Windows write. */
class SoloistRulesTest {
    private val dir: File = Files.createTempDirectory("soloist").toFile()

    @After fun close() { dir.deleteRecursively() }

    // ---- the zip

    private fun zip(vararg files: Pair<String, ByteArray>): File = File(dir, "soloist ${files.size}.zip").also { f ->
        ZipOutputStream(f.outputStream()).use { z -> for ((n, b) in files) { z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
    }
    private fun why(f: File, max: Long = SoloistZip.MAX_BYTES): SoloistZip.Why? {
        val to = File(dir, "bin").apply { mkdirs() }
        File(to, "old").writeText("from before")
        return try { SoloistZip.unpack(f, to, max); null } catch (e: SoloistZip.Refused) { assertFalse(to.exists()); e.why }
    }

    @Test fun `the zip is unpacked with its program found`() {
        val exe = SoloistZip.unpack(zip("soloist/" to byteArrayOf(), "soloist/soloist.exe" to byteArrayOf(1, 2), "soloist/CHANGELOG.md" to byteArrayOf(3)), File(dir, "bin"))
        assertEquals(File(dir, "bin/soloist/soloist.exe").canonicalPath, exe.canonicalPath)
        assertEquals(2, exe.length())
    }

    @Test fun `a zip that reaches out, is too big or is not Soloist's is refused and leaves nothing`() {
        val exe = "soloist.exe" to ByteArray(10)
        for (n in listOf("../soloist.exe", "a/../../b", "/etc/x", "C:\\x", "a\\..\\..\\b", "soloist.exe:stream", "a//b", "x. ", "..")) assertEquals(n, SoloistZip.Why.BAD_NAME, why(zip(exe, n to ByteArray(1))))
        assertFalse(File(dir, "soloist.exe").exists() || File(dir, "b").exists())
        assertEquals(SoloistZip.Why.TOO_BIG, why(zip(exe, "big" to ByteArray(5000)), max = 4000))
        assertEquals(SoloistZip.Why.NO_EXE, why(zip("readme" to ByteArray(1))))
        assertEquals(SoloistZip.Why.NOT_A_ZIP, why(File(dir, "x.zip").apply { writeText("<html>not found</html>") }))
        assertEquals(SoloistZip.Why.NOT_FOR_WINDOWS, why(File(dir, "x.tar.gz").apply { GZIPOutputStream(outputStream()).use { it.write(ByteArray(512)) } }))
        assertEquals(SoloistZip.Why.NOT_A_ZIP, why(File(dir, "empty.zip").apply { writeText("") }))
        assertNull(why(zip(exe)))
    }

    @Test fun `a program file is known by what it begins with`() {
        fun of(b: ByteArray) = SoloistZip.runs(File(dir, "x.txt").apply { writeBytes(b) })
        assertEquals(listOf(true, true, false, false, false), listOf("MZ", "MZ\u0090", "M", "", "# MZ").map { of(it.toByteArray(Charsets.ISO_8859_1)) })
        assertTrue(SoloistZip.runs(File(dir, "not there")))
    }

    @Test fun `a link in the zip is refused`() {
        val f = zip("soloist.exe" to ByteArray(4), "also" to "/etc/passwd".toByteArray())
        RandomAccessFile(f, "rw").use { r ->
            val all = ByteArray(r.length().toInt()).also(r::readFully)
            // (the last file's line in the list at the zip's end: its kind in Unix is "link")
            val at = (all.size - 46 downTo 0).first { all[it] == 'P'.code.toByte() && all[it + 1] == 'K'.code.toByte() && all[it + 2] == 1.toByte() && all[it + 3] == 2.toByte() }
            r.seek(at + 40L); r.write(0xff); r.write(0xa1)
        }
        assertEquals(SoloistZip.Why.LINK, why(f))
    }

    // ---- what Soloist writes

    @Test fun `the version and the day it was built, whichever way it is written`() {
        val day = LocalDate.of(2026, 12, 1)
        for (t in listOf("soloist 2.1.0 (2026-12-01T10:20:30Z)", "Soloist v2.1.0.17 built Dec  1 2026 10:20:30", "2.1.0 1 December 2026 windows x86_64", "version: 2.1.0\nbuild: 20261201-1a2b3c",
            "2.1.0, Tue Dec 1 10:20:30 UTC 2026", "2.1.0 build time 1796120430")) {
            val v = SoloistText.version(t)
            assertEquals(t, day, v.built)
            assertTrue(t, v.number!!.startsWith("2.1.0"))
            assertEquals(68L, v.daysLeft(LocalDate.of(2026, 12, 23)))
            assertEquals(-1L, v.daysLeft(LocalDate.of(2027, 3, 2)))
        }
        assertNull(SoloistText.version("no such option").built)
        assertNull(SoloistText.version("no such option").daysLeft(day))
    }

    @Test fun `Windows' number for a program it would not start`() {
        assertEquals(225, SoloistText.refused(IOException("Cannot run program \"C:\\soloist.exe\": CreateProcess error=225, contains a virus", IOException("CreateProcess error=225"))))
        assertEquals(0, SoloistText.refused(IOException("no")))
    }
}
