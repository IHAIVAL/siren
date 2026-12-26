package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.core.ffi.SoundEngine
import com.oneuibook.siren.next.core.ffi.SoundEvents
import com.oneuibook.siren.next.core.ffi.SoundSource
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.sun.jna.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The core's threads that ask Kotlin for something (core/siren-ffi/src/bin/uniffi-bindgen.rs). */
class PcCoreThreadTest {
    @get:Rule val tmp = TemporaryFolder()

    @Before fun find() = Libraries.find()

    /**
     * On Windows Java has let the thread go once it was answered. One that is still joined when it ends is let go while
     * Windows holds up every thread that starts or ends, and at times the whole app stood still over that.
     */
    @Test fun `a thread of the core's is Java's only while it asks, on Windows`() {
        val song = File(tmp.root, "a.wav").also { writeTestWav(it.path) }.readBytes()
        val asked = CopyOnWriteArrayList<Thread>()
        val ready = CountDownLatch(1)
        SoundEngine(48000u).use { engine ->
            val source = object : SoundSource {
                override fun open(): ULong { asked += Thread.currentThread(); return song.size.toULong() }
                override fun read(at: ULong, len: UInt): ByteArray {
                    asked += Thread.currentThread()
                    val from = at.toInt().coerceAtMost(song.size)
                    return song.copyOfRange(from, minOf(from + len.toInt(), song.size))
                }
            }
            val events = object : SoundEvents {
                override fun ready() = ready.countDown()
                override fun ended() {}
                override fun failed(why: String) {}
                override fun unsupported(why: String) {}
            }
            engine.openSource(source, 0u, events).use {
                assertTrue(ready.await(10, TimeUnit.SECONDS))
                // (the song waits to be played, and the thread that reads it with it)
                val threads = asked.toList()
                assertTrue("${threads.size}", threads.size > 1)
                assertEquals(if (Platform.isWindows()) threads.size else 1, threads.toSet().size)
            }
        }
    }
}
