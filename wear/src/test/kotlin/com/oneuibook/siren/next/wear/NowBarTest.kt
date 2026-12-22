package com.oneuibook.siren.next.wear

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.view.Display
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import com.oneuibook.siren.next.watch.WatchPlaying
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** 나우바와 시계 화면: what the watch shows of the phone's song while Siren is closed on it. */
@RunWith(RobolectricTestRunner::class)
class NowBarTest {
    private val c = RuntimeEnvironment.getApplication()
    private val song = WatchPlaying("k", "푸른 새벽", "미나토", playing = true, session = true)
    private fun shown(): Notification? = shadowOf(c.getSystemService(NotificationManager::class.java)).getNotification(NowBar.ID)
    private fun allow() = shadowOf(c).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    private fun text(t: androidx.wear.watchface.complications.data.ComplicationText?) = t?.getTextAt(c.resources, java.time.Instant.now()).toString()

    @Test fun theEntryOpensSirenAndGoesWithTheSong() {
        NowBar.show(c, song, systems = false); assertNull("not allowed by the user", shown())
        allow(); NowBar.show(c, song, systems = false)
        val n = shown()!!
        assertEquals("푸른 새벽", n.extras.getString(Notification.EXTRA_TITLE)); assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(WatchActivity::class.java.name, shadowOf(n.contentIntent).savedIntent.component!!.className)
        val o = OngoingActivity.recoverOngoingActivity(c)
        assertNotNull("the Now Bar takes it from this", o); assertEquals("푸른 새벽", o!!.title)
        assertEquals(WatchPlaying.LIFE_MS, n.timeoutAfter)
        NowBar.show(c, song.copy(playing = false), systems = false); assertEquals(WatchPlaying.PAUSED_MS, shown()!!.timeoutAfter)
        NowBar.show(c, null, systems = false); assertNull(shown())
    }

    @Test fun wearOs71ShowsItsOwn() {
        allow()
        NowBar.show(c, song, systems = false); NowBar.show(c, song, systems = true); assertNull("the watch's own entry opens Siren there", shown())
        NowBar.show(c, song.copy(session = false), systems = true); assertNotNull("the phone is the remote of another device: the watch knows of nothing", shown())
    }

    @Test fun theWatchFaceShowsTheSongUntilItIsTooOld() {
        FaceSong.keep(c, song)
        val at = System.currentTimeMillis()
        assertEquals(song, FaceSong.kept(c)!!.first); assertNull(FaceSong.kept(c, at + WatchPlaying.LIFE_MS + 1000))
        FaceSong.keep(c, song.copy(playing = false)); assertNull(FaceSong.kept(c, at + WatchPlaying.PAUSED_MS + 5000))
        FaceSong.keep(c, null); assertNull(FaceSong.kept(c))
        val s = FaceSong.data(c, ComplicationType.SHORT_TEXT, song) as ShortTextComplicationData
        assertEquals("푸른 새벽", text(s.text)); assertNotNull(s.monochromaticImage); assertNotNull(s.tapAction)
        val l = FaceSong.data(c, ComplicationType.LONG_TEXT, song) as LongTextComplicationData
        assertEquals("미나토", text(l.title))
        assertEquals(c.getString(R.string.app_name), text((FaceSong.data(c, ComplicationType.SHORT_TEXT, null) as ShortTextComplicationData).text))
        assertNotNull(FaceSong.data(c, ComplicationType.MONOCHROMATIC_IMAGE, song)); assertNull(FaceSong.data(c, ComplicationType.PHOTO_IMAGE, song))
    }

    @Test fun onlyADozingDisplayIsDimmed() {
        assertEquals(listOf(false, false, true, true), listOf(Display.STATE_ON, Display.STATE_OFF, Display.STATE_DOZE, Display.STATE_DOZE_SUSPEND).map(::dims))
        assertFalse(dims(Display.STATE_UNKNOWN))
    }
}
