package com.oneuibook.siren.next.core

import com.oneuibook.siren.next.core.ffi.AaudioPlayer
import com.oneuibook.siren.next.core.ffi.OutputTestException
import com.oneuibook.siren.next.core.ffi.WavFile
import com.oneuibook.siren.next.core.ffi.writeTestWav
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The Rust core through its bindings, in a plain JVM (core/ built for this computer: next/build.gradle.kts buildCoreHost). */
class CoreTest {
    @Test fun theCoreLoadsAndSaysItsVersion() {
        val toml = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "core/Cargo.toml") }.first { it.isFile }
        assertEquals(Regex("(?m)^version = \"(.+)\"").find(toml.readText())!!.groupValues[1], Core.version)
    }

    /** Objects, records and bytes cross over: the test song's bytes come back as they are in the file, round its end too. */
    @Test fun aWavIsReadThroughTheCore() {
        val f = File.createTempFile("siren", ".wav")
        try {
            writeTestWav(f.path)
            val pcm = f.readBytes().copyOfRange(44, f.length().toInt())
            WavFile.open(f.path).use { w ->
                assertEquals(44_100u, w.info().sampleRate)
                assertEquals(2u, w.info().channels)
                assertEquals(pcm.size / 4, w.info().frames.toInt())
                assertArrayEquals(pcm.copyOfRange(4000, 4400), w.read(1000u, 100u))
                assertArrayEquals(pcm.copyOfRange(pcm.size - 40, pcm.size) + pcm.copyOfRange(0, 40), w.read(w.info().frames - 10u, 20u))
            }
        } finally { f.delete() }
    }

    @Test fun theCoresErrorsAreExceptions() {
        assertThrows(OutputTestException.File::class.java) { WavFile.open("/nothing/here.wav") }
        val f = File.createTempFile("siren", ".wav")
        try {
            f.writeText("no sound")
            assertThrows(OutputTestException.Format::class.java) { WavFile.open(f.path) }
            writeTestWav(f.path)
            // (AAudio is only there on Android)
            val e = assertThrows(OutputTestException.Output::class.java) { AaudioPlayer.open(WavFile.open(f.path), 1, 0) }
            assertTrue("$e", e.reason.contains("AAudio"))
        } finally { f.delete() }
    }

    /**
     * 3.13.0: YouTube Music's first search ended the app. A thread of the core's asks Kotlin, Kotlin asks the core, and the core
     * Kotlin again: the thread was let go of after the inner call, which Android does not allow. It is one Java thread now for as
     * long as it lives.
     */
    @Test fun aThreadOfTheCoresStaysTheSameThreadWhileItLives() {
        fun answer() = com.oneuibook.siren.next.spotify.HttpResponse(200, "{}")
        val here = Thread.currentThread()
        val seen = java.util.Collections.synchronizedList(ArrayList<Thread>())
        fun note() { Thread.currentThread().let { t -> if (t !== here) seen.add(t) } }
        val inner = com.oneuibook.siren.next.ytm.YtmCatalog({ _, _, _, _ -> note(); answer() })
        val outer = com.oneuibook.siren.next.ytm.YtmCatalog({ _, _, _, _ -> note(); inner.searchVideos("x"); note(); answer() }, auth = { note(); null })
        runCatching { outer.search("x") }
        assertTrue("the core asked on a thread of its own: ${seen.size}", seen.size >= 4)
        assertEquals("one Java thread", 1, java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Thread, Boolean>()).apply { addAll(seen) }.size)
    }
}
