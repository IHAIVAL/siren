package com.oneuibook.siren.next.output

import android.app.NotificationManager
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Looper
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.output.BudsTrial.Sign
import com.oneuibook.siren.next.playback.BudsSigns
import com.oneuibook.siren.next.playback.EventLogs
import com.oneuibook.siren.next.playback.PlaybackService
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

/** The user's Buds going back and forth between their devices (01-02 "갤럭시 버즈 루프"): the record of it and 버즈 진단. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BudsTrialTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private val audio get() = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val buds = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP).build()
    private val given = ArrayList<Sign>()
    private var on: Sign? = null
    private val real = BudsTrial.give

    @Before fun fresh() {
        app.noSession = true
        pass(100)
        BudsTrial.reset()
        BudsTrial.give = { _, s -> given += s; on = s; BudsTrial.Giving { on = null } }
    }
    @After fun over() { pass(20_000); BudsTrial.give = real; BudsTrial.reset() }

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun log() = EventLogs.buds.lines().map { it.substringAfter("s ") }
    private fun song(playing: Boolean, out: OutputDevice) = app.store.update {
        it.copy(track = Track(TrackId("spotify:x"), "Lemon", "米津玄師", "Lemon", 255_000), output = out, playback = Playback(playing = playing, durationMs = 255_000))
    }

    @Test fun eachPressGivesTheNextSignAlone() {
        for (s in Sign.entries) {
            BudsTrial.press(app); pass(200)
            assertEquals(s, BudsTrial.running); assertEquals(s, on)
            // (a second press meanwhile does nothing)
            BudsTrial.press(app)
            pass(s.holdMs); assertNull("$s ended", on); assertEquals("still watching", s, BudsTrial.running)
            pass(BudsTrial.WATCH_MS); assertNull(BudsTrial.running)
        }
        assertEquals(Sign.entries.toList(), given)
        assertEquals(listOf("1 unlock: stayed", "2 muted clip: stayed", "3 session, no service: stayed", "4 session + foreground service: stayed", "5 silent AudioTrack: stayed"),
            BudsTrial.results.map { it.line })
        assertNull(BudsTrial.next)
        BudsTrial.press(app); pass(100)
        assertEquals("from the first again", Sign.UNLOCK, BudsTrial.running)
    }

    @Test fun theBudsThatCameEndItAndHoldTheNextUntilTheyAreBack() {
        BudsTrial.press(app); pass(1_800)
        shadowOf(audio).addOutputDevice(buds, true); pass(200)
        assertNull(BudsTrial.running); assertNull(on)
        val r = BudsTrial.results.single()
        assertTrue(r.line, r.cameMs!! in 1_500L..2_000L && r.line.startsWith("1 unlock: buds came after 1."))
        assertTrue(log().toString(), "Bluetooth output came: A2DP" in log())
        BudsTrial.press(app); pass(200)
        assertEquals(BudsTrial.Held.BUDS_HERE, BudsTrial.held); assertEquals(1, given.size)
        shadowOf(audio).removeOutputDevice(buds, true); pass(200)
        assertEquals("Bluetooth output left: A2DP", log().last())
        BudsTrial.press(app); pass(200)
        assertEquals(Sign.CLIP, BudsTrial.running); assertNull(BudsTrial.held)
    }

    @Test fun notWhileThisDevicePlays() {
        song(true, OutputDevice.THIS_PHONE); pass(100)
        BudsTrial.press(app); pass(100)
        assertEquals(BudsTrial.Held.PLAYS_HERE, BudsTrial.held); assertTrue(given.isEmpty())
        song(false, OutputDevice.THIS_PHONE)
    }

    @Test fun whatCouldNotBeGivenIsSaidAndPassed() {
        // (no Spotify page in a test, as on a device with no Spotify)
        BudsTrial.give = real
        BudsTrial.press(app); pass(200)
        assertEquals("1 unlock: not given, no Spotify page", BudsTrial.results.single().line)
        BudsTrial.give = { _, _ -> BudsTrial.Giving({ false }) {} }
        BudsTrial.press(app); pass(3_200)
        assertEquals("2 muted clip: not given, it did not start", BudsTrial.results.last().line)
        assertEquals(Sign.CARD, BudsTrial.next)
    }

    /** Signs 3 and 4 themselves: a card, with or without the service, and nothing of it left after. */
    @Test fun theCardGoesAsItCame() {
        val nm = app.getSystemService(NotificationManager::class.java)
        BudsTrial.give = { a, s -> if (s == Sign.UNLOCK || s == Sign.CLIP) null else real(a, s) }
        repeat(2) { BudsTrial.press(app); pass(200) }
        BudsTrial.press(app); pass(200)
        assertEquals(Sign.CARD, BudsTrial.running)
        assertNotNull(shadowOf(nm).getNotification(BudsTrial.NOTE))
        assertNull(shadowOf(app).nextStartedService)
        pass(10_000)
        assertNull(shadowOf(nm).getNotification(BudsTrial.NOTE)); assertNull(nm.getNotificationChannel("buds_trial"))
        BudsTrial.press(app); pass(200)
        assertEquals(BudsTrialService::class.java.name, shadowOf(app).nextStartedService.component!!.className)
        val service = Robolectric.buildService(BudsTrialService::class.java).create().startCommand(0, 1)
        assertTrue(BudsTrialService.up)
        assertNotNull(shadowOf(service.get()).lastForegroundNotification)
        pass(10_000)
        assertEquals("4 session + foreground service: stayed", BudsTrial.results.last().line)
        assertNotNull(shadowOf(app).nextStoppedService)
    }

    /** The clip comes with the test app, and has no sound track. */
    @Test fun theClipIsThere() = assertTrue(app.assets.open("buds_trial.mp4").use { it.readBytes() }.let { b -> b.size > 1_000 && "soun" !in String(b, Charsets.ISO_8859_1) })

    @Test fun theSessionsSignsAreWrittenOnceEach() {
        val kept = Robolectric.buildService(PlaybackService::class.java).create()
        val tab = OutputDevice("tab", "Tab S10+", OutputDevice.Kind.CONNECT, "tablet")
        song(true, tab); app.sessionPlayer.changed(); app.sessionPlayer.changed()
        assertEquals(log().toString(), "session playing, remote", log().last())
        assertEquals("playing, remote", BudsSigns.sessionNow)
        song(false, tab); app.sessionPlayer.changed()
        assertEquals("session paused, remote", log().last())
        assertEquals(1, log().count { it == "session playing, remote" })
        kept.destroy()
        assertEquals("session closed", log().last()); assertNull(BudsSigns.sessionNow)
        assertFalse("no device's name", log().any { "Tab" in it })
    }
}
