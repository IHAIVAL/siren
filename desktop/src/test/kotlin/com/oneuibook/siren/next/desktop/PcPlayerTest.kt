package com.oneuibook.siren.next.desktop

import android.content.Context
import android.content.FilePreferences
import android.media.MediaDataSource
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.oneuibook.siren.next.desktop.ffi.DesktopException
import com.oneuibook.siren.next.local.Focus
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalPlayback
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.playback.PlayRouter
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.spotify.SpotifyAuth
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.RepeatMode
import com.sun.jna.Pointer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.EventQueue
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.math.abs

/** An output that hears in real time, as Windows does, and keeps what it heard. */
internal class FakeOutput(override val name: String, val rate: Int, aheadMs: Int, override val bits: Int = 0, override val usual: Boolean = true) : PcOutput {
    private val room = rate * aheadMs / 1000
    private val waiting = ArrayDeque<Float>()
    private val kept = ArrayList<Float>()
    val sounded: List<Float> @Synchronized get() = kept.toList()
    private var cleared = 0L
    private var running = true
    private var last = System.nanoTime()
    @Volatile override var lost = false
    @Volatile override var gone = false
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
internal class Stream(private val bytes: ByteArray) : MediaDataSource() {
    @Volatile var until = Int.MAX_VALUE
    @Volatile var opened = 0
    @Volatile var closed = 0
    override fun getSize(): Long { opened++; return bytes.size.toLong() }
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        val from = position.toInt()
        val to = minOf(from + size, bytes.size)
        if (to > until) throw IOException("HTTP 403")
        if (from >= to) return -1
        bytes.copyInto(buffer, offset, from, to)
        return to - from
    }
    override fun close() { closed++ }
}

/** The phone's player over this PC's output, with nothing asked of the network. Its calls go on the window's thread, as in the app. */
internal class Player(dir: File, val prefs: FilePreferences = FilePreferences(null), private val alone: AloneOutputs = WindowsAlone, private val radio: (seed: String?, page: String?) -> Pair<List<LocalSong>, String?>? = { _, _ -> null }) : AutoCloseable {
    val outputs = CopyOnWriteArrayList<FakeOutput>()
    @Volatile var none = false
    /** Outputs that are not plugged in. */
    @Volatile var away = emptySet<String>()
    val out = SongOut(alone) { rate, ahead, place ->
        if (none) throw DesktopException.Missing("none")
        val there = place?.takeIf { it !in away }
        FakeOutput(there ?: "out ${outputs.size + 1}", rate, ahead, usual = there == null).also { outputs += it }
    }
    val streams = HashMap<String, Stream>()
    /** The other files the user has: what a queue finds by its row. */
    val known = CopyOnWriteArrayList<LocalSong>()
    val store = PlayerStore()
    /** What the user was told. */
    val told = CopyOnWriteArrayList<String>()
    private val main = Handler(Looper.getMainLooper())
    private val broken = CopyOnWriteArraySet<String>()
    private val library = PcLibrary(File(dir, "library"), prefs) { "?" }
    lateinit var voices: PcVoices
    lateinit var local: LocalPlayback
    lateinit var play: PlayRouter

    init {
        Libraries.find()
        onWindow {
            voices = PcVoices(out)
            local = LocalPlayback(store, library, prefs,
                open = { t -> streams[t.ytm]?.let { s -> voices.stream { s } } ?: voices.file(t.uri) { broken += t.uri } },
                focus = object : Focus { override fun request() = true; override fun abandon() {} },
                clock = SystemClock::elapsedRealtime,
                quality = { t, done -> done(if (t.ytm != null) Quality("Opus", 256, 0, 48f) else null) },
                sound = LocalSound(prefs),
                later = { ms, f -> main.postDelayed(f, ms) })
            local.playable = { it.uri !in broken }
            local.onFailed = { told += "failed" }
            local.onUnreachable = { t -> told += "no song: ${t?.title}" }
            local.onStreamHeld = { told += "held" }
            local.radio = { seed, page, done -> Thread { val r = radio(seed.ytm, page); main.post { done(r?.first.orEmpty(), r?.second) } }.start() }
            voices.onNoOutput = { local.pauseNow(); local.sync(); told += "no output" }
            // (as makeLocal does)
            local.wired = out
            voices.onRules = { local.soundChanged(); local.queueChanged() }
            voices.onPulled = { picked -> if (picked) told += "pulled"; local.onNoisy() }
            voices.onShared = { told += "shared $it" }
            val web = SpotifyPc({ it.run() }, Nobody)
            val nowhere = Http { _, _, _, _ -> HttpResponse(404, "{}") }
            val spotify = SpotifyPlayback(store, SpotifyApi(SpotifyAuth(prefs, nowhere), prefs, nowhere), prefs, web,
                io = { it() }, later = { ms, f -> main.postDelayed(f, ms) }, clock = SystemClock::elapsedRealtime)
            play = PlayRouter(local, spotify, object : PlayRouter.Host {
                override fun main(job: () -> Unit) { this@Player.main.post(job) }
                override fun libraryRead() = true
                override fun file(e: Entry) = known.firstOrNull { it.trackId.value.endsWith(e.id) }
            })
        }
    }

    val track: String? get() = store.value.track?.title
    val playing: Boolean get() = store.value.playback.playing
    fun positionMs(): Long = store.value.playback.positionAt(SystemClock.elapsedRealtime())
    fun next(): List<String> = store.value.upNext.map { it.title }

    override fun close() { onWindow { if (local.owns) local.pauseNow(); voices.close() }; library.close() }

    override fun toString() = "$track ${if (playing) "plays" else "stands"} at ${positionMs()} ms, then ${next()}, told $told, ${out.report()}"

    private object Nobody : SpotifyPc.Backend {
        override val signedIn = false
        override fun token() = ""
        override fun expire() {}
        override fun refused() {}
        override fun returned(address: String) {}
    }
}

internal fun onWindow(f: () -> Unit) = EventQueue.invokeAndWait(f)

class PcPlayerTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var p: Player
    private val outputs get() = p.outputs

    @Before fun open() { Libraries.find(); p = Player(tmp.root) }
    @After fun close() = p.close()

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
        throw AssertionError("$what: $p")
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

    private fun play(list: List<LocalSong>, at: Int = 0) = onWindow { p.play.playLocal(list, at) }

    @Test fun `a list plays to its end without a gap`() {
        play(listOf(song(0.25f), song(0.5f), song(0.75f)))
        waitFor("the second") { p.track == "0.5" }
        waitFor("the end") { !p.playing }
        assertEquals(listOf(0.25f to 400, 0.5f to 400, 0.75f to 400), heard())
        val s = outputs.single().sounded
        val first = s.indexOfFirst { it > 0.01f }
        assertTrue("silence between two songs", s.subList(first, first + 3 * 17_640).none { abs(it) < 0.01f })
        assertEquals("0.75", p.track)
        onWindow { p.play.toggle() }
        waitFor("the last again") { heard().last().second > 450 }
    }

    @Test fun `a pause holds the place and a seek moves it`() {
        play(listOf(song(0.5f, 5000)))
        waitFor("sound") { p.positionMs() > 200 && p.playing }
        onWindow { p.play.toggle() }
        waitFor("pause") { !p.playing }
        Thread.sleep(600)   // (the fade out is heard to its end)
        val at = p.positionMs()
        val sounded = outputs.single().sounded.size
        Thread.sleep(200)
        assertEquals(at, p.positionMs())
        assertEquals(sounded, outputs.single().sounded.size)
        onWindow { p.play.seek(4000) }
        waitFor("the new place") { p.positionMs() == 4000L }
        onWindow { p.play.toggle() }
        waitFor("going on from there") { p.positionMs() in 4050..4900 }
        waitFor("the end") { !p.playing }
    }

    @Test fun `next and previous`() {
        play(listOf(song(0.25f, 9000), song(0.5f, 9000)))
        waitFor("sound") { p.voices.at() > 50 }
        onWindow { p.play.next() }
        waitFor("the second") { p.track == "0.5" && p.voices.at() in 50..2000 }
        onWindow { p.play.previous() }
        waitFor("the first again") { p.track == "0.25" && p.voices.at() in 20..2000 }
    }

    /** As the song is heard, not as it is shown. */
    private fun PcVoices.at(): Long { var ms = 0L; onWindow { ms = positionMs() }; return ms }

    @Test fun `a song of another rate opens the output again`() {
        play(listOf(song(0.25f, 300), song(0.5f, 300, 96_000)))
        waitFor("the end") { !p.playing && p.track == "0.5" }
        assertEquals(listOf(44_100, 96_000), outputs.map { it.rate })
        assertTrue(outputs.dropLast(1).all { it.closed })
        assertEquals(300, outputs.last().sounded.count { it > 0.4f } / 96)
    }

    @Test fun `the song goes on when Windows plays elsewhere`() {
        play(listOf(song(0.5f, 5000)))
        waitFor("sound") { p.voices.at() > 200 }
        val n = outputs.size
        val at = p.voices.at()
        outputs.last().lost = true
        waitFor("the new output") { outputs.size > n && outputs.last().sounded.size > 4410 }
        assertTrue("${p.voices.at()} after $at", p.voices.at() - at in 50..700)
        assertTrue("opened again 1" in p.out.report())
    }

    @Test fun `the song goes on at the output the user picks, also one picked while it stands still`() {
        play(listOf(song(0.5f, 5000)))
        waitFor("sound") { p.voices.at() > 200 }
        val at = p.voices.at()
        p.out.goTo("headset")
        waitFor("the headset") { outputs.last().name == "headset" && outputs.last().sounded.size > 4410 }
        assertTrue("${p.voices.at()} after $at", p.voices.at() - at in 50..700)
        onWindow { p.play.toggle() }
        waitFor("pause") { !p.playing }
        Thread.sleep(600)
        val stood = p.positionMs()
        p.out.goTo("speaker")
        onWindow { p.play.toggle() }
        waitFor("the speaker") { outputs.last().name == "speaker" && outputs.last().sounded.size > 4410 }
        assertTrue("${p.voices.at()} after $stood", p.voices.at() - stood in 50..700)
        assertTrue(outputs.dropLast(1).all { it.closed })
    }

    /** The song plays in the headset the user picked. */
    private fun inHeadset(): FakeOutput {
        p.out.goTo("headset")
        play(listOf(song(0.5f, 9000)))
        waitFor("sound") { p.voices.at() > 200 }
        return outputs.single().also { assertEquals("headset", it.name) }
    }

    @Test fun `the picked output pulled out, the song stands, goes on where Windows plays when asked, and back once it is there`() {
        // (whatever the setting for headphones says: it is no phone's jack)
        p.prefs.edit().putBoolean(LocalPlayback.PREF_UNPLUG, false).apply()
        val headset = inHeadset()
        p.away = setOf("headset")
        headset.gone = true; headset.lost = true
        waitFor("a stop") { !p.playing }
        Thread.sleep(300)
        assertEquals("nothing sounds by itself", listOf(headset), outputs.toList())
        assertEquals(listOf("pulled"), p.told.toList())
        val stood = p.positionMs()
        onWindow { p.play.toggle() }
        waitFor("Windows' own") { outputs.last().usual && p.voices.at() > stood + 50 }
        assertTrue("${p.voices.at()} after $stood", p.voices.at() - stood < 700)
        // (still away: it stays where it is)
        p.out.back()
        Thread.sleep(200)
        assertTrue(p.playing && outputs.last().usual)
        p.away = emptySet()
        p.out.back()
        waitFor("the headset again") { outputs.last().run { name == "headset" && sounded.size > 4410 } }
        assertTrue(p.playing && outputs.dropLast(1).all { it.closed })
        val n = outputs.size
        p.out.back()
        Thread.sleep(200)
        assertEquals("there already", n, outputs.size)
        assertEquals(listOf("pulled"), p.told.toList())
    }

    @Test fun `the picked output pulled out in a pause, one press plays where Windows does`() {
        val headset = inHeadset()
        onWindow { p.play.toggle() }
        waitFor("pause") { !p.playing }
        Thread.sleep(600)
        val stood = p.positionMs()
        p.away = setOf("headset")
        headset.gone = true; headset.lost = true
        Thread.sleep(200)
        onWindow { p.play.toggle() }
        waitFor("Windows' own") { outputs.last().usual && p.voices.at() > stood + 50 }
        assertTrue("${p.voices.at()} after $stood", p.playing && p.voices.at() - stood < 700)
        assertTrue(p.told.isEmpty())
    }

    @Test fun `the picked output that goes while it is opened again does not leave the song to the speakers`() {
        val headset = inHeadset()
        // (it was still there when it was asked for)
        p.away = setOf("headset")
        headset.lost = true
        waitFor("a stop") { !p.playing }
        Thread.sleep(200)
        assertEquals(listOf("pulled"), p.told.toList())
        assertTrue(outputs.drop(1).all { it.closed && it.sounded.isEmpty() })
        onWindow { p.play.toggle() }
        waitFor("Windows' own") { outputs.last().run { usual && sounded.size > 4410 } }
    }

    @Test fun `without an output the song waits and says so`() {
        p.none = true
        play(listOf(song(0.5f), song(0.25f)))
        waitFor("word of it") { p.told.toList() == listOf("no output") && !p.playing }
        Thread.sleep(300)
        assertEquals("0.5", p.track)
        p.none = false
        onWindow { p.play.toggle() }
        waitFor("sound") { p.voices.at() > 50 }
    }

    @Test fun `a file that is no song is passed over`() {
        val bad = File(tmp.root, "bad.mp3").apply { writeText("no song") }
        play(listOf(song(0.25f, 200), song(0.5f, 200).copy(uri = bad.path), song(0.75f, 200)))
        waitFor("the end") { !p.playing && p.track == "0.75" }
        assertEquals(listOf(0.25f, 0.75f), heard().map { it.first })
    }

    @Test fun `the first file tapped on may be none, and the next one plays`() {
        val bad = File(tmp.root, "bad.mp3").apply { writeText("no song") }
        play(listOf(song(0.5f, 200).copy(uri = bad.path), song(0.75f, 5000)))
        waitFor("word of it") { p.told.isNotEmpty() }
        waitFor("the next") { p.track == "0.75" && p.voices.at() > 50 }
    }

    @Test fun `repeat brings the list round, and one song again`() {
        play(listOf(song(0.25f, 800), song(0.5f, 800)))
        onWindow { p.play.cycleRepeat() }
        assertEquals(RepeatMode.ALL, p.store.value.repeat)
        waitFor("the second") { p.track == "0.5" }
        waitFor("the first again") { p.track == "0.25" }
        onWindow { p.play.cycleRepeat() }
        assertEquals(RepeatMode.ONE, p.store.value.repeat)
        // (longer than the song is: it went on into itself)
        waitFor("the same once more") { heard().last().let { it.first == 0.25f && it.second > 1000 } }
        assertEquals("0.25", p.track)
        // (asked for: the other)
        onWindow { p.play.next() }
        waitFor("the second") { p.track == "0.5" }
    }

    @Test fun `shuffle keeps the song playing, and its end is the list's`() {
        val l = (1..6).map { song(it / 10f, 9000) }
        play(l, 2)
        onWindow { p.play.toggleShuffle() }
        waitFor("shuffle") { p.store.value.shuffle && p.next().size == 5 }
        assertEquals("0.3", p.track)
        assertEquals(l.map { it.title }.toSet() - "0.3", p.next().toSet())
        onWindow { p.play.toggleShuffle() }
        waitFor("as it was") { !p.store.value.shuffle }
        assertEquals(listOf("0.4", "0.5", "0.6"), p.next())
        assertEquals("0.3", p.track)
    }

    @Test fun `the sleep timer lets the song end and nothing follow`() {
        play(listOf(song(0.25f, 900), song(0.5f, 500)))
        onWindow { p.play.sleep.stopAtEndOfSong(Context(tmp.root)) }
        waitFor("sound") { p.voices.at() > 20 }
        waitFor("the end") { !p.playing }
        Thread.sleep(300)
        assertEquals(listOf(0.25f), heard().map { it.first })
    }

    /** The same as a song of YouTube Music's. */
    private fun streamed(level: Float, ms: Int): Pair<LocalSong, Stream> {
        val f = song(level, ms)
        val id = "stream%05d".format(p.streams.size)
        val s = Stream(File(f.uri).readBytes()).also { p.streams[id] = it }
        return LocalSong.ofYtm(id, "$level", "", "", ms.toLong(), "") to s
    }

    @Test fun `the self check hears a stream without an output`() {
        val (_, whole) = streamed(0.5f, 3000)
        val told = SelfCheck.samples(Bytes { whole }, 1000, 1)
        assertTrue(told, Regex("1\\d\\d\\d ms of 3000, 44100 Hz, loudest 0.50, first after \\d+ ms, ok").matches(told))
        val broken = streamed(0.25f, 3000).second.also { it.until = 0 }
        assertTrue(SelfCheck.samples(Bytes { broken }, 0, 1).contains("failed"))
        // (nobody gave an address)
        assertTrue(SelfCheck.samples(Bytes { null }, 0, 1).contains("failed"))
    }

    @Test fun `streams and files play on from one to the other`() {
        onWindow { p.prefs.edit().putBoolean("autoplay", false).apply() }
        val (a, bytes) = streamed(0.25f, 400)
        play(listOf(a, song(0.5f), streamed(0.75f, 400).first))
        waitFor("the end") { !p.playing && p.track == "0.75" }
        assertEquals(listOf(0.25f to 400, 0.5f to 400, 0.75f to 400), heard())
        waitFor("the first let go") { bytes.closed == 1 }
        assertEquals(1, bytes.opened)
    }

    @Test fun `a stream that breaks is asked for again where it was, then held there`() {
        val (a, bytes) = streamed(0.5f, 20_000)
        play(listOf(a, song(0.25f)))
        waitFor("sound") { p.voices.at() > 200 }
        bytes.until = 0
        onWindow { p.play.seek(12_000) }
        waitFor("held") { "held" in p.told }
        assertEquals("0.5", p.track)
        assertFalse(p.playing)
        assertTrue("${p.positionMs()}", p.positionMs() in 11_900..13_000)
        bytes.until = Int.MAX_VALUE
        onWindow { p.play.toggle() }
        waitFor("going on from there") { p.playing && p.voices.at() in 12_100..14_000 }
    }

    @Test fun `songs join the queue at its end and right after the one playing`() {
        val (a, b, c) = listOf(song(0.25f, 700), song(0.5f, 300), song(0.75f, 300))
        p.known += listOf(a, b, c)
        fun row(s: LocalSong) = Entry.fromItem(LocalLibrary.item(s))!!
        play(listOf(a))
        waitFor("sound") { p.voices.at() > 20 }
        onWindow { p.play.enqueue(row(c), next = false); p.play.enqueue(row(b), next = true) }
        waitFor("the queue") { p.next() == listOf("0.5", "0.75") }
        waitFor("the end") { !p.playing && p.track == "0.75" }
        assertEquals(listOf(0.25f, 0.5f, 0.75f), heard().map { it.first })
    }

    /** Audit 12-25 BROWSE1-1: picked rows or an album put next play in their order. */
    @Test fun `several songs put next play in their order`() {
        val l = listOf(song(0.25f, 700), song(0.5f, 300), song(0.75f, 300), song(0.9f, 300))
        p.known += l
        val rows = l.map { Entry.fromItem(LocalLibrary.item(it))!! }
        play(listOf(l[0], l[3]))
        waitFor("sound") { p.voices.at() > 20 }
        onWindow { p.play.enqueueAll(rows.subList(1, 3), next = true) }
        waitFor("the queue") { p.next() == listOf("0.5", "0.75", "0.9") }
        waitFor("the end") { !p.playing && p.track == "0.9" }
        assertEquals(listOf(0.25f, 0.5f, 0.75f, 0.9f), heard().map { it.first })
    }

    @Test fun `the app's volume is over the song's own, at once`() {
        play(listOf(song(0.8f, 5000)))
        waitFor("sound") { p.voices.at() > 400 }
        onWindow { p.voices.level = 0.25f; p.local.soundChanged() }
        waitFor("quieter") { heard().last().first == 0.2f }
        onWindow { p.voices.level = 1f; p.local.soundChanged() }
        waitFor("as before") { heard().last().first == 0.8f }
    }

    @Test fun `the balance takes from one ear, at once`() {
        // (the made-up output keeps what the left ear hears)
        fun lean(to: Int) = onWindow { p.prefs.edit().putInt(LocalSound.PREF_BALANCE, to).apply(); p.local.soundChanged() }
        play(listOf(song(0.8f, 8000)))
        waitFor("sound") { p.voices.at() > 400 }
        lean(50)
        waitFor("half of it left") { heard().last().first == 0.4f }
        lean(-100)
        waitFor("the left alone, as loud as it was") { heard().last().first == 0.8f }
        lean(100)
        waitFor("nothing at the left") { outputs.single().sounded.takeLast(2000).all { abs(it) < 0.001f } }
        assertTrue(p.playing)
    }

    @Test fun `the queue is there again at the next start, not playing`() {
        play(listOf(streamed(0.25f, 5000).first, streamed(0.5f, 5000).first, streamed(0.75f, 5000).first), 1)
        waitFor("sound") { p.voices.at() > 500 }
        onWindow { p.local.pauseNow(); p.local.saveState(true) }
        val at = p.positionMs()
        val before = p
        p = Player(tmp.newFolder("again"), before.prefs)
        p.streams += before.streams
        before.close()
        onWindow { p.local.restore() }
        assertEquals("0.5" to listOf("0.75"), p.track to p.next())
        assertFalse(p.playing)
        assertTrue("${p.positionMs()} for $at", abs(p.positionMs() - at) < 100)
        assertTrue(outputs.isEmpty())
        onWindow { p.play.toggle() }
        waitFor("going on from there") { p.voices.at() in at + 50..at + 2000 }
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
        assertEquals(OnlyOne.Call.SHOW, one.called())
        assertNull(one.called())
    }
}
