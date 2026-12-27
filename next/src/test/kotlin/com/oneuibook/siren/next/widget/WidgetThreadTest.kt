package com.oneuibook.siren.next.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Looper
import android.os.PowerManager
import android.widget.RemoteViews
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAppWidgetManager
import java.util.concurrent.CopyOnWriteArrayList

/**
 * docs/STUTTER_ROUND5_PLAN.md W1: following the player, the widgets are drawn and sent off the screen's thread (it was held 30 to
 * 45 ms every 2 to 3 s while a song played), one after the other: what the player shows last is what stands.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(shadows = [WidgetThreadTest.Sent::class])
class WidgetThreadTest {
    /** The widget manager, noting which thread hands it a drawing and which asks it for the widgets. */
    @Implements(AppWidgetManager::class)
    class Sent : ShadowAppWidgetManager() {
        @Implementation override fun updateAppWidget(ids: IntArray, v: RemoteViews) {
            drawings += Looper.myLooper() == Looper.getMainLooper()
            val now = inside.incrementAndGet()
            if (now > 1) together.incrementAndGet()
            try { super.updateAppWidget(ids, v) } finally { inside.decrementAndGet() }
        }
    }

    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val app: SirenApp get() = RuntimeEnvironment.getApplication() as SirenApp

    @org.junit.Before fun start() {
        app.noSession = true; drawings.clear(); inside.set(0); together.set(0)
        shadowOf(c.getSystemService(Context.POWER_SERVICE) as PowerManager).turnScreenOn(true)
    }

    private fun until(done: () -> Boolean): Boolean {
        repeat(200) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200)); if (done()) return true; Thread.sleep(20) }
        return done()
    }

    /** A widget on the home screen. (Putting it there, the launcher asks for a first drawing itself, [NowPlayingWidget.stored]: not one that follows the player.) */
    private fun put(): Int = shadowOf(AppWidgetManager.getInstance(c)).createWidget(NowPlayingWidget::class.java, R.layout.widget_now_playing).also { drawings.clear() }

    private fun play(song: String, playing: Boolean) = app.store.update {
        PlayerState().withTrack(Track(TrackId("local:$song"), song, "artist", "album", 60_000), it.palette)
            .copy(playback = Playback(playing, 1000, android.os.SystemClock.elapsedRealtime(), durationMs = 60_000))
    }

    /** The song named in what the widget was given last, as a widget 4 x 2 cells large shows it. */
    private fun title(id: Int): String? {
        val m = shadowOf(AppWidgetManager.getInstance(c))
        val infos = ShadowAppWidgetManager::class.java.getDeclaredField("widgetInfos").apply { isAccessible = true }.get(m) as Map<*, *>
        val info = infos[id] ?: return null
        val all = info.javaClass.getDeclaredField("lastRemoteViews").apply { isAccessible = true }.get(info) as? RemoteViews ?: return null
        val at = RemoteViews::class.java.getDeclaredMethod("getRemoteViewsToApply", Context::class.java, android.util.SizeF::class.java).apply { isAccessible = true }
        val one = at.invoke(all, c, android.util.SizeF(264f, 173f)) as RemoteViews
        return one.apply(c, android.widget.FrameLayout(c)).findViewById<android.widget.TextView>(R.id.widget_title)?.text?.toString()
    }

    @Test fun whileASongPlaysNoDrawingIsMadeOnTheScreensThread() {
        put()
        play("one", playing = true)
        assertTrue("drawn, and again as the song moves on: ${drawings.size}", until { drawings.size >= 6 })
        assertEquals("drawings made on the screen's thread, of ${drawings.size}", 0, drawings.count { it })
        assertEquals("two at once", 0, together.get())
    }

    @Test fun theLastSongIsTheOneThatStands() {
        val id = put()
        play("one", playing = true)
        assertTrue(until { drawings.size >= 2 })
        for (s in listOf("two", "three", "four", "five")) { play(s, playing = true); shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(120)) }
        play("last", playing = false)
        assertTrue("the last song, not ${title(id)}", until { title(id)?.contains("last") == true })
        until { false.also { Thread.sleep(2) } }
        assertTrue("and it stays: ${title(id)}", title(id)?.contains("last") == true)
        assertEquals("drawings made on the screen's thread", 0, drawings.count { it })
    }

    private companion object {
        val drawings = CopyOnWriteArrayList<Boolean>()
        val inside = java.util.concurrent.atomic.AtomicInteger()
        val together = java.util.concurrent.atomic.AtomicInteger()
    }
}
