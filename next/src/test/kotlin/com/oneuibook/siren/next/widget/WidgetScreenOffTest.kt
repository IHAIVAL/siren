package com.oneuibook.siren.next.widget

import android.app.ActivityManager.RunningAppProcessInfo
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/** The widgets wait while the screen is off, and are right as it comes on (12-25, battery). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetScreenOffTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val app: SirenApp get() = RuntimeEnvironment.getApplication() as SirenApp
    private val m: AppWidgetManager get() = AppWidgetManager.getInstance(c)

    @org.junit.Before fun noSession() { app.noSession = true }
    @After fun lit() = screen(true)

    private fun screen(on: Boolean) = shadowOf(c.getSystemService(Context.POWER_SERVICE) as PowerManager).turnScreenOn(on)

    private fun run(ms: Long = 500) = shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))

    private fun until(done: () -> Boolean): Boolean {
        repeat(150) { run(); if (done()) return true; Thread.sleep(20) }
        return done()
    }

    private fun given(id: Int): android.widget.RemoteViews? {
        val infos = org.robolectric.shadows.ShadowAppWidgetManager::class.java.getDeclaredField("widgetInfos").apply { isAccessible = true }.get(shadowOf(m)) as Map<*, *>
        val info = infos[id] ?: return null
        return info.javaClass.getDeclaredField("lastRemoteViews").apply { isAccessible = true }.get(info) as? android.widget.RemoteViews
    }

    /** What the widget shows once no drawing begun before is still on its way (its picture and words are made on other threads, later on a busy machine). */
    private fun settled(id: Int): android.widget.RemoteViews? {
        var last = given(id)
        var same = 0
        while (same < 50) { run(100); Thread.sleep(20); if (given(id) === last) same++ else { last = given(id); same = 0 } }
        return last
    }

    private fun play(song: String, playing: Boolean = true) = app.store.update {
        PlayerState().withTrack(Track(TrackId("local:$song"), song, "artist", "album", 200_000), it.palette)
            .copy(playback = Playback(playing, 1000, android.os.SystemClock.elapsedRealtime(), durationMs = 200_000))
    }

    private fun words() = WidgetSnapshot.read(NowPlayingWidget.prefs(c)).title

    @Test fun whoWaits() {
        val held = { RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE }
        assertTrue("playing in the dark", NowPlayingWidget.waits(lit = false, playing = true, importance = held))
        assertFalse("somebody may look", NowPlayingWidget.waits(lit = true, playing = true, importance = held))
        assertFalse("paused: the last one is drawn", NowPlayingWidget.waits(lit = false, playing = false, importance = held))
        assertFalse("nothing holds the app: it may not hear the screen come on",
            NowPlayingWidget.waits(lit = false, playing = true) { RunningAppProcessInfo.IMPORTANCE_CACHED })
    }

    @Test fun aSongChangedInTheDarkIsDrawnAsTheScreenComesOn() {
        val id = shadowOf(m).createWidget(NowPlayingCard42::class.java, R.layout.widget_now_playing_side)
        play("one")
        assertTrue(until { words() == "one" && given(id) != null })
        run(3000)
        screen(false)
        run(3000)
        val before = settled(id)
        play("two")
        assertTrue("the words are kept for a widget drawn by itself", until { words() == "two" })
        run(10_000)
        assertSame("nothing is drawn while nobody sees it", before, given(id))
        screen(true)
        c.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON))
        assertTrue("drawn as the screen comes on", until { given(id) !== before })
        assertEquals("two", words())
        // the played part goes on from there by itself
        val lit = given(id)
        assertTrue("its clock runs again", until { given(id) !== lit })
    }

    @Test fun aPauseInTheDarkIsDrawnAtOnce() {
        val id = shadowOf(m).createWidget(NowPlayingCard42::class.java, R.layout.widget_now_playing_side)
        play("one")
        assertTrue(until { words() == "one" && given(id) != null })
        run(3000)
        screen(false)
        run(3000)
        val before = settled(id)
        play("one", playing = false)
        // (a drawing begun before the pause may still come first on a busy machine: the pause's own follows it, with no screen on)
        fun paused() = !WidgetSnapshot.read(NowPlayingWidget.prefs(c)).playing
        var late = before
        assertTrue(until { if (!paused()) late = given(id); paused() && given(id) !== late })
        assertNotSame(before, given(id))
    }

    /** The lyric clock asks every 0.3 s: the whole text goes through the core once for a song, its lyrics and what times them. */
    @Test fun theLyricsAreTimedOnceForASong() = kotlinx.coroutines.runBlocking {
        val main = Thread.currentThread()
        var start = -1L
        var made = 0
        var onMain = 0
        val timed = TimedLyrics({ start }) { _, l, from -> made++; if (Thread.currentThread() === main) onMain++; l.copy(srcDurationMs = from) }
        fun lyr(t: String) = LyricsFor.Found(Lyrics(listOf(Line(1000, text = t)), true, srcDurationMs = 300_000))
        val one = lyr("one")
        val s = PlayerState(track = Track(TrackId("spotify:1"), "title", "artist", durationMs = 200_000))
        val first = timed.of(s, one)
        assertEquals(-1L, (first as LyricsFor.Found).lyrics.srcDurationMs)
        // the song playing on: the very same lyrics, so what is laid out from them is kept too
        for (at in 1L..20L) assertSame(first, timed.of(s.copy(playback = Playback(true, at * 300, at * 300, durationMs = 200_000)), LyricsFor.Found(one.lyrics)))
        assertEquals(1, made)
        // what times them: the tempo found, the start the user marks, another song, other lyrics
        timed.of(s.copy(bpm = 120f), one); assertEquals(2, made)
        start = 5000
        assertEquals(5000L, (timed.of(s.copy(bpm = 120f), one) as LyricsFor.Found).lyrics.srcDurationMs); assertEquals(3, made)
        timed.of(s.copy(track = s.track!!.copy(id = TrackId("spotify:2")), bpm = 120f), one); assertEquals(4, made)
        timed.of(s.copy(track = s.track!!.copy(id = TrackId("spotify:2")), bpm = 120f), lyr("two")); assertEquals(5, made)
        assertEquals("never on the thread that draws", 0, onMain)
        // nothing to time
        assertSame(LyricsFor.Looking, timed.of(s, LyricsFor.Looking))
        assertEquals(null, timed.of(s, null)); assertEquals(5, made)
    }
}
