package com.oneuibook.siren.next.desktop

import android.graphics.SurfaceTexture
import android.view.Surface
import com.oneuibook.siren.next.core.ffi.FilmWant
import com.oneuibook.siren.next.core.ffi.NoHandle
import com.oneuibook.siren.next.core.ffi.YtmFilm
import com.oneuibook.siren.next.core.ffi.YtmPicture
import com.oneuibook.siren.next.core.ffi.YtmStopped
import com.oneuibook.siren.next.desktop.ffi.SongBytes
import com.oneuibook.siren.next.playback.ClipPictures
import com.oneuibook.siren.next.playback.VideoClip
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.SongPlace
import com.oneuibook.siren.next.ytm.YtmPlayer
import com.sun.jna.Pointer
import java.awt.EventQueue
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import org.jetbrains.skia.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** A song's own video on the PC ([PcPictures]) by the song's clock ([YtmPlayer]), with a decoder and bytes made up. */
class PcPicturesTest {
    @Before fun before() { Libraries.find() }

    /** [count] pictures [EVERY] ms apart, the n-th one all of colour n, every [WHOLE]th to be shown without others. */
    private inner class Numbers(private val bytes: SongBytes, private val count: Int = 1500) : ClipPictures {
        private var n = -1
        override val w = 320
        override val h = 180
        override fun next(): Long {
            check(!shut)
            // (as the real one: some bytes for each)
            bytes.read(((n + 1) * 100).toULong(), 100u)
            if (++n == count) { n = -1; return -1 }
            return n * EVERY
        }
        override fun seek(ms: Long) { check(!shut); n = (ms / EVERY).toInt() / WHOLE * WHOLE - 1; sought += ms }
        override fun draw(at: Long, pitch: Int, w: Int, h: Int) {
            check(!shut)
            drawn += n; sizes += w to h
            val line = IntArray(w) { 0xFF000000.toInt() or n }
            for (y in 0 until h) Pointer(at).write(y.toLong() * pitch, line, 0, w)
        }
        override fun close() { shut = true }
    }

    @Volatile private var shut = false
    private val sought = CopyOnWriteArrayList<Long>()
    private val drawn = CopyOnWriteArrayList<Int>()
    private val sizes = CopyOnWriteArrayList<Pair<Int, Int>>()

    private inner class Held : FilmBytes {
        val lock = Object()
        @Volatile var from = Long.MAX_VALUE
        @Volatile var stopped = false
        @Volatile var closed = 0
        override val size = 1_000_000L
        override fun read(at: Long, most: Int): ByteArray = synchronized(lock) {
            while (at >= from && !stopped) lock.wait()
            if (stopped) throw YtmStopped.Failed("the line went")
            ByteArray(most)
        }
        override fun stop() = synchronized(lock) { stopped = true; lock.notifyAll() }
        override fun close() { check(shut) { "the bytes went before the decoder" }; closed++ }
        fun hold(at: Long) = synchronized(lock) { from = at; lock.notifyAll() }
    }

    private fun until(what: String, seconds: Int = 5, is_: () -> Boolean) {
        val end = System.nanoTime() + seconds * 1_000_000_000L
        while (!is_()) { check(System.nanoTime() < end) { "not $what" }; Thread.sleep(2) }
    }

    private fun PcPictures.wait(): Long { var t: Long? = null; until("a picture") { next().also { t = it } != null }; return t!! }

    private val place = SurfaceTexture()
    private val shown: Int get() { var n = -1; EventQueue.invokeAndWait { n = place.target.picture?.let { p -> Bitmap.makeFromImage(p).use { it.getColor(3, 3) and 0xFFFFFF } } ?: -1 }; return n }

    @Test fun thePicturesComeInOrderAsLargeAsTheyStand() {
        val f = Held()
        val p = PcPictures(f, { null }) { Numbers(it, 60) }
        p.read()
        assertEquals(320 to 180, p.width to p.height)
        place.target.sized(160, 90)
        p.start(Surface(place))
        for (n in 0 until 60) {
            assertEquals(n * EVERY, p.wait())
            if (n % 3 == 2) p.skip() else { p.show(); assertEquals(n, shown) }
        }
        until("over") { p.next() == null && p.ended }
        assertTrue("$sizes", sizes.all { it == 160 to 90 })
        // (back from the end)
        p.seek(0)
        assertFalse(p.ended)
        assertEquals(0L, p.wait())
        p.release()
        until("let go") { f.closed == 1 && shut }
    }

    @Test fun onlyAFewAreReadAhead() {
        val f = Held()
        val p = PcPictures(f, { null }) { Numbers(it) }
        p.read(); p.near(0)
        p.wait()
        Thread.sleep(100)
        assertEquals(listOf(0, 1, 2, 3), drawn.toList())
        p.skip()
        until("the next one") { drawn.size == 5 }
        p.release()
        until("let go") { f.closed == 1 }
    }

    /** From the picture before it that needs no others, whose followers up to the song's place are not drawn. */
    @Test fun atANewPlaceOnlyWhatIsStillToComeIsDrawn() {
        val f = Held()
        val p = PcPictures(f, { SongPlace(20_000, true, 1) }) { Numbers(it) }
        p.read(); p.near(20_000)
        val first = p.wait()
        assertEquals(listOf(20_000L), sought.toList())
        assertTrue("$first", first in 19_960L..20_000L)
        assertEquals(first / EVERY, drawn.first().toLong())
        p.release()
    }

    @Test fun theLastPictureStaysFromOnePlaceToAnother() {
        val p = PcPictures(Held(), { null }) { Numbers(it) }
        p.read(); p.start(Surface(place))
        p.wait(); p.show()
        assertEquals(0, shown)
        EventQueue.invokeAndWait { p.attach(null) }
        assertEquals(-1, shown)
        // (let go by meanwhile: the newest of them is what the next place shows)
        repeat(3) { p.wait(); p.show() }
        EventQueue.invokeAndWait { p.attach(Surface(place)) }
        assertEquals(3, shown)
        p.release()
    }

    @Test fun whyThePicturesEndedIsSaid() {
        val f = Held()
        val p = PcPictures(f, { null }) { Numbers(it) }
        p.read(); f.hold(1000); p.near(0)
        repeat(10) { p.wait(); p.skip() }
        assertNull(p.next())
        f.stop()
        val e = assertThrows(IOException::class.java) { repeat(500) { p.next() } }
        assertTrue("${e.message}", "the line went" in e.message.orEmpty())
        p.release()
        until("let go") { f.closed == 1 }
    }

    @Test fun aVideoWindowsDoesNotReadIsSaid() {
        val f = Held()
        val p = PcPictures(f, { null }) { throw com.oneuibook.siren.next.desktop.ffi.DesktopException.Missing("no decoder") }
        assertThrows(IOException::class.java) { p.read() }
        shut = true
        p.release()
        assertEquals(1, f.closed)
    }

    // ---- with the song's clock

    /** The core's film, whose bytes are nothing. */
    private inner class Film : YtmFilm(NoHandle) {
        @Volatile var stopped = false
        override fun open(want: FilmWant): YtmPicture { wants += want; return YtmPicture(1080, 1920, 1080, "1080p, made up") }
        override fun size() = 1_000_000L
        override fun read(at: Long, most: UInt): ByteArray { if (stopped) throw YtmStopped.Failed("stopped"); return ByteArray(most.toInt()) }
        override fun stop() { stopped = true }
        override fun destroy() { gone.incrementAndGet() }
        override fun close() = destroy()
    }
    private val wants = CopyOnWriteArrayList<FilmWant>()
    private val gone = AtomicInteger()

    /** A song that is nothing but its clock. */
    private class Song(ms: Long) {
        private class From(val ms: Long, val nanos: Long, val playing: Boolean, val mark: Int)
        @Volatile private var from = From(ms, System.nanoTime(), true, 1)
        fun now() = from.run { SongPlace(if (playing) ms + (System.nanoTime() - nanos) / 1_000_000 else ms, playing, mark) }
        fun at(ms: Long, playing: Boolean) { from = From(ms, System.nanoTime(), playing, from.mark + if (playing) 1 else 0) }
    }

    @Test fun thePicturesFollowTheSong() {
        val song = Song(12_000)
        val lost = AtomicInteger()
        val host = object : YtmPlayer.Host {
            override fun place() = song.now()
            override fun askPlace() {}
            override fun most() = YtmPlayer.MOST
            override fun lost() { lost.incrementAndGet() }
            override fun film(): YtmFilm = Film()
            override fun pictures(film: YtmFilm) = PcPictures(CoreFilm(film), ::place) { Numbers(it) }
            override val vp9 = false
            override val h264 = 1080
        }
        lateinit var player: YtmPlayer
        var first = 0
        val clip = VideoClip(TrackId("ytm:aaaaaaaaaaa"), 16 / 9f, { player }, { null })
        player = YtmPlayer(clip, host)
        EventQueue.invokeAndWait { player.open(File("none"), Surface(place)) { first++ }; player.play(true) }
        until("the first picture") { first == 1 }
        assertEquals(1080, wants.first().h264)
        assertFalse(wants.first().vp9)
        assertTrue("${wants.first().atMs}", wants.first().atMs in 12_000L..13_000L)
        // (which picture is on the screen is the song's place, within what the eye and the ear take for one)
        fun together() { val off = shown * EVERY - song.now().ms; assertTrue("$off ms off", abs(off) <= 90) }
        repeat(10) { Thread.sleep(60); together() }
        // a pause leaves the last one
        song.at(song.now().ms, playing = false)
        Thread.sleep(100)
        val still = shown
        Thread.sleep(200)
        assertEquals(still, shown)
        // sought: the new place's
        song.at(41_000L, playing = true)
        until("there") { shown * EVERY >= 40_900 }
        Thread.sleep(150)
        repeat(5) { Thread.sleep(60); together() }
        EventQueue.invokeAndWait { player.release() }
        until("let go") { shut && gone.get() == 1 }
        assertEquals(0, lost.get())
    }

    private companion object {
        const val EVERY = 40L
        const val WHOLE = 125
    }
}
