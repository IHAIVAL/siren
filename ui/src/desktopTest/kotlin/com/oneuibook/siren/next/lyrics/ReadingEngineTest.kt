package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.playback.ClipEngine
import com.oneuibook.siren.next.playback.ClipFacts
import com.oneuibook.siren.next.playback.ClipPictures
import com.oneuibook.siren.next.playback.MediaClips
import com.sun.jna.Pointer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

/** The PC's half of reading lyrics off a video: the engine's libraries as they are fetched, and the pictures as they are read. */
class ReadingEngineTest {
    private val dir = Files.createTempDirectory("engine").toFile()
    private val ask0 = ReadingEngine.ask
    private val asked = ArrayList<Pair<Long, Int>>()

    @After fun back() { ReadingEngine.ask = ask0; MediaClips.engine = null; dir.deleteRecursively() }

    private val whole = ByteArray(50_000) { (it * 7 / 3).toByte() }
    private fun packed(b: ByteArray) = ByteArrayOutputStream().also { o -> DeflaterOutputStream(o, Deflater(9, true)).use { it.write(b) } }.toByteArray()
    private fun part(b: ByteArray = whole) = ReadingEngine.Part("a.dll", 1234, packed(b).size, b.size,
        MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) })
    private fun answers(b: ByteArray) { ReadingEngine.ask = { from, many -> asked += from to many; packed(b).inputStream() } }

    @Test fun `a library is unpacked, kept, and not asked for again`() {
        answers(whole)
        ReadingEngine.have(dir, part())
        assertEquals(listOf(1234L to packed(whole).size), asked)
        assertArrayEquals(whole, File(dir, "a.dll").readBytes())
        ReadingEngine.have(dir, part())
        assertEquals(1, asked.size)
        assertEquals(listOf("a.dll"), dir.list()!!.toList())
    }

    @Test fun `one that is not the known file is not kept`() {
        for (other in listOf(whole.copyOf().also { it[9]++ }, whole.copyOf(40_000), whole + 1)) {
            answers(other)
            assertThrows(IOException::class.java) { ReadingEngine.have(dir, part()) }
            assertTrue(dir.list().orEmpty().isEmpty())
        }
    }

    @Test fun `one that was changed on the disk is fetched anew, never used`() {
        File(dir, "a.dll").writeBytes(whole.copyOf().also { it[100]++ })
        ReadingEngine.ask = { _, _ -> throw IOException("away") }
        assertThrows(IOException::class.java) { ReadingEngine.have(dir, part()) }
        answers(whole)
        ReadingEngine.have(dir, part())
        assertArrayEquals(whole, File(dir, "a.dll").readBytes())
    }

    @Test fun `without a network the engine says so and is not told of a folder`() {
        ReadingEngine.ask = { _, _ -> throw IOException("away") }
        System.clearProperty("onnxruntime.native.path")
        assertEquals("onnxruntime.dll: away", ReadingEngine.ready(dir))
        assertEquals(null, System.getProperty("onnxruntime.native.path"))
    }

    /** (12-25, seen on Windows only: a class of a folder below was left out, and the engine did not start) */
    @Test fun `the engine's Java half is whole`() {
        for (c in listOf("OrtEnvironment", "OrtSession", "OrtSession\$SessionOptions", "OnnxTensor", "OnnxRuntime")) {
            val it = Class.forName("ai.onnxruntime.$c", false, javaClass.classLoader)
            assertTrue(c, it.declaredMethods.isNotEmpty())
        }
    }

    /** [count] pictures [every] ms apart of [w] by [h]: the n-th one all of blue n. */
    private class Clip(val w: Int, val h: Int, val count: Int, val every: Long) : ClipEngine {
        var shut = 0
        override fun facts(file: File) = ClipFacts("avc1", w, h, count * every, count, hdr = false)
        override fun bare(from: File, to: File) = facts(from)
        override fun open(file: File) = object : ClipPictures {
            private var n = -1
            override val w = this@Clip.w
            override val h = this@Clip.h
            override fun next(): Long = if (++n >= count) -1 else n * every
            override fun seek(ms: Long) {}
            override fun draw(at: Long, pitch: Int, w: Int, h: Int) { for (y in 0 until h) Pointer(at).write(y.toLong() * pitch, IntArray(w) { n * 0x010101 }, 0, w) }
            override fun close() { shut++ }
        }
    }

    @Test fun `a video gives one picture every half second, a big one at half its size`() {
        val clip = Clip(1920, 1080, 61, 40)
        MediaClips.engine = clip
        assertTrue(VideoOcr.HERE)
        val at = ArrayList<Long>()
        VideoDevice.decode(File("a"), 500) { t, g ->
            at += t
            assertEquals(960 to 540, g.w to g.h)
            assertEquals((t / 40).toInt(), g.px[g.px.size - 1].toInt())
            true
        }
        assertEquals(listOf(0L, 520L, 1040L, 1560L, 2080L), at)
        at.clear()
        VideoDevice.decode(File("a"), 500) { t, _ -> at += t; false }
        assertEquals(listOf(0L), at)
        assertEquals(2, clip.shut)
        MediaClips.engine = null
        assertFalse(VideoOcr.HERE)
    }

    @Test fun `colours are weighed as brightness, and only H264 is taken`() {
        val g = VideoDevice.grey(byteArrayOf(-1, 0, 0, 0, 0, -1, 0, 0, 0, 0, -1, 0, -1, -1, -1, 0), 4, 1)
        assertEquals(listOf(28, 149, 76, 255), g.px.map { it.toInt() and 255 })
        assertTrue(VideoDevice.plays("video/mp4; codecs=\"avc1.4d401e\""))
        assertFalse(VideoDevice.plays("video/webm; codecs=\"vp9\""))
        assertFalse(VideoDevice.plays("video/mp4; codecs=\"av01.0.04M.08\""))
    }
}
