package com.oneuibook.siren.next.playback

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Looper
import android.view.Surface
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * docs/STUTTER_ROUND5_PLAN.md W2: a clip's platform player is made, given its file and let go off the screen's thread (its reset held the last
 * frames of the player's closing for 15 to 21 ms, 56 ms on another phone), one after the other, and what its view drew into goes after it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ClipThreadTest.Noted::class])
class ClipThreadTest {
    /** The platform's player, noting what is asked of it, of which player and on which thread. */
    @Implements(MediaPlayer::class)
    class Noted : ShadowMediaPlayer() {
        @RealObject lateinit var me: MediaPlayer
        private fun note(what: String) { calls += Call(what, System.identityHashCode(me), Looper.myLooper() == Looper.getMainLooper(), into?.isValid) }
        @Implementation override fun setDataSource(path: String) { players += me; note("source"); super.setDataSource(path) }
        @Implementation override fun start() { note("start"); super.start() }
        @Implementation override fun _pause() { note("pause"); super._pause() }
        @Implementation override fun _reset() { note("reset"); super._reset() }
        @Implementation override fun _release() { note("release"); super._release() }
    }
    data class Call(val what: String, val player: Int, val onMain: Boolean, val surface: Boolean?)

    private val file = File("/clips/one.mp4")

    @Before fun start() {
        calls.clear(); players.clear(); into = null
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(file.path), ShadowMediaPlayer.MediaInfo(8000, 0))
    }
    @After fun end() { into = null }

    private fun until(done: () -> Boolean): Boolean {
        repeat(200) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20)); if (done()) return true; Thread.sleep(5) }
        return done()
    }
    private fun did(what: String) = calls.count { it.what == what }
    private fun picture() = shadowOf(players.last()).let { p -> p.handler.post { p.invokeInfoListener(MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START, 0) } }

    @Test fun nothingOfAClipsPlayerIsAskedOnTheScreensThread() {
        val st = SurfaceTexture(false); val s = Surface(st).also { into = it }
        val p = MediaClips.make()
        var first = 0; var firstOnMain = false
        p.open(file, s) { first++; firstOnMain = Looper.myLooper() == Looper.getMainLooper() }
        p.play(true)
        assertTrue("prepared and started: $calls", until { did("start") == 1 })
        picture()
        assertTrue("its first picture is told", until { first == 1 })
        assertTrue("on the screen's thread, as before", firstOnMain)
        assertEquals(8000L, p.durationMs)
        p.play(false)
        assertTrue("paused: $calls", until { did("pause") == 1 })
        p.play(true)
        assertTrue("and on: $calls", until { did("start") == 2 })
        p.release()
        MediaClips.free(s, st)
        assertTrue("let go: $calls", until { did("release") == 1 })
        assertTrue("the surface goes too", until { !s.isValid })
        assertEquals("asked on the screen's thread", emptyList<Call>(), calls.filter { it.onMain })
        assertTrue("only after the player that drew into it", calls.first { it.what == "release" }.surface == true)
    }

    @Test fun shutAndOpenedAgainAtOnceThereIsOnePlayerAtATime() {
        val p = MediaClips.make()
        p.open(file, null) {}
        assertTrue(until { did("start") == 1 })
        val q = MediaClips.make()
        p.release(); q.open(file, null) {}
        assertTrue("$calls", until { did("start") == 2 })
        val at = { what: String, n: Int -> calls.withIndex().filter { it.value.what == what }[n].index }
        assertTrue("the first is let go before the second is given its file: $calls", at("release", 0) < at("source", 1))
        q.release()
        assertTrue(until { did("release") == 2 })
    }

    @Test fun oneLetGoBeforeItsPictureNeverTellsOfOne() {
        val p = MediaClips.make()
        var first = 0
        p.open(file, null) { first++ }
        assertTrue(until { did("start") == 1 })
        picture()
        p.release()
        assertTrue(until { did("release") == 1 })
        until { false.also { Thread.sleep(1) } }
        assertEquals(0, first)
        assertEquals(0L, p.positionMs)
    }

    @Test fun anErrorOpensItAgainTwiceAtMost() {
        val p = MediaClips.make()
        p.open(file, null) {}
        for (n in 1..3) {
            assertTrue("opened $n: $calls", until { did("source") == n && did("start") == n })
            shadowOf(players.last()).let { s -> s.handler.post { s.invokeErrorListener(MediaPlayer.MEDIA_ERROR_UNKNOWN, 0) } }
        }
        repeat(60) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20)); Thread.sleep(2) }
        assertEquals("opened three times in all", 3, did("source"))
        assertFalse("the ones before were let go", did("release") < 2)
        p.release()
        assertTrue(until { did("release") == 3 })
    }

    private companion object {
        val calls = CopyOnWriteArrayList<Call>()
        val players = CopyOnWriteArrayList<MediaPlayer>()
        @Volatile var into: Surface? = null
    }
}
