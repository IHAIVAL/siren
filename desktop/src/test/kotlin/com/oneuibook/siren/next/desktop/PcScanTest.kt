package com.oneuibook.siren.next.desktop

import android.content.FilePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** A large folder read for the first time (audit PC2-1). */
class PcScanTest {
    @get:Rule val dir = TemporaryFolder()

    @Before fun find() = Libraries.find()

    /** The list was made anew after every 25 songs, and every page that shows it with it: the longer it got, the slower. */
    @Test fun theListIsMadeNowAndThenWhileALargeFolderIsRead() {
        val music = dir.newFolder("music")
        val wav = File("native/folders/tests/media/plain.wav").readBytes()
        for (i in 0 until SONGS) File(music, "Artist ${i / 100}/Album ${i / 10}/${i % 10 + 1} - Song $i.wav").apply { parentFile.mkdirs(); writeBytes(wav) }
        val lib = PcLibrary(dir.newFolder("app"), FilePreferences(File(dir.root, "p.json"))) { "?" }
        val lists = AtomicInteger(); val told = AtomicInteger()
        // (each one, on the thread that makes it)
        val look = CoroutineScope(Dispatchers.Unconfined)
        try {
            look.launch { lib.state.collect { lists.incrementAndGet() } }
            look.launch { lib.scan.collect { told.incrementAndGet() } }
            val done = CountDownLatch(1)
            val from = System.nanoTime()
            lists.set(0)
            lib.useFolders(listOf(music.path))
            lib.reload { done.countDown() }
            assertTrue(done.await(5, TimeUnit.MINUTES))
            val ms = (System.nanoTime() - from) / 1_000_000
            println("MEASURE PC2-1 $SONGS songs read for the first time: $ms ms, the list made ${lists.get()} times")
            assertEquals(SONGS, lib.songs.size)
            assertTrue("with their tags", lib.songs.all { it.durationMs == 500L })
            assertEquals("a picture an album", SONGS / 10, lib.songs.map { it.art }.distinct().size)
            assertEquals(null, lib.scan.value.unread)
            // (two readings, each with its first list and its last)
            assertTrue("${lists.get()} times in $ms ms", lists.get() <= 4 + ms / 1500)
        } finally { look.cancel(); lib.close() }
    }

    private companion object { const val SONGS = 3000 }
}
