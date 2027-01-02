package com.oneuibook.siren.next.link

import android.content.Intent
import android.media.AudioManager
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.link.old.LinkSession
import com.oneuibook.siren.next.link.old.LinkSong
import com.oneuibook.siren.next.link.old.LinkWire
import com.oneuibook.siren.next.playback.PlayerVolume
import com.oneuibook.siren.next.state.OutputDevice
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * The volume bar while another Siren plays stood empty: no Siren said how loud it is. Now the device playing does, and its
 * remote's bar shows and moves it. The times of it are the core's (core/siren-link/tests/link.rs).
 */
@RunWith(RobolectricTestRunner::class)
class LinkVolumeTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private val media get() = app.getSystemService(AudioManager::class.java)
    private val song = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSong("ytm", "abcdefghijk", "Idol", "YOASOBI", durationMs = 213_000)),
        positionMs = 30_000, atMs = System.currentTimeMillis())

    @Test fun theBarIsTheOtherDevicesWhereItSaysHowLoudItIs() {
        val a = app
        val others = OldSirens(a)
        val tab = others.device("tabtabtab1", "탭 S10+", "TABLET", title = "Idol")
        media.setStreamVolume(AudioManager.STREAM_MUSIC, 3, 0)
        tab.shows(song)
        assertEquals(OutputDevice.Kind.SIREN, a.store.value.output.kind)
        assertEquals("an older one does not say it: no level, as before", -1f, PlayerVolume.level(a), 0f)
        PlayerVolume.set(a, 0.3f, true)
        others.pump()
        assertFalse("nor is it asked: " + tab.log, "cmd volume" in tab.log)

        tab.hub.send(others.me, LinkWire.STATE, JSONObject().put("s", LinkWire.json(song).put("vol", 55)))
        others.pump()
        assertEquals(0.55f, PlayerVolume.level(a), 0.001f)
        PlayerVolume.set(a, 0.3f, true)
        others.pump()
        assertEquals("at once", 0.3f, PlayerVolume.level(a), 0.001f)
        assertEquals("cmd volume" to 30L, tab.log.last() to tab.lastArg)
        assertEquals("this phone is as loud as it was", 3, media.getStreamVolume(AudioManager.STREAM_MUSIC))
        a.link.remote.end(false)
        assertEquals("its own again", 3f / media.getStreamMaxVolume(AudioManager.STREAM_MUSIC), PlayerVolume.level(a), 0.001f)
    }

    @Test fun aRemoteMakesThisPhoneLouderAndItsKeysAreListenedToOnlyMeanwhile() {
        val a = app
        fun listening() = shadowOf(a).registeredReceivers.any { it.intentFilter.hasAction(PlayerVolume.CHANGED) }
        val others = OldSirens(a)
        val s20 = others.device("s20s20s20s", "S20", "PHONE")
        assertFalse("nobody shows it", listening())
        s20.hub.watch(others.me, true)
        others.pump()
        assertTrue("another device shows it", listening())
        s20.hub.cmd(others.me, "volume", 50)
        others.pump()
        assertEquals(Math.round(0.5f * media.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), media.getStreamVolume(AudioManager.STREAM_MUSIC))
        // (a key pressed: what the core does with it is its own)
        shadowOf(a).registeredReceivers.first { it.intentFilter.hasAction(PlayerVolume.CHANGED) }.broadcastReceiver.onReceive(a, Intent(PlayerVolume.CHANGED))
        s20.hub.watch(others.me, false)
        others.pump()
        assertFalse("nobody any more", listening())
    }
}
