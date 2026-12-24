package com.oneuibook.siren.next.local

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioTrack
import android.net.Uri
import android.os.Looper
import com.oneuibook.siren.next.output.HardwareOut
import com.oneuibook.siren.next.output.SignalFacts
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

        @Implementation override fun play() { synchronized(this) { rate = shadowed().sampleRate; rates += rate; since = System.nanoTime(); on = true } }
        @Implementation fun pause() { synchronized(this) { now(); on = false } }
        @Implementation public override fun flush() { synchronized(this) { head = 0; inside = 0; flushes++ } }
        @Implementation override fun getPlaybackHeadPosition(): Int = synchronized(this) { now().toInt() }
        @Implementation fun setPreferredDevice(d: AudioDeviceInfo?): Boolean { device = d; return true }
        @Implementation override fun getRoutedDevice(): AudioDeviceInfo? = device
        @Implementation fun getUnderrunCount(): Int = 0

        @org.robolectric.annotation.RealObject lateinit var real: AudioTrack
        private fun shadowed() = real
        fun device() = device
    }

    companion object {
        const val SPEED = 4
        const val RATE = 44_100
        val made = CopyOnWriteArrayList<Track>()
        val heard = ArrayList<Float>()
        val rates = CopyOnWriteArrayList<Int>()
        @Volatile var flushes = 0
    }

    @get:Rule val dir = TemporaryFolder()
    private val c: Context = RuntimeEnvironment.getApplication()
    private val voices = ArrayList<Voice>()

    @Before fun clean() { synchronized(heard) { heard.clear() }; SongOut.prefer(null) }
    @After fun away() { voices.forEach { it.release() }; SongOut.prefer(null); SongOut.routed = null; settle() }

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
}
