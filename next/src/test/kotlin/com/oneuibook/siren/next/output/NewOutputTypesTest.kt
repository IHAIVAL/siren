package com.oneuibook.siren.next.output

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Looper
import com.google.common.collect.ImmutableList
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.OutputDevice.Kind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.AudioDeviceInfoBuilder

/**
 * 12-27: output types a newer Android adds. Android 17 (API 37) tells LE Audio hearing aids by a type of their own (33);
 * one this Siren was not made for must not leave the sound on the speaker.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [NewOutputTypesTest.Made::class])
class NewOutputTypesTest {
    /** An output of any type, also one this test's Android does not have. */
    @Implements(AudioDeviceInfo::class)
    class Made {
        @JvmField var type = 0; @JvmField var name = ""; @JvmField var at = ""; @JvmField var id = 0
        @Implementation fun getType(): Int = type
        @Implementation fun getProductName(): CharSequence = name
        @Implementation fun getAddress(): String = at
        @Implementation fun getId(): Int = id
    }

    private val c: Context = RuntimeEnvironment.getApplication()
    private val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val main = shadowOf(Looper.getMainLooper())
    private var ids = 0
    private fun out(type: Int, name: String = "", at: String = ""): AudioDeviceInfo = AudioDeviceInfoBuilder.newBuilder()
        // (what it is built as only makes it another device than the speaker: Robolectric tells of no output it takes for one already there)
        .setType(if (type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) type else AudioDeviceInfo.TYPE_BLUETOOTH_A2DP).build()
        .also { d -> Shadow.extract<Made>(d).let { it.type = type; it.name = name; it.at = at; it.id = ++ids } }

    private val speaker = out(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
    private val aid = out(33, "My Hearing Aid", BT)
    private val later = out(LATER, "Buds 9", BT)

    /** Where the phone sends music. */
    private fun plays(d: AudioDeviceInfo) = shadowOf(am).setAudioDevicesForAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(), ImmutableList.of(d))

    private fun routes(system: SystemRoutes? = null) = LocalRoutes(c, system).also { main.idle() }

    @Before fun start() = shadowOf(am).setOutputDevices(listOf(speaker))
    @After fun end() { com.oneuibook.siren.next.local.SongOut.prefer(null) }

    @Test fun anLeHearingAidIsABluetoothOutput() {
        shadowOf(am).setOutputDevices(listOf(speaker, aid)); plays(aid)
        val now = routes().now.value
        assertEquals(listOf(Kind.THIS_PHONE, Kind.BLUETOOTH), now.routes.map { it.kind })
        assertEquals("My Hearing Aid", now.current?.name)
        val spec = AudioInfo.current(c, now.current)
        assertTrue(spec.isBt)
        assertEquals("My Hearing Aid", spec.deviceName)
        assertEquals("LE Audio's codec", "LC3", spec.codec)
    }

    /** A Bluetooth output of a type that comes later is known by its address, whole or as Android hides it. */
    @Test fun aLaterBluetoothTypeIsKnownByItsAddress() {
        for (at in listOf(BT, "XX:XX:XX:XX:4E:5F")) {
            val d = out(LATER, "Buds 9", at)
            shadowOf(am).setOutputDevices(listOf(speaker, d)); plays(d)
            val r = routes()
            r.localSong = { true }
            assertEquals(Kind.BLUETOOTH, r.now.value.current?.kind)
            r.prefer(r.now.value.routes.last())
            assertEquals("and can be picked", d.id, r.preferredId)
        }
        assertEquals("no codec is made up for it", "", AudioInfo.current(c, routes().now.value.current).codec)
    }

    /** "This phone", picked yesterday, lets go of the on-device songs for whatever is put on now. */
    @Test fun aNewOutputOfAnyTypeTakesTheSongsOffTheSpeaker() {
        for (d in listOf(aid, later, out(LATER, "Something new", "card=3"), out(AudioDeviceInfo.TYPE_HDMI, "TV"))) {
            shadowOf(am).setOutputDevices(listOf(speaker))
            val r = routes()
            r.localSong = { true }
            r.prefer(null)
            assertEquals(speaker.id, r.preferredId)
            shadowOf(am).addOutputDevice(d, true)
            main.idle()
            assertNull("type " + d.type, r.preferredId)
        }
    }

    /** What Android adds for its own use (a call, the screen being recorded) is nothing the user put on. */
    @Test fun thePhonesOwnPathsDoNot() {
        for (t in listOf(AudioDeviceInfo.TYPE_REMOTE_SUBMIX, AudioDeviceInfo.TYPE_TELEPHONY, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, 34)) {
            val own = out(t, "own", if (t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || t == 34) BT else "")
            shadowOf(am).setOutputDevices(listOf(speaker))
            val r = routes()
            r.localSong = { true }
            r.prefer(null)
            shadowOf(am).addOutputDevice(own, true)
            main.idle()
            assertEquals("type $t", speaker.id, r.preferredId)
            assertEquals("no row for type $t", listOf(Kind.THIS_PHONE), r.now.value.routes.map { it.kind })
        }
    }

    /** Where the system switches the outputs and plays to one its list gives no known type: not called the speaker. */
    @Test fun anUnknownSelectedRouteIsNotCalledTheSpeaker() {
        val own = Outputs.Route(0, "", Kind.THIS_PHONE, "s:SPEAKER")
        val asked = ArrayList<String>()
        val system = object : SystemRoutes {
            override fun allowed() = true
            override fun start(changed: () -> Unit, refused: () -> Unit) {}
            override fun seen() = SystemRoutes.Seen(listOf(own), null)
            override fun transfer(sys: String): Boolean { asked += sys; return true }
        }
        shadowOf(am).setOutputDevices(listOf(speaker, aid)); plays(aid)
        val r = routes(system)
        val current = r.now.value.current
        assertEquals("My Hearing Aid", current?.name)
        // (called the speaker, a tap on "this phone" did nothing)
        val steps = Outputs.pick(Outputs.Row.Local(null, false), OutputDevice.THIS_PHONE, current, localSong = false)
        assertEquals(listOf<Outputs.Step>(Outputs.Step.SystemRoute(null)), steps)
    }

    private companion object {
        const val BT = "00:1A:7D:DA:4E:5F"
        /** No Android has it yet. */
        const val LATER = 99
    }
}
