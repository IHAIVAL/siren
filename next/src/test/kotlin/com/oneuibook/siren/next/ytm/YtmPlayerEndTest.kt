package com.oneuibook.siren.next.ytm

import android.content.Context
import android.graphics.SurfaceTexture
import android.os.Looper
import android.view.Surface
import com.oneuibook.siren.next.core.ffi.FilmWant
import com.oneuibook.siren.next.core.ffi.NoHandle
import com.oneuibook.siren.next.core.ffi.YtmFilm
import com.oneuibook.siren.next.core.ffi.YtmPicture
import com.oneuibook.siren.next.core.ffi.YtmStopped
import com.oneuibook.siren.next.playback.SongVideos
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/** A video whose picture ends before its song does (user 2027-01-02 17:45 KST "있음-1분만 됨"). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class YtmPlayerEndTest {
    /** What the player asked of the app beside the picture's own bytes: all it could do to the song. */
    private val asked = CopyOnWriteArrayList<String>()
    private val stopped = CopyOnWriteArrayList<Film>()
    private val opened = CopyOnWriteArrayList<Film>()
    /** Each film in turn: why it does not open, or null. */
    private var answers: List<String?> = emptyList()
    private var passed: String? = null

    private inner class Film(private val no: String?) : YtmFilm(NoHandle) {
        override fun open(want: FilmWant): YtmPicture {
            opened += this
            no?.let { throw YtmStopped.Failed(it) }
            return YtmPicture(720, 1280, 720, "720p made up", if (opened.size > 1) passed else null)
        }
        override fun size() = 1000L
        override fun read(at: Long, most: UInt) = ByteArray(0)
        override fun stop() { stopped += this }
        override fun destroy() {}
        override fun close() {}
    }

    /** One picture, and then the bytes end as YouTube ends them. */
    private class OneThenRefused(private val film: YtmFilm) : FilmPictures {
        private var n = 0
        override val width = 1280
        override val height = 720
        override val ended = false
        override fun next(): Long? = if (n == 0) AT else throw IOException("ANDROID_VR 1.65.10: HTTP 403 at 7168 KB, 7680 of 20571 KB came")
        override fun show() { n++ }
        override fun skip() { n++ }
        override fun seek(ms: Long) {}
        override fun read() {}
        override fun near(ms: Long) {}
        override fun start(to: Surface) {}
        override fun attach(to: Surface?) {}
        override fun stop() = film.stop()
        override fun release() = stop()
    }

    private fun until(what: String, there: () -> Boolean) {
        val end = System.nanoTime() + 15_000_000_000
        while (!there()) { check(System.nanoTime() < end) { "not $what" }; shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
    }

    private fun ends(answers: List<String?>, after: (SongVideos, Track) -> Unit): String {
        this.answers = answers
        val video = Track(TrackId("ytm:v1"), "v1", "", "", 200_000)
        lateinit var videos: SongVideos
        val host = object : YtmPlayer.Host {
            override fun place() = SongPlace(AT, true, 1)
            override fun askPlace() { asked += "place" }
            override fun most() = YtmPlayer.MOST
            override fun lost() { asked += "lost"; videos.lost(video.id) }
            override fun film(): YtmFilm = Film(this@YtmPlayerEndTest.answers.getOrElse(opened.size) { "none" })
            override fun pictures(film: YtmFilm) = OneThenRefused(film)
            override val vp9 = false
            override val h264 = 720
        }
        videos = SongVideos(RuntimeEnvironment.getApplication().getSharedPreferences("videos", Context.MODE_PRIVATE), { true }, { YtmPlayer(it, host) }, { null })
        videos.metered = false; videos.show(true)
        assertTrue(videos.wanted(video))
        val before = YtmPlayer.notes.lines().size
        val player = YtmPlayer(videos.clip(video), host)
        player.open(File("none"), Surface(SurfaceTexture(0))) {}
        player.play(true)
        until("given up") { "lost" in asked }
        until("noted") { YtmPlayer.notes.lines().size > before || YtmPlayer.notes.lines().lastOrNull()?.contains("made up") == true }
        after(videos, video)
        player.release()
        return YtmPlayer.notes.lines().last()
    }

    /** The cover stands again ([SongVideos.wanted] is what shows a video), once, and nothing but the song's place was asked for. */
    @Test fun theCoverComesBackAndTheSongIsNotTouched() {
        val note = ends(listOf(null, "InnerTubeX: none; IOS 20.10.4: HTTP 403 at 7168 KB")) { videos, video ->
            assertFalse("the cover", videos.wanted(video))
            assertTrue("for this one alone", videos.wanted(video.copy(id = TrackId("ytm:v2"))))
            assertEquals(1, asked.count { it == "lost" })
            assertEquals("nothing else is asked of the app", setOf("place", "lost"), asked.toSet() + "place")
            assertEquals("tried twice more", 3, opened.size)
            assertTrue("no bytes are fetched on", stopped.containsAll(opened))
        }
        // (and why, for the self test and the PC's report)
        for (said in listOf("720p made up, first picture after ", "stopped at 64 s: IOException (ANDROID_VR 1.65.10: HTTP 403 at 7168 KB, 7680 of 20571 KB came), ",
            "stopped at 64 s: InnerTubeX: none; IOS 20.10.4: HTTP 403 at 7168 KB, ", "1 pictures shown (the last at 64 s)")) assertTrue("$said: $note", said in note)
        assertFalse(note, "v1" in note || "http:" in note || "https:" in note)
    }

    @Test fun whoWasAskedBeforeTheNextPictureIsSaid() {
        passed = "ANDROID_VR 1.65.10: passed over"
        val note = ends(listOf(null, null, "none", "none")) { _, _ -> }
        assertTrue(note, "came), 720p made up (before it: ANDROID_VR 1.65.10: passed over), " in note)
    }

    private companion object { const val AT = 64_000L }
}
