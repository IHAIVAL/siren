package io.github.ihaival.siren.soloistprobe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.GZIPOutputStream

class UnpackTest {
    @get:Rule val folder = TemporaryFolder()
    private class E(val name: String, val body: String = "", val kind: Char = '0', val link: String = "")

    private fun tar(vararg e: E): ByteArray {
        val out = ByteArrayOutputStream()
        for (x in e) {
            val h = ByteArray(512)
            fun put(at: Int, s: String) = s.toByteArray().copyInto(h, at)
            val b = x.body.toByteArray()
            put(0, x.name.take(100)); put(100, "0000755\u0000"); put(124, "%011o\u0000".format(b.size)); put(156, x.kind.toString()); put(157, x.link)
            put(257, "ustar\u000000")
            put(148, "        ")
            put(148, "%06o\u0000 ".format(h.sumOf { it.toInt() and 255 }))
            out.write(h); out.write(b); out.write(ByteArray((512 - b.size % 512) % 512))
        }
        out.write(ByteArray(1024))
        return ByteArrayOutputStream().also { z -> GZIPOutputStream(z).use { it.write(out.toByteArray()) } }.toByteArray()
    }
    private fun unpack(vararg e: E) = Unpack.tarGz(tar(*e).inputStream(), File(folder.root, "to"))
    private fun at(name: String) = File(folder.root, "to/$name")

    @Test fun takesTheProgramAndItsPapers() {
        val o = unpack(E("soloist-2.1/", kind = '5'), E("soloist-2.1/soloist", "x".repeat(1500)), E("./CHANGELOG.md", "new"), E("LICENSE", "l"),
            E("extra/tool.sh", "rm"), E("libfoo.so", "?"))
        assertEquals(listOf("soloist", "CHANGELOG.md", "LICENSE"), o.taken)
        assertEquals(2, o.left)
        assertEquals("x".repeat(1500), at("soloist").readText())
        assertEquals(setOf("soloist", "CHANGELOG.md", "LICENSE"), at("").list()!!.toSet())
    }

    @Test fun longNamesOfBothKinds() {
        val long = "d/".repeat(70) + "soloist"
        val record = " path=$long\n"
        val pax = (record.length + 3).toString() + record
        assertEquals(listOf("soloist"), unpack(E("././@LongLink", "$long\u0000", 'L'), E("d", "1")).taken)
        assertEquals(listOf("soloist"), unpack(E("PaxHeaders/x", pax, 'x'), E("d", "1")).taken)
    }

    @Test fun nothingLeavesTheFolder() {
        for (bad in listOf(E("../soloist", "x"), E("/data/soloist", "x"), E("a/../../soloist", "x"), E("..\\soloist", "x"),
            E("soloist", kind = '2', link = "/system/bin/sh"), E("soloist", kind = '1', link = "other"))) {
            assertThrows(bad.name, IOException::class.java) { unpack(bad) }
        }
        assertFalse(File(folder.root, "soloist").exists())
        // (links and other things that are not wanted are left where they are)
        assertEquals(1, unpack(E("other", kind = '2', link = "/etc"), E("soloist", "x")).left)
        assertThrows(IOException::class.java) { unpack(E("soloist", "x"), E("b/soloist", "y")) }
    }

    @Test fun brokenOrEmptyIsRefused() {
        assertThrows(IOException::class.java) { unpack(E("CHANGELOG.md", "x")) }
        assertThrows(IOException::class.java) { Unpack.tarGz("no gzip".byteInputStream(), folder.root) }
        val whole = tar(E("soloist", "x".repeat(100_000)))
        assertThrows(IOException::class.java) { Unpack.tarGz(whole.copyOf(whole.size / 2).inputStream(), File(folder.root, "to")) }
    }
}
