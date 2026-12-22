package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.ffi.DesktopException
import com.oneuibook.siren.next.core.ffi.SoundReadException
import com.oneuibook.siren.next.core.ffi.SoundSource
import com.oneuibook.siren.next.local.LocalSong
import com.sun.jna.Pointer
import com.oneuibook.siren.next.state.RepeatMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
internal class FakeOutput(override val name: String, val rate: Int, aheadMs: Int) : PcOutput {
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

/** A song's bytes from somewhere far: what is past [until] does not come. */
internal class Stream(private val bytes: ByteArray) : SoundSource {
    @Volatile var until = Int.MAX_VALUE
    @Volatile var opened = 0
    @Volatile var closed = 0
    override fun open(): ULong { opened++; return bytes.size.toULong() }
    override fun read(at: ULong, len: UInt): ByteArray {
        val from = at.toInt()
        val to = minOf(from + len.toInt(), bytes.size)
        if (to > until) throw SoundReadException.Failed("HTTP 403")
        return if (from >= to) ByteArray(0) else bytes.copyOfRange(from, to)
    }
    fun close() { closed++ }
}

class PcPlayerTest {
    @get:Rule val tmp = TemporaryFolder()
    private val outputs = CopyOnWriteArrayList<FakeOutput>()
    private var none = false
    private lateinit var out: SongOut
    private lateinit var player: PcPlayer
    private val streams = HashMap<String, Stream>()

    @Before fun open() {
        Libraries.find()
        out = SongOut { rate, ahead, place ->
            if (none) throw DesktopException.Missing("none")
            FakeOutput(place ?: "out ${outputs.size + 1}", rate, ahead).also { outputs += it }
        }
        player = PcPlayer(out) { s -> streams[s.ytm]?.let { PcPlayer.Sound.Bytes(it, it::close) } ?: PcPlayer.Sound.Path(s.uri) }
    }

    @After fun close() = player.close()

    /** A file of [ms] whose every sample is [level]. */
    private fun song(level: Float, ms: Int = 400, rate: Int = 44_100): LocalSong {
        val f = tmp.newFile("$level-$rate.wav")
        val n = rate * ms / 1000
        val b = ByteBuffer.allocate(44 + n * 4).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + n * 4).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(rate).putInt(rate * 4)
            .putShort(4).putShort(16).put("data".toByteArray()).putInt(n * 4)
        repeat(n * 2) { b.putShort((level * 32768).toInt().toShort()) }
        f.writeBytes(b.array())
        return LocalSong(0, f.path, "$level", "", "", 0, ms.toLong(), 0, 0, 0, "", net = f.name)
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
        player.play(listOf(song(0.25f, 200), song(0.5f, 200).copy(uri = bad.path), song(0.75f, 200)), 0)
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

    /** The same as a song of YouTube Music's. */
    private fun streamed(level: Float, ms: Int): Pair<LocalSong, Stream> {
        val f = song(level, ms)
        val id = "stream%05d".format(streams.size)
        val s = Stream(File(f.uri).readBytes()).also { streams[id] = it }
        return LocalSong.ofYtm(id, "$level", "", "", ms.toLong(), "") to s
    }

    @Test fun `the self check hears a stream without an output`() {
        val told = SelfCheck.samples(streamed(0.5f, 3000).second, 1000, 1)
        assertTrue(told, Regex("1\\d\\d\\d ms of 3000, 44100 Hz, loudest 0.50, first after \\d+ ms, ok").matches(told))
        val broken = streamed(0.25f, 3000).second.also { it.until = 0 }
        assertTrue(SelfCheck.samples(broken, 0, 1).contains("failed"))
    }

    @Test fun `streams and files play on from one to the other`() {
        val (a, bytes) = streamed(0.25f, 400)
        player.play(listOf(a, song(0.5f), streamed(0.75f, 400).first), 0)
        waitFor("the end") { !player.now.playing && player.now.index == 2 }
        assertEquals(listOf(0.25f to 400, 0.5f to 400, 0.75f to 400), heard())
        assertEquals(1 to 1, bytes.opened to bytes.closed)
    }

    @Test fun `a stream that breaks is asked for again where it was, then held there`() {
        val (a, bytes) = streamed(0.5f, 20_000)
        player.play(listOf(a, song(0.25f)), 0)
        waitFor("sound") { player.positionMs() > 200 }
        bytes.until = 0
        player.seek(12_000)
        waitFor("held") { player.now.error == PcPlayer.HELD }
        assertEquals(2, bytes.opened)
        assertEquals(0, player.now.index)
        assertFalse(player.now.playing)
        assertTrue("${player.positionMs()}", player.positionMs() in 11_900..13_000)
        bytes.until = Int.MAX_VALUE
        player.toggle()
        waitFor("going on from there") { player.now.playing && player.positionMs() in 12_100..14_000 }
        assertEquals(null, player.now.error)
    }

    @Test fun `songs join the queue at its end and right after the one playing`() {
        val (a, b, c) = listOf(song(0.25f, 700), song(0.5f, 300), song(0.75f, 300))
        player.play(listOf(a), 0)
        waitFor("sound") { player.positionMs() > 20 }
        player.add(listOf(c))
        player.insert(b)
        waitFor("the queue") { player.now.queue == listOf(a, b, c) }
        assertEquals(listOf(a, b, c), player.now.plain)
        waitFor("the end") { !player.now.playing && player.now.index == 2 }
        assertEquals(listOf(0.25f to 700, 0.5f to 300, 0.75f to 300), heard())
        player.play(listOf(a, b, c), 1)
        player.only()
        waitFor("the others gone") { player.now.queue == listOf(b) && player.now.index == 0 }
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
