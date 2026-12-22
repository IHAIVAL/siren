package com.oneuibook.siren.next.output

import android.app.Activity
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Looper
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.OutputDevice.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.AudioDeviceInfoBuilder
import org.robolectric.shadows.ShadowToast
import java.time.Duration

/**
 * 3.7.4 (user 12-22 "이 디바이스 내에서 출력기기 전환은 여전히 안됨"): an output picked in Siren moves the phone's sound
 * there, whatever plays, once the app holds the "nearby devices" permissions the system asks for.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SystemSwitchTest {
    /** The phone: which routes it shows, whether it obeys. */
    private class Phone(var allowed: Boolean = true) : SystemRoutes {
        val speaker = Outputs.Route(0, "", Kind.THIS_PHONE, "s:SPEAKER")
        val buds = Outputs.Route(0, "My Galaxy Buds3 Pro", Kind.BLUETOOTH, "s:BUDS")
        val box = Outputs.Route(0, "JBL Flip", Kind.BLUETOOTH, "s:BOX")   // connected, idle
        var routes = listOf(speaker, buds, box)
        var selected: Outputs.Route? = speaker
        /** Samsung (or a phone without this) shows only its default route. */
        var closed = false
        val asked = ArrayList<String>()
        var changed: () -> Unit = {}
        var refused: () -> Unit = {}
        var starts = 0
        override fun allowed() = allowed
        override fun start(changed: () -> Unit, refused: () -> Unit) { starts++; this.changed = changed; this.refused = refused }
        override fun seen() = if (closed) null else SystemRoutes.Seen(routes, selected)
        override fun transfer(sys: String): Boolean { asked += sys; return routes.any { it.sys == sys } }
        fun moveTo(r: Outputs.Route) { selected = r; changed() }
    }

    private val c: Context = RuntimeEnvironment.getApplication()
    private val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val act: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val main = shadowOf(Looper.getMainLooper())
    private fun toast(): String? = ShadowToast.getTextOfLatestToast()
    private fun later(ms: Long) = main.idleFor(Duration.ofMillis(ms))
    private fun routes(p: SystemRoutes?) = LocalRoutes(c, p).also { main.idle() }

    @Before fun outputs() {
        ShadowToast.reset()
        shadowOf(am).setOutputDevices(listOf(
            AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER).build(),
            AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP).build()))
    }

    @Test fun aPickMovesTheSoundAndTheLabelFollowsTheSystem() {
        val p = Phone(); val r = routes(p)
        assertTrue(r.switches)
        assertEquals("idle Bluetooth devices are listed too", listOf(p.speaker, p.buds, p.box), r.now.value.routes)
        r.pick(act, p.buds, own = false)
        assertEquals(listOf("s:BUDS"), p.asked)
        assertEquals("not there yet: not said to be", Kind.THIS_PHONE, r.now.value.current?.kind)
        p.moveTo(p.buds)
        assertEquals(p.buds, r.now.value.current)
        assertEquals(true, r.lastMoved)
        // and back to this phone's speaker
        r.pick(act, null, own = false)
        assertEquals("s:SPEAKER", p.asked.last())
        p.moveTo(p.speaker)
        later(LocalRoutes.VERIFY_MS + 100)
        assertEquals(Kind.THIS_PHONE, r.now.value.current?.kind)
        assertNull("nothing to say when it moved", toast())
    }

    @Test fun fromOneBluetoothDeviceToAnother() {
        val p = Phone().apply { selected = buds }; val r = routes(p)
        r.pick(act, p.box, own = true)
        assertEquals("an on-device or YouTube Music song goes the same way", listOf("s:BOX"), p.asked)
        assertNull(r.preferredId)
        p.moveTo(p.box)
        assertEquals(p.box, r.now.value.current)
    }

    @Test fun aChangeOutsideSirenIsFollowed() {
        val p = Phone(); val r = routes(p)
        p.moveTo(p.buds)
        assertEquals(p.buds, r.now.value.current)
        p.routes = listOf(p.speaker); p.moveTo(p.speaker)
        assertEquals("a device that went away has no row", listOf(p.speaker), r.now.value.routes)
        assertEquals(p.speaker, r.now.value.current)
    }

    @Test fun aSwitchThatDoesNotHappenIsSaidAndNotShown() {
        val p = Phone(); val r = routes(p)
        r.pick(act, p.buds, own = false)
        later(LocalRoutes.VERIFY_MS + 100)
        assertEquals(c.getString(R.string.output_cannot_switch), toast())
        assertEquals("the label stays with the real output", p.speaker, r.now.value.current)
        assertEquals(false, r.lastMoved)
        // turned down at once: said at once
        ShadowToast.reset()
        r.pick(act, p.box, own = false)
        p.refused()
        assertEquals(c.getString(R.string.output_cannot_switch), toast())
        assertNull("never the system's output sheet", shadowOf(act).nextStartedActivity)
        assertNull(shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity)
    }

    @Test fun theFirstPickAsksForThePermissionThenGoesOnByItself() {
        val p = Phone(allowed = false); val r = routes(p)
        assertFalse(r.switches)
        assertTrue(r.needsPermission)
        val before = r.now.value.routes.first { it.kind == Kind.BLUETOOTH }   // from the audio manager: no system id yet
        r.pick(act, before, own = false)
        assertEquals(c.getString(R.string.output_ask_nearby), toast())
        assertTrue("nothing sent before the answer", p.asked.isEmpty())
        p.allowed = true
        r.answered(cancelled = false)
        assertEquals("the pick goes on, no second tap", listOf("s:BUDS"), p.asked)
        assertEquals("the system is listened to once", 1, p.starts)
    }

    @Test fun aRefusedPermissionIsNotAskedForAgain() {
        val p = Phone(allowed = false); val r = routes(p)
        val bt = r.now.value.routes.first { it.kind == Kind.BLUETOOTH }
        r.pick(act, bt, own = false)
        r.answered(cancelled = false)
        assertEquals("says what is missing", c.getString(R.string.output_need_nearby), toast())
        ShadowToast.reset()
        r.pick(act, bt, own = false)
        assertEquals("no question, the same word", c.getString(R.string.output_need_nearby), toast())
        // an on-device song still goes there by its own player
        r.pick(act, bt, own = true)
        assertEquals(bt.id, r.preferredId)
        // allowed later in the phone's settings: works from then on
        p.allowed = true
        r.pick(act, p.box, own = false)
        assertEquals(listOf("s:BOX"), p.asked)
    }

    @Test fun aPhoneThatKeepsItClosedFallsBack() {
        val p = Phone().apply { closed = true }; val r = routes(p)
        assertFalse(r.switches)
        assertEquals("the outputs as before", listOf(Kind.THIS_PHONE, Kind.BLUETOOTH), r.now.value.routes.map { it.kind })
        val bt = r.now.value.routes.last()
        r.pick(act, bt, own = false)
        assertEquals(c.getString(R.string.output_cannot_switch), toast())
        r.localSong = { true }
        r.pick(act, bt, own = true)
        assertEquals(bt.id, r.preferredId)
        assertTrue(p.asked.isEmpty())
    }

    @Test fun anAndroidWithoutItNeverAsks() {
        val r = routes(null)
        assertFalse(r.needsPermission)
        r.pick(act, r.now.value.routes.last(), own = false)
        assertEquals(c.getString(R.string.output_cannot_switch), toast())
    }

    @Test fun aNewlyConnectedOutputTakesTheOnDeviceSongs() {
        val r = routes(null)
        r.localSong = { true }
        r.prefer(null)
        assertEquals(0, r.preferredId)
        val wired = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_WIRED_HEADPHONES).build()
        shadowOf(am).addOutputDevice(wired, true)
        main.idle()
        assertNull("yesterday's \"this phone\" lets go", r.preferredId)
    }

    @Test fun matching() {
        val p = Phone()
        fun m(want: Outputs.Route) = LocalRoutes.match(p.routes.map { it to it }, want)
        assertEquals(p.box, m(p.box))
        assertEquals("by the device's own name inside the user's", p.buds, m(Outputs.Route(7, "Galaxy Buds3 Pro", Kind.BLUETOOTH)))
        assertNull(m(Outputs.Route(9, "DAC", Kind.USB)))
    }
}
