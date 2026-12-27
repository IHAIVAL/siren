package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.app.fitted
import com.oneuibook.siren.next.desktop.ffi.ExclusiveException
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.state.Quality
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs

/** A DAC that takes these rates. */
internal class FakeDac(vararg takes: Int) : AloneOutputs {
    private val takes = takes.toList()
    val outputs = CopyOnWriteArrayList<FakeOutput>()
    /** What it says when it is asked for its rates, and when it is to be opened; null: nothing against it. */
    @Volatile var asked: ExclusiveException? = null
    @Volatile var opened: ExclusiveException? = null
    /** Outputs that are not plugged in. */
    @Volatile var away = emptySet<String>()

    override fun rates(place: String?): List<Int> { asked?.let { throw it }; return takes }
    override fun open(rate: Int, aheadMs: Int, place: String?): PcOutput {
        opened?.let { throw it }
        if (rate !in takes) throw ExclusiveException.NoFormat("$rate")
        val there = place?.takeIf { it !in away }
        return FakeOutput(there ?: "dac", rate, aheadMs, bits = 24, usual = there == null).also { outputs += it }
    }
}

/** 독점 출력 (docs/PC_FEATURES_PLAN.md A1), over a made-up DAC. */
class ExclusiveTest {
    @get:Rule val tmp = TemporaryFolder()
    private var dac = FakeDac(44_100, 48_000, 96_000)
    private lateinit var p: Player
    private val way get() = p.out.way.value

    @Before fun open() { Libraries.find(); p = Player(tmp.root, alone = dac) }
    @After fun close() = p.close()

    private fun on(other: FakeDac) { p.close(); dac = other; p = Player(tmp.newFolder(), alone = dac) }
    private fun switch(to: Boolean) = onWindow { p.out.exclusive(to); p.local.soundChanged(); p.local.queueChanged() }

    /** A file of [ms] whose every sample is [level]. */
    private fun song(level: Float, ms: Int = 5000, rate: Int = 44_100): LocalSong {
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
        throw AssertionError("$what: $p, $way")
    }

    private fun play(vararg list: LocalSong) = onWindow { p.play.playLocal(list.toList(), 0) }
    private fun toggle() = onWindow { p.play.toggle() }
    private fun at(): Long { var ms = 0L; onWindow { ms = p.voices.positionMs() }; return ms }
    private fun cd(khz: Float = 44.1f) = Quality("PCM", 0, 16, khz)
    private fun FakeOutput.ms(level: Float) = sounded.count { abs(it - level) < 0.001f } * 1000 / rate

    @Test fun `off, nothing of it is asked for`() {
        dac.asked = ExclusiveException.Failed("asked")
        play(song(0.5f, 300))
        waitFor("the end") { p.outputs.isNotEmpty() && !p.playing }
        assertTrue("exclusive off" in p.out.report())
        assertTrue(dac.outputs.isEmpty() && p.told.isEmpty())
    }

    @Test fun `each song goes out at its own rate, untouched, and the device is given back at the end`() {
        switch(true)
        play(song(0.25f, 1200), song(0.5f, 1200, 96_000))
        waitFor("the word for the first") { way.exact(cd()) }
        assertEquals("dac", way.device)
        assertFalse(way.fitted(cd()))
        waitFor("the word for the second") { way.exact(cd(96f)) }
        assertFalse("it is not the first one's rate", way.exact(cd()))
        waitFor("the end") { !p.playing && p.track == "0.5" }
        assertEquals(listOf(44_100, 96_000), dac.outputs.map { it.rate })
        assertEquals(listOf(1200, 1200), dac.outputs.zip(listOf(0.25f, 0.5f)).map { (o, l) -> o.ms(l) })
        waitFor("the device is free") { dac.outputs.all { it.closed } }
        assertNull(way.device)
        assertTrue(p.outputs.isEmpty() && p.told.isEmpty())
    }

    @Test fun `a rate the device does not take goes to its multiple, and is said to`() {
        on(FakeDac(48_000, 88_200, 96_000))
        switch(true)
        play(song(0.5f, 1500))
        waitFor("sound") { way.plain != null }
        assertEquals(88_200, dac.outputs.single().rate)
        assertTrue(way.alone && way.fitted(cd()))
        assertFalse(way.exact(cd()))
        waitFor("the end") { !p.playing }
        assertTrue("${dac.outputs.single().ms(0.5f)} ms", dac.outputs.single().ms(0.5f) in 1480..1520)
    }

    @Test fun `a device another program has is shared, told once, and had when it is free`() {
        dac.asked = ExclusiveException.InUse("held")
        switch(true)
        play(song(0.5f))
        waitFor("sound all the same") { p.outputs.isNotEmpty() && at() > 200 }
        assertEquals(SoundWay.Why.IN_USE, way.why)
        assertFalse(p.out.acting)
        assertEquals(listOf("shared IN_USE"), p.told.toList())
        assertTrue("last refusal: InUse" in p.out.report())
        toggle()
        waitFor("pause") { !p.playing }
        play(song(0.75f))
        waitFor("still shared") { p.track == "0.75" && at() > 200 }
        assertEquals("told once", listOf("shared IN_USE"), p.told.toList())
        dac.asked = null
        onWindow { p.play.toggle(); }
        waitFor("rest") { !p.playing }
        play(song(0.25f))
        waitFor("alone") { way.alone && at() > 200 }
        assertNull(way.why)
        assertTrue(p.out.acting)
        assertTrue(p.outputs.all { it.closed })
    }

    @Test fun `one that says it takes a rate and is not opened is shared, at the song's own rate`() {
        on(FakeDac(96_000))
        dac.opened = ExclusiveException.NotAllowed("no")
        switch(true)
        play(song(0.5f, 1500))
        waitFor("sound") { p.outputs.isNotEmpty() && at() > 200 }
        waitFor("its own rate") { p.outputs.last().rate == 44_100 }
        assertEquals(listOf("shared NOT_ALLOWED"), p.told.toList())
        waitFor("the end") { !p.playing }
    }

    @Test fun `pulled out it pauses, whatever the setting says, and goes on elsewhere when asked`() {
        p.prefs.edit().putBoolean(com.oneuibook.siren.next.local.LocalPlayback.PREF_UNPLUG, false).apply()
        switch(true)
        play(song(0.5f))
        waitFor("sound") { way.alone && at() > 300 }
        dac.asked = ExclusiveException.NoFormat("a plain one")
        dac.outputs.last().run { gone = true; lost = true }
        waitFor("pause") { !p.playing }
        val stood = p.positionMs()
        Thread.sleep(300)
        assertTrue("nothing sounds by itself", p.outputs.isEmpty())
        toggle()
        waitFor("the other one") { p.outputs.isNotEmpty() && at() > stood + 100 }
        assertTrue("${at()} after $stood", at() - stood < 900)
    }

    @Test fun `the picked output is the one that is had alone, and pulled out it is told as such`() {
        switch(true)
        p.out.goTo("headset")
        play(song(0.5f, 9000))
        waitFor("sound") { way.exact(cd()) && at() > 200 }
        assertEquals("headset", way.device)
        dac.away = setOf("headset")
        dac.outputs.last().run { gone = true; lost = true }
        waitFor("pause") { !p.playing }
        assertEquals(listOf("pulled"), p.told.toList())
        toggle()
        waitFor("Windows' own, alone too") { way.device == "dac" && way.exact(cd()) }
        dac.away = emptySet()
        p.out.back()
        waitFor("the headset again") { way.device == "headset" && way.exact(cd()) }
        assertTrue(p.playing && p.outputs.isEmpty())
    }

    @Test fun `an output that was lost and is still there is opened again`() {
        switch(true)
        play(song(0.5f))
        waitFor("sound") { way.alone && at() > 200 }
        dac.outputs.last().lost = true
        waitFor("again") { dac.outputs.size == 2 && dac.outputs.last().sounded.size > 4410 }
        assertTrue(p.playing)
    }

    @Test fun `a pause gives the device back, and the song goes on from where it was heard`() {
        switch(true)
        play(song(0.5f))
        waitFor("sound") { way.alone && at() > 300 }
        toggle()
        waitFor("the device is free") { dac.outputs.single().closed }
        assertNull(way.device)
        val stood = p.positionMs()
        assertTrue("$stood", abs(stood - dac.outputs.single().sounded.size / 44.1) < 60)
        toggle()
        waitFor("alone again") { dac.outputs.size == 2 && way.alone && at() > stood + 200 }
        waitFor("the end") { !p.playing }
        // (nothing of it was lost or heard twice)
        val all = dac.outputs.sumOf { it.ms(0.5f) }
        assertTrue("$all ms", all in 4900..5060)
    }

    @Test fun `the phone's rules hold, crossfade, balance and fades rest, and come back with the switch`() {
        p.prefs.edit().putInt(LocalSound.PREF_XFADE, 1).putInt(LocalSound.PREF_BALANCE, 50).putBoolean(LocalSound.PREF_FADE_PAUSE, true).apply()
        switch(true)
        play(song(0.25f, 2000), song(0.5f, 6000))
        waitFor("the first is untouched") { way.exact(cd()) }
        waitFor("the second is too") { p.track == "0.5" && at() > 700 && way.exact(cd()) }
        val o = dac.outputs.single()
        assertEquals(2000, o.ms(0.25f))
        assertTrue("one after the other", o.sounded.none { it > 0.501f })
        assertEquals(0, o.sounded.indexOfFirst { it > 0.4f } - o.sounded.indexOfLast { abs(it - 0.25f) < 0.001f } - 1)
        switch(false)
        waitFor("shared") { p.outputs.isNotEmpty() && o.closed && p.outputs.last().sounded.size > 44_100 }
        assertTrue(p.playing)
        assertFalse(p.out.acting)
        // (the left side goes down with the balance to the right)
        assertTrue(p.outputs.last().sounded.takeLast(1000).all { it < 0.45f })
        assertEquals(false, way.plain)
    }

    @Test fun `switched on while a song plays it goes on there, and with Siren's own volume down it is no more than alone`() {
        play(song(0.5f, 6000))
        waitFor("shared") { at() > 300 }
        val at = at()
        switch(true)
        waitFor("alone") { way.exact(cd()) }
        assertTrue("${at()} after $at", at() - at < 1800)
        assertTrue(p.outputs.single().closed)
        onWindow { p.voices.level = 0.5f; p.local.soundChanged() }
        waitFor("no longer the song's own numbers") { way.alone && way.plain == false }
        assertFalse(way.exact(cd()))
    }

    @Test fun `the word needs a lossless song whose bits all fit`() {
        val w = SoundWay(true, "dac", 44_100, 24, 0, true)
        assertTrue(w.exact(cd()) && w.exact(Quality("FLAC", 900, 24, 44.1f)) && w.exact(Quality("FLAC", 900, 32, 44.1f)) && w.exact(Quality("FLAC", 900, 0, 44.1f)))
        assertFalse(w.exact(Quality("AAC", 256, 0, 44.1f)) || w.exact(null) || w.exact(cd(48f)))
        assertTrue(w.copy(bits = 16).exact(cd()))
        assertFalse(w.copy(bits = 16).exact(Quality("FLAC", 900, 24, 44.1f)) || w.copy(bits = 16).exact(Quality("FLAC", 900, 0, 44.1f)))
        assertFalse(w.copy(bits = 0).exact(cd()) || w.copy(plain = false).exact(cd()) || w.copy(plain = null).exact(cd()))
    }
}
