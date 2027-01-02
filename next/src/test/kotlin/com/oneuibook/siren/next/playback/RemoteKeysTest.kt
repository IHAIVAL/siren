package com.oneuibook.siren.next.playback

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession.ControllerInfo
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.car.CarLibrary
import com.oneuibook.siren.next.rest.Dormant
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 01-02 (user "갤럭시 버즈 루프", "지금도 와리가리 지랄쇼는 똑같아"; self-test reports 48 and 49 of 27.0102.1): the Buds were on
 * both devices. Each time the phone began to play, a pause key came to the tablet, whose session showed the phone's song,
 * and the tablet handed it on: the phone stopped 0.5 to 0.7 s after its start, five times of five. A key that Bluetooth
 * or the system sends to a device without sound stays there; what the user presses still reaches the device that plays.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RemoteKeysTest {
    companion object {
        @BeforeClass @JvmStatic fun on() { Dormant.forTests = true }
        @AfterClass @JvmStatic fun off() { Dormant.forTests = false }
        const val BLUETOOTH = "com.android.bluetooth"
        const val MARK = "remote keys test begins"
    }

    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private val song = Track(TrackId("spotify:T"), "Song", "Artist", "Album", 200_000)
    private val far = PlayerState(track = song, playback = Playback(playing = true, positionMs = 1000, durationMs = 200_000),
        output = OutputDevice("s1", "Fold", OutputDevice.Kind.SIREN, "phone"))

    @Before fun ready() {
        app.noSession = true // (Robolectric has no service to bind)
        EventLogs.mediaKeys.add(MARK); EventLogs.buds.add(MARK)
    }

    /** The key lines written in this test (the logs are the app's, shared with the tests before). */
    private fun RingLog.keys() = lines().let { l -> l.drop(l.indexOfLast { MARK in it } + 1) }.filter { "key " in it }

    /** [version] 0: a caller of the platform's session, as Bluetooth and the system are (ControllerInfo.LEGACY_CONTROLLER_VERSION). */
    private fun caller(pkg: String, uid: Int, version: Int = 0) = ControllerInfo.createTestOnlyControllerInfo(pkg, 1, uid, version, 0, false, Bundle.EMPTY, true)
    private fun key(code: Int, action: Int = KeyEvent.ACTION_DOWN) = Intent(Intent.ACTION_MEDIA_BUTTON).putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(action, code))
    private var service: org.robolectric.android.controller.ServiceController<PlaybackService>? = null
    private fun session(): MediaLibrarySession {
        app.dormant.wake("test")
        val made = org.robolectric.Robolectric.buildService(PlaybackService::class.java).create()
        service = made
        return made.get().onGetSession(caller("any", 10_001))!!
    }
    /** (a session's id is one at a time) */
    @After fun closed() { service?.destroy(); service = null; app.store.update { PlayerState() } }

    /** Media3's own way of a media key into a session (MediaSessionImpl.onMediaButtonEvent): true, the key is done with. */
    private fun MediaLibrarySession.given(from: ControllerInfo, i: Intent): Boolean {
        fun Any.ask(name: String, vararg args: Any): Any = generateSequence<Class<*>>(javaClass) { it.superclass }.flatMap { it.declaredMethods.toList() }
            .first { it.name == name && it.parameterCount == args.size }.apply { isAccessible = true }.invoke(this, *args)!!
        return ask("getImpl").ask("onMediaButtonEvent", from, i) as Boolean
    }

    @Test fun whoseKeysStayOnADeviceWithoutSound() {
        val pause = KeyEvent.KEYCODE_MEDIA_PAUSE
        // this device sounds: every key as before
        assertTrue(RemoteKeys.passes(false, pause, BLUETOOTH, 1002))
        assertTrue(RemoteKeys.passes(false, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "android", 1000))
        // another device sounds: the Buds' and the system's play, pause and stop stay here
        for (k in listOf(pause, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_STOP)) {
            assertFalse(RemoteKeys.passes(true, k, BLUETOOTH, 1002))
            assertFalse(RemoteKeys.passes(true, k, "android", 1000))
            assertFalse("a system app under another name", RemoteKeys.passes(true, k, "com.samsung.android.audio", 1000))
            assertFalse("a second user's system", RemoteKeys.passes(true, k, "android", 1_001_000))
            assertFalse("not said who", RemoteKeys.passes(true, k, null, -1))
            assertFalse(RemoteKeys.passes(true, k, "android.media.session.MediaController", 10_050))
            // what the user presses in an app: Siren's own notification, a remote or widget app
            assertTrue(RemoteKeys.passes(true, k, app.packageName, 10_123))
            assertTrue(RemoteKeys.passes(true, k, "com.samsung.android.sidegesturepad", 10_222))
            assertTrue(RemoteKeys.passes(true, k, "org.kustom.widget", 1_010_333))
        }
        // the next and the last song are the user's wish wherever the sound is
        assertTrue(RemoteKeys.passes(true, KeyEvent.KEYCODE_MEDIA_NEXT, BLUETOOTH, 1002))
        assertTrue(RemoteKeys.passes(true, KeyEvent.KEYCODE_MEDIA_PREVIOUS, BLUETOOTH, 1002))
    }

    /** The reports' case, through the real service's session and Media3's own code. */
    @Test fun theBudsPauseAtTheSilentDeviceGoesNoFurther() {
        val s = session()
        app.store.update { far }
        assertTrue("done with before Media3 makes a command of it", s.given(caller(BLUETOOTH, 1002), key(KeyEvent.KEYCODE_MEDIA_PAUSE)))
        assertTrue(s.given(caller(BLUETOOTH, 1002), key(KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.ACTION_UP)))
        assertTrue(s.given(caller("android", 1000), key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)))
        assertTrue("the song still plays there", app.store.value.playback.playing)
        val said = EventLogs.mediaKeys.keys()
        assertEquals(said.toString(), 2, said.size)
        assertTrue(said.toString(), said[0].endsWith("key PAUSE from $BLUETOOTH (system), not handed on: the song plays on another device"))
        assertTrue(said.toString(), said[1].endsWith("key PLAY_PAUSE from android (system), not handed on: the song plays on another device"))
        assertTrue("and in the record of the Buds", EventLogs.buds.keys().any { "key PAUSE from $BLUETOOTH" in it })
    }

    @Test fun theSameKeyOnTheDeviceThatSoundsIsMedia3sAsBefore() {
        val s = session()
        app.store.update { far.copy(output = OutputDevice.THIS_PHONE) }
        assertFalse("left to Media3 and the platform session", s.given(caller(BLUETOOTH, 1002), key(KeyEvent.KEYCODE_MEDIA_PAUSE)))
        val said = EventLogs.mediaKeys.keys()
        assertTrue(said.toString(), said.single().endsWith("key PAUSE from $BLUETOOTH (system)"))
        assertTrue("nothing of it in the record of the Buds", EventLogs.buds.keys().isEmpty())
    }

    @Test fun whatTheUserPressesStillReachesTheOtherDevice() {
        val s = session()
        app.store.update { far }
        val l = CarLibrary(app.car) { true }
        // the next song by the Buds, play and pause by a remote app and by Siren's own notification
        assertFalse(l.onMediaButtonEvent(s, caller(BLUETOOTH, 1002), key(KeyEvent.KEYCODE_MEDIA_NEXT)))
        assertFalse(l.onMediaButtonEvent(s, caller("com.samsung.android.sidegesturepad", 10_222, 0), key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)))
        assertFalse(l.onMediaButtonEvent(s, caller(app.packageName, android.os.Process.myUid().coerceAtLeast(10_000), 1), key(KeyEvent.KEYCODE_MEDIA_PAUSE)))
        assertTrue(EventLogs.mediaKeys.keys().none { "not handed on" in it })
        // nothing shown: nothing to keep from anyone
        app.store.update { PlayerState() }
        assertFalse(s.given(caller(BLUETOOTH, 1002), key(KeyEvent.KEYCODE_MEDIA_PAUSE)))
    }
}
