package com.oneuibook.siren.next.output

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import org.robolectric.RuntimeEnvironment
import com.oneuibook.siren.next.state.OutputDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.AudioDeviceInfoBuilder

/** b83 item 12: an on-device song sent to an output shows it as the output; let go when that output goes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocalRoutesTest {
    private val c: Context = RuntimeEnvironment.getApplication()
    private val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val speaker = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER).build()
    private val buds = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP).build()

    @Test fun anOnDeviceSongFollowsThePick() {
        shadowOf(am).setOutputDevices(listOf(speaker, buds))
        val r = LocalRoutes(c)
        var local = true
        r.localSong = { local }
        r.read()
        val budsRoute = r.now.value.routes.first { it.kind == OutputDevice.Kind.BLUETOOTH }
        r.prefer(budsRoute)
        assertEquals(budsRoute.id, r.now.value.current?.id)
        // (another source plays: the label is the system's again)
        local = false
        r.read()
        assertEquals(budsRoute.id, r.preferredId)
        local = true
        // (the output goes: let go; Robolectric's built devices all have id 0, so every output goes here)
        shadowOf(am).setOutputDevices(emptyList())
        r.read()
        assertNull(r.preferredId)
    }

    /**
     * b84 (user 12-12 "이 그지같은건왜 자꾸 뜨는데?"): a WebView source's sound that the system won't move is never handed to
     * the system's output sheet (nor Bluetooth settings); Siren says it can't, in a short message.
     */
    @Test fun aRefusedSwitchNeverOpensTheSystemSheet() {
        shadowOf(am).setOutputDevices(listOf(speaker, buds))
        val r = LocalRoutes(c)
        r.read()
        val budsRoute = r.now.value.routes.first { it.kind == OutputDevice.Kind.BLUETOOTH }
        val act = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        r.switchTo(budsRoute)
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(LocalRoutes.VERIFY_MS + 500))
        assertNull("no system sheet or settings page", shadowOf(act).nextStartedActivity)
        assertNull("nor from the app", shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity)
        assertEquals(c.getString(com.oneuibook.siren.next.R.string.output_cannot_switch), org.robolectric.shadows.ShadowToast.getTextOfLatestToast())
    }

    /** 3.7.4: with the permissions given, the platform's own router is listened to; one that lists nothing changes nothing. */
    @Test fun thePlatformsRouterIsListenedTo() {
        shadowOf(am).setOutputDevices(listOf(speaker, buds))
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(*SystemRoutes.PERMISSIONS)
        val r = LocalRoutes(c)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        org.junit.Assert.assertFalse(r.needsPermission)
        org.junit.Assert.assertFalse(r.switches)
        assertEquals(listOf(OutputDevice.Kind.THIS_PHONE, OutputDevice.Kind.BLUETOOTH), r.now.value.routes.map { it.kind })
        org.junit.Assert.assertTrue(r.line(), r.line().startsWith("allowed, but the system shows only its default route"))
        org.junit.Assert.assertTrue("the router started", com.oneuibook.siren.next.playback.EventLogs.output.lines().none { "system routes: " in it })
    }
}
