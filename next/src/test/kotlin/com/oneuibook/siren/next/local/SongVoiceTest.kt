package com.oneuibook.siren.next.local

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioTrack
import android.net.Uri
import android.os.Looper
import com.oneuibook.siren.next.output.ExactTest
import com.oneuibook.siren.next.output.FakeWired
import com.oneuibook.siren.next.output.HardwareOut
import com.oneuibook.siren.next.output.SignalFacts
import com.oneuibook.siren.next.output.WiredLossless
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.AudioDeviceInfoBuilder
import org.robolectric.shadows.ShadowAudioTrack
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList

/** Songs through the core and [SongOut] into an AudioTrack that takes its samples at the pace a phone's does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [SongVoiceTest.Track::class])
class SongVoiceTest {
    /** Plays what it is given by the clock, four times as fast as a phone, and keeps it. */
    @Implements(AudioTrack::class)
    class Track : ShadowAudioTrack() {
        private var rate = 0
        private var head = 0L
        private var since = 0L
        private var on = false
        private var inside = 0L
        private var device: AudioDeviceInfo? = null
        init { made += this }

        private fun now(): Long {
            if (on) {
                val t = System.nanoTime()
                val go = minOf(inside, head + (t - since) * rate * SPEED / 1_000_000_000)
                since = t
                head = go
            }
            return head
        }

        @Implementation fun write(audioData: ByteBuffer, sizeInBytes: Int, writeMode: Int): Int = synchronized(this) {
            val room = (rate * 120L / 1000 - (inside - now())).coerceAtLeast(0).toInt()
            val n = minOf(room, sizeInBytes / 8)
            val b = audioData.duplicate().order(ByteOrder.nativeOrder())
            val f = FloatArray(n * 2) { b.float }
            audioData.position(audioData.position() + n * 8)
            inside += n
            synchronized(heard) { f.forEach(heard::add) }
            n * 8
        }

        @Implementation override fun play() { synchronized(this) { rate = shadowed().sampleRate; rates += rate; log += "play $rate"; since = System.nanoTime(); on = true } }
        @Implementation fun pause() { synchronized(this) { now(); on = false } }
        @Implementation public override fun flush() { synchronized(this) { head = 0; inside = 0; flushes++ } }
        @Implementation override fun getPlaybackHeadPosition(): Int = synchronized(this) { now().toInt() }
        @Implementation fun setPreferredDevice(d: AudioDeviceInfo?): Boolean { device = d; return true }
        @Implementation override fun getRoutedDevice(): AudioDeviceInfo? = device
        @Implementation fun getUnderrunCount(): Int = 0

        @org.robolectric.annotation.RealObject lateinit var real: AudioTrack
        private fun shadowed() = real
        /** (in [made] a moment before it is told whose shadow it is) */
        val known get() = ::real.isInitialized
        fun device() = device
    }

    companion object {
        const val SPEED = 4
        const val RATE = 44_100
        val made = CopyOnWriteArrayList<Track>()
        val heard = ArrayList<Float>()
        val rates = CopyOnWriteArrayList<Int>()
        @Volatile var flushes = 0
        /** The outputs started, and what else a test puts in between. */
        val log = CopyOnWriteArrayList<String>()
    }

    @get:Rule val dir = TemporaryFolder()
    private val c: Context = RuntimeEnvironment.getApplication()
    private val voices = ArrayList<Voice>()

    @Before fun clean() { synchronized(heard) { heard.clear() }; SongOut.prefer(null) }
    @After fun away() { voices.forEach { it.release() }; SongOut.prefer(null); SongOut.routed = null; FakeWired.end(); settle() }

    /** A WAV file of [frames] frames, [first] and on: sample n is n, scaled so that each is a number of its own. */
    private fun wav(name: String, first: Int, frames: Int, rate: Int = RATE): File {
        val b = ByteBuffer.allocate(44 + frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + frames * 4).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(2).putInt(rate).putInt(rate * 4).putShort(4).putShort(16).put("data".toByteArray()).putInt(frames * 4)
        for (i in 0 until frames) { b.putShort(sample(first + i)); b.putShort((-sample(first + i)).toShort()) }
        return dir.newFile(name).apply { writeBytes(b.array()) }
    }

    private fun sample(n: Int): Short = (n % 30_000 + 1).toShort()

    private fun song(f: File) = LocalSong(1, Uri.fromFile(f).toString(), "Song", "Artist", "Album", 7L, 1000L, 1, 0, 1, "lalbum:7", art = "")

    private class Heard { var ready = false; var ended = false; var failed = false }

    private fun open(f: File, seekTo: Long = 0): Pair<Voice, Heard> {
        val v = SongVoice.open(c, song(f))!!
        voices += v
        val h = Heard()
        v.prepare(seekTo, true, { h.ready = true }, { h.ended = true }, { h.failed = true })
        until { h.ready || h.failed }
        return v to h
    }

    private fun until(what: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!what()) {
            check(System.nanoTime() < end) { "nothing came in ten seconds" }
            Thread.sleep(2)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /** The output came to rest. */
    private fun settle() { var n = -1; until { val now = synchronized(heard) { heard.size }; (n == now).also { n = now; Thread.sleep(60) } } }

    /** The numbers of the left samples heard, silence left out; the right one is their opposite. */
    private fun numbers(): List<Int> = synchronized(heard) {
        (0 until heard.size / 2).mapNotNull { i ->
            val l = Math.round(heard[i * 2] * 32768)
            // (one off while it comes up after a seek: halves round one way)
            assertEquals(-l.toFloat(), Math.round(heard[i * 2 + 1] * 32768).toFloat(), 1f)
            l.takeIf { it != 0 }
        }
    }

    @Test fun aFileIsHeardToTheSampleAndThenOver() {
        val (v, h) = open(wav("a.wav", 0, 20_000))
        assertEquals(453L, v.duration)
        assertFalse(v.playing)
        v.start()
        assertTrue(v.playing)
        until { h.ended }
        assertEquals((1..20_000).toList(), numbers())
        assertFalse(v.playing)
        assertEquals(453L, v.position)
        assertFalse(h.failed)
    }

    @Test fun theNextSongFollowsWithoutAGap() {
        val (a, ha) = open(wav("a.wav", 0, 12_000))
        val (b, hb) = open(wav("b.wav", 12_000, 12_000))
        assertTrue(a.follow(b))
        a.start()
        until { ha.ended }
        assertTrue("it started by itself", b.playing)
        until { hb.ended }
        assertEquals((1..24_000).toList(), numbers())
    }

    /** The output runs on for a moment after a song's end and then rests: a song started just then is heard all the same. */
    @Test fun aSongStartedWhileTheOutputComesToRestPlays() {
        val waits = listOf(0L, 5, 10, 15, 20, 25, 30, 35, 40, 50, 60, 80)
        for (wait in waits) {
            val (a, ha) = open(wav("a$wait.wav", 0, 3_000))
            val (b, hb) = open(wav("b$wait.wav", 3_000, 3_000))
            a.start()
            until { ha.ended }
            Thread.sleep(wait)
            b.start()
            until { hb.ended }
            a.release(); b.release()
        }
        assertEquals(waits.size * 6_000, numbers().size)
    }

    @Test fun aPauseHoldsTheOutputAndTheSongGoesOnThere() {
        val (v, h) = open(wav("a.wav", 0, 28_000))
        v.start()
        until { v.position > 100 }
        v.pause()
        assertFalse(v.playing)
        val at = v.position
        Thread.sleep(80)
        assertEquals("the output stands still", at, v.position)
        v.start()
        until { h.ended }
        assertEquals("nothing lost, nothing twice", (1..28_000).toList(), numbers())
    }

    /** docs/WIRED_LOSSLESS_PLAN.md 13.2: [HardwareOut] asks with what the track was opened with, off the output's thread. */
    @Test fun whatTheOutputWasOpenedWithIsAskedAsTheTrackWas() {
        val asked = CopyOnWriteArrayList<HardwareOut.Ask>()
        val on = CopyOnWriteArrayList<String>()
        HardwareOut.test = { asked += it; on += Thread.currentThread().name; SignalFacts.Opened(384_000, android.media.AudioFormat.ENCODING_PCM_32BIT, 2) }
        try {
            assertNull("nothing sounds", HardwareOut.now())
            val (v, _) = open(wav("a.wav", 0, 40_000))
            v.start()
            until { asked.isNotEmpty() && v.position > 0 }
            assertEquals(RATE, asked.first().hz)
            assertEquals(LocalVoice.session(c), asked.first().session)
            assertEquals("Siren sent it nowhere", 0, asked.first().device)
            assertTrue("$on", on.none { it == "siren-output" })
            val n = asked.size
            assertEquals(384_000, HardwareOut.now(60_000)?.hz)
            assertEquals("told again without asking", n, asked.size)
            v.pause()
            assertNull("the output rests", HardwareOut.now(60_000))
        } finally { HardwareOut.test = null }
    }

    /** No such library here: not known, and the song plays. */
    @Test fun withoutTheLibraryItIsNotKnown() {
        assertNull(HardwareOut.read(HardwareOut.Ask(1, RATE, 5)))
        HardwareOut.test = { SignalFacts.Opened(48_000, 2, 2, device = 9) }
        try {
            assertNull("another output than the track's", HardwareOut.read(HardwareOut.Ask(1, RATE, 5, routed = 3)))
            assertEquals(48_000, HardwareOut.read(HardwareOut.Ask(1, RATE, 5, routed = 9))?.hz)
        } finally { HardwareOut.test = null }
        assertEquals(listOf(android.media.AudioFormat.ENCODING_PCM_16BIT, android.media.AudioFormat.ENCODING_PCM_FLOAT, android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED,
            android.media.AudioFormat.ENCODING_PCM_32BIT, 0, 0), listOf(1, 2, 3, 4, 5, -1).map(HardwareOut::encoding))
    }

    @Test fun aSeekWhilePausedForgetsWhatTheOutputHeld() {
        val (v, h) = open(wav("a.wav", 0, 28_000))
        v.start()
        until { v.position > 100 }
        v.pause()
        val before = flushes
        v.seekTo(500)
        assertEquals(500L, v.position)
        assertTrue(flushes > before)
        v.start()
        until { h.ended }
        assertEquals("to its last sample", 28_000, numbers().last())
    }

    @Test fun anotherRateOpensTheOutputAgain() {
        rates.clear()
        val (a, ha) = open(wav("a.wav", 0, 8_000))
        val (b, hb) = open(wav("b.wav", 8_000, 8_000, rate = 48_000))
        assertTrue(a.follow(b))
        a.start()
        until { ha.ended && hb.ended }
        assertEquals((1..16_000).toList(), numbers())
        assertEquals(listOf(RATE, 48_000), rates.filterIndexed { i, r -> i == 0 || r != rates[i - 1] }.takeLast(2))
    }

    @Test fun itsLevelsAreTheSamples() {
        val (v, h) = open(wav("a.wav", 0, 8_000))
        v.setVolume(0.5f, 0.25f)
        v.start()
        until { h.ended }
        val (l, r) = synchronized(heard) { val i = heard.indexOfFirst { it != 0f }; heard[i + 8_000] to heard[i + 8_001] }
        assertEquals(-2f, l / r, 0.001f)
    }

    /** What the core can't read goes to the phone's own player. */
    @Test fun anUnknownFormatIsThePhonesPlayers() {
        val f = dir.newFile("a.wma").apply { writeBytes(ByteArray(5000) { (it * 7).toByte() }) }
        org.robolectric.shadows.ShadowMediaPlayer.addMediaInfo(org.robolectric.shadows.util.DataSource.toDataSource(c, Uri.fromFile(f)),
            org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(5000, 0))
        val (v, h) = open(f)
        assertTrue(h.ready)
        assertEquals("MediaPlayer's own length", 5000L, v.duration)
        v.start()
        assertTrue(v.playing)
    }

    @Test fun aFileThatIsNotThereIsNoVoice() = assertNull(SongVoice.open(c, song(File(dir.root, "gone.flac"))))

    @Test fun thePickedOutputTakesTheSongPlayingAndTheNext() {
        val buds = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP).build()
        val (v, h) = open(wav("a.wav", 0, 28_000))
        v.start()
        until { v.position > 50 }
        assertTrue(SongOut.prefer(buds))
        assertSame(buds, SongOut.playsTo())
        until { h.ended }
        val (w, _) = open(wav("b.wav", 0, 20_000, rate = 48_000))
        w.start()
        until { w.position > 50 }
        assertSame("a new AudioTrack too", buds, made.last().device())
    }

    // ---------------------------------------------------------------- 유선 무손실 (docs/WIRED_LOSSLESS_PLAN.md 13.3)

    /** All of a song of [n] frames ([wav] counts to 30,000 and starts again). */
    private fun all(n: Int) = (0 until n).map { sample(it).toInt() }

    private val wide = android.media.AudioFormat.ENCODING_PCM_32BIT

    /** The switch on, a USB device there that opens as [opened] says (null: as it is asked). */
    private fun wired(opened: Int? = null, here: () -> Boolean = { true }): FakeWired {
        log.clear()
        HardwareOut.test = { a -> log += "measure ${a.hz}"; SignalFacts.Opened(if (a.wired) opened ?: a.hz else 48_000, wide, 2) }
        return FakeWired(usb = 0, log = log).also { FakeWired.start(it, here = here); HardwareOut.io.submit {}.get() }
    }

    private fun session() = made.last { it.known }.real.audioSessionId
    private val state get() = WiredLossless.state.value

    @Test fun wiredLosslessAsksThenOpensThenMeasures() {
        wired()
        val (v, h) = open(wav("a.wav", 0, 60_000))
        v.start()
        until { state.opened != null && state.plain }
        assertEquals(listOf("choose 44100", "play 44100", "measure 44100"), log.take(3))
        assertTrue("$state", WiredLossless.badge(state, com.oneuibook.siren.next.state.Quality("FLAC", 0, 16, 44.1f)))
        assertTrue("no equalizer is told of it", session() != LocalVoice.session(c))
        assertEquals("not a sample changed", true, SongOut.untouched())
        until { h.ended }
        assertEquals(all(60_000), numbers())
        // a DAC that changes its rate swallows some of the first sound: that is silence, and no part of the song
        val first = synchronized(heard) { heard.indexOfFirst { it != 0f } / 2 }
        assertTrue("$first", first in 6_600..6_700)
        assertEquals(v.duration, v.position)
    }

    /** docs/WIRED_LOSSLESS_PLAN.md 14: the signal path page's tone never sounds under a song, nor does a song go its way. */
    @Test fun aSongWaitsUntilTheBitPerfectTestIsOver() {
        val p = wired()
        val out = object : ExactTest.Out {
            override fun write(b: ByteBuffer): Int { val n = minOf(b.remaining(), 4096); b.position(b.position() + n); all += n; return n }
            var all = 0L
            override fun played() = all / 8
            override fun routed() = 0
            override fun opened() = p.held?.let { SignalFacts.Opened(it.hz, it.encoding, 2) }
            override fun close() { log += "tone closed" }
        }
        ExactTest.start(object : ExactTest.Phone {
            override fun busy() = false
            override fun song() = false
            override fun focus(lost: () -> Unit) = true
            override fun unfocus() { log += "test over" }
            override fun volume() = 5 to 15
            override fun open(o: SignalFacts.Offer, device: Int) = out
        })
        try {
            val (v, h) = open(wav("a.wav", 0, 40_000))
            ExactTest.press(SignalFacts.Wired(0, "USB-C DAC", usb = true, rates = listOf(44_100), encodings = listOf(wide), offers = FakeWired.RHODIUM))
            until { ExactTest.state.value.stage == ExactTest.Stage.TONE }
            v.start()
            until { state.opened != null && state.plain }
            assertEquals(listOf("force 44100 32 exact", "tone closed", "clear", "test over", "choose 44100", "play 44100", "measure 44100"), log.take(7))
            assertEquals(ExactTest.Stop.SOUND, ExactTest.state.value.results.single().tone!!.stopped)
            assertFalse("nothing of it is left on the phone", p.held!!.exact)
            until { h.ended }
            assertEquals("the song is heard whole", all(40_000), numbers())
        } finally { ExactTest.start(null) }
    }

    @Test fun thePlaceInTheSongKnowsNothingOfTheSilenceBeforeIt() {
        wired()
        val (v, h) = open(wav("a.wav", 0, 40_000), seekTo = 300)
        v.start()
        val seen = ArrayList<Long>()
        until { seen += v.position; h.ended }
        assertTrue("never back, never before where it began: $seen", seen.first() == 300L && seen.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test fun songsAtTheSameRateStillJoinWithoutAGap() {
        wired()
        val (a, ha) = open(wav("a.wav", 0, 12_000))
        val (b, hb) = open(wav("b.wav", 12_000, 12_000))
        assertTrue(a.follow(b))
        a.start()
        until { ha.ended && hb.ended }
        assertEquals((1..24_000).toList(), numbers())
        assertEquals("one output", 1, log.count { it.startsWith("play") })
        synchronized(heard) {
            val i = (heard.indexOfFirst { it != 0f }) / 2
            assertTrue("no silence between them", (i until i + 24_000).all { heard[it * 2] != 0f })
        }
    }

    @Test fun anotherRateIsAskedForBeforeItsOutputIsOpened() {
        wired()
        val (a, ha) = open(wav("a.wav", 0, 8_000))
        val (b, hb) = open(wav("b.wav", 8_000, 8_000, rate = 48_000))
        assertTrue(a.follow(b))
        a.start()
        until { ha.ended && hb.ended }
        assertEquals((1..16_000).toList(), numbers())
        assertEquals(listOf("choose 44100", "play 44100", "choose 48000", "play 48000"), log.filter { !it.startsWith("measure") }.take(4))
    }

    @Test fun aRateThatIsNotOfferedPlaysAsEver() {
        val p = wired()
        val (v, h) = open(wav("a.wav", 0, 16_000, rate = 88_200))
        v.start()
        until { h.ended }
        assertEquals((1..16_000).toList(), numbers())
        assertEquals("no other rate is tried", listOf("play 88200"), log.filter { !it.startsWith("measure") && it != "clear" })
        assertEquals(WiredLossless.Why.RATE, state.why)
        assertEquals(LocalVoice.session(c), session())
        assertNull(p.held)
    }

    @Test fun aRefusedOutputPlaysAsEver() {
        wired().takes = false
        val (v, h) = open(wav("a.wav", 0, 16_000))
        v.start()
        until { h.ended }
        assertEquals((1..16_000).toList(), numbers())
        assertEquals(LocalVoice.session(c), session())
        assertEquals(WiredLossless.Why.FAILED, state.why)
        assertNull("refused", state.failed!!.opened)
    }

    @Test fun anOutputAtAnotherRateGoesBackToOrdinaryPlaybackWithNothingLost() {
        val p = wired(opened = 384_000)
        val (v, h) = open(wav("a.wav", 0, 160_000))
        v.start()
        until { state.failed != null && !state.acting }
        assertEquals(384_000, state.failed!!.opened?.hz)
        assertNull("nothing is left asked for", p.held)
        until { h.ended }
        assertEquals("to the sample", 160_000, numbers().size)
        assertEquals(LocalVoice.session(c), session())
        assertEquals(1, log.count { it.startsWith("choose") })
    }

    @Test fun theSwitchTurnedWhileASongPlaysTakesItThere() {
        val p = wired()
        FakeWired.start(p, on = false)
        val (v, h) = open(wav("a.wav", 0, 120_000))
        v.start()
        until { v.position > 200 }
        assertFalse(state.acting)
        assertEquals(LocalVoice.session(c), session())
        WiredLossless.set(true)
        until { state.acting && state.opened != null }
        assertTrue(session() != LocalVoice.session(c))
        WiredLossless.set(false)
        until { !state.acting && p.held == null && session() == LocalVoice.session(c) }
        until { h.ended }
        assertEquals("the song goes on where it was", all(120_000), numbers())
    }

    @Test fun whatIsPausedLetsGoAtOnceWhenAnotherSourcePlays() {
        var here = true
        val p = wired(here = { here })
        val (v, h) = open(wav("a.wav", 0, 40_000))
        v.start()
        until { state.acting && v.position > 100 }
        v.pause()
        val at = v.position
        here = false
        WiredLossless.look()
        until { p.held == null && !state.acting }
        assertEquals("a Spotify song plays now", WiredLossless.Why.SONG, state.why)
        here = true
        assertEquals(at, v.position)
        v.start()
        until { h.ended }
        val n = numbers()
        assertEquals("the rest of the song, to its last sample", 40_000 % 30_000, n.last())
        assertTrue("${n.size}", n.size in 40_000..40_000 + 44 * 140)
    }

    @Test fun whatSirenChangesIsSeen() {
        wired()
        val (v, _) = open(wav("a.wav", 0, 1_200_000))
        v.start()
        until { state.plain }
        v.setVolume(0.5f, 0.5f)
        until { SongOut.untouched() == false }
        assertTrue("not at once: the soft edge of a pause is no reason to blink", state.plain)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(2))
        until { !state.plain }
        v.setVolume(1f, 1f)
        until { state.plain }
    }
}
