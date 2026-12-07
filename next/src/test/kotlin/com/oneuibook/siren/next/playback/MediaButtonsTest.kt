package com.oneuibook.siren.next.playback

import android.content.Intent
import android.content.pm.PackageManager
import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 2.0.0 item 20 (user "굿락 리모컨은 아직 안됨"; the notification's ⏸ works): a media key sent to the app's receiver
 * reaches the player, as 0.20.0's MediaButtons did. Next had no receiver.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaButtonsTest {
    @Test fun theAppHasAnExportedMediaButtonReceiver() {
        val app = RuntimeEnvironment.getApplication()
        val found = app.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(app.packageName), PackageManager.GET_RESOLVED_FILTER)
        assertTrue(found.map { it.activityInfo.name }.toString(),
            found.any { it.activityInfo.name == MediaButtons::class.java.name && it.activityInfo.exported })
    }

    @Test fun keysMapAsTheOldApp() {
        assertEquals(MediaButtons.Action.TOGGLE, MediaButtons.action(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, true))
        assertEquals(MediaButtons.Action.TOGGLE, MediaButtons.action(KeyEvent.KEYCODE_HEADSETHOOK, false))
        assertEquals(MediaButtons.Action.TOGGLE, MediaButtons.action(KeyEvent.KEYCODE_MEDIA_PAUSE, true))
        assertNull("pause while paused: nothing", MediaButtons.action(KeyEvent.KEYCODE_MEDIA_PAUSE, false))
        assertEquals(MediaButtons.Action.TOGGLE, MediaButtons.action(KeyEvent.KEYCODE_MEDIA_PLAY, false))
        assertNull(MediaButtons.action(KeyEvent.KEYCODE_MEDIA_PLAY, true))
        assertEquals(MediaButtons.Action.NEXT, MediaButtons.action(KeyEvent.KEYCODE_MEDIA_NEXT, true))
        assertEquals(MediaButtons.Action.PREVIOUS, MediaButtons.action(KeyEvent.KEYCODE_MEDIA_PREVIOUS, true))
        assertNull(MediaButtons.action(KeyEvent.KEYCODE_VOLUME_UP, true))
    }

    @Test fun nothingLoadedNothingStarted() {
        val app = RuntimeEnvironment.getApplication()
        val seen = mutableListOf<Pair<Int, MediaButtons.Action?>>()
        MediaButtons.log = { k, a -> seen += k to a }
        try {
            val i = Intent(Intent.ACTION_MEDIA_BUTTON).putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
            MediaButtons().onReceive(app, i)
            assertEquals(listOf(KeyEvent.KEYCODE_MEDIA_PLAY to MediaButtons.Action.TOGGLE), seen)
            assertNull("no song: nothing played", (app as com.oneuibook.siren.next.SirenApp).store.value.track)
            assertTrue(!app.store.value.playback.playing)
        } finally { MediaButtons.log = null }
    }
}
