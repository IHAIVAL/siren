package com.oneuibook.siren.next.settings

import android.app.Application
import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.Context
import android.content.Intent
import android.os.Looper
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.MainActivity
import com.oneuibook.siren.next.R
import org.json.JSONArray
import org.json.JSONObject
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

/** User 12-22: a newer release told by a notification, looked for once a day with the app closed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class UpdateNoticeTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = c.getSharedPreferences("siren", Context.MODE_PRIVATE)
    private val nm get() = c.getSystemService(NotificationManager::class.java)
    private val js get() = c.getSystemService(JobScheduler::class.java)
    private val fetch = Updater.fetch
    private val built = UpdateNotice.released

    @Before fun release() { UpdateNotice.released = true }
    @After fun back() { UpdateNotice.released = built; Updater.fetch = fetch; Updater.known = null; UpdateNotice.taken() }

    private fun release(v: String, apk: Boolean = true) =
        Updater.Release(v, "notes", if (apk) "https://github.com/IHAIVAL/siren/releases/download/next-v$v/siren-$v.apk" else null, null)

    private fun shown() = shadowOf(nm).allNotifications.map { it.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString() }

    @Test fun theDailyJobWaitsForWifiAndABatteryAndOutlivesARestart() {
        UpdateNotice.schedule(c)
        val j = js.getPendingJob(UpdateNotice.JOB)!!
        assertEquals(24L * 60 * 60 * 1000, j.intervalMillis)
        assertEquals(JobInfo.NETWORK_TYPE_UNMETERED, j.networkType)
        assertTrue(j.isRequireBatteryNotLow)
        assertTrue(j.isPersisted)
        UpdateNotice.schedule(c)
        assertTrue("an app start leaves the day going", j === js.getPendingJob(UpdateNotice.JOB))
    }

    @Test fun eitherSwitchOffTakesTheJobAwayAndATestBuildHasNone() {
        for (key in listOf(Updater.PREF_AUTO, UpdateNotice.PREF)) {
            UpdateNotice.schedule(c)
            assertNotNull(js.getPendingJob(UpdateNotice.JOB))
            prefs.edit().putBoolean(key, false).commit()
            UpdateNotice.schedule(c)
            assertNull(key, js.getPendingJob(UpdateNotice.JOB))
            prefs.edit().putBoolean(key, true).commit()
        }
        UpdateNotice.released = false
        UpdateNotice.schedule(c)
        assertNull(js.getPendingJob(UpdateNotice.JOB))
    }

    @Test fun eachVersionIsToldOnce() {
        UpdateNotice.found(c, release("99.1.0"))
        assertEquals(listOf(c.getString(R.string.upd_available, "99.1.0")), shown())
        nm.cancelAll()
        UpdateNotice.found(c, release("99.1.0"))
        assertEquals("swiped away: not again", emptyList<String>(), shown())
        UpdateNotice.found(c, release("99.0.9"))
        assertEquals("nor an older one, the newer taken back", emptyList<String>(), shown())
        UpdateNotice.found(c, release("99.2.0"))
        assertEquals("the next one is", listOf(c.getString(R.string.upd_available, "99.2.0")), shown())
    }

    @Test fun aReleaseWithoutItsApkYetIsToldOnceItHasIt() {
        UpdateNotice.found(c, release("99.1.0", apk = false))
        assertEquals(emptyList<String>(), shown())
        UpdateNotice.found(c, release("99.1.0"))
        assertEquals(1, shown().size)
    }

    @Test fun theAppsOwnOfferStandsForTheNotification() {
        UpdateNotice.found(c, release("99.1.0"))
        UpdateNotice.offered(c, "99.1.0")
        assertEquals("the offer is up: the notification goes", emptyList<String>(), shown())
        UpdateNotice.offered(c, "99.2.0")
        UpdateNotice.found(c, release("99.2.0"))
        assertEquals("offered in the app first: no notification later", emptyList<String>(), shown())
    }

    @Test fun onceUpdatedTheNotificationIsGone() {
        UpdateNotice.found(c, release("99.1.0"))
        UpdateNotice.schedule(c)
        assertEquals("not updated yet", 1, shown().size)
        prefs.edit().putString(UpdateNotice.PREF_TOLD, BuildConfig.VERSION_NAME).commit()
        UpdateNotice.schedule(c)
        assertEquals(emptyList<String>(), shown())
    }

    @Test fun withNotificationsOffNothingIsReadNorCountedAsTold() {
        var asked = 0
        Updater.fetch = { asked++; "[]" }
        shadowOf(nm).setNotificationsEnabled(false)
        assertTrue(UpdateNotice.blocked(c))
        assertFalse("the job ends at once", Robolectric.setupService(UpdateJob::class.java).onStartJob(shadowParams()))
        assertEquals(0, asked)
        UpdateNotice.found(c, release("99.1.0"))
        assertNull(prefs.getString(UpdateNotice.PREF_TOLD, null))
        shadowOf(nm).setNotificationsEnabled(true)
        assertFalse(UpdateNotice.blocked(c))
        UpdateNotice.found(c, release("99.1.0"))
        assertEquals("told once they are on", 1, shown().size)
    }

    @Test fun theJobReadsTheReleasesAndAFailedReadTellsNothing() {
        fun run() {
            var done = false
            UpdateNotice.run(c) { done = true }
            var n = 0
            while (!done && n++ < 200) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idle() }
            assertTrue(done)
        }
        Updater.fetch = { error("HTTP 403") }
        run()
        assertEquals(emptyList<String>(), shown())
        Updater.fetch = {
            JSONArray().put(JSONObject().put("tag_name", "next-v99.1.0").put("assets", JSONArray().put(JSONObject().put("name", "siren-99.1.0.apk")
                .put("browser_download_url", "https://github.com/IHAIVAL/siren/releases/download/next-v99.1.0/siren-99.1.0.apk")))).toString()
        }
        run()
        assertEquals(listOf(c.getString(R.string.upd_available, "99.1.0")), shown())
        assertEquals("the account tile's dot too", "99.1.0", Updater.known?.version)
    }

    @Test fun aTapOpensTheUpdatePageButNotAgainFromTheRecents() {
        UpdateNotice.found(c, release("99.1.0"))
        val i = shadowOf(shadowOf(nm).allNotifications.single().contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, i.component!!.className)
        assertTrue(UpdateNotice.opens(i))
        assertFalse(UpdateNotice.opens(Intent(i).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
        assertFalse(UpdateNotice.opens(Intent(Intent.ACTION_MAIN)))
        assertFalse(UpdateNotice.opens(null))
    }

    @Test fun whatThisPhoneWasToldStaysOutOfTheBackup() {
        assertFalse(SettingsBackup.allowed(UpdateNotice.PREF_TOLD, "99.1.0"))
        assertTrue(SettingsBackup.allowed(UpdateNotice.PREF, false))
    }

    private fun shadowParams(): android.app.job.JobParameters = org.robolectric.util.ReflectionHelpers.newInstance(android.app.job.JobParameters::class.java)
}
