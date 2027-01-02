package com.oneuibook.siren.next.output

import android.content.Context
import android.media.AudioFormat.ENCODING_PCM_16BIT
import android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED
import android.media.AudioFormat.ENCODING_PCM_32BIT
import android.media.AudioFormat.ENCODING_PCM_FLOAT
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.output.ExactTest.Heard
import com.oneuibook.siren.next.output.ExactTest.Result
import com.oneuibook.siren.next.output.ExactTest.Seen
import com.oneuibook.siren.next.output.ExactTest.Stage
import com.oneuibook.siren.next.output.ExactTest.Stop
import com.oneuibook.siren.next.output.ExactTest.Tone
import com.oneuibook.siren.next.output.SignalFacts.Offer
import com.oneuibook.siren.next.output.SignalFacts.Opened
import com.oneuibook.siren.next.output.SignalFacts.Profile
import com.oneuibook.siren.next.output.SignalFacts.Wired
import com.oneuibook.siren.next.output.SignalPath.Mark
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs

/**
 * docs/WIRED_LOSSLESS_PLAN.md 14: the bit-perfect test's tone is very quiet and short, comes only on a press and only
 * while nothing sounds, and whatever happens Android has its ordinary output back after it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExactTestTest {
    private val c: Context = RuntimeEnvironment.getApplication()
    private val whole = listOf(ENCODING_PCM_16BIT, ENCODING_PCM_24BIT_PACKED, ENCODING_PCM_32BIT)
    private val rhodium = Wired(7, "USB-C DAC", usb = true, rates = listOf(44_100, 48_000, 96_000, 192_000, 384_000), encodings = whole, channels = listOf(2), offers = FakeWired.RHODIUM)
    /** As the phone told of it, 01-02: floats beside the whole numbers. */
    private val dongle = Wired(8, "QCC Dongle Pro", usb = true,
        profiles = listOf(ENCODING_PCM_16BIT, ENCODING_PCM_24BIT_PACKED, ENCODING_PCM_FLOAT).map { Profile(it, listOf(44_100, 48_000, 96_000)) },
        offers = listOf(44_100, 48_000, 96_000).map { Offer(it, ENCODING_PCM_FLOAT, 2, false) })
    private val two = rhodium.copy(rates = listOf(44_100), encodings = listOf(ENCODING_PCM_32BIT, ENCODING_PCM_16BIT), offers = emptyList())

    private val log = CopyOnWriteArrayList<String>()
    private val usb = FakeWired(log = log)
    private val phone = Phone()

    private inner class Phone : ExactTest.Phone {
        @Volatile var busy = false
        @Volatile var song = false
        @Volatile var routed = 7
        @Volatile var step = 9
        @Volatile var opens: (Offer) -> Opened? = { Opened(it.hz, it.encoding, 2) }
        @Volatile var make: (Offer) -> ExactTest.Out? = { Out(it) }
        /** Called before each part of the tone goes in; the sound waits for it. */
        @Volatile var during: () -> Unit = {}
        var lost: () -> Unit = {}
        val outs = CopyOnWriteArrayList<Out>()

        override fun busy() = busy
        override fun song() = song
        override fun focus(lost: () -> Unit): Boolean { log += "focus"; this.lost = lost; return true }
        override fun unfocus() { log += "unfocus" }
        override fun volume() = step to 15
        override fun open(o: Offer, device: Int): ExactTest.Out? { assertEquals(usb.usb, device); return make(o) }

        /** Plays all it is given at once. */
        inner class Out(val o: Offer) : ExactTest.Out {
            val heard = ArrayList<Byte>()
            @Volatile var closed = false
            init { outs += this; log += "open ${o.hz} ${SignalPath.bits(o.encoding)}" }
            override fun write(b: ByteBuffer): Int {
                if (ExactTest.state.value.stage == Stage.TONE) during()
                val n = minOf(b.remaining(), o.hz / 10 * ExactTest.bytes(o.encoding) * 2)
                repeat(n) { heard += b.get() }
                return n
            }
            override fun played() = (heard.size / (ExactTest.bytes(o.encoding) * 2)).toLong()
            override fun routed() = routed
            override fun opened() = opens(o)
            override fun close() { closed = true; log += "close" }
        }
    }

    @Before fun begin() { FakeWired.start(usb, on = false); ExactTest.start(phone); log.clear() }
    @After fun end() { ExactTest.stop(Stop.LEFT); over(); ExactTest.start(null); FakeWired.end() }

    private val now get() = ExactTest.state.value
    private fun until(what: () -> Boolean) { val end = System.nanoTime() + 10_000_000_000; while (!what()) { check(System.nanoTime() < end) { "$now $log" }; Thread.sleep(2) } }
    private fun over() = until { log.lastIndexOf("unfocus") >= log.lastIndexOf("focus") && now.stage == Stage.IDLE }
    private fun run(w: Wired = two): Result { press(w); return now.results.last() }
    private fun press(w: Wired = two) { log.clear(); ExactTest.press(w); until { "unfocus" in log && now.stage == Stage.IDLE } }

    /** Every output asked for was let go, and nothing is asked for now. */
    private fun clean() {
        assertNull(usb.held)
        assertTrue("$log", phone.outs.all { it.closed })
        assertEquals("$log", "unfocus", log.last())
        assertTrue("$log", log.indexOfLast { it == "clear" } > log.indexOfLast { it.startsWith("force") || it == "close" })
    }

    // ---- the tone

    @Test fun theToneIsNeverAboveMinus40Db() {
        for (hz in listOf(44_100, 48_000, 96_000, 192_000, 384_000)) for (e in whole + ENCODING_PCM_FLOAT) {
            val v = samples(ExactTest.tone(hz, e), e)
            val top = v.maxOf { abs(it) }
            assertTrue("$hz $e: $top", top <= 0.01 + 1e-9 && top > 0.0098)
            assertEquals("about two seconds", 2.0, v.size / 2.0 / hz, 0.01)
            assertEquals(0.0, v.first(), 0.0)
            assertTrue("it ends in nothing", abs(v.last()) < 0.0001)
            // rising and falling: nothing near its full height in the first and last 50 ms
            val edge = hz / 20 * 2
            assertTrue(v.take(edge).maxOf { abs(it) } < 0.002 && v.takeLast(edge).maxOf { abs(it) } < 0.002)
            assertTrue("both sides the same", (0 until v.size step 2 * 97).all { v[it] == v[it + 1] })
        }
    }

    private fun samples(b: ByteBuffer, e: Int): List<Double> {
        b.order(ByteOrder.nativeOrder())
        return ArrayList<Double>(b.remaining() / ExactTest.bytes(e)).apply {
            while (b.hasRemaining()) add(when (e) {
                ENCODING_PCM_16BIT -> b.short / 32768.0
                ENCODING_PCM_24BIT_PACKED -> ((b.get().toInt() and 0xff) or ((b.get().toInt() and 0xff) shl 8) or (b.get().toInt() shl 16)) / 8388608.0
                ENCODING_PCM_32BIT -> b.int / 2147483648.0
                else -> b.float.toDouble()
            })
        }
    }

    @Test fun whatIsAskedForIsWhatTheDeviceTakes() {
        fun said(w: Wired) = ExactTest.formats(w).map { "${it.hz} ${SignalPath.bits(it.encoding)}" }
        assertEquals(listOf(44_100, 48_000, 96_000, 192_000, 384_000).flatMap { listOf("$it 32", "$it 24", "$it 16") }, said(rhodium))
        assertEquals(listOf(44_100, 48_000, 96_000).flatMap { listOf("$it 24", "$it 16") }, said(dongle))
        assertTrue("no floats, which Siren's songs are", ExactTest.formats(dongle).none { it.encoding == ENCODING_PCM_FLOAT })
        assertTrue(ExactTest.formats(rhodium).all { it.exact && it.channels == 2 })
        assertTrue("not USB", ExactTest.formats(rhodium.copy(usb = false)).isEmpty())
        assertTrue("before Android 14", ExactTest.formats(rhodium.copy(offers = null)).isEmpty())
    }

    // ---- what it does

    @Test fun nothingHappensBeforeAPress() { Thread.sleep(50); assertTrue("$log", log.isEmpty() && now.results.isEmpty()) }

    @Test fun theFirstFormatOpenedAsAskedGetsTheToneAndTheOthersSilence() {
        val r = run(rhodium)
        assertEquals(listOf("focus", "force 44100 32 exact", "open 44100 32", "close", "clear", "force 44100 24 exact"), log.take(6))
        assertEquals("each asked for once", 15, log.count { it.startsWith("force") })
        assertEquals(15, r.seen.size)
        assertTrue(r.seen.all { it.asAsked } && r.left.isEmpty() && r.back)
        assertEquals(Tone(Offer(44_100, ENCODING_PCM_32BIT, 2, true), 2000, listOf(9), 15), r.tone)
        assertTrue("only the first made a sound", phone.outs.first().heard.any { it.toInt() != 0 } && phone.outs.drop(1).all { o -> o.heard.all { it.toInt() == 0 } })
        clean()
    }

    @Test fun aFormatOpenedOtherwiseIsPassedOverForOneThatIsNot() {
        phone.opens = { Opened(if (it.encoding == ENCODING_PCM_32BIT) 384_000 else it.hz, it.encoding, 2) }
        val r = run()
        assertEquals(ENCODING_PCM_16BIT, r.tone!!.offer.encoding)
        assertEquals(listOf(false, true), r.seen.map { it.asAsked })
        clean()
    }

    @Test fun withNoneAsAskedTheFirstThatWasTakenIsHeard() {
        phone.opens = { Opened(48_000, ENCODING_PCM_24BIT_PACKED, 2) }
        val r = run(rhodium.copy(rates = listOf(44_100, 48_000)).copy(offers = emptyList()))
        assertEquals(Offer(44_100, ENCODING_PCM_32BIT, 2, true), r.tone!!.offer)
        assertFalse(r.shown!!.asAsked)
        clean()
    }

    @Test fun refusedEverywhereMakesNoSound() {
        usb.forced = { false }
        val r = run(rhodium)
        assertEquals(15, r.seen.size)
        assertTrue(r.seen.none { it.accepted } && r.tone == null && phone.outs.isEmpty())
        clean()
    }

    @Test fun takenInWordsOnlyCountsAsRefused() {
        usb.forced = { false }
        usb.held = null
        // (the call says yes and Android holds something else)
        val other = object : WiredLossless.Phone by usb { override fun force(device: Int, o: Offer): Boolean { log += "force"; return true } }
        WiredLossless.start(other, FakeWired.prefs, { true }, {})
        assertTrue(run().seen.none { it.accepted })
        assertTrue(phone.outs.isEmpty())
    }

    @Test fun whatFailsIsTakenBackToo() {
        phone.make = { throw UnsupportedOperationException("no") }
        val r = run()
        assertEquals(listOf("UnsupportedOperationException", "UnsupportedOperationException"), r.seen.map { it.trouble })
        assertNull(r.tone)
        clean()
        // an output that dies in the middle of the tone
        phone.make = { phone.Out(it) }
        phone.during = { throw IllegalStateException("dead") }
        val again = run()
        assertEquals(Stop.TROUBLE, again.tone!!.stopped)
        clean()
        // one that takes the sound and never moves
        phone.make = { o -> val real = phone.Out(o); object : ExactTest.Out by real { override fun played() = 0L } }
        phone.during = {}
        ExactTest.start(phone)
        assertTrue(run().let { r2 -> r2.tone == null && r2.seen.all { it.accepted && !it.ran } })
        clean()
    }

    /** [what] happens 100 ms or so into the tone. */
    private fun cut(what: () -> Unit): Result {
        var n = 0
        phone.during = { if (++n == 2) what() }
        return run(rhodium).also { clean(); assertTrue("${it.tone}", it.tone!!.ms < 1500); assertEquals("nothing else is asked about", 1, log.count { l -> l.startsWith("force") }) }
    }

    @Test fun leavingThePageEndsIt() = assertEquals(Stop.LEFT, cut { ExactTest.stop(Stop.LEFT) }.tone!!.stopped)
    @Test fun theButtonEndsIt() = assertEquals(Stop.PRESSED, cut { ExactTest.stop(Stop.PRESSED) }.tone!!.stopped)
    @Test fun anotherAppsSoundEndsIt() = assertEquals(Stop.SOUND, cut { phone.lost() }.tone!!.stopped)
    @Test fun aSongOfSirensEndsIt() = assertEquals(Stop.SOUND, cut { phone.song = true }.tone!!.stopped)
    @Test fun soundThatGoesElsewhereEndsIt() = assertEquals(Stop.AWAY, cut { phone.routed = 3 }.tone!!.stopped)

    @Test fun whoeverIsToSoundWaitsForTheOrdinaryOutput() {
        phone.during = { Thread.sleep(20) }
        log.clear()
        ExactTest.press(rhodium)
        until { now.stage == Stage.TONE }
        ExactTest.end()
        assertNull("it is back before the song opens", usb.held)
        assertEquals("unfocus", log.last())
        ExactTest.end()
    }

    @Test fun nothingIsAskedForWhileSomethingSounds() {
        phone.busy = true
        ExactTest.press(rhodium)
        until { now.refused }
        over()
        assertTrue("$log", log.none { it.startsWith("force") || it == "focus" } && now.results.isEmpty())
        phone.busy = false
        usb.usb = 3
        ExactTest.press(rhodium)
        until { now.refused && "unfocus" in log }
        assertTrue("the sound goes to another device", log.none { it.startsWith("force") })
    }

    @Test fun aSecondPressIsForTheToneAlone() {
        run(rhodium)
        ExactTest.answer("USB-C DAC", Heard.NOTHING)
        assertEquals(Heard.NOTHING, now.results.single().heard)
        phone.step = 4
        val r = run(rhodium)
        assertEquals("only the tone's format again", 1, log.count { it.startsWith("force") })
        assertEquals(15, r.seen.size)
        assertNull("a new tone, a new answer", r.heard)
        assertEquals(listOf(4), r.tone!!.volume)
        // the other device has a result of its own
        usb.usb = 8
        phone.routed = 8
        run(dongle)
        assertEquals(listOf("USB-C DAC", "QCC Dongle Pro"), now.results.map { it.name })
    }

    /** 유선 무손실 has an output of its own there: it is given back first, and asked for anew with the next song. */
    @Test fun wiredLosslessGivesWayAndComesBack() {
        FakeWired.start(usb, on = true)
        val ask = { WiredLossless.take(WiredLossless.wanted(true, 44_100)) }
        ask()
        assertEquals(false, usb.held?.exact)
        run()
        assertTrue("$log", log.indexOf("clear") < log.indexOfFirst { it.startsWith("force") })
        clean()
        assertFalse("its own doing is no other app's", WiredLossless.state.value.taken)
        ask()
        assertEquals(Offer(44_100, ENCODING_PCM_32BIT, 2, false), usb.held)
    }

    // ---- what is said of it

    private val first = Offer(44_100, ENCODING_PCM_32BIT, 2, true)
    private val good = Result(7, "USB-C DAC", listOf(Seen(first, true, true, Opened(44_100, ENCODING_PCM_32BIT, 2)), Seen(Offer(48_000, ENCODING_PCM_16BIT, 2, true), false)),
        left = listOf(Offer(96_000, ENCODING_PCM_16BIT, 2, true)), tone = Tone(first, 2000, listOf(11, 10, 9), 15), heard = Heard.SAME)
    private fun lines(r: Result) = SignalPath.report(SignalFacts(wired = listOf(rhodium), exact = listOf(r))).lines().dropWhile { !it.startsWith("bit-perfect test") }
    private fun head(r: Result) = SignalPath.exact(r) { res, a -> c.getString(res, *a) }.first().let { it.mark to it.value }

    @Test fun oneCopiedTextAnswersIt() {
        assertEquals("""
            bit-perfect test: USB-C DAC, asked for whether offered or not
              44100 Hz 32: accepted, Android opened 44100 Hz 32, 2 ch
              48000 Hz 16: refused
              not asked about: 96000 Hz 16
              tone: 44100 Hz 32, -40 dB, 2000 ms played, volume 11 > 10 > 9 of 15
              volume keys changed the tone: no
              ordinary output back: yes""".trimIndent(), lines(good).joinToString("\n"))
        assertTrue(lines(good.copy(tone = good.tone!!.copy(ms = 400, stopped = Stop.LEFT), heard = null, back = false)).let {
            "  tone: 44100 Hz 32, -40 dB, 400 ms played, stopped: the page was left, volume 11 > 10 > 9 of 15" in it && "  volume keys changed the tone: not answered" in it && "  ordinary output back: no" in it })
        assertEquals("bit-perfect test: not run", SignalPath.report(SignalFacts(wired = listOf(rhodium))).lines().last())
        assertFalse("nothing to try, nothing said", "bit-perfect test" in SignalPath.report(SignalFacts()))
    }

    @Test fun noMoreIsClaimedThanIsKnown() {
        assertEquals(Mark.PART to c.getString(R.string.sig_xt_likely), head(good))
        fun open(r: Result) = assertEquals(Mark.UNSEEN to c.getString(R.string.sig_xt_open), head(r))
        open(good.copy(heard = null))
        open(good.copy(heard = Heard.NOTHING))
        open(good.copy(tone = good.tone!!.copy(volume = listOf(11))))
        open(good.copy(seen = listOf(good.seen[0].copy(opened = null))))
        open(good.copy(tone = null, seen = good.seen.take(1)))
        open(Result(7, ""))
        assertEquals(Mark.CHANGED to c.getString(R.string.sig_xt_volume), head(good.copy(heard = Heard.CHANGED)))
        assertEquals(Mark.CHANGED to c.getString(R.string.sig_xt_other), head(good.copy(seen = listOf(good.seen[0].copy(opened = Opened(48_000, ENCODING_PCM_32BIT, 2))))))
        assertEquals(Mark.NO to c.getString(R.string.sig_xt_refused), head(good.copy(seen = good.seen.drop(1), tone = null)))
        assertEquals(Mark.FAIL, SignalPath.exact(good.copy(back = false)) { res, a -> c.getString(res, *a) }.last().mark)
    }
}
