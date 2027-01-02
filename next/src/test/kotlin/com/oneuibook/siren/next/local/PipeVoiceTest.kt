package com.oneuibook.siren.next.local

import android.content.Context
import android.media.AudioFormat
import android.os.Looper
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.FadeCurve
import com.oneuibook.siren.next.local.SongVoiceTest.Companion.heard
import com.oneuibook.siren.next.local.SongVoiceTest.Companion.log
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.output.FakeWired
import com.oneuibook.siren.next.output.HardwareOut
import com.oneuibook.siren.next.output.SignalFacts
import com.oneuibook.siren.next.output.SignalPath
import com.oneuibook.siren.next.output.SignalProbe
import com.oneuibook.siren.next.output.WiredLossless
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/**
 * docs/SOLOIST_PHONE_SIREN_PLAN.md 8.2: sound another program writes into a pipe goes out as the on-device songs do. What
 * writes here is made up and says what Soloist's sound stand-in says (4.2).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [SongVoiceTest.Track::class])
class PipeVoiceTest {
    @get:Rule val dir = TemporaryFolder()
    private val app = (RuntimeEnvironment.getApplication() as SirenApp).also {
        it.noSession = true
        it.lyrics = LyricsStore(File(it.cacheDir, "pipe_lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> null })
    }
    private val prefs = app.getSharedPreferences("siren", Context.MODE_PRIVATE)
    private val said = CopyOnWriteArrayList<String>()
    private lateinit var voice: PipeVoice
    private lateinit var program: Program
    private val others = ArrayList<Voice>()

    /** The program's side: a thread of its own writes, for a full pipe makes it wait. */
    private class Program(pipe: File) {
        private val to = FileOutputStream(pipe)
        private val io = Executors.newSingleThreadExecutor { Thread(it).apply { isDaemon = true } }
        private fun say(kind: Int, a: Int = 0, b: Int = 0, more: ByteArray = ByteArray(0)) = io.execute {
            to.write(ByteBuffer.allocate(16 + more.size).order(ByteOrder.LITTLE_ENDIAN).putInt(0x31524C53).putInt(kind or (1 shl 16)).putInt(a).putInt(b).put(more).array())
        }
        fun open(rate: Int = SongVoiceTest.RATE, format: Int = 5, channels: Int = 2) = say(1, rate, format shl 8 or channels)
        /** Sample n is n, as in the songs of [SongVoiceTest]. */
        fun sound(first: Int, frames: Int) = (first until first + frames).chunked(1024).forEach { part ->
            val b = ByteBuffer.allocate(part.size * 8).order(ByteOrder.LITTLE_ENDIAN)
            part.forEach { n -> (sample(n) / 32768f).let { b.putFloat(it).putFloat(-it) } }
            say(2, b.capacity(), more = b.array())
        }
        fun pause(on: Boolean) = say(3, if (on) 1 else 0)
        fun flush() = say(4)
        fun close() = say(5)
        fun nonsense() = io.execute { to.write(ByteArray(64) { 7 }) }
        fun end() { io.shutdownNow(); runCatching { to.close() } }
    }

    @Before fun start() {
        assumeTrue("named pipes", File("/usr/bin/mkfifo").exists())
        PipeVoice.make = { check(ProcessBuilder("mkfifo", it.path).start().waitFor() == 0) }
        synchronized(heard) { heard.clear() }
        SongOut.prefer(null)
        begin()
    }

    @After fun end() {
        if (::voice.isInitialized) { voice.release(); program.end() }
        others.forEach { it.release() }
        PipeVoice.setLevel(1f)
        prefs.edit().remove(LocalSound.PREF_BALANCE).remove(ReplayGain.PREF).commit()
        app.store.update { PlayerState() }
        FakeWired.end()
        settle()
    }

    /** A run of the program with a voice for it. */
    private fun begin() {
        val pipe = File(dir.root, "pipe")
        voice = PipeVoice.open(app, pipe, File(dir.root, "ahead"), object : PipeVoice.Told {
            override fun flows(on: Boolean) { said += if (on) "flows" else "stands" }
            override fun failed(why: String) { said += "failed" }
            override fun unsupported(why: String) { said += why }
        })
        program = Program(pipe)
    }

    private fun until(what: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!what()) {
            check(System.nanoTime() < end) { "nothing came in ten seconds; said $said, came ${voice.came()}" }
            Thread.sleep(2)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun settle() { var n = -1; var same = 0; until { val now = synchronized(heard) { heard.size }; if (n == now) same++ else same = 0; n = now; Thread.sleep(40); same > 2 } }

    /** The numbers of the left samples heard, silence left out. */
    private fun numbers(): List<Int> = synchronized(heard) { (0 until heard.size / 2).map { Math.round(heard[it * 2] * 32768) }.filter { it != 0 } }
    private fun all(from: Int, to: Int) = (from until to).map { sample(it).toInt() }

    private fun shown(source: Source, q: Quality? = null) = app.store.update { it.copy(track = Track(TrackId.of(source, "pipe1"), "비밀 노래", "Artist"), fileQuality = q, output = OutputDevice.THIS_PHONE) }

    // ---------------------------------------------------------------- it is heard

    @Test fun whatComesIsHeardToTheSampleAndThenTheOutputRests() {
        assertFalse(PipeVoice.plays.value)
        program.open(); program.sound(0, 60_000); program.close()
        until { "flows" in said }
        assertTrue(PipeVoice.plays.value)
        until { "stands" in said }
        assertEquals(all(0, 60_000), numbers())
        voice.came()!!.let { assertEquals(SongVoiceTest.RATE, it.rate.toInt()); assertEquals(60_000uL, it.frames); assertEquals(0u, it.gaps) }
        assertEquals(60_000 * 1000L / SongVoiceTest.RATE, voice.heardMs())
        until { SongOut.rateNow() == 0 }
        // (the same line of business: a new one on the same pipe is heard as well)
        synchronized(heard) { heard.clear() }
        program.open(48_000); program.sound(0, 20_000); program.close()
        until { said.count { it == "stands" } == 2 }
        assertEquals(all(0, 20_000), numbers())
        assertEquals("Siren resamples nothing", 48_000, SongVoiceTest.rates.last())
        assertEquals(listOf("flows", "stands", "flows", "stands"), said)
    }

    @Test fun sirensHoldKeepsTheProgramWaitingAndLosesNothing() {
        program.open(); program.sound(0, 80_000)
        until { voice.heardMs() > 100 }
        voice.pause()
        val at = voice.heardMs()
        Thread.sleep(80)
        assertEquals("the output stands still", at, voice.heardMs())
        assertTrue("paused, and still the one that plays Spotify's songs here", PipeVoice.plays.value)
        assertTrue("it waits in the pipe", voice.came()!!.frames < 80_000uL)
        voice.play()
        program.close()
        until { "stands" in said }
        assertEquals(all(0, 80_000), numbers())
        assertEquals("the program was never told anything", listOf("flows", "stands"), said)
    }

    @Test fun heldBeforeAnythingComesItIsSilentUntilItIsLetGo() {
        voice.pause()
        program.open(); program.sound(0, 30_000); program.close()
        until { "flows" in said }
        Thread.sleep(100)
        assertEquals(emptyList<Int>(), numbers())
        voice.play()
        until { "stands" in said }
        assertEquals(all(0, 30_000), numbers())
    }

    @Test fun theProgramsOwnPauseGoesOnWhereItWas() {
        program.open(); program.sound(0, 30_000)
        until { voice.heardMs() > 100 }
        program.pause(true)
        until { "stands" in said }
        val at = voice.heardMs()
        Thread.sleep(80)
        assertEquals("the output stands still", at, voice.heardMs())
        program.pause(false); program.close()
        until { said.count { it == "stands" } == 2 }
        assertEquals(all(0, 30_000), numbers())
    }

    /** A seek while it stands still. */
    @Test fun whatWasThrownAwayIsNotHeardAfterThePause() {
        program.open(); program.sound(0, 25_000); program.pause(true)
        until { "stands" in said }
        val n = numbers().size
        program.flush(); program.sound(100_000, 20_000); program.pause(false); program.close()
        until { said.count { it == "stands" } == 2 }
        // (what the output had taken when it was stopped counts as heard by the made up track)
        assertEquals(all(0, n) + all(100_000, 120_000), numbers())
    }

    /** Another song picked while one plays: Soloist throws the old one away and stands still until the new one is there. */
    @Test fun whatTheOutputHoldsOfTheOldSongIsNotKeptForTheNew() {
        program.open(); program.sound(0, 30_000)
        until { voice.heardMs() > 100 }
        val before = SongVoiceTest.flushes
        program.flush(); program.pause(true)
        until { "stands" in said }
        assertTrue("the output's own buffer too", SongVoiceTest.flushes > before)
        val old = numbers().size
        program.sound(100_000, 20_000); program.pause(false); program.close()
        until { said.count { it == "stands" } == 2 }
        assertEquals("to the sample", all(100_000, 120_000), numbers().drop(old))
    }

    @Test fun aSongOfTheUsersOwnBesideItDoesNotStopTheOutput() {
        val wav = dir.newFile("a.wav").apply {
            val b = ByteBuffer.allocate(44 + 120_000 * 4).order(ByteOrder.LITTLE_ENDIAN)
            b.put("RIFF".toByteArray()).putInt(36 + 120_000 * 4).put("WAVEfmt ".toByteArray()).putInt(16)
                .putShort(1).putShort(2).putInt(44_100).putInt(44_100 * 4).putShort(4).putShort(16).put("data".toByteArray()).putInt(120_000 * 4)
            writeBytes(b.array())
        }
        var ready = false
        val own = SongVoice.open(app, LocalSong(1, android.net.Uri.fromFile(wav).toString(), "Song", "Artist", "Album", 7L, 1000L, 1, 0, 1, "lalbum:7", art = ""))!!.also { others += it }
        own.prepare(0, true, { ready = true }, {}, {})
        until { ready }
        program.open(); program.sound(0, 100_000)
        until { voice.heardMs() > 50 }
        own.start()
        until { own.position > 50 }
        own.pause()
        val at = voice.heardMs()
        until { voice.heardMs() > at + 100 }
        // (and the other way round: Siren's hold leaves the user's song alone)
        own.start()
        voice.pause()
        val there = own.position
        until { own.position > there + 100 }
    }

    // ---------------------------------------------------------------- it is over

    @Test fun anotherFormatIsNotGuessedAt() {
        program.open(format = 3)
        until { said.isNotEmpty() }
        assertEquals("$said", 1, said.size)
        assertTrue("$said", "format 3" in said.single())
        assertFalse(PipeVoice.plays.value)
    }

    @Test fun aLostStepIsAFailureAndANewRunBeginsAfresh() {
        program.open(); program.sound(0, 40_000)
        until { voice.heardMs() > 50 }
        program.nonsense()
        until { "failed" in said }
        assertFalse("Spotify's songs do not come this way any more", PipeVoice.plays.value)
        program.end()
        settle()
        val old = numbers().size
        begin()
        program.open(); program.sound(500, 20_000); program.close()
        until { said.last() == "stands" && said.count { it == "flows" } == 2 }
        assertEquals(all(500, 20_500), numbers().drop(old))
    }

    @Test fun aPipeThatCanNotBeMadeIsTold() {
        PipeVoice.make = { throw java.io.IOException("no") }
        voice.release()
        assertNull(voice.came())
        program.end()
        voice = PipeVoice.open(app, File(dir.root, "none"), null, object : PipeVoice.Told { override fun failed(why: String) { said += "failed" } })
        until { said.isNotEmpty() }
        assertEquals(listOf("failed"), said)
    }

    /** The number the program reads: how long until what was taken is heard. */
    @Test fun theProgramReadsHowFarBehindTheEarIs() {
        fun ahead() = ByteBuffer.wrap(File(dir.root, "ahead").readBytes()).order(ByteOrder.LITTLE_ENDIAN).int
        program.open(); program.sound(0, 120_000)
        until { voice.heardMs() > 300 }
        assertTrue("${ahead()} µs", ahead() in 50_000..1_300_000)
        program.close()
        until { "stands" in said }
        until { ahead() == 0 }
        assertEquals(4, File(dir.root, "ahead").length().toInt())
    }

    // ---------------------------------------------------------------- its level

    /** The level of what is heard now, left and right. */
    private fun level(): Pair<Float, Float> {
        val from = synchronized(heard) { heard.size } / 2
        until { synchronized(heard) { heard.size } / 2 > from + 26_000 }
        return synchronized(heard) {
            // (one more every frame: the step from one to the next is the level, but where the numbers begin again)
            var i = from + 24_000
            while (kotlin.math.abs(heard[i * 2 + 2] - heard[i * 2]) * 32768 > 100 || kotlin.math.abs(heard[i * 2 + 3] - heard[i * 2 + 1]) * 32768 > 100) i++
            (heard[i * 2 + 2] - heard[i * 2]) * 32768 to -(heard[i * 2 + 3] - heard[i * 2 + 1]) * 32768
        }
    }

    @Test fun balanceTheTimerAndSpotifysBarLowerItAndReplayGainDoesNot() {
        prefs.edit().putBoolean(ReplayGain.PREF, true).commit()
        program.open(); program.sound(0, 1_200_000)
        level().let { (l, r) -> assertEquals(1f, l, 0.02f); assertEquals(1f, r, 0.02f) }
        assertEquals("as it came", true, SongOut.untouched())
        voice.setVolume(0.5f)
        level().let { (l, r) -> assertEquals(0.5f, l, 0.02f); assertEquals(0.5f, r, 0.02f) }
        assertEquals(false, SongOut.untouched())
        voice.setVolume(1f)
        prefs.edit().putInt(LocalSound.PREF_BALANCE, 100).commit()
        app.soundAgain()
        level().let { (l, r) -> assertEquals(0f, l, 0.02f); assertEquals(1f, r, 0.02f) }
        prefs.edit().putInt(LocalSound.PREF_BALANCE, 0).commit()
        app.soundAgain()
        PipeVoice.setLevel(0.25f)
        level().let { (l, r) -> assertEquals(0.25f, l, 0.02f); assertEquals(0.25f, r, 0.02f) }
        PipeVoice.setLevel(1f)
        assertEquals(280, voice.fade(FadeCurve.SMOOTH, null, 0f, 280))
        level().let { (l, r) -> assertEquals(0f, l, 0.001f); assertEquals(0f, r, 0.001f) }
    }

    // ---------------------------------------------------------------- 유선 무손실 (4.5)

    private val flac = Quality("FLAC", 0, 24, 44.1f)
    private val state get() = WiredLossless.state.value

    private fun wired(here: () -> Boolean = { WiredLossless.own(app.store.value) }): FakeWired {
        log.clear()
        HardwareOut.test = { a -> log += "measure ${a.hz}"; SignalFacts.Opened(if (a.wired) a.hz else 48_000, AudioFormat.ENCODING_PCM_32BIT, 2) }
        return FakeWired(usb = 0, log = log).also { FakeWired.start(it, here = here, changed = { app.soundAgain() }); HardwareOut.io.submit {}.get() }
    }

    @Test fun spotifysSongsCountWhileTheyComeThroughHere() {
        fun s(out: OutputDevice = OutputDevice.THIS_PHONE) = PlayerState(track = Track(TrackId.of(Source.SPOTIFY, "a"), "a", "b"), output = out)
        assertFalse("the web player's", WiredLossless.own(s()))
        program.open(); program.sound(0, 60_000)
        until { voice.heardMs() > 50 }
        assertTrue(WiredLossless.own(s()))
        assertFalse("the remote of another device", WiredLossless.own(s(OutputDevice("tab", "Tab", OutputDevice.Kind.SIREN))))
        assertFalse("YouTube Music's are as ever", WiredLossless.own(PlayerState(track = Track(TrackId.of(Source.YTM, "a"), "a", "b"))))
        voice.pause()
        assertTrue("paused", WiredLossless.own(s()))
        voice.away()
        assertFalse("the web player plays on", WiredLossless.own(s()))
        voice.play()
        until { WiredLossless.own(s()) }
        voice.release()
        assertFalse(WiredLossless.own(s()))
    }

    @Test fun wiredLosslessIsAskedForAsForTheUsersOwnSongs() {
        val p = wired()
        shown(Source.SPOTIFY)
        prefs.edit().putInt(LocalSound.PREF_BALANCE, 40).commit()
        PipeVoice.setLevel(0.5f)
        app.soundAgain()
        program.open(); program.sound(0, 90_000)
        until { state.opened != null && state.plain }
        // (an output left standing by an earlier test may be woken first; nothing goes into it)
        assertEquals("asked for before the output is opened, at the rate that came", listOf("choose 44100", "play 44100", "measure 44100"), log.dropWhile { !it.startsWith("choose") }.take(3))
        assertTrue("$state", WiredLossless.badge(state, flac))
        assertFalse("Spotify says it is not lossless", WiredLossless.badge(state, Quality("OGG", 320, 0, 44.1f)))
        assertFalse("Spotify has not said yet", WiredLossless.badge(state, null))
        assertEquals("no fades in this mode", 0, voice.fade(FadeCurve.SMOOTH, null, 0f, 280))
        program.close()
        until { "stands" in said }
        assertEquals("neither balance nor the timer nor the fade touched a sample", all(0, 90_000), numbers())
        // the web player takes over: what was asked for is taken back
        voice.away()
        WiredLossless.look()
        until { p.held == null && !state.acting }
        assertEquals(WiredLossless.Why.SONG, state.why)
    }

    /** The output of a song before it, opened as ever, is not kept for it. */
    @Test fun itIsLookedAtAnewWhenItBegins() {
        shown(Source.SPOTIFY)
        val p = wired(here = { PipeVoice.plays.value })
        program.open(); program.sound(0, 20_000)
        until { state.acting && voice.heardMs() > 50 }
        program.pause(true)
        until { "stands" in said }
        voice.away()
        WiredLossless.look()
        until { !state.acting && p.held == null }
        program.pause(false); program.sound(20_000, 40_000); program.close()
        until { state.acting }
        until { said.count { it == "stands" } == 2 }
        assertEquals("nothing lost over it", sample(59_999).toInt(), numbers().last())
        assertTrue("${numbers().size}", numbers().size in 60_000..60_000 + 44 * 140)
    }

    @Test fun anotherAppsChoiceStandsUntilTheNextSongInThePipe() {
        val p = wired(here = { true })
        program.open(); program.sound(0, 400_000)
        until { state.acting && state.opened != null }
        p.another(SignalFacts.Offer(48_000, AudioFormat.ENCODING_PCM_16BIT, 2, false))
        until { state.taken }
        voice.nextSong()
        until { !state.taken && p.held?.hz == 44_100 }
    }

    // ---------------------------------------------------------------- 신호 경로 (4.5)

    @Test fun theSignalPathIsReadAsForTheUsersOwnSongs() {
        fun facts() = SignalProbe(app).let { it.read(it.song()) }
        val before = Quality.ofSpotify
        try {
            Quality.ofSpotify = { flac }
            shown(Source.SPOTIFY)
            facts().let { assertEquals("the web player's", SignalFacts.Engine.WEB, it.engine); assertNull(it.quality); assertNull(it.came) }
            prefs.edit().putInt(LocalSound.PREF_XFADE, 5).commit()
            program.open(); program.sound(0, 200_000)
            until { voice.heardMs() > 700 }
            voice.setVolume(0.5f)
            val f = facts()
            assertEquals(SignalFacts.Song.SPOTIFY, f.song)
            assertEquals(SignalFacts.Engine.CORE, f.engine)
            assertEquals(SignalFacts.Opened(44_100, AudioFormat.ENCODING_PCM_FLOAT, 2), f.came)
            assertEquals(44_100, f.trackHz)
            assertEquals("as Spotify said", flac, f.quality)
            assertEquals("Siren's crossfade is not for it", 0, f.set.crossfadeS)
            assertEquals(0.5f, f.set.spotify)
            SignalPath.report(f).let { r ->
                assertTrue(r, "song: spotify, FLAC 44.1 kHz 24 bit" in r && "came in: 44100 Hz float, 2 ch\nplayed by: core, handed over at 44100 Hz\n" in r && "Spotify's volume x0.5" in r)
                assertTrue("no title in what is sent", "비밀" !in r)
            }
            WiredLossless.evened(true)
            assertTrue(facts().set.evened)
            WiredLossless.evened(false)
            voice.pause()
            facts().let { assertEquals("nothing sounds", SignalFacts.Engine.NONE, it.engine); assertEquals(flac, it.quality) }
            voice.away()
            assertEquals(SignalFacts.Engine.WEB, facts().engine)
        } finally { Quality.ofSpotify = before; prefs.edit().remove(LocalSound.PREF_XFADE).commit() }
    }

    companion object {
        private fun sample(n: Int): Short = (n % 30_000 + 1).toShort()
    }
}
