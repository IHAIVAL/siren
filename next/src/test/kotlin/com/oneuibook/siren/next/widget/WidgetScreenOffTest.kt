package com.oneuibook.siren.next.widget

import android.app.ActivityManager.RunningAppProcessInfo
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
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
        val before = given(id)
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
        val before = given(id)
        play("one", playing = false)
        assertTrue(until { given(id) !== before })
        assertNotSame(before, given(id))
        assertFalse(WidgetSnapshot.read(NowPlayingWidget.prefs(c)).playing)
    }
}
