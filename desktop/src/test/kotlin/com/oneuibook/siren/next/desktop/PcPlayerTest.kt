package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.ffi.DesktopException
import com.oneuibook.siren.next.desktop.ffi.MusicSong
import com.sun.jna.Pointer
import com.oneuibook.siren.next.state.RepeatMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs

/** An output that hears in real time, as Windows does, and keeps what it heard. */
private class FakeOutput(override val name: String, val rate: Int, aheadMs: Int) : PcOutput {
    private val room = rate * aheadMs / 1000
    private val waiting = ArrayDeque<Float>()
    private val kept = ArrayList<Float>()
    val sounded: List<Float> @Synchronized get() = kept.toList()
    private var cleared = 0L
    private var running = true
    private var last = System.nanoTime()
    @Volatile override var lost = false
    @Volatile var closed = false

    @Synchronized private fun play() {
        val now = System.nanoTime()
        val frames = (now - last) * rate / 1_000_000_000
        last += frames * 1_000_000_000 / rate
        if (running) repeat(minOf(frames.toInt(), waiting.size)) { kept += waiting.removeFirst() }
    }

    @Synchronized override fun write(address: ULong, frames: Int): Int {
        play()
        val n = minOf(frames, room - waiting.size)
        val p = Pointer(address.toLong())
        repeat(n) { waiting += p.getFloat(it * 8L) }
        return n
    }
    @Synchronized override fun heard(): Long { play(); return kept.size + cleared }
    @Synchronized override fun pause() { play(); running = false }
    @Synchronized override fun resume() { play(); running = true }
    @Synchronized override fun clear() { play(); cleared += waiting.size; waiting.clear() }
    override fun report() = name
    override fun close() { closed = true }
}

class PcPlayerTest {
    @get:Rule val tmp = TemporaryFolder()
    private val outputs = CopyOnWriteArrayList<FakeOutput>()
    private var none = false
    private lateinit var out: SongOut
    private lateinit var player: PcPlayer

    @Before fun open() {
        Libraries.find()
        out = SongOut { rate, ahead, place ->
            if (none) throw DesktopException.Missing("none")
            FakeOutput(place ?: "out ${outputs.size + 1}", rate, ahead).also { outputs += it }
        }
        player = PcPlayer(out)
    }

    @After fun close() = player.close()

    /** A file of [ms] whose every sample is [level]. */
    private fun song(level: Float, ms: Int = 400, rate: Int = 44_100): MusicSong {
        val f = tmp.newFile("$level-$rate.wav")
        val n = rate * ms / 1000
        val b = ByteBuffer.allocate(44 + n * 4).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + n * 4).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(rate).putInt(rate * 4)
            .putShort(4).putShort(16).put("data".toByteArray()).putInt(n * 4)
        repeat(n * 2) { b.putShort((level * 32768).toInt().toShort()) }
        f.writeBytes(b.array())
        return MusicSong(f.name, f.path, "$level", "", "", "", null, 0, 0, ms.toLong(), 0)
    }

    private fun waitFor(what: String, seconds: Int = 10, done: () -> Boolean) {
        repeat(seconds * 100) { if (done()) return; Thread.sleep(10) }
        throw AssertionError("$what: ${player.now.index} ${player.now.playing} ${player.now.error} ${player.positionMs()} ${out.report()}")
    }

    /** How long each level sounded (ms), in order; silence and the short slopes at a cut left out. */
    private fun heard(rate: Int = 44_100): List<Pair<Float, Int>> {
        val l = ArrayList<Pair<Float, Int>>()
        for (s in outputs.flatMap { it.sounded }.filter { abs(it) > 0.01f }) {
            val v = Math.round(s * 100) / 100f
            if (l.lastOrNull()?.first == v) l[l.size - 1] = v to l.last().second + 1 else l += v to 1
        }
        return l.map { it.first to it.second * 1000 / rate }.filter { it.second > 5 }
    }

    @Test fun `a list plays to its end without a gap`() {
        player.play(listOf(song(0.25f), song(0.5f), song(0.75f)), 0)
        waitFor("the second") { player.now.index == 1 }
        waitFor("the end") { !player.now.playing }
        assertEquals(listOf(0.25f to 400, 0.5f to 400, 0.75f to 400), heard())
        val s = outputs.single().sounded
        val first = s.indexOfFirst { it > 0.01f }
        assertTrue("silence between two songs", s.subList(first, first + 3 * 17_640).none { abs(it) < 0.01f })
        assertEquals(2, player.now.index)
        player.toggle()
        waitFor("the last again") { heard().last().second > 450 }
    }

    @Test fun `a pause holds the place and a seek moves it`() {
        player.play(listOf(song(0.5f, 5000)), 0)
        waitFor("sound") { player.positionMs() > 200 }
        player.toggle()
        waitFor("pause") { !player.now.playing }
        Thread.sleep(50)
        val at = player.positionMs()
        val sounded = outputs.single().sounded.size
        Thread.sleep(200)
        assertEquals(at, player.positionMs())
        assertEquals(sounded, outputs.single().sounded.size)
        player.seek(4000)
        waitFor("the new place") { player.positionMs() == 4000L }
        player.toggle()
        waitFor("going on from there") { player.positionMs() in 4050..4900 }
        waitFor("the end") { !player.now.playing }
    }

    @Test fun `next and previous`() {
        player.play(listOf(song(0.25f, 9000), song(0.5f, 9000)), 0)
        waitFor("sound") { player.positionMs() > 50 }
        player.next()
        waitFor("the second") { player.now.index == 1 && player.positionMs() > 50 }
        player.next()   // (nothing after it)
        player.previous()
        waitFor("the first again") { player.now.index == 0 && player.positionMs() in 20..2000 }
        assertEquals(listOf(0.25f, 0.5f, 0.25f), heard().map { it.first })
    }

    @Test fun `a song of another rate opens the output again`() {
        player.play(listOf(song(0.25f, 300), song(0.5f, 300, 96_000)), 0)
        waitFor("the end") { !player.now.playing && player.now.index == 1 }
        assertEquals(listOf(44_100, 96_000), outputs.map { it.rate })
        assertTrue(outputs.dropLast(1).all { it.closed })
        assertEquals(300, outputs.last().sounded.count { it > 0.4f } / 96)
    }

    @Test fun `the song goes on when Windows plays elsewhere`() {
        player.play(listOf(song(0.5f, 5000)), 0)
        waitFor("sound") { player.positionMs() > 200 }
        val n = outputs.size
        val at = player.positionMs()
        outputs.last().lost = true
        waitFor("the new output") { outputs.size > n && outputs.last().sounded.size > 4410 }
        assertTrue("${player.positionMs()} after $at", player.positionMs() - at in 50..700)
        assertTrue("opened again 1" in out.report())
    }

    @Test fun `the song goes on at the output the user picks, also one picked while it stands still`() {
        player.play(listOf(song(0.5f, 5000)), 0)
        waitFor("sound") { player.positionMs() > 200 }
        val at = player.positionMs()
        out.goTo("headset")
        waitFor("the headset") { outputs.last().name == "headset" && outputs.last().sounded.size > 4410 }
        assertTrue("${player.positionMs()} after $at", player.positionMs() - at in 50..700)
        player.toggle()
        val stood = player.positionMs()
        out.goTo("speaker")
        player.toggle()
        waitFor("the speaker") { outputs.last().name == "speaker" && outputs.last().sounded.size > 4410 }
        assertTrue("${player.positionMs()} after $stood", player.positionMs() - stood in 50..700)
        assertTrue(outputs.dropLast(1).all { it.closed })
    }

    @Test fun `without an output the song waits and says so`() {
        none = true
        player.play(listOf(song(0.5f)), 0)
        waitFor("word of it") { player.now.error == PcPlayer.NO_OUTPUT && !player.now.playing }
        none = false
        player.toggle()
        waitFor("sound") { player.positionMs() > 50 }
    }

    @Test fun `a file that is no song is passed over`() {
        val bad = File(tmp.root, "bad.mp3").apply { writeText("no song") }
        player.play(listOf(song(0.25f, 200), song(0.5f, 200).copy(file = bad.path), song(0.75f, 200)), 0)
        waitFor("the end") { !player.now.playing && player.now.index == 2 }
        assertEquals(listOf(0.25f, 0.75f), heard().map { it.first })
    }

    @Test fun `repeat brings the list round, and one song again`() {
        player.repeat(RepeatMode.ALL)
        player.play(listOf(song(0.25f, 800), song(0.5f, 800)), 0)
        waitFor("the second") { player.now.index == 1 }
        waitFor("the first again") { player.now.index == 0 }
        player.repeat(RepeatMode.ONE)
        // (longer than the song is: it went on into itself)
        waitFor("the same once more") { heard().last().let { it.first == 0.25f && it.second > 1000 } }
        assertEquals(0, player.now.index)
        // (asked for: the other)
        player.next()
        waitFor("the second") { player.now.index == 1 }
    }

    @Test fun `shuffle keeps the song playing, and its end is the list's`() {
        val l = (1..6).map { song(it / 10f, 9000) }
        player.play(l, 2)
        player.shuffle(true)
        waitFor("shuffle") { player.now.shuffle }
        assertEquals(l[2], player.now.song)
        assertEquals(0, player.now.index)
        assertEquals(l.toSet(), player.now.queue.toSet())
        player.shuffle(false)
        waitFor("as it was") { !player.now.shuffle }
        assertEquals(l to 2, player.now.queue to player.now.index)
    }

    @Test fun `the sleep timer lets the song end and nothing follow`() {
        var hold = false
        var stopped = false
        player.held = { hold }
        player.stopped = { stopped = true }
        player.play(listOf(song(0.25f, 500), song(0.5f, 500)), 0)
        hold = true
        player.heldChanged()
        waitFor("the end") { stopped && !player.now.playing }
        assertEquals(listOf(0.25f), heard().map { it.first })
    }

    @Test fun `settings and secrets stay`() {
        val f = File(tmp.root, "d/settings")
        PcSettings(f).run { set("window", "1200x700"); set("folders", "C:\\음악\nD:\\a b"); set("gone", "x"); set("gone", null) }
        PcSettings(f).run {
            assertEquals("1200x700", get("window"))
            assertEquals("C:\\음악\nD:\\a b", get("folders"))
            assertEquals(null, get("gone"))
        }
        fun turn(b: ByteArray) = ByteArray(b.size) { (b[it].toInt() xor 0x55).toByte() }
        val v = PcVault(tmp.root, ::turn, ::turn)
        assertTrue(v.set("spotify", "secret"))
        assertEquals("secret", v["spotify"])
        assertTrue(tmp.root.walk().filter { it.isFile }.none { "secret" in it.readText() })
        v.set("spotify", null)
        assertEquals(null, v["spotify"])
        // (where nothing can be sealed, nothing is written down)
        assertTrue(!PcVault(File(tmp.root, "v"), { throw IllegalStateException() }, ::turn).set("a", "b") && !File(tmp.root, "v").exists())
    }

    @Test fun `Siren runs once and is called by the second start`() {
        val one = OnlyOne.of(tmp.root)!!
        assertEquals(null, OnlyOne.of(tmp.root))
        assertTrue(one.called())
        assertTrue(!one.called())
    }
}
