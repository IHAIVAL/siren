package com.oneuibook.siren.next.rest

import android.app.AlarmManager
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import com.oneuibook.siren.next.MainActivity
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.playback.MediaButtons
import com.oneuibook.siren.next.playback.PlaybackService
import com.oneuibook.siren.next.pregen.Pregen
import com.oneuibook.siren.next.pregen.PregenJob
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.widget.NowPlayingWidget
import com.oneuibook.siren.next.widget.WidgetActions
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration

/**
 * The test app's sleep mode (user 12-22 "안쓸때는 아예 동작 안하게"): the whole app started with it on. Asleep, nothing is
 * planned, nothing of the app can be started by others and the process ends; the user's own playback is not cut.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DormantTest {
    companion object {
        // (before the application is made: it starts asleep, as on a phone)
        @BeforeClass @JvmStatic fun on() { Dormant.forTests = true }
        @AfterClass @JvmStatic fun off() { Dormant.forTests = false }
    }

    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private var ended = 0

    @Before fun noExit() {
        app.noSession = true // (Robolectric has no service to bind)
        app.dormant.exit = { ended++ }
    }

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun jobs() = app.getSystemService(JobScheduler::class.java)
    private fun alarms() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private fun state(c: Class<*>) = app.packageManager.getComponentEnabledSetting(ComponentName(app, c))
    private fun off(c: Class<*>) = state(c) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED

    private fun use() { app.dormant.wake("test"); app.onScreen = true }

    private fun play(playing: Boolean, out: OutputDevice? = null) = app.store.update {
        val t = Track(TrackId.of(Source.LOCAL, "1"), "Lemon", "米津玄師", "Lemon", 255_000, null)
        it.copy(track = t, output = out ?: it.output, playback = Playback(playing = playing, durationMs = 255_000))
    }

    private fun assertAsleep() {
        assertFalse(app.dormant.awake)
        assertTrue("jobs: " + jobs().allPendingJobs, jobs().allPendingJobs.isEmpty())
        assertTrue("alarms: $alarms", alarms().isEmpty())
        for (p in Dormant.parts(app)) assertEquals(p.name, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, app.packageManager.getComponentEnabledSetting(ComponentName(app.packageName, p.name)))
        assertFalse("Siren 링크 on the Wi-Fi", app.link.running.value)
        assertFalse("the hidden player page", com.oneuibook.siren.next.spotify.SpotifyWebDevice.running)
        assertEquals("the process ends, once", 1, ended)
    }
    private val alarms get() = alarms().size

    @Test fun startedByNobodyItStartsNothingAndGoes() {
        var ran = false
        app.dormant.whenAwake { ran = true }
        pass(1_000)
        assertFalse("what the app starts by itself waits", ran)
        assertFalse("the device's songs are not read", app.library.state.value.loaded)
        pass(Dormant.START_MS + Dormant.LINGER_MS)
        assertFalse(ran)
        assertAsleep()
    }

    @Test fun openedItRunsAndStaysWhileOnScreen() {
        val order = ArrayList<Int>()
        app.dormant.whenAwake { order += 1 }
        app.dormant.whenAwake { order += 2 }
        use()
        app.dormant.whenAwake { order += 3 }
        assertEquals(listOf(1, 2, 3), order)
        pass(60 * 60_000L)
        assertTrue(app.dormant.awake)
        assertEquals(0, ended)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, state(PlaybackService::class.java))
    }

    @Test fun leftAloneItSleeps() {
        use()
        // (a job someone planned past the gate goes too)
        jobs().schedule(JobInfo.Builder(77, ComponentName(app, PregenJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build())
        app.onScreen = false
        pass(Dormant.GRACE_MS - 1_000)
        assertTrue("a short look elsewhere", app.dormant.awake)
        pass(1_000)
        assertFalse(app.dormant.awake)
        pass(Dormant.LINGER_MS)
        assertAsleep()
    }

    @Test fun theUsersPlaybackIsNotCut() {
        use()
        play(true)
        app.onScreen = false
        pass(3 * 60 * 60_000L)
        assertTrue(app.dormant.awake)
        assertEquals(0, ended)
        play(false)
        pass(Dormant.GRACE_MS + Dormant.LINGER_MS)
        assertAsleep()
        assertEquals("the widget keeps its song", "Lemon", app.store.value.track?.title)
    }

    @Test fun aSongFoundPlayingElsewhereHoldsNothingOneSentThereAnHour() {
        val pc = OutputDevice("pc", "PC", OutputDevice.Kind.CONNECT)
        assertTrue(pc.remote)
        use()
        // (with no card of it on the phone: the test below)
        app.getSharedPreferences("siren", 0).edit().putBoolean(com.oneuibook.siren.next.playback.RemoteCard.PREF, false).commit()
        play(true, pc)
        app.onScreen = false
        pass(Dormant.GRACE_MS)
        assertFalse("only found", app.dormant.awake)
        use()
        app.spotify.sentAway = true
        app.onScreen = false
        pass(50 * 60_000L)
        assertTrue("sent from here", app.dormant.awake)
        pass(15 * 60_000L)
        assertFalse("not for ever", app.dormant.awake)
    }

    /** User 12-23: a device only found playing has the remote's card; the user controls it from there. */
    @Test fun theRemotesCardKeepsItWhileItIsUpAndGoesWithIt() {
        use()
        play(true, OutputDevice("pc", "PC", OutputDevice.Kind.CONNECT))
        assertTrue(app.remoteCard.shown != null)
        app.onScreen = false
        pass(Dormant.GRACE_MS)
        assertTrue(app.dormant.awake)
        // (nothing more is heard of it: the card goes, then the app)
        pass(10 * 60_000L)
        assertEquals(null, app.remoteCard.shown)
        assertFalse(app.dormant.awake)
    }

    @Test fun backInTimeNothingHappened() {
        use()
        app.onScreen = false
        pass(Dormant.GRACE_MS / 2)
        app.onScreen = true
        pass(Dormant.GRACE_MS * 2)
        assertEquals(0, ended)
        assertTrue("its alarm is gone", alarms().isEmpty())
        // back in the moment between asleep and the end: awake again, all its parts on
        app.onScreen = false
        pass(Dormant.GRACE_MS + 1_000)
        assertTrue(off(PlaybackService::class.java))
        use()
        pass(Dormant.LINGER_MS * 2)
        assertEquals(0, ended)
        assertFalse(off(PlaybackService::class.java))
    }

    @Test fun closedFromRecentsItSleepsAtOnce() {
        use()
        app.onScreen = false
        app.dormant.closed()
        pass(Dormant.CLOSED_MS + Dormant.LINGER_MS)
        assertAsleep()
    }

    @Test fun aFrozenAppIsPutToSleepByItsAlarm() {
        use()
        app.onScreen = false
        val a = alarms().single()
        // (the timer has not run: the system's alarm comes to the mode's own receiver, which stays on)
        val i = shadowOf(a.operation).savedIntent
        assertEquals(DormantAlarm::class.java.name, i.component!!.className)
        DormantAlarm().onReceive(app, i)
        assertFalse(app.dormant.awake)
        pass(Dormant.LINGER_MS)
        assertAsleep()
        assertFalse(off(DormantAlarm::class.java))
    }

    @Test fun aPressOnTheWidgetWakesIt() {
        pass(Dormant.START_MS)
        assertTrue(off(PlaybackService::class.java))
        WidgetActions().onReceive(app, Intent(NowPlayingWidget.ACTION_LYRICS))
        assertTrue(app.dormant.awake)
        assertFalse(off(PlaybackService::class.java))
        pass(Dormant.LINGER_MS)
        assertEquals("not ended under the finger", 0, ended)
        pass(Dormant.GRACE_MS)
        assertAsleep()
    }

    @Test fun everyPartButTheWidgetsIsSwitchedOff() {
        val parts = Dormant.parts(app).map { it.name }
        for (c in listOf(PlaybackService::class.java, MediaButtons::class.java, PregenJob::class.java, com.oneuibook.siren.next.watch.SirenWatch::class.java)) assertTrue(c.name, c.name in parts)
        assertFalse("the launcher would drop the widget", parts.any { ".widget." in it })
        pass(Dormant.START_MS)
        // no other app finds a music player to start
        for (a in listOf("android.media.browse.MediaBrowserService", "androidx.media3.session.MediaSessionService"))
            assertTrue(a, app.packageManager.queryIntentServices(Intent(a).setPackage(app.packageName), 0).isEmpty())
        assertTrue(app.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(app.packageName), 0).isEmpty())
    }

    @Test fun nothingIsPlannedWhileTheModeIsOn() {
        use()
        app.getSharedPreferences("siren", 0).edit().putBoolean(Pregen.PREF_ON, true).commit()
        Pregen.schedule(app)
        assertTrue(jobs().allPendingJobs.isEmpty())
        // the mode off (Settings > 디버그): as the release app, planned and never asleep
        app.dormant.setOn(false)
        Pregen.schedule(app)
        assertFalse(jobs().allPendingJobs.isEmpty())
        app.onScreen = false
        pass(Dormant.GRACE_MS * 3)
        assertEquals(0, ended)
    }

    @Test fun theActivityWakesIt() {
        assertFalse(app.dormant.awake)
        org.robolectric.Robolectric.buildActivity(MainActivity::class.java).create()
        assertTrue(app.dormant.awake)
    }

    /** What plans work for later goes through the one gate ([Dormant.jobs]; the alarm is the mode's own). */
    @Test fun nobodyPlansWorkPastTheGate() {
        val src = File("src/main/kotlin").takeIf { it.isDirectory } ?: File("next/src/main/kotlin")
        val past = src.walkTopDown().filter { it.extension == "kt" && it.name != "Dormant.kt" }
            .filter { f -> f.readText().let { "JobScheduler::class" in it || "AlarmManager::class" in it } }.map { it.name }.toList()
        assertEquals("ask Dormant.jobs instead", emptyList<String>(), past)
    }
}
