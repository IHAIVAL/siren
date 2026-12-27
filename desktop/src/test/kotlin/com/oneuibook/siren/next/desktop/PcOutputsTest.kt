package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.app.PcOutputs
import com.oneuibook.siren.next.desktop.app.SoundPlaces
import com.oneuibook.siren.next.desktop.ffi.SoundPlace
import java.io.File
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** A PC whose outputs come and go as the test says. */
internal class FakePlaces(vararg names: String) : SoundPlaces {
    /** (the first is the one Windows plays to) */
    @Volatile var there: List<SoundPlace> = names.mapIndexed { i, n -> place(n, i == 0) }
        private set
    /** Windows does not answer. */
    @Volatile var broken = false
    @Volatile var watched = false
        private set
    private var changed: () -> Unit = {}

    override fun all(): List<SoundPlace> { if (broken) error("no answer"); return there }
    override fun watch(changed: () -> Unit): AutoCloseable { this.changed = changed; watched = true; return AutoCloseable { watched = false } }
    fun now(vararg names: String) { there = names.mapIndexed { i, n -> place(n, i == 0) }; changed() }

    companion object {
        fun id(name: String) = "wasapi:" + endpoint(name)
        /** Windows' own word for it, as a made-up one. */
        fun endpoint(name: String) = "{0.0.0.00000000}.{${Integer.toHexString(name.hashCode())}}"
        fun place(name: String, usual: Boolean) = SoundPlace(id(name), name, endpoint(name), usual, "헤드폰" in name)
    }
}

/** What this PC can sound on, and the one the user picked ([PcOutputs]). */
class PcOutputsTest {
    @get:Rule val tmp = TemporaryFolder()
    private val file by lazy { File(tmp.root, "settings") }
    private val places = FakePlaces("스피커", "헤드폰")
    private val told = ArrayList<String>()

    /** What is asked is answered at once. */
    private object Now : AbstractExecutorService() {
        override fun execute(r: Runnable) = r.run()
        override fun shutdown() {}
        override fun shutdownNow() = emptyList<Runnable>()
        override fun isShutdown() = false
        override fun isTerminated() = false
        override fun awaitTermination(t: Long, u: TimeUnit) = true
    }

    private fun made() = PcOutputs(PcSettings(file), places, Now) { it() }.also { o ->
        o.listener = object : PcOutputs.Listener {
            override fun onPick() { told += "pick ${o.picked?.name}" }
            override fun onBack() { told += "back" }
            override fun onGone(name: String) { told += "gone $name" }
        }
    }

    @Test fun `none is picked at first, and it is where Windows plays`() {
        val o = made()
        o.start()
        assertEquals(listOf("스피커", "헤드폰"), o.all.map { it.name })
        assertNull(o.picked)
        assertEquals("스피커", o.usual?.name)
        places.now("헤드폰", "스피커")
        assertEquals("헤드폰", o.usual?.name)
        assertTrue("$told", told.isEmpty())
        o.close()
        assertTrue(!places.watched)
    }

    @Test fun `the picked one is kept over a restart, goes and comes back`() {
        made().run { start(); pick(all[1]); close() }
        assertEquals(listOf("pick 헤드폰"), told)
        told.clear()
        val o = made()
        // (known by its name before anything was looked at)
        assertEquals("헤드폰", o.picked?.name)
        o.start()
        assertEquals("헤드폰", o.here?.name)
        places.now("스피커")
        assertNull(o.here)
        assertEquals("헤드폰", o.picked?.name)
        // (another change while it is away is nothing of its)
        places.now("스피커", "모니터")
        places.now("스피커", "헤드폰")
        assertEquals("헤드폰", o.here?.name)
        o.pick(null)
        assertEquals(listOf("back", "gone 헤드폰", "back", "pick null"), told)
        assertNull(made().picked)
    }

    @Test fun `one picked in an older Siren, which kept no name, is known, and gets its name`() {
        PcSettings(file)["output"] = FakePlaces.id("헤드폰")
        val o = made()
        assertEquals("" to null, o.picked!!.name to o.here)
        o.start()
        assertEquals("헤드폰", o.picked?.name)
        assertEquals("헤드폰", made().picked?.name)
    }

    @Test fun `Windows that does not answer takes nothing away`() {
        val o = made()
        o.start()
        o.pick(o.all[1])
        places.broken = true
        o.look()
        assertEquals("헤드폰", o.here?.name)
        assertEquals(2, o.all.size)
        assertEquals(listOf("pick 헤드폰"), told)
    }
}
