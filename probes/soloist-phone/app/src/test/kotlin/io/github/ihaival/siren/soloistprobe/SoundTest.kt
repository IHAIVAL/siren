package io.github.ihaival.siren.soloistprobe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random

class SoundTest {
    private fun message(kind: Int, stream: Int, a: Int, b: Int, body: ByteArray = ByteArray(0)): ByteArray =
        ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).putInt(0x31524C53).putInt(kind or (stream shl 16)).putInt(a).putInt(b).array() + body

    @Test fun readsWhatTheStandInWrites() {
        val b = message(1, 3, 44100, 5 shl 8 or 2) + message(2, 3, 4, 0, byteArrayOf(1, 2, 3, 4)) + message(5, 3, 0, 0)
        val p = Pipe(b.inputStream()) { false }
        assertEquals(Pipe.Kind.OPEN, p.next())
        assertEquals(listOf(3, 44100, 5, 2), listOf(p.stream, p.a, p.b ushr 8, p.b and 255))
        assertEquals(Pipe.Kind.DATA, p.next())
        assertEquals(0x04030201, p.sound.getInt(0))
        assertEquals(Pipe.Kind.CLOSE, p.next())
        assertNull(p.next())
        assertThrows(IOException::class.java) { Pipe(ByteArray(16).inputStream()) { false }.next() }
        assertThrows(IOException::class.java) { Pipe(message(2, 1, 1 shl 30, 0).inputStream()) { false }.next() }
        assertNull(Pipe(b.inputStream()) { true }.next())
    }

    private fun count(rate: Int = 44100, f: (Random) -> Float): Grid {
        val r = Random(1)
        return Grid().also { g -> repeat(20) { g.add(FloatArray(8820) { f(r) }, 8820, rate * 2) } }
    }

    @Test fun losslessSitsOnTheGridAndChangedSoundDoesNot() {
        val whole = count { it.nextInt(-8388608, 8388608) / 8388608f }
        assertEquals(whole.samples, whole.on24)
        assertTrue(whole.on16 < whole.samples / 100)
        assertEquals(whole.seconds, whole.cleanSeconds)
        assertEquals(2, whole.seconds)
        val cd = count { it.nextInt(-32768, 32768) / 32768f }
        assertEquals(cd.samples, cd.on16)
        val softer = count { it.nextInt(-8388608, 8388608) / 8388608f * 0.7f }
        assertTrue("${softer.on24}", softer.on24 < softer.samples * 0.8)
        assertEquals(0, softer.cleanSeconds)
        val lossy = count { (it.nextDouble() - 0.5).toFloat() * 0.3f }
        assertTrue("${lossy.on24}", lossy.on24 < lossy.samples / 2)
        assertEquals(1.0, count { 0f }.silent / 176400.0, 0.0)
    }
}
